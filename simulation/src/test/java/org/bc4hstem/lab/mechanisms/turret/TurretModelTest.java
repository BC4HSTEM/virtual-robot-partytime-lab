package org.bc4hstem.lab.mechanisms.turret;

import org.bc4hstem.lab.profile.RobotProfile;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TurretModelTest {

    /** The Mentor Bot's turret code: goBILDA 312 RPM (537.7 ticks/rev), 4:1, pivot 3.5 in behind center. */
    private static RobotProfile.Turret mentors() {
        RobotProfile.Turret t = new RobotProfile.Turret();
        t.gearRatio = 4;
        t.offsetXIn = -3.5;
        t.offsetYIn = 0;
        return t;
    }

    private static final TurretModel MODEL = new TurretModel(537.7, mentors());

    @Test
    void ticksPerDegreeIsMotorTicksTimesGearRatioOver360() {
        assertEquals(537.7 * 4 / 360, MODEL.ticksPerDegree(), 1e-9);   // 5.974: the robot code's TICKS_PER_DEGREE
    }

    @Test
    void angleFromTicks() {
        double perDeg = MODEL.ticksPerDegree();
        assertEquals(0, MODEL.angleDeg(0), 1e-9);
        assertEquals(90, MODEL.angleDeg(90 * perDeg), 1e-9);
        assertEquals(90, MODEL.angleDeg(537.7), 1e-9, "one motor turn on a 4:1 turret is a quarter turn");
        assertEquals(-45, MODEL.angleDeg(-45 * perDeg), 1e-9, "negative ticks turn it clockwise (right)");
        assertEquals(30, MODEL.angleDeg(MODEL.ticksAt(30)), 1e-9);
    }

    @Test
    void startAngleShiftsTheAngleNotTheTicks() {
        RobotProfile.Turret t = mentors();
        t.startAngleDeg = 90;
        TurretModel m = new TurretModel(537.7, t);
        assertEquals(90, m.angleDeg(0), 1e-9);
        assertEquals(0, m.ticksAt(90), 1e-9);
        assertEquals(-90 * m.ticksPerDegree(), m.ticksAt(0), 1e-9);
    }

    @Test
    void hardStopsBecomeShaftLimits() {
        RobotProfile.Turret t = mentors();
        t.minAngleDeg = -150;
        t.maxAngleDeg = 120;
        TurretModel m = new TurretModel(537.7, t);
        double perDeg = m.ticksPerDegree();
        assertArrayEquals(new double[]{-150 * perDeg, 120 * perDeg}, m.shaftLimits(false), 1e-9);
        assertArrayEquals(new double[]{-120 * perDeg, 150 * perDeg}, m.shaftLimits(true), 1e-9,
                "a motor model that counts the other way gets mirrored limits");
        assertTrue(m.atStop(120));
        assertTrue(m.atStop(-150));
        assertFalse(m.atStop(0));
        assertFalse(m.atStop(119));
    }

    @Test
    void pivotOffsetFollowsTheRobotHeading() {
        // Same formula as the robot code: +X forward, +Y left, Pedro heading counter-clockwise.
        assertArrayEquals(new double[]{70 - 3.5, 20}, MODEL.pivot(70, 20, 0), 1e-9, "facing +x: 3.5 in behind is -x");
        assertArrayEquals(new double[]{70, 20 - 3.5}, MODEL.pivot(70, 20, Math.PI / 2), 1e-9, "facing +y: behind is -y");
        RobotProfile.Turret left = mentors();
        left.offsetXIn = 0;
        left.offsetYIn = 2;
        assertArrayEquals(new double[]{70, 22}, new TurretModel(537.7, left).pivot(70, 20, 0), 1e-9, "+Y is the robot's left");
    }

    @Test
    void positiveAngleIsTheRobotsLeft() {
        assertArrayEquals(new double[]{1, 0}, TurretModel.robotDirection(0), 1e-9);
        assertArrayEquals(new double[]{0, 1}, TurretModel.robotDirection(90), 1e-9);
        assertArrayEquals(new double[]{0, -1}, TurretModel.robotDirection(-90), 1e-9);
    }

    /** The real Turret.java's aim math; the turret at that angle must point at the hive. */
    @Test
    void theRobotCodesAimAngleAimsAtTheHive() {
        double hiveX = 70.75, hiveY = 56.0;   // red hive, 141.5 in field
        double[][] poses = {{20, 20, 0}, {120, 30, Math.toRadians(135)}, {70.75, 10, Math.PI / 2}, {30, 100, Math.toRadians(-60)}};
        for (double[] pose : poses) {
            double[] pivot = MODEL.pivot(pose[0], pose[1], pose[2]);
            double fieldAngle = Math.atan2(hiveY - pivot[1], hiveX - pivot[0]);
            double turretDeg = Math.toDegrees(Math.atan2(Math.sin(fieldAngle - pose[2]), Math.cos(fieldAngle - pose[2])));
            double pointing = TurretModel.fieldAngleRad(pose[2], turretDeg);
            assertEquals(0, Math.sin(pointing - fieldAngle), 1e-9);
            assertTrue(Math.cos(pointing - fieldAngle) > 0, "points at the hive, not away from it");
        }
    }
}
