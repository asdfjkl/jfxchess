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

import org.asdfjkl.jfxchess.lib.Board;
import org.asdfjkl.jfxchess.lib.ChessDatabase;
import org.asdfjkl.jfxchess.lib.Game;
import org.asdfjkl.jfxchess.lib.PgnChessDatabase;

import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetContext;
import java.awt.dnd.DropTargetDragEvent;
import java.awt.dnd.DropTargetDropEvent;
import java.awt.dnd.DropTargetEvent;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

// Automated tests for window-wide database drag-and-drop resolution and wiring.
public final class TestFileDropTarget {

    private static final String URI_LIST_MIME = "text/uri-list;class=java.lang.String";

    private TestFileDropTarget() {
    }

    public static void runAll() {
        testFileResolution();
        testUriListParsing();
        testUriListFallbackAndLocalhost();
        testModalGuardAndDragOverCache();
        testMainFrameDropWiring();
        System.out.println("TestFileDropTarget: ALL PASSED");
    }

    private static void testFileResolution() {
        Path tempDir = createTempDir();
        try {
            File pgn = createFile(tempDir, "games.pgn");
            File si5 = createFile(tempDir, "base.si5");
            File cbh = createFile(tempDir, "classic.cbh");
            File twoCbh = createFile(tempDir, "modern.2cbh");
            File upperPgn = createFile(tempDir, "UPPER.PGN");
            File upperTwoCbh = createFile(tempDir, "MIXED.2CbH");

            File txt = createFile(tempDir, "notes.txt");
            File bin = createFile(tempDir, "book.bin");
            File sn5 = createFile(tempDir, "base.sn5");
            File sg5 = createFile(tempDir, "base.sg5");
            File cbg = createFile(tempDir, "classic.cbg");
            File twoLid = createFile(tempDir, "modern.2lid");

            File dirNamedPgn = Files.createDirectory(tempDir.resolve("folder.pgn")).toFile();
            File missingPgn = tempDir.resolve("missing.pgn").toFile();

            assertEquals(pgn, FileDropTarget.resolveDropFile(fileListTransferable(pgn)), "Accept .pgn");
            assertEquals(si5, FileDropTarget.resolveDropFile(fileListTransferable(si5)), "Accept .si5");
            assertEquals(cbh, FileDropTarget.resolveDropFile(fileListTransferable(cbh)), "Accept .cbh");
            assertEquals(twoCbh, FileDropTarget.resolveDropFile(fileListTransferable(twoCbh)), "Accept .2cbh");
            assertEquals(upperPgn, FileDropTarget.resolveDropFile(fileListTransferable(upperPgn)), "Accept .PGN");
            assertEquals(upperTwoCbh, FileDropTarget.resolveDropFile(fileListTransferable(upperTwoCbh)), "Accept .2CbH");

            assertNull(FileDropTarget.resolveDropFile(fileListTransferable(txt)), "Reject .txt");
            assertNull(FileDropTarget.resolveDropFile(fileListTransferable(bin)), "Reject .bin");
            assertNull(FileDropTarget.resolveDropFile(fileListTransferable(sn5)), "Reject .sn5");
            assertNull(FileDropTarget.resolveDropFile(fileListTransferable(cbg)), "Reject .cbg");
            assertNull(FileDropTarget.resolveDropFile(fileListTransferable(twoLid)), "Reject .2lid");
            assertNull(FileDropTarget.resolveDropFile(fileListTransferable(dirNamedPgn)), "Reject directory");
            assertNull(FileDropTarget.resolveDropFile(fileListTransferable(missingPgn)), "Reject missing file");
            assertNull(FileDropTarget.resolveDropFile(new StringSelection("plain text")), "Reject non-file flavor");

            // 1 supported database plus companion files -> accepted.
            assertEquals(
                    si5,
                    FileDropTarget.resolveDropFile(fileListTransferable(sn5, si5, sg5)),
                    "Accept single .si5 alongside companion files"
            );

            // >1 supported databases or 0 supported databases -> rejected.
            assertNull(
                    FileDropTarget.resolveDropFile(fileListTransferable(pgn, cbh)),
                    "Reject drop with multiple databases"
            );
            assertNull(
                    FileDropTarget.resolveDropFile(fileListTransferable(sn5, sg5, txt)),
                    "Reject drop with zero supported databases"
            );
        } catch (IOException ex) {
            throw new RuntimeException(ex);
        } finally {
            deleteTree(tempDir);
        }
    }

