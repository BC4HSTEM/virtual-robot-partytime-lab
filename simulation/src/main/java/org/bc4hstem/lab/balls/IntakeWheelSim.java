package org.bc4hstem.lab.balls;

import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.StrokeLineCap;
import org.bc4hstem.lab.mechanisms.LabTelemetry;
import virtual_robot.controller.VirtualField;

import java.util.ArrayList;
import java.util.List;

/**
 * Two CR servo wheels at the ends of the intake, so students can see which way each one turns.
 *
 * <p>The robot reports how far each servo really turned, with {@code setDirection} applied as on the real robot.
 * The simulator assumes the usual mirror mount: the left wheel pulls pieces in when it turns forward, the right
 * one when it turns backward. So with the same power on both, the right one needs {@code setDirection(REVERSE)}.
 *
 * <p>Each wheel is drawn turning the way it would on the robot, seen from above: green pulling in, red pushing
 * out, grey stopped. When the wheels fight, or both push out while the intake motor pulls in, the console says
 * which one to look at.
 *
 * <p>Threads: {@link #addDegrees} and {@link #step} run on the physics thread; {@link #draw} on the JavaFX thread
 * reads a snapshot.
 */
final class IntakeWheelSim {

    private static final Color IN = Color.web("#3ddc97"), OUT = Color.web("#f05b5b"), STOPPED = Color.web("#9aa3b2"),
            HUB = Color.web("#1f2937");
    /** Turning slower than this (degrees per second) counts as stopped. */
    private static final double MOVING = 5;
    /** How long a mistake must last before the console mentions it, seconds. */
    private static final double HINT_AFTER_S = 0.3;
    private static final double WHEEL_RADIUS_IN = 1.2;
    private static final int SPOKES = 3;

    private final String[] names;
    private final double[] inwardDeg = new double[2];   // turning toward "pull in" since the last step
    private final double[] angleDeg = new double[2];    // total, for drawing
    private final int[] dir = new int[2];               // 1 pulling in, -1 pushing out, 0 stopped
    private double fightS, bothOutS;
    private boolean fightHintShown, bothOutHintShown;
    private volatile double[] snapshot = new double[4];  // {leftAngle, leftDir, rightAngle, rightDir}

    private Circle[] rims;
    private final List<Line> spokes = new ArrayList<>();

    IntakeWheelSim(String left, String right) {
        names = new String[]{left, right};
        LabTelemetry.put("sim intake " + left + " (1 in, -1 out)", () -> dir[0]);
        LabTelemetry.put("sim intake " + right + " (1 in, -1 out)", () -> dir[1]);
    }

    /** The wheel really turned this far, with its direction setting applied (positive = forward). */
    synchronized void addDegrees(boolean left, double degrees) {
        int w = left ? 0 : 1;
        double inward = left ? degrees : -degrees;   // mirror mount: the right wheel pulls in turning backward
        inwardDeg[w] += inward;
        angleDeg[w] += inward;
    }

    /** 1 pulling in, -1 pushing out, 0 stopped (as of the last step). For tests. */
    synchronized int direction(boolean left) { return dir[left ? 0 : 1]; }

