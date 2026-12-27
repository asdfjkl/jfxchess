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
import org.asdfjkl.jfxchess.lib.ChessDatabaseEvent;
import org.asdfjkl.jfxchess.lib.Game;
import org.asdfjkl.jfxchess.lib.GameInfo;
import org.asdfjkl.jfxchess.lib.PgnPrinter;
import org.asdfjkl.jfxchess.lib.PlayerSide;
import org.asdfjkl.jfxchess.lib.ProgressListener;
import org.asdfjkl.jfxchess.lib.SearchPattern;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableColumn;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.io.File;
import java.nio.file.Path;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutionException;

// Docked right-hand database browser panel hosting the game list and actions.
public class View_Database extends JPanel {

    private enum TriggerMode {
        DEBOUNCED,
        IMMEDIATE
    }

    private static final String TITLE_DEFAULT = "Database";
    private static final String TITLE_PREFIX = "Database - ";
    private static final String READ_ONLY_SUFFIX = " [Read-Only]";
    private static final String ACTION_OPEN_GAME = "openSelectedGame";
    private static final String COLLAPSE_GLYPH = "\u00D7";
    private static final String LIVE_VIEW_LABEL = "LiveView";
    private static final String TIP_LIVE_VIEW_NO_DB = "Open a SCID5 (.si5) database to use LiveView.";
    private static final String TIP_LIVE_VIEW_UNSUPPORTED =
            "LiveView is only supported for SCID5 (.si5) databases.";
    private static final String TIP_LIVE_VIEW_ENABLED =
            "Automatically filter games containing the active board position.";
    private static final String STATUS_FILTERING = " (Filtering...)";
    private static final String PROP_ACTIVE_DB_CHANGED = "activeDatabaseChanged";
    private static final String PROP_PGN_SOURCE_CHANGED = "pgnSourceChanged";
    private static final String PROP_NODE_CHANGED = "currentGameNodeChanged";
    private static final int LIVE_VIEW_DEBOUNCE_MS = 180;
    private static final int MAX_SYNC_SCAN_ROWS = 50_000;
    private static final int BORDER_PX = 1;
    private static final int HEADER_PAD_V = 4;
    private static final int HEADER_PAD_H = 8;
    private static final int BTN_GAP = 6;
    private static final int BTN_BAR_PAD = 6;
    private static final int DOUBLE_CLICK_COUNT = 2;
    private static final int PROGRESS_MIN = 0;
    private static final int PROGRESS_MAX = 100;
    private static final String TITLE_DELETING_GAMES = "Deleting Games";
    private static final String TITLE_DELETE_ERROR = "Delete Games";

    private static final int[] BASE_COL_WIDTHS = {
            42, 110, 46, 110, 46, 52, 115, 76
    };

    private final Model_JFXChess model;
    private final Workspace workspace;
    private final Controller_Pgn controllerPgn;
    private Controller_Report controllerReport;

    private final GameTableModel tableModel;
    private final DatabaseTable table;
    private final JLabel titleLabel;
    private final JPanel headerPanel;
    private final JPanel buttonBar;
    private final JButton btnSearch;
    private final JButton btnReset;
    private final JButton btnDelete;
    private final JButton btnOpen;
    private final JCheckBox chkLiveView;
    private final JPanel liveViewWrapper;
    private final LiveViewCoordinator liveCoordinator;
    private final Timer liveDebounceTimer;

    private ChessDatabase database;
    private GameSession observedSession;
    private SearchPattern pattern = new SearchPattern();
    private boolean suppressSelectionSync = false;
    private boolean liveSearchInFlight = false;
    private String lastLivePosKey = null;
    private long lastLiveDbRev = -1L;

    private final PropertyChangeListener sessionListener = this::onSessionChanged;

    public View_Database(Model_JFXChess model,
                         Workspace workspace,
                         Controller_Pgn controllerPgn) {
        this(model, workspace, controllerPgn, model != null ? model.getActiveDatabase() : null);
    }

    public View_Database(ChessDatabase database, Controller_Pgn controllerPgn) {
        this(null, null, controllerPgn, database);
    }

    private View_Database(Model_JFXChess model,
                          Workspace workspace,
                          Controller_Pgn controllerPgn,
                          ChessDatabase initialDatabase) {
        super(new BorderLayout());

        this.model = model;
        this.workspace = workspace;
        this.controllerPgn = controllerPgn;

        this.tableModel = new GameTableModel(new ArrayList<>());
        this.table = new DatabaseTable(tableModel);
        this.titleLabel = new JLabel(TITLE_DEFAULT);
        this.headerPanel = createHeaderPanel();

        this.btnSearch = new JButton("Search");
        this.btnReset = new JButton("Reset Search");
        this.btnDelete = new JButton("Delete");
        this.btnOpen = new JButton("Open");
        this.chkLiveView = new JCheckBox(LIVE_VIEW_LABEL);
        this.liveViewWrapper = new JPanel(new BorderLayout());
        this.liveViewWrapper.setOpaque(false);
        this.liveViewWrapper.add(this.chkLiveView, BorderLayout.CENTER);
        this.liveCoordinator = new LiveViewCoordinator();
        this.liveDebounceTimer = new Timer(LIVE_VIEW_DEBOUNCE_MS, e -> dispatchLiveSearch());
        this.liveDebounceTimer.setRepeats(false);
        this.buttonBar = createButtonBar();

        configureTable();
        wireActions();

        JScrollPane scrollPane = new JScrollPane(table);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());

