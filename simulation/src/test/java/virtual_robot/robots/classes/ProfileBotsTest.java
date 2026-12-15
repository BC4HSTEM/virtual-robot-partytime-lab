package virtual_robot.robots.classes;

import com.qualcomm.hardware.gobilda.GoBildaPinpointDriver;
import com.qualcomm.robotcore.hardware.CRServo;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.DcMotorSimple;
import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.hardware.IMU;
import org.bc4hstem.lab.field.FieldFrame;
import org.bc4hstem.lab.profile.ProfileLoader;
import org.bc4hstem.lab.profile.RobotProfile;
import org.dyn4j.dynamics.Body;
import org.dyn4j.world.World;
import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;
import org.firstinspires.ftc.robotcore.external.navigation.DistanceUnit;
import org.firstinspires.ftc.robotcore.external.navigation.Pose2D;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import virtual_robot.controller.VirtualBot;
import virtual_robot.controller.VirtualField;
import virtual_robot.controller.VirtualRobotController;

import java.io.StringReader;
import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The profile robots (tank and mecanum) built and driven in a real physics world, without a window: the
 * simulator's controller is stood in for by a bare object holding just the physics world.
 */
class ProfileBotsTest {

    private static final String TANK = """
            {
              "id": "tanky", "name": "Tanky", "color": "#3ddc97",
              "drivetrain": { "type": "tank", "motorType": "Gobilda192",
                "motors": { "left": "leftDrive", "right": "rightDrive" } },
              "localizer": { "type": "driveEncoders" },
              "mechanisms": [
                { "type": "motor", "name": "intake", "motorType": "Gobilda192" },
                { "type": "crservo", "name": "feeder" },
                { "type": "flywheel", "name": "launcher", "motorType": "RevUltraPlanetaryOneToOne" }
              ],
              "balls": { "capacity": 3, "preload": 3, "intake": "intake", "feeder": "feeder", "launcher": "launcher",
                "launchSide": "front" }
            }""";

    private static final String MECANUM = """
            {
              "id": "green", "name": "Green Bot",
              "drivetrain": { "type": "mecanum", "motorType": "Gobilda192",
                "motors": { "frontLeft": "frontLeft", "frontRight": "frontRight", "backLeft": "backLeft", "backRight": "backRight" } },
              "localizer": { "type": "pinpoint", "name": "odo" }
            }""";

    private World<Body> world;

