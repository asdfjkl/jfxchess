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

public class DialogGameAnalysis extends JDialog {

    private static final int MIN_SECS_PER_MOVE = 1;
    private static final int MAX_SECS_PER_MOVE = 999;
    private static final int STEP_SECS_PER_MOVE = 1;
    private static final double MIN_THRESHOLD = 0.0;
    private static final double MAX_THRESHOLD = 10.0;
    private static final double STEP_THRESHOLD = 0.1;
    private static final double DEFAULT_THRESHOLD = 0.5;

    private final JSpinner secPerMoveSpinner;
    private final JSpinner thresholdSpinner;

    private final JRadioButton bothBtn;
    private final JRadioButton whiteBtn;
    private final JRadioButton blackBtn;

    private boolean confirmed = false;

    public DialogGameAnalysis(Frame parent, int initialSecsPerMove, double initialThreshold) {
        super(parent, I18n.tr("analysis.title"), true);

        int secsPerMove = Math.max(MIN_SECS_PER_MOVE, Math.min(MAX_SECS_PER_MOVE, initialSecsPerMove));
        double threshold = Double.isFinite(initialThreshold)
                ? Math.max(MIN_THRESHOLD, Math.min(MAX_THRESHOLD, initialThreshold))
                : DEFAULT_THRESHOLD;

        JPanel main = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5,5,5,5);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        // Row 1: Sec(s) per Move
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 0;
        main.add(new JLabel(I18n.tr("analysis.secondsPerMove")), gbc);

        secPerMoveSpinner = new JSpinner(
                new SpinnerNumberModel(secsPerMove, MIN_SECS_PER_MOVE, MAX_SECS_PER_MOVE, STEP_SECS_PER_MOVE));
        gbc.gridx = 1;
        gbc.weightx = 1;
        main.add(secPerMoveSpinner, gbc);

        // Row 2: Threshold
        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.weightx = 0;
        main.add(new JLabel(I18n.tr("analysis.threshold")), gbc);

        thresholdSpinner = new JSpinner(
                new SpinnerNumberModel(threshold, MIN_THRESHOLD, MAX_THRESHOLD, STEP_THRESHOLD));
        gbc.gridx = 1;
        gbc.weightx = 1;
        main.add(thresholdSpinner, gbc);

        // Row 3: Analyze Players (spans both columns)
        bothBtn = new JRadioButton(I18n.tr("common.both"), true);
        whiteBtn = new JRadioButton(I18n.tr("common.white"));
        blackBtn = new JRadioButton(I18n.tr("common.black"));

        ButtonGroup group = new ButtonGroup();
        group.add(bothBtn);
        group.add(whiteBtn);
        group.add(blackBtn);

        JPanel radioPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        radioPanel.add(new JLabel(I18n.tr("analysis.players")));
        radioPanel.add(bothBtn);
        radioPanel.add(whiteBtn);
        radioPanel.add(blackBtn);

        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.gridwidth = 2;
        gbc.weightx = 1;
        main.add(radioPanel, gbc);

        // Buttons panel
        JButton ok = new JButton(I18n.tr("common.ok"));
        JButton cancel = new JButton(I18n.tr("common.cancel"));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(ok);
        buttons.add(cancel);

        ok.addActionListener(e -> {
            confirmed = true;
            dispose();
        });

        cancel.addActionListener(e -> dispose());

        gbc.gridx = 0;
        gbc.gridy = 3;
        gbc.gridwidth = 2;
        main.add(buttons, gbc);

        setContentPane(main);
        pack();
        setLocationRelativeTo(parent);
    }

    public int getSecondsPerMove() {
        return (Integer) secPerMoveSpinner.getValue();
    }

    public double getThreshold() {
        return (Double) thresholdSpinner.getValue();
    }

    public int getSelectedPlayer() {
        if (whiteBtn.isSelected()) return CONSTANTS.IWHITE;
        if (blackBtn.isSelected()) return CONSTANTS.IBLACK;
        return Model_JFXChess.BOTH_PLAYERS;
    }

    public boolean isConfirmed() {
        return confirmed;
    }
}