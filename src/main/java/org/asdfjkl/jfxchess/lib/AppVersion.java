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

// Single source of truth for the JFXChess version across code and packagers.
// After changing MAJOR, MINOR, or PATCH, run: java build/SyncVersion.java
public final class AppVersion {

    public static final int MAJOR = 26;
    public static final int MINOR = 12;
    public static final int PATCH = 0;

    // Scales used to pack MAJOR.MINOR.PATCH into one Preferences int (e.g. 26.12.0 -> 261200).
    private static final int MAJOR_SCALE = 10000;
    private static final int MINOR_SCALE = 100;

    public static final String VERSION = MAJOR + "." + MINOR + "." + PATCH;
    public static final String MSIX_VERSION = VERSION + ".0";
    public static final int PREFS_VERSION = MAJOR * MAJOR_SCALE + MINOR * MINOR_SCALE + PATCH;

    private AppVersion() {}
}
