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

import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;

/**
 * Fast, allocation-free move stream decoder and board comparator for SCID5 databases.
 * Directly decodes compressed move streams from .sg5 into a reusable ScidPosition,
 * checking target position matches in microseconds without allocating Game/Node/Move objects.
 */
public class Scid5FastSearchScanner {

    enum VariationMode {
        SKIP_HISTORY,
        TRACK_HISTORY
    }

    private enum CastleSide {
        KINGSIDE,
        QUEENSIDE
    }

    private final int[] targetPieces = new int[64];
    private final int searchTurn;
    private final boolean searchPosition;
    private final boolean hasWildcards;

    private final int targetWhiteHomePawns;
    private final int targetBlackHomePawns;
    private final int targetWhitePieces;
    private final int targetBlackPieces;
    private final boolean canCheckHomePawns;

    private static final int[] KING_DIFFS = {0, -9, -8, -7, -1, 1, 7, 8, 9};
    private static final int[] KNIGHT_SQDIFF = {0, -17, -15, -10, -6, 6, 10, 15, 17, 0, 0, 0, 0, 0, 0, 0};
    private static final int[] PAWN_SQDIFF = {7, 8, 9, 7, 8, 9, 7, 8, 9, 7, 8, 9, 7, 8, 9, 16};
    private static final int[] PAWN_PROMO = {
        ScidPosition.EMPTY, ScidPosition.EMPTY, ScidPosition.EMPTY,
        ScidPosition.QUEEN, ScidPosition.QUEEN, ScidPosition.QUEEN,
        ScidPosition.ROOK, ScidPosition.ROOK, ScidPosition.ROOK,
        ScidPosition.BISHOP, ScidPosition.BISHOP, ScidPosition.BISHOP,
        ScidPosition.KNIGHT, ScidPosition.KNIGHT, ScidPosition.KNIGHT,
        ScidPosition.EMPTY
    };

    private static final int[] SCID_TO_JFX = {
        CONSTANTS.EMPTY,        // 0 = EMPTY
        CONSTANTS.WHITE_KING,   // 1 = KING (0x06)
        CONSTANTS.WHITE_QUEEN,  // 2 = QUEEN (0x05)
        CONSTANTS.WHITE_ROOK,   // 3 = ROOK (0x04)
        CONSTANTS.WHITE_BISHOP, // 4 = BISHOP (0x03)
        CONSTANTS.WHITE_KNIGHT, // 5 = KNIGHT (0x02)
        CONSTANTS.WHITE_PAWN    // 6 = PAWN (0x01)
    };

    private static final int BOARD_SQUARES = 64;
    private static final int MAX_VAR_DEPTH = 64;
    private static final int COMMON_TAG_MIN = 241;
    private static final int COMMON_TAG_MAX = 250;
    private static final int MOVE_NULL = 0;
    private static final int MOVE_KING_MAX = 8;
    private static final int MOVE_CASTLE_Q = 9;
    private static final int MOVE_CASTLE_K = 10;
    private static final int QUEEN_DIAG_OFFSET = 64;
    private static final int SQ_A1 = 0;
    private static final int SQ_C1 = 2;
    private static final int SQ_D1 = 3;
    private static final int SQ_F1 = 5;
    private static final int SQ_G1 = 6;
    private static final int SQ_H1 = 7;
    private static final int SQ_A8 = 56;
    private static final int SQ_C8 = 58;
    private static final int SQ_D8 = 59;
    private static final int SQ_F8 = 61;
    private static final int SQ_G8 = 62;
    private static final int SQ_H8 = 63;
    private static final int TOKEN_NAG = 11;
    private static final int TOKEN_VAR_START = 13;
    private static final int TOKEN_VAR_END = 14;
    private static final int TOKEN_END_GAME = 0x0F;

    private final ScidPosition scidPos = new ScidPosition();
    private final ScidPosition prevPos = new ScidPosition();
    private final ScidPosition[] savedCurPos = new ScidPosition[MAX_VAR_DEPTH];
    private final ScidPosition[] savedPrevPos = new ScidPosition[MAX_VAR_DEPTH];
    private int varDepth = 0;
    private int varOverflow = 0;
    private byte[] buffer = new byte[65536];

