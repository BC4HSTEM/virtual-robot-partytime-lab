package org.bc4hstem.lab.vision;

import org.bc4hstem.lab.game.Hive;
import org.bc4hstem.lab.profile.RobotProfile;
import org.firstinspires.ftc.robotcore.external.hardware.camera.WebcamName;

import java.util.List;
import java.util.function.Supplier;

/**
 * The simulator's webcam: what {@code hardwareMap.get(WebcamName.class, "Webcam 1")} returns for a camera mechanism.
 * It knows its mount (from the robot profile) and asks the simulator where the robot is, so a
 * {@code VisionPortal} built on it can see the HIVE AprilTags.
 */
public class LabWebcam extends WebcamName {

    /** What the camera needs from the simulator at the moment a frame is taken. */
    public record Scene(double robotX, double robotY, double robotHeadingRad,
                        double turretDeg, double turretOffsetXIn, double turretOffsetYIn, List<Hive> hives) { }

    private final String name;
    private final RobotProfile.Camera mount;
    private final Supplier<Scene> scene;

    public LabWebcam(String name, RobotProfile.Camera mount, Supplier<Scene> scene) {
        this.name = name;
        this.mount = mount;
        this.scene = scene;
    }

    public String name() { return name; }

    public RobotProfile.Camera mount() { return mount; }

    /** The scene now, or null before the robot is on the field. */
    public Scene scene() { return scene.get(); }

    /** Where the lens is now, or null before the robot is on the field. */
    public SimCamera.Pose lensPose() {
        Scene s = scene.get();
        if (s == null) return null;
        return SimCamera.pose(s.robotX(), s.robotY(), s.robotHeadingRad(), mount, s.turretDeg(), s.turretOffsetXIn(), s.turretOffsetYIn());
    }

    @Override
    public boolean isWebcam() { return true; }

    @Override
    public String toString() { return "LabWebcam(" + name + ")"; }
}
