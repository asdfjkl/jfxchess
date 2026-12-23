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

import static java.lang.Integer.min;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.asdfjkl.jfxchess.lib.CONSTANTS;

public class Engine implements Comparator<Engine>{

    private static final char DELIMITER_CHAR = '|';
    private static final char ESCAPE_CHAR = '\\';
    private static final String BOOL_TRUE = "true";
    private static final String BOOL_FALSE = "false";

    private UUID engineId = UUID.randomUUID();
    private String name = "";
    private String path = "";

    private boolean isInternal = false;

    public ArrayList<EngineOption> options = new ArrayList<>();

    public String getName() {
        return name;
    }

    public void setName(String name) { this.name = name; }

    public String getPath() { return path; }
    public void setPath(String path) { this.path = path; }

    public void setInternal(boolean internal) { this.isInternal = internal; }
    public boolean isInternal() { return isInternal; }

    public void addEngineOption(EngineOption option) {
        // Special case for MultiPV.
        // Manipulates spinMax value if it's higher than MAX_PV.
        if (option.name.equals("MultiPV")) {
            option.spinMax = min(option.spinMax, Model_JFXChess.MAX_PV);
        }
        options.add(option);
    }

    // Escape backslashes and delimiters so arbitrary names/paths round-trip cleanly.
    private static String escapeToken(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }

