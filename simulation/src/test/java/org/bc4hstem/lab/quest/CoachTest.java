package org.bc4hstem.lab.quest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CoachTest {
    @TempDir
    Path tmp;

    @Test
    void claudeGetsOnlyReadOnlyToolsAndNoServersOrSavedSession() {
        List<String> cmd = Coach.command("");
        assertEquals(List.of("claude", "-p", "--tools", "Read,Grep,Glob", "--permission-mode", "dontAsk",
                "--strict-mcp-config", "--setting-sources", "project", "--no-session-persistence"), cmd);
        for (String tool : List.of("Edit", "Write", "Bash", "WebFetch", "NotebookEdit")) {
            assertFalse(String.join(" ", cmd).contains(tool), tool);
        }
        assertEquals(List.of("--model", "sonnet"), Coach.command("sonnet").subList(cmd.size(), cmd.size() + 2));
    }

    @Test
    void askingAgainClimbsTheLadderAndANewQuestionStartsOver() throws Exception {
        Path ladder = tmp.resolve("quest/coach-ladder.json");
        String b = "bots/green/task/turret-aims-aim-math";
        assertEquals(1, Coach.climb(ladder, b, "why does it spin?"));
        Coach.save(ladder, b, "why does it spin?", 1);
        assertEquals(2, Coach.climb(ladder, b, "Why does it spin?"));
        Coach.save(ladder, b, "why does it spin?", 3);
        assertEquals(3, Coach.climb(ladder, b, "why does it spin?"));
        assertEquals(1, Coach.climb(ladder, b, "how do I tune kP?"));
        assertEquals(1, Coach.climb(ladder, "bots/green/task/other", "why does it spin?"));
    }

    @Test
    void theMessageCarriesTheFactsQuestionLevelAndDiff() {
        Facts f = GuideTest.onTask();
        f.compileErrors.add("Turret.java:12: error: ';' expected");
        String m = Coach.message(f, "why does it spin?", 2, "+ int aim;");
        assertTrue(m.startsWith("Hint level: 2 (a pointer)"), m);
        assertTrue(m.contains("The student asks: why does it spin?"), m);
        assertTrue(m.contains("\"doneWhen\": \"In the sim the turret stays within 2 degrees while driving.\""), m);
        assertTrue(m.contains("Turret.java:12: error: ';' expected"), m);
        assertTrue(m.contains("Files on the task's list (read these): TeamCode/Turret.java"), m);
        assertTrue(m.contains("+ int aim;"), m);
        assertTrue(Coach.message(f, "", 1, "").contains("didn't ask anything specific"));
    }

    @Test
    void thePromptKeepsTheGuideRules() throws Exception {
        String p = Coach.resource("coach-prompt.md");
        assertTrue(p.contains("{guide}"));
        assertTrue(p.contains("Never write the student's code."));
        assertTrue(p.contains("Never judge."));
        assertTrue(p.contains("exactly one line that starts with \"Next:\""));
        assertTrue(p.contains("Level 1, a nudge") && p.contains("Level 2, a pointer") && p.contains("Level 3, a pattern"));
    }

    @Test
    void keepsTheFirstCompilerErrorOn() {
        List<String> log = List.of("> Task :x", "warning: thing", "A.java:3: error: ';' expected", "  int x = 1", "           ^", "1 error");
        assertEquals(log.subList(2, 6), QuestCheck.firstErrors(log));
        assertEquals(List.of(), QuestCheck.firstErrors(List.of("all good")));
    }
}
