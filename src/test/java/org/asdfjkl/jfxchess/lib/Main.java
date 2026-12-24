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

import org.asdfjkl.jfxchess.gui.TabEngineMismatchTest;
import org.asdfjkl.jfxchess.gui.TestFileDropTarget;
import org.asdfjkl.jfxchess.gui.TestGuiAndEngineRegressions;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

public class Main {

    public static void main(String[] args) {

        if (args.length == 0) {
            boolean success = runAllTests();
            if (!success) {
                System.exit(1);
            }
            return;
        }

        boolean runAll = false;
        boolean runFast = false;
        boolean runLogic = false;
        boolean runPgn = false;
        boolean runSession = false;
        boolean runScid = false;
        boolean runCbh = false;
        boolean runGuiWindow = false;
        boolean runPerft = false;
        boolean hasOption = false;

        for (String arg : args) {
            if ("--help".equals(arg) || "-h".equals(arg) || "help".equals(arg)) {
                printHelp();
                return;
            } else if ("--all-tests".equals(arg) || "--all".equals(arg) || "run-all-tests".equals(arg)) {
                runAll = true;
                hasOption = true;
            } else if ("--fast-tests".equals(arg) || "--build-tests".equals(arg)) {
                runFast = true;
                hasOption = true;
            } else if ("--logic-tests".equals(arg) || "--logic".equals(arg)) {
                runLogic = true;
                hasOption = true;
            } else if ("--pgn-tests".equals(arg) || "--pgn".equals(arg)) {
                runPgn = true;
                hasOption = true;
            } else if ("--run-session-tests".equals(arg) || "--session-tests".equals(arg) || "--session".equals(arg)) {
                runSession = true;
                hasOption = true;
            } else if ("--scid-tests".equals(arg) || "--scid".equals(arg) || "--scid5-tests".equals(arg)) {
                runScid = true;
                hasOption = true;
            } else if ("--cbh-tests".equals(arg) || "--cbh".equals(arg)) {
                runCbh = true;
                hasOption = true;
            } else if ("--gui-window-tests".equals(arg)) {
                runGuiWindow = true;
                hasOption = true;
            } else if ("--perft".equals(arg)) {
                runPerft = true;
                hasOption = true;
            }
        }

        if (hasOption) {
            boolean includeLogic = runAll || runFast || runLogic;
            boolean includePgn = runAll || runFast || runPgn;
            boolean includeSession = runAll || runFast || runSession;
            boolean includeScid = runAll || runFast || runScid;
            boolean includeCbh = runAll || runFast || runCbh;
            boolean includeGuiWindow = runAll || runGuiWindow;
            boolean includePerft = runAll || runPerft;

            Map<String, Runnable> selectedTests = collectTests(
                    includeLogic, includePgn, includeSession,
                    includeScid, includeCbh, includeGuiWindow, includePerft
            );

            String suiteName = formatSuiteName(
                    runAll, runFast, runLogic, runPgn,
                    runSession, runScid, runCbh, runGuiWindow, runPerft
            );

            boolean success = runTests(suiteName, selectedTests);
            System.exit(success ? 0 : 1);
        }

        // Legacy single-test argument triggers or PGN file dump
        String firstArg = args[0];
        if (runSingleNamedTest(firstArg)) {
            System.exit(0);
        }

        boolean printOutput = !(args.length > 1 && "noout".equals(args[1]));
        processPgnFile(firstArg, printOutput);
    }

