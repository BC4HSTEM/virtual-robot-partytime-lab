package org.bc4hstem.lab.balls;

import org.bc4hstem.lab.profile.RobotProfile;
import org.dyn4j.dynamics.Body;
import org.dyn4j.world.World;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The ball simulation in a real physics world (no window): pick up, spit out, feed and launch. */
class BallSimTest {

    private static final double IN = 0.0254, HALF = 9 * IN;   // the simulator robot is 18 in square

    private double intakePower;

    private BallSim sim(FieldSetup.Spot... spots) {
        return sim("front", spots);
    }

    private BallSim sim(String launchSide, FieldSetup.Spot... spots) {
        World<Body> world = new World<>();
        world.setGravity(World.ZERO_GRAVITY);
        FieldSetup field = new FieldSetup();
        field.balls = List.of(spots);
        RobotProfile.Balls cfg = new RobotProfile.Balls();
        cfg.preload = 0;
        cfg.gate = null;
        cfg.gateOpenAbove = null;
        cfg.launchSide = launchSide;
        return new BallSim(world, field, cfg, () -> intakePower, null, null);
    }

    /** Robot at the field center facing up the screen (+y): its front edge is 9 in above center. */
    private static void step(BallSim s, int times) {
        for (int i = 0; i < times; i++) s.step(10, 0, 0, 0, 0, 0, HALF);
    }

    @Test
    void intakePicksUpABallTouchingTheFront() {
        BallSim s = sim(new FieldSetup.Spot(72, 72 + 9 + 2.5 + 0.5), new FieldSetup.Spot(72, 72 + 40));
        assertEquals(2, s.onField());
        intakePower = 0;
        step(s, 5);
        assertEquals(0, s.held(), "intake off: nothing is picked up");
        intakePower = 1;
        step(s, 5);
        assertEquals(1, s.held());
        assertEquals(1, s.onField(), "the far ball stays where it is");
    }

    @Test
    void intakeOnTheWrongSideMissesTheBall() {
        BallSim s = sim(new FieldSetup.Spot(72, 72 - 9 - 2.5 - 0.5));   // behind the robot
        intakePower = 1;
        step(s, 5);
        assertEquals(0, s.held());
    }

    @Test
    void reversingTheIntakeSpitsBallsOut() {
        BallSim s = sim(new FieldSetup.Spot(72, 72 + 12));
        intakePower = 1;
        step(s, 5);
        assertEquals(1, s.held());
        intakePower = -1;
        step(s, 5);
        assertEquals(0, s.held());
        assertEquals(1, s.onField());
    }

    @Test
    void feederLaunchesAndTheBallLandsBackOnTheField() {
        BallSim s = sim(new FieldSetup.Spot(72, 72 + 12));
        intakePower = 1;
        step(s, 3);
        intakePower = 0;
        s.addFeederDegrees(90);
        step(s, 1);
        assertEquals(0, s.held());
        assertEquals(1, s.inAir());
        step(s, 300);
        assertEquals(0, s.inAir());
        assertEquals(1, s.onField(), "it landed and can be picked up again");
    }

    @Test
    void nextInitPutsEverythingBack() {
        BallSim s = sim(new FieldSetup.Spot(72, 72 + 12), new FieldSetup.Spot(30, 30));
        intakePower = 1;
        step(s, 3);
        assertEquals(1, s.onField());
        s.resetAtNextStep();
        intakePower = 0;
        step(s, 1);
        assertEquals(2, s.onField());
        assertEquals(0, s.held());
    }

    // ---- turret --------------------------------------------------------------------------------------

    @Test
    void withoutATurretBallsLeaveFromTheLaunchSide() {
        BallSim t = sim("back", new FieldSetup.Spot(72, 72 + 12));   // preload is 0 in these tests: pick one up first
        intakePower = 1;
        step(t, 3);
        intakePower = 0;
        t.addFeederDegrees(90);
        step(t, 1);
        Flight f = t.flights().get(0);
        assertTrue(f.vy < 0 && Math.abs(f.vx) < 1e-9, "out the back: " + f.vx + ", " + f.vy);
        assertTrue(f.y < -HALF, "from the back edge");
    }

