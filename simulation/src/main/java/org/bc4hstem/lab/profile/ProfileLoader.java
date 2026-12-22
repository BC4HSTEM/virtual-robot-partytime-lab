package org.bc4hstem.lab.profile;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.qualcomm.hardware.rev.RevBlinkinLedDriver;
import com.qualcomm.robotcore.hardware.configuration.MotorType;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** Loads and validates robot profiles. Missing or wrong settings fail loudly. Nothing is guessed. */
public final class ProfileLoader {
    /** System property the Gradle run task sets to the chosen profile file. */
    public static final String PROFILE_PROPERTY = "lab.profile";
    /** Used when no profile is chosen (the standalone lab build). */
    public static final String EXAMPLE_RESOURCE = "/lab/profiles/example-mecanum.json";

    /** Mecanum wheel positions. */
    public static final List<String> WHEELS = List.of("frontLeft", "frontRight", "backLeft", "backRight");
    /** Tank (two-wheel differential) wheel positions. */
    public static final List<String> TANK_WHEELS = List.of("left", "right");
    public static final List<String> DRIVETRAINS = List.of("mecanum", "tank");
    public static final List<String> LOCALIZERS = List.of("pinpoint", "driveEncoders", "none");
    public static final Set<String> MECHANISMS = Set.of("motor", "flywheel", "servo", "crservo", "led", "turret", "camera");

