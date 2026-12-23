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

package org.asdfjkl.jfxchess.gui;

import com.formdev.flatlaf.FlatLaf;
import org.asdfjkl.jfxchess.lib.AppVersion;
import org.asdfjkl.jfxchess.lib.Board;
import org.asdfjkl.jfxchess.lib.BoardMarkupColor;
import org.asdfjkl.jfxchess.lib.CONSTANTS;
import org.asdfjkl.jfxchess.lib.ColoredField;
import org.asdfjkl.jfxchess.lib.Game;
import org.asdfjkl.jfxchess.lib.GameInfo;
import org.asdfjkl.jfxchess.lib.GameNode;
import org.asdfjkl.jfxchess.lib.Move;
import org.asdfjkl.jfxchess.lib.PgnReader;
import org.asdfjkl.jfxchess.lib.PolyglotExt;
import org.asdfjkl.jfxchess.lib.Scid5ChessDatabase;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JSpinner;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.event.HyperlinkEvent;
import java.awt.Component;
import java.awt.Container;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.awt.event.ActionListener;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.prefs.Preferences;

/**
 * Fast Tier 1 automated regression tests for UCI options/engines/bots,
 * EngineInfo, Controller_Engine analysis & game-over handling, View_Moves
 * annotations, DialogSetupPosition, isolated Preferences persistence,
 * View_Eval parsing, and bundled classpath resource integrity.
 */
public final class TestGuiAndEngineRegressions {

    private static final String PREFS_NODE_PROPERTY = "jfxchess.prefs.node";
    private static final String OS_NAME_PROPERTY = "os.name";
    private static final String MAC_OS_NAME = "Mac OS X";
    private static final String UNKNOWN_OS_NAME = "FreeBSD";
    private static final String DEFAULT_FONT_KEY = "defaultFont";
    private static final long MAX_MISSING_ENGINE_MS = 400L;

    private TestGuiAndEngineRegressions() {
    }

    public static void runAll() {
        engineOptionAndEngineTest();
        engineInfoAndEvalTest();
        controllerEngineAnalysisAndGameOverTest();
        moveAnnotationsAndSetupDialogTest();
        preferencesPersistenceAndUpgradeTest();
        pasteParsingAndResourceIntegrityTest();
        lookAndFeelResolutionTest();
        System.out.println("TestGuiAndEngineRegressions: ALL PASSED");
    }

    public static void engineOptionAndEngineTest() {
        System.out.println("TEST: EngineOption (all 5 types + Gaviota regression), Engine serialization, and BotEngines");

        // 1. Spin option + "default" inside option name (Gaviota regression)
        EngineOption spin = new EngineOption();
        assertTrue(spin.parseUciOptionString("option name Hash type spin default 16 min 1 max 4096"),
                "Parse spin option");
        assertEquals(EngineOption.EN_OPT_TYPE_SPIN, spin.type, "Spin type");
        assertEquals("Hash", spin.name, "Spin name");
        assertEquals(16, spin.spinDefault, "Spin default");
        assertEquals(1, spin.spinMin, "Spin min");
        assertEquals(4096, spin.spinMax, "Spin max");
        assertTrue(!spin.isNotDefault(), "Fresh spin is default");
        spin.spinValue = 256;
        assertTrue(spin.isNotDefault(), "Modified spin is not default");
        assertEquals("setoption name Hash value 256", spin.toUciCommand(), "Spin UCI command");

        EngineOption gaviota = new EngineOption();
        assertTrue(gaviota.parseUciOptionString("option name Gaviota default cache type spin default 8 min 1 max 64"),
                "Parse option containing word 'default' in name");
        assertEquals("Gaviota default cache", gaviota.name, "Option name containing 'default'");
        assertEquals(8, gaviota.spinDefault, "Spin default after 'type'");

        // 2. Check option
        EngineOption check = new EngineOption();
        assertTrue(check.parseUciOptionString("option name Ponder type check default false"),
                "Parse check option");
        assertEquals(EngineOption.EN_OPT_TYPE_CHECK, check.type, "Check type");
        check.checkStatusValue = true;
        assertTrue(check.isNotDefault(), "Modified check is not default");
        assertEquals("setoption name Ponder value true", check.toUciCommand(), "Check UCI command");

        // 3. Regression B1: Combo option must have EN_OPT_TYPE_COMBO (not STRING)
        EngineOption combo = new EngineOption();
        assertTrue(combo.parseUciOptionString("option name Style type combo default Normal var Solid var Normal var Risky"),
                "Parse combo option");
        assertEquals(EngineOption.EN_OPT_TYPE_COMBO, combo.type, "Combo type must be EN_OPT_TYPE_COMBO");
        assertEquals("Normal", combo.comboDefault, "Combo default");
        assertEquals(3, combo.comboValues.size(), "Combo values count");
        assertTrue(!combo.isNotDefault(), "Fresh combo is default");
        combo.comboValue = "Risky";
        assertTrue(combo.isNotDefault(), "Modified combo is not default");
        assertEquals("setoption name Style value Risky", combo.toUciCommand(), "Combo UCI command");

        // 4. Regression B1: String option preserves stringDefault across serialization
        EngineOption str = new EngineOption();
        assertTrue(str.parseUciOptionString("option name SyzygyPath type string default <empty>"),
                "Parse string option");
        assertEquals(EngineOption.EN_OPT_TYPE_STRING, str.type, "String type");
        str.stringValue = "/tablebases";
        assertTrue(str.isNotDefault(), "Modified string is not default");
        assertEquals("setoption name SyzygyPath value /tablebases", str.toUciCommand(), "String UCI command");

        // 5. Button option + resetToDefault + makeCopy
        EngineOption btn = new EngineOption();
        assertTrue(btn.parseUciOptionString("option name Clear Hash type button"),
                "Parse button option");
        assertEquals(EngineOption.EN_OPT_TYPE_BUTTON, btn.type, "Button type");
        assertEquals("setoption name Clear Hash", btn.toUciCommand(), "Button UCI command");

        EngineOption comboCopy = combo.makeCopy();
        comboCopy.resetToDefault();
        assertEquals("Normal", comboCopy.comboValue, "resetToDefault restores comboDefault");
        assertEquals("Risky", combo.comboValue, "makeCopy keeps original unchanged");

        // 6. Engine writeToString / restoreFromString round-trip & MultiPV clamping
        Engine eng = new Engine();
        eng.setName("CustomFish");
        eng.setPath("/engines/customfish");
        eng.addEngineOption(spin);
        eng.addEngineOption(check);
        eng.addEngineOption(combo);
        eng.addEngineOption(str);

        EngineOption mpv = new EngineOption();
        mpv.parseUciOptionString("option name MultiPV type spin default 1 min 1 max 500");
        eng.addEngineOption(mpv);
        assertEquals(Model_JFXChess.MAX_PV, eng.getMaxMultiPV(), "MultiPV max clamped to MAX_PV");

        String serialized = eng.writeToString();
        Engine restored = new Engine();
        restored.restoreFromString(serialized);
        assertEquals("CustomFish", restored.getName(), "Restored engine name");
        assertEquals("/engines/customfish", restored.getPath(), "Restored engine path");
        assertEquals(5, restored.options.size(), "Restored options count");
        assertEquals(256, restored.options.get(0).spinValue, "Restored spin value");
        assertTrue(restored.options.get(0).isNotDefault(), "Restored spin keeps non-default status");
        assertEquals(EngineOption.EN_OPT_TYPE_COMBO, restored.options.get(2).type, "Restored combo type");
        assertEquals("Risky", restored.options.get(2).comboValue, "Restored combo value");
        assertTrue(restored.options.get(2).isNotDefault(), "Restored combo keeps non-default status");
        assertEquals("/tablebases", restored.options.get(3).stringValue, "Restored string value");
        assertTrue(restored.options.get(3).isNotDefault(), "Restored string keeps non-default status");

        // Deep copy isolation
        Engine copy = restored.makeCopy();
        copy.setMultiPV(4);
        assertEquals(1, restored.getMultiPV(), "Engine.makeCopy must not share option instances");

        // 6b. Regression H05 (T50): escaped delimiters, trailing empty string option, legacy & corrupt spin
        Engine specialEng = new Engine();
        specialEng.setName("Fast|Fish\\v2\\");
        specialEng.setPath("C:\\Engines\\Fast|Fish\\sf.exe");

        EngineOption specialSpin = new EngineOption();
        specialSpin.parseUciOptionString("option name Hash type spin default 16 min 1 max 4096");
        specialSpin.spinValue = 128;
        specialEng.addEngineOption(specialSpin);

        EngineOption evalFile = new EngineOption();
        evalFile.parseUciOptionString("option name EvalFile type string default nn.nnue");
        evalFile.stringValue = "C:\\nets\\a|b\\net.nnue";
        specialEng.addEngineOption(evalFile);

        EngineOption specialCombo = new EngineOption();
        specialCombo.parseUciOptionString("option name Mode type combo default Normal var Normal");
        specialCombo.comboValue = "A|B\\C";
        specialEng.addEngineOption(specialCombo);

        EngineOption trailingEmptyStr = new EngineOption();
        trailingEmptyStr.parseUciOptionString("option name SyzygyPath type string default <empty>");
        trailingEmptyStr.stringValue = "";
        specialEng.addEngineOption(trailingEmptyStr);

        Engine restoredSpecial = new Engine();
        restoredSpecial.restoreFromString(specialEng.writeToString());
        assertEquals("Fast|Fish\\v2\\", restoredSpecial.getName(), "Escaped name round-trip");
        assertEquals("C:\\Engines\\Fast|Fish\\sf.exe", restoredSpecial.getPath(), "Escaped path round-trip");
        assertEquals(4, restoredSpecial.options.size(), "Trailing empty option must be preserved");
        assertEquals(128, restoredSpecial.options.get(0).spinValue, "Spin value after escaped tokens");
        assertEquals("C:\\nets\\a|b\\net.nnue", restoredSpecial.options.get(1).stringValue,
                "Escaped string option value round-trip");
        assertEquals("A|B\\C", restoredSpecial.options.get(2).comboValue,
                "Escaped combo option value round-trip");
        assertEquals("SyzygyPath", restoredSpecial.options.get(3).name, "Trailing option name preserved");
        assertEquals("", restoredSpecial.options.get(3).stringValue, "Trailing empty string option preserved");
        assertTrue(restoredSpecial.options.get(3).isNotDefault(), "Empty SyzygyPath differs from <empty>");

        // Legacy unescaped string with Windows backslashes remains backward-compatible
        Engine legacyRestored = new Engine();
        legacyRestored.restoreFromString(
                "LegacyFish|C:\\Engines\\sf.exe|option name Hash type spin default 16 min 1 max 4096|64"
                        + "|option name SyzygyPath type string default <empty>|C:\\tb\\345");
        assertEquals("LegacyFish", legacyRestored.getName(), "Legacy engine name");
        assertEquals("C:\\Engines\\sf.exe", legacyRestored.getPath(), "Legacy Windows path preserved");
        assertEquals(2, legacyRestored.options.size(), "Legacy options count");
        assertEquals(64, legacyRestored.options.get(0).spinValue, "Legacy spin value");
        assertEquals("C:\\tb\\345", legacyRestored.options.get(1).stringValue, "Legacy Windows option path");

        // Corrupt or empty spin tokens fall back to spinDefault without throwing
        Engine corruptRestored = new Engine();
        corruptRestored.restoreFromString(
                "CorruptEng|/bin/eng|option name Hash type spin default 32 min 1 max 4096|not_a_number"
                        + "|option name Threads type spin default 4 min 1 max 64|");
        assertEquals(2, corruptRestored.options.size(), "Corrupt spin options still parsed");
        assertEquals(32, corruptRestored.options.get(0).spinValue,
                "Non-numeric spin token falls back to spinDefault");
        assertEquals(4, corruptRestored.options.get(1).spinValue,
                "Trailing empty spin token falls back to spinDefault");

        // 6c. Regression H04 (T51): Engine UUID identity, catalog Threads/MultiPV sync, DialogEngines guards
        verifyEngineIdentityAndSync();
        verifyDialogEnginesGuards();

        // 7. BotEngines: 10 bots, all options non-default (commit 771b751), portraits exist & decode
        ArrayList<BotEngine> bots = BotEngines.createEngines("dummy_sf5");
        assertEquals(10, bots.size(), "Expected 10 bots");
        for (BotEngine bot : bots) {
            assertTrue(bot.getName() != null && !bot.getName().isBlank(), "Bot name present");
            assertTrue(bot.getElo() != null && !bot.getElo().isBlank(), "Bot Elo present");
            assertTrue(bot.getBio() != null && !bot.getBio().isBlank(), "Bot bio present");
            assertTrue(!bot.options.isEmpty(), "Bot has UCI options: " + bot.getName());
            for (EngineOption opt : bot.options) {
                assertTrue(opt.isNotDefault(),
                        "Bot option must differ from default so it is sent via UCI: "
                                + bot.getName() + " / " + opt.name);
            }
        }
        java.awt.image.BufferedImage firstPortrait = bots.get(0).getImage();
        assertTrue(firstPortrait != null && firstPortrait.getWidth() > 0,
                "First bot portrait must decode cleanly");
        String[] botPortraits = {
            "bots/01_Benny_the_Beginner.png",
            "bots/02_Lila_the_Learner.png",
            "bots/03_Captain_Castle.png",
            "bots/04_Zara_the_Zippy.png",
            "bots/05_Gregory_the_Grinder.png",
            "bots/06_Mira_the_Magician.png",
            "bots/07_Sylvia_the_Strategist.png",
            "bots/08_Victor_the_Viking.png",
            "bots/09_Helena_the_Huntress.png",
            "bots/10_The_Chess_Sorcerer.png"
        };
        ClassLoader cl = TestGuiAndEngineRegressions.class.getClassLoader();
        for (String portraitRes : botPortraits) {
            assertTrue(cl.getResource(portraitRes) != null, "Missing bot portrait resource: " + portraitRes);
        }
    }

