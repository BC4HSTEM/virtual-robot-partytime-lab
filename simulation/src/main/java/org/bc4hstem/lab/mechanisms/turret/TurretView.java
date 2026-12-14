package org.bc4hstem.lab.mechanisms.turret;

import javafx.scene.Group;
import javafx.scene.paint.Color;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.transform.Rotate;

/**
 * A turret drawn on the simulated robot: a disc at its pivot and a barrel with an arrowhead that turns
 * with the turret's angle. The barrel is grey when still, orange while turning and red against a hard
 * stop. A faint arc shows how far it can turn, and (when no launcher draws its own aim) a faint dashed
 * line shows where it points.
 *
 * <p>Drawn in the robot's own picture (the chassis drawing's 75 × 75 units, front at the top), so it
 * moves and turns with the robot by itself. Call {@link #draw} on the JavaFX thread.
 */
public final class TurretView {
    /** The chassis drawing is 75 units for the robot's 18 inches. */
    private static final double UNITS_PER_IN = 75.0 / 18.0;
    /** Turret disc radius and barrel length, inches (the ball overlay lines up with these). */
    public static final double DISC_IN = 3.6, BARREL_IN = 6.5;
    private static final double AIM_IN = 36;

    private static final Color IDLE = Color.web("#9aa3b2"), TURNING = Color.web("#ff8a3d"),
            STOPPED = Color.web("#f05b5b"), DARK = Color.web("#111a2e");

    private final TurretModel model;
    private final boolean showAim;
    private final Rotate turn = new Rotate(0, 0, 0);
    private Line barrel, aim;
    private Polygon tip;
    private double lastAngle = Double.NaN;

    /** @param showAim draw a faint aim line (off when the launcher already draws one) */
    public TurretView(TurretModel model, boolean showAim) {
        this.model = model;
        this.showAim = showAim;
    }

    /** Adds the turret to the robot's drawing. */
    public void attach(Group layer) {
        // Robot frame → drawing: forward is up (-y), left is -x.
        double px = 37.5 - model.offsetYIn() * UNITS_PER_IN, py = 37.5 - model.offsetXIn() * UNITS_PER_IN;
        Group turret = new Group();
        turret.setTranslateX(px);
        turret.setTranslateY(py);

        double span = model.maxAngleDeg() - model.minAngleDeg();
        if (span < 360) {
            // JavaFX arcs: 0° = +x (right), counter-clockwise positive. The robot's "straight ahead" is up (90°).
            Arc range = new Arc(0, 0, DISC_IN * UNITS_PER_IN * 1.45, DISC_IN * UNITS_PER_IN * 1.45,
                    90 + model.minAngleDeg(), span);
            range.setType(ArcType.OPEN);
            range.setFill(Color.TRANSPARENT);
            range.setStroke(Color.rgb(255, 255, 255, 0.35));
            range.setStrokeWidth(1);
            range.getStrokeDashArray().setAll(2.0, 2.0);
            turret.getChildren().add(range);
        }

        Group turning = new Group();
        turning.getTransforms().add(turn);
        double r = DISC_IN * UNITS_PER_IN, len = BARREL_IN * UNITS_PER_IN;
        if (showAim) {
            aim = new Line(0, -len, 0, -AIM_IN * UNITS_PER_IN);
            aim.setStroke(Color.rgb(255, 255, 255, 0.45));
            aim.setStrokeWidth(1);
            aim.getStrokeDashArray().setAll(4.0, 4.0);
            turning.getChildren().add(aim);
        }
        Circle disc = new Circle(0, 0, r, Color.web("#2a3958"));
        disc.setStroke(Color.BLACK);
        disc.setStrokeWidth(1.2);
        barrel = new Line(0, 0, 0, -len + 3);
        barrel.setStrokeWidth(4.5);
        barrel.setStrokeLineCap(StrokeLineCap.ROUND);
        Line outline = new Line(0, 0, 0, -len + 3);   // dark edge keeps the barrel visible on any chassis color
        outline.setStrokeWidth(6.5);
        outline.setStroke(DARK);
        outline.setStrokeLineCap(StrokeLineCap.ROUND);
        tip = new Polygon(0, -len - 2, -4, -len + 4, 4, -len + 4);
        tip.setStroke(DARK);
        tip.setStrokeWidth(0.8);
        Circle hub = new Circle(0, 0, 2.2, DARK);
        turning.getChildren().addAll(disc, outline, barrel, tip, hub);
        turret.getChildren().add(turning);
        layer.getChildren().add(turret);
        draw(model.startAngleDeg(), false);
    }

    /** Shows the turret at this angle (counter-clockwise positive). */
    public void draw(double angleDeg, boolean atStop) {
        if (barrel == null) return;
        boolean moving = !Double.isNaN(lastAngle) && Math.abs(angleDeg - lastAngle) > 0.05;
        lastAngle = angleDeg;
        turn.setAngle(-angleDeg);   // JavaFX turns clockwise on screen for positive angles
        Color c = atStop ? STOPPED : moving ? TURNING : IDLE;
        barrel.setStroke(c);
        tip.setFill(c);
    }
}
