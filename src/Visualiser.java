import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import javax.imageio.ImageIO;
import javax.swing.JCheckBox;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/**
 * Draws a frequency plan:
 *   - every cell at its Easting/Northing position (north is up, equal scale);
 *   - each cell filled with the colour of its allocated frequency;
 *   - every interference constraint (two cells within the radius) as a line:
 *       grey = constraint met (different frequencies),
 *       red  = conflict (same frequency); cells in a conflict get a red ring;
 *   - a legend, a scale bar, and on hover the cell's details and its radius circle.
 */
public final class Visualiser {

    private static final int LEGEND_W = 240;
    private static final int MARGIN = 30;
    private static final int HEADER_H = 62;
    private static final Color CONFLICT = new Color(215, 25, 28);
    private static final Color[] PALETTE = {
        new Color(0x4E79A7), new Color(0xF28E2B), new Color(0x59A14F),
        new Color(0xB07AA1), new Color(0x76B7B2), new Color(0xEDC948),
        new Color(0x9C755F), new Color(0xFF9DA7), new Color(0xBAB0AC)
    };

    private final ConflictGraph g;
    private final int[] colour;
    private final int[] freqs;
    private final double radius;
    private final String title;
    private final int n;
    private final double minE, maxE, minN, maxN;
    private final int[] freqCount;
    private final boolean[] inConflict;
    private final int conflicts;

    public Visualiser(ConflictGraph g, int[] colour, int[] freqs, double radius, String title) {
        this.g = g;
        this.colour = colour;
        this.freqs = freqs;
        this.radius = radius;
        this.title = title;
        this.n = g.size();

        double loE = Double.MAX_VALUE, hiE = -Double.MAX_VALUE, loN = Double.MAX_VALUE, hiN = -Double.MAX_VALUE;
        freqCount = new int[freqs.length];
        inConflict = new boolean[n];
        for (int i = 0; i < n; i++) {
            Cell c = g.cell(i);
            loE = Math.min(loE, c.easting);
            hiE = Math.max(hiE, c.easting);
            loN = Math.min(loN, c.northing);
            hiN = Math.max(hiN, c.northing);
            freqCount[colour[i]]++;
            for (int j : g.neighbours(i)) if (colour[j] == colour[i]) inConflict[i] = true;
        }
        minE = loE; maxE = hiE; minN = loN; maxN = hiN;
        conflicts = g.countConflicts(colour);
    }

    // ---------------------------------------------------------------- public API

