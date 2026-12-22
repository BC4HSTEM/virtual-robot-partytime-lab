package org.bc4hstem.lab.profile;

import com.google.gson.annotations.SerializedName;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A robot profile: everything the simulator needs to know to stand in for one real robot.
 * Loaded from {@code robot-profiles/<id>.json} in the season repo. See {@code lab/profiles/robot-profile.schema.json}.
 *
 * <p>Names here must match the names in the robot's Driver Hub configuration and in TeamCode,
 * e.g. {@code hardwareMap.get(DcMotorEx.class, "launcher")} needs a mechanism named "launcher".
 */
public final class RobotProfile {
    /** Editor hint: path to robot-profile.schema.json. Ignored by the simulator. */
    @SerializedName("$schema")
    public String schema;
    public String id;
    public String name;
    /** Chassis color in the simulator, e.g. "#3ddc97". */
    public String color = "#ffd23f";
    public String season;
    public String notes;
    public Drivetrain drivetrain;
    public Localizer localizer = new Localizer();
    /** Battery voltage the simulator uses (default 12.5). A fresh battery is about 13; a tired one 12 or less. */
    public Double batteryVolts;
    public List<Mechanism> mechanisms = new ArrayList<>();
    /** Optional: how game pieces move through this robot (intake → feeder → gate → launcher). */
    public Balls balls;
    /** Optional: which hub port each device is plugged into, like the Driver Hub configuration. */
    public Wiring wiring;
    /**
     * Optional: devices plugged into the hubs that the simulator doesn't model (the IMU, color and distance
     * sensors, touch sensors, extra motors). The Driver Hub configuration needs each one's type.
     */
    public List<OtherDevice> otherDevices;

    public static final double DEFAULT_BATTERY_VOLTS = 12.5;

    public double batteryVoltsOrDefault() {
        return batteryVolts == null ? DEFAULT_BATTERY_VOLTS : batteryVolts;
    }

    /**
     * Which port on the Control Hub and the Expansion Hub each device is plugged into. Port -> hardware name,
     * e.g. "motor0": "frontLeft", "servo2": "pusher", "i2c1": "odo". Ports: motor0-3, servo0-5, i2c0-3,
     * digital0-7, analog0-3. Leave a port out if nothing is plugged into it. See {@code HubPorts}.
     * {@code expansion2} is a second Expansion Hub; leave it out if the robot has only one.
     */
    public static final class Wiring {
        public Map<String, String> control = new LinkedHashMap<>();
        public Map<String, String> expansion = new LinkedHashMap<>();
        /** A second Expansion Hub (RS-485 address 3), for robots that need more than 8 motors or 12 servos. Optional. */
        public Map<String, String> expansion2;
    }

    /** A device on a hub port that the simulator doesn't model. */
    public static final class OtherDevice {
        /** Hardware name, e.g. "imu" or "color_sensor". */
        public String name;
        /** Driver Hub device type (its XML tag), e.g. "RevColorSensorV3". See {@code HubPorts.OTHER_TYPES}. */
        public String type;

        public OtherDevice() {}

        public OtherDevice(String name, String type) {
            this.name = name;
            this.type = type;
        }
    }

    public static final class Drivetrain {
        /** "mecanum" (four wheels) or "tank" (two-wheel differential drive). X-drive and swerve come later. */
        public String type = "mecanum";
        /** Simulator motor model, e.g. "Gobilda192" (goBILDA 19.2:1, 312 RPM). */
        public String motorType = "Gobilda192";
        /**
         * Wheel position -> hardware name. Mecanum keys: frontLeft, frontRight, backLeft, backRight.
         * Tank keys: left, right.
         */
        public Map<String, String> motors = new LinkedHashMap<>();
        /** Tank only: drive wheel diameter in inches (default 4). */
        public Double wheelDiameterIn;
        /** Tank only: distance between the left and right wheels, center to center, in inches (default 16). */
        public Double trackWidthIn;
        /**
         * Tank only: the motor TeamCode sets to REVERSE so the robot drives forward, "left" (default) or "right".
         * It depends on how the motors and any gears are mounted: copy what works on the real robot.
         */
        public String reversedMotor;

        public static final double DEFAULT_WHEEL_DIAMETER_IN = 4.0;
        public static final double DEFAULT_TRACK_WIDTH_IN = 16.0;

