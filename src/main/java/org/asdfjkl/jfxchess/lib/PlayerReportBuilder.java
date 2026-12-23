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
import java.nio.file.Path;
import java.time.Instant;
import java.time.Year;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

// Computes a self-contained PlayerReport (stats + embedded books) from any ChessDatabase.
public final class PlayerReportBuilder {

    public static final int ACTIVE_YEAR_WINDOW = 2;
    public static final int RECENT_GAME_LIMIT = 20;
    public static final int TOP_OPPONENT_LIMIT = 10;
    private static final int ECO_SCAN_MAX_PLIES = 30;
    private static final int FIDE_EXTREME_DP = 800;
    private static final double FIDE_LOG_SCALE = 400.0;
    private static final int MONTHLY_SPAN_MAX_YEARS = 3;
    private static final int DATE_MONTH_SHIFT = 5;
    private static final int MONTH_MASK = 0x0F;
    private static final int DAY_MASK = 0x1F;
    private static final double HALF_MOVE_DIVISOR = 2.0;

    private static final String UNCLASSIFIED_OPENING = "Unclassified / Other";

    // Standard 8 FIDE-aligned rating brackets plus Unrated.
    private static final int[] BUCKET_MIN = {0, 1600, 1800, 2000, 2200, 2400, 2600, 2700};
    private static final int[] BUCKET_MAX = {1599, 1799, 1999, 2199, 2399, 2599, 2699, 9999};
    private static final String[] BUCKET_LABELS = {
            "< 1600", "1600-1799", "1800-1999", "2000-2199",
            "2200-2399", "2400-2599", "2600-2699", "2700+"
    };

    private static final class ScoreAcc {
        int games;
        int wins;
        int draws;
        int losses;
        long oppEloSum;
        int ratedGames;
        long ratedDecidedOppSum;
        double ratedScore;
        int ratedDecided;

        void add(int oppElo, PlayerReport.GameOutcome outcome) {
            games++;
            if (oppElo > 0) {
                oppEloSum += oppElo;
                ratedGames++;
            }
            if (outcome == null) {
                return;
            }
            double pts = 0.0;
            if (outcome == PlayerReport.GameOutcome.WIN) {
                wins++;
                pts = 1.0;
            } else if (outcome == PlayerReport.GameOutcome.DRAW) {
                draws++;
                pts = 0.5;
            } else {
                losses++;
            }
            if (oppElo > 0) {
                ratedDecided++;
                ratedDecidedOppSum += oppElo;
                ratedScore += pts;
            }
        }

        int avgOppElo() {
            return (ratedGames > 0) ? (int) Math.round((double) oppEloSum / ratedGames) : 0;
        }

        double avgRatedDecidedOpp() {
            return (ratedDecided > 0) ? ((double) ratedDecidedOppSum / ratedDecided) : 0.0;
        }

        PlayerReport.PerfBound perfBound() {
            return computePerfBound(ratedScore, ratedDecided);
        }

        int perfRating() {
            if (ratedDecided <= 0) {
                return 0;
            }
            return computeFidePerf(ratedScore, ratedDecided, avgRatedDecidedOpp());
        }
    }

    private static final class OpeningAcc {
        final String eco;
        final String family;
        final String name;
        final String moves;
        final ScoreAcc score = new ScoreAcc();

        OpeningAcc(String eco, String family, String name, String moves) {
            this.eco = eco;
            this.family = family;
            this.name = name;
            this.moves = moves;
        }
    }

    private static final class EloSample {
        final int packedDate;
        final int year;
        final int month;
        final int seq;
        final int elo;

        EloSample(int packedDate, int year, int month, int seq, int elo) {
            this.packedDate = packedDate;
            this.year = year;
            this.month = month;
            this.seq = seq;
            this.elo = elo;
        }
    }

    private static final class GameEntry {
        final int packedDate;
        final int roundNum;
        final int seq;
        final PlayerReport.RecentGame recent;

        GameEntry(int packedDate, int roundNum, int seq, PlayerReport.RecentGame recent) {
            this.packedDate = packedDate;
            this.roundNum = roundNum;
            this.seq = seq;
            this.recent = recent;
        }
    }

    private static final class PeriodAcc {
        int min = Integer.MAX_VALUE;
        int max = 0;
        long sum = 0;
        int games = 0;
        int endElo = 0;
        int endDate = -1;
        int endSeq = -1;

        void add(EloSample s) {
            if (s.elo < min) {
                min = s.elo;
            }
            if (s.elo > max) {
                max = s.elo;
            }
            sum += s.elo;
            games++;
            if (s.packedDate > endDate || (s.packedDate == endDate && s.seq >= endSeq)) {
                endDate = s.packedDate;
                endSeq = s.seq;
                endElo = s.elo;
            }
        }
    }

