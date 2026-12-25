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

import org.asdfjkl.jfxchess.lib.Board;
import org.asdfjkl.jfxchess.lib.CONSTANTS;
import org.asdfjkl.jfxchess.lib.ChessDatabase;
import org.asdfjkl.jfxchess.lib.GameInfo;
import org.asdfjkl.jfxchess.lib.ProgressListener;
import org.asdfjkl.jfxchess.lib.SearchPattern;

import javax.swing.SwingUtilities;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

// Serializes LiveView background searches so at most one search runs at a time
// and stale requests cancel cooperatively before publishing results to the EDT.
final class LiveViewCoordinator {

    private static final AtomicInteger THREAD_SEQ = new AtomicInteger(1);

    record LiveViewResult(long generation,
                          long dbRevision,
                          String positionKey,
                          List<GameInfo> games) {
    }

    private final ExecutorService serialExecutor;
    private final AtomicLong generation = new AtomicLong(0L);
    private volatile AtomicBoolean activeCancel = new AtomicBoolean(false);

    LiveViewCoordinator() {
        this.serialExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "liveview-coordinator-" + THREAD_SEQ.getAndIncrement());
            t.setDaemon(true);
            return t;
        });
    }

    long submit(ChessDatabase database,
                Board boardCopy,
                long dbRevision,
                String positionKey,
                Consumer<LiveViewResult> onComplete) {
        long gen = generation.incrementAndGet();
        activeCancel.set(true);

        AtomicBoolean cancelFlag = new AtomicBoolean(false);
        activeCancel = cancelFlag;

        serialExecutor.submit(() -> {
            List<GameInfo> hits = null;
            try {
                if (cancelFlag.get() || gen != generation.get()) {
                    return;
                }
                if (database == null || !database.isOpen() || boardCopy == null) {
                    return;
                }

                SearchPattern pattern = new SearchPattern();
                pattern.setSearchGameData(false);
                pattern.setSearchPosition(true);
                pattern.setSearchBoard(boardCopy);
                int turn = (boardCopy.turn == CONSTANTS.WHITE)
                        ? SearchPattern.TURN_WHITE
                        : SearchPattern.TURN_BLACK;
                pattern.setSearchTurn(turn);

                ProgressListener cancelListener = new ProgressListener() {
                    @Override
                    public void onProgress(int percent) {
                    }

                    @Override
                    public boolean isCancelled() {
                        return cancelFlag.get() || gen != generation.get();
                    }
                };

                hits = database.searchSnapshot(pattern, cancelListener);
            } catch (Throwable t) {
                hits = null;
                if (!(t instanceof Exception)) {
                    throw t;
                }
            } finally {
                // Always notify EDT when not superseded so in-flight UI state clears on error too.
                if (!cancelFlag.get() && gen == generation.get()) {
                    List<GameInfo> finalHits = hits;
                    LiveViewResult result = new LiveViewResult(gen, dbRevision, positionKey, finalHits);
                    SwingUtilities.invokeLater(() -> onComplete.accept(result));
                }
            }
        });

        return gen;
    }

    void cancel() {
        generation.incrementAndGet();
        activeCancel.set(true);
    }

    long getGeneration() {
        return generation.get();
    }

    void shutdown() {
        cancel();
        serialExecutor.shutdownNow();
    }
}
