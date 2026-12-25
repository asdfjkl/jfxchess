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

import org.asdfjkl.jfxchess.lib.AppVersion;
import org.asdfjkl.jfxchess.lib.Game;
import org.asdfjkl.jfxchess.lib.PgnByteLexer;
import org.asdfjkl.jfxchess.lib.PgnPrinter;
import org.asdfjkl.jfxchess.lib.PgnReader;
import org.asdfjkl.jfxchess.lib.SimpleJson;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

// Persists application configuration (config.json) and open tabs (sessions.pgn) atomically.
final class AppConfigStore {

    static final String CONFIG_DIR_PROPERTY = "jfxchess.config.dir";
    static final String CONFIG_FILENAME = "config.json";
    static final String SESSIONS_FILENAME = "sessions.pgn";
    static final int SCHEMA_VERSION = 1;

    private static final int INVALID_SCHEMA_VERSION = -1;
    private static final int DEFAULT_FONT_SIZE = 12;
    private static final int DEFAULT_WINDOW_POS = -1;
    private static final int DEFAULT_WINDOW_WIDTH = 1000;
    private static final int DEFAULT_WINDOW_HEIGHT = 700;
    private static final int DEFAULT_DB_SIDEBAR_WIDTH = 420;
    private static final int DEFAULT_ANALYSIS_SECS = 3;
    private static final int MIN_ANALYSIS_SECS = 1;
    private static final int MAX_ANALYSIS_SECS = 999;
    private static final double DEFAULT_ANALYSIS_THRESHOLD = 0.5;
    private static final double MIN_ANALYSIS_THRESHOLD = 0.0;
    private static final double MAX_ANALYSIS_THRESHOLD = 10.0;
    private static final int INTERNAL_ENGINE_INDEX = 0;
    private static final int NO_DB_INDEX = -1;

    private static final String OS_NAME_PROPERTY = "os.name";
    private static final String USER_HOME_PROPERTY = "user.home";
    private static final String ENV_APPDATA = "APPDATA";
    private static final String ENV_XDG_CONFIG_HOME = "XDG_CONFIG_HOME";
    private static final String OS_WIN = "win";
    private static final String OS_MAC = "mac";
    private static final String APP_DIR_WIN_MAC = "JFXChess";
    private static final String APP_DIR_LINUX = "jfxchess";
    private static final String WIN_APPDATA_DIR = "AppData";
    private static final String WIN_ROAMING_DIR = "Roaming";
    private static final String MAC_LIBRARY_DIR = "Library";
    private static final String MAC_APP_SUPPORT_DIR = "Application Support";
    private static final String LINUX_CONFIG_DIR = ".config";