    private PlayerReportBuilder() {
    }

    public static PlayerReport build(ChessDatabase database,
                                     List<PlayerSummary> targets,
                                     int bookMaxPlies,
                                     ProgressListener listener) throws IOException {
        return build(database, targets, bookMaxPlies, Year.now().getValue(), listener);
    }

    // Package-private overload with explicit referenceYear for deterministic tests.
    static PlayerReport build(ChessDatabase database,
                              List<PlayerSummary> targets,
                              int bookMaxPlies,
                              int referenceYear,
                              ProgressListener listener) throws IOException {
        Objects.requireNonNull(database, "database");
        Objects.requireNonNull(targets, "targets");
        if (targets.isEmpty()) {
            throw new IllegalArgumentException("At least one player target is required");
        }

        int effectivePlies = (bookMaxPlies <= 0) ? EmbeddedOpeningBook.DEFAULT_MAX_PLIES : bookMaxPlies;
        List<GameInfo> matchedGames = database.findPlayerGames(targets);
        Set<Integer> targetIds = new HashSet<>();
        Set<String> targetNames = new HashSet<>();
        LinkedHashSet<String> aliasSet = new LinkedHashSet<>();

        for (PlayerSummary target : targets) {
            if (target == null) {
                continue;
            }
            String clean = target.getName().trim();
            if (!clean.isEmpty()) {
                aliasSet.add(clean);
            }
            // Match findPlayerGames(): only name-only targets fall back to name matching.
            if (target.getPlayerId() >= 0) {
                targetIds.add(target.getPlayerId());
            } else if (!clean.isEmpty()) {
                targetNames.add(clean);
            }
        }

        String primaryName = aliasSet.isEmpty() ? "" : aliasSet.iterator().next();
        EcoClassifier ecoClassifier = EcoClassifier.getInstance();

        BuildState state = new BuildState(effectivePlies);
        database.forEachGame(matchedGames, (info, game) -> {
            processGame(info, game, targetIds, targetNames, ecoClassifier, state);
        }, listener);

        if (listener != null && listener.isCancelled()) {
            return null;
        }

        return finalizeReport(database, primaryName, new ArrayList<>(aliasSet),
                effectivePlies, referenceYear, state);
    }

    private static final class BuildState {
        final int bookMaxPlies;
        final ScoreAcc overall = new ScoreAcc();
        final ScoreAcc white = new ScoreAcc();
        final ScoreAcc black = new ScoreAcc();
        final ScoreAcc[] rangeBuckets = new ScoreAcc[BUCKET_LABELS.length];
        final ScoreAcc unratedBucket = new ScoreAcc();

        final Map<String, OpeningAcc> whiteFam = new HashMap<>();
        final Map<String, OpeningAcc> whiteVar = new HashMap<>();
        final Map<String, OpeningAcc> blackFam = new HashMap<>();
        final Map<String, OpeningAcc> blackVar = new HashMap<>();

        final Map<String, Integer> whiteFirst = new HashMap<>();
        final Map<String, Integer> blackVsE4 = new HashMap<>();
        final Map<String, Integer> blackVsD4 = new HashMap<>();
        final Map<String, ScoreAcc> opponents = new HashMap<>();

        final List<EloSample> eloSamples = new ArrayList<>();
        final List<GameEntry> decidedHistory = new ArrayList<>();

        final EmbeddedOpeningBook.Accumulator whiteBook;
        final EmbeddedOpeningBook.Accumulator blackBook;

        final Map<String, Integer> fideIdFreq = new HashMap<>();
        String latestTitle = "";
        int latestTitleDate = -1;
        String latestCountry = "";
        int latestCountryDate = -1;

        int firstPackedDate = Integer.MAX_VALUE;
        String firstDateStr = "";
        int lastPackedDate = 0;
        String lastDateStr = "";
        int lastGameYear = 0;

        long totalPlies = 0L;
        int gamesWithMoves = 0;
        int seq = 0;

        BuildState(int bookMaxPlies) {
            this.bookMaxPlies = bookMaxPlies;
            this.whiteBook = new EmbeddedOpeningBook.Accumulator(bookMaxPlies);
            this.blackBook = new EmbeddedOpeningBook.Accumulator(bookMaxPlies);
            for (int i = 0; i < rangeBuckets.length; i++) {
                rangeBuckets[i] = new ScoreAcc();
            }
        }
    }

