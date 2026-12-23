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

import org.asdfjkl.jfxchess.lib.BookBuildResult;
import org.asdfjkl.jfxchess.lib.ChessDatabase;
import org.asdfjkl.jfxchess.lib.EmbeddedOpeningBook;
import org.asdfjkl.jfxchess.lib.GameInfo;
import org.asdfjkl.jfxchess.lib.PlayerDirectory;
import org.asdfjkl.jfxchess.lib.PlayerReport;
import org.asdfjkl.jfxchess.lib.PlayerReportJsonCodec;
import org.asdfjkl.jfxchess.lib.PlayerSide;
import org.asdfjkl.jfxchess.lib.PlayerSummary;
import org.asdfjkl.jfxchess.lib.PolyglotExtBuilder;

import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.Window;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

// Coordinator for Player Report selection, generation, window lifecycle, and exports.
public class Controller_Report {

    private static final String DIALOG_TITLE = "Player Report";
    private static final int DEFAULT_BOOK_PLIES = EmbeddedOpeningBook.DEFAULT_MAX_PLIES;

    private final Model_JFXChess model;
    private final List<Frame_PlayerReport> openFrames = new ArrayList<>();

    private ChessDatabase cachedDirDb;
    private long cachedDirRevision = -1L;
    private PlayerDirectory cachedDirectory;

    public Controller_Report(Model_JFXChess model) {
        this.model = Objects.requireNonNull(model, "model");
    }

    public void openPlayerSelector() {
        ChessDatabase db = model.getActiveDatabase();
        if (db == null || !db.isOpen()) {
            JOptionPane.showMessageDialog(
                    model.mainFrameRef,
                    "Open a database first to generate a Player Report.",
                    DIALOG_TITLE,
                    JOptionPane.INFORMATION_MESSAGE
            );
            return;
        }

        if (cachedDirDb == db && cachedDirectory != null && cachedDirRevision == db.getRevision()) {
            showSelectorDialog(db, cachedDirectory);
            return;
        }

        PlayerDirectoryWorker worker = new PlayerDirectoryWorker(
                db,
                model.mainFrameRef,
                directory -> {
                    cachedDirDb = db;
                    cachedDirRevision = db.getRevision();
                    cachedDirectory = directory;
                    showSelectorDialog(db, directory);
                }
        );

        DialogProgress dlg = new DialogProgress(model.mainFrameRef, worker, "Scanning Players");
        model.setShortcutsEnabled(false);
        try {
            worker.execute();
            dlg.setVisible(true);
        } finally {
            model.setShortcutsEnabled(true);
        }
    }

    public void openReportForGame(GameInfo info, PlayerSide side) {
        ChessDatabase db = model.getActiveDatabase();
        if (db == null || !db.isOpen() || info == null || side == null) {
            return;
        }
        PlayerSummary target = db.playerFromGame(info, side);
        if (target == null) {
            return;
        }
        generateReport(db, List.of(target), DEFAULT_BOOK_PLIES);
    }

    public void openSavedReport() {
        JFileChooser chooser = FileChooserFactory.create(model.getLastOpenedDirPath());
        FileNameExtensionFilter jsonFilter = new FileNameExtensionFilter(
                "Player Report Files (*.jpr.json, *.json)", "json");
        chooser.setFileFilter(jsonFilter);
        chooser.setAcceptAllFileFilterUsed(true);

        int res;
        model.setShortcutsEnabled(false);
        try {
            res = chooser.showOpenDialog(model.mainFrameRef);
        } finally {
            model.setShortcutsEnabled(true);
        }
        if (res != JFileChooser.APPROVE_OPTION || chooser.getSelectedFile() == null) {
            return;
        }

        model.setLastOpenedDirPath(chooser.getCurrentDirectory());
        Path path = chooser.getSelectedFile().toPath();
        try {
            PlayerReport report = PlayerReportJsonCodec.readFile(path);
            showReportFrame(report, Frame_PlayerReport.SaveState.SAVED, path);
        } catch (Exception ex) {
            ex.printStackTrace();
            JOptionPane.showMessageDialog(
                    model.mainFrameRef,
                    "Error loading player report: " + ex.getMessage(),
                    DIALOG_TITLE,
                    JOptionPane.ERROR_MESSAGE
            );
        }
    }

