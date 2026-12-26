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

import org.asdfjkl.jfxchess.lib.BookBuildOptions;

import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.text.ParseException;

// Modal dialog to configure ply depth and move-frequency filters for opening book creation.
public class DialogCreateBook extends JDialog {

    private static final String DIALOG_TITLE = I18n.tr("dialog.create_book.title");
    private static final int SPINNER_STEP = 1;
    private static final int OUTER_PAD = 10;
    private static final int SECTION_GAP = 8;

    private final JRadioButton rbFullDepth = new JRadioButton(I18n.tr("book.full_database"));
    private final JRadioButton rbFixedPlies = new JRadioButton(I18n.tr("book.limit_depth"));
    private final JSpinner spnMaxPlies = new JSpinner(new SpinnerNumberModel(
            BookBuildOptions.DEFAULT_MAX_PLIES,
            BookBuildOptions.MIN_PLIES,
            BookBuildOptions.MAX_PLIES,
            SPINNER_STEP
    ));

    private final JCheckBox chkMinCount = new JCheckBox(I18n.tr("book.exclude_moves_at_most"), true);
    private final JSpinner spnMinCount = new JSpinner(new SpinnerNumberModel(
            BookBuildOptions.DEFAULT_MIN_COUNT,
            BookBuildOptions.MIN_MOVE_COUNT,
            BookBuildOptions.MAX_MOVE_COUNT,
            SPINNER_STEP
    ));

    private final JCheckBox chkMinPercent = new JCheckBox(I18n.tr("book.exclude_moves_at_most"), false);
    private final JSpinner spnMinPercent = new JSpinner(new SpinnerNumberModel(
            BookBuildOptions.DEFAULT_MIN_PERCENT,
            BookBuildOptions.MIN_MOVE_PERCENT,
            BookBuildOptions.MAX_MOVE_PERCENT,
            SPINNER_STEP
    ));

    private boolean confirmed = false;

    public DialogCreateBook(Window owner) {
        super(owner, DIALOG_TITLE, ModalityType.APPLICATION_MODAL);

        ButtonGroup depthGroup = new ButtonGroup();
        depthGroup.add(rbFullDepth);
        depthGroup.add(rbFixedPlies);
        rbFixedPlies.setSelected(true);

        rbFullDepth.addActionListener(e -> updateEnabled());
        rbFixedPlies.addActionListener(e -> updateEnabled());
        chkMinCount.addActionListener(e -> updateEnabled());
        chkMinPercent.addActionListener(e -> updateEnabled());

        buildUi();
        updateEnabled();
        registerEscape();

        pack();
        setResizable(false);
        setLocationRelativeTo(owner);
    }

    private void buildUi() {
        JPanel depthPanel = buildDepthPanel();
        JPanel filterPanel = buildFilterPanel();

        JPanel centerPanel = new JPanel();
        centerPanel.setLayout(new BoxLayout(centerPanel, BoxLayout.Y_AXIS));
        centerPanel.setBorder(BorderFactory.createEmptyBorder(OUTER_PAD, OUTER_PAD, 0, OUTER_PAD));
        centerPanel.add(depthPanel);
        centerPanel.add(Box.createVerticalStrut(SECTION_GAP));
        centerPanel.add(filterPanel);

        JButton okButton = new JButton(I18n.tr("common.ok"));
        JButton cancelButton = new JButton(I18n.tr("common.cancel"));

        okButton.addActionListener(e -> {
            commitSpinners();
            confirmed = true;
            dispose();
        });
        cancelButton.addActionListener(e -> dispose());

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttonPanel.setBorder(BorderFactory.createEmptyBorder(0, OUTER_PAD, OUTER_PAD, OUTER_PAD));
        buttonPanel.add(okButton);
        buttonPanel.add(cancelButton);

        getRootPane().setDefaultButton(okButton);

        Container content = getContentPane();
        content.setLayout(new BorderLayout(SECTION_GAP, SECTION_GAP));
        content.add(centerPanel, BorderLayout.CENTER);
        content.add(buttonPanel, BorderLayout.SOUTH);
    }

    private JPanel buildDepthPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createTitledBorder(I18n.tr("book.depth")));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 8, 4, 8);
        gbc.anchor = GridBagConstraints.WEST;

        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.gridwidth = 2;
        panel.add(rbFullDepth, gbc);

        gbc.gridy = 1;
        gbc.gridwidth = 1;
        panel.add(rbFixedPlies, gbc);

        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        panel.add(spnMaxPlies, gbc);

        return panel;
    }

    private JPanel buildFilterPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createTitledBorder(I18n.tr("book.move_filters")));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 8, 4, 4);
        gbc.anchor = GridBagConstraints.WEST;

        gbc.gridx = 0;
        gbc.gridy = 0;
        panel.add(chkMinCount, gbc);

        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        panel.add(spnMinCount, gbc);

        gbc.gridx = 2;
        gbc.fill = GridBagConstraints.NONE;
        gbc.insets = new Insets(4, 2, 4, 8);
        panel.add(new JLabel(I18n.tr("common.times")), gbc);

        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.insets = new Insets(4, 8, 4, 4);
        panel.add(chkMinPercent, gbc);

        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        panel.add(spnMinPercent, gbc);

        gbc.gridx = 2;
        gbc.fill = GridBagConstraints.NONE;
        gbc.insets = new Insets(4, 2, 4, 8);
        panel.add(new JLabel("%"), gbc);

        return panel;
    }

    private void updateEnabled() {
        spnMaxPlies.setEnabled(rbFixedPlies.isSelected());
        spnMinCount.setEnabled(chkMinCount.isSelected());
        spnMinPercent.setEnabled(chkMinPercent.isSelected());
    }

    private void commitSpinners() {
        commitSpinner(spnMaxPlies);
        commitSpinner(spnMinCount);
        commitSpinner(spnMinPercent);
    }

    private void commitSpinner(JSpinner spinner) {
        try {
            spinner.commitEdit();
        } catch (ParseException ignored) {
        }
    }

    private void registerEscape() {
        getRootPane().registerKeyboardAction(
                e -> dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW
        );
    }

    public boolean isConfirmed() {
        return confirmed;
    }

    public BookBuildOptions getOptions() {
        BookBuildOptions.DepthMode depthMode = rbFixedPlies.isSelected()
                ? BookBuildOptions.DepthMode.FIXED_PLIES
                : BookBuildOptions.DepthMode.FULL;
        BookBuildOptions.CountFilterMode countMode = chkMinCount.isSelected()
                ? BookBuildOptions.CountFilterMode.EXCLUDE_AT_MOST
                : BookBuildOptions.CountFilterMode.DISABLED;
        BookBuildOptions.PercentFilterMode percentMode = chkMinPercent.isSelected()
                ? BookBuildOptions.PercentFilterMode.EXCLUDE_AT_MOST
                : BookBuildOptions.PercentFilterMode.DISABLED;

        return new BookBuildOptions(
                depthMode,
                (Integer) spnMaxPlies.getValue(),
                countMode,
                (Integer) spnMinCount.getValue(),
                percentMode,
                (Integer) spnMinPercent.getValue()
        );
    }
}
