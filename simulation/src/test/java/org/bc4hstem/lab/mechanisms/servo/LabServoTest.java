package org.bc4hstem.lab.mechanisms.servo;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LabServoTest {

    @Test
    void takesTimeToTravel() {
        LabServo s = new LabServo(270, 0.14);   // full sweep: 270° at 60° per 0.14 s = 0.63 s
        assertEquals(0.63, s.fullSweepSeconds(), 0.001);
        s.setPosition(0.17);
        s.update(20);
        assertEquals(0.17, s.actualPosition(), 1e-9, "first command: it's simply there");
        s.setPosition(0.86);
        s.update(200);
        assertEquals(0.86, s.getPosition(), 1e-9, "getPosition() is what you asked for, like the SDK");
        assertTrue(s.actualPosition() > 0.17 && s.actualPosition() < 0.86, "still moving: " + s.actualPosition());
        s.update(400);
        assertEquals(0.86, s.actualPosition(), 1e-9);
    }

    @Test
    void unknownUntilCommanded() {
        LabServo s = new LabServo(270, 0.14);
        assertTrue(Double.isNaN(s.actualPosition()));
        s.setPosition(0.5);
        s.update(20);
        s.reset();
        assertTrue(Double.isNaN(s.actualPosition()));
    }
}
