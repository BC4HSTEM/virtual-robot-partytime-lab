package virtual_robot.robots.classes;

import com.qualcomm.hardware.CommonOdometry;
import com.qualcomm.hardware.gobilda.GoBildaPinpointDriverInternal;
import com.qualcomm.robotcore.hardware.CRServoImpl;
import com.qualcomm.robotcore.hardware.DcMotorControllerImpl;
import com.qualcomm.robotcore.hardware.DcMotorExImpl;
import com.qualcomm.robotcore.hardware.HardwareDevice;
import com.qualcomm.robotcore.hardware.ServoImpl;
import com.qualcomm.robotcore.hardware.configuration.MotorType;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Group;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import org.bc4hstem.lab.field.FieldFrame;
import org.bc4hstem.lab.balls.BallSim;
import org.bc4hstem.lab.balls.FieldSetup;
import org.bc4hstem.lab.mechanisms.LabTelemetry;
import org.bc4hstem.lab.mechanisms.led.LedStrip;
import org.bc4hstem.lab.mechanisms.servo.LabServo;
import org.bc4hstem.lab.mechanisms.turret.TurretModel;
import org.bc4hstem.lab.mechanisms.turret.TurretMotor;
import org.bc4hstem.lab.mechanisms.turret.TurretView;
import org.bc4hstem.lab.mechanisms.flywheel.FlywheelModel;
import org.bc4hstem.lab.mechanisms.flywheel.FlywheelMotor;
import org.bc4hstem.lab.profile.ProfileLoader;
import org.bc4hstem.lab.profile.RobotProfile;
import org.dyn4j.geometry.Transform;
import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;
import org.firstinspires.ftc.robotcore.external.navigation.DistanceUnit;
import org.firstinspires.ftc.robotcore.external.navigation.Pose2D;
import org.firstinspires.ftc.robotcore.external.navigation.UnnormalizedAngleUnit;
import virtual_robot.controller.BotConfig;
import virtual_robot.controller.VirtualField;
import virtual_robot.controller.VirtualRobotController;
import virtual_robot.util.Vel2D;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Partytime lab: one simulator robot for every team robot, built from a robot profile
 * ({@code robot-profiles/<id>.json}) instead of hard-coded Java.
 *
 * <p>The drivetrain is upstream's physics-based mecanum model (the one virtual_robot recommends for
 * Pedro Pathing). The profile's hardware names (e.g. "frontLeft", "odo", "launcher") are registered
 * <em>in addition to</em> upstream's own names, so the team's real TeamCode runs unchanged.
 *
 * <p>Lives in {@code virtual_robot.robots.classes} because that's where the simulator looks for robots.
 * It stays in the lab, not in the virtual_robot fork, so upstream updates never conflict.
 */
@BotConfig(name = "Partytime Profile Bot", filename = "partytime_profile_bot")
public class PartytimeProfileBot extends DynamicMecanumBase {

    /** Upstream's drive motor names, by wheel position. */
    private static final Map<String, String> UPSTREAM_WHEEL_NAMES = Map.of(
            "frontLeft", "front_left_motor",
            "frontRight", "front_right_motor",
            "backLeft", "back_left_motor",
            "backRight", "back_right_motor");

    private static RobotProfile profile;

    private final List<DcMotorExImpl> mechanismMotors = new ArrayList<>();
    private final List<CRServoImpl> mechanismCrServos = new ArrayList<>();
    private final List<LabServo> mechanismServos = new ArrayList<>();
    private final Map<String, HardwareDevice> mechanismsByName = new java.util.HashMap<>();
    private final List<LedStrip> ledStrips = new ArrayList<>();
    private final List<TurretMotor> turrets = new ArrayList<>();
    private TurretView turretView;   // the first turret, drawn on the robot
    private BallSim balls;

    @FXML private Rectangle chassis;
    @FXML private Text badge;
    @FXML private Group ledLayer;
    @FXML private Group turretLayer;

    public PartytimeProfileBot() {
        super(MotorType.valueOf(profile().drivetrain.motorType));
    }

    /** The selected profile, loaded once. Profile mistakes fail here with a readable message. */
    static synchronized RobotProfile profile() {
        if (profile == null) {
            profile = ProfileLoader.loadSelected();
            System.out.println("Partytime lab: robot profile \"" + profile.name + "\" (" + profile.id + ")");
        }
        return profile;
    }

