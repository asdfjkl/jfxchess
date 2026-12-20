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
import org.openpdf.text.Chunk;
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
import java.nio.file.StandardCopyOption;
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
    private static final int MAX_EXPORT_OPENINGS = 12;
    private static final int MAX_FIRST_MOVES = 5;

    private static final Color COLOR_ACCENT = new Color(31, 78, 121);
    private static final Color COLOR_TEXT = new Color(36, 41, 47);
    private static final Color COLOR_MUTED = new Color(95, 105, 115);
    private static final Color COLOR_HEADER_BG = new Color(232, 238, 245);
    private static final Color COLOR_ALT_ROW = new Color(247, 249, 252);
    private static final Color COLOR_BORDER = new Color(208, 215, 222);

    private static final class FontPack {
        final Font title;
        final Font section;
        final Font body;
        final Font bodyBold;
        final Font small;
        final Font muted;
        final Font headerCell;

        FontPack(BaseFont regular, BaseFont bold) {
            this.title = new Font(bold, 17f, Font.NORMAL, COLOR_ACCENT);
            this.section = new Font(bold, 11.5f, Font.NORMAL, COLOR_ACCENT);
            this.body = new Font(regular, 9.5f, Font.NORMAL, COLOR_TEXT);
            this.bodyBold = new Font(bold, 9.5f, Font.NORMAL, COLOR_TEXT);
            this.small = new Font(regular, 8.2f, Font.NORMAL, COLOR_MUTED);
            this.muted = new Font(regular, 8.8f, Font.NORMAL, COLOR_MUTED);
            this.headerCell = new Font(bold, 8.8f, Font.NORMAL, COLOR_ACCENT);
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

        FontPack fonts = loadFonts();
        Path tmp = Files.createTempFile(parent, ".jfxchess-pdf-", ".tmp");
        boolean moved = false;

        try {
            Document doc = new Document(PageSize.A4, PAGE_MARGIN, PAGE_MARGIN,
                    PAGE_MARGIN, PAGE_BOTTOM_MARGIN);
            try (BufferedOutputStream out = new BufferedOutputStream(Files.newOutputStream(tmp))) {
                PdfWriter writer = PdfWriter.getInstance(doc, out);
                writer.setPageEvent(new FooterHelper(report.getPlayerName(), fonts.small));
                doc.addTitle(report.getPlayerName() + " - Player Report");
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
        Paragraph title = new Paragraph(fullTitle + " — Player Report", f.title);
        title.setSpacingAfter(4f);
        doc.add(title);

        Paragraph sub = new Paragraph(buildIdentityLine(r), f.muted);
        sub.setSpacingAfter(2f);
        doc.add(sub);

        if (r.getAliases().size() > 1) {
            Paragraph aliases = new Paragraph(
                    "Merged aliases: " + String.join(" · ", r.getAliases()), f.small);
            aliases.setSpacingAfter(2f);
            doc.add(aliases);
        }

        Paragraph prov = new Paragraph(
                "Source: " + orDash(r.getSourceDbName()) + "   |   Generated: " + orDash(r.getGeneratedAt()),
                f.small);
        prov.setSpacingAfter(10f);
        doc.add(prov);

        // Overview KPIs
        addHeading(doc, "Overview & Playing Style", f);
        doc.add(buildSummaryTable(r, f));

        // Recent Form
        if (!r.getRecentGames().isEmpty()) {
            addHeading(doc, "Recent Form (Last " + r.getRecentGames().size() + " Games)", f);
            doc.add(buildRecentParagraph(r, f));
        }

        // Elo Progression Chart
        if (!r.getEloHistory().isEmpty()) {
            addHeading(doc, "Elo Progression", f);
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
        addHeading(doc, "Performance by Color", f);
        doc.add(buildColorTable(r, f));

        // Rating Categories
        if (!r.getRatingBuckets().isEmpty()) {
            addHeading(doc, "Performance Against Rating Categories", f);
            doc.add(buildRatingTable(r, f));
        }

        // Opening Repertoire as White
        addHeading(doc, "Opening Repertoire as White", f);
        addFirstMovesLine(doc, "First moves: ", r.getWhiteFirstMoves(), r.getWhiteStats().getGames(), f);
        doc.add(buildOpeningsTable(
                r.getOpenings(PlayerSide.WHITE, PlayerReport.OpeningGrouping.FAMILY),
                r.getWhiteStats().getGames(), f));

        // Opening Repertoire as Black
        addHeading(doc, "Opening Repertoire as Black", f);
        addFirstMovesLine(doc, "Replies vs 1. e4: ", r.getBlackVsE4(), sumShares(r.getBlackVsE4()), f);
        addFirstMovesLine(doc, "Replies vs 1. d4: ", r.getBlackVsD4(), sumShares(r.getBlackVsD4()), f);
        doc.add(buildOpeningsTable(
                r.getOpenings(PlayerSide.BLACK, PlayerReport.OpeningGrouping.FAMILY),
                r.getBlackStats().getGames(), f));

        // Frequent Opponents
        if (!r.getTopOpponents().isEmpty()) {
            addHeading(doc, "Most Frequent Opponents", f);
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
                ? (r.getTotalGames() + " (" + r.getUnfinishedGames() + " unfinished)")
                : Integer.toString(r.getTotalGames());
        String avgOpp = (r.getAvgOppElo() > 0)
                ? (r.getAvgOppElo() + " (" + r.getRatedOppGames() + " rated)")
                : "--";
        String span = r.getFirstGameDate().isEmpty()
                ? "--"
                : (r.getFirstGameDate() + " – " + r.getLastGameDate());
        String style = (r.getStyleStats().getGamesWithMoves() > 0)
                ? String.format(Locale.ROOT, "%.1f moves avg · %.1f%% draws",
                r.getStyleStats().getAvgMoves(), r.getStyleStats().getDrawPct())
                : String.format(Locale.ROOT, "%.1f%% draws", r.getStyleStats().getDrawPct());

        addKvRow(tbl, "Total Games", gamesText, "Score", scoreText, f, false);
        addKvRow(tbl, "Latest Elo", formatEloYear(r.getLatestElo(), r.getLatestEloYear()),
                "Peak Elo", formatEloYear(r.getPeakElo(), r.getPeakEloYear()), f, true);
        addKvRow(tbl, "Avg Opp Elo", avgOpp,
                "Performance (Rp)", PlayerReport.formatPerf(r.getPerfRating(), r.getPerfBound()), f, false);
        addKvRow(tbl, "Date Span", span, "Playing Style", style, f, true);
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
        Paragraph p = new Paragraph(String.format(Locale.ROOT,
                "%s   |   %.1f%% (%dW · %dD · %dL)", strip, pct, w, d, l), f.body);
        p.setSpacingAfter(8f);
        return p;
    }

    private static PdfPTable buildColorTable(PlayerReport r, FontPack f) {
        PdfPTable tbl = new PdfPTable(new float[]{1.2f, 0.9f, 0.8f, 0.8f, 0.8f, 1.0f, 1.1f, 1.1f});
        tbl.setWidthPercentage(100f);
        tbl.setHeaderRows(1);
        tbl.setSpacingAfter(8f);

        addHeaderCells(tbl, new String[]{"Color", "Games", "W", "D", "L", "Score", "Avg Opp", "Perf"}, f);
        addColorRow(tbl, "White", r.getWhiteStats(), f, false);
        addColorRow(tbl, "Black", r.getBlackStats(), f, true);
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

        addHeaderCells(tbl, new String[]{"Opponent Elo", "Games", "Wins", "Draws", "Losses", "Score"}, f);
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

    private static PdfPTable buildOpeningsTable(List<PlayerReport.OpeningStat> list,
                                                int colorTotal,
                                                FontPack f) {
        PdfPTable tbl = new PdfPTable(new float[]{3.6f, 0.65f, 1.0f, 0.85f, 1.1f, 0.8f});
        tbl.setWidthPercentage(100f);
        tbl.setHeaderRows(1);
        tbl.setSpacingAfter(8f);

        addHeaderCells(tbl, new String[]{"Opening & Canonical Moves", "ECO", "Games", "Score", "W/D/L", "Perf"}, f);
        int limit = Math.min(MAX_EXPORT_OPENINGS, list.size());
        for (int i = 0; i < limit; i++) {
            PlayerReport.OpeningStat o = list.get(i);
            Color bg = ((i % 2) == 1) ? COLOR_ALT_ROW : Color.WHITE;

            Phrase namePhrase = new Phrase();
            namePhrase.add(new Chunk(o.getName(), f.bodyBold));
            if (!o.getMoves().isEmpty()) {
                namePhrase.add(new Chunk("\n" + o.getMoves(), f.small));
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

        addHeaderCells(tbl, new String[]{"Opponent", "Games", "Wins", "Draws", "Losses", "Score"}, f);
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
        Paragraph p = new Paragraph(text, f.section);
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
        Paragraph p = new Paragraph(sb.toString(), f.muted);
        p.setSpacingAfter(4f);
        doc.add(p);
    }

    private static void addHeaderCells(PdfPTable tbl, String[] headers, FontPack f) {
        for (int i = 0; i < headers.length; i++) {
            int align = (i == 0) ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT;
            tbl.addCell(makeCell(headers[i], f.headerCell, COLOR_HEADER_BG, align));
        }
    }

    private static PdfPCell makeCell(String text, Font font, Color bg, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        styleCell(cell, bg, align);
        return cell;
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

    private static FontPack loadFonts() throws IOException {
        try {
            BaseFont regular = loadEmbeddedTtf("LiberationSans-Regular.ttf", FONT_REGULAR_RES);
            BaseFont bold = loadEmbeddedTtf("LiberationSans-Bold.ttf", FONT_BOLD_RES);
            return new FontPack(regular, bold);
        } catch (Exception ex) {
            try {
                BaseFont regFallback = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, false);
                BaseFont boldFallback = BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.WINANSI, false);
                return new FontPack(regFallback, boldFallback);
            } catch (DocumentException docEx) {
                throw new IOException("Failed to initialize PDF fonts", docEx);
            }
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
            status = "Active (last game " + r.getLastGameYear() + ")";
        } else if (r.getActivityStatus() == PlayerReport.ActivityStatus.INACTIVE) {
            status = "Inactive (last game " + r.getLastGameYear() + ")";
        } else {
            status = "Activity: Unknown";
        }
        return "Status: " + status
                + "   |   Country: " + orDash(r.getCountry())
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
        private final Font footerFont;

        FooterHelper(String playerName, Font footerFont) {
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
                    new Phrase("JFXChess Player Report · " + playerName, footerFont),
                    left, yText, 0f);
            ColumnText.showTextAligned(cb, Element.ALIGN_RIGHT,
                    new Phrase("Page " + writer.getPageNumber(), footerFont),
                    right, yText, 0f);
        }
    }
}