    public static void printHelp() {
        System.out.println("Usage:");
        System.out.println("  java -cp ... org.asdfjkl.jfxchess.lib.Main [OPTIONS]");
        System.out.println("  java -cp ... org.asdfjkl.jfxchess.lib.Main <pgn-file> [noout]");
        System.out.println();
        System.out.println("Options:");
        System.out.println("  (no parameters)      Run all tests");
        System.out.println("  --fast-tests         Run full build-gate regression suite (excludes deep Perft & visible-window restore)");
        System.out.println("  --all-tests          Run all tests (logic, pgn, session, scid5, cbh, gui-window, deep perft)");
        System.out.println("  --logic-tests        Run core logic, fast Perft, SAN, Zobrist, tree, search, HTML tests");
        System.out.println("  --pgn-tests          Run PGN and board-markup persistence tests");
        System.out.println("  --run-session-tests  Run session, workspace, engine, book, report, and GUI tests");
        System.out.println("  --scid-tests         Run SCID5 database tests");
        System.out.println("  --cbh-tests          Run CBH and 2CBH database tests");
        System.out.println("  --gui-window-tests   Run visible-window layout restore tests");
        System.out.println("  --perft              Run deep Perft move generation suite (slow)");
        System.out.println("  --help, -h           Display this help message and exit");
    }

    public static boolean runAllTests() {
        Map<String, Runnable> tests = collectTests(true, true, true, true, true, true, true);
        return runTests("All Tests", tests);
    }

