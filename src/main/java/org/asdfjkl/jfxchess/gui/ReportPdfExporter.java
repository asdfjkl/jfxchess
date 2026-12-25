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
import org.openpdf.text.Document;
import org.openpdf.text.DocumentException;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.Image;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.ColumnText;
import org.openpdf.text.pdf.FontSelector;
import org.openpdf.text.pdf.PdfContentByte;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfPageEventHelper;
import org.openpdf.text.pdf.PdfWriter;

import java.awt.Color;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

// OpenPDF 3.0.x print-ready PDF exporter with embedded Liberation Sans Unicode fonts.
public final class ReportPdfExporter {

    public static final String PDF_EXTENSION = ".pdf";
    private static final String FONT_REGULAR_RES = "/fonts/LiberationSans-Regular.ttf";
    private static final String FONT_BOLD_RES = "/fonts/LiberationSans-Bold.ttf";
    private static final float PAGE_MARGIN = 36f;
    private static final float PAGE_BOTTOM_MARGIN = 44f;
    private static final float LEADING_FACTOR = 1.5f;
    private static final float OPENINGS_SPACING_AFTER = 8f;
    private static final float SIZE_TITLE = 17f;
    private static final float SIZE_SECTION = 11.5f;
    private static final float SIZE_BODY = 9.5f;
    private static final float SIZE_SMALL = 8.2f;
    private static final float SIZE_MUTED = 8.8f;
    private static final int MAX_EXPORT_OPENINGS = 12;
    private static final int MAX_FIRST_MOVES = 5;

    private static final String NO_OPENING_DATA = I18n.tr("pdf.noOpeningData");
    private static final String TTC_EXTENSION = ".ttc";
    private static final String TTC_INDEX_SUFFIX = ",0";
    private static final String ENV_WINDIR = "WINDIR";
    private static final String DEFAULT_WINDIR = "C:\\Windows";
    private static final String WIN_FONTS_SUBDIR = "Fonts";
    private static final String OS_NAME_PROP = "os.name";
    private static final String OS_WIN = "win";
    private static final String OS_MAC = "mac";

