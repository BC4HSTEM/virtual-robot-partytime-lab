package virtual_robot.robots.classes;

import com.qualcomm.hardware.CommonOdometry;
import com.qualcomm.hardware.gobilda.GoBildaPinpointDriverInternal;
import com.qualcomm.robotcore.hardware.CRServoImpl;
import com.qualcomm.robotcore.hardware.DcMotorControllerImpl;
import com.qualcomm.robotcore.hardware.DcMotorExImpl;
import com.qualcomm.robotcore.hardware.DcMotorSimple;
import com.qualcomm.robotcore.hardware.HardwareDevice;
import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.hardware.configuration.MotorType;
import javafx.scene.Group;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import org.bc4hstem.lab.balls.BallSim;
import org.bc4hstem.lab.balls.FieldSetup;
import org.bc4hstem.lab.field.FieldFrame;
import org.bc4hstem.lab.game.Hive;
import org.bc4hstem.lab.mechanisms.LabTelemetry;
import org.bc4hstem.lab.mechanisms.flywheel.FlywheelModel;
import org.bc4hstem.lab.mechanisms.flywheel.FlywheelMotor;
import org.bc4hstem.lab.mechanisms.led.LedStrip;
import org.bc4hstem.lab.mechanisms.servo.LabServo;
import org.bc4hstem.lab.mechanisms.turret.TurretModel;
import org.bc4hstem.lab.mechanisms.turret.TurretMotor;
import org.bc4hstem.lab.mechanisms.turret.TurretView;
import org.bc4hstem.lab.profile.ProfileLoader;
import org.bc4hstem.lab.profile.RobotProfile;
import org.bc4hstem.lab.vision.LabWebcam;
import org.dyn4j.dynamics.Body;
import org.dyn4j.geometry.Transform;
import org.dyn4j.geometry.Vector2;
import org.dyn4j.world.World;
import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;
import org.firstinspires.ftc.robotcore.external.navigation.DistanceUnit;
import org.firstinspires.ftc.robotcore.external.navigation.Pose2D;
import org.firstinspires.ftc.robotcore.external.navigation.UnnormalizedAngleUnit;
import virtual_robot.controller.VirtualField;
import virtual_robot.controller.VirtualRobotController;
import virtual_robot.util.Vel2D;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Partytime lab: everything a profile robot has <em>besides its wheels</em>, shared by the mecanum
 * ({@link PartytimeProfileBot}) and tank ({@link PartytimeTankBot}) robots: the mechanisms (motors, flywheels,
 * servos, CR servos, LEDs, turrets), game pieces and the HIVE game ({@link BallSim}), the robot's colour and badge,
 * the Pinpoint, and placing the robot at the OpMode's start pose.
 *
 * <p>Each robot class owns one of these and calls it from its own initialize / createHardwareMap /
 * updateStateAndSensors / updateDisplay / powerDownAndReset.
 */
final class ProfileParts {

    /** Extra hardware name on every profile robot: a Pinpoint whose setPosition before START places the robot. */
    static final String SIM_START_POSE = "simStartPose";

    private static RobotProfile profile;

    /** The selected profile, loaded once. Profile mistakes fail here with a readable message. */
    static synchronized RobotProfile profile() {
        if (profile == null) {
            profile = ProfileLoader.loadSelected();
            System.out.println("Partytime lab: robot profile \"" + profile.name + "\" (" + profile.id + ")");
        }
        return profile;
    }

    /** For tests: build robots from this profile instead of the selected one. */
    static synchronized void useProfile(RobotProfile p) {
        profile = p;
    }

    /** A profile robot can be put down at a pose before START. */
    interface Placeable {
        void snapTo(Pose2D programPose);
    }

