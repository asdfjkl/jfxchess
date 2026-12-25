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
import org.asdfjkl.jfxchess.lib.Move;
import org.asdfjkl.jfxchess.lib.PolyglotExtEntry;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableColumn;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;

// Opening book panel: move statistics table above a footer showing the active book and selector.
public class View_Book extends JPanel implements PropertyChangeListener {

    private static final String EVT_NODE_CHANGED = "currentGameNodeChanged";
    private static final String EVT_GAME_CHANGED = "gameChanged";
    private static final String EVT_BOOK_CHANGED = "bookChanged";

    private static final String BTN_SELECT_BOOK = I18n.tr("book.select");
    private static final String NO_BOOK_TEXT = I18n.tr("book.none.loaded");

    private static final int COL_MOVE = 0;
    private static final int COL_COUNT = 1;
    private static final int COL_WDL = 2;
    private static final int COL_ELO = 3;
    private static final int COLUMN_COUNT = 4;

    private static final int BASE_ROW_HEIGHT = 28;
    private static final int ROW_V_PADDING = 8;

    private static final int MOVE_MIN_W = 55;
    private static final int MOVE_PREF_W = 72;
    private static final int MOVE_MAX_W = 160;

    private static final int COUNT_MIN_W = 55;
    private static final int COUNT_PREF_W = 75;
    private static final int COUNT_MAX_W = 160;

    private static final int WDL_MIN_W = 140;
    private static final int WDL_PREF_W = 260;

    private static final int ELO_MIN_W = 50;
    private static final int ELO_PREF_W = 65;
    private static final int ELO_MAX_W = 140;

    private static final int DOUBLE_CLICK_COUNT = 2;
    private static final int BORDER_PX = 1;
    private static final int FOOTER_PAD_V = 4;
    private static final int FOOTER_PAD_H = 6;
    private static final int FOOTER_GAP = 8;

    private final ExtPolyglotTableModel tableModel;
    private final Model_JFXChess model;
    private final GameSession gameSession;
    private final Controller_Board controller_Board;

    private final JTable table;
    private final JPanel footerPanel;
    private final JLabel bookNameLabel;
    private final JButton selectBookBtn;

    public View_Book(Model_JFXChess model,
                     GameSession gameSession,
                     Controller_Board controller_Board) {
        this(model, gameSession, null, controller_Board);
    }

    public View_Book(Model_JFXChess model,
                     GameSession gameSession,
                     Controller_UI controllerUI,
                     Controller_Board controller_Board) {
        super(new BorderLayout());

        this.model = model;
        this.gameSession = gameSession;
        this.controller_Board = controller_Board;

        gameSession.addPropertyChangeListener(this);
        model.addListener(this);

        tableModel = new ExtPolyglotTableModel(new ArrayList<>());
        table = new BookTable();
        configureTable();

        JScrollPane bookScroll = new JScrollPane(table);
        bookScroll.setBorder(BorderFactory.createEmptyBorder());

        bookNameLabel = new JLabel(NO_BOOK_TEXT);
        selectBookBtn = new JButton(BTN_SELECT_BOOK);
        footerPanel = createFooterPanel(controllerUI);

        add(bookScroll, BorderLayout.CENTER);
        add(footerPanel, BorderLayout.SOUTH);

        applyFooterStyle();
        refresh();
    }

    public JTable getTable() {
        return table;
    }

    public String getBookLabelText() {
        return bookNameLabel.getText();
    }

    @Override
    public void updateUI() {
        super.updateUI();
        if (footerPanel != null) {
            applyFooterStyle();
        }
    }

