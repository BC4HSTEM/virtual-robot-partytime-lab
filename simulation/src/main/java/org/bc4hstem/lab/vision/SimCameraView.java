package org.bc4hstem.lab.vision;

import org.bc4hstem.lab.game.Alliance;
import org.bc4hstem.lab.game.Hive;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Draws what the simulated webcam sees, for FTC Dashboard's camera view and for saved frames: the field tiles, each
 * HIVE's beam and the AprilTag panels under its CELLs. It is a sketch, not a photo. The tags are look-alikes (the
 * detections come from the geometry, not from decoding the picture), and there are no robots, walls or game pieces.
 *
 * <p>With {@code annotate}, the tags the AprilTag processor would detect get a green outline and their ID, like the
 * SDK's live view.
 */
public final class SimCameraView {

    public static final double FIELD_IN = 144;
    public static final double TILE_IN = 24;

    private SimCameraView() { }

    /** One picture from {@code lens}. {@code hives} may be empty (before the field is set up). */
    public static BufferedImage render(SimCamera.Pose lens, SimCamera.Intrinsics k, List<Hive> hives, boolean annotate, String label) {
        BufferedImage img = new BufferedImage(k.width(), k.height(), BufferedImage.TYPE_INT_RGB);
        drawFloor(img, lens, k);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Farthest HIVE parts first, so nearer ones cover them.
        List<HiveTags.Cluster> clusters = new ArrayList<>();
        for (Hive h : hives) clusters.addAll(HiveTags.clusters(h));
        clusters.sort(Comparator.comparingDouble((HiveTags.Cluster c) -> -lens.toCamera(c.origin())[2]));
        for (Hive h : hives) drawBeam(g, lens, k, h);
        for (HiveTags.Cluster c : clusters) drawCluster(g, lens, k, c, allianceColor(c));

        if (annotate) {
            g.setStroke(new BasicStroke(3f));
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, Math.max(12, k.height() / 30)));
            for (SimCamera.SeenCluster sc : SimCamera.look(lens, k, hives)) {
                for (SimCamera.SeenTag t : sc.tags()) {
                    g.setColor(new Color(0x39FF6A));
                    g.draw(poly(t.cornersPx()));
                    String id = String.valueOf(t.id());
                    var fm = g.getFontMetrics();
                    double top = Math.min(Math.min(t.cornersPx()[0][1], t.cornersPx()[1][1]), Math.min(t.cornersPx()[2][1], t.cornersPx()[3][1]));
                    int w = fm.stringWidth(id) + 6, hgt = fm.getAscent() + 2;
                    int x = (int) Math.round(t.centerPx()[0] - w / 2.0), y = (int) Math.round(top) - hgt - 3;
                    g.setColor(new Color(0, 0, 0, 170));
                    g.fillRoundRect(x, y, w, hgt, 6, 6);
                    g.setColor(new Color(0x39FF6A));
                    g.drawString(id, x + 3, y + fm.getAscent());
                }
            }
        }
        if (label != null) {
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, Math.max(10, k.height() / 40)));
            g.setColor(new Color(255, 255, 255, 200));
            g.drawString(label, 8, k.height() - 8);
        }
        g.dispose();
        return img;
    }

    /** A grey "gym" above the horizon, and the tiles below it (one ray per pixel to the floor). */
    private static void drawFloor(BufferedImage img, SimCamera.Pose lens, SimCamera.Intrinsics k) {
        double[] r = lens.right(), d = lens.down(), f = lens.forward();
        int w = img.getWidth(), h = img.getHeight();
        int[] row = new int[w];
        for (int py = 0; py < h; py++) {
            double ny = (py + 0.5 - k.cy()) / k.fy();
            for (int px = 0; px < w; px++) {
                double nx = (px + 0.5 - k.cx()) / k.fx();
                double dz = r[2] * nx + d[2] * ny + f[2];
                if (dz >= -1e-6) {
                    row[px] = 0x23272F + (int) (Math.max(0, Math.min(1, 1 - dz)) * 0x14) * 0x010101;   // the gym, dark
                    continue;
                }
                double t = -lens.z() / dz;
                double fx = lens.x() + t * (r[0] * nx + d[0] * ny + f[0]);
                double fy = lens.y() + t * (r[1] * nx + d[1] * ny + f[1]);
                row[px] = floorColor(fx, fy, t);
            }
            img.setRGB(0, py, w, 1, row, 0, w);
        }
    }

    private static int floorColor(double x, double y, double dist) {
        if (x < 0 || y < 0 || x > FIELD_IN || y > FIELD_IN) return 0x3B3F46;   // the floor around the field
        double ux = x % TILE_IN, uy = y % TILE_IN;
        double seam = Math.max(0.35, dist * 0.004);
        if (ux < seam || uy < seam || TILE_IN - ux < seam || TILE_IN - uy < seam) return 0x5C6066;
        boolean dark = ((int) (x / TILE_IN) + (int) (y / TILE_IN)) % 2 == 0;
        return dark ? 0x8A8D93 : 0x969AA0;   // grey foam tiles
    }

    private static Color allianceColor(HiveTags.Cluster c) {
        return c.name().startsWith(Alliance.RED.label().toUpperCase()) ? new Color(0xC8302C) : new Color(0x2F5FD0);
    }

    /** The HIVE's post from the floor to the pivot, and its see-saw beam from one CELL to the other. */
    private static void drawBeam(Graphics2D g, SimCamera.Pose lens, SimCamera.Intrinsics k, Hive h) {
        double[] foot = lens.toCamera(new double[]{h.x(), h.y(), 0}), pivot = lens.toCamera(new double[]{h.x(), h.y(), h.config().pivotHeightIn});
        double[] f = k.project(foot), p = k.project(pivot);
        if (f != null && p != null) {
            g.setStroke(new BasicStroke((float) Math.max(2, 3 * k.fx() / Math.max(10, foot[2])), BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(0x8C7A55));
            g.draw(new java.awt.geom.Line2D.Double(f[0], f[1], p[0], p[1]));
        }
        List<HiveTags.Cluster> cl = HiveTags.clusters(h);
        double[] a = k.project(lens.toCamera(cl.get(0).origin())), b = k.project(lens.toCamera(cl.get(1).origin()));
        if (a == null || b == null) return;
        double depth = Math.max(10, (lens.toCamera(cl.get(0).origin())[2] + lens.toCamera(cl.get(1).origin())[2]) / 2);
        g.setStroke(new BasicStroke((float) Math.max(2, 4 * k.fx() / depth), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(0xD9A400));
        g.draw(new java.awt.geom.Line2D.Double(a[0], a[1], b[0], b[1]));
    }

    /** The alliance-coloured panel under a CELL, with its four tags, when its front faces the lens. */
    private static void drawCluster(Graphics2D g, SimCamera.Pose lens, SimCamera.Intrinsics k, HiveTags.Cluster c, Color color) {
        double[] o = c.origin();
        double[] toLens = {lens.x() - o[0], lens.y() - o[1], lens.z() - o[2]};
        boolean front = HiveTags.dot(toLens, c.facing()) > 0;
        double y0 = HiveTags.MEMBERS[0][1], z0 = HiveTags.MEMBERS[0][2] + 0.05;
        double[][] panel = {c.point(-9, y0 - 3, z0), c.point(9, y0 - 3, z0), c.point(9, y0 + 3, z0), c.point(-9, y0 + 3, z0)};
        double[][] px = projectAll(lens, k, panel);
        if (px == null) return;
        g.setColor(front ? color : color.darker().darker());
        g.fill(poly(px));
        if (!front) return;
        for (int i = 0; i < HiveTags.MEMBERS.length; i++) drawTag(g, lens, k, c, i);
    }

    /**
     * A tag look-alike: white border, black ring, and a 6×6 pattern from its ID. Not real tag36h11 codes, which the
     * simulator doesn't need because nothing decodes the picture.
     */
    private static void drawTag(Graphics2D g, SimCamera.Pose lens, SimCamera.Intrinsics k, HiveTags.Cluster c, int i) {
        double[] m = HiveTags.MEMBERS[i];
        double cell = HiveTags.TAG_SIZE_IN / 8 * 10 / 8;   // the printed square (10 cells) is a bit bigger than the 8-cell tag
        long bits = Long.rotateLeft(0x9E3779B97F4A7C15L * (c.id(i) + 1), c.id(i) % 31);
        for (int cy = 0; cy < 10; cy++) {
            for (int cx = 0; cx < 10; cx++) {
                boolean white;
                if (cx == 0 || cy == 0 || cx == 9 || cy == 9) white = true;
                else if (cx == 1 || cy == 1 || cx == 8 || cy == 8) white = false;
                else white = ((bits >>> ((cy - 2) * 6 + (cx - 2))) & 1) == 1;
                double x0 = m[0] + (cx - 5) * cell, y0 = m[1] + (cy - 5) * cell;
                double[][] sq = {c.point(x0, y0, m[2]), c.point(x0 + cell, y0, m[2]), c.point(x0 + cell, y0 + cell, m[2]), c.point(x0, y0 + cell, m[2])};
                double[][] px = projectAll(lens, k, sq);
                if (px == null) continue;
                g.setColor(white ? Color.WHITE : Color.BLACK);
                Path2D p = poly(px);
                g.fill(p);
                g.setStroke(new BasicStroke(0.6f));
                g.draw(p);
            }
        }
    }

    private static double[][] projectAll(SimCamera.Pose lens, SimCamera.Intrinsics k, double[][] pts) {
        double[][] out = new double[pts.length][];
        for (int j = 0; j < pts.length; j++) {
            out[j] = k.project(lens.toCamera(pts[j]));
            if (out[j] == null) return null;
        }
        return out;
    }

    private static Path2D poly(double[][] px) {
        Path2D.Double p = new Path2D.Double();
        p.moveTo(px[0][0], px[0][1]);
        for (int j = 1; j < px.length; j++) p.lineTo(px[j][0], px[j][1]);
        p.closePath();
        return p;
    }
}
