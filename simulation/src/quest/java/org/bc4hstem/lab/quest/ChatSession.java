package org.bc4hstem.lab.quest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * One conversation with Garrett in the Garrett window: a single Claude Code process ({@code claude -p} with
 * stream-json in and out) that stays open while the window does, so Garrett remembers the conversation. Nothing is
 * saved to disk ({@code --no-session-persistence}), so the next student on the computer can't reopen it.
 *
 * <p>Read-only like the other coaches: Claude gets Read, Grep, Glob and Skill, and Bash only for the quest check and
 * read-only git ({@code --permission-mode dontAsk} refuses everything else).
 */
public final class ChatSession implements AutoCloseable {

    /** What the window hears back. Called on the reader thread: hop to the UI thread before touching it. */
    public interface Listener {
        void text(String text);

        void activity(String what);

        /** The turn is over. error is null when it went fine, else something to show the student. */
        void done(String error);
    }

    /** One line of Claude Code's stream-json output, boiled down to what the window shows. */
    record Event(Kind kind, String text) {
        enum Kind { TEXT, ACTIVITY, DONE, ERROR, OTHER }
    }

    private final Path repo;
    private final List<String> command;
    private Process process;
    private Writer in;
    private volatile Listener listener;
    private volatile boolean closing;
    /** The last lines Claude Code wrote to stderr: why it stopped, when it stops early. */
    private final Deque<String> errLines = new ArrayDeque<>();

    public ChatSession(Path repo, Path rulesFile, String model) {
        this.repo = repo;
        this.command = command(rulesFile, model);
    }

    /** The Claude Code command. Package-private for tests. */
    static List<String> command(Path rulesFile, String model) {
        List<String> cmd = new ArrayList<>(List.of("claude", "-p",
                "--input-format", "stream-json", "--output-format", "stream-json", "--verbose",
                "--tools", "Read,Grep,Glob,Bash,Skill",
                "--permission-mode", "dontAsk",
                "--allowedTools", "Bash(./gradlew quest*)", "Bash(gradlew.bat quest*)",
                "Bash(git status*)", "Bash(git diff*)", "Bash(git log*)",
                "--strict-mcp-config", "--setting-sources", "project", "--no-session-persistence",
                "--append-system-prompt-file", rulesFile.toAbsolutePath().toString()));
        if (model != null && !model.isBlank()) cmd.addAll(List.of("--model", model));
        return cmd;
    }

