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
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.AbstractList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.RandomAccess;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReferenceArray;

// Chunked in-memory store of raw 56-byte .si5 records.
// Keeps ~13.5M games in ~823 byte[] slabs (<1 MiB each) with zero per-game heap objects.
final class Scid5PackedIndex {

    enum DeletedMode {
        EXCLUDE_DELETED,
        INCLUDE_DELETED
    }

    enum PublishMode {
        DEFER,
        IMMEDIATE
    }

    static final int ENTRY_SIZE = Scid5Index.INDEX_ENTRY_SIZE;
    // 16,384 games * 56 B = 917,504 B (< 1 MiB G1 humongous threshold on 4 GiB heap).
    private static final int CHUNK_SHIFT = 14;
    private static final int CHUNK_GAMES = 1 << CHUNK_SHIFT;
    private static final int CHUNK_MASK = CHUNK_GAMES - 1;
    private static final int CHUNK_BYTES = CHUNK_GAMES * ENTRY_SIZE;
    private static final int MIN_TAIL_GAMES = 64;
    private static final int CANCEL_POLL_STRIDE = 256;
    private static final int CANCEL_STRIDE_THRESHOLD = 1024;
    private static final int ROW_CACHE_SIZE = 128;
    private static final int ROW_CACHE_MASK = ROW_CACHE_SIZE - 1;

    private static final int OFF_W0 = 0;
    private static final int OFF_W1 = 4;
    private static final int OFF_W2 = 8;
    private static final int OFF_W3 = 12;
    private static final int OFF_W4 = 16;
    private static final int OFF_W5 = 20;
    private static final int OFF_W6 = 24;
    private static final int OFF_W7 = 28;
    private static final int OFF_W8 = 32;
    private static final int OFF_W9 = 36;
    private static final int OFF_W10 = 40;
    private static final int OFF_W11 = 44;
    private static final int OFF_HP = 48;

    private static final int MASK_4 = 0x0F;
    private static final int MASK_7 = 0x07;
    private static final int MASK_2 = 0x03;
    private static final int MASK_8 = 0xFF;
    private static final int MASK_10 = 0x03FF;
    private static final int MASK_12 = 0x0FFF;
    private static final int MASK_15 = 0x7FFF;
    private static final int MASK_16 = 0xFFFF;
    private static final int MASK_17 = 0x01FFFF;
    private static final int MASK_20 = 0x0FFFFF;
    private static final int MASK_22 = 0x003FFFFF;
    private static final int MASK_24 = 0x00FFFFFF;
    private static final int MASK_28 = 0x0FFFFFFF;
    private static final int MASK_31 = 0x7FFFFFFF;
    private static final long MASK_32 = 0xFFFFFFFFL;

    private static final VarHandle INT_LE =
            MethodHandles.byteArrayViewVarHandle(int[].class, ByteOrder.LITTLE_ENDIAN);
    private static final VarHandle LONG_LE =
            MethodHandles.byteArrayViewVarHandle(long[].class, ByteOrder.LITTLE_ENDIAN);

    private static final byte[][] EMPTY_CHUNKS = new byte[0][];
    private static final int[] EMPTY_INTS = new int[0];

    private byte[][] chunks = EMPTY_CHUNKS;
    private int totalGames = 0;
    private int deletedCount = 0;
    private DeletedMode deletedMode = DeletedMode.EXCLUDE_DELETED;
    private int[] activeGames = null;
    private int activeCount = 0;
    private Scid5Namebase namebase = new Scid5Namebase();
    private volatile ConcurrentHashMap<Integer, Game> modifiedGames = null;
    private volatile Snapshot snapshot = emptySnapshot();

    Scid5PackedIndex() {
    }

    private Snapshot emptySnapshot() {
        return new Snapshot(this, EMPTY_CHUNKS, 0, null, 0, namebase, null);
    }

