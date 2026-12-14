package org.bc4hstem.lab.mechanisms.flywheel;

import org.bc4hstem.lab.mechanisms.MotorPhysics;

/**
 * A launcher flywheel: a DC motor, optional gearing, a heavy wheel, and the Control/Expansion Hub's
 * velocity control. Plain Java with no simulator or JavaFX parts, so it can be unit-tested and plotted.
 *
 * <p>Everything is tracked at the motor's output shaft, where the encoder is, so speeds come out in
 * the same encoder ticks per second that {@code DcMotorEx.getVelocity()} returns on the robot.
 *
 * <h2>What it models</h2>
 * <ul>
 *   <li><b>Spin-up.</b> The motor's torque fights the wheel's inertia. A heavier or bigger wheel spins up
 *       slower but loses less speed per shot.</li>
 *   <li><b>Top speed.</b> Set by battery voltage and the motor's own friction, so a target above it is never reached.</li>
 *   <li><b>Velocity control.</b> {@code setVelocity()} runs a feedforward + PI loop like the hub's
 *       ({@link #kF}, {@link #kP}, {@link #kI}). The numbers are the lab's, not the hub firmware's units.</li>
 *   <li><b>Stopping.</b> At power 0, BRAKE shorts the motor (it slows quickly); FLOAT lets it coast.</li>
 *   <li><b>Shots.</b> {@link #shoot} takes the energy a ball carries away, so speed dips and recovers.</li>
 * </ul>
 *
 * <p>Not modeled: battery sag under load, the hub's velocity measurement window, wheel slip details.
 */
public final class FlywheelModel {

    /** Feedforward: power = kF × target / maxTicksPerSecond before any correction. */
    public double kF = 1.0;
    /** Proportional: extra power per (error / maxTicksPerSecond). */
    public double kP = 10.0;
    /** Integral: extra power per (accumulated error·seconds / maxTicksPerSecond). */
    public double kI = 3.0;

    /** Share of the wheel's surface speed the ball leaves with (about half for a single wheel and a hood). */
    public static final double EXIT_SPEED_FRACTION = 0.5;
    /** Energy taken per shot ÷ ball's straight-line kinetic energy: spin (×1.4) and slipping while gripped (×2). */
    public static final double SHOT_ENERGY_FACTOR = 2.8;

    private static final double MAX_STEP_S = 0.0005;

    private final MotorPhysics motor;
    private final double ticksPerRev;
    private final double maxTicksPerSecond;
    private final double gearRatio;
    private final double wheelRadiusM;
    private final double inertia;          // everything that spins, felt at the motor shaft (kg·m²)
    private double batteryVolts;

    // state
    private double omega;                  // motor shaft rad/s, + = forward
    private double positionTicks;
    private double currentA;
    private double appliedPower;
    private double integral;
    private double timeS;

    // commands
    private boolean velocityMode;
    private double targetTicksPerSecond;
    private double power;
    private boolean brake = true;

    /**
     * @param motor             the motor's spec sheet
     * @param ticksPerRev       encoder ticks per output-shaft turn
     * @param maxTicksPerSecond the speed the SDK treats as power 1.0 in velocity mode
     * @param gearRatio         motor turns per wheel turn (1 = direct drive, 0.5 = wheel spins twice as fast)
     * @param wheelDiameterM    flywheel diameter
     * @param wheelMassKg       everything that spins with the wheel (wheels, hub, shaft, extra weight)
     * @param batteryVolts      battery voltage
     */
    public FlywheelModel(MotorPhysics motor, double ticksPerRev, double maxTicksPerSecond, double gearRatio,
                         double wheelDiameterM, double wheelMassKg, double batteryVolts) {
        this.motor = motor;
        this.ticksPerRev = ticksPerRev;
        this.maxTicksPerSecond = maxTicksPerSecond;
        this.gearRatio = gearRatio;
        this.wheelRadiusM = wheelDiameterM / 2;
        double wheelInertia = 0.5 * wheelMassKg * wheelRadiusM * wheelRadiusM;   // a solid disk
        this.inertia = motor.rotorInertia() + wheelInertia / (gearRatio * gearRatio);
        this.batteryVolts = batteryVolts;
    }

