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
        World<Body> world = new World<>();
        world.setGravity(World.ZERO_GRAVITY);
        FieldSetup field = new FieldSetup();
        field.balls = List.of(spots);
        RobotProfile.Balls cfg = new RobotProfile.Balls();
        cfg.preload = 0;
        cfg.gate = null;
        cfg.gateOpenAbove = null;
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
}