    // Stream .si5 directly into chunk slabs without allocating a whole-file byte[].
    static Scid5PackedIndex readFile(Path si5Path,
                                     Scid5Namebase namebase,
                                     DeletedMode mode,
                                     ProgressListener listener) throws IOException {
        Scid5PackedIndex index = new Scid5PackedIndex();
        index.namebase = (namebase != null) ? namebase : new Scid5Namebase();
        index.deletedMode = (mode != null) ? mode : DeletedMode.EXCLUDE_DELETED;

        if (si5Path == null || !Files.exists(si5Path)) {
            index.publishSnapshot();
            return index;
        }

        try (FileChannel channel = FileChannel.open(si5Path, StandardOpenOption.READ)) {
            long fileSize = channel.size();
            int total = (int) (fileSize / ENTRY_SIZE);
            if (total <= 0) {
                if (listener != null && !listener.isCancelled()) {
                    listener.onProgress(100);
                }
                index.publishSnapshot();
                return index;
            }

            int numChunks = (total + CHUNK_GAMES - 1) >>> CHUNK_SHIFT;
            byte[][] loaded = new byte[numChunks][];
            int deleted = 0;
            int gamesRead = 0;
            int lastPct = -1;
            int cancelStride = (total < CANCEL_STRIDE_THRESHOLD) ? 1 : CANCEL_POLL_STRIDE;

            for (int c = 0; c < numChunks; c++) {
                if (listener != null && listener.isCancelled()) {
                    return null;
                }
                int chunkGames = Math.min(CHUNK_GAMES, total - gamesRead);
                int byteCount = chunkGames * ENTRY_SIZE;
                byte[] slab = new byte[byteCount];
                readFully(channel, slab);
                loaded[c] = slab;

                for (int i = 0; i < chunkGames; i++) {
                    if (listener != null && (i % cancelStride == 0) && listener.isCancelled()) {
                        return null;
                    }
                    int w7 = (int) INT_LE.get(slab, i * ENTRY_SIZE + OFF_W7);
                    if ((w7 & Scid5GameInfo.FLAG_DELETE) != 0) {
                        deleted++;
                    }
                }

                gamesRead += chunkGames;
                if (listener != null) {
                    int pct = (int) (((long) gamesRead * 100L) / total);
                    if (pct != lastPct) {
                        lastPct = pct;
                        listener.onProgress(pct);
                    }
                }
            }

            index.chunks = loaded;
            index.totalGames = total;
            index.deletedCount = deleted;
            index.rebuildActive();
            index.publishSnapshot();
            return index;
        }
    }

    private static void readFully(FileChannel channel, byte[] dst) throws IOException {
        ByteBuffer buf = ByteBuffer.wrap(dst);
        while (buf.hasRemaining()) {
            int n = channel.read(buf);
            if (n < 0) {
                throw new IOException("Unexpected EOF while reading .si5 index");
            }
        }
    }

    void clear() {
        chunks = EMPTY_CHUNKS;
        totalGames = 0;
        deletedCount = 0;
        activeGames = null;
        activeCount = 0;
        namebase = new Scid5Namebase();
        modifiedGames = null;
        publishSnapshot();
    }

    void setNamebase(Scid5Namebase namebase) {
        this.namebase = (namebase != null) ? namebase : new Scid5Namebase();
        publishSnapshot();
    }

    Scid5Namebase getNamebase() {
        return namebase;
    }

    int getTotalGames() {
        return totalGames;
    }

    int getActiveCount() {
        return activeCount;
    }

    DeletedMode getDeletedMode() {
        return deletedMode;
    }

    void setDeletedMode(DeletedMode mode) {
        DeletedMode next = (mode != null) ? mode : DeletedMode.EXCLUDE_DELETED;
        if (this.deletedMode == next) {
            return;
        }
        this.deletedMode = next;
        rebuildActive();
        publishSnapshot();
    }

    Snapshot getSnapshot() {
        return snapshot;
    }

    void adoptFrom(Scid5PackedIndex source) {
        this.chunks = source.chunks;
        this.totalGames = source.totalGames;
        this.deletedCount = source.deletedCount;
        this.deletedMode = source.deletedMode;
        this.activeGames = source.activeGames;
        this.activeCount = source.activeCount;
        this.namebase = source.namebase;
        this.modifiedGames = source.modifiedGames;
        publishSnapshot();
    }

