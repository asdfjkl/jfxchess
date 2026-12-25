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
import java.util.concurrent.TimeUnit;

public class DialogEngines extends JDialog {

    private static final int INTERNAL_ENGINE_INDEX = 0;

    private final DefaultListModel<Engine> engineListModel;
    private JList<Engine> engineList;
    private JButton btnRemove;
    private JButton btnEdit;
    private JButton btnReset;
    private boolean isConfirmed = false;
    private Engine selectedEngine = null;

    public DialogEngines(Frame parent, ArrayList<Engine> engines, int idxActiveEngine) {
        super(parent, I18n.tr("engines.title"), true);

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

        JButton btnAdd = new JButton(I18n.tr("engines.add"));
        btnAdd.addActionListener(e -> {
            addEngine();
        });
        btnRemove = new JButton(I18n.tr("engines.remove"));
        btnRemove.addActionListener(e -> {
            removeEngine();
        });
        btnEdit = new JButton(I18n.tr("engines.edit_parameters"));
        btnEdit.addActionListener(e -> {
            editParameters();
        });
        btnReset = new JButton(I18n.tr("engines.reset_parameters"));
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
        JButton btnOK = new JButton(I18n.tr("common.ok"));
        JButton btnCancel = new JButton(I18n.tr("common.cancel"));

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
        if(result == JFileChooser.APPROVE_OPTION) {
            File file = fileChooser.getSelectedFile();


        // This first try-catch block will catch any exception thrown
        // inside and present it as part of a user alert.
        Process engineProcess = null;
        try {
            String line;

            String[] cmd = { file.getAbsolutePath() };
            engineProcess = Runtime.getRuntime().exec(cmd);

            if (!engineProcess.isAlive()) {
                throw new RuntimeException(I18n.tr("engine.error.start") + file.getAbsolutePath() + " ");
            }

            // This is a try-with-resources block (without a catch block).
            // When the execution leaves this block,normally or because of
            // an exception, bre.close(), bri.close() and bro.close() will
            // be called automatically, in that order.
            // Notice that bro.close() unexpectedly also kills the
            // engine-process in some way. So we don't have to do that
            // separately. Possible exceptions during close() will be
            // suppressed. (Previously the engine-process would stay alive
            // if it had been started right and an exception abrupt the
            // code-flow.)
            try (BufferedWriter bro = new BufferedWriter(new OutputStreamWriter(engineProcess.getOutputStream()));
                 BufferedReader bri = new BufferedReader(new InputStreamReader(engineProcess.getInputStream()));
                 BufferedReader bre = new BufferedReader(new InputStreamReader(engineProcess.getErrorStream()))) {

                for (int i = 0; i < 20; i++) {
                    try {
                        Thread.sleep(40);
                    } catch (InterruptedException e) {
                        e.printStackTrace();
                    }
                }

                // Send "uci" to the engine.
                try {
                    bro.write("uci\n");
                    bro.flush();
                } catch (IOException e) {
                    e.printStackTrace();
                    throw new RuntimeException(I18n.tr("engine.error.send.uci")
                            + file.getAbsolutePath()
                            + e.getClass() + ": " + e.getMessage());
                }

                for (int i = 0; i < 20; i++) {
                    try {
                        Thread.sleep(40);
                    } catch (InterruptedException e) {
                        e.printStackTrace();
                    }
                }

                Engine engine = new Engine();
                engine.setPath(file.getAbsolutePath());

                // Read all the engine options.
                try {
                    while (bri.ready()) {
                        line = bri.readLine();
                        if(line.equals("uciok")){
                            // No more options
                            break;
                        }
                        if (line.startsWith("id name")) {
                            engine.setName(line.substring(7).trim());
                            continue;
                        }
                        if(line.startsWith("id author")) {
                            continue;
                        }
                        try {
                            EngineOption engineOption = new EngineOption();
                            boolean parsed = engineOption.parseUciOptionString(line);
                            if (parsed) {
                                engine.addEngineOption(engineOption);
                            }
                        } catch (Exception e) {
                            e.printStackTrace();
                            throw (new RuntimeException(I18n.tr("engine.error.parse.option")
                                    + line + "  " + e.getClass() + ": " + e.getMessage()));
                        }
                    }
                } catch (IOException e) {
                    e.printStackTrace();
                    throw new RuntimeException(I18n.tr("engine.error.read.commands")
                            + file.getAbsolutePath() + " "
                            + e.getClass() + ": " + e.getMessage());
                }

                // Don't know if this is meaningful, but since we have a bre...
                while (bre.ready()) {
                    System.err.println("Error message from engine: " + bre.readLine());
                }

                // Stop the engine
                try {
                    bro.write("stop\n");
                    bro.write("quit\n");
                    bro.flush();
                } catch (IOException e) {
                    e.printStackTrace();
                    throw new RuntimeException(I18n.tr("engine.error.stop.quit")
                            + file.getAbsolutePath() + " "
                            + e.getClass() + ": " + e.getMessage());
                }

                // Wait for engine to quit.
                try {
                    boolean finished = engineProcess.waitFor(500, TimeUnit.MILLISECONDS);
                    if (!finished) {
                        engineProcess.destroy();
                    }
                } catch (InterruptedException e) {
                    e.printStackTrace();
                }

                // Add engine to the engineList and make the list item selected.
                if (engine.getName() != null && !engine.getName().isEmpty()) {
                    engineListModel.addElement(engine);
                    int idx = engineListModel.indexOf(engine);
                    engineList.setSelectedIndex(idx);
                }
            } // end of try-with-resources
        } catch (Exception e) {
            destroyProcessForcibly(engineProcess);
            e.printStackTrace();
            JOptionPane.showMessageDialog(
                    this,
                    I18n.tr("engine.error.add.failed"),
                    I18n.tr("engine.error.title"),
                    JOptionPane.ERROR_MESSAGE
            );
        } finally {
            destroyProcessForcibly(engineProcess);
        }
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
