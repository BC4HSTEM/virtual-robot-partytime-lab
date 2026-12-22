package org.bc4hstem.lab.quest;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** "Check my quest" in the Garrett window: runs {@code ./gradlew quest} and keeps the parts a student needs. */
final class QuestRunner {
    private QuestRunner() {}

    /** Runs the quest check in the repo and returns what to show. */
    static String run(Path repo) {
        List<String> cmd = Env.WINDOWS
                ? List.of("cmd", "/c", "gradlew.bat", "quest", "--console=plain", "-q")
                : List.of("./gradlew", "quest", "--console=plain", "-q");
        try {
            Process p = Env.start(new ProcessBuilder(cmd).directory(repo.toFile()).redirectErrorStream(true));
            return shown(collect(p, 10));
        } catch (IOException e) {
            return "I couldn't run the quest check here (" + e.getMessage() + "). Try ./gradlew quest in the Terminal.";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "The quest check was stopped.";
        }
    }

    /** Everything the process printed, once the process itself is done. Package-private for tests. */
    static List<String> collect(Process p, long minutes) throws IOException, InterruptedException {
        p.getOutputStream().close();
        List<String> lines = Collections.synchronizedList(new ArrayList<>());
        // Read on a thread of its own and wait for gradlew itself, not for the output to close: on Windows a
        // Gradle daemon that this run starts keeps the output open after gradlew is done, so reading to the end
        // would wait forever.
        Thread reader = new Thread(() -> {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                r.lines().forEach(lines::add);
            } catch (IOException | UncheckedIOException ignored) {
                // the output closed under us: keep what was read
            }
        }, "garrett-check-output");
        reader.setDaemon(true);
        reader.start();
        if (!p.waitFor(minutes, TimeUnit.MINUTES)) {
            p.destroyForcibly();
            lines.add("The quest check took more than " + minutes + " minutes, so I stopped it. Try ./gradlew quest in the Terminal.");
        }
        reader.join(3000);
        synchronized (lines) {
            return new ArrayList<>(lines);
        }
    }

    /**
     * The compiler's first error (if any), then Garrett's story from "... here, your quest guide." on, without
     * Gradle's own build-failure report. Package-private for tests.
     */
    static String shown(List<String> lines) {
        int story = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).contains("here, your quest guide.")) {
                story = i;
                break;
            }
        }
        if (story < 0) return String.join("\n", lines.subList(Math.max(0, lines.size() - 25), lines.size())).strip();
        List<String> out = new ArrayList<>();
        for (int i = 0; i < story; i++) {
            if (lines.get(i).contains("error:")) {
                out.add("The compiler says:");
                // Just the file name and line: the full path is long and the same for everyone. The code and ^ lines
                // keep their spacing so the ^ still points at the spot.
                out.add("  " + lines.get(i).strip().replaceFirst("^.*[/\\\\]([^/\\\\]+\\.java:\\d+:)", "$1"));
                for (int j = i + 1; j < Math.min(story, i + 3); j++) out.add(lines.get(j));
                out.add("");
                break;
            }
        }
        for (int i = story; i < lines.size(); i++) {
            String l = lines.get(i);
            if (l.startsWith("FAILURE:") || l.startsWith("[Incubating]") || l.startsWith("BUILD ")) break;
            out.add(l);
        }
        return String.join("\n", out).strip();
    }
}
