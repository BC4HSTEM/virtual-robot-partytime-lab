package org.bc4hstem.lab.mechanisms.turret;

import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorControllerImpl;
import com.qualcomm.robotcore.hardware.DcMotorSimple;
import com.qualcomm.robotcore.hardware.configuration.MotorType;
import org.bc4hstem.lab.profile.RobotProfile;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The turret motor the way robot code uses it: reset the encoder, then setPower and getCurrentPosition. */
class TurretMotorTest {

    /** The robot code's own number: goBILDA 312 RPM, 4:1. The simulator's Gobilda192 has 537.6 ticks/rev. */
    private static final double CODE_TICKS_PER_DEGREE = 537.7 * 4.0 / 360.0;

    private static TurretMotor turret(double min, double max) {
        RobotProfile.Turret t = new RobotProfile.Turret();
        t.gearRatio = 4;
        t.minAngleDeg = min;
        t.maxAngleDeg = max;
        TurretMotor m = new TurretMotor("turretMotor", MotorType.Gobilda192, new DcMotorControllerImpl(), 0,
                new TurretModel(MotorType.Gobilda192.TICKS_PER_ROTATION, t));
        // like Turret.java
        m.setDirection(DcMotorSimple.Direction.FORWARD);
        m.setMode(DcMotor.RunMode.STOP_AND_RESET_ENCODER);
        m.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
        m.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
        return m;
    }

    private static void run(TurretMotor m, double seconds) {
        for (int i = 0; i < Math.round(seconds * 100); i++) m.update(10);
    }

    @Test
    void positivePowerTurnsItLeftAndTheEncoderCountsUp() {
        TurretMotor m = turret(-180, 180);
        assertEquals(0, m.getCurrentPosition());
        m.setPower(0.5);
        run(m, 0.1);
        assertTrue(m.getCurrentPosition() > 0);
        assertTrue(m.angleDeg() > 0, "counter-clockwise, to the robot's left");
        // The code's angle (ticks ÷ its TICKS_PER_DEGREE) matches the simulated turret, give or take a tick.
        assertEquals(m.angleDeg(), m.getCurrentPosition() / CODE_TICKS_PER_DEGREE, 0.3);
    }

    @Test
    void negativePowerTurnsItRight() {
        TurretMotor m = turret(-180, 180);
        m.setPower(-0.5);
        run(m, 0.1);
        assertTrue(m.getCurrentPosition() < 0);
        assertTrue(m.angleDeg() < 0);
    }

    @Test
    void itStallsAtTheHardStopAndBacksOffAtOnce() {
        TurretMotor m = turret(-150, 150);
        m.setPower(1);
        run(m, 5);
        assertEquals(150, m.angleDeg(), 1e-6);
        assertTrue(m.atStop());
        int ticks = m.getCurrentPosition();
        run(m, 1);
        assertEquals(ticks, m.getCurrentPosition(), "a stalled motor's encoder doesn't move");
        m.setPower(-0.3);
        run(m, 0.1);
        assertTrue(m.angleDeg() < 150, "it backs off the stop straight away");
        assertFalse(m.atStop());
        m.setPower(-1);
        run(m, 10);
        assertEquals(-150, m.angleDeg(), 1e-6);
    }

    @Test
    void resettingTheEncoderDoesNotMoveTheTurret() {
        TurretMotor m = turret(-180, 180);
        m.setPower(0.4);
        run(m, 0.2);
        double angle = m.angleDeg();
        m.setMode(DcMotor.RunMode.STOP_AND_RESET_ENCODER);
        assertEquals(0, m.getCurrentPosition(), "the code now counts from here");
        assertEquals(angle, m.angleDeg(), 1e-9, "but the turret is still where it was");
    }

    @Test
    void reverseDirectionFlipsTheTurnButTheCodeStillCountsUp() {
        TurretMotor m = turret(-180, 180);
        m.setDirection(DcMotorSimple.Direction.REVERSE);
        m.setPower(0.5);
        run(m, 0.1);
        assertTrue(m.getCurrentPosition() > 0, "the code's ticks still go up with positive power");
        assertTrue(m.angleDeg() < 0, "but the turret physically turns clockwise");
    }

    @Test
    void afterStopTheTurretIsBackAtItsStartAngle() {
        TurretMotor m = turret(-180, 180);
        m.setPower(1);
        run(m, 0.3);
        assertTrue(m.angleDeg() > 10);
        m.stopAndReset();
        assertEquals(0, m.angleDeg(), 1e-9);
        m.setPower(1);
        run(m, 10);
        assertEquals(180, m.angleDeg(), 1e-6, "the hard stops moved back with it");
    }

    /** Turret.java's PD loop (kP 0.025, kD 0.001, power clipped to ±0.8) settles on its target. */
    @Test
    void theRobotCodesPdLoopReachesItsTarget() {
        TurretMotor m = turret(-180, 180);
        for (double target : new double[]{60, -100, 135}) {
            double lastError = 0;
            for (int i = 0; i < 150; i++) {   // 3 s of 20 ms loops
                double error = target - m.getCurrentPosition() / CODE_TICKS_PER_DEGREE;
                double power = Math.max(-0.8, Math.min(0.8, error * 0.025 + (error - lastError) * 0.001));
                lastError = error;
                m.setPower(power);
                m.update(20);
            }
            assertEquals(target, m.angleDeg(), 1.5, "target " + target);
        }
    }
}