    public static void engineInfoAndEvalTest() {
        System.out.println("TEST: EngineInfo UCI parsing, sign flip, MultiPV, clear(), and View_Eval.extractFloat");

        EngineInfo info = new EngineInfo();
        info.nrPvLines = 2;

        // White to move after 1. e4 e5
        info.setFen("position startpos moves e2e4 e7e5");
        assertEquals(CONSTANTS.WHITE, info.turn, "Turn after 1.e4 e5 is White");
        assertEquals(2, info.fullMoveNumber, "Fullmove after 1.e4 e5 is 2");
        assertTrue(info.zobrist != 0L, "Zobrist computed");

        info.update("info depth 18 seldepth 24 multipv 1 score cp 45 nps 500000 pv g1f3 b8c6 f1b5");
        info.update("info depth 18 seldepth 24 multipv 2 score cp 20 nps 500000 pv f1c4 g8f6");
        String htmlWhite = info.toHtml();
        assertTrue(htmlWhite.contains("(0.45)"), "PV1 White score (0.45): " + htmlWhite);
        assertTrue(htmlWhite.contains("2. Nf3 Nc6 3. Bb5"), "PV1 SAN conversion: " + htmlWhite);
        assertTrue(htmlWhite.contains("(0.20)"), "PV2 White score (0.20): " + htmlWhite);
        assertTrue(htmlWhite.contains("2. Bc4 Nf6"), "PV2 SAN conversion: " + htmlWhite);

        // Shorter prefix PV ignored while longer line is active
        info.update("info depth 19 multipv 1 score cp 50 pv g1f3");
        assertTrue(info.pvSan.get(0).contains("Bb5"), "Shorter prefix PV must not overwrite full PV");

        // Regression B2: clear() MUST reset pvUci so a new shorter PV is accepted
        info.clear();
        assertEquals("", info.pvUci.get(0), "clear() must reset pvUci");
        info.setFen("position startpos moves e2e4 e7e5");
        info.update("info depth 10 multipv 1 score cp 30 pv g1f3");
        assertTrue(info.pvSan.get(0).contains("2. Nf3"), "PV after clear() must not be suppressed");

        // Black to move: engine cp & mate scores must flip sign for White-perspective display
        info.clear();
        info.nrPvLines = 1;
        info.setFen("position fen 4k3/8/q7/8/8/8/8/4K3 b - - 0 40");
        assertEquals(CONSTANTS.BLACK, info.turn, "Custom FEN turn is Black");
        info.update("info depth 12 multipv 1 score cp 250 pv a6a4");
        assertEquals(-250, info.score.get(0), "Black +250cp flips to -250 from White view");
        assertTrue(info.toHtml().contains("(-2.50)"), "HTML displays (-2.50)");

        info.update("info depth 12 multipv 1 score mate 2 pv a6a4");
        assertTrue(info.seesMate.get(0), "Mate detected");
        assertTrue(info.toHtml().contains("(#-2)"), "Black mate-in-2 flips to (#-2): " + info.toHtml());

        // View_Eval score extraction
        Model_JFXChess model = new Model_JFXChess();
        View_Eval evalView = new View_Eval(model, 6.0f);
        assertTrue(Math.abs(evalView.extractFloat("<td>(1.45) 1. e4</td>") - 1.45f) < 0.001f, "Positive float");
        assertTrue(Math.abs(evalView.extractFloat("<td>(-2.30) 1... c5</td>") - (-2.30f)) < 0.001f, "Negative float");
        assertEquals(0.0f, evalView.extractFloat("<td>(#3) 1. Qh7#</td>"), "Mate string does not throw");
        assertEquals(0.0f, evalView.extractFloat("no parens"), "Malformed string returns 0");
    }

