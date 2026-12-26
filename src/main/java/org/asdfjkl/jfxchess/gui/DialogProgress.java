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
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

public class DialogProgress extends JDialog {

    private static final int PROGRESS_MIN = 0;
    private static final int PROGRESS_MAX = 100;
    private static final String CANCEL_LABEL = I18n.tr("common.cancel");
    private static final String CANCELLING_TEXT = I18n.tr("progress.cancelling");
    private static final String PROP_PROGRESS = "progress";
    private static final String PROP_STATE = "state";

    private final JProgressBar progressBar = new JProgressBar(PROGRESS_MIN, PROGRESS_MAX);
    private final JButton cancelButton = new JButton(CANCEL_LABEL);
    private final SwingWorker<?, ?> worker;
    private boolean workerDone;
    private boolean cancelRequested;

    public DialogProgress(JFrame parent, SwingWorker<?, ?> worker, String windowTitle) {
        super(parent, windowTitle, true);
        this.worker = worker;

        initUI();
        bindWorker(worker);
    }

    public DialogProgress(Window parent, SwingWorker<?, ?> worker, String windowTitle) {
        super(parent, windowTitle, ModalityType.APPLICATION_MODAL);
        this.worker = worker;

        initUI();
        bindWorker(worker);
    }

    private void initUI() {
        setLayout(new BorderLayout());

        // ---- Main content panel with padding ----
        JPanel content = new JPanel();
        content.setLayout(new BorderLayout(10, 10));
        content.setBorder(BorderFactory.createEmptyBorder(15, 15, 10, 15));

        // ---- Progress bar ----
        progressBar.setStringPainted(true);
        progressBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Color.GRAY),
                BorderFactory.createEmptyBorder(2, 2, 2, 2)
        ));

        // Stack label + progress bar
        JPanel centerPanel = new JPanel(new BorderLayout(5, 5));
        centerPanel.add(progressBar, BorderLayout.CENTER);

        content.add(centerPanel, BorderLayout.CENTER);

        // ---- Button panel (Windows-style centered button) ----
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.CENTER));
        cancelButton.setPreferredSize(new Dimension(90, 26)); // small fixed width
        cancelButton.addActionListener(e -> requestCancel());
        buttonPanel.add(cancelButton);

        // subtle top separator like native dialogs
        buttonPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(220, 220, 220)),
                BorderFactory.createEmptyBorder(10, 0, 5, 0)
        ));

        add(content, BorderLayout.CENTER);
        add(buttonPanel, BorderLayout.SOUTH);

        pack();
        setResizable(false);
        setLocationRelativeTo(getParent());
    }

    private void bindWorker(SwingWorker<?, ?> targetWorker) {
        setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                requestCancel();
            }
        });

        if (targetWorker == null || targetWorker.isDone()) {
            workerDone = true;
            dispose();
            return;
        }

        targetWorker.addPropertyChangeListener(evt -> {
            if (PROP_PROGRESS.equals(evt.getPropertyName())) {
                progressBar.setValue((Integer) evt.getNewValue());
            } else if (PROP_STATE.equals(evt.getPropertyName())) {
                if (evt.getNewValue() == SwingWorker.StateValue.DONE) {
                    workerDone = true;
                    dispose();
                }
            }
        });
    }

    @Override
    public void setVisible(boolean visible) {
        // Avoid blocking modally forever if the worker already finished before show.
        if (visible && (workerDone || worker == null || worker.isDone())) {
            workerDone = true;
            dispose();
            return;
        }
        super.setVisible(visible);
    }

    // Cancel cooperatively without interrupting shared FileChannels; dispose on state=DONE.
    private void requestCancel() {
        if (cancelRequested) {
            return;
        }
        cancelRequested = true;
        cancelButton.setEnabled(false);
        progressBar.setString(CANCELLING_TEXT);

        if (workerDone || worker == null) {
            dispose();
            return;
        }

        boolean wasPending = (worker.getState() == SwingWorker.StateValue.PENDING);
        worker.cancel(false);

        // A worker cancelled before starting never enters call() or fires state=DONE.
        if (wasPending) {
            workerDone = true;
            dispose();
        }
    }
}