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

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class EngineOption {

    public static final int EN_OPT_TYPE_SPIN = 0;
    public static final int EN_OPT_TYPE_CHECK = 1;
    public static final int EN_OPT_TYPE_COMBO = 2;
    public static final int EN_OPT_TYPE_STRING = 3;
    public static final int EN_OPT_TYPE_BUTTON = 4;

    private static final String PREFIX_OPTION_NAME = "option name ";
    private static final String TYPE_MARKER = " type ";
    private static final String TYPE_SPIN = "spin";
    private static final String TYPE_CHECK = "check";
    private static final String TYPE_BUTTON = "button";
    private static final String TYPE_STRING = "string";
    private static final String TYPE_COMBO = "combo";
    private static final String KW_DEFAULT = "default";
    private static final String KW_MIN = "min";
    private static final String KW_MAX = "max";
    private static final String KW_VAR = "var";
    private static final String BOOL_TRUE = "true";
    private static final Set<String> VALID_TYPES = Set.of(
            TYPE_SPIN, TYPE_CHECK, TYPE_BUTTON, TYPE_STRING, TYPE_COMBO);
    private static final Set<String> SPIN_KEYWORDS = Set.of(KW_DEFAULT, KW_MIN, KW_MAX);
    private static final Set<String> COMBO_KEYWORDS = Set.of(KW_DEFAULT, KW_VAR);

    public int type = -1;
    public String name = "";

    public boolean checkStatusValue = false;
    public boolean checkStatusDefault = false;

    public int spinValue;
    public int spinMin;
    public int spinMax;
    public int spinDefault;

    public String comboDefault = "";
    public String comboValue = "";
    public final ArrayList<String> comboValues = new ArrayList<>();

    public String stringValue = "";
    public String stringDefault = "";

    public EngineOption makeCopy() {

        EngineOption copy = new EngineOption();
        copy.type = this.type;
        copy.name = this.name;
        copy.checkStatusValue = this.checkStatusValue;
        copy.checkStatusDefault = this.checkStatusDefault;

        copy.spinValue = this.spinValue;
        copy.spinMin = this.spinMin;
        copy.spinMax = this.spinMax;
        copy.spinDefault = this.spinDefault;

        copy.comboDefault = this.comboDefault;
        copy.comboValue = this.comboValue;
        for(String comboVal : comboValues) {
            copy.comboValues.add(comboVal);
        }
        copy.stringValue = this.stringValue;
        copy.stringDefault = this.stringDefault;

        return copy;
    }

    public void resetToDefault() {

        checkStatusValue = checkStatusDefault;
        spinValue = spinDefault;
        comboValue = comboDefault;
        stringValue = stringDefault;
    }

    public boolean isNotDefault() {
        if(type == EN_OPT_TYPE_CHECK || type == EN_OPT_TYPE_BUTTON) {
            return (checkStatusDefault != checkStatusValue);
        }

        if(type == EN_OPT_TYPE_SPIN) {
            return (spinValue != spinDefault);
        }

        if(type == EN_OPT_TYPE_COMBO) {
            return (!comboValue.equals(comboDefault));
        }

        if(type == EN_OPT_TYPE_STRING) {
            return (!stringDefault.equals(stringValue));
        }

        return true;
    }

    public String toUciCommand() {
        switch (type) {
            case EN_OPT_TYPE_CHECK:
                if (checkStatusValue) {
                    return "setoption name " + name + " value true";
                } else {
                    return "setoption name " + name + " value false";
                }
            case EN_OPT_TYPE_BUTTON:
                return "setoption name " + name;
            case EN_OPT_TYPE_COMBO:
                return "setoption name " + name + " value " + comboValue;
            case EN_OPT_TYPE_SPIN:
                return "setoption name " + name + " value " + spinValue;
            case EN_OPT_TYPE_STRING:
                return "setoption name " + name + " value " + stringValue;
            default:
                return "";
        }
    }

    // Find " type <uciType>" after "option name " so substrings like "backend_type" are ignored.
    private static int findTypeMarker(String optionString) {
        int searchFrom = PREFIX_OPTION_NAME.length();
        while (true) {
            int markerIdx = optionString.indexOf(TYPE_MARKER, searchFrom);
            if (markerIdx < 0) {
                return -1;
            }
            int typeStart = skipSpaces(optionString, markerIdx + TYPE_MARKER.length());
            int typeEnd = findSpace(optionString, typeStart);
            String candidate = optionString.substring(typeStart, typeEnd);
            if (VALID_TYPES.contains(candidate)) {
                return markerIdx;
            }
            searchFrom = markerIdx + 1;
        }
    }

    private static int skipSpaces(String text, int index) {
        int i = index;
        while (i < text.length() && Character.isWhitespace(text.charAt(i))) {
            i++;
        }
        return i;
    }

    private static int findSpace(String text, int index) {
        int i = index;
        while (i < text.length() && !Character.isWhitespace(text.charAt(i))) {
            i++;
        }
        return i;
    }

    // Slice values between UCI keywords so multi-word combo values survive intact.
    private static List<String[]> sliceKeywords(String tail, Set<String> keywords) {
        List<String[]> pairs = new ArrayList<>();
        String activeKey = null;
        int valueStart = 0;
        int pos = 0;

        while (pos < tail.length()) {
            int tokenStart = skipSpaces(tail, pos);
            if (tokenStart >= tail.length()) {
                break;
            }
            int tokenEnd = findSpace(tail, tokenStart);
            String token = tail.substring(tokenStart, tokenEnd);
            if (keywords.contains(token)) {
                if (activeKey != null) {
                    pairs.add(new String[] { activeKey, tail.substring(valueStart, tokenStart).trim() });
                }
                activeKey = token;
                valueStart = tokenEnd;
            }
            pos = tokenEnd;
        }

        if (activeKey != null) {
            pairs.add(new String[] { activeKey, tail.substring(valueStart).trim() });
        }
        return pairs;
    }

    // String options have only a trailing "default <value>" clause; preserve spaces in paths.
    private static String extractStringDefault(String tail) {
        if (!tail.startsWith(KW_DEFAULT)) {
            return "";
        }
        if (tail.length() == KW_DEFAULT.length()) {
            return "";
        }
        if (!Character.isWhitespace(tail.charAt(KW_DEFAULT.length()))) {
            return "";
        }
        return tail.substring(KW_DEFAULT.length()).trim();
    }

    // Parse 64-bit UCI spin bounds and clamp safely into signed 32-bit int range.
    private static int parseClampedInt(String raw, int fallback) {
        if (raw == null || raw.isEmpty()) {
            return fallback;
        }
        String token = raw.trim();
        int spaceIdx = findSpace(token, 0);
        token = token.substring(0, spaceIdx);
        try {
            long parsed = Long.parseLong(token);
            if (parsed < Integer.MIN_VALUE) {
                return Integer.MIN_VALUE;
            }
            if (parsed > Integer.MAX_VALUE) {
                return Integer.MAX_VALUE;
            }
            return (int) parsed;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public boolean parseUciOptionString(String optionString) {
        if (optionString == null) {
            return false;
        }

        String trimmed = optionString.trim();
        if (!trimmed.startsWith(PREFIX_OPTION_NAME)) {
            return false;
        }

        int typeIdx = findTypeMarker(trimmed);
        if (typeIdx < 0) {
            return false;
        }

        name = trimmed.substring(PREFIX_OPTION_NAME.length(), typeIdx).trim();
        if (name.isEmpty()) {
            return false;
        }

        int typeStart = skipSpaces(trimmed, typeIdx + TYPE_MARKER.length());
        int typeEnd = findSpace(trimmed, typeStart);
        String typeToken = trimmed.substring(typeStart, typeEnd);
        String tail = trimmed.substring(typeEnd).trim();

        if (TYPE_SPIN.equals(typeToken)) {
            type = EN_OPT_TYPE_SPIN;
            for (String[] pair : sliceKeywords(tail, SPIN_KEYWORDS)) {
                if (KW_DEFAULT.equals(pair[0])) {
                    spinDefault = parseClampedInt(pair[1], 0);
                    spinValue = spinDefault;
                } else if (KW_MIN.equals(pair[0])) {
                    spinMin = parseClampedInt(pair[1], 0);
                } else if (KW_MAX.equals(pair[0])) {
                    spinMax = parseClampedInt(pair[1], 0);
                }
            }
        } else if (TYPE_CHECK.equals(typeToken)) {
            type = EN_OPT_TYPE_CHECK;
            String defVal = extractStringDefault(tail);
            checkStatusDefault = BOOL_TRUE.equalsIgnoreCase(defVal);
            checkStatusValue = checkStatusDefault;
        } else if (TYPE_BUTTON.equals(typeToken)) {
            type = EN_OPT_TYPE_BUTTON;
            checkStatusDefault = false;
            checkStatusValue = false;
        } else if (TYPE_STRING.equals(typeToken)) {
            type = EN_OPT_TYPE_STRING;
            stringDefault = extractStringDefault(tail);
            stringValue = stringDefault;
        } else if (TYPE_COMBO.equals(typeToken)) {
            type = EN_OPT_TYPE_COMBO;
            comboValues.clear();
            for (String[] pair : sliceKeywords(tail, COMBO_KEYWORDS)) {
                if (KW_DEFAULT.equals(pair[0])) {
                    comboDefault = pair[1];
                } else if (KW_VAR.equals(pair[0]) && !pair[1].isEmpty()) {
                    comboValues.add(pair[1]);
                }
            }
            comboValue = comboDefault;
        } else {
            return false;
        }

        return type >= 0;
    }

    public String toUciOptionString() {
        switch (type) {
            case EN_OPT_TYPE_CHECK:
                return "option name " + name + " type check default " + checkStatusDefault;
            case EN_OPT_TYPE_BUTTON:
                return "option name " + name + " type button ";
            case EN_OPT_TYPE_COMBO:
                String s = "option name " + name + " type combo default " + comboDefault;
                for (String optionVar : comboValues) {
                    s += " var " + optionVar;
                }
                return s;
            case EN_OPT_TYPE_SPIN:
                return "option name " + name + " type spin default " + spinDefault + " min " + spinMin + " max " + spinMax;
            case EN_OPT_TYPE_STRING:
                return "option name " + name + " type string default " + stringDefault;
            default:
                return "";
        }
    }


}