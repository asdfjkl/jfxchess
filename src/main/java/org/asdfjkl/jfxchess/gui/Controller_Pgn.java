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

import org.asdfjkl.jfxchess.lib.BookBuildOptions;
import org.asdfjkl.jfxchess.lib.BookBuildResult;
import org.asdfjkl.jfxchess.lib.ChessDatabase;
import org.asdfjkl.jfxchess.lib.Game;
import org.asdfjkl.jfxchess.lib.GameInfo;
import org.asdfjkl.jfxchess.lib.PgnReader;
import org.asdfjkl.jfxchess.lib.PolyglotExtBuilder;

import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.event.ActionListener;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

public class Controller_Pgn {

    private static final String EXPORT_DIALOG_TITLE = I18n.tr("pgn.t10.export.games");
    private static final String BOOK_DIALOG_TITLE = I18n.tr("pgn.t10.create.book");
    private static final String DEFAULT_BOOK_FILENAME = "book.bin";
    private static final String REPLACE_RESULT_SUCCESS = "SUCCESS";
    private static final String REPLACE_RESULT_CANCELLED = "CANCELLED";
    private static final int EXPORT_OPT_SELECTION = 0;
    private static final int EXPORT_OPT_COMPLETE_DB = 1;
    private static final String[] EXPORT_SCOPE_OPTIONS = {
            I18n.tr("pgn.t10.export.selection"),
            I18n.tr("pgn.t10.complete.database"),
            I18n.tr("common.cancel")
    };
    private static final String EXT_PGN = ".pgn";
    private static final String EXT_SI5 = ".si5";
    private static final String EXT_CBH = ".cbh";
    private static final String EXT_2CBH = ".2cbh";
    private static final String[] EMPTY_EXTENSIONS = new String[0];
    private static final String[] SI5_COMPANIONS = {".si5", ".sn5", ".sg5"};
    private static final String[] CBH_COMPANIONS = {
            ".cbh", ".cbg", ".cba", ".cbp", ".cbt", ".cbc", ".cbs"
    };
    private static final String[] TWO_CBH_COMPANIONS = {
            ".2cbh", ".2cbg", ".2cba", ".2lid"
    };
    private static final String OVERWRITE_PROMPT = I18n.tr("pgn.t10.overwrite.prompt");
    private static final String OVERWRITE_TITLE = I18n.tr("pgn.t10.overwrite.title");

    private final PgnReader reader;
    private final Model_JFXChess model;

    public Controller_Pgn(Model_JFXChess model) {
        this.reader = new PgnReader();
        this.model = model;
    }

    public Model_JFXChess getModel() {
        return model;
    }

    // === Opening a PGN via Database -> Open Menu
    public ActionListener openFile() {
        return e -> openAndScanPgn();
    }

    public ActionListener openDatabase() {
        return openFile();
    }

    public ActionListener createNewDatabase() {
        return e -> createNewDatabaseAction();
    }

    public boolean createNewDatabaseAction() {
        try {
            String filename = chooseNewDbFilename();
            if (filename == null) {
                return false;
            }
            createAndActivateDb(filename);
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(model.mainFrameRef,
                    I18n.tr("pgn.t10.error.create.database"),
                    I18n.tr("common.error"),
                    JOptionPane.ERROR_MESSAGE);
            return false;
        }
    }

    // Prompt for a new database path, normalize extension, and confirm overwrites.
    private String chooseNewDbFilename() {
        JFileChooser chooser = FileChooserFactory.create(model.getLastSaveDirPath());
        FileNameExtensionFilter pgnFilter = new FileNameExtensionFilter(I18n.tr("pgn.t10.filter.pgn"), "pgn");
        FileNameExtensionFilter scidFilter = new FileNameExtensionFilter(I18n.tr("pgn.t10.filter.scid5"), "si5");
        FileNameExtensionFilter cbhFilter = new FileNameExtensionFilter(I18n.tr("pgn.t10.filter.cbh.classic"), "cbh");
        FileNameExtensionFilter twoCbhFilter = new FileNameExtensionFilter(I18n.tr("pgn.t10.filter.cbh.modern"), "2cbh");
        chooser.addChoosableFileFilter(pgnFilter);
        chooser.addChoosableFileFilter(scidFilter);
        chooser.addChoosableFileFilter(cbhFilter);
        chooser.addChoosableFileFilter(twoCbhFilter);
        chooser.setFileFilter(pgnFilter);
        chooser.setAcceptAllFileFilterUsed(false);

        int result;
        try {
            model.setShortcutsEnabled(false);
            result = chooser.showSaveDialog(model.mainFrameRef);
        } finally {
            model.setShortcutsEnabled(true);
        }
        if (result != JFileChooser.APPROVE_OPTION) {
            return null;
        }

        File selectedFile = chooser.getSelectedFile();
        if (selectedFile == null) {
            return null;
        }

        model.setLastSaveDirPath(chooser.getCurrentDirectory());
        String filename = selectedFile.getAbsolutePath();
        String lower = filename.toLowerCase(Locale.ROOT);
        if (!lower.endsWith(EXT_PGN) && !lower.endsWith(EXT_SI5)
                && !lower.endsWith(EXT_CBH) && !lower.endsWith(EXT_2CBH)) {
            if (chooser.getFileFilter() == scidFilter) {
                filename += EXT_SI5;
            } else if (chooser.getFileFilter() == cbhFilter) {
                filename += EXT_CBH;
            } else if (chooser.getFileFilter() == twoCbhFilter) {
                filename += EXT_2CBH;
            } else {
                filename += EXT_PGN;
            }
        }

        Path rawPath = Path.of(filename).toAbsolutePath().normalize();
        if (!confirmDbOverwrite(rawPath)) {
            return null;
        }

        return filename;
    }

    private boolean confirmDbOverwrite(Path rawPath) {
        if (!hasExistingDbFiles(rawPath)) {
            return true;
        }

        int overwrite = confirmDialog(
                OVERWRITE_PROMPT,
                OVERWRITE_TITLE,
                JOptionPane.YES_NO_OPTION
        );
        return overwrite == JOptionPane.YES_OPTION;
    }

