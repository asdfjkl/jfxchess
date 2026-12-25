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
import java.util.Locale;

import org.asdfjkl.jfxchess.lib.PlayerReport;

import javax.imageio.ImageIO;
import javax.swing.UIManager;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

// Pure Java2D painter for Elo progression charts (Swing UI themes and 300-DPI export PNGs).
public final class EloChartPainter {

    public enum Theme {
        UI_AUTO,
        PRINT_LIGHT
    }

    public static final int EXPORT_WIDTH = 1280;
    public static final int EXPORT_HEIGHT = 480;

    private static final int PAD_LEFT = 56;
    private static final int PAD_RIGHT = 24;
    private static final int PAD_TOP = 30;
    private static final int PAD_BOTTOM = 36;
    private static final int ELO_STEP_SMALL = 50;
    private static final int ELO_STEP_LARGE = 100;
    private static final int MAX_X_LABELS = 9;
    private static final int HIT_RADIUS_PX = 18;
    private static final float LINE_WIDTH = 2.2f;
    private static final float POINT_RADIUS = 3.5f;
    private static final float HIGHLIGHT_RADIUS = 5.0f;

    private static final Color PRINT_BG = Color.WHITE;
    private static final Color PRINT_TEXT = new Color(36, 41, 47);
    private static final Color PRINT_MUTED = new Color(101, 109, 118);
    private static final Color PRINT_GRID = new Color(224, 228, 234);
    private static final Color PRINT_AXIS = new Color(160, 168, 178);
    private static final Color ACCENT_BLUE = new Color(37, 99, 235);
    private static final Color ACCENT_BAND = new Color(37, 99, 235, 36);
    private static final Color PEAK_GOLD = new Color(217, 119, 6);

    private EloChartPainter() {
    }

    public static byte[] renderPngBytes(PlayerReport report, int width, int height) throws IOException {
        BufferedImage img = renderImage(report, width, height);
        ByteArrayOutputStream baos = new ByteArrayOutputStream(32768);
        ImageIO.write(img, "png", baos);
        return baos.toByteArray();
    }

    public static BufferedImage renderImage(PlayerReport report, int width, int height) {
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = img.createGraphics();
        try {
            // Render at 2x logical scale for sharp print/export typography.
            double scale = Math.max(1.0, width / 640.0);
            g2.scale(scale, scale);
            int logicalW = (int) Math.round(width / scale);
            int logicalH = (int) Math.round(height / scale);
            paint(g2, report, logicalW, logicalH, Theme.PRINT_LIGHT, -1);
        } finally {
            g2.dispose();
        }
        return img;
    }

    public static void paint(Graphics2D g2,
                             PlayerReport report,
                             int width,
                             int height,
                             Theme theme,
                             int hoveredIndex) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        Palette pal = resolvePalette(theme);
        g2.setColor(pal.bg);
        g2.fillRect(0, 0, width, height);

        List<PlayerReport.EloPoint> points = (report != null) ? report.getEloHistory() : List.of();
        if (points.isEmpty()) {
            drawEmptyMessage(g2, pal, width, height);
            return;
        }

        int plotX = PAD_LEFT;
        int plotY = PAD_TOP;
        int plotW = Math.max(40, width - PAD_LEFT - PAD_RIGHT);
        int plotH = Math.max(40, height - PAD_TOP - PAD_BOTTOM);

        YRange yRange = computeYRange(points);
        drawHeaderSummary(g2, pal, report, plotX, plotW);
        drawGridAndAxes(g2, pal, yRange, plotX, plotY, plotW, plotH);
        drawXLabels(g2, pal, points, plotX, plotY, plotW, plotH);

        double[] xs = new double[points.size()];
        double[] ys = new double[points.size()];
        double[] yMin = new double[points.size()];
        double[] yMax = new double[points.size()];

        for (int i = 0; i < points.size(); i++) {
            PlayerReport.EloPoint p = points.get(i);
            xs[i] = xForIndex(i, points.size(), plotX, plotW);
            ys[i] = yForElo(p.getEndElo(), yRange, plotY, plotH);
            yMin[i] = yForElo(p.getMinElo(), yRange, plotY, plotH);
            yMax[i] = yForElo(p.getMaxElo(), yRange, plotY, plotH);
        }

        if (points.size() == 1) {
            drawSinglePoint(g2, pal, points.get(0), xs[0], ys[0], plotX, plotW);
            return;
        }

