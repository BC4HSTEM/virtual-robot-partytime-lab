package org.bc4hstem.lab.quest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The git half of the check, on a throwaway repository with its own "origin". No ShopTalk. */
class QuestCheckGitTest {
    @TempDir
    Path tmp;

    private void git(Path dir, String... args) {
        List<String> out = new QuestCheck.Git(dir).run(30, args);
        assertNotNull(out, "git " + String.join(" ", args));
    }

    @Test
    void readsBranchBehindAheadChangesAndTips() throws Exception {
        Path origin = tmp.resolve("origin.git");
        Path work = tmp.resolve("work");
        Files.createDirectories(work);
        git(tmp, "init", "-q", "--bare", origin.toString());
        git(work, "init", "-q", "-b", "bots/green/main");
        git(work, "config", "user.email", "test@example.com");
        git(work, "config", "user.name", "Test");
        git(work, "remote", "add", "origin", origin.toString());
        Files.writeString(work.resolve("Turret.java"), "class Turret {}\n");
        git(work, "add", ".");
        git(work, "commit", "-q", "-m", "R(turret): start");
        git(work, "push", "-q", "origin", "bots/green/main");

        git(work, "switch", "-q", "--no-track", "-c", "bots/green/task/turret-aim", "origin/bots/green/main");
        Files.writeString(work.resolve("Turret.java"), "class Turret { int aim; }\n");
        git(work, "commit", "-q", "-am", "fixed stuff");
        Files.writeString(work.resolve("Notes.txt"), "hi\n");

        // Someone else lands work on main.
        git(work, "switch", "-q", "bots/green/main");
        Files.writeString(work.resolve("Drive.java"), "class Drive {}\n");
        git(work, "add", "Drive.java");
        git(work, "commit", "-q", "-m", "R(drive): add");
        git(work, "push", "-q", "origin", "bots/green/main");
        git(work, "switch", "-q", "bots/green/task/turret-aim");

        Facts f = new Facts();
        QuestCheck.gather(work, "", "PARTY", f);
        assertEquals(Facts.Server.NOT_SET_UP, f.server);
        assertEquals("bots/green/task/turret-aim", f.branch);
        assertNull(f.upstream);
        assertEquals("bots/green/main", f.base);
        assertEquals(1, f.behind);
        assertEquals(1, f.ahead);
        assertEquals(List.of("Notes.txt"), f.uncommitted);
        assertEquals(List.of("Turret.java", "Notes.txt"), f.changed);
        assertEquals(List.of("fixed stuff"), f.tips.stream().map(PartyTips.Tip::summary).toList());
        assertTrue(Guide.next(f).startsWith("commit your 1 changed file"), Guide.next(f));
    }
}
