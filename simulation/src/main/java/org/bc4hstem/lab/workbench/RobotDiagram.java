package org.bc4hstem.lab.workbench;

import javafx.geometry.VPos;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;
import org.bc4hstem.lab.profile.HubPorts;
import org.bc4hstem.lab.profile.RobotProfile;

import java.util.Map;

/**
 * Top-down drawing of a robot profile: chassis, wheels with their hardware names (four mecanum wheels with
 * their rollers, or two tank wheels with tread),
 * the Pinpoint and its axes, and the mechanisms. Redrawn on every edit.
 */
final class RobotDiagram {
    static final Color BACKGROUND = Color.web("#111a2e");
    private static final Color INK = Color.web("#e8ecf4");
    private static final Color MUTED = Color.web("#8a96ad");
    private static final Color HIGHLIGHT = Color.web("#4cc9f0");
    private static final Color WHEEL = Color.web("#2a3958");

    private RobotDiagram() {}

    /**
     * @param highlight the part being edited: a wheel key (frontLeft..., or left/right for tank), "localizer", "mech:<index>", or null
     */
    static void draw(GraphicsContext g, double w, double h, RobotProfile p, String highlight) {
        g.setFill(BACKGROUND);
        g.fillRect(0, 0, w, h);
        if (p == null || p.drivetrain == null) return;

        double mechPanel = 215;                                   // mechanisms list on the right
        double size = Math.max(120, Math.min(w - mechPanel - 2 * 115, h - 150));   // room for wheel names both sides
        double cx = (w - mechPanel) / 2, cy = h / 2 + 5;
        double half = size / 2;
        double left = cx - half, top = cy - half;
        Color body = safeColor(p.color);

        // front arrow
        g.setFill(MUTED);
        g.setFont(Font.font("System", FontWeight.BOLD, 12));
        g.setTextAlign(TextAlignment.CENTER);
        g.setTextBaseline(VPos.BOTTOM);
        g.fillText("FRONT", cx, top - 22);
        g.fillPolygon(new double[]{cx - 9, cx + 9, cx}, new double[]{top - 8, top - 8, top - 20}, 3);

        // chassis
        g.setFill(body.deriveColor(0, 1, 1, 0.9));
        g.fillRoundRect(left, top, size, size, 14, 14);
        g.setStroke(Color.BLACK);
        g.setLineWidth(2);
        g.strokeRoundRect(left, top, size, size, 14, 14);

        // badge
        g.setFill(Color.web("#111a2e", 0.75));
        g.setFont(Font.font("System", FontWeight.BOLD, size * 0.16));
        g.setTextBaseline(VPos.CENTER);
        String badge = p.name == null || p.name.isBlank() ? "?" : p.name.substring(0, 1).toUpperCase();
        g.fillText(badge, cx + size * 0.28, cy + size * 0.3);   // corner, clear of the Pinpoint

        if (p.drivetrain.isTank()) {
            // two drive wheels, one each side in the middle, at the track width and wheel size from the profile
            double k = size / 18.0;   // pixels per inch
            double ww = size * 0.13, wh = Math.min(size * 0.5, p.drivetrain.wheelDiameterInOrDefault() * k);
            double halfTrack = Math.min(9, p.drivetrain.trackWidthInOrDefault() / 2) * k;
            drawWheel(g, "left", cx - halfTrack - ww / 2, cy - wh / 2, ww, wh, null, p, highlight, true);
            drawWheel(g, "right", cx + halfTrack - ww / 2, cy - wh / 2, ww, wh, null, p, highlight, false);
        } else {
            // wheels: 4 in of 18 in, inset slightly
            double ww = size * 0.16, wh = size * 0.26;
            drawWheel(g, "frontLeft", left - ww * 0.35, top + size * 0.04, ww, wh, true, p, highlight, true);
            drawWheel(g, "frontRight", left + size - ww * 0.65, top + size * 0.04, ww, wh, false, p, highlight, false);
            drawWheel(g, "backLeft", left - ww * 0.35, top + size * 0.96 - wh, ww, wh, false, p, highlight, true);
            drawWheel(g, "backRight", left + size - ww * 0.65, top + size * 0.96 - wh, ww, wh, true, p, highlight, false);
        }

        // turrets: a disc at the pivot, the barrel at the start angle and the hard-stop range (under the Pinpoint and the game-piece parts)
        if (p.mechanisms != null) {
            for (int i = 0; i < p.mechanisms.size(); i++) {
                RobotProfile.Mechanism m = p.mechanisms.get(i);
                if (m != null && "turret".equals(m.type)) drawTurret(g, m, cx, cy, size, ("mech:" + i).equals(highlight));
            }
        }

        // Pinpoint at the center, with its axes: X forward, Y left
        if (p.localizer != null && "pinpoint".equals(p.localizer.type)) {
            boolean hl = "localizer".equals(highlight);
            double s = size * 0.13;
            g.setFill(Color.web("#0b1020"));
            g.fillRoundRect(cx - s / 2, cy - s / 2, s, s, 6, 6);
            g.setStroke(hl ? HIGHLIGHT : INK);
            g.setLineWidth(hl ? 3 : 1.5);
            g.strokeRoundRect(cx - s / 2, cy - s / 2, s, s, 6, 6);
            arrow(g, cx, cy, cx, cy - size * 0.3, Color.web("#ff8a3d"), "X");
            arrow(g, cx, cy, cx - size * 0.3, cy, Color.web("#3ddc97"), "Y");
            g.setFill(hl ? HIGHLIGHT : INK);
            g.setFont(Font.font("System", FontWeight.BOLD, 12));
            g.setTextBaseline(VPos.TOP);
            String port = HubPorts.where(p, p.localizer.name);
            g.fillText("Pinpoint \"" + nz(p.localizer.name) + "\"" + (port == null ? "" : "  ·  " + port), cx, cy + s / 2 + 4);
        }

        if (p.localizer != null && "driveEncoders".equals(p.localizer.type)) {
            g.setFill("localizer".equals(highlight) ? HIGHLIGHT : Color.web("#111a2e", 0.85));
            g.setFont(Font.font("System", FontWeight.BOLD, 11));
            g.setTextBaseline(VPos.CENTER);
            g.fillText("odometry: drive encoders + IMU", cx, cy + size * 0.12);
        }

        // game-piece path: intake roller and launcher wheel on their sides
        if (p.balls != null) {
            if (p.balls.intake != null) {
                double[] e = edge(p.balls.intakeSide, cx, cy, half);
                double barHalf = Math.min(size * 0.9, size * p.balls.intakeWidthIn / 18.0) / 2;
                g.setStroke(Color.web("#3ddc97"));
                g.setLineWidth(size * 0.04);
                g.setLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
                double ix = e[0] - e[2] * size * 0.03, iy = e[1] - e[3] * size * 0.03;
                g.strokeLine(ix - e[3] * barHalf, iy + e[2] * barHalf, ix + e[3] * barHalf, iy - e[2] * barHalf);
                g.setLineCap(javafx.scene.shape.StrokeLineCap.SQUARE);
                label(g, "intake \"" + p.balls.intake + "\"", ix - e[2] * size * 0.1, iy - e[3] * size * 0.1);
            }
            if (p.balls.intakeWheels != null) intakeWheels(g, p, highlight, cx, cy, half, size);
            if (p.balls.launcher != null) {
                double[] e = edge(p.balls.launchSide, cx, cy, half);
                double r = size * 0.075;
                double lx = e[0] - e[2] * (r + size * 0.03), ly = e[1] - e[3] * (r + size * 0.03);
                g.setFill(Color.web("#ff8a3d"));
                g.fillOval(lx - r, ly - r, 2 * r, 2 * r);
                g.setStroke(Color.BLACK);
                g.setLineWidth(1.5);
                g.strokeOval(lx - r, ly - r, 2 * r, 2 * r);
                label(g, "launcher \"" + p.balls.launcher + "\"  " + Math.round(p.balls.launchAngleDeg) + "°",
                        lx - e[2] * (r + size * 0.08), ly - e[3] * (r + size * 0.08));
            }
            if (p.balls.feeder != null) feeder(g, p, highlight, cx, cy, half, size);
        }

        // cameras: the lens and the cone it sees, on top so the view is never hidden
        if (p.mechanisms != null) {
            for (int i = 0; i < p.mechanisms.size(); i++) {
                RobotProfile.Mechanism m = p.mechanisms.get(i);
                if (m != null && "camera".equals(m.type)) drawCamera(g, p, m, cx, cy, size, ("mech:" + i).equals(highlight));
            }
        }

        // size
        g.setStroke(MUTED);
        g.setLineWidth(1);
        double dy = top + size + 52;
        g.strokeLine(left, dy, left + size, dy);
        g.strokeLine(left, dy - 5, left, dy + 5);
        g.strokeLine(left + size, dy - 5, left + size, dy + 5);
        g.setFill(MUTED);
        g.setFont(Font.font("System", 11));
        g.setTextBaseline(VPos.TOP);
        g.fillText("18 in (simulator robot size, fixed for now)", cx, dy + 6);

        // mechanisms
        double mx = w - mechPanel + 10, my = 24;
        g.setTextAlign(TextAlignment.LEFT);
        g.setTextBaseline(VPos.TOP);
        g.setFill(INK);
        g.setFont(Font.font("System", FontWeight.BOLD, 14));
        g.fillText("Mechanisms", mx, my);
        my += 26;
        if (p.mechanisms == null || p.mechanisms.isEmpty()) {
            g.setFill(MUTED);
            g.setFont(Font.font("System", 12));
            g.fillText("none yet", mx, my);
        } else {
            for (int i = 0; i < p.mechanisms.size(); i++) {
                RobotProfile.Mechanism m = p.mechanisms.get(i);
                if (m == null) continue;
                boolean hl = ("mech:" + i).equals(highlight);
                g.setFill(hl ? HIGHLIGHT.deriveColor(0, 1, 1, 0.25) : Color.web("#1b2640"));
                g.fillRoundRect(mx, my, mechPanel - 20, 44, 10, 10);
                if (hl) { g.setStroke(HIGHLIGHT); g.setLineWidth(2); g.strokeRoundRect(mx, my, mechPanel - 20, 44, 10, 10); }
                if ("led".equals(m.type)) ledIcon(g, m.led == null ? new RobotProfile.Led() : m.led, mx + 20, my + 22);
                else if ("turret".equals(m.type)) turretIcon(g, mx + 20, my + 22);
                else if ("camera".equals(m.type)) cameraIcon(g, mx + 20, my + 22);
                else icon(g, nz(m.type), mx + 20, my + 22);
                g.setFill(INK);
                g.setFont(Font.font("System", FontWeight.BOLD, 13));
                g.fillText(nz(m.name).isEmpty() ? "(no name)" : m.name, mx + 40, my + 6);
                g.setFill(MUTED);
                g.setFont(Font.font("System", 11));
                g.fillText(describe(m), mx + 40, my + 24);
                portBadge(g, HubPorts.where(p, m.name), mx + mechPanel - 26, my + 6);
                my += 52;
            }
        }
        g.setTextAlign(TextAlignment.CENTER);
    }

