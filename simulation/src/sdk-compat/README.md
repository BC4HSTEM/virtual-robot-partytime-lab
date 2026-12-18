# SDK compatibility layer

Small stand-ins for FTC SDK classes that virtual_robot does not provide, so real robot code compiles
in the simulator **without edits**. Each file copies the real SDK's public API (names and types) and
explains in its Javadoc what does or doesn't work in simulation.

Rules:
- Only add what real TeamCode actually uses. A failing `:Simulation:compileJava` shows what's missing.
- Never change virtual_robot itself (third_party/). Add the class here instead.
- If a class can't be faithfully stood in, exclude the robot file in the season's `lab-config.gradle`
  with a reason.

## What's here

- `org/firstinspires/ftc/vision/`: the SDK 12 vision API. `VisionPortal` and `apriltag/AprilTagProcessor` keep the
  real public API but are built on the simulator's webcam (`org.bc4hstem.lab.vision`), so the AprilTag processor
  reports the HIVE tag clusters from where the robot is. The tag library, metadata, pose and detection classes are
  copied unchanged from the SDK. These replace virtual_robot's stubs (listed in `simulation/build.gradle`).
- `robotcore/external/stream/CameraStreamSource`: the SDK's interface (virtual_robot has an empty class), so a
  `VisionPortal` can stream to FTC Dashboard. The drawing comes from `org.bc4hstem.lab.vision.SimCameraView`.
- `android/util/Size`, `navigation/Position`, `navigation/Pose3D`, `hardware/camera/BuiltinCameraDirection` and
  `hardware/camera/controls/CameraControl`: what the vision API needs from the SDK and Android.
- `BlocksOpModeCompanion`: see its Javadoc.