    public Scid5FastSearchScanner(SearchPattern pattern) {
        this.searchPosition = pattern.isSearchPosition();
        this.searchTurn = pattern.getSearchTurn();
        Board searchBoard = pattern.getSearchBoard();

        boolean wildcards = false;
        int wHome = 0;
        int bHome = 0;
        int wCount = 0;
        int bCount = 0;
        boolean disableHomePawn = false;

        if (searchBoard != null) {
            for (int sq = 0; sq < 64; sq++) {
                int p = searchBoard.getPieceAt(sq & 7, sq >> 3);
                targetPieces[sq] = p;
                if (p == CONSTANTS.WHITE_ANY_PIECE || p == CONSTANTS.BLACK_ANY_PIECE) {
                    wildcards = true;
                }
                if (p >= CONSTANTS.WHITE_PAWN && p <= CONSTANTS.WHITE_KING) wCount++;
                if (p >= CONSTANTS.BLACK_PAWN && p <= CONSTANTS.BLACK_KING) bCount++;
            }

            for (int col = 0; col < 8; col++) {
                int wp = searchBoard.getPieceAt(col, 1);
                if (wp == CONSTANTS.WHITE_ANY_PIECE) {
                    disableHomePawn = true;
                } else if (wp == CONSTANTS.WHITE_PAWN) {
                    wHome |= (1 << col);
                }
                int bp = searchBoard.getPieceAt(col, 6);
                if (bp == CONSTANTS.BLACK_ANY_PIECE) {
                    disableHomePawn = true;
                } else if (bp == CONSTANTS.BLACK_PAWN) {
                    bHome |= (1 << col);
                }
            }
        }

        this.hasWildcards = wildcards;
        this.targetWhiteHomePawns = wHome;
        this.targetBlackHomePawns = bHome;
        this.targetWhitePieces = wCount;
        this.targetBlackPieces = bCount;
        this.canCheckHomePawns = !disableHomePawn;
    }

    public boolean matches(ScidPosition pos) {
        if (!searchPosition) {
            return true;
        }
        if (searchTurn == SearchPattern.TURN_WHITE && pos.toMove != ScidPosition.WHITE) {
            return false;
        }
        if (searchTurn == SearchPattern.TURN_BLACK && pos.toMove != ScidPosition.BLACK) {
            return false;
        }
        for (int sq = 0; sq < 64; sq++) {
            int tgt = targetPieces[sq];
            int scidType = pos.board[sq];
            if (tgt == CONSTANTS.EMPTY) {
                if (scidType != ScidPosition.EMPTY) return false;
            } else if (tgt == CONSTANTS.WHITE_ANY_PIECE) {
                if (scidType == ScidPosition.EMPTY || pos.color[sq] != ScidPosition.WHITE) return false;
            } else if (tgt == CONSTANTS.BLACK_ANY_PIECE) {
                if (scidType == ScidPosition.EMPTY || pos.color[sq] != ScidPosition.BLACK) return false;
            } else {
                if (scidType == ScidPosition.EMPTY) return false;
                int jfxPiece = (pos.color[sq] == ScidPosition.WHITE) ? SCID_TO_JFX[scidType] : (SCID_TO_JFX[scidType] | 0x80);
                if (jfxPiece != tgt) return false;
            }
        }
        return true;
    }

    public boolean scanGame(FileChannel channel, Scid5GameInfo info) {
        int length = info.getSg5Length();
        if (length <= 0) {
            return false;
        }
        long offset = info.getSg5Offset();

        if (buffer.length < length) {
            buffer = new byte[Math.max(length, buffer.length * 2)];
        }
        ByteBuffer bb = ByteBuffer.wrap(buffer, 0, length);
        try {
            int read = channel.read(bb, offset);
            if (read < length) {
                return false;
            }
        } catch (Exception e) {
            return false;
        }

        VariationMode mode = (info.getVariationRating() == 0)
                ? VariationMode.SKIP_HISTORY
                : VariationMode.TRACK_HISTORY;
        return scan(buffer, 0, length, mode);
    }

    boolean scanGame(Scid5BlockReader reader, Scid5GameInfo info) {
        if (reader == null || info == null) {
            return false;
        }
        return scanPacked(reader, info.getSg5Offset(), info.getSg5Length(), info.getVariationRating());
    }

