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

// Zero-dependency RFC 8259 UTF-8 JSON serializer and parser for PlayerReport.
public final class PlayerReportJsonCodec {

    public static final String FILE_EXTENSION = ".jpr.json";
    private static final String JSON_EXTENSION = ".json";
    private static final int BOOK_TUPLE_SIZE = 9;

    private PlayerReportJsonCodec() {
    }

    public static String normalizePath(String filename) {
        Objects.requireNonNull(filename, "filename");
        String lower = filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(JSON_EXTENSION)) {
            return filename;
        }
        return filename + FILE_EXTENSION;
    }

    public static void writeFile(PlayerReport report, Path path) throws IOException {
        Objects.requireNonNull(report, "report");
        Objects.requireNonNull(path, "path");

        Path normalized = path.toAbsolutePath().normalize();
        Path parent = normalized.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        String json = toJson(report);
        Path tmp = Files.createTempFile(parent, ".jfxchess-report-", ".tmp");
        boolean moved = false;
        try {
            Files.writeString(tmp, json, StandardCharsets.UTF_8);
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

    public static PlayerReport readFile(Path path) throws IOException {
        Objects.requireNonNull(path, "path");
        String json = Files.readString(path, StandardCharsets.UTF_8);
        return fromJson(json);
    }

    public static String toJson(PlayerReport r) {
        Objects.requireNonNull(r, "report");
        StringBuilder sb = new StringBuilder(16384);
        sb.append("{\n");
        appendStrField(sb, "  ", "format", PlayerReport.JSON_FORMAT_ID, true);
        appendIntField(sb, "  ", "schemaVersion", PlayerReport.JSON_SCHEMA_VERSION, true);
        appendStrField(sb, "  ", "generatedAt", r.getGeneratedAt(), true);

        sb.append("  \"source\": {\n");
        appendStrField(sb, "    ", "databaseName", r.getSourceDbName(), true);
        appendStrField(sb, "    ", "databaseFormat", r.getSourceDbFormat(), true);
        appendIntField(sb, "    ", "bookMaxPlies", r.getBookMaxPlies(), false);
        sb.append("  },\n");

        sb.append("  \"player\": {\n");
        appendStrField(sb, "    ", "name", r.getPlayerName(), true);
        appendStrArray(sb, "    ", "aliases", r.getAliases(), true);
        appendStrField(sb, "    ", "title", r.getTitle(), true);
        appendStrField(sb, "    ", "country", r.getCountry(), true);
        appendStrField(sb, "    ", "fideId", r.getFideId(), true);
        appendStrField(sb, "    ", "activityStatus", r.getActivityStatus().name(), true);
        appendIntField(sb, "    ", "lastGameYear", r.getLastGameYear(), false);
        sb.append("  },\n");

        sb.append("  \"summary\": {\n");
        appendIntField(sb, "    ", "totalGames", r.getTotalGames(), true);
        appendIntField(sb, "    ", "decidedGames", r.getDecidedGames(), true);
        appendIntField(sb, "    ", "unfinishedGames", r.getUnfinishedGames(), true);
        appendIntField(sb, "    ", "wins", r.getWins(), true);
        appendIntField(sb, "    ", "draws", r.getDraws(), true);
        appendIntField(sb, "    ", "losses", r.getLosses(), true);
        appendIntField(sb, "    ", "firstElo", r.getFirstElo(), true);
        appendIntField(sb, "    ", "firstEloYear", r.getFirstEloYear(), true);
        appendIntField(sb, "    ", "latestElo", r.getLatestElo(), true);
        appendIntField(sb, "    ", "latestEloYear", r.getLatestEloYear(), true);
        appendIntField(sb, "    ", "peakElo", r.getPeakElo(), true);
        appendIntField(sb, "    ", "peakEloYear", r.getPeakEloYear(), true);
        appendStrField(sb, "    ", "firstGameDate", r.getFirstGameDate(), true);
        appendStrField(sb, "    ", "lastGameDate", r.getLastGameDate(), true);
        appendIntField(sb, "    ", "avgOppElo", r.getAvgOppElo(), true);
        appendIntField(sb, "    ", "ratedOppGames", r.getRatedOppGames(), true);
        appendIntField(sb, "    ", "perfRating", r.getPerfRating(), true);
        appendStrField(sb, "    ", "perfBound", r.getPerfBound().name(), false);
        sb.append("  },\n");

        sb.append("  \"colorPerformance\": {\n");
        sb.append("    \"white\": ");
        writeColorStats(sb, r.getWhiteStats());
        sb.append(",\n");
        sb.append("    \"black\": ");
        writeColorStats(sb, r.getBlackStats());
        sb.append("\n  },\n");

        sb.append("  \"style\": {\n");
        appendDoubleField(sb, "    ", "avgMoves", r.getStyleStats().getAvgMoves(), true);
        appendIntField(sb, "    ", "gamesWithMoves", r.getStyleStats().getGamesWithMoves(), true);
        appendDoubleField(sb, "    ", "drawPct", r.getStyleStats().getDrawPct(), true);
        appendDoubleField(sb, "    ", "whiteDecisivePct", r.getStyleStats().getWhiteDecisivePct(), true);
        appendDoubleField(sb, "    ", "blackDecisivePct", r.getStyleStats().getBlackDecisivePct(), false);
        sb.append("  },\n");

        writeRatingBuckets(sb, r.getRatingBuckets());
        writeEloHistory(sb, r.getEloHistory());
        writeRecentGames(sb, r.getRecentGames());
        writeTopOpponents(sb, r.getTopOpponents());

        sb.append("  \"openings\": {\n");
        writeMoveShares(sb, "    ", "whiteFirstMoves", r.getWhiteFirstMoves(), true);
        writeMoveShares(sb, "    ", "blackVsE4", r.getBlackVsE4(), true);
        writeMoveShares(sb, "    ", "blackVsD4", r.getBlackVsD4(), true);
        writeOpeningList(sb, "    ", "whiteFamilies",
                r.getOpenings(PlayerSide.WHITE, PlayerReport.OpeningGrouping.FAMILY), true);
        writeOpeningList(sb, "    ", "whiteVariations",
                r.getOpenings(PlayerSide.WHITE, PlayerReport.OpeningGrouping.VARIATION), true);
        writeOpeningList(sb, "    ", "blackFamilies",
                r.getOpenings(PlayerSide.BLACK, PlayerReport.OpeningGrouping.FAMILY), true);
        writeOpeningList(sb, "    ", "blackVariations",
                r.getOpenings(PlayerSide.BLACK, PlayerReport.OpeningGrouping.VARIATION), false);
        sb.append("  },\n");

        sb.append("  \"embeddedBooks\": {\n");
        appendIntField(sb, "    ", "maxPlies", r.getBookMaxPlies(), true);
        sb.append("    \"fields\": [\"zobristHex\",\"uci\",\"polyMove\",\"count\","
                + "\"whiteWins\",\"draws\",\"blackWins\",\"eloSum\",\"eloCount\"],\n");
        writeBookEntries(sb, "    ", "white", r.getWhiteBook().getEntries(), true);
        writeBookEntries(sb, "    ", "black", r.getBlackBook().getEntries(), false);
        sb.append("  }\n");
        sb.append("}\n");
        return sb.toString();
    }

    public static PlayerReport fromJson(String json) throws IOException {
        Objects.requireNonNull(json, "json");
        Object parsed = new Parser(json).parseRoot();
        Map<String, Object> root = asObject(parsed, "root");

        String format = getString(root, "format", "");
        if (!PlayerReport.JSON_FORMAT_ID.equals(format)) {
            throw new IOException("Unsupported player report format: " + format);
        }
        int version = getInt(root, "schemaVersion", -1);
        if (version != PlayerReport.JSON_SCHEMA_VERSION) {
            throw new IOException("Unsupported player report schemaVersion: " + version);
        }

        String generatedAt = getString(root, "generatedAt", "");
        Map<String, Object> source = asObject(root.get("source"), "source");
        Map<String, Object> player = asObject(root.get("player"), "player");
        Map<String, Object> summary = asObject(root.get("summary"), "summary");
        Map<String, Object> colorPerf = asObject(root.get("colorPerformance"), "colorPerformance");
        Map<String, Object> style = asObject(root.get("style"), "style");
        Map<String, Object> openings = asObject(root.get("openings"), "openings");
        Map<String, Object> books = asObject(root.get("embeddedBooks"), "embeddedBooks");

        int bookMaxPlies = getInt(source, "bookMaxPlies", EmbeddedOpeningBook.DEFAULT_MAX_PLIES);

        return new PlayerReport(
                generatedAt,
                getString(source, "databaseName", ""),
                getString(source, "databaseFormat", ""),
                bookMaxPlies,
                getString(player, "name", ""),
                readStringList(player.get("aliases")),
                getString(player, "title", ""),
                getString(player, "country", ""),
                getString(player, "fideId", ""),
                parseEnum(PlayerReport.ActivityStatus.class,
                        getString(player, "activityStatus", "UNKNOWN"),
                        PlayerReport.ActivityStatus.UNKNOWN),
                getInt(player, "lastGameYear", 0),
                getInt(summary, "totalGames", 0),
                getInt(summary, "decidedGames", 0),
                getInt(summary, "unfinishedGames", 0),
                getInt(summary, "wins", 0),
                getInt(summary, "draws", 0),
                getInt(summary, "losses", 0),
                getInt(summary, "firstElo", 0),
                getInt(summary, "firstEloYear", 0),
                getInt(summary, "latestElo", 0),
                getInt(summary, "latestEloYear", 0),
                getInt(summary, "peakElo", 0),
                getInt(summary, "peakEloYear", 0),
                getString(summary, "firstGameDate", ""),
                getString(summary, "lastGameDate", ""),
                getInt(summary, "avgOppElo", 0),
                getInt(summary, "ratedOppGames", 0),
                getInt(summary, "perfRating", 0),
                parseEnum(PlayerReport.PerfBound.class,
                        getString(summary, "perfBound", "NONE"),
                        PlayerReport.PerfBound.NONE),
                readColorStats(asObject(colorPerf.get("white"), "colorPerformance.white")),
                readColorStats(asObject(colorPerf.get("black"), "colorPerformance.black")),
                readRatingBuckets(root.get("ratingCategories")),
                readEloHistory(root.get("eloHistory")),
                readRecentGames(root.get("recentForm")),
                readMoveShares(openings.get("whiteFirstMoves")),
                readMoveShares(openings.get("blackVsE4")),
                readMoveShares(openings.get("blackVsD4")),
                readOpeningList(openings.get("whiteFamilies")),
                readOpeningList(openings.get("whiteVariations")),
                readOpeningList(openings.get("blackFamilies")),
                readOpeningList(openings.get("blackVariations")),
                new PlayerReport.StyleStats(
                        getDouble(style, "avgMoves", 0.0),
                        getInt(style, "gamesWithMoves", 0),
                        getDouble(style, "drawPct", 0.0),
                        getDouble(style, "whiteDecisivePct", 0.0),
                        getDouble(style, "blackDecisivePct", 0.0)
                ),
                readTopOpponents(root.get("topOpponents")),
                readEmbeddedBook(books.get("white"), bookMaxPlies),
                readEmbeddedBook(books.get("black"), bookMaxPlies)
        );
    }

    private static void writeColorStats(StringBuilder sb, PlayerReport.ColorStats cs) {
        sb.append("{\"games\":").append(cs.getGames())
                .append(",\"decidedGames\":").append(cs.getDecidedGames())
                .append(",\"wins\":").append(cs.getWins())
                .append(",\"draws\":").append(cs.getDraws())
                .append(",\"losses\":").append(cs.getLosses())
                .append(",\"avgOppElo\":").append(cs.getAvgOppElo())
                .append(",\"ratedGames\":").append(cs.getRatedGames())
                .append(",\"perfRating\":").append(cs.getPerfRating())
                .append(",\"perfBound\":");
        appendQuoted(sb, cs.getPerfBound().name());
        sb.append('}');
    }

    private static void writeRatingBuckets(StringBuilder sb, List<PlayerReport.RatingBucket> list) {
        sb.append("  \"ratingCategories\": [\n");
        for (int i = 0; i < list.size(); i++) {
            PlayerReport.RatingBucket b = list.get(i);
            sb.append("    {\"label\":");
            appendQuoted(sb, b.getLabel());
            sb.append(",\"minElo\":").append(b.getMinElo())
                    .append(",\"maxElo\":").append(b.getMaxElo())
                    .append(",\"kind\":");
            appendQuoted(sb, b.getKind().name());
            sb.append(",\"games\":").append(b.getGames())
                    .append(",\"wins\":").append(b.getWins())
                    .append(",\"draws\":").append(b.getDraws())
                    .append(",\"losses\":").append(b.getLosses())
                    .append('}');
            if (i + 1 < list.size()) {
                sb.append(',');
            }
            sb.append('\n');
        }
        sb.append("  ],\n");
    }

    private static void writeEloHistory(StringBuilder sb, List<PlayerReport.EloPoint> list) {
        sb.append("  \"eloHistory\": [\n");
        for (int i = 0; i < list.size(); i++) {
            PlayerReport.EloPoint p = list.get(i);
            sb.append("    {\"period\":");
            appendQuoted(sb, p.getPeriod());
            sb.append(",\"min\":").append(p.getMinElo())
                    .append(",\"avg\":").append(p.getAvgElo())
                    .append(",\"max\":").append(p.getMaxElo())
                    .append(",\"end\":").append(p.getEndElo())
                    .append(",\"games\":").append(p.getGames())
                    .append('}');
            if (i + 1 < list.size()) {
                sb.append(',');
            }
            sb.append('\n');
        }
        sb.append("  ],\n");
    }

    private static void writeRecentGames(StringBuilder sb, List<PlayerReport.RecentGame> list) {
        sb.append("  \"recentForm\": [\n");
        for (int i = 0; i < list.size(); i++) {
            PlayerReport.RecentGame g = list.get(i);
            sb.append("    {\"date\":");
            appendQuoted(sb, g.getDate());
            sb.append(",\"color\":");
            appendQuoted(sb, g.getColor().name());
            sb.append(",\"opponent\":");
            appendQuoted(sb, g.getOpponent());
            sb.append(",\"oppElo\":").append(g.getOppElo())
                    .append(",\"eco\":");
            appendQuoted(sb, g.getEco());
            sb.append(",\"outcome\":");
            appendQuoted(sb, g.getOutcome().name());
            sb.append(",\"event\":");
            appendQuoted(sb, g.getEvent());
            sb.append('}');
            if (i + 1 < list.size()) {
                sb.append(',');
            }
            sb.append('\n');
        }
        sb.append("  ],\n");
    }

    private static void writeTopOpponents(StringBuilder sb, List<PlayerReport.OpponentStat> list) {
        sb.append("  \"topOpponents\": [\n");
        for (int i = 0; i < list.size(); i++) {
            PlayerReport.OpponentStat o = list.get(i);
            sb.append("    {\"name\":");
            appendQuoted(sb, o.getName());
            sb.append(",\"games\":").append(o.getGames())
                    .append(",\"wins\":").append(o.getWins())
                    .append(",\"draws\":").append(o.getDraws())
                    .append(",\"losses\":").append(o.getLosses())
                    .append('}');
            if (i + 1 < list.size()) {
                sb.append(',');
            }
            sb.append('\n');
        }
        sb.append("  ],\n");
    }

    private static void writeMoveShares(StringBuilder sb,
                                        String indent,
                                        String key,
                                        List<PlayerReport.MoveShare> list,
                                        boolean comma) {
        sb.append(indent).append('"').append(key).append("\": [");
        for (int i = 0; i < list.size(); i++) {
            PlayerReport.MoveShare ms = list.get(i);
            if (i > 0) {
                sb.append(',');
            }
            sb.append("{\"san\":");
            appendQuoted(sb, ms.getSan());
            sb.append(",\"games\":").append(ms.getGames()).append('}');
        }
        sb.append(']');
        if (comma) {
            sb.append(',');
        }
        sb.append('\n');
    }

    private static void writeOpeningList(StringBuilder sb,
                                         String indent,
                                         String key,
                                         List<PlayerReport.OpeningStat> list,
                                         boolean comma) {
        sb.append(indent).append('"').append(key).append("\": [\n");
        for (int i = 0; i < list.size(); i++) {
            PlayerReport.OpeningStat o = list.get(i);
            sb.append(indent).append("  {\"eco\":");
            appendQuoted(sb, o.getEco());
            sb.append(",\"family\":");
            appendQuoted(sb, o.getFamily());
            sb.append(",\"name\":");
            appendQuoted(sb, o.getName());
            sb.append(",\"moves\":");
            appendQuoted(sb, o.getMoves());
            sb.append(",\"games\":").append(o.getGames())
                    .append(",\"wins\":").append(o.getWins())
                    .append(",\"draws\":").append(o.getDraws())
                    .append(",\"losses\":").append(o.getLosses())
                    .append(",\"avgOppElo\":").append(o.getAvgOppElo())
                    .append(",\"ratedGames\":").append(o.getRatedGames())
                    .append(",\"perfRating\":").append(o.getPerfRating())
                    .append(",\"perfBound\":");
            appendQuoted(sb, o.getPerfBound().name());
            sb.append('}');
            if (i + 1 < list.size()) {
                sb.append(',');
            }
            sb.append('\n');
        }
        sb.append(indent).append(']');
        if (comma) {
            sb.append(',');
        }
        sb.append('\n');
    }

    private static void writeBookEntries(StringBuilder sb,
                                         String indent,
                                         String key,
                                         List<EmbeddedOpeningBook.Entry> entries,
                                         boolean comma) {
        sb.append(indent).append('"').append(key).append("\": [\n");
        for (int i = 0; i < entries.size(); i++) {
            EmbeddedOpeningBook.Entry e = entries.get(i);
            sb.append(indent).append("  [");
            appendQuoted(sb, EmbeddedOpeningBook.toZobristHex(e.getZobrist()));
            sb.append(',');
            appendQuoted(sb, e.getUci());
            sb.append(',').append(e.getPolyMove())
                    .append(',').append(e.getCount())
                    .append(',').append(e.getWhiteWins())
                    .append(',').append(e.getDraws())
                    .append(',').append(e.getBlackWins())
                    .append(',').append(e.getEloSum())
                    .append(',').append(e.getEloCount())
                    .append(']');
            if (i + 1 < entries.size()) {
                sb.append(',');
            }
            sb.append('\n');
        }
        sb.append(indent).append(']');
        if (comma) {
            sb.append(',');
        }
        sb.append('\n');
    }

    private static void appendStrField(StringBuilder sb, String indent, String k, String v, boolean comma) {
        sb.append(indent).append('"').append(k).append("\": ");
        appendQuoted(sb, v == null ? "" : v);
        if (comma) {
            sb.append(',');
        }
        sb.append('\n');
    }

    private static void appendIntField(StringBuilder sb, String indent, String k, int v, boolean comma) {
        sb.append(indent).append('"').append(k).append("\": ").append(v);
        if (comma) {
            sb.append(',');
        }
        sb.append('\n');
    }

    private static void appendDoubleField(StringBuilder sb, String indent, String k, double v, boolean comma) {
        sb.append(indent).append('"').append(k).append("\": ")
                .append(String.format(Locale.ROOT, "%.2f", v));
        if (comma) {
            sb.append(',');
        }
        sb.append('\n');
    }

    private static void appendStrArray(StringBuilder sb, String indent, String k, List<String> vals, boolean comma) {
        sb.append(indent).append('"').append(k).append("\": [");
        for (int i = 0; i < vals.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            appendQuoted(sb, vals.get(i));
        }
        sb.append(']');
        if (comma) {
            sb.append(',');
        }
        sb.append('\n');
    }

    private static void appendQuoted(StringBuilder sb, String s) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        sb.append('"');
    }

    private static PlayerReport.ColorStats readColorStats(Map<String, Object> m) {
        return new PlayerReport.ColorStats(
                getInt(m, "games", 0),
                getInt(m, "decidedGames", 0),
                getInt(m, "wins", 0),
                getInt(m, "draws", 0),
                getInt(m, "losses", 0),
                getInt(m, "avgOppElo", 0),
                getInt(m, "ratedGames", 0),
                getInt(m, "perfRating", 0),
                parseEnum(PlayerReport.PerfBound.class,
                        getString(m, "perfBound", "NONE"),
                        PlayerReport.PerfBound.NONE)
        );
    }

    private static List<PlayerReport.RatingBucket> readRatingBuckets(Object obj) throws IOException {
        List<Object> arr = asArray(obj);
        ArrayList<PlayerReport.RatingBucket> out = new ArrayList<>(arr.size());
        for (Object item : arr) {
            Map<String, Object> m = asObject(item, "ratingCategories[]");
            out.add(new PlayerReport.RatingBucket(
                    getString(m, "label", ""),
                    getInt(m, "minElo", 0),
                    getInt(m, "maxElo", 0),
                    parseEnum(PlayerReport.BucketKind.class,
                            getString(m, "kind", "RANGE"),
                            PlayerReport.BucketKind.RANGE),
                    getInt(m, "games", 0),
                    getInt(m, "wins", 0),
                    getInt(m, "draws", 0),
                    getInt(m, "losses", 0)
            ));
        }
        return out;
    }

    private static List<PlayerReport.EloPoint> readEloHistory(Object obj) throws IOException {
        List<Object> arr = asArray(obj);
        ArrayList<PlayerReport.EloPoint> out = new ArrayList<>(arr.size());
        for (Object item : arr) {
            Map<String, Object> m = asObject(item, "eloHistory[]");
            out.add(new PlayerReport.EloPoint(
                    getString(m, "period", ""),
                    getInt(m, "min", 0),
                    getInt(m, "avg", 0),
                    getInt(m, "max", 0),
                    getInt(m, "end", 0),
                    getInt(m, "games", 0)
            ));
        }
        return out;
    }

    private static List<PlayerReport.RecentGame> readRecentGames(Object obj) throws IOException {
        List<Object> arr = asArray(obj);
        ArrayList<PlayerReport.RecentGame> out = new ArrayList<>(arr.size());
        for (Object item : arr) {
            Map<String, Object> m = asObject(item, "recentForm[]");
            out.add(new PlayerReport.RecentGame(
                    getString(m, "date", ""),
                    parseEnum(PlayerSide.class, getString(m, "color", "WHITE"), PlayerSide.WHITE),
                    getString(m, "opponent", ""),
                    getInt(m, "oppElo", 0),
                    getString(m, "eco", ""),
                    parseEnum(PlayerReport.GameOutcome.class,
                            getString(m, "outcome", "DRAW"),
                            PlayerReport.GameOutcome.DRAW),
                    getString(m, "event", "")
            ));
        }
        return out;
    }

    private static List<PlayerReport.OpponentStat> readTopOpponents(Object obj) throws IOException {
        List<Object> arr = asArray(obj);
        ArrayList<PlayerReport.OpponentStat> out = new ArrayList<>(arr.size());
        for (Object item : arr) {
            Map<String, Object> m = asObject(item, "topOpponents[]");
            out.add(new PlayerReport.OpponentStat(
                    getString(m, "name", ""),
                    getInt(m, "games", 0),
                    getInt(m, "wins", 0),
                    getInt(m, "draws", 0),
                    getInt(m, "losses", 0)
            ));
        }
        return out;
    }

    private static List<PlayerReport.MoveShare> readMoveShares(Object obj) throws IOException {
        List<Object> arr = asArray(obj);
        ArrayList<PlayerReport.MoveShare> out = new ArrayList<>(arr.size());
        for (Object item : arr) {
            Map<String, Object> m = asObject(item, "moveShare[]");
            out.add(new PlayerReport.MoveShare(
                    getString(m, "san", ""),
                    getInt(m, "games", 0)
            ));
        }
        return out;
    }

    private static List<PlayerReport.OpeningStat> readOpeningList(Object obj) throws IOException {
        List<Object> arr = asArray(obj);
        ArrayList<PlayerReport.OpeningStat> out = new ArrayList<>(arr.size());
        for (Object item : arr) {
            Map<String, Object> m = asObject(item, "openings[]");
            out.add(new PlayerReport.OpeningStat(
                    getString(m, "eco", ""),
                    getString(m, "family", ""),
                    getString(m, "name", ""),
                    getString(m, "moves", ""),
                    getInt(m, "games", 0),
                    getInt(m, "wins", 0),
                    getInt(m, "draws", 0),
                    getInt(m, "losses", 0),
                    getInt(m, "avgOppElo", 0),
                    getInt(m, "ratedGames", 0),
                    getInt(m, "perfRating", 0),
                    parseEnum(PlayerReport.PerfBound.class,
                            getString(m, "perfBound", "NONE"),
                            PlayerReport.PerfBound.NONE)
            ));
        }
        return out;
    }

    private static EmbeddedOpeningBook readEmbeddedBook(Object obj, int maxPlies) throws IOException {
        List<Object> arr = asArray(obj);
        ArrayList<EmbeddedOpeningBook.Entry> entries = new ArrayList<>(arr.size());
        for (Object item : arr) {
            List<Object> tuple = asArray(item);
            if (tuple.size() < BOOK_TUPLE_SIZE) {
                throw new IOException("Invalid embedded book tuple length: " + tuple.size());
            }
            long zobrist = EmbeddedOpeningBook.parseZobristHex(String.valueOf(tuple.get(0)));
            String uci = String.valueOf(tuple.get(1));
            int polyMove = toInt(tuple.get(2), 0);
            int count = toInt(tuple.get(3), 0);
            int wWins = toInt(tuple.get(4), 0);
            int draws = toInt(tuple.get(5), 0);
            int bWins = toInt(tuple.get(6), 0);
            long eloSum = toLong(tuple.get(7), 0L);
            int eloCount = toInt(tuple.get(8), 0);
            entries.add(new EmbeddedOpeningBook.Entry(
                    zobrist, polyMove, uci, count, wWins, draws, bWins, eloSum, eloCount
            ));
        }
        return new EmbeddedOpeningBook(maxPlies, entries);
    }

    private static List<String> readStringList(Object obj) {
        List<Object> arr = asArray(obj);
        ArrayList<String> out = new ArrayList<>(arr.size());
        for (Object o : arr) {
            if (o != null) {
                out.add(String.valueOf(o));
            }
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asObject(Object obj, String label) throws IOException {
        if (obj instanceof Map<?, ?> m) {
            return (Map<String, Object>) m;
        }
        throw new IOException("Expected JSON object for " + label);
    }

    @SuppressWarnings("unchecked")
    private static List<Object> asArray(Object obj) {
        if (obj instanceof List<?> list) {
            return (List<Object>) list;
        }
        return List.of();
    }

    private static String getString(Map<String, Object> m, String key, String fallback) {
        Object v = m.get(key);
        return (v != null) ? String.valueOf(v) : fallback;
    }

    private static int getInt(Map<String, Object> m, String key, int fallback) {
        return toInt(m.get(key), fallback);
    }

    private static double getDouble(Map<String, Object> m, String key, double fallback) {
        Object v = m.get(key);
        if (v instanceof Number n) {
            return n.doubleValue();
        }
        return fallback;
    }

    private static int toInt(Object v, int fallback) {
        if (v instanceof Number n) {
            return n.intValue();
        }
        return fallback;
    }

    private static long toLong(Object v, long fallback) {
        if (v instanceof Number n) {
            return n.longValue();
        }
        return fallback;
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String val, E fallback) {
        try {
            return Enum.valueOf(type, val);
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    // Minimal strict RFC 8259 recursive-descent JSON parser.
    private static final class Parser {

        private final String src;
        private final int len;
        private int pos;

        Parser(String src) {
            this.src = src;
            this.len = src.length();
        }

        Object parseRoot() throws IOException {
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
                expectLiteral("true");
                return Boolean.TRUE;
            }
            if (c == 'f') {
                expectLiteral("false");
                return Boolean.FALSE;
            }
            if (c == 'n') {
                expectLiteral("null");
                return null;
            }
            if (c == '-' || (c >= '0' && c <= '9')) {
                return parseNumber();
            }
            throw new IOException("Unexpected JSON token '" + c + "' at offset " + pos);
        }

        private Map<String, Object> parseObject() throws IOException {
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
        }

        private List<Object> parseArray() throws IOException {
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
        }

        private String parseString() throws IOException {
            pos++; // opening '"'
            StringBuilder sb = new StringBuilder();
            while (pos < len) {
                char c = src.charAt(pos++);
                if (c == '"') {
                    return sb.toString();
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
                    case 'u' -> {
                        if (pos + 4 > len) {
                            throw new IOException("Incomplete unicode escape");
                        }
                        String hex = src.substring(pos, pos + 4);
                        pos += 4;
                        sb.append((char) Integer.parseInt(hex, 16));
                    }
                    default -> throw new IOException("Invalid JSON escape \\" + esc);
                }
            }
            throw new IOException("Unterminated JSON string");
        }

        private Number parseNumber() throws IOException {
            int start = pos;
            boolean isFloat = false;
            if (src.charAt(pos) == '-') {
                pos++;
            }
            while (pos < len && isDigit(src.charAt(pos))) {
                pos++;
            }
            if (pos < len && src.charAt(pos) == '.') {
                isFloat = true;
                pos++;
                while (pos < len && isDigit(src.charAt(pos))) {
                    pos++;
                }
            }
            if (pos < len && (src.charAt(pos) == 'e' || src.charAt(pos) == 'E')) {
                isFloat = true;
                pos++;
                if (pos < len && (src.charAt(pos) == '+' || src.charAt(pos) == '-')) {
                    pos++;
                }
                while (pos < len && isDigit(src.charAt(pos))) {
                    pos++;
                }
            }
            String token = src.substring(start, pos);
            try {
                if (isFloat) {
                    return Double.parseDouble(token);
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
    }
}