    int appendRecord(byte[] record56) {
        int gameNumber = totalGames;
        int chunkIdx = gameNumber >>> CHUNK_SHIFT;
        int slotIdx = gameNumber & CHUNK_MASK;
        int byteOff = slotIdx * ENTRY_SIZE;

        byte[][] nextChunks;
        if (chunkIdx >= chunks.length) {
            nextChunks = Arrays.copyOf(chunks, chunkIdx + 1);
            int initialGames = (chunkIdx == 0) ? MIN_TAIL_GAMES : CHUNK_GAMES;
            nextChunks[chunkIdx] = new byte[initialGames * ENTRY_SIZE];
        } else {
            nextChunks = chunks.clone();
            byte[] existing = chunks[chunkIdx];
            int neededBytes = byteOff + ENTRY_SIZE;
            if (neededBytes > existing.length) {
                int currentGames = existing.length / ENTRY_SIZE;
                int grownGames = Math.min(CHUNK_GAMES, Math.max(MIN_TAIL_GAMES, currentGames * 2));
                if (grownGames <= slotIdx) {
                    grownGames = CHUNK_GAMES;
                }
                nextChunks[chunkIdx] = Arrays.copyOf(existing, grownGames * ENTRY_SIZE);
            } else {
                nextChunks[chunkIdx] = existing.clone();
            }
        }

        System.arraycopy(record56, 0, nextChunks[chunkIdx], byteOff, ENTRY_SIZE);
        chunks = nextChunks;
        totalGames = gameNumber + 1;

        boolean isDeleted = ((int) INT_LE.get(record56, OFF_W7) & Scid5GameInfo.FLAG_DELETE) != 0;
        if (isDeleted) {
            deletedCount++;
            if (deletedMode == DeletedMode.EXCLUDE_DELETED) {
                if (activeGames == null) {
                    rebuildActive();
                }
            } else {
                activeCount = totalGames;
            }
        } else {
            if (activeGames == null) {
                activeCount = totalGames;
            } else {
                appendActiveGame(gameNumber);
            }
        }

        publishSnapshot();
        return gameNumber;
    }

    // Batch append without cloning the tail chunk on every game; call finishBatch() after.
    int appendBatch(byte[] record56) {
        int gameNumber = totalGames;
        int chunkIdx = gameNumber >>> CHUNK_SHIFT;
        int slotIdx = gameNumber & CHUNK_MASK;
        int byteOff = slotIdx * ENTRY_SIZE;

        if (chunkIdx >= chunks.length) {
            chunks = Arrays.copyOf(chunks, chunkIdx + 1);
            int initialGames = (chunkIdx == 0) ? MIN_TAIL_GAMES : CHUNK_GAMES;
            chunks[chunkIdx] = new byte[initialGames * ENTRY_SIZE];
        } else {
            byte[] existing = chunks[chunkIdx];
            int neededBytes = byteOff + ENTRY_SIZE;
            if (neededBytes > existing.length) {
                int currentGames = existing.length / ENTRY_SIZE;
                int grownGames = Math.min(CHUNK_GAMES, Math.max(MIN_TAIL_GAMES, currentGames * 2));
                if (grownGames <= slotIdx) {
                    grownGames = CHUNK_GAMES;
                }
                chunks[chunkIdx] = Arrays.copyOf(existing, grownGames * ENTRY_SIZE);
            }
        }

        System.arraycopy(record56, 0, chunks[chunkIdx], byteOff, ENTRY_SIZE);
        totalGames = gameNumber + 1;

        boolean isDeleted = ((int) INT_LE.get(record56, OFF_W7) & Scid5GameInfo.FLAG_DELETE) != 0;
        if (isDeleted) {
            deletedCount++;
            if (deletedMode == DeletedMode.EXCLUDE_DELETED && activeGames == null) {
                rebuildActive();
            } else if (deletedMode == DeletedMode.INCLUDE_DELETED) {
                activeCount = totalGames;
            }
        } else {
            if (activeGames == null) {
                activeCount = totalGames;
            } else {
                appendActiveGame(gameNumber);
            }
        }

        return gameNumber;
    }

    void finishBatch() {
        publishSnapshot();
    }