    /** A small "CH M0" tag, right-aligned at (right, y). Nothing if the device has no port. */
    private static void portBadge(GraphicsContext g, String port, double right, double y) {
        if (port == null) return;
        g.setFont(Font.font("System", FontWeight.BOLD, 10));
        double tw = port.length() * 6.2 + 8;
        g.setFill(port.startsWith("CH") ? Color.web("#1d4ed8") : port.startsWith("EH2") ? Color.web("#0f766e") : Color.web("#7c3aed"));
        g.fillRoundRect(right - tw, y - 1, tw, 15, 6, 6);
        g.setFill(Color.WHITE);
        g.setTextAlign(TextAlignment.CENTER);
        g.fillText(port, right - tw / 2, y + 1);
        g.setTextAlign(TextAlignment.LEFT);
    }

    /** @param backslash mecanum roller direction, or null for a plain (tank) wheel with tread lines */
    private static void drawWheel(GraphicsContext g, String key, double x, double y, double w, double h,
                                  Boolean backslash, RobotProfile p, String highlight, boolean labelLeft) {
        boolean hl = key.equals(highlight);
        g.setFill(WHEEL);
        g.fillRoundRect(x, y, w, h, 6, 6);
        g.setStroke(hl ? HIGHLIGHT : Color.BLACK);
        g.setLineWidth(hl ? 3 : 1.5);
        g.strokeRoundRect(x, y, w, h, 6, 6);
        // rollers as seen from above: together they form an X
        g.save();
        g.beginPath();
        g.rect(x + 2, y + 2, w - 4, h - 4);
        g.clip();
        g.setStroke(Color.web("#8a96ad"));
        g.setLineWidth(2);
        if (backslash == null) {
            for (double t = h / 8; t < h; t += h / 8) g.strokeLine(x, y + t, x + w, y + t);
        } else {
            for (double t = -w; t < h + w; t += h / 6) {
                if (backslash) g.strokeLine(x, y + t, x + w, y + t + w);
                else g.strokeLine(x, y + t + w, x + w, y + t);
            }
        }
        g.restore();

        Map<String, String> motors = p.drivetrain.motors;
        String name = motors == null ? null : motors.get(key);
        g.setFont(Font.font("System", FontWeight.BOLD, 13));
        g.setTextBaseline(VPos.CENTER);
        g.setTextAlign(labelLeft ? TextAlignment.RIGHT : TextAlignment.LEFT);
        double lx = labelLeft ? x - 10 : x + w + 10;
        g.setFill(hl ? HIGHLIGHT : (name == null || name.isBlank() ? Color.web("#f05bb5") : INK));
        g.fillText(name == null || name.isBlank() ? "(no name)" : "\"" + name + "\"", lx, y + h / 2 - 8);
        g.setFill(MUTED);
        g.setFont(Font.font("System", 11));
        String port = HubPorts.where(p, name);
        g.fillText(port == null ? key : key + "  ·  " + port, lx, y + h / 2 + 9);
        g.setTextAlign(TextAlignment.CENTER);
    }

