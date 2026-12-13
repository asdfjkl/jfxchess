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
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;

// Per-thread adaptive reader for .sg5 game blobs.
// Dense scans use a 256 KiB sliding window; sparse scans read exact slices.
final class Scid5BlockReader {

    enum ReadMode {
        DIRECT,
        BUFFERED
    }

    static final int WINDOW_SIZE = 256 * 1024;
    static final long DENSE_GAP_BYTES = 64L * 1024L;
    private static final long OUTLIER_JUMP_BYTES = 2L * 1024L * 1024L;
    private static final int MAX_OUTLIER_STREAK = 4;
    private static final int INITIAL_SCRATCH_BYTES = 16 * 1024;

    private final FileChannel channel;
    private final ReadMode mode;
    private final byte[] window;

    private long windowStart = -1L;
    private int windowLen = 0;
    private int outlierStreak = 0;

    private byte[] scratch = new byte[INITIAL_SCRATCH_BYTES];
    private byte[] lastData;
    private int lastOffset;
    private int lastLength;

    Scid5BlockReader(FileChannel channel, ReadMode mode) {
        this.channel = channel;
        this.mode = mode;
        this.window = (mode == ReadMode.BUFFERED) ? new byte[WINDOW_SIZE] : null;
    }

    static ReadMode chooseMode(long fileSize, int candidateCount) {
        if (fileSize <= 0L || candidateCount <= 0) {
            return ReadMode.DIRECT;
        }
        long avgGap = fileSize / candidateCount;
        return (avgGap <= DENSE_GAP_BYTES) ? ReadMode.BUFFERED : ReadMode.DIRECT;
    }

    boolean readSlice(long offset, int length) {
        if (channel == null || offset < 0L || length <= 0) {
            return false;
        }

        if (mode == ReadMode.DIRECT || length > WINDOW_SIZE) {
            return readScratch(offset, length);
        }

        if (windowStart >= 0L) {
            long windowEnd = windowStart + windowLen;
            if (offset >= windowStart && (offset + length) <= windowEnd) {
                outlierStreak = 0;
                lastData = window;
                lastOffset = (int) (offset - windowStart);
                lastLength = length;
                return true;
            }

            // Isolate out-of-order replaced games without evicting the active sequential window.
            boolean isOutlier = (offset < windowStart) || ((offset - windowEnd) > OUTLIER_JUMP_BYTES);
            if (isOutlier && outlierStreak < MAX_OUTLIER_STREAK) {
                outlierStreak++;
                return readScratch(offset, length);
            }
        }

        return refillWindow(offset, length);
    }

    byte[] getData() {
        return lastData;
    }

    int getOffset() {
        return lastOffset;
    }

    int getLength() {
        return lastLength;
    }

    private boolean refillWindow(long offset, int requiredLen) {
        int total = readFully(offset, window, WINDOW_SIZE);
        if (total < requiredLen) {
            windowStart = -1L;
            windowLen = 0;
            return false;
        }

        windowStart = offset;
        windowLen = total;
        outlierStreak = 0;
        lastData = window;
        lastOffset = 0;
        lastLength = requiredLen;
        return true;
    }

    private boolean readScratch(long offset, int length) {
        if (scratch.length < length) {
            scratch = new byte[Math.max(length, scratch.length * 2)];
        }

        int total = readFully(offset, scratch, length);
        if (total < length) {
            return false;
        }

        lastData = scratch;
        lastOffset = 0;
        lastLength = length;
        return true;
    }

    private int readFully(long offset, byte[] dst, int maxLen) {
        ByteBuffer bb = ByteBuffer.wrap(dst, 0, maxLen);
        long pos = offset;
        int total = 0;
        try {
            while (bb.hasRemaining()) {
                int n = channel.read(bb, pos);
                if (n <= 0) {
                    break;
                }
                pos += n;
                total += n;
            }
        } catch (IOException e) {
            return -1;
        }
        return total;
    }
}