    public static void controllerEngineAnalysisAndGameOverTest() {
        System.out.println("TEST: Controller_Engine full-game analysis, game-over detection, and fast missing-engine fail");

        Model_JFXChess model = new Model_JFXChess();
        Workspace ws = new Workspace();
        model.setWorkspace(ws);
        model.extBook = new PolyglotExt();
        Controller_Engine ctrl = new Controller_Engine(model);

        // 1. Regression B6: restartEngine with missing/blank binary must return fast (no 1500ms spin)
        Game fastGame = new Game();
        fastGame.getRootNode().setBoard(new Board(true));
        GameSession fastSession = ws.createSession(fastGame);
        model.setGameSession(fastSession);

        Engine missingEng = new Engine();
        missingEng.setName("MissingEngine");
        missingEng.setPath(Path.of("nonexistent_dir", "missing_engine.exe").toAbsolutePath().toString());

        long startMs = System.currentTimeMillis();
        ctrl.restartEngine(fastSession, missingEng);
        long elapsedMs = System.currentTimeMillis() - startMs;
        assertTrue(elapsedMs < MAX_MISSING_ENGINE_MS,
                "restartEngine on missing binary took " + elapsedMs + " ms (expected < " + MAX_MISSING_ENGINE_MS + ")");

        // 2. Synthetic Full Game Analysis (blunder + missed mate + moved into mate)
        // Use 5 plies so parent of ply 4 is ply 3 (not root -> avoids modal JOptionPane).
        Game gaSeed = new Game();
        gaSeed.getRootNode().setBoard(new Board(true));
        for (String uci : new String[]{ "a2a3", "a7a6", "b2b3", "b7b6", "h2h4" }) {
            gaSeed.applyMove(new Move(uci));
        }
        GameSession gaSession = ws.createSession(gaSeed);
        Game gaGame = gaSession.getGame();
        gaGame.goToLeaf();
        model.setGameSession(gaSession);
        model.setGameAnalysisForPlayer(Model_JFXChess.BOTH_PLAYERS);
        model.setGameAnalysisThreshold(0.5);
        gaSession.setMode(Model_JFXChess.MODE_GAME_ANALYSIS);

        // Leaf node (after 3. h4): eval drops to -1.50 (-150 cp)
        GameNode leafNode = gaGame.getCurrentNode();
        ctrl.handleBestMove(gaSession,
                "BESTMOVE|h7h5|-150|h7h5|false|0|" + leafNode.getBoard().getZobrist());

        // Now at ply 4 (after 2... b6, White to move): best move was e2e4 (+0.40 = 40 cp) -> diff 190 cp >= 50 cp
        GameNode ply4Node = gaGame.getCurrentNode();
        assertEquals(leafNode.getParent(), ply4Node, "Analysis stepped back to parent");
        ctrl.handleBestMove(gaSession,
                "BESTMOVE|e2e4|40|e2e4 e7e5|false|0|" + ply4Node.getBoard().getZobrist());

        assertEquals(2, ply4Node.getVariations().size(), "Blunder must insert best PV sideline");
        assertEquals("e4", ply4Node.getVariation(1).getSan(), "Inserted sideline move is e4");
        assertEquals("-1.50", ply4Node.getVariation(0).getComment(), "Mainline blunder eval comment");
        assertEquals("0.40", ply4Node.getVariation(1).getComment(), "Sideline best eval comment");

        // Now at ply 3 (after 2. b3, Black to move): missed mate case (currentIsMate=true, childIsMate=false)
        GameNode ply3Node = gaGame.getCurrentNode();
        ctrl.handleBestMove(gaSession,
                "BESTMOVE|e7e5|0|e7e5|true|3|" + ply3Node.getBoard().getZobrist());
        assertEquals(2, ply3Node.getVariations().size(), "Missed mate must insert PV sideline");
        assertEquals("#-3", ply3Node.getVariation(1).getComment(), "Black missed mate comment #-3");

        // 3. Game-over auto-termination & result assignment in PLAY modes (mainFrameRef == null -> no dialog)
        assertGameOverResult(model, ws, ctrl,
                new Board("rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR w KQkq - 1 3"),
                Model_JFXChess.MODE_PLAY_WHITE, CONSTANTS.RES_BLACK_WINS, "White checkmated -> 0-1");

        assertGameOverResult(model, ws, ctrl,
                new Board("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1"),
                Model_JFXChess.MODE_PLAY_WHITE, CONSTANTS.RES_DRAW, "Stalemate -> draw");

        assertGameOverResult(model, ws, ctrl,
                new Board("4k3/8/8/8/8/8/4N3/4K3 w - - 0 1"),
                Model_JFXChess.MODE_PLAY_BLACK, CONSTANTS.RES_DRAW, "Insufficient material -> draw");

        // Threefold repetition auto-termination
        Game repSeed = new Game();
        repSeed.getRootNode().setBoard(new Board(true));
        String[] repCycle = { "g1f3", "g8f6", "f3g1", "f6g8", "g1f3", "g8f6", "f3g1", "f6g8" };
        for (String uci : repCycle) {
            repSeed.applyMove(new Move(uci));
        }
        GameSession repSess = ws.createSession(repSeed);
        Game repGame = repSess.getGame();
        repGame.goToLeaf();
        model.setGameSession(repSess);
        repSess.setMode(Model_JFXChess.MODE_PLAY_WHITE);
        ctrl.handleNewBoardPosition(repSess);
        assertEquals(Model_JFXChess.MODE_ENTER_MOVES, repSess.getMode(), "3-fold switches to ENTER_MOVES");
        assertEquals(CONSTANTS.RES_DRAW, repGame.getResult(), "3-fold sets RES_DRAW");

        for (GameSession s : new ArrayList<>(ws.getSessions())) {
            s.close();
        }
    }

