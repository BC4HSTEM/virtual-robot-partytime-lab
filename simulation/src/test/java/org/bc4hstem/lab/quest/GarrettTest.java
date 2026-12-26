package org.bc4hstem.lab.quest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The Garrett window's logic, without opening a window or calling Claude. */
class GarrettTest {
    @TempDir
    Path tmp;

    @Test
    void theChatIsReadOnlyAndSavesNothing() {
        List<String> cmd = ChatSession.command(Path.of("rules.txt"), "");
        String all = String.join(" ", cmd);
        assertTrue(all.contains("--tools Read,Grep,Glob,Bash,Skill"), all);
        assertTrue(all.contains("--permission-mode dontAsk"), all);
        assertTrue(all.contains("--no-session-persistence"), all);
        assertTrue(all.contains("--strict-mcp-config"), all);
        assertTrue(cmd.containsAll(List.of("Bash(./gradlew quest*)", "Bash(git status*)", "Bash(git diff*)", "Bash(git log*)")));
        for (String tool : List.of("Edit", "Write", "WebFetch", "NotebookEdit", "Bash(*)", "Bash(git push", "Bash(git commit")) {
            assertFalse(all.contains(tool), tool);
        }
        assertEquals(List.of("--model", "sonnet"), ChatSession.command(Path.of("r"), "sonnet").subList(cmd.size(), cmd.size() + 2));
    }

    @Test
    void readsClaudesStream() {
        List<ChatSession.Event> e = ChatSession.parse("""
                {"type":"assistant","message":{"content":[{"type":"text","text":"Hi **Rae**!"},
                 {"type":"tool_use","name":"Read","input":{"file_path":"/x/TeamCode/Turrent.java"}},
                 {"type":"tool_use","name":"Bash","input":{"command":"./gradlew quest --console=plain -q"}}]}}""");
        assertEquals(List.of(
                new ChatSession.Event(ChatSession.Event.Kind.TEXT, "Hi Rae!"),
                new ChatSession.Event(ChatSession.Event.Kind.ACTIVITY, "reading Turrent.java"),
                new ChatSession.Event(ChatSession.Event.Kind.ACTIVITY, "running the quest check")), e);
        assertEquals(ChatSession.Event.Kind.DONE, ChatSession.parse("{\"type\":\"result\",\"subtype\":\"success\",\"is_error\":false,\"result\":\"ok\"}").get(0).kind());
        ChatSession.Event err = ChatSession.parse("{\"type\":\"result\",\"is_error\":true,\"result\":\"Not logged in · Please run /login\"}").get(0);
        assertEquals(ChatSession.Event.Kind.ERROR, err.kind());
        assertTrue(err.text().contains("isn't signed in"), err.text());
        assertEquals(List.of(), ChatSession.parse("{\"type\":\"system\",\"subtype\":\"init\"}"));
        assertEquals(List.of(), ChatSession.parse("not json"));
    }

    @Test
    void theRulesAreTheCoachesRulesWithTheGuidesName() throws Exception {
        String rules = Files.readString(ChatSession.writeRules(tmp, "Garrett the Carrot", ""));
        assertTrue(rules.contains("You are Garrett the Carrot"), rules);
        assertFalse(rules.contains("{guide}"));
        assertTrue(rules.contains("Never write the student's code."));
        assertTrue(rules.contains("quest-coach skill"));
        Path own = Files.writeString(tmp.resolve("ours.md"), "You are {guide}, our own rules.");
        String ours = Files.readString(ChatSession.writeRules(tmp.resolve("b"), "Sprout", own.toString()));
        assertTrue(ours.startsWith("You are Sprout, our own rules.") && ours.contains("In the Garrett window"), ours);
    }

    @Test
    void theCheckShowsTheFirstErrorAndGarrettsStoryOnly() {
        List<String> out = List.of(
                "Note: deprecated API",
                "/Users/rae/biobuzz/TeamCode/src/main/java/org/x/Turrent.java:24: error: ';' expected",
                "    private static final double TURRET_GEAR_RATIO = 4.0",
                "                                                       ^",
                "",
                "Garrett the Carrot here, your quest guide.",
                "",
                "Next: fix the first compiler error above.",
                "",
                "FAILURE: Build failed with an exception.",
                "* What went wrong:");
        String shown = QuestRunner.shown(out);
        assertTrue(shown.startsWith("The compiler says:\n  Turrent.java:24: error: ';' expected\n    private static final double"), shown);
        assertTrue(shown.contains("\n                                                       ^"), "the ^ keeps its place: " + shown);
        assertTrue(shown.contains("Garrett the Carrot here, your quest guide.") && shown.endsWith("Next: fix the first compiler error above."), shown);
        assertFalse(shown.contains("FAILURE") || shown.contains("/Users/rae") || shown.contains("Note:"), shown);
        assertEquals("BUILD FAILED", QuestRunner.shown(List.of("BUILD FAILED")));
    }

    @Test
    void theCheckEndsWhenGradlewEndsEvenIfADaemonKeepsTheOutputOpen() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeFalse(Env.WINDOWS, "uses sh");
        // Like a Gradle daemon started by this run: a child that outlives gradlew and holds its output.
        Process p = new ProcessBuilder("sh", "-c", "echo checked; sleep 30 &").redirectErrorStream(true).start();
        long start = System.nanoTime();
        List<String> out = QuestRunner.collect(p, 1);
        assertTrue(System.nanoTime() - start < 15_000_000_000L, "waited for the child");
        assertEquals("checked", out.get(0));
    }

    @Test
    void findsClaudeAndGradlesJavaFromABarePath() {
        Map<String, String> env = new HashMap<>(Map.of("PATH", "/usr/bin"));
        System.setProperty("quest.gradleJavaHome", "/jdk");
        try {
            Env.fill(env);
        } finally {
            System.clearProperty("quest.gradleJavaHome");
        }
        assertTrue(env.get("PATH").startsWith(System.getProperty("user.home") + File.separator + ".local" + File.separator + "bin"), env.get("PATH"));
        assertTrue(env.get("PATH").endsWith(File.pathSeparator + "/usr/bin"));
        assertEquals("/jdk", env.get("JAVA_HOME"));
        Map<String, String> own = new HashMap<>(Map.of("PATH", "/usr/bin", "JAVA_HOME", "/mine"));
        Env.fill(own);
        assertEquals("/mine", own.get("JAVA_HOME"), "a JAVA_HOME someone set is kept");
    }

    @Test
    void sayWhyClaudeCodeStopped() {
        // Windows without Claude Code: cmd /c claude starts, then cmd says it can't find it.
        String missing = ChatSession.whyClosed("'claude' is not recognized as an internal or external command,\noperable program or batch file.", 1);
        assertTrue(missing.contains("isn't installed"), missing);
        assertTrue(ChatSession.whyClosed("", 9009).contains("isn't installed"));
        assertTrue(ChatSession.whyClosed("Invalid API key · Please run /login", 1).contains("/login"));
        String old = ChatSession.whyClosed("error: unknown option '--no-session-persistence'", 1);
        assertTrue(old.contains("claude update") && old.contains("--no-session-persistence"), old);
        String other = ChatSession.whyClosed("something\nbroke badly", 1);
        assertTrue(other.contains("broke badly") && !other.contains("something"), other);
        assertTrue(ChatSession.whyClosed("", null).endsWith("see what's wrong."));
    }
}
