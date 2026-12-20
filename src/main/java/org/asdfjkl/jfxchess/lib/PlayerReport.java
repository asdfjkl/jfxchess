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

import java.util.Collections;
import java.util.List;
import java.util.Objects;

// Immutable self-contained Player Report including statistics and embedded opening books.
public final class PlayerReport {

    public static final String JSON_FORMAT_ID = "jfxchess-player-report";
    public static final int JSON_SCHEMA_VERSION = 1;
    public static final double PERCENT_SCALE = 100.0;
    public static final double DRAW_POINTS = 0.5;

    public enum ActivityStatus {
        ACTIVE,
        INACTIVE,
        UNKNOWN
    }

    public enum GameOutcome {
        WIN,
        DRAW,
        LOSS
    }

    public enum PerfBound {
        EXACT,
        UPPER_PLUS_800,
        LOWER_MINUS_800,
        NONE
    }

    public enum BucketKind {
        RANGE,
        UNRATED
    }

    public enum OpeningGrouping {
        FAMILY,
        VARIATION
    }

    public static final class ColorStats {

        private final int games;
        private final int decidedGames;
        private final int wins;
        private final int draws;
        private final int losses;
        private final int avgOppElo;
        private final int ratedGames;
        private final int perfRating;
        private final PerfBound perfBound;

        public ColorStats(int games,
                          int decidedGames,
                          int wins,
                          int draws,
                          int losses,
                          int avgOppElo,
                          int ratedGames,
                          int perfRating,
                          PerfBound perfBound) {
            this.games = games;
            this.decidedGames = decidedGames;
            this.wins = wins;
            this.draws = draws;
            this.losses = losses;
            this.avgOppElo = avgOppElo;
            this.ratedGames = ratedGames;
            this.perfRating = perfRating;
            this.perfBound = Objects.requireNonNull(perfBound, "perfBound");
        }

        public int getGames() {
            return games;
        }

        public int getDecidedGames() {
            return decidedGames;
        }

        public int getWins() {
            return wins;
        }

        public int getDraws() {
            return draws;
        }

        public int getLosses() {
            return losses;
        }

        public int getAvgOppElo() {
            return avgOppElo;
        }

        public int getRatedGames() {
            return ratedGames;
        }

        public int getPerfRating() {
            return perfRating;
        }

        public PerfBound getPerfBound() {
            return perfBound;
        }

        public double getScorePct() {
            return computeScorePct(wins, draws, decidedGames);
        }

        public int getWinPct() {
            return computeRoundedPct(wins, decidedGames);
        }

        public int getLossPct() {
            return computeRoundedPct(losses, decidedGames);
        }

        public int getDrawPct() {
            if (decidedGames <= 0) {
                return 0;
            }
            return Math.max(0, 100 - getWinPct() - getLossPct());
        }
    }

    public static final class RatingBucket {

        private final String label;
        private final int minElo;
        private final int maxElo;
        private final BucketKind kind;
        private final int games;
        private final int wins;
        private final int draws;
        private final int losses;

        public RatingBucket(String label,
                            int minElo,
                            int maxElo,
                            BucketKind kind,
                            int games,
                            int wins,
                            int draws,
                            int losses) {
            this.label = Objects.requireNonNull(label, "label");
            this.minElo = minElo;
            this.maxElo = maxElo;
            this.kind = Objects.requireNonNull(kind, "kind");
            this.games = games;
            this.wins = wins;
            this.draws = draws;
            this.losses = losses;
        }

        public String getLabel() {
            return label;
        }

        public int getMinElo() {
            return minElo;
        }

        public int getMaxElo() {
            return maxElo;
        }

        public BucketKind getKind() {
            return kind;
        }

        public int getGames() {
            return games;
        }

        public int getWins() {
            return wins;
        }

        public int getDraws() {
            return draws;
        }

        public int getLosses() {
            return losses;
        }

        public int getDecidedGames() {
            return wins + draws + losses;
        }

