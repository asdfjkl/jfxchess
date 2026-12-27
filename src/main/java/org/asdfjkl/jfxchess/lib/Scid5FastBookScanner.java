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

// Single-threaded, allocation-free SCID5 main-line opening scanner with incremental Polyglot Zobrist hashing.
final class Scid5FastBookScanner {

    private static final int BOARD_SQUARES = 64;
    private static final int FILE_MASK = 7;
    private static final int RANK_SHIFT = 3;
    private static final int DOUBLE_PUSH_DELTA = 16;
    private static final int EP_CAPTURE_OFFSET = 8;

    private static final int END_OF_GAME_BYTE = 0x0F;
    private static final int COMMON_TAG_MIN = 241;
    private static final int COMMON_TAG_MAX = 250;
    private static final int START_FLAG_CUSTOM_FEN = 1;
    private static final int VARIANT_STANDARD = 0;

    private static final int CODE_NULL_MOVE = 0;
    private static final int CODE_KING_MAX = 8;
    private static final int CODE_CASTLE_Q = 9;
    private static final int CODE_CASTLE_K = 10;
    private static final int CODE_NAG = 11;
    private static final int CODE_COMMENT = 12;
    private static final int CODE_VAR_START = 13;
    private static final int QUEEN_DIAG_OFFSET = 64;

    private static final int SQ_A1 = 0;
    private static final int SQ_C1 = 2;
    private static final int SQ_D1 = 3;
    private static final int SQ_E1 = 4;
    private static final int SQ_F1 = 5;
    private static final int SQ_G1 = 6;
    private static final int SQ_H1 = 7;
    private static final int SQ_A8 = 56;
    private static final int SQ_C8 = 58;
    private static final int SQ_D8 = 59;
    private static final int SQ_E8 = 60;
    private static final int SQ_F8 = 61;
    private static final int SQ_G8 = 62;
    private static final int SQ_H8 = 63;

    private static final int CASTLE_WK_BIT = 1;
    private static final int CASTLE_WQ_BIT = 2;
    private static final int CASTLE_BK_BIT = 4;
    private static final int CASTLE_BQ_BIT = 8;
    private static final int ALL_CASTLES = 0x0F;

    private static final int POLY_FROM_SHIFT = 6;
    private static final int POLY_PROMO_SHIFT = 12;

    private static final int[] KING_DIFFS = {0, -9, -8, -7, -1, 1, 7, 8, 9};
    private static final int[] KNIGHT_SQDIFF = {
            0, -17, -15, -10, -6, 6, 10, 15, 17, 0, 0, 0, 0, 0, 0, 0
    };
    private static final int[] PAWN_SQDIFF = {
            7, 8, 9, 7, 8, 9, 7, 8, 9, 7, 8, 9, 7, 8, 9, 16
    };
    private static final int[] PAWN_PROMO = {
            ScidPosition.EMPTY, ScidPosition.EMPTY, ScidPosition.EMPTY,
            ScidPosition.QUEEN, ScidPosition.QUEEN, ScidPosition.QUEEN,
            ScidPosition.ROOK, ScidPosition.ROOK, ScidPosition.ROOK,
            ScidPosition.BISHOP, ScidPosition.BISHOP, ScidPosition.BISHOP,
            ScidPosition.KNIGHT, ScidPosition.KNIGHT, ScidPosition.KNIGHT,
            ScidPosition.EMPTY
    };

    // Map (ScidPosition color, piece type 1..6) to Polyglot piece kind (0..11).
    private static final int[][] POLY_PIECE_KIND = {
            {0, 11, 9, 7, 5, 3, 1},
            {0, 10, 8, 6, 4, 2, 0}
    };

    // Map ScidPosition promotion piece (2=Q, 3=R, 4=B, 5=N) to Polyglot 3-bit promo code.
    private static final int[] POLY_PROMO_CODE = {0, 0, 4, 3, 2, 1, 0};

    private static final int[] CASTLE_SQUARE_MASK = new int[BOARD_SQUARES];
    private static final long[] CASTLE_HASH = new long[ALL_CASTLES + 1];
    private static final long INITIAL_BASE_HASH;

