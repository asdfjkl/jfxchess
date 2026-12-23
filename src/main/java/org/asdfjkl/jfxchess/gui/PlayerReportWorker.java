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

import org.asdfjkl.jfxchess.lib.ChessDatabase;
import org.asdfjkl.jfxchess.lib.PlayerReport;
import org.asdfjkl.jfxchess.lib.PlayerReportBuilder;
import org.asdfjkl.jfxchess.lib.PlayerSummary;
import org.asdfjkl.jfxchess.lib.ProgressListener;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import java.awt.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

// Generates a PlayerReport (stats + embedded books) off the EDT with progress reporting.
public class PlayerReportWorker extends SwingWorker<PlayerReport, Void> {

    private static final int PROGRESS_MIN = 0;
    private static final int PROGRESS_MAX = 100;

    private final ChessDatabase database;
    private final List<PlayerSummary> targets;
    private final int bookMaxPlies;
    private final Component parentComponent;
    private final Consumer<PlayerReport> onSuccess;

    public PlayerReportWorker(ChessDatabase database,
                              List<PlayerSummary> targets,
                              int bookMaxPlies,
                              Component parentComponent,
                              Consumer<PlayerReport> onSuccess) {
        this.database = database;
        this.targets = new ArrayList<>(targets);
        this.bookMaxPlies = bookMaxPlies;
        this.parentComponent = parentComponent;
        this.onSuccess = onSuccess;
    }

    @Override
    protected PlayerReport doInBackground() throws Exception {
        if (database == null || !database.isOpen() || targets.isEmpty()) {
            return null;
        }
        return PlayerReportBuilder.build(database, targets, bookMaxPlies, new ProgressListener() {
            @Override
            public void onProgress(int percent) {
                setProgress(Math.max(PROGRESS_MIN, Math.min(PROGRESS_MAX, percent)));
            }

            @Override
            public boolean isCancelled() {
                return PlayerReportWorker.this.isCancelled();
            }
        });
    }

    @Override
    protected void done() {
        // Defer callbacks so queued state=DONE disposes DialogProgress first.
        SwingUtilities.invokeLater(this::finishOnEdt);
    }

    private void finishOnEdt() {
        if (isCancelled()) {
            return;
        }
        try {
            PlayerReport report = get();
            if (report != null && onSuccess != null) {
                onSuccess.accept(report);
            }
        } catch (Exception ex) {
            ex.printStackTrace();
            Throwable cause = (ex.getCause() != null) ? ex.getCause() : ex;
            JOptionPane.showMessageDialog(
                    parentComponent,
                    "Error generating player report: " + cause.getMessage(),
                    "Player Report",
                    JOptionPane.ERROR_MESSAGE
            );
        }
    }
}
