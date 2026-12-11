package org.bc4hstem.lab.workbench;

import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;
import org.bc4hstem.lab.mechanisms.flywheel.FlywheelModel;
import org.bc4hstem.lab.profile.RobotProfile;

import java.util.ArrayList;
import java.util.List;

/**
 * "What will my launcher do?" Runs the flywheel model for 3 seconds (spin up to a target, one shot at
 * 2 s) and draws wheel speed over time. Redrawn on every edit, so changing the wheel mass, gearing or
 * battery shows its effect immediately.
 */
final class FlywheelPlot {

    static final double SECONDS = 3.0, SHOT_AT = 2.0, STEP = 0.005;

    private static final Color SURFACE = Color.web("#ffffff");
    private static final Color SERIES = Color.web("#257de0");
    private static final Color INK = Color.web("#0b0b0b");
    private static final Color INK_2 = Color.web("#666666");
    private static final Color GRID = Color.web("#e7e7e7");
    private static final Color AXIS = Color.web("#c2c2c2");

    /** The result of one run. */
    record Run(String name, double target, double top, double[] t, double[] speed, FlywheelModel.Shot shot,
               double reachedAt, double recoveredAt, double peakAmps, double timeConstant, double flightInches, double launchAngle) {

        /** Plain-language summary under the plot. */
        String facts() {
            List<String> s = new ArrayList<>();
            s.add(Double.isNaN(reachedAt)
                    ? String.format("Never reaches %.0f ticks/s: top speed on this battery is about %.0f.", target, top)
                    : String.format("Reaches %.0f ticks/s in %.2f s.", target, reachedAt));
            if (shot != null) {
                s.add(String.format("A shot drops it %.0f%% (to %.0f) and the ball leaves at about %.1f m/s%s.",
                        shot.dropFraction() * 100, shot.ticksPerSecondAfter(), shot.exitSpeedMps(),
                        Double.isNaN(recoveredAt) ? "; it hasn't recovered 1 s later"
                                : String.format("; back to speed in %.2f s", recoveredAt - SHOT_AT)));
            }
            if (!Double.isNaN(flightInches)) {
                s.add(String.format("Launched at %.0f° from the robot, the ball lands about %.0f in away (with air drag, flat floor).", launchAngle, flightInches));
            }
            s.add(String.format("Top speed %.0f ticks/s · spin-up time constant %.2f s · peak current %.1f A.", top, timeConstant, peakAmps));
            return String.join("\n", s);
        }
    }

    static Run simulate(RobotProfile.Mechanism m, double batteryVolts, double target, RobotProfile.Balls balls) {
        FlywheelModel f = FlywheelModel.fromProfile(m, batteryVolts);
        double ballKg = (m.flywheel == null ? new RobotProfile.Flywheel() : m.flywheel).ballMassG / 1000;
        int n = (int) Math.round(SECONDS / STEP) + 1;
        double[] t = new double[n], v = new double[n];
        double reached = Double.NaN, recovered = Double.NaN, peak = 0;
        FlywheelModel.Shot shot = null;
        f.setVelocity(target);
        for (int i = 0; i < n; i++) {
            double now = i * STEP;
            if (shot == null && now >= SHOT_AT - 1e-9) shot = f.shoot(ballKg);
            t[i] = now;
            v[i] = f.ticksPerSecond();
            boolean close = Math.abs(v[i] - target) <= target * 0.02;
            if (shot == null && Double.isNaN(reached) && close) reached = now;
            if (shot != null && now > SHOT_AT && Double.isNaN(recovered) && close) recovered = now;
            f.step(STEP);
            peak = Math.max(peak, Math.abs(f.currentAmps()));
        }
        // how far the shot at 2 s flies: the balls section's angle and height, or the lab defaults
        RobotProfile.Balls b = balls == null ? new RobotProfile.Balls() : balls;
        double flight = Double.NaN;
        if (shot != null && shot.exitSpeedMps() > 0) {
            double radius = 2.5 * 0.0254;
            org.bc4hstem.lab.balls.Flight fl = new org.bc4hstem.lab.balls.Flight(0, 0, Math.max(radius, b.launchHeightIn * 0.0254),
                    shot.exitSpeedMps(), 0, Math.toRadians(b.launchAngleDeg), 0, 0, radius, ballKg);
            flight = fl.predictLanding()[0] / 0.0254;
        }
        return new Run(m.name, target, f.topTicksPerSecond(), t, v, shot, reached, recovered, peak, f.timeConstant(), flight, b.launchAngleDeg);
    }