    public boolean saveReport(Frame_PlayerReport frame) {
        if (frame == null) {
            return false;
        }
        PlayerReport report = frame.getReport();
        String defaultName = sanitizeFilename(report.getPlayerName()) + PlayerReportJsonCodec.FILE_EXTENSION;
        Path initial = frame.getSavedPath();

        File startDir = (initial != null && initial.getParent() != null)
                ? initial.getParent().toFile()
                : model.getLastSaveDirPath();
        JFileChooser chooser = FileChooserFactory.create(startDir);
        chooser.setDialogTitle("Save Player Report - " + report.getPlayerName());
        FileNameExtensionFilter jsonFilter = new FileNameExtensionFilter(
                "Player Report (*.jpr.json)", "json");
        chooser.setFileFilter(jsonFilter);
        chooser.setAcceptAllFileFilterUsed(true);
        chooser.setSelectedFile(new File(chooser.getCurrentDirectory(), defaultName));

        int res = chooser.showSaveDialog(frame);
        if (res != JFileChooser.APPROVE_OPTION || chooser.getSelectedFile() == null) {
            return false;
        }

        model.setLastSaveDirPath(chooser.getCurrentDirectory());
        Path target = Path.of(PlayerReportJsonCodec.normalizePath(
                chooser.getSelectedFile().getAbsolutePath()));
        if (!confirmOverwrite(frame, target)) {
            return false;
        }

        try {
            PlayerReportJsonCodec.writeFile(report, target);
            frame.markSaved(target);
            return true;
        } catch (Exception ex) {
            ex.printStackTrace();
            JOptionPane.showMessageDialog(
                    frame,
                    "Error saving player report: " + ex.getMessage(),
                    DIALOG_TITLE,
                    JOptionPane.ERROR_MESSAGE
            );
            return false;
        }
    }

    public void exportDocx(PlayerReport report, Window owner) {
        String defaultName = sanitizeFilename(report.getPlayerName()) + "_Report.docx";
        Path target = chooseSavePath(owner, "Export Report to DOCX",
                "Word Document (*.docx)", "docx", defaultName);
        if (target == null) {
            return;
        }
        target = Path.of(ReportDocxExporter.normalizePath(target.toString()));
        if (!confirmOverwrite(owner, target)) {
            return;
        }

        try {
            ReportDocxExporter.export(report, target);
            JOptionPane.showMessageDialog(
                    owner,
                    "Exported editable report to:\n" + target,
                    "Export DOCX",
                    JOptionPane.INFORMATION_MESSAGE
            );
        } catch (Exception ex) {
            ex.printStackTrace();
            JOptionPane.showMessageDialog(
                    owner,
                    "Error exporting DOCX: " + ex.getMessage(),
                    "Export DOCX",
                    JOptionPane.ERROR_MESSAGE
            );
        }
    }

    public void exportPdf(PlayerReport report, Window owner) {
        String defaultName = sanitizeFilename(report.getPlayerName()) + "_Report.pdf";
        Path target = chooseSavePath(owner, "Export Report to PDF",
                "PDF Document (*.pdf)", "pdf", defaultName);
        if (target == null) {
            return;
        }
        target = Path.of(ReportPdfExporter.normalizePath(target.toString()));
        if (!confirmOverwrite(owner, target)) {
            return;
        }

        try {
            ReportPdfExporter.export(report, target);
            JOptionPane.showMessageDialog(
                    owner,
                    "Exported PDF report to:\n" + target,
                    "Export PDF",
                    JOptionPane.INFORMATION_MESSAGE
            );
        } catch (Exception ex) {
            ex.printStackTrace();
            JOptionPane.showMessageDialog(
                    owner,
                    "Error exporting PDF: " + ex.getMessage(),
                    "Export PDF",
                    JOptionPane.ERROR_MESSAGE
            );
        }
    }