    // Grouped by logical family so only the first loadable face per family is added.
    private static final String[][] WIN_REGULAR_FAMILIES = {
            {"segoeui.ttf"},
            {"arial.ttf"},
            {"YuGothR.ttc", "YuGothM.ttc"},
            {"msyh.ttc"},
            {"malgun.ttf"},
            {"Nirmala.ttf", "Nirmala.ttc"}
    };
    private static final String[][] WIN_BOLD_FAMILIES = {
            {"segoeuib.ttf", "segoeui.ttf"},
            {"arialbd.ttf", "arial.ttf"},
            {"YuGothB.ttc", "YuGothR.ttc", "YuGothM.ttc"},
            {"msyhbd.ttc", "msyh.ttc"},
            {"malgunbd.ttf", "malgun.ttf"},
            {"NirmalaB.ttf", "Nirmala.ttc", "Nirmala.ttf"}
    };
    private static final String[][] MAC_REGULAR_FAMILIES = {
            {"/Library/Fonts/Arial Unicode.ttf", "/System/Library/Fonts/Supplemental/Arial Unicode.ttf"},
            {"/System/Library/Fonts/PingFang.ttc"},
            {"/System/Library/Fonts/Hiragino Sans GB.ttc", "/System/Library/Fonts/\u30D2\u30E9\u30AE\u30CE\u89D2\u30B4\u30B7\u30C3\u30AF W3.ttc"},
            {"/System/Library/Fonts/AppleSDGothicNeo.ttc"},
            {"/System/Library/Fonts/GeezaPro.ttc"}
    };
    private static final String[][] MAC_BOLD_FAMILIES = {
            {"/Library/Fonts/Arial Unicode.ttf", "/System/Library/Fonts/Supplemental/Arial Unicode.ttf"},
            {"/System/Library/Fonts/PingFang.ttc"},
            {"/System/Library/Fonts/Hiragino Sans GB.ttc", "/System/Library/Fonts/\u30D2\u30E9\u30AE\u30CE\u89D2\u30B4\u30B7\u30C3\u30AF W6.ttc", "/System/Library/Fonts/\u30D2\u30E9\u30AE\u30CE\u89D2\u30B4\u30B7\u30C3\u30AF W3.ttc"},
            {"/System/Library/Fonts/AppleSDGothicNeo.ttc"},
            {"/System/Library/Fonts/GeezaPro.ttc"}
    };
    private static final String[][] LINUX_REGULAR_FAMILIES = {
            {"/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
                    "/usr/share/fonts/dejavu-sans-fonts/DejaVuSans.ttf",
                    "/usr/share/fonts/TTF/DejaVuSans.ttf",
                    "/usr/share/fonts/dejavu/DejaVuSans.ttf"},
            {"/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
                    "/usr/share/fonts/noto-cjk/NotoSansCJK-Regular.ttc",
                    "/usr/share/fonts/google-noto-cjk/NotoSansCJK-Regular.ttc",
                    "/usr/share/fonts/truetype/noto/NotoSansCJK-Regular.ttc",
                    "/usr/share/fonts/truetype/wqy/wqy-zenhei.ttc",
                    "/usr/share/fonts/truetype/droid/DroidSansFallbackFull.ttf"},
            {"/usr/share/fonts/truetype/noto/NotoSansArabic-Regular.ttf",
                    "/usr/share/fonts/noto/NotoSansArabic-Regular.ttf",
                    "/usr/share/fonts/truetype/noto/NotoSans-Regular.ttf"}
    };
    private static final String[][] LINUX_BOLD_FAMILIES = {
            {"/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
                    "/usr/share/fonts/dejavu-sans-fonts/DejaVuSans-Bold.ttf",
                    "/usr/share/fonts/TTF/DejaVuSans-Bold.ttf",
                    "/usr/share/fonts/dejavu/DejaVuSans-Bold.ttf",
                    "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
                    "/usr/share/fonts/dejavu-sans-fonts/DejaVuSans.ttf",
                    "/usr/share/fonts/TTF/DejaVuSans.ttf"},
            {"/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc",
                    "/usr/share/fonts/noto-cjk/NotoSansCJK-Bold.ttc",
                    "/usr/share/fonts/google-noto-cjk/NotoSansCJK-Bold.ttc",
                    "/usr/share/fonts/truetype/noto/NotoSansCJK-Bold.ttc",
                    "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
                    "/usr/share/fonts/noto-cjk/NotoSansCJK-Regular.ttc",
                    "/usr/share/fonts/google-noto-cjk/NotoSansCJK-Regular.ttc",
                    "/usr/share/fonts/truetype/wqy/wqy-zenhei.ttc",
                    "/usr/share/fonts/truetype/droid/DroidSansFallbackFull.ttf"},
            {"/usr/share/fonts/truetype/noto/NotoSansArabic-Bold.ttf",
                    "/usr/share/fonts/noto/NotoSansArabic-Bold.ttf",
                    "/usr/share/fonts/truetype/noto/NotoSansArabic-Regular.ttf",
                    "/usr/share/fonts/truetype/noto/NotoSans-Bold.ttf"}
    };

    private static final Object FONT_LOCK = new Object();
    private static volatile FontPack cachedFonts;

    private static final Color COLOR_ACCENT = new Color(31, 78, 121);
    private static final Color COLOR_TEXT = new Color(36, 41, 47);
    private static final Color COLOR_MUTED = new Color(95, 105, 115);
    private static final Color COLOR_HEADER_BG = new Color(232, 238, 245);
    private static final Color COLOR_ALT_ROW = new Color(247, 249, 252);
    private static final Color COLOR_BORDER = new Color(208, 215, 222);

    private enum FontWeight {
        REGULAR,
        BOLD
    }

    // Immutable FontSelector + explicit leading so FontSelector.process() matches font size.
    private static final class StyledFont {
        final FontSelector selector;
        final float leading;

        StyledFont(BaseFont primary, List<BaseFont> fallbacks, float size, Color color) {
            this.selector = new FontSelector();
            this.selector.addFont(new Font(primary, size, Font.NORMAL, color));
            for (BaseFont fallback : fallbacks) {
                this.selector.addFont(new Font(fallback, size, Font.NORMAL, color));
            }
            this.selector.setDefaultSize(size);
            this.selector.setDefaultColor(color);
            this.leading = size * LEADING_FACTOR;
        }
    }

    private static final class FontPack {
        final StyledFont title;
        final StyledFont section;
        final StyledFont body;
        final StyledFont bodyBold;
        final StyledFont small;
        final StyledFont muted;
        final StyledFont headerCell;

        FontPack(BaseFont regular,
                 BaseFont bold,
                 List<BaseFont> regularFallbacks,
                 List<BaseFont> boldFallbacks) {
            this.title = new StyledFont(bold, boldFallbacks, SIZE_TITLE, COLOR_ACCENT);
            this.section = new StyledFont(bold, boldFallbacks, SIZE_SECTION, COLOR_ACCENT);
            this.body = new StyledFont(regular, regularFallbacks, SIZE_BODY, COLOR_TEXT);
            this.bodyBold = new StyledFont(bold, boldFallbacks, SIZE_BODY, COLOR_TEXT);
            this.small = new StyledFont(regular, regularFallbacks, SIZE_SMALL, COLOR_MUTED);
            this.muted = new StyledFont(regular, regularFallbacks, SIZE_MUTED, COLOR_MUTED);
            this.headerCell = new StyledFont(bold, boldFallbacks, SIZE_MUTED, COLOR_ACCENT);
        }
    }