    @Override
    public void initialize() {
        super.initialize();
        RobotProfile p = profile();
        if (chassis != null && p.color != null) chassis.setFill(Color.web(p.color));
        if (badge != null) badge.setText(p.name.substring(0, 1).toUpperCase());
        balls = createBalls(p);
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
        Platform.runLater(this::updateDisplay);   // show the field balls before INIT
    }

    /** Game pieces: field balls from field/field.json, and the robot's ball path from its profile. */
    private BallSim createBalls(RobotProfile p) {
        FieldSetup field = FieldSetup.loadSelected();
        RobotProfile.Balls cfg = p.balls;
        java.util.function.DoubleSupplier intake = null;
        LabServo gate = null;
        FlywheelMotor launcher = null;
        if (cfg != null) {
            if (cfg.intake != null && mechanismsByName.get(cfg.intake) instanceof com.qualcomm.robotcore.hardware.DcMotorSimple m) intake = m::getPower;
            if (cfg.gate != null && mechanismsByName.get(cfg.gate) instanceof LabServo s) gate = s;
            if (cfg.launcher != null && mechanismsByName.get(cfg.launcher) instanceof FlywheelMotor f) launcher = f;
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

    @Override
    protected void createHardwareMap() {
        super.createHardwareMap();   // upstream drivetrain, IMU, Pinpoint, sensors under upstream names
        RobotProfile p = profile();

        hardwareMap.setActive(true);
        try {
            // Team names for the drive motors and the Pinpoint point at the same simulated devices.
            for (Map.Entry<String, String> wheel : p.drivetrain.motors.entrySet()) {
                alias(UPSTREAM_WHEEL_NAMES.get(wheel.getKey()), wheel.getValue());
            }
            if ("pinpoint".equals(p.localizer.type)) {
                // Swap upstream's Pinpoint for one that can also place the robot at the OpMode's start pose.
                HardwareDevice upstream = hardwareMap.get(HardwareDevice.class, "pinpoint");
                hardwareMap.remove("pinpoint", upstream);
                StartPosePinpoint pinpoint = new StartPosePinpoint(this);
                hardwareMap.put("pinpoint", pinpoint);
                if (!"pinpoint".equals(p.localizer.name)) hardwareMap.put(p.localizer.name, pinpoint);
            }
        } finally {
            hardwareMap.setActive(false);
        }

        // Mechanisms from the profile. "flywheel" has a physical model; the others are still upstream's generic actuators.
        LabTelemetry.clear();
        DcMotorControllerImpl controller = motorController1;
        int port = 0;
        for (RobotProfile.Mechanism m : p.mechanisms) {
            switch (m.type) {
                case "motor" -> {
                    if (port == 4) { controller = new DcMotorControllerImpl(); port = 0; }
                    DcMotorExImpl motor = new DcMotorExImpl(MotorType.valueOf(m.motorType), controller, port++);
                    mechanismMotors.add(motor);
                    hardwareMap.put(m.name, motor);
                }
                case "flywheel" -> {
                    if (port == 4) { controller = new DcMotorControllerImpl(); port = 0; }
                    double ball = (m.flywheel == null ? new RobotProfile.Flywheel() : m.flywheel).ballMassG / 1000;
                    FlywheelMotor flywheel = new FlywheelMotor(m.name, MotorType.valueOf(m.motorType), controller, port++,
                            FlywheelModel.fromProfile(m, p.batteryVoltsOrDefault()), ball);
                    mechanismMotors.add(flywheel);
                    hardwareMap.put(m.name, flywheel);
                    System.out.printf("Partytime lab: %s is a flywheel: top speed about %.0f ticks/s on %.1f V, spin-up time constant %.2f s%n",
                            m.name, flywheel.model().topTicksPerSecond(), p.batteryVoltsOrDefault(), flywheel.model().timeConstant());
                }
                case "servo" -> {
                    LabServo servo = new LabServo(m.rangeDegrees == null ? 270 : m.rangeDegrees,
                            m.secondsPer60Degrees == null ? 0.14 : m.secondsPer60Degrees);
                    mechanismServos.add(servo);
                    hardwareMap.put(m.name, servo);
                }
                case "crservo" -> {
                    CRServoImpl crServo = new CRServoImpl(m.maxDegreesPerSecond == null ? 360 : m.maxDegreesPerSecond);
                    mechanismCrServos.add(crServo);
                    hardwareMap.put(m.name, crServo);
                }
                case "led" -> {
                    LedStrip strip = new LedStrip(m.led);
                    ledStrips.add(strip);
                    hardwareMap.put(m.name, strip.driver());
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
                    hardwareMap.put(m.name, turret);
                    System.out.printf("Partytime lab: %s is a turret: %.1f ticks/rev × %s gear ratio ÷ 360 = %.3f ticks per turret degree; "
                                    + "hard stops %.0f° and %.0f°, starts at %.0f°%s%n",
                            m.name, type.TICKS_PER_ROTATION, trim(model.gearRatio()), model.ticksPerDegree(),
                            model.minAngleDeg(), model.maxAngleDeg(), model.startAngleDeg(),
                            turrets.size() > 1 ? " (only the first turret is drawn)" : "");
                }
                default -> throw new IllegalStateException("validated profile has unknown mechanism type " + m.type);
            }
        }
        hardwareMap.setActive(true);
        try {
            for (RobotProfile.Mechanism m : p.mechanisms) mechanismsByName.put(m.name, hardwareMap.get(HardwareDevice.class, m.name));
        } finally {
            hardwareMap.setActive(false);
        }
        System.out.println("Partytime lab: hardware names on this robot: "
                + new java.util.TreeSet<>(hardwareMap.keySet(HardwareDevice.class)));
    }

    private static String trim(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    private void alias(String upstreamName, String teamName) {
        if (upstreamName.equals(teamName)) return;
        HardwareDevice device = hardwareMap.get(HardwareDevice.class, upstreamName);
        hardwareMap.put(teamName, device);
    }

    @Override
    public synchronized void updateStateAndSensors(double millis) {
        super.updateStateAndSensors(millis);
        RobotProfile.Balls cfg = profile().balls;
        HardwareDevice feeder = cfg == null || cfg.feeder == null ? null : mechanismsByName.get(cfg.feeder);
        for (DcMotorExImpl motor : mechanismMotors) {
            double ticks = motor.update(millis);
            if (motor == feeder && balls != null) {
                double turned = ticks / motor.MOTOR_TYPE.TICKS_PER_ROTATION * 360;
                balls.addFeederDegrees(motor.getDirection() == com.qualcomm.robotcore.hardware.DcMotorSimple.Direction.REVERSE ? -turned : turned);
            }
        }
        for (CRServoImpl crServo : mechanismCrServos) {
            double degrees = crServo.updatePositionDegrees(millis);
            if (crServo == feeder && balls != null) balls.addFeederDegrees(degrees);
        }
        for (LabServo servo : mechanismServos) servo.update(millis);
        if (balls != null) {
            balls.setOpModeState(opModeStarted(), opModeIsAutonomous(), opModeLoaded());
            org.dyn4j.geometry.Vector2 v = chassisBody == null ? new org.dyn4j.geometry.Vector2() : chassisBody.getLinearVelocity();
            balls.step(millis, x / VirtualField.PIXELS_PER_METER, y / VirtualField.PIXELS_PER_METER, headingRadians,
                    v.x, v.y, botWidth / 2 / VirtualField.PIXELS_PER_METER);
        }
    }

    @Override
    public synchronized void updateDisplay() {
        super.updateDisplay();
        if (turretView != null) { TurretMotor t = turrets.get(0); turretView.draw(t.angleDeg(), t.atStop()); }
        if (balls != null) balls.updateDisplay(fieldPane, VirtualField.HALF_FIELD_WIDTH + x, VirtualField.HALF_FIELD_WIDTH - y);
    }

    @Override
    public void powerDownAndReset() {
        super.powerDownAndReset();
        for (DcMotorExImpl motor : mechanismMotors) motor.stopAndReset();
        for (LabServo servo : mechanismServos) servo.reset();
        for (LedStrip strip : ledStrips) strip.powerDown();   // no signal: the Blinkin goes back to its idle pattern
        if (balls != null) {
            balls.stopMatch();          // a period still running is scored as it stands
            balls.resetAtNextStep();
        }   // where the balls ended stays visible until the next INIT
    }

    @Override
    public void removeFromDisplay(javafx.scene.layout.Pane fieldPane) {
        for (LedStrip strip : ledStrips) strip.detach();
        super.removeFromDisplay(fieldPane);
    }

    // ---- Snap to start pose ----------------------------------------------------------------------

    private static final FieldFrame START_FRAME = FieldFrame.selected();

    /**
     * Moves the robot on the field to the pose an OpMode gives its localizer (e.g. Pedro's
     * {@code follower.setPose(start)}), so what you see matches where the program thinks it is.
     * Only before START: during a match a pose update is a correction, not a teleport.
     */
    synchronized void snapTo(Pose2D programPose) {
        if (START_FRAME == FieldFrame.OFF || opModeStarted()) return;
        double[] sim = START_FRAME.toSimulator(programPose.getX(DistanceUnit.INCH), programPose.getY(DistanceUnit.INCH),
                programPose.getHeading(AngleUnit.RADIANS));
        x = sim[0] * VirtualField.PIXELS_PER_INCH;
        y = sim[1] * VirtualField.PIXELS_PER_INCH;
        headingRadians = sim[2];
        constrainToBoundaries();
        if (chassisBody != null) {
            Transform t = new Transform();
            t.rotate(headingRadians);
            t.translate(x / VirtualField.PIXELS_PER_METER, y / VirtualField.PIXELS_PER_METER);
            chassisBody.setTransform(t);
            chassisBody.setLinearVelocity(0, 0);
            chassisBody.setAngularVelocity(0);
            chassisBody.clearAccumulatedForce();
            chassisBody.clearAccumulatedTorque();
        }
        Vel2D still = new Vel2D(DistanceUnit.METER, 0, 0, UnnormalizedAngleUnit.RADIANS, 0);
        CommonOdometry.getInstance().update(new Pose2D(DistanceUnit.METER, x / VirtualField.PIXELS_PER_METER,
                y / VirtualField.PIXELS_PER_METER, AngleUnit.RADIANS, headingRadians), still, still);
        Platform.runLater(this::updateDisplay);
        System.out.printf("Partytime lab: placed robot at start pose x=%.1f in, y=%.1f in, heading=%.0f deg%n",
                programPose.getX(DistanceUnit.INCH), programPose.getY(DistanceUnit.INCH),
                programPose.getHeading(AngleUnit.DEGREES));
    }

    private static boolean opModeStarted() {
        try {
            Field f = VirtualRobotController.class.getDeclaredField("opModeStarted");
            f.setAccessible(true);
            return f.getBoolean(controller);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return true;   // unsure: never teleport
        }
    }

    private static Field opModeField;

    /** An OpMode is loaded (INIT pressed and not yet stopped). */
    private static boolean opModeLoaded() {
        try {
            if (opModeField == null) {
                Field f = VirtualRobotController.class.getDeclaredField("opMode");
                f.setAccessible(true);
                opModeField = f;
            }
            return opModeField.get(controller) != null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return true;
        }
    }

    /** The running OpMode is an {@code @Autonomous}: the match clock runs AUTO (0:30) instead of TELEOP (2:00). */
    private static boolean opModeIsAutonomous() {
        try {
            if (opModeField == null) {
                Field f = VirtualRobotController.class.getDeclaredField("opMode");
                f.setAccessible(true);
                opModeField = f;
            }
            Object op = opModeField.get(controller);
            return op != null && op.getClass().isAnnotationPresent(com.qualcomm.robotcore.eventloop.opmode.Autonomous.class);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    /** The simulated Pinpoint, plus: a start pose set before START also places the robot there. */
    static final class StartPosePinpoint extends GoBildaPinpointDriverInternal {
        private final PartytimeProfileBot bot;
        private boolean resetting;

        StartPosePinpoint(PartytimeProfileBot bot) { this.bot = bot; }

        @Override
        public synchronized void setPosition(Pose2D pos) {
            if (!resetting) bot.snapTo(pos);   // a reset to 0,0,0 means "count from here", not "go to the corner"
            super.setPosition(pos);
        }

        @Override
        public synchronized void resetPosAndIMU() {
            resetting = true;
            try { super.resetPosAndIMU(); } finally { resetting = false; }
        }
    }
}