    boolean scanPacked(Scid5BlockReader reader,
                       long sg5Offset,
                       int sg5Length,
                       int variationRating) {
        if (reader == null || sg5Length <= 0) {
            return false;
        }
        if (!reader.readSlice(sg5Offset, sg5Length)) {
            return false;
        }

        VariationMode mode = (variationRating == 0)
                ? VariationMode.SKIP_HISTORY
                : VariationMode.TRACK_HISTORY;
        return scan(reader.getData(), reader.getOffset(), reader.getLength(), mode);
    }

    public boolean scan(byte[] sg5, int offset, int dataSize) {
        return scan(sg5, offset, dataSize, VariationMode.TRACK_HISTORY);
    }

    // Isolate per-game decode errors so one corrupt .sg5 record never aborts a chunk.
    boolean scan(byte[] sg5, int offset, int dataSize, VariationMode mode) {
        if (sg5 == null || offset < 0 || dataSize <= 0 || offset > sg5.length - dataSize) {
            return false;
        }
        try {
            return scanStream(sg5, offset, dataSize, mode);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private boolean scanStream(byte[] sg5, int offset, int dataSize, VariationMode mode) {
        boolean trackHistory = (mode == VariationMode.TRACK_HISTORY);
        int pos = offset;
        int end = offset + dataSize;

        // 1. Extra tags section
        while (pos < end) {
            int b = sg5[pos++] & 0xFF;
            if (b == 0) {
                break;
            }
            if (b >= COMMON_TAG_MIN && b <= COMMON_TAG_MAX) {
                if (pos >= end) {
                    return false;
                }
                int valLen = sg5[pos++] & 0xFF;
                if (valLen > end - pos) {
                    return false;
                }
                pos += valLen;
            } else {
                int nameLen = b;
                if (nameLen >= end - pos) {
                    return false;
                }
                pos += nameLen;
                int valLen = sg5[pos++] & 0xFF;
                if (valLen > end - pos) {
                    return false;
                }
                pos += valLen;
            }
        }

        // 2. Start board section
        if (pos >= end) {
            return false;
        }
        int startFlags = sg5[pos++] & 0xFF;
        boolean standardStart = (startFlags & 1) == 0;
        int curWhiteHomePawns = 0xFF;
        int curBlackHomePawns = 0xFF;
        boolean checkHomePawns = standardStart && canCheckHomePawns;

        if (!standardStart) {
            int fenStart = pos;
            while (pos < end && sg5[pos] != 0) {
                pos++;
            }
            if (pos >= end) {
                return false;
            }
            String fen = new String(sg5, fenStart, pos - fenStart, StandardCharsets.US_ASCII);
            pos++; // skip null char
            scidPos.setupFen(fen);
        } else {
            scidPos.stdStart();
        }

        if (matches(scidPos)) {
            return true;
        }

        if (trackHistory) {
            prevPos.copyFrom(scidPos);
        }
        varDepth = 0;
        varOverflow = 0;

        // 3. Move stream
        while (pos < end) {
            int b = sg5[pos++] & 0xFF;
            if (b == TOKEN_END_GAME) {
                break;
            }

            int pieceNum = (b >> 4) & 0x0F;
            int moveCode = b & 0x0F;

            // Handle control tokens before move skipping so NAG bytes (which may
            // equal 0x0D/0x0E/0x0F) and nested '(' / ')' stay aligned on overflow.
            if (pieceNum == 0 && moveCode >= TOKEN_NAG) {
                if (moveCode == TOKEN_NAG) {
                    if (pos >= end) {
                        return false;
                    }
                    pos++; // skip NAG byte
                } else if (moveCode == TOKEN_VAR_START) {
                    // Fallback if .si5 variationRating was stale/0 on a game with variations.
                    if (!trackHistory) {
                        return scanStream(sg5, offset, dataSize, VariationMode.TRACK_HISTORY);
                    }
                    // Save current and parent positions, then rewind one ply to branch parent.
                    if (varDepth < MAX_VAR_DEPTH) {
                        if (savedCurPos[varDepth] == null) {
                            savedCurPos[varDepth] = new ScidPosition();
                            savedPrevPos[varDepth] = new ScidPosition();
                        }
                        savedCurPos[varDepth].copyFrom(scidPos);
                        savedPrevPos[varDepth].copyFrom(prevPos);
                        varDepth++;
                        scidPos.copyFrom(prevPos);
                    } else {
                        varOverflow++;
                    }
                } else if (moveCode == TOKEN_VAR_END) {
                    if (varOverflow > 0) {
                        varOverflow--;
                    } else if (varDepth > 0) {
                        varDepth--;
                        scidPos.copyFrom(savedCurPos[varDepth]);
                        prevPos.copyFrom(savedPrevPos[varDepth]);
                    }
                }
                continue;
            }

            // Skip moves nested deeper than MAX_VAR_DEPTH. Second bytes of 2-byte
            // Queen diagonal moves lie in 0x40..0x7F (pieceNum 4..7), so they never
            // collide with 0x0B..0x0F control tokens and are skipped cleanly here too.
            if (varOverflow > 0) {
                continue;
            }

            if (trackHistory) {
                prevPos.copyFrom(scidPos);
            }

            int from = -1;
            int to = -1;
            int toMove = scidPos.toMove;

            if (pieceNum == 0) {
                if (moveCode == MOVE_NULL) {
                    // Null move
                    scidPos.toMove = 1 - toMove;
                } else if (moveCode <= MOVE_KING_MAX) {
                    // King step
                    if (scidPos.count[toMove] <= 0) {
                        return false;
                    }
                    from = scidPos.list[toMove][0];
                    to = from + KING_DIFFS[moveCode];
                    if (!canApplyMove(from, to, toMove)) {
                        return false;
                    }
                    scidPos.doMove(from, to, ScidPosition.EMPTY, false, false);
                } else if (moveCode == MOVE_CASTLE_Q) {
                    // Queenside Castle (O-O-O)
                    if (scidPos.count[toMove] <= 0) {
                        return false;
                    }
                    from = scidPos.list[toMove][0];
                    to = (toMove == ScidPosition.WHITE) ? SQ_C1 : SQ_C8;
                    if (!canCastle(toMove, from, to, CastleSide.QUEENSIDE)) {
                        return false;
                    }
                    scidPos.doMove(from, to, ScidPosition.EMPTY, false, true);
                } else if (moveCode == MOVE_CASTLE_K) {
                    // Kingside Castle (O-O)
                    if (scidPos.count[toMove] <= 0) {
                        return false;
                    }
                    from = scidPos.list[toMove][0];
                    to = (toMove == ScidPosition.WHITE) ? SQ_G1 : SQ_G8;
                    if (!canCastle(toMove, from, to, CastleSide.KINGSIDE)) {
                        return false;
                    }
                    scidPos.doMove(from, to, ScidPosition.EMPTY, true, false);
                }
            } else {
                if (pieceNum >= scidPos.count[toMove]) {
                    return false;
                }
                from = scidPos.list[toMove][pieceNum];
                if (!isValidSq(from)) {
                    return false;
                }
                int pieceType = scidPos.board[from];
                int promo = ScidPosition.EMPTY;

                switch (pieceType) {
                    case ScidPosition.PAWN -> {
                        to = (toMove == ScidPosition.WHITE)
                                ? (from + PAWN_SQDIFF[moveCode])
                                : (from - PAWN_SQDIFF[moveCode]);
                        promo = PAWN_PROMO[moveCode];
                    }
                    case ScidPosition.BISHOP -> {
                        int targetFile = (moveCode >= 8) ? (moveCode - 8) : moveCode;
                        int fylediff = targetFile - (from & 7);
                        to = (moveCode >= 8) ? (from - 7 * fylediff) : (from + 9 * fylediff);
                    }
                    case ScidPosition.KNIGHT -> {
                        to = from + KNIGHT_SQDIFF[moveCode];
                    }
                    case ScidPosition.QUEEN -> {
                        if (moveCode == (from & 7)) {
                            if (pos >= end) {
                                return false;
                            }
                            int b2 = sg5[pos++] & 0xFF;
                            to = b2 - QUEEN_DIAG_OFFSET;
                        } else if (moveCode >= 8) {
                            to = ((moveCode - 8) << 3) | (from & 7);
                        } else {
                            to = (from & ~7) | moveCode;
                        }
                    }
                    case ScidPosition.ROOK -> {
                        if (moveCode >= 8) {
                            to = ((moveCode - 8) << 3) | (from & 7);
                        } else {
                            to = (from & ~7) | moveCode;
                        }
                    }
                    default -> {
                        return false;
                    }
                }

                if (!canApplyMove(from, to, toMove)) {
                    return false;
                }
                scidPos.doMove(from, to, promo, false, false);
            }

            if (matches(scidPos)) {
                return true;
            }

            // Mid-game pruning (only safe on variation-free mainlines):
            if (!trackHistory && checkHomePawns && varDepth == 0) {
                if (from >= 8 && from <= 15) {
                    curWhiteHomePawns &= ~(1 << (from - 8));
                    if ((curWhiteHomePawns & targetWhiteHomePawns) != targetWhiteHomePawns) {
                        break; // A required white home pawn left its rank!
                    }
                }
                if (from >= 48 && from <= 55) {
                    curBlackHomePawns &= ~(1 << (from - 48));
                    if ((curBlackHomePawns & targetBlackHomePawns) != targetBlackHomePawns) {
                        break; // A required black home pawn left its rank!
                    }
                }
                if (to >= 8 && to <= 15 && (targetWhiteHomePawns & (1 << (to - 8))) != 0) {
                    curWhiteHomePawns &= ~(1 << (to - 8));
                    break; // Required white home pawn captured!
                }
                if (to >= 48 && to <= 55 && (targetBlackHomePawns & (1 << (to - 48))) != 0) {
                    curBlackHomePawns &= ~(1 << (to - 48));
                    break; // Required black home pawn captured!
                }
            }

            if (!trackHistory && !hasWildcards && varDepth == 0) {
                if (scidPos.count[ScidPosition.WHITE] < targetWhitePieces ||
                    scidPos.count[ScidPosition.BLACK] < targetBlackPieces) {
                    break; // Insufficient material to reach target!
                }
            }
        }

        return false;
    }

    private static boolean isValidSq(int sq) {
        return sq >= 0 && sq < BOARD_SQUARES;
    }

    private boolean canApplyMove(int from, int to, int toMove) {
        if (!isValidSq(from) || !isValidSq(to) || from == to) {
            return false;
        }
        int movingPiece = scidPos.board[from];
        if (movingPiece == ScidPosition.EMPTY || scidPos.color[from] != toMove) {
            return false;
        }
        int movingIdx = scidPos.listPos[from];
        if (movingIdx < 0 || movingIdx >= scidPos.count[toMove]) {
            return false;
        }

        int capturedSq = to;
        if (movingPiece == ScidPosition.PAWN
                && scidPos.board[to] == ScidPosition.EMPTY
                && (from & 7) != (to & 7)) {
            capturedSq = (toMove == ScidPosition.WHITE) ? (to - 8) : (to + 8);
            if (!isValidSq(capturedSq)) {
                return false;
            }
        }

        if (scidPos.board[capturedSq] != ScidPosition.EMPTY) {
            int enemy = 1 - toMove;
            if (scidPos.color[capturedSq] != enemy) {
                return false;
            }
            int capturedIdx = scidPos.listPos[capturedSq];
            if (capturedIdx < 0 || capturedIdx >= scidPos.count[enemy]) {
                return false;
            }
        }
        return true;
    }

    private boolean canCastle(int toMove, int from, int to, CastleSide side) {
        if (!isValidSq(from) || !isValidSq(to)) {
            return false;
        }
        if (scidPos.board[from] != ScidPosition.KING || scidPos.color[from] != toMove) {
            return false;
        }
        int rookFrom;
        int rookTo;
        if (side == CastleSide.KINGSIDE) {
            rookFrom = (toMove == ScidPosition.WHITE) ? SQ_H1 : SQ_H8;
            rookTo = (toMove == ScidPosition.WHITE) ? SQ_F1 : SQ_F8;
        } else {
            rookFrom = (toMove == ScidPosition.WHITE) ? SQ_A1 : SQ_A8;
            rookTo = (toMove == ScidPosition.WHITE) ? SQ_D1 : SQ_D8;
        }
        if (scidPos.board[rookFrom] != ScidPosition.ROOK || scidPos.color[rookFrom] != toMove) {
            return false;
        }
        int rookIdx = scidPos.listPos[rookFrom];
        if (rookIdx < 0 || rookIdx >= scidPos.count[toMove]) {
            return false;
        }
        if (scidPos.board[to] != ScidPosition.EMPTY && to != from && to != rookFrom) {
            return false;
        }
        return scidPos.board[rookTo] == ScidPosition.EMPTY || rookTo == from || rookTo == rookFrom;
    }
}