    private static void arrow(GraphicsContext g, double x1, double y1, double x2, double y2, Color c, String label) {
        g.setStroke(Color.web("#111a2e"));   // dark outline keeps the arrow visible on any chassis color
        g.setLineWidth(5);
        g.strokeLine(x1, y1, x2, y2);
        g.setStroke(c);
        g.setFill(c);
        g.setLineWidth(2.5);
        g.strokeLine(x1, y1, x2, y2);
        double a = Math.atan2(y2 - y1, x2 - x1);
        double s = 9;
        g.fillPolygon(new double[]{x2, x2 - s * Math.cos(a - 0.45), x2 - s * Math.cos(a + 0.45)},
                new double[]{y2, y2 - s * Math.sin(a - 0.45), y2 - s * Math.sin(a + 0.45)}, 3);
        g.setFont(Font.font("System", FontWeight.BOLD, 12));
        g.setTextBaseline(VPos.CENTER);
        g.fillText(label, x2 + 12 * Math.cos(a), y2 + 12 * Math.sin(a));
    }

    /** Middle of a side of the robot drawing and its outward direction: {x, y, dx, dy} (screen, y down). */
    private static double[] edge(String side, double cx, double cy, double half) {
        return switch (side == null ? "front" : side) {
            case "back" -> new double[]{cx, cy + half, 0, 1};
            case "left" -> new double[]{cx - half, cy, -1, 0};
            case "right" -> new double[]{cx + half, cy, 1, 0};
            default -> new double[]{cx, cy - half, 0, -1};
        };
    }

