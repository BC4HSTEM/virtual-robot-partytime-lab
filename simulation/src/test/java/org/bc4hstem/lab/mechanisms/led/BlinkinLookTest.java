package org.bc4hstem.lab.mechanisms.led;

import com.qualcomm.hardware.rev.RevBlinkinLedDriver.BlinkinPattern;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class BlinkinLookTest {
    private static final Color ORANGE = Color.web("#ff8a3d");
    private static final Color GREEN = Color.web("#3ddc97");
    private static final int N = 24;

    private static Color[] frame(BlinkinPattern p, double t) {
        return BlinkinLook.frame(p, ORANGE, GREEN, t, N);
    }

    @Test
    void everyPatternHasALook() {
        for (BlinkinPattern p : BlinkinPattern.values()) {
            for (double t : new double[]{0, 0.37, 1.9}) {
                Color[] f = frame(p, t);
                assertEquals(N, f.length, p.name());
                for (Color c : f) {
                    assertNotNull(c, p.name());
                    assertNotEquals(Color.MAGENTA, c, p.name() + " fell through to the 'unknown' color");
                }
            }
        }
    }

    @Test
    void solidColorsAreSolid() {
        Color[] f = frame(BlinkinPattern.ORANGE, 1.2);
        assertEquals(1, new HashSet<>(Arrays.asList(f)).size());
    }

    @Test
    void colorWavesUseColor1AndColor2Only() {
        for (Color c : frame(BlinkinPattern.CP1_2_COLOR_WAVES, 0.8)) {
            // every LED is somewhere between orange and green: no blue, no stray colors
            assertTrue(c.getRed() >= Math.min(ORANGE.getRed(), GREEN.getRed()) - 1e-9, c.toString());
            assertTrue(c.getBlue() <= Math.max(ORANGE.getBlue(), GREEN.getBlue()) + 1e-9, c.toString());
        }
    }

    @Test
    void colorWavesMove() {
        assertFalse(Arrays.equals(frame(BlinkinPattern.CP1_2_COLOR_WAVES, 0), frame(BlinkinPattern.CP1_2_COLOR_WAVES, 0.5)));
    }

    @Test
    void lightChaseRedIsRedAndMoves() {
        Color[] a = frame(BlinkinPattern.LIGHT_CHASE_RED, 0);
        Set<Color> lit = new HashSet<>();
        for (Color c : a) {
            assertEquals(0, c.getGreen(), 1e-9);
            assertEquals(0, c.getBlue(), 1e-9);
            if (c.getRed() > 0.9) lit.add(c);
        }
        assertFalse(lit.isEmpty(), "some LEDs are fully lit");
        assertFalse(Arrays.equals(a, frame(BlinkinPattern.LIGHT_CHASE_RED, 0.1)), "the chase moves");
    }

    @Test
    void lightChaseBlueIsBlue() {
        for (Color c : frame(BlinkinPattern.LIGHT_CHASE_BLUE, 0.4)) {
            assertEquals(0, c.getRed(), 1e-9);
            assertTrue(c.getBlue() > 0, c.toString());
        }
    }

    @Test
    void sameTimeSameFrame() {
        assertArrayEquals(frame(BlinkinPattern.TWINKLES_PARTY_PALETTE, 2.5), frame(BlinkinPattern.TWINKLES_PARTY_PALETTE, 2.5));
    }
}
