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

import org.asdfjkl.jfxchess.lib.PlayerReport;
import org.asdfjkl.jfxchess.lib.PlayerReportBuilder;
import org.asdfjkl.jfxchess.lib.PlayerSide;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JToggleButton;
import javax.swing.JViewport;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

// Native Swing document-style panel rendering a PlayerReport with pinned bottom action bar.
public class View_PlayerReport extends JPanel {

    public interface ActionHandler {
        void onExportDocx();
        void onExportPdf();
        void onSaveBook(PlayerSide side);
        void onSaveReport();
    }

    private static final int MIN_CONTENT_WIDTH = 600;
    private static final int MAX_CONTENT_WIDTH = 960;
    private static final int SCROLL_UNIT_PX = 24;
    private static final int SCROLL_BLOCK_OVERLAP_PX = 40;
    private static final int SECTION_GAP = 14;
    private static final int CARD_PAD = 12;
    private static final int CHART_HEIGHT = 240;
    private static final int DEFAULT_OPENING_LIMIT = 12;
    private static final int MAX_FIRST_MOVES = 5;
    private static final int FORM_SHORT_COUNT = 10;
    private static final String UI_DISABLED_FG_KEY = "Label.disabledForeground";

    private static final Color BADGE_WIN = new Color(34, 139, 76);
    private static final Color BADGE_DRAW = new Color(112, 120, 130);
    private static final Color BADGE_LOSS = new Color(196, 56, 56);
    private static final Color WDL_WIN = new Color(197, 197, 197);
    private static final Color WDL_DRAW = new Color(107, 107, 107);
    private static final Color WDL_LOSS = new Color(58, 58, 58);

    private final PlayerReport report;
    private final ActionHandler actions;
    private final JPanel bottomBar;
    private final JPanel docPanel;
    private final JScrollPane scrollPane;

    private int recentLimit = PlayerReportBuilder.RECENT_GAME_LIMIT;
    private PlayerReport.OpeningGrouping whiteGrouping = PlayerReport.OpeningGrouping.FAMILY;
    private PlayerReport.OpeningGrouping blackGrouping = PlayerReport.OpeningGrouping.FAMILY;
    private boolean showAllWhiteOpenings = false;
    private boolean showAllBlackOpenings = false;

    public View_PlayerReport(PlayerReport report, ActionHandler actions) {
        super(new BorderLayout());
        this.report = Objects.requireNonNull(report, "report");
        this.actions = Objects.requireNonNull(actions, "actions");

        this.docPanel = new JPanel();
        this.docPanel.setLayout(new BoxLayout(this.docPanel, BoxLayout.Y_AXIS));

        ScrollableCenterHost centerHost = new ScrollableCenterHost(this.docPanel);

        this.scrollPane = new JScrollPane(centerHost);
        this.scrollPane.setBorder(BorderFactory.createEmptyBorder());
        this.scrollPane.getVerticalScrollBar().setUnitIncrement(HighDPIHelper.scaleUI(SCROLL_UNIT_PX));
        this.scrollPane.getHorizontalScrollBar().setUnitIncrement(HighDPIHelper.scaleUI(SCROLL_UNIT_PX));
        this.scrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);

        this.bottomBar = buildBottomBar();

        add(scrollPane, BorderLayout.CENTER);
        add(bottomBar, BorderLayout.SOUTH);

