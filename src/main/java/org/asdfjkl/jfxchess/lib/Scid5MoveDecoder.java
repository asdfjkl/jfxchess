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

import java.nio.charset.StandardCharsets;
import java.util.*;

import static org.asdfjkl.jfxchess.lib.ScidPosition.*;

/**
 * Decodes game data blobs from SCID 5 (.sg5) files into {@link Game} instances.
 */
public class Scid5MoveDecoder {

    // Common tags table (codes 241..250)
    private static final String[] COMMON_TAGS = {
            "WhiteCountry", "BlackCountry", "Annotator", "PlyCount",
            "EventDate", "Opening", "Variation", "Setup", "Source", "SetUp"
    };

    private static final int BOARD_SQUARES = 64;
    private static final int COMMON_TAG_MIN = 241;
    private static final int COMMON_TAG_MAX = 250;
    private static final int START_FLAG_CUSTOM_FEN = 1;
    private static final int MOVE_NULL = 0;
    private static final int MOVE_KING_MAX = 8;
    private static final int MOVE_CASTLE_Q = 9;
    private static final int MOVE_CASTLE_K = 10;
    private static final int TOKEN_NAG = 11;
    private static final int TOKEN_COMMENT = 12;
    private static final int TOKEN_VAR_START = 13;
    private static final int TOKEN_VAR_END = 14;
    private static final int TOKEN_END_GAME = 0x0F;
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

    private static final int[] KING_DIFFS = {0, -9, -8, -7, -1, 1, 7, 8, 9};
    private static final int[] KNIGHT_SQDIFF = {0, -17, -15, -10, -6, 6, 10, 15, 17, 0, 0, 0, 0, 0, 0, 0};
    private static final int[] PAWN_SQDIFF = {7, 8, 9, 7, 8, 9, 7, 8, 9, 7, 8, 9, 7, 8, 9, 16};
    private static final int[] PAWN_PROMO = {
            EMPTY, EMPTY, EMPTY, QUEEN, QUEEN, QUEEN, ROOK, ROOK, ROOK,
            BISHOP, BISHOP, BISHOP, KNIGHT, KNIGHT, KNIGHT, EMPTY
    };

    private enum CastleSide {
        KINGSIDE,
        QUEENSIDE
    }