    private static void processGame(GameInfo info,
                                    Game game,
                                    Set<Integer> targetIds,
                                    Set<String> targetNames,
                                    EcoClassifier ecoClassifier,
                                    BuildState state) {
        if (info == null || game == null) {
            return;
        }

        boolean asWhite = matchesSide(info, PlayerSide.WHITE, targetIds, targetNames);
        boolean asBlack = matchesSide(info, PlayerSide.BLACK, targetIds, targetNames);
        if (!asWhite && !asBlack) {
            return;
        }

        // If a degenerate game lists the target on both sides, process White side only.
        PlayerSide side = asWhite ? PlayerSide.WHITE : PlayerSide.BLACK;
        int seq = state.seq++;

        String dateStr = resolveDateString(info, game);
        int packedDate = PlayerDirectoryScanner.packDateString(dateStr);
        int year = PlayerDirectoryScanner.extractYear(packedDate);
        int month = (packedDate >>> DATE_MONTH_SHIFT) & MONTH_MASK;

        if (packedDate > 0) {
            if (packedDate < state.firstPackedDate) {
                state.firstPackedDate = packedDate;
                state.firstDateStr = dateStr;
            }
            if (packedDate > state.lastPackedDate) {
                state.lastPackedDate = packedDate;
                state.lastDateStr = dateStr;
            }
            if (year > state.lastGameYear) {
                state.lastGameYear = year;
            }
        }

        int whiteElo = resolveElo(game.getHeader("WhiteElo"), info.getWhiteElo());
        int blackElo = resolveElo(game.getHeader("BlackElo"), info.getBlackElo());
        int playerElo = (side == PlayerSide.WHITE) ? whiteElo : blackElo;
        int oppElo = (side == PlayerSide.WHITE) ? blackElo : whiteElo;

        if (playerElo > 0) {
            state.eloSamples.add(new EloSample(packedDate, year, month, seq, playerElo));
        }

        extractIdentityTags(game, side, packedDate, state);

        int resultCode = resolveResult(info, game);
        PlayerReport.GameOutcome outcome = toOutcome(resultCode, side);

        state.overall.add(oppElo, outcome);
        if (side == PlayerSide.WHITE) {
            state.white.add(oppElo, outcome);
        } else {
            state.black.add(oppElo, outcome);
        }

        recordRatingBucket(oppElo, outcome, state);

        String opponentName = (side == PlayerSide.WHITE) ? info.getBlack() : info.getWhite();
        if (!PlayerDirectoryScanner.isBlankPlayer(opponentName)) {
            state.opponents.computeIfAbsent(opponentName.trim(), k -> new ScoreAcc())
                    .add(oppElo, outcome);
        }

        EcoClassifier.EcoLine matchedEco = scanMainline(
                game, side, resultCode, whiteElo, blackElo, ecoClassifier, state
        );
        if (matchedEco == null) {
            String hdrEco = resolveEcoHeader(info, game);
            matchedEco = ecoClassifier.findByEco(hdrEco);
        }

        recordOpening(side, matchedEco, resolveEcoHeader(info, game), oppElo, outcome,
                ecoClassifier, state);

        if (outcome != null) {
            String ecoOut = (matchedEco != null)
                    ? matchedEco.getEco()
                    : EcoClassifier.normalizeBaseEco(resolveEcoHeader(info, game));
            int roundNum = parsePrimaryRound(info.getRound());
            PlayerReport.RecentGame rg = new PlayerReport.RecentGame(
                    dateStr,
                    side,
                    opponentName == null ? "" : opponentName.trim(),
                    oppElo,
                    ecoOut,
                    outcome,
                    info.getEvent()
            );
            state.decidedHistory.add(new GameEntry(packedDate, roundNum, seq, rg));
        }
    }