    static void draw(Canvas canvas, Run run, double hoverX) {
        GraphicsContext g = canvas.getGraphicsContext2D();
        double w = canvas.getWidth(), h = canvas.getHeight();
        g.setFill(SURFACE);
        g.fillRect(0, 0, w, h);
        if (run == null) {
            g.setFill(INK_2);
            g.setFont(Font.font(13));
            g.setTextAlign(TextAlignment.CENTER);
            g.fillText("Add a mechanism of type \"flywheel\" to see how fast it spins up and what a shot does to it.", w / 2, h / 2);
            return;
        }
        double left = 64, right = w - 110, top = 30, bottom = h - 34;
        double yMax = niceMax(Math.max(run.top(), run.target()) * 1.08);
        double xs = (right - left) / SECONDS, ys = (bottom - top) / yMax;

        g.setFont(Font.font(12));
        g.setTextBaseline(VPos.CENTER);
        g.setFill(INK);
        g.setTextAlign(TextAlignment.LEFT);
        g.fillText("Flywheel \"" + run.name() + "\": speed after setVelocity(" + Math.round(run.target()) + "), one shot at 2 s", left, 12);

        // grid + y axis labels
        g.setLineWidth(1);
        double tick = yMax / 4;
        g.setTextAlign(TextAlignment.RIGHT);
        for (int i = 0; i <= 4; i++) {
            double y = bottom - i * tick * ys;
            g.setStroke(i == 0 ? AXIS : GRID);
            g.strokeLine(left, y, right, y);
            g.setFill(INK_2);
            g.fillText(String.format("%.0f", i * tick), left - 6, y);
        }
        g.setTextAlign(TextAlignment.CENTER);
        g.setTextBaseline(VPos.TOP);
        for (int s = 0; s <= SECONDS; s++) g.fillText(s + " s", left + s * xs, bottom + 6);
        g.save();
        g.translate(14, (top + bottom) / 2);
        g.rotate(-90);
        g.setTextBaseline(VPos.CENTER);
        g.fillText("ticks/s", 0, 0);
        g.restore();

        // reference lines: target and top speed, labelled at the right end
        g.setTextAlign(TextAlignment.LEFT);
        g.setTextBaseline(VPos.CENTER);
        reference(g, left, right, bottom - run.target() * ys, "target " + Math.round(run.target()), new double[]{6, 4});
        if (Math.abs(run.top() - run.target()) * ys > 14) reference(g, left, right, bottom - run.top() * ys, "top speed " + Math.round(run.top()), new double[]{2, 3});

        // shot marker
        double sx = left + SHOT_AT * xs;
        g.setStroke(AXIS);
        g.setLineDashes(2, 3);
        g.strokeLine(sx, top, sx, bottom);
        g.setLineDashes();
        g.setFill(INK_2);
        g.setTextAlign(TextAlignment.CENTER);
        g.fillText("shot", sx, top - 8);

        // the speed line
        g.setStroke(SERIES);
        g.setLineWidth(2);
        g.setLineCap(StrokeLineCap.ROUND);
        g.beginPath();
        for (int i = 0; i < run.t().length; i++) {
            double x = left + run.t()[i] * xs, y = bottom - run.speed()[i] * ys;
            if (i == 0) g.moveTo(x, y); else g.lineTo(x, y);
        }
        g.stroke();

        // hover read-out
        if (hoverX >= left && hoverX <= right) {
            int i = (int) Math.round((hoverX - left) / xs / STEP);
            i = Math.max(0, Math.min(run.t().length - 1, i));
            double x = left + run.t()[i] * xs, y = bottom - run.speed()[i] * ys;
            g.setStroke(AXIS);
            g.setLineWidth(1);
            g.strokeLine(x, top, x, bottom);
            g.setFill(SURFACE);
            g.fillOval(x - 6, y - 6, 12, 12);
            g.setFill(SERIES);
            g.fillOval(x - 4, y - 4, 8, 8);
            String label = String.format("%.2f s · %.0f ticks/s", run.t()[i], run.speed()[i]);
            g.setTextAlign(x > right - 140 ? TextAlignment.RIGHT : TextAlignment.LEFT);
            g.setFill(INK);
            g.fillText(label, x + (x > right - 140 ? -10 : 10), Math.max(top + 8, y - 14));
        }
    }

    private static void reference(GraphicsContext g, double left, double right, double y, String label, double[] dashes) {
        g.setStroke(INK_2);
        g.setLineWidth(1);
        g.setLineDashes(dashes);
        g.strokeLine(left, y, right, y);
        g.setLineDashes();
        g.setFill(INK_2);
        g.fillText(label, right + 6, y);
    }

    private static double niceMax(double v) {
        double step = Math.pow(10, Math.floor(Math.log10(v)));
        for (double m : new double[]{1, 2, 2.5, 4, 5, 8, 10}) if (m * step >= v) return m * step;
        return 10 * step;
    }
}