    // Single source of truth for all test suite registrations.
    static Map<String, Runnable> collectTests(boolean includeLogic,
                                              boolean includePgn,
                                              boolean includeSession,
                                              boolean includeScid,
                                              boolean includeCbh,
                                              boolean includeGuiWindow,
                                              boolean includePerft) {
        TestCases cases = new TestCases();
        Map<String, Runnable> tests = new LinkedHashMap<>();

        if (includeLogic) {
            tests.put("fenTest", cases::fenTest);
            tests.put("runBitSetTest", cases::runBitSetTest);
            tests.put("runSanTest", cases::runSanTest);
            tests.put("targetedSanDisambiguationTest", cases::targetedSanDisambiguationTest);
            tests.put("sanResolverRobustnessAndNeverCrashTest", cases::sanResolverRobustnessAndNeverCrashTest);
            tests.put("runZobristTest", cases::runZobristTest);
            tests.put("gameTreeVariationManipulationTest", cases::gameTreeVariationManipulationTest);
            tests.put("uciPositionGenerationCustomFenTest", cases::uciPositionGenerationCustomFenTest);
            tests.put("coreRulesAndSearchSuite", TestCoreRulesAndSearch::runAll);
        }

        if (includePgn) {
            tests.put("runPgnPrintTest", cases::runPgnPrintTest);
            tests.put("readGamesByStringTest", cases::readGamesByStringTest);
            tests.put("pgnReadGameTest", cases::pgnReadGameTest);
            tests.put("pgnReadMiddleGTest", cases::pgnReadMiddleGTest);
            tests.put("pgnScanTest", cases::pgnScanTest);
            tests.put("pgnReadSingleEntryTestOpenClose", cases::pgnReadSingleEntryTestOpenClose);
            tests.put("pgnReadSingleEntryTestSeekWithinRAF", cases::pgnReadSingleEntryTestSeekWithinRAF);
            tests.put("pgnReadAllMillBaseTest", cases::pgnReadAllMillBaseTest);
            tests.put("runPosHashTest", cases::runPosHashTest);
            tests.put("pgnMoveAmbiguityUTFTest", cases::pgnMoveAmbiguityUTFTest);
            tests.put("pgnMiddleGReadWriteCompareTest", cases::pgnMiddleGReadWriteCompareTest);
            tests.put("pgnGameInfoSurnameExtractionTest", cases::pgnGameInfoSurnameExtractionTest);
            tests.put("corruptedPgnSafeRecoveryTest", cases::corruptedPgnSafeRecoveryTest);
            tests.put("boardMarkupPersistenceTest", TestBoardMarkupPersistence::runAll);
        }

        if (includeScid) {
            tests.put("scid5ReadSampleDatabaseIndexTest", cases::scid5ReadSampleDatabaseIndexTest);
            tests.put("scid5LoadGamesTest", cases::scid5LoadGamesTest);
            tests.put("scid5RoundTripEncodeDecodeTest", cases::scid5RoundTripEncodeDecodeTest);
            tests.put("scid5WriteOperationsTest", cases::scid5WriteOperationsTest);
            tests.put("scid5SearchTest", cases::scid5SearchTest);
            tests.put("scid5BufferedSearchTest", cases::scid5BufferedSearchTest);
            tests.put("databaseImportGamesTest", cases::databaseImportGamesTest);
        }

        if (includeSession) {
            tests.put("workspaceSessionIsolationTest", cases::workspaceSessionIsolationTest);
            tests.put("pgnDocumentSessionSynchronizationTest", cases::pgnDocumentSessionSynchronizationTest);
            tests.put("workspaceCrossSessionSyncAndStaleTest", cases::workspaceCrossSessionSyncAndStaleTest);
            tests.put("chessDatabaseSessionSynchronizationTest", cases::chessDatabaseSessionSynchronizationTest);
            tests.put("databaseLifecycleAndPersistenceTest", cases::databaseLifecycleAndPersistenceTest);
            tests.put("browserTabBehaviorTest", cases::browserTabBehaviorTest);
            tests.put("databaseMenuActionStateTest", cases::databaseMenuActionStateTest);
            tests.put("databaseSidebarBehaviorTest", cases::databaseSidebarBehaviorTest);
            tests.put("databaseExportAndMultiSelectTest", cases::databaseExportAndMultiSelectTest);
            tests.put("databaseSequentialNavigationTest", cases::databaseSequentialNavigationTest);
            tests.put("databasePositionSearchTest", SearchPositionTest::runAll);
            tests.put("liveViewUiBehaviorTest", cases::liveViewUiBehaviorTest);
            tests.put("bookSanDisplayTest", cases::bookSanDisplayTest);
            tests.put("highDpiScaleSplitTest", cases::highDpiScaleSplitTest);
            tests.put("wdlRendererTest", cases::wdlRendererTest);
            tests.put("bookViewLayoutTest", cases::bookViewLayoutTest);
            tests.put("tabBarScalingAndIconTest", cases::tabBarScalingAndIconTest);
            tests.put("splashAssetPackagingTest", cases::splashAssetPackagingTest);
            tests.put("versionSyncTest", cases::versionSyncTest);
            tests.put("fileChooserDoubleClickTest", cases::fileChooserDoubleClickTest);
            tests.put("polyglotExtBookBuilderTest", cases::polyglotExtBookBuilderTest);
            tests.put("playerReportTestSuite", TestPlayerReport::runAll);
            tests.put("tabEngineMismatchTest", TabEngineMismatchTest::runAll);
            tests.put("fileDropTargetTest", TestFileDropTarget::runAll);
            tests.put("guiAndEngineRegressionsSuite", TestGuiAndEngineRegressions::runAll);
        }

        if (includeCbh) {
            tests.put("syntheticCbhStandardAndFeaturesTest", TestCbhSupport::syntheticCbhStandardAndFeaturesTest);
            tests.put("syntheticTwoCbhAnd2LidEdgeCasesTest", TestCbhSupport::syntheticTwoCbhAnd2LidEdgeCasesTest);
            tests.put("syntheticCbhAndTwoCbhToScid5RoundTripTest", TestCbhSupport::syntheticCbhAndTwoCbhToScid5RoundTripTest);
            tests.put("readOnlyGuiGuardsAndWorkspaceTest", TestCbhSupport::readOnlyGuiGuardsAndWorkspaceTest);
            tests.put("cbhWriteOperationsAndRoundTripTest", TestCbhSupport::cbhWriteOperationsAndRoundTripTest);
            tests.put("twoCbhWriteOperationsAndRoundTripTest", TestCbhSupport::twoCbhWriteOperationsAndRoundTripTest);
            tests.put("cbhAndTwoCbhCrossFormatImportTest", TestCbhSupport::cbhAndTwoCbhCrossFormatImportTest);
            tests.put("cbhAndTwoCbhWorkspaceSessionSyncTest", TestCbhSupport::cbhAndTwoCbhWorkspaceSessionSyncTest);
        }

        if (includeGuiWindow) {
            tests.put("gameTabLayoutRestoreTest", cases::gameTabLayoutRestoreTest);
        }

        if (includePerft) {
            tests.put("runPerfT", cases::runPerfT);
        }

        return tests;
    }