    static {
        Arrays.fill(CASTLE_SQUARE_MASK, ALL_CASTLES);
        CASTLE_SQUARE_MASK[SQ_E1] = ~(CASTLE_WK_BIT | CASTLE_WQ_BIT) & ALL_CASTLES;
        CASTLE_SQUARE_MASK[SQ_H1] = ~CASTLE_WK_BIT & ALL_CASTLES;
        CASTLE_SQUARE_MASK[SQ_A1] = ~CASTLE_WQ_BIT & ALL_CASTLES;
        CASTLE_SQUARE_MASK[SQ_E8] = ~(CASTLE_BK_BIT | CASTLE_BQ_BIT) & ALL_CASTLES;
        CASTLE_SQUARE_MASK[SQ_H8] = ~CASTLE_BK_BIT & ALL_CASTLES;
        CASTLE_SQUARE_MASK[SQ_A8] = ~CASTLE_BQ_BIT & ALL_CASTLES;

        for (int mask = 0; mask <= ALL_CASTLES; mask++) {
            long h = 0L;
            if ((mask & CASTLE_WK_BIT) != 0) {
                h ^= CONSTANTS.POLYGLOT_RANDOM_64[CONSTANTS.RANDOM_CASTLE];
            }
            if ((mask & CASTLE_WQ_BIT) != 0) {
                h ^= CONSTANTS.POLYGLOT_RANDOM_64[CONSTANTS.RANDOM_CASTLE + 1];
            }
            if ((mask & CASTLE_BK_BIT) != 0) {
                h ^= CONSTANTS.POLYGLOT_RANDOM_64[CONSTANTS.RANDOM_CASTLE + 2];
            }
            if ((mask & CASTLE_BQ_BIT) != 0) {
                h ^= CONSTANTS.POLYGLOT_RANDOM_64[CONSTANTS.RANDOM_CASTLE + 3];
            }
            CASTLE_HASH[mask] = h;
        }

        INITIAL_BASE_HASH = new Board(true).getZobrist();
    }

    private enum CastleMove {
        NONE,
        KINGSIDE,
        QUEENSIDE
    }

    private final ScidPosition scidPos = new ScidPosition();

    void scanGame(Scid5BlockReader reader,
                  Scid5GameInfo info,
                  int maxPlies,
                  OpeningMoveVisitor visitor) {
        if (info.isModified() && info.getModifiedGame() != null) {
            PolyglotExtBuilder.visitGameMoves(info, info.getModifiedGame(), maxPlies, visitor);
            return;
        }

        int length = info.getSg5Length();
        if (length <= 0) {
            return;
        }
        if (!reader.readSlice(info.getSg5Offset(), length)) {
            return;
        }

        byte[] data = reader.getData();
        int offset = reader.getOffset();
        int dataSize = reader.getLength();

        if (needsFallback(info)) {
            fallbackFromPly(data, offset, dataSize, info, 1, maxPlies, visitor);
            return;
        }

        int resultCode = PolyglotExtBuilder.parseResultCode(info.getResult());
        int whiteElo = Math.max(0, info.getWhiteEloVal());
        int blackElo = Math.max(0, info.getBlackEloVal());
        scanBlob(data, offset, dataSize, info, null, -1, resultCode, whiteElo, blackElo, maxPlies, visitor);
    }

    // Fast path reading .si5 metadata from packed chunks; materializes Scid5GameInfo only on fallback.
    void scanPacked(Scid5BlockReader reader,
                    Scid5PackedIndex.Snapshot snap,
                    int gameNumber,
                    int maxPlies,
                    OpeningMoveVisitor visitor) {
        Game modGame = snap.getModifiedGame(gameNumber);
        if (modGame != null) {
            Scid5GameInfo info = snap.materialize(gameNumber);
            PolyglotExtBuilder.visitGameMoves(info, modGame, maxPlies, visitor);
            return;
        }

        int length = snap.sg5Length(gameNumber);
        if (length <= 0) {
            return;
        }
        if (!reader.readSlice(snap.sg5Offset(gameNumber), length)) {
            return;
        }

        byte[] data = reader.getData();
        int offset = reader.getOffset();
        int dataSize = reader.getLength();

        int flags = snap.flags(gameNumber);
        boolean customStart = (flags & Scid5GameInfo.FLAG_CUSTOM_START) != 0;
        if (customStart || snap.variant(gameNumber) != VARIANT_STANDARD || snap.variationRating(gameNumber) > 0) {
            fallbackFromPly(data, offset, dataSize, snap.materialize(gameNumber), 1, maxPlies, visitor);
            return;
        }

        int resultCode = PolyglotExtBuilder.parseResultCode(
                Scid5GameInfo.decodeResult(snap.resultCode(gameNumber)));
        int whiteElo = Math.max(0, snap.whiteElo(gameNumber));
        int blackElo = Math.max(0, snap.blackElo(gameNumber));
        scanBlob(data, offset, dataSize, null, snap, gameNumber, resultCode, whiteElo, blackElo, maxPlies, visitor);
    }

