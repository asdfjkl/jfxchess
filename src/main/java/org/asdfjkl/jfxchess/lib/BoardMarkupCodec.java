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

import java.util.List;

/**
 * Stateless parser and formatter for board markup commands embedded in comments:
 * PGN [%csl ...], [%cal ...], and legacy SCID [%draw ...], [%arrow ...].
 */
public final class BoardMarkupCodec {

    public enum CommentDialect {
        PGN,
        SCID
    }

    private static final String TAG_CSL = "%csl";
    private static final String TAG_CAL = "%cal";
    private static final String TAG_DRAW = "%draw";
    private static final String TAG_ARROW = "%arrow";

    private static final String DRAW_FULL = "full";
    private static final String DRAW_CIRCLE = "circle";
    private static final String DRAW_DISK = "disk";
    private static final String DRAW_ARROW = "arrow";

    private static final int BOARD_SIZE = 8;

    private BoardMarkupCodec() {
    }

    /**
     * Extracts markup commands into node shapes and appends remaining prose text
     * to node.comment so consecutive comments on one node do not overwrite each other.
     */
    public static void applyComment(GameNode node, String raw, CommentDialect dialect) {
        if (node == null || raw == null || raw.isEmpty()) {
            return;
        }

        StringBuilder residual = new StringBuilder(raw.length());
        int len = raw.length();
        int i = 0;

        while (i < len) {
            if (raw.charAt(i) != '[') {
                residual.append(raw.charAt(i));
                i++;
                continue;
            }

            int close = raw.indexOf(']', i + 1);
            if (close < 0) {
                residual.append(raw, i, len);
                break;
            }

            String inner = raw.substring(i + 1, close).trim();
            if (tryParseCommand(node, inner, dialect)) {
                i = close + 1;
                if (residual.length() > 0 && Character.isWhitespace(residual.charAt(residual.length() - 1))) {
                    while (i < len && Character.isWhitespace(raw.charAt(i))) {
                        i++;
                    }
                }
                continue;
            }

            residual.append(raw, i, close + 1);
            i = close + 1;
        }

        String cleaned = residual.toString().trim();
        if (cleaned.isEmpty()) {
            return;
        }

        String existing = node.getComment();
        if (existing == null || existing.isEmpty()) {
            node.setComment(cleaned);
        } else {
            node.setComment(existing + " " + cleaned);
        }
    }

    /**
     * Formats node markups and prose in commands-first order:
     * "[%csl ...] [%cal ...] <comment>".
     */
    public static String formatComment(GameNode node) {
        if (node == null) {
            return "";
        }

        String markups = formatMarkups(node.getColoredFields(), node.getArrows());
        String rawComment = node.getComment();
        String text = (rawComment != null) ? rawComment.trim() : "";

        if (markups.isEmpty()) {
            return text;
        }
        if (text.isEmpty()) {
            return markups;
        }
        return markups + " " + text;
    }

    /**
     * Formats colored fields and arrows into canonical [%csl ...] and [%cal ...] tags.
     */
    public static String formatMarkups(List<ColoredField> fields, List<Arrow> arrows) {
        StringBuilder out = new StringBuilder();

        if (fields != null && !fields.isEmpty()) {
            StringBuilder csl = new StringBuilder();
            for (ColoredField cf : fields) {
                if (cf == null || !isValidCoord(cf.x, cf.y)) {
                    continue;
                }
                if (csl.length() > 0) {
                    csl.append(',');
                }
                BoardMarkupColor color = (cf.color != null) ? cf.color : BoardMarkupColor.GREEN;
                csl.append(color.toPgnCode());
                appendSquare(csl, cf.x, cf.y);
            }
            if (csl.length() > 0) {
                out.append('[').append(TAG_CSL).append(' ').append(csl).append(']');
            }
        }

        if (arrows != null && !arrows.isEmpty()) {
            StringBuilder cal = new StringBuilder();
            for (Arrow a : arrows) {
                if (a == null || !isValidCoord(a.xFrom, a.yFrom) || !isValidCoord(a.xTo, a.yTo)) {
                    continue;
                }
                if (a.xFrom == a.xTo && a.yFrom == a.yTo) {
                    continue;
                }
                if (cal.length() > 0) {
                    cal.append(',');
                }
                BoardMarkupColor color = (a.color != null) ? a.color : BoardMarkupColor.GREEN;
                cal.append(color.toPgnCode());
                appendSquare(cal, a.xFrom, a.yFrom);
                appendSquare(cal, a.xTo, a.yTo);
            }
            if (cal.length() > 0) {
                if (out.length() > 0) {
                    out.append(' ');
                }
                out.append('[').append(TAG_CAL).append(' ').append(cal).append(']');
            }
        }

        return out.toString();
    }

    private static boolean tryParseCommand(GameNode node, String inner, CommentDialect dialect) {
        if (inner.isEmpty() || inner.charAt(0) != '%') {
            return false;
        }

        int splitIdx = findFirstWhitespace(inner);
        String tag = (splitIdx < 0) ? inner : inner.substring(0, splitIdx);
        String payload = (splitIdx < 0) ? "" : inner.substring(splitIdx + 1).trim();

        if (TAG_CSL.equalsIgnoreCase(tag)) {
            parseCslPayload(node, payload);
            return true;
        }
        if (TAG_CAL.equalsIgnoreCase(tag)) {
            parseCalPayload(node, payload);
            return true;
        }
        if (dialect == CommentDialect.SCID && TAG_DRAW.equalsIgnoreCase(tag)) {
            return parseScidDraw(node, payload);
        }
        if (dialect == CommentDialect.SCID && TAG_ARROW.equalsIgnoreCase(tag)) {
            return parseScidArrow(node, payload);
        }
        return false;
    }

