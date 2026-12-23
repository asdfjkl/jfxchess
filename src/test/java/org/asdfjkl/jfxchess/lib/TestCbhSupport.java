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

import org.asdfjkl.jfxchess.gui.View_Database;
import org.asdfjkl.jfxchess.gui.DialogSave;
import org.asdfjkl.jfxchess.gui.GameSession;
import org.asdfjkl.jfxchess.gui.PgnSourceReference;
import org.asdfjkl.jfxchess.gui.Workspace;

import javax.swing.JButton;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Clean-room unit tests for CBH and 2CBH read-only databases, direct SCID5
 * streaming conversion, read-only GUI/workspace guards, and search.
 * All fixture files are synthetically generated in memory using newly invented games.
 */
public final class TestCbhSupport {

    private TestCbhSupport() {
    }

    public static void runAll() {
        syntheticCbhStandardAndFeaturesTest();
        syntheticTwoCbhAnd2LidEdgeCasesTest();
        syntheticCbhAndTwoCbhToScid5RoundTripTest();
        readOnlyGuiGuardsAndWorkspaceTest();
        cbhWriteOperationsAndRoundTripTest();
        twoCbhWriteOperationsAndRoundTripTest();
        cbhAndTwoCbhCrossFormatImportTest();
        cbhAndTwoCbhWorkspaceSessionSyncTest();
    }