    // Detect existing main or companion files (e.g. .sn5/.sg5, .cbg/.cbp, .2lid).
    private static boolean hasExistingDbFiles(Path rawPath) {
        if (rawPath == null) {
            return false;
        }
        if (Files.exists(rawPath)) {
            return true;
        }

        Path targetPath = resolveNewDbPath(rawPath.toString());
        if (Files.exists(targetPath)) {
            return true;
        }

        String pathStr = targetPath.toString();
        String lower = pathStr.toLowerCase(Locale.ROOT);
        String[] companions = companionExtensions(lower);
        if (companions.length == 0) {
            return false;
        }

        int extLen = companions[0].length();
        String stem = pathStr.substring(0, pathStr.length() - extLen);
        for (String ext : companions) {
            if (Files.exists(Path.of(stem + ext))) {
                return true;
            }
            if (Files.exists(Path.of(stem + ext.toUpperCase(Locale.ROOT)))) {
                return true;
            }
        }
        return false;
    }

    private static String[] companionExtensions(String lowerPath) {
        if (lowerPath.endsWith(EXT_SI5)) {
            return SI5_COMPANIONS;
        }
        if (lowerPath.endsWith(EXT_CBH)) {
            return CBH_COMPANIONS;
        }
        if (lowerPath.endsWith(EXT_2CBH)) {
            return TWO_CBH_COMPANIONS;
        }
        return EMPTY_EXTENSIONS;
    }

    private static Path resolveNewDbPath(String filename) {
        Path canonical = normalizeDbPath(Path.of(filename));
        String pathStr = canonical.toString();
        String lower = pathStr.toLowerCase(Locale.ROOT);
        if (lower.endsWith(EXT_SI5)) {
            return Path.of(pathStr.substring(0, pathStr.length() - EXT_SI5.length()) + EXT_SI5);
        }
        if (lower.endsWith(EXT_CBH)) {
            return Path.of(pathStr.substring(0, pathStr.length() - EXT_CBH.length()) + EXT_CBH);
        }
        if (lower.endsWith(EXT_2CBH)) {
            return Path.of(pathStr.substring(0, pathStr.length() - EXT_2CBH.length()) + EXT_2CBH);
        }
        return canonical;
    }

    private static boolean isSameDatabasePath(ChessDatabase db, Path targetPath) {
        if (db == null || db.getPath() == null || targetPath == null) {
            return false;
        }
        Path dbPath = normalizeDbPath(db.getPath());
        if (dbPath.equals(targetPath)) {
            return true;
        }
        try {
            return Files.exists(dbPath) && Files.exists(targetPath)
                    && Files.isSameFile(dbPath, targetPath);
        } catch (IOException ignored) {
            return false;
        }
    }

    // Close cached/active handles first so corrupt or active DBs can be recreated cleanly.
    private ChessDatabase createAndActivateDb(String filename) throws IOException {
        Path rawPath = Path.of(filename).toAbsolutePath().normalize();
        Path targetPath = resolveNewDbPath(filename);
        Workspace workspace = model.getWorkspace();

        // Clear active DB before overwrite so channels close and listeners/caches invalidate.
        ChessDatabase activeDb = model.getActiveDatabase();
        if (isSameDatabasePath(activeDb, targetPath) || isSameDatabasePath(activeDb, rawPath)) {
            model.closeActiveDatabase();
        }
        if (workspace != null) {
            workspace.closeAndRemoveDatabase(rawPath);
            if (!targetPath.equals(rawPath)) {
                workspace.closeAndRemoveDatabase(targetPath);
            }
        }

        // Create directly via factory so corrupt files never hit openDatabase() first.
        ChessDatabase created = ChessDatabase.createDatabase(filename);
        ChessDatabase database;
        if (workspace == null) {
            database = created;
        } else {
            Path createdPath = targetPath;
            try {
                if (created.getPath() != null) {
                    createdPath = normalizeDbPath(created.getPath());
                }
            } finally {
                closeDbQuietly(created);
            }
            database = workspace.getOrCreateDatabase(createdPath);
        }

        model.setActiveDatabase(database);
        model.detachAllSessions();
        return database;
    }

    public ActionListener closeDatabase() {
        return e -> {
            try {
                model.closeActiveDatabase();
            } catch (IOException ex) {
                ex.printStackTrace();
                JOptionPane.showMessageDialog(null,
                        I18n.tr("pgn.t10.error.close.database"),
                        I18n.tr("common.error"),
                        JOptionPane.ERROR_MESSAGE);
            }
        };
    }

    public ActionListener importGames() {
        return e -> {
            ChessDatabase targetDatabase = getCurrentDatabase();
            if (targetDatabase == null || !targetDatabase.isOpen()) {
                return;
            }
            openAndScanForImport(targetDatabase);
        };
    }