    /**
     * The feeder (e.g. the windmill): one spoke per slot (360 ÷ degreesPerBall), as in the simulator, beside the middle on the launcher's
     * half, so it clears the Pinpoint and the launcher label. The gate is the short yellow bar on its launcher side.
     * Each is highlighted with its mechanism.
     */
    private static void feeder(GraphicsContext g, RobotProfile p, String highlight, double cx, double cy, double half, double size) {
        double[] e = edge(p.balls.launchSide, cx, cy, half);
        double px = -e[3], py = e[2];                       // across the robot
        double r = size * 0.065;
        double fx = cx + e[2] * size * 0.13 + px * size * 0.24, fy = cy + e[3] * size * 0.13 + py * size * 0.24;
        boolean hl = highlight != null && highlight.equals("mech:" + mechanismIndex(p, p.balls.feeder));
        int slots = Math.max(1, (int) Math.round(360.0 / Math.max(1, p.balls.degreesPerBall)));

        g.setFill(Color.web("#1b2640"));
        g.fillOval(fx - r, fy - r, 2 * r, 2 * r);
        g.setStroke(hl ? HIGHLIGHT : Color.web("#9aa7bd"));
        g.setLineWidth(hl ? 3 : 2);
        for (int i = 0; i < slots; i++) {
            double a = 2 * Math.PI * i / slots + Math.PI / 4;
            g.strokeLine(fx, fy, fx + Math.cos(a) * r * 0.9, fy + Math.sin(a) * r * 0.9);
        }
        g.strokeOval(fx - r, fy - r, 2 * r, 2 * r);

        if (p.balls.gate != null) {
            boolean ghl = highlight != null && highlight.equals("mech:" + mechanismIndex(p, p.balls.gate));
            double gx = fx + e[2] * (r + size * 0.02), gy = fy + e[3] * (r + size * 0.02);
            double barHalf = r * 0.8;
            g.setStroke(ghl ? HIGHLIGHT : Color.web("#f5c542"));
            g.setLineWidth(size * 0.016);
            g.strokeLine(gx - px * barHalf, gy - py * barHalf, gx + px * barHalf, gy + py * barHalf);
        }
        g.setLineWidth(1.5);

        String port = HubPorts.where(p, p.balls.feeder);
        double lx = fx - e[2] * (r + size * 0.05), ly = fy - e[3] * (r + size * 0.05);
        label(g, "feeder \"" + p.balls.feeder + "\"" + (port == null ? "" : "  ·  " + port), lx, ly);
        if (p.balls.gate != null) label(g, "gate \"" + p.balls.gate + "\"", lx - e[2] * 14, ly - e[3] * 14);
    }

