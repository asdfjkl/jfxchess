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

import java.util.Arrays;

/**
 * Internal board representation for tracking dynamic piece lists during
 * SCID 5 move decoding and encoding.
 */
public class ScidPosition {

    // Piece type constants used in SCID5 encoding
    public static final int EMPTY = 0;
    public static final int KING = 1;
    public static final int QUEEN = 2;
    public static final int ROOK = 3;
    public static final int BISHOP = 4;
    public static final int KNIGHT = 5;
    public static final int PAWN = 6;

    public static final int WHITE = 0;
    public static final int BLACK = 1;

    private static final int BOARD_SQUARES = 64;
    private static final int MAX_PIECES = 16;
    private static final int SQ_A1 = 0;
    private static final int SQ_D1 = 3;
    private static final int SQ_F1 = 5;
    private static final int SQ_H1 = 7;
    private static final int SQ_A8 = 56;
    private static final int SQ_D8 = 59;
    private static final int SQ_F8 = 61;
    private static final int SQ_H8 = 63;

    public int[] board = new int[64];
    public int[] color = new int[64];
    public int[][] list = new int[2][16];
    public int[] listPos = new int[64];
    public int[] count = new int[2];
    public int toMove = WHITE;

    public ScidPosition() {
        Arrays.fill(board, EMPTY);
        Arrays.fill(color, -1);
        Arrays.fill(listPos, -1);
    }

    public void stdStart() {
        Arrays.fill(board, EMPTY);
        Arrays.fill(color, -1);
        Arrays.fill(listPos, -1);
        count[WHITE] = 0;
        count[BLACK] = 0;

        addPiece(KING, 4, WHITE);
        addPiece(ROOK, 0, WHITE);
        addPiece(KNIGHT, 1, WHITE);
        addPiece(BISHOP, 2, WHITE);
        addPiece(QUEEN, 3, WHITE);
        addPiece(BISHOP, 5, WHITE);
        addPiece(KNIGHT, 6, WHITE);
        addPiece(ROOK, 7, WHITE);
        for (int i = 0; i < 8; i++) {
            addPiece(PAWN, 8 + i, WHITE);
        }

        addPiece(KING, 60, BLACK);
        addPiece(ROOK, 56, BLACK);
        addPiece(KNIGHT, 57, BLACK);
        addPiece(BISHOP, 58, BLACK);
        addPiece(QUEEN, 59, BLACK);
        addPiece(BISHOP, 61, BLACK);
        addPiece(KNIGHT, 62, BLACK);
        addPiece(ROOK, 63, BLACK);
        for (int i = 0; i < 8; i++) {
            addPiece(PAWN, 48 + i, BLACK);
        }
        toMove = WHITE;
    }

    public void addPiece(int type, int sq, int c) {
        if (type == EMPTY || !isValidSq(sq) || (c != WHITE && c != BLACK) || count[c] >= MAX_PIECES) {
            return;
        }
        if (type == KING) {
            if (count[c] > 0) {
                int oldSq = list[c][0];
                list[c][count[c]] = oldSq;
                listPos[oldSq] = count[c];
            }
            list[c][0] = sq;
            listPos[sq] = 0;
        } else {
            listPos[sq] = count[c];
            list[c][count[c]] = sq;
        }
        board[sq] = type;
        color[sq] = c;
        count[c]++;
    }

    public void setupFen(String fen) {
        Arrays.fill(board, EMPTY);
        Arrays.fill(color, -1);
        Arrays.fill(listPos, -1);
        count[WHITE] = 0;
        count[BLACK] = 0;

        String[] parts = fen.split(" ");
        String ranks = parts[0];
        int r = 7;
        int f = 0;
        for (char c : ranks.toCharArray()) {
            if (c == '/') {
                r--;
                f = 0;
            } else if (Character.isDigit(c)) {
                f += (c - '0');
            } else {
                int sq = (r << 3) | f;
                int col = Character.isUpperCase(c) ? WHITE : BLACK;
                char lower = Character.toLowerCase(c);
                int type = switch (lower) {
                    case 'k' -> KING;
                    case 'q' -> QUEEN;
                    case 'r' -> ROOK;
                    case 'b' -> BISHOP;
                    case 'n' -> KNIGHT;
                    case 'p' -> PAWN;
                    default -> EMPTY;
                };
                addPiece(type, sq, col);
                f++;
            }
        }
        toMove = (parts.length > 1 && "b".equalsIgnoreCase(parts[1])) ? BLACK : WHITE;
    }