    public static void moveAnnotationsAndSetupDialogTest() {
        System.out.println("TEST: Result header sync, View_Moves Unclear NAG (B4), and DialogSetupPosition (B5)");

        Model_JFXChess model = new Model_JFXChess();
        Workspace ws = new Workspace();
        model.setWorkspace(ws);
        Game seed = new Game();
        seed.getRootNode().setBoard(new Board(true));
        seed.applyMove(new Move("e2e4"));
        GameSession session = ws.createSession(seed);
        Game game = session.getGame();
        game.goToLeaf();
        model.setGameSession(session);

        // 1. setPgnHeaders syncs Result tag <-> Game.result (commit 607c399 regression)
        HashMap<String, String> headers = new HashMap<>(game.getPgnHeaders());
        headers.put("Result", "1-0");
        model.setPgnHeaders(headers);
        assertEquals(CONSTANTS.RES_WHITE_WINS, game.getResult(), "Result 1-0 synced");

        headers.put("Result", "0-1");
        model.setPgnHeaders(headers);
        assertEquals(CONSTANTS.RES_BLACK_WINS, game.getResult(), "Result 0-1 synced");

        headers.put("Result", "1/2-1/2");
        model.setPgnHeaders(headers);
        assertEquals(CONSTANTS.RES_DRAW, game.getResult(), "Result 1/2-1/2 synced");

        headers.put("Result", "*");
        model.setPgnHeaders(headers);
        assertEquals(CONSTANTS.RES_UNDEF, game.getResult(), "Result * synced");

        // 2. Regression B4: View_Moves "∞ Unclear" wires NAG_UNCLEAR_POSITION (13), not NAG_DRAWISH_POSITION (10)
        int e4Id = game.getCurrentNode().getId();
        Controller_UI ctrlUI = new Controller_UI(model);
        Controller_Board ctrlBoard = new Controller_Board(model, session);

        try {
            SwingUtilities.invokeAndWait(() -> {
                View_Moves viewMoves = new View_Moves(model, session, ctrlUI, ctrlBoard);
                JPopupMenu menu = viewMoves.buildContextMenu(e4Id);
                JMenu posMenu = findSubMenu(menu, "Position Annotation");
                assertTrue(posMenu != null, "Position Annotation submenu must exist");

                JMenuItem unclearItem = findMenuItem(posMenu, "\u221E Unclear");
                JMenuItem equalItem = findMenuItem(posMenu, "= Equal");
                assertTrue(unclearItem != null && equalItem != null, "Unclear and Equal menu items must exist");

                unclearItem.doClick();
                assertTrue(game.getCurrentNode().getNags().contains(CONSTANTS.NAG_UNCLEAR_POSITION),
                        "Clicking 'Unclear' must add NAG_UNCLEAR_POSITION (13), got: "
                                + game.getCurrentNode().getNags());
                assertTrue(!game.getCurrentNode().getNags().contains(CONSTANTS.NAG_DRAWISH_POSITION),
                        "Clicking 'Unclear' must NOT add NAG_DRAWISH_POSITION (10)");

                equalItem.doClick();
                assertTrue(game.getCurrentNode().getNags().contains(CONSTANTS.NAG_DRAWISH_POSITION),
                        "Clicking 'Equal' must add NAG_DRAWISH_POSITION (10)");

                // Verify Remove Board Markings preserves prose & NAGs
                game.getCurrentNode().putColoredField(new ColoredField(4, 3, BoardMarkupColor.GREEN));
                JMenuItem clearMarkings = findMenuItem(menu, "Remove Board Markings");
                assertTrue(clearMarkings != null, "Remove Board Markings menu item must exist");
                clearMarkings.doClick();
                assertEquals(0, game.getCurrentNode().getColoredFields().size(), "Board markings cleared");
                assertTrue(game.getCurrentNode().getNags().contains(CONSTANTS.NAG_DRAWISH_POSITION),
                        "Clearing board markings must preserve NAGs");

                // Regression H23.6: View_Moves hyperlink and right-click handlers must ignore non-node hrefs
                int rootId = game.getRootNode().getId();
                game.setCurrent(game.getRootNode());
                String[] invalidHrefs = { "x", "", "#", "#abc", "#-1", "#999999999999999",
                        "https://example.com#" + e4Id, null };
                for (String badHref : invalidHrefs) {
                    HyperlinkEvent badEvt = new HyperlinkEvent(
                            viewMoves, HyperlinkEvent.EventType.ACTIVATED, null, badHref);
                    viewMoves.onLinkClick(badEvt);
                    assertEquals(rootId, game.getCurrentNode().getId(),
                            "Invalid href '" + badHref + "' must not navigate");
                }

                HyperlinkEvent validEvt = new HyperlinkEvent(
                        viewMoves, HyperlinkEvent.EventType.ACTIVATED, null, "#" + e4Id);
                viewMoves.onLinkClick(validEvt);
                assertEquals(e4Id, game.getCurrentNode().getId(),
                        "Valid '#<id>' href must navigate to target node");

                game.setCurrent(game.getRootNode());
                viewMoves.setBounds(0, 0, 400, 200);
                viewMoves.setText("<html><body><a href=\"x\">bad</a> <a href=\"#abc\">nan</a></body></html>");
                viewMoves.doLayout();
                try {
                    String rendered = viewMoves.getDocument().getText(0, viewMoves.getDocument().getLength());
                    int badIdx = rendered.indexOf("bad");
                    int nanIdx = rendered.indexOf("nan");
                    assertTrue(badIdx >= 0 && nanIdx >= 0, "Test anchor text must exist in document");

                    for (int idx : new int[]{ badIdx, nanIdx }) {
                        Rectangle2D rect = viewMoves.modelToView2D(idx);
                        assertTrue(rect != null, "Anchor text must lay out to non-null bounds");
                        MouseEvent rightClick = new MouseEvent(
                                viewMoves, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(),
                                InputEvent.BUTTON3_DOWN_MASK,
                                (int) rect.getCenterX(), (int) rect.getCenterY(),
                                1, true, MouseEvent.BUTTON3);
                        viewMoves.dispatchEvent(rightClick);
                    }
                } catch (Exception ex) {
                    throw new AssertionError("Right-click on invalid href must not throw", ex);
                }
                assertEquals(rootId, game.getCurrentNode().getId(),
                        "Right-click on invalid href must not navigate");
            });

            // 3. Regression B5 & Black castling checkboxes (skipped in headless environments)
            if (!GraphicsEnvironment.isHeadless()) {
                SwingUtilities.invokeAndWait(() -> {
                    DialogSetupPosition dlg = new DialogSetupPosition(null, model);
                    try {
                        JButton btnClear = findButton(dlg, "Clear Board");
                        JButton btnInit = findButton(dlg, "Initial Position");
                        JButton btnOk = findButton(dlg, "OK");
                        JCheckBox cbBlack00 = findCheckBox(dlg, "Black 0-0");
                        JCheckBox cbBlack000 = findCheckBox(dlg, "Black 0-0-0");
                        assertTrue(btnClear != null && btnInit != null && btnOk != null,
                                "Setup Position buttons must exist");
                        assertTrue(cbBlack00 != null && cbBlack000 != null,
                                "Black castling checkboxes must exist");

                        btnClear.doClick();
                        assertTrue(!btnOk.isEnabled(),
                                "OK must be disabled after Clear Board (empty board is inconsistent)");

                        btnInit.doClick();
                        assertTrue(btnOk.isEnabled(), "OK must be enabled on Initial Position");

                        // Toggle Black castling rights (commit 976c3dd regression)
                        cbBlack00.doClick();
                        cbBlack000.doClick();
                        Board edited = dlg.getCurrentBoard();
                        assertTrue(!edited.canCastleBlackKing(), "Black 0-0 disabled");
                        assertTrue(!edited.canCastleBlackQueen(), "Black 0-0-0 disabled");
                        assertTrue(edited.canCastleWhiteKing() && edited.canCastleWhiteQueen(),
                                "White castling rights unaffected");
                    } finally {
                        dlg.dispose();
                    }
                });
            }
        } catch (Exception e) {
            throw new AssertionError("moveAnnotationsAndSetupDialogTest failed", e);
        } finally {
            session.close();
        }
    }

