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

    private static final int PROGRESS_SKETCH_END = 35;
    private static final int PROGRESS_SWEEP_END = 80;
    private static final int PROGRESS_FILTER_END = 85;
    private static final int PROGRESS_SORT_END = 90;
    private static final int PROGRESS_WRITE_RANGE = 10;
    private static final int PROGRESS_DONE = 100;

    private static final int CMS_MIN_GAMES = 25_000;
    private static final int CMS_MIN_COUNT = 2;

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
    private static final int ROOK_KINGSIDE_FILE = 7;
    private static final int ROOK_QUEENSIDE_FILE = 0;
    private static final int MAILBOX_STRIDE = 10;
    private static final int MAILBOX_ROW_OFFSET = 2;
    private static final int MAILBOX_FILE_OFFSET = 1;
    private static final int BOARD_DIM = 8;

    private static final String HEADER_RESULT = "Result";
    private static final String HEADER_WHITE_ELO = "WhiteElo";
    private static final String HEADER_BLACK_ELO = "BlackElo";
    private static final String RESULT_WHITE_WIN = "1-0";
    private static final String RESULT_DRAW = "1/2-1/2";
    private static final String RESULT_BLACK_WIN = "0-1";

    enum SketchMode {
        AUTO,
        FORCE_ENABLED,
        FORCE_DISABLED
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
        return build(database, games, outputPath, options, listener, SketchMode.AUTO);
    }

    // Write an EmbeddedOpeningBook directly to an 18-byte Extended Polyglot (.bin) file.
    public static BookBuildResult writeEmbeddedBook(EmbeddedOpeningBook book,
                                                    Path outputPath,
                                                    ProgressListener listener) throws IOException {
        Objects.requireNonNull(book, "book");
        Objects.requireNonNull(outputPath, "outputPath");

        List<EmbeddedOpeningBook.Entry> src = book.getEntries();
        ArrayList<KeyedEntry> keyed = new ArrayList<>(src.size());
        for (int i = 0; i < src.size(); i++) {
            EmbeddedOpeningBook.Entry item = src.get(i);
            BookEntry be = new BookEntry();
            be.move = item.getPolyMove();
            be.posCount = item.getCount();
            be.whiteWinCount = item.getWhiteWins();
            be.drawCount = item.getDraws();
            be.whiteLossCount = item.getBlackWins();
            be.resultCount = item.getResultCount();
            be.eloSum = item.getEloSum();
            be.eloCount = item.getEloCount();
            keyed.add(new KeyedEntry(item.getZobrist(), be));
        }

        sortEntries(keyed);
        int uniquePositions = countUniqueKeys(keyed);
        boolean written = writeBookFile(outputPath, keyed, listener);
        if (!written) {
            return new BookBuildResult(BookBuildResult.Status.CANCELLED, 0, 0, 0);
        }

        reportProgress(listener, PROGRESS_DONE);
        return new BookBuildResult(
                BookBuildResult.Status.COMPLETED,
                0,
                uniquePositions,
                keyed.size()
        );
    }

    static BookBuildResult build(ChessDatabase database,
                                 List<GameInfo> games,
                                 Path outputPath,
                                 BookBuildOptions options,
                                 ProgressListener listener,
                                 SketchMode sketchMode) throws IOException {
        Objects.requireNonNull(database, "database");
        Objects.requireNonNull(games, "games");
        Objects.requireNonNull(outputPath, "outputPath");
        Objects.requireNonNull(options, "options");
        Objects.requireNonNull(sketchMode, "sketchMode");

        HashMap<Long, ArrayList<BookEntry>> bookMap = new HashMap<>();
        int processed = sweepGames(database, games, options, bookMap, listener, sketchMode);
        if (isCancelled(listener)) {
            return new BookBuildResult(BookBuildResult.Status.CANCELLED, processed, 0, 0);
        }

        ArrayList<KeyedEntry> filtered = filterEntries(bookMap, options, listener);
        bookMap.clear();
        if (isCancelled(listener)) {
            return new BookBuildResult(BookBuildResult.Status.CANCELLED, processed, 0, 0);
        }
        reportProgress(listener, PROGRESS_FILTER_END);

        sortEntries(filtered);
        if (isCancelled(listener)) {
            return new BookBuildResult(BookBuildResult.Status.CANCELLED, processed, 0, 0);
        }
        reportProgress(listener, PROGRESS_SORT_END);

        int uniquePositions = countUniqueKeys(filtered);
        boolean written = writeBookFile(outputPath, filtered, listener);
        if (!written) {
            return new BookBuildResult(BookBuildResult.Status.CANCELLED, processed, 0, 0);
        }

        reportProgress(listener, PROGRESS_DONE);
        return new BookBuildResult(
                BookBuildResult.Status.COMPLETED,
                processed,
                uniquePositions,
                filtered.size()
        );
    }

    private static int sweepGames(ChessDatabase database,
                                  List<GameInfo> games,
                                  BookBuildOptions options,
                                  HashMap<Long, ArrayList<BookEntry>> bookMap,
                                  ProgressListener listener,
                                  SketchMode sketchMode) throws IOException {
        int maxPlies = resolveMaxPlies(options);
        if (!shouldUseSketch(games.size(), options, sketchMode)) {
            ProgressListener passProgress = scaleProgress(listener, 0, PROGRESS_SWEEP_END);
            return database.forEachOpeningMove(
                    games,
                    maxPlies,
                    (zobrist, polyMove, resultCode, elo) ->
                            recordMove(bookMap, zobrist, polyMove, resultCode, elo),
                    passProgress
            );
        }

        // Pass 1: fixed-memory Count-Min Sketch to discard low-frequency positions.
        PositionCountSketch sketch = createSketch(options, sketchMode);
        ProgressListener pass1Progress = scaleProgress(listener, 0, PROGRESS_SKETCH_END);
        int pass1Processed = database.forEachOpeningMove(
                games,
                maxPlies,
                (zobrist, polyMove, resultCode, elo) -> sketch.add(zobrist),
                pass1Progress
        );
        if (isCancelled(listener)) {
            return pass1Processed;
        }

        // Pass 2: exact move aggregation for positions whose count may exceed minCount.
        ProgressListener pass2Progress = scaleProgress(listener, PROGRESS_SKETCH_END, PROGRESS_SWEEP_END);
        return database.forEachOpeningMove(
                games,
                maxPlies,
                (zobrist, polyMove, resultCode, elo) -> {
                    if (sketch.mayExceedMin(zobrist)) {
                        recordMove(bookMap, zobrist, polyMove, resultCode, elo);
                    }
                },
                pass2Progress
        );
    }

    private static boolean shouldUseSketch(int gameCount,
                                           BookBuildOptions options,
                                           SketchMode sketchMode) {
        if (sketchMode == SketchMode.FORCE_DISABLED) {
            return false;
        }
        if (options.getCountFilterMode() != BookBuildOptions.CountFilterMode.EXCLUDE_AT_MOST) {
            return false;
        }
        if (sketchMode == SketchMode.FORCE_ENABLED) {
            return options.getMinMoveCount() >= 1;
        }
        return gameCount >= CMS_MIN_GAMES && options.getMinMoveCount() >= CMS_MIN_COUNT;
    }

    private static PositionCountSketch createSketch(BookBuildOptions options, SketchMode sketchMode) {
        if (sketchMode == SketchMode.FORCE_ENABLED) {
            return new PositionCountSketch(options.getMinMoveCount(), 16);
        }
        return new PositionCountSketch(options.getMinMoveCount());
    }

    private static int resolveMaxPlies(BookBuildOptions options) {
        if (options.getDepthMode() == BookBuildOptions.DepthMode.FIXED_PLIES) {
            return options.getMaxPlies();
        }
        return Integer.MAX_VALUE;
    }

    private static ProgressListener scaleProgress(ProgressListener listener, int startPct, int endPct) {
        if (listener == null) {
            return null;
        }
        int span = endPct - startPct;
        int[] lastReported = {-1};
        return new ProgressListener() {
            @Override
            public void onProgress(int percent) {
                int clamped = Math.max(0, Math.min(PROGRESS_DONE, percent));
                int scaled = startPct + ((clamped * span) / PROGRESS_DONE);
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
    }

    // Traverse main line of a decoded Game (used by default ChessDatabase impl and fallbacks).
    static void visitGameMoves(GameInfo info,
                               Game game,
                               int maxPlies,
                               OpeningMoveVisitor visitor) {
        visitGameMoves(info, game, 1, maxPlies, visitor);
    }

    static void visitGameMoves(GameInfo info,
                               Game game,
                               int startPly,
                               int maxPlies,
                               OpeningMoveVisitor visitor) {
        if (game == null || game.getRootNode() == null) {
            return;
        }

        int resultCode = resolveResultCode(info, game);
        int whiteElo = resolveElo(game.getHeader(HEADER_WHITE_ELO),
                info != null ? info.getWhiteElo() : "");
        int blackElo = resolveElo(game.getHeader(HEADER_BLACK_ELO),
                info != null ? info.getBlackElo() : "");

        GameNode node = game.getRootNode();
        int ply = 1;

        while (node != null && node.hasChild() && ply <= maxPlies) {
            GameNode child = node.getVariation(0);
            Move move = child.getMove();
            Board board = node.getBoard();
            if (board == null || move == null || move.isNullMove) {
                break;
            }

            if (ply >= startPly) {
                int polyMove = encodePolyMove(board, move);
                if (polyMove < 0) {
                    break;
                }
                int elo = (board.turn == CONSTANTS.WHITE) ? whiteElo : blackElo;
                visitor.onMove(board.getZobrist(), polyMove, resultCode, elo);
            }

            node = child;
            ply++;
        }
    }

    private static void recordMove(HashMap<Long, ArrayList<BookEntry>> bookMap,
                                   long zobrist,
                                   int polyMove,
                                   int resultCode,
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

        applyResultCode(entry, resultCode);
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

    private static void applyResultCode(BookEntry entry, int resultCode) {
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

    // Encode move to 16-bit Polyglot format without UCI string allocation.
    static int encodePolyMove(Board board, Move move) {
        if (move == null || move.isNullMove) {
            return -1;
        }

        int fromFile = (move.from % MAILBOX_STRIDE) - MAILBOX_FILE_OFFSET;
        int fromRow = (move.from / MAILBOX_STRIDE) - MAILBOX_ROW_OFFSET;
        int toFile = (move.to % MAILBOX_STRIDE) - MAILBOX_FILE_OFFSET;
        int toRow = (move.to / MAILBOX_STRIDE) - MAILBOX_ROW_OFFSET;

        if (fromFile < 0 || fromFile >= BOARD_DIM || fromRow < 0 || fromRow >= BOARD_DIM
                || toFile < 0 || toFile >= BOARD_DIM || toRow < 0 || toRow >= BOARD_DIM) {
            return -1;
        }

        // Polyglot encodes king castles as king-to-rook destination square.
        if (move.from == CONSTANTS.E1
                && board.getPieceAt(KING_START_FILE, WHITE_BACK_RANK) == CONSTANTS.WHITE_KING) {
            if (move.to == CONSTANTS.G1) {
                toFile = ROOK_KINGSIDE_FILE;
                toRow = WHITE_BACK_RANK;
            } else if (move.to == CONSTANTS.C1) {
                toFile = ROOK_QUEENSIDE_FILE;
                toRow = WHITE_BACK_RANK;
            }
        } else if (move.from == CONSTANTS.E8
                && board.getPieceAt(KING_START_FILE, BLACK_BACK_RANK) == CONSTANTS.BLACK_KING) {
            if (move.to == CONSTANTS.G8) {
                toFile = ROOK_KINGSIDE_FILE;
                toRow = BLACK_BACK_RANK;
            } else if (move.to == CONSTANTS.C8) {
                toFile = ROOK_QUEENSIDE_FILE;
                toRow = BLACK_BACK_RANK;
            }
        }

        int encoded = toFile
                + (toRow << POLY_ROW_SHIFT)
                + (fromFile << POLY_FROM_FILE_SHIFT)
                + (fromRow << POLY_FROM_ROW_SHIFT);

        if (move.promotionPiece == CONSTANTS.KNIGHT) {
            encoded += (PROMO_KNIGHT << POLY_PROMO_SHIFT);
        } else if (move.promotionPiece == CONSTANTS.BISHOP) {
            encoded += (PROMO_BISHOP << POLY_PROMO_SHIFT);
        } else if (move.promotionPiece == CONSTANTS.ROOK) {
            encoded += (PROMO_ROOK << POLY_PROMO_SHIFT);
        } else if (move.promotionPiece == CONSTANTS.QUEEN) {
            encoded += (PROMO_QUEEN << POLY_PROMO_SHIFT);
        }

        return encoded;
    }

    private static int resolveResultCode(GameInfo info, Game game) {
        int fromHeader = parseResultCode(game.getHeader(HEADER_RESULT));
        if (fromHeader != CONSTANTS.RES_UNDEF) {
            return fromHeader;
        }
        if (info != null) {
            int fromInfo = parseResultCode(info.getResult());
            if (fromInfo != CONSTANTS.RES_UNDEF) {
                return fromInfo;
            }
        }
        int resConst = game.getResult();
        if (resConst == CONSTANTS.RES_WHITE_WINS
                || resConst == CONSTANTS.RES_DRAW
                || resConst == CONSTANTS.RES_BLACK_WINS) {
            return resConst;
        }
        return CONSTANTS.RES_UNDEF;
    }

    static int parseResultCode(String value) {
        if (value == null) {
            return CONSTANTS.RES_UNDEF;
        }
        String trimmed = value.trim();
        if (RESULT_WHITE_WIN.equals(trimmed)) {
            return CONSTANTS.RES_WHITE_WINS;
        }
        if (RESULT_DRAW.equals(trimmed)) {
            return CONSTANTS.RES_DRAW;
        }
        if (RESULT_BLACK_WIN.equals(trimmed)) {
            return CONSTANTS.RES_BLACK_WINS;
        }
        return CONSTANTS.RES_UNDEF;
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