    /**
     * The intake wheels: a small wheel at each end of the intake bar, with an arrow on its inner side showing the
     * way that side must move to pull a piece in, and its hardware name and port outside the robot. Left and right are
     * the robot's own (the drawing always has the front up); for a left or right intake, "left" is the front end.
     * Each is highlighted with its mechanism.
     */
    private static void intakeWheels(GraphicsContext g, RobotProfile p, String highlight, double cx, double cy, double half, double size) {
        double[] e = edge(p.balls.intakeSide, cx, cy, half);
        double barHalf = Math.min(size * 0.9, size * p.balls.intakeWidthIn / 18.0) / 2;
        double ix = e[0] - e[2] * size * 0.03, iy = e[1] - e[3] * size * 0.03;   // middle of the intake bar
        boolean frontOrBack = e[2] == 0;
        double ax = frontOrBack ? -1 : 0, ay = frontOrBack ? 0 : -1;             // toward the "left" end
        double r = size * 0.045;
        String[] names = {p.balls.intakeWheels.left, p.balls.intakeWheels.right};
        for (int i = 0; i < 2; i++) {
            if (names[i] == null) continue;
            double sign = i == 0 ? 1 : -1;
            double inside = r - size * 0.03 + 3;                                   // keep the wheel inside the chassis
            double wx = ix + ax * barHalf * sign - e[2] * inside, wy = iy + ay * barHalf * sign - e[3] * inside;
            boolean hl = highlight != null && highlight.equals("mech:" + mechanismIndex(p, names[i]));

            g.setFill(Color.web("#1b2640"));
            g.fillOval(wx - r, wy - r, 2 * r, 2 * r);
            g.setStroke(hl ? HIGHLIGHT : Color.web("#9aa7bd"));
            g.setLineWidth(hl ? 3 : 2);
            for (int k = 0; k < 3; k++) {
                double a = 2 * Math.PI * k / 3 + Math.PI / 2;
                g.strokeLine(wx, wy, wx + Math.cos(a) * r * 0.85, wy + Math.sin(a) * r * 0.85);
            }
            g.strokeOval(wx - r, wy - r, 2 * r, 2 * r);

            // the inner side (toward the middle of the intake) moves into the robot to pull a piece in
            double inX = wx - ax * sign * r, inY = wy - ay * sign * r;
            double len = r * 2.2;
            arrowHead(g, inX + e[2] * r * 0.6, inY + e[3] * r * 0.6, inX - e[2] * len, inY - e[3] * len, Color.WHITE);

            String port = HubPorts.where(p, names[i]);
            String text = (i == 0 ? "L " : "R ") + "\"" + names[i] + "\"" + (port == null ? "" : "  ·  " + port);
            double out = r + size * 0.05;
            TextAlignment align = frontOrBack ? (i == 0 ? TextAlignment.RIGHT : TextAlignment.LEFT) : TextAlignment.CENTER;
            double tx = wx + e[2] * out + (frontOrBack ? ax * sign * r : 0), ty = wy + e[3] * out;
            if (!frontOrBack) { align = e[2] < 0 ? TextAlignment.RIGHT : TextAlignment.LEFT; ty = wy; tx = wx + e[2] * out; }
            g.setFill(hl ? HIGHLIGHT : INK);
            g.setFont(Font.font("System", FontWeight.BOLD, 11));
            g.setTextAlign(align);
            g.setTextBaseline(VPos.CENTER);
            g.fillText(text, tx, ty);
        }
        g.setTextAlign(TextAlignment.CENTER);
        g.setLineWidth(1.5);
    }

    /** A short arrow with a dark outline, no label. */
    private static void arrowHead(GraphicsContext g, double x1, double y1, double x2, double y2, Color c) {
        g.setStroke(Color.web("#111a2e"));
        g.setLineWidth(4);
        g.strokeLine(x1, y1, x2, y2);
        g.setStroke(c);
        g.setFill(c);
        g.setLineWidth(2);
        g.strokeLine(x1, y1, x2, y2);
        double a = Math.atan2(y2 - y1, x2 - x1), s = 7;
        g.fillPolygon(new double[]{x2, x2 - s * Math.cos(a - 0.45), x2 - s * Math.cos(a + 0.45)},
                new double[]{y2, y2 - s * Math.sin(a - 0.45), y2 - s * Math.sin(a + 0.45)}, 3);
    }

    private static int mechanismIndex(RobotProfile p, String name) {
        if (p.mechanisms == null || name == null) return -1;
        for (int i = 0; i < p.mechanisms.size(); i++) {
            RobotProfile.Mechanism m = p.mechanisms.get(i);
            if (m != null && name.equals(m.name)) return i;
        }
        return -1;
    }

