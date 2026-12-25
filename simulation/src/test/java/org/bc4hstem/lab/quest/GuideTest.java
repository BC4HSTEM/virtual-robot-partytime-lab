package org.bc4hstem.lab.quest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.util.List;
import org.junit.jupiter.api.Test;

class GuideTest {
    /** ShopTalk's answer for Rae's task branch, as GET /api/quests/for-branch sends it. */
    static final String TASK = """
            {"ok":true,"match":"task",
             "quest":{"id":3,"kind":"team","status":"open","title":"Turret aims from the camera",
                      "problem":"The turret aims at the map cell, not the one the camera sees.",
                      "doneWhen":"In the sim the turret stays within 2 degrees while driving."},
             "branches":{"base":"bots/green/main","quest":"bots/green/quest/turret-aims"},
             "tasks":[{"id":7},{"id":8}],
             "overlaps":[{"file":"TeamCode/Turret.java","tasks":[{"taskId":7,"title":"Aim math"},{"taskId":8,"title":"Soft limits"}]},
                         {"file":"TeamCode/Other.java","tasks":[{"taskId":8,"title":"Soft limits"},{"taskId":9,"title":"Lights"}]}],
             "task":{"id":7,"title":"Aim math","status":"claimed","coderName":"Rae","files":["TeamCode/Turret.java"],
                     "branch":"bots/green/task/turret-aims-aim-math"}}
            """;

    static Facts onTask() {
        Facts f = new Facts();
        f.server = Facts.Server.OK;
        f.branch = "bots/green/task/turret-aims-aim-math";
        f.upstream = "origin/bots/green/task/turret-aims-aim-math";
        ShopTalk.read(JsonParser.parseString(TASK).getAsJsonObject(), f);
        f.behind = 0;
        f.ahead = 2;
        f.unpushed = 0;
        f.robotCompile = Facts.Compile.OK;
        f.simCompile = Facts.Compile.OK;
        return f;
    }

    @Test
    void readsTheTaskAndOnlyOverlapsThatTouchIt() {
        Facts f = onTask();
        assertEquals("Rae", f.coder);
        assertEquals("bots/green/main", f.base);
        assertEquals(List.of(new Facts.Overlap("TeamCode/Turret.java", List.of("Soft limits"))), f.overlaps);
    }

    @Test
    void theHeroIsNamedAndTheStoryHasProblemPlanOneNextAndSuccess() {
        Facts f = onTask();
        f.overlaps.clear();
        String s = Guide.tell(f);
        assertTrue(s.contains("Rae, you're on the task \"Aim math\" for the quest \"Turret aims from the camera\"."), s);
        assertTrue(s.contains("The problem: The turret aims at the map cell"), s);
        assertTrue(s.contains("[ok]   On your task branch"), s);
        assertEquals(1, s.lines().filter(l -> l.startsWith("Next: ")).count(), s);
        assertTrue(s.contains("Next: test it against Done when"), s);
        assertTrue(s.contains("Done when: In the sim the turret stays within 2 degrees while driving."), s);
    }

    @Test
    void oneNextStepInOrder() {
        Facts f = onTask();
        f.uncommitted.add("TeamCode/Turret.java");
        f.behind = 3;
        f.robotCompile = Facts.Compile.FAILED;
        assertTrue(Guide.next(f).startsWith("fix the first compiler error"));
        f.robotCompile = Facts.Compile.OK;
        assertTrue(Guide.next(f).startsWith("commit your 1 changed file "));
        f.uncommitted.clear();
        assertTrue(Guide.next(f).startsWith("merge bots/green/main into your branch"));
        f.behind = 0;
        assertTrue(Guide.next(f).startsWith("talk to whoever has \"Soft limits\""));
        f.overlaps.clear();
        f.unpushed = 2;
        assertTrue(Guide.next(f).startsWith("push your commits"));
    }

    @Test
    void aTaskCatchesUpFromItsQuestBranch() {
        Facts f = onTask();
        f.behind = 2;
        f.catchUpFrom = f.questBranch;
        String next = Guide.next(f);
        assertTrue(next.startsWith("merge " + f.questBranch + " into your branch:  git merge origin/" + f.questBranch), next);
        assertTrue(next.contains("Teammates' finished tasks and bots/green/main's new work"), next);
        assertTrue(Guide.tell(f).contains("2 new commits on " + f.questBranch + " to merge in"), Guide.tell(f));
    }

    @Test
    void aTaskBranchThatPushesOntoTheSharedQuestBranchComesFirst() {
        Facts f = onTask();
        f.upstream = "origin/bots/green/quest/turret-aims";
        f.robotCompile = Facts.Compile.FAILED;
        assertTrue(Guide.next(f).startsWith("point your branch at its own name:  git push -u origin bots/green/task/turret-aims-aim-math"));
        assertTrue(Guide.tell(f).contains("[todo] Your branch pushes to origin/bots/green/quest/turret-aims"));
    }

    @Test
    void onMainItListsWhereToGo() {
        Facts f = new Facts();
        f.server = Facts.Server.OK;
        f.branch = "bots/green/main";
        ShopTalk.read(JsonParser.parseString("""
                {"ok":true,"match":"base","robot":"green","base":"bots/green/main","quests":[
                  {"id":3,"title":"Turret aims","branch":"bots/green/quest/turret-aims","tasks":[
                    {"title":"Aim math","branch":"bots/green/task/turret-aims-aim-math","coderName":"Rae","status":"claimed"},
                    {"title":"Soft limits","branch":"bots/green/task/turret-aims-soft-limits","coderName":null,"status":"open"}]}]}
                """).getAsJsonObject(), f);
        String s = Guide.tell(f);
        assertTrue(s.contains("bots/green/task/turret-aims-aim-math (Rae)"), s);
        assertTrue(s.contains("bots/green/task/turret-aims-soft-limits (open)"), s);
        assertTrue(s.contains("Next: switch to your task's branch"), s);
    }

    @Test
    void offlineItStillChecksThisComputer() {
        Facts f = new Facts();
        f.server = Facts.Server.OFFLINE;
        f.branch = "bots/green/task/x-y";
        f.uncommitted.add("TeamCode/A.java");
        String s = Guide.tell(f);
        assertTrue(s.contains("ShopTalk didn't answer"), s);
        assertTrue(s.contains("[todo] 1 file changed but not committed"), s);
        assertFalse(s.contains("Done when"), s);
    }

    @Test
    void neverJudges() {
        Facts f = onTask();
        f.robotCompile = Facts.Compile.FAILED;
        f.uncommitted.add("a");
        String s = Guide.tell(f).toLowerCase();
        for (String word : List.of("wrong", "bad", "fail", "error!", "stupid", "should have")) {
            assertFalse(s.contains(word), "Garrett said '" + word + "': " + s);
        }
    }

    @Test
    void partyTipsMatchTheHook() {
        List<PartyTips.Tip> tips = PartyTips.forCommits(List.of(
                "R(turret): aim from the camera\n\nDid: things",
                "fixed stuff",
                "R(subsystem): summary",
                "Merge branch 'bots/green/main'",
                "Y(turret): limits\nRoot cause: wrap at 180"), "PARTY");
        assertEquals(List.of("fixed stuff", "R(subsystem): summary"), tips.stream().map(PartyTips.Tip::summary).toList());
        assertEquals(1, PartyTips.forCommits(List.of("R(turret): aim"), "IDEAS").size());
    }
}
