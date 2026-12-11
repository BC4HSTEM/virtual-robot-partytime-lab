package org.bc4hstem.lab.mechanisms.flywheel;

import com.qualcomm.robotcore.hardware.DcMotorControllerImpl;
import com.qualcomm.robotcore.hardware.DcMotorExImpl;
import com.qualcomm.robotcore.hardware.configuration.MotorType;
import org.bc4hstem.lab.mechanisms.LabTelemetry;
import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;
import org.firstinspires.ftc.robotcore.external.navigation.CurrentUnit;

/**
 * The {@code DcMotorEx} TeamCode gets for a flywheel: same methods as on the robot, but speed, encoder
 * and current come from a {@link FlywheelModel} instead of upstream's instant-speed motor.
 *
 * <p>Like the REV hub: {@code setVelocity()} always uses velocity control, {@code setPower()} is velocity
 * control in RUN_USING_ENCODER and plain power otherwise.
 *
 * <p>Prints what a student would want to know: how long spin-up took, and when a target is out of reach.
 */
public class FlywheelMotor extends DcMotorExImpl {

    private final String name;
    private final FlywheelModel model;
    private final double ballMassKg;

    private double reachedTarget = Double.NaN;   // target we already reported on
    private double targetSetAt;
    private double unreachableReported = Double.NaN;
    private boolean afterShot;

    public FlywheelMotor(String name, MotorType type, DcMotorControllerImpl controller, int port,
                         FlywheelModel model, double ballMassKg) {
        super(type, controller, port);
        this.name = name;
        this.model = model;
        this.ballMassKg = ballMassKg;
        LabTelemetry.put("sim " + name + " ticks/s", () -> Math.round(getVelocity()));
        LabTelemetry.put("sim " + name + " target", () -> Math.round(logical(model.targetTicksPerSecond())));
        LabTelemetry.put("sim " + name + " power", () -> Math.round(logical(model.appliedPower()) * 100) / 100.0);
        LabTelemetry.put("sim " + name + " amps", () -> Math.round(Math.abs(model.currentAmps()) * 10) / 10.0);
    }

    public FlywheelModel model() { return model; }

    /** Logical (direction-adjusted) value ⇄ shaft value. */
    private double logical(double shaft) {
        return getDirection() == Direction.REVERSE ? -shaft : shaft;
    }

    @Override
    public synchronized void setMode(RunMode mode) {
        super.setMode(mode);
        if (mode == RunMode.STOP_AND_RESET_ENCODER) { model.resetEncoder(); model.setPower(0); }
        else if (mode == RunMode.RUN_TO_POSITION) System.out.println("Partytime lab: " + name + " is a flywheel; RUN_TO_POSITION runs it as plain power");
        else model.setPower(0);
    }

    @Override
    public synchronized void setPower(double power) {
        super.setPower(power);
        if (getMode() == RunMode.STOP_AND_RESET_ENCODER) return;
        double p = getPower();
        if (getMode() == RunMode.RUN_USING_ENCODER) setShaftVelocity(logical(p * MOTOR_TYPE.MAX_TICKS_PER_SECOND));
        else model.setPower(logical(p));
    }

    @Override
    public synchronized void setVelocity(double ticksPerSecond) {
        setShaftVelocity(logical(ticksPerSecond));
    }

    @Override
    public synchronized void setVelocity(double angularRate, AngleUnit unit) {
        double perRev = unit == AngleUnit.DEGREES ? 360.0 : 2 * Math.PI;
        setVelocity(angularRate * MOTOR_TYPE.TICKS_PER_ROTATION / perRev);
    }

    private void setShaftVelocity(double ticksPerSecond) {
        if (ticksPerSecond != model.targetTicksPerSecond() || !model.velocityMode()) {
            targetSetAt = model.seconds();
            reachedTarget = Double.NaN;
            afterShot = false;
        }
        model.setVelocity(ticksPerSecond);
    }

    @Override
    public synchronized void setZeroPowerBehavior(ZeroPowerBehavior behavior) {
        super.setZeroPowerBehavior(behavior);
        model.setBrake(behavior != ZeroPowerBehavior.FLOAT);
    }

    @Override
    public synchronized double getVelocity() { return logical(model.ticksPerSecond()); }

    @Override
    public synchronized double getVelocity(AngleUnit unit) {
        double perRev = unit == AngleUnit.DEGREES ? 360.0 : 2 * Math.PI;
        return getVelocity() * perRev / MOTOR_TYPE.TICKS_PER_ROTATION;
    }

    @Override
    public synchronized int getCurrentPosition() { return (int) Math.floor(logical(model.positionTicks())); }

    @Override
    public synchronized double getActualPosition() { return model.positionTicks(); }

    @Override
    public synchronized double getCurrent(CurrentUnit unit) {
        double amps = Math.abs(model.currentAmps());
        return unit == CurrentUnit.MILLIAMPS ? amps * 1000 : amps;
    }

    @Override
    public synchronized boolean isBusy() { return false; }

    @Override
    public synchronized double update(double milliseconds) {
        double before = model.positionTicks();
        model.step(milliseconds / 1000.0);
        report();
        return model.positionTicks() - before;
    }

    /** A ball goes through this flywheel (called by the feeder/pusher models). */
    public synchronized FlywheelModel.Shot shoot() {
        FlywheelModel.Shot s = model.shoot(ballMassKg);
        System.out.printf("Partytime lab: %s shot: %.0f → %.0f ticks/s (-%.0f%%), ball leaves at about %.1f m/s%n",
                name, s.ticksPerSecondBefore(), s.ticksPerSecondAfter(), s.dropFraction() * 100, s.exitSpeedMps());
        reachedTarget = Double.NaN;
        targetSetAt = model.seconds();
        afterShot = true;
        return s;
    }

    @Override
    public synchronized void stopAndReset() {
        super.stopAndReset();
        model.reset();
        reachedTarget = Double.NaN;
        unreachableReported = Double.NaN;
    }

    private void report() {
        double target = model.targetTicksPerSecond();
        if (target == 0) return;
        double speed = model.ticksPerSecond();
        double waited = model.seconds() - targetSetAt;
        if (Double.isNaN(reachedTarget) && Math.abs(speed - target) <= Math.abs(target) * 0.02) {
            reachedTarget = target;
            if (afterShot) System.out.printf("Partytime lab: %s back to %.0f ticks/s %.2f s after the shot%n", name, Math.abs(target), waited);
            else System.out.printf("Partytime lab: %s reached %.0f ticks/s in %.2f s%n", name, Math.abs(target), waited);
            afterShot = false;
        }
        if (target != unreachableReported && Math.abs(target) > model.topTicksPerSecond() && waited > 1.0) {
            unreachableReported = target;
            System.out.printf("Partytime lab: %s can't reach %.0f ticks/s: its top speed on a %.1f V battery is about %.0f. "
                    + "Code waiting for that speed will wait forever.%n", name, Math.abs(target), batteryVolts(), model.topTicksPerSecond());
        }
    }

    private double batteryVolts() {
        return model.batteryVolts();
    }
}