    private static void label(GraphicsContext g, String text, double x, double y) {
        label(g, text, x, y, TextAlignment.CENTER);
    }

    private static void label(GraphicsContext g, String text, double x, double y, TextAlignment align) {
        g.setFont(Font.font("System", FontWeight.BOLD, 11));
        g.setTextAlign(align);
        g.setTextBaseline(VPos.CENTER);
        g.setFill(Color.web("#111a2e", 0.85));
        g.fillText(text, x, y);
    }

    /**
     * The turret on the chassis, seen from above: pivot at its offset (+X forward, +Y left), barrel at the
     * start angle (counter-clockwise positive), and a dashed arc between the hard stops.
     */
    private static void drawTurret(GraphicsContext g, RobotProfile.Mechanism m, double cx, double cy, double size, boolean hl) {
        // no text label: the turret lights up when its row in the mechanism list is being edited
        RobotProfile.Turret t = m.turret == null ? new RobotProfile.Turret() : m.turret;
        double k = size / 18.0;   // pixels per inch
        double off = 9;
        double px = cx - Math.max(-off, Math.min(off, t.offsetYIn)) * k, py = cy - Math.max(-off, Math.min(off, t.offsetXIn)) * k;
        double r = 3.6 * k, len = 6.5 * k;
        double span = t.maxAngleDeg - t.minAngleDeg;
        if (span > 0 && span < 360) {
            g.setStroke(Color.web("#111a2e", 0.6));
            g.setLineWidth(1.5);
            g.setLineDashes(4, 4);
            double ar = r * 1.45;
            g.strokeArc(px - ar, py - ar, 2 * ar, 2 * ar, 90 + t.minAngleDeg, span, javafx.scene.shape.ArcType.OPEN);
            g.setLineDashes((double[]) null);
        }
        g.setFill(WHEEL);
        g.fillOval(px - r, py - r, 2 * r, 2 * r);
        g.setStroke(hl ? HIGHLIGHT : Color.BLACK);
        g.setLineWidth(hl ? 3 : 1.5);
        g.strokeOval(px - r, py - r, 2 * r, 2 * r);
        double a = Math.toRadians(t.startAngleDeg);
        double ex = px - Math.sin(a) * len, ey = py - Math.cos(a) * len;
        g.setLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
        g.setStroke(Color.web("#111a2e"));
        g.setLineWidth(size * 0.035 + 2);
        g.strokeLine(px, py, ex, ey);
        g.setStroke(Color.web("#9aa3b2"));
        g.setLineWidth(size * 0.035);
        g.strokeLine(px, py, ex, ey);
        g.setLineCap(javafx.scene.shape.StrokeLineCap.SQUARE);
    }

    /** Camera colour: the cone, the lens and its label. */
    private static final Color CAMERA = Color.web("#5bc0eb");

    /**
     * Where a camera's lens is and which way it looks, in robot inches and degrees (x forward, y left,
     * heading counter-clockwise from ahead). On a turret, its offsets and heading turn with the turret's start angle.
     */
    static double[] cameraPose(RobotProfile p, RobotProfile.Camera c) {
        double x = c.offsetXIn, y = c.offsetYIn, heading = c.headingDeg;
        RobotProfile.Mechanism turret = c.turret == null || p.mechanisms == null ? null : p.mechanisms.stream()
                .filter(m -> m != null && "turret".equals(m.type) && c.turret.equals(m.name)).findFirst().orElse(null);
        if (turret != null) {
            RobotProfile.Turret t = turret.turret == null ? new RobotProfile.Turret() : turret.turret;
            double a = Math.toRadians(t.startAngleDeg);
            x = t.offsetXIn + c.offsetXIn * Math.cos(a) - c.offsetYIn * Math.sin(a);
            y = t.offsetYIn + c.offsetXIn * Math.sin(a) + c.offsetYIn * Math.cos(a);
            heading += t.startAngleDeg;
        }
        return new double[]{x, y, heading};
    }