    public static void preferencesPersistenceAndUpgradeTest() {
        System.out.println("TEST: Isolated Preferences round-trip, version mismatch fallback, and corrupt-pref recovery");

        String prevProp = System.getProperty(PREFS_NODE_PROPERTY);
        String testNode = "/org/asdfjkl/jfxchess_test/prefs_" + UUID.randomUUID();
        System.setProperty(PREFS_NODE_PROPERTY, testNode);
        Path tempDir = null;

        try {
            tempDir = Files.createTempDirectory("jfxchess_prefs_test_");

            // Create temp opening book and temp SCID5 database
            Path tempBook = tempDir.resolve("custom_book.bin");
            Files.write(tempBook, new byte[18]);

            Path tempScid = tempDir.resolve("prefs_db.si5");
            Scid5ChessDatabase scidDb = new Scid5ChessDatabase();
            scidDb.createNew(tempScid.toString());

            Game g1 = new PgnReader().readGame("[White \"Alice\"]\n[Black \"Bob\"]\n[Result \"1-0\"]\n\n1. e4 e5 1-0\n");
            Game g2 = new PgnReader().readGame("[White \"Carol\"]\n[Black \"Dave\"]\n[Result \"0-1\"]\n\n1. d4 d5 0-1\n");
            GameInfo info1 = scidDb.appendGame(g1);
            GameInfo info2 = scidDb.appendGame(g2);

            // 1. Save full configuration
            Model_JFXChess savedModel = new Model_JFXChess();
            Workspace savedWs = new Workspace();
            savedModel.setWorkspace(savedWs);
            savedModel.setActiveDatabase(scidDb);
            savedModel.setLookAndFeel(Model_JFXChess.THEME_FLATLAF_DARK);
            savedModel.setBoardColor(BoardStyle.STYLE_GREEN);
            savedModel.setPieceStyle(BoardStyle.PIECE_STYLE_USCF);
            savedModel.setFontSizeMoveView(16);
            savedModel.setFontSizeEngineOutput(15);
            savedModel.setDividerLocations(0.62, 0.78);
            savedModel.setDbSidebarWidth(480);
            savedModel.setBook(tempBook.toFile());

            // Add external engine with combo + spin + string options
            Engine ext = new Engine();
            ext.setName("ExtTestEngine");
            ext.setPath("/opt/ext_engine");
            EngineOption optCombo = new EngineOption();
            optCombo.parseUciOptionString("option name Mode type combo default Auto var Auto var Fast");
            optCombo.comboValue = "Fast";
            ext.addEngineOption(optCombo);
            savedModel.engines.add(ext);
            savedModel.activeEngine = ext;

            GameSession s1 = savedWs.createSession(g1);
            s1.setPgnSourceReference(new PgnSourceReference(scidDb.getPath(), info1.getId(), scidDb.getRevision()));
            GameSession s2 = savedWs.createSession(g2);
            s2.setPgnSourceReference(new PgnSourceReference(scidDb.getPath(), info2.getId(), scidDb.getRevision()));
            savedWs.setActiveSession(s2);
            savedModel.setGameSession(s2);
            savedModel.setGameAnalysisThinkTimeSecs(7);
            savedModel.setGameAnalysisThreshold(0.75);

            savedModel.save();

            // 2. Restore and verify complete round-trip
            Model_JFXChess restored = new Model_JFXChess();
            Workspace restoredWs = new Workspace();
            restored.setWorkspace(restoredWs);
            restored.restore();

            try {
                assertEquals(Model_JFXChess.THEME_FLATLAF_DARK, restored.getLookAndFeel(), "Theme restored");
                assertEquals(BoardStyle.STYLE_GREEN, restored.getBoardStyle().getColorStyle(), "Board color restored");
                assertEquals(BoardStyle.PIECE_STYLE_USCF, restored.getBoardStyle().getPieceStyle(), "Piece style restored");
                assertTrue(restored.isUseCustomFontSizeMoveView(), "Custom move font flag restored");
                assertEquals(16, restored.getFontSizeMoveView(), "Custom move font size restored");
                assertTrue(restored.isUseCustomFontSizeEngineOutput(), "Custom engine font flag restored");
                assertEquals(15, restored.getFontSizeEngineOutput(), "Custom engine font size restored");
                assertEquals(7, restored.getGameAnalysisThinkTimeSecs(), "Analysis think time restored");
                assertTrue(Math.abs(restored.getGameAnalysisThreshold() - 0.75) < 0.001, "Analysis threshold restored");
                assertTrue(Math.abs(restored.getHorizontalDividerRatio() - 0.62) < 0.001, "Horizontal ratio restored");
                assertTrue(Math.abs(restored.getVerticalDividerRatio() - 0.78) < 0.001, "Vertical ratio restored");
                assertEquals(480, restored.getDbSidebarWidth(), "Sidebar width restored");
                assertEquals("custom_book.bin", restored.getBookFileName(), "Custom book restored");

                assertEquals(2, restored.engines.size(), "External engine restored");
                assertEquals("ExtTestEngine", restored.activeEngine.getName(), "Active external engine restored");
                assertEquals(EngineOption.EN_OPT_TYPE_COMBO, restored.activeEngine.options.get(0).type,
                        "External engine combo option type restored");
                assertEquals("Fast", restored.activeEngine.options.get(0).comboValue,
                        "External engine combo option value restored");

                assertEquals(2, restoredWs.getSessions().size(), "Both sessions restored");
                assertEquals("Carol", restoredWs.getActiveSession().getGame().getHeader("White"),
                        "Active session index (1) restored");
                assertTrue(restored.getActiveDatabase() != null && restored.getActiveDatabase().isOpen(),
                        "SCID5 DB restored");
                assertTrue(restoredWs.getSessions().get(1).getPgnSourceReference() != null,
                        "Restored session linked to DB");
            } finally {
                if (restored.getActiveDatabase() != null) {
                    restored.getActiveDatabase().close();
                }
            }

            // 3. Upgrade / version mismatch fallback (must not throw or apply stale prefs)
            Preferences rawPrefs = Preferences.userRoot().node(testNode);
            rawPrefs.putInt("modelVersion", AppVersion.PREFS_VERSION - 1);
            Model_JFXChess mismatched = new Model_JFXChess();
            mismatched.setWorkspace(new Workspace());
            mismatched.restorePreferencesAndSessions();
            assertEquals(Model_JFXChess.THEME_FLATLAF_INTELLIJ, mismatched.getLookAndFeel(),
                    "Version mismatch must keep safe default theme");
            assertEquals(1, mismatched.engines.size(), "Version mismatch must not load stale engines");

            // 4. Corrupted / out-of-range preference recovery
            rawPrefs.putInt("modelVersion", AppVersion.PREFS_VERSION);
            rawPrefs.putInt("ACTIVE_ENGINE_IDX", 99);
            rawPrefs.putDouble("DIVIDER_HORIZONTAL_RATIO", -10.0);
            rawPrefs.putDouble("DIVIDER_VERTICAL_RATIO", 50.0);
            rawPrefs.put("EXT_BOOK_PATH_FILE", tempDir.resolve("deleted_book.bin").toString());
            rawPrefs.put("lastOpenDir", tempDir.resolve("missing_dir").toString());
            rawPrefs.put("LAST_DATABASE_PATH", tempDir.resolve("missing_db.si5").toString());

            Model_JFXChess recovered = new Model_JFXChess();
            recovered.setWorkspace(new Workspace());
            recovered.restore();
            assertEquals(CONSTANTS.INTERNAL_ENGINE_NAME, recovered.activeEngine.getName(),
                    "Out-of-range ACTIVE_ENGINE_IDX falls back to internal engine");
            assertTrue(recovered.getHorizontalDividerRatio() >= ScreenGeometry.MIN_DIVIDER_RATIO,
                    "Negative horizontal divider ratio clamped");
            assertTrue(recovered.getVerticalDividerRatio() <= ScreenGeometry.MAX_DIVIDER_RATIO,
                    "Excessive vertical divider ratio clamped");
            assertTrue(recovered.getLastOpenedDirPath() == null, "Missing lastOpenDir ignored");
            assertTrue(recovered.getActiveDatabase() == null, "Missing DB handled cleanly");

            // 5. Regression C05: restorePreferencesAndSessions tolerates null/blank book paths
            rawPrefs.remove("EXT_BOOK_PATH_FILE");
            Model_JFXChess nullJarRestore = new Model_JFXChess() {
                @Override
                public Path getJarPath() {
                    return null;
                }
            };
            nullJarRestore.setWorkspace(new Workspace());
            nullJarRestore.restorePreferencesAndSessions();
            assertEquals("", nullJarRestore.getExtBookPath(), "Null jarPath book path stays empty after restore");

            Model_JFXChess nullBookRestore = new Model_JFXChess() {
                @Override
                public String getExtBookPath() {
                    return null;
                }
            };
            nullBookRestore.setWorkspace(new Workspace());
            nullBookRestore.restorePreferencesAndSessions();
            rawPrefs.put("EXT_BOOK_PATH_FILE", "   ");
            nullBookRestore.restorePreferencesAndSessions();
        } catch (IOException e) {
            throw new AssertionError("preferencesPersistenceAndUpgradeTest failed", e);
        } finally {
            try {
                Preferences.userRoot().node(testNode).removeNode();
            } catch (Exception ignored) {
            }
            if (prevProp == null) {
                System.clearProperty(PREFS_NODE_PROPERTY);
            } else {
                System.setProperty(PREFS_NODE_PROPERTY, prevProp);
            }
            deleteDirQuietly(tempDir);
        }
    }

