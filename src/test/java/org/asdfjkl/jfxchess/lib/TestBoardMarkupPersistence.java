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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * End-to-end verification of colored squares and arrows persistence across
 * domain model, PGN, SCID5 (.si5), CBH (.cbh), 2CBH (.2cbh), and converters.
 */
public final class TestBoardMarkupPersistence {

    private TestBoardMarkupPersistence() {
    }

    public static void runAll() {
        codecUnitTest();
        gameNodeToggleAndSweepTest();
        pgnRoundTripTest();
        scid5RoundTripTest();
        cbhAndTwoCbhMultiColorTest();
        crossFormatChainTest();
        realChessBaseFixturesTest();
        System.out.println("TestBoardMarkupPersistence: ALL PASSED");
    }

    private static void codecUnitTest() {
        GameNode node = new GameNode();

        // Standard [%csl] / [%cal] with whitespace, mixed case, extended O/C fallback, and [%clk]/[%eval].
        BoardMarkupCodec.applyComment(node,
                "[%clk 0:05:00] [%csl  Re4 , gd5, Of7, Ch2 ] [%cal Ge2e4, bf1c4, Yg1f3, Re5e5] Good plan!",
                BoardMarkupCodec.CommentDialect.PGN);

        assertEquals("[%clk 0:05:00] Good plan!", node.getComment(), "Prose and non-markup tags preserved");
        assertEquals(5, node.getColoredFields().size(), "4 csl squares + 1 zero-length cal square");
        assertHasField(node, 4, 3, BoardMarkupColor.RED, "Re4");
        assertHasField(node, 3, 4, BoardMarkupColor.GREEN, "gd5");
        assertHasField(node, 5, 6, BoardMarkupColor.YELLOW, "Of7 -> YELLOW");
        assertHasField(node, 7, 1, BoardMarkupColor.BLUE, "Ch2 -> BLUE");
        assertHasField(node, 4, 4, BoardMarkupColor.RED, "Re5e5 -> square");

        assertEquals(3, node.getArrows().size(), "3 arrows parsed");
        assertHasArrow(node, 4, 1, 4, 3, BoardMarkupColor.GREEN, "Ge2e4");
        assertHasArrow(node, 5, 0, 2, 3, BoardMarkupColor.BLUE, "bf1c4");
        assertHasArrow(node, 6, 0, 5, 2, BoardMarkupColor.YELLOW, "Yg1f3");

        // Consecutive comments merge instead of overwriting.
        BoardMarkupCodec.applyComment(node, "[%csl Be4] Extra note", BoardMarkupCodec.CommentDialect.PGN);
        assertEquals("[%clk 0:05:00] Good plan! Extra note", node.getComment(), "Merged comment text");
        assertHasField(node, 4, 3, BoardMarkupColor.BLUE, "Last csl color wins on e4");

        // Commands-first canonical output.
        GameNode outNode = new GameNode();
        outNode.putColoredField(new ColoredField(4, 3, BoardMarkupColor.RED));
        outNode.putArrow(new Arrow(4, 1, 4, 3, BoardMarkupColor.GREEN));
        outNode.setComment("Center control");
        assertEquals("[%csl Re4] [%cal Ge2e4] Center control",
                BoardMarkupCodec.formatComment(outNode), "Commands-first format");

        // Legacy SCID [%draw] and [%arrow], plus passthrough of unrecognized %draw shapes.
        GameNode scidNode = new GameNode();
        BoardMarkupCodec.applyComment(scidNode,
                "[%draw full,d4,red] [%draw circle,c5,#0000cc] [%draw arrow,c3,d5,yellow] "
                        + "[%arrow g1 f3 darkGreen] [%draw text,a1,X] Scid note",
                BoardMarkupCodec.CommentDialect.SCID);
        assertEquals("[%draw text,a1,X] Scid note", scidNode.getComment(), "Unknown %draw preserved");
        assertHasField(scidNode, 3, 3, BoardMarkupColor.RED, "SCID draw full d4 red");
        assertHasField(scidNode, 2, 4, BoardMarkupColor.BLUE, "SCID draw circle c5 hex blue");
        assertHasArrow(scidNode, 2, 2, 3, 4, BoardMarkupColor.YELLOW, "SCID draw arrow c3->d5 yellow");
        assertHasArrow(scidNode, 6, 0, 5, 2, BoardMarkupColor.GREEN, "SCID legacy arrow g1->f3 green");

        // Malformed inputs never throw and keep valid entries.
        GameNode badNode = new GameNode();
        BoardMarkupCodec.applyComment(badNode,
                "[%csl ,Zz9,Ga0,Re4,bad] [%cal ,Ge4,Xz9a1,Ba1h8] [%csl unclosed",
                BoardMarkupCodec.CommentDialect.PGN);
        assertEquals(1, badNode.getColoredFields().size(), "Valid square kept among malformed entries");
        assertHasField(badNode, 4, 3, BoardMarkupColor.RED, "Valid Re4 kept");
        assertEquals(1, badNode.getArrows().size(), "Valid arrow kept among malformed entries");
        assertHasArrow(badNode, 0, 0, 7, 7, BoardMarkupColor.BLUE, "Valid Ba1h8 kept");
    }