        public double getScorePct() {
            return computeScorePct(wins, draws, getDecidedGames());
        }
    }

    public static final class EloPoint {

        private final String period;
        private final int minElo;
        private final int avgElo;
        private final int maxElo;
        private final int endElo;
        private final int games;

        public EloPoint(String period,
                        int minElo,
                        int avgElo,
                        int maxElo,
                        int endElo,
                        int games) {
            this.period = Objects.requireNonNull(period, "period");
            this.minElo = minElo;
            this.avgElo = avgElo;
            this.maxElo = maxElo;
            this.endElo = endElo;
            this.games = games;
        }

        public String getPeriod() {
            return period;
        }

        public int getMinElo() {
            return minElo;
        }

        public int getAvgElo() {
            return avgElo;
        }

        public int getMaxElo() {
            return maxElo;
        }

        public int getEndElo() {
            return endElo;
        }

        public int getGames() {
            return games;
        }
    }

    public static final class RecentGame {

        private final String date;
        private final PlayerSide color;
        private final String opponent;
        private final int oppElo;
        private final String eco;
        private final GameOutcome outcome;
        private final String event;

        public RecentGame(String date,
                          PlayerSide color,
                          String opponent,
                          int oppElo,
                          String eco,
                          GameOutcome outcome,
                          String event) {
            this.date = safeString(date);
            this.color = Objects.requireNonNull(color, "color");
            this.opponent = safeString(opponent);
            this.oppElo = oppElo;
            this.eco = safeString(eco);
            this.outcome = Objects.requireNonNull(outcome, "outcome");
            this.event = safeString(event);
        }

        public String getDate() {
            return date;
        }

        public PlayerSide getColor() {
            return color;
        }

        public String getOpponent() {
            return opponent;
        }

        public int getOppElo() {
            return oppElo;
        }

        public String getEco() {
            return eco;
        }

        public GameOutcome getOutcome() {
            return outcome;
        }

        public String getEvent() {
            return event;
        }
    }

    public static final class MoveShare {

        private final String san;
        private final int games;

        public MoveShare(String san, int games) {
            this.san = safeString(san);
            this.games = games;
        }

        public String getSan() {
            return san;
        }

        public int getGames() {
            return games;
        }
    }

    public static final class OpeningStat {

        private final String eco;
        private final String family;
        private final String name;
        private final String moves;
        private final int games;
        private final int wins;
        private final int draws;
        private final int losses;
        private final int avgOppElo;
        private final int ratedGames;
        private final int perfRating;
        private final PerfBound perfBound;

        public OpeningStat(String eco,
                           String family,
                           String name,
                           String moves,
                           int games,
                           int wins,
                           int draws,
                           int losses,
                           int avgOppElo,
                           int ratedGames,
                           int perfRating,
                           PerfBound perfBound) {
            this.eco = safeString(eco);
            this.family = safeString(family);
            this.name = safeString(name);
            this.moves = safeString(moves);
            this.games = games;
            this.wins = wins;
            this.draws = draws;
            this.losses = losses;
            this.avgOppElo = avgOppElo;
            this.ratedGames = ratedGames;
            this.perfRating = perfRating;
            this.perfBound = Objects.requireNonNull(perfBound, "perfBound");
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

        public int getGames() {
            return games;
        }

        public int getWins() {
            return wins;
        }

        public int getDraws() {
            return draws;
        }

        public int getLosses() {
            return losses;
        }

        public int getDecidedGames() {
            return wins + draws + losses;
        }

        public int getAvgOppElo() {
            return avgOppElo;
        }

        public int getRatedGames() {
            return ratedGames;
        }

        public int getPerfRating() {
            return perfRating;
        }

        public PerfBound getPerfBound() {
            return perfBound;
        }

        public double getScorePct() {
            return computeScorePct(wins, draws, getDecidedGames());
        }
    }

    public static final class OpponentStat {

