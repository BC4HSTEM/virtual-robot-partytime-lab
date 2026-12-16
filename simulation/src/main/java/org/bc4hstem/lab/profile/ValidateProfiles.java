package org.bc4hstem.lab.profile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/** {@code ./gradlew :Simulation:validateProfiles}: checks every profile in a folder, reports all problems. */
public final class ValidateProfiles {
    private ValidateProfiles() {}

    public static void main(String[] args) throws IOException {
        Path dir = Path.of(args.length > 0 ? args[0] : "robot-profiles");
        boolean format = List.of(args).contains("--format");
        // Where the Driver Hub configurations go: TeamCode/src/main/res/xml in a season repo (none in the bare lab).
        Path configDir = List.of(args).stream().filter(a -> a.startsWith("--config-dir=")).findFirst()
                .map(a -> Path.of(a.substring("--config-dir=".length()))).orElse(null);
        java.util.Set<String> wanted = new java.util.HashSet<>();
        if (!Files.isDirectory(dir)) {
            System.out.println("No robot profiles folder at " + dir + ". Nothing to check.");
            return;
        }
        List<Path> files;
        try (Stream<Path> s = Files.list(dir)) {
            files = s.filter(p -> p.toString().endsWith(".json")).sorted().toList();
        }
        int bad = 0;
        for (Path f : files) {
            try {
                RobotProfile p = ProfileLoader.load(f);
                String expected = p.id + ".json";
                if (!f.getFileName().toString().equals(expected)) {
                    bad++;
                    System.out.println("✗ " + f.getFileName() + ": id is \"" + p.id + "\", so the file should be named " + expected);
                } else if (format && !Files.readString(f).equals(ProfileLoader.toJson(p))) {
                    ProfileLoader.write(p, f);
                    System.out.println("✓ " + f.getFileName() + " (" + p.name + "), reformatted");
                } else {
                    System.out.println("✓ " + f.getFileName() + " (" + p.name + ")");
                }
                if (configDir != null && p.wiring != null && f.getFileName().toString().equals(expected)) {
                    String file = DriverHubConfig.resourceName(p.id) + ".xml";
                    wanted.add(file);
                    Path x = configDir.resolve(file);
                    String xml = DriverHubConfig.toXml(p);
                    boolean same = Files.isRegularFile(x) && Files.readString(x).equals(xml);
                    if (same) {
                        System.out.println("  ✓ Driver Hub configuration " + file + " matches");
                    } else if (format) {
                        Files.createDirectories(configDir);
                        Files.writeString(x, xml);
                        System.out.println("  ✓ Driver Hub configuration " + file + " written");
                    } else {
                        bad++;
                        System.out.println("  ✗ Driver Hub configuration " + file + (Files.isRegularFile(x) ? " doesn't match" : " is missing")
                                + " the profile's hub ports. Save the robot in the Robot Workbench, or run ./gradlew :Simulation:formatProfiles, and commit both files.");
                    }
                }
            } catch (ProfileException e) {
                bad++;
                System.out.println("✗ " + e.getMessage());
            }
        }
        // Generated configurations whose profile is gone or has no wiring any more.
        if (configDir != null && Files.isDirectory(configDir)) {
            List<Path> xmls;
            try (Stream<Path> s = Files.list(configDir)) { xmls = s.filter(x -> x.toString().endsWith(".xml")).sorted().toList(); }
            for (Path x : xmls) {
                if (wanted.contains(x.getFileName().toString()) || !Files.readString(x).contains(DriverHubConfig.MARKER)) continue;
                if (format) {
                    Files.delete(x);
                    System.out.println("  ✓ removed " + x.getFileName() + " (no robot profile with hub ports)");
                } else {
                    bad++;
                    System.out.println("✗ " + x.getFileName() + ": made from a robot profile that is gone or has no hub ports. Run ./gradlew :Simulation:formatProfiles to remove it.");
                }
            }
        }
        // The season's field file, next to the profiles folder: field/field.json
        Path field = dir.toAbsolutePath().getParent().resolve("field").resolve("field.json");
        if (Files.isRegularFile(field)) {
            try {
                org.bc4hstem.lab.balls.FieldSetup f = new com.google.gson.Gson().fromJson(Files.readString(field), org.bc4hstem.lab.balls.FieldSetup.class);
                List<String> problems = f.validate();
                if (problems.isEmpty()) System.out.println("✓ field/field.json (" + f.balls.size() + " " + f.ballName + (f.hives != null ? ", 2 HIVES" : "") + ")");
                else { bad++; System.out.println("✗ field/field.json:\n  " + String.join("\n  ", problems)); }
            } catch (RuntimeException e) {
                bad++;
                System.out.println("✗ field/field.json: not valid JSON (" + e.getMessage() + ")");
            }
        }
        if (bad > 0) {
            System.out.println(bad + " of " + files.size() + " profiles need fixing.");
            System.exit(1);
        }
        System.out.println("All " + files.size() + " profiles are valid.");
    }
}