    private static EcoClassifier.EcoLine scanMainline(Game game,
                                                      PlayerSide side,
                                                      int resultCode,
                                                      int whiteElo,
                                                      int blackElo,
                                                      EcoClassifier ecoClassifier,
                                                      BuildState state) {
        GameNode node = game.getRootNode();
        if (node == null) {
            return null;
        }

        Board rootBoard = node.getBoard();
        boolean stdStart = (rootBoard != null && rootBoard.isInitialPosition());
        EmbeddedOpeningBook.Accumulator bookAcc =
                (side == PlayerSide.WHITE) ? state.whiteBook : state.blackBook;

        EcoClassifier.EcoLine deepestEco = null;
        String firstWhiteSan = "";
        int ply = 0;

        while (node.hasChild()) {
            GameNode child = node.getVariation(0);
            Move move = child.getMove();
            Board before = node.getBoard();
            Board after = child.getBoard();
            if (before == null || move == null || move.isNullMove) {
                break;
            }
            ply++;

            if (stdStart && ply <= 2) {
                String san = child.getSan();
                if (ply == 1) {
                    firstWhiteSan = san;
                    if (side == PlayerSide.WHITE && !san.isEmpty()) {
                        state.whiteFirst.merge(san, 1, Integer::sum);
                    }
                } else if (ply == 2 && side == PlayerSide.BLACK && !san.isEmpty()) {
                    if ("e4".equals(firstWhiteSan)) {
                        state.blackVsE4.merge(san, 1, Integer::sum);
                    } else if ("d4".equals(firstWhiteSan)) {
                        state.blackVsD4.merge(san, 1, Integer::sum);
                    }
                }
            }

            if (ply <= state.bookMaxPlies) {
                int polyMove = PolyglotExtBuilder.encodePolyMove(before, move);
                if (polyMove >= 0) {
                    int moverElo = (before.turn == CONSTANTS.WHITE) ? whiteElo : blackElo;
                    bookAcc.record(before, before.getZobrist(), polyMove, resultCode, moverElo);
                }
            }

            if (stdStart && ply <= ECO_SCAN_MAX_PLIES && after != null) {
                EcoClassifier.EcoLine hit = ecoClassifier.findByZobrist(after.getZobrist());
                if (hit != null) {
                    deepestEco = hit;
                }
            }

            node = child;
        }

        if (ply > 0) {
            state.totalPlies += ply;
            state.gamesWithMoves++;
        }
        return deepestEco;
    }

    private static void recordOpening(PlayerSide side,
                                      EcoClassifier.EcoLine matched,
                                      String rawEco,
                                      int oppElo,
                                      PlayerReport.GameOutcome outcome,
                                      EcoClassifier ecoClassifier,
                                      BuildState state) {
        Map<String, OpeningAcc> famMap = (side == PlayerSide.WHITE) ? state.whiteFam : state.blackFam;
        Map<String, OpeningAcc> varMap = (side == PlayerSide.WHITE) ? state.whiteVar : state.blackVar;

        String varEco;
        String familyName;
        String varName;
        String varMoves;
        String famEco;
        String famMoves;

        if (matched != null) {
            varEco = matched.getEco();
            familyName = matched.getFamily();
            varName = matched.getName();
            varMoves = matched.getMoves();
            EcoClassifier.EcoLine famLine = ecoClassifier.findFamilyLine(familyName);
            famEco = (famLine != null) ? famLine.getEco() : varEco;
            famMoves = (famLine != null) ? famLine.getMoves() : varMoves;
        } else {
            String baseEco = EcoClassifier.normalizeBaseEco(rawEco);
            varEco = baseEco;
            famEco = baseEco;
            familyName = baseEco.isEmpty() ? UNCLASSIFIED_OPENING : ("ECO " + baseEco);
            varName = familyName;
            varMoves = "";
            famMoves = "";
        }

        OpeningAcc famAcc = famMap.computeIfAbsent(
                familyName, k -> new OpeningAcc(famEco, familyName, familyName, famMoves));
        famAcc.score.add(oppElo, outcome);

        OpeningAcc varAcc = varMap.computeIfAbsent(
                varName, k -> new OpeningAcc(varEco, familyName, varName, varMoves));
        varAcc.score.add(oppElo, outcome);
    }

    private static void extractIdentityTags(Game game,
                                            PlayerSide side,
                                            int packedDate,
                                            BuildState state) {
        String titleTag = (side == PlayerSide.WHITE) ? "WhiteTitle" : "BlackTitle";
        String fideTag = (side == PlayerSide.WHITE) ? "WhiteFideId" : "BlackFideId";
        String countryTag = (side == PlayerSide.WHITE) ? "WhiteCountry" : "BlackCountry";
        String fedTag = (side == PlayerSide.WHITE) ? "WhiteFed" : "BlackFed";

        String title = cleanTag(game.getHeader(titleTag));
        if (!title.isEmpty() && packedDate >= state.latestTitleDate) {
            state.latestTitleDate = packedDate;
            state.latestTitle = title;
        }

        String fide = cleanTag(game.getHeader(fideTag));
        if (isDigitsOnly(fide)) {
            state.fideIdFreq.merge(fide, 1, Integer::sum);
        }

        String country = cleanTag(game.getHeader(countryTag));
        if (country.isEmpty()) {
            country = cleanTag(game.getHeader(fedTag));
        }
        if (!country.isEmpty() && packedDate >= state.latestCountryDate) {
            state.latestCountryDate = packedDate;
            state.latestCountry = country;
        }
    }

