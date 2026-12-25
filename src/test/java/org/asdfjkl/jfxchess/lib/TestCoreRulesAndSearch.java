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

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Fast Tier 1 automated regression tests for core chess rules, move generation,
 * header search filtering, and HTML notation rendering.
 */
public final class TestCoreRulesAndSearch {

    private TestCoreRulesAndSearch() {
    }

    public static void runAll() {
        fastPerftTest();
        endOfGameRulesTest();
        boardConsistencyAndSpecialMovesTest();
        sanAndCastleFilterTest();
        containsPositionDepthTest();
        searchPatternHeaderFilterTest();
        polyglotBookDecodingTest();
        htmlPrinterTest();
        System.out.println("TestCoreRulesAndSearch: ALL PASSED");
    }

    public static void fastPerftTest() {
        System.out.println("TEST: Fast Perft (depth 1-3 across standard, Kiwipete, promo, EP pin, endgame)");

        // Standard starting position
        assertPerft("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", 1, 20);
        assertPerft("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", 2, 400);
        assertPerft("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", 3, 8902);

        // Kiwipete (castling, promotions, EP, pins)
        String kiwipete = "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1";
        assertPerft(kiwipete, 1, 48);
        assertPerft(kiwipete, 2, 2039);
        assertPerft(kiwipete, 3, 97862);

        // Promotion & discovered check position
        String promoPos = "rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8";
        assertPerft(promoPos, 1, 44);
        assertPerft(promoPos, 2, 1486);
        assertPerft(promoPos, 3, 62379);

        // En passant horizontal pin endgame
        String epPinPos = "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1";
        assertPerft(epPinPos, 1, 14);
        assertPerft(epPinPos, 2, 191);
        assertPerft(epPinPos, 3, 2812);

        // Endgame check evasions
        String endgamePos = "8/3K4/2p5/p2b2r1/5k2/8/8/1q6 b - - 1 67";
        assertPerft(endgamePos, 1, 50);
        assertPerft(endgamePos, 2, 279);
    }

    public static void endOfGameRulesTest() {
        System.out.println("TEST: Checkmate, stalemate, insufficient material, and threefold repetition");

        // 1. Checkmate cases
        Board start = new Board(true);
        assertTrue(!start.isCheckmate(), "Startpos is not checkmate");
        assertTrue(!start.isStalemate(), "Startpos is not stalemate");

        // Fool's mate
        Board foolsMate = new Board("rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR w KQkq - 1 3");
        assertTrue(foolsMate.isCheckmate(), "Fool's mate must be checkmate");
        assertTrue(!foolsMate.isStalemate(), "Fool's mate must not be stalemate");

        // Back-rank mate (g8 king trapped behind f7/g7/h7 pawns)
        Board backRank = new Board("6k1/5ppp/8/8/8/8/8/3R2K1 w - - 0 1");
        backRank.apply(new Move("d1d8"));
        assertTrue(backRank.isCheckmate(), "Rd8# must be checkmate");

        // Smothered mate
        Board smothered = new Board("6rk/5Npp/8/8/8/8/8/6K1 b - - 0 1");
        assertTrue(smothered.isCheckmate(), "Smothered mate must be checkmate");

        // Check where piece can block or capture attacker -> NOT checkmate
        Board blockableCheck = new Board("4k3/8/8/8/8/8/4B3/4R1K1 b - - 0 1");
        assertTrue(!blockableCheck.isCheckmate(), "Non-check position is not mate");
        Board canBlock = new Board("r3k3/4p3/8/8/8/8/8/4R1K1 b - - 0 1");
        assertTrue(!canBlock.isCheckmate(), "King can escape or block");
        Board canCaptureChecker = new Board("3rk3/3ppp2/8/8/8/8/8/4R1K1 b - - 0 1");
        assertTrue(!canCaptureChecker.isCheckmate(), "Check with capture/escape is not mate");

        // 2. Stalemate cases
        Board classicStalemate = new Board("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1");
        assertTrue(classicStalemate.isStalemate(), "Corner K vs K+Q must be stalemate");
        assertTrue(!classicStalemate.isCheckmate(), "Stalemate must not be checkmate");

        // Pawn can still push -> NOT stalemate
        Board pawnCanMove = new Board("7k/p4Q2/6K1/8/8/8/8/8 b - - 0 1");
        assertTrue(!pawnCanMove.isStalemate(), "Legal pawn move prevents stalemate");

        // 3. Insufficient material
        assertTrue(new Board("4k3/8/8/8/8/8/8/4K3 w - - 0 1").isInsufficientMaterial(), "K vs K");
        assertTrue(new Board("4k3/8/8/8/8/8/4N3/4K3 w - - 0 1").isInsufficientMaterial(), "K+N vs K");
        assertTrue(new Board("4k3/8/8/8/8/8/4B3/4K3 w - - 0 1").isInsufficientMaterial(), "K+B vs K");
        // Same-color bishops (d2 light, d6 light)
        assertTrue(new Board("4k3/8/3b4/8/8/8/3B4/4K3 w - - 0 1").isInsufficientMaterial(),
                "K+B vs K+B on same-colored squares");

        // Opposite-color bishops (d2 light, e6 dark) -> mate theoretically possible
        assertTrue(!new Board("4k3/8/4b3/8/8/8/3B4/4K3 w - - 0 1").isInsufficientMaterial(),
                "K+B vs K+B on opposite-colored squares is sufficient");
        assertTrue(!new Board("4k3/8/8/8/8/8/3BB3/4K3 w - - 0 1").isInsufficientMaterial(), "K+B+B vs K");
        assertTrue(!new Board("4k3/8/8/8/8/8/3NN3/4K3 w - - 0 1").isInsufficientMaterial(), "K+N+N vs K");
        assertTrue(!new Board("4k3/8/8/8/8/8/3BN3/4K3 w - - 0 1").isInsufficientMaterial(), "K+B+N vs K");
        assertTrue(!new Board("4k3/8/8/8/8/8/4P3/4K3 w - - 0 1").isInsufficientMaterial(), "K+P vs K");
        assertTrue(!new Board("4k3/8/8/8/8/8/3R4/4K3 w - - 0 1").isInsufficientMaterial(), "K+R vs K");
        assertTrue(!new Board("4k3/8/8/8/8/8/3Q4/4K3 w - - 0 1").isInsufficientMaterial(), "K+Q vs K");

        // 4. Threefold repetition (including castling-right Zobrist distinction)
        Game repGame = new Game();
        repGame.getRootNode().setBoard(new Board(true));
        String[] cycle = { "g1f3", "g8f6", "f3g1", "f6g8" };
        for (String uci : cycle) {
            repGame.applyMove(new Move(uci));
        }
        assertTrue(!repGame.isThreefoldRepetition(), "2 occurrences must not trigger 3-fold repetition");
        for (String uci : cycle) {
            repGame.applyMove(new Move(uci));
        }
        assertTrue(repGame.isThreefoldRepetition(), "3 occurrences must trigger 3-fold repetition");

        // Moving rooks revokes castling rights -> root position does NOT count toward repetition
        Game castleDiffGame = new Game();
        castleDiffGame.getRootNode().setBoard(new Board("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"));
        String[] rookCycle = { "h1g1", "h8g8", "g1h1", "g8h8" };
        for (String uci : rookCycle) {
            castleDiffGame.applyMove(new Move(uci));
        }
        for (String uci : rookCycle) {
            castleDiffGame.applyMove(new Move(uci));
        }
        assertTrue(!castleDiffGame.isThreefoldRepetition(),
                "Root with KQkq has different Zobrist from returned position with Qq (only 2 matches)");
        for (String uci : rookCycle) {
            castleDiffGame.applyMove(new Move(uci));
        }
        assertTrue(castleDiffGame.isThreefoldRepetition(),
                "3rd occurrence of Qq position must trigger 3-fold repetition");
    }

