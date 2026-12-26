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
import com.formdev.flatlaf.util.SystemInfo;
import org.asdfjkl.jfxchess.lib.AppVersion;
import org.asdfjkl.jfxchess.lib.Arrow;
import org.asdfjkl.jfxchess.lib.Board;
import org.asdfjkl.jfxchess.lib.BoardMarkupColor;
import org.asdfjkl.jfxchess.lib.CONSTANTS;
import org.asdfjkl.jfxchess.lib.ColoredField;
import org.asdfjkl.jfxchess.lib.EcoClassifier;
import org.asdfjkl.jfxchess.lib.Game;
import org.asdfjkl.jfxchess.lib.GameInfo;
import org.asdfjkl.jfxchess.lib.GameNode;
import org.asdfjkl.jfxchess.lib.Move;
import org.asdfjkl.jfxchess.lib.PgnReader;
import org.asdfjkl.jfxchess.lib.PolyglotExt;
import org.asdfjkl.jfxchess.lib.PolyglotExtEntry;
import org.asdfjkl.jfxchess.lib.Scid5ChessDatabase;
import org.asdfjkl.jfxchess.lib.SimpleJson;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButton;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.event.HyperlinkEvent;
import javax.swing.text.DefaultHighlighter;
import javax.swing.text.Highlighter;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Desktop;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.awt.event.ActionListener;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

/**
 * Fast Tier 1 automated regression tests for UCI options/engines/bots,
 * EngineInfo, Controller_Engine analysis & game-over handling, View_Moves
 * annotations, DialogSetupPosition, isolated AppConfigStore persistence,
 * View_Eval parsing, and bundled classpath resource integrity.
 */
public final class TestGuiAndEngineRegressions {

    private static final String OS_NAME_PROPERTY = "os.name";
    private static final String MAC_OS_NAME = "Mac OS X";
    private static final String UNKNOWN_OS_NAME = "FreeBSD";
    private static final String DEFAULT_FONT_KEY = "defaultFont";
    private static final long MAX_MISSING_ENGINE_MS = 400L;
    private static final int LARGE_SESSION_MIN_BYTES = 20_480;
    private static final int MANY_EXTERNAL_ENGINE_COUNT = 12;
    private static final String ARG_DUMMY_ENGINE = "--dummy-engine";
    private static final String ARG_SHUTDOWN_PROBE = "--dummy-shutdown-probe";
    private static final String PROBE_PID_PREFIX = "PID=";
    private static final String PROBE_READY_LINE = "READY";
    private static final long CHILD_BOOT_TIMEOUT_MS = 6_000L;
    private static final long TERMINATE_TIMEOUT_MS = 2_000L;
    private static final long STDERR_TIMEOUT_MS = 4_000L;
    private static final long DUMMY_SAFETY_MS = 30_000L;
    private static final long POLL_INTERVAL_MS = 20L;
    private static final int STDERR_FLOOD_LINES = 1_024;
    private static final int STDERR_LINE_LEN = 256;
    private static final long MOCK_UCI_DELAY_MS = 40L;
    private static final long MOCK_READY_DELAY_MS = 150L;
    private static final String MOCK_READYOK_PREFIX = "READYOK_";
    private static final int INFO_BURST_COUNT = 20;
    private static final long EDT_EVENT_TIMEOUT_MS = 3_000L;
    private static final long CANCEL_SETTLE_MS = 60L;
    private static final int PENDING_BOOK_DELAY_SECS = 5;
    private static final String PROP_ENGINE_INFO_FROM_THREAD = "engineInfoFromThread";
    private static final String FOOLS_MATE_FEN =
            "rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR w KQkq - 1 3";
    private static final String BLACK_MATED_FEN =
            "rnbqkbnr/ppppp2p/5p2/6pQ/4P3/2N5/PPPP1PPP/R1B1KBNR b KQkq - 1 3";
    private static final String BLACK_TO_MOVE_FEN =
            "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1";
    private static final String HEADER_RESULT = "Result";
    private static final String RESULT_WHITE_WINS = "1-0";
    private static final String RESULT_BLACK_WINS = "0-1";
    private static final String RESULT_DRAW = "1/2-1/2";

    private enum DummyMode {
        NO_UCIOK_QUIT("no-uciok-quit"),
        NO_UCIOK_HANG("no-uciok-hang"),
        STDERR_FLOOD("stderr-flood"),
        MOCK_UCI_BARRIER("mock-uci-barrier"),
        MOCK_PLAY_LOG("mock-play-log"),
        SLOW_UCI_PROBE("slow-uci-probe"),
        IMMEDIATE_EOF("immediate-eof");

        final String arg;

        DummyMode(String arg) {
            this.arg = arg;
        }
    }

    private enum QuitStyle {
        DIRECT_QUIT,
        STOP_THEN_QUIT
    }

    private TestGuiAndEngineRegressions() {
    }

    public static void main(String[] args) {
        if (args.length >= 3 && ARG_DUMMY_ENGINE.equals(args[0])
                && DummyMode.MOCK_UCI_BARRIER.arg.equals(args[1])) {
            runMockUciBarrier(args[2]);
            return;
        }
        if (args.length >= 3 && ARG_DUMMY_ENGINE.equals(args[0])
                && DummyMode.MOCK_PLAY_LOG.arg.equals(args[1])) {
            runMockPlayLog(args[2]);
            return;
        }
        if (args.length >= 2 && ARG_DUMMY_ENGINE.equals(args[0])) {
            runDummyEngine(args[1]);
            return;
        }
        if (args.length >= 2 && ARG_SHUTDOWN_PROBE.equals(args[0])) {
            runShutdownProbe(args[1]);
            return;
        }
        runAll();
    }

    public static void runAll() {
        engineOptionAndEngineTest();
        engineInfoAndEvalTest();
        controllerEngineAnalysisAndGameOverTest();
        edtMarshalingAndBookTest();
        engineLifecycleTest();
        moveAnnotationsAndSetupDialogTest();
        preferencesPersistenceAndUpgradeTest();
        pasteParsingAndResourceIntegrityTest();
        lookAndFeelResolutionTest();
        chessboardPaintTest();
        chessboardResetMoveTest();
        blockGuiGuardTest();
        pasteSetupGameChangedTest();
        gameTabHeaderAndHighlightTest();
        gameTabEcoHeaderTest();
        macOsIntegrationTest();
        System.out.println("TestGuiAndEngineRegressions: ALL PASSED");
    }

