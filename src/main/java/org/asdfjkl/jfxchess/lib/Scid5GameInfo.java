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

import java.util.Arrays;
import java.util.UUID;

public class Scid5GameInfo extends GameInfo {

    // SCID5 Index (.si5) attributes
    private int gameNumber = -1;
    private long sg5Offset = 0;
    private int sg5Length = 0;

    private int whiteId = 0;
    private int blackId = 0;
    private int eventId = 0;
    private int siteId = 0;
    private int roundId = 0;
    private int variant = 0; // 0 = standard chess, 1 = chess960

    private int whiteEloVal = 0;
    private int blackEloVal = 0;
    private int whiteRatingType = 0;
    private int blackRatingType = 0;

    private int gameDatePacked = 0;
    private int eventDatePacked = 0;
    private int halfMoves = 0;
    private int flags = 0;

    private static final String[] ECO_BASE_CACHE = new String[500];
    private static final String[] ELO_CACHE = new String[3500];

    static {
        for (int i = 0; i < 500; i++) {
            char letter = (char) ('A' + (i / 100));
            int num = i % 100;
            ECO_BASE_CACHE[i] = "" + letter + (num < 10 ? "0" : "") + num;
        }
        for (int i = 0; i < ELO_CACHE.length; i++) {
            ELO_CACHE[i] = String.valueOf(i);
        }
    }

    private static String cachedElo(int elo) {
        if (elo >= 0 && elo < ELO_CACHE.length) {
            return ELO_CACHE[elo];
        }
        return String.valueOf(elo);
    }

    private static final int HOME_PAWN_BYTES = 8;
    private static final int BIT_WHITE = 1 << 0;
    private static final int BIT_BLACK = 1 << 1;
    private static final int BIT_EVENT = 1 << 2;
    private static final int BIT_SITE = 1 << 3;
    private static final int BIT_ROUND = 1 << 4;
    private static final int BIT_DATE = 1 << 5;
    private static final int BIT_ECO = 1 << 6;
    private static final int BIT_WHITE_ELO = 1 << 7;
    private static final int BIT_BLACK_ELO = 1 << 8;
    private static final int BIT_RESULT = 1 << 9;
    private static final int ALL_STRING_BITS = (1 << 10) - 1;

    private int storedLineCode = 0;
    private int finalMatSig = 0;
    private int homePawnCount = 0;
    private long homePawnDataPacked = 0L;
    private int ecoCode = 0;
    private int resultCode = 0;

    private int commentRating = 0;
    private int variationRating = 0;
    private int nagRating = 0;

    // Optional binding to a live packed store so flyweight rows resolve strings lazily
    // and propagate direct test mutations back to the packed record.
    private Scid5PackedIndex ownerStore = null;
    private Scid5Namebase lazyNamebase = null;
    private int resolvedMask = ALL_STRING_BITS;

    // In-memory buffer support for active GUI sessions
    private boolean modifiedFlag = false;
    private Game modifiedGame = null;

    public Scid5GameInfo() {
        super();
    }

    public Scid5GameInfo(int gameNumber) {
        super(new UUID(0, gameNumber));
        this.gameNumber = gameNumber;
    }

    public Scid5GameInfo(UUID id) {
        super(id);
    }

