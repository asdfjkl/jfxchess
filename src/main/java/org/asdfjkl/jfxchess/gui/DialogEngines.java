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

import javax.swing.*;
import javax.swing.event.ListSelectionEvent;
import java.awt.*;
import java.io.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class DialogEngines extends JDialog {

    private static final int INTERNAL_ENGINE_INDEX = 0;
    private static final long UCI_HANDSHAKE_TIMEOUT_MS = 5_000L;
    private static final long QUIT_WAIT_TIMEOUT_MS = 500L;
    private static final long READER_JOIN_GRACE_MS = 200L;
    private static final String UCI_ID_NAME = "id name";
    private static final String UCI_ID_AUTHOR = "id author";
    private static final String UCI_OK = "uciok";

    private final DefaultListModel<Engine> engineListModel;
    private JList<Engine> engineList;
    private JButton btnRemove;
    private JButton btnEdit;
    private JButton btnReset;
    private boolean isConfirmed = false;
    private Engine selectedEngine = null;

    public DialogEngines(Frame parent, ArrayList<Engine> engines, int idxActiveEngine) {
        super(parent, "Chess Engines", true);

        engineListModel = new DefaultListModel<>();
        for (Engine e : engines) {
            engineListModel.addElement(e.makeCopy());
        }

        initUI(idxActiveEngine);
        setSize(300, 350);
        setLocationRelativeTo(parent);
    }

    private void initUI(int idxActiveEngine) {
        setLayout(new BorderLayout(10, 10));

        // ===== CENTER PANEL (2 columns) =====
        JPanel centerPanel = new JPanel(new BorderLayout(10, 10));
        add(centerPanel, BorderLayout.CENTER);

        // LEFT: List
        engineList = new JList<>(engineListModel);
        JScrollPane listScroll = new JScrollPane(engineList);
        centerPanel.add(listScroll, BorderLayout.CENTER);
        engineList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        engineList.addListSelectionListener(e -> {
            listValueChanged(e);
        });

        // RIGHT: Buttons column
        JPanel rightPanel = new JPanel();
        rightPanel.setLayout(new BoxLayout(rightPanel, BoxLayout.Y_AXIS));
        centerPanel.add(rightPanel, BorderLayout.EAST);

        JButton btnAdd = new JButton("Add");
        btnAdd.addActionListener(e -> {
            addEngine();
        });
        btnRemove = new JButton("Remove");
        btnRemove.addActionListener(e -> {
            removeEngine();
        });
        btnEdit = new JButton("Edit Parameters");
        btnEdit.addActionListener(e -> {
            editParameters();
        });
        btnReset = new JButton("Reset Parameters");
        btnReset.addActionListener(e -> {
            resetParameters();
        });

        // Determine max width/height
        Dimension maxSize = btnReset.getPreferredSize();

        maxSize = new Dimension(
                Math.max(Math.max(btnAdd.getPreferredSize().width, btnRemove.getPreferredSize().width),
                        Math.max(btnEdit.getPreferredSize().width, btnReset.getPreferredSize().width)),
                maxSize.height
        );

        // Apply same size to all buttons
        for (JButton b : new JButton[]{btnAdd, btnRemove, btnEdit, btnReset}) {
            b.setPreferredSize(maxSize);
            b.setMaximumSize(maxSize);
            b.setMinimumSize(maxSize);
            b.setAlignmentX(Component.CENTER_ALIGNMENT);
        }


        rightPanel.add(btnAdd);
        rightPanel.add(Box.createVerticalStrut(5));
        rightPanel.add(btnRemove);

        // Expanding space
        rightPanel.add(Box.createVerticalGlue());

        rightPanel.add(btnEdit);
        rightPanel.add(Box.createVerticalStrut(5));
        rightPanel.add(btnReset);

        // ===== BOTTOM: OK / Cancel =====
        JPanel bottomPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton btnOK = new JButton("OK");
        JButton btnCancel = new JButton("Cancel");

        btnOK.addActionListener(e -> {
            isConfirmed = true;
            dispose();
        });
        btnCancel.addActionListener(e -> dispose());

        bottomPanel.add(btnOK);
        bottomPanel.add(btnCancel);

        add(bottomPanel, BorderLayout.SOUTH);

        ((JComponent) getContentPane()).setBorder(BorderFactory.createEmptyBorder(0,10,0,10));

        // Clamp active index into valid bounds and sync buttons for initial selection.
        int size = engineListModel.size();
        if (size == 0) {
            updateSelectionState();
            return;
        }

        int clampedIdx = Math.max(INTERNAL_ENGINE_INDEX, Math.min(idxActiveEngine, size - 1));
        engineList.setSelectedIndex(clampedIdx);
        updateSelectionState();
    }

    public ArrayList<Engine> getEngines() {
        ArrayList<Engine> engines = new ArrayList<>();
        for (int i = 0; i < engineListModel.size(); i++) {
            engines.add(engineListModel.get(i));
        }
        return engines;
    }

    private void editParameters() {
        Engine selected = engineList.getSelectedValue();
        if (selected == null) {
            return;
        }

        DialogEngineOptions dlg = new DialogEngineOptions(this, selected.options);
        dlg.setVisible(true);
        if (dlg.isConfirmed()) {
            selected.options = dlg.getOptions();
        }
    }

    private void resetParameters() {
        Engine selected = engineList.getSelectedValue();
        if (selected == null) {
            return;
        }

        for (EngineOption enOpt : selected.options) {
            enOpt.resetToDefault();
        }
    }

    private void removeEngine() {
        int idx = engineList.getSelectedIndex();
        Engine selected = engineList.getSelectedValue();
        if (selected == null || idx < 0) {
            return;
        }

        engineListModel.remove(idx);
        int size = engineListModel.size();
        if (size > 0) {
            engineList.setSelectedIndex(Math.min(idx, size - 1));
        } else {
            engineList.clearSelection();
        }
        updateSelectionState();
    }

    private void addEngine() {

        JFileChooser fileChooser = FileChooserFactory.create();
        int result = fileChooser.showOpenDialog(this);
        if (result != JFileChooser.APPROVE_OPTION) {
            return;
        }

        File file = fileChooser.getSelectedFile();
        try {
            String path = file.getAbsolutePath();
            Engine engine = probeUciCommand(new String[] { path }, path, UCI_HANDSHAKE_TIMEOUT_MS);

            // Add engine to the engineList and make the list item selected.
            if (engine.getName() != null && !engine.getName().isEmpty()) {
                engineListModel.addElement(engine);
                int idx = engineListModel.indexOf(engine);
                engineList.setSelectedIndex(idx);
            }
        } catch (Exception e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(
                    this,
                    I18n.tr("engine.error.add.failed") + "\n" + e.getMessage(),
                    I18n.tr("engine.error.title"),
                    JOptionPane.ERROR_MESSAGE
            );
        }
    }

    // Spawn engine, send "uci", and read lines until "uciok", EOF, or wall-clock deadline.
    private static Engine probeUciCommand(String[] cmd, String enginePath, long timeoutMs) {
        Process engineProcess = null;
        BufferedWriter bro = null;
        BufferedReader bri = null;
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(true);
            try {
                engineProcess = pb.start();
            } catch (IOException e) {
                throw new RuntimeException(I18n.tr("engine.error.start") + enginePath + " "
                        + e.getClass() + ": " + e.getMessage(), e);
            }

            bro = new BufferedWriter(new OutputStreamWriter(engineProcess.getOutputStream()));
            bri = new BufferedReader(new InputStreamReader(engineProcess.getInputStream()));

            // Send "uci" immediately; pipe buffers input until the engine starts reading.
            try {
                bro.write("uci\n");
                bro.flush();
            } catch (IOException e) {
                if (engineProcess.isAlive()) {
                    throw new RuntimeException(I18n.tr("engine.error.send.uci")
                            + enginePath + " " + e.getClass() + ": " + e.getMessage(), e);
                }
            }

            final BufferedReader readerIn = bri;
            List<String> outputLines = new ArrayList<>();
            AtomicReference<IOException> readError = new AtomicReference<>();
            Thread reader = new Thread(() -> {
                try {
                    String line;
                    while ((line = readerIn.readLine()) != null) {
                        if (UCI_OK.equals(line.trim())) {
                            break;
                        }
                        outputLines.add(line);
                    }
                } catch (IOException e) {
                    readError.set(e);
                }
            }, "uci-option-probe");
            reader.setDaemon(true);
            reader.start();

            long deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
            while (reader.isAlive()) {
                long remainingMs = TimeUnit.NANOSECONDS.toMillis(deadlineNanos - System.nanoTime());
                if (remainingMs <= 0L) {
                    break;
                }
                try {
                    reader.join(remainingMs);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }

            boolean timedOut = reader.isAlive();
            if (timedOut) {
                destroyProcessForcibly(engineProcess);
                try {
                    reader.join(READER_JOIN_GRACE_MS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            } else if (readError.get() != null) {
                IOException io = readError.get();
                throw new RuntimeException(I18n.tr("engine.error.read.commands")
                        + enginePath + " " + io.getClass() + ": " + io.getMessage(), io);
            }

            Engine engine = new Engine();
            engine.setPath(enginePath);
            for (String line : outputLines) {
                if (line.startsWith(UCI_ID_NAME)) {
                    engine.setName(line.substring(UCI_ID_NAME.length()).trim());
                    continue;
                }
                if (line.startsWith(UCI_ID_AUTHOR)) {
                    continue;
                }
                try {
                    EngineOption engineOption = new EngineOption();
                    if (engineOption.parseUciOptionString(line)) {
                        engine.addEngineOption(engineOption);
                    }
                } catch (Exception e) {
                    throw new RuntimeException(I18n.tr("engine.error.parse.option")
                            + line + "  " + e.getClass() + ": " + e.getMessage(), e);
                }
            }

            // Gracefully stop the engine if it is still running.
            if (engineProcess.isAlive()) {
                try {
                    bro.write("stop\n");
                    bro.write("quit\n");
                    bro.flush();
                } catch (IOException ignored) {
                }
                try {
                    boolean finished = engineProcess.waitFor(QUIT_WAIT_TIMEOUT_MS, TimeUnit.MILLISECONDS);
                    if (!finished) {
                        engineProcess.destroy();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }

            return engine;
        } finally {
            closeQuietly(bro);
            closeQuietly(bri);
            destroyProcessForcibly(engineProcess);
        }
    }

    private static void closeQuietly(Closeable closeable) {
        if (closeable == null) {
            return;
        }
        try {
            closeable.close();
        } catch (IOException ignored) {
        }
    }

    private static void destroyProcessForcibly(Process engineProcess) {
        if (engineProcess == null || !engineProcess.isAlive()) {
            return;
        }
        try {
            engineProcess.descendants().forEach(ProcessHandle::destroyForcibly);
        } catch (UnsupportedOperationException ignored) {
        }
        engineProcess.destroyForcibly();
    }

    private void listValueChanged(ListSelectionEvent e) {
        if (e.getValueIsAdjusting()) {
            return;
        }

        updateSelectionState();
    }

    // Keep selectedEngine and Remove/Edit/Reset enabled states synced with list selection.
    private void updateSelectionState() {
        if (engineList.isSelectionEmpty()) {
            selectedEngine = null;
            btnRemove.setEnabled(false);
            btnEdit.setEnabled(false);
            btnReset.setEnabled(false);
            return;
        }

        selectedEngine = engineList.getSelectedValue();
        // Never allow removing or editing parameters of the internal engine at index 0.
        boolean editable = (engineList.getSelectedIndex() != INTERNAL_ENGINE_INDEX);
        btnRemove.setEnabled(editable);
        btnEdit.setEnabled(editable);
        btnReset.setEnabled(editable);
    }

    public boolean isConfirmed() {
        return isConfirmed;
    }

    public Engine getSelectedEngine() {
        // return Stockfish/internal as default, if
        // no selection is made
        if(selectedEngine == null) {
            return engineListModel.get(0);
        } else {
            return selectedEngine;
        }
    }

}