    public static void boardConsistencyAndSpecialMovesTest() {
        System.out.println("TEST: Board consistency, special move apply/undo round-trips, and malformed FENs");

        // 1. Consistency checks (via direct board mutation, mirroring Setup Position, and via FEN rejection)
        assertTrue(new Board(true).isConsistent(), "Startpos must be consistent");
        assertTrue(!new Board(false).isConsistent(), "Empty board (no kings) must be inconsistent");

        Board missingBlackKing = new Board(false);
        missingBlackKing.setPieceAt(4, 0, CONSTANTS.WHITE_KING);
        assertTrue(!missingBlackKing.isConsistent(), "Missing black king must be inconsistent");

        Board twoWhiteKings = new Board(false);
        twoWhiteKings.setPieceAt(4, 0, CONSTANTS.WHITE_KING);
        twoWhiteKings.setPieceAt(3, 1, CONSTANTS.WHITE_KING);
        twoWhiteKings.setPieceAt(4, 7, CONSTANTS.BLACK_KING);
        assertTrue(!twoWhiteKings.isConsistent(), "Two white kings must be inconsistent");

        Board adjacentKings = new Board(false);
        adjacentKings.setPieceAt(4, 3, CONSTANTS.WHITE_KING);
        adjacentKings.setPieceAt(4, 4, CONSTANTS.BLACK_KING);
        assertTrue(!adjacentKings.isConsistent(), "Adjacent kings must be inconsistent");

        Board whitePawnRank8 = new Board(false);
        whitePawnRank8.setPieceAt(4, 0, CONSTANTS.WHITE_KING);
        whitePawnRank8.setPieceAt(4, 7, CONSTANTS.BLACK_KING);
        whitePawnRank8.setPieceAt(7, 7, CONSTANTS.WHITE_PAWN);
        assertTrue(!whitePawnRank8.isConsistent(), "White pawn on 8th rank must be inconsistent");

        Board blackPawnRank1 = new Board(false);
        blackPawnRank1.setPieceAt(4, 0, CONSTANTS.WHITE_KING);
        blackPawnRank1.setPieceAt(4, 7, CONSTANTS.BLACK_KING);
        blackPawnRank1.setPieceAt(7, 0, CONSTANTS.BLACK_PAWN);
        assertTrue(!blackPawnRank1.isConsistent(), "Black pawn on 1st rank must be inconsistent");

        Board opponentInCheck = new Board(false);
        opponentInCheck.setPieceAt(4, 0, CONSTANTS.WHITE_KING);
        opponentInCheck.setPieceAt(4, 1, CONSTANTS.WHITE_ROOK);
        opponentInCheck.setPieceAt(4, 7, CONSTANTS.BLACK_KING);
        opponentInCheck.turn = CONSTANTS.WHITE;
        assertTrue(!opponentInCheck.isConsistent(),
                "Opponent king in check on White's turn must be inconsistent");

        Board badCastle = new Board(false);
        badCastle.setPieceAt(4, 0, CONSTANTS.WHITE_KING);
        badCastle.setPieceAt(4, 7, CONSTANTS.BLACK_KING);
        badCastle.setCastleWKing(true);
        assertTrue(!badCastle.isConsistent(),
                "White O-O right without h1 rook must be inconsistent");

        Board badEp = new Board(true);
        badEp.turn = CONSTANTS.BLACK;
        badEp.setEnPassantSquare("e3");
        assertTrue(!badEp.isConsistent(),
                "EP square e3 without white pawn on e4 must be inconsistent");

        // Inconsistent FENs must also be rejected by Board(String fen)
        String[] inconsistentFens = {
            "8/8/8/8/8/8/8/4K3 w - - 0 1",
            "4k3/8/8/8/8/8/3K4/4K3 w - - 0 1",
            "8/8/8/4k3/4K3/8/8/8 w - - 0 1",
            "4k2P/8/8/8/8/8/8/4K3 w - - 0 1",
            "4k3/8/8/8/8/8/4R3/4K3 w - - 0 1",
            "4k3/8/8/8/8/8/8/4K3 w K - 0 1"
        };
        for (String badFen : inconsistentFens) {
            boolean threw = false;
            try {
                new Board(badFen);
            } catch (IllegalArgumentException expected) {
                threw = true;
            }
            assertTrue(threw, "Expected IllegalArgumentException for inconsistent FEN: " + badFen);
        }

        // 2. Apply + undo round-trips on special moves
        assertApplyUndoRoundTrip("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1", "e1g1",
                "r3k2r/8/8/8/8/8/8/R4RK1 b kq - 1 1");
        assertApplyUndoRoundTrip("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1", "e1c1",
                "r3k2r/8/8/8/8/8/8/2KR3R b kq - 1 1");
        assertApplyUndoRoundTrip("r3k2r/8/8/8/8/8/8/R3K2R b KQkq - 0 1", "e8g8",
                "r4rk1/8/8/8/8/8/8/R3K2R w KQ - 1 2");
        assertApplyUndoRoundTrip("r3k2r/8/8/8/8/8/8/R3K2R b KQkq - 0 1", "e8c8",
                "2kr3r/8/8/8/8/8/8/R3K2R w KQ - 1 2");

        // White and Black en passant captures
        assertApplyUndoRoundTrip("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1", "e5d6",
                "4k3/8/3P4/8/8/8/8/4K3 b - - 0 1");
        assertApplyUndoRoundTrip("4k3/8/8/8/3pP3/8/8/4K3 b - e3 0 1", "d4e3",
                "4k3/8/8/8/8/4p3/8/4K3 w - - 0 2");

        // Promotions (Q, R, B, N) and capture-promotion revoking castling right
        assertApplyUndoRoundTrip("1n2k3/2P5/8/8/8/8/8/4K3 w - - 0 1", "c7c8q",
                "1nQ1k3/8/8/8/8/8/8/4K3 b - - 0 1");
        assertApplyUndoRoundTrip("1n2k3/2P5/8/8/8/8/8/4K3 w - - 0 1", "c7b8n",
                "1N2k3/8/8/8/8/8/8/4K3 b - - 0 1");
        assertApplyUndoRoundTrip("r3k2r/1P6/8/8/8/8/8/4K3 w kq - 0 1", "b7a8r",
                "R3k2r/8/8/8/8/8/8/4K3 b k - 0 1");

        // Null move apply/undo must restore fullmoveNumber, EP square, and clear undoAvailable
        assertNullUndoRoundTrip("4k3/8/8/8/4P3/8/8/4K3 b - e3 0 5",
                "4k3/8/8/8/4P3/8/8/4K3 w - - 0 6", 5);
        assertNullUndoRoundTrip("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 5",
                "4k3/8/8/3pP3/8/8/8/4K3 b - - 0 5", 5);

        // 3. Malformed FEN rejection (must throw IllegalArgumentException, never crash with NPE/AIOOBE)
        String[] badFens = {
            "",
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR",
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP w KQkq - 0 1",
            "rnbqkbnr/ppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
            "rnbqkbnr/pppppppp/44/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR x KQkq - 0 1",
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w XYZ - 0 1",
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq e3 0 1",
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - -1 1"
        };
        for (String badFen : badFens) {
            boolean threw = false;
            try {
                new Board(badFen);
            } catch (IllegalArgumentException expected) {
                threw = true;
            }
            assertTrue(threw, "Expected IllegalArgumentException for malformed FEN: '" + badFen + "'");
        }
    }