    // Materialize a flyweight row from packed .si5 words without eager String allocations.
    static Scid5GameInfo fromPacked(Scid5PackedIndex ownerStore,
                                    Scid5Namebase namebase,
                                    int gameNumber,
                                    long sg5Offset,
                                    int sg5Length,
                                    int whiteId,
                                    int blackId,
                                    int eventId,
                                    int siteId,
                                    int roundId,
                                    int variant,
                                    int whiteEloVal,
                                    int blackEloVal,
                                    int whiteRatingType,
                                    int blackRatingType,
                                    int gameDatePacked,
                                    int eventDatePacked,
                                    int halfMoves,
                                    int flags,
                                    int storedLineCode,
                                    int finalMatSig,
                                    int homePawnCount,
                                    long homePawnDataPacked,
                                    int ecoCode,
                                    int resultCode,
                                    int commentRating,
                                    int variationRating,
                                    int nagRating,
                                    Game modifiedGame) {
        Scid5GameInfo info = new Scid5GameInfo(gameNumber);
        info.ownerStore = ownerStore;
        info.lazyNamebase = namebase;
        info.resolvedMask = 0;
        info.sg5Offset = sg5Offset;
        info.sg5Length = sg5Length;
        info.whiteId = whiteId;
        info.blackId = blackId;
        info.eventId = eventId;
        info.siteId = siteId;
        info.roundId = roundId;
        info.variant = variant;
        info.whiteEloVal = whiteEloVal;
        info.blackEloVal = blackEloVal;
        info.whiteRatingType = whiteRatingType;
        info.blackRatingType = blackRatingType;
        info.gameDatePacked = gameDatePacked;
        info.eventDatePacked = eventDatePacked;
        info.halfMoves = halfMoves;
        info.flags = flags;
        info.storedLineCode = storedLineCode;
        info.finalMatSig = finalMatSig;
        info.homePawnCount = homePawnCount;
        info.homePawnDataPacked = homePawnDataPacked;
        info.ecoCode = ecoCode;
        info.resultCode = resultCode;
        info.commentRating = commentRating;
        info.variationRating = variationRating;
        info.nagRating = nagRating;
        if (modifiedGame != null) {
            info.modifiedFlag = true;
            info.modifiedGame = modifiedGame;
        }
        info.markValid();
        return info;
    }

    // Flag bitfield accessors (22 bits)
    public static final int FLAG_CUSTOM_START = 1;      // bit 0
    public static final int FLAG_PROMO = 2;             // bit 1
    public static final int FLAG_UNDER_PROMO = 4;       // bit 2
    public static final int FLAG_DELETE = 8;            // bit 3

    public boolean hasCustomStart() {
        return (flags & FLAG_CUSTOM_START) != 0;
    }

    public void setCustomStart(boolean customStart) {
        if (customStart) {
            flags |= FLAG_CUSTOM_START;
        } else {
            flags &= ~FLAG_CUSTOM_START;
        }
        syncFlagsToStore();
    }

    public boolean hasPromotion() {
        return (flags & FLAG_PROMO) != 0;
    }

    public void setPromotion(boolean promo) {
        if (promo) {
            flags |= FLAG_PROMO;
        } else {
            flags &= ~FLAG_PROMO;
        }
        syncFlagsToStore();
    }

    public boolean hasUnderPromotion() {
        return (flags & FLAG_UNDER_PROMO) != 0;
    }

    public void setUnderPromotion(boolean underPromo) {
        if (underPromo) {
            flags |= FLAG_UNDER_PROMO;
        } else {
            flags &= ~FLAG_UNDER_PROMO;
        }
        syncFlagsToStore();
    }

    public boolean isDeleted() {
        return (flags & FLAG_DELETE) != 0;
    }

    public void setDeleted(boolean deleted) {
        if (deleted) {
            flags |= FLAG_DELETE;
        } else {
            flags &= ~FLAG_DELETE;
        }
        syncFlagsToStore();
    }

    private void syncFlagsToStore() {
        if (ownerStore != null) {
            ownerStore.patchFlags(gameNumber, flags);
        }
    }

    // Date packing / unpacking helpers
    public static String decodeDate(int packedDate) {
        if (packedDate == 0) {
            return "????.??.??";
        }
        int year = (packedDate >>> 9) & 0x7FF;
        int month = (packedDate >>> 5) & 0x0F;
        int day = packedDate & 0x1F;

        char[] b = new char[10];
        if (year > 0) {
            b[0] = (char) ('0' + (year / 1000) % 10);
            b[1] = (char) ('0' + (year / 100) % 10);
            b[2] = (char) ('0' + (year / 10) % 10);
            b[3] = (char) ('0' + year % 10);
        } else {
            b[0] = '?';
            b[1] = '?';
            b[2] = '?';
            b[3] = '?';
        }
        b[4] = '.';
        if (month > 0 && month <= 12) {
            b[5] = (char) ('0' + (month / 10));
            b[6] = (char) ('0' + (month % 10));
        } else {
            b[5] = '?';
            b[6] = '?';
        }
        b[7] = '.';
        if (day > 0 && day <= 31) {
            b[8] = (char) ('0' + (day / 10));
            b[9] = (char) ('0' + (day % 10));
        } else {
            b[8] = '?';
            b[9] = '?';
        }
        return new String(b);
    }

