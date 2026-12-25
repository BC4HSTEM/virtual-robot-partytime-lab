package org.bc4hstem.lab.quest;

import com.google.gson.GsonBuilder;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * {@code ./gradlew quest}: where am I on my quest, and what do I do next? Reads git on this computer and
 * the quest from ShopTalk, then Garrett the Carrot (see {@link Guide}) tells the student. No AI here: these
 * are plain checks, and they never change anything.
 *
 * <pre>
 *   check &lt;repo&gt; &lt;shoptalk url or ""&gt; &lt;robot compile&gt; &lt;sim compile&gt; &lt;facts.json&gt; [letters] [guide] [compile log]
 *   link  &lt;shoptalk url&gt;
 * </pre>
 */
public final class QuestCheck {
    private QuestCheck() {}

    public static void main(String[] args) throws Exception {
        if (args.length >= 2 && args[0].equals("link")) {
            link(args[1]);
            return;
        }
        if (args.length < 5 || !args[0].equals("check")) {
            System.out.println("Run it with ./gradlew quest");
            return;
        }
        Path repo = Path.of(args[1]);
        String url = args[2];
        Facts f = new Facts();
        f.robotCompile = Facts.Compile.valueOf(args[3]);
        f.simCompile = Facts.Compile.valueOf(args[4]);
        String letters = args.length > 6 ? args[6] : "PARTY";
        String guide = args.length > 7 ? args[7] : Guide.DEFAULT_NAME;
        if (args.length > 8 && Files.isRegularFile(Path.of(args[8]))) f.compileErrors.addAll(firstErrors(Files.readAllLines(Path.of(args[8]))));
        gather(repo, url, letters, f);
        System.out.println(Guide.tell(f, guide));
        Path out = Path.of(args[5]);
        Files.createDirectories(out.getParent());
        Files.writeString(out, new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(f));
    }

    static void gather(Path repo, String url, String letters, Facts f) {
        Git git = new Git(repo);
        f.branch = git.line("symbolic-ref", "--short", "-q", "HEAD");
        f.upstream = git.line("rev-parse", "--abbrev-ref", "--symbolic-full-name", "@{u}");
        for (String s : git.lines("status", "--porcelain=v1", "-uall")) {
            if (s.length() > 3) f.uncommitted.add(path(s.substring(3)));
        }
        if (url == null || url.isBlank()) f.server = Facts.Server.NOT_SET_UP;
        else if (f.branch != null) new ShopTalk(url).lookUp(f.branch, f);
        if (f.branch == null || "base".equals(f.match)) return;

        // Offline, guess the base from the branch name: bots/green/task/x -> bots/green/main.
        if (f.base == null && f.branch.matches(".+/(task|quest|self)/[^/]+")) f.base = f.branch.replaceFirst("/(task|quest|self)/[^/]+$", "/main");
        if (f.base == null) return;
        git.run(30, "fetch", "-q", "origin", f.base);
        // A task catches up from its quest branch: teammates' finished tasks land there, and GitHub keeps it up to date
        // with the base (the season repo's Quest branches workflow). Anything else catches up from the base.
        f.catchUpFrom = f.base;
        if ("task".equals(f.match) && f.questBranch != null && !f.questBranch.equals(f.branch)) {
            git.run(30, "fetch", "-q", "origin", f.questBranch);
            if (git.line("rev-parse", "-q", "--verify", "origin/" + f.questBranch) != null) f.catchUpFrom = f.questBranch;
        }
        String remoteBase = "origin/" + f.catchUpFrom;
        if (git.line("rev-parse", "-q", "--verify", remoteBase) == null) return;
        f.behind = count(git.line("rev-list", "--count", "HEAD.." + remoteBase));
        f.ahead = count(git.line("rev-list", "--count", remoteBase + "..HEAD"));
        if (f.upstream != null) f.unpushed = count(git.line("rev-list", "--count", "@{u}..HEAD"));
        Set<String> changed = new LinkedHashSet<>(git.lines("diff", "--name-only", remoteBase + "...HEAD"));
        changed.addAll(f.uncommitted);
        f.changed.addAll(changed);
        String log = String.join("\n", git.lines("log", "--no-merges", "--format=%B%x1e", remoteBase + "..HEAD"));
        List<String> messages = new ArrayList<>();
        for (String m : log.split("\u001e")) if (!m.isBlank()) messages.add(m.strip());
        f.tips.addAll(PartyTips.forCommits(messages, letters));
    }