    private static void gameNodeToggleAndSweepTest() {
        Game g = new Game();
        g.getRootNode().setBoard(new Board(true));
        GameNode root = g.getRootNode();

        // Toggle semantics: add -> replace color -> toggle off same color.
        root.addOrRemoveColoredField(new ColoredField(4, 3, BoardMarkupColor.GREEN));
        assertEquals(1, root.getColoredFields().size(), "Added green e4");
        root.addOrRemoveColoredField(new ColoredField(4, 3, BoardMarkupColor.RED));
        assertEquals(1, root.getColoredFields().size(), "Replaced color in place");
        assertEquals(BoardMarkupColor.RED, root.getColoredFields().get(0).color, "Color replaced to red");
        root.addOrRemoveColoredField(new ColoredField(4, 3, BoardMarkupColor.RED));
        assertEquals(0, root.getColoredFields().size(), "Toggled off red e4");

        root.addOrRemoveArrow(new Arrow(4, 1, 4, 3, BoardMarkupColor.GREEN));
        root.addOrRemoveArrow(new Arrow(4, 1, 4, 3, BoardMarkupColor.BLUE));
        assertEquals(1, root.getArrows().size(), "Arrow color replaced in place");
        assertEquals(BoardMarkupColor.BLUE, root.getArrows().get(0).color, "Arrow replaced to blue");
        root.addOrRemoveArrow(new Arrow(4, 1, 4, 3, BoardMarkupColor.BLUE));
        assertEquals(0, root.getArrows().size(), "Arrow toggled off");

        // Sweep tests: removeAllBoardMarkups vs removeAllAnnotations.
        root.putColoredField(new ColoredField(0, 0, BoardMarkupColor.YELLOW));
        root.setComment("Root comment");
        g.applyMove(new Move("e2e4"));
        GameNode e4 = g.getCurrentNode();
        e4.setComment("Move comment");
        e4.addNag(CONSTANTS.NAG_GOOD_MOVE);
        e4.putArrow(new Arrow(5, 1, 5, 3, BoardMarkupColor.BLUE));
        g.goToParent();
        g.applyMove(new Move("d2d4"));
        GameNode d4 = g.getCurrentNode();
        d4.addNag(CONSTANTS.NAG_WHITE_SLIGHT_ADVANTAGE);
        d4.putColoredField(new ColoredField(3, 3, BoardMarkupColor.RED));

        g.removeAllBoardMarkups();
        assertEquals(0, root.getColoredFields().size(), "Root markups cleared");
        assertEquals(0, e4.getArrows().size(), "Mainline markups cleared");
        assertEquals(0, d4.getColoredFields().size(), "Variation markups cleared");
        assertEquals("Root comment", root.getComment(), "Root comment preserved");
        assertEquals("Move comment", e4.getComment(), "Move comment preserved");
        assertTrue(e4.getNags().contains(CONSTANTS.NAG_GOOD_MOVE), "NAG preserved by markup sweep");

        e4.putColoredField(new ColoredField(4, 3, BoardMarkupColor.GREEN));
        g.removeAllAnnotations();
        assertEquals(0, e4.getNags().size(), "Mainline NAGs cleared");
        assertEquals(0, d4.getNags().size(), "Variation NAGs cleared");
        assertEquals(1, e4.getColoredFields().size(), "Board markups preserved by NAG sweep");
    }

