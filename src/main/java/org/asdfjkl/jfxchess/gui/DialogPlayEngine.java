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

import org.asdfjkl.jfxchess.lib.CONSTANTS;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;

public class DialogPlayEngine extends JDialog {

    private JList<Engine> engineList;
    private JSlider eloSlider;
    private JButton okButton;

    ArrayList<Engine> uciEngines;

    private boolean playerColor = CONSTANTS.WHITE;
    private boolean playInitialPosition = true;
    private int selectedEngineIdx = 0;
    private boolean confirmed = false;
    private int elo = -1;

    public DialogPlayEngine(Frame parent, ArrayList<Engine> engines) {
        super(parent, I18n.tr("dialog.engine.title"), true);

        this.uciEngines = engines;
        if (engines != null && !engines.isEmpty()) {
            this.elo = engines.getFirst().getUciElo();
        }
        buildUI();

        setSize(480, 500);
        setLocationRelativeTo(parent);
    }

    private void buildUI() {

        setLayout(new BorderLayout());

        JPanel mainPanel = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(10, 10, 10, 10);

        // -------- LEFT COLUMN (JList) --------

        DefaultListModel<Engine> model = new DefaultListModel<>();
        for (Engine engine : uciEngines) {
            model.addElement(engine);
        }

        engineList = new JList<>(model);
        engineList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        engineList.setSelectedIndex(0);

        JScrollPane listScroll = new JScrollPane(engineList);

        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 0.1;
        gbc.weighty = 1;
        gbc.fill = GridBagConstraints.BOTH;

        // wider list view for even columns
        engineList.setFixedCellWidth(160);
        listScroll.setPreferredSize(new Dimension(180, 0));
        listScroll.setMinimumSize(new Dimension(180, 0));

        mainPanel.add(listScroll, gbc);

        // -------- RIGHT COLUMN --------

        JPanel middlePanel = new JPanel(new BorderLayout(10,10));

        // Upper part (radio buttons)
        JPanel radioPanel = new JPanel();
        radioPanel.setLayout(new BoxLayout(radioPanel, BoxLayout.Y_AXIS));

        // Group 1
        JPanel sidePanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        sidePanel.setBorder(BorderFactory.createTitledBorder(I18n.tr("dialog.choose_side")));

        JRadioButton white = new JRadioButton(I18n.tr("color.white"), true);
        JRadioButton black = new JRadioButton(I18n.tr("color.black"));

        white.addActionListener(e -> {
            playerColor = CONSTANTS.WHITE;
        });
        black.addActionListener(e -> {
            playerColor = CONSTANTS.BLACK;
        });

        ButtonGroup sideGroup = new ButtonGroup();
        sideGroup.add(white);
        sideGroup.add(black);

        sidePanel.add(white);
        sidePanel.add(black);

        // Group 2
        JPanel startPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        startPanel.setBorder(BorderFactory.createTitledBorder(I18n.tr("dialog.start_from")));

        JRadioButton initial = new JRadioButton(I18n.tr("position.initial"), true);
        JRadioButton current = new JRadioButton(I18n.tr("position.current"));

        initial.addActionListener(e -> {
            playInitialPosition = true;
        });
        current.addActionListener(e -> {
            playInitialPosition = false;
        });

        ButtonGroup startGroup = new ButtonGroup();
        startGroup.add(initial);
        startGroup.add(current);

        startPanel.add(initial);
        startPanel.add(current);

        radioPanel.add(sidePanel);
        radioPanel.add(startPanel);

        // Create slider with clamped bounds so empty lists or odd defaults never throw
        int initMin = 0;
        int initMax = 0;
        int initElo = 0;
        if (!uciEngines.isEmpty()) {
            Engine internalEngine = uciEngines.getFirst();
            initMin = internalEngine.getMinUciElo();
            initMax = Math.max(initMin, internalEngine.getMaxUciElo());
            initElo = Math.max(initMin, Math.min(initMax, internalEngine.getUciElo()));
        }
        eloSlider = new JSlider(JSlider.HORIZONTAL, initMin, initMax, initElo);
        eloSlider.setMajorTickSpacing(200);
        eloSlider.setMinorTickSpacing(10);
        eloSlider.setPaintTicks(true);
        eloSlider.setPaintLabels(false);
        eloSlider.setSnapToTicks(true);
        JLabel eloValueLabel = new JLabel("Elo " + initElo);
        eloValueLabel.setPreferredSize(new Dimension(50, 20));
        // Listen for slider changes
        eloSlider.addChangeListener(e -> {
            int value = eloSlider.getValue();
            eloValueLabel.setText("Elo "+value);
            elo = value;
        });

        // Panel to visually group components ("UCI ELO")
        JPanel uciPanel = new JPanel();
        uciPanel.setBorder(BorderFactory.createTitledBorder(I18n.tr("dialog.strength")));
        uciPanel.setLayout(new BorderLayout());

        uciPanel.add(eloSlider, BorderLayout.CENTER);
        uciPanel.add(eloValueLabel, BorderLayout.EAST);

        radioPanel.add(uciPanel, BorderLayout.NORTH);

        middlePanel.add(radioPanel, BorderLayout.NORTH);

        gbc.gridx = 1;
        gbc.weightx = 0.9;

        mainPanel.add(middlePanel, gbc);

        add(mainPanel, BorderLayout.CENTER);

        // -------- BUTTONS --------

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));

        okButton = new JButton(I18n.tr("common.ok"));
        JButton cancel = new JButton(I18n.tr("common.cancel"));

        okButton.addActionListener(e -> {
            confirmed = true;
        });

        cancel.addActionListener(e -> dispose());
        okButton.addActionListener(e -> {
            dispose();
        });

        buttonPanel.add(okButton);
        buttonPanel.add(cancel);

        add(buttonPanel, BorderLayout.SOUTH);

        // -------- LISTENER --------

        engineList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateOpponent(engineList.getSelectedIndex());

            }
        });

        updateOpponent(engineList.getSelectedIndex());

        // select default engine
        engineList.setSelectedIndex(0);
    }

    private void updateOpponent(int index) {

        // Ctrl+click deselection yields -1: nothing to play against
        if (index < 0 || index >= uciEngines.size()) {
            okButton.setEnabled(false);
            return;
        }
        okButton.setEnabled(true);

        selectedEngineIdx = index;
        Engine selectedEngine = uciEngines.get(index);
        if (!selectedEngine.supportsUciLimitStrength()) {
            eloSlider.setEnabled(false);
        } else {
            eloSlider.setEnabled(true);
            int minElo = selectedEngine.getMinUciElo();
            int maxElo = Math.max(minElo, selectedEngine.getMaxUciElo());
            int curElo = Math.max(minElo, Math.min(maxElo, selectedEngine.getUciElo()));
            eloSlider.setMinimum(minElo);
            eloSlider.setMaximum(maxElo);
            eloSlider.setValue(curElo);
        }

        // Slider listener fires only on change; sync Elo without dragging
        elo = selectedEngine.getUciElo();
    }

    public boolean getPlayerColor() {
        return playerColor;
    }

    public boolean getPlayInitialPosition() {
        return playInitialPosition;
    }

    public int getSelectedEngineIdx() {
        return selectedEngineIdx;
    }

    public int getElo() {
        return elo;
    }

    public boolean isConfirmed() {
        return confirmed;
    }

}
