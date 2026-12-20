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

import java.util.Objects;

// Immutable summary row for one database player entry used in player selection.
public final class PlayerSummary {

    public static final int NO_PLAYER_ID = -1;

    private final int playerId;
    private final String name;
    private final int gameCount;
    private final int peakElo;
    private final int latestElo;
    private final int lastYear;

    public PlayerSummary(int playerId,
                         String name,
                         int gameCount,
                         int peakElo,
                         int latestElo,
                         int lastYear) {
        this.playerId = playerId;
        this.name = Objects.requireNonNull(name, "name");
        this.gameCount = gameCount;
        this.peakElo = peakElo;
        this.latestElo = latestElo;
        this.lastYear = lastYear;
    }

    // Create a lightweight lookup target when opening a report directly from a game row.
    public static PlayerSummary forTarget(int playerId, String name) {
        return new PlayerSummary(playerId, name == null ? "" : name, 0, 0, 0, 0);
    }

    public int getPlayerId() {
        return playerId;
    }

    public String getName() {
        return name;
    }

    public int getGameCount() {
        return gameCount;
    }

    public int getPeakElo() {
        return peakElo;
    }

    public int getLatestElo() {
        return latestElo;
    }

    public int getLastYear() {
        return lastYear;
    }
}
