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

import java.util.Objects;

// Immutable size and move-pruning configuration for opening book generation.
public final class BookBuildOptions {

    public static final int DEFAULT_MAX_PLIES = 24;
    public static final int MIN_PLIES = 1;
    public static final int MAX_PLIES = 500;

    public static final int DEFAULT_MIN_COUNT = 100;
    public static final int MIN_MOVE_COUNT = 1;
    public static final int MAX_MOVE_COUNT = 1_000_000;

    public static final int DEFAULT_MIN_PERCENT = 5;
    public static final int MIN_MOVE_PERCENT = 1;
    public static final int MAX_MOVE_PERCENT = 99;

    public enum DepthMode {
        FULL,
        FIXED_PLIES
    }

    public enum CountFilterMode {
        DISABLED,
        EXCLUDE_AT_MOST
    }

    public enum PercentFilterMode {
        DISABLED,
        EXCLUDE_AT_MOST
    }

    private final DepthMode depthMode;
    private final int maxPlies;
    private final CountFilterMode countFilterMode;
    private final int minMoveCount;
    private final PercentFilterMode percentFilterMode;
    private final int minMovePercent;

    public BookBuildOptions(DepthMode depthMode,
                            int maxPlies,
                            CountFilterMode countFilterMode,
                            int minMoveCount,
                            PercentFilterMode percentFilterMode,
                            int minMovePercent) {
        this.depthMode = Objects.requireNonNull(depthMode, "depthMode");
        this.countFilterMode = Objects.requireNonNull(countFilterMode, "countFilterMode");
        this.percentFilterMode = Objects.requireNonNull(percentFilterMode, "percentFilterMode");
        this.maxPlies = Math.max(MIN_PLIES, maxPlies);
        this.minMoveCount = Math.max(MIN_MOVE_COUNT, minMoveCount);
        this.minMovePercent = Math.max(MIN_MOVE_PERCENT, Math.min(MAX_MOVE_PERCENT, minMovePercent));
    }

    public DepthMode getDepthMode() {
        return depthMode;
    }

    public int getMaxPlies() {
        return maxPlies;
    }

    public CountFilterMode getCountFilterMode() {
        return countFilterMode;
    }

    public int getMinMoveCount() {
        return minMoveCount;
    }

    public PercentFilterMode getPercentFilterMode() {
        return percentFilterMode;
    }

    public int getMinMovePercent() {
        return minMovePercent;
    }
}
