package org.bc4hstem.lab.quest;

import java.util.ArrayList;
import java.util.List;

/**
 * Garrett the Carrot, the team mascot, as the guide in the student's story (docs/quest.md in ShopTalk:
 * "The student is the hero, the coach is the guide"). The student is the hero. Garrett names the problem,
 * shows the plan as a checklist, gives exactly one next step, warns once about what goes wrong if it's
 * skipped, and says what success looks like. Kind, short, never a judge, and never writes the code.
 *
 * Plain ASCII on purpose: Windows consoles show emoji and ticks as question marks.
 */
public final class Guide {
    private Guide() {}

    static final String OK = "  [ok]   ";
    static final String LOOK = "  [look] ";
    static final String TODO = "  [todo] ";

    /** The team's guide; a season repo can rename it with quest.guide in gradle.properties. */
    public static final String DEFAULT_NAME = "Garrett the Carrot";

    /** The whole story, ready to print. */
    public static String tell(Facts f) {
        return tell(f, DEFAULT_NAME);
    }

    public static String tell(Facts f, String name) {
        List<String> out = new ArrayList<>();
        out.add("");
        out.add(name + " here, your quest guide.");
        out.add("");
        greeting(f, out);
        plan(f, out);
        out.add("");
        out.add("Next: " + next(f));
        if (f.doneWhen != null && !f.doneWhen.isBlank()) {
            out.add("");
            out.add("Done when: " + f.doneWhen.strip());
        }
        out.add("");
        return String.join(System.lineSeparator(), out);
    }

    // ---- who, and what the problem is ------------------------------------------------------------

    private static void greeting(Facts f, List<String> out) {
        String who = f.coder != null ? f.coder + ", you're" : "You're";
        if ("task".equals(f.match)) {
            out.add(who + " on the task \"" + f.taskTitle + "\" for the quest \"" + f.questTitle + "\".");
        } else if ("quest".equals(f.match)) {
            out.add("You're on the branch for the quest \"" + f.questTitle + "\".");
        } else if ("base".equals(f.match)) {
            out.add("You're on " + f.branch + ", the robot's main branch. Quests happen on their own branches,");
            out.add("so main stays working for everyone.");
        } else if (f.branch == null) {
            out.add("You're not on a branch right now (git calls it a detached HEAD). Nothing is lost.");
        } else if (f.server == Facts.Server.OK) {
            out.add("You're on " + f.branch + ". ShopTalk doesn't know it as a quest branch.");
        } else {
            out.add("You're on " + f.branch + ".");
        }
        switch (f.server) {
            case OFFLINE -> out.add("(ShopTalk didn't answer, so I can only check this computer.)");
            case NOT_LINKED -> out.add("(This computer isn't linked to ShopTalk yet. A mentor runs ./gradlew questLink once.)");
            case NOT_SET_UP -> out.add("(No ShopTalk address: set shoptalk.url in gradle.properties to see quests.)");
            default -> {}
        }
        if (f.problem != null && !f.problem.isBlank()) {
            out.add("");
            out.add("The problem: " + oneLine(f.problem));
        }
    }

    // ---- the plan: a checklist ------------------------------------------------------------------

    private static void plan(Facts f, List<String> out) {
        out.add("");
        if ("base".equals(f.match)) {
            if (f.openQuests.isEmpty()) {
                out.add(LOOK + "No open quests on this robot yet. A mentor posts them in ShopTalk, or you can propose one.");
                return;
            }
            out.add("Open quests and their task branches:");
            for (Facts.OpenQuest q : f.openQuests) {
                out.add("  " + q.title());
                if (q.tasks().isEmpty()) out.add("      " + q.branch());
                for (Facts.OpenTask t : q.tasks()) {
                    String by = t.coder() != null ? " (" + t.coder() + ")" : " (open)";
                    out.add("      " + t.branch() + by);
                }
            }
            return;
        }
        out.add("Your plan:");
        if (f.branch == null) {
            out.add(TODO + "Get on your task branch");
        } else if ("task".equals(f.match)) {
            out.add(OK + "On your task branch");
        } else if ("quest".equals(f.match) && f.questTaskCount > 0) {
            out.add(LOOK + "This quest is split into tasks. Code goes on a task branch, so two people never share one");
        } else if ("quest".equals(f.match)) {
            out.add(OK + "On the quest branch");
        }
        if ("self".equals(f.questKind) && !"open".equals(f.questStatus)) {
            out.add(LOOK + "A side quest: explore freely. It joins team branches after a mentor approves it");
        }
        if (trapped(f)) {
            out.add(TODO + "Your branch pushes to " + f.upstream + ", which is shared. It should push to its own name");
        }
        if (f.coder == null && "task".equals(f.match)) {
            out.add(LOOK + "No one has claimed this task. Claim it on the quest page so others know");
        }
        for (Facts.Overlap o : f.overlaps) {
            out.add(LOOK + o.file() + " is changed by " + String.join(", ", quoted(o.otherTasks())) + " too");
        }
        List<String> extra = extraFiles(f);
        if (!extra.isEmpty()) {
            out.add(LOOK + "Changed, but not on the task's file list: " + String.join(", ", shortNames(extra)));
        }
        if (!f.uncommitted.isEmpty()) {
            out.add(TODO + plural(f.uncommitted.size(), "file") + " changed but not committed");
        } else if (f.branch != null) {
            out.add(OK + "Everything is committed");
        }
        if (f.behind != null) {
            out.add(f.behind == 0 ? OK + "Up to date with " + from(f) : TODO + plural(f.behind, "new commit") + " on " + from(f) + " to merge in");
        }
        if (f.robotCompile != Facts.Compile.NONE) out.add(compileLine("Robot code builds", f.robotCompile));
        if (f.simCompile != Facts.Compile.NONE) out.add(compileLine("Simulator builds", f.simCompile));
        if (!f.tips.isEmpty()) {
            PartyTips.Tip t = f.tips.get(0);
            out.add(LOOK + plural(f.tips.size(), "commit") + " won't show in the notebook yet. For \"" + t.summary() + "\": " + t.tip());
        } else if (f.ahead != null && f.ahead > 0) {
            out.add(OK + plural(f.ahead, "commit") + ", all ready for the notebook");
        }
        if (f.unpushed != null && f.unpushed > 0) {
            out.add(TODO + plural(f.unpushed, "commit") + " not pushed yet");
        } else if (f.upstream == null && f.ahead != null && f.ahead > 0) {
            out.add(TODO + "Not pushed yet");
        }
    }

