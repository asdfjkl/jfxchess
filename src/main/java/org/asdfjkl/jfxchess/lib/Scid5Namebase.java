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

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class Scid5Namebase {

    public static final int NAME_PLAYER = 0;
    public static final int NAME_EVENT = 1;
    public static final int NAME_SITE = 2;
    public static final int NAME_ROUND = 3;
    public static final int NAME_INFO = 4;

    private static final int VARINT_MAX_SHIFT = 64;
    private static final int VARINT_LAST_SHIFT = 63;
    private static final int VARINT_STEP = 7;
    private static final int VARINT_VALUE_MASK = 0x7F;
    private static final int VARINT_CONT_BIT = 0x80;
    private static final int VARINT_LAST_OVERFLOW = 0x7E;
    private static final int TYPE_MASK = 0x07;
    private static final int LENGTH_SHIFT = 3;
    private static final int READ_BUFFER_BYTES = 65536;
    private static final int INITIAL_SCRATCH_BYTES = 256;
    private static final int ASCII_BIT_MASK = 0x80;
    private static final int ASCII_UPPER_A = 'A';
    private static final int ASCII_UPPER_Z = 'Z';
    private static final int ASCII_CASE_DELTA = 'a' - 'A';

    // Flat UTF-8 byte slab + offset index; holds millions of names with 2 heap objects.
    private static final class NameTable {

        private static final byte[] EMPTY_BYTES = new byte[0];
        private static final int[] EMPTY_OFFSETS = new int[]{0};
        private static final int MIN_BYTE_CAP = 256;
        private static final int MIN_OFFSET_CAP = 16;

        private byte[] data = EMPTY_BYTES;
        private int byteLen = 0;
        private int[] offsets = EMPTY_OFFSETS;
        private int count = 0;

        void clear() {
            data = EMPTY_BYTES;
            byteLen = 0;
            offsets = EMPTY_OFFSETS;
            count = 0;
        }

        int size() {
            return count;
        }

        void addBytes(byte[] src, int srcOff, int len) {
            ensureByteCapacity(byteLen + len);
            if (len > 0) {
                System.arraycopy(src, srcOff, data, byteLen, len);
                byteLen += len;
            }
            ensureOffsetCapacity(count + 2);
            count++;
            offsets[count] = byteLen;
        }

        String get(int id) {
            int start = offsets[id];
            int end = offsets[id + 1];
            if (start == end) {
                return "";
            }
            return new String(data, start, end - start, StandardCharsets.UTF_8);
        }

        List<String> toList() {
            ArrayList<String> list = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                list.add(get(i));
            }
            return List.copyOf(list);
        }

        void trim() {
            if (byteLen == 0) {
                data = EMPTY_BYTES;
            } else if (data.length != byteLen) {
                data = Arrays.copyOf(data, byteLen);
            }
            int neededOffsets = count + 1;
            if (count == 0) {
                offsets = EMPTY_OFFSETS;
            } else if (offsets.length != neededOffsets) {
                offsets = Arrays.copyOf(offsets, neededOffsets);
            }
        }

        boolean[] matchMask(String needleLower) {
            boolean[] mask = new boolean[count];
            if (needleLower == null || needleLower.isEmpty()) {
                Arrays.fill(mask, true);
                return mask;
            }

            byte[] asciiNeedle = toAsciiBytes(needleLower);
            for (int i = 0; i < count; i++) {
                int start = offsets[i];
                int end = offsets[i + 1];
                if (asciiNeedle != null) {
                    mask[i] = matchesAsciiOrFallback(start, end, asciiNeedle, needleLower);
                } else {
                    mask[i] = get(i).toLowerCase().contains(needleLower);
                }
            }
            return mask;
        }

        private boolean matchesAsciiOrFallback(int start, int end, byte[] asciiNeedle, String needleLower) {
            int nLen = asciiNeedle.length;
            if (end - start < nLen) {
                return false;
            }
            for (int i = start; i < end; i++) {
                if ((data[i] & ASCII_BIT_MASK) != 0) {
                    return new String(data, start, end - start, StandardCharsets.UTF_8)
                            .toLowerCase()
                            .contains(needleLower);
                }
            }
            int maxStart = end - nLen;
            byte first = asciiNeedle[0];
            for (int i = start; i <= maxStart; i++) {
                if (asciiLower(data[i]) != first) {
                    continue;
                }
                int j = 1;
                while (j < nLen && asciiLower(data[i + j]) == asciiNeedle[j]) {
                    j++;
                }
                if (j == nLen) {
                    return true;
                }
            }
            return false;
        }

        private static byte[] toAsciiBytes(String s) {
            int len = s.length();
            byte[] out = new byte[len];
            for (int i = 0; i < len; i++) {
                char c = s.charAt(i);
                if (c >= ASCII_BIT_MASK) {
                    return null;
                }
                out[i] = (byte) c;
            }
            return out;
        }

        private static byte asciiLower(byte b) {
            if (b >= ASCII_UPPER_A && b <= ASCII_UPPER_Z) {
                return (byte) (b + ASCII_CASE_DELTA);
            }
            return b;
        }

        private void ensureByteCapacity(int needed) {
            if (needed <= data.length) {
                return;
            }
            int grown = data.length + (data.length >>> 1);
            int newCap = Math.max(MIN_BYTE_CAP, Math.max(grown, needed));
            data = Arrays.copyOf(data, newCap);
        }

        private void ensureOffsetCapacity(int needed) {
            if (needed <= offsets.length) {
                return;
            }
            int grown = offsets.length + (offsets.length >>> 1);
            int newCap = Math.max(MIN_OFFSET_CAP, Math.max(grown, needed));
            offsets = Arrays.copyOf(offsets, newCap);
        }
    }

    private final NameTable players = new NameTable();
    private final NameTable events = new NameTable();
    private final NameTable sites = new NameTable();
    private final NameTable rounds = new NameTable();
    private final Map<String, String> dbInfo = new LinkedHashMap<>();

    private final Map<String, Integer> playerLookup = new HashMap<>();
    private final Map<String, Integer> eventLookup = new HashMap<>();
    private final Map<String, Integer> siteLookup = new HashMap<>();
    private final Map<String, Integer> roundLookup = new HashMap<>();
    private boolean lookupsPopulated = false;

    private synchronized void ensureLookups() {
        if (lookupsPopulated) {
            return;
        }
        for (int i = 0; i < players.size(); i++) {
            playerLookup.putIfAbsent(players.get(i), i);
        }
        for (int i = 0; i < events.size(); i++) {
            eventLookup.putIfAbsent(events.get(i), i);
        }
        for (int i = 0; i < sites.size(); i++) {
            siteLookup.putIfAbsent(sites.get(i), i);
        }
        for (int i = 0; i < rounds.size(); i++) {
            roundLookup.putIfAbsent(rounds.get(i), i);
        }
        lookupsPopulated = true;
    }

    public void clear() {
        lookupsPopulated = false;
        players.clear();
        events.clear();
        sites.clear();
        rounds.clear();
        dbInfo.clear();

        playerLookup.clear();
        eventLookup.clear();
        siteLookup.clear();
        roundLookup.clear();
    }

    public void read(Path sn5Path) throws IOException {
        clear();
        if (!Files.exists(sn5Path)) {
            return;
        }
        long fileSize = Files.size(sn5Path);
        long pos = 0L;
        byte[] scratch = new byte[INITIAL_SCRATCH_BYTES];

        try (InputStream in = new BufferedInputStream(Files.newInputStream(sn5Path), READ_BUFFER_BYTES)) {
            while (pos < fileSize) {
                long v = 0L;
                int shift = 0;
                boolean varintDone = false;
                while (true) {
                    int raw = in.read();
                    if (raw < 0) {
                        break;
                    }
                    pos++;
                    if (shift >= VARINT_MAX_SHIFT) {
                        throw new IOException("Malformed SCID5 namebase varint at offset " + (pos - 1));
                    }
                    if (shift == VARINT_LAST_SHIFT && (raw & VARINT_LAST_OVERFLOW) != 0) {
                        throw new IOException("Overflowing SCID5 namebase varint at offset " + (pos - 1));
                    }
                    v |= ((long) (raw & VARINT_VALUE_MASK)) << shift;
                    if ((raw & VARINT_CONT_BIT) == 0) {
                        varintDone = true;
                        break;
                    }
                    shift += VARINT_STEP;
                }
                if (!varintDone) {
                    throw new IOException("Truncated SCID5 namebase varint at offset " + pos);
                }

                int type = (int) (v & TYPE_MASK);
                long rawLen = v >>> LENGTH_SHIFT;
                if (rawLen > fileSize - pos || rawLen > Integer.MAX_VALUE) {
                    throw new IOException("Truncated SCID5 namebase entry at offset " + pos);
                }
                int len = (int) rawLen;
                if (len < 0) {
                    throw new IOException("Invalid SCID5 namebase entry length: " + len);
                }
                if (len > scratch.length) {
                    scratch = new byte[len];
                }
                readFully(in, scratch, len, pos);
                pos += len;

                switch (type) {
                    case NAME_PLAYER -> players.addBytes(scratch, 0, len);
                    case NAME_EVENT -> events.addBytes(scratch, 0, len);
                    case NAME_SITE -> sites.addBytes(scratch, 0, len);
                    case NAME_ROUND -> rounds.addBytes(scratch, 0, len);
                    case NAME_INFO -> parseDbInfo(new String(scratch, 0, len, StandardCharsets.UTF_8));
                }
            }
            players.trim();
            events.trim();
            sites.trim();
            rounds.trim();
        } catch (IOException e) {
            clear();
            throw e;
        }
    }

    private static void readFully(InputStream in, byte[] dst, int len, long entryPos) throws IOException {
        int off = 0;
        while (off < len) {
            int n = in.read(dst, off, len - off);
            if (n < 0) {
                throw new IOException("Truncated SCID5 namebase entry at offset " + entryPos);
            }
            off += n;
        }
    }

    // Build a lookup mask over unique names so header search avoids per-game String decoding.
    boolean[] matchMask(int type, String needleLower) {
        return switch (type) {
            case NAME_PLAYER -> players.matchMask(needleLower);
            case NAME_EVENT -> events.matchMask(needleLower);
            case NAME_SITE -> sites.matchMask(needleLower);
            case NAME_ROUND -> rounds.matchMask(needleLower);
            default -> new boolean[0];
        };
    }

    private void parseDbInfo(String str) {
        String[] knownKeys = {"type", "description", "autoload", "flag1", "flag2", "flag3", "flag4", "flag5", "flag6"};
        for (String k : knownKeys) {
            if (str.startsWith(k)) {
                dbInfo.put(k, str.substring(k.length()));
                return;
            }
        }
        dbInfo.put(str, "");
    }

    public String getPlayer(int id) {
        if (id >= 0 && id < players.size()) {
            return players.get(id);
        }
        return (id == 0) ? "" : "?" + id;
    }

    public String getEvent(int id) {
        if (id >= 0 && id < events.size()) {
            return events.get(id);
        }
        return (id == 0) ? "" : "?" + id;
    }

    public String getSite(int id) {
        if (id >= 0 && id < sites.size()) {
            return sites.get(id);
        }
        return (id == 0) ? "" : "?" + id;
    }

    public String getRound(int id) {
        if (id >= 0 && id < rounds.size()) {
            return rounds.get(id);
        }
        return (id == 0) ? "" : "?" + id;
    }

    public String getInfo(String key) {
        return dbInfo.getOrDefault(key, "");
    }

    public int getPlayerCount() {
        return players.size();
    }

    public int getEventCount() {
        return events.size();
    }

    public int getSiteCount() {
        return sites.size();
    }

    public int getRoundCount() {
        return rounds.size();
    }

    public List<String> getPlayers() {
        return players.toList();
    }

    public List<String> getEvents() {
        return events.toList();
    }

    public List<String> getSites() {
        return sites.toList();
    }

    public List<String> getRounds() {
        return rounds.toList();
    }

    public Map<String, String> getDbInfo() {
        return Map.copyOf(dbInfo);
    }

    public Integer findExistingPlayer(String name) {
        ensureLookups();
        return playerLookup.get(name);
    }

    public Integer findExistingEvent(String event) {
        ensureLookups();
        return eventLookup.get(event);
    }

    public Integer findExistingSite(String site) {
        ensureLookups();
        return siteLookup.get(site);
    }

    public Integer findExistingRound(String round) {
        ensureLookups();
        return roundLookup.get(round);
    }

    public synchronized int findOrAdd(Path sn5Path, String name, int type) throws IOException {
        ensureLookups();
        String cleanName = (name != null) ? name : "";
        Integer existing = switch (type) {
            case NAME_PLAYER -> playerLookup.get(cleanName);
            case NAME_EVENT -> eventLookup.get(cleanName);
            case NAME_SITE -> siteLookup.get(cleanName);
            case NAME_ROUND -> roundLookup.get(cleanName);
            default -> null;
        };
        if (existing != null) {
            return existing;
        }

        int id = switch (type) {
            case NAME_PLAYER -> players.size();
            case NAME_EVENT -> events.size();
            case NAME_SITE -> sites.size();
            case NAME_ROUND -> rounds.size();
            default -> 0;
        };

        byte[] strBytes = cleanName.getBytes(StandardCharsets.UTF_8);
        long v = (((long) strBytes.length) << 3) | (type & 0x07);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        long temp = v;
        while ((temp & ~0x7FL) != 0) {
            baos.write((int) ((temp & 0x7F) | 0x80));
            temp >>>= 7;
        }
        baos.write((int) (temp & 0x7F));
        baos.write(strBytes);
        byte[] recordBytes = baos.toByteArray();

        if (sn5Path != null) {
            Files.write(sn5Path, recordBytes, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }

        switch (type) {
            case NAME_PLAYER -> {
                playerLookup.put(cleanName, id);
                players.addBytes(strBytes, 0, strBytes.length);
            }
            case NAME_EVENT -> {
                eventLookup.put(cleanName, id);
                events.addBytes(strBytes, 0, strBytes.length);
            }
            case NAME_SITE -> {
                siteLookup.put(cleanName, id);
                sites.addBytes(strBytes, 0, strBytes.length);
            }
            case NAME_ROUND -> {
                roundLookup.put(cleanName, id);
                rounds.addBytes(strBytes, 0, strBytes.length);
            }
        }

        return id;
    }

    public synchronized int findOrAdd(OutputStream sn5Out, String name, int type) throws IOException {
        ensureLookups();
        String cleanName;
        if (name != null) {
            cleanName = name;
        } else {
            cleanName = "";
        }
        Integer existing = switch (type) {
            case NAME_PLAYER -> playerLookup.get(cleanName);
            case NAME_EVENT -> eventLookup.get(cleanName);
            case NAME_SITE -> siteLookup.get(cleanName);
            case NAME_ROUND -> roundLookup.get(cleanName);
            default -> null;
        };
        if (existing != null) {
            return existing;
        }

        int id = switch (type) {
            case NAME_PLAYER -> players.size();
            case NAME_EVENT -> events.size();
            case NAME_SITE -> sites.size();
            case NAME_ROUND -> rounds.size();
            default -> 0;
        };

        byte[] strBytes = cleanName.getBytes(StandardCharsets.UTF_8);
        long v = (((long) strBytes.length) << 3) | (type & 0x07);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        long temp = v;
        while ((temp & ~0x7FL) != 0) {
            baos.write((int) ((temp & 0x7F) | 0x80));
            temp >>>= 7;
        }
        baos.write((int) (temp & 0x7F));
        baos.write(strBytes);
        byte[] recordBytes = baos.toByteArray();

        if (sn5Out != null) {
            sn5Out.write(recordBytes);
        }

        switch (type) {
            case NAME_PLAYER -> {
                playerLookup.put(cleanName, id);
                players.addBytes(strBytes, 0, strBytes.length);
            }
            case NAME_EVENT -> {
                eventLookup.put(cleanName, id);
                events.addBytes(strBytes, 0, strBytes.length);
            }
            case NAME_SITE -> {
                siteLookup.put(cleanName, id);
                sites.addBytes(strBytes, 0, strBytes.length);
            }
            case NAME_ROUND -> {
                roundLookup.put(cleanName, id);
                rounds.addBytes(strBytes, 0, strBytes.length);
            }
        }

        return id;
    }

    public synchronized int findOrAdd(String name, int type) {
        try {
            return findOrAdd((Path) null, name, type);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}
