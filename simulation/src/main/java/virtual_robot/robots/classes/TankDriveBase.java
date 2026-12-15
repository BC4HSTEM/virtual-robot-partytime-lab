package virtual_robot.robots.classes;

import com.qualcomm.hardware.CommonOdometry;
import com.qualcomm.hardware.bosch.BNO055IMUImpl;
import com.qualcomm.hardware.bosch.BNO055IMUNew;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.DcMotorExImpl;
import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.hardware.configuration.MotorType;
import javafx.scene.input.MouseEvent;
import org.dyn4j.dynamics.Body;
import org.dyn4j.geometry.MassType;
import org.dyn4j.geometry.Vector2;
import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;
import org.firstinspires.ftc.robotcore.external.navigation.DistanceUnit;
import org.firstinspires.ftc.robotcore.external.navigation.Pose2D;
import org.firstinspires.ftc.robotcore.external.navigation.UnnormalizedAngleUnit;
import virtual_robot.config.Config;
import virtual_robot.controller.Filters;
import virtual_robot.controller.VirtualBot;
import virtual_robot.controller.VirtualField;
import virtual_robot.controller.VirtualRobotController;
import virtual_robot.util.AngleUtils;
import virtual_robot.util.Vel2D;

/**
 * Partytime lab: a physics-based tank (two-wheel differential) drivetrain, the tank counterpart of upstream's
 * {@link DynamicMecanumBase}. Based on upstream's {@code TwoWheelPhysicsBase}, plus what the lab needs: the
 * profile's motor model, wheel size and track width, and the shared odometry the Pinpoint reads.
 *
 * <p>Hardware, under upstream's names: "left_motor", "right_motor" (with encoders), "imu" (use it through the
 * SDK's {@code IMU} interface, or the older {@code BNO055IMU}), "color_sensor" and four distance sensors.
 *
 * <p>How it drives: each wheel rolls at the speed its motor turns, the robot can't slide sideways, and the wheels
 * push the robot (with friction limits) toward that speed and turn rate. As on a real robot, positive power on a
 * FORWARD motor turns the left wheel backward, so TeamCode reverses the left motor (as for mecanum). A robot
 * whose motors or gears are mounted the other way round reverses the right motor instead (the profile's
 * {@code drivetrain.reversedMotor}).
 */
public abstract class TankDriveBase extends VirtualBot {

    public final MotorType MOTOR_TYPE;
    private final double wheelDiameterMeters;
    private final double trackWidthMeters;
    /** +1 or -1 per side: which way a FORWARD motor's positive power rolls that wheel (+ = robot forward). */
    private final double leftSign, rightSign;

    private DcMotorExImpl leftMotor;
    private DcMotorExImpl rightMotor;
    private BNO055IMUImpl imu;
    private BNO055IMUNew imuNew;
    private VirtualRobotController.ColorSensorImpl colorSensor;
    private VirtualRobotController.DistanceSensorImpl[] distanceSensors;
    private final CommonOdometry odo = CommonOdometry.getInstance();

    /** Most friction force one wheel can put on the floor, newtons. */
    private double maxWheelForce;

    protected TankDriveBase(MotorType driveMotorType, double wheelDiameterInches, double trackWidthInches) {
        this(driveMotorType, wheelDiameterInches, trackWidthInches, false);
    }

    /** @param rightMotorReversed true when TeamCode reverses the right motor (not the left) to drive forward */
    protected TankDriveBase(MotorType driveMotorType, double wheelDiameterInches, double trackWidthInches,
                            boolean rightMotorReversed) {
        super();
        leftSign = rightMotorReversed ? 1 : -1;
        rightSign = -leftSign;
        MOTOR_TYPE = driveMotorType;
        wheelDiameterMeters = wheelDiameterInches / VirtualField.INCHES_PER_METER;
        trackWidthMeters = trackWidthInches / VirtualField.INCHES_PER_METER;
    }

