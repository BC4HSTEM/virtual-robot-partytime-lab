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
    public List<Mechanism> mechanisms = new ArrayList<>();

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
        /** "motor", "servo" or "crservo". */
        public String type;
        /** Hardware name, e.g. "launcher". */
        public String name;
        /** For motors: simulator motor model, e.g. "RevUltraPlanetaryOneToOne" (28 ticks/rev, 6000 RPM). */
        public String motorType;
        /** For CR servos: top speed in degrees per second (default 360). */
        public Double maxDegreesPerSecond;
        public String notes;
    }
}
