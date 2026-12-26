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
import java.util.ArrayList;

public class ChessScanWorker extends SwingWorker<ArrayList<GameInfo>, Integer> {

    private final ChessDatabase database;
    private final ChessScanListener listener;

    public ChessScanWorker(ChessDatabase database, ChessScanListener listener) {
        this.database = database;
        this.listener = listener;
    }

    @Override
    protected ArrayList<GameInfo> doInBackground() throws Exception {
        if (database != null) {
            database.scanGames(new ProgressListener() {
                @Override
                public void onProgress(int percent) {
                    setProgress(percent);
                }

                @Override
                public boolean isCancelled() {
                    return ChessScanWorker.this.isCancelled();
                }
            });
            return database.getIndex();
        }
        return new ArrayList<>();
    }

    @Override
    protected void done() {
        // Defer callbacks so queued state=DONE disposes DialogProgress first.
        SwingUtilities.invokeLater(this::finishOnEdt);
    }

    private void finishOnEdt() {
        try {
            if (!isCancelled()) {
                ArrayList<GameInfo> result = get();
                if (listener != null) {
                    listener.onScanFinished(result);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(null,
                    I18n.tr("database.scan.error"),
                    I18n.tr("common.error"),
                    JOptionPane.ERROR_MESSAGE);
        }
    }
}