    public static void sanAndCastleFilterTest() {
        System.out.println("TEST: Board.san() castling mate, 3-piece disambiguation, and castling filter");

        // 1. Castling checkmate and check suffixes must never emit "#+"
        Board whiteOooMate = new Board("4rkr1/4p1p1/8/8/8/8/8/4K2R w K - 0 1");
        assertEquals("O-O#", whiteOooMate.san(new Move("e1g1")), "White kingside castling checkmate");

        Board blackOooMate = new Board("4k2r/8/8/8/8/8/4P1P1/4RKR1 b k - 0 1");
        assertEquals("O-O#", blackOooMate.san(new Move("e8g8")), "Black kingside castling checkmate");

        Board whiteOooCheck = new Board("5k2/8/8/8/8/8/8/4K2R w K - 0 1");
        assertEquals("O-O+", whiteOooCheck.san(new Move("e1g1")), "White kingside castling check");

        Board whiteQueenMate = new Board("2rkr3/2p1p3/8/8/8/8/8/R3K3 w Q - 0 1");
        assertEquals("O-O-O#", whiteQueenMate.san(new Move("e1c1")), "White queenside castling checkmate");

        // 2. 3-knight disambiguation: rank-only (N3e4), full (Nc5e4), and file-only (Nge4)
        Board threeKnights = new Board("7k/8/8/2N3N1/8/2N5/8/K7 w - - 0 1");
        assertEquals("N3e4", threeKnights.san(new Move("c3e4")), "3-knight rank-only disambiguation");
        assertEquals("Nc5e4", threeKnights.san(new Move("c5e4")), "3-knight full-coordinate disambiguation");
        assertEquals("Nge4", threeKnights.san(new Move("g5e4")), "3-knight file-only disambiguation");

        // 3. pseudoLegalMoves() must apply pieceType, from, and to filters to castling moves
        Board castleBoard = new Board("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1");

        ArrayList<Move> whiteRookMoves = castleBoard.pseudoLegalMoves(
                CONSTANTS.ANY_SQUARE, CONSTANTS.ANY_SQUARE, CONSTANTS.ROOK, true, CONSTANTS.WHITE);
        assertTrue(!containsMove(whiteRookMoves, CONSTANTS.E1, CONSTANTS.G1), "ROOK filter must exclude White O-O");
        assertTrue(!containsMove(whiteRookMoves, CONSTANTS.E1, CONSTANTS.C1), "ROOK filter must exclude White O-O-O");

        ArrayList<Move> rookToCastleSq = castleBoard.pseudoLegalMoves(
                CONSTANTS.E1, CONSTANTS.G1, CONSTANTS.ROOK, true, CONSTANTS.WHITE);
        assertEquals(0, rookToCastleSq.size(), "ROOK filter on E1->G1 must be empty");

        ArrayList<Move> fromA1Moves = castleBoard.pseudoLegalMoves(
                CONSTANTS.A1, CONSTANTS.ANY_SQUARE, CONSTANTS.ANY_PIECE, true, CONSTANTS.WHITE);
        assertTrue(!containsMove(fromA1Moves, CONSTANTS.E1, CONSTANTS.G1), "from=A1 must exclude White O-O");
        assertTrue(!containsMove(fromA1Moves, CONSTANTS.E1, CONSTANTS.C1), "from=A1 must exclude White O-O-O");

        ArrayList<Move> kingToF1 = castleBoard.pseudoLegalMoves(
                CONSTANTS.E1, CONSTANTS.F1, CONSTANTS.KING, true, CONSTANTS.WHITE);
        assertEquals(1, kingToF1.size(), "E1->F1 KING filter must return only e1f1");
        assertTrue(containsMove(kingToF1, CONSTANTS.E1, CONSTANTS.F1), "E1->F1 KING filter must contain e1f1");

        ArrayList<Move> kingToG1 = castleBoard.pseudoLegalMoves(
                CONSTANTS.E1, CONSTANTS.G1, CONSTANTS.KING, true, CONSTANTS.WHITE);
        assertEquals(1, kingToG1.size(), "E1->G1 KING filter must return only White O-O");
        assertTrue(containsMove(kingToG1, CONSTANTS.E1, CONSTANTS.G1), "E1->G1 KING filter must contain e1g1");

        ArrayList<Move> kingToC1 = castleBoard.pseudoLegalMoves(
                CONSTANTS.E1, CONSTANTS.C1, CONSTANTS.KING, true, CONSTANTS.WHITE);
        assertEquals(1, kingToC1.size(), "E1->C1 KING filter must return only White O-O-O");
        assertTrue(containsMove(kingToC1, CONSTANTS.E1, CONSTANTS.C1), "E1->C1 KING filter must contain e1c1");

        ArrayList<Move> blackRookMoves = castleBoard.pseudoLegalMoves(
                CONSTANTS.ANY_SQUARE, CONSTANTS.ANY_SQUARE, CONSTANTS.ROOK, true, CONSTANTS.BLACK);
        assertTrue(!containsMove(blackRookMoves, CONSTANTS.E8, CONSTANTS.G8), "ROOK filter must exclude Black O-O");
        assertTrue(!containsMove(blackRookMoves, CONSTANTS.E8, CONSTANTS.C8), "ROOK filter must exclude Black O-O-O");

        ArrayList<Move> fromA8Moves = castleBoard.pseudoLegalMoves(
                CONSTANTS.A8, CONSTANTS.ANY_SQUARE, CONSTANTS.ANY_PIECE, true, CONSTANTS.BLACK);
        assertTrue(!containsMove(fromA8Moves, CONSTANTS.E8, CONSTANTS.G8), "from=A8 must exclude Black O-O");
        assertTrue(!containsMove(fromA8Moves, CONSTANTS.E8, CONSTANTS.C8), "from=A8 must exclude Black O-O-O");

        ArrayList<Move> blackKingToG8 = castleBoard.pseudoLegalMoves(
                CONSTANTS.E8, CONSTANTS.G8, CONSTANTS.KING, true, CONSTANTS.BLACK);
        assertEquals(1, blackKingToG8.size(), "E8->G8 KING filter must return only Black O-O");
        assertTrue(containsMove(blackKingToG8, CONSTANTS.E8, CONSTANTS.G8), "E8->G8 KING filter must contain e8g8");
    }

    private static boolean containsMove(ArrayList<Move> moves, int from, int to) {
        for (Move m : moves) {
            if (m.from == from && m.to == to) {
                return true;
            }
        }
        return false;
    }

