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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

// Self-contained opening book embedded in PlayerReport for DB-independent .bin export.
public final class EmbeddedOpeningBook {

    public static final int DEFAULT_MAX_PLIES = 40;
    public static final int FULL_GAME_PLIES = Integer.MAX_VALUE;

    private static final char[] PROMO_CHARS = {' ', 'n', 'b', 'r', 'q'};
    private static final int SQUARE_MASK = 0x3F;
    private static final int THREE_BIT_MASK = 0x07;
    private static final int FROM_SHIFT = 6;
    private static final int ROW_SHIFT = 3;
    private static final int PROMO_SHIFT = 12;
    private static final int UCI_MAX_LEN = 5;
    private static final String UCI_WHITE_OO_POLY = "e1h1";
    private static final String UCI_WHITE_OO = "e1g1";
    private static final String UCI_WHITE_OOO_POLY = "e1a1";
    private static final String UCI_WHITE_OOO = "e1c1";
    private static final String UCI_BLACK_OO_POLY = "e8h8";
    private static final String UCI_BLACK_OO = "e8g8";
    private static final String UCI_BLACK_OOO_POLY = "e8a8";
    private static final String UCI_BLACK_OOO = "e8c8";

    private final int maxPlies;
    private final List<Entry> entries;

    public static final class Entry {

        private final long zobrist;
        private final int polyMove;
        private final String uci;
        private final int count;
        private final int whiteWins;
        private final int draws;
        private final int blackWins;
        private final long eloSum;
        private final int eloCount;

        public Entry(long zobrist,
                     int polyMove,
                     String uci,
                     int count,
                     int whiteWins,
                     int draws,
                     int blackWins,
                     long eloSum,
                     int eloCount) {
            this.zobrist = zobrist;
            this.polyMove = polyMove;
            this.uci = (uci != null && !uci.isEmpty()) ? uci : decodePolyUci(polyMove);
            this.count = count;
            this.whiteWins = whiteWins;
            this.draws = draws;
            this.blackWins = blackWins;
            this.eloSum = eloSum;
            this.eloCount = eloCount;
        }

        public long getZobrist() {
            return zobrist;
        }

        public int getPolyMove() {
            return polyMove;
        }

        public String getUci() {
            return uci;
        }

        public int getCount() {
            return count;
        }

        public int getWhiteWins() {
            return whiteWins;
        }

        public int getDraws() {
            return draws;
        }

        public int getBlackWins() {
            return blackWins;
        }

        public long getEloSum() {
            return eloSum;
        }

        public int getEloCount() {
            return eloCount;
        }

        public int getResultCount() {
            return whiteWins + draws + blackWins;
        }
    }

    public EmbeddedOpeningBook(int maxPlies, List<Entry> rawEntries) {
        Objects.requireNonNull(rawEntries, "rawEntries");
        this.maxPlies = maxPlies;

        ArrayList<Entry> sorted = new ArrayList<>(rawEntries);
        sorted.sort((a, b) -> {
            int cmp = Long.compareUnsigned(a.zobrist, b.zobrist);
            if (cmp != 0) {
                return cmp;
            }
            cmp = Integer.compare(b.count, a.count);
            if (cmp != 0) {
                return cmp;
            }
            return Integer.compare(a.polyMove, b.polyMove);
        });
        this.entries = Collections.unmodifiableList(sorted);
    }

    public int getMaxPlies() {
        return maxPlies;
    }

