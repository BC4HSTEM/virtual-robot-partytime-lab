# Robot profiles

A **robot profile** describes one real robot for the simulator: its drivetrain, its odometry, and every
motor and servo, under the **same hardware names** as TeamCode and the Driver Hub configuration.
The simulator builds the **Partytime Profile Bot** (mecanum) or the **Partytime Tank Bot** (tank) from it,
picked automatically from `drivetrain.type`, so the team's real code runs unchanged.
No Java is written per robot.

A season repo keeps one file per robot: `robot-profiles/<id>.json` (for example `mentors.json`, `green.json`, `orange.json`).

## Which robot runs

| How | Where |
|---|---|
| Default for a branch | `lab.defaultProfile=green` in `gradle.properties`. Each `bots/<bot>/main` sets its own robot. |
| One run only | `./gradlew :Simulation:run -Plab.profile=orange` |
| No profile at all (standalone lab) | the bundled example, which uses virtual_robot's own names |

The simulator window opens on the Profile Bot (or the Tank Bot, for a tank profile). The console prints which profile it loaded and every hardware name the robot offers:

```
Partytime lab: robot profile "Mentor Bot" (mentors)
Partytime lab: hardware names on this robot: [backLeft, backRight, ..., launcher, odo, pusher, windMill]
```

If `hardwareMap.get(...)` fails in your OpMode, compare its name with that list.

## Robot Workbench

The easiest way to edit a profile: pick **Robot Workbench** in Android Studio's run menu (or `./gradlew :Simulation:workbench`).

![Robot Workbench](assets/workbench.png)

