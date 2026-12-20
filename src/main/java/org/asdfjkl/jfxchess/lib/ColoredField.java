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

public class ColoredField {

    public int x = 0;
    public int y = 0;
    public BoardMarkupColor color = BoardMarkupColor.GREEN;

    public ColoredField() {
    }

    public ColoredField(int x, int y, BoardMarkupColor color) {
        this.x = x;
        this.y = y;
        this.color = (color != null) ? color : BoardMarkupColor.GREEN;
    }

    public boolean sameSquare(ColoredField other) {
        return other != null && other.x == x && other.y == y;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof ColoredField other)) {
            return false;
        }
        return other.x == x && other.y == y && other.color == color;
    }

    @Override
    public int hashCode() {
        return Objects.hash(x, y, color);
    }

}
