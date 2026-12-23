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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Shared player-directory aggregation and date/Elo normalization helpers for databases.
final class PlayerDirectoryScanner {

    static final int MIN_VALID_ELO = 100;
    static final int MAX_VALID_ELO = 3500;
    private static final int CANCEL_POLL_STRIDE = 256;
    private static final int PROGRESS_STRIDE = 4096;
    private static final int DATE_YEAR_SHIFT = 9;
    private static final int DATE_MONTH_SHIFT = 5;
    private static final int MAX_MONTH = 12;
    private static final int MAX_DAY = 31;
    private static final int MIN_VALID_YEAR = 1000;
    private static final int MAX_VALID_YEAR = 2999;

    private static final class NameAcc {
        int games;
        int peakElo;
        int latestElo;
        int lastDate;
        int latestEloDate;
    }

    private PlayerDirectoryScanner() {
    }

    static boolean isValidElo(int elo) {
        return elo >= MIN_VALID_ELO && elo <= MAX_VALID_ELO;
    }

    static int parseValidElo(String raw) {
        if (raw == null || raw.isBlank()) {
            return 0;
        }
        try {
            int val = Integer.parseInt(raw.trim());
            return isValidElo(val) ? val : 0;
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    // Pack YYYY.MM.DD (tolerant of '?' or '-') into sortable int: (year << 9) | (month << 5) | day.
    static int packDateString(String raw) {
        if (raw == null || raw.length() < 4) {
            return 0;
        }
        String s = raw.trim().replace('-', '.');
        String[] parts = s.split("\\.");
        int year = parseDatePart(parts, 0, MIN_VALID_YEAR, MAX_VALID_YEAR);
        if (year <= 0) {
            return 0;
        }
        int month = parseDatePart(parts, 1, 1, MAX_MONTH);
        int day = parseDatePart(parts, 2, 1, MAX_DAY);
        return (year << DATE_YEAR_SHIFT) | (month << DATE_MONTH_SHIFT) | day;
    }

    static int extractYear(int packedDate) {
        if (packedDate <= 0) {
            return 0;
        }
        int year = packedDate >>> DATE_YEAR_SHIFT;
        if (year < MIN_VALID_YEAR || year > MAX_VALID_YEAR) {
            return 0;
        }
        return year;
    }

    static PlayerDirectory scanByNames(List<GameInfo> games,
                                       long revision,
                                       ProgressListener listener) {
        Map<String, NameAcc> map = new HashMap<>();
        int total = games.size();

        for (int i = 0; i < total; i++) {
            if ((i % CANCEL_POLL_STRIDE) == 0 && listener != null && listener.isCancelled()) {
                return new PlayerDirectory(revision, List.of());
            }
            if ((i % PROGRESS_STRIDE) == 0 && listener != null && total > 0) {
                listener.onProgress((int) (((long) i * 100L) / total));
            }

            GameInfo g = games.get(i);
            int packedDate = packDateString(g.getDate());
            recordName(map, g.getWhite(), parseValidElo(g.getWhiteElo()), packedDate);
            recordName(map, g.getBlack(), parseValidElo(g.getBlackElo()), packedDate);
        }

        ArrayList<PlayerSummary> rows = new ArrayList<>(map.size());
        int rowIdx = 0;
        for (Map.Entry<String, NameAcc> me : map.entrySet()) {
            if ((rowIdx % CANCEL_POLL_STRIDE) == 0 && listener != null && listener.isCancelled()) {
                return new PlayerDirectory(revision, List.of());
            }
            rowIdx++;
            NameAcc acc = me.getValue();
            rows.add(new PlayerSummary(
                    PlayerSummary.NO_PLAYER_ID,
                    me.getKey(),
                    acc.games,
                    acc.peakElo,
                    acc.latestElo,
                    extractYear(acc.lastDate)
            ));
        }

        if (listener != null && !listener.isCancelled()) {
            listener.onProgress(100);
        }
        return new PlayerDirectory(revision, rows);
    }

    static List<GameInfo> filterByNames(List<GameInfo> games, List<PlayerSummary> targets) {
        Set<String> names = collectTargetNames(targets);
        if (names.isEmpty()) {
            return new ArrayList<>();
        }

        ArrayList<GameInfo> hits = new ArrayList<>();
        for (int i = 0; i < games.size(); i++) {
            GameInfo g = games.get(i);
            if (matchesName(g.getWhite(), names) || matchesName(g.getBlack(), names)) {
                hits.add(g);
            }
        }
        return hits;
    }

    static Set<String> collectTargetNames(List<PlayerSummary> targets) {
        Set<String> names = new HashSet<>();
        if (targets == null) {
            return names;
        }
        for (PlayerSummary target : targets) {
            if (target != null && !target.getName().isBlank()) {
                names.add(target.getName().trim());
            }
        }
        return names;
    }

    static boolean[] buildIdMask(List<PlayerSummary> targets, int maxIdExclusive) {
        if (targets == null || maxIdExclusive <= 0) {
            return null;
        }
        boolean[] mask = null;
        for (PlayerSummary target : targets) {
            if (target == null) {
                continue;
            }
            int id = target.getPlayerId();
            if (id >= 0 && id < maxIdExclusive) {
                if (mask == null) {
                    mask = new boolean[maxIdExclusive];
                }
                mask[id] = true;
            }
        }
        return mask;
    }

    static boolean isBlankPlayer(String name) {
        if (name == null) {
            return true;
        }
        String trimmed = name.trim();
        return trimmed.isEmpty() || "?".equals(trimmed);
    }

    static void updateIndexedStats(int id,
                                   int elo,
                                   int packedDate,
                                   int[] counts,
                                   int[] peakElos,
                                   int[] latestElos,
                                   int[] latestEloDates,
                                   int[] lastDates) {
        if (id < 0 || id >= counts.length) {
            return;
        }
        counts[id]++;
        if (packedDate > lastDates[id]) {
            lastDates[id] = packedDate;
        }
        if (isValidElo(elo)) {
            if (elo > peakElos[id]) {
                peakElos[id] = elo;
            }
            if (packedDate >= latestEloDates[id]) {
                latestEloDates[id] = packedDate;
                latestElos[id] = elo;
            }
        }
    }

    private static void recordName(Map<String, NameAcc> map,
                                   String rawName,
                                   int elo,
                                   int packedDate) {
        if (isBlankPlayer(rawName)) {
            return;
        }
        String name = rawName.trim();
        NameAcc acc = map.get(name);
        if (acc == null) {
            acc = new NameAcc();
            map.put(name, acc);
        }
        acc.games++;
        if (packedDate > acc.lastDate) {
            acc.lastDate = packedDate;
        }
        if (elo > 0) {
            if (elo > acc.peakElo) {
                acc.peakElo = elo;
            }
            if (packedDate >= acc.latestEloDate) {
                acc.latestEloDate = packedDate;
                acc.latestElo = elo;
            }
        }
    }

    private static boolean matchesName(String raw, Set<String> names) {
        if (raw == null || raw.isBlank()) {
            return false;
        }
        return names.contains(raw.trim());
    }

    private static int parseDatePart(String[] parts, int idx, int min, int max) {
        if (idx >= parts.length) {
            return 0;
        }
        String p = parts[idx].trim();
        if (p.isEmpty() || p.indexOf('?') >= 0) {
            return 0;
        }
        try {
            int val = Integer.parseInt(p);
            return (val >= min && val <= max) ? val : 0;
        } catch (NumberFormatException ex) {
            return 0;
        }
    }
}
