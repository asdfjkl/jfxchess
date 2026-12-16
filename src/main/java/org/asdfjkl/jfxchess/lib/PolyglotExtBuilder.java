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

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

// Builds JFXChess 18-byte extended Polyglot (.bin) opening books from a ChessDatabase.
public final class PolyglotExtBuilder {

    public static final int ENTRY_SIZE_BYTES = 18;
    public static final String BIN_EXTENSION = ".bin";

    private static final int IO_BUFFER_BYTES = 65536;
    private static final int WRITE_CANCEL_INTERVAL = 4096;
    private static final int MAX_PERCENT = 100;
    private static final int MAX_ELO = 32767;

    private static final int PROGRESS_SWEEP_END = 80;
    private static final int PROGRESS_FILTER_END = 85;
    private static final int PROGRESS_SORT_END = 90;
    private static final int PROGRESS_WRITE_RANGE = 10;
    private static final int PROGRESS_DONE = 100;

    private static final int PROMO_KNIGHT = 1;
    private static final int PROMO_BISHOP = 2;
    private static final int PROMO_ROOK = 3;
    private static final int PROMO_QUEEN = 4;
    private static final int POLY_ROW_SHIFT = 3;
    private static final int POLY_FROM_FILE_SHIFT = 6;
    private static final int POLY_FROM_ROW_SHIFT = 9;
    private static final int POLY_PROMO_SHIFT = 12;

    private static final int KING_START_FILE = 4;
    private static final int WHITE_BACK_RANK = 0;
    private static final int BLACK_BACK_RANK = 7;

    private static final String HEADER_RESULT = "Result";
    private static final String HEADER_WHITE_ELO = "WhiteElo";
    private static final String HEADER_BLACK_ELO = "BlackElo";
    private static final String RESULT_WHITE_WIN = "1-0";
    private static final String RESULT_DRAW = "1/2-1/2";
    private static final String RESULT_BLACK_WIN = "0-1";
    private static final String NULL_UCI = "0000";

    private enum GameOutcome {
        WHITE_WIN,
        DRAW,
        BLACK_WIN,
        UNKNOWN
    }

    private enum CastleKind {
        NORMAL,
        CASTLE
    }

    private static final class KeyedEntry {
        private final long zobrist;
        private final BookEntry entry;

        private KeyedEntry(long zobrist, BookEntry entry) {
            this.zobrist = zobrist;
            this.entry = entry;
        }
    }

    private PolyglotExtBuilder() {
    }

    // Ensure target book filename ends with ".bin" (case-insensitive check).
    public static String normalizeBinPath(String filename) {
        Objects.requireNonNull(filename, "filename");
        if (filename.toLowerCase(Locale.ROOT).endsWith(BIN_EXTENSION)) {
            return filename;
        }
        return filename + BIN_EXTENSION;
    }

    public static BookBuildResult build(ChessDatabase database,
                                        List<GameInfo> games,
                                        Path outputPath,
                                        BookBuildOptions options,
                                        ProgressListener listener) throws IOException {
        Objects.requireNonNull(database, "database");
        Objects.requireNonNull(games, "games");
        Objects.requireNonNull(outputPath, "outputPath");
        Objects.requireNonNull(options, "options");

        HashMap<Long, ArrayList<BookEntry>> bookMap = new HashMap<>();
        int[] processed = {0};

        sweepGames(database, games, options, bookMap, processed, listener);
        if (isCancelled(listener)) {
            return new BookBuildResult(BookBuildResult.Status.CANCELLED, processed[0], 0, 0);
        }

        ArrayList<KeyedEntry> filtered = filterEntries(bookMap, options, listener);
        bookMap.clear();
        if (isCancelled(listener)) {
            return new BookBuildResult(BookBuildResult.Status.CANCELLED, processed[0], 0, 0);
        }
        reportProgress(listener, PROGRESS_FILTER_END);

        sortEntries(filtered);
        if (isCancelled(listener)) {
            return new BookBuildResult(BookBuildResult.Status.CANCELLED, processed[0], 0, 0);
        }
        reportProgress(listener, PROGRESS_SORT_END);

        int uniquePositions = countUniqueKeys(filtered);
        boolean written = writeBookFile(outputPath, filtered, listener);
        if (!written) {
            return new BookBuildResult(BookBuildResult.Status.CANCELLED, processed[0], 0, 0);
        }

        reportProgress(listener, PROGRESS_DONE);
        return new BookBuildResult(
                BookBuildResult.Status.COMPLETED,
                processed[0],
                uniquePositions,
                filtered.size()
        );
    }