        rebuildDocument();
        applyBarStyle();
    }

    public PlayerReport getReport() {
        return report;
    }

    @Override
    public void updateUI() {
        super.updateUI();
        if (bottomBar != null && docPanel != null) {
            applyBarStyle();
            rebuildDocument();
        }
    }

    private JPanel buildBottomBar() {
        JButton btnDocx = new JButton(I18n.tr("report.exportDocx"));
        JButton btnPdf = new JButton(I18n.tr("report.exportPdf"));
        JButton btnWhiteBook = new JButton(I18n.tr("report.saveWhiteBook"));
        JButton btnBlackBook = new JButton(I18n.tr("report.saveBlackBook"));
        JButton btnSaveJson = new JButton(I18n.tr("report.save"));

        btnDocx.addActionListener(e -> actions.onExportDocx());
        btnPdf.addActionListener(e -> actions.onExportPdf());
        btnWhiteBook.addActionListener(e -> actions.onSaveBook(PlayerSide.WHITE));
        btnBlackBook.addActionListener(e -> actions.onSaveBook(PlayerSide.BLACK));
        btnSaveJson.addActionListener(e -> actions.onSaveReport());

        btnWhiteBook.setEnabled(!report.getWhiteBook().isEmpty());
        btnBlackBook.setEnabled(!report.getBlackBook().isEmpty());

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, HighDPIHelper.scaleUI(6), HighDPIHelper.scaleUI(4)));
        left.setOpaque(false);
        left.add(btnDocx);
        left.add(btnPdf);
        left.add(btnWhiteBook);
        left.add(btnBlackBook);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, HighDPIHelper.scaleUI(6), HighDPIHelper.scaleUI(4)));
        right.setOpaque(false);
        right.add(btnSaveJson);

        JPanel bar = new JPanel(new BorderLayout());
        bar.add(left, BorderLayout.CENTER);
        bar.add(right, BorderLayout.EAST);
        return bar;
    }

    private void applyBarStyle() {
        Color border = resolveBorderColor();
        int padV = HighDPIHelper.scaleUI(4);
        int padH = HighDPIHelper.scaleUI(8);
        bottomBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, border),
                BorderFactory.createEmptyBorder(padV, padH, padV, padH)
        ));
    }

    private void rebuildDocument() {
        docPanel.removeAll();
        int pad = HighDPIHelper.scaleUI(16);
        docPanel.setBorder(BorderFactory.createEmptyBorder(pad, pad, pad, pad));

        int gap = HighDPIHelper.scaleUI(SECTION_GAP);
        addBlock(buildHeaderCard());
        docPanel.add(Box.createVerticalStrut(gap));
        addBlock(buildKpiStrip());
        docPanel.add(Box.createVerticalStrut(gap));
        addBlock(buildStyleAndRecentCard());
        docPanel.add(Box.createVerticalStrut(gap));
        addBlock(buildEloChartCard());
        docPanel.add(Box.createVerticalStrut(gap));
        addBlock(buildColorPerformanceSection());
        if (!report.getRatingBuckets().isEmpty()) {
            docPanel.add(Box.createVerticalStrut(gap));
            addBlock(buildRatingCategoriesCard());
        }
        docPanel.add(Box.createVerticalStrut(gap));
        addBlock(buildOpeningCard(PlayerSide.WHITE));
        docPanel.add(Box.createVerticalStrut(gap));
        addBlock(buildOpeningCard(PlayerSide.BLACK));
        if (!report.getTopOpponents().isEmpty()) {
            docPanel.add(Box.createVerticalStrut(gap));
            addBlock(buildTopOpponentsCard());
        }

        docPanel.revalidate();
        docPanel.repaint();
    }

    private void addBlock(JComponent comp) {
        comp.setAlignmentX(Component.LEFT_ALIGNMENT);
        docPanel.add(comp);
    }

    private JPanel buildHeaderCard() {
        JPanel card = createCardPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));

        JPanel topRow = new JPanel(new BorderLayout(8, 0));
        topRow.setOpaque(false);
        topRow.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel nameGroup = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        nameGroup.setOpaque(false);
        if (!report.getTitle().isEmpty()) {
            nameGroup.add(createPill(report.getTitle(), new Color(37, 99, 235), Color.WHITE));
        }

        JLabel nameLabel = new JLabel(report.getPlayerName());
        Font baseFont = nameLabel.getFont();
        nameLabel.setFont(baseFont.deriveFont(Font.BOLD, baseFont.getSize2D() + 7f));
        nameGroup.add(nameLabel);

        topRow.add(nameGroup, BorderLayout.WEST);
        topRow.add(createActivityBadge(), BorderLayout.EAST);
        card.add(topRow);
        card.add(Box.createVerticalStrut(HighDPIHelper.scaleUI(6)));

        String span = report.getFirstGameDate().isEmpty()
                ? "--"
                : (report.getFirstGameDate() + " – " + report.getLastGameDate());
        String metaText = String.format(I18n.tr("report.ui.metadata"),
                orDash(report.getFideId()), orDash(report.getCountry()), span);
        JLabel metaLabel = new JLabel(metaText);
        metaLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(metaLabel);

        if (report.getAliases().size() > 1) {
            card.add(Box.createVerticalStrut(HighDPIHelper.scaleUI(3)));
            JLabel aliasLabel = createMutedLabel(
                    I18n.tr("report.ui.mergedAliases") + String.join(" · ", report.getAliases()));
            aliasLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
            card.add(aliasLabel);
        }

        card.add(Box.createVerticalStrut(HighDPIHelper.scaleUI(4)));
        NumberFormat nf = NumberFormat.getIntegerInstance();
        String bookInfo = String.format(I18n.tr("report.ui.embeddedBooks"),
                formatMaxPlies(report.getBookMaxPlies()),
                nf.format(report.getWhiteBook().uniquePositionCount()),
                nf.format(report.getBlackBook().uniquePositionCount()));
        JLabel provLabel = createMutedLabel(
                I18n.tr("report.ui.source") + ": " + orDash(report.getSourceDbName())
                        + "   ·   " + I18n.tr("report.ui.generated") + ": " + orDash(report.getGeneratedAt())
                        + "   ·   " + bookInfo);
        provLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(provLabel);

        return card;
    }

    private JPanel buildKpiStrip() {
        JPanel grid = new JPanel(new GridLayout(1, 5, HighDPIHelper.scaleUI(10), 0));
        grid.setOpaque(false);

        NumberFormat nf = NumberFormat.getIntegerInstance();
        String gamesSub = (report.getUnfinishedGames() > 0)
                ? String.format(I18n.tr("report.ui.unfinished"), report.getUnfinishedGames())
                : (nf.format(report.getWhiteStats().getGames()) + "W / "
                + nf.format(report.getBlackStats().getGames()) + "B");
        String scoreMain = (report.getDecidedGames() > 0)
                ? String.format(Locale.ROOT, "%.1f%%", report.getScorePct())
                : "--";
        String scoreSub = String.format(I18n.tr("report.ui.wdlSummary"),
                report.getWins(), report.getDraws(), report.getLosses());
        String latestMain = formatEloYear(report.getLatestElo(), report.getLatestEloYear());
        String latestSub = String.format(I18n.tr("report.ui.avgOpponent"),
                report.getAvgOppElo() > 0 ? Integer.toString(report.getAvgOppElo()) : "--");
        String peakMain = formatEloYear(report.getPeakElo(), report.getPeakEloYear());
        String peakSub = String.format(I18n.tr("report.ui.first"),
                report.getFirstElo() > 0
                        ? formatEloYear(report.getFirstElo(), report.getFirstEloYear()) : "--");
        String perfMain = PlayerReport.formatPerf(report.getPerfRating(), report.getPerfBound());
        String perfSub = (report.getRatedOppGames() > 0)
                ? String.format(I18n.tr("report.ui.ratedGames"), nf.format(report.getRatedOppGames()))
                : I18n.tr("report.ui.noRatedGames");

        grid.add(createKpiCard(I18n.tr("report.ui.games"), nf.format(report.getTotalGames()), gamesSub));
        grid.add(createKpiCard(I18n.tr("report.ui.score"), scoreMain, scoreSub));
        grid.add(createKpiCard(I18n.tr("report.ui.latestElo"), latestMain, latestSub));
        grid.add(createKpiCard(I18n.tr("report.ui.peakElo"), peakMain, peakSub));
        grid.add(createKpiCard(I18n.tr("report.ui.performance"), perfMain, perfSub));
        return grid;
    }

    private JPanel createKpiCard(String title, String bigValue, String subText) {
        JPanel card = createCardPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));

        JLabel titleLbl = createMutedLabel(title);
        titleLbl.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel valLbl = new JLabel(bigValue);
        Font base = valLbl.getFont();
        valLbl.setFont(base.deriveFont(Font.BOLD, base.getSize2D() + 4f));
        valLbl.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel subLbl = createMutedLabel(subText);
        subLbl.setFont(base.deriveFont(base.getSize2D() - 1f));
        subLbl.setAlignmentX(Component.LEFT_ALIGNMENT);

        card.add(titleLbl);
        card.add(Box.createVerticalStrut(HighDPIHelper.scaleUI(4)));
        card.add(valLbl);
        card.add(Box.createVerticalStrut(HighDPIHelper.scaleUI(2)));
        card.add(subLbl);
        return card;
    }

    private JPanel buildStyleAndRecentCard() {
        JPanel card = createCardPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));

        PlayerReport.StyleStats style = report.getStyleStats();
        String avgMovesText = (style.getGamesWithMoves() > 0)
                ? String.format(Locale.ROOT, I18n.tr("report.ui.moves"), style.getAvgMoves())
                : "--";
        String styleSummary = String.format(Locale.ROOT,
                I18n.tr("report.ui.playingStyle"), avgMovesText, style.getDrawPct(),
                style.getWhiteDecisivePct(), style.getBlackDecisivePct());
        JLabel styleLbl = new JLabel(styleSummary);
        styleLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(styleLbl);

        List<PlayerReport.RecentGame> allRecent = report.getRecentGames();
        if (allRecent.isEmpty()) {
            return card;
        }

        card.add(Box.createVerticalStrut(HighDPIHelper.scaleUI(10)));

        int shown = Math.min(recentLimit, allRecent.size());
        int startIdx = allRecent.size() - shown;
        List<PlayerReport.RecentGame> slice = allRecent.subList(startIdx, allRecent.size());

        int w = 0;
        int d = 0;
        int l = 0;
        for (PlayerReport.RecentGame g : slice) {
            if (g.getOutcome() == PlayerReport.GameOutcome.WIN) {
                w++;
            } else if (g.getOutcome() == PlayerReport.GameOutcome.DRAW) {
                d++;
            } else {
                l++;
            }
        }
        double recentPct = ((w + 0.5 * d) / slice.size()) * 100.0;

        JPanel formHeader = new JPanel(new BorderLayout(8, 0));
        formHeader.setOpaque(false);
        formHeader.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel formTitle = createSectionTitle(String.format(Locale.ROOT,
                I18n.tr("report.ui.recentForm"), slice.size(), recentPct, w, d, l));
        formHeader.add(formTitle, BorderLayout.WEST);

        if (allRecent.size() > FORM_SHORT_COUNT) {
            JPanel toggleWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
            toggleWrap.setOpaque(false);
            JToggleButton t10 = new JToggleButton(I18n.tr("report.ui.last10"), recentLimit == FORM_SHORT_COUNT);
            JToggleButton t20 = new JToggleButton(I18n.tr("report.ui.last20"), recentLimit != FORM_SHORT_COUNT);
            ButtonGroup bg = new ButtonGroup();
            bg.add(t10);
            bg.add(t20);
            t10.addActionListener(e -> {
                recentLimit = FORM_SHORT_COUNT;
                rebuildDocument();
            });
            t20.addActionListener(e -> {
                recentLimit = PlayerReportBuilder.RECENT_GAME_LIMIT;
                rebuildDocument();
            });
            toggleWrap.add(t10);
            toggleWrap.add(t20);
            formHeader.add(toggleWrap, BorderLayout.EAST);
        }

        card.add(formHeader);
        card.add(Box.createVerticalStrut(HighDPIHelper.scaleUI(6)));

        JPanel badgeRow = new JPanel(new FlowLayout(FlowLayout.LEFT, HighDPIHelper.scaleUI(4), HighDPIHelper.scaleUI(3)));
        badgeRow.setOpaque(false);
        badgeRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        for (PlayerReport.RecentGame g : slice) {
            String letter;
            Color col;
            if (g.getOutcome() == PlayerReport.GameOutcome.WIN) {
                letter = I18n.tr("report.ui.winAbbr");
                col = BADGE_WIN;
            } else if (g.getOutcome() == PlayerReport.GameOutcome.DRAW) {
                letter = I18n.tr("report.ui.drawAbbr");
                col = BADGE_DRAW;
            } else {
                letter = I18n.tr("report.ui.lossAbbr");
                col = BADGE_LOSS;
            }
            JLabel badge = createPill(letter, col, Color.WHITE);
            badge.setToolTipText(buildRecentTooltip(g));
            badgeRow.add(badge);
        }
        card.add(badgeRow);
        return card;
    }

    private JPanel buildEloChartCard() {
        JPanel card = createCardPanel();
        card.setLayout(new BorderLayout(0, HighDPIHelper.scaleUI(6)));
        card.add(createSectionTitle(I18n.tr("report.ui.eloProgression")), BorderLayout.NORTH);

        EloChartPanel chartPanel = new EloChartPanel(report);
        chartPanel.setPreferredSize(new Dimension(HighDPIHelper.scaleUI(640), HighDPIHelper.scaleUI(CHART_HEIGHT)));
        card.add(chartPanel, BorderLayout.CENTER);
        return card;
    }

    private JPanel buildColorPerformanceSection() {
        JPanel grid = new JPanel(new GridLayout(1, 2, HighDPIHelper.scaleUI(12), 0));
        grid.setOpaque(false);
        grid.add(buildSingleColorCard(I18n.tr("common.white"), report.getWhiteStats()));
        grid.add(buildSingleColorCard(I18n.tr("common.black"), report.getBlackStats()));
        return grid;
    }

    private JPanel buildSingleColorCard(String title, PlayerReport.ColorStats cs) {
        JPanel card = createCardPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));

        String scoreStr = (cs.getDecidedGames() > 0)
                ? String.format(Locale.ROOT, I18n.tr("report.ui.scoreSuffix"), cs.getScorePct())
                : "--";
        JLabel hdr = createSectionTitle(title + "  —  " + scoreStr);
        hdr.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(hdr);
        card.add(Box.createVerticalStrut(HighDPIHelper.scaleUI(4)));

        String detail = String.format(Locale.ROOT, I18n.tr("report.ui.colorDetail"),
                cs.getGames(), cs.getWins(), cs.getDraws(), cs.getLosses(),
                cs.getAvgOppElo() > 0 ? Integer.toString(cs.getAvgOppElo()) : "--",
                PlayerReport.formatPerf(cs.getPerfRating(), cs.getPerfBound()));
        JLabel detailLbl = createMutedLabel(detail);
        detailLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(detailLbl);
        card.add(Box.createVerticalStrut(HighDPIHelper.scaleUI(8)));

        WdlBar bar = new WdlBar(cs.getWins(), cs.getDraws(), cs.getLosses());
        bar.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(bar);
        return card;
    }

    private JPanel buildRatingCategoriesCard() {
        JPanel card = createCardPanel();
        card.setLayout(new BorderLayout(0, HighDPIHelper.scaleUI(8)));
        card.add(createSectionTitle(I18n.tr("report.ui.performanceAgainstCategories")), BorderLayout.NORTH);

        JPanel grid = new JPanel(new GridBagLayout());
        grid.setOpaque(false);

        addGridHeader(grid, new String[]{
                    I18n.tr("report.ui.opponentElo"), I18n.tr("report.ui.games"),
                    I18n.tr("report.ui.winAbbr"), I18n.tr("report.ui.drawAbbr"),
                    I18n.tr("report.ui.lossAbbr"), I18n.tr("report.ui.score"),
                    I18n.tr("report.ui.wdlHeader")},
                new double[]{0.24, 0.10, 0.08, 0.08, 0.08, 0.12, 0.30});

        List<PlayerReport.RatingBucket> buckets = report.getRatingBuckets();
        for (int i = 0; i < buckets.size(); i++) {
            PlayerReport.RatingBucket b = buckets.get(i);
            int row = i + 1;
            String score = (b.getDecidedGames() > 0)
                    ? String.format(Locale.ROOT, "%.1f%%", b.getScorePct())
                    : "--";
            addGridRowText(grid, row, 0, b.getLabel(), SwingConstants.LEFT, false);
            addGridRowText(grid, row, 1, Integer.toString(b.getGames()), SwingConstants.RIGHT, false);
            addGridRowText(grid, row, 2, Integer.toString(b.getWins()), SwingConstants.RIGHT, false);
            addGridRowText(grid, row, 3, Integer.toString(b.getDraws()), SwingConstants.RIGHT, false);
            addGridRowText(grid, row, 4, Integer.toString(b.getLosses()), SwingConstants.RIGHT, false);
            addGridRowText(grid, row, 5, score, SwingConstants.RIGHT, true);
            addGridRowComp(grid, row, 6, new WdlBar(b.getWins(), b.getDraws(), b.getLosses()));
        }

        card.add(grid, BorderLayout.CENTER);
        return card;
    }

    private JPanel buildOpeningCard(PlayerSide side) {
        JPanel card = createCardPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));

        boolean isWhite = (side == PlayerSide.WHITE);
        PlayerReport.OpeningGrouping grouping = isWhite ? whiteGrouping : blackGrouping;
        boolean showAll = isWhite ? showAllWhiteOpenings : showAllBlackOpenings;
        List<PlayerReport.OpeningStat> list = report.getOpenings(side, grouping);
        int colorTotal = report.getColorStats(side).getGames();

        JPanel headerRow = new JPanel(new BorderLayout(8, 0));
        headerRow.setOpaque(false);
        headerRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        headerRow.add(createSectionTitle(String.format(I18n.tr("report.ui.openingRepertoire"),
                I18n.tr(isWhite ? "common.white" : "common.black"))), BorderLayout.WEST);

        JPanel modeButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        modeButtons.setOpaque(false);
        JToggleButton btnFam = new JToggleButton(I18n.tr("report.ui.byFamily"), grouping == PlayerReport.OpeningGrouping.FAMILY);
        JToggleButton btnVar = new JToggleButton(I18n.tr("report.ui.byVariation"), grouping == PlayerReport.OpeningGrouping.VARIATION);
        ButtonGroup grp = new ButtonGroup();
        grp.add(btnFam);
        grp.add(btnVar);
        btnFam.addActionListener(e -> setOpeningGrouping(side, PlayerReport.OpeningGrouping.FAMILY));
        btnVar.addActionListener(e -> setOpeningGrouping(side, PlayerReport.OpeningGrouping.VARIATION));
        modeButtons.add(btnFam);
        modeButtons.add(btnVar);
        headerRow.add(modeButtons, BorderLayout.EAST);

        card.add(headerRow);
        card.add(Box.createVerticalStrut(HighDPIHelper.scaleUI(4)));

        if (isWhite) {
            addFirstMoveSummary(card, I18n.tr("report.ui.firstMoves"), report.getWhiteFirstMoves(), colorTotal);
        } else {
            addFirstMoveSummary(card, I18n.tr("report.ui.repliesE4"), report.getBlackVsE4(), sumShares(report.getBlackVsE4()));
            addFirstMoveSummary(card, I18n.tr("report.ui.repliesD4"), report.getBlackVsD4(), sumShares(report.getBlackVsD4()));
        }

        if (list.isEmpty()) {
            JLabel empty = createMutedLabel(I18n.tr("report.ui.noOpeningData"));
            empty.setAlignmentX(Component.LEFT_ALIGNMENT);
            card.add(empty);
            return card;
        }

        card.add(Box.createVerticalStrut(HighDPIHelper.scaleUI(6)));

        JPanel grid = new JPanel(new GridBagLayout());
        grid.setOpaque(false);
        grid.setAlignmentX(Component.LEFT_ALIGNMENT);

        addGridHeader(grid,
                new String[]{I18n.tr("report.ui.openingMoves"), "ECO",
                        I18n.tr("report.ui.games"), I18n.tr("report.ui.score"),
                        I18n.tr("report.ui.wdlHeader"), I18n.tr("report.ui.performanceShort")},
                new double[]{0.44, 0.07, 0.11, 0.09, 0.21, 0.08});

        int limit = showAll ? list.size() : Math.min(DEFAULT_OPENING_LIMIT, list.size());
        for (int i = 0; i < limit; i++) {
            PlayerReport.OpeningStat o = list.get(i);
            int row = i + 1;

            JPanel nameBlock = new JPanel();
            nameBlock.setOpaque(false);
            nameBlock.setLayout(new BoxLayout(nameBlock, BoxLayout.Y_AXIS));
            String openingName = "Unclassified / Other".equals(o.getName())
                    ? I18n.tr("report.ui.openingUnclassified") : o.getName();
            JLabel titleLbl = new JLabel(openingName);
            titleLbl.setFont(titleLbl.getFont().deriveFont(Font.BOLD));
            nameBlock.add(titleLbl);
            if (!o.getMoves().isEmpty()) {
                JLabel movesLbl = createMutedLabel(o.getMoves());
                movesLbl.setFont(movesLbl.getFont().deriveFont(movesLbl.getFont().getSize2D() - 1f));
                nameBlock.add(movesLbl);
            }

            String gamesShare = (colorTotal > 0)
                    ? String.format(Locale.ROOT, "%d (%.0f%%)", o.getGames(), (o.getGames() * 100.0) / colorTotal)
                    : Integer.toString(o.getGames());
            String score = (o.getDecidedGames() > 0)
                    ? String.format(Locale.ROOT, "%.1f%%", o.getScorePct())
                    : "--";

            addGridRowComp(grid, row, 0, nameBlock);
            addGridRowText(grid, row, 1, orDash(o.getEco()), SwingConstants.CENTER, false);
            addGridRowText(grid, row, 2, gamesShare, SwingConstants.RIGHT, false);
            addGridRowText(grid, row, 3, score, SwingConstants.RIGHT, true);
            addGridRowComp(grid, row, 4, new WdlBar(o.getWins(), o.getDraws(), o.getLosses()));
            addGridRowText(grid, row, 5, PlayerReport.formatPerf(o.getPerfRating(), o.getPerfBound()),
                    SwingConstants.RIGHT, false);
        }

        card.add(grid);

        if (list.size() > DEFAULT_OPENING_LIMIT) {
            card.add(Box.createVerticalStrut(HighDPIHelper.scaleUI(6)));
            JButton btnToggle = new JButton(showAll
                    ? String.format(I18n.tr("report.ui.showTop"), DEFAULT_OPENING_LIMIT)
                    : String.format(I18n.tr("report.ui.showAll"), list.size()));
            btnToggle.setAlignmentX(Component.LEFT_ALIGNMENT);
            btnToggle.addActionListener(e -> {
                if (isWhite) {
                    showAllWhiteOpenings = !showAllWhiteOpenings;
                } else {
                    showAllBlackOpenings = !showAllBlackOpenings;
                }
                rebuildDocument();
            });
            card.add(btnToggle);
        }
        return card;
    }

    private JPanel buildTopOpponentsCard() {
        JPanel card = createCardPanel();
        card.setLayout(new BorderLayout(0, HighDPIHelper.scaleUI(8)));
        card.add(createSectionTitle(I18n.tr("report.ui.mostFrequentOpponents")), BorderLayout.NORTH);

        JPanel grid = new JPanel(new GridBagLayout());
        grid.setOpaque(false);
        addGridHeader(grid, new String[]{
                    I18n.tr("report.ui.opponent"), I18n.tr("report.ui.games"),
                    I18n.tr("report.ui.winAbbr"), I18n.tr("report.ui.drawAbbr"),
                    I18n.tr("report.ui.lossAbbr"), I18n.tr("report.ui.score"),
                    I18n.tr("report.ui.wdlHeader")},
                new double[]{0.30, 0.09, 0.07, 0.07, 0.07, 0.11, 0.29});

        List<PlayerReport.OpponentStat> list = report.getTopOpponents();
        for (int i = 0; i < list.size(); i++) {
            PlayerReport.OpponentStat o = list.get(i);
            int row = i + 1;
            String score = (o.getDecidedGames() > 0)
                    ? String.format(Locale.ROOT, "%.1f%%", o.getScorePct())
                    : "--";
            addGridRowText(grid, row, 0, o.getName(), SwingConstants.LEFT, false);
            addGridRowText(grid, row, 1, Integer.toString(o.getGames()), SwingConstants.RIGHT, false);
            addGridRowText(grid, row, 2, Integer.toString(o.getWins()), SwingConstants.RIGHT, false);
            addGridRowText(grid, row, 3, Integer.toString(o.getDraws()), SwingConstants.RIGHT, false);
            addGridRowText(grid, row, 4, Integer.toString(o.getLosses()), SwingConstants.RIGHT, false);
            addGridRowText(grid, row, 5, score, SwingConstants.RIGHT, true);
            addGridRowComp(grid, row, 6, new WdlBar(o.getWins(), o.getDraws(), o.getLosses()));
        }

        card.add(grid, BorderLayout.CENTER);
        return card;
    }

    private void setOpeningGrouping(PlayerSide side, PlayerReport.OpeningGrouping grouping) {
        if (side == PlayerSide.WHITE) {
            whiteGrouping = grouping;
            showAllWhiteOpenings = false;
        } else {
            blackGrouping = grouping;
            showAllBlackOpenings = false;
        }
        rebuildDocument();
    }

    private void addFirstMoveSummary(JPanel parent,
                                     String prefix,
                                     List<PlayerReport.MoveShare> shares,
                                     int total) {
        if (shares.isEmpty() || total <= 0) {
            return;
        }
        StringBuilder sb = new StringBuilder(prefix);
        int limit = Math.min(MAX_FIRST_MOVES, shares.size());
        for (int i = 0; i < limit; i++) {
            PlayerReport.MoveShare ms = shares.get(i);
            if (i > 0) {
                sb.append("   ·   ");
            }
            double pct = (ms.getGames() * 100.0) / total;
            sb.append(ms.getSan()).append(String.format(Locale.ROOT, " (%.0f%%)", pct));
        }
        JLabel lbl = createMutedLabel(sb.toString());
        lbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        parent.add(lbl);
    }

    private void addGridHeader(JPanel grid, String[] titles, double[] weights) {
        Color border = resolveBorderColor();
        for (int c = 0; c < titles.length; c++) {
            JLabel lbl = createMutedLabel(titles[c]);
            lbl.setFont(lbl.getFont().deriveFont(Font.BOLD));
            lbl.setHorizontalAlignment((c == 0) ? SwingConstants.LEFT : SwingConstants.RIGHT);
            lbl.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, border),
                    BorderFactory.createEmptyBorder(4, 6, 6, 6)));

            GridBagConstraints gbc = new GridBagConstraints();
            gbc.gridx = c;
            gbc.gridy = 0;
            gbc.weightx = weights[c];
            gbc.fill = GridBagConstraints.HORIZONTAL;
            grid.add(lbl, gbc);
        }
    }

    private void addGridRowText(JPanel grid,
                                int row,
                                int col,
                                String text,
                                int align,
                                boolean bold) {
        JLabel lbl = new JLabel(text);
        lbl.setHorizontalAlignment(align);
        if (bold) {
            lbl.setFont(lbl.getFont().deriveFont(Font.BOLD));
        }
        addGridRowComp(grid, row, col, lbl);
    }

    private void addGridRowComp(JPanel grid, int row, int col, JComponent comp) {
        Color border = resolveSubtleBorderColor();
        comp.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, border),
                BorderFactory.createEmptyBorder(5, 6, 5, 6)));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridx = col;
        gbc.gridy = row;
        gbc.fill = GridBagConstraints.BOTH;
        gbc.insets = new Insets(0, 0, 0, 0);
        grid.add(comp, gbc);
    }

    private JPanel createCardPanel() {
        JPanel p = new JPanel();
        Color border = resolveBorderColor();
        int pad = HighDPIHelper.scaleUI(CARD_PAD);
        p.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(border, 1),
                BorderFactory.createEmptyBorder(pad, pad, pad, pad)));
        return p;
    }

    private JLabel createSectionTitle(String text) {
        JLabel lbl = new JLabel(text);
        Font base = lbl.getFont();
        lbl.setFont(base.deriveFont(Font.BOLD, base.getSize2D() + 2f));
        return lbl;
    }

    private JLabel createMutedLabel(String text) {
        JLabel lbl = new JLabel(text);
        Color muted = resolveMutedColor();
        if (muted != null) {
            lbl.setForeground(muted);
        }
        return lbl;
    }

    private JLabel createActivityBadge() {
        if (report.getActivityStatus() == PlayerReport.ActivityStatus.ACTIVE) {
            return createPill(String.format(I18n.tr("report.ui.activeLast"),
                    report.getLastGameYear()), BADGE_WIN, Color.WHITE);
        }
        if (report.getActivityStatus() == PlayerReport.ActivityStatus.INACTIVE) {
            return createPill(String.format(I18n.tr("report.ui.inactiveLast"),
                    report.getLastGameYear()), BADGE_DRAW, Color.WHITE);
        }
        return createPill(I18n.tr("report.ui.activityUnknown"), BADGE_DRAW, Color.WHITE);
    }

    private JLabel createPill(String text, Color bg, Color fg) {
        JLabel pill = new JLabel(text) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(bg);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        pill.setOpaque(false);
        pill.setForeground(fg);
        pill.setFont(pill.getFont().deriveFont(Font.BOLD));
        int pv = HighDPIHelper.scaleUI(2);
        int ph = HighDPIHelper.scaleUI(7);
        pill.setBorder(BorderFactory.createEmptyBorder(pv, ph, pv, ph));
        return pill;
    }

    private static String buildRecentTooltip(PlayerReport.RecentGame g) {
        String eloPart = (g.getOppElo() > 0) ? (" (" + g.getOppElo() + ")") : "";
        String colorLabel = I18n.tr(g.getColor() == PlayerSide.WHITE ? "common.white" : "common.black");
        String outcomeKey = g.getOutcome() == PlayerReport.GameOutcome.WIN
                ? "report.ui.outcome.win"
                : (g.getOutcome() == PlayerReport.GameOutcome.DRAW
                        ? "report.ui.outcome.draw" : "report.ui.outcome.loss");
        String outcomeLabel = I18n.tr(outcomeKey);
        return "<html><b>" + escapeHtml(outcomeLabel) + "</b> " + I18n.tr("report.ui.as") + " " + colorLabel
                + " " + I18n.tr("report.ui.vs") + " <b>" + escapeHtml(orDash(g.getOpponent())) + "</b>" + eloPart
                + "<br>" + I18n.tr("report.ui.date") + ": " + escapeHtml(orDash(g.getDate()))
                + " · ECO: " + escapeHtml(orDash(g.getEco()))
                + (g.getEvent().isEmpty() ? "" : ("<br>" + I18n.tr("report.ui.event") + ": " + escapeHtml(g.getEvent())))
                + "</html>";
    }

    private static String escapeHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    // Wrap UIResource foreground as plain Color so child updateUI() on LaF switch preserves it.
    private static Color resolveMutedColor() {
        Color c = UIManager.getColor(UI_DISABLED_FG_KEY);
        return (c != null) ? new Color(c.getRGB(), true) : null;
    }

    private static Color resolveBorderColor() {
        Color c = UIManager.getColor("Component.borderColor");
        if (c == null) {
            c = UIManager.getColor("Separator.foreground");
        }
        return (c != null) ? c : Color.LIGHT_GRAY;
    }

    private static Color resolveSubtleBorderColor() {
        Color c = resolveBorderColor();
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), 95);
    }

    private static String formatEloYear(int elo, int year) {
        if (elo <= 0) {
            return "--";
        }
        return (year > 0) ? (elo + " (" + year + ")") : Integer.toString(elo);
    }

    private static String formatMaxPlies(int maxPlies) {
        if (maxPlies == Integer.MAX_VALUE) {
            return I18n.tr("report.ui.fullGame");
        }
        return String.format(I18n.tr("report.ui.plies"), maxPlies);
    }

    private static int sumShares(List<PlayerReport.MoveShare> list) {
        int sum = 0;
        for (PlayerReport.MoveShare ms : list) {
            sum += ms.getGames();
        }
        return sum;
    }

    private static String orDash(String s) {
        return (s == null || s.isBlank()) ? "--" : s;
    }

    // Scrollable viewport host tracking width above MIN_CONTENT_WIDTH and clamping docPanel to MAX_CONTENT_WIDTH.
    private static final class ScrollableCenterHost extends JPanel implements Scrollable {

        private final JPanel docPanel;

        ScrollableCenterHost(JPanel docPanel) {
            super(null);
            this.docPanel = docPanel;
            setOpaque(false);
            add(docPanel);
        }

        @Override
        public void doLayout() {
            int maxW = HighDPIHelper.scaleUI(MAX_CONTENT_WIDTH);
            int hostW = getWidth();
            int docW = (hostW > 0) ? Math.min(hostW, maxW) : maxW;
            int x = Math.max(0, (hostW - docW) / 2);
            int docH = docPanel.getPreferredSize().height;
            docPanel.setBounds(x, 0, docW, docH);
        }

        @Override
        public Dimension getPreferredSize() {
            int minW = HighDPIHelper.scaleUI(MIN_CONTENT_WIDTH);
            int maxW = HighDPIHelper.scaleUI(MAX_CONTENT_WIDTH);
            Dimension docPref = docPanel.getPreferredSize();
            int vpW = resolveViewportWidth();
            int prefW = (vpW > 0)
                    ? Math.max(minW, Math.min(vpW, maxW))
                    : Math.max(minW, Math.min(docPref.width, maxW));
            return new Dimension(prefW, docPref.height);
        }

        @Override
        public Dimension getMinimumSize() {
            int minW = HighDPIHelper.scaleUI(MIN_CONTENT_WIDTH);
            Dimension docMin = docPanel.getMinimumSize();
            return new Dimension(minW, docMin.height);
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            int minW = HighDPIHelper.scaleUI(MIN_CONTENT_WIDTH);
            int maxW = HighDPIHelper.scaleUI(MAX_CONTENT_WIDTH);
            Dimension docPref = docPanel.getPreferredSize();
            int w = Math.max(minW, Math.min(docPref.width, maxW));
            return new Dimension(w, docPref.height);
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
            return HighDPIHelper.scaleUI(SCROLL_UNIT_PX);
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
            int span = (orientation == SwingConstants.HORIZONTAL)
                    ? visibleRect.width
                    : visibleRect.height;
            return Math.max(HighDPIHelper.scaleUI(SCROLL_UNIT_PX),
                    span - HighDPIHelper.scaleUI(SCROLL_BLOCK_OVERLAP_PX));
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            int vpW = resolveViewportWidth();
            if (vpW <= 0) {
                return true;
            }
            return vpW >= HighDPIHelper.scaleUI(MIN_CONTENT_WIDTH);
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }

        private int resolveViewportWidth() {
            Container parent = getParent();
            if (!(parent instanceof JViewport viewport)) {
                return getWidth();
            }

            if (viewport.getParent() instanceof JScrollPane sp) {
                int avail = resolveScrollPaneWidth(sp);
                if (avail > 0) {
                    return avail;
                }
            }

            int vpW = viewport.getExtentSize().width;
            return (vpW > 0) ? vpW : viewport.getWidth();
        }

        private int resolveScrollPaneWidth(JScrollPane sp) {
            Insets spInsets = sp.getInsets();
            int avail = sp.getWidth() - spInsets.left - spInsets.right;
            if (sp.getViewportBorder() != null) {
                Insets vb = sp.getViewportBorder().getBorderInsets(sp);
                avail -= (vb.left + vb.right);
            }

            JScrollBar vsb = sp.getVerticalScrollBar();
            if (vsb == null) {
                return avail;
            }
            if (vsb.isVisible()) {
                int vsbW = (vsb.getWidth() > 0) ? vsb.getWidth() : vsb.getPreferredSize().width;
                return avail - vsbW;
            }

            boolean needVsb = sp.getVerticalScrollBarPolicy() == JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED
                    && sp.getHeight() > 0
                    && docPanel.getPreferredSize().height > sp.getHeight() - spInsets.top - spInsets.bottom;
            return needVsb ? (avail - vsb.getPreferredSize().width) : avail;
        }
    }

    // Interactive Swing component wrapping EloChartPainter with hover tooltips.
    private static final class EloChartPanel extends JPanel {

        private final PlayerReport report;
        private int hoveredIndex = -1;

        EloChartPanel(PlayerReport report) {
            this.report = report;
            setOpaque(true);
            addMouseMotionListener(new MouseMotionAdapter() {
                @Override
                public void mouseMoved(MouseEvent e) {
                    int idx = EloChartPainter.hitTestIndex(
                            report, getWidth(), getHeight(), e.getX(), e.getY());
                    if (idx != hoveredIndex) {
                        hoveredIndex = idx;
                        updateHoverTooltip(idx);
                        repaint();
                    }
                }
            });
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseExited(MouseEvent e) {
                    if (hoveredIndex >= 0) {
                        hoveredIndex = -1;
                        setToolTipText(null);
                        repaint();
                    }
                }
            });
        }

        private void updateHoverTooltip(int idx) {
            List<PlayerReport.EloPoint> pts = report.getEloHistory();
            if (idx < 0 || idx >= pts.size()) {
                setToolTipText(null);
                return;
            }
            PlayerReport.EloPoint p = pts.get(idx);
            setToolTipText(String.format(Locale.ROOT, I18n.tr("report.ui.eloTooltip"),
                    p.getPeriod(), p.getEndElo(), p.getMinElo(),
                    p.getAvgElo(), p.getMaxElo(), p.getGames()));
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                EloChartPainter.paint(g2, report, getWidth(), getHeight(),
                        EloChartPainter.Theme.UI_AUTO, hoveredIndex);
            } finally {
                g2.dispose();
            }
        }
    }

    // Horizontal Win/Draw/Loss bar aligned with JFXChess's WinDrawLossRenderer palette.
    private static final class WdlBar extends JComponent {

        private final int winPct;
        private final int drawPct;
        private final int lossPct;
        private final int decided;

        WdlBar(int wins, int draws, int losses) {
            this.decided = wins + draws + losses;
            if (decided > 0) {
                this.winPct = (int) Math.round((wins * 100.0) / decided);
                this.lossPct = (int) Math.round((losses * 100.0) / decided);
                this.drawPct = Math.max(0, 100 - winPct - lossPct);
            } else {
                this.winPct = 0;
                this.drawPct = 0;
                this.lossPct = 0;
            }
            setToolTipText(String.format(I18n.tr("report.ui.wdlSummary"), wins, draws, losses));
            int h = HighDPIHelper.scaleUI(20);
            setPreferredSize(new Dimension(HighDPIHelper.scaleUI(140), h));
            setMinimumSize(new Dimension(HighDPIHelper.scaleUI(80), h));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, h + HighDPIHelper.scaleUI(4)));
        }

        @Override
        protected void paintComponent(Graphics g) {
            if (decided <= 0) {
                return;
            }
            Insets ins = getInsets();
            int x0 = ins.left;
            int y0 = ins.top + 2;
            int w = Math.max(0, getWidth() - ins.left - ins.right);
            int h = Math.max(4, getHeight() - ins.top - ins.bottom - 4);
            if (w <= 0) {
                return;
            }

            int winW = (int) Math.round(w * (winPct / 100.0));
            int drawW = (int) Math.round(w * (drawPct / 100.0));
            int lossW = Math.max(0, w - winW - drawW);

            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                        RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

                g2.setColor(WDL_WIN);
                g2.fillRect(x0, y0, winW, h);
                g2.setColor(WDL_DRAW);
                g2.fillRect(x0 + winW, y0, drawW, h);
                g2.setColor(WDL_LOSS);
                g2.fillRect(x0 + winW + drawW, y0, lossW, h);

                g2.setFont(getFont().deriveFont(Math.max(10f, getFont().getSize2D() - 1f)));
                FontMetrics fm = g2.getFontMetrics();

                g2.setColor(Color.BLACK);
                drawLabel(g2, fm, winPct + "%", x0, winW, y0, h);
                g2.setColor(Color.LIGHT_GRAY);
                drawLabel(g2, fm, drawPct + "%", x0 + winW, drawW, y0, h);
                drawLabel(g2, fm, lossPct + "%", x0 + winW + drawW, lossW, y0, h);
            } finally {
                g2.dispose();
            }
        }

        private static void drawLabel(Graphics2D g2, FontMetrics fm, String txt,
                                      int startX, int segW, int y0, int h) {
            if (segW <= 0) {
                return;
            }
            int tw = fm.stringWidth(txt);
            if (tw + 4 > segW) {
                return;
            }
            int tx = startX + (segW - tw) / 2;
            int ty = y0 + (h + fm.getAscent() - fm.getDescent()) / 2;
            g2.drawString(txt, tx, ty);
        }
    }
}