    /**
     * Decodes a SCID5 game blob into a Game object.
     *
     * @param sg5      the byte array containing game data
     * @param offset   start offset of the game blob
     * @param dataSize length of the game blob in bytes
     * @param info     metadata from index/namebase, or null
     * @return the fully reconstructed Game object
     */
    public static Game decode(byte[] sg5, int offset, int dataSize, Scid5GameInfo info) {
        Game game = new Game();

        // 1. Populate standard PGN headers from GameInfo if available
        if (info != null) {
            game.setHeader("Event", info.getEvent());
            game.setHeader("Site", info.getSite());
            game.setHeader("Date", info.getDate());
            game.setHeader("Round", info.getRound());
            game.setHeader("White", info.getWhite());
            game.setHeader("Black", info.getBlack());
            game.setHeader("Result", info.getResult());
            if (info.getEco() != null && !info.getEco().isEmpty()) {
                game.setHeader("ECO", info.getEco());
            }
            if (info.getWhiteElo() != null && !info.getWhiteElo().isEmpty()) {
                game.setHeader("WhiteElo", info.getWhiteElo());
            }
            if (info.getBlackElo() != null && !info.getBlackElo().isEmpty()) {
                game.setHeader("BlackElo", info.getBlackElo());
            }

            if ("1-0".equals(info.getResult())) {
                game.setResult(CONSTANTS.RES_WHITE_WINS);
            } else if ("0-1".equals(info.getResult())) {
                game.setResult(CONSTANTS.RES_BLACK_WINS);
            } else if ("1/2-1/2".equals(info.getResult())) {
                game.setResult(CONSTANTS.RES_DRAW);
            } else {
                game.setResult(CONSTANTS.RES_UNDEF);
            }
        }

        if (sg5 == null || offset < 0 || dataSize <= 0 || offset >= sg5.length) {
            game.getRootNode().setBoard(new Board(true));
            return game;
        }
        int pos = offset;
        int end = offset + Math.min(dataSize, sg5.length - offset);

        // 2. Extra tags section
        while (pos < end) {
            int b = sg5[pos++] & 0xFF;
            if (b == 0) {
                break; // End of extra tags section
            }
            if (b >= COMMON_TAG_MIN && b <= COMMON_TAG_MAX) {
                if (pos >= end) {
                    break;
                }
                String tagName = COMMON_TAGS[b - COMMON_TAG_MIN];
                int valLen = sg5[pos++] & 0xFF;
                if (valLen > end - pos) {
                    pos = end;
                    break;
                }
                String val = new String(sg5, pos, valLen, StandardCharsets.UTF_8);
                pos += valLen;
                game.setHeader(tagName, val);
            } else {
                int nameLen = b;
                if (nameLen >= end - pos) {
                    pos = end;
                    break;
                }
                String tagName = new String(sg5, pos, nameLen, StandardCharsets.UTF_8);
                pos += nameLen;
                int valLen = sg5[pos++] & 0xFF;
                if (valLen > end - pos) {
                    pos = end;
                    break;
                }
                String val = new String(sg5, pos, valLen, StandardCharsets.UTF_8);
                pos += valLen;
                game.setHeader(tagName, val);
            }
        }

        // 3. Start board section
        if (pos >= end) {
            game.getRootNode().setBoard(new Board(true));
            return game;
        }
        int startFlags = sg5[pos++] & 0xFF;
        ScidPosition scidPos = new ScidPosition();
        Board rootBoard;

        if ((startFlags & START_FLAG_CUSTOM_FEN) != 0) {
            int fenStart = pos;
            while (pos < end && sg5[pos] != 0) {
                pos++;
            }
            if (pos >= end) {
                game.getRootNode().setBoard(new Board(true));
                return game;
            }
            String fen = new String(sg5, fenStart, pos - fenStart, StandardCharsets.US_ASCII);
            pos++; // skip null char
            try {
                rootBoard = new Board(fen);
                scidPos.setupFen(fen);
                game.setHeader("SetUp", "1");
            } catch (IllegalArgumentException e) {
                game.getRootNode().setBoard(new Board(true));
                return game;
            }
        } else {
            rootBoard = new Board(true);
            scidPos.stdStart();
        }
        game.getRootNode().setBoard(rootBoard);

        // 4. Move stream & Comments
        GameNode currentNode = game.getRootNode();
        Map<GameNode, ScidPosition> nodePositions = new HashMap<>();
        nodePositions.put(currentNode, scidPos.copy());
        Stack<Scid5DecoderState> varStack = new Stack<>();
        List<GameNode> commentNodes = new ArrayList<>();
        boolean reachedEndOfMoves = false;

        while (pos < end) {
            int b = sg5[pos++] & 0xFF;
            if (b == TOKEN_END_GAME) { // ENCODE_END_GAME
                reachedEndOfMoves = true;
                break;
            }

            int pieceNum = (b >> 4) & 0x0F;
            int moveCode = b & 0x0F;
            int toMove = scidPos.toMove;

            if (pieceNum == 0) {
                // King moves and special tokens
                if (moveCode == MOVE_NULL) {
                    // Null move
                    Move m = new Move();
                    m.isNullMove = true;
                    currentNode = applyDecodedMove(currentNode, m);
                    scidPos.toMove = 1 - toMove;
                    nodePositions.put(currentNode, scidPos.copy());
                } else if (moveCode <= MOVE_KING_MAX) {
                    // King step
                    if (scidPos.count[toMove] <= 0) {
                        break;
                    }
                    int from = scidPos.list[toMove][0];
                    int to = from + KING_DIFFS[moveCode];
                    if (!canApplyMove(scidPos, from, to, toMove)) {
                        break;
                    }
                    Move m = createMove(from, to, EMPTY);
                    currentNode = applyDecodedMove(currentNode, m);
                    scidPos.doMove(from, to, EMPTY, false, false);
                    nodePositions.put(currentNode, scidPos.copy());
                } else if (moveCode == MOVE_CASTLE_Q) {
                    // Queenside Castle (O-O-O)
                    if (scidPos.count[toMove] <= 0) {
                        break;
                    }
                    int from = scidPos.list[toMove][0];
                    int to = (toMove == WHITE) ? SQ_C1 : SQ_C8;
                    if (!canCastle(scidPos, toMove, from, to, CastleSide.QUEENSIDE)) {
                        break;
                    }
                    Move m = createMove(from, to, EMPTY);
                    currentNode = applyDecodedMove(currentNode, m);
                    scidPos.doMove(from, to, EMPTY, false, true);
                    nodePositions.put(currentNode, scidPos.copy());
                } else if (moveCode == MOVE_CASTLE_K) {
                    // Kingside Castle (O-O)
                    if (scidPos.count[toMove] <= 0) {
                        break;
                    }
                    int from = scidPos.list[toMove][0];
                    int to = (toMove == WHITE) ? SQ_G1 : SQ_G8;
                    if (!canCastle(scidPos, toMove, from, to, CastleSide.KINGSIDE)) {
                        break;
                    }
                    Move m = createMove(from, to, EMPTY);
                    currentNode = applyDecodedMove(currentNode, m);
                    scidPos.doMove(from, to, EMPTY, true, false);
                    nodePositions.put(currentNode, scidPos.copy());
                } else if (moveCode == TOKEN_NAG) {
                    // NAG annotation
                    if (pos >= end) {
                        break;
                    }
                    int nag = sg5[pos++] & 0xFF;
                    currentNode.addNag(nag);
                } else if (moveCode == TOKEN_COMMENT) {
                    // Comment marker
                    commentNodes.add(currentNode);
                } else if (moveCode == TOKEN_VAR_START) {
                    // Start Variation '('
                    varStack.push(new Scid5DecoderState(currentNode, scidPos.copy()));
                    GameNode parent = currentNode.getParent();
                    if (parent != null) {
                        currentNode = parent;
                        ScidPosition parentPos = nodePositions.get(parent);
                        if (parentPos != null) {
                            scidPos = parentPos.copy();
                        }
                    }
                } else if (moveCode == TOKEN_VAR_END) {
                    // End Variation ')'
                    if (!varStack.isEmpty()) {
                        Scid5DecoderState state = varStack.pop();
                        currentNode = state.node;
                        scidPos = state.pos;
                    }
                }
                continue;
            }

            // Normal piece moves (pieceNum >= 1)
            if (pieceNum >= scidPos.count[toMove]) {
                break;
            }
            int from = scidPos.list[toMove][pieceNum];
            if (!isValidSq(from)) {
                break;
            }
            int pieceType = scidPos.board[from];
            int to = -1;
            int promo = EMPTY;

            switch (pieceType) {
                case PAWN -> {
                    to = (toMove == WHITE) ? (from + PAWN_SQDIFF[moveCode]) : (from - PAWN_SQDIFF[moveCode]);
                    promo = PAWN_PROMO[moveCode];
                }
                case BISHOP -> {
                    int targetFile = (moveCode >= 8) ? (moveCode - 8) : moveCode;
                    int fylediff = targetFile - (from & 7);
                    to = (moveCode >= 8) ? (from - 7 * fylediff) : (from + 9 * fylediff);
                }
                case KNIGHT -> {
                    to = from + KNIGHT_SQDIFF[moveCode];
                }
                case QUEEN -> {
                    if (moveCode == (from & 7)) { // 2-byte diagonal move
                        if (pos >= end) {
                            to = -1;
                            break;
                        }
                        int b2 = sg5[pos++] & 0xFF;
                        to = b2 - QUEEN_DIAG_OFFSET;
                    } else if (moveCode >= 8) {
                        to = ((moveCode - 8) << 3) | (from & 7);
                    } else {
                        to = (from & ~7) | moveCode;
                    }
                }
                case ROOK -> {
                    if (moveCode >= 8) {
                        to = ((moveCode - 8) << 3) | (from & 7);
                    } else {
                        to = (from & ~7) | moveCode;
                    }
                }
                default -> {
                    to = -1;
                }
            }

            if (!canApplyMove(scidPos, from, to, toMove)) {
                break;
            }

            Move m = createMove(from, to, promo);
            currentNode = applyDecodedMove(currentNode, m);
            scidPos.doMove(from, to, promo, false, false);
            nodePositions.put(currentNode, scidPos.copy());
        }

        // 5. Read Section 4 Comments and associate them with commentNodes
        if (reachedEndOfMoves) {
            List<String> comments = new ArrayList<>();
            while (pos < end) {
                int commentStart = pos;
                while (pos < end && sg5[pos] != 0) {
                    pos++;
                }
                comments.add(new String(sg5, commentStart, pos - commentStart, StandardCharsets.UTF_8));
                if (pos < end) {
                    pos++; // skip null terminator
                }
            }

            for (int i = 0; i < commentNodes.size() && i < comments.size(); i++) {
                GameNode node = commentNodes.get(i);
                String comment = comments.get(i);
                BoardMarkupCodec.applyComment(node, comment, BoardMarkupCodec.CommentDialect.SCID);
            }
        }

        return game;
    }