    private static String compileLine(String what, Facts.Compile c) {
        return switch (c) {
            case OK -> OK + what;
            case FAILED -> TODO + what.replace("builds", "doesn't build yet") + " (the first error is above)";
            case NOT_RUN, NONE -> LOOK + what.replace("builds", "build") + ": not checked this time";
        };
    }

    // ---- exactly one next step --------------------------------------------------------------------

    /** The one thing to do now. Earlier steps first: no point fixing a build on the wrong branch. */
    public static String next(Facts f) {
        if ("base".equals(f.match) || f.branch == null) {
            return "switch to your task's branch (listed in ShopTalk on the quest page). In SourceTree, double-click it"
                    + " under Remote; if it isn't there yet, follow the quest page's \"make the branch\" steps.";
        }
        if (trapped(f)) {
            return "point your branch at its own name:  git push -u origin " + f.branch
                    + "   (SourceTree: Push, tick only this branch). Then you can't push onto a shared branch by mistake.";
        }
        if (f.robotCompile == Facts.Compile.FAILED || f.simCompile == Facts.Compile.FAILED) {
            return "fix the first compiler error above (it names the file and the line), then run ./gradlew quest"
                    + " again. One error often causes the rest.";
        }
        if (!f.uncommitted.isEmpty()) {
            return "commit your " + plural(f.uncommitted.size(), "changed file") + " with a message like  R(part): what you did";
        }
        if (f.behind != null && f.behind > 0) {
            String from = from(f);
            String why = from.equals(f.questBranch)
                    ? "Teammates' finished tasks and " + f.base + "'s new work land now, while they're small."
                    : "Others' work lands now, while it's small.";
            return "merge " + from + " into your branch:  git merge origin/" + from
                    + "   (SourceTree: Merge, pick origin/" + from + "). " + why;
        }
        if (!f.overlaps.isEmpty()) {
            return "talk to whoever has " + String.join(", ", quoted(f.overlaps.get(0).otherTasks()))
                    + " before you push, so you don't both change " + shortName(f.overlaps.get(0).file()) + " the same way.";
        }
        if ((f.unpushed != null && f.unpushed > 0) || (f.upstream == null && f.ahead != null && f.ahead > 0)) {
            return "push your commits so your team can see them:  git push -u origin " + f.branch;
        }
        if (f.ahead == null || f.ahead == 0) {
            return "start coding. Small steps: change one thing, run ./gradlew quest, commit.";
        }
        if (f.doneWhen != null && !f.doneWhen.isBlank()) {
            // ShopTalk moves the task to In review by itself when the pull request opens; students can't set it.
            if (f.questBranch != null && !f.questBranch.equals(f.branch)) {
                return "test it against Done when (below) in the simulator:  ./gradlew :Simulation:run. When it passes,"
                        + " open a pull request from " + f.branch + " into " + f.questBranch
                        + " (SourceTree: Repository > Create Pull Request). ShopTalk then marks your task In review.";
            }
            return "test it against Done when (below) in the simulator:  ./gradlew :Simulation:run. When it passes,"
                    + " show a mentor, and ask them to bring it to the team from the quest page.";
        }
        return "test it in the simulator:  ./gradlew :Simulation:run";
    }

    // ---- helpers -----------------------------------------------------------------------------------

    /** The branch new work is merged in from (see Facts.catchUpFrom); the base when the check didn't say. */
    static String from(Facts f) {
        return f.catchUpFrom != null ? f.catchUpFrom : f.base;
    }

    /** A task branch that tracks the shared quest branch or the base pushes onto someone else's work. */
    static boolean trapped(Facts f) {
        if (f.upstream == null || f.branch == null) return false;
        String up = f.upstream.replaceFirst("^[^/]+/", "");
        return !up.equals(f.branch) && (up.equals(f.questBranch) || up.equals(f.base) || up.endsWith("/main"));
    }

    static List<String> extraFiles(Facts f) {
        if (f.taskFiles.isEmpty()) return List.of();
        return f.changed.stream().filter(c -> f.taskFiles.stream().noneMatch(t -> c.equals(t) || c.startsWith(t.endsWith("/") ? t : t + "/"))).toList();
    }

    static String plural(int n, String word) {
        return n + " " + word + (n == 1 ? "" : "s");
    }

    private static List<String> quoted(List<String> names) {
        return names.stream().map(n -> "\"" + n + "\"").toList();
    }

    static String shortName(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    private static List<String> shortNames(List<String> paths) {
        List<String> names = new ArrayList<>(paths.stream().map(Guide::shortName).limit(5).toList());
        if (paths.size() > 5) names.add("and " + (paths.size() - 5) + " more");
        return names;
    }

    private static String oneLine(String s) {
        String flat = s.strip().replaceAll("\\s+", " ");
        return flat.length() > 200 ? flat.substring(0, 197) + "..." : flat;
    }
}