        private final String name;
        private final int games;
        private final int wins;
        private final int draws;
        private final int losses;

        public OpponentStat(String name, int games, int wins, int draws, int losses) {
            this.name = safeString(name);
            this.games = games;
            this.wins = wins;
            this.draws = draws;
            this.losses = losses;
        }

        public String getName() {
            return name;
        }

        public int getGames() {
            return games;
        }

        public int getWins() {
            return wins;
        }

        public int getDraws() {
            return draws;
        }

        public int getLosses() {
            return losses;
        }

        public int getDecidedGames() {
            return wins + draws + losses;
        }

        public double getScorePct() {
            return computeScorePct(wins, draws, getDecidedGames());
        }
    }

    public static final class StyleStats {

        private final double avgMoves;
        private final int gamesWithMoves;
        private final double drawPct;
        private final double whiteDecisivePct;
        private final double blackDecisivePct;

        public StyleStats(double avgMoves,
                          int gamesWithMoves,
                          double drawPct,
                          double whiteDecisivePct,
                          double blackDecisivePct) {
            this.avgMoves = avgMoves;
            this.gamesWithMoves = gamesWithMoves;
            this.drawPct = drawPct;
            this.whiteDecisivePct = whiteDecisivePct;
            this.blackDecisivePct = blackDecisivePct;
        }

        public double getAvgMoves() {
            return avgMoves;
        }

        public int getGamesWithMoves() {
            return gamesWithMoves;
        }

        public double getDrawPct() {
            return drawPct;
        }

        public double getWhiteDecisivePct() {
            return whiteDecisivePct;
        }

        public double getBlackDecisivePct() {
            return blackDecisivePct;
        }
    }

    private final String generatedAt;
    private final String sourceDbName;
    private final String sourceDbFormat;
    private final int bookMaxPlies;

    private final String playerName;
    private final List<String> aliases;
    private final String title;
    private final String country;
    private final String fideId;
    private final ActivityStatus activityStatus;
    private final int lastGameYear;

    private final int totalGames;
    private final int decidedGames;
    private final int unfinishedGames;
    private final int wins;
    private final int draws;
    private final int losses;
    private final int firstElo;
    private final int firstEloYear;
    private final int latestElo;
    private final int latestEloYear;
    private final int peakElo;
    private final int peakEloYear;
    private final String firstGameDate;
    private final String lastGameDate;
    private final int avgOppElo;
    private final int ratedOppGames;
    private final int perfRating;
    private final PerfBound perfBound;

    private final ColorStats whiteStats;
    private final ColorStats blackStats;
    private final List<RatingBucket> ratingBuckets;
    private final List<EloPoint> eloHistory;
    private final List<RecentGame> recentGames;
    private final List<MoveShare> whiteFirstMoves;
    private final List<MoveShare> blackVsE4;
    private final List<MoveShare> blackVsD4;
    private final List<OpeningStat> whiteFamilies;
    private final List<OpeningStat> whiteVariations;
    private final List<OpeningStat> blackFamilies;
    private final List<OpeningStat> blackVariations;
    private final StyleStats styleStats;
    private final List<OpponentStat> topOpponents;
    private final EmbeddedOpeningBook whiteBook;
    private final EmbeddedOpeningBook blackBook;