    private void configureTable() {
        table.setModel(tableModel);
        table.setRowSorter(null);
        table.getTableHeader().setReorderingAllowed(false);
        table.setFillsViewportHeight(true);
        table.setCursor(new Cursor(Cursor.HAND_CURSOR));

        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                handleClick(e);
            }
        });

        table.getColumnModel().getColumn(COL_WDL).setCellRenderer(new WinDrawLossRenderer());

        DefaultTableCellRenderer centerCellRenderer = new DefaultTableCellRenderer();
        centerCellRenderer.setHorizontalAlignment(SwingConstants.CENTER);
        table.getColumnModel().getColumn(COL_COUNT).setCellRenderer(centerCellRenderer);
        table.getColumnModel().getColumn(COL_ELO).setCellRenderer(centerCellRenderer);

        table.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);

        applyHeaderRenderers();
        applyScaledLayout(table);
    }

    // Place the left-aligned filename in CENTER so long names truncate without hiding the button.
    private JPanel createFooterPanel(Controller_UI controllerUI) {
        bookNameLabel.setHorizontalAlignment(SwingConstants.LEFT);

        selectBookBtn.setFocusable(false);
        if (controllerUI != null) {
            selectBookBtn.addActionListener(controllerUI.selectBookFile());
        }

        JPanel panel = new JPanel(new BorderLayout(HighDPIHelper.scaleUI(FOOTER_GAP), 0));
        panel.add(bookNameLabel, BorderLayout.CENTER);
        panel.add(selectBookBtn, BorderLayout.EAST);
        return panel;
    }

    private void applyFooterStyle() {
        Color borderColor = UIManager.getColor("Component.borderColor");
        if (borderColor == null) {
            borderColor = UIManager.getColor("Separator.foreground");
        }
        if (borderColor == null) {
            borderColor = Color.LIGHT_GRAY;
        }

        int padV = HighDPIHelper.scaleUI(FOOTER_PAD_V);
        int padH = HighDPIHelper.scaleUI(FOOTER_PAD_H);
        int gap = HighDPIHelper.scaleUI(FOOTER_GAP);

        if (footerPanel.getLayout() instanceof BorderLayout layout) {
            layout.setHgap(gap);
        }

        footerPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(BORDER_PX, 0, 0, 0, borderColor),
                BorderFactory.createEmptyBorder(padV, padH, padV, padH)
        ));
    }

    private void updateBookLabel() {
        String fileName = model.getBookFileName();
        if (fileName == null || fileName.isEmpty()) {
            bookNameLabel.setText(NO_BOOK_TEXT);
            bookNameLabel.setToolTipText(null);
            return;
        }

        bookNameLabel.setText(fileName);
        bookNameLabel.setToolTipText(fileName);
    }

    // Wrap the LaF default header renderer so alignment never drops FlatLaf header styling.
    private void applyHeaderRenderers() {
        if (table.getColumnModel() == null || table.getColumnModel().getColumnCount() < COLUMN_COUNT) {
            return;
        }

        TableCellRenderer leadingHeader = buildHeaderRenderer(SwingConstants.LEADING);
        TableCellRenderer centerHeader = buildHeaderRenderer(SwingConstants.CENTER);

        table.getColumnModel().getColumn(COL_MOVE).setHeaderRenderer(leadingHeader);
        table.getColumnModel().getColumn(COL_COUNT).setHeaderRenderer(centerHeader);
        table.getColumnModel().getColumn(COL_WDL).setHeaderRenderer(leadingHeader);
        table.getColumnModel().getColumn(COL_ELO).setHeaderRenderer(centerHeader);
    }

    private TableCellRenderer buildHeaderRenderer(int alignment) {
        return (tbl, value, isSelected, hasFocus, row, column) -> {
            TableCellRenderer base = tbl.getTableHeader().getDefaultRenderer();
            Component comp = base.getTableCellRendererComponent(
                    tbl, value, isSelected, hasFocus, row, column
            );
            if (comp instanceof JLabel label) {
                label.setHorizontalAlignment(alignment);
            }
            return comp;
        };
    }

    // Scale row height and column bounds with FlatLaf logical UI scale and font metrics.
    private void applyScaledLayout(JTable target) {
        int scaledRow = HighDPIHelper.scaleUI(BASE_ROW_HEIGHT);
        if (target.getFont() != null) {
            int fontRow = target.getFontMetrics(target.getFont()).getHeight()
                    + HighDPIHelper.scaleUI(ROW_V_PADDING);
            scaledRow = Math.max(scaledRow, fontRow);
        }
        target.setRowHeight(scaledRow);

        if (target.getColumnModel() == null || target.getColumnModel().getColumnCount() < COLUMN_COUNT) {
            return;
        }

        setColBounds(
                target.getColumnModel().getColumn(COL_MOVE),
                HighDPIHelper.scaleUI(MOVE_MIN_W),
                HighDPIHelper.scaleUI(MOVE_PREF_W),
                HighDPIHelper.scaleUI(MOVE_MAX_W)
        );
        setColBounds(
                target.getColumnModel().getColumn(COL_COUNT),
                HighDPIHelper.scaleUI(COUNT_MIN_W),
                HighDPIHelper.scaleUI(COUNT_PREF_W),
                HighDPIHelper.scaleUI(COUNT_MAX_W)
        );
        setColBounds(
                target.getColumnModel().getColumn(COL_WDL),
                HighDPIHelper.scaleUI(WDL_MIN_W),
                HighDPIHelper.scaleUI(WDL_PREF_W),
                Integer.MAX_VALUE
        );
        setColBounds(
                target.getColumnModel().getColumn(COL_ELO),
                HighDPIHelper.scaleUI(ELO_MIN_W),
                HighDPIHelper.scaleUI(ELO_PREF_W),
                HighDPIHelper.scaleUI(ELO_MAX_W)
        );
    }

    // Lift maxWidth first so resizing across scale changes never clamps min/preferred widths.
    private void setColBounds(TableColumn col, int minW, int prefW, int maxW) {
        col.setMaxWidth(Integer.MAX_VALUE);
        col.setMinWidth(minW);
        col.setPreferredWidth(prefW);
        col.setMaxWidth(maxW);
    }

    private void handleClick(MouseEvent e) {
        if (gameSession.isBlockGui()) {
            return;
        }
        if (!SwingUtilities.isLeftMouseButton(e)
                || e.getClickCount() != DOUBLE_CLICK_COUNT) {
            return;
        }

        int row = table.rowAtPoint(e.getPoint());
        if (row < 0) {
            return;
        }

        int modelRow = table.convertRowIndexToModel(row);
        PolyglotExtEntry entry = tableModel.getEntry(modelRow);
        if (entry == null) {
            return;
        }
        applyMove(entry.getMove());
    }

    private void applyMove(String move) {
        if (move == null || move.isBlank()) {
            return;
        }
        Board board = gameSession.getCurrentBoard();
        if (board == null) {
            return;
        }
        Move m;
        try {
            m = new Move(move);
        } catch (IllegalArgumentException ignored) {
            return;
        }
        if (!board.isLegal(m)) {
            return;
        }
        controller_Board.applyMove(m);
    }

    // Optional: access selected entry
    public PolyglotExtEntry getSelectedEntry() {
        int row = table.getSelectedRow();
        if (row >= 0) {
            return tableModel.getEntry(table.convertRowIndexToModel(row));
        }
        return null;
    }

    public void refresh() {
        tableModel.setData(model.findBookEntries(gameSession));
        updateBookLabel();
    }

    // Filter out model-level position events that belong to other tabs.
    private boolean isRelevantEvent(PropertyChangeEvent evt) {
        String name = evt.getPropertyName();

        if (EVT_BOOK_CHANGED.equals(name)) {
            return true;
        }

        boolean isPosEvent = EVT_NODE_CHANGED.equals(name)
                || EVT_GAME_CHANGED.equals(name);
        if (!isPosEvent) {
            return false;
        }

        if (evt.getSource() == model && model.getGameSession() != gameSession) {
            return false;
        }

        return true;
    }

    // Detach model and session listeners when the owning tab closes.
    void dispose() {
        if (model != null) {
            model.removeListener(this);
        }
        if (gameSession != null) {
            gameSession.removePropertyChangeListener(this);
        }
    }

    @Override
    public void propertyChange(PropertyChangeEvent evt) {
        if (!isRelevantEvent(evt)) {
            return;
        }

        refresh();
    }

    // Reapply logical UI scaling on LaF or font updates.
    private final class BookTable extends JTable {
        @Override
        public void updateUI() {
            super.updateUI();
            applyScaledLayout(this);
        }
    }
}