    /** One physics step. {@code intakePower} is the intake motor's power (0 if the robot has none). */
    synchronized void step(double dt, double intakePower) {
        for (int w = 0; w < 2; w++) {
            double rate = dt > 0 ? inwardDeg[w] / dt : 0;
            dir[w] = rate > MOVING ? 1 : rate < -MOVING ? -1 : 0;
            inwardDeg[w] = 0;
        }

        boolean fighting = dir[0] != 0 && dir[1] != 0 && dir[0] != dir[1];
        fightS = fighting ? fightS + dt : 0;
        if (fighting && fightS >= HINT_AFTER_S && !fightHintShown) {
            fightHintShown = true;
            int in = dir[0] > 0 ? 0 : 1;
            System.out.printf("Partytime lab: the intake wheels fight: %s pulls in but %s pushes out, so a piece would just spin. "
                            + "With the same power on both, the right wheel (%s) needs setDirection(REVERSE) and the left one (%s) doesn't%n",
                    names[in], names[1 - in], names[1], names[0]);
        }
        if (dir[0] != 0 && dir[0] == dir[1]) fightHintShown = false;

        boolean bothOut = dir[0] < 0 && dir[1] < 0 && intakePower > 0.2;
        bothOutS = bothOut ? bothOutS + dt : 0;
        if (bothOut && bothOutS >= HINT_AFTER_S && !bothOutHintShown) {
            bothOutHintShown = true;
            System.out.printf("Partytime lab: the intake motor pulls in but both intake wheels (%s, %s) push out. "
                    + "Check their power and setDirection: the right wheel needs REVERSE, the left one doesn't%n", names[0], names[1]);
        }
        if (dir[0] > 0 && dir[1] > 0) bothOutHintShown = false;

        snapshot = new double[]{angleDeg[0], dir[0], angleDeg[1], dir[1]};
    }

    /**
     * Draws both wheels at the ends of the intake.
     *
     * @param cx,cy   robot center, pixels on the field pane
     * @param halfPx  half the robot's width, pixels
     * @param heading simulator heading (0 = facing up the screen)
     */
    void draw(Pane fieldPane, double cx, double cy, double halfPx, double heading, String intakeSide, double intakeWidthIn) {
        double[] s = snapshot;
        double r = WHEEL_RADIUS_IN * VirtualField.PIXELS_PER_INCH;
        if (rims == null) {
            rims = new Circle[2];
            for (int w = 0; w < 2; w++) {
                rims[w] = new Circle(r, HUB);
                rims[w].setStrokeWidth(2);
                fieldPane.getChildren().add(rims[w]);
                for (int k = 0; k < SPOKES; k++) {
                    Line spoke = new Line();
                    spoke.setStrokeWidth(1.5);
                    spoke.setStrokeLineCap(StrokeLineCap.ROUND);
                    spokes.add(spoke);
                    fieldPane.getChildren().add(spoke);
                }
            }
        }
        // field frame (y up): d points out of the intake, along points toward the "left" end
        double[] d = BallSim.side(intakeSide, heading);
        boolean frontOrBack = "front".equals(intakeSide) || "back".equals(intakeSide) || intakeSide == null;
        double[] along = BallSim.side(frontOrBack ? "left" : "front", heading);
        double edge = halfPx - 3, w = intakeWidthIn / 2 * VirtualField.PIXELS_PER_INCH;
        for (int i = 0; i < 2; i++) {
            double sign = i == 0 ? 1 : -1;
            double wx = d[0] * edge + along[0] * w * sign, wy = d[1] * edge + along[1] * w * sign;   // from the robot center
            // Which way this wheel spins (counter-clockwise from above = +1) when it pulls in: its inner edge, toward the
            // middle of the intake, must move into the robot.
            double rx = -along[0] * sign, ry = -along[1] * sign;     // center to inner edge
            double inSpin = Math.signum(-ry * -d[0] + rx * -d[1]);   // (perp of r) · (-d), perp(x, y) = (-y, x)
            double a = Math.toRadians(inSpin * s[i * 2]);
            Color color = s[i * 2 + 1] > 0 ? IN : s[i * 2 + 1] < 0 ? OUT : STOPPED;

            double px = cx + wx, py = cy - wy;
            rims[i].setCenterX(px);
            rims[i].setCenterY(py);
            rims[i].setRadius(r);
            rims[i].setStroke(color);
            rims[i].toFront();
            for (int k = 0; k < SPOKES; k++) {
                double sa = a + k * 2 * Math.PI / SPOKES;
                Line spoke = spokes.get(i * SPOKES + k);
                spoke.setStartX(px);
                spoke.setStartY(py);
                spoke.setEndX(px + Math.cos(sa) * r * 0.85);
                spoke.setEndY(py - Math.sin(sa) * r * 0.85);   // screen y points down
                spoke.setStroke(color);
                spoke.toFront();
            }
        }
    }
}
