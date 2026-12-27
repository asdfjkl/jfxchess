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

import java.util.ArrayList;
import java.util.ArrayDeque;
import static org.asdfjkl.jfxchess.lib.CONSTANTS.*;

public class SearchPattern {

    public static final int SEARCH_IGNORE_ELO = 0;
    public static final int SEARCH_ONE_ELO = 1;
    public static final int SEARCH_BOTH_ELO = 2;
    public static final int SEARCH_AVG_ELO = 3;

    public static final int TURN_ANY = 0;
    public static final int TURN_WHITE = 1;
    public static final int TURN_BLACK = 2;

    private boolean searchGameData = true;
    private boolean searchPosition = false;

    private Board searchBoard = null;
    private int searchTurn = TURN_ANY;

    private boolean signaturesDirty = true;
    private Scid5StoredLine storedLineMatcher = null;
    private int targetHpSig = 0;
    private int targetHpMoved = 0;
    private boolean homePawnCheckDisabled = false;
    private int targetWp = 0, targetWn = 0, targetWb = 0, targetWr = 0, targetWq = 0, targetWAny = 0;
    private int targetBp = 0, targetBn = 0, targetBb = 0, targetBr = 0, targetBq = 0, targetBAny = 0;

    private String whiteName = "";
    private String blackName = "";
    private boolean ignoreNameColor = false;

    private String event = "";
    private String site = "";

    private boolean checkYear = false;
    private int minYear = 500;
    private int maxYear = 2100;

    private int checkElo = SEARCH_IGNORE_ELO;
    private int minElo = 1000;
    private int maxElo = 3000;

    private boolean resultUndef = true;
    private boolean resultDraw = true;
    private boolean resultWhiteWins = true;
    private boolean resultBlackWins = true;

    public void setWhiteName(String whiteName) {
        this.whiteName = whiteName;
    }

    public void setBlackName(String blackName) {
        this.blackName = blackName;
    }

    public void setIgnoreNameColor(boolean ignoreNameColor) {
        this.ignoreNameColor = ignoreNameColor;
    }

    public void setEvent(String event) {
        this.event = event;
    }

    public void setSite(String site) {
        this.site = site;
    }

    public void setCheckYear(boolean checkYear) {
        this.checkYear = checkYear;
    }

    public void setMinYear(int minYear) {
        this.minYear = minYear;
    }

    public void setMaxYear(int maxYear) {
        this.maxYear = maxYear;
    }

    public void setCheckElo(int checkElo) {
        this.checkElo = checkElo;
    }

    public void setMinElo(int minElo) {
        this.minElo = minElo;
    }

    public void setMaxElo(int maxElo) {
        this.maxElo = maxElo;
    }

    public void setResultUndef(boolean resultUndef) {
        this.resultUndef = resultUndef;
    }

    public void setResultDraw(boolean resultDraw) {
        this.resultDraw = resultDraw;
    }

    public void setResultWhiteWins(boolean resultWhiteWins) {
        this.resultWhiteWins = resultWhiteWins;
    }

    public void setResultBlackWins(boolean resultBlackWins) {
        this.resultBlackWins = resultBlackWins;
    }

    public String getWhiteName() {
        return whiteName;
    }

    public String getBlackName() {
        return blackName;
    }

    public boolean isIgnoreNameColor() {
        return ignoreNameColor;
    }

    public String getEvent() {
        return event;
    }

    public String getSite() {
        return site;
    }

    public boolean isCheckYear() {
        return checkYear;
    }

    public int getMinYear() {
        return minYear;
    }

    public int getMaxYear() {
        return maxYear;
    }

    public int getCheckElo() {
        return checkElo;
    }

    public int getMinElo() {
        return minElo;
    }

    public int getMaxElo() {
        return maxElo;
    }

    public boolean isResultUndef() {
        return resultUndef;
    }

    public boolean isResultDraw() {
        return resultDraw;
    }

    public boolean isResultWhiteWins() {
        return resultWhiteWins;
    }

    public boolean isResultBlackWins() {
        return resultBlackWins;
    }

    public boolean isSearchGameData() {
        return searchGameData;
    }

    public void setSearchGameData(boolean searchGameData) {
        this.searchGameData = searchGameData;
    }

    public boolean isSearchPosition() {
        return searchPosition;
    }

    public void setSearchPosition(boolean searchPosition) {
        this.searchPosition = searchPosition;
    }

