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

    public static final double DEFAULT_BATTERY_VOLTS = 12.5;

    public double batteryVoltsOrDefault() {
        return batteryVolts == null ? DEFAULT_BATTERY_VOLTS : batteryVolts;
    }

    public static final class Drivetrain {
        /** "mecanum" (tank, X-drive, swerve come later). */
        public String type = "mecanum";
        /** Simulator motor model, e.g. "Gobilda192" (goBILDA 19.2:1, 312 RPM). */
        public String motorType = "Gobilda192";
        /** Wheel position -> hardware name. Keys: frontLeft, frontRight, backLeft, backRight. */
        public Map<String, String> motors = new LinkedHashMap<>();
    }

    public static final class Localizer {
        /** "pinpoint" or "none". */
        public String type = "pinpoint";
        /** Hardware name of the Pinpoint, e.g. "odo". */
        public String name = "pinpoint";
    }

    public static final class Mechanism {
        /** "motor", "flywheel", "servo" or "crservo". */
        public String type;
        /** Hardware name, e.g. "launcher". */
        public String name;
        /** For motors: simulator motor model, e.g. "RevUltraPlanetaryOneToOne" (28 ticks/rev, 6000 RPM). */
        public String motorType;
        /** For CR servos: top speed in degrees per second (default 360). */
        public Double maxDegreesPerSecond;
        /** For flywheels: the wheel and gearing (defaults if left out). */
        public Flywheel flywheel;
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
}