    private static void recordRatingBucket(int oppElo,
                                           PlayerReport.GameOutcome outcome,
                                           BuildState state) {
        if (oppElo <= 0) {
            state.unratedBucket.add(0, outcome);
            return;
        }
        for (int i = 0; i < BUCKET_MAX.length; i++) {
            if (oppElo >= BUCKET_MIN[i] && oppElo <= BUCKET_MAX[i]) {
                state.rangeBuckets[i].add(oppElo, outcome);
                return;
            }
        }
        state.rangeBuckets[BUCKET_MAX.length - 1].add(oppElo, outcome);
    }

    private static PlayerReport finalizeReport(ChessDatabase database,
                                               String playerName,
                                               List<String> aliases,
                                               int bookMaxPlies,
                                               int referenceYear,
                                               BuildState state) {
        int decided = state.overall.wins + state.overall.draws + state.overall.losses;
        int unfinished = Math.max(0, state.overall.games - decided);

        PlayerReport.ActivityStatus status = resolveActivity(state.lastGameYear, referenceYear);

        EloSummary eloSummary = computeEloSummary(state.eloSamples);
        List<PlayerReport.EloPoint> eloHistory = buildEloSeries(state.eloSamples);
        List<PlayerReport.RatingBucket> buckets = buildRatingBuckets(state);
        List<PlayerReport.RecentGame> recentGames = buildRecentGames(state.decidedHistory);

        PlayerReport.ColorStats whiteStats = toColorStats(state.white);
        PlayerReport.ColorStats blackStats = toColorStats(state.black);

        double avgMoves = (state.gamesWithMoves > 0)
                ? ((double) state.totalPlies / state.gamesWithMoves) / HALF_MOVE_DIVISOR
                : 0.0;
        double drawPct = (decided > 0)
                ? ((double) state.overall.draws / decided) * PlayerReport.PERCENT_SCALE
                : 0.0;
        double whiteDecisivePct = computeDecisivePct(state.white);
        double blackDecisivePct = computeDecisivePct(state.black);
        PlayerReport.StyleStats styleStats = new PlayerReport.StyleStats(
                avgMoves, state.gamesWithMoves, drawPct, whiteDecisivePct, blackDecisivePct
        );

        String dbName = resolveDbName(database);
        String dbFormat = resolveDbFormat(database);
        String generatedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString();
        String bestFideId = mostFrequentKey(state.fideIdFreq);

        return new PlayerReport(
                generatedAt,
                dbName,
                dbFormat,
                bookMaxPlies,
                playerName,
                aliases,
                state.latestTitle,
                state.latestCountry,
                bestFideId,
                status,
                state.lastGameYear,
                state.overall.games,
                decided,
                unfinished,
                state.overall.wins,
                state.overall.draws,
                state.overall.losses,
                eloSummary.firstElo,
                eloSummary.firstYear,
                eloSummary.latestElo,
                eloSummary.latestYear,
                eloSummary.peakElo,
                eloSummary.peakYear,
                state.firstDateStr,
                state.lastDateStr,
                state.overall.avgOppElo(),
                state.overall.ratedGames,
                state.overall.perfRating(),
                state.overall.perfBound(),
                whiteStats,
                blackStats,
                buckets,
                eloHistory,
                recentGames,
                toMoveShares(state.whiteFirst),
                toMoveShares(state.blackVsE4),
                toMoveShares(state.blackVsD4),
                toOpeningStats(state.whiteFam),
                toOpeningStats(state.whiteVar),
                toOpeningStats(state.blackFam),
                toOpeningStats(state.blackVar),
                styleStats,
                toTopOpponents(state.opponents),
                state.whiteBook.build(),
                state.blackBook.build()
        );
    }

    private static final class EloSummary {
        int firstElo;
        int firstYear;
        int latestElo;
        int latestYear;
        int peakElo;
        int peakYear;
    }

    private static EloSummary computeEloSummary(List<EloSample> samples) {
        EloSummary out = new EloSummary();
        if (samples.isEmpty()) {
            return out;
        }

        int firstDate = Integer.MAX_VALUE;
        int firstSeq = Integer.MAX_VALUE;
        int latestDate = -1;
        int latestSeq = -1;

        for (EloSample s : samples) {
            if (s.elo > out.peakElo || (s.elo == out.peakElo && s.year > out.peakYear)) {
                out.peakElo = s.elo;
                out.peakYear = s.year;
            }
            if (s.packedDate > 0) {
                if (s.packedDate < firstDate || (s.packedDate == firstDate && s.seq < firstSeq)) {
                    firstDate = s.packedDate;
                    firstSeq = s.seq;
                    out.firstElo = s.elo;
                    out.firstYear = s.year;
                }
                if (s.packedDate > latestDate || (s.packedDate == latestDate && s.seq >= latestSeq)) {
                    latestDate = s.packedDate;
                    latestSeq = s.seq;
                    out.latestElo = s.elo;
                    out.latestYear = s.year;
                }
            }
        }

        if (out.latestElo == 0) {
            EloSample first = samples.get(0);
            EloSample last = samples.get(samples.size() - 1);
            out.firstElo = first.elo;
            out.latestElo = last.elo;
        }
        return out;
    }

