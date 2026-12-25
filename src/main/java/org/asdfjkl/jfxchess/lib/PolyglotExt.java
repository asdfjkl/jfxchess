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

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.concurrent.ThreadLocalRandom;

public class PolyglotExt {

    private static final int ENTRY_SIZE = 18;
    private static final int UINT8_MASK = 0xFF;
    private static final int UINT16_MASK = 0xFFFF;
    private static final int MAX_PERCENT = 100;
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

    byte[] book;
    public boolean readFile = false;
    final char[] promotionPieces = { ' ', 'n', 'b', 'r', 'q'};

    public void loadBook(File file) {
        try {
            book = Files.readAllBytes(file.toPath());
            readFile = true;
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public PolyglotExtEntry getEntryFromOffset(int offset) {
        return readEntry(offset, null);
    }

    // Read one 18-byte PolyglotExt entry using unsigned field conversions.
    private PolyglotExtEntry readEntry(int offset, Board board) {
        if (book == null || offset < 0 || offset > book.length - ENTRY_SIZE) {
            if (book == null) {
                System.err.println("book == null");
            } else {
                System.err.println("book length mismatch");
            }
            throw new IllegalArgumentException("polyglot ext-book is not loaded or offset out of range");
        }

        ByteBuffer buf = ByteBuffer.wrap(book, offset, ENTRY_SIZE);
        long key = buf.getLong();
        int move = buf.getShort() & UINT16_MASK;
        long posCount = Integer.toUnsignedLong(buf.getInt());
        int whiteWinPerc = buf.get() & UINT8_MASK;
        int blackWinPerc = buf.get() & UINT8_MASK;
        int drawPerc = MAX_PERCENT - whiteWinPerc - blackWinPerc;
        int avgElo = buf.getShort() & UINT16_MASK;

        PolyglotExtEntry e = new PolyglotExtEntry();
        e.key = key;
        e.move = move;
        e.count = posCount;
        e.whiteWinPerc = whiteWinPerc;
        e.blackWinPerc = blackWinPerc;
        e.drawPerc = drawPerc;
        e.avgElo = avgElo;
        e.uci = decodeMove(move, board);
        return e;
    }

    private String decodeMove(int move, Board board) {
        int from = (move >>> FROM_SHIFT) & SQUARE_MASK;
        int fromRow = (from >>> ROW_SHIFT) & THREE_BIT_MASK;
        int fromFile = from & THREE_BIT_MASK;
        int to = move & SQUARE_MASK;
        int toRow = (to >>> ROW_SHIFT) & THREE_BIT_MASK;
        int toFile = to & THREE_BIT_MASK;
        int promotion = (move >>> PROMO_SHIFT) & THREE_BIT_MASK;

        char cFromFile = (char) (fromFile + 'a');
        char cFromRow = (char) (fromRow + '1');
        char cToFile = (char) (toFile + 'a');
        char cToRow = (char) (toRow + '1');

        StringBuilder sbUci = new StringBuilder(UCI_MAX_LEN)
                .append(cFromFile)
                .append(cFromRow)
                .append(cToFile)
                .append(cToRow);

        if (promotion > 0 && promotion < promotionPieces.length) {
            sbUci.append(promotionPieces[promotion]);
        }

        return normalizeCastleUci(sbUci.toString(), board);
    }

    // Rewrite Polyglot king-to-rook castling only when a king occupies e1/e8 (e.g. preserve Qe1-h1).
    private String normalizeCastleUci(String uci, Board board) {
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

    public ArrayList<PolyglotExtEntry> findEntries(Board board) {
        if (board == null) {
            return new ArrayList<>();
        }

        long zobrist = board.getZobrist();
        ArrayList<PolyglotExtEntry> entries = findEntries(zobrist, board);

        // Resolve SAN once per lookup (e.g., e2e4 -> e4, e1g1 -> O-O).
        for (PolyglotExtEntry entry : entries) {
            entry.setSan(resolveSan(board, entry.getMove()));
        }

        return entries;
    }

    private String resolveSan(Board board, String uci) {
        if (uci == null || uci.isEmpty()) {
            return "";
        }

        try {
            Move move = new Move(uci);
            if (!board.isLegal(move)) {
                return uci;
            }
            return board.san(move);
        } catch (IllegalArgumentException e) {
            return uci;
        }
    }

    public ArrayList<PolyglotExtEntry> findEntries(long zobrist) {
        return findEntries(zobrist, null);
    }

    private ArrayList<PolyglotExtEntry> findEntries(long zobrist, Board board) {
        ArrayList<PolyglotExtEntry> bookEntries = new ArrayList<>();
        if (!readFile || book == null) {
            return bookEntries;
        }

        int low = 0;
        int high = Integer.divideUnsigned(book.length, ENTRY_SIZE);

        // find entry fast
        while (Integer.compareUnsigned(low, high) < 0) {
            int middle = Integer.divideUnsigned(low + high, 2);
            PolyglotExtEntry e = readEntry(middle * ENTRY_SIZE, board);
            long middleKey = e.key;
            if (Long.compareUnsigned(middleKey, zobrist) < 0) {
                low = middle + 1;
            } else {
                high = middle;
            }
        }
        int offset = low;
        int size = Integer.divideUnsigned(book.length, ENTRY_SIZE);

        // now we have the lowest key pos
        // where a possible entry is. collect all
        while (Integer.compareUnsigned(offset, size) < 0) {
            PolyglotExtEntry e = readEntry(offset * ENTRY_SIZE, board);
            if (Long.compareUnsigned(e.key, zobrist) != 0L) {
                break;
            }
            bookEntries.add(e);
            offset += 1;
        }

        // sorting by pos count descending (i.e. no. of times played)
        bookEntries.sort((e1, e2) -> Long.compare(e2.count, e1.count));
        return bookEntries;
    }

    public boolean inBook(Board board) {

        long zobrist = board.getZobrist();
        return inBook(zobrist);

    }

    public boolean inBook(long zobrist) {

        if(!readFile) {
            return false;
        }

        int low = 0;
        int high = Integer.divideUnsigned(book.length, 18);

        // find entry fast
        while(Integer.compareUnsigned(low, high) < 0) {
            int middle = Integer.divideUnsigned(low + high, 2);
            PolyglotExtEntry e = getEntryFromOffset(middle*18);
            long middleKey = e.key;
            if(Long.compareUnsigned(middleKey, zobrist) < 0L) {
                low = middle + 1;
            } else {
                high = middle;
            }
        }
        int offset = low;
        int size = Integer.divideUnsigned(book.length, 18);

        // now we have the lowest key pos
        // where a possible entry is.
        if(Integer.compareUnsigned(offset, size) < 0) {
            PolyglotExtEntry e = getEntryFromOffset(offset*18);
            if(Long.compareUnsigned(e.key, zobrist) == 0) {
                return true;
            } else {
                return false;
            }
        }

        return false;
    }

    /*
      for given zobrist, get all stored moves from the
      book and select a random move from the possible choices.
      Return null if there is no move. The random
      choice has a bias w.r.t. the number of times a move
      has been played (popular moves are preferred)
     */
    public String getRandomMove(long zobrist) {
        return pickWeightedMove(findEntries(zobrist));
    }

    public String getRandomMove(Board board) {
        if (board == null) {
            return null;
        }
        return pickWeightedMove(findEntries(board));
    }

    private String pickWeightedMove(ArrayList<PolyglotExtEntry> entries) {
        if (entries.isEmpty()) {
            return null;
        }

        // Accumulate uint32 counts in long to prevent 32-bit overflow.
        long overallCount = 0L;
        for (PolyglotExtEntry entry : entries) {
            overallCount += entry.count;
        }
        if (overallCount <= 0L) {
            return null;
        }

        // Pick in [0, overallCount) and match strictly (<) so weight-1 tail moves remain reachable.
        long idx = ThreadLocalRandom.current().nextLong(overallCount);
        long tempCount = 0L;
        for (PolyglotExtEntry entry : entries) {
            tempCount += entry.count;
            if (idx < tempCount) {
                return entry.uci;
            }
        }
        return null;
    }

}
