package org.bc4hstem.lab.game;

/**
 * A simple match timer (Competition Manual §10.4). Each simulator run is one period: START on an
 * {@code @Autonomous} OpMode runs a 0:30 AUTO, START on a {@code @TeleOp} runs a 2:00 TELEOP. The 8 s
 * transition between them is the time you take to pick the TeleOp and press INIT.
 */
public final class MatchClock {

    public static final double AUTO_S = 30;
    public static final double TELEOP_S = 120;
    /** FLOWER scoring opens with one minute left (§10.5.2, G410). */
    public static final double FLOWERS_OPEN_LEFT_S = 60;

    public enum Period { NONE, AUTO, TELEOP }

    public enum Event { NONE, FLOWERS_OPEN, OVER }

    private Period period = Period.NONE;
    private double elapsed;
    private boolean over;

    /** START was pressed. */
    public void start(boolean autonomous) {
        period = autonomous ? Period.AUTO : Period.TELEOP;
        elapsed = 0;
        over = false;
    }

    /** Back to before START (next INIT). */
    public void reset() {
        period = Period.NONE;
        elapsed = 0;
        over = false;
    }

    /** Time passes. Returns what just happened, if anything. */
    public Event step(double seconds) {
        if (period == Period.NONE || over) return Event.NONE;
        double before = remaining();
        elapsed += seconds;
        if (remaining() <= 0) {
            over = true;
            return Event.OVER;
        }
        if (period == Period.TELEOP && before > FLOWERS_OPEN_LEFT_S && remaining() <= FLOWERS_OPEN_LEFT_S) return Event.FLOWERS_OPEN;
        return Event.NONE;
    }

    /** The period ends now (STOP pressed early). */
    public void end() { if (period != Period.NONE) over = true; }

    public Period period() { return period; }

    /** Points count only while the period is running. */
    public boolean running() { return period != Period.NONE && !over; }

    public boolean over() { return over; }

    public double length() { return period == Period.AUTO ? AUTO_S : period == Period.TELEOP ? TELEOP_S : 0; }

    public double remaining() { return Math.max(0, length() - elapsed); }

    /** Like the field display: {@code AUTO 0:21}, {@code TELEOP 1:05}, {@code TELEOP over}, or {@code not started}. */
    public String display() {
        if (period == Period.NONE) return "not started";
        if (over) return period + " over";
        int s = (int) Math.ceil(remaining() - 1e-6);   // 21.0000001 left shows 0:21, like the field clock
        return String.format("%s %d:%02d", period, s / 60, s % 60);
    }
}