    public void saveOpeningBook(PlayerReport report, PlayerSide side, Window owner) {
        EmbeddedOpeningBook book = report.getBook(side);
        if (book.isEmpty()) {
            JOptionPane.showMessageDialog(
                    owner,
                    "No opening moves recorded for " + side.name().toLowerCase() + " games.",
                    "Save Opening Book",
                    JOptionPane.INFORMATION_MESSAGE
            );
            return;
        }

        String sideTag = (side == PlayerSide.WHITE) ? "White" : "Black";
        String defaultName = sanitizeFilename(report.getPlayerName()) + "_" + sideTag + ".bin";
        Path target = chooseSavePath(owner, "Save " + sideTag + " Opening Book",
                "Extended Polyglot Book (*.bin)", "bin", defaultName);
        if (target == null) {
            return;
        }
        target = Path.of(PolyglotExtBuilder.normalizeBinPath(target.toString()));
        if (!confirmOverwrite(owner, target)) {
            return;
        }

        try {
            BookBuildResult res = PolyglotExtBuilder.writeEmbeddedBook(book, target, null);
            int loadNow = JOptionPane.showConfirmDialog(
                    owner,
                    "Saved " + sideTag + " opening book (" + res.getPositionsWritten()
                            + " positions, " + res.getEntriesWritten() + " move entries).\n"
                            + "Load it into the Opening Book panel now?",
                    "Opening Book Saved",
                    JOptionPane.YES_NO_OPTION,
                    JOptionPane.INFORMATION_MESSAGE
            );
            if (loadNow == JOptionPane.YES_OPTION) {
                model.setBook(target.toFile());
            }
        } catch (Exception ex) {
            ex.printStackTrace();
            JOptionPane.showMessageDialog(
                    owner,
                    "Error saving opening book: " + ex.getMessage(),
                    "Save Opening Book",
                    JOptionPane.ERROR_MESSAGE
            );
        }
    }

    // Prompt user to save any open unsaved Player Reports on app exit; return false to abort exit.
    public boolean confirmExit(Window owner) {
        List<Frame_PlayerReport> unsaved = new ArrayList<>();
        for (Frame_PlayerReport frame : openFrames) {
            if (frame.isDisplayable() && frame.isUnsaved()) {
                unsaved.add(frame);
            }
        }

        if (!unsaved.isEmpty()) {
            String msg = (unsaved.size() == 1)
                    ? ("There is 1 unsaved Player Report (" + unsaved.get(0).getReport().getPlayerName()
                    + "). Save before exiting?")
                    : ("There are " + unsaved.size() + " unsaved Player Reports open. Save them before exiting?");
            int choice = JOptionPane.showConfirmDialog(
                    owner,
                    msg,
                    "Unsaved Player Reports",
                    JOptionPane.YES_NO_CANCEL_OPTION,
                    JOptionPane.QUESTION_MESSAGE
            );
            if (choice == JOptionPane.CANCEL_OPTION || choice == JOptionPane.CLOSED_OPTION) {
                return false;
            }
            if (choice == JOptionPane.YES_OPTION) {
                for (Frame_PlayerReport frame : unsaved) {
                    frame.toFront();
                    // Abort exit before disposing any frames if Save is cancelled or fails.
                    if (!saveReport(frame)) {
                        return false;
                    }
                }
            }
        }

        for (Frame_PlayerReport frame : new ArrayList<>(openFrames)) {
            frame.dispose();
        }
        openFrames.clear();
        return true;
    }

    public void updateLookAndFeel() {
        for (Frame_PlayerReport frame : new ArrayList<>(openFrames)) {
            if (frame.isDisplayable()) {
                SwingUtilities.updateComponentTreeUI(frame);
                frame.invalidate();
                frame.validate();
                frame.repaint();
            }
        }
    }