        public boolean isTank() {
            return "tank".equals(type);
        }

        public double wheelDiameterInOrDefault() {
            return wheelDiameterIn == null ? DEFAULT_WHEEL_DIAMETER_IN : wheelDiameterIn;
        }

        public double trackWidthInOrDefault() {
            return trackWidthIn == null ? DEFAULT_TRACK_WIDTH_IN : trackWidthIn;
        }

        /** Tank only: true when the right motor, not the left, is the one TeamCode reverses. */
        public boolean rightMotorReversed() {
            return "right".equals(reversedMotor);
        }
    }

    public static final class Localizer {
        /**
         * "pinpoint" (a goBILDA Pinpoint), "driveEncoders" (TeamCode works out the pose itself from the drive
         * motor encoders and the IMU; the simulator only provides those) or "none".
         */
        public String type = "pinpoint";
        /** Hardware name of the Pinpoint, e.g. "odo". Only for type "pinpoint". */
        public String name = "pinpoint";
    }

    public static final class Mechanism {
        /** "motor", "flywheel", "servo", "crservo", "led", "turret" or "camera". */
        public String type;
        /** Hardware name, e.g. "launcher". */
        public String name;
        /** For motors, flywheels and turrets: simulator motor model, e.g. "RevUltraPlanetaryOneToOne" (28 ticks/rev, 6000 RPM). */
        public String motorType;
        /** For CR servos: top speed in degrees per second (default 360). */
        public Double maxDegreesPerSecond;
        /** For servos: degrees between position 0 and 1 (default 270, e.g. REV Smart Servo). */
        public Double rangeDegrees;
        /** For servos: speed from the spec sheet, seconds per 60° (default 0.14). */
        public Double secondsPer60Degrees;
        /** For flywheels: the wheel and gearing (defaults if left out). */
        public Flywheel flywheel;
        /** For LEDs: the settings stored on the Blinkin (defaults if left out). */
        public Led led;
        /** For turrets: gearing, hard stops and where it sits on the robot (defaults if left out). */
        public Turret turret;
        /** For cameras: model, serial number and where it is mounted (defaults if left out). */
        public Camera camera;
        public String notes;
    }

    /** A launcher flywheel's physical build. Measure these on the real robot. */
    public static final class Flywheel {
        /** Motor turns per wheel turn: 1 = wheel on the motor shaft, 0.5 = geared up so the wheel spins twice as fast. */
        public double gearRatio = 1.0;
        /** Wheel diameter in millimetres (goBILDA/REV/compliant wheels are often 72–96 mm). */
        public double wheelDiameterMm = 96;
        /** Mass of everything that spins with the wheel: wheels, hubs, shaft, added weight (grams). */
        public double wheelMassG = 150;
        /** Mass of one game piece (grams), for the speed lost per shot. */
        public double ballMassG = 75;
    }

    /**
     * A REV Blinkin LED Driver's own settings, the ones made with its buttons and knobs. Copy them from
     * the real Blinkin so the simulator shows the same colors.
     */
    public static final class Led {
        /** Color 1, set with the Blinkin's knob: used by the CP1 and CP1_2 patterns. */
        public String color1 = "#ff8a3d";
        /** Color 2, set with the Blinkin's knob: used by the CP2 and CP1_2 patterns. */
        public String color2 = "#3ddc97";
        /**
         * What the Blinkin shows when no OpMode is running (at power-on and after STOP): a
         * {@code RevBlinkinLedDriver.BlinkinPattern} name, e.g. "CP1_2_COLOR_WAVES" for Color 1 and 2 waves.
         */
        public String defaultPattern = "CP1_2_COLOR_WAVES";
    }

    /**
     * A turret: a motor that turns the launcher left and right. Measure these on the real robot.
     *
     * <p>Angles are seen from above, 0 = straight ahead, counter-clockwise (to the robot's left) positive,
     * like Pedro headings. Positive motor power with direction FORWARD turns it counter-clockwise.
     */
    public static final class Turret {
        /** Motor turns per turret turn, e.g. 4 for a 4:1 reduction. */
        public double gearRatio = 4.0;
        /** Hard stop on the clockwise (right) side, degrees. The motor stalls here. */
        public double minAngleDeg = -180;
        /** Hard stop on the counter-clockwise (left) side, degrees. The motor stalls here. */
        public double maxAngleDeg = 180;
        /** Pivot position from the robot's center, inches: + forward. */
        public double offsetXIn = 0;
        /** Pivot position from the robot's center, inches: + left. */
        public double offsetYIn = 0;
        /** Where the turret points when the simulator starts and after STOP, degrees. */
        public double startAngleDeg = 0;
    }

