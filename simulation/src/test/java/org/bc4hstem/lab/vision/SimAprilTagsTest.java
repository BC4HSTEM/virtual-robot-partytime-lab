package org.bc4hstem.lab.vision;

import org.bc4hstem.lab.balls.FieldSetup;
import org.bc4hstem.lab.game.Alliance;
import org.bc4hstem.lab.game.Hive;
import org.bc4hstem.lab.profile.RobotProfile;
import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;
import org.firstinspires.ftc.robotcore.external.navigation.DistanceUnit;
import org.firstinspires.ftc.vision.VisionPortal;
import org.firstinspires.ftc.vision.apriltag.AprilTagClusterDetection;
import org.firstinspires.ftc.vision.apriltag.AprilTagDetection;
import org.firstinspires.ftc.vision.apriltag.AprilTagLibrary;
import org.firstinspires.ftc.vision.apriltag.AprilTagProcessor;
import org.firstinspires.ftc.vision.apriltag.AprilTagSingleDetection;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The simulated webcam seeing the HIVE AprilTag clusters, through the SDK 12 VisionPortal and AprilTagProcessor. */
class SimAprilTagsTest {

    private static Hive redHive() {
        return new Hive(Alliance.RED, new FieldSetup.Hives(), new FieldSetup.Hives().red);
    }

    /** A Logitech C920-like webcam, 10 in up, looking ahead and tilted up 30°. */
    private static RobotProfile.Camera c920() {
        RobotProfile.Camera c = new RobotProfile.Camera();
        c.heightIn = 10;
        c.pitchDeg = 30;
        c.fovDeg = 70;
        return c;
    }

    /** The robot 60 in in front of red's lower (audience) CELL, facing it. */
    private static LabWebcam.Scene facingAudienceCell(Hive hive, double sidewaysIn) {
        double[] cell = hive.cellCenter(-1);
        return new LabWebcam.Scene(cell[0] + sidewaysIn, cell[1] - 60, Math.PI / 2, 0, 0, 0, List.of(hive));
    }

    @Test
    void eachCellHasItsClusterAtTheOpeningFacingOutward() {
        Hive h = redHive();   // CELL -1 up at the start
        HiveTags.Cluster audience = HiveTags.cluster(h, -1);
        assertEquals(34, audience.firstId());
        assertEquals("RED AUDIENCE", audience.name());
        assertArrayEquals(new double[]{59.2, 75.0 - 13.6, 50}, audience.origin(), 1e-9, "the up CELL's opening");
        assertTrue(audience.facing()[1] < -0.8, "faces the audience end (-y), tilted up with the CELL");
        assertTrue(audience.facing()[2] > 0.3);
        HiveTags.Cluster scoring = HiveTags.cluster(h, 1);
        assertEquals(30, scoring.firstId());
        assertEquals(50 - 2 * (50 - 43.95), scoring.origin()[2], 1e-9, "the down CELL as far below the pivot");
        assertTrue(scoring.facing()[1] > 0.8 && scoring.facing()[2] < -0.3, "faces the other end, tilted down");
        // tags sit 7.2 in below the opening (along the tilted face), 3.25 in square
        double[][] corners = audience.tagCorners(0);
        assertEquals(HiveTags.TAG_SIZE_IN, dist(corners[0], corners[1]), 1e-9);
        assertTrue(audience.tagCenter(0)[2] < 50 - 4, "below the opening");
    }

    @Test
    void tippingMovesTheClusters() {
        Hive h = redHive();
        double before = HiveTags.cluster(h, -1).origin()[2];
        for (int i = 0; i < 4 && h.upSide() == -1; i++) h.add(false);   // 4 POLLEN + 2 NECTAR = 8: it TIPS
        assertEquals(1, h.upSide());
        assertEquals(50, HiveTags.cluster(h, 1).origin()[2], 1e-9);
        assertTrue(HiveTags.cluster(h, -1).origin()[2] < before);
    }