    private static void testUriListParsing() {
        Path tempDir = createTempDir();
        try {
            File spacedPgn = createFile(tempDir, "my chess games.pgn");
            File otherTxt = createFile(tempDir, "readme.txt");
            File secondDb = createFile(tempDir, "second.cbh");

            String singlePayload = "# dragged by file manager\r\n"
                    + "https://example.com/ignored.pgn\r\n"
                    + otherTxt.toURI() + "\r\n"
                    + spacedPgn.toURI() + "\r\n";

            File resolved = FileDropTarget.resolveDropFile(uriListTransferable(singlePayload));
            assertEquals(spacedPgn, resolved, "Resolve percent-encoded file URI from text/uri-list");

            String multiPayload = spacedPgn.toURI() + "\n" + secondDb.toURI() + "\n";
            assertNull(
                    FileDropTarget.resolveDropFile(uriListTransferable(multiPayload)),
                    "Reject text/uri-list with multiple databases"
            );
        } catch (IOException ex) {
            throw new RuntimeException(ex);
        } finally {
            deleteTree(tempDir);
        }
    }

    private static void testUriListFallbackAndLocalhost() {
        Path tempDir = createTempDir();
        try {
            File spacedPgn = createFile(tempDir, "local host games.pgn");
            String baseUri = spacedPgn.toURI().toString();
            String localhostUri = toLocalhostFileUri(baseUri, "localhost");
            String upperLocalhostUri = toLocalhostFileUri(baseUri, "LOCALHOST");

            assertEquals(
                    spacedPgn,
                    FileDropTarget.resolveDropFile(uriListTransferable(localhostUri + "\r\n")),
                    "Resolve file://localhost/... URI"
            );
            assertEquals(
                    spacedPgn,
                    FileDropTarget.resolveDropFile(uriListTransferable(upperLocalhostUri + "\n")),
                    "Resolve case-insensitive file://LOCALHOST/... URI"
            );

            // Empty javaFileListFlavor must fall through to text/uri-list
            Transferable emptyFileListWithUri = dualTransferable(List.of(), false, baseUri + "\r\n");
            assertEquals(
                    spacedPgn,
                    FileDropTarget.resolveDropFile(emptyFileListWithUri),
                    "Fall back to text/uri-list when javaFileListFlavor returns empty list"
            );

            // Throwing javaFileListFlavor (IOException) must fall through to text/uri-list
            Transferable failingFileListWithUri = dualTransferable(List.of(), true, localhostUri + "\r\n");
            assertEquals(
                    spacedPgn,
                    FileDropTarget.resolveDropFile(failingFileListWithUri),
                    "Fall back to text/uri-list when javaFileListFlavor throws IOException"
            );
        } catch (IOException ex) {
            throw new RuntimeException(ex);
        } finally {
            deleteTree(tempDir);
        }
    }

