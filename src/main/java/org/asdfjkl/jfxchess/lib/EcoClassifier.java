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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

// Zobrist-indexed ECO opening classifier backed by CC0 Lichess chess-openings TSV.
public final class EcoClassifier {

    private static final String RESOURCE_PATH = "/eco/eco_openings.tsv";
    private static final String WARMUP_THREAD_NAME = "eco-classifier-loader";
    private static final int EXPECTED_COLUMNS = 3;
    private static final int BASE_ECO_LENGTH = 3;

    private static volatile EcoClassifier instance;
    private static final Object WARMUP_LOCK = new Object();
    private static final List<Runnable> WARMUP_CALLBACKS = new ArrayList<>();
    private static boolean warmupStarted = false;

    private final Map<Long, EcoLine> byZobrist;
    private final Map<String, EcoLine> byBaseEco;
    private final Map<String, EcoLine> byFamily;

    public static final class EcoLine {

        private final String eco;
        private final String family;
        private final String name;
        private final String moves;
        private final int plyCount;

        public EcoLine(String eco, String family, String name, String moves, int plyCount) {
            this.eco = eco;
            this.family = family;
            this.name = name;
            this.moves = moves;
            this.plyCount = plyCount;
        }

        public String getEco() {
            return eco;
        }

        public String getFamily() {
            return family;
        }

        public String getName() {
            return name;
        }

        public String getMoves() {
            return moves;
        }

        public int getPlyCount() {
            return plyCount;
        }
    }

    private EcoClassifier(Map<Long, EcoLine> byZobrist,
                          Map<String, EcoLine> byBaseEco,
                          Map<String, EcoLine> byFamily) {
        this.byZobrist = byZobrist;
        this.byBaseEco = byBaseEco;
        this.byFamily = byFamily;
    }

    public static EcoClassifier getInstance() {
        EcoClassifier local = instance;
        if (local != null) {
            return local;
        }
        synchronized (EcoClassifier.class) {
            if (instance == null) {
                instance = loadFromClasspath();
            }
            return instance;
        }
    }

    // Return cached classifier without blocking callers (e.g. Swing EDT) on initial TSV replay.
    public static EcoClassifier getLoaded() {
        return instance;
    }

    // Load classifier on a single daemon thread and notify callers once ready.
    public static void warmUpAsync(Runnable onReady) {
        if (instance != null) {
            if (onReady != null) {
                onReady.run();
            }
            return;
        }

        boolean startThread = false;
        boolean alreadyLoaded = false;

        synchronized (WARMUP_LOCK) {
            if (instance != null) {
                alreadyLoaded = true;
            } else {
                if (onReady != null) {
                    WARMUP_CALLBACKS.add(onReady);
                }
                if (!warmupStarted) {
                    warmupStarted = true;
                    startThread = true;
                }
            }
        }

        if (alreadyLoaded) {
            if (onReady != null) {
                onReady.run();
            }
            return;
        }

        if (!startThread) {
            return;
        }

        Thread loader = new Thread(() -> {
            getInstance();
            List<Runnable> callbacks;
            synchronized (WARMUP_LOCK) {
                callbacks = new ArrayList<>(WARMUP_CALLBACKS);
                WARMUP_CALLBACKS.clear();
            }
            for (Runnable callback : callbacks) {
                callback.run();
            }
        }, WARMUP_THREAD_NAME);
        loader.setDaemon(true);
        loader.start();
    }

    public EcoLine findByZobrist(long zobrist) {
        return byZobrist.get(zobrist);
    }

    public EcoLine findByEco(String ecoCode) {
        String base = normalizeBaseEco(ecoCode);
        if (base.isEmpty()) {
            return null;
        }
        return byBaseEco.get(base);
    }

    public EcoLine findFamilyLine(String familyName) {
        if (familyName == null || familyName.isEmpty()) {
            return null;
        }
        return byFamily.get(familyName);
    }

    public int lineCount() {
        return byZobrist.size();
    }

    public static String extractFamily(String openingName) {
        if (openingName == null || openingName.isBlank()) {
            return "";
        }
        int colon = openingName.indexOf(':');
        if (colon > 0) {
            return openingName.substring(0, colon).trim();
        }
        return openingName.trim();
    }

    public static String normalizeBaseEco(String ecoCode) {
        if (ecoCode == null) {
            return "";
        }
        String trimmed = ecoCode.trim().toUpperCase(Locale.ROOT);
        if (trimmed.length() < BASE_ECO_LENGTH) {
            return "";
        }
        char letter = trimmed.charAt(0);
        char d1 = trimmed.charAt(1);
        char d2 = trimmed.charAt(2);
        if (letter < 'A' || letter > 'E' || d1 < '0' || d1 > '9' || d2 < '0' || d2 > '9') {
            return "";
        }
        return trimmed.substring(0, BASE_ECO_LENGTH);
    }

    private static EcoClassifier loadFromClasspath() {
        Map<Long, EcoLine> zobristMap = new HashMap<>(6144);
        Map<String, EcoLine> ecoMap = new HashMap<>(640);
        Map<String, EcoLine> familyMap = new HashMap<>(512);

        InputStream in = EcoClassifier.class.getResourceAsStream(RESOURCE_PATH);
        if (in == null) {
            return new EcoClassifier(zobristMap, ecoMap, familyMap);
        }

        Board startBoard = new Board(true);
        Board workBoard = new Board(true);

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String header = reader.readLine();
            if (header == null) {
                return new EcoClassifier(zobristMap, ecoMap, familyMap);
            }

            String line;
            while ((line = reader.readLine()) != null) {
                parseTsvLine(line, startBoard, workBoard, zobristMap, ecoMap, familyMap);
            }
        } catch (IOException ignored) {
        }

        return new EcoClassifier(zobristMap, ecoMap, familyMap);
    }

    private static void parseTsvLine(String line,
                                     Board startBoard,
                                     Board workBoard,
                                     Map<Long, EcoLine> zobristMap,
                                     Map<String, EcoLine> ecoMap,
                                     Map<String, EcoLine> familyMap) {
        if (line.isBlank()) {
            return;
        }

        String[] parts = line.split("\t");
        if (parts.length < EXPECTED_COLUMNS) {
            return;
        }

        String eco = normalizeBaseEco(parts[0]);
        String name = parts[1].trim();
        String pgn = parts[2].trim();
        if (eco.isEmpty() || name.isEmpty() || pgn.isEmpty()) {
            return;
        }

        workBoard.copy(startBoard);
        int plies = replaySanLine(workBoard, pgn);
        if (plies <= 0) {
            return;
        }

        String family = extractFamily(name);
        EcoLine ecoLine = new EcoLine(eco, family, name, pgn, plies);
        long zobrist = workBoard.getZobrist();

        zobristMap.putIfAbsent(zobrist, ecoLine);

        EcoLine existingEco = ecoMap.get(eco);
        if (existingEco == null || plies < existingEco.plyCount) {
            ecoMap.put(eco, ecoLine);
        }

        EcoLine existingFam = familyMap.get(family);
        if (existingFam == null || plies < existingFam.plyCount) {
            familyMap.put(family, ecoLine);
        }
    }

    private static int replaySanLine(Board board, String pgn) {
        String[] tokens = pgn.split("\\s+");
        int plies = 0;

        for (String tok : tokens) {
            if (tok.isEmpty() || tok.endsWith(".")) {
                continue;
            }
            Move m = SanResolver.parseSan(board, tok);
            if (m == null) {
                return 0;
            }
            board.apply(m);
            plies++;
        }

        return plies;
    }
}