    @Override
    public void initialize() {
        super.initialize();
        hardwareMap.setActive(true);
        leftMotor = (DcMotorExImpl) hardwareMap.get(DcMotorEx.class, "left_motor");
        rightMotor = (DcMotorExImpl) hardwareMap.get(DcMotorEx.class, "right_motor");
        distanceSensors = new VirtualRobotController.DistanceSensorImpl[]{
                hardwareMap.get(VirtualRobotController.DistanceSensorImpl.class, "front_distance"),
                hardwareMap.get(VirtualRobotController.DistanceSensorImpl.class, "left_distance"),
                hardwareMap.get(VirtualRobotController.DistanceSensorImpl.class, "back_distance"),
                hardwareMap.get(VirtualRobotController.DistanceSensorImpl.class, "right_distance")
        };
        imu = hardwareMap.get(BNO055IMUImpl.class, "imu");
        imuNew = hardwareMap.get(BNO055IMUNew.class, "imu");
        colorSensor = (VirtualRobotController.ColorSensorImpl) hardwareMap.colorSensor.get("color_sensor");
        hardwareMap.setActive(false);
        // Each wheel carries half the robot's weight.
        maxWheelForce = 9.8 * chassisBody.getMass().getMass() * Config.FIELD_FRICTION_COEFF / 2.0;
    }

    /** The drivetrain, IMU and sensors. Subclasses add more after calling {@code super.createHardwareMap()}. */
    @Override
    protected void createHardwareMap() {
        hardwareMap = new HardwareMap();
        hardwareMap.put("left_motor", new DcMotorExImpl(MOTOR_TYPE, motorController0, 0));
        hardwareMap.put("right_motor", new DcMotorExImpl(MOTOR_TYPE, motorController0, 1));
        for (String name : new String[]{"front_distance", "left_distance", "back_distance", "right_distance"}) {
            hardwareMap.put(name, controller.new DistanceSensorImpl());
        }
        hardwareMap.put("imu", new BNO055IMUImpl(this, 10));
        hardwareMap.put("imu", new BNO055IMUNew(this, 10));
        hardwareMap.put("color_sensor", controller.new ColorSensorImpl());
    }

    @Override
    public synchronized void updateStateAndSensors(double millis) {
        // Where the physics engine moved the robot.
        double xMeters = chassisBody.getTransform().getTranslationX();
        double yMeters = chassisBody.getTransform().getTranslationY();
        x = xMeters * VirtualField.PIXELS_PER_METER;
        y = yMeters * VirtualField.PIXELS_PER_METER;
        headingRadians = chassisBody.getTransform().getRotationAngle();
        double seconds = millis / 1000.0;

        // How fast each wheel rolls, from how far its motor turned (meters per second, + = robot forward).
        // The motors face outward, so one side turns the other way for "forward" (usually the left one).
        double metersPerTick = Math.PI * wheelDiameterMeters / MOTOR_TYPE.TICKS_PER_ROTATION;
        double leftSpeed = leftSign * leftMotor.update(millis) * metersPerTick / seconds;
        double rightSpeed = rightSign * rightMotor.update(millis) * metersPerTick / seconds;

        // Differential drive: the robot moves at the average wheel speed and turns with the difference.
        double targetSpeed = (leftSpeed + rightSpeed) / 2.0;
        double targetTurnRate = (rightSpeed - leftSpeed) / trackWidthMeters;   // counter-clockwise positive

        // Velocity the wheels push toward, in field coordinates (heading 0 faces +y). No sideways sliding.
        double estHeading = headingRadians + 0.5 * (chassisBody.getAngularVelocity() + targetTurnRate) * seconds;
        Vector2 targetVelocity = new Vector2(-targetSpeed * Math.sin(estHeading), targetSpeed * Math.cos(estHeading));

        // Force and torque that would reach it in one step (F = m·a, τ = I·α)...
        double mass = chassisBody.getMass().getMass();
        double inertia = chassisBody.getMass().getInertia();
        Vector2 force = targetVelocity.difference(chassisBody.getLinearVelocity()).product(mass / seconds);
        double torque = (targetTurnRate - chassisBody.getAngularVelocity()) * inertia / seconds;

        // ...split between the two wheels (robot coordinates: x right, y forward) and limited by friction.
        double sin = Math.sin(headingRadians), cos = Math.cos(headingRadians);
        double fxRobot = force.x * cos + force.y * sin;
        double fyRobot = -force.x * sin + force.y * cos;
        Vector2 fRight = new Vector2(fxRobot / 2.0, fyRobot / 2.0 + torque / trackWidthMeters);
        Vector2 fLeft = new Vector2(fxRobot / 2.0, fyRobot / 2.0 - torque / trackWidthMeters);
        fRight.setMagnitude(Math.min(fRight.getMagnitude(), maxWheelForce));
        fLeft.setMagnitude(Math.min(fLeft.getMagnitude(), maxWheelForce));
        torque = 0.5 * trackWidthMeters * (fRight.y - fLeft.y);
        fRight.rotate(headingRadians);
        fLeft.rotate(headingRadians);
        Vector2 total = fRight.sum(fLeft);
        chassisBody.applyForce(total);
        chassisBody.applyTorque(torque);

        // Sensors.
        imu.updateHeadingRadians(headingRadians);
        imuNew.updateHeadingRadians(headingRadians);
        Vector2 v = chassisBody.getLinearVelocity();
        Vector2 a = total.quotient(mass);
        odo.update(new Pose2D(DistanceUnit.METER, xMeters, yMeters, AngleUnit.RADIANS, headingRadians),
                new Vel2D(DistanceUnit.METER, v.x, v.y, UnnormalizedAngleUnit.RADIANS, chassisBody.getAngularVelocity()),
                new Vel2D(DistanceUnit.METER, a.x, a.y, UnnormalizedAngleUnit.RADIANS, torque / inertia));
        colorSensor.updateColor(x, y);
        for (int i = 0; i < 4; i++) {
            double sensorHeading = AngleUtils.normalizeRadians(headingRadians + i * Math.PI / 2.0);
            distanceSensors[i].updateDistance(x - halfBotWidth * Math.sin(sensorHeading),
                    y + halfBotWidth * Math.cos(sensorHeading), sensorHeading);
        }
    }