- **Left:** the form. Pick motors by their real names; under the drivetrain motor you see what it means in numbers: simulator RPM, encoder ticks per turn and per inch, top speed.
- **Middle:** the robot, redrawn as you type. Each wheel shows its hardware name. The Pinpoint shows its X (forward) and Y (left) axes. The field you're editing lights up blue.
- **Right, Checks:** problems in plain words. **Save** stays off until there are none.
- **Right, Hardware names in TeamCode:** every name your robot code asks for. ✗ means this robot doesn't have it yet. Hover to see which files use it. A ✗ from another robot's OpMode (e.g. the starter bot's `left_drive`) is fine.
- **New robot…** copies the current robot under a new id, e.g. `yellow`.
- **Under the robot, Hubs & ports:** which port on the Control Hub and Expansion Hub each device is plugged into. See [Hubs and ports](#hubs-and-ports).

Saving writes `robot-profiles/<id>.json`. Commit it on your robot's branch like any other change, then run **Simulate Robot**.

## Example

```json
{
  "$schema": "../lab/profiles/robot-profile.schema.json",
  "id": "green",
  "name": "Green Bot",
  "color": "#3ddc97",
  "drivetrain": {
    "type": "mecanum",
    "motorType": "Gobilda192",
    "motors": { "frontLeft": "frontLeft", "frontRight": "frontRight", "backLeft": "backLeft", "backRight": "backRight" }
  },
  "localizer": { "type": "pinpoint", "name": "odo" },
  "mechanisms": [
    { "type": "flywheel", "name": "launcher", "motorType": "RevUltraPlanetaryOneToOne",
      "flywheel": { "gearRatio": 1, "wheelDiameterMm": 96, "wheelMassG": 150, "ballMassG": 75 } },
    { "type": "crservo", "name": "windMill" },
    { "type": "servo",   "name": "pusher" }
  ]
}
```

The `$schema` line makes Android Studio and VS Code autocomplete fields and flag mistakes while you type.

### Tank example

A tank (two-wheel differential) robot has two drive motors, `left` and `right`:

```json
{
  "$schema": "../lab/profiles/robot-profile.schema.json",
  "id": "yellow",
  "name": "Yellow Bot",
  "drivetrain": {
    "type": "tank",
    "motorType": "Gobilda192",
    "motors": { "left": "leftDrive", "right": "rightDrive" },
    "wheelDiameterIn": 4,
    "trackWidthIn": 16
  },
  "localizer": { "type": "driveEncoders" },
  "mechanisms": []
}
```

- A ready-made copy is bundled with the lab: `simulation/src/main/resources/lab/profiles/example-tank.json`.
- `wheelDiameterIn` (default 4) and `trackWidthIn` (left-to-right wheel distance, default 16) are optional.
- Hardware the simulator offers: your two motor names (also `left_motor` / `right_motor`), each with an
  encoder (`getCurrentPosition()`, `getVelocity()`), and `"imu"`: use it as `hardwareMap.get(IMU.class, "imu")`
  (`com.qualcomm.robotcore.hardware.IMU`), same as on mecanum.
- As on a real robot, positive power on a `FORWARD` motor drives the left wheel backward: reverse the left motor.
- `localizer` `driveEncoders`: your code works out the pose itself from the two drive encoders and the IMU
  heading; the simulator just provides them. A Pinpoint (`"pinpoint"`) works on a tank robot too.
- Mechanisms, game pieces, LEDs, turret and the HIVES work the same as on a mecanum robot.

## Fields

| Field | Meaning |
|---|---|
| `id` | Lowercase, matches the file name and the `bots/<id>/main` branch |
| `name`, `color` | Shown in the simulator: the chassis color and the first letter as a badge |
| `drivetrain.type` | `mecanum` or `tank` (X-drive and swerve come later) |
| `drivetrain.motorType` | Simulator motor model for the wheels (see below) |
| `drivetrain.motors` | Wheel position → hardware name. Mecanum: `frontLeft`, `frontRight`, `backLeft`, `backRight`. Tank: `left`, `right` |
| `drivetrain.wheelDiameterIn`, `drivetrain.trackWidthIn` | Tank only, optional: wheel diameter (default 4 in) and left-to-right wheel distance (default 16 in) |
| `localizer` | `{ "type": "pinpoint", "name": "odo" }`, `{ "type": "driveEncoders" }` (your code uses the drive encoders and IMU) or `{ "type": "none" }` |
| `batteryVolts` | Optional, default 12.5. Lower voltage means a lower top speed for every motor |
| `balls` | Optional: how game pieces move through the robot (intake and its wheels, feeder, gate, launcher, and the turret that aims it). See [Mechanisms: game pieces](mechanisms.md#game-pieces) |
| `otherDevices` | Optional: `[{ "name": "imu", "type": "ControlHubImuBHI260AP" }]`, devices on hub ports that aren't simulated. See [Hubs and ports](#hubs-and-ports) |
| `wiring` | Optional: hub ports, `{ "control": { "motor0": "frontLeft", ... }, "expansion": { ... } }`. See [Hubs and ports](#hubs-and-ports) |
| `mechanisms[]` | `motor` (needs `motorType`), `flywheel` (needs `motorType`, optional `flywheel` block, see [Mechanisms](mechanisms.md#flywheel)), `servo` (optional `rangeDegrees`, `secondsPer60Degrees`), `crservo` (optional `maxDegreesPerSecond`, default 360), `led` for a REV Blinkin (optional `led` block: `color1`, `color2`, `defaultPattern`, see [Mechanisms](mechanisms.md#leds-rev-blinkin)), `turret` (needs `motorType`, optional `turret` block: `gearRatio`, `minAngleDeg`, `maxAngleDeg`, `offsetXIn`, `offsetYIn`, `startAngleDeg`, see [Mechanisms](mechanisms.md#turret)), or `camera` for a USB webcam (optional `camera` block, see [Mechanisms](mechanisms.md#camera)) |

Simulator motor models: `Gobilda192` (goBILDA 19.2:1, 312 RPM, 537.6 ticks/rev), `Gobilda137`,
`Gobilda269` (goBILDA 26.9:1, 223 RPM, 751.8 ticks/rev), `Gobilda509` (goBILDA 50.9:1, 117 RPM, 1425.1 ticks/rev), `GobildaOneToOne` (goBILDA 1:1, 6000 RPM, 28 ticks/rev; also a Yellow Jacket swapped to a 1:1 gearbox),
`RevUltraPlanetaryOneToOne` (6000 RPM bare, 28 ticks/rev), `Neverest20`, `Neverest40`, `Neverest60`, `NeverestOrbital20`.

## Hubs and ports

The profile can also say which port each device is plugged into, the same way the Driver Hub
configuration does. It is saved in the profile, so the robot's hardware map lives on GitHub with
its code. When a wire comes loose or a hub is swapped, the team can see where everything goes.

![Hubs & ports in the Workbench](assets/workbench-hubs.png)

- In the Workbench, open the **Hubs & ports** tab under the robot. Each port lists the devices that
  fit it, then the TeamCode names this robot doesn't have yet. Type any other name, such as a sensor's.
- The robot drawing tags each device with its port: **CH** = Control Hub (blue), **EH** = Expansion Hub
  (purple), **EH2** = second Expansion Hub (teal), e.g. `CH M0`, `EH S2`, `CH I2C 1`.
- **A second Expansion Hub:** tick *This robot has a second Expansion Hub* in the tab. It is saved as
  `expansion2`. Before wiring it, change its address to **3** with the REV Hardware Client (both
  Expansion Hubs ship as address 2, and two hubs with the same address can't share the bus).
- Both hubs have the same ports: `motor0`-`motor3`, `servo0`-`servo5`, `i2c0`-`i2c3`, `digital0`-`digital7`,
  `analog0`-`analog3`. The Control Hub's built-in IMU is on I2C bus 0, usually named `imu`.
- A **webcam** has no hub port: it plugs into the Control Hub's USB port. Give its camera mechanism the
  webcam's `serialNumber` (from the Driver Hub) and the generated configuration file lists it too.

```json
"wiring": {
  "control":   { "motor0": "frontLeft", "motor1": "backLeft", "servo0": "pusher", "i2c0": "imu", "i2c1": "odo" },
  "expansion": { "motor0": "launcher", "digital0": "touch" }
}
```

### The robot uses the same map

Saving in the Workbench (or `./gradlew :Simulation:formatProfiles`) also writes the robot's Driver Hub
configuration, `TeamCode/src/main/res/xml/<id>.xml` (dashes become underscores: `mentors_green.xml`).
Files there ship inside the robot app, so the robot and GitHub can't disagree:

1. Commit the profile and the `.xml` together, then build and install the app (Run TeamCode).
2. On the Driver Hub: ⋮ > Configure Robot. The robot's configuration is in the list, marked read-only
   because it comes with the app. Activate it.
3. To change a port, change it in the Workbench, Save, commit, and install the app again. A read-only
   configuration can't be changed on the Driver Hub by accident.

**Check Robot Profiles** (and CI on every pull request) fails if the `.xml` doesn't match the profile,
for example after someone edited one but not the other.

Devices the simulator doesn't model (the IMU, color and distance sensors, touch sensors) still need a
port and a type for the Driver Hub. Type the name on its port, then pick the type under **Other
devices**; they are saved as `otherDevices` in the profile. The Control Hub's own IMU is
`ControlHubImuBHI260AP` on newer hubs and `LynxEmbeddedIMU` (BNO055) on older ones; Configure Robot on
the Driver Hub shows which one a hub has.

**Starting from a robot that is already configured:** copy its file off the Control Hub (it is
`/sdcard/FIRST/<configuration name>.xml`, e.g. `adb pull /sdcard/FIRST/robot.xml`), then use **Read a
Driver Hub file…** in the Hubs & ports tab. The Workbench fills in the ports and the other devices
and lists anything it skipped.

Reading a file: the hub at address 173 is the Control Hub, the lowest other address is the Expansion
Hub and the next is the second Expansion Hub. Not supported yet: webcams (listed by serial number,
not on a hub port) and a third Expansion Hub.

The checks catch the usual mistakes:
- a port that doesn't exist (`motor4`);
- a device on the wrong kind of port (a motor on a servo port);
- one device on two ports;
- a name on a port that is neither a mechanism nor listed in `otherDevices` with a type.

Devices with no port yet show as a reminder, not an error, so a robot can be wired a little at a time.
Wiring is optional: a profile without it works as before, and no `.xml` is written. The simulator
doesn't use ports, so TeamCode still finds devices by name.

## Checking profiles

- Android Studio: run **Check Robot Profiles**. From a terminal: `./gradlew :Simulation:validateProfiles`. `./gradlew :Simulation:formatProfiles` also rewrites files in the layout the Workbench saves.
- CI runs the same check on every pull request.
- Every problem is listed at once, in plain words, e.g. `hardware name "launcher" is used twice`.
- A broken profile opens the simulator with a dialog listing the problems instead of crashing.

## What is simulated today

| Part | Fidelity |
|---|---|
| Mecanum drive | upstream's physics model (mass, motor torque, friction), the one virtual_robot recommends for Pedro |
| Tank drive | two wheels: they roll at their motors' speed, the robot can't slide sideways, friction limits the push. Encoders count, the IMU turns |
| Pinpoint | reports the ideal robot pose. Pod offsets and directions are not modelled yet |
| Flywheels | physical model: spin-up, top speed, battery voltage, velocity control, shots. See [Mechanisms](mechanisms.md) |
| Servos | move at their spec-sheet speed; `getPosition()` returns the command, as on the robot |
| Game pieces | on the field, intake, feeder, gate, launch and flight. See [Mechanisms](mechanisms.md#game-pieces) |
| LEDs (REV Blinkin) | a ring on the robot: the pattern the code sets, or the Blinkin's idle pattern. See [Mechanisms](mechanisms.md#leds-rev-blinkin) |
| Turret | turns with its motor through its gearing, encoder counts like the robot's, stalls at its hard stops, drawn on the robot and aims the launcher. See [Mechanisms](mechanisms.md#turret) |
| Camera (USB webcam) | the hardware name works (`hardwareMap.get(WebcamName.class, ...)`), the mount is checked, a `VisionPortal` with an `AprilTagProcessor` sees the HIVE AprilTag clusters, and FTC Dashboard's camera view shows a drawing of what it sees. See [Mechanisms](mechanisms.md#apriltags-in-the-simulator) |
| HIVES and scoring | from `field/field.json`: HIVES you can shoot into and TIP, a match clock and the score. See [Mechanisms](mechanisms.md#hives-and-scoring) |
| Other mechanisms | generic: motors have encoders and velocity control, CR servos spin |

## Placing the robot

- **By hand:** left-click or drag to move the robot. **Right-click** (two-finger click on a trackpad) to turn it: its front, the dark bar, faces where you clicked. Do this before INIT.
- **Automatically, from the OpMode:** when an OpMode sets its start pose before START (Pedro: `follower.setPose(start)`), the simulator moves the robot there. The console says `placed robot at start pose x=86.1 in, y=133.5 in, heading=-90 deg`. TeleOps that don't set a pose leave the robot where you put it.
  - Pedro field coordinates: (0, 0) is the **bottom-left corner of the screen**, x goes right, y goes up, 144 inches square. Heading 0° faces right, 90° faces up.
  - After START, pose changes only correct the odometry. The robot doesn't jump.
  - A reset to (0, 0, 0) (Pinpoint `resetPosAndIMU`) means "count from here", so it doesn't move the robot.
  - Turn it off with `lab.startPose=off` in `gradle.properties`.
- **Robots without a Pinpoint:** see [Start pose without a Pinpoint](#start-pose-without-a-pinpoint).
- **Quick check without clicking:** `./gradlew :Simulation:run -Plab.autoInit="Blue Auto 1"` picks that OpMode and presses INIT.

## Start pose without a Pinpoint

Every profile robot (mecanum and tank) has one extra, simulator-only device: **`simStartPose`**, a Pinpoint
whose `setPosition(...)` before START puts the robot there on the field (same Pedro coordinates as above). It
only places the robot: it doesn't change what the robot's own Pinpoint (e.g. `odo`) reads. The real robot has
no such device, so ask for it in a way that gives `null` there:

```java
GoBildaPinpointDriver simStartPose;
try {
    simStartPose = hardwareMap.get(GoBildaPinpointDriver.class, "simStartPose");   // simulator only
} catch (RuntimeException e) {
    simStartPose = null;                                                          // real robot: not configured
}
if (simStartPose != null) simStartPose.setPosition(startPose);   // in init, before START
```

(Use `get` with `try`/`catch`, not `hardwareMap.tryGet(...)`: the simulator's `tryGet` is not public.)

## Known limits

- Upstream's own names (`front_left_motor`, `left_motor`, `pinpoint`, `imu`, `simStartPose`, ...) also exist on the profile robots. Don't reuse them for mechanisms.
- The robot list in the simulator shows both Partytime robots. The one that doesn't match the profile's `drivetrain.type` refuses to load; the simulator already picks the right one for you.
- OpModes written for a different robot (for example the starter bot's `left_drive`/`right_drive`) can't find their hardware and stop at init. That's expected.
