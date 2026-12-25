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

    private static final String DIALOG_TITLE = I18n.tr("report.title");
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
                    I18n.tr("report.open.database.first"),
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

        DialogProgress dlg = new DialogProgress(model.mainFrameRef, worker, I18n.tr("report.scanning.players"));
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
                I18n.tr("report.file.filter"), "json");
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
                    I18n.tr("report.error.loading"),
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
        chooser.setDialogTitle(I18n.tr("report.save.title") + " - " + report.getPlayerName());
        FileNameExtensionFilter jsonFilter = new FileNameExtensionFilter(
                I18n.tr("report.save.filter"), "json");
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
                    I18n.tr("report.error.saving"),
                    DIALOG_TITLE,
                    JOptionPane.ERROR_MESSAGE
            );
            return false;
        }
    }

    public void exportDocx(PlayerReport report, Window owner) {
        String defaultName = sanitizeFilename(report.getPlayerName()) + "_Report.docx";
        Path target = chooseSavePath(owner, I18n.tr("report.export.docx.title"),
                I18n.tr("report.export.docx.filter"), "docx", defaultName);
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
                    I18n.tr("report.export.docx.success") + "\n" + target,
                    I18n.tr("report.export.docx"),
                    JOptionPane.INFORMATION_MESSAGE
            );
        } catch (Exception ex) {
            ex.printStackTrace();
            JOptionPane.showMessageDialog(
                    owner,
                    I18n.tr("report.export.docx.error"),
                    I18n.tr("report.export.docx"),
                    JOptionPane.ERROR_MESSAGE
            );
        }
    }

    public void exportPdf(PlayerReport report, Window owner) {
        String defaultName = sanitizeFilename(report.getPlayerName()) + "_Report.pdf";
        Path target = chooseSavePath(owner, I18n.tr("report.export.pdf.title"),
                I18n.tr("report.export.pdf.filter"), "pdf", defaultName);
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
                    I18n.tr("report.export.pdf.success") + "\n" + target,
                    I18n.tr("report.export.pdf"),
                    JOptionPane.INFORMATION_MESSAGE
            );
        } catch (Exception ex) {
            ex.printStackTrace();
            JOptionPane.showMessageDialog(
                    owner,
                    I18n.tr("report.export.pdf.error"),
                    I18n.tr("report.export.pdf"),
                    JOptionPane.ERROR_MESSAGE
            );
        }
    }

    public void saveOpeningBook(PlayerReport report, PlayerSide side, Window owner) {
        EmbeddedOpeningBook book = report.getBook(side);
        if (book.isEmpty()) {
            JOptionPane.showMessageDialog(
                    owner,
                    String.format(I18n.tr("report.book.no.moves"), I18n.tr(side == PlayerSide.WHITE ? "common.white" : "common.black")),
                    I18n.tr("report.book.save"),
                    JOptionPane.INFORMATION_MESSAGE
            );
            return;
        }

        String sideTag = (side == PlayerSide.WHITE) ? "White" : "Black";
        String sideLabel = I18n.tr(side == PlayerSide.WHITE
                ? "report.book.side.white" : "report.book.side.black");
        String defaultName = sanitizeFilename(report.getPlayerName()) + "_" + sideTag + ".bin";
        Path target = chooseSavePath(owner,
                String.format(I18n.tr("report.book.save.title"), sideLabel),
                I18n.tr("report.book.save.filter"), "bin", defaultName);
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
                    String.format(I18n.tr("report.book.saved.prompt"),
                            I18n.tr(side == PlayerSide.WHITE ? "common.white" : "common.black"),
                            res.getPositionsWritten(), res.getEntriesWritten()),
                    I18n.tr("report.book.saved.title"),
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
                    I18n.tr("report.book.error.saving"),
                    I18n.tr("report.book.save"),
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
                    ? String.format(I18n.tr("report.exit.one.unsaved"), unsaved.get(0).getReport().getPlayerName())
                    : String.format(I18n.tr("report.exit.many.unsaved"), unsaved.size());
            int choice = JOptionPane.showConfirmDialog(
                    owner,
                    msg,
                    I18n.tr("report.unsaved.title"),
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
                    I18n.tr("report.no.players"),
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

        DialogProgress dlg = new DialogProgress(model.mainFrameRef, worker, I18n.tr("report.generating"));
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
                I18n.tr("report.overwrite.message"),
                I18n.tr("report.overwrite.title"),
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
