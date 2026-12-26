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
import java.util.Comparator;

public class Polyglot {

    private static final int ENTRY_SIZE = 16;
    private static final int UINT16_MASK = 0xFFFF;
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

    public PolyglotEntry getEntryFromOffset(int offset) {
        return readEntry(offset, null);
    }

    // Read one 16-byte Polyglot entry using unsigned field conversions.
    private PolyglotEntry readEntry(int offset, Board board) {
        if (book == null || offset < 0 || offset > book.length - ENTRY_SIZE) {
            throw new IllegalArgumentException("polyglot book is not loaded or offset out of range");
        }

        // polyglot entry:
        // key    uint64
        // move   uint16
        // weight uint16
        // learn  uint32
        ByteBuffer buf = ByteBuffer.wrap(book, offset, ENTRY_SIZE);
        long key = buf.getLong();
        int move = buf.getShort() & UINT16_MASK;
        int weight = buf.getShort() & UINT16_MASK;
        long learn = Integer.toUnsignedLong(buf.getInt());

        PolyglotEntry e = new PolyglotEntry();
        e.key = key;
        e.move = move;
        e.learn = learn;
        e.weight = weight;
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

    public ArrayList<String> findMoves(Board board) {
        if (board == null) {
            return new ArrayList<>();
        }
        return findMoves(board.getZobrist(), board);
    }

    public ArrayList<String> findMoves(long zobrist) {
        return findMoves(zobrist, null);
    }

    private ArrayList<String> findMoves(long zobrist, Board board) {
        ArrayList<String> bookMoves = new ArrayList<String>();
        if (!readFile || book == null) {
            return bookMoves;
        }

        int low = 0;
        int high = Integer.divideUnsigned(book.length, ENTRY_SIZE);

        // find entry fast
        while (Integer.compareUnsigned(low, high) < 0) {
            int middle = Integer.divideUnsigned(low + high, 2);
            PolyglotEntry e = readEntry(middle * ENTRY_SIZE, board);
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
            PolyglotEntry e = readEntry(offset * ENTRY_SIZE, board);
            if (Long.compareUnsigned(e.key, zobrist) != 0L) {
                break;
            }
            bookMoves.add(e.uci);
            offset += 1;
        }
        return bookMoves;
    }

    // Return standard Polyglot entries adapted to the common book-panel model.
    public ArrayList<PolyglotExtEntry> findEntries(Board board) {
        ArrayList<PolyglotExtEntry> result = new ArrayList<>();
        if (board == null || !readFile || book == null || book.length == 0
                || book.length % ENTRY_SIZE != 0) {
            return result;
        }

        long zobrist = board.getZobrist();
        int low = 0;
        int high = book.length / ENTRY_SIZE;

        while (low < high) {
            int middle = low + (high - low) / 2;
            PolyglotEntry entry = readEntry(middle * ENTRY_SIZE, board);
            if (Long.compareUnsigned(entry.key, zobrist) < 0) {
                low = middle + 1;
            } else {
                high = middle;
            }
        }

        int size = book.length / ENTRY_SIZE;
        for (int i = low; i < size; i++) {
            PolyglotEntry source = readEntry(i * ENTRY_SIZE, board);
            if (Long.compareUnsigned(source.key, zobrist) != 0) {
                break;
            }

            PolyglotExtEntry entry = new PolyglotExtEntry();
            entry.setMove(source.uci);
            entry.setPosCount(source.weight);
            entry.setWins(-1);
            entry.setDraws(-1);
            entry.setLosses(-1);
            entry.setAvgELO(-1);

            try {
                Move move = new Move(source.uci);
                entry.setSan(board.isLegal(move) ? board.san(move) : source.uci);
            } catch (IllegalArgumentException ex) {
                entry.setSan(source.uci);
            }

            result.add(entry);
        }

        result.sort(Comparator.comparingLong(PolyglotExtEntry::getPosCount).reversed());
        return result;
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
        int high = Integer.divideUnsigned(book.length, 16);

        // find entry fast
        while(Integer.compareUnsigned(low, high) < 0) {
            int middle = Integer.divideUnsigned(low + high, 2);
            PolyglotEntry e = getEntryFromOffset(middle*16);
            long middleKey = e.key;
            if(Long.compareUnsigned(middleKey, zobrist) < 0L) {
                low = middle + 1;
            } else {
                high = middle;
            }
        }
        int offset = low;
        int size = Integer.divideUnsigned(book.length, 16);

        // now we have the lowest key pos
        // where a possible entry is.
        if(Integer.compareUnsigned(offset, size) < 0) {
            PolyglotEntry e = getEntryFromOffset(offset*16);
            if(Long.compareUnsigned(e.key, zobrist) == 0) {
                return true;
            } else {
                return false;
            }
        }

        return false;
    }

}