    public static void containsPositionDepthTest() {
        System.out.println("TEST: Game.containsPosition() tracks ply depth from root, not halfmoveClock");

        // All pawn moves keep board.halfmoveClock == 0 at every ply (ply 1..8).
        String pawnPgn = "[Event \"PlyDepth\"]\n"
                + "[Result \"*\"]\n\n"
                + "1. e4 e5 ( 1... c5 2. a4 a5 3. b4 b5 4. h4 ) "
                + "2. d4 d5 3. c4 c5 4. b4 b5 *\n";
        Game game = new PgnReader().readGame(pawnPgn);
        assertEquals(8, game.getEndNode().getDepth(), "Mainline depth must be 8 plies");
        assertEquals(0, game.getEndNode().getBoard().halfmoveClock,
                "All-pawn mainline must keep halfmoveClock == 0");

        long rootHash = game.getRootNode().getBoard().getPositionHash();
        long ply1Hash = game.getRootNode().getVariation(0).getBoard().getPositionHash();
        long ply8Hash = game.getEndNode().getBoard().getPositionHash();

        // Mainline target at ply 8 (halfmoveClock == 0) must respect maxHalfmove.
        assertTrue(!game.containsPosition(ply8Hash, 0, 4),
                "Ply 8 pawn-move position must be excluded when maxHalfmove=4");
        assertTrue(!game.containsPosition(ply8Hash, 0, 7),
                "Ply 8 position must be excluded when maxHalfmove=7");
        assertTrue(game.containsPosition(ply8Hash, 0, 8),
                "Ply 8 position must match at exact boundary maxHalfmove=8");
        assertTrue(game.containsPosition(ply8Hash, 0, 10),
                "Ply 8 position must match when maxHalfmove=10");

        // Root boundary (maxHalfmove == 0) checks only root, not ply 1.
        assertTrue(game.containsPosition(rootHash, 0, 0),
                "Root position must match when maxHalfmove=0");
        assertTrue(!game.containsPosition(ply1Hash, 0, 0),
                "Ply 1 position must be excluded when maxHalfmove=0");

        // Non-zero minHalfmove must carry starting ply depth into recursion.
        assertTrue(!game.containsPosition(ply8Hash, 4, 6),
                "minHalfmove=4, maxHalfmove=6 must stop at ply 6, not ply 9");
        assertTrue(game.containsPosition(ply8Hash, 4, 8),
                "minHalfmove=4, maxHalfmove=8 must find ply 8");
        assertTrue(!game.containsPosition(ply8Hash, 6, 4),
                "minHalfmove > maxHalfmove must return false");

        // Side variation target at ply 7 (1. e4 (1... c5 2. a4 a5 3. b4 b5 4. h4)).
        GameNode varNode = game.getRootNode().getVariation(0).getVariation(1);
        while (varNode.hasChild()) {
            varNode = varNode.getVariation(0);
        }
        assertEquals(7, varNode.getDepth(), "Variation depth must be 7 plies");
        long varPly7Hash = varNode.getBoard().getPositionHash();
        assertTrue(!game.containsPosition(varPly7Hash, 0, 6),
                "Variation ply 7 must be excluded when maxHalfmove=6");
        assertTrue(game.containsPosition(varPly7Hash, 0, 7),
                "Variation ply 7 must match when maxHalfmove=7");

        // High starting halfmoveClock (40) must not cut off shallow ply searches.
        Game highClockGame = new Game();
        highClockGame.getRootNode().setBoard(new Board("4k3/8/8/8/8/8/8/4K2R w - - 40 50"));
        highClockGame.applyMove(new Move("h1h2"));
        highClockGame.applyMove(new Move("e8d7"));
        long ply2Hash = highClockGame.getEndNode().getBoard().getPositionHash();
        assertTrue(highClockGame.containsPosition(ply2Hash, 0, 2),
                "High halfmoveClock (40) must not block match at ply 2");
        assertTrue(!highClockGame.containsPosition(ply2Hash, 0, 1),
                "Ply 2 must still be excluded when maxHalfmove=1");
    }

    public static void searchPatternHeaderFilterTest() {
        System.out.println("TEST: SearchPattern header filters (year toggle, Elo modes/bounds, colors, results)");

        GameInfo g1 = makeGameInfo("Kasparov, Garry", "Karpov, Anatoly", "WCh Moscow", "Moscow",
                "1985.11.09", "2700", "2720", "1-0");
        GameInfo g2 = makeGameInfo("Karpov, Anatoly", "Kasparov, Garry", "Linares", "Linares ESP",
                "15.03.1994", "2740", "2805", "1/2-1/2");
        GameInfo g3 = makeGameInfo("Club, White", "Club, Black", "Open", "Berlin",
                "2022.06.01", "2000", "2500", "0-1");
        GameInfo g4 = makeGameInfo("Unrated, A", "Rated, B", "Casual", "Online",
                "????.??.??", "?", "1950", "*");

        // 1. Regression B3: checkYear=false MUST ignore minYear/maxYear even when narrowed
        SearchPattern yearOff = new SearchPattern();
        yearOff.setCheckYear(false);
        yearOff.setMinYear(2020);
        yearOff.setMaxYear(2025);
        assertTrue(yearOff.matchesHeader(g1), "checkYear=false must not exclude 1985 game");
        assertTrue(yearOff.matchesHeader(g2), "checkYear=false must not exclude 1994 DD.MM.YYYY game");

        // checkYear=true enforces inclusive year bounds on both YYYY.MM.DD and DD.MM.YYYY
        SearchPattern yearOn = new SearchPattern();
        yearOn.setCheckYear(true);
        yearOn.setMinYear(1985);
        yearOn.setMaxYear(1994);
        assertTrue(yearOn.matchesHeader(g1), "1985 matches inclusive minYear=1985");
        assertTrue(yearOn.matchesHeader(g2), "1994 DD.MM.YYYY matches inclusive maxYear=1994");
        assertTrue(!yearOn.matchesHeader(g3), "2022 excluded by 1985..1994");
        assertTrue(yearOn.matchesHeader(g4), "Unknown date ???? passes year filter");

        // 2. Regression B3: Elo bounds must be inclusive across ONE / BOTH / AVG
        SearchPattern eloOne = new SearchPattern();
        eloOne.setCheckElo(SearchPattern.SEARCH_ONE_ELO);
        eloOne.setMinElo(2000);
        eloOne.setMaxElo(2500);
        assertTrue(eloOne.matchesHeader(g3), "ONE_ELO must include exact boundary 2000/2500");
        assertTrue(!eloOne.matchesHeader(g4), "ONE_ELO must reject 1950 and '?'");

        SearchPattern eloBoth = new SearchPattern();
        eloBoth.setCheckElo(SearchPattern.SEARCH_BOTH_ELO);
        eloBoth.setMinElo(2000);
        eloBoth.setMaxElo(2500);
        assertTrue(eloBoth.matchesHeader(g3), "BOTH_ELO must include exact boundary 2000 & 2500");
        assertTrue(!eloBoth.matchesHeader(g1), "BOTH_ELO rejects 2700/2720");
        assertTrue(!eloBoth.matchesHeader(g4), "BOTH_ELO rejects missing WhiteElo '?'");

        SearchPattern eloAvg = new SearchPattern();
        eloAvg.setCheckElo(SearchPattern.SEARCH_AVG_ELO);
        eloAvg.setMinElo(2250);
        eloAvg.setMaxElo(2250);
        assertTrue(eloAvg.matchesHeader(g3), "AVG_ELO must include exact boundary avg=(2000+2500)/2=2250");
        assertTrue(!eloAvg.matchesHeader(g1), "AVG_ELO rejects avg=2710");

        // Missing one Elo falls back to the single known Elo for AVG_ELO
        SearchPattern eloSingleKnown = new SearchPattern();
        eloSingleKnown.setCheckElo(SearchPattern.SEARCH_AVG_ELO);
        eloSingleKnown.setMinElo(1950);
        eloSingleKnown.setMaxElo(1950);
        assertTrue(eloSingleKnown.matchesHeader(g4), "AVG_ELO uses single rated player 1950");

        // 3. Player names with ignoreNameColor false vs true (both fields set)
        SearchPattern colorStrict = new SearchPattern();
        colorStrict.setWhiteName("kasparov");
        colorStrict.setBlackName("karpov");
        colorStrict.setIgnoreNameColor(false);
        assertTrue(colorStrict.matchesHeader(g1), "Strict color matches Kasparov(W) vs Karpov(B)");
        assertTrue(!colorStrict.matchesHeader(g2), "Strict color rejects Karpov(W) vs Kasparov(B)");

        SearchPattern colorIgnored = colorStrict.makeCopy();
        colorIgnored.setIgnoreNameColor(true);
        assertTrue(colorIgnored.matchesHeader(g1), "Ignored color matches Kasparov/Karpov");
        assertTrue(colorIgnored.matchesHeader(g2), "Ignored color matches Karpov/Kasparov");
        assertTrue(!colorIgnored.matchesHeader(g3), "Ignored color rejects unrelated players");
        assertTrue(!colorStrict.isIgnoreNameColor(), "makeCopy must keep original independent");

        // Regression M17.1: ignoreNameColor with two filters must pair distinct sides
        GameInfo carlsenVsSmith = makeGameInfo("Carlsen", "Smith", "Open", "Oslo",
                "2024.01.01", "2830", "2200", "1-0");
        GameInfo smithVsCarlsen = makeGameInfo("Smith", "Carlsen", "Open", "Oslo",
                "2024.01.01", "2200", "2830", "0-1");
        GameInfo carlsenVsCarlson = makeGameInfo("Carlsen", "Carlson", "Open", "Oslo",
                "2024.01.01", "2830", "2400", "1-0");

        SearchPattern overlappingSubstrings = new SearchPattern();
        overlappingSubstrings.setWhiteName("Carlsen");
        overlappingSubstrings.setBlackName("Carl");
        overlappingSubstrings.setIgnoreNameColor(true);
        assertTrue(!overlappingSubstrings.matchesHeader(carlsenVsSmith),
                "Carlsen vs Smith must not match white='Carlsen', black='Carl' with ignoreNameColor=true");
        assertTrue(!overlappingSubstrings.matchesHeader(smithVsCarlsen),
                "Smith vs Carlsen must not match white='Carlsen', black='Carl' with ignoreNameColor=true");
        assertTrue(overlappingSubstrings.matchesHeader(carlsenVsCarlson),
                "Carlsen vs Carlson must match distinct sides with ignoreNameColor=true");

        SearchPattern swappedPairing = new SearchPattern();
        swappedPairing.setWhiteName("Carlsen");
        swappedPairing.setBlackName("Smith");
        swappedPairing.setIgnoreNameColor(true);
        assertTrue(swappedPairing.matchesHeader(smithVsCarlsen),
                "Smith vs Carlsen must match white='Carlsen', black='Smith' with ignoreNameColor=true");
        assertTrue(swappedPairing.matchesHeader(carlsenVsSmith),
                "Carlsen vs Smith must match white='Carlsen', black='Smith' with ignoreNameColor=true");

        SearchPattern singleWhiteOnly = new SearchPattern();
        singleWhiteOnly.setWhiteName("Carlsen");
        singleWhiteOnly.setIgnoreNameColor(true);
        assertTrue(singleWhiteOnly.matchesHeader(carlsenVsSmith),
                "Single white filter with ignoreNameColor matches White side");
        assertTrue(singleWhiteOnly.matchesHeader(smithVsCarlsen),
                "Single white filter with ignoreNameColor matches Black side");
        assertTrue(!singleWhiteOnly.matchesHeader(g3),
                "Single white filter with ignoreNameColor rejects non-matching players");

        SearchPattern singleBlackOnly = new SearchPattern();
        singleBlackOnly.setBlackName("Carlsen");
        singleBlackOnly.setIgnoreNameColor(true);
        assertTrue(singleBlackOnly.matchesHeader(carlsenVsSmith),
                "Single black filter with ignoreNameColor matches White side");
        assertTrue(singleBlackOnly.matchesHeader(smithVsCarlsen),
                "Single black filter with ignoreNameColor matches Black side");
        assertTrue(!singleBlackOnly.matchesHeader(g3),
                "Single black filter with ignoreNameColor rejects non-matching players");

        SearchPattern emptyNamesIgnored = new SearchPattern();
        emptyNamesIgnored.setIgnoreNameColor(true);
        assertTrue(emptyNamesIgnored.matchesHeader(carlsenVsSmith),
                "Empty player filters with ignoreNameColor must match");

        // 4. Site & Event case-insensitive filtering
        SearchPattern siteEvent = new SearchPattern();
        siteEvent.setEvent("linares");
        siteEvent.setSite("esp");
        assertTrue(siteEvent.matchesHeader(g2), "Case-insensitive event + site match");
        assertTrue(!siteEvent.matchesHeader(g1), "Non-matching event + site rejected");

        // 5. Result flags (1-0, 0-1, 1/2-1/2, *)
        SearchPattern onlyBlackWins = new SearchPattern();
        onlyBlackWins.setResultWhiteWins(false);
        onlyBlackWins.setResultBlackWins(true);
        onlyBlackWins.setResultDraw(false);
        onlyBlackWins.setResultUndef(false);
        assertTrue(!onlyBlackWins.matchesHeader(g1), "1-0 excluded");
        assertTrue(!onlyBlackWins.matchesHeader(g2), "1/2-1/2 excluded");
        assertTrue(onlyBlackWins.matchesHeader(g3), "0-1 included");
        assertTrue(!onlyBlackWins.matchesHeader(g4), "* excluded");
    }