    private static final int DATE_MAX_PARTS = 3;
    private static final int DATE_MAX_YEAR = 2047;
    private static final int DATE_MAX_MONTH = 12;
    private static final int DATE_MAX_DAY = 31;
    private static final int DATE_YEAR_SHIFT = 9;
    private static final int DATE_MONTH_SHIFT = 5;
    private static final char DATE_UNKNOWN_CHAR = '?';

    // Pack YYYY.MM.DD (including partial dates like 2026.05.??) into 20 bits.
    public static int encodeDate(String dateStr) {
        if (dateStr == null || dateStr.isBlank()) {
            return 0;
        }

        // Accept ISO dash separators only when no PGN dot separator is present.
        String normalized = dateStr.trim();
        if (normalized.indexOf('.') < 0 && !normalized.startsWith("-")) {
            normalized = normalized.replace('-', '.');
        }

        String[] parts = normalized.split("\\.", DATE_MAX_PARTS);
        int year = parseDatePart(parts[0], DATE_MAX_YEAR);
        int month = (parts.length > 1) ? parseDatePart(parts[1], DATE_MAX_MONTH) : 0;
        int day = (parts.length > 2) ? parseDatePart(parts[2], DATE_MAX_DAY) : 0;

        return (year << DATE_YEAR_SHIFT) | (month << DATE_MONTH_SHIFT) | day;
    }

    private static int parseDatePart(String raw, int maxValue) {
        if (raw == null) {
            return 0;
        }

        String trimmed = raw.trim();
        if (trimmed.isEmpty() || trimmed.indexOf(DATE_UNKNOWN_CHAR) >= 0) {
            return 0;
        }

        int value = 0;
        for (int i = 0; i < trimmed.length(); i++) {
            char ch = trimmed.charAt(i);
            if (ch < '0' || ch > '9') {
                return 0;
            }
            value = value * 10 + (ch - '0');
            if (value > maxValue) {
                return 0;
            }
        }
        return value;
    }

    private static final int ECO_SUB_SLOTS = 131;
    private static final int ECO_DIGIT_SLOTS = 5;
    private static final int ECO_CODES_PER_LETTER = 100;
    private static final int ECO_BASE_LEN = 3;
    private static final int ECO_MAX_LEN = 5;

    // ECO packing / unpacking (SCID5 131-slot layout: 0=base, 1..130=a,a1..a4..z4)
    public static String decodeEco(int code) {
        if (code <= 0) {
            return "";
        }

        int c = code - 1;
        int base = c / ECO_SUB_SLOTS;
        if (base >= ECO_BASE_CACHE.length) {
            return "";
        }

        int sub = c % ECO_SUB_SLOTS;
        if (sub == 0) {
            return ECO_BASE_CACHE[base];
        }

        int subIdx = sub - 1;
        char subLetter = (char) ('a' + (subIdx / ECO_DIGIT_SLOTS));
        int subDigit = subIdx % ECO_DIGIT_SLOTS;

        StringBuilder sb = new StringBuilder(ECO_MAX_LEN);
        sb.append(ECO_BASE_CACHE[base]);
        sb.append(subLetter);
        if (subDigit > 0) {
            sb.append((char) ('0' + subDigit));
        }
        return sb.toString();
    }