    @Test
    void theCameraSeesTheWholeClusterInFrontOfIt() {
        Hive h = redHive();
        LabWebcam.Scene s = facingAudienceCell(h, 0);
        SimCamera.Pose lens = SimCamera.pose(s.robotX(), s.robotY(), s.robotHeadingRad(), c920(), 0, 0, 0);
        List<SimCamera.SeenCluster> seen = SimCamera.look(lens, SimCamera.Intrinsics.fromFov(70, 640, 480), List.of(h));
        assertEquals(1, seen.size(), "only the cluster facing the robot");
        assertEquals(34, seen.get(0).cluster().firstId());
        assertEquals(4, seen.get(0).tags().size());
    }

    @Test
    void nothingIsSeenFromBehindTooFarOrLookingAway() {
        Hive h = redHive();
        SimCamera.Intrinsics k = SimCamera.Intrinsics.fromFov(70, 640, 480);
        double[] cell = h.cellCenter(-1);
        // from the other end of the HIVE, facing back toward the audience: the AUDIENCE tags face away
        SimCamera.Pose behind = SimCamera.pose(cell[0], cell[1] + 60, -Math.PI / 2, c920(), 0, 0, 0);
        assertTrue(SimCamera.look(behind, k, List.of(h)).stream().noneMatch(c -> c.cluster().firstId() == 34));
        // too far: 3.25 in tags get too small
        SimCamera.Pose far = SimCamera.pose(cell[0], cell[1] - 400, Math.PI / 2, c920(), 0, 0, 0);
        assertTrue(SimCamera.look(far, k, List.of(h)).isEmpty());
        // looking the other way
        SimCamera.Pose away = SimCamera.pose(cell[0], cell[1] - 40, -Math.PI / 2, c920(), 0, 0, 0);
        assertTrue(SimCamera.look(away, k, List.of(h)).isEmpty());
    }

    @Test
    void aCameraOnATurretTurnsWithIt() {
        RobotProfile.Camera c = c920();
        c.turret = "turret";
        c.offsetXIn = 2;
        // robot facing +x, turret 90° left, pivot 3 in behind the centre: the lens ends up 3 in back, 2 in left
        SimCamera.Pose p = SimCamera.pose(72, 72, 0, c, 90, -3, 0);
        assertEquals(72 - 3, p.x(), 1e-9);
        assertEquals(72 + 2, p.y(), 1e-9);
        assertEquals(Math.PI / 2, p.headingRad(), 1e-9);
    }

    @Test
    void theSdkApiReportsAClusterDetectionWithAnFtcPose() {
        Hive h = redHive();
        LabWebcam cam = new LabWebcam("Webcam 1", c920(), () -> facingAudienceCell(h, 10));
        AprilTagProcessor tags = AprilTagProcessor.easyCreateWithDefaults();
        VisionPortal portal = VisionPortal.easyCreateWithDefaults(cam, tags);
        try {
            assertEquals(VisionPortal.CameraState.STREAMING, portal.getCameraState());
            List<AprilTagDetection> found = tags.getDetections();
            assertEquals(1, found.size());
            AprilTagClusterDetection d = assertInstanceOf(AprilTagClusterDetection.class, found.get(0));
            assertEquals("RED AUDIENCE", d.metadata.name);
            assertEquals(100, d.percentClusterFound);
            // the robot is 10 in to the right of the CELL (facing +y, +x is right): the tags are to the left
            assertTrue(d.ftcPose.x < -8 && d.ftcPose.x > -12, "x " + d.ftcPose.x);
            assertTrue(d.ftcPose.bearing > 0, "turn left (CCW) to face it: " + d.ftcPose.bearing);
            assertTrue(d.ftcPose.range > 45 && d.ftcPose.range < 80, "range " + d.ftcPose.range);
            assertTrue(d.ftcPose.elevation > -15 && d.ftcPose.elevation < 25, "elevation " + d.ftcPose.elevation);
            assertNotNull(d.robotPose);
            assertNotNull(tags.getFreshDetections(), "the first frame is fresh");
            assertNull(tags.getFreshDetections(), "nothing new within a frame");
        } finally {
            portal.close();
        }
    }