    private static final String KEY_SCHEMA_VERSION = "schemaVersion";
    private static final String KEY_APP_VERSION = "appVersion";
    private static final String KEY_PREFS_VERSION = "prefsVersion";
    private static final String KEY_UI = "ui";
    private static final String KEY_LOOK_AND_FEEL = "lookAndFeel";
    private static final String KEY_LANGUAGE = "language";
    private static final String KEY_BOARD_COLOR = "boardColor";
    private static final String KEY_PIECE_STYLE = "pieceStyle";
    private static final String KEY_FONT_SIZE_MOVES = "fontSizeMoves";
    private static final String KEY_USE_CUSTOM_FONT_MOVES = "useCustomFontMoves";
    private static final String KEY_FONT_SIZE_ENGINE = "fontSizeEngine";
    private static final String KEY_USE_CUSTOM_FONT_ENGINE = "useCustomFontEngine";
    private static final String KEY_WINDOW = "window";
    private static final String KEY_X = "x";
    private static final String KEY_Y = "y";
    private static final String KEY_WIDTH = "width";
    private static final String KEY_HEIGHT = "height";
    private static final String KEY_MAXIMIZED = "maximized";
    private static final String KEY_DIVIDER_HORIZONTAL = "dividerHorizontal";
    private static final String KEY_DIVIDER_VERTICAL = "dividerVertical";
    private static final String KEY_DB_SIDEBAR_WIDTH = "dbSidebarWidth";
    private static final String KEY_PATHS = "paths";
    private static final String KEY_LAST_OPEN_DIR = "lastOpenDir";
    private static final String KEY_LAST_SAVE_DIR = "lastSaveDir";
    private static final String KEY_OPENING_BOOK = "openingBook";
    private static final String KEY_LAST_DATABASE = "lastDatabase";
    private static final String KEY_LAST_DATABASE_MODIFIED = "lastDatabaseModified";
    private static final String KEY_ANALYSIS = "analysis";
    private static final String KEY_THINK_TIME_SECS = "thinkTimeSecs";
    private static final String KEY_THRESHOLD = "threshold";
    private static final String KEY_ENGINES = "engines";
    private static final String KEY_ACTIVE_INDEX = "activeIndex";
    private static final String KEY_EXTERNAL = "external";
    private static final String KEY_NAME = "name";
    private static final String KEY_PATH = "path";
    private static final String KEY_OPTIONS = "options";
    private static final String KEY_UCI = "uci";
    private static final String KEY_TYPE = "type";
    private static final String KEY_VALUE = "value";
    private static final String KEY_SESSIONS = "sessions";
    private static final String KEY_DB_INDICES = "dbIndices";

    private static final String BOOL_TRUE = "true";
    private static final String BOOL_FALSE = "false";
    private static final String GAME_SEPARATOR = "\n\n";
    private static final String INDENT_L1 = "  ";
    private static final String INDENT_L2 = "    ";
    private static final String INDENT_L3 = "      ";
    private static final String INDENT_L4 = "        ";
    private static final int INITIAL_JSON_CAPACITY = 2048;

    private enum FieldTail {
        COMMA,
        LAST
    }

    // Domain snapshot transferred between Model_JFXChess and AppConfigStore.
    static final class ConfigData {
        String lookAndFeel = Model_JFXChess.THEME_FLATLAF_INTELLIJ;
        String language = "en";
        int boardColor = BoardStyle.STYLE_BLUE;
        int pieceStyle = BoardStyle.PIECE_STYLE_MERIDA;
        int fontSizeMoves = DEFAULT_FONT_SIZE;
        boolean useCustomFontMoves = false;
        int fontSizeEngine = DEFAULT_FONT_SIZE;
        boolean useCustomFontEngine = false;

        int windowX = DEFAULT_WINDOW_POS;
        int windowY = DEFAULT_WINDOW_POS;
        int windowWidth = DEFAULT_WINDOW_WIDTH;
        int windowHeight = DEFAULT_WINDOW_HEIGHT;
        boolean windowMaximized = false;
        double dividerHorizontal = ScreenGeometry.DEFAULT_DIVIDER_HORIZONTAL_RATIO;
        double dividerVertical = ScreenGeometry.DEFAULT_DIVIDER_VERTICAL_RATIO;
        int dbSidebarWidth = DEFAULT_DB_SIDEBAR_WIDTH;

        String lastOpenDir = "";
        String lastSaveDir = "";
        String openingBook = "";
        String lastDatabase = "";
        String lastDatabaseModified = "";

        int analysisThinkTimeSecs = DEFAULT_ANALYSIS_SECS;
        double analysisThreshold = DEFAULT_ANALYSIS_THRESHOLD;

        int activeEngineIndex = INTERNAL_ENGINE_INDEX;
        final List<Engine> externalEngines = new ArrayList<>();

        int activeSessionIndex = 0;
        final List<Integer> sessionDbIndices = new ArrayList<>();
        final List<Game> sessionGames = new ArrayList<>();
    }

    private AppConfigStore() {
    }