    public static int encodeEco(String eco) {
        if (eco == null || eco.length() < ECO_BASE_LEN) {
            return 0;
        }

        char letter = eco.charAt(0);
        if (letter >= 'a' && letter <= 'e') {
            letter = (char) (letter - 'a' + 'A');
        }
        if (letter < 'A' || letter > 'E') {
            return 0;
        }

        char d1 = eco.charAt(1);
        char d2 = eco.charAt(2);
        if (d1 < '0' || d1 > '9' || d2 < '0' || d2 > '9') {
            return 0;
        }

        int num = (d1 - '0') * 10 + (d2 - '0');
        int base = (letter - 'A') * ECO_CODES_PER_LETTER + num;
        int baseCode = (base * ECO_SUB_SLOTS) + 1;
        if (eco.length() == ECO_BASE_LEN) {
            return baseCode;
        }

        char subCh = eco.charAt(ECO_BASE_LEN);
        if (subCh >= 'A' && subCh <= 'Z') {
            subCh = (char) (subCh - 'A' + 'a');
        }
        if (subCh < 'a' || subCh > 'z') {
            return baseCode;
        }

        int sub = 1 + (subCh - 'a') * ECO_DIGIT_SLOTS;
        if (eco.length() < ECO_MAX_LEN) {
            return baseCode + sub;
        }

        char digitCh = eco.charAt(ECO_BASE_LEN + 1);
        if (digitCh >= '1' && digitCh <= '4') {
            sub += (digitCh - '0');
        }
        return baseCode + sub;
    }

    // Result encoding / decoding
    public static String decodeResult(int resCode) {
        return switch (resCode) {
            case 1 -> "1-0";
            case 2 -> "0-1";
            case 3 -> "1/2-1/2";
            default -> "*";
        };
    }

    public static int encodeResult(String result) {
        if (result == null) return 0;
        String r = result.trim();
        if ("1-0".equals(r)) return 1;
        if ("0-1".equals(r)) return 2;
        if ("1/2-1/2".equals(r)) return 3;
        return 0;
    }

    // Getters and Setters
    public int getGameNumber() {
        return gameNumber;
    }

    public void setGameNumber(int gameNumber) {
        this.gameNumber = gameNumber;
    }

    public long getSg5Offset() {
        return sg5Offset;
    }

    public void setSg5Offset(long sg5Offset) {
        this.sg5Offset = sg5Offset;
    }

    public int getSg5Length() {
        return sg5Length;
    }

    public void setSg5Length(int sg5Length) {
        this.sg5Length = sg5Length;
    }

    public int getWhiteId() {
        return whiteId;
    }

    public void setWhiteId(int whiteId) {
        this.whiteId = whiteId;
    }

    public int getBlackId() {
        return blackId;
    }

    public void setBlackId(int blackId) {
        this.blackId = blackId;
    }

    public int getEventId() {
        return eventId;
    }

    public void setEventId(int eventId) {
        this.eventId = eventId;
    }

    public int getSiteId() {
        return siteId;
    }

    public void setSiteId(int siteId) {
        this.siteId = siteId;
    }

    public int getRoundId() {
        return roundId;
    }

    public void setRoundId(int roundId) {
        this.roundId = roundId;
    }

    public int getVariant() {
        return variant;
    }

    public void setVariant(int variant) {
        this.variant = variant;
    }

    @Override
    public String getWhite() {
        if ((resolvedMask & BIT_WHITE) == 0 && lazyNamebase != null) {
            return lazyNamebase.getPlayer(whiteId);
        }
        return super.getWhite();
    }

    @Override
    public void setWhite(String white) {
        resolvedMask |= BIT_WHITE;
        super.setWhite(white);
    }

    @Override
    public String getBlack() {
        if ((resolvedMask & BIT_BLACK) == 0 && lazyNamebase != null) {
            return lazyNamebase.getPlayer(blackId);
        }
        return super.getBlack();
    }

    @Override
    public void setBlack(String black) {
        resolvedMask |= BIT_BLACK;
        super.setBlack(black);
    }

    @Override
    public String getEvent() {
        if ((resolvedMask & BIT_EVENT) == 0 && lazyNamebase != null) {
            return lazyNamebase.getEvent(eventId);
        }
        return super.getEvent();
    }

    @Override
    public void setEvent(String event) {
        resolvedMask |= BIT_EVENT;
        super.setEvent(event);
    }

