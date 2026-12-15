package virtual_robot.robots.classes;

import com.qualcomm.robotcore.hardware.configuration.MotorType;
import javafx.fxml.FXML;
import javafx.scene.Group;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import org.bc4hstem.lab.profile.RobotProfile;
import org.firstinspires.ftc.robotcore.external.navigation.Pose2D;
import virtual_robot.controller.BotConfig;

import java.util.Map;

/**
 * Partytime lab: one simulator robot for every team <b>mecanum</b> robot, built from a robot profile
 * ({@code robot-profiles/<id>.json}) instead of hard-coded Java. Tank robots use {@link PartytimeTankBot};
 * the simulator picks the right one from the profile's {@code drivetrain.type}.
 *
 * <p>The drivetrain is upstream's physics-based mecanum model (the one virtual_robot recommends for
 * Pedro Pathing). The profile's hardware names (e.g. "frontLeft", "odo", "launcher") are registered
 * <em>in addition to</em> upstream's own names, so the team's real TeamCode runs unchanged. Everything
 * besides the wheels (mechanisms, game pieces, Pinpoint, start pose) is in {@link ProfileParts}.
 *
 * <p>Lives in {@code virtual_robot.robots.classes} because that's where the simulator looks for robots.
 * It stays in the lab, not in the virtual_robot fork, so upstream updates never conflict.
 */
@BotConfig(name = "Partytime Profile Bot", filename = "partytime_profile_bot")
public class PartytimeProfileBot extends DynamicMecanumBase implements ProfileParts.Placeable {

    /** Upstream's drive motor names, by wheel position. */
    private static final Map<String, String> UPSTREAM_WHEEL_NAMES = Map.of(
            "frontLeft", "front_left_motor",
            "frontRight", "front_right_motor",
            "backLeft", "back_left_motor",
            "backRight", "back_right_motor");

    private final ProfileParts parts;

    @FXML private Rectangle chassis;
    @FXML private Text badge;
    @FXML private Group ledLayer;
    @FXML private Group turretLayer;

    public PartytimeProfileBot() {
        super(MotorType.valueOf(mecanumProfile().drivetrain.motorType));
        parts = new ProfileParts(ProfileParts.profile(), controller);
    }

    private static RobotProfile mecanumProfile() {
        RobotProfile p = ProfileParts.profile();
        if (p.drivetrain.isTank()) {
            throw new IllegalStateException("Robot profile \"" + p.id + "\" is a tank robot: pick \"Partytime Tank Bot\" in the robot list");
        }
        return p;
    }

    @Override
    public void initialize() {
        super.initialize();
        parts.initialize(world, chassis, badge, ledLayer, turretLayer);
        ProfileParts.runLaterIfShown(this::updateDisplay);   // show the field balls before INIT
    }

    @Override
    protected void createHardwareMap() {
        super.createHardwareMap();   // upstream drivetrain, IMU, Pinpoint, sensors under upstream names
        ProfileParts.aliasDriveMotors(hardwareMap, parts.profileInUse(), UPSTREAM_WHEEL_NAMES);
        parts.addPinpoints(hardwareMap, this);
        parts.addMechanisms(hardwareMap, motorController1);
    }

    @Override
    public synchronized void updateStateAndSensors(double millis) {
        super.updateStateAndSensors(millis);
        parts.update(millis, x, y, headingRadians, chassisBody, botWidth);
    }

    @Override
    public synchronized void updateDisplay() {
        if (displayGroup == null) return;   // not on screen (tests)
        super.updateDisplay();
        parts.updateDisplay(fieldPane, x, y);
    }

    @Override
    public void powerDownAndReset() {
        super.powerDownAndReset();
        parts.powerDownAndReset();
    }

    @Override
    public void removeFromDisplay(javafx.scene.layout.Pane fieldPane) {
        parts.removeFromDisplay();
        super.removeFromDisplay(fieldPane);
    }

    /** Puts the robot at the OpMode's start pose (only before START). See {@link ProfileParts#startPoseInPixels}. */
    @Override
    public synchronized void snapTo(Pose2D programPose) {
        double[] at = parts.startPoseInPixels(programPose);
        if (at == null) return;
        x = at[0];
        y = at[1];
        headingRadians = at[2];
        constrainToBoundaries();
        ProfileParts.placeBody(chassisBody, x, y, headingRadians, programPose);
        ProfileParts.runLaterIfShown(this::updateDisplay);
    }

    /** For tests and tools: the game pieces on this robot and field. */
    org.bc4hstem.lab.balls.BallSim balls() { return parts.balls(); }
}
