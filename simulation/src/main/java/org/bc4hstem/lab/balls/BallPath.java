package org.bc4hstem.lab.balls;

/**
 * The balls inside the robot: how many it holds, and when the feeder hands the next one to the launcher.
 * Plain Java (no simulator parts) so it can be unit-tested.
 *
 * <p>The feeder (e.g. a windmill on a CR servo) moves one ball to the launcher for every
 * {@code degreesPerBall} it turns forward. A gate (e.g. the pusher servo) must be open for the ball to
 * get through; while it's closed, the feeder's turning is wasted, as on a robot whose gate is shut.
 */
public final class BallPath {

    private final int capacity;
    private final double degreesPerBall;
    private int count;
    private double progressDegrees;

    public BallPath(int capacity, double degreesPerBall) {
        this.capacity = capacity;
        this.degreesPerBall = degreesPerBall;
    }

    public int count() { return count; }

    public int capacity() { return capacity; }

    public boolean full() { return count >= capacity; }

    /** How far the next ball has moved toward the launcher: 0 = just started, nearly 1 = about to go. */
    public double progress() { return count == 0 ? 0 : progressDegrees / degreesPerBall; }

    /** Slots on the feeder (a windmill with 90° per ball has 4): 360 ÷ degreesPerBall, at least 1. */
    public int slots() { return Math.max(1, (int) Math.round(360 / degreesPerBall)); }

    /**
     * Where to draw the balls on a feeder: screen angles in radians, measured clockwise (the screen's
     * y axis points down). Ball 0 is the next one to go. It sits {@code 1 - progress} slots before the
     * launcher and reaches the launcher as progress reaches 1. Shows at most one ball per slot.
     */
    public static double[] ballAngles(int count, double progress, int slots, double launcherAngle) {
        int shown = Math.max(0, Math.min(count, slots));
        double slot = 2 * Math.PI / slots;
        double[] out = new double[shown];
        for (int i = 0; i < shown; i++) out[i] = launcherAngle - (i + 1 - progress) * slot;
        return out;
    }

    /** Empty the robot, then load {@code preload} balls (at INIT). */
    public void reset(int preload) {
        count = Math.max(0, Math.min(capacity, preload));
        progressDegrees = 0;
    }

    /** The intake grabbed a ball. False if there's no room (the ball stays on the field). */
    public boolean take() {
        if (full()) return false;
        count++;
        return true;
    }

    /** The intake spat a ball back out. False if there are none. */
    public boolean give() {
        if (count == 0) return false;
        count--;
        return true;
    }

    /**
     * The feeder turned {@code degrees} (positive = toward the launcher).
     *
     * @return how many balls reached the launcher
     */
    public int feed(double degrees, boolean gateOpen) {
        if (count == 0 || degrees <= 0) {
            if (count == 0) progressDegrees = 0;
            return 0;
        }
        if (!gateOpen) {
            progressDegrees = Math.min(progressDegrees + degrees, degreesPerBall * 0.999);   // the next ball waits at the gate
            return 0;
        }
        progressDegrees += degrees;
        int delivered = 0;
        while (progressDegrees >= degreesPerBall && count > 0) {
            progressDegrees -= degreesPerBall;
            count--;
            delivered++;
        }
        return delivered;
    }
}