    private static void sweepGames(ChessDatabase database,
                                   List<GameInfo> games,
                                   BookBuildOptions options,
                                   HashMap<Long, ArrayList<BookEntry>> bookMap,
                                   int[] processed,
                                   ProgressListener listener) throws IOException {
        int[] lastReported = {-1};
        ProgressListener sweepProgress = new ProgressListener() {
            @Override
            public void onProgress(int percent) {
                int scaled = (Math.max(0, Math.min(PROGRESS_DONE, percent)) * PROGRESS_SWEEP_END)
                        / PROGRESS_DONE;
                if (scaled != lastReported[0]) {
                    lastReported[0] = scaled;
                    reportProgress(listener, scaled);
                }
            }

            @Override
            public boolean isCancelled() {
                return PolyglotExtBuilder.isCancelled(listener);
            }
        };

        database.forEachGame(games, (info, game) -> {
            processed[0]++;
            if (game == null || game.getRootNode() == null) {
                return;
            }
            processGame(info, game, options, bookMap);
        }, sweepProgress);
    }

    private static void processGame(GameInfo info,
                                    Game game,
                                    BookBuildOptions options,
                                    HashMap<Long, ArrayList<BookEntry>> bookMap) {
        GameOutcome outcome = resolveOutcome(info, game);
        int whiteElo = resolveElo(game.getHeader(HEADER_WHITE_ELO),
                info != null ? info.getWhiteElo() : "");
        int blackElo = resolveElo(game.getHeader(HEADER_BLACK_ELO),
                info != null ? info.getBlackElo() : "");

        boolean fixedLimit = options.getDepthMode() == BookBuildOptions.DepthMode.FIXED_PLIES;
        int maxPlies = options.getMaxPlies();

        GameNode node = game.getRootNode();
        int ply = 1;

        while (node != null && node.hasChild()) {
            if (fixedLimit && ply > maxPlies) {
                break;
            }

            GameNode child = node.getVariation(0);
            Move move = child.getMove();
            Board board = node.getBoard();
            if (board == null || move == null || move.isNullMove) {
                break;
            }

            int polyMove = encodePolyMove(board, move);
            if (polyMove < 0) {
                break;
            }

            int elo = (board.turn == CONSTANTS.WHITE) ? whiteElo : blackElo;
            long zobrist = board.getZobrist();
            recordMove(bookMap, zobrist, polyMove, outcome, elo);

            node = child;
            ply++;
        }
    }

    private static void recordMove(HashMap<Long, ArrayList<BookEntry>> bookMap,
                                   long zobrist,
                                   int polyMove,
                                   GameOutcome outcome,
                                   int elo) {
        ArrayList<BookEntry> entries = bookMap.get(zobrist);
        if (entries == null) {
            entries = new ArrayList<>(4);
            bookMap.put(zobrist, entries);
        }

        BookEntry entry = findEntry(entries, polyMove);
        if (entry == null) {
            entry = new BookEntry();
            entry.move = polyMove;
            entries.add(entry);
        }

        entry.posCount++;

        if (elo > 0) {
            entry.eloSum += elo;
            entry.eloCount++;
        }

        applyOutcome(entry, outcome);
    }

    private static BookEntry findEntry(ArrayList<BookEntry> entries, int polyMove) {
        for (int i = 0; i < entries.size(); i++) {
            BookEntry candidate = entries.get(i);
            if (candidate.move == polyMove) {
                return candidate;
            }
        }
        return null;
    }

    private static void applyOutcome(BookEntry entry, GameOutcome outcome) {
        if (outcome == GameOutcome.WHITE_WIN) {
            entry.whiteWinCount++;
            entry.resultCount++;
        } else if (outcome == GameOutcome.DRAW) {
            entry.drawCount++;
            entry.resultCount++;
        } else if (outcome == GameOutcome.BLACK_WIN) {
            entry.whiteLossCount++;
            entry.resultCount++;
        }
    }

    // Apply count and percentage filters against each position's pre-filter move total.
    private static ArrayList<KeyedEntry> filterEntries(HashMap<Long, ArrayList<BookEntry>> bookMap,
                                                       BookBuildOptions options,
                                                       ProgressListener listener) {
        ArrayList<KeyedEntry> kept = new ArrayList<>();
        boolean filterCount = options.getCountFilterMode()
                == BookBuildOptions.CountFilterMode.EXCLUDE_AT_MOST;
        boolean filterPercent = options.getPercentFilterMode()
                == BookBuildOptions.PercentFilterMode.EXCLUDE_AT_MOST;
        int minCount = options.getMinMoveCount();
        long minPercent = options.getMinMovePercent();

        for (Map.Entry<Long, ArrayList<BookEntry>> mapEntry : bookMap.entrySet()) {
            if (isCancelled(listener)) {
                return kept;
            }

            long zobrist = mapEntry.getKey();
            ArrayList<BookEntry> entries = mapEntry.getValue();
            long positionTotal = sumPosCount(entries);

            for (int i = 0; i < entries.size(); i++) {
                BookEntry entry = entries.get(i);
                if (filterCount && entry.posCount <= minCount) {
                    continue;
                }
                if (filterPercent && positionTotal > 0
                        && ((long) entry.posCount * MAX_PERCENT) <= (minPercent * positionTotal)) {
                    continue;
                }
                kept.add(new KeyedEntry(zobrist, entry));
            }
        }

        return kept;
    }