        StringBuilder escaped = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == ESCAPE_CHAR || c == DELIMITER_CHAR) {
                escaped.append(ESCAPE_CHAR);
            }
            escaped.append(c);
        }

        return escaped.toString();
    }

    // Split on unescaped '|' while preserving trailing empty tokens.
    // Unknown '\x' pairs stay intact so legacy unescaped Windows paths still load.
    private static List<String> splitTokens(String s) {
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();

        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == ESCAPE_CHAR && i + 1 < s.length()) {
                char next = s.charAt(i + 1);
                if (next == ESCAPE_CHAR || next == DELIMITER_CHAR) {
                    current.append(next);
                    i++;
                    continue;
                }
            }

            if (c == DELIMITER_CHAR) {
                tokens.add(current.toString());
                current.setLength(0);
                continue;
            }

            current.append(c);
        }

        tokens.add(current.toString());
        return tokens;
    }

    public String writeToString() {
        StringBuilder sb = new StringBuilder();
        sb.append(escapeToken(name));
        sb.append(DELIMITER_CHAR);
        sb.append(escapeToken(path));

        for (EngineOption enOpt : options) {
            sb.append(DELIMITER_CHAR);
            sb.append(escapeToken(enOpt.toUciOptionString()));

            if (enOpt.type == EngineOption.EN_OPT_TYPE_CHECK
                    || enOpt.type == EngineOption.EN_OPT_TYPE_BUTTON) {
                sb.append(DELIMITER_CHAR);
                if (enOpt.checkStatusValue) {
                    sb.append(BOOL_TRUE);
                } else {
                    sb.append(BOOL_FALSE);
                }
            } else if (enOpt.type == EngineOption.EN_OPT_TYPE_SPIN) {
                sb.append(DELIMITER_CHAR);
                sb.append(enOpt.spinValue);
            } else if (enOpt.type == EngineOption.EN_OPT_TYPE_STRING) {
                sb.append(DELIMITER_CHAR);
                sb.append(escapeToken(enOpt.stringValue));
            } else if (enOpt.type == EngineOption.EN_OPT_TYPE_COMBO) {
                sb.append(DELIMITER_CHAR);
                sb.append(escapeToken(enOpt.comboValue));
            }
        }

        return sb.toString();
    }

    public void restoreFromString(String s) {

        options.clear();
        if (s == null) {
            return;
        }

        List<String> values = splitTokens(s);
        if (!values.isEmpty()) {
            name = values.get(0);
        }
        if (values.size() > 1) {
            path = values.get(1);
        }

        for (int i = 2; i + 1 < values.size(); i += 2) {
            EngineOption option = new EngineOption();
            String uciOptionString = values.get(i);
            String optionValue = values.get(i + 1);
            option.parseUciOptionString(uciOptionString);

            if (option.type == EngineOption.EN_OPT_TYPE_CHECK
                    || option.type == EngineOption.EN_OPT_TYPE_BUTTON) {
                option.checkStatusValue = BOOL_TRUE.equals(optionValue);
            } else if (option.type == EngineOption.EN_OPT_TYPE_SPIN) {
                try {
                    option.spinValue = Integer.parseInt(optionValue);
                } catch (NumberFormatException e) {
                    option.spinValue = option.spinDefault;
                }
            } else if (option.type == EngineOption.EN_OPT_TYPE_STRING) {
                option.stringValue = optionValue;
            } else if (option.type == EngineOption.EN_OPT_TYPE_COMBO) {
                option.comboValue = optionValue;
            }

            addEngineOption(option);
        }
    }

    public Engine makeCopy() {

        Engine copy = new Engine();
        copy.engineId = this.engineId;
        copy.name = this.name;
        copy.path = this.path;
        copy.isInternal = this.isInternal;

        for (EngineOption option : options) {
            copy.addEngineOption(option.makeCopy());
        }

        return copy;
    }

    public boolean supportsMultiPV() {
        if (isInternal) {
            return true;
        } else {
            for (EngineOption option : options) {
                if (option.name.equals("MultiPV")) {
                    return true;
                }
            }
            return false;
        }
    }

    public boolean supportsMultiThread() {
        if (isInternal) {
            return true;
        } else {
            for (EngineOption option : options) {
                if (option.name.equals("Threads")) {
                    return true;
                }
            }
            return false;
        }
    }

    public int getMaxMultiPV() {
        for (EngineOption option : options) {
            if (option.name.equals("MultiPV")) {
                return option.spinMax;
            }
        }
        return 1;
    }

    public int getMaxThreads() {
        for (EngineOption option : options) {
            if (option.name.equals("Threads")) {
                return option.spinMax;
            }
        }
        return 1;
    }

    public int getNrThreads() {
        for (EngineOption option : options) {
            if (option.name.equals("Threads")) {
                return option.spinValue;
            }
        }
        return 1;
    }

    public int getMultiPV() {
        for (EngineOption option : options) {
            if (option.name.equals("MultiPV")) {
                return option.spinValue;
            }
        }
        return 1;
    }

    public void setMultiPV(int multiPv) {
        for (EngineOption option : options) {
            if (option.name.equals("MultiPV")) {
                option.spinValue = multiPv;
            }
        }
    }

    // doesn't check if the engine supports threading;
    // call supportsMultiThread before
    public void setThreads(int nrThreads) {
        for (EngineOption option : options) {
            if (option.name.equals("Threads")) {
                option.spinValue = nrThreads;
            }
        }
    }

    public int getUciElo() {
        for (EngineOption option : options) {
            if (option.name.equals("UCI_Elo")) {
                return option.spinValue;
            }
        }
        return 0;
    }

    public int getMinUciElo() {

        for (EngineOption option : options) {
            if (option.name.equals("UCI_Elo")) {
                return option.spinMin;
            }
        }
        return 0;
    }

    public int getMaxUciElo() {

        for (EngineOption option : options) {
            if (option.name.equals("UCI_Elo")) {
                return option.spinMax;
            }
        }
        return 0;
    }

    public void setUciElo(int elo) {
        for (EngineOption option : options) {
            if (option.name.equals("UCI_Elo")) {
                option.spinValue = elo;
            }
        }
    }

    public boolean supportsUciLimitStrength() {

        boolean supportsLimitStrength = false;
        boolean supportsSetElo = false;
        for (EngineOption option : options) {
            if (option.name.equals("UCI_LimitStrength")) {
                supportsLimitStrength = true;
            }
            if (option.name.equals("UCI_Elo")) {
                supportsSetElo = true;
            }
        }
        return (supportsLimitStrength && supportsSetElo);

    }

    public void setUciLimitStrength(boolean val) {
        for (EngineOption option : options) {
            if (option.name.equals("UCI_LimitStrength")) {
                option.checkStatusValue = val;
            }
        }
    }

    public boolean getUciLimitStrength() {
        for (EngineOption option : options) {
            if (option.name.equals("UCI_LimitStrength")) {
                return option.checkStatusValue;
            }
        }
        return false;
    }

    // Identify engines by logical UUID so makeCopy() instances match catalog entries.
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Engine)) {
            return false;
        }

        Engine that = (Engine) other;
        return Objects.equals(engineId, that.engineId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(engineId);
    }

    @Override
    public String toString() {
        return this.name;
    }

    @Override
    public int compare(Engine o1, Engine o2) {
        if (o1.name.equals(CONSTANTS.INTERNAL_ENGINE_NAME)) {
            return -1;
        }
        if (o2.name.equals(CONSTANTS.INTERNAL_ENGINE_NAME)) {
            return 1;
        }
        return o1.name.compareTo(o2.name);
    }
}