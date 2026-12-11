package virtual_robot.robots.classes;

import com.qualcomm.robotcore.hardware.CRServoImpl;
import com.qualcomm.robotcore.hardware.DcMotorControllerImpl;
import com.qualcomm.robotcore.hardware.DcMotorExImpl;
import com.qualcomm.robotcore.hardware.HardwareDevice;
import com.qualcomm.robotcore.hardware.ServoImpl;
import com.qualcomm.robotcore.hardware.configuration.MotorType;
import javafx.fxml.FXML;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import org.bc4hstem.lab.profile.ProfileLoader;
import org.bc4hstem.lab.profile.RobotProfile;
import virtual_robot.controller.BotConfig;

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

    @FXML private Rectangle chassis;
    @FXML private Text badge;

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
            if ("pinpoint".equals(p.localizer.type)) alias("pinpoint", p.localizer.name);
        } finally {
            hardwareMap.setActive(false);
        }

        // Mechanisms from the profile. Step 5 replaces these generic actuators with physical models.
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
                case "servo" -> hardwareMap.put(m.name, new ServoImpl());
                case "crservo" -> {
                    CRServoImpl crServo = new CRServoImpl(m.maxDegreesPerSecond == null ? 360 : m.maxDegreesPerSecond);
                    mechanismCrServos.add(crServo);
                    hardwareMap.put(m.name, crServo);
                }
                default -> throw new IllegalStateException("validated profile has unknown mechanism type " + m.type);
            }
        }
        System.out.println("Partytime lab: hardware names on this robot: "
                + new java.util.TreeSet<>(hardwareMap.keySet(HardwareDevice.class)));
    }

    private void alias(String upstreamName, String teamName) {
        if (upstreamName.equals(teamName)) return;
        HardwareDevice device = hardwareMap.get(HardwareDevice.class, upstreamName);
        hardwareMap.put(teamName, device);
    }

    @Override
    public synchronized void updateStateAndSensors(double millis) {
        super.updateStateAndSensors(millis);
        for (DcMotorExImpl motor : mechanismMotors) motor.update(millis);
        for (CRServoImpl crServo : mechanismCrServos) crServo.updatePositionDegrees(millis);
    }

    @Override
    public void powerDownAndReset() {
        super.powerDownAndReset();
        for (DcMotorExImpl motor : mechanismMotors) motor.stopAndReset();
    }
}