    @Test
    void aTurretAimsTheShotInsteadOfTheLaunchSide() {
        double[] angle = {90};
        BallSim s = sim("back", new FieldSetup.Spot(72, 72 + 12));
        s.setTurret(() -> angle[0], -3.5, 0);
        intakePower = 1;
        step(s, 3);
        intakePower = 0;
        s.addFeederDegrees(90);
        step(s, 1);
        Flight f = s.flights().get(0);
        assertTrue(f.vx < 0 && Math.abs(f.vy) < 1e-9, "turret at +90° shoots to the robot's left (-x here): " + f.vx + ", " + f.vy);
        assertEquals(-3.5 * IN, f.y - f.vy * 0.01, 0.02, "leaves from the pivot, 3.5 in behind the center");
    }

    @Test
    void launchOriginFollowsTheTurretAndTheRobot() {
        double[] angle = {0};
        BallSim s = sim("back");
        s.setTurret(() -> angle[0], -3.5, 1);
        double[] from = s.launchFrom(0, 0, 0, HALF);   // facing +y
        assertArrayEquals(new double[]{-1 * IN, -3.5 * IN, 0, 1}, from, 1e-9, "pivot 1 in left (-x), 3.5 in back; points ahead");
        angle[0] = -90;
        assertArrayEquals(new double[]{1, 0}, java.util.Arrays.copyOfRange(s.launchFrom(0, 0, 0, HALF), 2, 4), 1e-9, "-90° is the robot's right");
        angle[0] = 0;
        assertArrayEquals(new double[]{3.5 * IN, -1 * IN, -1, 0}, s.launchFrom(0, 0, Math.PI / 2, HALF), 1e-9,
                "robot turned to face -x: the turret turns with it");
    }

    // ---- HIVES ---------------------------------------------------------------------------------------

    private static BallSim hiveSim() {
        World<Body> world = new World<>();
        world.setGravity(World.ZERO_GRAVITY);
        FieldSetup field = new FieldSetup();
        field.ballDiameterIn = 2.8;
        field.hives = new FieldSetup.Hives();
        return new BallSim(world, field, null, () -> 0, null, null);
    }

    /** A ball dropping straight down from 55 in over a spot (Pedro inches). */
    private static void dropOver(BallSim s, double xIn, double yIn) {
        s.flights().add(new Flight((xIn - 72) * IN, (yIn - 72) * IN, 55 * IN, 1, 0, -Math.PI / 2, 0, 0, 1.4 * IN, 0.075));
    }

    @Test
    void aBallDroppingIntoTheUpwardCellStaysThere() {
        BallSim s = hiveSim();
        org.bc4hstem.lab.game.Hive red = s.game().hive(org.bc4hstem.lab.game.Alliance.RED);
        double[] c = red.upCellCenter();
        dropOver(s, c[0], c[1]);
        step(s, 60);
        assertEquals(0, s.inAir());
        assertEquals(0, s.onField(), "caught, not landed");
        assertEquals(3, red.pieces(), "2 NECTAR + 1");
    }

    @Test
    void aBallOverTheDownwardCellFallsToTheFloor() {
        BallSim s = hiveSim();
        double[] down = s.game().hive(org.bc4hstem.lab.game.Alliance.RED).cellCenter(1);
        dropOver(s, down[0], down[1]);
        step(s, 200);
        assertEquals(0, s.inAir());
        assertEquals(1, s.onField(), "missed: it lands like any other shot");
    }