    private static void testModalGuardAndDragOverCache() {
        if (GraphicsEnvironment.isHeadless()) {
            return;
        }

        Path tempDir = createTempDir();
        JFrame[] frameHolder = new JFrame[1];
        try {
            File pgnFile = createFile(tempDir, "cached_drop.pgn");
            List<File> droppedFiles = new ArrayList<>();

            SwingUtilities.invokeAndWait(() -> {
                JFrame frame = new JFrame("DropGuardTest");
                frame.setSize(200, 150);
                frameHolder[0] = frame;
                FileDropTarget.install(frame, droppedFiles::add);

                DropTarget dt = frame.getDropTarget();
                assertTrue(dt != null, "DropTarget must be installed on JFrame");

                AtomicInteger reads = new AtomicInteger(0);
                Transferable counting = countingFileListTransferable(pgnFile, reads);

                // 1. dragOver() must reuse cached dragEnter() decision without re-reading Transferable
                StubDragEvent dragEvt = new StubDragEvent(dt.getDropTargetContext(), counting);
                dt.dragEnter(dragEvt);
                for (int i = 0; i < 5; i++) {
                    dt.dragOver(dragEvt);
                }
                assertEquals(1, reads.get(), "dragOver() must not re-evaluate Transferable/file I/O");
                assertEquals(6, dragEvt.acceptedCount, "dragEnter + 5 dragOver calls must accept");
                assertEquals(0, dragEvt.rejectedCount, "Valid drag must not reject");

                // dragExit() clears cache so next dragEnter() re-evaluates once
                dt.dragExit(new DropTargetEvent(dt.getDropTargetContext()));
                dt.dragEnter(dragEvt);
                assertEquals(2, reads.get(), "dragExit() must clear cache for next dragEnter()");

                // 2. Disabled frame rejects drag & drop
                frame.setEnabled(false);
                StubDragEvent disabledDrag = new StubDragEvent(dt.getDropTargetContext(), counting);
                dt.dragEnter(disabledDrag);
                dt.dragOver(disabledDrag);
                assertEquals(0, disabledDrag.acceptedCount, "Disabled frame must not accept drag");
                assertEquals(2, disabledDrag.rejectedCount, "Disabled frame must reject dragEnter and dragOver");

                StubDropEvent disabledDrop = new StubDropEvent(dt.getDropTargetContext(), counting);
                dt.drop(disabledDrop);
                assertTrue(disabledDrop.rejected && !disabledDrop.accepted, "Disabled frame must reject drop");
                frame.setEnabled(true);

                // 3. Visible modal dialog rejects drag & drop
                JDialog modalDlg = new JDialog(frame, "BlockingModal", true);
                modalDlg.setSize(120, 80);
                StubDragEvent modalDrag = new StubDragEvent(dt.getDropTargetContext(), counting);
                StubDropEvent modalDrop = new StubDropEvent(dt.getDropTargetContext(), counting);

                Timer modalProbe = new Timer(40, null);
                modalProbe.addActionListener(ev -> {
                    if (!modalDlg.isShowing()) {
                        return;
                    }
                    modalProbe.stop();
                    dt.dragEnter(modalDrag);
                    dt.dragOver(modalDrag);
                    dt.drop(modalDrop);
                    modalDlg.dispose();
                });
                modalProbe.setRepeats(true);
                modalProbe.start();
                modalDlg.setVisible(true);
                modalProbe.stop();

                assertEquals(0, modalDrag.acceptedCount, "Modal dialog must block drag accept");
                assertEquals(2, modalDrag.rejectedCount, "Modal dialog must reject dragEnter and dragOver");
                assertTrue(modalDrop.rejected && !modalDrop.accepted, "Modal dialog must reject drop");
                assertTrue(droppedFiles.isEmpty(), "Rejected drops must not invoke drop callback");
            });
        } catch (AssertionError ae) {
            throw ae;
        } catch (Exception ex) {
            throw new RuntimeException("testModalGuardAndDragOverCache failed", ex);
        } finally {
            if (frameHolder[0] != null) {
                JFrame f = frameHolder[0];
                try {
                    SwingUtilities.invokeAndWait(f::dispose);
                } catch (Exception ignored) {
                }
            }
            deleteTree(tempDir);
        }
    }

    private static String toLocalhostFileUri(String fileUri, String host) {
        if (fileUri.startsWith("file:///")) {
            return "file://" + host + fileUri.substring("file://".length());
        }
        if (fileUri.startsWith("file:/")) {
            return "file://" + host + fileUri.substring("file:".length());
        }
        throw new IllegalArgumentException("Unexpected file URI: " + fileUri);
    }

    private static Transferable dualTransferable(List<File> files, boolean throwIoOnFileList, String uriPayload) {
        DataFlavor uriFlavor;
        try {
            uriFlavor = new DataFlavor(URI_LIST_MIME);
        } catch (ClassNotFoundException ex) {
            throw new RuntimeException(ex);
        }

        return new Transferable() {
            @Override
            public DataFlavor[] getTransferDataFlavors() {
                return new DataFlavor[]{DataFlavor.javaFileListFlavor, uriFlavor};
            }

            @Override
            public boolean isDataFlavorSupported(DataFlavor flavor) {
                return DataFlavor.javaFileListFlavor.equals(flavor) || uriFlavor.equals(flavor);
            }

            @Override
            public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException, IOException {
                if (DataFlavor.javaFileListFlavor.equals(flavor)) {
                    if (throwIoOnFileList) {
                        throw new IOException("Simulated file list transfer failure");
                    }
                    return files;
                }
                if (uriFlavor.equals(flavor)) {
                    return uriPayload;
                }
                throw new UnsupportedFlavorException(flavor);
            }
        };
    }

