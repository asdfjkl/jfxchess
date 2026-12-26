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
import java.awt.event.*;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import com.formdev.flatlaf.extras.FlatSVGIcon;
import com.formdev.flatlaf.*;

public class View_MainFrame extends JFrame
        implements PropertyChangeListener {

    private final Model_JFXChess model;
    private final Controller_UI controller_UI;
    private final Controller_Engine controller_Engine;
    private final Controller_Pgn controller_Pgn;
    private final Controller_Report controller_Report;
    private final Workspace workspace;

    private static final int RAIL_ICON_SIZE_BASE = 16;
    private static final String DEFAULT_FONT_KEY = "defaultFont";

    private BrowserTabBar browserTabBar;
    private JPanel tabContentPanel;
    private CardLayout cardLayout;
    private View_Database viewDatabase;
    private ExpandableRightSidebarHost sidebarHost;
    private JToolBar mainToolBar;
    private FileDropTarget fileDropTarget;
    private boolean handlingPlusTab = false;
    private final Map<GameSession, View_GameTab> gameTabViews =
            new IdentityHashMap<>();
    private final PropertyChangeListener sessionListener = this::onSessionChanged;

    private JMenuItem jmiDbClose;
    private JMenuItem jmiImportGames;
    private JMenuItem jmiExportGames;
    private JMenuItem jmiPlayerReport;
    private JMenuItem jmiBrowseGames;
    private JMenuItem jmiNextGameinDatabase;
    private JMenuItem jmiPreviousGameinDatabase;

    private JToggleButton btnTbBrowseDatabase;
    private JButton btnTbDatabasePrevGame;
    private JButton btnTbDatabaseNextGame;

    private final int menuShortcutMask = MacOsIntegration.getMenuShortcutMask();
    private MacOsIntegration.DesktopSupport desktopSupport = MacOsIntegration.DesktopSupport.NONE;
    private boolean exiting = false;

    KeyStroke pasteKey = KeyStroke.getKeyStroke(KeyEvent.VK_V, menuShortcutMask);
    KeyStroke copyKey = KeyStroke.getKeyStroke(KeyEvent.VK_C, menuShortcutMask);
    KeyStroke openKey = KeyStroke.getKeyStroke(KeyEvent.VK_O, menuShortcutMask);
    KeyStroke saveKey = KeyStroke.getKeyStroke(KeyEvent.VK_S, menuShortcutMask);
    KeyStroke flipKey = KeyStroke.getKeyStroke(KeyEvent.VK_F, menuShortcutMask);
    KeyStroke setupPosKey = KeyStroke.getKeyStroke(KeyEvent.VK_E, menuShortcutMask);
    KeyStroke moveForwardKey = KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, 0);
    KeyStroke moveBackKey = KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, 0);
    KeyStroke seekFirstKey = KeyStroke.getKeyStroke(KeyEvent.VK_HOME, 0);
    KeyStroke seekEndKey = KeyStroke.getKeyStroke(KeyEvent.VK_END, 0);
    KeyStroke turnEngineOnKey = KeyStroke.getKeyStroke(KeyEvent.VK_A, menuShortcutMask);
    KeyStroke turnEngineOffKey = KeyStroke.getKeyStroke(
            MacOsIntegration.getStopEngineKeyCode(),
            menuShortcutMask
    );

    Map<KeyStroke, ActionListener> shortcuts = new HashMap<>();

    public View_MainFrame(Model_JFXChess model) {

        this.model = model;
        workspace = model.getWorkspace();
        if (workspace == null) {
            throw new IllegalStateException("View_MainFrame requires a workspace");
        }
        model.addListener(this);
        workspace.addPropertyChangeListener(this::workspacePropertyChange);

        addWindowListener(new WindowAdapter() {
            public void windowClosing(WindowEvent e) {
                if (requestExit()) {
                    System.exit(0);
                }
            }
        });

        controller_UI = new Controller_UI(model);
        controller_Engine = new Controller_Engine(model);
        controller_Pgn = new Controller_Pgn(model);
        controller_Report = new Controller_Report(model);

        KeyboardFocusManager.getCurrentKeyboardFocusManager()
                .addKeyEventDispatcher(e -> {

                    if (!model.getShortcutsEnabled()) {
                        return false;
                    }
                    if (e.getID() != KeyEvent.KEY_PRESSED) {
                        return false;
                    }
                    Window activeWin = KeyboardFocusManager
                            .getCurrentKeyboardFocusManager()
                            .getActiveWindow();
                    if (activeWin != null && activeWin != View_MainFrame.this) {
                        return false;
                    }
                    // Let Swing menus and popups handle navigation keys while open.
                    if (MenuSelectionManager.defaultManager().getSelectedPath().length > 0) {
                        return false;
                    }
                    KeyStroke ks = KeyStroke.getKeyStrokeForEvent(e);
                    ActionListener a = shortcuts.get(ks);
                    if (a != null) {
                        a.actionPerformed(new ActionEvent(
                                e.getSource(),
                                ActionEvent.ACTION_PERFORMED,
                                "shortcut"
                        ));
                        return true;
                    }
                    return false;
                });

        initUI();
    }

    private void initUI() {

        ArrayList<Image> icons = new ArrayList<>();

        icons.add(new ImageIcon(App.class.getResource("/icons/app_icon.png")).getImage());
        icons.add(new ImageIcon(App.class.getResource("/icons/app_icon@2x.png")).getImage());
        icons.add(new ImageIcon(App.class.getResource("/icons/app_icon@3x.png")).getImage());

        setTitle("JFXChess");
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setSize(1000, 700);
        setLocationRelativeTo(null);
        setIconImages(icons);

        // ===== Main Content =====
        JComponent mainContent = createMainContent();

        // ===== macOS Application Menu Handlers =====
        desktopSupport = MacOsIntegration.installDesktopHandlers(
                () -> controller_UI.showAbout().actionPerformed(
                        new ActionEvent(this, ActionEvent.ACTION_PERFORMED, "about")
                ),
                this::requestExit
        );

        // ===== Menu Bar =====
        setJMenuBar(createMenuBar());

        // ===== Tool Bar =====
        mainToolBar = createToolBar();
        mainToolBar.putClientProperty("JToolBar.isRollover", true);

        // ===== Key Shortcuts
        assignKeyShortcuts();

        // ===== Top Container (Toolbar + Content) =====
        JPanel topPanel = new JPanel(new BorderLayout());
        topPanel.add(mainToolBar, BorderLayout.NORTH);
        topPanel.add(mainContent, BorderLayout.CENTER);

        setContentPane(topPanel);
        fileDropTarget = FileDropTarget.install(
                this,
                controller_Pgn::openDatabaseFile
        );
        sidebarHost.setSidebarWidth(model.getDbSidebarWidth());
        updateDatabaseActionsState();
        syncDbSidebarState();
    }

    // ----------------------------------------------------
    // Menu Bar
    // ----------------------------------------------------

    private JMenuBar createMenuBar() {
        JMenuBar menuBar = new JMenuBar();

        JMenu gameMenu = new JMenu(I18n.tr("menu.game"));
        JMenuItem jmiNewGame = new JMenuItem(I18n.tr("menu.newGame"));
        jmiNewGame.addActionListener(controller_Engine.startNewGame());
        gameMenu.add(jmiNewGame);

        JMenuItem jmiSaveGame = new JMenuItem(I18n.tr("menu.saveGame"));
        gameMenu.add(jmiSaveGame);
        jmiSaveGame.addActionListener(controller_Pgn.saveGame());
        jmiSaveGame.setAccelerator(saveKey);
        gameMenu.addSeparator();
        JMenuItem jmiPrintGame = new JMenuItem(I18n.tr("menu.printGame"));
        gameMenu.add(jmiPrintGame);
        jmiPrintGame.addActionListener(controller_UI.printGame());
        JMenuItem jmiPrintPosition =  new JMenuItem(I18n.tr("menu.printPosition"));
        gameMenu.add(jmiPrintPosition);
        jmiPrintPosition.addActionListener(controller_UI.printFen());
        if (!desktopSupport.nativeQuit()) {
            gameMenu.addSeparator();
            JMenuItem jmiQuit = new JMenuItem(I18n.tr("menu.quit"));
            jmiQuit.addActionListener(e -> { dispatchEvent(new WindowEvent(this, WindowEvent.WINDOW_CLOSING)); });
            gameMenu.add(jmiQuit);
        }

        JMenu editMenu = new JMenu(I18n.tr("menu.edit"));
        JMenuItem jmiCopyGame = new JMenuItem(I18n.tr("menu.copyGame"));
        jmiCopyGame.addActionListener(controller_UI.copyPgnToClipboard());
        jmiCopyGame.setAccelerator(copyKey);
        editMenu.add(jmiCopyGame);
        JMenuItem jmiCopyFEN = new JMenuItem(I18n.tr("menu.copyPositionFen"));
        jmiCopyFEN.addActionListener(controller_UI.copyFenToClipboard());
        editMenu.add(jmiCopyFEN);

        JMenuItem jmiCopyImage = new JMenuItem(I18n.tr("menu.copyPositionImage"));
        jmiCopyImage.addActionListener(controller_UI.copyBitmapToClipboard());
        editMenu.add(jmiCopyImage);

        JMenuItem jmiPaste =  new JMenuItem(I18n.tr("menu.pasteGamePosition"));
        jmiPaste.addActionListener(controller_UI.pasteFenOrGame());
        jmiPaste.setAccelerator(pasteKey);
        editMenu.add(jmiPaste);
        editMenu.addSeparator();

        JMenuItem jmiEditGameData = new JMenuItem(I18n.tr("menu.editGameData"));
        jmiEditGameData.addActionListener(controller_UI.editGameData());
        editMenu.add(jmiEditGameData);

        JMenuItem jmiSetupPosition = new JMenuItem(I18n.tr("menu.setupPosition"));
        editMenu.add(jmiSetupPosition);
        jmiSetupPosition.addActionListener(controller_UI.setupNewPosition());
        jmiSetupPosition.setAccelerator(setupPosKey);
        editMenu.addSeparator();
        JMenuItem jmiFlipBoard = new JMenuItem(I18n.tr("menu.flipBoard"));
        editMenu.add(jmiFlipBoard);
        jmiFlipBoard.addActionListener(controller_UI.flipBoard());
        jmiFlipBoard.setAccelerator(flipKey);

        JMenu modeMenu = new JMenu(I18n.tr("menu.engine"));

        JMenuItem jmiStartEngine = new JMenuItem(I18n.tr("menu.startEngine"));
        jmiStartEngine.addActionListener(controller_Engine.startAnalysisMode());
        jmiStartEngine.setAccelerator(turnEngineOnKey);
        modeMenu.add(jmiStartEngine);
        JMenuItem jmiStopEngine = new JMenuItem(I18n.tr("menu.stopEngine"));
        jmiStopEngine.addActionListener(controller_Engine.startEnterMovesMode());
        jmiStopEngine.setAccelerator(turnEngineOffKey);
        modeMenu.add(jmiStopEngine);
        JMenuItem jmiFullGameAnalysis = new JMenuItem(I18n.tr("menu.fullGameAnalysis"));
        jmiFullGameAnalysis.addActionListener(controller_Engine.startGameAnalysisMode());
        modeMenu.add(jmiFullGameAnalysis);
        JMenuItem jmiPlayoutPosition = new JMenuItem(I18n.tr("menu.playoutPosition"));
        jmiPlayoutPosition.addActionListener(controller_Engine.startPlayoutPositionMode());
        modeMenu.add(jmiPlayoutPosition);

        modeMenu.addSeparator();

        JMenuItem jmiEngines = new JMenuItem(I18n.tr("menu.engineSettings"));
        jmiEngines.addActionListener(controller_Engine.editEngines());
        modeMenu.add(jmiEngines);
        JMenuItem jmiSelectBook = new JMenuItem(I18n.tr("menu.selectBook"));
        modeMenu.add(jmiSelectBook);
        jmiSelectBook.addActionListener(controller_UI.selectBookFile());

        JMenu viewMenu = new JMenu(I18n.tr("menu.view"));

        // Language selection
        JMenu languageMenu = new JMenu(I18n.tr("language"));

        JRadioButtonMenuItem languageEnglish =
                new JRadioButtonMenuItem(I18n.tr("english"));
        JRadioButtonMenuItem languageSpanish =
                new JRadioButtonMenuItem(I18n.tr("spanish"));

        ButtonGroup languageGroup = new ButtonGroup();
        languageGroup.add(languageEnglish);
        languageGroup.add(languageSpanish);

        languageEnglish.setSelected("en".equals(model.getLanguage()));
        languageSpanish.setSelected("es".equals(model.getLanguage()));

        languageEnglish.addActionListener(e -> {
            if (!"en".equals(model.getLanguage())) {
                model.setLanguage("en");
                model.save();
                JOptionPane.showMessageDialog(
                        this,
                        I18n.tr("restart.message"),
                        I18n.tr("restart.title"),
                        JOptionPane.INFORMATION_MESSAGE
                );
            }
        });

        languageSpanish.addActionListener(e -> {
            if (!"es".equals(model.getLanguage())) {
                model.setLanguage("es");
                model.save();
                JOptionPane.showMessageDialog(
                        this,
                        I18n.tr("restart.message"),
                        I18n.tr("restart.title"),
                        JOptionPane.INFORMATION_MESSAGE
                );
            }
        });

        languageMenu.add(languageEnglish);
        languageMenu.add(languageSpanish);
        viewMenu.add(languageMenu);
        viewMenu.addSeparator();

        JMenu themeSubMenu = new JMenu(I18n.tr("menu.theme"));

        JRadioButtonMenuItem jmiToFlatlafLight = new JRadioButtonMenuItem(I18n.tr("theme.flatlaf.light"));
        jmiToFlatlafLight.addActionListener(controller_UI.switchLaf(Model_JFXChess.THEME_FLATLAF_LIGHT));
        themeSubMenu.add(jmiToFlatlafLight);
        jmiToFlatlafLight.setSelected(model.getLookAndFeel().equals(Model_JFXChess.THEME_FLATLAF_LIGHT));

        JRadioButtonMenuItem jmiToFlatlafDark = new JRadioButtonMenuItem(I18n.tr("theme.flatlaf.dark"));
        jmiToFlatlafDark.addActionListener(controller_UI.switchLaf(Model_JFXChess.THEME_FLATLAF_DARK));
        themeSubMenu.add(jmiToFlatlafDark);
        jmiToFlatlafDark.setSelected(model.getLookAndFeel().equals(Model_JFXChess.THEME_FLATLAF_DARK));

        JRadioButtonMenuItem jmiToFlatlafIntellij = new JRadioButtonMenuItem("FlatLaf IJ");
        jmiToFlatlafIntellij.addActionListener(controller_UI.switchLaf(Model_JFXChess.THEME_FLATLAF_INTELLIJ));
        themeSubMenu.add(jmiToFlatlafIntellij);
        jmiToFlatlafIntellij.setSelected(model.getLookAndFeel().equals(Model_JFXChess.THEME_FLATLAF_INTELLIJ));

        JRadioButtonMenuItem jmiToFlatlafDarcula = new JRadioButtonMenuItem("FlatLaf Darcula");
        jmiToFlatlafDarcula.addActionListener(controller_UI.switchLaf(Model_JFXChess.THEME_FLATLAF_DARCULA));
        themeSubMenu.add(jmiToFlatlafDarcula);
        jmiToFlatlafDarcula.setSelected(model.getLookAndFeel().equals(Model_JFXChess.THEME_FLATLAF_DARCULA));

        JRadioButtonMenuItem jmiToFlatlaMacLight = new JRadioButtonMenuItem(I18n.tr("theme.flatlaf.fruit.light"));
        jmiToFlatlaMacLight.addActionListener(controller_UI.switchLaf(Model_JFXChess.THEME_FLATLAF_FRUIT_LIGHT));
        themeSubMenu.add(jmiToFlatlaMacLight);
        jmiToFlatlaMacLight.setSelected(model.getLookAndFeel().equals(Model_JFXChess.THEME_FLATLAF_FRUIT_LIGHT));

        JRadioButtonMenuItem jmiToFlatlaMacDark = new JRadioButtonMenuItem(I18n.tr("theme.flatlaf.fruit.dark"));
        jmiToFlatlaMacDark.addActionListener(controller_UI.switchLaf(Model_JFXChess.THEME_FLATLAF_FRUIT_DARK));
        themeSubMenu.add(jmiToFlatlaMacDark);
        jmiToFlatlaMacDark.setSelected(model.getLookAndFeel().equals(Model_JFXChess.THEME_FLATLAF_FRUIT_DARK));

        JRadioButtonMenuItem jmiToMetal = new JRadioButtonMenuItem("Swing Metal");
        jmiToMetal.addActionListener(controller_UI.switchLaf(Model_JFXChess.THEME_METAL));
        themeSubMenu.add(jmiToMetal);
        jmiToMetal.setSelected(model.getLookAndFeel().equals(Model_JFXChess.THEME_METAL));

        JRadioButtonMenuItem jmiToNimbus = new JRadioButtonMenuItem("Swing Nimbus");
        jmiToNimbus.addActionListener(controller_UI.switchLaf(Model_JFXChess.THEME_NIMBUS));
        themeSubMenu.add(jmiToNimbus);
        jmiToNimbus.setSelected(model.getLookAndFeel().equals(Model_JFXChess.THEME_NIMBUS));

        JRadioButtonMenuItem jmiToSysDefault = new JRadioButtonMenuItem(I18n.tr("menu.systemDefault"));
        jmiToSysDefault.addActionListener(controller_UI.switchLaf(Model_JFXChess.THEME_SYSTEM));
        themeSubMenu.add(jmiToSysDefault);
        jmiToSysDefault.setSelected(model.getLookAndFeel().equals(Model_JFXChess.THEME_SYSTEM));

        ButtonGroup grpUiTheme = new ButtonGroup();
        grpUiTheme.add(jmiToFlatlafLight);
        grpUiTheme.add(jmiToFlatlafDark);
        grpUiTheme.add(jmiToFlatlafIntellij);
        grpUiTheme.add(jmiToFlatlafDarcula);
        grpUiTheme.add(jmiToFlatlaMacLight);
        grpUiTheme.add(jmiToFlatlaMacDark);
        grpUiTheme.add(jmiToMetal);
        grpUiTheme.add(jmiToNimbus);
        grpUiTheme.add(jmiToSysDefault);

        viewMenu.add(themeSubMenu);

        JMenu boardColorMenu = new JMenu(I18n.tr("menu.boardColor"));
        JRadioButtonMenuItem jmiBoardColorBlue = new JRadioButtonMenuItem(I18n.tr("menu.blue"));
        jmiBoardColorBlue.addActionListener(controller_UI.switchBoardColor(BoardStyle.STYLE_BLUE));
        boardColorMenu.add(jmiBoardColorBlue);
        jmiBoardColorBlue.setSelected(model.getBoardStyle().getColorStyle() == BoardStyle.STYLE_BLUE);

        JRadioButtonMenuItem jmiBoardColorGreen = new JRadioButtonMenuItem(I18n.tr("menu.green"));
        jmiBoardColorGreen.addActionListener(controller_UI.switchBoardColor(BoardStyle.STYLE_GREEN));
        boardColorMenu.add(jmiBoardColorGreen);
        jmiBoardColorGreen.setSelected(model.getBoardStyle().getColorStyle() == BoardStyle.STYLE_GREEN);

        JRadioButtonMenuItem jmiBoardColorBrown = new JRadioButtonMenuItem(I18n.tr("menu.brown"));
        jmiBoardColorBrown.addActionListener(controller_UI.switchBoardColor(BoardStyle.STYLE_BROWN));
        boardColorMenu.add(jmiBoardColorBrown);
        jmiBoardColorBrown.setSelected(model.getBoardStyle().getColorStyle() == BoardStyle.STYLE_BROWN);

        viewMenu.add(boardColorMenu);

        ButtonGroup grpUiBoardColor = new ButtonGroup();
        grpUiBoardColor.add(jmiBoardColorBlue);
        grpUiBoardColor.add(jmiBoardColorGreen);
        grpUiBoardColor.add(jmiBoardColorBrown);

        JMenu pieceStyleMenu = new JMenu(I18n.tr("menu.pieceStyle"));
        JRadioButtonMenuItem jmiPieceStyleMerida = new JRadioButtonMenuItem("Merida");
        jmiPieceStyleMerida.addActionListener(controller_UI.switchPieceStyle(BoardStyle.PIECE_STYLE_MERIDA));
        pieceStyleMenu.add(jmiPieceStyleMerida);
        jmiPieceStyleMerida.setSelected(model.getBoardStyle().getPieceStyle() == BoardStyle.PIECE_STYLE_MERIDA);

        JRadioButtonMenuItem jmiPieceStyleOld = new JRadioButtonMenuItem("Old");
        jmiPieceStyleOld.addActionListener(controller_UI.switchPieceStyle(BoardStyle.PIECE_STYLE_OLD));
        pieceStyleMenu.add(jmiPieceStyleOld);
        jmiPieceStyleOld.setSelected(model.getBoardStyle().getPieceStyle() == BoardStyle.PIECE_STYLE_OLD);

        JRadioButtonMenuItem jmiPieceStyleUSCF = new JRadioButtonMenuItem("USCF");
        jmiPieceStyleUSCF.addActionListener(controller_UI.switchPieceStyle(BoardStyle.PIECE_STYLE_USCF));
        pieceStyleMenu.add(jmiPieceStyleUSCF);
        jmiPieceStyleUSCF.setSelected(model.getBoardStyle().getPieceStyle() == BoardStyle.PIECE_STYLE_USCF);

        viewMenu.add(pieceStyleMenu);

        ButtonGroup grpUiPieceStyle = new ButtonGroup();
        grpUiPieceStyle.add(jmiPieceStyleMerida);
        grpUiPieceStyle.add(jmiPieceStyleOld);
        grpUiPieceStyle.add(jmiPieceStyleUSCF);

        JMenuItem jmiSetFontSize = new JMenuItem(I18n.tr("menu.setFontSize"));
        jmiSetFontSize.addActionListener(controller_UI.changeFontSize());
        viewMenu.add(jmiSetFontSize);

        JMenuItem jmiResetLayout = new JMenuItem(I18n.tr("menu.resetLayout"));
        jmiResetLayout.addActionListener(e -> {
            setSize(1000, 700);
            setLocationRelativeTo(null);
            revalidate();

            SwingUtilities.invokeLater(() -> {
                controller_UI.resetWindowLayout().actionPerformed(e);
                for (View_GameTab tabView : gameTabViews.values()) {
                    tabView.resetLayout();
                }
            });
        });
        viewMenu.add(jmiResetLayout);

        JMenu databaseMenu = new JMenu(I18n.tr("menu.database"));
        JMenuItem jmiDbCreateNew = new JMenuItem(I18n.tr("menu.createNew"));
        jmiDbCreateNew.addActionListener(controller_Pgn.createNewDatabase());
        databaseMenu.add(jmiDbCreateNew);

        JMenuItem jmiDbOpen = new JMenuItem(I18n.tr("menu.open"));
        jmiDbOpen.addActionListener(controller_Pgn.openFile());
        jmiDbOpen.setAccelerator(openKey);
        databaseMenu.add(jmiDbOpen);

        jmiDbClose = new JMenuItem(I18n.tr("menu.close"));
        jmiDbClose.addActionListener(controller_Pgn.closeDatabase());
        databaseMenu.add(jmiDbClose);

        databaseMenu.addSeparator();

        jmiImportGames = new JMenuItem(I18n.tr("menu.importGames"));
        jmiImportGames.addActionListener(controller_Pgn.importGames());
        databaseMenu.add(jmiImportGames);

        jmiExportGames = new JMenuItem(I18n.tr("menu.exportGames"));
        jmiExportGames.addActionListener(e -> controller_Pgn.exportGames(viewDatabase.getSelectedGames()));
        databaseMenu.add(jmiExportGames);

        databaseMenu.addSeparator();

        JMenuItem jmiCreateOpeningBook = new JMenuItem(I18n.tr("menu.createOpeningBook"));
        jmiCreateOpeningBook.addActionListener(
                e -> controller_Pgn.createOpeningBook(viewDatabase.getSelectedGames())
        );
        databaseMenu.add(jmiCreateOpeningBook);

        databaseMenu.addSeparator();

        jmiPlayerReport = new JMenuItem(I18n.tr("menu.playerReport"));
        jmiPlayerReport.addActionListener(e -> controller_Report.openPlayerSelector());
        databaseMenu.add(jmiPlayerReport);

        JMenuItem jmiOpenSavedReport = new JMenuItem(I18n.tr("menu.openSavedReport"));
        jmiOpenSavedReport.addActionListener(e -> controller_Report.openSavedReport());
        databaseMenu.add(jmiOpenSavedReport);

        databaseMenu.addSeparator();

        jmiBrowseGames = new JMenuItem(I18n.tr("menu.browseGames"));
        jmiBrowseGames.addActionListener(controller_Pgn.showDatabase());
        databaseMenu.add(jmiBrowseGames);

        jmiNextGameinDatabase = new JMenuItem(I18n.tr("menu.nextGame"));
        databaseMenu.add(jmiNextGameinDatabase);
        jmiNextGameinDatabase.addActionListener(controller_Pgn.goToNextGameInDatabase());

        jmiPreviousGameinDatabase = new JMenuItem(I18n.tr("menu.previousGame"));
        databaseMenu.add(jmiPreviousGameinDatabase);
        jmiPreviousGameinDatabase.addActionListener(controller_Pgn.goToPrevGameInDatabase());

        JMenu helpMenu = new JMenu(I18n.tr("menu.help"));
        if (!desktopSupport.nativeAbout()) {
            JMenuItem jmiAbout = new JMenuItem(I18n.tr("menu.about"));
            jmiAbout.addActionListener(controller_UI.showAbout());
            helpMenu.add(jmiAbout);
        }
        JMenuItem jmiUrl = new JMenuItem(I18n.tr("menu.homepage"));
        jmiUrl.addActionListener(controller_UI.goToHomepage());
        helpMenu.add(jmiUrl);

        menuBar.add(gameMenu);
        menuBar.add(editMenu);
        menuBar.add(modeMenu);
        menuBar.add(viewMenu);
        menuBar.add(databaseMenu);
        menuBar.add(helpMenu);

        return menuBar;
    }


    // ----------------------------------------------------
    // Tool Bar
    // ----------------------------------------------------

    private JToolBar createToolBar() {
        JToolBar toolBar = new JToolBar();
        toolBar.setFloatable(false);

        JButton btnTbNew = createToolButton(I18n.tr("menu.newGame"), "open_in_new.svg");
        toolBar.add(btnTbNew);
        btnTbNew.addActionListener(controller_Engine.startNewGame());
        JButton btnTbOpen = createToolButton(I18n.tr("toolbar.openFile"), "open_folder.svg");
        toolBar.add(btnTbOpen);
        btnTbOpen.addActionListener(controller_Pgn.openFile());
        JButton btnTbSave = createToolButton(I18n.tr("menu.saveGame"), "file_save.svg");
        btnTbSave.addActionListener(controller_Pgn.saveGame());
        toolBar.add(btnTbSave);

        toolBar.addSeparator();

        JButton btnTbPrint = createToolButton(I18n.tr("menu.printGame"), "print.svg");
        toolBar.add(btnTbPrint);
        btnTbPrint.addActionListener(controller_UI.printGame());
        JButton btnTbFlip = createToolButton(I18n.tr("toolbar.flipBoard"), "flip3.svg");
        toolBar.add(btnTbFlip);
        btnTbFlip.addActionListener(controller_UI.flipBoard());

        toolBar.addSeparator();

        JButton btnTbCopyGame = createToolButton(I18n.tr("menu.copyGame"), "copy1.svg");
        toolBar.add(btnTbCopyGame);
        btnTbCopyGame.addActionListener(controller_UI.copyPgnToClipboard());
        JButton btnTbCopyPosition = createToolButton(I18n.tr("toolbar.copyPositionFen"), "copy2.svg");
        toolBar.add(btnTbCopyPosition);
        btnTbCopyPosition.addActionListener(controller_UI.copyFenToClipboard());
        JButton btnTbPaste = createToolButton(I18n.tr("menu.pasteGamePosition"), "paste.svg");
        toolBar.add(btnTbPaste);
        btnTbPaste.addActionListener(controller_UI.pasteFenOrGame());
        JButton btnTbSetupPosition = createToolButton(I18n.tr("toolbar.setupPosition"), "setup_new_position.svg");
        toolBar.add(btnTbSetupPosition);
        btnTbSetupPosition.addActionListener(controller_UI.setupNewPosition());

        toolBar.addSeparator();

        JButton btnTbFullAnalysis = createToolButton(I18n.tr("menu.fullGameAnalysis"), "game_analysis.svg");
        toolBar.add(btnTbFullAnalysis);
        btnTbFullAnalysis.addActionListener(controller_Engine.startGameAnalysisMode());

        toolBar.addSeparator();

        JButton btnTbAbout = createToolButton(I18n.tr("toolbar.about"), "about.svg");
        btnTbAbout.addActionListener(controller_UI.showAbout());
        toolBar.add(btnTbAbout);

        toolBar.add(Box.createHorizontalGlue());

        btnTbDatabasePrevGame = createToolButton(I18n.tr("menu.previousGame"), "arrow_left_alt.svg");
        toolBar.add(btnTbDatabasePrevGame);
        btnTbDatabasePrevGame.addActionListener(controller_Pgn.goToPrevGameInDatabase());
        btnTbDatabaseNextGame = createToolButton(I18n.tr("menu.nextGame"), "arrow_right_alt.svg");
        toolBar.add(btnTbDatabaseNextGame);
        btnTbDatabaseNextGame.addActionListener(controller_Pgn.goToNextGameInDatabase());
        btnTbBrowseDatabase = createToolToggleButton(I18n.tr("toolbar.browseDatabase"), "database.svg");
        toolBar.add(btnTbBrowseDatabase);
        btnTbBrowseDatabase.addActionListener(e -> {
            btnTbBrowseDatabase.setSelected(model.getDbSidebarState() == SidebarState.EXPANDED);
            controller_Pgn.toggleDbSidebar();
        });

        return toolBar;
    }

    private JButton createToolButton(String toolTipText, String fnIcon) {

        JButton btn = new JButton();
        String resIcn = "icons/" + fnIcon;
        btn.setIcon(new FlatSVGIcon(resIcn));
        btn.setToolTipText(toolTipText);
        btn.putClientProperty("JButton.buttonType", "toolBarButton");
        btn.setFocusable(false);

        return btn;
    }

    private JToggleButton createToolToggleButton(String toolTipText, String fnIcon) {
        JToggleButton btn = new JToggleButton();
        String resIcn = "icons/" + fnIcon;
        btn.setIcon(new FlatSVGIcon(resIcn));
        btn.setToolTipText(toolTipText);
        btn.putClientProperty("JButton.buttonType", "toolBarButton");
        btn.setFocusable(false);

        return btn;
    }

    // ----------------------------------------------------
    // Main Content Area (Split Panes)
    // ----------------------------------------------------

    private JComponent createMainContent() {
        cardLayout = new CardLayout();
        tabContentPanel = new JPanel(cardLayout);
        browserTabBar = new BrowserTabBar(
                this::handlePlusTab,
                this::moveGameTab,
                this::closeGameTabs
        );

        for (GameSession session : workspace.getSessions()) {
            attachGameTab(session);
        }
        GameSession activeSession = workspace.getActiveSession();
        if (activeSession != null) {
            activateSession(activeSession);
        }

        JPanel mainContent = new JPanel(new BorderLayout());
        mainContent.add(browserTabBar, BorderLayout.NORTH);
        mainContent.add(tabContentPanel, BorderLayout.CENTER);

        viewDatabase = new View_Database(model, workspace, controller_Pgn);
        viewDatabase.setControllerReport(controller_Report);

        // FlatSVGIcon applies UIScale internally, so pass the unscaled base icon size.
        FlatSVGIcon railIcon = new FlatSVGIcon("icons/database.svg", RAIL_ICON_SIZE_BASE, RAIL_ICON_SIZE_BASE);
        sidebarHost = new ExpandableRightSidebarHost(
                mainContent,
                viewDatabase,
                I18n.tr("database.title"),
                railIcon,
                controller_Pgn::setDbSidebarState,
                model::setDbSidebarWidth
        );

        return sidebarHost;
    }

    private void workspacePropertyChange(PropertyChangeEvent event) {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(() -> workspacePropertyChange(event));
            return;
        }
        if ("sessionAdded".equals(event.getPropertyName())) {
            attachGameTab((GameSession) event.getNewValue());
        }
        if ("sessionRemoved".equals(event.getPropertyName())) {
            removeGameTab((GameSession) event.getOldValue());
        }
        if ("activeSessionChanged".equals(event.getPropertyName())) {
            activateSession((GameSession) event.getNewValue());
        }
        if (Workspace.PROP_SESSIONS_REORDERED.equals(event.getPropertyName())) {
            if (browserTabBar != null) {
                browserTabBar.syncTabOrder(
                        workspace.getSessions(),
                        (GameSession) event.getNewValue()
                );
            }
        }
    }

    private void attachGameTab(GameSession session) {
        if (gameTabViews.containsKey(session)) {
            return;
        }
        View_GameTab tabView = new View_GameTab(
                model,
                session,
                controller_UI,
                controller_Engine
        );
        gameTabViews.put(session, tabView);
        session.addPropertyChangeListener(sessionListener);
        tabContentPanel.add(tabView, session.getId().toString());
        browserTabBar.addTab(
                session,
                this::activateSession,
                this::closeGameTab
        );
    }

    // Refresh a tab's title/tooltip when its session's game or PGN headers change.
    private void onSessionChanged(PropertyChangeEvent evt) {
        String propertyName = evt.getPropertyName();
        boolean affectsTabTitle = GameSession.PROP_GAME_CHANGED.equals(propertyName)
                || GameSession.PROP_PGN_HEADERS_CHANGED.equals(propertyName);
        if (!affectsTabTitle) {
            return;
        }
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(() -> onSessionChanged(evt));
            return;
        }
        if (evt.getSource() instanceof GameSession session && browserTabBar != null) {
            browserTabBar.updateTab(session);
        }
    }

    private void activateSession(GameSession session) {
        if (session == null) {
            return;
        }
        attachGameTab(session);
        if (model.getGameSession() != session) {
            model.setGameSession(session);
        }
        if (workspace.getActiveSession() != session) {
            workspace.setActiveSession(session);
        }
        browserTabBar.selectTab(session);
        cardLayout.show(tabContentPanel, session.getId().toString());
        View_GameTab tabView = gameTabViews.get(session);
        if (tabView != null) {
            tabView.setDividerLocations(
                    model.getHorizontalDividerRatio(),
                    model.getVerticalDividerRatio()
            );
            tabView.refreshActiveTab();
        }
    }

    private void closeGameTab(GameSession session) {
        if (workspace.getSessions().size() <= 1) {
            controller_Engine.startNewGame().actionPerformed(
                    new ActionEvent(this, ActionEvent.ACTION_PERFORMED, "newGame")
            );
            if (workspace.getActiveSession() != null
                    && workspace.getActiveSession() != session
                    && workspace.getSessions().contains(session)) {
                workspace.closeSession(session);
            }
            return;
        }

        List<GameSession> sessions = workspace.getSessions();
        int index = sessions.indexOf(session);
        if (index < 0) {
            return;
        }

        if (workspace.getActiveSession() == session) {
            GameSession targetSession = (index > 0) ? sessions.get(index - 1) : sessions.get(1);
            workspace.setActiveSession(targetSession);
        }
        workspace.closeSession(session);
    }

    private void moveGameTab(GameSession session, TabMoveTarget target) {
        workspace.moveSession(session, target);
    }

    private void closeGameTabs(GameSession anchor, TabCloseSide side) {
        workspace.closeSessions(anchor, side);
    }

    private void handlePlusTab() {
        if (handlingPlusTab) {
            return;
        }
        handlingPlusTab = true;
        try {
            GameSession previousSession = workspace.getActiveSession();
            controller_Engine.startNewGame().actionPerformed(
                    new ActionEvent(this, ActionEvent.ACTION_PERFORMED, "newGame")
            );
            if (workspace.getActiveSession() == previousSession) {
                if (previousSession != null) {
                    activateSession(previousSession);
                }
            }
        } finally {
            handlingPlusTab = false;
        }
    }

    private View_GameTab getSelectedGameTab() {
        View_GameTab tabView = gameTabViews.get(workspace.getActiveSession());
        if (tabView == null) {
            throw new IllegalStateException("No active game tab");
        }
        return tabView;
    }

    private View_GameTab getSelectedGameTabView() {
        return getSelectedGameTab();
    }

    private void removeGameTab(GameSession session) {
        View_GameTab tabView = gameTabViews.remove(session);
        if (tabView == null) {
            return;
        }
        session.removePropertyChangeListener(sessionListener);
        tabView.dispose();
        tabContentPanel.remove(tabView);
        browserTabBar.removeTab(session);
        GameSession activeSession = workspace.getActiveSession();
        if (activeSession != null && activeSession != session) {
            activateSession(activeSession);
        }
    }


    private void setLookAndFeel(String lafClass) {

        String resolvedLaf = Model_JFXChess.resolveLafClassName(lafClass);

        try {
            UIManager.setLookAndFeel(resolvedLaf);

            // Clear custom default font after switching to a non-FlatLaf LaF.
            if (!(UIManager.getLookAndFeel() instanceof FlatLaf)) {
                UIManager.put(DEFAULT_FONT_KEY, null);
            }

            SwingUtilities.updateComponentTreeUI(this);
            if (sidebarHost != null) {
                sidebarHost.updateDetachedUI();
            }
            if (fileDropTarget != null) {
                fileDropTarget.refresh(this);
                if (viewDatabase != null) {
                    fileDropTarget.refresh(viewDatabase);
                }
            }
            if (controller_Report != null) {
                controller_Report.updateLookAndFeel();
            }

            invalidate();
            validate();
            repaint();

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void setGeometry(ScreenGeometry g) {
        // restore screen geometry on main frame
        setSize(g.width, g.height);
        if(g.posX > 0 && g.posY > 0) {
            setLocation(g.posX, g.posY);
        }

        if (g.isMaximized) {
            setExtendedState(JFrame.MAXIMIZED_BOTH);
        }

        // Restore divider across all tabs
        double dividerHorizontal = g.dividerHorizontalRatio;
        double dividerVertical = g.dividerVerticalRatio;

        applyDividerLocations(dividerHorizontal, dividerVertical);

        if (sidebarHost != null) {
            sidebarHost.setSidebarWidth(g.dbSidebarWidth);
        }
    }

    public void applyDividerLocations(double horizontal, double vertical) {
        for (View_GameTab tabView : gameTabViews.values()) {
            tabView.setDividerLocations(horizontal, vertical);
        }
    }

    public double getHorizontalDividerRatio() {
        return model.getHorizontalDividerRatio();
    }

    public double getVerticalDividerRatio() {
        return model.getVerticalDividerRatio();
    }

    // Confirm unsaved reports, persist state, close DB/engines, and dispose frame.
    private boolean requestExit() {
        if (exiting) {
            return true;
        }
        if (!controller_Report.confirmExit(View_MainFrame.this)) {
            return false;
        }
        exiting = true;
        try {
            model.save();
        } catch (Throwable ex) {
            System.err.println("[ERROR] Failed to save configuration on exit: " + ex);
            ex.printStackTrace(System.err);
        }
        try {
            model.closeActiveDatabase();
        } catch (Throwable ex) {
            System.err.println("[ERROR] Failed to close active database on exit: " + ex);
        }
        try {
            workspace.closeAllSessions();
        } catch (Throwable ex) {
            System.err.println("[ERROR] Failed to close sessions on exit: " + ex);
        }
        dispose();
        return true;
    }

    public void assignKeyShortcuts() {
        // Board navigation keys (not bound to JMenuItem accelerators).
        shortcuts.put(
                moveForwardKey,
                selectedSessionBoardCommand(Controller_Board::moveForward)
        );
        shortcuts.put(
                moveBackKey,
                selectedSessionBoardCommand(Controller_Board::moveBack)
        );
        shortcuts.put(
                seekFirstKey,
                selectedSessionBoardCommand(Controller_Board::seekToBeginning)
        );
        shortcuts.put(
                seekEndKey,
                selectedSessionBoardCommand(Controller_Board::seekToEnd)
        );

        // macOS native screen menu bar dispatches JMenuItem accelerators directly;
        // skipping them here prevents double-firing (e.g. Flip Board flipping twice).
        if (MacOsIntegration.isScreenMenuBarActive()) {
            return;
        }

        shortcuts.put(
                copyKey,
                controller_UI.copyPgnToClipboard()
        );
        shortcuts.put(
                openKey,
                controller_Pgn.openFile()
        );
        shortcuts.put(
                saveKey,
                controller_Pgn.saveGame()
        );
        shortcuts.put(
                pasteKey,
                controller_UI.pasteFenOrGame()
        );
        shortcuts.put(
                flipKey,
                controller_UI.flipBoard()
        );
        shortcuts.put(
                setupPosKey,
                controller_UI.setupNewPosition()
        );
        shortcuts.put(
                turnEngineOnKey,
                controller_Engine.startAnalysisMode()
        );
        shortcuts.put(
                turnEngineOffKey,
                controller_Engine.startEnterMovesMode()
        );
    }

    private ActionListener selectedSessionBoardCommand(
            java.util.function.Function<Controller_Board, ActionListener> action) {
        return event -> action.apply(getSelectedGameTabView().getControllerBoard())
                .actionPerformed(event);
    }

    @Override
    public void propertyChange(PropertyChangeEvent evt) {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(() -> propertyChange(evt));
            return;
        }
        if ("switchLaf".equals(evt.getPropertyName())) {
            setLookAndFeel(model.getLookAndFeel());
        }
        if ("activeDatabaseChanged".equals(evt.getPropertyName())) {
            updateDatabaseActionsState();
        }
        if (Model_JFXChess.PROP_DB_SIDEBAR_STATE.equals(evt.getPropertyName())) {
            syncDbSidebarState();
        }
        if (Model_JFXChess.PROP_DB_SIDEBAR_WIDTH.equals(evt.getPropertyName())) {
            if (sidebarHost != null) {
                sidebarHost.setSidebarWidth(model.getDbSidebarWidth());
            }
        }
    }

    private void syncDbSidebarState() {
        SidebarState state = model.getDbSidebarState();
        if (sidebarHost != null) {
            sidebarHost.setState(state);
        }
        if (btnTbBrowseDatabase != null) {
            btnTbBrowseDatabase.setSelected(state == SidebarState.EXPANDED);
        }
    }

    public void updateDatabaseActionsState() {
        boolean hasDb = model.isDatabaseOpen();
        org.asdfjkl.jfxchess.lib.ChessDatabase activeDb = model.getActiveDatabase();
        boolean writableDb = hasDb && activeDb != null && !activeDb.isReadOnly();
        if (jmiDbClose != null) {
            jmiDbClose.setEnabled(hasDb);
        }
        if (jmiImportGames != null) {
            jmiImportGames.setEnabled(writableDb);
        }
        if (jmiExportGames != null) {
            jmiExportGames.setEnabled(hasDb);
        }
        if (jmiPlayerReport != null) {
            jmiPlayerReport.setEnabled(hasDb);
        }
        if (controller_Report != null) {
            controller_Report.invalidateCache();
        }
        if (jmiBrowseGames != null) {
            jmiBrowseGames.setEnabled(hasDb);
        }
        if (jmiNextGameinDatabase != null) {
            jmiNextGameinDatabase.setEnabled(hasDb);
        }
        if (jmiPreviousGameinDatabase != null) {
            jmiPreviousGameinDatabase.setEnabled(hasDb);
        }
        if (btnTbBrowseDatabase != null) {
            btnTbBrowseDatabase.setEnabled(hasDb);
        }
        if (btnTbDatabasePrevGame != null) {
            btnTbDatabasePrevGame.setEnabled(hasDb);
        }
        if (btnTbDatabaseNextGame != null) {
            btnTbDatabaseNextGame.setEnabled(hasDb);
        }
        if (sidebarHost != null) {
            sidebarHost.setRailState(hasDb ? RailState.ENABLED : RailState.DISABLED);
        }
        syncDbSidebarState();
    }

    public boolean isDatabaseActionsEnabled() {
        return jmiDbClose != null && jmiDbClose.isEnabled();
    }

    public View_Database getDatabaseView() {
        return viewDatabase;
    }

    public ExpandableRightSidebarHost getSidebarHost() {
        return sidebarHost;
    }

    public JToolBar getMainToolBar() {
        return mainToolBar;
    }

    public Controller_Pgn getControllerPgn() {
        return controller_Pgn;
    }

    public Controller_Engine getControllerEngine() {
        return controller_Engine;
    }

    public Controller_Report getControllerReport() {
        return controller_Report;
    }

}