    public static void pasteParsingAndResourceIntegrityTest() {
        System.out.println("TEST: FEN/PGN paste parsing and bundled classpath asset integrity");

        // 1. FEN vs PGN vs garbage parsing (mirrors Controller_UI.pasteFenOrGame without touching OS clipboard)
        Board parsedFen = new Board("r1bqkbnr/pppp1ppp/2n5/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3");
        assertTrue(parsedFen.isConsistent(), "Valid pasted FEN is consistent");

        Game parsedPgn = new PgnReader().readGame("1. e4 e5 2. Nf3 Nc6 3. Bb5 a6");
        assertTrue(parsedPgn.getRootNode().hasChild(), "Valid pasted PGN has moves");

        Game garbagePgn = new PgnReader().readGame("not a fen or chess game @@@");
        assertTrue(!garbagePgn.getRootNode().hasChild() && garbagePgn.getRootNode().getBoard().isInitialPosition(),
                "Garbage paste leaves empty default game");

        // 2. Verify every required classpath icon, piece SVG, font, and ECO resource exists
        ClassLoader cl = TestGuiAndEngineRegressions.class.getClassLoader();
        String[] requiredResources = {
            "icons/app_icon.png",
            "icons/app_icon@2x.png",
            "icons/app_icon@3x.png",
            "icons/splash.png",
            "icons/splash@2x.png",
            "icons/open_in_new.svg",
            "icons/open_folder.svg",
            "icons/file_save.svg",
            "icons/print.svg",
            "icons/flip3.svg",
            "icons/copy1.svg",
            "icons/copy2.svg",
            "icons/paste.svg",
            "icons/setup_new_position.svg",
            "icons/game_analysis.svg",
            "icons/about.svg",
            "icons/arrow_left_alt.svg",
            "icons/arrow_right_alt.svg",
            "icons/database.svg",
            "icons/edit_game_header_18px.svg",
            "icons/engine_18px.svg",
            "icons/fast_rewind.svg",
            "icons/arrow_back.svg",
            "icons/play_arrow.svg",
            "icons/fast_forward.svg",
            "icons/tab_add.svg",
            "icons/tab_close.svg",
            "icons/tab_scroll_left.svg",
            "icons/tab_scroll_right.svg",
            "icons/player_report.svg",
            "eco/eco_openings.tsv",
            "fonts/LiberationSans-Regular.ttf",
            "fonts/LiberationSans-Bold.ttf"
        };
        for (String res : requiredResources) {
            assertTrue(cl.getResource(res) != null, "Missing required classpath resource: " + res);
        }

        // Verify all 14 piece SVGs (12 standard + 2 wildcard) across all 3 piece styles
        String[] styles = { "merida", "old", "uscf" };
        String[] pieces = {
            "wp.svg", "bp.svg", "wr.svg", "br.svg", "wn.svg", "bn.svg",
            "wb.svg", "bb.svg", "wq.svg", "bq.svg", "wk.svg", "bk.svg",
            "wc.svg", "bc.svg"
        };
        for (String style : styles) {
            for (String piece : pieces) {
                String path = "pieces/" + style + "/" + piece;
                assertTrue(cl.getResource(path) != null, "Missing piece SVG: " + path);
            }
        }

        // 3. Regression C05: macOS, unknown OS, and null getJarPath() startup path resolution
        String origOs = System.getProperty(OS_NAME_PROPERTY);
        try {
            System.setProperty(OS_NAME_PROPERTY, MAC_OS_NAME);
            Model_JFXChess macModel = new Model_JFXChess();
            String macBookPath = macModel.getExtBookPath();
            String macEnginePath = macModel.activeEngine.getPath();
            String macBotPath = macModel.botEngines.get(0).getPath();

            assertTrue(macBookPath != null, "macOS extBookPath must never be null");
            assertTrue(macEnginePath != null, "macOS stockfish path must never be null");
            assertTrue(macBotPath != null, "macOS bot engine path must never be null");

            if (macModel.getJarPath() != null) {
                assertTrue(macBookPath.endsWith(Path.of("book", "extbook.bin").toString()),
                        "macOS extBookPath resolves book/extbook.bin: " + macBookPath);
                assertTrue(macEnginePath.endsWith(Path.of("engine", "stockfish").toString()),
                        "macOS stockfish path resolves engine/stockfish: " + macEnginePath);
                assertTrue(macBotPath.endsWith(Path.of("engine", "stockfish5").toString()),
                        "macOS bot engine path resolves engine/stockfish5: " + macBotPath);
            }

            System.setProperty(OS_NAME_PROPERTY, UNKNOWN_OS_NAME);
            Model_JFXChess unknownOsModel = new Model_JFXChess();
            assertTrue(unknownOsModel.getExtBookPath() != null,
                    "Unknown OS extBookPath must never be null");
            if (unknownOsModel.getJarPath() != null) {
                assertTrue(unknownOsModel.getExtBookPath().endsWith(Path.of("book", "extbook.bin").toString()),
                        "Unknown OS extBookPath still resolves book/extbook.bin");
            }
            assertEquals("", unknownOsModel.activeEngine.getPath(),
                    "Unknown OS stockfish path falls back to empty string");
            assertEquals("", unknownOsModel.botEngines.get(0).getPath(),
                    "Unknown OS bot engine path falls back to empty string");

            Model_JFXChess nullJarModel = new Model_JFXChess() {
                @Override
                public Path getJarPath() {
                    return null;
                }
            };
            assertEquals("", nullJarModel.getExtBookPath(),
                    "Null getJarPath() extBookPath returns empty string");
            assertEquals("", nullJarModel.activeEngine.getPath(),
                    "Null getJarPath() stockfish path returns empty string");
            assertEquals("", nullJarModel.botEngines.get(0).getPath(),
                    "Null getJarPath() bot engine path returns empty string");
        } finally {
            if (origOs == null) {
                System.clearProperty(OS_NAME_PROPERTY);
            } else {
                System.setProperty(OS_NAME_PROPERTY, origOs);
            }
        }
    }

    public static void lookAndFeelResolutionTest() {
        System.out.println("TEST: LaF resolution (THEME_SYSTEM) and FlatLaf defaultFont reset order (H15)");

        LookAndFeel originalLaf = UIManager.getLookAndFeel();
        Object originalDefaultFont = UIManager.get(DEFAULT_FONT_KEY);

        try {
            String expectedSystemLaf = UIManager.getSystemLookAndFeelClassName();
            String resolvedSystemLaf = Model_JFXChess.resolveLafClassName(Model_JFXChess.THEME_SYSTEM);
            assertEquals(expectedSystemLaf, resolvedSystemLaf,
                    "THEME_SYSTEM must resolve to system LookAndFeel class name");
            assertEquals(Model_JFXChess.THEME_FLATLAF_INTELLIJ,
                    Model_JFXChess.resolveLafClassName(null),
                    "Null LaF must resolve to THEME_FLATLAF_INTELLIJ");
            assertEquals(Model_JFXChess.THEME_FLATLAF_INTELLIJ,
                    Model_JFXChess.resolveLafClassName("   "),
                    "Blank LaF must resolve to THEME_FLATLAF_INTELLIJ");
            assertEquals(Model_JFXChess.THEME_METAL,
                    Model_JFXChess.resolveLafClassName(Model_JFXChess.THEME_METAL),
                    "Explicit LaF class name must pass through unchanged");

            // Confirm literal "system.default" fails directly while resolved class name succeeds.
            boolean literalFailed = false;
            try {
                UIManager.setLookAndFeel(Model_JFXChess.THEME_SYSTEM);
            } catch (ClassNotFoundException expected) {
                literalFailed = true;
            }
            assertTrue(literalFailed, "Literal THEME_SYSTEM must fail directly in UIManager.setLookAndFeel");

            UIManager.setLookAndFeel(resolvedSystemLaf);
            assertEquals(expectedSystemLaf, UIManager.getLookAndFeel().getClass().getName(),
                    "Resolved THEME_SYSTEM must install cleanly in UIManager");

            verifyMainFrameLafReset();
        } catch (AssertionError ae) {
            throw ae;
        } catch (Exception e) {
            throw new AssertionError("lookAndFeelResolutionTest failed", e);
        } finally {
            try {
                if (originalLaf != null) {
                    UIManager.setLookAndFeel(originalLaf);
                }
            } catch (Exception ignored) {
            }
            UIManager.put(DEFAULT_FONT_KEY, originalDefaultFont);
        }
    }

