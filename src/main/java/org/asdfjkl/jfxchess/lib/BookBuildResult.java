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

package org.asdfjkl.jfxchess.lib;

// Summary statistics returned after an extended Polyglot opening book build.
public final class BookBuildResult {

    public enum Status {
        COMPLETED,
        CANCELLED
    }

    private final Status status;
    private final int gamesProcessed;
    private final int positionsWritten;
    private final int entriesWritten;

    public BookBuildResult(Status status,
                           int gamesProcessed,
                           int positionsWritten,
                           int entriesWritten) {
        this.status = status;
        this.gamesProcessed = gamesProcessed;
        this.positionsWritten = positionsWritten;
        this.entriesWritten = entriesWritten;
    }

    public Status getStatus() {
        return status;
    }

    public boolean isCancelled() {
        return status == Status.CANCELLED;
    }

    public int getGamesProcessed() {
        return gamesProcessed;
    }

    public int getPositionsWritten() {
        return positionsWritten;
    }

    public int getEntriesWritten() {
        return entriesWritten;
    }
}
