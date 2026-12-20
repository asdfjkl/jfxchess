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

import java.util.Map;

/**
 * Maven Surefire POJO entry point for the fast build-gate regression suite.
 * Delegates to Main.collectTests so CLI and Maven builds share one registry.
 * Excludes multi-minute deep Perft (--perft) and focus-stealing visible-window
 * layout restarts (--gui-window-tests).
 */
public class BuildRegressionSuiteTest {

    public void testLogicSuite() {
        runGroup("Build Gate: Logic", Main.collectTests(true, false, false, false, false, false, false));
    }

    public void testPgnSuite() {
        runGroup("Build Gate: PGN & Board Markup", Main.collectTests(false, true, false, false, false, false, false));
    }

    public void testScid5Suite() {
        runGroup("Build Gate: SCID5", Main.collectTests(false, false, false, true, false, false, false));
    }

    public void testCbhSuite() {
        runGroup("Build Gate: CBH & 2CBH", Main.collectTests(false, false, false, false, true, false, false));
    }

    public void testSessionAndGuiSuite() {
        runGroup("Build Gate: Session, Engine, Book, Report & GUI",
                Main.collectTests(false, false, true, false, false, false, false));
    }

    private static void runGroup(String name, Map<String, Runnable> tests) {
        if (!Main.runTests(name, tests)) {
            throw new AssertionError(name + " failed (see test report above)");
        }
    }
}