    private final RobotProfile p;
    private final VirtualRobotController controller;
    private final List<DcMotorExImpl> mechanismMotors = new ArrayList<>();
    private final List<CRServoImpl> mechanismCrServos = new ArrayList<>();
    private final List<LabServo> mechanismServos = new ArrayList<>();
    private final Map<String, HardwareDevice> mechanismsByName = new HashMap<>();
    private final List<LedStrip> ledStrips = new ArrayList<>();
    private final List<TurretMotor> turrets = new ArrayList<>();
    private TurretView turretView;   // the first turret, drawn on the robot
    private BallSim balls;
    /** Where the robot is, Pedro inches and radians CCW from +x, for the camera; null before the first step. */
    private volatile double[] robotPedroPose;

    ProfileParts(RobotProfile p, VirtualRobotController controller) {
        this.p = p;
        this.controller = controller;
    }

    RobotProfile profileInUse() { return p; }

    BallSim balls() { return balls; }

    // ---- hardware ---------------------------------------------------------------------------------

    /** Team names for the drive motors point at the drivetrain's own (upstream-named) motors. */
    static void aliasDriveMotors(HardwareMap hw, RobotProfile p, Map<String, String> upstreamNames) {
        hw.setActive(true);
        try {
            for (Map.Entry<String, String> wheel : p.drivetrain.motors.entrySet()) {
                String upstream = upstreamNames.get(wheel.getKey());
                if (upstream.equals(wheel.getValue())) continue;
                hw.put(wheel.getValue(), hw.get(HardwareDevice.class, upstream));
            }
        } finally {
            hw.setActive(false);
        }
    }

    /**
     * The Pinpoint (if the profile has one) and "simStartPose" (always). A Pinpoint the drivetrain already made
     * under "pinpoint" (upstream mecanum) is swapped for one that can also place the robot at the start pose.
     */
    void addPinpoints(HardwareMap hw, Placeable bot) {
        hw.setActive(true);
        try {
            if ("pinpoint".equals(p.localizer.type)) {
                if (hw.keySet(HardwareDevice.class).contains("pinpoint")) {
                    hw.remove("pinpoint", hw.get(HardwareDevice.class, "pinpoint"));
                }
                StartPosePinpoint pinpoint = new StartPosePinpoint(bot, true);
                hw.put("pinpoint", pinpoint);
                if (!"pinpoint".equals(p.localizer.name)) hw.put(p.localizer.name, pinpoint);
            }
            hw.put(SIM_START_POSE, new StartPosePinpoint(bot, false));
        } finally {
            hw.setActive(false);
        }
    }