    private static void pgnRoundTripTest() {
        String pgn = "[Event \"Markup Test\"]\n"
                + "[Site \"Test\"]\n"
                + "[Date \"2026.12.20\"]\n"
                + "[Round \"1\"]\n"
                + "[White \"Alpha\"]\n"
                + "[Black \"Beta\"]\n"
                + "[Result \"1-0\"]\n\n"
                + "{ [%csl Ya1] Root intro } "
                + "1. e4 { [%cal Bf2f4] [%clk 0:05:00] } { After e4 } "
                + "1... c5 ( 1... e5 { [%csl Re5] } ) "
                + "{ [%csl Rb5,Gc3,Yd5] [%cal Gd2d4,Yh3f5] } 1-0\n";

        PgnReader reader = new PgnReader();
        Game parsed = reader.readGame(pgn);
        verifySampleGameStructure(parsed, "PGN initial parse");

        // Print and re-parse.
        String printed = new PgnPrinter().printGame(parsed);
        assertTrue(printed.contains("[%csl Ya1] Root intro"), "Printed root commands first: " + printed);
        assertTrue(printed.contains("[%cal Bf2f4] [%clk 0:05:00] After e4"),
                "Printed merged e4 comment: " + printed);
        assertTrue(printed.contains("[%csl Re5]"), "Printed variation shapes-only comment");
        assertTrue(printed.contains("[%csl Rb5,Gc3,Yd5] [%cal Gd2d4,Yh3f5]"),
                "Printed c5 multi-color commands");

        Game reparsed = reader.readGame(printed);
        verifySampleGameStructure(reparsed, "PGN print->read round-trip");

        // PgnChessDatabase append + replace + reload.
        Path tmpDir = createTempDir("markup-pgn");
        try {
            Path pgnPath = tmpDir.resolve("games.pgn");
            PgnChessDatabase db = new PgnChessDatabase();
            db.createNew(pgnPath.toString());
            GameInfo info = db.appendGame(parsed);
            Game loaded = db.loadGame(info);
            verifySampleGameStructure(loaded, "PgnChessDatabase load");

            // Modify arrow color and replace.
            GameNode e4 = loaded.getRootNode().getVariation(0);
            e4.addOrRemoveArrow(new Arrow(5, 1, 5, 3, BoardMarkupColor.RED));
            db.replaceGame(loaded, info);
            Game reloaded = db.loadGame(db.getIndex().get(0));
            assertHasArrow(reloaded.getRootNode().getVariation(0), 5, 1, 5, 3,
                    BoardMarkupColor.RED, "Replaced arrow color persisted in PGN");
            db.close();
        } catch (IOException e) {
            throw new AssertionError(e);
        } finally {
            deleteDirQuietly(tmpDir);
        }
    }