    private static List<PlayerReport.EloPoint> buildEloSeries(List<EloSample> samples) {
        int minYear = Integer.MAX_VALUE;
        int maxYear = 0;
        boolean hasMonths = false;

        for (EloSample s : samples) {
            if (s.year <= 0) {
                continue;
            }
            if (s.year < minYear) {
                minYear = s.year;
            }
            if (s.year > maxYear) {
                maxYear = s.year;
            }
            if (s.month >= 1 && s.month <= 12) {
                hasMonths = true;
            }
        }

        if (maxYear == 0) {
            return List.of();
        }

        boolean monthly = hasMonths && ((maxYear - minYear) <= MONTHLY_SPAN_MAX_YEARS);
        TreeMap<String, PeriodAcc> byPeriod = new TreeMap<>();

        for (EloSample s : samples) {
            if (s.year <= 0) {
                continue;
            }
            String key;
            if (monthly && s.month >= 1 && s.month <= 12) {
                key = String.format(Locale.ROOT, "%04d-%02d", s.year, s.month);
            } else {
                key = String.format(Locale.ROOT, "%04d", s.year);
            }
            byPeriod.computeIfAbsent(key, k -> new PeriodAcc()).add(s);
        }

        ArrayList<PlayerReport.EloPoint> points = new ArrayList<>(byPeriod.size());
        for (Map.Entry<String, PeriodAcc> me : byPeriod.entrySet()) {
            PeriodAcc acc = me.getValue();
            int avg = (int) Math.round((double) acc.sum / acc.games);
            points.add(new PlayerReport.EloPoint(
                    me.getKey(), acc.min, avg, acc.max, acc.endElo, acc.games
            ));
        }
        return points;
    }

    private static List<PlayerReport.RatingBucket> buildRatingBuckets(BuildState state) {
        int firstNonEmpty = -1;
        int lastNonEmpty = -1;
        for (int i = 0; i < state.rangeBuckets.length; i++) {
            if (state.rangeBuckets[i].games > 0) {
                if (firstNonEmpty < 0) {
                    firstNonEmpty = i;
                }
                lastNonEmpty = i;
            }
        }

        ArrayList<PlayerReport.RatingBucket> out = new ArrayList<>();
        if (firstNonEmpty >= 0) {
            for (int i = firstNonEmpty; i <= lastNonEmpty; i++) {
                ScoreAcc acc = state.rangeBuckets[i];
                out.add(new PlayerReport.RatingBucket(
                        BUCKET_LABELS[i],
                        BUCKET_MIN[i],
                        BUCKET_MAX[i],
                        PlayerReport.BucketKind.RANGE,
                        acc.games,
                        acc.wins,
                        acc.draws,
                        acc.losses
                ));
            }
        }

        if (state.unratedBucket.games > 0) {
            out.add(new PlayerReport.RatingBucket(
                    "Unrated",
                    0,
                    0,
                    PlayerReport.BucketKind.UNRATED,
                    state.unratedBucket.games,
                    state.unratedBucket.wins,
                    state.unratedBucket.draws,
                    state.unratedBucket.losses
            ));
        }
        return out;
    }

    private static List<PlayerReport.RecentGame> buildRecentGames(List<GameEntry> history) {
        if (history.isEmpty()) {
            return List.of();
        }

        ArrayList<GameEntry> sorted = new ArrayList<>(history);
        sorted.sort(Comparator.comparingInt((GameEntry e) -> e.packedDate)
                .thenComparingInt(e -> e.roundNum)
                .thenComparingInt(e -> e.seq));

        int start = Math.max(0, sorted.size() - RECENT_GAME_LIMIT);
        ArrayList<PlayerReport.RecentGame> out = new ArrayList<>(sorted.size() - start);
        for (int i = start; i < sorted.size(); i++) {
            out.add(sorted.get(i).recent);
        }
        return out;
    }

    private static PlayerReport.ColorStats toColorStats(ScoreAcc acc) {
        int decided = acc.wins + acc.draws + acc.losses;
        return new PlayerReport.ColorStats(
                acc.games,
                decided,
                acc.wins,
                acc.draws,
                acc.losses,
                acc.avgOppElo(),
                acc.ratedGames,
                acc.perfRating(),
                acc.perfBound()
        );
    }