    public static void syntheticCbhStandardAndFeaturesTest() {
        System.out.println("Testing synthetic classic CBH (.cbh/.cbg/.cba/.cbp/.cbt/.cbc/.cbs)...");
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess_cbh_test_");
            // 1. Test both 32-byte header (Modern) & 10-byte .cba header (Legacy Fritz6)
            Path modernBase = tempDir.resolve("synth_modern");
            writeSyntheticCbhDatabase(modernBase, 32, 10);

            verifyCbhDatabase(modernBase.toString() + ".cbh");
            // Open via auxiliary file (.cbg / .cbp)
            verifyCbhDatabase(modernBase.toString() + ".cbg");
            verifyCbhDatabase(modernBase.toString() + ".cbp");

            // 2. Test 28-byte header (Legacy Fritz6/7/8) & 26-byte .cba header
            Path legacyBase = tempDir.resolve("synth_legacy");
            writeSyntheticCbhDatabase(legacyBase, 28, 26);
            verifyCbhDatabase(legacyBase.toString() + ".cbh");

            // 3. Full 256 S-box, Q2/Q3/R3/B3 opcodes, all 4 promos, 0x29 escapes & real probe
            verifySboxAndOpcodes();
            verifyAllPromotions(tempDir);
            verifyMultiPieceRoundTrip(tempDir);
            verifyRealSboxProbe(tempDir);

            // 4. Parallel search corrupt-record isolation & per-chunk Future recovery
            verifyCorruptCbgSearch(tempDir);

            // 5. CBH namebase slack resolution (28/32), read-only sibling check, and rollback
            verifyCbhSlabSlack(tempDir);
            verifyCbhRoNamebase(tempDir);
            verifyCbhNamebaseRollback(tempDir);

            // 6. Root annotation without .cbg, mixed-case siblings, and channel leak cleanup
            verifyRootAnnoNoCbg(tempDir);
            verifyMixedCaseSiblings(tempDir);
            verifyChannelCleanup(tempDir);

            System.out.println("  syntheticCbhStandardAndFeaturesTest PASSED.");
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            deleteDirRecursive(tempDir);
        }
    }

    private static void verifySboxAndOpcodes() {
        final int tableSize = 256;
        final int q2DiagDnStep4Idx = 167;
        final int q2DiagDnStep4Op = 0x2A;
        final int q3Start = 171;
        final int q3End = 198;
        final int r3Start = 199;
        final int r3End = 212;
        final int b3Start = 213;
        final int b3End = 226;

        assertEquals(tableSize, CbhCrypto.SBOX_FWD.length, "SBOX_FWD length");
        assertEquals(tableSize, CbhCrypto.SBOX_INV.length, "SBOX_INV length");

        boolean[] seenFwd = new boolean[tableSize];
        for (int i = 0; i < tableSize; i++) {
            int encoded = CbhCrypto.SBOX_FWD[i];
            assertTrue(encoded >= 0 && encoded < tableSize,
                    "SBOX_FWD[" + i + "] out of byte range: " + encoded);
            assertTrue(!seenFwd[encoded],
                    "Duplicate SBOX_FWD value 0x" + Integer.toHexString(encoded) + " at " + i);
            seenFwd[encoded] = true;
            assertEquals(i, CbhCrypto.SBOX_INV[encoded],
                    "SBOX_INV[SBOX_FWD[" + i + "]] must invert cleanly");
        }
        for (int d = 0; d < tableSize; d++) {
            int plain = CbhCrypto.SBOX_INV[d];
            assertTrue(plain >= 0 && plain < tableSize,
                    "SBOX_INV[" + d + "] out of byte range: " + plain);
            assertEquals(d, CbhCrypto.SBOX_FWD[plain],
                    "SBOX_FWD[SBOX_INV[" + d + "]] must invert cleanly");
        }

        // ChessBase promotion nibble mapping: 0=Q, 1=R, 2=B, 3=N.
        assertEquals(CONSTANTS.QUEEN, CbhCrypto.promoCodeToConstant(0), "promo 0 -> QUEEN");
        assertEquals(CONSTANTS.ROOK, CbhCrypto.promoCodeToConstant(1), "promo 1 -> ROOK");
        assertEquals(CONSTANTS.BISHOP, CbhCrypto.promoCodeToConstant(2), "promo 2 -> BISHOP");
        assertEquals(CONSTANTS.KNIGHT, CbhCrypto.promoCodeToConstant(3), "promo 3 -> KNIGHT");
        assertEquals(0, CbhCrypto.constantToPromoCode(CONSTANTS.QUEEN), "QUEEN -> promo 0");
        assertEquals(1, CbhCrypto.constantToPromoCode(CONSTANTS.ROOK), "ROOK -> promo 1");
        assertEquals(2, CbhCrypto.constantToPromoCode(CONSTANTS.BISHOP), "BISHOP -> promo 2");
        assertEquals(3, CbhCrypto.constantToPromoCode(CONSTANTS.KNIGHT), "KNIGHT -> promo 3");

        // Q2 DiagDn s=4 (0x2A at index 167) and 3rd-piece 1-byte opcodes (Q3/R3/B3).
        assertEquals(q2DiagDnStep4Op, CbhCrypto.SBOX_FWD[q2DiagDnStep4Idx], "SBOX_FWD[167] == 0x2A");
        assertEquals(CbhCrypto.OP_MOVE, CbhCrypto.OP_KIND[q2DiagDnStep4Op], "Q2 DiagDn s=4 mapped");
        assertEquals(CbhCrypto.ROSTER_QUEEN, CbhCrypto.OP_PIECE_TYPE[q2DiagDnStep4Op], "Q2 DiagDn s=4 type");
        assertEquals(1, CbhCrypto.OP_SLOT[q2DiagDnStep4Op], "Q2 DiagDn s=4 slot");
        assertEquals(4, CbhCrypto.OP_DX[q2DiagDnStep4Op], "Q2 DiagDn s=4 dx");
        assertEquals(-4, CbhCrypto.OP_DY[q2DiagDnStep4Op], "Q2 DiagDn s=4 dy");

        for (int i = q3Start; i <= q3End; i++) {
            int op = CbhCrypto.SBOX_FWD[i];
            assertEquals(CbhCrypto.OP_MOVE, CbhCrypto.OP_KIND[op], "Q3 opcode mapped at " + i);
            assertEquals(CbhCrypto.ROSTER_QUEEN, CbhCrypto.OP_PIECE_TYPE[op], "Q3 type at " + i);
            assertEquals(2, CbhCrypto.OP_SLOT[op], "Q3 slot at " + i);
        }
        for (int i = r3Start; i <= r3End; i++) {
            int op = CbhCrypto.SBOX_FWD[i];
            assertEquals(CbhCrypto.OP_MOVE, CbhCrypto.OP_KIND[op], "R3 opcode mapped at " + i);
            assertEquals(CbhCrypto.ROSTER_ROOK, CbhCrypto.OP_PIECE_TYPE[op], "R3 type at " + i);
            assertEquals(2, CbhCrypto.OP_SLOT[op], "R3 slot at " + i);
        }
        for (int i = b3Start; i <= b3End; i++) {
            int op = CbhCrypto.SBOX_FWD[i];
            assertEquals(CbhCrypto.OP_MOVE, CbhCrypto.OP_KIND[op], "B3 opcode mapped at " + i);
            assertEquals(CbhCrypto.ROSTER_BISHOP, CbhCrypto.OP_PIECE_TYPE[op], "B3 type at " + i);
            assertEquals(2, CbhCrypto.OP_SLOT[op], "B3 slot at " + i);
        }
    }

    private static void verifyAllPromotions(Path tempDir) throws IOException {
        final String whiteFen = "7k/4P3/8/8/8/8/8/4K3 w - - 0 1";
        final String blackFen = "4k3/8/8/8/8/8/3p4/7K b - - 0 1";
        final int customMoveOffset = 4 + 28;
        final int escapeOpcode = 0x29;

        String[][] cases = {
            {"Promo WQ", whiteFen, "e7e8q", "e8=Q+", "0"},
            {"Promo WR", whiteFen, "e7e8r", "e8=R+", "1"},
            {"Promo WB", whiteFen, "e7e8b", "e8=B", "2"},
            {"Promo WN", whiteFen, "e7e8n", "e8=N", "3"},
            {"Promo BQ", blackFen, "d2d1q", "d1=Q+", "0"},
            {"Promo BR", blackFen, "d2d1r", "d1=R+", "1"},
            {"Promo BB", blackFen, "d2d1b", "d1=B", "2"},
            {"Promo BN", blackFen, "d2d1n", "d1=N", "3"}
        };

        Path cbhPath = tempDir.resolve("all_promos.cbh");
        ArrayList<Game> expectedGames = new ArrayList<>(cases.length);
        CbhChessDatabase db = new CbhChessDatabase();
        db.createNew(cbhPath.toString());
        try {
            for (int i = 0; i < cases.length; i++) {
                Game g = buildCustomGame(cases[i][0], cases[i][1], new String[]{cases[i][2]});
                expectedGames.add(g);

                // Verify raw ChessBase 0x29 promotion nibble (0=Q, 1=R, 2=B, 3=N).
                CbhMoveEncoder.EncodeResult enc = CbhMoveEncoder.encode(g, i + 1);
                assertEquals(escapeOpcode, enc.cbgBlock[customMoveOffset] & 0xFF,
                        cases[i][0] + " must emit 0x29 escape");
                int b1 = CbhCrypto.SBOX_INV[enc.cbgBlock[customMoveOffset + 1] & 0xFF];
                int expectedCode = Integer.parseInt(cases[i][4]);
                assertEquals(expectedCode, (b1 >>> 4) & 0x03, cases[i][0] + " raw promo code");

                db.appendGame(g);
            }
        } finally {
            db.close();
        }

        // Reopen, verify load + SAN + position search.
        CbhChessDatabase reopened = new CbhChessDatabase(cbhPath.toString());
        try {
            reopened.scanGames();
            ArrayList<GameInfo> index = reopened.getIndex();
            assertEquals(cases.length, index.size(), "All 8 promotion games indexed");
            for (int i = 0; i < cases.length; i++) {
                Game loaded = reopened.loadGame(index.get(i));
                GameNode moveNode = loaded.getRootNode().getVariation(0);
                assertEquals(cases[i][3], moveNode.getSan(), cases[i][0] + " SAN");
                assertPositionMatch(reopened, expectedGames.get(i).getEndNode().getBoard(), cases[i][0]);
            }
        } finally {
            reopened.close();
        }

        // Direct CBH -> SCID5 conversion round-trip.
        Path scidPath = tempDir.resolve("all_promos.si5");
        int converted = CbhToScid5Converter.convert(cbhPath, scidPath, null);
        assertEquals(cases.length, converted, "All 8 promotion games converted to SCID5");
        assertRoundTripEquivalent(cbhPath, scidPath, "All promotions CBH -> SCID5");
    }

    private static void verifyMultiPieceRoundTrip(Path tempDir) throws IOException {
        final int customMoveOffset = 4 + 28;
        final int escapeOpcode = 0x29;

        String[] names = {
            "Q2 DiagDn s=4",
            "Q3 1-byte",
            "Q4 ranks 1..8",
            "R3 1-byte",
            "R4 ranks 1..8",
            "B3 1-byte",
            "B4 escape",
            "N4 escape"
        };
        String[] fens = {
            "8/8/7k/Q7/8/8/8/Q5K1 w - - 0 1",
            "8/8/7k/8/3Q4/8/Q7/Q4K2 w - - 0 1",
            "8/8/7k/8/3Q4/Q7/Q7/Q4K2 w - - 0 1",
            "8/8/7k/8/3R4/8/R7/R4K2 w - - 0 1",
            "8/8/7k/8/3R4/R7/R7/R4K2 w - - 0 1",
            "8/8/7k/8/3B4/8/B7/B4K2 w - - 0 1",
            "8/8/7k/8/3B4/B7/B7/B4K2 w - - 0 1",
            "8/8/7k/8/3N4/N7/N7/N4K2 w - - 0 1"
        };
        String[][] moveLists = {
            {"a5e1"},
            {"d4d5", "h6h7", "d5e5", "h7h6", "e5d4", "h6h7", "d4e3"},
            {"d4d8", "h6h5", "d8d7", "h5h4", "d7d6", "h4h5", "d6d4", "h5h6",
                "d4d5", "h6h7", "d5d2", "h7g6", "d2d1", "g6h6", "d1d3"},
            {"d4d5", "h6g6", "d5g5"},
            {"d4d8", "h6g5", "d8d7", "g5g4", "d7d6", "g4h5", "d6d4", "h5h6",
                "d4d5", "h6h7", "d5d3", "h7h6", "d3d2", "h6h7", "d2d1"},
            {"d4e5", "h6g5", "e5d6", "g5h5", "d6c5"},
            {"d4e5", "h6g6", "e5d6", "g6g5", "d6b8", "g5g4", "b8g3", "g4h5", "g3e1"},
            {"d4e6", "h6g6", "e6f8", "g6f7", "f8d7", "f7e6", "d7b6", "e6d6",
                "b6c4", "d6d5", "c4b2", "d5d4", "b2d1"}
        };
        boolean[] expectFirstMoveEscape = {
            false, false, true, false, true, false, true, true
        };

        Path cbhPath = tempDir.resolve("multi_piece_escape.cbh");
        ArrayList<Game> expectedGames = new ArrayList<>(names.length);
        CbhChessDatabase db = new CbhChessDatabase();
        db.createNew(cbhPath.toString());
        try {
            for (int i = 0; i < names.length; i++) {
                Game g = buildCustomGame(names[i], fens[i], moveLists[i]);
                expectedGames.add(g);

                CbhMoveEncoder.EncodeResult enc = CbhMoveEncoder.encode(g, i + 1);
                int firstOp = enc.cbgBlock[customMoveOffset] & 0xFF;
                if (expectFirstMoveEscape[i]) {
                    assertEquals(escapeOpcode, firstOp, names[i] + " first move uses 0x29 escape");
                } else {
                    assertTrue(firstOp != escapeOpcode, names[i] + " first move uses 1-byte opcode");
                }
                db.appendGame(g);
            }
        } finally {
            db.close();
        }

        // Reopen, verify load, SANs, and position search (including intermediate rank 1 & 8 boards).
        CbhChessDatabase reopened = new CbhChessDatabase(cbhPath.toString());
        try {
            reopened.scanGames();
            ArrayList<GameInfo> index = reopened.getIndex();
            assertEquals(names.length, index.size(), "Multi-piece game count");
            for (int i = 0; i < names.length; i++) {
                Game loaded = reopened.loadGame(index.get(i));
                assertEquals(collectMainlineSans(expectedGames.get(i)), collectMainlineSans(loaded),
                        names[i] + " SAN sequence");

                // Search every White ply board (covers Q4/R4/B4/N4 on ranks 1..8).
                GameNode cursor = expectedGames.get(i).getRootNode();
                int ply = 0;
                while (!cursor.isLeaf()) {
                    cursor = cursor.getVariation(0);
                    ply++;
                    if ((ply & 1) == 1) {
                        assertPositionMatch(reopened, cursor.getBoard(), names[i] + " ply " + ply);
                    }
                }
            }
        } finally {
            reopened.close();
        }

        // Direct CBH -> SCID5 conversion round-trip.
        Path scidPath = tempDir.resolve("multi_piece_escape.si5");
        int converted = CbhToScid5Converter.convert(cbhPath, scidPath, null);
        assertEquals(names.length, converted, "Multi-piece converted count");
        assertRoundTripEquivalent(cbhPath, scidPath, "Multi-piece CBH -> SCID5");
    }

    private static void verifyRealSboxProbe(Path tempDir) throws IOException {
        Path probeCbh = Path.of("cbh_probe", "cbh_sbox_probe.cbh");
        Path probePgn = Path.of("cbh_probe", "cbh_sbox_probe.pgn");
        if (!Files.exists(probeCbh) || !Files.exists(probePgn)) {
            return;
        }
        final int expectedProbeGames = 82;

        CbhChessDatabase cbhDb = new CbhChessDatabase(probeCbh.toString());
        PgnChessDatabase pgnDb = new PgnChessDatabase(probePgn.toString());
        try {
            cbhDb.scanGames();
            pgnDb.scanGames();
            ArrayList<GameInfo> cbhIdx = cbhDb.getIndex();
            ArrayList<GameInfo> pgnIdx = pgnDb.getIndex();
            assertEquals(expectedProbeGames, cbhIdx.size(), "Real probe CBH game count");
            assertEquals(expectedProbeGames, pgnIdx.size(), "Real probe PGN game count");

            for (int i = 0; i < expectedProbeGames; i++) {
                Game cbhGame = cbhDb.loadGame(cbhIdx.get(i));
                Game pgnGame = pgnDb.loadGame(pgnIdx.get(i));
                ArrayList<String> expectedSans = collectMainlineSans(pgnGame);
                ArrayList<String> actualSans = collectMainlineSans(cbhGame);
                assertTrue(!expectedSans.isEmpty(), "Probe game " + i + " has moves");
                assertEquals(expectedSans, actualSans,
                        "Probe game " + i + " (" + cbhIdx.get(i).getEvent() + ") SANs");
            }

            // Verify position search on real ChessBase diagnostic games (64..81: Q3..N4 + all 8 promos).
            for (int i = 64; i < expectedProbeGames; i++) {
                Game pgnGame = pgnDb.loadGame(pgnIdx.get(i));
                assertPositionMatch(cbhDb, pgnGame.getEndNode().getBoard(),
                        "Real probe search game " + i + " (" + pgnIdx.get(i).getEvent() + ")");
            }
        } finally {
            pgnDb.close();
            cbhDb.close();
        }

        // Verify direct CBH -> SCID5 conversion of all 82 real ChessBase games.
        Path scidOut = tempDir.resolve("real_probe_out.si5");
        int converted = CbhToScid5Converter.convert(probeCbh, scidOut, null);
        assertEquals(expectedProbeGames, converted, "Real probe SCID5 converted count");
        assertRoundTripEquivalent(probeCbh, scidOut, "Real probe CBH -> SCID5");
    }

    private static Game buildCustomGame(String event, String fen, String[] ucis) {
        Game g = new Game();
        g.setHeader("Event", event);
        g.setHeader("Site", "Test");
        g.setHeader("Date", "2026.12.22");
        g.setHeader("Round", "1");
        g.setHeader("White", "White, Test");
        g.setHeader("Black", "Black, Test");
        g.setHeader("Result", "*");
        g.setHeader("SetUp", "1");
        g.setResult(CONSTANTS.RES_UNDEF);
        g.getRootNode().setBoard(new Board(fen));
        for (int i = 0; i < ucis.length; i++) {
            Move m = new Move(ucis[i]);
            assertTrue(g.getCurrentNode().getBoard().isLegal(m),
                    event + " move " + ucis[i] + " must be legal");
            g.applyMove(m);
        }
        g.setCurrent(g.getRootNode());
        return g;
    }

    private static ArrayList<String> collectMainlineSans(Game game) {
        ArrayList<String> sans = new ArrayList<>();
        GameNode node = game.getRootNode();
        while (!node.isLeaf()) {
            node = node.getVariation(0);
            sans.add(node.getSan());
        }
        return sans;
    }

    private static void assertPositionMatch(CbhChessDatabase db, Board target, String label) {
        SearchPattern pat = new SearchPattern();
        pat.setSearchGameData(false);
        pat.setSearchPosition(true);
        pat.setSearchTurn(SearchPattern.TURN_ANY);
        pat.setSearchBoard(target.makeCopy());
        db.search(pat);
        assertTrue(!db.getSearchResults().isEmpty(), label + " position search hit");
        db.resetSearch();
    }

    private enum DbKind {
        CBH,
        TWO_CBH
    }

    // Verify classic CBH parallel search isolates corrupt .cbg games and failing worker chunks.
    private static void verifyCorruptCbgSearch(Path tempDir) throws IOException {
        final int numThreads = Math.max(2, Runtime.getRuntime().availableProcessors());
        final int chunkSize = 3;
        final int totalGames = numThreads * chunkSize;
        final int corruptIdx1 = 1;
        final int corruptIdx2 = chunkSize;
        final int validIdx0 = 0;
        final int validIdx1 = 2;
        final int validIdx2 = chunkSize + 1;
        final int validIdx3 = totalGames - 1;
        final int hugeBlockLen = 16_000_000;
        final int overflowPushes = 70;

        Path cbhPath = tempDir.resolve("corrupt_parallel.cbh");
        Path cbgPath = tempDir.resolve("corrupt_parallel.cbg");
        Game templateMatch = buildMatchingGame("Match");
        Board targetBoard = templateMatch.getEndNode().getBoard().makeCopy();

        long corruptOff1;
        long corruptOff2;
        long validOff0;
        UUID id0;
        UUID id1;
        UUID id2;
        UUID id3;

        CbhChessDatabase db = new CbhChessDatabase();
        db.createNew(cbhPath.toString());
        try {
            for (int i = 0; i < totalGames; i++) {
                Game g;
                if (i == validIdx0 || i == validIdx1 || i == validIdx2 || i == validIdx3) {
                    g = buildMatchingGame("Valid " + i);
                } else if (i == corruptIdx1 || i == corruptIdx2) {
                    g = buildPaddedFillerGame("Corrupt " + i);
                } else {
                    g = buildSmallGame("Filler " + i, "Test", "2026.12.23", "1", "W", "B", "*");
                }
                db.appendGame(g);
            }
            ArrayList<GameInfo> idx = db.getIndex();
            validOff0 = ((CbhGameInfo) idx.get(validIdx0)).getCbgOffset();
            corruptOff1 = ((CbhGameInfo) idx.get(corruptIdx1)).getCbgOffset();
            corruptOff2 = ((CbhGameInfo) idx.get(corruptIdx2)).getCbgOffset();
            id0 = idx.get(validIdx0).getId();
            id1 = idx.get(validIdx1).getId();
            id2 = idx.get(validIdx2).getId();
            id3 = idx.get(validIdx3).getId();
        } finally {
            db.close();
        }

        // Inject corrupt .cbg payloads in-place: (1) >16 pieces + illegal castle + truncated 0x29,
        // (2) oversized blockLen past EOF + deeply nested PUSHes + garbage.
        byte[] badSetup = buildOversizedSetup28();
        int[] badBlock1Ints = encryptCbg(Arrays.asList(0x76, 0x29, 0xAA, 0xBB), true, badSetup);
        byte[] badBlock1 = new byte[badBlock1Ints.length - 1]; // truncate last 0x29 byte
        for (int i = 0; i < badBlock1.length; i++) {
            badBlock1[i] = (byte) badBlock1Ints[i];
        }
        putI32BE(badBlock1, 0, 0x40000000 | badBlock1.length);

        byte[] badBlock2 = new byte[4 + overflowPushes + 4];
        putI32BE(badBlock2, 0, hugeBlockLen);
        Arrays.fill(badBlock2, 4, 4 + overflowPushes, (byte) 0xDC);
        badBlock2[4 + overflowPushes] = (byte) 0x76;
        badBlock2[4 + overflowPushes + 1] = (byte) 0xFF;

        try (FileChannel ch = FileChannel.open(cbgPath, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
            ch.write(ByteBuffer.wrap(badBlock1), corruptOff1);
            ch.write(ByteBuffer.wrap(badBlock2), corruptOff2);
        }

        CbhChessDatabase reopened = new CbhChessDatabase(cbhPath.toString());
        try {
            reopened.scanGames();
            SearchPattern pat = buildPosSearchPattern(targetBoard);
            reopened.search(pat);
            ArrayList<GameInfo> hits = reopened.getSearchResults();
            assertEquals(4, hits.size(), "CBH parallel search with corrupt .cbg games must return all 4 valid hits");
            assertTrue(containsId(hits, id0), "CBH hit before corrupt game missing");
            assertTrue(containsId(hits, id1), "CBH hit after corrupt game in same chunk missing");
            assertTrue(containsId(hits, id2), "CBH hit after corrupt game in next chunk missing");
            assertTrue(containsId(hits, id3), "CBH hit in last chunk missing");
        } finally {
            reopened.close();
        }

        // Verify CbgPositionScanner catches per-game RuntimeException without propagating.
        verifyScannerCatch(cbgPath, validOff0, targetBoard, DbKind.CBH);

        // Verify CbhChessDatabase.search() isolates a failing worker Future per chunk.
        if (Runtime.getRuntime().availableProcessors() >= 2) {
            verifyChunkIsolation(tempDir.resolve("cbh_chunk_iso.cbh"), DbKind.CBH);
        }
    }

    // Verify modern 2CBH parallel search isolates corrupt .2cbg games and failing worker chunks.
    private static void verifyCorruptTwoCbgSearch(Path tempDir) throws IOException {
        final int numThreads = Math.max(2, Runtime.getRuntime().availableProcessors());
        final int chunkSize = 3;
        final int totalGames = numThreads * chunkSize;
        final int corruptIdx1 = 1;
        final int corruptIdx2 = chunkSize;
        final int validIdx0 = 0;
        final int validIdx1 = 2;
        final int validIdx2 = chunkSize + 1;
        final int validIdx3 = totalGames - 1;
        final int hugePayloadLen = 16_000_000;
        final int overflowPushes = 70;

        Path twoCbhPath = tempDir.resolve("corrupt_parallel.2cbh");
        Path twoCbgPath = tempDir.resolve("corrupt_parallel.2cbg");
        Game templateMatch = buildMatchingGame("Match");
        Board targetBoard = templateMatch.getEndNode().getBoard().makeCopy();

        long corruptOff1;
        long corruptOff2;
        long validOff0;
        UUID id0;
        UUID id1;
        UUID id2;
        UUID id3;

        TwoCbhChessDatabase db = new TwoCbhChessDatabase();
        db.createNew(twoCbhPath.toString());
        try {
            for (int i = 0; i < totalGames; i++) {
                Game g;
                if (i == validIdx0 || i == validIdx1 || i == validIdx2 || i == validIdx3) {
                    g = buildMatchingGame("Valid " + i);
                } else if (i == corruptIdx1 || i == corruptIdx2) {
                    g = buildPaddedFillerGame("Corrupt " + i);
                } else {
                    g = buildSmallGame("Filler " + i, "Test", "2026.12.23", "1", "W", "B", "*");
                }
                db.appendGame(g);
            }
            ArrayList<GameInfo> idx = db.getIndex();
            validOff0 = ((TwoCbhGameInfo) idx.get(validIdx0)).getCbgOffset();
            corruptOff1 = ((TwoCbhGameInfo) idx.get(corruptIdx1)).getCbgOffset();
            corruptOff2 = ((TwoCbhGameInfo) idx.get(corruptIdx2)).getCbgOffset();
            id0 = idx.get(validIdx0).getId();
            id1 = idx.get(validIdx1).getId();
            id2 = idx.get(validIdx2).getId();
            id3 = idx.get(validIdx3).getId();
        } finally {
            db.close();
        }

        // Inject corrupt .2cbg payloads in-place:
        // (1) >16 pieces custom setup + castle without rook + stray words,
        // (2) huge payloadLen past EOF + >64 nested 0xFFFD markers.
        ByteArrayOutputStream bad1Out = new ByteArrayOutputStream();
        int[] over16Words = buildOversizedTwoCbgWords(new int[]{TwoCbhMoveTable.CASTLE_WK, 0xFFFF});
        writeTwoCbgBlock(bad1Out, over16Words);
        byte[] badBlock1 = bad1Out.toByteArray();

        int[] pushWords = new int[2 + overflowPushes + 2];
        pushWords[0] = 0x0001;
        pushWords[1] = 0xFFFC;
        int wE4 = findTwoCbgMoveWord(4, 1, 4, 3, CONSTANTS.EMPTY);
        pushWords[2] = wE4;
        for (int i = 0; i < overflowPushes; i++) {
            pushWords[3 + i] = 0xFFFD;
        }
        pushWords[3 + overflowPushes] = 0xFFFF;
        ByteArrayOutputStream bad2Out = new ByteArrayOutputStream();
        writeTwoCbgBlock(bad2Out, pushWords);
        byte[] badBlock2 = bad2Out.toByteArray();
        putI32LE(badBlock2, 8, hugePayloadLen);

        try (FileChannel ch = FileChannel.open(twoCbgPath, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
            ch.write(ByteBuffer.wrap(badBlock1), corruptOff1);
            ch.write(ByteBuffer.wrap(badBlock2), corruptOff2);
        }

        TwoCbhChessDatabase reopened = new TwoCbhChessDatabase(twoCbhPath.toString());
        try {
            reopened.scanGames();
            SearchPattern pat = buildPosSearchPattern(targetBoard);
            reopened.search(pat);
            ArrayList<GameInfo> hits = reopened.getSearchResults();
            assertEquals(4, hits.size(), "2CBH parallel search with corrupt .2cbg games must return all 4 valid hits");
            assertTrue(containsId(hits, id0), "2CBH hit before corrupt game missing");
            assertTrue(containsId(hits, id1), "2CBH hit after corrupt game in same chunk missing");
            assertTrue(containsId(hits, id2), "2CBH hit after corrupt game in next chunk missing");
            assertTrue(containsId(hits, id3), "2CBH hit in last chunk missing");
        } finally {
            reopened.close();
        }

        // Verify TwoCbgPositionScanner catches per-game RuntimeException without propagating.
        verifyScannerCatch(twoCbgPath, validOff0, targetBoard, DbKind.TWO_CBH);

        // Verify TwoCbhChessDatabase.search() isolates a failing worker Future per chunk.
        if (Runtime.getRuntime().availableProcessors() >= 2) {
            verifyChunkIsolation(tempDir.resolve("twocbh_chunk_iso.2cbh"), DbKind.TWO_CBH);
        }
    }

    private static void verifyScannerCatch(
            Path cbgPath, long validOffset, Board targetBoard, DbKind kind) throws IOException {
        SearchPattern pat = buildPosSearchPattern(targetBoard);
        Scid5FastSearchScanner throwingMatcher = new Scid5FastSearchScanner(pat) {
            @Override
            public boolean matches(ScidPosition pos) {
                throw new RuntimeException("Simulated per-game scanner error");
            }
        };

        String clsName = (kind == DbKind.CBH)
                ? "org.asdfjkl.jfxchess.lib.CbhChessDatabase$CbgPositionScanner"
                : "org.asdfjkl.jfxchess.lib.TwoCbhChessDatabase$TwoCbgPositionScanner";
        String methodName = (kind == DbKind.CBH) ? "scanCbg" : "scanTwoCbg";

        try (FileChannel ch = FileChannel.open(cbgPath, StandardOpenOption.READ)) {
            Class<?> scannerCls = Class.forName(clsName);
            Constructor<?> ctor = scannerCls.getDeclaredConstructor();
            ctor.setAccessible(true);
            Object scanner = ctor.newInstance();
            Method scanMethod = scannerCls.getDeclaredMethod(
                    methodName, FileChannel.class, long.class, Scid5FastSearchScanner.class);
            scanMethod.setAccessible(true);

            boolean matched = (boolean) scanMethod.invoke(scanner, ch, validOffset, throwingMatcher);
            assertTrue(!matched, methodName + " must catch RuntimeException and return false");
        } catch (InvocationTargetException e) {
            throw new AssertionError(methodName + " propagated RuntimeException instead of isolating per game",
                    e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Failed to invoke " + clsName + "." + methodName, e);
        }
    }

    private static void verifyChunkIsolation(Path dbPath, DbKind kind) throws IOException {
        final int numThreads = Runtime.getRuntime().availableProcessors();
        final int gamesPerChunk = 2;
        final int totalGames = numThreads * gamesPerChunk;
        final int expectedSurviving = (numThreads - 1) * gamesPerChunk;

        Board d4Board = new Board(true);
        d4Board.apply(new Move("d2d4"));
        SearchPattern pat = buildPosSearchPattern(d4Board);

        ChessDatabase db = ChessDatabase.createDatabase(dbPath.toString());
        try {
            for (int i = 0; i < totalGames; i++) {
                Game g = (i < gamesPerChunk)
                        ? buildQuickD4Game("Fast " + i)
                        : buildDelayedD4Game("Slow " + i);
                db.appendGame(g);
            }
            AtomicBoolean injectedFailure = new AtomicBoolean(false);
            ProgressListener failingListener = new ProgressListener() {
                @Override
                public void onProgress(int percent) {
                    if (percent < 100 && injectedFailure.compareAndSet(false, true)) {
                        throw new RuntimeException("Simulated worker chunk failure");
                    }
                }

                @Override
                public boolean isCancelled() {
                    return false;
                }
            };
            db.search(pat, failingListener);
            assertTrue(injectedFailure.get(), kind + " expected worker progress callback to trigger");
            assertEquals(expectedSurviving, db.getSearchResults().size(),
                    kind + " search() must isolate failed worker chunk and keep all surviving chunks");
        } finally {
            db.close();
        }
    }

    // Verify CBH entity slabs with trailing slack or truncation resolve 28/32 headers cleanly.
    private static void verifyCbhSlabSlack(Path tempDir) throws IOException {
        final int[] headerSizes = {32, 28};
        final int nonAlignedCbpSlack = 19;
        final int nonAlignedCbtSlack = 17;
        final int alignedCbcSlack = 62;
        final int alignedCbsSlack = 68;

        for (int hdrSize : headerSizes) {
            Path base = tempDir.resolve("slack_hdr_" + hdrSize);
            writeSyntheticCbhDatabase(base, hdrSize, 26);
            appendSlackBytes(Path.of(base.toString() + ".cbp"), nonAlignedCbpSlack);
            appendSlackBytes(Path.of(base.toString() + ".cbt"), nonAlignedCbtSlack);
            appendSlackBytes(Path.of(base.toString() + ".cbc"), alignedCbcSlack);
            appendSlackBytes(Path.of(base.toString() + ".cbs"), alignedCbsSlack);

            CbhChessDatabase db = new CbhChessDatabase(base.toString() + ".cbh");
            try {
                db.scanGames();
                assertEquals(3, db.getNamebase().getPlayerCount(), "Slack hdr=" + hdrSize + " player count");
                assertEquals(1, db.getNamebase().getTournamentCount(), "Slack hdr=" + hdrSize + " tour count");
                assertEquals(1, db.getNamebase().getAnnotatorCount(), "Slack hdr=" + hdrSize + " anno count");
                assertEquals(1, db.getNamebase().getSourceCount(), "Slack hdr=" + hdrSize + " source count");

                GameInfo info0 = db.getIndex().get(0);
                assertEquals("Fischer, Bobby", info0.getWhite(), "Slack hdr=" + hdrSize + " White");
                assertEquals("Spassky, Boris", info0.getBlack(), "Slack hdr=" + hdrSize + " Black");
                assertEquals("Winter Cup", info0.getEvent(), "Slack hdr=" + hdrSize + " Event");
                assertEquals("Zurich", info0.getSite(), "Slack hdr=" + hdrSize + " Site");

                Game loaded0 = db.loadGame(info0);
                assertEquals("Test Annotator", loaded0.getHeader("Annotator"), "Slack hdr=" + hdrSize + " Annotator");
                assertEquals("Test Source", loaded0.getHeader("Source"), "Slack hdr=" + hdrSize + " Source");
            } finally {
                db.close();
            }

            // Truncated slab: header claims 10 records, file has 2 full records + 11 trailing bytes.
            Path truncBase = tempDir.resolve("trunc_hdr_" + hdrSize);
            byte[] truncCbp = buildCbhEntityFile(hdrSize, 67, 2, (buf, off, idx) -> {
                if (idx == 0) {
                    putWin1252Fixed(buf, off + 9, 30, "Fischer");
                    putWin1252Fixed(buf, off + 39, 20, "Bobby");
                } else {
                    putWin1252Fixed(buf, off + 9, 30, "Spassky");
                    putWin1252Fixed(buf, off + 39, 20, "Boris");
                }
            });
            putI32LE(truncCbp, 0, 10);
            byte[] withTail = Arrays.copyOf(truncCbp, truncCbp.length + 11);
            Files.write(Path.of(truncBase.toString() + ".cbp"), withTail);

            CbhNamebase nb = new CbhNamebase();
            nb.load(truncBase);
            assertEquals(2, nb.getPlayerCount(), "Truncated hdr=" + hdrSize + " clamped player count");
            assertEquals("Fischer, Bobby", nb.getPlayer(0), "Truncated hdr=" + hdrSize + " player 0");
            assertEquals("Spassky, Boris", nb.getPlayer(1), "Truncated hdr=" + hdrSize + " player 1");
            assertEquals("", nb.getPlayer(2), "Truncated hdr=" + hdrSize + " out-of-range player");
        }
    }

    private static void appendSlackBytes(Path file, int slackLen) throws IOException {
        byte[] slack = new byte[slackLen];
        Arrays.fill(slack, (byte) 0x5A);
        Files.write(file, slack, StandardOpenOption.APPEND);
    }

    // Verify CbhChessDatabase.open() marks readOnly when any existing namebase sibling is read-only.
    private static void verifyCbhRoNamebase(Path tempDir) throws IOException {
        final String[] exts = {".cbp", ".cbt", ".cbc", ".cbs"};
        Path base = tempDir.resolve("ro_sibling_cbh");
        writeSyntheticCbhDatabase(base, 32, 26);

        for (String ext : exts) {
            Path sibling = Path.of(base.toString() + ext);
            assertTrue(sibling.toFile().setReadOnly(), "Failed to mark " + ext + " read-only");
            try {
                CbhChessDatabase db = new CbhChessDatabase(base.toString() + ".cbh");
                try {
                    assertTrue(db.isReadOnly(), "CBH must be readOnly when " + ext + " is read-only");
                    Game extra = buildSmallGame("Blocked", "Nowhere", "2026.12.23", "1", "W", "B", "*");
                    assertThrowsUnsupported(() -> db.appendGame(extra), "appendGame on RO " + ext);
                } finally {
                    db.close();
                }
            } finally {
                sibling.toFile().setWritable(true);
            }
        }

        CbhChessDatabase writable = new CbhChessDatabase(base.toString() + ".cbh");
        try {
            assertTrue(!writable.isReadOnly(), "CBH must become writable once siblings are writable");
        } finally {
            writable.close();
        }
    }

    // Verify CbhNamebase does not commit memory on disk IOException in appendRecord/flushSlab.
    private static void verifyCbhNamebaseRollback(Path tempDir) throws IOException {
        Path base = tempDir.resolve("rollback_nb");
        Path cbp = Path.of(base.toString() + ".cbp");
        CbhNamebase nb = new CbhNamebase();
        nb.createEmpty(base);
        assertEquals(0, nb.findOrAddPlayer("Alpha, First"), "Initial player id");
        assertEquals(1, nb.getPlayerCount(), "Initial player count");

        assertTrue(cbp.toFile().setReadOnly(), "Failed to mark .cbp read-only");
        try {
            boolean singleFailed = false;
            try {
                nb.findOrAddPlayer("Fail, Single");
            } catch (IOException expected) {
                singleFailed = true;
            }
            assertTrue(singleFailed, "Non-batch append to read-only .cbp must throw IOException");
            assertEquals(1, nb.getPlayerCount(), "Non-batch IOException must not bump slab count");
            assertEquals("", nb.getPlayer(1), "Non-batch IOException must not expose uncommitted record");

            nb.beginBatch();
            nb.findOrAddPlayer("Fail, Batch");
            boolean batchFailed = false;
            try {
                nb.flushBatch();
            } catch (IOException expected) {
                batchFailed = true;
            }
            assertTrue(batchFailed, "Batch flush to read-only .cbp must throw IOException");
            assertEquals(1, nb.getPlayerCount(), "Batch flush IOException must not bump slab count");
            assertEquals("", nb.getPlayer(1), "Batch flush IOException must not expose uncommitted record");
        } finally {
            cbp.toFile().setWritable(true);
        }

        // After restoring write permission, retrying flushBatch must persist pending bytes cleanly.
        nb.flushBatch();
        assertEquals(2, nb.getPlayerCount(), "Retry flushBatch commits pending record");
        assertEquals("Fail, Batch", nb.getPlayer(1), "Committed batch record readable");
        assertEquals(2, nb.findOrAddPlayer("Fail, Single"), "Subsequent single append gets next id");

        CbhNamebase reloaded = new CbhNamebase();
        reloaded.load(base);
        assertEquals(3, reloaded.getPlayerCount(), "Reloaded player count after recovery");
        assertEquals("Alpha, First", reloaded.getPlayer(0), "Reloaded player 0");
        assertEquals("Fail, Batch", reloaded.getPlayer(1), "Reloaded player 1");
        assertEquals("Fail, Single", reloaded.getPlayer(2), "Reloaded player 2");
    }

    // Verify CbhChessDatabase.loadGame() applies root annotation (-1) when .cbg is missing.
    private static void verifyRootAnnoNoCbg(Path tempDir) throws IOException {
        Path base = tempDir.resolve("no_cbg_root_anno");
        writeSyntheticCbhDatabase(base, 32, 26);
        Files.delete(Path.of(base.toString() + ".cbg"));

        CbhChessDatabase db = new CbhChessDatabase(base.toString() + ".cbh");
        try {
            db.scanGames();
            ArrayList<GameInfo> idx = db.getIndex();
            assertEquals(2, idx.size(), "CBH without .cbg still indexes 2 games");

            Game g0 = db.loadGame(idx.get(0));
            GameNode root = g0.getRootNode();
            assertTrue(root.getVariations().isEmpty(), "Missing .cbg yields empty move tree");
            assertEquals("Opening prep!", root.getComment(),
                    "Missing .cbg must load root annotation (-1), not move 1 (0)");
            assertTrue(root.getNags().isEmpty(),
                    "Missing .cbg must not apply move 1 NAGs to root node");
            assertTrue(root.getColoredFields().isEmpty(),
                    "Missing .cbg must not apply move 1 colored squares to root node");
            assertTrue(root.getArrows().isEmpty(),
                    "Missing .cbg must not apply move 1 arrows to root node");
        } finally {
            db.close();
        }
    }

    // Verify mixed-case sibling resolution across CBH, 2CBH, CbhNamebase, and Converter.
    private static void verifyMixedCaseSiblings(Path tempDir) throws IOException {
        // 1. Case-sensitive FileSystem (zipfs) exercises parent-dir scan even on Windows.
        Path zipPath = tempDir.resolve("mixed_siblings_cs.zip");
        String[] zipEntries = {
            "db/MyDb.Cbh",
            "db/MYDB.cBg",
            "db/mydb.cBa",
            "db/MyDb.cbp",
            "db/MyDb.CBT",
            "db/mydb.CbS",
            "db/MyDb.CbS",
            "db/MyDb.2LiD",
            "db/Other.cbh"
        };
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipPath))) {
            for (String entryName : zipEntries) {
                zos.putNextEntry(new ZipEntry(entryName));
                zos.write(1);
                zos.closeEntry();
            }
        }
        try (FileSystem fs = FileSystems.newFileSystem(zipPath)) {
            Path dbDir = fs.getPath("/db");
            Path base = dbDir.resolve("MyDb");
            assertTrue(!Files.exists(base.resolveSibling("MyDb.cbh")),
                    "zipfs must be case-sensitive for exact lowercase probe");
            assertTrue(!Files.exists(base.resolveSibling("MyDb.CBH")),
                    "zipfs must be case-sensitive for exact uppercase probe");

            assertEquals("MyDb.Cbh",
                    CbCommon.resolveSiblingCaseInsensitive(base, ".cbh").getFileName().toString(),
                    "CbCommon resolves mixed-case .Cbh case-insensitively");
            assertEquals("MyDb.Cbh",
                    CbhChessDatabase.resolveExistingSibling(base, ".cbh").getFileName().toString(),
                    "Mixed-case .Cbh resolved case-insensitively");
            assertEquals("MYDB.cBg",
                    CbhChessDatabase.resolveExistingSibling(base, ".cbg").getFileName().toString(),
                    "Mismatched stem + mixed-case .cBg resolved");
            assertEquals("mydb.cBa",
                    CbhChessDatabase.resolveExistingSibling(base, ".cba").getFileName().toString(),
                    "Lower stem + mixed-case .cBa resolved");
            assertEquals("MyDb.cbp",
                    CbhChessDatabase.resolveExistingSibling(base, ".cbp").getFileName().toString(),
                    "Exact lowercase .cbp fast path");
            assertEquals("MyDb.CBT",
                    CbhChessDatabase.resolveExistingSibling(base, ".cbt").getFileName().toString(),
                    "Exact uppercase .CBT fast path");
            assertEquals("MyDb.CbS",
                    CbhChessDatabase.resolveExistingSibling(base, ".cbs").getFileName().toString(),
                    "Exact stem preferred when multiple case variants exist");
            assertEquals("MyDb.2LiD",
                    TwoCbhChessDatabase.resolveExistingSibling(base, ".2lid").getFileName().toString(),
                    "Mixed-case .2LiD resolved case-insensitively");
            assertEquals("MyDb.cbc",
                    CbhChessDatabase.resolveExistingSibling(base, ".cbc").getFileName().toString(),
                    "Missing sibling falls back to lowercase default");

            try {
                Method nbResolve = CbhNamebase.class.getDeclaredMethod(
                        "resolveSibling", Path.class, String.class);
                nbResolve.setAccessible(true);
                Path resolvedCbs = (Path) nbResolve.invoke(null, base, ".cbs");
                assertEquals("MyDb.CbS", resolvedCbs.getFileName().toString(),
                        "CbhNamebase resolves mixed-case sibling");
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException("Failed to invoke CbhNamebase.resolveSibling", e);
            }
        }

        // 2. End-to-end mixed-case CBH and 2CBH databases open, load, and convert cleanly.
        Path cbhSrc = tempDir.resolve("mixed_src_cbh");
        writeSyntheticCbhDatabase(cbhSrc, 32, 26);
        Path cbhMixDir = tempDir.resolve("mixed_cbh_dir");
        Files.createDirectories(cbhMixDir);
        Files.move(Path.of(cbhSrc + ".cbh"), cbhMixDir.resolve("MixDb.Cbh"));
        Files.move(Path.of(cbhSrc + ".cbg"), cbhMixDir.resolve("mIxDb.CbG"));
        Files.move(Path.of(cbhSrc + ".cba"), cbhMixDir.resolve("MIXDB.cBa"));
        Files.move(Path.of(cbhSrc + ".cbp"), cbhMixDir.resolve("MixDb.CbP"));
        Files.move(Path.of(cbhSrc + ".cbt"), cbhMixDir.resolve("mixdb.CbT"));
        Files.move(Path.of(cbhSrc + ".cbc"), cbhMixDir.resolve("MixDb.CbC"));
        Files.move(Path.of(cbhSrc + ".cbs"), cbhMixDir.resolve("MIXDB.CbS"));

        Path mixedCbh = cbhMixDir.resolve("MixDb.Cbh");
        verifyCbhDatabase(mixedCbh.toString());
        Path scidFromMixCbh = tempDir.resolve("mixed_cbh_out.si5");
        assertEquals(2, CbhToScid5Converter.convert(mixedCbh, scidFromMixCbh, null),
                "Mixed-case CBH converts to SCID5");

        Path twoSrc = tempDir.resolve("mixed_src_2cbh");
        writeSyntheticTwoCbhDatabase(twoSrc, false, false);
        Path twoMixDir = tempDir.resolve("mixed_2cbh_dir");
        Files.createDirectories(twoMixDir);
        Files.move(Path.of(twoSrc + ".2cbh"), twoMixDir.resolve("MixTwo.2CbH"));
        Files.move(Path.of(twoSrc + ".2cbg"), twoMixDir.resolve("mIxTwO.2CbG"));
        Files.move(Path.of(twoSrc + ".2cba"), twoMixDir.resolve("MIXTWO.2cBa"));
        Files.move(Path.of(twoSrc + ".2lid"), twoMixDir.resolve("MixTwo.2LiD"));

        Path mixedTwo = twoMixDir.resolve("MixTwo.2CbH");
        TwoCbhChessDatabase twoDb = new TwoCbhChessDatabase(mixedTwo.toString());
        try {
            twoDb.scanGames();
            assertEquals(2, twoDb.getIndex().size(), "Mixed-case 2CBH game count");
            assertEquals("Alpha, Alice", twoDb.getIndex().get(0).getWhite(), "Mixed-case 2CBH White");
            assertEquals("London Open", twoDb.getIndex().get(0).getEvent(), "Mixed-case 2CBH Event");
            assertEquals("e4", twoDb.loadGame(twoDb.getIndex().get(0)).getRootNode().getVariation(0).getSan(),
                    "Mixed-case 2CBH move 1");
        } finally {
            twoDb.close();
        }
        Path scidFromMixTwo = tempDir.resolve("mixed_2cbh_out.si5");
        assertEquals(2, CbhToScid5Converter.convert(mixedTwo, scidFromMixTwo, null),
                "Mixed-case 2CBH converts to SCID5");
    }

    // Verify partial open() and convertTwoCbh() errors close all opened FileChannels.
    private static void verifyChannelCleanup(Path tempDir) throws IOException {
        boolean isWindows = File.separatorChar == '\\';

        // 1. CBH partial open() error on .cba directory closes .cbh and .cbg channels.
        Path cbhBase = tempDir.resolve("leak_cbh");
        writeSyntheticCbhDatabase(cbhBase, 32, 26);
        Path cbhFile = Path.of(cbhBase.toString() + ".cbh");
        Path cbgFile = Path.of(cbhBase.toString() + ".cbg");
        Path cbaDir = Path.of(cbhBase.toString() + ".cba");
        Files.delete(cbaDir);
        Files.createDirectory(cbaDir);

        CbhChessDatabase cbhDb = new CbhChessDatabase();
        boolean cbhFailed = false;
        try {
            cbhDb.open(cbhFile.toString());
        } catch (IOException expected) {
            cbhFailed = true;
        }
        if (cbhFailed) {
            assertTrue(!cbhDb.isOpen(), "Failed CBH open() must leave DB closed");
            assertNullField(cbhDb, "cbhChannel", "Failed CBH open() must close cbhChannel");
            assertNullField(cbhDb, "cbgChannel", "Failed CBH open() must close cbgChannel");
            assertNullField(cbhDb, "cbaChannel", "Failed CBH open() must leave cbaChannel null");
            Files.delete(cbhFile);
            Files.delete(cbgFile);
        } else {
            assertTrue(!isWindows, "Windows must reject FileChannel.open on directory .cba");
            cbhDb.close();
        }

        // 2. 2CBH partial open() error on .2cba directory closes .2lid/.2cbh/.2cbg channels.
        Path twoBase = tempDir.resolve("leak_2cbh");
        writeSyntheticTwoCbhDatabase(twoBase, false, false);
        Path twoCbhFile = Path.of(twoBase.toString() + ".2cbh");
        Path twoCbgFile = Path.of(twoBase.toString() + ".2cbg");
        Path twoLidFile = Path.of(twoBase.toString() + ".2lid");
        Path twoCbaDir = Path.of(twoBase.toString() + ".2cba");
        Files.delete(twoCbaDir);
        Files.createDirectory(twoCbaDir);

        TwoCbhChessDatabase twoDb = new TwoCbhChessDatabase();
        boolean twoFailed = false;
        try {
            twoDb.open(twoCbhFile.toString());
        } catch (IOException expected) {
            twoFailed = true;
        }
        if (twoFailed) {
            assertTrue(!twoDb.isOpen(), "Failed 2CBH open() must leave DB closed");
            assertNullField(twoDb, "twoCbhChannel", "Failed 2CBH open() must close twoCbhChannel");
            assertNullField(twoDb, "twoCbgChannel", "Failed 2CBH open() must close twoCbgChannel");
            assertNullField(twoDb, "twoCbaChannel", "Failed 2CBH open() must leave twoCbaChannel null");
            assertNullField(twoDb.getNamebase(), "channel", "Failed 2CBH open() must close .2lid channel");
            Files.delete(twoCbhFile);
            Files.delete(twoCbgFile);
            Files.delete(twoLidFile);
        } else {
            assertTrue(!isWindows, "Windows must reject FileChannel.open on directory .2cba");
            twoDb.close();
        }

        // 3. convertTwoCbh() error after opening .2lid closes .2lid via try-with-resources.
        Path convBase = tempDir.resolve("leak_conv_2cbh");
        writeSyntheticTwoCbhDatabase(convBase, false, false);
        Path convLidFile = Path.of(convBase.toString() + ".2lid");
        Path badSi5Dir = tempDir.resolve("bad_target_out.si5");
        Files.createDirectory(badSi5Dir);

        boolean convFailed = false;
        try {
            CbhToScid5Converter.convert(
                    Path.of(convBase.toString() + ".2cbh"),
                    badSi5Dir,
                    null
            );
        } catch (IOException expected) {
            convFailed = true;
        }
        assertTrue(convFailed, "convertTwoCbh() with directory target .si5 must fail");
        Files.delete(convLidFile);
    }

    private static void assertNullField(Object target, String fieldName, String msg) {
        try {
            Field f = target.getClass().getDeclaredField(fieldName);
            f.setAccessible(true);
            assertTrue(f.get(target) == null, msg);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Failed to inspect field " + fieldName, e);
        }
    }

    // Verify mid-batch importGames/deleteGames errors still bump revision and publish events.
    private static void verifyPartialBatchNotify(Path tempDir, DbKind kind) throws IOException {
        String ext = (kind == DbKind.CBH) ? ".cbh" : ".2cbh";
        String tag = kind.name();
        verifyBatchImportNotify(tempDir, ext, tag);
        verifyBatchDeleteNotify(tempDir, ext, tag);
    }

    private static void verifyBatchImportNotify(Path tempDir, String ext, String tag) throws IOException {
        Path srcPgnPath = tempDir.resolve("batch_src_" + tag + ".pgn");
        PgnChessDatabase srcPgn = new PgnChessDatabase();
        srcPgn.createNew(srcPgnPath.toString());
        GameInfo src0 = srcPgn.appendGame(
                buildSmallGame("Partial Ok", "Bern", "2026.12.23", "1", "Alpha, A", "Beta, B", "1-0"));
        GameInfo src1 = srcPgn.appendGame(
                buildSmallGame("Partial Fail", "Bern", "2026.12.23", "2", "Gamma, G", "Delta, D", "0-1"));

        ChessDatabase failingSource = new PgnChessDatabase() {
            @Override
            public Game loadGame(GameInfo info) throws IOException {
                if (info != null && src1.getId().equals(info.getId())) {
                    throw new IOException("Simulated mid-batch load failure");
                }
                return srcPgn.loadGame(info);
            }
        };

        Path dstPath = tempDir.resolve("batch_import_" + tag + ext);
        ChessDatabase dst = ChessDatabase.createDatabase(dstPath.toString());
        try {
            ArrayList<ChessDatabaseEvent> events = new ArrayList<>();
            dst.addListener(events::add);

            // 0 persisted games before failure -> no revision bump, no event.
            long rev0 = dst.getRevision();
            boolean zeroFailed = false;
            try {
                dst.importGames(failingSource, List.of(src1), null);
            } catch (IOException expected) {
                zeroFailed = true;
            }
            assertTrue(zeroFailed, tag + " 0-game failing import must throw IOException");
            assertEquals(0, dst.getIndex().size(), tag + " 0-game failing import leaves index empty");
            assertEquals(rev0, dst.getRevision(), tag + " 0-game failing import must not bump revision");
            assertEquals(0, events.size(), tag + " 0-game failing import must not publish event");

            // 1 persisted game before failure -> must bump revision and publish GAME_APPENDED.
            boolean partialFailed = false;
            try {
                dst.importGames(failingSource, List.of(src0, src1), null);
            } catch (IOException expected) {
                partialFailed = true;
            }
            assertTrue(partialFailed, tag + " mid-batch failing import must throw IOException");
            assertEquals(1, dst.getIndex().size(), tag + " partial import keeps first game in index");
            assertEquals(rev0 + 1, dst.getRevision(), tag + " partial import must increment revision");
            assertEquals(1, events.size(), tag + " partial import must publish 1 event");
            assertEquals(ChessDatabaseEvent.Type.GAME_APPENDED, events.get(0).getType(),
                    tag + " partial import event type");
            assertEquals(rev0 + 1, events.get(0).getRevision(), tag + " partial import event revision");
            assertEquals(1, events.get(0).getAffectedGames().size(), tag + " partial import affected count");
        } finally {
            dst.close();
            srcPgn.close();
        }

        ChessDatabase reopened = ChessDatabase.openDatabase(dstPath.toString());
        try {
            reopened.scanGames();
            assertEquals(1, reopened.getIndex().size(), tag + " partial import persisted 1 game on disk");
            assertEquals("Partial Ok", reopened.getIndex().get(0).getEvent(), tag + " persisted game Event");
        } finally {
            reopened.close();
        }
    }

    private static void verifyBatchDeleteNotify(Path tempDir, String ext, String tag) throws IOException {
        Path dstPath = tempDir.resolve("batch_delete_" + tag + ext);
        ChessDatabase dst = ChessDatabase.createDatabase(dstPath.toString());
        try {
            GameInfo info0 = dst.appendGame(
                    buildSmallGame("Delete First", "Basel", "2026.12.23", "1", "One, A", "Two, B", "1-0"));
            GameInfo info1 = dst.appendGame(
                    buildSmallGame("Keep Second", "Basel", "2026.12.23", "2", "Three, C", "Four, D", "0-1"));
            GameInfo missing = new PgnGameInfo(UUID.randomUUID());

            ArrayList<ChessDatabaseEvent> events = new ArrayList<>();
            dst.addListener(events::add);

            // 0 deleted games before failure -> no revision bump, no event.
            long revBefore = dst.getRevision();
            boolean zeroFailed = false;
            try {
                dst.deleteGames(List.of(missing), null);
            } catch (IllegalArgumentException expected) {
                zeroFailed = true;
            }
            assertTrue(zeroFailed, tag + " 0-game failing deleteGames must throw");
            assertEquals(2, dst.getIndex().size(), tag + " 0-game failing deleteGames keeps both games");
            assertEquals(revBefore, dst.getRevision(), tag + " 0-game failing deleteGames must not bump revision");
            assertEquals(0, events.size(), tag + " 0-game failing deleteGames must not publish event");

            // 1 deleted game before failure -> must bump revision and publish GAME_DELETED.
            boolean partialFailed = false;
            try {
                dst.deleteGames(List.of(info0, missing), null);
            } catch (IllegalArgumentException expected) {
                partialFailed = true;
            }
            assertTrue(partialFailed, tag + " mid-batch failing deleteGames must throw");
            assertEquals(1, dst.getIndex().size(), tag + " partial deleteGames removed first game");
            assertEquals(info1.getId(), dst.getIndex().get(0).getId(), tag + " second game remains active");
            assertEquals(revBefore + 1, dst.getRevision(), tag + " partial deleteGames must increment revision");
            assertEquals(1, events.size(), tag + " partial deleteGames must publish 1 event");
            assertEquals(ChessDatabaseEvent.Type.GAME_DELETED, events.get(0).getType(),
                    tag + " partial deleteGames event type");
            assertEquals(revBefore + 1, events.get(0).getRevision(), tag + " partial deleteGames event revision");
            assertEquals(1, events.get(0).getAffectedGames().size(), tag + " partial deleteGames affected count");
            assertEquals(info0.getId(), events.get(0).getAffectedGames().get(0).getId(),
                    tag + " partial deleteGames affected game id");
        } finally {
            dst.close();
        }

        ChessDatabase reopened = ChessDatabase.openDatabase(dstPath.toString());
        try {
            reopened.scanGames();
            assertEquals(1, reopened.getIndex().size(), tag + " partial delete persisted on disk");
            assertEquals("Keep Second", reopened.getIndex().get(0).getEvent(), tag + " surviving game Event");
        } finally {
            reopened.close();
        }
    }

    // Verify 2CBH >260B UTF-8 records crossing byte 256 round-trip intact and readPlayerUncached bounds.
    private static void verifyTwoCbhLongRecords(Path tempDir) throws IOException {
        // Slot 1 layout: 4B prefix + 4B siteLen + 140B site + 4B eventLen = byte 152 start of event.
        // Event has 6B ("Café ") + 97B ("E"*97) -> byte 255, so 3-byte UTF-8 '日' occupies bytes 255..257.
        String longSite = "Zurich-" + "S".repeat(133);
        String longEvent = "Caf\u00E9 " + "E".repeat(97) + "\u65E5-Championship-2026-Final";
        int tourUtf8Bytes = longSite.getBytes(StandardCharsets.UTF_8).length
                + longEvent.getBytes(StandardCharsets.UTF_8).length;
        assertTrue(tourUtf8Bytes > 260, "Tournament site+event must exceed 260 UTF-8 bytes");

        // Slot 0 layout: 4B prefix + 4B lastLen + 140B last + 4B firstLen = byte 152 start of first.
        String longLast = "Karpov-" + "L".repeat(133);
        String longFirst = "Anatoly " + "F".repeat(95) + "\u65E5-Master";
        String longWhite = longLast + ", " + longFirst;

        // Slot 3 layout: 4B prefix + 4B annoLen -> byte 8 start of annotator; 247B prefix puts '日' at 255..257.
        String longAnnotator = "GM Caf\u00E9 " + "A".repeat(238) + "\u65E5-Analysis-Notes";

        Path dbPath = tempDir.resolve("long_utf8_records.2cbh");
        TwoCbhChessDatabase db = new TwoCbhChessDatabase();
        db.createNew(dbPath.toString());
        try {
            Game g = buildSmallGame(longEvent, longSite, "2026.12.23", "1", longWhite, "Short, Black", "1-0");
            g.setHeader("Annotator", longAnnotator);
            db.appendGame(g);

            // Add a 2nd game with a new tournament so Slot 1 has 2 entries while Slot 0 stays at 2 entries.
            Game g2 = buildSmallGame("Second Event", "Second Site", "2026.12.23", "2", longWhite, "Short, Black", "0-1");
            db.appendGame(g2);
            // Add a 3rd tournament so .2lid has 3 buckets (> 2 players in Slot 0).
            Game g3 = buildSmallGame("Third Event", "Third Site", "2026.12.23", "3", longWhite, "Short, Black", "*");
            db.appendGame(g3);
        } finally {
            db.close();
        }

        // Plant non-empty bytes in unused bucket 2 Slot 0 so an unguarded readPlayerUncached(2) would read them.
        Path lidPath = tempDir.resolve("long_utf8_records.2lid");
        byte[] lidBytes = Files.readAllBytes(lidPath);
        int bucket2Off = TwoCbhNamebase.DEFAULT_HEADER_SIZE + 2 * 4234;
        write2LidTwoStrings(lidBytes, bucket2Off, "Ghost", "Player");
        Files.write(lidPath, lidBytes);

        // Reopen cold so caches are empty and records must be read from disk via readSlotRecord().
        TwoCbhChessDatabase reopened = new TwoCbhChessDatabase(dbPath.toString());
        try {
            reopened.scanGames();
            ArrayList<GameInfo> idx = reopened.getIndex();
            assertEquals(3, idx.size(), "Long UTF-8 2CBH game count");

            GameInfo info0 = idx.get(0);
            assertEquals(longSite, info0.getSite(), "2CBH long Site round-trip");
            assertEquals(longEvent, info0.getEvent(), "2CBH long Event (>260B UTF-8 crossing 256) round-trip");
            assertEquals(longWhite, info0.getWhite(), "2CBH long White (>260B UTF-8 crossing 256) round-trip");

            Game loaded0 = reopened.loadGame(info0);
            assertEquals(longSite, loaded0.getHeader("Site"), "Loaded long Site");
            assertEquals(longEvent, loaded0.getHeader("Event"), "Loaded long Event");
            assertEquals(longWhite, loaded0.getHeader("White"), "Loaded long White");
            assertEquals(longAnnotator, loaded0.getHeader("Annotator"),
                    "Loaded long Annotator (>260B UTF-8 crossing 256)");

            TwoCbhNamebase nb = reopened.getNamebase();
            assertEquals(longWhite, nb.readPlayerUncached(0), "readPlayerUncached(0) >260B UTF-8");
            assertEquals("", nb.readPlayerUncached(-1), "readPlayerUncached(-1) must return empty");
            assertEquals("", nb.readPlayerUncached(2),
                    "readPlayerUncached(id >= entryCounts[0]) must not read unused bucket bytes");
            assertEquals("", nb.readPlayerUncached(999), "readPlayerUncached(999) must return empty");
        } finally {
            reopened.close();
        }
    }

    // Verify Scid5RecordEmitter validates >16 pieces/side, moving color, castling rook, and slot 0 KING.
    private static void verifyEmitterGuards(Path tempDir) throws IOException {
        verifyTwoCbhEmitterGuards(tempDir);
        verifyClassicCbhEmitterGuards(tempDir);
    }

    private static void verifyTwoCbhEmitterGuards(Path tempDir) throws IOException {
        Path base = tempDir.resolve("emitter_guard_2cbh");
        writeTwoCbhEmitterFixture(base);

        Path scidOut = tempDir.resolve("emitter_guard_2cbh.si5");
        int converted = CbhToScid5Converter.convert(Path.of(base.toString() + ".2cbh"), scidOut, null);
        // 6 source games: [0]=valid e4 e5, [1]=>16 pieces (skipped), [2]=wrong color,
        // [3]=castle no rook, [4]=slot 0 rook, [5]=valid d4 d5 -> 5 written.
        assertEquals(5, converted, "2CBH emitter must skip >16-piece game and convert remaining 5 games");

        Scid5ChessDatabase scid = new Scid5ChessDatabase(scidOut.toString());
        try {
            scid.scanGames();
            ArrayList<GameInfo> idx = scid.getIndex();
            assertEquals(5, idx.size(), "SCID5 index count after 2CBH emitter guard conversion");

            // [0] Valid 1. e4 e5
            assertEquals(Arrays.asList("e4", "e5"), collectMainlineSans(scid.loadGame(idx.get(0))),
                    "Valid game 0 SANs preserved");

            // [1] Wrong moving piece color (Black pawn moved on White's turn) -> 0 moves emitted
            assertEquals(0, ((Scid5GameInfo) idx.get(1)).getHalfMoves(),
                    "Wrong-color move must not be emitted to .sg5");
            assertTrue(scid.loadGame(idx.get(1)).getRootNode().getVariations().isEmpty(),
                    "Wrong-color game loads with 0 moves");

            // [2] Castling without rook -> 0 moves emitted
            assertEquals(0, ((Scid5GameInfo) idx.get(2)).getHalfMoves(),
                    "Castling without rook must not be emitted to .sg5");
            assertTrue(scid.loadGame(idx.get(2)).getRootNode().getVariations().isEmpty(),
                    "Castle-without-rook game loads with 0 moves");

            // [3] Slot 0 is ROOK (no White king) -> 0 moves emitted
            assertEquals(0, ((Scid5GameInfo) idx.get(3)).getHalfMoves(),
                    "Non-king slot 0 move must not be emitted as king move");
            assertTrue(scid.loadGame(idx.get(3)).getRootNode().getVariations().isEmpty(),
                    "Non-king slot 0 game loads with 0 moves");

            // [4] Valid 1. d4 d5 after malformed games
            assertEquals(Arrays.asList("d4", "d5"), collectMainlineSans(scid.loadGame(idx.get(4))),
                    "Valid trailing game SANs preserved");
        } finally {
            scid.close();
        }
    }

    private static void verifyClassicCbhEmitterGuards(Path tempDir) throws IOException {
        Path base = tempDir.resolve("emitter_guard_cbh");
        writeClassicCbhEmitterFixture(base);

        Path scidOut = tempDir.resolve("emitter_guard_cbh.si5");
        int converted = CbhToScid5Converter.convert(Path.of(base.toString() + ".cbh"), scidOut, null);
        // 4 source games: [0]=valid e4 e5, [1]=>16 pieces (skipped), [2]=castle no rook, [3]=valid d4 d5.
        assertEquals(3, converted, "Classic CBH emitter must skip >16-piece game and convert remaining 3 games");

        Scid5ChessDatabase scid = new Scid5ChessDatabase(scidOut.toString());
        try {
            scid.scanGames();
            ArrayList<GameInfo> idx = scid.getIndex();
            assertEquals(3, idx.size(), "SCID5 index count after classic CBH emitter guard conversion");
            assertEquals(Arrays.asList("e4", "e5"), collectMainlineSans(scid.loadGame(idx.get(0))),
                    "Classic CBH valid game 0 SANs");
            assertEquals(0, ((Scid5GameInfo) idx.get(1)).getHalfMoves(),
                    "Classic CBH castle without rook must emit 0 moves");
            assertEquals(Arrays.asList("d4", "d5"), collectMainlineSans(scid.loadGame(idx.get(2))),
                    "Classic CBH valid trailing game SANs");
        } finally {
            scid.close();
        }
    }

    private static void writeTwoCbhEmitterFixture(Path base) throws IOException {
        // Minimal .2lid with 2 players and 1 tournament
        int[] slotSizes = {1024, 1120, 220, 1024, 314, 532};
        int stride = 4234;
        byte[] lid = new byte[184 + 2 * stride];
        putI32BE(lid, 0, 184);
        putI32BE(lid, 4, 6);
        long[] counts = {2, 1, 0, 0, 0, 0};
        for (int s = 0; s < 6; s++) {
            int doff = 8 + s * 20;
            putI32BE(lid, doff, slotSizes[s]);
            putI64BE(lid, doff + 4, counts[s]);
            putI64BE(lid, doff + 12, -1L);
        }
        write2LidTwoStrings(lid, 184, "GuardW", "One");
        write2LidTwoStrings(lid, 184 + stride, "GuardB", "Two");
        write2LidTwoStrings(lid, 184 + 1024, "Lab", "EmitterTest");
        Files.write(Path.of(base.toString() + ".2lid"), lid);
        Files.write(Path.of(base.toString() + ".2cba"), new byte[16]);

        int wE4 = findTwoCbgMoveWord(4, 1, 4, 3, CONSTANTS.EMPTY);
        int wE5 = findTwoCbgMoveWord(4, 6, 4, 4, CONSTANTS.EMPTY);
        int wD4 = findTwoCbgMoveWord(3, 1, 3, 3, CONSTANTS.EMPTY);
        int wD5 = findTwoCbgMoveWord(3, 6, 3, 4, CONSTANTS.EMPTY);
        int wE5E6 = findTwoCbgMoveWord(4, 4, 4, 5, CONSTANTS.EMPTY);
        int wA1A2 = findTwoCbgMoveWord(0, 0, 0, 1, CONSTANTS.EMPTY);

        int pWKingE1 = 0xC000 + 45 + 0 * 64 + (4 * 8 + 0);
        int pWRookA1 = 0xC000 + 45 + 4 * 64 + (0 * 8 + 0);
        int pBKingE8 = 0xC000 + 45 + 5 * 64 + (4 * 8 + 7);
        int pBPawnE5 = 0xC000 + 733 + 4 * 6 + (4 - 1);

        ByteArrayOutputStream cbgOut = new ByteArrayOutputStream();
        long[] offs = new long[6];
        // [0] Valid 1. e4 e5
        offs[0] = cbgOut.size();
        writeTwoCbgBlock(cbgOut, new int[]{0x0001, 0xFFFC, wE4, wE5, 0xFFFF});
        // [1] Custom setup with 17 White pieces (> 16 limit)
        offs[1] = cbgOut.size();
        writeTwoCbgBlock(cbgOut, buildOversizedTwoCbgWords(new int[]{wE4, 0xFFFF}));
        // [2] Wrong moving color: White to move, Black pawn e5->e6
        offs[2] = cbgOut.size();
        writeTwoCbgBlock(cbgOut, new int[]{
            0x0001, 0xFFFB, 1, 0, 0, pWKingE1, pBKingE8, pBPawnE5, 0xFFFC, wE5E6, 0xFFFF
        });
        // [3] Castling without rook: Ke1, ke8, no Rh1, play O-O
        offs[3] = cbgOut.size();
        writeTwoCbgBlock(cbgOut, new int[]{
            0x0001, 0xFFFB, 1, 0, 0, pWKingE1, pBKingE8, 0xFFFC, TwoCbhMoveTable.CASTLE_WK, 0xFFFF
        });
        // [4] Slot 0 is ROOK (no White king): Ra1, ke8, play a1->a2
        offs[4] = cbgOut.size();
        writeTwoCbgBlock(cbgOut, new int[]{
            0x0001, 0xFFFB, 1, 0, 0, pWRookA1, pBKingE8, 0xFFFC, wA1A2, 0xFFFF
        });
        // [5] Valid 1. d4 d5
        offs[5] = cbgOut.size();
        writeTwoCbgBlock(cbgOut, new int[]{0x0001, 0xFFFC, wD4, wD5, 0xFFFF});
        Files.write(Path.of(base.toString() + ".2cbg"), cbgOut.toByteArray());

        byte[] tcbh = new byte[192 + 6 * 192];
        putU16LE(tcbh, 0x0A, 192);
        putI64LE(tcbh, 0x10, 7L);
        int date = (2026 << 9) | (12 << 5) | 23;
        for (int i = 0; i < 6; i++) {
            writeTwoCbhRec(tcbh, 192 + i * 192, 0x01010001L, offs[i], 0L,
                    0, 1, 0, -1L, -1L, 3, i + 1, 0, 0, 0, 0, date);
        }
        Files.write(Path.of(base.toString() + ".2cbh"), tcbh);
    }

    private static void writeClassicCbhEmitterFixture(Path base) throws IOException {
        byte[] cbp = buildCbhEntityFile(32, 67, 2, (buf, off, idx) ->
                putWin1252Fixed(buf, off + 9, 30, idx == 0 ? "GuardW" : "GuardB"));
        byte[] cbt = buildCbhEntityFile(32, 99, 1, (buf, off, idx) -> {
            putWin1252Fixed(buf, off + 9, 40, "ClassicGuard");
            putWin1252Fixed(buf, off + 49, 30, "Lab");
        });
        Files.write(Path.of(base.toString() + ".cbp"), cbp);
        Files.write(Path.of(base.toString() + ".cbt"), cbt);
        Files.write(Path.of(base.toString() + ".cbc"), buildCbhEntityFile(32, 62, 0, (b, o, i) -> {
        }));
        Files.write(Path.of(base.toString() + ".cbs"), buildCbhEntityFile(32, 68, 0, (b, o, i) -> {
        }));
        byte[] cbaHdr = new byte[26];
        putU16BE(cbaHdr, 0, 26);
        Files.write(Path.of(base.toString() + ".cba"), cbaHdr);

        ByteArrayOutputStream cbgOut = new ByteArrayOutputStream();
        byte[] cbgHdr = new byte[26];
        putU16BE(cbgHdr, 0, 26);
        cbgOut.writeBytes(cbgHdr);

        long[] offs = new long[4];
        // [0] Valid 1. e4 e5
        offs[0] = cbgOut.size();
        for (int b : encryptCbg(Arrays.asList(0xFF, 0xFF, 0x0C), false, null)) {
            cbgOut.write(b);
        }
        // [1] Custom 28-byte setup with 17 White pieces
        offs[1] = cbgOut.size();
        for (int b : encryptCbg(Arrays.asList(0x0C), true, buildOversizedSetup28())) {
            cbgOut.write(b);
        }
        // [2] Custom 28-byte setup Ke1 vs ke8 (no rook) + OP_CASTLE_K (0x76)
        offs[2] = cbgOut.size();
        byte[] kingsOnly = buildKingsOnlySetup28();
        for (int b : encryptCbg(Arrays.asList(0x76, 0x0C), true, kingsOnly)) {
            cbgOut.write(b);
        }
        // [3] Valid 1. d4 d5 (Pd slot 3 double push: 0x0B)
        offs[3] = cbgOut.size();
        for (int b : encryptCbg(Arrays.asList(0x0B, 0x0B, 0x0C), false, null)) {
            cbgOut.write(b);
        }
        Files.write(Path.of(base.toString() + ".cbg"), cbgOut.toByteArray());

        byte[] cbh = new byte[46 + 4 * 46];
        cbh[4] = 46;
        cbh[5] = 1;
        putI32BE(cbh, 6, 5);
        int date = (2026 << 9) | (12 << 5) | 23;
        for (int i = 0; i < 4; i++) {
            writeCbhRecord(cbh, 46 + i * 46, 0x01, offs[i], 0, 0, 1, 0, 0, 0, date, 3, i + 1, 0, 0, 0, 0);
        }
        Files.write(Path.of(base.toString() + ".cbh"), cbh);
    }

    private static SearchPattern buildPosSearchPattern(Board targetBoard) {
        SearchPattern pat = new SearchPattern();
        pat.setSearchGameData(false);
        pat.setSearchPosition(true);
        pat.setSearchTurn(SearchPattern.TURN_ANY);
        pat.setSearchBoard(targetBoard.makeCopy());
        return pat;
    }

    private static Game buildMatchingGame(String event) {
        Game g = buildSmallGame(event, "Test", "2026.12.23", "1", "W", "B", "*");
        g.getRootNode().getVariations().clear();
        g.setCurrent(g.getRootNode());
        String[] moves = {"d2d4", "d7d5", "g1f3", "g8f6", "c1g5"};
        for (String uci : moves) {
            g.applyMove(new Move(uci));
        }
        g.setCurrent(g.getRootNode());
        return g;
    }

    private static Game buildPaddedFillerGame(String event) {
        Game g = buildSmallGame(event, "Test", "2026.12.23", "1", "W", "B", "*");
        g.getRootNode().getVariations().clear();
        g.setCurrent(g.getRootNode());
        // Enough moves so any injected corrupt block fits in-place without spilling into next game.
        for (int i = 0; i < 40; i++) {
            g.applyMove(new Move("g1f3"));
            g.applyMove(new Move("g8f6"));
            g.applyMove(new Move("f3g1"));
            g.applyMove(new Move("f6g8"));
        }
        g.setCurrent(g.getRootNode());
        return g;
    }

    private static Game buildQuickD4Game(String event) {
        Game g = buildSmallGame(event, "Test", "2026.12.23", "1", "W", "B", "*");
        g.getRootNode().getVariations().clear();
        g.setCurrent(g.getRootNode());
        g.applyMove(new Move("d2d4"));
        g.setCurrent(g.getRootNode());
        return g;
    }

    private static Game buildDelayedD4Game(String event) {
        Game g = buildSmallGame(event, "Test", "2026.12.23", "1", "W", "B", "*");
        g.getRootNode().getVariations().clear();
        g.setCurrent(g.getRootNode());
        for (int i = 0; i < 20; i++) {
            g.applyMove(new Move("g1f3"));
            g.applyMove(new Move("g8f6"));
            g.applyMove(new Move("f3g1"));
            g.applyMove(new Move("f6g8"));
        }
        g.applyMove(new Move("d2d4"));
        g.setCurrent(g.getRootNode());
        return g;
    }

    private static byte[] buildOversizedSetup28() {
        // 17 White pieces (full rank 1 + full rank 2 + extra pawn on d3) + Black King on e8.
        byte[] setup28 = new byte[28];
        setup28[0] = 0x01;
        setup28[1] = 0x00;
        setup28[2] = 0x00;
        setup28[3] = 0x01;
        int bitPos = 0;
        for (int cm = 0; cm < 64; cm++) {
            int file = cm >> 3;
            int rank = cm & 7;
            int code = -1;
            if (rank == 0) {
                code = (file == 4) ? 0b10001 : 0b10110; // White King on e1, White pawns elsewhere
            } else if (rank == 1) {
                code = 0b10110; // 8 White pawns on rank 2
            } else if (file == 3 && rank == 2) {
                code = 0b10110; // 17th White piece on d3
            } else if (file == 4 && rank == 7) {
                code = 0b11001; // Black King on e8
            }
            if (code == -1) {
                bitPos++;
            } else {
                for (int b = 4; b >= 0; b--) {
                    writeBit(setup28, 4, bitPos++, (code >>> b) & 1);
                }
            }
        }
        return setup28;
    }

    private static byte[] buildKingsOnlySetup28() {
        byte[] setup28 = new byte[28];
        setup28[0] = 0x01;
        setup28[1] = 0x00;
        setup28[2] = 0x00;
        setup28[3] = 0x01;
        int bitPos = 0;
        for (int cm = 0; cm < 64; cm++) {
            int code = -1;
            if (cm == 32) {
                code = 0b10001; // White King on e1
            } else if (cm == 39) {
                code = 0b11001; // Black King on e8
            }
            if (code == -1) {
                bitPos++;
            } else {
                for (int b = 4; b >= 0; b--) {
                    writeBit(setup28, 4, bitPos++, (code >>> b) & 1);
                }
            }
        }
        return setup28;
    }

    private static int[] buildOversizedTwoCbgWords(int[] tailMoves) {
        // 17 White pieces (King e1 + 8 Queens on rank 3 + 8 Pawns on rank 2) + Black King e8.
        ArrayList<Integer> words = new ArrayList<>();
        words.add(0x0001);
        words.add(0xFFFB);
        words.add(1);
        words.add(0);
        words.add(0);
        words.add(0xC000 + 45 + 0 * 64 + (4 * 8 + 0)); // White King e1
        words.add(0xC000 + 45 + 5 * 64 + (4 * 8 + 7)); // Black King e8
        for (int file = 0; file < 8; file++) {
            words.add(0xC000 + 45 + 1 * 64 + (file * 8 + 2)); // 8 White Queens on rank 3
            words.add(0xC000 + 685 + file * 6 + (1 - 1));     // 8 White Pawns on rank 2
        }
        words.add(0xFFFC);
        for (int m : tailMoves) {
            words.add(m);
        }
        int[] out = new int[words.size()];
        for (int i = 0; i < words.size(); i++) {
            out[i] = words.get(i);
        }
        return out;
    }

    private static boolean containsId(List<GameInfo> list, UUID id) {
        for (int i = 0; i < list.size(); i++) {
            if (id.equals(list.get(i).getId())) {
                return true;
            }
        }
        return false;
    }

    private static void verifyCbhDatabase(String openPath) throws IOException {
        CbhChessDatabase db = new CbhChessDatabase();
        try {
            db.open(openPath);
            assertTrue(!db.isReadOnly(), "CBH database should be writable");
            assertTrue(db.isOpen(), "CBH database should report open");
            db.scanGames();

            ArrayList<GameInfo> index = db.getIndex();
            assertEquals(2, index.size(), "Guiding text (0x03) and deleted (0x81) records must be skipped");

            GameInfo g0Info = index.get(0);
            assertEquals("Fischer, Bobby", g0Info.getWhite(), "White name");
            assertEquals("Spassky, Boris", g0Info.getBlack(), "Black name");
            assertEquals("Fischer", g0Info.getWhiteSurname(), "White surname");
            assertEquals("Winter Cup", g0Info.getEvent(), "Event title");
            assertEquals("Zurich", g0Info.getSite(), "Event site");
            assertEquals("2025.03.14", g0Info.getDate(), "Game date");
            assertEquals("3.2", g0Info.getRound(), "Round with subround");
            assertEquals("1-0", g0Info.getResult(), "Result");
            assertEquals("B01", g0Info.getEco(), "ECO");
            assertEquals("2750", g0Info.getWhiteElo(), "White ELO");
            assertEquals("2690", g0Info.getBlackElo(), "Black ELO");

            Game g0 = db.loadGame(g0Info);
            assertEquals("Test Annotator", g0.getHeader("Annotator"), "Annotator tag");
            assertEquals("Test Source", g0.getHeader("Source"), "Source tag");

            GameNode root = g0.getRootNode();
            assertEquals("Opening prep!", root.getComment(), "Root prefers Universal over German");

            // Mainline: 1. e4 d5 2. exd5 (2... Nc6 3. Nc3) 2... e5 3. dxe6 b5 4. e7 b4 5. exf8=Q ... 7... b1=N+
            assertTrue(root.getVariations().size() == 1, "Root has 1 child");
            GameNode n1 = root.getVariation(0); // 1. e4
            assertEquals("e4", n1.getSan(), "Move 1 SAN");
            assertEquals("Sharp 1.Qf7", n1.getComment(), "Move 1 prefers English and converts figurines");
            assertTrue(n1.getNags().contains(1), "Move 1 has NAG $1");
            assertTrue(n1.getNags().contains(10), "Move 1 has mapped eval NAG $10 (from 0x0B)");
            assertEquals(1, n1.getColoredFields().size(), "Move 1 has colored square");
            assertEquals(4, n1.getColoredFields().get(0).x, "Colored square file e");
            assertEquals(3, n1.getColoredFields().get(0).y, "Colored square rank 4");
            assertEquals(1, n1.getArrows().size(), "Move 1 has arrow");

            GameNode d5 = n1.getVariation(0);
            GameNode exd5 = d5.getVariation(0);
            assertEquals(2, exd5.getVariations().size(), "Branch point has mainline + sideline");
            GameNode mainE5 = exd5.getVariation(0);
            GameNode varNc6 = exd5.getVariation(1);
            assertEquals("e5", mainE5.getSan(), "Mainline variation(0) is 2...e5");
            assertEquals("Nc6", varNc6.getSan(), "Sideline variation(1) is 2...Nc6");
            assertEquals("Side comment", varNc6.getComment(), "Variation comment mapped properly");
            assertEquals("Nc3", varNc6.getVariation(0).getSan(), "Variation move 3.Nc3");

            // Post-POP annotation on mainline move 3.dxe6 (EP) using (moveSeq - 1) alignment
            GameNode dxe6 = mainE5.getVariation(0);
            assertEquals("dxe6", dxe6.getSan(), "En passant capture");
            assertEquals("En passant!", dxe6.getComment(), "Post-POP annotation aligned cleanly");

            // Check promotions down mainline: 3...b5 4.e7 b4 5.exf8=Q+ Kd7 6.Nc3 b3 7.Nb5 b2 8.Ke2 b1=N
            GameNode promoW = dxe6.getVariation(0).getVariation(0).getVariation(0).getVariation(0);
            assertEquals("exf8=Q+", promoW.getSan(), "White promotion via 0x29 escape");
            GameNode promoB = promoW.getVariation(0).getVariation(0).getVariation(0)
                    .getVariation(0).getVariation(0).getVariation(0).getVariation(0);
            assertEquals("b1=N", promoB.getSan(), "Black underpromotion via 0x29 escape");

            // Custom setup game (Game 1): single White pawn on h5 occupying slot 0 (Pa), custom castling WQ
            GameInfo g1Info = index.get(1);
            assertEquals("1/2-1/2", g1Info.getResult(), "Game 1 result");
            Game g1 = db.loadGame(g1Info);
            String fen = g1.getRootNode().getBoard().fen();
            assertTrue(fen.contains("4k3") && fen.contains("7P") && fen.contains("Q"),
                    "Custom setup FEN should preserve king/rook/h5-pawn and WQ castling: " + fen);
            assertEquals(1, g1.getRootNode().getVariations().size(), "Custom game has 1 move");
            assertEquals("h6", g1.getRootNode().getVariation(0).getSan(), "Lone h5 pawn uses slot 0 (Pa)");

            // Header search
            SearchPattern hp = new SearchPattern();
            hp.setSearchGameData(true);
            hp.setWhiteName("Fischer");
            db.search(hp);
            assertEquals(1, db.getSearchResults().size(), "Header player search matches 1 game");

            // Inclusive Elo boundary search (ONE, BOTH, AVG)
            verifyCbhEloBounds(db, g0Info, g1Info);

            // Position search (custom setup board or after e8=Q)
            SearchPattern posPat = new SearchPattern();
            posPat.setSearchGameData(false);
            posPat.setSearchPosition(true);
            posPat.setSearchTurn(SearchPattern.TURN_BLACK);
            posPat.setSearchBoard(promoW.getBoard().makeCopy());
            db.search(posPat);
            assertEquals(1, db.getSearchResults().size(), "Position search finds promoted Q position");
            db.resetSearch();
            assertTrue(!db.isSearchActive(), "resetSearch deactivates search");
        } finally {
            db.close();
        }
    }

    public static void syntheticTwoCbhAnd2LidEdgeCasesTest() {
        System.out.println("Testing synthetic 2CBH (.2cbh/.2cbg/.2cba/.2lid)...");
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess_2cbh_test_");
            // Case A: Slot 3 (Annotators) empty -> fallback to Slot 0, plus truncated final .2lid bucket!
            Path baseA = tempDir.resolve("two_slot3_empty");
            writeSyntheticTwoCbhDatabase(baseA, false, true);

            TwoCbhChessDatabase db = new TwoCbhChessDatabase(baseA.toString() + ".2cbh");
            try {
                assertTrue(!db.isReadOnly(), "2CBH should be writable");
                db.scanGames();
                ArrayList<GameInfo> idx = db.getIndex();
                assertEquals(2, idx.size(), "Guiding text & deleted records skipped in 2CBH");

                GameInfo g0 = idx.get(0);
                assertEquals("Alpha, Alice", g0.getWhite(), "Truncated last .2lid bucket decodes safely");
                assertEquals("Beta, Bob", g0.getBlack(), "Black name");
                assertEquals("London Open", g0.getEvent(), "Slot 1 Event (Title comes second)");
                assertEquals("London", g0.getSite(), "Slot 1 Site (Place comes first)");
                assertEquals("C42", g0.getEco(), "2CBH ECO");

                Game loaded0 = db.loadGame(g0);
                assertEquals("Gamma, Greg", loaded0.getHeader("Annotator"),
                        "When Slot 3 count == 0, annotator_id indexes Slot 0 Players");
                assertEquals("Custom Publisher Press", loaded0.getHeader("Source"), "Slot 2 Source");

                GameNode root = loaded0.getRootNode();
                assertEquals("Root UF KQNBR!", normalizeSpaces(root.getComment()),
                        "Root UTF-8 PUA figurines decoded: " + root.getComment());

                // Mainline + C_rev check + 0x0013 skip verification
                GameNode n1 = root.getVariation(0); // 1. e4
                assertEquals("e4", n1.getSan(), "1.e4");
                assertEquals("PreWin Qf4", n1.getComment(),
                        "0x0082 + Win-1252 fallback figurines normalized & multi-lang EN selected");

                GameNode n1Reply = n1.getVariation(0); // 1...e5
                assertEquals(2, n1Reply.getVariations().size(), "Branch at move 2");
                GameNode mainNf3 = n1Reply.getVariation(0); // mainline C_rev mv=3
                GameNode varBc4 = n1Reply.getVariation(1);  // sideline C_rev mv=5
                assertEquals("Nf3", mainNf3.getSan(), "Mainline variation(0)");
                assertEquals("Bc4", varBc4.getSan(), "Sideline variation(1)");
                assertEquals("After ref citation", varBc4.getComment(),
                        "0x0013 skipped cleanly without corrupting later C_rev comments");

                // Game 1 custom setup (0xFFFB + 0xC02D..0xC30C piece words)
                Game loaded1 = db.loadGame(idx.get(1));
                String fen1 = loaded1.getRootNode().getBoard().fen();
                assertTrue(fen1.contains("1k6") && fen1.contains("4P3"),
                        "2CBG custom setup decoded: " + fen1);
                GameNode g1M1 = loaded1.getRootNode().getVariation(0);
                GameNode g1M2 = g1M1.getVariation(0);
                GameNode g1M3 = g1M2.getVariation(0);
                assertEquals("e7", g1M1.getSan(), "Setup move e7");
                assertEquals("Kc7", g1M2.getSan(), "Setup move Kc7");
                assertEquals("e8=N+", g1M3.getSan(), "Underpromotion in 2CBG setup game");

                // Inclusive Elo boundary search (ONE, BOTH, AVG)
                verifyTwoCbhEloBounds(db, g0);

                // Position search in 2CBH
                SearchPattern posPat = new SearchPattern();
                posPat.setSearchGameData(false);
                posPat.setSearchPosition(true);
                posPat.setSearchTurn(SearchPattern.TURN_BLACK);
                posPat.setSearchBoard(varBc4.getBoard().makeCopy());
                db.search(posPat);
                assertEquals(1, db.getSearchResults().size(), "2CBH position search finds variation move");
            } finally {
                db.close();
            }

            // Case B: Slot 3 non-empty
            Path baseB = tempDir.resolve("two_slot3_nonempty");
            writeSyntheticTwoCbhDatabase(baseB, true, false);
            TwoCbhChessDatabase dbB = new TwoCbhChessDatabase(baseB.toString() + ".2lid");
            try {
                dbB.scanGames();
                Game gB = dbB.loadGame(dbB.getIndex().get(0));
                assertEquals("Slot3Annotator", gB.getHeader("Annotator"),
                        "When Slot 3 count > 0, annotator_id reads Slot 3");
            } finally {
                dbB.close();
            }

            // Case C: Parallel search corrupt-record isolation & per-chunk Future recovery
            verifyCorruptTwoCbgSearch(tempDir);

            // Case D: 2CBH >260B UTF-8 records crossing byte 256 & readPlayerUncached bounds
            verifyTwoCbhLongRecords(tempDir);

            // Case E: .2cba signed int overflow (len = 0x7FFFFFFF) and stale setup EP guards
            verifyTwoCbaLenOverflow(tempDir);
            verifyStaleSetupEp(tempDir);

            System.out.println("  syntheticTwoCbhAnd2LidEdgeCasesTest PASSED.");
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            deleteDirRecursive(tempDir);
        }
    }

    // Verify CBH Elo filters treat minElo and maxElo inclusively.
    private static void verifyCbhEloBounds(CbhChessDatabase db, GameInfo g0Info, GameInfo g1Info) {
        final int whiteElo0 = 2750;
        final int blackElo0 = 2690;
        final int avgElo0 = 2720;
        final int elo1 = 2600;

        assertEloSearch(db, SearchPattern.SEARCH_ONE_ELO, whiteElo0, whiteElo0, 1, g0Info.getId(),
                "CBH ONE_ELO exact 2750");
        assertEloSearch(db, SearchPattern.SEARCH_ONE_ELO, blackElo0, blackElo0, 1, g0Info.getId(),
                "CBH ONE_ELO exact 2690");
        assertEloSearch(db, SearchPattern.SEARCH_ONE_ELO, whiteElo0 + 1, whiteElo0 + 1, 0, null,
                "CBH ONE_ELO above max");

        assertEloSearch(db, SearchPattern.SEARCH_BOTH_ELO, blackElo0, whiteElo0, 1, g0Info.getId(),
                "CBH BOTH_ELO exact [2690, 2750]");
        assertEloSearch(db, SearchPattern.SEARCH_BOTH_ELO, elo1, elo1, 1, g1Info.getId(),
                "CBH BOTH_ELO exact 2600");
        assertEloSearch(db, SearchPattern.SEARCH_BOTH_ELO, whiteElo0, whiteElo0, 0, null,
                "CBH BOTH_ELO exact 2750 excludes 2690");

        assertEloSearch(db, SearchPattern.SEARCH_AVG_ELO, avgElo0, avgElo0, 1, g0Info.getId(),
                "CBH AVG_ELO exact 2720");
        assertEloSearch(db, SearchPattern.SEARCH_AVG_ELO, elo1, elo1, 1, g1Info.getId(),
                "CBH AVG_ELO exact 2600");
        assertEloSearch(db, SearchPattern.SEARCH_AVG_ELO, whiteElo0, whiteElo0, 0, null,
                "CBH AVG_ELO exact 2750");
    }

    // Verify 2CBH Elo filters treat minElo and maxElo inclusively.
    private static void verifyTwoCbhEloBounds(TwoCbhChessDatabase db, GameInfo g0Info) {
        final int whiteElo0 = 2800;
        final int blackElo0 = 2780;
        final int avgElo0 = 2790;

        assertEloSearch(db, SearchPattern.SEARCH_ONE_ELO, whiteElo0, whiteElo0, 1, g0Info.getId(),
                "2CBH ONE_ELO exact 2800");
        assertEloSearch(db, SearchPattern.SEARCH_ONE_ELO, blackElo0, blackElo0, 1, g0Info.getId(),
                "2CBH ONE_ELO exact 2780");
        assertEloSearch(db, SearchPattern.SEARCH_ONE_ELO, whiteElo0 + 1, whiteElo0 + 1, 0, null,
                "2CBH ONE_ELO above max");

        assertEloSearch(db, SearchPattern.SEARCH_BOTH_ELO, blackElo0, whiteElo0, 1, g0Info.getId(),
                "2CBH BOTH_ELO exact [2780, 2800]");
        assertEloSearch(db, SearchPattern.SEARCH_BOTH_ELO, whiteElo0, whiteElo0, 0, null,
                "2CBH BOTH_ELO exact 2800 excludes 2780");

        assertEloSearch(db, SearchPattern.SEARCH_AVG_ELO, avgElo0, avgElo0, 1, g0Info.getId(),
                "2CBH AVG_ELO exact 2790");
        assertEloSearch(db, SearchPattern.SEARCH_AVG_ELO, whiteElo0, whiteElo0, 0, null,
                "2CBH AVG_ELO exact 2800");
        assertEloSearch(db, SearchPattern.SEARCH_AVG_ELO, 0, 0, 0, null,
                "2CBH AVG_ELO 0 excludes unrated games");
    }

    private static void assertEloSearch(
            ChessDatabase db,
            int checkElo,
            int minElo,
            int maxElo,
            int expectedCount,
            UUID expectedId,
            String label) {
        SearchPattern pat = new SearchPattern();
        pat.setSearchGameData(true);
        pat.setCheckElo(checkElo);
        pat.setMinElo(minElo);
        pat.setMaxElo(maxElo);
        db.search(pat);

        ArrayList<GameInfo> hits = db.getSearchResults();
        assertEquals(expectedCount, hits.size(), label + " hit count");
        if (expectedId != null && !hits.isEmpty()) {
            assertEquals(expectedId, hits.get(0).getId(), label + " matched game ID");
        }
    }

    public static void syntheticCbhAndTwoCbhToScid5RoundTripTest() {
        System.out.println("Testing CBH and 2CBH direct streaming conversion to SCID5...");
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess_conv_test_");

            // 1. CBH -> SCID5 round-trip equivalence
            Path cbhBase = tempDir.resolve("src_cbh");
            writeSyntheticCbhDatabase(cbhBase, 32, 26);
            Path scidFromCbh = tempDir.resolve("out_from_cbh.si5");

            AtomicInteger lastPct = new AtomicInteger(-1);
            int cbhConverted = CbhToScid5Converter.convert(
                    Path.of(cbhBase.toString() + ".cbh"),
                    scidFromCbh,
                    new ProgressListener() {
                        @Override
                        public void onProgress(int percent) {
                            lastPct.set(percent);
                        }

                        @Override
                        public boolean isCancelled() {
                            return false;
                        }
                    }
            );
            assertEquals(2, cbhConverted, "Converted game count from CBH");
            assertEquals(100, lastPct.get(), "Final progress 100%");
            assertRoundTripEquivalent(
                    Path.of(cbhBase.toString() + ".cbh"),
                    scidFromCbh,
                    "CBH -> SCID5"
            );

            // 2. 2CBH -> SCID5 round-trip equivalence
            Path twoBase = tempDir.resolve("src_2cbh");
            writeSyntheticTwoCbhDatabase(twoBase, false, true);
            Path scidFrom2Cbh = tempDir.resolve("out_from_2cbh.si5");
            int twoConverted = CbhToScid5Converter.convert(
                    Path.of(twoBase.toString() + ".2cbh"),
                    scidFrom2Cbh,
                    null
            );
            assertEquals(2, twoConverted, "Converted game count from 2CBH");
            assertRoundTripEquivalent(
                    Path.of(twoBase.toString() + ".2cbh"),
                    scidFrom2Cbh,
                    "2CBH -> SCID5"
            );

            // 3. Cancellation cleans up partial target files
            Path cancelTarget = tempDir.resolve("cancelled_out.si5");
            CbhToScid5Converter.convert(
                    Path.of(twoBase.toString() + ".2cbh"),
                    cancelTarget,
                    new ProgressListener() {
                        @Override
                        public void onProgress(int percent) {
                        }

                        @Override
                        public boolean isCancelled() {
                            return true;
                        }
                    }
            );
            assertTrue(!Files.exists(cancelTarget), "Cancelled .si5 must be deleted");
            assertTrue(!Files.exists(tempDir.resolve("cancelled_out.sn5")), "Cancelled .sn5 must be deleted");
            assertTrue(!Files.exists(tempDir.resolve("cancelled_out.sg5")), "Cancelled .sg5 must be deleted");

            // 4. Classic .cbg read-length clamp must not truncate >2 GiB file sizes
            verifyCbgLargeFileReadClamp();

            // 5. Converter Scid5RecordEmitter guards (>16 pieces, color, castling rook, slot 0 KING)
            verifyEmitterGuards(tempDir);

            System.out.println("  syntheticCbhAndTwoCbhToScid5RoundTripTest PASSED.");
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            deleteDirRecursive(tempDir);
        }
    }

    // Verify classic .cbg block-read clamping avoids signed 32-bit truncation on >2 GiB files.
    private static void verifyCbgLargeFileReadClamp() {
        final long threeGibSize = 3_000_000_000L;
        final long headerOffset = CbhChessDatabase.CBG_HEADER_SIZE;
        final long twoGibBoundary = (1L << 31) + headerOffset;
        final long fourGibBoundary = (1L << 32) + headerOffset;
        final int blockLen = 4096;
        final int tailBytes = 500;

        try {
            Method clamp = CbhToScid5Converter.class.getDeclaredMethod(
                    "clampBlockReadLen", int.class, long.class, long.class);
            clamp.setAccessible(true);

            int clampedThreeGib = (int) clamp.invoke(null, blockLen, threeGibSize, headerOffset);
            assertEquals(blockLen, clampedThreeGib,
                    ">2 GiB classic .cbg read length must clamp to blockLen without int wrap");

            int clampedTwoGib = (int) clamp.invoke(null, blockLen, twoGibBoundary, headerOffset);
            assertEquals(blockLen, clampedTwoGib,
                    "2 GiB boundary .cbg read length must not wrap to Integer.MIN_VALUE");

            int clampedFourGib = (int) clamp.invoke(null, blockLen, fourGibBoundary, headerOffset);
            assertEquals(blockLen, clampedFourGib,
                    "4 GiB boundary .cbg read length must not wrap to zero");

            int clampedTail = (int) clamp.invoke(
                    null, blockLen, threeGibSize, threeGibSize - tailBytes);
            assertEquals(tailBytes, clampedTail,
                    "Near-EOF block on >2 GiB .cbg must clamp to remaining bytes");

            int clampedAtEof = (int) clamp.invoke(null, blockLen, threeGibSize, threeGibSize);
            assertEquals(0, clampedAtEof,
                    "Offset at EOF must clamp to 0");
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Failed to invoke CbhToScid5Converter.clampBlockReadLen", e);
        }
    }

    private static void assertRoundTripEquivalent(Path srcDbPath, Path scidSi5Path, String label) throws IOException {
        PgnPrinter printer = new PgnPrinter();
        ChessDatabase srcDb = ChessDatabase.openDatabase(srcDbPath.toString());
        Scid5ChessDatabase scidDb = new Scid5ChessDatabase(scidSi5Path.toString());
        try {
            srcDb.scanGames();
            scidDb.scanGames();
            ArrayList<GameInfo> srcIdx = srcDb.getIndex();
            ArrayList<GameInfo> scidIdx = scidDb.getIndex();
            assertEquals(srcIdx.size(), scidIdx.size(), label + " index size match");

            for (int i = 0; i < srcIdx.size(); i++) {
                GameInfo sInfo = srcIdx.get(i);
                GameInfo dInfo = scidIdx.get(i);
                assertEquals(sInfo.getWhite(), dInfo.getWhite(), label + " White[" + i + "]");
                assertEquals(sInfo.getBlack(), dInfo.getBlack(), label + " Black[" + i + "]");
                assertEquals(sInfo.getEvent(), dInfo.getEvent(), label + " Event[" + i + "]");
                assertEquals(sInfo.getSite(), dInfo.getSite(), label + " Site[" + i + "]");
                assertEquals(sInfo.getDate(), dInfo.getDate(), label + " Date[" + i + "]");
                assertEquals(sInfo.getRound(), dInfo.getRound(), label + " Round[" + i + "]");
                assertEquals(sInfo.getResult(), dInfo.getResult(), label + " Result[" + i + "]");
                assertEquals(sInfo.getEco(), dInfo.getEco(), label + " ECO[" + i + "]");
                assertEquals(sInfo.getWhiteElo(), dInfo.getWhiteElo(), label + " WhiteElo[" + i + "]");

                Game gSrc = srcDb.loadGame(sInfo);
                Game gDst = scidDb.loadGame(dInfo);
                assertEquals(gSrc.getHeader("Annotator"), gDst.getHeader("Annotator"), label + " Annotator[" + i + "]");
                assertEquals(gSrc.getHeader("Source"), gDst.getHeader("Source"), label + " Source[" + i + "]");

                String pgnSrc = printer.printGame(gSrc);
                String pgnDst = printer.printGame(gDst);
                assertEquals(pgnSrc, pgnDst, label + " PGN tree equivalence game " + i);
            }
        } finally {
            scidDb.close();
            srcDb.close();
        }
    }

    public static void readOnlyGuiGuardsAndWorkspaceTest() {
        System.out.println("Testing DialogSave, View_Database, and Workspace integration...");
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess_ro_gui_test_");
            Path cbhBase = tempDir.resolve("ws_cbh");
            writeSyntheticCbhDatabase(cbhBase, 32, 26);

            Workspace ws = new Workspace();
            ChessDatabase viaCbh = ws.getOrCreateDatabase(Path.of(cbhBase.toString() + ".cbh"));
            ChessDatabase viaCbg = ws.getOrCreateDatabase(Path.of(cbhBase.toString() + ".cbg"));
            ChessDatabase viaCbp = ws.getOrCreateDatabase(Path.of(cbhBase.toString() + ".cbp"));
            assertTrue(viaCbh == viaCbg && viaCbh == viaCbp,
                    "Workspace must normalize .cbg/.cbp to the canonical .cbh instance");
            assertTrue(!viaCbh.isReadOnly(), "Writable CBH database should report isReadOnly() == false");
            viaCbh.scanGames();

            // 1. DialogSave enablement tests (skipped in headless environments)
            if (!java.awt.GraphicsEnvironment.isHeadless()) {
                DialogSave dlgNoDb = new DialogSave(null, true, false);
                assertButtonEnabled(dlgNoDb, "Save (Replace)", false);
                assertButtonEnabled(dlgNoDb, "Save as New (Append)", true);
                dlgNoDb.dispose();

                DialogSave dlgWritable = new DialogSave(null, true, true);
                assertButtonEnabled(dlgWritable, "Save (Replace)", true);
                assertButtonEnabled(dlgWritable, "Save as New (Append)", true);
                dlgWritable.dispose();

                DialogSave dlgReadOnly = new DialogSave(null, false, false);
                assertButtonEnabled(dlgReadOnly, "Save (Replace)", false);
                assertButtonEnabled(dlgReadOnly, "Save as New (Append)", false);
                dlgReadOnly.dispose();
            }

            // 2. View_Database title + Delete enabled for writable CBH DB
            View_Database viewWritableDb = new View_Database(viaCbh, null);
            assertTrue(!viewWritableDb.getHeaderTitle().endsWith("[Read-Only]"),
                    "Writable CBH View_Database title must not show [Read-Only]: " + viewWritableDb.getHeaderTitle());
            assertButtonEnabled(viewWritableDb, "Delete", true);

            // 3. View_Database read-only guard verified with a read-only ChessDatabase stub
            ChessDatabase roStub = new CbhChessDatabase() {
                @Override
                public boolean isReadOnly() {
                    return true;
                }

                @Override
                public String getFilename() {
                    return viaCbh.getFilename();
                }

                @Override
                public ArrayList<GameInfo> getIndex() {
                    return viaCbh.getIndex();
                }
            };
            View_Database viewRoDb = new View_Database(roStub, null);
            assertTrue(viewRoDb.getHeaderTitle().endsWith("[Read-Only]"),
                    "Read-only View_Database title must show [Read-Only]: " + viewRoDb.getHeaderTitle());
            assertButtonEnabled(viewRoDb, "Delete", false);

            viaCbh.close();
            System.out.println("  readOnlyGuiGuardsAndWorkspaceTest PASSED.");
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            deleteDirRecursive(tempDir);
        }
    }

    public static void cbhWriteOperationsAndRoundTripTest() {
        System.out.println("Testing classic CBH write operations (createNew, append, replace, delete, persistence)...");
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess_cbh_write_");
            Path dbPath = tempDir.resolve("created_classic.cbh");

            // 1. Create via ChessDatabase.createDatabase factory
            ChessDatabase factoryDb = ChessDatabase.createDatabase(dbPath.toString());
            assertTrue(factoryDb instanceof CbhChessDatabase, "Factory must return CbhChessDatabase for .cbh");
            CbhChessDatabase db = (CbhChessDatabase) factoryDb;
            assertTrue(db.isOpen(), "Created CBH DB must be open");
            assertTrue(!db.isReadOnly(), "Created CBH DB must be writable");

            ArrayList<ChessDatabaseEvent> events = new ArrayList<>();
            db.addListener(events::add);

            // 2. Append rich game 0 (7 tags, Elo, ECO, Annotator, Source, castling, EP, promo/underpromo, null move, variations, comments, NAGs, colored squares, arrows)
            Game g0 = buildRichStandardGame(false);
            GameInfo info0 = db.appendGame(g0);
            assertTrue(info0 != null, "appendGame returned null");
            assertEquals(1, db.getIndex().size(), "1 game after first append");
            assertEquals(ChessDatabaseEvent.Type.GAME_APPENDED, events.get(events.size() - 1).getType(), "GAME_APPENDED event");

            // 3. Append custom-setup game 1 (custom FEN, castling, EP, Black to move, fullmove=12)
            Game g1 = buildRichCustomSetupGame();
            GameInfo info1 = db.appendGame(g1);
            assertEquals(2, db.getIndex().size(), "2 games after second append");

            // Verify immediate reload of both games
            verifyRichStandardGame(db.loadGame(info0), false, "CBH immediate load g0");
            verifyRichCustomSetupGame(db.loadGame(info1), "CBH immediate load g1");

            // 4. Replace game 0 with a smaller game (in-place .cbg/.cba reuse branch) preserving UUID
            Game g0Small = buildSmallGame("Small Event", "Vienna", "2026.05.01", "2", "Alpha, One", "Beta, Two", "1/2-1/2");
            db.replaceGame(g0Small, info0);
            assertEquals(ChessDatabaseEvent.Type.GAME_REPLACED, events.get(events.size() - 1).getType(), "GAME_REPLACED event");
            assertEquals("Small Event", db.getIndex().get(0).getEvent(), "In-place replace updated Event in index");
            assertEquals(info0.getId(), db.getIndex().get(0).getId(), "replaceGame must preserve GameInfo UUID");
            Game loadedSmall = db.loadGame(info0);
            assertEquals("Small Event", loadedSmall.getHeader("Event"), "Loaded small Event");
            assertEquals("Vienna", loadedSmall.getHeader("Site"), "Loaded small Site");
            assertEquals("1/2-1/2", loadedSmall.getHeader("Result"), "Loaded small Result");

            // 5. Replace game 0 again with a LARGER game (append .cbg/.cba branch)
            Game g0Large = buildRichStandardGame(false);
            g0Large.setHeader("Event", "Updated Championship");
            g0Large.setHeader("Annotator", "Second Annotator");
            db.replaceGame(g0Large, info0);
            assertEquals(info0.getId(), db.getIndex().get(0).getId(), "Larger replace must preserve UUID");
            Game loadedLarge = db.loadGame(info0);
            assertEquals("Updated Championship", loadedLarge.getHeader("Event"), "Larger replace Event");
            assertEquals("Second Annotator", loadedLarge.getHeader("Annotator"), "Larger replace Annotator");
            verifyRichStandardGame(loadedLarge, false, "CBH after large replace");

            // 6. Delete game 1
            db.deleteGame(info1);
            assertEquals(ChessDatabaseEvent.Type.GAME_DELETED, events.get(events.size() - 1).getType(), "GAME_DELETED event");
            assertEquals(1, db.getIndex().size(), "1 active game after delete");
            db.close();

            // 7. Reopen from disk, re-scan, verify persistence & search
            CbhChessDatabase reopened = new CbhChessDatabase(dbPath.toString());
            try {
                reopened.scanGames();
                assertEquals(1, reopened.getIndex().size(), "Deleted game stays deleted after reopen");
                GameInfo reInfo = reopened.getIndex().get(0);
                assertEquals("Updated Championship", reInfo.getEvent(), "Persisted Event");
                assertEquals("Fischer, Bobby", reInfo.getWhite(), "Persisted White");
                assertEquals("2750", reInfo.getWhiteElo(), "Persisted WhiteElo");
                assertEquals("C50", reInfo.getEco(), "Persisted ECO");
                verifyRichStandardGame(reopened.loadGame(reInfo), false, "CBH reopened g0");

                SearchPattern hp = new SearchPattern();
                hp.setSearchGameData(true);
                hp.setEvent("Updated Championship");
                reopened.search(hp);
                assertEquals(1, reopened.getSearchResults().size(), "Header search hits written CBH game");

                SearchPattern pp = new SearchPattern();
                pp.setSearchGameData(false);
                pp.setSearchPosition(true);
                pp.setSearchTurn(SearchPattern.TURN_ANY);
                pp.setSearchBoard(reopened.loadGame(reInfo).getEndNode().getBoard().makeCopy());
                reopened.search(pp);
                assertEquals(1, reopened.getSearchResults().size(), "Position search hits written CBH game");
            } finally {
                reopened.close();
            }

            // 8. Append/replace/delete on a pre-existing CBH with guiding text (0x03) and deleted (0x81) records
            Path mixedBase = tempDir.resolve("mixed_cbh");
            writeSyntheticCbhDatabase(mixedBase, 32, 26);
            CbhChessDatabase mixedDb = new CbhChessDatabase(mixedBase.toString() + ".cbh");
            try {
                mixedDb.scanGames();
                assertEquals(2, mixedDb.getIndex().size(), "Mixed CBH starts with 2 active games (4 raw records)");
                GameInfo appended = mixedDb.appendGame(buildSmallGame("Extra Event", "Berlin", "2026.06.01", "5", "New, White", "New, Black", "1-0"));
                assertEquals(3, mixedDb.getIndex().size(), "Mixed CBH has 3 active games after append");
                assertEquals(4, ((CbhGameInfo) appended).getRawIndex(), "New rawIndex must follow all 4 raw records");
            } finally {
                mixedDb.close();
            }
            CbhChessDatabase mixedReopened = new CbhChessDatabase(mixedBase.toString() + ".cbh");
            try {
                mixedReopened.scanGames();
                assertEquals(3, mixedReopened.getIndex().size(), "Mixed CBH persists 3 active games");
                assertEquals("Extra Event", mixedReopened.getIndex().get(2).getEvent(), "Appended game persisted at end");
            } finally {
                mixedReopened.close();
            }

            // 9. Verify stale pre-rescan GameInfo resolves to canonical live entries
            verifyStaleBinding(
                    tempDir.resolve("stale_binding.cbh"),
                    tempDir.resolve("stale_import.cbh"),
                    "CBH"
            );

            // 10. Verify mid-batch importGames/deleteGames failure still notifies persisted changes
            verifyPartialBatchNotify(tempDir, DbKind.CBH);

            System.out.println("  cbhWriteOperationsAndRoundTripTest PASSED.");
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            deleteDirRecursive(tempDir);
        }
    }

    public static void twoCbhWriteOperationsAndRoundTripTest() {
        System.out.println("Testing modern 2CBH write operations (createNew, append, replace, delete, persistence)...");
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess_2cbh_write_");
            Path dbPath = tempDir.resolve("created_modern.2cbh");

            // 1. Create via ChessDatabase.createDatabase factory
            ChessDatabase factoryDb = ChessDatabase.createDatabase(dbPath.toString());
            assertTrue(factoryDb instanceof TwoCbhChessDatabase, "Factory must return TwoCbhChessDatabase for .2cbh");
            TwoCbhChessDatabase db = (TwoCbhChessDatabase) factoryDb;
            assertTrue(db.isOpen(), "Created 2CBH DB must be open");
            assertTrue(!db.isReadOnly(), "Created 2CBH DB must be writable");

            ArrayList<ChessDatabaseEvent> events = new ArrayList<>();
            db.addListener(events::add);

            // 2. Append rich game 0 (including UTF-8 comments, root variations, multiple sibling & nested variations)
            Game g0 = buildRichStandardGame(true);
            GameInfo info0 = db.appendGame(g0);
            assertEquals(1, db.getIndex().size(), "1 game after first append");
            assertEquals(ChessDatabaseEvent.Type.GAME_APPENDED, events.get(events.size() - 1).getType(), "GAME_APPENDED event");

            // 3. Append custom-setup game 1 + game 2 without Annotator/Source (testing -1L sentinel)
            Game g1 = buildRichCustomSetupGame();
            GameInfo info1 = db.appendGame(g1);
            Game g2 = buildSmallGame("No Anno Event", "Prague", "2026.07.07", "1", "Solo, One", "Solo, Two", "*");
            GameInfo info2 = db.appendGame(g2);
            assertEquals(3, db.getIndex().size(), "3 games after appends");

            verifyRichStandardGame(db.loadGame(info0), true, "2CBH immediate load g0");
            verifyRichCustomSetupGame(db.loadGame(info1), "2CBH immediate load g1");
            Game loaded2 = db.loadGame(info2);
            assertEquals("", loaded2.getHeader("Annotator"), "Absent annotator must stay empty");
            assertEquals("", loaded2.getHeader("Source"), "Absent source must stay empty");

            // 4. Replace game 0 smaller (in-place) then larger (append) preserving UUID
            Game g0Small = buildSmallGame("Mini 2CBH", "Oslo", "2026.08.01", "4.1", "Carlsen, Magnus", "Nakamura, Hikaru", "1-0");
            db.replaceGame(g0Small, info0);
            assertEquals(ChessDatabaseEvent.Type.GAME_REPLACED, events.get(events.size() - 1).getType(), "GAME_REPLACED");
            assertEquals(info0.getId(), db.getIndex().get(0).getId(), "2CBH replace preserves UUID");
            assertEquals("Mini 2CBH", db.loadGame(info0).getHeader("Event"), "In-place replaced Event");
            assertEquals("4.1", db.loadGame(info0).getHeader("Round"), "In-place replaced Round.Subround");

            Game g0Large = buildRichStandardGame(true);
            g0Large.setHeader("Event", "2CBH Updated Event");
            db.replaceGame(g0Large, info0);
            assertEquals(info0.getId(), db.getIndex().get(0).getId(), "2CBH large replace preserves UUID");
            verifyRichStandardGame(db.loadGame(info0), true, "2CBH after large replace");

            // 5. Delete game 1
            db.deleteGame(info1);
            assertEquals(ChessDatabaseEvent.Type.GAME_DELETED, events.get(events.size() - 1).getType(), "GAME_DELETED");
            assertEquals(2, db.getIndex().size(), "2 active games after delete");
            db.close();

            // 6. Reopen, re-scan, verify persistence & search
            TwoCbhChessDatabase reopened = new TwoCbhChessDatabase(dbPath.toString());
            try {
                reopened.scanGames();
                assertEquals(2, reopened.getIndex().size(), "2 active games persisted in 2CBH");
                assertEquals("2CBH Updated Event", reopened.getIndex().get(0).getEvent(), "Persisted Event");
                verifyRichStandardGame(reopened.loadGame(reopened.getIndex().get(0)), true, "2CBH reopened g0");
                assertEquals("", reopened.loadGame(reopened.getIndex().get(1)).getHeader("Annotator"), "Persisted empty annotator");

                SearchPattern pp = new SearchPattern();
                pp.setSearchGameData(false);
                pp.setSearchPosition(true);
                pp.setSearchTurn(SearchPattern.TURN_ANY);
                pp.setSearchBoard(reopened.loadGame(reopened.getIndex().get(0)).getEndNode().getBoard().makeCopy());
                reopened.search(pp);
                assertEquals(1, reopened.getSearchResults().size(), "Position search hits written 2CBH game");
            } finally {
                reopened.close();
            }

            // 7. Existing 2CBH with Slot 3 empty (Slot 0 annotator fallback) AND truncated last .2lid bucket
            Path legacyTwo = tempDir.resolve("legacy_slot0_fallback");
            writeSyntheticTwoCbhDatabase(legacyTwo, false, true);
            TwoCbhChessDatabase legacyDb = new TwoCbhChessDatabase(legacyTwo.toString() + ".2cbh");
            try {
                legacyDb.scanGames();
                Game extra = buildSmallGame("Followup Cup", "Paris", "2026.09.09", "2", "Delta, Dan", "Epsilon, Eve", "0-1");
                extra.setHeader("Annotator", "Zeta, Zoe");
                extra.setHeader("Source", "New Press");
                legacyDb.appendGame(extra);
            } finally {
                legacyDb.close();
            }
            TwoCbhChessDatabase legacyReopened = new TwoCbhChessDatabase(legacyTwo.toString() + ".2cbh");
            try {
                legacyReopened.scanGames();
                assertEquals(3, legacyReopened.getIndex().size(), "3 active games after appending to legacy 2CBH");
                Game orig0 = legacyReopened.loadGame(legacyReopened.getIndex().get(0));
                assertEquals("Gamma, Greg", orig0.getHeader("Annotator"),
                        "Existing Slot 0 annotator pointer must remain intact after appending new annotated game");
                Game added2 = legacyReopened.loadGame(legacyReopened.getIndex().get(2));
                assertEquals("Zeta, Zoe", added2.getHeader("Annotator"), "New annotator stored cleanly via Slot 0 fallback");
                assertEquals("New Press", added2.getHeader("Source"), "New source persisted after extending truncated bucket");
                assertEquals("Followup Cup", added2.getHeader("Event"), "New event persisted");
                assertEquals("Paris", added2.getHeader("Site"), "New site persisted");
            } finally {
                legacyReopened.close();
            }

            // 8. Verify stale pre-rescan GameInfo resolves to canonical live entries
            verifyStaleBinding(
                    tempDir.resolve("stale_binding.2cbh"),
                    tempDir.resolve("stale_import.2cbh"),
                    "2CBH"
            );

            // 9. Verify real ChessBase offset-12 .2cba blocks never collide with unannotated games
            verifyOffset12TwoCba(tempDir);
            verifyRealTwoCbaProbe(tempDir);

            // 10. Verify mid-batch importGames/deleteGames failure still notifies persisted changes
            verifyPartialBatchNotify(tempDir, DbKind.TWO_CBH);

            // 11. Verify .2cbg capture, en passant, and promotion-capture word indices & round-trip
            verifyTwoCbgCaptureWords(tempDir);

            System.out.println("  twoCbhWriteOperationsAndRoundTripTest PASSED.");
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            deleteDirRecursive(tempDir);
        }
    }

    private static void verifyOffset12TwoCba(Path tempDir) throws IOException {
        final long realOffset12 = TwoCbhChessDatabase.TWO_CBA_MIN_BLOCK_OFFSET;
        final long noAnnoOffset = TwoCbhChessDatabase.TWO_CBA_NO_ANNOTATIONS;
        final int realCbaHeaderSize = (int) TwoCbhChessDatabase.TWO_CBA_MIN_BLOCK_OFFSET;
        final int cbaOffFieldOffset = TwoCbhChessDatabase.TWO_CBH_HEADER_SIZE + 0x10;
        final String g0RootNote = "Game 0 root note at offset 12";
        final String g0MoveNote = "Game 0 offset-12 annotation that must remain intact";
        final String g1ShortNote = "G1 note";

        Path dbPath = tempDir.resolve("offset12_real_layout.2cbh");
        Path cbaPath = tempDir.resolve("offset12_real_layout.2cba");

        // Build a valid 2CBH with annotated Game 0, then relocate its .2cba block to offset 12.
        TwoCbhChessDatabase initDb = new TwoCbhChessDatabase();
        initDb.createNew(dbPath.toString());
        try {
            Game g0 = buildSmallGame("Offset12 Event", "ProbeSite", "2026.12.22", "1",
                    "Zero, White", "Zero, Black", "1-0");
            g0.getRootNode().setComment(g0RootNote);
            GameNode g0Move1 = g0.getRootNode().getVariation(0);
            g0Move1.setComment(g0MoveNote);
            g0Move1.addNag(CONSTANTS.NAG_GOOD_MOVE);
            initDb.appendGame(g0);
        } finally {
            initDb.close();
        }

        byte[] origCba = Files.readAllBytes(cbaPath);
        int blockLen = origCba.length - TwoCbhChessDatabase.TWO_CBA_HEADER_SIZE;
        byte[] realCba = new byte[realCbaHeaderSize + blockLen];
        putI64LE(realCba, 0, realCba.length);
        putI32LE(realCba, 8, realCbaHeaderSize);
        System.arraycopy(origCba, TwoCbhChessDatabase.TWO_CBA_HEADER_SIZE, realCba, realCbaHeaderSize, blockLen);
        Files.write(cbaPath, realCba);

        byte[] cbhBytes = Files.readAllBytes(dbPath);
        putI64LE(cbhBytes, cbaOffFieldOffset, realOffset12);
        Files.write(dbPath, cbhBytes);

        // Open, verify Game 0 at offset 12, append unannotated Game 1, then replace Game 1.
        TwoCbhChessDatabase db = new TwoCbhChessDatabase(dbPath.toString());
        try {
            db.scanGames();
            assertEquals(1, db.getIndex().size(), "Offset-12 DB has 1 initial game");
            TwoCbhGameInfo info0 = (TwoCbhGameInfo) db.getIndex().get(0);
            assertEquals(realOffset12, info0.getCbaOffset(), "Game 0 must point to offset 12");

            Game loaded0 = db.loadGame(info0);
            assertEquals(g0RootNote, loaded0.getRootNode().getComment(), "Game 0 root comment at offset 12");
            assertEquals(g0MoveNote, loaded0.getRootNode().getVariation(0).getComment(),
                    "Game 0 move 1 comment at offset 12");
            assertTrue(loaded0.getRootNode().getVariation(0).getNags().contains(CONSTANTS.NAG_GOOD_MOVE),
                    "Game 0 move 1 NAG at offset 12");

            // Append unannotated Game 1: must NOT steal Game 0's annotations at offset 12.
            Game g1Plain = buildSmallGame("Plain Event", "ProbeSite", "2026.12.22", "2",
                    "One, White", "One, Black", "*");
            TwoCbhGameInfo info1 = (TwoCbhGameInfo) db.appendGame(g1Plain);
            Game loaded1 = db.loadGame(info1);
            assertEquals("", loaded1.getRootNode().getComment(),
                    "Unannotated Game 1 must not steal Game 0 root comment");
            assertEquals("", loaded1.getRootNode().getVariation(0).getComment(),
                    "Unannotated Game 1 must not steal Game 0 move comment");
            assertTrue(loaded1.getRootNode().getVariation(0).getNags().isEmpty(),
                    "Unannotated Game 1 must not steal Game 0 NAGs");
            assertEquals(noAnnoOffset, info1.getCbaOffset(),
                    "Unannotated Game 1 must store NO_ANNOTATIONS offset 0");

            // Replace Game 1 with a shorter annotated game (would overwrite offset 12 in-place under old bug).
            Game g1Annotated = buildSmallGame("Annotated G1", "ProbeSite", "2026.12.22", "2",
                    "One, White", "One, Black", "1/2-1/2");
            g1Annotated.getRootNode().getVariation(0).setComment(g1ShortNote);
            db.replaceGame(g1Annotated, info1);

            Game loaded1After = db.loadGame(info1);
            assertEquals("", loaded1After.getRootNode().getComment(), "Replaced Game 1 root comment");
            assertEquals(g1ShortNote, loaded1After.getRootNode().getVariation(0).getComment(),
                    "Replaced Game 1 move comment");

            Game loaded0After = db.loadGame(info0);
            assertEquals(g0RootNote, loaded0After.getRootNode().getComment(),
                    "Game 0 root comment at offset 12 must survive Game 1 replace");
            assertEquals(g0MoveNote, loaded0After.getRootNode().getVariation(0).getComment(),
                    "Game 0 move comment at offset 12 must survive Game 1 replace");
            assertTrue(loaded0After.getRootNode().getVariation(0).getNags().contains(CONSTANTS.NAG_GOOD_MOVE),
                    "Game 0 NAG at offset 12 must survive Game 1 replace");
        } finally {
            db.close();
        }

        // Reopen from disk, verify persistence, then replace Game 1 back to unannotated.
        TwoCbhChessDatabase reopened = new TwoCbhChessDatabase(dbPath.toString());
        try {
            reopened.scanGames();
            assertEquals(2, reopened.getIndex().size(), "Reopened offset-12 DB has 2 games");
            TwoCbhGameInfo reInfo0 = (TwoCbhGameInfo) reopened.getIndex().get(0);
            TwoCbhGameInfo reInfo1 = (TwoCbhGameInfo) reopened.getIndex().get(1);
            assertEquals(realOffset12, reInfo0.getCbaOffset(), "Persisted Game 0 stays at offset 12");
            assertTrue(reInfo1.getCbaOffset() > realOffset12, "Persisted Game 1 block sits after offset 12");

            Game re0 = reopened.loadGame(reInfo0);
            assertEquals(g0RootNote, re0.getRootNode().getComment(), "Persisted Game 0 root comment");
            assertEquals(g0MoveNote, re0.getRootNode().getVariation(0).getComment(), "Persisted Game 0 move comment");
            Game re1 = reopened.loadGame(reInfo1);
            assertEquals(g1ShortNote, re1.getRootNode().getVariation(0).getComment(), "Persisted Game 1 move comment");

            // Replace Game 1 back to unannotated -> must store 0L and keep Game 0 intact.
            Game g1Cleared = buildSmallGame("Cleared G1", "ProbeSite", "2026.12.22", "2",
                    "One, White", "One, Black", "*");
            reopened.replaceGame(g1Cleared, reInfo1);
            assertEquals(noAnnoOffset, reInfo1.getCbaOffset(), "Replaced unannotated Game 1 uses offset 0");
            assertEquals("", reopened.loadGame(reInfo1).getRootNode().getVariation(0).getComment(),
                    "Cleared Game 1 loads with no comment");
            assertEquals(g0MoveNote, reopened.loadGame(reInfo0).getRootNode().getVariation(0).getComment(),
                    "Game 0 remains intact after clearing Game 1");

            // 2CBH -> 2CBH fast-path import must copy offset-12 Game 0 and keep unannotated Game 1 at offset 0.
            Path importDstPath = tempDir.resolve("offset12_imported.2cbh");
            TwoCbhChessDatabase importDst = new TwoCbhChessDatabase();
            importDst.createNew(importDstPath.toString());
            try {
                importDst.importGames(reopened, reopened.getIndex(), null);
                assertEquals(2, importDst.getIndex().size(), "Imported count");
                TwoCbhGameInfo imp0 = (TwoCbhGameInfo) importDst.getIndex().get(0);
                TwoCbhGameInfo imp1 = (TwoCbhGameInfo) importDst.getIndex().get(1);
                assertEquals(g0MoveNote, importDst.loadGame(imp0).getRootNode().getVariation(0).getComment(),
                        "Imported Game 0 preserves offset-12 annotation");
                assertEquals(noAnnoOffset, imp1.getCbaOffset(), "Imported unannotated Game 1 keeps offset 0");
                assertEquals("", importDst.loadGame(imp1).getRootNode().getVariation(0).getComment(),
                        "Imported unannotated Game 1 has no comment");
            } finally {
                importDst.close();
            }
        } finally {
            reopened.close();
        }

        // Direct 2CBH -> SCID5 conversion must read offset-12 Game 0 and leave offset-0 Game 1 unannotated.
        Path scidPath = tempDir.resolve("offset12_out.si5");
        int converted = CbhToScid5Converter.convert(dbPath, scidPath, null);
        assertEquals(2, converted, "Offset-12 2CBH -> SCID5 converted count");
        assertRoundTripEquivalent(dbPath, scidPath, "Offset-12 2CBH -> SCID5");
    }

    private static void verifyRealTwoCbaProbe(Path tempDir) throws IOException {
        Path probeSrc = Path.of("cbh_probe", "twocbh_cba_probe.2cbh");
        if (!Files.exists(probeSrc)) {
            return;
        }

        final long realOffset12 = TwoCbhChessDatabase.TWO_CBA_MIN_BLOCK_OFFSET;
        final long noAnnoOffset = TwoCbhChessDatabase.TWO_CBA_NO_ANNOTATIONS;
        final String[] exts = {".2cbh", ".2cbg", ".2cba", ".2lid"};
        Path copyDir = tempDir.resolve("real_twocba_probe_copy");
        Files.createDirectories(copyDir);
        for (String ext : exts) {
            Path src = Path.of("cbh_probe", "twocbh_cba_probe" + ext);
            if (Files.exists(src)) {
                Files.copy(src, copyDir.resolve("twocbh_cba_probe" + ext));
            }
        }

        Path copyCbh = copyDir.resolve("twocbh_cba_probe.2cbh");
        TwoCbhChessDatabase db = new TwoCbhChessDatabase(copyCbh.toString());
        try {
            db.scanGames();
            assertEquals(2, db.getIndex().size(), "Real 2CBA probe game count");
            TwoCbhGameInfo info0 = (TwoCbhGameInfo) db.getIndex().get(0);
            assertEquals(realOffset12, info0.getCbaOffset(), "Real probe Game 0 sits at offset 12");
            assertEquals("hello", db.loadGame(info0).getRootNode().getVariation(0).getComment(),
                    "Real probe Game 0 comment");

            Game g2Plain = buildSmallGame("Probe Append", "Probe", "2026.12.22", "3",
                    "Appended, White", "Appended, Black", "*");
            TwoCbhGameInfo info2 = (TwoCbhGameInfo) db.appendGame(g2Plain);
            assertEquals(noAnnoOffset, info2.getCbaOffset(), "Real probe appended unannotated game uses offset 0");
            assertEquals("", db.loadGame(info2).getRootNode().getVariation(0).getComment(),
                    "Real probe appended unannotated game must not steal offset-12 comment");

            Game g2Short = buildSmallGame("Probe Replace", "Probe", "2026.12.22", "3",
                    "Appended, White", "Appended, Black", "*");
            g2Short.getRootNode().getVariation(0).setComment("hi");
            db.replaceGame(g2Short, info2);

            assertEquals("hi", db.loadGame(info2).getRootNode().getVariation(0).getComment(),
                    "Real probe replaced Game 2 comment");
            assertEquals("hello", db.loadGame(info0).getRootNode().getVariation(0).getComment(),
                    "Real probe Game 0 comment at offset 12 must remain intact");
        } finally {
            db.close();
        }

        TwoCbhChessDatabase reopened = new TwoCbhChessDatabase(copyCbh.toString());
        try {
            reopened.scanGames();
            assertEquals(3, reopened.getIndex().size(), "Reopened real probe has 3 games");
            assertEquals("hello", reopened.loadGame(reopened.getIndex().get(0)).getRootNode().getVariation(0).getComment(),
                    "Reopened real probe Game 0 comment at offset 12 intact");
            assertEquals("hi", reopened.loadGame(reopened.getIndex().get(2)).getRootNode().getVariation(0).getComment(),
                    "Reopened real probe Game 2 comment intact");
        } finally {
            reopened.close();
        }
    }

    private static void verifyStaleBinding(Path dbPath, Path importDstPath, String label) throws IOException {
        final String updatedEvent0 = label + " Event 0 Updated";
        final String updatedEvent1 = label + " Event 1 Updated";
        final String updatedEvent2 = label + " Event 2 Updated";
        final String updatedResult0 = "0-1";

        ChessDatabase db = ChessDatabase.createDatabase(dbPath.toString());
        try {
            ArrayList<ChessDatabaseEvent> events = new ArrayList<>();
            db.addListener(events::add);

            db.appendGame(buildSmallGame("Event 0", "AlphaSite", "2026.01.01", "1", "Alpha, A", "Beta, B", "1-0"));
            db.appendGame(buildSmallGame("Event 1", "GammaSite", "2026.01.02", "2", "Gamma, G", "Delta, D", "0-1"));
            db.appendGame(buildSmallGame("Event 2", "EpsSite", "2026.01.03", "3", "Epsilon, E", "Zeta, Z", "1/2-1/2"));

            // Hold pre-rescan handles before scanGames() allocates fresh index entries.
            GameInfo oldInfo0 = db.getIndex().get(0);
            GameInfo oldInfo1 = db.getIndex().get(1);
            GameInfo oldInfo2 = db.getIndex().get(2);
            long oldOffset0 = extractCbgOffset(oldInfo0);

            db.scanGames();
            GameInfo liveBeforeReplace = db.getIndex().get(0);
            assertTrue(liveBeforeReplace != oldInfo0, label + " scanGames must allocate new GameInfo");
            assertEquals(oldInfo0.getId(), liveBeforeReplace.getId(), label + " scanGames preserves UUID");

            // Replace Game 0 with a larger game via stale handle so cbgOffset shifts.
            Game updated0 = buildRichStandardGame("2CBH".equals(label));
            updated0.setHeader("Event", updatedEvent0);
            updated0.setHeader("Result", updatedResult0);
            updated0.setResult(CONSTANTS.RES_BLACK_WINS);
            db.replaceGame(updated0, oldInfo0);

            GameInfo liveAfterReplace = db.getIndex().get(0);
            assertEquals(updatedEvent0, liveAfterReplace.getEvent(), label + " live index Event updated via stale replace");
            assertEquals(updatedResult0, liveAfterReplace.getResult(), label + " live index Result updated via stale replace");
            assertTrue(extractCbgOffset(liveAfterReplace) != oldOffset0,
                    label + " live index cbgOffset updated after larger replace");

            ChessDatabaseEvent replaceEvent = events.get(events.size() - 1);
            assertEquals(ChessDatabaseEvent.Type.GAME_REPLACED, replaceEvent.getType(), label + " GAME_REPLACED");
            assertTrue(replaceEvent.getAffectedGames().get(0) == liveAfterReplace,
                    label + " GAME_REPLACED must publish canonical live entry");

            // Verify loadGame() returns updated game for both live and stale handles.
            Game loadedLive0 = db.loadGame(liveAfterReplace);
            Game loadedStale0 = db.loadGame(oldInfo0);
            assertEquals(updatedEvent0, loadedLive0.getHeader("Event"), label + " loadGame(live) Event");
            assertEquals(updatedEvent0, loadedStale0.getHeader("Event"), label + " loadGame(stale) Event");
            assertTrue(loadedStale0.getEndNode().getSan().contains("=N"),
                    label + " loadGame(stale) must decode updated moves");

            // Verify forEachGame() passes canonical live GameInfo and updated Game.
            ArrayList<GameInfo> visitedInfos = new ArrayList<>();
            ArrayList<String> visitedEvents = new ArrayList<>();
            db.forEachGame(List.of(oldInfo0), (visitedInfo, visitedGame) -> {
                visitedInfos.add(visitedInfo);
                visitedEvents.add(visitedInfo.getEvent() + "|" + visitedGame.getHeader("Event"));
            }, null);
            assertEquals(1, visitedInfos.size(), label + " forEachGame visited count");
            assertTrue(visitedInfos.get(0) == liveAfterReplace,
                    label + " forEachGame must pass canonical live GameInfo");
            assertEquals(updatedEvent0 + "|" + updatedEvent0, visitedEvents.get(0),
                    label + " forEachGame resolved stale handle");

            // Verify same-format importGames() resolves stale source handles to live entries.
            ChessDatabase importDst = ChessDatabase.createDatabase(importDstPath.toString());
            try {
                importDst.importGames(db, List.of(oldInfo0), null);
                assertEquals(1, importDst.getIndex().size(), label + " stale import count");
                assertEquals(updatedEvent0, importDst.getIndex().get(0).getEvent(),
                        label + " stale import copies updated Event");
                assertTrue(importDst.loadGame(importDst.getIndex().get(0)).getEndNode().getSan().contains("=N"),
                        label + " stale import copies updated moves");
            } finally {
                importDst.close();
            }

            // Update Game 1 via live entry, then delete via stale handle; event must reference live entry.
            Game updated1 = buildSmallGame(updatedEvent1, "GammaSite", "2026.02.02", "2", "Gamma, G", "Delta, D", "1-0");
            db.replaceGame(updated1, db.getIndex().get(1));
            GameInfo liveBeforeDelete1 = db.getIndex().get(1);
            db.deleteGame(oldInfo1);
            assertEquals(2, db.getIndex().size(), label + " active games after stale deleteGame");

            ChessDatabaseEvent delEvent1 = events.get(events.size() - 1);
            assertEquals(ChessDatabaseEvent.Type.GAME_DELETED, delEvent1.getType(), label + " GAME_DELETED");
            assertTrue(delEvent1.getAffectedGames().get(0) == liveBeforeDelete1,
                    label + " deleteGame must publish canonical live entry");
            assertEquals(updatedEvent1, delEvent1.getAffectedGames().get(0).getEvent(),
                    label + " deleteGame event preserves updated live Event");

            // Deleted game cannot be loaded via stale handle.
            boolean deletedLoadThrew = false;
            try {
                db.loadGame(oldInfo1);
            } catch (IOException expected) {
                deletedLoadThrew = true;
            }
            assertTrue(deletedLoadThrew, label + " loadGame on deleted stale handle must throw IOException");

            // Update Game 2 (now at index 1 with rawIndex 2 -> sparse lookup), then delete via stale deleteGames().
            Game updated2 = buildSmallGame(updatedEvent2, "EpsSite", "2026.03.03", "3", "Epsilon, E", "Zeta, Z", "1-0");
            db.replaceGame(updated2, db.getIndex().get(1));
            assertEquals(updatedEvent2, db.loadGame(oldInfo2).getHeader("Event"),
                    label + " sparse lookup resolves stale handle after prior deletion");
            GameInfo liveBeforeDelete2 = db.getIndex().get(1);
            db.deleteGames(List.of(oldInfo2), null);
            assertEquals(1, db.getIndex().size(), label + " active games after stale deleteGames");

            ChessDatabaseEvent delEvent2 = events.get(events.size() - 1);
            assertEquals(ChessDatabaseEvent.Type.GAME_DELETED, delEvent2.getType(), label + " batch GAME_DELETED");
            assertTrue(delEvent2.getAffectedGames().get(0) == liveBeforeDelete2,
                    label + " deleteGames must publish canonical live entry");
        } finally {
            db.close();
        }

        // Reopen from disk to confirm all stale-handle mutations persisted cleanly.
        ChessDatabase reopened = ChessDatabase.openDatabase(dbPath.toString());
        try {
            reopened.scanGames();
            assertEquals(1, reopened.getIndex().size(), label + " reopened active count");
            assertEquals(updatedEvent0, reopened.getIndex().get(0).getEvent(), label + " reopened Event");
            assertTrue(reopened.loadGame(reopened.getIndex().get(0)).getEndNode().getSan().contains("=N"),
                    label + " reopened moves persisted");
        } finally {
            reopened.close();
        }
    }

    private static long extractCbgOffset(GameInfo info) {
        if (info instanceof CbhGameInfo cgi) {
            return cgi.getCbgOffset();
        }
        if (info instanceof TwoCbhGameInfo tgi) {
            return tgi.getCbgOffset();
        }
        throw new IllegalArgumentException("Unexpected GameInfo type: " + info);
    }

    public static void cbhAndTwoCbhCrossFormatImportTest() {
        System.out.println("Testing cross-format importGames across PGN, SCID5, CBH, and 2CBH...");
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess_cbh_import_");
            PgnPrinter printer = new PgnPrinter();

            // Build source PGN with 2 games (standard + custom FEN + variations + comments + NAGs)
            Path srcPgnPath = tempDir.resolve("src.pgn");
            PgnChessDatabase srcPgn = new PgnChessDatabase();
            srcPgn.createNew(srcPgnPath.toString());
            srcPgn.appendGame(buildRichStandardGame(false));
            srcPgn.appendGame(buildRichCustomSetupGame());

            // 1. PGN -> CBH
            CbhChessDatabase cbh1 = (CbhChessDatabase) ChessDatabase.createDatabase(tempDir.resolve("db1.cbh").toString());
            cbh1.importGames(srcPgn, srcPgn.getIndex(), null);
            assertEquals(2, cbh1.getIndex().size(), "PGN -> CBH count");

            // 2. CBH -> CBH (fast path raw block copy)
            CbhChessDatabase cbh2 = (CbhChessDatabase) ChessDatabase.createDatabase(tempDir.resolve("db2.cbh").toString());
            cbh2.importGames(cbh1, cbh1.getIndex(), null);
            assertEquals(2, cbh2.getIndex().size(), "CBH -> CBH count");

            // 3. CBH -> 2CBH
            TwoCbhChessDatabase two1 = (TwoCbhChessDatabase) ChessDatabase.createDatabase(tempDir.resolve("db1.2cbh").toString());
            two1.importGames(cbh2, cbh2.getIndex(), null);
            assertEquals(2, two1.getIndex().size(), "CBH -> 2CBH count");

            // 4. 2CBH -> 2CBH (fast path raw block copy)
            TwoCbhChessDatabase two2 = (TwoCbhChessDatabase) ChessDatabase.createDatabase(tempDir.resolve("db2.2cbh").toString());
            two2.importGames(two1, two1.getIndex(), null);
            assertEquals(2, two2.getIndex().size(), "2CBH -> 2CBH count");

            // 5. 2CBH -> SCID5 -> CBH
            Scid5ChessDatabase scid = (Scid5ChessDatabase) ChessDatabase.createDatabase(tempDir.resolve("mid.si5").toString());
            scid.importGames(two2, two2.getIndex(), null);
            assertEquals(2, scid.getIndex().size(), "2CBH -> SCID5 count");

            CbhChessDatabase cbhFromScid = (CbhChessDatabase) ChessDatabase.createDatabase(tempDir.resolve("from_scid.cbh").toString());
            cbhFromScid.importGames(scid, scid.getIndex(), null);
            assertEquals(2, cbhFromScid.getIndex().size(), "SCID5 -> CBH count");

            // 6. Verify full PGN tree equivalence after reopen on CBH2, 2CBH2, and CBH-from-SCID
            srcPgn.close();
            cbh1.close();
            cbh2.close();
            two1.close();
            two2.close();
            scid.close();
            cbhFromScid.close();

            PgnChessDatabase srcCheck = new PgnChessDatabase(srcPgnPath.toString());
            srcCheck.scanGames();
            CbhChessDatabase cbhCheck = new CbhChessDatabase(tempDir.resolve("db2.cbh").toString());
            cbhCheck.scanGames();
            TwoCbhChessDatabase twoCheck = new TwoCbhChessDatabase(tempDir.resolve("db2.2cbh").toString());
            twoCheck.scanGames();
            CbhChessDatabase scidRoundCheck = new CbhChessDatabase(tempDir.resolve("from_scid.cbh").toString());
            scidRoundCheck.scanGames();
            try {
                for (int i = 0; i < 2; i++) {
                    String expectedPgn = printer.printGame(srcCheck.loadGame(srcCheck.getIndex().get(i)));
                    String cbhPgn = printer.printGame(cbhCheck.loadGame(cbhCheck.getIndex().get(i)));
                    String twoPgn = printer.printGame(twoCheck.loadGame(twoCheck.getIndex().get(i)));
                    String scidCbhPgn = printer.printGame(scidRoundCheck.loadGame(scidRoundCheck.getIndex().get(i)));
                    assertEquals(expectedPgn, cbhPgn, "PGN -> CBH -> CBH equivalence game " + i);
                    assertEquals(expectedPgn, twoPgn, "CBH -> 2CBH -> 2CBH equivalence game " + i);
                    assertEquals(expectedPgn, scidCbhPgn, "2CBH -> SCID5 -> CBH equivalence game " + i);
                }
            } finally {
                srcCheck.close();
                cbhCheck.close();
                twoCheck.close();
                scidRoundCheck.close();
            }

            System.out.println("  cbhAndTwoCbhCrossFormatImportTest PASSED.");
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            deleteDirRecursive(tempDir);
        }
    }

    public static void cbhAndTwoCbhWorkspaceSessionSyncTest() {
        System.out.println("Testing Workspace multi-session sync (clean reload / dirty stale) for CBH and 2CBH...");
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess_cbh_ws_sync_");
            verifyWorkspaceSyncForFormat(tempDir.resolve("sync_test.cbh"));
            verifyWorkspaceSyncForFormat(tempDir.resolve("sync_test.2cbh"));
            System.out.println("  cbhAndTwoCbhWorkspaceSessionSyncTest PASSED.");
        } catch (Exception e) {
            throw new RuntimeException(e);
        } finally {
            deleteDirRecursive(tempDir);
        }
    }

    private static void verifyWorkspaceSyncForFormat(Path dbPath) throws Exception {
        Workspace ws = new Workspace();
        ChessDatabase db = ws.getOrCreateDatabase(dbPath);
        Game initial = buildSmallGame("Sync Event V1", "Munich", "2026.01.01", "1", "White, A", "Black, B", "1-0");
        GameInfo info = db.appendGame(initial);

        GameSession cleanSession = ws.createSession(db.loadGame(info));
        cleanSession.setPgnSourceReference(new PgnSourceReference(db.getPath(), info.getId(), db.getRevision()));
        cleanSession.markClean();

        GameSession dirtySession = ws.createSession(db.loadGame(info));
        dirtySession.setPgnSourceReference(new PgnSourceReference(db.getPath(), info.getId(), db.getRevision()));
        dirtySession.markDirty();

        // Replace game -> clean session reloads automatically, dirty session becomes stale
        Game updated = buildSmallGame("Sync Event V2", "Munich", "2026.01.02", "2", "White, A", "Black, B", "0-1");
        db.replaceGame(updated, info);
        flushEdt();

        assertEquals("Sync Event V2", cleanSession.getGame().getHeader("Event"),
                "Clean session must auto-reload updated game for " + dbPath.getFileName());
        assertTrue(!cleanSession.isStale(), "Clean session should not be stale after reload");
        assertTrue(dirtySession.isStale(), "Dirty session must be marked stale on replaceGame");
        assertEquals("Sync Event V1", dirtySession.getGame().getHeader("Event"),
                "Dirty session must keep local edits");

        // Delete game -> clean session becomes stale
        db.deleteGame(info);
        flushEdt();
        assertTrue(cleanSession.isStale(), "Session must be marked stale when game is deleted");

        db.close();
    }

    private static void flushEdt() throws Exception {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeAndWait(() -> {
            });
        }
    }

    private static Game buildSmallGame(
            String event, String site, String date, String round, String white, String black, String result) {
        Game g = new Game();
        g.setHeader("Event", event);
        g.setHeader("Site", site);
        g.setHeader("Date", date);
        g.setHeader("Round", round);
        g.setHeader("White", white);
        g.setHeader("Black", black);
        g.setHeader("Result", result);
        g.setResult(CbCommon.decodeResultConstant(CbCommon.encodeResult(result, CONSTANTS.RES_UNDEF)));
        g.getRootNode().setBoard(new Board(true));
        g.applyMove(new Move("e2e4"));
        g.applyMove(new Move("e7e5"));
        return g;
    }

    private static Game buildRichStandardGame(boolean includeUtf8AndExtraVars) {
        Game g = new Game();
        g.setHeader("Event", "Grand Tournament");
        g.setHeader("Site", "Zurich");
        g.setHeader("Date", "2025.03.14");
        g.setHeader("Round", "3.2");
        g.setHeader("White", "Fischer, Bobby");
        g.setHeader("Black", "Spassky, Boris");
        g.setHeader("Result", "1-0");
        g.setHeader("ECO", "C50");
        g.setHeader("WhiteElo", "2750");
        g.setHeader("BlackElo", "2690");
        g.setHeader("Annotator", "GM Annotator");
        g.setHeader("Source", "Chess Press");
        g.setResult(CONSTANTS.RES_WHITE_WINS);

        Board start = new Board(true);
        g.getRootNode().setBoard(start);
        if (includeUtf8AndExtraVars) {
            g.getRootNode().setComment("Root UTF-8: café π ♞");
        } else {
            g.getRootNode().setComment("Opening note");
        }

        // Mainline: 1. e4 e5 2. Nf3 Nc6 3. Bc4 Bc5 4. O-O Nf6 5. d4 exd4 6. e5 d5 7. exf6 dxc4 8. fxg7 Rg8
        //           9. -- (null move) 9... Bf5 10. g8=Q+ (promo Q) ...
        // Plus sideline at 1... e5 -> (1... c5 2. Nf3 d6) and nested sideline
        g.applyMove(new Move("e2e4"));
        GameNode n1 = g.getCurrentNode();
        n1.setComment(includeUtf8AndExtraVars ? "Best by test — naïve" : "Best by test");
        n1.addNag(CONSTANTS.NAG_GOOD_MOVE);       // $1
        n1.addNag(CONSTANTS.NAG_DRAWISH_POSITION); // $10 -> 0x0B -> $10
        ColoredField cf = new ColoredField();
        cf.x = 4;
        cf.y = 3; // e4
        n1.addOrRemoveColoredField(cf);
        Arrow arrow = new Arrow();
        arrow.xFrom = 4;
        arrow.yFrom = 1;
        arrow.xTo = 4;
        arrow.yTo = 3;
        n1.addOrRemoveArrow(arrow);

        if (includeUtf8AndExtraVars) {
            // Root sideline: 1. d4 d5
            g.setCurrent(g.getRootNode());
            g.applyMove(new Move("d2d4"));
            g.getCurrentNode().setComment("Queen pawn alt");
            g.applyMove(new Move("d7d5"));
            g.setCurrent(n1);
        }

        // Mainline 1... e5
        g.applyMove(new Move("e7e5"));
        GameNode n1b = g.getCurrentNode();
        g.applyMove(new Move("g1f3"));
        GameNode n2w = g.getCurrentNode();
        n2w.addNag(CONSTANTS.NAG_FORCED_MOVE); // $7 -> 8 -> $7
        g.applyMove(new Move("b8c6"));
        g.applyMove(new Move("f1c4"));
        g.applyMove(new Move("f8c5"));
        g.applyMove(new Move("e1g1")); // O-O
        g.applyMove(new Move("g8f6"));
        g.applyMove(new Move("d2d4"));
        g.applyMove(new Move("e5d4"));
        g.applyMove(new Move("e4e5"));
        g.applyMove(new Move("d7d5"));
        g.applyMove(new Move("e5f6"));
        g.applyMove(new Move("d5c4"));
        g.applyMove(new Move("f6g7"));
        g.applyMove(new Move("h8g8"));
        g.applyMove(new Move()); // Null move --
        g.applyMove(new Move("c8f5"));
        g.applyMove(new Move("g7g8q")); // Promotion to Queen!
        g.getCurrentNode().setComment("Queen promotion");
        g.applyMove(new Move("e8d7"));
        g.applyMove(new Move("c2c3"));
        g.applyMove(new Move("d4c3"));
        g.applyMove(new Move("b1a3"));
        g.applyMove(new Move("c3b2"));
        g.applyMove(new Move("c1b2"));
        g.applyMove(new Move("c4c3"));
        g.applyMove(new Move("b2c1"));
        g.applyMove(new Move("c3c2"));
        g.applyMove(new Move("f1e1"));
        g.applyMove(new Move("c2c1n")); // Underpromotion to Knight!
        g.getCurrentNode().setComment("Knight underpromotion");

        // Sideline 1: 1... c5 2. Nf3 d6 (comment on first move, NOT colliding with 1... e5)
        g.setCurrent(n1);
        g.applyMove(new Move("c7c5"));
        g.getCurrentNode().setComment("Sicilian defense");
        g.applyMove(new Move("g1f3"));
        g.applyMove(new Move("d7d6"));

        if (includeUtf8AndExtraVars) {
            // Second sibling sideline at 1. e4: 1... e6 2. d4
            g.setCurrent(n1);
            g.applyMove(new Move("e7e6"));
            g.getCurrentNode().setComment("French defense");
            g.applyMove(new Move("d2d4"));
            // Nested sideline at 2. d4: 2. Nf3
            g.setCurrent(n1.getVariation(2));
            g.applyMove(new Move("g1f3"));
            g.getCurrentNode().setComment("Nested French sideline");
        }

        g.setCurrent(g.getRootNode());
        return g;
    }

    private static Game buildRichCustomSetupGame() {
        // Custom FEN with Black to move, castling WQ + BK, en passant target e3, fullmove 12
        String fen = "r3k2r/8/8/8/4Pp2/8/8/R3K2R b KQkq e3 0 12";
        Game g = new Game();
        g.setHeader("Event", "Endgame Study");
        g.setHeader("Site", "London");
        g.setHeader("Date", "2024.??.??");
        g.setHeader("Round", "1");
        g.setHeader("White", "StudyAuthor");
        g.setHeader("Black", "Opponent, Test");
        g.setHeader("Result", "0-1");
        g.setHeader("SetUp", "1");
        g.setResult(CONSTANTS.RES_BLACK_WINS);

        Board b = new Board(fen);
        g.getRootNode().setBoard(b);
        g.getRootNode().setComment("Custom setup root");
        g.applyMove(new Move("f4e3")); // En passant capture!
        g.applyMove(new Move("e1c1")); // White O-O-O!
        g.applyMove(new Move("e8g8")); // Black O-O!
        g.getCurrentNode().setComment("Both sides castled");
        g.setCurrent(g.getRootNode());
        return g;
    }

    private static void verifyRichStandardGame(Game loaded, boolean includeUtf8AndExtraVars, String label) {
        assertEquals("Fischer, Bobby", loaded.getHeader("White"), label + " White");
        assertEquals("Spassky, Boris", loaded.getHeader("Black"), label + " Black");
        assertEquals("Zurich", loaded.getHeader("Site"), label + " Site");
        assertEquals("2025.03.14", loaded.getHeader("Date"), label + " Date");
        assertEquals("3.2", loaded.getHeader("Round"), label + " Round");
        assertEquals("1-0", loaded.getHeader("Result"), label + " Result");
        assertEquals("C50", loaded.getHeader("ECO"), label + " ECO");
        assertEquals("2750", loaded.getHeader("WhiteElo"), label + " WhiteElo");
        assertEquals("2690", loaded.getHeader("BlackElo"), label + " BlackElo");
        assertEquals("Chess Press", loaded.getHeader("Source"), label + " Source");

        GameNode root = loaded.getRootNode();
        if (includeUtf8AndExtraVars) {
            assertEquals("Root UTF-8: café π ♞", root.getComment(), label + " root UTF-8 comment");
            assertEquals(2, root.getVariations().size(), label + " root has mainline + sideline");
            assertEquals("d4", root.getVariation(1).getSan(), label + " root sideline 1.d4");
            assertEquals("Queen pawn alt", root.getVariation(1).getComment(), label + " root sideline comment");
        } else {
            assertEquals("Opening note", root.getComment(), label + " root comment");
        }

        GameNode n1 = root.getVariation(0);
        assertEquals("e4", n1.getSan(), label + " 1.e4");
        assertEquals(includeUtf8AndExtraVars ? "Best by test — naïve" : "Best by test", n1.getComment(), label + " 1.e4 comment");
        assertTrue(n1.getNags().contains(CONSTANTS.NAG_GOOD_MOVE), label + " 1.e4 NAG $1");
        assertTrue(n1.getNags().contains(CONSTANTS.NAG_DRAWISH_POSITION), label + " 1.e4 NAG $10");
        assertEquals(1, n1.getColoredFields().size(), label + " 1.e4 colored square");
        assertEquals(4, n1.getColoredFields().get(0).x, label + " colored square x");
        assertEquals(3, n1.getColoredFields().get(0).y, label + " colored square y");
        assertEquals(1, n1.getArrows().size(), label + " 1.e4 arrow");

        assertEquals("e5", n1.getVariation(0).getSan(), label + " mainline 1...e5");
        assertEquals("c5", n1.getVariation(1).getSan(), label + " sideline 1...c5");
        assertEquals("Sicilian defense", n1.getVariation(1).getComment(), label + " sideline comment");
        if (includeUtf8AndExtraVars) {
            assertEquals(3, n1.getVariations().size(), label + " 3 variations after 1.e4");
            GameNode french = n1.getVariation(2);
            assertEquals("e6", french.getSan(), label + " 2nd sideline 1...e6");
            assertEquals("French defense", french.getComment(), label + " French comment");
            assertEquals(2, french.getVariations().size(), label + " nested variation under French");
            assertEquals("Nested French sideline", french.getVariation(1).getComment(), label + " nested comment");
        }

        GameNode n2w = n1.getVariation(0).getVariation(0);
        assertTrue(n2w.getNags().contains(CONSTANTS.NAG_FORCED_MOVE), label + " 2.Nf3 NAG $7");

        GameNode end = loaded.getEndNode();
        assertEquals("Knight underpromotion", end.getComment(), label + " end underpromotion comment");
        assertTrue(end.getSan().contains("=N"), label + " end move is underpromotion to N: " + end.getSan());
    }

    private static void verifyRichCustomSetupGame(Game loaded, String label) {
        assertEquals("Endgame Study", loaded.getHeader("Event"), label + " Event");
        assertEquals("London", loaded.getHeader("Site"), label + " Site");
        assertEquals("2024.??.??", loaded.getHeader("Date"), label + " partial Date");
        assertEquals("StudyAuthor", loaded.getHeader("White"), label + " single-word White");
        assertEquals("Opponent, Test", loaded.getHeader("Black"), label + " comma Black");
        assertEquals("0-1", loaded.getHeader("Result"), label + " Result");

        GameNode root = loaded.getRootNode();
        assertEquals("Custom setup root", root.getComment(), label + " root comment");
        String fen = root.getBoard().fen();
        assertTrue(fen.contains(" b KQkq e3 0 12"), label + " custom FEN state preserved: " + fen);

        GameNode m1 = root.getVariation(0);
        assertEquals("fxe3", m1.getSan(), label + " EP capture from custom FEN");
        GameNode m2 = m1.getVariation(0);
        assertEquals("O-O-O", m2.getSan(), label + " White O-O-O");
        GameNode m3 = m2.getVariation(0);
        assertEquals("O-O", m3.getSan(), label + " Black O-O");
        assertEquals("Both sides castled", m3.getComment(), label + " final comment");
    }

    // -------------------------------------------------------------------------
    // Synthetic Classic CBH Builder
    // -------------------------------------------------------------------------

    private static void writeSyntheticCbhDatabase(Path base, int entityHdrSize, int cbaHdrSize) throws IOException {
        // Players (.cbp, recSize=67)
        // [0]: Fischer, Bobby
        // [1]: Spassky, Boris  (with a -999 deleted entry at [2] to test deleted guard)
        byte[] cbp = buildCbhEntityFile(entityHdrSize, 67, 3, (buf, off, idx) -> {
            if (idx == 0) {
                putWin1252Fixed(buf, off + 9, 30, "Fischer");
                putWin1252Fixed(buf, off + 39, 20, "Bobby");
            } else if (idx == 1) {
                putWin1252Fixed(buf, off + 9, 30, "Spassky");
                putWin1252Fixed(buf, off + 39, 20, "Boris");
            } else {
                putI32LE(buf, off, -999);
                putWin1252Fixed(buf, off + 9, 30, "Deleted Player");
            }
        });
        Files.write(Path.of(base.toString() + ".cbp"), cbp);

        // Tournaments (.cbt, recSize=99)
        byte[] cbt = buildCbhEntityFile(entityHdrSize, 99, 1, (buf, off, idx) -> {
            putWin1252Fixed(buf, off + 9, 40, "Winter Cup");
            putWin1252Fixed(buf, off + 49, 30, "Zurich");
        });
        Files.write(Path.of(base.toString() + ".cbt"), cbt);

        // Annotators (.cbc, recSize=62)
        byte[] cbc = buildCbhEntityFile(entityHdrSize, 62, 1, (buf, off, idx) ->
                putWin1252Fixed(buf, off + 9, 45, "Test Annotator"));
        Files.write(Path.of(base.toString() + ".cbc"), cbc);

        // Sources (.cbs, recSize=68)
        byte[] cbs = buildCbhEntityFile(entityHdrSize, 68, 1, (buf, off, idx) ->
                putWin1252Fixed(buf, off + 9, 25, "Test Source"));
        Files.write(Path.of(base.toString() + ".cbs"), cbs);

        // Encode CBG game 0:
        // 1. e4 d5 2. exd5 (2...Nc6 [Side comment]) 2... e5 3. dxe6(EP) a5 4. e7 h5 5. e8=Q (0x29) b1=N+ (0x29)
        int[] encGame0 = buildCbgStandardGame0();
        // Encode CBG game 1 (Custom setup: K e1, R a1, P h5, k e8; wtm; WQ castle; 1. h6):
        byte[] g1Body = buildCbgCustomGame1();

        ByteArrayOutputStream cbgOut = new ByteArrayOutputStream();
        byte[] cbgHdr = new byte[26];
        putU16BE(cbgHdr, 0, 26);
        cbgOut.writeBytes(cbgHdr);

        long g0CbgOffset = cbgOut.size();
        for (int b : encGame0) {
            cbgOut.write(b);
        }
        long guidingCbgOffset = cbgOut.size();
        // Guiding text unencoded HTML block (0x80000000 | len)
        byte[] html = "<html>Guiding article</html>".getBytes(StandardCharsets.UTF_8);
        byte[] guidingBlock = new byte[4 + html.length];
        putI32BE(guidingBlock, 0, 0x80000000 | guidingBlock.length);
        System.arraycopy(html, 0, guidingBlock, 4, html.length);
        cbgOut.writeBytes(guidingBlock);

        long g1CbgOffset = cbgOut.size();
        cbgOut.writeBytes(g1Body);
        Files.write(Path.of(base.toString() + ".cbg"), cbgOut.toByteArray());

        // Encode CBA annotations for game 0:
        // Test pre-POP vs post-POP sequence alignment + multi-lang + figurines + 0x03/0x04/0x05!
        ByteArrayOutputStream cbaOut = new ByteArrayOutputStream();
        byte[] cbaHdr = new byte[cbaHdrSize];
        putU16BE(cbaHdr, 0, cbaHdrSize);
        cbaOut.writeBytes(cbaHdr);

        long g0CbaOffset = cbaOut.size();
        ByteArrayOutputStream g0Chunks = new ByteArrayOutputStream();
        // Root mvIdx=0xFFFFFF: German (0x35) + Universal (0x00) -> Universal wins!
        writeCbaTextChunk(g0Chunks, 0xFFFFFF, 0x02, 0x35, "Vorbereitung".getBytes(CbCommon.WIN1252));
        writeCbaTextChunk(g0Chunks, 0xFFFFFF, 0x02, 0x00, "Opening prep!".getBytes(CbCommon.WIN1252));
        // Move 1 (1.e4, 0-based mvIdx=0): French + Universal + English (0x2A) with figurine 0xA3 -> "Q", NAG $1 + $10 (0x0B), square e4, arrow e2->e4
        writeCbaTextChunk(g0Chunks, 0, 0x02, 0x31, "Fort".getBytes(CbCommon.WIN1252));
        writeCbaTextChunk(g0Chunks, 0, 0x02, 0x00, "Strong".getBytes(CbCommon.WIN1252));
        writeCbaTextChunk(g0Chunks, 0, 0x02, 0x2A,
                new byte[]{'S', 'h', 'a', 'r', 'p', ' ', '1', '.', (byte) 0xA3, 'f', '7'});
        writeCbaNagChunk(g0Chunks, 0, new byte[]{1, 0x0B});
        writeCbaSquareChunk(g0Chunks, 0, 2, 4, 3); // e4: sq0 = 4*8 + 3 = 35 -> sq1 = 36
        writeCbaArrowChunk(g0Chunks, 0, 2, 4, 1, 4, 3); // e2 -> e4
        // Sideline move 4 (2...Nc6, 0-based mvIdx=3)
        writeCbaTextChunk(g0Chunks, 3, 0x02, 0x00, "Side comment".getBytes(CbCommon.WIN1252));
        // Mainline 3.dxe6 (EP, move 7 -> 0-based mvIdx=6)
        writeCbaTextChunk(g0Chunks, 6, 0x02, 0x2A, "En passant!".getBytes(CbCommon.WIN1252));

        byte[] chunkBytes = g0Chunks.toByteArray();
        byte[] cbaBlockHdr = new byte[14];
        putI32BE(cbaBlockHdr, 10, 14 + chunkBytes.length);
        cbaOut.writeBytes(cbaBlockHdr);
        cbaOut.writeBytes(chunkBytes);
        Files.write(Path.of(base.toString() + ".cba"), cbaOut.toByteArray());

        // Write .cbh with 4 records: [0]=g0, [1]=guiding(0x03), [2]=deleted(0x81), [3]=g1
        byte[] cbh = new byte[46 + 4 * 46];
        cbh[4] = 46;
        cbh[5] = 1;
        putI32BE(cbh, 6, 5);
        int datePacked = (2025 << 9) | (3 << 5) | 14;
        int ecoB01 = 102 << 7; // B01

        writeCbhRecord(cbh, 46, 0x01, g0CbgOffset, g0CbaOffset, 0, 1, 0, 0, 0, datePacked, 2, 3, 2, 2750, 2690, ecoB01);
        writeCbhRecord(cbh, 46 + 46, 0x03, guidingCbgOffset, 0, 0, 0, 0, 0, 0, datePacked, 3, 0, 0, 0, 0, 0);
        writeCbhRecord(cbh, 46 + 2 * 46, 0x81, g0CbgOffset, 0, 0, 1, 0, 0, 0, datePacked, 0, 0, 0, 0, 0, 0);
        writeCbhRecord(cbh, 46 + 3 * 46, 0x01, g1CbgOffset, 0, 1, 0, 0, 0, 0, datePacked, 1, 4, 0, 2600, 2600, 1 << 7);

        Files.write(Path.of(base.toString() + ".cbh"), cbh);
    }

    @FunctionalInterface
    private interface EntityPopulator {
        void populate(byte[] buf, int recOffset, int id);
    }

    private static byte[] buildCbhEntityFile(int hdrSize, int recSize, int count, EntityPopulator populator) {
        byte[] data = new byte[hdrSize + count * recSize];
        putI32LE(data, 0, count);
        putI32LE(data, 12, recSize - 9);
        if (hdrSize == 32) {
            putI32LE(data, 24, 4);
        }
        for (int i = 0; i < count; i++) {
            populator.populate(data, hdrSize + i * recSize, i);
        }
        return data;
    }

    private static void writeCbhRecord(
            byte[] cbh, int off, int flags, long cbgOff, long cbaOff,
            int whiteId, int blackId, int tourId, int annoId, int srcId,
            int datePacked, int res, int round, int subround, int wElo, int bElo, int eco) {
        cbh[off] = (byte) flags;
        putI32BE(cbh, off + 0x01, (int) cbgOff);
        putI32BE(cbh, off + 0x05, (int) cbaOff);
        putU24BE(cbh, off + 0x09, whiteId);
        putU24BE(cbh, off + 0x0C, blackId);
        putU24BE(cbh, off + 0x0F, tourId);
        putU24BE(cbh, off + 0x12, annoId);
        putU24BE(cbh, off + 0x15, srcId);
        putU24BE(cbh, off + 0x18, datePacked);
        cbh[off + 0x1B] = (byte) res;
        cbh[off + 0x1D] = (byte) round;
        cbh[off + 0x1E] = (byte) subround;
        putU16BE(cbh, off + 0x1F, wElo);
        putU16BE(cbh, off + 0x21, bElo);
        putU16BE(cbh, off + 0x23, eco);
    }

    private static int[] buildCbgStandardGame0() {
        // Legal game exercising castling-free legal moves, variation (2 moves before POP), SKIP, EP, W+B promotions:
        // 1. e4 (seq=1) d5 (seq=2) 2. exd5 (seq=3)
        // PUSH -> 2... Nc6 (seq=4) 3. Nc3 (N1 b1 +1,+2 = 0x3D, seq=5) -> POP
        // SKIP 0x9F
        // 2... e5 (seq=6) 3. dxe6 (EP, seq=7) b5 (seq=8) 4. e7 (seq=9) b4 (seq=10)
        // 5. exf8=Q+ (0x29: e7=38 -> f8=47: b1=47>>2=11, b2=((47&3)<<6)|38=192|38=230)
        // 5... Kxf8 (Ke8 +1,0 = 0xD8)? No, 5... Kd7 (Ke8 -1,-1 = 0xB1)
        // 6. Nc3 (N1 b1 +1,+2 = 0x3D) b3 (0x64)
        // 7. Nb1 (N1 c3 -1,-2 = 0xD4)? No wait clear b1: 7. Nb5 (N1 c3 -1,+2 = 0xFA) b2 (0x64)
        // 8. Qf3 (Qe8=f8 is 47 -> d6: Q1 -2,-2?! Let's keep Queen on f8: move Ke1 0,+1 -> Ke2 (0x49))
        // 8... b1=N (0x29: promo=3 N, b2=9 -> b1=8: b1=(3<<4)|(8>>2)=50, b2=9)
        List<Integer> dec = new ArrayList<>();
        dec.add(0xFF); // 1. e4
        dec.add(0x0B); // 1... d5
        dec.add(0x36); // 2. exd5
        dec.add(0xDC); // PUSH
        dec.add(0xDD); // 2... Nc6
        dec.add(0x3D); // 3. Nc3 (N1: +1, +2)
        dec.add(0x0C); // POP
        dec.add(0x9F); // SKIP
        dec.add(0xFF); // 2... e5
        dec.add(0x15); // 3. dxe6 (EP)
        dec.add(0x17); // 3... b5
        dec.add(0x84); // 4. e7
        dec.add(0x64); // 4... b4
        dec.add(0x29); // 5. exf8=Q+
        dec.add(0xA5); // SBOX[11] = Q1(0,+1) = 0xA5
        dec.add(0xA3); // SBOX[230] = 0xA3
        dec.add(0xB1); // 5... Kd7 (K: -1, -1)
        dec.add(0x3D); // 6. Nc3 (N1: +1, +2 -> frees b1!)
        dec.add(0x64); // 6... b3
        dec.add(0xFA); // 7. Nb5 (N1: -1, +2)
        dec.add(0x64); // 7... b2
        dec.add(0x49); // 8. Ke2 (K: 0, +1)
        dec.add(0x29); // 8... b1=N
        dec.add(0x30); // SBOX[50] = 0x30
        dec.add(0x76); // SBOX[9]  = 0x76
        dec.add(0x0C); // POP EOF

        return encryptCbg(dec, false, null);
    }

    private static byte[] buildCbgCustomGame1() {
        // Setup: K e1 (cm=32), R a1 (cm=0), P h5 (cm=60), k e8 (cm=39), wtm=0, castling=WQ(1), fullmove=1
        // Play 1. h5-h6 (slot 0 = Pa (0,+1)=0x2D)
        byte[] setup28 = new byte[28];
        setup28[0] = 0x01;
        setup28[1] = 0x00; // wtm, no EP
        setup28[2] = 0x01; // WQ castling
        setup28[3] = 0x01; // fullmove 1
        int bitPos = 0;
        for (int cm = 0; cm < 64; cm++) {
            int code = -1;
            if (cm == 0) {
                code = 0b10101; // W Rook a1
            } else if (cm == 32) {
                code = 0b10001; // W King e1
            } else if (cm == 39) {
                code = 0b11001; // B King e8
            } else if (cm == 60) {
                code = 0b10110; // W Pawn h5
            }
            if (code == -1) {
                bitPos++;
            } else {
                for (int b = 4; b >= 0; b--) {
                    writeBit(setup28, 4, bitPos++, (code >>> b) & 1);
                }
            }
        }
        List<Integer> dec = new ArrayList<>();
        dec.add(0x2D); // 1. h6 (Pa slot 0)
        dec.add(0x0C); // POP EOF
        int[] enc = encryptCbg(dec, true, setup28);
        byte[] out = new byte[enc.length];
        for (int i = 0; i < enc.length; i++) {
            out[i] = (byte) enc[i];
        }
        return out;
    }

    private static void writeBit(byte[] buf, int baseOff, int bitIdx, int val) {
        if (val != 0) {
            int byteIdx = baseOff + (bitIdx >>> 3);
            int shift = 7 - (bitIdx & 7);
            buf[byteIdx] |= (byte) (1 << shift);
        }
    }

    private static int[] encryptCbg(List<Integer> tokens, boolean customSetup, byte[] setup28) {
        ByteArrayOutputStream pay = new ByteArrayOutputStream();
        if (customSetup && setup28 != null) {
            pay.writeBytes(setup28);
        }
        int mc = 0;
        for (int i = 0; i < tokens.size(); i++) {
            int dec = tokens.get(i) & 0xFF;
            if (dec == 0x29) {
                int rawEsc = (0x29 + mc) & 0xFF;
                int raw1 = (tokens.get(i + 1) + mc) & 0xFF;
                int raw2 = (tokens.get(i + 2) + mc) & 0xFF;
                pay.write(rawEsc);
                pay.write(raw1);
                pay.write(raw2);
                mc = (mc + 1) & 0xFF;
                i += 2;
            } else if (dec == 0xDC || dec == 0x0C || dec == 0x9F) {
                pay.write((dec + mc) & 0xFF);
            } else {
                pay.write((dec + mc) & 0xFF);
                mc = (mc + 1) & 0xFF;
            }
        }
        byte[] body = pay.toByteArray();
        int totalLen = 4 + body.length;
        int hdr = totalLen;
        if (customSetup) {
            hdr |= 0x40000000;
        }
        int[] res = new int[totalLen];
        res[0] = (hdr >>> 24) & 0xFF;
        res[1] = (hdr >>> 16) & 0xFF;
        res[2] = (hdr >>> 8) & 0xFF;
        res[3] = hdr & 0xFF;
        for (int i = 0; i < body.length; i++) {
            res[4 + i] = body[i] & 0xFF;
        }
        return res;
    }

    private static void writeCbaTextChunk(ByteArrayOutputStream out, int mvIdx, int type, int lang, byte[] textBytes) {
        int len = 8 + textBytes.length;
        byte[] b = new byte[len];
        putU24BE(b, 0, mvIdx);
        b[3] = (byte) type;
        putU16BE(b, 4, len);
        b[6] = 0;
        b[7] = (byte) lang;
        System.arraycopy(textBytes, 0, b, 8, textBytes.length);
        out.writeBytes(b);
    }

    private static void writeCbaNagChunk(ByteArrayOutputStream out, int mvIdx, byte[] nags) {
        int len = 6 + nags.length;
        byte[] b = new byte[len];
        putU24BE(b, 0, mvIdx);
        b[3] = 0x03;
        putU16BE(b, 4, len);
        System.arraycopy(nags, 0, b, 6, nags.length);
        out.writeBytes(b);
    }

    private static void writeCbaSquareChunk(ByteArrayOutputStream out, int mvIdx, int color, int file, int rank) {
        byte[] b = new byte[8];
        putU24BE(b, 0, mvIdx);
        b[3] = 0x04;
        putU16BE(b, 4, 8);
        b[6] = (byte) color;
        b[7] = (byte) (file * 8 + rank + 1);
        out.writeBytes(b);
    }

    private static void writeCbaArrowChunk(
            ByteArrayOutputStream out, int mvIdx, int color, int fx, int fy, int tx, int ty) {
        byte[] b = new byte[9];
        putU24BE(b, 0, mvIdx);
        b[3] = 0x05;
        putU16BE(b, 4, 9);
        b[6] = (byte) color;
        b[7] = (byte) (fx * 8 + fy + 1);
        b[8] = (byte) (tx * 8 + ty + 1);
        out.writeBytes(b);
    }

    // -------------------------------------------------------------------------
    // Synthetic Modern 2CBH Builder
    // -------------------------------------------------------------------------

    private static void writeSyntheticTwoCbhDatabase(
            Path base, boolean populateSlot3, boolean truncateLastBucket) throws IOException {

        // 1. .2lid (184B BE header + 4,234B buckets)
        int[] slotSizes = {1024, 1120, 220, 1024, 314, 532};
        int stride = 4234;
        int buckets = 3; // Players: [0]=Alpha, [1]=Beta, [2]=Gamma
        int slot3Cnt;
        if (populateSlot3) {
            slot3Cnt = 1;
        } else {
            slot3Cnt = 0;
        }
        long[] slotCounts = {3, 1, 1, slot3Cnt, 0, 0};

        int totalSize = 184 + buckets * stride;
        if (truncateLastBucket) {
            // Trim trailing padding on the final bucket (just after Slot 0 data)
            totalSize = 184 + 2 * stride + 40;
        }
        byte[] lid = new byte[totalSize];
        putI32BE(lid, 0, 184);
        putI32BE(lid, 4, 6);
        for (int s = 0; s < 6; s++) {
            int doff = 8 + s * 20;
            putI32BE(lid, doff, slotSizes[s]);
            putI64BE(lid, doff + 4, slotCounts[s]);
            putI64BE(lid, doff + 12, -1L);
        }
        // Players (Slot 0 at +0)
        write2LidTwoStrings(lid, 184, "Alpha", "Alice");
        write2LidTwoStrings(lid, 184 + stride, "Beta", "Bob");
        write2LidTwoStrings(lid, 184 + 2 * stride, "Gamma", "Greg");
        // Tournament (Slot 1 at +1024): Place FIRST, Title SECOND!
        write2LidTwoStrings(lid, 184 + 1024, "London", "London Open");
        // Source (Slot 2 at +2144)
        write2LidTwoStrings(lid, 184 + 2144, "Custom Publisher Press", "Editor");
        if (populateSlot3) {
            write2LidTwoStrings(lid, 184 + 2364, "Slot3Annotator", "");
        }
        Files.write(Path.of(base.toString() + ".2lid"), lid);

        // 2. .2cbg
        // Game 0: 1. e4 e5 (2. Nf3) vs (2. Bc4 Nc6) -> encoded in 2CBG variation-before-mainline:
        //         w(e2e4), w(e7e5), w(Bf1c4), 0xFFFD, w(Nb8c6), 0xFFFF, w(Ng1f3)
        int wE4 = findTwoCbgMoveWord(4, 1, 4, 3, CONSTANTS.EMPTY);
        int wE5 = findTwoCbgMoveWord(4, 6, 4, 4, CONSTANTS.EMPTY);
        int wBc4 = findTwoCbgMoveWord(5, 0, 2, 3, CONSTANTS.EMPTY);
        int wNc6 = findTwoCbgMoveWord(1, 7, 2, 5, CONSTANTS.EMPTY);
        int wNf3 = findTwoCbgMoveWord(6, 0, 5, 2, CONSTANTS.EMPTY);

        ByteArrayOutputStream tcbgOut = new ByteArrayOutputStream();
        long g0CbgOff = tcbgOut.size();
        writeTwoCbgBlock(tcbgOut, new int[]{
            0x0001, 0xFFFC, wE4, wE5, wBc4, 0xFFFD, wNc6, 0xFFFF, wNf3
        });

        long guideCbgOff = tcbgOut.size();
        byte[] guidePay = "<!DOCTYPE HTML>".getBytes(StandardCharsets.UTF_8);
        writeTwoCbgRawBlock(tcbgOut, guidePay);

        // Game 1 custom setup: K e1, P e6, k b7 -> 1. e6-e7 Kb7-c7 2. e7-e8=N+
        long g1CbgOff = tcbgOut.size();
        int pieceWKingE1 = 0xC000 + 45 + 0 * 64 + (4 * 8 + 0);
        int pieceBKingB7 = 0xC000 + 45 + 5 * 64 + (1 * 8 + 6);
        int pieceWPawnE6 = 0xC000 + 685 + 4 * 6 + (5 - 1);
        int wE7 = findTwoCbgMoveWord(4, 5, 4, 6, CONSTANTS.EMPTY);
        int wKc7 = findTwoCbgMoveWord(1, 6, 2, 6, CONSTANTS.EMPTY);
        int wE8N = findTwoCbgMoveWord(4, 6, 4, 7, CONSTANTS.KNIGHT);
        writeTwoCbgBlock(tcbgOut, new int[]{
            0x0001, 0xFFFB, 1, 0, 0, pieceWKingE1, pieceBKingB7, pieceWPawnE6, 0xFFFC,
            wE7, wKc7, wE8N
        });
        Files.write(Path.of(base.toString() + ".2cbg"), tcbgOut.toByteArray());

        // 3. .2cba: dummy 16 bytes at offset 0 so valid annotations sit at > 12 (12 is empty sentinel)
        ByteArrayOutputStream tcbaOut = new ByteArrayOutputStream();
        tcbaOut.writeBytes(new byte[16]);
        long g0CbaOff = tcbaOut.size();
        ByteArrayOutputStream cbaBody = new ByteArrayOutputStream();
        writeU16LE(cbaBody, 0x2000);
        // Group mvIdx=-1 (root): 0x0026 metadata skip + UTF-8 PUA figurines
        writeI32LE(cbaBody, -1);
        writeI32LE(cbaBody, 2);
        writeU16LE(cbaBody, 0x0026);
        cbaBody.write(1);
        writeI32LE(cbaBody, 4);
        cbaBody.writeBytes(new byte[]{0x02, 0x00, 0x13, 0x00});
        writeU16LE(cbaBody, 0x0002);
        write2CbaText(cbaBody, 0, "Root UF \uE022\uE023\uE024\uE025\uE026\uE027!".getBytes(StandardCharsets.UTF_8));
        // Group mvIdx=0 (1.e4): German + English Win-1252 pre-comment (0x0082) + 0x0018 fixed skip
        writeI32LE(cbaBody, 0);
        writeI32LE(cbaBody, 3);
        writeU16LE(cbaBody, 0x0018);
        cbaBody.write(1);
        writeU16LE(cbaBody, 0x0082);
        write2CbaText(cbaBody, 1, "Deutsch".getBytes(CbCommon.WIN1252));
        writeU16LE(cbaBody, 0x0082);
        write2CbaText(cbaBody, 0, new byte[]{'P', 'r', 'e', 'W', 'i', 'n', ' ', (byte) 0xA3, 'f', '4'});
        // Group mvIdx=3 (2.Bc4 in C_rev DFS: -1=root, 0=e4, 1=e5, 2=Nf3 [main], 3=Bc4, 4=Nc6)
        writeI32LE(cbaBody, 3);
        writeI32LE(cbaBody, 2);
        writeU16LE(cbaBody, 0x0013);
        writeDummyRefGame0013(cbaBody);
        writeU16LE(cbaBody, 0x0002);
        write2CbaText(cbaBody, 7, "After ref citation".getBytes(StandardCharsets.UTF_8));
        writeI32LE(cbaBody, 0x7FFFFFFF);
        writeTwoCbgRawBlock(tcbaOut, cbaBody.toByteArray());
        Files.write(Path.of(base.toString() + ".2cba"), tcbaOut.toByteArray());

        // 4. .2cbh
        byte[] tcbh = new byte[192 + 4 * 192];
        putU16LE(tcbh, 0x0A, 192);
        putI64LE(tcbh, 0x10, 5);
        int date = (2024 << 9) | (11 << 5) | 5;
        int ecoC42 = 243 << 7; // C42
        long g0AnnoId;
        if (populateSlot3) {
            g0AnnoId = 0;
        } else {
            g0AnnoId = 2;
        }
        writeTwoCbhRec(tcbh, 192, 0x01010001L, g0CbgOff, g0CbaOff, 0, 1, 0, g0AnnoId, 0, 2, 1, 0, 2800, 2780, ecoC42, date);
        writeTwoCbhRec(tcbh, 192 + 192, 0x03010003L, guideCbgOff, 12L, 0, 0, 0, 0, 0, 3, 0, 0, 0, 0, 0, date);
        writeTwoCbhRec(tcbh, 192 + 2 * 192, 0x01010081L, g0CbgOff, 12L, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, date);
        writeTwoCbhRec(tcbh, 192 + 3 * 192, 0x01010001L, g1CbgOff, 12L, 0, 1, 0, 0, 0, 1, 0, 0, 0, 0, ecoC42, date);
        Files.write(Path.of(base.toString() + ".2cbh"), tcbh);
    }

    private static void write2LidTwoStrings(byte[] lid, int slotStart, String s1, String s2) {
        int pos = slotStart + 4;
        byte[] b1 = s1.getBytes(StandardCharsets.UTF_8);
        putI32LE(lid, pos, b1.length);
        System.arraycopy(b1, 0, lid, pos + 4, b1.length);
        pos += 4 + b1.length;
        byte[] b2 = s2.getBytes(StandardCharsets.UTF_8);
        putI32LE(lid, pos, b2.length);
        System.arraycopy(b2, 0, lid, pos + 4, b2.length);
    }

    private static int findTwoCbgMoveWord(int fx, int fy, int tx, int ty, int promo) {
        int wantFrom = (fy << 3) | fx;
        int wantTo = (ty << 3) | tx;
        for (int i = 1; i <= TwoCbhMoveTable.TABLE_SIZE; i++) {
            int p = TwoCbhMoveTable.MOVES[i];
            if (TwoCbhMoveTable.fromSq64(p) == wantFrom
                    && TwoCbhMoveTable.toSq64(p) == wantTo
                    && TwoCbhMoveTable.promoConst(p) == promo) {
                return i;
            }
        }
        throw new IllegalStateException("Move word not found: " + fx + "," + fy + "->" + tx + "," + ty);
    }

    private static void writeTwoCbgBlock(ByteArrayOutputStream out, int[] words) {
        byte[] pay = new byte[words.length * 2];
        for (int i = 0; i < words.length; i++) {
            pay[i * 2] = (byte) (words[i] & 0xFF);
            pay[i * 2 + 1] = (byte) ((words[i] >>> 8) & 0xFF);
        }
        writeTwoCbgRawBlock(out, pay);
    }

    private static void writeTwoCbgRawBlock(ByteArrayOutputStream out, byte[] pay) {
        byte[] hdr = new byte[24];
        putI64LE(hdr, 0, TwoCbhChessDatabase.TWO_CBG_MAGIC);
        putI32LE(hdr, 8, pay.length);
        putI32LE(hdr, 12, 100);
        out.writeBytes(hdr);
        out.writeBytes(pay);
    }

    private static void write2CbaText(ByteArrayOutputStream out, int lang, byte[] textBytes) {
        writeU16LE(out, 0);
        writeU16LE(out, lang);
        writeI32LE(out, textBytes.length);
        out.writeBytes(textBytes);
    }

    private static void writeDummyRefGame0013(ByteArrayOutputStream out) {
        out.writeBytes(new byte[10]);
        for (int s = 0; s < 6; s++) {
            out.write(3);
            out.writeBytes(new byte[]{'r', 'e', 'f'});
        }
        out.writeBytes(new byte[79]);
        out.writeBytes(new byte[]{1, 0, 1, 0, 0});
        writeI32LE(out, 2);
        out.writeBytes(new byte[]{'T', '1'});
        out.writeBytes(new byte[]{1, 0, 1, 0, 0});
        writeI32LE(out, 2);
        out.writeBytes(new byte[]{'T', '2'});
        out.writeBytes(new byte[29]);
        writeI32LE(out, 2); // 2 moves * 5 bytes
        out.writeBytes(new byte[10]);
        out.writeBytes(new byte[4]);
    }

    private static void writeTwoCbhRec(
            byte[] buf, int off, long flags, long cbgOff, long cbaOff,
            long whiteId, long blackId, long tourId, long annoId, long srcId,
            int res, int round, int subround, int wElo, int bElo, int eco, int datePacked) {
        putI64LE(buf, off, flags);
        putI64LE(buf, off + 0x08, cbgOff);
        putI64LE(buf, off + 0x10, cbaOff);
        putI64LE(buf, off + 0x18, whiteId);
        putI64LE(buf, off + 0x20, blackId);
        putI64LE(buf, off + 0x28, tourId);
        putI64LE(buf, off + 0x30, annoId);
        putI64LE(buf, off + 0x38, srcId);
        buf[off + 0x58] = (byte) res;
        buf[off + 0x5A] = (byte) round;
        buf[off + 0x5C] = (byte) subround;
        putU16LE(buf, off + 0x60, wElo);
        putU16LE(buf, off + 0x70, bElo);
        putU16LE(buf, off + 0x80, eco);
        putI32LE(buf, off + 0xBC, datePacked);
    }

    // -------------------------------------------------------------------------
    // Helpers & assertions
    // -------------------------------------------------------------------------

    // Verify .2cba parser & SCID5 converter safely skip len = 0x7FFFFFFF without int overflow.
    private static void verifyTwoCbaLenOverflow(Path tempDir) throws IOException {
        final int overflowLen = Integer.MAX_VALUE;
        final int[] itemTypes = {0x0002, 0x0082, 0x0004, 0x0005, 0x0026};
        final String rootComment = "Before overflow";

        for (int i = 0; i < itemTypes.length; i++) {
            int itemType = itemTypes[i];
            Path dbPath = tempDir.resolve("cba_overflow_" + i + ".2cbh");
            Path cbaPath = tempDir.resolve("cba_overflow_" + i + ".2cba");

            TwoCbhChessDatabase initDb = new TwoCbhChessDatabase();
            initDb.createNew(dbPath.toString());
            long cbaOffset;
            try {
                Game g = buildSmallGame("Overflow " + itemType, "Test", "2026.12.23", "1", "W", "B", "*");
                g.getRootNode().setComment(rootComment);
                GameInfo info = initDb.appendGame(g);
                cbaOffset = ((TwoCbhGameInfo) info).getCbaOffset();
            } finally {
                initDb.close();
            }

            byte[] malformedBlock = buildOverflowTwoCbaBlock(rootComment, itemType, overflowLen);
            try (FileChannel ch = FileChannel.open(cbaPath, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
                ch.truncate(cbaOffset);
                ch.write(ByteBuffer.wrap(malformedBlock), cbaOffset);
            }

            TwoCbhChessDatabase reopened = new TwoCbhChessDatabase(dbPath.toString());
            try {
                reopened.scanGames();
                Game loaded = reopened.loadGame(reopened.getIndex().get(0));
                assertEquals(rootComment, loaded.getRootNode().getComment(),
                        "2CBH readTwoCbaBlock must keep prior comment on 0x"
                                + Integer.toHexString(itemType) + " overflow");
            } finally {
                reopened.close();
            }

            Path scidOut = tempDir.resolve("cba_overflow_conv_" + i + ".si5");
            int count = CbhToScid5Converter.convert(dbPath, scidOut, null);
            assertEquals(1, count, "Converter must convert game on 0x"
                    + Integer.toHexString(itemType) + " overflow");
            Scid5ChessDatabase scidDb = new Scid5ChessDatabase(scidOut.toString());
            try {
                scidDb.scanGames();
                Game converted = scidDb.loadGame(scidDb.getIndex().get(0));
                assertEquals(rootComment, converted.getRootNode().getComment(),
                        "Converter applyTwoCbaToArena must keep prior comment on 0x"
                                + Integer.toHexString(itemType) + " overflow");
            } finally {
                scidDb.close();
            }
        }

        // Verify 0x0013 ref-game skip rejects len1 = 0x7FFFFFFF and len2 = 0x7FFFFFFF cleanly.
        ByteArrayOutputStream ref1 = new ByteArrayOutputStream();
        ref1.writeBytes(new byte[10]);
        for (int s = 0; s < 6; s++) {
            ref1.write(0);
        }
        ref1.writeBytes(new byte[79 + 5]);
        writeI32LE(ref1, overflowLen);
        ref1.writeBytes(new byte[16]);
        byte[] ref1Bytes = ref1.toByteArray();
        assertEquals(-1, TwoCbhChessDatabase.skipRefGameItem(ref1Bytes, 0, ref1Bytes.length),
                "skipRefGameItem must reject len1 = 0x7FFFFFFF without overflow");

        ByteArrayOutputStream ref2 = new ByteArrayOutputStream();
        ref2.writeBytes(new byte[10]);
        for (int s = 0; s < 6; s++) {
            ref2.write(0);
        }
        ref2.writeBytes(new byte[79 + 5]);
        writeI32LE(ref2, 0);
        ref2.writeBytes(new byte[5]);
        writeI32LE(ref2, overflowLen);
        ref2.writeBytes(new byte[40]);
        byte[] ref2Bytes = ref2.toByteArray();
        assertEquals(-1, TwoCbhChessDatabase.skipRefGameItem(ref2Bytes, 0, ref2Bytes.length),
                "skipRefGameItem must reject len2 = 0x7FFFFFFF without overflow");
    }

    private static byte[] buildOverflowTwoCbaBlock(String rootComment, int itemType, int overflowLen) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        writeU16LE(body, 0x2000);

        // Valid root comment (mvIdx = -1) before corrupt item.
        writeI32LE(body, -1);
        writeI32LE(body, 1);
        writeU16LE(body, 0x0002);
        write2CbaText(body, 0, rootComment.getBytes(StandardCharsets.UTF_8));

        // Corrupt move 0 item carrying len = 0x7FFFFFFF followed by trailing item so overflow wraps q.
        writeI32LE(body, 0);
        writeI32LE(body, 2);
        writeU16LE(body, itemType);
        if (itemType == 0x0002 || itemType == 0x0082) {
            writeU16LE(body, 0);
            writeU16LE(body, 0);
            writeI32LE(body, overflowLen);
        } else if (itemType == 0x0004 || itemType == 0x0005) {
            writeI32LE(body, overflowLen);
        } else if (itemType == 0x0026) {
            body.write(1);
            writeI32LE(body, overflowLen);
        }
        writeU16LE(body, 0x0018);
        body.write(1);
        writeI32LE(body, 0x7FFFFFFF);

        ByteArrayOutputStream wrapped = new ByteArrayOutputStream();
        writeTwoCbgRawBlock(wrapped, body.toByteArray());
        return wrapped.toByteArray();
    }

    // Verify classic CBH and modern 2CBH setup decoders ignore stale or blocked EP squares.
    private static void verifyStaleSetupEp(Path tempDir) throws IOException {
        verifyClassicStaleEp(tempDir);
        verifyTwoCbhStaleEp(tempDir);
    }

    private static void verifyClassicStaleEp(Path tempDir) throws IOException {
        final int epFileE = 5;

        // 1. White to move, stale epFile=e (no Black pawn on e5) -> must emit "-" and load cleanly.
        CbhCrypto.RosterState st = new CbhCrypto.RosterState();
        byte[] staleW = buildClassicSetup28(epFileE, 0,
                new int[][]{{4, 0, CONSTANTS.WHITE_KING}, {4, 7, CONSTANTS.BLACK_KING}});
        String fenStaleW = CbhCrypto.decodeCustomSetup(staleW, 0, st);
        assertEquals("-", fenStaleW.split(" ")[3], "Classic CBH stale W EP must emit '-'");
        assertEquals("-", new Board(fenStaleW).getEnPassantSquare(), "Classic CBH stale W Board(fen)");

        // 2. Black to move, stale epFile=e (no White pawn on e4) -> must emit "-".
        byte[] staleB = buildClassicSetup28(epFileE, 1,
                new int[][]{{4, 0, CONSTANTS.WHITE_KING}, {4, 7, CONSTANTS.BLACK_KING}});
        String fenStaleB = CbhCrypto.decodeCustomSetup(staleB, 0, st);
        assertEquals("-", fenStaleB.split(" ")[3], "Classic CBH stale B EP must emit '-'");
        assertEquals("-", new Board(fenStaleB).getEnPassantSquare(), "Classic CBH stale B Board(fen)");

        // 3. White to move, Black pawn on e5 but target e6 occupied by White Knight -> must emit "-".
        byte[] blockedW = buildClassicSetup28(epFileE, 0, new int[][]{
            {4, 0, CONSTANTS.WHITE_KING},
            {4, 7, CONSTANTS.BLACK_KING},
            {4, 4, CONSTANTS.BLACK_PAWN},
            {4, 5, CONSTANTS.WHITE_KNIGHT}
        });
        String fenBlockedW = CbhCrypto.decodeCustomSetup(blockedW, 0, st);
        assertEquals("-", fenBlockedW.split(" ")[3], "Classic CBH blocked e6 EP target must emit '-'");
        assertEquals("-", new Board(fenBlockedW).getEnPassantSquare(), "Classic CBH blocked EP Board(fen)");

        // 4. Valid EP: White to move, Black pawn on e5, e6 empty -> must emit "e6".
        byte[] validW = buildClassicSetup28(epFileE, 0, new int[][]{
            {4, 0, CONSTANTS.WHITE_KING},
            {4, 7, CONSTANTS.BLACK_KING},
            {4, 4, CONSTANTS.BLACK_PAWN}
        });
        String fenValidW = CbhCrypto.decodeCustomSetup(validW, 0, st);
        assertEquals("e6", fenValidW.split(" ")[3], "Classic CBH valid W EP must emit 'e6'");
        assertEquals("e6", new Board(fenValidW).getEnPassantSquare(), "Classic CBH valid W EP Board(fen)");

        // 5. End-to-end classic CBH load & SCID5 convert with stale EP byte in .cbg.
        Path cbhPath = tempDir.resolve("stale_ep_classic.cbh");
        Path cbgPath = tempDir.resolve("stale_ep_classic.cbg");
        CbhChessDatabase db = new CbhChessDatabase();
        db.createNew(cbhPath.toString());
        long cbgOff;
        try {
            Game g = buildCustomGame("Stale EP Classic", "4k3/8/8/8/8/8/8/4K3 w - - 0 1", new String[]{"e1e2"});
            GameInfo info = db.appendGame(g);
            cbgOff = ((CbhGameInfo) info).getCbgOffset();
        } finally {
            db.close();
        }
        // Inject stale EP file 'e' (0x05) into setup byte[1] on disk.
        try (FileChannel ch = FileChannel.open(cbgPath, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
            ByteBuffer b1 = ByteBuffer.allocate(1);
            ch.read(b1, cbgOff + 4 + 1);
            byte patched = (byte) ((b1.get(0) & 0xF0) | epFileE);
            ch.write(ByteBuffer.wrap(new byte[]{patched}), cbgOff + 4 + 1);
        }
        CbhChessDatabase reopened = new CbhChessDatabase(cbhPath.toString());
        try {
            reopened.scanGames();
            Game loaded = reopened.loadGame(reopened.getIndex().get(0));
            assertEquals("-", loaded.getRootNode().getBoard().getEnPassantSquare(),
                    "Classic CBH stale EP game must load without throwing");
            assertEquals("Ke2", loaded.getRootNode().getVariation(0).getSan(),
                    "Classic CBH stale EP game move preserved");
        } finally {
            reopened.close();
        }
        Path scidOut = tempDir.resolve("stale_ep_classic.si5");
        assertEquals(1, CbhToScid5Converter.convert(cbhPath, scidOut, null),
                "Classic CBH stale EP game converts cleanly to SCID5");
    }

    private static byte[] buildClassicSetup28(int epFile, int toMove, int[][] pieces) {
        Board b = new Board(false);
        for (int[] p : pieces) {
            b.setPieceAt(p[0], p[1], p[2]);
        }
        b.turn = (toMove != 0) ? CONSTANTS.BLACK : CONSTANTS.WHITE;
        b.fullmoveNumber = 1;
        CbhCrypto.RosterState tmp = new CbhCrypto.RosterState();
        byte[] buf = CbhCrypto.encodeCustomSetup(b, tmp);
        int flags = (epFile & 0x0F) | ((toMove != 0) ? 0x10 : 0);
        buf[1] = (byte) flags;
        return buf;
    }

    private static void verifyTwoCbhStaleEp(Path tempDir) throws IOException {
        final int epFileE = 5;

        // 1. Stale White EP (no Black pawn on e5) -> must emit "-".
        String[] fenOut = new String[1];
        byte[] payStaleW = wordsToBytes(buildTwoCbgSetupWords(0, epFileE,
                new int[][]{{4, 0, CONSTANTS.WHITE_KING}, {4, 7, CONSTANTS.BLACK_KING}}));
        TwoCbhMoveTable.decodeSetup(payStaleW, payStaleW.length, fenOut);
        assertEquals("-", fenOut[0].split(" ")[3], "2CBG stale W EP must emit '-'");
        assertEquals("-", new Board(fenOut[0]).getEnPassantSquare(), "2CBG stale W EP Board(fen)");

        // 2. Stale Black EP (no White pawn on e4) -> must emit "-".
        byte[] payStaleB = wordsToBytes(buildTwoCbgSetupWords(1, epFileE,
                new int[][]{{4, 0, CONSTANTS.WHITE_KING}, {4, 7, CONSTANTS.BLACK_KING}}));
        TwoCbhMoveTable.decodeSetup(payStaleB, payStaleB.length, fenOut);
        assertEquals("-", fenOut[0].split(" ")[3], "2CBG stale B EP must emit '-'");
        assertEquals("-", new Board(fenOut[0]).getEnPassantSquare(), "2CBG stale B EP Board(fen)");

        // 3. Blocked Black EP target (White pawn on e4, Black Knight on e3) -> must emit "-".
        byte[] payBlockedB = wordsToBytes(buildTwoCbgSetupWords(1, epFileE, new int[][]{
            {4, 0, CONSTANTS.WHITE_KING},
            {4, 7, CONSTANTS.BLACK_KING},
            {4, 3, CONSTANTS.WHITE_PAWN},
            {4, 2, CONSTANTS.BLACK_KNIGHT}
        }));
        TwoCbhMoveTable.decodeSetup(payBlockedB, payBlockedB.length, fenOut);
        assertEquals("-", fenOut[0].split(" ")[3], "2CBG blocked e3 EP target must emit '-'");
        assertEquals("-", new Board(fenOut[0]).getEnPassantSquare(), "2CBG blocked B EP Board(fen)");

        // 4. Valid White EP (Black pawn on e5, e6 empty) -> must emit "e6".
        byte[] payValidW = wordsToBytes(buildTwoCbgSetupWords(0, epFileE, new int[][]{
            {4, 0, CONSTANTS.WHITE_KING},
            {4, 7, CONSTANTS.BLACK_KING},
            {4, 4, CONSTANTS.BLACK_PAWN}
        }));
        TwoCbhMoveTable.decodeSetup(payValidW, payValidW.length, fenOut);
        assertEquals("e6", fenOut[0].split(" ")[3], "2CBG valid W EP must emit 'e6'");
        assertEquals("e6", new Board(fenOut[0]).getEnPassantSquare(), "2CBG valid W EP Board(fen)");

        // 5. End-to-end 2CBH load & SCID5 convert with stale EP word in .2cbg.
        Path dbPath = tempDir.resolve("stale_ep_modern.2cbh");
        Path cbgPath = tempDir.resolve("stale_ep_modern.2cbg");
        TwoCbhChessDatabase db = new TwoCbhChessDatabase();
        db.createNew(dbPath.toString());
        long cbgOff;
        try {
            Game g = buildCustomGame("Stale EP 2CBH", "4k3/8/8/8/8/8/8/4K3 w - - 0 1", new String[]{"e1e2"});
            GameInfo info = db.appendGame(g);
            cbgOff = ((TwoCbhGameInfo) info).getCbgOffset();
        } finally {
            db.close();
        }
        // Setup payload starts at cbgOff + 24; word[4] (byte +8..+9) is epWord.
        byte[] epBytes = new byte[]{(byte) epFileE, 0};
        try (FileChannel ch = FileChannel.open(cbgPath, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
            ch.write(ByteBuffer.wrap(epBytes), cbgOff + 24 + 8);
        }
        TwoCbhChessDatabase reopened = new TwoCbhChessDatabase(dbPath.toString());
        try {
            reopened.scanGames();
            Game loaded = reopened.loadGame(reopened.getIndex().get(0));
            assertEquals("-", loaded.getRootNode().getBoard().getEnPassantSquare(),
                    "2CBH stale EP game must load without throwing");
            assertEquals("Ke2", loaded.getRootNode().getVariation(0).getSan(),
                    "2CBH stale EP game move preserved");
        } finally {
            reopened.close();
        }
        Path scidOut = tempDir.resolve("stale_ep_modern.si5");
        assertEquals(1, CbhToScid5Converter.convert(dbPath, scidOut, null),
                "2CBH stale EP game converts cleanly to SCID5");
    }

    private static int[] buildTwoCbgSetupWords(int sideToMove, int epWord, int[][] pieces) {
        Board b = new Board(false);
        for (int[] p : pieces) {
            b.setPieceAt(p[0], p[1], p[2]);
        }
        b.turn = (sideToMove == 1) ? CONSTANTS.BLACK : CONSTANTS.WHITE;
        b.fullmoveNumber = 1;
        int[] words = TwoCbhMoveTable.encodeSetup(b);
        words[4] = epWord;
        return words;
    }

    private static byte[] wordsToBytes(int[] words) {
        byte[] out = new byte[words.length * 2];
        for (int i = 0; i < words.length; i++) {
            out[i * 2] = (byte) (words[i] & 0xFF);
            out[i * 2 + 1] = (byte) ((words[i] >>> 8) & 0xFF);
        }
        return out;
    }

    // Verify .2cbg encoder emits distinct non-zero capture/EP/promo-capture words and round-trips.
    private static void verifyTwoCbgCaptureWords(Path tempDir) throws IOException {
        // 1. Non-pawn piece (White Rook d1->d5 & Black Queen d8->d4): quiet (+0) vs Q/N/B/R/P (+1..+5).
        int wRookQuiet = encodeFirstMoveWord("4k3/8/8/8/8/8/8/3RK3 w - - 0 1", "d1d5");
        int wRookCapQ = encodeFirstMoveWord("4k3/8/8/3q4/8/8/8/3RK3 w - - 0 1", "d1d5");
        int wRookCapN = encodeFirstMoveWord("4k3/8/8/3n4/8/8/8/3RK3 w - - 0 1", "d1d5");
        int wRookCapB = encodeFirstMoveWord("4k3/8/8/3b4/8/8/8/3RK3 w - - 0 1", "d1d5");
        int wRookCapR = encodeFirstMoveWord("4k3/8/8/3r4/8/8/8/3RK3 w - - 0 1", "d1d5");
        int wRookCapP = encodeFirstMoveWord("4k3/8/8/3p4/8/8/8/3RK3 w - - 0 1", "d1d5");
        assertEquals(wRookQuiet + 1, wRookCapQ, "Rook cap Q word offset");
        assertEquals(wRookQuiet + 2, wRookCapN, "Rook cap N word offset");
        assertEquals(wRookQuiet + 3, wRookCapB, "Rook cap B word offset");
        assertEquals(wRookQuiet + 4, wRookCapR, "Rook cap R word offset");
        assertEquals(wRookQuiet + 5, wRookCapP, "Rook cap P word offset");

        int bQueenQuiet = encodeFirstMoveWord("3qk3/8/8/8/8/8/8/4K3 b - - 0 1", "d8d4");
        int bQueenCapP = encodeFirstMoveWord("3qk3/8/8/8/3P4/8/8/4K3 b - - 0 1", "d8d4");
        assertEquals(bQueenQuiet + 5, bQueenCapP, "Black queen cap P word offset");

        // 2. White Pawn on non-EP rank (e4xd5): Q(+0)..P(+4) and rank 5 (e5xd6): Q(+0)..P(+4), EP(+5).
        int wNonEpCapQ = encodeFirstMoveWord("7k/8/8/3q4/4P3/8/8/4K3 w - - 0 1", "e4d5");
        int wNonEpCapP = encodeFirstMoveWord("7k/8/8/3p4/4P3/8/8/4K3 w - - 0 1", "e4d5");
        assertEquals(wNonEpCapQ + 4, wNonEpCapP, "White pawn non-EP cap P offset");

        int wPawnCapQ = encodeFirstMoveWord("7k/8/3q4/4P3/8/8/8/4K3 w - - 0 1", "e5d6");
        int wPawnCapN = encodeFirstMoveWord("7k/8/3n4/4P3/8/8/8/4K3 w - - 0 1", "e5d6");
        int wPawnCapB = encodeFirstMoveWord("7k/8/3b4/4P3/8/8/8/4K3 w - - 0 1", "e5d6");
        int wPawnCapR = encodeFirstMoveWord("7k/8/3r4/4P3/8/8/8/4K3 w - - 0 1", "e5d6");
        int wPawnCapP = encodeFirstMoveWord("7k/8/3p4/4P3/8/8/8/4K3 w - - 0 1", "e5d6");
        int wPawnEp = encodeFirstMoveWord("7k/8/8/3pP3/8/8/8/4K3 w - d6 0 1", "e5d6");
        assertEquals(wPawnCapQ + 1, wPawnCapN, "White pawn rank-5 cap N offset");
        assertEquals(wPawnCapQ + 2, wPawnCapB, "White pawn rank-5 cap B offset");
        assertEquals(wPawnCapQ + 3, wPawnCapR, "White pawn rank-5 cap R offset");
        assertEquals(wPawnCapQ + 4, wPawnCapP, "White pawn rank-5 cap P offset");
        assertEquals(wPawnCapQ + 5, wPawnEp, "White pawn EP must emit dedicated non-zero EP slot (+5)");

        // 3. Black Pawn on rank 4 (f4xe3): Q(+0), N(+1), B(+2), R(+3), P(+4), EP(+5).
        int bPawnCapQ = encodeFirstMoveWord("4k3/8/8/8/5p2/4Q3/8/7K b - - 0 1", "f4e3");
        int bPawnCapP = encodeFirstMoveWord("4k3/8/8/8/5p2/4P3/8/7K b - - 0 1", "f4e3");
        int bPawnEp = encodeFirstMoveWord("4k3/8/8/8/4Pp2/8/8/7K b - e3 0 1", "f4e3");
        assertEquals(bPawnCapQ + 4, bPawnCapP, "Black pawn rank-4 cap P offset");
        assertEquals(bPawnCapQ + 5, bPawnEp, "Black pawn EP must emit dedicated non-zero EP slot (+5)");

        // 4. White & Black Pawn capture promotion: Q(+0), N(+4), B(+8), R(+12).
        int wPromoCapQQ = encodeFirstMoveWord("5q1k/4P3/8/8/8/8/8/4K3 w - - 0 1", "e7f8q");
        int wPromoCapNQ = encodeFirstMoveWord("5n1k/4P3/8/8/8/8/8/4K3 w - - 0 1", "e7f8q");
        int wPromoCapBQ = encodeFirstMoveWord("5b1k/4P3/8/8/8/8/8/4K3 w - - 0 1", "e7f8q");
        int wPromoCapRQ = encodeFirstMoveWord("5r1k/4P3/8/8/8/8/8/4K3 w - - 0 1", "e7f8q");
        int wPromoCapRN = encodeFirstMoveWord("5r1k/4P3/8/8/8/8/8/4K3 w - - 0 1", "e7f8n");
        assertEquals(wPromoCapQQ + 4, wPromoCapNQ, "Promo cap N stride +4");
        assertEquals(wPromoCapQQ + 8, wPromoCapBQ, "Promo cap B stride +8");
        assertEquals(wPromoCapQQ + 12, wPromoCapRQ, "Promo cap R stride +12");
        assertEquals(wPromoCapRQ + 3, wPromoCapRN, "Promo cap R underpromo N offset +3");

        int bPromoCapQQ = encodeFirstMoveWord("4k3/8/8/8/8/8/3p4/2Q4K b - - 0 1", "d2c1q");
        int bPromoCapRN = encodeFirstMoveWord("4k3/8/8/8/8/8/3p4/2R4K b - - 0 1", "d2c1n");
        assertEquals(bPromoCapQQ + 15, bPromoCapRN, "Black promo cap R underpromo N offset +15");

        // 5. Full 2CBH write + reopen + SCID5 round-trip exercising piece cap, pawn cap, EP, promo cap.
        Game rtGame = buildCustomGame(
                "Capture Words RT",
                "4rq1k/3P4/8/3pP3/3np3/8/5P2/3R1K2 w - d6 0 1",
                new String[]{"e5d6", "f8f7", "f2f4", "e4f3", "d1d4", "f3f2", "d7e8n", "f7e8", "f1f2"}
        );
        ArrayList<String> expectedSans = collectMainlineSans(rtGame);
        Path dbPath = tempDir.resolve("capture_words_rt.2cbh");
        TwoCbhChessDatabase db = new TwoCbhChessDatabase();
        db.createNew(dbPath.toString());
        try {
            db.appendGame(rtGame);
        } finally {
            db.close();
        }
        TwoCbhChessDatabase reopened = new TwoCbhChessDatabase(dbPath.toString());
        try {
            reopened.scanGames();
            Game loaded = reopened.loadGame(reopened.getIndex().get(0));
            assertEquals(expectedSans, collectMainlineSans(loaded), "2CBH capture/EP/promo round-trip SANs");
        } finally {
            reopened.close();
        }
        Path scidOut = tempDir.resolve("capture_words_rt.si5");
        assertEquals(1, CbhToScid5Converter.convert(dbPath, scidOut, null), "2CBH capture/EP/promo converts to SCID5");
        assertRoundTripEquivalent(dbPath, scidOut, "2CBH capture/EP/promo -> SCID5");
    }

    private static int encodeFirstMoveWord(String fen, String uci) throws IOException {
        Game g = buildCustomGame("WordProbe", fen, new String[]{uci});
        TwoCbhMoveEncoder.EncodeResult enc = TwoCbhMoveEncoder.encode(g);
        byte[] block = enc.twoCbgBlock;
        int payloadOff = 24;
        int wordCount = (block.length - payloadOff) / 2;
        int wIdx = 2; // skip 0x0001, 0xFFFB/0xFFFC
        if (CbCommon.readU16LE(block, payloadOff + 2) == 0xFFFB) {
            wIdx = 5;
            while (wIdx < wordCount) {
                int w = CbCommon.readU16LE(block, payloadOff + wIdx * 2);
                wIdx++;
                if (w == 0xFFFC) {
                    break;
                }
            }
        }
        assertTrue(wIdx < wordCount, "Encoded block missing first move word for " + uci);
        return CbCommon.readU16LE(block, payloadOff + wIdx * 2);
    }

    private static String normalizeSpaces(String s) {
        return s.replaceAll("\\s+", " ").trim();
    }

    private static void assertButtonEnabled(Container root, String text, boolean expected) {
        JButton btn = findButton(root, text);
        assertTrue(btn != null, "Button not found: " + text);
        assertEquals(expected, btn.isEnabled(), "Button '" + text + "' enabled state");
    }

    private static JButton findButton(Container c, String text) {
        for (Component comp : c.getComponents()) {
            if (comp instanceof JButton jb && text.equals(jb.getText())) {
                return jb;
            }
            if (comp instanceof Container child) {
                JButton hit = findButton(child, text);
                if (hit != null) {
                    return hit;
                }
            }
        }
        return null;
    }

    @FunctionalInterface
    private interface ThrowingAction {
        void run() throws Exception;
    }

    private static void assertThrowsUnsupported(ThrowingAction action, String label) {
        try {
            action.run();
        } catch (UnsupportedOperationException expected) {
            return;
        } catch (Exception other) {
            throw new AssertionError(label + " threw unexpected " + other.getClass().getName(), other);
        }
        throw new AssertionError(label + " expected UnsupportedOperationException but succeeded");
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError(msg);
        }
    }

    private static void assertEquals(Object expected, Object actual, String msg) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError(msg + " (expected=<" + expected + "> actual=<" + actual + ">)");
        }
    }

    private static void deleteDirRecursive(Path dir) {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        try (var stream = Files.walk(dir)) {
            List<Path> paths = stream.sorted((a, b) -> b.compareTo(a)).toList();
            for (Path p : paths) {
                Files.deleteIfExists(p);
            }
        } catch (IOException ignored) {
        }
    }

    private static void putWin1252Fixed(byte[] buf, int off, int maxLen, String s) {
        byte[] bytes = s.getBytes(CbCommon.WIN1252);
        int len = Math.min(bytes.length, maxLen);
        System.arraycopy(bytes, 0, buf, off, len);
    }

    private static void putI32LE(byte[] buf, int off, int v) {
        ByteBuffer.wrap(buf, off, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(v);
    }

    private static void putU16LE(byte[] buf, int off, int v) {
        buf[off] = (byte) (v & 0xFF);
        buf[off + 1] = (byte) ((v >>> 8) & 0xFF);
    }

    private static void putI64LE(byte[] buf, int off, long v) {
        ByteBuffer.wrap(buf, off, 8).order(ByteOrder.LITTLE_ENDIAN).putLong(v);
    }

    private static void putI32BE(byte[] buf, int off, int v) {
        ByteBuffer.wrap(buf, off, 4).order(ByteOrder.BIG_ENDIAN).putInt(v);
    }

    private static void putI64BE(byte[] buf, int off, long v) {
        ByteBuffer.wrap(buf, off, 8).order(ByteOrder.BIG_ENDIAN).putLong(v);
    }

    private static void putU24BE(byte[] buf, int off, int v) {
        buf[off] = (byte) ((v >>> 16) & 0xFF);
        buf[off + 1] = (byte) ((v >>> 8) & 0xFF);
        buf[off + 2] = (byte) (v & 0xFF);
    }

    private static void putU16BE(byte[] buf, int off, int v) {
        buf[off] = (byte) ((v >>> 8) & 0xFF);
        buf[off + 1] = (byte) (v & 0xFF);
    }

    private static void writeU16LE(ByteArrayOutputStream out, int v) {
        out.write(v & 0xFF);
        out.write((v >>> 8) & 0xFF);
    }

    private static void writeI32LE(ByteArrayOutputStream out, int v) {
        out.write(v & 0xFF);
        out.write((v >>> 8) & 0xFF);
        out.write((v >>> 16) & 0xFF);
        out.write((v >>> 24) & 0xFF);
    }
}