    public static void polyglotBookDecodingTest() {
        System.out.println("TEST: Polyglot, PolyglotExt, and EmbeddedOpeningBook decoding & selection");

        final int polyEntryBytes = 16;
        final int extEntryBytes = 18;
        final int randomTrials = 200;
        final int highWeightUint16 = 0xFFFF;
        final int highEloUint16 = 40000;
        final long highLearnUint32 = 0xFFFFFFF0L;
        final long count4B = 4_000_000_000L;
        final long count3B = 3_000_000_000L;
        final long count2B = 2_000_000_000L;

        Board whiteQueenBoard = new Board("6k1/8/8/8/8/8/3K4/r3Q2r w - - 0 1");
        Board blackQueenBoard = new Board("R3q2R/3k4/8/8/8/8/8/6K1 b - - 0 1");
        Board whiteCastleBoard = new Board("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1");
        Board blackCastleBoard = new Board("r3k2r/8/8/8/8/8/8/R3K2R b KQkq - 0 1");
        Board startBoard = new Board(true);

        int rawE1H1 = encodeRawPolyMove("e1h1", 0);
        int rawE1A1 = encodeRawPolyMove("e1a1", 0);
        int rawE8H8 = encodeRawPolyMove("e8h8", 0);
        int rawE8A8 = encodeRawPolyMove("e8a8", 0);
        int rawE2E4 = encodeRawPolyMove("e2e4", 0);
        int rawD2D4 = encodeRawPolyMove("d2d4", 0);
        int rawG1F3 = encodeRawPolyMove("g1f3", 0);
        int rawC2C4 = encodeRawPolyMove("c2c4", 0);
        int badPromo5WithBit15 = 0x8000 | encodeRawPolyMove("e2e4", 5);
        int badPromo6 = encodeRawPolyMove("d2d4", 6);
        int badPromo7 = encodeRawPolyMove("c2c4", 7);

        Path polyPath = null;
        Path extPath = null;
        Path weightPath = null;
        try {
            // 1. Polyglot: non-king Qe1-h1/Qe1-a1/Qe8-h8/Qe8-a8 preserved, real castles rewritten,
            //    unsigned uint16/uint32 read cleanly, and invalid promo 5..7 guarded.
            List<long[]> polyRecs = new ArrayList<>();
            polyRecs.add(new long[]{whiteQueenBoard.getZobrist(), rawE1H1, highWeightUint16, highLearnUint32});
            polyRecs.add(new long[]{whiteQueenBoard.getZobrist(), rawE1A1, 100, 1});
            polyRecs.add(new long[]{blackQueenBoard.getZobrist(), rawE8H8, 100, 1});
            polyRecs.add(new long[]{blackQueenBoard.getZobrist(), rawE8A8, 100, 1});
            polyRecs.add(new long[]{whiteCastleBoard.getZobrist(), rawE1H1, 100, 1});
            polyRecs.add(new long[]{whiteCastleBoard.getZobrist(), rawE1A1, 100, 1});
            polyRecs.add(new long[]{blackCastleBoard.getZobrist(), rawE8H8, 100, 1});
            polyRecs.add(new long[]{blackCastleBoard.getZobrist(), rawE8A8, 100, 1});
            polyRecs.add(new long[]{startBoard.getZobrist(), badPromo5WithBit15, highWeightUint16, highLearnUint32});
            polyRecs.add(new long[]{startBoard.getZobrist(), badPromo7, 1, 2});
            polyRecs.sort((a, b) -> Long.compareUnsigned(a[0], b[0]));

            ByteBuffer polyBuf = ByteBuffer.allocate(polyRecs.size() * polyEntryBytes);
            for (long[] r : polyRecs) {
                polyBuf.putLong(r[0]);
                polyBuf.putShort((short) r[1]);
                polyBuf.putShort((short) r[2]);
                polyBuf.putInt((int) r[3]);
            }
            polyPath = Files.createTempFile("jfxchess_poly_test_", ".bin");
            Files.write(polyPath, polyBuf.array());

            Polyglot poly = new Polyglot();
            poly.loadBook(polyPath.toFile());

            List<String> polyWq = poly.findMoves(whiteQueenBoard);
            assertTrue(polyWq.contains("e1h1") && polyWq.contains("e1a1"),
                    "Polyglot must preserve non-king Qe1-h1 and Qe1-a1, got " + polyWq);
            assertTrue(!polyWq.contains("e1g1") && !polyWq.contains("e1c1"),
                    "Polyglot must not rewrite non-king e1h1/e1a1 to castling, got " + polyWq);

            List<String> polyBq = poly.findMoves(blackQueenBoard);
            assertTrue(polyBq.contains("e8h8") && polyBq.contains("e8a8"),
                    "Polyglot must preserve non-king Qe8-h8 and Qe8-a8, got " + polyBq);

            List<String> polyWc = poly.findMoves(whiteCastleBoard);
            assertTrue(polyWc.contains("e1g1") && polyWc.contains("e1c1"),
                    "Polyglot must rewrite White king castling, got " + polyWc);

            List<String> polyBc = poly.findMoves(blackCastleBoard);
            assertTrue(polyBc.contains("e8g8") && polyBc.contains("e8c8"),
                    "Polyglot must rewrite Black king castling, got " + polyBc);

            List<String> polyStart = poly.findMoves(startBoard);
            assertTrue(polyStart.contains("e2e4") && polyStart.contains("c2c4"),
                    "Polyglot must ignore out-of-range promotion indices 5..7, got " + polyStart);

            // Verify unsigned uint16 move/weight and uint32 learn directly via getEntryFromOffset.
            boolean sawHighUnsigned = false;
            for (int i = 0; i < polyRecs.size(); i++) {
                PolyglotEntry e = poly.getEntryFromOffset(i * polyEntryBytes);
                if (e.move == badPromo5WithBit15) {
                    assertEquals(highWeightUint16, e.weight, "Polyglot uint16 weight must be unsigned 65535");
                    assertEquals(highLearnUint32, e.learn, "Polyglot uint32 learn must be unsigned");
                    assertEquals("e2e4", e.uci, "Invalid promo index 5 must not append char or throw");
                    sawHighUnsigned = true;
                }
            }
            assertTrue(sawHighUnsigned, "Must read high-bit uint16/uint32 Polyglot entry");

            // 2. PolyglotExt: non-king preservation, unsigned uint32 counts (> Integer.MAX_VALUE) sort,
            //    unsigned uint16 avgElo, invalid promo index 6 guard, and long-sum getRandomMove.
            List<long[]> extRecs = new ArrayList<>();
            extRecs.add(new long[]{whiteQueenBoard.getZobrist(), rawE1H1, 50, highEloUint16});
            extRecs.add(new long[]{whiteQueenBoard.getZobrist(), rawE1A1, 40, 2500});
            extRecs.add(new long[]{blackQueenBoard.getZobrist(), rawE8H8, 50, 2500});
            extRecs.add(new long[]{blackQueenBoard.getZobrist(), rawE8A8, 40, 2500});
            extRecs.add(new long[]{whiteCastleBoard.getZobrist(), rawE1H1, 50, 2500});
            extRecs.add(new long[]{whiteCastleBoard.getZobrist(), rawE1A1, 40, 2500});
            extRecs.add(new long[]{blackCastleBoard.getZobrist(), rawE8H8, 50, 2500});
            extRecs.add(new long[]{blackCastleBoard.getZobrist(), rawE8A8, 40, 2500});
            extRecs.add(new long[]{startBoard.getZobrist(), rawE2E4, 1L, highEloUint16});
            extRecs.add(new long[]{startBoard.getZobrist(), rawG1F3, count3B, 2600});
            extRecs.add(new long[]{startBoard.getZobrist(), badPromo6, count4B, 2700});
            extRecs.add(new long[]{startBoard.getZobrist(), rawC2C4, count2B, 2400});
            extRecs.sort((a, b) -> Long.compareUnsigned(a[0], b[0]));

            ByteBuffer extBuf = ByteBuffer.allocate(extRecs.size() * extEntryBytes);
            for (long[] r : extRecs) {
                extBuf.putLong(r[0]);
                extBuf.putShort((short) r[1]);
                extBuf.putInt((int) r[2]);
                extBuf.put((byte) 50);
                extBuf.put((byte) 30);
                extBuf.putShort((short) r[3]);
            }
            extPath = Files.createTempFile("jfxchess_ext_test_", ".bin");
            Files.write(extPath, extBuf.array());

            PolyglotExt ext = new PolyglotExt();
            ext.loadBook(extPath.toFile());

            List<PolyglotExtEntry> extWq = ext.findEntries(whiteQueenBoard);
            assertEquals(2, extWq.size(), "PolyglotExt White queen entry count");
            assertEquals("e1h1", extWq.get(0).getMove(), "PolyglotExt preserves non-king Qe1-h1");
            assertEquals("Qxh1", extWq.get(0).getSan(), "PolyglotExt SAN for non-king Qe1-h1");
            assertEquals(highEloUint16, extWq.get(0).getAvgELO(), "PolyglotExt uint16 avgElo must be unsigned");
            assertEquals("e1a1", extWq.get(1).getMove(), "PolyglotExt preserves non-king Qe1-a1");
            assertEquals("Qxa1", extWq.get(1).getSan(), "PolyglotExt SAN for non-king Qe1-a1");

            List<PolyglotExtEntry> extBq = ext.findEntries(blackQueenBoard);
            assertEquals("e8h8", extBq.get(0).getMove(), "PolyglotExt preserves non-king Qe8-h8");
            assertEquals("Qxh8", extBq.get(0).getSan(), "PolyglotExt SAN for non-king Qe8-h8");
            assertEquals("e8a8", extBq.get(1).getMove(), "PolyglotExt preserves non-king Qe8-a8");
            assertEquals("Qxa8", extBq.get(1).getSan(), "PolyglotExt SAN for non-king Qe8-a8");

            List<PolyglotExtEntry> extWc = ext.findEntries(whiteCastleBoard);
            assertEquals("e1g1", extWc.get(0).getMove(), "PolyglotExt rewrites White O-O");
            assertEquals("O-O", extWc.get(0).getSan(), "PolyglotExt SAN for White O-O");
            assertEquals("e1c1", extWc.get(1).getMove(), "PolyglotExt rewrites White O-O-O");
            assertEquals("O-O-O", extWc.get(1).getSan(), "PolyglotExt SAN for White O-O-O");

            List<PolyglotExtEntry> extBc = ext.findEntries(blackCastleBoard);
            assertEquals("e8g8", extBc.get(0).getMove(), "PolyglotExt rewrites Black O-O");
            assertEquals("O-O", extBc.get(0).getSan(), "PolyglotExt SAN for Black O-O");
            assertEquals("e8c8", extBc.get(1).getMove(), "PolyglotExt rewrites Black O-O-O");
            assertEquals("O-O-O", extBc.get(1).getSan(), "PolyglotExt SAN for Black O-O-O");

            // Regression B13: getRandomMove(Board) must preserve non-king e1h1/e1a1 and rewrite king castling.
            for (int i = 0; i < 20; i++) {
                String randWq = ext.getRandomMove(whiteQueenBoard);
                assertTrue("e1h1".equals(randWq) || "e1a1".equals(randWq),
                        "getRandomMove(Board) must preserve non-king Qe1-h1/Qe1-a1, got " + randWq);
                String randWc = ext.getRandomMove(whiteCastleBoard);
                assertTrue("e1g1".equals(randWc) || "e1c1".equals(randWc),
                        "getRandomMove(Board) must rewrite White king castling, got " + randWc);
            }

            List<PolyglotExtEntry> extStart = ext.findEntries(startBoard);
            assertEquals(4, extStart.size(), "PolyglotExt startpos entry count");
            assertEquals(count4B, extStart.get(0).getPosCount(), "Highest unsigned uint32 count sorts 1st");
            assertEquals("d2d4", extStart.get(0).getMove(), "Invalid promo index 6 decodes clean UCI");
            assertEquals(count3B, extStart.get(1).getPosCount(), "3B unsigned count sorts 2nd");
            assertEquals(count2B, extStart.get(2).getPosCount(), "2B unsigned count sorts 3rd");
            assertEquals(1L, extStart.get(3).getPosCount(), "Count 1 sorts 4th");
            assertEquals(highEloUint16, extStart.get(3).getAvgELO(), "Unsigned avgElo preserved");

            // 3. PolyglotExt.getRandomMove(): (1, 1) tail move reachable & (> Integer.MAX_VALUE) sum safe.
            Board afterE4 = startBoard.makeCopy();
            afterE4.apply(new Move("e2e4"));
            List<long[]> weightRecs = new ArrayList<>();
            weightRecs.add(new long[]{startBoard.getZobrist(), rawE2E4, 1L, 2500});
            weightRecs.add(new long[]{startBoard.getZobrist(), rawD2D4, 1L, 2500});
            weightRecs.add(new long[]{afterE4.getZobrist(), encodeRawPolyMove("e7e5", 0), count3B, 2500});
            weightRecs.add(new long[]{afterE4.getZobrist(), encodeRawPolyMove("c7c5", 0), count3B, 2500});
            weightRecs.sort((a, b) -> Long.compareUnsigned(a[0], b[0]));

            ByteBuffer weightBuf = ByteBuffer.allocate(weightRecs.size() * extEntryBytes);
            for (long[] r : weightRecs) {
                weightBuf.putLong(r[0]);
                weightBuf.putShort((short) r[1]);
                weightBuf.putInt((int) r[2]);
                weightBuf.put((byte) 50);
                weightBuf.put((byte) 30);
                weightBuf.putShort((short) r[3]);
            }
            weightPath = Files.createTempFile("jfxchess_ext_rand_", ".bin");
            Files.write(weightPath, weightBuf.array());

            PolyglotExt randBook = new PolyglotExt();
            randBook.loadBook(weightPath.toFile());

            Set<String> seenUnit = new HashSet<>();
            for (int i = 0; i < randomTrials; i++) {
                String picked = randBook.getRandomMove(startBoard.getZobrist());
                assertTrue(picked != null, "getRandomMove must not return null for (1, 1)");
                seenUnit.add(picked);
            }
            assertTrue(seenUnit.contains("e2e4") && seenUnit.contains("d2d4"),
                    "2-move weights (1, 1) must reach both moves, saw " + seenUnit);

            Set<String> seenLarge = new HashSet<>();
            for (int i = 0; i < randomTrials; i++) {
                String picked = randBook.getRandomMove(afterE4.getZobrist());
                assertTrue(picked != null, "getRandomMove must not overflow on 6B total weight");
                seenLarge.add(picked);
            }
            assertTrue(seenLarge.contains("e7e5") && seenLarge.contains("c7c5"),
                    "High uint32 weights (3B, 3B) must reach both moves, saw " + seenLarge);

            // 4. EmbeddedOpeningBook: non-king Qe1-h1/Qe8-h8 preserved, real castles rewritten.
            EmbeddedOpeningBook.Accumulator acc =
                    new EmbeddedOpeningBook.Accumulator(EmbeddedOpeningBook.DEFAULT_MAX_PLIES);
            acc.record(whiteQueenBoard, whiteQueenBoard.getZobrist(), rawE1H1, CONSTANTS.RES_WHITE_WINS, 2400);
            acc.record(whiteQueenBoard, whiteQueenBoard.getZobrist(), rawE1A1, CONSTANTS.RES_WHITE_WINS, 2400);
            acc.record(blackQueenBoard, blackQueenBoard.getZobrist(), rawE8H8, CONSTANTS.RES_BLACK_WINS, 2400);
            acc.record(blackQueenBoard, blackQueenBoard.getZobrist(), rawE8A8, CONSTANTS.RES_BLACK_WINS, 2400);
            acc.record(whiteCastleBoard, whiteCastleBoard.getZobrist(), rawE1H1, CONSTANTS.RES_DRAW, 2400);
            acc.record(blackCastleBoard, blackCastleBoard.getZobrist(), rawE8A8, CONSTANTS.RES_DRAW, 2400);
            EmbeddedOpeningBook embedded = acc.build();

            Set<String> wqUcis = new HashSet<>();
            Set<String> bqUcis = new HashSet<>();
            String wcUci = null;
            String bcUci = null;
            for (EmbeddedOpeningBook.Entry entry : embedded.getEntries()) {
                if (entry.getZobrist() == whiteQueenBoard.getZobrist()) {
                    wqUcis.add(entry.getUci());
                } else if (entry.getZobrist() == blackQueenBoard.getZobrist()) {
                    bqUcis.add(entry.getUci());
                } else if (entry.getZobrist() == whiteCastleBoard.getZobrist()) {
                    wcUci = entry.getUci();
                } else if (entry.getZobrist() == blackCastleBoard.getZobrist()) {
                    bcUci = entry.getUci();
                }
            }
            assertTrue(wqUcis.contains("e1h1") && wqUcis.contains("e1a1"),
                    "EmbeddedOpeningBook must preserve non-king Qe1-h1/Qe1-a1, got " + wqUcis);
            assertTrue(bqUcis.contains("e8h8") && bqUcis.contains("e8a8"),
                    "EmbeddedOpeningBook must preserve non-king Qe8-h8/Qe8-a8, got " + bqUcis);
            assertEquals("e1g1", wcUci, "EmbeddedOpeningBook must rewrite White king O-O");
            assertEquals("e8c8", bcUci, "EmbeddedOpeningBook must rewrite Black king O-O-O");
        } catch (IOException e) {
            throw new AssertionError("polyglotBookDecodingTest failed: " + e.getMessage(), e);
        } finally {
            deleteIfExistsQuietly(polyPath);
            deleteIfExistsQuietly(extPath);
            deleteIfExistsQuietly(weightPath);
        }
    }

