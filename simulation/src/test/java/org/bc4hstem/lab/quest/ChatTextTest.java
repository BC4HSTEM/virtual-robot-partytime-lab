package org.bc4hstem.lab.quest;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.bc4hstem.lab.quest.ChatText.Part;
import org.junit.jupiter.api.Test;

class ChatTextTest {

    @Test
    void aFencedBlockBecomesItsOwnCodePart() {
        String msg = "Try this in the terminal:\n```bash\ngit fetch origin\ngit status\n```\nThen tell me what it says.";
        assertEquals(List.of(
                new Part("Try this in the terminal:", false),
                new Part("git fetch origin\ngit status", true),
                new Part("Then tell me what it says.", false)), ChatText.parts(msg));
    }

    @Test
    void theQuestChecksNextCommandGetsABox() {
        String msg = "Next: merge bots/green/quest/x into your branch:  git merge origin/bots/green/quest/x   (SourceTree: Merge).";
        assertEquals(List.of(new Part(msg, false), new Part("git merge origin/bots/green/quest/x", true)), ChatText.parts(msg));

        String run = "Next: test it in the simulator:  ./gradlew :Simulation:run. When it passes, open a pull request.";
        assertEquals(new Part("./gradlew :Simulation:run", true), ChatText.parts(run).get(1));

        String push = "Next: push your commits so your team can see them:  git push -u origin bots/green/task/a-b";
        assertEquals(new Part("git push -u origin bots/green/task/a-b", true), ChatText.parts(push).get(1));
    }

    @Test
    void aCommandInBackticksGetsABoxButOtherCodeWordsDoNot() {
        List<Part> parts = ChatText.parts("Run `git status` and look at `Intake.java`.");
        assertEquals(List.of(new Part("Run `git status` and look at `Intake.java`.", false), new Part("git status", true)), parts);
    }

    @Test
    void plainTextStaysOnePart() {
        assertEquals(List.of(new Part("What should the intake do when the button is let go?", false)),
                ChatText.parts("What should the intake do when the button is let go?"));
    }
}