    private static List<PlayerReport.MoveShare> toMoveShares(Map<String, Integer> counts) {
        ArrayList<PlayerReport.MoveShare> out = new ArrayList<>(counts.size());
        for (Map.Entry<String, Integer> me : counts.entrySet()) {
            out.add(new PlayerReport.MoveShare(me.getKey(), me.getValue()));
        }
        out.sort(Comparator.comparingInt(PlayerReport.MoveShare::getGames).reversed()
                .thenComparing(PlayerReport.MoveShare::getSan));
        return out;
    }

    private static List<PlayerReport.OpeningStat> toOpeningStats(Map<String, OpeningAcc> map) {
        ArrayList<PlayerReport.OpeningStat> out = new ArrayList<>(map.size());
        for (OpeningAcc oa : map.values()) {
            out.add(new PlayerReport.OpeningStat(
                    oa.eco,
                    oa.family,
                    oa.name,
                    oa.moves,
                    oa.score.games,
                    oa.score.wins,
                    oa.score.draws,
                    oa.score.losses,
                    oa.score.avgOppElo(),
                    oa.score.ratedGames,
                    oa.score.perfRating(),
                    oa.score.perfBound()
            ));
        }
        out.sort(Comparator.comparingInt(PlayerReport.OpeningStat::getGames).reversed()
                .thenComparing(PlayerReport.OpeningStat::getName));
        return out;
    }

    private static List<PlayerReport.OpponentStat> toTopOpponents(Map<String, ScoreAcc> map) {
        ArrayList<PlayerReport.OpponentStat> out = new ArrayList<>(map.size());
        for (Map.Entry<String, ScoreAcc> me : map.entrySet()) {
            ScoreAcc acc = me.getValue();
            out.add(new PlayerReport.OpponentStat(
                    me.getKey(), acc.games, acc.wins, acc.draws, acc.losses
            ));
        }
        out.sort(Comparator.comparingInt(PlayerReport.OpponentStat::getGames).reversed()
                .thenComparing(PlayerReport.OpponentStat::getName, String.CASE_INSENSITIVE_ORDER));
        if (out.size() > TOP_OPPONENT_LIMIT) {
            return new ArrayList<>(out.subList(0, TOP_OPPONENT_LIMIT));
        }
        return out;
    }

    static PlayerReport.PerfBound computePerfBound(double score, int ratedDecided) {
        if (ratedDecided <= 0) {
            return PlayerReport.PerfBound.NONE;
        }
        if (score >= ratedDecided) {
            return PlayerReport.PerfBound.UPPER_PLUS_800;
        }
        if (score <= 0.0) {
            return PlayerReport.PerfBound.LOWER_MINUS_800;
        }
        return PlayerReport.PerfBound.EXACT;
    }

    static int computeFidePerf(double score, int ratedDecided, double avgOppElo) {
        if (ratedDecided <= 0 || avgOppElo <= 0.0) {
            return 0;
        }
        if (score >= ratedDecided) {
            return (int) Math.round(avgOppElo + FIDE_EXTREME_DP);
        }
        if (score <= 0.0) {
            return (int) Math.max(0, Math.round(avgOppElo - FIDE_EXTREME_DP));
        }
        double p = score / ratedDecided;
        double dp = -FIDE_LOG_SCALE * Math.log10((1.0 - p) / p);
        return (int) Math.max(0, Math.round(avgOppElo + dp));
    }

    private static PlayerReport.ActivityStatus resolveActivity(int lastYear, int currentYear) {
        if (lastYear <= 0) {
            return PlayerReport.ActivityStatus.UNKNOWN;
        }
        if ((currentYear - lastYear) <= ACTIVE_YEAR_WINDOW) {
            return PlayerReport.ActivityStatus.ACTIVE;
        }
        return PlayerReport.ActivityStatus.INACTIVE;
    }

    private static double computeDecisivePct(ScoreAcc acc) {
        int decided = acc.wins + acc.draws + acc.losses;
        if (decided <= 0) {
            return 0.0;
        }
        return ((double) (acc.wins + acc.losses) / decided) * PlayerReport.PERCENT_SCALE;
    }

    private static boolean matchesSide(GameInfo info,
                                       PlayerSide side,
                                       Set<Integer> targetIds,
                                       Set<String> targetNames) {
        if (!targetIds.isEmpty()) {
            int id = extractSideId(info, side);
            if (id >= 0) {
                // Valid DB player ID takes strict precedence over homonymous names.
                return targetIds.contains(id);
            }
        }
        String name = (side == PlayerSide.WHITE) ? info.getWhite() : info.getBlack();
        return name != null && targetNames.contains(name.trim());
    }