    @Test
    void aTipSpillsThePollenOntoTheTiles() {
        BallSim s = hiveSim();
        org.bc4hstem.lab.game.Hive red = s.game().hive(org.bc4hstem.lab.game.Alliance.RED);
        double[] c = red.upCellCenter();
        for (int i = 0; i < 4; i++) dropOver(s, c[0], c[1]);
        step(s, 60);
        assertEquals(1, red.tips());
        assertEquals(4, s.onField(), "the 4 POLLEN spilled out; NECTAR isn't on the floor");
        s.resetAtNextStep();
        step(s, 1);
        assertEquals(0, red.tips(), "next INIT puts the HIVE back");
        assertEquals(0, s.onField());
    }

    /** AUTO runs, one piece goes into red's CELL, STOP, then INIT on the next OpMode (auto or not). */
    private static BallSim afterAnAuto(boolean nextIsAuto) {
        BallSim s = hiveSim();
        org.bc4hstem.lab.game.Hive red = s.game().hive(org.bc4hstem.lab.game.Alliance.RED);
        step(s, 1);
        s.setOpModeState(true, true);
        step(s, 1);
        double[] c = red.upCellCenter();
        dropOver(s, c[0], c[1]);
        step(s, 60);
        assertEquals(3, red.pieces());
        s.stopMatch();
        s.resetAtNextStep();
        s.setOpModeState(false, false, false);   // between STOP and the next INIT: nothing changes
        step(s, 5);
        assertEquals(3, red.pieces());
        s.setOpModeState(false, nextIsAuto, true);
        step(s, 1);
        return s;
    }

    @Test
    void teleopAfterAnAutoCarriesTheMatchOn() {
        BallSim s = afterAnAuto(false);
        assertEquals(3, s.game().hive(org.bc4hstem.lab.game.Alliance.RED).pieces(), "the piece from AUTO stays");
        assertEquals(org.bc4hstem.lab.game.MatchClock.Period.NONE, s.game().clock().period(), "START will run a TELEOP");
    }

    @Test
    void anotherAutoStartsAFreshMatch() {
        BallSim s = afterAnAuto(true);
        assertEquals(2, s.game().hive(org.bc4hstem.lab.game.Alliance.RED).pieces(), "back to the 2 starting NECTAR");
    }

    // ---- intake wheels ------------------------------------------------------------------------------

    private BallSim simWithWheels() {
        World<Body> world = new World<>();
        world.setGravity(World.ZERO_GRAVITY);
        RobotProfile.Balls cfg = new RobotProfile.Balls();
        cfg.preload = 0;
        cfg.gate = null;
        cfg.gateOpenAbove = null;
        cfg.intakeWheels = new RobotProfile.IntakeWheels();
        cfg.intakeWheels.left = "leftWheel";
        cfg.intakeWheels.right = "rightWheel";
        return new BallSim(world, new FieldSetup(), cfg, () -> intakePower, null, null);
    }

    /** One 10 ms step with each wheel turning at full speed (360°/s): +1 forward, -1 backward, 0 stopped. */
    private static void turnWheels(BallSim s, int left, int right) {
        s.addIntakeWheelDegrees(true, 3.6 * left);
        s.addIntakeWheelDegrees(false, 3.6 * right);
        step(s, 1);
    }

    @Test
    void mirrorMountedWheelsBothPullInWhenTheRightOneTurnsBackward() {
        BallSim s = simWithWheels();
        turnWheels(s, 1, -1);   // same power, right wheel set to REVERSE
        assertEquals(1, s.intakeWheelDirection(true));
        assertEquals(1, s.intakeWheelDirection(false));
    }

    @Test
    void wheelsTurningTheSameWayFight() {
        BallSim s = simWithWheels();
        turnWheels(s, 1, 1);    // same power, no REVERSE on the right wheel
        assertEquals(1, s.intakeWheelDirection(true), "left pulls in");
        assertEquals(-1, s.intakeWheelDirection(false), "right pushes out");
        turnWheels(s, 0, 0);
        assertEquals(0, s.intakeWheelDirection(true));
        assertEquals(0, s.intakeWheelDirection(false));
    }
}
