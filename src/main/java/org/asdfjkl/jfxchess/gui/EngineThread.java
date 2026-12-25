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
    private static final String CMD_UCI = "uci";
    private static final String CMD_STOP = "stop";
    private static final String CMD_ISREADY = "isready";
    private static final String CMD_SETOPTION_PREFIX = "setoption";
    private static final String CMD_MULTIPV_PREFIX = "setoption name MultiPV value ";
    private static final String CMD_POSITION_PREFIX = "position ";
    private static final String CMD_POSITION_FEN = "position fen ";
    private static final String CMD_POSITION_STARTPOS = "position startpos";
    private static final String RESP_UCIOK = "uciok";
    private static final String RESP_READYOK = "readyok";
    private static final String RESP_BESTMOVE = "bestmove";
    private static final String RESP_INFO_STRING = "info string";
    private static final String EVENT_INFO_PREFIX = "INFO ";
    private static final String EVENT_BESTMOVE_PREFIX = "BESTMOVE|";
    private static final int MAX_LINES_PER_TICK = 100;
    private static final long INFO_EMIT_INTERVAL_MS = 100L;
    private static final long BESTMOVE_EMIT_INTERVAL_MS = 800L;
    private static final long ACTIVE_SLEEP_MS = 1L;
    private static final long IDLE_POLL_MS = 100L;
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
    volatile Process engineProcess;
    private volatile long startAttemptCount = 0L;
    BufferedReader engineOutput;
    BufferedWriter engineInput;
    private long lastInfoUpdate = 0;
    private long lastBestmoveUpdate = 0;

    private final EngineInfo engineInfo;

    private boolean readyok = false;
    private boolean uciok = false;
    private boolean waitingReady = false;
    private boolean discardOutput = false;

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

    long getStartAttemptCount() {
        return startAttemptCount;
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
            if (ignored == null || engineInput == null) {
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

    // Launch a UCI engine process with merged stderr and initialize its I/O streams.
    private void startEngineProcess(String engineCmd) {
        engineInfo.clear();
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

            readyok = false;
            uciok = false;
            waitingReady = false;
            discardOutput = false;
        } catch (IOException e) {
            e.printStackTrace(System.out);
        } finally {
            startAttemptCount++;
        }
        this.engineInfo.strength = -1;
    }

    // Parse one engine stdout line using the unified UCI readyok/discard state machine.
    private void processOutputLine(String line) {
        String trimmed = line.trim();
        if (RESP_UCIOK.equals(trimmed)) {
            uciok = true;
            readyok = true;
            waitingReady = false;
            discardOutput = false;
            return;
        }
        if (RESP_READYOK.equals(trimmed)) {
            readyok = true;
            waitingReady = false;
            discardOutput = false;
            return;
        }
        if (discardOutput || trimmed.isEmpty()) {
            return;
        }
        if (isBestmoveLine(trimmed)) {
            handleBestmoveLine(trimmed);
            return;
        }
        if (trimmed.startsWith(RESP_INFO_STRING)) {
            return;
        }
        try {
            engineInfo.update(line);
        } catch (RuntimeException ignored) {
            // Keep EngineThread alive on malformed engine output.
        }
    }

    private boolean isBestmoveLine(String trimmed) {
        if (!trimmed.startsWith(RESP_BESTMOVE)) {
            return false;
        }
        if (trimmed.length() == RESP_BESTMOVE.length()) {
            return true;
        }
        return Character.isWhitespace(trimmed.charAt(RESP_BESTMOVE.length()));
    }

    private void handleBestmoveLine(String trimmed) {
        if (engineInfo.zobrist == 0L) {
            return;
        }
        try {
            String movePayload = trimmed.substring(RESP_BESTMOVE.length()).trim();
            if (movePayload.isEmpty()) {
                return;
            }
            String formatted = EVENT_BESTMOVE_PREFIX
                    + movePayload
                    + "|" + engineInfo.score.get(0)
                    + "|" + String.join(" ", engineInfo.pvList)
                    + "|" + engineInfo.seesMate.get(0)
                    + "|" + engineInfo.mate.get(0)
                    + "|" + engineInfo.zobrist;
            engineInfo.bestmove = formatted;
            setSharedString(formatted);
            lastBestmoveUpdate = System.currentTimeMillis();
        } catch (RuntimeException ignored) {
            // Keep EngineThread alive on malformed bestmove lines.
        }
    }

    private void updateMultiPvCount(String cmd) {
        if (!cmd.startsWith(CMD_MULTIPV_PREFIX)) {
            return;
        }
        try {
            int parsed = Integer.parseInt(cmd.substring(CMD_MULTIPV_PREFIX.length()).trim());
            if (parsed >= 1) {
                engineInfo.nrPvLines = Math.min(parsed, Model_JFXChess.MAX_PV);
            }
        } catch (NumberFormatException ignored) {
        }
    }

    private void updatePositionState(String cmd) {
        Matcher matchMoves = REG_MOVES.matcher(cmd);
        int cnt = 0;
        while (matchMoves.find()) {
            cnt++;
        }
        if (cnt > 0) {
            engineInfo.halfmoves = cnt;
        }
        if (cmd.startsWith(CMD_POSITION_FEN) || cmd.startsWith(CMD_POSITION_STARTPOS)) {
            engineInfo.setFen(cmd);
        }
    }

    // Dispatch one queued outbound UCI command in exact 10-step protocol precedence.
    private void dispatchNextCommand() {
        String cmd = cmdQueue.peek();
        if (cmd == null) {
            return;
        }

        // 1. Always handle quit first so hung or non-UCI binaries terminate immediately.
        if (CMD_QUIT.equals(cmd)) {
            cmdQueue.poll();
            engineInfo.clear();
            cleanupProcess();
            uciok = false;
            readyok = false;
            waitingReady = false;
            discardOutput = false;
            return;
        }

        // 2. Leave start queued until the previous process has exited.
        if (cmd.startsWith(CMD_START_PREFIX)) {
            return;
        }

        // 3. Send uci and reset handshake/readiness state.
        if (CMD_UCI.equals(cmd)) {
            take_write_and_flush(cmd);
            uciok = false;
            readyok = false;
            waitingReady = false;
            discardOutput = false;
            return;
        }

        // 4. Gate: wait for uciok unless a quit is pending.
        if (!uciok) {
            if (hasPendingQuit()) {
                dropUntilQuit();
            }
            return;
        }

        // 5. Stop current search and discard stale output until readyok.
        if (CMD_STOP.equals(cmd)) {
            take_write_and_flush(cmd);
            discardOutput = true;
            engineInfo.bestmove = "";
            return;
        }

        // 6. Barrier: allow one in-flight isready at a time.
        if (CMD_ISREADY.equals(cmd)) {
            if (waitingReady) {
                if (hasPendingQuit()) {
                    dropUntilQuit();
                }
                return;
            }
            take_write_and_flush(cmd);
            readyok = false;
            waitingReady = true;
            return;
        }

        // 7. Gate: wait for readyok before setoption, position, or go.
        if (!readyok) {
            if (hasPendingQuit()) {
                dropUntilQuit();
            }
            return;
        }

        // 8. setoption runs only when uciok && readyok.
        if (cmd.startsWith(CMD_SETOPTION_PREFIX)) {
            updateMultiPvCount(cmd);
            take_write_and_flush(cmd);
            return;
        }

        // 9. position runs only when uciok && readyok after previous search drained.
        if (cmd.startsWith(CMD_POSITION_PREFIX)) {
            updatePositionState(cmd);
            take_write_and_flush(cmd);
            return;
        }

        // 10. Any remaining command (go, ucinewgame, etc.).
        take_write_and_flush(cmd);
    }

    @Override
    public void run() {
        try { // wrap loop in try/finally for guaranteed cleanup

            while (!Thread.currentThread().isInterrupted()) {

                if (!engineIsOn()) {
                    if (engineProcess != null || engineInput != null || engineOutput != null) {
                        cleanupProcess();
                    }
                    // Block on cmdQueue while idle instead of busy-sleeping at 1 ms.
                    try {
                        String cmd = cmdQueue.poll(IDLE_POLL_MS, TimeUnit.MILLISECONDS);
                        if (cmd != null && cmd.startsWith(CMD_START_PREFIX)) {
                            startEngineProcess(cmd.substring(CMD_START_PREFIX.length()));
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                    continue;
                }

                // Loop at ~1000 Hz only while an engine process is running.
                try {
                    Thread.sleep(ACTIVE_SLEEP_MS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt(); // restore interrupt flag
                    break;
                }

                // Process engine output
                if (engineOutput != null) {
                    int linesRead = 0;
                    try {
                        while (engineOutput != null && engineOutput.ready() && linesRead < MAX_LINES_PER_TICK) {
                            String line = engineOutput.readLine();
                            if (line == null) {
                                closeQuietly(engineOutput);
                                engineOutput = null;
                                closeQuietly(engineInput);
                                engineInput = null;
                                break;
                            }
                            processOutputLine(line);
                            linesRead++;
                        }
                    } catch (IOException e) {
                        e.printStackTrace();
                    }
                }

                if (engineIsOn() && !cmdQueue.isEmpty()) {
                    dispatchNextCommand();
                }

                // Emit periodic INFO and non-empty BESTMOVE updates only when active and not discarding.
                if (engineIsOn() && !discardOutput) {
                    long currentMs = System.currentTimeMillis();
                    if ((currentMs - lastInfoUpdate) > INFO_EMIT_INTERVAL_MS) {
                        try {
                            setSharedString(EVENT_INFO_PREFIX + engineInfo.toHtml());
                        } catch (RuntimeException ignored) {
                        }
                        lastInfoUpdate = currentMs;
                    }

                    // Periodically re-emit non-empty bestmove while not discarding stopped search output.
                    if ((currentMs - lastBestmoveUpdate) > BESTMOVE_EMIT_INTERVAL_MS) {
                        if (!engineInfo.bestmove.isEmpty()) {
                            try {
                                setSharedString(engineInfo.bestmove);
                            } catch (RuntimeException ignored) {
                            }
                        }
                        lastBestmoveUpdate = currentMs;
                    }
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