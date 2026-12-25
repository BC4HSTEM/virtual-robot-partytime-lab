package org.bc4hstem.lab.quest;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Splits a Garrett message into plain text and code, so the window can give each piece of code its own box with a copy
 * button. Code is a fenced block (three backticks, as Claude writes it), or a command the student types: one after
 * "Next: ...:  " (two spaces, as the quest check writes it) or in single backticks, starting with git or gradlew.
 */
final class ChatText {
    private ChatText() {}

    record Part(String text, boolean code) {}

    private static final Pattern FENCE = Pattern.compile("```[^\\n`]*\\n(.*?)\\n?```", Pattern.DOTALL);
    private static final String COMMAND = "(?:git|\\./gradlew|gradlew\\.bat|gradlew)\\s[^`\\n]*?";
    /** A command after two spaces, ending at three spaces (the quest check's "   (SourceTree: ...)"), a sentence end or the line end. */
    private static final Pattern SPACED = Pattern.compile(" {2}(" + COMMAND + ")(?= {3}|\\.\\s|\\.?$)", Pattern.MULTILINE);
    private static final Pattern TICKED = Pattern.compile("`(" + COMMAND + ")`");

    static List<Part> parts(String message) {
        List<Part> out = new ArrayList<>();
        Matcher m = FENCE.matcher(message);
        int at = 0;
        while (m.find()) {
            addText(out, message.substring(at, m.start()));
            String code = m.group(1).stripTrailing();
            if (!code.isBlank()) out.add(new Part(code, true));
            at = m.end();
        }
        addText(out, message.substring(at));
        return out;
    }

    /** Text, then a box for each command it mentions (the text keeps the command too, so the sentence still reads). */
    private static void addText(List<Part> out, String text) {
        String t = text.strip();
        if (t.isEmpty()) return;
        out.add(new Part(t, false));
        Set<String> commands = new LinkedHashSet<>();
        for (Pattern p : new Pattern[] {SPACED, TICKED}) {
            Matcher m = p.matcher(t);
            while (m.find()) commands.add(m.group(1).strip());
        }
        for (String c : commands) out.add(new Part(c, true));
    }
}
