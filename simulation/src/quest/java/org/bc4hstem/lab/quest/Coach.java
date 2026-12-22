package org.bc4hstem.lab.quest;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * {@code ./gradlew coach} (optionally {@code -Pask="why does my turret spin the other way?"}): after the quest
 * check, the guide answers with one hint. It runs the Claude Code CLI ({@code claude -p}) signed in with the team's
 * account. No API key is kept anywhere.
 *
 * <p>Read-only by construction: Claude gets only the Read, Grep and Glob tools, so it can look at the code but
 * cannot change a file or run a command. It never writes the student's code (coach-prompt.md). What it is sent:
 * the quest facts (first names only), the student's question, and the branch's diff.
 *
 * <p>Hints climb a ladder (nudge, pointer, pattern): asking about the same thing again on the same branch gives the
 * next level; a new question or branch starts at 1. {@code -Phint=1} starts over.
 *
 * <pre>
 *   &lt;repo&gt; &lt;facts.json&gt; &lt;ladder.json&gt; &lt;guide name&gt; &lt;question or ""&gt; &lt;hint or ""&gt; &lt;model or ""&gt; &lt;prompt file or ""&gt;
 * </pre>
 */
public final class Coach {
    private Coach() {}

    static final int TOP = 3;
    static final String[] LEVELS = {"", "a nudge", "a pointer", "a pattern"};
    static final int MAX_DIFF_LINES = 400;

    public static void main(String[] args) throws Exception {
        Path repo = Path.of(args[0]);
        Path factsFile = Path.of(args[1]);
        Path ladderFile = Path.of(args[2]);
        String guide = args[3];
        String question = args[4].strip();
        String hint = args[5].strip();
        String model = args[6].strip();
        String promptFile = args.length > 7 ? args[7].strip() : "";

        if (!Files.isRegularFile(factsFile)) {
            System.out.println(guide + ": the quest check didn't run, so I can't coach yet. Try ./gradlew coach again.");
            return;
        }
        Facts f = new Gson().fromJson(Files.readString(factsFile), Facts.class);
        int level = hint.isEmpty() ? climb(ladderFile, f.branch, question) : Math.max(1, Math.min(TOP, Integer.parseInt(hint)));
        save(ladderFile, f.branch, question, level);

        String system = promptFile.isEmpty() ? resource("coach-prompt.md") : Files.readString(Path.of(promptFile));
        system = system.replace("{guide}", guide);
        String message = message(f, question, level, diff(repo, f));

        List<String> cmd = command(model);
        System.out.println();
        System.out.println(guide + ", coaching. Hint " + level + " of " + TOP + ": " + LEVELS[level] + ". (Thinking, about a minute...)");
        System.out.println();
        Path systemFile = ladderFile.resolveSibling("coach-prompt.txt");
        Files.writeString(systemFile, system);
        int code = run(repo, cmd, systemFile, message);
        System.out.println();
        if (code == 127) {
            System.out.println("The coach isn't set up on this computer yet: install Claude Code and sign in with the team account.");
            System.out.println("The quest check above still works without it.");
        } else if (code != 0) {
            System.out.println("The coach couldn't answer this time (Claude Code stopped with code " + code + "). Is this computer signed in?");
        } else if (level < TOP) {
            System.out.println("Still stuck after trying it? Run the same command again for hint " + (level + 1) + ".");
        } else {
            System.out.println("That's the last hint level. Next stop: a mentor or the quest's reviewer. Asking is a skill.");
        }
    }

    /** The Claude Code command: print mode, read-only tools, no MCP servers, no saved session. */
    static List<String> command(String model) {
        List<String> cmd = new ArrayList<>(List.of("claude", "-p",
                "--tools", "Read,Grep,Glob",
                "--permission-mode", "dontAsk",
                "--strict-mcp-config",
                "--setting-sources", "project",
                "--no-session-persistence"));
        if (!model.isEmpty()) cmd.addAll(List.of("--model", model));
        return cmd;
    }