    /** Mechanisms from the profile. Motors go on {@code controller} (4 ports each), then on new controllers. */
    void addMechanisms(HardwareMap hw, DcMotorControllerImpl controller) {
        LabTelemetry.clear();
        int port = 0;
        for (RobotProfile.Mechanism m : p.mechanisms) {
            switch (m.type) {
                case "motor" -> {
                    if (port == 4) { controller = new DcMotorControllerImpl(); port = 0; }
                    DcMotorExImpl motor = new DcMotorExImpl(MotorType.valueOf(m.motorType), controller, port++);
                    mechanismMotors.add(motor);
                    hw.put(m.name, motor);
                }
                case "flywheel" -> {
                    if (port == 4) { controller = new DcMotorControllerImpl(); port = 0; }
                    double ball = (m.flywheel == null ? new RobotProfile.Flywheel() : m.flywheel).ballMassG / 1000;
                    FlywheelMotor flywheel = new FlywheelMotor(m.name, MotorType.valueOf(m.motorType), controller, port++,
                            FlywheelModel.fromProfile(m, p.batteryVoltsOrDefault()), ball);
                    mechanismMotors.add(flywheel);
                    hw.put(m.name, flywheel);
                    System.out.printf("Partytime lab: %s is a flywheel: top speed about %.0f ticks/s on %.1f V, spin-up time constant %.2f s%n",
                            m.name, flywheel.model().topTicksPerSecond(), p.batteryVoltsOrDefault(), flywheel.model().timeConstant());
                }
                case "servo" -> {
                    LabServo servo = new LabServo(m.rangeDegrees == null ? 270 : m.rangeDegrees,
                            m.secondsPer60Degrees == null ? 0.14 : m.secondsPer60Degrees);
                    mechanismServos.add(servo);
                    hw.put(m.name, servo);
                }
                case "crservo" -> {
                    CRServoImpl crServo = new CRServoImpl(m.maxDegreesPerSecond == null ? 360 : m.maxDegreesPerSecond);
                    mechanismCrServos.add(crServo);
                    hw.put(m.name, crServo);
                }
                case "led" -> {
                    LedStrip strip = new LedStrip(m.led);
                    ledStrips.add(strip);
                    hw.put(m.name, strip.driver());
                    System.out.printf("Partytime lab: %s is a REV Blinkin; idle pattern %s%s%n", m.name, strip.showing(),
                            ledStrips.size() > 1 ? " (only the first LED mechanism is drawn)" : "");
                }
                case "turret" -> {
                    if (port == 4) { controller = new DcMotorControllerImpl(); port = 0; }
                    MotorType type = MotorType.valueOf(m.motorType);
                    TurretModel model = new TurretModel(type.TICKS_PER_ROTATION, m.turret);
                    TurretMotor turret = new TurretMotor(m.name, type, controller, port++, model);
                    mechanismMotors.add(turret);
                    turrets.add(turret);
                    hw.put(m.name, turret);
                    System.out.printf("Partytime lab: %s is a turret: %.1f ticks/rev × %s gear ratio ÷ 360 = %.3f ticks per turret degree; "
                                    + "hard stops %.0f° and %.0f°, starts at %.0f°%s%n",
                            m.name, type.TICKS_PER_ROTATION, trim(model.gearRatio()), model.ticksPerDegree(),
                            model.minAngleDeg(), model.maxAngleDeg(), model.startAngleDeg(),
                            turrets.size() > 1 ? " (only the first turret is drawn)" : "");
                }
                case "camera" -> {
                    RobotProfile.Camera c = m.camera == null ? new RobotProfile.Camera() : m.camera;
                    hw.put(m.name, new LabWebcam(m.name, c, () -> cameraScene(c)));
                    System.out.printf("Partytime lab: %s is a camera (%s), %.0f° view%s; a VisionPortal on it sees the HIVE AprilTags%n",
                            m.name, c.model == null ? "USB webcam" : c.model, c.fovDeg, c.turret == null ? "" : ", on turret " + c.turret);
                }
                default -> throw new IllegalStateException("validated profile has unknown mechanism type " + m.type);
            }
        }
        hw.setActive(true);
        try {
            for (RobotProfile.Mechanism m : p.mechanisms) mechanismsByName.put(m.name, hw.get(HardwareDevice.class, m.name));
        } finally {
            hw.setActive(false);
        }
        System.out.println("Partytime lab: hardware names on this robot: "
                + new java.util.TreeSet<>(hw.keySet(HardwareDevice.class)));
    }