    private static boolean isValidSq(int sq) {
        return sq >= 0 && sq < BOARD_SQUARES;
    }

    private static boolean canApplyMove(ScidPosition scidPos, int from, int to, int toMove) {
        if (!isValidSq(from) || !isValidSq(to) || from == to) {
            return false;
        }
        int movingPiece = scidPos.board[from];
        if (movingPiece == EMPTY || scidPos.color[from] != toMove) {
            return false;
        }
        int movingIdx = scidPos.listPos[from];
        if (movingIdx < 0 || movingIdx >= scidPos.count[toMove]) {
            return false;
        }

        int capturedSq = to;
        if (movingPiece == PAWN && scidPos.board[to] == EMPTY && (from & 7) != (to & 7)) {
            capturedSq = (toMove == WHITE) ? (to - 8) : (to + 8);
            if (!isValidSq(capturedSq)) {
                return false;
            }
        }

        if (scidPos.board[capturedSq] != EMPTY) {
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

    private static boolean canCastle(ScidPosition scidPos, int toMove, int from, int to, CastleSide side) {
        if (!isValidSq(from) || !isValidSq(to)) {
            return false;
        }
        if (scidPos.board[from] != KING || scidPos.color[from] != toMove) {
            return false;
        }
        int rookFrom;
        int rookTo;
        if (side == CastleSide.KINGSIDE) {
            rookFrom = (toMove == WHITE) ? SQ_H1 : SQ_H8;
            rookTo = (toMove == WHITE) ? SQ_F1 : SQ_F8;
        } else {
            rookFrom = (toMove == WHITE) ? SQ_A1 : SQ_A8;
            rookTo = (toMove == WHITE) ? SQ_D1 : SQ_D8;
        }
        if (scidPos.board[rookFrom] != ROOK || scidPos.color[rookFrom] != toMove) {
            return false;
        }
        int rookIdx = scidPos.listPos[rookFrom];
        if (rookIdx < 0 || rookIdx >= scidPos.count[toMove]) {
            return false;
        }
        if (scidPos.board[to] != EMPTY && to != from && to != rookFrom) {
            return false;
        }
        return scidPos.board[rookTo] == EMPTY || rookTo == from || rookTo == rookFrom;
    }

    private static Move createMove(int fromSq, int toSq, int promo) {
        int fromCol = fromSq & 7;
        int fromRow = fromSq >> 3;
        int toCol = toSq & 7;
        int toRow = toSq >> 3;

        if (promo == EMPTY) {
            return new Move(fromCol, fromRow, toCol, toRow);
        }

        int fromInternal = ((fromRow + 2) * 10) + (fromCol + 1);
        int toInternal = ((toRow + 2) * 10) + (toCol + 1);
        int promoConstant = switch (promo) {
            case QUEEN -> CONSTANTS.QUEEN;
            case ROOK -> CONSTANTS.ROOK;
            case BISHOP -> CONSTANTS.BISHOP;
            case KNIGHT -> CONSTANTS.KNIGHT;
            default -> 0;
        };
        return new Move(fromInternal, toInternal, promoConstant);
    }

    private static GameNode applyDecodedMove(GameNode currentNode, Move m) {
        GameNode nextNode = new GameNode();
        Board childBoard = currentNode.getBoard().makeCopy();
        childBoard.apply(m);
        nextNode.setBoard(childBoard);
        nextNode.setMove(m);
        nextNode.setParent(currentNode);
        currentNode.addVariation(nextNode);
        return nextNode;
    }
}
