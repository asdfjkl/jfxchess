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
import org.asdfjkl.jfxchess.lib.Game;
import org.asdfjkl.jfxchess.lib.GameInfo;

import javax.swing.*;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

public class ChessSaveGameWorker extends SwingWorker<GameInfo, Integer> {

    private static final int PROGRESS_START = 50;
    private static final int PROGRESS_COMPLETE = 100;

    private final ChessDatabase database;
    private final Game game;
    private final ChessSaveListener listener;
    private final AtomicBoolean delivered = new AtomicBoolean(false);
    private volatile GameInfo savedInfo;

    public ChessSaveGameWorker(ChessDatabase database, Game game, ChessSaveListener listener) {
        this.database = database;
        this.game = game;
        this.listener = listener;
    }

    @Override
    protected GameInfo doInBackground() throws Exception {
        if (database == null) {
            throw new IOException(I18n.tr("pgn.error.no.database.open"));
        }
        if (isCancelled()) {
            return null;
        }
        setProgress(PROGRESS_START);
        GameInfo info = database.appendGame(game);
        savedInfo = info;

        // Cancel during appendGame() fired done() early; redeliver committed info.
        if (isCancelled()) {
            SwingUtilities.invokeLater(this::finishOnEdt);
        }
        setProgress(PROGRESS_COMPLETE);
        return info;
    }

    @Override
    protected void done() {
        // Defer callbacks so queued state=DONE disposes DialogProgress first.
        SwingUtilities.invokeLater(this::finishOnEdt);
    }

    private void finishOnEdt() {
        if (listener == null) {
            return;
        }
        // Deliver committed GameInfo even if cancel arrived after appendGame() wrote to disk.
        GameInfo committed = savedInfo;
        if (committed != null) {
            if (delivered.compareAndSet(false, true)) {
                listener.onSaveFinished(committed, null);
            }
            return;
        }
        if (isCancelled() || !delivered.compareAndSet(false, true)) {
            return;
        }
        try {
            GameInfo info = get();
            listener.onSaveFinished(info, null);
        } catch (Exception e) {
            listener.onSaveFinished(null, e);
        }
    }
}
