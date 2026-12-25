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

import org.asdfjkl.jfxchess.lib.PlayerReport;
import org.asdfjkl.jfxchess.lib.PlayerSide;

import javax.swing.ImageIcon;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Image;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Objects;
import java.util.function.Consumer;

// Modeless standalone window hosting a View_PlayerReport beside the main chessboard window.
public class Frame_PlayerReport extends JFrame {

    public enum SaveState {
        UNSAVED,
        SAVED
    }

    private static final int DEFAULT_WIDTH = 940;
    private static final int DEFAULT_HEIGHT = 740;
    private static final int MIN_WIDTH = 660;
    private static final int MIN_HEIGHT = 480;
    private static final String CLOSE_PROMPT_TITLE = I18n.tr("report.unsaved.title");
    private static final String CLOSE_PROMPT_MESSAGE = I18n.tr("report.close.save.prompt");

    private final PlayerReport report;
    private final View_PlayerReport view;
    private final Controller_Report controller;
    private SaveState saveState;
    private Path savedPath;

    public Frame_PlayerReport(Window owner,
                              PlayerReport report,
                              SaveState initialState,
                              Path initialPath,
                              Controller_Report controller,
                              Consumer<Frame_PlayerReport> onClosed) {
        this.report = Objects.requireNonNull(report, "report");
        this.saveState = Objects.requireNonNull(initialState, "initialState");
        this.savedPath = initialPath;
        this.controller = controller;

        this.view = new View_PlayerReport(report, new View_PlayerReport.ActionHandler() {
            @Override
            public void onExportDocx() {
                controller.exportDocx(report, Frame_PlayerReport.this);
            }

            @Override
            public void onExportPdf() {
                controller.exportPdf(report, Frame_PlayerReport.this);
            }

            @Override
            public void onSaveBook(PlayerSide side) {
                controller.saveOpeningBook(report, side, Frame_PlayerReport.this);
            }

            @Override
            public void onSaveReport() {
                controller.saveReport(Frame_PlayerReport.this);
            }
        });

        initIcons();
        updateWindowTitle();
        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        setLayout(new BorderLayout());
        add(view, BorderLayout.CENTER);
        setSize(HighDPIHelper.scaleUI(DEFAULT_WIDTH), HighDPIHelper.scaleUI(DEFAULT_HEIGHT));
        setMinimumSize(new Dimension(HighDPIHelper.scaleUI(MIN_WIDTH), HighDPIHelper.scaleUI(MIN_HEIGHT)));
        if (owner != null) {
            setLocationRelativeTo(owner);
        }

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                handleWindowClosing();
            }

            @Override
            public void windowClosed(WindowEvent e) {
                if (onClosed != null) {
                    onClosed.accept(Frame_PlayerReport.this);
                }
            }
        });
    }

    public PlayerReport getReport() {
        return report;
    }

    public boolean isUnsaved() {
        return saveState == SaveState.UNSAVED;
    }

    public Path getSavedPath() {
        return savedPath;
    }

    public void markSaved(Path path) {
        this.savedPath = path;
        this.saveState = SaveState.SAVED;
        updateWindowTitle();
    }

    private void updateWindowTitle() {
        String suffix = (saveState == SaveState.UNSAVED) ? " *" : "";
        setTitle(I18n.tr("report.title") + " - " + report.getPlayerName() + suffix);
    }

    // Guard against discarding an unsaved report when closing the window directly.
    private void handleWindowClosing() {
        if (!isUnsaved()) {
            dispose();
            return;
        }

        int choice = JOptionPane.showConfirmDialog(
                this,
                CLOSE_PROMPT_MESSAGE,
                CLOSE_PROMPT_TITLE,
                JOptionPane.YES_NO_CANCEL_OPTION,
                JOptionPane.QUESTION_MESSAGE
        );

        if (choice == JOptionPane.YES_OPTION) {
            if (controller != null && controller.saveReport(this)) {
                dispose();
            }
            return;
        }

        if (choice == JOptionPane.NO_OPTION) {
            dispose();
        }
    }

    private void initIcons() {
        ArrayList<Image> icons = new ArrayList<>();
        addIconIfPresent(icons, "/icons/app_icon.png");
        addIconIfPresent(icons, "/icons/app_icon@2x.png");
        addIconIfPresent(icons, "/icons/app_icon@3x.png");
        if (!icons.isEmpty()) {
            setIconImages(icons);
        }
    }

    private static void addIconIfPresent(ArrayList<Image> target, String resource) {
        java.net.URL url = App.class.getResource(resource);
        if (url != null) {
            target.add(new ImageIcon(url).getImage());
        }
    }
}