    // Resolve OS config directory without creating it on disk.
    static Path resolveConfigDir() {
        String override = System.getProperty(CONFIG_DIR_PROPERTY);
        if (override != null && !override.isBlank()) {
            return Path.of(override.trim());
        }

        String os = System.getProperty(OS_NAME_PROPERTY, "").toLowerCase(Locale.ROOT);
        String userHome = System.getProperty(USER_HOME_PROPERTY, ".");

        if (os.contains(OS_WIN)) {
            String appData = System.getenv(ENV_APPDATA);
            if (appData != null && !appData.isBlank()) {
                return Path.of(appData, APP_DIR_WIN_MAC);
            }
            return Path.of(userHome, WIN_APPDATA_DIR, WIN_ROAMING_DIR, APP_DIR_WIN_MAC);
        }

        if (os.contains(OS_MAC)) {
            return Path.of(userHome, MAC_LIBRARY_DIR, MAC_APP_SUPPORT_DIR, APP_DIR_WIN_MAC);
        }

        String xdg = System.getenv(ENV_XDG_CONFIG_HOME);
        if (xdg != null && !xdg.isBlank()) {
            return Path.of(xdg, APP_DIR_LINUX);
        }
        return Path.of(userHome, LINUX_CONFIG_DIR, APP_DIR_LINUX);
    }

    // Write sessions.pgn and config.json atomically; log errors and never throw on exit.
    static void save(ConfigData data) {
        Objects.requireNonNull(data, "data");
        Path configDir = resolveConfigDir();
        Path configPath = configDir.resolve(CONFIG_FILENAME);
        Path sessionsPath = configDir.resolve(SESSIONS_FILENAME);

        try {
            writeSessionsPgn(sessionsPath, data.sessionGames);
            SimpleJson.writeAtomic(configPath, toJson(data));
        } catch (IOException | RuntimeException ex) {
            System.err.println("[ERROR] Failed to save config in " + configDir + ": " + ex.getMessage());
        }
    }

    // Load config.json and sessions.pgn; return null when missing, corrupt, or schema mismatches.
    static ConfigData load() {
        Path configDir = resolveConfigDir();
        Path configPath = configDir.resolve(CONFIG_FILENAME);
        if (!Files.isRegularFile(configPath)) {
            return null;
        }

        Map<String, Object> root;
        try {
            String json = Files.readString(configPath, StandardCharsets.UTF_8);
            root = SimpleJson.parseObject(json);
        } catch (IOException | RuntimeException ex) {
            System.err.println("[WARN] Corrupt or unreadable config " + configPath + ": " + ex.getMessage());
            return null;
        }

        int schemaVersion = SimpleJson.optInt(root, KEY_SCHEMA_VERSION, INVALID_SCHEMA_VERSION);
        if (schemaVersion != SCHEMA_VERSION) {
            return null;
        }

        ConfigData data = new ConfigData();
        parseUi(SimpleJson.optObject(root, KEY_UI), data);
        parseWindow(SimpleJson.optObject(root, KEY_WINDOW), data);
        parsePaths(SimpleJson.optObject(root, KEY_PATHS), data);
        parseAnalysis(SimpleJson.optObject(root, KEY_ANALYSIS), data);
        parseEngines(SimpleJson.optObject(root, KEY_ENGINES), data);
        parseSessions(SimpleJson.optObject(root, KEY_SESSIONS), data);

        Path sessionsPath = configDir.resolve(SESSIONS_FILENAME);
        data.sessionGames.addAll(loadSessionsPgn(sessionsPath));
        return data;
    }

    private static void writeSessionsPgn(Path sessionsPath, List<Game> games) throws IOException {
        if (games == null || games.isEmpty()) {
            if (Files.exists(sessionsPath)) {
                Files.deleteIfExists(sessionsPath);
            }
            return;
        }

        PgnPrinter printer = new PgnPrinter();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < games.size(); i++) {
            if (i > 0) {
                sb.append(GAME_SEPARATOR);
            }
            sb.append(printer.printGame(games.get(i)).trim());
        }
        sb.append('\n');