    private static boolean needsFallback(Scid5GameInfo info) {
        return info.hasCustomStart()
                || info.getVariant() != VARIANT_STANDARD
                || info.getVariationRating() > 0;
    }

    private void scanBlob(byte[] sg5,
                          int offset,
                          int dataSize,
                          Scid5GameInfo info,
                          Scid5PackedIndex.Snapshot snap,
                          int gameNumber,
                          int resultCode,
                          int whiteElo,
                          int blackElo,
                          int maxPlies,
                          OpeningMoveVisitor visitor) {
        if (sg5 == null || offset < 0 || dataSize <= 0 || offset > sg5.length - dataSize) {
            return;
        }
        int end = offset + dataSize;
        int pos = skipExtraTags(sg5, offset, end);
        if (pos >= end) {
            return;
        }

        int startFlags = sg5[pos++] & 0xFF;
        if ((startFlags & START_FLAG_CUSTOM_FEN) != 0) {
            Scid5GameInfo resolved = (info != null) ? info : snap.materialize(gameNumber);
            fallbackFromPly(sg5, offset, dataSize, resolved, 1, maxPlies, visitor);
            return;
        }

        scidPos.stdStart();
        long baseHash = INITIAL_BASE_HASH;
        long epHash = 0L;
        int castleMask = ALL_CASTLES;
        int ply = 1;

        while (pos < end && ply <= maxPlies) {
            int b = sg5[pos++] & 0xFF;
            if (b == END_OF_GAME_BYTE) {
                break;
            }

            int pieceNum = (b >> 4) & 0x0F;
            int moveCode = b & 0x0F;

            int from;
            int to;
            int promo = ScidPosition.EMPTY;
            CastleMove castle = CastleMove.NONE;
            int mover = scidPos.toMove;

            if (pieceNum == 0) {
                if (moveCode == CODE_NULL_MOVE) {
                    break;
                }
                if (moveCode == CODE_NAG) {
                    if (pos >= end) {
                        return;
                    }
                    pos++;
                    continue;
                }
                if (moveCode == CODE_COMMENT) {
                    continue;
                }
                if (moveCode == CODE_VAR_START) {
                    // Index variationRating was stale; finish remaining plies via full decoder.
                    Scid5GameInfo resolved = (info != null) ? info : snap.materialize(gameNumber);
                    fallbackFromPly(sg5, offset, dataSize, resolved, ply, maxPlies, visitor);
                    return;
                }
                if (scidPos.count[mover] <= 0) {
                    break;
                }
                if (moveCode <= CODE_KING_MAX) {
                    from = scidPos.list[mover][0];
                    to = from + KING_DIFFS[moveCode];
                } else if (moveCode == CODE_CASTLE_Q) {
                    from = scidPos.list[mover][0];
                    to = (mover == ScidPosition.WHITE) ? SQ_C1 : SQ_C8;
                    castle = CastleMove.QUEENSIDE;
                } else if (moveCode == CODE_CASTLE_K) {
                    from = scidPos.list[mover][0];
                    to = (mover == ScidPosition.WHITE) ? SQ_G1 : SQ_G8;
                    castle = CastleMove.KINGSIDE;
                } else {
                    continue;
                }
            } else {
                if (pieceNum >= scidPos.count[mover]) {
                    break;
                }
                from = scidPos.list[mover][pieceNum];
                if (!isValidSq(from)) {
                    break;
                }
                int pieceType = scidPos.board[from];
                switch (pieceType) {
                    case ScidPosition.PAWN -> {
                        to = (mover == ScidPosition.WHITE)
                                ? (from + PAWN_SQDIFF[moveCode])
                                : (from - PAWN_SQDIFF[moveCode]);
                        promo = PAWN_PROMO[moveCode];
                    }
                    case ScidPosition.BISHOP -> {
                        int targetFile = (moveCode >= 8) ? (moveCode - 8) : moveCode;
                        int fileDiff = targetFile - (from & FILE_MASK);
                        to = (moveCode >= 8) ? (from - 7 * fileDiff) : (from + 9 * fileDiff);
                    }
                    case ScidPosition.KNIGHT -> to = from + KNIGHT_SQDIFF[moveCode];
                    case ScidPosition.QUEEN -> {
                        if (moveCode == (from & FILE_MASK)) {
                            if (pos >= end) {
                                return;
                            }
                            to = (sg5[pos++] & 0xFF) - QUEEN_DIAG_OFFSET;
                        } else if (moveCode >= 8) {
                            to = ((moveCode - 8) << RANK_SHIFT) | (from & FILE_MASK);
                        } else {
                            to = (from & ~FILE_MASK) | moveCode;
                        }
                    }
                    case ScidPosition.ROOK -> {
                        if (moveCode >= 8) {
                            to = ((moveCode - 8) << RANK_SHIFT) | (from & FILE_MASK);
                        } else {
                            to = (from & ~FILE_MASK) | moveCode;
                        }
                    }
                    default -> {
                        return;
                    }
                }
            }

            if (castle != CastleMove.NONE) {
                if (!canCastle(mover, from, to, castle)) {
                    break;
                }
            } else if (!canApplyMove(from, to, mover)) {
                break;
            }

            int polyMove = encodePolyMove(from, to, promo, mover, castle);
            int moverElo = (mover == ScidPosition.WHITE) ? whiteElo : blackElo;
            visitor.onMove(baseHash ^ epHash, polyMove, resultCode, moverElo);

            int movingPiece = scidPos.board[from];
            baseHash = updateBaseHash(baseHash, from, to, promo, mover, movingPiece, castle);

            int nextCastle = castleMask & CASTLE_SQUARE_MASK[from] & CASTLE_SQUARE_MASK[to];
            if (nextCastle != castleMask) {
                baseHash ^= CASTLE_HASH[castleMask] ^ CASTLE_HASH[nextCastle];
                castleMask = nextCastle;
            }

            scidPos.doMove(from, to, promo,
                    castle == CastleMove.KINGSIDE,
                    castle == CastleMove.QUEENSIDE);
            epHash = computeEpHash(from, to, movingPiece, 1 - mover);
            ply++;
        }
    }

