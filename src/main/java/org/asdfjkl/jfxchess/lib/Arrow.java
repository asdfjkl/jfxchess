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

package org.asdfjkl.jfxchess.lib;

import java.util.Objects;

public class Arrow {

    public int xFrom = 0;
    public int yFrom = 0;
    public int xTo = 0;
    public int yTo = 0;
    public BoardMarkupColor color = BoardMarkupColor.GREEN;

    public Arrow() {
    }

    public Arrow(int xFrom, int yFrom, int xTo, int yTo, BoardMarkupColor color) {
        this.xFrom = xFrom;
        this.yFrom = yFrom;
        this.xTo = xTo;
        this.yTo = yTo;
        this.color = (color != null) ? color : BoardMarkupColor.GREEN;
    }

    public boolean sameEndpoints(Arrow other) {
        return other != null
                && other.xFrom == xFrom && other.yFrom == yFrom
                && other.xTo == xTo && other.yTo == yTo;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Arrow other)) {
            return false;
        }
        return sameEndpoints(other) && other.color == color;
    }

    @Override
    public int hashCode() {
        return Objects.hash(xFrom, yFrom, xTo, yTo, color);
    }
}
