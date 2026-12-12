package org.bc4hstem.lab.mechanisms.flywheel;

import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorControllerImpl;
import com.qualcomm.robotcore.hardware.DcMotorSimple;
import com.qualcomm.robotcore.hardware.configuration.MotorType;
import org.bc4hstem.lab.mechanisms.MotorPhysics;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FlywheelModelTest {

    /** A typical launcher: bare 6000 RPM motor, 96 mm wheel, 150 g spinning. */
    private static FlywheelModel launcher(double volts, double wheelMassKg) {
        MotorType t = MotorType.RevUltraPlanetaryOneToOne;
        return new FlywheelModel(MotorPhysics.of(t), t.TICKS_PER_ROTATION, t.MAX_TICKS_PER_SECOND, 1.0, 0.096, wheelMassKg, volts);
    }

    private static FlywheelModel launcher() { return launcher(12.0, 0.150); }

    @Test
    void fullPowerSettlesAtTopSpeedJustBelowTheSpecSheet() {
        FlywheelModel f = launcher();
        f.setPower(1);
        f.step(10);
        assertEquals(f.topTicksPerSecond(), f.ticksPerSecond(), f.topTicksPerSecond() * 0.005);
        // 6000 RPM × 28 ticks = 2800 ticks/s with nothing attached; the wheel adds no friction, so close to it
        assertEquals(2800, f.ticksPerSecond(), 30);
    }

    @Test
    void spinUpFollowsTheTimeConstant() {
        FlywheelModel f = launcher();
        f.setPower(1);
        f.step(f.timeConstant());
        assertEquals(1 - Math.exp(-1), f.ticksPerSecond() / f.topTicksPerSecond(), 0.02);
        assertTrue(f.timeConstant() > 0.5 && f.timeConstant() < 2, "a 150 g, 96 mm wheel takes about a second: " + f.timeConstant());
    }

    @Test
    void heavierWheelSpinsUpSlower() {
        assertTrue(launcher(12, 0.400).timeConstant() > 2 * launcher(12, 0.150).timeConstant());
    }

    @Test
    void velocityControlReachesAndHoldsTheTarget() {
        FlywheelModel f = launcher();
        f.setVelocity(1150);
        f.step(1.0);
        assertEquals(1150, f.ticksPerSecond(), 1150 * 0.01);
        f.step(2.0);
        assertEquals(1150, f.ticksPerSecond(), 3);
        assertTrue(f.appliedPower() > 0.3 && f.appliedPower() < 0.6, "holding 1150 of 2800 needs about 40% power");
    }

    @Test
    void targetAboveTopSpeedIsNeverReached() {
        FlywheelModel f = launcher();
        f.setVelocity(3200);
        f.step(10);
        assertEquals(1.0, f.appliedPower(), 1e-9);
        assertTrue(f.ticksPerSecond() < 3200 - 300, "stuck near top speed: " + f.ticksPerSecond());
    }

    @Test
    void lowBatteryMeansLowerTopSpeed() {
        assertTrue(launcher(11.0, 0.15).topTicksPerSecond() < launcher(13.0, 0.15).topTicksPerSecond() * 0.87);
    }

    @Test
    void brakeStopsFasterThanFloat() {
        FlywheelModel brake = launcher(), coast = launcher();
        coast.setBrake(false);
        for (FlywheelModel f : new FlywheelModel[]{brake, coast}) { f.setVelocity(1500); f.step(3); f.setPower(0); f.step(1.0); }
        assertTrue(brake.ticksPerSecond() < coast.ticksPerSecond() / 2,
                "brake " + brake.ticksPerSecond() + " vs float " + coast.ticksPerSecond());
        coast.step(120);
        assertEquals(0, coast.ticksPerSecond(), 1e-9, "friction stops it and never spins it backwards");
    }

    @Test
    void aShotDipsTheSpeedAndVelocityControlRecovers() {
        FlywheelModel f = launcher();
        f.setVelocity(1150);
        f.step(2);
        FlywheelModel.Shot shot = f.shoot(0.075);
        assertTrue(shot.dropFraction() > 0.05 && shot.dropFraction() < 0.5, "drop " + shot.dropFraction());
        assertTrue(shot.exitSpeedMps() > 3 && shot.exitSpeedMps() < 8, "exit " + shot.exitSpeedMps());
        f.step(1.0);
        assertEquals(1150, f.ticksPerSecond(), 1150 * 0.02);
    }

    @Test
    void heavierWheelLosesLessPerShot() {
        FlywheelModel light = launcher(12, 0.1), heavy = launcher(12, 0.4);
        for (FlywheelModel f : new FlywheelModel[]{light, heavy}) { f.setVelocity(1150); f.step(4); }
        assertTrue(heavy.shoot(0.075).dropFraction() < light.shoot(0.075).dropFraction() / 2);
    }

    @Test
    void encoderCountsTicks() {
        FlywheelModel f = launcher();
        f.setVelocity(1000);
        f.step(3);
        double start = f.positionTicks();
        f.step(1);
        assertEquals(1000, f.positionTicks() - start, 15);
    }

    @Test
    void motorHonoursDirectionLikeTheSdk() {
        FlywheelModel model = launcher();
        FlywheelMotor m = new FlywheelMotor("launcher", MotorType.RevUltraPlanetaryOneToOne, new DcMotorControllerImpl(), 0, model, 0.075);
        m.setDirection(DcMotorSimple.Direction.REVERSE);
        m.setVelocity(1200);
        for (int i = 0; i < 150; i++) m.update(20);
        assertEquals(1200, m.getVelocity(), 15);
        assertTrue(model.ticksPerSecond() < 0, "REVERSE spins the shaft the other way");
        assertTrue(m.getCurrentPosition() > 0);
        m.setMode(DcMotor.RunMode.STOP_AND_RESET_ENCODER);
        assertEquals(0, m.getCurrentPosition());
    }

    @Test
    void aimEstimateMatchesTheRealShot() {
        FlywheelModel f = launcher();
        f.setVelocity(1150);
        f.step(2);
        double predicted = f.exitSpeedIfShot(0.075);
        double before = f.ticksPerSecond();
        assertEquals(before, f.ticksPerSecond(), 1e-12, "asking doesn't change the wheel");
        assertEquals(predicted, f.shoot(0.075).exitSpeedMps(), 1e-9);
    }
}
