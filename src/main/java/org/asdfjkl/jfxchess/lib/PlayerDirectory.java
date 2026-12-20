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

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

// Cached, token-searchable directory of players in an open database revision.
public final class PlayerDirectory {

    private final long dbRevision;
    private final List<PlayerSummary> players;
    private final String[] lowerNames;

    public PlayerDirectory(long dbRevision, List<PlayerSummary> rawPlayers) {
        Objects.requireNonNull(rawPlayers, "rawPlayers");
        this.dbRevision = dbRevision;

        ArrayList<PlayerSummary> sorted = new ArrayList<>(rawPlayers);
        sorted.sort(Comparator.comparingInt(PlayerSummary::getGameCount).reversed()
                .thenComparing(PlayerSummary::getName, String.CASE_INSENSITIVE_ORDER));

        this.players = Collections.unmodifiableList(sorted);
        this.lowerNames = new String[sorted.size()];
        for (int i = 0; i < sorted.size(); i++) {
            this.lowerNames[i] = sorted.get(i).getName().toLowerCase(Locale.ROOT);
        }
    }

    public long getDbRevision() {
        return dbRevision;
    }

    public int size() {
        return players.size();
    }

    public List<PlayerSummary> getAll() {
        return players;
    }

    // Match players whose name contains every whitespace/comma-separated token.
    public List<PlayerSummary> filter(String query) {
        if (query == null || query.isBlank()) {
            return players;
        }

        String[] tokens = splitTokens(query);
        if (tokens.length == 0) {
            return players;
        }

        ArrayList<PlayerSummary> hits = new ArrayList<>();
        for (int i = 0; i < lowerNames.length; i++) {
            if (matchesAll(lowerNames[i], tokens)) {
                hits.add(players.get(i));
            }
        }
        return hits;
    }

    private static String[] splitTokens(String query) {
        String normalized = query.toLowerCase(Locale.ROOT).replace(',', ' ').trim();
        if (normalized.isEmpty()) {
            return new String[0];
        }
        return normalized.split("\\s+");
    }

    private static boolean matchesAll(String lowerName, String[] tokens) {
        for (String tok : tokens) {
            if (!tok.isEmpty() && !lowerName.contains(tok)) {
                return false;
            }
        }
        return true;
    }
}
