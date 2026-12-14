package org.bc4hstem.lab.game;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MatchClockTest {

    private static MatchClock.Event run(MatchClock c, double seconds) {
        MatchClock.Event last = MatchClock.Event.NONE;
        for (int i = 0; i < Math.round(seconds / 0.02); i++) {
            MatchClock.Event e = c.step(0.02);
            if (e != MatchClock.Event.NONE) last = e;
        }
        return last;
    }

    @Test
    void autoLastsThirtySeconds() {
        MatchClock c = new MatchClock();
        assertEquals("not started", c.display());
        c.start(true);
        assertEquals("AUTO 0:30", c.display());
        assertEquals(MatchClock.Event.NONE, run(c, 9));
        assertEquals("AUTO 0:21", c.display());
        assertTrue(c.running());
        assertEquals(MatchClock.Event.OVER, run(c, 21.02));
        assertFalse(c.running());
        assertEquals("AUTO over", c.display());
    }

    @Test
    void teleopLastsTwoMinutesAndOpensFlowersWithOneLeft() {
        MatchClock c = new MatchClock();
        c.start(false);
        assertEquals("TELEOP 2:00", c.display());
        assertEquals(MatchClock.Event.FLOWERS_OPEN, run(c, 60.02));
        assertEquals("TELEOP 1:00", c.display());
        assertEquals(MatchClock.Event.OVER, run(c, 60.02));
    }

    @Test
    void stopEndsThePeriodEarly() {
        MatchClock c = new MatchClock();
        c.start(false);
        run(c, 10);
        c.end();
        assertTrue(c.over());
        assertEquals(MatchClock.Event.NONE, c.step(1), "nothing happens after the end");
        c.reset();
        assertEquals(MatchClock.Period.NONE, c.period());
    }
}
