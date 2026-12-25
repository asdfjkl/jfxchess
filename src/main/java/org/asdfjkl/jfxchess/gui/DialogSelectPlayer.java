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

import org.asdfjkl.jfxchess.lib.EmbeddedOpeningBook;
import org.asdfjkl.jfxchess.lib.PlayerDirectory;
import org.asdfjkl.jfxchess.lib.PlayerSummary;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableColumn;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

// Modal player selection dialog with debounced live filtering, sorting, and multi-select alias merge.
public class DialogSelectPlayer extends JDialog {

    private static final int DIALOG_WIDTH = 700;
    private static final int DIALOG_HEIGHT = 520;
    private static final int OUTER_PAD = 10;
    private static final int FILTER_DEBOUNCE_MS = 120;
    private static final int DOUBLE_CLICK = 2;

    private static final int COL_NAME = 0;
    private static final int COL_GAMES = 1;
    private static final int COL_PEAK = 2;
    private static final int COL_LATEST = 3;
    private static final int COL_YEAR = 4;

    private static final int[] BASE_COL_WIDTHS = {270, 90, 90, 90, 90};
    private static final String ACTION_CONFIRM = "confirmPlayer";

    private enum SortDir {
        ASC,
        DESC
    }

    private static final class DepthOption {
        final String label;
        final int plies;

        DepthOption(String label, int plies) {
            this.label = label;
            this.plies = plies;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private static final DepthOption[] DEPTH_OPTIONS = {
            new DepthOption(I18n.tr("player.depth20"), 20),
            new DepthOption(I18n.tr("player.depth30"), 30),
            new DepthOption(I18n.tr("player.depth40"), EmbeddedOpeningBook.DEFAULT_MAX_PLIES),
            new DepthOption(I18n.tr("player.depthFullGame"), EmbeddedOpeningBook.FULL_GAME_PLIES)
    };
    private static final int DEFAULT_DEPTH_INDEX = 2; // 40 plies

    private final PlayerDirectory directory;
    private final PlayerTableModel tableModel;
    private final JTable table;
    private final JTextField txtFilter;
    private final JLabel lblCount;
    private final JComboBox<DepthOption> cmbDepth;
    private final JButton btnGenerate;
    private final Timer filterTimer;

    private int sortCol = COL_GAMES;
    private SortDir sortDir = SortDir.DESC;
    private boolean confirmed = false;

    public DialogSelectPlayer(Window owner, String dbName, PlayerDirectory directory) {
        super(owner, buildTitle(dbName), ModalityType.APPLICATION_MODAL);
        this.directory = directory;
        this.tableModel = new PlayerTableModel(directory.getAll());
        this.table = new JTable(tableModel);
        this.txtFilter = new JTextField();
        this.lblCount = new JLabel();
        this.cmbDepth = new JComboBox<>(DEPTH_OPTIONS);
        this.cmbDepth.setSelectedIndex(DEFAULT_DEPTH_INDEX);
        this.btnGenerate = new JButton(I18n.tr("player.generateReport"));
        this.filterTimer = new Timer(FILTER_DEBOUNCE_MS, e -> applyFilter());
        this.filterTimer.setRepeats(false);

        configureTable();
        buildUi();
        wireEvents();
        updateCountLabel();
        updateGenerateEnabled();

        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setSize(HighDPIHelper.scaleUI(DIALOG_WIDTH), HighDPIHelper.scaleUI(DIALOG_HEIGHT));
        setMinimumSize(new Dimension(HighDPIHelper.scaleUI(560), HighDPIHelper.scaleUI(380)));
        setLocationRelativeTo(owner);

        SwingUtilities.invokeLater(txtFilter::requestFocusInWindow);
    }

    @Override
    public void dispose() {
        if (filterTimer != null) {
            filterTimer.stop();
        }
        super.dispose();
    }

    public boolean isConfirmed() {
        return confirmed;
    }

    public List<PlayerSummary> getSelectedPlayers() {
        int[] rows = table.getSelectedRows();
        ArrayList<PlayerSummary> out = new ArrayList<>(rows.length);
        for (int row : rows) {
            PlayerSummary p = tableModel.getAt(row);
            if (p != null) {
                out.add(p);
            }
        }
        return out;
    }

    public int getBookMaxPlies() {
        DepthOption opt = (DepthOption) cmbDepth.getSelectedItem();
        return (opt != null) ? opt.plies : EmbeddedOpeningBook.DEFAULT_MAX_PLIES;
    }

    private void buildUi() {
        int pad = HighDPIHelper.scaleUI(OUTER_PAD);

        JButton btnClear = new JButton(I18n.tr("common.clear"));
        btnClear.addActionListener(e -> {
            txtFilter.setText("");
            txtFilter.requestFocusInWindow();
        });

        JPanel filterRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        filterRight.setOpaque(false);
        filterRight.add(btnClear);
        filterRight.add(lblCount);

        JPanel filterPanel = new JPanel(new BorderLayout(8, 0));
        filterPanel.setBorder(BorderFactory.createEmptyBorder(pad, pad, pad / 2, pad));
        filterPanel.add(new JLabel(I18n.tr("common.filter") + ":"), BorderLayout.WEST);
        filterPanel.add(txtFilter, BorderLayout.CENTER);
        filterPanel.add(filterRight, BorderLayout.EAST);

        JScrollPane scroll = new JScrollPane(table);
        JPanel tableWrap = new JPanel(new BorderLayout());
        tableWrap.setBorder(BorderFactory.createEmptyBorder(0, pad, 0, pad));
        tableWrap.add(scroll, BorderLayout.CENTER);

        JLabel tipLabel = new JLabel(
                I18n.tr("player.selectionTip"));
        if (UIManager.getColor("Label.disabledForeground") != null) {
            tipLabel.setForeground(UIManager.getColor("Label.disabledForeground"));
        }

        JPanel depthPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        depthPanel.setOpaque(false);
        depthPanel.add(new JLabel(I18n.tr("player.bookDepth") + ":"));
        depthPanel.add(cmbDepth);

        JButton btnCancel = new JButton(I18n.tr("common.cancel"));
        btnCancel.addActionListener(e -> cancelDialog());

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        btnPanel.setOpaque(false);
        btnPanel.add(btnGenerate);
        btnPanel.add(btnCancel);

        JPanel controlsRow = new JPanel(new BorderLayout(8, 0));
        controlsRow.setOpaque(false);
        controlsRow.add(depthPanel, BorderLayout.WEST);
        controlsRow.add(btnPanel, BorderLayout.EAST);

        JPanel footer = new JPanel(new BorderLayout(0, 6));
        footer.setBorder(BorderFactory.createEmptyBorder(pad / 2, pad, pad, pad));
        footer.add(tipLabel, BorderLayout.NORTH);
        footer.add(controlsRow, BorderLayout.SOUTH);

        getRootPane().setDefaultButton(btnGenerate);

        setLayout(new BorderLayout());
        add(filterPanel, BorderLayout.NORTH);
        add(tableWrap, BorderLayout.CENTER);
        add(footer, BorderLayout.SOUTH);
    }

    private void configureTable() {
        table.setFillsViewportHeight(true);
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS);
        table.getTableHeader().setReorderingAllowed(false);

        DefaultTableCellRenderer rightRenderer = new DefaultTableCellRenderer();
        rightRenderer.setHorizontalAlignment(SwingConstants.RIGHT);

        for (int i = 0; i < BASE_COL_WIDTHS.length; i++) {
            TableColumn col = table.getColumnModel().getColumn(i);
            col.setPreferredWidth(HighDPIHelper.scaleUI(BASE_COL_WIDTHS[i]));
            if (i > COL_NAME) {
                col.setCellRenderer(rightRenderer);
            }
        }
    }