    public Board getSearchBoard() {
        return searchBoard;
    }

    public void setSearchBoard(Board searchBoard) {
        this.searchBoard = searchBoard;
        this.signaturesDirty = true;
    }

    public int getSearchTurn() {
        return searchTurn;
    }

    public void setSearchTurn(int searchTurn) {
        this.searchTurn = searchTurn;
        this.signaturesDirty = true;
    }

    public SearchPattern makeCopy() {

        SearchPattern copy = new SearchPattern();

        copy.whiteName = whiteName;
        copy.blackName = blackName;
        copy.ignoreNameColor = ignoreNameColor;

        copy.event = event;
        copy.site = site;

        copy.checkYear = checkYear;
        copy.minYear = minYear;
        copy.maxYear = maxYear;

        copy.checkElo = checkElo;
        copy.minElo = minElo;
        copy.maxElo = maxElo;

        copy.resultUndef = resultUndef;
        copy.resultDraw = resultDraw;
        copy.resultWhiteWins = resultWhiteWins;
        copy.resultBlackWins = resultBlackWins;
        copy.searchGameData = searchGameData;
        copy.searchPosition = searchPosition;
        copy.searchTurn = searchTurn;
        if (searchBoard != null) {
            copy.searchBoard = searchBoard.makeCopy();
            copy.signaturesDirty = true;
        }

        return copy;

    }

    public boolean matchesHeader(GameInfo pgnGameInfo) {

        if(!event.isEmpty() && !(pgnGameInfo.getEvent().toLowerCase().contains(event.toLowerCase()))) {
            return false;
        }
        if(!site.isEmpty() && !(pgnGameInfo.getSite().toLowerCase().contains(site.toLowerCase()))) {
            return false;
        }
        if (checkYear) {
            int year = -1;
            String[] dateSplit = pgnGameInfo.getDate().split("\\.");
            if (dateSplit.length > 0 && dateSplit[0].length() == 4) {
                try {
                    year = Integer.parseInt(dateSplit[0]);
                } catch (NumberFormatException e) {
                }
            }
            if (dateSplit.length >= 3 && dateSplit[2].length() == 4) {
                try {
                    year = Integer.parseInt(dateSplit[2]);
                } catch (NumberFormatException e) {
                }
            }
            if (year > 0) {
                if (year < minYear || year > maxYear) {
                    return false;
                }
            }
        }
        if (!matchesPlayerNames(pgnGameInfo)) {
            return false;
        }
        if(!resultBlackWins && pgnGameInfo.getResult().equals("0-1")) {
            return false;
        }
        if(!resultWhiteWins && pgnGameInfo.getResult().equals("1-0")) {
            return false;
        }
        if(!resultDraw && pgnGameInfo.getResult().equals("1/2-1/2")) {
            return false;
        }
        if(!resultUndef && pgnGameInfo.getResult().equals("*")) {
            return false;
        }

        int whiteElo;
        int blackElo;
        try {
            whiteElo = Integer.parseInt(pgnGameInfo.getWhiteElo());
        } catch (NumberFormatException e) {
            whiteElo = -1;
        }
        try {
            blackElo = Integer.parseInt(pgnGameInfo.getBlackElo());
        } catch (NumberFormatException e) {
            blackElo = -1;
        }
        if(checkElo == SEARCH_ONE_ELO) {
            boolean matchesEloCondition = false;
            if(whiteElo > 0 && whiteElo >= minElo && whiteElo <= maxElo) {
                matchesEloCondition = true;
            }
            if(blackElo > 0 && blackElo >= minElo && blackElo <= maxElo) {
                matchesEloCondition = true;
            }
            if(!matchesEloCondition) {
                return false;
            }
        }
        if(checkElo == SEARCH_BOTH_ELO) {
            boolean matchesWhiteEloCondition = false;
            boolean matchesBlackEloCondition = false;
            if(whiteElo > 0 && whiteElo >= minElo && whiteElo <= maxElo) {
                matchesWhiteEloCondition = true;
            }
            if(blackElo > 0 && blackElo >= minElo && blackElo <= maxElo) {
                matchesBlackEloCondition = true;
            }
            if(!(matchesWhiteEloCondition && matchesBlackEloCondition)) {
                return false;
            }
        }
        if(checkElo == SEARCH_AVG_ELO) {
            boolean matchesAverageEloCondition = false;
            int avgElo = -1;
            if(whiteElo > 0 && blackElo <= 0) {
                avgElo = whiteElo;
            }
            if(whiteElo <= 0 && blackElo > 0) {
                avgElo = blackElo;
            }
            if(whiteElo > 0 && blackElo > 0) {
                avgElo = (whiteElo + blackElo)/ 2;
            }
            if(avgElo >= minElo && avgElo <= maxElo) {
                matchesAverageEloCondition = true;
            }
            if(!matchesAverageEloCondition) {
                return false;
            }
        }
        return true;
    }