    private ReportPdfExporter() {
    }

    public static String normalizePath(String filename) {
        Objects.requireNonNull(filename, "filename");
        if (filename.toLowerCase(Locale.ROOT).endsWith(PDF_EXTENSION)) {
            return filename;
        }
        return filename + PDF_EXTENSION;
    }

    public static void export(PlayerReport report, Path outputPath) throws IOException {
        Objects.requireNonNull(report, "report");
        Objects.requireNonNull(outputPath, "outputPath");

        Path normalized = outputPath.toAbsolutePath().normalize();
        Path parent = normalized.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        FontPack fonts = getFonts();
        Path tmp = Files.createTempFile(parent, ".jfxchess-pdf-", ".tmp");
        boolean moved = false;

        try {
            Document doc = new Document(PageSize.A4, PAGE_MARGIN, PAGE_MARGIN,
                    PAGE_MARGIN, PAGE_BOTTOM_MARGIN);
            try (BufferedOutputStream out = new BufferedOutputStream(Files.newOutputStream(tmp))) {
                PdfWriter writer = PdfWriter.getInstance(doc, out);
                writer.setPageEvent(new FooterHelper(report.getPlayerName(), fonts.small));
                doc.addTitle(report.getPlayerName() + " - " + I18n.tr("pdf.playerReport"));
                doc.addCreator("JFXChess");
                doc.open();

                writeContent(doc, report, fonts);
                doc.close();
            } catch (DocumentException ex) {
                throw new IOException("PDF generation failed: " + ex.getMessage(), ex);
            }
            moveAtomically(tmp, normalized);
            moved = true;
        } finally {
            if (!moved) {
                Files.deleteIfExists(tmp);
            }
        }
    }

    private static void writeContent(Document doc, PlayerReport r, FontPack f)
            throws DocumentException, IOException {
        String fullTitle = r.getTitle().isEmpty()
                ? r.getPlayerName()
                : (r.getTitle() + " " + r.getPlayerName());
        Paragraph title = makeParagraph(fullTitle + " — " + I18n.tr("pdf.playerReport"), f.title);
        title.setSpacingAfter(4f);
        doc.add(title);

        Paragraph sub = makeParagraph(buildIdentityLine(r), f.muted);
        sub.setSpacingAfter(2f);
        doc.add(sub);

        if (r.getAliases().size() > 1) {
            Paragraph aliases = makeParagraph(
                    I18n.tr("pdf.mergedAliases") + String.join(" · ", r.getAliases()), f.small);
            aliases.setSpacingAfter(2f);
            doc.add(aliases);
        }

        Paragraph prov = makeParagraph(
                I18n.tr("pdf.source") + orDash(r.getSourceDbName()) + "   |   " + I18n.tr("pdf.generated") + orDash(r.getGeneratedAt()),
                f.small);
        prov.setSpacingAfter(10f);
        doc.add(prov);

        // Overview KPIs
        addHeading(doc, I18n.tr("pdf.overviewPlayingStyle"), f);
        doc.add(buildSummaryTable(r, f));

        // Recent Form
        if (!r.getRecentGames().isEmpty()) {
            addHeading(doc, String.format(I18n.tr("pdf.recentForm"), r.getRecentGames().size()), f);
            doc.add(buildRecentParagraph(r, f));
        }

        // Elo Progression Chart
        if (!r.getEloHistory().isEmpty()) {
            addHeading(doc, I18n.tr("pdf.eloProgression"), f);
            byte[] png = EloChartPainter.renderPngBytes(
                    r, EloChartPainter.EXPORT_WIDTH, EloChartPainter.EXPORT_HEIGHT);
            Image chartImg = Image.getInstance(png);
            float availW = doc.getPageSize().getWidth() - (2 * PAGE_MARGIN);
            chartImg.scaleToFit(availW, 200f);
            chartImg.setAlignment(Element.ALIGN_CENTER);
            chartImg.setSpacingAfter(8f);
            doc.add(chartImg);
        }

        // Performance by Color
        addHeading(doc, I18n.tr("pdf.performanceByColor"), f);
        doc.add(buildColorTable(r, f));

        // Rating Categories
        if (!r.getRatingBuckets().isEmpty()) {
            addHeading(doc, I18n.tr("pdf.performanceRatingCategories"), f);
            doc.add(buildRatingTable(r, f));
        }

        // Opening Repertoire as White
        addHeading(doc, I18n.tr("pdf.openingRepertoireWhite"), f);
        addFirstMovesLine(doc, I18n.tr("pdf.firstMoves"), r.getWhiteFirstMoves(), r.getWhiteStats().getGames(), f);
        doc.add(buildOpeningsTable(
                r.getOpenings(PlayerSide.WHITE, PlayerReport.OpeningGrouping.FAMILY),
                r.getWhiteStats().getGames(), f));

        // Opening Repertoire as Black
        addHeading(doc, I18n.tr("pdf.openingRepertoireBlack"), f);
        addFirstMovesLine(doc, I18n.tr("pdf.repliesE4"), r.getBlackVsE4(), sumShares(r.getBlackVsE4()), f);
        addFirstMovesLine(doc, I18n.tr("pdf.repliesD4"), r.getBlackVsD4(), sumShares(r.getBlackVsD4()), f);
        doc.add(buildOpeningsTable(
                r.getOpenings(PlayerSide.BLACK, PlayerReport.OpeningGrouping.FAMILY),
                r.getBlackStats().getGames(), f));

        // Frequent Opponents
        if (!r.getTopOpponents().isEmpty()) {
            addHeading(doc, I18n.tr("pdf.mostFrequentOpponents"), f);
            doc.add(buildOpponentsTable(r.getTopOpponents(), f));
        }
    }

