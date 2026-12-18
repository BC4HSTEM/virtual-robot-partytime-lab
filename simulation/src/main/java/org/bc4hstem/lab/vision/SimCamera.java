package org.bc4hstem.lab.vision;

import org.bc4hstem.lab.game.Hive;
import org.bc4hstem.lab.profile.RobotProfile;

import java.util.ArrayList;
import java.util.List;

/**
 * A pinhole model of the robot's webcam, used to work out which HIVE AprilTags it can see and where they land in the
 * image. Plain Java, so it can be unit-tested without the simulator.
 *
 * <p>Field coordinates are Pedro inches (z up from the tiles). Camera coordinates follow OpenCV and the AprilTag
 * detector: x to the right of the image, y down, z out of the lens.
 *
 * <p>A tag counts as seen when all four corners are in the picture, it faces the camera (less than
 * {@link #MAX_VIEW_ANGLE_DEG} off square) and each side is at least {@link #MIN_SIDE_PX} pixels long, roughly what the
 * SDK's detector needs at its default decimation. Nothing blocks the view: the simulator has no walls or robots to
 * hide a tag behind.
 */
public final class SimCamera {

    public static final double MIN_SIDE_PX = 12;
    public static final double MAX_VIEW_ANGLE_DEG = 70;

    /** Where the lens is and which way it looks: field inches, heading CCW from +x and pitch up, radians. */
    public record Pose(double x, double y, double z, double headingRad, double pitchRad) {

        public double[] right() { return new double[]{Math.sin(headingRad), -Math.cos(headingRad), 0}; }

        public double[] forward() {
            double c = Math.cos(pitchRad);
            return new double[]{Math.cos(headingRad) * c, Math.sin(headingRad) * c, Math.sin(pitchRad)};
        }

        public double[] down() { return HiveTags.cross(forward(), right()); }

        /** A field point in camera coordinates (x right, y down, z ahead). */
        public double[] toCamera(double[] p) {
            double[] d = {p[0] - x, p[1] - y, p[2] - z};
            return new double[]{HiveTags.dot(d, right()), HiveTags.dot(d, down()), HiveTags.dot(d, forward())};
        }

        /** A field direction in camera coordinates. */
        public double[] dirToCamera(double[] v) {
            return new double[]{HiveTags.dot(v, right()), HiveTags.dot(v, down()), HiveTags.dot(v, forward())};
        }
    }

    /** Lens intrinsics in pixels, square pixels, centred, from the horizontal field of view. */
    public record Intrinsics(double fx, double fy, double cx, double cy, int width, int height) {
        public static Intrinsics fromFov(double fovDeg, int width, int height) {
            double f = width / 2.0 / Math.tan(Math.toRadians(fovDeg) / 2);
            return new Intrinsics(f, f, width / 2.0, height / 2.0, width, height);
        }

        /** A camera-coordinate point on the image, pixels; null when it's behind the lens. */
        public double[] project(double[] c) {
            if (c[2] <= 0.5) return null;
            return new double[]{fx * c[0] / c[2] + cx, fy * c[1] / c[2] + cy};
        }

        boolean inside(double[] px) {
            return px != null && px[0] >= 0 && px[0] <= width && px[1] >= 0 && px[1] <= height;
        }
    }

    /**
     * Where the lens is on the field. The robot's pose is Pedro inches and radians (CCW from +x). On a turret the
     * mount is measured from the turret's pivot and its 0, and turns with the turret.
     */
    public static Pose pose(double robotX, double robotY, double robotHeadingRad, RobotProfile.Camera mount,
                            double turretDeg, double turretOffsetXIn, double turretOffsetYIn) {
        double fx = mount.offsetXIn, fy = mount.offsetYIn, heading = robotHeadingRad + Math.toRadians(mount.headingDeg);
        if (mount.turret != null) {
            double t = Math.toRadians(turretDeg);
            double rx = fx * Math.cos(t) - fy * Math.sin(t), ry = fx * Math.sin(t) + fy * Math.cos(t);
            fx = turretOffsetXIn + rx;
            fy = turretOffsetYIn + ry;
            heading += t;
        }
        double c = Math.cos(robotHeadingRad), s = Math.sin(robotHeadingRad);
        return new Pose(robotX + fx * c - fy * s, robotY + fx * s + fy * c, mount.heightIn, heading, Math.toRadians(mount.pitchDeg));
    }

    /** One tag the camera sees: its ID, corners and centre in the image (pixels). */
    public record SeenTag(int id, double[][] cornersPx, double[] centerPx) { }

    /** One cluster with at least one tag seen: the cluster where it is now (field) and the tags seen. */
    public record SeenCluster(HiveTags.Cluster cluster, List<SeenTag> tags) { }

    /** Every HIVE cluster with at least one tag in view. */
    public static List<SeenCluster> look(Pose pose, Intrinsics k, List<Hive> hives) {
        List<SeenCluster> out = new ArrayList<>();
        for (Hive hive : hives) {
            for (HiveTags.Cluster cl : HiveTags.clusters(hive)) {
                List<SeenTag> tags = new ArrayList<>();
                for (int i = 0; i < HiveTags.MEMBERS.length; i++) {
                    SeenTag t = see(pose, k, cl, i);
                    if (t != null) tags.add(t);
                }
                if (!tags.isEmpty()) out.add(new SeenCluster(cl, tags));
            }
        }
        return out;
    }

    static SeenTag see(Pose pose, Intrinsics k, HiveTags.Cluster cl, int i) {
        double[] center = cl.tagCenter(i);
        double[] toLens = {pose.x() - center[0], pose.y() - center[1], pose.z() - center[2]};
        double dist = Math.sqrt(HiveTags.dot(toLens, toLens));
        if (dist < 1e-6) return null;
        double cos = HiveTags.dot(toLens, cl.facing()) / dist;
        if (cos < Math.cos(Math.toRadians(MAX_VIEW_ANGLE_DEG))) return null;   // seen from behind or too edge-on
        double[][] world = cl.tagCorners(i);
        double[][] px = new double[4][];
        for (int j = 0; j < 4; j++) {
            px[j] = k.project(pose.toCamera(world[j]));
            if (!k.inside(px[j])) return null;
        }
        for (int j = 0; j < 4; j++) {
            double[] a = px[j], b = px[(j + 1) % 4];
            if (Math.hypot(a[0] - b[0], a[1] - b[1]) < MIN_SIDE_PX) return null;
        }
        double[] c = k.project(pose.toCamera(center));
        return new SeenTag(cl.id(i), px, c);
    }
}