    @Override
    public String getSite() {
        if ((resolvedMask & BIT_SITE) == 0 && lazyNamebase != null) {
            return lazyNamebase.getSite(siteId);
        }
        return super.getSite();
    }

    @Override
    public void setSite(String site) {
        resolvedMask |= BIT_SITE;
        super.setSite(site);
    }

    @Override
    public String getRound() {
        if ((resolvedMask & BIT_ROUND) == 0 && lazyNamebase != null) {
            return lazyNamebase.getRound(roundId);
        }
        return super.getRound();
    }

    @Override
    public void setRound(String round) {
        resolvedMask |= BIT_ROUND;
        super.setRound(round);
    }

    @Override
    public String getDate() {
        if ((resolvedMask & BIT_DATE) == 0) {
            return decodeDate(gameDatePacked);
        }
        return super.getDate();
    }

    @Override
    public void setDate(String date) {
        resolvedMask |= BIT_DATE;
        super.setDate(date);
    }

    @Override
    public String getEco() {
        if ((resolvedMask & BIT_ECO) == 0) {
            return decodeEco(ecoCode);
        }
        return super.getEco();
    }

    @Override
    public void setEco(String eco) {
        resolvedMask |= BIT_ECO;
        super.setEco(eco);
    }

    @Override
    public String getWhiteElo() {
        if ((resolvedMask & BIT_WHITE_ELO) == 0) {
            return (whiteEloVal > 0) ? cachedElo(whiteEloVal) : "";
        }
        return super.getWhiteElo();
    }

    @Override
    public void setWhiteElo(String valueEncoded) {
        resolvedMask |= BIT_WHITE_ELO;
        super.setWhiteElo(valueEncoded);
    }

    @Override
    public String getBlackElo() {
        if ((resolvedMask & BIT_BLACK_ELO) == 0) {
            return (blackEloVal > 0) ? cachedElo(blackEloVal) : "";
        }
        return super.getBlackElo();
    }

    @Override
    public void setBlackElo(String valueEncoded) {
        resolvedMask |= BIT_BLACK_ELO;
        super.setBlackElo(valueEncoded);
    }

    @Override
    public String getResult() {
        if ((resolvedMask & BIT_RESULT) == 0) {
            return decodeResult(resultCode);
        }
        return super.getResult();
    }

    @Override
    public void setResult(String result) {
        resolvedMask |= BIT_RESULT;
        resultCode = encodeResult(result);
        super.setResult(result);
    }

    public int getWhiteEloVal() {
        return whiteEloVal;
    }

    public void setWhiteEloVal(int whiteEloVal) {
        this.whiteEloVal = whiteEloVal;
        if (lazyNamebase != null) {
            resolvedMask &= ~BIT_WHITE_ELO;
        } else {
            super.setWhiteElo(whiteEloVal > 0 ? cachedElo(whiteEloVal) : "");
        }
    }

    public int getBlackEloVal() {
        return blackEloVal;
    }

    public void setBlackEloVal(int blackEloVal) {
        this.blackEloVal = blackEloVal;
        if (lazyNamebase != null) {
            resolvedMask &= ~BIT_BLACK_ELO;
        } else {
            super.setBlackElo(blackEloVal > 0 ? cachedElo(blackEloVal) : "");
        }
    }

    public int getWhiteRatingType() {
        return whiteRatingType;
    }

    public void setWhiteRatingType(int whiteRatingType) {
        this.whiteRatingType = whiteRatingType;
    }

    public int getBlackRatingType() {
        return blackRatingType;
    }

    public void setBlackRatingType(int blackRatingType) {
        this.blackRatingType = blackRatingType;
    }

    public int getGameDatePacked() {
        return gameDatePacked;
    }

    public void setGameDatePacked(int gameDatePacked) {
        this.gameDatePacked = gameDatePacked;
        if (lazyNamebase != null) {
            resolvedMask &= ~BIT_DATE;
        } else {
            super.setDate(decodeDate(gameDatePacked));
        }
    }

