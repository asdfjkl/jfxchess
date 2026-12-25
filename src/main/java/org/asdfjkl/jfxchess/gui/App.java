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

import javax.swing.*;
import java.awt.*;

public class App {

    private ApplicationModel applicationModel;

    public static void main(String[] args) {
        MacOsIntegration.configureEarlyProperties();

        SwingUtilities.invokeLater(() -> {
            new App().start();
        });
    }

    private void start() {

        // Load the saved language before creating the model and its bot engines.
        AppConfigStore.ConfigData savedConfig = AppConfigStore.load();
        I18n.setLanguage(savedConfig != null ? savedConfig.language : "en");

        Model_JFXChess model = new Model_JFXChess();
        applicationModel = new ApplicationModel();
        model.setWorkspace(applicationModel.getWorkspace());
        model.restorePreferencesAndSessions();
        I18n.setLanguage(model.getLanguage());
        if (applicationModel.getWorkspace().getSessions().isEmpty()) {
            model.openGameInNewSession(model.getGame());
        }
        try {
            UIManager.setLookAndFeel(Model_JFXChess.resolveLafClassName(model.getLookAndFeel()));
        } catch (Exception e) {
            e.printStackTrace();
        }
        View_MainFrame frame = new View_MainFrame(model);
        model.mainFrameRef = frame;
        java.net.URL dockIconUrl = App.class.getResource("/icons/app_icon@3x.png");
        if (dockIconUrl != null) {
            MacOsIntegration.installDevDockIcon(new ImageIcon(dockIconUrl).getImage());
        }
        frame.setGeometry(model.getScreenGeometry());
        model.setGame(model.getGame());
        frame.setVisible(true);
        SwingUtilities.invokeLater(() -> {
            frame.applyDividerLocations(
                    model.getHorizontalDividerRatio(),
                    model.getVerticalDividerRatio()
            );
            model.restoreDatabaseWithProgress(frame);
            if (model.isDatabaseModifiedWarning()) {
                model.setDatabaseModifiedWarning(false);
                JOptionPane.showMessageDialog(frame,
                        I18n.tr("database.modified.message"),
                        I18n.tr("database.modified.title"),
                        JOptionPane.INFORMATION_MESSAGE);
            }
        });
        // trigger custom font update
        if(model.isUseCustomFontSizeMoveView()) {
            model.setFontSizeMoveView(model.getFontSizeMoveView());
        }
        if(model.isUseCustomFontSizeEngineOutput()) {
            model.setFontSizeEngineOutput(model.getFontSizeEngineOutput());
        }
    }

}