    void replaceRecord(int gameNumber, byte[] record56) {
        if (gameNumber < 0 || gameNumber >= totalGames) {
            throw new IndexOutOfBoundsException("Invalid game number: " + gameNumber);
        }

        int chunkIdx = gameNumber >>> CHUNK_SHIFT;
        int byteOff = (gameNumber & CHUNK_MASK) * ENTRY_SIZE;
        boolean wasDeleted = ((int) INT_LE.get(chunks[chunkIdx], byteOff + OFF_W7)
                & Scid5GameInfo.FLAG_DELETE) != 0;
        boolean nowDeleted = ((int) INT_LE.get(record56, OFF_W7)
                & Scid5GameInfo.FLAG_DELETE) != 0;

        // Copy-on-write only the touched chunk so concurrent Snapshot readers stay consistent.
        byte[][] nextChunks = chunks.clone();
        byte[] updatedChunk = chunks[chunkIdx].clone();
        System.arraycopy(record56, 0, updatedChunk, byteOff, ENTRY_SIZE);
        nextChunks[chunkIdx] = updatedChunk;
        chunks = nextChunks;

        ConcurrentHashMap<Integer, Game> mods = modifiedGames;
        if (mods != null) {
            mods.remove(gameNumber);
        }

        if (wasDeleted != nowDeleted) {
            deletedCount += nowDeleted ? 1 : -1;
            rebuildActive();
        }
        publishSnapshot();
    }

    boolean markDeleted(int gameNumber, PublishMode publishMode) {
        if (gameNumber < 0 || gameNumber >= totalGames) {
            return false;
        }
        int chunkIdx = gameNumber >>> CHUNK_SHIFT;
        int byteOff = (gameNumber & CHUNK_MASK) * ENTRY_SIZE;
        int oldW7 = (int) INT_LE.get(chunks[chunkIdx], byteOff + OFF_W7);
        if ((oldW7 & Scid5GameInfo.FLAG_DELETE) != 0) {
            return false;
        }

        byte[][] nextChunks = chunks.clone();
        byte[] updatedChunk = chunks[chunkIdx].clone();
        INT_LE.set(updatedChunk, byteOff + OFF_W7, oldW7 | Scid5GameInfo.FLAG_DELETE);
        nextChunks[chunkIdx] = updatedChunk;
        chunks = nextChunks;

        deletedCount++;
        if (deletedMode == DeletedMode.EXCLUDE_DELETED) {
            removeActiveGame(gameNumber);
        }
        if (publishMode == PublishMode.IMMEDIATE) {
            publishSnapshot();
        }
        return true;
    }

    void patchVariationRating(int gameNumber, int rating) {
        if (gameNumber < 0 || gameNumber >= totalGames) {
            return;
        }
        int chunkIdx = gameNumber >>> CHUNK_SHIFT;
        int byteOff = (gameNumber & CHUNK_MASK) * ENTRY_SIZE;
        int w1 = (int) INT_LE.get(chunks[chunkIdx], byteOff + OFF_W1);
        int nextW1 = ((rating & MASK_4) << 28) | (w1 & MASK_28);
        INT_LE.set(chunks[chunkIdx], byteOff + OFF_W1, nextW1);
    }

    void patchStoredLine(int gameNumber, int code) {
        if (gameNumber < 0 || gameNumber >= totalGames) {
            return;
        }
        int chunkIdx = gameNumber >>> CHUNK_SHIFT;
        int byteOff = (gameNumber & CHUNK_MASK) * ENTRY_SIZE;
        int w10 = (int) INT_LE.get(chunks[chunkIdx], byteOff + OFF_W10);
        int nextW10 = ((code & MASK_8) << 24) | (w10 & MASK_24);
        INT_LE.set(chunks[chunkIdx], byteOff + OFF_W10, nextW10);
    }

    void patchFlags(int gameNumber, int flags) {
        if (gameNumber < 0 || gameNumber >= totalGames) {
            return;
        }
        int chunkIdx = gameNumber >>> CHUNK_SHIFT;
        int byteOff = (gameNumber & CHUNK_MASK) * ENTRY_SIZE;
        int w7 = (int) INT_LE.get(chunks[chunkIdx], byteOff + OFF_W7);
        int nextW7 = (w7 & ~MASK_22) | (flags & MASK_22);
        boolean wasDeleted = (w7 & Scid5GameInfo.FLAG_DELETE) != 0;
        boolean nowDeleted = (nextW7 & Scid5GameInfo.FLAG_DELETE) != 0;
        INT_LE.set(chunks[chunkIdx], byteOff + OFF_W7, nextW7);
        if (wasDeleted != nowDeleted) {
            deletedCount += nowDeleted ? 1 : -1;
            rebuildActive();
            publishSnapshot();
        }
    }