    /** What the guide is told about this moment. Package-private for tests. */
    static String message(Facts f, String question, int level, String diff) {
        JsonObject facts = JsonParser.parseString(new Gson().toJson(f)).getAsJsonObject();
        StringBuilder m = new StringBuilder();
        m.append("Hint level: ").append(level).append(" (").append(LEVELS[level]).append(")\n\n");
        m.append(question.isEmpty()
                ? "The student didn't ask anything specific. Coach them on the next step the quest check gave, and on the task.\n"
                : "The student asks: " + question + "\n");
        m.append("\nQuest check facts (JSON):\n").append(new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(facts)).append('\n');
        if (!f.taskFiles.isEmpty()) m.append("\nFiles on the task's list (read these): ").append(String.join(", ", f.taskFiles)).append('\n');
        m.append(diff.isBlank() ? "\nNo changes on this branch yet.\n" : "\nChanges on this branch so far (git diff):\n" + diff + '\n');
        return m.toString();
    }

    /** Same branch and same question (or none) as last time: one level up. Anything new: level 1. */
    static int climb(Path ladderFile, String branch, String question) {
        try {
            JsonObject last = JsonParser.parseString(Files.readString(ladderFile)).getAsJsonObject();
            boolean same = String.valueOf(branch).equals(last.get("branch").getAsString())
                    && question.equalsIgnoreCase(last.get("question").getAsString());
            return same ? Math.min(TOP, last.get("level").getAsInt() + 1) : 1;
        } catch (IOException | RuntimeException e) {
            return 1;
        }
    }

    static void save(Path ladderFile, String branch, String question, int level) throws IOException {
        JsonObject j = new JsonObject();
        j.addProperty("branch", String.valueOf(branch));
        j.addProperty("question", question);
        j.addProperty("level", level);
        Files.createDirectories(ladderFile.getParent());
        Files.writeString(ladderFile, j.toString());
    }

    /** The branch's changes since its base, committed or not, capped so the message stays small. */
    static String diff(Path repo, Facts f) {
        if (f.base == null) return "";
        QuestCheck.Git git = new QuestCheck.Git(repo);
        // From where the branch left the base, so teammates' newer work on the base isn't shown as the student's.
        String from = git.line("merge-base", "HEAD", "origin/" + f.base);
        if (from == null) return "";
        List<String> lines = git.lines("diff", "--no-color", from, "--", ".", ":(exclude)lab");
        if (lines.size() <= MAX_DIFF_LINES) return String.join("\n", lines);
        return String.join("\n", lines.subList(0, MAX_DIFF_LINES)) + "\n... (" + (lines.size() - MAX_DIFF_LINES) + " more lines; read the files)";
    }

    /** Runs Claude Code with the message on stdin and its answer straight to the console. 127: not installed. */
    static int run(Path repo, List<String> cmd, Path systemFile, String message) throws InterruptedException {
        // A file, not an argument: a long prompt with newlines doesn't survive Windows' cmd /c.
        List<String> full = new ArrayList<>(cmd);
        full.addAll(List.of("--append-system-prompt-file", systemFile.toAbsolutePath().toString()));
        Process p;
        try {
            p = start(repo, full);
        } catch (IOException notFound) {
            if (!System.getProperty("os.name", "").toLowerCase().contains("win")) return 127;
            // Windows: an npm install of Claude Code is claude.cmd, which only cmd can start.
            List<String> viaCmd = new ArrayList<>(List.of("cmd", "/c"));
            viaCmd.addAll(full);
            try {
                p = start(repo, viaCmd);
            } catch (IOException e) {
                return 127;
            }
        }
        try {
            p.getOutputStream().write(message.getBytes(StandardCharsets.UTF_8));
            p.getOutputStream().close();
        } catch (IOException e) {
            p.destroyForcibly();
            return 127;
        }
        if (!p.waitFor(5, TimeUnit.MINUTES)) {
            p.destroyForcibly();
            System.out.println("(The coach took too long, so I stopped it.)");
            return 1;
        }
        return p.exitValue();
    }

    private static Process start(Path repo, List<String> cmd) throws IOException {
        return new ProcessBuilder(cmd).directory(repo.toFile())
                .redirectOutput(ProcessBuilder.Redirect.INHERIT).redirectError(ProcessBuilder.Redirect.INHERIT).start();
    }

    static String resource(String name) throws IOException {
        try (InputStream in = Coach.class.getResourceAsStream(name)) {
            if (in == null) throw new IOException("missing " + name);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