    public void invalidateCache() {
        cachedDirDb = null;
        cachedDirRevision = -1L;
        cachedDirectory = null;
    }

    private void showSelectorDialog(ChessDatabase db, PlayerDirectory directory) {
        if (directory.size() == 0) {
            JOptionPane.showMessageDialog(
                    model.mainFrameRef,
                    "No players found in the open database.",
                    DIALOG_TITLE,
                    JOptionPane.INFORMATION_MESSAGE
            );
            return;
        }

        String dbName = (db.getPath() != null && db.getPath().getFileName() != null)
                ? db.getPath().getFileName().toString()
                : db.getFilename();

        DialogSelectPlayer dlg = new DialogSelectPlayer(model.mainFrameRef, dbName, directory);
        model.setShortcutsEnabled(false);
        try {
            dlg.setVisible(true);
        } finally {
            model.setShortcutsEnabled(true);
        }

        if (!dlg.isConfirmed()) {
            return;
        }
        List<PlayerSummary> selected = dlg.getSelectedPlayers();
        if (selected.isEmpty()) {
            return;
        }
        generateReport(db, selected, dlg.getBookMaxPlies());
    }

    private void generateReport(ChessDatabase db, List<PlayerSummary> targets, int bookMaxPlies) {
        PlayerReportWorker worker = new PlayerReportWorker(
                db,
                targets,
                bookMaxPlies,
                model.mainFrameRef,
                report -> showReportFrame(report, Frame_PlayerReport.SaveState.UNSAVED, null)
        );

        DialogProgress dlg = new DialogProgress(model.mainFrameRef, worker, "Generating Player Report");
        model.setShortcutsEnabled(false);
        try {
            worker.execute();
            dlg.setVisible(true);
        } finally {
            model.setShortcutsEnabled(true);
        }
    }

    private void showReportFrame(PlayerReport report,
                                 Frame_PlayerReport.SaveState state,
                                 Path savedPath) {
        Frame_PlayerReport frame = new Frame_PlayerReport(
                model.mainFrameRef,
                report,
                state,
                savedPath,
                this,
                openFrames::remove
        );
        openFrames.add(frame);
        frame.setVisible(true);
    }

    private Path chooseSavePath(Window owner,
                                String title,
                                String filterLabel,
                                String extension,
                                String defaultName) {
        JFileChooser chooser = FileChooserFactory.create(model.getLastSaveDirPath());
        chooser.setDialogTitle(title);
        FileNameExtensionFilter filter = new FileNameExtensionFilter(filterLabel, extension);
        chooser.setFileFilter(filter);
        chooser.setAcceptAllFileFilterUsed(true);
        chooser.setSelectedFile(new File(chooser.getCurrentDirectory(), defaultName));

        int res = chooser.showSaveDialog(owner);
        if (res != JFileChooser.APPROVE_OPTION || chooser.getSelectedFile() == null) {
            return null;
        }
        model.setLastSaveDirPath(chooser.getCurrentDirectory());
        return chooser.getSelectedFile().toPath();
    }

    private static boolean confirmOverwrite(Window owner, Path target) {
        if (!Files.exists(target)) {
            return true;
        }
        int res = JOptionPane.showConfirmDialog(
                owner,
                "File already exists. Overwrite?",
                "Confirm Overwrite",
                JOptionPane.YES_NO_OPTION
        );
        return res == JOptionPane.YES_OPTION;
    }

    private static String sanitizeFilename(String raw) {
        if (raw == null || raw.isBlank()) {
            return "player_report";
        }
        String cleaned = raw.trim().replaceAll("[^a-zA-Z0-9._-]+", "_");
        cleaned = cleaned.replaceAll("^_+|_+$", "");
        return cleaned.isEmpty() ? "player_report" : cleaned;
    }
}
