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
import org.asdfjkl.jfxchess.lib.ProgressListener;

import javax.swing.*;
import java.io.PrintWriter;
import java.io.StringWriter;

public class ChessReplaceGameWorker extends SwingWorker<String, Integer> {

    private static final String RESULT_SUCCESS = "SUCCESS";
    private static final String RESULT_CANCELLED = "CANCELLED";
    private static final int PROGRESS_COMPLETE = 100;

    private final ChessDatabase database;
    private final Game newGame;
    private final GameInfo currentGameInfo;
    private final ChessReplaceListener listener;

    public ChessReplaceGameWorker(ChessDatabase database,
                                  Game newGame,
                                  GameInfo currentGameInfo,
                                  ChessReplaceListener listener) {
        this.database = database;
        this.newGame = newGame;
        this.currentGameInfo = currentGameInfo;
        this.listener = listener;
    }

    @Override
    protected String doInBackground() {
        try {
            if (database == null || isCancelled()) {
                return RESULT_CANCELLED;
            }
            database.replaceGame(newGame, currentGameInfo, new ProgressListener() {
                @Override
                public void onProgress(int percent) {
                    setProgress(percent);
                }

                @Override
                public boolean isCancelled() {
                    return ChessReplaceGameWorker.this.isCancelled();
                }
            });
            setProgress(PROGRESS_COMPLETE);
            return RESULT_SUCCESS;
        } catch (Exception e) {
            return stackTraceToString(e);
        }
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
        // Pass explicit CANCELLED token before calling get() so CancellationException never leaks.
        if (isCancelled()) {
            listener.onReplaceFinished(RESULT_CANCELLED);
            return;
        }
        try {
            listener.onReplaceFinished(get());
        } catch (Exception e) {
            listener.onReplaceFinished(stackTraceToString(e));
        }
    }

    private String stackTraceToString(Throwable t) {
        StringWriter sw = new StringWriter();
        t.printStackTrace(new PrintWriter(sw));
        return sw.toString();
    }
}