    // Verify View_GameTab displays live ECO opening name/code, falls back to ancestor, and omits custom FENs.
    public static void gameTabEcoHeaderTest() {
        System.out.println("TEST: View_GameTab live ECO opening header display");
        EcoClassifier.getInstance();

        try {
            SwingUtilities.invokeAndWait(() -> {
                Model_JFXChess model = new Model_JFXChess();
                Workspace workspace = new Workspace();
                model.setWorkspace(workspace);

                Game game = new Game();
                game.getRootNode().setBoard(new Board(true));
                game.setHeader("White", "Alpha");
                game.setHeader("Black", "Beta");
                GameSession session = workspace.createSession(game);
                model.setGameSession(session);

                Controller_UI controllerUI = new Controller_UI(model);
                Controller_Engine controllerEngine = new Controller_Engine(model);
                View_GameTab tab = new View_GameTab(model, session, controllerUI, controllerEngine);
                try {
                    JLabel headerLabel = findEcoHeaderLabel(tab, "Alpha - Beta");
                    if (headerLabel == null) {
                        throw new AssertionError("Could not locate gameHeader JLabel in View_GameTab");
                    }

                    // Root position must not display any opening line.
                    String rootText = headerLabel.getText();
                    if (rootText.contains("Ruy Lopez") || rootText.contains("C60")
                            || rootText.contains("not identified")) {
                        throw new AssertionError("Unexpected ECO text at root: " + rootText);
                    }

                    // Play 1. e4 e5 2. Nf3 Nc6 3. Bb5 -> Ruy Lopez (C60).
                    Controller_Board ctrl = new Controller_Board(model, session);
                    ctrl.applyMove(new Move("e2e4"));
                    ctrl.applyMove(new Move("e7e5"));
                    ctrl.applyMove(new Move("g1f3"));
                    ctrl.applyMove(new Move("b8c6"));
                    ctrl.applyMove(new Move("f1b5"));

                    String ruyText = headerLabel.getText();
                    if (!ruyText.contains("Ruy Lopez") || !ruyText.contains("C60")) {
                        throw new AssertionError("Expected Ruy Lopez / C60 in header, got: " + ruyText);
                    }

                    // Obscure continuation must retain deepest ancestor ECO classification.
                    ctrl.applyMove(new Move("h7h5"));
                    ctrl.applyMove(new Move("a2a3"));
                    ctrl.applyMove(new Move("a7a5"));
                    String deepText = headerLabel.getText();
                    if (!deepText.contains("Ruy Lopez") || !deepText.contains("C60")) {
                        throw new AssertionError("Expected ancestor Ruy Lopez / C60, got: " + deepText);
                    }

                    // Returning to root clears the ECO line.
                    session.seekToBeginning();
                    String backAtRoot = headerLabel.getText();
                    if (backAtRoot.contains("Ruy Lopez") || backAtRoot.contains("C60")) {
                        throw new AssertionError("Expected ECO cleared at root, got: " + backAtRoot);
                    }

                    // Custom non-standard FEN setup position must omit ECO line cleanly.
                    Game fenGame = new Game();
                    Board customRoot = new Board("4k3/8/8/8/8/8/4P3/4K3 w - - 0 1");
                    fenGame.getRootNode().setBoard(customRoot);
                    fenGame.setHeader("White", "EndgameW");
                    fenGame.setHeader("Black", "EndgameB");
                    session.setGame(fenGame);
                    ctrl.applyMove(new Move("e2e4"));
                    String fenText = headerLabel.getText();
                    if (fenText.contains("\u00B7") || fenText.contains("not identified")) {
                        throw new AssertionError("Custom FEN game must omit ECO line, got: " + fenText);
                    }
                } finally {
                    tab.dispose();
                }
            });
            System.out.println("testing View_GameTab live ECO opening header display ... pass");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static JLabel findEcoHeaderLabel(java.awt.Container root, String marker) {
        for (Component c : root.getComponents()) {
            if (c instanceof JLabel lbl && lbl.getText() != null && lbl.getText().contains(marker)) {
                return lbl;
            }
            if (c instanceof java.awt.Container child) {
                JLabel found = findEcoHeaderLabel(child, marker);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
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

        // 6d. Regression M09 (T59): bot book depth limiting, contiguous Elo tiers
        verifyBookDepthTiers();

        // 6e. Regression H12 (T60): DialogPlayEngine LimitStrength/elo/deselect & DialogPlayBot guards
        verifyDialogPlayGuards();

        // 6f. Regression H14+M08 (T61): EngineOption parsing, addEngine deadline, clamped spinners
        verifyEngineOptionParserT61();
        verifyClampedSpinnersT61();
        verifyProbeUciDeadlineT61();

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

        // Regression T55 (a): setFen() must clear stale MultiPV lines, scores, mate, depth, currentMove, and bestmove
        EngineInfo staleInfo = new EngineInfo();
        staleInfo.nrPvLines = 2;
        staleInfo.setFen("position startpos moves e2e4 e7e5");
        staleInfo.update("info depth 18 seldepth 24 currmove g1f3 multipv 1 score cp 45 nps 1500000 pv g1f3 b8c6");
        staleInfo.update("info depth 18 seldepth 24 multipv 2 score mate 3 pv f1c4 g8f6");
        staleInfo.bestmove = "BESTMOVE|g1f3|45|g1f3 b8c6|false|0|" + staleInfo.zobrist;

        staleInfo.setFen("position startpos moves d2d4");
        assertEquals("", staleInfo.pvUci.get(0), "setFen() must clear PV1 pvUci");
        assertEquals("", staleInfo.pvUci.get(1), "setFen() must clear PV2 pvUci");
        assertEquals("", staleInfo.pvSan.get(0), "setFen() must clear PV1 pvSan");
        assertEquals("", staleInfo.pvSan.get(1), "setFen() must clear PV2 pvSan");
        assertTrue(staleInfo.pvList.isEmpty(), "setFen() must clear pvList");
        assertEquals(0, staleInfo.score.get(0), "setFen() must clear PV1 score");
        assertEquals(0, staleInfo.score.get(1), "setFen() must clear PV2 score");
        assertEquals(0, staleInfo.mate.get(0), "setFen() must clear PV1 mate");
        assertEquals(0, staleInfo.mate.get(1), "setFen() must clear PV2 mate");
        assertTrue(!staleInfo.seesMate.get(0) && !staleInfo.seesMate.get(1),
                "setFen() must clear seesMate flags");
        assertEquals(0, staleInfo.depth, "setFen() must reset depth to 0");
        assertEquals(0, staleInfo.selDepth, "setFen() must reset selDepth to 0");
        assertEquals("", staleInfo.currentMove, "setFen() must clear currentMove");
        assertEquals("", staleInfo.bestmove, "setFen() must clear bestmove");
        String clearedHtml = staleInfo.toHtml();
        assertTrue(!clearedHtml.contains("Nf3") && !clearedHtml.contains("Bc4")
                        && !clearedHtml.contains("g1f3") && !clearedHtml.contains("depth 18")
                        && !clearedHtml.contains("#"),
                "HTML after setFen() must not retain stale search output: " + clearedHtml);

        // Regression T55 (b): nps->kn/s, long tbHits, hashfull with halfmoves=0, PV1 kept in pvList, info string & illegal PV
        EngineInfo metricInfo = new EngineInfo();
        metricInfo.nrPvLines = 2;
        metricInfo.setFen("position startpos");
        assertEquals(0, metricInfo.halfmoves, "Startpos halfmoveClock must be 0");
        metricInfo.update("info depth 16 seldepth 22 multipv 1 score cp 35 nps 1500000 hashfull 250 tbhits 5000000000 pv e2e4 e7e5 g1f3");
        metricInfo.update("info depth 16 seldepth 22 multipv 2 score cp 20 nps 1500000 hashfull 250 pv d2d4 d7d5");
        metricInfo.update("info depth 16 multipv 99 score cp 999 pv a2a4");
        metricInfo.update("info depth 16 multipv 0 score cp 999 pv a2a4");
        metricInfo.update("info string NNUE depth 99 score cp 999 nps 99999999 hashfull 999 pv h2h4");

        assertEquals(1_500_000L, metricInfo.nps, "nps must parse as long");
        assertEquals(5_000_000_000L, metricInfo.tbHits, "tbHits must parse as long beyond int max");
        assertEquals(16, metricInfo.depth, "info string must not overwrite depth");
        assertEquals(250, metricInfo.hashFull, "info string must not overwrite hashFull");
        assertEquals(35, metricInfo.score.get(0), "info string must not overwrite score");
        assertEquals(List.of("e2e4", "e7e5", "g1f3"), metricInfo.pvList,
                "MultiPV #2 must not overwrite pvList from PV #1");
        assertTrue(metricInfo.pvSan.get(0).contains("1. e4 e5 2. Nf3"),
                "PV1 SAN preserved: " + metricInfo.pvSan.get(0));
        assertTrue(metricInfo.pvSan.get(1).contains("1. d4 d5"),
                "PV2 SAN rendered independently of pvList: " + metricInfo.pvSan.get(1));

        String metricHtml = metricInfo.toHtml();
        assertTrue(metricHtml.contains("<td>1500 kn/s</td>"),
                "nps 1500000 must render as 1500 kn/s: " + metricHtml);
        assertTrue(!metricHtml.contains("1500000 kn/s"),
                "Raw nps must not be rendered as kn/s: " + metricHtml);
        assertTrue(metricHtml.contains("<td>250</td>"),
                "hashfull 250 must render even when halfmoves==0: " + metricHtml);
        assertTrue(metricHtml.contains("<td>5000000000 tbhits</td>"),
                "Long tbhits must render in HTML: " + metricHtml);

        // Illegal move in PV breaks updateSan() cleanly without throwing
        EngineInfo illegalPvInfo = new EngineInfo();
        illegalPvInfo.setFen("position startpos");
        illegalPvInfo.update("info depth 10 multipv 1 score cp 15 pv e2e4 e2e5 g1f3");
        assertTrue(illegalPvInfo.pvSan.get(0).contains("1. e4")
                        && !illegalPvInfo.pvSan.get(0).contains("Nf3"),
                "updateSan() must break on illegal move e2e5: " + illegalPvInfo.pvSan.get(0));

        illegalPvInfo.setFen("position startpos");
        illegalPvInfo.update("info depth 10 multipv 1 score cp 15 pv e7e5 g1f3");
        assertEquals("", illegalPvInfo.pvSan.get(0),
                "PV starting with illegal move must produce empty SAN");

        // View_Eval score extraction and T65 regressions
        Model_JFXChess model = new Model_JFXChess();
        View_Eval evalView = new View_Eval(model, 6.0f);
        assertEquals(0.0f, evalView.extractFloat(null), "Null input returns 0");
        assertTrue(Math.abs(evalView.extractFloat("<td>(1.45) 1. e4</td>") - 1.45f) < 0.001f, "Positive float");
        assertTrue(Math.abs(evalView.extractFloat("<td>(-2.30) 1... c5</td>") - (-2.30f)) < 0.001f, "Negative float");
        assertTrue(Math.abs(evalView.extractFloat("depth 20 (e2e4) <td>(1.45) 1. e4</td>") - 1.45f) < 0.001f,
                "Currmove before score must be skipped");
        assertEquals(6.0f, evalView.extractFloat("<td>(#3) 1. Qh7#</td>"), "Positive mate maps to +maxEval");
        assertEquals(6.0f, evalView.extractFloat("<td>(#+3) 1. Qh7#</td>"), "Explicit +mate maps to +maxEval");
        assertEquals(-6.0f, evalView.extractFloat("<td>(#-2) 1... Qa4</td>"), "Negative mate maps to -maxEval");
        assertEquals(-6.0f, evalView.extractFloat("depth 18 (g1f3) <td>(#-2) 1... Qa4</td>"),
                "Currmove before negative mate must be skipped");
        assertEquals(0.0f, evalView.extractFloat("no parens"), "Malformed string returns 0");

        verifyViewEvalT65();
    }

    @SuppressWarnings("unchecked")
    private static void verifyViewEvalT65() {
        Model_JFXChess model = new Model_JFXChess();
        Workspace ws = new Workspace();
        model.setWorkspace(ws);

        // 1. Tab-switch must preserve Tab 1 evals, and constructor must populate idPos immediately
        GameSession tab1 = ws.createSession(createGameWithMoves("e2e4", "e7e5"));
        tab1.getGame().goToLeaf();
        GameSession tab2 = ws.createSession(createGameWithMoves("d2d4", "d7d5"));
        tab2.getGame().goToLeaf();
        model.setGameSession(tab1);

        View_Eval evalTab1 = new View_Eval(model, tab1, 6.0f);
        View_Eval evalTab2 = new View_Eval(model, tab2, 6.0f);
        model.addListener(evalTab1);
        tab1.addPropertyChangeListener(evalTab1);
        model.addListener(evalTab2);
        tab2.addPropertyChangeListener(evalTab2);

        try {
            tab1.setMode(Model_JFXChess.MODE_ANALYSIS);
            tab1.setCurrentEngineInfo("depth 20 (g1f3) <td>(1.45) 2. Nf3</td>");
            List<Float> evals1 = getEvalList(evalTab1);
            assertTrue(Math.abs(evals1.get(1) - 1.45f) < 0.001f,
                    "Tab 1 move 2 eval must plot right after ctor without prior gameChanged");

            // Switch to Tab 2 and back to Tab 1: Tab 1 evals must survive both transitions
            model.setGameSession(tab2);
            assertTrue(Math.abs(getEvalList(evalTab1).get(1) - 1.45f) < 0.001f,
                    "Switching to Tab 2 must preserve Tab 1 evals");

            model.setGameSession(tab1);
            assertTrue(Math.abs(getEvalList(evalTab1).get(1) - 1.45f) < 0.001f,
                    "Switching back to Tab 1 must preserve Tab 1 evals");

            // Replacing Tab 1's game clears stale idPos entries and resets evals
            int staleNodeId = tab1.getGame().getCurrentNode().getId();
            Game replacement = createGameWithMoves("c2c4");
            model.setGame(replacement);
            HashMap<Integer, Integer> idPos1 = getIdPosMap(evalTab1);
            assertTrue(!idPos1.containsKey(staleNodeId),
                    "updateHashmap() must clear stale node IDs from previous game");
            assertEquals(0.0f, getEvalList(evalTab1).get(1),
                    "Loading a new game on Tab 1 must reset Tab 1 evals");

            // 2. 35-ply game must plot the last move (ply 35 -> index 34)
            String[] thirtyFivePlies = new String[35];
            String[] cycle = { "g1f3", "g8f6", "f3g1", "f6g8" };
            for (int i = 0; i < thirtyFivePlies.length; i++) {
                thirtyFivePlies[i] = cycle[i % cycle.length];
            }
            GameSession longTab = ws.createSession(createGameWithMoves(thirtyFivePlies));
            longTab.getGame().goToLeaf();
            assertEquals(35, longTab.getGame().countHalfmoves(), "Long game must have 35 plies");
            model.setGameSession(longTab);
            View_Eval evalLong = new View_Eval(model, longTab, 6.0f);
            model.addListener(evalLong);
            longTab.addPropertyChangeListener(evalLong);
            try {
                longTab.setMode(Model_JFXChess.MODE_ANALYSIS);
                longTab.setCurrentEngineInfo("depth 22 (d2d4) <td>(2.75) 18... Nf6</td>");
                List<Float> longEvals = getEvalList(evalLong);
                assertEquals(35, longEvals.size(), "Eval list must accommodate 35 plies");
                assertTrue(Math.abs(longEvals.get(34) - 2.75f) < 0.001f,
                        "35-ply game must plot move 35 at index 34");

                // Mate score clamps to +maxEval at move 35
                longTab.setCurrentEngineInfo("depth 25 (d2d4) <td>(#4) 18... Nf6</td>");
                assertEquals(6.0f, getEvalList(evalLong).get(34),
                        "35-ply move 35 mate eval must map to +maxEval");
            } finally {
                evalLong.dispose();
            }
        } finally {
            evalTab1.dispose();
            evalTab2.dispose();
            for (GameSession s : new ArrayList<>(ws.getSessions())) {
                s.close();
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Float> getEvalList(View_Eval view) {
        try {
            Field f = View_Eval.class.getDeclaredField("evals");
            f.setAccessible(true);
            return (List<Float>) f.get(view);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Cannot read View_Eval.evals", e);
        }
    }

    @SuppressWarnings("unchecked")
    private static HashMap<Integer, Integer> getIdPosMap(View_Eval view) {
        try {
            Field f = View_Eval.class.getDeclaredField("idPos");
            f.setAccessible(true);
            return (HashMap<Integer, Integer>) f.get(view);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Cannot read View_Eval.idPos", e);
        }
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
        Controller_Engine.StartResult missingRes = ctrl.restartEngine(fastSession, missingEng);
        long elapsedMs = System.currentTimeMillis() - startMs;
        assertEquals(Controller_Engine.StartResult.MISSING_BINARY, missingRes,
                "restartEngine on missing binary must return MISSING_BINARY");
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

        // 3. Game-over auto-termination & result assignment in PLAY/PLAYOUT modes (mainFrameRef == null -> no dialog)
        assertGameOverResult(model, ws, ctrl,
                new Board(FOOLS_MATE_FEN),
                Model_JFXChess.MODE_PLAY_WHITE, CONSTANTS.RES_BLACK_WINS, RESULT_BLACK_WINS,
                "White checkmated -> 0-1");

        assertGameOverResult(model, ws, ctrl,
                new Board(BLACK_MATED_FEN),
                Model_JFXChess.MODE_PLAYOUT_POSITION, CONSTANTS.RES_WHITE_WINS, RESULT_WHITE_WINS,
                "Black checkmated in playout -> 1-0");

        assertGameOverResult(model, ws, ctrl,
                new Board("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1"),
                Model_JFXChess.MODE_PLAY_WHITE, CONSTANTS.RES_DRAW, RESULT_DRAW,
                "Stalemate -> draw");

        assertGameOverResult(model, ws, ctrl,
                new Board("4k3/8/8/8/8/8/4N3/4K3 w - - 0 1"),
                Model_JFXChess.MODE_PLAY_BLACK, CONSTANTS.RES_DRAW, RESULT_DRAW,
                "Insufficient material -> draw");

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
        repSess.markClean();
        repSess.setMode(Model_JFXChess.MODE_PLAY_WHITE);
        AtomicInteger repTreeEvents = new AtomicInteger(0);
        PropertyChangeListener repTreeListener = evt -> {
            if ("treeChanged".equals(evt.getPropertyName())) {
                repTreeEvents.incrementAndGet();
            }
        };
        model.addListener(repTreeListener);
        try {
            ctrl.handleNewBoardPosition(repSess);
        } finally {
            model.removeListener(repTreeListener);
        }
        assertEquals(Model_JFXChess.MODE_ENTER_MOVES, repSess.getMode(), "3-fold switches to ENTER_MOVES");
        assertEquals(CONSTANTS.RES_DRAW, repGame.getResult(), "3-fold sets RES_DRAW");
        assertEquals(RESULT_DRAW, repGame.getHeader(HEADER_RESULT), "3-fold sets [Result] header");
        assertTrue(repSess.isDirty(), "3-fold game-over must mark session dirty");
        assertTrue(repTreeEvents.get() >= 1, "3-fold game-over must fire treeChanged");

        // 4. Regression T55 (c): bestmove (none), 0000, blank, short, and malformed payloads must not throw
        verifyBestmoveNoneGuards(model, ws, ctrl);

        // 5. Regression T55 (d): mock UCI process verifies readyok barrier for setoption/position and stop discard
        verifyUciBarrierAndDiscard();

        // 6. Regression T57: full-game analysis termination, mate sign logic, and per-tab isolation
        verifyGameAnalysisZeroOnePly(model, ws, ctrl);
        verifyGameAnalysisMateSigns(model, ws, ctrl);
        verifyGameAnalysisTabSwitch(model, ws, ctrl);

        // 7. Regression T58: Play/Playout side-to-move, StartResult, missing binary, close/setGame reset
        verifyPlayPlayoutAndReset(model, ws, ctrl);
        verifySessionResetFlags(model, ws, ctrl);

        for (GameSession s : new ArrayList<>(ws.getSessions())) {
            s.close();
        }
    }

    private static Game createGameWithMoves(String... uciMoves) {
        Game game = new Game();
        game.getRootNode().setBoard(new Board(true));
        for (String uci : uciMoves) {
            game.applyMove(new Move(uci));
        }
        return game;
    }

    // Verify T57 (a)+(b): 0-ply guard, 1-ply root analysis & termination, and engine copy isolation.
    private static void verifyGameAnalysisZeroOnePly(Model_JFXChess model, Workspace ws, Controller_Engine ctrl) {
        model.selectedAnalysisEngine.setMultiPV(3);
        model.selectedAnalysisEngine.setUciLimitStrength(true);

        // (a) 0-ply game returns cleanly in MODE_ENTER_MOVES without mutating singleton engine.
        Game zeroGame = createGameWithMoves();
        GameSession zeroSess = ws.createSession(zeroGame);
        zeroSess.setMode(Model_JFXChess.MODE_ANALYSIS);
        model.setGameSession(zeroSess);

        ctrl.activateGameAnalysisMode();
        assertEquals(Model_JFXChess.MODE_ENTER_MOVES, zeroSess.getMode(),
                "0-ply game analysis must return cleanly in MODE_ENTER_MOVES");
        assertTrue(!zeroSess.isBlockGui(), "0-ply game analysis must not lock GUI");
        assertEquals(3, model.selectedAnalysisEngine.getMultiPV(),
                "0-ply game analysis must not mutate selectedAnalysisEngine MultiPV");

        // (b) 1-ply game analyzes root -> ply 1 once and terminates cleanly without looping.
        GameSession oneSess = ws.createSession(createGameWithMoves("g2g4"));
        Game oneGame = oneSess.getGame();
        model.setGameSession(oneSess);
        model.setGameAnalysisForPlayer(Model_JFXChess.BOTH_PLAYERS);
        model.setGameAnalysisThreshold(0.5);

        ctrl.activateGameAnalysisMode();
        assertEquals(Model_JFXChess.MODE_GAME_ANALYSIS, oneSess.getMode(),
                "1-ply game analysis must enter MODE_GAME_ANALYSIS");
        assertTrue(oneSess.isBlockGui(), "Active game analysis must lock session GUI");
        assertEquals(3, model.selectedAnalysisEngine.getMultiPV(),
                "Game analysis must copy selectedAnalysisEngine rather than mutate MultiPV");
        assertTrue(model.selectedAnalysisEngine.getUciLimitStrength(),
                "Game analysis must copy selectedAnalysisEngine rather than mutate LimitStrength");
        assertTrue(oneSess.getActiveEngine() != model.selectedAnalysisEngine,
                "Session must hold an isolated engine copy");
        assertEquals(1, oneSess.getActiveEngine().getMultiPV(),
                "Session analysis engine copy must use MultiPV 1");
        assertTrue(!oneSess.getActiveEngine().getUciLimitStrength(),
                "Session analysis engine copy must disable LimitStrength");

        GameNode root = oneGame.getRootNode();
        GameNode ply1 = root.getVariation(0);
        assertEquals(ply1, oneGame.getCurrentNode(), "Game analysis must start at leaf ply 1");

        // Leaf response steps back to root while keeping game analysis active and GUI locked.
        ctrl.handleBestMove(oneSess,
                "BESTMOVE|d7d5|-150|d7d5|false|0|" + ply1.getBoard().getZobrist());
        assertEquals(root, oneGame.getCurrentNode(), "1-ply leaf must step back to root");
        assertEquals(Model_JFXChess.MODE_GAME_ANALYSIS, oneSess.getMode(),
                "Must stay in MODE_GAME_ANALYSIS until root is evaluated");
        assertTrue(oneSess.isBlockGui(), "GUI must stay locked while analysis is still running");

        // Root response flags 1. g4 blunder and terminates cleanly in MODE_ENTER_MOVES.
        ctrl.handleBestMove(oneSess,
                "BESTMOVE|e2e4|30|e2e4 e7e5|false|0|" + root.getBoard().getZobrist());
        assertEquals(2, root.getVariations().size(), "1-ply move 1 blunder must insert sideline");
        assertEquals("e4", root.getVariation(1).getSan(), "Move 1 sideline must be e4");
        assertEquals("-1.50", root.getVariation(0).getComment(), "Move 1 blunder comment");
        assertEquals("0.30", root.getVariation(1).getComment(), "Move 1 best eval comment");
        assertEquals(Model_JFXChess.MODE_ENTER_MOVES, oneSess.getMode(),
                "1-ply analysis must terminate in MODE_ENTER_MOVES");
        assertTrue(!oneSess.isBlockGui(), "Finished analysis must unlock session GUI");

        // Trailing duplicate bestmove after termination must be ignored without looping.
        ctrl.handleBestMove(oneSess,
                "BESTMOVE|d2d4|25|d2d4|false|0|" + root.getBoard().getZobrist());
        assertEquals(2, root.getVariations().size(), "Duplicate bestmove after finish must be ignored");
        assertEquals(Model_JFXChess.MODE_ENTER_MOVES, oneSess.getMode(),
                "Mode must remain MODE_ENTER_MOVES after duplicate bestmove");

        model.selectedAnalysisEngine.setMultiPV(1);
        model.selectedAnalysisEngine.setUciLimitStrength(false);
    }

    // Verify T57 (c)+(d)+(e): side-to-move mate sign semantics in all mate branches.
    private static void verifyGameAnalysisMateSigns(Model_JFXChess model, Workspace ws, Controller_Engine ctrl) {
        // (c) Delivering forced mate (childMateInMoves < 0) and mate-to-mate execution must NOT be flagged.
        GameSession deliverSess = ws.createSession(createGameWithMoves("a2a3", "a7a6", "b2b3", "b7b6"));
        Game deliverGame = deliverSess.getGame();
        deliverGame.goToLeaf();
        model.setGameSession(deliverSess);
        deliverSess.setGameAnalysisForPlayer(Model_JFXChess.BOTH_PLAYERS);
        deliverSess.setGameAnalysisThreshold(0.5);
        deliverSess.setMode(Model_JFXChess.MODE_GAME_ANALYSIS);

        GameNode dPly4 = deliverGame.getCurrentNode();
        GameNode dPly3 = dPly4.getParent();
        GameNode dPly2 = dPly3.getParent();
        GameNode dPly1 = dPly2.getParent();
        GameNode dRoot = deliverGame.getRootNode();

        // Leaf (ply 4, White to move): White is getting mated in 2 (-2) -> Black forced mate on ply 4!
        ctrl.handleBestMove(deliverSess,
                "BESTMOVE|c2c3|0|c2c3|true|-2|" + dPly4.getBoard().getZobrist());
        // Ply 3 (Black to move): engine previously saw cp (-800, not mate); childMateInMoves == -2 -> NOT flagged!
        ctrl.handleBestMove(deliverSess,
                "BESTMOVE|e7e5|-800|e7e5|false|0|" + dPly3.getBoard().getZobrist());
        assertEquals(1, dPly3.getVariations().size(),
                "Forcing mate (!currentIsMate && childMateInMoves < 0) must NOT be flagged");
        assertEquals("", dPly3.getVariation(0).getComment(),
                "Forcing mate must not attach blunder comment");

        // Ply 2 (White to move): White getting mated (-3); child was cp (-800) -> escaping mate (-3) NOT flagged!
        ctrl.handleBestMove(deliverSess,
                "BESTMOVE|e2e4|0|e2e4|true|-3|" + dPly2.getBoard().getZobrist());
        assertEquals(1, dPly2.getVariations().size(),
                "Escaping mate (currentIsMate && currentMateInMoves < 0) must NOT be flagged");
        assertEquals("", dPly2.getVariation(0).getComment(),
                "Escaping mate must not attach missed-mate comment");

        // Ply 1 (Black to move): Black had mate (+3), child (White) getting mated (-3) -> NOT flagged!
        ctrl.handleBestMove(deliverSess,
                "BESTMOVE|e7e5|0|e7e5|true|3|" + dPly1.getBoard().getZobrist());
        assertEquals(1, dPly1.getVariations().size(),
                "Executing forced mate (currentMate > 0 && childMate < 0) must NOT be flagged");

        // Root (White to move): White already getting mated (-4), child (Black) has mate (+3) -> NOT flagged!
        ctrl.handleBestMove(deliverSess,
                "BESTMOVE|e2e4|0|e2e4|true|-4|" + dRoot.getBoard().getZobrist());
        assertEquals(1, dRoot.getVariations().size(),
                "Already getting mated (currentMate < 0 && childMate > 0) must NOT be flagged");
        assertEquals(Model_JFXChess.MODE_ENTER_MOVES, deliverSess.getMode(),
                "Analysis must finish cleanly after evaluating root");

        // (d)+(e) Positive mate signs MUST be flagged; negative mate signs MUST NOT be flagged.
        GameSession flagSess = ws.createSession(createGameWithMoves("a2a3", "a7a6", "b2b3", "b7b6", "c2c3"));
        Game flagGame = flagSess.getGame();
        flagGame.goToLeaf();
        model.setGameSession(flagSess);
        flagSess.setGameAnalysisForPlayer(Model_JFXChess.BOTH_PLAYERS);
        flagSess.setGameAnalysisThreshold(0.5);
        flagSess.setMode(Model_JFXChess.MODE_GAME_ANALYSIS);

        GameNode fPly5 = flagGame.getCurrentNode();
        GameNode fPly4 = fPly5.getParent();
        GameNode fPly3 = fPly4.getParent();
        GameNode fPly2 = fPly3.getParent();
        GameNode fPly1 = fPly2.getParent();
        GameNode fRoot = flagGame.getRootNode();

        // Leaf (ply 5, Black to move): Black has forced mate in 2 (+2)
        ctrl.handleBestMove(flagSess,
                "BESTMOVE|e7e5|0|e7e5|true|2|" + fPly5.getBoard().getZobrist());
        // Ply 4 (White to move): eval was +0.20 (no mate), walked into Black mate (+2) -> MUST flag #-2!
        ctrl.handleBestMove(flagSess,
                "BESTMOVE|d2d4|20|d2d4|false|0|" + fPly4.getBoard().getZobrist());
        assertEquals(2, fPly4.getVariations().size(),
                "Walking into opponent mate (childMateInMoves > 0) must be flagged");
        assertEquals("#-2", fPly4.getVariation(0).getComment(), "White walked into Black mate #-2");
        assertEquals("0.20", fPly4.getVariation(1).getComment(), "Best alternative eval comment");

        // Ply 3 (Black to move): Black getting mated (-2), child was cp (+0.20) -> escaped mate, NOT flagged!
        ctrl.handleBestMove(flagSess,
                "BESTMOVE|d7d5|0|d7d5|true|-2|" + fPly3.getBoard().getZobrist());
        assertEquals(1, fPly3.getVariations().size(),
                "Black escaping mate (currentMateInMoves < 0) must NOT be flagged");

        // Ply 2 (White to move): White had mate (+2), child (Black) getting mated (-2) -> NOT flagged;
        // then test missed mate & mate-into-mate on ply 1 and root.
        ctrl.handleBestMove(flagSess,
                "BESTMOVE|e2e4|0|e2e4|true|2|" + fPly2.getBoard().getZobrist());
        assertEquals(1, fPly2.getVariations().size(),
                "White continuing forced mate (currentMate > 0 && childMate < 0) must NOT be flagged");

        // Ply 1 (Black to move): Black had mate (+3), walked into White mate (+2) -> MUST flag #-3 / #2!
        ctrl.handleBestMove(flagSess,
                "BESTMOVE|e7e5|0|e7e5|true|3|" + fPly1.getBoard().getZobrist());
        assertEquals(2, fPly1.getVariations().size(),
                "Both mate (currentMate > 0 && childMate > 0) must be flagged");
        assertEquals("#2", fPly1.getVariation(0).getComment(), "Black walked into White mate #2");
        assertEquals("#-3", fPly1.getVariation(1).getComment(), "Black missed own mate #-3");

        // Root (White to move): White had mate (+4), walked into Black mate (+3) -> MUST flag #4 / #-3!
        ctrl.handleBestMove(flagSess,
                "BESTMOVE|d2d4|0|d2d4|true|4|" + fRoot.getBoard().getZobrist());
        assertEquals(2, fRoot.getVariations().size(),
                "White mate-into-mate at root must be flagged");
        assertEquals("#-3", fRoot.getVariation(0).getComment(), "White walked into Black mate #-3");
        assertEquals("#4", fRoot.getVariation(1).getComment(), "White missed own mate #4");
        assertEquals(Model_JFXChess.MODE_ENTER_MOVES, flagSess.getMode(),
                "Analysis must terminate cleanly at root");

        // Also verify checkmate leaf (delivering checkmate: childMateInMoves == 0) is NOT flagged.
        GameSession mateLeafSess = ws.createSession(createGameWithMoves("f2f3", "e7e5", "g2g4", "d8h4"));
        Game mateLeafGame = mateLeafSess.getGame();
        model.setGameSession(mateLeafSess);
        model.setGameAnalysisForPlayer(Model_JFXChess.BOTH_PLAYERS);
        ctrl.activateGameAnalysisMode();
        GameNode mlLeaf = mateLeafGame.getCurrentNode();
        GameNode mlParent = mlLeaf.getParent();
        assertTrue(mlLeaf.getBoard().isCheckmate(), "Fool's mate leaf must be checkmate");
        assertTrue(mateLeafSess.isCurrentMate() && mateLeafSess.getCurrentMateInMoves() == 0,
                "Checkmate leaf must initialize per-session mate-in-0");

        ctrl.handleBestMove(mateLeafSess,
                "BESTMOVE|(none)|0||true|0|" + mlLeaf.getBoard().getZobrist());
        assertEquals(mlParent, mateLeafGame.getCurrentNode(), "Checkmate leaf steps to parent");
        // Engine did not report mate at parent (cp -900), child is checkmate (0) -> must NOT flag!
        ctrl.handleBestMove(mateLeafSess,
                "BESTMOVE|d7d5|-900|d7d5|false|0|" + mlParent.getBoard().getZobrist());
        assertEquals(1, mlParent.getVariations().size(),
                "Delivering checkmate (childMateInMoves == 0) must NOT be flagged");

        // Also verify White missed mate (currentIsMate && !childIsMate && currentMateInMoves > 0 -> #2).
        GameSession missedWhiteSess = ws.createSession(createGameWithMoves("a2a3"));
        Game missedWhiteGame = missedWhiteSess.getGame();
        missedWhiteGame.goToLeaf();
        model.setGameSession(missedWhiteSess);
        missedWhiteSess.setGameAnalysisForPlayer(Model_JFXChess.BOTH_PLAYERS);
        missedWhiteSess.setMode(Model_JFXChess.MODE_GAME_ANALYSIS);
        GameNode mwRoot = missedWhiteGame.getRootNode();
        GameNode mwLeaf = mwRoot.getVariation(0);

        ctrl.handleBestMove(missedWhiteSess,
                "BESTMOVE|e7e5|50|e7e5|false|0|" + mwLeaf.getBoard().getZobrist());
        ctrl.handleBestMove(missedWhiteSess,
                "BESTMOVE|e2e4|0|e2e4|true|2|" + mwRoot.getBoard().getZobrist());
        assertEquals(2, mwRoot.getVariations().size(),
                "White missed mate (currentMateInMoves > 0) must be flagged");
        assertEquals("0.50", mwRoot.getVariation(0).getComment(), "Mainline eval after missed mate");
        assertEquals("#2", mwRoot.getVariation(1).getComment(), "White missed mate comment #2");
    }

    // Verify T57 (f): switching active tab mid-analysis keeps both originating and new tab isolated.
    private static void verifyGameAnalysisTabSwitch(Model_JFXChess model, Workspace ws, Controller_Engine ctrl) {
        GameSession tab1 = ws.createSession(createGameWithMoves("a2a3", "a7a6", "b2b3"));
        Game tab1Game = tab1.getGame();
        model.setGameSession(tab1);
        model.setGameAnalysisForPlayer(Model_JFXChess.BOTH_PLAYERS);
        model.setGameAnalysisThreshold(0.5);

        ctrl.activateGameAnalysisMode();
        assertEquals(Model_JFXChess.MODE_GAME_ANALYSIS, tab1.getMode(),
                "Tab 1 must be in MODE_GAME_ANALYSIS");
        assertTrue(tab1.isBlockGui(), "Tab 1 GUI must be locked during analysis");

        GameNode t1Root = tab1Game.getRootNode();
        GameNode t1Ply1 = t1Root.getVariation(0);
        GameNode t1Ply2 = t1Ply1.getVariation(0);
        GameNode t1Ply3 = t1Ply2.getVariation(0);

        // Process leaf (ply 3) while Tab 1 is still active -> steps to ply 2.
        ctrl.handleBestMove(tab1,
                "BESTMOVE|b7b6|-180|b7b6|false|0|" + t1Ply3.getBoard().getZobrist());
        assertEquals(t1Ply2, tab1Game.getCurrentNode(), "Tab 1 stepped back to ply 2");

        // Switch active tab to Tab 2 mid-analysis with conflicting settings.
        GameSession tab2 = ws.createSession(createGameWithMoves("e2e4", "e7e5"));
        Game tab2Game = tab2.getGame();
        tab2Game.goToLeaf();
        GameNode t2Leaf = tab2Game.getCurrentNode();
        tab2.setGameAnalysisForPlayer(CONSTANTS.IBLACK);
        tab2.setGameAnalysisThreshold(9.0);
        tab2.markClean();
        model.setGameSession(tab2);

        // Continue Tab 1 analysis completely in the background while Tab 2 is active.
        // Ply 2 (White to move): best d2d4 (+30) vs child (-180) -> White blunder!
        ctrl.handleBestMove(tab1,
                "BESTMOVE|d2d4|30|d2d4|false|0|" + t1Ply2.getBoard().getZobrist());
        assertEquals(2, t1Ply2.getVariations().size(),
                "Background Tab 1 must annotate ply 2 using Tab 1's threshold/player settings");
        assertEquals(t1Ply1, tab1Game.getCurrentNode(), "Background Tab 1 stepped to ply 1");

        // Ply 1 (Black to move): best e7e5 (-100) vs child (+30) -> Black blunder (move 2 analyzed)!
        ctrl.handleBestMove(tab1,
                "BESTMOVE|e7e5|-100|e7e5|false|0|" + t1Ply1.getBoard().getZobrist());
        assertEquals(2, t1Ply1.getVariations().size(),
                "Background Tab 1 must annotate ply 1 (move 2)");
        assertEquals(t1Root, tab1Game.getCurrentNode(), "Background Tab 1 stepped to root");

        // Root (White to move): best e2e4 (+20) vs child (-100) -> White blunder (move 1 analyzed) & finish!
        ctrl.handleBestMove(tab1,
                "BESTMOVE|e2e4|20|e2e4|false|0|" + t1Root.getBoard().getZobrist());
        assertEquals(2, t1Root.getVariations().size(),
                "Background Tab 1 must annotate root (move 1)");
        assertEquals(Model_JFXChess.MODE_ENTER_MOVES, tab1.getMode(),
                "Background Tab 1 must finish cleanly in MODE_ENTER_MOVES");
        assertTrue(!tab1.isBlockGui(), "Background Tab 1 must unlock GUI on finish");

        // Tab 2 must remain active and completely untouched.
        assertEquals(tab2, model.getGameSession(), "Active tab must remain Tab 2");
        assertEquals(t2Leaf, tab2Game.getCurrentNode(), "Tab 2 current node must not be altered");
        assertEquals(Model_JFXChess.MODE_ENTER_MOVES, tab2.getMode(), "Tab 2 mode must stay ENTER_MOVES");
        assertTrue(!tab2.isBlockGui(), "Tab 2 GUI must stay unlocked");
        assertTrue(!tab2.isDirty(), "Tab 2 must not be marked dirty by Tab 1 analysis");
        assertEquals(1, tab2Game.getRootNode().getVariations().size(),
                "Tab 2 game tree must not receive Tab 1 sidelines");
        assertEquals("", tab2.getCurrentBestPv(), "Tab 2 analysis PV state must remain untouched");
        assertEquals(0, tab2.getCurrentBestEval(), "Tab 2 analysis eval state must remain untouched");
        assertTrue(!tab2.isCurrentMate() && !tab2.isChildMate(),
                "Tab 2 mate state must remain untouched");
    }

    // Verify T58: Play White/Black side-to-move, Playout blockGui, missing binary, and already game-over guards.
    private static void verifyPlayPlayoutAndReset(Model_JFXChess model, Workspace ws, Controller_Engine ctrl) {
        Path tempDir = null;
        Engine origSelectedAnalysis = model.selectedAnalysisEngine;
        List<GameSession> liveSessions = new ArrayList<>();
        try {
            tempDir = Files.createTempDirectory("jfxchess_play_t58_");

            // (a) Play White on Black-to-move FEN with live engine -> locks GUI and queries engine.
            Path logWOnB = tempDir.resolve("play_w_on_b.log");
            Engine engWOnB = createLiveMockEngine("PlayWOnB", createPlayLogScript(tempDir, "w_on_b", logWOnB));
            Game gWOnB = new Game();
            gWOnB.getRootNode().setBoard(new Board(BLACK_TO_MOVE_FEN));
            GameSession sWOnB = ws.createSession(gWOnB);
            liveSessions.add(sWOnB);
            model.setGameSession(sWOnB);

            Controller_Engine.StartResult liveRes = ctrl.restartEngine(sWOnB, engWOnB);
            assertEquals(Controller_Engine.StartResult.STARTED, liveRes,
                    "restartEngine on live engine binary must return STARTED");

            // Regression B06: switching from a running engine to a corrupt existing file must fail, not see old process.
            Path badBinary = tempDir.resolve("not_an_executable.bin");
            Files.writeString(badBinary, "corrupt");
            Engine badEng = new Engine();
            badEng.setName("BadBinary");
            badEng.setPath(badBinary.toAbsolutePath().toString());
            Controller_Engine.StartResult badRes = ctrl.restartEngine(sWOnB, badEng);
            assertEquals(Controller_Engine.StartResult.MISSING_BINARY, badRes,
                    "restartEngine to unlaunchable existing file while old engine is running must return MISSING_BINARY");
            ctrl.stopEngine(sWOnB);

            Path logWOnB2 = tempDir.resolve("play_w_on_b2.log");
            Engine engWOnB2 = createLiveMockEngine("PlayWOnB2", createPlayLogScript(tempDir, "w_on_b2", logWOnB2));
            ctrl.activatePlayWhiteMode(sWOnB, engWOnB2);
            assertEquals(Model_JFXChess.MODE_PLAY_WHITE, sWOnB.getMode(),
                    "Play White on Black-to-move must enter MODE_PLAY_WHITE");
            assertTrue(sWOnB.isBlockGui(),
                    "Play White on Black-to-move with started engine must lock GUI");
            assertTrue(waitUntil(() -> hasLogPrefix(logWOnB2, "go movetime "), CHILD_BOOT_TIMEOUT_MS),
                    "Play White on Black-to-move must query engine with go movetime");
            ctrl.stopEngine(sWOnB);

            // (b) Play White on White-to-move FEN with live engine -> GUI unlocked, engine NOT queried.
            Path logWOnW = tempDir.resolve("play_w_on_w.log");
            Engine engWOnW = createLiveMockEngine("PlayWOnW", createPlayLogScript(tempDir, "w_on_w", logWOnW));
            Game gWOnW = new Game();
            gWOnW.getRootNode().setBoard(new Board(true));
            GameSession sWOnW = ws.createSession(gWOnW);
            liveSessions.add(sWOnW);
            model.setGameSession(sWOnW);

            ctrl.activatePlayWhiteMode(sWOnW, engWOnW);
            assertEquals(Model_JFXChess.MODE_PLAY_WHITE, sWOnW.getMode(),
                    "Play White on White-to-move must enter MODE_PLAY_WHITE");
            assertTrue(!sWOnW.isBlockGui(),
                    "Play White on White-to-move must keep GUI unlocked");
            assertTrue(waitUntil(() -> countLogExact(logWOnW, "isready") >= 2, CHILD_BOOT_TIMEOUT_MS),
                    "Play White init handshake did not complete");
            assertTrue(!hasLogPrefix(logWOnW, "go movetime "),
                    "Play White on White-to-move must NOT query engine");
            ctrl.stopEngine(sWOnW);

            // (c) Play Black on Black-to-move FEN with live engine -> GUI unlocked, engine NOT queried.
            Path logBOnB = tempDir.resolve("play_b_on_b.log");
            Engine engBOnB = createLiveMockEngine("PlayBOnB", createPlayLogScript(tempDir, "b_on_b", logBOnB));
            Game gBOnB = new Game();
            gBOnB.getRootNode().setBoard(new Board(BLACK_TO_MOVE_FEN));
            GameSession sBOnB = ws.createSession(gBOnB);
            liveSessions.add(sBOnB);
            model.setGameSession(sBOnB);

            ctrl.activatePlayBlackMode(sBOnB, engBOnB);
            assertEquals(Model_JFXChess.MODE_PLAY_BLACK, sBOnB.getMode(),
                    "Play Black on Black-to-move must enter MODE_PLAY_BLACK");
            assertTrue(!sBOnB.isBlockGui(),
                    "Play Black on Black-to-move must NOT lock GUI");
            assertTrue(waitUntil(() -> countLogExact(logBOnB, "isready") >= 2, CHILD_BOOT_TIMEOUT_MS),
                    "Play Black init handshake did not complete");
            assertTrue(!hasLogPrefix(logBOnB, "go movetime "),
                    "Play Black on Black-to-move must NOT query engine");
            ctrl.stopEngine(sBOnB);

            // (d) Play Black on White-to-move FEN with live engine -> locks GUI and queries engine.
            Path logBOnW = tempDir.resolve("play_b_on_w.log");
            Engine engBOnW = createLiveMockEngine("PlayBOnW", createPlayLogScript(tempDir, "b_on_w", logBOnW));
            Game gBOnW = new Game();
            gBOnW.getRootNode().setBoard(new Board(true));
            GameSession sBOnW = ws.createSession(gBOnW);
            liveSessions.add(sBOnW);
            model.setGameSession(sBOnW);

            ctrl.activatePlayBlackMode(sBOnW, engBOnW);
            assertEquals(Model_JFXChess.MODE_PLAY_BLACK, sBOnW.getMode(),
                    "Play Black on White-to-move must enter MODE_PLAY_BLACK");
            assertTrue(sBOnW.isBlockGui(),
                    "Play Black on White-to-move with started engine must lock GUI");
            assertTrue(waitUntil(() -> hasLogPrefix(logBOnW, "go movetime "), CHILD_BOOT_TIMEOUT_MS),
                    "Play Black on White-to-move must query engine with go movetime");
            ctrl.stopEngine(sBOnW);

            // (e) Playout with live engine -> sets blockGui=true and queries engine.
            Path logPlayout = tempDir.resolve("playout.log");
            Engine engPlayout = createLiveMockEngine("PlayoutEng", createPlayLogScript(tempDir, "playout", logPlayout));
            model.selectedAnalysisEngine = engPlayout;
            Game gPlayout = new Game();
            gPlayout.getRootNode().setBoard(new Board(true));
            GameSession sPlayout = ws.createSession(gPlayout);
            liveSessions.add(sPlayout);
            model.setGameSession(sPlayout);

            ctrl.activatePlayoutPositionMode(sPlayout);
            assertEquals(Model_JFXChess.MODE_PLAYOUT_POSITION, sPlayout.getMode(),
                    "Playout with live engine must enter MODE_PLAYOUT_POSITION");
            assertTrue(sPlayout.isBlockGui(),
                    "Playout with started engine must set blockGui=true");
            assertTrue(waitUntil(() -> hasLogPrefix(logPlayout, "go movetime "), CHILD_BOOT_TIMEOUT_MS),
                    "Playout with started engine must query engine");
            long playoutRootZobrist = sPlayout.getGame().getCurrentNode().getBoard().getZobrist();
            ctrl.handleBestMove(sPlayout, "BESTMOVE|e2e4|0|e2e4|false|0|" + playoutRootZobrist);
            assertTrue(sPlayout.isBlockGui(),
                    "Playout must keep GUI locked after move 1");
            ctrl.stopEngine(sPlayout);

            // (f) Missing binary in headless mode (mainFrameRef == null) must NEVER lock GUI.
            Engine missingEng = new Engine();
            missingEng.setName("MissingPlayEng");
            missingEng.setPath(tempDir.resolve("does_not_exist.exe").toAbsolutePath().toString());

            Game gMissW = new Game();
            gMissW.getRootNode().setBoard(new Board(BLACK_TO_MOVE_FEN));
            GameSession sMissW = ws.createSession(gMissW);
            model.setGameSession(sMissW);
            ctrl.activatePlayWhiteMode(sMissW, missingEng);
            assertEquals(Model_JFXChess.MODE_PLAY_WHITE, sMissW.getMode(),
                    "Headless missing binary keeps MODE_PLAY_WHITE contract");
            assertTrue(!sMissW.isBlockGui(),
                    "Missing binary in Play White must NEVER lock GUI");

            Game gMissB = new Game();
            gMissB.getRootNode().setBoard(new Board(true));
            GameSession sMissB = ws.createSession(gMissB);
            model.setGameSession(sMissB);
            ctrl.activatePlayBlackMode(sMissB, missingEng);
            assertEquals(Model_JFXChess.MODE_PLAY_BLACK, sMissB.getMode(),
                    "Headless missing binary keeps MODE_PLAY_BLACK contract");
            assertTrue(!sMissB.isBlockGui(),
                    "Missing binary in Play Black must NEVER lock GUI");

            model.selectedAnalysisEngine = missingEng;
            Game gMissP = new Game();
            gMissP.getRootNode().setBoard(new Board(true));
            GameSession sMissP = ws.createSession(gMissP);
            model.setGameSession(sMissP);
            ctrl.activatePlayoutPositionMode(sMissP);
            assertEquals(Model_JFXChess.MODE_PLAYOUT_POSITION, sMissP.getMode(),
                    "Headless missing binary keeps MODE_PLAYOUT_POSITION contract");
            assertTrue(!sMissP.isBlockGui(),
                    "Missing binary in Playout must NEVER lock GUI");

            // (g) Already checkmate/stalemate/draw board stays in MODE_ENTER_MOVES with blockGui=false.
            Game gMate = new Game();
            gMate.getRootNode().setBoard(new Board(FOOLS_MATE_FEN));
            GameSession sMate = ws.createSession(gMate);
            model.setGameSession(sMate);

            ctrl.activatePlayWhiteMode(sMate, engWOnB);
            assertEquals(Model_JFXChess.MODE_ENTER_MOVES, sMate.getMode(),
                    "Play White on checkmate board must stay in MODE_ENTER_MOVES");
            assertTrue(!sMate.isBlockGui(), "Play White on checkmate board must not lock GUI");

            ctrl.activatePlayBlackMode(sMate, engBOnW);
            assertEquals(Model_JFXChess.MODE_ENTER_MOVES, sMate.getMode(),
                    "Play Black on checkmate board must stay in MODE_ENTER_MOVES");
            assertTrue(!sMate.isBlockGui(), "Play Black on checkmate board must not lock GUI");

            model.selectedAnalysisEngine = engPlayout;
            ctrl.activatePlayoutPositionMode(sMate);
            assertEquals(Model_JFXChess.MODE_ENTER_MOVES, sMate.getMode(),
                    "Playout on checkmate board must stay in MODE_ENTER_MOVES");
            assertTrue(!sMate.isBlockGui(), "Playout on checkmate board must not lock GUI");
        } catch (AssertionError ae) {
            throw ae;
        } catch (Exception e) {
            throw new AssertionError("verifyPlayPlayoutAndReset failed", e);
        } finally {
            model.selectedAnalysisEngine = origSelectedAnalysis;
            for (GameSession live : liveSessions) {
                live.close();
            }
            deleteDirQuietly(tempDir);
        }
    }

    // Verify T58: GameSession.close() resets mode, activateAnalysisMode() & setGame() clear previousPlayMode & stale.
    private static void verifySessionResetFlags(Model_JFXChess model, Workspace ws, Controller_Engine ctrl) {
        // 1. activateAnalysisMode() clears previousPlayMode to MODE_ENTER_MOVES.
        Game gAna = new Game();
        gAna.getRootNode().setBoard(new Board(true));
        GameSession sAna = ws.createSession(gAna);
        model.setGameSession(sAna);
        sAna.setPreviousPlayMode(Model_JFXChess.MODE_PLAY_WHITE);
        ctrl.activateAnalysisMode(sAna);
        assertEquals(Model_JFXChess.MODE_ENTER_MOVES, sAna.getPreviousPlayMode(),
                "activateAnalysisMode() must clear previousPlayMode to MODE_ENTER_MOVES");

        // 2. GameSession.setGame() clears stale (firing staleChanged) and clears previousPlayMode.
        Game gStale = new Game();
        gStale.getRootNode().setBoard(new Board(true));
        GameSession sStale = ws.createSession(gStale);
        sStale.markStale();
        sStale.setPreviousPlayMode(Model_JFXChess.MODE_PLAY_BLACK);
        assertTrue(sStale.isStale(), "Precondition: session must be stale");

        AtomicBoolean staleClearedEvt = new AtomicBoolean(false);
        sStale.addPropertyChangeListener(evt -> {
            if ("staleChanged".equals(evt.getPropertyName())
                    && Boolean.TRUE.equals(evt.getOldValue())
                    && Boolean.FALSE.equals(evt.getNewValue())) {
                staleClearedEvt.set(true);
            }
        });
        Game replacement = new Game();
        replacement.getRootNode().setBoard(new Board(true));
        sStale.setGame(replacement);
        assertTrue(!sStale.isStale(), "GameSession.setGame() must clear stale flag");
        assertTrue(staleClearedEvt.get(), "GameSession.setGame() must fire staleChanged(true -> false)");
        assertEquals(Model_JFXChess.MODE_ENTER_MOVES, sStale.getPreviousPlayMode(),
                "GameSession.setGame() must clear previousPlayMode to MODE_ENTER_MOVES");

        // 3. GameSession.close() resets mode to MODE_ENTER_MOVES and cancels pending book timer.
        Game gClose = new Game();
        gClose.getRootNode().setBoard(new Board(true));
        GameSession sClose = ws.createSession(gClose);
        sClose.setMode(Model_JFXChess.MODE_PLAY_WHITE);
        sClose.scheduleBookMove(PENDING_BOOK_DELAY_SECS * 1000, () -> { });
        Timer closeTimer = readPendingBookTimer(sClose);
        assertTrue(closeTimer != null && closeTimer.isRunning(),
                "Precondition: pending book timer must be running before close()");
        sClose.close();
        assertEquals(Model_JFXChess.MODE_ENTER_MOVES, sClose.getMode(),
                "GameSession.close() must reset mode to MODE_ENTER_MOVES");
        assertTrue(!closeTimer.isRunning() && readPendingBookTimer(sClose) == null,
                "GameSession.close() must stop and clear pending book timer");
    }

    private static Engine createLiveMockEngine(String name, Path script) {
        Engine eng = new Engine();
        eng.setName(name);
        eng.setPath(script.toAbsolutePath().toString());
        return eng;
    }

    private static boolean hasLogPrefix(Path logFile, String prefix) {
        for (String line : readLogLines(logFile)) {
            if (line.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static int countLogExact(Path logFile, String expected) {
        int count = 0;
        for (String line : readLogLines(logFile)) {
            if (expected.equals(line)) {
                count++;
            }
        }
        return count;
    }

    private static List<String> readLogLines(Path logFile) {
        if (!Files.exists(logFile)) {
            return Collections.emptyList();
        }
        try {
            return Files.readAllLines(logFile, StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            return Collections.emptyList();
        }
    }

    // Verify Controller_Engine.handleBestMove() ignores (none), 0000, blank, and malformed bestmove payloads.
    private static void verifyBestmoveNoneGuards(Model_JFXChess model, Workspace ws, Controller_Engine ctrl) {
        Game g = new Game();
        g.getRootNode().setBoard(new Board(FOOLS_MATE_FEN));
        GameSession sess = ws.createSession(g);
        model.setGameSession(sess);
        sess.setMode(Model_JFXChess.MODE_PLAY_WHITE);
        long zobrist = sess.getGame().getCurrentNode().getBoard().getZobrist();

        String[] ignoredPayloads = {
            "BESTMOVE|(none)|" + zobrist,
            "BESTMOVE|(none)|0||true|0|" + zobrist,
            "BESTMOVE|0000|" + zobrist,
            "BESTMOVE|   |" + zobrist,
            "BESTMOVE||" + zobrist,
            "BESTMOVE|invalidmove|" + zobrist,
            "BESTMOVE",
            "BESTMOVE|(none)"
        };

        for (String payload : ignoredPayloads) {
            sess.setBlockGui(true);
            ctrl.handleBestMove(sess, payload);
            assertTrue(!sess.getGame().getRootNode().hasChild(),
                    "Ignored bestmove payload must not apply a move: " + payload);
            if (payload.endsWith("|" + zobrist)) {
                assertTrue(!sess.isBlockGui(),
                        "Matching zobrist bestmove must unlock GUI even when move is ignored: " + payload);
            }
        }
    }

    // Verify EngineThread UCI readyok barrier for setoption/position, stop discard, PV#1 bestmove, and bestmove (none).
    private static void verifyUciBarrierAndDiscard() {
        Path tempDir = null;
        Workspace ws = new Workspace();
        try {
            tempDir = Files.createTempDirectory("jfxchess_uci_barrier_");
            Path logFile = tempDir.resolve("uci_commands.log");
            Path script = createMockUciScript(tempDir, logFile);

            Model_JFXChess model = new Model_JFXChess();
            model.setWorkspace(ws);
            model.extBook = new PolyglotExt();
            Controller_Engine ctrl = new Controller_Engine(model);

            Game g = new Game();
            g.getRootNode().setBoard(new Board(true));
            GameSession sess = ws.createSession(g);
            model.setGameSession(sess);
            sess.setMode(Model_JFXChess.MODE_ANALYSIS);

            List<String> events = Collections.synchronizedList(new ArrayList<>());
            sess.getEngineSession().addPropertyChangeListener(evt -> {
                Object val = evt.getNewValue();
                if (val instanceof String text && !text.isEmpty()) {
                    events.add(text);
                }
            });

            // 1. Start mock engine; setoption must wait for readyok #1.
            ctrl.sendCommand(sess, "start " + script.toAbsolutePath());
            ctrl.sendCommand(sess, "uci");
            ctrl.sendCommand(sess, "isready");
            ctrl.sendCommand(sess, "setoption name MultiPV value 2");
            ctrl.sendCommand(sess, "position startpos");
            ctrl.sendCommand(sess, "go infinite");

            assertTrue(waitUntil(() -> hasEventMatching(events, "1. e4 e5", "1500 kn/s"), CHILD_BOOT_TIMEOUT_MS),
                    "Initial search INFO with PV1 and 1500 kn/s was not received");

            // 2. Switch position via Controller_Engine.sendNewPosition(): stop + isready barrier + discard trailing bestmove.
            ctrl.sendNewPosition(sess, "position startpos moves e2e4");
            ctrl.uciGoInfinite(sess);

            assertTrue(waitUntil(() -> hasEventPrefix(events, "BESTMOVE|c7c5|"), CHILD_BOOT_TIMEOUT_MS),
                    "Expected BESTMOVE|c7c5| for second position");

            // 3. Checkmate position: bestmove (none) & malformed bestmove must not kill EngineThread.
            Board mateBoard = new Board(FOOLS_MATE_FEN);
            sess.setMode(Model_JFXChess.MODE_ENTER_MOVES);
            sess.getGame().getRootNode().setBoard(mateBoard);
            sess.getGame().goToRoot();
            sess.setMode(Model_JFXChess.MODE_PLAY_WHITE);
            sess.setBlockGui(true);
            ctrl.sendNewPosition(sess, "position fen " + FOOLS_MATE_FEN);
            ctrl.uciGoMoveTime(sess, 50);

            assertTrue(waitUntil(() -> hasEventPrefix(events, "BESTMOVE|(none)|") && !sess.isBlockGui(),
                            CHILD_BOOT_TIMEOUT_MS),
                    "bestmove (none) must unlock GUI without killing EngineThread");
            assertTrue(sess.getEngineSession().isEngineRunning(),
                    "EngineThread/process must remain alive after bestmove (none)");

            // 4. Clean shutdown and command-order assertions.
            ctrl.stopEngine(sess);
            assertTrue(waitUntil(() -> !sess.getEngineSession().isEngineRunning(), TERMINATE_TIMEOUT_MS),
                    "Mock UCI engine did not stop cleanly on quit");

            List<String> logLines = Files.readAllLines(logFile, StandardCharsets.UTF_8);
            int idxReady1 = logLines.indexOf(MOCK_READYOK_PREFIX + "1");
            int idxSetOpt = logLines.indexOf("setoption name MultiPV value 2");
            assertTrue(idxReady1 >= 0 && idxSetOpt > idxReady1,
                    "setoption must wait for readyok #1; log=" + logLines);

            int idxStop = logLines.indexOf("stop");
            int idxReady2 = logLines.indexOf(MOCK_READYOK_PREFIX + "2");
            int idxPos2 = logLines.indexOf("position startpos moves e2e4");
            assertTrue(idxStop >= 0 && idxReady2 > idxStop && idxPos2 > idxReady2,
                    "position must wait for isready/readyok #2 after stop; log=" + logLines);

            // Verify discarded post-stop info/bestmove and info string never leaked, and PV#1 won for BESTMOVE.
            Board afterE4 = new Board(true);
            afterE4.apply(new Move("e2e4"));
            long expectedZobrist = afterE4.getZobrist();

            String secondBestmove = null;
            synchronized (events) {
                for (String ev : events) {
                    assertTrue(!ev.startsWith("BESTMOVE|a2a3"),
                            "Premature bestmove with zobrist==0 must not be emitted: " + ev);
                    assertTrue(!ev.startsWith("BESTMOVE|e2e4"),
                            "Trailing bestmove e2e4 after stop must be discarded: " + ev);
                    assertTrue(!ev.startsWith("BESTMOVE|d2d4"),
                            "Trailing bestmove d2d4 before readyok must be discarded: " + ev);
                    if (ev.startsWith("INFO ")) {
                        assertTrue(!ev.contains("a4") && !ev.contains("h4"),
                                "Post-stop stale info and info string must be discarded: " + ev);
                    }
                    if (ev.startsWith("BESTMOVE|c7c5|")) {
                        secondBestmove = ev;
                    }
                }
            }
            assertTrue(secondBestmove != null, "Second position BESTMOVE missing");
            String[] bmParts = secondBestmove.split("\\|");
            assertEquals("c7c5 g1f3", bmParts[3], "BESTMOVE must carry PV #1, not MultiPV #2");
            assertEquals(String.valueOf(expectedZobrist), bmParts[bmParts.length - 1],
                    "BESTMOVE zobrist must match position after 1. e4");
        } catch (AssertionError ae) {
            throw ae;
        } catch (Exception e) {
            throw new AssertionError("verifyUciBarrierAndDiscard failed", e);
        } finally {
            ws.closeAllSessions();
            deleteDirQuietly(tempDir);
        }
    }

    private static boolean hasEventMatching(List<String> events, String tokenA, String tokenB) {
        synchronized (events) {
            for (String ev : events) {
                if (ev.contains(tokenA) && ev.contains(tokenB)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasEventPrefix(List<String> events, String prefix) {
        synchronized (events) {
            for (String ev : events) {
                if (ev.startsWith(prefix)) {
                    return true;
                }
            }
        }
        return false;
    }

    public static void edtMarshalingAndBookTest() {
        System.out.println("TEST: EDT marshaling of EngineThread INFO/BESTMOVE and Swing Timer delayed book moves (T56)");

        try {
            verifyOffEdtInfoCoalescing();
            verifyOffEdtBestmoveOrder();
            verifyDelayedBookMoveOnEdt();
            verifyBookTimerCancel();
        } catch (AssertionError ae) {
            throw ae;
        } catch (Exception e) {
            throw new AssertionError("edtMarshalingAndBookTest failed", e);
        }
    }

    // Verify off-EDT INFO bursts coalesce per session and mutate GameSession strictly on EDT.
    private static void verifyOffEdtInfoCoalescing() throws Exception {
        Model_JFXChess model = new Model_JFXChess();
        Workspace ws = new Workspace();
        model.setWorkspace(ws);
        Controller_Engine ctrl = new Controller_Engine(model);

        Game game = new Game();
        game.getRootNode().setBoard(new Board(true));
        GameSession session = ws.createSession(game);
        model.setGameSession(session);
        session.setMode(Model_JFXChess.MODE_ANALYSIS);
        ctrl.sendCommand(session, "isready");

        AtomicInteger deliveries = new AtomicInteger(0);
        AtomicBoolean anyOffEdt = new AtomicBoolean(false);
        session.addPropertyChangeListener(evt -> {
            if (!"engineInfo".equals(evt.getPropertyName())) {
                return;
            }
            deliveries.incrementAndGet();
            if (!SwingUtilities.isEventDispatchThread()) {
                anyOffEdt.set(true);
            }
        });

        try {
            CountDownLatch edtHolding = new CountDownLatch(1);
            CountDownLatch releaseEdt = new CountDownLatch(1);
            SwingUtilities.invokeLater(() -> {
                edtHolding.countDown();
                try {
                    releaseEdt.await(EDT_EVENT_TIMEOUT_MS, TimeUnit.MILLISECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            assertTrue(edtHolding.await(EDT_EVENT_TIMEOUT_MS, TimeUnit.MILLISECONDS),
                    "EDT did not enter hold latch");

            String[] burst = new String[INFO_BURST_COUNT];
            for (int i = 0; i < INFO_BURST_COUNT; i++) {
                burst[i] = "INFO burst-" + i;
            }
            fireEngineEventOffEdt(session.getEngineSession(), burst);

            int deliveriesWhileHeld = deliveries.get();
            releaseEdt.countDown();
            SwingUtilities.invokeAndWait(() -> { });

            assertEquals(0, deliveriesWhileHeld,
                    "INFO event mutated GameSession off-EDT while EDT was blocked");
            assertTrue(!anyOffEdt.get(),
                    "Session engineInfo mutation occurred off the Swing EDT");
            assertEquals("INFO burst-" + (INFO_BURST_COUNT - 1), session.getCurrentEngineInfo(),
                    "Coalesced INFO must deliver the latest payload");
            assertEquals(1, deliveries.get(),
                    "20 queued INFO events must coalesce into a single EDT update");

            // Confirm subsequent INFO after drain still arrives on EDT.
            fireEngineEventOffEdt(session.getEngineSession(), "INFO after-drain");
            SwingUtilities.invokeAndWait(() -> { });
            assertTrue(!anyOffEdt.get(),
                    "Post-drain INFO mutation occurred off the Swing EDT");
            assertEquals("INFO after-drain", session.getCurrentEngineInfo(),
                    "Post-drain INFO payload was lost");
        } finally {
            ws.closeAllSessions();
        }
    }

    // Verify off-EDT BESTMOVE events marshal onto EDT and are never coalesced or dropped.
    private static void verifyOffEdtBestmoveOrder() throws Exception {
        Model_JFXChess model = new Model_JFXChess();
        Workspace ws = new Workspace();
        model.setWorkspace(ws);
        Controller_Engine ctrl = new Controller_Engine(model);

        Game game = new Game();
        game.getRootNode().setBoard(new Board(true));
        GameSession session = ws.createSession(game);
        model.setGameSession(session);
        session.setMode(Model_JFXChess.MODE_PLAYOUT_POSITION);
        session.setBlockGui(true);
        ctrl.sendCommand(session, "isready");

        long zobristStart = session.getGame().getCurrentNode().getBoard().getZobrist();
        Board afterE4 = new Board(true);
        afterE4.apply(new Move("e2e4"));
        long zobristAfterE4 = afterE4.getZobrist();

        AtomicInteger edtMutations = new AtomicInteger(0);
        AtomicBoolean anyOffEdt = new AtomicBoolean(false);
        session.addPropertyChangeListener(evt -> {
            String prop = evt.getPropertyName();
            if (!"treeChanged".equals(prop)
                    && !"currentGameNodeChanged".equals(prop)
                    && !"blockGUI".equals(prop)) {
                return;
            }
            if (SwingUtilities.isEventDispatchThread()) {
                edtMutations.incrementAndGet();
            } else {
                anyOffEdt.set(true);
            }
        });

        try {
            CountDownLatch edtHolding = new CountDownLatch(1);
            CountDownLatch releaseEdt = new CountDownLatch(1);
            SwingUtilities.invokeLater(() -> {
                edtHolding.countDown();
                try {
                    releaseEdt.await(EDT_EVENT_TIMEOUT_MS, TimeUnit.MILLISECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            assertTrue(edtHolding.await(EDT_EVENT_TIMEOUT_MS, TimeUnit.MILLISECONDS),
                    "EDT did not enter hold latch");

            fireEngineEventOffEdt(session.getEngineSession(),
                    "BESTMOVE|e2e4|" + zobristStart,
                    "BESTMOVE|e7e5|" + zobristAfterE4);

            boolean mutatedWhileHeld = session.getGame().getRootNode().hasChild();
            releaseEdt.countDown();
            SwingUtilities.invokeAndWait(() -> { });

            assertTrue(!mutatedWhileHeld,
                    "BESTMOVE mutated Game/Board off-EDT while EDT was blocked");
            assertTrue(!anyOffEdt.get(),
                    "BESTMOVE session mutation occurred off the Swing EDT");
            assertTrue(edtMutations.get() > 0,
                    "Expected session mutation events on EDT for BESTMOVE");
            assertEquals(2, session.getGame().getCurrentNode().getDepth(),
                    "Both consecutive BESTMOVE events must execute without coalescing/dropping");
            assertEquals("e5", session.getGame().getCurrentNode().getSan(),
                    "Second consecutive BESTMOVE must apply 1... e5");
            assertTrue(session.isBlockGui(),
                    "Playout Position must keep blockGui locked across consecutive BESTMOVE events");
        } finally {
            ws.closeAllSessions();
        }
    }

    // Verify delayed book move fires via Swing Timer on the EDT rather than ForkJoinPool.
    private static void verifyDelayedBookMoveOnEdt() throws Exception {
        Board afterE4 = new Board(true);
        afterE4.apply(new Move("e2e4"));
        long targetZobrist = afterE4.getZobrist();

        Model_JFXChess model = new Model_JFXChess();
        Workspace ws = new Workspace();
        model.setWorkspace(ws);
        model.extBook = new PolyglotExt() {
            @Override
            public String getRandomMove(long zobrist) {
                if (zobrist == targetZobrist) {
                    return "e7e5";
                }
                return null;
            }

            @Override
            public String getRandomMove(Board board) {
                if (board == null) {
                    return null;
                }
                return getRandomMove(board.getZobrist());
            }
        };
        Controller_Engine ctrl = new Controller_Engine(model);

        Game game = new Game();
        game.getRootNode().setBoard(new Board(true));
        game.applyMove(new Move("e2e4"));
        GameSession session = ws.createSession(game);
        session.getGame().goToLeaf();
        model.setGameSession(session);
        session.setHumanPlayerColor(CONSTANTS.WHITE);
        session.setMode(Model_JFXChess.MODE_PLAY_WHITE);
        session.setComputerThinkTimeSecs(0);

        AtomicBoolean treeMutated = new AtomicBoolean(false);
        AtomicBoolean anyOffEdt = new AtomicBoolean(false);
        session.addPropertyChangeListener(evt -> {
            if (!"treeChanged".equals(evt.getPropertyName())) {
                return;
            }
            treeMutated.set(true);
            if (!SwingUtilities.isEventDispatchThread()) {
                anyOffEdt.set(true);
            }
        });

        try {
            SwingUtilities.invokeAndWait(() -> ctrl.handleNewBoardPositionModePlay(session));
            assertTrue(waitUntil(treeMutated::get, EDT_EVENT_TIMEOUT_MS),
                    "Delayed book move did not apply within timeout");
            SwingUtilities.invokeAndWait(() -> { });

            assertTrue(!anyOffEdt.get(),
                    "Delayed book move executed off the Swing EDT");
            assertEquals("e5", session.getGame().getCurrentNode().getSan(),
                    "Delayed book move must apply e7e5");
            assertTrue(!session.isBlockGui(),
                    "Delayed book move must unlock blockGui");
        } finally {
            ws.closeAllSessions();
        }
    }

    // Verify pending book move Timer cancels on reschedule, mode change, new position, and close().
    private static void verifyBookTimerCancel() throws Exception {
        Board afterE4 = new Board(true);
        afterE4.apply(new Move("e2e4"));
        long targetZobrist = afterE4.getZobrist();

        Model_JFXChess model = new Model_JFXChess();
        Workspace ws = new Workspace();
        model.setWorkspace(ws);
        model.extBook = new PolyglotExt() {
            @Override
            public String getRandomMove(long zobrist) {
                if (zobrist == targetZobrist) {
                    return "e7e5";
                }
                return null;
            }

            @Override
            public String getRandomMove(Board board) {
                if (board == null) {
                    return null;
                }
                return getRandomMove(board.getZobrist());
            }
        };
        Controller_Engine ctrl = new Controller_Engine(model);

        Game game = new Game();
        game.getRootNode().setBoard(new Board(true));
        game.applyMove(new Move("e2e4"));
        GameSession session = ws.createSession(game);
        session.getGame().goToLeaf();
        model.setGameSession(session);
        session.setHumanPlayerColor(CONSTANTS.WHITE);
        session.setMode(Model_JFXChess.MODE_PLAY_WHITE);
        session.setComputerThinkTimeSecs(PENDING_BOOK_DELAY_SECS);

        try {
            // 1. Scheduling a second timer cancels the first single-shot timer.
            Timer[] timers = new Timer[2];
            SwingUtilities.invokeAndWait(() -> {
                ctrl.handleNewBoardPositionModePlay(session);
                timers[0] = readPendingBookTimer(session);
                ctrl.handleNewBoardPositionModePlay(session);
                timers[1] = readPendingBookTimer(session);
            });
            assertTrue(timers[0] != null && !timers[0].isRepeats(),
                    "First pending book timer must be a single-shot Swing Timer");
            assertTrue(timers[1] != null && timers[1] != timers[0] && !timers[1].isRepeats(),
                    "Rescheduling must replace pending book timer");
            assertTrue(!timers[0].isRunning(),
                    "Prior pending book timer must be stopped on reschedule");
            assertTrue(timers[1].isRunning(),
                    "Replacement pending book timer must be running");

            // 2. Mode change cancels pending timer (and prevents immediate 0ms timer from firing).
            SwingUtilities.invokeAndWait(() -> {
                session.setMode(Model_JFXChess.MODE_ENTER_MOVES);
            });
            assertTrue(!timers[1].isRunning(), "Mode change must stop pending book timer");
            assertEquals(null, readPendingBookTimer(session), "Mode change must clear pendingBookTimer");

            session.setComputerThinkTimeSecs(0);
            SwingUtilities.invokeAndWait(() -> {
                session.setMode(Model_JFXChess.MODE_PLAY_WHITE);
                ctrl.handleNewBoardPositionModePlay(session);
                session.setMode(Model_JFXChess.MODE_ENTER_MOVES);
            });
            Thread.sleep(CANCEL_SETTLE_MS);
            SwingUtilities.invokeAndWait(() -> { });
            assertEquals(1, session.getGame().getCurrentNode().getDepth(),
                    "Cancelled 0ms book timer must not apply move after mode change");

            // 3. New position via navigation and handleNewBoardPosition() cancels pending timer.
            session.setComputerThinkTimeSecs(PENDING_BOOK_DELAY_SECS);
            Timer[] navTimer = new Timer[1];
            SwingUtilities.invokeAndWait(() -> {
                session.setMode(Model_JFXChess.MODE_PLAY_WHITE);
                ctrl.handleNewBoardPositionModePlay(session);
                navTimer[0] = readPendingBookTimer(session);
                session.goToParent();
            });
            assertTrue(navTimer[0] != null && !navTimer[0].isRunning(),
                    "Position navigation must stop pending book timer");
            assertEquals(null, readPendingBookTimer(session),
                    "Position navigation must clear pendingBookTimer");

            Timer[] posTimer = new Timer[1];
            SwingUtilities.invokeAndWait(() -> {
                session.goToChild(0);
                ctrl.handleNewBoardPositionModePlay(session);
                posTimer[0] = readPendingBookTimer(session);
                session.getGame().goToRoot();
                ctrl.handleNewBoardPosition(session);
            });
            assertTrue(posTimer[0] != null && !posTimer[0].isRunning(),
                    "handleNewBoardPosition() must stop pending book timer");
            assertEquals(null, readPendingBookTimer(session),
                    "handleNewBoardPosition() must clear pendingBookTimer");

            // 4. GameSession.close() cancels pending timer.
            Timer[] closeTimer = new Timer[1];
            SwingUtilities.invokeAndWait(() -> {
                session.goToChild(0);
                ctrl.handleNewBoardPositionModePlay(session);
                closeTimer[0] = readPendingBookTimer(session);
                session.close();
            });
            assertTrue(closeTimer[0] != null && !closeTimer[0].isRunning(),
                    "GameSession.close() must stop pending book timer");
            assertEquals(null, readPendingBookTimer(session),
                    "GameSession.close() must clear pendingBookTimer");
        } finally {
            ws.closeAllSessions();
        }
    }

    private static void fireEngineEventOffEdt(EngineSession engineSession, String... payloads) throws Exception {
        Thread worker = new Thread(() -> {
            PropertyChangeListener[] listeners = engineSession.getPropertyChangeListeners();
            String prev = null;
            for (String payload : payloads) {
                PropertyChangeEvent evt = new PropertyChangeEvent(
                        engineSession, PROP_ENGINE_INFO_FROM_THREAD, prev, payload);
                for (PropertyChangeListener listener : listeners) {
                    listener.propertyChange(evt);
                }
                prev = payload;
            }
        }, "test-engine-worker");
        worker.start();
        worker.join(EDT_EVENT_TIMEOUT_MS);
        assertTrue(!worker.isAlive(), "Synthetic engine worker thread did not finish");
    }

    private static Timer readPendingBookTimer(GameSession session) {
        try {
            Field field = GameSession.class.getDeclaredField("pendingBookTimer");
            field.setAccessible(true);
            return (Timer) field.get(session);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Cannot read GameSession.pendingBookTimer", e);
        }
    }

    public static void engineLifecycleTest() {
        System.out.println("TEST: EngineThread !uciok quit, terminate escalation, stderr deadlock, and shutdown hook (T53)");

        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess_engine_lifecycle_");
            Path noUciokQuitScript = createDummyScript(tempDir, DummyMode.NO_UCIOK_QUIT);
            Path noUciokHangScript = createDummyScript(tempDir, DummyMode.NO_UCIOK_HANG);
            Path stderrFloodScript = createDummyScript(tempDir, DummyMode.STDERR_FLOOD);

            verifyQuitWithoutUciok(noUciokQuitScript, QuitStyle.DIRECT_QUIT);
            verifyQuitWithoutUciok(noUciokQuitScript, QuitStyle.STOP_THEN_QUIT);
            verifyTerminateHung(noUciokHangScript);
            verifyStderrNoDeadlock(stderrFloodScript);
            verifyCloseAllSessions(noUciokHangScript);
            verifyShutdownHook(noUciokHangScript);
        } catch (AssertionError ae) {
            throw ae;
        } catch (Exception e) {
            throw new AssertionError("engineLifecycleTest failed", e);
        } finally {
            deleteDirQuietly(tempDir);
        }
    }

    // Verify quit terminates a non-UCI child process that never emits uciok within 2 seconds.
    private static void verifyQuitWithoutUciok(Path script, QuitStyle style) throws Exception {
        BlockingQueue<String> queue = new LinkedBlockingQueue<>();
        EngineThread thread = new EngineThread(queue);
        AtomicBoolean childBooted = new AtomicBoolean(false);
        thread.addPropertyChangeListener(evt -> {
            Object val = evt.getNewValue();
            if (val instanceof String text && text.contains("depth 1")) {
                childBooted.set(true);
            }
        });

        Process proc = null;
        List<ProcessHandle> children = List.of();
        thread.start();
        try {
            queue.put("start " + script.toAbsolutePath());
            queue.put("uci");
            assertTrue(waitUntil(childBooted::get, CHILD_BOOT_TIMEOUT_MS),
                    "Dummy non-UCI engine did not boot within timeout (" + style + ")");

            proc = thread.engineProcess;
            assertTrue(proc != null && proc.isAlive(), "Engine process must be alive before quit");
            children = proc.descendants().toList();

            long startMs = System.currentTimeMillis();
            if (style == QuitStyle.STOP_THEN_QUIT) {
                queue.put("stop");
            }
            queue.put("quit");

            Process startedProc = proc;
            boolean stopped = waitUntil(
                    () -> !thread.engineIsOn() && !startedProc.isAlive(),
                    TERMINATE_TIMEOUT_MS);
            long elapsedMs = System.currentTimeMillis() - startMs;

            assertTrue(stopped,
                    "Non-UCI engine hung on " + style + " without uciok (" + elapsedMs + " ms)");
            assertTrue(elapsedMs <= TERMINATE_TIMEOUT_MS,
                    "Non-UCI quit took too long: " + elapsedMs + " ms");
            assertTrue(allDead(children), "Grandchild process survived " + style);
            assertTrue(thread.engineProcess == null
                            && thread.engineInput == null
                            && thread.engineOutput == null,
                    "EngineThread must close and null process and streams after quit");
        } finally {
            thread.terminate();
            thread.join(TERMINATE_TIMEOUT_MS);
            destroyQuietly(proc, children);
        }
    }

    // Verify terminate() clears interrupt flag locally, escalates to destroyForcibly, and closes streams.
    private static void verifyTerminateHung(Path script) throws Exception {
        BlockingQueue<String> queue = new LinkedBlockingQueue<>();
        EngineThread thread = new EngineThread(queue);
        AtomicBoolean childBooted = new AtomicBoolean(false);
        thread.addPropertyChangeListener(evt -> {
            Object val = evt.getNewValue();
            if (val instanceof String text && text.contains("depth 1")) {
                childBooted.set(true);
            }
        });

        Process proc = null;
        List<ProcessHandle> children = List.of();
        thread.start();
        try {
            queue.put("start " + script.toAbsolutePath());
            queue.put("uci");
            assertTrue(waitUntil(childBooted::get, CHILD_BOOT_TIMEOUT_MS),
                    "Hung dummy engine did not boot within timeout");

            proc = thread.engineProcess;
            assertTrue(proc != null && proc.isAlive(), "Hung engine process must be alive");
            children = proc.descendants().toList();

            long startMs = System.currentTimeMillis();
            thread.terminate();
            thread.join(TERMINATE_TIMEOUT_MS);
            long elapsedMs = System.currentTimeMillis() - startMs;

            assertTrue(!thread.isAlive(),
                    "EngineThread did not exit after terminate() within " + TERMINATE_TIMEOUT_MS + " ms");
            assertTrue(elapsedMs <= TERMINATE_TIMEOUT_MS,
                    "terminate() exceeded 2s budget: " + elapsedMs + " ms");
            assertTrue(!proc.isAlive(), "Hung engine process survived terminate()");
            assertTrue(allDead(children), "Hung engine descendant survived terminate()");
            assertTrue(thread.engineProcess == null
                            && thread.engineInput == null
                            && thread.engineOutput == null,
                    "cleanupProcess() must close and null process and streams");
        } finally {
            thread.terminate();
            thread.join(TERMINATE_TIMEOUT_MS);
            destroyQuietly(proc, children);
        }
    }

    // Verify verbose stderr output (>256 KB) does not deadlock EngineThread.
    private static void verifyStderrNoDeadlock(Path script) throws Exception {
        BlockingQueue<String> queue = new LinkedBlockingQueue<>();
        EngineThread thread = new EngineThread(queue);
        AtomicBoolean sawDepth7 = new AtomicBoolean(false);
        thread.addPropertyChangeListener(evt -> {
            Object val = evt.getNewValue();
            if (val instanceof String text && text.contains("depth 7")) {
                sawDepth7.set(true);
            }
        });

        Process proc = null;
        List<ProcessHandle> children = List.of();
        thread.start();
        try {
            queue.put("start " + script.toAbsolutePath());
            queue.put("uci");
            assertTrue(waitUntil(sawDepth7::get, STDERR_TIMEOUT_MS),
                    "Verbose stderr engine deadlocked before emitting UCI output");

            proc = thread.engineProcess;
            children = (proc == null) ? List.of() : proc.descendants().toList();
            queue.put("quit");
            assertTrue(waitUntil(() -> !thread.engineIsOn(), TERMINATE_TIMEOUT_MS),
                    "Verbose stderr engine did not stop on quit");
        } finally {
            thread.terminate();
            thread.join(TERMINATE_TIMEOUT_MS);
            destroyQuietly(proc, children);
        }
    }

    // Verify Workspace.closeAllSessions() stops every session's engine cleanly within 2 seconds.
    private static void verifyCloseAllSessions(Path hangScript) throws Exception {
        Workspace ws = new Workspace();
        Game g1 = new Game();
        g1.getRootNode().setBoard(new Board(true));
        Game g2 = new Game();
        g2.getRootNode().setBoard(new Board(true));
        Game g3 = new Game();
        g3.getRootNode().setBoard(new Board(true));

        GameSession s1 = ws.createSession(g1);
        GameSession s2 = ws.createSession(g2);
        // Leave s3 without an EngineSession to verify null-safe closeAllSessions().
        ws.createSession(g3);

        AtomicBoolean s1Booted = new AtomicBoolean(false);
        AtomicBoolean s2Booted = new AtomicBoolean(false);
        s1.getEngineSession().addPropertyChangeListener(evt -> {
            Object val = evt.getNewValue();
            if (val instanceof String text && text.contains("depth 1")) {
                s1Booted.set(true);
            }
        });
        s2.getEngineSession().addPropertyChangeListener(evt -> {
            Object val = evt.getNewValue();
            if (val instanceof String text && text.contains("depth 1")) {
                s2Booted.set(true);
            }
        });

        try {
            s1.getEngineSession().sendCommand("start " + hangScript.toAbsolutePath());
            s1.getEngineSession().sendCommand("uci");
            s2.getEngineSession().sendCommand("start " + hangScript.toAbsolutePath());
            s2.getEngineSession().sendCommand("uci");

            assertTrue(waitUntil(() -> s1Booted.get() && s2Booted.get(), CHILD_BOOT_TIMEOUT_MS),
                    "Workspace session dummy engines did not boot within timeout");
            assertTrue(s1.getEngineSession().isEngineRunning()
                            && s2.getEngineSession().isEngineRunning(),
                    "Both workspace session engines must be running before closeAllSessions()");

            long startMs = System.currentTimeMillis();
            ws.closeAllSessions();
            boolean allStopped = waitUntil(
                    () -> !s1.getEngineSession().isEngineRunning()
                            && !s2.getEngineSession().isEngineRunning(),
                    TERMINATE_TIMEOUT_MS);
            long elapsedMs = System.currentTimeMillis() - startMs;

            assertTrue(s1.getEngineSession().isShutdownRequested()
                            && s2.getEngineSession().isShutdownRequested(),
                    "closeAllSessions() must request shutdown on every session's EngineSession");
            assertTrue(allStopped && elapsedMs <= TERMINATE_TIMEOUT_MS,
                    "closeAllSessions() did not stop all engines within 2s (" + elapsedMs + " ms)");
        } finally {
            ws.closeAllSessions();
        }
    }

    // Verify JVM shutdown hook destroys still-live engine processes on abrupt System.exit(0).
    private static void verifyShutdownHook(Path hangScript) throws Exception {
        String javaExe = resolveJavaExecutable();
        String cp = System.getProperty("java.class.path");
        ProcessBuilder pb = new ProcessBuilder(
                javaExe,
                "-cp",
                cp,
                TestGuiAndEngineRegressions.class.getName(),
                ARG_SHUTDOWN_PROBE,
                hangScript.toAbsolutePath().toString());
        pb.redirectErrorStream(true);

        Process probe = pb.start();
        List<Long> enginePids = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(probe.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith(PROBE_PID_PREFIX)) {
                    enginePids.add(Long.parseLong(line.substring(PROBE_PID_PREFIX.length()).trim()));
                } else if (PROBE_READY_LINE.equals(line.trim())) {
                    break;
                }
            }
        }

        boolean probeExited = probe.waitFor(CHILD_BOOT_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        try {
            assertTrue(probeExited, "Shutdown probe JVM did not exit within timeout");
            assertTrue(!enginePids.isEmpty(), "Shutdown probe must report spawned engine PID(s)");

            boolean allCleaned = waitUntil(() -> allPidsDead(enginePids), TERMINATE_TIMEOUT_MS);
            assertTrue(allCleaned,
                    "JVM shutdown hook failed to destroy orphan engine PID(s): " + enginePids);
        } finally {
            if (probe.isAlive()) {
                probe.destroyForcibly();
            }
            for (Long pid : enginePids) {
                ProcessHandle.of(pid).ifPresent(ProcessHandle::destroyForcibly);
            }
        }
    }

    private static void runShutdownProbe(String hangScriptPath) {
        BlockingQueue<String> queue = new LinkedBlockingQueue<>();
        EngineThread thread = new EngineThread(queue);
        AtomicBoolean childBooted = new AtomicBoolean(false);
        thread.addPropertyChangeListener(evt -> {
            Object val = evt.getNewValue();
            if (val instanceof String text && text.contains("depth 1")) {
                childBooted.set(true);
            }
        });
        thread.start();

        try {
            queue.put("start " + hangScriptPath);
            queue.put("uci");
            if (waitUntil(childBooted::get, CHILD_BOOT_TIMEOUT_MS)) {
                Process proc = thread.engineProcess;
                if (proc != null) {
                    System.out.println(PROBE_PID_PREFIX + proc.pid());
                    for (ProcessHandle child : proc.descendants().toList()) {
                        System.out.println(PROBE_PID_PREFIX + child.pid());
                    }
                }
            }
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        System.out.println(PROBE_READY_LINE);
        System.out.flush();
        System.exit(0);
    }

    private static void runDummyEngine(String mode) {
        long deadline = System.currentTimeMillis() + DUMMY_SAFETY_MS;
        if (DummyMode.NO_UCIOK_QUIT.arg.equals(mode)) {
            System.out.println("id name DummyNoUciok");
            System.out.println("info depth 1");
            System.out.flush();
            readUntilQuit(deadline);
            return;
        }

        if (DummyMode.NO_UCIOK_HANG.arg.equals(mode)) {
            System.out.println("id name DummyHang");
            System.out.println("info depth 1");
            System.out.flush();
            while (System.currentTimeMillis() < deadline) {
                try {
                    Thread.sleep(POLL_INTERVAL_MS);
                } catch (InterruptedException ignored) {
                }
            }
            return;
        }

        if (DummyMode.STDERR_FLOOD.arg.equals(mode)) {
            String errLine = "stderr_verbose_".repeat(STDERR_LINE_LEN / 15) + "\n";
            for (int i = 0; i < STDERR_FLOOD_LINES; i++) {
                System.err.print(errLine);
            }
            System.err.flush();
            System.out.println("id name StderrFloodOk");
            System.out.println("uciok");
            System.out.println("info depth 7 score cp 12 pv e2e4");
            System.out.flush();
            readUntilQuit(deadline);
            return;
        }

        if (DummyMode.SLOW_UCI_PROBE.arg.equals(mode)) {
            // Sleep longer than the legacy 800ms addEngine() sleep before answering "uci".
            sleepQuietly(1_000L);
            System.out.println("id name SlowProbeEngine");
            System.out.println("option name backend_type type combo default Very Aggressive var Solid var Very Aggressive");
            System.out.println("uciok");
            System.out.flush();
            readUntilQuit(deadline);
            return;
        }

        if (DummyMode.IMMEDIATE_EOF.arg.equals(mode)) {
            return;
        }
    }

    private static void readUntilQuit(long deadline) {
        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            String line;
            while (System.currentTimeMillis() < deadline && (line = in.readLine()) != null) {
                if ("quit".equals(line.trim())) {
                    return;
                }
            }
        } catch (IOException ignored) {
        }
    }

    // Subprocess mock UCI engine logging command arrival order around readyok barriers and stop discards.
    private static void runMockUciBarrier(String logFilePath) {
        long deadline = System.currentTimeMillis() + DUMMY_SAFETY_MS;
        int readyCount = 0;
        String lastPosition = "";

        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(System.in, StandardCharsets.UTF_8));
             BufferedWriter log = Files.newBufferedWriter(Path.of(logFilePath), StandardCharsets.UTF_8)) {
            String line;
            while (System.currentTimeMillis() < deadline && (line = in.readLine()) != null) {
                String cmd = line.trim();
                if (cmd.isEmpty()) {
                    continue;
                }
                appendLogLine(log, cmd);

                if ("uci".equals(cmd)) {
                    sleepQuietly(MOCK_UCI_DELAY_MS);
                    System.out.println("id name MockUciBarrier");
                    System.out.println("uciok");
                    // Premature bestmove before any position command (zobrist == 0) must be ignored.
                    System.out.println("bestmove a2a3");
                    System.out.flush();
                } else if ("isready".equals(cmd)) {
                    readyCount++;
                    sleepQuietly(MOCK_READY_DELAY_MS);
                    if (readyCount == 2) {
                        System.out.println("bestmove d2d4");
                        System.out.flush();
                        sleepQuietly(MOCK_UCI_DELAY_MS);
                    }
                    appendLogLine(log, MOCK_READYOK_PREFIX + readyCount);
                    System.out.println("readyok");
                    System.out.flush();
                } else if ("stop".equals(cmd)) {
                    System.out.println("info depth 13 multipv 1 score cp 88 pv a2a4 a7a5");
                    System.out.println("bestmove e2e4 ponder e7e5");
                    System.out.flush();
                } else if (cmd.startsWith("position ")) {
                    lastPosition = cmd;
                } else if (cmd.startsWith("go ")) {
                    emitMockSearchOutput(lastPosition);
                } else if ("quit".equals(cmd)) {
                    return;
                }
            }
        } catch (IOException ignored) {
        }
    }

    private static void emitMockSearchOutput(String lastPosition) {
        if ("position startpos".equals(lastPosition)) {
            System.out.println("info string fake depth 99 score cp 999 nps 9999999 pv h2h4");
            System.out.println("info depth 12 multipv 1 score cp 45 nps 1500000 hashfull 250 pv e2e4 e7e5");
            System.out.println("info depth 12 multipv 2 score cp 20 nps 1500000 hashfull 250 pv d2d4 d7d5");
            System.out.flush();
            return;
        }
        if ("position startpos moves e2e4".equals(lastPosition)) {
            System.out.println("info depth 14 multipv 1 score cp 30 nps 2000000 pv c7c5 g1f3");
            System.out.println("info depth 14 multipv 2 score cp 15 nps 2000000 pv e7e5 g1f3");
            System.out.println("bestmove c7c5");
            System.out.flush();
            return;
        }
        if (lastPosition.startsWith("position fen ")) {
            System.out.println("bestmove");
            System.out.println("info depth 0 score mate 0");
            System.out.println("bestmove (none)");
            System.out.flush();
        }
    }

    private static void appendLogLine(BufferedWriter log, String line) throws IOException {
        log.write(line);
        log.newLine();
        log.flush();
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    // Subprocess mock UCI engine responding to uci/isready and logging received commands.
    private static void runMockPlayLog(String logFilePath) {
        long deadline = System.currentTimeMillis() + DUMMY_SAFETY_MS;
        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(System.in, StandardCharsets.UTF_8));
             BufferedWriter log = Files.newBufferedWriter(Path.of(logFilePath), StandardCharsets.UTF_8)) {
            String line;
            while (System.currentTimeMillis() < deadline && (line = in.readLine()) != null) {
                String cmd = line.trim();
                if (cmd.isEmpty()) {
                    continue;
                }
                appendLogLine(log, cmd);
                if ("uci".equals(cmd)) {
                    System.out.println("id name MockPlayLog");
                    System.out.println("uciok");
                    System.out.flush();
                } else if ("isready".equals(cmd)) {
                    System.out.println("readyok");
                    System.out.flush();
                } else if ("quit".equals(cmd)) {
                    return;
                }
            }
        } catch (IOException ignored) {
        }
    }

    private static Path createPlayLogScript(Path dir, String suffix, Path logFile) throws IOException {
        boolean isWindows = System.getProperty(OS_NAME_PROPERTY, "")
                .toLowerCase(Locale.ROOT)
                .contains("win");
        String javaExe = resolveJavaExecutable();
        String cp = System.getProperty("java.class.path");
        String logArg = logFile.toAbsolutePath().toString();

        if (isWindows) {
            Path script = dir.resolve("dummy_play_" + suffix + ".cmd");
            String escapedExe = javaExe.replace("%", "%%");
            String escapedCp = cp.replace("%", "%%");
            String escapedLog = logArg.replace("%", "%%");
            String content = "@echo off\r\n"
                    + "\"" + escapedExe + "\" -cp \"" + escapedCp + "\" "
                    + TestGuiAndEngineRegressions.class.getName() + " "
                    + ARG_DUMMY_ENGINE + " " + DummyMode.MOCK_PLAY_LOG.arg + " \"" + escapedLog + "\"\r\n";
            Files.writeString(script, content, StandardCharsets.UTF_8);
            return script;
        }

        Path script = dir.resolve("dummy_play_" + suffix + ".sh");
        String escapedExe = javaExe.replace("'", "'\\''");
        String escapedCp = cp.replace("'", "'\\''");
        String escapedLog = logArg.replace("'", "'\\''");
        String content = "#!/bin/sh\n"
                + "exec '" + escapedExe + "' -cp '" + escapedCp + "' "
                + TestGuiAndEngineRegressions.class.getName() + " "
                + ARG_DUMMY_ENGINE + " " + DummyMode.MOCK_PLAY_LOG.arg + " '" + escapedLog + "'\n";
        Files.writeString(script, content, StandardCharsets.UTF_8);
        script.toFile().setExecutable(true);
        return script;
    }

    private static Path createMockUciScript(Path dir, Path logFile) throws IOException {
        boolean isWindows = System.getProperty(OS_NAME_PROPERTY, "")
                .toLowerCase(Locale.ROOT)
                .contains("win");
        String javaExe = resolveJavaExecutable();
        String cp = System.getProperty("java.class.path");
        String logArg = logFile.toAbsolutePath().toString();

        if (isWindows) {
            Path script = dir.resolve("dummy_" + DummyMode.MOCK_UCI_BARRIER.arg + ".cmd");
            String escapedExe = javaExe.replace("%", "%%");
            String escapedCp = cp.replace("%", "%%");
            String escapedLog = logArg.replace("%", "%%");
            String content = "@echo off\r\n"
                    + "\"" + escapedExe + "\" -cp \"" + escapedCp + "\" "
                    + TestGuiAndEngineRegressions.class.getName() + " "
                    + ARG_DUMMY_ENGINE + " " + DummyMode.MOCK_UCI_BARRIER.arg + " \"" + escapedLog + "\"\r\n";
            Files.writeString(script, content, StandardCharsets.UTF_8);
            return script;
        }

        Path script = dir.resolve("dummy_" + DummyMode.MOCK_UCI_BARRIER.arg + ".sh");
        String escapedExe = javaExe.replace("'", "'\\''");
        String escapedCp = cp.replace("'", "'\\''");
        String escapedLog = logArg.replace("'", "'\\''");
        String content = "#!/bin/sh\n"
                + "exec '" + escapedExe + "' -cp '" + escapedCp + "' "
                + TestGuiAndEngineRegressions.class.getName() + " "
                + ARG_DUMMY_ENGINE + " " + DummyMode.MOCK_UCI_BARRIER.arg + " '" + escapedLog + "'\n";
        Files.writeString(script, content, StandardCharsets.UTF_8);
        script.toFile().setExecutable(true);
        return script;
    }

    private static Path createDummyScript(Path dir, DummyMode mode) throws IOException {
        boolean isWindows = System.getProperty(OS_NAME_PROPERTY, "")
                .toLowerCase(Locale.ROOT)
                .contains("win");
        String javaExe = resolveJavaExecutable();
        String cp = System.getProperty("java.class.path");

        if (isWindows) {
            Path script = dir.resolve("dummy_" + mode.arg + ".cmd");
            String escapedExe = javaExe.replace("%", "%%");
            String escapedCp = cp.replace("%", "%%");
            String content = "@echo off\r\n"
                    + "\"" + escapedExe + "\" -cp \"" + escapedCp + "\" "
                    + TestGuiAndEngineRegressions.class.getName() + " "
                    + ARG_DUMMY_ENGINE + " " + mode.arg + "\r\n";
            Files.writeString(script, content, StandardCharsets.UTF_8);
            return script;
        }

        Path script = dir.resolve("dummy_" + mode.arg + ".sh");
        String escapedExe = javaExe.replace("'", "'\\''");
        String escapedCp = cp.replace("'", "'\\''");
        String content = "#!/bin/sh\n"
                + "exec '" + escapedExe + "' -cp '" + escapedCp + "' "
                + TestGuiAndEngineRegressions.class.getName() + " "
                + ARG_DUMMY_ENGINE + " " + mode.arg + "\n";
        Files.writeString(script, content, StandardCharsets.UTF_8);
        script.toFile().setExecutable(true);
        return script;
    }

    private static String resolveJavaExecutable() {
        boolean isWindows = System.getProperty(OS_NAME_PROPERTY, "")
                .toLowerCase(Locale.ROOT)
                .contains("win");
        return Path.of(System.getProperty("java.home"), "bin", isWindows ? "java.exe" : "java")
                .toAbsolutePath()
                .toString();
    }

    private static boolean waitUntil(BooleanSupplier condition, long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return true;
            }
            try {
                Thread.sleep(POLL_INTERVAL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return condition.getAsBoolean();
            }
        }
        return condition.getAsBoolean();
    }

    private static boolean allDead(List<ProcessHandle> handles) {
        for (ProcessHandle handle : handles) {
            if (handle.isAlive()) {
                return false;
            }
        }
        return true;
    }

    private static boolean allPidsDead(List<Long> pids) {
        for (Long pid : pids) {
            boolean alive = ProcessHandle.of(pid)
                    .map(ProcessHandle::isAlive)
                    .orElse(false);
            if (alive) {
                return false;
            }
        }
        return true;
    }

    private static void destroyQuietly(Process proc, List<ProcessHandle> children) {
        for (ProcessHandle child : children) {
            if (child.isAlive()) {
                child.destroyForcibly();
            }
        }
        if (proc != null && proc.isAlive()) {
            try {
                proc.descendants().forEach(ProcessHandle::destroyForcibly);
            } catch (UnsupportedOperationException ignored) {
            }
            proc.destroyForcibly();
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

                    // 3b. Regression M03 (T68): DialogSetupPosition EP combobox & Current Position turn sync.
                    // Leaf node is after 1. e4: Black to move with EP square e3.
                    game.goToLeaf();
                    assertEquals(CONSTANTS.BLACK, game.getCurrentNode().getBoard().turn,
                            "After 1. e4 it must be Black to move");
                    assertEquals("e3", game.getCurrentNode().getBoard().getEnPassantSquare(),
                            "After 1. e4 EP square must be e3");

                    DialogSetupPosition epDlg = new DialogSetupPosition(null, model);
                    try {
                        JComboBox<?> epCombo = findComponent(epDlg, JComboBox.class);
                        JRadioButton rbWhite = findRadioButton(epDlg, "White");
                        JRadioButton rbBlack = findRadioButton(epDlg, "Black");
                        JButton btnInit = findButton(epDlg, "Initial Position");
                        JButton btnClear = findButton(epDlg, "Clear Board");
                        JButton btnCurrent = findButton(epDlg, "Current Position");
                        assertTrue(epCombo != null && rbWhite != null && rbBlack != null,
                                "EP combobox and turn radio buttons must exist");
                        assertTrue(btnInit != null && btnClear != null && btnCurrent != null,
                                "Action buttons must exist");

                        // Initial dialog state reflects current board (Black to move, EP e3)
                        assertEquals("e3", epCombo.getSelectedItem(),
                                "EP combobox must initialize to current board EP square 'e3'");
                        assertTrue(rbBlack.isSelected() && !rbWhite.isSelected(),
                                "Black turn radio must be selected initially");
                        assertEquals(CONSTANTS.BLACK, epDlg.getCurrentBoard().turn,
                                "Setup board turn must be Black initially");
                        assertEquals("e3", epDlg.getCurrentBoard().getEnPassantSquare(),
                                "Setup board EP must be e3 initially");

                        // Clear Board resets turn to White and EP to '-'
                        btnClear.doClick();
                        assertEquals("-", epCombo.getSelectedItem(), "Clear Board must reset EP combo to '-'");
                        assertTrue(rbWhite.isSelected() && !rbBlack.isSelected(),
                                "Clear Board must select White turn");
                        assertEquals(CONSTANTS.WHITE, epDlg.getCurrentBoard().turn,
                                "Clear Board must set board turn to White");
                        assertEquals("-", epDlg.getCurrentBoard().getEnPassantSquare(),
                                "Clear Board must reset board EP to '-'");

                        // Current Position restores Black turn and EP e3
                        btnCurrent.doClick();
                        assertEquals("e3", epCombo.getSelectedItem(),
                                "Current Position must restore EP combo to 'e3'");
                        assertTrue(rbBlack.isSelected() && !rbWhite.isSelected(),
                                "Current Position must restore Black turn radio");
                        assertEquals(CONSTANTS.BLACK, epDlg.getCurrentBoard().turn,
                                "Current Position must restore Black board turn");
                        assertEquals("e3", epDlg.getCurrentBoard().getEnPassantSquare(),
                                "Current Position must restore board EP 'e3'");

                        // Initial Position resets turn to White and EP to '-'
                        btnInit.doClick();
                        assertEquals("-", epCombo.getSelectedItem(),
                                "Initial Position must reset EP combo to '-'");
                        assertTrue(rbWhite.isSelected() && !rbBlack.isSelected(),
                                "Initial Position must select White turn");
                        assertEquals(CONSTANTS.WHITE, epDlg.getCurrentBoard().turn,
                                "Initial Position must set board turn to White");
                        assertEquals("-", epDlg.getCurrentBoard().getEnPassantSquare(),
                                "Initial Position must reset board EP to '-'");

                        // Current Position again from Initial Position restores Black turn and EP e3
                        btnCurrent.doClick();
                        assertEquals("e3", epCombo.getSelectedItem(),
                                "Current Position after Initial must restore EP combo to 'e3'");
                        assertTrue(rbBlack.isSelected() && !rbWhite.isSelected(),
                                "Current Position after Initial must restore Black turn radio");
                        assertEquals(CONSTANTS.BLACK, epDlg.getCurrentBoard().turn,
                                "Current Position after Initial must restore Black board turn");
                        assertEquals("e3", epDlg.getCurrentBoard().getEnPassantSquare(),
                                "Current Position after Initial must restore board EP 'e3'");
                    } finally {
                        epDlg.dispose();
                    }

                    // 4. Regression H03 (T67): DialogEditGameData preserves extra headers, omits Elo 0,
                    // commits typed spinner edits on OK, and accepts year 0 ("????.??.??").
                    HashMap<String, String> editInput = new HashMap<>();
                    editInput.put("White", "Carlsen, Magnus");
                    editInput.put("Black", "Nepomniachtchi, Ian");
                    editInput.put("Event", "World Championship");
                    editInput.put("Site", "Dubai");
                    editInput.put("Date", "????.??.??");
                    editInput.put("Round", "6");
                    editInput.put("Result", "1-0");
                    editInput.put("WhiteElo", "2855");
                    editInput.put("BlackElo", "0");
                    editInput.put("ECO", "D02");
                    editInput.put("Annotator", "Stockfish");
                    editInput.put("TimeControl", "7200+30");
                    editInput.put("SetUp", "1");
                    editInput.put("FEN", "4k3/8/8/8/8/8/4P3/4K3 w - - 0 1");

                    DialogEditGameData editDlg = new DialogEditGameData(null, editInput);
                    try {
                        HashMap<String, String> initialData = editDlg.getData();
                        assertEquals("D02", initialData.get("ECO"), "ECO header must be preserved");
                        assertEquals("Stockfish", initialData.get("Annotator"), "Annotator header must be preserved");
                        assertEquals("7200+30", initialData.get("TimeControl"), "TimeControl header must be preserved");
                        assertEquals("1", initialData.get("SetUp"), "SetUp header must be preserved");
                        assertEquals("4k3/8/8/8/8/8/4P3/4K3 w - - 0 1", initialData.get("FEN"),
                                "FEN header must be preserved");
                        assertEquals("2855", initialData.get("WhiteElo"), "Positive WhiteElo must be kept");
                        assertTrue(!initialData.containsKey("BlackElo"),
                                "BlackElo=0 must be omitted, got: " + initialData.get("BlackElo"));
                        assertTrue(initialData.get("Date").startsWith("????."),
                                "Unknown year must stay '????', got: " + initialData.get("Date"));

                        List<JSpinner> spinners = new ArrayList<>();
                        findComponents(editDlg, JSpinner.class, spinners);
                        assertEquals(6, spinners.size(), "DialogEditGameData must expose 6 spinners");
                        JSpinner yearSp = spinners.get(0);
                        JSpinner whiteEloSp = spinners.get(4);
                        JSpinner blackEloSp = spinners.get(5);
                        assertEquals(0, yearSp.getValue(), "yearSpinner must allow and hold 0 for '????.??.??'");

                        // Simulate direct text edits without pressing Enter before clicking OK
                        ((JSpinner.DefaultEditor) yearSp.getEditor()).getTextField().setText("2021");
                        ((JSpinner.DefaultEditor) whiteEloSp.getEditor()).getTextField().setText("0");
                        ((JSpinner.DefaultEditor) blackEloSp.getEditor()).getTextField().setText("2782");

                        JButton editOk = findButton(editDlg, "OK");
                        assertTrue(editOk != null, "DialogEditGameData OK button must exist");
                        editOk.doClick();

                        assertTrue(editDlg.isConfirmed(), "OK click must confirm DialogEditGameData");
                        HashMap<String, String> editedData = editDlg.getData();
                        assertTrue(editedData.get("Date").startsWith("2021."),
                                "Uncommitted yearSpinner edit must commit on OK, got: " + editedData.get("Date"));
                        assertTrue(!editedData.containsKey("WhiteElo"),
                                "WhiteElo edited to 0 must be removed, got: " + editedData.get("WhiteElo"));
                        assertEquals("2782", editedData.get("BlackElo"),
                                "Uncommitted BlackElo edit must commit on OK");
                        assertEquals("D02", editedData.get("ECO"), "ECO header must survive OK commit");
                        assertEquals("Stockfish", editedData.get("Annotator"),
                                "Annotator header must survive OK commit");
                        assertEquals("7200+30", editedData.get("TimeControl"),
                                "TimeControl header must survive OK commit");

                        // Verify typing 0000 in yearSpinner commits 0 and maps back to "????"
                        ((JSpinner.DefaultEditor) yearSp.getEditor()).getTextField().setText("0000");
                        editOk.doClick();
                        assertEquals(0, yearSp.getValue(), "yearSpinner must commit 0000 as 0");
                        assertTrue(editDlg.getData().get("Date").startsWith("????."),
                                "Committed year 0 must map back to '????', got: "
                                        + editDlg.getData().get("Date"));
                    } finally {
                        editDlg.dispose();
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
        System.out.println("TEST: Isolated AppConfigStore round-trip, large PGN, 12+ engines, schema gate, and corrupt recovery");

        String prevConfigDir = System.getProperty(AppConfigStore.CONFIG_DIR_PROPERTY);
        Path tempDir = null;

        try {
            tempDir = Files.createTempDirectory("jfxchess_config_test_");
            Path configDir = tempDir.resolve("config");
            System.setProperty(AppConfigStore.CONFIG_DIR_PROPERTY, configDir.toString());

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

            // Add external engine with combo option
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
            assertTrue(savedModel.getActiveDatabase() != null && savedModel.getActiveDatabase().isOpen(),
                    "save() must not close activeDatabase");
            savedModel.closeActiveDatabase();

            Path configPath = configDir.resolve(AppConfigStore.CONFIG_FILENAME);
            Path sessionsPath = configDir.resolve(AppConfigStore.SESSIONS_FILENAME);
            assertTrue(Files.isRegularFile(configPath), "config.json must be written");
            assertTrue(Files.isRegularFile(sessionsPath), "sessions.pgn must be written");

            // 2. Restore and verify complete round-trip + DialogGameAnalysis pre-population (d)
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

                // (d) DialogGameAnalysis pre-populated with restored secs and threshold
                verifyAnalysisDialogInit(restored);
            } finally {
                if (restored.getActiveDatabase() != null) {
                    restored.getActiveDatabase().close();
                }
            }

            // 3. D1-gate [a1]: settings survive minor/patch prefsVersion bumps when schemaVersion == 1,
            //    while schemaVersion mismatch falls back to safe defaults.
            String savedJson = Files.readString(configPath, StandardCharsets.UTF_8);
            String bumpedPrefsJson = savedJson.replace(
                    "\"prefsVersion\": " + AppVersion.PREFS_VERSION,
                    "\"prefsVersion\": " + (AppVersion.PREFS_VERSION - 1));
            Files.writeString(configPath, bumpedPrefsJson, StandardCharsets.UTF_8);
            Model_JFXChess minorUpgrade = new Model_JFXChess();
            minorUpgrade.setWorkspace(new Workspace());
            minorUpgrade.restorePreferencesAndSessions();
            assertEquals(Model_JFXChess.THEME_FLATLAF_DARK, minorUpgrade.getLookAndFeel(),
                    "schemaVersion==1 must preserve settings across minor/patch prefsVersion changes");

            String wrongSchemaJson = savedJson.replace(
                    "\"schemaVersion\": " + AppConfigStore.SCHEMA_VERSION,
                    "\"schemaVersion\": " + (AppConfigStore.SCHEMA_VERSION + 1));
            Files.writeString(configPath, wrongSchemaJson, StandardCharsets.UTF_8);
            Model_JFXChess mismatched = new Model_JFXChess();
            mismatched.setWorkspace(new Workspace());
            mismatched.restorePreferencesAndSessions();
            assertEquals(Model_JFXChess.THEME_FLATLAF_INTELLIJ, mismatched.getLookAndFeel(),
                    "Schema version mismatch must keep safe default theme");
            assertEquals(1, mismatched.engines.size(), "Schema version mismatch must not load stale engines");

            // 4. (a) 20 KB+ heavily annotated game round-trip in sessions.pgn
            verifyLargeSessionRoundTrip(configDir);

            // 5. (b) 12 external engines + '|' in path + empty string option
            verifyManyEnginesRoundTrip(configDir);

            // 6. (c) negative/out-of-range activeIndex + corrupt config.json + truncated sessions.pgn
            verifyCorruptConfigRecovery(tempDir, configDir);

            // 7. OS config dir resolution, 0-session sessions.pgn deletion, and missing sessions.pgn fallback
            verifyConfigDirAndEmptyTabs(configDir);

            // 8. Regression C05: restorePreferencesAndSessions tolerates null/blank book paths
            verifyNullBookPathRestore(configDir);
        } catch (Exception e) {
            throw new AssertionError("preferencesPersistenceAndUpgradeTest failed", e);
        } finally {
            if (prevConfigDir == null) {
                System.clearProperty(AppConfigStore.CONFIG_DIR_PROPERTY);
            } else {
                System.setProperty(AppConfigStore.CONFIG_DIR_PROPERTY, prevConfigDir);
            }
            deleteDirQuietly(tempDir);
        }
    }

    // (d) Verify DialogGameAnalysis initializes spinners from restored model defaults and clamps extremes.
    private static void verifyAnalysisDialogInit(Model_JFXChess restored) throws Exception {
        if (GraphicsEnvironment.isHeadless()) {
            return;
        }
        SwingUtilities.invokeAndWait(() -> {
            DialogGameAnalysis dlg = new DialogGameAnalysis(
                    null,
                    restored.getGameAnalysisThinkTimeSecs(),
                    restored.getGameAnalysisThreshold());
            try {
                assertEquals(7, dlg.getSecondsPerMove(),
                        "DialogGameAnalysis must pre-populate restored think time");
                assertTrue(Math.abs(dlg.getThreshold() - 0.75) < 0.001,
                        "DialogGameAnalysis must pre-populate restored threshold");
            } finally {
                dlg.dispose();
            }

            DialogGameAnalysis clampedDlg = new DialogGameAnalysis(null, 0, 99.0);
            try {
                assertEquals(1, clampedDlg.getSecondsPerMove(),
                        "DialogGameAnalysis must clamp low seconds to minimum");
                assertTrue(Math.abs(clampedDlg.getThreshold() - 10.0) < 0.001,
                        "DialogGameAnalysis must clamp high threshold to maximum");
            } finally {
                clampedDlg.dispose();
            }
        });
    }

    // (a) Verify a >20 KB heavily annotated game round-trips cleanly via sessions.pgn.
    private static void verifyLargeSessionRoundTrip(Path configDir) throws IOException {
        StringBuilder commentBuilder = new StringBuilder(24_000);
        String chunk = "Deep positional commentary with UTF-8 Müller and tactical plan e4-e5. ";
        while (commentBuilder.length() < 22_000) {
            commentBuilder.append(chunk);
        }
        String longComment = commentBuilder.toString().trim();

        Game bigGame = new PgnReader().readGame(
                "[Event \"Big Annotation Test\"]\n[White \"Kasparov\"]\n[Black \"Karpov\"]\n[Result \"1-0\"]\n\n"
                        + "1. e4 e5 (1... c5 2. Nf3 d6) 2. Nf3 Nc6 3. Bb5 a6 1-0\n");
        bigGame.goToLeaf();
        bigGame.getCurrentNode().setComment(longComment);
        bigGame.getCurrentNode().addNag(CONSTANTS.NAG_GOOD_MOVE);

        Model_JFXChess model = new Model_JFXChess();
        Workspace ws = new Workspace();
        model.setWorkspace(ws);
        GameSession sess = ws.createSession(bigGame);
        ws.setActiveSession(sess);
        model.setGameSession(sess);
        model.save();

        Path sessionsPath = configDir.resolve(AppConfigStore.SESSIONS_FILENAME);
        long bytes = Files.size(sessionsPath);
        assertTrue(bytes > LARGE_SESSION_MIN_BYTES,
                "sessions.pgn must exceed 20 KB, got " + bytes + " bytes");

        Model_JFXChess restored = new Model_JFXChess();
        Workspace restoredWs = new Workspace();
        restored.setWorkspace(restoredWs);
        restored.restorePreferencesAndSessions();

        assertEquals(1, restoredWs.getSessions().size(), "Large session must restore");
        Game restoredGame = restoredWs.getActiveSession().getGame();
        assertEquals("Kasparov", restoredGame.getHeader("White"), "Large game header preserved");
        assertEquals(2, restoredGame.getRootNode().getVariation(0).getVariations().size(),
                "Sideline variation preserved in large game");
        restoredGame.goToLeaf();
        assertEquals(longComment, restoredGame.getCurrentNode().getComment(),
                "20 KB+ comment must round-trip verbatim");
        assertTrue(restoredGame.getCurrentNode().getNags().contains(CONSTANTS.NAG_GOOD_MOVE),
                "NAG preserved on large game leaf");
    }

    // (b) Verify 12 external engines, '|' in paths/values, and empty string option round-trip.
    private static void verifyManyEnginesRoundTrip(Path configDir) {
        Model_JFXChess model = new Model_JFXChess();
        Workspace ws = new Workspace();
        model.setWorkspace(ws);

        for (int i = 1; i <= MANY_EXTERNAL_ENGINE_COUNT; i++) {
            Engine eng = new Engine();
            eng.setName("ExtEngine_" + i);
            eng.setPath("C:\\Engines\\Fast|Fish\\eng_" + i + ".exe");

            EngineOption spin = new EngineOption();
            spin.parseUciOptionString("option name Hash type spin default 16 min 1 max 4096");
            spin.spinValue = 16 * i;
            eng.addEngineOption(spin);

            if (i == MANY_EXTERNAL_ENGINE_COUNT) {
                EngineOption check = new EngineOption();
                check.parseUciOptionString("option name Ponder type check default false");
                check.checkStatusValue = true;
                eng.addEngineOption(check);

                EngineOption emptyStr = new EngineOption();
                emptyStr.parseUciOptionString("option name SyzygyPath type string default <empty>");
                emptyStr.stringValue = "";
                eng.addEngineOption(emptyStr);

                EngineOption pipeStr = new EngineOption();
                pipeStr.parseUciOptionString("option name EvalFile type string default nn.nnue");
                pipeStr.stringValue = "C:\\nets\\a|b\\net.nnue";
                eng.addEngineOption(pipeStr);
            }

            model.engines.add(eng);
        }

        // Select the 12th external engine (index 12, beyond old MAX_N_ENGINES = 10 limit)
        model.activeEngine = model.engines.get(MANY_EXTERNAL_ENGINE_COUNT);
        model.save();

        Model_JFXChess restored = new Model_JFXChess();
        restored.setWorkspace(new Workspace());
        restored.restorePreferencesAndSessions();

        assertEquals(MANY_EXTERNAL_ENGINE_COUNT + 1, restored.engines.size(),
                "Internal + all 12 external engines must be restored");
        assertEquals("ExtEngine_12", restored.activeEngine.getName(),
                "12th external engine activeIndex must restore");
        assertEquals("C:\\Engines\\Fast|Fish\\eng_12.exe", restored.activeEngine.getPath(),
                "Path containing '|' and '\\' must round-trip cleanly");
        assertEquals(4, restored.activeEngine.options.size(), "All 4 options on 12th engine restored");
        assertEquals(192, restored.activeEngine.options.get(0).spinValue, "Spin option value restored");
        assertTrue(restored.activeEngine.options.get(1).checkStatusValue, "Check option value restored");
        assertEquals("SyzygyPath", restored.activeEngine.options.get(2).name, "Empty string option name restored");
        assertEquals("", restored.activeEngine.options.get(2).stringValue,
                "Empty string option value must remain empty string");
        assertEquals("C:\\nets\\a|b\\net.nnue", restored.activeEngine.options.get(3).stringValue,
                "String option containing '|' must round-trip cleanly");
    }

    // (c) Verify negative/OOB indices, corrupt config.json, truncated sessions.pgn, and lazy dir.
    private static void verifyCorruptConfigRecovery(Path tempDir, Path configDir) throws IOException {
        Path configPath = configDir.resolve(AppConfigStore.CONFIG_FILENAME);
        Path sessionsPath = configDir.resolve(AppConfigStore.SESSIONS_FILENAME);

        // (c1) Negative activeIndex + out-of-range dividers + missing book/dir/db
        String negativeIdxJson = "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"ui\": { \"lookAndFeel\": \"" + Model_JFXChess.THEME_FLATLAF_DARK + "\" },\n"
                + "  \"window\": { \"dividerHorizontal\": -10.0, \"dividerVertical\": 50.0, \"dbSidebarWidth\": -5 },\n"
                + "  \"paths\": {\n"
                + "    \"lastOpenDir\": \"" + SimpleJson.escape(tempDir.resolve("missing_dir").toString()) + "\",\n"
                + "    \"openingBook\": \"" + SimpleJson.escape(tempDir.resolve("deleted_book.bin").toString()) + "\",\n"
                + "    \"lastDatabase\": \"" + SimpleJson.escape(tempDir.resolve("missing_db.si5").toString()) + "\"\n"
                + "  },\n"
                + "  \"analysis\": { \"thinkTimeSecs\": 9, \"threshold\": 1.2 },\n"
                + "  \"engines\": { \"activeIndex\": -3, \"external\": [] },\n"
                + "  \"sessions\": { \"activeIndex\": -2, \"dbIndices\": [0] }\n"
                + "}\n";
        Files.writeString(configPath, negativeIdxJson, StandardCharsets.UTF_8);
        Files.writeString(sessionsPath, "[White \"A\"]\n[Black \"B\"]\n\n1. e4 e5 *\n", StandardCharsets.UTF_8);

        Model_JFXChess negRecovered = new Model_JFXChess();
        Workspace negWs = new Workspace();
        negRecovered.setWorkspace(negWs);
        negRecovered.restore();

        assertEquals(CONSTANTS.INTERNAL_ENGINE_NAME, negRecovered.activeEngine.getName(),
                "Negative engines.activeIndex must fall back to internal engine");
        assertEquals(1, negWs.getSessions().size(), "Session restored despite negative activeIndex");
        assertEquals("A", negWs.getActiveSession().getGame().getHeader("White"),
                "Negative sessions.activeIndex must clamp to index 0");
        assertTrue(negRecovered.getHorizontalDividerRatio() >= ScreenGeometry.MIN_DIVIDER_RATIO,
                "Negative horizontal divider ratio clamped");
        assertTrue(negRecovered.getVerticalDividerRatio() <= ScreenGeometry.MAX_DIVIDER_RATIO,
                "Excessive vertical divider ratio clamped");
        assertTrue(negRecovered.getLastOpenedDirPath() == null, "Missing lastOpenDir ignored");
        assertTrue(negRecovered.getActiveDatabase() == null, "Missing DB handled cleanly");

        // (c2) Out-of-range positive activeIndex
        String oobIdxJson = negativeIdxJson
                .replace("\"activeIndex\": -3", "\"activeIndex\": 99")
                .replace("\"activeIndex\": -2", "\"activeIndex\": 99");
        Files.writeString(configPath, oobIdxJson, StandardCharsets.UTF_8);

        Model_JFXChess oobRecovered = new Model_JFXChess();
        Workspace oobWs = new Workspace();
        oobRecovered.setWorkspace(oobWs);
        oobRecovered.restorePreferencesAndSessions();

        assertEquals(CONSTANTS.INTERNAL_ENGINE_NAME, oobRecovered.activeEngine.getName(),
                "Out-of-range engines.activeIndex must fall back to internal engine");
        assertEquals("A", oobWs.getActiveSession().getGame().getHeader("White"),
                "Out-of-range sessions.activeIndex must clamp to index 0");

        // (c3) Valid config.json + truncated sessions.pgn keeps config.json settings without crashing
        Files.writeString(sessionsPath,
                "[Event \"Cut\"]\n[White \"Alice\"]\n\n1. e4 e5 2. Nf3 { unterminated comment",
                StandardCharsets.UTF_8);
        Model_JFXChess truncRecovered = new Model_JFXChess();
        Workspace truncWs = new Workspace();
        truncRecovered.setWorkspace(truncWs);
        truncRecovered.restorePreferencesAndSessions();
        assertEquals(Model_JFXChess.THEME_FLATLAF_DARK, truncRecovered.getLookAndFeel(),
                "Truncated sessions.pgn must preserve config.json theme");
        assertEquals(9, truncRecovered.getGameAnalysisThinkTimeSecs(),
                "Truncated sessions.pgn must preserve config.json analysis secs");
        assertTrue(Math.abs(truncRecovered.getGameAnalysisThreshold() - 1.2) < 0.001,
                "Truncated sessions.pgn must preserve config.json analysis threshold");

        // (c4) Corrupt config.json falls back cleanly to safe defaults
        Files.writeString(configPath, "{not valid json", StandardCharsets.UTF_8);
        Model_JFXChess corruptRecovered = new Model_JFXChess();
        corruptRecovered.setWorkspace(new Workspace());
        corruptRecovered.restorePreferencesAndSessions();
        assertEquals(Model_JFXChess.THEME_FLATLAF_INTELLIJ, corruptRecovered.getLookAndFeel(),
                "Corrupt config.json must keep safe default theme");
        assertEquals(1, corruptRecovered.engines.size(), "Corrupt config.json must keep internal engine only");

        // (c5) Missing config dir must not be created lazily on restore, and unwritable dir must not throw on save
        Path nonExistentDir = tempDir.resolve("never_created_config");
        System.setProperty(AppConfigStore.CONFIG_DIR_PROPERTY, nonExistentDir.toString());
        Model_JFXChess missingDirModel = new Model_JFXChess();
        missingDirModel.setWorkspace(new Workspace());
        missingDirModel.restorePreferencesAndSessions();
        assertTrue(!Files.exists(nonExistentDir), "Restore on missing config dir must not create directory");

        Path blockingFile = tempDir.resolve("not_a_directory");
        Files.writeString(blockingFile, "block", StandardCharsets.UTF_8);
        System.setProperty(AppConfigStore.CONFIG_DIR_PROPERTY, blockingFile.toString());
        missingDirModel.save();

        // Restore test configDir override for subsequent checks
        System.setProperty(AppConfigStore.CONFIG_DIR_PROPERTY, configDir.toString());
    }

    // Verify OS config dir resolution, 0-tab sessions.pgn deletion, and missing sessions.pgn defaults.
    private static void verifyConfigDirAndEmptyTabs(Path configDir) throws IOException {
        Path sessionsPath = configDir.resolve(AppConfigStore.SESSIONS_FILENAME);
        Files.writeString(sessionsPath, "1. e4 e5 *\n", StandardCharsets.UTF_8);
        assertTrue(Files.isRegularFile(sessionsPath), "Precondition: sessions.pgn exists");

        Model_JFXChess emptyTabsModel = new Model_JFXChess();
        emptyTabsModel.setWorkspace(new Workspace());
        emptyTabsModel.setLookAndFeel(Model_JFXChess.THEME_FLATLAF_DARK);
        emptyTabsModel.setGameAnalysisThinkTimeSecs(11);
        emptyTabsModel.setGameAnalysisThreshold(1.4);
        emptyTabsModel.save();
        assertTrue(!Files.exists(sessionsPath), "Saving 0 workspace tabs must delete sessions.pgn");

        Model_JFXChess restoredNoTabs = new Model_JFXChess();
        Workspace noTabWs = new Workspace();
        restoredNoTabs.setWorkspace(noTabWs);
        restoredNoTabs.restorePreferencesAndSessions();
        assertEquals(Model_JFXChess.THEME_FLATLAF_DARK, restoredNoTabs.getLookAndFeel(),
                "Missing sessions.pgn must preserve config.json theme");
        assertTrue(noTabWs.getSessions().isEmpty(), "Missing sessions.pgn leaves 0 restored tabs");

        // Mirror App.start() opening an empty tab when sessions.pgn was absent
        restoredNoTabs.openGameInNewSession(restoredNoTabs.getGame());
        assertEquals(11, restoredNoTabs.getGameAnalysisThinkTimeSecs(),
                "New initial tab must inherit restored analysis secs");
        assertTrue(Math.abs(restoredNoTabs.getGameAnalysisThreshold() - 1.4) < 0.001,
                "New initial tab must inherit restored analysis threshold");

        // Verify resolveConfigDir() override and per-OS path shapes
        assertEquals(configDir, AppConfigStore.resolveConfigDir(), "Property override wins");
        String prevOs = System.getProperty(OS_NAME_PROPERTY);
        String prevOverride = System.getProperty(AppConfigStore.CONFIG_DIR_PROPERTY);
        try {
            System.clearProperty(AppConfigStore.CONFIG_DIR_PROPERTY);

            System.setProperty(OS_NAME_PROPERTY, MAC_OS_NAME);
            Path macDir = AppConfigStore.resolveConfigDir();
            assertEquals("JFXChess", macDir.getFileName().toString(), "macOS config leaf");
            assertEquals("Application Support", macDir.getParent().getFileName().toString(), "macOS parent");

            System.setProperty(OS_NAME_PROPERTY, "Linux");
            Path linuxDir = AppConfigStore.resolveConfigDir();
            assertEquals("jfxchess", linuxDir.getFileName().toString(), "Linux config leaf");

            System.setProperty(OS_NAME_PROPERTY, "Windows 11");
            Path winDir = AppConfigStore.resolveConfigDir();
            assertEquals("JFXChess", winDir.getFileName().toString(), "Windows config leaf");
        } finally {
            if (prevOs == null) {
                System.clearProperty(OS_NAME_PROPERTY);
            } else {
                System.setProperty(OS_NAME_PROPERTY, prevOs);
            }
            if (prevOverride == null) {
                System.clearProperty(AppConfigStore.CONFIG_DIR_PROPERTY);
            } else {
                System.setProperty(AppConfigStore.CONFIG_DIR_PROPERTY, prevOverride);
            }
        }
    }

    // Regression C05: restorePreferencesAndSessions tolerates null/blank book paths.
    private static void verifyNullBookPathRestore(Path configDir) throws IOException {
        Path configPath = configDir.resolve(AppConfigStore.CONFIG_FILENAME);
        Path sessionsPath = configDir.resolve(AppConfigStore.SESSIONS_FILENAME);
        Files.deleteIfExists(sessionsPath);

        Files.writeString(configPath,
                "{\"schemaVersion\": 1, \"paths\": {\"openingBook\": \"\"}}",
                StandardCharsets.UTF_8);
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

        Files.writeString(configPath,
                "{\"schemaVersion\": 1, \"paths\": {\"openingBook\": \"   \"}}",
                StandardCharsets.UTF_8);
        nullBookRestore.restorePreferencesAndSessions();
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

    public static void chessboardPaintTest() {
        System.out.println("TEST: View_Chessboard null-move, 0x0 size, Graphics lifecycle, and zero-length arrow (T62)");

        final int boardDim = 500;
        final int tinyDim = 20;
        final int debugRectX = 50;
        final int debugRectY = 50;

        Model_JFXChess model = new Model_JFXChess();
        Workspace ws = new Workspace();
        model.setWorkspace(ws);

        Game game = new Game();
        game.getRootNode().setBoard(new Board(true));
        GameSession session = ws.createSession(game);
        model.setGameSession(session);

        Controller_Board ctrlBoard = new Controller_Board(model, session);
        View_Chessboard view = new View_Chessboard(model, session, null, ctrlBoard);

        try {
            // (a) Null move (from=0, to=0, isNullMove=true) must paint cleanly without disposing caller Graphics.
            game.applyMove(new Move());
            view.setSize(boardDim, boardDim);
            view.backgroundNeedsRefresh = true;
            BufferedImage nullMoveImg = new BufferedImage(boardDim, boardDim, BufferedImage.TYPE_INT_ARGB);
            Graphics2D nullMoveG = nullMoveImg.createGraphics();
            try {
                view.paintComponent(nullMoveG);
                // Caller Graphics must remain usable after paintComponent().
                nullMoveG.setColor(Color.MAGENTA);
                nullMoveG.fillRect(0, 0, 1, 1);
            } finally {
                nullMoveG.dispose();
            }
            assertEquals(Color.MAGENTA.getRGB(), nullMoveImg.getRGB(0, 0),
                    "paintComponent() must not dispose caller Graphics");
            assertTrue(view.squareSize > 0, "Normal board paint must compute positive squareSize");

            // Non-null move with invalid mailbox squares must also be ignored safely.
            game.getCurrentNode().setMove(new Move(29, 99));
            view.backgroundNeedsRefresh = true;
            BufferedImage badSqImg = new BufferedImage(boardDim, boardDim, BufferedImage.TYPE_INT_ARGB);
            Graphics2D badSqG = badSqImg.createGraphics();
            try {
                view.paintComponent(badSqG);
            } finally {
                badSqG.dispose();
            }
            game.getCurrentNode().setMove(new Move());

            // (b) 0x0 size and tiny size (squareSize <= 0) must early-return without crashing.
            view.setSize(0, 0);
            BufferedImage zeroImg = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB);
            Graphics2D zeroG = zeroImg.createGraphics();
            try {
                view.paintComponent(zeroG);
            } finally {
                zeroG.dispose();
            }
            assertEquals(0, view.squareSize, "0x0 size must leave squareSize at 0");

            view.setSize(tinyDim, tinyDim);
            BufferedImage tinyImg = new BufferedImage(tinyDim, tinyDim, BufferedImage.TYPE_INT_ARGB);
            Graphics2D tinyG = tinyImg.createGraphics();
            try {
                view.paintComponent(tinyG);
            } finally {
                tinyG.dispose();
            }
            assertEquals(0, view.squareSize, "Tiny size must not paint with non-positive squareSize");

            // (c) Zero-length arrow and normal arrow must paint cleanly without stray (50,50) debug rect.
            view.setSize(boardDim, boardDim);
            view.backgroundNeedsRefresh = true;
            game.getCurrentNode().putArrow(new Arrow(4, 3, 4, 3, BoardMarkupColor.GREEN));
            game.getCurrentNode().putArrow(new Arrow(4, 1, 4, 3, BoardMarkupColor.GREEN));
            BufferedImage arrowImg = new BufferedImage(boardDim, boardDim, BufferedImage.TYPE_INT_ARGB);
            Graphics2D arrowG = arrowImg.createGraphics();
            try {
                arrowG.setColor(Color.MAGENTA);
                view.paintComponent(arrowG);
            } finally {
                arrowG.dispose();
            }
            assertTrue(view.squareSize > 0, "Resizing back from tiny to 500x500 must restore squareSize");
            assertTrue(arrowImg.getRGB(debugRectX, debugRectY) != Color.MAGENTA.getRGB(),
                    "drawArrow() must not paint stray debug rectangle at (50, 50)");

            // (d) B07: View_SetupPosition must paint cleanly at 0x0 and tiny sizes (squareSize <= 0).
            View_SetupPosition setupView = new View_SetupPosition(model);
            for (int dim : new int[]{ 0, tinyDim }) {
                setupView.setSize(dim, dim);
                BufferedImage img = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g2 = img.createGraphics();
                try {
                    setupView.paintComponent(g2);
                } finally {
                    g2.dispose();
                }
            }
            // (e) B08: View_SearchPositionBoard must paint cleanly at 0x0 and tiny sizes (squareSize <= 0).
            View_SearchPositionBoard searchBoardView = new View_SearchPositionBoard(model);
            for (int dim : new int[]{ 0, tinyDim }) {
                searchBoardView.setSize(dim, dim);
                BufferedImage img = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g2 = img.createGraphics();
                try {
                    searchBoardView.paintComponent(g2);
                } finally {
                    g2.dispose();
                }
            }
        } finally {
            view.dispose();
            session.close();
        }
    }

    public static void chessboardResetMoveTest() {
        System.out.println("TEST: View_Chessboard resetMove after DnD, off-board drop, and tree events (T63)");

        final int boardDim = 500;
        Model_JFXChess model = new Model_JFXChess();
        Workspace ws = new Workspace();
        model.setWorkspace(ws);

        Game seedGame = new Game();
        seedGame.getRootNode().setBoard(new Board(true));
        GameSession session = ws.createSession(seedGame);
        Game game = session.getGame();
        model.setGameSession(session);

        Controller_Board ctrlBoard = new Controller_Board(model, session);
        View_Chessboard view = new View_Chessboard(model, session, null, ctrlBoard);

        try {
            view.setSize(boardDim, boardDim);
            view.refreshBackground();
            assertTrue(view.squareSize > 0, "Board geometry must be initialized");

            // (a) DnD e2 -> e4, then moveBack, then single click e3 must NOT play phantom e3.
            dispatchSquareMouse(view, MouseEvent.MOUSE_PRESSED, 4, 1);
            dispatchSquareMouse(view, MouseEvent.MOUSE_RELEASED, 4, 3);
            assertEquals("e4", game.getCurrentNode().getSan(), "DnD e2->e4 must apply e4");
            assertEquals(-1, view.moveSource.x, "DnD release must reset moveSource.x");
            assertEquals(-1, view.grabbedPiece.getPiece(), "DnD release must clear grabbedPiece");

            ctrlBoard.moveBack().actionPerformed(null);
            assertEquals(game.getRootNode(), game.getCurrentNode(), "moveBack must return to root");

            dispatchSquareMouse(view, MouseEvent.MOUSE_PRESSED, 4, 2);
            dispatchSquareMouse(view, MouseEvent.MOUSE_RELEASED, 4, 2);
            assertEquals(game.getRootNode(), game.getCurrentNode(),
                    "Single click on e3 after DnD + moveBack must not apply a phantom move");
            assertEquals(1, game.getRootNode().getVariations().size(),
                    "Root must still contain only the original e4 move");

            // (b) Off-board release after pressing e2 must reset moveSource & grabbedPiece.
            dispatchSquareMouse(view, MouseEvent.MOUSE_PRESSED, 4, 1);
            assertTrue(view.grabbedPiece.getPiece() != -1, "Press on e2 must grab piece");
            view.dispatchEvent(new MouseEvent(
                    view, MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(),
                    0, 0, 0, 1, false, MouseEvent.BUTTON1));
            assertEquals(-1, view.moveSource.x, "Off-board release must reset moveSource.x");
            assertEquals(-1, view.grabbedPiece.getPiece(), "Off-board release must clear grabbedPiece");

            dispatchSquareMouse(view, MouseEvent.MOUSE_PRESSED, 4, 2);
            dispatchSquareMouse(view, MouseEvent.MOUSE_RELEASED, 4, 2);
            assertEquals(game.getRootNode(), game.getCurrentNode(),
                    "Click on e3 after off-board release must not apply a phantom move");

            // (c) Property events (boardFlipped, currentGameNodeChanged, treeChanged, gameChanged) reset move state.
            String[] resetProps = {
                "boardFlipped", "currentGameNodeChanged", "treeChanged", "gameChanged"
            };
            for (String prop : resetProps) {
                dispatchSquareMouse(view, MouseEvent.MOUSE_PRESSED, 4, 1);
                dispatchSquareMouse(view, MouseEvent.MOUSE_RELEASED, 4, 1);
                assertTrue(view.grabbedPiece.getPiece() != -1,
                        "Click-select on e2 must keep grabbedPiece before " + prop);
                view.propertyChange(new PropertyChangeEvent(session, prop, null, Boolean.TRUE));
                assertEquals(-1, view.moveSource.x, prop + " must reset moveSource.x");
                assertEquals(-1, view.grabbedPiece.getPiece(), prop + " must clear grabbedPiece");
            }

            // (d) Normal click-then-click move (e2 -> e2, then e3 -> e3) still works cleanly.
            dispatchSquareMouse(view, MouseEvent.MOUSE_PRESSED, 4, 1);
            dispatchSquareMouse(view, MouseEvent.MOUSE_RELEASED, 4, 1);
            dispatchSquareMouse(view, MouseEvent.MOUSE_PRESSED, 4, 2);
            dispatchSquareMouse(view, MouseEvent.MOUSE_RELEASED, 4, 2);
            assertEquals("e3", game.getCurrentNode().getSan(), "Click-then-click e2->e3 must still work");
            assertEquals(-1, view.grabbedPiece.getPiece(), "Click-then-click must reset grabbedPiece");
        } finally {
            view.dispose();
            session.close();
        }
    }

    private static void dispatchSquareMouse(View_Chessboard view, int eventId, int file, int rank) {
        int x = view.innerXOffset + (file * view.squareSize) + (view.squareSize / 2);
        int y = view.innerYOffset + ((7 - rank) * view.squareSize) + (view.squareSize / 2);
        view.dispatchEvent(new MouseEvent(
                view, eventId, System.currentTimeMillis(),
                0, x, y, 1, false, MouseEvent.BUTTON1));
    }

    public static void blockGuiGuardTest() {
        System.out.println("TEST: isBlockGui() guards across Controller_Board, Chessboard, Moves, and Book (T64)");

        final int boardDim = 500;
        Model_JFXChess model = new Model_JFXChess();
        Workspace ws = new Workspace();
        model.setWorkspace(ws);
        model.extBook = new PolyglotExt();

        // Build 1. e4 e5 (1... c5) so middle node has parent, multiple children, and legal alternatives.
        Game seedGame = new Game();
        seedGame.getRootNode().setBoard(new Board(true));
        seedGame.applyMove(new Move("e2e4"));
        GameNode ply1Seed = seedGame.getCurrentNode();
        seedGame.applyMove(new Move("e7e5"));
        seedGame.setCurrent(ply1Seed);
        seedGame.applyMove(new Move("c7c5"));
        seedGame.setCurrent(ply1Seed);

        GameSession session = ws.createSession(seedGame);
        Game game = session.getGame();
        GameNode root = game.getRootNode();
        GameNode ply1 = root.getVariation(0);
        game.setCurrent(ply1);
        model.setGameSession(session);

        Controller_UI ctrlUI = new Controller_UI(model);
        Controller_Board ctrlBoard = new Controller_Board(model, session);
        View_Chessboard viewBoard = new View_Chessboard(model, session, ctrlUI, ctrlBoard);
        View_Book viewBook = new View_Book(model, session, ctrlUI, ctrlBoard);

        AtomicInteger posEvents = new AtomicInteger(0);
        PropertyChangeListener posListener = evt -> {
            if ("currentGameNodeChanged".equals(evt.getPropertyName())) {
                posEvents.incrementAndGet();
            }
        };
        model.addListener(posListener);
        session.addPropertyChangeListener(posListener);

        try {
            // 1. All 6 Controller_Board entry points must no-op when isBlockGui() is true.
            session.setBlockGui(true);
            int beforeEvents = posEvents.get();

            ctrlBoard.applyMove(new Move("d7d5"));
            assertEquals(ply1, game.getCurrentNode(), "applyMove must no-op while blocked");
            assertEquals(2, ply1.getVariations().size(), "applyMove must not add variation while blocked");

            ctrlBoard.moveForward().actionPerformed(null);
            assertEquals(ply1, game.getCurrentNode(), "moveForward (multi-var) must no-op while blocked");

            ctrlBoard.moveBack().actionPerformed(null);
            assertEquals(ply1, game.getCurrentNode(), "moveBack must no-op while blocked");

            ctrlBoard.seekToEnd().actionPerformed(null);
            assertEquals(ply1, game.getCurrentNode(), "seekToEnd must no-op while blocked");

            ctrlBoard.seekToBeginning().actionPerformed(null);
            assertEquals(ply1, game.getCurrentNode(), "seekToBeginning must no-op while blocked");

            ctrlBoard.goToNode(root.getId());
            assertEquals(ply1, game.getCurrentNode(), "goToNode must no-op while blocked");
            assertEquals(beforeEvents, posEvents.get(), "Blocked Controller_Board calls must not fire node events");

            // Also verify single-child moveForward from root while blocked.
            session.setBlockGui(false);
            ctrlBoard.seekToBeginning().actionPerformed(null);
            assertEquals(root, game.getCurrentNode(), "Unblocked seekToBeginning must return to root");
            session.setBlockGui(true);
            ctrlBoard.moveForward().actionPerformed(null);
            assertEquals(root, game.getCurrentNode(), "moveForward (single-var) must no-op while blocked");

            // 2. View_Chessboard drag & release must reset grabbed piece and not apply moves while blocked.
            viewBoard.setSize(boardDim, boardDim);
            viewBoard.refreshBackground();
            assertTrue(viewBoard.squareSize > 0, "Board geometry must be initialized");

            session.setBlockGui(false);
            dispatchSquareMouse(viewBoard, MouseEvent.MOUSE_PRESSED, 4, 1);
            assertTrue(viewBoard.grabbedPiece.getPiece() != -1, "Unblocked press must grab piece");
            session.setBlockGui(true);
            dispatchSquareMouse(viewBoard, MouseEvent.MOUSE_DRAGGED, 4, 3);
            assertEquals(-1, viewBoard.grabbedPiece.getPiece(), "Blocked drag must reset grabbedPiece");
            assertEquals(-1, viewBoard.moveSource.x, "Blocked drag must reset moveSource");
            assertTrue(!viewBoard.drawGrabbedPiece, "Blocked drag must clear drawGrabbedPiece");
            assertEquals(root, game.getCurrentNode(), "Blocked drag must not change node");

            session.setBlockGui(false);
            dispatchSquareMouse(viewBoard, MouseEvent.MOUSE_PRESSED, 4, 1);
            assertTrue(viewBoard.grabbedPiece.getPiece() != -1, "Unblocked press must grab piece before release");
            session.setBlockGui(true);
            dispatchSquareMouse(viewBoard, MouseEvent.MOUSE_RELEASED, 4, 3);
            assertEquals(-1, viewBoard.grabbedPiece.getPiece(), "Blocked release must reset grabbedPiece");
            assertEquals(-1, viewBoard.moveSource.x, "Blocked release must reset moveSource");
            assertTrue(!viewBoard.drawGrabbedPiece, "Blocked release must clear drawGrabbedPiece");
            assertEquals(root, game.getCurrentNode(), "Blocked release must not apply move");

            // 3. View_Book double-click must no-op while blocked.
            PolyglotExtEntry bookEntry = new PolyglotExtEntry();
            bookEntry.setMove("d2d4");
            bookEntry.setSan("d4");
            JTable bookTable = viewBook.getTable();
            ((ExtPolyglotTableModel) bookTable.getModel()).setData(List.of(bookEntry));
            bookTable.setRowSelectionInterval(0, 0);
            bookTable.dispatchEvent(new MouseEvent(
                    bookTable, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(),
                    0, 5, 5, 2, false, MouseEvent.BUTTON1));
            assertEquals(root, game.getCurrentNode(), "Blocked View_Book double-click must not apply move");
            assertEquals(1, root.getVariations().size(), "Blocked View_Book must not add d4 variation");

            // 4. View_Moves onLinkClick & handleRightClick must no-op while blocked.
            SwingUtilities.invokeAndWait(() -> {
                View_Moves viewMoves = new View_Moves(model, session, ctrlUI, ctrlBoard);
                try {
                    HyperlinkEvent linkEvt = new HyperlinkEvent(
                            viewMoves, HyperlinkEvent.EventType.ACTIVATED, null, "#" + ply1.getId());
                    viewMoves.onLinkClick(linkEvt);
                    assertEquals(root, game.getCurrentNode(), "Blocked View_Moves link click must not navigate");

                    viewMoves.setBounds(0, 0, 400, 200);
                    viewMoves.setText("<html><body><a href=\"#" + ply1.getId() + "\">e4</a></body></html>");
                    viewMoves.doLayout();
                    String rendered = viewMoves.getDocument().getText(0, viewMoves.getDocument().getLength());
                    int idx = rendered.indexOf("e4");
                    assertTrue(idx >= 0, "Move anchor text must exist");
                    Rectangle2D rect = viewMoves.modelToView2D(idx);
                    assertTrue(rect != null, "Move anchor must lay out to non-null bounds");
                    MouseEvent rightClick = new MouseEvent(
                            viewMoves, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(),
                            InputEvent.BUTTON3_DOWN_MASK,
                            (int) rect.getCenterX(), (int) rect.getCenterY(),
                            1, true, MouseEvent.BUTTON3);
                    viewMoves.dispatchEvent(rightClick);
                    assertEquals(root, game.getCurrentNode(), "Blocked View_Moves right-click must not navigate");
                } catch (Exception ex) {
                    throw new AssertionError("Blocked View_Moves check must not throw", ex);
                } finally {
                    viewMoves.dispose();
                }
            });
        } catch (Exception ex) {
            throw new AssertionError("blockGuiGuardTest failed", ex);
        } finally {
            model.removeListener(posListener);
            session.removePropertyChangeListener(posListener);
            viewBoard.dispose();
            viewBook.dispose();
            session.close();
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

    private static void verifyDialogPlayGuards() {
        if (GraphicsEnvironment.isHeadless()) {
            return;
        }

        try {
            SwingUtilities.invokeAndWait(() -> {
                // MultiPV=true, UCI_LimitStrength=false -> slider must be disabled
                Engine multiPvOnly = new Engine();
                multiPvOnly.setName("MultiPvOnly");
                EngineOption mpv = new EngineOption();
                mpv.parseUciOptionString("option name MultiPV type spin default 1 min 1 max 4");
                multiPvOnly.addEngineOption(mpv);

                // MultiPV=false, UCI_LimitStrength=true -> slider must be enabled and elo synced
                Engine limitOnly = eloEngine(1800, false);
                limitOnly.setName("LimitStrengthOnly");

                // Order 1: MultiPV-only first, then LimitStrength-only
                ArrayList<Engine> listA = new ArrayList<>();
                listA.add(multiPvOnly);
                listA.add(limitOnly);
                DialogPlayEngine dlgA = new DialogPlayEngine(null, listA);
                try {
                    JList<?> uiList = findComponent(dlgA, JList.class);
                    JSlider slider = findComponent(dlgA, JSlider.class);
                    JButton okBtn = findButton(dlgA, "OK");
                    assertTrue(uiList != null && slider != null && okBtn != null,
                            "DialogPlayEngine controls must exist");
                    assertTrue(!slider.isEnabled(),
                            "MultiPV-only engine must not enable Elo slider");
                    assertTrue(okBtn.isEnabled(), "OK enabled when engine selected");

                    // Select LimitStrength-only engine: slider enables and elo > 0 without dragging
                    uiList.setSelectedIndex(1);
                    assertTrue(slider.isEnabled(),
                            "LimitStrength-only engine must enable Elo slider");
                    assertEquals(1800, dlgA.getElo(),
                            "getElo() must reflect engine Elo without dragging slider");
                    assertEquals(1, dlgA.getSelectedEngineIdx(), "Selected engine index updated to 1");

                    // Ctrl+click deselection (-1) must not throw and must disable OK
                    uiList.clearSelection();
                    assertTrue(!okBtn.isEnabled(),
                            "Deselecting engine must disable OK button");

                    // Re-selecting restores OK and Elo
                    uiList.setSelectedIndex(1);
                    assertTrue(okBtn.isEnabled(), "Re-selecting engine re-enables OK button");
                    assertEquals(1800, dlgA.getElo(), "Re-selected engine retains Elo 1800");
                } finally {
                    dlgA.dispose();
                }

                // Order 2: LimitStrength-only at index 0 -> getElo() > 0 immediately on open
                ArrayList<Engine> listB = new ArrayList<>();
                listB.add(limitOnly);
                listB.add(multiPvOnly);
                DialogPlayEngine dlgB = new DialogPlayEngine(null, listB);
                try {
                    JList<?> uiList = findComponent(dlgB, JList.class);
                    JSlider slider = findComponent(dlgB, JSlider.class);
                    assertTrue(slider.isEnabled(),
                            "Initial LimitStrength engine must enable Elo slider");
                    assertTrue(dlgB.getElo() > 0 && dlgB.getElo() == 1800,
                            "Initial getElo() must be > 0 without dragging slider");

                    uiList.setSelectedIndex(1);
                    assertTrue(!slider.isEnabled(),
                            "Switching to MultiPV-only engine must disable Elo slider");
                } finally {
                    dlgB.dispose();
                }

                // Empty engine list must not throw and keeps OK disabled
                DialogPlayEngine dlgEmpty = new DialogPlayEngine(null, new ArrayList<>());
                try {
                    JButton okBtn = findButton(dlgEmpty, "OK");
                    assertTrue(okBtn != null && !okBtn.isEnabled(),
                            "Empty DialogPlayEngine must disable OK button");
                } finally {
                    dlgEmpty.dispose();
                }

                // DialogPlayBot: null portrait guard and Ctrl+click deselection guard
                BotEngine noPortraitBot = new BotEngine();
                noPortraitBot.setName("Ghost Bot");
                noPortraitBot.setElo("1200");
                noPortraitBot.setBio("No portrait resource");

                ArrayList<BotEngine> realBots = BotEngines.createEngines("dummy_sf5");
                ArrayList<BotEngine> testBots = new ArrayList<>();
                testBots.add(noPortraitBot);
                testBots.add(realBots.get(0));

                DialogPlayBot dlgBot = new DialogPlayBot(null, testBots);
                try {
                    JList<?> uiList = findComponent(dlgBot, JList.class);
                    JButton okBtn = findButton(dlgBot, "OK");
                    assertTrue(uiList != null && okBtn != null, "DialogPlayBot controls must exist");
                    assertTrue(okBtn.isEnabled(), "Bot with null portrait still enables OK");
                    assertEquals(0, dlgBot.getBotIndex(), "Initial bot index is 0");

                    uiList.setSelectedIndex(1);
                    assertEquals(1, dlgBot.getBotIndex(), "Selecting bot 1 updates botIndex");
                    assertTrue(okBtn.isEnabled(), "OK stays enabled for bot 1");

                    // Ctrl+click deselection (-1) disables OK without corrupting botIndex
                    uiList.clearSelection();
                    assertTrue(!okBtn.isEnabled(), "Deselecting bot disables OK");
                    assertTrue(dlgBot.getBotIndex() >= 0,
                            "Deselection must not set botIndex to -1");

                    uiList.setSelectedIndex(0);
                    assertTrue(okBtn.isEnabled(), "Re-selecting null-portrait bot re-enables OK");
                    assertEquals(0, dlgBot.getBotIndex(), "Re-selecting bot 0 restores botIndex");
                } finally {
                    dlgBot.dispose();
                }

                // Empty bot list must not throw and keeps OK disabled
                DialogPlayBot dlgEmptyBot = new DialogPlayBot(null, new ArrayList<>());
                try {
                    JButton okBtn = findButton(dlgEmptyBot, "OK");
                    assertTrue(okBtn != null && !okBtn.isEnabled(),
                            "Empty DialogPlayBot must disable OK button");
                } finally {
                    dlgEmptyBot.dispose();
                }
            });
        } catch (Exception e) {
            throw new AssertionError("verifyDialogPlayGuards failed", e);
        }
    }

    private static void verifyEngineOptionParserT61() {
        // 1. "type" substring inside option name ("backend_type") must not confuse type detection.
        EngineOption backend = new EngineOption();
        assertTrue(backend.parseUciOptionString(
                "option name backend_type type combo default cuda var cuda var cpu"),
                "Parse option containing 'type' in name");
        assertEquals("backend_type", backend.name, "backend_type name preserved");
        assertEquals(EngineOption.EN_OPT_TYPE_COMBO, backend.type, "backend_type parsed as combo");
        assertEquals("cuda", backend.comboDefault, "backend_type default");
        assertEquals(List.of("cuda", "cpu"), backend.comboValues, "backend_type combo values");

        // 2. Spaced string path default survives intact.
        EngineOption tbPath = new EngineOption();
        assertTrue(tbPath.parseUciOptionString(
                "option name SyzygyPath type string default C:\\Program Files\\tb"),
                "Parse spaced string default");
        assertEquals(EngineOption.EN_OPT_TYPE_STRING, tbPath.type, "Spaced string type");
        assertEquals("C:\\Program Files\\tb", tbPath.stringDefault, "Spaced string default preserved");
        assertEquals("C:\\Program Files\\tb", tbPath.stringValue, "Spaced string value preserved");

        // 3. String default containing another UCI type phrase must stay STRING (else-if guard).
        EngineOption phraseStr = new EngineOption();
        assertTrue(phraseStr.parseUciOptionString(
                "option name Notes type string default my type check value"),
                "Parse string containing 'type check'");
        assertEquals(EngineOption.EN_OPT_TYPE_STRING, phraseStr.type,
                "String option must not be reclassified as check");
        assertEquals("my type check value", phraseStr.stringDefault,
                "String default containing 'type check' preserved");

        // 4. Multi-word combo default and var entries survive intact and round-trip cleanly.
        EngineOption multiCombo = new EngineOption();
        assertTrue(multiCombo.parseUciOptionString(
                "option name Play Style type combo default Very Aggressive var Solid var Very Aggressive var Risky"),
                "Parse multi-word combo");
        assertEquals("Play Style", multiCombo.name, "Multi-word combo name");
        assertEquals(EngineOption.EN_OPT_TYPE_COMBO, multiCombo.type, "Multi-word combo type");
        assertEquals("Very Aggressive", multiCombo.comboDefault, "Multi-word combo default");
        assertEquals("Very Aggressive", multiCombo.comboValue, "Multi-word combo value");
        assertEquals(List.of("Solid", "Very Aggressive", "Risky"), multiCombo.comboValues,
                "Multi-word combo vars");

        EngineOption comboRoundTrip = new EngineOption();
        assertTrue(comboRoundTrip.parseUciOptionString(multiCombo.toUciOptionString()),
                "Round-trip multi-word combo via toUciOptionString");
        assertEquals("Very Aggressive", comboRoundTrip.comboDefault, "Round-trip combo default");
        assertEquals(List.of("Solid", "Very Aggressive", "Risky"), comboRoundTrip.comboValues,
                "Round-trip combo vars");

        // 5. 64-bit spin bounds clamp cleanly to signed 32-bit int without throwing.
        EngineOption bigSpin = new EngineOption();
        assertTrue(bigSpin.parseUciOptionString(
                "option name Hash64 type spin default 64 min -5000000000 max 4294967295"),
                "Parse 64-bit spin bounds");
        assertEquals(EngineOption.EN_OPT_TYPE_SPIN, bigSpin.type, "64-bit spin type");
        assertEquals(64, bigSpin.spinDefault, "64-bit spin default");
        assertEquals(Integer.MIN_VALUE, bigSpin.spinMin, "64-bit spin min clamped to Integer.MIN_VALUE");
        assertEquals(Integer.MAX_VALUE, bigSpin.spinMax, "64-bit spin max clamped to Integer.MAX_VALUE");
    }

    private static void verifyClampedSpinnersT61() {
        if (GraphicsEnvironment.isHeadless()) {
            return;
        }

        try {
            SwingUtilities.invokeAndWait(() -> {
                // DialogThreads clamps out-of-range initial values and inverted bounds.
                DialogThreads dlgHigh = new DialogThreads(null, 1, 4, 16);
                try {
                    assertEquals(4, dlgHigh.getNrThreads(), "DialogThreads clamps initial > max");
                } finally {
                    dlgHigh.dispose();
                }

                DialogThreads dlgLow = new DialogThreads(null, 2, 4, 0);
                try {
                    assertEquals(2, dlgLow.getNrThreads(), "DialogThreads clamps initial < min");
                } finally {
                    dlgLow.dispose();
                }

                DialogThreads dlgInverted = new DialogThreads(null, 4, 2, 10);
                try {
                    assertEquals(4, dlgInverted.getNrThreads(), "DialogThreads normalizes min > max");
                } finally {
                    dlgInverted.dispose();
                }

                // DialogEngineOptions clamps out-of-range/inverted spin options & guards null combo selection.
                ArrayList<EngineOption> opts = new ArrayList<>();
                EngineOption spinAbove = new EngineOption();
                spinAbove.type = EngineOption.EN_OPT_TYPE_SPIN;
                spinAbove.name = "Hash";
                spinAbove.spinMin = 1;
                spinAbove.spinMax = 16;
                spinAbove.spinDefault = 16;
                spinAbove.spinValue = 64;
                opts.add(spinAbove);

                EngineOption spinInverted = new EngineOption();
                spinInverted.type = EngineOption.EN_OPT_TYPE_SPIN;
                spinInverted.name = "Contempt";
                spinInverted.spinMin = 10;
                spinInverted.spinMax = 4;
                spinInverted.spinDefault = 10;
                spinInverted.spinValue = 2;
                opts.add(spinInverted);

                EngineOption emptyCombo = new EngineOption();
                emptyCombo.type = EngineOption.EN_OPT_TYPE_COMBO;
                emptyCombo.name = "EmptyCombo";
                emptyCombo.comboDefault = "Fallback";
                emptyCombo.comboValue = "Fallback";
                opts.add(emptyCombo);

                DialogEngineOptions dlgOpts = new DialogEngineOptions(null, opts);
                try {
                    JButton okBtn = findButton(dlgOpts, "OK");
                    assertTrue(okBtn != null, "DialogEngineOptions OK button exists");
                    okBtn.doClick();
                    assertTrue(dlgOpts.isConfirmed(), "DialogEngineOptions OK confirms cleanly");
                    ArrayList<EngineOption> saved = dlgOpts.getOptions();
                    assertEquals(16, saved.get(0).spinValue, "Out-of-range spin clamped to max");
                    assertEquals(10, saved.get(1).spinValue, "Inverted spin normalized to safeMin");
                    assertEquals("Fallback", saved.get(2).comboValue,
                            "Null combo selection must not overwrite existing comboValue");
                } finally {
                    dlgOpts.dispose();
                }
            });
        } catch (Exception e) {
            throw new AssertionError("verifyClampedSpinnersT61 failed", e);
        }

        // Controller_Engine.changeNrThreads clamps initialThreads and restores shortcuts in finally.
        Model_JFXChess model = new Model_JFXChess();
        Workspace ws = new Workspace();
        model.setWorkspace(ws);
        model.maxCpus = 3; // maxCpusAvail == 2
        Engine eng = createTestEngine("ThreadClamped", "/bin/eng");
        eng.setThreads(8); // exceeds maxCpusAvail (2)
        model.engines.add(eng);
        Game game = new Game();
        game.getRootNode().setBoard(new Board(true));
        GameSession session = ws.createSession(game);
        session.setActiveEngine(eng.makeCopy());
        model.setGameSession(session);
        Controller_Engine ctrl = new Controller_Engine(model);

        try {
            SwingUtilities.invokeAndWait(() -> {
                Timer closer = new Timer(25, null);
                closer.addActionListener(evt -> {
                    for (Window w : Window.getWindows()) {
                        if (w instanceof DialogThreads dlg && w.isShowing()) {
                            JButton cancelBtn = findButton(dlg, "Cancel");
                            if (cancelBtn != null) {
                                assertEquals(2, dlg.getNrThreads(),
                                        "changeNrThreads must clamp initial spinner value to maxThreads");
                                closer.stop();
                                cancelBtn.doClick();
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
            assertTrue(model.getShortcutsEnabled(),
                    "changeNrThreads must restore shortcutsEnabled=true");
        } catch (Exception e) {
            throw new AssertionError("Controller_Engine.changeNrThreads clamp test failed", e);
        } finally {
            session.close();
        }
    }

    private static void verifyProbeUciDeadlineT61() {
        java.lang.reflect.Method probe;
        try {
            probe = DialogEngines.class.getDeclaredMethod(
                    "probeUciCommand", String[].class, String.class, long.class);
            probe.setAccessible(true);
        } catch (NoSuchMethodException e) {
            throw new AssertionError("DialogEngines.probeUciCommand missing", e);
        }

        String javaExe = resolveJavaExecutable();
        String cp = System.getProperty("java.class.path");

        // 1. Slow engine (1000ms > old 800ms) succeeds cleanly within 5s deadline.
        String[] slowCmd = new String[] {
            javaExe, "-cp", cp, TestGuiAndEngineRegressions.class.getName(),
            ARG_DUMMY_ENGINE, DummyMode.SLOW_UCI_PROBE.arg
        };
        Engine slowEngine = invokeProbe(probe, slowCmd, "/mock/slow", 5_000L);
        assertEquals("SlowProbeEngine", slowEngine.getName(),
                "Slow UCI engine past 800ms must still be discovered");
        assertEquals(1, slowEngine.options.size(), "Slow UCI engine option parsed");
        assertEquals("backend_type", slowEngine.options.get(0).name, "Parsed backend_type option");
        assertEquals("Very Aggressive", slowEngine.options.get(0).comboDefault,
                "Parsed multi-word combo default from probed engine");

        // 2. Immediate-EOF process returns cleanly with empty name and no NPE on readLine() == null.
        String[] eofCmd = new String[] {
            javaExe, "-cp", cp, TestGuiAndEngineRegressions.class.getName(),
            ARG_DUMMY_ENGINE, DummyMode.IMMEDIATE_EOF.arg
        };
        Engine eofEngine = invokeProbe(probe, eofCmd, "/mock/eof", 2_000L);
        assertEquals("", eofEngine.getName(), "Immediate-EOF engine yields empty name without NPE");

        // 3. Hung process stops promptly at wall-clock deadline without hanging.
        String[] hangCmd = new String[] {
            javaExe, "-cp", cp, TestGuiAndEngineRegressions.class.getName(),
            ARG_DUMMY_ENGINE, DummyMode.NO_UCIOK_HANG.arg
        };
        long t0 = System.currentTimeMillis();
        Engine hangEngine = invokeProbe(probe, hangCmd, "/mock/hang", 400L);
        long elapsed = System.currentTimeMillis() - t0;
        assertTrue(elapsed < 2_500L, "Hung probe must terminate near deadline, took " + elapsed + "ms");
        assertTrue(hangEngine != null, "Hung probe returned Engine object");
    }

    private static Engine invokeProbe(java.lang.reflect.Method probe,
                                      String[] cmd,
                                      String path,
                                      long timeoutMs) {
        try {
            return (Engine) probe.invoke(null, (Object) cmd, path, timeoutMs);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("probeUciCommand invocation failed", e);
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

    private static <T extends Component> void findComponents(Container root, Class<T> type, List<T> out) {
        for (Component c : root.getComponents()) {
            if (type.isInstance(c)) {
                out.add(type.cast(c));
            }
            if (c instanceof Container child) {
                findComponents(child, type, out);
            }
        }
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
                                             String expectedHeader,
                                             String label) {
        Game g = new Game();
        g.getRootNode().setBoard(endBoard);
        GameSession s = ws.createSession(g);
        model.setGameSession(s);
        s.markClean();
        s.setMode(mode);
        AtomicInteger treeEvents = new AtomicInteger(0);
        PropertyChangeListener treeListener = evt -> {
            if ("treeChanged".equals(evt.getPropertyName())) {
                treeEvents.incrementAndGet();
            }
        };
        model.addListener(treeListener);
        try {
            ctrl.handleNewBoardPosition(s);
        } finally {
            model.removeListener(treeListener);
        }
        assertEquals(Model_JFXChess.MODE_ENTER_MOVES, s.getMode(), label + " switches to ENTER_MOVES");
        assertEquals(expectedResult, s.getGame().getResult(), label + " result");
        assertEquals(expectedHeader, s.getGame().getHeader(HEADER_RESULT), label + " [Result] header");
        assertTrue(s.isDirty(), label + " must mark session dirty");
        assertTrue(treeEvents.get() >= 1, label + " must fire treeChanged");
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

    private static JRadioButton findRadioButton(Container root, String text) {
        for (Component c : root.getComponents()) {
            if (c instanceof JRadioButton rb && text.equals(rb.getText())) {
                return rb;
            }
            if (c instanceof Container child) {
                JRadioButton found = findRadioButton(child, text);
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

    private static void verifyBookDepthTiers() {
        java.lang.reflect.Method m;
        try {
            m = Controller_Engine.class.getDeclaredMethod("bookMaxPliesForEngine", Engine.class);
            m.setAccessible(true);
        } catch (NoSuchMethodException e) {
            throw new AssertionError("bookMaxPliesForEngine(Engine) missing", e);
        }

        // Exact boundary Elos must hit the lower tier, Elo + 1 the next one
        int[][] cases = {
            {1200, 10}, {1400, 10}, {1401, 12}, {1600, 12}, {1601, 14},
            {1800, 14}, {1801, 16}, {2000, 16}, {2001, 18}, {2200, 18},
            {2201, Integer.MAX_VALUE}
        };
        for (int[] c : cases) {
            BotEngine bot = new BotEngine();
            bot.setElo(String.valueOf(c[0]));
            assertEquals(c[1], invokeBookPlies(m, bot), "Bot book plies for Elo " + c[0]);

            Engine limited = eloEngine(c[0], true);
            assertEquals(c[1], invokeBookPlies(m, limited), "Limited engine book plies for Elo " + c[0]);
        }

        // Unlimited strength, invalid bot Elo, and null engine keep the full book
        assertEquals(Integer.MAX_VALUE, invokeBookPlies(m, eloEngine(1400, false)),
                "UCI_LimitStrength off -> unlimited book");
        BotEngine badBot = new BotEngine();
        badBot.setElo("n/a");
        assertEquals(Integer.MAX_VALUE, invokeBookPlies(m, badBot), "Unparsable bot Elo -> unlimited book");
        assertEquals(Integer.MAX_VALUE, invokeBookPlies(m, null), "Null engine -> unlimited book");

        // Real bots (no UCI_LimitStrength) must still get a finite book depth when weak
        for (BotEngine bot : BotEngines.createEngines("dummy_sf5")) {
            int elo = Integer.parseInt(bot.getElo().trim());
            int plies = invokeBookPlies(m, bot);
            if (elo <= BOOK_TIER_MAX_ELO) {
                assertTrue(plies < Integer.MAX_VALUE, "Bot " + bot.getName() + " must have limited book");
            }
        }
    }

    public static void pasteSetupGameChangedTest() {
        System.out.println("TEST: Paste null guard, Setup/Paste DB detach & gameChanged engine sync (T66)");

        final Path fakeDbPath = Path.of("fake_t66_db.pgn");
        final String pastedPgn = "1. e4 e5 2. Nf3 Nc6";
        final String garbageText = "not a fen or chess game @@@";
        final String customFen = "4k3/8/8/8/8/8/4P3/4K3 w - - 0 1";
        final int setupDialogPollMs = 30;

        Model_JFXChess model = new Model_JFXChess();
        Workspace ws = new Workspace();
        model.setWorkspace(ws);
        model.extBook = new PolyglotExt();

        GameSession session = ws.createSession(createGameWithMoves("d2d4"));
        GameSession otherSession = ws.createSession(createGameWithMoves("c2c4"));
        model.setGameSession(session);

        AtomicReference<String> mockClipboard = new AtomicReference<>();
        Controller_UI ctrlUi = new Controller_UI(model) {
            @Override
            public String readTextFromClipboard() {
                return mockClipboard.get();
            }
        };

        PgnSourceReference dbRef = new PgnSourceReference(fakeDbPath, UUID.randomUUID(), 1L);
        session.setPgnSourceReference(dbRef);
        Game originalGame = session.getGame();

        // 1. Null, empty, blank, and garbage clipboard values must not throw or detach DB ref.
        for (String ignoredInput : new String[]{ null, "", "   \n\t  ", garbageText, "42", "1.", "; note" }) {
            mockClipboard.set(ignoredInput);
            ctrlUi.pasteFenOrGame().actionPerformed(null);
            assertEquals(originalGame, session.getGame(),
                    "Ignored paste input must keep current game: " + ignoredInput);
            assertEquals(dbRef, session.getPgnSourceReference(),
                    "Ignored paste input must keep pgnSourceReference: " + ignoredInput);
        }

        // 2. Valid FEN paste replaces game and detaches DB source reference.
        mockClipboard.set("  " + BLACK_TO_MOVE_FEN + "\n");
        ctrlUi.pasteFenOrGame().actionPerformed(null);
        assertEquals(BLACK_TO_MOVE_FEN, session.getCurrentBoard().fen(),
                "Valid FEN paste must load board position");
        assertEquals(null, session.getPgnSourceReference(),
                "Valid FEN paste must clear pgnSourceReference");

        // 3. Valid PGN paste replaces game and detaches DB source reference.
        PgnSourceReference dbRefPgn = new PgnSourceReference(fakeDbPath, UUID.randomUUID(), 2L);
        session.setPgnSourceReference(dbRefPgn);
        mockClipboard.set(pastedPgn);
        ctrlUi.pasteFenOrGame().actionPerformed(null);
        assertTrue(session.getGame().getRootNode().hasChild(),
                "Valid PGN paste must load moves");
        assertEquals(null, session.getPgnSourceReference(),
                "Valid PGN paste must clear pgnSourceReference");

        // 4. Blocked GUI ignores both pasteFenOrGame() and setupNewPosition().
        PgnSourceReference dbRefBlocked = new PgnSourceReference(fakeDbPath, UUID.randomUUID(), 3L);
        session.setPgnSourceReference(dbRefBlocked);
        Game gameBeforeBlocked = session.getGame();
        model.setBlockGUI(true);
        model.setShortcutsEnabled(true);

        mockClipboard.set(customFen);
        ctrlUi.pasteFenOrGame().actionPerformed(null);
        assertEquals(gameBeforeBlocked, session.getGame(),
                "Blocked GUI must ignore pasteFenOrGame()");
        assertEquals(dbRefBlocked, session.getPgnSourceReference(),
                "Blocked GUI paste must keep pgnSourceReference");

        ctrlUi.setupNewPosition().actionPerformed(null);
        assertEquals(gameBeforeBlocked, session.getGame(),
                "Blocked GUI must ignore setupNewPosition()");
        assertEquals(dbRefBlocked, session.getPgnSourceReference(),
                "Blocked GUI setupNewPosition must keep pgnSourceReference");
        assertTrue(model.getShortcutsEnabled(),
                "Blocked GUI setupNewPosition must not alter shortcutsEnabled");
        model.setBlockGUI(false);

        // 5. Confirmed setupNewPosition() replaces game and detaches DB source reference.
        if (!GraphicsEnvironment.isHeadless()) {
            try {
                SwingUtilities.invokeAndWait(() -> {
                    PgnSourceReference dbRefSetup = new PgnSourceReference(
                            fakeDbPath, UUID.randomUUID(), 4L);
                    session.setPgnSourceReference(dbRefSetup);
                    Game beforeSetup = session.getGame();

                    Timer autoConfirm = new Timer(setupDialogPollMs, null);
                    autoConfirm.addActionListener(evt -> {
                        for (Window w : Window.getWindows()) {
                            if (w instanceof DialogSetupPosition && w.isShowing()) {
                                JButton btnOk = findButton(w, "OK");
                                if (btnOk != null && btnOk.isEnabled()) {
                                    autoConfirm.stop();
                                    btnOk.doClick();
                                }
                            }
                        }
                    });
                    autoConfirm.start();
                    try {
                        ctrlUi.setupNewPosition().actionPerformed(null);
                    } finally {
                        autoConfirm.stop();
                    }

                    assertTrue(session.getGame() != beforeSetup,
                            "Confirmed setupNewPosition() must replace game");
                    assertEquals(null, session.getPgnSourceReference(),
                            "Confirmed setupNewPosition() must clear pgnSourceReference");
                    assertTrue(model.getShortcutsEnabled(),
                            "setupNewPosition() must restore shortcutsEnabled");
                });
            } catch (Exception ex) {
                throw new AssertionError("setupNewPosition() test failed", ex);
            }
        }

        // 6. Controller_Engine reacts to game replacement on gameChanged, not tab switching.
        Path tempDir = null;
        Engine origSelectedAnalysis = model.selectedAnalysisEngine;
        Controller_Engine ctrlEngine = new Controller_Engine(model);
        try {
            tempDir = Files.createTempDirectory("jfxchess_t66_");
            Path analysisLog = tempDir.resolve("analysis_t66.log");
            Engine liveAnalysisEng = createLiveMockEngine(
                    "T66Analysis", createPlayLogScript(tempDir, "ana_t66", analysisLog));
            model.selectedAnalysisEngine = liveAnalysisEng;

            ctrlEngine.activateAnalysisMode(session);
            assertEquals(Model_JFXChess.MODE_ANALYSIS, session.getMode(),
                    "Analysis mode must be active");
            assertTrue(waitUntil(() -> countLogExact(analysisLog, "go infinite") >= 1, CHILD_BOOT_TIMEOUT_MS),
                    "Initial analysis go infinite not observed");

            // Switching tabs and back must not resend position/go infinite.
            int goCountBeforeSwitch = countLogExact(analysisLog, "go infinite");
            model.setGameSession(otherSession);
            model.setGameSession(session);
            assertEquals(Model_JFXChess.MODE_ANALYSIS, session.getMode(),
                    "Tab switch must keep MODE_ANALYSIS");

            // Pasting a custom FEN while in MODE_ANALYSIS must push the new position to engine.
            mockClipboard.set(customFen);
            ctrlUi.pasteFenOrGame().actionPerformed(null);
            assertTrue(waitUntil(() -> hasLogPrefix(analysisLog, "position fen " + customFen), CHILD_BOOT_TIMEOUT_MS),
                    "MODE_ANALYSIS must send pasted FEN position on gameChanged");
            assertTrue(waitUntil(() -> countLogExact(analysisLog, "go infinite") > goCountBeforeSwitch,
                            CHILD_BOOT_TIMEOUT_MS),
                    "MODE_ANALYSIS must restart go infinite on gameChanged");

            // Play / Playout modes: tab switch preserves mode, game replacement stops and resets.
            int[] playModes = {
                Model_JFXChess.MODE_PLAY_WHITE,
                Model_JFXChess.MODE_PLAY_BLACK,
                Model_JFXChess.MODE_PLAYOUT_POSITION,
                Model_JFXChess.MODE_GAME_ANALYSIS
            };
            for (int playMode : playModes) {
                session.setMode(playMode);
                model.setBlockGUI(true);
                model.setGameSession(otherSession);
                model.setGameSession(session);
                assertEquals(playMode, session.getMode(),
                        "Tab switch must preserve play/playout mode " + playMode);

                model.setGame(createGameWithMoves("e2e4"));
                assertEquals(Model_JFXChess.MODE_ENTER_MOVES, session.getMode(),
                        "Game replacement must reset play/playout mode " + playMode + " to MODE_ENTER_MOVES");
                assertTrue(!session.isBlockGui() && !model.isBlockGUI(),
                        "Game replacement from play/playout mode must unlock GUI");
            }
        } catch (AssertionError ae) {
            throw ae;
        } catch (Exception ex) {
            throw new AssertionError("pasteSetupGameChangedTest engine check failed", ex);
        } finally {
            model.selectedAnalysisEngine = origSelectedAnalysis;
            for (GameSession s : new ArrayList<>(ws.getSessions())) {
                s.close();
            }
            deleteDirQuietly(tempDir);
        }
    }

    public static void gameTabHeaderAndHighlightTest() {
        System.out.println("TEST: View_GameTab dark-theme highlight contrast and header NPE/HTML escape (T69)");

        Model_JFXChess model = new Model_JFXChess();
        Workspace ws = new Workspace();
        model.setWorkspace(ws);
        Game seed = createGameWithMoves("e2e4");
        GameSession session = ws.createSession(seed);
        Game game = session.getGame();
        game.goToLeaf();
        model.setGameSession(session);
        Controller_UI ctrlUI = new Controller_UI(model);
        Controller_Engine ctrlEngine = new Controller_Engine(model);

        try {
            SwingUtilities.invokeAndWait(() -> {
                Object origTextPaneBg = UIManager.getDefaults().get("TextPane.selectionBackground");
                Object origLafTextPaneBg = UIManager.getLookAndFeelDefaults().get("TextPane.selectionBackground");
                Object origListBg = UIManager.getDefaults().get("List.selectionBackground");
                View_GameTab tab = new View_GameTab(model, session, ctrlUI, ctrlEngine);
                try {
                    JLabel headerLabel = findComponent(tab, JLabel.class);
                    View_Moves viewMoves = findComponent(tab, View_Moves.class);
                    assertTrue(headerLabel != null && viewMoves != null,
                            "View_GameTab must contain gameHeader JLabel and View_Moves");

                    // 1. clearHeaders() omits Site and resetHeaders() omits Date -> must not throw NPE or show "null"
                    game.clearHeaders();
                    tab.propertyChange(new PropertyChangeEvent(session, "pgnHeadersChanged", null, null));
                    assertTrue(!headerLabel.getText().contains("null"),
                            "Cleared headers must not render literal 'null': " + headerLabel.getText());

                    game.resetHeaders();
                    tab.propertyChange(new PropertyChangeEvent(session, "pgnHeadersChanged", null, null));
                    assertTrue(!headerLabel.getText().contains("null"),
                            "Reset headers with absent Date must not throw NPE or render 'null': "
                                    + headerLabel.getText());

                    // 2. HTML-sensitive characters in PGN headers must be escaped
                    game.setHeader("White", "A <B> & C");
                    game.setHeader("Black", "D > E");
                    game.setHeader("Site", "<Club & Hall>");
                    game.setHeader("Date", "2026.<01>.01");
                    tab.propertyChange(new PropertyChangeEvent(session, "pgnHeadersChanged", null, null));
                    String html = headerLabel.getText();
                    assertTrue(html.contains("A &lt;B&gt; &amp; C"),
                            "White header must HTML-escape <, >, &: " + html);
                    assertTrue(html.contains("D &gt; E"),
                            "Black header must HTML-escape >: " + html);
                    assertTrue(html.contains("&lt;Club &amp; Hall&gt;"),
                            "Site header must HTML-escape <, >, &: " + html);
                    assertTrue(html.contains("2026.&lt;01&gt;.01"),
                            "Date header must HTML-escape <, >: " + html);
                    assertTrue(!html.contains("<B>") && !html.contains("<Club"),
                            "Raw unescaped tags must not appear in header HTML: " + html);

                    // 3. Move highlight uses TextPane.selectionBackground, falling back to List.selectionBackground
                    Color darkSel = new Color(0x21, 0x42, 0x83);
                    Color listSel = new Color(0x33, 0x55, 0x77);
                    UIManager.put("TextPane.selectionBackground", darkSel);
                    UIManager.put("List.selectionBackground", listSel);
                    SwingUtilities.updateComponentTreeUI(tab);

                    Highlighter.Highlight[] highlights = viewMoves.getHighlighter().getHighlights();
                    assertEquals(1, highlights.length, "Active move must have exactly 1 highlight after full tree UI update");
                    Color applied = ((DefaultHighlighter.DefaultHighlightPainter) highlights[0].getPainter())
                            .getColor();
                    assertEquals(darkSel, applied,
                            "Move highlight must use TextPane.selectionBackground");

                    UIManager.put("TextPane.selectionBackground", null);
                    UIManager.getLookAndFeelDefaults().remove("TextPane.selectionBackground");
                    SwingUtilities.updateComponentTreeUI(tab);
                    highlights = viewMoves.getHighlighter().getHighlights();
                    assertEquals(1, highlights.length, "Active move must remain highlighted on fallback");
                    Color fallbackApplied = ((DefaultHighlighter.DefaultHighlightPainter) highlights[0].getPainter())
                            .getColor();
                    assertEquals(listSel, fallbackApplied,
                            "Move highlight must fall back to List.selectionBackground");
                } finally {
                    UIManager.put("TextPane.selectionBackground", origTextPaneBg);
                    UIManager.getLookAndFeelDefaults().put("TextPane.selectionBackground", origLafTextPaneBg);
                    UIManager.put("List.selectionBackground", origListBg);
                    tab.dispose();
                }
            });
        } catch (AssertionError ae) {
            throw ae;
        } catch (Exception ex) {
            throw new AssertionError("gameTabHeaderAndHighlightTest failed", ex);
        } finally {
            session.close();
        }
    }

    // Verify macOS integration helpers, shortcut mapping, and platform menu layout.
    public static void macOsIntegrationTest() {
        System.out.println("TEST: macOS integration properties, shortcuts, and menu layout");

        final String propScreenMenu = "apple.laf.useScreenMenuBar";
        final String propAppName = "apple.awt.application.name";
        final String propAppearance = "apple.awt.application.appearance";

        int expectedMask = GraphicsEnvironment.isHeadless()
                ? (SystemInfo.isMacOS ? InputEvent.META_DOWN_MASK : InputEvent.CTRL_DOWN_MASK)
                : Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        assertEquals(expectedMask, MacOsIntegration.getMenuShortcutMask(),
                "Menu shortcut mask must match platform Toolkit mask");

        int expectedStopKey = SystemInfo.isMacOS ? KeyEvent.VK_K : KeyEvent.VK_M;
        assertEquals(expectedStopKey, MacOsIntegration.getStopEngineKeyCode(),
                "Stop engine key must avoid Cmd+M on macOS and keep Ctrl+M elsewhere");

        assertTrue(!MacOsIntegration.DesktopSupport.NONE.nativeAbout()
                        && !MacOsIntegration.DesktopSupport.NONE.nativeQuit(),
                "DesktopSupport.NONE must disable both native menu flags");

        String origScreenMenu = System.getProperty(propScreenMenu);
        String origAppName = System.getProperty(propAppName);
        String origAppearance = System.getProperty(propAppearance);
        try {
            System.clearProperty(propScreenMenu);
            System.clearProperty(propAppName);
            System.clearProperty(propAppearance);

            MacOsIntegration.configureEarlyProperties();
            if (SystemInfo.isMacOS) {
                assertEquals("true", System.getProperty(propScreenMenu),
                        "configureEarlyProperties must enable screen menu bar on macOS");
                assertEquals("JFXChess", System.getProperty(propAppName),
                        "configureEarlyProperties must set app name on macOS");
                assertEquals("system", System.getProperty(propAppearance),
                        "configureEarlyProperties must set system appearance on macOS");
                assertTrue(MacOsIntegration.isScreenMenuBarActive(),
                        "isScreenMenuBarActive must be true when enabled on macOS");
            } else {
                assertEquals(null, System.getProperty(propScreenMenu),
                        "configureEarlyProperties must be a no-op off macOS");
                assertTrue(!MacOsIntegration.isScreenMenuBarActive(),
                        "isScreenMenuBarActive must be false off macOS");
            }
        } finally {
            restoreSystemProp(propScreenMenu, origScreenMenu);
            restoreSystemProp(propAppName, origAppName);
            restoreSystemProp(propAppearance, origAppearance);
        }

        if (GraphicsEnvironment.isHeadless()) {
            return;
        }

        Model_JFXChess model = new Model_JFXChess();
        Workspace ws = new Workspace();
        model.setWorkspace(ws);
        model.openGameInNewSession(model.getGame());
        try {
            SwingUtilities.invokeAndWait(() -> {
                View_MainFrame frame = new View_MainFrame(model);
                try {
                    JMenuBar menuBar = frame.getJMenuBar();
                    assertTrue(menuBar != null, "View_MainFrame must have a JMenuBar");

                    boolean expectNativeQuit = SystemInfo.isMacOS
                            && Desktop.isDesktopSupported()
                            && Desktop.getDesktop().isSupported(Desktop.Action.APP_QUIT_HANDLER);
                    boolean expectNativeAbout = SystemInfo.isMacOS
                            && Desktop.isDesktopSupported()
                            && Desktop.getDesktop().isSupported(Desktop.Action.APP_ABOUT);

                    assertEquals(!expectNativeQuit, hasMenuItem(menuBar, "Game", "Quit"),
                            "Game -> Quit must be hidden only when native Quit handler is active");
                    assertEquals(!expectNativeAbout, hasMenuItem(menuBar, "Help", "About"),
                            "Help -> About must be hidden only when native About handler is active");
                    assertTrue(hasMenuItem(menuBar, "Help", "JFXChess Homepage"),
                            "Help -> JFXChess Homepage must remain visible on all platforms");
                    assertEquals(
                            javax.swing.KeyStroke.getKeyStroke(expectedStopKey, expectedMask),
                            frame.turnEngineOffKey,
                            "Stop Engine accelerator must use platform key code and modifier mask");
                } finally {
                    frame.dispose();
                }
            });
        } catch (AssertionError ae) {
            throw ae;
        } catch (Exception ex) {
            throw new AssertionError("macOsIntegrationTest failed", ex);
        } finally {
            ws.closeAllSessions();
        }
    }

    private static void restoreSystemProp(String key, String value) {
        if (value == null) {
            System.clearProperty(key);
        } else {
            System.setProperty(key, value);
        }
    }

    private static boolean hasMenuItem(JMenuBar menuBar, String menuText, String itemText) {
        for (int i = 0; i < menuBar.getMenuCount(); i++) {
            JMenu menu = menuBar.getMenu(i);
            if (menu == null || !menuText.equals(menu.getText())) {
                continue;
            }
            for (int j = 0; j < menu.getItemCount(); j++) {
                JMenuItem item = menu.getItem(j);
                if (item != null && itemText.equals(item.getText())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static final int BOOK_TIER_MAX_ELO = 2200;

    private static Engine eloEngine(int elo, boolean limit) {
        Engine eng = new Engine();
        EngineOption limitOpt = new EngineOption();
        limitOpt.parseUciOptionString("option name UCI_LimitStrength type check default false");
        limitOpt.checkStatusValue = limit;
        eng.addEngineOption(limitOpt);
        EngineOption eloOpt = new EngineOption();
        eloOpt.parseUciOptionString("option name UCI_Elo type spin default 1350 min 1320 max 3190");
        eloOpt.spinValue = elo;
        eng.addEngineOption(eloOpt);
        return eng;
    }

    private static int invokeBookPlies(java.lang.reflect.Method m, Engine eng) {
        try {
            return (Integer) m.invoke(null, eng);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("bookMaxPliesForEngine invocation failed", e);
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