    private static PdfPTable buildSummaryTable(PlayerReport r, FontPack f) {
        PdfPTable tbl = new PdfPTable(new float[]{1.2f, 1.8f, 1.3f, 1.8f});
        tbl.setWidthPercentage(100f);
        tbl.setSpacingAfter(8f);

        String scoreText = (r.getDecidedGames() > 0)
                ? String.format(Locale.ROOT, "%.1f%% (%dW · %dD · %dL)",
                r.getScorePct(), r.getWins(), r.getDraws(), r.getLosses())
                : "--";
        String gamesText = (r.getUnfinishedGames() > 0)
                ? (r.getTotalGames() + " (" + r.getUnfinishedGames() + " " + I18n.tr("pdf.unfinished") + ")")
                : Integer.toString(r.getTotalGames());
        String avgOpp = (r.getAvgOppElo() > 0)
                ? (r.getAvgOppElo() + " (" + r.getRatedOppGames() + " " + I18n.tr("pdf.rated") + ")")
                : "--";
        String span = r.getFirstGameDate().isEmpty()
                ? "--"
                : (r.getFirstGameDate() + " – " + r.getLastGameDate());
        String style = (r.getStyleStats().getGamesWithMoves() > 0)
                ? String.format(Locale.ROOT, I18n.tr("pdf.averageMovesDrawsFormat"),
                r.getStyleStats().getAvgMoves(), r.getStyleStats().getDrawPct())
                : String.format(Locale.ROOT, I18n.tr("pdf.drawsFormat"), r.getStyleStats().getDrawPct());

        addKvRow(tbl, I18n.tr("pdf.totalGames"), gamesText, I18n.tr("pdf.score"), scoreText, f, false);
        addKvRow(tbl, I18n.tr("pdf.latestElo"), formatEloYear(r.getLatestElo(), r.getLatestEloYear()),
                I18n.tr("pdf.peakElo"), formatEloYear(r.getPeakElo(), r.getPeakEloYear()), f, true);
        addKvRow(tbl, I18n.tr("pdf.averageOpponentElo"), avgOpp,
                I18n.tr("pdf.performanceRp"), PlayerReport.formatPerf(r.getPerfRating(), r.getPerfBound()), f, false);
        addKvRow(tbl, I18n.tr("pdf.dateSpan"), span, I18n.tr("pdf.playingStyle"), style, f, true);
        return tbl;
    }

    private static void addKvRow(PdfPTable tbl,
                                 String k1, String v1,
                                 String k2, String v2,
                                 FontPack f, boolean alt) {
        Color bg = alt ? COLOR_ALT_ROW : Color.WHITE;
        tbl.addCell(makeCell(k1, f.bodyBold, bg, Element.ALIGN_LEFT));
        tbl.addCell(makeCell(v1, f.body, bg, Element.ALIGN_LEFT));
        tbl.addCell(makeCell(k2, f.bodyBold, bg, Element.ALIGN_LEFT));
        tbl.addCell(makeCell(v2, f.body, bg, Element.ALIGN_LEFT));
    }