    void setModifiedGame(int gameNumber, Game game) {
        if (gameNumber < 0 || gameNumber >= totalGames || game == null) {
            return;
        }
        ConcurrentHashMap<Integer, Game> mods = modifiedGames;
        if (mods == null) {
            mods = new ConcurrentHashMap<>();
            modifiedGames = mods;
            publishSnapshot();
        }
        mods.put(gameNumber, game);
    }

    void clearModifiedGame(int gameNumber) {
        if (gameNumber < 0 || gameNumber >= totalGames) {
            return;
        }
        ConcurrentHashMap<Integer, Game> mods = modifiedGames;
        if (mods != null) {
            mods.remove(gameNumber);
        }
    }

    Game getModifiedGame(int gameNumber) {
        ConcurrentHashMap<Integer, Game> mods = modifiedGames;
        return (mods != null) ? mods.get(gameNumber) : null;
    }

    int resolveGameNumber(UUID id) {
        if (id == null || id.getMostSignificantBits() != 0L) {
            return -1;
        }
        long lsb = id.getLeastSignificantBits();
        if (lsb < 0L || lsb >= totalGames) {
            return -1;
        }
        return (int) lsb;
    }

    Scid5GameInfo materialize(int gameNumber) {
        return snapshot.materialize(gameNumber);
    }

    List<GameInfo> activeView() {
        Snapshot snap = snapshot;
        return new IndexView(snap, snap.activeGames, snap.activeCount);
    }

    List<GameInfo> allView() {
        Snapshot snap = snapshot;
        return new IndexView(snap, null, snap.totalGames);
    }

    private void rebuildActive() {
        if (deletedMode == DeletedMode.INCLUDE_DELETED || deletedCount <= 0) {
            activeGames = null;
            activeCount = totalGames;
            return;
        }
        int expected = Math.max(0, totalGames - deletedCount);
        int[] rows = new int[expected];
        int out = 0;
        for (int g = 0; g < totalGames; g++) {
            int w7 = (int) INT_LE.get(chunks[g >>> CHUNK_SHIFT], (g & CHUNK_MASK) * ENTRY_SIZE + OFF_W7);
            if ((w7 & Scid5GameInfo.FLAG_DELETE) == 0) {
                if (out == rows.length) {
                    rows = Arrays.copyOf(rows, rows.length + Math.max(16, rows.length >>> 2));
                }
                rows[out++] = g;
            }
        }
        activeGames = rows;
        activeCount = out;
    }

    private void appendActiveGame(int gameNumber) {
        if (activeCount >= activeGames.length) {
            int newCap = Math.max(16, activeGames.length + (activeGames.length >>> 1));
            activeGames = Arrays.copyOf(activeGames, newCap);
        }
        activeGames[activeCount++] = gameNumber;
    }

    private void removeActiveGame(int gameNumber) {
        if (activeGames == null) {
            rebuildActive();
            return;
        }
        int idx = Arrays.binarySearch(activeGames, 0, activeCount, gameNumber);
        if (idx < 0) {
            return;
        }
        int[] next = new int[activeCount - 1];
        if (idx > 0) {
            System.arraycopy(activeGames, 0, next, 0, idx);
        }
        int tail = activeCount - idx - 1;
        if (tail > 0) {
            System.arraycopy(activeGames, idx + 1, next, idx, tail);
        }
        activeGames = next;
        activeCount = next.length;
    }

    void publishSnapshot() {
        int[] frozenActive = (activeGames != null && activeGames.length != activeCount)
                ? Arrays.copyOf(activeGames, activeCount)
                : activeGames;
        if (activeGames != null && frozenActive != activeGames) {
            activeGames = frozenActive;
        }
        snapshot = new Snapshot(this, chunks, totalGames, frozenActive, activeCount, namebase, modifiedGames);
    }

    // Immutable lock-free view consumed by concurrent search workers and virtual lists.
    static final class Snapshot {

        final Scid5PackedIndex owner;
        final byte[][] chunks;
        final int totalGames;
        final int[] activeGames;
        final int activeCount;
        final Scid5Namebase namebase;
        final Map<Integer, Game> modifiedGames;
        // Lazily allocated 128-slot direct-mapped cache avoids re-materializing visible JTable rows
        // across 8 column lookups while keeping Snapshot identity consistent for concurrent readers.
        private volatile AtomicReferenceArray<Scid5GameInfo> rowCache;