    /** Opens an interactive window and automatically saves a uniquely named PNG. */
    public void show() {
        try {
            File saved = savePng();
            System.out.println("PNG saved: " + saved.getAbsolutePath());
        } catch (IOException e) {
            System.err.println("Could not save PNG: " + e.getMessage());
            e.printStackTrace();
        }

        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame(title);
            JCheckBox edges = new JCheckBox("Show constraint lines", true);
            JCheckBox labels = new JCheckBox("Show cell IDs", n <= 120);
            Plot plot = new Plot(edges, labels);
            edges.addActionListener(e -> plot.repaint());
            labels.addActionListener(e -> plot.repaint());

            JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
            top.add(edges);
            top.add(labels);
            frame.add(top, BorderLayout.NORTH);
            frame.add(plot, BorderLayout.CENTER);
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });
    }

    /**
     * Saves a PNG in the ./png directory, using a unique timestamped filename.
     * Example: png/frequency_plan_20261123_185301_123.png
     */
    public File savePng() throws IOException {
        Path folder = Path.of("../out");
        Files.createDirectories(folder);

        String timestamp = LocalDateTime.now().format(
            DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS")
        );
        String baseName = "frequency_plan_" + timestamp;
        Path output = folder.resolve(baseName + ".png");

        int counter = 1;
        while (Files.exists(output)) {
            output = folder.resolve(baseName + "_" + counter + ".png");
            counter++;
        }

        savePng(output.toFile());
        return output.toFile();
    }

    /** Saves the picture to the specified PNG file. */
    public void savePng(File file) throws IOException {
        int w = 1500, h = 1000;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2 = img.createGraphics();
        try {
            draw(g2, w, h, -1, true, n <= 150);
        } finally {
            g2.dispose();
        }

        File parent = file.getAbsoluteFile().getParentFile();
        if (parent != null) {
            Files.createDirectories(parent.toPath());
        }
        if (!ImageIO.write(img, "png", file)) {
            throw new IOException("No PNG writer is available.");
        }
    }

    // -------------------------------------------------------------------- layout

    private static final class Layout {
        double[] sx, sy;
        double scale;
        int plotX, plotY, plotW, plotH;
    }

    private Layout computeLayout(int w, int h) {
        Layout L = new Layout();
        L.plotX = MARGIN;
        L.plotY = HEADER_H;
        L.plotW = w - LEGEND_W - 2 * MARGIN;
        L.plotH = h - HEADER_H - MARGIN;
        double rangeE = Math.max(maxE - minE, 1), rangeN = Math.max(maxN - minN, 1);
        L.scale = Math.max(Math.min(L.plotW / rangeE, L.plotH / rangeN) * 0.92, 1e-9);
        double offX = L.plotX + (L.plotW - rangeE * L.scale) / 2;
        double offY = L.plotY + (L.plotH - rangeN * L.scale) / 2;
        L.sx = new double[n];
        L.sy = new double[n];
        for (int i = 0; i < n; i++) {
            L.sx[i] = offX + (g.cell(i).easting - minE) * L.scale;
            L.sy[i] = offY + (maxN - g.cell(i).northing) * L.scale; // north is up
        }
        return L;
    }

    private int nodeDiameter() {
        return n <= 60 ? 30 : (n <= 200 ? 18 : 9);
    }

    private Color freqColour(int f) {
        return f < PALETTE.length ? PALETTE[f] : Color.getHSBColor((f * 0.618f) % 1f, 0.6f, 0.9f);
    }

    private static Color textOn(Color c) {
        double lum = 0.299 * c.getRed() + 0.587 * c.getGreen() + 0.114 * c.getBlue();
        return lum < 120 ? Color.WHITE : Color.BLACK;
    }

    // ------------------------------------------------------------------- drawing

    private void draw(Graphics2D g2, int w, int h, int hovered, boolean showEdges, boolean showLabels) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setColor(Color.WHITE);
        g2.fillRect(0, 0, w, h);

        // Header
        g2.setColor(Color.BLACK);
        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 17));
        g2.drawString(title, MARGIN, 26);
        g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        g2.setColor(new Color(70, 70, 70));
        g2.drawString(String.format("%d cells  |  interference radius %.1f m  |  %d constraint pairs  |  %d conflicts",
                n, radius, g.edgeCount(), conflicts), MARGIN, 46);

        Layout L = computeLayout(w, h);
        if (L.plotW < 50 || L.plotH < 50) return;

        // Plot area
        g2.setColor(new Color(247, 247, 247));
        g2.fillRect(L.plotX, L.plotY, L.plotW, L.plotH);
        g2.setColor(new Color(200, 200, 200));
        g2.drawRect(L.plotX, L.plotY, L.plotW, L.plotH);
        java.awt.Shape oldClip = g2.getClip();
        g2.setClip(L.plotX, L.plotY, L.plotW, L.plotH);

        // Hovered cell: interference radius circle
        if (hovered >= 0) {
            double r = radius * L.scale;
            Ellipse2D circle = new Ellipse2D.Double(L.sx[hovered] - r, L.sy[hovered] - r, 2 * r, 2 * r);
            g2.setColor(new Color(30, 100, 200, 30));
            g2.fill(circle);
            g2.setColor(new Color(30, 100, 200));
            g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f,
                    new float[] {6f, 5f}, 0f));
            g2.draw(circle);
        }

        // Constraint lines: satisfied first (grey), conflicts on top (red)
        if (showEdges) {
            g2.setStroke(new BasicStroke(1f));
            g2.setColor(new Color(110, 110, 110, 100));
            for (int i = 0; i < n; i++)
                for (int j : g.neighbours(i))
                    if (j > i && colour[i] != colour[j])
                        g2.draw(new Line2D.Double(L.sx[i], L.sy[i], L.sx[j], L.sy[j]));
        }
        g2.setStroke(new BasicStroke(3f));
        g2.setColor(CONFLICT);
        for (int i = 0; i < n; i++)
            for (int j : g.neighbours(i))
                if (j > i && colour[i] == colour[j])
                    g2.draw(new Line2D.Double(L.sx[i], L.sy[i], L.sx[j], L.sy[j]));

        // Cells
        int d = nodeDiameter();
        for (int i = 0; i < n; i++) {
            Color fill = freqColour(colour[i]);
            Ellipse2D e = new Ellipse2D.Double(L.sx[i] - d / 2.0, L.sy[i] - d / 2.0, d, d);
            g2.setColor(fill);
            g2.fill(e);
            g2.setStroke(new BasicStroke(inConflict[i] ? 3f : 1.2f));
            g2.setColor(inConflict[i] ? CONFLICT : new Color(40, 40, 40));
            g2.draw(e);

            if (d >= 30) { // frequency number inside the circle
                g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 10));
                String s = String.valueOf(freqs[colour[i]]);
                FontMetrics fm = g2.getFontMetrics();
                g2.setColor(textOn(fill));
                g2.drawString(s, (float) (L.sx[i] - fm.stringWidth(s) / 2.0),
                        (float) (L.sy[i] + fm.getAscent() / 2.0 - 1));
            }
        }

        // Cell IDs
        if (showLabels) {
            g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
            g2.setColor(Color.BLACK);
            for (int i = 0; i < n; i++) {
                String s = g.cell(i).id + (d < 30 ? " (" + freqs[colour[i]] + ")" : "");
                g2.drawString(s, (float) (L.sx[i] + d / 2.0 + 2), (float) (L.sy[i] - d / 2.0));
            }
        }

        // Hovered cell: ring its neighbours, then show details
        if (hovered >= 0) {
            g2.setStroke(new BasicStroke(2f));
            g2.setColor(new Color(30, 100, 200));
            for (int j : g.neighbours(hovered))
                g2.draw(new Ellipse2D.Double(L.sx[j] - d / 2.0 - 3, L.sy[j] - d / 2.0 - 3, d + 6, d + 6));
            drawTooltip(g2, L, hovered, w, h, d);
        }
        g2.setClip(oldClip);

        drawScaleBar(g2, L);
        drawLegend(g2, w);
    }

    private void drawTooltip(Graphics2D g2, Layout L, int i, int w, int h, int d) {
        Cell c = g.cell(i);
        int same = 0;
        for (int j : g.neighbours(i)) if (colour[j] == colour[i]) same++;
        String[] lines = {
            "Cell " + c.id,
            "Frequency: " + freqs[colour[i]],
            String.format("Easting %.0f, Northing %.0f", c.easting, c.northing),
            "Constraints (within radius): " + g.degree(i),
            "Conflicts (same frequency): " + same
        };
        g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        FontMetrics fm = g2.getFontMetrics();
        int bw = 0;
        for (String s : lines) bw = Math.max(bw, fm.stringWidth(s));
        bw += 16;
        int lh = fm.getHeight(), bh = lh * lines.length + 10;
        int bx = (int) L.sx[i] + d / 2 + 10, by = (int) L.sy[i] - bh / 2;
        if (bx + bw > L.plotX + L.plotW) bx = (int) L.sx[i] - d / 2 - 10 - bw;
        by = Math.max(L.plotY + 4, Math.min(by, L.plotY + L.plotH - bh - 4));
        g2.setColor(new Color(255, 255, 230));
        g2.fillRect(bx, by, bw, bh);
        g2.setColor(new Color(90, 90, 90));
        g2.setStroke(new BasicStroke(1f));
        g2.drawRect(bx, by, bw, bh);
        g2.setColor(Color.BLACK);
        for (int k = 0; k < lines.length; k++)
            g2.drawString(lines[k], bx + 8, by + 5 + fm.getAscent() + k * lh);
    }

    private void drawScaleBar(Graphics2D g2, Layout L) {
        double target = L.plotW / 5.0 / L.scale; // metres
        double pow = Math.pow(10, Math.floor(Math.log10(target)));
        double m = target / pow;
        double nice = (m >= 5 ? 5 : m >= 2 ? 2 : 1) * pow;
        int len = (int) Math.round(nice * L.scale);
        int x = L.plotX + 12, y = L.plotY + L.plotH - 14;
        g2.setColor(Color.BLACK);
        g2.setStroke(new BasicStroke(2f));
        g2.drawLine(x, y, x + len, y);
        g2.drawLine(x, y - 4, x, y + 4);
        g2.drawLine(x + len, y - 4, x + len, y + 4);
        g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
        g2.drawString(String.format("%.0f m", nice), x, y - 7);
    }

    private void drawLegend(Graphics2D g2, int w) {
        int x = w - LEGEND_W, y = HEADER_H + 14;
        Font bold = new Font(Font.SANS_SERIF, Font.BOLD, 13);
        Font plain = new Font(Font.SANS_SERIF, Font.PLAIN, 12);

        g2.setFont(bold);
        g2.setColor(Color.BLACK);
        g2.drawString("Frequency (cells)", x, y);
        y += 10;
        g2.setFont(plain);
        for (int f = 0; f < freqs.length; f++) {
            y += 22;
            g2.setColor(freqColour(f));
            g2.fill(new Ellipse2D.Double(x, y - 13, 16, 16));
            g2.setColor(new Color(40, 40, 40));
            g2.setStroke(new BasicStroke(1f));
            g2.draw(new Ellipse2D.Double(x, y - 13, 16, 16));
            g2.drawString(freqs[f] + "   (" + freqCount[f] + ")", x + 26, y);
        }

        y += 36;
        g2.setFont(bold);
        g2.setColor(Color.BLACK);
        g2.drawString("Interference constraints", x, y);
        g2.setFont(plain);

        y += 24;
        g2.setStroke(new BasicStroke(1f));
        g2.setColor(new Color(110, 110, 110));
        g2.drawLine(x, y - 4, x + 22, y - 4);
        g2.setColor(Color.BLACK);
        g2.drawString("Within radius, different freq.", x + 30, y);

        y += 22;
        g2.setStroke(new BasicStroke(3f));
        g2.setColor(CONFLICT);
        g2.drawLine(x, y - 4, x + 22, y - 4);
        g2.setColor(Color.BLACK);
        g2.drawString("Within radius, same freq.", x + 30, y);

        y += 22;
        g2.setStroke(new BasicStroke(3f));
        g2.setColor(CONFLICT);
        g2.draw(new Ellipse2D.Double(x + 3, y - 14, 16, 16));
        g2.setColor(Color.BLACK);
        g2.drawString("Cell involved in a conflict", x + 30, y);

        y += 30;
        g2.setFont(new Font(Font.SANS_SERIF, Font.ITALIC, 11));
        g2.setColor(new Color(90, 90, 90));
        g2.drawString("Two cells constrain each other if", x, y);
        g2.drawString(String.format("they are within %.1f m (Easting/", radius), x, y + 15);
        g2.drawString("Northing distance). Hover a cell for", x, y + 30);
        g2.drawString("details and its radius circle.", x, y + 45);
    }

    // ------------------------------------------------------- interactive component

    private final class Plot extends JPanel {
        private final JCheckBox edges, labels;
        private int hovered = -1;

        Plot(JCheckBox edges, JCheckBox labels) {
            this.edges = edges;
            this.labels = labels;
            setPreferredSize(new Dimension(1100, 760));
            setBackground(Color.WHITE);
            addMouseMotionListener(new MouseAdapter() {
                @Override public void mouseMoved(MouseEvent e) {
                    Layout L = computeLayout(getWidth(), getHeight());
                    int best = -1;
                    double bestD = Math.max(nodeDiameter() / 2.0 + 4, 10);
                    for (int i = 0; i < n; i++) {
                        double dist = Math.hypot(L.sx[i] - e.getX(), L.sy[i] - e.getY());
                        if (dist < bestD) {
                            bestD = dist;
                            best = i;
                        }
                    }
                    if (best != hovered) {
                        hovered = best;
                        repaint();
                    }
                }
            });
        }

        @Override protected void paintComponent(Graphics gr) {
            super.paintComponent(gr);
            draw((Graphics2D) gr, getWidth(), getHeight(), hovered, edges.isSelected(), labels.isSelected());
        }
    }
}

