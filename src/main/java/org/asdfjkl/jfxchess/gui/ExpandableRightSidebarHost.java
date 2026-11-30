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
import java.util.function.Consumer;
import java.util.function.IntConsumer;

// Docked push-sidebar container with a permanent right-edge vertical toggle rail.
//
//   Collapsed: centerHost -> mainComponent            | rightRail
//   Expanded:  centerHost -> split(main, sidebar)     | rightRail
public class ExpandableRightSidebarHost extends JPanel {

    private static final int DEFAULT_SIDEBAR_WIDTH = 420;
    private static final int MIN_SIDEBAR_WIDTH = 180;
    private static final int MIN_MAIN_WIDTH = 220;
    private static final int MIN_SIDEBAR_HEIGHT = 100;
    private static final int DIVIDER_SIZE_BASE = 5;
    private static final int RAIL_TOP_STRUT_BASE = 8;
    private static final int BORDER_PX = 1;

    private final JComponent mainComponent;
    private final JComponent sidebarComponent;
    private final JPanel centerHost;
    private final JPanel rightRail;
    private final VerticalButton railButton;
    private final JSplitPane outerSplitPane;
    private final Consumer<SidebarState> onToggleRequest;
    private final IntConsumer onWidthChanged;

    private SidebarState state = SidebarState.COLLAPSED;
    private int lastSidebarWidth = DEFAULT_SIDEBAR_WIDTH;
    private boolean adjustingDivider = false;

    public ExpandableRightSidebarHost(JComponent mainComponent,
                                      JComponent sidebarComponent,
                                      String railLabel,
                                      Icon railIcon,
                                      Consumer<SidebarState> onToggleRequest,
                                      IntConsumer onWidthChanged) {
        super(new BorderLayout());

        this.mainComponent = mainComponent;
        this.sidebarComponent = sidebarComponent;
        this.onToggleRequest = onToggleRequest;
        this.onWidthChanged = onWidthChanged;

        sidebarComponent.setMinimumSize(
                new Dimension(getMinSidebarWidth(), MIN_SIDEBAR_HEIGHT)
        );

        outerSplitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        outerSplitPane.setContinuousLayout(true);
        outerSplitPane.setResizeWeight(1.0);
        outerSplitPane.setBorder(null);
        outerSplitPane.setDividerSize(HighDPIHelper.scaleUI(DIVIDER_SIZE_BASE));
        outerSplitPane.setOneTouchExpandable(false);
        outerSplitPane.addPropertyChangeListener(
                JSplitPane.DIVIDER_LOCATION_PROPERTY,
                evt -> onDividerMoved()
        );

        centerHost = new JPanel(new BorderLayout());
        centerHost.add(mainComponent, BorderLayout.CENTER);

        railButton = new VerticalButton(railLabel, railIcon);
        railButton.setToolTipText(railLabel);
        railButton.addActionListener(e -> handleRailClick());

        rightRail = new JPanel();
        rightRail.setLayout(new BoxLayout(rightRail, BoxLayout.Y_AXIS));
        rightRail.add(Box.createVerticalStrut(HighDPIHelper.scaleUI(RAIL_TOP_STRUT_BASE)));
        rightRail.add(railButton);
        rightRail.add(Box.createVerticalGlue());
        applyRailBorder();

        add(centerHost, BorderLayout.CENTER);
        add(rightRail, BorderLayout.EAST);
    }

    public SidebarState getState() {
        return state;
    }

    public void setState(SidebarState target) {
        if (target == null || this.state == target) {
            return;
        }

        if (target == SidebarState.COLLAPSED) {
            collapseSidebar();
        } else {
            expandSidebar();
        }

        this.state = target;
        railButton.setSelected(target == SidebarState.EXPANDED);

        centerHost.revalidate();
        centerHost.repaint();
    }

    public void setRailState(RailState railState) {
        if (railState == null) {
            return;
        }

        boolean enabled = (railState == RailState.ENABLED);
        railButton.setEnabled(enabled);
        if (!enabled) {
            railButton.setSelected(false);
        }
    }

    public boolean isRailEnabled() {
        return railButton.isEnabled();
    }

    public boolean isOuterSplitAttached() {
        return outerSplitPane.getParent() == centerHost;
    }

    public int getSidebarWidth() {
        return lastSidebarWidth;
    }

