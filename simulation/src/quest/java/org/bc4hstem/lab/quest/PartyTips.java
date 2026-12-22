package org.bc4hstem.lab.quest;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The same tips as the season repo's .githooks/commit-msg, for commits already made on a branch. Tips only:
 * a commit is never wrong, it just won't show in the ShopTalk notebook without a process letter.
 */
public final class PartyTips {
    private PartyTips() {}

    /** One commit's summary line and the tip for it. */
    public record Tip(String summary, String tip) {}

    /** Tips for each commit message; letters are the team's process letters, e.g. PARTY. */
    public static List<Tip> forCommits(List<String> messages, String letters) {
        Pattern good = Pattern.compile("^[" + letters.replaceAll("[^A-Za-z]", "") + "]\\([A-Za-z0-9/_-]+\\): .+");
        Pattern template = Pattern.compile("(?i)^.\\(subsystem\\)|: *summary *$");
        List<Tip> tips = new ArrayList<>();
        for (String message : messages) {
            String first = message.lines().filter(l -> !l.isBlank() && !l.startsWith("#")).findFirst().orElse("").strip();
            if (first.startsWith("Merge ") || first.startsWith("Revert ") || first.startsWith("fixup! ") || first.startsWith("squash! ")) continue;
            if (!good.matcher(first).find()) {
                tips.add(new Tip(first, "start with a letter, the part of the robot and a summary, like  R(intake): widen the roller gap"));
            } else if (template.matcher(first).find()) {
                tips.add(new Tip(first, "swap the template's words for real ones"));
            }
        }
        return tips;
    }
}