    private static String trim(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    // ---- drawing and game pieces --------------------------------------------------------------------

    /** Colour, badge, LED ring and turret on the robot drawing (any may be null, e.g. in tests), and the game pieces. */
    void initialize(World<Body> world, Rectangle chassis, Text badge, Group ledLayer, Group turretLayer) {
        if (chassis != null && p.color != null) chassis.setFill(Color.web(p.color));
        if (badge != null) badge.setText(p.name.substring(0, 1).toUpperCase());
        balls = createBalls(world);
        if (!ledStrips.isEmpty() && ledLayer != null) ledStrips.get(0).attach(ledLayer);   // one ring on the drawing
        if (!turrets.isEmpty() && turretLayer != null) {
            TurretMotor t = turrets.get(0);
            boolean launcherAims = p.balls != null && p.balls.launcher != null && t.name().equals(p.balls.turret);
            turretView = new TurretView(t.model(), !launcherAims);   // the launcher's own aim line replaces the turret's
            turretView.attach(turretLayer);
            if (badge != null) {   // the turret covers the middle: a smaller badge at the side
                badge.setFont(javafx.scene.text.Font.font("System", javafx.scene.text.FontWeight.BOLD, 13));
                badge.setX(t.model().offsetYIn() > 0 ? 54 : 12);
                badge.setY(34);
            }
        }
    }

    /** Game pieces: field balls from field/field.json, and the robot's ball path from its profile. */
    private BallSim createBalls(World<Body> world) {
        FieldSetup field = FieldSetup.loadSelected();
        RobotProfile.Balls cfg = p.balls;
        java.util.function.DoubleSupplier intake = null;
        LabServo gate = null;
        FlywheelMotor launcher = null;
        if (cfg != null) {
            if (cfg.intake != null && mechanismsByName.get(cfg.intake) instanceof DcMotorSimple m) intake = m::getPower;
            if (cfg.gate != null && mechanismsByName.get(cfg.gate) instanceof LabServo s) gate = s;
            if (cfg.launcher != null && mechanismsByName.get(cfg.launcher) instanceof FlywheelMotor f) launcher = f;
            if (cfg.intakeWheels != null) {
                System.out.printf("Partytime lab: intake wheels %s (left) and %s (right) are drawn at the ends of the intake: "
                                + "green pulling in, red pushing out. Mirror mount assumed: the right one needs setDirection(REVERSE)%n",
                        cfg.intakeWheels.left, cfg.intakeWheels.right);
            }
        }
        BallSim sim = new BallSim(world, field, cfg, intake, gate, launcher);
        if (cfg != null && cfg.turret != null && mechanismsByName.get(cfg.turret) instanceof TurretMotor t) {
            sim.setTurret(t::angleDeg, t.model().offsetXIn(), t.model().offsetYIn());
            System.out.printf("Partytime lab: %s aims the launcher: each %s leaves from its pivot, the way it points%n", cfg.turret, field.ballName);
        }
        if (!field.balls.isEmpty() || cfg != null) {
            System.out.printf("Partytime lab: %d %s on the field%s%n", field.balls.size(), field.ballName,
                    cfg == null ? "; this robot's profile has no \"balls\" section, so it can only push them"
                            : String.format(", robot holds up to %d and starts with %d", cfg.capacity, cfg.preload));
        }
        return sim;
    }

    /** What a camera sees from: the robot's pose now, its turret (if the camera rides on one) and the HIVES. */
    private LabWebcam.Scene cameraScene(RobotProfile.Camera c) {
        double[] pose = robotPedroPose;
        if (pose == null) return null;
        double turretDeg = 0, turretX = 0, turretY = 0;
        if (c.turret != null && mechanismsByName.get(c.turret) instanceof TurretMotor t) {
            turretDeg = t.angleDeg();
            turretX = t.model().offsetXIn();
            turretY = t.model().offsetYIn();
        }
        List<Hive> hives = balls == null ? List.of() : balls.game().hives();
        return new LabWebcam.Scene(pose[0], pose[1], pose[2], turretDeg, turretX, turretY, hives);
    }

    /** Mechanisms, feeder and game pieces, after the drivetrain has moved the robot. */
    void update(double millis, double xPixels, double yPixels, double headingRadians, Body chassisBody, double botWidthPixels) {
        // simulator pixels (centre 0, heading 0 = up the screen) to Pedro inches (origin bottom-left, heading 0 = +x)
        robotPedroPose = new double[]{xPixels / VirtualField.PIXELS_PER_INCH + 72, yPixels / VirtualField.PIXELS_PER_INCH + 72,
                headingRadians + Math.PI / 2};
        RobotProfile.Balls cfg = p.balls;
        HardwareDevice feeder = cfg == null || cfg.feeder == null ? null : mechanismsByName.get(cfg.feeder);
        for (DcMotorExImpl motor : mechanismMotors) {
            double ticks = motor.update(millis);
            if (motor == feeder && balls != null) {
                double turned = ticks / motor.MOTOR_TYPE.TICKS_PER_ROTATION * 360;
                balls.addFeederDegrees(motor.getDirection() == DcMotorSimple.Direction.REVERSE ? -turned : turned);
            }
        }
        RobotProfile.IntakeWheels wheels = cfg == null ? null : cfg.intakeWheels;
        HardwareDevice leftWheel = wheels == null ? null : mechanismsByName.get(wheels.left);
        HardwareDevice rightWheel = wheels == null ? null : mechanismsByName.get(wheels.right);
        for (CRServoImpl crServo : mechanismCrServos) {
            double degrees = crServo.updatePositionDegrees(millis);
            if (crServo == feeder && balls != null) balls.addFeederDegrees(degrees);
            if (balls != null && (crServo == leftWheel || crServo == rightWheel)) {
                // CRServoImpl turns by power alone; the real SDK also applies setDirection, and that is what we check here
                double turned = crServo.getDirection() == DcMotorSimple.Direction.REVERSE ? -degrees : degrees;
                balls.addIntakeWheelDegrees(crServo == leftWheel, turned);
            }
        }
        for (LabServo servo : mechanismServos) servo.update(millis);
        if (balls != null) {
            balls.setOpModeState(opModeStarted(), opModeIsAutonomous(), opModeLoaded());
            Vector2 v = chassisBody == null ? new Vector2() : chassisBody.getLinearVelocity();
            balls.step(millis, xPixels / VirtualField.PIXELS_PER_METER, yPixels / VirtualField.PIXELS_PER_METER, headingRadians,
                    v.x, v.y, botWidthPixels / 2 / VirtualField.PIXELS_PER_METER);
        }
    }

    void updateDisplay(Pane fieldPane, double xPixels, double yPixels) {
        if (turretView != null) { TurretMotor t = turrets.get(0); turretView.draw(t.angleDeg(), t.atStop()); }
        if (balls != null && fieldPane != null) {
            balls.updateDisplay(fieldPane, VirtualField.HALF_FIELD_WIDTH + xPixels, VirtualField.HALF_FIELD_WIDTH - yPixels);
        }
    }

    void powerDownAndReset() {
        for (DcMotorExImpl motor : mechanismMotors) motor.stopAndReset();
        for (LabServo servo : mechanismServos) servo.reset();
        for (LedStrip strip : ledStrips) strip.powerDown();   // no signal: the Blinkin goes back to its idle pattern
        if (balls != null) {
            balls.stopMatch();          // a period still running is scored as it stands
            balls.resetAtNextStep();
        }   // where the balls ended stays visible until the next INIT
    }

    void removeFromDisplay() {
        for (LedStrip strip : ledStrips) strip.detach();
    }

    // ---- snap to start pose ----------------------------------------------------------------------

    private static final FieldFrame START_FRAME = FieldFrame.selected();

    /**
     * Where the robot goes for an OpMode's start pose (e.g. Pedro's {@code follower.setPose(start)}), in simulator
     * pixels and radians {x, y, heading}; or null when it must stay put: during a match (then a pose update is a
     * correction, not a teleport) or with {@code -Plab.startPose=off}.
     */
    double[] startPoseInPixels(Pose2D programPose) {
        if (START_FRAME == FieldFrame.OFF || opModeStarted()) return null;
        double[] sim = START_FRAME.toSimulator(programPose.getX(DistanceUnit.INCH), programPose.getY(DistanceUnit.INCH),
                programPose.getHeading(AngleUnit.RADIANS));
        return new double[]{sim[0] * VirtualField.PIXELS_PER_INCH, sim[1] * VirtualField.PIXELS_PER_INCH, sim[2]};
    }

    /** Moves the physics body (standing still) and the shared odometry to where the robot was just placed. */
    static void placeBody(Body chassisBody, double xPixels, double yPixels, double headingRadians, Pose2D programPose) {
        if (chassisBody != null) {
            Transform t = new Transform();
            t.rotate(headingRadians);
            t.translate(xPixels / VirtualField.PIXELS_PER_METER, yPixels / VirtualField.PIXELS_PER_METER);
            chassisBody.setTransform(t);
            chassisBody.setLinearVelocity(0, 0);
            chassisBody.setAngularVelocity(0);
            chassisBody.clearAccumulatedForce();
            chassisBody.clearAccumulatedTorque();
        }
        Vel2D still = new Vel2D(DistanceUnit.METER, 0, 0, UnnormalizedAngleUnit.RADIANS, 0);
        CommonOdometry.getInstance().update(new Pose2D(DistanceUnit.METER, xPixels / VirtualField.PIXELS_PER_METER,
                yPixels / VirtualField.PIXELS_PER_METER, AngleUnit.RADIANS, headingRadians), still, still);
        System.out.printf("Partytime lab: placed robot at start pose x=%.1f in, y=%.1f in, heading=%.0f deg%n",
                programPose.getX(DistanceUnit.INCH), programPose.getY(DistanceUnit.INCH),
                programPose.getHeading(AngleUnit.DEGREES));
    }

    /** Runs on the JavaFX thread, if there is one (there isn't in tests). */
    static void runLaterIfShown(Runnable r) {
        try {
            javafx.application.Platform.runLater(r);
        } catch (IllegalStateException noWindow) {
            // JavaFX not started: nothing to draw
        }
    }

    // ---- what the OpMode is doing (upstream keeps these private) -----------------------------------

    private static Field opModeField;

    private boolean opModeStarted() {
        if (controller == null) return false;
        try {
            Field f = VirtualRobotController.class.getDeclaredField("opModeStarted");
            f.setAccessible(true);
            return f.getBoolean(controller);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return true;   // unsure: never teleport
        }
    }

    private static Object opMode(VirtualRobotController controller) throws ReflectiveOperationException {
        if (opModeField == null) {
            Field f = VirtualRobotController.class.getDeclaredField("opMode");
            f.setAccessible(true);
            opModeField = f;
        }
        return opModeField.get(controller);
    }

    /** An OpMode is loaded (INIT pressed and not yet stopped). */
    private boolean opModeLoaded() {
        if (controller == null) return false;
        try {
            return opMode(controller) != null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return true;
        }
    }

    /** The running OpMode is an {@code @Autonomous}: the match clock runs AUTO (0:30) instead of TELEOP (2:00). */
    private boolean opModeIsAutonomous() {
        if (controller == null) return false;
        try {
            Object op = opMode(controller);
            return op != null && op.getClass().isAnnotationPresent(com.qualcomm.robotcore.eventloop.opmode.Autonomous.class);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    /**
     * The simulated Pinpoint, plus: a start pose set before START also places the robot there.
     *
     * <p>Two kinds: the robot's own Pinpoint ({@code isOdometry} true: it also counts from the new pose, like the
     * real one), and "simStartPose" ({@code isOdometry} false: it only places the robot. What any Pinpoint on the
     * robot reads is left as it was, so it doesn't disturb the team's own odometry).
     */
    static final class StartPosePinpoint extends GoBildaPinpointDriverInternal {
        private final Placeable bot;
        private final boolean isOdometry;
        private boolean resetting;

        StartPosePinpoint(Placeable bot, boolean isOdometry) {
            this.bot = bot;
            this.isOdometry = isOdometry;
        }

        @Override
        public synchronized void setPosition(Pose2D pos) {
            if (isOdometry) {
                if (!resetting) bot.snapTo(pos);   // a reset to 0,0,0 means "count from here", not "go to the corner"
                super.setPosition(pos);
                return;
            }
            if (resetting) return;
            CommonOdometry shared = CommonOdometry.getInstance();
            Pose2D before = shared.getPosition();
            bot.snapTo(pos);
            shared.setPosition(before);   // the Pinpoint still reads what it read before the robot was moved
        }

        @Override
        public synchronized void resetPosAndIMU() {
            resetting = true;
            try { super.resetPosAndIMU(); } finally { resetting = false; }
        }
    }
}
