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
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public class BrowserTabBar extends JPanel {

    private static final int SCROLL_STEP_BASE = 100;
    private static final int TAB_HEIGHT_BASE = 32;
    private static final int TAB_V_PADDING_BASE = 10;
    private static final int DEFAULT_TAB_W_BASE = 190;
    private static final int MIN_TAB_W_BASE = 88;
    private static final int STRIP_PAD_BASE = 6;
    private static final int PLUS_GAP_BASE = 2;

    private static final String MENU_NEW_GAME = I18n.tr("tabs.newGame");
    private static final String MENU_MOVE_LEFT = I18n.tr("tabs.moveLeft");
    private static final String MENU_MOVE_RIGHT = I18n.tr("tabs.moveRight");
    private static final String MENU_MOVE_START = I18n.tr("tabs.moveStart");
    private static final String MENU_MOVE_END = I18n.tr("tabs.moveEnd");
    private static final String MENU_CLOSE_LEFT = I18n.tr("tabs.closeLeft");
    private static final String MENU_CLOSE_RIGHT = I18n.tr("tabs.closeRight");

    private final List<BrowserTabItem> tabItems = new ArrayList<>();
    private final TabIconButton btnPlus;
    private final TabIconButton btnScrollLeft;
    private final TabIconButton btnScrollRight;
    private final JViewport viewport;
    private final JPanel tabStripPanel;
    private final Runnable onPlusClick;
    private final BiConsumer<GameSession, TabMoveTarget> onMoveTab;
    private final BiConsumer<GameSession, TabCloseSide> onCloseTabs;

    public BrowserTabBar(Runnable onPlusClick) {
        this(onPlusClick, null, null);
    }

    public BrowserTabBar(Runnable onPlusClick,
                         BiConsumer<GameSession, TabMoveTarget> onMoveTab,
                         BiConsumer<GameSession, TabCloseSide> onCloseTabs) {
        super(new BorderLayout());
        this.onPlusClick = onPlusClick;
        this.onMoveTab = onMoveTab;
        this.onCloseTabs = onCloseTabs;

        setOpaque(true);

        btnScrollLeft = new TabIconButton(TabIconButton.Type.SCROLL_LEFT, I18n.tr("tabs.scrollLeft"));
        btnScrollLeft.setVisible(false);
        btnScrollLeft.addActionListener(e -> scrollBy(-getScrollStep()));

        btnScrollRight = new TabIconButton(TabIconButton.Type.SCROLL_RIGHT, I18n.tr("tabs.scrollRight"));
        btnScrollRight.setVisible(false);
        btnScrollRight.addActionListener(e -> scrollBy(getScrollStep()));

        btnPlus = new TabIconButton(TabIconButton.Type.PLUS, I18n.tr("tabs.newGame"));
        btnPlus.addActionListener(e -> {
            if (this.onPlusClick != null) {
                this.onPlusClick.run();
            }
        });

        tabStripPanel = new JPanel();
        tabStripPanel.setOpaque(false);
        tabStripPanel.setLayout(new TabStripLayout());
        tabStripPanel.add(btnPlus);

        viewport = new JViewport();
        viewport.setOpaque(false);
        viewport.setView(tabStripPanel);
        viewport.addChangeListener(e -> updateScrollButtonsState());

        viewport.addMouseWheelListener((MouseWheelEvent e) -> {
            int notches = e.getWheelRotation();
            scrollBy(notches * (getScrollStep() / 2));
        });

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                tabStripPanel.revalidate();
                tabStripPanel.repaint();
            }
        });

        add(btnScrollLeft, BorderLayout.WEST);
        add(viewport, BorderLayout.CENTER);
        add(btnScrollRight, BorderLayout.EAST);

        updateColors();
    }

    public void addTab(GameSession session,
                       Consumer<GameSession> onSelect,
                       Consumer<GameSession> onClose) {
        BrowserTabItem tabItem = new BrowserTabItem(
                session,
                onSelect,
                onClose,
                this::showTabContextMenu
        );
        tabItems.add(tabItem);
        // Add tabItem before btnPlus in tabStripPanel
        tabStripPanel.add(tabItem, tabItems.size() - 1);
        tabStripPanel.revalidate();
        tabStripPanel.repaint();
    }

    public void removeTab(GameSession session) {
        BrowserTabItem target = findTabItem(session);
        if (target != null) {
            tabItems.remove(target);
            tabStripPanel.remove(target);
            tabStripPanel.revalidate();
            tabStripPanel.repaint();
        }
    }

    public void selectTab(GameSession session) {
        BrowserTabItem selectedItem = null;
        for (BrowserTabItem item : tabItems) {
            boolean isMatch = item.getSession() == session;
            item.setActive(isMatch);
            if (isMatch) {
                selectedItem = item;
            }
        }
        if (selectedItem != null) {
            scrollToTab(selectedItem);
        }
        repaint();
    }

    public void updateTab(GameSession session) {
        BrowserTabItem item = findTabItem(session);
        if (item != null) {
            item.updateTitleAndTooltip();
            tabStripPanel.revalidate();
            tabStripPanel.repaint();
        }
    }

    // Rebuild tab strip order to match workspace sessions while keeping btnPlus last.
    public void syncTabOrder(List<GameSession> orderedSessions, GameSession focusSession) {
        if (orderedSessions == null) {
            return;
        }

        List<BrowserTabItem> reordered = new ArrayList<>(tabItems.size());
        for (GameSession session : orderedSessions) {
            BrowserTabItem item = findTabItem(session);
            if (item != null) {
                reordered.add(item);
            }
        }

        tabItems.clear();
        tabItems.addAll(reordered);

        tabStripPanel.removeAll();
        for (BrowserTabItem item : tabItems) {
            tabStripPanel.add(item);
        }
        tabStripPanel.add(btnPlus);

        tabStripPanel.revalidate();
        tabStripPanel.repaint();

        if (focusSession != null) {
            BrowserTabItem focusItem = findTabItem(focusSession);
            if (focusItem != null) {
                scrollToTab(focusItem);
            }
        }
    }

    // Build context menu for a tab header with position-aware enable states.
    public JPopupMenu buildTabMenu(GameSession session) {
        int index = findTabIndex(session);
        if (index < 0) {
            return null;
        }

        boolean hasLeft = index > 0;
        boolean hasRight = index < tabItems.size() - 1;

        JPopupMenu menu = new JPopupMenu();

        JMenuItem miNewGame = new JMenuItem(MENU_NEW_GAME);
        miNewGame.addActionListener(e -> {
            if (onPlusClick != null) {
                onPlusClick.run();
            }
        });
        menu.add(miNewGame);

        menu.addSeparator();

        JMenuItem miMoveLeft = createMoveItem(MENU_MOVE_LEFT, session, TabMoveTarget.LEFT);
        miMoveLeft.setEnabled(hasLeft);
        menu.add(miMoveLeft);

        JMenuItem miMoveRight = createMoveItem(MENU_MOVE_RIGHT, session, TabMoveTarget.RIGHT);
        miMoveRight.setEnabled(hasRight);
        menu.add(miMoveRight);

        JMenuItem miMoveStart = createMoveItem(MENU_MOVE_START, session, TabMoveTarget.START);
        miMoveStart.setEnabled(hasLeft);
        menu.add(miMoveStart);

        JMenuItem miMoveEnd = createMoveItem(MENU_MOVE_END, session, TabMoveTarget.END);
        miMoveEnd.setEnabled(hasRight);
        menu.add(miMoveEnd);

        menu.addSeparator();

        JMenuItem miCloseLeft = createCloseItem(MENU_CLOSE_LEFT, session, TabCloseSide.LEFT);
        miCloseLeft.setEnabled(hasLeft);
        menu.add(miCloseLeft);

        JMenuItem miCloseRight = createCloseItem(MENU_CLOSE_RIGHT, session, TabCloseSide.RIGHT);
        miCloseRight.setEnabled(hasRight);
        menu.add(miCloseRight);

        return menu;
    }

    private void showTabContextMenu(GameSession session, MouseEvent e) {
        JPopupMenu menu = buildTabMenu(session);
        if (menu == null) {
            return;
        }
        menu.show(e.getComponent(), e.getX(), e.getY());
    }

    private JMenuItem createMoveItem(String label, GameSession session, TabMoveTarget target) {
        JMenuItem item = new JMenuItem(label);
        item.addActionListener(e -> {
            if (onMoveTab != null) {
                onMoveTab.accept(session, target);
            }
        });
        return item;
    }

    private JMenuItem createCloseItem(String label, GameSession session, TabCloseSide side) {
        JMenuItem item = new JMenuItem(label);
        item.addActionListener(e -> {
            if (onCloseTabs != null) {
                onCloseTabs.accept(session, side);
            }
        });
        return item;
    }

    private int findTabIndex(GameSession session) {
        for (int i = 0; i < tabItems.size(); i++) {
            if (tabItems.get(i).getSession() == session) {
                return i;
            }
        }
        return -1;
    }

    private BrowserTabItem findTabItem(GameSession session) {
        for (BrowserTabItem item : tabItems) {
            if (item.getSession() == session) {
                return item;
            }
        }
        return null;
    }

    private void scrollToTab(BrowserTabItem tab) {
        SwingUtilities.invokeLater(() -> {
            Rectangle bounds = tab.getBounds();
            if (bounds.width > 0) {
                tab.scrollRectToVisible(new Rectangle(0, 0, bounds.width, bounds.height));
                updateScrollButtonsState();
            }
        });
    }

    private int getScrollStep() {
        return HighDPIHelper.scaleUI(SCROLL_STEP_BASE);
    }

    private int getScaledTabHeight() {
        int scaledHeight = HighDPIHelper.scaleUI(TAB_HEIGHT_BASE);
        Font labelFont = UIManager.getFont("TabbedPane.font");
        if (labelFont == null) {
            labelFont = UIManager.getFont("Label.font");
        }
        if (labelFont != null) {
            int fontHeight = getFontMetrics(labelFont).getHeight()
                    + HighDPIHelper.scaleUI(TAB_V_PADDING_BASE);
            scaledHeight = Math.max(scaledHeight, fontHeight);
        }
        return scaledHeight;
    }

    private void scrollBy(int delta) {
        Point p = viewport.getViewPosition();
        int maxScrollX = Math.max(0, tabStripPanel.getWidth() - viewport.getWidth());
        int newX = Math.max(0, Math.min(maxScrollX, p.x + delta));
        viewport.setViewPosition(new Point(newX, p.y));
        updateScrollButtonsState();
    }

    private void updateScrollButtonsState() {
        if (!btnScrollLeft.isVisible() && !btnScrollRight.isVisible()) {
            return;
        }
        Point p = viewport.getViewPosition();
        int maxScrollX = Math.max(0, tabStripPanel.getWidth() - viewport.getWidth());
        btnScrollLeft.setEnabled(p.x > 0);
        btnScrollRight.setEnabled(p.x < maxScrollX);
    }

    private void updateColors() {
        Color bg = UIManager.getColor("TabbedPane.background");
        if (bg == null) {
            bg = UIManager.getColor("Panel.background");
        }
        setBackground(bg);
    }

    @Override
    public void updateUI() {
        super.updateUI();
        updateColors();
        if (tabStripPanel != null) {
            tabStripPanel.revalidate();
            tabStripPanel.repaint();
        }
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        // Bottom border line separating tab bar from content
        Graphics2D g2 = (Graphics2D) g.create();
        Color borderColor = UIManager.getColor("Component.borderColor");
        if (borderColor == null) {
            borderColor = UIManager.getColor("TabbedPane.contentAreaColor");
        }
        if (borderColor == null) {
            borderColor = Color.LIGHT_GRAY;
        }
        g2.setColor(borderColor);
        g2.drawLine(0, getHeight() - 1, getWidth(), getHeight() - 1);
        g2.dispose();
    }

    private class TabStripLayout implements LayoutManager {

        @Override
        public void addLayoutComponent(String name, Component comp) {}

        @Override
        public void removeLayoutComponent(Component comp) {}

        @Override
        public Dimension preferredLayoutSize(Container parent) {
            int tabHeight = getScaledTabHeight();
            int tabWidth = calculateCurrentTabWidth();
            int plusWidth = btnPlus.getPreferredSize().width;
            int totalWidth = tabItems.size() * tabWidth + plusWidth + HighDPIHelper.scaleUI(STRIP_PAD_BASE);
            return new Dimension(totalWidth, tabHeight);
        }

        @Override
        public Dimension minimumLayoutSize(Container parent) {
            return preferredLayoutSize(parent);
        }

        @Override
        public void layoutContainer(Container parent) {
            int tabHeight = getScaledTabHeight();
            int defaultTabWidth = HighDPIHelper.scaleUI(DEFAULT_TAB_W_BASE);
            int minTabWidth = HighDPIHelper.scaleUI(MIN_TAB_W_BASE);
            int stripPad = HighDPIHelper.scaleUI(STRIP_PAD_BASE);
            int plusWidth = btnPlus.getPreferredSize().width;
            int plusHeight = btnPlus.getPreferredSize().height;

            int viewportW = viewport.getWidth();
            int count = tabItems.size();

            // Calculate tab width based on viewport width
            int tabWidth;
            if (count > 0 && viewportW > 0) {
                int availableForTabs = viewportW - plusWidth - stripPad;
                int calculated = availableForTabs / count;
                tabWidth = Math.max(minTabWidth, Math.min(defaultTabWidth, calculated));
            } else {
                tabWidth = defaultTabWidth;
            }

            int totalRequiredWidth = count * tabWidth + plusWidth + stripPad;
            boolean overflow = totalRequiredWidth > viewportW && viewportW > 0;

            if (overflow != btnScrollLeft.isVisible()) {
                SwingUtilities.invokeLater(() -> {
                    if (overflow != btnScrollLeft.isVisible()) {
                        btnScrollLeft.setVisible(overflow);
                        btnScrollRight.setVisible(overflow);
                        if (!overflow) {
                            viewport.setViewPosition(new Point(0, 0));
                        }
                        revalidate();
                    }
                });
            }

            int x = 0;
            for (BrowserTabItem tab : tabItems) {
                tab.setBounds(x, 0, tabWidth, tabHeight);
                x += tabWidth;
            }

            int plusY = Math.max(0, (tabHeight - plusHeight) / 2);
            btnPlus.setBounds(x + HighDPIHelper.scaleUI(PLUS_GAP_BASE), plusY, plusWidth, plusHeight);

            updateScrollButtonsState();
        }

        private int calculateCurrentTabWidth() {
            int defaultTabWidth = HighDPIHelper.scaleUI(DEFAULT_TAB_W_BASE);
            int minTabWidth = HighDPIHelper.scaleUI(MIN_TAB_W_BASE);
            int plusWidth = btnPlus.getPreferredSize().width;

            int viewportW = viewport.getWidth();
            int count = tabItems.size();
            if (count > 0 && viewportW > 0) {
                int availableForTabs = viewportW - plusWidth - HighDPIHelper.scaleUI(STRIP_PAD_BASE);
                int calculated = availableForTabs / count;
                return Math.max(minTabWidth, Math.min(defaultTabWidth, calculated));
            }
            return defaultTabWidth;
        }
    }
}
