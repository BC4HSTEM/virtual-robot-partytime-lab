package org.bc4hstem.lab.game;

/** The two alliances. A HIVE, a GARDEN and a LOADING ZONE each belong to one (Competition Manual §9). */
public enum Alliance {
    RED("red", "#f05b5b"),
    BLUE("blue", "#4c8dff");

    private final String label;
    private final String color;

    Alliance(String label, String color) {
        this.label = label;
        this.color = color;
    }

    public String label() { return label; }

    /** Drawing color, like {@code #f05b5b}. */
    public String color() { return color; }
}