    private static void parseCslPayload(GameNode node, String payload) {
        if (payload.isEmpty()) {
            return;
        }

        String[] items = payload.split(",");
        for (String rawItem : items) {
            String item = rawItem.trim();
            BoardMarkupColor color;
            int sqOffset;

            if (item.length() == 3) {
                color = BoardMarkupColor.fromPgnCode(item.charAt(0), BoardMarkupColor.GREEN);
                sqOffset = 1;
            } else if (item.length() == 2) {
                color = BoardMarkupColor.GREEN;
                sqOffset = 0;
            } else {
                continue;
            }

            int sq = parseSquare(item, sqOffset);
            if (sq < 0) {
                continue;
            }
            node.putColoredField(new ColoredField(sq & 7, sq >> 3, color));
        }
    }

    private static void parseCalPayload(GameNode node, String payload) {
        if (payload.isEmpty()) {
            return;
        }

        String[] items = payload.split(",");
        for (String rawItem : items) {
            String item = rawItem.trim();
            BoardMarkupColor color;
            int sqOffset;

            if (item.length() == 5) {
                color = BoardMarkupColor.fromPgnCode(item.charAt(0), BoardMarkupColor.GREEN);
                sqOffset = 1;
            } else if (item.length() == 4) {
                color = BoardMarkupColor.GREEN;
                sqOffset = 0;
            } else {
                continue;
            }

            int from = parseSquare(item, sqOffset);
            int to = parseSquare(item, sqOffset + 2);
            if (from < 0 || to < 0) {
                continue;
            }

            int fx = from & 7;
            int fy = from >> 3;
            int tx = to & 7;
            int ty = to >> 3;

            if (fx == tx && fy == ty) {
                node.putColoredField(new ColoredField(fx, fy, color));
            } else {
                node.putArrow(new Arrow(fx, fy, tx, ty, color));
            }
        }
    }

    private static boolean parseScidDraw(GameNode node, String payload) {
        if (payload.isEmpty()) {
            return false;
        }

        String[] parts = payload.split(",");
        if (parts.length < 2) {
            return false;
        }

        String shape = parts[0].trim();
        if (DRAW_FULL.equalsIgnoreCase(shape)
                || DRAW_CIRCLE.equalsIgnoreCase(shape)
                || DRAW_DISK.equalsIgnoreCase(shape)) {
            int sq = parseSquareToken(parts[1]);
            if (sq < 0) {
                return false;
            }
            BoardMarkupColor color = (parts.length >= 3)
                    ? BoardMarkupColor.fromScidColor(parts[2], BoardMarkupColor.RED)
                    : BoardMarkupColor.RED;
            node.putColoredField(new ColoredField(sq & 7, sq >> 3, color));
            return true;
        }

        if (DRAW_ARROW.equalsIgnoreCase(shape) && parts.length >= 3) {
            int from = parseSquareToken(parts[1]);
            int to = parseSquareToken(parts[2]);
            if (from < 0 || to < 0) {
                return false;
            }
            BoardMarkupColor color = (parts.length >= 4)
                    ? BoardMarkupColor.fromScidColor(parts[3], BoardMarkupColor.RED)
                    : BoardMarkupColor.RED;
            putScidArrowOrSquare(node, from, to, color);
            return true;
        }

        return false;
    }

    private static boolean parseScidArrow(GameNode node, String payload) {
        if (payload.isEmpty()) {
            return false;
        }

        String[] parts = payload.split("\\s+");
        if (parts.length < 2) {
            return false;
        }

        int from = parseSquareToken(parts[0]);
        int to = parseSquareToken(parts[1]);
        if (from < 0 || to < 0) {
            return false;
        }

        BoardMarkupColor color = (parts.length >= 3)
                ? BoardMarkupColor.fromScidColor(parts[2], BoardMarkupColor.RED)
                : BoardMarkupColor.RED;
        putScidArrowOrSquare(node, from, to, color);
        return true;
    }

    private static void putScidArrowOrSquare(GameNode node, int from, int to, BoardMarkupColor color) {
        int fx = from & 7;
        int fy = from >> 3;
        int tx = to & 7;
        int ty = to >> 3;

        if (fx == tx && fy == ty) {
            node.putColoredField(new ColoredField(fx, fy, color));
        } else {
            node.putArrow(new Arrow(fx, fy, tx, ty, color));
        }
    }

    private static int findFirstWhitespace(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isWhitespace(s.charAt(i))) {
                return i;
            }
        }
        return -1;
    }

    private static int parseSquareToken(String token) {
        if (token == null) {
            return -1;
        }
        String trimmed = token.trim();
        if (trimmed.length() != 2) {
            return -1;
        }
        return parseSquare(trimmed, 0);
    }

    private static int parseSquare(String s, int offset) {
        char fileCh = Character.toLowerCase(s.charAt(offset));
        char rankCh = s.charAt(offset + 1);
        int file = fileCh - 'a';
        int rank = rankCh - '1';
        if (!isValidCoord(file, rank)) {
            return -1;
        }
        return (rank << 3) | file;
    }

    private static boolean isValidCoord(int x, int y) {
        return x >= 0 && x < BOARD_SIZE && y >= 0 && y < BOARD_SIZE;
    }

    private static void appendSquare(StringBuilder sb, int x, int y) {
        sb.append((char) ('a' + x));
        sb.append((char) ('1' + y));
    }
}