    private static String formatSuiteName(boolean runAll,
                                          boolean runFast,
                                          boolean runLogic,
                                          boolean runPgn,
                                          boolean runSession,
                                          boolean runScid,
                                          boolean runCbh,
                                          boolean runGuiWindow,
                                          boolean runPerft) {
        if (runAll) {
            return "All Tests";
        }
        if (runFast) {
            return "Fast Build Regression Tests";
        }
        ArrayList<String> parts = new ArrayList<>();
        if (runLogic) {
            parts.add("Logic Tests");
        }
        if (runPgn) {
            parts.add("PGN Tests");
        }
        if (runSession) {
            parts.add("Session Tests");
        }
        if (runScid) {
            parts.add("SCID5 Tests");
        }
        if (runCbh) {
            parts.add("CBH/2CBH Tests");
        }
        if (runGuiWindow) {
            parts.add("GUI Window Tests");
        }
        if (runPerft) {
            parts.add("Perft Tests");
        }
        return String.join(", ", parts);
    }

    private static boolean runSingleNamedTest(String name) {
        TestCases cases = new TestCases();
        switch (name) {
            case "database-lifecycle-test" -> cases.databaseLifecycleAndPersistenceTest();
            case "workspace-session-isolation-test" -> cases.workspaceSessionIsolationTest();
            case "pgn-document-session-synchronization-test" -> cases.pgnDocumentSessionSynchronizationTest();
            case "chess-database-test" -> cases.chessDatabaseSessionSynchronizationTest();
            case "pgn-game-info-surname-test" -> cases.pgnGameInfoSurnameExtractionTest();
            case "browser-tab-behavior-test" -> cases.browserTabBehaviorTest();
            case "database-menu-action-state-test" -> cases.databaseMenuActionStateTest();
            case "database-sidebar-test" -> cases.databaseSidebarBehaviorTest();
            case "database-export-multiselect-test" -> cases.databaseExportAndMultiSelectTest();
            case "game-tab-layout-restore-test" -> cases.gameTabLayoutRestoreTest();
            case "game-tree-variation-test" -> cases.gameTreeVariationManipulationTest();
            case "workspace-cross-session-sync-test" -> cases.workspaceCrossSessionSyncAndStaleTest();
            case "database-sequential-nav-test" -> cases.databaseSequentialNavigationTest();
            case "database-position-search-test" -> SearchPositionTest.runAll();
            case "uci-position-custom-fen-test" -> cases.uciPositionGenerationCustomFenTest();
            case "targeted-san-test" -> cases.targetedSanDisambiguationTest();
            case "san-robustness-test" -> cases.sanResolverRobustnessAndNeverCrashTest();
            case "corrupted-pgn-test" -> cases.corruptedPgnSafeRecoveryTest();
            case "database-import-games-test" -> cases.databaseImportGamesTest();
            case "cbh-tests" -> TestCbhSupport.runAll();
            case "book-san-test" -> cases.bookSanDisplayTest();
            case "high-dpi-scale-split-test" -> cases.highDpiScaleSplitTest();
            case "wdl-renderer-test" -> cases.wdlRendererTest();
            case "book-view-layout-test" -> cases.bookViewLayoutTest();
            case "tab-bar-scaling-test" -> cases.tabBarScalingAndIconTest();
            case "splash-asset-packaging-test" -> cases.splashAssetPackagingTest();
            case "version-sync-test" -> cases.versionSyncTest();
            case "scid5-buffered-search-test" -> cases.scid5BufferedSearchTest();
            case "liveview-ui-behavior-test" -> cases.liveViewUiBehaviorTest();
            case "file-chooser-double-click-test" -> cases.fileChooserDoubleClickTest();
            case "polyglot-ext-book-builder-test" -> cases.polyglotExtBookBuilderTest();
            case "player-report-test" -> TestPlayerReport.runAll();
            case "board-markup-persistence-test" -> TestBoardMarkupPersistence.runAll();
            case "tab-engine-mismatch-test" -> TabEngineMismatchTest.runAll();
            case "core-rules-search-test" -> TestCoreRulesAndSearch.runAll();
            case "file-drop-target-test" -> TestFileDropTarget.runAll();
            case "gui-engine-regressions-test" -> TestGuiAndEngineRegressions.runAll();
            default -> {
                return false;
            }
        }
        return true;
    }

