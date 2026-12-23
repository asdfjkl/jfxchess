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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

// Zero-dependency strict RFC 8259 UTF-8 JSON parser, writer, and access helpers.
public final class SimpleJson {

    private static final int CONTROL_CHAR_LIMIT = 0x20;
    private static final int UNICODE_HEX_LEN = 4;
    private static final int HEX_SHIFT = 4;
    private static final int HEX_ALPHA_OFFSET = 10;
    private static final int MAX_NESTING_DEPTH = 256;
    private static final String DEFAULT_DOUBLE_STR = "0.0";
    private static final String TEMP_PREFIX = ".jfxchess-json-";
    private static final String TEMP_SUFFIX = ".tmp";
    private static final String LITERAL_TRUE = "true";
    private static final String LITERAL_FALSE = "false";
    private static final String LITERAL_NULL = "null";
    private static final String UNICODE_ESCAPE_FMT = "\\u%04x";

    private SimpleJson() {
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseObject(String json) throws IOException {
        Object root = parseValue(json);
        if (root instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        throw new IOException("Expected JSON object at root");
    }

    public static Object parseValue(String json) throws IOException {
        Objects.requireNonNull(json, "json");
        return new Parser(json).parseRoot();
    }

    // Escape raw string content per RFC 8259 (without surrounding quotes).
    public static String escape(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(raw.length());
        appendEscaped(sb, raw);
        return sb.toString();
    }

    // Append raw string as an RFC 8259 quoted JSON string literal.
    public static void appendQuoted(StringBuilder sb, String raw) {
        Objects.requireNonNull(sb, "sb");
        sb.append('"');
        if (raw != null && !raw.isEmpty()) {
            appendEscaped(sb, raw);
        }
        sb.append('"');
    }

    // Format a finite JSON number in Locale.ROOT; non-finite values fall back to "0.0".
    public static String formatDouble(double val) {
        if (!Double.isFinite(val)) {
            return DEFAULT_DOUBLE_STR;
        }
        if (val == 0.0) {
            return DEFAULT_DOUBLE_STR;
        }
        return Double.toString(val);
    }

    // Atomically write UTF-8 text via a sibling temp file with non-atomic fallback.
    public static void writeAtomic(Path target, String utf8) throws IOException {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(utf8, "utf8");

        Path normalized = target.toAbsolutePath().normalize();
        Path parent = normalized.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        Path tmp = Files.createTempFile(parent, TEMP_PREFIX, TEMP_SUFFIX);
        boolean moved = false;
        try {
            Files.writeString(tmp, utf8, StandardCharsets.UTF_8);
            try {
                Files.move(tmp, normalized,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tmp, normalized, StandardCopyOption.REPLACE_EXISTING);
            }
            moved = true;
        } finally {
            if (!moved) {
                Files.deleteIfExists(tmp);
            }
        }
    }

    public static String optString(Map<String, Object> map, String key, String fallback) {
        if (map == null) {
            return fallback;
        }
        Object val = map.get(key);
        if (val instanceof String s) {
            return s;
        }
        return fallback;
    }

    public static int optInt(Map<String, Object> map, String key, int fallback) {
        if (map == null) {
            return fallback;
        }
        Object val = map.get(key);
        if (val instanceof Number n && Double.isFinite(n.doubleValue())) {
            return n.intValue();
        }
        return fallback;
    }

    public static double optDouble(Map<String, Object> map, String key, double fallback) {
        if (map == null) {
            return fallback;
        }
        Object val = map.get(key);
        if (val instanceof Number n) {
            double d = n.doubleValue();
            if (Double.isFinite(d)) {
                return d;
            }
        }
        return fallback;
    }

    public static boolean optBool(Map<String, Object> map, String key, boolean fallback) {
        if (map == null) {
            return fallback;
        }
        Object val = map.get(key);
        if (val instanceof Boolean b) {
            return b;
        }
        return fallback;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> optObject(Map<String, Object> map, String key) {
        if (map == null) {
            return Map.of();
        }
        Object val = map.get(key);
        if (val instanceof Map<?, ?> nested) {
            return (Map<String, Object>) nested;
        }
        return Map.of();
    }

    @SuppressWarnings("unchecked")
    public static List<Object> optList(Map<String, Object> map, String key) {
        if (map == null) {
            return List.of();
        }
        Object val = map.get(key);
        if (val instanceof List<?> list) {
            return (List<Object>) list;
        }
        return List.of();
    }

    private static void appendEscaped(StringBuilder sb, String raw) {
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < CONTROL_CHAR_LIMIT) {
                        sb.append(String.format(Locale.ROOT, UNICODE_ESCAPE_FMT, (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
    }

    // Strict RFC 8259 recursive-descent JSON parser.
    private static final class Parser {

        private final String src;
        private final int len;
        private int pos;
        private int depth;

        private Parser(String src) {
            this.src = src;
            this.len = src.length();
        }

        private Object parseRoot() throws IOException {
            skipWs();
            Object val = parseValue();
            skipWs();
            if (pos < len) {
                throw new IOException("Unexpected trailing JSON content at offset " + pos);
            }
            return val;
        }

        private Object parseValue() throws IOException {
            skipWs();
            if (pos >= len) {
                throw new IOException("Unexpected end of JSON input");
            }
            char c = src.charAt(pos);
            if (c == '{') {
                return parseObject();
            }
            if (c == '[') {
                return parseArray();
            }
            if (c == '"') {
                return parseString();
            }
            if (c == 't') {
                expectLiteral(LITERAL_TRUE);
                return Boolean.TRUE;
            }
            if (c == 'f') {
                expectLiteral(LITERAL_FALSE);
                return Boolean.FALSE;
            }
            if (c == 'n') {
                expectLiteral(LITERAL_NULL);
                return null;
            }
            if (c == '-' || isDigit(c)) {
                return parseNumber();
            }
            throw new IOException("Unexpected JSON token '" + c + "' at offset " + pos);
        }

        private Map<String, Object> parseObject() throws IOException {
            if (depth >= MAX_NESTING_DEPTH) {
                throw new IOException("JSON nesting exceeds maximum depth " + MAX_NESTING_DEPTH);
            }
            depth++;
            try {
                pos++; // '{'
                Map<String, Object> map = new LinkedHashMap<>();
                skipWs();
                if (pos < len && src.charAt(pos) == '}') {
                    pos++;
                    return map;
                }
                while (true) {
                    skipWs();
                    if (pos >= len || src.charAt(pos) != '"') {
                        throw new IOException("Expected string key at offset " + pos);
                    }
                    String key = parseString();
                    skipWs();
                    if (pos >= len || src.charAt(pos) != ':') {
                        throw new IOException("Expected ':' at offset " + pos);
                    }
                    pos++;
                    Object val = parseValue();
                    map.put(key, val);
                    skipWs();
                    if (pos >= len) {
                        throw new IOException("Unterminated JSON object");
                    }
                    char sep = src.charAt(pos++);
                    if (sep == '}') {
                        return map;
                    }
                    if (sep != ',') {
                        throw new IOException("Expected ',' or '}' at offset " + (pos - 1));
                    }
                }
            } finally {
                depth--;
            }
        }

        private List<Object> parseArray() throws IOException {
            if (depth >= MAX_NESTING_DEPTH) {
                throw new IOException("JSON nesting exceeds maximum depth " + MAX_NESTING_DEPTH);
            }
            depth++;
            try {
                pos++; // '['
                ArrayList<Object> list = new ArrayList<>();
                skipWs();
                if (pos < len && src.charAt(pos) == ']') {
                    pos++;
                    return list;
                }
                while (true) {
                    list.add(parseValue());
                    skipWs();
                    if (pos >= len) {
                        throw new IOException("Unterminated JSON array");
                    }
                    char sep = src.charAt(pos++);
                    if (sep == ']') {
                        return list;
                    }
                    if (sep != ',') {
                        throw new IOException("Expected ',' or ']' at offset " + (pos - 1));
                    }
                }
            } finally {
                depth--;
            }
        }

        private String parseString() throws IOException {
            pos++; // opening '"'
            StringBuilder sb = new StringBuilder();
            while (pos < len) {
                char c = src.charAt(pos++);
                if (c == '"') {
                    return sb.toString();
                }
                if (c < CONTROL_CHAR_LIMIT) {
                    throw new IOException("Unescaped control character in JSON string at offset " + (pos - 1));
                }
                if (c != '\\') {
                    sb.append(c);
                    continue;
                }
                if (pos >= len) {
                    throw new IOException("Unterminated escape sequence");
                }
                char esc = src.charAt(pos++);
                switch (esc) {
                    case '"' -> sb.append('"');
                    case '\\' -> sb.append('\\');
                    case '/' -> sb.append('/');
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case 'u' -> sb.append(parseUnicodeEscape());
                    default -> throw new IOException("Invalid JSON escape \\" + esc);
                }
            }
            throw new IOException("Unterminated JSON string");
        }

        // Strict 4-hex-digit RFC 8259 unicode escape (rejects signs and non-hex chars).
        private char parseUnicodeEscape() throws IOException {
            if (pos + UNICODE_HEX_LEN > len) {
                throw new IOException("Incomplete unicode escape at offset " + pos);
            }
            int codeUnit = 0;
            for (int i = 0; i < UNICODE_HEX_LEN; i++) {
                int digit = hexValue(src.charAt(pos + i));
                if (digit < 0) {
                    throw new IOException("Invalid unicode escape at offset " + pos);
                }
                codeUnit = (codeUnit << HEX_SHIFT) | digit;
            }
            pos += UNICODE_HEX_LEN;
            return (char) codeUnit;
        }

        private Number parseNumber() throws IOException {
            int start = pos;
            boolean isFloat = false;
            if (src.charAt(pos) == '-') {
                pos++;
            }
            if (pos >= len || !isDigit(src.charAt(pos))) {
                throw new IOException("Invalid JSON number at offset " + start);
            }
            if (src.charAt(pos) == '0') {
                pos++;
                if (pos < len && isDigit(src.charAt(pos))) {
                    throw new IOException("Leading zero in JSON number at offset " + start);
                }
            } else {
                while (pos < len && isDigit(src.charAt(pos))) {
                    pos++;
                }
            }
            if (pos < len && src.charAt(pos) == '.') {
                isFloat = true;
                pos++;
                int fracStart = pos;
                while (pos < len && isDigit(src.charAt(pos))) {
                    pos++;
                }
                if (pos == fracStart) {
                    throw new IOException("Missing fraction digits in JSON number at offset " + start);
                }
            }
            if (pos < len && (src.charAt(pos) == 'e' || src.charAt(pos) == 'E')) {
                isFloat = true;
                pos++;
                if (pos < len && (src.charAt(pos) == '+' || src.charAt(pos) == '-')) {
                    pos++;
                }
                int expStart = pos;
                while (pos < len && isDigit(src.charAt(pos))) {
                    pos++;
                }
                if (pos == expStart) {
                    throw new IOException("Missing exponent digits in JSON number at offset " + start);
                }
            }
            String token = src.substring(start, pos);
            try {
                if (isFloat) {
                    double d = Double.parseDouble(token);
                    if (!Double.isFinite(d)) {
                        throw new IOException("Non-finite JSON number '" + token + "' at offset " + start);
                    }
                    return d;
                }
                return Long.parseLong(token);
            } catch (NumberFormatException ex) {
                throw new IOException("Invalid JSON number '" + token + "' at offset " + start, ex);
            }
        }

        private void expectLiteral(String expected) throws IOException {
            if (!src.startsWith(expected, pos)) {
                throw new IOException("Expected '" + expected + "' at offset " + pos);
            }
            pos += expected.length();
        }

        private void skipWs() {
            while (pos < len) {
                char c = src.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\r' || c == '\n') {
                    pos++;
                } else {
                    break;
                }
            }
        }

        private static boolean isDigit(char c) {
            return c >= '0' && c <= '9';
        }

        private static int hexValue(char c) {
            if (c >= '0' && c <= '9') {
                return c - '0';
            }
            if (c >= 'a' && c <= 'f') {
                return HEX_ALPHA_OFFSET + (c - 'a');
            }
            if (c >= 'A' && c <= 'F') {
                return HEX_ALPHA_OFFSET + (c - 'A');
            }
            return -1;
        }
    }
}