    private static Paragraph buildRecentParagraph(PlayerReport r, FontPack f) {
        List<PlayerReport.RecentGame> list = r.getRecentGames();
        int w = 0;
        int d = 0;
        int l = 0;
        StringBuilder strip = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            PlayerReport.RecentGame g = list.get(i);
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
        double pct = ((w + 0.5 * d) / list.size()) * 100.0;
        Paragraph p = makeParagraph(String.format(Locale.ROOT,
                "%s   |   %.1f%% (%dW · %dD · %dL)", strip, pct, w, d, l), f.body);
        p.setSpacingAfter(8f);
        return p;
    }

    private static PdfPTable buildColorTable(PlayerReport r, FontPack f) {
        PdfPTable tbl = new PdfPTable(new float[]{1.2f, 0.9f, 0.8f, 0.8f, 0.8f, 1.0f, 1.1f, 1.1f});
        tbl.setWidthPercentage(100f);
        tbl.setHeaderRows(1);
        tbl.setSpacingAfter(8f);

        addHeaderCells(tbl, new String[]{I18n.tr("pdf.color"), I18n.tr("pdf.games"), I18n.tr("pdf.winsShort"), I18n.tr("pdf.drawsShort"), I18n.tr("pdf.lossesShort"), I18n.tr("pdf.score"), I18n.tr("pdf.averageOpponentShort"), I18n.tr("pdf.performanceShort")}, f);
        addColorRow(tbl, I18n.tr("common.white"), r.getWhiteStats(), f, false);
        addColorRow(tbl, I18n.tr("common.black"), r.getBlackStats(), f, true);
        return tbl;
    }

    private static void addColorRow(PdfPTable tbl,
                                    String label,
                                    PlayerReport.ColorStats cs,
                                    FontPack f,
                                    boolean alt) {
        Color bg = alt ? COLOR_ALT_ROW : Color.WHITE;
        String score = (cs.getDecidedGames() > 0)
                ? String.format(Locale.ROOT, "%.1f%%", cs.getScorePct())
                : "--";
        tbl.addCell(makeCell(label, f.bodyBold, bg, Element.ALIGN_LEFT));
        tbl.addCell(makeCell(Integer.toString(cs.getGames()), f.body, bg, Element.ALIGN_RIGHT));
        tbl.addCell(makeCell(Integer.toString(cs.getWins()), f.body, bg, Element.ALIGN_RIGHT));
        tbl.addCell(makeCell(Integer.toString(cs.getDraws()), f.body, bg, Element.ALIGN_RIGHT));
        tbl.addCell(makeCell(Integer.toString(cs.getLosses()), f.body, bg, Element.ALIGN_RIGHT));
        tbl.addCell(makeCell(score, f.bodyBold, bg, Element.ALIGN_RIGHT));
        tbl.addCell(makeCell(cs.getAvgOppElo() > 0 ? Integer.toString(cs.getAvgOppElo()) : "--",
                f.body, bg, Element.ALIGN_RIGHT));
        tbl.addCell(makeCell(PlayerReport.formatPerf(cs.getPerfRating(), cs.getPerfBound()),
                f.body, bg, Element.ALIGN_RIGHT));
    }

    private static PdfPTable buildRatingTable(PlayerReport r, FontPack f) {
        PdfPTable tbl = new PdfPTable(new float[]{1.8f, 1.0f, 0.9f, 0.9f, 0.9f, 1.1f});
        tbl.setWidthPercentage(100f);
        tbl.setHeaderRows(1);
        tbl.setSpacingAfter(8f);

        addHeaderCells(tbl, new String[]{I18n.tr("pdf.opponentElo"), I18n.tr("pdf.games"), I18n.tr("pdf.wins"), I18n.tr("pdf.draws"), I18n.tr("pdf.losses"), I18n.tr("pdf.score")}, f);
        List<PlayerReport.RatingBucket> buckets = r.getRatingBuckets();
        for (int i = 0; i < buckets.size(); i++) {
            PlayerReport.RatingBucket b = buckets.get(i);
            Color bg = ((i % 2) == 1) ? COLOR_ALT_ROW : Color.WHITE;
            String score = (b.getDecidedGames() > 0)
                    ? String.format(Locale.ROOT, "%.1f%%", b.getScorePct())
                    : "--";
            tbl.addCell(makeCell(b.getLabel(), f.body, bg, Element.ALIGN_LEFT));
            tbl.addCell(makeCell(Integer.toString(b.getGames()), f.body, bg, Element.ALIGN_RIGHT));
            tbl.addCell(makeCell(Integer.toString(b.getWins()), f.body, bg, Element.ALIGN_RIGHT));
            tbl.addCell(makeCell(Integer.toString(b.getDraws()), f.body, bg, Element.ALIGN_RIGHT));
            tbl.addCell(makeCell(Integer.toString(b.getLosses()), f.body, bg, Element.ALIGN_RIGHT));
            tbl.addCell(makeCell(score, f.bodyBold, bg, Element.ALIGN_RIGHT));
        }
        return tbl;
    }