    /** A camera from above: its view cone, a small body with a lens, and a label with its height and tilt. */
    private static void drawCamera(GraphicsContext g, RobotProfile p, RobotProfile.Mechanism m, double cx, double cy, double size, boolean hl) {
        RobotProfile.Camera c = m.camera == null ? new RobotProfile.Camera() : m.camera;
        double[] pose = cameraPose(p, c);
        double k = size / 18.0;   // pixels per inch
        double lx = cx - clamp(pose[1], 12) * k, ly = cy - clamp(pose[0], 12) * k;
        double h = pose[2];
        double fov = Math.max(1, Math.min(180, c.fovDeg));
        double reach = size * 0.62;

        // the cone: what the lens sees, fading with distance
        Color edge = hl ? HIGHLIGHT : CAMERA;
        g.setFill(new javafx.scene.paint.RadialGradient(0, 0, lx, ly, reach, false, javafx.scene.paint.CycleMethod.NO_CYCLE,
                new javafx.scene.paint.Stop(0, edge.deriveColor(0, 1, 1, hl ? 0.45 : 0.35)),
                new javafx.scene.paint.Stop(1, edge.deriveColor(0, 1, 1, 0.02))));
        g.fillArc(lx - reach, ly - reach, 2 * reach, 2 * reach, 90 + h - fov / 2, fov, javafx.scene.shape.ArcType.ROUND);
        g.setStroke(edge.deriveColor(0, 1, 1, 0.8));
        g.setLineWidth(hl ? 2 : 1.2);
        g.setLineDashes(5, 4);
        for (double side : new double[]{-fov / 2, fov / 2}) {
            double a = Math.toRadians(h + side);
            g.strokeLine(lx, ly, lx - Math.sin(a) * reach, ly - Math.cos(a) * reach);
        }
        g.setLineDashes((double[]) null);

        // the body, turned to face its heading, with the lens at the front
        double bw = 2.6 * k, bh = 1.5 * k;
        g.save();
        g.translate(lx, ly);
        g.rotate(-h);
        g.setFill(Color.web("#111a2e"));
        g.fillRoundRect(-bw / 2, -bh / 2, bw, bh, 4, 4);
        g.setStroke(hl ? HIGHLIGHT : Color.BLACK);
        g.setLineWidth(hl ? 3 : 1.5);
        g.strokeRoundRect(-bw / 2, -bh / 2, bw, bh, 4, 4);
        double lr = 0.45 * k;
        g.setFill(edge);
        g.fillOval(-lr, -bh / 2 - lr * 0.6, 2 * lr, 2 * lr);
        g.restore();

        // label out at the far end of the cone, clear of the robot's other labels
        double ha = Math.toRadians(h);
        double tx = lx - Math.sin(ha) * reach * 0.8, ty = ly - Math.cos(ha) * reach * 0.8;
        String text = "camera \"" + nz(m.name) + "\" · USB\n" + trim(c.heightIn) + " in high"
                + (c.pitchDeg == 0 ? ", level" : ", tilted " + trim(Math.abs(c.pitchDeg)) + "° " + (c.pitchDeg > 0 ? "up" : "down"));
        Font font = Font.font("System", FontWeight.BOLD, 11);
        javafx.scene.text.Text probe = new javafx.scene.text.Text(text);
        probe.setFont(font);
        double tw = probe.getLayoutBounds().getWidth() + 10, th = probe.getLayoutBounds().getHeight() + 6;
        double boxLeft = tx - tw / 2;
        g.setFill(Color.web("#0b1020", 0.85));
        g.fillRoundRect(boxLeft, ty - th / 2, tw, th, 8, 8);
        if (hl) { g.setStroke(HIGHLIGHT); g.setLineWidth(1.5); g.strokeRoundRect(boxLeft, ty - th / 2, tw, th, 8, 8); }
        g.setFill(CAMERA);
        g.setFont(font);
        g.setTextBaseline(VPos.CENTER);
        g.setTextAlign(TextAlignment.LEFT);
        g.fillText(text, boxLeft + 5, ty);
        g.setTextAlign(TextAlignment.CENTER);
    }

    private static double clamp(double v, double limit) {
        return Math.max(-limit, Math.min(limit, v));
    }

    /** A camera icon: a body with a lens. */
    private static void cameraIcon(GraphicsContext g, double x, double y) {
        g.setFill(CAMERA);
        g.fillRoundRect(x - 11, y - 7, 22, 14, 4, 4);
        g.fillRect(x - 4, y - 10, 8, 4);
        g.setFill(BACKGROUND);
        g.fillOval(x - 5, y - 5, 10, 10);
        g.setFill(CAMERA);
        g.fillOval(x - 2.5, y - 2.5, 5, 5);
    }

    /** A turret from above: a disc with a barrel. */
    private static void turretIcon(GraphicsContext g, double x, double y) {
        g.setFill(Color.web("#b794f6"));
        g.fillOval(x - 9, y - 9, 18, 18);
        g.setStroke(Color.web("#b794f6"));
        g.setLineWidth(4);
        g.setLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
        g.strokeLine(x, y, x + 9, y - 9);
        g.setLineCap(javafx.scene.shape.StrokeLineCap.SQUARE);
        g.setFill(BACKGROUND);
        g.fillOval(x - 3, y - 3, 6, 6);
    }

