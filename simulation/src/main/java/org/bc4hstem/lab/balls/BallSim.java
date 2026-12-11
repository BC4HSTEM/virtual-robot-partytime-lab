package org.bc4hstem.lab.balls;

import com.qualcomm.robotcore.hardware.DcMotorSimple;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Ellipse;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import org.bc4hstem.lab.mechanisms.LabTelemetry;
import org.bc4hstem.lab.mechanisms.flywheel.FlywheelModel;
import org.bc4hstem.lab.mechanisms.flywheel.FlywheelMotor;
import org.bc4hstem.lab.mechanisms.servo.LabServo;
import org.bc4hstem.lab.profile.RobotProfile;
import org.dyn4j.collision.CategoryFilter;
import org.dyn4j.dynamics.Body;
import org.dyn4j.dynamics.BodyFixture;
import org.dyn4j.geometry.MassType;
import org.dyn4j.world.World;
import virtual_robot.controller.Filters;
import virtual_robot.controller.VirtualField;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleSupplier;

/**
 * Game pieces in the simulator: balls on the field that the robot can push and pick up, balls inside
 * the robot ({@link BallPath}), and balls in the air ({@link Flight}).
 *
 * <p>Threads: {@link #step} runs on the simulator's physics thread (it's the only one that changes the
 * physics world); {@link #updateDisplay} runs on the JavaFX thread and only reads a snapshot.
 */
public final class BallSim {

    /** Collision category for field balls: they hit walls, the robot and each other. */
    public static final long BALL_CATEGORY = 4096;
    private static final CategoryFilter BALL_FILTER = new CategoryFilter(BALL_CATEGORY, Filters.MASK_ALL);

    private static final double M_PER_IN = 0.0254;
    private static final double HALF_FIELD_M = VirtualField.HALF_FIELD_WIDTH_METERS;
    private static final double EJECT_INTERVAL_S = 0.4;

    private final World<Body> world;
    private final FieldSetup field;
    private final RobotProfile.Balls cfg;     // null: robot has no ball path, balls just get pushed around
    private final BallPath path;
    private final double radiusM, massKg;
    private final String ballName;

    private final DoubleSupplier intakePower;  // logical power, or null
    private final LabServo gate;
    private final FlywheelMotor launcher;
    private double feederDegrees;              // since the last step

    private final List<Body> fieldBalls = new ArrayList<>();
    private final List<Flight> flights = new ArrayList<>();
    private final Map<Flight, double[]> launchedFrom = new IdentityHashMap<>();
    private boolean resetPending = true;
    private double ejectTimer;
    private int shots;
    private boolean gateHintShown;

    // snapshot for the display: {x, y, z} metres per ball
    private volatile double[][] fieldSnapshot = new double[0][];
    private volatile double[][] airSnapshot = new double[0][];
    private volatile String loadText = "";
    private final List<Circle> fieldNodes = new ArrayList<>();
    private final List<Node[]> airNodes = new ArrayList<>();
    private Text loadLabel;

    public BallSim(World<Body> world, FieldSetup field, RobotProfile.Balls cfg,
                   DoubleSupplier intakePower, LabServo gate, FlywheelMotor launcher) {
        this.world = world;
        this.field = field;
        this.cfg = cfg;
        this.path = cfg == null ? null : new BallPath(cfg.capacity, cfg.degreesPerBall);
        this.radiusM = field.ballDiameterIn / 2 * M_PER_IN;
        this.massKg = field.ballMassG / 1000;
        this.ballName = field.ballName;
        this.intakePower = intakePower;
        this.gate = gate;
        this.launcher = launcher;
        LabTelemetry.put("sim " + ballName + " held", () -> path == null ? 0 : path.count());
        LabTelemetry.put("sim " + ballName + " shots", () -> shots);
        resetToStart();
    }

    public int held() { return path == null ? 0 : path.count(); }

    public int onField() { return fieldBalls.size(); }

    public int inAir() { return flights.size(); }

    /** The feeder turned this many degrees (positive = feeding). Called by the robot every step. */
    public void addFeederDegrees(double degrees) { feederDegrees += degrees; }

    /** Next INIT puts every ball back where it started. */
    public synchronized void resetAtNextStep() { resetPending = true; }

    /**
     * One physics step.
     *
     * @param robotX,robotY robot center, metres (simulator frame)
     * @param heading        simulator heading (0 = facing up the screen)
     * @param halfSizeM      half the robot's width
     */
    public synchronized void step(double millis, double robotX, double robotY, double heading,
                                  double robotVx, double robotVy, double halfSizeM) {
        double dt = millis / 1000;
        if (resetPending) resetToStart();

        if (path != null) {
            intake(dt, robotX, robotY, heading, halfSizeM);
            boolean open = gateOpen();
            int delivered = path.feed(feederDegrees, open);
            if (!open && feederDegrees > 0 && path.count() > 0 && !gateHintShown) {
                gateHintShown = true;
                System.out.printf("Partytime lab: the feeder is turning but the gate (%s) is closed, so no %s reaches the launcher%n", cfg.gate, ballName);
            }
            if (open) gateHintShown = false;
            for (int i = 0; i < delivered; i++) launch(robotX, robotY, heading, robotVx, robotVy, halfSizeM);
        }
        feederDegrees = 0;

        for (int i = flights.size() - 1; i >= 0; i--) {
            Flight f = flights.get(i);
            f.step(dt);
            if (f.landed()) {
                flights.remove(i);
                landed(f);
            }
        }
        snapshot(robotX, robotY);
    }