        add(headerPanel, BorderLayout.NORTH);
        add(scrollPane, BorderLayout.CENTER);
        add(buttonBar, BorderLayout.SOUTH);

        applySectionBorders();

        if (model != null) {
            model.addListener(this::onModelChanged);
        }
        if (workspace != null) {
            workspace.addPropertyChangeListener(this::onWorkspaceChanged);
        }

        setDatabase(initialDatabase);

        if (workspace != null) {
            bindActiveSession(workspace.getActiveSession());
        }
    }

    public String getHeaderTitle() {
        return titleLabel.getText();
    }

    public void setControllerReport(Controller_Report controllerReport) {
        this.controllerReport = controllerReport;
    }

    public GameInfo getSelectedGame() {
        int row = table.getSelectedRow();
        if (row < 0) {
            return null;
        }

        int modelRow = table.convertRowIndexToModel(row);
        return tableModel.getGameAt(modelRow);
    }

    public List<GameInfo> getSelectedGames() {
        int[] viewRows = table.getSelectedRows();
        ArrayList<GameInfo> selected = new ArrayList<>(viewRows.length);
        for (int viewRow : viewRows) {
            int modelRow = table.convertRowIndexToModel(viewRow);
            selected.add(tableModel.getGameAt(modelRow));
        }
        return selected;
    }

    public int getSelectedRow() {
        int row = table.getSelectedRow();
        if (row < 0) {
            return -1;
        }

        return table.convertRowIndexToModel(row);
    }

    public int getRowCount() {
        return tableModel.getRowCount();
    }

    public void setDatabase(ChessDatabase newDatabase) {
        stopLiveView();
        this.database = newDatabase;
        this.pattern = new SearchPattern();

        if (newDatabase == null || !newDatabase.supportsLiveView()) {
            chkLiveView.setSelected(false);
        }

        titleLabel.setText(formatDatabaseTitle(newDatabase));
        reloadTableRows();
        updateButtonsState();

        if (chkLiveView.isSelected() && isLiveViewRunnable()) {
            scheduleLiveSearch(TriggerMode.IMMEDIATE);
        } else {
            syncSelection(observedSession);
        }
    }

    public void syncSelection(GameSession session) {
        if (database == null || !database.isOpen() || session == null) {
            table.clearSelection();
            return;
        }

        PgnSourceReference ref = session.getPgnSourceReference();
        if (ref == null || ref.getDocumentPath() == null || ref.getGameId() == null) {
            table.clearSelection();
            return;
        }

        Path dbPath = database.getPath();
        if (dbPath == null) {
            table.clearSelection();
            return;
        }

        Path normalizedRef = ref.getDocumentPath().toAbsolutePath().normalize();
        Path normalizedDb = dbPath.toAbsolutePath().normalize();
        if (!normalizedRef.equals(normalizedDb)) {
            table.clearSelection();
            return;
        }

        int modelRow = tableModel.indexOfGameId(ref.getGameId().getValue());
        if (modelRow < 0) {
            table.clearSelection();
            return;
        }

        int viewRow = table.convertRowIndexToView(modelRow);
        if (viewRow < 0) {
            table.clearSelection();
            return;
        }

        table.setRowSelectionInterval(viewRow, viewRow);
        table.scrollRectToVisible(table.getCellRect(viewRow, 0, true));
    }

    @Override
    public void updateUI() {
        super.updateUI();
        if (headerPanel != null && buttonBar != null) {
            applySectionBorders();
        }
    }

    private JPanel createHeaderPanel() {
        titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD));

        JButton btnCollapse = new JButton(COLLAPSE_GLYPH);
        btnCollapse.setToolTipText("Hide Database");
        btnCollapse.putClientProperty("JButton.buttonType", "toolBarButton");
        btnCollapse.setFocusable(false);
        btnCollapse.addActionListener(e -> {
            if (controllerPgn != null) {
                controllerPgn.setDbSidebarState(SidebarState.COLLAPSED);
            }
        });

        JPanel panel = new JPanel(new BorderLayout(HEADER_PAD_H, 0));
        panel.add(titleLabel, BorderLayout.CENTER);
        panel.add(btnCollapse, BorderLayout.EAST);
        return panel;
    }

    private JPanel createButtonBar() {
        JPanel leftControls = new JPanel(new WrapFlowLayout(FlowLayout.LEFT, BTN_GAP, BTN_GAP));
        leftControls.setOpaque(false);
        leftControls.add(btnSearch);
        leftControls.add(btnReset);
        leftControls.add(btnDelete);
        leftControls.add(liveViewWrapper);

        JPanel rightControls = new JPanel(new FlowLayout(FlowLayout.RIGHT, BTN_GAP, BTN_GAP));
        rightControls.setOpaque(false);
        rightControls.add(btnOpen);

        JPanel bar = new JPanel(new BorderLayout());
        bar.add(leftControls, BorderLayout.CENTER);
        bar.add(rightControls, BorderLayout.EAST);
        return bar;
    }

    private void configureTable() {
        table.setAutoCreateRowSorter(false);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS);
        table.setFillsViewportHeight(true);
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);

        int totalMinWidth = 0;
        for (int i = 0; i < BASE_COL_WIDTHS.length; i++) {
            int scaledW = HighDPIHelper.scaleUI(BASE_COL_WIDTHS[i]);
            TableColumn col = table.getColumnModel().getColumn(i);
            col.setMinWidth(scaledW);
            col.setPreferredWidth(scaledW);
            totalMinWidth += scaledW;
        }
        table.setMinTableWidth(totalMinWidth);
    }

    private void wireActions() {
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                btnOpen.setEnabled(database != null && table.getSelectedRowCount() > 0);
            }
        });

        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (!SwingUtilities.isLeftMouseButton(e)
                        || e.getClickCount() != DOUBLE_CLICK_COUNT) {
                    return;
                }
                int row = table.rowAtPoint(e.getPoint());
                if (row < 0) {
                    return;
                }
                openSelectedGames();
            }

            @Override
            public void mousePressed(MouseEvent e) {
                if (e.isPopupTrigger()) {
                    showRowContextMenu(e);
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (e.isPopupTrigger()) {
                    showRowContextMenu(e);
                }
            }
        });

        InputMap im = table.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), ACTION_OPEN_GAME);
        table.getActionMap().put(ACTION_OPEN_GAME, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                openSelectedGames();
            }
        });

        btnOpen.addActionListener(e -> openSelectedGames());
        btnDelete.addActionListener(e -> deleteSelectedGames());
        btnReset.addActionListener(e -> resetSearch());
        btnSearch.addActionListener(e -> onBtnSearch());
        chkLiveView.addActionListener(e -> onLiveViewToggled());
    }

    private void openSelectedGames() {
        List<GameInfo> selected = getSelectedGames();
        if (selected.isEmpty() || controllerPgn == null) {
            return;
        }

        // Preserve multi-row selection while opening games in ascending row order.
        suppressSelectionSync = true;
        try {
            controllerPgn.openGames(selected);
        } finally {
            suppressSelectionSync = false;
        }
    }

    private void showRowContextMenu(MouseEvent e) {
        if (database == null || !database.isOpen()) {
            return;
        }
        int row = table.rowAtPoint(e.getPoint());
        if (row < 0) {
            return;
        }
        if (!table.isRowSelected(row)) {
            table.setRowSelectionInterval(row, row);
        }
        JPopupMenu menu = buildRowContextMenu(getSelectedGames());
        if (menu != null) {
            menu.show(e.getComponent(), e.getX(), e.getY());
        }
    }

    // Build context menu for selected game rows; exposed for automated GUI tests.
    public JPopupMenu buildRowContextMenu(List<GameInfo> selected) {
        if (database == null || !database.isOpen() || selected == null || selected.isEmpty()) {
            return null;
        }

        JPopupMenu menu = new JPopupMenu();
        boolean single = (selected.size() == 1);
        GameInfo first = selected.get(0);

        JMenuItem miOpen = new JMenuItem(single ? "Open Game" : "Open Games (" + selected.size() + ")");
        miOpen.addActionListener(e -> openSelectedGames());
        menu.add(miOpen);

        if (single && controllerReport != null) {
            String whiteName = formatMenuPlayer(first.getWhite());
            String blackName = formatMenuPlayer(first.getBlack());
            if (!whiteName.isEmpty() || !blackName.isEmpty()) {
                menu.addSeparator();
            }
            if (!whiteName.isEmpty()) {
                JMenuItem miWhite = new JMenuItem("Player Report: " + whiteName);
                miWhite.addActionListener(e -> controllerReport.openReportForGame(first, PlayerSide.WHITE));
                menu.add(miWhite);
            }
            if (!blackName.isEmpty()) {
                JMenuItem miBlack = new JMenuItem("Player Report: " + blackName);
                miBlack.addActionListener(e -> controllerReport.openReportForGame(first, PlayerSide.BLACK));
                menu.add(miBlack);
            }
        }

        menu.addSeparator();

        if (single) {
            JMenuItem miCopy = new JMenuItem("Copy PGN to Clipboard");
            miCopy.addActionListener(e -> copyGameToClipboard(first));
            menu.add(miCopy);
        }

        if (controllerPgn != null) {
            JMenuItem miExport = new JMenuItem(single ? "Export Game..." : "Export Selected Games...");
            miExport.addActionListener(e -> controllerPgn.exportGames(selected));
            menu.add(miExport);

            JMenuItem miBook = new JMenuItem("Create Opening Book from Selection...");
            miBook.addActionListener(e -> controllerPgn.createOpeningBook(selected));
            menu.add(miBook);
        }

        menu.addSeparator();

        JMenuItem miDelete = new JMenuItem(single ? "Delete Game" : "Delete Selected Games");
        miDelete.setEnabled(!database.isReadOnly());
        miDelete.addActionListener(e -> deleteSelectedGames());
        menu.add(miDelete);

        return menu;
    }

    private void copyGameToClipboard(GameInfo info) {
        if (database == null || info == null) {
            return;
        }
        try {
            Game g = database.loadGame(info);
            if (g == null) {
                return;
            }
            String pgn = new PgnPrinter().printGame(g);
            Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new StringSelection(pgn), null);
        } catch (Exception ex) {
            ex.printStackTrace();
            JOptionPane.showMessageDialog(
                    resolveOwnerWindow(),
                    "Error copying game to clipboard: " + ex.getMessage(),
                    "Copy PGN",
                    JOptionPane.ERROR_MESSAGE
            );
        }
    }

    private static String formatMenuPlayer(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || "?".equals(trimmed)) {
            return "";
        }
        return trimmed;
    }

    private void deleteSelectedGames() {
        List<GameInfo> selected = getSelectedGames();
        if (selected.isEmpty() || database == null || database.isReadOnly()) {
            return;
        }

        String message;
        if (selected.size() == 1) {
            GameInfo gameInfo = selected.get(0);
            message = "Deleting '" + gameInfo.getWhite() + " vs. " + gameInfo.getBlack()
                    + "', please confirm";
        } else {
            message = "Deleting " + selected.size() + " games, please confirm.";
        }

        Window owner = resolveOwnerWindow();
        suspendShortcuts();
        int result;
        try {
            result = JOptionPane.showConfirmDialog(
                    owner,
                    message,
                    "Confirm Deletion",
                    JOptionPane.OK_CANCEL_OPTION
            );
        } finally {
            resumeShortcuts();
        }

        if (result != JOptionPane.OK_OPTION) {
            return;
        }

        ChessDatabase targetDb = database;
        List<GameInfo> gamesToDelete = new ArrayList<>(selected);

        SwingWorker<Void, Integer> worker = new SwingWorker<>() {
            @Override
            protected Void doInBackground() throws Exception {
                targetDb.deleteGames(gamesToDelete, new ProgressListener() {
                    @Override
                    public void onProgress(int percent) {
                        setProgress(Math.max(PROGRESS_MIN, Math.min(PROGRESS_MAX, percent)));
                    }

                    @Override
                    public boolean isCancelled() {
                        return isWorkerCancelled();
                    }
                });
                return null;
            }

            private boolean isWorkerCancelled() {
                return super.isCancelled();
            }

            @Override
            protected void done() {
                // Defer completion handling so DialogProgress disposes cleanly on state=DONE first.
                SwingUtilities.invokeLater(() -> onDeleteFinished(this, owner, gamesToDelete));
            }
        };

        suspendShortcuts();
        try {
            DialogProgress dlgProgress = new DialogProgress(owner, worker, TITLE_DELETING_GAMES);
            worker.execute();
            dlgProgress.setVisible(true);
        } finally {
            resumeShortcuts();
        }
    }

    private void onDeleteFinished(SwingWorker<Void, Integer> worker,
                                  Window owner,
                                  List<GameInfo> deletedGames) {
        if (worker.isCancelled()) {
            if (workspace == null) {
                reloadTableRows();
                updateButtonsState();
            }
            return;
        }

        try {
            worker.get();
        } catch (ExecutionException ex) {
            Throwable cause = (ex.getCause() != null) ? ex.getCause() : ex;
            cause.printStackTrace();
            JOptionPane.showMessageDialog(
                    owner,
                    "Error deleting games: " + cause.getMessage(),
                    TITLE_DELETE_ERROR,
                    JOptionPane.ERROR_MESSAGE
            );
            if (workspace == null) {
                reloadTableRows();
                updateButtonsState();
            }
            return;
        } catch (Exception ex) {
            ex.printStackTrace();
            JOptionPane.showMessageDialog(
                    owner,
                    "Error deleting games: " + ex.getMessage(),
                    TITLE_DELETE_ERROR,
                    JOptionPane.ERROR_MESSAGE
            );
            if (workspace == null) {
                reloadTableRows();
                updateButtonsState();
            }
            return;
        }

        // Standalone mode (no workspace listener) reloads rows directly from the database view.
        if (workspace == null) {
            reloadTableRows();
            updateButtonsState();
        }
    }

    private void onBtnSearch() {
        if (database == null) {
            return;
        }

        Window owner = resolveOwnerWindow();
        suspendShortcuts();
        DialogSearchGames dlgSearch;
        try {
            dlgSearch = new DialogSearchGames(owner, pattern, model);
            dlgSearch.setVisible(true);
        } finally {
            resumeShortcuts();
        }

        if (dlgSearch.isConfirmed()) {
            pattern = dlgSearch.getSearchPattern();
            searchGames(pattern);
        }
    }

    private void searchGames(SearchPattern searchPattern) {
        if (database == null) {
            return;
        }

        ChessSearchWorker worker = new ChessSearchWorker(
                database,
                searchPattern,
                entriesFromWorker -> {
                    tableModel.setDataDirect(database.getSearchResultsView());
                    table.clearSelection();
                    btnReset.setEnabled(true);
                    updateButtonsState();
                }
        );

        Window owner = resolveOwnerWindow();
        suspendShortcuts();
        try {
            DialogProgress dlgProgress = new DialogProgress(owner, worker, "Searching Games");
            worker.execute();
            dlgProgress.setVisible(true);
        } finally {
            resumeShortcuts();
        }
    }

    private void resetSearch() {
        if (database == null) {
            return;
        }

        database.resetSearch();
        tableModel.setDataDirect(database.getIndexView());
        btnReset.setEnabled(false);
        syncSelection(observedSession);
    }

    private void reloadTableRows() {
        if (database == null) {
            tableModel.setDataDirect(List.of());
            return;
        }

        if (database.isSearchActive()) {
            tableModel.setDataDirect(database.getSearchResultsView());
        } else {
            tableModel.setDataDirect(database.getIndexView());
        }
    }

    private void updateButtonsState() {
        boolean hasDb = (database != null);
        boolean readOnly = (hasDb && database.isReadOnly());
        boolean searchActive = (hasDb && database.isSearchActive());
        boolean supportsLive = (hasDb && database.supportsLiveView());

        if (!supportsLive && chkLiveView.isSelected()) {
            chkLiveView.setSelected(false);
            stopLiveView();
        }

        boolean liveActive = (supportsLive && chkLiveView.isSelected());

        chkLiveView.setEnabled(supportsLive);
        String liveTip;
        if (!hasDb) {
            liveTip = TIP_LIVE_VIEW_NO_DB;
        } else if (!supportsLive) {
            liveTip = TIP_LIVE_VIEW_UNSUPPORTED;
        } else {
            liveTip = TIP_LIVE_VIEW_ENABLED;
        }
        chkLiveView.setToolTipText(liveTip);
        liveViewWrapper.setToolTipText(liveTip);

        btnSearch.setEnabled(hasDb && !liveActive);
        btnReset.setEnabled(searchActive && !liveActive);
        btnDelete.setEnabled(hasDb && !readOnly);
        btnOpen.setEnabled(hasDb && table.getSelectedRow() != -1);
    }

    private void onLiveViewToggled() {
        if (chkLiveView.isSelected()) {
            if (database == null || !database.supportsLiveView()) {
                chkLiveView.setSelected(false);
                updateButtonsState();
                return;
            }
            lastLivePosKey = null;
            lastLiveDbRev = -1L;
            updateButtonsState();
            scheduleLiveSearch(TriggerMode.IMMEDIATE);
            return;
        }

        stopLiveView();
        titleLabel.setText(formatDatabaseTitle(database));
        reloadTableRows();
        updateButtonsState();
        syncSelection(observedSession);
    }

    private void stopLiveView() {
        liveDebounceTimer.stop();
        liveCoordinator.cancel();
        liveSearchInFlight = false;
        lastLivePosKey = null;
        lastLiveDbRev = -1L;
    }

    private boolean isSidebarExpanded() {
        if (model == null) {
            return true;
        }
        return model.getDbSidebarState() == SidebarState.EXPANDED;
    }

    private boolean isLiveViewRunnable() {
        return chkLiveView.isSelected()
                && database != null
                && database.isOpen()
                && database.supportsLiveView()
                && isSidebarExpanded();
    }

    private void scheduleLiveSearch(TriggerMode mode) {
        if (!isLiveViewRunnable()) {
            return;
        }

        Board currentBoard = (observedSession != null) ? observedSession.getCurrentBoard() : null;
        if (currentBoard == null) {
            return;
        }

        String posKey = buildPositionKey(currentBoard);
        long dbRev = database.getRevision();
        if (posKey.equals(lastLivePosKey) && dbRev == lastLiveDbRev && !liveSearchInFlight) {
            titleLabel.setText(formatLiveTitle(database, tableModel.getRowCount()));
            return;
        }

        // Cancel obsolete work immediately when position changes rapidly.
        liveCoordinator.cancel();
        liveSearchInFlight = false;

        // Returning to the already-displayed cached position while a newer search was
        // in flight requires restoring the live title instead of leaving "(Filtering...)".
        if (posKey.equals(lastLivePosKey) && dbRev == lastLiveDbRev) {
            liveDebounceTimer.stop();
            titleLabel.setText(formatLiveTitle(database, tableModel.getRowCount()));
            return;
        }

        if (mode == TriggerMode.IMMEDIATE) {
            liveDebounceTimer.stop();
            dispatchLiveSearch();
        } else {
            liveDebounceTimer.restart();
        }
    }

    private void dispatchLiveSearch() {
        if (!isLiveViewRunnable()) {
            return;
        }

        Board currentBoard = (observedSession != null) ? observedSession.getCurrentBoard() : null;
        if (currentBoard == null) {
            return;
        }

        String posKey = buildPositionKey(currentBoard);
        long dbRev = database.getRevision();
        if (posKey.equals(lastLivePosKey) && dbRev == lastLiveDbRev && !liveSearchInFlight) {
            titleLabel.setText(formatLiveTitle(database, tableModel.getRowCount()));
            return;
        }

        liveSearchInFlight = true;
        titleLabel.setText(formatDatabaseTitle(database) + STATUS_FILTERING);
        liveCoordinator.submit(database, currentBoard.makeCopy(), dbRev, posKey, this::onLiveViewResult);
    }

    private void onLiveViewResult(LiveViewCoordinator.LiveViewResult result) {
        if (result.generation() != liveCoordinator.getGeneration()) {
            return;
        }

        liveSearchInFlight = false;

        if (!isLiveViewRunnable() || database == null || result.dbRevision() != database.getRevision()) {
            titleLabel.setText(formatDatabaseTitle(database));
            return;
        }

        if (result.games() == null) {
            titleLabel.setText(formatDatabaseTitle(database));
            updateButtonsState();
            return;
        }

        lastLivePosKey = result.positionKey();
        lastLiveDbRev = result.dbRevision();
        tableModel.setDataDirect(result.games());
        titleLabel.setText(formatLiveTitle(database, result.games().size()));
        updateButtonsState();

        if (tableModel.getRowCount() <= MAX_SYNC_SCAN_ROWS) {
            syncSelection(observedSession);
        } else {
            table.clearSelection();
        }
    }

    private static String buildPositionKey(Board board) {
        String fen = board.fen();
        int firstSpace = fen.indexOf(' ');
        if (firstSpace < 0) {
            return fen;
        }
        int secondSpace = fen.indexOf(' ', firstSpace + 1);
        if (secondSpace < 0) {
            return fen;
        }
        return fen.substring(0, secondSpace);
    }

    private static String formatLiveTitle(ChessDatabase db, int count) {
        String base = formatDatabaseTitle(db);
        String formattedCount = NumberFormat.getIntegerInstance().format(count);
        String unit = (count == 1) ? " game)" : " games)";
        return base + " (" + formattedCount + unit;
    }

    private void onModelChanged(PropertyChangeEvent evt) {
        String prop = evt.getPropertyName();
        boolean isDbChanged = PROP_ACTIVE_DB_CHANGED.equals(prop);
        boolean isSidebarChanged = Model_JFXChess.PROP_DB_SIDEBAR_STATE.equals(prop);
        boolean isNodeChanged = PROP_NODE_CHANGED.equals(prop);
        if (!isDbChanged && !isSidebarChanged && !isNodeChanged) {
            return;
        }

        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(() -> onModelChanged(evt));
            return;
        }

        if (isDbChanged) {
            setDatabase(model.getActiveDatabase());
            return;
        }

        if (isNodeChanged) {
            if (chkLiveView.isSelected() && isLiveViewRunnable()) {
                scheduleLiveSearch(TriggerMode.DEBOUNCED);
            }
            return;
        }

        if (model.getDbSidebarState() == SidebarState.COLLAPSED) {
            stopLiveView();
            titleLabel.setText(formatDatabaseTitle(database));
        } else if (chkLiveView.isSelected() && isLiveViewRunnable()) {
            scheduleLiveSearch(TriggerMode.IMMEDIATE);
        }
    }

    private void onWorkspaceChanged(PropertyChangeEvent evt) {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(() -> onWorkspaceChanged(evt));
            return;
        }

        String prop = evt.getPropertyName();
        if ("activeSessionChanged".equals(prop)) {
            bindActiveSession((GameSession) evt.getNewValue());
            return;
        }

        if (Workspace.PROP_DATABASE_CHANGED.equals(prop)) {
            onDatabaseChanged((ChessDatabaseEvent) evt.getNewValue());
        }
    }

    private void onDatabaseChanged(ChessDatabaseEvent event) {
        if (event == null || event.getDatabase() != database) {
            return;
        }

        if (chkLiveView.isSelected() && isLiveViewRunnable()) {
            lastLivePosKey = null;
            lastLiveDbRev = -1L;
            updateButtonsState();
            scheduleLiveSearch(TriggerMode.IMMEDIATE);
            return;
        }

        if (database.isSearchActive()
                && event.getType() == ChessDatabaseEvent.Type.GAME_DELETED) {
            Set<UUID> deletedIds = new HashSet<>();
            for (GameInfo affected : event.getAffectedGames()) {
                if (affected != null && affected.getId() != null) {
                    deletedIds.add(affected.getId());
                }
            }
            tableModel.removeByIds(deletedIds);
        } else {
            reloadTableRows();
        }

        updateButtonsState();
        syncSelection(observedSession);
    }

    private void bindActiveSession(GameSession session) {
        if (observedSession != null) {
            observedSession.removePropertyChangeListener(sessionListener);
        }

        observedSession = session;

        if (observedSession != null) {
            observedSession.addPropertyChangeListener(sessionListener);
        }

        if (chkLiveView.isSelected() && isLiveViewRunnable()) {
            scheduleLiveSearch(TriggerMode.DEBOUNCED);
        }

        if (!suppressSelectionSync && (!chkLiveView.isSelected() || tableModel.getRowCount() <= MAX_SYNC_SCAN_ROWS)) {
            syncSelection(observedSession);
        }
    }

    private void onSessionChanged(PropertyChangeEvent evt) {
        String prop = evt.getPropertyName();
        boolean isSource = PROP_PGN_SOURCE_CHANGED.equals(prop);
        boolean isPos = PROP_NODE_CHANGED.equals(prop) || GameSession.PROP_GAME_CHANGED.equals(prop);
        if (!isSource && !isPos) {
            return;
        }

        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(() -> onSessionChanged(evt));
            return;
        }

        if (isPos && chkLiveView.isSelected() && isLiveViewRunnable()) {
            scheduleLiveSearch(TriggerMode.DEBOUNCED);
        }

        if (isSource && !suppressSelectionSync) {
            if (!chkLiveView.isSelected() || tableModel.getRowCount() <= MAX_SYNC_SCAN_ROWS) {
                syncSelection(observedSession);
            }
        }
    }

    private Window resolveOwnerWindow() {
        Window ancestor = SwingUtilities.getWindowAncestor(this);
        if (ancestor != null) {
            return ancestor;
        }

        return model != null ? model.mainFrameRef : null;
    }

    private void suspendShortcuts() {
        if (model != null) {
            model.setShortcutsEnabled(false);
        }
    }

    private void resumeShortcuts() {
        if (model != null) {
            model.setShortcutsEnabled(true);
        }
    }

    private void applySectionBorders() {
        Color borderColor = UIManager.getColor("Component.borderColor");
        if (borderColor == null) {
            borderColor = UIManager.getColor("Separator.foreground");
        }
        if (borderColor == null) {
            borderColor = Color.LIGHT_GRAY;
        }

        int padV = HighDPIHelper.scaleUI(HEADER_PAD_V);
        int padH = HighDPIHelper.scaleUI(HEADER_PAD_H);
        int barPad = HighDPIHelper.scaleUI(BTN_BAR_PAD);

        setBorder(BorderFactory.createMatteBorder(0, BORDER_PX, 0, 0, borderColor));
        headerPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, BORDER_PX, 0, borderColor),
                BorderFactory.createEmptyBorder(padV, padH, padV, padH)
        ));
        buttonBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(BORDER_PX, 0, 0, 0, borderColor),
                BorderFactory.createEmptyBorder(barPad, barPad, barPad, barPad)
        ));
    }

    private static String formatDatabaseTitle(ChessDatabase db) {
        if (db == null || db.getFilename() == null || db.getFilename().isBlank()) {
            return TITLE_DEFAULT;
        }

        String title = TITLE_PREFIX + new File(db.getFilename()).getName();
        if (db.isReadOnly()) {
            title = title + READ_ONLY_SUFFIX;
        }
        return title;
    }

    // JTable that stretches when wider than minTableWidth and scrolls horizontally when narrower.
    private static class DatabaseTable extends JTable {

        private int minTableWidth;

        DatabaseTable(AbstractTableModel model) {
            super(model);
        }

        void setMinTableWidth(int width) {
            this.minTableWidth = width;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return getParent() != null && getParent().getWidth() >= minTableWidth;
        }

        @Override
        public Dimension getPreferredSize() {
            Dimension d = super.getPreferredSize();
            if (getParent() != null && getParent().getWidth() < minTableWidth) {
                return new Dimension(minTableWidth, d.height);
            }
            return d;
        }
    }

    // FlowLayout that computes wrapped preferred height so buttons stay visible in narrow sidebars.
    private static class WrapFlowLayout extends FlowLayout {

        WrapFlowLayout(int align, int hgap, int vgap) {
            super(align, hgap, vgap);
        }

        @Override
        public Dimension preferredLayoutSize(Container target) {
            return computeSize(target);
        }

        @Override
        public Dimension minimumLayoutSize(Container target) {
            Dimension d = computeSize(target);
            d.width = Math.max(0, d.width - (getHgap() + 1));
            return d;
        }

        private Dimension computeSize(Container target) {
            synchronized (target.getTreeLock()) {
                int targetWidth = target.getWidth();
                if (targetWidth <= 0 && target.getParent() != null) {
                    targetWidth = target.getParent().getWidth();
                }

                Insets insets = target.getInsets();
                int hgap = getHgap();
                int vgap = getVgap();
                int maxWidth = (targetWidth > 0)
                        ? Math.max(1, targetWidth - insets.left - insets.right - (hgap * 2))
                        : Integer.MAX_VALUE;

                int x = 0;
                int y = insets.top + vgap;
                int rowHeight = 0;
                int maxRowWidth = 0;

                int count = target.getComponentCount();
                for (int i = 0; i < count; i++) {
                    Component comp = target.getComponent(i);
                    if (!comp.isVisible()) {
                        continue;
                    }

                    Dimension d = comp.getPreferredSize();
                    if (x > 0 && x + hgap + d.width > maxWidth) {
                        maxRowWidth = Math.max(maxRowWidth, x);
                        x = 0;
                        y += rowHeight + vgap;
                        rowHeight = 0;
                    }

                    if (x > 0) {
                        x += hgap;
                    }
                    x += d.width;
                    rowHeight = Math.max(rowHeight, d.height);
                }

                maxRowWidth = Math.max(maxRowWidth, x);
                int totalHeight = y + rowHeight + vgap + insets.bottom;
                int totalWidth = maxRowWidth + insets.left + insets.right + (hgap * 2);

                return new Dimension(totalWidth, totalHeight);
            }
        }
    }

    private static class GameTableModel extends AbstractTableModel {

        private static final String[] COLUMNS = {
                "No", "White", "Elo", "Black", "Elo", "Result", "Event", "Date"
        };

        private static final int COL_NO = 0;
        private static final int COL_WHITE = 1;
        private static final int COL_WHITE_ELO = 2;
        private static final int COL_BLACK = 3;
        private static final int COL_BLACK_ELO = 4;
        private static final int COL_RESULT = 5;
        private static final int COL_EVENT = 6;
        private static final int COL_DATE = 7;

        private List<GameInfo> games;

        GameTableModel(List<GameInfo> games) {
            this.games = games != null ? new ArrayList<>(games) : new ArrayList<>();
        }

        @Override
        public int getRowCount() {
            return games.size();
        }

        @Override
        public int getColumnCount() {
            return COLUMNS.length;
        }

        @Override
        public String getColumnName(int col) {
            return COLUMNS[col];
        }

        @Override
        public Object getValueAt(int row, int col) {
            GameInfo g = games.get(row);
            switch (col) {
                case COL_NO:
                    return row + 1;
                case COL_WHITE:
                    return g.getWhite();
                case COL_WHITE_ELO:
                    return g.getWhiteElo();
                case COL_BLACK:
                    return g.getBlack();
                case COL_BLACK_ELO:
                    return g.getBlackElo();
                case COL_RESULT:
                    return g.getResult();
                case COL_EVENT:
                    return g.getEvent();
                case COL_DATE:
                    return g.getDate();
                default:
                    return "";
            }
        }

        @Override
        public Class<?> getColumnClass(int columnIndex) {
            if (columnIndex == COL_NO) {
                return Integer.class;
            }
            return String.class;
        }

        GameInfo getGameAt(int row) {
            return games.get(row);
        }

        int indexOfGameId(UUID gameId) {
            if (gameId == null) {
                return -1;
            }
            // Delegates to List.indexOf so virtual SCID5 views resolve in O(1)/O(log N).
            return games.indexOf(new GameInfo(gameId));
        }

        void removeRow(int row) {
            if (!(games instanceof ArrayList<?>)) {
                games = new ArrayList<>(games);
            }
            games.remove(row);
            fireTableRowsDeleted(row, row);
        }

        void removeByIds(Set<UUID> ids) {
            if (ids == null || ids.isEmpty()) {
                return;
            }
            if (!(games instanceof ArrayList<?>)) {
                ArrayList<GameInfo> filtered = new ArrayList<>();
                boolean removed = false;
                for (GameInfo g : games) {
                    if (g != null && ids.contains(g.getId())) {
                        removed = true;
                    } else {
                        filtered.add(g);
                    }
                }
                if (removed) {
                    games = filtered;
                    fireTableDataChanged();
                }
                return;
            }
            boolean removed = games.removeIf(g -> g != null && ids.contains(g.getId()));
            if (removed) {
                fireTableDataChanged();
            }
        }

        void setData(List<GameInfo> newEntries) {
            this.games = newEntries != null ? new ArrayList<>(newEntries) : new ArrayList<>();
            fireTableDataChanged();
        }

        // Adopt an owned snapshot list directly without copying millions of references on EDT.
        void setDataDirect(List<GameInfo> ownedEntries) {
            this.games = (ownedEntries != null) ? ownedEntries : new ArrayList<>();
            fireTableDataChanged();
        }
    }
}