    private static Element buildOpeningsTable(List<PlayerReport.OpeningStat> list,
                                              int colorTotal,
                                              FontPack f) {
        // Match DOCX and GUI view instead of leaving a dangling section heading.
        if (list.isEmpty()) {
            Paragraph empty = makeParagraph(NO_OPENING_DATA, f.muted);
            empty.setSpacingAfter(OPENINGS_SPACING_AFTER);
            return empty;
        }

        PdfPTable tbl = new PdfPTable(new float[]{3.6f, 0.65f, 1.0f, 0.85f, 1.1f, 0.8f});
        tbl.setWidthPercentage(100f);
        tbl.setHeaderRows(1);
        tbl.setSpacingAfter(OPENINGS_SPACING_AFTER);

        addHeaderCells(tbl, new String[]{I18n.tr("pdf.openingCanonicalMoves"), "ECO", I18n.tr("pdf.games"), I18n.tr("pdf.score"), I18n.tr("pdf.wdl"), I18n.tr("pdf.performanceShort")}, f);
        int limit = Math.min(MAX_EXPORT_OPENINGS, list.size());
        for (int i = 0; i < limit; i++) {
            PlayerReport.OpeningStat o = list.get(i);
            Color bg = ((i % 2) == 1) ? COLOR_ALT_ROW : Color.WHITE;

            Phrase namePhrase = makePhrase(o.getName(), f.bodyBold);
            if (!o.getMoves().isEmpty()) {
                namePhrase.add(makePhrase("\n" + o.getMoves(), f.small));
            }
            PdfPCell nameCell = new PdfPCell(namePhrase);
            styleCell(nameCell, bg, Element.ALIGN_LEFT);
            tbl.addCell(nameCell);

            String gamesShare = (colorTotal > 0)
                    ? String.format(Locale.ROOT, "%d (%.0f%%)", o.getGames(), (o.getGames() * 100.0) / colorTotal)
                    : Integer.toString(o.getGames());
            String score = (o.getDecidedGames() > 0)
                    ? String.format(Locale.ROOT, "%.1f%%", o.getScorePct())
                    : "--";
            String wdl = o.getWins() + "/" + o.getDraws() + "/" + o.getLosses();

            tbl.addCell(makeCell(orDash(o.getEco()), f.body, bg, Element.ALIGN_CENTER));
            tbl.addCell(makeCell(gamesShare, f.body, bg, Element.ALIGN_RIGHT));
            tbl.addCell(makeCell(score, f.bodyBold, bg, Element.ALIGN_RIGHT));
            tbl.addCell(makeCell(wdl, f.body, bg, Element.ALIGN_RIGHT));
            tbl.addCell(makeCell(PlayerReport.formatPerf(o.getPerfRating(), o.getPerfBound()),
                    f.body, bg, Element.ALIGN_RIGHT));
        }
        return tbl;
    }

    private static PdfPTable buildOpponentsTable(List<PlayerReport.OpponentStat> list, FontPack f) {
        PdfPTable tbl = new PdfPTable(new float[]{2.8f, 0.9f, 0.8f, 0.8f, 0.8f, 1.0f});
        tbl.setWidthPercentage(100f);
        tbl.setHeaderRows(1);
        tbl.setSpacingAfter(8f);

        addHeaderCells(tbl, new String[]{I18n.tr("pdf.opponent"), I18n.tr("pdf.games"), I18n.tr("pdf.wins"), I18n.tr("pdf.draws"), I18n.tr("pdf.losses"), I18n.tr("pdf.score")}, f);
        for (int i = 0; i < list.size(); i++) {
            PlayerReport.OpponentStat o = list.get(i);
            Color bg = ((i % 2) == 1) ? COLOR_ALT_ROW : Color.WHITE;
            String score = (o.getDecidedGames() > 0)
                    ? String.format(Locale.ROOT, "%.1f%%", o.getScorePct())
                    : "--";
            tbl.addCell(makeCell(o.getName(), f.body, bg, Element.ALIGN_LEFT));
            tbl.addCell(makeCell(Integer.toString(o.getGames()), f.body, bg, Element.ALIGN_RIGHT));
            tbl.addCell(makeCell(Integer.toString(o.getWins()), f.body, bg, Element.ALIGN_RIGHT));
            tbl.addCell(makeCell(Integer.toString(o.getDraws()), f.body, bg, Element.ALIGN_RIGHT));
            tbl.addCell(makeCell(Integer.toString(o.getLosses()), f.body, bg, Element.ALIGN_RIGHT));
            tbl.addCell(makeCell(score, f.bodyBold, bg, Element.ALIGN_RIGHT));
        }
        return tbl;
    }