    private boolean gateOpen() {
        if (gate == null) return true;
        double p = gate.actualPosition();
        if (Double.isNaN(p)) return true;      // never commanded: the lab assumes it isn't blocking
        return cfg.gateOpenAbove != null ? p > cfg.gateOpenAbove : p < cfg.gateOpenBelow;
    }

    private void intake(double dt, double rx, double ry, double heading, double half) {
        double power = intakePower == null ? 0 : intakePower.getAsDouble();
        double[] dir = side(cfg.intakeSide, heading);
        if (power > 0.2 && !path.full()) {
            double reach = half + radiusM + 1.0 * M_PER_IN;
            for (int i = fieldBalls.size() - 1; i >= 0 && !path.full(); i--) {
                Body b = fieldBalls.get(i);
                double dx = b.getTransform().getTranslationX() - rx, dy = b.getTransform().getTranslationY() - ry;
                double along = dx * dir[0] + dy * dir[1];
                double across = -dx * dir[1] + dy * dir[0];
                if (along >= half - 0.5 * M_PER_IN && along <= reach && Math.abs(across) <= cfg.intakeWidthIn / 2 * M_PER_IN) {
                    world.removeBody(b);
                    fieldBalls.remove(i);
                    path.take();
                    System.out.printf("Partytime lab: picked up a %s (%d/%d held)%n", ballName, path.count(), path.capacity());
                }
            }
        }
        ejectTimer = Math.max(0, ejectTimer - dt);
        if (power < -0.2 && ejectTimer == 0 && path.give()) {
            ejectTimer = EJECT_INTERVAL_S;
            double d = half + radiusM + 0.5 * M_PER_IN;
            Body b = addFieldBall(rx + dir[0] * d, ry + dir[1] * d);
            b.setLinearVelocity(dir[0] * 1.0, dir[1] * 1.0);
            System.out.printf("Partytime lab: intake spat out a %s (%d/%d held)%n", ballName, path.count(), path.capacity());
        }
    }

    private void launch(double rx, double ry, double heading, double rvx, double rvy, double half) {
        FlywheelModel.Shot shot = launcher == null ? null : launcher.shoot();
        double speed = shot == null ? 0.5 : shot.exitSpeedMps();
        double[] dir = side(cfg.launchSide, heading);
        double x = rx + dir[0] * (half + radiusM), y = ry + dir[1] * (half + radiusM);
        Flight f = new Flight(x, y, Math.max(radiusM, cfg.launchHeightIn * M_PER_IN), speed, Math.atan2(dir[1], dir[0]),
                Math.toRadians(cfg.launchAngleDeg), rvx, rvy, radiusM, massKg);
        flights.add(f);
        launchedFrom.put(f, new double[]{x, y});
        shots++;
    }

    private void landed(Flight f) {
        double[] from = launchedFrom.remove(f);
        double distanceIn = Math.hypot(f.x - from[0], f.y - from[1]) / M_PER_IN;
        boolean inField = Math.abs(f.x) < HALF_FIELD_M - radiusM && Math.abs(f.y) < HALF_FIELD_M - radiusM;
        System.out.printf("Partytime lab: %s landed %s (%.0f, %.0f) Pedro in: %.0f in away, %.2f s in the air, highest %.0f in%n",
                ballName, inField ? "at" : "outside the field near", f.x / M_PER_IN + 72, f.y / M_PER_IN + 72,
                distanceIn, f.seconds(), f.peakHeight() / M_PER_IN);
        if (inField) {
            Body b = addFieldBall(f.x, f.y);
            b.setLinearVelocity(f.vx * 0.3, f.vy * 0.3);   // a soft ball doesn't bounce or roll far
        }
    }

    /** Unit vector pointing out of the given side of the robot, in field coordinates. */
    static double[] side(String side, double heading) {
        double fx = -Math.sin(heading), fy = Math.cos(heading);   // forward: heading 0 faces up the screen
        return switch (side == null ? "front" : side) {
            case "back" -> new double[]{-fx, -fy};
            case "left" -> new double[]{-fy, fx};
            case "right" -> new double[]{fy, -fx};
            default -> new double[]{fx, fy};
        };
    }

    private void resetToStart() {
        resetPending = false;
        for (Body b : fieldBalls) if (world.containsBody(b)) world.removeBody(b);
        fieldBalls.clear();
        flights.clear();
        launchedFrom.clear();
        for (FieldSetup.Spot s : field.balls) addFieldBall((s.x - 72) * M_PER_IN, (s.y - 72) * M_PER_IN);
        if (path != null) path.reset(cfg.preload);
        shots = 0;
        ejectTimer = 0;
        feederDegrees = 0;
        snapshot(Double.NaN, Double.NaN);
    }