    /** A short LED strip: five dots alternating the Blinkin's Color 1 and Color 2. */
    private static void ledIcon(GraphicsContext g, RobotProfile.Led led, double x, double y) {
        Color c1 = safeColor(led.color1), c2 = safeColor(led.color2);
        g.setFill(Color.web("#0b1222"));
        g.fillRoundRect(x - 14, y - 5, 28, 10, 6, 6);
        for (int k = 0; k < 5; k++) {
            g.setFill(k % 2 == 0 ? c1 : c2);
            g.fillOval(x - 12 + k * 5.5, y - 2.5, 5, 5);
        }
    }

    private static void icon(GraphicsContext g, String type, double x, double y) {
        g.setLineWidth(2);
        switch (type) {
            case "motor" -> {
                g.setFill(Color.web("#ff8a3d"));
                g.fillOval(x - 11, y - 11, 22, 22);
                g.setFill(BACKGROUND);
                g.setFont(Font.font("System", FontWeight.BOLD, 11));
                g.setTextAlign(TextAlignment.CENTER);
                g.setTextBaseline(VPos.CENTER);
                g.fillText("M", x, y);
                g.setTextAlign(TextAlignment.LEFT);
                g.setTextBaseline(VPos.TOP);
            }
            case "flywheel" -> {
                g.setStroke(Color.web("#ff8a3d"));
                g.strokeOval(x - 11, y - 11, 22, 22);
                g.strokeOval(x - 4, y - 4, 8, 8);
                for (int k = 0; k < 3; k++) {
                    double a = k * 2 * Math.PI / 3;
                    g.strokeLine(x + 4 * Math.cos(a), y + 4 * Math.sin(a), x + 11 * Math.cos(a), y + 11 * Math.sin(a));
                }
            }
            case "servo" -> {
                g.setFill(Color.web("#3ddc97"));
                g.fillRoundRect(x - 10, y - 8, 20, 16, 4, 4);
                g.setStroke(BACKGROUND);
                g.strokeLine(x, y, x + 7, y - 5);
            }
            case "crservo" -> {
                g.setStroke(Color.web("#ffd23f"));
                g.strokeArc(x - 10, y - 10, 20, 20, 30, 300, javafx.scene.shape.ArcType.OPEN);
                g.setFill(Color.web("#ffd23f"));
                g.fillPolygon(new double[]{x + 9, x + 13, x + 4}, new double[]{y - 9, y - 1, y - 3}, 3);
            }
            default -> {
                g.setFill(Color.web("#f05bb5"));
                g.fillOval(x - 6, y - 6, 12, 12);
            }
        }
    }

    static String describe(RobotProfile.Mechanism m) {
        return switch (nz(m.type)) {
            case "motor" -> {
                try {
                    MotorInfo info = MotorInfo.of(m.motorType);
                    yield String.format("motor · %.0f RPM · %s ticks/rev", info.simMaxRpm(), trim(info.ticksPerRev()));
                } catch (RuntimeException e) {
                    yield "motor · pick a motor model";
                }
            }
            case "flywheel" -> {
                try {
                    MotorInfo info = MotorInfo.of(m.motorType);
                    RobotProfile.Flywheel f = m.flywheel == null ? new RobotProfile.Flywheel() : m.flywheel;
                    yield String.format("flywheel · %.0f RPM · %s mm", info.simMaxRpm(), trim(f.wheelDiameterMm));
                } catch (RuntimeException e) {
                    yield "flywheel · pick a motor model";
                }
            }
            case "servo" -> "servo · holds a position 0..1";
            case "led" -> "Blinkin LED driver";
            case "camera" -> {
                RobotProfile.Camera c = m.camera == null ? new RobotProfile.Camera() : m.camera;
                yield String.format("camera · %s · %s° view · USB%s", c.model == null ? "USB webcam" : c.model, trim(c.fovDeg),
                        c.turret == null ? "" : " · on " + c.turret);
            }
            case "turret" -> {
                RobotProfile.Turret t = m.turret == null ? new RobotProfile.Turret() : m.turret;
                yield String.format("turret · %s:1 · stops %s° / %s°", trim(t.gearRatio), trim(t.minAngleDeg), trim(t.maxAngleDeg));
            }
            case "crservo" -> "CR servo · spins, "
                    + (m.maxDegreesPerSecond == null ? 360 : Math.round(m.maxDegreesPerSecond)) + " °/s max";
            default -> "unknown type";
        };
    }

    private static String trim(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    private static Color safeColor(String c) {
        try {
            return Color.web(c);
        } catch (RuntimeException e) {
            return Color.web("#ffd23f");
        }
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