        SimpleJson.writeAtomic(sessionsPath, sb.toString());
    }

    // Stream multi-game sessions.pgn; recover cleanly if missing, truncated, or corrupt.
    private static List<Game> loadSessionsPgn(Path sessionsPath) {
        List<Game> games = new ArrayList<>();
        if (!Files.isRegularFile(sessionsPath)) {
            return games;
        }

        try (PgnByteLexer lexer = new PgnByteLexer(sessionsPath.toFile())) {
            PgnReader reader = new PgnReader();
            long lastOffset = -1L;

            while (true) {
                long offsetBefore = lexer.getFilePointer();
                Game game = reader.readGame(lexer);
                if (game == null) {
                    break;
                }
                if (game.getRootNode() != null
                        && game.getRootNode().getBoard() != null
                        && game.getRootNode().getBoard().isConsistent()) {
                    games.add(game);
                }

                long offsetAfter = lexer.getFilePointer();
                if (offsetAfter <= offsetBefore && offsetBefore == lastOffset) {
                    break;
                }
                lastOffset = offsetBefore;
            }
        } catch (IOException | RuntimeException ex) {
            System.err.println("[WARN] Failed to load sessions " + sessionsPath + ": " + ex.getMessage());
            games.clear();
        }

        return games;
    }

    private static String toJson(ConfigData data) {
        StringBuilder sb = new StringBuilder(INITIAL_JSON_CAPACITY);
        sb.append("{\n");
        appendRaw(sb, INDENT_L1, KEY_SCHEMA_VERSION, Integer.toString(SCHEMA_VERSION), FieldTail.COMMA);
        appendStr(sb, INDENT_L1, KEY_APP_VERSION, AppVersion.VERSION, FieldTail.COMMA);
        appendRaw(sb, INDENT_L1, KEY_PREFS_VERSION, Integer.toString(AppVersion.PREFS_VERSION), FieldTail.COMMA);
        appendUi(sb, data);
        appendWindow(sb, data);
        appendPaths(sb, data);
        appendAnalysis(sb, data);
        appendEngines(sb, data);
        appendSessions(sb, data);
        sb.append("}\n");
        return sb.toString();
    }

    private static void appendUi(StringBuilder sb, ConfigData data) {
        sb.append(INDENT_L1).append('"').append(KEY_UI).append("\": {\n");
        appendStr(sb, INDENT_L2, KEY_LOOK_AND_FEEL, data.lookAndFeel, FieldTail.COMMA);
        appendStr(sb, INDENT_L2, KEY_LANGUAGE, data.language, FieldTail.COMMA);
        appendRaw(sb, INDENT_L2, KEY_BOARD_COLOR, Integer.toString(data.boardColor), FieldTail.COMMA);
        appendRaw(sb, INDENT_L2, KEY_PIECE_STYLE, Integer.toString(data.pieceStyle), FieldTail.COMMA);
        appendRaw(sb, INDENT_L2, KEY_FONT_SIZE_MOVES, Integer.toString(data.fontSizeMoves), FieldTail.COMMA);
        appendRaw(sb, INDENT_L2, KEY_USE_CUSTOM_FONT_MOVES, Boolean.toString(data.useCustomFontMoves), FieldTail.COMMA);
        appendRaw(sb, INDENT_L2, KEY_FONT_SIZE_ENGINE, Integer.toString(data.fontSizeEngine), FieldTail.COMMA);
        appendRaw(sb, INDENT_L2, KEY_USE_CUSTOM_FONT_ENGINE, Boolean.toString(data.useCustomFontEngine), FieldTail.LAST);
        sb.append(INDENT_L1).append("},\n");
    }

    private static void appendWindow(StringBuilder sb, ConfigData data) {
        sb.append(INDENT_L1).append('"').append(KEY_WINDOW).append("\": {\n");
        appendRaw(sb, INDENT_L2, KEY_X, Integer.toString(data.windowX), FieldTail.COMMA);
        appendRaw(sb, INDENT_L2, KEY_Y, Integer.toString(data.windowY), FieldTail.COMMA);
        appendRaw(sb, INDENT_L2, KEY_WIDTH, Integer.toString(data.windowWidth), FieldTail.COMMA);
        appendRaw(sb, INDENT_L2, KEY_HEIGHT, Integer.toString(data.windowHeight), FieldTail.COMMA);
        appendRaw(sb, INDENT_L2, KEY_MAXIMIZED, Boolean.toString(data.windowMaximized), FieldTail.COMMA);
        appendRaw(sb, INDENT_L2, KEY_DIVIDER_HORIZONTAL, SimpleJson.formatDouble(data.dividerHorizontal), FieldTail.COMMA);
        appendRaw(sb, INDENT_L2, KEY_DIVIDER_VERTICAL, SimpleJson.formatDouble(data.dividerVertical), FieldTail.COMMA);
        appendRaw(sb, INDENT_L2, KEY_DB_SIDEBAR_WIDTH, Integer.toString(data.dbSidebarWidth), FieldTail.LAST);
        sb.append(INDENT_L1).append("},\n");
    }

    private static void appendPaths(StringBuilder sb, ConfigData data) {
        sb.append(INDENT_L1).append('"').append(KEY_PATHS).append("\": {\n");
        appendStr(sb, INDENT_L2, KEY_LAST_OPEN_DIR, data.lastOpenDir, FieldTail.COMMA);
        appendStr(sb, INDENT_L2, KEY_LAST_SAVE_DIR, data.lastSaveDir, FieldTail.COMMA);
        appendStr(sb, INDENT_L2, KEY_OPENING_BOOK, data.openingBook, FieldTail.COMMA);
        appendStr(sb, INDENT_L2, KEY_LAST_DATABASE, data.lastDatabase, FieldTail.COMMA);
        appendStr(sb, INDENT_L2, KEY_LAST_DATABASE_MODIFIED, data.lastDatabaseModified, FieldTail.LAST);
        sb.append(INDENT_L1).append("},\n");
    }

    private static void appendAnalysis(StringBuilder sb, ConfigData data) {
        sb.append(INDENT_L1).append('"').append(KEY_ANALYSIS).append("\": {\n");
        appendRaw(sb, INDENT_L2, KEY_THINK_TIME_SECS, Integer.toString(data.analysisThinkTimeSecs), FieldTail.COMMA);
        appendRaw(sb, INDENT_L2, KEY_THRESHOLD, SimpleJson.formatDouble(data.analysisThreshold), FieldTail.LAST);
        sb.append(INDENT_L1).append("},\n");
    }

    private static void appendEngines(StringBuilder sb, ConfigData data) {
        sb.append(INDENT_L1).append('"').append(KEY_ENGINES).append("\": {\n");
        appendRaw(sb, INDENT_L2, KEY_ACTIVE_INDEX, Integer.toString(data.activeEngineIndex), FieldTail.COMMA);
        sb.append(INDENT_L2).append('"').append(KEY_EXTERNAL).append("\": [");
        if (data.externalEngines.isEmpty()) {
            sb.append("]\n");
        } else {
            sb.append('\n');
            for (int i = 0; i < data.externalEngines.size(); i++) {
                FieldTail tail = (i + 1 < data.externalEngines.size()) ? FieldTail.COMMA : FieldTail.LAST;
                appendEngine(sb, data.externalEngines.get(i), tail);
            }
            sb.append(INDENT_L2).append("]\n");
        }
        sb.append(INDENT_L1).append("},\n");
    }

    private static void appendEngine(StringBuilder sb, Engine engine, FieldTail tail) {
        sb.append(INDENT_L3).append("{\n");
        appendStr(sb, INDENT_L4, KEY_NAME, engine.getName(), FieldTail.COMMA);
        appendStr(sb, INDENT_L4, KEY_PATH, engine.getPath(), FieldTail.COMMA);
        sb.append(INDENT_L4).append('"').append(KEY_OPTIONS).append("\": [");
        if (engine.options.isEmpty()) {
            sb.append("]\n");
        } else {
            sb.append('\n');
            for (int i = 0; i < engine.options.size(); i++) {
                FieldTail optTail = (i + 1 < engine.options.size()) ? FieldTail.COMMA : FieldTail.LAST;
                appendOption(sb, engine.options.get(i), optTail);
            }
            sb.append(INDENT_L4).append("]\n");
        }
        sb.append(INDENT_L3).append('}');
        if (tail == FieldTail.COMMA) {
            sb.append(',');
        }
        sb.append('\n');
    }

    private static void appendOption(StringBuilder sb, EngineOption opt, FieldTail tail) {
        sb.append(INDENT_L4).append(INDENT_L1).append("{\"")
                .append(KEY_UCI).append("\": ");
        SimpleJson.appendQuoted(sb, opt.toUciOptionString());
        sb.append(", \"").append(KEY_TYPE).append("\": ").append(opt.type)
                .append(", \"").append(KEY_VALUE).append("\": ");
        SimpleJson.appendQuoted(sb, optionValueStr(opt));
        sb.append('}');
        if (tail == FieldTail.COMMA) {
            sb.append(',');
        }
        sb.append('\n');
    }

    private static void appendSessions(StringBuilder sb, ConfigData data) {
        sb.append(INDENT_L1).append('"').append(KEY_SESSIONS).append("\": {\n");
        appendRaw(sb, INDENT_L2, KEY_ACTIVE_INDEX, Integer.toString(data.activeSessionIndex), FieldTail.COMMA);
        sb.append(INDENT_L2).append('"').append(KEY_DB_INDICES).append("\": [");
        for (int i = 0; i < data.sessionDbIndices.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(data.sessionDbIndices.get(i));
        }
        sb.append("]\n");
        sb.append(INDENT_L1).append("}\n");
    }

    private static String optionValueStr(EngineOption opt) {
        if (opt.type == EngineOption.EN_OPT_TYPE_SPIN) {
            return Integer.toString(opt.spinValue);
        }
        if (opt.type == EngineOption.EN_OPT_TYPE_CHECK || opt.type == EngineOption.EN_OPT_TYPE_BUTTON) {
            return opt.checkStatusValue ? BOOL_TRUE : BOOL_FALSE;
        }
        if (opt.type == EngineOption.EN_OPT_TYPE_COMBO) {
            return (opt.comboValue != null) ? opt.comboValue : "";
        }
        if (opt.type == EngineOption.EN_OPT_TYPE_STRING) {
            return (opt.stringValue != null) ? opt.stringValue : "";
        }
        return "";
    }

    private static void appendStr(
            StringBuilder sb, String indent, String key, String val, FieldTail tail) {
        sb.append(indent).append('"').append(key).append("\": ");
        SimpleJson.appendQuoted(sb, val);
        if (tail == FieldTail.COMMA) {
            sb.append(',');
        }
        sb.append('\n');
    }

    private static void appendRaw(
            StringBuilder sb, String indent, String key, String rawVal, FieldTail tail) {
        sb.append(indent).append('"').append(key).append("\": ").append(rawVal);
        if (tail == FieldTail.COMMA) {
            sb.append(',');
        }
        sb.append('\n');
    }

    private static void parseUi(Map<String, Object> ui, ConfigData data) {
        String laf = SimpleJson.optString(ui, KEY_LOOK_AND_FEEL, Model_JFXChess.THEME_FLATLAF_INTELLIJ);
        data.lookAndFeel = laf.isBlank() ? Model_JFXChess.THEME_FLATLAF_INTELLIJ : laf;
        String language = SimpleJson.optString(ui, KEY_LANGUAGE, "en");
        data.language = "es".equalsIgnoreCase(language) ? "es" : "en";
        data.boardColor = SimpleJson.optInt(ui, KEY_BOARD_COLOR, BoardStyle.STYLE_BLUE);
        data.pieceStyle = SimpleJson.optInt(ui, KEY_PIECE_STYLE, BoardStyle.PIECE_STYLE_MERIDA);

        int movesSize = SimpleJson.optInt(ui, KEY_FONT_SIZE_MOVES, DEFAULT_FONT_SIZE);
        data.fontSizeMoves = (movesSize > 0) ? movesSize : DEFAULT_FONT_SIZE;
        data.useCustomFontMoves = SimpleJson.optBool(ui, KEY_USE_CUSTOM_FONT_MOVES, false);

        int engineSize = SimpleJson.optInt(ui, KEY_FONT_SIZE_ENGINE, DEFAULT_FONT_SIZE);
        data.fontSizeEngine = (engineSize > 0) ? engineSize : DEFAULT_FONT_SIZE;
        data.useCustomFontEngine = SimpleJson.optBool(ui, KEY_USE_CUSTOM_FONT_ENGINE, false);
    }

    private static void parseWindow(Map<String, Object> win, ConfigData data) {
        data.windowX = SimpleJson.optInt(win, KEY_X, DEFAULT_WINDOW_POS);
        data.windowY = SimpleJson.optInt(win, KEY_Y, DEFAULT_WINDOW_POS);

        int width = SimpleJson.optInt(win, KEY_WIDTH, DEFAULT_WINDOW_WIDTH);
        int height = SimpleJson.optInt(win, KEY_HEIGHT, DEFAULT_WINDOW_HEIGHT);
        data.windowWidth = (width > 0) ? width : DEFAULT_WINDOW_WIDTH;
        data.windowHeight = (height > 0) ? height : DEFAULT_WINDOW_HEIGHT;
        data.windowMaximized = SimpleJson.optBool(win, KEY_MAXIMIZED, false);

        double divH = SimpleJson.optDouble(
                win, KEY_DIVIDER_HORIZONTAL, ScreenGeometry.DEFAULT_DIVIDER_HORIZONTAL_RATIO);
        double divV = SimpleJson.optDouble(
                win, KEY_DIVIDER_VERTICAL, ScreenGeometry.DEFAULT_DIVIDER_VERTICAL_RATIO);
        data.dividerHorizontal = clampRatio(divH);
        data.dividerVertical = clampRatio(divV);

        int sidebarWidth = SimpleJson.optInt(win, KEY_DB_SIDEBAR_WIDTH, DEFAULT_DB_SIDEBAR_WIDTH);
        data.dbSidebarWidth = (sidebarWidth > 0) ? sidebarWidth : DEFAULT_DB_SIDEBAR_WIDTH;
    }

    private static void parsePaths(Map<String, Object> paths, ConfigData data) {
        data.lastOpenDir = SimpleJson.optString(paths, KEY_LAST_OPEN_DIR, "");
        data.lastSaveDir = SimpleJson.optString(paths, KEY_LAST_SAVE_DIR, "");
        data.openingBook = SimpleJson.optString(paths, KEY_OPENING_BOOK, "");
        data.lastDatabase = SimpleJson.optString(paths, KEY_LAST_DATABASE, "");
        data.lastDatabaseModified = SimpleJson.optString(paths, KEY_LAST_DATABASE_MODIFIED, "");
    }

    private static void parseAnalysis(Map<String, Object> analysis, ConfigData data) {
        int secs = SimpleJson.optInt(analysis, KEY_THINK_TIME_SECS, DEFAULT_ANALYSIS_SECS);
        double threshold = SimpleJson.optDouble(analysis, KEY_THRESHOLD, DEFAULT_ANALYSIS_THRESHOLD);
        data.analysisThinkTimeSecs = clampSecs(secs);
        data.analysisThreshold = clampThreshold(threshold);
    }

    @SuppressWarnings("unchecked")
    private static void parseEngines(Map<String, Object> enginesObj, ConfigData data) {
        data.activeEngineIndex = SimpleJson.optInt(enginesObj, KEY_ACTIVE_INDEX, INTERNAL_ENGINE_INDEX);

        List<Object> extList = SimpleJson.optList(enginesObj, KEY_EXTERNAL);
        for (Object item : extList) {
            if (!(item instanceof Map<?, ?> rawMap)) {
                continue;
            }
            Engine engine = parseEngine((Map<String, Object>) rawMap);
            if (engine != null) {
                data.externalEngines.add(engine);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static Engine parseEngine(Map<String, Object> engMap) {
        String name = SimpleJson.optString(engMap, KEY_NAME, "");
        String path = SimpleJson.optString(engMap, KEY_PATH, "");
        if (name.isBlank() && path.isBlank()) {
            return null;
        }

        Engine engine = new Engine();
        engine.setName(name);
        engine.setPath(path);

        List<Object> optList = SimpleJson.optList(engMap, KEY_OPTIONS);
        for (Object item : optList) {
            if (!(item instanceof Map<?, ?> rawOpt)) {
                continue;
            }
            EngineOption opt = parseOption((Map<String, Object>) rawOpt);
            if (opt != null) {
                engine.addEngineOption(opt);
            }
        }

        return engine;
    }

    private static EngineOption parseOption(Map<String, Object> optMap) {
        String uci = SimpleJson.optString(optMap, KEY_UCI, "");
        if (uci.isBlank()) {
            return null;
        }

        EngineOption opt = new EngineOption();
        try {
            if (!opt.parseUciOptionString(uci)) {
                return null;
            }
        } catch (RuntimeException ex) {
            return null;
        }

        Object rawVal = optMap.get(KEY_VALUE);
        if (rawVal instanceof String val) {
            applyOptionVal(opt, val);
        }
        return opt;
    }

    private static void applyOptionVal(EngineOption opt, String val) {
        if (opt.type == EngineOption.EN_OPT_TYPE_CHECK || opt.type == EngineOption.EN_OPT_TYPE_BUTTON) {
            opt.checkStatusValue = BOOL_TRUE.equals(val);
            return;
        }
        if (opt.type == EngineOption.EN_OPT_TYPE_SPIN) {
            try {
                opt.spinValue = Integer.parseInt(val);
            } catch (NumberFormatException ex) {
                opt.spinValue = opt.spinDefault;
            }
            return;
        }
        if (opt.type == EngineOption.EN_OPT_TYPE_STRING) {
            opt.stringValue = val;
            return;
        }
        if (opt.type == EngineOption.EN_OPT_TYPE_COMBO) {
            opt.comboValue = val;
        }
    }

    private static void parseSessions(Map<String, Object> sessionsObj, ConfigData data) {
        data.activeSessionIndex = SimpleJson.optInt(sessionsObj, KEY_ACTIVE_INDEX, 0);

        List<Object> indices = SimpleJson.optList(sessionsObj, KEY_DB_INDICES);
        for (Object item : indices) {
            if (item instanceof Number n && Double.isFinite(n.doubleValue())) {
                data.sessionDbIndices.add(n.intValue());
            } else {
                data.sessionDbIndices.add(NO_DB_INDEX);
            }
        }
    }

    private static double clampRatio(double ratio) {
        return Math.max(ScreenGeometry.MIN_DIVIDER_RATIO,
                Math.min(ScreenGeometry.MAX_DIVIDER_RATIO, ratio));
    }

    private static int clampSecs(int secs) {
        return Math.max(MIN_ANALYSIS_SECS, Math.min(MAX_ANALYSIS_SECS, secs));
    }

    private static double clampThreshold(double val) {
        if (!Double.isFinite(val)) {
            return DEFAULT_ANALYSIS_THRESHOLD;
        }
        return Math.max(MIN_ANALYSIS_THRESHOLD, Math.min(MAX_ANALYSIS_THRESHOLD, val));
    }
}