    private static long sumPosCount(ArrayList<BookEntry> entries) {
        long total = 0L;
        for (int i = 0; i < entries.size(); i++) {
            total += entries.get(i).posCount;
        }
        return total;
    }

    private static void sortEntries(ArrayList<KeyedEntry> entries) {
        entries.sort((a, b) -> {
            int cmp = Long.compareUnsigned(a.zobrist, b.zobrist);
            if (cmp != 0) {
                return cmp;
            }
            cmp = Integer.compare(b.entry.posCount, a.entry.posCount);
            if (cmp != 0) {
                return cmp;
            }
            return Integer.compare(a.entry.move, b.entry.move);
        });
    }

    private static int countUniqueKeys(ArrayList<KeyedEntry> sortedEntries) {
        if (sortedEntries.isEmpty()) {
            return 0;
        }
        int unique = 1;
        long previous = sortedEntries.get(0).zobrist;
        for (int i = 1; i < sortedEntries.size(); i++) {
            long current = sortedEntries.get(i).zobrist;
            if (current != previous) {
                unique++;
                previous = current;
            }
        }
        return unique;
    }

    // Write 18-byte records to a sibling temp file, then move into place atomically.
    private static boolean writeBookFile(Path outputPath,
                                         ArrayList<KeyedEntry> entries,
                                         ProgressListener listener) throws IOException {
        Path normalized = outputPath.toAbsolutePath().normalize();
        Path parent = normalized.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        Path tempFile = Files.createTempFile(parent, ".jfxchess-book-", ".tmp");
        boolean moved = false;

        try {
            ByteBuffer record = ByteBuffer.allocate(ENTRY_SIZE_BYTES);
            int total = entries.size();
            int lastReported = PROGRESS_SORT_END;

            try (OutputStream out = new BufferedOutputStream(
                    Files.newOutputStream(tempFile), IO_BUFFER_BYTES)) {
                for (int i = 0; i < total; i++) {
                    if ((i % WRITE_CANCEL_INTERVAL) == 0) {
                        if (isCancelled(listener)) {
                            return false;
                        }
                        if (total > 0) {
                            int pct = PROGRESS_SORT_END + (int) (((long) i * PROGRESS_WRITE_RANGE) / total);
                            if (pct != lastReported) {
                                lastReported = pct;
                                reportProgress(listener, pct);
                            }
                        }
                    }

                    writeRecord(record, entries.get(i));
                    out.write(record.array());
                }
            }

            if (isCancelled(listener)) {
                return false;
            }

            moveTempFile(tempFile, normalized);
            moved = true;
            return true;
        } finally {
            if (!moved) {
                Files.deleteIfExists(tempFile);
            }
        }
    }

    private static void writeRecord(ByteBuffer buf, KeyedEntry keyed) {
        BookEntry e = keyed.entry;
        int whiteWinPerc = 0;
        int blackWinPerc = 0;

        if (e.resultCount > 0) {
            whiteWinPerc = (int) Math.round((e.whiteWinCount * (double) MAX_PERCENT) / e.resultCount);
            blackWinPerc = (int) Math.round((e.whiteLossCount * (double) MAX_PERCENT) / e.resultCount);
            whiteWinPerc = Math.max(0, Math.min(MAX_PERCENT, whiteWinPerc));
            blackWinPerc = Math.max(0, Math.min(MAX_PERCENT - whiteWinPerc, blackWinPerc));
        }

        int avgElo = 0;
        if (e.eloCount > 0) {
            long computed = e.eloSum / e.eloCount;
            avgElo = (int) Math.max(0L, Math.min(MAX_ELO, computed));
        }

        buf.clear();
        buf.putLong(keyed.zobrist);
        buf.putShort((short) e.move);
        buf.putInt(e.posCount);
        buf.put((byte) whiteWinPerc);
        buf.put((byte) blackWinPerc);
        buf.putShort((short) avgElo);
    }