    public static boolean runTests(String suiteName, Map<String, Runnable> tests) {
        System.out.println("================================================================================");
        System.out.println("               JFXChess Library - Test Suite: " + suiteName);
        System.out.println("================================================================================");

        int total = tests.size();
        int passed = 0;
        int failed = 0;
        long totalStartTime = System.currentTimeMillis();
        Map<String, String> results = new LinkedHashMap<>();

        int current = 0;
        for (Map.Entry<String, Runnable> entry : tests.entrySet()) {
            current++;
            String testName = entry.getKey();
            Runnable testMethod = entry.getValue();

            System.out.println(String.format("\n[%d/%d] RUNNING: %s", current, total, testName));
            System.out.println("--------------------------------------------------------------------------------");
            long start = System.currentTimeMillis();
            try {
                testMethod.run();
                long elapsed = System.currentTimeMillis() - start;
                passed++;
                results.put(testName, String.format("pass (%d ms)", elapsed));
                System.out.println(String.format("--> %s: pass (%d ms)", testName, elapsed));
            } catch (Throwable t) {
                long elapsed = System.currentTimeMillis() - start;
                failed++;
                results.put(testName, String.format("FAIL: %s (%d ms)", t.getMessage(), elapsed));
                System.err.println(String.format("--> %s: FAIL (%d ms)", testName, elapsed));
                t.printStackTrace();
            }
        }

        long totalElapsed = System.currentTimeMillis() - totalStartTime;

        System.out.println("\n================================================================================");
        System.out.println("                              TEST EXECUTION REPORT                             ");
        System.out.println("================================================================================");
        for (Map.Entry<String, String> res : results.entrySet()) {
            System.out.println(String.format(" - %-42s : %s", res.getKey(), res.getValue()));
        }
        System.out.println("--------------------------------------------------------------------------------");
        System.out.println(String.format(" Total Tests : %d", total));
        System.out.println(String.format(" pass        : %d", passed));
        System.out.println(String.format(" FAIL        : %d", failed));
        System.out.println(String.format(" Total Time  : %.2f s", totalElapsed / 1000.0));
        System.out.println("================================================================================");

        return failed == 0;
    }

    private static void processPgnFile(String filename, boolean printOutput) {
        try {
            PgnChessDatabase db = new PgnChessDatabase();
            db.open(filename);
            db.scanGames();
            PgnPrinter printer = new PgnPrinter();
            ArrayList<GameInfo> index = db.getIndex();
            for (int i = 0; i < index.size(); i++) {
                try {
                    Game g = db.loadGame(index.get(i));
                    if (printOutput) {
                        System.out.println(printer.printGame(g));
                        System.out.println("\n");
                    }
                } catch (IOException e) {
                    System.out.println("error reading: " + filename);
                    System.out.println("game nr......: " + i);
                    e.printStackTrace();
                }
            }
        } catch (IOException e) {
            System.out.println("error opening database: " + filename);
            e.printStackTrace();
        }
    }
}
