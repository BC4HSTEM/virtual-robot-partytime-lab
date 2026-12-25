package org.bc4hstem.lab.quest;

import java.util.ArrayList;
import java.util.List;

/**
 * Everything the quest check found out, before Garrett says any of it. Kept apart from the wording so the
 * wording can be tested without git or a network, and so the AI coach can read the same facts later
 * (they are saved as build/quest/facts.json).
 */
public final class Facts {
    /** Whether ShopTalk answered. */
    public enum Server { OK, OFFLINE, NOT_LINKED, NOT_SET_UP }

    /** How a compile went: ok, failed, not run (an earlier step failed, or turned off), or none (no such build here). */
    public enum Compile { OK, FAILED, NOT_RUN, NONE }

    // ---- git, on this computer
    public String branch;                  // null when HEAD is detached
    public String upstream;                // e.g. origin/bots/green/task/x, or null
    public List<String> uncommitted = new ArrayList<>();
    public Integer behind;                 // commits on catchUpFrom the branch doesn't have yet (null: unknown)
    public String catchUpFrom;             // where new work comes from: the quest branch for a task, else the base
    public Integer ahead;                  // commits on the branch that the base doesn't have
    public Integer unpushed;               // commits not on the upstream yet (null: no upstream)
    public List<String> changed = new ArrayList<>();   // files changed since the base, committed or not
    public List<PartyTips.Tip> tips = new ArrayList<>();

    // ---- ShopTalk
    public Server server = Server.NOT_SET_UP;
    public String match;                   // "task", "quest", "base", or null (not a quest branch)
    public String base;                    // e.g. bots/green/main
    public String questTitle;
    public String questKind;               // team or self
    public String questStatus;
    public String questBranch;
    public String problem;
    public String doneWhen;
    public int questTaskCount;
    public String taskTitle;
    public String taskStatus;
    public String coder;                   // first name of who claimed the task, or null
    public List<String> taskFiles = new ArrayList<>();
    public List<Overlap> overlaps = new ArrayList<>();
    public List<OpenQuest> openQuests = new ArrayList<>();

    // ---- compile
    public Compile robotCompile = Compile.NOT_RUN;
    public Compile simCompile = Compile.NOT_RUN;
    public List<String> compileErrors = new ArrayList<>();   // the compiler's first error lines, for the coach

    /** A file this task changes that another unfinished task changes too. */
    public record Overlap(String file, List<String> otherTasks) {}

    /** On a robot's main branch: an open quest and its tasks, so Garrett can say where to go. */
    public record OpenQuest(String title, String branch, List<OpenTask> tasks) {}

    public record OpenTask(String title, String branch, String coder, String status) {}
}