    private void wireEvents() {
        txtFilter.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                filterTimer.restart();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                filterTimer.restart();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                filterTimer.restart();
            }
        });

        txtFilter.addActionListener(e -> confirmSelection());

        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateGenerateEnabled();
            }
        });

        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e) && e.getClickCount() == DOUBLE_CLICK) {
                    confirmSelection();
                }
            }
        });

        JTableHeader header = table.getTableHeader();
        header.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int col = header.columnAtPoint(e.getPoint());
                if (col >= 0) {
                    toggleSort(col);
                }
            }
        });

        table.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), ACTION_CONFIRM);
        table.getActionMap().put(ACTION_CONFIRM, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                confirmSelection();
            }
        });

        btnGenerate.addActionListener(e -> confirmSelection());

        getRootPane().registerKeyboardAction(
                e -> cancelDialog(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW
        );
    }

    private void applyFilter() {
        List<PlayerSummary> matches = directory.filter(txtFilter.getText());
        List<PlayerSummary> sorted = sortList(matches);
        tableModel.setRows(sorted);
        if (!sorted.isEmpty()) {
            table.setRowSelectionInterval(0, 0);
        } else {
            table.clearSelection();
        }
        updateCountLabel();
        updateGenerateEnabled();
    }

    private void toggleSort(int column) {
        if (sortCol == column) {
            sortDir = (sortDir == SortDir.ASC) ? SortDir.DESC : SortDir.ASC;
        } else {
            sortCol = column;
            sortDir = (column == COL_NAME) ? SortDir.ASC : SortDir.DESC;
        }
        tableModel.setRows(sortList(tableModel.getRows()));
        updateHeaderIndicators();
    }

    private List<PlayerSummary> sortList(List<PlayerSummary> input) {
        ArrayList<PlayerSummary> copy = new ArrayList<>(input);
        Comparator<PlayerSummary> cmp = switch (sortCol) {
            case COL_NAME -> Comparator.comparing(PlayerSummary::getName, String.CASE_INSENSITIVE_ORDER);
            case COL_PEAK -> Comparator.comparingInt(PlayerSummary::getPeakElo);
            case COL_LATEST -> Comparator.comparingInt(PlayerSummary::getLatestElo);
            case COL_YEAR -> Comparator.comparingInt(PlayerSummary::getLastYear);
            default -> Comparator.comparingInt(PlayerSummary::getGameCount);
        };
        if (sortDir == SortDir.DESC) {
            cmp = cmp.reversed();
        }
        cmp = cmp.thenComparing(PlayerSummary::getName, String.CASE_INSENSITIVE_ORDER);
        copy.sort(cmp);
        return copy;
    }

    private void updateHeaderIndicators() {
        String[] base = {I18n.tr("player.columnName"), I18n.tr("player.columnGames"), I18n.tr("player.columnPeakElo"), I18n.tr("player.columnLatestElo"), I18n.tr("player.columnLastYear")};
        String arrow = (sortDir == SortDir.ASC) ? " \u25B2" : " \u25BC";
        for (int i = 0; i < base.length; i++) {
            String title = (i == sortCol) ? (base[i] + arrow) : base[i];
            table.getColumnModel().getColumn(i).setHeaderValue(title);
        }
        table.getTableHeader().repaint();
    }

    private void cancelDialog() {
        filterTimer.stop();
        dispose();
    }

    private void confirmSelection() {
        // Flush any pending debounced filter so fast type+Enter confirms the new match.
        if (filterTimer.isRunning()) {
            filterTimer.stop();
            applyFilter();
        }
        if (table.getSelectedRowCount() <= 0) {
            return;
        }
        filterTimer.stop();
        confirmed = true;
        dispose();
    }

    private void updateGenerateEnabled() {
        btnGenerate.setEnabled(table.getSelectedRowCount() > 0);
    }

    private void updateCountLabel() {
        NumberFormat nf = NumberFormat.getIntegerInstance();
        lblCount.setText(nf.format(tableModel.getRowCount()) + " / " + nf.format(directory.size()));
    }

    private static String buildTitle(String dbName) {
        if (dbName == null || dbName.isBlank()) {
            return I18n.tr("player.selectTitle");
        }
        return I18n.tr("player.selectTitle") + " - " + dbName;
    }

    private static final class PlayerTableModel extends AbstractTableModel {

        private static final String[] COLUMNS = {
                I18n.tr("player.columnName"), I18n.tr("player.columnGames") + " \u25BC", I18n.tr("player.columnPeakElo"), I18n.tr("player.columnLatestElo"), I18n.tr("player.columnLastYear")
        };
        private List<PlayerSummary> rows;

        PlayerTableModel(List<PlayerSummary> initial) {
            this.rows = new ArrayList<>(initial);
        }

        void setRows(List<PlayerSummary> newRows) {
            this.rows = new ArrayList<>(newRows);
            fireTableDataChanged();
        }

        List<PlayerSummary> getRows() {
            return rows;
        }

        PlayerSummary getAt(int index) {
            if (index < 0 || index >= rows.size()) {
                return null;
            }
            return rows.get(index);
        }

        @Override
        public int getRowCount() {
            return rows.size();
        }

        @Override
        public int getColumnCount() {
            return COLUMNS.length;
        }

        @Override
        public String getColumnName(int column) {
            return COLUMNS[column];
        }

        @Override
        public Object getValueAt(int rowIndex, int columnIndex) {
            PlayerSummary p = rows.get(rowIndex);
            return switch (columnIndex) {
                case COL_NAME -> p.getName();
                case COL_GAMES -> NumberFormat.getIntegerInstance().format(p.getGameCount());
                case COL_PEAK -> formatOptionalInt(p.getPeakElo());
                case COL_LATEST -> formatOptionalInt(p.getLatestElo());
                case COL_YEAR -> formatOptionalInt(p.getLastYear());
                default -> "";
            };
        }

        private static String formatOptionalInt(int v) {
            return (v > 0) ? Integer.toString(v) : "--";
        }
    }
}