    private static void verifyMainFrameLafReset() throws Exception {
        if (GraphicsEnvironment.isHeadless()) {
            return;
        }

        SwingUtilities.invokeAndWait(() -> {
            Model_JFXChess model = new Model_JFXChess();
            Workspace ws = new Workspace();
            model.setWorkspace(ws);
            GameSession session = model.openGameInNewSession(model.getGame());
            View_MainFrame frame = null;

            try {
                UIManager.setLookAndFeel(Model_JFXChess.THEME_FLATLAF_INTELLIJ);
                Font customFont = new Font(Font.SANS_SERIF, Font.PLAIN, 15);
                UIManager.put(DEFAULT_FONT_KEY, customFont);

                frame = new View_MainFrame(model);

                // FlatLaf -> FlatLaf keeps defaultFont intact.
                model.setLookAndFeel(Model_JFXChess.THEME_FLATLAF_DARK);
                assertTrue(UIManager.getLookAndFeel() instanceof FlatLaf,
                        "Switching to FlatDarkLaf must activate FlatLaf");
                assertEquals(customFont, UIManager.get(DEFAULT_FONT_KEY),
                        "Switching between FlatLaf themes must preserve defaultFont");

                // FlatLaf -> non-FlatLaf must clear defaultFont AFTER switching LaF.
                model.setLookAndFeel(Model_JFXChess.THEME_METAL);
                assertTrue(!(UIManager.getLookAndFeel() instanceof FlatLaf),
                        "Switching to Metal must deactivate FlatLaf");
                assertEquals(null, UIManager.get(DEFAULT_FONT_KEY),
                        "Switching from FlatLaf to non-FlatLaf must clear defaultFont");

                // non-FlatLaf -> FlatLaf must NOT clear defaultFont based on old LaF.
                UIManager.put(DEFAULT_FONT_KEY, customFont);
                model.setLookAndFeel(Model_JFXChess.THEME_FLATLAF_INTELLIJ);
                assertTrue(UIManager.getLookAndFeel() instanceof FlatLaf,
                        "Switching back to FlatIntelliJLaf must activate FlatLaf");
                assertEquals(customFont, UIManager.get(DEFAULT_FONT_KEY),
                        "Switching from non-FlatLaf to FlatLaf must not clear defaultFont");

                // Switching to THEME_SYSTEM and null via View_MainFrame must succeed cleanly.
                model.setLookAndFeel(Model_JFXChess.THEME_SYSTEM);
                assertEquals(UIManager.getSystemLookAndFeelClassName(),
                        UIManager.getLookAndFeel().getClass().getName(),
                        "View_MainFrame must resolve THEME_SYSTEM to system LaF");
                if (!(UIManager.getLookAndFeel() instanceof FlatLaf)) {
                    assertEquals(null, UIManager.get(DEFAULT_FONT_KEY),
                            "Switching to non-FlatLaf system LaF must clear defaultFont");
                }

                model.setLookAndFeel(null);
                assertEquals(Model_JFXChess.THEME_FLATLAF_INTELLIJ,
                        UIManager.getLookAndFeel().getClass().getName(),
                        "Null LaF must resolve to default FlatIntelliJLaf");
            } catch (AssertionError ae) {
                throw ae;
            } catch (Exception ex) {
                throw new AssertionError("View_MainFrame LaF switch test failed", ex);
            } finally {
                model.setShortcutsEnabled(false);
                if (frame != null) {
                    frame.dispose();
                }
                session.close();
            }
        });
    }

    private static void verifyEngineIdentityAndSync() {
        // 1. Engine UUID identity across makeCopy() and ArrayList.indexOf()
        ArrayList<Engine> catalog = new ArrayList<>();
        Engine first = createTestEngine("EngineA", "/bin/a");
        Engine second = createTestEngine("EngineB", "/bin/b");
        Engine thirdSameName = createTestEngine("EngineB", "/bin/b");
        catalog.add(first);
        catalog.add(second);
        catalog.add(thirdSameName);

        assertTrue(!second.equals(thirdSameName),
                "Distinct Engine instances with same name/path must have distinct identities");
        assertTrue(!first.equals(null) && !first.equals("EngineA"),
                "Engine.equals must return false for null and non-Engine objects");

        for (int idx = 0; idx < catalog.size(); idx++) {
            Engine original = catalog.get(idx);
            Engine copied = original.makeCopy();
            assertTrue(copied != original, "makeCopy must return a new instance");
            assertTrue(original.equals(copied) && copied.equals(original),
                    "Engine.equals must match makeCopy()");
            assertEquals(original.hashCode(), copied.hashCode(),
                    "Engine.hashCode must match makeCopy()");
            assertEquals(idx, catalog.indexOf(copied),
                    "catalog.indexOf(eng.makeCopy()) must return original index");

            copied.setThreads(4);
            copied.setMultiPV(3);
            assertEquals(idx, catalog.indexOf(copied),
                    "Mutating copy options must preserve Engine identity");
            assertEquals(1, original.getNrThreads(),
                    "Mutating copy must not directly mutate catalog entry");
            assertEquals(1, original.getMultiPV(),
                    "Mutating copy must not directly mutate catalog entry");
        }

        // 2. Controller_Engine MultiPV and Threads sync back to model.engines & selectedAnalysisEngine
        Model_JFXChess model = new Model_JFXChess();
        model.maxCpus = 8;
        Workspace ws = new Workspace();
        model.setWorkspace(ws);
        Controller_Engine ctrl = new Controller_Engine(model);

        // Clear paths so restartEngine returns immediately without launching a subprocess.
        Engine internal = model.engines.get(0);
        internal.setPath("");
        Engine ext = createTestEngine("ExtAnalysis", "");
        model.engines.add(ext);

        Game game = new Game();
        game.getRootNode().setBoard(new Board(true));
        GameSession session = ws.createSession(game);
        model.setGameSession(session);

        try {
            // Internal engine: MultiPV persists on catalog entry across analysis stop/restart
            ctrl.activateAnalysisMode(session);
            assertEquals(0, model.engines.indexOf(session.getActiveEngine()),
                    "Active session copy must match internal engine in model.engines");

            ctrl.incMultiPV(session).actionPerformed(null);
            assertEquals(2, session.getActiveEngine().getMultiPV(), "Session MultiPV incremented to 2");
            assertEquals(2, internal.getMultiPV(), "Catalog internal engine MultiPV synced to 2");
            assertEquals(2, model.selectedAnalysisEngine.getMultiPV(),
                    "selectedAnalysisEngine MultiPV synced to 2");
            assertEquals(2, internal.makeCopy().getMultiPV(),
                    "Catalog makeCopy preserves synced MultiPV");

            ctrl.activateEnterMovesMode(session);
            ctrl.activateAnalysisMode(session);
            assertEquals(2, session.getActiveEngine().getMultiPV(),
                    "Restarting analysis must retain MultiPV on internal engine");

            ctrl.decMultiPV(session).actionPerformed(null);
            assertEquals(1, internal.getMultiPV(), "Catalog internal engine MultiPV decremented to 1");
            assertEquals(1, model.selectedAnalysisEngine.getMultiPV(),
                    "selectedAnalysisEngine MultiPV decremented to 1");

            // Internal engine: Threads change persists on catalog entry across analysis stop/restart
            if (!GraphicsEnvironment.isHeadless()) {
                ctrl.activateAnalysisMode(session);
                triggerThreadsChange(ctrl, session, 4);
                assertEquals(4, session.getActiveEngine().getNrThreads(),
                        "Session internal engine Threads updated to 4");
                assertEquals(4, internal.getNrThreads(),
                        "Catalog internal engine Threads synced to 4");
                assertEquals(4, model.selectedAnalysisEngine.getNrThreads(),
                        "selectedAnalysisEngine Threads synced to 4");
                assertEquals(4, internal.makeCopy().getNrThreads(),
                        "Catalog makeCopy preserves synced Threads");

                ctrl.activateAnalysisMode(session);
                assertEquals(4, session.getActiveEngine().getNrThreads(),
                        "Restarting analysis must retain Threads on internal engine");
            }

            // External engine: MultiPV and Threads persist on catalog entry across makeCopy()
            model.selectedAnalysisEngine = ext;
            model.activeEngine = ext.makeCopy();
            session.setActiveEngine(model.activeEngine);
            session.setMode(Model_JFXChess.MODE_ANALYSIS);
            assertEquals(1, model.engines.indexOf(session.getActiveEngine()),
                    "Active session copy must match external engine index 1");

            ctrl.incMultiPV(session).actionPerformed(null);
            ctrl.incMultiPV(session).actionPerformed(null);
            assertEquals(3, ext.getMultiPV(), "Catalog external engine MultiPV synced to 3");
            assertEquals(3, ext.makeCopy().getMultiPV(), "External makeCopy preserves MultiPV");

            ctrl.decMultiPV(session).actionPerformed(null);
            assertEquals(2, ext.getMultiPV(), "Catalog external engine MultiPV decremented to 2");

            if (!GraphicsEnvironment.isHeadless()) {
                triggerThreadsChange(ctrl, session, 3);
                assertEquals(3, session.getActiveEngine().getNrThreads(),
                        "Session external engine Threads updated to 3");
                assertEquals(3, ext.getNrThreads(), "Catalog external engine Threads synced to 3");
                assertEquals(3, model.selectedAnalysisEngine.getNrThreads(),
                        "selectedAnalysisEngine external Threads synced to 3");
                assertEquals(3, ext.makeCopy().getNrThreads(),
                        "External engine makeCopy preserves synced Threads");

                ctrl.activateAnalysisMode(session);
                assertEquals(3, session.getActiveEngine().getNrThreads(),
                        "Restarting analysis must retain Threads on external engine");
            }
        } finally {
            session.close();
        }
    }

