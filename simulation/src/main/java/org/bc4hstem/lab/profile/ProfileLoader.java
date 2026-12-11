package org.bc4hstem.lab.profile;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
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

    public static final List<String> WHEELS = List.of("frontLeft", "frontRight", "backLeft", "backRight");
    public static final Set<String> DRIVETRAINS = Set.of("mecanum");
    public static final Set<String> LOCALIZERS = Set.of("pinpoint", "none");
    public static final Set<String> MECHANISMS = Set.of("motor", "servo", "crservo");

    private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9-]*");
    private static final Pattern COLOR = Pattern.compile("#[0-9a-fA-F]{6}");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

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

        if (p.drivetrain == null) {
            problems.add("drivetrain: missing");
        } else {
            if (p.drivetrain.type == null) problems.add("drivetrain.type: missing (use " + DRIVETRAINS + ")");
            else if (!oneOf(DRIVETRAINS, p.drivetrain.type)) problems.add("drivetrain.type: \"" + p.drivetrain.type + "\" is not supported yet (supported: " + DRIVETRAINS + ")");
            checkMotorType("drivetrain.motorType", p.drivetrain.motorType, problems);
            for (String wheel : WHEELS) {
                String n = p.drivetrain.motors == null ? null : p.drivetrain.motors.get(wheel);
                if (n == null || n.isBlank()) problems.add("drivetrain.motors." + wheel + ": missing hardware name");
                else claim(n, "drivetrain.motors." + wheel, names, problems);
            }
            if (p.drivetrain.motors != null) {
                for (String key : p.drivetrain.motors.keySet()) {
                    if (!WHEELS.contains(key)) problems.add("drivetrain.motors." + key + ": unknown wheel (use " + WHEELS + ")");
                }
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
                if ("motor".equals(m.type)) checkMotorType(at + ".motorType", m.motorType, problems);
                if (m.maxDegreesPerSecond != null && m.maxDegreesPerSecond <= 0) problems.add(at + ".maxDegreesPerSecond: must be positive");
            }
        }
        return problems;
    }

    private static boolean oneOf(Set<String> allowed, String value) {
        return value != null && allowed.contains(value);   // Set.of(...).contains(null) throws
    }

    private static void claim(String name, String where, Set<String> names, List<String> problems) {
        if (!names.add(name)) problems.add(where + ": hardware name \"" + name + "\" is used twice. Every device needs its own name");
    }

    private static void checkMotorType(String where, String value, List<String> problems) {
        if (value == null) { problems.add(where + ": missing (e.g. \"Gobilda192\")"); return; }
        try {
            MotorType.valueOf(value);
        } catch (IllegalArgumentException e) {
            problems.add(where + ": unknown motor \"" + value + "\" (simulator motors: " + Arrays.toString(MotorType.values()) + ")");
        }
    }
}