    private long updateBaseHash(long baseHash,
                                int from,
                                int to,
                                int promo,
                                int mover,
                                int movingPiece,
                                CastleMove castle) {
        long hash = baseHash ^ CONSTANTS.POLYGLOT_RANDOM_64[CONSTANTS.RANDOM_TURN];
        int enemy = 1 - mover;

        if (castle == CastleMove.KINGSIDE) {
            int rookFrom = (mover == ScidPosition.WHITE) ? SQ_H1 : SQ_H8;
            int rookTo = (mover == ScidPosition.WHITE) ? SQ_F1 : SQ_F8;
            hash ^= pieceKey(mover, ScidPosition.KING, from);
            hash ^= pieceKey(mover, ScidPosition.KING, to);
            hash ^= pieceKey(mover, ScidPosition.ROOK, rookFrom);
            hash ^= pieceKey(mover, ScidPosition.ROOK, rookTo);
            return hash;
        }

        if (castle == CastleMove.QUEENSIDE) {
            int rookFrom = (mover == ScidPosition.WHITE) ? SQ_A1 : SQ_A8;
            int rookTo = (mover == ScidPosition.WHITE) ? SQ_D1 : SQ_D8;
            hash ^= pieceKey(mover, ScidPosition.KING, from);
            hash ^= pieceKey(mover, ScidPosition.KING, to);
            hash ^= pieceKey(mover, ScidPosition.ROOK, rookFrom);
            hash ^= pieceKey(mover, ScidPosition.ROOK, rookTo);
            return hash;
        }

        hash ^= pieceKey(mover, movingPiece, from);

        int captured = scidPos.board[to];
        if (captured != ScidPosition.EMPTY) {
            hash ^= pieceKey(enemy, captured, to);
        } else if (movingPiece == ScidPosition.PAWN && (from & FILE_MASK) != (to & FILE_MASK)) {
            int epCapturedSq = (mover == ScidPosition.WHITE)
                    ? (to - EP_CAPTURE_OFFSET)
                    : (to + EP_CAPTURE_OFFSET);
            hash ^= pieceKey(enemy, ScidPosition.PAWN, epCapturedSq);
        }

        int placedPiece = (promo != ScidPosition.EMPTY) ? promo : movingPiece;
        hash ^= pieceKey(mover, placedPiece, to);
        return hash;
    }

    private long computeEpHash(int from, int to, int movingPiece, int enemy) {
        if (movingPiece != ScidPosition.PAWN) {
            return 0L;
        }
        int delta = to - from;
        if (delta != DOUBLE_PUSH_DELTA && delta != -DOUBLE_PUSH_DELTA) {
            return 0L;
        }

        int file = to & FILE_MASK;
        if (file > 0
                && scidPos.board[to - 1] == ScidPosition.PAWN
                && scidPos.color[to - 1] == enemy) {
            return CONSTANTS.POLYGLOT_RANDOM_64[CONSTANTS.RANDOM_EN_PASSENT + file];
        }
        if (file < FILE_MASK
                && scidPos.board[to + 1] == ScidPosition.PAWN
                && scidPos.color[to + 1] == enemy) {
            return CONSTANTS.POLYGLOT_RANDOM_64[CONSTANTS.RANDOM_EN_PASSENT + file];
        }
        return 0L;
    }