    @BeforeEach
    void fakeSimulatorWindow() throws Exception {
        Field unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        sun.misc.Unsafe unsafe = (sun.misc.Unsafe) unsafeField.get(null);
        // Skips the window's own setup (it loads the field picture, which needs a screen).
        VirtualRobotController controller = (VirtualRobotController) unsafe.allocateInstance(VirtualRobotController.class);
        world = new World<>();
        world.setGravity(World.ZERO_GRAVITY);
        Field w = VirtualRobotController.class.getDeclaredField("world");
        w.setAccessible(true);
        w.set(controller, world);
        // The colour sensor reads the field picture: a plain grey field instead.
        Field pixels = VirtualRobotController.class.getDeclaredField("pixelReader");
        pixels.setAccessible(true);
        pixels.set(controller, java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{javafx.scene.image.PixelReader.class},
                (proxy, method, args) -> method.getName().equals("getColor") ? javafx.scene.paint.Color.GRAY : null));
        Field c = VirtualBot.class.getDeclaredField("controller");
        c.setAccessible(true);
        c.set(null, controller);
        com.qualcomm.hardware.CommonOdometry.internalReset();
    }

    @AfterEach
    void forgetProfile() {
        ProfileParts.useProfile(null);
    }

    private static RobotProfile profile(String json) {
        return ProfileLoader.parse(new StringReader(json), "test.json");
    }

    private <T extends VirtualBot> T build(String json, Class<T> type) throws Exception {
        RobotProfile p = profile(json);
        ProfileParts.useProfile(p);
        assertEquals(type, ProfileBots.botClassFor(p));
        T bot = type.getDeclaredConstructor().newInstance();
        bot.initialize();
        bot.getHardwareMap().setActive(true);   // as after INIT
        return bot;
    }

    private void run(VirtualBot bot, double seconds) {
        for (int i = 0; i < seconds * 50; i++) {
            world.updatev(0.02);
            bot.updateStateAndSensors(20);
        }
    }

    private static double inches(double pixels) {
        return pixels / VirtualField.PIXELS_PER_INCH;
    }

    @Test
    void theProfileChoosesTheRobot() {
        assertEquals(PartytimeTankBot.class, ProfileBots.botClassFor(profile(TANK)));
        assertEquals(PartytimeProfileBot.class, ProfileBots.botClassFor(profile(MECANUM)));
    }

    @Test
    void tankDrivesForwardAndItsEncodersCount() throws Exception {
        PartytimeTankBot bot = build(TANK, PartytimeTankBot.class);
        HardwareMap hw = bot.getHardwareMap();
        DcMotorEx left = hw.get(DcMotorEx.class, "leftDrive");
        DcMotorEx right = hw.get(DcMotorEx.class, "rightDrive");
        assertSame(hw.get(DcMotorEx.class, "left_motor"), left, "team name and upstream name are the same motor");
        left.setDirection(DcMotorSimple.Direction.REVERSE);
        left.setPower(0.5);
        right.setPower(0.5);
        run(bot, 1.0);

        assertTrue(inches(bot.getY()) > 15, "drove forward (up the screen): y = " + inches(bot.getY()) + " in");
        assertEquals(0, inches(bot.getX()), 0.5, "no sideways drift");
        assertEquals(0, bot.getHeadingRadians(), 0.02, "straight");
        assertTrue(left.getCurrentPosition() > 400, "left encoder counts forward: " + left.getCurrentPosition());
        assertTrue(right.getCurrentPosition() > 400, "right encoder counts forward: " + right.getCurrentPosition());
        assertEquals(left.getCurrentPosition(), right.getCurrentPosition(), 5);
        assertTrue(right.getVelocity() > 0, "velocity in ticks/s");
        // ticks match the distance on 4 in wheels
        double ticksPerInch = 537.6 / (Math.PI * 4);
        assertEquals(inches(bot.getY()), right.getCurrentPosition() / ticksPerInch, 1.0);
    }

    @Test
    void tankTurnsInPlaceAndTheImuSeesIt() throws Exception {
        PartytimeTankBot bot = build(TANK, PartytimeTankBot.class);
        HardwareMap hw = bot.getHardwareMap();
        IMU imu = hw.get(IMU.class, "imu");
        DcMotorEx left = hw.get(DcMotorEx.class, "leftDrive");
        DcMotorEx right = hw.get(DcMotorEx.class, "rightDrive");
        left.setDirection(DcMotorSimple.Direction.REVERSE);
        left.setPower(-0.3);
        right.setPower(0.3);
        run(bot, 0.5);
        left.setPower(0);
        right.setPower(0);
        run(bot, 0.2);
        Thread.sleep(30);   // the simulated IMU answers 10 ms late
        run(bot, 0.02);

        double heading = bot.getHeadingRadians();
        assertTrue(heading > 0.3, "turned counter-clockwise (left): " + Math.toDegrees(heading) + "°");
        assertEquals(0, inches(Math.hypot(bot.getX(), bot.getY())), 0.5, "turned in place");
        assertTrue(left.getCurrentPosition() < 0 && right.getCurrentPosition() > 0);
        assertEquals(heading, imu.getRobotYawPitchRollAngles().getYaw(AngleUnit.RADIANS), 0.02);
    }

    @Test
    void simStartPosePlacesATankRobot() throws Exception {
        PartytimeTankBot bot = build(TANK, PartytimeTankBot.class);
        GoBildaPinpointDriver start = bot.getHardwareMap().get(GoBildaPinpointDriver.class, ProfileParts.SIM_START_POSE);
        start.setPosition(new Pose2D(DistanceUnit.INCH, 24, 36, AngleUnit.DEGREES, 90));

        double[] expected = FieldFrame.PEDRO.toSimulator(24, 36, Math.PI / 2);
        assertEquals(expected[0], inches(bot.getX()), 0.01);
        assertEquals(expected[1], inches(bot.getY()), 0.01);
        assertEquals(expected[2], bot.getHeadingRadians(), 1e-6);
        run(bot, 0.2);
        assertEquals(expected[0], inches(bot.getX()), 0.1, "the physics body moved too, so it stays there");
        assertEquals(expected[1], inches(bot.getY()), 0.1);
    }

    @Test
    void simStartPoseLeavesTheMecanumPinpointReading() throws Exception {
        PartytimeProfileBot bot = build(MECANUM, PartytimeProfileBot.class);
        GoBildaPinpointDriver odo = bot.getHardwareMap().get(GoBildaPinpointDriver.class, "odo");
        GoBildaPinpointDriver start = bot.getHardwareMap().get(GoBildaPinpointDriver.class, ProfileParts.SIM_START_POSE);
        assertNotSame(odo, start);

        odo.setPosition(new Pose2D(DistanceUnit.INCH, 10, 20, AngleUnit.DEGREES, 0));   // the team's odometry
        start.setPosition(new Pose2D(DistanceUnit.INCH, 30, 40, AngleUnit.DEGREES, 0)); // the simulator-only placer
        double[] expected = FieldFrame.PEDRO.toSimulator(30, 40, 0);
        assertEquals(expected[0], inches(bot.getX()), 0.01, "simStartPose placed the robot");
        assertEquals(expected[1], inches(bot.getY()), 0.01);

        run(bot, 0.1);
        odo.update();
        assertEquals(10, odo.getPosition().getX(DistanceUnit.INCH), 0.1, "odo still reads what the team set");
        assertEquals(20, odo.getPosition().getY(DistanceUnit.INCH), 0.1);
    }

    @Test
    void aRobotWithoutAGateLaunchesStraightThrough() throws Exception {
        RobotProfile p = profile(TANK);
        assertNull(p.balls.gate, "no \"gate\" in the profile means no gate");
        PartytimeTankBot bot = build(TANK, PartytimeTankBot.class);
        HardwareMap hw = bot.getHardwareMap();
        assertEquals(3, bot.balls().held());
        hw.get(DcMotorEx.class, "launcher").setPower(1);
        run(bot, 2.0);   // spin up
        hw.get(CRServo.class, "feeder").setPower(1);
        run(bot, 1.0);
        assertTrue(bot.balls().held() < 3, "pieces were fed and launched with no gate in the way: " + bot.balls().held() + " left");
    }
}
