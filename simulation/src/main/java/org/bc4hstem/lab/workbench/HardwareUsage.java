package org.bc4hstem.lab.workbench;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Finds the hardware names robot code asks for, so the Workbench can show which ones the profile
 * is missing. A plain text search, not a compiler: it finds the usual forms only.
 */
public final class HardwareUsage {
    private static final Pattern[] PATTERNS = {
            // hardwareMap.get(DcMotorEx.class, "launcher")
            Pattern.compile("hardwareMap\\s*\\.\\s*get\\s*\\(\\s*[\\w.]+\\.class\\s*,\\s*\"([^\"]+)\""),
            // hardwareMap.dcMotor.get("intake")
            Pattern.compile("hardwareMap\\s*\\.\\s*(?:dcMotor|servo|crservo)\\s*\\.\\s*get\\s*\\(\\s*\"([^\"]+)\""),
            // Pedro config: c.frontLeftName.set("frontLeft"), c.name.set("odo")
            Pattern.compile("\\b\\w*[nN]ame\\s*\\.\\s*set\\s*\\(\\s*\"([^\"]+)\""),
    };

    private HardwareUsage() {}

    /** Hardware name -> files (relative paths) that use it. Empty if the folder doesn't exist. */
    public static Map<String, Set<String>> scan(Path teamCode) {
        Map<String, Set<String>> uses = new TreeMap<>();
        if (teamCode == null || !Files.isDirectory(teamCode)) return uses;
        try (Stream<Path> files = Files.walk(teamCode)) {
            files.filter(f -> f.toString().endsWith(".java")).forEach(f -> {
                String text;
                try {
                    text = Files.readString(f, StandardCharsets.UTF_8);
                } catch (IOException e) {
                    return;
                }
                String rel = teamCode.relativize(f).toString().replace('\\', '/');
                for (Pattern p : PATTERNS) {
                    Matcher m = p.matcher(text);
                    while (m.find()) uses.computeIfAbsent(m.group(1), k -> new TreeSet<>()).add(rel);
                }
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return uses;
    }
}