    private static Transferable countingFileListTransferable(File file, AtomicInteger reads) {
        List<File> list = List.of(file);
        return new Transferable() {
            @Override
            public DataFlavor[] getTransferDataFlavors() {
                return new DataFlavor[]{DataFlavor.javaFileListFlavor};
            }

            @Override
            public boolean isDataFlavorSupported(DataFlavor flavor) {
                return DataFlavor.javaFileListFlavor.equals(flavor);
            }

            @Override
            public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
                if (!isDataFlavorSupported(flavor)) {
                    throw new UnsupportedFlavorException(flavor);
                }
                reads.incrementAndGet();
                return list;
            }
        };
    }

    private static final class StubDragEvent extends DropTargetDragEvent {
        private final Transferable transferable;
        int acceptedCount;
        int rejectedCount;

        StubDragEvent(DropTargetContext dtc, Transferable transferable) {
            super(dtc, new Point(10, 10), DnDConstants.ACTION_COPY, DnDConstants.ACTION_COPY);
            this.transferable = transferable;
        }

        @Override
        public boolean isDataFlavorSupported(DataFlavor df) {
            return transferable.isDataFlavorSupported(df);
        }

        @Override
        public Transferable getTransferable() {
            return transferable;
        }

        @Override
        public void acceptDrag(int dragOperation) {
            acceptedCount++;
        }

        @Override
        public void rejectDrag() {
            rejectedCount++;
        }
    }

    private static final class StubDropEvent extends DropTargetDropEvent {
        private final Transferable transferable;
        boolean accepted;
        boolean rejected;
        boolean completed;

        StubDropEvent(DropTargetContext dtc, Transferable transferable) {
            super(dtc, new Point(10, 10), DnDConstants.ACTION_COPY, DnDConstants.ACTION_COPY);
            this.transferable = transferable;
        }

        @Override
        public boolean isDataFlavorSupported(DataFlavor df) {
            return transferable.isDataFlavorSupported(df);
        }

        @Override
        public Transferable getTransferable() {
            return transferable;
        }

        @Override
        public void acceptDrop(int dropAction) {
            accepted = true;
        }

        @Override
        public void rejectDrop() {
            rejected = true;
        }

        @Override
        public void dropComplete(boolean success) {
            completed = success;
        }
    }

    private static void testMainFrameDropWiring() {
        if (GraphicsEnvironment.isHeadless()) {
            return;
        }

        Path tempDir = createTempDir();
        View_MainFrame[] holder = new View_MainFrame[1];
        ChessDatabase openedDb = null;

        try {
            File pgnFile = createFile(tempDir, "drop_wire_test.pgn");
            Files.writeString(pgnFile.toPath(), "[Event \"Test\"]\n\n1. e4 e5 *\n");

            Model_JFXChess model = new Model_JFXChess();
            Workspace workspace = new Workspace();
            model.setWorkspace(workspace);
            model.openGameInNewSession(createInitialGame());

            SwingUtilities.invokeAndWait(() -> {
                View_MainFrame frame = new View_MainFrame(model);
                holder[0] = frame;
                model.mainFrameRef = frame;
            });

            View_MainFrame frame = holder[0];

            // Verify frame has an active DropTarget and all initial children pass drags through.
            SwingUtilities.invokeAndWait(() -> {
                assertFrameHasActiveDrop(frame);
                assertNoActiveChildDrop(frame);
                assertTrue(countOfType(frame, View_Moves.class) >= 1, "Initial View_Moves present");
                assertTrue(countOfType(frame, View_EngineOutput.class) >= 1, "Initial View_EngineOutput present");
                assertTrue(countOfType(frame, JTable.class) >= 1, "Initial Book JTable present");
            });

            // Open a new tab dynamically and verify its editor panes and tables pass drags through.
            SwingUtilities.invokeAndWait(() -> {
                model.openGameInNewSession(createInitialGame());
                assertNoActiveChildDrop(frame);
                assertTrue(countOfType(frame, View_Moves.class) >= 2, "Second tab View_Moves present");
            });

            // Open a database to expand the right sidebar and verify View_Database table passes drags through.
            PgnChessDatabase db = new PgnChessDatabase();
            db.open(pgnFile.getAbsolutePath());
            db.scanGames();
            openedDb = db;

            ChessDatabase finalDb = db;
            SwingUtilities.invokeAndWait(() -> {
                model.setActiveDatabase(finalDb);
                assertTrue(
                        frame.getSidebarHost().getState() == SidebarState.EXPANDED,
                        "Database sidebar should expand when DB opens"
                );
                assertNoActiveChildDrop(frame);
                assertTrue(countOfType(frame, View_Database.class) == 1, "View_Database attached");
            });

            // Simulate Look & Feel component tree update and verify drop targets stay intact.
            SwingUtilities.invokeAndWait(() -> {
                SwingUtilities.updateComponentTreeUI(frame);
                assertFrameHasActiveDrop(frame);
                assertNoActiveChildDrop(frame);
            });
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        } finally {
            if (openedDb != null) {
                try {
                    openedDb.close();
                } catch (IOException ignored) {
                }
            }
            if (holder[0] != null) {
                try {
                    SwingUtilities.invokeAndWait(() -> holder[0].dispose());
                } catch (Exception ignored) {
                }
            }
            deleteTree(tempDir);
        }
    }

    private static void assertFrameHasActiveDrop(View_MainFrame frame) {
        DropTarget dt = frame.getDropTarget();
        assertTrue(dt != null && dt.isActive(), "View_MainFrame must have an active DropTarget");
    }

    private static void assertNoActiveChildDrop(View_MainFrame frame) {
        List<Component> descendants = new ArrayList<>();
        collectDescendants(frame, descendants);

        for (Component comp : descendants) {
            DropTarget dt = comp.getDropTarget();
            if (dt != null && dt.isActive()) {
                throw new AssertionError(
                        "Child component intercepts drops: " + comp.getClass().getName()
                );
            }
        }
    }

    private static void collectDescendants(Container parent, List<Component> out) {
        for (Component child : parent.getComponents()) {
            out.add(child);
            if (child instanceof Container container) {
                collectDescendants(container, out);
            }
        }
    }

    private static int countOfType(Container root, Class<?> type) {
        List<Component> descendants = new ArrayList<>();
        collectDescendants(root, descendants);

        int count = 0;
        for (Component comp : descendants) {
            if (type.isInstance(comp)) {
                count++;
            }
        }
        return count;
    }

    private static Transferable fileListTransferable(File... files) {
        List<File> list = List.of(files);
        return new Transferable() {
            @Override
            public DataFlavor[] getTransferDataFlavors() {
                return new DataFlavor[]{DataFlavor.javaFileListFlavor};
            }

            @Override
            public boolean isDataFlavorSupported(DataFlavor flavor) {
                return DataFlavor.javaFileListFlavor.equals(flavor);
            }

            @Override
            public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
                if (!isDataFlavorSupported(flavor)) {
                    throw new UnsupportedFlavorException(flavor);
                }
                return list;
            }
        };
    }

    private static Transferable uriListTransferable(String payload) {
        DataFlavor uriFlavor;
        try {
            uriFlavor = new DataFlavor(URI_LIST_MIME);
        } catch (ClassNotFoundException ex) {
            throw new RuntimeException(ex);
        }

        return new Transferable() {
            @Override
            public DataFlavor[] getTransferDataFlavors() {
                return new DataFlavor[]{uriFlavor};
            }

            @Override
            public boolean isDataFlavorSupported(DataFlavor flavor) {
                return uriFlavor.equals(flavor);
            }

            @Override
            public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
                if (!isDataFlavorSupported(flavor)) {
                    throw new UnsupportedFlavorException(flavor);
                }
                return payload;
            }
        };
    }

    private static Game createInitialGame() {
        Game game = new Game();
        game.getRootNode().setBoard(new Board(true));
        return game;
    }

    private static Path createTempDir() {
        try {
            return Files.createTempDirectory("jfxchess-drop-test-");
        } catch (IOException ex) {
            throw new RuntimeException(ex);
        }
    }

    private static File createFile(Path dir, String name) throws IOException {
        Path file = dir.resolve(name);
        Files.writeString(file, "");
        return file.toFile();
    }

    private static void deleteTree(Path root) {
        if (root == null || !Files.exists(root)) {
            return;
        }
        try (var stream = Files.walk(root)) {
            stream.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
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

    private static void assertNull(Object actual, String message) {
        if (actual != null) {
            throw new AssertionError(message + " (got: " + actual + ")");
        }
    }

    private static void assertEquals(Object expected, Object actual, String message) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(message + " (expected: " + expected + ", actual: " + actual + ")");
        }
    }
}
