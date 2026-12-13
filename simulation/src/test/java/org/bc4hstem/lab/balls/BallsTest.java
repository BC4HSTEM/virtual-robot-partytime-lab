package org.bc4hstem.lab.balls;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BallsTest {

    // ---- inside the robot --------------------------------------------------------------------------

    @Test
    void feederDeliversOneBallPerSlot() {
        BallPath p = new BallPath(4, 90);
        p.reset(4);
        assertEquals(0, p.feed(80, true));
        assertEquals(1, p.feed(20, true));       // 100° turned: one ball
        assertEquals(2, p.feed(180, true));
        assertEquals(1, p.count());
        assertEquals(1, p.feed(1000, true), "can't shoot more balls than it holds");
        assertEquals(0, p.count());
    }

    @Test
    void closedGateHoldsTheBallsBack() {
        BallPath p = new BallPath(4, 90);
        p.reset(4);
        assertEquals(0, p.feed(720, false));
        assertEquals(4, p.count());
        assertEquals(1, p.feed(1, true), "the waiting ball goes as soon as the gate opens");
    }

    @Test
    void feedingBackwardsDeliversNothing() {
        BallPath p = new BallPath(4, 90);
        p.reset(4);
        assertEquals(0, p.feed(-360, true));
        assertEquals(4, p.count());
    }

    @Test
    void progressShowsHowFarTheNextBallHasMoved() {
        BallPath p = new BallPath(4, 90);
        p.reset(2);
        assertEquals(0, p.progress(), 1e-9);
        p.feed(45, true);
        assertEquals(0.5, p.progress(), 1e-9);
        p.feed(45, true);   // delivered: the next ball starts from 0
        assertEquals(1, p.count());
        assertEquals(0, p.progress(), 1e-9);
        assertEquals(4, p.slots());
    }

    @Test
    void closedGateLeavesTheNextBallWaitingAtTheGate() {
        BallPath p = new BallPath(4, 90);
        p.reset(1);
        p.feed(720, false);
        assertEquals(1, p.count());
        assertTrue(p.progress() > 0.99 && p.progress() < 1, "waiting just before the launcher: " + p.progress());
    }

    @Test
    void ballsAreDrawnBehindTheLauncherAndMoveToward() {
        double launcher = 0, slot = Math.PI / 2;
        double[] start = BallPath.ballAngles(3, 0, 4, launcher);
        assertArrayEquals(new double[]{-slot, -2 * slot, -3 * slot}, start, 1e-9);
        double[] halfway = BallPath.ballAngles(3, 0.5, 4, launcher);
        assertEquals(-slot / 2, halfway[0], 1e-9);          // the next ball is half way to the launcher
        assertEquals(4, BallPath.ballAngles(9, 0, 4, launcher).length, "one ball per slot at most");
        assertEquals(0, BallPath.ballAngles(0, 0, 4, launcher).length);
    }

    @Test
    void intakeStopsWhenFull() {
        BallPath p = new BallPath(3, 120);
        p.reset(2);
        assertTrue(p.take());
        assertFalse(p.take());
        assertEquals(3, p.count());
        assertTrue(p.give());
        assertEquals(2, p.count());
        p.reset(9);
        assertEquals(3, p.count(), "preload is capped at capacity");
    }

    // ---- in the air ----------------------------------------------------------------------------------

    private static Flight shot(double speed, double angleDeg, double massKg) {
        return new Flight(0, 0, 0.3, speed, 0, Math.toRadians(angleDeg), 0, 0, 0.0635, massKg);
    }

    @Test
    void heavyBallFlightMatchesTextbookPhysics() {
        // a dense ball barely feels the air: range ≈ v²·sin(2θ)/g from launch height 0.3 m, a bit more
        Flight f = shot(6, 45, 100);
        while (!f.landed()) f.step(0.01);
        double noAir = 6 * 6 / Flight.GRAVITY;
        assertTrue(f.x > noAir && f.x < noAir * 1.15, "range " + f.x + " vs " + noAir);
        assertEquals(0, f.y, 1e-9);
    }

    @Test
    void airSlowsLightBalls() {
        Flight light = shot(8, 45, 0.075), heavy = shot(8, 45, 100);
        while (!light.landed()) light.step(0.01);
        while (!heavy.landed()) heavy.step(0.01);
        assertTrue(light.x < heavy.x * 0.9, "light " + light.x + " vs heavy " + heavy.x);
    }

    @Test
    void steeperShotsGoHigher() {
        Flight flat = shot(6, 20, 0.075), steep = shot(6, 60, 0.075);
        while (!flat.landed()) flat.step(0.01);
        while (!steep.landed()) steep.step(0.01);
        assertTrue(steep.peakHeight() > flat.peakHeight() + 0.5);
    }

    @Test
    void predictionMatchesTheFlight() {
        Flight f = shot(7, 40, 0.075);
        double[] predicted = f.predictLanding();
        while (!f.landed()) f.step(0.005);
        assertEquals(predicted[0], f.x, 0.05);
    }

    @Test
    void robotSpeedCarriesIntoTheShot() {
        Flight still = shot(6, 45, 0.075);
        Flight moving = new Flight(0, 0, 0.3, 6, 0, Math.toRadians(45), 1.0, 0, 0.0635, 0.075);
        while (!still.landed()) still.step(0.01);
        while (!moving.landed()) moving.step(0.01);
        assertTrue(moving.x > still.x + 0.5);
    }

    // ---- robot sides ---------------------------------------------------------------------------------

    @Test
    void sidesFollowTheSimulatorHeading() {
        // heading 0: robot faces up the screen (+y)
        assertArrayEquals(new double[]{0, 1}, BallSim.side("front", 0), 1e-9);
        assertArrayEquals(new double[]{0, -1}, BallSim.side("back", 0), 1e-9);
        assertArrayEquals(new double[]{-1, 0}, BallSim.side("left", 0), 1e-9);
        assertArrayEquals(new double[]{1, 0}, BallSim.side("right", 0), 1e-9);
        // turned 90° left: front points to -x
        assertArrayEquals(new double[]{-1, 0}, BallSim.side("front", Math.PI / 2), 1e-9);
    }
}
