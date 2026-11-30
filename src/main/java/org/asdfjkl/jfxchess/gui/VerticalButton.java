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

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

// 90-degree rotated toggle button for the right-edge tool-window rail.
public class VerticalButton extends JToggleButton {

    private static final int STRIP_WIDTH_BASE = 28;
    private static final int PAD_V_BASE = 10;
    private static final int ICON_TEXT_GAP_BASE = 6;
    private static final int ACCENT_WIDTH_BASE = 3;
    private static final int ACTIVE_BG_ALPHA = 38;
    private static final int HOVER_BG_ALPHA = 24;
    private static final double ROTATE_CW_RADIANS = Math.PI / 2.0;
    private static final Color FALLBACK_ACCENT = new Color(53, 116, 240);

    private boolean hovered = false;

    public VerticalButton(String text, Icon icon) {
        super(text, icon);

        setFocusable(false);
        setContentAreaFilled(false);
        setBorderPainted(false);
        setOpaque(false);
        setAlignmentX(Component.CENTER_ALIGNMENT);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                if (!isEnabled()) {
                    return;
                }
                hovered = true;
                repaint();
            }

            @Override
            public void mouseExited(MouseEvent e) {
                if (!hovered) {
                    return;
                }
                hovered = false;
                repaint();
            }
        });
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);

        if (!enabled) {
            hovered = false;
            setCursor(Cursor.getDefaultCursor());
        } else {
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        repaint();
    }

    @Override
    public Dimension getPreferredSize() {
        Font font = getFont();
        if (font == null) {
            font = UIManager.getFont("Label.font");
        }

        FontMetrics fm = getFontMetrics(font);
        String text = getText() != null ? getText() : "";
        int textWidth = fm.stringWidth(text);

        int iconHeight = 0;
        Icon icon = getIcon();
        if (icon != null) {
            iconHeight = icon.getIconHeight() + HighDPIHelper.scaleUI(ICON_TEXT_GAP_BASE);
        }

        int padV = HighDPIHelper.scaleUI(PAD_V_BASE);
        int width = HighDPIHelper.scaleUI(STRIP_WIDTH_BASE);
        int height = textWidth + iconHeight + (2 * padV);

        return new Dimension(width, height);
    }

    @Override
    public Dimension getMinimumSize() {
        return getPreferredSize();
    }

    @Override
    public Dimension getMaximumSize() {
        return getPreferredSize();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(
                    RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON
            );
            g2.setRenderingHint(
                    RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON
            );

            int w = getWidth();
            int h = getHeight();
            Color accent = resolveAccentColor();

            if (isEnabled() && isSelected()) {
                g2.setColor(withAlpha(accent, ACTIVE_BG_ALPHA));
                g2.fillRect(0, 0, w, h);

                int accentW = HighDPIHelper.scaleUI(ACCENT_WIDTH_BASE);
                g2.setColor(accent);
                g2.fillRect(w - accentW, 0, accentW, h);
            } else if (isEnabled() && hovered) {
                g2.setColor(withAlpha(accent, HOVER_BG_ALPHA));
                g2.fillRect(0, 0, w, h);
            }

            int yCursor = HighDPIHelper.scaleUI(PAD_V_BASE);

            Icon icon = resolvePaintIcon();
            if (icon != null) {
                int iconX = (w - icon.getIconWidth()) / 2;
                icon.paintIcon(this, g2, iconX, yCursor);
                yCursor += icon.getIconHeight() + HighDPIHelper.scaleUI(ICON_TEXT_GAP_BASE);
            }

            String text = getText();
            if (text != null && !text.isEmpty()) {
                g2.setFont(getFont());
                g2.setColor(resolveTextColor());

                FontMetrics fm = g2.getFontMetrics();
                int baselineX = (w - fm.getAscent() + fm.getDescent()) / 2;

                g2.translate(baselineX, yCursor);
                g2.rotate(ROTATE_CW_RADIANS);
                g2.drawString(text, 0, 0);
            }
        } finally {
            g2.dispose();
        }
    }

    private Icon resolvePaintIcon() {
        if (!isEnabled()) {
            Icon disabledIcon = getDisabledIcon();
            if (disabledIcon != null) {
                return disabledIcon;
            }
        }
        return getIcon();
    }

    private Color resolveAccentColor() {
        Color color = UIManager.getColor("Component.focusColor");
        if (color != null) {
            return color;
        }

        color = UIManager.getColor("List.selectionBackground");
        if (color != null) {
            return color;
        }

        return FALLBACK_ACCENT;
    }

    private Color resolveTextColor() {
        if (!isEnabled()) {
            Color disabled = UIManager.getColor("Label.disabledForeground");
            return disabled != null ? disabled : Color.GRAY;
        }

        Color fg = UIManager.getColor("Label.foreground");
        return fg != null ? fg : Color.BLACK;
    }

    private static Color withAlpha(Color base, int alpha) {
        return new Color(base.getRed(), base.getGreen(), base.getBlue(), alpha);
    }
}