    /**
     * A USB webcam, plugged into the Control Hub's USB port (not a hub port). Measure these on the real robot.
     *
     * <p>Seen from above like the turret: + forward, + left, angles counter-clockwise positive, 0 = straight ahead.
     * On a turret, the offsets and heading are measured from the turret's pivot and its 0, and the camera turns with it.
     */
    public static final class Camera {
        /** What it is, e.g. "Logitech C270" or "goBILDA USB camera". */
        public String model = "USB webcam";
        /**
         * The webcam's serial number, from the Driver Hub configuration (Configure Robot, then the webcam).
         * The generated configuration file lists the webcam only when this is set.
         */
        public String serialNumber;
        /** A turret mechanism the camera is mounted on, or null for a camera fixed to the chassis. */
        public String turret;
        /** Lens position, inches: + forward of the robot's center (or the turret's pivot). */
        public double offsetXIn = 0;
        /** Lens position, inches: + left of the robot's center (or the turret's pivot). */
        public double offsetYIn = 0;
        /** Lens height above the floor, inches. */
        public double heightIn = 8;
        /** Which way it looks, degrees: 0 = straight ahead, 90 = left, 180 = backwards. */
        public double headingDeg = 0;
        /** Tilt, degrees: 0 = level, + up, - down. */
        public double pitchDeg = 0;
        /** Horizontal field of view from the spec sheet, degrees (Logitech C270 about 60, C920 about 70). */
        public double fovDeg = 60;
        /** Image size the code asks for, pixels. */
        public int widthPx = 640;
        public int heightPx = 480;
    }

    /**
     * How game pieces move through the robot. Each name points at one of the profile's mechanisms.
     * Leave a name out (null) if the robot doesn't have that part.
     */
    public static final class Balls {
        /** Most balls the robot can hold. */
        public int capacity = 4;
        /** Balls loaded at every INIT. */
        public int preload = 4;

        /** Motor that picks balls up; positive power pulls them in. */
        public String intake = "intake";
        /** Which side of the robot the intake is on: front, back, left or right. */
        public String intakeSide = "front";
        /** Width of the intake opening, inches. */
        public double intakeWidthIn = 12;
        /** CR servo wheels at the two ends of the intake, or null for none. Drawn so you can check their direction. */
        public IntakeWheels intakeWheels;

        /** CR servo (or motor) that moves balls to the launcher; positive power feeds. */
        public String feeder = "windMill";
        /** How far the feeder turns to deliver one ball (360 ÷ slots). */
        public double degreesPerBall = 90;

        /** Servo that must be open for balls to reach the launcher. Leave out (or null) for none: balls go straight through. */
        public String gate;
        /** The gate is open when the servo is above this position... */
        public Double gateOpenAbove = 0.5;
        /** ...or below this one (use one of the two). */
        public Double gateOpenBelow;

        /** Flywheel that launches the balls. */
        public String launcher = "launcher";
        /** Which way balls leave: front, back, left or right. Ignored when a turret aims the launcher. */
        public String launchSide = "front";
        /** Turret that aims the launcher, or null: balls then leave from its pivot, the way it points. */
        public String turret;
        /** Launch angle above the floor, degrees (set by the hood). */
        public double launchAngleDeg = 45;
        /** Height balls leave the robot, inches. */
        public double launchHeightIn = 12;
    }

    /**
     * A pair of CR servo wheels at the ends of the intake, one on each side of the opening. Left and right are the
     * robot's left and right for a front or back intake; for a left or right intake, "left" is the end nearer the
     * front. The simulator assumes the usual mirror mount: the left wheel pulls pieces in when it turns forward,
     * so the right one needs {@code setDirection(REVERSE)}.
     */
    public static final class IntakeWheels {
        /** CR servo at the left end of the intake. */
        public String left;
        /** CR servo at the right end of the intake. */
        public String right;
    }
}