    /** A flywheel built from a profile's mechanism entry (type "flywheel"). */
    public static FlywheelModel fromProfile(org.bc4hstem.lab.profile.RobotProfile.Mechanism m, double batteryVolts) {
        com.qualcomm.robotcore.hardware.configuration.MotorType type =
                com.qualcomm.robotcore.hardware.configuration.MotorType.valueOf(m.motorType);
        var f = m.flywheel == null ? new org.bc4hstem.lab.profile.RobotProfile.Flywheel() : m.flywheel;
        return new FlywheelModel(MotorPhysics.of(type), type.TICKS_PER_ROTATION, type.MAX_TICKS_PER_SECOND,
                f.gearRatio, f.wheelDiameterMm / 1000, f.wheelMassG / 1000, batteryVolts);
    }

    // ---- commands (what DcMotorEx calls)-----------------------------------------------------------

    /** Open-loop power, -1..1 (RUN_WITHOUT_ENCODER). */
    public void setPower(double power) {
        velocityMode = false;
        this.power = clamp(power);
    }

    /** Closed-loop speed in encoder ticks per second (DcMotorEx.setVelocity). 0 stops like power 0. */
    public void setVelocity(double ticksPerSecond) {
        if (!velocityMode || Math.signum(ticksPerSecond) != Math.signum(targetTicksPerSecond)) integral = 0;
        velocityMode = true;
        targetTicksPerSecond = ticksPerSecond;
    }

    public void setBrake(boolean brake) { this.brake = brake; }

    public void setBatteryVolts(double volts) { this.batteryVolts = volts; }

    public double batteryVolts() { return batteryVolts; }

    /** Stop and zero the encoder (the simulator's reset between OpModes). */
    public void reset() {
        omega = 0; positionTicks = 0; currentA = 0; appliedPower = 0; integral = 0;
        velocityMode = false; targetTicksPerSecond = 0; power = 0;
    }

    public void resetEncoder() { positionTicks = 0; }

    // ---- physics -----------------------------------------------------------------------------------

    /** Advance the simulation by {@code seconds}. */
    public void step(double seconds) {
        int n = Math.max(1, (int) Math.ceil(seconds / MAX_STEP_S));
        double dt = seconds / n;
        for (int i = 0; i < n; i++) substep(dt);
    }

    private void substep(double dt) {
        double velocity = ticksPerSecond();
        boolean coasting;
        if (velocityMode && targetTicksPerSecond != 0) {
            double error = targetTicksPerSecond - velocity;
            double out = (kF * targetTicksPerSecond + kP * error + kI * integral) / maxTicksPerSecond;
            // anti-windup: stop accumulating while the output is pinned in the error's direction
            if (Math.abs(out) < 1 || Math.signum(out) != Math.signum(error)) integral += error * dt;
            appliedPower = clamp(out);
            coasting = false;
        } else {
            appliedPower = velocityMode ? 0 : power;
            coasting = appliedPower == 0 && !brake;
        }

        double torque;
        if (coasting) {
            currentA = 0;                               // FLOAT: windings open, nothing pushes back but friction
            torque = 0;
        } else {
            double volts = appliedPower * batteryVolts;  // BRAKE at power 0 = 0 V = shorted windings
            currentA = (volts - motor.voltsPerRadPerSec() * omega) / motor.resistance();
            torque = motor.torquePerAmp() * currentA;
        }
        double friction = motor.frictionTorque();
        double net = torque - Math.signum(omega) * friction;
        double next = omega + net / inertia * dt;
        if (omega != 0 && Math.signum(next) != Math.signum(omega) && Math.abs(torque) <= friction) next = 0;  // friction stops it, never reverses it
        if (omega == 0 && Math.abs(torque) <= friction) next = 0;
        positionTicks += (omega + next) / 2 * dt / (2 * Math.PI) * ticksPerRev;
        omega = next;
        timeS += dt;
    }