    /** Starts Claude Code. Throws if it isn't installed (or can't be found). */
    public void start() throws IOException {
        IOException first;
        try {
            process = Env.start(new ProcessBuilder(command).directory(repo.toFile()));
        } catch (IOException e) {
            first = e;
            if (!Env.WINDOWS) throw e;
            // An npm install of Claude Code on Windows is claude.cmd, which only cmd can start.
            List<String> viaCmd = new ArrayList<>(List.of("cmd", "/c"));
            viaCmd.addAll(command);
            try {
                process = Env.start(new ProcessBuilder(viaCmd).directory(repo.toFile()));
            } catch (IOException again) {
                throw first;
            }
        }
        in = new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8);
        Thread reader = new Thread(this::read, "garrett-chat");
        reader.setDaemon(true);
        reader.start();
        // Read stderr too: it says why Claude Code stopped (not installed, not signed in, ...), and an unread pipe can fill up.
        Thread errors = new Thread(this::readErrors, "garrett-chat-errors");
        errors.setDaemon(true);
        errors.start();
    }

    public boolean started() {
        return process != null && process.isAlive();
    }

    /** Sends what the student typed. The answer comes back through the listener. */
    public synchronized void send(String message, Listener l) throws IOException {
        this.listener = l;
        if (!process.isAlive()) {
            l.done(whyClosed(errorTail(), process.exitValue()));
            return;
        }
        JsonObject msg = new JsonObject();
        msg.addProperty("role", "user");
        msg.addProperty("content", message);
        JsonObject line = new JsonObject();
        line.addProperty("type", "user");
        line.add("message", msg);
        in.write(line + "\n");
        in.flush();
    }

    private void read() {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                Listener l = listener;
                if (l == null) continue;
                for (Event e : parse(line)) {
                    switch (e.kind()) {
                        case TEXT -> l.text(e.text());
                        case ACTIVITY -> l.activity(e.text());
                        case DONE -> l.done(null);
                        case ERROR -> l.done(e.text());
                        default -> {}
                    }
                }
            }
        } catch (IOException ignored) {
            // the window closed
        }
        if (closing) return;
        Integer exit = null;
        try {
            if (process.waitFor(3, TimeUnit.SECONDS)) exit = process.exitValue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        String why = whyClosed(errorTail(), exit);
        System.err.println("Garrett's Claude Code stopped (exit " + exit + "):\n" + errorTail());
        Listener l = listener;
        if (l != null) l.done(why);
    }

    private void readErrors() {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isBlank()) continue;
                synchronized (errLines) {
                    errLines.addLast(line.strip());
                    while (errLines.size() > 20) errLines.removeFirst();
                }
            }
        } catch (IOException ignored) {
            // the window closed
        }
    }

    private String errorTail() {
        try {
            Thread.sleep(200); // let the last stderr lines arrive
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        synchronized (errLines) {
            return String.join("\n", errLines);
        }
    }

    /**
     * Why Claude Code stopped before answering, in words a mentor can act on. The usual reasons on a new computer: it
     * isn't installed (on Windows, cmd says "is not recognized"), or nobody has signed in yet. Package-private for tests.
     */
    static String whyClosed(String stderr, Integer exit) {
        String e = stderr == null ? "" : stderr.strip();
        String low = e.toLowerCase();
        if (low.contains("is not recognized") || low.contains("command not found") || low.contains("no such file") || (exit != null && exit == 9009)) {
            return "Garrett can't start: Claude Code isn't installed on this computer, or Windows can't find it. A mentor installs it "
                    + "(see docs/quest.md, \"Set up\"), opens a new terminal, runs claude once and types /login. Then open Garrett again.";
        }
        if (low.contains("login") || low.contains("log in") || low.contains("logged in") || low.contains("auth") || low.contains("api key")) {
            return "Garrett can't reach Claude: this computer isn't signed in. A mentor opens a terminal, runs claude, then types /login. "
                    + "Then open Garrett again.";
        }
        if (low.contains("unknown option") || low.contains("unknown argument") || low.contains("error: option")) {
            return "Garrett can't start: this computer's Claude Code is too old. A mentor runs claude update, then opens Garrett again."
                    + " (" + lastLine(e) + ")";
        }
        return "Garrett's connection closed. Close this window and open Garrett again. If it keeps happening, a mentor runs claude "
                + "in a terminal to see what's wrong" + (e.isEmpty() ? "." : ". Claude Code said: " + lastLine(e));
    }

    private static String lastLine(String text) {
        String[] lines = text.strip().split("\\R");
        return lines[lines.length - 1];
    }

    /** Turns one stream-json line into what the window shows. Package-private for tests. */
    static List<Event> parse(String line) {
        List<Event> out = new ArrayList<>();
        JsonObject ev;
        try {
            ev = JsonParser.parseString(line).getAsJsonObject();
        } catch (RuntimeException e) {
            return out;
        }
        String type = ev.has("type") ? ev.get("type").getAsString() : "";
        if (type.equals("assistant") && ev.has("message")) {
            JsonArray content = ev.getAsJsonObject("message").getAsJsonArray("content");
            if (content == null) return out;
            for (JsonElement ce : content) {
                JsonObject c = ce.getAsJsonObject();
                String ct = c.has("type") ? c.get("type").getAsString() : "";
                if (ct.equals("text") && !c.get("text").getAsString().isBlank()) {
                    out.add(new Event(Event.Kind.TEXT, tidy(c.get("text").getAsString())));
                } else if (ct.equals("tool_use")) {
                    out.add(new Event(Event.Kind.ACTIVITY, describe(c.get("name").getAsString(),
                            c.has("input") && c.get("input").isJsonObject() ? c.getAsJsonObject("input") : new JsonObject())));
                }
            }
        } else if (type.equals("result")) {
            boolean error = ev.has("is_error") && ev.get("is_error").getAsBoolean();
            String result = ev.has("result") && !ev.get("result").isJsonNull() ? ev.get("result").getAsString() : "";
            out.add(error ? new Event(Event.Kind.ERROR, explain(result)) : new Event(Event.Kind.DONE, ""));
        }
        return out;
    }

    /** "Garrett is ..." while a tool runs. */
    static String describe(String tool, JsonObject input) {
        String path = input.has("file_path") ? input.get("file_path").getAsString() : "";
        String command = input.has("command") ? input.get("command").getAsString() : "";
        return switch (tool) {
            case "Read" -> path.isEmpty() ? "reading" : "reading " + Path.of(path).getFileName();
            case "Grep" -> "searching the code";
            case "Glob" -> "looking for files";
            case "Skill" -> "opening his coaching notes";
            case "Bash" -> command.contains("quest") ? "running the quest check" : "looking at git";
            default -> "thinking";
        };
    }

    /** Plain text in a chat bubble: drop Markdown bold markers. */
    static String tidy(String text) {
        return text.replace("**", "").strip();
    }

    /** Claude Code's own errors, in words a student can act on. */
    static String explain(String result) {
        String r = result.toLowerCase();
        if (r.contains("login") || r.contains("logged in") || r.contains("auth")) {
            return "Garrett can't reach Claude: this computer isn't signed in. A mentor opens a terminal, runs claude, then /login.";
        }
        return "Garrett couldn't answer that time. Try again, or tell a mentor." + (result.isBlank() ? "" : " (" + result.strip() + ")");
    }

    @Override
    public void close() {
        closing = true;
        if (process != null) {
            try {
                in.close();
            } catch (IOException ignored) {
                // closing anyway
            }
            process.destroy();
        }
    }

    /**
     * The coaching rules for this conversation: the lab's coach-prompt.md (or the team's own, coach.prompt), with the
     * guide's name filled in.
     */
    static Path writeRules(Path dir, String guide, String promptFile) throws IOException {
        String base = promptFile.isBlank() ? Coach.resource("coach-prompt.md") : Files.readString(Path.of(promptFile));
        String rules = base.replace("{guide}", guide)
                + "\n\n## In the Garrett window\n\nThis is a conversation in a chat window. If a quest-coach skill is available, "
                + "use it for the whole conversation. Run the quest check (./gradlew quest --console=plain -q) on its own "
                + "before your first hint. Plain text only: the window doesn't show Markdown.\n";
        Files.createDirectories(dir);
        Path f = dir.resolve("garrett-rules.txt");
        Files.writeString(f, rules);
        return f;
    }
}
