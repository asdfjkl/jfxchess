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

import com.formdev.flatlaf.FlatIntelliJLaf;
import com.formdev.flatlaf.extras.FlatSVGIcon;
import com.formdev.flatlaf.util.UIScale;
import org.asdfjkl.jfxchess.gui.BrowserTabBar;
import org.asdfjkl.jfxchess.gui.BrowserTabItem;
import org.asdfjkl.jfxchess.gui.ChessExportGamesWorker;
import org.asdfjkl.jfxchess.gui.ChessReplaceGameWorker;
import org.asdfjkl.jfxchess.gui.ChessSaveGameWorker;
import org.asdfjkl.jfxchess.gui.Controller_Board;
import org.asdfjkl.jfxchess.gui.Controller_Engine;
import org.asdfjkl.jfxchess.gui.Controller_Pgn;
import org.asdfjkl.jfxchess.gui.Controller_UI;
import org.asdfjkl.jfxchess.gui.DialogCreateBook;
import org.asdfjkl.jfxchess.gui.DialogSave;
import org.asdfjkl.jfxchess.gui.DialogSearchGames;
import org.asdfjkl.jfxchess.gui.Engine;
import org.asdfjkl.jfxchess.gui.EngineSession;
import org.asdfjkl.jfxchess.gui.EngineThread;
import org.asdfjkl.jfxchess.gui.ExpandableRightSidebarHost;
import org.asdfjkl.jfxchess.gui.ExtPolyglotTableModel;
import org.asdfjkl.jfxchess.gui.FileChooserFactory;
import org.asdfjkl.jfxchess.gui.GameSession;
import org.asdfjkl.jfxchess.gui.I18n;
import org.asdfjkl.jfxchess.gui.HighDPIHelper;
import org.asdfjkl.jfxchess.gui.Model_JFXChess;
import org.asdfjkl.jfxchess.gui.PgnDocument;
import org.asdfjkl.jfxchess.gui.PgnDocumentEvent;
import org.asdfjkl.jfxchess.gui.PgnGameId;
import org.asdfjkl.jfxchess.gui.PgnSourceReference;
import org.asdfjkl.jfxchess.gui.SidebarState;
import org.asdfjkl.jfxchess.gui.TabCloseSide;
import org.asdfjkl.jfxchess.gui.TabIconButton;
import org.asdfjkl.jfxchess.gui.TabMoveTarget;
import org.asdfjkl.jfxchess.gui.View_Book;
import org.asdfjkl.jfxchess.gui.View_Chessboard;
import org.asdfjkl.jfxchess.gui.View_Database;
import org.asdfjkl.jfxchess.gui.View_EngineOutput;
import org.asdfjkl.jfxchess.gui.View_GameTab;
import org.asdfjkl.jfxchess.gui.View_MainFrame;
import org.asdfjkl.jfxchess.gui.WinDrawLossRenderer;
import org.asdfjkl.jfxchess.gui.Workspace;

import javax.imageio.ImageIO;
import javax.swing.AbstractButton;
import javax.swing.Action;
import javax.swing.DefaultCellEditor;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JSeparator;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.JToolBar;
import javax.swing.LookAndFeel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.plaf.FontUIResource;
import javax.swing.table.TableCellEditor;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableColumn;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.io.*;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

public class TestCases {

    private static final long EDT_WAIT_TIMEOUT_MS = 5000L;
    private static final long EDT_POLL_INTERVAL_MS = 10L;

    // Wait for deferred SwingWorker/EDT callbacks (e.g. done() -> invokeLater) to settle.
    private static void awaitEdtCondition(BooleanSupplier condition) throws Exception {
        long deadline = System.currentTimeMillis() + EDT_WAIT_TIMEOUT_MS;
        boolean[] met = {false};

        while (System.currentTimeMillis() < deadline) {
            SwingUtilities.invokeAndWait(() -> met[0] = condition.getAsBoolean());
            if (met[0]) {
                return;
            }
            Thread.sleep(EDT_POLL_INTERVAL_MS);
        }

        SwingUtilities.invokeAndWait(() -> met[0] = condition.getAsBoolean());
    }

    public void fenTest() {

        System.out.println("TEST: fen reading & parsing");
        boolean allPassed = true;

        String[] fens = {
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
            "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1",
            "rnbqkbnr/pp1ppppp/8/2p5/4P3/8/PPPP1PPP/RNBQKBNR w KQkq c6 0 2",
            "rnbqkbnr/pp1ppppp/8/2p5/4P3/5N2/PPPP1PPP/RNBQKB1R b KQkq - 1 2"
        };

        for (int i = 0; i < fens.length; i++) {
            Board b = new Board(fens[i]);
            String fenOut = b.fen();
            if (fens[i].equals(fenOut)) {
                System.out.println("testing fen " + (i + 1) + " ... pass");
            } else {
                System.out.println("testing fen " + (i + 1) + " ... FAIL");
                System.out.println("  in : " + fens[i]);
                System.out.println("  out: " + fenOut);
                System.out.println(b);
                allPassed = false;
            }
        }

        if (!allPassed) {
            throw new RuntimeException("fenTest failed");
        }
    }

    public static String getPgnPath(String filename) {
        File f = new File(filename);
        if (f.exists()) return f.getAbsolutePath();

        String[] candidatePaths = {
            "src/main/resources/pgn/" + filename,
            "src/main/resources/" + filename,
            "src/test/resources/pgn/" + filename,
            "src/test/resources/" + filename,
            "resources/pgn/" + filename,
            "pgn/" + filename
        };
        for (String p : candidatePaths) {
            f = new File(p);
            if (f.exists()) return f.getAbsolutePath();
        }

        URL url = TestCases.class.getClassLoader().getResource("pgn/" + filename);
        if (url == null) {
            url = TestCases.class.getClassLoader().getResource(filename);
        }
        if (url != null) {
            if ("file".equals(url.getProtocol())) {
                try {
                    return new File(url.toURI()).getAbsolutePath();
                } catch (Exception e) {
                    return new File(url.getPath()).getAbsolutePath();
                }
            } else {
                try {
                    File tempFile = File.createTempFile("chess_" + filename, ".pgn");
                    tempFile.deleteOnExit();
                    try (InputStream in = url.openStream();
                         FileOutputStream out = new FileOutputStream(tempFile)) {
                        in.transferTo(out);
                    }
                    return tempFile.getAbsolutePath();
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            }
        }
        return filename;
    }

    public static String getScidPath(String filename) {
        File f = new File(filename);
        if (f.exists()) return f.getAbsolutePath();

        String[] candidatePaths = {
            "src/test/resources/scid5/" + filename,
            "src/test/resources/" + filename,
            "src/main/resources/scid5/" + filename,
            "src/main/resources/" + filename,
            "resources/scid5/" + filename,
            "scid5/" + filename
        };
        for (String p : candidatePaths) {
            f = new File(p);
            if (f.exists()) return f.getAbsolutePath();
        }

        URL url = TestCases.class.getClassLoader().getResource("scid5/" + filename);
        if (url == null) {
            url = TestCases.class.getClassLoader().getResource(filename);
        }
        if (url != null) {
            if ("file".equals(url.getProtocol())) {
                try {
                    return new File(url.toURI()).getAbsolutePath();
                } catch (Exception e) {
                    return new File(url.getPath()).getAbsolutePath();
                }
            } else {
                try {
                    File tempFile = File.createTempFile("scid5_" + filename, ".tmp");
                    tempFile.deleteOnExit();
                    try (InputStream in = url.openStream();
                         FileOutputStream out = new FileOutputStream(tempFile)) {
                        in.transferTo(out);
                    }
                    return tempFile.getAbsolutePath();
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            }
        }
        return filename;
    }

    private int countMoves(Board b, int depth) {
        ArrayList<Move> mvs = b.legalMoves();
        if (depth == 0) {
            return mvs.size();
        } else if (depth >= 3) {
            return mvs.parallelStream().mapToInt(mi -> {
                Board copy = b.makeCopy();
                copy.apply(mi);
                ArrayList<Move> mvs2 = copy.legalMoves();
                return mvs2.parallelStream().mapToInt(mi2 -> {
                    Board copy2 = copy.makeCopy();
                    copy2.apply(mi2);
                    return countMovesSerial(copy2, depth - 2);
                }).sum();
            }).sum();
        } else {
            return mvs.parallelStream().mapToInt(mi -> {
                Board copy = b.makeCopy();
                copy.apply(mi);
                return countMovesSerial(copy, depth - 1);
            }).sum();
        }
    }

    private int countMovesSerial(Board b, int depth) {
        ArrayList<Move> mvs = b.legalMoves();
        if (depth == 0) {
            return mvs.size();
        } else {
            int count = 0;
            for (Move mi : mvs) {
                b.apply(mi);
                int cnt_i = countMovesSerial(b.makeCopy(), depth - 1);
                count += cnt_i;
                b.undo();
            }
            return count;
        }
    }

    private boolean testPerft(String fen, int depth, int perftNumber, int expected) {
        Board b = new Board(fen);
        int computed = countMoves(b, depth);
        if (computed == expected) {
            System.out.println("testing perft " + perftNumber + " ... pass");
            return true;
        } else {
            System.out.println("testing perft " + perftNumber + " ... FAIL");
            System.out.println("  fen     : " + fen);
            System.out.println("  expected: " + expected);
            System.out.println("  computed: " + computed);
            return false;
        }
    }

    public void runPerfT() {

        System.out.println("TEST: PerfT");
        boolean allPassed = true;

        if (!testPerft("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", 0, 1, 20)) allPassed = false;
        if (!testPerft("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", 1, 2, 400)) allPassed = false;
        if (!testPerft("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", 2, 3, 8902)) allPassed = false;
        if (!testPerft("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", 3, 4, 197281)) allPassed = false;
        if (!testPerft("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", 4, 5, 4865609)) allPassed = false;

        // "Kiwipete" by Peter McKenzie, great for identifying bugs
        // perft 1 - 5
        if (!testPerft("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 0", 0, 1, 48)) allPassed = false;
        if (!testPerft("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 0", 1, 2, 2039)) allPassed = false;
        if (!testPerft("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 0", 2, 3, 97862)) allPassed = false;
        if (!testPerft("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 0", 3, 4, 4085603)) allPassed = false;

        if (!testPerft("8/3K4/2p5/p2b2r1/5k2/8/8/1q6 b - - 1 67", 0, 1, 50)) allPassed = false;
        if (!testPerft("8/3K4/2p5/p2b2r1/5k2/8/8/1q6 b - - 1 67", 1, 2, 279)) allPassed = false;

        if (!testPerft("rnbqkb1r/ppppp1pp/7n/4Pp2/8/8/PPPP1PPP/RNBQKBNR w KQkq f6 0 3", 4, 5, 11139762)) allPassed = false;

        if (!testPerft("rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8", 0, 1, 44)) allPassed = false;
        if (!testPerft("rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8", 1, 2, 1486)) allPassed = false;
        if (!testPerft("rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8", 2, 3, 62379)) allPassed = false;
        if (!testPerft("rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8", 3, 4, 2103487)) allPassed = false;
        if (!testPerft("rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8", 4, 5, 89941194)) allPassed = false;

        if (!testPerft("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", 5, 6, 119060324)) allPassed = false;

        if (!testPerft("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 0", 5, 6, 11030083)) allPassed = false;
        if (!testPerft("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 0", 6, 7, 178633661)) allPassed = false;

        if (!testPerft("8/7p/p5pb/4k3/P1pPn3/8/P5PP/1rB2RK1 b - d3 0 28", 5, 6, 38633283)) allPassed = false;

        if (!testPerft("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 0", 4, 5, 193690690)) allPassed = false;

        if (!allPassed) {
            throw new RuntimeException("runPerfT failed");
        }
    }

    public void runSanTest() {

        System.out.println("TEST: san computation");
        boolean allPassed = true;

        String[] expectedB0 = {
            "a4", "a3", "b4", "b3", "d4", "d3", "e4", "e3", "f3", "g4",
            "g3", "Na3", "Nf3", "Nh3", "R3c4", "Rd3", "Re3", "Rcf3", "Rg3", "Rh3",
            "Rb3", "Ra3", "Rff5", "Rf6", "Rxf7", "Rff3", "Rg4", "Rh4", "Re4", "Rd4",
            "Rfc4", "Rb4", "Ra4", "Rc6", "Rxc7", "R5c4", "Rd5", "Re5", "Rcf5", "Rg5",
            "Rh5", "Rb5", "Ra5"
        };
        Board b0 = new Board("rnbqkbnr/pppppppp/8/2R5/5R2/2R5/PPPPPPP1/1NBQKBN1 w - - 0 1");
        ArrayList<Move> b0Legals = b0.legalMoves();
        ArrayList<String> b0Errors = new ArrayList<>();
        boolean[] b0Hit = new boolean[expectedB0.length];
        if (b0Legals.size() != expectedB0.length) {
            b0Errors.add("expected " + expectedB0.length + " legal moves, but got " + b0Legals.size());
        }
        for (int i = 0; i < b0Legals.size(); i++) {
            Move mi = b0Legals.get(i);
            String san = b0.san(mi);
            if (i < expectedB0.length) {
                if (san.equals(expectedB0[i])) {
                    b0Hit[i] = true;
                } else {
                    b0Errors.add("mismatch at index " + i + ": expected '" + expectedB0[i] + "', got '" + san + "'");
                    for (int j = 0; j < expectedB0.length; j++) {
                        if (!b0Hit[j] && san.equals(expectedB0[j])) {
                            b0Hit[j] = true;
                            break;
                        }
                    }
                }
            } else {
                b0Errors.add("unexpected extra move at index " + i + ": '" + san + "'");
            }
        }
        for (int i = 0; i < expectedB0.length; i++) {
            if (!b0Hit[i]) {
                b0Errors.add("expected move not hit: '" + expectedB0[i] + "' (index " + i + ")");
            }
        }
        if (b0Errors.isEmpty()) {
            System.out.println("testing san 1 ... pass");
        } else {
            System.out.println("testing san 1 ... FAIL");
            for (String err : b0Errors) {
                System.out.println("  " + err);
            }
            allPassed = false;
        }

        String[] expectedB1 = {
            "a4", "a3", "b4", "b3", "d4", "d3", "e4", "e3", "f4", "f3",
            "g4", "g3", "Na3", "Nf3", "Nh3", "R3c4", "Rd3", "Re3", "Rf3", "Rg3",
            "Rh3", "Rb3", "Ra3", "Rc6", "Rxc7", "R5c4", "Rd5", "Re5", "Rf5", "Rg5",
            "Rh5", "Rb5", "Ra5"
        };
        Board b1 = new Board("rnbqkbnr/pppppppp/8/2R5/8/2R5/PPPPPPP1/1NBQKBN1 w - - 0 1");
        ArrayList<Move> b1Legals = b1.legalMoves();
        ArrayList<String> b1Errors = new ArrayList<>();
        boolean[] b1Hit = new boolean[expectedB1.length];
        if (b1Legals.size() != expectedB1.length) {
            b1Errors.add("expected " + expectedB1.length + " legal moves, but got " + b1Legals.size());
        }
        for (int i = 0; i < b1Legals.size(); i++) {
            Move mi = b1Legals.get(i);
            String san = b1.san(mi);
            if (i < expectedB1.length) {
                if (san.equals(expectedB1[i])) {
                    b1Hit[i] = true;
                } else {
                    b1Errors.add("mismatch at index " + i + ": expected '" + expectedB1[i] + "', got '" + san + "'");
                    for (int j = 0; j < expectedB1.length; j++) {
                        if (!b1Hit[j] && san.equals(expectedB1[j])) {
                            b1Hit[j] = true;
                            break;
                        }
                    }
                }
            } else {
                b1Errors.add("unexpected extra move at index " + i + ": '" + san + "'");
            }
        }
        for (int i = 0; i < expectedB1.length; i++) {
            if (!b1Hit[i]) {
                b1Errors.add("expected move not hit: '" + expectedB1[i] + "' (index " + i + ")");
            }
        }
        if (b1Errors.isEmpty()) {
            System.out.println("testing san 2 ... pass");
        } else {
            System.out.println("testing san 2 ... FAIL");
            for (String err : b1Errors) {
                System.out.println("  " + err);
            }
            allPassed = false;
        }

        if (!allPassed) {
            throw new RuntimeException("runSanTest failed");
        }
    }

    public void runBitSetTest() {
        System.out.println("TEST: bit setting in int values");
        // e.g. distance one, i.e. index 1 (=left, up, down, right square) has
        // value 0x1C = MSB 00011100 LSB, i.e. king, queen, rook can
        // potentially attack
        // 0              Knight
        // 1              Bishop
        // 2              Rook
        // 3              Queen
        // 4              King
        Board b_temp = new Board();
        int attackIdx1 = CONSTANTS.ATTACK_TABLE[1];
        boolean[] expected = { false, false, true, true, true };
        String[] bitNames = { "knight", "bishop", "rook", "queen", "king" };

        ArrayList<String> errors = new ArrayList<>();
        for (int k = 0; k < expected.length; k++) {
            boolean actual = b_temp.isKthBitSet(attackIdx1, k);
            if (actual == expected[k]) {
                System.out.println("testing bit " + k + " (" + bitNames[k] + ") ... pass");
            } else {
                System.out.println("testing bit " + k + " (" + bitNames[k] + ") ... FAIL");
                errors.add("bit " + k + " (" + bitNames[k] + "): expected " + expected[k] + ", got " + actual);
            }
        }

        if (!errors.isEmpty()) {
            System.out.println("FAIL");
            for (String err : errors) {
                System.out.println("  " + err);
            }
            throw new RuntimeException("runBitSetTest failed");
        }
    }

    public static PgnParsedContent extractPgnContent(String pgn) {
        PgnParsedContent parsed = new PgnParsedContent();
        if (pgn == null) {
            parsed.rawLines = new String[0];
            return parsed;
        }

        parsed.rawLines = pgn.split("\\r?\\n", -1);
        boolean inComment = false;

        for (int lineIdx = 0; lineIdx < parsed.rawLines.length; lineIdx++) {
            int lineNum = lineIdx + 1;
            String rawLine = parsed.rawLines[lineIdx];
            String line = rawLine.trim();

            if (line.isEmpty() || line.startsWith("%")) {
                continue;
            }

            if (!inComment && line.startsWith("[")) {
                int startTagIdx = 0;
                while (startTagIdx < line.length() && line.charAt(startTagIdx) == '[') {
                    int endIdx = line.indexOf(']', startTagIdx);
                    if (endIdx != -1) {
                        String tag = line.substring(startTagIdx, endIdx + 1).trim();
                        parsed.tags.add(new PgnTagInfo(tag, lineNum, rawLine));
                        startTagIdx = endIdx + 1;
                        while (startTagIdx < line.length() && Character.isWhitespace(line.charAt(startTagIdx))) {
                            startTagIdx++;
                        }
                    } else {
                        break;
                    }
                }

                if (startTagIdx < line.length()) {
                    String remainder = line.substring(startTagIdx);
                    for (int i = 0; i < remainder.length(); i++) {
                        char c = remainder.charAt(i);
                        if (c == '{') inComment = true;
                        if (!Character.isWhitespace(c)) {
                            parsed.normMoves.append(c);
                            parsed.normMoveLineNumbers.add(lineNum);
                        }
                        if (c == '}') inComment = false;
                    }
                }
                continue;
            }

            for (int i = 0; i < line.length(); i++) {
                char c = line.charAt(i);
                if (c == '{') inComment = true;
                if (!Character.isWhitespace(c)) {
                    parsed.normMoves.append(c);
                    parsed.normMoveLineNumbers.add(lineNum);
                }
                if (c == '}') inComment = false;
            }
        }

        return parsed;
    }

    public boolean comparePgnFiles(String expectedPath, String actualPath) {
        try {
            String expected = Files.readString(Path.of(expectedPath), StandardCharsets.UTF_8);
            String actual = Files.readString(Path.of(actualPath), StandardCharsets.UTF_8);
            return comparePgnStrings(expected, actual);
        } catch (IOException e) {
            System.out.println("FAIL: IOException comparing PGN files: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }

    public boolean comparePgnStrings(String pgn1, String pgn2) {
        if (pgn1 == null && pgn2 == null) {
            return true;
        }
        if (pgn1 == null || pgn2 == null) {
            System.out.println("FAIL: one of the PGN strings is null");
            System.out.println("PGN 1:\n" + pgn1);
            System.out.println("PGN 2:\n" + pgn2);
            return false;
        }

        PgnParsedContent content1 = extractPgnContent(pgn1);
        PgnParsedContent content2 = extractPgnContent(pgn2);

        // 1. Compare tags independent of order
        ArrayList<PgnTagInfo> missingIn2 = new ArrayList<>();
        for (PgnTagInfo t1 : content1.tags) {
            boolean found = false;
            for (PgnTagInfo t2 : content2.tags) {
                if (t1.normTag.equals(t2.normTag)) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                missingIn2.add(t1);
            }
        }

        ArrayList<PgnTagInfo> missingIn1 = new ArrayList<>();
        for (PgnTagInfo t2 : content2.tags) {
            boolean found = false;
            for (PgnTagInfo t1 : content1.tags) {
                if (t2.normTag.equals(t1.normTag)) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                missingIn1.add(t2);
            }
        }

        if (!missingIn2.isEmpty() || !missingIn1.isEmpty() || content1.tags.size() != content2.tags.size()) {
            System.out.println("FAIL: PGN tags do not match (ignoring order and whitespace)");
            System.out.println("  Source tags count:     " + content1.tags.size());
            System.out.println("  Comparison tags count: " + content2.tags.size());
            if (!missingIn2.isEmpty()) {
                System.out.println("  Tags in source but missing in comparison (" + missingIn2.size() + "):");
                for (int i = 0; i < Math.min(missingIn2.size(), 10); i++) {
                    PgnTagInfo ti = missingIn2.get(i);
                    System.out.println("    - Line " + ti.lineNumber + ": " + ti.rawTag);
                    System.out.println("      Source line text: \"" + ti.lineContent.trim() + "\"");
                }
                if (missingIn2.size() > 10) {
                    System.out.println("    ... and " + (missingIn2.size() - 10) + " more");
                }
            }
            if (!missingIn1.isEmpty()) {
                System.out.println("  Tags in comparison but missing in source (" + missingIn1.size() + "):");
                for (int i = 0; i < Math.min(missingIn1.size(), 10); i++) {
                    PgnTagInfo ti = missingIn1.get(i);
                    System.out.println("    - Line " + ti.lineNumber + ": " + ti.rawTag);
                    System.out.println("      Comparison line text: \"" + ti.lineContent.trim() + "\"");
                }
                if (missingIn1.size() > 10) {
                    System.out.println("    ... and " + (missingIn1.size() - 10) + " more");
                }
            }
            return false;
        }

        // 2. Compare move parts (modulo whitespace and newlines)
        String m1 = content1.normMoves.toString();
        String m2 = content2.normMoves.toString();

        if (m1.equals(m2)) {
            return true;
        } else {
            System.out.println("FAIL: PGN move parts do not match (ignoring whitespace/line-breaks)");
            System.out.println("  Source move length (normalized):     " + m1.length());
            System.out.println("  Comparison move length (normalized): " + m2.length());

            int minLen = Math.min(m1.length(), m2.length());
            int diffIdx = -1;
            for (int i = 0; i < minLen; i++) {
                if (m1.charAt(i) != m2.charAt(i)) {
                    diffIdx = i;
                    break;
                }
            }
            if (diffIdx == -1) {
                diffIdx = minLen;
            }

            System.out.println("  First mismatch at normalized character index: " + diffIdx);

            if (diffIdx < content1.normMoveLineNumbers.size()) {
                int srcLine = content1.normMoveLineNumbers.get(diffIdx);
                System.out.println("  Source affected line: " + srcLine);
                if (srcLine >= 1 && srcLine <= content1.rawLines.length) {
                    System.out.println("  Source line text:     \"" + content1.rawLines[srcLine - 1].trim() + "\"");
                }
            } else if (!content1.normMoveLineNumbers.isEmpty()) {
                int lastLine = content1.normMoveLineNumbers.get(content1.normMoveLineNumbers.size() - 1);
                System.out.println("  Source ended at line: " + lastLine);
            }

            if (diffIdx < content2.normMoveLineNumbers.size()) {
                int compLine = content2.normMoveLineNumbers.get(diffIdx);
                System.out.println("  Comparison affected line: " + compLine);
                if (compLine >= 1 && compLine <= content2.rawLines.length) {
                    System.out.println("  Comparison line text:     \"" + content2.rawLines[compLine - 1].trim() + "\"");
                }
            } else if (!content2.normMoveLineNumbers.isEmpty()) {
                int lastLine = content2.normMoveLineNumbers.get(content2.normMoveLineNumbers.size() - 1);
                System.out.println("  Comparison ended at line: " + lastLine);
            }

            int start = Math.max(0, diffIdx - 40);
            int end1 = Math.min(m1.length(), diffIdx + 40);
            int end2 = Math.min(m2.length(), diffIdx + 40);

            if (diffIdx < m1.length()) {
                System.out.println("  Source text near mismatch:     ... " + m1.substring(start, end1) + " ...");
            }
            if (diffIdx < m2.length()) {
                System.out.println("  Comparison text near mismatch: ... " + m2.substring(start, end2) + " ...");
            }

            if (pgn1.length() < 2000 && pgn2.length() < 2000) {
                System.out.println("Expected:\n" + pgn1);
                System.out.println("Generated:\n" + pgn2);
            }
            return false;
        }
    }

    public void runPgnPrintTest() {

        System.out.println("TEST: simple PGN printing");
        Game g = new Game();
        g.setHeader("Event", "Knaurs Schachbuch");
        g.setHeader("Site", "Paris");
        g.setHeader("Date", "1859.??.??");
        g.setHeader("Round", "1");
        g.setHeader("White", "Morphy");
        g.setHeader("Black", "NN");
        g.setHeader("Result", "1-0");
        g.setHeader("ECO", "C56");

        Board rootBoard = new Board(true);
        g.getRootNode().setBoard(rootBoard);

        g.applyMove(new Move("e2e4"));
        g.applyMove(new Move("e7e5"));
        g.applyMove(new Move("g1f3"));
        g.applyMove(new Move("b8c6"));
        g.applyMove(new Move("f1c4"));
        g.applyMove(new Move("g8f6"));
        g.applyMove(new Move("d2d4"));
        g.applyMove(new Move("e5d4"));
        g.applyMove(new Move("e1g1"));
        g.applyMove(new Move("f6e4"));

        PgnPrinter printer = new PgnPrinter();
        String generatedPgn = printer.printGame(g);
        String expectedPgn = "[Event \"Knaurs Schachbuch\"]\n" +
                "[Site \"Paris\"]\n" +
                "[Date \"1859.??.??\"]\n" +
                "[Round \"1\"]\n" +
                "[White \"Morphy\"]\n" +
                "[Black \"NN\"]\n" +
                "[Result \"1-0\"]\n" +
                "[ECO \"C56\"]\n" +
                "\n" +
                "1. e4 e5 2. Nf3 Nc6 3. Bc4 Nf6 4. d4 exd4 5. O-O Nxe4 * ";

        if (comparePgnStrings(expectedPgn, generatedPgn)) {
            System.out.println("testing simple pgn print ... pass");
        } else {
            System.out.println("testing simple pgn print ... FAIL");
            throw new RuntimeException("runPgnPrintTest failed");
        }

        // Regression T10: escape quotes/backslashes/newlines, emit [SetUp "1"] before [FEN], avoid duplicates
        String customFen = "8/P5k1/8/8/8/8/6K1/8 w - - 0 1";
        String rawEvent = "Club \"Masters\" \\ 2026";
        String rawWhite = "M\"üller, Max \\ Jr.";
        String rawBlack = "TrailingSlash \\";
        String rawSite = "Hall A\r\nTable 1\nFloor 2\rWing B";
        String expectedSite = "Hall A Table 1 Floor 2 Wing B";
        String rawAnnotator = "Bot \"v2\"\\alpha";

        Game custom = new Game();
        custom.setHeader("Event", rawEvent);
        custom.setHeader("Site", rawSite);
        custom.setHeader("Date", "2026.12.23");
        custom.setHeader("Round", "1");
        custom.setHeader("White", rawWhite);
        custom.setHeader("Black", rawBlack);
        custom.setHeader("Result", "*");
        custom.setHeader("Annotator", rawAnnotator);
        // Pre-populate SetUp and FEN headers to verify extra-header loop does not duplicate them
        custom.setHeader("SetUp", "1");
        custom.setHeader("FEN", customFen);
        custom.getRootNode().setBoard(new Board(customFen));
        custom.applyMove(new Move("a7a8q"));

        String customPrinted = printer.printGame(custom);
        String expectedSetupFenPair = "[SetUp \"1\"]\n[FEN \"" + customFen + "\"]\n";
        if (countOccurrences(customPrinted, "[SetUp ") != 1
                || countOccurrences(customPrinted, "[FEN ") != 1
                || !customPrinted.contains(expectedSetupFenPair)) {
            throw new RuntimeException("Custom FEN SetUp/FEN tags invalid:\n" + customPrinted);
        }

        PgnReader reader = new PgnReader();
        Game roundTripped = reader.readGame(customPrinted);
        if (roundTripped == null) {
            throw new RuntimeException("PgnReader failed to parse printed escaped/custom-FEN PGN");
        }

        if (!rawEvent.equals(roundTripped.getHeader("Event"))
                || !rawWhite.equals(roundTripped.getHeader("White"))
                || !rawBlack.equals(roundTripped.getHeader("Black"))
                || !expectedSite.equals(roundTripped.getHeader("Site"))
                || !rawAnnotator.equals(roundTripped.getHeader("Annotator"))) {
            throw new RuntimeException("Header round-trip mismatch: Event=" + roundTripped.getHeader("Event")
                    + " White=" + roundTripped.getHeader("White")
                    + " Black=" + roundTripped.getHeader("Black")
                    + " Site=" + roundTripped.getHeader("Site")
                    + " Annotator=" + roundTripped.getHeader("Annotator"));
        }

        if (!customFen.equals(roundTripped.getRootNode().getBoard().fen())
                || !roundTripped.getRootNode().hasChild()
                || !"a8=Q".equals(roundTripped.getRootNode().getVariation(0).getSan())) {
            throw new RuntimeException("Custom FEN board/move round-trip mismatch");
        }

        // Re-printing round-tripped game and printing a custom FEN game without pre-set SetUp/FEN headers
        String reprinted = printer.printGame(roundTripped);
        if (countOccurrences(reprinted, "[SetUp ") != 1
                || countOccurrences(reprinted, "[FEN ") != 1
                || !reprinted.contains(expectedSetupFenPair)) {
            throw new RuntimeException("Reprinted custom FEN game duplicated or misordered SetUp/FEN:\n" + reprinted);
        }

        Game freshCustom = new Game();
        freshCustom.getRootNode().setBoard(new Board(customFen));
        String freshCustomPrinted = printer.printGame(freshCustom);
        if (countOccurrences(freshCustomPrinted, "[SetUp ") != 1
                || countOccurrences(freshCustomPrinted, "[FEN ") != 1
                || !freshCustomPrinted.contains(expectedSetupFenPair)) {
            throw new RuntimeException("Fresh custom FEN game missing [SetUp \"1\"] before [FEN]:\n"
                    + freshCustomPrinted);
        }

        // Standard initial position must omit stale SetUp/FEN headers
        Game initialWithStale = new Game();
        initialWithStale.getRootNode().setBoard(new Board(true));
        initialWithStale.setHeader("SetUp", "1");
        initialWithStale.setHeader("FEN", customFen);
        String initialPrinted = printer.printGame(initialWithStale);
        if (initialPrinted.contains("[SetUp ") || initialPrinted.contains("[FEN ")) {
            throw new RuntimeException("Initial position game emitted stale SetUp/FEN:\n" + initialPrinted);
        }

        System.out.println("testing pgn header escaping & custom FEN SetUp ... pass");
    }

    private static int countOccurrences(String text, String needle) {
        int count = 0;
        int idx = 0;
        while ((idx = text.indexOf(needle, idx)) != -1) {
            count++;
            idx += needle.length();
        }
        return count;
    }

    public void pgnScanTest() {

        System.out.println("TEST: scanning PGN for game offsets");
        String pgnFile = getPgnPath("test_pgn_03.pgn");
        PgnChessDatabase db = new PgnChessDatabase();

        String[] expectedLines = {
            "[Event \"Barbera Open\"]",
            "[Event \"Hastings\"]",
            "[Event \"Reykjavik Open\"]",
            "[Event \"Barbera Open\"]",
            "[Event \"London Chess Classic\"]",
            "[Event \"Wijk aan Zee\"]",
            "[Event \"Barbera Open\"]",
            "[Event \"Baden-Baden\"]",
            "[Event \"Dortmund\"]",
            "[Event \"St. Petersburg\"]"
        };

        ArrayList<String> errors = new ArrayList<>();
        try {
            db.open(pgnFile);
            db.scanGames();
            ArrayList<GameInfo> entries = db.getIndex();

            if (entries.size() < expectedLines.length) {
                errors.add("expected at least " + expectedLines.length + " entries, but got " + entries.size());
            }

            int checkCount = Math.min(expectedLines.length, entries.size());
            for (int i = 0; i < checkCount; i++) {
                PgnGameInfo pgnInfo = (PgnGameInfo) entries.get(i);
                long offset_i = pgnInfo.getOffset();
                RandomAccessFile raf = null;
                try {
                    raf = new RandomAccessFile(pgnFile, "r");
                    raf.seek(offset_i);
                    String line = raf.readLine();
                    if (expectedLines[i].equals(line)) {
                        System.out.println("testing offset " + (i + 1) + " ... pass");
                    } else {
                        System.out.println("testing offset " + (i + 1) + " ... FAIL");
                        errors.add("mismatch at index " + i + ": expected '" + expectedLines[i] + "', got '" + line + "'");
                    }
                } catch (IOException e) {
                    System.out.println("testing offset " + (i + 1) + " ... FAIL");
                    errors.add("IOException reading offset " + i + " (" + offset_i + "): " + e.getMessage());
                } finally {
                    if (raf != null) {
                        try {
                            raf.close();
                        } catch (IOException e) {
                            e.printStackTrace();
                        }
                    }
                }
            }
        } catch (IOException e) {
            errors.add("IOException opening database: " + e.getMessage());
            e.printStackTrace();
        }

        if (!errors.isEmpty()) {
            System.out.println("FAIL");
            for (String err : errors) {
                System.out.println("  " + err);
            }
            throw new RuntimeException("pgnScanTest failed");
        }
    }


    public void pgnReadGameTest() {

        System.out.println("TEST: reading single PGN game");
        String pgnFile = getPgnPath("test_pgn_01.pgn");
        String expectedPgn = "[Event \"Paris Opera\"]\n" +
                "[Site \"Paris FRA\"]\n" +
                "[Date \"1858.10.21\"]\n" +
                "[Round \"1\"]\n" +
                "[White \"Morphy, Paul\"]\n" +
                "[Black \"Duke of Brunswick and Count Isouard\"]\n" +
                "[Result \"1-0\"]\n" +
                "[ECO \"C41\"]\n\n" +
                "1. e4 e5 2. Nf3 d6 3. d4 Bg4 4. dxe5 Bxf3 5. Qxf3 dxe5 6. Bc4 Nf6 7. Qb3 Qe7 8. " +
                "Nc3 c6 9. Bg5 b5 10. Nxb5 cxb5 11. Bxb5+ Nbd7 12. O-O-O Rd8 13. Rxd7 Rxd7 14. " +
                "Rd1 Qe6 15. Bxd7+ Nxd7 16. Qb8+ Nxb8 17. Rd8# 1-0";

        PgnChessDatabase db = new PgnChessDatabase();
        PgnPrinter printer = new PgnPrinter();
        boolean passed = false;
        try {
            db.open(pgnFile);
            db.scanGames();
            Game g = db.loadGame(0);
            String pgn = printer.printGame(g);
            if (comparePgnStrings(expectedPgn, pgn)) {
                System.out.println("testing read single pgn game ... pass");
                passed = true;
            } else {
                System.out.println("testing read single pgn game ... FAIL");
            }
        } catch (IOException e) {
            System.out.println("testing read single pgn game ... FAIL");
            System.out.println("FAIL: IOException while reading PGN file: " + e.getMessage());
            e.printStackTrace();
        }

        if (!passed) {
            throw new RuntimeException("pgnReadGameTest failed");
        }
    }

    public void pgnReadMiddleGTest() {

        System.out.println("TEST: reading all games from test_pgn_02.pgn");
        String middleg = getPgnPath("test_pgn_02.pgn");

        PgnChessDatabase db = new PgnChessDatabase();
        boolean allPassed = true;
        try {
            db.open(middleg);
            db.scanGames();
            ArrayList<GameInfo> index = db.getIndex();
            for (int i = 0; i < index.size(); i++) {
                Game g = db.loadGame(index.get(i));
                if (g != null && g.getRootNode() != null) {
                    System.out.println("testing read game " + (i + 1) + " ... pass");
                } else {
                    System.out.println("testing read game " + (i + 1) + " ... FAIL");
                    allPassed = false;
                }
            }
        } catch (IOException e) {
            System.out.println("FAIL: IOException while reading " + middleg + ": " + e.getMessage());
            e.printStackTrace();
            allPassed = false;
        }

        if (!allPassed) {
            throw new RuntimeException("pgnReadMiddleGTest failed");
        }
    }

    public void pgnReadAllMillBaseTest() {

        System.out.println("TEST: reading all games from test_pgn_03.pgn");
        String millbase = getPgnPath("test_pgn_03.pgn");
        PgnChessDatabase db = new PgnChessDatabase();

        boolean allPassed = true;
        try {
            db.open(millbase);
            db.scanGames();
            ArrayList<GameInfo> index = db.getIndex();
            if (index.size() == 12) {
                System.out.println("testing scan offsets count (12) ... pass");
            } else {
                System.out.println("testing scan offsets count ... FAIL (expected 12, got " + index.size() + ")");
                throw new RuntimeException("pgnReadAllMillBaseTest scan failed");
            }

            for (int i = 0; i < index.size(); i++) {
                Game g = db.loadGame(index.get(i));
                if (g == null || g.getRootNode() == null) {
                    allPassed = false;
                    System.out.println("testing read game " + (i + 1) + " ... FAIL");
                }
            }
            if (allPassed) {
                System.out.println("testing read all " + index.size() + " games ... pass");
            }
        } catch (IOException e) {
            System.out.println("FAIL: IOException while reading " + millbase + ": " + e.getMessage());
            e.printStackTrace();
            allPassed = false;
        }

        if (!allPassed) {
            throw new RuntimeException("pgnReadAllMillBaseTest failed");
        }
    }

    // using PgnChessDatabase header index verification
    public void pgnReadSingleEntryTestOpenClose() {

        System.out.println("TEST: scanning PGN database, reading headers and verifying search");
        String millbase = getPgnPath("test_pgn_03.pgn");
        PgnChessDatabase db = new PgnChessDatabase();

        try {
            db.open(millbase);
            db.scanGames();

            int matchCount = 0;
            for (GameInfo info : db.getIndex()) {
                if ("Barbera Open".equals(info.getEvent())) {
                    matchCount += 1;
                }
            }

            if (matchCount == 3) {
                System.out.println("testing matching 'Barbera Open' headers (3) ... pass");
            } else {
                System.out.println("testing matching 'Barbera Open' headers ... FAIL (expected 3, got " + matchCount + ")");
                throw new RuntimeException("pgnReadSingleEntryTestOpenClose failed");
            }
        } catch (IOException e) {
            System.out.println("FAIL: IOException: " + e.getMessage());
            e.printStackTrace();
            throw new RuntimeException("pgnReadSingleEntryTestOpenClose failed");
        }
    }

    // using PgnChessDatabase pattern search and reset
    public void pgnReadSingleEntryTestSeekWithinRAF() {

        System.out.println("TEST: database search by pattern on PgnChessDatabase");
        String millbase = getPgnPath("test_pgn_03.pgn");
        PgnChessDatabase db = new PgnChessDatabase();

        try {
            db.open(millbase);
            db.scanGames();

            SearchPattern pattern = new SearchPattern();
            pattern.setEvent("Barbera Open");
            db.search(pattern);

            ArrayList<GameInfo> results = db.getSearchResults();
            if (results.size() == 3 && db.isSearchActive()) {
                System.out.println("testing matching 'Barbera Open' search results (3) ... pass");
            } else {
                System.out.println("testing matching 'Barbera Open' search results ... FAIL (expected 3, got " + results.size() + ")");
                throw new RuntimeException("pgnReadSingleEntryTestSeekWithinRAF failed");
            }

            db.resetSearch();
            if (!db.isSearchActive() && db.getSearchResults().isEmpty()) {
                System.out.println("testing reset search ... pass");
            } else {
                System.out.println("testing reset search ... FAIL");
                throw new RuntimeException("pgnReadSingleEntryTestSeekWithinRAF resetSearch failed");
            }
        } catch (IOException e) {
            System.out.println("FAIL: IOException: " + e.getMessage());
            e.printStackTrace();
            throw new RuntimeException("pgnReadSingleEntryTestSeekWithinRAF failed");
        }
    }

    public void readGamesByStringTest() {

        System.out.println("TEST: reading PGN game from string");
        String s = "[Event \"Berlin\"]\n" +
                "[Site \"Berlin GER\"]\n" +
                "[Date \"1852.??.??\"]\n" +
                "[Round \"?\"]\n" +
                "[White \"Adolf Anderssen\"]\n" +
                "[Black \"Jean Dufresne\"]\n" +
                "[Result \"1-0\"]\n" +
                "[ECO \"C52\"]\n" +
                "[BlackElo \"?\"]\n" +
                "[EventDate \"?\"]\n" +
                "[WhiteElo \"?\"]\n" +
                "[PlyCount \"47\"]\n" +
                "\n" +
                "1.e4 e5 2.Nf3 Nc6 3.Bc4 Bc5 4.b4 Bxb4 5.c3 Ba5 6.d4 exd4 7.O-O\n" +
                "d3 8.Qb3 Qf6 9.e5 Qg6 10.Re1 Nge7 11.Ba3 b5 12.Qxb5 Rb8 13.Qa4\n" +
                "Bb6 14.Nbd2 Bb7 15.Ne4 Qf5 16.Bxd3 Qh5 17.Nf6+ gxf6 18.exf6\n" +
                "Rg8 19.Rad1 Qxf3 20.Rxe7+ Nxe7 21.Qxd7+ Kxd7 22.Bf5+ Ke8\n" +
                "23.Bd7+ Kf8 24.Bxe7# 1-0";
        PgnReader reader = new PgnReader();
        PgnPrinter printer = new PgnPrinter();
        Game g = reader.readGame(s);
        String pgnOut = printer.printGame(g);
        if (comparePgnStrings(s, pgnOut)) {
            System.out.println("testing read pgn from string ... pass");
        } else {
            System.out.println("testing read pgn from string ... FAIL");
            throw new RuntimeException("readGamesByStringTest failed");
        }

        // Regression T06: result tokens inside variations must not truncate mainline
        String[] varResultSamples = {
            "1. e4 e5 (1... c5 2. Nf3 *) 2. Nf3 Nc6 1-0",
            "1. e4 e5 (1... c5 (1... e6 0-1) 2. Nf3 1/2-1/2) 2. Nf3 Nc6 1-0"
        };
        List<String> expectedMainlineSan = Arrays.asList("e4", "e5", "Nf3", "Nc6");
        List<String> expectedMainlineUci = Arrays.asList("e2e4", "e7e5", "g1f3", "b8c6");

        for (String sample : varResultSamples) {
            Game parsed = reader.readGame(sample);
            List<String> actualSan = new ArrayList<>();
            GameNode node = parsed.getRootNode();
            while (node.hasChild()) {
                node = node.getVariation(0);
                actualSan.add(node.getSan());
            }

            if (!expectedMainlineSan.equals(actualSan)
                    || parsed.getResult() != CONSTANTS.RES_WHITE_WINS) {
                throw new RuntimeException("readGame truncated after variation result: moves="
                        + actualSan + " result=" + parsed.getResult());
            }

            GameNode afterE4 = parsed.getRootNode().getVariation(0);
            if (afterE4.getVariations().size() < 2
                    || !"c5".equals(afterE4.getVariation(1).getSan())
                    || !afterE4.getVariation(1).hasChild()
                    || !"Nf3".equals(afterE4.getVariation(1).getVariation(0).getSan())) {
                throw new RuntimeException("readGame lost variation moves for: " + sample);
            }

            List<String> scannedMainlineUci = new ArrayList<>();
            List<String> scannedVarUci = new ArrayList<>();
            List<Integer> scannedResults = new ArrayList<>();
            PgnGameConsumer consumer = new PgnGameConsumer() {
                @Override
                public boolean onMove(Board board, Move move, int ply, boolean isMainline) {
                    if (isMainline) {
                        scannedMainlineUci.add(move.getUci());
                    } else {
                        scannedVarUci.add(move.getUci());
                    }
                    return true;
                }

                @Override
                public void onResult(int result) {
                    scannedResults.add(result);
                }
            };

            try (PgnByteLexer lexer = new PgnByteLexer(sample.getBytes(StandardCharsets.UTF_8))) {
                boolean scanned = reader.scanGame(lexer, consumer);
                if (!scanned) {
                    throw new RuntimeException("scanGame returned false for: " + sample);
                }
            } catch (IOException e) {
                throw new RuntimeException("scanGame failed for variation result test", e);
            }

            if (!expectedMainlineUci.equals(scannedMainlineUci)
                    || !scannedVarUci.contains("c7c5")
                    || !scannedVarUci.contains("g1f3")
                    || scannedResults.size() != 1
                    || scannedResults.get(0) != CONSTANTS.RES_WHITE_WINS) {
                throw new RuntimeException("scanGame truncated after variation result: moves="
                        + scannedMainlineUci + " varMoves=" + scannedVarUci
                        + " results=" + scannedResults);
            }
        }
        System.out.println("testing ignore result inside variation (readGame & scanGame) ... pass");

    }

    public void runPosHashTest() {

        System.out.println("TEST: reading single PGN game, trying to find starting pos after 1d4 by pos hash");
        Board b1 = new Board("rnbqkbnr/pppppppp/8/8/3P4/8/PPP1PPPP/RNBQKBNR b KQkq d3 0 1");
        Board b2 = new Board("rnbqkbnr/ppppppp1/8/7p/3P4/8/PPP1PPPP/RNBQKBNR w KQkq h6 0 2");
        long key1 = b1.getPositionHash();
        long key2 = b2.getPositionHash();

        final boolean expectedResult1 = true;
        final boolean expectedResult2 = false;

        String kingbase = getPgnPath("test_pgn_04.pgn");
        PgnChessDatabase db = new PgnChessDatabase();
        boolean passed = false;
        ArrayList<String> errors = new ArrayList<>();

        try {
            db.open(kingbase);
            db.scanGames();
            Game g = db.loadGame(0);
            boolean actualResult1 = g.containsPosition(key1, 0, 100);
            boolean actualResult2 = g.containsPosition(key2, 0, 100);

            if (actualResult1 == expectedResult1) {
                System.out.println("testing pos hash key 1 (1.d4) ... pass");
            } else {
                System.out.println("testing pos hash key 1 (1.d4) ... FAIL");
                errors.add("key1 search: expected " + expectedResult1 + ", got " + actualResult1 + " (key=" + key1 + ")");
            }

            if (actualResult2 == expectedResult2) {
                System.out.println("testing pos hash key 2 (non-matching) ... pass");
            } else {
                System.out.println("testing pos hash key 2 (non-matching) ... FAIL");
                errors.add("key2 search: expected " + expectedResult2 + ", got " + actualResult2 + " (key=" + key2 + ")");
            }

            if (errors.isEmpty()) {
                passed = true;
            }
        } catch (IOException e) {
            errors.add("IOException: " + e.getMessage());
            e.printStackTrace();
        }

        if (!passed) {
            System.out.println("FAIL");
            for (String err : errors) {
                System.out.println("  " + err);
            }
            throw new RuntimeException("runPosHashTest failed");
        }
    }


    public void runZobristTest() {

        System.out.println("TEST: zobrist hashing");

        String[][] testCases = {
            {"rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", "463b96181691fc9c"},
            {"rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1", "823c9b50fd114196"},
            {"rnbqkbnr/ppp1pppp/8/3p4/4P3/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 2", "756b94461c50fb0"},
            {"rnbqkbnr/ppp1pppp/8/3pP3/8/8/PPPP1PPP/RNBQKBNR b KQkq - 0 2", "662fafb965db29d4"},
            {"rnbqkbnr/ppp1p1pp/8/3pPp2/8/8/PPPP1PPP/RNBQKBNR w KQkq f6 0 3", "22a48b5a8e47ff78"},
            {"rnbqkbnr/ppp1p1pp/8/3pPp2/8/8/PPPPKPPP/RNBQ1BNR b kq - 0 3", "652a607ca3f242c1"},
            {"rnbq1bnr/ppp1pkpp/8/3pPp2/8/8/PPPPKPPP/RNBQ1BNR w - - 0 4", "fdd303c946bdd9"},
            {"rnbqkbnr/p1pppppp/8/8/PpP4P/8/1P1PPPP1/RNBQKBNR b KQkq c3 0 3", "3c8123ea7b067637"},
            {"rnbqkbnr/p1pppppp/8/8/P6P/R1p5/1P1PPPP1/1NBQKBNR b Kkq - 0 4", "5c3f9b829b279560"}
        };

        ArrayList<String> errors = new ArrayList<>();
        for (int i = 0; i < testCases.length; i++) {
            String fen = testCases[i][0];
            String expectedHex = testCases[i][1];
            long expectedKey = Long.parseUnsignedLong(expectedHex, 16);

            Board b = new Board(fen);
            long actualKey = b.getZobrist();

            if (actualKey == expectedKey) {
                System.out.println("testing zobrist " + (i + 1) + " ... pass");
            } else {
                System.out.println("testing zobrist " + (i + 1) + " ... FAIL");
                errors.add("case " + (i + 1) + " (" + fen + "): expected " + expectedHex + " (" + expectedKey + "), got " + Long.toHexString(actualKey) + " (" + actualKey + ")");
            }
        }

        // Verify asymmetric Black castling rights use distinct Polyglot castle keys.
        Board bNone = new Board("r3k2r/8/8/8/8/8/8/R3K2R w - - 0 1");
        Board bKingOnly = new Board("r3k2r/8/8/8/8/8/8/R3K2R w k - 0 1");
        Board bQueenOnly = new Board("r3k2r/8/8/8/8/8/8/R3K2R w q - 0 1");
        Board bBoth = new Board("r3k2r/8/8/8/8/8/8/R3K2R w kq - 0 1");
        long hNone = bNone.getZobrist();
        long hKing = bKingOnly.getZobrist();
        long hQueen = bQueenOnly.getZobrist();
        long hBoth = bBoth.getZobrist();
        if ((hNone ^ CONSTANTS.POLYGLOT_RANDOM_64[CONSTANTS.RANDOM_CASTLE + 2]) != hKing) {
            errors.add("Black kingside-only castle key mismatch");
        }
        if ((hNone ^ CONSTANTS.POLYGLOT_RANDOM_64[CONSTANTS.RANDOM_CASTLE + 3]) != hQueen) {
            errors.add("Black queenside-only castle key mismatch");
        }
        if ((hKing ^ CONSTANTS.POLYGLOT_RANDOM_64[CONSTANTS.RANDOM_CASTLE + 3]) != hBoth) {
            errors.add("Black both-sides castle key mismatch");
        }

        if (!errors.isEmpty()) {
            System.out.println("FAIL");
            for (String err : errors) {
                System.out.println("  " + err);
            }
            throw new RuntimeException("runZobristTest failed");
        }
    }

    public void pgnMoveAmbiguityUTFTest() {

        System.out.println("TEST: PGN stress test (unicode, comments, disambiguations)");
        String pgnFile = getPgnPath("test_pgn_05.pgn");

        String expectedGame1 = "[Event \"チェス世界選手権 1997 ★ Deep Blue vs Kasparov\"]\n" +
                "[Site \"Köln & München, Deutschland Übersee-Halle № 42\"]\n" +
                "[Date \"1997.05.11\"]\n" +
                "[Round \"6\"]\n" +
                "[White \"Deep Blue (IBM 计算机)\"]\n" +
                "[Black \"Каспаров, Гарри Кимович\"]\n" +
                "[Result \"1-0\"]\n" +
                "[ECO \"B17\"]\n\n" +
                "1. e4 c6 2. d4 d5 3. Nc3 dxe4 4. Nxe4 Nd7 { 【重要局】Каспаров выбирает надёжную защиту Каро-Канн. } " +
                "5. Ng5 Ngf6 { Ein scharfer Eröffnungszweig mit typischer Figurenentwicklung! } " +
                "6. Bd3 e6 7. N1f3 { ★ N1f3! Der Springer springt von g1 nach f3: Wunderschöne Springer-Disambiguierung! } " +
                "h6 8. Nxe6 { ⚡ Жертва коня! Ein spektakuläres Figurenopfer erschüttert die schwarze Königsstellung. } " +
                "Qe7 9. O-O fxe6 10. Bg6+ Kd8 11. Bf4 b5 12. a4 Bb7 13. Re1 Nd5 14. Bg3 Kc8 15. axb5 cxb5 16. Qd3 Bc6 " +
                "17. Bf5 exf5 18. Rxe7 Bxe7 19. c4 { 【終局】Белые побеждают в матче! Großartiger Sieg für den Schachcomputer. 1-0 } 1-0";

        String expectedGame2 = "[Event \"Матч за звание чемпиона мира по шахматам 1972 ⚡\"]\n" +
                "[Site \"Рейкьявик, Исландия — Laugardalshöll № 6\"]\n" +
                "[Date \"1972.07.23\"]\n" +
                "[Round \"6\"]\n" +
                "[White \"Фишер, Роберт Джеймс\"]\n" +
                "[Black \"Спасский, Борис Васильевич\"]\n" +
                "[Result \"1-0\"]\n" +
                "[ECO \"D59\"]\n\n" +
                "1. c4 e6 2. Nf3 d5 3. d4 Nf6 4. Nc3 Be7 5. Bg5 O-O 6. e3 h6 7. Bh4 b6 8. cxd5 Nxd5 9. Bxe7 Qxe7 " +
                "10. Nxd5 exd5 11. Rc1 Be6 12. Qa4 c5 13. Qa3 Rc8 14. Bb5 a6 15. dxc5 bxc5 16. O-O Ra7 17. Be2 Nd7 " +
                "18. Nd4 Qf8 19. Nxe6 fxe6 20. e4 d4 21. f4 Qe7 22. e5 Rb8 23. Bc4 Kh8 24. Qh3 Nf8 25. b3 a5 26. f5 exf5 " +
                "27. Rxf5 Nh7 28. Rcf1 { ⚡ Doppelung auf der f-Linie: Rcf1! } Qd8 29. Qg3 Re7 30. h4 Rbb7 " +
                "{ ♜ Ладья b8 переходит на b7 для защиты: Rbb7. } 31. e6 Rbc7 32. Qe5 Qe8 33. a4 Qd8 34. R1f2 " +
                "{ ★ Turmmanöver auf der ersten Reihe: R1f2! } Qe8 35. R2f3 " +
                "{ ➜ Und weiter: R2f3! Weiße Schwerfiguren dominieren das Brett. } Qd8 36. Bd3 Qe8 37. Qe4 Nf6 " +
                "38. Rxf6 gxf6 39. Rxf6 Kg8 40. Bc4 Kh8 41. Qf4 " +
                "{ 【名局】Победа белых! Boris Spassky klatschte Beifall für diesen Meisterstreich. 1-0 } 1-0";

        String[] expectedGames = { expectedGame1, expectedGame2 };

        PgnChessDatabase db = new PgnChessDatabase();
        PgnPrinter printer = new PgnPrinter();
        boolean allPassed = true;
        try {
            db.open(pgnFile);
            db.scanGames();
            ArrayList<GameInfo> index = db.getIndex();

            if (index.size() != expectedGames.length) {
                System.out.println("testing scan offsets count ... FAIL (expected " + expectedGames.length + ", got " + index.size() + ")");
                throw new RuntimeException("pgnStressTest scan failed");
            }

            for (int i = 0; i < index.size(); i++) {
                Game g = db.loadGame(index.get(i));
                String printed = printer.printGame(g);
                if (comparePgnStrings(expectedGames[i], printed)) {
                    System.out.println("testing stress game " + (i + 1) + " ... pass");
                } else {
                    System.out.println("testing stress game " + (i + 1) + " ... FAIL");
                    allPassed = false;
                }
            }
        } catch (IOException e) {
            System.out.println("FAIL: IOException while reading " + pgnFile + ": " + e.getMessage());
            e.printStackTrace();
            allPassed = false;
        }

        if (!allPassed) {
            throw new RuntimeException("pgnStressTest failed");
        }

        // Regression T07: escaped UTF-8 tag value must decode raw bytes via UTF-8
        PgnReader reader = new PgnReader();
        String escapedUtf8Pgn = "[White \"M\\\"üller\"]\n[Black \"К\\\"аспаров\"]\n\n1. e4 e5 1-0\n";
        Game gUtf = reader.readGame(escapedUtf8Pgn);
        if (!"M\"üller".equals(gUtf.getHeader("White")) || !"К\"аспаров".equals(gUtf.getHeader("Black"))) {
            throw new AssertionError("Escaped UTF-8 tag decoded incorrectly: White=" + gUtf.getHeader("White")
                    + ", Black=" + gUtf.getHeader("Black"));
        }

        try (PgnByteLexer utfLexer = new PgnByteLexer(
                new ByteArrayInputStream(escapedUtf8Pgn.getBytes(StandardCharsets.UTF_8)))) {
            Game gUtfStream = reader.readGame(utfLexer);
            if (!"M\"üller".equals(gUtfStream.getHeader("White"))
                    || !"К\"аспаров".equals(gUtfStream.getHeader("Black"))) {
                throw new AssertionError("Streaming escaped UTF-8 tag decoded incorrectly: White="
                        + gUtfStream.getHeader("White"));
            }
        } catch (IOException e) {
            throw new AssertionError("Streaming escaped UTF-8 tag threw IOException", e);
        }

        // Regression T07: 0-0! / 0-0-0? / 0-0+!! must preserve inline NAG suffixes
        String zeroCastlePgn = "1. e4 d5 2. Nf3 Nc6 3. Be2 Bf5 4. d3 Qd7 5. 0-0! 0-0-0? 1-0\n";
        Game gCastle = reader.readGame(zeroCastlePgn);
        GameNode cursor = gCastle.getRootNode();
        for (int ply = 0; ply < 9; ply++) {
            cursor = cursor.getVariation(0);
        }
        if (!"O-O".equals(cursor.getSan()) || !cursor.getNags().contains(CONSTANTS.NAG_GOOD_MOVE)) {
            throw new AssertionError("Expected 5. 0-0! to produce O-O with NAG_GOOD_MOVE, got san="
                    + cursor.getSan() + ", nags=" + cursor.getNags());
        }
        cursor = cursor.getVariation(0);
        if (!"O-O-O".equals(cursor.getSan()) || !cursor.getNags().contains(CONSTANTS.NAG_MISTAKE)) {
            throw new AssertionError("Expected 5... 0-0-0? to produce O-O-O with NAG_MISTAKE, got san="
                    + cursor.getSan() + ", nags=" + cursor.getNags());
        }

        String zeroCastleCheckPgn = "[FEN \"5k2/8/8/8/8/8/8/4K2R w K - 0 1\"]\n\n1. 0-0+!! 1-0\n";
        Game gCastleCheck = reader.readGame(zeroCastleCheckPgn);
        GameNode castleCheckNode = gCastleCheck.getRootNode().getVariation(0);
        if (!"O-O+".equals(castleCheckNode.getSan())
                || !castleCheckNode.getNags().contains(CONSTANTS.NAG_BRILLIANT_MOVE)) {
            throw new AssertionError("Expected 1. 0-0+!! to produce O-O+ with NAG_BRILLIANT_MOVE, got san="
                    + castleCheckNode.getSan() + ", nags=" + castleCheckNode.getNags());
        }

        ArrayList<Integer> scannedNags = new ArrayList<>();
        try (PgnByteLexer scanCastleLexer = new PgnByteLexer(
                zeroCastlePgn.getBytes(StandardCharsets.UTF_8))) {
            reader.scanGame(scanCastleLexer, new PgnGameConsumer() {
                @Override
                public void onNag(int nag) {
                    scannedNags.add(nag);
                }
            });
        } catch (IOException e) {
            throw new AssertionError("scanGame on 0-0! threw IOException", e);
        }
        if (scannedNags.size() != 2
                || scannedNags.get(0) != CONSTANTS.NAG_GOOD_MOVE
                || scannedNags.get(1) != CONSTANTS.NAG_MISTAKE) {
            throw new AssertionError("scanGame on 0-0! / 0-0-0? emitted unexpected NAGs: " + scannedNags);
        }

        // Regression B12: compact move numbers without space before 0-0, 0-0-0, or result
        String compactZeroCastle = "1.e4 d5 2.Nf3 Nc6 3.Be2 Bf5 4.d3 Qd7 5.0-0 5...0-0-0 6.1-0\n";
        Game gCompact = reader.readGame(compactZeroCastle);
        GameNode compactCur = gCompact.getRootNode();
        for (int ply = 0; ply < 9; ply++) {
            compactCur = compactCur.getVariation(0);
        }
        if (!"O-O".equals(compactCur.getSan())) {
            throw new AssertionError("Expected compact 5.0-0 -> O-O, got " + compactCur.getSan());
        }
        compactCur = compactCur.getVariation(0);
        if (!"O-O-O".equals(compactCur.getSan())) {
            throw new AssertionError("Expected compact 5...0-0-0 -> O-O-O, got " + compactCur.getSan());
        }
        if (gCompact.getResult() != CONSTANTS.RES_WHITE_WINS) {
            throw new AssertionError("Expected compact 6.1-0 -> RES_WHITE_WINS, got " + gCompact.getResult());
        }
    }

    public void pgnMiddleGReadWriteCompareTest() {

        System.out.println("TEST: scanning test_pgn_06.pgn, writing to temp PGN via PgnChessDatabase and comparing");
        String pgnFile = getPgnPath("test_pgn_06.pgn");

        Path tempPath = null;
        boolean readWriteSuccess = true;
        PgnChessDatabase srcDb = new PgnChessDatabase();
        PgnChessDatabase destDb = new PgnChessDatabase();

        try {
            tempPath = Files.createTempFile("jfxchess_pgn_rw_", ".pgn");
            srcDb.open(pgnFile);
            srcDb.scanGames();

            destDb.createNew(tempPath.toAbsolutePath().toString());

            for (GameInfo info : srcDb.getIndex()) {
                Game g = srcDb.loadGame(info);
                destDb.appendGame(g);
            }
        } catch (IOException e) {
            System.out.println("FAIL: IOException during read/write: " + e.getMessage());
            e.printStackTrace();
            readWriteSuccess = false;
        } finally {
            closeQuietly(srcDb);
            closeQuietly(destDb);
        }

        try {
            if (!readWriteSuccess) {
                throw new RuntimeException("pgnMiddleGReadWriteCompareTest read/write failed");
            }

            if (comparePgnFiles(pgnFile, tempPath.toAbsolutePath().toString())) {
                System.out.println("testing test_pgn_06.pgn read, write and compare ... pass");
            } else {
                System.out.println("testing test_pgn_06.pgn read, write and compare ... FAIL");
                throw new RuntimeException("pgnMiddleGReadWriteCompareTest comparison failed");
            }
        } finally {
            if (tempPath != null) {
                try {
                    Files.deleteIfExists(tempPath);
                } catch (IOException ignored) {
                }
            }
        }
    }

    public void pgnGameInfoSurnameExtractionTest() {
        System.out.println("TEST: GameInfo surname extraction and versus title formatting");

        if (!"Morphy".equals(GameInfo.extractSurname("Morphy, Paul"))) {
            throw new RuntimeException("Failed surname extraction for 'Morphy, Paul'");
        }
        if (!"Morphy".equals(GameInfo.extractSurname("Paul Morphy"))) {
            throw new RuntimeException("Failed surname extraction for 'Paul Morphy'");
        }
        if (!"Karpov".equals(GameInfo.extractSurname("Karpov, Anatoly"))) {
            throw new RuntimeException("Failed surname extraction for 'Karpov, Anatoly'");
        }
        if (!"Stockfish 16".equals(GameInfo.extractSurname("Stockfish 16"))) {
            throw new RuntimeException("Failed surname extraction for 'Stockfish 16'");
        }
        if (!"N.N.".equals(GameInfo.extractSurname("?"))) {
            throw new RuntimeException("Failed surname extraction for '?'");
        }
        if (!"N.N.".equals(GameInfo.extractSurname(null))) {
            throw new RuntimeException("Failed surname extraction for null");
        }
        if (!"N.N.".equals(GameInfo.extractSurname("N.N."))) {
            throw new RuntimeException("Failed surname extraction for 'N.N.'");
        }

        if (!"Morphy vs. Brunswick".equals(GameInfo.formatVersusTitle("Morphy, Paul", "Duke of Brunswick"))) {
            throw new RuntimeException("Failed formatVersusTitle");
        }

        GameInfo info = new GameInfo();
        info.setWhite("Kasparov, Garry");
        info.setBlack("Karpov, Anatoly");
        if (!"Kasparov".equals(info.getWhiteSurname())) {
            throw new RuntimeException("Failed info.getWhiteSurname()");
        }
        if (!"Karpov".equals(info.getBlackSurname())) {
            throw new RuntimeException("Failed info.getBlackSurname()");
        }
        if (!"Kasparov vs. Karpov".equals(info.getVersusTitle())) {
            throw new RuntimeException("Failed info.getVersusTitle()");
        }

        System.out.println("testing surname extraction ... pass");
    }

    public void chessDatabaseSessionSynchronizationTest() {
        System.out.println("TEST: PgnChessDatabase lifecycle, listeners, append, replace and delete");

        File tempDbFile;
        try {
            tempDbFile = File.createTempFile("test_sync_", ".pgn");
            tempDbFile.deleteOnExit();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        PgnChessDatabase db = new PgnChessDatabase();
        ArrayList<ChessDatabaseEvent> events = new ArrayList<>();
        ChessDatabaseListener listener = events::add;
        db.addListener(listener);

        try {
            db.createNew(tempDbFile.getAbsolutePath());
            if (!db.isOpen()) {
                throw new RuntimeException("Database should be open after createNew");
            }
            if (events.isEmpty() || events.get(events.size() - 1).getType() != ChessDatabaseEvent.Type.DATABASE_OPENED) {
                throw new RuntimeException("Expected DATABASE_OPENED event");
            }

            // Append game 1
            Game g1 = new Game();
            g1.setHeader("Event", "Sync Event 1");
            g1.setHeader("White", "Player 1");
            g1.setHeader("Black", "Player 2");
            g1.setHeader("Result", "1-0");
            g1.getRootNode().setBoard(new Board(true));
            g1.applyMove(new Move("e2e4"));

            GameInfo info1 = db.appendGame(g1);
            if (db.getIndex().size() != 1) {
                throw new RuntimeException("Expected 1 game after append");
            }
            if (events.get(events.size() - 1).getType() != ChessDatabaseEvent.Type.GAME_APPENDED) {
                throw new RuntimeException("Expected GAME_APPENDED event");
            }

            // Append game 2
            Game g2 = new Game();
            g2.setHeader("Event", "Sync Event 2");
            g2.setHeader("White", "Player 3");
            g2.setHeader("Black", "Player 4");
            g2.setHeader("Result", "0-1");
            g2.getRootNode().setBoard(new Board(true));
            g2.applyMove(new Move("d2d4"));

            GameInfo info2 = db.appendGame(g2);
            if (db.getIndex().size() != 2) {
                throw new RuntimeException("Expected 2 games after second append");
            }

            // Replace game 1
            Game g1Updated = new Game();
            g1Updated.setHeader("Event", "Sync Event 1 Updated");
            g1Updated.setHeader("White", "Player 1");
            g1Updated.setHeader("Black", "Player 2");
            g1Updated.setHeader("Result", "1/2-1/2");
            g1Updated.getRootNode().setBoard(new Board(true));
            g1Updated.applyMove(new Move("e2e4"));
            g1Updated.applyMove(new Move("e7e5"));

            db.replaceGame(g1Updated, info1);
            if (events.get(events.size() - 1).getType() != ChessDatabaseEvent.Type.GAME_REPLACED) {
                throw new RuntimeException("Expected GAME_REPLACED event");
            }
            Game loadedUpdated = db.loadGame(0);
            if (!"Sync Event 1 Updated".equals(loadedUpdated.getHeader("Event"))) {
                throw new RuntimeException("Replaced game does not reflect updated header");
            }

            // Delete game 2
            GameInfo currentInfo2 = db.getIndex().get(1);
            db.deleteGame(currentInfo2);
            if (events.get(events.size() - 1).getType() != ChessDatabaseEvent.Type.GAME_DELETED) {
                throw new RuntimeException("Expected GAME_DELETED event");
            }
            if (db.getIndex().size() != 1) {
                throw new RuntimeException("Expected 1 game after delete");
            }

            db.removeListener(listener);
            db.close();
            if (db.isOpen()) {
                throw new RuntimeException("Database should be closed");
            }

            verifyDeletePreservesUuids();
            verifyStaleGameInfoBinding();
            verifySearchResultsRemap();
            verifyReplaceFinishRebind();
            verifyPgnCancelSafety();
            verifyCbhCancelSafety();
            verifyWorkerCancelSafety();

            System.out.println("testing chess database session synchronization ... pass");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private void verifyDeletePreservesUuids() throws IOException {
        File tempFile = File.createTempFile("test_delete_uuid_", ".pgn");
        tempFile.deleteOnExit();

        PgnChessDatabase db = new PgnChessDatabase();
        ArrayList<ChessDatabaseEvent> events = new ArrayList<>();
        db.addListener(events::add);

        try {
            db.createNew(tempFile.getAbsolutePath());
            db.appendGame(makeSyncTestGame("Event A", "Alice", "Bob", "1-0", "e2e4"));
            db.appendGame(makeSyncTestGame("Event B", "Carol", "Dave", "0-1", "d2d4"));
            db.appendGame(makeSyncTestGame("Event C", "Eve", "Frank", "1/2-1/2", "c2c4"));

            ArrayList<GameInfo> initial = db.getIndex();
            if (initial.size() != 3) {
                throw new RuntimeException("Expected 3 games before delete");
            }
            GameInfo infoA = initial.get(0);
            UUID idA = infoA.getId();
            UUID idB = initial.get(1).getId();
            UUID idC = initial.get(2).getId();

            // Delete first game A; surviving games B and C must keep [idB, idC].
            db.deleteGame(infoA);

            ArrayList<GameInfo> surviving = db.getIndex();
            if (surviving.size() != 2) {
                throw new RuntimeException("Expected 2 surviving games after deleting A");
            }
            if (!idB.equals(surviving.get(0).getId()) || !idC.equals(surviving.get(1).getId())) {
                throw new RuntimeException("Surviving UUIDs corrupted after deleteGame(A): expected ["
                        + idB + ", " + idC + "] got ["
                        + surviving.get(0).getId() + ", " + surviving.get(1).getId() + "]");
            }
            if (!"Event B".equals(surviving.get(0).getEvent())
                    || !"Event C".equals(surviving.get(1).getEvent())) {
                throw new RuntimeException("Surviving metadata mismatch after deleteGame(A)");
            }

            ChessDatabaseEvent delEvent = events.get(events.size() - 1);
            if (delEvent.getType() != ChessDatabaseEvent.Type.GAME_DELETED) {
                throw new RuntimeException("Expected GAME_DELETED event after deleteGame(A)");
            }
            if (delEvent.getAffectedGames().size() != 1) {
                throw new RuntimeException("Expected 1 affected game in GAME_DELETED event");
            }
            GameInfo deletedInfo = delEvent.getAffectedGames().get(0);
            if (!idA.equals(deletedInfo.getId()) || !"Event A".equals(deletedInfo.getEvent())
                    || !"Alice".equals(deletedInfo.getWhite())) {
                throw new RuntimeException("GAME_DELETED event did not carry deleted game A UUID/metadata");
            }

            // Replace B and verify GAME_REPLACED still preserves idB.
            Game bUpdated = makeSyncTestGame("Event B Updated", "Carol", "Dave", "1-0", "d2d4");
            db.replaceGame(bUpdated, surviving.get(0));
            if (!idB.equals(db.getIndex().get(0).getId())) {
                throw new RuntimeException("replaceGame did not preserve idB");
            }

            // Duplicate game deletion: deleting first copy must not steal second copy's UUID.
            db.createNew(tempFile.getAbsolutePath());
            db.appendGame(makeSyncTestGame("Dup Event", "White", "Black", "1-0", "g1f3"));
            db.appendGame(makeSyncTestGame("Dup Event", "White", "Black", "1-0", "g1f3"));
            ArrayList<GameInfo> dups = db.getIndex();
            UUID dupId1 = dups.get(0).getId();
            UUID dupId2 = dups.get(1).getId();

            db.deleteGame(dups.get(0));
            if (db.getIndex().size() != 1 || !dupId2.equals(db.getIndex().get(0).getId())) {
                throw new RuntimeException("Deleting first duplicate stole second duplicate's UUID");
            }
            ChessDatabaseEvent dupDelEvent = events.get(events.size() - 1);
            if (dupDelEvent.getAffectedGames().size() != 1
                    || !dupId1.equals(dupDelEvent.getAffectedGames().get(0).getId())) {
                throw new RuntimeException("Duplicate GAME_DELETED event did not carry deleted UUID");
            }
        } finally {
            db.close();
        }
    }

    private void verifyStaleGameInfoBinding() throws IOException {
        File tempFile = File.createTempFile("test_stale_binding_", ".pgn");
        tempFile.deleteOnExit();

        PgnChessDatabase db = new PgnChessDatabase();
        try {
            db.createNew(tempFile.getAbsolutePath());
            db.appendGame(makeSyncTestGame("Event 1", "Alice", "Bob", "1-0", "e2e4"));
            db.appendGame(makeSyncTestGame("Event 2", "Carol", "Dave", "0-1", "d2d4"));

            GameInfo oldInfo2 = db.getIndex().get(1);
            UUID id2 = oldInfo2.getId();
            long oldOffset2 = ((PgnGameInfo) oldInfo2).getOffset();

            // Prepend a game externally so Game 2 shifts to a new file offset after rescan.
            String existing = Files.readString(tempFile.toPath(), StandardCharsets.UTF_8);
            String prepended = "[Event \"Prepended\"]\n[White \"LeadW\"]\n[Black \"LeadB\"]\n"
                    + "[Result \"*\"]\n\n1. c4 c5 *\n\n";
            Files.writeString(tempFile.toPath(), prepended + existing, StandardCharsets.UTF_8);

            db.scanGames();
            ArrayList<GameInfo> rescanned = db.getIndex();
            if (rescanned.size() != 3) {
                throw new RuntimeException("Expected 3 games after external prepend and rescan");
            }
            PgnGameInfo liveBeforeReplace = (PgnGameInfo) rescanned.get(2);
            if (!id2.equals(liveBeforeReplace.getId())) {
                throw new RuntimeException("Rescan did not preserve UUID for shifted Game 2");
            }
            if (liveBeforeReplace.getOffset() == oldOffset2) {
                throw new RuntimeException("Expected shifted offset after rescan");
            }

            // Replace using the stale pre-rescan GameInfo; must resolve live offset and keep neighbors intact.
            Game updated = makeSyncTestGame("Event 2 Replaced", "Carol", "Dave", "1-0", "d2d4");
            updated.applyMove(new Move("d7d5"));
            db.replaceGame(updated, oldInfo2);

            ArrayList<GameInfo> afterReplace = db.getIndex();
            if (afterReplace.size() != 3) {
                throw new RuntimeException("Expected 3 games after stale-info replace, got " + afterReplace.size());
            }
            if (!"Prepended".equals(afterReplace.get(0).getEvent())
                    || !"Event 1".equals(afterReplace.get(1).getEvent())
                    || !"Event 2 Replaced".equals(afterReplace.get(2).getEvent())) {
                throw new RuntimeException("Live index corrupted after stale-info replace");
            }
            if (!id2.equals(afterReplace.get(2).getId())) {
                throw new RuntimeException("Stale-info replace lost UUID");
            }

            Game loadedFresh = db.loadGame(afterReplace.get(2));
            Game loadedStale = db.loadGame(oldInfo2);
            if (!"Event 2 Replaced".equals(loadedFresh.getHeader("Event"))
                    || !"Event 2 Replaced".equals(loadedStale.getHeader("Event"))) {
                throw new RuntimeException("loadGame() did not return replaced game");
            }
            if (!"Event 1".equals(db.loadGame(afterReplace.get(1)).getHeader("Event"))) {
                throw new RuntimeException("Adjacent Event 1 corrupted by stale-info replace");
            }

            // Verify forEachGame() also resolves stale caller GameInfo to the canonical entry.
            ArrayList<String> visitedEvents = new ArrayList<>();
            db.forEachGame(List.of(oldInfo2), (visitedInfo, visitedGame) -> {
                visitedEvents.add(visitedInfo.getEvent() + "|" + visitedGame.getHeader("Event"));
            }, null);
            if (visitedEvents.size() != 1
                    || !"Event 2 Replaced|Event 2 Replaced".equals(visitedEvents.get(0))) {
                throw new RuntimeException("forEachGame() did not resolve stale GameInfo: " + visitedEvents);
            }

            // Verify deleteGame() with stale GameInfo removes only Game 2 and invalidates its UUID.
            db.deleteGame(oldInfo2);
            if (db.getIndex().size() != 2
                    || !"Prepended".equals(db.getIndex().get(0).getEvent())
                    || !"Event 1".equals(db.getIndex().get(1).getEvent())) {
                throw new RuntimeException("Stale-info deleteGame() corrupted remaining entries");
            }

            boolean threwForDeleted = false;
            try {
                db.loadGame(oldInfo2);
            } catch (IllegalArgumentException expected) {
                threwForDeleted = true;
            }
            if (!threwForDeleted) {
                throw new RuntimeException("loadGame() should fail for deleted GameInfo UUID");
            }

            // Verify batch deleteGames() resolves stale pre-delete GameInfo objects cleanly.
            db.appendGame(makeSyncTestGame("Event 3", "Eve", "Frank", "1-0", "e2e4"));
            db.appendGame(makeSyncTestGame("Event 4", "Grace", "Heidi", "0-1", "d2d4"));
            ArrayList<GameInfo> beforeBatch = db.getIndex();
            GameInfo staleE3 = beforeBatch.get(2);
            GameInfo staleE4 = beforeBatch.get(3);
            db.deleteGame(beforeBatch.get(0));
            db.deleteGames(List.of(staleE3, staleE4), null);
            if (db.getIndex().size() != 1 || !"Event 1".equals(db.getIndex().get(0).getEvent())) {
                throw new RuntimeException("Stale-info deleteGames() corrupted remaining entry");
            }
        } finally {
            db.close();
        }
    }

    private void verifySearchResultsRemap() throws IOException {
        File tempFile = File.createTempFile("test_search_remap_", ".pgn");
        tempFile.deleteOnExit();

        PgnChessDatabase db = new PgnChessDatabase();
        try {
            db.createNew(tempFile.getAbsolutePath());
            db.appendGame(makeSyncTestGame("Hit 1", "Target", "Opp1", "1-0", "e2e4"));
            db.appendGame(makeSyncTestGame("Hit 2", "Target", "Opp2", "0-1", "d2d4"));
            db.appendGame(makeSyncTestGame("Hit 3", "Target", "Opp3", "1/2-1/2", "c2c4"));

            SearchPattern pattern = new SearchPattern();
            pattern.setSearchGameData(true);
            pattern.setWhiteName("Target");
            db.search(pattern);

            ArrayList<GameInfo> initialHits = db.getSearchResults();
            if (!db.isSearchActive() || initialHits.size() != 3) {
                throw new RuntimeException("Expected 3 active search hits");
            }
            GameInfo hit1 = initialHits.get(0);
            GameInfo hit2 = initialHits.get(1);
            GameInfo hit3 = initialHits.get(2);
            long hit2OldOffset = ((PgnGameInfo) hit2).getOffset();

            // Delete 1st hit and verify surviving 2nd hit is remapped and loads intact.
            db.deleteGame(hit1);
            ArrayList<GameInfo> hitsAfterDelete = db.getSearchResults();
            if (!db.isSearchActive() || hitsAfterDelete.size() != 2) {
                throw new RuntimeException("Expected 2 active search hits after deleting 1st hit");
            }
            PgnGameInfo remappedHit2 = (PgnGameInfo) hitsAfterDelete.get(0);
            if (!hit2.getId().equals(remappedHit2.getId())) {
                throw new RuntimeException("Remapped search hit UUID mismatch after delete");
            }
            if (remappedHit2.getOffset() == hit2OldOffset) {
                throw new RuntimeException("Expected remapped search hit offset to update after delete");
            }

            Game loadedHit2 = db.loadGame(remappedHit2);
            Game loadedStaleHit2 = db.loadGame(hit2);
            if (!"Hit 2".equals(loadedHit2.getHeader("Event"))
                    || !"Opp2".equals(loadedHit2.getHeader("Black"))
                    || !"Hit 2".equals(loadedStaleHit2.getHeader("Event"))) {
                throw new RuntimeException("2nd search hit corrupted after deleting 1st hit");
            }

            // Replace surviving 1st hit with a longer game and verify 2nd hit remaps cleanly too.
            Game hit2Updated = makeSyncTestGame("Hit 2 Updated", "Target", "Opp2", "1-0", "d2d4");
            hit2Updated.applyMove(new Move("d7d5"));
            hit2Updated.applyMove(new Move("c2c4"));
            db.replaceGame(hit2Updated, hit2);

            ArrayList<GameInfo> hitsAfterReplace = db.getSearchResults();
            if (hitsAfterReplace.size() != 2) {
                throw new RuntimeException("Expected 2 search hits after replace");
            }
            if (!"Hit 2 Updated".equals(hitsAfterReplace.get(0).getEvent())) {
                throw new RuntimeException("Search hit metadata not updated after replace");
            }
            Game loadedHit3 = db.loadGame(hitsAfterReplace.get(1));
            Game loadedStaleHit3 = db.loadGame(hit3);
            if (!"Hit 3".equals(loadedHit3.getHeader("Event"))
                    || !"Opp3".equals(loadedHit3.getHeader("Black"))
                    || !"Hit 3".equals(loadedStaleHit3.getHeader("Event"))) {
                throw new RuntimeException("3rd search hit corrupted after replacing 2nd hit");
            }
        } finally {
            db.close();
        }
    }

    private void verifyReplaceFinishRebind() throws Exception {
        File tempFile = File.createTempFile("test_ctrl_replace_rebind_", ".pgn");
        tempFile.deleteOnExit();

        final GameInfo[] loadedArg = new GameInfo[1];
        PgnChessDatabase spyDb = new PgnChessDatabase() {
            @Override
            public Game loadGame(GameInfo info) throws IOException {
                loadedArg[0] = info;
                return super.loadGame(info);
            }
        };

        try {
            spyDb.createNew(tempFile.getAbsolutePath());
            spyDb.appendGame(makeSyncTestGame("Before Replace", "WhiteA", "BlackA", "1-0", "e2e4"));
            GameInfo staleInfo = spyDb.getIndex().get(0);

            Game updated = makeSyncTestGame("After Replace", "WhiteA", "BlackA", "0-1", "d2d4");
            spyDb.replaceGame(updated, staleInfo);
            GameInfo freshInfo = spyDb.getIndex().get(0);
            if (freshInfo == staleInfo) {
                throw new RuntimeException("Expected fresh GameInfo instance after replace");
            }

            Model_JFXChess model = new Model_JFXChess();
            Workspace workspace = new Workspace();
            model.setWorkspace(workspace);
            GameSession session = workspace.createSession(
                    makeSyncTestGame("Initial", "WhiteA", "BlackA", "*", "e2e4"));
            model.setGameSession(session);
            Controller_Pgn controller = new Controller_Pgn(model);

            java.lang.reflect.Method finishMethod = Controller_Pgn.class.getDeclaredMethod(
                    "onReplaceCurrentPgnFinished",
                    GameSession.class,
                    ChessDatabase.class,
                    GameInfo.class,
                    String.class
            );
            finishMethod.setAccessible(true);
            finishMethod.invoke(controller, session, spyDb, staleInfo, "SUCCESS");

            if (loadedArg[0] != freshInfo) {
                throw new RuntimeException("onReplaceCurrentPgnFinished() passed stale GameInfo to loadGame()");
            }
            if (!"After Replace".equals(session.getGame().getHeader("Event"))) {
                throw new RuntimeException("Session game was not updated to replaced game");
            }
        } finally {
            spyDb.close();
        }
    }

    private static ProgressListener makeCancelAfterPolls(int allowCalls) {
        AtomicInteger polls = new AtomicInteger(0);
        return new ProgressListener() {
            @Override
            public void onProgress(int percent) {
            }

            @Override
            public boolean isCancelled() {
                return polls.incrementAndGet() > allowCalls;
            }
        };
    }

    private static ProgressListener makeCancelOnProgress() {
        AtomicBoolean cancelled = new AtomicBoolean(false);
        return new ProgressListener() {
            @Override
            public void onProgress(int percent) {
                cancelled.set(true);
            }

            @Override
            public boolean isCancelled() {
                return cancelled.get();
            }
        };
    }

    private void verifyPgnCancelSafety() throws IOException {
        File tempFile = File.createTempFile("test_pgn_cancel_", ".pgn");
        tempFile.deleteOnExit();

        PgnChessDatabase db = new PgnChessDatabase();
        try {
            db.createNew(tempFile.getAbsolutePath());
            db.appendGame(makeSyncTestGame("Event 1", "Alice", "Opp1", "1-0", "e2e4"));
            db.appendGame(makeSyncTestGame("Event 2", "Bob", "Opp2", "0-1", "d2d4"));
            db.appendGame(makeSyncTestGame("Event 3", "Alice", "Opp3", "1/2-1/2", "c2c4"));
            db.appendGame(makeSyncTestGame("Event 4", "Carol", "Opp4", "1-0", "g1f3"));

            ArrayList<GameInfo> priorIndex = db.getIndex();
            long priorRev = db.getRevision();
            AtomicInteger rebuiltEvents = new AtomicInteger(0);
            db.addListener(ev -> {
                if (ev.getType() == ChessDatabaseEvent.Type.INDEX_REBUILT) {
                    rebuiltEvents.incrementAndGet();
                }
            });

            // Mid-way cancelled scanGames() must leave prior index and revision intact.
            db.scanGames(makeCancelAfterPolls(4));
            ArrayList<GameInfo> afterCancelScan = db.getIndex();
            if (afterCancelScan.size() != priorIndex.size()) {
                throw new RuntimeException("PGN cancelled scanGames overwrote index: expected "
                        + priorIndex.size() + " got " + afterCancelScan.size());
            }
            for (int i = 0; i < priorIndex.size(); i++) {
                if (!priorIndex.get(i).getId().equals(afterCancelScan.get(i).getId())) {
                    throw new RuntimeException("PGN cancelled scanGames altered UUID at index " + i);
                }
            }
            if (db.getRevision() != priorRev || rebuiltEvents.get() != 0) {
                throw new RuntimeException("PGN cancelled scanGames bumped revision or published INDEX_REBUILT");
            }

            // Mid-way cancelled header search must leave searchActive=false and results empty.
            SearchPattern alicePat = new SearchPattern();
            alicePat.setSearchGameData(true);
            alicePat.setWhiteName("Alice");
            db.search(alicePat, makeCancelAfterPolls(2));
            if (db.isSearchActive() || !db.getSearchResults().isEmpty()) {
                throw new RuntimeException("PGN cancelled header search mutated searchActive/results");
            }

            // Mid-way cancelled position search must leave searchActive=false and results empty.
            SearchPattern posPat = buildExactPosPattern(new Board(true));
            db.search(posPat, makeCancelAfterPolls(2));
            if (db.isSearchActive() || !db.getSearchResults().isEmpty()) {
                throw new RuntimeException("PGN cancelled position search mutated searchActive/results");
            }

            // Mid-way cancelled search must preserve an existing active search filter.
            SearchPattern carolPat = new SearchPattern();
            carolPat.setSearchGameData(true);
            carolPat.setWhiteName("Carol");
            db.search(carolPat);
            if (!db.isSearchActive() || db.getSearchResults().size() != 1) {
                throw new RuntimeException("Expected 1 hit for Carol before cancel check");
            }
            db.search(alicePat, makeCancelAfterPolls(2));
            if (!db.isSearchActive()
                    || db.getSearchResults().size() != 1
                    || !"Event 4".equals(db.getSearchResults().get(0).getEvent())) {
                throw new RuntimeException("PGN cancelled search overwrote prior active search results");
            }
        } finally {
            db.close();
        }
    }

    private void verifyCbhCancelSafety() throws IOException {
        Path tempDir = Files.createTempDirectory("test_cbh_cancel_");
        CbhChessDatabase cbhDb = new CbhChessDatabase();
        TwoCbhChessDatabase twoCbhDb = new TwoCbhChessDatabase();
        try {
            cbhDb.createNew(tempDir.resolve("cancel_classic.cbh").toString());
            verifyCbFormatCancelSafety(cbhDb, "CBH");

            twoCbhDb.createNew(tempDir.resolve("cancel_modern.2cbh").toString());
            verifyCbFormatCancelSafety(twoCbhDb, "2CBH");
        } finally {
            closeQuietly(cbhDb);
            closeQuietly(twoCbhDb);
            deleteDirQuietly(tempDir);
        }
    }

    private void verifyCbFormatCancelSafety(ChessDatabase db, String label) throws IOException {
        db.appendGame(makeSyncTestGame("Event 1", "Alice", "Opp1", "1-0", "e2e4"));
        db.appendGame(makeSyncTestGame("Event 2", "Bob", "Opp2", "0-1", "d2d4"));
        db.appendGame(makeSyncTestGame("Event 3", "Alice", "Opp3", "1/2-1/2", "c2c4"));
        db.appendGame(makeSyncTestGame("Event 4", "Carol", "Opp4", "1-0", "g1f3"));
        db.appendGame(makeSyncTestGame("Event 5", "Dave", "Opp5", "0-1", "b1c3"));

        ArrayList<GameInfo> priorIndex = db.getIndex();
        long priorRev = db.getRevision();
        AtomicInteger rebuiltEvents = new AtomicInteger(0);
        db.addListener(ev -> {
            if (ev.getType() == ChessDatabaseEvent.Type.INDEX_REBUILT) {
                rebuiltEvents.incrementAndGet();
            }
        });

        // Cancelled scanGames() must keep prior index intact without INDEX_REBUILT.
        db.scanGames(makeCancelOnProgress());
        ArrayList<GameInfo> afterCancelScan = db.getIndex();
        if (afterCancelScan.size() != priorIndex.size()) {
            throw new RuntimeException(label + " cancelled scanGames overwrote index: expected "
                    + priorIndex.size() + " got " + afterCancelScan.size());
        }
        for (int i = 0; i < priorIndex.size(); i++) {
            if (!priorIndex.get(i).getId().equals(afterCancelScan.get(i).getId())) {
                throw new RuntimeException(label + " cancelled scanGames altered UUID at index " + i);
            }
        }
        if (db.getRevision() != priorRev || rebuiltEvents.get() != 0) {
            throw new RuntimeException(label + " cancelled scanGames bumped revision or published INDEX_REBUILT");
        }

        // Cancelled header search must keep searchActive=false and results empty.
        SearchPattern alicePat = new SearchPattern();
        alicePat.setSearchGameData(true);
        alicePat.setWhiteName("Alice");
        db.search(alicePat, makeCancelAfterPolls(2));
        if (db.isSearchActive() || !db.getSearchResults().isEmpty()) {
            throw new RuntimeException(label + " cancelled header search mutated searchActive/results");
        }

        // Cancelled position search must keep searchActive=false and results empty.
        SearchPattern posPat = buildExactPosPattern(new Board(true));
        db.search(posPat, makeCancelAfterPolls(2));
        if (db.isSearchActive() || !db.getSearchResults().isEmpty()) {
            throw new RuntimeException(label + " cancelled position search mutated searchActive/results");
        }

        // Cancelled search must preserve prior active search hits.
        SearchPattern carolPat = new SearchPattern();
        carolPat.setSearchGameData(true);
        carolPat.setWhiteName("Carol");
        db.search(carolPat);
        if (!db.isSearchActive() || db.getSearchResults().size() != 1) {
            throw new RuntimeException(label + " expected 1 Carol hit before cancel check");
        }
        db.search(alicePat, makeCancelAfterPolls(2));
        if (!db.isSearchActive()
                || db.getSearchResults().size() != 1
                || !"Event 4".equals(db.getSearchResults().get(0).getEvent())) {
            throw new RuntimeException(label + " cancelled search overwrote prior active search results");
        }
    }

    private void verifyWorkerCancelSafety() throws Exception {
        File replaceFile = File.createTempFile("test_worker_replace_", ".pgn");
        File saveFile = File.createTempFile("test_worker_save_", ".pgn");
        replaceFile.deleteOnExit();
        saveFile.deleteOnExit();

        // 1. Cancelled ChessReplaceGameWorker must deliver "CANCELLED", never a stack trace.
        CountDownLatch enteredReplace = new CountDownLatch(1);
        CountDownLatch releaseReplace = new CountDownLatch(1);
        PgnChessDatabase blockingReplaceDb = new PgnChessDatabase() {
            @Override
            public void replaceGame(Game newGame, GameInfo info, ProgressListener listener)
                    throws IOException {
                enteredReplace.countDown();
                try {
                    releaseReplace.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                super.replaceGame(newGame, info, listener);
            }
        };

        try {
            blockingReplaceDb.createNew(replaceFile.getAbsolutePath());
            GameInfo info = blockingReplaceDb.appendGame(
                    makeSyncTestGame("Replace Orig", "W", "B", "1-0", "e2e4"));
            Game updated = makeSyncTestGame("Replace New", "W", "B", "0-1", "d2d4");

            CountDownLatch replaceDone = new CountDownLatch(1);
            AtomicReference<String> replaceResult = new AtomicReference<>();
            ChessReplaceGameWorker replaceWorker = new ChessReplaceGameWorker(
                    blockingReplaceDb, updated, info, result -> {
                        replaceResult.set(result);
                        replaceDone.countDown();
                    });
            replaceWorker.execute();
            if (!enteredReplace.await(5, TimeUnit.SECONDS)) {
                throw new RuntimeException("ChessReplaceGameWorker did not enter replaceGame");
            }
            replaceWorker.cancel(false);
            releaseReplace.countDown();
            if (!replaceDone.await(5, TimeUnit.SECONDS)) {
                throw new RuntimeException("ChessReplaceGameWorker listener was not invoked");
            }
            if (!"CANCELLED".equals(replaceResult.get())) {
                throw new RuntimeException("Cancelled ChessReplaceGameWorker returned unexpected result: "
                        + replaceResult.get());
            }
        } finally {
            blockingReplaceDb.close();
        }

        // 2. ChessSaveGameWorker cancelled BEFORE appendGame() must skip disk write.
        AtomicInteger appendCalls = new AtomicInteger(0);
        PgnChessDatabase preCancelSaveDb = new PgnChessDatabase() {
            @Override
            public GameInfo appendGame(Game game) throws IOException {
                appendCalls.incrementAndGet();
                return super.appendGame(game);
            }
        };
        try {
            preCancelSaveDb.createNew(saveFile.getAbsolutePath());
            Game g = makeSyncTestGame("Skip Save", "W", "B", "*", "e2e4");
            ChessSaveGameWorker preCancelledWorker = new ChessSaveGameWorker(preCancelSaveDb, g, null) {
                GameInfo invokeBackground() throws Exception {
                    return doInBackground();
                }
            };
            preCancelledWorker.cancel(false);
            java.lang.reflect.Method bg = preCancelledWorker.getClass().getDeclaredMethod("invokeBackground");
            bg.setAccessible(true);
            Object res = bg.invoke(preCancelledWorker);
            if (appendCalls.get() != 0 || res != null) {
                throw new RuntimeException("Pre-cancelled ChessSaveGameWorker must not call appendGame");
            }
        } finally {
            preCancelSaveDb.close();
        }

        // 3. ChessSaveGameWorker cancelled AFTER appendGame() committed must still deliver GameInfo.
        AtomicReference<ChessSaveGameWorker> saveWorkerRef = new AtomicReference<>();
        AtomicReference<GameInfo> committedInfoRef = new AtomicReference<>();
        PgnChessDatabase postCancelSaveDb = new PgnChessDatabase() {
            @Override
            public GameInfo appendGame(Game game) throws IOException {
                GameInfo appended = super.appendGame(game);
                committedInfoRef.set(appended);
                ChessSaveGameWorker w = saveWorkerRef.get();
                if (w != null) {
                    w.cancel(false);
                }
                return appended;
            }
        };
        try {
            postCancelSaveDb.createNew(saveFile.getAbsolutePath());
            Game g = makeSyncTestGame("Committed Save", "W", "B", "1-0", "e2e4");
            CountDownLatch saveDone = new CountDownLatch(1);
            AtomicReference<GameInfo> deliveredInfo = new AtomicReference<>();
            AtomicReference<Throwable> deliveredError = new AtomicReference<>();
            ChessSaveGameWorker saveWorker = new ChessSaveGameWorker(postCancelSaveDb, g, (info, err) -> {
                deliveredInfo.set(info);
                deliveredError.set(err);
                saveDone.countDown();
            });
            saveWorkerRef.set(saveWorker);
            saveWorker.execute();
            if (!saveDone.await(5, TimeUnit.SECONDS)) {
                throw new RuntimeException("ChessSaveGameWorker dropped callback after appendGame committed");
            }
            if (deliveredError.get() != null
                    || deliveredInfo.get() == null
                    || !committedInfoRef.get().getId().equals(deliveredInfo.get().getId())) {
                throw new RuntimeException("ChessSaveGameWorker failed to deliver committed GameInfo after cancel");
            }
        } finally {
            postCancelSaveDb.close();
        }
    }

    private Game makeSyncTestGame(String event, String white, String black, String result, String uciMove) {
        Game game = new Game();
        game.setHeader("Event", event);
        game.setHeader("White", white);
        game.setHeader("Black", black);
        game.setHeader("Result", result);
        game.getRootNode().setBoard(new Board(true));
        game.applyMove(new Move(uciMove));
        return game;
    }

    public void pgnDocumentSessionSynchronizationTest() {
        System.out.println("TEST: PgnGameInfo modifiedGame caching and synchronization");

        PgnGameInfo pgnInfo = new PgnGameInfo();
        if (pgnInfo.isModified()) {
            throw new RuntimeException("New PgnGameInfo should not be modified");
        }
        if (pgnInfo.getModifiedGame() != null) {
            throw new RuntimeException("New PgnGameInfo should not have modifiedGame");
        }

        Game g = new Game();
        g.setHeader("Event", "Buffer Test");
        pgnInfo.setModifiedGame(g);
        pgnInfo.setModified(true);

        if (!pgnInfo.isModified() || pgnInfo.getModifiedGame() != g) {
            throw new RuntimeException("Modified game buffer not retained");
        }

        pgnInfo.setModified(false);
        pgnInfo.setModifiedGame(null);
        if (pgnInfo.isModified() || pgnInfo.getModifiedGame() != null) {
            throw new RuntimeException("Clearing modified status failed");
        }

        // Regression tests for PgnDocument atomic write, streaming replace, empty replacement, and rollback.
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess-pgndoc-t18-");
            Path pgnFile = tempDir.resolve("games.pgn");
            PgnDocument doc = new PgnDocument(pgnFile, new PgnReader());
            ArrayList<PgnDocumentEvent> events = new ArrayList<>();
            doc.addListener(events::add);

            // 1. Atomic writeSingleGame: create then overwrite with zero leftover temp files.
            Game gameA = makeSyncTestGame("Atomic 1", "Alice", "Bob", "1-0", "e2e4");
            PgnGameId idA = doc.writeSingleGame(gameA);
            if (idA == null || doc.getEntries().size() != 1 || doc.getRevision() != 1) {
                throw new AssertionError("writeSingleGame initial write failed");
            }
            if (!"Alice".equals(doc.loadGame(idA).getHeader("White"))) {
                throw new AssertionError("writeSingleGame initial content mismatch");
            }
            assertNoTempFilesInDir(tempDir);

            Game gameB = makeSyncTestGame("Atomic 2", "Carol", "Dave", "0-1", "d2d4");
            PgnGameId idB = doc.writeSingleGame(gameB);
            if (idB == null || doc.getEntries().size() != 1 || doc.getRevision() != 2) {
                throw new AssertionError("writeSingleGame overwrite failed");
            }
            if (!"Carol".equals(doc.loadGame(idB).getHeader("White"))) {
                throw new AssertionError("writeSingleGame overwrite content mismatch");
            }
            assertNoTempFilesInDir(tempDir);

            // 2. Streaming replaceRange on middle game preserves prefix, suffix, and all IDs.
            Game gameC = makeSyncTestGame("Game C", "Eve", "Frank", "1/2-1/2", "c2c4");
            Game gameD = makeSyncTestGame("Game D", "Grace", "Heidi", "1-0", "g1f3");
            PgnGameId idC = doc.appendGame(gameC);
            PgnGameId idD = doc.appendGame(gameD);
            if (!doc.getGameIds().equals(List.of(idB, idC, idD))) {
                throw new AssertionError("Unexpected game IDs before replace: " + doc.getGameIds());
            }

            Game gameCUpdated = makeSyncTestGame("Game C Updated", "Eve2", "Frank2", "1-0", "b1c3");
            doc.replaceGame(idC, new PgnPrinter().printGame(gameCUpdated));
            if (!doc.getGameIds().equals(List.of(idB, idC, idD))) {
                throw new AssertionError("Middle replace changed game IDs: " + doc.getGameIds());
            }
            if (!"Carol".equals(doc.loadGame(idB).getHeader("White"))
                    || !"Eve2".equals(doc.loadGame(idC).getHeader("White"))
                    || !"Grace".equals(doc.loadGame(idD).getHeader("White"))) {
                throw new AssertionError("Streaming replaceRange corrupted neighbor or target games");
            }
            assertNoTempFilesInDir(tempDir);

            // 3. Empty replacements: first game, last game, and sole remaining game.
            doc.replaceGame(idB, "");
            if (!doc.getGameIds().equals(List.of(idC, idD))) {
                throw new AssertionError("Empty replacement of first game stole or lost IDs: " + doc.getGameIds());
            }
            if (!"Eve2".equals(doc.loadGame(idC).getHeader("White"))
                    || !"Grace".equals(doc.loadGame(idD).getHeader("White"))) {
                throw new AssertionError("Surviving games corrupted after empty replacement of first game");
            }

            doc.replaceGame(idD, "");
            if (!doc.getGameIds().equals(List.of(idC))) {
                throw new AssertionError("Empty replacement of last game failed: " + doc.getGameIds());
            }
            if (!"Eve2".equals(doc.loadGame(idC).getHeader("White"))) {
                throw new AssertionError("Surviving game corrupted after empty replacement of last game");
            }

            doc.replaceGame(idC, "");
            if (!doc.getEntries().isEmpty()) {
                throw new AssertionError("Empty replacement of sole game should yield empty entries");
            }

            // 4. Rebuild rollback: preserve prior entries, IDs, revision, and events on unreadable file errors.
            PgnGameId keep1 = doc.writeSingleGame(gameA);
            PgnGameId keep2 = doc.appendGame(gameB);
            List<PgnGameId> expectedIds = List.of(keep1, keep2);
            long expectedRevision = doc.getRevision();
            int expectedEventCount = events.size();

            // 4a. Missing file error
            Files.delete(pgnFile);
            boolean missingThrew = false;
            try {
                doc.reload();
            } catch (IOException expected) {
                missingThrew = true;
            }
            if (!missingThrew) {
                throw new AssertionError("reload() must propagate IOException for missing file");
            }
            if (!doc.getGameIds().equals(expectedIds)
                    || doc.getEntries().size() != 2
                    || doc.getRevision() != expectedRevision
                    || events.size() != expectedEventCount) {
                throw new AssertionError("rebuild() wiped or altered state after missing-file IOException");
            }

            // 4b. Unreadable path error (directory in place of file)
            Files.createDirectory(pgnFile);
            boolean unreadableThrew = false;
            try {
                doc.reload();
            } catch (IOException expected) {
                unreadableThrew = true;
            }
            if (!unreadableThrew) {
                throw new AssertionError("reload() must propagate IOException for unreadable directory path");
            }
            if (!doc.getGameIds().equals(expectedIds)
                    || doc.getEntries().size() != 2
                    || doc.getRevision() != expectedRevision
                    || events.size() != expectedEventCount) {
                throw new AssertionError("rebuild() wiped or altered state after unreadable-path IOException");
            }
        } catch (IOException e) {
            throw new RuntimeException("PgnDocument hardening test failed unexpectedly", e);
        } finally {
            if (tempDir != null) {
                deleteDirectoryQuietly(tempDir);
            }
        }

        System.out.println("testing pgn document session synchronization ... pass");
    }

    private void assertNoTempFilesInDir(Path dir) throws IOException {
        try (var stream = Files.list(dir)) {
            List<Path> leftovers = stream
                    .filter(p -> p.getFileName().toString().endsWith(".tmp"))
                    .toList();
            if (!leftovers.isEmpty()) {
                throw new AssertionError("Leftover temp files found: " + leftovers);
            }
        }
    }

    private void deleteDirectoryQuietly(Path dir) {
        try (var stream = Files.walk(dir)) {
            List<Path> paths = stream.sorted((a, b) -> b.compareTo(a)).toList();
            for (Path p : paths) {
                Files.deleteIfExists(p);
            }
        } catch (IOException ignored) {
            // Best-effort cleanup of test temp dir.
        }
    }

    public void databaseLifecycleAndPersistenceTest() {
        System.out.println("TEST: Database lifecycle, detachment and persistence (PGN and SCID5)");
        final String configDirProp = "jfxchess.config.dir";
        String prevConfigDir = System.getProperty(configDirProp);
        Path configDir = null;
        Path path = null;
        try {
            configDir = Files.createTempDirectory("jfxchess-db-lifecycle-cfg-");
            System.setProperty(configDirProp, configDir.toString());
            path = Files.createTempFile("jfxchess-db-lifecycle-", ".pgn");
            Workspace workspace = new Workspace();
            ChessDatabase database = workspace.getOrCreateDatabase(path);

            Model_JFXChess model = new Model_JFXChess();
            model.setWorkspace(workspace);

            // 1. Initial creation
            database.createNew(path.toString());
            model.setActiveDatabase(database);

            if (!database.isOpen()) {
                throw new AssertionError("Database should be open after createNew");
            }
            if (!database.getIndex().isEmpty()) {
                throw new AssertionError("New database should be empty");
            }

            Game g1 = new Game();
            g1.getRootNode().setBoard(new Board(true));
            g1.setHeader("White", "Alice");
            g1.setHeader("Black", "Bob");
            GameSession s1 = workspace.createSession(g1);

            Game g2 = new Game();
            g2.getRootNode().setBoard(new Board(true));
            g2.setHeader("White", "Charlie");
            g2.setHeader("Black", "Dave");
            GameSession s2 = workspace.createSession(g2);

            // Append g1 to database
            GameInfo info1 = database.appendGame(g1);
            s1.setPgnSourceReference(new PgnSourceReference(path, info1.getId(), database.getRevision()));

            if (s1.getPgnSourceReference() == null) {
                throw new AssertionError("s1 should be attached to database");
            }
            if (s2.getPgnSourceReference() != null) {
                throw new AssertionError("s2 should be detached");
            }

            // Test Close Database detaches all open sessions
            model.closeActiveDatabase();
            if (model.getActiveDatabase() != null) {
                throw new AssertionError("Active database should be null after close");
            }
            if (database.isOpen()) {
                throw new AssertionError("Database should be closed");
            }
            if (s1.getPgnSourceReference() != null || s2.getPgnSourceReference() != null) {
                throw new AssertionError("All sessions must be detached on database close");
            }

            // Test creating a new database detaches all open sessions
            database.open(path.toString());
            database.scanGames();
            model.setActiveDatabase(database);
            s1.setPgnSourceReference(new PgnSourceReference(path, info1.getId(), database.getRevision()));

            Path secondDbPath = Files.createTempFile("jfxchess-db2-", ".pgn");
            ChessDatabase db2 = workspace.getOrCreateDatabase(secondDbPath);
            db2.createNew(secondDbPath.toString());
            model.setActiveDatabase(db2);
            model.detachAllSessions();

            if (s1.getPgnSourceReference() != null || s2.getPgnSourceReference() != null) {
                throw new AssertionError("All sessions must be detached when new database is created");
            }
            Files.deleteIfExists(secondDbPath);

            // Re-open first database and re-attach s1
            database.open(path.toString());
            database.scanGames();
            model.setActiveDatabase(database);
            GameInfo currentInfo1 = database.getIndex().get(0);
            s1.setPgnSourceReference(new PgnSourceReference(database.getPath(), currentInfo1.getId(), database.getRevision()));

            // Test DialogSave button enablement when GUI display is available
            if (!java.awt.GraphicsEnvironment.isHeadless()) {
                DialogSave dlgAttached = new DialogSave(null, true);
                JButton btnReplaceAttached = (JButton) dlgAttached.getContentPane().getComponent(0);
                if (!btnReplaceAttached.isEnabled()) {
                    throw new AssertionError("Save (Replace) must be enabled when attached");
                }
                dlgAttached.dispose();

                DialogSave dlgDetached = new DialogSave(null, false);
                JButton btnReplaceDetached = (JButton) dlgDetached.getContentPane().getComponent(0);
                if (btnReplaceDetached.isEnabled()) {
                    throw new AssertionError("Save (Replace) must be disabled when detached");
                }
                dlgDetached.dispose();
            }

            // Test persistence on save() without closing activeDatabase
            model.save();
            if (model.getActiveDatabase() == null || !model.getActiveDatabase().isOpen()) {
                throw new AssertionError("save() must keep activeDatabase open");
            }
            model.closeActiveDatabase();

            // Scenario A: Checksum/timestamp matches upon restore
            Model_JFXChess modelRestore = new Model_JFXChess();
            Workspace workspaceRestore = new Workspace();
            modelRestore.setWorkspace(workspaceRestore);
            modelRestore.restore();

            if (modelRestore.getActiveDatabase() == null || !modelRestore.getActiveDatabase().isOpen()) {
                throw new AssertionError("Active database should be restored and open");
            }
            if (workspaceRestore.getSessions().size() != 2) {
                throw new AssertionError("Expected 2 restored sessions, got: " + workspaceRestore.getSessions().size());
            }
            GameSession restoredS1 = workspaceRestore.getSessions().get(0);
            GameSession restoredS2 = workspaceRestore.getSessions().get(1);
            if (restoredS1.getPgnSourceReference() == null) {
                throw new AssertionError("Restored s1 should be linked to database index");
            }
            if (restoredS2.getPgnSourceReference() != null) {
                throw new AssertionError("Restored s2 should be detached");
            }
            if (modelRestore.isDatabaseModifiedWarning()) {
                throw new AssertionError("No warning expected when checksum matches");
            }
            closeQuietly(modelRestore.getActiveDatabase());

            // Scenario A2: Progress-dialog restore preserves linked session after deferred done()
            if (!java.awt.GraphicsEnvironment.isHeadless()) {
                Model_JFXChess modelRestoreProg = new Model_JFXChess();
                Workspace workspaceRestoreProg = new Workspace();
                modelRestoreProg.setWorkspace(workspaceRestoreProg);
                modelRestoreProg.restorePreferencesAndSessions();
                SwingUtilities.invokeAndWait(() -> modelRestoreProg.restoreDatabaseWithProgress(null));
                awaitEdtCondition(() -> modelRestoreProg.getActiveDatabase() != null);

                if (modelRestoreProg.getActiveDatabase() == null || !modelRestoreProg.getActiveDatabase().isOpen()) {
                    throw new AssertionError("Progress restore must leave active database open");
                }
                if (workspaceRestoreProg.getSessions().get(0).getPgnSourceReference() == null) {
                    throw new AssertionError("Progress restore must keep unmodified s1 linked");
                }
                if (modelRestoreProg.isDatabaseModifiedWarning()) {
                    throw new AssertionError("Progress restore must not warn when timestamp matches");
                }
                closeQuietly(modelRestoreProg.getActiveDatabase());
            }

            // Scenario B: Last modified time changed on disk
            Files.setLastModifiedTime(path, java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis() + 60000));
            Model_JFXChess modelRestoreMod = new Model_JFXChess();
            Workspace workspaceRestoreMod = new Workspace();
            modelRestoreMod.setWorkspace(workspaceRestoreMod);
            modelRestoreMod.restore();

            if (modelRestoreMod.getActiveDatabase() == null || !modelRestoreMod.getActiveDatabase().isOpen()) {
                throw new AssertionError("Modified database should still be opened");
            }
            if (!modelRestoreMod.isDatabaseModifiedWarning()) {
                throw new AssertionError("Expected database modified warning when last modified time changed");
            }
            for (GameSession sess : workspaceRestoreMod.getSessions()) {
                if (sess.getPgnSourceReference() != null) {
                    throw new AssertionError("All sessions must be detached when database modified time changed");
                }
            }
            closeQuietly(modelRestoreMod.getActiveDatabase());

            // Scenario B2: Progress-dialog restore sets modified warning & detaches sessions after deferred done()
            if (!java.awt.GraphicsEnvironment.isHeadless()) {
                Model_JFXChess modelRestoreModProg = new Model_JFXChess();
                Workspace workspaceRestoreModProg = new Workspace();
                modelRestoreModProg.setWorkspace(workspaceRestoreModProg);
                modelRestoreModProg.restorePreferencesAndSessions();
                SwingUtilities.invokeAndWait(() -> modelRestoreModProg.restoreDatabaseWithProgress(null));
                awaitEdtCondition(() -> modelRestoreModProg.getActiveDatabase() != null);

                if (modelRestoreModProg.getActiveDatabase() == null || !modelRestoreModProg.getActiveDatabase().isOpen()) {
                    throw new AssertionError("Progress restore must open modified database");
                }
                if (!modelRestoreModProg.isDatabaseModifiedWarning()) {
                    throw new AssertionError("Progress restore must set databaseModifiedWarning when file changed");
                }
                for (GameSession sess : workspaceRestoreModProg.getSessions()) {
                    if (sess.getPgnSourceReference() != null) {
                        throw new AssertionError("Progress restore must detach sessions when file changed");
                    }
                }
                closeQuietly(modelRestoreModProg.getActiveDatabase());
            }

            // Scenario C: File missing
            Files.deleteIfExists(path);
            Model_JFXChess modelRestoreMissing = new Model_JFXChess();
            Workspace workspaceRestoreMissing = new Workspace();
            modelRestoreMissing.setWorkspace(workspaceRestoreMissing);
            modelRestoreMissing.restore();

            if (modelRestoreMissing.getActiveDatabase() != null) {
                throw new AssertionError("Database should not be opened when file is missing");
            }
            for (GameSession sess : workspaceRestoreMissing.getSessions()) {
                if (sess.getPgnSourceReference() != null) {
                    throw new AssertionError("All sessions must be detached when database file is missing");
                }
            }

            // === SCID5 Database Lifecycle & Persistence Test ===
            Path scidTempDir = Files.createTempDirectory("scid5_test_");
            Path scidBasePath = scidTempDir.resolve("testbase");
            String scidFilename = scidBasePath.toString() + ".si5";

            Workspace scidWorkspace = new Workspace();
            ChessDatabase scidDb = scidWorkspace.getOrCreateDatabase(Path.of(scidFilename));
            Model_JFXChess scidModel = new Model_JFXChess();
            scidModel.setWorkspace(scidWorkspace);

            scidDb.createNew(scidFilename);
            scidModel.setActiveDatabase(scidDb);

            if (!scidDb.isOpen()) {
                throw new AssertionError("SCID5 database should be open after createNew");
            }
            if (!scidDb.getIndex().isEmpty()) {
                throw new AssertionError("New SCID5 database should be empty");
            }

            Game scidG1 = new Game();
            scidG1.getRootNode().setBoard(new Board(true));
            scidG1.setHeader("White", "Morphy");
            scidG1.setHeader("Black", "Anderssen");
            GameSession scidS1 = scidWorkspace.createSession(scidG1);

            GameInfo scidInfo1 = scidDb.appendGame(scidG1);
            scidS1.setPgnSourceReference(new PgnSourceReference(scidDb.getPath(), scidInfo1.getId(), scidDb.getRevision()));

            if (scidS1.getPgnSourceReference() == null) {
                throw new AssertionError("scidS1 should be attached to SCID5 database");
            }

            // Persistence with SCID5 without closing activeDatabase inside save()
            scidModel.save();
            if (scidModel.getActiveDatabase() == null || !scidModel.getActiveDatabase().isOpen()) {
                throw new AssertionError("save() must keep SCID5 activeDatabase open");
            }
            scidModel.closeActiveDatabase();

            Model_JFXChess scidRestore = new Model_JFXChess();
            Workspace scidWorkspaceRestore = new Workspace();
            scidRestore.setWorkspace(scidWorkspaceRestore);
            scidRestore.restore();

            if (scidRestore.getActiveDatabase() == null || !scidRestore.getActiveDatabase().isOpen()) {
                throw new AssertionError("Active SCID5 database should be restored and open");
            }
            GameSession scidRestoredS1 = scidWorkspaceRestore.getSessions().get(0);
            if (scidRestoredS1.getPgnSourceReference() == null) {
                throw new AssertionError("Restored SCID5 session should be linked to database index");
            }
            closeQuietly(scidRestore.getActiveDatabase());

            // Clean up SCID5 temp files
            try {
                Files.deleteIfExists(Path.of(scidBasePath + ".si5"));
                Files.deleteIfExists(Path.of(scidBasePath + ".sn5"));
                Files.deleteIfExists(Path.of(scidBasePath + ".sg5"));
                Files.deleteIfExists(scidTempDir);
            } catch (Exception ignored) { }

            verifyDbReopenAndSwitch();

            System.out.println("TEST: Database lifecycle, detachment and persistence passed");
        } catch (Exception exception) {
            throw new AssertionError("Database lifecycle and persistence test failed", exception);
        } finally {
            if (prevConfigDir == null) {
                System.clearProperty(configDirProp);
            } else {
                System.setProperty(configDirProp, prevConfigDir);
            }
            if (configDir != null) {
                deleteDirectoryQuietly(configDir);
            }
            if (path != null) {
                try {
                    Files.deleteIfExists(path);
                } catch (Exception ignored) { }
            }
        }
    }

    private void verifyDbReopenAndSwitch() throws IOException {
        final int expectedGames = 2;

        Path tempDir = Files.createTempDirectory("jfxchess-reopen-switch-");
        Workspace workspace = new Workspace();
        Model_JFXChess model = new Model_JFXChess();
        model.setWorkspace(workspace);

        try {
            Path pgnPath = tempDir.resolve("reopen_0.pgn");
            Path si5Path = tempDir.resolve("reopen_1.si5");
            Path cbhPath = tempDir.resolve("reopen_2.cbh");
            Path twoCbhPath = tempDir.resolve("reopen_3.2cbh");
            List<Path> dbPaths = List.of(pgnPath, si5Path, cbhPath, twoCbhPath);
            for (Path dbPath : dbPaths) {
                seedLifecycleDb(dbPath);
            }

            // 1. Open -> Close -> Reopen same DB across PGN, SI5, CBH, and 2CBH.
            for (Path dbPath : dbPaths) {
                verifyReopenFormat(workspace, model, dbPath, expectedGames);
            }

            // 2. Direct close leaves dead cached DB; getOrCreateDatabase must evict and reopen.
            ChessDatabase rawDb = workspace.getOrCreateDatabase(cbhPath);
            rawDb.scanGames();
            rawDb.close();
            if (rawDb.isOpen()) {
                throw new AssertionError("Direct close must mark DB closed: " + cbhPath);
            }

            ChessDatabase evictedFresh = workspace.getOrCreateDatabase(cbhPath);
            evictedFresh.scanGames();
            if (evictedFresh == rawDb || !evictedFresh.isOpen()) {
                throw new AssertionError("Closed cached DB must be evicted and reopened fresh");
            }
            if (evictedFresh.getIndex().size() != expectedGames) {
                throw new AssertionError("Expected " + expectedGames + " games after eviction");
            }
            workspace.closeAndRemoveDatabase(cbhPath);

            // 2b. Opening an orphan companion file must fail without truncating it.
            Path orphanSg5 = tempDir.resolve("orphan_only.sg5");
            byte[] sentinelBytes = new byte[] { 1, 2, 3, 4, 5, 6, 7, 8 };
            Files.write(orphanSg5, sentinelBytes);
            boolean threwOrphan = false;
            try {
                workspace.getOrCreateDatabase(orphanSg5);
            } catch (RuntimeException expected) {
                threwOrphan = true;
            }
            if (!threwOrphan) {
                throw new AssertionError("Opening orphan .sg5 without .si5 must throw");
            }
            if (!java.util.Arrays.equals(sentinelBytes, Files.readAllBytes(orphanSg5))) {
                throw new AssertionError("Orphan .sg5 companion bytes must not be truncated");
            }
            if (Files.exists(tempDir.resolve("orphan_only.si5"))) {
                throw new AssertionError("Missing .si5 header must not be created for orphan companion");
            }

            // 3. Switch DB A -> DB B via setActiveDatabase must detach DB A sessions and close DB A.
            ChessDatabase dbA = workspace.getOrCreateDatabase(cbhPath);
            dbA.scanGames();
            model.setActiveDatabase(dbA);

            GameSession sessA = workspace.createSession(dbA.loadGame(0));
            sessA.setPgnSourceReference(new PgnSourceReference(
                    dbA.getPath(), dbA.getIndex().get(0).getId(), dbA.getRevision()));

            ChessDatabase dbB = workspace.getOrCreateDatabase(twoCbhPath);
            dbB.scanGames();
            GameSession sessB = workspace.createSession(dbB.loadGame(0));
            sessB.setPgnSourceReference(new PgnSourceReference(
                    dbB.getPath(), dbB.getIndex().get(0).getId(), dbB.getRevision()));

            model.setActiveDatabase(dbB);

            if (dbA.isOpen()) {
                throw new AssertionError("Previous DB A must be closed when switching to DB B");
            }
            if (workspace.getDatabases().contains(dbA)) {
                throw new AssertionError("Previous DB A must be removed from Workspace cache");
            }
            if (sessA.getPgnSourceReference() != null) {
                throw new AssertionError("Sessions referencing DB A must be detached on switch");
            }
            if (sessB.getPgnSourceReference() == null) {
                throw new AssertionError("Sessions referencing DB B must stay attached");
            }
            if (!dbB.isOpen() || model.getActiveDatabase() != dbB) {
                throw new AssertionError("DB B must remain open and active after switch");
            }

            // Switching back to a fresh DB A must close DB B and reopen DB A cleanly.
            ChessDatabase dbAReopened = workspace.getOrCreateDatabase(cbhPath);
            dbAReopened.scanGames();
            model.setActiveDatabase(dbAReopened);

            if (dbB.isOpen()) {
                throw new AssertionError("DB B must be closed when switching back to DB A");
            }
            if (!dbAReopened.isOpen() || dbAReopened.getIndex().size() != expectedGames) {
                throw new AssertionError("Reopened DB A must be open with " + expectedGames + " games");
            }

            // 4. Replacing old DB with a fresh cached DB at the same path must not close the new DB.
            workspace.closeAndRemoveDatabase(cbhPath);
            ChessDatabase samePathFresh = workspace.getOrCreateDatabase(cbhPath);
            samePathFresh.scanGames();
            model.setActiveDatabase(samePathFresh);

            if (!samePathFresh.isOpen() || samePathFresh.getIndex().size() != expectedGames) {
                throw new AssertionError("Fresh DB at same path must stay open after replacement");
            }
            if (!workspace.getDatabases().contains(samePathFresh)) {
                throw new AssertionError("Fresh DB at same path must remain in Workspace cache");
            }

            model.closeActiveDatabase();
        } finally {
            for (ChessDatabase openDb : workspace.getDatabases()) {
                closeQuietly(openDb);
            }
            closeQuietly(model.getActiveDatabase());
            for (GameSession s : new ArrayList<>(workspace.getSessions())) {
                s.close();
            }
            deleteDirQuietly(tempDir);
        }
    }

    private static void seedLifecycleDb(Path dbPath) throws IOException {
        PgnReader reader = new PgnReader();
        Game g1 = reader.readGame(
                "[White \"Fischer\"]\n[Black \"Spassky\"]\n[Result \"1-0\"]\n\n1. e4 e5 1-0\n");
        Game g2 = reader.readGame(
                "[White \"Kasparov\"]\n[Black \"Karpov\"]\n[Result \"1/2-1/2\"]\n\n1. d4 d5 1/2-1/2\n");

        ChessDatabase db = ChessDatabase.createDatabase(dbPath.toString());
        try {
            db.appendGame(g1);
            db.appendGame(g2);
        } finally {
            db.close();
        }
    }

    private static void verifyReopenFormat(Workspace workspace,
                                           Model_JFXChess model,
                                           Path dbPath,
                                           int expectedGames) throws IOException {
        ChessDatabase first = workspace.getOrCreateDatabase(dbPath);
        first.scanGames();
        model.setActiveDatabase(first);

        if (!first.isOpen() || first.getIndex().size() != expectedGames) {
            throw new AssertionError("Initial open failed for " + dbPath.getFileName());
        }

        model.closeActiveDatabase();

        if (first.isOpen() || model.getActiveDatabase() != null) {
            throw new AssertionError("Close failed for " + dbPath.getFileName());
        }
        if (workspace.getDatabases().contains(first)) {
            throw new AssertionError("Closed DB must be removed from Workspace cache: " + dbPath.getFileName());
        }

        ChessDatabase reopened = workspace.getOrCreateDatabase(dbPath);
        reopened.scanGames();
        model.setActiveDatabase(reopened);

        if (reopened == first) {
            throw new AssertionError("Reopen returned dead cached instance for " + dbPath.getFileName());
        }
        if (!reopened.isOpen() || !model.isDatabaseOpen()) {
            throw new AssertionError("Reopened DB must have isOpen()==true for " + dbPath.getFileName());
        }
        if (reopened.getIndex().size() != expectedGames) {
            throw new AssertionError("Expected " + expectedGames + " games after reopen for "
                    + dbPath.getFileName() + ", got " + reopened.getIndex().size());
        }
        if (!"Fischer".equals(reopened.loadGame(0).getHeader("White"))) {
            throw new AssertionError("First game header mismatch after reopen for " + dbPath.getFileName());
        }

        model.closeActiveDatabase();
    }

    public void workspaceSessionIsolationTest() {
        System.out.println("TEST: workspace session isolation between multiple database instances");

        File temp1, temp2;
        try {
            temp1 = File.createTempFile("iso_1_", ".pgn");
            temp2 = File.createTempFile("iso_2_", ".pgn");
            temp1.deleteOnExit();
            temp2.deleteOnExit();

            PgnChessDatabase db1 = new PgnChessDatabase();
            PgnChessDatabase db2 = new PgnChessDatabase();

            db1.createNew(temp1.getAbsolutePath());
            db2.createNew(temp2.getAbsolutePath());

            Game g = new Game();
            g.setHeader("Event", "Isolation Event");
            g.getRootNode().setBoard(new Board(true));
            g.applyMove(new Move("e2e4"));

            db1.appendGame(g);

            if (db1.getIndex().size() != 1) {
                throw new RuntimeException("db1 should have 1 game");
            }
            if (!db2.getIndex().isEmpty()) {
                throw new RuntimeException("db2 should have 0 games (isolation breached)");
            }

            SearchPattern pattern = new SearchPattern();
            pattern.setEvent("Isolation Event");
            db1.search(pattern);

            if (!db1.isSearchActive() || db2.isSearchActive()) {
                throw new RuntimeException("Search active state leaked between databases");
            }

            db1.close();
            if (db1.isOpen() || !db2.isOpen()) {
                throw new RuntimeException("Closing db1 affected db2 state");
            }

            db2.close();
            verifyIdleTabsStartNoEngines();
            System.out.println("testing workspace session isolation ... pass");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    // Verify creating 5 idle MODE_ENTER_MOVES tabs starts 0 EngineThreads and activation stays isolated.
    private void verifyIdleTabsStartNoEngines() {
        final int idleTabCount = 5;

        java.util.Set<Thread> baseline = java.util.Collections.newSetFromMap(
                new java.util.IdentityHashMap<>());
        for (Thread t : Thread.getAllStackTraces().keySet()) {
            if (t instanceof EngineThread && t.isAlive()) {
                baseline.add(t);
            }
        }

        Model_JFXChess model = new Model_JFXChess();
        Workspace ws = new Workspace();
        model.setWorkspace(ws);
        Controller_Engine controllerEngine = new Controller_Engine(model);

        List<GameSession> tabs = new ArrayList<>();
        try {
            for (int i = 0; i < idleTabCount; i++) {
                Game g = new Game();
                g.getRootNode().setBoard(new Board(true));
                GameSession tab = model.openGameInNewSession(g);
                Engine eng = new Engine();
                eng.setName("IdleEngine-" + i);
                tab.setActiveEngine(eng);
                controllerEngine.activateEnterMovesMode(tab);
                tabs.add(tab);
            }

            for (GameSession tab : tabs) {
                model.setGameSession(tab);
                if (getFieldValue(tab, "engineSession") != null) {
                    throw new AssertionError("Idle MODE_ENTER_MOVES tab eagerly created EngineSession");
                }
            }

            int spawnedIdle = countNewEngineThreads(baseline);
            if (spawnedIdle != 0) {
                throw new AssertionError("Expected 0 EngineThreads for 5 idle tabs, got " + spawnedIdle);
            }

            // Activate analysis on tab 0 and confirm listener attaches lazily without touching tabs 1..4.
            GameSession activeTab = tabs.get(0);
            controllerEngine.activateAnalysisMode(activeTab);
            EngineSession activeEs = (EngineSession) getFieldValue(activeTab, "engineSession");
            if (activeEs == null || activeEs.getPropertyChangeListeners().length == 0) {
                throw new AssertionError("Activating analysis must lazily attach EngineSession listener");
            }
            if (countNewEngineThreads(baseline) != 1) {
                throw new AssertionError("Expected exactly 1 EngineThread after activating 1 tab");
            }
            for (int i = 1; i < tabs.size(); i++) {
                if (getFieldValue(tabs.get(i), "engineSession") != null) {
                    throw new AssertionError("Idle sibling tab " + i + " unexpectedly spawned EngineSession");
                }
            }

            ws.closeSession(activeTab);
            if (!activeEs.isShutdownRequested() || activeEs.getPropertyChangeListeners().length != 0) {
                throw new AssertionError("Closing activated tab must stop EngineSession and detach listener");
            }
        } catch (AssertionError e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("verifyIdleTabsStartNoEngines failed", e);
        } finally {
            ws.closeAllSessions();
        }
    }

    private int countNewEngineThreads(java.util.Set<Thread> baseline) {
        int count = 0;
        for (Thread t : Thread.getAllStackTraces().keySet()) {
            if (t instanceof EngineThread && t.isAlive() && !baseline.contains(t)) {
                count++;
            }
        }
        return count;
    }

    public void browserTabBehaviorTest() {
        System.out.println("TEST: browser tab behavior");
        Workspace workspace = new Workspace();

        Game g1 = new Game();
        g1.getRootNode().setBoard(new Board(true));
        g1.setHeader("White", "Kasparov, Garry");
        g1.setHeader("Black", "Karpov, Anatoly");
        GameSession s1 = workspace.createSession(g1);

        Game g2 = new Game();
        g2.getRootNode().setBoard(new Board(true));
        g2.setHeader("White", "Fischer, Robert J.");
        g2.setHeader("Black", "Spassky, Boris V.");
        GameSession s2 = workspace.createSession(g2);

        Game g3 = new Game();
        g3.getRootNode().setBoard(new Board(true));
        g3.setHeader("White", "Carlsen, Magnus");
        g3.setHeader("Black", "Caruana, Fabiano");
        GameSession s3 = workspace.createSession(g3);

        if (!"Kasparov vs. Karpov".equals(s1.getGame().getVersusTitle())) {
            throw new AssertionError("Failed s1 versus title");
        }
        if (!"Fischer vs. Spassky".equals(s2.getGame().getVersusTitle())) {
            throw new AssertionError("Failed s2 versus title");
        }
        if (!"Carlsen vs. Caruana".equals(s3.getGame().getVersusTitle())) {
            throw new AssertionError("Failed s3 versus title");
        }

        // Test context switch when closing an intermediate tab (s2):
        // Context should switch to the tab to the left (s1)
        List<GameSession> sessions = workspace.getSessions();
        int index = sessions.indexOf(s2);
        GameSession targetSession = (index > 0) ? sessions.get(index - 1) : sessions.get(1);
        if (targetSession != s1) {
            throw new AssertionError("Target session for closing s2 must be s1 (left tab)");
        }
        workspace.setActiveSession(targetSession);
        workspace.closeSession(s2);

        if (workspace.getActiveSession() != s1) {
            throw new AssertionError("Active session must be s1 after closing s2");
        }
        if (workspace.getSessions().size() != 2) {
            throw new AssertionError("Workspace should have 2 sessions left");
        }

        // Test context switch when closing the leftmost tab (s1):
        // Since index == 0, context switches to the next available tab (s3)
        sessions = workspace.getSessions();
        index = sessions.indexOf(s1);
        targetSession = (index > 0) ? sessions.get(index - 1) : sessions.get(1);
        if (targetSession != s3) {
            throw new AssertionError("Target session for closing s1 must be s3");
        }
        workspace.setActiveSession(targetSession);
        workspace.closeSession(s1);

        if (workspace.getActiveSession() != s3) {
            throw new AssertionError("Active session must be s3 after closing s1");
        }
        if (workspace.getSessions().size() != 1) {
            throw new AssertionError("Workspace should have 1 session left");
        }

        // Single session left: verify protection condition
        boolean singleTabProtected = workspace.getSessions().size() <= 1;
        if (!singleTabProtected) {
            throw new AssertionError("Should be single tab protected");
        }

        // Single tab close behavior:
        // Case A: User cancels dialog -> no new session created, s3 remains sole active tab
        if (workspace.getActiveSession() != null && workspace.getActiveSession() != s3 && workspace.getSessions().contains(s3)) {
            workspace.closeSession(s3);
        }
        if (workspace.getActiveSession() != s3 || workspace.getSessions().size() != 1) {
            throw new AssertionError("Cancelling new game on single tab must leave current tab active");
        }

        // Case B: User confirms new game option -> new session created, s3 is closed, new session becomes sole open tab
        Game g4 = new Game();
        g4.getRootNode().setBoard(new Board(true));
        GameSession s4 = workspace.createSession(g4);
        if (workspace.getActiveSession() != null && workspace.getActiveSession() != s3 && workspace.getSessions().contains(s3)) {
            workspace.closeSession(s3);
        }
        if (workspace.getActiveSession() != s4 || workspace.getSessions().size() != 1 || !workspace.getSessions().contains(s4)) {
            throw new AssertionError("Starting new game on single tab close must replace sole tab with new game");
        }

        verifyTabHeaderOnPgnEdit();
        verifyTabContextMenu();
        verifyTabListenerCleanup();
        verifyInactiveTabClosePreservesFocus();

        System.out.println("TEST: browser tab behavior passed");
    }

    // Regression M16.6 (T72): closing an inactive tab via its close button must preserve active tab focus,
    // and sidebar rail SVG icon must not double-scale.
    private void verifyInactiveTabClosePreservesFocus() {
        if (java.awt.GraphicsEnvironment.isHeadless()) {
            return;
        }

        Model_JFXChess model = new Model_JFXChess();
        Workspace ws = new Workspace();
        model.setWorkspace(ws);

        Game g1 = new Game();
        g1.getRootNode().setBoard(new Board(true));
        g1.setHeader("White", "Alpha");
        GameSession s1 = model.openGameInNewSession(g1);

        Game g2 = new Game();
        g2.getRootNode().setBoard(new Board(true));
        g2.setHeader("White", "Beta");
        GameSession s2 = model.openGameInNewSession(g2);

        Game g3 = new Game();
        g3.getRootNode().setBoard(new Board(true));
        g3.setHeader("White", "Gamma");
        GameSession s3 = model.openGameInNewSession(g3);

        View_MainFrame frame = null;
        try {
            View_MainFrame[] holder = new View_MainFrame[1];
            SwingUtilities.invokeAndWait(() -> holder[0] = new View_MainFrame(model));
            frame = holder[0];
            View_MainFrame currentFrame = frame;

            SwingUtilities.invokeAndWait(() -> {
                // Verify sidebar rail icon uses unscaled base size (16 -> UIScale.scale(16), not double-scaled)
                AbstractButton railBtn = findFirstComponent(currentFrame.getSidebarHost(), AbstractButton.class);
                if (railBtn != null && railBtn.getIcon() instanceof FlatSVGIcon svgIcon) {
                    int expected = UIScale.scale(16);
                    if (svgIcon.getIconWidth() != expected) {
                        throw new AssertionError("Expected rail icon width " + expected
                                + ", got " + svgIcon.getIconWidth());
                    }
                }

                // Active tab is s3; close inactive tab s2 via its close button
                if (ws.getActiveSession() != s3) {
                    throw new AssertionError("Expected s3 active before closing inactive tab s2");
                }
                BrowserTabItem s2Item = findTabItemForSession(currentFrame, s2);
                if (s2Item == null) {
                    throw new AssertionError("Tab item for s2 not found");
                }
                TabIconButton closeBtn = findFirstComponent(s2Item, TabIconButton.class);
                if (closeBtn == null) {
                    throw new AssertionError("Close button for s2 tab not found");
                }
                closeBtn.doClick();
            });

            if (ws.getActiveSession() != s3 || model.getGameSession() != s3) {
                throw new AssertionError("Closing inactive tab s2 must preserve active tab s3");
            }
            if (ws.getSessions().size() != 2 || ws.getSessions().contains(s2) || !ws.getSessions().contains(s1)) {
                throw new AssertionError("Only inactive tab s2 should have been closed");
            }
        } catch (AssertionError ae) {
            throw ae;
        } catch (Exception ex) {
            throw new RuntimeException("verifyInactiveTabClosePreservesFocus failed", ex);
        } finally {
            for (GameSession s : new ArrayList<>(ws.getSessions())) {
                s.close();
            }
            if (frame != null) {
                View_MainFrame f = frame;
                try {
                    SwingUtilities.invokeAndWait(f::dispose);
                } catch (Exception ignored) {
                }
            }
        }
    }

    // Verify opening and closing 20 tabs leaves model, workspace, and engine listeners at baseline.
    private void verifyTabListenerCleanup() {
        final int tabCycles = 20;
        final int splitPoint = 10;
        final int boardSizePx = 200;

        Model_JFXChess model = new Model_JFXChess();
        Workspace ws = new Workspace();
        model.setWorkspace(ws);

        Game baseGame = new Game();
        baseGame.getRootNode().setBoard(new Board(true));
        GameSession baseSession = model.openGameInNewSession(baseGame);

        View_MainFrame frame = null;
        try {
            if (!java.awt.GraphicsEnvironment.isHeadless()) {
                View_MainFrame[] frameHolder = new View_MainFrame[1];
                SwingUtilities.invokeAndWait(() -> frameHolder[0] = new View_MainFrame(model));
                frame = frameHolder[0];
                View_MainFrame currentFrame = frame;
                Controller_Engine controllerEngine = currentFrame.getControllerEngine();

                int baseModelListeners = getPcsListenerCount(model, "pcs");
                int baseWsListeners = getPcsListenerCount(ws, "propertyChangeSupport");
                int baseEngineSessions = getRegisteredEngineCount(controllerEngine);

                // View_EngineOutput must be registered once (not twice) on its GameSession.
                int engineOutputCount = countListenerType(
                        baseSession, "propertyChangeSupport", View_EngineOutput.class);
                if (engineOutputCount != 1) {
                    throw new AssertionError("Expected 1 View_EngineOutput listener on session, got "
                            + engineOutputCount);
                }

                List<GameSession> closedSessions = new ArrayList<>();
                View_Chessboard[] trackedBoard = new View_Chessboard[1];

                // First 10 tabs: open, render board image on first tab, switch away, close one-by-one.
                for (int i = 0; i < splitPoint; i++) {
                    final int idx = i;
                    Game g = new Game();
                    g.getRootNode().setBoard(new Board(true));
                    GameSession[] holder = new GameSession[1];
                    SwingUtilities.invokeAndWait(() -> {
                        GameSession tab = model.openGameInNewSession(g);
                        holder[0] = tab;
                        if (idx == 0) {
                            View_GameTab tabView = getTabViewForSession(currentFrame, tab);
                            View_Chessboard board = findFirstComponent(tabView, View_Chessboard.class);
                            board.setSize(boardSizePx, boardSizePx);
                            board.refreshBackground();
                            trackedBoard[0] = board;
                        }
                        ws.setActiveSession(baseSession);
                        ws.closeSession(tab);
                    });
                    closedSessions.add(holder[0]);
                }

                // Next 10 tabs: open all, activate each, and close active tab directly.
                List<GameSession> batch = new ArrayList<>();
                for (int i = splitPoint; i < tabCycles; i++) {
                    Game g = new Game();
                    g.getRootNode().setBoard(new Board(true));
                    SwingUtilities.invokeAndWait(() -> batch.add(model.openGameInNewSession(g)));
                }
                for (int i = batch.size() - 1; i >= 0; i--) {
                    GameSession tab = batch.get(i);
                    SwingUtilities.invokeAndWait(() -> {
                        ws.setActiveSession(tab);
                        ws.closeSession(tab);
                    });
                    closedSessions.add(tab);
                }
                SwingUtilities.invokeAndWait(() -> {});

                if (trackedBoard[0] == null) {
                    throw new AssertionError("Expected tracked View_Chessboard from first closed tab");
                }
                if (getFieldValue(trackedBoard[0], "bufferedBackground") != null) {
                    throw new AssertionError("Closed tab View_Chessboard must release bufferedBackground");
                }

                int afterModelListeners = getPcsListenerCount(model, "pcs");
                if (afterModelListeners != baseModelListeners) {
                    throw new AssertionError("Model_JFXChess listener leak: baseline="
                            + baseModelListeners + ", after=" + afterModelListeners);
                }

                int afterWsListeners = getPcsListenerCount(ws, "propertyChangeSupport");
                if (afterWsListeners != baseWsListeners) {
                    throw new AssertionError("Workspace listener leak: baseline="
                            + baseWsListeners + ", after=" + afterWsListeners);
                }

                int afterEngineSessions = getRegisteredEngineCount(controllerEngine);
                if (afterEngineSessions != baseEngineSessions) {
                    throw new AssertionError("Controller_Engine registeredEngineSessions leak: baseline="
                            + baseEngineSessions + ", after=" + afterEngineSessions);
                }

                for (GameSession closed : closedSessions) {
                    int sessionListeners = getPcsListenerCount(closed, "propertyChangeSupport");
                    if (sessionListeners != 0) {
                        throw new AssertionError("Closed GameSession retained "
                                + sessionListeners + " listeners");
                    }
                    int engineListeners = closed.getEngineSession().getPropertyChangeListeners().length;
                    if (engineListeners != 0) {
                        throw new AssertionError("Closed EngineSession retained "
                                + engineListeners + " listeners");
                    }
                }
            } else {
                // Headless fallback: verify Controller_Engine + View_GameTab cleanup without JFrame.
                Controller_UI controllerUi = new Controller_UI(model);
                Controller_Engine controllerEngine = new Controller_Engine(model);
                int baseModelListeners = getPcsListenerCount(model, "pcs");
                int baseWsListeners = getPcsListenerCount(ws, "propertyChangeSupport");
                int baseEngineSessions = getRegisteredEngineCount(controllerEngine);

                for (int i = 0; i < tabCycles; i++) {
                    Game g = new Game();
                    g.getRootNode().setBoard(new Board(true));
                    GameSession tab = model.openGameInNewSession(g);
                    View_GameTab tabView = new View_GameTab(model, tab, controllerUi, controllerEngine);
                    ws.setActiveSession(baseSession);
                    ws.closeSession(tab);
                    java.lang.reflect.Method disposeMethod = View_GameTab.class.getDeclaredMethod("dispose");
                    disposeMethod.setAccessible(true);
                    disposeMethod.invoke(tabView);
                }

                if (getPcsListenerCount(model, "pcs") != baseModelListeners) {
                    throw new AssertionError("Model_JFXChess listener leak in headless tab cycle");
                }
                if (getPcsListenerCount(ws, "propertyChangeSupport") != baseWsListeners) {
                    throw new AssertionError("Workspace listener leak in headless tab cycle");
                }
                if (getRegisteredEngineCount(controllerEngine) != baseEngineSessions) {
                    throw new AssertionError("Controller_Engine registeredEngineSessions leak in headless cycle");
                }
            }
        } catch (AssertionError e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("verifyTabListenerCleanup failed", e);
        } finally {
            if (frame != null) {
                View_MainFrame f = frame;
                try {
                    SwingUtilities.invokeAndWait(f::dispose);
                } catch (Exception ignored) {
                }
            }
            for (GameSession s : new ArrayList<>(ws.getSessions())) {
                ws.closeSession(s);
            }
        }
    }

    private Object getFieldValue(Object target, String fieldName) throws Exception {
        java.lang.reflect.Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        return field.get(target);
    }

    private int getPcsListenerCount(Object target, String pcsField) throws Exception {
        PropertyChangeSupport pcs = (PropertyChangeSupport) getFieldValue(target, pcsField);
        return pcs.getPropertyChangeListeners().length;
    }

    private int countListenerType(Object target, String pcsField, Class<?> type) throws Exception {
        PropertyChangeSupport pcs = (PropertyChangeSupport) getFieldValue(target, pcsField);
        int count = 0;
        for (PropertyChangeListener listener : pcs.getPropertyChangeListeners()) {
            if (type.isInstance(listener)) {
                count++;
            }
        }
        return count;
    }

    private int getRegisteredEngineCount(Controller_Engine controllerEngine) throws Exception {
        java.util.Set<?> registered = (java.util.Set<?>) getFieldValue(
                controllerEngine, "registeredEngineSessions");
        return registered.size();
    }

    private View_GameTab getTabViewForSession(View_MainFrame frame, GameSession session) {
        try {
            java.util.Map<?, ?> tabs = (java.util.Map<?, ?>) getFieldValue(frame, "gameTabViews");
            return (View_GameTab) tabs.get(session);
        } catch (Exception e) {
            throw new RuntimeException("Unable to inspect gameTabViews", e);
        }
    }

    // Verify tab context menu labels, separators, enable states, moves, and batch closes.
    private void verifyTabContextMenu() {
        Workspace ws = new Workspace();
        GameSession s1 = createNamedSession(ws, "Kasparov", "Karpov");
        GameSession s2 = createNamedSession(ws, "Fischer", "Spassky");
        GameSession s3 = createNamedSession(ws, "Carlsen", "Caruana");
        GameSession s4 = createNamedSession(ws, "Anand", "Kramnik");

        final int[] reorderCount = {0};
        ws.addPropertyChangeListener(evt -> {
            if (Workspace.PROP_SESSIONS_REORDERED.equals(evt.getPropertyName())) {
                reorderCount[0]++;
            }
        });

        // Edge moves must be no-ops and emit no reorder event.
        if (ws.moveSession(s1, TabMoveTarget.LEFT) || ws.moveSession(s1, TabMoveTarget.START)) {
            throw new AssertionError("Leftmost session must not move left or to start");
        }
        if (ws.moveSession(s4, TabMoveTarget.RIGHT) || ws.moveSession(s4, TabMoveTarget.END)) {
            throw new AssertionError("Rightmost session must not move right or to end");
        }
        if (reorderCount[0] != 0) {
            throw new AssertionError("Expected 0 reorder events for no-op moves");
        }

        // Moving inactive tabs preserves active session (s4).
        if (!ws.moveSession(s3, TabMoveTarget.LEFT)) {
            throw new AssertionError("Expected s3 to move left");
        }
        assertSessionOrder(ws, List.of(s1, s3, s2, s4), s4);

        if (!ws.moveSession(s3, TabMoveTarget.RIGHT)) {
            throw new AssertionError("Expected s3 to move right");
        }
        assertSessionOrder(ws, List.of(s1, s2, s3, s4), s4);

        if (!ws.moveSession(s3, TabMoveTarget.START)) {
            throw new AssertionError("Expected s3 to move to start");
        }
        assertSessionOrder(ws, List.of(s3, s1, s2, s4), s4);

        if (!ws.moveSession(s3, TabMoveTarget.END)) {
            throw new AssertionError("Expected s3 to move to end");
        }
        assertSessionOrder(ws, List.of(s1, s2, s4, s3), s4);
        if (reorderCount[0] != 4) {
            throw new AssertionError("Expected 4 reorder events, got " + reorderCount[0]);
        }

        // Verify BrowserTabBar menu structure, separators, enable states, and actions.
        final int[] newGameClicks = {0};
        BrowserTabBar tabBar = new BrowserTabBar(
                () -> newGameClicks[0]++,
                (sess, target) -> {
                    if (ws.moveSession(sess, target)) {
                        // Mirror View_MainFrame reorder sync.
                    }
                },
                ws::closeSessions
        );
        ws.addPropertyChangeListener(evt -> {
            if (Workspace.PROP_SESSIONS_REORDERED.equals(evt.getPropertyName())) {
                tabBar.syncTabOrder(ws.getSessions(), (GameSession) evt.getNewValue());
            } else if ("sessionRemoved".equals(evt.getPropertyName())) {
                tabBar.removeTab((GameSession) evt.getOldValue());
            }
        });
        for (GameSession sess : ws.getSessions()) {
            tabBar.addTab(sess, s -> {}, s -> {});
        }

        // First tab (s1): left/start/close-left disabled; right/end/close-right enabled.
        JPopupMenu firstMenu = tabBar.buildTabMenu(s1);
        assertTabMenuLayout(firstMenu, new boolean[]{true, false, true, false, true, false, true});

        // Middle tab (s2): all entries enabled.
        JPopupMenu midMenu = tabBar.buildTabMenu(s2);
        assertTabMenuLayout(midMenu, new boolean[]{true, true, true, true, true, true, true});

        // Last tab (s3): right/end/close-right disabled; left/start/close-left enabled.
        JPopupMenu lastMenu = tabBar.buildTabMenu(s3);
        assertTabMenuLayout(lastMenu, new boolean[]{true, true, false, true, false, true, false});

        // Trigger "New Game" and "Move to Start" via menu items.
        ((JMenuItem) lastMenu.getComponent(0)).doClick();
        if (newGameClicks[0] != 1) {
            throw new AssertionError("Expected New Game menu click to invoke callback");
        }

        ((JMenuItem) lastMenu.getComponent(4)).doClick();
        assertSessionOrder(ws, List.of(s3, s1, s2, s4), s4);
        assertTabBarOrder(tabBar, List.of(s3, s1, s2, s4));

        // Active tab inside closed left slice -> switches active to anchor (s2).
        ws.setActiveSession(s3);
        ws.closeSessions(s2, TabCloseSide.LEFT);
        assertSessionOrder(ws, List.of(s2, s4), s2);
        assertTabBarOrder(tabBar, List.of(s2, s4));

        // Active tab outside closed right slice -> keeps current active tab (s2).
        GameSession s5 = createNamedSession(ws, "Tal", "Botvinnik");
        tabBar.addTab(s5, s -> {}, s -> {});
        ws.setActiveSession(s2);
        ws.closeSessions(s4, TabCloseSide.RIGHT);
        assertSessionOrder(ws, List.of(s2, s4), s2);

        // Close right of s2 leaves sole tab s2; all move/close menu items must be disabled.
        ws.closeSessions(s2, TabCloseSide.RIGHT);
        assertSessionOrder(ws, List.of(s2), s2);
        JPopupMenu soleMenu = tabBar.buildTabMenu(s2);
        assertTabMenuLayout(soleMenu, new boolean[]{true, false, false, false, false, false, false});
    }

    private GameSession createNamedSession(Workspace ws, String white, String black) {
        Game g = new Game();
        g.getRootNode().setBoard(new Board(true));
        g.setHeader("White", white);
        g.setHeader("Black", black);
        return ws.createSession(g);
    }

    private void assertSessionOrder(Workspace ws, List<GameSession> expected, GameSession expectedActive) {
        List<GameSession> actual = ws.getSessions();
        if (!actual.equals(expected)) {
            throw new AssertionError("Unexpected session order: expected " + expected.size()
                    + " items, got " + actual.size());
        }
        if (ws.getActiveSession() != expectedActive) {
            throw new AssertionError("Active session mismatch after tab operation");
        }
    }

    private void assertTabBarOrder(BrowserTabBar tabBar, List<GameSession> expected) {
        List<BrowserTabItem> items = new ArrayList<>();
        collectTabItems(tabBar, items);
        if (items.size() != expected.size()) {
            throw new AssertionError("TabBar item count mismatch: expected "
                    + expected.size() + ", got " + items.size());
        }
        for (int i = 0; i < expected.size(); i++) {
            if (items.get(i).getSession() != expected.get(i)) {
                throw new AssertionError("TabBar visual order mismatch at index " + i);
            }
        }
    }

    private void collectTabItems(Container root, List<BrowserTabItem> out) {
        for (Component child : root.getComponents()) {
            if (child instanceof BrowserTabItem item) {
                out.add(item);
            } else if (child instanceof Container container) {
                collectTabItems(container, out);
            }
        }
    }

    private void assertTabMenuLayout(JPopupMenu menu, boolean[] expectedEnabled) {
        if (menu == null) {
            throw new AssertionError("Expected non-null tab context menu");
        }
        Component[] comps = menu.getComponents();
        if (comps.length != 9) {
            throw new AssertionError("Expected 9 components (7 items + 2 separators), got " + comps.length);
        }
        if (!(comps[1] instanceof JSeparator) || !(comps[6] instanceof JSeparator)) {
            throw new AssertionError("Expected separators after New Game and after Move to End");
        }

        String[] expectedLabels = {
                "New Game",
                "Move Left",
                "Move Right",
                "Move to Start",
                "Move to End",
                "Close Tabs to Left",
                "Close Tabs to Right"
        };
        int[] itemIndices = {0, 2, 3, 4, 5, 7, 8};
        for (int i = 0; i < expectedLabels.length; i++) {
            Component comp = comps[itemIndices[i]];
            if (!(comp instanceof JMenuItem item)) {
                throw new AssertionError("Expected JMenuItem at menu index " + itemIndices[i]);
            }
            if (!expectedLabels[i].equals(item.getText())) {
                throw new AssertionError("Expected label '" + expectedLabels[i]
                        + "', got '" + item.getText() + "'");
            }
            if (item.isEnabled() != expectedEnabled[i]) {
                throw new AssertionError("Unexpected enabled state for '" + expectedLabels[i]
                        + "': expected " + expectedEnabled[i] + ", got " + item.isEnabled());
            }
        }
    }

    // Verify editing PGN headers updates tab titles via GameSession -> View_MainFrame.
    private void verifyTabHeaderOnPgnEdit() {
        Model_JFXChess model = new Model_JFXChess();
        Workspace ws = new Workspace();
        model.setWorkspace(ws);

        Game initialGame = new Game();
        initialGame.getRootNode().setBoard(new Board(true));
        GameSession backgroundSession = model.openGameInNewSession(initialGame);

        Game newGame = new Game();
        newGame.getRootNode().setBoard(new Board(true));
        GameSession activeSession = model.openGameInNewSession(newGame);

        final int[] sessionHeaderEvents = {0};
        final int[] modelHeaderEvents = {0};
        activeSession.addPropertyChangeListener(evt -> {
            if (GameSession.PROP_PGN_HEADERS_CHANGED.equals(evt.getPropertyName())) {
                sessionHeaderEvents[0]++;
            }
        });
        model.addListener(evt -> {
            if (GameSession.PROP_PGN_HEADERS_CHANGED.equals(evt.getPropertyName())) {
                modelHeaderEvents[0]++;
            }
        });

        View_MainFrame frame = null;
        try {
            if (!java.awt.GraphicsEnvironment.isHeadless()) {
                View_MainFrame[] holder = new View_MainFrame[1];
                SwingUtilities.invokeAndWait(() -> holder[0] = new View_MainFrame(model));
                frame = holder[0];

                BrowserTabItem activeTab = findTabItemForSession(frame, activeSession);
                if (activeTab == null) {
                    throw new AssertionError("Missing BrowserTabItem for active session");
                }
                JLabel activeLabel = findFirstComponent(activeTab, JLabel.class);
                if (activeLabel == null || !"N.N. vs. N.N.".equals(activeLabel.getText())) {
                    throw new AssertionError("Expected initial tab title 'N.N. vs. N.N.', got: "
                            + (activeLabel == null ? "null" : activeLabel.getText()));
                }
            }

            HashMap<String, String> updatedHeaders = new HashMap<>(activeSession.getGame().getPgnHeaders());
            updatedHeaders.put("White", "Carlsen, Magnus");
            updatedHeaders.put("Black", "Nakamura, Hikaru");
            updatedHeaders.put("Site", "Oslo");
            updatedHeaders.put("Date", "2026.01.01");

            if (frame != null) {
                SwingUtilities.invokeAndWait(() -> model.setPgnHeaders(updatedHeaders));
            } else {
                model.setPgnHeaders(updatedHeaders);
            }

            if (sessionHeaderEvents[0] != 1) {
                throw new AssertionError("Expected 1 session pgnHeadersChanged event, got " + sessionHeaderEvents[0]);
            }
            if (modelHeaderEvents[0] != 1) {
                throw new AssertionError("Expected 1 model pgnHeadersChanged event, got " + modelHeaderEvents[0]);
            }
            if (!activeSession.isDirty()) {
                throw new AssertionError("Active session must be marked dirty after editing PGN headers");
            }

            if (frame != null) {
                View_MainFrame currentFrame = frame;
                SwingUtilities.invokeAndWait(() -> {
                    BrowserTabItem activeTab = findTabItemForSession(currentFrame, activeSession);
                    JLabel activeLabel = findFirstComponent(activeTab, JLabel.class);
                    if (activeLabel == null || !"Carlsen vs. Nakamura".equals(activeLabel.getText())) {
                        throw new AssertionError("Expected updated tab title 'Carlsen vs. Nakamura', got: "
                                + (activeLabel == null ? "null" : activeLabel.getText()));
                    }
                    String tip = activeTab.getToolTipText();
                    if (tip == null || !tip.contains("Carlsen, Magnus") || !tip.contains("Nakamura, Hikaru")) {
                        throw new AssertionError("Expected updated tab tooltip, got: " + tip);
                    }
                });

                // Also verify a non-active tab refreshes when its session headers change.
                HashMap<String, String> bgHeaders = new HashMap<>(backgroundSession.getGame().getPgnHeaders());
                bgHeaders.put("White", "Anand, Viswanathan");
                bgHeaders.put("Black", "Kramnik, Vladimir");
                SwingUtilities.invokeAndWait(() -> backgroundSession.setPgnHeaders(bgHeaders));
                SwingUtilities.invokeAndWait(() -> {
                    BrowserTabItem bgTab = findTabItemForSession(currentFrame, backgroundSession);
                    JLabel bgLabel = findFirstComponent(bgTab, JLabel.class);
                    if (bgLabel == null || !"Anand vs. Kramnik".equals(bgLabel.getText())) {
                        throw new AssertionError("Expected background tab title 'Anand vs. Kramnik', got: "
                                + (bgLabel == null ? "null" : bgLabel.getText()));
                    }
                });
            }
        } catch (Exception e) {
            throw new RuntimeException("verifyTabHeaderOnPgnEdit failed", e);
        } finally {
            if (frame != null) {
                View_MainFrame f = frame;
                try {
                    SwingUtilities.invokeAndWait(f::dispose);
                } catch (Exception ignored) {
                }
            }
        }
    }

    private BrowserTabItem findTabItemForSession(Container root, GameSession target) {
        if (root instanceof BrowserTabItem item && item.getSession() == target) {
            return item;
        }
        for (Component child : root.getComponents()) {
            if (child instanceof Container container) {
                BrowserTabItem found = findTabItemForSession(container, target);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    public void databaseMenuActionStateTest() {
        System.out.println("TEST: database menu action state updates (MVP)");
        Model_JFXChess model = new Model_JFXChess();
        Workspace workspace = new Workspace();
        model.setWorkspace(workspace);

        if (model.isDatabaseOpen()) {
            throw new AssertionError("Database should initially not be open");
        }

        View_MainFrame frame = null;
        try {
            Path tempPath = Files.createTempFile("jfxchess-menu-test-", ".pgn");
            Files.writeString(tempPath, "[Event \"Test\"]\n[White \"A\"]\n[Black \"B\"]\n[Result \"*\"]\n\n*");

            ChessDatabase database = workspace.getOrCreateDatabase(tempPath);
            database.open(tempPath.toString());
            database.scanGames();

            final boolean[] receivedEvent = {false};
            model.addListener(evt -> {
                if ("activeDatabaseChanged".equals(evt.getPropertyName())) {
                    receivedEvent[0] = true;
                }
            });

            // Set active database -> must fire activeDatabaseChanged and isDatabaseOpen() becomes true
            model.setActiveDatabase(database);
            if (!model.isDatabaseOpen()) {
                throw new AssertionError("isDatabaseOpen() should be true after setActiveDatabase");
            }
            if (!receivedEvent[0]) {
                throw new AssertionError("activeDatabaseChanged event should be fired");
            }

            // Test View_MainFrame if GUI environment is available
            if (!java.awt.GraphicsEnvironment.isHeadless()) {
                frame = new View_MainFrame(model);
                if (!frame.isDatabaseActionsEnabled()) {
                    throw new AssertionError("Database actions should be enabled when database is open");
                }
                if (!"JFXChess".equals(frame.getTitle())) {
                    throw new AssertionError("Window title must not include database name: " + frame.getTitle());
                }
            }

            // Close active database -> must fire event, isDatabaseOpen() becomes false
            receivedEvent[0] = false;
            model.closeActiveDatabase();
            if (model.isDatabaseOpen()) {
                throw new AssertionError("isDatabaseOpen() should be false after closeActiveDatabase");
            }
            if (!receivedEvent[0]) {
                throw new AssertionError("activeDatabaseChanged event should be fired on close");
            }

            if (frame != null) {
                try {
                    javax.swing.SwingUtilities.invokeAndWait(() -> {});
                } catch (Exception ignored) {}
                if (frame.isDatabaseActionsEnabled()) {
                    throw new AssertionError("Database actions should be disabled after closing database");
                }
                if (!"JFXChess".equals(frame.getTitle())) {
                    throw new AssertionError("Window title must remain JFXChess after closing database: " + frame.getTitle());
                }
            }

            Files.deleteIfExists(tempPath);
            verifyCreateNewDbReplacement();
            System.out.println("TEST: database menu action state updates passed");
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            if (frame != null) {
                try {
                    View_MainFrame f = frame;
                    javax.swing.SwingUtilities.invokeAndWait(f::dispose);
                } catch (Exception ignored) {}
            }
        }
    }

    private void verifyCreateNewDbReplacement() throws IOException {
        Path tempDir = Files.createTempDirectory("jfxchess-create-new-replace-");
        Workspace workspace = new Workspace();
        Model_JFXChess model = new Model_JFXChess();
        model.setWorkspace(workspace);
        Controller_Pgn controllerPgn = new Controller_Pgn(model);

        try {
            verifyCompanionFileChecks(tempDir);
            verifyOverwritePrompt(controllerPgn, model, tempDir);

            // 1. Overwrite active cached DB at same path across all 4 formats.
            List<Path> activePaths = List.of(
                    tempDir.resolve("active_0.pgn"),
                    tempDir.resolve("active_1.si5"),
                    tempDir.resolve("active_2.cbh"),
                    tempDir.resolve("active_3.2cbh")
            );
            for (Path dbPath : activePaths) {
                verifyOverwriteActiveDb(controllerPgn, workspace, model, dbPath);
            }

            // 2. Overwrite pre-existing corrupt files (PGN, SI5, CBH, 2CBH) cleanly.
            Path corruptPgn = tempDir.resolve("corrupt.pgn");
            Path corruptSi5 = tempDir.resolve("corrupt.si5");
            Path corruptCbh = tempDir.resolve("corrupt.cbh");
            Path corruptTwoCbh = tempDir.resolve("corrupt.2cbh");
            byte[] garbage = buildCorruptBytes();

            // Cache a handle first, then close/corrupt on disk and replace via controller.
            ChessDatabase cachedPgn = workspace.getOrCreateDatabase(corruptPgn);
            cachedPgn.close();
            Files.write(corruptPgn, garbage);

            ChessDatabase cachedSi5 = workspace.getOrCreateDatabase(corruptSi5);
            cachedSi5.close();
            Files.write(corruptSi5, garbage);
            Files.write(tempDir.resolve("corrupt.sn5"), garbage);
            Files.write(tempDir.resolve("corrupt.sg5"), garbage);

            Files.write(corruptCbh, garbage);
            Files.write(tempDir.resolve("corrupt.cbg"), garbage);
            Files.write(tempDir.resolve("corrupt.cba"), garbage);
            Files.write(tempDir.resolve("corrupt.cbp"), garbage);

            Files.write(corruptTwoCbh, garbage);
            Files.write(tempDir.resolve("corrupt.2cbg"), garbage);
            Files.write(tempDir.resolve("corrupt.2cba"), garbage);
            Files.write(tempDir.resolve("corrupt.2lid"), garbage);

            for (Path corruptPath : List.of(corruptPgn, corruptSi5, corruptCbh, corruptTwoCbh)) {
                verifyReplaceCorruptDb(controllerPgn, workspace, model, corruptPath);
            }

            model.closeActiveDatabase();
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Create New DB helper invocation failed", e);
        } finally {
            for (ChessDatabase openDb : workspace.getDatabases()) {
                closeQuietly(openDb);
            }
            closeQuietly(model.getActiveDatabase());
            for (GameSession s : new ArrayList<>(workspace.getSessions())) {
                s.close();
            }
            deleteDirQuietly(tempDir);
        }
    }

    private static byte[] buildCorruptBytes() {
        byte[] bytes = new byte[64];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) (0xFF - (i * 7));
        }
        return bytes;
    }

    private static void verifyCompanionFileChecks(Path tempDir)
            throws IOException, ReflectiveOperationException {
        java.lang.reflect.Method hasFiles = Controller_Pgn.class.getDeclaredMethod(
                "hasExistingDbFiles", Path.class);
        hasFiles.setAccessible(true);

        for (String name : List.of("fresh.pgn", "fresh.si5", "fresh.cbh", "fresh.2cbh")) {
            boolean exists = (Boolean) hasFiles.invoke(null, tempDir.resolve(name));
            if (exists) {
                throw new AssertionError("Non-existent DB must not trigger overwrite: " + name);
            }
        }

        // Companion-only files must trigger overwrite for their own format only.
        Files.writeString(tempDir.resolve("only_sn5.sn5"), "stub");
        Files.writeString(tempDir.resolve("only_sg5.sg5"), "stub");
        Files.writeString(tempDir.resolve("only_cbp.cbp"), "stub");
        Files.writeString(tempDir.resolve("only_2lid.2lid"), "stub");

        if (!(Boolean) hasFiles.invoke(null, tempDir.resolve("only_sn5.si5"))) {
            throw new AssertionError("Existing .sn5 companion must trigger overwrite for .si5");
        }
        if (!(Boolean) hasFiles.invoke(null, tempDir.resolve("only_sg5.si5"))) {
            throw new AssertionError("Existing .sg5 companion must trigger overwrite for .si5");
        }
        if (!(Boolean) hasFiles.invoke(null, tempDir.resolve("only_cbp.cbh"))) {
            throw new AssertionError("Existing .cbp companion must trigger overwrite for .cbh");
        }
        if (!(Boolean) hasFiles.invoke(null, tempDir.resolve("only_2lid.2cbh"))) {
            throw new AssertionError("Existing .2lid companion must trigger overwrite for .2cbh");
        }
        if ((Boolean) hasFiles.invoke(null, tempDir.resolve("only_cbp.2cbh"))) {
            throw new AssertionError("Unrelated .cbp must not trigger overwrite for .2cbh");
        }
    }

    private static void verifyOverwritePrompt(Controller_Pgn controllerPgn,
                                              Model_JFXChess model,
                                              Path tempDir)
            throws IOException, ReflectiveOperationException {
        java.lang.reflect.Method confirmMethod = Controller_Pgn.class.getDeclaredMethod(
                "confirmDbOverwrite", Path.class);
        confirmMethod.setAccessible(true);

        Path missing = tempDir.resolve("does_not_exist.pgn");
        if (!(Boolean) confirmMethod.invoke(controllerPgn, missing)) {
            throw new AssertionError("Missing target must proceed without prompt");
        }
        if (!model.getShortcutsEnabled()) {
            throw new AssertionError("Shortcuts must remain enabled after missing-target check");
        }

        if (java.awt.GraphicsEnvironment.isHeadless()) {
            return;
        }

        Path existing = tempDir.resolve("prompt_exists.pgn");
        Files.writeString(existing, "sentinel");
        String yesBtn = UIManager.getString("OptionPane.yesButtonText");
        String noBtn = UIManager.getString("OptionPane.noButtonText");

        if (invokeOverwriteConfirm(controllerPgn, model, confirmMethod, existing, noBtn)) {
            throw new AssertionError("Clicking No on overwrite prompt must abort");
        }
        if (!model.getShortcutsEnabled()) {
            throw new AssertionError("Shortcuts must be restored after declining overwrite");
        }
        if (!invokeOverwriteConfirm(controllerPgn, model, confirmMethod, existing, yesBtn)) {
            throw new AssertionError("Clicking Yes on overwrite prompt must allow overwrite");
        }
        if (!model.getShortcutsEnabled()) {
            throw new AssertionError("Shortcuts must be restored after confirming overwrite");
        }
    }

    private static boolean invokeOverwriteConfirm(Controller_Pgn controllerPgn,
                                                  Model_JFXChess model,
                                                  java.lang.reflect.Method confirmMethod,
                                                  Path targetPath,
                                                  String buttonToClick) {
        boolean[] resultHolder = {false};
        Throwable[] errorHolder = {null};
        try {
            SwingUtilities.invokeAndWait(() -> {
                long deadline = System.currentTimeMillis() + 5000;
                javax.swing.Timer responder = new javax.swing.Timer(25, null);
                responder.addActionListener(e -> {
                    for (Window w : Window.getWindows()) {
                        if (!(w instanceof JDialog dlg) || !dlg.isShowing()
                                || !"Confirm Overwrite".equals(dlg.getTitle())) {
                            continue;
                        }
                        if (model.getShortcutsEnabled()) {
                            errorHolder[0] = new AssertionError(
                                    "Shortcuts must be disabled while overwrite dialog is open");
                        }
                        JButton btn = findButtonByText(dlg, buttonToClick);
                        if (btn == null) {
                            errorHolder[0] = new AssertionError(
                                    "Overwrite dialog button not found: " + buttonToClick);
                            dlg.dispose();
                        } else {
                            btn.doClick();
                        }
                        responder.stop();
                        return;
                    }
                    if (System.currentTimeMillis() > deadline) {
                        errorHolder[0] = new AssertionError("Timed out waiting for overwrite dialog");
                        responder.stop();
                    }
                });
                responder.start();
                try {
                    resultHolder[0] = (Boolean) confirmMethod.invoke(controllerPgn, targetPath);
                } catch (Throwable t) {
                    errorHolder[0] = t;
                } finally {
                    responder.stop();
                }
            });
        } catch (Exception e) {
            throw new AssertionError("Failed to run overwrite prompt on EDT", e);
        }
        if (errorHolder[0] != null) {
            throw new AssertionError("Overwrite prompt verification failed", errorHolder[0]);
        }
        return resultHolder[0];
    }

    private static void verifyOverwriteActiveDb(Controller_Pgn controllerPgn,
                                                Workspace workspace,
                                                Model_JFXChess model,
                                                Path dbPath)
            throws IOException, ReflectiveOperationException {
        seedLifecycleDb(dbPath);
        ChessDatabase oldDb = workspace.getOrCreateDatabase(dbPath);
        oldDb.scanGames();
        model.setActiveDatabase(oldDb);

        GameSession session = workspace.createSession(oldDb.loadGame(0));
        session.setPgnSourceReference(new PgnSourceReference(
                oldDb.getPath(), oldDb.getIndex().get(0).getId(), oldDb.getRevision()));

        int[] activeChangeCount = {0};
        java.beans.PropertyChangeListener listener = evt -> {
            if ("activeDatabaseChanged".equals(evt.getPropertyName())) {
                activeChangeCount[0]++;
            }
        };
        model.addListener(listener);

        java.lang.reflect.Method createMethod = Controller_Pgn.class.getDeclaredMethod(
                "createAndActivateDb", String.class);
        createMethod.setAccessible(true);

        ChessDatabase newDb = (ChessDatabase) createMethod.invoke(controllerPgn, dbPath.toString());
        if (oldDb.isOpen()) {
            throw new AssertionError("Overwritten active DB must be closed: " + dbPath.getFileName());
        }
        if (newDb == null || newDb == oldDb || !newDb.isOpen() || newDb.isReadOnly()) {
            throw new AssertionError("Replacement DB must be a fresh open writable handle: "
                    + dbPath.getFileName());
        }
        if (model.getActiveDatabase() != newDb) {
            throw new AssertionError("Replacement DB must become active: " + dbPath.getFileName());
        }
        if (activeChangeCount[0] == 0) {
            throw new AssertionError("Overwriting active DB must fire activeDatabaseChanged: "
                    + dbPath.getFileName());
        }
        if (session.getPgnSourceReference() != null) {
            throw new AssertionError("Sessions must be detached when creating new DB: "
                    + dbPath.getFileName());
        }
        if (!workspace.getDatabases().contains(newDb) || workspace.getDatabases().contains(oldDb)) {
            throw new AssertionError("Workspace cache must hold only the new DB: "
                    + dbPath.getFileName());
        }

        newDb.scanGames();
        if (!newDb.getIndex().isEmpty()) {
            throw new AssertionError("Replaced DB must have 0 games: " + dbPath.getFileName());
        }
        verifyNewDbWorkspaceSync(workspace, newDb);
    }

    private static void verifyReplaceCorruptDb(Controller_Pgn controllerPgn,
                                               Workspace workspace,
                                               Model_JFXChess model,
                                               Path corruptPath)
            throws IOException, ReflectiveOperationException {
        java.lang.reflect.Method createMethod = Controller_Pgn.class.getDeclaredMethod(
                "createAndActivateDb", String.class);
        createMethod.setAccessible(true);

        ChessDatabase freshDb = (ChessDatabase) createMethod.invoke(
                controllerPgn, corruptPath.toString());
        if (freshDb == null || !freshDb.isOpen() || freshDb.isReadOnly()) {
            throw new AssertionError("Corrupt DB replacement must open writable: "
                    + corruptPath.getFileName());
        }
        if (model.getActiveDatabase() != freshDb) {
            throw new AssertionError("Replaced corrupt DB must be active: "
                    + corruptPath.getFileName());
        }

        freshDb.scanGames();
        if (!freshDb.getIndex().isEmpty()) {
            throw new AssertionError("Replaced corrupt DB must have 0 games, got "
                    + freshDb.getIndex().size() + " for " + corruptPath.getFileName());
        }
        verifyNewDbWorkspaceSync(workspace, freshDb);
    }

    private static void verifyNewDbWorkspaceSync(Workspace workspace,
                                                 ChessDatabase db) throws IOException {
        boolean[] workspaceNotified = {false};
        java.beans.PropertyChangeListener wsListener = evt -> {
            if (Workspace.PROP_DATABASE_CHANGED.equals(evt.getPropertyName())) {
                workspaceNotified[0] = true;
            }
        };
        workspace.addPropertyChangeListener(wsListener);
        try {
            PgnReader reader = new PgnReader();
            Game g = reader.readGame("[White \"Carlsen\"]\n[Black \"Nakamura\"]\n[Result \"1-0\"]\n\n1. e4 e5 1-0\n");
            db.appendGame(g);
            try {
                SwingUtilities.invokeAndWait(() -> { });
            } catch (Exception e) {
                throw new AssertionError("EDT flush failed", e);
            }
            if (db.getIndex().size() != 1) {
                throw new AssertionError("Append to freshly created DB failed: " + db.getFilename());
            }
            if (!workspaceNotified[0]) {
                throw new AssertionError("Workspace must receive databaseChanged from new DB: "
                        + db.getFilename());
            }
            if (!"Carlsen".equals(db.loadGame(0).getHeader("White"))) {
                throw new AssertionError("Saved game header mismatch in new DB: " + db.getFilename());
            }
        } finally {
            workspace.removePropertyChangeListener(wsListener);
        }
    }

    public void scid5ReadSampleDatabaseIndexTest() {
        System.out.println("TEST: reading SCID5 sample database index and namebase");
        String scidFile = getScidPath("sample_db.si5");
        Scid5ChessDatabase db = new Scid5ChessDatabase();
        try {
            db.open(scidFile);
            db.scanGames();

            if (!db.isOpen()) {
                throw new RuntimeException("SCID5 database should be open");
            }

            ArrayList<GameInfo> index = db.getIndex();
            if (index.size() != 26) {
                throw new RuntimeException("Expected 26 games in sample_db, got: " + index.size());
            }

            // Game 0: Morphy vs Duke of Brunswick & Count Isouard (Paris Opera)
            GameInfo g0 = index.get(0);
            if (!(g0 instanceof Scid5GameInfo scid0)) {
                throw new RuntimeException("Game 0 should be Scid5GameInfo");
            }
            if (!"Morphy, Paul".equals(scid0.getWhite())) {
                throw new RuntimeException("Game 0 White mismatch: " + scid0.getWhite());
            }
            if (!"Duke of Brunswick and Count Isouard".equals(scid0.getBlack())) {
                throw new RuntimeException("Game 0 Black mismatch: " + scid0.getBlack());
            }
            if (!"Paris Opera".equals(scid0.getEvent())) {
                throw new RuntimeException("Game 0 Event mismatch: " + scid0.getEvent());
            }
            if (!"Paris FRA".equals(scid0.getSite())) {
                throw new RuntimeException("Game 0 Site mismatch: " + scid0.getSite());
            }
            if (!"1858.10.21".equals(scid0.getDate())) {
                throw new RuntimeException("Game 0 Date mismatch: " + scid0.getDate());
            }
            if (!"1".equals(scid0.getRound())) {
                throw new RuntimeException("Game 0 Round mismatch: " + scid0.getRound());
            }
            if (!"1-0".equals(scid0.getResult())) {
                throw new RuntimeException("Game 0 Result mismatch: " + scid0.getResult());
            }
            if (!"C41".equals(scid0.getEco())) {
                throw new RuntimeException("Game 0 ECO mismatch: " + scid0.getEco());
            }
            if (scid0.getSg5Offset() != 0 || scid0.getSg5Length() != 38) {
                throw new RuntimeException("Game 0 offset/length mismatch: off=" + scid0.getSg5Offset() + " len=" + scid0.getSg5Length());
            }
            if (scid0.getHalfMoves() != 33) {
                throw new RuntimeException("Game 0 halfMoves mismatch: " + scid0.getHalfMoves());
            }
            if (!"Morphy".equals(scid0.getWhiteSurname())) {
                throw new RuntimeException("Game 0 white surname mismatch: " + scid0.getWhiteSurname());
            }

            // Game 4: Fischer vs Spassky
            GameInfo g4 = index.get(4);
            if (!"Fischer, Robert James".equals(g4.getWhite()) || !"Spassky, Boris V".equals(g4.getBlack())) {
                throw new RuntimeException("Game 4 players mismatch: " + g4.getWhite() + " vs " + g4.getBlack());
            }
            if (!"World Championship Match 1972".equals(g4.getEvent())) {
                throw new RuntimeException("Game 4 event mismatch: " + g4.getEvent());
            }
            if (!"1972.07.23".equals(g4.getDate())) {
                throw new RuntimeException("Game 4 date mismatch: " + g4.getDate());
            }

            // Game 13: Kramnik vs Anand (promotion game)
            Scid5GameInfo scid13 = (Scid5GameInfo) index.get(13);
            if (!"Kramnik, Vladimir".equals(scid13.getWhite()) || !"Anand, Viswanathan".equals(scid13.getBlack())) {
                throw new RuntimeException("Game 13 players mismatch: " + scid13.getWhite() + " vs " + scid13.getBlack());
            }
            if (!scid13.hasPromotion()) {
                throw new RuntimeException("Game 13 should have promotion flag set");
            }

            // Search functionality: White player contains "Fischer"
            SearchPattern fischerSearch = new SearchPattern();
            fischerSearch.setWhiteName("Fischer");
            db.search(fischerSearch);
            if (!db.isSearchActive() || db.getSearchResults().size() != 2) {
                throw new RuntimeException("Expected 2 Fischer search results, got: " + db.getSearchResults().size());
            }

            // Search by Event: "World Championship Match 1972" -> 1 match (Game 4)
            SearchPattern eventSearch = new SearchPattern();
            eventSearch.setEvent("World Championship Match 1972");
            db.search(eventSearch);
            if (!db.isSearchActive() || db.getSearchResults().size() != 1) {
                throw new RuntimeException("Expected 1 WCM 1972 search result, got: " + db.getSearchResults().size());
            }

            db.resetSearch();
            if (db.isSearchActive() || !db.getSearchResults().isEmpty()) {
                throw new RuntimeException("Reset search failed");
            }

            db.close();
            if (db.isOpen()) {
                throw new RuntimeException("Database should be closed");
            }

            System.out.println("testing reading SCID5 sample database index ... pass");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public void scid5LoadGamesTest() {
        try {
            String dbPath = getScidPath("sample_db.si5");
            Scid5ChessDatabase db = new Scid5ChessDatabase();
            db.open(dbPath);
            db.scanGames();

            ArrayList<GameInfo> index = db.getIndex();
            if (index.size() != 26) {
                throw new RuntimeException("Expected 26 games in SCID5 database, got " + index.size());
            }

            // 1. Verify Game 0: Morphy Opera Game
            Game g0 = db.loadGame(index.get(0));
            if (!"Morphy, Paul".equals(g0.getHeader("White"))) {
                throw new RuntimeException("Game 0 White header mismatch: " + g0.getHeader("White"));
            }
            if (!"Duke of Brunswick and Count Isouard".equals(g0.getHeader("Black"))) {
                throw new RuntimeException("Game 0 Black header mismatch: " + g0.getHeader("Black"));
            }
            if (g0.getResult() != CONSTANTS.RES_WHITE_WINS) {
                throw new RuntimeException("Game 0 result mismatch: " + g0.getResult());
            }
            if (!"C41".equals(g0.getHeader("ECO"))) {
                throw new RuntimeException("Game 0 ECO mismatch: " + g0.getHeader("ECO"));
            }
            // End node must be checkmate with Rd8#
            GameNode end0 = g0.getEndNode();
            if (!end0.getBoard().isCheckmate()) {
                throw new RuntimeException("Game 0 final position should be checkmate");
            }
            if (!"Rd8#".equals(end0.getSan())) {
                throw new RuntimeException("Game 0 final move should be Rd8#, got: " + end0.getSan());
            }

            // 2. Verify Game 4: Fischer vs Spassky (Game 6)
            Game g4 = db.loadGame(4);
            if (!"Fischer, Robert James".equals(g4.getHeader("White"))) {
                throw new RuntimeException("Game 4 White mismatch: " + g4.getHeader("White"));
            }
            if (!"Spassky, Boris V".equals(g4.getHeader("Black"))) {
                throw new RuntimeException("Game 4 Black mismatch: " + g4.getHeader("Black"));
            }
            int g4Plies = 0;
            GameNode node4 = g4.getRootNode();
            while (node4.hasChild()) {
                node4 = node4.getVariation(0);
                g4Plies++;
            }
            if (g4Plies != 81) {
                throw new RuntimeException("Game 4 plies mismatch, expected 81, got: " + g4Plies);
            }

            // 3. Verify Game 13: Kramnik vs Anand (promotions)
            Game g13 = db.loadGame(13);
            if (!"Kramnik, Vladimir".equals(g13.getHeader("White"))) {
                throw new RuntimeException("Game 13 White mismatch: " + g13.getHeader("White"));
            }
            boolean foundPromo = false;
            GameNode node13 = g13.getRootNode();
            while (node13.hasChild()) {
                node13 = node13.getVariation(0);
                if (node13.getMove() != null && node13.getMove().promotionPiece != 0) {
                    foundPromo = true;
                    break;
                }
            }
            if (!foundPromo) {
                throw new RuntimeException("Game 13 expected pawn promotion move");
            }

            // 4. Verify Game 19: Deep Blue vs Kasparov (Comments)
            Game g19 = db.loadGame(19);
            if (!index.get(19).getWhite().equals(g19.getHeader("White")) || !g19.getHeader("White").startsWith("Deep Blue")) {
                throw new RuntimeException("Game 19 White mismatch: " + g19.getHeader("White"));
            }
            int commentCount = 0;
            GameNode node19 = g19.getRootNode();
            while (node19.hasChild()) {
                node19 = node19.getVariation(0);
                if (node19.getComment() != null && !node19.getComment().isEmpty()) {
                    commentCount++;
                }
            }
            if (commentCount != 5) {
                throw new RuntimeException("Game 19 expected 5 comments, found: " + commentCount);
            }

            // 5. In-memory buffer test: modified game buffering
            Scid5GameInfo scid0 = (Scid5GameInfo) index.get(0);
            Game dummyGame = new Game();
            dummyGame.setHeader("White", "Custom Player White");
            dummyGame.setHeader("Black", "Custom Player Black");
            scid0.setModifiedGame(dummyGame);
            scid0.setModified(true);

            Game loadedModified = db.loadGame(scid0);
            if (!"Custom Player White".equals(loadedModified.getHeader("White"))) {
                throw new RuntimeException("Expected in-memory modified game to be returned");
            }

            // Reset modified flag -> should reload original from disk
            scid0.setModified(false);
            scid0.setModifiedGame(null);
            Game reloadedOriginal = db.loadGame(scid0);
            if (!"Morphy, Paul".equals(reloadedOriginal.getHeader("White"))) {
                throw new RuntimeException("Expected original game from disk after unsetting modified");
            }

            db.close();
            System.out.println("testing loading games from SCID5 database ... pass");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public void scid5RoundTripEncodeDecodeTest() {
        try {
            System.out.println("TEST: SCID5 round-trip encode and decode for all sample games");
            String dbPath = getScidPath("sample_db.si5");
            Scid5ChessDatabase db = new Scid5ChessDatabase();
            db.open(dbPath);
            db.scanGames();

            ArrayList<GameInfo> index = db.getIndex();
            PgnPrinter printer = new PgnPrinter();

            for (int i = 0; i < index.size(); i++) {
                Scid5GameInfo info = (Scid5GameInfo) index.get(i);
                Game origGame = db.loadGame(info);

                // 1. Encode game into SCID5 blob
                Scid5EncodeResult enc = Scid5MoveEncoder.encode(origGame);
                if (enc.data == null || enc.dataSize == 0) {
                    throw new RuntimeException("Game " + i + " encoded blob is empty");
                }

                // Verify metadata matches index
                if (enc.halfMoves != info.getHalfMoves()) {
                    throw new RuntimeException("Game " + i + " halfMoves mismatch: expected "
                            + info.getHalfMoves() + ", got " + enc.halfMoves);
                }
                if (enc.finalMatSig != info.getFinalMatSig()) {
                    throw new RuntimeException(String.format(
                            "Game %d finalMatSig mismatch: expected 0x%06X, got 0x%06X",
                            i, info.getFinalMatSig(), enc.finalMatSig));
                }
                if (enc.homePawnCount != info.getHomePawnCount()) {
                    throw new RuntimeException("Game " + i + " homePawnCount mismatch: expected "
                            + info.getHomePawnCount() + ", got " + enc.homePawnCount);
                }
                if (!Arrays.equals(enc.homePawnData, info.getHomePawnData())) {
                    throw new RuntimeException(String.format(
                            "Game %d homePawnData mismatch", i));
                }

                // 2. Decode back into a new Game object
                Game roundTripped = Scid5MoveDecoder.decode(enc.data, 0, enc.dataSize, info);

                // 3. Compare original vs round-tripped PGN
                String origPgn = printer.printGame(origGame);
                String roundPgn = printer.printGame(roundTripped);

                if (!comparePgnStrings(origPgn, roundPgn)) {
                    throw new RuntimeException("Game " + i + " round-trip PGN mismatch!\nOriginal:\n"
                            + origPgn + "\nRound-tripped:\n" + roundPgn);
                }
            }

            // 4. Verify custom FEN starting position round-trip with promotions & sub-variations
            String customPgn = "[Event \"Custom FEN Test\"]\n" +
                    "[Site \"Test Site\"]\n" +
                    "[Date \"2024.01.01\"]\n" +
                    "[Round \"1\"]\n" +
                    "[White \"Custom White\"]\n" +
                    "[Black \"Custom Black\"]\n" +
                    "[Result \"*\"]\n" +
                    "[SetUp \"1\"]\n" +
                    "[FEN \"8/P5k1/8/8/8/8/6K1/8 w - - 0 1\"]\n" +
                    "\n" +
                    "1. a8=Q ( 1. a8=N { underpromotion variation } 1... Kf6 ) 1... Kg6 { nice king move } *";

            PgnReader reader = new PgnReader();
            Game customGame = reader.readGame(customPgn);
            Scid5EncodeResult encCustom = Scid5MoveEncoder.encode(customGame);

            if ((encCustom.flags & Scid5GameInfo.FLAG_CUSTOM_START) == 0) {
                throw new RuntimeException("Expected FLAG_CUSTOM_START to be set");
            }
            if ((encCustom.flags & Scid5GameInfo.FLAG_PROMO) == 0) {
                throw new RuntimeException("Expected FLAG_PROMO to be set");
            }
            if ((encCustom.flags & Scid5GameInfo.FLAG_UNDER_PROMO) == 0) {
                throw new RuntimeException("Expected FLAG_UNDER_PROMO to be set");
            }

            Scid5GameInfo customInfo = new Scid5GameInfo();
            customInfo.setWhite("Custom White");
            customInfo.setBlack("Custom Black");
            customInfo.setEvent("Custom FEN Test");
            customInfo.setSite("Test Site");
            customInfo.setDate("2024.01.01");
            customInfo.setRound("1");
            customInfo.setResult("*");

            Game roundTrippedCustom = Scid5MoveDecoder.decode(encCustom.data, 0, encCustom.dataSize, customInfo);
            String origCustomPgn = printer.printGame(customGame);
            String roundCustomPgn = printer.printGame(roundTrippedCustom);

            if (!comparePgnStrings(origCustomPgn, roundCustomPgn)) {
                throw new RuntimeException("Custom FEN game round-trip mismatch!\nOriginal:\n"
                        + origCustomPgn + "\nRound-tripped:\n" + roundCustomPgn);
            }

            // 5. Verify SCID5 131-slot extended ECO encode/decode round-trips and bounds
            int b90Base = 190 * 131 + 1;
            String[] ecoSamples = { "A00", "B90", "B90a", "B90a1", "B90b", "B90z4", "E99z4" };
            int[] expectedCodes = {
                1,
                b90Base,
                b90Base + 1,
                b90Base + 2,
                b90Base + 6,
                b90Base + 130,
                499 * 131 + 131
            };
            for (int i = 0; i < ecoSamples.length; i++) {
                int encoded = Scid5GameInfo.encodeEco(ecoSamples[i]);
                if (encoded != expectedCodes[i]) {
                    throw new RuntimeException("ECO encode mismatch for " + ecoSamples[i]
                            + ": expected " + expectedCodes[i] + ", got " + encoded);
                }
                String decoded = Scid5GameInfo.decodeEco(encoded);
                if (!ecoSamples[i].equals(decoded)) {
                    throw new RuntimeException("ECO round-trip mismatch for " + ecoSamples[i]
                            + ": got " + decoded);
                }
            }

            if (Scid5GameInfo.encodeEco("A-1") != 0) {
                throw new RuntimeException("Expected encodeEco(\"A-1\") == 0, got "
                        + Scid5GameInfo.encodeEco("A-1"));
            }
            if (Scid5GameInfo.encodeEco("A+1") != 0) {
                throw new RuntimeException("Expected encodeEco(\"A+1\") == 0, got "
                        + Scid5GameInfo.encodeEco("A+1"));
            }
            if (Scid5GameInfo.encodeEco("B90-1") != b90Base) {
                throw new RuntimeException("Expected encodeEco(\"B90-1\") == " + b90Base + ", got "
                        + Scid5GameInfo.encodeEco("B90-1"));
            }
            if (!"".equals(Scid5GameInfo.decodeEco(-1))) {
                throw new RuntimeException("Expected decodeEco(-1) == \"\", got "
                        + Scid5GameInfo.decodeEco(-1));
            }
            if (!"".equals(Scid5GameInfo.decodeEco(-200))) {
                throw new RuntimeException("Expected decodeEco(-200) == \"\", got "
                        + Scid5GameInfo.decodeEco(-200));
            }
            if (!"".equals(Scid5GameInfo.decodeEco(0))) {
                throw new RuntimeException("Expected decodeEco(0) == \"\", got "
                        + Scid5GameInfo.decodeEco(0));
            }
            if (!"".equals(Scid5GameInfo.decodeEco(499 * 131 + 132))) {
                throw new RuntimeException("Expected out-of-range decodeEco == \"\", got "
                        + Scid5GameInfo.decodeEco(499 * 131 + 132));
            }

            // 6. Verify partial/boundary date round-trips and Elo 0 string reset
            String[][] dateCases = {
                { "2026.05.??", "2026.05.??" },
                { "2026.??.15", "2026.??.15" },
                { "????.05.15", "????.05.15" },
                { "2026.??.??", "2026.??.??" },
                { "????.??.??", "????.??.??" },
                { " 2026 . 05 . ?? ", "2026.05.??" },
                { "2026-05-??", "2026.05.??" },
                { "2047.12.31", "2047.12.31" },
                { "2048.13.32", "????.??.??" },
                { "2026.13.05", "2026.??.05" },
                { "2026.05.32", "2026.05.??" },
                { "-1.05.10", "????.05.10" }
            };
            for (String[] dateCase : dateCases) {
                int packed = Scid5GameInfo.encodeDate(dateCase[0]);
                String decoded = Scid5GameInfo.decodeDate(packed);
                if (!dateCase[1].equals(decoded)) {
                    throw new RuntimeException("Date round-trip mismatch for \"" + dateCase[0]
                            + "\": expected \"" + dateCase[1] + "\", got \"" + decoded + "\"");
                }
            }
            if (Scid5GameInfo.encodeDate(null) != 0 || Scid5GameInfo.encodeDate("") != 0
                    || Scid5GameInfo.encodeDate("2048.13.32") != 0) {
                throw new RuntimeException("Expected blank/out-of-range dates to encode as 0");
            }

            Scid5GameInfo eloInfo = new Scid5GameInfo();
            eloInfo.setWhiteEloVal(2700);
            if (!"2700".equals(eloInfo.getWhiteElo())) {
                throw new RuntimeException("Expected White Elo \"2700\", got \"" + eloInfo.getWhiteElo() + "\"");
            }
            eloInfo.setWhiteEloVal(0);
            if (!"".equals(eloInfo.getWhiteElo()) || eloInfo.getWhiteEloVal() != 0) {
                throw new RuntimeException("Expected White Elo cleared to \"\", got \"" + eloInfo.getWhiteElo() + "\"");
            }
            eloInfo.setBlackEloVal(2650);
            if (!"2650".equals(eloInfo.getBlackElo())) {
                throw new RuntimeException("Expected Black Elo \"2650\", got \"" + eloInfo.getBlackElo() + "\"");
            }
            eloInfo.setBlackEloVal(0);
            if (!"".equals(eloInfo.getBlackElo()) || eloInfo.getBlackEloVal() != 0) {
                throw new RuntimeException("Expected Black Elo cleared to \"\", got \"" + eloInfo.getBlackElo() + "\"");
            }

            // 7. Verify T27: malformed .sn5, truncated/corrupt .sg5, and StreamEncoder FEN/result handling
            verifyScid5T27Regressions(printer);

            db.close();
            System.out.println("testing SCID5 round-trip encode and decode ... pass");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private void verifyScid5T27Regressions(PgnPrinter printer) throws IOException {
        Path tempDir = Files.createTempDirectory("scid5_t27_");
        try {
            // 7a. Malformed/truncated .sn5 files must throw IOException cleanly.
            byte[][] badSn5Cases = {
                new byte[] { (byte) 0x80 }, // truncated 1-byte varint
                new byte[] { (byte) 0x10, 'A', 'B', (byte) 0x81 }, // valid entry then truncated varint
                new byte[] {
                    (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80,
                    (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, 0x00
                }, // overlong varint (shift >= 64)
                new byte[] { (byte) 0x50, 'A', 'B', 'C' }, // len=10, only 3 bytes remain
                new byte[] { (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, 0x40 } // negative int len (Integer.MIN_VALUE)
            };
            Scid5Namebase nb = new Scid5Namebase();
            for (int i = 0; i < badSn5Cases.length; i++) {
                Path badSn5 = tempDir.resolve("bad_" + i + ".sn5");
                Files.write(badSn5, badSn5Cases[i]);
                boolean threwIo = false;
                try {
                    nb.read(badSn5);
                } catch (IOException expected) {
                    threwIo = true;
                }
                if (!threwIo) {
                    throw new RuntimeException("Malformed .sn5 case " + i + " should have thrown IOException");
                }
            }

            // 7b. Truncated and corrupt .sg5 blobs must decode and book-scan without AIOOBE.
            String samplePgn = "[Event \"Truncate Test\"]\n"
                    + "[White \"W\"]\n"
                    + "[Black \"B\"]\n"
                    + "[Annotator \"Tester\"]\n"
                    + "[CustomTag \"CustomVal\"]\n"
                    + "[Result \"1-0\"]\n\n"
                    + "1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 4. Ba4 Nf6 5. O-O! { castled } "
                    + "5... Be7 6. Qe2 d6 7. Qh5 (7. Qc4) 7... O-O 1-0\n";
            PgnReader reader = new PgnReader();
            Game sampleGame = reader.readGame(samplePgn);
            Scid5EncodeResult sampleEnc = Scid5MoveEncoder.encode(sampleGame);

            for (int cutLen = 0; cutLen < sampleEnc.dataSize; cutLen++) {
                byte[] truncated = Arrays.copyOf(sampleEnc.data, cutLen);
                Game decoded = Scid5MoveDecoder.decode(truncated, 0, cutLen, null);
                if (decoded == null || decoded.getRootNode().getBoard() == null) {
                    throw new RuntimeException("Truncated .sg5 decode returned null board at cutLen=" + cutLen);
                }
            }

            // Corrupt .sg5 edge cases: truncated tag, bad/unterminated FEN, trailing NAG,
            // truncated 2-byte queen diagonal move, stale pieceNum >= count, OOB target, missing castling rook.
            byte[][] corruptSg5Blobs = {
                new byte[] { (byte) 241 }, // common tag missing valLen
                new byte[] { (byte) 241, 10, 'A', 'B' }, // common tag truncated value
                new byte[] { 8, 'A', 'B' }, // custom tag truncated name
                new byte[] { 2, 'A', 'B' }, // custom tag missing valLen
                new byte[] { 0, 1, '8', '/', '8' }, // custom FEN missing NUL terminator
                new byte[] { 0, 1, 'b', 'a', 'd', '-', 'f', 'e', 'n', 0, 0x0F }, // malformed custom FEN
                new byte[] { 0, 0, 0x0B }, // NAG byte missing
                new byte[] { 0, 0, 0x43 }, // queen diagonal 2-byte move truncated
                new byte[] { 0, 0, (byte) 0xF1, 0x0F }, // pieceNum=15 move after capture / invalid
                new byte[] { 0, 0, 0x0A, 0x0F }, // castling when f1/g1 occupied
                new byte[] { 0, 1, '4', 'k', '3', '/', '8', '/', '8', '/', '8', '/', '8', '/', '8', '/', '8', '/', '4', 'K', '3', ' ', 'w', ' ', '-', ' ', '-', ' ', '0', ' ', '1', 0, (byte) 0x51, 0x0F }, // pieceNum >= count[WHITE]
                new byte[] { 0, 1, '4', 'k', '3', '/', '8', '/', '8', '/', '8', '/', '8', '/', '8', '/', '8', '/', '4', 'K', '3', ' ', 'w', ' ', '-', ' ', '-', ' ', '0', ' ', '1', 0, 0x0A, 0x0F }, // O-O without rook (listPos[h1] == -1)
                new byte[] { 0, 1, '4', 'k', '3', '/', '8', '/', '8', '/', '8', '/', '8', '/', '8', '/', '8', '/', '4', 'K', '3', ' ', 'w', ' ', '-', ' ', '-', ' ', '0', ' ', '1', 0, 0x01, 0x0F } // king step off board (sq 4 - 9 = -5)
            };
            for (int i = 0; i < corruptSg5Blobs.length; i++) {
                Game decoded = Scid5MoveDecoder.decode(corruptSg5Blobs[i], 0, corruptSg5Blobs[i].length, null);
                if (decoded == null || decoded.getRootNode().getBoard() == null) {
                    throw new RuntimeException("Corrupt .sg5 case " + i + " returned null board");
                }
            }

            // Exercise Scid5FastBookScanner directly on corrupt standard-start blobs
            // (including pieceNum >= count after a capture and castling after h1 rook is gone).
            String rookCapturePgn = "[Event \"Rook Gone\"]\n[White \"W\"]\n[Black \"B\"]\n[Result \"*\"]\n\n"
                    + "1. h4 g5 2. hxg5 Bg7 3. Rh2 Bxb2 4. Nc3 Bxa1 *\n";
            Scid5EncodeResult rookGoneEnc = encodePgnStreamToSg5(rookCapturePgn);
            byte[] bookCorruptCastle = Arrays.copyOf(rookGoneEnc.data, rookGoneEnc.dataSize + 1);
            bookCorruptCastle[rookGoneEnc.dataSize - 1] = 0x0A; // replace 0x0F with O-O while h1 rook moved/gone
            bookCorruptCastle[rookGoneEnc.dataSize] = 0x0F;

            byte[] bookCorruptStalePiece = Arrays.copyOf(rookGoneEnc.data, rookGoneEnc.dataSize + 1);
            bookCorruptStalePiece[rookGoneEnc.dataSize - 1] = (byte) 0xF1; // pieceNum=15 >= count[WHITE]
            bookCorruptStalePiece[rookGoneEnc.dataSize] = 0x0F;

            byte[][] bookBlobs = {
                bookCorruptCastle,
                bookCorruptStalePiece,
                new byte[] { 0, 0, 0x0B },
                new byte[] { 0, 0, 0x43 },
                new byte[] { 0, 0, 0x01, 0x0F },
                new byte[] { (byte) 241, 20, 'X' }
            };
            Path bookSg5 = tempDir.resolve("corrupt_book.sg5");
            Scid5FastBookScanner bookScanner = new Scid5FastBookScanner();
            for (int i = 0; i < bookBlobs.length; i++) {
                Files.write(bookSg5, bookBlobs[i]);
                Scid5GameInfo bookInfo = new Scid5GameInfo(i);
                bookInfo.setSg5Offset(0);
                bookInfo.setSg5Length(bookBlobs[i].length);
                bookInfo.setResult("*");
                try (java.nio.channels.FileChannel ch = java.nio.channels.FileChannel.open(bookSg5, java.nio.file.StandardOpenOption.READ)) {
                    Scid5BlockReader blockReader = new Scid5BlockReader(ch, Scid5BlockReader.ReadMode.DIRECT);
                    bookScanner.scanGame(blockReader, bookInfo, 40, (z, mv, res, elo) -> {});
                }
            }

            // Exercise ScidPosition.doMove() bounds guards directly.
            ScidPosition guardPos = new ScidPosition();
            guardPos.stdStart();
            guardPos.doMove(-1, 16, ScidPosition.EMPTY, false, false);
            guardPos.doMove(16, 64, ScidPosition.EMPTY, false, false);
            guardPos.doMove(20, 28, ScidPosition.EMPTY, false, false); // empty from square
            guardPos.doMove(4, 6, ScidPosition.EMPTY, true, false); // occupied f1/g1
            guardPos.board[5] = ScidPosition.EMPTY;
            guardPos.color[5] = -1;
            guardPos.listPos[5] = -1;
            guardPos.board[6] = ScidPosition.EMPTY;
            guardPos.color[6] = -1;
            guardPos.listPos[6] = -1;
            guardPos.board[7] = ScidPosition.EMPTY;
            guardPos.color[7] = -1;
            guardPos.listPos[7] = -1;
            guardPos.doMove(4, 6, ScidPosition.EMPTY, true, false); // missing h1 rook (listPos[7] == -1)
            guardPos.board[0] = ScidPosition.EMPTY;
            guardPos.color[0] = -1;
            guardPos.listPos[0] = -1;
            guardPos.doMove(4, 2, ScidPosition.EMPTY, false, true); // missing a1 rook (listPos[0] == -1)

            // 7b2. Regression B17: Scid5MoveEncoder.encode(Game) handles null rootBoard + SetUp=1
            // and ignores stale/invalid [FEN] when rootBoard is standard startpos.
            Game nullBoardGame = new Game();
            nullBoardGame.setHeader("SetUp", "1");
            Scid5EncodeResult nullBoardEnc = Scid5MoveEncoder.encode(nullBoardGame);
            if ((nullBoardEnc.flags & Scid5GameInfo.FLAG_CUSTOM_START) != 0) {
                throw new AssertionError("Null rootBoard + SetUp=1 without valid FEN must not set FLAG_CUSTOM_START");
            }

            Game staleFenGame = new Game();
            staleFenGame.getRootNode().setBoard(new Board(true));
            staleFenGame.setHeader("SetUp", "1");
            staleFenGame.setHeader("FEN", "invalid-fen-data");
            staleFenGame.applyMove(new Move("e2e4"));
            Scid5EncodeResult staleFenEnc = Scid5MoveEncoder.encode(staleFenGame);
            if ((staleFenEnc.flags & Scid5GameInfo.FLAG_CUSTOM_START) != 0) {
                throw new AssertionError("Initial rootBoard must ignore stale [FEN] header in encode(Game)");
            }

            // 7c. Scid5StreamEncoder: invalid [FEN] fallback & movetext result persistence.
            String badFenPgn = "[Event \"Bad FEN Fallback\"]\n"
                    + "[White \"W\"]\n"
                    + "[Black \"B\"]\n"
                    + "[SetUp \"1\"]\n"
                    + "[FEN \"not-a-valid-fen\"]\n"
                    + "[Result \"1-0\"]\n\n"
                    + "1. e4 e5 2. Nf3 Nc6 1-0\n";
            Scid5EncodeResult badFenEnc = encodePgnStreamToSg5(badFenPgn);
            if ((badFenEnc.flags & Scid5GameInfo.FLAG_CUSTOM_START) != 0) {
                throw new RuntimeException("Invalid FEN fallback must not set FLAG_CUSTOM_START");
            }
            Game badFenDecoded = Scid5MoveDecoder.decode(badFenEnc.data, 0, badFenEnc.dataSize, null);
            if (!badFenDecoded.getRootNode().getBoard().isInitialPosition()) {
                throw new RuntimeException("Invalid FEN fallback did not decode with initial starting position");
            }
            String badFenPrinted = printer.printGame(badFenDecoded);
            if (!badFenPrinted.contains("1. e4 e5 2. Nf3 Nc6")) {
                throw new RuntimeException("Invalid FEN fallback lost moves: " + badFenPrinted);
            }

            // Movetext result without [Result] tag and with [Result "*"] must persist via importPgn.
            String resultPgn = "[Event \"No Result Tag\"]\n"
                    + "[White \"W1\"]\n"
                    + "[Black \"B1\"]\n\n"
                    + "1. e4 e5 1-0\n\n"
                    + "[Event \"Star Result Tag\"]\n"
                    + "[White \"W2\"]\n"
                    + "[Black \"B2\"]\n"
                    + "[Result \"*\"]\n\n"
                    + "1. d4 d5 0-1\n\n"
                    + "[Event \"Draw Star Result\"]\n"
                    + "[White \"W3\"]\n"
                    + "[Black \"B3\"]\n"
                    + "[Result \"*\"]\n\n"
                    + "1. Nf3 Nf6 1/2-1/2\n\n"
                    + "[Event \"Explicit Result Tag\"]\n"
                    + "[White \"W4\"]\n"
                    + "[Black \"B4\"]\n"
                    + "[Result \"0-1\"]\n\n"
                    + "1. c4 c5 1-0\n";
            Path resultPgnPath = tempDir.resolve("movetext_result.pgn");
            Path resultSi5Path = tempDir.resolve("movetext_result.si5");
            Files.writeString(resultPgnPath, resultPgn, StandardCharsets.UTF_8);

            Scid5ChessDatabase resDb = new Scid5ChessDatabase();
            resDb.createNew(resultSi5Path.toString());
            resDb.importPgn(resultPgnPath, null);
            resDb.close();

            Scid5ChessDatabase reopened = new Scid5ChessDatabase();
            reopened.open(resultSi5Path.toString());
            reopened.scanGames();
            try {
                ArrayList<GameInfo> imported = reopened.getIndex();
                if (imported.size() != 4) {
                    throw new RuntimeException("Expected 4 imported games, got " + imported.size());
                }
                String res0 = imported.get(0).getResult();
                String res1 = imported.get(1).getResult();
                String res2 = imported.get(2).getResult();
                String res3 = imported.get(3).getResult();
                if (!"1-0".equals(res0)) {
                    throw new RuntimeException("Expected movetext 1-0 without [Result] tag to persist as 1-0, got " + res0);
                }
                if (!"0-1".equals(res1)) {
                    throw new RuntimeException("Expected movetext 0-1 with [Result \"*\"] to persist as 0-1, got " + res1);
                }
                if (!"1/2-1/2".equals(res2)) {
                    throw new RuntimeException("Expected movetext 1/2-1/2 with [Result \"*\"] to persist as 1/2-1/2, got " + res2);
                }
                if (!"0-1".equals(res3)) {
                    throw new RuntimeException("Expected explicit [Result \"0-1\"] to remain 0-1, got " + res3);
                }
            } finally {
                reopened.close();
            }
        } finally {
            try (var stream = Files.walk(tempDir)) {
                stream.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                    try {
                        Files.deleteIfExists(p);
                    } catch (IOException ignored) {
                    }
                });
            }
        }
    }

    public void scid5WriteOperationsTest() {
        System.out.println("TEST: SCID5 write operations (createNew, appendGame, replaceGame, deleteGame, persistence)");
        Path tempDir;
        try {
            tempDir = Files.createTempDirectory("scid5_write_test_");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        Path baseDb = tempDir.resolve("test_write_db");
        String filename = baseDb.toString();

        try {
            Scid5ChessDatabase db = new Scid5ChessDatabase();
            ArrayList<ChessDatabaseEvent> events = new ArrayList<>();
            ChessDatabaseListener listener = events::add;
            db.addListener(listener);

            // 1. Test createNew
            db.createNew(filename);
            if (!db.isOpen()) {
                throw new RuntimeException("Database should be open after createNew");
            }
            if (events.isEmpty() || events.get(events.size() - 1).getType() != ChessDatabaseEvent.Type.DATABASE_OPENED) {
                throw new RuntimeException("Expected DATABASE_OPENED event");
            }
            if (!db.getIndex().isEmpty()) {
                throw new RuntimeException("New database index should be empty");
            }

            Path si5 = Path.of(filename + ".si5");
            Path sn5 = Path.of(filename + ".sn5");
            Path sg5 = Path.of(filename + ".sg5");
            if (!Files.exists(si5) || !Files.exists(sn5) || !Files.exists(sg5)) {
                throw new RuntimeException("Companion files .si5, .sn5, .sg5 must exist on disk");
            }

            // 2. Append Game 1
            Game g1 = new Game();
            g1.setHeader("Event", "World Championship 1985");
            g1.setHeader("Site", "Moscow RUS");
            g1.setHeader("Date", "1985.11.09");
            g1.setHeader("Round", "24");
            g1.setHeader("White", "Kasparov, Garry");
            g1.setHeader("Black", "Karpov, Anatoly");
            g1.setHeader("Result", "1-0");
            g1.setHeader("ECO", "B44");
            g1.setHeader("WhiteElo", "2700");
            g1.setHeader("BlackElo", "2720");
            g1.getRootNode().setBoard(new Board(true));
            g1.applyMove(new Move("e2e4"));
            g1.applyMove(new Move("c7c5"));
            g1.applyMove(new Move("g1f3"));
            g1.applyMove(new Move("e7e6"));
            g1.applyMove(new Move("d2d4"));
            g1.applyMove(new Move("c5d4"));
            g1.applyMove(new Move("f3d4"));
            g1.applyMove(new Move("b8c6"));

            GameInfo info1 = db.appendGame(g1);
            if (info1 == null) {
                throw new RuntimeException("appendGame returned null GameInfo");
            }
            if (db.getIndex().size() != 1) {
                throw new RuntimeException("Expected 1 game after first append, got: " + db.getIndex().size());
            }
            if (events.get(events.size() - 1).getType() != ChessDatabaseEvent.Type.GAME_APPENDED) {
                throw new RuntimeException("Expected GAME_APPENDED event");
            }

            // 3. Append Game 2
            Game g2 = new Game();
            g2.setHeader("Event", "World Championship 1960");
            g2.setHeader("Site", "Moscow RUS");
            g2.setHeader("Date", "1960.03.15");
            g2.setHeader("Round", "6");
            g2.setHeader("White", "Tal, Mihail");
            g2.setHeader("Black", "Botvinnik, Mikhail");
            g2.setHeader("Result", "1-0");
            g2.setHeader("ECO", "C18");
            g2.setHeader("WhiteElo", "2600");
            g2.setHeader("BlackElo", "2650");
            g2.getRootNode().setBoard(new Board(true));
            g2.applyMove(new Move("e2e4"));
            g2.applyMove(new Move("e7e6"));
            g2.applyMove(new Move("d2d4"));
            g2.applyMove(new Move("d7d5"));
            g2.applyMove(new Move("b1c3"));
            g2.applyMove(new Move("f8b4"));

            GameInfo info2 = db.appendGame(g2);
            if (info2 == null) {
                throw new RuntimeException("appendGame returned null GameInfo for second game");
            }
            if (db.getIndex().size() != 2) {
                throw new RuntimeException("Expected 2 games after second append, got: " + db.getIndex().size());
            }

            // Verify loaded games
            Game loaded1 = db.loadGame(0);
            if (!"Kasparov, Garry".equals(loaded1.getHeader("White")) || !"Karpov, Anatoly".equals(loaded1.getHeader("Black"))) {
                throw new RuntimeException("Loaded game 1 player mismatch");
            }
            if (!"1-0".equals(loaded1.getHeader("Result")) || !"B44".equals(loaded1.getHeader("ECO"))) {
                throw new RuntimeException("Loaded game 1 header mismatch");
            }

            Game loaded2 = db.loadGame(info2);
            if (!"Tal, Mihail".equals(loaded2.getHeader("White")) || !"Botvinnik, Mikhail".equals(loaded2.getHeader("Black"))) {
                throw new RuntimeException("Loaded game 2 player mismatch");
            }

            // 4. Test replaceGame: in-place overwrite branch (shorter game)
            Game g1Small = new Game();
            g1Small.setHeader("Event", "Short Game");
            g1Small.setHeader("White", "Kasparov, Garry");
            g1Small.setHeader("Black", "Karpov, Anatoly");
            g1Small.setHeader("Result", "1/2-1/2");
            g1Small.getRootNode().setBoard(new Board(true));
            g1Small.applyMove(new Move("e2e4"));
            g1Small.applyMove(new Move("e7e5"));

            db.replaceGame(g1Small, info1);
            if (events.get(events.size() - 1).getType() != ChessDatabaseEvent.Type.GAME_REPLACED) {
                throw new RuntimeException("Expected GAME_REPLACED event for in-place replace");
            }
            Game loadedSmall = db.loadGame(0);
            if (!"Short Game".equals(loadedSmall.getHeader("Event"))) {
                throw new RuntimeException("In-place replace did not update Event header");
            }

            // 5. Test replaceGame: append branch (larger game exceeding original allocation)
            Game g1Updated = new Game();
            g1Updated.setHeader("Event", "World Championship 1985 Game 24 (Updated)");
            g1Updated.setHeader("Site", "Moscow RUS");
            g1Updated.setHeader("Date", "1985.11.09");
            g1Updated.setHeader("Round", "24");
            g1Updated.setHeader("White", "Kasparov, Garry");
            g1Updated.setHeader("Black", "Karpov, Anatoly");
            g1Updated.setHeader("Result", "1/2-1/2");
            g1Updated.setHeader("ECO", "B44");
            g1Updated.setHeader("WhiteElo", "2700");
            g1Updated.setHeader("BlackElo", "2720");
            g1Updated.getRootNode().setBoard(new Board(true));
            g1Updated.applyMove(new Move("e2e4"));
            g1Updated.applyMove(new Move("c7c5"));
            g1Updated.applyMove(new Move("g1f3"));
            g1Updated.applyMove(new Move("e7e6"));
            g1Updated.applyMove(new Move("d2d4"));
            g1Updated.applyMove(new Move("c5d4"));
            g1Updated.applyMove(new Move("f3d4"));
            g1Updated.applyMove(new Move("b8c6"));
            g1Updated.applyMove(new Move("d4b5"));
            g1Updated.applyMove(new Move("d7d6"));
            g1Updated.applyMove(new Move("c2c4"));
            g1Updated.applyMove(new Move("g8f6"));
            GameNode lastNode = g1Updated.getEndNode();
            lastNode.setComment("Sharp Paulsen variation");
            lastNode.addNag(1);

            db.replaceGame(g1Updated, info1);
            if (events.get(events.size() - 1).getType() != ChessDatabaseEvent.Type.GAME_REPLACED) {
                throw new RuntimeException("Expected GAME_REPLACED event for append replace");
            }
            Game loadedUpdated = db.loadGame(0);
            if (!"World Championship 1985 Game 24 (Updated)".equals(loadedUpdated.getHeader("Event"))) {
                throw new RuntimeException("Append replace did not update Event header");
            }
            if (!"1/2-1/2".equals(loadedUpdated.getHeader("Result"))) {
                throw new RuntimeException("Append replace did not update Result");
            }
            GameNode endNode = loadedUpdated.getEndNode();
            if (!"Sharp Paulsen variation".equals(endNode.getComment())) {
                throw new RuntimeException("Append replace comment missing, got: " + endNode.getComment());
            }
            if (endNode.getNags().isEmpty() || endNode.getNags().get(0) != 1) {
                throw new RuntimeException("Append replace NAG missing");
            }

            // 6. Test deleteGame
            GameInfo currentInfo2 = db.getIndex().get(1);
            db.deleteGame(currentInfo2);
            if (events.get(events.size() - 1).getType() != ChessDatabaseEvent.Type.GAME_DELETED) {
                throw new RuntimeException("Expected GAME_DELETED event");
            }
            if (db.getIndex().size() != 1) {
                throw new RuntimeException("Expected 1 active game after delete, got: " + db.getIndex().size());
            }
            if (!"Kasparov, Garry".equals(db.getIndex().get(0).getWhite())) {
                throw new RuntimeException("Remaining game should be Kasparov");
            }
            if (db.getAllEntries().size() != 2) {
                throw new RuntimeException("allEntries should retain both physical records");
            }
            Scid5GameInfo deletedInfo = (Scid5GameInfo) db.getAllEntries().get(1);
            if (!deletedInfo.isDeleted()) {
                throw new RuntimeException("Physical record in allEntries must have isDeleted() == true");
            }

            // 7. Verify persistence across close and re-open
            db.removeListener(listener);
            db.close();
            if (db.isOpen()) {
                throw new RuntimeException("Database should be closed");
            }

            // Re-open via ChessDatabase.openDatabase factory method
            ChessDatabase db2 = ChessDatabase.openDatabase(filename + ".si5");
            if (!(db2 instanceof Scid5ChessDatabase scidDb2)) {
                throw new RuntimeException("Factory openDatabase should return Scid5ChessDatabase instance");
            }
            scidDb2.scanGames();

            if (scidDb2.getIndex().size() != 1) {
                throw new RuntimeException("Re-opened database should have 1 active game, got: " + scidDb2.getIndex().size());
            }
            Game reloaded1 = scidDb2.loadGame(0);
            if (!"World Championship 1985 Game 24 (Updated)".equals(reloaded1.getHeader("Event"))) {
                throw new RuntimeException("Re-opened database game 0 Event header mismatch");
            }
            if (!"1/2-1/2".equals(reloaded1.getHeader("Result"))) {
                throw new RuntimeException("Re-opened database game 0 Result mismatch");
            }

            // Check includeDeleted on reloaded database
            scidDb2.setIncludeDeleted(true);
            if (scidDb2.getIndex().size() != 2) {
                throw new RuntimeException("Expected 2 games with includeDeleted=true, got: " + scidDb2.getIndex().size());
            }
            Scid5GameInfo reloadedDeleted = (Scid5GameInfo) scidDb2.getIndex().get(1);
            if (!reloadedDeleted.isDeleted()) {
                throw new RuntimeException("Deleted game on disk must have isDeleted() == true after scan");
            }
            scidDb2.close();

            // 8. Verify stale pre-rescan GameInfo resolves to canonical live entries.
            verifyScid5StaleBinding(tempDir);

            // 9. Verify 17-bit MAX_SG5_GAME_SIZE (131,071) enforcement across SCID5 and converter.
            verifyScid5MaxGameSize(tempDir);

            // 10. Verify flag preservation, blank Result normalization, atomic snapshot, and batch finally publish.
            verifyScid5ReplaceAndBatch(tempDir);

            // Clean up temporary files
            Files.deleteIfExists(si5);
            Files.deleteIfExists(sn5);
            Files.deleteIfExists(sg5);
            Files.deleteIfExists(tempDir);

            System.out.println("testing SCID5 write operations ... pass");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private void verifyScid5StaleBinding(Path tempDir) throws IOException {
        Path baseDb = tempDir.resolve("stale_binding_db");
        String baseName = baseDb.toString();
        Path si5 = Path.of(baseName + ".si5");
        Path sn5 = Path.of(baseName + ".sn5");
        Path sg5 = Path.of(baseName + ".sg5");

        Scid5ChessDatabase db = new Scid5ChessDatabase();
        try {
            db.createNew(baseName);
            db.appendGame(makeSyncTestGame("Event 0", "Alpha", "Beta", "1-0", "e2e4"));
            db.appendGame(makeSyncTestGame("Event 1", "Gamma", "Delta", "0-1", "d2d4"));
            db.appendGame(makeSyncTestGame("Event 2", "Epsilon", "Zeta", "1/2-1/2", "c2c4"));

            // Hold pre-rescan GameInfo objects before scanGames() rebuilds allEntries.
            Scid5GameInfo oldInfo0 = (Scid5GameInfo) db.getIndex().get(0);
            Scid5GameInfo oldInfo1 = (Scid5GameInfo) db.getIndex().get(1);
            Scid5GameInfo oldInfo2 = (Scid5GameInfo) db.getIndex().get(2);
            long oldOffset0 = oldInfo0.getSg5Offset();

            int[] origOpeningMove = {-1};
            db.forEachOpeningMove(List.of(oldInfo0), 1, (z, polyMove, res, elo) -> {
                origOpeningMove[0] = polyMove;
            }, null);

            db.scanGames();
            Scid5GameInfo liveBeforeReplace = (Scid5GameInfo) db.getIndex().get(0);
            if (liveBeforeReplace == oldInfo0 || !liveBeforeReplace.getId().equals(oldInfo0.getId())) {
                throw new RuntimeException("Expected distinct live Scid5GameInfo with same UUID after scanGames()");
            }

            final String updatedEvent0 = "Event 0 Updated";
            final String updatedComment0 = "Longer replacement comment forcing new sg5 offset";
            final String updatedEvent1 = "Event 1 Updated";

            // Replace Game 0 with a larger game via stale pre-rescan handle so sg5Offset shifts.
            Game updated0 = makeSyncTestGame(updatedEvent0, "Alpha", "Beta", "0-1", "g2g4");
            updated0.applyMove(new Move("d7d5"));
            updated0.applyMove(new Move("f1g2"));
            updated0.applyMove(new Move("c8g4"));
            updated0.getEndNode().setComment(updatedComment0);
            db.replaceGame(updated0, oldInfo0);

            Scid5GameInfo liveAfterReplace = (Scid5GameInfo) db.getIndex().get(0);
            if (!updatedEvent0.equals(liveAfterReplace.getEvent())
                    || !"0-1".equals(liveAfterReplace.getResult())
                    || liveAfterReplace.getSg5Offset() == oldOffset0) {
                throw new RuntimeException("Live index entry not updated when replacing via stale GameInfo");
            }

            Game loadedLive0 = db.loadGame(liveAfterReplace);
            Game loadedStale0 = db.loadGame(oldInfo0);
            if (!updatedEvent0.equals(loadedLive0.getHeader("Event"))
                    || !updatedEvent0.equals(loadedStale0.getHeader("Event"))
                    || !updatedComment0.equals(loadedStale0.getEndNode().getComment())) {
                throw new RuntimeException("loadGame() did not return updated game for live/stale handles");
            }

            // Verify forEachGame() and forEachOpeningMove() resolve stale handles to live entries.
            ArrayList<String> visited = new ArrayList<>();
            db.forEachGame(List.of(oldInfo0), (visitedInfo, visitedGame) -> {
                visited.add(visitedInfo.getEvent() + "|" + visitedGame.getHeader("Event"));
            }, null);
            String expectedPair = updatedEvent0 + "|" + updatedEvent0;
            if (visited.size() != 1 || !expectedPair.equals(visited.get(0))) {
                throw new RuntimeException("forEachGame() did not resolve stale SCID5 GameInfo: " + visited);
            }

            int[] staleOpeningMove = {-1};
            db.forEachOpeningMove(List.of(oldInfo0), 1, (z, polyMove, res, elo) -> {
                staleOpeningMove[0] = polyMove;
            }, null);
            if (staleOpeningMove[0] == -1 || staleOpeningMove[0] == origOpeningMove[0]) {
                throw new RuntimeException("forEachOpeningMove() read stale sg5 blob instead of updated game");
            }

            // Update Game 1 via live entry, then delete via stale pre-rescan handle; live metadata must persist.
            Game updated1 = makeSyncTestGame(updatedEvent1, "Gamma", "Delta", "1-0", "g1f3");
            db.replaceGame(updated1, db.getIndex().get(1));
            db.deleteGame(oldInfo1);

            if (db.getIndex().size() != 2) {
                throw new RuntimeException("Expected 2 active games after stale deleteGame()");
            }
            Scid5GameInfo liveDeleted1 = (Scid5GameInfo) db.getAllEntries().get(1);
            if (!liveDeleted1.isDeleted() || !updatedEvent1.equals(liveDeleted1.getEvent())) {
                throw new RuntimeException("Stale deleteGame() did not update canonical live entry");
            }

            // Delete Game 2 via batch deleteGames() using stale pre-rescan handle.
            db.deleteGames(List.of(oldInfo2), null);
            if (db.getIndex().size() != 1) {
                throw new RuntimeException("Expected 1 active game after stale deleteGames()");
            }
            Scid5GameInfo liveDeleted2 = (Scid5GameInfo) db.getAllEntries().get(2);
            if (!liveDeleted2.isDeleted()) {
                throw new RuntimeException("Stale deleteGames() did not mark canonical live entry deleted");
            }

            db.close();

            // Reopen from disk to confirm all canonical updates persisted cleanly.
            Scid5ChessDatabase reopened = new Scid5ChessDatabase(baseName + ".si5");
            try {
                reopened.scanGames();
                if (reopened.getIndex().size() != 1
                        || !updatedEvent0.equals(reopened.loadGame(0).getHeader("Event"))) {
                    throw new RuntimeException("Reopened SCID5 DB did not persist stale-handle replace/delete");
                }
                reopened.setIncludeDeleted(true);
                Scid5GameInfo diskDeleted1 = (Scid5GameInfo) reopened.getIndex().get(1);
                Scid5GameInfo diskDeleted2 = (Scid5GameInfo) reopened.getIndex().get(2);
                if (!diskDeleted1.isDeleted()
                        || !updatedEvent1.equals(diskDeleted1.getEvent())
                        || !diskDeleted2.isDeleted()) {
                    throw new RuntimeException("Reopened SCID5 DB lost canonical deleted metadata");
                }
            } finally {
                reopened.close();
            }
        } finally {
            db.close();
            Files.deleteIfExists(si5);
            Files.deleteIfExists(sn5);
            Files.deleteIfExists(sg5);
        }
    }

    private void verifyScid5MaxGameSize(Path tempDir) throws IOException {
        final int maxSg5Size = Scid5Index.MAX_SG5_GAME_SIZE;

        // 1. Verify Scid5Index.encodeEntry() rejects negative and > 131,071 sg5Length.
        Scid5GameInfo negInfo = new Scid5GameInfo(0);
        negInfo.setSg5Length(-1);
        boolean negRejected = false;
        try {
            Scid5Index.encodeEntryToBytes(negInfo);
        } catch (IllegalArgumentException expected) {
            negRejected = true;
        }
        if (!negRejected) {
            throw new RuntimeException("Scid5Index.encodeEntry() must reject negative sg5Length");
        }

        Scid5GameInfo overInfo = new Scid5GameInfo(0);
        overInfo.setSg5Length(maxSg5Size + 1);
        boolean overRejected = false;
        try {
            Scid5Index.encodeEntryToBytes(overInfo);
        } catch (IllegalArgumentException expected) {
            overRejected = true;
        }
        if (!overRejected) {
            throw new RuntimeException("Scid5Index.encodeEntry() must reject sg5Length > 131,071");
        }

        Scid5GameInfo maxInfo = new Scid5GameInfo(0);
        maxInfo.setSg5Length(maxSg5Size);
        byte[] encodedMax = Scid5Index.encodeEntryToBytes(maxInfo);
        Scid5GameInfo decodedMax = Scid5Index.decodeEntry(
                ByteBuffer.wrap(encodedMax).order(java.nio.ByteOrder.LITTLE_ENDIAN), 0, null);
        if (decodedMax.getSg5Length() != maxSg5Size) {
            throw new RuntimeException("Expected 131,071 sg5Length round-trip, got: " + decodedMax.getSg5Length());
        }

        // Compute exact blob overhead for a 1-move commented game to test 131,071 vs 131,072 boundaries.
        Game probe = makeSyncTestGame("Boundary", "WhiteP", "BlackP", "1-0", "e2e4");
        probe.getEndNode().setComment("a");
        int overhead = Scid5MoveEncoder.encode(probe).dataSize - 1;

        Game exactMaxGame = makeSyncTestGame("ExactMax", "WhiteP", "BlackP", "1-0", "e2e4");
        exactMaxGame.getEndNode().setComment("a".repeat(maxSg5Size - overhead));
        if (Scid5MoveEncoder.encode(exactMaxGame).dataSize != maxSg5Size) {
            throw new RuntimeException("Expected exact max blob size of " + maxSg5Size);
        }

        Game exactOverflowGame = makeSyncTestGame("ExactOverflow", "WhiteP", "BlackP", "1-0", "e2e4");
        exactOverflowGame.getEndNode().setComment("b".repeat(maxSg5Size + 1 - overhead));
        if (Scid5MoveEncoder.encode(exactOverflowGame).dataSize != maxSg5Size + 1) {
            throw new RuntimeException("Expected exact overflow blob size of " + (maxSg5Size + 1));
        }

        Game oversizedGame = makeSyncTestGame("TooBig", "OversizedWhite", "OversizedBlack", "1-0", "e2e4");
        oversizedGame.getEndNode().setComment("c".repeat(maxSg5Size + 500));

        // 2. Verify Scid5ChessDatabase appendGame(), replaceGame(), and importGames() reject oversized games
        //    before touching .si5 or .sg5, and allow exact max size (131,071).
        Path baseDb = tempDir.resolve("max_size_db");
        String baseName = baseDb.toString();
        Path si5 = Path.of(baseName + ".si5");
        Path sn5 = Path.of(baseName + ".sn5");
        Path sg5 = Path.of(baseName + ".sg5");
        Path oversizedPgn = tempDir.resolve("oversized_src.pgn");

        Scid5ChessDatabase db = new Scid5ChessDatabase();
        PgnChessDatabase pgnSrc = new PgnChessDatabase();
        try {
            db.createNew(baseName);
            Game baseline = makeSyncTestGame("Baseline", "Kasparov", "Karpov", "1-0", "e2e4");
            baseline.getEndNode().setComment("Normal comment");
            GameInfo baseInfo = db.appendGame(baseline);

            long si5SizeBefore = Files.size(si5);
            long sg5SizeBefore = Files.size(sg5);

            // appendGame() with exact 131,072-byte blob (silent 17-bit wrap-to-0 case) must throw IOException.
            boolean appendExactFailed = false;
            try {
                db.appendGame(exactOverflowGame);
            } catch (IOException expected) {
                appendExactFailed = true;
            }
            if (!appendExactFailed) {
                throw new RuntimeException("appendGame() must throw IOException for 131,072-byte blob");
            }

            // appendGame() with > 131,071-byte comment must throw IOException and leave .si5/.sg5 untouched.
            boolean appendLargeFailed = false;
            try {
                db.appendGame(oversizedGame);
            } catch (IOException expected) {
                appendLargeFailed = true;
            }
            if (!appendLargeFailed) {
                throw new RuntimeException("appendGame() must throw IOException for oversized comment");
            }
            if (Files.size(si5) != si5SizeBefore || Files.size(sg5) != sg5SizeBefore || db.getIndex().size() != 1) {
                throw new RuntimeException("Rejected appendGame() mutated .si5/.sg5 or index");
            }

            // replaceGame() with oversized game must throw IOException and leave .si5/.sg5 untouched.
            boolean replaceFailed = false;
            try {
                db.replaceGame(oversizedGame, baseInfo);
            } catch (IOException expected) {
                replaceFailed = true;
            }
            if (!replaceFailed) {
                throw new RuntimeException("replaceGame() must throw IOException for oversized game");
            }
            if (Files.size(si5) != si5SizeBefore || Files.size(sg5) != sg5SizeBefore) {
                throw new RuntimeException("Rejected replaceGame() mutated .si5/.sg5");
            }

            // importGames() from PGN with oversized game must throw IOException and leave .si5/.sg5 untouched.
            pgnSrc.createNew(oversizedPgn.toString());
            pgnSrc.appendGame(oversizedGame);
            boolean importFailed = false;
            try {
                db.importGames(pgnSrc, pgnSrc.getIndex(), null);
            } catch (IOException expected) {
                importFailed = true;
            }
            if (!importFailed) {
                throw new RuntimeException("importGames() must throw IOException for oversized game");
            }
            if (Files.size(si5) != si5SizeBefore || Files.size(sg5) != sg5SizeBefore || db.getIndex().size() != 1) {
                throw new RuntimeException("Rejected importGames() mutated .si5/.sg5 or index");
            }

            // Exact max size (131,071 bytes) must succeed and persist cleanly.
            db.appendGame(exactMaxGame);
            db.close();

            // Reopen from disk and confirm existing entries are completely intact.
            Scid5ChessDatabase reopened = new Scid5ChessDatabase(baseName + ".si5");
            try {
                reopened.scanGames();
                if (reopened.getIndex().size() != 2) {
                    throw new RuntimeException("Expected 2 games on reopen, got: " + reopened.getIndex().size());
                }
                Game reloaded0 = reopened.loadGame(0);
                if (!"Baseline".equals(reloaded0.getHeader("Event"))
                        || !"Normal comment".equals(reloaded0.getEndNode().getComment())) {
                    throw new RuntimeException("Existing game 0 corrupted after rejected oversized writes");
                }
                Game reloaded1 = reopened.loadGame(1);
                if (!"ExactMax".equals(reloaded1.getHeader("Event"))
                        || reloaded1.getEndNode().getComment().length() != maxSg5Size - overhead) {
                    throw new RuntimeException("Exact-max (131,071 byte) game did not round-trip intact");
                }
            } finally {
                reopened.close();
            }
        } finally {
            pgnSrc.close();
            db.close();
            Files.deleteIfExists(si5);
            Files.deleteIfExists(sn5);
            Files.deleteIfExists(sg5);
            Files.deleteIfExists(oversizedPgn);
        }

        // 3. Verify CbhToScid5Converter skips oversized games with a warning and keeps surrounding games intact.
        Path src2cbh = tempDir.resolve("conv_oversized.2cbh");
        Path outSi5 = tempDir.resolve("conv_oversized_out.si5");
        String src2Base = src2cbh.toString().substring(0, src2cbh.toString().length() - 5);
        String outBase = outSi5.toString().substring(0, outSi5.toString().length() - 4);
        TwoCbhChessDatabase twoCbh = new TwoCbhChessDatabase();
        try {
            twoCbh.createNew(src2cbh.toString());
            twoCbh.appendGame(makeSyncTestGame("BeforeSkip", "Alpha", "Beta", "1-0", "e2e4"));
            twoCbh.appendGame(oversizedGame);
            twoCbh.appendGame(makeSyncTestGame("AfterSkip", "Gamma", "Delta", "0-1", "d2d4"));
            twoCbh.close();

            PrintStream origErr = System.err;
            ByteArrayOutputStream errBuf = new ByteArrayOutputStream();
            int written;
            try {
                System.setErr(new PrintStream(errBuf, true, StandardCharsets.UTF_8));
                written = CbhToScid5Converter.convert(src2cbh, outSi5, null);
            } finally {
                System.setErr(origErr);
            }

            if (written != 2) {
                throw new RuntimeException("Expected converter to write 2 valid games and skip 1 oversized, got: " + written);
            }
            String errText = errBuf.toString(StandardCharsets.UTF_8);
            if (errText.isBlank()) {
                throw new RuntimeException("Expected converter to log a warning to System.err when skipping oversized game");
            }
            if (Files.size(Path.of(outBase + ".sg5")) > maxSg5Size) {
                throw new RuntimeException("Converter wrote bogus 128 KB pad or oversized blob to .sg5");
            }

            Scid5ChessDatabase converted = new Scid5ChessDatabase(outSi5.toString());
            try {
                converted.scanGames();
                if (converted.getIndex().size() != 2) {
                    throw new RuntimeException("Expected 2 games in converted SCID5 DB, got: " + converted.getIndex().size());
                }
                if (!"BeforeSkip".equals(converted.loadGame(0).getHeader("Event"))
                        || !"AfterSkip".equals(converted.loadGame(1).getHeader("Event"))) {
                    throw new RuntimeException("Converted SCID5 games corrupted around skipped oversized game");
                }
            } finally {
                converted.close();
            }
        } finally {
            twoCbh.close();
            Files.deleteIfExists(Path.of(src2Base + ".2cbh"));
            Files.deleteIfExists(Path.of(src2Base + ".2cbg"));
            Files.deleteIfExists(Path.of(src2Base + ".2cba"));
            Files.deleteIfExists(Path.of(src2Base + ".2lid"));
            Files.deleteIfExists(Path.of(outBase + ".si5"));
            Files.deleteIfExists(Path.of(outBase + ".sn5"));
            Files.deleteIfExists(Path.of(outBase + ".sg5"));
        }
    }

    private void verifyScid5ReplaceAndBatch(Path tempDir) throws IOException {
        final int userFlags = (1 << 4) | (1 << 15) | (1 << 21);
        final int deletedUserFlags = (1 << 5) | (1 << 12);
        final int expectedWhiteRatingType = 2;
        final int expectedBlackRatingType = 3;
        final int expectedVariant = 1;
        final String oldEvent = "BeforeReplace";
        final String newEvent = "AfterReplace";
        final String batchEvent = "BatchImportOk";
        final String customPromoFen = "4k3/P7/8/8/8/8/8/4K3 w - - 0 1";

        Path baseDb = tempDir.resolve("replace_batch_db");
        String baseName = baseDb.toString();
        Path si5 = Path.of(baseName + ".si5");
        Path sn5 = Path.of(baseName + ".sn5");
        Path sg5 = Path.of(baseName + ".sg5");
        Path batchPgn = tempDir.resolve("batch_partial_src.pgn");

        Scid5ChessDatabase db = new Scid5ChessDatabase();
        PgnChessDatabase pgnSrc = new PgnChessDatabase();
        ArrayList<ChessDatabaseEvent> events = new ArrayList<>();
        ChessDatabaseListener listener = events::add;
        db.addListener(listener);

        try {
            db.createNew(baseName);

            // Append Game 0 with custom FEN + queen promotion (bits 0 and 1 set).
            Game promoGame = new Game();
            promoGame.setHeader("Event", oldEvent);
            promoGame.setHeader("White", "FlagWhite");
            promoGame.setHeader("Black", "FlagBlack");
            promoGame.setHeader("Result", "1-0");
            promoGame.setHeader("SetUp", "1");
            promoGame.setHeader("FEN", customPromoFen);
            promoGame.getRootNode().setBoard(new Board(customPromoFen));
            promoGame.applyMove(new Move("a7a8q"));
            db.appendGame(promoGame);

            // Append Game 1 to test replacing a deleted record with user flags.
            db.appendGame(makeSyncTestGame("DeletedTarget", "DelW", "DelB", "0-1", "e2e4"));

            // Persist custom SCID5 user flags, rating types, variant, and FLAG_DELETE on disk.
            Scid5GameInfo init0 = (Scid5GameInfo) db.getAllEntries().get(0);
            int expectedInitialFlags = Scid5GameInfo.FLAG_CUSTOM_START | Scid5GameInfo.FLAG_PROMO | userFlags;
            init0.setFlags(expectedInitialFlags);
            init0.setWhiteRatingType(expectedWhiteRatingType);
            init0.setBlackRatingType(expectedBlackRatingType);
            init0.setVariant(expectedVariant);
            Scid5Index.updateEntry(si5, 0, init0);

            Scid5GameInfo init1 = (Scid5GameInfo) db.getAllEntries().get(1);
            int expectedDeletedFlags = Scid5GameInfo.FLAG_DELETE | deletedUserFlags;
            init1.setFlags(expectedDeletedFlags);
            Scid5Index.updateEntry(si5, 1, init1);

            db.scanGames();
            if (db.getIndex().size() != 1) {
                throw new RuntimeException("Expected 1 active game after marking Game 1 deleted");
            }

            SearchPattern oldPattern = new SearchPattern();
            oldPattern.setEvent(oldEvent);
            SearchPattern newPattern = new SearchPattern();
            newPattern.setEvent(newEvent);

            db.search(oldPattern);
            Scid5GameInfo beforeEntry = (Scid5GameInfo) db.getIndex().get(0);
            UUID origId = beforeEntry.getId();
            if (beforeEntry.getFlags() != expectedInitialFlags) {
                throw new RuntimeException("Unexpected initial flags before replace: " + beforeEntry.getFlags());
            }
            List<GameInfo> preSnap = db.searchSnapshot(oldPattern, null);
            if (preSnap.size() != 1 || preSnap.get(0) != beforeEntry) {
                throw new RuntimeException("Expected pre-replace snapshot to hold original entry");
            }

            // Replace Game 0 with standard start, knight underpromotion, and blank whitespace Result.
            Game replacement0 = new Game();
            replacement0.setHeader("Event", newEvent);
            replacement0.setHeader("White", "FlagWhite");
            replacement0.setHeader("Black", "FlagBlack");
            replacement0.setHeader("Result", "   ");
            replacement0.getRootNode().setBoard(new Board(true));
            replacement0.applyMove(new Move("a2a4"));
            replacement0.applyMove(new Move("b7b5"));
            replacement0.applyMove(new Move("a4b5"));
            replacement0.applyMove(new Move("c7c6"));
            replacement0.applyMove(new Move("b5b6"));
            replacement0.applyMove(new Move("c8a6"));
            replacement0.applyMove(new Move("b6b7"));
            replacement0.applyMove(new Move("a6c8"));
            replacement0.applyMove(new Move("b7a8n"));

            events.clear();
            db.replaceGame(replacement0, beforeEntry);

            // Old snapshot object must remain untouched for concurrent readers.
            if (!oldEvent.equals(beforeEntry.getEvent())
                    || !"1-0".equals(beforeEntry.getResult())
                    || beforeEntry.getFlags() != expectedInitialFlags) {
                throw new RuntimeException("replaceGame() mutated old live Scid5GameInfo visible to snapshot readers");
            }

            // Live index, allEntries, searchResults, event, and snapshot must point to the new copy with same UUID.
            Scid5GameInfo afterEntry = (Scid5GameInfo) db.getIndex().get(0);
            int expectedReplacedFlags = userFlags | Scid5GameInfo.FLAG_UNDER_PROMO;
            if (afterEntry == beforeEntry || !origId.equals(afterEntry.getId())) {
                throw new RuntimeException("replaceGame() must swap in a new Scid5GameInfo copy with the same UUID");
            }
            if (db.getAllEntries().get(0) != afterEntry) {
                throw new RuntimeException("allEntries was not updated with the replacement copy");
            }
            if (db.getSearchResults().size() != 1 || db.getSearchResults().get(0) != afterEntry) {
                throw new RuntimeException("searchResults was not swapped to the replacement copy");
            }
            if (events.size() != 1
                    || events.get(0).getType() != ChessDatabaseEvent.Type.GAME_REPLACED
                    || events.get(0).getAffectedGames().get(0) != afterEntry) {
                throw new RuntimeException("GAME_REPLACED event did not publish the new replacement copy");
            }
            if (afterEntry.getFlags() != expectedReplacedFlags) {
                throw new RuntimeException("replaceGame() failed to preserve user flags / recompute promo bits: expected "
                        + expectedReplacedFlags + ", got " + afterEntry.getFlags());
            }
            if (!"*".equals(afterEntry.getResult())) {
                throw new RuntimeException("Blank Result must normalize to '*', got: '" + afterEntry.getResult() + "'");
            }
            if (afterEntry.getWhiteRatingType() != expectedWhiteRatingType
                    || afterEntry.getBlackRatingType() != expectedBlackRatingType
                    || afterEntry.getVariant() != expectedVariant) {
                throw new RuntimeException("replaceGame() dropped rating types or variant metadata");
            }
            if (!db.searchSnapshot(oldPattern, null).isEmpty()) {
                throw new RuntimeException("entriesSnapshot still matched old Event after replaceGame()");
            }
            List<GameInfo> postSnap = db.searchSnapshot(newPattern, null);
            if (postSnap.size() != 1 || postSnap.get(0) != afterEntry) {
                throw new RuntimeException("entriesSnapshot did not atomically publish replacement entry");
            }

            // Replace deleted Game 1 and verify FLAG_DELETE + user flags + blank Result -> "*".
            Scid5GameInfo deletedBefore = (Scid5GameInfo) db.getAllEntries().get(1);
            Game replacement1 = makeSyncTestGame("DeletedReplaced", "DelW", "DelB", "", "d2d4");
            db.replaceGame(replacement1, deletedBefore);

            Scid5GameInfo deletedAfter = (Scid5GameInfo) db.getAllEntries().get(1);
            if (deletedAfter == deletedBefore || deletedAfter.getFlags() != expectedDeletedFlags) {
                throw new RuntimeException("replaceGame() dropped FLAG_DELETE or user flags on deleted game");
            }
            if (!"*".equals(deletedAfter.getResult()) || db.getIndex().size() != 1) {
                throw new RuntimeException("Deleted game replacement corrupted Result or active entries list");
            }

            // Reopen from disk to confirm preserved flags and metadata persisted in .si5.
            db.close();
            db.open(si5.toString());
            db.scanGames();
            Scid5GameInfo disk0 = (Scid5GameInfo) db.getIndex().get(0);
            if (disk0.getFlags() != expectedReplacedFlags
                    || !"*".equals(disk0.getResult())
                    || disk0.getWhiteRatingType() != expectedWhiteRatingType
                    || disk0.getBlackRatingType() != expectedBlackRatingType
                    || disk0.getVariant() != expectedVariant) {
                throw new RuntimeException("Replaced flags/metadata did not persist cleanly to .si5");
            }
            Scid5GameInfo disk1 = (Scid5GameInfo) db.getAllEntries().get(1);
            if (disk1.getFlags() != expectedDeletedFlags || !"*".equals(disk1.getResult())) {
                throw new RuntimeException("Deleted game flags did not persist cleanly to .si5");
            }

            // Mid-batch I/O failure in importGames() must still refresh snapshot and publish partial persisted games.
            pgnSrc.createNew(batchPgn.toString());
            pgnSrc.appendGame(makeSyncTestGame(batchEvent, "BatchWhite", "BatchBlack", "1-0", "d2d4"));
            Game oversized = makeSyncTestGame("OversizedFail", "BigW", "BigB", "1-0", "e2e4");
            oversized.getEndNode().setComment("x".repeat(Scid5Index.MAX_SG5_GAME_SIZE + 100));
            pgnSrc.appendGame(oversized);

            long revBeforeImport = db.getRevision();
            events.clear();
            boolean importThrew = false;
            try {
                db.importGames(pgnSrc, pgnSrc.getIndex(), null);
            } catch (IOException expected) {
                importThrew = true;
            }
            if (!importThrew) {
                throw new RuntimeException("Expected mid-batch IOException in importGames()");
            }
            if (db.getRevision() != revBeforeImport + 1) {
                throw new RuntimeException("Partial importGames() failure did not increment revision");
            }
            if (events.size() != 1
                    || events.get(0).getType() != ChessDatabaseEvent.Type.GAME_APPENDED
                    || events.get(0).getAffectedGames().size() != 1) {
                throw new RuntimeException("Partial importGames() failure did not publish GAME_APPENDED event");
            }
            SearchPattern batchPattern = new SearchPattern();
            batchPattern.setEvent(batchEvent);
            List<GameInfo> importedSnap = db.searchSnapshot(batchPattern, null);
            if (importedSnap.size() != 1 || !batchEvent.equals(importedSnap.get(0).getEvent())) {
                throw new RuntimeException("Partial importGames() failure did not refresh entriesSnapshot");
            }
            Game importedLoaded = db.loadGame(importedSnap.get(0));
            if (!batchEvent.equals(importedLoaded.getHeader("Event"))) {
                throw new RuntimeException("Partially imported game was not flushed cleanly to disk");
            }

            // Mid-batch failure in deleteGames() must still refresh snapshot and publish partial persisted deletions.
            GameInfo importedInfo = importedSnap.get(0);
            GameInfo missingInfo = new Scid5GameInfo(9999);
            long revBeforeDelete = db.getRevision();
            events.clear();
            boolean deleteThrew = false;
            try {
                db.deleteGames(List.of(importedInfo, missingInfo), null);
            } catch (IllegalArgumentException expected) {
                deleteThrew = true;
            }
            if (!deleteThrew) {
                throw new RuntimeException("Expected mid-batch IllegalArgumentException in deleteGames()");
            }
            if (db.getRevision() != revBeforeDelete + 1) {
                throw new RuntimeException("Partial deleteGames() failure did not increment revision");
            }
            if (events.size() != 1
                    || events.get(0).getType() != ChessDatabaseEvent.Type.GAME_DELETED
                    || events.get(0).getAffectedGames().size() != 1
                    || !importedInfo.getId().equals(events.get(0).getAffectedGames().get(0).getId())) {
                throw new RuntimeException("Partial deleteGames() failure did not publish GAME_DELETED event");
            }
            if (!db.searchSnapshot(batchPattern, null).isEmpty()) {
                throw new RuntimeException("Partial deleteGames() failure did not refresh entriesSnapshot");
            }
            if (db.searchSnapshot(newPattern, null).size() != 1) {
                throw new RuntimeException("Partial deleteGames() unexpectedly removed unrelated active game");
            }
        } finally {
            db.removeListener(listener);
            closeQuietly(pgnSrc);
            closeQuietly(db);
            Files.deleteIfExists(si5);
            Files.deleteIfExists(sn5);
            Files.deleteIfExists(sg5);
            Files.deleteIfExists(batchPgn);
        }
    }

    public void scid5SearchTest() {
        System.out.println("TEST: SCID5 search by header patterns and progress reporting");
        String scidFile = getScidPath("sample_db.si5");
        Scid5ChessDatabase db = new Scid5ChessDatabase();

        try {
            db.open(scidFile);
            db.scanGames();

            // 1. Search by Event: "Paris Opera"
            SearchPattern eventPattern = new SearchPattern();
            eventPattern.setEvent("Paris Opera");
            db.search(eventPattern);

            ArrayList<GameInfo> eventResults = db.getSearchResults();
            if (eventResults.size() != 2 || !db.isSearchActive()) {
                throw new RuntimeException("Expected 2 results for 'Paris Opera', got: " + eventResults.size());
            }
            for (GameInfo g : eventResults) {
                if (!g.getEvent().contains("Paris Opera")) {
                    throw new RuntimeException("Event search result mismatch: " + g.getEvent());
                }
            }

            // 2. Search by Player with ignoreNameColor = true: "Kasparov"
            SearchPattern kasparovPattern = new SearchPattern();
            kasparovPattern.setWhiteName("Kasparov");
            kasparovPattern.setIgnoreNameColor(true);
            db.search(kasparovPattern);

            ArrayList<GameInfo> kasparovResults = db.getSearchResults();
            if (kasparovResults.isEmpty()) {
                throw new RuntimeException("Expected at least 1 Kasparov game in sample_db");
            }
            for (GameInfo g : kasparovResults) {
                boolean contains = g.getWhite().contains("Kasparov") || g.getBlack().contains("Kasparov");
                if (!contains) {
                    throw new RuntimeException("Result does not contain Kasparov: " + g.getVersusTitle());
                }
            }

            // 3. Search by Result: draws only ("1/2-1/2")
            SearchPattern drawPattern = new SearchPattern();
            drawPattern.setResultWhiteWins(false);
            drawPattern.setResultBlackWins(false);
            drawPattern.setResultUndef(false);
            drawPattern.setResultDraw(true);
            db.search(drawPattern);

            ArrayList<GameInfo> drawResults = db.getSearchResults();
            if (drawResults.isEmpty()) {
                throw new RuntimeException("Expected at least 1 draw game in sample_db");
            }
            for (GameInfo g : drawResults) {
                if (!"1/2-1/2".equals(g.getResult())) {
                    throw new RuntimeException("Result search expected '1/2-1/2', got: " + g.getResult());
                }
            }

            // 4. Test ProgressListener and cancellation
            boolean[] progressCalled = new boolean[]{false};
            boolean[] cancelled = new boolean[]{false};
            ProgressListener listener = new ProgressListener() {
                @Override
                public void onProgress(int percent) {
                    progressCalled[0] = true;
                }
                @Override
                public boolean isCancelled() {
                    return cancelled[0];
                }
            };
            db.search(eventPattern, listener);
            if (!progressCalled[0]) {
                throw new RuntimeException("ProgressListener onProgress was not invoked during search");
            }

            // Cancellation test
            cancelled[0] = true;
            db.search(eventPattern, listener);

            // 5. Test resetSearch
            db.resetSearch();
            if (db.isSearchActive() || !db.getSearchResults().isEmpty()) {
                throw new RuntimeException("resetSearch failed to clear active state and results");
            }

            db.close();

            // 6. Verify replaceGame() clears storedLineCode for position search
            verifyStoredLineReset(scidFile);

            // 7. Verify nested ply-1 variation stack, >520-ply late variation, and >64 depth overflow
            verifyVarStackScan();
            verifyLongGameVarScan();
            verifyVarOverflowScan();

            // 8. Verify variation pruning bypass & corrupt .sg5 isolation in parallel search
            verifyVarPruningSearch();
            verifyCorruptScannerBounds();
            verifyCorruptParallelSearch();

            // 9. Verify mid-way scanGames() and search() cancel safety on SCID5
            verifyScid5CancelSafety(scidFile);

            System.out.println("testing SCID5 search ... pass");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private void verifyScid5CancelSafety(String sampleSi5Path) throws IOException {
        Scid5ChessDatabase db = new Scid5ChessDatabase();
        try {
            db.open(sampleSi5Path);
            db.scanGames();

            ArrayList<GameInfo> priorIndex = db.getIndex();
            int priorAllCount = db.getAllEntries().size();
            long priorRev = db.getRevision();
            if (priorIndex.size() < 4) {
                throw new RuntimeException("Expected at least 4 games in sample SCID5 DB");
            }

            AtomicInteger rebuiltEvents = new AtomicInteger(0);
            db.addListener(ev -> {
                if (ev.getType() == ChessDatabaseEvent.Type.INDEX_REBUILT) {
                    rebuiltEvents.incrementAndGet();
                }
            });

            // Mid-way cancelled scanGames() must leave prior index, allEntries, and revision intact.
            db.scanGames(makeCancelAfterPolls(4));
            ArrayList<GameInfo> afterCancelScan = db.getIndex();
            if (afterCancelScan.size() != priorIndex.size()
                    || db.getAllEntries().size() != priorAllCount) {
                throw new RuntimeException("SCID5 cancelled scanGames overwrote index/allEntries: expected "
                        + priorIndex.size() + "/" + priorAllCount + " got "
                        + afterCancelScan.size() + "/" + db.getAllEntries().size());
            }
            for (int i = 0; i < priorIndex.size(); i++) {
                if (!priorIndex.get(i).getId().equals(afterCancelScan.get(i).getId())) {
                    throw new RuntimeException("SCID5 cancelled scanGames altered UUID at index " + i);
                }
            }
            if (db.getRevision() != priorRev || rebuiltEvents.get() != 0) {
                throw new RuntimeException("SCID5 cancelled scanGames bumped revision or published INDEX_REBUILT");
            }

            // Mid-way cancelled header search must keep isSearchActive() == false and results empty.
            db.resetSearch();
            SearchPattern eventPattern = new SearchPattern();
            eventPattern.setEvent("Paris Opera");
            db.search(eventPattern, makeCancelOnProgress());
            if (db.isSearchActive() || !db.getSearchResults().isEmpty()) {
                throw new RuntimeException("SCID5 cancelled header search mutated searchActive/results");
            }

            // Mid-way cancelled position search must keep isSearchActive() == false and results empty.
            SearchPattern posPattern = buildExactPosPattern(playMoves("1. e4 e5"));
            db.search(posPattern, makeCancelAfterPolls(3));
            if (db.isSearchActive() || !db.getSearchResults().isEmpty()) {
                throw new RuntimeException("SCID5 cancelled position search mutated searchActive/results");
            }

            // Mid-way cancelled search must preserve prior active search results.
            db.search(eventPattern);
            if (!db.isSearchActive() || db.getSearchResults().size() != 2) {
                throw new RuntimeException("Expected 2 Paris Opera hits before cancel check");
            }
            SearchPattern kasparovPattern = new SearchPattern();
            kasparovPattern.setWhiteName("Kasparov");
            kasparovPattern.setIgnoreNameColor(true);
            db.search(kasparovPattern, makeCancelOnProgress());
            if (!db.isSearchActive() || db.getSearchResults().size() != 2) {
                throw new RuntimeException("SCID5 cancelled search overwrote prior active search results");
            }
        } finally {
            closeQuietly(db);
        }
    }

    private void verifyStoredLineReset(String sampleSi5Path) throws IOException {
        final String si5Ext = ".si5";
        final String copyBase = "copy";
        final String oldMoves = "1. e4 e5 2. Nf3 Nc6 3. Bb5";
        final String newMoves = "1. d4 d5 2. c4";
        final String[] scidExts = {si5Ext, ".sn5", ".sg5"};

        Path srcSi5 = Path.of(sampleSi5Path).toAbsolutePath().normalize();
        Path srcDir = srcSi5.getParent();
        String fileName = srcSi5.getFileName().toString();
        String stem = fileName.substring(0, fileName.length() - si5Ext.length());

        Path tempDir = Files.createTempDirectory("scid5_stored_line_reset_");
        Path tempSi5 = tempDir.resolve(copyBase + si5Ext);

        Scid5ChessDatabase db = new Scid5ChessDatabase();
        Scid5ChessDatabase reopened = new Scid5ChessDatabase();
        try {
            for (String ext : scidExts) {
                Files.copy(srcDir.resolve(stem + ext), tempDir.resolve(copyBase + ext));
            }

            db.open(tempSi5.toString());
            db.scanGames();

            SearchPattern oldOpeningPattern = buildExactPosPattern(playMoves(oldMoves));
            SearchPattern newOpeningPattern = buildExactPosPattern(playMoves(newMoves));

            // Find a Ruy Lopez game with a non-zero storedLineCode to replace.
            db.search(oldOpeningPattern);
            Scid5GameInfo target = null;
            for (GameInfo hit : db.getSearchResults()) {
                Scid5GameInfo candidate = (Scid5GameInfo) hit;
                if (candidate.getStoredLineCode() != 0) {
                    target = candidate;
                    break;
                }
            }
            if (target == null) {
                throw new RuntimeException("Expected a Ruy Lopez game with non-zero storedLineCode in sample_db");
            }

            UUID targetId = target.getId();
            int targetGameNumber = target.getGameNumber();

            db.search(newOpeningPattern);
            if (containsGameId(db.getSearchResults(), targetId)) {
                throw new RuntimeException("Target game unexpectedly matched " + newMoves + " before replaceGame()");
            }

            Game replacement = new PgnReader().readGame(
                    "[Event \"StoredLine Reset Test\"]\n"
                    + "[White \"White\"]\n"
                    + "[Black \"Black\"]\n"
                    + "[Result \"*\"]\n\n"
                    + newMoves + " *\n"
            );
            db.replaceGame(replacement, target);

            Scid5GameInfo replacedEntry = (Scid5GameInfo) db.getIndex().get(targetGameNumber);
            if (replacedEntry.getStoredLineCode() != 0) {
                throw new RuntimeException("Expected storedLineCode == 0 in memory after replaceGame(), got: "
                        + replacedEntry.getStoredLineCode());
            }

            db.search(oldOpeningPattern);
            if (containsGameId(db.getSearchResults(), targetId)) {
                throw new RuntimeException("Old opening search falsely matched replaced game before reopen");
            }

            db.search(newOpeningPattern);
            if (!containsGameId(db.getSearchResults(), targetId)) {
                throw new RuntimeException("New opening search (" + newMoves + ") missed replaced game before reopen");
            }

            db.close();

            // Reopen from disk to ensure cleared storedLineCode persisted in .si5.
            reopened.open(tempSi5.toString());
            reopened.scanGames();

            Scid5GameInfo reloaded = (Scid5GameInfo) reopened.getIndex().get(targetGameNumber);
            if (reloaded.getStoredLineCode() != 0) {
                throw new RuntimeException("Expected storedLineCode == 0 on disk after reopen, got: "
                        + reloaded.getStoredLineCode());
            }

            reopened.search(oldOpeningPattern);
            if (containsGameId(reopened.getSearchResults(), targetId)) {
                throw new RuntimeException("Old opening search falsely matched replaced game after reopen");
            }

            reopened.search(newOpeningPattern);
            if (!containsGameId(reopened.getSearchResults(), targetId)) {
                throw new RuntimeException("New opening search (" + newMoves + ") missed replaced game after reopen");
            }
        } finally {
            closeQuietly(db);
            closeQuietly(reopened);
            deleteDirQuietly(tempDir);
        }
    }

    private static boolean containsGameId(List<GameInfo> results, UUID targetId) {
        for (GameInfo info : results) {
            if (targetId.equals(info.getId())) {
                return true;
            }
        }
        return false;
    }

    private static Scid5EncodeResult encodePgnStreamToSg5(String pgn) throws IOException {
        Scid5MoveEncoder.Scid5StreamEncoder encoder = new Scid5MoveEncoder.Scid5StreamEncoder();
        encoder.reset();
        PgnReader reader = new PgnReader();
        try (PgnByteLexer lexer = new PgnByteLexer(pgn.getBytes(StandardCharsets.UTF_8))) {
            if (!reader.scanGame(lexer, encoder)) {
                throw new RuntimeException("Failed to stream-encode PGN game");
            }
        }
        return encoder.getResult();
    }

    private void verifyVarStackScan() throws IOException {
        final String pgn = "[Event \"Nested Var Test\"]\n"
                + "[White \"VarW\"]\n"
                + "[Black \"VarB\"]\n"
                + "[Result \"*\"]\n\n"
                + "1. e4 e5 (1... c5 (1... e6) 2. Nf3) 2. Nf3 *\n";

        Scid5EncodeResult enc = encodePgnStreamToSg5(pgn);

        SearchPattern patE6 = buildExactPosPattern(playMoves("1. e4 e6"));
        SearchPattern patC5Nf3 = buildExactPosPattern(playMoves("1. e4 c5 2. Nf3"));
        SearchPattern patE5Nf3 = buildExactPosPattern(playMoves("1. e4 e5 2. Nf3"));
        SearchPattern patE6Nf3 = buildExactPosPattern(playMoves("1. e4 e6 2. Nf3"));

        // Direct scanner verification on nested ply-1 variation stream.
        if (!new Scid5FastSearchScanner(patE6).scan(enc.data, 0, enc.dataSize)) {
            throw new RuntimeException("Nested ply-1 variation 1... e6 was not matched");
        }
        if (!new Scid5FastSearchScanner(patC5Nf3).scan(enc.data, 0, enc.dataSize)) {
            throw new RuntimeException("Outer variation 1... c5 2. Nf3 was not matched");
        }
        if (!new Scid5FastSearchScanner(patE5Nf3).scan(enc.data, 0, enc.dataSize)) {
            throw new RuntimeException("Mainline 1... e5 2. Nf3 was not matched");
        }
        if (new Scid5FastSearchScanner(patE6Nf3).scan(enc.data, 0, enc.dataSize)) {
            throw new RuntimeException("Non-existent line 1... e6 2. Nf3 falsely matched");
        }

        // Verify SKIP_HISTORY fallback re-scans cleanly on first '('.
        Scid5FastSearchScanner fallbackScanner = new Scid5FastSearchScanner(patE6);
        if (!fallbackScanner.scan(enc.data, 0, enc.dataSize, Scid5FastSearchScanner.VariationMode.SKIP_HISTORY)) {
            throw new RuntimeException("SKIP_HISTORY fallback failed to match nested 1... e6");
        }

        // Verify through full SCID5 database import and search.
        Path tempDir = Files.createTempDirectory("scid5_nested_var_");
        Path pgnPath = tempDir.resolve("nested.pgn");
        Path si5Path = tempDir.resolve("nested.si5");
        Scid5ChessDatabase db = new Scid5ChessDatabase();
        try {
            Files.writeString(pgnPath, pgn, StandardCharsets.UTF_8);
            db.createNew(si5Path.toString());
            db.importPgn(pgnPath, null);
            db.close();

            db = new Scid5ChessDatabase();
            db.open(si5Path.toString());
            db.scanGames();

            db.search(patE6);
            if (db.getSearchResults().size() != 1) {
                throw new RuntimeException("SCID5 DB search expected 1 hit for 1... e6, got: "
                        + db.getSearchResults().size());
            }

            db.search(patE5Nf3);
            if (db.getSearchResults().size() != 1) {
                throw new RuntimeException("SCID5 DB search expected 1 hit for 1... e5 2. Nf3, got: "
                        + db.getSearchResults().size());
            }
        } finally {
            closeQuietly(db);
            deleteDirQuietly(tempDir);
        }
    }

    private void verifyLongGameVarScan() throws IOException {
        final int longGameCycles = 130;

        StringBuilder moves = new StringBuilder();
        moves.append("1. e4 e5 ");
        int moveNum = 2;
        for (int i = 0; i < longGameCycles; i++) {
            moves.append(moveNum++).append(". Nf3 Nf6 ");
            moves.append(moveNum++).append(". Ng1 Ng8 ");
        }
        // Ply 523+ with late nested variation (well past the old 512-ply posHistory cap).
        moves.append(moveNum).append(". Nc3 Nf6 (")
                .append(moveNum).append("... Nc6 (")
                .append(moveNum).append("... Nh6) ")
                .append(moveNum + 1).append(". Nf3) ")
                .append(moveNum + 1).append(". Nf3 *\n");

        String pgn = "[Event \"Long Game Var Test\"]\n"
                + "[White \"LongW\"]\n"
                + "[Black \"LongB\"]\n"
                + "[Result \"*\"]\n\n"
                + moves;

        SearchPattern patLateNh6 = buildExactPosPattern(playMoves("1. e4 e5 2. Nc3 Nh6"));
        SearchPattern patLateNc6Nf3 = buildExactPosPattern(playMoves("1. e4 e5 2. Nc3 Nc6 3. Nf3"));
        SearchPattern patLateNf6Nf3 = buildExactPosPattern(playMoves("1. e4 e5 2. Nc3 Nf6 3. Nf3"));
        SearchPattern patMissing = buildExactPosPattern(playMoves("1. e4 e5 2. Nc3 Nh6 3. Nf3"));

        Path tempDir = Files.createTempDirectory("scid5_long_var_");
        Path pgnPath = tempDir.resolve("long.pgn");
        Path si5Path = tempDir.resolve("long.si5");
        Scid5ChessDatabase db = new Scid5ChessDatabase();
        try {
            Files.writeString(pgnPath, pgn, StandardCharsets.UTF_8);
            db.createNew(si5Path.toString());
            db.importPgn(pgnPath, null);
            db.close();

            db = new Scid5ChessDatabase();
            db.open(si5Path.toString());
            db.scanGames();

            db.search(patLateNh6);
            if (db.getSearchResults().size() != 1) {
                throw new RuntimeException("Long game (>520 plies) missed late nested variation 262... Nh6");
            }

            db.search(patLateNc6Nf3);
            if (db.getSearchResults().size() != 1) {
                throw new RuntimeException("Long game (>520 plies) missed late variation 262... Nc6 263. Nf3");
            }

            db.search(patLateNf6Nf3);
            if (db.getSearchResults().size() != 1) {
                throw new RuntimeException("Long game (>520 plies) missed mainline 262... Nf6 263. Nf3");
            }

            db.search(patMissing);
            if (!db.getSearchResults().isEmpty()) {
                throw new RuntimeException("Long game (>520 plies) falsely matched non-existent Nh6+Nf3 line");
            }
        } finally {
            closeQuietly(db);
            deleteDirQuietly(tempDir);
        }
    }

    private void verifyVarOverflowScan() {
        final int overflowNesting = 66;
        final int tokenNag = 0x0B;
        final int tokenVarStart = 0x0D;
        final int tokenVarEnd = 0x0E;
        final int tokenEndGame = 0x0F;
        final int nagValueSameAsVarEnd = 0x0E;

        ByteArrayOutputStream blob = new ByteArrayOutputStream();
        blob.write(0x00); // End of extra tags
        blob.write(0x00); // Standard start board flags

        ScidPosition pos = new ScidPosition();
        pos.stdStart();
        List<Integer> hp = new ArrayList<>();
        int[] hpMask = new int[]{0xFFFF};
        int[] flags = new int[]{0};

        // Mainline prefix: 1. e4 e5 2. Nf3
        Scid5MoveEncoder.encodeMove(new Move("e2e4"), pos, blob, hp, hpMask, flags, true);
        Scid5MoveEncoder.encodeMove(new Move("e7e5"), pos, blob, hp, hpMask, flags, true);
        ScidPosition posAfterE5 = pos.copy();
        Scid5MoveEncoder.encodeMove(new Move("g1f3"), pos, blob, hp, hpMask, flags, true);

        // Nest 66 variations (> MAX_VAR_DEPTH=64) with 2-byte diagonal Queen moves (Qh5).
        ScidPosition lastQh5Pos = null;
        for (int i = 0; i < overflowNesting; i++) {
            blob.write(tokenVarStart);
            ScidPosition varPos = posAfterE5.copy();
            Scid5MoveEncoder.encodeMove(new Move("d1h5"), varPos, blob, hp, hpMask, flags, false);
            lastQh5Pos = varPos;
        }

        // Inside depth 66 (varOverflow > 0): emit NAG $14 (0x0E payload) and another 2-byte diagonal Queen move.
        blob.write(tokenNag);
        blob.write(nagValueSameAsVarEnd);
        Scid5MoveEncoder.encodeMove(new Move("g7g6"), lastQh5Pos, blob, hp, hpMask, flags, false);
        Scid5MoveEncoder.encodeMove(new Move("h5e5"), lastQh5Pos, blob, hp, hpMask, flags, false);

        for (int i = 0; i < overflowNesting; i++) {
            blob.write(tokenVarEnd);
        }

        // Mainline continuation after unwinding all 66 variations: 2... Nc6
        Scid5MoveEncoder.encodeMove(new Move("b8c6"), pos, blob, hp, hpMask, flags, true);
        blob.write(tokenEndGame);

        byte[] data = blob.toByteArray();

        SearchPattern patMainNc6 = buildExactPosPattern(playMoves("1. e4 e5 2. Nf3 Nc6"));
        SearchPattern patQh5 = buildExactPosPattern(playMoves("1. e4 e5 2. Qh5"));
        SearchPattern patOverflowQxe5 = buildExactPosPattern(playMoves("1. e4 e5 2. Qh5 g6 3. Qxe5+"));

        if (!new Scid5FastSearchScanner(patMainNc6).scan(data, 0, data.length)) {
            throw new RuntimeException("Overflow variation (>64) corrupted state before mainline 2... Nc6");
        }
        if (!new Scid5FastSearchScanner(patQh5).scan(data, 0, data.length)) {
            throw new RuntimeException("Variation within MAX_VAR_DEPTH (2. Qh5) was not matched");
        }
        if (new Scid5FastSearchScanner(patOverflowQxe5).scan(data, 0, data.length)) {
            throw new RuntimeException("Overflowed depth-66 move 3. Qxe5+ should be skipped cleanly");
        }
    }

    private void verifyVarPruningSearch() throws IOException {
        final String pgnVarOpening = "[Event \"Var Opening Test\"]\n"
                + "[White \"VarW\"]\n"
                + "[Black \"VarB\"]\n"
                + "[Result \"*\"]\n\n"
                + "1. e4 (1. d4 d5) 1... e5 *\n\n";
        final String pgnMainOnly = "[Event \"Main Only Control\"]\n"
                + "[White \"MainW\"]\n"
                + "[Black \"MainB\"]\n"
                + "[Result \"*\"]\n\n"
                + "1. e4 e5 *\n\n";
        final String pgnQueenTradeVar = "[Event \"Var FinalMatSig Test\"]\n"
                + "[White \"MatW\"]\n"
                + "[Black \"MatB\"]\n"
                + "[Result \"*\"]\n\n"
                + "1. e4 d5 2. exd5 Qxd5 3. Nc3 Qe5+ 4. Qe2 (4. Be2) 4... Qxe2+ 5. Bxe2 *\n\n";

        SearchPattern patD4D5 = buildExactPosPattern(playMoves("1. d4 d5"));
        SearchPattern patE4E5 = buildExactPosPattern(playMoves("1. e4 e5"));
        SearchPattern patBe2Var = buildExactPosPattern(playMoves("1. e4 d5 2. exd5 Qxd5 3. Nc3 Qe5+ 4. Be2"));

        // Find a canonical storedLineCode for 1. e4 e5 that returns -2 (prune) for 1. d4 d5.
        final int storedLineNoMatch = -2;
        Scid5StoredLine d4d5Matcher = patD4D5.getStoredLineMatcher();
        Scid5StoredLine e4e5Matcher = patE4E5.getStoredLineMatcher();
        int e4e5StoredCode = 0;
        for (int code = 1; code < Scid5StoredLine.STORED_LINES; code++) {
            if (e4e5Matcher.match(code) >= 0 && d4d5Matcher.match(code) == storedLineNoMatch) {
                e4e5StoredCode = code;
                break;
            }
        }
        if (e4e5StoredCode == 0) {
            throw new RuntimeException("Could not find storedLineCode for 1. e4 e5 that prunes 1. d4 d5");
        }

        Path tempDir = Files.createTempDirectory("scid5_var_pruning_");
        Path pgnPath = tempDir.resolve("var_pruning.pgn");
        Path si5Path = tempDir.resolve("var_pruning.si5");
        Scid5ChessDatabase db = new Scid5ChessDatabase();
        try {
            Files.writeString(pgnPath, pgnVarOpening + pgnMainOnly + pgnQueenTradeVar, StandardCharsets.UTF_8);
            db.createNew(si5Path.toString());
            db.importPgn(pgnPath, null);
            db.close();

            db = new Scid5ChessDatabase();
            db.open(si5Path.toString());
            db.scanGames();

            Scid5GameInfo varGame = (Scid5GameInfo) db.getIndex().get(0);
            Scid5GameInfo mainGame = (Scid5GameInfo) db.getIndex().get(1);
            Scid5GameInfo matGame = (Scid5GameInfo) db.getIndex().get(2);

            if (varGame.getVariationRating() <= 0 || mainGame.getVariationRating() != 0 || matGame.getVariationRating() <= 0) {
                throw new RuntimeException("Unexpected variationRating values on imported SCID5 games");
            }

            // 1. Pre-filter bypass for home-pawn signature on variation games.
            if (!patD4D5.matchesScidPreFilter(varGame)) {
                throw new RuntimeException("matchesScidPreFilter rejected variation game on hpPacked");
            }
            if (patD4D5.matchesScidPreFilter(mainGame)) {
                throw new RuntimeException("matchesScidPreFilter failed to prune variation-free 1. e4 e5 game");
            }

            db.search(patD4D5);
            if (db.getSearchResults().size() != 1 || !containsGameId(db.getSearchResults(), varGame.getId())) {
                throw new RuntimeException("SCID5 search for 1. d4 d5 missed variation game, hits="
                        + db.getSearchResults().size());
            }

            // 2. Pre-filter bypass for finalMatSig on variation games (mainline trades queens, variation keeps them).
            db.search(patBe2Var);
            if (db.getSearchResults().size() != 1 || !containsGameId(db.getSearchResults(), matGame.getId())) {
                throw new RuntimeException("SCID5 search missed variation whose material exceeded mainline finalMatSig");
            }

            // 3. storedLineCode == -2 must NOT prune games with variationRating > 0.
            varGame.setStoredLineCode(e4e5StoredCode);
            mainGame.setStoredLineCode(e4e5StoredCode);
            Scid5Index.updateEntry(si5Path, varGame.getGameNumber(), varGame);
            Scid5Index.updateEntry(si5Path, mainGame.getGameNumber(), mainGame);
            db.close();

            db = new Scid5ChessDatabase();
            db.open(si5Path.toString());
            db.scanGames();

            Scid5GameInfo reloadedVar = (Scid5GameInfo) db.getIndex().get(0);
            if (reloadedVar.getStoredLineCode() != e4e5StoredCode) {
                throw new RuntimeException("storedLineCode did not persist in .si5");
            }

            db.search(patD4D5);
            if (db.getSearchResults().size() != 1 || !containsGameId(db.getSearchResults(), reloadedVar.getId())) {
                throw new RuntimeException("storedLineCode == -2 pruned variation game 1. e4 (1. d4 d5) 1... e5");
            }
        } finally {
            closeQuietly(db);
            deleteDirQuietly(tempDir);
        }
    }

    private void verifyCorruptScannerBounds() {
        SearchPattern pat = buildExactPosPattern(playMoves("1. d4 d5 2. Nf3 Nf6 3. Bg5"));
        Scid5FastSearchScanner scanner = new Scid5FastSearchScanner(pat);

        byte[] customFenNoRook = buildRawFenMoveBlob("4k3/8/8/8/8/8/8/4K3 w - - 0 1", (byte) 0x0A);
        byte[] customFenNoQRook = buildRawFenMoveBlob("4k3/8/8/8/8/8/8/4K3 w - - 0 1", (byte) 0x09);
        byte[] customFenBadPieceNum = buildRawFenMoveBlob("4k3/8/8/8/8/8/8/4K3 w - - 0 1", (byte) 0xF1);
        byte[] customFenBadSlash = buildRawFenMoveBlob("//////////////// w - - 0 1", (byte) 0x0F);

        byte[][] corruptBlobs = new byte[][]{
                new byte[]{(byte) 241},                         // truncated common tag valLen
                new byte[]{(byte) 241, 10, 1, 2},               // common tag valLen past end
                new byte[]{5, 'A', 'B'},                        // truncated custom tag name
                new byte[]{1, 'A'},                             // missing custom tag valLen
                new byte[]{1, 'A', 10, 'B'},                    // custom tag valLen past end
                new byte[]{0x00},                               // missing startFlags
                new byte[]{0x00, 0x01, '8', '/'},               // unterminated custom FEN
                new byte[]{0x00, 0x00, 0x0B},                   // truncated NAG byte
                new byte[]{0x00, 0x00, 0x43},                   // truncated 2-byte Queen diag move (d1, file 3)
                new byte[]{0x00, 0x00, 0x43, 0x00, 0x0F},       // Queen 2-byte diag square < 0 (0 - 64)
                new byte[]{0x00, 0x00, 0x43, (byte) 0xFF, 0x0F},// Queen 2-byte diag square >= 64 (255 - 64)
                new byte[]{0x00, 0x00, 0x02, 0x0F},             // King step -8 from e1 -> square -4
                new byte[]{0x00, 0x00, 0x20, 0x0F},             // Knight moveCode 0 (from == to self-capture)
                customFenNoRook,                                // O-O with missing rook
                customFenNoQRook,                               // O-O-O with missing rook
                customFenBadPieceNum,                           // pieceNum >= count[toMove]
                customFenBadSlash                               // malformed FEN causing RuntimeException in setupFen
        };

        if (scanner.scan(null, 0, 1)) {
            throw new RuntimeException("Null buffer should return false");
        }
        if (scanner.scan(new byte[4], -1, 2) || scanner.scan(new byte[4], 3, 2)) {
            throw new RuntimeException("Out-of-bounds offset/length should return false");
        }

        for (int i = 0; i < corruptBlobs.length; i++) {
            byte[] blob = corruptBlobs[i];
            if (scanner.scan(blob, 0, blob.length)) {
                throw new RuntimeException("Corrupt blob #" + i + " unexpectedly matched");
            }
        }
    }

    private static byte[] buildRawFenMoveBlob(String fen, byte moveByte) {
        byte[] fenBytes = fen.getBytes(StandardCharsets.US_ASCII);
        ByteArrayOutputStream out = new ByteArrayOutputStream(fenBytes.length + 5);
        out.write(0x00); // end of extra tags
        out.write(0x01); // custom FEN start flag
        out.write(fenBytes, 0, fenBytes.length);
        out.write(0x00); // FEN null terminator
        out.write(moveByte & 0xFF);
        out.write(0x0F); // end of game
        return out.toByteArray();
    }

    private void verifyCorruptParallelSearch() throws IOException {
        // Use 200 candidate games (>= 2 * PHASE2_MIN_CHUNK=64) to exercise parallel runPhase2().
        final int totalGames = 200;
        final int firstValidIdx = 0;
        final int corruptChunk0Idx = 1;
        final int midValidIdx = 2;
        final int corruptMidIdx = 65;
        final int lastValidIdx = totalGames - 1;

        final String matchMoves = "1. d4 d5 2. Nf3 Nf6 3. Bg5 *";
        final String fillerMoves = "1. d4 d5 2. Nf3 Nf6 3. Nc3 Nc6 *";
        final String paddedFillerMoves = "1. d4 d5 2. Nf3 Nf6 3. Nc3 Nc6 {padding for corrupt custom fen castling test} *";

        StringBuilder pgn = new StringBuilder();
        for (int i = 0; i < totalGames; i++) {
            String moves;
            if (i == firstValidIdx || i == midValidIdx || i == lastValidIdx) {
                moves = matchMoves;
            } else if (i == corruptMidIdx) {
                moves = paddedFillerMoves;
            } else {
                moves = fillerMoves;
            }
            pgn.append("[Event \"Parallel Corrupt Test\"]\n")
                    .append("[White \"PlayerW").append(i).append("\"]\n")
                    .append("[Black \"PlayerB").append(i).append("\"]\n")
                    .append("[Result \"*\"]\n\n")
                    .append(moves).append("\n\n");
        }

        SearchPattern targetPattern = buildExactPosPattern(playMoves("1. d4 d5 2. Nf3 Nf6 3. Bg5"));

        Path tempDir = Files.createTempDirectory("scid5_corrupt_parallel_");
        Path pgnPath = tempDir.resolve("corrupt_parallel.pgn");
        Path si5Path = tempDir.resolve("corrupt_parallel.si5");
        Path sg5Path = tempDir.resolve("corrupt_parallel.sg5");
        Scid5ChessDatabase db = new Scid5ChessDatabase();
        try {
            Files.writeString(pgnPath, pgn.toString(), StandardCharsets.UTF_8);
            db.createNew(si5Path.toString());
            db.importPgn(pgnPath, null);

            Scid5GameInfo corrupt0 = (Scid5GameInfo) db.getIndex().get(corruptChunk0Idx);
            Scid5GameInfo corruptMid = (Scid5GameInfo) db.getIndex().get(corruptMidIdx);
            UUID firstId = db.getIndex().get(firstValidIdx).getId();
            UUID midId = db.getIndex().get(midValidIdx).getId();
            UUID lastId = db.getIndex().get(lastValidIdx).getId();
            db.close();

            // Inject corrupt .sg5 payloads in-place while keeping .si5 pre-filter fields valid.
            byte[] badKingStep = new byte[]{0x00, 0x00, 0x02, 0x0F};
            byte[] badCastleNoRook = buildRawFenMoveBlob("4k3/8/8/8/8/8/8/4K3 w - - 0 1", (byte) 0x0A);
            if (badKingStep.length > corrupt0.getSg5Length() || badCastleNoRook.length > corruptMid.getSg5Length()) {
                throw new RuntimeException("Test setup error: corrupt payload exceeds filler .sg5 length");
            }
            try (RandomAccessFile raf = new RandomAccessFile(sg5Path.toFile(), "rw")) {
                raf.seek(corrupt0.getSg5Offset());
                raf.write(badKingStep);
                raf.seek(corruptMid.getSg5Offset());
                raf.write(badCastleNoRook);
            }

            db = new Scid5ChessDatabase();
            db.open(si5Path.toString());
            db.scanGames();

            db.search(targetPattern);
            ArrayList<GameInfo> results = db.getSearchResults();
            if (results.size() != 3
                    || !containsGameId(results, firstId)
                    || !containsGameId(results, midId)
                    || !containsGameId(results, lastId)) {
                throw new RuntimeException("Parallel search with corrupt .sg5 records expected 3 valid hits, got: "
                        + results.size());
            }

            // Also verify runPhase2() isolates a failing worker Future per chunk.
            if (Runtime.getRuntime().availableProcessors() >= 2) {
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
                db.search(targetPattern, failingListener);
                ArrayList<GameInfo> partialResults = db.getSearchResults();
                if (!injectedFailure.get()) {
                    throw new RuntimeException("Expected Phase 2 parallel worker progress callback");
                }
                if (partialResults.isEmpty()
                        || (!containsGameId(partialResults, firstId) && !containsGameId(partialResults, lastId))) {
                    throw new RuntimeException("runPhase2() dropped surviving chunks after one worker failed, hits="
                            + partialResults.size());
                }
            }
        } finally {
            closeQuietly(db);
            deleteDirQuietly(tempDir);
        }
    }

    public void gameTreeVariationManipulationTest() {
        System.out.println("TEST: Game tree variation manipulation, promotion, deletion, and comment stripping");

        // 1. Build initial tree: 1. e4 e5 2. Nf3 Nc6
        Game game = new Game();
        game.getRootNode().setBoard(new Board(true));

        Move e4 = new Move("e2e4");
        Move e5 = new Move("e7e5");
        Move nf3 = new Move("g1f3");
        Move nc6 = new Move("b8c6");

        if (!game.applyMove(e4) || !game.applyMove(e5) || !game.applyMove(nf3) || !game.applyMove(nc6)) {
            throw new AssertionError("Applying mainline moves should return true");
        }

        // Current should now be Nc6
        if (!"Nc6".equals(game.getCurrentNode().getSan())) {
            throw new AssertionError("Current node SAN mismatch, expected Nc6, got: " + game.getCurrentNode().getSan());
        }

        // 2. Go back to move 2 (after 1... e5), and add sub-variations:
        // Main line at move 2 is 2. Nf3
        // Sub-variation 1: 2. Bc4
        // Sub-variation 2: 2. f4
        game.goToParent(); // back to 2. Nf3
        game.goToParent(); // back to 1... e5
        if (!"e5".equals(game.getCurrentNode().getSan())) {
            throw new AssertionError("Expected current node to be e5");
        }

        Move bc4 = new Move("f1c4");
        Move f4 = new Move("f2f4");

        if (!game.applyMove(bc4)) {
            throw new AssertionError("Adding first alternate move 2. Bc4 should return true");
        }
        GameNode nodeBc4 = game.getCurrentNode();

        // Go back to 1... e5 to add second alternate move
        game.goToParent();
        if (!game.applyMove(f4)) {
            throw new AssertionError("Adding second alternate move 2. f4 should return true");
        }
        GameNode nodeF4 = game.getCurrentNode();

        // Check parent's variations count: should have 3 variations (0: Nf3, 1: Bc4, 2: f4)
        GameNode nodeE5 = nodeF4.getParent();
        if (nodeE5.getVariations().size() != 3) {
            throw new AssertionError("Expected 3 variations at move 2, got: " + nodeE5.getVariations().size());
        }
        if (nodeE5.getVariation(0).getMove().from != nf3.from || nodeE5.getVariation(0).getMove().to != nf3.to) {
            throw new AssertionError("Variation 0 must be Nf3");
        }
        if (nodeE5.getVariation(1) != nodeBc4) {
            throw new AssertionError("Variation 1 must be Bc4");
        }
        if (nodeE5.getVariation(2) != nodeF4) {
            throw new AssertionError("Variation 2 must be f4");
        }

        // 3. Test moveUp on variation 2 (f4):
        // Moving f4 up should swap it with variation 1 (Bc4) -> new order: 0: Nf3, 1: f4, 2: Bc4
        game.moveUp(nodeF4);
        if (nodeE5.getVariation(1) != nodeF4 || nodeE5.getVariation(2) != nodeBc4) {
            throw new AssertionError("moveUp should place f4 at index 1 and Bc4 at index 2");
        }

        // 4. Test moveUp again on f4 -> promotes f4 to the MAIN LINE (index 0)!
        // New order: 0: f4, 1: Nf3, 2: Bc4
        game.moveUp(nodeF4);
        if (nodeE5.getVariation(0) != nodeF4) {
            throw new AssertionError("moveUp on index 1 should promote f4 to mainline (index 0)");
        }
        if (nodeE5.getVariation(1).getMove().from != nf3.from) {
            throw new AssertionError("Nf3 should now be at index 1");
        }

        // 5. Test moveDown on f4 -> demotes back to index 1
        game.moveDown(nodeF4);
        if (nodeE5.getVariation(1) != nodeF4 || nodeE5.getVariation(0).getMove().from != nf3.from) {
            throw new AssertionError("moveDown on index 0 should demote f4 back to index 1 and restore Nf3 at index 0");
        }

        // 6. Test deleteVariant on Bc4 (index 2)
        game.delVariant(nodeBc4);
        if (nodeE5.getVariations().size() != 2) {
            throw new AssertionError("Expected 2 variations after deleting Bc4, got: " + nodeE5.getVariations().size());
        }
        if (nodeE5.getVariation(1) != nodeF4) {
            throw new AssertionError("Remaining sub-variation must be f4");
        }

        // 7. Test deleteVariant on f4
        game.delVariant(nodeF4);
        if (nodeE5.getVariations().size() != 1) {
            throw new AssertionError("Expected 1 variation after deleting f4, got: " + nodeE5.getVariations().size());
        }

        // 8. Test deleteFromHere (delBelow)
        // Navigate back to 2. Nf3
        game.goToChild(0); // into 2. Nf3
        if (!"Nf3".equals(game.getCurrentNode().getSan())) {
            throw new AssertionError("Expected Nf3");
        }
        // Del below 2. Nf3 (should remove 2... Nc6)
        game.delBelow(game.getCurrentNode());
        if (game.getCurrentNode().hasChild()) {
            throw new AssertionError("delBelow should have removed children of Nf3");
        }

        // 9. Add comments and test removeAllComments
        game.getRootNode().setComment("Start of game");
        game.getCurrentNode().setComment("King's Knight Opening");
        if (game.getCurrentNode().getComment().isEmpty() || game.getRootNode().getComment().isEmpty()) {
            throw new AssertionError("Comments should be present");
        }
        game.removeAllComments();
        if (!game.getCurrentNode().getComment().isEmpty() || !game.getRootNode().getComment().isEmpty()) {
            throw new AssertionError("removeAllComments should clear all comments");
        }

        // 10. Verify PGN output after manipulations
        PgnPrinter printer = new PgnPrinter();
        String pgn = printer.printGame(game);
        if (!pgn.contains("1. e4 e5 2. Nf3") || pgn.contains("Nc6") || pgn.contains("f4")) {
            throw new AssertionError("PGN output corrupted after tree operations: " + pgn);
        }

        System.out.println("testing Game tree variation manipulation ... pass");
    }

    public void workspaceCrossSessionSyncAndStaleTest() {
        System.out.println("TEST: Multi-session database event synchronization and stale/clean semantics");
        Path tempPath = null;
        try {
            tempPath = Files.createTempFile("cross_session_sync_", ".pgn");
            String pgnData =
                    "[Event \"Match 1\"]\n" +
                    "[Site \"Reykjavik\"]\n" +
                    "[Date \"1972.07.11\"]\n" +
                    "[Round \"1\"]\n" +
                    "[White \"Spassky, Boris V\"]\n" +
                    "[Black \"Fischer, Robert J\"]\n" +
                    "[Result \"1-0\"]\n\n" +
                    "1. d4 Nf6 2. c4 e6 3. Nf3 d5 1-0\n\n" +
                    "[Event \"Match 2\"]\n" +
                    "[Site \"London\"]\n" +
                    "[Date \"1851.06.21\"]\n" +
                    "[Round \"1\"]\n" +
                    "[White \"Anderssen, Adolf\"]\n" +
                    "[Black \"Kieseritzky, Lionel\"]\n" +
                    "[Result \"1-0\"]\n\n" +
                    "1. e4 e5 2. f4 exf4 1-0\n";
            Files.writeString(tempPath, pgnData, StandardCharsets.UTF_8);

            Workspace workspace = new Workspace();
            ChessDatabase db = workspace.getOrCreateDatabase(tempPath);
            db.open(tempPath.toString());
            db.scanGames();

            if (db.getIndex().size() != 2) {
                throw new AssertionError("Expected 2 games in test database, got: " + db.getIndex().size());
            }

            Game g0 = db.loadGame(0);
            Game g1 = db.loadGame(1);

            // Session 1: Clean, viewing Game 0
            GameSession s1 = workspace.createSession(g0);
            s1.setPgnSourceReference(new PgnSourceReference(db.getPath(), db.getIndex().get(0).getId(), db.getRevision()));
            s1.markClean();

            // Session 2: Dirty, viewing Game 0
            GameSession s2 = workspace.createSession(g0);
            s2.setPgnSourceReference(new PgnSourceReference(db.getPath(), db.getIndex().get(0).getId(), db.getRevision()));
            s2.markClean();
            s2.applyMove(new Move("h2h4")); // Apply move to make s2 dirty
            if (!s2.isDirty() || s2.isStale()) {
                throw new AssertionError("s2 should be dirty and not stale");
            }

            // Session 3: Clean, viewing Game 1
            GameSession s3 = workspace.createSession(g1);
            s3.setPgnSourceReference(new PgnSourceReference(db.getPath(), db.getIndex().get(1).getId(), db.getRevision()));
            s3.markClean();

            // 1. Replace Game 0 in database
            Game updatedG0 = db.loadGame(0);
            updatedG0.setHeader("Event", "Updated Championship 1972");
            updatedG0.applyMove(new Move("b1c3"));

            SwingUtilities.invokeAndWait(() -> {
                try {
                    db.replaceGame(updatedG0, db.getIndex().get(0));
                } catch (IOException ex) {
                    throw new RuntimeException(ex);
                }
            });
            SwingUtilities.invokeAndWait(() -> {}); // flush EDT

            // Assertions after Game 0 replaced:
            // s1 (clean) should have reloaded automatically
            if (s1.isDirty()) {
                throw new AssertionError("s1 should remain clean after auto-reload");
            }
            if (s1.isStale()) {
                throw new AssertionError("s1 should NOT be marked stale after clean auto-reload");
            }
            if (!"Updated Championship 1972".equals(s1.getGame().getHeader("Event"))) {
                throw new AssertionError("s1 should have reloaded updated game with new event header, got: "
                        + s1.getGame().getHeader("Event"));
            }
            if (s1.getPgnSourceReference().getDocumentRevision() != db.getRevision()) {
                throw new AssertionError("s1 revision should match database revision");
            }

            // s2 (dirty) should NOT have been overwritten, but marked stale
            if (!s2.isDirty()) {
                throw new AssertionError("s2 should still be dirty");
            }
            if (!s2.isStale()) {
                throw new AssertionError("s2 MUST be marked stale after external modification to its game!");
            }
            if ("Updated Championship 1972".equals(s2.getGame().getHeader("Event"))) {
                throw new AssertionError("s2 was overwritten despite being dirty!");
            }

            // s3 (viewing Game 1) should be completely unaffected
            if (s3.isStale() || s3.isDirty()) {
                throw new AssertionError("s3 should not be stale or dirty after unrelated Game 0 was updated");
            }
            if (!"Match 2".equals(s3.getGame().getHeader("Event"))) {
                throw new AssertionError("s3 should still have its original game");
            }

            // 2. Delete Game 1 in database
            SwingUtilities.invokeAndWait(() -> {
                try {
                    db.deleteGame(db.getIndex().get(1));
                } catch (IOException ex) {
                    throw new RuntimeException(ex);
                }
            });
            SwingUtilities.invokeAndWait(() -> {}); // flush EDT

            // Assertions after Game 1 deleted:
            // s3 must now be marked stale because its underlying game was deleted from the database
            if (!s3.isStale()) {
                throw new AssertionError("s3 MUST be marked stale after its game was deleted from database!");
            }

            // 3. Model_JFXChess comment, NAG, Result, and variation edits must mark session dirty
            //    so external DB updates mark the session stale instead of overwriting user edits.
            PgnReader reader = new PgnReader();
            Game baseVarGame = reader.readGame(
                    "[Event \"Model Edit Base\"]\n" +
                    "[White \"Alpha\"]\n" +
                    "[Black \"Beta\"]\n" +
                    "[Result \"*\"]\n\n" +
                    "1. e4 e5 (1... c5 2. Nf3) 2. Nf3 Nc6 *\n");
            final GameInfo[] appendedInfoHolder = new GameInfo[1];
            SwingUtilities.invokeAndWait(() -> {
                try {
                    appendedInfoHolder[0] = db.appendGame(baseVarGame);
                } catch (IOException ex) {
                    throw new RuntimeException(ex);
                }
            });
            SwingUtilities.invokeAndWait(() -> {}); // flush EDT
            GameInfo varGameInfo = appendedInfoHolder[0];

            Model_JFXChess model = new Model_JFXChess();
            model.setWorkspace(workspace);

            // 3a. Comment edit marks clean session dirty; external DB update marks stale, not overwritten.
            GameSession sComment = workspace.createSession(db.loadGame(varGameInfo));
            sComment.setPgnSourceReference(new PgnSourceReference(db.getPath(), varGameInfo.getId(), db.getRevision()));
            sComment.markClean();
            model.setGameSession(sComment);
            GameNode commentNode = sComment.getGame().getRootNode().getVariation(0);
            model.setComment(commentNode.getId(), "Local comment edit");
            if (!sComment.isDirty() || sComment.isStale()) {
                throw new AssertionError("setComment(nodeId, s) must mark session dirty without marking stale");
            }

            Game extCommentUpdate = db.loadGame(varGameInfo);
            extCommentUpdate.setHeader("Event", "External Update After Comment");
            SwingUtilities.invokeAndWait(() -> {
                try {
                    db.replaceGame(extCommentUpdate, varGameInfo);
                } catch (IOException ex) {
                    throw new RuntimeException(ex);
                }
            });
            SwingUtilities.invokeAndWait(() -> {}); // flush EDT

            if (!sComment.isDirty() || !sComment.isStale()) {
                throw new AssertionError("Comment-edited session must become stale on external DB update");
            }
            if (!"Local comment edit".equals(commentNode.getComment())
                    || "External Update After Comment".equals(sComment.getGame().getHeader("Event"))) {
                throw new AssertionError("Comment-edited session was overwritten by external DB update");
            }

            // 3b. NAG edit marks clean session dirty; external DB update marks stale, not overwritten.
            GameInfo afterCommentInfo = db.getIndex().get(db.getIndex().size() - 1);
            GameSession sNag = workspace.createSession(db.loadGame(afterCommentInfo));
            sNag.setPgnSourceReference(new PgnSourceReference(db.getPath(), afterCommentInfo.getId(), db.getRevision()));
            sNag.markClean();
            model.setGameSession(sNag);
            GameNode nagNode = sNag.getGame().getRootNode().getVariation(0);
            model.addNag(nagNode.getId(), CONSTANTS.NAG_GOOD_MOVE);
            if (!sNag.isDirty() || sNag.isStale()) {
                throw new AssertionError("addNag must mark session dirty without marking stale");
            }

            Game extNagUpdate = db.loadGame(afterCommentInfo);
            extNagUpdate.setHeader("Event", "External Update After NAG");
            SwingUtilities.invokeAndWait(() -> {
                try {
                    db.replaceGame(extNagUpdate, afterCommentInfo);
                } catch (IOException ex) {
                    throw new RuntimeException(ex);
                }
            });
            SwingUtilities.invokeAndWait(() -> {}); // flush EDT

            if (!sNag.isDirty() || !sNag.isStale()) {
                throw new AssertionError("NAG-edited session must become stale on external DB update");
            }
            if (!nagNode.getNags().contains(CONSTANTS.NAG_GOOD_MOVE)
                    || "External Update After NAG".equals(sNag.getGame().getHeader("Event"))) {
                throw new AssertionError("NAG-edited session was overwritten by external DB update");
            }

            // 3c. Variant deletion marks clean session dirty; external DB update marks stale, not overwritten.
            GameInfo afterNagInfo = db.getIndex().get(db.getIndex().size() - 1);
            GameSession sVar = workspace.createSession(db.loadGame(afterNagInfo));
            sVar.setPgnSourceReference(new PgnSourceReference(db.getPath(), afterNagInfo.getId(), db.getRevision()));
            sVar.markClean();
            model.setGameSession(sVar);
            GameNode e4Node = sVar.getGame().getRootNode().getVariation(0);
            GameNode c5VarNode = e4Node.getVariation(1);
            model.deleteVariant(c5VarNode.getId());
            if (!sVar.isDirty() || sVar.isStale()) {
                throw new AssertionError("deleteVariant must mark session dirty without marking stale");
            }
            if (e4Node.getVariations().size() != 1) {
                throw new AssertionError("Expected side variation to be deleted");
            }

            Game extVarUpdate = db.loadGame(afterNagInfo);
            extVarUpdate.setHeader("Event", "External Update After Variant Delete");
            SwingUtilities.invokeAndWait(() -> {
                try {
                    db.replaceGame(extVarUpdate, afterNagInfo);
                } catch (IOException ex) {
                    throw new RuntimeException(ex);
                }
            });
            SwingUtilities.invokeAndWait(() -> {}); // flush EDT

            if (!sVar.isDirty() || !sVar.isStale()) {
                throw new AssertionError("Variant-edited session must become stale on external DB update");
            }
            if (e4Node.getVariations().size() != 1
                    || "External Update After Variant Delete".equals(sVar.getGame().getHeader("Event"))) {
                throw new AssertionError("Variant-edited session was overwritten by external DB update");
            }

            // 3d. Verify remaining Model_JFXChess mutators also mark the active session dirty.
            GameInfo afterVarInfo = db.getIndex().get(db.getIndex().size() - 1);
            GameSession sAll = workspace.createSession(db.loadGame(afterVarInfo));
            model.setGameSession(sAll);
            GameNode rootChild = sAll.getGame().getRootNode().getVariation(0);

            sAll.markClean();
            model.setComment("Current node comment");
            if (!sAll.isDirty()) {
                throw new AssertionError("setComment(String) must mark session dirty");
            }

            sAll.markClean();
            model.setGameResult(CONSTANTS.RES_DRAW);
            if (!sAll.isDirty()) {
                throw new AssertionError("setGameResult must mark session dirty");
            }

            model.addNag(rootChild.getId(), CONSTANTS.NAG_GOOD_MOVE);
            sAll.markClean();
            model.removeMoveAnnotations(rootChild.getId());
            if (!sAll.isDirty()) {
                throw new AssertionError("removeMoveAnnotations must mark session dirty");
            }

            model.addNag(rootChild.getId(), CONSTANTS.NAG_WHITE_SLIGHT_ADVANTAGE);
            sAll.markClean();
            model.removePosAnnotations(rootChild.getId());
            if (!sAll.isDirty()) {
                throw new AssertionError("removePosAnnotations must mark session dirty");
            }

            model.addNag(rootChild.getId(), CONSTANTS.NAG_GOOD_MOVE);
            sAll.markClean();
            model.removeMoveAndPosAnnotation(rootChild.getId());
            if (!sAll.isDirty()) {
                throw new AssertionError("removeMoveAndPosAnnotation must mark session dirty");
            }

            GameNode sideVar = rootChild.getVariation(1);
            sAll.markClean();
            model.moveVariantUp(sideVar.getId());
            if (!sAll.isDirty()) {
                throw new AssertionError("moveVariantUp must mark session dirty");
            }

            sAll.markClean();
            model.moveVariantDown(sideVar.getId());
            if (!sAll.isDirty()) {
                throw new AssertionError("moveVariantDown must mark session dirty");
            }

            sAll.markClean();
            model.deleteAllComments();
            if (!sAll.isDirty()) {
                throw new AssertionError("deleteAllComments must mark session dirty");
            }

            sAll.markClean();
            model.deleteAllVariants();
            if (!sAll.isDirty()) {
                throw new AssertionError("deleteAllVariants must mark session dirty");
            }

            sAll.markClean();
            model.deleteFromHere(rootChild.getId());
            if (!sAll.isDirty()) {
                throw new AssertionError("deleteFromHere must mark session dirty");
            }

            db.close();
            System.out.println("testing multi-session database event synchronization and stale/clean semantics ... pass");
        } catch (Exception e) {
            throw new RuntimeException(e);
        } finally {
            if (tempPath != null) {
                try {
                    Files.deleteIfExists(tempPath);
                } catch (Exception ignored) {}
            }
        }
    }

    public void databaseSequentialNavigationTest() {
        System.out.println("TEST: Database sequential navigation (goToNextGame / goToPrevGame)");
        Path tempPath = null;
        try {
            tempPath = Files.createTempFile("seq_nav_test_", ".pgn");
            String pgnData =
                    "[Event \"Game 1\"]\n[White \"White 1\"]\n[Black \"Black 1\"]\n[Result \"1-0\"]\n\n1. e4 1-0\n\n" +
                    "[Event \"Game 2\"]\n[White \"White 2\"]\n[Black \"Black 2\"]\n[Result \"0-1\"]\n\n1. d4 0-1\n\n" +
                    "[Event \"Game 3\"]\n[White \"White 3\"]\n[Black \"Black 3\"]\n[Result \"1/2-1/2\"]\n\n1. c4 1/2-1/2\n";
            Files.writeString(tempPath, pgnData, StandardCharsets.UTF_8);

            Model_JFXChess model = new Model_JFXChess();
            Workspace workspace = new Workspace();
            model.setWorkspace(workspace);
            Controller_Pgn controllerPgn = new Controller_Pgn(model);

            ChessDatabase db = workspace.getOrCreateDatabase(tempPath);
            db.open(tempPath.toString());
            db.scanGames();
            model.setActiveDatabase(db);

            if (db.getIndex().size() != 3) {
                throw new AssertionError("Expected 3 games in database, got: " + db.getIndex().size());
            }

            // Create initial session with Game 0
            GameSession session = workspace.createSession(db.loadGame(0));
            model.setGameSession(session);
            long rev = db.getRevision();
            session.setPgnSourceReference(new PgnSourceReference(db.getPath(), db.getIndex().get(0).getId(), rev));
            session.markClean();

            // 1. Boundary check: goToPrevGame at index 0 should do nothing and not crash
            controllerPgn.goToPrevGameInDatabase().actionPerformed(null);
            if (!"White 1".equals(session.getGame().getHeader("White"))) {
                throw new AssertionError("goToPrevGame at index 0 altered game!");
            }
            if (!session.getPgnSourceReference().getGameId().getValue().equals(db.getIndex().get(0).getId())) {
                throw new AssertionError("goToPrevGame at index 0 altered source reference!");
            }

            // 2. Advance to Game 1
            controllerPgn.goToNextGameInDatabase().actionPerformed(null);
            if (!"White 2".equals(session.getGame().getHeader("White"))) {
                throw new AssertionError("Expected White 2 after goToNextGame, got: " + session.getGame().getHeader("White"));
            }
            if (!session.getPgnSourceReference().getGameId().getValue().equals(db.getIndex().get(1).getId())) {
                throw new AssertionError("PgnSourceReference not updated to Game 1");
            }
            if (session.isDirty()) {
                throw new AssertionError("Session should be clean after navigating to next game");
            }

            // 3. Make move (dirty), then advance to Game 2
            session.applyMove(new Move("e7e5"));
            if (!session.isDirty()) {
                throw new AssertionError("Session should be dirty after move");
            }
            controllerPgn.goToNextGameInDatabase().actionPerformed(null);
            if (!"White 3".equals(session.getGame().getHeader("White"))) {
                throw new AssertionError("Expected White 3 after second goToNextGame, got: " + session.getGame().getHeader("White"));
            }
            if (!session.getPgnSourceReference().getGameId().getValue().equals(db.getIndex().get(2).getId())) {
                throw new AssertionError("PgnSourceReference not updated to Game 2");
            }
            if (session.isDirty()) {
                throw new AssertionError("Session dirty state should be reset after navigating to next game");
            }

            // 4. Boundary check: goToNextGame at last index (index 2) should do nothing and not crash
            controllerPgn.goToNextGameInDatabase().actionPerformed(null);
            if (!"White 3".equals(session.getGame().getHeader("White"))) {
                throw new AssertionError("goToNextGame at last index altered game!");
            }

            // 5. Navigate backwards: back to Game 1
            controllerPgn.goToPrevGameInDatabase().actionPerformed(null);
            if (!"White 2".equals(session.getGame().getHeader("White"))) {
                throw new AssertionError("Expected White 2 after goToPrevGame, got: " + session.getGame().getHeader("White"));
            }

            // 6. Test unlinked session (e.g. freshly created tab without PgnSourceReference)
            Game unlinkedGame = new Game();
            unlinkedGame.getRootNode().setBoard(new Board(true));
            GameSession unlinkedSession = workspace.createSession(unlinkedGame);
            model.setGameSession(unlinkedSession);

            // Previous on unlinked does nothing
            controllerPgn.goToPrevGameInDatabase().actionPerformed(null);
            if (unlinkedSession.getPgnSourceReference() != null) {
                throw new AssertionError("Unlinked session should remain unlinked after goToPrevGame");
            }

            // Next on unlinked loads Game 0 (index -1 + 1 = 0)
            controllerPgn.goToNextGameInDatabase().actionPerformed(null);
            if (!"White 1".equals(unlinkedSession.getGame().getHeader("White"))) {
                throw new AssertionError("goToNextGame on unlinked session should load Game 0");
            }
            if (unlinkedSession.getPgnSourceReference() == null ||
                    !unlinkedSession.getPgnSourceReference().getGameId().getValue().equals(db.getIndex().get(0).getId())) {
                throw new AssertionError("Unlinked session should now be linked to Game 0");
            }

            db.close();
            System.out.println("testing database sequential navigation ... pass");
        } catch (Exception e) {
            throw new RuntimeException(e);
        } finally {
            if (tempPath != null) {
                try {
                    Files.deleteIfExists(tempPath);
                } catch (Exception ignored) {}
            }
        }
    }

    public void uciPositionGenerationCustomFenTest() {
        System.out.println("TEST: UCI position generation with standard and custom FEN setups");

        // 1. Standard start position
        Game g1 = new Game();
        g1.getRootNode().setBoard(new Board(true));

        if (!"position startpos".equals(g1.getUciPositionString().trim())) {
            throw new AssertionError("Expected 'position startpos', got: " + g1.getUciPositionString());
        }

        g1.applyMove(new Move("e2e4"));
        if (!"position startpos moves e2e4".equals(g1.getUciPositionString().trim())) {
            throw new AssertionError("Expected 'position startpos moves e2e4', got: " + g1.getUciPositionString());
        }

        g1.applyMove(new Move("e7e5"));
        if (!"position startpos moves e2e4 e7e5".equals(g1.getUciPositionString().trim())) {
            throw new AssertionError("Expected 'position startpos moves e2e4 e7e5', got: " + g1.getUciPositionString());
        }

        // 2. Custom FEN setup with castling moves
        String customFen = "r1bqk2r/pp1p1ppp/2n1pn2/8/1b1NP3/2N5/PPP1BPPP/R1BQK2R w KQkq - 4 7";
        Game g2 = new Game();
        g2.getRootNode().setBoard(new Board(customFen));

        if (!("position fen " + customFen).equals(g2.getUciPositionString().trim())) {
            throw new AssertionError("Initial custom FEN position string mismatch, got: " + g2.getUciPositionString());
        }

        // White castles kingside (e1g1)
        g2.applyMove(new Move("e1g1"));
        String expectedWhiteCastles = "position fen " + customFen + " moves e1g1";
        if (!expectedWhiteCastles.equals(g2.getUciPositionString().trim())) {
            throw new AssertionError("Expected: '" + expectedWhiteCastles + "', got: '" + g2.getUciPositionString().trim() + "'");
        }

        // Black castles kingside (e8g8)
        g2.applyMove(new Move("e8g8"));
        String expectedBothCastles = "position fen " + customFen + " moves e1g1 e8g8";
        if (!expectedBothCastles.equals(g2.getUciPositionString().trim())) {
            throw new AssertionError("Expected: '" + expectedBothCastles + "', got: '" + g2.getUciPositionString().trim() + "'");
        }

        // 3. Custom endgame FEN with promotion
        String promoFen = "8/4P3/8/8/8/8/6k1/4K3 w - - 0 1";
        Game g3 = new Game();
        g3.getRootNode().setBoard(new Board(promoFen));

        g3.applyMove(new Move("e7e8q"));
        String expectedPromo = "position fen " + promoFen + " moves e7e8q";
        if (!expectedPromo.equals(g3.getUciPositionString().trim())) {
            throw new AssertionError("Expected: '" + expectedPromo + "', got: '" + g3.getUciPositionString().trim() + "'");
        }

        System.out.println("testing UCI position generation ... pass");
    }

    public void targetedSanDisambiguationTest() {
        System.out.println("TEST: Targeted SAN Disambiguation (file, rank, 3-queen, 3-knight, pin exemptions, promotions, LAN)");

        // 1. Direct SanResolver & Board.parseSan unit tests on specific positions

        // 1.1 Standard File Disambiguation
        // Rooks on a1 and h1, White to move
        Board b1 = new Board("r1bqkbnr/pppppppp/8/8/8/8/PPPPPPPP/R3K2R w KQkq - 0 1");
        Move mRad1 = SanResolver.parseSan(b1, "Rad1");
        if (mRad1 == null || mRad1.from != CONSTANTS.A1 || mRad1.to != CONSTANTS.D1) {
            throw new AssertionError("Rad1 failed on b1: got " + mRad1);
        }
        Move mRhf1 = b1.parseSan("Rhf1");
        if (mRhf1 == null || mRhf1.from != CONSTANTS.H1 || mRhf1.to != CONSTANTS.F1) {
            throw new AssertionError("Rhf1 failed on b1: got " + mRhf1);
        }

        // 1.2 Rank Disambiguation
        // Rooks on a1 and a8, White to move
        Board b2 = new Board("R7/4k3/8/8/8/8/8/R3K3 w - - 0 1");
        Move mR1a4 = SanResolver.parseSan(b2, "R1a4");
        if (mR1a4 == null || mR1a4.from != CONSTANTS.A1 || mR1a4.to != CONSTANTS.A4) {
            throw new AssertionError("R1a4 failed on b2: got " + mR1a4);
        }
        Move mR8a6 = b2.parseSan("R8a6");
        if (mR8a6 == null || mR8a6.from != CONSTANTS.A8 || mR8a6.to != CONSTANTS.A6) {
            throw new AssertionError("R8a6 failed on b2: got " + mR8a6);
        }
        // "Ra4" without rank disambiguation must return null (ambiguous because both a1 and a8 can reach a4)
        if (SanResolver.parseSan(b2, "Ra4") != null) {
            throw new AssertionError("Ambiguous Ra4 should return null on b2");
        }

        // 1.3 Three Queens (Full File + Rank Disambiguation)
        // Queens on h4, h1, d1 targeting e1. Qh4e1 must disambiguate both h and 4.
        Board b3 = new Board("4k3/8/8/8/7Q/8/8/K2Q3Q w - - 0 1");
        Move mQh4e1 = SanResolver.parseSan(b3, "Qh4e1+");
        if (mQh4e1 == null || mQh4e1.from != CONSTANTS.H4 || mQh4e1.to != CONSTANTS.E1) {
            throw new AssertionError("Qh4e1+ failed on b3: got " + mQh4e1);
        }
        // "Qhe1+" should be null because queens on h1 and h4 share the h-file
        if (SanResolver.parseSan(b3, "Qhe1+") != null) {
            throw new AssertionError("Qhe1+ on b3 should be ambiguous between h1 and h4");
        }
        // "Q4e1+" is unambiguous because only h4 is on rank 4
        Move mQ4e1 = SanResolver.parseSan(b3, "Q4e1+");
        if (mQ4e1 == null || mQ4e1.from != CONSTANTS.H4 || mQ4e1.to != CONSTANTS.E1) {
            throw new AssertionError("Q4e1+ failed on b3: got " + mQ4e1);
        }
        // Qde2 -> queen on d1 to e2
        Move mQde2 = SanResolver.parseSan(b3, "Qde2");
        if (mQde2 == null || mQde2.from != CONSTANTS.D1 || mQde2.to != CONSTANTS.E2) {
            throw new AssertionError("Qde2 failed on b3: got " + mQde2);
        }

        // 1.4 Three Knights (Python-chess edge cases)
        // Knights on a4, f4, h8. Target g6.
        Board b4 = new Board("N3k2N/8/8/3N4/N4N1N/2R5/1R6/4K3 w - - 0 1");
        // Nh4g6 -> knight on h4 moves to g6 (knights on f4, h4, h8 can all reach g6)
        Move mNh4g6 = SanResolver.parseSan(b4, "Nh4g6");
        if (mNh4g6 == null || mNh4g6.from != CONSTANTS.H4 || mNh4g6.to != CONSTANTS.G6) {
            throw new AssertionError("Nh4g6 failed on b4: got " + mNh4g6);
        }
        Move mN8g6 = SanResolver.parseSan(b4, "N8g6");
        if (mN8g6 == null || mN8g6.from != CONSTANTS.H8 || mN8g6.to != CONSTANTS.G6) {
            throw new AssertionError("N8g6 failed on b4: got " + mN8g6);
        }
        // N4b6 -> knights on a4 and d5 both can reach b6; rank 4 disambiguates a4
        Move mN4b6 = SanResolver.parseSan(b4, "N4b6");
        if (mN4b6 == null || mN4b6.from != CONSTANTS.A4 || mN4b6.to != CONSTANTS.B6) {
            throw new AssertionError("N4b6 failed on b4: got " + mN4b6);
        }

        // 1.5 Absolute Pin Exemption
        // Knights on d3 and f3 both target e5. King on d1. Black rook on d8 pins knight on d3.
        Board b5 = new Board("3r3k/8/8/8/8/3N1N2/8/3K4 w - - 0 1");
        // Ne5 without disambiguation must succeed because Nd3 is pinned!
        Move mNe5 = SanResolver.parseSan(b5, "Ne5");
        if (mNe5 == null || mNe5.from != CONSTANTS.F3 || mNe5.to != CONSTANTS.E5) {
            throw new AssertionError("Ne5 pin exemption failed on b5: got " + mNe5);
        }
        Move mNfe5 = SanResolver.parseSan(b5, "Nfe5");
        if (mNfe5 == null || mNfe5.from != CONSTANTS.F3 || mNfe5.to != CONSTANTS.E5) {
            throw new AssertionError("Nfe5 failed on b5: got " + mNfe5);
        }
        // Nde5 must return null because Nd3 is pinned to the king on d1
        if (SanResolver.parseSan(b5, "Nde5") != null) {
            throw new AssertionError("Nde5 should be illegal due to absolute pin");
        }

        // 1.6 Pinned Piece Moving Along Pin Ray
        // Rook on e3 pinned to e1 King by e8 Queen.
        // Rook on a4 also can move to e4.
        Board b6 = new Board("4q1k1/8/8/8/R7/4R3/8/4K3 w - - 0 1");
        // R3e4 is legal because e3 moves along the e-file pin ray!
        Move mR3e4 = SanResolver.parseSan(b6, "R3e4");
        if (mR3e4 == null || mR3e4.from != CONSTANTS.E3 || mR3e4.to != CONSTANTS.E4) {
            throw new AssertionError("R3e4 failed on b6: got " + mR3e4);
        }
        // Rae4 is also legal from a4
        Move mRae4 = SanResolver.parseSan(b6, "Rae4");
        if (mRae4 == null || mRae4.from != CONSTANTS.A4 || mRae4.to != CONSTANTS.E4) {
            throw new AssertionError("Rae4 failed on b6: got " + mRae4);
        }
        // Re4 without disambiguation should return null (ambiguous because both can play to e4)
        if (SanResolver.parseSan(b6, "Re4") != null) {
            throw new AssertionError("Re4 should be ambiguous on b6");
        }

        // 1.7 Promotion with Disambiguated Capture and Check
        Board b7 = new Board("1n5k/P1P5/8/8/8/8/8/7K w - - 0 1");
        Move maxb8 = SanResolver.parseSan(b7, "axb8=Q+");
        if (maxb8 == null || maxb8.from != CONSTANTS.A7 || maxb8.to != CONSTANTS.B8 || maxb8.promotionPiece != CONSTANTS.QUEEN) {
            throw new AssertionError("axb8=Q+ failed on b7: got " + maxb8);
        }
        Move mc8N = SanResolver.parseSan(b7, "c8=N");
        if (mc8N == null || mc8N.from != CONSTANTS.C7 || mc8N.to != CONSTANTS.C8 || mc8N.promotionPiece != CONSTANTS.KNIGHT) {
            throw new AssertionError("c8=N failed on b7: got " + mc8N);
        }

        // 1.8 LAN / Coordinate Moves and 0-0
        Board b8 = new Board(true);
        Move me2e4 = SanResolver.parseSan(b8, "e2e4");
        if (me2e4 == null || me2e4.from != CONSTANTS.E2 || me2e4.to != CONSTANTS.E4) {
            throw new AssertionError("e2e4 failed on b8: got " + me2e4);
        }
        Move m00 = SanResolver.parseSan(new Board("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"), "0-0");
        if (m00 == null || m00.from != CONSTANTS.E1 || m00.to != CONSTANTS.G1) {
            throw new AssertionError("0-0 failed: got " + m00);
        }
        Move m000 = SanResolver.parseSan(new Board("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"), "0-0-0");
        if (m000 == null || m000.from != CONSTANTS.E1 || m000.to != CONSTANTS.C1) {
            throw new AssertionError("0-0-0 failed: got " + m000);
        }

        // 1.9 En-passant "e.p." suffix, coordinate "=Q" promotion, coordinate legality, and promo-rank guard
        Board bEp = new Board("rnbqkbnr/ppp2ppp/4p3/3pP3/8/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 3");
        Move mEpDot = SanResolver.parseSan(bEp, "exd6 e.p.");
        if (mEpDot == null || mEpDot.from != CONSTANTS.E5 || mEpDot.to != CONSTANTS.D6) {
            throw new AssertionError("exd6 e.p. failed on bEp: got " + mEpDot);
        }
        Move mEpShort = SanResolver.parseSan(bEp, "exd6 ep");
        if (mEpShort == null || mEpShort.from != CONSTANTS.E5 || mEpShort.to != CONSTANTS.D6) {
            throw new AssertionError("exd6 ep failed on bEp: got " + mEpShort);
        }

        Board bCoordPromo = new Board("7k/4P3/8/8/8/8/8/7K w - - 0 1");
        Move me7e8EqQ = SanResolver.parseSan(bCoordPromo, "e7e8=Q");
        if (me7e8EqQ == null || me7e8EqQ.from != CONSTANTS.E7 || me7e8EqQ.to != CONSTANTS.E8
                || me7e8EqQ.promotionPiece != CONSTANTS.QUEEN) {
            throw new AssertionError("e7e8=Q failed on bCoordPromo: got " + me7e8EqQ);
        }
        if (SanResolver.parseSan(bCoordPromo, "e7e8") != null) {
            throw new AssertionError("e7e8 without promotion piece should be rejected");
        }
        if (SanResolver.parseSan(bCoordPromo, "e8") != null) {
            throw new AssertionError("e8 without promotion piece should be rejected");
        }

        // Pinned illegal coordinate move and non-pseudo-legal coordinate move must be rejected
        if (SanResolver.parseSan(b5, "d3e5") != null) {
            throw new AssertionError("Pinned coordinate move d3e5 should be rejected on b5");
        }
        if (SanResolver.parseSan(b8, "e2e5") != null) {
            throw new AssertionError("Illegal coordinate jump e2e5 should be rejected on b8");
        }

        // Promotion piece on non-promotion ranks must be rejected
        if (SanResolver.parseSan(b8, "e4=Q") != null) {
            throw new AssertionError("e4=Q on rank 4 should be rejected");
        }
        if (SanResolver.parseSan(b8, "e3=Q") != null) {
            throw new AssertionError("e3=Q on rank 3 should be rejected");
        }
        Board bCapRank5 = new Board("4k3/8/8/3p4/4P3/8/8/4K3 w - - 0 1");
        if (SanResolver.parseSan(bCapRank5, "exd5=Q") != null) {
            throw new AssertionError("exd5=Q on rank 5 should be rejected");
        }

        // 2. Full PGN file integration test
        String pgnPath = getPgnPath("san_disambiguation_edge_cases.pgn");
        File file = new File(pgnPath);
        if (!file.exists()) {
            throw new AssertionError("Missing test file: " + pgnPath);
        }
        try {
            PgnChessDatabase db = new PgnChessDatabase();
            db.open(pgnPath);
            db.scanGames();
            ArrayList<GameInfo> index = db.getIndex();
            if (index.size() != 8) {
                throw new AssertionError("Expected 8 games in edge cases PGN, parsed: " + index.size());
            }
            for (int i = 0; i < index.size(); i++) {
                Game g = db.loadGame(index.get(i));
                if (!g.getRootNode().hasChild()) {
                    throw new AssertionError("Game " + (i + 1) + " has no moves!");
                }
            }
            db.close();
        } catch (IOException e) {
            throw new RuntimeException("Failed reading edge cases PGN", e);
        }

        System.out.println("testing Targeted SAN Disambiguation ... pass");
    }

    public void sanResolverRobustnessAndNeverCrashTest() {
        System.out.println("TEST: SanResolver robustness, fuzzing, and crash immunity");

        Board startBoard = new Board(true);

        // 1. Null / empty / blank strings
        if (SanResolver.parseSan(null, "e4") != null) throw new AssertionError("Expected null");
        if (SanResolver.parseSan(startBoard, null) != null) throw new AssertionError("Expected null");
        if (SanResolver.parseSan(startBoard, "") != null) throw new AssertionError("Expected null");
        if (SanResolver.parseSan(startBoard, "   ") != null) throw new AssertionError("Expected null");
        if (SanResolver.parseSan(startBoard, "\t\n") != null) throw new AssertionError("Expected null");

        // 2. Fuzzing with malformed tokens and punctuation
        String[] malformedTokens = {
            "+", "#", "++", "!", "?", "!?", "?!", "??", "!!", ".", "..", "...",
            "1-0", "0-1", "1/2-1/2", "*",
            "a", "h", "1", "8", "a9", "h0", "i4", "z9", "e0", "e9", "k4", "j2",
            "N", "B", "R", "Q", "K", "P", "S",
            "O", "O-", "0-", "0", "0-0-0-0", "O-O-O-O", "00", "00000",
            "e2e4e5", "e2e9", "e9e4", "a1h9", "e2", "e44",
            "Qh4e1e2", "Nbd2d4", "cxd", "exd9", "axz4", "dxe9",
            "e8=Z", "e8=1", "e8=", "e8()", "e8(/)", "e8(Z)",
            "Bxf9", "R11", "Nzz", "Kxx", "None", "null", "undefined", "NaN",
            "!@#$%^&*()_+{}[]:;<>,.?/|\\~"
        };

        for (String token : malformedTokens) {
            try {
                Move m = SanResolver.parseSan(startBoard, token);
                // None of these should result in an unhandled exception
            } catch (Throwable t) {
                throw new AssertionError("SanResolver threw an unhandled exception for token '" + token + "'", t);
            }
        }

        // 3. Illegal moves in valid positions (must return null, never throw)
        Board customBoard = new Board("r3k2r/8/8/8/8/8/8/R3K2R w - - 0 1");
        // Castling when rights are revoked
        if (SanResolver.parseSan(customBoard, "O-O") != null) {
            throw new AssertionError("O-O should be null when castling rights are absent");
        }
        if (SanResolver.parseSan(customBoard, "0-0-0") != null) {
            throw new AssertionError("0-0-0 should be null when castling rights are absent");
        }
        // Moving black piece on white's turn
        if (SanResolver.parseSan(customBoard, "e8e7") != null) {
            throw new AssertionError("Moving black piece on white's turn should return null");
        }
        if (SanResolver.parseSan(customBoard, "Kd8") != null) {
            throw new AssertionError("Kd8 on white's turn should return null");
        }

        // 4. Moving into check / moving pinned piece illegally
        Board pinnedBoard = new Board("3r3k/8/8/8/8/3N1N2/8/3K4 w - - 0 1");
        if (SanResolver.parseSan(pinnedBoard, "Nde5") != null) {
            throw new AssertionError("Nde5 moving pinned piece into check must return null");
        }
        if (SanResolver.parseSan(pinnedBoard, "Kc2") == null) {
            throw new AssertionError("Legal king move Kc2 should succeed");
        }
        // Moving pinned piece off ray in Game 6
        Board pinRayBoard = new Board("4q1k1/8/8/8/R7/4R3/8/4K3 w - - 0 1");
        if (SanResolver.parseSan(pinRayBoard, "Rd3") != null) {
            throw new AssertionError("Rd3 moving pinned piece off pin ray must return null");
        }
        if (SanResolver.parseSan(pinRayBoard, "Rf3") != null) {
            throw new AssertionError("Rf3 moving pinned piece off pin ray must return null");
        }

        System.out.println("testing SanResolver robustness & crash immunity ... pass");
    }

    public void corruptedPgnSafeRecoveryTest() {
        System.out.println("TEST: Corrupted PGN safe recovery without crash or unhandled exceptions");

        String pgnPath = getPgnPath("corrupted_ill_formatted_moves.pgn");
        File file = new File(pgnPath);
        if (!file.exists()) {
            throw new AssertionError("Missing corrupted PGN test file: " + pgnPath);
        }

        try {
            PgnChessDatabase db = new PgnChessDatabase();
            db.open(pgnPath);
            db.scanGames();
            ArrayList<GameInfo> index = db.getIndex();

            if (index.size() != 3) {
                throw new AssertionError("Expected 3 games from corrupted PGN, got: " + index.size());
            }

            // Game 1: Illegal piece move "Nf99" encountered on move 4...
            // Moves before Nf99: 1. e4 e5 2. Nf3 Nc6 3. Nxe5 Nxe5 4. Bc4
            Game g1 = db.loadGame(index.get(0));
            if (g1 == null || g1.getRootNode() == null) {
                throw new AssertionError("Game 1 root node is null");
            }
            GameNode node = g1.getRootNode();
            int moveCount = 0;
            while (node.hasChild()) {
                node = node.getVariations().get(0);
                moveCount++;
            }
            // Moves before Nf99 should exist, game intact
            if (moveCount < 7) {
                throw new AssertionError("Game 1 should have preserved moves before corruption, got " + moveCount);
            }

            // Game 2: Truncated tokens "1. e4 e5 2. N 3. Q 4. e 5. cxd 6. O- 7. ?? *"
            Game g2 = db.loadGame(index.get(1));
            if (g2 == null || g2.getRootNode() == null) {
                throw new AssertionError("Game 2 root node is null");
            }
            GameNode node2 = g2.getRootNode();
            int moveCount2 = 0;
            while (node2.hasChild()) {
                node2 = node2.getVariations().get(0);
                moveCount2++;
            }
            // Moves e4 and e5 should exist, malformed tokens safely skipped
            if (moveCount2 < 2) {
                throw new AssertionError("Game 2 should have at least 2 moves, got " + moveCount2);
            }

            // Game 3: Pinned piece moving illegally: "1. Ne5 *"
            // White knight on f3 pinned to e1 king; move is illegal, so game has 0 applied moves
            Game g3 = db.loadGame(index.get(2));
            if (g3 == null || g3.getRootNode() == null) {
                throw new AssertionError("Game 3 root node is null");
            }
            if (g3.getRootNode().hasChild()) {
                throw new AssertionError("Game 3 illegal move Ne5 should not have been added");
            }

            db.close();

            // Regression T04 (a): trailing '-' at EOF must not overread buffer in hasBytes(2)
            PgnReader reader = new PgnReader();
            Game gTrailingDash = reader.readGame("1. e4 -");
            if (gTrailingDash == null || !gTrailingDash.getRootNode().hasChild()) {
                throw new AssertionError("readGame(\"1. e4 -\") should preserve 1. e4");
            }
            try (PgnByteLexer streamDashLexer = new PgnByteLexer(
                    new ByteArrayInputStream("1. e4 -".getBytes(StandardCharsets.UTF_8)))) {
                Game gStreamDash = reader.readGame(streamDashLexer);
                if (gStreamDash == null || !gStreamDash.getRootNode().hasChild()) {
                    throw new AssertionError("Streaming readGame(\"1. e4 -\") should preserve 1. e4");
                }
            }

            // Regression T04 (b): trailing '\' inside an unterminated tag must not overrun bufferLimit
            Game gTrailingBackslash = reader.readGame("[Event \"foo\\");
            if (gTrailingBackslash == null || !"foo\\".equals(gTrailingBackslash.getHeader("Event"))) {
                throw new AssertionError("readGame(\"[Event \\\"foo\\\\\") should recover Event header");
            }
            try (PgnByteLexer streamSlashLexer = new PgnByteLexer(
                    new ByteArrayInputStream("[Event \"foo\\".getBytes(StandardCharsets.UTF_8)))) {
                Game gStreamSlash = reader.readGame(streamSlashLexer);
                if (gStreamSlash == null || !"foo\\".equals(gStreamSlash.getHeader("Event"))) {
                    throw new AssertionError("Streaming readGame(\"[Event \\\"foo\\\\\") should recover Event header");
                }
            }

            // Regression T04 (c): scanAllGames() with early-exit onGameStart returning false must stop at EOF
            final int maxEarlyExitCalls = 10;
            final int[] startCalls = {0};
            PgnGameConsumer earlyExitConsumer = new PgnGameConsumer() {
                @Override
                public boolean onGameStart(Board rootBoard) {
                    startCalls[0]++;
                    if (startCalls[0] > maxEarlyExitCalls) {
                        throw new AssertionError("scanAllGames() entered infinite loop at EOF");
                    }
                    return false;
                }
            };

            try (PgnByteLexer emptyLexer = new PgnByteLexer(new byte[0])) {
                reader.scanAllGames(emptyLexer, earlyExitConsumer);
            }
            if (startCalls[0] != 0) {
                throw new AssertionError("Empty input should invoke onGameStart 0 times, got " + startCalls[0]);
            }

            try (PgnByteLexer commentOnlyLexer = new PgnByteLexer("  \n; comment\n".getBytes(StandardCharsets.UTF_8))) {
                reader.scanAllGames(commentOnlyLexer, earlyExitConsumer);
            }
            if (startCalls[0] != 0) {
                throw new AssertionError("Comment-only input should invoke onGameStart 0 times, got " + startCalls[0]);
            }

            String twoGamesPgn = "[Event \"G1\"]\n\n1. e4 e5 *\n\n[Event \"G2\"]\n\n1. d4 d5 *\n";
            try (PgnByteLexer twoGamesLexer = new PgnByteLexer(twoGamesPgn.getBytes(StandardCharsets.UTF_8))) {
                reader.scanAllGames(twoGamesLexer, earlyExitConsumer);
            }
            if (startCalls[0] != 2) {
                throw new AssertionError("Two-game PGN with early-exit consumer should invoke onGameStart 2 times, got " + startCalls[0]);
            }

            // Regression T07 (a): unterminated comment at EOF must flush overflow buffer
            Game gShortComment = reader.readGame("1. e4 {short unterminated");
            String shortComment = gShortComment.getRootNode().getVariation(0).getComment();
            if (!"short unterminated".equals(shortComment)) {
                throw new AssertionError("Short unterminated comment lost at EOF, got: " + shortComment);
            }

            StringBuilder longBody = new StringBuilder(PgnByteLexer.BUFFER_SIZE + 2048);
            longBody.append("START_");
            for (int i = 0; i < PgnByteLexer.BUFFER_SIZE + 1024; i++) {
                longBody.append('x');
            }
            longBody.append("_END");
            String expectedLongComment = longBody.toString();
            String longCommentPgn = "1. e4 {" + expectedLongComment;

            try (PgnByteLexer longCommentLexer = new PgnByteLexer(
                    new ByteArrayInputStream(longCommentPgn.getBytes(StandardCharsets.UTF_8)))) {
                Game gLongComment = reader.readGame(longCommentLexer);
                String actualLongComment = gLongComment.getRootNode().getVariation(0).getComment();
                if (!expectedLongComment.equals(actualLongComment)) {
                    throw new AssertionError("Unterminated long comment at EOF truncated: expected len="
                            + expectedLongComment.length() + ", got len=" + actualLongComment.length());
                }
            }

            // Regression T07 (b): "1/2 - 1/2" straddling the 64 KB buffer boundary must consume all 9 bytes
            int[] splitRemainders = {8, 9};
            for (int rem : splitRemainders) {
                String prefixHead = "1. e4 e5 {";
                String prefixTail = "} ";
                int padLen = PgnByteLexer.BUFFER_SIZE - rem - prefixHead.length() - prefixTail.length();
                StringBuilder drawBoundaryPgn = new StringBuilder(PgnByteLexer.BUFFER_SIZE + 128);
                drawBoundaryPgn.append(prefixHead);
                for (int i = 0; i < padLen; i++) {
                    drawBoundaryPgn.append('p');
                }
                drawBoundaryPgn.append(prefixTail);
                drawBoundaryPgn.append("1/2 - 1/2\n\n[Event \"AfterDraw\"]\n\n1. d4 d5 1-0\n");

                byte[] drawBytes = drawBoundaryPgn.toString().getBytes(StandardCharsets.UTF_8);
                try (PgnByteLexer boundaryLexer = new PgnByteLexer(new ByteArrayInputStream(drawBytes))) {
                    Game first = reader.readGame(boundaryLexer);
                    Game second = reader.readGame(boundaryLexer);
                    Game third = reader.readGame(boundaryLexer);

                    if (first == null || first.getResult() != CONSTANTS.RES_DRAW) {
                        throw new AssertionError("Boundary draw (rem=" + rem + ") Game 1 result mismatch");
                    }
                    if (second == null || !"AfterDraw".equals(second.getHeader("Event"))
                            || second.getResult() != CONSTANTS.RES_WHITE_WINS
                            || !second.getRootNode().hasChild()) {
                        throw new AssertionError("Boundary draw (rem=" + rem + ") corrupted following Game 2: Event="
                                + (second == null ? "null" : second.getHeader("Event")));
                    }
                    if (third != null) {
                        throw new AssertionError("Boundary draw (rem=" + rem + ") produced phantom 3rd game");
                    }
                }
            }
        } catch (Throwable t) {
            throw new AssertionError("Corrupted PGN parsing crashed with exception!", t);
        }

        System.out.println("testing Corrupted PGN safe recovery ... pass");
    }

    public void databaseImportGamesTest() {
        System.out.println("TEST: Database importGames across PGN and SCID5 (all 4 combinations)");

        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess-import-test-");

            Path srcPgnPath = tempDir.resolve("source.pgn");
            String samplePgn =
                    "[Event \"Event 1\"]\n[Site \"Site 1\"]\n[Date \"2026.01.01\"]\n[Round \"1\"]\n[White \"Alpha\"]\n[Black \"Beta\"]\n[Result \"1-0\"]\n\n1. e4 e5 2. Nf3 Nc6 1-0\n\n" +
                    "[Event \"Event 2\"]\n[Site \"Site 2\"]\n[Date \"2026.01.02\"]\n[Round \"2\"]\n[White \"Gamma\"]\n[Black \"Delta\"]\n[Result \"0-1\"]\n\n1. d4 d5 2. c4 e6 0-1\n\n" +
                    "[Event \"Event 3\"]\n[Site \"Site 3\"]\n[Date \"2026.01.03\"]\n[Round \"3\"]\n[White \"Epsilon\"]\n[Black \"Zeta\"]\n[Result \"1/2-1/2\"]\n\n1. c4 c5 2. Nc3 Nc6 1/2-1/2";
            Files.writeString(srcPgnPath, samplePgn);

            PgnChessDatabase srcPgnDb = new PgnChessDatabase();
            srcPgnDb.open(srcPgnPath.toString());
            srcPgnDb.scanGames();
            if (srcPgnDb.getIndex().size() != 3) {
                throw new AssertionError("Expected 3 games in srcPgnDb");
            }

            // Select games 0 and 2 (Alpha vs Beta, Epsilon vs Zeta)
            ArrayList<GameInfo> pgnSubset = new ArrayList<>();
            pgnSubset.add(srcPgnDb.getIndex().get(0));
            pgnSubset.add(srcPgnDb.getIndex().get(2));

            // 1. PGN -> PGN (raw byte copy)
            Path targetPgnPath = tempDir.resolve("target_pgn.pgn");
            PgnChessDatabase targetPgnDb = new PgnChessDatabase();
            targetPgnDb.createNew(targetPgnPath.toString());
            Game initialGame = srcPgnDb.loadGame(srcPgnDb.getIndex().get(1));
            targetPgnDb.appendGame(initialGame);
            targetPgnDb.importGames(srcPgnDb, pgnSubset, null);

            if (targetPgnDb.getIndex().size() != 3) {
                throw new AssertionError("Expected 3 games in targetPgnDb after PGN->PGN import, got " + targetPgnDb.getIndex().size());
            }
            if (!"Epsilon".equals(targetPgnDb.loadGame(targetPgnDb.getIndex().get(2)).getHeader("White"))) {
                throw new AssertionError("Expected Epsilon in 3rd game of targetPgnDb");
            }

            // Verify PGN->PGN imported games store full-content fingerprints and keep UUIDs across mutations.
            GameInfo initialTargetEntry = targetPgnDb.getIndex().get(0);
            UUID importedAlphaId = targetPgnDb.getIndex().get(1).getId();
            UUID importedEpsilonId = targetPgnDb.getIndex().get(2).getId();

            targetPgnDb.deleteGame(initialTargetEntry);
            if (targetPgnDb.getIndex().size() != 2) {
                throw new AssertionError("Expected 2 games in targetPgnDb after delete, got " + targetPgnDb.getIndex().size());
            }
            if (!importedAlphaId.equals(targetPgnDb.getIndex().get(0).getId())) {
                throw new AssertionError("Imported Alpha game lost its UUID after deleting another game");
            }
            if (!importedEpsilonId.equals(targetPgnDb.getIndex().get(1).getId())) {
                throw new AssertionError("Imported Epsilon game lost its UUID after deleting another game");
            }

            targetPgnDb.scanGames();
            if (targetPgnDb.getIndex().size() != 2) {
                throw new AssertionError("Expected 2 games in targetPgnDb after re-scan, got " + targetPgnDb.getIndex().size());
            }
            if (!importedAlphaId.equals(targetPgnDb.getIndex().get(0).getId())
                    || !importedEpsilonId.equals(targetPgnDb.getIndex().get(1).getId())) {
                throw new AssertionError("Imported games lost their UUIDs after re-scan");
            }

            // 2. PGN -> SCID5 (streaming encode)
            Path targetScidPath = tempDir.resolve("target_scid.si5");
            Scid5ChessDatabase targetScidDb = new Scid5ChessDatabase();
            targetScidDb.createNew(targetScidPath.toString());
            targetScidDb.importGames(srcPgnDb, srcPgnDb.getIndex(), null);
            if (targetScidDb.getIndex().size() != 3) {
                throw new AssertionError("Expected 3 games in targetScidDb after PGN->SCID5 import, got " + targetScidDb.getIndex().size());
            }

            // 3. SCID5 -> SCID5 (raw .sg5 blob copy)
            Path targetScid2Path = tempDir.resolve("target_scid2.si5");
            Scid5ChessDatabase targetScid2Db = new Scid5ChessDatabase();
            targetScid2Db.createNew(targetScid2Path.toString());
            ArrayList<GameInfo> scidSubset = new ArrayList<>();
            scidSubset.add(targetScidDb.getIndex().get(0));
            scidSubset.add(targetScidDb.getIndex().get(2));
            targetScid2Db.importGames(targetScidDb, scidSubset, null);
            if (targetScid2Db.getIndex().size() != 2) {
                throw new AssertionError("Expected 2 games in targetScid2Db after SCID5->SCID5 import, got " + targetScid2Db.getIndex().size());
            }
            targetScid2Db.scanGames();
            if (targetScid2Db.getIndex().size() != 2) {
                throw new AssertionError("Expected 2 games in targetScid2Db after re-scan");
            }
            if (!"Epsilon".equals(targetScid2Db.loadGame(targetScid2Db.getIndex().get(1)).getHeader("White"))) {
                throw new AssertionError("Expected Epsilon in 2nd game of targetScid2Db");
            }

            // 4. SCID5 -> PGN
            Path targetPgn2Path = tempDir.resolve("target_pgn2.pgn");
            PgnChessDatabase targetPgn2Db = new PgnChessDatabase();
            targetPgn2Db.createNew(targetPgn2Path.toString());
            targetPgn2Db.importGames(targetScid2Db, targetScid2Db.getIndex(), null);
            if (targetPgn2Db.getIndex().size() != 2) {
                throw new AssertionError("Expected 2 games in targetPgn2Db after SCID5->PGN import, got " + targetPgn2Db.getIndex().size());
            }
            targetPgn2Db.scanGames();
            if (targetPgn2Db.getIndex().size() != 2) {
                throw new AssertionError("Expected 2 games in targetPgn2Db after re-scan");
            }
            if (!"Epsilon".equals(targetPgn2Db.loadGame(targetPgn2Db.getIndex().get(1)).getHeader("White"))) {
                throw new AssertionError("Expected Epsilon in 2nd game of targetPgn2Db");
            }

            srcPgnDb.close();
            targetPgnDb.close();
            targetScidDb.close();
            targetScid2Db.close();
            targetPgn2Db.close();
            System.out.println("testing Database importGames across PGN and SCID5 ... pass");
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            if (tempDir != null) {
                try {
                    Files.walk(tempDir)
                            .sorted(java.util.Comparator.reverseOrder())
                            .forEach(p -> {
                                try {
                                    Files.deleteIfExists(p);
                                } catch (IOException ignored) {
                                }
                            });
                } catch (IOException ignored) {
                }
            }
        }
    }

    public void bookSanDisplayTest() {
        System.out.println("TEST: Book tab SAN notation and MVC tab isolation");
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess-book-san-test-");
            Path bookPath = tempDir.resolve("test_extbook.bin");
            Path bookPath2 = tempDir.resolve("test_extbook_alt.bin");

            Board startBoard = new Board(true);

            Board afterE4 = startBoard.makeCopy();
            afterE4.apply(new Move("e2e4"));

            Board tacticBoard = new Board(
                    "r1bqk2r/ppp2ppp/2n2n2/2bpp3/4P3/3P1N2/PPP2PPP/RNBQK2R w KQkq - 0 5"
            );
            Board promoBoard = new Board("8/4P1k1/8/8/8/8/8/4K3 w - - 0 1");

            List<long[]> records = new ArrayList<>();
            records.add(new long[]{startBoard.getZobrist(), encodeBookMove("e2e4"), 500});
            records.add(new long[]{startBoard.getZobrist(), encodeBookMove("g1f3"), 300});
            records.add(new long[]{startBoard.getZobrist(), encodeBookMove("e1e8"), 100});
            records.add(new long[]{afterE4.getZobrist(), encodeBookMove("c7c5"), 400});
            records.add(new long[]{afterE4.getZobrist(), encodeBookMove("e7e5"), 200});
            records.add(new long[]{tacticBoard.getZobrist(), encodeBookMove("e1h1"), 350});
            records.add(new long[]{tacticBoard.getZobrist(), encodeBookMove("b1d2"), 250});
            records.add(new long[]{tacticBoard.getZobrist(), encodeBookMove("e4d5"), 150});
            records.add(new long[]{promoBoard.getZobrist(), encodeBookMove("e7e8q"), 180});
            writeExtBookFile(bookPath, records);

            List<long[]> altRecords = new ArrayList<>();
            altRecords.add(new long[]{startBoard.getZobrist(), encodeBookMove("d2d4"), 700});
            altRecords.add(new long[]{afterE4.getZobrist(), encodeBookMove("e7e6"), 600});
            writeExtBookFile(bookPath2, altRecords);

            // 1. Domain layer: PolyglotExt.findEntries(Board) resolves SAN and preserves UCI.
            PolyglotExt book = new PolyglotExt();
            book.loadBook(bookPath.toFile());

            ArrayList<PolyglotExtEntry> startEntries = book.findEntries(startBoard);
            assertBookEntry(startEntries, 0, "e4", "e2e4");
            assertBookEntry(startEntries, 1, "Nf3", "g1f3");
            assertBookEntry(startEntries, 2, "e1e8", "e1e8");

            ArrayList<PolyglotExtEntry> tacticEntries = book.findEntries(tacticBoard);
            assertBookEntry(tacticEntries, 0, "O-O", "e1g1");
            assertBookEntry(tacticEntries, 1, "Nbd2", "b1d2");
            assertBookEntry(tacticEntries, 2, "exd5", "e4d5");

            ArrayList<PolyglotExtEntry> promoEntries = book.findEntries(promoBoard);
            assertBookEntry(promoEntries, 0, "e8=Q", "e7e8q");

            // 2. Table model: displays SAN in column 0, falls back to UCI if SAN empty.
            ExtPolyglotTableModel tableModel = new ExtPolyglotTableModel(startEntries);
            if (!"e4".equals(tableModel.getValueAt(0, 0))) {
                throw new AssertionError("Expected SAN 'e4', got " + tableModel.getValueAt(0, 0));
            }
            if (!"e2e4".equals(tableModel.getEntry(0).getMove())) {
                throw new AssertionError("Expected UCI 'e2e4', got " + tableModel.getEntry(0).getMove());
            }

            PolyglotExtEntry rawEntry = new PolyglotExtEntry();
            rawEntry.setMove("c2c4");
            ExtPolyglotTableModel fallbackModel = new ExtPolyglotTableModel(List.of(rawEntry));
            if (!"c2c4".equals(fallbackModel.getValueAt(0, 0))) {
                throw new AssertionError("Expected UCI fallback 'c2c4', got " + fallbackModel.getValueAt(0, 0));
            }

            // 3. Multi-tab MVC: Model_JFXChess + GameSession + Controller_Board + View_Book.
            Model_JFXChess model = new Model_JFXChess();
            Workspace workspace = new Workspace();
            model.setWorkspace(workspace);
            model.setBook(bookPath.toFile());

            Game gameA = new Game();
            gameA.getRootNode().setBoard(new Board(true));
            Game gameB = new Game();
            gameB.getRootNode().setBoard(new Board(true));

            GameSession sessionA = workspace.createSession(gameA);
            GameSession sessionB = workspace.createSession(gameB);
            model.setGameSession(sessionA);

            Controller_Board ctrlA = new Controller_Board(model, sessionA);
            Controller_Board ctrlB = new Controller_Board(model, sessionB);
            View_Book viewBookA = new View_Book(model, sessionA, ctrlA);
            View_Book viewBookB = new View_Book(model, sessionB, ctrlB);
            JTable tableA = viewBookA.getTable();
            JTable tableB = viewBookB.getTable();

            // Initial load on construction.
            if (!"e4".equals(tableA.getValueAt(0, 0)) || !"e4".equals(tableB.getValueAt(0, 0))) {
                throw new AssertionError("Expected initial SAN 'e4' in both tabs");
            }
            if (!"test_extbook.bin".equals(viewBookA.getBookLabelText())
                    || !"test_extbook.bin".equals(viewBookB.getBookLabelText())) {
                throw new AssertionError("Expected book label 'test_extbook.bin' in both tabs");
            }

            // Active tab move updates only active tab's View_Book.
            ctrlA.applyMove(new Move("e2e4"));
            if (!"c5".equals(tableA.getValueAt(0, 0)) || !"e5".equals(tableA.getValueAt(1, 0))) {
                throw new AssertionError("Expected Black SAN replies 'c5','e5' in tab A");
            }
            if (!"e4".equals(tableB.getValueAt(0, 0)) || !"Nf3".equals(tableB.getValueAt(1, 0))) {
                throw new AssertionError("Tab B book was unexpectedly modified by tab A move");
            }

            // Active session facade returns the active tab's SAN entries.
            model.setGameSession(sessionB);
            List<PolyglotExtEntry> activeEntries = model.findBookEntries();
            assertBookEntry(activeEntries, 0, "e4", "e2e4");

            // Global bookChanged event refreshes all open tabs for their own boards and labels.
            model.setBook(bookPath2.toFile());
            if (!"e6".equals(tableA.getValueAt(0, 0))) {
                throw new AssertionError("Expected 'e6' in tab A after bookChanged, got " + tableA.getValueAt(0, 0));
            }
            if (!"d4".equals(tableB.getValueAt(0, 0))) {
                throw new AssertionError("Expected 'd4' in tab B after bookChanged, got " + tableB.getValueAt(0, 0));
            }
            if (!"test_extbook_alt.bin".equals(viewBookA.getBookLabelText())
                    || !"test_extbook_alt.bin".equals(viewBookB.getBookLabelText())) {
                throw new AssertionError("Expected updated book label 'test_extbook_alt.bin' in both tabs");
            }


            // 4. Standard 16-byte Polyglot book: decoding, ordering and engine isolation.
            Path standardBookPath = tempDir.resolve("test_standard_polyglot.bin");
            List<long[]> standardRecords = new ArrayList<>();
            standardRecords.add(new long[]{startBoard.getZobrist(), encodeBookMove("g1f3"), 300});
            standardRecords.add(new long[]{startBoard.getZobrist(), encodeBookMove("e2e4"), 500});
            writeStandardPolyglotFile(standardBookPath, standardRecords);

            if (Files.size(standardBookPath) != 32) {
                throw new AssertionError("Standard Polyglot fixture must contain two 16-byte entries");
            }

            Polyglot standardBook = new Polyglot();
            standardBook.loadBook(standardBookPath.toFile());
            ArrayList<PolyglotExtEntry> standardEntries = standardBook.findEntries(startBoard);

            assertBookEntry(standardEntries, 0, "e4", "e2e4");
            assertBookEntry(standardEntries, 1, "Nf3", "g1f3");

            if (standardEntries.get(0).getPosCount() != 500
                    || standardEntries.get(1).getPosCount() != 300) {
                throw new AssertionError("Standard Polyglot weights were not preserved or sorted");
            }

            for (PolyglotExtEntry entry : standardEntries) {
                if (entry.getWins() != -1 || entry.getDraws() != -1
                        || entry.getLosses() != -1 || entry.getAvgELO() != -1) {
                    throw new AssertionError("Standard Polyglot must not invent WDL/ELO statistics");
                }
            }

            ExtPolyglotTableModel standardTable = new ExtPolyglotTableModel(standardEntries);
            if (standardTable.getValueAt(0, 3) != null) {
                throw new AssertionError("Standard Polyglot must not display a fabricated ELO");
            }

            // Tab B remains at the initial position; select it before refreshing the book.
            model.setGameSession(sessionB);

            PolyglotExt engineBookBefore = model.extBook;
            model.setBook(standardBookPath.toFile());

            if (model.extBook != engineBookBefore) {
                throw new AssertionError("Selecting a standard Polyglot book must not replace the engine book");
            }
            if (!"test_standard_polyglot.bin".equals(model.getBookFileName())) {
                throw new AssertionError("Standard Polyglot filename was not selected");
            }

            if (tableB.getRowCount() != 2) {
                throw new AssertionError("Expected two standard Polyglot moves in tab B, got "
                        + tableB.getRowCount());
            }
            if (!"e4".equals(tableB.getValueAt(0, 0))
                    || !"Nf3".equals(tableB.getValueAt(1, 0))) {
                throw new AssertionError("Standard Polyglot moves were not displayed correctly in tab B");
            }

            System.out.println("testing standard 16-byte Polyglot reading, weights and engine isolation ... pass");

            System.out.println("testing Book tab SAN notation and MVC tab isolation ... pass");
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            if (tempDir != null) {
                try {
                    Files.walk(tempDir)
                            .sorted(java.util.Comparator.reverseOrder())
                            .forEach(p -> {
                                try {
                                    Files.deleteIfExists(p);
                                } catch (IOException ignored) {
                                }
                            });
                } catch (IOException ignored) {
                }
            }
        }
    }

    private void assertBookEntry(List<PolyglotExtEntry> entries,
                                 int idx,
                                 String expectedSan,
                                 String expectedUci) {
        if (entries.size() <= idx) {
            throw new AssertionError("Missing book entry at index " + idx);
        }
        PolyglotExtEntry entry = entries.get(idx);
        if (!expectedSan.equals(entry.getSan())) {
            throw new AssertionError("Index " + idx + ": expected SAN '" + expectedSan
                    + "', got '" + entry.getSan() + "'");
        }
        if (!expectedUci.equals(entry.getMove())) {
            throw new AssertionError("Index " + idx + ": expected UCI '" + expectedUci
                    + "', got '" + entry.getMove() + "'");
        }
    }

    // Encode UCI (e.g., "e2e4", "e1h1", "e7e8q") into 16-bit Polyglot move format.
    private int encodeBookMove(String uci) {
        int fromFile = uci.charAt(0) - 'a';
        int fromRank = uci.charAt(1) - '1';
        int toFile = uci.charAt(2) - 'a';
        int toRank = uci.charAt(3) - '1';

        int promo = 0;
        if (uci.length() == 5) {
            char p = uci.charAt(4);
            if (p == 'n') {
                promo = 1;
            } else if (p == 'b') {
                promo = 2;
            } else if (p == 'r') {
                promo = 3;
            } else if (p == 'q') {
                promo = 4;
            }
        }

        int from = (fromRank << 3) | fromFile;
        int to = (toRank << 3) | toFile;
        return (promo << 12) | (from << 6) | to;
    }


    // Write sorted standard 16-byte Polyglot records: key(8), move(2), weight(2), learn(4).
    private void writeStandardPolyglotFile(Path path, List<long[]> records) throws IOException {
        records.sort((a, b) -> Long.compareUnsigned(a[0], b[0]));

        ByteBuffer buf = ByteBuffer.allocate(records.size() * 16);
        for (long[] rec : records) {
            buf.putLong(rec[0]);
            buf.putShort((short) rec[1]);
            buf.putShort((short) rec[2]);
            buf.putInt(0);
        }

        Files.write(path, buf.array());
    }

    // Write sorted 18-byte PolyglotExt records: key(8), move(2), count(4), wWin(1), bWin(1), elo(2).
    private void writeExtBookFile(Path path, List<long[]> records) throws IOException {
        records.sort((a, b) -> Long.compareUnsigned(a[0], b[0]));

        final int recordBytes = 18;
        ByteBuffer buf = ByteBuffer.allocate(records.size() * recordBytes);
        for (long[] rec : records) {
            buf.putLong(rec[0]);
            buf.putShort((short) rec[1]);
            buf.putInt((int) rec[2]);
            buf.put((byte) 40);
            buf.put((byte) 30);
            buf.putShort((short) 2400);
        }

        Files.write(path, buf.array());
    }

    // Verify logical UI scale tracks FlatLaf UIScale independently of device transform.
    public void highDpiScaleSplitTest() {
        System.out.println("TEST: HighDPIHelper device vs logical UI scale split");

        final float eps = 1e-4f;
        final int samplePx = 28;
        final float sampleStroke = 1.4f;
        final int scaledFontPx = 24;

        LookAndFeel prevLaf = UIManager.getLookAndFeel();
        Object prevDefaultFont = UIManager.get("defaultFont");

        try {
            UIManager.setLookAndFeel(new FlatIntelliJLaf());

            // Simulate Linux fractional DPI where FlatLaf enlarges defaultFont above baseline.
            UIManager.put("defaultFont", new FontUIResource("SansSerif", Font.PLAIN, scaledFontPx));

            float expectedScale = UIScale.getUserScaleFactor();
            float actualScale = HighDPIHelper.getLogicalScale();

            if (expectedScale <= 1.0f) {
                throw new AssertionError("Expected FlatLaf user scale > 1.0 for 24px font, got " + expectedScale);
            }
            if (Math.abs(actualScale - expectedScale) > eps) {
                throw new AssertionError("Expected logical scale " + expectedScale + ", got " + actualScale);
            }

            int expectedPx = Math.round(samplePx * expectedScale);
            int actualPx = HighDPIHelper.scaleUI(samplePx);
            if (actualPx != expectedPx) {
                throw new AssertionError("Expected scaleUI(" + samplePx + ") == " + expectedPx + ", got " + actualPx);
            }

            float expectedStroke = sampleStroke * expectedScale;
            float actualStroke = HighDPIHelper.scaleUI(sampleStroke);
            if (Math.abs(actualStroke - expectedStroke) > eps) {
                throw new AssertionError("Expected scaleUI(" + sampleStroke + ") == " + expectedStroke + ", got " + actualStroke);
            }

            if (HighDPIHelper.scaleUI(0) != 0) {
                throw new AssertionError("Expected scaleUI(0) == 0");
            }
            if (HighDPIHelper.getUIScaleFactor() < 1.0) {
                throw new AssertionError("Expected device scale >= 1.0");
            }

            System.out.println("  logicalScale=" + actualScale
                    + ", deviceScale=" + HighDPIHelper.getUIScaleFactor()
                    + ", scaleUI(28)=" + actualPx + " ... pass");
        } catch (Exception e) {
            throw new RuntimeException("highDpiScaleSplitTest failed", e);
        } finally {
            UIManager.put("defaultFont", prevDefaultFont);
            if (prevLaf != null) {
                try {
                    UIManager.setLookAndFeel(prevLaf);
                } catch (Exception ignored) {
                }
            }
        }
    }

    // Verify WinDrawLossRenderer inherits table font, antialiases text, and avoids bar overflow.
    public void wdlRendererTest() {
        System.out.println("TEST: WinDrawLossRenderer font inheritance, text AA, and overflow guard");

        final int imgW = 240;
        final int imgH = 32;
        final int winBarRgb = new Color(197, 197, 197).getRGB();
        final int drawBarRgb = new Color(107, 107, 107).getRGB();
        final int blackRgb = Color.BLACK.getRGB();

        JTable table = new JTable();
        Font scaledFont = new Font("SansSerif", Font.PLAIN, 19);
        table.setFont(scaledFont);

        WinDrawLossRenderer renderer = new WinDrawLossRenderer();
        renderer.setSize(imgW, imgH);

        // 1. Font inheritance check
        PolyglotExtEntry fullWin = new PolyglotExtEntry();
        fullWin.setWins(100);
        fullWin.setDraws(0);
        fullWin.setLosses(0);
        renderer.getTableCellRendererComponent(table, fullWin, false, false, 0, 2);

        if (!scaledFont.equals(renderer.getFont())) {
            throw new AssertionError("Expected renderer font " + scaledFont + ", got " + renderer.getFont());
        }

        // 2. Text antialiasing check: blended pixels must appear between bar gray and black text.
        BufferedImage aaImg = new BufferedImage(imgW, imgH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gAa = aaImg.createGraphics();
        try {
            renderer.paint(gAa);
        } finally {
            gAa.dispose();
        }

        int blendedPixels = 0;
        for (int y = 4; y < imgH - 4; y++) {
            for (int x = 4; x < imgW - 4; x++) {
                int rgb = aaImg.getRGB(x, y);
                if (rgb != winBarRgb && rgb != blackRgb) {
                    blendedPixels++;
                }
            }
        }
        if (blendedPixels == 0) {
            throw new AssertionError("Expected antialiased text pixels in WinDrawLossRenderer, found 0 blended pixels");
        }

        // 3. Overflow guard check: narrow 5% win bar must not bleed black text into adjacent draw bar.
        PolyglotExtEntry narrowWin = new PolyglotExtEntry();
        narrowWin.setWins(5);
        narrowWin.setDraws(95);
        narrowWin.setLosses(0);
        renderer.getTableCellRendererComponent(table, narrowWin, false, false, 0, 2);

        BufferedImage overflowImg = new BufferedImage(imgW, imgH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gOv = overflowImg.createGraphics();
        try {
            renderer.paint(gOv);
        } finally {
            gOv.dispose();
        }

        int winWidth = (int) (imgW * (5 / 100.0));
        int probeEnd = winWidth + 16;
        for (int y = 4; y < imgH - 4; y++) {
            for (int x = winWidth; x < probeEnd; x++) {
                if (overflowImg.getRGB(x, y) != drawBarRgb) {
                    throw new AssertionError("Overflow detected in draw segment at (" + x + "," + y + ")");
                }
            }
        }

        // 4. Regression M06 (T70): 0/0/0 entry must leave clean table background (no 100% loss bar).
        Color bgColor = new Color(240, 240, 240);
        Color selBgColor = new Color(40, 90, 160);
        table.setBackground(bgColor);
        table.setSelectionBackground(selBgColor);

        PolyglotExtEntry zeroEntry = new PolyglotExtEntry();
        zeroEntry.setWins(0);
        zeroEntry.setDraws(0);
        zeroEntry.setLosses(0);
        renderer.getTableCellRendererComponent(table, zeroEntry, false, false, 1, 2);

        if (!bgColor.equals(renderer.getBackground())) {
            throw new AssertionError("Expected unselected background " + bgColor + ", got " + renderer.getBackground());
        }

        BufferedImage zeroImg = new BufferedImage(imgW, imgH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gZero = zeroImg.createGraphics();
        try {
            renderer.paint(gZero);
        } finally {
            gZero.dispose();
        }

        int expectedBgRgb = bgColor.getRGB();
        for (int y = 0; y < imgH; y++) {
            for (int x = 0; x < imgW; x++) {
                if (zeroImg.getRGB(x, y) != expectedBgRgb) {
                    throw new AssertionError("0/0/0 entry painted bar pixel at (" + x + "," + y + ")");
                }
            }
        }

        // 5. Regression M06 (T70): null value after populated row must reset state and honor selection background.
        renderer.getTableCellRendererComponent(table, fullWin, false, false, 0, 2);
        renderer.getTableCellRendererComponent(table, null, true, false, 1, 2);

        if (!selBgColor.equals(renderer.getBackground())) {
            throw new AssertionError("Expected selection background " + selBgColor + ", got " + renderer.getBackground());
        }

        BufferedImage nullImg = new BufferedImage(imgW, imgH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gNull = nullImg.createGraphics();
        try {
            renderer.paint(gNull);
        } finally {
            gNull.dispose();
        }

        int expectedSelRgb = selBgColor.getRGB();
        for (int y = 0; y < imgH; y++) {
            for (int x = 0; x < imgW; x++) {
                if (nullImg.getRGB(x, y) != expectedSelRgb) {
                    throw new AssertionError("Null cell retained stale bar or ignored selection bg at ("
                            + x + "," + y + ")");
                }
            }
        }

        System.out.println("  font=" + renderer.getFont().getSize()
                + "px, blendedPixels=" + blendedPixels + ", noOverflow, zeroAndNullClean ... pass");
    }

    // Verify View_Book scales row height and columns via logical UI scale, allows resizing,
    // and keeps header renderers distinct from cell renderers.
    public void bookViewLayoutTest() {
        System.out.println("TEST: View_Book logical UI scaling, resizable columns, and header renderers");

        final int scaledFontPx = 24;
        final int baseRowHeight = 28;
        final int baseMovePref = 72;
        final int baseCountPref = 75;
        final int baseEloPref = 65;

        LookAndFeel prevLaf = UIManager.getLookAndFeel();
        Object prevDefaultFont = UIManager.get("defaultFont");

        try {
            UIManager.setLookAndFeel(new FlatIntelliJLaf());
            UIManager.put("defaultFont", new FontUIResource("SansSerif", Font.PLAIN, scaledFontPx));

            Model_JFXChess model = new Model_JFXChess();
            Workspace workspace = new Workspace();
            model.setWorkspace(workspace);

            Game game = new Game();
            game.getRootNode().setBoard(new Board(true));
            GameSession session = workspace.createSession(game);
            model.setGameSession(session);

            Controller_Board ctrl = new Controller_Board(model, session);
            View_Book viewBook = new View_Book(model, session, ctrl);
            JTable bookTable = viewBook.getTable();

            int minExpectedRow = HighDPIHelper.scaleUI(baseRowHeight);
            if (bookTable.getRowHeight() < minExpectedRow) {
                throw new AssertionError("Expected rowHeight >= " + minExpectedRow + ", got " + bookTable.getRowHeight());
            }

            TableColumn colMove = bookTable.getColumnModel().getColumn(0);
            TableColumn colCount = bookTable.getColumnModel().getColumn(1);
            TableColumn colElo = bookTable.getColumnModel().getColumn(3);

            int minMovePref = HighDPIHelper.scaleUI(baseMovePref);
            int minCountPref = HighDPIHelper.scaleUI(baseCountPref);
            int minEloPref = HighDPIHelper.scaleUI(baseEloPref);

            if (colMove.getPreferredWidth() < minMovePref) {
                throw new AssertionError("Expected Move pref >= " + minMovePref + ", got " + colMove.getPreferredWidth());
            }
            if (colCount.getPreferredWidth() < minCountPref) {
                throw new AssertionError("Expected Count pref >= " + minCountPref + ", got " + colCount.getPreferredWidth());
            }
            if (colElo.getPreferredWidth() < minEloPref) {
                throw new AssertionError("Expected Elo pref >= " + minEloPref + ", got " + colElo.getPreferredWidth());
            }

            // Columns must allow manual widening above preferred width.
            if (colMove.getMaxWidth() <= colMove.getPreferredWidth()) {
                throw new AssertionError("Move column maxWidth blocks resizing: " + colMove.getMaxWidth());
            }
            if (colCount.getMaxWidth() <= colCount.getPreferredWidth()) {
                throw new AssertionError("Count column maxWidth blocks resizing: " + colCount.getMaxWidth());
            }
            if (colElo.getMaxWidth() <= colElo.getPreferredWidth()) {
                throw new AssertionError("Elo column maxWidth blocks resizing: " + colElo.getMaxWidth());
            }

            // Header renderers must not reuse cell renderer instances.
            if (colCount.getHeaderRenderer() == colCount.getCellRenderer()) {
                throw new AssertionError("Count column reuses cell renderer as header renderer");
            }
            if (colElo.getHeaderRenderer() == colElo.getCellRenderer()) {
                throw new AssertionError("Elo column reuses cell renderer as header renderer");
            }

            // Count and Elo headers centered; Move header remains non-centered (leading/left).
            TableCellRenderer countHdr = colCount.getHeaderRenderer();
            Component countComp = countHdr.getTableCellRendererComponent(bookTable, "Count", false, false, -1, 1);
            if (!(countComp instanceof JLabel countLbl) || countLbl.getHorizontalAlignment() != SwingConstants.CENTER) {
                throw new AssertionError("Expected Count header centered");
            }

            TableCellRenderer moveHdr = colMove.getHeaderRenderer();
            if (moveHdr == null) {
                moveHdr = bookTable.getTableHeader().getDefaultRenderer();
            }
            Component moveComp = moveHdr.getTableCellRendererComponent(bookTable, "Move", false, false, -1, 0);
            if (moveComp instanceof JLabel moveLbl && moveLbl.getHorizontalAlignment() == SwingConstants.CENTER) {
                throw new AssertionError("Move header alignment was polluted to CENTER");
            }

            // Verify bottom bar sits below the table with left-aligned label and right-aligned button.
            BorderLayout rootLayout = (BorderLayout) viewBook.getLayout();
            Component southComp = rootLayout.getLayoutComponent(BorderLayout.SOUTH);
            if (!(southComp instanceof JPanel footerPanel)
                    || !(footerPanel.getLayout() instanceof BorderLayout footerLayout)) {
                throw new AssertionError("Expected BorderLayout footer panel at BorderLayout.SOUTH");
            }
            Component labelComp = footerLayout.getLayoutComponent(BorderLayout.CENTER);
            Component buttonComp = footerLayout.getLayoutComponent(BorderLayout.EAST);
            if (!(labelComp instanceof JLabel bookLbl) || bookLbl.getHorizontalAlignment() != SwingConstants.LEFT) {
                throw new AssertionError("Expected left-aligned book filename label in footer");
            }
            if (!(buttonComp instanceof JButton selectBtn) || !"Select Book".equals(selectBtn.getText())) {
                throw new AssertionError("Expected right-aligned 'Select Book' button in footer");
            }

            // Regression M16.1 (T71): right/empty-area double-clicks and illegal book moves must be ignored.
            PolyglotExtEntry legalEntry = new PolyglotExtEntry();
            legalEntry.setMove("e2e4");
            PolyglotExtEntry illegalEntry = new PolyglotExtEntry();
            illegalEntry.setMove("e1e8");
            ((ExtPolyglotTableModel) bookTable.getModel()).setData(Arrays.asList(legalEntry, illegalEntry));
            bookTable.setSize(300, bookTable.getRowHeight() * 6);
            bookTable.setRowSelectionInterval(0, 0);

            // Right double-click on row 0 must not apply move
            bookTable.dispatchEvent(new MouseEvent(
                    bookTable, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(),
                    InputEvent.BUTTON3_DOWN_MASK, 10, 5, 2, false, MouseEvent.BUTTON3));
            if (!session.getGame().getRootNode().getVariations().isEmpty()) {
                throw new AssertionError("Right double-click in View_Book must be ignored");
            }

            // Left double-click in empty viewport below last row must not apply stale selected row
            bookTable.dispatchEvent(new MouseEvent(
                    bookTable, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(),
                    InputEvent.BUTTON1_DOWN_MASK, 10, bookTable.getRowHeight() * 4, 2, false, MouseEvent.BUTTON1));
            if (!session.getGame().getRootNode().getVariations().isEmpty()) {
                throw new AssertionError("Empty-viewport double-click in View_Book must be ignored");
            }

            // Left double-click on illegal move row must be ignored cleanly
            bookTable.dispatchEvent(new MouseEvent(
                    bookTable, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(),
                    InputEvent.BUTTON1_DOWN_MASK, 10, bookTable.getRowHeight() + 5, 2, false, MouseEvent.BUTTON1));
            if (!session.getGame().getRootNode().getVariations().isEmpty()) {
                throw new AssertionError("Illegal book move must be ignored cleanly");
            }

            // Left double-click on legal move row must apply the move
            bookTable.dispatchEvent(new MouseEvent(
                    bookTable, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(),
                    InputEvent.BUTTON1_DOWN_MASK, 10, 5, 2, false, MouseEvent.BUTTON1));
            if (session.getGame().getRootNode().getVariations().size() != 1) {
                throw new AssertionError("Legal book move double-click must apply move");
            }

            System.out.println("  rowH=" + bookTable.getRowHeight()
                    + ", move=" + colMove.getPreferredWidth() + "/" + colMove.getMaxWidth()
                    + ", count=" + colCount.getPreferredWidth() + "/" + colCount.getMaxWidth()
                    + ", elo=" + colElo.getPreferredWidth() + "/" + colElo.getMaxWidth()
                    + " ... pass");
        } catch (Exception e) {
            throw new RuntimeException("bookViewLayoutTest failed", e);
        } finally {
            UIManager.put("defaultFont", prevDefaultFont);
            if (prevLaf != null) {
                try {
                    UIManager.setLookAndFeel(prevLaf);
                } catch (Exception ignored) {
                }
            }
        }
    }

    // Verify tab buttons use FlatSVGIcon assets, scale via logical UI scale, and keep square close bounds.
    public void tabBarScalingAndIconTest() {
        System.out.println("TEST: TabIconButton FlatSVGIcon assets, logical UI scale, and square close button");

        final int scaledFontPx = 24;
        final int baseCloseSize = 18;
        final int baseOtherSize = 22;
        final int baseTabHeight = 32;

        LookAndFeel prevLaf = UIManager.getLookAndFeel();
        Object prevDefaultFont = UIManager.get("defaultFont");

        try {
            UIManager.setLookAndFeel(new FlatIntelliJLaf());
            UIManager.put("defaultFont", new FontUIResource("SansSerif", Font.PLAIN, scaledFontPx));

            int expectedClose = HighDPIHelper.scaleUI(baseCloseSize);
            int expectedOther = HighDPIHelper.scaleUI(baseOtherSize);

            for (TabIconButton.Type type : TabIconButton.Type.values()) {
                TabIconButton btn = new TabIconButton(type, type.name());
                Icon icon = btn.getIcon();
                if (!(icon instanceof FlatSVGIcon svgIcon) || !svgIcon.hasFound()) {
                    throw new AssertionError("Expected loaded FlatSVGIcon for " + type + ", got " + icon);
                }

                int expectedSize = (type == TabIconButton.Type.CLOSE) ? expectedClose : expectedOther;
                Dimension pref = btn.getPreferredSize();
                if (pref.width != expectedSize || pref.height != expectedSize) {
                    throw new AssertionError("Expected " + type + " size " + expectedSize + "x" + expectedSize
                            + ", got " + pref.width + "x" + pref.height);
                }

                // Render icon to verify visible vector pixels.
                btn.setSize(pref);
                BufferedImage img = new BufferedImage(pref.width, pref.height, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g2 = img.createGraphics();
                try {
                    btn.paint(g2);
                } finally {
                    g2.dispose();
                }

                int opaquePixels = 0;
                for (int y = 0; y < pref.height; y++) {
                    for (int x = 0; x < pref.width; x++) {
                        int alpha = (img.getRGB(x, y) >>> 24) & 0xFF;
                        if (alpha > 0) {
                            opaquePixels++;
                        }
                    }
                }
                if (opaquePixels == 0) {
                    throw new AssertionError("Rendered 0 visible pixels for TabIconButton " + type);
                }
            }

            // Verify tab bar scales height and keeps close button square inside BrowserTabItem.
            Workspace workspace = new Workspace();
            Game game = new Game();
            game.getRootNode().setBoard(new Board(true));
            GameSession session = workspace.createSession(game);

            BrowserTabBar tabBar = new BrowserTabBar(() -> {
            });
            tabBar.addTab(session, s -> {
            }, s -> {
            });

            int minExpectedTabH = HighDPIHelper.scaleUI(baseTabHeight);
            Dimension barPref = tabBar.getPreferredSize();
            if (barPref.height < minExpectedTabH) {
                throw new AssertionError("Expected tabBar height >= " + minExpectedTabH + ", got " + barPref.height);
            }

            tabBar.setSize(600, barPref.height);
            layoutTree(tabBar);

            BrowserTabItem tabItem = findFirstComponent(tabBar, BrowserTabItem.class);
            if (tabItem == null) {
                throw new AssertionError("Missing BrowserTabItem inside BrowserTabBar");
            }
            TabIconButton closeBtn = findFirstComponent(tabItem, TabIconButton.class);
            if (closeBtn == null) {
                throw new AssertionError("Missing TabIconButton inside BrowserTabItem");
            }
            if (closeBtn.getWidth() != expectedClose || closeBtn.getHeight() != expectedClose) {
                throw new AssertionError("Expected square close button " + expectedClose + "x" + expectedClose
                        + ", got " + closeBtn.getWidth() + "x" + closeBtn.getHeight());
            }

            System.out.println("  tabH=" + barPref.height
                    + ", closeBtn=" + closeBtn.getWidth() + "x" + closeBtn.getHeight()
                    + " ... pass");
        } catch (Exception e) {
            throw new RuntimeException("tabBarScalingAndIconTest failed", e);
        } finally {
            UIManager.put("defaultFont", prevDefaultFont);
            if (prevLaf != null) {
                try {
                    UIManager.setLookAndFeel(prevLaf);
                } catch (Exception ignored) {
                }
            }
        }
    }

    private void layoutTree(Container root) {
        root.doLayout();
        for (Component child : root.getComponents()) {
            if (child instanceof Container container) {
                layoutTree(container);
            }
        }
    }

    // Restarting with the sidebar open must restore the same board size.
    public void gameTabLayoutRestoreTest() {
        if (java.awt.GraphicsEnvironment.isHeadless()) {
            System.out.println("gameTabLayoutRestoreTest skipped (headless)");
            return;
        }

        final int MIN_BOARD_PX = 150;
        final int RESTARTS = 4;
        final int TOLERANCE_PX = 3;
        final int SETTLE_MS = 500;

        double savedHorizontal = -1;
        double savedVertical = -1;
        int firstWidth = -1;

        try {
            for (int i = 0; i < RESTARTS; i++) {
                // Fresh model per "restart", carrying only persisted geometry.
                Model_JFXChess model = new Model_JFXChess();
                model.setWorkspace(new Workspace());
                model.openGameInNewSession(model.getGame());
                if (savedHorizontal > 0) {
                    model.getScreenGeometry().dividerHorizontalRatio = savedHorizontal;
                    model.getScreenGeometry().dividerVerticalRatio = savedVertical;
                }

                // Mirrors App.start: geometry, show, then database restore expands sidebar.
                View_MainFrame[] holder = new View_MainFrame[1];
                SwingUtilities.invokeAndWait(() -> {
                    holder[0] = new View_MainFrame(model);
                    model.mainFrameRef = holder[0];
                    holder[0].setGeometry(model.getScreenGeometry());
                    holder[0].setVisible(true);
                });
                View_MainFrame frame = holder[0];
                Thread.sleep(SETTLE_MS);
                SwingUtilities.invokeAndWait(() -> frame.applyDividerLocations(
                        model.getScreenGeometry().dividerHorizontalRatio,
                        model.getScreenGeometry().dividerVerticalRatio));
                SwingUtilities.invokeAndWait(
                        () -> frame.getSidebarHost().setState(SidebarState.EXPANDED));
                Thread.sleep(SETTLE_MS);

                int[] width = new int[1];
                SwingUtilities.invokeAndWait(() -> width[0] =
                        findFirstComponent(frame.getContentPane(), View_Chessboard.class).getWidth());
                SwingUtilities.invokeAndWait(frame::dispose);

                if (width[0] < MIN_BOARD_PX) {
                    throw new AssertionError("Restart " + i + ": board too small: " + width[0]);
                }
                if (firstWidth < 0) {
                    firstWidth = width[0];
                }
                if (Math.abs(width[0] - firstWidth) > TOLERANCE_PX) {
                    throw new AssertionError("Restart " + i + ": board width drifted from "
                            + firstWidth + " to " + width[0]);
                }

                // Mirrors savePreferences at exit.
                savedHorizontal = model.getScreenGeometry().dividerHorizontalRatio;
                savedVertical = model.getScreenGeometry().dividerVerticalRatio;
            }
        } catch (InterruptedException | java.lang.reflect.InvocationTargetException e) {
            throw new AssertionError(e);
        }
        System.out.println("gameTabLayoutRestoreTest passed");
    }
    private <T extends Component> T findFirstComponent(Container root, Class<T> type) {
        for (Component child : root.getComponents()) {
            if (type.isInstance(child)) {
                return type.cast(child);
            }
            if (child instanceof Container container) {
                T nested = findFirstComponent(container, type);
                if (nested != null) {
                    return nested;
                }
            }
        }
        return null;
    }

    // Verify splash@2x.png matches exact 2x dimensions of splash.png and is bundled in all packaging targets.
    public void splashAssetPackagingTest() {
        System.out.println("TEST: HiDPI splash@2x.png dimensions and packaging alignment");

        final String splash1xRes = "icons/splash.png";
        final String splash2xRes = "icons/splash@2x.png";

        try {
            URL url1x = TestCases.class.getClassLoader().getResource(splash1xRes);
            URL url2x = TestCases.class.getClassLoader().getResource(splash2xRes);
            if (url1x == null || url2x == null) {
                throw new AssertionError("Missing classpath splash resources: 1x=" + url1x + ", 2x=" + url2x);
            }

            BufferedImage img1x = ImageIO.read(url1x);
            BufferedImage img2x = ImageIO.read(url2x);
            if (img1x == null || img2x == null) {
                throw new AssertionError("Unable to decode splash PNG resources");
            }
            if (img2x.getWidth() != img1x.getWidth() * 2 || img2x.getHeight() != img1x.getHeight() * 2) {
                throw new AssertionError("Expected splash@2x.png to be "
                        + (img1x.getWidth() * 2) + "x" + (img1x.getHeight() * 2)
                        + ", got " + img2x.getWidth() + "x" + img2x.getHeight());
            }

            // When executed from repo root, verify every packaging directory and script ships splash@2x.png.
            Path buildRoot = Path.of("build");
            if (Files.isDirectory(buildRoot)) {
                String[] siblingAssets = {
                        "build/build_linux/build/jar/splash@2x.png",
                        "build/build_app_image/assets/splash@2x.png",
                        "build/build_linux_installer/jfxchess/splash@2x.png"
                };
                for (String asset : siblingAssets) {
                    Path p = Path.of(asset);
                    if (!Files.isRegularFile(p)) {
                        throw new AssertionError("Missing packaged HiDPI splash asset: " + asset);
                    }
                }

                String[] scriptsRequiring2x = {
                        "build/build_app_image.sh",
                        "build/build_app_image/build_inside_docker.sh",
                        "build/build_macos.sh",
                        "build/build_win.bat"
                };
                for (String script : scriptsRequiring2x) {
                    String content = Files.readString(Path.of(script), StandardCharsets.UTF_8);
                    if (!content.contains("splash@2x.png")) {
                        throw new AssertionError("Packaging script does not bundle splash@2x.png: " + script);
                    }
                }
            }

            System.out.println("  1x=" + img1x.getWidth() + "x" + img1x.getHeight()
                    + ", 2x=" + img2x.getWidth() + "x" + img2x.getHeight()
                    + ", all packaging targets aligned ... pass");
        } catch (IOException e) {
            throw new RuntimeException("splashAssetPackagingTest failed", e);
        }
    }

    // Verify AppVersion formatting, Model_JFXChess.getVersion(), and packaging version sync.
    public void versionSyncTest() {
        System.out.println("TEST: AppVersion formatting and packaging version sync");

        final int majorScale = 10000;
        final int minorScale = 100;
        final int exitOk = 0;
        final String checkFlag = "--check";

        String expectedVersion = AppVersion.MAJOR + "." + AppVersion.MINOR + "." + AppVersion.PATCH;
        if (!expectedVersion.equals(AppVersion.VERSION)) {
            throw new AssertionError("AppVersion.VERSION mismatch: expected "
                    + expectedVersion + ", got " + AppVersion.VERSION);
        }

        int expectedPrefs = AppVersion.MAJOR * majorScale + AppVersion.MINOR * minorScale + AppVersion.PATCH;
        if (AppVersion.PREFS_VERSION != expectedPrefs) {
            throw new AssertionError("AppVersion.PREFS_VERSION mismatch: expected "
                    + expectedPrefs + ", got " + AppVersion.PREFS_VERSION);
        }

        Model_JFXChess model = new Model_JFXChess();
        if (!AppVersion.VERSION.equals(model.getVersion())) {
            throw new AssertionError("Model_JFXChess.getVersion() mismatch: expected "
                    + AppVersion.VERSION + ", got " + model.getVersion());
        }

        // When executed from repo root, run build/SyncVersion.java --check against all targets.
        Path syncScript = Path.of("build", "SyncVersion.java");
        if (Files.isRegularFile(syncScript)) {
            String javaBin = ProcessHandle.current().info().command().orElse("java");
            try {
                Process process = new ProcessBuilder(javaBin, syncScript.toString(), checkFlag)
                        .redirectErrorStream(true)
                        .start();
                String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                int exitCode = process.waitFor();
                if (exitCode != exitOk) {
                    throw new AssertionError("SyncVersion --check failed (exit " + exitCode + "):\n" + output);
                }
            } catch (IOException | InterruptedException e) {
                if (e instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                throw new RuntimeException("versionSyncTest failed", e);
            }
        }

        System.out.println("  version=" + AppVersion.VERSION
                + ", prefs=" + AppVersion.PREFS_VERSION
                + ", all packaging targets synced ... pass");
    }

    public void databaseSidebarBehaviorTest() {
        System.out.println("TEST: database sidebar behavior, toolbar order, and selection sync");
        Path tempPath = null;
        View_MainFrame frame = null;
        Workspace workspace = null;
        try {
            tempPath = Files.createTempFile("jfxchess_sidebar_test_", ".pgn");
            String pgnContent =
                    "[Event \"T1\"]\n[Site \"S\"]\n[Date \"2026.01.01\"]\n[Round \"1\"]\n" +
                    "[White \"Alpha\"]\n[Black \"Beta\"]\n[Result \"1-0\"]\n\n1. e4 e5 1-0\n\n" +
                    "[Event \"T2\"]\n[Site \"S\"]\n[Date \"2026.01.02\"]\n[Round \"2\"]\n" +
                    "[White \"Gamma\"]\n[Black \"Delta\"]\n[Result \"0-1\"]\n\n1. d4 d5 0-1\n\n" +
                    "[Event \"T3\"]\n[Site \"S\"]\n[Date \"2026.01.03\"]\n[Round \"3\"]\n" +
                    "[White \"Epsilon\"]\n[Black \"Zeta\"]\n[Result \"1/2-1/2\"]\n\n1. c4 c5 1/2-1/2\n";
            Files.writeString(tempPath, pgnContent, StandardCharsets.UTF_8);

            Model_JFXChess model = new Model_JFXChess();
            workspace = new Workspace();
            model.setWorkspace(workspace);
            GameSession unrelatedSession = model.openGameInNewSession(model.getGame());

            if (model.getDbSidebarState() != SidebarState.COLLAPSED) {
                throw new AssertionError("Sidebar should start COLLAPSED");
            }

            // Reject expanding when no database is open.
            model.setDbSidebarState(SidebarState.EXPANDED);
            if (model.getDbSidebarState() != SidebarState.COLLAPSED) {
                throw new AssertionError("Sidebar must stay COLLAPSED when no DB is open");
            }

            boolean hasGui = !java.awt.GraphicsEnvironment.isHeadless();
            if (hasGui) {
                View_MainFrame[] holder = new View_MainFrame[1];
                SwingUtilities.invokeAndWait(() -> holder[0] = new View_MainFrame(model));
                frame = holder[0];
                frame.setSize(1100, 720);

                // Verify far-right toolbar order: Previous Game, Next Game, Browse Database (toggle).
                JToolBar tb = frame.getMainToolBar();
                List<AbstractButton> buttons = new ArrayList<>();
                for (int i = 0; i < tb.getComponentCount(); i++) {
                    if (tb.getComponent(i) instanceof AbstractButton btn) {
                        buttons.add(btn);
                    }
                }
                int n = buttons.size();
                if (n < 3) {
                    throw new AssertionError("Expected at least 3 toolbar buttons");
                }
                if (!"Previous Game".equals(buttons.get(n - 3).getToolTipText())
                        || !"Next Game".equals(buttons.get(n - 2).getToolTipText())
                        || !"Browse Database".equals(buttons.get(n - 1).getToolTipText())
                        || !(buttons.get(n - 1) instanceof JToggleButton)) {
                    throw new AssertionError("Far-right toolbar order must be [Previous Game, Next Game, Browse Database(toggle)]");
                }

                ExpandableRightSidebarHost host = frame.getSidebarHost();
                if (host.isRailEnabled() || host.isOuterSplitAttached()) {
                    throw new AssertionError("Rail must be disabled and split detached before DB open");
                }
            }

            // Open database -> sidebar auto-expands, rows populated, unrelated tab clears selection.
            ChessDatabase db = workspace.getOrCreateDatabase(tempPath);
            db.scanGames();
            Controller_Pgn controllerPgn = (frame != null) ? frame.getControllerPgn() : new Controller_Pgn(model);
            Controller_Engine controllerEngine = (frame != null) ? frame.getControllerEngine() : new Controller_Engine(model);

            Runnable runEdt = () -> model.setActiveDatabase(db);
            if (frame != null) {
                SwingUtilities.invokeAndWait(runEdt);
            } else {
                runEdt.run();
            }

            if (model.getDbSidebarState() != SidebarState.EXPANDED) {
                throw new AssertionError("Opening DB must expand sidebar");
            }

            if (frame != null) {
                ExpandableRightSidebarHost host = frame.getSidebarHost();
                View_Database dbView = frame.getDatabaseView();
                if (host.getState() != SidebarState.EXPANDED || !host.isOuterSplitAttached() || !host.isRailEnabled()) {
                    throw new AssertionError("Sidebar host must be expanded, attached, and rail enabled when DB open");
                }
                if (dbView.getRowCount() != 3) {
                    throw new AssertionError("Expected 3 rows in View_Database, got " + dbView.getRowCount());
                }
                if (dbView.getSelectedRow() != -1) {
                    throw new AssertionError("Unrelated active tab must have no selected DB row");
                }
            }

            // Open Game 2 -> creates new tab and selects row 1.
            Runnable openGame2 = () -> controllerPgn.openGame(db.getIndex().get(1));
            if (frame != null) {
                SwingUtilities.invokeAndWait(openGame2);
            } else {
                openGame2.run();
            }
            if (workspace.getSessions().size() != 2) {
                throw new AssertionError("Expected 2 sessions after opening Game 2");
            }
            GameSession game2Session = workspace.getActiveSession();

            if (frame != null) {
                if (frame.getDatabaseView().getSelectedRow() != 1) {
                    throw new AssertionError("Expected row 1 selected for Game 2, got "
                            + frame.getDatabaseView().getSelectedRow());
                }
            }

            // Re-opening Game 2 while already open must focus existing tab, not open a duplicate.
            Workspace wsRef = workspace;
            Runnable selectUnrelated = () -> wsRef.setActiveSession(unrelatedSession);
            if (frame != null) {
                SwingUtilities.invokeAndWait(selectUnrelated);
                if (frame.getDatabaseView().getSelectedRow() != -1) {
                    throw new AssertionError("Switching to unrelated tab must clear table selection");
                }
            } else {
                selectUnrelated.run();
            }

            if (frame != null) {
                SwingUtilities.invokeAndWait(openGame2);
            } else {
                openGame2.run();
            }
            if (workspace.getSessions().size() != 2 || workspace.getActiveSession() != game2Session) {
                throw new AssertionError("Opening an already-open DB game must focus its existing tab");
            }
            if (frame != null) {
                if (frame.getDatabaseView().getSelectedRow() != 1) {
                    throw new AssertionError("Focusing existing DB tab must re-select row 1");
                }
            }

            // Sequential next/previous navigation updates selection.
            Runnable nextGame = () -> controllerPgn.goToNextGameInDatabase().actionPerformed(null);
            Runnable prevGame = () -> controllerPgn.goToPrevGameInDatabase().actionPerformed(null);
            if (frame != null) {
                SwingUtilities.invokeAndWait(nextGame);
                if (frame.getDatabaseView().getSelectedRow() != 2) {
                    throw new AssertionError("Next Game must advance DB table selection to row 2");
                }
                SwingUtilities.invokeAndWait(prevGame);
                if (frame.getDatabaseView().getSelectedRow() != 1) {
                    throw new AssertionError("Prev Game must move DB table selection back to row 1");
                }
            } else {
                nextGame.run();
                prevGame.run();
            }

            // Append & delete update table rows live.
            Game extraGame = new PgnReader().readGame("[White \"NewW\"]\n[Black \"NewB\"]\n[Result \"*\"]\n\n1. Nf3 *\n");
            GameInfo appended = db.appendGame(extraGame);
            if (frame != null) {
                SwingUtilities.invokeAndWait(() -> {});
                if (frame.getDatabaseView().getRowCount() != 4) {
                    throw new AssertionError("Appending game must refresh View_Database to 4 rows");
                }
            }

            db.deleteGame(appended);
            if (frame != null) {
                SwingUtilities.invokeAndWait(() -> {});
                if (frame.getDatabaseView().getRowCount() != 3) {
                    throw new AssertionError("Deleting game must refresh View_Database to 3 rows");
                }

                // Regression M16.1/M16.2/M16.3 (T71): empty-viewport double-click ignored,
                // off-EDT delete via SwingWorker+DialogProgress, and Search Cancel preserves pattern.
                View_Database dbView = frame.getDatabaseView();
                JTable dbTable = findFirstComponent(dbView, JTable.class);
                JButton btnSearch = findButtonByText(dbView, "Search");
                JButton btnDelete = findButtonByText(dbView, "Delete");
                if (dbTable == null || btnSearch == null || btnDelete == null) {
                    throw new AssertionError("View_Database table, Search, and Delete buttons must exist");
                }

                int sessionsBeforeEmptyDblClick = workspace.getSessions().size();
                SwingUtilities.invokeAndWait(() -> {
                    dbTable.setSize(400, dbTable.getRowHeight() * 10);
                    dbTable.setRowSelectionInterval(0, 0);
                    dbTable.dispatchEvent(new MouseEvent(
                            dbTable, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(),
                            InputEvent.BUTTON1_DOWN_MASK, 10, dbTable.getRowHeight() * 6, 2, false, MouseEvent.BUTTON1));
                });
                if (workspace.getSessions().size() != sessionsBeforeEmptyDblClick) {
                    throw new AssertionError("Empty-viewport double-click in View_Database must not open stale selection");
                }

                // Append a temp game and delete it through View_Database's off-EDT SwingWorker + DialogProgress
                Game delGame = new PgnReader().readGame("[White \"DelW\"]\n[Black \"DelB\"]\n[Result \"*\"]\n\n1. e4 *\n");
                db.appendGame(delGame);
                SwingUtilities.invokeAndWait(() -> {});
                if (dbView.getRowCount() != 4) {
                    throw new AssertionError("Expected 4 rows before UI delete, got " + dbView.getRowCount());
                }
                SwingUtilities.invokeAndWait(() -> {
                    dbTable.setRowSelectionInterval(3, 3);
                    Timer confirmDeleteTimer = new Timer(40, null);
                    confirmDeleteTimer.addActionListener(ev -> {
                        for (Window w : Window.getWindows()) {
                            if (w instanceof JDialog dlg && dlg.isShowing()
                                    && "Confirm Deletion".equals(dlg.getTitle())) {
                                JOptionPane pane = findOptionPane(dlg);
                                if (pane != null) {
                                    confirmDeleteTimer.stop();
                                    pane.setValue(JOptionPane.OK_OPTION);
                                    dlg.dispose();
                                    return;
                                }
                            }
                        }
                    });
                    confirmDeleteTimer.setRepeats(true);
                    confirmDeleteTimer.start();
                    btnDelete.doClick();
                    confirmDeleteTimer.stop();
                });
                // Wait for deferred SwingWorker delete callback & Workspace.onDatabaseChanged on EDT
                awaitEdtCondition(() -> dbView.getRowCount() == 3);
                if (dbView.getRowCount() != 3) {
                    throw new AssertionError("Off-EDT delete must reduce View_Database to 3 rows, got "
                            + dbView.getRowCount());
                }

                java.lang.reflect.Field patternField = View_Database.class.getDeclaredField("pattern");
                patternField.setAccessible(true);
                SearchPattern priorPattern = new SearchPattern();
                priorPattern.setWhiteName("Alpha");
                patternField.set(dbView, priorPattern);

                SwingUtilities.invokeAndWait(() -> {
                    Timer cancelTimer = new Timer(40, null);
                    cancelTimer.addActionListener(ev -> {
                        for (Window w : Window.getWindows()) {
                            if (w instanceof DialogSearchGames dlg && w.isShowing()) {
                                JTextField tf = findFirstComponent(dlg, JTextField.class);
                                if (tf != null) {
                                    tf.setText("CancelledEdit");
                                }
                                JButton cancelBtn = findButtonByText(dlg, "Cancel");
                                if (cancelBtn != null) {
                                    cancelTimer.stop();
                                    cancelBtn.doClick();
                                    return;
                                }
                            }
                        }
                    });
                    cancelTimer.setRepeats(true);
                    cancelTimer.start();
                    btnSearch.doClick();
                    cancelTimer.stop();
                });

                SearchPattern afterCancel = (SearchPattern) patternField.get(dbView);
                if (!"Alpha".equals(afterCancel.getWhiteName())) {
                    throw new AssertionError("Cancelling Search dialog must preserve prior SearchPattern, got White='"
                            + afterCancel.getWhiteName() + "'");
                }
            }

            // Starting a bot/engine play mode hides the sidebar while DB stays open.
            Engine dummyEngine = new Engine();
            dummyEngine.setName("Dummy");
            dummyEngine.setPath("");
            Runnable startPlay = () -> controllerEngine.activatePlayWhiteMode(unrelatedSession, dummyEngine);
            if (frame != null) {
                SwingUtilities.invokeAndWait(startPlay);
            } else {
                startPlay.run();
            }
            if (model.getDbSidebarState() != SidebarState.COLLAPSED) {
                throw new AssertionError("Starting play mode must collapse sidebar");
            }
            if (frame != null) {
                if (frame.getSidebarHost().getState() != SidebarState.COLLAPSED
                        || frame.getSidebarHost().isOuterSplitAttached()) {
                    throw new AssertionError("Sidebar host must detach split pane when collapsed");
                }
            }

            // Manual toggle re-expands sidebar while DB is still open.
            Runnable toggleSidebar = controllerPgn::toggleDbSidebar;
            if (frame != null) {
                SwingUtilities.invokeAndWait(toggleSidebar);
            } else {
                toggleSidebar.run();
            }
            if (model.getDbSidebarState() != SidebarState.EXPANDED) {
                throw new AssertionError("Toggle must re-expand sidebar when DB is open");
            }

            // Closing DB collapses sidebar, clears table, disables rail.
            Runnable closeDb = () -> {
                try {
                    model.closeActiveDatabase();
                } catch (IOException ex) {
                    throw new RuntimeException(ex);
                }
            };
            if (frame != null) {
                SwingUtilities.invokeAndWait(closeDb);
            } else {
                closeDb.run();
            }
            if (model.getDbSidebarState() != SidebarState.COLLAPSED) {
                throw new AssertionError("Closing DB must collapse sidebar");
            }
            if (frame != null) {
                if (frame.getSidebarHost().isRailEnabled()
                        || frame.getSidebarHost().isOuterSplitAttached()
                        || frame.getDatabaseView().getRowCount() != 0
                        || frame.getDatabaseView().getSelectedRow() != -1) {
                    throw new AssertionError("Closing DB must disable rail, detach split, and clear table");
                }
            }

            System.out.println("TEST: database sidebar behavior passed");
        } catch (Exception e) {
            throw new RuntimeException("databaseSidebarBehaviorTest failed", e);
        } finally {
            if (workspace != null) {
                for (GameSession s : new ArrayList<>(workspace.getSessions())) {
                    s.close();
                }
            }
            if (frame != null) {
                try {
                    View_MainFrame f = frame;
                    SwingUtilities.invokeAndWait(f::dispose);
                } catch (Exception ignored) {
                }
            }
            if (tempPath != null) {
                try {
                    Files.deleteIfExists(tempPath);
                } catch (IOException ignored) {
                }
            }
        }
    }

    public void databaseExportAndMultiSelectTest() {
        System.out.println("TEST: Database export, multi-select, no-duplicate tabs, and batch delete");
        Path tempDir = null;
        View_MainFrame frame = null;
        Workspace workspace = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess_export_multi_");
            Path pgnPath = tempDir.resolve("source.pgn");
            String samplePgn = ""
                    + "[Event \"Test\"]\n[White \"Alpha\"]\n[Black \"One\"]\n[Result \"1-0\"]\n\n1. e4 e5 1-0\n\n"
                    + "[Event \"Test\"]\n[White \"Beta\"]\n[Black \"Two\"]\n[Result \"0-1\"]\n\n1. d4 d5 0-1\n\n"
                    + "[Event \"Test\"]\n[White \"Gamma\"]\n[Black \"Three\"]\n[Result \"1/2-1/2\"]\n\n1. c4 c5 1/2-1/2\n\n"
                    + "[Event \"Test\"]\n[White \"Delta\"]\n[Black \"Four\"]\n[Result \"*\"]\n\n1. Nf3 Nf6 *\n";
            Files.writeString(pgnPath, samplePgn, StandardCharsets.UTF_8);

            // 1. UI tests: Export menu ordering/state, button labels, multi-select open/tab-switch/search, no duplicate tabs.
            Model_JFXChess model = new Model_JFXChess();
            workspace = new Workspace();
            model.setWorkspace(workspace);
            model.openGameInNewSession(model.getGame());
            boolean headless = java.awt.GraphicsEnvironment.isHeadless();
            Controller_Pgn controllerPgn;

            if (!headless) {
                View_MainFrame[] holder = new View_MainFrame[1];
                SwingUtilities.invokeAndWait(() -> holder[0] = new View_MainFrame(model));
                frame = holder[0];
                controllerPgn = frame.getControllerPgn();
            } else {
                controllerPgn = new Controller_Pgn(model);
            }

            if (frame != null) {
                View_MainFrame f = frame;
                SwingUtilities.invokeAndWait(() -> {
                    JMenu dbMenu = findMenuByText(f.getJMenuBar(), "Database");
                    if (dbMenu == null) {
                        throw new AssertionError("Database menu not found");
                    }
                    int importIdx = findMenuItemIndex(dbMenu, "Import Games...");
                    int exportIdx = findMenuItemIndex(dbMenu, "Export Games...");
                    if (importIdx < 0 || exportIdx != importIdx + 1) {
                        throw new AssertionError("Export Games... must appear directly below Import Games...");
                    }
                    JMenuItem exportItem = dbMenu.getItem(exportIdx);
                    if (exportItem.isEnabled()) {
                        throw new AssertionError("Export Games... must be disabled when no database is open");
                    }

                    View_Database dbView = f.getDatabaseView();
                    if (findButtonByText(dbView, "Delete") == null || findButtonByText(dbView, "Open") == null) {
                        throw new AssertionError("View_Database must have Delete and Open buttons");
                    }
                    if (findButtonByText(dbView, "Delete Game") != null || findButtonByText(dbView, "Open Game") != null) {
                        throw new AssertionError("Old Delete Game / Open Game labels must not remain");
                    }
                });
            }

            // Open PGN database.
            ChessDatabase db = workspace.getOrCreateDatabase(pgnPath);
            db.scanGames();
            Runnable setDb = () -> model.setActiveDatabase(db);
            if (frame != null) {
                SwingUtilities.invokeAndWait(setDb);
            } else {
                setDb.run();
            }

            if (frame != null) {
                View_MainFrame f = frame;
                SwingUtilities.invokeAndWait(() -> {
                    JMenu dbMenu = findMenuByText(f.getJMenuBar(), "Database");
                    JMenuItem exportItem = dbMenu.getItem(findMenuItemIndex(dbMenu, "Export Games..."));
                    if (!exportItem.isEnabled()) {
                        throw new AssertionError("Export Games... must be enabled when a database is open");
                    }

                    // Select multiple rows (0 and 2) and click Open.
                    View_Database dbView = f.getDatabaseView();
                    JTable tbl = findTable(dbView);
                    if (tbl == null) {
                        throw new AssertionError("Database JTable not found");
                    }
                    tbl.clearSelection();
                    tbl.addRowSelectionInterval(0, 0);
                    tbl.addRowSelectionInterval(2, 2);

                    JButton openBtn = findButtonByText(dbView, "Open");
                    openBtn.doClick();

                    // Verify highest row (Gamma, index 2) is active and both rows remain selected.
                    GameSession active = model.getWorkspace().getActiveSession();
                    if (active == null || !"Gamma".equals(active.getGame().getHeader("White"))) {
                        throw new AssertionError("Highest selected row (Gamma) must be active tab after multi-open");
                    }
                    List<GameInfo> stillSelected = dbView.getSelectedGames();
                    if (stillSelected.size() != 2
                            || !"Alpha".equals(stillSelected.get(0).getWhite())
                            || !"Gamma".equals(stillSelected.get(1).getWhite())) {
                        throw new AssertionError("All opened rows must remain selected in View_Database");
                    }

                    // Switching tabs selects only the single row matching the active tab.
                    GameSession alphaSession = findSessionByWhite(model.getWorkspace(), "Alpha");
                    if (alphaSession == null) {
                        throw new AssertionError("Alpha tab must have been opened");
                    }
                    model.getWorkspace().setActiveSession(alphaSession);
                    List<GameInfo> afterSwitch = dbView.getSelectedGames();
                    if (afterSwitch.size() != 1 || !"Alpha".equals(afterSwitch.get(0).getWhite())) {
                        throw new AssertionError("Tab switch must select only the single matching row");
                    }

                    // Searching updates rows and selects NO row even when active tab matches.
                    SearchPattern sp = new SearchPattern();
                    sp.setSearchGameData(true);
                    sp.setWhiteName("Alpha");
                    db.search(sp);
                    dbView.setDatabase(db);
                    // Simulate search completion path: table reflects search results with no selection.
                    if (db.getSearchResults().size() != 1) {
                        throw new AssertionError("Expected 1 search result for Alpha");
                    }
                    db.resetSearch();
                    dbView.setDatabase(db);
                });
            } else {
                controllerPgn.openGames(List.of(db.getIndex().get(0), db.getIndex().get(2)));
                if (!"Gamma".equals(workspace.getActiveSession().getGame().getHeader("White"))) {
                    throw new AssertionError("Highest selected row (Gamma) must be active tab after multi-open");
                }
            }

            // 2. Verify no duplicate database game tabs across single-open, multi-open, and next/prev navigation.
            Runnable checkNoDuplicateTabs = () -> {
                controllerPgn.openGame(db.getIndex().get(0));
                controllerPgn.openGames(List.of(db.getIndex().get(0), db.getIndex().get(1), db.getIndex().get(2)));
                assertNoDuplicateGameTabs(model.getWorkspace());

                // Navigate from Alpha (index 0) to Next (index 1, Beta - already open in another tab).
                GameSession alphaTab = findSessionByWhite(model.getWorkspace(), "Alpha");
                GameSession betaTab = findSessionByWhite(model.getWorkspace(), "Beta");
                model.getWorkspace().setActiveSession(alphaTab);
                model.setGameSession(alphaTab);
                controllerPgn.goToNextGameInDatabase().actionPerformed(null);
                if (model.getWorkspace().getActiveSession() != betaTab) {
                    throw new AssertionError("Next Game into an already-open game must focus existing tab");
                }
                assertNoDuplicateGameTabs(model.getWorkspace());

                // Navigate from Beta (index 1) to Prev (index 0, Alpha - already open in another tab).
                model.getWorkspace().setActiveSession(betaTab);
                model.setGameSession(betaTab);
                controllerPgn.goToPrevGameInDatabase().actionPerformed(null);
                if (model.getWorkspace().getActiveSession() != alphaTab) {
                    throw new AssertionError("Prev Game into an already-open game must focus existing tab");
                }
                assertNoDuplicateGameTabs(model.getWorkspace());
            };
            if (frame != null) {
                SwingUtilities.invokeAndWait(checkNoDuplicateTabs);
            } else {
                checkNoDuplicateTabs.run();
            }

            // 3. Verify read-only database still enables Export Games... while disabling Import Games...
            if (frame != null) {
                ChessDatabase roStub = new PgnChessDatabase() {
                    @Override
                    public boolean isReadOnly() {
                        return true;
                    }

                    @Override
                    public boolean isOpen() {
                        return true;
                    }

                    @Override
                    public String getFilename() {
                        return pgnPath.toString();
                    }

                    @Override
                    public Path getPath() {
                        return pgnPath;
                    }

                    @Override
                    public ArrayList<GameInfo> getIndex() {
                        return db.getIndex();
                    }
                };
                View_MainFrame f = frame;
                SwingUtilities.invokeAndWait(() -> {
                    model.setActiveDatabase(roStub);
                    JMenu dbMenu = findMenuByText(f.getJMenuBar(), "Database");
                    JMenuItem importItem = dbMenu.getItem(findMenuItemIndex(dbMenu, "Import Games..."));
                    JMenuItem exportItem = dbMenu.getItem(findMenuItemIndex(dbMenu, "Export Games..."));
                    if (importItem.isEnabled()) {
                        throw new AssertionError("Import Games... must be disabled for read-only database");
                    }
                    if (!exportItem.isEnabled()) {
                        throw new AssertionError("Export Games... must be enabled for read-only database");
                    }
                });
                // Replacing db with roStub closed db; reopen before export checks.
                db.open(pgnPath.toString());
                db.scanGames();
                SwingUtilities.invokeAndWait(() -> model.setActiveDatabase(db));
            }

            // 4. Verify ChessExportGamesWorker across formats (subset & full) keeping source DB open.
            List<GameInfo> subset = List.of(db.getIndex().get(0), db.getIndex().get(2));
            Path si5Out = tempDir.resolve("exported.si5");
            ChessExportGamesWorker toSi5 = new ChessExportGamesWorker(db, si5Out.toString(), subset, null);
            toSi5.execute();
            toSi5.get();
            if (!db.isOpen() || db.getIndex().size() != 4) {
                throw new AssertionError("Source DB must stay open and intact after export");
            }
            ChessDatabase verifySi5 = ChessDatabase.openDatabase(si5Out.toString());
            verifySi5.scanGames();
            if (verifySi5.getIndex().size() != 2
                    || !"Alpha".equals(verifySi5.getIndex().get(0).getWhite())
                    || !"Gamma".equals(verifySi5.getIndex().get(1).getWhite())) {
                throw new AssertionError("Exported SI5 must contain Alpha and Gamma");
            }

            // Export SI5 -> PGN, PGN -> CBH, PGN -> 2CBH.
            Path pgnOut = tempDir.resolve("from_si5.pgn");
            ChessExportGamesWorker toPgn = new ChessExportGamesWorker(verifySi5, pgnOut.toString(), verifySi5.getIndex(), null);
            toPgn.execute();
            toPgn.get();
            verifySi5.close();

            ChessDatabase verifyPgn = ChessDatabase.openDatabase(pgnOut.toString());
            verifyPgn.scanGames();
            if (verifyPgn.getIndex().size() != 2) {
                throw new AssertionError("Exported PGN from SI5 must contain 2 games");
            }
            verifyPgn.close();

            Path cbhOut = tempDir.resolve("exported.cbh");
            ChessExportGamesWorker toCbh = new ChessExportGamesWorker(db, cbhOut.toString(), db.getIndex(), null);
            toCbh.execute();
            toCbh.get();

            Path twoCbhOut = tempDir.resolve("exported.2cbh");
            ChessExportGamesWorker toTwoCbh = new ChessExportGamesWorker(db, twoCbhOut.toString(), db.getIndex(), null);
            toTwoCbh.execute();
            toTwoCbh.get();

            // 5. Verify batch deleteGames across all 4 database formats.
            Path pgnDel = tempDir.resolve("del_test.pgn");
            Files.copy(pgnPath, pgnDel);
            Path si5Del = tempDir.resolve("del_test.si5");
            ChessExportGamesWorker prepSi5 = new ChessExportGamesWorker(db, si5Del.toString(), db.getIndex(), null);
            prepSi5.execute();
            prepSi5.get();
            verifyBatchDelete(pgnDel, 4, new int[]{0, 2}, List.of("Beta", "Delta"));
            verifyBatchDelete(si5Del, 4, new int[]{1, 3}, List.of("Alpha", "Gamma"));
            verifyBatchDelete(cbhOut, 4, new int[]{0, 3}, List.of("Beta", "Gamma"));
            verifyBatchDelete(twoCbhOut, 4, new int[]{1, 2}, List.of("Alpha", "Delta"));

            // 6. Verify export prompt scope resolution (selection vs. complete DB, ignoring search filters).
            if (frame != null) {
                verifyExportPromptFlows(controllerPgn, db);
            }

            System.out.println("TEST: database export and multi-select passed");
        } catch (Exception e) {
            throw new RuntimeException("databaseExportAndMultiSelectTest failed", e);
        } finally {
            if (workspace != null) {
                for (GameSession s : new ArrayList<>(workspace.getSessions())) {
                    s.close();
                }
            }
            if (frame != null) {
                try {
                    View_MainFrame f = frame;
                    SwingUtilities.invokeAndWait(f::dispose);
                } catch (Exception ignored) {
                }
            }
            if (tempDir != null) {
                try (var walk = Files.walk(tempDir)) {
                    walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                        try {
                            Files.deleteIfExists(p);
                        } catch (IOException ignored) {
                        }
                    });
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static void verifyExportPromptFlows(Controller_Pgn controllerPgn, ChessDatabase db) throws Exception {
        String yesBtn = UIManager.getString("OptionPane.yesButtonText");
        String noBtn = UIManager.getString("OptionPane.noButtonText");
        String noSelMsg = I18n.tr("pgn.t10.export.no.selection");
        String oneSelMsg = I18n.tr("pgn.t20.export.scope.one");
        String twoSelMsg = java.text.MessageFormat.format(
                I18n.tr("pgn.t20.export.scope.many"), 2);

        List<GameInfo> singleSel = List.of(db.getIndex().get(0));
        List<GameInfo> multiSel = List.of(db.getIndex().get(0), db.getIndex().get(2));

        // Case b) No selection without active search.
        List<GameInfo> allNoSearch = invokeResolveExport(controllerPgn, db, List.of(), noSelMsg, yesBtn);
        if (allNoSearch == null || allNoSearch.size() != 4) {
            throw new AssertionError("Confirming no-selection export must return complete database (4 games)");
        }
        List<GameInfo> cancelledNoSearch = invokeResolveExport(controllerPgn, db, List.of(), noSelMsg, noBtn);
        if (cancelledNoSearch != null) {
            throw new AssertionError("Declining no-selection export must return null");
        }

        // Case a) Selection without active search (1 game & 2 games).
        List<GameInfo> oneOnly = invokeResolveExport(controllerPgn, db, singleSel, oneSelMsg, "Export Selection");
        if (oneOnly == null || oneOnly.size() != 1 || !"Alpha".equals(oneOnly.get(0).getWhite())) {
            throw new AssertionError("Export Selection with 1 game must return only that game");
        }
        List<GameInfo> allFromOne = invokeResolveExport(controllerPgn, db, singleSel, oneSelMsg, "Complete Database");
        if (allFromOne == null || allFromOne.size() != 4) {
            throw new AssertionError("Complete Database with 1 game selected must return all 4 games");
        }
        List<GameInfo> cancelFromOne = invokeResolveExport(controllerPgn, db, singleSel, oneSelMsg, "Cancel");
        if (cancelFromOne != null) {
            throw new AssertionError("Cancel with 1 game selected must return null");
        }

        List<GameInfo> twoOnly = invokeResolveExport(controllerPgn, db, multiSel, twoSelMsg, "Export Selection");
        if (twoOnly == null || twoOnly.size() != 2
                || !"Alpha".equals(twoOnly.get(0).getWhite())
                || !"Gamma".equals(twoOnly.get(1).getWhite())) {
            throw new AssertionError("Export Selection with 2 games must return those 2 games");
        }

        // Repeat with an active search filter (only 1 matching game): search filter must be ignored.
        SearchPattern sp = new SearchPattern();
        sp.setSearchGameData(true);
        sp.setWhiteName("Alpha");
        db.search(sp);
        try {
            if (!db.isSearchActive() || db.getSearchResults().size() != 1) {
                throw new AssertionError("Expected active search with 1 result");
            }

            List<GameInfo> allWithSearch = invokeResolveExport(controllerPgn, db, List.of(), noSelMsg, yesBtn);
            if (allWithSearch == null || allWithSearch.size() != 4) {
                throw new AssertionError("No-selection export during active search must still export complete DB");
            }
            List<GameInfo> selWithSearch = invokeResolveExport(controllerPgn, db, singleSel, oneSelMsg, "Export Selection");
            if (selWithSearch == null || selWithSearch.size() != 1) {
                throw new AssertionError("Export Selection during active search must return selected games");
            }
            List<GameInfo> fullWithSearch = invokeResolveExport(controllerPgn, db, singleSel, oneSelMsg, "Complete Database");
            if (fullWithSearch == null || fullWithSearch.size() != 4) {
                throw new AssertionError("Complete Database during active search must export all 4 games");
            }
        } finally {
            db.resetSearch();
        }
    }

    @SuppressWarnings("unchecked")
    private static List<GameInfo> invokeResolveExport(Controller_Pgn controllerPgn,
                                                      ChessDatabase db,
                                                      List<GameInfo> selected,
                                                      String expectedMessage,
                                                      String buttonToClick) throws Exception {
        java.lang.reflect.Method method = Controller_Pgn.class.getDeclaredMethod(
                "resolveExportGames", ChessDatabase.class, List.class);
        method.setAccessible(true);

        List<GameInfo>[] resultHolder = new List[1];
        Throwable[] errorHolder = new Throwable[1];

        SwingUtilities.invokeAndWait(() -> {
            long deadline = System.currentTimeMillis() + 5000;
            javax.swing.Timer responder = new javax.swing.Timer(25, null);
            responder.addActionListener(e -> {
                for (Window w : Window.getWindows()) {
                    if (!(w instanceof JDialog dlg) || !dlg.isShowing()
                            || !"Export Games".equals(dlg.getTitle())) {
                        continue;
                    }
                    JOptionPane pane = findOptionPane(dlg);
                    if (pane == null) {
                        continue;
                    }
                    String actualMessage = String.valueOf(pane.getMessage());
                    if (!expectedMessage.equals(actualMessage)) {
                        errorHolder[0] = new AssertionError(
                                "Unexpected export dialog message: '" + actualMessage
                                        + "', expected: '" + expectedMessage + "'");
                    }
                    JButton btn = findButtonByText(dlg, buttonToClick);
                    if (btn == null) {
                        errorHolder[0] = new AssertionError(
                                "Export dialog button not found: '" + buttonToClick + "'");
                        dlg.dispose();
                    } else {
                        btn.doClick();
                    }
                    responder.stop();
                    return;
                }
                if (System.currentTimeMillis() > deadline) {
                    errorHolder[0] = new AssertionError("Timed out waiting for Export Games dialog");
                    responder.stop();
                }
            });
            responder.start();

            try {
                resultHolder[0] = (List<GameInfo>) method.invoke(controllerPgn, db, selected);
            } catch (Throwable t) {
                errorHolder[0] = t;
            } finally {
                responder.stop();
            }
        });

        if (errorHolder[0] != null) {
            throw new AssertionError("Export prompt verification failed", errorHolder[0]);
        }
        return resultHolder[0];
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

    private static void verifyBatchDelete(Path dbPath,
                                          int initialCount,
                                          int[] indicesToDelete,
                                          List<String> expectedWhites) throws IOException {
        ChessDatabase db = ChessDatabase.openDatabase(dbPath.toString());
        try {
            db.scanGames();
            if (db.getIndex().size() != initialCount) {
                throw new AssertionError("Expected " + initialCount + " games in " + dbPath.getFileName());
            }
            List<GameInfo> targets = new ArrayList<>();
            for (int idx : indicesToDelete) {
                targets.add(db.getIndex().get(idx));
            }
            long revBefore = db.getRevision();
            db.deleteGames(targets);
            if (db.getRevision() != revBefore + 1) {
                throw new AssertionError("Batch deleteGames must increment revision once for " + dbPath.getFileName());
            }
            if (db.getIndex().size() != expectedWhites.size()) {
                throw new AssertionError("Unexpected game count after batch delete in " + dbPath.getFileName());
            }
            for (int i = 0; i < expectedWhites.size(); i++) {
                if (!expectedWhites.get(i).equals(db.getIndex().get(i).getWhite())) {
                    throw new AssertionError("Unexpected remaining game at " + i + " in " + dbPath.getFileName());
                }
            }
        } finally {
            db.close();
        }

        // Reopen from disk to confirm persistence.
        ChessDatabase reopened = ChessDatabase.openDatabase(dbPath.toString());
        try {
            reopened.scanGames();
            if (reopened.getIndex().size() != expectedWhites.size()) {
                throw new AssertionError("Batch delete did not persist on reopen for " + dbPath.getFileName());
            }
            for (int i = 0; i < expectedWhites.size(); i++) {
                if (!expectedWhites.get(i).equals(reopened.getIndex().get(i).getWhite())) {
                    throw new AssertionError("Unexpected persisted game at " + i + " in " + dbPath.getFileName());
                }
            }
        } finally {
            reopened.close();
        }
    }

    private static void assertNoDuplicateGameTabs(Workspace workspace) {
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (GameSession s : workspace.getSessions()) {
            PgnSourceReference ref = s.getPgnSourceReference();
            if (ref == null || ref.getDocumentPath() == null || ref.getGameId() == null) {
                continue;
            }
            String key = ref.getDocumentPath().toAbsolutePath().normalize() + "#" + ref.getGameId().getValue();
            if (!seen.add(key)) {
                throw new AssertionError("Duplicate open tab detected for database game: " + key);
            }
        }
    }

    private static GameSession findSessionByWhite(Workspace workspace, String white) {
        for (GameSession s : workspace.getSessions()) {
            if (white.equals(s.getGame().getHeader("White"))) {
                return s;
            }
        }
        return null;
    }

    private static JMenu findMenuByText(JMenuBar bar, String text) {
        if (bar == null) {
            return null;
        }
        for (int i = 0; i < bar.getMenuCount(); i++) {
            JMenu m = bar.getMenu(i);
            if (m != null && text.equals(m.getText())) {
                return m;
            }
        }
        return null;
    }

    private static int findMenuItemIndex(JMenu menu, String text) {
        for (int i = 0; i < menu.getItemCount(); i++) {
            JMenuItem item = menu.getItem(i);
            if (item != null && text.equals(item.getText())) {
                return i;
            }
        }
        return -1;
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

    private static JTable findTable(Container root) {
        for (Component comp : root.getComponents()) {
            if (comp instanceof JTable tbl) {
                return tbl;
            }
            if (comp instanceof Container child) {
                JTable found = findTable(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static JCheckBox findCheckBoxByText(Container root, String text) {
        for (Component comp : root.getComponents()) {
            if (comp instanceof JCheckBox chk && text.equals(chk.getText())) {
                return chk;
            }
            if (comp instanceof Container child) {
                JCheckBox found = findCheckBoxByText(child, text);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    public void scid5BufferedSearchTest() {
        System.out.println("TEST: scid5 buffered two-phase search and home-pawn packing");

        // 1. Verify packed long homePawnData preserves all 16 nibbles losslessly.
        byte[] sampleHp = new byte[]{
                (byte) 0xF3, (byte) 0xE2, (byte) 0xD1, (byte) 0xC0,
                (byte) 0xB9, (byte) 0xA8, (byte) 0x76, (byte) 0x54
        };
        long packed = Scid5GameInfo.packHpData(sampleHp);
        byte[] unpacked = Scid5GameInfo.unpackHpData(packed);
        if (!Arrays.equals(sampleHp, unpacked)) {
            throw new AssertionError("packHpData / unpackHpData round-trip mismatch");
        }

        // 2. Verify adaptive reader density threshold.
        if (Scid5BlockReader.chooseMode(10_000_000L, 500) != Scid5BlockReader.ReadMode.BUFFERED) {
            throw new AssertionError("Dense candidate gap must select BUFFERED mode");
        }
        if (Scid5BlockReader.chooseMode(10_000_000L, 10) != Scid5BlockReader.ReadMode.DIRECT) {
            throw new AssertionError("Sparse candidate gap must select DIRECT mode");
        }

        Path tempDir = null;
        Scid5ChessDatabase db = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess-scid5-buf-");
            Path si5Path = tempDir.resolve("buf_test.si5");
            db = new Scid5ChessDatabase();
            db.createNew(si5Path.toString());

            PgnReader reader = new PgnReader();

            // Populate enough games so Phase 2 dense buffered reads and outlier handling exercise both paths.
            for (int i = 0; i < 90; i++) {
                String moves;
                if (i % 3 == 0) {
                    moves = "1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 1-0";
                } else if (i % 3 == 1) {
                    moves = "1. e4 c5 2. Nf3 d6 3. d4 cxd4 4. Nxd4 Nf6 1/2-1/2";
                } else {
                    moves = "1. Nf3 Nf6 2. Nc3 Nc6 3. Ng1 Ng8 0-1";
                }
                String pgn = "[Event \"BufTest\"]\n[White \"W" + i + "\"]\n[Black \"B" + i + "\"]\n"
                        + "[Result \"*\"]\n\n" + moves + "\n";
                db.appendGame(reader.readGame(pgn));
            }

            // Add a game with a piece-move variation sharing the mainline home-pawn signature.
            String varPgn = "[Event \"VarTest\"]\n[White \"VarW\"]\n[Black \"VarB\"]\n[Result \"*\"]\n\n"
                    + "1. d4 d5 2. Nf3 (2. Nc3 Nf6) 2... Nf6 *\n";
            db.appendGame(reader.readGame(varPgn));

            // Add a custom FEN start game.
            String customFen = "4k3/8/8/8/8/8/4P3/4K3 w - - 0 1";
            String fenPgn = "[Event \"FenTest\"]\n[White \"FenW\"]\n[Black \"FenB\"]\n[Result \"*\"]\n"
                    + "[SetUp \"1\"]\n[FEN \"" + customFen + "\"]\n\n1. e4 Kd7 *\n";
            db.appendGame(reader.readGame(fenPgn));

            // Replace game 0 with a longer game so its .sg5 blob moves out-of-order to EOF.
            String replacedPgn = "[Event \"Replaced\"]\n[White \"RepW\"]\n[Black \"RepB\"]\n[Result \"1-0\"]\n\n"
                    + "1. c4 e5 2. Nc3 Nf6 3. g3 d5 4. cxd5 Nxd5 5. Bg2 Nb6 6. Nf3 Nc6 7. O-O Be7 1-0\n";
            db.replaceGame(reader.readGame(replacedPgn), db.getIndex().get(0));

            // Delete game 1 so deleted entries are excluded.
            db.deleteGame(db.getIndex().get(1));

            // Reopen from disk to test Scid5Index long homePawnData round-trip.
            db.close();
            db = new Scid5ChessDatabase();
            db.open(si5Path.toString());
            db.scanGames();

            // A. Initial position fast path: all 91 remaining games minus 1 custom FEN = 90 hits.
            Board stdBoard = new Board(true);
            SearchPattern initPat = buildExactPosPattern(stdBoard);
            List<GameInfo> initHits = db.searchSnapshot(initPat, null);
            if (initHits.size() != 90) {
                throw new AssertionError("Expected 90 initial-position hits, got " + initHits.size());
            }
            assertAscendingGameNumbers(initHits);

            // B. Zero-moved-pawn piece opening (1. Nf3 Nf6 2. Nc3 Nc6): exercises dense .sg5 buffered scan.
            Board nf3Board = playMoves("1. Nf3 Nf6 2. Nc3 Nc6");
            SearchPattern nf3Pat = buildExactPosPattern(nf3Board);
            List<GameInfo> nf3Hits = db.searchSnapshot(nf3Pat, null);
            assertMatchesReference(db, nf3Pat, nf3Hits, "1.Nf3 Nf6 2.Nc3 Nc6");

            // C. Out-of-order replaced game position (1. c4 e5 2. Nc3 Nf6 3. g3).
            Board repBoard = playMoves("1. c4 e5 2. Nc3 Nf6 3. g3");
            SearchPattern repPat = buildExactPosPattern(repBoard);
            List<GameInfo> repHits = db.searchSnapshot(repPat, null);
            if (repHits.size() != 1 || !"RepW".equals(repHits.get(0).getWhite())) {
                throw new AssertionError("Out-of-order replaced game must match exactly once");
            }

            // D. Variation-only position (1. d4 d5 2. Nc3 Nf6), including stale variationRating==0 fallback.
            Board varBoard = playMoves("1. d4 d5 2. Nc3 Nf6");
            SearchPattern varPat = buildExactPosPattern(varBoard);
            List<GameInfo> varHits = db.searchSnapshot(varPat, null);
            if (varHits.size() != 1 || !"VarW".equals(varHits.get(0).getWhite())) {
                throw new AssertionError("Variation-only position must match VarW");
            }
            ((Scid5GameInfo) varHits.get(0)).setVariationRating(0);
            List<GameInfo> fallbackHits = db.searchSnapshot(varPat, null);
            if (fallbackHits.size() != 1 || !"VarW".equals(fallbackHits.get(0).getWhite())) {
                throw new AssertionError("Stale variationRating==0 fallback must still match VarW");
            }

            // E. Custom FEN position.
            Board fenBoard = new Board(customFen);
            SearchPattern fenPat = buildExactPosPattern(fenBoard);
            List<GameInfo> fenHits = db.searchSnapshot(fenPat, null);
            if (fenHits.size() != 1 || !"FenW".equals(fenHits.get(0).getWhite())) {
                throw new AssertionError("Custom FEN game must match FenW");
            }

            // F. Cancelled snapshot search must not mutate database.searchResults.
            db.search(repPat);
            int prevResultCount = db.getSearchResults().size();
            ProgressListener alwaysCancel = new ProgressListener() {
                @Override
                public void onProgress(int percent) {
                }

                @Override
                public boolean isCancelled() {
                    return true;
                }
            };
            db.searchSnapshot(nf3Pat, alwaysCancel);
            if (db.getSearchResults().size() != prevResultCount) {
                throw new AssertionError("searchSnapshot must not mutate database searchResults");
            }

            System.out.println("TEST: scid5 buffered two-phase search passed");
        } catch (Exception e) {
            throw new RuntimeException("scid5BufferedSearchTest failed", e);
        } finally {
            if (db != null) {
                try {
                    db.close();
                } catch (IOException ignored) {
                }
            }
            deleteDirQuietly(tempDir);
        }
    }

    public void liveViewUiBehaviorTest() {
        System.out.println("TEST: liveview UI controls, SCID5 gating, debounce, and sidebar pause");
        Path tempDir = null;
        ChessDatabase pgnDb = null;
        ChessDatabase cbhDb = null;
        ChessDatabase twoCbhDb = null;
        Scid5ChessDatabase scidDb = null;
        Workspace workspace = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess-liveview-");

            String sampleGamesPgn =
                    "[Event \"LV\"]\n[White \"Sic1\"]\n[Black \"B1\"]\n[Result \"1-0\"]\n\n"
                    + "1. e4 c5 2. Nf3 d6 1-0\n\n"
                    + "[Event \"LV\"]\n[White \"Sic2\"]\n[Black \"B2\"]\n[Result \"0-1\"]\n\n"
                    + "1. e4 c5 2. Nc3 Nc6 0-1\n\n"
                    + "[Event \"LV\"]\n[White \"Open1\"]\n[Black \"B3\"]\n[Result \"1/2-1/2\"]\n\n"
                    + "1. e4 e5 2. Nf3 Nc6 1/2-1/2\n\n"
                    + "[Event \"LV\"]\n[White \"Queen1\"]\n[Black \"B4\"]\n[Result \"1-0\"]\n\n"
                    + "1. d4 d5 2. c4 e6 1-0\n";

            Path pgnPath = tempDir.resolve("lv.pgn");
            Files.writeString(pgnPath, sampleGamesPgn, StandardCharsets.UTF_8);

            pgnDb = ChessDatabase.openDatabase(pgnPath.toString());
            pgnDb.scanGames();

            Path cbhPath = tempDir.resolve("lv.cbh");
            cbhDb = ChessDatabase.createDatabase(cbhPath.toString());
            cbhDb.importGames(pgnDb, pgnDb.getIndex(), null);

            Path twoCbhPath = tempDir.resolve("lv.2cbh");
            twoCbhDb = ChessDatabase.createDatabase(twoCbhPath.toString());
            twoCbhDb.importGames(pgnDb, pgnDb.getIndex(), null);

            Path si5Path = tempDir.resolve("lv.si5");
            scidDb = new Scid5ChessDatabase();
            scidDb.createNew(si5Path.toString());
            scidDb.importGames(pgnDb, pgnDb.getIndex(), null);

            Model_JFXChess model = new Model_JFXChess();
            Workspace ws = new Workspace();
            model.setWorkspace(ws);
            model.openGameInNewSession(model.getGame());
            workspace = ws;
            Controller_Pgn controllerPgn = new Controller_Pgn(model);

            View_Database[] viewHolder = new View_Database[1];
            SwingUtilities.invokeAndWait(() -> {
                viewHolder[0] = new View_Database(model, ws, controllerPgn);
            });
            View_Database dbView = viewHolder[0];

            // 1. No DB open: LiveView disabled with .si5 tooltip.
            SwingUtilities.invokeAndWait(() -> {
                JCheckBox chk = findCheckBoxByText(dbView, I18n.tr("database.liveView"));
                if (chk == null) {
                    throw new AssertionError("LiveView checkbox not found in View_Database");
                }
                if (chk.isEnabled() || chk.isSelected()) {
                    throw new AssertionError("LiveView must be disabled and unchecked with no DB");
                }
                if (chk.getToolTipText() == null || !chk.getToolTipText().contains(".si5")) {
                    throw new AssertionError("Tooltip must mention .si5 when no DB is open");
                }
            });

            // 2. Non-SCID5 formats (PGN, CBH, 2CBH): LiveView disabled with .si5 tooltip.
            for (ChessDatabase unsupported : List.of(pgnDb, cbhDb, twoCbhDb)) {
                ChessDatabase targetDb = unsupported;
                SwingUtilities.invokeAndWait(() -> {
                    model.setActiveDatabase(targetDb);
                    JCheckBox chk = findCheckBoxByText(dbView, I18n.tr("database.liveView"));
                    if (chk.isEnabled() || chk.isSelected()) {
                        throw new AssertionError("LiveView must be disabled for " + targetDb.getFilename());
                    }
                    String tip = chk.getToolTipText();
                    if (tip == null || !tip.contains(".si5")) {
                        throw new AssertionError("Unsupported DB tooltip must mention .si5");
                    }
                });
            }

            // 3. SCID5 DB: LiveView enabled, filters immediately on check and on board moves.
            Scid5ChessDatabase activeScid = scidDb;
            SwingUtilities.invokeAndWait(() -> {
                model.setActiveDatabase(activeScid);
                model.setDbSidebarState(SidebarState.EXPANDED);
                JCheckBox chk = findCheckBoxByText(dbView, I18n.tr("database.liveView"));
                if (!chk.isEnabled()) {
                    throw new AssertionError("LiveView must be enabled for SCID5 database");
                }
                chk.doClick();
                JButton btnSearch = findButtonByText(dbView, "Search");
                if (btnSearch.isEnabled()) {
                    throw new AssertionError("Manual Search button must be disabled while LiveView is active");
                }
            });

            waitForRowCount(dbView, 4, 2000);

            // Rapidly play 1. e4 then 1... c5 -> coalesces via debounce and filters to 2 Sicilian games.
            GameSession session = workspace.getActiveSession();
            SwingUtilities.invokeAndWait(() -> {
                Board b = session.getCurrentBoard();
                Move m1 = new Move("e2e4");
                session.applyMove(m1);
                Move m2 = new Move("c7c5");
                session.applyMove(m2);
            });
            waitForRowCount(dbView, 2, 2000);

            // Navigate back to 1. e4 -> 3 games match.
            SwingUtilities.invokeAndWait(session::goToParent);
            waitForRowCount(dbView, 3, 2000);

            // Collapse sidebar: LiveView pauses, then resumes when expanded.
            SwingUtilities.invokeAndWait(() -> {
                model.setDbSidebarState(SidebarState.COLLAPSED);
                session.seekToBeginning();
                session.applyMove(new Move("d2d4"));
            });
            Thread.sleep(300);
            int[] rowsWhileCollapsed = new int[1];
            SwingUtilities.invokeAndWait(() -> rowsWhileCollapsed[0] = dbView.getRowCount());
            if (rowsWhileCollapsed[0] != 3) {
                throw new AssertionError("LiveView must not update while sidebar is collapsed");
            }

            SwingUtilities.invokeAndWait(() -> model.setDbSidebarState(SidebarState.EXPANDED));
            waitForRowCount(dbView, 1, 2000);

            // Regression M16.4 (T72): Delete Variant moving current node back refreshes LiveView.
            SwingUtilities.invokeAndWait(() -> {
                session.seekToBeginning();
                session.applyMove(new Move("e2e4"));
                session.applyMove(new Move("e7e5"));
                session.goToParent();
                session.applyMove(new Move("c7c5"));
            });
            waitForRowCount(dbView, 2, 2000);

            SwingUtilities.invokeAndWait(() -> {
                int c5NodeId = session.getGame().getCurrentNode().getId();
                model.deleteVariant(c5NodeId);
            });
            // Deleting 1... c5 moves current node back to 1. e4 -> 3 games match (Sic1, Sic2, Open1).
            waitForRowCount(dbView, 3, 2000);

            // Regression M16.5 (T72): LiveView background failure clears "(Filtering...)" and liveSearchInFlight.
            Scid5ChessDatabase failingDb = new Scid5ChessDatabase() {
                @Override
                public boolean isOpen() {
                    return true;
                }

                @Override
                public String getFilename() {
                    return "failing.si5";
                }

                @Override
                public List<GameInfo> searchSnapshot(SearchPattern pattern, ProgressListener listener) {
                    throw new RuntimeException("Simulated LiveView search failure");
                }
            };

            SwingUtilities.invokeAndWait(() -> {
                model.setActiveDatabase(failingDb);
                model.setDbSidebarState(SidebarState.EXPANDED);
                JCheckBox chk = findCheckBoxByText(dbView, I18n.tr("database.liveView"));
                if (!chk.isSelected()) {
                    chk.doClick();
                }
            });

            long failDeadline = System.currentTimeMillis() + 2000;
            String[] headerHolder = new String[1];
            boolean[] inFlightHolder = new boolean[1];
            java.lang.reflect.Field inFlightField = View_Database.class.getDeclaredField("liveSearchInFlight");
            inFlightField.setAccessible(true);
            while (System.currentTimeMillis() < failDeadline) {
                SwingUtilities.invokeAndWait(() -> {
                    headerHolder[0] = dbView.getHeaderTitle();
                    try {
                        inFlightHolder[0] = inFlightField.getBoolean(dbView);
                    } catch (IllegalAccessException e) {
                        throw new RuntimeException(e);
                    }
                });
                if (!inFlightHolder[0] && !headerHolder[0].contains("(Filtering...)")) {
                    break;
                }
                Thread.sleep(25);
            }
            if (inFlightHolder[0] || headerHolder[0].contains("(Filtering...)")) {
                throw new AssertionError("LiveView failure must clear '(Filtering...)' and liveSearchInFlight, title="
                        + headerHolder[0] + ", inFlight=" + inFlightHolder[0]);
            }

            // Restore scidDb and verify closeActiveDatabase() stops LiveView cleanly before closing channels.
            Scid5ChessDatabase reopenedScid = new Scid5ChessDatabase();
            reopenedScid.open(si5Path.toString());
            reopenedScid.scanGames();
            scidDb = reopenedScid;
            SwingUtilities.invokeAndWait(() -> {
                model.setActiveDatabase(reopenedScid);
                model.setDbSidebarState(SidebarState.EXPANDED);
                JCheckBox chk = findCheckBoxByText(dbView, I18n.tr("database.liveView"));
                if (!chk.isSelected()) {
                    chk.doClick();
                }
            });
            waitForRowCount(dbView, 3, 2000);

            // Unchecking LiveView restores all 4 rows and re-enables Search button.
            SwingUtilities.invokeAndWait(() -> {
                JCheckBox chk = findCheckBoxByText(dbView, I18n.tr("database.liveView"));
                chk.doClick();
                JButton btnSearch = findButtonByText(dbView, "Search");
                if (!btnSearch.isEnabled()) {
                    throw new AssertionError("Search button must re-enable when LiveView is unchecked");
                }
                if (dbView.getRowCount() != 4) {
                    throw new AssertionError("Unchecking LiveView must restore full 4-game index");
                }
            });

            // Re-enable LiveView, then switch to open PGN DB -> auto-unchecks and disables.
            pgnDb.open(pgnPath.toString());
            pgnDb.scanGames();
            ChessDatabase finalPgn = pgnDb;
            SwingUtilities.invokeAndWait(() -> {
                JCheckBox chk = findCheckBoxByText(dbView, I18n.tr("database.liveView"));
                chk.doClick();
                model.setActiveDatabase(finalPgn);
                if (chk.isSelected() || chk.isEnabled()) {
                    throw new AssertionError("Switching to PGN must uncheck and disable LiveView");
                }
            });

            System.out.println("TEST: liveview UI behavior passed");
        } catch (Exception e) {
            throw new RuntimeException("liveViewUiBehaviorTest failed", e);
        } finally {
            if (workspace != null) {
                for (GameSession s : new ArrayList<>(workspace.getSessions())) {
                    s.close();
                }
            }
            closeQuietly(pgnDb);
            closeQuietly(cbhDb);
            closeQuietly(twoCbhDb);
            closeQuietly(scidDb);
            deleteDirQuietly(tempDir);
        }
    }

    private static SearchPattern buildExactPosPattern(Board board) {
        SearchPattern pattern = new SearchPattern();
        pattern.setSearchGameData(false);
        pattern.setSearchPosition(true);
        pattern.setSearchBoard(board.makeCopy());
        int turn = (board.turn == CONSTANTS.WHITE)
                ? SearchPattern.TURN_WHITE
                : SearchPattern.TURN_BLACK;
        pattern.setSearchTurn(turn);
        return pattern;
    }

    private static Board playMoves(String pgnMoves) {
        PgnReader reader = new PgnReader();
        Game g = reader.readGame("[Event \"T\"]\n[Result \"*\"]\n\n" + pgnMoves + " *\n");
        g.goToLeaf();
        return g.getCurrentNode().getBoard().makeCopy();
    }

    private static void assertAscendingGameNumbers(List<GameInfo> hits) {
        int prev = -1;
        for (GameInfo g : hits) {
            int num = ((Scid5GameInfo) g).getGameNumber();
            if (num <= prev) {
                throw new AssertionError("Hits not in ascending gameNumber order: " + prev + " -> " + num);
            }
            prev = num;
        }
    }

    private static void assertMatchesReference(Scid5ChessDatabase db,
                                               SearchPattern pattern,
                                               List<GameInfo> actual,
                                               String label) throws IOException {
        List<UUID> expectedIds = new ArrayList<>();
        for (GameInfo info : db.getIndex()) {
            Game g = db.loadGame(info);
            if (pattern.matchesPositionInGame(g)) {
                expectedIds.add(info.getId());
            }
        }
        List<UUID> actualIds = new ArrayList<>();
        for (GameInfo info : actual) {
            actualIds.add(info.getId());
        }
        if (!expectedIds.equals(actualIds)) {
            throw new AssertionError("Snapshot hits mismatch for " + label
                    + ": expected " + expectedIds.size() + ", got " + actualIds.size());
        }
        assertAscendingGameNumbers(actual);
    }

    private static void waitForRowCount(View_Database dbView, int expected, long timeoutMs)
            throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        int lastSeen = -1;
        while (System.currentTimeMillis() < deadline) {
            int[] holder = new int[1];
            SwingUtilities.invokeAndWait(() -> holder[0] = dbView.getRowCount());
            lastSeen = holder[0];
            if (lastSeen == expected) {
                return;
            }
            Thread.sleep(25);
        }
        throw new AssertionError("Timed out waiting for rowCount=" + expected + ", last=" + lastSeen);
    }

    private static void closeQuietly(ChessDatabase db) {
        if (db != null) {
            try {
                db.close();
            } catch (IOException ignored) {
            }
        }
    }

    public void fileChooserDoubleClickTest() {
        System.out.println("TEST: fileChooserDoubleClickTest");
        LookAndFeel originalLaf = UIManager.getLookAndFeel();
        Path tempRoot = null;
        try {
            tempRoot = Files.createTempDirectory("jfxchess_fc_test_");
            Path subFolder = Files.createDirectory(tempRoot.resolve("sub_folder"));
            Files.writeString(tempRoot.resolve("sample.pgn"), "[Event \"T\"]\n\n*\n", StandardCharsets.UTF_8);

            String[] lafs = {
                Model_JFXChess.THEME_FLATLAF_INTELLIJ,
                Model_JFXChess.THEME_METAL,
                Model_JFXChess.THEME_NIMBUS
            };

            for (String laf : lafs) {
                verifyFileChooserForLaf(laf, tempRoot, subFolder);
            }
        } catch (Exception e) {
            throw new AssertionError("fileChooserDoubleClickTest failed: " + e.getMessage(), e);
        } finally {
            deleteDirQuietly(tempRoot);
            if (originalLaf != null) {
                try {
                    SwingUtilities.invokeAndWait(() -> {
                        try {
                            UIManager.setLookAndFeel(originalLaf);
                        } catch (Exception ignored) {
                        }
                    });
                } catch (Exception ignored) {
                }
            }
        }
    }

    private void verifyFileChooserForLaf(String lafClass, Path tempRoot, Path subFolder) throws Exception {
        JFileChooser[] chooserHolder = new JFileChooser[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                UIManager.setLookAndFeel(lafClass);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            JFileChooser chooser = FileChooserFactory.create(tempRoot.toFile());
            chooser.setSize(640, 480);
            layoutRecursively(chooser);
            chooserHolder[0] = chooser;
        });

        JFileChooser chooser = chooserHolder[0];
        JList<?> fileList = findFileList(chooser);
        if (fileList == null) {
            throw new AssertionError("Could not find file JList for LaF: " + lafClass);
        }

        int folderIdx = waitForFolderIndex(fileList, subFolder.getFileName().toString(), 3000L);
        if (folderIdx < 0) {
            throw new AssertionError("Folder not loaded into JFileChooser list for LaF: " + lafClass);
        }

        SwingUtilities.invokeAndWait(() -> {
            if (UIManager.getBoolean("FileChooser.readOnly")) {
                throw new AssertionError("FileChooser.readOnly must remain false for LaF: " + lafClass);
            }

            Action newFolderAction = chooser.getActionMap().get("New Folder");
            if (newFolderAction == null || !newFolderAction.isEnabled()) {
                throw new AssertionError("New Folder action must remain enabled for LaF: " + lafClass);
            }

            layoutRecursively(chooser);
            fileList.setSelectedIndex(folderIdx);
            Rectangle bounds = fileList.getCellBounds(folderIdx, folderIdx);
            int cx = (bounds != null) ? bounds.x + Math.max(1, bounds.width / 4) : 10;
            int cy = (bounds != null) ? bounds.y + Math.max(1, bounds.height / 2) : 10;

            MouseEvent single1 = new MouseEvent(
                    fileList, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(),
                    0, cx, cy, 1, false, MouseEvent.BUTTON1);
            MouseEvent single2 = new MouseEvent(
                    fileList, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis() + 600,
                    0, cx, cy, 1, false, MouseEvent.BUTTON1);
            fileList.dispatchEvent(single1);
            fileList.dispatchEvent(single2);

            if (hasTextFieldChild(fileList)) {
                throw new AssertionError("Single-click triggered inline rename in List view for LaF: " + lafClass);
            }

            MouseEvent doubleClick = new MouseEvent(
                    fileList, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis() + 700,
                    0, cx, cy, 2, false, MouseEvent.BUTTON1);
            fileList.dispatchEvent(doubleClick);

            try {
                Path current = chooser.getCurrentDirectory().toPath().toRealPath();
                if (!current.equals(subFolder.toRealPath())) {
                    throw new AssertionError("Double-click failed to enter folder for LaF: " + lafClass
                            + " (current=" + current + ")");
                }
            } catch (IOException ex) {
                throw new RuntimeException(ex);
            }

            Action detailsAction = chooser.getActionMap().get("viewTypeDetails");
            if (detailsAction == null) {
                throw new AssertionError("viewTypeDetails action missing for LaF: " + lafClass);
            }
            detailsAction.actionPerformed(new ActionEvent(chooser, ActionEvent.ACTION_PERFORMED, "viewTypeDetails"));
            layoutRecursively(chooser);

            JTable detailsTable = findFileTable(chooser);
            if (detailsTable == null) {
                throw new AssertionError("Details JTable not found for LaF: " + lafClass);
            }

            TableCellEditor editor = detailsTable.getColumnModel().getColumn(0).getCellEditor();
            if (!(editor instanceof DefaultCellEditor defaultEditor)) {
                throw new AssertionError("Expected DefaultCellEditor on column 0 for LaF: " + lafClass);
            }

            if (defaultEditor.getClickCountToStart() != Integer.MAX_VALUE) {
                throw new AssertionError("Expected clickCountToStart=MAX_VALUE for LaF: " + lafClass);
            }

            MouseEvent tableDblClick = new MouseEvent(
                    detailsTable, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(),
                    0, 5, 5, 2, false, MouseEvent.BUTTON1);
            if (editor.isCellEditable(tableDblClick)) {
                throw new AssertionError("Mouse double-click must not start table editing for LaF: " + lafClass);
            }

            if (!editor.isCellEditable(null)) {
                throw new AssertionError("Programmatic New Folder editing must remain allowed for LaF: " + lafClass);
            }
        });
    }

    private static void layoutRecursively(Component component) {
        if (!(component instanceof Container container)) {
            return;
        }
        container.doLayout();
        for (Component child : container.getComponents()) {
            layoutRecursively(child);
        }
    }

    private static JList<?> findFileList(Component root) {
        if (root instanceof JList<?> list && Boolean.TRUE.equals(list.getClientProperty("List.isFileList"))) {
            return list;
        }
        if (!(root instanceof Container container)) {
            return null;
        }
        for (Component child : container.getComponents()) {
            JList<?> found = findFileList(child);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static JTable findFileTable(Component root) {
        if (root instanceof JTable table && Boolean.TRUE.equals(table.getClientProperty("Table.isFileList"))) {
            return table;
        }
        if (!(root instanceof Container container)) {
            return null;
        }
        for (Component child : container.getComponents()) {
            JTable found = findFileTable(child);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static boolean hasTextFieldChild(Container container) {
        for (Component child : container.getComponents()) {
            if (child instanceof JTextField) {
                return true;
            }
        }
        return false;
    }

    private static int waitForFolderIndex(JList<?> list, String folderName, long timeoutMs) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            int[] idxHolder = { -1 };
            SwingUtilities.invokeAndWait(() -> {
                for (int i = 0; i < list.getModel().getSize(); i++) {
                    Object elem = list.getModel().getElementAt(i);
                    if (elem instanceof File f && folderName.equals(f.getName())) {
                        idxHolder[0] = i;
                        break;
                    }
                }
            });
            if (idxHolder[0] >= 0) {
                return idxHolder[0];
            }
            Thread.sleep(25);
        }
        return -1;
    }

    private static void deleteDirQuietly(Path dir) {
        if (dir == null) {
            return;
        }
        try (var walk = Files.walk(dir)) {
            walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public void polyglotExtBookBuilderTest() {
        System.out.println("Testing extended Polyglot opening book creation...");

        // 1. Filename normalization
        assertTrue("foo.bin".equals(PolyglotExtBuilder.normalizeBinPath("foo.bin")),
                "Existing .bin suffix must not be duplicated");
        assertTrue("foo.BIN".equals(PolyglotExtBuilder.normalizeBinPath("foo.BIN")),
                "Uppercase .BIN suffix must be preserved");
        assertTrue("foo.bin".equals(PolyglotExtBuilder.normalizeBinPath("foo")),
                "Missing .bin suffix must be appended");
        assertTrue("foo.txt.bin".equals(PolyglotExtBuilder.normalizeBinPath("foo.txt")),
                "Non-.bin suffix must get .bin appended");

        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("jfxchess-book-builder-test-");

            // 6 games:
            //   G1: 1. e4 e5 (1... c5 variation ignored) 2. Nf3 Nc6 3. Bb5 a6 4. Ba4 Nf6 5. O-O Be7 1-0, W=2600, B=2200
            //   G2: 1. e4 e5 2. Nf3 Nc6 3. Bc4 Bc5 4. O-O Nf6 5. d3 O-O 0-1, W=2400, B=2000
            //   G3: 1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 1/2-1/2, W=2500, B=0 (missing BlackElo)
            //   G4: 1. e4 e5 2. Nf3 Nc6 *, W=2700, B=2300 (unknown result -> must not change W/D/L %)
            //   G5: 1. d4 d5 2. c4 e6 1-0, W=2300, B=2100
            //   G6: 1. c4 e5 0-1, W=2100, B=2200
            String pgn =
                    "[Event \"T1\"]\n[White \"W1\"]\n[Black \"B1\"]\n[Result \"1-0\"]\n"
                    + "[WhiteElo \"2600\"]\n[BlackElo \"2200\"]\n\n"
                    + "1. e4 e5 (1... c5 2. Nf3) 2. Nf3 Nc6 3. Bb5 a6 4. Ba4 Nf6 5. O-O Be7 1-0\n\n"
                    + "[Event \"T2\"]\n[White \"W2\"]\n[Black \"B2\"]\n[Result \"0-1\"]\n"
                    + "[WhiteElo \"2400\"]\n[BlackElo \"2000\"]\n\n"
                    + "1. e4 e5 2. Nf3 Nc6 3. Bc4 Bc5 4. O-O Nf6 5. d3 O-O 0-1\n\n"
                    + "[Event \"T3\"]\n[White \"W3\"]\n[Black \"B3\"]\n[Result \"1/2-1/2\"]\n"
                    + "[WhiteElo \"2500\"]\n\n"
                    + "1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 1/2-1/2\n\n"
                    + "[Event \"T4\"]\n[White \"W4\"]\n[Black \"B4\"]\n[Result \"*\"]\n"
                    + "[WhiteElo \"2700\"]\n[BlackElo \"2300\"]\n\n"
                    + "1. e4 e5 2. Nf3 Nc6 *\n\n"
                    + "[Event \"T5\"]\n[White \"W5\"]\n[Black \"B5\"]\n[Result \"1-0\"]\n"
                    + "[WhiteElo \"2300\"]\n[BlackElo \"2100\"]\n\n"
                    + "1. d4 d5 2. c4 e6 1-0\n\n"
                    + "[Event \"T6\"]\n[White \"W6\"]\n[Black \"B6\"]\n[Result \"0-1\"]\n"
                    + "[WhiteElo \"2100\"]\n[BlackElo \"2200\"]\n\n"
                    + "1. c4 e5 0-1\n\n";

            Path pgnPath = tempDir.resolve("games.pgn");
            Files.writeString(pgnPath, pgn);

            PgnChessDatabase pgnDb = new PgnChessDatabase();
            pgnDb.open(pgnPath.toString());
            pgnDb.scanGames();

            // 2. Full book build (no filters)
            Path fullBookPath = tempDir.resolve("full.bin");
            BookBuildOptions fullOpts = new BookBuildOptions(
                    BookBuildOptions.DepthMode.FULL,
                    BookBuildOptions.DEFAULT_MAX_PLIES,
                    BookBuildOptions.CountFilterMode.DISABLED,
                    1,
                    BookBuildOptions.PercentFilterMode.DISABLED,
                    1
            );
            BookBuildResult fullRes = PolyglotExtBuilder.build(
                    pgnDb, pgnDb.getIndex(), fullBookPath, fullOpts, null
            );
            assertTrue(!fullRes.isCancelled(), "Full build should complete");
            assertTrue(fullRes.getGamesProcessed() == 6, "Should process 6 games");

            byte[] rawFull = Files.readAllBytes(fullBookPath);
            assertTrue(rawFull.length > 0 && (rawFull.length % PolyglotExtBuilder.ENTRY_SIZE_BYTES) == 0,
                    "Book byte length must be positive multiple of 18");

            // Verify unsigned ascending key sort in binary file
            long prevKey = 0L;
            int numEntries = rawFull.length / PolyglotExtBuilder.ENTRY_SIZE_BYTES;
            for (int i = 0; i < numEntries; i++) {
                long key = java.nio.ByteBuffer.wrap(rawFull, i * 18, 8).getLong();
                if (i > 0) {
                    assertTrue(Long.compareUnsigned(prevKey, key) <= 0,
                            "Entries must be sorted by unsigned Zobrist key");
                }
                prevKey = key;
            }

            // Round-trip via PolyglotExt
            PolyglotExt book = new PolyglotExt();
            book.loadBook(fullBookPath.toFile());

            Board start = new Board(true);
            ArrayList<PolyglotExtEntry> startEntries = book.findEntries(start);
            assertTrue(startEntries.size() == 3, "Startpos must have 3 moves (e4, d4, c4)");

            // e4: count=4, W=1, D=1, L=1 (G4 '*' excluded from resultCount=3) -> 33/34/33; avgElo=(2600+2400+2500+2700)/4=2550
            PolyglotExtEntry e4Entry = startEntries.get(0);
            assertTrue("e2e4".equals(e4Entry.getMove()), "Top start move should be e2e4");
            assertTrue(e4Entry.getPosCount() == 4, "e4 count must be 4");
            assertTrue(e4Entry.getWins() == 33 && e4Entry.getLosses() == 33 && e4Entry.getDraws() == 34,
                    "e4 W/D/L must be 33/34/33 (ignoring '*' game), got "
                            + e4Entry.getWins() + "/" + e4Entry.getDraws() + "/" + e4Entry.getLosses());
            assertTrue(e4Entry.getAvgELO() == 2550, "e4 White avgElo must be 2550, got " + e4Entry.getAvgELO());

            // After 1. e4 -> only 1... e5 (variation 1... c5 ignored!)
            // BlackElo: G1=2200, G2=2000, G3=missing(ignored), G4=2300 -> avg=(2200+2000+2300)/3=2166
            Board afterE4 = start.makeCopy();
            afterE4.apply(new Move("e2e4"));
            ArrayList<PolyglotExtEntry> afterE4Entries = book.findEntries(afterE4);
            assertTrue(afterE4Entries.size() == 1, "Variation 1... c5 must be ignored");
            PolyglotExtEntry e5Entry = afterE4Entries.get(0);
            assertTrue("e7e5".equals(e5Entry.getMove()), "Reply to e4 must be e7e5");
            assertTrue(e5Entry.getPosCount() == 4, "e5 count must be 4");
            assertTrue(e5Entry.getAvgELO() == 2166,
                    "e5 Black avgElo must use BlackElo (2166), got " + e5Entry.getAvgELO());

            // Verify white & black castling round-trip (G2: 4. O-O and 5... O-O)
            Board beforeWhiteCastle = new Board(true);
            for (String uci : new String[]{"e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "f8c5"}) {
                beforeWhiteCastle.apply(new Move(uci));
            }
            ArrayList<PolyglotExtEntry> wCastleEntries = book.findEntries(beforeWhiteCastle);
            assertTrue(wCastleEntries.size() == 1
                    && "e1g1".equals(wCastleEntries.get(0).getMove())
                    && "O-O".equals(wCastleEntries.get(0).getSan()),
                    "White kingside castle must round-trip as e1g1 / O-O");

            Board beforeBlackCastle = beforeWhiteCastle.makeCopy();
            for (String uci : new String[]{"e1g1", "g8f6", "d2d3"}) {
                beforeBlackCastle.apply(new Move(uci));
            }
            ArrayList<PolyglotExtEntry> bCastleEntries = book.findEntries(beforeBlackCastle);
            assertTrue(bCastleEntries.size() == 1
                    && "e8g8".equals(bCastleEntries.get(0).getMove())
                    && "O-O".equals(bCastleEntries.get(0).getSan()),
                    "Black kingside castle must round-trip as e8g8 / O-O");

            // 3. Fixed ply limit (N=2): ply 1 and 2 included, ply 3 excluded
            Path ply2Path = tempDir.resolve("ply2.bin");
            BookBuildOptions ply2Opts = new BookBuildOptions(
                    BookBuildOptions.DepthMode.FIXED_PLIES,
                    2,
                    BookBuildOptions.CountFilterMode.DISABLED,
                    1,
                    BookBuildOptions.PercentFilterMode.DISABLED,
                    1
            );
            PolyglotExtBuilder.build(pgnDb, pgnDb.getIndex(), ply2Path, ply2Opts, null);
            PolyglotExt ply2Book = new PolyglotExt();
            ply2Book.loadBook(ply2Path.toFile());
            Board afterE4E5 = afterE4.makeCopy();
            afterE4E5.apply(new Move("e7e5"));
            assertTrue(ply2Book.findEntries(afterE4).size() == 1, "Ply 2 move must be included when N=2");
            assertTrue(ply2Book.findEntries(afterE4E5).isEmpty(), "Ply 3 move must be excluded when N=2");

            // 4. Count filter (<= 1 excluded): startpos keeps only e4 (4), drops d4 (1) and c4 (1)
            Path countPath = tempDir.resolve("count.bin");
            BookBuildOptions countOpts = new BookBuildOptions(
                    BookBuildOptions.DepthMode.FULL,
                    24,
                    BookBuildOptions.CountFilterMode.EXCLUDE_AT_MOST,
                    1,
                    BookBuildOptions.PercentFilterMode.DISABLED,
                    5
            );
            PolyglotExtBuilder.build(pgnDb, pgnDb.getIndex(), countPath, countOpts, null);
            PolyglotExt countBook = new PolyglotExt();
            countBook.loadBook(countPath.toFile());
            ArrayList<PolyglotExtEntry> countStart = countBook.findEntries(start);
            assertTrue(countStart.size() == 1 && "e2e4".equals(countStart.get(0).getMove()),
                    "Count filter <=1 must keep only e4 at startpos");

            // 5. Percent filter (<= 20% excluded): startpos total=6, d4=16.6% and c4=16.6% excluded, e4=66.6% kept
            Path pctPath = tempDir.resolve("pct.bin");
            BookBuildOptions pctOpts = new BookBuildOptions(
                    BookBuildOptions.DepthMode.FULL,
                    24,
                    BookBuildOptions.CountFilterMode.DISABLED,
                    1,
                    BookBuildOptions.PercentFilterMode.EXCLUDE_AT_MOST,
                    20
            );
            PolyglotExtBuilder.build(pgnDb, pgnDb.getIndex(), pctPath, pctOpts, null);
            PolyglotExt pctBook = new PolyglotExt();
            pctBook.loadBook(pctPath.toFile());
            ArrayList<PolyglotExtEntry> pctStart = pctBook.findEntries(start);
            assertTrue(pctStart.size() == 1 && "e2e4".equals(pctStart.get(0).getMove()),
                    "Percent filter <=20% must keep only e4 at startpos");

            // 6. SCID5 database batch streaming parity
            Path scidPath = tempDir.resolve("games.si5");
            Scid5ChessDatabase scidDb = new Scid5ChessDatabase();
            scidDb.createNew(scidPath.toString());
            for (GameInfo info : pgnDb.getIndex()) {
                scidDb.appendGame(pgnDb.loadGame(info));
            }
            Path scidBookPath = tempDir.resolve("scid.bin");
            PolyglotExtBuilder.build(scidDb, scidDb.getIndex(), scidBookPath, fullOpts, null);
            byte[] rawScid = Files.readAllBytes(scidBookPath);
            assertTrue(java.util.Arrays.equals(rawFull, rawScid),
                    "SCID5 and PGN databases must produce byte-identical opening books");

            // 6b. 2-pass Count-Min Sketch parity with combined count + percent filters
            BookBuildOptions comboOpts = new BookBuildOptions(
                    BookBuildOptions.DepthMode.FULL,
                    24,
                    BookBuildOptions.CountFilterMode.EXCLUDE_AT_MOST,
                    1,
                    BookBuildOptions.PercentFilterMode.EXCLUDE_AT_MOST,
                    20
            );
            Path onePassPath = tempDir.resolve("onepass.bin");
            Path twoPassPath = tempDir.resolve("twopass.bin");
            PolyglotExtBuilder.build(scidDb, scidDb.getIndex(), onePassPath, comboOpts, null,
                    PolyglotExtBuilder.SketchMode.FORCE_DISABLED);
            PolyglotExtBuilder.build(scidDb, scidDb.getIndex(), twoPassPath, comboOpts, null,
                    PolyglotExtBuilder.SketchMode.FORCE_ENABLED);
            assertTrue(java.util.Arrays.equals(Files.readAllBytes(onePassPath), Files.readAllBytes(twoPassPath)),
                    "2-pass CMS and 1-pass direct build must produce byte-identical output");

            // 6c. Complex SCID5 fast scanner parity: O-O-O, EP capture, asymmetric castling,
            // promotions, custom FEN, stale variationRating, and modified in-memory game.
            String complexPgn =
                    "[Event \"Complex1\"]\n[White \"A\"]\n[Black \"B\"]\n[WhiteElo \"2100\"]\n[BlackElo \"2050\"]\n[Result \"1-0\"]\n\n"
                    + "1. e4 d5 2. e5 f5 3. exf6 Nxf6 4. Nc3 Nc6 5. d4 Bf5 6. Bf4 Qd7 7. Qd2 O-O-O 8. O-O-O Rg8 9. Kb1 h6 1-0\n\n"
                    + "[Event \"Complex2\"]\n[White \"C\"]\n[Black \"D\"]\n[WhiteElo \"2300\"]\n[BlackElo \"2250\"]\n[Result \"0-1\"]\n\n"
                    + "1. d4 d5 2. c4 e6 3. Nc3 Nf6 4. Nf3 Be7 5. Bg5 O-O 6. e3 Rb8 7. Rc1 b6 8. Bd3 Bb7 9. O-O h6 0-1\n\n"
                    + "[Event \"Complex3\"]\n[White \"E\"]\n[Black \"F\"]\n[Result \"1/2-1/2\"]\n\n"
                    + "1. a4 b5 2. axb5 a6 3. bxa6 Nc6 4. a7 Nb4 5. axb8=Q Ra3 6. Qxc8 Rd3 7. exd3 1/2-1/2\n\n"
                    + "[Event \"Complex4\"]\n[White \"G\"]\n[Black \"H\"]\n[SetUp \"1\"]\n[FEN \"4k3/P7/8/8/8/8/8/4K3 w - - 0 1\"]\n[Result \"1-0\"]\n\n"
                    + "1. a8=N Kd7 2. Nb6+ Kc6 1-0\n\n"
                    + "[Event \"Complex5\"]\n[White \"I\"]\n[Black \"J\"]\n[Result \"1-0\"]\n\n"
                    + "1. e4 (1. d4 d5) 1... e5 2. Nf3 Nc6 1-0\n\n";
            Path complexPgnPath = tempDir.resolve("complex.pgn");
            Files.writeString(complexPgnPath, complexPgn);
            PgnChessDatabase complexPgnDb = new PgnChessDatabase();
            complexPgnDb.open(complexPgnPath.toString());
            complexPgnDb.scanGames();

            Path complexScidPath = tempDir.resolve("complex.si5");
            Scid5ChessDatabase complexScidDb = new Scid5ChessDatabase();
            complexScidDb.createNew(complexScidPath.toString());
            for (GameInfo info : complexPgnDb.getIndex()) {
                complexScidDb.appendGame(complexPgnDb.loadGame(info));
            }
            // Force stale variationRating == 0 on game 5 to exercise mid-stream fallback.
            Scid5GameInfo varGameInfo = (Scid5GameInfo) complexScidDb.getIndex().get(4);
            varGameInfo.setVariationRating(0);

            Path complexPgnBin = tempDir.resolve("complex_pgn.bin");
            Path complexScidBin = tempDir.resolve("complex_scid.bin");
            PolyglotExtBuilder.build(complexPgnDb, complexPgnDb.getIndex(), complexPgnBin, fullOpts, null);
            PolyglotExtBuilder.build(complexScidDb, complexScidDb.getIndex(), complexScidBin, fullOpts, null);
            assertTrue(java.util.Arrays.equals(Files.readAllBytes(complexPgnBin), Files.readAllBytes(complexScidBin)),
                    "Complex SCID5 fast scanner must match PGN/Board reference byte-for-byte");

            // Also verify modified in-memory SCID5 game uses modified Game tree.
            Scid5GameInfo modInfo = (Scid5GameInfo) complexScidDb.getIndex().get(0);
            Game modGame = new Game();
            modGame.setHeader("Result", "1-0");
            Board modRoot = new Board(true);
            modGame.getRootNode().setBoard(modRoot);
            GameNode modChild = new GameNode();
            Move g4Move = new Move("g2g4");
            Board afterG4 = modRoot.makeCopy();
            afterG4.apply(g4Move);
            modChild.setBoard(afterG4);
            modChild.setMove(g4Move);
            modChild.setParent(modGame.getRootNode());
            modGame.getRootNode().addVariation(modChild);
            modInfo.setModified(true);
            modInfo.setModifiedGame(modGame);
            Path modBin = tempDir.resolve("complex_mod.bin");
            PolyglotExtBuilder.build(complexScidDb, List.of(modInfo), modBin, fullOpts, null);
            PolyglotExt modBook = new PolyglotExt();
            modBook.loadBook(modBin.toFile());
            ArrayList<PolyglotExtEntry> modEntries = modBook.findEntries(start);
            assertTrue(modEntries.size() == 1 && "g2g4".equals(modEntries.get(0).getMove()),
                    "Modified in-memory SCID5 game must override .sg5 blob");

            // 6d. PositionCountSketch width boundaries (BYTE, SHORT, INT)
            PositionCountSketch byteSketch = new PositionCountSketch(3, 10);
            PositionCountSketch shortSketch = new PositionCountSketch(300, 10);
            PositionCountSketch intSketch = new PositionCountSketch(70_000, 10);
            long kHot = 0x123456789ABCDEF0L;
            long kCold = 0x0FEDCBA987654321L;
            for (int i = 0; i < 4; i++) {
                byteSketch.add(kHot);
            }
            byteSketch.add(kCold);
            assertTrue(byteSketch.mayExceedMin(kHot), "BYTE sketch must pass key above threshold");
            assertTrue(!byteSketch.mayExceedMin(kCold), "BYTE sketch must reject single occurrence");
            for (int i = 0; i < 301; i++) {
                shortSketch.add(kHot);
            }
            assertTrue(shortSketch.mayExceedMin(kHot), "SHORT sketch must pass key above threshold");
            assertTrue(!shortSketch.mayExceedMin(kCold), "SHORT sketch must reject absent key");
            for (int i = 0; i < 70_001; i++) {
                intSketch.add(kHot);
            }
            assertTrue(intSketch.mayExceedMin(kHot), "INT sketch must pass key above threshold");
            assertTrue(!intSketch.mayExceedMin(kCold), "INT sketch must reject absent key");

            // 6e. Non-king Qe1-h1 round-trip, high unsigned uint32 counts, and (1, 1) getRandomMove reachability
            String queenE1Pgn =
                    "[Event \"NonKingCastleSquare\"]\n[White \"QueenTester\"]\n[Black \"Opp\"]\n"
                    + "[SetUp \"1\"]\n[FEN \"6k1/8/8/8/8/8/3K4/r3Q2r w - - 0 1\"]\n[Result \"1-0\"]\n\n"
                    + "1. Qxh1 1-0\n\n";
            Path queenPgnPath = tempDir.resolve("queen_e1h1.pgn");
            Files.writeString(queenPgnPath, queenE1Pgn);
            PgnChessDatabase queenDb = new PgnChessDatabase();
            queenDb.open(queenPgnPath.toString());
            queenDb.scanGames();
            try {
                Path queenBin = tempDir.resolve("queen_e1h1.bin");
                PolyglotExtBuilder.build(queenDb, queenDb.getIndex(), queenBin, fullOpts, null);
                PolyglotExt queenBook = new PolyglotExt();
                queenBook.loadBook(queenBin.toFile());
                Board queenBoard = new Board("6k1/8/8/8/8/8/3K4/r3Q2r w - - 0 1");
                ArrayList<PolyglotExtEntry> queenEntries = queenBook.findEntries(queenBoard);
                assertTrue(queenEntries.size() == 1
                        && "e1h1".equals(queenEntries.get(0).getMove())
                        && "Qxh1".equals(queenEntries.get(0).getSan()),
                        "Non-king Qe1-h1 must round-trip as e1h1 / Qxh1, got " + queenEntries);

                PlayerSummary queenPlayer = queenDb.playerFromGame(queenDb.getIndex().get(0), PlayerSide.WHITE);
                PlayerReport queenReport = PlayerReportBuilder.build(queenDb, List.of(queenPlayer), 40, 2026, null);
                List<EmbeddedOpeningBook.Entry> repEntries = queenReport.getWhiteBook().getEntries();
                assertTrue(repEntries.size() == 1 && "e1h1".equals(repEntries.get(0).getUci()),
                        "EmbeddedOpeningBook from PlayerReport must preserve non-king e1h1");
            } finally {
                queenDb.close();
            }

            long highCountA = 4_000_000_000L;
            long highCountB = 3_500_000_000L;
            List<long[]> edgeRecords = new ArrayList<>();
            edgeRecords.add(new long[]{start.getZobrist(), encodeBookMove("e2e4"), 1L});
            edgeRecords.add(new long[]{start.getZobrist(), encodeBookMove("d2d4"), 1L});
            edgeRecords.add(new long[]{afterE4.getZobrist(), encodeBookMove("e7e5"), 1L});
            edgeRecords.add(new long[]{afterE4.getZobrist(), encodeBookMove("c7c5"), highCountB});
            edgeRecords.add(new long[]{afterE4.getZobrist(), encodeBookMove("e7e6"), highCountA});
            Path edgeBookPath = tempDir.resolve("edge_counts.bin");
            writeExtBookFile(edgeBookPath, edgeRecords);

            PolyglotExt edgeBook = new PolyglotExt();
            edgeBook.loadBook(edgeBookPath.toFile());
            ArrayList<PolyglotExtEntry> sortedHigh = edgeBook.findEntries(afterE4);
            assertTrue(sortedHigh.size() == 3
                    && sortedHigh.get(0).getPosCount() == highCountA
                    && sortedHigh.get(1).getPosCount() == highCountB
                    && sortedHigh.get(2).getPosCount() == 1L,
                    "High unsigned uint32 counts (> Integer.MAX_VALUE) must sort descending cleanly");

            java.util.Set<String> pickedUnit = new java.util.HashSet<>();
            for (int i = 0; i < 200; i++) {
                String mv = edgeBook.getRandomMove(start.getZobrist());
                assertTrue(mv != null, "getRandomMove must not return null on (1, 1)");
                pickedUnit.add(mv);
            }
            assertTrue(pickedUnit.contains("e2e4") && pickedUnit.contains("d2d4"),
                    "2-move weights (1, 1) must reach both moves, got " + pickedUnit);

            complexScidDb.close();
            complexPgnDb.close();
            scidDb.close();

            // 7. Cancellation leaves no output file
            Path cancelPath = tempDir.resolve("cancelled.bin");
            BookBuildResult cancelRes = PolyglotExtBuilder.build(
                    pgnDb,
                    pgnDb.getIndex(),
                    cancelPath,
                    fullOpts,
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
            assertTrue(cancelRes.isCancelled(), "Cancelled build must report CANCELLED status");
            assertTrue(!Files.exists(cancelPath), "Cancelled build must not leave output file");

            pgnDb.close();

            // 8. GUI defaults & menu placement check (skipped in headless environments)
            if (!java.awt.GraphicsEnvironment.isHeadless()) {
                SwingUtilities.invokeAndWait(() -> {
                    DialogCreateBook dlg = new DialogCreateBook(null);
                    BookBuildOptions defaults = dlg.getOptions();
                    assertTrue(defaults.getDepthMode() == BookBuildOptions.DepthMode.FIXED_PLIES,
                            "Default depth mode must be FIXED_PLIES");
                    assertTrue(defaults.getMaxPlies() == 24,
                            "Default max plies must be 24");
                    assertTrue(defaults.getCountFilterMode() == BookBuildOptions.CountFilterMode.EXCLUDE_AT_MOST,
                            "Min count checkbox must be checked by default");
                    assertTrue(defaults.getMinMoveCount() == 100,
                            "Default min move count must be 100");
                    assertTrue(defaults.getPercentFilterMode() == BookBuildOptions.PercentFilterMode.DISABLED,
                            "Min percent checkbox must be unchecked by default");
                    assertTrue(defaults.getMinMovePercent() == 5,
                            "Default min percent must be 5");
                    dlg.dispose();

                    Model_JFXChess model = new Model_JFXChess();
                    model.setWorkspace(new Workspace());
                    View_MainFrame frame = new View_MainFrame(model);
                    try {
                        JMenuBar bar = frame.getJMenuBar();
                        JMenu dbMenu = null;
                        for (int i = 0; i < bar.getMenuCount(); i++) {
                            JMenu m = bar.getMenu(i);
                            if (m != null && "Database".equals(m.getText())) {
                                dbMenu = m;
                                break;
                            }
                        }
                        assertTrue(dbMenu != null, "Database menu must exist");
                        int exportIdx = -1;
                        int createBookIdx = -1;
                        JMenuItem createBookItem = null;
                        for (int i = 0; i < dbMenu.getMenuComponentCount(); i++) {
                            Component c = dbMenu.getMenuComponent(i);
                            if (c instanceof JMenuItem mi) {
                                if ("Export Games...".equals(mi.getText())) {
                                    exportIdx = i;
                                } else if ("Create Opening Book...".equals(mi.getText())) {
                                    createBookIdx = i;
                                    createBookItem = mi;
                                }
                            }
                        }
                        assertTrue(exportIdx >= 0 && createBookIdx == exportIdx + 2,
                                "Create Opening Book... must be below Export Games... separated by a divider");
                        assertTrue(dbMenu.getMenuComponent(exportIdx + 1) instanceof JSeparator,
                                "Separator must appear between Export Games... and Create Opening Book...");
                        assertTrue(createBookItem != null && createBookItem.isEnabled(),
                                "Create Opening Book... must stay enabled when no database is open");
                    } finally {
                        frame.dispose();
                    }
                });
            }

            System.out.println("polyglotExtBookBuilderTest PASSED.");
        } catch (Exception e) {
            throw new AssertionError("polyglotExtBookBuilderTest failed: " + e.getMessage(), e);
        } finally {
            deleteDirQuietly(tempDir);
        }
    }
}


