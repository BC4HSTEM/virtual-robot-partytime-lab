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
        boolean format = args.length > 1 && args[1].equals("--format");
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
            } catch (ProfileException e) {
                bad++;
                System.out.println("✗ " + e.getMessage());
            }
        }
        if (bad > 0) {
            System.out.println(bad + " of " + files.size() + " profiles need fixing.");
            System.exit(1);
        }
        System.out.println("All " + files.size() + " profiles are valid.");
    }
}
