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

// Fixed-memory 3-row saturating Count-Min Sketch keyed by position Zobrist hash.
// Guarantees zero false negatives: estimate(key) >= true position count.
final class PositionCountSketch {

    private static final int BYTE_ROW_BITS = 25;
    private static final int SHORT_ROW_BITS = 24;
    private static final int INT_ROW_BITS = 23;

    private static final int MAX_BYTE_THRESHOLD = 254;
    private static final int MAX_SHORT_THRESHOLD = 65534;
    private static final int BYTE_MASK = 0xFF;
    private static final int SHORT_MASK = 0xFFFF;

    private static final long HASH_MULT_1 = 0x9E3779B97F4A7C15L;
    private static final long HASH_MULT_2 = 0xBF58476D1CE4E5B9L;
    private static final int HASH_SHIFT_HIGH = 32;
    private static final int HASH_MIX_SHIFT = 33;

    private enum CounterWidth {
        BYTE,
        SHORT,
        INT
    }

    private final CounterWidth width;
    private final int minCount;
    private final int cap;
    private final int mask;

    private final byte[] byteRow0;
    private final byte[] byteRow1;
    private final byte[] byteRow2;

    private final short[] shortRow0;
    private final short[] shortRow1;
    private final short[] shortRow2;

    private final int[] intRow0;
    private final int[] intRow1;
    private final int[] intRow2;

    PositionCountSketch(int minCount) {
        this(minCount, defaultRowBits(minCount));
    }

    PositionCountSketch(int minCount, int rowBits) {
        this.minCount = Math.max(0, minCount);
        this.cap = (this.minCount == Integer.MAX_VALUE) ? Integer.MAX_VALUE : (this.minCount + 1);
        this.width = selectWidth(this.minCount);
        int size = 1 << rowBits;
        this.mask = size - 1;

        if (width == CounterWidth.BYTE) {
            this.byteRow0 = new byte[size];
            this.byteRow1 = new byte[size];
            this.byteRow2 = new byte[size];
            this.shortRow0 = null;
            this.shortRow1 = null;
            this.shortRow2 = null;
            this.intRow0 = null;
            this.intRow1 = null;
            this.intRow2 = null;
        } else if (width == CounterWidth.SHORT) {
            this.byteRow0 = null;
            this.byteRow1 = null;
            this.byteRow2 = null;
            this.shortRow0 = new short[size];
            this.shortRow1 = new short[size];
            this.shortRow2 = new short[size];
            this.intRow0 = null;
            this.intRow1 = null;
            this.intRow2 = null;
        } else {
            this.byteRow0 = null;
            this.byteRow1 = null;
            this.byteRow2 = null;
            this.shortRow0 = null;
            this.shortRow1 = null;
            this.shortRow2 = null;
            this.intRow0 = new int[size];
            this.intRow1 = new int[size];
            this.intRow2 = new int[size];
        }
    }

    private static CounterWidth selectWidth(int minCount) {
        if (minCount <= MAX_BYTE_THRESHOLD) {
            return CounterWidth.BYTE;
        }
        if (minCount <= MAX_SHORT_THRESHOLD) {
            return CounterWidth.SHORT;
        }
        return CounterWidth.INT;
    }

    private static int defaultRowBits(int minCount) {
        CounterWidth w = selectWidth(minCount);
        if (w == CounterWidth.BYTE) {
            return BYTE_ROW_BITS;
        }
        if (w == CounterWidth.SHORT) {
            return SHORT_ROW_BITS;
        }
        return INT_ROW_BITS;
    }

    void add(long key) {
        int i0 = index0(key);
        int i1 = index1(key);
        int i2 = index2(key);

        if (width == CounterWidth.BYTE) {
            int v0 = byteRow0[i0] & BYTE_MASK;
            if (v0 < cap) {
                byteRow0[i0] = (byte) (v0 + 1);
            }
            int v1 = byteRow1[i1] & BYTE_MASK;
            if (v1 < cap) {
                byteRow1[i1] = (byte) (v1 + 1);
            }
            int v2 = byteRow2[i2] & BYTE_MASK;
            if (v2 < cap) {
                byteRow2[i2] = (byte) (v2 + 1);
            }
            return;
        }

        if (width == CounterWidth.SHORT) {
            int v0 = shortRow0[i0] & SHORT_MASK;
            if (v0 < cap) {
                shortRow0[i0] = (short) (v0 + 1);
            }
            int v1 = shortRow1[i1] & SHORT_MASK;
            if (v1 < cap) {
                shortRow1[i1] = (short) (v1 + 1);
            }
            int v2 = shortRow2[i2] & SHORT_MASK;
            if (v2 < cap) {
                shortRow2[i2] = (short) (v2 + 1);
            }
            return;
        }

        if (intRow0[i0] < cap) {
            intRow0[i0]++;
        }
        if (intRow1[i1] < cap) {
            intRow1[i1]++;
        }
        if (intRow2[i2] < cap) {
            intRow2[i2]++;
        }
    }

    // Short-circuit check: returns false if position definitely occurred <= minCount times.
    boolean mayExceedMin(long key) {
        if (width == CounterWidth.BYTE) {
            if ((byteRow0[index0(key)] & BYTE_MASK) <= minCount) {
                return false;
            }
            if ((byteRow1[index1(key)] & BYTE_MASK) <= minCount) {
                return false;
            }
            return (byteRow2[index2(key)] & BYTE_MASK) > minCount;
        }

        if (width == CounterWidth.SHORT) {
            if ((shortRow0[index0(key)] & SHORT_MASK) <= minCount) {
                return false;
            }
            if ((shortRow1[index1(key)] & SHORT_MASK) <= minCount) {
                return false;
            }
            return (shortRow2[index2(key)] & SHORT_MASK) > minCount;
        }

        if (intRow0[index0(key)] <= minCount) {
            return false;
        }
        if (intRow1[index1(key)] <= minCount) {
            return false;
        }
        return intRow2[index2(key)] > minCount;
    }

    private int index0(long key) {
        return (int) key & mask;
    }

    private int index1(long key) {
        return (int) ((key * HASH_MULT_1) >>> HASH_SHIFT_HIGH) & mask;
    }

    private int index2(long key) {
        long mixed = (key ^ (key >>> HASH_MIX_SHIFT)) * HASH_MULT_2;
        return (int) (mixed >>> HASH_SHIFT_HIGH) & mask;
    }
}