        Snapshot(Scid5PackedIndex owner,
                 byte[][] chunks,
                 int totalGames,
                 int[] activeGames,
                 int activeCount,
                 Scid5Namebase namebase,
                 Map<Integer, Game> modifiedGames) {
            this.owner = owner;
            this.chunks = chunks;
            this.totalGames = totalGames;
            this.activeGames = activeGames;
            this.activeCount = activeCount;
            this.namebase = namebase;
            this.modifiedGames = modifiedGames;
        }

        int activeGameAt(int row) {
            return (activeGames == null) ? row : activeGames[row];
        }

        boolean isActiveIdentity() {
            return activeGames == null;
        }

        Game getModifiedGame(int gameNumber) {
            Map<Integer, Game> mods = modifiedGames;
            if (mods == null || mods.isEmpty()) {
                return null;
            }
            return mods.get(gameNumber);
        }

        int readW0(int gameNumber) {
            return (int) INT_LE.get(chunks[gameNumber >>> CHUNK_SHIFT],
                    (gameNumber & CHUNK_MASK) * ENTRY_SIZE + OFF_W0);
        }

        int readW1(int gameNumber) {
            return (int) INT_LE.get(chunks[gameNumber >>> CHUNK_SHIFT],
                    (gameNumber & CHUNK_MASK) * ENTRY_SIZE + OFF_W1);
        }

        int readW2(int gameNumber) {
            return (int) INT_LE.get(chunks[gameNumber >>> CHUNK_SHIFT],
                    (gameNumber & CHUNK_MASK) * ENTRY_SIZE + OFF_W2);
        }

        int readW3(int gameNumber) {
            return (int) INT_LE.get(chunks[gameNumber >>> CHUNK_SHIFT],
                    (gameNumber & CHUNK_MASK) * ENTRY_SIZE + OFF_W3);
        }

        int readW4(int gameNumber) {
            return (int) INT_LE.get(chunks[gameNumber >>> CHUNK_SHIFT],
                    (gameNumber & CHUNK_MASK) * ENTRY_SIZE + OFF_W4);
        }

        int readW5(int gameNumber) {
            return (int) INT_LE.get(chunks[gameNumber >>> CHUNK_SHIFT],
                    (gameNumber & CHUNK_MASK) * ENTRY_SIZE + OFF_W5);
        }

        int readW6(int gameNumber) {
            return (int) INT_LE.get(chunks[gameNumber >>> CHUNK_SHIFT],
                    (gameNumber & CHUNK_MASK) * ENTRY_SIZE + OFF_W6);
        }

        int readW7(int gameNumber) {
            return (int) INT_LE.get(chunks[gameNumber >>> CHUNK_SHIFT],
                    (gameNumber & CHUNK_MASK) * ENTRY_SIZE + OFF_W7);
        }

        int readW8(int gameNumber) {
            return (int) INT_LE.get(chunks[gameNumber >>> CHUNK_SHIFT],
                    (gameNumber & CHUNK_MASK) * ENTRY_SIZE + OFF_W8);
        }

        int readW9(int gameNumber) {
            return (int) INT_LE.get(chunks[gameNumber >>> CHUNK_SHIFT],
                    (gameNumber & CHUNK_MASK) * ENTRY_SIZE + OFF_W9);
        }

        int readW10(int gameNumber) {
            return (int) INT_LE.get(chunks[gameNumber >>> CHUNK_SHIFT],
                    (gameNumber & CHUNK_MASK) * ENTRY_SIZE + OFF_W10);
        }

        int readW11(int gameNumber) {
            return (int) INT_LE.get(chunks[gameNumber >>> CHUNK_SHIFT],
                    (gameNumber & CHUNK_MASK) * ENTRY_SIZE + OFF_W11);
        }

        long readHpPacked(int gameNumber) {
            long raw = (long) LONG_LE.get(chunks[gameNumber >>> CHUNK_SHIFT],
                    (gameNumber & CHUNK_MASK) * ENTRY_SIZE + OFF_HP);
            return Long.reverseBytes(raw);
        }

        int whiteId(int gameNumber) {
            return readW0(gameNumber) & MASK_28;
        }

        int blackId(int gameNumber) {
            return readW1(gameNumber) & MASK_28;
        }

