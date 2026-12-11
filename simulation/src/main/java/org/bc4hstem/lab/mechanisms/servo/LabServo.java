package org.bc4hstem.lab.mechanisms.servo;

import com.qualcomm.robotcore.hardware.ServoImpl;

/**
 * A servo that takes time to move, like a real one. Upstream's servo jumps to its new position instantly.
 *
 * <p>As on the robot, {@code getPosition()} returns the position you last <em>asked for</em>, not where
 * the servo actually is. {@link #actualPosition()} is where it really is; mechanisms (like a gate)
 * use that. That gap is why real code often waits after moving a servo.
 */
public class LabServo extends ServoImpl {

    private final double rangeDegrees;
    private final double secondsPer60Degrees;
    private double actual = Double.NaN;   // unknown until the first command, like a real servo at power-up

    /**
     * @param rangeDegrees         degrees between position 0 and 1 (e.g. 270 for a REV Smart Servo)
     * @param secondsPer60Degrees  speed from the spec sheet, e.g. 0.14 s/60°
     */
    public LabServo(double rangeDegrees, double secondsPer60Degrees) {
        this.rangeDegrees = rangeDegrees;
        this.secondsPer60Degrees = secondsPer60Degrees;
    }

    /** Position units (0..1) the servo can travel per second. */
    public double positionPerSecond() {
        return 60.0 / secondsPer60Degrees / rangeDegrees;
    }

    /** Seconds for a full 0 → 1 sweep. */
    public double fullSweepSeconds() {
        return 1 / positionPerSecond();
    }

    /** Where the servo really is (0..1), in the code's direction. NaN before it was ever commanded. */
    public synchronized double actualPosition() {
        return actual;
    }

    /** Advance time. Called by the simulator every physics step. */
    public synchronized void update(double millis) {
        double target = getPosition();
        if (Double.isNaN(actual)) { actual = target; return; }
        double step = positionPerSecond() * millis / 1000.0;
        actual = Math.abs(target - actual) <= step ? target : actual + Math.signum(target - actual) * step;
    }

    /** Stop and forget the position (between OpModes). */
    public synchronized void reset() {
        actual = Double.NaN;
    }
}