    // Match player filters against distinct sides when ignoring colors,
    // e.g. White="Carlsen" + Black="Carl" must not both match "Carlsen".
    private boolean matchesPlayerNames(GameInfo pgnGameInfo) {
        boolean hasWhiteFilter = whiteName != null && !whiteName.isEmpty();
        boolean hasBlackFilter = blackName != null && !blackName.isEmpty();
        if (!hasWhiteFilter && !hasBlackFilter) {
            return true;
        }

        if (!ignoreNameColor) {
            if (hasWhiteFilter && !lowerOrEmpty(pgnGameInfo.getWhite()).contains(whiteName.toLowerCase())) {
                return false;
            }
            if (hasBlackFilter && !lowerOrEmpty(pgnGameInfo.getBlack()).contains(blackName.toLowerCase())) {
                return false;
            }
            return true;
        }

        String gameWhite = lowerOrEmpty(pgnGameInfo.getWhite());
        String gameBlack = lowerOrEmpty(pgnGameInfo.getBlack());

        if (hasWhiteFilter && hasBlackFilter) {
            String whiteFilter = whiteName.toLowerCase();
            String blackFilter = blackName.toLowerCase();
            if (gameWhite.contains(whiteFilter) && gameBlack.contains(blackFilter)) {
                return true;
            }
            return gameBlack.contains(whiteFilter) && gameWhite.contains(blackFilter);
        }

        String singleFilter = (hasWhiteFilter ? whiteName : blackName).toLowerCase();
        return gameWhite.contains(singleFilter) || gameBlack.contains(singleFilter);
    }

    private static String lowerOrEmpty(String value) {
        if (value == null) {
            return "";
        }
        return value.toLowerCase();
    }

