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
 * Partytime lab: one simulator robot for every team <b>tank</b> (two-wheel differential) robot, built from a robot
 * profile whose {@code drivetrain.type} is "tank". The simulator picks it automatically for such a profile.
 *
 * <p>The drivetrain is {@link TankDriveBase}; the profile's motor names ("left"/"right" in the profile, e.g.
 * "leftDrive") point at its "left_motor" and "right_motor". The IMU is "imu". Everything besides the wheels
 * (mechanisms, game pieces, Pinpoint, start pose) is the same as on the mecanum robot: see {@link ProfileParts}.
 */
@BotConfig(name = "Partytime Tank Bot", filename = "partytime_tank_bot")
public class PartytimeTankBot extends TankDriveBase implements ProfileParts.Placeable {

    /** Upstream's drive motor names, by wheel position. */
    private static final Map<String, String> UPSTREAM_WHEEL_NAMES = Map.of(
            "left", "left_motor",
            "right", "right_motor");

    private final ProfileParts parts;

    @FXML private Rectangle chassis;
    @FXML private Text badge;
    @FXML private Group ledLayer;
    @FXML private Group turretLayer;

    public PartytimeTankBot() {
        super(MotorType.valueOf(tankProfile().drivetrain.motorType),
                tankProfile().drivetrain.wheelDiameterInOrDefault(), tankProfile().drivetrain.trackWidthInOrDefault(),
                tankProfile().drivetrain.rightMotorReversed());
        parts = new ProfileParts(ProfileParts.profile(), controller);
    }

    private static RobotProfile tankProfile() {
        RobotProfile p = ProfileParts.profile();
        if (!p.drivetrain.isTank()) {
            throw new IllegalStateException("Robot profile \"" + p.id + "\" is a " + p.drivetrain.type
                    + " robot: pick \"Partytime Profile Bot\" in the robot list");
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
        super.createHardwareMap();   // tank drivetrain, IMU, sensors under upstream names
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