    private void openAndScanForImport(ChessDatabase targetDatabase) {
        if (targetDatabase == null || targetDatabase.isReadOnly()) {
            JOptionPane.showMessageDialog(model.mainFrameRef,
                    I18n.tr("pgn.t10.error.import.readonly"),
                    I18n.tr("pgn.t10.readonly.title"),
                    JOptionPane.ERROR_MESSAGE);
            return;
        }
        JFileChooser chooser = FileChooserFactory.create(model.getLastOpenedDirPath());
        FileNameExtensionFilter allDbsFilter = new FileNameExtensionFilter(
                I18n.tr("pgn.t10.filter.all.databases"), "pgn", "si5", "cbh", "2cbh");
        FileNameExtensionFilter pgnFilter = new FileNameExtensionFilter(I18n.tr("pgn.t10.filter.pgn"), "pgn");
        FileNameExtensionFilter scidFilter = new FileNameExtensionFilter(I18n.tr("pgn.t10.filter.scid5"), "si5");
        FileNameExtensionFilter cbFilter = new FileNameExtensionFilter(I18n.tr("pgn.t10.filter.cbh"), "cbh", "2cbh");
        chooser.addChoosableFileFilter(allDbsFilter);
        chooser.addChoosableFileFilter(pgnFilter);
        chooser.addChoosableFileFilter(scidFilter);
        chooser.addChoosableFileFilter(cbFilter);
        chooser.setFileFilter(allDbsFilter);
        chooser.setAcceptAllFileFilterUsed(true);

        try {
            model.setShortcutsEnabled(false);
            int result = chooser.showOpenDialog(model.mainFrameRef);
            model.setShortcutsEnabled(true);
            if (result == JFileChooser.APPROVE_OPTION) {
                File selectedFile = chooser.getSelectedFile();
                model.setLastOpenedDirPath(chooser.getCurrentDirectory());
                if (selectedFile != null && selectedFile.exists() && selectedFile.canRead()) {
                    String filename = selectedFile.getAbsolutePath();
                    String lower = filename.toLowerCase();
                    if (!isSupportedDatabaseExtension(lower)) {
                        JOptionPane.showMessageDialog(model.mainFrameRef,
                                I18n.tr("pgn.t10.error.unsupported.format"),
                                I18n.tr("common.error"),
                                JOptionPane.ERROR_MESSAGE);
                        return;
                    }
                    ChessDatabase sourceDatabase = ChessDatabase.openDatabase(filename);
                    if (sourceDatabase.getPath() != null && sourceDatabase.getPath().equals(targetDatabase.getPath())) {
                        sourceDatabase.close();
                        JOptionPane.showMessageDialog(model.mainFrameRef,
                                I18n.tr("pgn.t10.error.import.same"),
                                I18n.tr("common.error"),
                                JOptionPane.ERROR_MESSAGE);
                        return;
                    }
                    // Close sourceDatabase only in worker abort/completion callback, never concurrently on EDT.
                    ManagedScanWorker worker = new ManagedScanWorker(
                            sourceDatabase,
                            entriesFromWorker -> onScanImportSourceCompletion(sourceDatabase, targetDatabase),
                            () -> closeDbQuietly(sourceDatabase)
                    );
                    DialogProgress dlgProgress = new DialogProgress(model.mainFrameRef, worker, I18n.tr("pgn.t10.progress.scanning"));
                    model.setShortcutsEnabled(false);
                    try {
                        worker.execute();
                        dlgProgress.setVisible(true);
                    } finally {
                        model.setShortcutsEnabled(true);
                    }
                } else {
                    JOptionPane.showMessageDialog(model.mainFrameRef,
                            I18n.tr("pgn.t10.error.read.file"),
                            I18n.tr("common.error"),
                            JOptionPane.ERROR_MESSAGE);
                }
            }
        } catch (Exception e) {
            model.setShortcutsEnabled(true);
            e.printStackTrace();
            JOptionPane.showMessageDialog(model.mainFrameRef,
                    I18n.tr("pgn.t10.error.open.source"),
                    I18n.tr("common.error"),
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private void onScanImportSourceCompletion(ChessDatabase sourceDatabase, ChessDatabase targetDatabase) {
        model.setShortcutsEnabled(false);
        DialogImportGames dlgImport = new DialogImportGames(model.mainFrameRef, sourceDatabase, targetDatabase);
        dlgImport.setVisible(true);
        model.setShortcutsEnabled(true);

        if (dlgImport.isConfirmed()) {
            ArrayList<GameInfo> selectedGames = dlgImport.getSelectedGames();
            ChessImportGamesWorker importWorker = new ChessImportGamesWorker(
                    sourceDatabase,
                    targetDatabase,
                    selectedGames
            );
            DialogProgress dlgProgress = new DialogProgress(model.mainFrameRef, importWorker, I18n.tr("pgn.t10.progress.importing"));
            model.setShortcutsEnabled(false);
            importWorker.execute();
            dlgProgress.setVisible(true);
            model.setShortcutsEnabled(true);
        } else {
            try {
                sourceDatabase.close();
            } catch (IOException ignored) {
            }
        }
    }

    public void exportGames(List<GameInfo> selectedGames) {
        ChessDatabase sourceDatabase = getCurrentDatabase();
        if (sourceDatabase == null || !sourceDatabase.isOpen()) {
            return;
        }

        List<GameInfo> gamesToExport = resolveExportGames(sourceDatabase, selectedGames);
        if (gamesToExport == null) {
            return;
        }
        if (gamesToExport.isEmpty()) {
            JOptionPane.showMessageDialog(model.mainFrameRef,
                    I18n.tr("pgn.t10.error.no.games.export"),
                    EXPORT_DIALOG_TITLE,
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        String targetFilename = chooseExportFilename();
        if (targetFilename == null) {
            return;
        }

        Path targetPath = normalizeDbPath(Path.of(targetFilename));
        Path sourcePath = sourceDatabase.getPath() != null
                ? normalizeDbPath(sourceDatabase.getPath())
                : null;
        if (sourcePath != null && sourcePath.equals(targetPath)) {
            JOptionPane.showMessageDialog(model.mainFrameRef,
                    I18n.tr("pgn.t10.error.export.same"),
                    I18n.tr("common.error"),
                    JOptionPane.ERROR_MESSAGE);
            return;
        }

        if (Files.exists(Path.of(targetFilename))) {
            int overwrite = confirmDialog(
                    I18n.tr("pgn.t10.overwrite.prompt"),
                    I18n.tr("pgn.t10.overwrite.title"),
                    JOptionPane.YES_NO_OPTION
            );
            if (overwrite != JOptionPane.YES_OPTION) {
                return;
            }
        }

        ChessExportGamesWorker exportWorker = new ChessExportGamesWorker(
                sourceDatabase,
                targetFilename,
                gamesToExport,
                model.mainFrameRef
        );
        DialogProgress dlgProgress = new DialogProgress(model.mainFrameRef, exportWorker, I18n.tr("pgn.t10.progress.exporting"));
        model.setShortcutsEnabled(false);
        try {
            exportWorker.execute();
            dlgProgress.setVisible(true);
        } finally {
            model.setShortcutsEnabled(true);
        }
    }

    public void createOpeningBook(List<GameInfo> selectedGames) {
        ChessDatabase sourceDatabase = getCurrentDatabase();
        if (sourceDatabase == null || !sourceDatabase.isOpen()) {
            infoDialog(I18n.tr("pgn.t10.error.no.database.book"), BOOK_DIALOG_TITLE);
            return;
        }

        List<GameInfo> gamesForBook = resolveBookGames(sourceDatabase, selectedGames);
        if (gamesForBook == null) {
            return;
        }

        String targetFilename = chooseBookFile();
        if (targetFilename == null) {
            return;
        }

        Path targetPath = Path.of(targetFilename);
        if (Files.exists(targetPath)) {
            int overwrite = confirmDialog(
                    I18n.tr("pgn.t10.overwrite.prompt"),
                    I18n.tr("pgn.t10.overwrite.title"),
                    JOptionPane.YES_NO_OPTION
            );
            if (overwrite != JOptionPane.YES_OPTION) {
                return;
            }
        }

        BookBuildOptions options = queryBookOptions();
        if (options == null) {
            return;
        }

        ChessCreateBookWorker bookWorker = new ChessCreateBookWorker(
                sourceDatabase,
                gamesForBook,
                targetPath,
                options,
                model.mainFrameRef,
                this::showBookSummary
        );
        DialogProgress dlgProgress = new DialogProgress(model.mainFrameRef, bookWorker, I18n.tr("pgn.t10.progress.creating.book"));
        model.setShortcutsEnabled(false);
        try {
            bookWorker.execute();
            dlgProgress.setVisible(true);
        } finally {
            model.setShortcutsEnabled(true);
        }
    }

    private List<GameInfo> resolveBookGames(ChessDatabase sourceDatabase, List<GameInfo> selectedGames) {
        List<GameInfo> allGames = sourceDatabase.getIndex();
        if (allGames == null || allGames.isEmpty()) {
            infoDialog(I18n.tr("pgn.t10.error.empty.database"), BOOK_DIALOG_TITLE);
            return null;
        }

        if (selectedGames == null || selectedGames.isEmpty()) {
            int res = confirmDialog(
                    I18n.tr("pgn.t10.no.games.selected.prefix") + allGames.size() + ")?",
                    BOOK_DIALOG_TITLE,
                    JOptionPane.OK_CANCEL_OPTION
            );
            if (res != JOptionPane.OK_OPTION) {
                return null;
            }
            return allGames;
        }

        JRadioButton rbSelected = new JRadioButton(
                I18n.tr("pgn.t10.use.selected.prefix") + selectedGames.size() + ")", true
        );
        JRadioButton rbAll = new JRadioButton(
                I18n.tr("pgn.t10.use.all.prefix") + allGames.size() + ")"
        );
        ButtonGroup group = new ButtonGroup();
        group.add(rbSelected);
        group.add(rbAll);

        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.add(new JLabel(I18n.tr("pgn.t10.choose.games.book")));
        panel.add(Box.createVerticalStrut(6));
        panel.add(rbSelected);
        panel.add(rbAll);

        int res = confirmObjectDialog(panel, BOOK_DIALOG_TITLE, JOptionPane.OK_CANCEL_OPTION);
        if (res != JOptionPane.OK_OPTION) {
            return null;
        }
        if (rbSelected.isSelected()) {
            return new ArrayList<>(selectedGames);
        }
        return allGames;
    }

    private String chooseBookFile() {
        JFileChooser chooser = FileChooserFactory.create(model.getLastSaveDirPath());
        FileNameExtensionFilter binFilter = new FileNameExtensionFilter(
                I18n.tr("pgn.t10.filter.polyglot"), "bin"
        );
        chooser.setFileFilter(binFilter);
        chooser.setAcceptAllFileFilterUsed(false);
        chooser.setSelectedFile(new File(chooser.getCurrentDirectory(), DEFAULT_BOOK_FILENAME));

        int result;
        model.setShortcutsEnabled(false);
        try {
            result = chooser.showSaveDialog(model.mainFrameRef);
        } finally {
            model.setShortcutsEnabled(true);
        }
        if (result != JFileChooser.APPROVE_OPTION) {
            return null;
        }

        File selectedFile = chooser.getSelectedFile();
        if (selectedFile == null) {
            return null;
        }

        model.setLastSaveDirPath(chooser.getCurrentDirectory());
        return PolyglotExtBuilder.normalizeBinPath(selectedFile.getAbsolutePath());
    }

    private BookBuildOptions queryBookOptions() {
        DialogCreateBook dialog = new DialogCreateBook(model.mainFrameRef);
        model.setShortcutsEnabled(false);
        try {
            dialog.setVisible(true);
        } finally {
            model.setShortcutsEnabled(true);
        }
        if (!dialog.isConfirmed()) {
            return null;
        }
        return dialog.getOptions();
    }

    private void showBookSummary(BookBuildResult result) {
        SwingUtilities.invokeLater(() -> {
            String message = I18n.tr("pgn.t10.book.created")
                    + I18n.tr("pgn.t10.book.games.processed") + result.getGamesProcessed() + "\n"
                    + I18n.tr("pgn.t10.book.positions") + result.getPositionsWritten() + "\n"
                    + I18n.tr("pgn.t10.book.entries") + result.getEntriesWritten();
            infoDialog(message, BOOK_DIALOG_TITLE);
        });
    }

    private void infoDialog(String message, String title) {
        model.setShortcutsEnabled(false);
        try {
            JOptionPane.showMessageDialog(
                    model.mainFrameRef,
                    message,
                    title,
                    JOptionPane.INFORMATION_MESSAGE
            );
        } finally {
            model.setShortcutsEnabled(true);
        }
    }

    private int confirmObjectDialog(Object content, String title, int optionType) {
        model.setShortcutsEnabled(false);
        try {
            return JOptionPane.showConfirmDialog(
                    model.mainFrameRef,
                    content,
                    title,
                    optionType,
                    JOptionPane.QUESTION_MESSAGE
            );
        } finally {
            model.setShortcutsEnabled(true);
        }
    }

    // Resolve games to export: selection vs. full database, ignoring any active search filter.
    private List<GameInfo> resolveExportGames(ChessDatabase sourceDatabase, List<GameInfo> selectedGames) {
        if (selectedGames == null || selectedGames.isEmpty()) {
            int result = confirmDialog(
                    I18n.tr("pgn.t10.export.no.selection"),
                    EXPORT_DIALOG_TITLE,
                    JOptionPane.YES_NO_OPTION
            );
            if (result != JOptionPane.YES_OPTION) {
                return null;
            }
            return sourceDatabase.getIndex();
        }

        String message = selectedGames.size() == 1
                ? I18n.tr("pgn.t20.export.scope.one")
                : java.text.MessageFormat.format(
                        I18n.tr("pgn.t20.export.scope.many"),
                        selectedGames.size()
                );

        int choice = optionDialog(message, EXPORT_DIALOG_TITLE, EXPORT_SCOPE_OPTIONS);
        if (choice == EXPORT_OPT_SELECTION) {
            return new ArrayList<>(selectedGames);
        }
        if (choice == EXPORT_OPT_COMPLETE_DB) {
            return sourceDatabase.getIndex();
        }
        return null;
    }

    private String chooseExportFilename() {
        JFileChooser chooser = FileChooserFactory.create(model.getLastSaveDirPath());
        FileNameExtensionFilter pgnFilter = new FileNameExtensionFilter(I18n.tr("pgn.t10.filter.pgn"), "pgn");
        FileNameExtensionFilter scidFilter = new FileNameExtensionFilter(I18n.tr("pgn.t10.filter.scid5"), "si5");
        FileNameExtensionFilter cbhFilter = new FileNameExtensionFilter(I18n.tr("pgn.t10.filter.cbh.classic"), "cbh");
        FileNameExtensionFilter twoCbhFilter = new FileNameExtensionFilter(I18n.tr("pgn.t10.filter.cbh.modern"), "2cbh");
        chooser.addChoosableFileFilter(pgnFilter);
        chooser.addChoosableFileFilter(scidFilter);
        chooser.addChoosableFileFilter(cbhFilter);
        chooser.addChoosableFileFilter(twoCbhFilter);
        chooser.setFileFilter(pgnFilter);
        chooser.setAcceptAllFileFilterUsed(false);

        int result;
        model.setShortcutsEnabled(false);
        try {
            result = chooser.showSaveDialog(model.mainFrameRef);
        } finally {
            model.setShortcutsEnabled(true);
        }
        if (result != JFileChooser.APPROVE_OPTION) {
            return null;
        }

        File selectedFile = chooser.getSelectedFile();
        if (selectedFile == null) {
            return null;
        }

        model.setLastSaveDirPath(chooser.getCurrentDirectory());
        String filename = selectedFile.getAbsolutePath();
        String lower = filename.toLowerCase();
        if (!lower.endsWith(".pgn") && !lower.endsWith(".si5")
                && !lower.endsWith(".cbh") && !lower.endsWith(".2cbh")) {
            if (chooser.getFileFilter() == scidFilter) {
                filename += ".si5";
            } else if (chooser.getFileFilter() == cbhFilter) {
                filename += ".cbh";
            } else if (chooser.getFileFilter() == twoCbhFilter) {
                filename += ".2cbh";
            } else {
                filename += ".pgn";
            }
        }
        return filename;
    }

    private int confirmDialog(String message, String title, int optionType) {
        model.setShortcutsEnabled(false);
        try {
            return JOptionPane.showConfirmDialog(model.mainFrameRef, message, title, optionType);
        } finally {
            model.setShortcutsEnabled(true);
        }
    }

    private int optionDialog(String message, String title, Object[] options) {
        model.setShortcutsEnabled(false);
        try {
            return JOptionPane.showOptionDialog(
                    model.mainFrameRef,
                    message,
                    title,
                    JOptionPane.YES_NO_CANCEL_OPTION,
                    JOptionPane.QUESTION_MESSAGE,
                    null,
                    options,
                    options[0]
            );
        } finally {
            model.setShortcutsEnabled(true);
        }
    }

    private static Path normalizeDbPath(Path path) {
        Path canonicalPath = path.toAbsolutePath().normalize();
        String filename = canonicalPath.toString();
        String lower = filename.toLowerCase();
        if (lower.endsWith(".sn5") || lower.endsWith(".sg5")) {
            return Path.of(filename.substring(0, filename.length() - 4) + ".si5");
        }
        if (lower.endsWith(".cbg") || lower.endsWith(".cba")
                || lower.endsWith(".cbp") || lower.endsWith(".cbt")
                || lower.endsWith(".cbc") || lower.endsWith(".cbs")) {
            return Path.of(filename.substring(0, filename.length() - 4) + ".cbh");
        }
        if (lower.endsWith(".2cbg") || lower.endsWith(".2cba") || lower.endsWith(".2lid")) {
            return Path.of(filename.substring(0, filename.length() - 5) + ".2cbh");
        }
        return canonicalPath;
    }

    private static boolean isSupportedDatabaseExtension(String lowerFilename) {
        return lowerFilename.endsWith(".pgn")
                || lowerFilename.endsWith(".si5")
                || lowerFilename.endsWith(".sn5")
                || lowerFilename.endsWith(".sg5")
                || isChessBaseExtension(lowerFilename);
    }

    private static boolean isChessBaseExtension(String lowerFilename) {
        return lowerFilename.endsWith(".cbh")
                || lowerFilename.endsWith(".cbg")
                || lowerFilename.endsWith(".cba")
                || lowerFilename.endsWith(".cbp")
                || lowerFilename.endsWith(".cbt")
                || lowerFilename.endsWith(".cbc")
                || lowerFilename.endsWith(".cbs")
                || lowerFilename.endsWith(".2cbh")
                || lowerFilename.endsWith(".2cbg")
                || lowerFilename.endsWith(".2cba")
                || lowerFilename.endsWith(".2lid");
    }

    // Open and scan a database file directly (shared by Database -> Open and drag-and-drop).
    public void openDatabaseFile(File selectedFile) {
        if (selectedFile == null || !selectedFile.exists()
                || !selectedFile.isFile() || !selectedFile.canRead()) {
            JOptionPane.showMessageDialog(model.mainFrameRef,
                    I18n.tr("pgn.t10.error.read.file"),
                    I18n.tr("common.error"),
                    JOptionPane.ERROR_MESSAGE);
            return;
        }

        File parentDir = selectedFile.getParentFile();
        if (parentDir != null) {
            model.setLastOpenedDirPath(parentDir);
        }

        String filename = selectedFile.getAbsolutePath();
        String lower = filename.toLowerCase(Locale.ROOT);
        if (!isSupportedDatabaseExtension(lower)) {
            JOptionPane.showMessageDialog(model.mainFrameRef,
                    I18n.tr("pgn.t10.error.unsupported.format"),
                    I18n.tr("common.error"),
                    JOptionPane.ERROR_MESSAGE);
            return;
        }

        try {
            ChessDatabase database = getDatabase(filename);
            ManagedScanWorker worker = new ManagedScanWorker(
                    database,
                    entriesFromWorker -> onScanPgnCompletion(database),
                    () -> cleanupAbortedOpen(database)
            );
            DialogProgress dlgProgress = new DialogProgress(model.mainFrameRef, worker, I18n.tr("pgn.t10.progress.scanning"));
            model.setShortcutsEnabled(false);
            try {
                worker.execute();
                dlgProgress.setVisible(true);
            } finally {
                model.setShortcutsEnabled(true);
            }
        } catch (Exception e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(model.mainFrameRef,
                    I18n.tr("pgn.t14.error.open.database"),
                    I18n.tr("common.error"),
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private void openAndScanPgn() {
        JFileChooser chooser = FileChooserFactory.create(model.getLastOpenedDirPath());
        FileNameExtensionFilter allDbsFilter = new FileNameExtensionFilter(
                I18n.tr("pgn.t10.filter.all.databases"), "pgn", "si5", "cbh", "2cbh");
        FileNameExtensionFilter pgnFilter = new FileNameExtensionFilter(I18n.tr("pgn.t10.filter.pgn"), "pgn");
        FileNameExtensionFilter scidFilter = new FileNameExtensionFilter(I18n.tr("pgn.t10.filter.scid5"), "si5");
        FileNameExtensionFilter cbFilter = new FileNameExtensionFilter(I18n.tr("pgn.t10.filter.cbh"), "cbh", "2cbh");
        chooser.addChoosableFileFilter(allDbsFilter);
        chooser.addChoosableFileFilter(pgnFilter);
        chooser.addChoosableFileFilter(scidFilter);
        chooser.addChoosableFileFilter(cbFilter);
        chooser.setFileFilter(allDbsFilter);
        chooser.setAcceptAllFileFilterUsed(true);
        try {
            model.setShortcutsEnabled(false);
            int result = chooser.showOpenDialog(model.mainFrameRef);
            model.setShortcutsEnabled(true);
            if (result != JFileChooser.APPROVE_OPTION) {
                return;
            }
            model.setLastOpenedDirPath(chooser.getCurrentDirectory());
            openDatabaseFile(chooser.getSelectedFile());
        } catch (Exception e) {
            model.setShortcutsEnabled(true);
            e.printStackTrace();
            JOptionPane.showMessageDialog(model.mainFrameRef,
                    I18n.tr("pgn.t14.error.open.database"),
                    I18n.tr("common.error"),
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private void onScanPgnCompletion(ChessDatabase database) {
        model.setActiveDatabase(database);

        if (database.getIndex().size() == 1) {
            openGame(database.getIndex().get(0));
        }
    }

    // ==== Save Game (Game -> Save Game), main function
    public ActionListener saveGame() {
        return e -> saveGame(model.getGameSession());
    }

    private void saveGame(GameSession gameSession) {
        ChessDatabase database = getCurrentDatabase();
        boolean isDbOpen = (database != null && database.isOpen());
        boolean isReadOnly = (isDbOpen && database.isReadOnly());
        PgnSourceReference source = gameSession.getPgnSourceReference();
        GameInfo currentGameInfo = null;

        if (isDbOpen && !isReadOnly && source != null && source.getDocumentPath().equals(database.getPath())) {
            for (GameInfo info : database.getIndex()) {
                if (info.getId().equals(source.getGameId().getValue())) {
                    currentGameInfo = info;
                    break;
                }
            }
        }

        boolean appendAllowed = !isReadOnly;
        boolean replaceAllowed = (isDbOpen && !isReadOnly && currentGameInfo != null);

        // show dialog
        model.setShortcutsEnabled(false);
        DialogSave dlgSave = new DialogSave(model.mainFrameRef, appendAllowed, replaceAllowed);
        dlgSave.setVisible(true);
        model.setShortcutsEnabled(true);
        int res = dlgSave.getResult();
        if (isReadOnly) {
            return;
        }
        if (res == DialogSave.SAVE_REPLACE && currentGameInfo != null) {
            replaceCurrentPgn(gameSession, database, currentGameInfo);
        } else if (res == DialogSave.SAVE_NEW_APPEND) {
            if (isDbOpen) {
                appendToCurrentPGN(gameSession);
            } else {
                createNewDatabaseAndSave(gameSession);
            }
        }
    }

    private void createNewDatabaseAndSave(GameSession gameSession) {
        try {
            String filename = chooseNewDbFilename();
            if (filename == null) {
                return;
            }

            ChessDatabase database = createAndActivateDb(filename);

            ChessSaveGameWorker worker = new ChessSaveGameWorker(database, gameSession.getGame(), (savedInfo, error) -> {
                if (error != null) {
                    error.printStackTrace();
                    JOptionPane.showMessageDialog(model.mainFrameRef,
                            I18n.tr("pgn.t10.error.save.new.database"),
                            I18n.tr("common.error"),
                            JOptionPane.ERROR_MESSAGE);
                } else if (savedInfo != null) {
                    setCurrentSessionSource(gameSession, database, savedInfo);
                }
            });
            DialogProgress dlgProgress = new DialogProgress(model.mainFrameRef, worker, I18n.tr("pgn.t10.progress.saving.game"));
            try {
                model.setShortcutsEnabled(false);
                worker.execute();
                dlgProgress.setVisible(true);
            } finally {
                model.setShortcutsEnabled(true);
            }
        } catch (Exception e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(model.mainFrameRef,
                    I18n.tr("pgn.t10.error.save.new.database"),
                    I18n.tr("common.error"),
                    JOptionPane.ERROR_MESSAGE);
        }
    }


    // save, case c) Append to current PGN
    public void appendToCurrentPGN() {
        appendToCurrentPGN(model.getGameSession());
    }

    private void appendToCurrentPGN(GameSession gameSession) {
        Game g = gameSession.getGame();
        ChessDatabase database = getCurrentDatabase();
        if (database == null) {
            JOptionPane.showMessageDialog(model.mainFrameRef,
                    I18n.tr("pgn.t10.error.no.database"),
                    I18n.tr("common.error"),
                    JOptionPane.ERROR_MESSAGE);
            return;
        }
        if (database.isReadOnly()) {
            JOptionPane.showMessageDialog(model.mainFrameRef,
                    I18n.tr("pgn.t10.error.save.readonly"),
                    I18n.tr("pgn.t10.readonly.title"),
                    JOptionPane.ERROR_MESSAGE);
            return;
        }
        ChessSaveGameWorker worker = new ChessSaveGameWorker(database, g, (savedInfo, error) -> {
            if (error != null) {
                error.printStackTrace();
                JOptionPane.showMessageDialog(model.mainFrameRef,
                        I18n.tr("pgn.t10.error.save.game"),
                        I18n.tr("common.error"),
                        JOptionPane.ERROR_MESSAGE);
            } else if (savedInfo != null) {
                setCurrentSessionSource(gameSession, database, savedInfo);
            }
        });
        DialogProgress dlgProgress = new DialogProgress(model.mainFrameRef, worker, I18n.tr("pgn.t10.progress.saving.game"));
        worker.execute();
        dlgProgress.setVisible(true);
    }

    public void replaceCurrentPgn(ChessDatabase database, GameInfo currentGameInfo) {
        replaceCurrentPgn(model.getGameSession(), database, currentGameInfo);
    }

    private void replaceCurrentPgn(GameSession gameSession,
                                   ChessDatabase database,
                                   GameInfo currentGameInfo) {
        if (database == null || database.isReadOnly()) {
            JOptionPane.showMessageDialog(model.mainFrameRef,
                    I18n.tr("pgn.t10.error.save.readonly"),
                    I18n.tr("pgn.t10.readonly.title"),
                    JOptionPane.ERROR_MESSAGE);
            return;
        }
        ChessReplaceGameWorker worker = new ChessReplaceGameWorker(database, gameSession.getGame(), currentGameInfo,
                resultString -> onReplaceCurrentPgnFinished(
                        gameSession, database, currentGameInfo, resultString));
        DialogProgress dlgProgress = new DialogProgress(model.mainFrameRef, worker, I18n.tr("pgn.t10.progress.replacing.game"));
        worker.execute();
        dlgProgress.setVisible(true);
    }

    public void onReplaceCurrentPgnFinished(String resultString) {
        GameSession gameSession = model.getGameSession();
        PgnSourceReference source = gameSession.getPgnSourceReference();
        ChessDatabase database = getCurrentDatabase();
        if (source == null || database == null) {
            return;
        }
        GameInfo targetInfo = null;
        for (GameInfo info : database.getIndex()) {
            if (info.getId().equals(source.getGameId().getValue())) {
                targetInfo = info;
                break;
            }
        }
        if (targetInfo != null) {
            onReplaceCurrentPgnFinished(gameSession, database, targetInfo, resultString);
        }
    }

    private void onReplaceCurrentPgnFinished(GameSession gameSession,
                                             ChessDatabase database,
                                             GameInfo currentGameInfo,
                                             String resultString) {
        if (!REPLACE_RESULT_SUCCESS.equals(resultString)) {
            String msg = I18n.tr("pgn.t10.error.replace.game");
            if (!REPLACE_RESULT_CANCELLED.equals(resultString) && resultString != null) {
                msg += "\n" + resultString;
            }
            JOptionPane.showMessageDialog(null,
                    msg,
                    I18n.tr("common.error"),
                    JOptionPane.ERROR_MESSAGE);
            return;
        }

        // Resolve the post-replace live entry by UUID instead of trusting stale offsets.
        UUID gameId = (currentGameInfo != null) ? currentGameInfo.getId() : null;
        GameInfo freshInfo = findGameInfoById(database, gameId);
        if (freshInfo == null) {
            return;
        }

        try {
            model.setGame(gameSession, database.loadGame(freshInfo));
            setCurrentSessionSource(gameSession, database, freshInfo);
        } catch (IOException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(model.mainFrameRef,
                    I18n.tr("pgn.t10.error.reload.replaced"),
                    I18n.tr("common.error"),
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private GameInfo findGameInfoById(ChessDatabase database, UUID gameId) {
        if (database == null || gameId == null) {
            return null;
        }
        for (GameInfo info : database.getIndex()) {
            if (gameId.equals(info.getId())) {
                return info;
            }
        }
        return null;
    }

    public void reloadPgn() {
        ChessDatabase database = getCurrentDatabase();
        if (database == null) {
            return;
        }
        ChessScanWorker worker = new ChessScanWorker(database, entriesFromWorker -> { });
        DialogProgress dlgProgress = new DialogProgress(model.mainFrameRef, worker, I18n.tr("pgn.t10.progress.scanning"));
        worker.execute();
        dlgProgress.setVisible(true);
    }

    public ActionListener showDatabase() {
        return e -> toggleDbSidebar();
    }

    public void toggleDbSidebar() {
        if (!model.isDatabaseOpen()) {
            return;
        }

        if (model.getDbSidebarState() == SidebarState.EXPANDED) {
            model.setDbSidebarState(SidebarState.COLLAPSED);
        } else {
            model.setDbSidebarState(SidebarState.EXPANDED);
        }
    }

    public void setDbSidebarState(SidebarState state) {
        model.setDbSidebarState(state);
    }

    // Focus an existing tab for this database game, or open it in a new tab.
    public void openGame(GameInfo gameInfo) {
        ChessDatabase database = getCurrentDatabase();
        if (database == null || !database.isOpen() || gameInfo == null) {
            return;
        }

        GameSession existing = findOpenSession(database, gameInfo);
        if (existing != null) {
            model.setGameSession(existing);
            return;
        }

        try {
            openGameInNewSession(database, gameInfo);
        } catch (IOException ex) {
            ex.printStackTrace();
        }
    }

    // Open each game in order (reusing any already-open tab); the last game stays active.
    public void openGames(List<GameInfo> games) {
        if (games == null || games.isEmpty()) {
            return;
        }
        for (GameInfo gameInfo : games) {
            openGame(gameInfo);
        }
    }

    private GameSession findOpenSession(ChessDatabase database, GameInfo gameInfo) {
        Workspace workspace = model.getWorkspace();
        if (workspace == null || database.getPath() == null || gameInfo.getId() == null) {
            return null;
        }

        Path dbPath = database.getPath().toAbsolutePath().normalize();
        UUID targetId = gameInfo.getId();

        for (GameSession session : workspace.getSessions()) {
            PgnSourceReference ref = session.getPgnSourceReference();
            if (ref == null || ref.getDocumentPath() == null || ref.getGameId() == null) {
                continue;
            }

            Path refPath = ref.getDocumentPath().toAbsolutePath().normalize();
            if (refPath.equals(dbPath) && targetId.equals(ref.getGameId().getValue())) {
                return session;
            }
        }
        return null;
    }

    public void deleteGame(GameInfo gameInfo) {
        ChessDatabase database = getCurrentDatabase();
        if (database == null) {
            throw new IllegalStateException(I18n.tr("pgn.t10.error.no.database"));
        }
        if (database.isReadOnly()) {
            throw new UnsupportedOperationException(I18n.tr("pgn.error.readonly.delete"));
        }
        try {
            database.deleteGame(gameInfo);
        } catch (IOException exception) {
            throw new RuntimeException(exception);
        }
    }

    public void deleteGames(List<GameInfo> games) {
        if (games == null || games.isEmpty()) {
            return;
        }
        ChessDatabase database = getCurrentDatabase();
        if (database == null) {
            throw new IllegalStateException(I18n.tr("pgn.t10.error.no.database"));
        }
        if (database.isReadOnly()) {
            throw new UnsupportedOperationException(I18n.tr("pgn.error.readonly.delete"));
        }
        try {
            database.deleteGames(games);
        } catch (IOException exception) {
            throw new RuntimeException(exception);
        }
    }

    public Game loadGameAt(int index) {
        ChessDatabase database = getCurrentDatabase();
        if (database == null) {
            return null;
        }
        try {
            if (index >= 0 && index < database.getIndex().size()) {
                return database.loadGame(index);
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
        return null;
    }

    public ActionListener goToNextGameInDatabase() {
        return e -> {
            GameSession gameSession = model.getGameSession();
            ChessDatabase database = getCurrentDatabase();
            if (database == null) {
                return;
            }
            int currentIdx = getCurrentSessionGameIndex(gameSession, database);
            int nextIdx = currentIdx + 1;
            if (nextIdx >= 0 && nextIdx < database.getIndex().size()) {
                GameInfo nextInfo = database.getIndex().get(nextIdx);
                navigateSessionToGame(gameSession, database, nextInfo);
            }
        };
    }

    public ActionListener goToPrevGameInDatabase() {
        return e -> {
            GameSession gameSession = model.getGameSession();
            ChessDatabase database = getCurrentDatabase();
            if (database == null) {
                return;
            }
            int currentIdx = getCurrentSessionGameIndex(gameSession, database);
            int prevIdx = currentIdx - 1;
            if (prevIdx >= 0 && prevIdx < database.getIndex().size()) {
                GameInfo prevInfo = database.getIndex().get(prevIdx);
                navigateSessionToGame(gameSession, database, prevInfo);
            }
        };
    }

    private void navigateSessionToGame(GameSession gameSession,
                                       ChessDatabase database,
                                       GameInfo targetInfo) {
        // Focus existing tab if this database game is already open elsewhere.
        GameSession existing = findOpenSession(database, targetInfo);
        if (existing != null && existing != gameSession) {
            model.setGameSession(existing);
            return;
        }
        try {
            Game g = database.loadGame(targetInfo);
            model.setGame(gameSession, g);
            setCurrentSessionSource(gameSession, database, targetInfo);
        } catch (IOException ex) {
            ex.printStackTrace();
        }
    }

    private int getCurrentSessionGameIndex(GameSession session, ChessDatabase database) {
        if (session == null || session.getPgnSourceReference() == null || database == null) {
            return -1;
        }
        UUID gameId = session.getPgnSourceReference().getGameId().getValue();
        ArrayList<GameInfo> index = database.getIndex();
        for (int i = 0; i < index.size(); i++) {
            if (index.get(i).getId().equals(gameId)) {
                return i;
            }
        }
        return -1;
    }

    private GameInfo getCurrentSessionGameInfo(ChessDatabase database) {
        GameSession session = model.getGameSession();
        int idx = getCurrentSessionGameIndex(session, database);
        if (idx >= 0 && idx < database.getIndex().size()) {
            return database.getIndex().get(idx);
        }
        return null;
    }

    private ChessDatabase getDatabase(String filename) {
        return model.getWorkspace().getOrCreateDatabase(Path.of(filename));
    }

    private ChessDatabase getCurrentDatabase() {
        return model.getActiveDatabase();
    }

    private void openGameInNewSession(ChessDatabase database, GameInfo gameInfo)
            throws IOException {
        GameSession session = model.openGameInNewSession(database.loadGame(gameInfo));
        long rev = database.getRevision();
        session.setPgnSourceReference(new PgnSourceReference(database.getPath(), gameInfo.getId(), rev));
    }

    private void setCurrentSessionSource(GameSession gameSession,
                                         ChessDatabase database,
                                         GameInfo gameInfo) {
        long rev = database.getRevision();
        gameSession.setPgnSourceReference(new PgnSourceReference(database.getPath(), gameInfo.getId(), rev));
        gameSession.markClean();
    }

    private void cleanupAbortedOpen(ChessDatabase database) {
        if (database == null || database == model.getActiveDatabase()) {
            return;
        }
        Workspace workspace = model.getWorkspace();
        if (workspace != null) {
            workspace.closeAndRemoveDatabase(database.getPath());
        }
    }

    private static void closeDbQuietly(ChessDatabase database) {
        if (database == null) {
            return;
        }
        try {
            database.close();
        } catch (IOException ignored) {
        }
    }

    private enum ScanCleanupState {
        PENDING,
        RUNNING,
        FINISHED,
        CLEANED
    }

    // Runs abort cleanup on EDT only once doInBackground() exited or never started,
    // so a cancel never closes a database the scan is still reading.
    //   PENDING --start--> RUNNING --exit--> FINISHED --abort--> CLEANED
    //   PENDING --cancel before start-----------------> CLEANED
    private static final class ManagedScanWorker extends ChessScanWorker {

        private final AtomicReference<ScanCleanupState> state =
                new AtomicReference<>(ScanCleanupState.PENDING);
        private final Runnable onAbort;
        private volatile boolean failed;

        private ManagedScanWorker(ChessDatabase database,
                                  ChessScanListener listener,
                                  Runnable onAbort) {
            super(database, listener);
            this.onAbort = onAbort;
        }

        @Override
        protected ArrayList<GameInfo> doInBackground() throws Exception {
            if (!state.compareAndSet(ScanCleanupState.PENDING, ScanCleanupState.RUNNING)) {
                return new ArrayList<>();
            }
            try {
                return super.doInBackground();
            } catch (Exception | Error e) {
                failed = true;
                throw e;
            } finally {
                state.set(ScanCleanupState.FINISHED);
                SwingUtilities.invokeLater(this::cleanupIfAborted);
            }
        }

        @Override
        protected void done() {
            super.done();
            SwingUtilities.invokeLater(this::cleanupIfAborted);
        }

        private void cleanupIfAborted() {
            if (!isCancelled() && !failed) {
                return;
            }
            if (state.compareAndSet(ScanCleanupState.FINISHED, ScanCleanupState.CLEANED)
                    || state.compareAndSet(ScanCleanupState.PENDING, ScanCleanupState.CLEANED)) {
                onAbort.run();
            }
        }
    }
}