    @Test
    void squareOnTheClusterIsStraightAheadWithNoYawOrRoll() {
        Hive h = redHive();
        LabWebcam cam = new LabWebcam("Webcam 1", c920(), () -> facingAudienceCell(h, 0));
        AprilTagProcessor tags = AprilTagProcessor.easyCreateWithDefaults();
        VisionPortal portal = VisionPortal.easyCreateWithDefaults(cam, tags);
        try {
            AprilTagDetection d = tags.getDetections().get(0);
            assertEquals(0, d.ftcPose.x, 1e-6);
            assertEquals(0, d.ftcPose.bearing, 1e-6);
            assertEquals(0, d.ftcPose.yaw, 1e-4);
            assertEquals(0, d.ftcPose.roll, 1e-4);
            assertTrue(d.ftcPose.y > 0, "ahead of the lens");
            assertEquals(-(30 + Math.toDegrees(Math.atan2(50 - 43.95, 13.6))), d.ftcPose.pitch, 1e-3,
                    "the camera tilts up 30°, the up CELL's face 24°");
        } finally {
            portal.close();
        }
    }

    @Test
    void outputUnitsAreHonoured() {
        Hive h = redHive();
        LabWebcam cam = new LabWebcam("Webcam 1", c920(), () -> facingAudienceCell(h, 0));
        AprilTagProcessor inches = new AprilTagProcessor.Builder().build();
        AprilTagProcessor cm = new AprilTagProcessor.Builder().setOutputUnits(DistanceUnit.CM, AngleUnit.RADIANS).build();
        VisionPortal portal = new VisionPortal.Builder().setCamera(cam).addProcessors(inches, cm).build();
        try {
            double rangeIn = inches.getDetections().get(0).ftcPose.range;
            double rangeCm = cm.getDetections().get(0).ftcPose.range;
            assertEquals(rangeIn * 2.54, rangeCm, 0.01);
        } finally {
            portal.close();
        }
    }

    @Test
    void tagsMissingFromTheLibraryComeBackAsSingleTagsWithoutAPose() {
        Hive h = redHive();
        LabWebcam cam = new LabWebcam("Webcam 1", c920(), () -> facingAudienceCell(h, 0));
        AprilTagLibrary empty = new AprilTagLibrary.Builder().build();
        AprilTagProcessor tags = new AprilTagProcessor.Builder().setTagLibrary(empty).build();
        VisionPortal portal = VisionPortal.easyCreateWithDefaults(cam, tags);
        try {
            List<AprilTagDetection> found = tags.getDetections();
            assertEquals(4, found.size());
            AprilTagSingleDetection d = assertInstanceOf(AprilTagSingleDetection.class, found.get(0));
            assertEquals(34, d.id);
            assertNull(d.metadata);
            assertNull(d.ftcPose);
            assertEquals(4, d.corners.length);
        } finally {
            portal.close();
        }
    }

    @Test
    void aStoppedOrClosedPortalSeesNothingNew() {
        Hive h = redHive();
        LabWebcam cam = new LabWebcam("Webcam 1", c920(), () -> facingAudienceCell(h, 0));
        AprilTagProcessor tags = AprilTagProcessor.easyCreateWithDefaults();
        VisionPortal portal = new VisionPortal.Builder().setCamera(cam).addProcessor(tags).setAutoStartStreamOnBuild(false).build();
        assertEquals(VisionPortal.CameraState.CAMERA_DEVICE_READY, portal.getCameraState());
        assertTrue(tags.getDetections().isEmpty(), "not streaming yet");
        portal.resumeStreaming();
        assertEquals(1, tags.getDetections().size());
        portal.close();
        assertEquals(VisionPortal.CameraState.CAMERA_DEVICE_CLOSED, portal.getCameraState());
        // the processor can go on another portal once this one is closed
        VisionPortal again = VisionPortal.easyCreateWithDefaults(cam, tags);
        again.close();
    }

    @Test
    void beforeTheRobotIsOnTheFieldThereIsNothingToSee() {
        LabWebcam cam = new LabWebcam("Webcam 1", c920(), () -> null);
        AprilTagProcessor tags = AprilTagProcessor.easyCreateWithDefaults();
        VisionPortal portal = VisionPortal.easyCreateWithDefaults(cam, tags);
        assertTrue(tags.getDetections().isEmpty());
        portal.close();
    }

    private static double dist(double[] a, double[] b) {
        return Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]));
    }
}
