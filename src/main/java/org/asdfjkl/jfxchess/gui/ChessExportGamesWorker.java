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
import org.asdfjkl.jfxchess.lib.GameInfo;
import org.asdfjkl.jfxchess.lib.ProgressListener;

import javax.swing.*;
import java.awt.*;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

// Exports games from an open source database into a newly created target file off-EDT.
public class ChessExportGamesWorker extends SwingWorker<Void, Integer> {

    private static final int PROGRESS_MIN = 0;
    private static final int PROGRESS_MAX = 100;

    private final ChessDatabase sourceDatabase;
    private final String targetFilename;
    private final List<GameInfo> gamesToExport;
    private final Component parentComponent;

    public ChessExportGamesWorker(ChessDatabase sourceDatabase,
                                  String targetFilename,
                                  List<GameInfo> gamesToExport,
                                  Component parentComponent) {
        this.sourceDatabase = sourceDatabase;
        this.targetFilename = targetFilename;
        this.gamesToExport = gamesToExport != null ? new ArrayList<>(gamesToExport) : new ArrayList<>();
        this.parentComponent = parentComponent;
    }

    @Override
    protected Void doInBackground() throws Exception {
        if (sourceDatabase == null || targetFilename == null || targetFilename.isBlank()) {
            return null;
        }

        ChessDatabase targetDatabase = null;
        try {
            targetDatabase = ChessDatabase.createDatabase(targetFilename);
            targetDatabase.importGames(sourceDatabase, gamesToExport, new ProgressListener() {
                @Override
                public void onProgress(int percent) {
                    int clamped = Math.max(PROGRESS_MIN, Math.min(PROGRESS_MAX, percent));
                    setProgress(clamped);
                }

                @Override
                public boolean isCancelled() {
                    return ChessExportGamesWorker.this.isCancelled();
                }
            });
        } finally {
            if (targetDatabase != null) {
                try {
                    targetDatabase.close();
                } catch (IOException ignored) {
                }
            }
        }
        return null;
    }

    @Override
    protected void done() {
        // Defer error dialog so queued state=DONE disposes DialogProgress first.
        SwingUtilities.invokeLater(this::finishOnEdt);
    }

    private void finishOnEdt() {
        try {
            if (!isCancelled()) {
                get();
            }
        } catch (Exception e) {
            e.printStackTrace();
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            JOptionPane.showMessageDialog(parentComponent,
                    I18n.tr("pgn.t10.error.export.games"),
                    I18n.tr("common.error"),
                    JOptionPane.ERROR_MESSAGE);
        }
    }
}