    public List<Entry> getEntries() {
        return entries;
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    public int uniquePositionCount() {
        if (entries.isEmpty()) {
            return 0;
        }
        int unique = 1;
        long prev = entries.get(0).zobrist;
        for (int i = 1; i < entries.size(); i++) {
            long cur = entries.get(i).zobrist;
            if (cur != prev) {
                unique++;
                prev = cur;
            }
        }
        return unique;
    }

    // Format 64-bit unsigned Zobrist as 16-char lowercase hex for lossless JSON encoding.
    public static String toZobristHex(long zobrist) {
        String hex = Long.toHexString(zobrist);
        if (hex.length() == 16) {
            return hex;
        }
        StringBuilder sb = new StringBuilder(16);
        for (int i = hex.length(); i < 16; i++) {
            sb.append('0');
        }
        sb.append(hex);
        return sb.toString();
    }

    public static long parseZobristHex(String hex) {
        return Long.parseUnsignedLong(hex.trim(), 16);
    }

    // Decode 16-bit Polyglot move back into standard UCI string (e.g. e1h1 -> e1g1).
    public static String decodePolyUci(int polyMove) {
        return decodePolyUci(polyMove, null);
    }

    private static String decodePolyUci(int polyMove, Board board) {
        int from = (polyMove >>> FROM_SHIFT) & SQUARE_MASK;
        int fromRow = (from >>> ROW_SHIFT) & THREE_BIT_MASK;
        int fromFile = from & THREE_BIT_MASK;
        int to = polyMove & SQUARE_MASK;
        int toRow = (to >>> ROW_SHIFT) & THREE_BIT_MASK;
        int toFile = to & THREE_BIT_MASK;
        int promo = (polyMove >>> PROMO_SHIFT) & THREE_BIT_MASK;

        StringBuilder sb = new StringBuilder(UCI_MAX_LEN);
        sb.append((char) ('a' + fromFile));
        sb.append((char) ('1' + fromRow));
        sb.append((char) ('a' + toFile));
        sb.append((char) ('1' + toRow));
        if (promo > 0 && promo < PROMO_CHARS.length) {
            sb.append(PROMO_CHARS[promo]);
        }

        return normalizeCastleUci(sb.toString(), board);
    }

    // Rewrite Polyglot king-to-rook castling only when a king occupies e1/e8 (e.g. preserve Qe1-h1).
    private static String normalizeCastleUci(String uci, Board board) {
        if (UCI_WHITE_OO_POLY.equals(uci)
                && (board == null || board.getPieceAt(CONSTANTS.E1) == CONSTANTS.WHITE_KING)) {
            return UCI_WHITE_OO;
        }
        if (UCI_WHITE_OOO_POLY.equals(uci)
                && (board == null || board.getPieceAt(CONSTANTS.E1) == CONSTANTS.WHITE_KING)) {
            return UCI_WHITE_OOO;
        }
        if (UCI_BLACK_OO_POLY.equals(uci)
                && (board == null || board.getPieceAt(CONSTANTS.E8) == CONSTANTS.BLACK_KING)) {
            return UCI_BLACK_OO;
        }
        if (UCI_BLACK_OOO_POLY.equals(uci)
                && (board == null || board.getPieceAt(CONSTANTS.E8) == CONSTANTS.BLACK_KING)) {
            return UCI_BLACK_OOO;
        }
        return uci;
    }

    // Mutable package-private builder used during single-pass report generation.
    static final class Accumulator {

        private static final class AccEntry {
            private final BookEntry stats = new BookEntry();
            private final String uci;

            private AccEntry(int polyMove, String uci) {
                this.stats.move = polyMove;
                this.uci = uci;
            }
        }

        private final int maxPlies;
        private final HashMap<Long, ArrayList<AccEntry>> map = new HashMap<>();

        Accumulator(int maxPlies) {
            this.maxPlies = maxPlies;
        }

        void record(Board board, long zobrist, int polyMove, int resultCode, int moverElo) {
            ArrayList<AccEntry> list = map.get(zobrist);
            if (list == null) {
                list = new ArrayList<>(4);
                map.put(zobrist, list);
            }

            AccEntry acc = findMove(list, polyMove);
            if (acc == null) {
                acc = new AccEntry(polyMove, decodePolyUci(polyMove, board));
                list.add(acc);
            }

            BookEntry entry = acc.stats;
            entry.posCount++;
            if (moverElo > 0) {
                entry.eloSum += moverElo;
                entry.eloCount++;
            }

            if (resultCode == CONSTANTS.RES_WHITE_WINS) {
                entry.whiteWinCount++;
                entry.resultCount++;
            } else if (resultCode == CONSTANTS.RES_DRAW) {
                entry.drawCount++;
                entry.resultCount++;
            } else if (resultCode == CONSTANTS.RES_BLACK_WINS) {
                entry.whiteLossCount++;
                entry.resultCount++;
            }
        }

        EmbeddedOpeningBook build() {
            ArrayList<Entry> out = new ArrayList<>();
            for (Map.Entry<Long, ArrayList<AccEntry>> me : map.entrySet()) {
                long zobrist = me.getKey();
                for (AccEntry acc : me.getValue()) {
                    BookEntry be = acc.stats;
                    out.add(new Entry(
                            zobrist,
                            be.move,
                            acc.uci,
                            be.posCount,
                            be.whiteWinCount,
                            be.drawCount,
                            be.whiteLossCount,
                            be.eloSum,
                            be.eloCount
                    ));
                }
            }
            return new EmbeddedOpeningBook(maxPlies, out);
        }

        private static AccEntry findMove(ArrayList<AccEntry> list, int polyMove) {
            for (int i = 0; i < list.size(); i++) {
                AccEntry candidate = list.get(i);
                if (candidate.stats.move == polyMove) {
                    return candidate;
                }
            }
            return null;
        }
    }
}
