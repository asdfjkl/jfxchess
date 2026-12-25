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

package org.asdfjkl.jfxchess.gui;

import com.formdev.flatlaf.util.SystemInfo;

import javax.swing.*;
import java.awt.*;
import java.awt.desktop.QuitResponse;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.lang.reflect.InvocationTargetException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

// Encapsulates macOS-specific desktop, menu bar, shortcut, and dock hooks using
// standard JDK APIs so compilation and execution stay cross-platform.
final class MacOsIntegration {

    private static final String PROP_USE_SCREEN_MENU_BAR = "apple.laf.useScreenMenuBar";
    private static final String PROP_APP_NAME = "apple.awt.application.name";
    private static final String PROP_APP_APPEARANCE = "apple.awt.application.appearance";
    private static final String PROP_JPACKAGE_APP_PATH = "jpackage.app-path";

    private static final String VALUE_TRUE = "true";
    private static final String VALUE_APP_NAME = "JFXChess";
    private static final String VALUE_APPEARANCE_SYSTEM = "system";

    record DesktopSupport(boolean nativeAbout, boolean nativeQuit) {
        static final DesktopSupport NONE = new DesktopSupport(false, false);
    }

    private MacOsIntegration() {
    }

    // Set macOS menu bar and appearance properties before AWT/Swing initializes.
    static void configureEarlyProperties() {
        if (!SystemInfo.isMacOS) {
            return;
        }
        setDefaultProperty(PROP_USE_SCREEN_MENU_BAR, VALUE_TRUE);
        setDefaultProperty(PROP_APP_NAME, VALUE_APP_NAME);
        setDefaultProperty(PROP_APP_APPEARANCE, VALUE_APPEARANCE_SYSTEM);
    }

    // True when running on macOS with the native top screen menu bar enabled.
    static boolean isScreenMenuBarActive() {
        if (!SystemInfo.isMacOS) {
            return false;
        }
        return VALUE_TRUE.equalsIgnoreCase(System.getProperty(PROP_USE_SCREEN_MENU_BAR));
    }

    // Return Cmd on macOS and Ctrl on Linux/Windows.
    static int getMenuShortcutMask() {
        try {
            return Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        } catch (HeadlessException ignored) {
            return SystemInfo.isMacOS ? InputEvent.META_DOWN_MASK : InputEvent.CTRL_DOWN_MASK;
        }
    }

    // Avoid Cmd+M (macOS Minimize Window) by using Cmd+K on macOS and Ctrl+M elsewhere.
    static int getStopEngineKeyCode() {
        if (SystemInfo.isMacOS) {
            return KeyEvent.VK_K;
        }
        return KeyEvent.VK_M;
    }

    // Register native macOS Application menu About and Quit handlers when supported.
    static DesktopSupport installDesktopHandlers(Runnable onAbout, BooleanSupplier onQuit) {
        if (!SystemInfo.isMacOS || !Desktop.isDesktopSupported()) {
            return DesktopSupport.NONE;
        }

        Desktop desktop = Desktop.getDesktop();
        boolean nativeAbout = false;
        boolean nativeQuit = false;

        if (onAbout != null && desktop.isSupported(Desktop.Action.APP_ABOUT)) {
            try {
                desktop.setAboutHandler(e -> runOnEdt(onAbout));
                nativeAbout = true;
            } catch (UnsupportedOperationException | SecurityException ignored) {
            }
        }

        if (onQuit != null && desktop.isSupported(Desktop.Action.APP_QUIT_HANDLER)) {
            try {
                desktop.setQuitHandler((e, response) -> handleQuit(onQuit, response));
                nativeQuit = true;
            } catch (UnsupportedOperationException | SecurityException ignored) {
            }
        }

        return new DesktopSupport(nativeAbout, nativeQuit);
    }

    // Set the Dock icon during direct java -jar dev runs without overriding .app .icns.
    static void installDevDockIcon(Image icon) {
        if (!SystemInfo.isMacOS || icon == null) {
            return;
        }
        if (System.getProperty(PROP_JPACKAGE_APP_PATH) != null) {
            return;
        }
        if (!Taskbar.isTaskbarSupported()) {
            return;
        }

        Taskbar taskbar = Taskbar.getTaskbar();
        if (!taskbar.isSupported(Taskbar.Feature.ICON_IMAGE)) {
            return;
        }
        try {
            taskbar.setIconImage(icon);
        } catch (UnsupportedOperationException | SecurityException ignored) {
        }
    }

    private static void setDefaultProperty(String key, String value) {
        if (System.getProperty(key) == null) {
            System.setProperty(key, value);
        }
    }

    private static void runOnEdt(Runnable action) {
        if (SwingUtilities.isEventDispatchThread()) {
            action.run();
            return;
        }
        SwingUtilities.invokeLater(action);
    }

    private static void handleQuit(BooleanSupplier onQuit, QuitResponse response) {
        if (SwingUtilities.isEventDispatchThread()) {
            if (onQuit.getAsBoolean()) {
                response.performQuit();
            } else {
                response.cancelQuit();
            }
            return;
        }

        AtomicBoolean allowQuit = new AtomicBoolean(false);
        try {
            SwingUtilities.invokeAndWait(() -> allowQuit.set(onQuit.getAsBoolean()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            response.cancelQuit();
            return;
        } catch (InvocationTargetException e) {
            response.cancelQuit();
            return;
        }
        if (allowQuit.get()) {
            response.performQuit();
        } else {
            response.cancelQuit();
        }
    }
}
