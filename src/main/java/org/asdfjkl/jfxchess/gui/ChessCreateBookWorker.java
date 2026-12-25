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
import org.asdfjkl.jfxchess.lib.BookBuildResult;
import org.asdfjkl.jfxchess.lib.ChessDatabase;
import org.asdfjkl.jfxchess.lib.GameInfo;
import org.asdfjkl.jfxchess.lib.PolyglotExtBuilder;
import org.asdfjkl.jfxchess.lib.ProgressListener;

import javax.swing.*;
import java.awt.*;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

// Builds an extended Polyglot opening book off-EDT and reports progress to DialogProgress.
public class ChessCreateBookWorker extends SwingWorker<BookBuildResult, Void> {

    private static final int PROGRESS_MIN = 0;
    private static final int PROGRESS_MAX = 100;

    private final ChessDatabase sourceDatabase;
    private final List<GameInfo> games;
    private final Path targetPath;
    private final BookBuildOptions options;
    private final Component parentComponent;
    private final Consumer<BookBuildResult> onSuccess;

    public ChessCreateBookWorker(ChessDatabase sourceDatabase,
                                 List<GameInfo> games,
                                 Path targetPath,
                                 BookBuildOptions options,
                                 Component parentComponent,
                                 Consumer<BookBuildResult> onSuccess) {
        this.sourceDatabase = sourceDatabase;
        // Callers pass an owned snapshot list; avoid copying millions of GameInfo refs.
        this.games = (games != null) ? games : new ArrayList<>();
        this.targetPath = targetPath;
        this.options = options;
        this.parentComponent = parentComponent;
        this.onSuccess = onSuccess;
    }

    @Override
    protected BookBuildResult doInBackground() throws Exception {
        if (sourceDatabase == null || targetPath == null || options == null) {
            return null;
        }

        return PolyglotExtBuilder.build(
                sourceDatabase,
                games,
                targetPath,
                options,
                new ProgressListener() {
                    @Override
                    public void onProgress(int percent) {
                        int clamped = Math.max(PROGRESS_MIN, Math.min(PROGRESS_MAX, percent));
                        setProgress(clamped);
                    }

                    @Override
                    public boolean isCancelled() {
                        return ChessCreateBookWorker.this.isCancelled();
                    }
                }
        );
    }

    @Override
    protected void done() {
        // Defer callbacks and dialogs so queued state=DONE disposes DialogProgress first.
        SwingUtilities.invokeLater(this::finishOnEdt);
    }

    private void finishOnEdt() {
        if (isCancelled()) {
            return;
        }

        try {
            BookBuildResult result = get();
            if (result != null && !result.isCancelled() && onSuccess != null) {
                onSuccess.accept(result);
            }
        } catch (Exception e) {
            e.printStackTrace();
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            JOptionPane.showMessageDialog(
                    parentComponent,
                    I18n.tr("pgn.t10.error.create.book"),
                    I18n.tr("common.error"),
                    JOptionPane.ERROR_MESSAGE
            );
        }
    }
}
