package org.bc4hstem.lab.game;

import org.bc4hstem.lab.balls.FieldSetup;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Scoring: TIPS, pieces in the upward CELL, LEAVE and PARK, split into AUTO and TELEOP. */
class HiveGameTest {

    private static final double R = 1.4;
    /** Red robot against the bottom wall, facing up (+y), 18 in square. */
    private static final HiveGame.RobotPose AT_WALL = new HiveGame.RobotPose(40, 9, 0, 1, 9);
    private static final HiveGame.RobotPose OUT_IN_THE_FIELD = new HiveGame.RobotPose(40, 30, 0, 1, 9);

    /** The field picture's HIVES. Without {@code zones}, the blue LOADING ZONE is left out of the field file. */
    private static HiveGame game(boolean zones) {
        FieldSetup f = new FieldSetup();
        f.hives = new FieldSetup.Hives();
        f.loadingZones = new FieldSetup.LoadingZones();
        if (!zones) f.loadingZones.blue = null;
        return new HiveGame(f);
    }

    private static void shootInto(HiveGame g, Alliance a) {
        double[] c = g.hive(a).upCellCenter();
        assertNotNull(g.tryCatch(c[0], c[1], 52, c[0], c[1], 48, R));
    }

    private static void run(HiveGame g, double seconds, boolean auto, HiveGame.RobotPose pose) {
        for (int i = 0; i < Math.round(seconds / 0.02); i++) g.update(0.02, true, auto, pose);
    }

    @Test
    void noHivesInTheFieldFileMeansNoGame() {
        HiveGame g = new HiveGame(new FieldSetup());
        assertFalse(g.active());
        assertNull(g.tryCatch(60, 56, 52, 60, 56, 48, R));
    }

    @Test
    void aTipInAutoIsWorthTwentyAutoPoints() {
        HiveGame g = game(false);
        run(g, 1, true, AT_WALL);
        assertEquals(Alliance.RED, g.robotAlliance(), "the red HIVE is nearer");
        for (int i = 0; i < 4; i++) shootInto(g, Alliance.RED);
        MatchScore.Tally red = g.score().of(Alliance.RED);
        assertEquals(1, red.autoTips);
        assertEquals(20, red.autoPoints());
        assertEquals(0, red.cellPieces, "the CELL that came up is empty");
        assertEquals(7 * 2, g.score().total(Alliance.BLUE), "blue's 3 starting NECTAR and 4 preloaded POLLEN score 2 each");
    }

    @Test
    void aTipInTeleopIsWorthTwentyTeleopPoints() {
        HiveGame g = game(false);
        run(g, 1, false, AT_WALL);
        for (int i = 0; i < 4; i++) shootInto(g, Alliance.BLUE);
        assertEquals(1, g.score().of(Alliance.BLUE).teleopTips);
        assertEquals(20, g.score().total(Alliance.BLUE));
    }

    @Test
    void piecesInTheUpwardCellScoreTwoEach() {
        HiveGame g = game(false);
        run(g, 1, false, AT_WALL);
        shootInto(g, Alliance.RED);
        shootInto(g, Alliance.RED);
        assertEquals(9, g.score().of(Alliance.RED).cellPieces);
        assertEquals(18, g.score().total(Alliance.RED));
    }

    @Test
    void nothingScoresBeforeStartOrAfterTheEnd() {
        HiveGame g = game(false);
        g.update(0.02, false, true, AT_WALL);
        for (int i = 0; i < 4; i++) shootInto(g, Alliance.RED);
        assertEquals(1, g.hive(Alliance.RED).tips(), "the HIVE still tips...");
        assertEquals(0, g.score().of(Alliance.RED).tips(), "...but scores nothing before START");

        g.reset();
        run(g, 30.1, true, AT_WALL);
        assertTrue(g.clock().over());
        int before = g.score().total(Alliance.RED);
        for (int i = 0; i < 4; i++) shootInto(g, Alliance.RED);
        assertEquals(before, g.score().total(Alliance.RED), "after AUTO is over: frozen");
    }

    @Test
    void leaveNeedsTheRobotOffTheWallAtTheEndOfAuto() {
        HiveGame g = game(false);
        g.update(0.02, true, true, AT_WALL);
        run(g, 30.1, true, OUT_IN_THE_FIELD);
        assertTrue(g.score().of(Alliance.RED).leave);
        assertEquals(3 + 7 * 2, g.score().total(Alliance.RED));

        g.reset();
        run(g, 30.1, true, AT_WALL);
        assertFalse(g.score().of(Alliance.RED).leave, "never left the wall");

        g.reset();
        g.update(0.02, true, true, OUT_IN_THE_FIELD);
        run(g, 30.1, true, OUT_IN_THE_FIELD);
        assertFalse(g.score().of(Alliance.RED).leave, "started off the wall and never moved");
    }

    @Test
    void parkNeedsPartOfTheRobotInTheLoadingZone() {
        HiveGame g = game(true);
        // red's zone: x 0-12, y 96.5-119 on the left wall
        HiveGame.RobotPose parked = new HiveGame.RobotPose(18, 105, 0, 1, 9);   // its left edge is 3 in into the zone
        HiveGame.RobotPose outside = new HiveGame.RobotPose(30, 105, 0, 1, 9);
        assertTrue(g.inLoadingZone(parked, Alliance.RED));
        assertFalse(g.inLoadingZone(outside, Alliance.RED));
        assertFalse(g.inLoadingZone(parked, Alliance.BLUE), "blue's zone is on the right wall");
        assertTrue(g.inLoadingZone(new HiveGame.RobotPose(130, 36, 0, 1, 9), Alliance.BLUE));
        assertFalse(game(false).inLoadingZone(new HiveGame.RobotPose(130, 36, 0, 1, 9), Alliance.BLUE), "no blue zone in this field file");

        g.update(0.02, true, false, AT_WALL);
        run(g, 120, false, parked);
        assertTrue(g.score().of(Alliance.RED).park);
        assertEquals(5 + 7 * 2, g.score().total(Alliance.RED));
    }

    @Test
    void stopEndsThePeriodAndScoresIt() {
        HiveGame g = game(true);
        g.update(0.02, true, true, AT_WALL);
        run(g, 5, true, new HiveGame.RobotPose(12, 108, 0, 1, 9));
        g.stop(new HiveGame.RobotPose(12, 108, 0, 1, 9));
        MatchScore.Tally red = g.score().of(Alliance.RED);
        assertTrue(red.leave);
        assertTrue(red.autoPark);
        assertEquals(3 + 5 + 7 * 2, red.total());
        assertTrue(g.clock().over());
    }

    @Test
    void theBannerShowsClockAndScores() {
        HiveGame g = game(false);
        run(g, 1.01, true, AT_WALL);
        for (int i = 0; i < 4; i++) shootInto(g, Alliance.RED);
        HiveGame.Snapshot s = g.snapshot();
        assertEquals("AUTO 0:29     RED 20   BLUE 14", s.banner());
        assertEquals("red: 1 TIP, 0 in CELL   blue: 0 TIPS, 7 in CELL", s.detail());
        assertArrayEquals(new int[]{1, 0, 0, 1, 8}, s.hives()[0], "red: +1 CELL up, empty, flashing, 8 POLLEN to TIP");
    }
}