    public int getEventDatePacked() {
        return eventDatePacked;
    }

    public void setEventDatePacked(int eventDatePacked) {
        this.eventDatePacked = eventDatePacked;
    }

    public int getHalfMoves() {
        return halfMoves;
    }

    public void setHalfMoves(int halfMoves) {
        this.halfMoves = halfMoves;
    }

    public int getFlags() {
        return flags;
    }

    public void setFlags(int flags) {
        this.flags = flags;
        syncFlagsToStore();
    }

    public int getStoredLineCode() {
        return storedLineCode;
    }

    public void setStoredLineCode(int storedLineCode) {
        this.storedLineCode = storedLineCode;
        if (ownerStore != null) {
            ownerStore.patchStoredLine(gameNumber, storedLineCode);
        }
    }

    public int getFinalMatSig() {
        return finalMatSig;
    }

    public void setFinalMatSig(int finalMatSig) {
        this.finalMatSig = finalMatSig;
    }

    public int getHomePawnCount() {
        return homePawnCount;
    }

    public void setHomePawnCount(int homePawnCount) {
        this.homePawnCount = homePawnCount;
    }

    public byte[] getHomePawnData() {
        return unpackHpData(homePawnDataPacked);
    }

    public void setHomePawnData(byte[] homePawnData) {
        this.homePawnDataPacked = packHpData(homePawnData);
    }

    // Packed 16-nibble home-pawn departure sequence (nibble 0 at bits 60..63).
    public long getHomePawnDataPacked() {
        return homePawnDataPacked;
    }

    public void setHomePawnDataPacked(long packed) {
        this.homePawnDataPacked = packed;
    }

    public static long packHpData(byte[] hpData) {
        if (hpData == null) {
            return 0L;
        }

        long packed = 0L;
        int len = Math.min(hpData.length, HOME_PAWN_BYTES);
        for (int i = 0; i < len; i++) {
            packed |= ((long) (hpData[i] & 0xFF)) << ((7 - i) * 8);
        }
        return packed;
    }

    public static byte[] unpackHpData(long packed) {
        byte[] hpData = new byte[HOME_PAWN_BYTES];
        for (int i = 0; i < HOME_PAWN_BYTES; i++) {
            hpData[i] = (byte) ((packed >>> ((7 - i) * 8)) & 0xFFL);
        }
        return hpData;
    }

    public int getEcoCode() {
        return ecoCode;
    }

    public void setEcoCode(int ecoCode) {
        this.ecoCode = ecoCode;
        if (lazyNamebase != null) {
            resolvedMask &= ~BIT_ECO;
        } else {
            super.setEco(decodeEco(ecoCode));
        }
    }

    public int getCommentRating() {
        return commentRating;
    }

    public void setCommentRating(int commentRating) {
        this.commentRating = commentRating;
    }

    public int getVariationRating() {
        return variationRating;
    }

    public void setVariationRating(int variationRating) {
        this.variationRating = variationRating;
        if (ownerStore != null) {
            ownerStore.patchVariationRating(gameNumber, variationRating);
        }
    }

    public int getNagRating() {
        return nagRating;
    }

    public void setNagRating(int nagRating) {
        this.nagRating = nagRating;
    }

    public boolean isModified() {
        return modifiedFlag;
    }

    public void setModified(boolean modified) {
        this.modifiedFlag = modified;
        if (ownerStore != null) {
            if (modified && modifiedGame != null) {
                ownerStore.setModifiedGame(gameNumber, modifiedGame);
            } else if (!modified) {
                ownerStore.clearModifiedGame(gameNumber);
            }
        }
    }

    public Game getModifiedGame() {
        return modifiedGame;
    }

    public void setModifiedGame(Game modifiedGame) {
        this.modifiedGame = modifiedGame;
        if (ownerStore != null) {
            if (modifiedFlag && modifiedGame != null) {
                ownerStore.setModifiedGame(gameNumber, modifiedGame);
            } else if (modifiedGame == null) {
                ownerStore.clearModifiedGame(gameNumber);
            }
        }
    }
}