    private static void scid5RoundTripTest() {
        Path tmpDir = createTempDir("markup-si5");
        try {
            Path si5Path = tmpDir.resolve("markups.si5");
            Scid5ChessDatabase db = new Scid5ChessDatabase();
            db.createNew(si5Path.toString());

            Game sample = buildSampleGame();
            GameInfo info = db.appendGame(sample);
            Game loaded = db.loadGame(info);
            verifySampleGameStructure(loaded, "SCID5 append->load");

            // Replace with updated color.
            loaded.getRootNode().putColoredField(new ColoredField(0, 0, BoardMarkupColor.BLUE));
            db.replaceGame(loaded, info);
            Game replaced = db.loadGame(db.getIndex().get(0));
            assertHasField(replaced.getRootNode(), 0, 0, BoardMarkupColor.BLUE, "SCID5 replace updated color");

            // Legacy SCID [%draw] / [%arrow] decoding on load.
            Game legacy = new Game();
            legacy.getRootNode().setBoard(new Board(true));
            legacy.setHeader("White", "Legacy");
            legacy.setHeader("Black", "Scid");
            legacy.setHeader("Result", "*");
            legacy.applyMove(new Move("e2e4"));
            legacy.getCurrentNode().setComment("[%draw full,e4,red] [%draw arrow,g1,f3,green] Legacy note");
            GameInfo legInfo = db.appendGame(legacy);
            Game legLoaded = db.loadGame(legInfo);
            GameNode legE4 = legLoaded.getRootNode().getVariation(0);
            assertEquals("Legacy note", legE4.getComment(), "SCID legacy text cleaned");
            assertHasField(legE4, 4, 3, BoardMarkupColor.RED, "SCID legacy square decoded");
            assertHasArrow(legE4, 6, 0, 5, 2, BoardMarkupColor.GREEN, "SCID legacy arrow decoded");

            // Bulk streaming PGN -> SI5 import preserves markups.
            Path srcPgn = tmpDir.resolve("stream.pgn");
            Files.writeString(srcPgn, new PgnPrinter().printGame(sample), StandardCharsets.UTF_8);
            Path streamSi5 = tmpDir.resolve("streamed.si5");
            Scid5ChessDatabase streamDb = new Scid5ChessDatabase();
            streamDb.createNew(streamSi5.toString());
            streamDb.importPgn(srcPgn, null);
            Game streamed = streamDb.loadGame(streamDb.getIndex().get(0));
            verifySampleGameStructure(streamed, "SCID5 streaming importPgn");

            db.close();
            streamDb.close();
        } catch (IOException e) {
            throw new AssertionError(e);
        } finally {
            deleteDirQuietly(tmpDir);
        }
    }

    private static void cbhAndTwoCbhMultiColorTest() {
        Path tmpDir = createTempDir("markup-cb");
        try {
            Game sample = buildSampleGame();

            // 1. Classic CBH round-trip + byte 0x2A flags check + CbhToScid5Converter.
            Path cbhPath = tmpDir.resolve("classic.cbh");
            CbhChessDatabase cbh = new CbhChessDatabase();
            cbh.createNew(cbhPath.toString());
            GameInfo cbhInfo = cbh.appendGame(sample);
            Game cbhLoaded = cbh.loadGame(cbhInfo);
            verifySampleGameStructure(cbhLoaded, "CBH multi-color round-trip");
            cbh.close();

            byte[] cbhBytes = Files.readAllBytes(cbhPath);
            int cbhFlags = cbhBytes[46 + 0x2A] & 0xFF;
            assertEquals(0x34, cbhFlags, "CBH record byte 0x2A flags (text|squares|arrows)");

            Path fromCbhSi5 = tmpDir.resolve("from_cbh.si5");
            CbhToScid5Converter.convert(cbhPath, fromCbhSi5, null);
            Scid5ChessDatabase si5FromCbh = new Scid5ChessDatabase(fromCbhSi5.toString());
            si5FromCbh.scanGames();
            verifySampleGameStructure(si5FromCbh.loadGame(si5FromCbh.getIndex().get(0)),
                    "CbhToScid5Converter classic CBH");
            si5FromCbh.close();

            // 2. Modern 2CBH round-trip + byte 0x84 flags check + CbhToScid5Converter.
            Path twoCbhPath = tmpDir.resolve("modern.2cbh");
            TwoCbhChessDatabase twoCbh = new TwoCbhChessDatabase();
            twoCbh.createNew(twoCbhPath.toString());
            GameInfo twoInfo = twoCbh.appendGame(sample);
            Game twoLoaded = twoCbh.loadGame(twoInfo);
            verifySampleGameStructure(twoLoaded, "2CBH multi-color round-trip");
            twoCbh.close();

            byte[] twoCbhBytes = Files.readAllBytes(twoCbhPath);
            int twoCbhFlags = twoCbhBytes[192 + 0x84] & 0xFF;
            assertEquals(0x34, twoCbhFlags, "2CBH record byte 0x84 flags (text|squares|arrows)");

            Path fromTwoSi5 = tmpDir.resolve("from_2cbh.si5");
            CbhToScid5Converter.convert(twoCbhPath, fromTwoSi5, null);
            Scid5ChessDatabase si5FromTwo = new Scid5ChessDatabase(fromTwoSi5.toString());
            si5FromTwo.scanGames();
            verifySampleGameStructure(si5FromTwo.loadGame(si5FromTwo.getIndex().get(0)),
                    "CbhToScid5Converter modern 2CBH");
            si5FromTwo.close();
        } catch (IOException e) {
            throw new AssertionError(e);
        } finally {
            deleteDirQuietly(tmpDir);
        }
    }