    public boolean matchesBoard(Board candidate) {
        if (candidate == null || searchBoard == null) {
            return false;
        }
        if (searchTurn == TURN_WHITE && candidate.turn != CONSTANTS.WHITE) {
            return false;
        }
        if (searchTurn == TURN_BLACK && candidate.turn != CONSTANTS.BLACK) {
            return false;
        }
        for (int x = 0; x < 8; x++) {
            for (int y = 0; y < 8; y++) {
                int target = searchBoard.getPieceAt(x, y);
                int cand = candidate.getPieceAt(x, y);
                if (target == CONSTANTS.EMPTY) {
                    if (cand != CONSTANTS.EMPTY) {
                        return false;
                    }
                } else if (target == CONSTANTS.WHITE_ANY_PIECE) {
                    if (cand < CONSTANTS.WHITE_PAWN || cand > CONSTANTS.WHITE_KING) {
                        return false;
                    }
                } else if (target == CONSTANTS.BLACK_ANY_PIECE) {
                    if (cand < CONSTANTS.BLACK_PAWN || cand > CONSTANTS.BLACK_KING) {
                        return false;
                    }
                } else {
                    if (cand != target) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    public boolean matchesPositionInGame(Game game) {
        if (!searchPosition || searchBoard == null) {
            return true;
        }
        if (game == null || game.getRootNode() == null) {
            return false;
        }
        ArrayDeque<GameNode> stack = new ArrayDeque<>();
        stack.push(game.getRootNode());
        while (!stack.isEmpty()) {
            GameNode node = stack.pop();
            Board b = node.getBoard();
            if (b != null && matchesBoard(b)) {
                return true;
            }
            ArrayList<GameNode> variations = node.getVariations();
            for (int i = variations.size() - 1; i >= 0; i--) {
                stack.push(variations.get(i));
            }
        }
        return false;
    }

    public Scid5StoredLine getStoredLineMatcher() {
        if (signaturesDirty) {
            computeSignatures();
        }
        return storedLineMatcher;
    }

    // True when position search targets the exact standard starting board (white/any turn).
    boolean isInitialPosTarget() {
        if (!searchPosition || searchBoard == null) {
            return false;
        }
        if (searchTurn == TURN_BLACK) {
            return false;
        }
        if (signaturesDirty) {
            computeSignatures();
        }
        if (targetWAny > 0 || targetBAny > 0) {
            return false;
        }
        return searchBoard.isInitialPosition();
    }

    private void computeSignatures() {
        targetHpSig = 0;
        targetHpMoved = 0;
        homePawnCheckDisabled = false;
        targetWp = 0; targetWn = 0; targetWb = 0; targetWr = 0; targetWq = 0; targetWAny = 0;
        targetBp = 0; targetBn = 0; targetBb = 0; targetBr = 0; targetBq = 0; targetBAny = 0;

        if (searchBoard == null) {
            storedLineMatcher = null;
            signaturesDirty = false;
            return;
        }

        storedLineMatcher = new Scid5StoredLine(searchBoard, searchTurn);

        // 1. Material counts
        for (int x = 0; x < 8; x++) {
            for (int y = 0; y < 8; y++) {
                int p = searchBoard.getPieceAt(x, y);
                switch (p) {
                    case WHITE_PAWN -> targetWp++;
                    case WHITE_KNIGHT -> targetWn++;
                    case WHITE_BISHOP -> targetWb++;
                    case WHITE_ROOK -> targetWr++;
                    case WHITE_QUEEN -> targetWq++;
                    case WHITE_ANY_PIECE -> targetWAny++;
                    case BLACK_PAWN -> targetBp++;
                    case BLACK_KNIGHT -> targetBn++;
                    case BLACK_BISHOP -> targetBb++;
                    case BLACK_ROOK -> targetBr++;
                    case BLACK_QUEEN -> targetBq++;
                    case BLACK_ANY_PIECE -> targetBAny++;
                }
            }
        }

        // 2. Home pawn signature (SCID hpSig)
        // White pawns on rank 2 (row 1), squares a2..h2 -> nibbles 15..8 (col 0..7 => nibble 15 - col)
        for (int col = 0; col < 8; col++) {
            int p = searchBoard.getPieceAt(col, 1);
            if (p == CONSTANTS.WHITE_ANY_PIECE) {
                homePawnCheckDisabled = true;
            } else if (p != CONSTANTS.WHITE_PAWN) {
                int nibble = 15 - col;
                targetHpSig |= (1 << nibble);
                targetHpMoved++;
            }
        }

        // Black pawns on rank 7 (row 6), squares a7..h7 -> nibbles 7..0 (col 0..7 => nibble 7 - col)
        for (int col = 0; col < 8; col++) {
            int p = searchBoard.getPieceAt(col, 6);
            if (p == CONSTANTS.BLACK_ANY_PIECE) {
                homePawnCheckDisabled = true;
            } else if (p != CONSTANTS.BLACK_PAWN) {
                int nibble = 7 - col;
                targetHpSig |= (1 << nibble);
                targetHpMoved++;
            }
        }

        signaturesDirty = false;
    }

    // Precompiled namebase masks so SCID5 header searches avoid per-game String decoding.
    static final class ScidHeaderFilter {

        private static final int RESULT_CODE_UNDEF = 0;
        private static final int RESULT_CODE_WHITE = 1;
        private static final int RESULT_CODE_BLACK = 2;
        private static final int RESULT_CODE_DRAW = 3;
        private static final int YEAR_SHIFT = 9;
        private static final int YEAR_MASK = 0x7FF;

        private final SearchPattern pattern;
        private final Scid5Namebase namebase;
        private final String eventLower;
        private final String siteLower;
        private final String whiteLower;
        private final String blackLower;
        private final boolean[] eventMask;
        private final boolean[] siteMask;
        private final boolean[] whiteMask;
        private final boolean[] blackMask;

        ScidHeaderFilter(SearchPattern pattern, Scid5Namebase namebase) {
            this.pattern = pattern;
            this.namebase = namebase;

            this.eventLower = nonEmptyLower(pattern.event);
            this.siteLower = nonEmptyLower(pattern.site);
            this.whiteLower = nonEmptyLower(pattern.whiteName);
            this.blackLower = nonEmptyLower(pattern.blackName);

            this.eventMask = (eventLower != null)
                    ? namebase.matchMask(Scid5Namebase.NAME_EVENT, eventLower)
                    : null;
            this.siteMask = (siteLower != null)
                    ? namebase.matchMask(Scid5Namebase.NAME_SITE, siteLower)
                    : null;
            this.whiteMask = (whiteLower != null)
                    ? namebase.matchMask(Scid5Namebase.NAME_PLAYER, whiteLower)
                    : null;
            this.blackMask = (blackLower != null)
                    ? namebase.matchMask(Scid5Namebase.NAME_PLAYER, blackLower)
                    : null;
        }

        boolean matches(Scid5PackedIndex.Snapshot snap, int gameNumber) {
            if (eventMask != null && !matchEvent(snap.eventId(gameNumber))) {
                return false;
            }
            if (siteMask != null && !matchSite(snap.siteId(gameNumber))) {
                return false;
            }
            if (pattern.checkYear) {
                int year = (snap.gameDate(gameNumber) >>> YEAR_SHIFT) & YEAR_MASK;
                if (year > 0 && (year < pattern.minYear || year > pattern.maxYear)) {
                    return false;
                }
            }
            if (!matchesPlayers(snap.whiteId(gameNumber), snap.blackId(gameNumber))) {
                return false;
            }
            int res = snap.resultCode(gameNumber);
            if (!pattern.resultBlackWins && res == RESULT_CODE_BLACK) {
                return false;
            }
            if (!pattern.resultWhiteWins && res == RESULT_CODE_WHITE) {
                return false;
            }
            if (!pattern.resultDraw && res == RESULT_CODE_DRAW) {
                return false;
            }
            if (!pattern.resultUndef && res == RESULT_CODE_UNDEF) {
                return false;
            }
            if (pattern.checkElo != SEARCH_IGNORE_ELO) {
                return matchesElo(snap.whiteElo(gameNumber), snap.blackElo(gameNumber));
            }
            return true;
        }

        private boolean matchesPlayers(int whiteId, int blackId) {
            if (whiteMask == null && blackMask == null) {
                return true;
            }
            if (!pattern.ignoreNameColor) {
                if (whiteMask != null && !matchPlayer(whiteMask, whiteLower, whiteId)) {
                    return false;
                }
                if (blackMask != null && !matchPlayer(blackMask, blackLower, blackId)) {
                    return false;
                }
                return true;
            }
            if (whiteMask != null && blackMask != null) {
                if (matchPlayer(whiteMask, whiteLower, whiteId)
                        && matchPlayer(blackMask, blackLower, blackId)) {
                    return true;
                }
                return matchPlayer(whiteMask, whiteLower, blackId)
                        && matchPlayer(blackMask, blackLower, whiteId);
            }
            boolean[] singleMask = (whiteMask != null) ? whiteMask : blackMask;
            String singleLower = (whiteLower != null) ? whiteLower : blackLower;
            return matchPlayer(singleMask, singleLower, whiteId)
                    || matchPlayer(singleMask, singleLower, blackId);
        }

        private boolean matchesElo(int rawWhite, int rawBlack) {
            int whiteElo = (rawWhite > 0) ? rawWhite : -1;
            int blackElo = (rawBlack > 0) ? rawBlack : -1;
            int min = pattern.minElo;
            int max = pattern.maxElo;

            if (pattern.checkElo == SEARCH_ONE_ELO) {
                boolean wOk = whiteElo > 0 && whiteElo >= min && whiteElo <= max;
                boolean bOk = blackElo > 0 && blackElo >= min && blackElo <= max;
                return wOk || bOk;
            }
            if (pattern.checkElo == SEARCH_BOTH_ELO) {
                boolean wOk = whiteElo > 0 && whiteElo >= min && whiteElo <= max;
                boolean bOk = blackElo > 0 && blackElo >= min && blackElo <= max;
                return wOk && bOk;
            }
            if (pattern.checkElo == SEARCH_AVG_ELO) {
                int avgElo = -1;
                if (whiteElo > 0 && blackElo <= 0) {
                    avgElo = whiteElo;
                } else if (whiteElo <= 0 && blackElo > 0) {
                    avgElo = blackElo;
                } else if (whiteElo > 0 && blackElo > 0) {
                    avgElo = (whiteElo + blackElo) / 2;
                }
                return avgElo >= min && avgElo <= max;
            }
            return true;
        }

        private boolean matchPlayer(boolean[] mask, String needleLower, int id) {
            if (id >= 0 && id < mask.length) {
                return mask[id];
            }
            return namebase.getPlayer(id).toLowerCase().contains(needleLower);
        }

        private boolean matchEvent(int id) {
            if (id >= 0 && id < eventMask.length) {
                return eventMask[id];
            }
            return namebase.getEvent(id).toLowerCase().contains(eventLower);
        }

        private boolean matchSite(int id) {
            if (id >= 0 && id < siteMask.length) {
                return siteMask[id];
            }
            return namebase.getSite(id).toLowerCase().contains(siteLower);
        }

        private static String nonEmptyLower(String value) {
            if (value == null || value.isEmpty()) {
                return null;
            }
            return value.toLowerCase();
        }
    }

    ScidHeaderFilter compileScidFilter(Scid5Namebase namebase) {
        return new ScidHeaderFilter(this, namebase);
    }

    public boolean matchesScidPreFilter(Scid5GameInfo info) {
        if (!searchPosition || searchBoard == null || info == null) {
            return true;
        }
        return matchesScidPreFilterPacked(
                info.getFlags(),
                info.getVariationRating(),
                info.getHomePawnCount(),
                info.getHomePawnDataPacked(),
                info.getFinalMatSig()
        );
    }

    // Primitive pre-filter evaluated directly against packed .si5 words without Scid5GameInfo.
    boolean matchesScidPreFilterPacked(int flags,
                                       int variationRating,
                                       int hpCount,
                                       long hpPacked,
                                       int finalMatSig) {
        if (!searchPosition || searchBoard == null) {
            return true;
        }
        // Custom start positions might not have standard pawn layouts
        if ((flags & Scid5GameInfo.FLAG_CUSTOM_START) != 0) {
            return true;
        }
        // Home-pawn and final-material signatures describe the mainline only;
        // games with variations may reach the target inside a side line.
        if (variationRating > 0) {
            return true;
        }

        if (signaturesDirty) {
            computeSignatures();
        }

        // 1. Home Pawn Pre-Filter (SCID hpSig_match)
        if (!homePawnCheckDisabled) {
            if (hpCount == 16 && targetHpMoved == 16) {
                // All 16 pawns departed in both
            } else if (hpCount < targetHpMoved) {
                return false;
            } else {
                int sig = 0;
                for (int m = 0; m < targetHpMoved; m++) {
                    int nibble = (int) ((hpPacked >>> ((15 - m) * 4)) & 0x0FL);
                    sig |= (1 << nibble);
                }
                if (sig != targetHpSig) {
                    return false;
                }
            }
        }

        // 2. Final Material Signature Pre-Filter (SCID less_mat)
        int finalBp = finalMatSig & 0x0F;
        int finalWp = (finalMatSig >> 12) & 0x0F;

        int wpDiff = (targetWp + targetWAny) - finalWp;
        int bpDiff = (targetBp + targetBAny) - finalBp;

        if (wpDiff < 0 || bpDiff < 0) {
            return false;
        }

        boolean promo = (flags & Scid5GameInfo.FLAG_PROMO) != 0;
        boolean upromo = (flags & Scid5GameInfo.FLAG_UNDER_PROMO) != 0;

        int finalBq = (finalMatSig >> 10) & 0x03;
        int finalWq = (finalMatSig >> 22) & 0x03;
        int wqDiff = (targetWq + targetWAny) - finalWq;
        int bqDiff = (targetBq + targetBAny) - finalBq;
        if (promo) {
            wqDiff += Math.max(0, wpDiff);
            bqDiff += Math.max(0, bpDiff);
        }
        if (wqDiff < 0 || bqDiff < 0) {
            return false;
        }

        if (!upromo) {
            int finalBn = (finalMatSig >> 4) & 0x03;
            int finalBb = (finalMatSig >> 6) & 0x03;
            int finalBr = (finalMatSig >> 8) & 0x03;
            int finalWn = (finalMatSig >> 16) & 0x03;
            int finalWb = (finalMatSig >> 18) & 0x03;
            int finalWr = (finalMatSig >> 20) & 0x03;

            if (targetWn + targetWAny < finalWn) {
                return false;
            }
            if (targetWb + targetWAny < finalWb) {
                return false;
            }
            if (targetWr + targetWAny < finalWr) {
                return false;
            }
            if (targetBn + targetBAny < finalBn) {
                return false;
            }
            if (targetBb + targetBAny < finalBb) {
                return false;
            }
            if (targetBr + targetBAny < finalBr) {
                return false;
            }
        }

        return true;
    }

}
