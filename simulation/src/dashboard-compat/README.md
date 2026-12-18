# Dashboard compatibility layer

FTC Dashboard and Panels are robot libraries: on the Control Hub they run inside the Robot
Controller app. The simulator runs them on your computer instead (see
`org.bc4hstem.lab.dashboards`), and these files are the few Android and SDK pieces they expect
to find there:

- `android.*`: where their web pages live (`AssetManager`, read from a folder the build unpacks),
  their on/off switch (`SharedPreferences`, in memory), and screen widgets they never show here.
  `Bitmap` is backed by a desktop image, so FTC Dashboard's camera view can send JPEG frames.
- `com.qualcomm.*`, `org.firstinspires.*`: the OpMode manager. When a dashboard presses INIT,
  START or STOP, the simulator window does the same thing (`SimOpModes`). `Continuation` and
  `ContinuationResult` run their code right away (there are no handler threads on the desktop).
- `dev.frozenmilk.*`: the Sloth class scanner Panels plugins use on the robot. Here the lab does
  the scan and calls the plugins directly, so these are empty shapes.
- `android/content/Context.java` and `android/util/Log.java` replace virtual_robot's own copies
  (same methods, plus a few). The build excludes the upstream files; virtual_robot itself is unchanged.

Rules: match the real API exactly (the libraries are compiled against it), keep each class as
small as the libraries need, and say in its comment what it does differently on the desktop.