    private static int extractSideId(GameInfo info, PlayerSide side) {
        if (info instanceof Scid5GameInfo sgi) {
            return (side == PlayerSide.WHITE) ? sgi.getWhiteId() : sgi.getBlackId();
        }
        if (info instanceof CbhGameInfo cgi) {
            return (side == PlayerSide.WHITE) ? cgi.getWhiteId() : cgi.getBlackId();
        }
        if (info instanceof TwoCbhGameInfo tgi) {
            return (side == PlayerSide.WHITE) ? tgi.getWhiteId() : tgi.getBlackId();
        }
        return PlayerSummary.NO_PLAYER_ID;
    }

    private static int resolveResult(GameInfo info, Game game) {
        int fromHeader = PolyglotExtBuilder.parseResultCode(game.getHeader("Result"));
        if (fromHeader != CONSTANTS.RES_UNDEF) {
            return fromHeader;
        }
        int fromInfo = PolyglotExtBuilder.parseResultCode(info.getResult());
        if (fromInfo != CONSTANTS.RES_UNDEF) {
            return fromInfo;
        }
        int r = game.getResult();
        if (r == CONSTANTS.RES_WHITE_WINS
                || r == CONSTANTS.RES_DRAW
                || r == CONSTANTS.RES_BLACK_WINS) {
            return r;
        }
        return CONSTANTS.RES_UNDEF;
    }

    private static PlayerReport.GameOutcome toOutcome(int resultCode, PlayerSide side) {
        if (resultCode == CONSTANTS.RES_DRAW) {
            return PlayerReport.GameOutcome.DRAW;
        }
        if (resultCode == CONSTANTS.RES_WHITE_WINS) {
            return (side == PlayerSide.WHITE)
                    ? PlayerReport.GameOutcome.WIN
                    : PlayerReport.GameOutcome.LOSS;
        }
        if (resultCode == CONSTANTS.RES_BLACK_WINS) {
            return (side == PlayerSide.BLACK)
                    ? PlayerReport.GameOutcome.WIN
                    : PlayerReport.GameOutcome.LOSS;
        }
        return null;
    }

    private static int resolveElo(String headerVal, String infoVal) {
        int h = PlayerDirectoryScanner.parseValidElo(headerVal);
        if (h > 0) {
            return h;
        }
        return PlayerDirectoryScanner.parseValidElo(infoVal);
    }

    private static String resolveDateString(GameInfo info, Game game) {
        String d = info.getDate();
        if (d != null && !d.isBlank() && !"????.??.??".equals(d.trim())) {
            return d.trim();
        }
        String h = game.getHeader("Date");
        return (h != null) ? h.trim() : "";
    }

    private static String resolveEcoHeader(GameInfo info, Game game) {
        String h = game.getHeader("ECO");
        if (h != null && !h.isBlank()) {
            return h.trim();
        }
        String e = info.getEco();
        return (e != null) ? e.trim() : "";
    }

    private static int parsePrimaryRound(String round) {
        if (round == null || round.isBlank()) {
            return 0;
        }
        String trimmed = round.trim();
        int dot = trimmed.indexOf('.');
        String head = (dot > 0) ? trimmed.substring(0, dot) : trimmed;
        try {
            return Integer.parseInt(head);
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private static String cleanTag(String value) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty() || "?".equals(trimmed) || "-".equals(trimmed)) {
            return "";
        }
        return trimmed;
    }

    private static boolean isDigitsOnly(String s) {
        if (s.isEmpty()) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    private static String mostFrequentKey(Map<String, Integer> freq) {
        String best = "";
        int bestCount = 0;
        for (Map.Entry<String, Integer> me : freq.entrySet()) {
            if (me.getValue() > bestCount) {
                bestCount = me.getValue();
                best = me.getKey();
            }
        }
        return best;
    }

    private static String resolveDbName(ChessDatabase db) {
        Path p = db.getPath();
        if (p != null && p.getFileName() != null) {
            return p.getFileName().toString();
        }
        return db.getFilename();
    }

    private static String resolveDbFormat(ChessDatabase db) {
        if (db instanceof Scid5ChessDatabase) {
            return "SI5";
        }
        if (db instanceof CbhChessDatabase) {
            return "CBH";
        }
        if (db instanceof TwoCbhChessDatabase) {
            return "2CBH";
        }
        if (db instanceof PgnChessDatabase) {
            return "PGN";
        }
        return "UNKNOWN";
    }
}