    private static void triggerThreadsChange(Controller_Engine ctrl, GameSession session, int targetThreads) {
        try {
            SwingUtilities.invokeAndWait(() -> {
                Timer closer = new Timer(25, null);
                closer.addActionListener(evt -> {
                    for (Window w : Window.getWindows()) {
                        if (w instanceof DialogThreads dlg && w.isShowing()) {
                            JSpinner spinner = findComponent(dlg, JSpinner.class);
                            JButton okBtn = findButton(dlg, "OK");
                            if (spinner != null && okBtn != null) {
                                spinner.setValue(targetThreads);
                                closer.stop();
                                okBtn.doClick();
                                return;
                            }
                        }
                    }
                });
                closer.start();
                try {
                    ctrl.changeNrThreads(session).actionPerformed(null);
                } finally {
                    closer.stop();
                }
            });
        } catch (Exception e) {
            throw new AssertionError("triggerThreadsChange failed", e);
        }
    }

    private static void verifyDialogEnginesGuards() {
        if (GraphicsEnvironment.isHeadless()) {
            return;
        }

        try {
            SwingUtilities.invokeAndWait(() -> {
                ArrayList<Engine> list = new ArrayList<>();
                Engine sf = createTestEngine(CONSTANTS.INTERNAL_ENGINE_NAME, "");
                sf.setInternal(true);
                Engine ext1 = createTestEngine("ExtOne", "/bin/ext1");
                Engine ext2 = createTestEngine("ExtTwo", "/bin/ext2");
                list.add(sf);
                list.add(ext1);
                list.add(ext2);

                // Negative index clamps to 0 (internal engine, buttons disabled)
                DialogEngines dlgLow = new DialogEngines(null, list, -1);
                try {
                    JList<?> uiList = findComponent(dlgLow, JList.class);
                    JButton btnRemove = findButton(dlgLow, "Remove");
                    JButton btnEdit = findButton(dlgLow, "Edit Parameters");
                    JButton btnReset = findButton(dlgLow, "Reset Parameters");
                    assertTrue(uiList != null && btnRemove != null && btnEdit != null && btnReset != null,
                            "DialogEngines controls must exist");
                    assertEquals(0, uiList.getSelectedIndex(), "Negative idxActiveEngine clamps to 0");
                    assertEquals(sf, dlgLow.getSelectedEngine(), "Clamped index 0 selects internal engine");
                    assertTrue(!btnRemove.isEnabled() && !btnEdit.isEnabled() && !btnReset.isEnabled(),
                            "Buttons disabled for internal engine at index 0");
                } finally {
                    dlgLow.dispose();
                }

                // Out-of-bounds high index clamps to size - 1, remove selects Math.min(idx, size - 1)
                DialogEngines dlgHigh = new DialogEngines(null, list, 99);
                try {
                    JList<?> uiList = findComponent(dlgHigh, JList.class);
                    JButton btnRemove = findButton(dlgHigh, "Remove");
                    JButton btnEdit = findButton(dlgHigh, "Edit Parameters");
                    JButton btnReset = findButton(dlgHigh, "Reset Parameters");
                    assertEquals(2, uiList.getSelectedIndex(), "High idxActiveEngine clamps to size - 1");
                    assertEquals(ext2, dlgHigh.getSelectedEngine(), "Clamped high index selects ExtTwo");
                    assertTrue(btnRemove.isEnabled() && btnEdit.isEnabled() && btnReset.isEnabled(),
                            "Buttons enabled for external engine");

                    // Remove last item (idx 2) -> selects idx 1 (ExtOne), buttons stay enabled
                    btnRemove.doClick();
                    assertEquals(2, dlgHigh.getEngines().size(), "Engine count drops to 2");
                    assertEquals(1, uiList.getSelectedIndex(), "Removal selects Math.min(2, 1) == 1");
                    assertEquals(ext1, dlgHigh.getSelectedEngine(), "Selected engine updated to ExtOne");
                    assertTrue(btnRemove.isEnabled() && btnEdit.isEnabled() && btnReset.isEnabled(),
                            "Buttons remain enabled for ExtOne");

                    // Clear selection -> disables Remove/Edit/Reset and guards null selection on action calls
                    uiList.clearSelection();
                    assertTrue(!btnRemove.isEnabled() && !btnEdit.isEnabled() && !btnReset.isEnabled(),
                            "Empty selection disables Remove/Edit/Reset");
                    assertEquals(sf, dlgHigh.getSelectedEngine(),
                            "Empty selection clears stale selectedEngine and falls back to internal");
                    for (JButton btn : new JButton[]{ btnEdit, btnReset, btnRemove }) {
                        for (ActionListener listener : btn.getActionListeners()) {
                            listener.actionPerformed(null);
                        }
                    }

                    // Re-select ExtOne and remove -> selects idx 0 (SF), buttons disabled
                    uiList.setSelectedIndex(1);
                    btnRemove.doClick();
                    assertEquals(1, dlgHigh.getEngines().size(), "Engine count drops to 1");
                    assertEquals(0, uiList.getSelectedIndex(), "Removal selects Math.min(1, 0) == 0");
                    assertEquals(sf, dlgHigh.getSelectedEngine(), "Selected engine updated to internal");
                    assertTrue(!btnRemove.isEnabled() && !btnEdit.isEnabled() && !btnReset.isEnabled(),
                            "Buttons disabled after falling back to internal engine");
                } finally {
                    dlgHigh.dispose();
                }

                // Empty engine list does not throw and keeps buttons disabled
                DialogEngines dlgEmpty = new DialogEngines(null, new ArrayList<>(), 0);
                try {
                    JButton btnRemove = findButton(dlgEmpty, "Remove");
                    JButton btnEdit = findButton(dlgEmpty, "Edit Parameters");
                    JButton btnReset = findButton(dlgEmpty, "Reset Parameters");
                    assertTrue(!btnRemove.isEnabled() && !btnEdit.isEnabled() && !btnReset.isEnabled(),
                            "Empty DialogEngines keeps buttons disabled");
                } finally {
                    dlgEmpty.dispose();
                }
            });
        } catch (Exception e) {
            throw new AssertionError("verifyDialogEnginesGuards failed", e);
        }
    }

    private static Engine createTestEngine(String name, String path) {
        Engine engine = new Engine();
        engine.setName(name);
        engine.setPath(path);

        EngineOption threads = new EngineOption();
        threads.parseUciOptionString("option name Threads type spin default 1 min 1 max 16");
        engine.addEngineOption(threads);

        EngineOption multiPv = new EngineOption();
        multiPv.parseUciOptionString("option name MultiPV type spin default 1 min 1 max 4");
        engine.addEngineOption(multiPv);

        return engine;
    }

    private static <T extends Component> T findComponent(Container root, Class<T> type) {
        for (Component c : root.getComponents()) {
            if (type.isInstance(c)) {
                return type.cast(c);
            }
            if (c instanceof Container child) {
                T found = findComponent(child, type);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static void assertGameOverResult(Model_JFXChess model,
                                             Workspace ws,
                                             Controller_Engine ctrl,
                                             Board endBoard,
                                             int mode,
                                             int expectedResult,
                                             String label) {
        Game g = new Game();
        g.getRootNode().setBoard(endBoard);
        GameSession s = ws.createSession(g);
        model.setGameSession(s);
        s.setMode(mode);
        ctrl.handleNewBoardPosition(s);
        assertEquals(Model_JFXChess.MODE_ENTER_MOVES, s.getMode(), label + " switches to ENTER_MOVES");
        assertEquals(expectedResult, s.getGame().getResult(), label + " result");
    }

    private static JMenu findSubMenu(JPopupMenu popup, String text) {
        for (Component c : popup.getComponents()) {
            if (c instanceof JMenu m && text.equals(m.getText())) {
                return m;
            }
        }
        return null;
    }

    private static JMenuItem findMenuItem(JPopupMenu popup, String text) {
        for (Component c : popup.getComponents()) {
            if (c instanceof JMenuItem item && text.equals(item.getText())) {
                return item;
            }
        }
        return null;
    }

    private static JMenuItem findMenuItem(JMenu menu, String text) {
        for (int i = 0; i < menu.getItemCount(); i++) {
            JMenuItem item = menu.getItem(i);
            if (item != null && text.equals(item.getText())) {
                return item;
            }
        }
        return null;
    }

    private static JButton findButton(Container root, String text) {
        for (Component c : root.getComponents()) {
            if (c instanceof JButton btn && text.equals(btn.getText())) {
                return btn;
            }
            if (c instanceof Container child) {
                JButton found = findButton(child, text);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static JCheckBox findCheckBox(Container root, String text) {
        for (Component c : root.getComponents()) {
            if (c instanceof JCheckBox cb && text.equals(cb.getText())) {
                return cb;
            }
            if (c instanceof Container child) {
                JCheckBox found = findCheckBox(child, text);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static void deleteDirQuietly(Path dir) {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        try (var walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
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