    private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9-]*");
    private static final Pattern COLOR = Pattern.compile("#[0-9a-fA-F]{6}");
    private static final Gson PLAIN = new Gson();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping()
            .registerTypeAdapter(RobotProfile.Balls.class, new BallsAdapter()).create();

    /**
     * Writes "intake": null (and feeder, launcher) when the robot has none. Left out, they would read back as
     * their defaults ("intake", ...), so a robot without an intake couldn't be saved and loaded again.
     */
    private static final class BallsAdapter extends com.google.gson.TypeAdapter<RobotProfile.Balls> {
        private static final Set<String> NAMED_DEFAULTS = Set.of("intake", "feeder", "launcher");

        @Override
        public void write(com.google.gson.stream.JsonWriter out, RobotProfile.Balls b) throws IOException {
            if (b == null) { out.nullValue(); return; }
            com.google.gson.JsonObject tree = PLAIN.toJsonTree(b).getAsJsonObject();
            com.google.gson.JsonObject ordered = new com.google.gson.JsonObject();
            for (java.lang.reflect.Field f : RobotProfile.Balls.class.getFields()) {
                if (tree.has(f.getName())) ordered.add(f.getName(), tree.get(f.getName()));
                else if (NAMED_DEFAULTS.contains(f.getName())) ordered.add(f.getName(), com.google.gson.JsonNull.INSTANCE);
            }
            boolean nulls = out.getSerializeNulls();
            out.setSerializeNulls(true);
            try {
                PLAIN.getAdapter(com.google.gson.JsonElement.class).write(out, ordered);
            } finally {
                out.setSerializeNulls(nulls);
            }
        }

        @Override
        public RobotProfile.Balls read(com.google.gson.stream.JsonReader in) throws IOException {
            return PLAIN.fromJson(in, RobotProfile.Balls.class);
        }
    }

    private ProfileLoader() {}

    /** The profile named by -Dlab.profile, or the bundled example. */
    public static RobotProfile loadSelected() {
        String path = System.getProperty(PROFILE_PROPERTY);
        if (path == null || path.isBlank()) {
            try (InputStream in = ProfileLoader.class.getResourceAsStream(EXAMPLE_RESOURCE)) {
                if (in == null) throw new IllegalStateException("Missing bundled profile " + EXAMPLE_RESOURCE);
                return parse(new InputStreamReader(in, StandardCharsets.UTF_8), "example-mecanum.json (bundled)");
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
        return load(Path.of(path));
    }

    public static RobotProfile load(Path file) {
        if (!Files.isRegularFile(file)) {
            throw new ProfileException(file.toString(), List.of("file not found. Create it, or pick another profile with -Plab.profile=<id>"));
        }
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return parse(r, file.getFileName().toString());
        } catch (IOException e) {
            throw new ProfileException(file.toString(), List.of("could not read file: " + e.getMessage()));
        }
    }

    public static RobotProfile parse(Reader json, String source) {
        RobotProfile p;
        try {
            p = GSON.fromJson(json, RobotProfile.class);
        } catch (JsonParseException e) {
            throw new ProfileException(source, List.of("not valid JSON: " + e.getMessage()));
        }
        if (p == null) throw new ProfileException(source, List.of("file is empty"));
        // Only a Pinpoint has a hardware name; otherwise drop the default "pinpoint" so it isn't saved or shown.
        if (p.localizer != null && !"pinpoint".equals(p.localizer.type)) p.localizer.name = null;
        List<String> problems = validate(p);
        if (!problems.isEmpty()) throw new ProfileException(source, problems);
        return p;
    }

    /** The profile as JSON, in the same layout the team's files use. */
    public static String toJson(RobotProfile p) {
        return GSON.toJson(p) + "\n";
    }

    /** Writes a valid profile. Refuses an invalid one, so a broken file is never saved. */
    public static void write(RobotProfile p, Path file) throws IOException {
        List<String> problems = validate(p);
        if (!problems.isEmpty()) throw new ProfileException(file.getFileName().toString(), problems);
        Files.writeString(file, toJson(p), StandardCharsets.UTF_8);
    }

    /** A deep copy (via JSON), so the editor can change a profile without touching the loaded one. */
    public static RobotProfile copy(RobotProfile p) {
        return GSON.fromJson(GSON.toJson(p), RobotProfile.class);
    }

    /** Every problem with the profile, in plain language. Empty means valid. */
    public static List<String> validate(RobotProfile p) {
        List<String> problems = new ArrayList<>();
        Set<String> names = new HashSet<>();

        if (p.id == null || !ID.matcher(p.id).matches()) problems.add("id: use lowercase letters, numbers and dashes, e.g. \"green\"");
        if (p.name == null || p.name.isBlank()) problems.add("name: give the robot a display name, e.g. \"Green Bot\"");
        if (p.color != null && !COLOR.matcher(p.color).matches()) problems.add("color: use a 6-digit hex color like #3ddc97");
        if (p.batteryVolts != null && !(p.batteryVolts >= 9 && p.batteryVolts <= 14.5)) problems.add("batteryVolts: between 9 and 14.5 (default 12.5)");

        if (p.drivetrain == null) {
            problems.add("drivetrain: missing");
        } else {
            if (p.drivetrain.type == null) problems.add("drivetrain.type: missing (use " + DRIVETRAINS + ")");
            else if (!oneOf(DRIVETRAINS, p.drivetrain.type)) problems.add("drivetrain.type: \"" + p.drivetrain.type + "\" is not supported yet (supported: " + DRIVETRAINS + ")");
            checkMotorType("drivetrain.motorType", p.drivetrain.motorType, problems);
            List<String> wheels = wheelsFor(p.drivetrain.type);
            String kind = p.drivetrain.isTank() ? "a tank drivetrain has two wheels, " : "a mecanum drivetrain has four wheels, ";
            for (String wheel : wheels) {
                String n = p.drivetrain.motors == null ? null : p.drivetrain.motors.get(wheel);
                if (n == null || n.isBlank()) problems.add("drivetrain.motors." + wheel + ": missing hardware name (" + kind + wheels + ")");
                else claim(n, "drivetrain.motors." + wheel, names, problems);
            }
            if (p.drivetrain.motors != null) {
                for (String key : p.drivetrain.motors.keySet()) {
                    if (!wheels.contains(key)) problems.add("drivetrain.motors." + key + ": unknown wheel (" + kind + "use " + wheels + ")");
                }
            }
            Double d = p.drivetrain.wheelDiameterIn, t = p.drivetrain.trackWidthIn;
            if (!p.drivetrain.isTank()) {
                if (d != null) problems.add("drivetrain.wheelDiameterIn: only for tank drivetrains (the simulator's mecanum wheels are 4 in)");
                if (t != null) problems.add("drivetrain.trackWidthIn: only for tank drivetrains");
                if (p.drivetrain.reversedMotor != null) problems.add("drivetrain.reversedMotor: only for tank drivetrains");
            } else {
                if (d != null && !(d >= 1 && d <= 8)) problems.add("drivetrain.wheelDiameterIn: between 1 and 8 inches (default 4)");
                if (t != null && !(t >= 4 && t <= 18)) problems.add("drivetrain.trackWidthIn: left-to-right wheel distance, between 4 and 18 inches (default 16)");
                String r = p.drivetrain.reversedMotor;
                if (r != null && !r.equals("left") && !r.equals("right")) problems.add("drivetrain.reversedMotor: \"left\" or \"right\" (the motor TeamCode reverses to drive forward)");
            }
        }

        if (p.localizer != null) {
            if (p.localizer.type == null) problems.add("localizer.type: missing (use " + LOCALIZERS + ")");
            else if (!oneOf(LOCALIZERS, p.localizer.type)) problems.add("localizer.type: \"" + p.localizer.type + "\" is not supported yet (supported: " + LOCALIZERS + ")");
            if ("pinpoint".equals(p.localizer.type)) {
                if (p.localizer.name == null || p.localizer.name.isBlank()) problems.add("localizer.name: missing hardware name");
                else claim(p.localizer.name, "localizer.name", names, problems);
            }
        }

        if (p.mechanisms != null) {
            for (int i = 0; i < p.mechanisms.size(); i++) {
                RobotProfile.Mechanism m = p.mechanisms.get(i);
                String at = "mechanisms[" + i + "]";
                if (m == null) { problems.add(at + ": empty entry"); continue; }
                if (m.name == null || m.name.isBlank()) problems.add(at + ".name: missing hardware name");
                else { at = at + " (\"" + m.name + "\")"; claim(m.name, at + ".name", names, problems); }
                if (m.type == null) problems.add(at + ".type: missing (use " + MECHANISMS + ")");
                else if (!oneOf(MECHANISMS, m.type)) problems.add(at + ".type: \"" + m.type + "\" is not supported (use " + MECHANISMS + ")");
                if ("motor".equals(m.type) || "flywheel".equals(m.type) || "turret".equals(m.type)) checkMotorType(at + ".motorType", m.motorType, problems);
                if ("flywheel".equals(m.type)) checkFlywheel(at, m, problems);
                if ("led".equals(m.type)) checkLed(at, m.led, problems);
                if ("turret".equals(m.type)) checkTurret(at, m.turret, problems);
                if ("camera".equals(m.type)) checkCamera(p, at, m.camera, problems);
                else if (m.camera != null) problems.add(at + ".camera: only for type camera");
                if (m.maxDegreesPerSecond != null && m.maxDegreesPerSecond <= 0) problems.add(at + ".maxDegreesPerSecond: must be positive");
                if (m.rangeDegrees != null && !(m.rangeDegrees > 0 && m.rangeDegrees <= 3600)) problems.add(at + ".rangeDegrees: degrees between position 0 and 1, e.g. 270");
                if (m.secondsPer60Degrees != null && !(m.secondsPer60Degrees > 0 && m.secondsPer60Degrees <= 5)) problems.add(at + ".secondsPer60Degrees: from the servo's spec sheet, e.g. 0.14");
            }
        }
        if (p.balls != null) checkBalls(p, problems);
        HubPorts.check(p, problems);
        return problems;
    }

    /** The wheel names a drivetrain type uses in {@code drivetrain.motors}. */
    public static List<String> wheelsFor(String drivetrainType) {
        return "tank".equals(drivetrainType) ? TANK_WHEELS : WHEELS;
    }

    public static final List<String> SIDES = List.of("front", "back", "left", "right");

    private static void checkBalls(RobotProfile p, List<String> problems) {
        RobotProfile.Balls b = p.balls;
        if (b.capacity < 1 || b.capacity > 20) problems.add("balls.capacity: between 1 and 20");
        if (b.preload < 0 || b.preload > b.capacity) problems.add("balls.preload: between 0 and capacity (" + b.capacity + ")");
        if (!SIDES.contains(b.intakeSide)) problems.add("balls.intakeSide: one of " + SIDES);
        if (!SIDES.contains(b.launchSide)) problems.add("balls.launchSide: one of " + SIDES);
        if (!(b.intakeWidthIn > 0 && b.intakeWidthIn <= 18)) problems.add("balls.intakeWidthIn: between 0 and 18 inches");
        if (!(b.degreesPerBall > 0 && b.degreesPerBall <= 3600)) problems.add("balls.degreesPerBall: how far the feeder turns per ball, e.g. 90 for 4 slots");
        if (!(b.launchAngleDeg >= 0 && b.launchAngleDeg <= 90)) problems.add("balls.launchAngleDeg: between 0 and 90");
        if (!(b.launchHeightIn >= 0 && b.launchHeightIn <= 48)) problems.add("balls.launchHeightIn: between 0 and 48 inches");
        mechanismOfType(p, "balls.intake", b.intake, Set.of("motor"), problems);
        if (b.intakeWheels != null) {
            if (b.intakeWheels.left == null || b.intakeWheels.right == null) problems.add("balls.intakeWheels: give both left and right (or leave intakeWheels out)");
            else if (b.intakeWheels.left.equals(b.intakeWheels.right)) problems.add("balls.intakeWheels: left and right need different CR servos");
            mechanismOfType(p, "balls.intakeWheels.left", b.intakeWheels.left, Set.of("crservo"), problems);
            mechanismOfType(p, "balls.intakeWheels.right", b.intakeWheels.right, Set.of("crservo"), problems);
        }
        mechanismOfType(p, "balls.feeder", b.feeder, Set.of("crservo", "motor"), problems);
        mechanismOfType(p, "balls.gate", b.gate, Set.of("servo"), problems);
        mechanismOfType(p, "balls.launcher", b.launcher, Set.of("flywheel"), problems);
        mechanismOfType(p, "balls.turret", b.turret, Set.of("turret"), problems);
        if (b.gate != null && (b.gateOpenAbove == null) == (b.gateOpenBelow == null)) {
            problems.add("balls.gate: give exactly one of gateOpenAbove or gateOpenBelow");
        }
    }

    private static void mechanismOfType(RobotProfile p, String where, String name, Set<String> types, List<String> problems) {
        if (name == null) return;
        RobotProfile.Mechanism m = p.mechanisms == null ? null
                : p.mechanisms.stream().filter(x -> x != null && name.equals(x.name)).findFirst().orElse(null);
        if (m == null) problems.add(where + ": no mechanism named \"" + name + "\" (or set it to null if the robot has none)");
        else if (!types.contains(m.type)) problems.add(where + ": \"" + name + "\" is a " + m.type + "; it needs to be a " + String.join(" or ", types));
    }

    private static boolean oneOf(java.util.Collection<String> allowed, String value) {
        return value != null && allowed.contains(value);   // Set.of(...).contains(null) throws
    }

    private static void claim(String name, String where, Set<String> names, List<String> problems) {
        if (!names.add(name)) problems.add(where + ": hardware name \"" + name + "\" is used twice. Every device needs its own name");
    }

    private static void checkFlywheel(String at, RobotProfile.Mechanism m, List<String> problems) {
        if (m.motorType != null && knownMotor(m.motorType) && org.bc4hstem.lab.mechanisms.MotorPhysics.of(m.motorType) == null) {
            problems.add(at + ".motorType: the lab has no spec sheet for " + m.motorType + " yet; flywheels can use "
                    + FLYWHEEL_MOTORS);
        }
        RobotProfile.Flywheel f = m.flywheel;
        if (f == null) return;   // defaults
        if (!(f.gearRatio > 0 && f.gearRatio <= 20)) problems.add(at + ".flywheel.gearRatio: motor turns per wheel turn, between 0 and 20 (1 = direct drive)");
        if (!(f.wheelDiameterMm >= 20 && f.wheelDiameterMm <= 300)) problems.add(at + ".flywheel.wheelDiameterMm: between 20 and 300 mm");
        if (!(f.wheelMassG > 0 && f.wheelMassG <= 5000)) problems.add(at + ".flywheel.wheelMassG: between 0 and 5000 g");
        if (!(f.ballMassG > 0 && f.ballMassG <= 1000)) problems.add(at + ".flywheel.ballMassG: between 0 and 1000 g");
    }

    private static void checkLed(String at, RobotProfile.Led led, List<String> problems) {
        if (led == null) return;   // defaults
        if (led.color1 == null || !COLOR.matcher(led.color1).matches()) problems.add(at + ".led.color1: use a 6-digit hex color like #ff8a3d");
        if (led.color2 == null || !COLOR.matcher(led.color2).matches()) problems.add(at + ".led.color2: use a 6-digit hex color like #3ddc97");
        if (led.defaultPattern == null) {
            problems.add(at + ".led.defaultPattern: missing (e.g. \"CP1_2_COLOR_WAVES\")");
        } else {
            try {
                RevBlinkinLedDriver.BlinkinPattern.valueOf(led.defaultPattern);
            } catch (IllegalArgumentException e) {
                problems.add(at + ".led.defaultPattern: \"" + led.defaultPattern + "\" is not a Blinkin pattern. Use a "
                        + "RevBlinkinLedDriver.BlinkinPattern name, e.g. CP1_2_COLOR_WAVES, LIGHT_CHASE_RED or ORANGE");
            }
        }
    }

    private static void checkTurret(String at, RobotProfile.Turret t, List<String> problems) {
        if (t == null) return;   // defaults
        if (!(t.gearRatio > 0 && t.gearRatio <= 100)) problems.add(at + ".turret.gearRatio: motor turns per turret turn, between 0 and 100 (e.g. 4 for 4:1)");
        if (!(t.minAngleDeg >= -360 && t.minAngleDeg <= 0)) problems.add(at + ".turret.minAngleDeg: the clockwise hard stop, between -360 and 0 degrees (e.g. -180)");
        if (!(t.maxAngleDeg >= 0 && t.maxAngleDeg <= 360)) problems.add(at + ".turret.maxAngleDeg: the counter-clockwise hard stop, between 0 and 360 degrees (e.g. 180)");
        if (!(t.maxAngleDeg > t.minAngleDeg)) problems.add(at + ".turret: maxAngleDeg must be bigger than minAngleDeg");
        if (!(t.startAngleDeg >= t.minAngleDeg && t.startAngleDeg <= t.maxAngleDeg)) {
            problems.add(at + ".turret.startAngleDeg: must be between the hard stops (" + t.minAngleDeg + " and " + t.maxAngleDeg + ")");
        }
        double half = 9;   // the simulator robot is 18 in square
        if (!(Math.abs(t.offsetXIn) <= half)) problems.add(at + ".turret.offsetXIn: inches forward of the robot's center, between -" + (int) half + " and " + (int) half);
        if (!(Math.abs(t.offsetYIn) <= half)) problems.add(at + ".turret.offsetYIn: inches left of the robot's center, between -" + (int) half + " and " + (int) half);
    }

    private static void checkCamera(RobotProfile p, String at, RobotProfile.Camera c, List<String> problems) {
        if (c == null) return;   // defaults
        double half = 9;   // the simulator robot is 18 in square
        if (!(Math.abs(c.offsetXIn) <= half)) problems.add(at + ".camera.offsetXIn: inches forward of the robot's center (or the turret's pivot), between -9 and 9");
        if (!(Math.abs(c.offsetYIn) <= half)) problems.add(at + ".camera.offsetYIn: inches left of the robot's center (or the turret's pivot), between -9 and 9");
        if (!(c.heightIn >= 0 && c.heightIn <= 18)) problems.add(at + ".camera.heightIn: lens height above the floor, between 0 and 18 inches");
        if (!(c.headingDeg >= -180 && c.headingDeg <= 180)) problems.add(at + ".camera.headingDeg: which way it looks, between -180 and 180 degrees (0 = ahead, 90 = left)");
        if (!(c.pitchDeg >= -90 && c.pitchDeg <= 90)) problems.add(at + ".camera.pitchDeg: tilt, between -90 (straight down) and 90 (straight up)");
        if (!(c.fovDeg > 0 && c.fovDeg <= 180)) problems.add(at + ".camera.fovDeg: horizontal field of view from the spec sheet, e.g. 60 for a Logitech C270");
        if (!(c.widthPx >= 160 && c.widthPx <= 1920)) problems.add(at + ".camera.widthPx: image width, between 160 and 1920 pixels (e.g. 640)");
        if (!(c.heightPx >= 120 && c.heightPx <= 1080)) problems.add(at + ".camera.heightPx: image height, between 120 and 1080 pixels (e.g. 480)");
        if (c.serialNumber != null && !c.serialNumber.matches("[A-Za-z0-9_-]+")) {
            problems.add(at + ".camera.serialNumber: copy it from the Driver Hub configuration (letters and numbers, e.g. 984806E0), or leave it out");
        }
        if (c.turret != null) mechanismOfType(p, at + ".camera.turret", c.turret, Set.of("turret"), problems);
    }

    private static boolean knownMotor(String name) {
        try { MotorType.valueOf(name); return true; } catch (IllegalArgumentException e) { return false; }
    }

    /** Motor models a flywheel can use (the lab has their spec sheets). */
    public static final List<String> FLYWHEEL_MOTORS = java.util.Arrays.stream(com.qualcomm.robotcore.hardware.configuration.MotorType.values())
            .filter(t -> org.bc4hstem.lab.mechanisms.MotorPhysics.of(t) != null).map(Enum::name).toList();

    private static void checkMotorType(String where, String value, List<String> problems) {
        if (value == null) { problems.add(where + ": missing (e.g. \"Gobilda192\")"); return; }
        try {
            MotorType.valueOf(value);
        } catch (IllegalArgumentException e) {
            problems.add(where + ": unknown motor \"" + value + "\" (simulator motors: " + Arrays.toString(MotorType.values()) + ")");
        }
    }
}