    @Override
    public synchronized void updateDisplay() {
        super.updateDisplay();
    }

    @Override
    public void powerDownAndReset() {
        leftMotor.stopAndReset();
        rightMotor.stopAndReset();
        imu.close();
        Vel2D still = new Vel2D(DistanceUnit.METER, 0, 0, UnnormalizedAngleUnit.RADIANS, 0);
        odo.update(new Pose2D(DistanceUnit.METER, x / VirtualField.PIXELS_PER_METER, y / VirtualField.PIXELS_PER_METER,
                AngleUnit.RADIANS, headingRadians), still, still);
        chassisBody.setAngularVelocity(0);
        chassisBody.setLinearVelocity(0, 0);
    }

    /** A 15 kg, 18 in square chassis, like upstream's two-wheel robot. */
    @Override
    public void setUpChassisBody() {
        chassisBody = new Body();
        chassisBody.setUserData(this);
        double botWidthMeters = botWidth / VirtualField.PIXELS_PER_METER;
        chassisFixture = chassisBody.addFixture(new org.dyn4j.geometry.Rectangle(botWidthMeters, botWidthMeters), 71.76, 0, 0);
        chassisRectangle = (org.dyn4j.geometry.Rectangle) chassisFixture.getShape();
        chassisFixture.setFilter(Filters.CHASSIS_FILTER);
        chassisBody.setMass(MassType.NORMAL);
        world.addBody(chassisBody);
    }

    /** Dragging the robot with the mouse: odometry starts again from 0,0,0 where it was put down (as for mecanum). */
    @Override
    public synchronized void positionWithMouseClick(MouseEvent arg) {
        super.positionWithMouseClick(arg);
        Vel2D still = new Vel2D(DistanceUnit.METER, 0, 0, UnnormalizedAngleUnit.RADIANS, 0);
        odo.update(new Pose2D(DistanceUnit.METER, x / VirtualField.PIXELS_PER_METER, y / VirtualField.PIXELS_PER_METER,
                AngleUnit.RADIANS, headingRadians), still, still);
        odo.setPosition(new Pose2D(DistanceUnit.METER, 0, 0, AngleUnit.RADIANS, 0));
    }
}