    /**
     * A ball goes through the wheel: it leaves at {@link #EXIT_SPEED_FRACTION} of the wheel's surface
     * speed, and the wheel pays for its energy (plus spin and slip, {@link #SHOT_ENERGY_FACTOR}).
     * The wheel slows during contact, so the ball's speed is worked out from the slowed wheel.
     */
    public Shot shoot(double ballMassKg) {
        double before = ticksPerSecond();
        double r = EXIT_SPEED_FRACTION * wheelRadiusM / gearRatio;   // ball speed per motor rad/s
        double factor = Math.sqrt(1 + SHOT_ENERGY_FACTOR * ballMassKg * r * r / inertia);
        omega /= factor;
        return new Shot(before, ticksPerSecond(), Math.abs(omega) * r, timeS);
    }

    /** How fast a ball would leave if it went through right now (m/s). Changes nothing: for aiming. */
    public double exitSpeedIfShot(double ballMassKg) {
        return exitSpeedAt(ticksPerSecond(), ballMassKg);
    }

    /**
     * How fast a ball would leave with the wheel at {@code ticksPerSecond} (what {@code setVelocity} asks for
     * and {@code getVelocity} reads), in m/s. For distance tables: the same answer a real shot at that speed gives.
     */
    public double exitSpeedAt(double ticksPerSecond, double ballMassKg) {
        double omegaAt = ticksPerSecond / ticksPerRev * 2 * Math.PI;
        double r = EXIT_SPEED_FRACTION * wheelRadiusM / gearRatio;
        double factor = Math.sqrt(1 + SHOT_ENERGY_FACTOR * ballMassKg * r * r / inertia);
        return Math.abs(omegaAt) / factor * r;
    }

    /** One shot: wheel speed before and after (ticks/s), and how fast the ball left (m/s). */
    public record Shot(double ticksPerSecondBefore, double ticksPerSecondAfter, double exitSpeedMps, double atSeconds) {
        public double dropFraction() {
            return ticksPerSecondBefore == 0 ? 0 : 1 - ticksPerSecondAfter / ticksPerSecondBefore;
        }
    }

    // ---- readings ----------------------------------------------------------------------------------

    /** Encoder speed, ticks per second (what getVelocity() returns). */
    public double ticksPerSecond() { return omega / (2 * Math.PI) * ticksPerRev; }

    public double positionTicks() { return positionTicks; }

    /** Motor current, amps (what getCurrent() returns). Negative while braking. */
    public double currentAmps() { return currentA; }

    /** Power the hub is actually sending, -1..1 (velocity control picks it for you). */
    public double appliedPower() { return appliedPower; }

    public double targetTicksPerSecond() { return velocityMode ? targetTicksPerSecond : 0; }

    public boolean velocityMode() { return velocityMode; }

    public double seconds() { return timeS; }

    /** Wheel rim speed, metres per second. */
    public double surfaceSpeedMps() { return Math.abs(omega) / gearRatio * wheelRadiusM; }

    /** Everything that spins, as felt at the motor shaft (kg·m²). */
    public double inertia() { return inertia; }

    /**
     * Fastest this flywheel can spin at full power on this battery, ticks per second: where the motor's
     * torque has dropped to just its own friction.
     */
    public double topTicksPerSecond() {
        double volts = batteryVolts - motor.resistance() * motor.frictionTorque() / motor.torquePerAmp();
        return Math.max(0, volts / motor.voltsPerRadPerSec()) / (2 * Math.PI) * ticksPerRev;
    }

    /** Spin-up time constant at full power (s): about 63% of top speed after this long. */
    public double timeConstant() {
        return inertia * motor.resistance() / (motor.torquePerAmp() * motor.voltsPerRadPerSec());
    }

    public double maxTicksPerSecond() { return maxTicksPerSecond; }

    private static double clamp(double p) { return Math.max(-1, Math.min(1, p)); }
}
