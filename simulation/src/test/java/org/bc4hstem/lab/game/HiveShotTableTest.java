package org.bc4hstem.lab.game;

import com.qualcomm.robotcore.hardware.configuration.MotorType;
import org.bc4hstem.lab.balls.FieldSetup;
import org.bc4hstem.lab.mechanisms.MotorPhysics;
import org.bc4hstem.lab.mechanisms.flywheel.FlywheelModel;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The launcher distance table: speeds that drop a ball into the upward CELL. */
class HiveShotTableTest {

    /** The mentors' launcher: bare 6000 RPM motor, 96 mm wheel, 150 g; 5 in 75 g ball at 45° from 12 in. */
    private static HiveShotTable.Shooter shooter() {
        MotorType t = MotorType.RevUltraPlanetaryOneToOne;
        FlywheelModel f = new FlywheelModel(MotorPhysics.of(t), t.TICKS_PER_ROTATION, t.MAX_TICKS_PER_SECOND, 1.0, 0.096, 0.150, 12.5);
        return new HiveShotTable.Shooter(f, 0.075, 2.5, 12, 45);
    }

    private static Hive hive() {
        FieldSetup.Hives cfg = new FieldSetup.Hives();
        return new Hive(Alliance.RED, cfg, cfg.red);
    }

    @Test
    void exitSpeedAtMatchesARealShotAtThatSpeed() {
        FlywheelModel f = shooter().flywheel();
        f.setVelocity(1600);
        f.step(4);
        assertEquals(f.exitSpeedIfShot(0.075), f.exitSpeedAt(f.ticksPerSecond(), 0.075), 1e-9);
        assertEquals(f.exitSpeedAt(1600, 0.075), f.shoot(0.075).exitSpeedMps(), 0.05);
    }

    @Test
    void fartherShotsNeedFasterWheels() {
        List<HiveShotTable.Row> rows = HiveShotTable.table(shooter(), hive(), 84, 132, 12, -90, 5);
        double lastMin = 0, lastTarget = 0;
        for (HiveShotTable.Row r : rows) {
            assertTrue(r.reachable(), "reachable at " + r.distanceIn());
            assertTrue(r.minTicks() >= lastMin, "never slower than the row before at " + r.distanceIn());
            assertTrue(r.targetTicks() > lastTarget, "the target goes up at " + r.distanceIn());
            assertTrue(r.minTicks() <= r.targetTicks() && r.targetTicks() <= r.maxTicks());
            lastMin = r.minTicks();
            lastTarget = r.targetTicks();
        }
        assertTrue(lastTarget < shooter().flywheel().topTicksPerSecond());
    }

    @Test
    void theRangeEdgesAreReallyTheEdges() {
        HiveShotTable.Shooter s = shooter();
        HiveShotTable.Row r = HiveShotTable.row(s, hive(), 108, -90, 5);
        assertTrue(HiveShotTable.scores(s, hive(), 108, -90, r.minTicks()));
        assertTrue(HiveShotTable.scores(s, hive(), 108, -90, r.maxTicks()));
        assertTrue(HiveShotTable.scores(s, hive(), 108, -90, r.targetTicks()));
        assertFalse(HiveShotTable.scores(s, hive(), 108, -90, r.minTicks() - 20), "short: hits the near side");
        assertFalse(HiveShotTable.scores(s, hive(), 108, -90, r.maxTicks() + 20), "long: over the far rim");
    }

    @Test
    void tooCloseAtFortyFiveDegreesIsOutOfReach() {
        // From 2 ft away a 45° shot is still going up when it passes the CELL: it can't drop in.
        assertFalse(HiveShotTable.row(shooter(), hive(), 24, -90, 5).reachable());
    }

    @Test
    void theTableIsMarkdown() {
        String md = HiveShotTable.markdown(List.of(new HiveShotTable.Row(24, Double.NaN, Double.NaN), new HiveShotTable.Row(96, 1575, 1625)));
        assertTrue(md.contains("| 24 | out of reach | | |"));
        assertTrue(md.contains("| 96 | 1575 | 1600 | 1625 |"));
    }
}