    private static void addHeading(Document doc, String text, FontPack f) throws DocumentException {
        Paragraph p = makeParagraph(text, f.section);
        p.setSpacingBefore(8f);
        p.setSpacingAfter(4f);
        p.setKeepTogether(true);
        doc.add(p);
    }

    private static void addFirstMovesLine(Document doc,
                                          String prefix,
                                          List<PlayerReport.MoveShare> shares,
                                          int total,
                                          FontPack f) throws DocumentException {
        if (shares.isEmpty() || total <= 0) {
            return;
        }
        StringBuilder sb = new StringBuilder(prefix);
        int limit = Math.min(MAX_FIRST_MOVES, shares.size());
        for (int i = 0; i < limit; i++) {
            PlayerReport.MoveShare ms = shares.get(i);
            if (i > 0) {
                sb.append(" · ");
            }
            double pct = (ms.getGames() * 100.0) / total;
            sb.append(ms.getSan()).append(String.format(Locale.ROOT, " (%.0f%%, %d)", pct, ms.getGames()));
        }
        Paragraph p = makeParagraph(sb.toString(), f.muted);
        p.setSpacingAfter(4f);
        doc.add(p);
    }

    private static void addHeaderCells(PdfPTable tbl, String[] headers, FontPack f) {
        for (int i = 0; i < headers.length; i++) {
            int align = (i == 0) ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT;
            tbl.addCell(makeCell(headers[i], f.headerCell, COLOR_HEADER_BG, align));
        }
    }

    private static PdfPCell makeCell(String text, StyledFont font, Color bg, int align) {
        PdfPCell cell = new PdfPCell(makePhrase(text, font));
        styleCell(cell, bg, align);
        return cell;
    }

    private static Phrase makePhrase(String text, StyledFont font) {
        String safe = (text == null) ? "" : text;
        Phrase phrase = font.selector.process(safe);
        phrase.setLeading(font.leading);
        return phrase;
    }

    private static Paragraph makeParagraph(String text, StyledFont font) {
        return new Paragraph(makePhrase(text, font));
    }

    private static void styleCell(PdfPCell cell, Color bg, int align) {
        cell.setBackgroundColor(bg);
        cell.setHorizontalAlignment(align);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setPaddingTop(4.5f);
        cell.setPaddingBottom(4.5f);
        cell.setPaddingLeft(5.5f);
        cell.setPaddingRight(5.5f);
        cell.setBorder(Rectangle.BOTTOM);
        cell.setBorderColorBottom(COLOR_BORDER);
        cell.setBorderWidthBottom(0.5f);
    }

    // Cache FontPack (and its FontSelectors) once to avoid re-probing OS fonts per export.
    private static FontPack getFonts() throws IOException {
        FontPack existing = cachedFonts;
        if (existing != null) {
            return existing;
        }
        synchronized (FONT_LOCK) {
            if (cachedFonts == null) {
                cachedFonts = loadFonts();
            }
            return cachedFonts;
        }
    }

