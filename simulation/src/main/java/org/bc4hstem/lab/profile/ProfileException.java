package org.bc4hstem.lab.profile;

import java.util.List;

/** A robot profile could not be loaded. The message lists every problem in plain language. */
public final class ProfileException extends RuntimeException {
    private final List<String> problems;

    public ProfileException(String source, List<String> problems) {
        super("Robot profile " + source + " has " + problems.size() + " problem(s):\n  • " + String.join("\n  • ", problems));
        this.problems = List.copyOf(problems);
    }

    public List<String> problems() {
        return problems;
    }
}