    private static void crossFormatChainTest() {
        Path tmpDir = createTempDir("markup-chain");
        try {
            Game original = buildSampleGame();

            // PGN -> SI5 -> CBH -> 2CBH -> PGN
            Path pgn1Path = tmpDir.resolve("step1.pgn");
            PgnChessDatabase pgn1 = new PgnChessDatabase();
            pgn1.createNew(pgn1Path.toString());
            pgn1.appendGame(original);

            Path si5Path = tmpDir.resolve("step2.si5");
            Scid5ChessDatabase si5 = new Scid5ChessDatabase();
            si5.createNew(si5Path.toString());
            si5.importGames(pgn1, pgn1.getIndex(), null);

            Path cbhPath = tmpDir.resolve("step3.cbh");
            CbhChessDatabase cbh = new CbhChessDatabase();
            cbh.createNew(cbhPath.toString());
            cbh.importGames(si5, si5.getIndex(), null);

            Path twoCbhPath = tmpDir.resolve("step4.2cbh");
            TwoCbhChessDatabase twoCbh = new TwoCbhChessDatabase();
            twoCbh.createNew(twoCbhPath.toString());
            twoCbh.importGames(cbh, cbh.getIndex(), null);

            Path pgn2Path = tmpDir.resolve("step5.pgn");
            PgnChessDatabase pgn2 = new PgnChessDatabase();
            pgn2.createNew(pgn2Path.toString());
            pgn2.importGames(twoCbh, twoCbh.getIndex(), null);

            Game finalGame = pgn2.loadGame(pgn2.getIndex().get(0));
            verifySampleGameStructure(finalGame, "PGN->SI5->CBH->2CBH->PGN chain");

            pgn1.close();
            si5.close();
            cbh.close();
            twoCbh.close();
            pgn2.close();
        } catch (IOException e) {
            throw new AssertionError(e);
        } finally {
            deleteDirQuietly(tmpDir);
        }
    }

