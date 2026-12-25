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

import org.asdfjkl.jfxchess.gui.I18n;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import org.asdfjkl.jfxchess.gui.ChessCreateBookWorker;
import org.asdfjkl.jfxchess.gui.ChessReplaceGameWorker;
import org.asdfjkl.jfxchess.gui.ChessSaveGameWorker;
import org.asdfjkl.jfxchess.gui.ChessScanWorker;
import org.asdfjkl.jfxchess.gui.ChessSearchWorker;
import org.asdfjkl.jfxchess.gui.Controller_Pgn;
import org.asdfjkl.jfxchess.gui.Controller_Report;
import org.asdfjkl.jfxchess.gui.DialogProgress;
import org.asdfjkl.jfxchess.gui.DialogSelectPlayer;
import org.asdfjkl.jfxchess.gui.Frame_PlayerReport;
import org.asdfjkl.jfxchess.gui.HighDPIHelper;
import org.asdfjkl.jfxchess.gui.Model_JFXChess;
import org.asdfjkl.jfxchess.gui.PlayerDirectoryWorker;
import org.asdfjkl.jfxchess.gui.PlayerReportWorker;
import org.asdfjkl.jfxchess.gui.ReportDocxExporter;
import org.asdfjkl.jfxchess.gui.ReportPdfExporter;
import org.asdfjkl.jfxchess.gui.View_Database;
import org.asdfjkl.jfxchess.gui.View_PlayerReport;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.LookAndFeel;
import javax.swing.Scrollable;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.WindowConstants;
import javax.swing.plaf.UIResource;
import javax.xml.parsers.DocumentBuilderFactory;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

// End-to-end automated regression tests for Player Report stats, ECO, books, 4 DB formats, JSON, DOCX, PDF, and UI.
public final class TestPlayerReport {

    private static final int HOMONYM_WHITE_ID = 10;
    private static final int HOMONYM_BLACK_ID = 20;
    private static final int HOMONYM_WHITE_ELO = 2100;
    private static final int HOMONYM_BLACK_ELO = 2350;
    private static final int HOMONYM_BOOK_PLIES = 40;
    private static final int HOMONYM_REF_YEAR = 2026;
    private static final String HOMONYM_NAME = "Smith, John";

    private static final int SN5_LENGTH_SHIFT = 3;
    private static final int SN5_TYPE_MASK = 0x07;
    private static final int SN5_VARINT_STEP = 7;
    private static final int SN5_VARINT_MASK = 0x7F;
    private static final int SN5_VARINT_CONT = 0x80;

    private static final int DIALOG_POLL_MS = 15;
    private static final long DIALOG_TIMEOUT_MS = 5000L;
    private static final String CLOSE_DIALOG_TITLE = I18n.tr("report.unsaved.title");
    private static final String CLOSE_DIALOG_MSG = I18n.tr("report.close.save.prompt");
    private static final String EXIT_DIALOG_TITLE = "Unsaved Player Reports";

    private static final int REPORT_WIDE_W = 1400;
    private static final int REPORT_MID_W = 760;
    private static final int REPORT_NARROW_W = 420;
    private static final int REPORT_TEST_H = 700;
    private static final int REPORT_MAX_W = 960;
    private static final int REPORT_MIN_W = 600;
    private static final long DEBOUNCE_WAIT_MS = 220L;
    private static final String UI_DISABLED_FG_KEY = "Label.disabledForeground";
    private static final String UI_LABEL_FG_KEY = "Label.foreground";

    private static final String OOXML_WORD_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    private static final String OOXML_DCTERMS_NS = "http://purl.org/dc/terms/";
    private static final String PDF_EMPTY_OPENINGS_TEXT = "No opening data recorded.";
    private static final String CJK_CHINESE_SAMPLE = "\u4E01\u7ACB\u4EBA";
    private static final String CJK_JAPANESE_SAMPLE = "\u7FBD\u751F\u5584\u6CBB";
    private static final String KOREAN_SAMPLE = "\uC2E0\uC9C4\uC11C";
    private static final String ARABIC_SAMPLE = "\u0623\u0645\u064A\u0646";
    private static final String VALID_SURROGATE_PAIR = "\uD83D\uDE00";

    private static final String CANCELLING_LABEL = "Cancelling...";
    private static final int POLL_TEST_GAME_COUNT = 600;
    private static final int MIN_CANCEL_POLLS = 2;
    private static final long WORKER_WAIT_SEC = 5L;
    private static final int HANG_GUARD_MS = 1500;

    private enum CancelTrigger {
        BUTTON,
        WINDOW_CLOSE
    }

    private enum PromptReply {
        YES,
        NO,
        CANCEL,
        CLOSED
    }

    private enum SaveOutcome {
        SUCCEED,
        FAIL,
        SUCCEED_ONCE
    }

    private enum CreatedPropMode {
        OMITTED,
        PRESENT
    }

    private TestPlayerReport() {
    }

    public static void runAll() {
        statsAndMathTest();
        ecoAndBooksTest();
        allFourFormatsConsistencyTest();
        homonymousIdPrecedenceTest();
        jsonRoundTripAndDbDeletionTest();
        jsonCodecHardeningTest();
        simpleJsonApiTest();
        docxAndPdfExportTest();
        exportEdgeCasesTest();
        guiContextMenuAndViewTest();
        unsavedReportCloseGuardTest();
        reportScrollAndThemeTest();
        selectPlayerDebounceTest();
        dialogProgressCancelTest();
    }

