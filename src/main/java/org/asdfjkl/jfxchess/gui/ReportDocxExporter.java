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
import org.asdfjkl.jfxchess.lib.PlayerSide;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

// Zero-dependency ISO/IEC 29500 OOXML (.docx) exporter for editable Player Reports.
public final class ReportDocxExporter {

    public static final String DOCX_EXTENSION = ".docx";
    private static final int MAX_EXPORT_OPENINGS = 12;
    private static final int MAX_FIRST_MOVES = 5;
    private static final int SPLIT_KEEP_TRAILING = -1;
    private static final int CORE_PROPS_INIT_CAP = 512;
    private static final int XML_MIN_CHAR = 0x20;
    private static final int XML_MAX_BMP_CHAR = 0xFFFD;
    private static final long CHART_EMU_WIDTH = 5_760_000L;   // ~6.3 in
    private static final long CHART_EMU_HEIGHT = 2_160_000L;  // ~2.36 in

    private static final String COLOR_ACCENT = "1F4E79";
    private static final String COLOR_HEADER_BG = "E8EEF5";
    private static final String COLOR_ALT_ROW = "F7F9FC";
    private static final String COLOR_BORDER = "D0D7DE";
    private static final String COLOR_MUTED = "57606A";

    private ReportDocxExporter() {
    }

    public static String normalizePath(String filename) {
        Objects.requireNonNull(filename, "filename");
        if (filename.toLowerCase(Locale.ROOT).endsWith(DOCX_EXTENSION)) {
            return filename;
        }
        return filename + DOCX_EXTENSION;
    }

    public static void export(PlayerReport report, Path outputPath) throws IOException {
        Objects.requireNonNull(report, "report");
        Objects.requireNonNull(outputPath, "outputPath");

        Path normalized = outputPath.toAbsolutePath().normalize();
        Path parent = normalized.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        byte[] chartPng = null;
        if (!report.getEloHistory().isEmpty()) {
            chartPng = EloChartPainter.renderPngBytes(
                    report, EloChartPainter.EXPORT_WIDTH, EloChartPainter.EXPORT_HEIGHT);
        }

        Path tmp = Files.createTempFile(parent, ".jfxchess-docx-", ".tmp");
        boolean moved = false;
        try {
            try (ZipOutputStream zos = new ZipOutputStream(
                    new BufferedOutputStream(Files.newOutputStream(tmp)))) {
                putTextEntry(zos, "[Content_Types].xml", buildContentTypes(chartPng != null));
                putTextEntry(zos, "_rels/.rels", buildRootRels());
                putTextEntry(zos, "docProps/core.xml", buildCoreProps(report));
                putTextEntry(zos, "word/_rels/document.xml.rels", buildDocRels(chartPng != null));
                putTextEntry(zos, "word/styles.xml", buildStyles());
                putTextEntry(zos, "word/document.xml", buildDocumentXml(report, chartPng != null));
                if (chartPng != null) {
                    putBinaryEntry(zos, "word/media/elo_chart.png", chartPng);
                }
            }
            moveAtomically(tmp, normalized);
            moved = true;
        } finally {
            if (!moved) {
                Files.deleteIfExists(tmp);
            }
        }
    }

