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
import org.asdfjkl.jfxchess.lib.PlayerDirectory;
import org.asdfjkl.jfxchess.lib.ProgressListener;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import java.awt.Component;
import java.util.function.Consumer;

// Builds a database PlayerDirectory off the EDT with progress and cancellation support.
public class PlayerDirectoryWorker extends SwingWorker<PlayerDirectory, Void> {

    private static final int PROGRESS_MIN = 0;
    private static final int PROGRESS_MAX = 100;

    private final ChessDatabase database;
    private final Component parentComponent;
    private final Consumer<PlayerDirectory> onSuccess;

    public PlayerDirectoryWorker(ChessDatabase database,
                                 Component parentComponent,
                                 Consumer<PlayerDirectory> onSuccess) {
        this.database = database;
        this.parentComponent = parentComponent;
        this.onSuccess = onSuccess;
    }

    @Override
    protected PlayerDirectory doInBackground() {
        if (database == null || !database.isOpen()) {
            return null;
        }
        return database.scanPlayers(new ProgressListener() {
            @Override
            public void onProgress(int percent) {
                setProgress(Math.max(PROGRESS_MIN, Math.min(PROGRESS_MAX, percent)));
            }

            @Override
            public boolean isCancelled() {
                return PlayerDirectoryWorker.this.isCancelled();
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
            PlayerDirectory dir = get();
            if (dir != null && onSuccess != null) {
                onSuccess.accept(dir);
            }
        } catch (Exception ex) {
            ex.printStackTrace();
            Throwable cause = (ex.getCause() != null) ? ex.getCause() : ex;
            JOptionPane.showMessageDialog(
                    parentComponent,
                    "Error scanning players: " + cause.getMessage(),
                    "Player Report",
                    JOptionPane.ERROR_MESSAGE
            );
        }
    }
}