    private static int encodeRawPolyMove(String uci, int promoCode) {
        int fromFile = uci.charAt(0) - 'a';
        int fromRank = uci.charAt(1) - '1';
        int toFile = uci.charAt(2) - 'a';
        int toRank = uci.charAt(3) - '1';
        int from = (fromRank << 3) | fromFile;
        int to = (toRank << 3) | toFile;
        return (promoCode << 12) | (from << 6) | to;
    }

    private static void deleteIfExistsQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
        }
    }

    public static void htmlPrinterTest() {
        System.out.println("TEST: HtmlPrinter mainline, variations, comments, NAGs, and Black-to-move FEN");

        String pgn = "[Event \"HtmlTest\"]\n"
                + "[White \"Alpha\"]\n"
                + "[Black \"Beta\"]\n"
                + "[Result \"1-0\"]\n\n"
                + "{ Root intro } 1. e4 $1 $13 { Strong center } "
                + "1... e5 ( 1... c5 $5 2. Nf3 ( 2. Nc3 $14 ) ) "
                + "2. Nf3 $10 Nc6 $4 1-0\n";
        Game game = new PgnReader().readGame(pgn);
        String html = new HtmlPrinter().printGame(game);

        GameNode e4Node = game.getRootNode().getVariation(0);
        assertTrue(html.contains("Root intro"), "Root comment missing in HTML");
        assertTrue(html.contains("<b>"), "Mainline bold tag missing");
        assertTrue(html.contains("id=\"n" + e4Node.getId() + "\""), "Node span id missing");
        assertTrue(html.contains("href=\"#" + e4Node.getId() + "\""), "Node anchor href missing");
        assertTrue(html.contains("1. e4"), "Mainline move 1. e4 missing");
        assertTrue(html.contains("!"), "NAG $1 (!) missing");
        assertTrue(html.contains("\u221E"), "NAG $13 (unclear symbol) missing");
        assertTrue(html.contains("Strong center"), "Move comment missing");
        assertTrue(html.contains("1... c5"), "First-level variation forced Black move number missing");
        assertTrue(html.contains("[ "), "First-level variation bracket missing");
        assertTrue(html.contains("( "), "Nested variation paren missing");
        assertTrue(html.contains("!?"), "NAG $5 (!?) missing");
        assertTrue(html.contains("\u2A72"), "NAG $14 (slight white advantage) missing");
        assertTrue(html.contains("="), "NAG $10 (=) missing");
        assertTrue(html.contains("??"), "NAG $4 (??) missing");
        assertTrue(html.contains("1-0"), "Result 1-0 missing");

        // Custom FEN starting with Black to move
        Game blackStart = new Game();
        blackStart.getRootNode().setBoard(new Board("4k3/4p3/8/8/8/8/8/4K3 b - - 0 12"));
        blackStart.applyMove(new Move("e7e5"));
        blackStart.setResult(CONSTANTS.RES_DRAW);
        String blackHtml = new HtmlPrinter().printGame(blackStart);
        assertTrue(blackHtml.contains("12... e5"), "Custom FEN Black move number missing: " + blackHtml);
        assertTrue(blackHtml.contains("1/2-1/2"), "Draw result missing");

        // Regression H23.6: HTML special characters in comments must be escaped across root, mainline, and variations
        String rawComment = "<a href=\"x\">a < b & c</a>";
        String expectedEscaped = "&lt;a href=&quot;x&quot;&gt;a &lt; b &amp; c&lt;/a&gt;";
        String escapedPgn = "[Event \"HtmlEscape\"]\n"
                + "[Result \"*\"]\n\n"
                + "{ " + rawComment + " } 1. e4 { " + rawComment + " } ( 1. d4 { x > y & \"z\" } ) *\n";
        Game escapedGame = new PgnReader().readGame(escapedPgn);
        String escapedHtml = new HtmlPrinter().printGame(escapedGame);

        assertTrue(escapedHtml.contains(expectedEscaped),
                "Escaped comment missing in HTML: " + escapedHtml);
        assertTrue(escapedHtml.contains("x &gt; y &amp; &quot;z&quot;"),
                "Escaped variation comment missing in HTML: " + escapedHtml);
        assertTrue(!escapedHtml.contains("<a href=\"x\">"),
                "Raw anchor tag from comment must not appear in HTML: " + escapedHtml);
        assertTrue(!escapedHtml.contains("a < b"),
                "Raw '<' from comment must not appear in HTML: " + escapedHtml);
        assertTrue(!escapedHtml.contains("b & c"),
                "Raw '&' from comment must not appear in HTML: " + escapedHtml);
        GameNode escapedE4 = escapedGame.getRootNode().getVariation(0);
        assertTrue(escapedHtml.contains("href=\"#" + escapedE4.getId() + "\""),
                "Move anchor href must remain intact alongside escaped comments");
    }

    private static void assertPerft(String fen, int depth, int expected) {
        Board board = new Board(fen);
        int actual = perft(board, depth);
        if (actual != expected) {
            throw new AssertionError("Perft(" + depth + ") mismatch for '" + fen
                    + "': expected " + expected + ", got " + actual);
        }
    }

    private static int perft(Board board, int depth) {
        ArrayList<Move> moves = board.legalMoves();
        if (depth <= 1) {
            return moves.size();
        }
        int total = 0;
        for (Move move : moves) {
            Board copy = board.makeCopy();
            copy.apply(move);
            total += perft(copy, depth - 1);
        }
        return total;
    }

    private static void assertApplyUndoRoundTrip(String beforeFen, String uciMove, String expectedAfterFen) {
        Board board = new Board(beforeFen);
        long zobristBefore = board.getZobrist();

        Move move = new Move(uciMove);
        assertTrue(board.isLegal(move), "Move " + uciMove + " must be legal in " + beforeFen);
        board.apply(move);
        assertEquals(expectedAfterFen, board.fen(), "FEN after apply(" + uciMove + ")");

        board.undo();
        assertEquals(beforeFen, board.fen(), "FEN after undo(" + uciMove + ")");
        assertEquals(zobristBefore, board.getZobrist(), "Zobrist after undo(" + uciMove + ")");
    }

    private static void assertNullUndoRoundTrip(String beforeFen,
                                                String expectedAfterFen,
                                                int expectedFullmove) {
        Board board = new Board(beforeFen);
        long zobristBefore = board.getZobrist();

        board.apply(new Move());
        assertEquals(expectedAfterFen, board.fen(), "FEN after apply(null)");
        assertTrue(board.isUndoAvailable(), "undoAvailable must be true after apply(null)");

        board.undo();
        assertEquals(beforeFen, board.fen(), "FEN after undo(null)");
        assertEquals(expectedFullmove, board.fullmoveNumber, "fullmoveNumber after undo(null)");
        assertEquals(zobristBefore, board.getZobrist(), "Zobrist after undo(null)");
        assertTrue(!board.isUndoAvailable(), "undoAvailable must be false after undo(null)");

        // Second consecutive undo must fail because undoAvailable was cleared
        boolean threw = false;
        try {
            board.undo();
        } catch (IllegalArgumentException expected) {
            threw = true;
        }
        assertTrue(threw, "Second undo() after null-move undo must throw");
    }

    private static GameInfo makeGameInfo(String white,
                                         String black,
                                         String event,
                                         String site,
                                         String date,
                                         String whiteElo,
                                         String blackElo,
                                         String result) {
        GameInfo info = new GameInfo();
        info.setWhite(white);
        info.setBlack(black);
        info.setEvent(event);
        info.setSite(site);
        info.setDate(date);
        info.setWhiteElo(whiteElo);
        info.setBlackElo(blackElo);
        info.setResult(result);
        return info;
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError(msg);
        }
    }

    private static void assertEquals(Object expected, Object actual, String msg) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(msg + ": expected <" + expected + "> but was <" + actual + ">");
        }
    }
}
