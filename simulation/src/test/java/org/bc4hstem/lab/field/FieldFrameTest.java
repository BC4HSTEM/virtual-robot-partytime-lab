package org.bc4hstem.lab.field;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

class FieldFrameTest {
    private static final double EPS = 1e-9;

    @Test
    void pedroCenterFacingRightIsSimulatorCenterFacingRight() {
        // Simulator heading 0 faces up the screen, so facing right is -90 degrees.
        assertArrayEquals(new double[]{0, 0, -Math.PI / 2}, FieldFrame.PEDRO.toSimulator(72, 72, 0), EPS);
    }

    @Test
    void pedroBottomEdgeFacingUp() {
        // The team's red start: near the bottom edge, facing up the field.
        assertArrayEquals(new double[]{58.924 - 72, 3.8229 - 72, 0},
                FieldFrame.PEDRO.toSimulator(58.924, 3.8229, Math.toRadians(90)), EPS);
    }

    @Test
    void pedroTopEdgeFacingDown() {
        // The team's blue start: near the top edge, facing down the field.
        double[] sim = FieldFrame.PEDRO.toSimulator(86.0753, 133.5225, Math.toRadians(-90));
        assertArrayEquals(new double[]{86.0753 - 72, 133.5225 - 72, Math.PI}, sim, EPS);
    }

    @Test
    void headingIsNormalized() {
        double[] sim = FieldFrame.PEDRO.toSimulator(0, 0, Math.toRadians(270));
        assertArrayEquals(new double[]{-72, -72, Math.PI}, sim, EPS);
    }
}