    private static void moveTempFile(Path tempFile, Path targetPath) throws IOException {
        try {
            Files.move(tempFile, targetPath,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(tempFile, targetPath, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    // Encode move to 16-bit Polyglot format (king castles use rook destination square).
    static int encodePolyMove(Board board, Move move) {
        String uci = move.getUci();
        if (uci == null || uci.length() < 4 || NULL_UCI.equals(uci)) {
            return -1;
        }

        CastleKind castleKind = detectCastle(board, uci);
        return uciToPoly(uci, castleKind);
    }

    private static CastleKind detectCastle(Board board, String uci) {
        if (uci.equals("e1g1") || uci.equals("e1c1")) {
            if (board.getPieceAt(KING_START_FILE, WHITE_BACK_RANK) == CONSTANTS.WHITE_KING) {
                return CastleKind.CASTLE;
            }
        }
        if (uci.equals("e8g8") || uci.equals("e8c8")) {
            if (board.getPieceAt(KING_START_FILE, BLACK_BACK_RANK) == CONSTANTS.BLACK_KING) {
                return CastleKind.CASTLE;
            }
        }
        return CastleKind.NORMAL;
    }

    private static int uciToPoly(String uci, CastleKind castleKind) {
        String polyUci = uci;
        if (castleKind == CastleKind.CASTLE) {
            if (polyUci.equals("e1g1")) {
                polyUci = "e1h1";
            } else if (polyUci.equals("e1c1")) {
                polyUci = "e1a1";
            } else if (polyUci.equals("e8g8")) {
                polyUci = "e8h8";
            } else if (polyUci.equals("e8c8")) {
                polyUci = "e8a8";
            }
        }

        int fromFile = polyUci.charAt(0) - 'a';
        int fromRow = polyUci.charAt(1) - '1';
        int toFile = polyUci.charAt(2) - 'a';
        int toRow = polyUci.charAt(3) - '1';

        if (fromFile < 0 || fromFile > 7 || fromRow < 0 || fromRow > 7
                || toFile < 0 || toFile > 7 || toRow < 0 || toRow > 7) {
            return -1;
        }

        int encoded = toFile
                + (toRow << POLY_ROW_SHIFT)
                + (fromFile << POLY_FROM_FILE_SHIFT)
                + (fromRow << POLY_FROM_ROW_SHIFT);

        if (polyUci.length() == 5) {
            char promo = Character.toLowerCase(polyUci.charAt(4));
            if (promo == 'n') {
                encoded += (PROMO_KNIGHT << POLY_PROMO_SHIFT);
            } else if (promo == 'b') {
                encoded += (PROMO_BISHOP << POLY_PROMO_SHIFT);
            } else if (promo == 'r') {
                encoded += (PROMO_ROOK << POLY_PROMO_SHIFT);
            } else if (promo == 'q') {
                encoded += (PROMO_QUEEN << POLY_PROMO_SHIFT);
            }
        }

        return encoded;
    }

    private static GameOutcome resolveOutcome(GameInfo info, Game game) {
        GameOutcome fromHeader = parseOutcome(game.getHeader(HEADER_RESULT));
        if (fromHeader != GameOutcome.UNKNOWN) {
            return fromHeader;
        }
        if (info != null) {
            GameOutcome fromInfo = parseOutcome(info.getResult());
            if (fromInfo != GameOutcome.UNKNOWN) {
                return fromInfo;
            }
        }
        int resConst = game.getResult();
        if (resConst == CONSTANTS.RES_WHITE_WINS) {
            return GameOutcome.WHITE_WIN;
        }
        if (resConst == CONSTANTS.RES_DRAW) {
            return GameOutcome.DRAW;
        }
        if (resConst == CONSTANTS.RES_BLACK_WINS) {
            return GameOutcome.BLACK_WIN;
        }
        return GameOutcome.UNKNOWN;
    }

    private static GameOutcome parseOutcome(String value) {
        if (value == null) {
            return GameOutcome.UNKNOWN;
        }
        String trimmed = value.trim();
        if (RESULT_WHITE_WIN.equals(trimmed)) {
            return GameOutcome.WHITE_WIN;
        }
        if (RESULT_DRAW.equals(trimmed)) {
            return GameOutcome.DRAW;
        }
        if (RESULT_BLACK_WIN.equals(trimmed)) {
            return GameOutcome.BLACK_WIN;
        }
        return GameOutcome.UNKNOWN;
    }

    private static int resolveElo(String headerVal, String infoVal) {
        int elo = parseElo(headerVal);
        if (elo > 0) {
            return elo;
        }
        return parseElo(infoVal);
    }

    private static int parseElo(String value) {
        if (value == null) {
            return 0;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return 0;
        }
        try {
            int parsed = Integer.parseInt(trimmed);
            return parsed > 0 ? parsed : 0;
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private static boolean isCancelled(ProgressListener listener) {
        return listener != null && listener.isCancelled();
    }

    private static void reportProgress(ProgressListener listener, int percent) {
        if (listener != null) {
            listener.onProgress(percent);
        }
    }
}
