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
import org.bc4hstem.lab.game.HiveGame;
import org.bc4hstem.lab.game.HiveView;
import org.bc4hstem.lab.mechanisms.LabTelemetry;
import org.bc4hstem.lab.mechanisms.flywheel.FlywheelModel;
import org.bc4hstem.lab.mechanisms.flywheel.FlywheelMotor;
import org.bc4hstem.lab.mechanisms.servo.LabServo;
import org.bc4hstem.lab.mechanisms.turret.TurretModel;
import org.bc4hstem.lab.mechanisms.turret.TurretView;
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
    private final IntakeWheelSim intakeWheels; // null: no CR servo wheels at the intake
    private final LabServo gate;
    private final FlywheelMotor launcher;
    private DoubleSupplier turretAngleDeg;     // null: balls leave from cfg.launchSide
    private double turretForwardM, turretLeftM;
    private double feederDegrees;              // since the last step
    private double feederAngleDeg;             // total turned, for drawing the rotor
    private int feederDir;                     // 1 feeding, -1 backwards, 0 stopped (last step)

    private final HiveGame game;
    private final HiveView hiveView;
    private volatile boolean opModeStarted, opModeAutonomous;
    private volatile boolean opModeLoaded = true;   // the robot says otherwise between STOP and INIT
    private boolean autoJustEnded;             // STOP came after an AUTO had started: a TELEOP INIT carries on
    private HiveGame.RobotPose lastPose;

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
    /**
     * What the robot overlay draws: {x, y, heading, halfSize, wheelFraction, atSpeed, aimX, aimY, intakePower, gate,
     * feederAngleDeg, feederDir, held, progress, launchX, launchY, launchDirX, launchDirY, aimInCell}.
     */
    private volatile double[] robotSnapshot;
    private double aimTimer;
    private double aimX = Double.NaN, aimY = Double.NaN;
    private boolean aimInCell;
    private javafx.scene.shape.Line intakeBar, aimLine;
    private Circle launcherWheel, aimMark, gateDot;
    private Circle feederRim;
    private final List<javafx.scene.shape.Line> feederSpokes = new ArrayList<>();
    private final List<Circle> feederBalls = new ArrayList<>();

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
        this.intakeWheels = cfg == null || cfg.intakeWheels == null ? null
                : new IntakeWheelSim(cfg.intakeWheels.left, cfg.intakeWheels.right);
        this.gate = gate;
        this.launcher = launcher;
        LabTelemetry.put("sim " + ballName + " held", () -> path == null ? 0 : path.count());
        LabTelemetry.put("sim " + ballName + " shots", () -> shots);
        this.game = new HiveGame(field);
        this.hiveView = new HiveView(game);
        resetToStart();
    }

    public int held() { return path == null ? 0 : path.count(); }

    public int onField() { return fieldBalls.size(); }

    public int inAir() { return flights.size(); }

    /** Balls in the air now (for tests). */
    List<Flight> flights() { return flights; }

    /** The goals and the score (an empty game if field.json has no "hives"). */
    public HiveGame game() { return game; }

    /**
     * What the OpMode is doing, set by the robot every step: START pressed (the match clock runs) and whether
     * it is an {@code @Autonomous} (AUTO, 0:30) or not (TELEOP, 2:00).
     */
    public void setOpModeState(boolean started, boolean autonomous) {
        setOpModeState(started, autonomous, true);
    }

    /** As above, plus whether an OpMode is loaded at all (false between STOP and the next INIT). */
    public void setOpModeState(boolean started, boolean autonomous, boolean loaded) {
        opModeStarted = started;
        opModeAutonomous = autonomous;
        opModeLoaded = loaded;
    }

    /** STOP pressed: a period still running ends here and is scored as it stands. */
    public synchronized void stopMatch() {
        autoJustEnded = game.clock().period() == org.bc4hstem.lab.game.MatchClock.Period.AUTO;
        if (lastPose != null) game.stop(lastPose);
    }

    /**
     * A turret aims the launcher: balls leave from its pivot, the way it points, instead of from
     * {@code launchSide}.
     *
     * @param angleDeg        the turret's angle now: 0 = straight ahead, counter-clockwise positive
     * @param offsetForwardIn pivot, inches forward of the robot's center
     * @param offsetLeftIn    pivot, inches left of the robot's center
     */
    public void setTurret(DoubleSupplier angleDeg, double offsetForwardIn, double offsetLeftIn) {
        turretAngleDeg = angleDeg;
        turretForwardM = offsetForwardIn * M_PER_IN;
        turretLeftM = offsetLeftIn * M_PER_IN;
    }

    /**
     * Where a launched ball starts and which way it goes: {x, y, dirX, dirY} (metres, unit vector, field frame).
     * With a turret: from its pivot, the way it points. Without: from the middle of the launch side.
     */
    double[] launchFrom(double rx, double ry, double heading, double half) {
        if (turretAngleDeg == null) {
            double[] dir = side(cfg.launchSide, heading);
            return new double[]{rx + dir[0] * (half + radiusM), ry + dir[1] * (half + radiusM), dir[0], dir[1]};
        }
        double[] fwd = side("front", heading), left = side("left", heading);
        double[] d = TurretModel.robotDirection(turretAngleDeg.getAsDouble());
        return new double[]{rx + fwd[0] * turretForwardM + left[0] * turretLeftM, ry + fwd[1] * turretForwardM + left[1] * turretLeftM,
                d[0] * fwd[0] + d[1] * left[0], d[0] * fwd[1] + d[1] * left[1]};
    }

    /**
     * An intake wheel turned this many degrees, with its {@code setDirection} applied (positive = forward).
     * Called by the robot every step.
     */
    public void addIntakeWheelDegrees(boolean left, double degrees) {
        if (intakeWheels != null) intakeWheels.addDegrees(left, degrees);
    }

    /** Which way an intake wheel turned in the last step: 1 pulling in, -1 pushing out, 0 stopped (for tests). */
    int intakeWheelDirection(boolean left) { return intakeWheels == null ? 0 : intakeWheels.direction(left); }

    /** The feeder turned this many degrees (positive = feeding). Called by the robot every step. */
    public void addFeederDegrees(double degrees) { feederDegrees += degrees; feederAngleDeg += degrees; }

    /**
     * Next INIT puts every ball back where it started, except a TELEOP INIT right after an AUTO: then the
     * match goes on, with the score, the HIVES and every piece where the AUTO left them.
     */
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
        if (resetPending && opModeLoaded) {
            if (autoJustEnded && !opModeAutonomous) carryOnToTeleop();
            else resetToStart();
            autoJustEnded = false;
        }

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
        double feederRate = dt > 0 ? feederDegrees / dt : 0;   // degrees per second
        feederDir = feederRate > 5 ? 1 : feederRate < -5 ? -1 : 0;
        feederDegrees = 0;
        if (intakeWheels != null) intakeWheels.step(dt, intakePower == null ? 0 : intakePower.getAsDouble());

        double[] fwd = side("front", heading);
        lastPose = new HiveGame.RobotPose(robotX / M_PER_IN + 72, robotY / M_PER_IN + 72, fwd[0], fwd[1], halfSizeM / M_PER_IN);
        game.update(dt, opModeStarted, opModeAutonomous, lastPose);

        for (int i = flights.size() - 1; i >= 0; i--) {
            Flight f = flights.get(i);
            double ax = f.x, ay = f.y, az = f.z;
            f.step(dt);
            if (game.active()) {
                HiveGame.Catch c = game.tryCatch(ax / M_PER_IN + 72, ay / M_PER_IN + 72, az / M_PER_IN,
                        f.x / M_PER_IN + 72, f.y / M_PER_IN + 72, f.z / M_PER_IN, radiusM / M_PER_IN);
                if (c != null) {
                    flights.remove(i);
                    launchedFrom.remove(f);
                    if (c.tip() != null && c.hive().config().spillOnTip) spill(c.tip());
                    continue;
                }
            }
            if (f.landed()) {
                flights.remove(i);
                landed(f);
            }
        }
        aim(dt, robotX, robotY, heading, robotVx, robotVy, halfSizeM);
        snapshot(robotX, robotY);
        double wheel = 0, atSpeed = 0;
        if (launcher != null) {
            FlywheelModel m = launcher.model();
            double top = m.topTicksPerSecond(), target = m.targetTicksPerSecond();
            wheel = top > 0 ? Math.min(1, Math.abs(m.ticksPerSecond()) / top) : 0;
            atSpeed = target != 0 && Math.abs(m.ticksPerSecond() - target) <= Math.abs(target) * 0.02 ? 1 : 0;
        }
        double gateState = gate == null || cfg == null ? -1 : gateOpen() ? 1 : 0;
        double[] from = cfg == null ? new double[]{Double.NaN, Double.NaN, 0, 1} : launchFrom(robotX, robotY, heading, halfSizeM);
        robotSnapshot = new double[]{robotX, robotY, heading, halfSizeM, wheel, atSpeed, aimX, aimY,
                intakePower == null ? 0 : intakePower.getAsDouble(), gateState,
                feederAngleDeg, feederDir, path == null ? 0 : path.count(), path == null ? 0 : path.progress(),
                from[0], from[1], from[2], from[3], aimInCell ? 1 : 0};
    }

    /** Where a shot would land right now, at the wheel's current speed (updated 20 times a second). */
    private void aim(double dt, double rx, double ry, double heading, double rvx, double rvy, double half) {
        aimTimer -= dt;
        if (aimTimer > 0) return;
        aimTimer = 0.05;
        aimX = aimY = Double.NaN;
        aimInCell = false;
        if (launcher == null || cfg == null) return;
        double speed = launcher.model().exitSpeedIfShot(massKg);
        if (speed < 0.5) return;
        double[] from = launchFrom(rx, ry, heading, half);
        Flight f = new Flight(from[0], from[1], Math.max(radiusM, cfg.launchHeightIn * M_PER_IN), speed, Math.atan2(from[3], from[2]),
                Math.toRadians(cfg.launchAngleDeg), rvx, rvy, radiusM, massKg);
        double[] land = game.active() ? predictWithHives(f) : f.predictLanding();
        aimX = land[0];
        aimY = land[1];
        aimInCell = land.length > 2;
    }

    /** Where a shot ends: in an upward CELL ({x, y, 1}) or on the floor ({x, y}). */
    private double[] predictWithHives(Flight f) {
        double r = radiusM / M_PER_IN;
        for (int i = 0; i < 1000 && !f.landed(); i++) {
            double ax = f.x / M_PER_IN + 72, ay = f.y / M_PER_IN + 72, az = f.z / M_PER_IN;
            f.step(0.01);
            if (game.wouldCatch(ax, ay, az, f.x / M_PER_IN + 72, f.y / M_PER_IN + 72, f.z / M_PER_IN, r) != null) return new double[]{f.x, f.y, 1};
        }
        return new double[]{f.x, f.y};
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
        double[] from = launchFrom(rx, ry, heading, half);
        double x = from[0], y = from[1];
        Flight f = new Flight(x, y, Math.max(radiusM, cfg.launchHeightIn * M_PER_IN), speed, Math.atan2(from[3], from[2]),
                Math.toRadians(cfg.launchAngleDeg), rvx, rvy, radiusM, massKg);
        flights.add(f);
        launchedFrom.put(f, new double[]{x, y});
        shots++;
    }

    private void landed(Flight f) {
        double[] from = launchedFrom.remove(f);
        if (from == null) from = new double[]{f.x, f.y};   // not launched by the robot (e.g. dropped in a test)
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

    /**
     * A TIP: the POLLEN in the CELL that turned down falls onto the tiles under it, spread out a little.
     * NECTAR isn't simulated on the floor.
     */
    private void spill(org.bc4hstem.lab.game.Hive.Tip tip) {
        for (int k = 0; k < tip.pollen(); k++) {
            double a = 2 * Math.PI * k / Math.max(1, tip.pollen()) + 0.4, r = (3 + 2.5 * (k % 3)) * M_PER_IN;
            Body b = addFieldBall((tip.x() - 72) * M_PER_IN + Math.cos(a) * r, (tip.y() - 72) * M_PER_IN + Math.sin(a) * r);
            b.setLinearVelocity(Math.cos(a) * 0.5, Math.sin(a) * 0.5);
        }
        if (tip.pollen() + tip.nectar() > 0) {
            System.out.printf("Partytime lab: %d %s spilled onto the tiles%s%n", tip.pollen(), ballName,
                    tip.nectar() > 0 ? " and " + tip.nectar() + " NECTAR (NECTAR isn't simulated on the floor)" : "");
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

    private void carryOnToTeleop() {
        resetPending = false;
        flights.clear();
        launchedFrom.clear();
        game.nextPeriod();
        System.out.println("Partytime lab: TELEOP after AUTO: the score and the pieces carry on, like a real match");
    }

    private void resetToStart() {
        resetPending = false;
        for (Body b : fieldBalls) if (world.containsBody(b)) world.removeBody(b);
        fieldBalls.clear();
        flights.clear();
        launchedFrom.clear();
        game.reset();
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
        hiveView.draw(fieldPane);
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

        drawRobotParts(fieldPane, rPx);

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
            double above = robotPixelY - VirtualField.FIELD_WIDTH / 16 - 14;
            loadLabel.setY(above > 14 ? above : robotPixelY + VirtualField.FIELD_WIDTH / 16 + 16);   // below the robot at the top edge
            loadLabel.toFront();
        }
    }

    private static final Color IDLE = Color.web("#9aa3b2"), SPINNING = Color.web("#ff8a3d"),
            GOOD = Color.web("#3ddc97"), BAD = Color.web("#f05b5b"), ROLLER_IDLE = Color.web("#1f2937");

    /**
     * Draws the launcher (a wheel: grey stopped, orange spinning, green at its target speed), where a shot
     * would land now (dashed line and ring), the intake (a roller bar: green pulling in, red spitting out, plus its
     * CR servo wheels if it has them)
     * the gate (a dot: green open, red closed) and the feeder (a windmill whose spokes turn with the CR servo:
     * green feeding, red backwards, grey stopped, with the balls it holds). Lets students see the parts the
     * robot drawing doesn't show.
     */
    private void drawRobotParts(Pane fieldPane, double ballPx) {
        double[] r = robotSnapshot;
        if (r == null || cfg == null) return;
        if (launcherWheel == null) {
            intakeBar = new javafx.scene.shape.Line();
            intakeBar.setStrokeWidth(5);
            intakeBar.setStrokeLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
            aimLine = new javafx.scene.shape.Line();
            aimLine.setStroke(Color.rgb(255, 255, 255, 0.75));
            aimLine.setStrokeWidth(1.5);
            aimLine.getStrokeDashArray().setAll(6.0, 5.0);
            aimMark = new Circle(ballPx + 2, Color.TRANSPARENT);
            aimMark.setStroke(Color.WHITE);
            aimMark.setStrokeWidth(2);
            launcherWheel = new Circle(2.4 * VirtualField.PIXELS_PER_INCH);
            launcherWheel.setStroke(Color.BLACK);
            launcherWheel.setStrokeWidth(1.5);
            gateDot = new Circle(3);
            gateDot.setStroke(Color.BLACK);
            gateDot.setStrokeWidth(1);
            fieldPane.getChildren().addAll(aimLine, aimMark, intakeBar, launcherWheel, gateDot);
        }
        double cx = px(r[0]), cy = py(r[1]), halfPx = r[3] * VirtualField.PIXELS_PER_METER, heading = r[2];

        // intake: a roller along its edge
        boolean hasIntake = cfg.intake != null && intakePower != null;
        intakeBar.setVisible(hasIntake);
        if (hasIntake) {
            double[] d = side(cfg.intakeSide, heading);
            double ex = cx + d[0] * (halfPx - 3), ey = cy - d[1] * (halfPx - 3);
            double w = cfg.intakeWidthIn / 2 * VirtualField.PIXELS_PER_INCH;
            intakeBar.setStartX(ex + d[1] * w); intakeBar.setStartY(ey + d[0] * w);
            intakeBar.setEndX(ex - d[1] * w); intakeBar.setEndY(ey - d[0] * w);
            intakeBar.setStroke(r[8] > 0.2 ? GOOD : r[8] < -0.2 ? BAD : ROLLER_IDLE);
            intakeBar.toFront();
        }
        // intake wheels: one at each end of the intake, turning with their CR servos
        if (intakeWheels != null) intakeWheels.draw(fieldPane, cx, cy, halfPx, heading, cfg.intakeSide, cfg.intakeWidthIn);

        drawFeeder(fieldPane, r, cx, cy, halfPx, heading);

        // launcher: a wheel at its edge (or on the turret), and the aim
        boolean hasLauncher = cfg.launcher != null && launcher != null;
        launcherWheel.setVisible(hasLauncher);
        boolean onTurret = turretAngleDeg != null && !Double.isNaN(r[14]);
        double[] d = onTurret ? new double[]{r[16], r[17]} : side(cfg.launchSide, heading);
        // on a turret: a smaller wheel on its pivot, so the barrel shows; the aim starts at the barrel's tip
        launcherWheel.setRadius((onTurret ? 1.8 : 2.4) * VirtualField.PIXELS_PER_INCH);
        double wr = launcherWheel.getRadius();
        double lx = onTurret ? px(r[14]) : cx + d[0] * (halfPx - wr - 2);
        double ly = onTurret ? py(r[15]) : cy - d[1] * (halfPx - wr - 2);
        double tip = onTurret ? TurretView.BARREL_IN * VirtualField.PIXELS_PER_INCH : 0;
        if (hasLauncher) {
            launcherWheel.setCenterX(lx);
            launcherWheel.setCenterY(ly);
            launcherWheel.setFill(r[5] > 0 ? GOOD : r[4] > 0.05 ? SPINNING : IDLE);
            launcherWheel.toFront();
        }
        boolean aiming = hasLauncher && !Double.isNaN(r[6]);
        aimLine.setVisible(aiming);
        aimMark.setVisible(aiming);
        if (aiming) {
            aimLine.setStartX(lx + d[0] * tip); aimLine.setStartY(ly - d[1] * tip);
            aimLine.setEndX(px(r[6])); aimLine.setEndY(py(r[7]));
            aimMark.setCenterX(px(r[6])); aimMark.setCenterY(py(r[7]));
            aimMark.setStroke(r[18] > 0 ? GOOD : Color.WHITE);   // green: this shot drops into an upward CELL
            aimLine.toFront();
            aimMark.toFront();
        }

        // gate: a dot just inside the launcher
        gateDot.setVisible(r[9] >= 0);
        if (r[9] >= 0) {
            gateDot.setCenterX(lx - d[0] * (wr + 6));
            gateDot.setCenterY(ly + d[1] * (wr + 6));
            gateDot.setFill(r[9] > 0 ? GOOD : BAD);
            gateDot.toFront();
        }
    }

    /**
     * The feeder as a windmill in the middle of the robot. The spokes turn exactly as the feeder does. The
     * balls are where the model says they are: the next one moves toward the launcher as the feeder turns
     * forward, and waits at the gate while it's closed (the spokes keep turning: that turning is wasted).
     */
    private void drawFeeder(Pane fieldPane, double[] r, double cx, double cy, double halfPx, double heading) {
        boolean show = cfg.feeder != null && path != null;
        int slots = path == null ? 1 : path.slots();
        if (feederRim == null) {
            feederRim = new Circle();
            feederRim.setFill(Color.TRANSPARENT);
            feederRim.setStrokeWidth(1.5);
            fieldPane.getChildren().add(feederRim);
        }
        while (feederSpokes.size() < slots) {
            javafx.scene.shape.Line spoke = new javafx.scene.shape.Line();
            spoke.setStrokeWidth(1.5);
            spoke.setStrokeLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
            feederSpokes.add(spoke);
            fieldPane.getChildren().add(spoke);
        }
        int capacity = path == null ? 0 : path.capacity();
        while (feederBalls.size() < Math.min(capacity, slots)) {
            Color c = Color.web(field.ballColor);
            Circle ball = new Circle(1, c);
            ball.setStroke(c.darker().darker());
            ball.setStrokeWidth(0.8);
            feederBalls.add(ball);
            fieldPane.getChildren().add(ball);
        }
        feederRim.setVisible(show);
        for (javafx.scene.shape.Line s : feederSpokes) s.setVisible(show);
        for (Circle b : feederBalls) b.setVisible(false);
        if (!show) return;

        double rimR;
        double[] launch;   // from the windmill toward the launcher, field frame
        if (turretAngleDeg != null && !Double.isNaN(r[14])) {
            // Out of the turret's way: toward the front edge if the turret sits at the back, else toward the back.
            rimR = halfPx * 0.28;
            double[] fwd = side("front", heading);
            double away = turretForwardM <= 0 ? 1 : -1;
            double along = away * (halfPx - rimR - 4);
            cx += fwd[0] * along;
            cy -= fwd[1] * along;
            launch = new double[]{-away * fwd[0], -away * fwd[1]};
        } else {
            // Between the gate and the intake: shift the windmill away from the launcher until it clears the gate dot.
            rimR = halfPx * 0.36;
            launch = side(cfg.launchSide, heading);
            double wr = launcherWheel == null ? 0 : launcherWheel.getRadius();
            double gateFromCenter = halfPx - 2 * wr - 8;          // where drawRobotParts puts the gate dot
            double shift = Math.min(0, gateFromCenter - rimR - 4);
            cx += launch[0] * shift;
            cy -= launch[1] * shift;
        }
        Color color = r[11] > 0 ? GOOD : r[11] < 0 ? BAD : IDLE;
        feederRim.setCenterX(cx); feederRim.setCenterY(cy); feederRim.setRadius(rimR);
        feederRim.setStroke(color);
        feederRim.toFront();

        double[] front = side("front", heading);
        double frontAngle = Math.atan2(-front[1], front[0]);   // screen angle, clockwise
        double base = frontAngle + Math.toRadians(r[10]);
        for (int k = 0; k < slots; k++) {
            double a = base + k * 2 * Math.PI / slots;
            javafx.scene.shape.Line s = feederSpokes.get(k);
            s.setStartX(cx + Math.cos(a) * rimR * 0.15); s.setStartY(cy + Math.sin(a) * rimR * 0.15);
            s.setEndX(cx + Math.cos(a) * rimR); s.setEndY(cy + Math.sin(a) * rimR);
            s.setStroke(color);
            s.toFront();
        }

        double launcherAngle = Math.atan2(-launch[1], launch[0]);
        double[] angles = BallPath.ballAngles((int) r[12], r[13], slots, launcherAngle);
        double ballR = rimR * Math.min(0.3, Math.sin(Math.PI / slots) * 0.45);
        for (int i = 0; i < angles.length && i < feederBalls.size(); i++) {
            Circle b = feederBalls.get(i);
            b.setRadius(ballR);
            b.setCenterX(cx + Math.cos(angles[i]) * rimR * 0.62);
            b.setCenterY(cy + Math.sin(angles[i]) * rimR * 0.62);
            b.setVisible(true);
            b.toFront();
        }
    }

    private static double px(double xM) { return VirtualField.HALF_FIELD_WIDTH + xM * VirtualField.PIXELS_PER_METER; }

    private static double py(double yM) { return VirtualField.HALF_FIELD_WIDTH - yM * VirtualField.PIXELS_PER_METER; }

    /** Logical (code-direction) power of a motor or CR servo. */
    public static DoubleSupplier powerOf(DcMotorSimple device) {
        return device::getPower;
    }
}
