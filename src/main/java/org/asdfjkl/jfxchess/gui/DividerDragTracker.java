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

import javax.swing.JSplitPane;
import javax.swing.plaf.basic.BasicSplitPaneDivider;
import javax.swing.plaf.basic.BasicSplitPaneUI;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

// Tells user drags of a split pane divider apart from layout-driven moves
// (window resize, sidebar toggle). Only user drags should be persisted.
class DividerDragTracker extends MouseAdapter {

    private final JSplitPane split;
    private BasicSplitPaneDivider watched;
    private boolean dragging = false;

    DividerDragTracker(JSplitPane split) {
        this.split = split;
        attach();

        // A look & feel change replaces the divider; re-attach.
        split.addPropertyChangeListener("UI", evt -> attach());
    }

    boolean isDragging() {
        return dragging;
    }

    private void attach() {
        if (!(split.getUI() instanceof BasicSplitPaneUI ui)) {
            return;
        }

        BasicSplitPaneDivider divider = ui.getDivider();
        if (divider == null || divider == watched) {
            return;
        }

        if (watched != null) {
            watched.removeMouseListener(this);
        }
        watched = divider;
        watched.addMouseListener(this);
    }

    @Override
    public void mousePressed(MouseEvent e) {
        dragging = true;
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        dragging = false;
    }
}
