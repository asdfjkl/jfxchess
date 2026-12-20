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

import java.util.Locale;

/**
 * Color palette shared by colored squares and arrows across PGN and SCID5.
 */
public enum BoardMarkupColor {

    GREEN('G'),
    RED('R'),
    YELLOW('Y'),
    BLUE('B');


    private static final int HEX_COLOR_LEN = 7;
    private static final int YELLOW_RED_MIN = 160;
    private static final int YELLOW_GREEN_MIN = 140;
    private static final int YELLOW_BLUE_MAX = 120;

    private final char pgnCode;

    BoardMarkupColor(char pgnCode) {
        this.pgnCode = pgnCode;
    }

    public char toPgnCode() {
        return pgnCode;
    }

    public static BoardMarkupColor fromPgnCode(char code, BoardMarkupColor fallback) {
        char upper = Character.toUpperCase(code);
        return switch (upper) {
            case 'G' -> GREEN;
            case 'R' -> RED;
            case 'Y', 'O' -> YELLOW;
            case 'B', 'C' -> BLUE;
            default -> fallback;
        };
    }

    public static BoardMarkupColor fromScidColor(String raw, BoardMarkupColor fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }

        String name = raw.trim().toLowerCase(Locale.ROOT);
        if (name.startsWith("#") && name.length() == HEX_COLOR_LEN) {
            return fromHexRgb(name, fallback);
        }
        if (name.contains("green")) {
            return GREEN;
        }
        if (name.contains("red") || name.contains("crimson") || name.contains("maroon")) {
            return RED;
        }
        if (name.contains("yellow") || name.contains("orange") || name.contains("gold")) {
            return YELLOW;
        }
        if (name.contains("blue") || name.contains("cyan") || name.contains("navy")) {
            return BLUE;
        }
        return fallback;
    }

    private static BoardMarkupColor fromHexRgb(String hex, BoardMarkupColor fallback) {
        try {
            int r = Integer.parseInt(hex.substring(1, 3), 16);
            int g = Integer.parseInt(hex.substring(3, 5), 16);
            int b = Integer.parseInt(hex.substring(5, 7), 16);

            if (r >= YELLOW_RED_MIN && g >= YELLOW_GREEN_MIN && b < YELLOW_BLUE_MAX) {
                return YELLOW;
            }
            if (b >= r && b >= g) {
                return BLUE;
            }
            if (g >= r && g >= b) {
                return GREEN;
            }
            return RED;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
