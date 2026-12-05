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

public class ScreenGeometry {

    public int width = 1000;
    public int height = 700;
    public int posX = -1;
    public int posY = - 1;

    public boolean isMaximized = false;
    public static final double DEFAULT_DIVIDER_HORIZONTAL_RATIO = 0.6;
    public static final double DEFAULT_DIVIDER_VERTICAL_RATIO = 0.75;
    public static final double MIN_DIVIDER_RATIO = 0.15;
    public static final double MAX_DIVIDER_RATIO = 0.9;

    // Divider positions as fraction of the split's available size.
    public double dividerHorizontalRatio = DEFAULT_DIVIDER_HORIZONTAL_RATIO;
    public double dividerVerticalRatio = DEFAULT_DIVIDER_VERTICAL_RATIO;
    public int dbSidebarWidth = 420;

}