    private static String buildDocumentXml(PlayerReport r, boolean hasChart) {
        StringBuilder sb = new StringBuilder(32768);
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n");
        sb.append("<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" ")
                .append("xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" ")
                .append("xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\" ")
                .append("xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" ")
                .append("xmlns:pic=\"http://schemas.openxmlformats.org/drawingml/2006/picture\">\n");
        sb.append("<w:body>\n");

        // Title and player identity block
        String fullTitle = r.getTitle().isEmpty()
                ? r.getPlayerName()
                : (r.getTitle() + " " + r.getPlayerName());
        addTitleParagraph(sb, fullTitle + " — " + I18n.tr("report.title"));
        addMutedParagraph(sb, buildIdentitySubtitle(r));
        if (r.getAliases().size() > 1) {
            addMutedParagraph(sb, String.format(Locale.ROOT, I18n.tr("report.docx.mergedAliases"), String.join(" · ", r.getAliases())));
        }
        addMutedParagraph(sb, String.format(Locale.ROOT,
                I18n.tr("report.docx.sourceGenerated"),
                orDash(r.getSourceDbName()), orDash(r.getGeneratedAt())));

        // Overview KPIs
        addSectionHeading(sb, I18n.tr("report.docx.section.overview"));
        appendSummaryTable(sb, r);

        // Recent Form
        if (!r.getRecentGames().isEmpty()) {
            addSectionHeading(sb, String.format(Locale.ROOT, I18n.tr("report.docx.section.recentForm"), r.getRecentGames().size()));
            appendRecentFormSection(sb, r);
        }

        // Elo Progression Chart
        if (hasChart) {
            addSectionHeading(sb, I18n.tr("report.ui.eloProgression"));
            appendChartParagraph(sb);
        }

        // Performance by Color
        addSectionHeading(sb, I18n.tr("report.docx.section.performanceColor"));
        appendColorPerformanceTable(sb, r);

        // Performance vs Opponent Rating Categories
        if (!r.getRatingBuckets().isEmpty()) {
            addSectionHeading(sb, I18n.tr("report.ui.performanceAgainstCategories"));
            appendRatingCategoriesTable(sb, r);
        }

        // Opening Repertoire as White
        addSectionHeading(sb, String.format(Locale.ROOT, I18n.tr("report.ui.openingRepertoire"), I18n.tr("report.book.side.white")));
        appendFirstMovesParagraph(sb, I18n.tr("report.ui.firstMoves"), r.getWhiteFirstMoves(),
                r.getWhiteStats().getGames());
        appendOpeningsTable(sb,
                r.getOpenings(PlayerSide.WHITE, PlayerReport.OpeningGrouping.FAMILY),
                r.getWhiteStats().getGames());

        // Opening Repertoire as Black
        addSectionHeading(sb, String.format(Locale.ROOT, I18n.tr("report.ui.openingRepertoire"), I18n.tr("report.book.side.black")));
        appendFirstMovesParagraph(sb, I18n.tr("report.ui.repliesE4"), r.getBlackVsE4(), sumShares(r.getBlackVsE4()));
        appendFirstMovesParagraph(sb, I18n.tr("report.ui.repliesD4"), r.getBlackVsD4(), sumShares(r.getBlackVsD4()));
        appendOpeningsTable(sb,
                r.getOpenings(PlayerSide.BLACK, PlayerReport.OpeningGrouping.FAMILY),
                r.getBlackStats().getGames());

        // Frequent Opponents
        if (!r.getTopOpponents().isEmpty()) {
            addSectionHeading(sb, I18n.tr("report.ui.mostFrequentOpponents"));
            appendOpponentsTable(sb, r.getTopOpponents());
        }

        // A4 portrait page geometry (~20 mm margins)
        sb.append("<w:sectPr>")
                .append("<w:pgSz w:w=\"11906\" w:h=\"16838\"/>")
                .append("<w:pgMar w:top=\"1134\" w:right=\"1134\" w:bottom=\"1134\" w:left=\"1134\" ")
                .append("w:header=\"708\" w:footer=\"708\" w:gutter=\"0\"/>")
                .append("</w:sectPr>\n");
        sb.append("</w:body></w:document>");
        return sb.toString();
    }

    private static void appendSummaryTable(StringBuilder sb, PlayerReport r) {
        String scoreText = (r.getDecidedGames() > 0)
                ? String.format(Locale.ROOT, "%.1f%% (%dW · %dD · %dL)",
                r.getScorePct(), r.getWins(), r.getDraws(), r.getLosses())
                : "--";
        String gamesText = (r.getUnfinishedGames() > 0)
                ? String.format(Locale.ROOT, I18n.tr("report.docx.games.unfinished"), r.getTotalGames(), r.getUnfinishedGames())
                : Integer.toString(r.getTotalGames());
        String latestElo = formatEloYear(r.getLatestElo(), r.getLatestEloYear());
        String peakElo = formatEloYear(r.getPeakElo(), r.getPeakEloYear());
        String dateSpan = r.getFirstGameDate().isEmpty()
                ? "--"
                : (r.getFirstGameDate() + " – " + r.getLastGameDate());
        String avgOpp = (r.getAvgOppElo() > 0)
                ? String.format(Locale.ROOT, I18n.tr("report.docx.avgOpponent.rated"), r.getAvgOppElo(), r.getRatedOppGames())
                : "--";
        String perf = PlayerReport.formatPerf(r.getPerfRating(), r.getPerfBound());
        String style = (r.getStyleStats().getGamesWithMoves() > 0)
                ? String.format(Locale.ROOT, I18n.tr("report.docx.style.withMoves"),
                r.getStyleStats().getAvgMoves(), r.getStyleStats().getDrawPct())
                : String.format(Locale.ROOT, I18n.tr("report.docx.style.drawRateOnly"), r.getStyleStats().getDrawPct());

        int[] widths = {2400, 2419, 2400, 2419};
        beginTable(sb, widths);
        addTableRow(sb, widths, new String[]{I18n.tr("report.docx.totalGames"), gamesText, I18n.tr("report.ui.score"), scoreText}, false, false);
        addTableRow(sb, widths, new String[]{I18n.tr("report.ui.latestElo"), latestElo, I18n.tr("report.ui.peakElo"), peakElo}, false, true);
        addTableRow(sb, widths, new String[]{I18n.tr("report.docx.avgOpponentElo"), avgOpp, I18n.tr("report.docx.performanceRp"), perf}, false, false);
        addTableRow(sb, widths, new String[]{I18n.tr("report.docx.dateSpan"), dateSpan, I18n.tr("report.docx.playingStyle"), style}, false, true);
        endTable(sb);
    }

    private static void appendRecentFormSection(StringBuilder sb, PlayerReport r) {
        List<PlayerReport.RecentGame> recent = r.getRecentGames();
        int w = 0;
        int d = 0;
        int l = 0;
        StringBuilder strip = new StringBuilder();
        for (int i = 0; i < recent.size(); i++) {
            PlayerReport.RecentGame g = recent.get(i);
            if (i > 0) {
                strip.append(' ');
            }
            if (g.getOutcome() == PlayerReport.GameOutcome.WIN) {
                w++;
                strip.append('W');
            } else if (g.getOutcome() == PlayerReport.GameOutcome.DRAW) {
                d++;
                strip.append('D');
            } else {
                l++;
                strip.append('L');
            }
        }
        double pct = ((w + 0.5 * d) / recent.size()) * 100.0;
        addNormalParagraph(sb, String.format(Locale.ROOT,
                I18n.tr("report.docx.recentForm.summary"),
                strip.toString(), pct, w, d, l));
    }

    private static void appendColorPerformanceTable(StringBuilder sb, PlayerReport r) {
        int[] widths = {1400, 1100, 900, 900, 900, 1300, 1500, 1638};
        beginTable(sb, widths);
        addTableRow(sb, widths,
                new String[]{I18n.tr("report.docx.color"), I18n.tr("report.ui.games"),
                        I18n.tr("report.ui.winAbbr"), I18n.tr("report.ui.drawAbbr"),
                        I18n.tr("report.ui.lossAbbr"), I18n.tr("report.ui.score"),
                        I18n.tr("report.docx.avgOpponentShort"), I18n.tr("report.ui.performance")},
                true, false);
        appendColorRow(sb, widths, I18n.tr("report.book.side.white"), r.getWhiteStats(), false);
        appendColorRow(sb, widths, I18n.tr("report.book.side.black"), r.getBlackStats(), true);
        endTable(sb);
    }

    private static void appendColorRow(StringBuilder sb,
                                       int[] widths,
                                       String label,
                                       PlayerReport.ColorStats cs,
                                       boolean alt) {
        String score = (cs.getDecidedGames() > 0)
                ? String.format(Locale.ROOT, "%.1f%%", cs.getScorePct())
                : "--";
        addTableRow(sb, widths, new String[]{
                label,
                Integer.toString(cs.getGames()),
                Integer.toString(cs.getWins()),
                Integer.toString(cs.getDraws()),
                Integer.toString(cs.getLosses()),
                score,
                cs.getAvgOppElo() > 0 ? Integer.toString(cs.getAvgOppElo()) : "--",
                PlayerReport.formatPerf(cs.getPerfRating(), cs.getPerfBound())
        }, false, alt);
    }

    private static void appendRatingCategoriesTable(StringBuilder sb, PlayerReport r) {
        int[] widths = {2400, 1300, 1200, 1200, 1200, 2338};
        beginTable(sb, widths);
        addTableRow(sb, widths,
                new String[]{I18n.tr("report.ui.opponentElo"), I18n.tr("report.ui.games"),
                        I18n.tr("report.docx.wins"), I18n.tr("report.docx.draws"),
                        I18n.tr("report.docx.losses"), I18n.tr("report.ui.score")},
                true, false);
        List<PlayerReport.RatingBucket> buckets = r.getRatingBuckets();
        for (int i = 0; i < buckets.size(); i++) {
            PlayerReport.RatingBucket b = buckets.get(i);
            String score = (b.getDecidedGames() > 0)
                    ? String.format(Locale.ROOT, "%.1f%%", b.getScorePct())
                    : "--";
            addTableRow(sb, widths, new String[]{
                    b.getLabel(),
                    Integer.toString(b.getGames()),
                    Integer.toString(b.getWins()),
                    Integer.toString(b.getDraws()),
                    Integer.toString(b.getLosses()),
                    score
            }, false, (i % 2) == 1);
        }
        endTable(sb);
    }

    private static void appendFirstMovesParagraph(StringBuilder sb,
                                                  String prefix,
                                                  List<PlayerReport.MoveShare> shares,
                                                  int total) {
        if (shares.isEmpty() || total <= 0) {
            return;
        }
        StringBuilder line = new StringBuilder(prefix);
        int limit = Math.min(MAX_FIRST_MOVES, shares.size());
        for (int i = 0; i < limit; i++) {
            PlayerReport.MoveShare ms = shares.get(i);
            if (i > 0) {
                line.append(" · ");
            }
            double pct = (ms.getGames() * 100.0) / total;
            line.append(ms.getSan()).append(String.format(Locale.ROOT, " (%.0f%%, %d)", pct, ms.getGames()));
        }
        addMutedParagraph(sb, line.toString());
    }

    private static void appendOpeningsTable(StringBuilder sb,
                                            List<PlayerReport.OpeningStat> list,
                                            int colorTotalGames) {
        if (list.isEmpty()) {
            addMutedParagraph(sb, I18n.tr("report.ui.noOpeningData"));
            return;
        }
        int[] widths = {4438, 800, 900, 1000, 1300, 1200};
        beginTable(sb, widths);
        addTableRow(sb, widths,
                new String[]{I18n.tr("report.ui.openingMoves"), "ECO", I18n.tr("report.ui.games"),
                        I18n.tr("report.ui.score"), I18n.tr("report.ui.wdlHeader"),
                        I18n.tr("report.ui.performanceShort")},
                true, false);
        int limit = Math.min(MAX_EXPORT_OPENINGS, list.size());
        for (int i = 0; i < limit; i++) {
            PlayerReport.OpeningStat o = list.get(i);
            String titleAndMoves = o.getMoves().isEmpty()
                    ? o.getName()
                    : (o.getName() + "\n" + o.getMoves());
            String share = (colorTotalGames > 0)
                    ? String.format(Locale.ROOT, "%d (%.0f%%)",
                    o.getGames(), (o.getGames() * 100.0) / colorTotalGames)
                    : Integer.toString(o.getGames());
            String score = (o.getDecidedGames() > 0)
                    ? String.format(Locale.ROOT, "%.1f%%", o.getScorePct())
                    : "--";
            String wdl = o.getWins() + " / " + o.getDraws() + " / " + o.getLosses();
            addTableRow(sb, widths, new String[]{
                    titleAndMoves,
                    orDash(o.getEco()),
                    share,
                    score,
                    wdl,
                    PlayerReport.formatPerf(o.getPerfRating(), o.getPerfBound())
            }, false, (i % 2) == 1);
        }
        endTable(sb);
    }

    private static void appendOpponentsTable(StringBuilder sb, List<PlayerReport.OpponentStat> list) {
        int[] widths = {3638, 1200, 1200, 1200, 1200, 1200};
        beginTable(sb, widths);
        addTableRow(sb, widths,
                new String[]{I18n.tr("report.ui.opponent"), I18n.tr("report.ui.games"),
                        I18n.tr("report.docx.wins"), I18n.tr("report.docx.draws"),
                        I18n.tr("report.docx.losses"), I18n.tr("report.ui.score")},
                true, false);
        for (int i = 0; i < list.size(); i++) {
            PlayerReport.OpponentStat o = list.get(i);
            String score = (o.getDecidedGames() > 0)
                    ? String.format(Locale.ROOT, "%.1f%%", o.getScorePct())
                    : "--";
            addTableRow(sb, widths, new String[]{
                    o.getName(),
                    Integer.toString(o.getGames()),
                    Integer.toString(o.getWins()),
                    Integer.toString(o.getDraws()),
                    Integer.toString(o.getLosses()),
                    score
            }, false, (i % 2) == 1);
        }
        endTable(sb);
    }

    private static void appendChartParagraph(StringBuilder sb) {
        sb.append("<w:p><w:pPr><w:jc w:val=\"center\"/><w:spacing w:before=\"80\" w:after=\"120\"/></w:pPr>")
                .append("<w:r><w:drawing><wp:inline distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\">")
                .append("<wp:extent cx=\"").append(CHART_EMU_WIDTH)
                .append("\" cy=\"").append(CHART_EMU_HEIGHT).append("\"/>")
                .append("<wp:docPr id=\"1\" name=\"Elo Progression Chart\"/>")
                .append("<wp:cNvGraphicFramePr><a:graphicFrameLocks noChangeAspect=\"1\"/></wp:cNvGraphicFramePr>")
                .append("<a:graphic><a:graphicData uri=\"http://schemas.openxmlformats.org/drawingml/2006/picture\">")
                .append("<pic:pic><pic:nvPicPr><pic:cNvPr id=\"0\" name=\"elo_chart.png\"/><pic:cNvPicPr/></pic:nvPicPr>")
                .append("<pic:blipFill><a:blip r:embed=\"rId2\"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>")
                .append("<pic:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"")
                .append(CHART_EMU_WIDTH).append("\" cy=\"").append(CHART_EMU_HEIGHT).append("\"/></a:xfrm>")
                .append("<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></pic:spPr>")
                .append("</pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>\n");
    }

    private static void addTitleParagraph(StringBuilder sb, String text) {
        sb.append("<w:p><w:pPr><w:pStyle w:val=\"Heading1\"/></w:pPr><w:r><w:t>")
                .append(escapeXml(text)).append("</w:t></w:r></w:p>\n");
    }

    private static void addSectionHeading(StringBuilder sb, String text) {
        sb.append("<w:p><w:pPr><w:pStyle w:val=\"Heading2\"/></w:pPr><w:r><w:t>")
                .append(escapeXml(text)).append("</w:t></w:r></w:p>\n");
    }

    private static void addNormalParagraph(StringBuilder sb, String text) {
        sb.append("<w:p><w:r><w:t xml:space=\"preserve\">")
                .append(escapeXml(text)).append("</w:t></w:r></w:p>\n");
    }

    private static void addMutedParagraph(StringBuilder sb, String text) {
        sb.append("<w:p><w:pPr><w:spacing w:before=\"20\" w:after=\"60\"/></w:pPr>")
                .append("<w:r><w:rPr><w:color w:val=\"").append(COLOR_MUTED)
                .append("\"/><w:sz w:val=\"18\"/></w:rPr><w:t xml:space=\"preserve\">")
                .append(escapeXml(text)).append("</w:t></w:r></w:p>\n");
    }

    private static void beginTable(StringBuilder sb, int[] colWidths) {
        int total = 0;
        for (int w : colWidths) {
            total += w;
        }
        sb.append("<w:tbl><w:tblPr>")
                .append("<w:tblW w:w=\"").append(total).append("\" w:type=\"dxa\"/>")
                .append("<w:tblBorders>")
                .append("<w:top w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"").append(COLOR_BORDER).append("\"/>")
                .append("<w:bottom w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"").append(COLOR_BORDER).append("\"/>")
                .append("<w:insideH w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"").append(COLOR_BORDER).append("\"/>")
                .append("<w:left w:val=\"none\"/><w:right w:val=\"none\"/><w:insideV w:val=\"none\"/>")
                .append("</w:tblBorders>")
                .append("<w:tblCellMar><w:top w:w=\"70\" w:type=\"dxa\"/><w:bottom w:w=\"70\" w:type=\"dxa\"/>")
                .append("<w:left w:w=\"100\" w:type=\"dxa\"/><w:right w:w=\"100\" w:type=\"dxa\"/></w:tblCellMar>")
                .append("</w:tblPr><w:tblGrid>");
        for (int w : colWidths) {
            sb.append("<w:gridCol w:w=\"").append(w).append("\"/>");
        }
        sb.append("</w:tblGrid>\n");
    }

    private static void addTableRow(StringBuilder sb,
                                    int[] colWidths,
                                    String[] cells,
                                    boolean header,
                                    boolean altShade) {
        sb.append("<w:tr>");
        if (header) {
            sb.append("<w:trPr><w:tblHeader/></w:trPr>");
        }
        String fill = header ? COLOR_HEADER_BG : (altShade ? COLOR_ALT_ROW : null);

        for (int i = 0; i < cells.length; i++) {
            sb.append("<w:tc><w:tcPr><w:tcW w:w=\"").append(colWidths[i]).append("\" w:type=\"dxa\"/>");
            if (fill != null) {
                sb.append("<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"").append(fill).append("\"/>");
            }
            sb.append("</w:tcPr>");

            // Keep trailing empty lines so every <w:tc> contains >= 1 <w:p> (OOXML requirement).
            String cellText = (cells[i] == null) ? "" : cells[i];
            String[] lines = cellText.split("\n", SPLIT_KEEP_TRAILING);
            for (int l = 0; l < lines.length; l++) {
                sb.append("<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"20\"/></w:pPr><w:r><w:rPr>");
                if (header) {
                    sb.append("<w:b/><w:color w:val=\"").append(COLOR_ACCENT).append("\"/>");
                } else if (l > 0) {
                    sb.append("<w:color w:val=\"").append(COLOR_MUTED).append("\"/><w:sz w:val=\"17\"/>");
                }
                sb.append("</w:rPr><w:t xml:space=\"preserve\">")
                        .append(escapeXml(lines[l]))
                        .append("</w:t></w:r></w:p>");
            }
            sb.append("</w:tc>");
        }
        sb.append("</w:tr>\n");
    }

    private static void endTable(StringBuilder sb) {
        sb.append("</w:tbl>\n");
    }

    private static String buildContentTypes(boolean hasChart) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
                .append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">")
                .append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>")
                .append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>");
        if (hasChart) {
            sb.append("<Default Extension=\"png\" ContentType=\"image/png\"/>");
        }
        sb.append("<Override PartName=\"/word/document.xml\" ")
                .append("ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>")
                .append("<Override PartName=\"/word/styles.xml\" ")
                .append("ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml\"/>")
                .append("<Override PartName=\"/docProps/core.xml\" ")
                .append("ContentType=\"application/vnd.openxmlformats-package.core-properties+xml\"/>")
                .append("</Types>");
        return sb.toString();
    }

    private static String buildRootRels() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>"
                + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties\" Target=\"docProps/core.xml\"/>"
                + "</Relationships>";
    }

    private static String buildDocRels(boolean hasChart) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
                .append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
                .append("<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>");
        if (hasChart) {
            sb.append("<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"media/elo_chart.png\"/>");
        }
        sb.append("</Relationships>");
        return sb.toString();
    }