    private static FontPack loadFonts() throws IOException {
        List<BaseFont> regularFallbacks = probeFallbackFonts(FontWeight.REGULAR);
        List<BaseFont> boldFallbacks = probeFallbackFonts(FontWeight.BOLD);

        try {
            BaseFont regular = loadEmbeddedTtf("LiberationSans-Regular.ttf", FONT_REGULAR_RES);
            BaseFont bold = loadEmbeddedTtf("LiberationSans-Bold.ttf", FONT_BOLD_RES);
            return new FontPack(regular, bold, regularFallbacks, boldFallbacks);
        } catch (Exception ex) {
            try {
                BaseFont regFallback = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, false);
                BaseFont boldFallback = BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.WINANSI, false);
                return new FontPack(regFallback, boldFallback, regularFallbacks, boldFallbacks);
            } catch (DocumentException docEx) {
                throw new IOException("Failed to initialize PDF fonts", docEx);
            }
        }
    }

    // Probe installed OS fonts for CJK, Korean, Arabic, and Indic fallback without bloating the JAR.
    private static List<BaseFont> probeFallbackFonts(FontWeight weight) {
        String os = System.getProperty(OS_NAME_PROP, "").toLowerCase(Locale.ROOT);
        if (os.contains(OS_WIN)) {
            Path winFontsDir = resolveWinFontDir();
            String[][] families = (weight == FontWeight.BOLD) ? WIN_BOLD_FAMILIES : WIN_REGULAR_FAMILIES;
            return probeFontFamilies(winFontsDir, families);
        }
        if (os.contains(OS_MAC)) {
            String[][] families = (weight == FontWeight.BOLD) ? MAC_BOLD_FAMILIES : MAC_REGULAR_FAMILIES;
            return probeFontFamilies(null, families);
        }
        String[][] families = (weight == FontWeight.BOLD) ? LINUX_BOLD_FAMILIES : LINUX_REGULAR_FAMILIES;
        return probeFontFamilies(null, families);
    }

    private static List<BaseFont> probeFontFamilies(Path baseDir, String[][] families) {
        List<BaseFont> loaded = new ArrayList<>();
        for (String[] candidates : families) {
            for (String candidate : candidates) {
                Path fontPath = (baseDir != null) ? baseDir.resolve(candidate) : Paths.get(candidate);
                BaseFont bf = loadSystemFont(fontPath);
                if (bf != null) {
                    loaded.add(bf);
                    break;
                }
            }
        }
        return Collections.unmodifiableList(loaded);
    }

    private static Path resolveWinFontDir() {
        String winDir = System.getenv(ENV_WINDIR);
        if (winDir == null || winDir.isBlank()) {
            winDir = DEFAULT_WINDIR;
        }
        return Paths.get(winDir, WIN_FONTS_SUBDIR);
    }

    private static BaseFont loadSystemFont(Path fontPath) {
        if (fontPath == null || !Files.isRegularFile(fontPath) || !Files.isReadable(fontPath)) {
            return null;
        }
        String spec = fontPath.toAbsolutePath().toString();
        if (spec.toLowerCase(Locale.ROOT).endsWith(TTC_EXTENSION)) {
            spec = spec + TTC_INDEX_SUFFIX;
        }
        try {
            return BaseFont.createFont(spec, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static BaseFont loadEmbeddedTtf(String fontName, String resourcePath)
            throws IOException, DocumentException {
        try (InputStream in = ReportPdfExporter.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IOException("Font resource not found: " + resourcePath);
            }
            byte[] ttfBytes = in.readAllBytes();
            return BaseFont.createFont(fontName, BaseFont.IDENTITY_H, BaseFont.EMBEDDED,
                    true, ttfBytes, null);
        }
    }

    private static String buildIdentityLine(PlayerReport r) {
        String status;
        if (r.getActivityStatus() == PlayerReport.ActivityStatus.ACTIVE) {
            status = I18n.tr("pdf.activeLastGame") + r.getLastGameYear() + ")";
        } else if (r.getActivityStatus() == PlayerReport.ActivityStatus.INACTIVE) {
            status = I18n.tr("pdf.inactiveLastGame") + r.getLastGameYear() + ")";
        } else {
            status = I18n.tr("pdf.activityUnknown");
        }
        return I18n.tr("pdf.status") + status
                + "   |   " + I18n.tr("pdf.country") + orDash(r.getCountry())
                + "   |   FIDE ID: " + orDash(r.getFideId());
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

    private static void moveAtomically(Path tmp, Path target) throws IOException {
        try {
            Files.move(tmp, target,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static final class FooterHelper extends PdfPageEventHelper {

        private final String playerName;
        private final StyledFont footerFont;

        FooterHelper(String playerName, StyledFont footerFont) {
            this.playerName = playerName;
            this.footerFont = footerFont;
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            PdfContentByte cb = writer.getDirectContent();
            float left = document.left();
            float right = document.right();
            float yLine = document.bottom() - 10f;
            float yText = document.bottom() - 22f;

            cb.saveState();
            cb.setColorStroke(COLOR_BORDER);
            cb.setLineWidth(0.5f);
            cb.moveTo(left, yLine);
            cb.lineTo(right, yLine);
            cb.stroke();
            cb.restoreState();

            ColumnText.showTextAligned(cb, Element.ALIGN_LEFT,
                    makePhrase("JFXChess " + I18n.tr("pdf.playerReport") + " · " + playerName, footerFont),
                    left, yText, 0f);
            ColumnText.showTextAligned(cb, Element.ALIGN_RIGHT,
                    makePhrase(I18n.tr("pdf.page") + writer.getPageNumber(), footerFont),
                    right, yText, 0f);
        }
    }
}