    public void setSidebarWidth(int width) {
        int clamped = Math.max(getMinSidebarWidth(), width);
        lastSidebarWidth = clamped;

        if (state == SidebarState.EXPANDED) {
            applyDividerLocation();
        }
    }

    public void resetWidth() {
        setSidebarWidth(DEFAULT_SIDEBAR_WIDTH);
    }

    // Refresh Look & Feel on components currently detached from the frame hierarchy.
    public void updateDetachedUI() {
        applyRailBorder();

        if (state == SidebarState.COLLAPSED) {
            SwingUtilities.updateComponentTreeUI(outerSplitPane);
            SwingUtilities.updateComponentTreeUI(sidebarComponent);
        }
    }

    @Override
    public void updateUI() {
        super.updateUI();
        if (rightRail != null) {
            applyRailBorder();
        }
    }

    private void handleRailClick() {
        SidebarState requested = (state == SidebarState.EXPANDED)
                ? SidebarState.COLLAPSED
                : SidebarState.EXPANDED;

        // Keep button synchronized to authoritative state until model confirms.
        railButton.setSelected(state == SidebarState.EXPANDED);

        if (onToggleRequest != null) {
            onToggleRequest.accept(requested);
        } else {
            setState(requested);
        }
    }

    private void collapseSidebar() {
        int currentWidth = sidebarComponent.getWidth();
        if (currentWidth >= getMinSidebarWidth()) {
            lastSidebarWidth = currentWidth;
            notifyWidthChanged(lastSidebarWidth);
        }

        // Detach both children before reparenting mainComponent to avoid stale listeners.
        outerSplitPane.setLeftComponent(null);
        outerSplitPane.setRightComponent(null);

        centerHost.removeAll();
        centerHost.add(mainComponent, BorderLayout.CENTER);
    }

    private void expandSidebar() {
        centerHost.removeAll();
        outerSplitPane.setLeftComponent(mainComponent);
        outerSplitPane.setRightComponent(sidebarComponent);
        centerHost.add(outerSplitPane, BorderLayout.CENTER);

        if (centerHost.getWidth() > 0) {
            applyDividerLocation();
        } else {
            SwingUtilities.invokeLater(() -> {
                if (state == SidebarState.EXPANDED && centerHost.getWidth() > 0) {
                    applyDividerLocation();
                }
            });
        }
    }

    private void applyDividerLocation() {
        int hostWidth = centerHost.getWidth();
        if (hostWidth <= 0) {
            return;
        }

        int minSidebar = getMinSidebarWidth();
        int minMain = HighDPIHelper.scaleUI(MIN_MAIN_WIDTH);
        int maxSidebar = Math.max(minSidebar, hostWidth - minMain);
        int clampedSidebar = Math.min(lastSidebarWidth, maxSidebar);
        int dividerLoc = Math.max(
                minMain,
                hostWidth - clampedSidebar - outerSplitPane.getDividerSize()
        );

        adjustingDivider = true;
        try {
            outerSplitPane.setDividerLocation(dividerLoc);
        } finally {
            adjustingDivider = false;
        }
    }

    private void onDividerMoved() {
        if (adjustingDivider || state != SidebarState.EXPANDED) {
            return;
        }

        int splitWidth = outerSplitPane.getWidth();
        if (splitWidth <= 0) {
            return;
        }

        int sidebarW = splitWidth
                - outerSplitPane.getDividerLocation()
                - outerSplitPane.getDividerSize();
        if (sidebarW < getMinSidebarWidth()) {
            return;
        }

        if (sidebarW != lastSidebarWidth) {
            lastSidebarWidth = sidebarW;
            notifyWidthChanged(sidebarW);
        }
    }

    private void notifyWidthChanged(int width) {
        if (onWidthChanged != null) {
            onWidthChanged.accept(width);
        }
    }

    private int getMinSidebarWidth() {
        return HighDPIHelper.scaleUI(MIN_SIDEBAR_WIDTH);
    }

    private void applyRailBorder() {
        Color borderColor = UIManager.getColor("Component.borderColor");
        if (borderColor == null) {
            borderColor = UIManager.getColor("Separator.foreground");
        }
        if (borderColor == null) {
            borderColor = Color.LIGHT_GRAY;
        }

        rightRail.setBorder(
                BorderFactory.createMatteBorder(0, BORDER_PX, 0, 0, borderColor)
        );
    }
}