    private Body addFieldBall(double x, double y) {
        Body b = new Body();
        BodyFixture fixture = b.addFixture(new org.dyn4j.geometry.Circle(radiusM));
        fixture.setDensity(massKg / (Math.PI * radiusM * radiusM));
        fixture.setFriction(0.4);
        fixture.setRestitution(0.2);
        fixture.setFilter(BALL_FILTER);
        b.setMass(MassType.NORMAL);
        b.setLinearDamping(4);    // rolling resistance on foam tiles
        b.setAngularDamping(4);
        b.translate(x, y);
        world.addBody(b);
        fieldBalls.add(b);
        return b;
    }

    private void snapshot(double robotX, double robotY) {
        double[][] onField = new double[fieldBalls.size()][];
        for (int i = 0; i < onField.length; i++) {
            Body b = fieldBalls.get(i);
            onField[i] = new double[]{b.getTransform().getTranslationX(), b.getTransform().getTranslationY(), 0};
        }
        double[][] air = new double[flights.size()][];
        for (int i = 0; i < air.length; i++) air[i] = new double[]{flights.get(i).x, flights.get(i).y, flights.get(i).z};
        fieldSnapshot = onField;
        airSnapshot = air;
        loadText = path == null ? "" : ballName + " " + path.count() + "/" + path.capacity();
    }

    // ---- display (JavaFX thread) ---------------------------------------------------------------------

    /** Draws the balls. {@code robotX/Y} are the robot's center in pixels on the field pane, for the load label. */
    public void updateDisplay(Pane fieldPane, double robotPixelX, double robotPixelY) {
        Color color = Color.web(field.ballColor);
        double rPx = radiusM * VirtualField.PIXELS_PER_METER;
        double[][] onField = fieldSnapshot, air = airSnapshot;

        while (fieldNodes.size() < onField.length) {
            Circle c = new Circle(rPx, color);
            c.setStroke(color.darker().darker());
            c.setStrokeWidth(1);
            fieldNodes.add(c);
            fieldPane.getChildren().add(Math.min(1, fieldPane.getChildren().size()), c);   // above the field picture, under the robot
        }
        for (int i = 0; i < fieldNodes.size(); i++) {
            Circle c = fieldNodes.get(i);
            c.setVisible(i < onField.length);
            if (i < onField.length) { c.setCenterX(px(onField[i][0])); c.setCenterY(py(onField[i][1])); }
        }

        while (airNodes.size() < air.length) {
            Ellipse shadow = new Ellipse(rPx, rPx * 0.8);
            shadow.setFill(Color.rgb(0, 0, 0, 0.3));
            Circle ball = new Circle(rPx, color);
            ball.setStroke(Color.WHITE);
            ball.setStrokeWidth(1.5);
            airNodes.add(new Node[]{shadow, ball});
            fieldPane.getChildren().addAll(shadow, ball);
        }
        for (int i = 0; i < airNodes.size(); i++) {
            Ellipse shadow = (Ellipse) airNodes.get(i)[0];
            Circle ball = (Circle) airNodes.get(i)[1];
            boolean show = i < air.length;
            shadow.setVisible(show);
            ball.setVisible(show);
            if (!show) continue;
            double zIn = air[i][2] / M_PER_IN;
            shadow.setCenterX(px(air[i][0]));
            shadow.setCenterY(py(air[i][1]));
            // higher = drawn bigger and offset from its shadow, so you can see the arc
            ball.setRadius(rPx * (1 + zIn / 40));
            ball.setCenterX(px(air[i][0]));
            ball.setCenterY(py(air[i][1]) - zIn * VirtualField.PIXELS_PER_INCH * 0.35);
            ball.toFront();
        }

        if (path != null) {
            if (loadLabel == null) {
                loadLabel = new Text();
                loadLabel.setFont(Font.font("System", FontWeight.BOLD, 12));
                loadLabel.setFill(Color.WHITE);
                loadLabel.setStroke(Color.BLACK);
                loadLabel.setStrokeWidth(0.4);
                fieldPane.getChildren().add(loadLabel);
            }
            loadLabel.setText(loadText);
            loadLabel.setX(robotPixelX - loadLabel.getLayoutBounds().getWidth() / 2);
            double above = robotPixelY - VirtualField.FIELD_WIDTH / 16 - 8;
            loadLabel.setY(above > 14 ? above : robotPixelY + VirtualField.FIELD_WIDTH / 16 + 16);   // below the robot at the top edge
            loadLabel.toFront();
        }
    }

    private static double px(double xM) { return VirtualField.HALF_FIELD_WIDTH + xM * VirtualField.PIXELS_PER_METER; }

    private static double py(double yM) { return VirtualField.HALF_FIELD_WIDTH - yM * VirtualField.PIXELS_PER_METER; }

    /** Logical (code-direction) power of a motor or CR servo. */
    public static DoubleSupplier powerOf(DcMotorSimple device) {
        return device::getPower;
    }
}