    private static void realChessBaseFixturesTest() {
        Path realCbh = Path.of("cb_color", "New Database.cbh");
        Path realTwoCbh = Path.of("cb_color", "New Database.2cbh");
        if (!Files.exists(realCbh) || !Files.exists(realTwoCbh)) {
            return;
        }

        try {
            CbhChessDatabase cbh = new CbhChessDatabase(realCbh.toString());
            cbh.scanGames();
            assertEquals(1, cbh.getIndex().size(), "Real CBH has 1 game");
            Game gCbh = cbh.loadGame(cbh.getIndex().get(0));
            verifyRealCbFixture(gCbh, "Real ChessBase .cbh");
            cbh.close();

            TwoCbhChessDatabase twoCbh = new TwoCbhChessDatabase(realTwoCbh.toString());
            twoCbh.scanGames();
            assertEquals(1, twoCbh.getIndex().size(), "Real 2CBH has 1 game");
            Game gTwo = twoCbh.loadGame(twoCbh.getIndex().get(0));
            verifyRealCbFixture(gTwo, "Real ChessBase .2cbh");
            twoCbh.close();

            // Also verify direct converter on both real fixtures.
            Path tmpDir = createTempDir("real-cb-conv");
            try {
                Path si5A = tmpDir.resolve("real_cbh.si5");
                CbhToScid5Converter.convert(realCbh, si5A, null);
                Scid5ChessDatabase dbA = new Scid5ChessDatabase(si5A.toString());
                dbA.scanGames();
                verifyRealCbFixture(dbA.loadGame(dbA.getIndex().get(0)), "Real .cbh -> .si5");
                dbA.close();

                Path si5B = tmpDir.resolve("real_2cbh.si5");
                CbhToScid5Converter.convert(realTwoCbh, si5B, null);
                Scid5ChessDatabase dbB = new Scid5ChessDatabase(si5B.toString());
                dbB.scanGames();
                verifyRealCbFixture(dbB.loadGame(dbB.getIndex().get(0)), "Real .2cbh -> .si5");
                dbB.close();
            } finally {
                deleteDirQuietly(tmpDir);
            }
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static void verifyRealCbFixture(Game g, String label) {
        GameNode root = g.getRootNode();
        assertEquals("Test comment BEFORE 1.e4", root.getComment(), label + " root comment");
        assertEquals(0, root.getArrows().size(), label + " root has no arrows");
        assertEquals(0, root.getColoredFields().size(), label + " root has no squares");

        GameNode e4 = root.getVariation(0);
        assertEquals("e4", e4.getSan(), label + " move 1 SAN");
        assertEquals("Test comment AFTER 1.e4", e4.getComment(), label + " e4 comment");
        assertEquals(1, e4.getArrows().size(), label + " e4 arrow count");
        assertHasArrow(e4, 5, 1, 5, 3, BoardMarkupColor.BLUE, label + " e4 Blue f2->f4");
        assertEquals(0, e4.getColoredFields().size(), label + " e4 square count");

        GameNode c5 = e4.getVariation(0);
        assertEquals("c5", c5.getSan(), label + " move 2 SAN");
        assertEquals(2, c5.getArrows().size(), label + " c5 arrow count");
        assertHasArrow(c5, 3, 1, 3, 3, BoardMarkupColor.GREEN, label + " c5 Green d2->d4");
        assertHasArrow(c5, 7, 2, 5, 4, BoardMarkupColor.YELLOW, label + " c5 Yellow h3->f5");
        assertEquals(3, c5.getColoredFields().size(), label + " c5 square count");
        assertHasField(c5, 1, 4, BoardMarkupColor.RED, label + " c5 Red b5");
        assertHasField(c5, 2, 2, BoardMarkupColor.GREEN, label + " c5 Green c3");
        assertHasField(c5, 3, 4, BoardMarkupColor.YELLOW, label + " c5 Yellow d5");
    }

    private static Game buildSampleGame() {
        Game g = new Game();
        g.getRootNode().setBoard(new Board(true));
        g.setHeader("Event", "Markup Test");
        g.setHeader("Site", "Test");
        g.setHeader("Date", "2026.12.20");
        g.setHeader("Round", "1");
        g.setHeader("White", "Alpha");
        g.setHeader("Black", "Beta");
        g.setHeader("Result", "1-0");
        g.setResult(CONSTANTS.RES_WHITE_WINS);

        GameNode root = g.getRootNode();
        root.setComment("Root intro");
        root.putColoredField(new ColoredField(0, 0, BoardMarkupColor.YELLOW));

        g.applyMove(new Move("e2e4"));
        GameNode e4 = g.getCurrentNode();
        e4.setComment("[%clk 0:05:00] After e4");
        e4.putArrow(new Arrow(5, 1, 5, 3, BoardMarkupColor.BLUE));

        g.applyMove(new Move("c7c5"));
        GameNode c5 = g.getCurrentNode();
        c5.putColoredField(new ColoredField(1, 4, BoardMarkupColor.RED));
        c5.putColoredField(new ColoredField(2, 2, BoardMarkupColor.GREEN));
        c5.putColoredField(new ColoredField(3, 4, BoardMarkupColor.YELLOW));
        c5.putArrow(new Arrow(3, 1, 3, 3, BoardMarkupColor.GREEN));
        c5.putArrow(new Arrow(7, 2, 5, 4, BoardMarkupColor.YELLOW));

        // Sideline 1... e5 with shapes only (empty prose comment).
        g.setCurrent(e4);
        g.applyMove(new Move("e7e5"));
        g.getCurrentNode().putColoredField(new ColoredField(4, 4, BoardMarkupColor.RED));

        return g;
    }

    private static void verifySampleGameStructure(Game g, String label) {
        GameNode root = g.getRootNode();
        assertEquals("Root intro", root.getComment(), label + " root comment");
        assertEquals(1, root.getColoredFields().size(), label + " root squares");
        assertHasField(root, 0, 0, BoardMarkupColor.YELLOW, label + " root Ya1");

        GameNode e4 = root.getVariation(0);
        assertEquals("[%clk 0:05:00] After e4", e4.getComment(), label + " e4 comment");
        assertEquals(1, e4.getArrows().size(), label + " e4 arrows");
        assertHasArrow(e4, 5, 1, 5, 3, BoardMarkupColor.BLUE, label + " e4 Bf2f4");

        GameNode c5 = e4.getVariation(0);
        assertEquals("", c5.getComment(), label + " c5 comment empty");
        assertEquals(3, c5.getColoredFields().size(), label + " c5 squares");
        assertHasField(c5, 1, 4, BoardMarkupColor.RED, label + " c5 Rb5");
        assertHasField(c5, 2, 2, BoardMarkupColor.GREEN, label + " c5 Gc3");
        assertHasField(c5, 3, 4, BoardMarkupColor.YELLOW, label + " c5 Yd5");
        assertEquals(2, c5.getArrows().size(), label + " c5 arrows");
        assertHasArrow(c5, 3, 1, 3, 3, BoardMarkupColor.GREEN, label + " c5 Gd2d4");
        assertHasArrow(c5, 7, 2, 5, 4, BoardMarkupColor.YELLOW, label + " c5 Yh3f5");

        GameNode varE5 = e4.getVariation(1);
        assertEquals("", varE5.getComment(), label + " var e5 comment empty");
        assertEquals(1, varE5.getColoredFields().size(), label + " var e5 squares");
        assertHasField(varE5, 4, 4, BoardMarkupColor.RED, label + " var e5 Re5");
    }

    private static void assertHasField(GameNode node, int x, int y, BoardMarkupColor color, String msg) {
        ColoredField expected = new ColoredField(x, y, color);
        if (!node.getColoredFields().contains(expected)) {
            throw new AssertionError(msg + ": expected " + color + "(" + x + "," + y + ") in "
                    + formatFields(node.getColoredFields()));
        }
    }

    private static void assertHasArrow(GameNode node, int fx, int fy, int tx, int ty,
                                       BoardMarkupColor color, String msg) {
        Arrow expected = new Arrow(fx, fy, tx, ty, color);
        if (!node.getArrows().contains(expected)) {
            throw new AssertionError(msg + ": expected " + color + "(" + fx + "," + fy + "->" + tx + "," + ty
                    + ") in " + formatArrows(node.getArrows()));
        }
    }

    private static String formatFields(List<ColoredField> list) {
        ArrayList<String> parts = new ArrayList<>();
        for (ColoredField cf : list) {
            parts.add(cf.color + "(" + cf.x + "," + cf.y + ")");
        }
        return parts.toString();
    }

    private static String formatArrows(List<Arrow> list) {
        ArrayList<String> parts = new ArrayList<>();
        for (Arrow a : list) {
            parts.add(a.color + "(" + a.xFrom + "," + a.yFrom + "->" + a.xTo + "," + a.yTo + ")");
        }
        return parts.toString();
    }

    private static void assertEquals(Object expected, Object actual, String msg) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(msg + ": expected <" + expected + "> but was <" + actual + ">");
        }
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError(msg);
        }
    }

    private static Path createTempDir(String prefix) {
        try {
            return Files.createTempDirectory(prefix);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static void deleteDirQuietly(Path dir) {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        try (var stream = Files.walk(dir)) {
            stream.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }
}