    private static String buildStyles() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                + "<w:styles xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">"
                + "<w:docDefaults><w:rPrDefault><w:rPr>"
                + "<w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\" w:cs=\"Calibri\"/>"
                + "<w:sz w:val=\"20\"/><w:szCs w:val=\"20\"/>"
                + "</w:rPr></w:rPrDefault></w:docDefaults>"
                + "<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\">"
                + "<w:name w:val=\"Normal\"/><w:pPr><w:spacing w:after=\"80\"/></w:pPr></w:style>"
                + "<w:style w:type=\"paragraph\" w:styleId=\"Heading1\"><w:name w:val=\"heading 1\"/>"
                + "<w:pPr><w:spacing w:before=\"0\" w:after=\"100\"/></w:pPr>"
                + "<w:rPr><w:b/><w:color w:val=\"" + COLOR_ACCENT + "\"/><w:sz w:val=\"34\"/></w:rPr></w:style>"
                + "<w:style w:type=\"paragraph\" w:styleId=\"Heading2\"><w:name w:val=\"heading 2\"/>"
                + "<w:pPr><w:keepNext/><w:spacing w:before=\"220\" w:after=\"80\"/></w:pPr>"
                + "<w:rPr><w:b/><w:color w:val=\"" + COLOR_ACCENT + "\"/><w:sz w:val=\"24\"/></w:rPr></w:style>"
                + "</w:styles>";
    }

    private static String buildCoreProps(PlayerReport r) {
        StringBuilder sb = new StringBuilder(CORE_PROPS_INIT_CAP);
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
                .append("<cp:coreProperties xmlns:cp=\"http://schemas.openxmlformats.org/package/2006/metadata/core-properties\" ")
                .append("xmlns:dc=\"http://purl.org/dc/elements/1.1/\" ")
                .append("xmlns:dcterms=\"http://purl.org/dc/terms/\" ")
                .append("xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\">")
                .append("<dc:title>").append(escapeXml(r.getPlayerName() + " - " + I18n.tr("report.title"))).append("</dc:title>")
                .append("<dc:creator>JFXChess</dc:creator>");
        // Omit dcterms:created when blank to avoid invalid empty W3CDTF metadata.
        String created = r.getGeneratedAt();
        if (created != null && !created.isBlank()) {
            String escaped = escapeXml(created.trim());
            if (!escaped.isEmpty()) {
                sb.append("<dcterms:created xsi:type=\"dcterms:W3CDTF\">")
                        .append(escaped)
                        .append("</dcterms:created>");
            }
        }
        sb.append("</cp:coreProperties>");
        return sb.toString();
    }

    private static String buildIdentitySubtitle(PlayerReport r) {
        String status;
        if (r.getActivityStatus() == PlayerReport.ActivityStatus.ACTIVE) {
            status = String.format(Locale.ROOT, I18n.tr("report.docx.status.active"), r.getLastGameYear());
        } else if (r.getActivityStatus() == PlayerReport.ActivityStatus.INACTIVE) {
            status = String.format(Locale.ROOT, I18n.tr("report.docx.status.inactive"), r.getLastGameYear());
        } else {
            status = I18n.tr("report.docx.status.unknown");
        }
        return String.format(Locale.ROOT, I18n.tr("report.docx.identity.subtitle"),
                status, orDash(r.getCountry()), orDash(r.getFideId()));
    }

    private static String formatEloYear(int elo, int year) {
        if (elo <= 0) {
            return "--";
        }
        return (year > 0) ? (elo + " (" + year + ")") : Integer.toString(elo);
    }

    private static int sumShares(List<PlayerReport.MoveShare> shares) {
        int sum = 0;
        for (PlayerReport.MoveShare ms : shares) {
            sum += ms.getGames();
        }
        return sum;
    }

    private static String orDash(String s) {
        return (s == null || s.isBlank()) ? "--" : s;
    }

    private static void putTextEntry(ZipOutputStream zos, String name, String content) throws IOException {
        putBinaryEntry(zos, name, content.getBytes(StandardCharsets.UTF_8));
    }

    private static void putBinaryEntry(ZipOutputStream zos, String name, byte[] bytes) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(bytes);
        zos.closeEntry();
    }

    private static void moveAtomically(Path tmp, Path target) throws IOException {
        try {
            Files.move(tmp, target,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    // Escape XML reserved chars and drop illegal XML 1.0 code units (nonchars, lone surrogates, controls).
    static String escapeXml(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        int len = raw.length();
        StringBuilder sb = new StringBuilder(len + 16);
        for (int i = 0; i < len; i++) {
            char c = raw.charAt(i);
            if (c == '&') {
                sb.append("&amp;");
            } else if (c == '<') {
                sb.append("&lt;");
            } else if (c == '>') {
                sb.append("&gt;");
            } else if (c == '"') {
                sb.append("&quot;");
            } else if (c == '\'') {
                sb.append("&apos;");
            } else if (Character.isHighSurrogate(c)) {
                if (i + 1 < len && Character.isLowSurrogate(raw.charAt(i + 1))) {
                    sb.append(c).append(raw.charAt(i + 1));
                    i++;
                }
            } else if (Character.isLowSurrogate(c)) {
                // Strip unpaired low surrogate.
            } else if (c == '\t' || c == '\n' || c == '\r'
                    || (c >= XML_MIN_CHAR && c <= XML_MAX_BMP_CHAR)) {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
