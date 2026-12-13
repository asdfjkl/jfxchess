/* JFXChess - A Chess Graphical User Interface
 * Copyright (C) 2020-2026 Dominik Klein
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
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

import javax.swing.DefaultCellEditor;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JList;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.table.TableCellEditor;
import javax.swing.table.TableColumnModel;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.ContainerAdapter;
import java.awt.event.ContainerEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.io.File;

// Builds JFileChooser instances with mouse-triggered inline rename disabled
// so double-clicking folders always navigates, while New Folder stays intact.
public final class FileChooserFactory {

    private static final String PROP_LIST_FILE = "List.isFileList";
    private static final String PROP_TABLE_FILE = "Table.isFileList";
    private static final String PROP_COLUMN_MODEL = "columnModel";
    private static final String PROP_TABLE_PATCHED = "jfxchess.tablePatched";
    private static final String PROP_CONTAINER_WATCHED = "jfxchess.containerWatched";
    private static final String FILE_PANE_HANDLER_TOKEN = "FilePane$Handler";
    private static final int FILENAME_COLUMN_INDEX = 0;
    private static final int SINGLE_CLICK = 1;

    private FileChooserFactory() {
    }

    public static JFileChooser create() {
        return create(null);
    }

    public static JFileChooser create(File initialDir) {
        JFileChooser chooser;
        if (initialDir != null && initialDir.exists() && initialDir.isDirectory()) {
            chooser = new JFileChooser(initialDir);
        } else {
            chooser = new JFileChooser();
        }

        patchTree(chooser);
        return chooser;
    }

    private static void patchTree(Component component) {
        if (component instanceof JList<?> list) {
            patchList(list);
        }

        if (component instanceof JTable table) {
            patchTable(table);
        }

        if (!(component instanceof Container container)) {
            return;
        }

        watchContainer(container);
        for (Component child : container.getComponents()) {
            patchTree(child);
        }
    }

    // Watch containers because FilePane builds the Details JTable lazily on toggle.
    private static void watchContainer(Container container) {
        if (container instanceof JComponent jc) {
            if (Boolean.TRUE.equals(jc.getClientProperty(PROP_CONTAINER_WATCHED))) {
                return;
            }
            jc.putClientProperty(PROP_CONTAINER_WATCHED, Boolean.TRUE);
        }

        container.addContainerListener(new ContainerAdapter() {
            @Override
            public void componentAdded(ContainerEvent e) {
                patchTree(e.getChild());
            }
        });
    }

    private static void patchList(JList<?> list) {
        if (!Boolean.TRUE.equals(list.getClientProperty(PROP_LIST_FILE))) {
            return;
        }

        for (MouseListener listener : list.getMouseListeners()) {
            if (listener instanceof NoRenameMouseListener) {
                continue;
            }
            if (!listener.getClass().getName().contains(FILE_PANE_HANDLER_TOKEN)) {
                continue;
            }

            list.removeMouseListener(listener);
            list.addMouseListener(new NoRenameMouseListener(listener));
        }
    }

    private static void patchTable(JTable table) {
        if (!Boolean.TRUE.equals(table.getClientProperty(PROP_TABLE_FILE))) {
            return;
        }

        disableTableMouseEdit(table);

        if (Boolean.TRUE.equals(table.getClientProperty(PROP_TABLE_PATCHED))) {
            return;
        }

        table.putClientProperty(PROP_TABLE_PATCHED, Boolean.TRUE);
        table.addPropertyChangeListener(PROP_COLUMN_MODEL, evt -> disableTableMouseEdit(table));
    }

    // Raise clickCountToStart so mouse clicks never edit cells, while programmatic
    // editCellAt(row, 0) from New Folder (null event) still returns editable=true.
    private static void disableTableMouseEdit(JTable table) {
        TableColumnModel model = table.getColumnModel();
        if (model == null || model.getColumnCount() <= FILENAME_COLUMN_INDEX) {
            return;
        }

        TableCellEditor editor = model.getColumn(FILENAME_COLUMN_INDEX).getCellEditor();
        if (editor instanceof DefaultCellEditor defaultEditor) {
            defaultEditor.setClickCountToStart(Integer.MAX_VALUE);
        }
    }

    // Suppresses left single-click rename in FilePane$Handler while preserving
    // BasicListUI selection, double-click folder entry, and right-click menus.
    private static final class NoRenameMouseListener implements MouseListener {

        private final MouseListener delegate;

        private NoRenameMouseListener(MouseListener delegate) {
            this.delegate = delegate;
        }

        @Override
        public void mouseClicked(MouseEvent e) {
            if (SwingUtilities.isLeftMouseButton(e) && e.getClickCount() == SINGLE_CLICK) {
                return;
            }
            delegate.mouseClicked(e);
        }

        @Override
        public void mousePressed(MouseEvent e) {
            delegate.mousePressed(e);
        }

        @Override
        public void mouseReleased(MouseEvent e) {
            delegate.mouseReleased(e);
        }

        @Override
        public void mouseEntered(MouseEvent e) {
            delegate.mouseEntered(e);
        }

        @Override
        public void mouseExited(MouseEvent e) {
            delegate.mouseExited(e);
        }
    }
}
