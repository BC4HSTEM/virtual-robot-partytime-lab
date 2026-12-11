package org.bc4hstem.lab.field;

/**
 * Converts poses between a robot program's field coordinates and the simulator's own.
 *
 * <p>Simulator ("raw"): origin at the field center, +x to the right of the screen, +y up the screen,
 * heading 0 = robot facing up the screen, counter-clockwise positive.
 *
 * <p>{@link #PEDRO}: Pedro Pathing's field coordinates: origin at the bottom-left corner of the
 * screen, 0..144 inches, +x right, +y up, heading 0 = facing right (+x), counter-clockwise positive.
 */
public enum FieldFrame {
    PEDRO(-72, -72, -Math.PI / 2),
    /** Never move the robot; the program's pose only sets the odometry. */
    OFF(0, 0, 0);

    private final double originXInches;
    private final double originYInches;
    private final double headingOffsetRadians;

    FieldFrame(double originXInches, double originYInches, double headingOffsetRadians) {
        this.originXInches = originXInches;
        this.originYInches = originYInches;
        this.headingOffsetRadians = headingOffsetRadians;
    }

    /** {@code -Dlab.startPose=pedro|off}; default pedro. */
    public static FieldFrame selected() {
        String v = System.getProperty("lab.startPose", "pedro").trim();
        try {
            return valueOf(v.toUpperCase());
        } catch (IllegalArgumentException e) {
            System.out.println("Partytime lab: unknown lab.startPose \"" + v + "\" (use pedro or off). Using pedro.");
            return PEDRO;
        }
    }

    /** Program pose (inches, radians) to simulator pose {xInches, yInches, headingRadians}. */
    public double[] toSimulator(double xInches, double yInches, double headingRadians) {
        return new double[]{
                xInches + originXInches,
                yInches + originYInches,
                normalize(headingRadians + headingOffsetRadians)};
    }

    static double normalize(double radians) {
        double r = Math.IEEEremainder(radians, 2 * Math.PI);
        return r == -Math.PI ? Math.PI : r;
    }
}