        int variationRating(int gameNumber) {
            return (readW1(gameNumber) >>> 28) & MASK_4;
        }

        int eventId(int gameNumber) {
            return readW2(gameNumber) & MASK_28;
        }

        int siteId(int gameNumber) {
            return readW3(gameNumber);
        }

        int variant(int gameNumber) {
            return (readW4(gameNumber) >>> 31) & 1;
        }

        int whiteElo(int gameNumber) {
            return (readW5(gameNumber) >>> 20) & MASK_12;
        }

        int gameDate(int gameNumber) {
            return readW5(gameNumber) & MASK_20;
        }

        int blackElo(int gameNumber) {
            return (readW6(gameNumber) >>> 20) & MASK_12;
        }

        int flags(int gameNumber) {
            return readW7(gameNumber) & MASK_22;
        }

        int sg5Length(int gameNumber) {
            return (readW8(gameNumber) >>> 15) & MASK_17;
        }

        long sg5Offset(int gameNumber) {
            byte[] chunk = chunks[gameNumber >>> CHUNK_SHIFT];
            int base = (gameNumber & CHUNK_MASK) * ENTRY_SIZE;
            int w8 = (int) INT_LE.get(chunk, base + OFF_W8);
            int w9 = (int) INT_LE.get(chunk, base + OFF_W9);
            long high = w8 & MASK_15;
            long low = w9 & MASK_32;
            return (high << 32) | low;
        }

        int storedLineCode(int gameNumber) {
            return (readW10(gameNumber) >>> 24) & MASK_8;
        }

        int finalMatSig(int gameNumber) {
            return readW10(gameNumber) & MASK_24;
        }

        int homePawnCount(int gameNumber) {
            return (readW11(gameNumber) >>> 24) & MASK_8;
        }

        int resultCode(int gameNumber) {
            return (readW11(gameNumber) >>> 16) & MASK_2;
        }

        Scid5GameInfo materialize(int gameNumber) {
            AtomicReferenceArray<Scid5GameInfo> cache = rowCache;
            int slot = gameNumber & ROW_CACHE_MASK;
            if (cache != null) {
                Scid5GameInfo cached = cache.get(slot);
                if (cached != null && cached.getGameNumber() == gameNumber) {
                    return cached;
                }
            }

            Scid5GameInfo fresh = decodeFlyweight(gameNumber);
            if (cache == null) {
                cache = getOrCreateRowCache();
            }
            cache.set(slot, fresh);
            return fresh;
        }

        private AtomicReferenceArray<Scid5GameInfo> getOrCreateRowCache() {
            AtomicReferenceArray<Scid5GameInfo> cache = rowCache;
            if (cache != null) {
                return cache;
            }
            synchronized (this) {
                if (rowCache == null) {
                    rowCache = new AtomicReferenceArray<>(ROW_CACHE_SIZE);
                }
                return rowCache;
            }
        }

        private Scid5GameInfo decodeFlyweight(int gameNumber) {
            byte[] chunk = chunks[gameNumber >>> CHUNK_SHIFT];
            int base = (gameNumber & CHUNK_MASK) * ENTRY_SIZE;

            int w0 = (int) INT_LE.get(chunk, base + OFF_W0);
            int w1 = (int) INT_LE.get(chunk, base + OFF_W1);
            int w2 = (int) INT_LE.get(chunk, base + OFF_W2);
            int w3 = (int) INT_LE.get(chunk, base + OFF_W3);
            int w4 = (int) INT_LE.get(chunk, base + OFF_W4);
            int w5 = (int) INT_LE.get(chunk, base + OFF_W5);
            int w6 = (int) INT_LE.get(chunk, base + OFF_W6);
            int w7 = (int) INT_LE.get(chunk, base + OFF_W7);
            int w8 = (int) INT_LE.get(chunk, base + OFF_W8);
            int w9 = (int) INT_LE.get(chunk, base + OFF_W9);
            int w10 = (int) INT_LE.get(chunk, base + OFF_W10);
            int w11 = (int) INT_LE.get(chunk, base + OFF_W11);
            long hpPacked = Long.reverseBytes((long) LONG_LE.get(chunk, base + OFF_HP));

            long sg5Off = (((long) (w8 & MASK_15)) << 32) | (w9 & MASK_32);
            Game modGame = getModifiedGame(gameNumber);

            return Scid5GameInfo.fromPacked(
                    owner,
                    namebase,
                    gameNumber,
                    sg5Off,
                    (w8 >>> 15) & MASK_17,
                    w0 & MASK_28,
                    w1 & MASK_28,
                    w2 & MASK_28,
                    w3,
                    w4 & MASK_31,
                    (w4 >>> 31) & 1,
                    (w5 >>> 20) & MASK_12,
                    (w6 >>> 20) & MASK_12,
                    (w11 >>> 21) & MASK_7,
                    (w11 >>> 18) & MASK_7,
                    w5 & MASK_20,
                    w6 & MASK_20,
                    (w7 >>> 22) & MASK_10,
                    w7 & MASK_22,
                    (w10 >>> 24) & MASK_8,
                    w10 & MASK_24,
                    (w11 >>> 24) & MASK_8,
                    hpPacked,
                    w11 & MASK_16,
                    (w11 >>> 16) & MASK_2,
                    (w0 >>> 28) & MASK_4,
                    (w1 >>> 28) & MASK_4,
                    (w2 >>> 28) & MASK_4,
                    modGame
            );
        }