    public static void statsAndMathTest() {
        System.out.println("Testing PlayerReport stats, FIDE Rp, buckets, recent form, and alias merge...");
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess_pr_stats_");
            Path pgnPath = tempDir.resolve("stats.pgn");

            String pgn = ""
                    + "[Event \"Cup A\"]\n[Site \"Berlin\"]\n[Date \"2021.03.10\"]\n[Round \"1\"]\n"
                    + "[White \"Alpha, Test\"]\n[Black \"OppOne, A\"]\n[Result \"1-0\"]\n"
                    + "[WhiteElo \"2100\"]\n[BlackElo \"1950\"]\n[WhiteTitle \"FM\"]\n[WhiteFideId \"1234567\"]\n"
                    + "[WhiteCountry \"GER\"]\n\n"
                    + "1. e4 e5 2. Nf3 Nc6 3. Bc4 Bc5 1-0\n\n"

                    + "[Event \"Cup A\"]\n[Site \"Berlin\"]\n[Date \"2022.06.15\"]\n[Round \"2\"]\n"
                    + "[White \"OppTwo, B\"]\n[Black \"Alpha, Test\"]\n[Result \"1/2-1/2\"]\n"
                    + "[WhiteElo \"2250\"]\n[BlackElo \"2150\"]\n[BlackTitle \"IM\"]\n[BlackFideId \"1234567\"]\n"
                    + "[BlackCountry \"GER\"]\n\n"
                    + "1. d4 d5 2. c4 e6 3. Nc3 Nf6 1/2-1/2\n\n"

                    // Alias spelling variant ("Test Alpha") + unfinished game (*)
                    + "[Event \"Open B\"]\n[Site \"Munich\"]\n[Date \"2025.09.20\"]\n[Round \"1\"]\n"
                    + "[White \"Test Alpha\"]\n[Black \"OppOne, A\"]\n[Result \"0-1\"]\n"
                    + "[WhiteElo \"2280\"]\n[BlackElo \"2420\"]\n\n"
                    + "1. d4 Nf6 2. c4 e6 3. Nc3 d5 0-1\n\n"

                    + "[Event \"Open B\"]\n[Site \"Munich\"]\n[Date \"2025.09.21\"]\n[Round \"2\"]\n"
                    + "[White \"Unrated, Player\"]\n[Black \"Alpha, Test\"]\n[Result \"*\"]\n"
                    + "[BlackElo \"2270\"]\n\n"
                    + "1. e4 c5 *\n\n";

            Files.writeString(pgnPath, pgn, StandardCharsets.UTF_8);

            PgnChessDatabase db = new PgnChessDatabase(pgnPath.toString());
            try {
                db.scanGames();
                PlayerDirectory dir = db.scanPlayers(null);
                assertTrue(dir.filter("alpha").size() == 2, "Expected 2 alias entries for 'alpha'");

                // Merge both aliases into one report
                List<PlayerSummary> aliases = dir.filter("alpha");
                PlayerReport report = PlayerReportBuilder.build(
                        db, aliases, 40, 2026, null);

                assertEquals(4, report.getTotalGames(), "Total games across merged aliases");
                assertEquals(3, report.getDecidedGames(), "Decided games excludes '*'");
                assertEquals(1, report.getUnfinishedGames(), "Unfinished game count");
                assertEquals(1, report.getWins(), "Wins");
                assertEquals(1, report.getDraws(), "Draws");
                assertEquals(1, report.getLosses(), "Losses");
                assertTrue(Math.abs(report.getScorePct() - 50.0) < 0.01, "Score % should be 50.0");

                assertEquals(2100, report.getFirstElo(), "First Elo");
                assertEquals(2280, report.getPeakElo(), "Peak Elo");
                assertEquals(2025, report.getPeakEloYear(), "Peak Elo year");
                assertEquals(2270, report.getLatestElo(), "Latest Elo (2025.09.21)");
                assertEquals(2207, report.getAvgOppElo(), "Avg opponent Elo (1950+2250+2420)/3");
                assertEquals(2207, report.getPerfRating(), "50% score -> Rp equals AvgOppElo");
                assertEquals(PlayerReport.PerfBound.EXACT, report.getPerfBound(), "Exact perf bound");

                assertEquals("IM", report.getTitle(), "Latest title IM");
                assertEquals("1234567", report.getFideId(), "FIDE ID");
                assertEquals("GER", report.getCountry(), "Country");
                assertEquals(PlayerReport.ActivityStatus.ACTIVE, report.getActivityStatus(), "Active in 2026");

                // Inactive check with referenceYear 2029
                PlayerReport inactive = PlayerReportBuilder.build(db, aliases, 40, 2029, null);
                assertEquals(PlayerReport.ActivityStatus.INACTIVE, inactive.getActivityStatus(),
                        "Inactive when last game > 2 years ago");

                // FIDE extreme performance checks (100% and 0%)
                assertEquals(PlayerReport.PerfBound.UPPER_PLUS_800,
                        PlayerReportBuilder.computePerfBound(3.0, 3), "100% bound");
                assertEquals(2800, PlayerReportBuilder.computeFidePerf(3.0, 3, 2000.0), "100% +800");
                assertEquals(PlayerReport.PerfBound.LOWER_MINUS_800,
                        PlayerReportBuilder.computePerfBound(0.0, 3), "0% bound");
                assertEquals(1200, PlayerReportBuilder.computeFidePerf(0.0, 3, 2000.0), "0% -800");

                // Rating buckets trimmed to 1800-1999 .. 2400-2599 plus Unrated
                List<PlayerReport.RatingBucket> buckets = report.getRatingBuckets();
                assertEquals("1800-1999", buckets.get(0).getLabel(), "First non-empty bucket");
                assertEquals("Unrated", buckets.get(buckets.size() - 1).getLabel(), "Trailing Unrated");

                // Recent form chronological order: 2021 (WIN), 2022 (DRAW), 2025 (LOSS)
                assertEquals(3, report.getRecentGames().size(), "Recent decided games count");
                assertEquals(PlayerReport.GameOutcome.WIN, report.getRecentGames().get(0).getOutcome(), "Oldest recent");
                assertEquals(PlayerReport.GameOutcome.LOSS, report.getRecentGames().get(2).getOutcome(), "Latest recent");

                // Top opponent OppOne, A played twice
                assertEquals("OppOne, A", report.getTopOpponents().get(0).getName(), "Top opponent");
                assertEquals(2, report.getTopOpponents().get(0).getGames(), "Top opponent games");
            } finally {
                db.close();
            }
            System.out.println("  statsAndMathTest PASSED.");
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            deleteDir(tempDir);
        }
    }

    public static void ecoAndBooksTest() {
        System.out.println("Testing ECO Zobrist transposition matching & White/Black opening books...");
        Path tempDir = null;
        try {
            EcoClassifier eco = EcoClassifier.getInstance();
            assertTrue(eco.lineCount() > 3000, "EcoClassifier should load > 3000 openings, got " + eco.lineCount());

            tempDir = Files.createTempDirectory("jfxchess_pr_eco_");
            Path pgnPath = tempDir.resolve("eco_books.pgn");

            // Notice: NO ECO headers at all; two QGD move orders transpose to identical Zobrist!
            String pgn = ""
                    + "[Event \"T1\"]\n[Date \"2025.01.01\"]\n[White \"Hero, One\"]\n[Black \"Villain, A\"]\n"
                    + "[Result \"1-0\"]\n[WhiteElo \"2400\"]\n[BlackElo \"2350\"]\n\n"
                    + "1. d4 d5 2. c4 e6 3. Nc3 Nf6 1-0\n\n"

                    + "[Event \"T1\"]\n[Date \"2025.01.02\"]\n[White \"Hero, One\"]\n[Black \"Villain, B\"]\n"
                    + "[Result \"1/2-1/2\"]\n[WhiteElo \"2410\"]\n[BlackElo \"2390\"]\n\n"
                    + "1. d4 Nf6 2. c4 e6 3. Nc3 d5 1/2-1/2\n\n"

                    + "[Event \"T1\"]\n[Date \"2025.01.03\"]\n[White \"Villain, A\"]\n[Black \"Hero, One\"]\n"
                    + "[Result \"0-1\"]\n[WhiteElo \"2360\"]\n[BlackElo \"2420\"]\n\n"
                    + "1. e4 c5 2. Nf3 d6 3. d4 cxd4 4. Nxd4 Nf6 5. Nc3 a6 0-1\n\n";

            Files.writeString(pgnPath, pgn, StandardCharsets.UTF_8);

            PgnChessDatabase db = new PgnChessDatabase(pgnPath.toString());
            try {
                db.scanGames();
                PlayerSummary hero = PlayerSummary.forTarget(PlayerSummary.NO_PLAYER_ID, "Hero, One");
                PlayerReport report = PlayerReportBuilder.build(db, List.of(hero), 40, 2026, null);

                List<PlayerReport.OpeningStat> whiteFam = report.getOpenings(
                        PlayerSide.WHITE, PlayerReport.OpeningGrouping.FAMILY);
                assertEquals(1, whiteFam.size(), "Both QGD transpositions merge into 1 family");
                assertEquals(2, whiteFam.get(0).getGames(), "2 transposed QGD games");
                String qgdFamily = whiteFam.get(0).getFamily();
                assertTrue(qgdFamily.contains("Queen's Gambit")
                                || qgdFamily.contains("Gambito de dama"),
                        "Expected Queen's Gambit / Gambito de dama family, got " + qgdFamily);

                List<PlayerReport.OpeningStat> blackVar = report.getOpenings(
                        PlayerSide.BLACK, PlayerReport.OpeningGrouping.VARIATION);
                assertEquals(1, blackVar.size(), "1 Sicilian Najdorf game");
                assertTrue(blackVar.get(0).getName().contains("Najdorf"),
                        "Expected Najdorf variation, got " + blackVar.get(0).getName());

                // First-move breakdown
                assertEquals("d4", report.getWhiteFirstMoves().get(0).getSan(), "White 1st move d4");
                assertEquals(2, report.getWhiteFirstMoves().get(0).getGames(), "2 d4 games");
                assertEquals("c5", report.getBlackVsE4().get(0).getSan(), "Black reply c5 vs e4");

                // Write White & Black books to .bin and verify via PolyglotExt
                Path whiteBin = tempDir.resolve("hero_white.bin");
                Path blackBin = tempDir.resolve("hero_black.bin");
                PolyglotExtBuilder.writeEmbeddedBook(report.getWhiteBook(), whiteBin, null);
                PolyglotExtBuilder.writeEmbeddedBook(report.getBlackBook(), blackBin, null);

                PolyglotExt wBook = new PolyglotExt();
                wBook.loadBook(whiteBin.toFile());
                Board start = new Board(true);
                List<PolyglotExtEntry> startMovesW = wBook.findEntries(start);
                assertEquals(1, startMovesW.size(), "White book root has only 1.d4");
                assertEquals("d2d4", startMovesW.get(0).getMove(), "White book root move d2d4");
                assertEquals(2L, startMovesW.get(0).getPosCount(), "1.d4 played twice");

                // Opponent replies after 1.d4 MUST also be in White book (d5 and Nf6)!
                Board afterD4 = start.makeCopy();
                afterD4.apply(new Move("d2d4"));
                List<PolyglotExtEntry> oppReplies = wBook.findEntries(afterD4);
                assertEquals(2, oppReplies.size(), "White book includes both opponent replies 1...d5 and 1...Nf6");

                // Black book includes White's 1.e4 AND Hero's 1...c5 reply!
                PolyglotExt bBook = new PolyglotExt();
                bBook.loadBook(blackBin.toFile());
                List<PolyglotExtEntry> startMovesB = bBook.findEntries(start);
                assertEquals(1, startMovesB.size(), "Black book root has opponent's 1.e4");
                assertEquals("e2e4", startMovesB.get(0).getMove(), "Opponent played e2e4");
                Board afterE4 = start.makeCopy();
                afterE4.apply(new Move("e2e4"));
                List<PolyglotExtEntry> heroReplies = bBook.findEntries(afterE4);
                assertEquals(1, heroReplies.size(), "Black book has Hero's reply 1...c5");
                assertEquals("c7c5", heroReplies.get(0).getMove(), "Hero replied c7c5");
            } finally {
                db.close();
            }
            System.out.println("  ecoAndBooksTest PASSED.");
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            deleteDir(tempDir);
        }
    }

    public static void allFourFormatsConsistencyTest() {
        System.out.println("Testing identical PlayerReport across PGN, SI5, CBH, and 2CBH...");
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess_pr_formats_");
            PgnReader reader = new PgnReader();
            List<Game> games = List.of(
                    reader.readGame("[Event \"E1\"]\n[Site \"Vienna\"]\n[Date \"2024.04.10\"]\n[Round \"1\"]\n"
                            + "[White \"Keller, Max\"]\n[Black \"Bauer, Leo\"]\n[Result \"1-0\"]\n"
                            + "[WhiteElo \"2310\"]\n[BlackElo \"2240\"]\n\n1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 1-0\n"),
                    reader.readGame("[Event \"E1\"]\n[Site \"Vienna\"]\n[Date \"2024.04.11\"]\n[Round \"2\"]\n"
                            + "[White \"Bauer, Leo\"]\n[Black \"Keller, Max\"]\n[Result \"1/2-1/2\"]\n"
                            + "[WhiteElo \"2240\"]\n[BlackElo \"2315\"]\n\n1. d4 d5 2. c4 c6 1/2-1/2\n"),
                    reader.readGame("[Event \"E2\"]\n[Site \"Prague\"]\n[Date \"2025.02.05\"]\n[Round \"1\"]\n"
                            + "[White \"Novak, Jan\"]\n[Black \"Keller, Max\"]\n[Result \"0-1\"]\n"
                            + "[WhiteElo \"2190\"]\n[BlackElo \"2330\"]\n\n1. e4 c5 2. Nf3 d6 3. d4 cxd4 0-1\n")
            );

            Path[] dbPaths = {
                    tempDir.resolve("test.pgn"),
                    tempDir.resolve("test.si5"),
                    tempDir.resolve("test.cbh"),
                    tempDir.resolve("test.2cbh")
            };

            PlayerReport baseline = null;
            for (Path dbPath : dbPaths) {
                ChessDatabase created = ChessDatabase.createDatabase(dbPath.toString());
                try {
                    for (Game g : games) {
                        created.appendGame(g);
                    }
                } finally {
                    created.close();
                }

                ChessDatabase reopened = ChessDatabase.openDatabase(dbPath.toString());
                try {
                    reopened.scanGames();
                    PlayerDirectory dir = reopened.scanPlayers(null);
                    List<PlayerSummary> hits = dir.filter("keller max");
                    assertEquals(1, hits.size(), "Expected 1 Keller entry in " + dbPath.getFileName());
                    assertEquals(3, hits.get(0).getGameCount(), "3 games in directory for " + dbPath.getFileName());

                    // Verify right-click playerFromGame helper too
                    PlayerSummary fromRow = reopened.playerFromGame(reopened.getIndex().get(0), PlayerSide.WHITE);
                    assertTrue(fromRow != null && "Keller, Max".equals(fromRow.getName()),
                            "playerFromGame WHITE should resolve Keller, Max in " + dbPath.getFileName());

                    PlayerReport r = PlayerReportBuilder.build(reopened, List.of(fromRow), 40, 2026, null);
                    assertEquals(3, r.getTotalGames(), "Total games in " + dbPath.getFileName());
                    assertEquals(2, r.getWins(), "Wins in " + dbPath.getFileName());
                    assertEquals(1, r.getDraws(), "Draws in " + dbPath.getFileName());
                    assertEquals(2330, r.getPeakElo(), "Peak Elo in " + dbPath.getFileName());
                    assertEquals(2330, r.getLatestElo(), "Latest Elo in " + dbPath.getFileName());

                    if (baseline == null) {
                        baseline = r;
                    } else {
                        assertEquals(baseline.getPerfRating(), r.getPerfRating(),
                                "Perf rating parity for " + dbPath.getFileName());
                        assertEquals(baseline.getWhiteBook().getEntries().size(),
                                r.getWhiteBook().getEntries().size(),
                                "White book entry count parity for " + dbPath.getFileName());
                        assertEquals(baseline.getBlackBook().getEntries().size(),
                                r.getBlackBook().getEntries().size(),
                                "Black book entry count parity for " + dbPath.getFileName());
                        assertEquals(baseline.getEloHistory().size(), r.getEloHistory().size(),
                                "Elo history points parity for " + dbPath.getFileName());
                    }
                } finally {
                    reopened.close();
                }
            }
            System.out.println("  allFourFormatsConsistencyTest PASSED.");
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            deleteDir(tempDir);
        }
    }

    public static void jsonRoundTripAndDbDeletionTest() {
        System.out.println("Testing JSON round-trip, high-bit Zobrist fidelity, and DB-deleted book export...");
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess_pr_json_");
            Path pgnPath = tempDir.resolve("ephemeral.pgn");
            String pgn = "[Event \"Nordic Open\"]\n[Date \"2024.08.01\"]\n"
                    + "[White \"Carlsen, Magnus \u00D8en\"]\n[Black \"\u0160ari\u0107, Ivan\"]\n"
                    + "[Result \"1-0\"]\n[WhiteElo \"2830\"]\n[BlackElo \"2660\"]\n"
                    + "[WhiteTitle \"GM\"]\n[WhiteFideId \"1503014\"]\n[WhiteCountry \"NOR\"]\n\n"
                    + "1. e4 e5 2. Nf3 Nc6 3. Bc4 Bc5 4. O-O Nf6 1-0\n\n";
            Files.writeString(pgnPath, pgn, StandardCharsets.UTF_8);

            PlayerReport original;
            PgnChessDatabase db = new PgnChessDatabase(pgnPath.toString());
            try {
                db.scanGames();
                PlayerSummary target = db.playerFromGame(db.getIndex().get(0), PlayerSide.WHITE);
                original = PlayerReportBuilder.build(db, List.of(target), 40, 2026, null);
            } finally {
                db.close();
            }

            // Export reference book BEFORE deleting source DB
            Path origBin = tempDir.resolve("orig_white.bin");
            PolyglotExtBuilder.writeEmbeddedBook(original.getWhiteBook(), origBin, null);

            // Save JSON and DELETE source DB completely!
            Path jsonPath = tempDir.resolve("report.jpr.json");
            PlayerReportJsonCodec.writeFile(original, jsonPath);
            Files.delete(pgnPath);
            assertTrue(!Files.exists(pgnPath), "Source database must be deleted");

            // Reload from JSON and verify complete fidelity + independent .bin export
            PlayerReport reloaded = PlayerReportJsonCodec.readFile(jsonPath);
            assertEquals("Carlsen, Magnus \u00D8en", reloaded.getPlayerName(), "Unicode player name preserved");
            assertEquals("GM", reloaded.getTitle(), "Title preserved");
            assertEquals("NOR", reloaded.getCountry(), "Country preserved");
            assertEquals("1503014", reloaded.getFideId(), "FIDE ID preserved");
            assertEquals(original.getTotalGames(), reloaded.getTotalGames(), "Total games");
            assertEquals(original.getPeakElo(), reloaded.getPeakElo(), "Peak Elo");
            assertEquals(original.getWhiteBook().getEntries().size(),
                    reloaded.getWhiteBook().getEntries().size(), "Embedded book entries preserved");

            Path reloadedBin = tempDir.resolve("reloaded_white.bin");
            PolyglotExtBuilder.writeEmbeddedBook(reloaded.getWhiteBook(), reloadedBin, null);
            assertTrue(Arrays.equals(Files.readAllBytes(origBin), Files.readAllBytes(reloadedBin)),
                    "Exported .bin from reloaded JSON must be byte-identical after DB deletion");

            // Explicitly test unsigned high-bit Zobrist (> 2^53) hex round-trip
            long highBitKey = 0xFEDCBA9876543210L;
            String hex = EmbeddedOpeningBook.toZobristHex(highBitKey);
            assertEquals("fedcba9876543210", hex, "16-char unsigned hex");
            assertEquals(highBitKey, EmbeddedOpeningBook.parseZobristHex(hex), "Exact 64-bit unsigned parse");

            System.out.println("  jsonRoundTripAndDbDeletionTest PASSED.");
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            deleteDir(tempDir);
        }
    }

    public static void jsonCodecHardeningTest() {
        System.out.println("Testing JSON codec hardening (escapes, control chars, Zobrist, null UCI, NaN/Inf)...");
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess_pr_hardening_");
            Path pgnPath = tempDir.resolve("base.pgn");
            Files.writeString(pgnPath,
                    "[Event \"T\"]\n[Date \"2025.01.01\"]\n[White \"Alpha, Test\"]\n[Black \"Beta, Test\"]\n"
                            + "[Result \"1-0\"]\n[WhiteElo \"2200\"]\n[BlackElo \"2100\"]\n\n1. e4 e5 1-0\n",
                    StandardCharsets.UTF_8);

            PlayerReport base;
            PgnChessDatabase db = new PgnChessDatabase(pgnPath.toString());
            try {
                db.scanGames();
                PlayerSummary target = db.playerFromGame(db.getIndex().get(0), PlayerSide.WHITE);
                base = PlayerReportBuilder.build(db, List.of(target), 40, 2026, null);
            } finally {
                db.close();
            }

            String validJson = PlayerReportJsonCodec.toJson(base);

            // 1. Signed unicode escape (+041) and non-hex (ZZZZ) must throw IOException (not NFE)
            assertJsonFailsIo(validJson.replace("\"Alpha, Test\"", "\"Alpha\\u+041\""), "signed unicode escape");
            assertJsonFailsIo(validJson.replace("\"Alpha, Test\"", "\"Alpha\\uZZZZ\""), "bad unicode escape");

            // 2. Unescaped control character (< 0x20) inside JSON string must throw IOException
            assertJsonFailsIo(validJson.replace("\"Alpha, Test\"", "\"Alpha\nTest\""), "unescaped newline");

            // 3. Bad Zobrist hex in embedded book must throw IOException (never unchecked NFE)
            EmbeddedOpeningBook.Entry firstEntry = base.getWhiteBook().getEntries().get(0);
            String realHex = EmbeddedOpeningBook.toZobristHex(firstEntry.getZobrist());
            assertJsonFailsIo(validJson.replace("\"" + realHex + "\"", "\"not_valid_hex!\""), "bad Zobrist hex");
            assertJsonFailsIo(validJson.replace("\"" + realHex + "\"", "null"), "null Zobrist hex");

            // 4. Null UCI in embedded book tuple must fall back to "" (decoded from polyMove), never "null"
            String realUci = firstEntry.getUci();
            String nullUciJson = validJson.replace("\"" + realHex + "\",\"" + realUci + "\"",
                    "\"" + realHex + "\",null");
            PlayerReport reloadedNullUci = PlayerReportJsonCodec.fromJson(nullUciJson);
            String parsedUci = reloadedNullUci.getWhiteBook().getEntries().get(0).getUci();
            assertTrue(!"null".equals(parsedUci), "Null UCI must not become literal \"null\"");
            assertEquals(realUci, parsedUci, "Null UCI should fall back to decoded polyMove UCI");

            // 5. NaN / +Infinity / -Infinity doubles must serialize safely as valid JSON (0.0)
            PlayerReport nonFinite = new PlayerReport(
                    base.getGeneratedAt(),
                    base.getSourceDbName(),
                    base.getSourceDbFormat(),
                    base.getBookMaxPlies(),
                    base.getPlayerName(),
                    base.getAliases(),
                    base.getTitle(),
                    base.getCountry(),
                    base.getFideId(),
                    base.getActivityStatus(),
                    base.getLastGameYear(),
                    base.getTotalGames(),
                    base.getDecidedGames(),
                    base.getUnfinishedGames(),
                    base.getWins(),
                    base.getDraws(),
                    base.getLosses(),
                    base.getFirstElo(),
                    base.getFirstEloYear(),
                    base.getLatestElo(),
                    base.getLatestEloYear(),
                    base.getPeakElo(),
                    base.getPeakEloYear(),
                    base.getFirstGameDate(),
                    base.getLastGameDate(),
                    base.getAvgOppElo(),
                    base.getRatedOppGames(),
                    base.getPerfRating(),
                    base.getPerfBound(),
                    base.getWhiteStats(),
                    base.getBlackStats(),
                    base.getRatingBuckets(),
                    base.getEloHistory(),
                    base.getRecentGames(),
                    base.getWhiteFirstMoves(),
                    base.getBlackVsE4(),
                    base.getBlackVsD4(),
                    base.getOpenings(PlayerSide.WHITE, PlayerReport.OpeningGrouping.FAMILY),
                    base.getOpenings(PlayerSide.WHITE, PlayerReport.OpeningGrouping.VARIATION),
                    base.getOpenings(PlayerSide.BLACK, PlayerReport.OpeningGrouping.FAMILY),
                    base.getOpenings(PlayerSide.BLACK, PlayerReport.OpeningGrouping.VARIATION),
                    new PlayerReport.StyleStats(
                            Double.NaN, 5, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 55.5),
                    base.getTopOpponents(),
                    base.getWhiteBook(),
                    base.getBlackBook()
            );
            String safeJson = PlayerReportJsonCodec.toJson(nonFinite);
            assertTrue(!safeJson.contains("NaN"), "JSON must not contain NaN");
            assertTrue(!safeJson.contains("Infinity"), "JSON must not contain Infinity");
            PlayerReport reloadedFinite = PlayerReportJsonCodec.fromJson(safeJson);
            assertEquals(0.0, reloadedFinite.getStyleStats().getAvgMoves(), "NaN falls back to 0.0");
            assertEquals(0.0, reloadedFinite.getStyleStats().getDrawPct(), "+Inf falls back to 0.0");
            assertEquals(0.0, reloadedFinite.getStyleStats().getWhiteDecisivePct(), "-Inf falls back to 0.0");
            assertEquals(55.5, reloadedFinite.getStyleStats().getBlackDecisivePct(), "Finite double preserved");

            System.out.println("  jsonCodecHardeningTest PASSED.");
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            deleteDir(tempDir);
        }
    }

    private static void assertJsonFailsIo(String json, String label) {
        try {
            PlayerReportJsonCodec.fromJson(json);
            throw new AssertionError("Expected IOException for " + label);
        } catch (IOException expected) {
            // Expected checked IOException
        }
    }

    public static void simpleJsonApiTest() {
        System.out.println("Testing SimpleJson parser, escape, formatDouble, writeAtomic, and opt* helpers...");
        Path tempDir = null;
        try {
            // 1. Parser strictness: escapes, control chars, non-finite/malformed numbers, root type
            assertSimpleJsonFails("\"\\u+041\"", "signed + unicode escape");
            assertSimpleJsonFails("\"\\u-001\"", "signed - unicode escape");
            assertSimpleJsonFails("\"\\uZZZZ\"", "non-hex unicode escape");
            assertSimpleJsonFails("\"\\u123\"", "truncated unicode escape");
            assertSimpleJsonFails("\"line1\nline2\"", "unescaped LF");
            assertSimpleJsonFails("\"col1\tcol2\"", "unescaped TAB");
            assertSimpleJsonFails("\"zero\u0000byte\"", "unescaped NUL");
            assertSimpleJsonFails("1e309", "positive infinity overflow");
            assertSimpleJsonFails("-1e309", "negative infinity overflow");
            assertSimpleJsonFails("NaN", "bare NaN");
            assertSimpleJsonFails("Infinity", "bare Infinity");
            assertSimpleJsonFails("01", "leading zero");
            assertSimpleJsonFails("1.", "trailing decimal point");
            assertSimpleJsonFails("1e", "empty exponent");
            assertSimpleJsonFails("{\"a\":1} trailing", "trailing tokens");

            try {
                SimpleJson.parseObject("[1, 2]");
                throw new AssertionError("parseObject must reject JSON array root");
            } catch (IOException expected) {
                // Expected
            }

            // 2. Valid unicode escapes & escape() round-trip
            assertEquals("A\u00D8", SimpleJson.parseValue("\"\\u0041\\u00d8\""), "Valid 4-hex unicode escapes");
            String tricky = "quote\"slash\\ctrl\b\f\n\r\t\u0000\u001f\u0160ari\u0107";
            String escaped = SimpleJson.escape(tricky);
            assertEquals(tricky, SimpleJson.parseValue("\"" + escaped + "\""), "escape() RFC 8259 round-trip");
            assertEquals("", SimpleJson.escape(null), "escape(null) returns empty");

            // 3. formatDouble finite guard + Locale.ROOT independence
            Locale prevLocale = Locale.getDefault();
            try {
                Locale.setDefault(Locale.GERMANY);
                assertEquals("0.0", SimpleJson.formatDouble(Double.NaN), "NaN -> 0.0");
                assertEquals("0.0", SimpleJson.formatDouble(Double.POSITIVE_INFINITY), "+Inf -> 0.0");
                assertEquals("0.0", SimpleJson.formatDouble(Double.NEGATIVE_INFINITY), "-Inf -> 0.0");
                assertEquals("0.0", SimpleJson.formatDouble(-0.0), "-0.0 -> 0.0");
                assertEquals("0.65", SimpleJson.formatDouble(0.65), "Locale.ROOT decimal point");
            } finally {
                Locale.setDefault(prevLocale);
            }

            // 4. Null/type-safe opt* helpers
            Map<String, Object> obj = SimpleJson.parseObject(
                    "{\"s\":\"ok\",\"i\":42,\"d\":0.75,\"b\":true,\"n\":null,"
                            + "\"sub\":{\"k\":\"v\"},\"arr\":[1,\"x\"]}");
            assertEquals("ok", SimpleJson.optString(obj, "s", "def"), "optString valid");
            assertEquals("def", SimpleJson.optString(obj, "n", "def"), "optString null");
            assertEquals("def", SimpleJson.optString(obj, "i", "def"), "optString wrong type");
            assertEquals("def", SimpleJson.optString(null, "s", "def"), "optString null map");
            assertEquals(42, SimpleJson.optInt(obj, "i", -1), "optInt valid");
            assertEquals(-1, SimpleJson.optInt(obj, "s", -1), "optInt wrong type");
            assertEquals(0.75, SimpleJson.optDouble(obj, "d", -1.0), "optDouble valid");
            assertEquals(-1.0, SimpleJson.optDouble(obj, "s", -1.0), "optDouble wrong type");
            assertEquals(true, SimpleJson.optBool(obj, "b", false), "optBool valid");
            assertEquals(false, SimpleJson.optBool(obj, "s", false), "optBool wrong type");
            assertEquals("v", SimpleJson.optString(SimpleJson.optObject(obj, "sub"), "k", ""), "optObject valid");
            assertEquals(0, SimpleJson.optObject(obj, "s").size(), "optObject wrong type");
            assertEquals(2, SimpleJson.optList(obj, "arr").size(), "optList valid");
            assertEquals(0, SimpleJson.optList(obj, "s").size(), "optList wrong type");

            // 5. writeAtomic creates parent dirs, writes UTF-8, overwrites cleanly without temp debris
            tempDir = Files.createTempDirectory("jfxchess_simplejson_");
            Path nested = tempDir.resolve("nested/dir/config.json");
            SimpleJson.writeAtomic(nested, "{\"v\":1}");
            assertEquals("{\"v\":1}", Files.readString(nested, StandardCharsets.UTF_8), "writeAtomic initial write");
            SimpleJson.writeAtomic(nested, "{\"v\":2,\"u\":\"\u00D8\"}");
            assertEquals("{\"v\":2,\"u\":\"\u00D8\"}", Files.readString(nested, StandardCharsets.UTF_8),
                    "writeAtomic overwrite");
            long fileCount;
            try (var stream = Files.list(nested.getParent())) {
                fileCount = stream.count();
            }
            assertEquals(1L, fileCount, "writeAtomic must leave no temp files behind");

            System.out.println("  simpleJsonApiTest PASSED.");
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            deleteDir(tempDir);
        }
    }

    private static void assertSimpleJsonFails(String json, String label) {
        try {
            SimpleJson.parseValue(json);
            throw new AssertionError("Expected IOException from SimpleJson for " + label);
        } catch (IOException expected) {
            // Expected checked IOException
        }
    }

    public static void docxAndPdfExportTest() {
        System.out.println("Testing pure-JDK DOCX (XML well-formedness + PNG) and OpenPDF 3.x PDF export...");
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess_pr_export_");
            Path pgnPath = tempDir.resolve("export_src.pgn");
            String pgn = "[Event \"Cup & <Final>\"]\n[Date \"2023.05.10\"]\n"
                    + "[White \"\u0160ari\u0107, Ivan\"]\n[Black \"M\u00FCller, Hans\"]\n"
                    + "[Result \"1-0\"]\n[WhiteElo \"2650\"]\n[BlackElo \"2500\"]\n[WhiteTitle \"GM\"]\n\n"
                    + "1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 1-0\n\n"
                    + "[Event \"Cup 2\"]\n[Date \"2025.07.12\"]\n"
                    + "[White \"M\u00FCller, Hans\"]\n[Black \"\u0160ari\u0107, Ivan\"]\n"
                    + "[Result \"1/2-1/2\"]\n[WhiteElo \"2520\"]\n[BlackElo \"2680\"]\n\n"
                    + "1. d4 d5 2. c4 e6 1/2-1/2\n\n";
            Files.writeString(pgnPath, pgn, StandardCharsets.UTF_8);

            PlayerReport report;
            PgnChessDatabase db = new PgnChessDatabase(pgnPath.toString());
            try {
                db.scanGames();
                PlayerSummary target = db.playerFromGame(db.getIndex().get(0), PlayerSide.WHITE);
                report = PlayerReportBuilder.build(db, List.of(target), 40, 2026, null);
            } finally {
                db.close();
            }

            // 1. Export & validate DOCX
            Path docxPath = tempDir.resolve("saric_report.docx");
            ReportDocxExporter.export(report, docxPath);
            assertTrue(Files.exists(docxPath) && Files.size(docxPath) > 5000, "DOCX file created");

            Map<String, byte[]> zipEntries = new HashMap<>();
            try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(docxPath))) {
                ZipEntry ze;
                while ((ze = zis.getNextEntry()) != null) {
                    zipEntries.put(ze.getName(), zis.readAllBytes());
                }
            }
            String[] requiredParts = {
                    "[Content_Types].xml", "_rels/.rels", "docProps/core.xml",
                    "word/_rels/document.xml.rels", "word/styles.xml",
                    "word/document.xml", "word/media/elo_chart.png"
            };
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            for (String part : requiredParts) {
                byte[] data = zipEntries.get(part);
                assertTrue(data != null && data.length > 0, "Missing OOXML part: " + part);
                if (part.endsWith(".xml") || part.endsWith(".rels")) {
                    dbf.newDocumentBuilder().parse(new ByteArrayInputStream(data));
                }
            }
            byte[] png = zipEntries.get("word/media/elo_chart.png");
            assertTrue(png[0] == (byte) 0x89 && png[1] == 'P' && png[2] == 'N' && png[3] == 'G',
                    "Embedded DOCX chart must be a valid PNG");
            String docXml = new String(zipEntries.get("word/document.xml"), StandardCharsets.UTF_8);
            assertTrue(docXml.contains("\u0160ari\u0107, Ivan"), "DOCX contains Unicode player name");
            assertTrue(
                    docXml.contains("Ruy Lopez")
                    || docXml.contains("Apertura española")
                    || docXml.contains("Ruy López"),
                    "DOCX contains classified opening name"
            );

            // 2. Export & validate PDF via OpenPDF PdfReader
            Path pdfPath = tempDir.resolve("saric_report.pdf");
            ReportPdfExporter.export(report, pdfPath);
            byte[] pdfBytes = Files.readAllBytes(pdfPath);
            assertTrue(pdfBytes.length > 5000, "PDF file has content");
            assertEquals("%PDF-", new String(pdfBytes, 0, 5, StandardCharsets.US_ASCII), "PDF magic header");
            PdfReader reader = new PdfReader(pdfBytes);
            try {
                assertTrue(reader.getNumberOfPages() >= 1, "PDF has >= 1 page");
            } finally {
                reader.close();
            }

            System.out.println("  docxAndPdfExportTest PASSED.");
        } catch (Exception e) {
            throw new RuntimeException(e);
        } finally {
            deleteDir(tempDir);
        }
    }

    public static void exportEdgeCasesTest() {
        System.out.println("Testing PDF empty openings / FontSelector fallback & DOCX XML hardening...");
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess_pr_export_edge_");

            // 1. PDF with 0 Black games + CJK/Japanese/Korean/Arabic names (two exports test FontSelector cache)
            PlayerReport whiteOnly = buildSyntheticReport(
                    "2026-12-23T12:00:00Z",
                    "Ding " + CJK_CHINESE_SAMPLE + " / " + KOREAN_SAMPLE + " / " + ARABIC_SAMPLE,
                    List.of(new PlayerReport.OpeningStat(
                            "C65", "Ruy Lopez", "Ruy Lopez: Berlin Defense",
                            "1. e4 e5 2. Nf3 Nc6 3. Bb5 Nf6",
                            1, 1, 0, 0, 2700, 1, 3500, PlayerReport.PerfBound.UPPER_PLUS_800)),
                    List.of(),
                    List.of(new PlayerReport.OpponentStat("Habu " + CJK_JAPANESE_SAMPLE, 1, 1, 0, 0)));

            Path pdfPath1 = tempDir.resolve("white_only_1.pdf");
            Path pdfPath2 = tempDir.resolve("white_only_2.pdf");
            ReportPdfExporter.export(whiteOnly, pdfPath1);
            ReportPdfExporter.export(whiteOnly, pdfPath2);

            String pdfText1 = readAndValidatePdfText(pdfPath1);
            String pdfText2 = readAndValidatePdfText(pdfPath2);
            assertTrue(pdfText1.contains("Opening Repertoire as Black"),
                    "PDF must include Black openings heading");
            assertTrue(pdfText1.contains(PDF_EMPTY_OPENINGS_TEXT),
                    "PDF must render muted fallback paragraph when Black has 0 games");
            assertTrue(pdfText2.contains(PDF_EMPTY_OPENINGS_TEXT),
                    "Cached FontSelector must produce valid second PDF");

            verifyInstalledFallbackGlyphs(pdfText1);

            // 2. DOCX with "\n"-only cells, 0xFFFE/0xFFFF, unpaired surrogates, control chars, blank generatedAt
            String dirtyName = "Bad\uFFFF\uFFFE\uD800X\uDC00\u0000\u000B\u000C\u001FGood"
                    + VALID_SURROGATE_PAIR + "\uD83D";
            PlayerReport dirtyBlankDate = buildSyntheticReport(
                    "   ",
                    dirtyName,
                    List.of(new PlayerReport.OpeningStat(
                            "C65", "Ruy Lopez", "\n", "",
                            1, 1, 0, 0, 2400, 1, 3200, PlayerReport.PerfBound.UPPER_PLUS_800)),
                    List.of(),
                    List.of(new PlayerReport.OpponentStat("\n", 1, 1, 0, 0)));

            Path docxBlankPath = tempDir.resolve("edge_blank_date.docx");
            ReportDocxExporter.export(dirtyBlankDate, docxBlankPath);
            verifyHardenedDocx(docxBlankPath, CreatedPropMode.OMITTED);

            // Empty string generatedAt must also omit dcterms:created
            PlayerReport dirtyEmptyDate = buildSyntheticReport(
                    "",
                    dirtyName,
                    List.of(new PlayerReport.OpeningStat(
                            "C65", "Ruy Lopez", "\n", "",
                            1, 1, 0, 0, 2400, 1, 3200, PlayerReport.PerfBound.UPPER_PLUS_800)),
                    List.of(),
                    List.of(new PlayerReport.OpponentStat("\n", 1, 1, 0, 0)));
            Path docxEmptyPath = tempDir.resolve("edge_empty_date.docx");
            ReportDocxExporter.export(dirtyEmptyDate, docxEmptyPath);
            verifyHardenedDocx(docxEmptyPath, CreatedPropMode.OMITTED);

            // Non-blank generatedAt must still emit dcterms:created
            Path docxWithDatePath = tempDir.resolve("edge_with_date.docx");
            ReportDocxExporter.export(whiteOnly, docxWithDatePath);
            Map<String, byte[]> datedZip = readZipEntries(docxWithDatePath);
            Document coreWithDate = parseXml(datedZip.get("docProps/core.xml"));
            assertEquals(1, coreWithDate.getElementsByTagNameNS(OOXML_DCTERMS_NS, "created").getLength(),
                    "Non-blank generatedAt must retain dcterms:created");

            System.out.println("  exportEdgeCasesTest PASSED.");
        } catch (Exception e) {
            if (e instanceof RuntimeException re) {
                throw re;
            }
            throw new RuntimeException(e);
        } finally {
            deleteDir(tempDir);
        }
    }

    private static PlayerReport buildSyntheticReport(String generatedAt,
                                                     String playerName,
                                                     List<PlayerReport.OpeningStat> whiteOpenings,
                                                     List<PlayerReport.OpeningStat> blackOpenings,
                                                     List<PlayerReport.OpponentStat> opponents) {
        PlayerReport.ColorStats whiteStats = new PlayerReport.ColorStats(
                1, 1, 1, 0, 0, 2400, 1, 3200, PlayerReport.PerfBound.UPPER_PLUS_800);
        PlayerReport.ColorStats blackStats = new PlayerReport.ColorStats(
                0, 0, 0, 0, 0, 0, 0, 0, PlayerReport.PerfBound.NONE);
        EmbeddedOpeningBook emptyBook = new EmbeddedOpeningBook(40, List.of());
        EmbeddedOpeningBook emptyBlackBook = new EmbeddedOpeningBook(40, List.of());

        return new PlayerReport(
                generatedAt,
                "edge.pgn",
                "PGN",
                40,
                playerName,
                List.of(playerName),
                "GM",
                "INT",
                "100001",
                PlayerReport.ActivityStatus.ACTIVE,
                2026,
                1, 1, 0, 1, 0, 0,
                2750, 2026, 2750, 2026, 2750, 2026,
                "2026.01.01", "2026.01.01",
                2400, 1, 3200, PlayerReport.PerfBound.UPPER_PLUS_800,
                whiteStats, blackStats,
                List.of(),
                List.of(),
                List.of(),
                List.of(new PlayerReport.MoveShare("e4", 1)),
                List.of(),
                List.of(),
                whiteOpenings,
                whiteOpenings,
                blackOpenings,
                blackOpenings,
                new PlayerReport.StyleStats(25.0, 1, 0.0, 100.0, 0.0),
                opponents,
                emptyBook,
                emptyBlackBook);
    }

    private static String readAndValidatePdfText(Path pdfPath) throws IOException {
        byte[] pdfBytes = Files.readAllBytes(pdfPath);
        assertTrue(pdfBytes.length > 1000, "PDF file must be non-empty");
        assertEquals("%PDF-", new String(pdfBytes, 0, 5, StandardCharsets.US_ASCII), "PDF magic header");

        PdfReader reader = new PdfReader(pdfBytes);
        try {
            assertTrue(reader.getNumberOfPages() >= 1, "PDF must have >= 1 page");
            PdfTextExtractor extractor = new PdfTextExtractor(reader);
            StringBuilder text = new StringBuilder();
            for (int page = 1; page <= reader.getNumberOfPages(); page++) {
                text.append(extractor.getTextFromPage(page)).append('\n');
            }
            return text.toString();
        } finally {
            reader.close();
        }
    }

    private static void verifyInstalledFallbackGlyphs(String pdfText) {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (!os.contains("win")) {
            return;
        }
        String winDir = System.getenv("WINDIR");
        Path fontsDir = Paths.get((winDir == null || winDir.isBlank()) ? "C:\\Windows" : winDir, "Fonts");
        if (Files.isReadable(fontsDir.resolve("YuGothR.ttc")) || Files.isReadable(fontsDir.resolve("msyh.ttc"))) {
            assertTrue(pdfText.contains(CJK_CHINESE_SAMPLE), "PDF must render Chinese glyphs via OS fallback");
            assertTrue(pdfText.contains(CJK_JAPANESE_SAMPLE), "PDF must render Japanese glyphs via OS fallback");
        }
        if (Files.isReadable(fontsDir.resolve("malgun.ttf"))) {
            assertTrue(pdfText.contains(KOREAN_SAMPLE), "PDF must render Korean glyphs via OS fallback");
        }
        if (Files.isReadable(fontsDir.resolve("segoeui.ttf")) || Files.isReadable(fontsDir.resolve("arial.ttf"))) {
            assertTrue(pdfText.contains(ARABIC_SAMPLE), "PDF must render Arabic glyphs via OS fallback");
        }
    }

    private static void verifyHardenedDocx(Path docxPath, CreatedPropMode createdMode) throws Exception {
        Map<String, byte[]> entries = readZipEntries(docxPath);
        assertTrue(!entries.isEmpty(), "DOCX zip must not be empty");

        for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
            String name = entry.getKey();
            if (name.endsWith(".xml") || name.endsWith(".rels")) {
                parseXml(entry.getValue());
            }
        }

        Document coreDoc = parseXml(entries.get("docProps/core.xml"));
        int createdCount = coreDoc.getElementsByTagNameNS(OOXML_DCTERMS_NS, "created").getLength();
        int expectedCreated = (createdMode == CreatedPropMode.PRESENT) ? 1 : 0;
        assertEquals(expectedCreated, createdCount,
                "dcterms:created presence must match generatedAt");

        Document wordDoc = parseXml(entries.get("word/document.xml"));
        NodeList cells = wordDoc.getElementsByTagNameNS(OOXML_WORD_NS, "tc");
        assertTrue(cells.getLength() > 0, "DOCX must contain table cells");
        for (int i = 0; i < cells.getLength(); i++) {
            Element tc = (Element) cells.item(i);
            NodeList paragraphs = tc.getElementsByTagNameNS(OOXML_WORD_NS, "p");
            assertTrue(paragraphs.getLength() >= 1,
                    "Every <w:tc> must contain >= 1 <w:p> (failed at cell index " + i + ")");
        }

        String docXml = new String(entries.get("word/document.xml"), StandardCharsets.UTF_8);
        assertTrue(docXml.contains("BadXGood" + VALID_SURROGATE_PAIR),
                "Valid text and valid surrogate pair must survive XML escaping");
        assertTrue(docXml.indexOf('\uFFFF') < 0 && docXml.indexOf('\uFFFE') < 0,
                "DOCX XML must not contain 0xFFFE or 0xFFFF");
    }

    private static Map<String, byte[]> readZipEntries(Path zipPath) throws IOException {
        Map<String, byte[]> entries = new HashMap<>();
        try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(zipPath))) {
            ZipEntry ze;
            while ((ze = zis.getNextEntry()) != null) {
                entries.put(ze.getName(), zis.readAllBytes());
            }
        }
        return entries;
    }

    private static Document parseXml(byte[] xmlBytes) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setNamespaceAware(true);
        return dbf.newDocumentBuilder().parse(new ByteArrayInputStream(xmlBytes));
    }

    public static void guiContextMenuAndViewTest() {
        System.out.println("Testing View_Database context menu and View_PlayerReport pinned bottom bar...");
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess_pr_gui_");
            Path pgnPath = tempDir.resolve("gui.pgn");
            Files.writeString(pgnPath,
                    "[Event \"Test\"]\n[Date \"2025.01.01\"]\n[White \"White, Alice\"]\n[Black \"Black, Bob\"]\n"
                            + "[Result \"1-0\"]\n[WhiteElo \"2100\"]\n[BlackElo \"2050\"]\n\n1. e4 e5 1-0\n",
                    StandardCharsets.UTF_8);

            PgnChessDatabase db = new PgnChessDatabase(pgnPath.toString());
            try {
                db.scanGames();
                PlayerReport report = PlayerReportBuilder.build(
                        db, List.of(db.playerFromGame(db.getIndex().get(0), PlayerSide.WHITE)),
                        40, 2026, null);

                SwingUtilities.invokeAndWait(() -> {
                    Model_JFXChess model = new Model_JFXChess();
                    Controller_Pgn ctrlPgn = new Controller_Pgn(model);
                    Controller_Report ctrlReport = new Controller_Report(model);
                    View_Database dbView = new View_Database(db, ctrlPgn);
                    dbView.setControllerReport(ctrlReport);

                    JPopupMenu popup = dbView.buildRowContextMenu(List.of(db.getIndex().get(0)));
                    assertTrue(popup != null, "Context menu should be created for selected row");
                    List<String> itemTexts = new ArrayList<>();
                    for (Component c : popup.getComponents()) {
                        if (c instanceof JMenuItem mi) {
                            itemTexts.add(mi.getText());
                        }
                    }
                    assertTrue(itemTexts.contains("Player Report: White, Alice"), "White report menu item");
                    assertTrue(itemTexts.contains("Player Report: Black, Bob"), "Black report menu item");
                    assertTrue(itemTexts.contains("Copy PGN to Clipboard"), "Copy PGN menu item");

                    View_PlayerReport view = new View_PlayerReport(report, new View_PlayerReport.ActionHandler() {
                        @Override public void onExportDocx() {}
                        @Override public void onExportPdf() {}
                        @Override public void onSaveBook(PlayerSide side) {}
                        @Override public void onSaveReport() {}
                    });
                    List<String> btnLabels = new ArrayList<>();
                    collectButtonLabels(view, btnLabels);
                    assertTrue(btnLabels.contains("Export DOCX..."), "Export DOCX button present");
                    assertTrue(btnLabels.contains("Export PDF..."), "Export PDF button present");
                    assertTrue(btnLabels.contains("Save White Book..."), "Save White Book button present");
                    assertTrue(btnLabels.contains("Save Black Book..."), "Save Black Book button present");
                    assertTrue(btnLabels.contains("Save Report..."), "Save Report button present");
                    assertTrue(!btnLabels.contains("Filter in DB"), "No Filter in DB button");
                });
            } finally {
                db.close();
            }
            System.out.println("  guiContextMenuAndViewTest PASSED.");
        } catch (Exception e) {
            throw new RuntimeException(e);
        } finally {
            deleteDir(tempDir);
        }
    }

    // Verify player ID takes precedence over homonymous names in SCID5 self-name matchups.
    private static void homonymousIdPrecedenceTest() {
        System.out.println("Testing PlayerReportBuilder ID precedence over homonymous names...");
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess_pr_homonym_");
            Path si5Path = tempDir.resolve("homonym.si5");
            Path sn5Path = tempDir.resolve("homonym.sn5");
            Path sg5Path = tempDir.resolve("homonym.sg5");

            // Populate .sn5 with two distinct player IDs sharing the exact same display name.
            ByteArrayOutputStream sn5Bytes = new ByteArrayOutputStream();
            for (int id = 0; id <= HOMONYM_BLACK_ID; id++) {
                String playerName = (id == HOMONYM_WHITE_ID || id == HOMONYM_BLACK_ID)
                        ? HOMONYM_NAME
                        : ("Filler, P" + id);
                writeSn5Record(sn5Bytes, Scid5Namebase.NAME_PLAYER, playerName);
            }
            writeSn5Record(sn5Bytes, Scid5Namebase.NAME_EVENT, "Homonym Open");
            writeSn5Record(sn5Bytes, Scid5Namebase.NAME_SITE, "Berlin");
            writeSn5Record(sn5Bytes, Scid5Namebase.NAME_ROUND, "1");
            Files.write(sn5Path, sn5Bytes.toByteArray());

            // Encode one Sicilian Najdorf game won by Black (ID 20) against White (ID 10).
            PgnReader reader = new PgnReader();
            Game game = reader.readGame(
                    "[Event \"Homonym Open\"]\n[Site \"Berlin\"]\n[Date \"2025.06.01\"]\n[Round \"1\"]\n"
                            + "[White \"" + HOMONYM_NAME + "\"]\n[Black \"" + HOMONYM_NAME + "\"]\n"
                            + "[Result \"0-1\"]\n[WhiteElo \"" + HOMONYM_WHITE_ELO + "\"]\n"
                            + "[BlackElo \"" + HOMONYM_BLACK_ELO + "\"]\n\n"
                            + "1. e4 c5 2. Nf3 d6 3. d4 cxd4 4. Nxd4 Nf6 5. Nc3 a6 0-1\n");
            Scid5EncodeResult enc = Scid5MoveEncoder.encode(game);
            Files.write(sg5Path, Arrays.copyOf(enc.data, enc.dataSize));

            Scid5GameInfo entry = new Scid5GameInfo(0);
            entry.setSg5Offset(0L);
            entry.setSg5Length(enc.dataSize);
            entry.setWhiteId(HOMONYM_WHITE_ID);
            entry.setBlackId(HOMONYM_BLACK_ID);
            entry.setEventId(0);
            entry.setSiteId(0);
            entry.setRoundId(0);
            entry.setWhiteEloVal(HOMONYM_WHITE_ELO);
            entry.setBlackEloVal(HOMONYM_BLACK_ELO);
            entry.setGameDatePacked(Scid5GameInfo.encodeDate("2025.06.01"));
            entry.setResult("0-1");
            entry.setHalfMoves(enc.halfMoves);
            entry.setFlags(enc.flags);
            entry.setFinalMatSig(enc.finalMatSig);
            entry.setHomePawnCount(enc.homePawnCount);
            entry.setHomePawnData(enc.homePawnData);
            entry.markValid();
            Scid5Index.appendEntry(si5Path, entry);

            Scid5ChessDatabase db = new Scid5ChessDatabase(si5Path.toString());
            try {
                db.scanGames();
                assertEquals(1, db.getIndex().size(), "Expected 1 game in homonym SCID5 DB");
                Scid5GameInfo row = (Scid5GameInfo) db.getIndex().get(0);
                assertEquals(HOMONYM_WHITE_ID, row.getWhiteId(), "White player ID");
                assertEquals(HOMONYM_BLACK_ID, row.getBlackId(), "Black player ID");
                assertEquals(HOMONYM_NAME, row.getWhite(), "White display name");
                assertEquals(HOMONYM_NAME, row.getBlack(), "Black display name");

                PlayerSummary blackTarget = db.playerFromGame(row, PlayerSide.BLACK);
                assertTrue(blackTarget != null, "Black target resolved");
                assertEquals(HOMONYM_BLACK_ID, blackTarget.getPlayerId(), "Black target ID");

                PlayerReport blackReport = PlayerReportBuilder.build(
                        db, List.of(blackTarget), HOMONYM_BOOK_PLIES, HOMONYM_REF_YEAR, null);
                assertBlackHomonymReport(blackReport, "ID 20 only");

                // Even when a name-only homonym target accompanies ID 20, ID precedence must hold.
                PlayerSummary nameOnlyHomonym = PlayerSummary.forTarget(PlayerSummary.NO_PLAYER_ID, HOMONYM_NAME);
                PlayerReport mixedReport = PlayerReportBuilder.build(
                        db, List.of(blackTarget, nameOnlyHomonym), HOMONYM_BOOK_PLIES, HOMONYM_REF_YEAR, null);
                assertBlackHomonymReport(mixedReport, "ID 20 + name-only homonym");

                PlayerSummary whiteTarget = db.playerFromGame(row, PlayerSide.WHITE);
                assertTrue(whiteTarget != null, "White target resolved");
                assertEquals(HOMONYM_WHITE_ID, whiteTarget.getPlayerId(), "White target ID");

                PlayerReport whiteReport = PlayerReportBuilder.build(
                        db, List.of(whiteTarget), HOMONYM_BOOK_PLIES, HOMONYM_REF_YEAR, null);
                assertEquals(1, whiteReport.getTotalGames(), "ID 10 total games");
                assertEquals(0, whiteReport.getWins(), "ID 10 wins");
                assertEquals(1, whiteReport.getLosses(), "ID 10 losses");
                assertEquals(1, whiteReport.getWhiteStats().getGames(), "ID 10 White games");
                assertEquals(0, whiteReport.getBlackStats().getGames(), "ID 10 Black games");
                assertEquals(HOMONYM_WHITE_ELO, whiteReport.getLatestElo(), "ID 10 White Elo");
                assertEquals(HOMONYM_BLACK_ELO, whiteReport.getAvgOppElo(), "ID 10 opp Elo");
                assertEquals(1, whiteReport.getWhiteFirstMoves().size(), "ID 10 White 1st move recorded");
                assertEquals("e4", whiteReport.getWhiteFirstMoves().get(0).getSan(), "ID 10 played 1.e4");
                assertTrue(whiteReport.getBlackVsE4().isEmpty(), "ID 10 has no Black repertoire");
            } finally {
                db.close();
            }
            System.out.println("  homonymousIdPrecedenceTest PASSED.");
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            deleteDir(tempDir);
        }
    }

    private static void assertBlackHomonymReport(PlayerReport report, String label) {
        assertEquals(HOMONYM_NAME, report.getPlayerName(), label + ": player name");
        assertEquals(1, report.getTotalGames(), label + ": total games");
        assertEquals(1, report.getWins(), label + ": wins");
        assertEquals(0, report.getDraws(), label + ": draws");
        assertEquals(0, report.getLosses(), label + ": losses");

        assertEquals(0, report.getWhiteStats().getGames(), label + ": White games");
        assertEquals(1, report.getBlackStats().getGames(), label + ": Black games");
        assertEquals(1, report.getBlackStats().getWins(), label + ": Black wins");
        assertEquals(0, report.getBlackStats().getLosses(), label + ": Black losses");

        assertEquals(HOMONYM_BLACK_ELO, report.getLatestElo(), label + ": Black Elo");
        assertEquals(HOMONYM_BLACK_ELO, report.getPeakElo(), label + ": Black peak Elo");
        assertEquals(HOMONYM_WHITE_ELO, report.getAvgOppElo(), label + ": White opponent Elo");

        assertTrue(report.getWhiteFirstMoves().isEmpty(), label + ": no White repertoire moves");
        assertEquals(1, report.getBlackVsE4().size(), label + ": Black vs e4 repertoire count");
        assertEquals("c5", report.getBlackVsE4().get(0).getSan(), label + ": Black played 1...c5");
        assertTrue(report.getOpenings(PlayerSide.WHITE, PlayerReport.OpeningGrouping.FAMILY).isEmpty(),
                label + ": no White opening families");
        List<PlayerReport.OpeningStat> blackVars = report.getOpenings(
                PlayerSide.BLACK, PlayerReport.OpeningGrouping.VARIATION);
        assertEquals(1, blackVars.size(), label + ": 1 Black opening variation");
        assertTrue(blackVars.get(0).getName().contains("Najdorf"),
                label + ": expected Najdorf in Black repertoire, got " + blackVars.get(0).getName());

        assertTrue(report.getWhiteBook().getEntries().isEmpty(), label + ": White book empty");
        assertTrue(!report.getBlackBook().getEntries().isEmpty(), label + ": Black book populated");
        assertEquals(1, report.getRecentGames().size(), label + ": recent games count");
        assertEquals(PlayerSide.BLACK, report.getRecentGames().get(0).getColor(), label + ": recent color BLACK");
        assertEquals(PlayerReport.GameOutcome.WIN, report.getRecentGames().get(0).getOutcome(),
                label + ": recent outcome WIN");
    }

    private static void writeSn5Record(ByteArrayOutputStream out, int type, String value) {
        byte[] utf8 = value.getBytes(StandardCharsets.UTF_8);
        long header = (((long) utf8.length) << SN5_LENGTH_SHIFT) | (type & SN5_TYPE_MASK);
        while ((header & ~((long) SN5_VARINT_MASK)) != 0L) {
            out.write((int) ((header & SN5_VARINT_MASK) | SN5_VARINT_CONT));
            header >>>= SN5_VARINT_STEP;
        }
        out.write((int) (header & SN5_VARINT_MASK));
        out.writeBytes(utf8);
    }

    private static void collectButtonLabels(Container container, List<String> out) {
        for (Component c : container.getComponents()) {
            if (c instanceof JButton b && b.getText() != null) {
                out.add(b.getText());
            } else if (c instanceof Container child) {
                collectButtonLabels(child, out);
            }
        }
    }

    // Verify unsaved report state, DO_NOTHING_ON_CLOSE window guard, and confirmExit abort on save failure.
    public static void unsavedReportCloseGuardTest() {
        System.out.println("Testing unsaved report close guard & Controller_Report.confirmExit()...");
        if (GraphicsEnvironment.isHeadless()) {
            System.out.println("  unsavedReportCloseGuardTest SKIPPED (headless environment).");
            return;
        }

        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess_pr_close_");
            Path pgnPath = tempDir.resolve("close_guard.pgn");
            Files.writeString(pgnPath,
                    "[Event \"Guard\"]\n[Date \"2025.03.01\"]\n[White \"Guard, Alice\"]\n[Black \"Guard, Bob\"]\n"
                            + "[Result \"1-0\"]\n[WhiteElo \"2200\"]\n[BlackElo \"2150\"]\n\n1. e4 e5 1-0\n",
                    StandardCharsets.UTF_8);

            PlayerReport report;
            PgnChessDatabase db = new PgnChessDatabase(pgnPath.toString());
            try {
                db.scanGames();
                PlayerSummary target = db.playerFromGame(db.getIndex().get(0), PlayerSide.WHITE);
                report = PlayerReportBuilder.build(db, List.of(target), 40, 2026, null);
            } finally {
                db.close();
            }

            Path savedPath = tempDir.resolve("guard_alice.jpr.json");
            List<Frame_PlayerReport> created = new ArrayList<>();
            try {
                Model_JFXChess[] modelRef = new Model_JFXChess[1];
                StubReportController[] ctrlRef = new StubReportController[1];

                // 1. Default close op and unsaved/saved state transitions.
                runOnEdt(() -> {
                    modelRef[0] = new Model_JFXChess();
                    ctrlRef[0] = new StubReportController(modelRef[0], savedPath);

                    Frame_PlayerReport stateFrame = new Frame_PlayerReport(
                            null, report, Frame_PlayerReport.SaveState.UNSAVED, null, ctrlRef[0], null);
                    created.add(stateFrame);
                    assertEquals(WindowConstants.DO_NOTHING_ON_CLOSE, stateFrame.getDefaultCloseOperation(),
                            "Frame_PlayerReport must use DO_NOTHING_ON_CLOSE");
                    assertTrue(stateFrame.isUnsaved(), "New UNSAVED frame must report isUnsaved=true");
                    assertTrue(stateFrame.getSavedPath() == null, "Unsaved frame savedPath must be null");
                    assertTrue(stateFrame.getTitle().endsWith(" *"), "Unsaved title must carry '*' marker");

                    stateFrame.markSaved(savedPath);
                    assertTrue(!stateFrame.isUnsaved(), "markSaved must clear unsaved flag");
                    assertEquals(savedPath, stateFrame.getSavedPath(), "markSaved must store target path");
                    assertTrue(!stateFrame.getTitle().endsWith(" *"), "Saved title must drop '*' marker");
                });

                StubReportController ctrl = ctrlRef[0];

                // 2. Saved frame closes immediately on WINDOW_CLOSING without prompting.
                AtomicInteger savedCloseCalls = new AtomicInteger(0);
                Frame_PlayerReport[] savedFrameRef = new Frame_PlayerReport[1];
                runOnEdt(() -> {
                    savedFrameRef[0] = new Frame_PlayerReport(
                            null, report, Frame_PlayerReport.SaveState.SAVED, savedPath, ctrl,
                            f -> savedCloseCalls.incrementAndGet());
                    created.add(savedFrameRef[0]);
                    savedFrameRef[0].pack();
                    savedFrameRef[0].dispatchEvent(new WindowEvent(savedFrameRef[0], WindowEvent.WINDOW_CLOSING));
                });
                flushEdt();
                runOnEdt(() -> {
                    assertTrue(!savedFrameRef[0].isDisplayable(), "Saved frame must dispose on close");
                    assertEquals(1, savedCloseCalls.get(), "Saved frame close must invoke onClosed");
                    assertEquals(0, ctrl.saveCalls, "Saved frame close must not invoke saveReport");
                });

                // 3. Unsaved frame close: CANCEL, CLOSED, YES+fail keep frame open; YES+ok disposes.
                AtomicInteger unsavedCloseCalls = new AtomicInteger(0);
                Frame_PlayerReport[] unsavedFrameRef = new Frame_PlayerReport[1];
                runOnEdt(() -> {
                    unsavedFrameRef[0] = new Frame_PlayerReport(
                            null, report, Frame_PlayerReport.SaveState.UNSAVED, null, ctrl,
                            f -> unsavedCloseCalls.incrementAndGet());
                    created.add(unsavedFrameRef[0]);
                    unsavedFrameRef[0].pack();

                    runDialogPrompt(CLOSE_DIALOG_TITLE, CLOSE_DIALOG_MSG, PromptReply.CANCEL, () ->
                            unsavedFrameRef[0].dispatchEvent(
                                    new WindowEvent(unsavedFrameRef[0], WindowEvent.WINDOW_CLOSING)));
                });
                flushEdt();
                runOnEdt(() -> {
                    assertTrue(unsavedFrameRef[0].isDisplayable(), "CANCEL must keep unsaved frame open");
                    assertEquals(0, ctrl.saveCalls, "CANCEL must not invoke saveReport");
                    assertEquals(0, unsavedCloseCalls.get(), "CANCEL must not invoke onClosed");

                    runDialogPrompt(CLOSE_DIALOG_TITLE, CLOSE_DIALOG_MSG, PromptReply.CLOSED, () ->
                            unsavedFrameRef[0].dispatchEvent(
                                    new WindowEvent(unsavedFrameRef[0], WindowEvent.WINDOW_CLOSING)));
                });
                flushEdt();
                runOnEdt(() -> {
                    assertTrue(unsavedFrameRef[0].isDisplayable(), "CLOSED must keep unsaved frame open");
                    assertEquals(0, ctrl.saveCalls, "CLOSED must not invoke saveReport");

                    ctrl.outcome = SaveOutcome.FAIL;
                    runDialogPrompt(CLOSE_DIALOG_TITLE, CLOSE_DIALOG_MSG, PromptReply.YES, () ->
                            unsavedFrameRef[0].dispatchEvent(
                                    new WindowEvent(unsavedFrameRef[0], WindowEvent.WINDOW_CLOSING)));
                });
                flushEdt();
                runOnEdt(() -> {
                    assertEquals(1, ctrl.saveCalls, "YES must invoke saveReport");
                    assertTrue(unsavedFrameRef[0].isDisplayable(), "Failed/cancelled save must keep frame open");
                    assertTrue(unsavedFrameRef[0].isUnsaved(), "Failed/cancelled save must leave frame unsaved");
                    assertEquals(0, unsavedCloseCalls.get(), "Failed/cancelled save must not invoke onClosed");

                    ctrl.outcome = SaveOutcome.SUCCEED;
                    runDialogPrompt(CLOSE_DIALOG_TITLE, CLOSE_DIALOG_MSG, PromptReply.YES, () ->
                            unsavedFrameRef[0].dispatchEvent(
                                    new WindowEvent(unsavedFrameRef[0], WindowEvent.WINDOW_CLOSING)));
                });
                flushEdt();
                runOnEdt(() -> {
                    assertEquals(2, ctrl.saveCalls, "Second YES must invoke saveReport");
                    assertTrue(!unsavedFrameRef[0].isDisplayable(), "Successful save must dispose frame");
                    assertTrue(!unsavedFrameRef[0].isUnsaved(), "Successful save must mark frame saved");
                    assertEquals(1, unsavedCloseCalls.get(), "Disposed frame must invoke onClosed");
                });

                // 4. Unsaved frame close: NO disposes directly without saving.
                AtomicInteger discardCloseCalls = new AtomicInteger(0);
                Frame_PlayerReport[] discardFrameRef = new Frame_PlayerReport[1];
                runOnEdt(() -> {
                    discardFrameRef[0] = new Frame_PlayerReport(
                            null, report, Frame_PlayerReport.SaveState.UNSAVED, null, ctrl,
                            f -> discardCloseCalls.incrementAndGet());
                    created.add(discardFrameRef[0]);
                    discardFrameRef[0].pack();

                    ctrl.saveCalls = 0;
                    runDialogPrompt(CLOSE_DIALOG_TITLE, CLOSE_DIALOG_MSG, PromptReply.NO, () ->
                            discardFrameRef[0].dispatchEvent(
                                    new WindowEvent(discardFrameRef[0], WindowEvent.WINDOW_CLOSING)));
                });
                flushEdt();
                runOnEdt(() -> {
                    assertTrue(!discardFrameRef[0].isDisplayable(), "NO must dispose unsaved frame");
                    assertEquals(0, ctrl.saveCalls, "NO must not invoke saveReport");
                    assertEquals(1, discardCloseCalls.get(), "NO disposal must invoke onClosed");
                });

                // 5. Controller_Report.confirmExit(): abort exit without disposing if any save fails.
                List<Frame_PlayerReport> openFrames = openFramesOf(ctrl);
                Frame_PlayerReport[] exitFrames = new Frame_PlayerReport[3];
                runOnEdt(() -> {
                    exitFrames[0] = new Frame_PlayerReport(
                            null, report, Frame_PlayerReport.SaveState.UNSAVED, null, ctrl, openFrames::remove);
                    exitFrames[1] = new Frame_PlayerReport(
                            null, report, Frame_PlayerReport.SaveState.UNSAVED, null, ctrl, openFrames::remove);
                    exitFrames[2] = new Frame_PlayerReport(
                            null, report, Frame_PlayerReport.SaveState.SAVED, savedPath, ctrl, openFrames::remove);
                    for (Frame_PlayerReport f : exitFrames) {
                        created.add(f);
                        f.pack();
                        openFrames.add(f);
                    }

                    // 1st unsaved saves, 2nd fails -> confirmExit must abort and dispose zero frames.
                    ctrl.saveCalls = 0;
                    ctrl.outcome = SaveOutcome.SUCCEED_ONCE;
                    boolean[] exitResult = new boolean[1];
                    runDialogPrompt(EXIT_DIALOG_TITLE, null, PromptReply.YES, () ->
                            exitResult[0] = ctrl.confirmExit(null));
                    assertTrue(!exitResult[0], "confirmExit must return false when saveReport returns false");
                    assertEquals(2, ctrl.saveCalls, "confirmExit must attempt saving until first failure");
                    assertTrue(!exitFrames[0].isUnsaved(), "First saved report must stay marked saved");
                    assertTrue(exitFrames[1].isUnsaved(), "Failed report must remain unsaved");
                    assertTrue(exitFrames[0].isDisplayable(), "Abort must not dispose first report");
                    assertTrue(exitFrames[1].isDisplayable(), "Abort must not dispose failed report");
                    assertTrue(exitFrames[2].isDisplayable(), "Abort must not dispose saved report");
                    assertEquals(3, openFrames.size(), "Abort must preserve openFrames list");

                    // Retry confirmExit with YES + success -> saves remaining unsaved frame and disposes all.
                    ctrl.saveCalls = 0;
                    ctrl.outcome = SaveOutcome.SUCCEED;
                    runDialogPrompt(EXIT_DIALOG_TITLE, null, PromptReply.YES, () ->
                            exitResult[0] = ctrl.confirmExit(null));
                    assertTrue(exitResult[0], "confirmExit must return true when all saves succeed");
                    assertEquals(1, ctrl.saveCalls, "Only still-unsaved frame must be saved on retry");
                    assertTrue(!exitFrames[0].isDisplayable(), "All open frames must be disposed on exit");
                    assertTrue(!exitFrames[1].isDisplayable(), "Saved report must be disposed on exit");
                    assertTrue(!exitFrames[2].isDisplayable(), "Already-saved report must be disposed on exit");
                    assertEquals(0, openFrames.size(), "openFrames must be cleared on exit");

                    // confirmExit with CANCEL/CLOSED aborts exit; NO discards unsaved frame without saving.
                    Frame_PlayerReport exitDiscard = new Frame_PlayerReport(
                            null, report, Frame_PlayerReport.SaveState.UNSAVED, null, ctrl, openFrames::remove);
                    created.add(exitDiscard);
                    exitDiscard.pack();
                    openFrames.add(exitDiscard);

                    ctrl.saveCalls = 0;
                    runDialogPrompt(EXIT_DIALOG_TITLE, null, PromptReply.CANCEL, () ->
                            exitResult[0] = ctrl.confirmExit(null));
                    assertTrue(!exitResult[0], "confirmExit CANCEL must abort app exit");
                    assertEquals(0, ctrl.saveCalls, "confirmExit CANCEL must not invoke saveReport");
                    assertTrue(exitDiscard.isDisplayable(), "confirmExit CANCEL must keep frame open");

                    runDialogPrompt(EXIT_DIALOG_TITLE, null, PromptReply.CLOSED, () ->
                            exitResult[0] = ctrl.confirmExit(null));
                    assertTrue(!exitResult[0], "confirmExit CLOSED must abort app exit");
                    assertEquals(0, ctrl.saveCalls, "confirmExit CLOSED must not invoke saveReport");
                    assertTrue(exitDiscard.isDisplayable(), "confirmExit CLOSED must keep frame open");

                    runDialogPrompt(EXIT_DIALOG_TITLE, null, PromptReply.NO, () ->
                            exitResult[0] = ctrl.confirmExit(null));
                    assertTrue(exitResult[0], "confirmExit NO must allow app exit");
                    assertEquals(0, ctrl.saveCalls, "confirmExit NO must not invoke saveReport");
                    assertTrue(!exitDiscard.isDisplayable(), "confirmExit NO must dispose open frames");
                });
            } finally {
                runOnEdt(() -> {
                    for (Frame_PlayerReport frame : created) {
                        disposeIfAlive(frame);
                    }
                });
            }
            System.out.println("  unsavedReportCloseGuardTest PASSED.");
        } catch (Exception e) {
            if (e instanceof RuntimeException re) {
                throw re;
            }
            throw new RuntimeException(e);
        } finally {
            deleteDir(tempDir);
        }
    }

    private static void runOnEdt(Runnable action) throws Exception {
        Throwable[] error = new Throwable[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                error[0] = t;
            }
        });
        if (error[0] != null) {
            throw new AssertionError("EDT assertion failed", error[0]);
        }
    }

    private static void flushEdt() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
        });
    }

    private static final class StubReportController extends Controller_Report {

        private final Path saveTarget;
        private SaveOutcome outcome = SaveOutcome.SUCCEED;
        private int saveCalls = 0;

        private StubReportController(Model_JFXChess model, Path saveTarget) {
            super(model);
            this.saveTarget = saveTarget;
        }

        @Override
        public boolean saveReport(Frame_PlayerReport frame) {
            saveCalls++;
            if (outcome == SaveOutcome.FAIL) {
                return false;
            }
            if (outcome == SaveOutcome.SUCCEED_ONCE) {
                outcome = SaveOutcome.FAIL;
            }
            frame.markSaved(saveTarget);
            return true;
        }
    }

    private static void runDialogPrompt(String expectedTitle,
                                        String expectedMsg,
                                        PromptReply reply,
                                        Runnable action) {
        long deadline = System.currentTimeMillis() + DIALOG_TIMEOUT_MS;
        boolean[] handled = new boolean[1];
        Throwable[] dialogError = new Throwable[1];

        Timer responder = new Timer(DIALOG_POLL_MS, null);
        responder.addActionListener(e -> {
            for (Window w : Window.getWindows()) {
                if (!(w instanceof JDialog dlg) || !dlg.isShowing()
                        || !expectedTitle.equals(dlg.getTitle())) {
                    continue;
                }
                JOptionPane pane = findOptionPane(dlg);
                if (pane == null) {
                    continue;
                }
                if (expectedMsg != null && !expectedMsg.equals(String.valueOf(pane.getMessage()))) {
                    dialogError[0] = new AssertionError(
                            "Unexpected dialog message: '" + pane.getMessage()
                                    + "', expected: '" + expectedMsg + "'");
                }
                handled[0] = true;
                responder.stop();
                applyPromptReply(dlg, pane, reply);
                return;
            }
            if (System.currentTimeMillis() > deadline) {
                dialogError[0] = new AssertionError("Timed out waiting for dialog: " + expectedTitle);
                responder.stop();
            }
        });
        responder.start();

        try {
            action.run();
        } finally {
            responder.stop();
        }

        if (dialogError[0] != null) {
            throw new AssertionError("Dialog prompt verification failed", dialogError[0]);
        }
        assertTrue(handled[0], "Expected confirmation dialog was not shown: " + expectedTitle);
    }

    private static void applyPromptReply(JDialog dlg, JOptionPane pane, PromptReply reply) {
        if (reply == PromptReply.YES) {
            pane.setValue(JOptionPane.YES_OPTION);
            return;
        }
        if (reply == PromptReply.NO) {
            pane.setValue(JOptionPane.NO_OPTION);
            return;
        }
        if (reply == PromptReply.CANCEL) {
            pane.setValue(JOptionPane.CANCEL_OPTION);
            return;
        }
        dlg.dispatchEvent(new WindowEvent(dlg, WindowEvent.WINDOW_CLOSING));
    }

    private static JOptionPane findOptionPane(Container root) {
        for (Component comp : root.getComponents()) {
            if (comp instanceof JOptionPane pane) {
                return pane;
            }
            if (comp instanceof Container child) {
                JOptionPane found = findOptionPane(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    // Verify View_PlayerReport Scrollable centerHost clamping and muted label theme preservation.
    public static void reportScrollAndThemeTest() {
        System.out.println("Testing View_PlayerReport Scrollable centerHost & muted color LaF switch...");
        if (GraphicsEnvironment.isHeadless()) {
            System.out.println("  reportScrollAndThemeTest SKIPPED (headless environment).");
            return;
        }

        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess_pr_scroll_");
            Path pgnPath = tempDir.resolve("scroll_theme.pgn");
            Files.writeString(pgnPath,
                    "[Event \"Scroll Test\"]\n[Date \"2025.04.01\"]\n[White \"Scroll, Alice\"]\n"
                            + "[Black \"Scroll, Bob\"]\n[Result \"1-0\"]\n"
                            + "[WhiteElo \"2300\"]\n[BlackElo \"2200\"]\n\n1. e4 e5 2. Nf3 Nc6 1-0\n",
                    StandardCharsets.UTF_8);

            PlayerReport report;
            PgnChessDatabase db = new PgnChessDatabase(pgnPath.toString());
            try {
                db.scanGames();
                PlayerSummary target = db.playerFromGame(db.getIndex().get(0), PlayerSide.WHITE);
                report = PlayerReportBuilder.build(db, List.of(target), 40, 2026, null);
            } finally {
                db.close();
            }

            runOnEdt(() -> {
                LookAndFeel prevLaf = UIManager.getLookAndFeel();
                JFrame frame = null;
                try {
                    UIManager.setLookAndFeel(new FlatLightLaf());
                    View_PlayerReport view = new View_PlayerReport(report, new View_PlayerReport.ActionHandler() {
                        @Override public void onExportDocx() {}
                        @Override public void onExportPdf() {}
                        @Override public void onSaveBook(PlayerSide side) {}
                        @Override public void onSaveReport() {}
                    });

                    frame = new JFrame("Report Scroll Test");
                    frame.setLayout(new BorderLayout());
                    frame.add(view, BorderLayout.CENTER);
                    frame.pack();

                    JScrollPane scrollPane = (JScrollPane) fieldValue(view, "scrollPane");
                    JPanel docPanel = (JPanel) fieldValue(view, "docPanel");
                    Component centerHost = scrollPane.getViewport().getView();
                    assertTrue(centerHost instanceof Scrollable,
                            "centerHost must implement Scrollable");
                    Scrollable scrollable = (Scrollable) centerHost;

                    // 1. Wide viewport: tracks width, clamps docPanel to MAX_CONTENT_WIDTH, centers horizontally.
                    frame.setSize(HighDPIHelper.scaleUI(REPORT_WIDE_W), HighDPIHelper.scaleUI(REPORT_TEST_H));
                    frame.validate();
                    assertTrue(scrollable.getScrollableTracksViewportWidth(),
                            "Wide viewport must track viewport width");
                    assertEquals(HighDPIHelper.scaleUI(REPORT_MAX_W), docPanel.getWidth(),
                            "Wide viewport must clamp docPanel to MAX_CONTENT_WIDTH");
                    assertTrue(docPanel.getX() > 0,
                            "Wide viewport must center docPanel horizontally");
                    assertTrue(!scrollPane.getHorizontalScrollBar().isVisible(),
                            "Wide viewport must not show horizontal scrollbar");

                    // 2. Medium viewport: tracks viewport width with no clipping and no horizontal scrollbar.
                    frame.setSize(HighDPIHelper.scaleUI(REPORT_MID_W), HighDPIHelper.scaleUI(REPORT_TEST_H));
                    frame.validate();
                    assertTrue(scrollable.getScrollableTracksViewportWidth(),
                            "Medium viewport must track viewport width");
                    assertEquals(scrollPane.getViewport().getWidth(), docPanel.getWidth(),
                            "Medium viewport must size docPanel to viewport width");
                    assertTrue(!scrollPane.getHorizontalScrollBar().isVisible(),
                            "Medium viewport must not show horizontal scrollbar");

                    // 3. Narrow viewport (< MIN_CONTENT_WIDTH): stops shrinking and shows horizontal scrollbar.
                    frame.setSize(HighDPIHelper.scaleUI(REPORT_NARROW_W), HighDPIHelper.scaleUI(REPORT_TEST_H));
                    frame.validate();
                    assertTrue(!scrollable.getScrollableTracksViewportWidth(),
                            "Narrow viewport must not track viewport width");
                    assertTrue(docPanel.getWidth() >= HighDPIHelper.scaleUI(REPORT_MIN_W),
                            "Narrow viewport must keep docPanel at >= MIN_CONTENT_WIDTH");
                    assertTrue(scrollPane.getHorizontalScrollBar().isVisible(),
                            "Narrow viewport must show horizontal scrollbar instead of clipping");

                    // 4. Muted labels stay non-UIResource and update cleanly across Light -> Dark -> Light.
                    assertMutedColor(docPanel, "FlatLightLaf initial");

                    UIManager.setLookAndFeel(new FlatDarkLaf());
                    SwingUtilities.updateComponentTreeUI(frame);
                    assertMutedColor(docPanel, "FlatDarkLaf after theme switch");

                    UIManager.setLookAndFeel(new FlatLightLaf());
                    SwingUtilities.updateComponentTreeUI(frame);
                    assertMutedColor(docPanel, "FlatLightLaf after second theme switch");
                } catch (Exception ex) {
                    throw new AssertionError("reportScrollAndThemeTest failed", ex);
                } finally {
                    if (frame != null) {
                        frame.dispose();
                    }
                    if (prevLaf != null) {
                        try {
                            UIManager.setLookAndFeel(prevLaf);
                        } catch (Exception ignored) {
                        }
                    }
                }
            });
            System.out.println("  reportScrollAndThemeTest PASSED.");
        } catch (Exception e) {
            if (e instanceof RuntimeException re) {
                throw re;
            }
            throw new RuntimeException(e);
        } finally {
            deleteDir(tempDir);
        }
    }

    // Verify DialogSelectPlayer flushes pending filter debounce on confirm and stops timer on close.
    public static void selectPlayerDebounceTest() {
        System.out.println("Testing DialogSelectPlayer fast filter + confirm & timer stop on dispose...");
        if (GraphicsEnvironment.isHeadless()) {
            System.out.println("  selectPlayerDebounceTest SKIPPED (headless environment).");
            return;
        }

        PlayerDirectory directory = new PlayerDirectory(1L, List.of(
                new PlayerSummary(1, "Alpha, First", 20, 2400, 2380, 2025),
                new PlayerSummary(2, "Beta, Second", 10, 2300, 2290, 2025),
                new PlayerSummary(3, "Zeta, Target", 3, 2100, 2090, 2025)
        ));

        List<DialogSelectPlayer> created = new ArrayList<>();
        try {
            // 1. Fast filter + confirm with stale prior selection selects newly filtered player.
            runOnEdt(() -> {
                DialogSelectPlayer dlg = new DialogSelectPlayer(null, "test.pgn", directory);
                created.add(dlg);
                JTable table = (JTable) fieldValue(dlg, "table");
                JTextField txtFilter = (JTextField) fieldValue(dlg, "txtFilter");
                JButton btnGenerate = (JButton) fieldValue(dlg, "btnGenerate");
                Timer filterTimer = (Timer) fieldValue(dlg, "filterTimer");

                table.setRowSelectionInterval(0, 0);
                assertEquals("Alpha, First", dlg.getSelectedPlayers().get(0).getName(),
                        "Initial stale selection should be Alpha, First");

                txtFilter.setText("Zeta");
                assertTrue(filterTimer.isRunning(), "filterTimer must run during debounce window");

                btnGenerate.doClick();
                assertTrue(dlg.isConfirmed(), "Fast filter + confirm must confirm selection");
                assertTrue(!filterTimer.isRunning(), "confirmSelection must stop filterTimer");
                assertEquals(1, dlg.getSelectedPlayers().size(), "Exactly 1 filtered player selected");
                assertEquals("Zeta, Target", dlg.getSelectedPlayers().get(0).getName(),
                        "Fast filter + confirm must select newly filtered player, not stale row");
            });

            // 2. Fast filter from empty selection + Enter in filter field confirms newly filtered player.
            runOnEdt(() -> {
                DialogSelectPlayer dlg = new DialogSelectPlayer(null, "test.pgn", directory);
                created.add(dlg);
                JTextField txtFilter = (JTextField) fieldValue(dlg, "txtFilter");
                Timer filterTimer = (Timer) fieldValue(dlg, "filterTimer");

                txtFilter.setText("Beta");
                assertTrue(filterTimer.isRunning(), "filterTimer must run after typing");

                txtFilter.postActionEvent();
                assertTrue(dlg.isConfirmed(), "Enter in filter field must flush and confirm");
                assertTrue(!filterTimer.isRunning(), "Enter confirm must stop filterTimer");
                assertEquals(1, dlg.getSelectedPlayers().size(), "Exactly 1 player selected via Enter");
                assertEquals("Beta, Second", dlg.getSelectedPlayers().get(0).getName(),
                        "Enter confirm must select Beta, Second");
            });

            // 3. Fast filter with zero matches must not confirm stale selection.
            runOnEdt(() -> {
                DialogSelectPlayer dlg = new DialogSelectPlayer(null, "test.pgn", directory);
                created.add(dlg);
                JTable table = (JTable) fieldValue(dlg, "table");
                JTextField txtFilter = (JTextField) fieldValue(dlg, "txtFilter");
                JButton btnGenerate = (JButton) fieldValue(dlg, "btnGenerate");
                Timer filterTimer = (Timer) fieldValue(dlg, "filterTimer");

                table.setRowSelectionInterval(0, 0);
                txtFilter.setText("NoSuchPlayerXYZ");
                assertTrue(filterTimer.isRunning(), "filterTimer must run for non-matching query");

                btnGenerate.doClick();
                assertTrue(!dlg.isConfirmed(), "Zero-match filter must not confirm stale selection");
                assertTrue(!filterTimer.isRunning(), "Zero-match confirm must stop filterTimer");
                assertTrue(dlg.getSelectedPlayers().isEmpty(), "Zero-match filter must clear selection");
                dlg.dispose();
            });

            // 4. dispose() stops filterTimer so debounce never fires after dialog closes.
            DialogSelectPlayer[] disposeDlgRef = new DialogSelectPlayer[1];
            runOnEdt(() -> {
                DialogSelectPlayer dlg = new DialogSelectPlayer(null, "test.pgn", directory);
                created.add(dlg);
                disposeDlgRef[0] = dlg;
                dlg.pack();

                JTextField txtFilter = (JTextField) fieldValue(dlg, "txtFilter");
                Timer filterTimer = (Timer) fieldValue(dlg, "filterTimer");
                txtFilter.setText("Zeta");
                assertTrue(filterTimer.isRunning(), "filterTimer must be running before dispose");

                dlg.dispose();
                assertTrue(!filterTimer.isRunning(), "dispose() must stop filterTimer immediately");
            });
            Thread.sleep(DEBOUNCE_WAIT_MS);
            flushEdt();
            runOnEdt(() -> {
                JTable table = (JTable) fieldValue(disposeDlgRef[0], "table");
                Timer filterTimer = (Timer) fieldValue(disposeDlgRef[0], "filterTimer");
                assertTrue(!filterTimer.isRunning(), "filterTimer must remain stopped after debounce window");
                assertEquals(3, table.getRowCount(),
                        "Stopped filterTimer must not fire applyFilter() after dispose");
            });

            // 5. Cancel button and Escape key both stop filterTimer and dispose cleanly.
            runOnEdt(() -> {
                DialogSelectPlayer dlg = new DialogSelectPlayer(null, "test.pgn", directory);
                created.add(dlg);
                dlg.pack();

                JTextField txtFilter = (JTextField) fieldValue(dlg, "txtFilter");
                Timer filterTimer = (Timer) fieldValue(dlg, "filterTimer");
                JButton btnCancel = findButtonByText(dlg, "Cancel");
                assertTrue(btnCancel != null, "Cancel button must exist");

                txtFilter.setText("Zeta");
                assertTrue(filterTimer.isRunning(), "filterTimer must run before Cancel");
                btnCancel.doClick();
                assertTrue(!filterTimer.isRunning(), "Cancel must stop filterTimer");
                assertTrue(!dlg.isConfirmed(), "Cancel must leave confirmed=false");
                assertTrue(!dlg.isDisplayable(), "Cancel must dispose dialog");
            });

            runOnEdt(() -> {
                DialogSelectPlayer dlg = new DialogSelectPlayer(null, "test.pgn", directory);
                created.add(dlg);
                dlg.pack();

                JTextField txtFilter = (JTextField) fieldValue(dlg, "txtFilter");
                Timer filterTimer = (Timer) fieldValue(dlg, "filterTimer");
                ActionListener escAction = dlg.getRootPane().getActionForKeyStroke(
                        KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0));
                assertTrue(escAction != null, "Escape action must be registered on root pane");

                txtFilter.setText("Zeta");
                assertTrue(filterTimer.isRunning(), "filterTimer must run before Escape");
                escAction.actionPerformed(new ActionEvent(dlg.getRootPane(), ActionEvent.ACTION_PERFORMED, "esc"));
                assertTrue(!filterTimer.isRunning(), "Escape must stop filterTimer");
                assertTrue(!dlg.isConfirmed(), "Escape must leave confirmed=false");
                assertTrue(!dlg.isDisplayable(), "Escape must dispose dialog");
            });

            System.out.println("  selectPlayerDebounceTest PASSED.");
        } catch (Exception e) {
            if (e instanceof RuntimeException re) {
                throw re;
            }
            throw new RuntimeException(e);
        } finally {
            try {
                runOnEdt(() -> {
                    for (DialogSelectPlayer dlg : created) {
                        if (dlg != null && dlg.isDisplayable()) {
                            dlg.dispose();
                        }
                    }
                });
            } catch (Exception ignored) {
            }
        }
    }

    // Verify cooperative DialogProgress cancel keeps CBH/2CBH channels open, disposes before
    // worker callbacks, never hangs on already-done workers, and DB loops poll cancel <= 256 games.
    public static void dialogProgressCancelTest() {
        System.out.println("Testing DialogProgress cancel(false), done()/DONE order, and DB cancel polling...");
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess_pr_progress_");
            verifyCancelPollFrequency(tempDir);

            if (GraphicsEnvironment.isHeadless()) {
                System.out.println("  dialogProgressCancelTest GUI checks SKIPPED (headless environment).");
                return;
            }

            Path cbhPath = tempDir.resolve("cancel_test.cbh");
            Path twoCbhPath = tempDir.resolve("cancel_test.2cbh");
            Path pgnPath = tempDir.resolve("done_order.pgn");

            seedSampleDb(cbhPath, 16);
            seedSampleDb(twoCbhPath, 16);
            seedSampleDb(pgnPath, 4);

            verifyCancelKeepsChannels(cbhPath, CancelTrigger.BUTTON);
            verifyCancelKeepsChannels(twoCbhPath, CancelTrigger.WINDOW_CLOSE);
            verifyDoneOrderAllWorkers(cbhPath, pgnPath);
            verifyAlreadyDoneNoHang();

            System.out.println("  dialogProgressCancelTest PASSED.");
        } catch (Exception e) {
            if (e instanceof RuntimeException re) {
                throw re;
            }
            throw new RuntimeException(e);
        } finally {
            deleteDir(tempDir);
        }
    }

    private static void seedSampleDb(Path dbPath, int gameCount) throws IOException {
        PgnReader reader = new PgnReader();
        ChessDatabase db = ChessDatabase.createDatabase(dbPath.toString());
        try {
            for (int i = 0; i < gameCount; i++) {
                String pgn = "[Event \"CancelCup\"]\n[Site \"Vienna\"]\n[Date \"2025.05.01\"]\n"
                        + "[Round \"" + (i + 1) + "\"]\n"
                        + "[White \"Alpha, Player" + i + "\"]\n[Black \"Beta, Player" + i + "\"]\n"
                        + "[Result \"1-0\"]\n[WhiteElo \"2300\"]\n[BlackElo \"2200\"]\n\n"
                        + "1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 1-0\n";
                db.appendGame(reader.readGame(pgn));
            }
        } finally {
            db.close();
        }
    }

    private static void verifyCancelKeepsChannels(Path dbPath, CancelTrigger trigger) throws Exception {
        ChessDatabase db = ChessDatabase.openDatabase(dbPath.toString());
        try {
            db.scanGames();
            List<GameInfo> index = db.getIndex();
            assertTrue(!index.isEmpty(), "Seeded DB must contain games: " + dbPath.getFileName());
            GameInfo firstGame = index.get(0);

            CountDownLatch workerStarted = new CountDownLatch(1);
            CountDownLatch dialogOpened = new CountDownLatch(1);
            CountDownLatch allowWorkerExit = new CountDownLatch(1);
            CountDownLatch workerFinished = new CountDownLatch(1);

            AtomicBoolean workerSawInterrupt = new AtomicBoolean(false);
            AtomicBoolean workerExited = new AtomicBoolean(false);
            AtomicReference<Throwable> workerError = new AtomicReference<>();

            SwingWorker<Void, Void> worker = new SwingWorker<>() {
                @Override
                protected Void doInBackground() {
                    try {
                        workerStarted.countDown();
                        long deadline = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(WORKER_WAIT_SEC);
                        while (!isCancelled() && System.currentTimeMillis() < deadline) {
                            db.loadGame(firstGame);
                            setProgress(40);
                        }
                        allowWorkerExit.await(WORKER_WAIT_SEC, TimeUnit.SECONDS);
                        workerSawInterrupt.set(Thread.currentThread().isInterrupted());
                        // Active FileChannel read after cancel must stay open (no ClosedByInterruptException).
                        db.loadGame(firstGame);
                    } catch (Throwable t) {
                        workerError.set(t);
                    } finally {
                        workerExited.set(true);
                        workerFinished.countDown();
                    }
                    return null;
                }
            };

            AtomicBoolean disposedPrematurely = new AtomicBoolean(false);
            AtomicBoolean cancelBtnEnabledAfter = new AtomicBoolean(true);
            AtomicReference<String> progressTextAfter = new AtomicReference<>("");
            AtomicBoolean workerExitedBeforeReturn = new AtomicBoolean(false);
            DialogProgress[] dlgRef = new DialogProgress[1];

            Thread cancelDriver = new Thread(() -> {
                try {
                    assertTrue(workerStarted.await(WORKER_WAIT_SEC, TimeUnit.SECONDS),
                            "Worker must enter doInBackground before cancel");
                    assertTrue(dialogOpened.await(WORKER_WAIT_SEC, TimeUnit.SECONDS),
                            "DialogProgress must open before cancel");

                    runOnEdt(() -> {
                        DialogProgress dlg = dlgRef[0];
                        JButton cancelBtn = findButtonByText(dlg, "Cancel");
                        JProgressBar bar = findProgressBar(dlg);
                        assertTrue(cancelBtn != null, "Cancel button must exist");
                        assertTrue(bar != null, "Progress bar must exist");

                        if (trigger == CancelTrigger.BUTTON) {
                            cancelBtn.doClick();
                        } else {
                            dlg.dispatchEvent(new WindowEvent(dlg, WindowEvent.WINDOW_CLOSING));
                        }

                        disposedPrematurely.set(!dlg.isDisplayable() || !dlg.isVisible());
                        cancelBtnEnabledAfter.set(cancelBtn.isEnabled());
                        progressTextAfter.set(bar.getString());
                    });
                } catch (Throwable t) {
                    workerError.compareAndSet(null, t);
                } finally {
                    allowWorkerExit.countDown();
                }
            }, "test-cancel-driver");
            cancelDriver.setDaemon(true);
            cancelDriver.start();

            runOnEdt(() -> {
                DialogProgress dlg = new DialogProgress((Window) null, worker, "Cancel Channel Test");
                dlgRef[0] = dlg;
                dlg.addWindowListener(new WindowAdapter() {
                    @Override
                    public void windowOpened(WindowEvent e) {
                        dialogOpened.countDown();
                    }
                });
                worker.execute();
                dlg.setVisible(true);
                workerExitedBeforeReturn.set(workerExited.get());
            });

            assertTrue(workerFinished.await(WORKER_WAIT_SEC, TimeUnit.SECONDS),
                    "Cancelled worker must finish cleanly for " + dbPath.getFileName());
            cancelDriver.join(TimeUnit.SECONDS.toMillis(WORKER_WAIT_SEC));

            assertTrue(workerError.get() == null,
                    "Worker must not fail on cancel (" + dbPath.getFileName() + "): " + workerError.get());
            assertTrue(!disposedPrematurely.get(),
                    "DialogProgress must wait for state=DONE instead of disposing on cancel (" + trigger + ")");
            assertTrue(!cancelBtnEnabledAfter.get(),
                    "Cancel button must be disabled while cancelling (" + trigger + ")");
            assertEquals(CANCELLING_LABEL, progressTextAfter.get(),
                    "Progress bar text must switch to Cancelling... (" + trigger + ")");
            assertTrue(!workerSawInterrupt.get(),
                    "Cooperative cancel(false) must not interrupt worker thread (" + trigger + ")");
            assertTrue(workerExitedBeforeReturn.get(),
                    "DialogProgress.setVisible(true) must stay blocked until worker exits (" + trigger + ")");

            // Subsequent loadGame() and scanGames() prove shared CBH/2CBH FileChannels stayed open.
            Game reloaded = db.loadGame(firstGame);
            assertTrue(reloaded != null && reloaded.getRootNode().hasChild(),
                    "loadGame() must succeed after worker cancellation on " + dbPath.getFileName());
            assertEquals("Alpha, Player0", reloaded.getHeader("White"),
                    "Loaded White header must match after cancellation on " + dbPath.getFileName());

            db.scanGames();
            assertEquals(index.size(), db.getIndex().size(),
                    "scanGames() must still read full index after cancellation on " + dbPath.getFileName());
        } finally {
            db.close();
        }
    }

    private static void verifyDoneOrderAllWorkers(Path cbhPath, Path pgnPath) throws Exception {
        ChessDatabase cbhDb = ChessDatabase.openDatabase(cbhPath.toString());
        ChessDatabase pgnDb = ChessDatabase.openDatabase(pgnPath.toString());
        try {
            cbhDb.scanGames();
            pgnDb.scanGames();
            PlayerSummary target = cbhDb.playerFromGame(cbhDb.getIndex().get(0), PlayerSide.WHITE);
            SearchPattern pattern = new SearchPattern();
            pattern.setSearchGameData(true);
            pattern.setWhiteName("Alpha, Player0");

            // 1. PlayerDirectoryWorker
            verifyWorkerDoneOrder("PlayerDirectoryWorker", (opened, doneCb) ->
                    new PlayerDirectoryWorker(cbhDb, null, dir -> doneCb.run()) {
                        @Override
                        protected PlayerDirectory doInBackground() {
                            awaitLatch(opened);
                            return super.doInBackground();
                        }
                    });

            // 2. PlayerReportWorker
            verifyWorkerDoneOrder("PlayerReportWorker", (opened, doneCb) ->
                    new PlayerReportWorker(cbhDb, List.of(target), 20, null, report -> doneCb.run()) {
                        @Override
                        protected PlayerReport doInBackground() throws Exception {
                            awaitLatch(opened);
                            return super.doInBackground();
                        }
                    });

            // 3. ChessScanWorker
            verifyWorkerDoneOrder("ChessScanWorker", (opened, doneCb) ->
                    new ChessScanWorker(cbhDb, list -> doneCb.run()) {
                        @Override
                        protected ArrayList<GameInfo> doInBackground() throws Exception {
                            awaitLatch(opened);
                            return super.doInBackground();
                        }
                    });

            // 4. ChessSearchWorker
            verifyWorkerDoneOrder("ChessSearchWorker", (opened, doneCb) ->
                    new ChessSearchWorker(cbhDb, pattern, list -> doneCb.run()) {
                        @Override
                        protected ArrayList<GameInfo> doInBackground() throws Exception {
                            awaitLatch(opened);
                            return super.doInBackground();
                        }
                    });

            // 5. ChessSaveGameWorker
            Game extraGame = new PgnReader().readGame(
                    "[Event \"SaveOrder\"]\n[Site \"Vienna\"]\n[Date \"2025.06.01\"]\n[Round \"1\"]\n"
                            + "[White \"Gamma, Test\"]\n[Black \"Delta, Test\"]\n[Result \"1/2-1/2\"]\n\n"
                            + "1. d4 d5 1/2-1/2\n");
            verifyWorkerDoneOrder("ChessSaveGameWorker", (opened, doneCb) ->
                    new ChessSaveGameWorker(pgnDb, extraGame, (info, err) -> {
                        assertTrue(err == null && info != null, "Save worker must succeed");
                        doneCb.run();
                    }) {
                        @Override
                        protected GameInfo doInBackground() throws Exception {
                            awaitLatch(opened);
                            return super.doInBackground();
                        }
                    });

            // 6. ChessReplaceGameWorker
            GameInfo firstPgn = pgnDb.getIndex().get(0);
            Game replacement = pgnDb.loadGame(firstPgn);
            replacement.setHeader("Site", "Graz");
            verifyWorkerDoneOrder("ChessReplaceGameWorker", (opened, doneCb) ->
                    new ChessReplaceGameWorker(pgnDb, replacement, firstPgn, result -> {
                        assertEquals("SUCCESS", result, "Replace worker must succeed");
                        doneCb.run();
                    }) {
                        @Override
                        protected String doInBackground() {
                            awaitLatch(opened);
                            return super.doInBackground();
                        }
                    });

            // 7. ChessCreateBookWorker
            Path bookOut = pgnPath.getParent().resolve("done_order_book.bin");
            BookBuildOptions bookOpts = new BookBuildOptions(
                    BookBuildOptions.DepthMode.FIXED_PLIES,
                    BookBuildOptions.DEFAULT_MAX_PLIES,
                    BookBuildOptions.CountFilterMode.DISABLED,
                    BookBuildOptions.DEFAULT_MIN_COUNT,
                    BookBuildOptions.PercentFilterMode.DISABLED,
                    BookBuildOptions.DEFAULT_MIN_PERCENT);
            List<GameInfo> bookGames = new ArrayList<>(pgnDb.getIndex());
            verifyWorkerDoneOrder("ChessCreateBookWorker", (opened, doneCb) ->
                    new ChessCreateBookWorker(pgnDb, bookGames, bookOut, bookOpts, null, result -> {
                        assertTrue(result != null && !result.isCancelled(), "Create book worker must succeed");
                        doneCb.run();
                    }) {
                        @Override
                        protected BookBuildResult doInBackground() throws Exception {
                            awaitLatch(opened);
                            return super.doInBackground();
                        }
                    });
        } finally {
            cbhDb.close();
            pgnDb.close();
        }
    }

    @FunctionalInterface
    private interface WorkerFactory {
        SwingWorker<?, ?> create(CountDownLatch dialogOpened, Runnable onCallback);
    }

    private static void verifyWorkerDoneOrder(String label, WorkerFactory factory) throws Exception {
        CountDownLatch dialogOpened = new CountDownLatch(1);
        CountDownLatch callbackLatch = new CountDownLatch(1);
        AtomicBoolean dialogAliveInCallback = new AtomicBoolean(true);
        DialogProgress[] dlgRef = new DialogProgress[1];

        SwingWorker<?, ?> worker = factory.create(dialogOpened, () -> {
            DialogProgress dlg = dlgRef[0];
            dialogAliveInCallback.set(dlg != null && (dlg.isDisplayable() || dlg.isVisible()));
            callbackLatch.countDown();
        });

        runOnEdt(() -> {
            DialogProgress dlg = new DialogProgress((Window) null, worker, label);
            dlgRef[0] = dlg;
            dlg.addWindowListener(new WindowAdapter() {
                @Override
                public void windowOpened(WindowEvent e) {
                    dialogOpened.countDown();
                }
            });
            worker.execute();
            dlg.setVisible(true);
        });

        assertTrue(callbackLatch.await(WORKER_WAIT_SEC, TimeUnit.SECONDS),
                label + ": completion callback must run");
        assertTrue(!dialogAliveInCallback.get(),
                label + ": DialogProgress must be disposed BEFORE completion callback runs");
    }

    private static void verifyAlreadyDoneNoHang() throws Exception {
        // Case A: worker already finished before DialogProgress construction.
        SwingWorker<Void, Void> finishedBeforeCtor = new SwingWorker<>() {
            @Override
            protected Void doInBackground() {
                return null;
            }
        };
        finishedBeforeCtor.execute();
        finishedBeforeCtor.get(WORKER_WAIT_SEC, TimeUnit.SECONDS);
        flushEdt();

        assertAlreadyDoneReturnsFast(finishedBeforeCtor, "already-done before bindWorker");

        // Case B: DialogProgress constructed first, worker finishes before setVisible(true).
        SwingWorker<Void, Void> finishedBeforeShow = new SwingWorker<>() {
            @Override
            protected Void doInBackground() {
                return null;
            }
        };
        DialogProgress[] dlgRef = new DialogProgress[1];
        runOnEdt(() -> dlgRef[0] = new DialogProgress((Window) null, finishedBeforeShow, "Pre-show Done"));
        finishedBeforeShow.execute();
        finishedBeforeShow.get(WORKER_WAIT_SEC, TimeUnit.SECONDS);
        flushEdt();

        AtomicBoolean hung = new AtomicBoolean(false);
        runOnEdt(() -> {
            DialogProgress dlg = dlgRef[0];
            Timer guard = new Timer(HANG_GUARD_MS, e -> {
                hung.set(true);
                dlg.dispose();
            });
            guard.setRepeats(false);
            guard.start();
            try {
                dlg.setVisible(true);
            } finally {
                guard.stop();
            }
            assertTrue(!dlg.isDisplayable(), "Pre-show done dialog must be disposed");
        });
        assertTrue(!hung.get(), "DialogProgress.setVisible(true) hung when worker finished before show");
    }

    private static void assertAlreadyDoneReturnsFast(SwingWorker<?, ?> doneWorker, String label) throws Exception {
        AtomicBoolean hung = new AtomicBoolean(false);
        runOnEdt(() -> {
            DialogProgress dlg = new DialogProgress((Window) null, doneWorker, label);
            Timer guard = new Timer(HANG_GUARD_MS, e -> {
                hung.set(true);
                dlg.dispose();
            });
            guard.setRepeats(false);
            guard.start();
            try {
                dlg.setVisible(true);
            } finally {
                guard.stop();
            }
            assertTrue(!dlg.isDisplayable(), label + ": dialog must be disposed");
        });
        assertTrue(!hung.get(), label + ": DialogProgress.setVisible(true) hung on already-done worker");
    }

    private static void verifyCancelPollFrequency(Path tempDir) throws IOException {
        Path pgnPath = tempDir.resolve("poll_600.pgn");
        StringBuilder sb = new StringBuilder(POLL_TEST_GAME_COUNT * 128);
        for (int i = 0; i < POLL_TEST_GAME_COUNT; i++) {
            sb.append("[Event \"PollCup\"]\n[Site \"Berlin\"]\n[Date \"2025.01.01\"]\n")
                    .append("[Round \"").append(i + 1).append("\"]\n")
                    .append("[White \"WhitePlayer_").append(i).append("\"]\n")
                    .append("[Black \"BlackPlayer_").append(i).append("\"]\n")
                    .append("[Result \"1-0\"]\n[WhiteElo \"2100\"]\n[BlackElo \"2000\"]\n\n")
                    .append("1. e4 e5 2. Nf3 Nc6 1-0\n\n");
        }
        Files.writeString(pgnPath, sb.toString(), StandardCharsets.UTF_8);

        Path scidPath = tempDir.resolve("poll_600.si5");
        Path cbhPath = tempDir.resolve("poll_600.cbh");
        Path twoCbhPath = tempDir.resolve("poll_600.2cbh");

        PgnChessDatabase seedPgn = new PgnChessDatabase(pgnPath.toString());
        try {
            seedPgn.scanGames();
            List<GameInfo> sourceGames = seedPgn.getIndex();
            assertEquals(POLL_TEST_GAME_COUNT, sourceGames.size(), "PGN poll fixture size");

            // 1. PlayerDirectoryScanner.scanByNames (must poll every <= 256 games)
            AtomicInteger scannerPolls = new AtomicInteger();
            PlayerDirectory cancelledNames = PlayerDirectoryScanner.scanByNames(
                    sourceGames, 1L, cancelOnPoll(scannerPolls, MIN_CANCEL_POLLS));
            assertTrue(scannerPolls.get() >= MIN_CANCEL_POLLS,
                    "PlayerDirectoryScanner.scanByNames must poll cancel every <= 256 games, got " + scannerPolls.get());
            assertTrue(cancelledNames.getAll().isEmpty(),
                    "Cancelled PlayerDirectoryScanner.scanByNames must return empty directory");

            importSeedDb(seedPgn, sourceGames, scidPath);
            importSeedDb(seedPgn, sourceGames, cbhPath);
            importSeedDb(seedPgn, sourceGames, twoCbhPath);
        } finally {
            seedPgn.close();
        }

        SearchPattern headerPattern = new SearchPattern();
        headerPattern.setSearchGameData(true);
        headerPattern.setEvent("PollCup");

        Board afterE4 = new Board(true);
        afterE4.apply(new Move("e2e4"));
        SearchPattern posPattern = new SearchPattern();
        posPattern.setSearchPosition(true);
        posPattern.setSearchBoard(afterE4);

        // 2. Audit fresh instances of all 4 DB formats (initial index empty for T43-safe scanGames check)
        verifyDbLoopPolls("PGN", pgnPath, headerPattern, posPattern);
        verifyDbLoopPolls("SCID5", scidPath, headerPattern, posPattern);
        verifyDbLoopPolls("CBH", cbhPath, headerPattern, posPattern);
        verifyDbLoopPolls("2CBH", twoCbhPath, headerPattern, posPattern);

        // 3. SCID5 forEachOpeningMove (uses PHASE1_CANCEL_STRIDE)
        ChessDatabase scidDb = ChessDatabase.openDatabase(scidPath.toString());
        try {
            scidDb.scanGames();
            AtomicInteger bookPolls = new AtomicInteger();
            int bookProcessed = scidDb.forEachOpeningMove(
                    scidDb.getIndex(), 10, (z, m, r, e) -> { }, cancelOnPoll(bookPolls, MIN_CANCEL_POLLS));
            assertTrue(bookPolls.get() >= MIN_CANCEL_POLLS && bookProcessed < POLL_TEST_GAME_COUNT,
                    "SCID5 forEachOpeningMove must poll cancel every <= 256 games (polls="
                            + bookPolls.get() + ", processed=" + bookProcessed + ")");
        } finally {
            scidDb.close();
        }
    }

    private static void importSeedDb(ChessDatabase source,
                                     List<GameInfo> games,
                                     Path targetPath) throws IOException {
        ChessDatabase target = ChessDatabase.createDatabase(targetPath.toString());
        try {
            target.importGames(source, games, null);
        } finally {
            target.close();
        }
    }

    private static void verifyDbLoopPolls(String label,
                                          Path dbPath,
                                          SearchPattern headerPattern,
                                          SearchPattern posPattern) throws IOException {
        ChessDatabase db = ChessDatabase.openDatabase(dbPath.toString());
        try {
            AtomicInteger scanPolls = new AtomicInteger();
            db.scanGames(cancelOnPoll(scanPolls, MIN_CANCEL_POLLS));
            assertTrue(scanPolls.get() >= MIN_CANCEL_POLLS && db.getIndex().size() < POLL_TEST_GAME_COUNT,
                    label + ".scanGames must poll cancel every <= 256 games (polls="
                            + scanPolls.get() + ", scanned=" + db.getIndex().size() + ")");

            // Full scan before testing scanPlayers, forEachGame, and search.
            db.scanGames();
            List<GameInfo> fullIndex = db.getIndex();
            assertEquals(POLL_TEST_GAME_COUNT, fullIndex.size(), label + " full rescan count");

            AtomicInteger playerPolls = new AtomicInteger();
            PlayerDirectory dir = db.scanPlayers(cancelOnPoll(playerPolls, MIN_CANCEL_POLLS));
            assertTrue(playerPolls.get() >= MIN_CANCEL_POLLS,
                    label + ".scanPlayers must poll cancel every <= 256 games, got " + playerPolls.get());
            assertTrue(dir.getAll().isEmpty(),
                    label + ".scanPlayers must abort with empty directory on cancel");

            AtomicInteger forEachPolls = new AtomicInteger();
            AtomicInteger visited = new AtomicInteger();
            db.forEachGame(fullIndex, (info, game) -> visited.incrementAndGet(),
                    cancelOnPoll(forEachPolls, MIN_CANCEL_POLLS));
            assertTrue(forEachPolls.get() >= MIN_CANCEL_POLLS && visited.get() < POLL_TEST_GAME_COUNT,
                    label + ".forEachGame must poll cancel every <= 256 games, got " + forEachPolls.get());

            db.resetSearch();
            AtomicInteger headerPolls = new AtomicInteger();
            db.search(headerPattern, cancelOnPoll(headerPolls, MIN_CANCEL_POLLS));
            assertTrue(headerPolls.get() >= MIN_CANCEL_POLLS && db.getSearchResults().size() < POLL_TEST_GAME_COUNT,
                    label + ".search(header) must poll cancel every <= 256 games (polls="
                            + headerPolls.get() + ", hits=" + db.getSearchResults().size() + ")");

            db.resetSearch();
            AtomicInteger posPolls = new AtomicInteger();
            db.search(posPattern, cancelOnPoll(posPolls, MIN_CANCEL_POLLS));
            assertTrue(posPolls.get() >= MIN_CANCEL_POLLS && db.getSearchResults().size() < POLL_TEST_GAME_COUNT,
                    label + ".search(position) must poll cancel every <= 256 games (polls="
                            + posPolls.get() + ", hits=" + db.getSearchResults().size() + ")");
        } finally {
            db.close();
        }
    }

    private static ProgressListener cancelOnPoll(AtomicInteger pollCounter, int cancelAtPoll) {
        return new ProgressListener() {
            @Override
            public void onProgress(int percent) {
            }

            @Override
            public boolean isCancelled() {
                return pollCounter.incrementAndGet() >= cancelAtPoll;
            }
        };
    }

    private static void awaitLatch(CountDownLatch latch) {
        try {
            latch.await(WORKER_WAIT_SEC, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static JProgressBar findProgressBar(Container root) {
        for (Component comp : root.getComponents()) {
            if (comp instanceof JProgressBar bar) {
                return bar;
            }
            if (comp instanceof Container child) {
                JProgressBar found = findProgressBar(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static void assertMutedColor(Container root, String phase) {
        JLabel mutedLbl = findLabelWithText(root, "Games");
        assertTrue(mutedLbl != null, phase + ": muted KPI title 'Games' not found");

        Color actual = mutedLbl.getForeground();
        Color expected = UIManager.getColor(UI_DISABLED_FG_KEY);
        Color normalFg = UIManager.getColor(UI_LABEL_FG_KEY);

        assertTrue(expected != null, phase + ": LaF must define Label.disabledForeground");
        assertTrue(!(actual instanceof UIResource),
                phase + ": muted label foreground must not be a UIResource");
        assertEquals(expected.getRGB(), actual.getRGB(),
                phase + ": muted label foreground must match Label.disabledForeground");
        if (normalFg != null && normalFg.getRGB() != expected.getRGB()) {
            assertTrue(actual.getRGB() != normalFg.getRGB(),
                    phase + ": muted label foreground must not be clobbered to Label.foreground");
        }
    }

    private static JLabel findLabelWithText(Container root, String text) {
        for (Component comp : root.getComponents()) {
            if (comp instanceof JLabel lbl && text.equals(lbl.getText())) {
                return lbl;
            }
            if (comp instanceof Container child) {
                JLabel found = findLabelWithText(child, text);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static JButton findButtonByText(Container root, String text) {
        for (Component comp : root.getComponents()) {
            if (comp instanceof JButton btn && text.equals(btn.getText())) {
                return btn;
            }
            if (comp instanceof Container child) {
                JButton found = findButtonByText(child, text);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static Object fieldValue(Object target, String name) {
        try {
            Field f = target.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(target);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Cannot read field " + name, e);
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Frame_PlayerReport> openFramesOf(Controller_Report controller) throws Exception {
        Field field = Controller_Report.class.getDeclaredField("openFrames");
        field.setAccessible(true);
        return (List<Frame_PlayerReport>) field.get(controller);
    }

    private static void disposeIfAlive(Frame_PlayerReport frame) {
        if (frame != null && frame.isDisplayable()) {
            frame.dispose();
        }
    }

    private static void deleteDir(Path dir) {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        try (var stream = Files.walk(dir)) {
            stream.sorted((a, b) -> b.compareTo(a)).forEach(p -> {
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
            throw new AssertionError(msg + " | expected=" + expected + " actual=" + actual);
        }
    }
}