    /** {@code ./gradlew questLink}: a mentor types the team code once per computer. */
    static void link(String url) throws IOException, InterruptedException {
        if (url == null || url.isBlank()) {
            System.out.println("Set shoptalk.url in gradle.properties first, e.g. shoptalk.url=https://your-shoptalk.workers.dev");
            return;
        }
        String code = System.getenv("SHOPTALK_JOIN_CODE");
        if (code == null || code.isBlank()) {
            System.out.print("Mentor: type the ShopTalk team code and press Enter: ");
            System.out.flush();
            code = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8)).readLine();
        }
        if (code == null || code.isBlank()) {
            System.out.println("No code typed; nothing changed.");
            return;
        }
        String problem = new ShopTalk(url).link(code);
        System.out.println(problem == null
                ? "Linked. This computer can now see quests: run ./gradlew quest on any quest branch."
                : "Not linked: " + problem);
    }

    /** From the first line with "error:" on, at most 40 lines: enough for the coach to explain the first error. */
    static List<String> firstErrors(List<String> log) {
        for (int i = 0; i < log.size(); i++) {
            if (log.get(i).contains("error:")) return new ArrayList<>(log.subList(i, Math.min(log.size(), i + 40)));
        }
        return List.of();
    }

    private static Integer count(String s) {
        try {
            return s == null ? null : Integer.parseInt(s.strip());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** git status shows renames as "old -> new" and quotes odd names. */
    private static String path(String s) {
        int arrow = s.indexOf(" -> ");
        String p = arrow >= 0 ? s.substring(arrow + 4) : s;
        return p.startsWith("\"") && p.endsWith("\"") ? p.substring(1, p.length() - 1) : p;
    }

    /** A few read-only git commands. Never writes anything except the fetch of the base branch. */
    static final class Git {
        private final Path dir;

        Git(Path dir) {
            this.dir = dir;
        }

        String line(String... args) {
            List<String> out = run(15, args);
            return out == null || out.isEmpty() ? null : out.get(0).strip();
        }

        List<String> lines(String... args) {
            List<String> out = run(15, args);
            return out == null ? List.of() : out;
        }

        /** Output lines, or null if git failed or took too long. */
        List<String> run(int seconds, String... args) {
            List<String> cmd = new ArrayList<>(List.of("git", "-c", "core.quotepath=off"));
            cmd.addAll(List.of(args));
            Path out = null;
            try {
                out = Files.createTempFile("quest-git", ".txt");
                ProcessBuilder pb = new ProcessBuilder(cmd).directory(dir.toFile())
                        .redirectOutput(out.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD);
                // Never wait on a password prompt: the check runs without anyone at the git prompt.
                pb.environment().put("GIT_TERMINAL_PROMPT", "0");
                pb.environment().putIfAbsent("GIT_SSH_COMMAND", "ssh -o BatchMode=yes");
                Process p = pb.start();
                p.getOutputStream().close();
                if (!p.waitFor(seconds, TimeUnit.SECONDS)) {
                    p.destroyForcibly();
                    return null;
                }
                return p.exitValue() == 0 ? Files.readAllLines(out, StandardCharsets.UTF_8) : null;
            } catch (IOException e) {
                return null;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            } finally {
                if (out != null) {
                    try {
                        Files.deleteIfExists(out);
                    } catch (IOException ignored) {
                        // a temp file; the OS clears it
                    }
                }
            }
        }
    }
}
