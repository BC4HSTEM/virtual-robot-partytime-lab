package org.bc4hstem.lab.quest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Talks to the team's ShopTalk. A computer joins once with the team code (a mentor types it in
 * {@code ./gradlew questLink}), exactly like a phone does; the session is kept in ~/.shoptalk, readable
 * only by this user. Quest lookups are read-only and need no personal PIN.
 */
public final class ShopTalk {
    private static final String COOKIE = "st_session";
    private final String url;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();

    public ShopTalk(String url) {
        this.url = url.replaceAll("/+$", "");
    }

    /** Where this computer's session for this ShopTalk is kept. */
    Path sessionFile() {
        String host = URI.create(url).getHost();
        return Path.of(System.getProperty("user.home"), ".shoptalk", "quest-session-" + (host == null ? "local" : host));
    }

    String session() {
        try {
            return Files.readString(sessionFile()).strip();
        } catch (IOException e) {
            return null;
        }
    }

    /** Joins with the team code and keeps the session. Returns an error to show, or null when it worked. */
    public String link(String code) throws IOException, InterruptedException {
        JsonObject body = new JsonObject();
        body.addProperty("code", code.strip());
        HttpResponse<String> res = http.send(request("/api/join").POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .header("content-type", "application/json").build(), HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) return error(res.body(), "ShopTalk said no (" + res.statusCode() + ").");
        String token = res.headers().allValues("set-cookie").stream()
                .filter(c -> c.startsWith(COOKIE + "=")).map(c -> c.substring(COOKIE.length() + 1).split(";", 2)[0])
                .findFirst().orElse(null);
        if (token == null || token.isBlank()) return "ShopTalk let us in but sent no session.";
        Path f = sessionFile();
        Files.createDirectories(f.getParent());
        Files.writeString(f, token);
        try {
            Files.setPosixFilePermissions(f, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException ignored) {
            // Windows: the file sits in the user's own profile folder, which other users can't read.
        }
        return null;
    }

    /** Fills in what ShopTalk knows about this branch. Network trouble leaves server = OFFLINE. */
    public void lookUp(String branch, Facts f) {
        String token = session();
        if (token == null) {
            f.server = Facts.Server.NOT_LINKED;
            return;
        }
        try {
            HttpResponse<String> res = http.send(request("/api/quests/for-branch?branch=" + URLEncoder.encode(branch, StandardCharsets.UTF_8))
                    .header("cookie", COOKIE + "=" + token).GET().build(), HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() == 401) {
                f.server = Facts.Server.NOT_LINKED;
                return;
            }
            if (res.statusCode() != 200) {
                f.server = Facts.Server.OFFLINE;
                return;
            }
            f.server = Facts.Server.OK;
            read(JsonParser.parseString(res.body()).getAsJsonObject(), f);
        } catch (IOException | RuntimeException e) {
            f.server = Facts.Server.OFFLINE;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            f.server = Facts.Server.OFFLINE;
        }
    }

    /** Copies ShopTalk's answer (GET /api/quests/for-branch) into the facts. Package-private for tests. */
    static void read(JsonObject j, Facts f) {
        f.match = str(j, "match");
        if ("base".equals(f.match)) {
            f.base = str(j, "base");
            for (JsonElement qe : arr(j, "quests")) {
                JsonObject q = qe.getAsJsonObject();
                List<Facts.OpenTask> tasks = new ArrayList<>();
                for (JsonElement te : arr(q, "tasks")) {
                    JsonObject t = te.getAsJsonObject();
                    tasks.add(new Facts.OpenTask(str(t, "title"), str(t, "branch"), str(t, "coderName"), str(t, "status")));
                }
                f.openQuests.add(new Facts.OpenQuest(str(q, "title"), str(q, "branch"), tasks));
            }
            return;
        }
        if (f.match == null) return;
        JsonObject quest = j.getAsJsonObject("quest");
        f.questTitle = str(quest, "title");
        f.questKind = str(quest, "kind");
        f.questStatus = str(quest, "status");
        f.problem = str(quest, "problem");
        f.doneWhen = str(quest, "doneWhen");
        JsonObject branches = j.getAsJsonObject("branches");
        f.base = str(branches, "base");
        f.questBranch = str(branches, "quest");
        f.questTaskCount = arr(j, "tasks").size();
        Integer myTask = null;
        if (j.has("task") && j.get("task").isJsonObject()) {
            JsonObject t = j.getAsJsonObject("task");
            myTask = t.get("id").getAsInt();
            f.taskTitle = str(t, "title");
            f.taskStatus = str(t, "status");
            f.coder = str(t, "coderName");
            for (JsonElement fe : arr(t, "files")) f.taskFiles.add(fe.getAsString());
        }
        for (JsonElement oe : arr(j, "overlaps")) {
            JsonObject o = oe.getAsJsonObject();
            String file = str(o, "file");
            if (myTask != null && !f.taskFiles.contains(file)) continue;
            List<String> others = new ArrayList<>();
            for (JsonElement te : arr(o, "tasks")) {
                JsonObject t = te.getAsJsonObject();
                if (myTask == null || t.get("taskId").getAsInt() != myTask) others.add(str(t, "title"));
            }
            if (!others.isEmpty() && myTask != null) f.overlaps.add(new Facts.Overlap(file, others));
        }
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(url + path)).timeout(Duration.ofSeconds(15))
                .header("user-agent", "ShopTalk Quest check (Partytime lab)");
    }

    private static String error(String body, String fallback) {
        try {
            JsonObject j = JsonParser.parseString(body).getAsJsonObject();
            return j.has("error") ? j.get("error").getAsString() : fallback;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static String str(JsonObject j, String key) {
        return j != null && j.has(key) && !j.get(key).isJsonNull() ? j.get(key).getAsString() : null;
    }

    private static List<JsonElement> arr(JsonObject j, String key) {
        List<JsonElement> out = new ArrayList<>();
        if (j != null && j.has(key) && j.get(key).isJsonArray()) j.getAsJsonArray(key).forEach(out::add);
        return out;
    }
}
