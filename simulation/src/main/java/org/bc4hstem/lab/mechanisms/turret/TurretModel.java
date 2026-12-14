package org.bc4hstem.lab.mechanisms.turret;

import org.bc4hstem.lab.profile.RobotProfile;

/**
 * The geometry of a turret: how encoder ticks turn into a turret angle, where the hard stops are, and
 * where the turret sits on the robot. Plain math, no simulator, so it is easy to test.
 *
 * <p>Angles are seen from above: 0 = straight ahead, counter-clockwise (to the robot's left) positive,
 * the same way Pedro measures headings and the same way robot code gets an angle from {@code Math.atan2}.
 * Positive motor power with direction FORWARD turns the turret counter-clockwise, so
 * {@code getCurrentPosition()} counts up as the turret turns left.
 *
 * <p>"Ticks" here are encoder ticks counted from where the turret was at {@link #startAngleDeg()}, read
 * with direction FORWARD.
 */
public final class TurretModel {
    private final double ticksPerMotorRev;
    private final double gearRatio;
    private final double minDeg, maxDeg, startDeg;
    private final double offsetXIn, offsetYIn;

    public TurretModel(double ticksPerMotorRev, RobotProfile.Turret settings) {
        RobotProfile.Turret t = settings == null ? new RobotProfile.Turret() : settings;
        this.ticksPerMotorRev = ticksPerMotorRev;
        this.gearRatio = t.gearRatio;
        this.minDeg = t.minAngleDeg;
        this.maxDeg = t.maxAngleDeg;
        this.startDeg = t.startAngleDeg;
        this.offsetXIn = t.offsetXIn;
        this.offsetYIn = t.offsetYIn;
    }

    /** Encoder ticks for one degree of turret turn: ticks per motor turn × gear ratio ÷ 360. */
    public double ticksPerDegree() {
        return ticksPerMotorRev * gearRatio / 360.0;
    }

    /** Turret angle, degrees, after the motor has turned this many ticks from the start angle. */
    public double angleDeg(double ticksFromStart) {
        return startDeg + ticksFromStart / ticksPerDegree();
    }

    /** Ticks from the start angle to this turret angle. */
    public double ticksAt(double angleDeg) {
        return (angleDeg - startDeg) * ticksPerDegree();
    }

    /**
     * The hard stops as limits on the motor shaft, {lower, upper}, in the simulator motor's own
     * (direction-free) position units. A motor model wired "reversed" counts the other way.
     */
    public double[] shaftLimits(boolean motorReversed) {
        double lo = ticksAt(minDeg), hi = ticksAt(maxDeg);
        return motorReversed ? new double[]{-hi, -lo} : new double[]{lo, hi};
    }

    /** True when the turret is sitting on a hard stop (within a tenth of a degree). */
    public boolean atStop(double angleDeg) {
        return angleDeg <= minDeg + 0.1 || angleDeg >= maxDeg - 0.1;
    }

    /**
     * Where the turret's pivot is on the field. Same frame as Pedro: x, y in inches, heading in radians,
     * counter-clockwise; the offset is {@code +X forward, +Y left} of the robot's center.
     */
    public double[] pivot(double robotX, double robotY, double headingRad) {
        double c = Math.cos(headingRad), s = Math.sin(headingRad);
        return new double[]{robotX + offsetXIn * c - offsetYIn * s, robotY + offsetXIn * s + offsetYIn * c};
    }

    /** Which way the turret points on the field, radians (counter-clockwise from the field's +x). */
    public static double fieldAngleRad(double headingRad, double turretDeg) {
        return headingRad + Math.toRadians(turretDeg);
    }

    /** The turret's direction in the robot's own frame: {forward, left}, a unit vector. */
    public static double[] robotDirection(double turretDeg) {
        double a = Math.toRadians(turretDeg);
        return new double[]{Math.cos(a), Math.sin(a)};
    }

    public double gearRatio() { return gearRatio; }

    public double minAngleDeg() { return minDeg; }

    public double maxAngleDeg() { return maxDeg; }

    public double startAngleDeg() { return startDeg; }

    /** Pivot, inches forward of the robot's center. */
    public double offsetXIn() { return offsetXIn; }

    /** Pivot, inches left of the robot's center. */
    public double offsetYIn() { return offsetYIn; }
}
