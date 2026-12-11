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
