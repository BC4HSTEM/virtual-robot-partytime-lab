package org.bc4hstem.lab.vision;

import android.graphics.Bitmap;
import org.bc4hstem.lab.balls.FieldSetup;
import org.bc4hstem.lab.game.Alliance;
import org.bc4hstem.lab.game.Hive;
import org.bc4hstem.lab.profile.RobotProfile;
import org.firstinspires.ftc.robotcore.external.function.Consumer;
import org.firstinspires.ftc.robotcore.external.function.Continuation;
import org.firstinspires.ftc.vision.VisionPortal;
import org.firstinspires.ftc.vision.apriltag.AprilTagProcessor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/** The picture of what the simulated webcam sees: FTC Dashboard's camera view and saved frames. */
class SimCameraViewTest {

    private static Hive redHive() {
        return new Hive(Alliance.RED, new FieldSetup.Hives(), new FieldSetup.Hives().red);
    }

    private static RobotProfile.Camera c920() {
        RobotProfile.Camera c = new RobotProfile.Camera();
        c.heightIn = 10;
        c.pitchDeg = 30;
        c.fovDeg = 70;
        return c;
    }

    /** 60 in in front of red's audience CELL, facing it. */
    private static LabWebcam webcam(Hive h) {
        double[] cell = h.cellCenter(-1);
        LabWebcam.Scene s = new LabWebcam.Scene(cell[0], cell[1] - 60, Math.PI / 2, 0, 0, 0, List.of(h));
        return new LabWebcam("Webcam 1", c920(), () -> s);
    }

    private static int count(BufferedImage img, int rgb) {
        int n = 0;
        for (int y = 0; y < img.getHeight(); y++) for (int x = 0; x < img.getWidth(); x++) if ((img.getRGB(x, y) & 0xFFFFFF) == rgb) n++;
        return n;
    }

    @Test
    void thePictureShowsTheTagsAndOutlinesTheOnesDetected() throws Exception {
        Hive h = redHive();
        LabWebcam cam = webcam(h);
        SimCamera.Intrinsics k = SimCamera.Intrinsics.fromFov(70, 640, 480);
        BufferedImage plain = SimCameraView.render(cam.lensPose(), k, List.of(h), false, null);
        BufferedImage marked = SimCameraView.render(cam.lensPose(), k, List.of(h), true, null);
        assertEquals(640, plain.getWidth());
        assertEquals(480, plain.getHeight());
        assertTrue(count(plain, 0xFFFFFF) > 200 && count(plain, 0x000000) > 200, "black and white tag squares");
        assertEquals(0, count(plain, 0x39FF6A), "no outlines without annotations");
        assertTrue(count(marked, 0x39FF6A) > 100, "green outlines on the detected tags");
        File out = new File(String.valueOf(System.getenv("LAB_TEST_PICTURES")), "camera-view.png");
        if (out.getParentFile() != null && out.getParentFile().isDirectory()) {
            ImageIO.write(marked, "png", out);
            RobotProfile.Camera level = c920();
            level.pitchDeg = 0;
            double[] cell = h.cellCenter(-1);
            SimCamera.Pose far = SimCamera.pose(cell[0] - 20, cell[1] - 50, Math.PI / 2 - 0.3, level, 0, 0, 0);
            ImageIO.write(SimCameraView.render(far, k, List.of(h), true, "Webcam 1 · simulated"), "png", new File(out.getParentFile(), "camera-view-level.png"));
        }
    }

    @Test
    void aVisionPortalStreamsToFtcDashboardAndSavesFrames(@TempDir Path dir) throws Exception {
        System.setProperty("lab.snapshotsDir", dir.toString());
        try {
            Hive h = redHive();
            AprilTagProcessor tags = AprilTagProcessor.easyCreateWithDefaults();
            VisionPortal portal = new VisionPortal.Builder().setCamera(webcam(h)).addProcessor(tags).build();
            AtomicReference<Bitmap> got = new AtomicReference<>();
            portal.getFrameBitmap(Continuation.createTrivial((Consumer<Bitmap>) got::set));
            assertNotNull(got.get());
            assertEquals(640, got.get().getWidth());
            ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
            assertTrue(got.get().compress(Bitmap.CompressFormat.JPEG, 50, jpeg));
            byte[] b = jpeg.toByteArray();
            assertEquals((byte) 0xFF, b[0]);
            assertEquals((byte) 0xD8, b[1], "a JPEG, as FTC Dashboard sends");

            portal.saveNextFrameRaw("hive check");
            File saved = dir.resolve("VisionPortal-hive check.png").toFile();
            assertTrue(saved.isFile());
            BufferedImage raw = ImageIO.read(saved);
            assertEquals(0, count(raw, 0x39FF6A), "a raw frame has no outlines");
            portal.close();
        } finally {
            System.clearProperty("lab.snapshotsDir");
        }
    }
}