    private static long pieceKey(int color, int pieceType, int sq) {
        return CONSTANTS.POLYGLOT_RANDOM_64[(POLY_PIECE_KIND[color][pieceType] << 6) + sq];
    }

    private static int encodePolyMove(int from, int to, int promo, int mover, CastleMove castle) {
        int polyTo = to;
        if (castle == CastleMove.KINGSIDE) {
            polyTo = (mover == ScidPosition.WHITE) ? SQ_H1 : SQ_H8;
        } else if (castle == CastleMove.QUEENSIDE) {
            polyTo = (mover == ScidPosition.WHITE) ? SQ_A1 : SQ_A8;
        }
        return (POLY_PROMO_CODE[promo] << POLY_PROMO_SHIFT)
                | (from << POLY_FROM_SHIFT)
                | polyTo;
    }

    private static boolean isValidSq(int sq) {
        return sq >= 0 && sq < BOARD_SQUARES;
    }

    private boolean canApplyMove(int from, int to, int mover) {
        if (!isValidSq(from) || !isValidSq(to) || from == to) {
            return false;
        }
        int movingPiece = scidPos.board[from];
        if (movingPiece == ScidPosition.EMPTY || scidPos.color[from] != mover) {
            return false;
        }
        int movingIdx = scidPos.listPos[from];
        if (movingIdx < 0 || movingIdx >= scidPos.count[mover]) {
            return false;
        }

        int capturedSq = to;
        if (movingPiece == ScidPosition.PAWN
                && scidPos.board[to] == ScidPosition.EMPTY
                && (from & FILE_MASK) != (to & FILE_MASK)) {
            capturedSq = (mover == ScidPosition.WHITE)
                    ? (to - EP_CAPTURE_OFFSET)
                    : (to + EP_CAPTURE_OFFSET);
            if (!isValidSq(capturedSq)) {
                return false;
            }
        }

        if (scidPos.board[capturedSq] != ScidPosition.EMPTY) {
            int enemy = 1 - mover;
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

    private boolean canCastle(int mover, int from, int to, CastleMove castle) {
        if (!isValidSq(from) || !isValidSq(to)) {
            return false;
        }
        if (scidPos.board[from] != ScidPosition.KING || scidPos.color[from] != mover) {
            return false;
        }
        int rookFrom;
        int rookTo;
        if (castle == CastleMove.KINGSIDE) {
            rookFrom = (mover == ScidPosition.WHITE) ? SQ_H1 : SQ_H8;
            rookTo = (mover == ScidPosition.WHITE) ? SQ_F1 : SQ_F8;
        } else {
            rookFrom = (mover == ScidPosition.WHITE) ? SQ_A1 : SQ_A8;
            rookTo = (mover == ScidPosition.WHITE) ? SQ_D1 : SQ_D8;
        }
        if (scidPos.board[rookFrom] != ScidPosition.ROOK || scidPos.color[rookFrom] != mover) {
            return false;
        }
        int rookIdx = scidPos.listPos[rookFrom];
        if (rookIdx < 0 || rookIdx >= scidPos.count[mover]) {
            return false;
        }
        if (scidPos.board[to] != ScidPosition.EMPTY && to != from && to != rookFrom) {
            return false;
        }
        return scidPos.board[rookTo] == ScidPosition.EMPTY || rookTo == from || rookTo == rookFrom;
    }

    private static int skipExtraTags(byte[] sg5, int offset, int end) {
        int pos = offset;
        while (pos < end) {
            int b = sg5[pos++] & 0xFF;
            if (b == 0) {
                break;
            }
            if (b >= COMMON_TAG_MIN && b <= COMMON_TAG_MAX) {
                if (pos >= end) {
                    return end;
                }
                int valLen = sg5[pos++] & 0xFF;
                if (valLen > end - pos) {
                    return end;
                }
                pos += valLen;
            } else {
                if (b >= end - pos) {
                    return end;
                }
                pos += b;
                int valLen = sg5[pos++] & 0xFF;
                if (valLen > end - pos) {
                    return end;
                }
                pos += valLen;
            }
        }
        return pos;
    }

    private static void fallbackFromPly(byte[] sg5,
                                        int offset,
                                        int dataSize,
                                        Scid5GameInfo info,
                                        int startPly,
                                        int maxPlies,
                                        OpeningMoveVisitor visitor) {
        Game game = Scid5MoveDecoder.decode(sg5, offset, dataSize, info);
        PolyglotExtBuilder.visitGameMoves(info, game, startPly, maxPlies, visitor);
    }
}