        drawRangeBand(g2, pal, xs, yMin, yMax);
        drawSeriesLine(g2, pal, xs, ys);
        drawPointsAndCallouts(g2, pal, points, xs, ys, plotX, plotW, hoveredIndex);
    }

    // Locate nearest data point index to mouse pointer for interactive Swing tooltips.
    public static int hitTestIndex(PlayerReport report,
                                   int width,
                                   int height,
                                   int mouseX,
                                   int mouseY) {
        if (report == null || report.getEloHistory().isEmpty()) {
            return -1;
        }
        List<PlayerReport.EloPoint> points = report.getEloHistory();
        int plotX = PAD_LEFT;
        int plotY = PAD_TOP;
        int plotW = Math.max(40, width - PAD_LEFT - PAD_RIGHT);
        int plotH = Math.max(40, height - PAD_TOP - PAD_BOTTOM);
        if (mouseX < plotX - HIT_RADIUS_PX || mouseX > plotX + plotW + HIT_RADIUS_PX
                || mouseY < plotY - HIT_RADIUS_PX || mouseY > plotY + plotH + HIT_RADIUS_PX) {
            return -1;
        }

        int bestIdx = -1;
        double bestDist = Double.MAX_VALUE;
        for (int i = 0; i < points.size(); i++) {
            double x = xForIndex(i, points.size(), plotX, plotW);
            double dist = Math.abs(mouseX - x);
            if (dist < bestDist) {
                bestDist = dist;
                bestIdx = i;
            }
        }
        return (bestDist <= Math.max(HIT_RADIUS_PX, plotW / Math.max(2.0, points.size()))) ? bestIdx : -1;
    }

    private static final class Palette {
        Color bg;
        Color text;
        Color muted;
        Color grid;
        Color axis;
        Color line;
        Color band;
        Color peak;
    }

    private static Palette resolvePalette(Theme theme) {
        Palette p = new Palette();
        if (theme == Theme.PRINT_LIGHT) {
            p.bg = PRINT_BG;
            p.text = PRINT_TEXT;
            p.muted = PRINT_MUTED;
            p.grid = PRINT_GRID;
            p.axis = PRINT_AXIS;
            p.line = ACCENT_BLUE;
            p.band = ACCENT_BAND;
            p.peak = PEAK_GOLD;
            return p;
        }

        Color bg = UIManager.getColor("Panel.background");
        Color fg = UIManager.getColor("Label.foreground");
        Color muted = UIManager.getColor("Label.disabledForeground");
        Color border = UIManager.getColor("Component.borderColor");
        Color accent = UIManager.getColor("Component.focusColor");

        p.bg = (bg != null) ? bg : PRINT_BG;
        p.text = (fg != null) ? fg : PRINT_TEXT;
        p.muted = (muted != null) ? muted : PRINT_MUTED;
        p.axis = (border != null) ? border : PRINT_AXIS;
        p.grid = new Color(p.axis.getRed(), p.axis.getGreen(), p.axis.getBlue(), 90);
        p.line = (accent != null) ? accent : ACCENT_BLUE;
        p.band = new Color(p.line.getRed(), p.line.getGreen(), p.line.getBlue(), 38);
        p.peak = PEAK_GOLD;
        return p;
    }

    private static final class YRange {
        int min;
        int max;
        int step;
    }

    private static YRange computeYRange(List<PlayerReport.EloPoint> points) {
        int lo = Integer.MAX_VALUE;
        int hi = 0;
        for (PlayerReport.EloPoint p : points) {
            lo = Math.min(lo, p.getMinElo());
            hi = Math.max(hi, p.getMaxElo());
        }
        int span = Math.max(80, hi - lo);
        int step = (span > 500) ? ELO_STEP_LARGE : ELO_STEP_SMALL;
        YRange yr = new YRange();
        yr.step = step;
        yr.min = Math.max(0, ((lo - step / 2) / step) * step);
        yr.max = ((hi + step) / step) * step;
        if (yr.max <= yr.min) {
            yr.max = yr.min + step * 2;
        }
        return yr;
    }

    private static void drawEmptyMessage(Graphics2D g2, Palette pal, int width, int height) {
        g2.setColor(pal.muted);
        g2.setFont(new Font(Font.SANS_SERIF, Font.ITALIC, 12));
        String msg = I18n.tr("report.chart.noHistory");
        FontMetrics fm = g2.getFontMetrics();
        int x = (width - fm.stringWidth(msg)) / 2;
        int y = (height + fm.getAscent()) / 2;
        g2.drawString(msg, x, y);
    }

    private static void drawHeaderSummary(Graphics2D g2,
                                          Palette pal,
                                          PlayerReport report,
                                          int plotX,
                                          int plotW) {
        StringBuilder sb = new StringBuilder();
        if (report.getFirstElo() > 0) {
            sb.append(String.format(Locale.ROOT, I18n.tr("report.ui.first"), report.getFirstElo()));
            if (report.getFirstEloYear() > 0) {
                sb.append(" (").append(report.getFirstEloYear()).append(')');
            }
        }
        if (report.getPeakElo() > 0) {
            if (sb.length() > 0) {
                sb.append("   |   ");
            }
            sb.append(String.format(Locale.ROOT, I18n.tr("report.chart.peak"), report.getPeakElo()));
            if (report.getPeakEloYear() > 0) {
                sb.append(" (").append(report.getPeakEloYear()).append(')');
            }
        }
        if (report.getLatestElo() > 0) {
            if (sb.length() > 0) {
                sb.append("   |   ");
            }
            sb.append(String.format(Locale.ROOT, I18n.tr("report.chart.latest"), report.getLatestElo()));
            if (report.getLatestEloYear() > 0) {
                sb.append(" (").append(report.getLatestEloYear()).append(')');
            }
        }
        if (sb.length() == 0) {
            return;
        }

        g2.setColor(pal.muted);
        g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
        FontMetrics fm = g2.getFontMetrics();
        String text = sb.toString();
        int x = Math.max(plotX, plotX + plotW - fm.stringWidth(text));
        g2.drawString(text, x, 17);
    }

    private static void drawGridAndAxes(Graphics2D g2,
                                        Palette pal,
                                        YRange yr,
                                        int plotX,
                                        int plotY,
                                        int plotW,
                                        int plotH) {
        g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 10));
        FontMetrics fm = g2.getFontMetrics();
        g2.setStroke(new BasicStroke(1.0f));

        int ticks = Math.max(2, (yr.max - yr.min) / yr.step);
        int tickStep = yr.step;
        while (ticks > 7) {
            tickStep *= 2;
            ticks = (yr.max - yr.min) / tickStep;
        }

        for (int v = yr.min; v <= yr.max; v += tickStep) {
            int y = (int) Math.round(yForElo(v, yr, plotY, plotH));
            g2.setColor(pal.grid);
            g2.drawLine(plotX, y, plotX + plotW, y);

            String label = Integer.toString(v);
            g2.setColor(pal.muted);
            g2.drawString(label, plotX - fm.stringWidth(label) - 8, y + (fm.getAscent() / 2) - 1);
        }

        g2.setColor(pal.axis);
        g2.drawLine(plotX, plotY, plotX, plotY + plotH);
        g2.drawLine(plotX, plotY + plotH, plotX + plotW, plotY + plotH);
    }

    private static void drawXLabels(Graphics2D g2,
                                    Palette pal,
                                    List<PlayerReport.EloPoint> points,
                                    int plotX,
                                    int plotY,
                                    int plotW,
                                    int plotH) {
        g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 10));
        g2.setColor(pal.muted);
        FontMetrics fm = g2.getFontMetrics();

        int count = points.size();
        int step = Math.max(1, (int) Math.ceil((double) count / MAX_X_LABELS));
        int labelY = plotY + plotH + fm.getAscent() + 7;

        for (int i = 0; i < count; i += step) {
            drawOneXLabel(g2, fm, points.get(i).getPeriod(),
                    xForIndex(i, count, plotX, plotW), labelY, plotX, plotW);
        }
        if ((count - 1) % step != 0) {
            int lastX = (int) Math.round(xForIndex(count - 1, count, plotX, plotW));
            int prevShownIdx = ((count - 1) / step) * step;
            int prevX = (int) Math.round(xForIndex(prevShownIdx, count, plotX, plotW));
            if (Math.abs(lastX - prevX) >= 42) {
                drawOneXLabel(g2, fm, points.get(count - 1).getPeriod(),
                        lastX, labelY, plotX, plotW);
            }
        }
    }

    private static void drawOneXLabel(Graphics2D g2,
                                      FontMetrics fm,
                                      String label,
                                      double cx,
                                      int y,
                                      int plotX,
                                      int plotW) {
        int tw = fm.stringWidth(label);
        int x = (int) Math.round(cx - (tw / 2.0));
        x = Math.max(plotX, Math.min(plotX + plotW - tw, x));
        g2.drawString(label, x, y);
    }

    private static void drawSinglePoint(Graphics2D g2,
                                        Palette pal,
                                        PlayerReport.EloPoint p,
                                        double cx,
                                        double cy,
                                        int plotX,
                                        int plotW) {
        g2.setColor(pal.line);
        g2.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                10.0f, new float[]{4.0f, 4.0f}, 0.0f));
        g2.drawLine(plotX, (int) Math.round(cy), plotX + plotW, (int) Math.round(cy));

        g2.setStroke(new BasicStroke(1.0f));
        g2.fill(new Ellipse2D.Double(cx - HIGHLIGHT_RADIUS, cy - HIGHLIGHT_RADIUS,
                HIGHLIGHT_RADIUS * 2, HIGHLIGHT_RADIUS * 2));

        g2.setColor(pal.text);
        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 11));
        String lbl = p.getEndElo() + " (" + p.getPeriod() + ")";
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(lbl, (int) Math.round(cx - fm.stringWidth(lbl) / 2.0), (int) Math.round(cy) - 10);
    }

    private static void drawRangeBand(Graphics2D g2,
                                      Palette pal,
                                      double[] xs,
                                      double[] yMin,
                                      double[] yMax) {
        Polygon poly = new Polygon();
        for (int i = 0; i < xs.length; i++) {
            poly.addPoint((int) Math.round(xs[i]), (int) Math.round(yMax[i]));
        }
        for (int i = xs.length - 1; i >= 0; i--) {
            poly.addPoint((int) Math.round(xs[i]), (int) Math.round(yMin[i]));
        }
        g2.setColor(pal.band);
        g2.fillPolygon(poly);
    }

    private static void drawSeriesLine(Graphics2D g2, Palette pal, double[] xs, double[] ys) {
        Path2D path = new Path2D.Double();
        path.moveTo(xs[0], ys[0]);
        for (int i = 1; i < xs.length; i++) {
            path.lineTo(xs[i], ys[i]);
        }
        g2.setColor(pal.line);
        g2.setStroke(new BasicStroke(LINE_WIDTH, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.draw(path);
    }

    private static void drawPointsAndCallouts(Graphics2D g2,
                                              Palette pal,
                                              List<PlayerReport.EloPoint> points,
                                              double[] xs,
                                              double[] ys,
                                              int plotX,
                                              int plotW,
                                              int hoveredIndex) {
        int peakIdx = 0;
        for (int i = 1; i < points.size(); i++) {
            if (points.get(i).getEndElo() >= points.get(peakIdx).getEndElo()) {
                peakIdx = i;
            }
        }
        int lastIdx = points.size() - 1;

        for (int i = 0; i < points.size(); i++) {
            boolean isHovered = (i == hoveredIndex);
            boolean isPeak = (i == peakIdx);
            boolean isLast = (i == lastIdx);
            if (!isHovered && !isPeak && !isLast && points.size() > 28) {
                continue;
            }

            float rad = (isHovered || isPeak || isLast) ? HIGHLIGHT_RADIUS : POINT_RADIUS;
            g2.setColor(isPeak ? pal.peak : pal.line);
            g2.fill(new Ellipse2D.Double(xs[i] - rad, ys[i] - rad, rad * 2, rad * 2));
            g2.setColor(pal.bg);
            g2.setStroke(new BasicStroke(1.3f));
            g2.draw(new Ellipse2D.Double(xs[i] - rad, ys[i] - rad, rad * 2, rad * 2));
        }

        // Peak marker label above the peak point.
        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 10));
        FontMetrics fm = g2.getFontMetrics();
        String peakLbl = Integer.toString(points.get(peakIdx).getEndElo());
        int px = (int) Math.round(xs[peakIdx] - fm.stringWidth(peakLbl) / 2.0);
        px = Math.max(plotX, Math.min(plotX + plotW - fm.stringWidth(peakLbl), px));
        g2.setColor(pal.peak);
        g2.drawString(peakLbl, px, Math.max(PAD_TOP + 10, (int) Math.round(ys[peakIdx]) - 9));
    }

    private static double xForIndex(int idx, int count, int plotX, int plotW) {
        if (count <= 1) {
            return plotX + (plotW / 2.0);
        }
        return plotX + ((double) idx * plotW) / (count - 1);
    }

    private static double yForElo(int elo, YRange yr, int plotY, int plotH) {
        double frac = (double) (elo - yr.min) / Math.max(1, yr.max - yr.min);
        return plotY + plotH - (frac * plotH);
    }
}
