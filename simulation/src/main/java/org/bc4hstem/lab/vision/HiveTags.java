package org.bc4hstem.lab.vision;

import org.bc4hstem.lab.game.Alliance;
import org.bc4hstem.lab.game.Hive;

import java.util.List;

/**
 * Where the BIOBUZZ AprilTags are: a cluster of four 3.25 in tags under each CELL of each HIVE, on the CELL's outer
 * end (FTC SDK 12 {@code AprilTagGameDatabase.getBioBuzzTagLibrary()}). The cluster's origin is the centre of the
 * CELL opening, so it moves and tilts with the HIVE.
 *
 * <p>IDs: RED SCORING 30–33, RED AUDIENCE 34–37, BLUE AUDIENCE 38–41, BLUE SCORING 42–45, left to right as seen
 * from the front. Field coordinates are Pedro inches (origin bottom-left of the field picture, z up from the tiles).
 *
 * <p>Cluster axes follow the SDK and OpenCV: x to the right and y down as seen from in front of the tags, z into the
 * tags (away from the viewer). Assumptions to check on a real HIVE: the openings line up with the pivot (so the
 * down CELL sits as far below the pivot as the up CELL sits above it) and which end faces the audience
 * ({@code audienceCell} in field.json).
 */
public final class HiveTags {

    public static final double TAG_SIZE_IN = 3.25;

    /** Member offsets in the cluster plane, inches (the SDK's TagL1, TagL2, TagR1, TagR2). */
    static final double[][] MEMBERS = {
            {-6.50, 7.1874, -5.622},
            {-2.75, 7.1874, -5.622},
            {2.75, 7.1874, -5.622},
            {6.50, 7.1874, -5.622},
    };

    private HiveTags() { }

    /** One cluster where it is now: its first tag ID, the SDK's name, origin and axes (unit vectors), all in field inches. */
    public record Cluster(int firstId, String name, double[] origin, double[] xAxis, double[] yAxis, double[] zAxis) {

        /** A point given in the cluster's own frame, in field inches. */
        public double[] point(double x, double y, double z) {
            return new double[]{
                    origin[0] + x * xAxis[0] + y * yAxis[0] + z * zAxis[0],
                    origin[1] + x * xAxis[1] + y * yAxis[1] + z * zAxis[1],
                    origin[2] + x * xAxis[2] + y * yAxis[2] + z * zAxis[2]};
        }

        /** Tag {@code k} (0–3): its ID. */
        public int id(int k) { return firstId + k; }

        /** Tag {@code k}'s centre, field inches. */
        public double[] tagCenter(int k) { return point(MEMBERS[k][0], MEMBERS[k][1], MEMBERS[k][2]); }

        /** Tag {@code k}'s corners in the SDK's order (as the AprilTag detector reports them), field inches. */
        public double[][] tagCorners(int k) {
            double s = TAG_SIZE_IN / 2, x = MEMBERS[k][0], y = MEMBERS[k][1], z = MEMBERS[k][2];
            return new double[][]{point(x - s, y + s, z), point(x + s, y + s, z), point(x + s, y - s, z), point(x - s, y - s, z)};
        }

        /** The way the tags face (toward someone who can read them). */
        public double[] facing() { return new double[]{-zAxis[0], -zAxis[1], -zAxis[2]}; }
    }

    /** The first tag ID of a HIVE's cluster: the one nearer the audience or the one nearer the scoring table. */
    public static int firstId(Alliance alliance, boolean audience) {
        if (alliance == Alliance.RED) return audience ? 34 : 30;
        return audience ? 38 : 42;
    }

    public static String name(Alliance alliance, boolean audience) {
        return alliance.label().toUpperCase() + (audience ? " AUDIENCE" : " SCORING");
    }

    /** Both clusters of a HIVE, as it is tilted now. */
    public static List<Cluster> clusters(Hive hive) {
        return List.of(cluster(hive, -1), cluster(hive, 1));
    }

    /** The cluster under CELL {@code side} (-1 or +1 along the HIVE). */
    public static Cluster cluster(Hive hive, int side) {
        var cfg = hive.config();
        double half = cfg.cellSpacingIn / 2;
        double rise = cfg.openingHeightIn - cfg.pivotHeightIn;     // up CELL above the pivot; the down CELL as far below
        double tilt = Math.atan2(side == hive.upSide() ? rise : -rise, half);
        // o: outward along the HIVE toward this CELL's end; tilted with the see-saw
        double[] o = hive.cellsAlongX() ? new double[]{side, 0, 0} : new double[]{0, side, 0};
        double c = Math.cos(tilt), s = Math.sin(tilt);
        double[] out = {o[0] * c, o[1] * c, s};                    // the tags face this way
        double[] up = {-o[0] * s, -o[1] * s, c};
        double[] z = neg(out);                                      // into the tags
        double[] y = neg(up);                                       // down the tags
        double[] x = cross(y, z);                                   // to the right, seen from the front
        double[] cell = hive.cellCenter(side);
        double[] origin = {cell[0], cell[1], cfg.pivotHeightIn + (side == hive.upSide() ? rise : -rise)};
        boolean audience = side == hive.audienceCell();
        return new Cluster(firstId(hive.alliance(), audience), name(hive.alliance(), audience), origin, x, y, z);
    }

    static double[] neg(double[] a) { return new double[]{-a[0], -a[1], -a[2]}; }

    static double[] cross(double[] a, double[] b) {
        return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    static double dot(double[] a, double[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }
}