    public PlayerReport(String generatedAt,
                        String sourceDbName,
                        String sourceDbFormat,
                        int bookMaxPlies,
                        String playerName,
                        List<String> aliases,
                        String title,
                        String country,
                        String fideId,
                        ActivityStatus activityStatus,
                        int lastGameYear,
                        int totalGames,
                        int decidedGames,
                        int unfinishedGames,
                        int wins,
                        int draws,
                        int losses,
                        int firstElo,
                        int firstEloYear,
                        int latestElo,
                        int latestEloYear,
                        int peakElo,
                        int peakEloYear,
                        String firstGameDate,
                        String lastGameDate,
                        int avgOppElo,
                        int ratedOppGames,
                        int perfRating,
                        PerfBound perfBound,
                        ColorStats whiteStats,
                        ColorStats blackStats,
                        List<RatingBucket> ratingBuckets,
                        List<EloPoint> eloHistory,
                        List<RecentGame> recentGames,
                        List<MoveShare> whiteFirstMoves,
                        List<MoveShare> blackVsE4,
                        List<MoveShare> blackVsD4,
                        List<OpeningStat> whiteFamilies,
                        List<OpeningStat> whiteVariations,
                        List<OpeningStat> blackFamilies,
                        List<OpeningStat> blackVariations,
                        StyleStats styleStats,
                        List<OpponentStat> topOpponents,
                        EmbeddedOpeningBook whiteBook,
                        EmbeddedOpeningBook blackBook) {
        this.generatedAt = safeString(generatedAt);
        this.sourceDbName = safeString(sourceDbName);
        this.sourceDbFormat = safeString(sourceDbFormat);
        this.bookMaxPlies = bookMaxPlies;
        this.playerName = safeString(playerName);
        this.aliases = Collections.unmodifiableList(Objects.requireNonNull(aliases, "aliases"));
        this.title = safeString(title);
        this.country = safeString(country);
        this.fideId = safeString(fideId);
        this.activityStatus = Objects.requireNonNull(activityStatus, "activityStatus");
        this.lastGameYear = lastGameYear;
        this.totalGames = totalGames;
        this.decidedGames = decidedGames;
        this.unfinishedGames = unfinishedGames;
        this.wins = wins;
        this.draws = draws;
        this.losses = losses;
        this.firstElo = firstElo;
        this.firstEloYear = firstEloYear;
        this.latestElo = latestElo;
        this.latestEloYear = latestEloYear;
        this.peakElo = peakElo;
        this.peakEloYear = peakEloYear;
        this.firstGameDate = safeString(firstGameDate);
        this.lastGameDate = safeString(lastGameDate);
        this.avgOppElo = avgOppElo;
        this.ratedOppGames = ratedOppGames;
        this.perfRating = perfRating;
        this.perfBound = Objects.requireNonNull(perfBound, "perfBound");
        this.whiteStats = Objects.requireNonNull(whiteStats, "whiteStats");
        this.blackStats = Objects.requireNonNull(blackStats, "blackStats");
        this.ratingBuckets = Collections.unmodifiableList(ratingBuckets);
        this.eloHistory = Collections.unmodifiableList(eloHistory);
        this.recentGames = Collections.unmodifiableList(recentGames);
        this.whiteFirstMoves = Collections.unmodifiableList(whiteFirstMoves);
        this.blackVsE4 = Collections.unmodifiableList(blackVsE4);
        this.blackVsD4 = Collections.unmodifiableList(blackVsD4);
        this.whiteFamilies = Collections.unmodifiableList(whiteFamilies);
        this.whiteVariations = Collections.unmodifiableList(whiteVariations);
        this.blackFamilies = Collections.unmodifiableList(blackFamilies);
        this.blackVariations = Collections.unmodifiableList(blackVariations);
        this.styleStats = Objects.requireNonNull(styleStats, "styleStats");
        this.topOpponents = Collections.unmodifiableList(topOpponents);
        this.whiteBook = Objects.requireNonNull(whiteBook, "whiteBook");
        this.blackBook = Objects.requireNonNull(blackBook, "blackBook");
    }

    public String getGeneratedAt() {
        return generatedAt;
    }

    public String getSourceDbName() {
        return sourceDbName;
    }

    public String getSourceDbFormat() {
        return sourceDbFormat;
    }

    public int getBookMaxPlies() {
        return bookMaxPlies;
    }

    public String getPlayerName() {
        return playerName;
    }

    public List<String> getAliases() {
        return aliases;
    }

    public String getTitle() {
        return title;
    }

    public String getCountry() {
        return country;
    }

    public String getFideId() {
        return fideId;
    }