    public void doMove(int from, int to, int promo, boolean isCastleK, boolean isCastleQ) {
        if (!isValidSq(from) || !isValidSq(to)) {
            return;
        }
        int c = toMove;
        if (c != WHITE && c != BLACK) {
            return;
        }
        int enemy = 1 - c;
        int movingPiece = board[from];
        int pieceNum = listPos[from];
        if (movingPiece == EMPTY || color[from] != c || pieceNum < 0 || pieceNum >= count[c] || pieceNum >= MAX_PIECES) {
            return;
        }

        if (isCastleK || isCastleQ) {
            if (pieceNum != 0 || movingPiece != KING) {
                return;
            }
            int rookFrom;
            int rookTo;
            if (isCastleK) {
                rookFrom = (c == WHITE) ? SQ_H1 : SQ_H8;
                rookTo = (c == WHITE) ? SQ_F1 : SQ_F8;
            } else {
                rookFrom = (c == WHITE) ? SQ_A1 : SQ_A8;
                rookTo = (c == WHITE) ? SQ_D1 : SQ_D8;
            }
            int rookIdx = listPos[rookFrom];
            if (board[rookFrom] != ROOK || color[rookFrom] != c || rookIdx < 0 || rookIdx >= count[c] || rookIdx >= MAX_PIECES) {
                return;
            }
            if ((board[to] != EMPTY && to != from && to != rookFrom)
                    || (board[rookTo] != EMPTY && rookTo != from && rookTo != rookFrom)) {
                return;
            }

            board[from] = EMPTY;
            color[from] = -1;
            listPos[from] = -1;
            board[rookFrom] = EMPTY;
            color[rookFrom] = -1;
            listPos[rookFrom] = -1;

            board[to] = KING;
            color[to] = c;
            list[c][0] = to;
            listPos[to] = 0;
            board[rookTo] = ROOK;
            color[rookTo] = c;
            list[c][rookIdx] = rookTo;
            listPos[rookTo] = rookIdx;
            toMove = enemy;
            return;
        }

        if (from == to) {
            return;
        }

        // Check capture
        int capturedSq = to;
        if (movingPiece == PAWN && board[to] == EMPTY && (from & 7) != (to & 7)) {
            // En passant capture
            capturedSq = (c == WHITE) ? (to - 8) : (to + 8);
            if (!isValidSq(capturedSq)) {
                return;
            }
        }

        if (board[capturedSq] != EMPTY) {
            int capturedNum = listPos[capturedSq];
            if (color[capturedSq] != enemy || capturedNum < 0 || capturedNum >= count[enemy]
                    || capturedNum >= MAX_PIECES || count[enemy] <= 0 || count[enemy] > MAX_PIECES) {
                return;
            }
            count[enemy]--;
            int lastSq = list[enemy][count[enemy]];
            if (isValidSq(lastSq)) {
                listPos[lastSq] = capturedNum;
            }
            list[enemy][capturedNum] = lastSq;
            board[capturedSq] = EMPTY;
            color[capturedSq] = -1;
            listPos[capturedSq] = -1;
        }

        board[from] = EMPTY;
        color[from] = -1;
        listPos[from] = -1;

        int newType = (promo != EMPTY) ? promo : movingPiece;
        board[to] = newType;
        color[to] = c;
        list[c][pieceNum] = to;
        listPos[to] = pieceNum;

        toMove = enemy;
    }

    private static boolean isValidSq(int sq) {
        return sq >= 0 && sq < BOARD_SQUARES;
    }

    public void copyFrom(ScidPosition other) {
        System.arraycopy(other.board, 0, this.board, 0, 64);
        System.arraycopy(other.color, 0, this.color, 0, 64);
        System.arraycopy(other.listPos, 0, this.listPos, 0, 64);
        System.arraycopy(other.list[0], 0, this.list[0], 0, 16);
        System.arraycopy(other.list[1], 0, this.list[1], 0, 16);
        this.count[0] = other.count[0];
        this.count[1] = other.count[1];
        this.toMove = other.toMove;
    }

    public ScidPosition copy() {
        ScidPosition cp = new ScidPosition();
        System.arraycopy(this.board, 0, cp.board, 0, 64);
        System.arraycopy(this.color, 0, cp.color, 0, 64);
        System.arraycopy(this.listPos, 0, cp.listPos, 0, 64);
        System.arraycopy(this.list[0], 0, cp.list[0], 0, 16);
        System.arraycopy(this.list[1], 0, cp.list[1], 0, 16);
        cp.count[0] = this.count[0];
        cp.count[1] = this.count[1];
        cp.toMove = this.toMove;
        return cp;
    }
}
