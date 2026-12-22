package org.bc4hstem.lab.quest;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Starting Claude Code and Gradle from the Garrett window. Android Studio and the Dock start apps with a bare PATH, so
 * add the folders where Claude Code installs, and hand Gradle the Java that launched the window's build.
 */
final class Env {
    private Env() {}

    static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase().contains("win");

    static Process start(ProcessBuilder pb) throws IOException {
        fill(pb.environment());
        return pb.start();
    }

    static void fill(Map<String, String> env) {
        String home = System.getProperty("user.home");
        List<String> extra = new ArrayList<>(List.of(home + File.separator + ".local" + File.separator + "bin"));
        if (WINDOWS) {
            String appData = System.getenv("APPDATA");
            if (appData != null) extra.add(appData + File.separator + "npm");
        } else {
            extra.addAll(List.of("/opt/homebrew/bin", "/usr/local/bin"));
        }
        String key = env.keySet().stream().filter(k -> k.equalsIgnoreCase("PATH")).findFirst().orElse("PATH");
        String path = env.getOrDefault(key, "");
        env.put(key, String.join(File.pathSeparator, extra) + (path.isEmpty() ? "" : File.pathSeparator + path));
        String gradleJava = System.getProperty("quest.gradleJavaHome");
        if (gradleJava != null && !gradleJava.isBlank() && !env.containsKey("JAVA_HOME")) env.put("JAVA_HOME", gradleJava);
    }
}