    public ActivityStatus getActivityStatus() {
        return activityStatus;
    }

    public int getLastGameYear() {
        return lastGameYear;
    }

    public int getTotalGames() {
        return totalGames;
    }

    public int getDecidedGames() {
        return decidedGames;
    }

    public int getUnfinishedGames() {
        return unfinishedGames;
    }

    public int getWins() {
        return wins;
    }

    public int getDraws() {
        return draws;
    }

    public int getLosses() {
        return losses;
    }

    public double getScorePct() {
        return computeScorePct(wins, draws, decidedGames);
    }

    public int getFirstElo() {
        return firstElo;
    }

    public int getFirstEloYear() {
        return firstEloYear;
    }

    public int getLatestElo() {
        return latestElo;
    }

    public int getLatestEloYear() {
        return latestEloYear;
    }

    public int getPeakElo() {
        return peakElo;
    }

    public int getPeakEloYear() {
        return peakEloYear;
    }

    public String getFirstGameDate() {
        return firstGameDate;
    }

    public String getLastGameDate() {
        return lastGameDate;
    }

    public int getAvgOppElo() {
        return avgOppElo;
    }

    public int getRatedOppGames() {
        return ratedOppGames;
    }

    public int getPerfRating() {
        return perfRating;
    }

    public PerfBound getPerfBound() {
        return perfBound;
    }

    public ColorStats getWhiteStats() {
        return whiteStats;
    }

    public ColorStats getBlackStats() {
        return blackStats;
    }

    public ColorStats getColorStats(PlayerSide side) {
        return (side == PlayerSide.WHITE) ? whiteStats : blackStats;
    }

    public List<RatingBucket> getRatingBuckets() {
        return ratingBuckets;
    }

    public List<EloPoint> getEloHistory() {
        return eloHistory;
    }

    public List<RecentGame> getRecentGames() {
        return recentGames;
    }

    public List<MoveShare> getWhiteFirstMoves() {
        return whiteFirstMoves;
    }

    public List<MoveShare> getBlackVsE4() {
        return blackVsE4;
    }

    public List<MoveShare> getBlackVsD4() {
        return blackVsD4;
    }

    public List<OpeningStat> getOpenings(PlayerSide side, OpeningGrouping grouping) {
        if (side == PlayerSide.WHITE) {
            return (grouping == OpeningGrouping.FAMILY) ? whiteFamilies : whiteVariations;
        }
        return (grouping == OpeningGrouping.FAMILY) ? blackFamilies : blackVariations;
    }

    public StyleStats getStyleStats() {
        return styleStats;
    }

    public List<OpponentStat> getTopOpponents() {
        return topOpponents;
    }

    public EmbeddedOpeningBook getWhiteBook() {
        return whiteBook;
    }

    public EmbeddedOpeningBook getBlackBook() {
        return blackBook;
    }

    public EmbeddedOpeningBook getBook(PlayerSide side) {
        return (side == PlayerSide.WHITE) ? whiteBook : blackBook;
    }

    public static String formatPerf(int perf, PerfBound bound) {
        if (bound == PerfBound.NONE || perf <= 0) {
            return "--";
        }
        if (bound == PerfBound.UPPER_PLUS_800) {
            return perf + "+";
        }
        if (bound == PerfBound.LOWER_MINUS_800) {
            return "<" + perf;
        }
        return Integer.toString(perf);
    }

    static double computeScorePct(int wins, int draws, int decided) {
        if (decided <= 0) {
            return 0.0;
        }
        return ((wins + (DRAW_POINTS * draws)) / decided) * PERCENT_SCALE;
    }

    static int computeRoundedPct(int part, int total) {
        if (total <= 0) {
            return 0;
        }
        int rounded = (int) Math.round((part * PERCENT_SCALE) / total);
        return Math.max(0, Math.min(100, rounded));
    }

    private static String safeString(String s) {
        return (s != null) ? s : "";
    }
}