        IndexView viewForRows(int[] rows) {
            if (rows == null || rows.length == 0) {
                return new IndexView(this, EMPTY_INTS, 0);
            }
            return new IndexView(this, rows, rows.length);
        }

        IndexView activeView() {
            return new IndexView(this, activeGames, activeCount);
        }
    }

    // Virtual RandomAccess List<GameInfo> backed by packed .si5 chunks; zero bulk materialization.
    static final class IndexView extends AbstractList<GameInfo> implements RandomAccess {

        private final Snapshot snap;
        private final int[] rows;
        private final int count;

        IndexView(Snapshot snap, int[] rows, int count) {
            this.snap = snap;
            this.rows = rows;
            this.count = count;
        }

        @Override
        public int size() {
            return count;
        }

        @Override
        public GameInfo get(int index) {
            if (index < 0 || index >= count) {
                throw new IndexOutOfBoundsException("Index " + index + " out of bounds for length " + count);
            }
            int gameNumber = (rows == null) ? index : rows[index];
            return snap.materialize(gameNumber);
        }

        @Override
        public int indexOf(Object o) {
            if (!(o instanceof GameInfo gi)) {
                return -1;
            }
            return indexOfId(gi.getId());
        }

        int indexOfId(UUID id) {
            if (id == null || id.getMostSignificantBits() != 0L) {
                return -1;
            }
            long lsb = id.getLeastSignificantBits();
            if (lsb < 0L || lsb >= snap.totalGames) {
                return -1;
            }
            int gameNumber = (int) lsb;
            if (rows == null) {
                return (gameNumber < count) ? gameNumber : -1;
            }
            int pos = Arrays.binarySearch(rows, 0, count, gameNumber);
            return (pos >= 0) ? pos : -1;
        }

        boolean belongsTo(Scid5PackedIndex store) {
            return snap.owner == store;
        }

        Snapshot snapshot() {
            return snap;
        }

        int gameNumberAt(int row) {
            return (rows == null) ? row : rows[row];
        }
    }

    // Growable primitive int[] builder for search hits and Phase-1 candidates.
    static final class IntList {

        private static final int INIT_CAP = 64;

        private int[] data = EMPTY_INTS;
        private int size = 0;

        void add(int value) {
            if (size >= data.length) {
                int newCap = (data.length == 0)
                        ? INIT_CAP
                        : (data.length + (data.length >>> 1));
                data = Arrays.copyOf(data, Math.max(newCap, size + 1));
            }
            data[size++] = value;
        }

        void addAll(IntList other) {
            if (other == null || other.size == 0) {
                return;
            }
            int needed = size + other.size;
            if (needed > data.length) {
                int grown = Math.max(needed, data.length + (data.length >>> 1));
                data = Arrays.copyOf(data, grown);
            }
            System.arraycopy(other.data, 0, data, size, other.size);
            size = needed;
        }

        int size() {
            return size;
        }

        boolean isEmpty() {
            return size == 0;
        }

        int get(int index) {
            return data[index];
        }

        int[] toArray() {
            if (size == 0) {
                return EMPTY_INTS;
            }
            if (size == data.length) {
                return data;
            }
            return Arrays.copyOf(data, size);
        }
    }
}
