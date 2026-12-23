/* JFXChess - A Chess Graphical User Interface
 * Copyright (C) 2020-2026 Dominik Klein
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU General Public License
 * as published by the Free Software Foundation; either version 2
 * of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, write to the Free Software
 * Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301, USA.
 */

package org.asdfjkl.jfxchess.gui;

import java.io.*;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.concurrent.TimeUnit;

import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;

public class EngineThread extends Thread {

    static final Pattern REG_MOVES = Pattern.compile("\\s[a-z]\\d[a-z]\\d([a-z]{0,1})");
    static final Pattern REG_BESTMOVE = Pattern.compile("bestmove\\s([a-z]\\d[a-z]\\d[a-z]{0,1})");
    static final Pattern REG_STRENGTH = Pattern.compile("UCI_Elo value \\d+");

    private static final String CMD_QUIT = "quit";
    private static final String CMD_START_PREFIX = "start ";
    private static final long QUIT_WAIT_MS = 500L;
    private static final long DESTROY_WAIT_MS = 200L;
    private static final String SHUTDOWN_HOOK_NAME = "jfxchess-engine-shutdown";
    private static final Set<Process> LIVE_PROCESSES = ConcurrentHashMap.newKeySet();

    static {
        // Destroy any still-live engine processes on abrupt JVM exit.
        try {
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                for (Process proc : LIVE_PROCESSES) {
                    forceDestroyProcess(proc);
                }
            }, SHUTDOWN_HOOK_NAME));
        } catch (IllegalStateException ignored) {
        }
    }

    private final BlockingQueue<String> cmdQueue;
    Process engineProcess;
    BufferedReader engineOutput;
    BufferedWriter engineInput;
    private long lastInfoUpdate = 0;
    private long lastBestmoveUpdate = 0;

    private final EngineInfo engineInfo;

    private boolean readyok = false;
    private boolean uciok = false;

    private String sharedString;
    private final PropertyChangeSupport support = new PropertyChangeSupport(this);

    public EngineThread(BlockingQueue<String> cmdQueue) {
        this.engineInfo = new EngineInfo();
        this.cmdQueue = cmdQueue;
        lastInfoUpdate = System.currentTimeMillis();
        lastBestmoveUpdate = System.currentTimeMillis();
        setDaemon(true);
    }

    public synchronized boolean engineIsOn() {
        return (engineProcess != null && engineProcess.isAlive());
    }

    public void setSharedString(String newValue) {
        String oldValue = sharedString;
        sharedString = newValue;
        support.firePropertyChange("engineInfoFromThread", oldValue, newValue);
    }

    public String getSharedString() {
        return sharedString;
    }

    public void addPropertyChangeListener(PropertyChangeListener listener) {
        support.addPropertyChangeListener(listener);
    }

    public void removePropertyChangeListener(PropertyChangeListener listener) {
        support.removePropertyChangeListener(listener);
    }

    public PropertyChangeListener[] getPropertyChangeListeners() {
        return support.getPropertyChangeListeners();
    }

    public void engineInfoSetPVLines(int n)
    {
        engineInfo.nrPvLines = n;
    }


    private void take_write_and_flush(String cmd) {
        try {
            String ignored = cmdQueue.poll(100, TimeUnit.MILLISECONDS); // <- FIX
            if (ignored == null) {
                return;
            }
            engineInput.write(cmd + "\n");
            //System.out.println(">>> "+cmd);
            engineInput.flush();
        } catch (IOException e) {
            e.printStackTrace(System.out);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // <- FIX
        }
    }


    private synchronized void setEngineProcess(Process proc) {
        this.engineProcess = proc;
    }

    private static List<ProcessHandle> collectDescendants(Process proc) {
        if (proc == null) {
            return Collections.emptyList();
        }
        try {
            return proc.descendants().toList();
        } catch (UnsupportedOperationException ignored) {
            return Collections.emptyList();
        }
    }

    private static boolean anyAlive(Process proc, List<ProcessHandle> descendants) {
        if (proc != null && proc.isAlive()) {
            return true;
        }
        for (ProcessHandle child : descendants) {
            if (child.isAlive()) {
                return true;
            }
        }
        return false;
    }

    private static void forceDestroyProcess(Process proc) {
        forceDestroyProcess(proc, collectDescendants(proc));
    }

    private static void forceDestroyProcess(Process proc, List<ProcessHandle> descendants) {
        for (ProcessHandle child : descendants) {
            if (child.isAlive()) {
                child.destroyForcibly();
            }
        }
        if (proc == null || !proc.isAlive()) {
            return;
        }
        try {
            proc.descendants().forEach(ProcessHandle::destroyForcibly);
        } catch (UnsupportedOperationException ignored) {
        }
        proc.destroyForcibly();
    }

    private static void closeQuietly(Closeable stream) {
        if (stream == null) {
            return;
        }
        try {
            stream.close();
        } catch (IOException ignored) {
        }
    }

    private void writeQuitQuietly() {
        if (this.engineInput == null) {
            return;
        }
        try {
            this.engineInput.write(CMD_QUIT + "\n");
            this.engineInput.flush();
        } catch (IOException ignored) {
        }
    }

    // True if a quit for the current process is queued ahead of any subsequent start.
    private boolean hasPendingQuit() {
        for (String queued : cmdQueue) {
            if (CMD_QUIT.equals(queued)) {
                return true;
            }
            if (queued != null && queued.startsWith(CMD_START_PREFIX)) {
                return false;
            }
        }
        return false;
    }

    // Discard obsolete queued commands ahead of a pending quit.
    private void dropUntilQuit() {
        while (!cmdQueue.isEmpty()) {
            String next = cmdQueue.peek();
            if (next == null || CMD_QUIT.equals(next) || next.startsWith(CMD_START_PREFIX)) {
                return;
            }
            cmdQueue.poll();
        }
    }

    // Stop the active process gracefully, escalating to destroyForcibly and closing streams.
    private void cleanupProcess() {
        boolean wasInterrupted = Thread.interrupted();
        Process proc = this.engineProcess;
        List<ProcessHandle> descendants = Collections.emptyList();

        try {
            if (proc != null && proc.isAlive()) {
                writeQuitQuietly();
                boolean finished = proc.waitFor(QUIT_WAIT_MS, TimeUnit.MILLISECONDS);
                if (!finished) {
                    descendants = collectDescendants(proc);
                    proc.destroy();
                    for (ProcessHandle child : descendants) {
                        if (child.isAlive()) {
                            child.destroy();
                        }
                    }
                    finished = proc.waitFor(DESTROY_WAIT_MS, TimeUnit.MILLISECONDS);
                    if (!finished || anyAlive(proc, descendants)) {
                        forceDestroyProcess(proc, descendants);
                        proc.waitFor(DESTROY_WAIT_MS, TimeUnit.MILLISECONDS);
                    }
                }
            }
        } catch (InterruptedException e) {
            wasInterrupted = true;
            forceDestroyProcess(proc, descendants);
        } catch (Exception e) {
            forceDestroyProcess(proc, descendants);
        } finally {
            closeQuietly(this.engineInput);
            this.engineInput = null;
            closeQuietly(this.engineOutput);
            this.engineOutput = null;

            if (proc != null) {
                forceDestroyProcess(proc, descendants);
                LIVE_PROCESSES.remove(proc);
            }
            setEngineProcess(null);

            if (wasInterrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @Override
    public void run() {
        try { // wrap loop in try/finally for guaranteed cleanup

            while (!Thread.currentThread().isInterrupted()) {

                // Set the thread to loop at about 1000 times per second.
                // It Keeps CPU-load down and is probably more than enough.
                try {
                    Thread.sleep(1);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt(); // restore interrupt flag
                    break;
                }

                // Process engine output
                if (engineOutput != null) {
                    int linesRead = 0;
                    try {
                        while (engineOutput.ready() && linesRead < 100) {
                            String line = engineOutput.readLine();
                            if (line == null) {
                                closeQuietly(engineOutput);
                                engineOutput = null;
                                break;
                            }

                            if (line.contains("readyok")) {
                                readyok = true;
                                continue;
                            }
                            if (line.contains("uciok")) {
                                uciok = true;
                                continue;
                            }
                            if (!line.isEmpty()) {
                                if (line.startsWith("bestmove")) {
                                    engineInfo.bestmove = "BESTMOVE|"
                                            + line.substring(9)
                                            +"|"+engineInfo.score.get(0)
                                            +"|"+String.join(" ", engineInfo.pvList)
                                            +"|"+engineInfo.seesMate.get(0)
                                            +"|"+engineInfo.mate.get(0)
                                            +"|"+engineInfo.zobrist;
                                    linesRead++;
                                    continue;
                                }
                                // update engine info with
                                // other output lines
                                engineInfo.update(line);
                            }
                            linesRead++;
                        }
                    } catch (IOException e) {
                        e.printStackTrace();
                    }
                }

                // send update to GUI
                long currentMs = System.currentTimeMillis();
                if ((currentMs - lastInfoUpdate) > 100) {
                    setSharedString("INFO " + engineInfo.toHtml());
                    lastInfoUpdate = currentMs;
                }

                // we need to constantly send "bestmove". If we only send it once,
                // and the user keeps flooding the GUI with events, i.e. by frequently resizing
                // the window or other inputs, the GUI might skip to handle (the only one)
                // bestmove info. Instead, the GUI will receive bestmove frequently
                // but ignore the info, if already processed.
                if ((currentMs - lastBestmoveUpdate) > 800) {
                    setSharedString(engineInfo.bestmove);
                    lastBestmoveUpdate = currentMs;
                }

                if (!engineIsOn()) {
                    if (engineProcess != null || engineInput != null || engineOutput != null) {
                        cleanupProcess();
                    }
                    // engine is not running
                    if (!cmdQueue.isEmpty()) {
                        try {
                            // Here we dispose of (or consume) the next command
                            // sent to a dead engine, or start a new engine process
                            // if we find a start command.
                            // This makes it OK for the engineController to
                            // always send stop and quit first, when restarting
                            // an engine, without first checking if the engine is on.
                            // however, don't just take(), poll with poll(timeout) to
                            // avoid deadlocks
                            String cmd = cmdQueue.poll(100, TimeUnit.MILLISECONDS); // <- FIX
                            if (cmd == null) {
                                continue;
                            }
                            if (cmd.startsWith(CMD_START_PREFIX)) {
                                // reset engine info if we start
                                engineInfo.clear();
                                String engineCmd = cmd.substring(CMD_START_PREFIX.length());

                                try {
                                    ProcessBuilder pb = new ProcessBuilder(engineCmd);
                                    pb.redirectErrorStream(true);
                                    Process started = pb.start();
                                    LIVE_PROCESSES.add(started);
                                    setEngineProcess(started);
                                    this.engineInput = new BufferedWriter(
                                            new OutputStreamWriter(started.getOutputStream()));
                                    this.engineOutput = new BufferedReader(
                                            new InputStreamReader(started.getInputStream()));

                                    // reset "state" variables
                                    readyok = false;
                                    uciok = false;
                                } catch (IOException e) {
                                    e.printStackTrace(System.out);
                                }
                                this.engineInfo.strength = -1;
                            }
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            break;
                        }
                    }
                    continue;
                }

                // When we have come this far in the while-loop
                // we know that the process is alive -> engine is running.
                // The commands uci, quit, setoption and isready are
                // treated in special ways. We are not expecting any
                // other commands from the engine controller until isready
                // has been sent at least once, and we have received readyok
                // from the engine.
                if (!cmdQueue.isEmpty()) {
                    // The problem of sending stop first if we are in "go infinite"-mode
                    // is handled in EngineController.
                    // Don't remove from queue until we know which command it is.
                    // It could be some other command just waiting for us to
                    // pass the readyok check below, now or in the next loop, maybe.
                    String cmd = cmdQueue.peek();
                    if (cmd == null) {
                        // What to do here?
                        // Better luck next loop!
                        continue;
                    }

                    // Always handle quit first so hung or non-UCI binaries terminate immediately.
                    if (cmd.equals(CMD_QUIT)) {
                        cmdQueue.poll();
                        engineInfo.clear();
                        cleanupProcess();
                        uciok = false;
                        readyok = false;
                        if (Thread.currentThread().isInterrupted()) {
                            break;
                        }
                        continue;
                    }

                    // even after stop, quit and waiting for the process to die,
                    // the process.isAlive() method can take time
                    // before it answers false. So when restarting, the start
                    // command was being sent to the dead engine as a normal
                    // command below. The following statement prevents that.
                    if (cmd.startsWith(CMD_START_PREFIX)) {
                        continue;
                    }

                    // The command uci must be sent immediately after startup.
                    // Some engines will not report readyok on isready directly
                    // after startup (like e.g. arasan). thus we require of the
                    // engine controller to always send 'uci' after starting an
                    // engine process by the start command.
                    if (cmd.equals("uci")) {
                        take_write_and_flush(cmd);
                        uciok = false;
                        // Set the uciok flag to false.
                        // This thread won't send any other commands
                        // until uciok has been received.
                        continue;
                    }

                    // Go no further until we have received uciok, unless a quit is pending.
                    if (!uciok) {
                        if (hasPendingQuit()) {
                            dropUntilQuit();
                        }
                        continue;
                    }

                    // We can (and maybe should, according to the UCI-protocol),
                    // be ready to send the setoption commands directly after uciok
                    // has been received.
                    if (cmd.startsWith("setoption")) {
                        if (cmd.startsWith("setoption name MultiPV value")) {
                            engineInfo.nrPvLines = Integer.parseInt(cmd.substring(29));
                        }
                        take_write_and_flush(cmd);
                        continue;
                    }

                    if (cmd.equals("stop")) {
                        take_write_and_flush(cmd);
                        continue;
                    }

                    if (cmd.equals("isready")) {
                        readyok = false;
                        take_write_and_flush(cmd);
                        continue;
                    }

                    if (!readyok) {
                        continue;
                    }

                    if (cmd.startsWith("position")) {
                        Matcher matchMoves = REG_MOVES.matcher(cmd);
                        int cnt = 0;
                        while (matchMoves.find()) cnt++;
                        if (cnt > 0) engineInfo.halfmoves = cnt;
                    }

                    if ((cmd.startsWith("position fen")) || (cmd.startsWith("position startpos"))) {
                        engineInfo.setFen(cmd);
                    }

                    take_write_and_flush(cmd);
                }
            }

        } finally {
            cleanupProcess(); // ALWAYS executed
        }
    }


    public void terminate() {
        interrupt();
    }


}