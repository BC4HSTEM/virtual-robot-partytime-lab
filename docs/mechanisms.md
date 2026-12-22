# Mechanisms

The simulator stands in for your robot's mechanisms so the same TeamCode runs on the desktop and on the robot. Each mechanism gets a physics model in plain Java, tested on its own. The Workbench draws a live plot of each one, so you can see what a change does before you build it.

| Mechanism | Status |
|---|---|
| Launcher flywheel | ✅ physical model: spin-up, top speed, battery, shots |
| Pusher and other servos | ✅ take time to move, like real servos |
| Game pieces | ✅ on the field, picked up by the intake, fed by the feeder through the gate, launched and flying |
| Feeder / windmill (CR servo) | ✅ feeds one piece per slot, drawn as a turning windmill with the pieces it holds. Spins at a fixed top speed (no load model yet) |
| Intake | ✅ picks up a piece that touches it. Motor load and jams come later |
| LEDs (REV Blinkin) | ✅ a ring on the robot shows the pattern your code sets, or the Blinkin's idle pattern when none is set |
| Turret | ✅ a motor turns it through its gearing; the encoder counts like the real one; hard stops stall the motor. Drawn on the robot, and it aims the launcher |
| HIVES and scoring | ✅ red and blue HIVES on the field; a launched piece that drops into the upward CELL stays there; enough pieces TIP the HIVE. Match clock (AUTO 0:30, TELEOP 2:00) and score: TIPS, pieces in CELLS, LEAVE, PARK. FLOWERS and GARDENS come later. Two numbers are assumptions (see [HIVES](#hives-and-scoring)) |

## Flywheel

![Robot Workbench with the flywheel plot](assets/workbench-flywheel.png)

### Turning it on

In the robot's profile, give the launcher the type `flywheel` instead of `motor`, and describe the wheel:

```json
{ "type": "flywheel", "name": "launcher", "motorType": "RevUltraPlanetaryOneToOne",
  "flywheel": { "gearRatio": 1, "wheelDiameterMm": 96, "wheelMassG": 150, "ballMassG": 75 } }
```

You can also do this in the Workbench. Pick **flywheel** in the mechanism's type box, and the wheel fields appear.

| Field | Meaning | How to measure it |
|---|---|---|
| `motorType` | The motor | Today: `RevUltraPlanetaryOneToOne` (6000 RPM bare), `Gobilda192`, `Gobilda137`, `Gobilda269` (223 RPM), `Gobilda509` (117 RPM), `GobildaOneToOne` (6000 RPM). A Yellow Jacket whose gearbox was swapped to 1:1 is `GobildaOneToOne` |
| `gearRatio` | Motor turns per wheel turn | 1 = wheel on the motor shaft. 0.5 = geared up, so the wheel spins twice as fast |
| `wheelDiameterMm` | Wheel diameter | Calipers |
| `wheelMassG` | Everything that spins with the wheel: wheels, hubs, shaft, added weight | Kitchen scale, before you assemble |
| `ballMassG` | One game piece | Kitchen scale |
| `batteryVolts` (top of the profile) | Battery voltage | Driver Hub shows it. Default 12.5 |

Your code doesn't change. `hardwareMap.get(DcMotorEx.class, "launcher")`, `setVelocity()`, `getVelocity()` and `getCurrent()` behave as they do on the robot.

### What the model does

| Real-robot effect | In the simulator |
|---|---|
| The wheel takes time to spin up | The motor's torque has to speed up the wheel's inertia. A heavier or bigger wheel is slower |
| There is a top speed | Set by the motor and the battery. **A target above it is never reached**, and code that waits for it waits forever |
| A low battery shoots short | Lower volts means lower top speed and slower spin-up |
| `setVelocity()` holds the speed | Velocity control: feedforward plus PI, like the hub's. The numbers are the lab's own and are not the hub firmware's units |
| BRAKE vs FLOAT | At power 0, BRAKE shorts the motor and it slows fast; FLOAT coasts |
| A shot slows the wheel | The ball takes energy, so speed dips and velocity control brings it back |
| Current draw | `getCurrent()` reports amps. The peak is at the start of spin-up |

The model uses the motor maker's spec sheet: free speed, stall torque, stall current and free current, all at 12 V. It works with the standard DC motor equations. The code is in [`FlywheelModel`](../simulation/src/main/java/org/bc4hstem/lab/mechanisms/flywheel/FlywheelModel.java), and [`FlywheelModelTest`](../simulation/src/test/java/org/bc4hstem/lab/mechanisms/flywheel/FlywheelModelTest.java) checks each effect above.

### Where to see it

- **Workbench.** The plot under the robot drawing runs the model for 3 seconds: spin-up to the target you type, then one shot at 2 s. The text under it gives spin-up time, how far a shot drops the speed, how long it takes to recover, the ball's exit speed, top speed and peak current. Change the wheel mass, gearing or battery and watch the plot change.
- **Simulator console:**
  ```
  Partytime lab: launcher is a flywheel: top speed about 2922 ticks/s on 12.5 V, spin-up time constant 1.12 s
  Partytime lab: launcher reached 1150 ticks/s in 0.66 s
  Partytime lab: launcher can't reach 3200 ticks/s: its top speed on a 12.5 V battery is about 2922. Code waiting for that speed will wait forever.
  ```
- **FTC Dashboard Graph view.** Every telemetry packet from your code also carries `sim launcher ticks/s`, `sim launcher target`, `sim launcher power` and `sim launcher amps`. Lines that start with `sim ` come from the simulator, not your robot code.

### Try this

1. Set the target to 1150 and note the spin-up time. Double `wheelMassG`. Spin-up gets slower and the shot dip gets smaller. Which matters more for your autonomous?
2. Set the battery to 11.5 V. How much does top speed drop?
3. Try `gearRatio` 0.5. Top speed doubles, but what happens to spin-up?

### Limits (for now)

- Ball exit speed is an estimate: half the rim speed, typical for one wheel and a hood.
- Not modeled: battery sag under load, the hub's speed-measurement window, two-motor launchers.

## Servos (the pusher)

On a real robot, `servo.setPosition(0.86)` starts a move that takes time. `getPosition()` returns 0.86 straight away, because it reports what you *asked for*, not where the servo is. The simulator now works the same way. Each servo moves at its spec-sheet speed, so code that moves a servo and immediately relies on it will misbehave in the simulator too, just as on the robot.

| Field (on a `servo` mechanism) | Meaning | Default |
|---|---|---|
| `rangeDegrees` | Degrees between position 0 and 1 | 270 (REV Smart Servo). goBILDA 2000 series: 300 |
| `secondsPer60Degrees` | Spec-sheet speed | 0.14 |

The Workbench shows how long a full 0 → 1 sweep takes (0.63 s with the defaults).

## LEDs (REV Blinkin)

![LED ring before INIT (idle orange/green waves), after setPattern(LIGHT_CHASE_RED), and after setPattern(LIGHT_CHASE_BLUE)](assets/sim-leds.png)

A REV Blinkin LED Driver plugs into a servo port. Robot code picks one of its 100 patterns:

```java
RevBlinkinLedDriver leds = hardwareMap.get(RevBlinkinLedDriver.class, "leds");
leds.setPattern(RevBlinkinLedDriver.BlinkinPattern.LIGHT_CHASE_RED);
```

The Blinkin also has settings of its own, made with its buttons and knobs: **Color 1**, **Color 2**, and a **default pattern** it plays whenever it gets no signal. A robot sends no signal when no OpMode is running: at power-on, before INIT, and after STOP. So that idle look is set on the Blinkin, not in code.

The simulator works the same way. The robot gets a ring of LEDs:

- **No OpMode has set a pattern** (before INIT, after STOP, or before your code calls `setPattern`): the ring shows the idle pattern from the profile.
- **After `setPattern(...)`**: the ring shows that pattern until another is set or the OpMode stops.

| Field (in the `led` block of an `led` mechanism) | Meaning | Default |
|---|---|---|
| `color1` | The Blinkin's Color 1. Used by `CP1_` and `CP1_2_` patterns | `#ff8a3d` (orange) |
| `color2` | The Blinkin's Color 2. Used by `CP2_` and `CP1_2_` patterns | `#3ddc97` (green) |
| `defaultPattern` | What it shows when no OpMode is running: a `BlinkinPattern` name | `CP1_2_COLOR_WAVES` |

```json
{ "type": "led", "name": "leds",
  "led": { "color1": "#ff8a3d", "color2": "#3ddc97", "defaultPattern": "CP1_2_COLOR_WAVES" } }
```

Copy these from the real Blinkin so the simulator matches the robot. Each pattern has the right colors and the right kind of movement (chase, scanner, breath, waves, sparkle), but the speeds are close, not exact.

## Turret

![Turret at INIT (straight ahead), turned 60° left by a PD loop with the flywheel at speed, and pushed into its clockwise hard stop at -150°](assets/sim-turret.png)

A turret is a motor that turns the launcher left and right. Robot code drives it with `setPower` and reads where it is with `getCurrentPosition()`, the way the season's `Turret.java` does:

```java
DcMotorEx turretMotor = hardwareMap.get(DcMotorEx.class, "turretMotor");
turretMotor.setDirection(DcMotorSimple.Direction.FORWARD);
turretMotor.setMode(DcMotor.RunMode.STOP_AND_RESET_ENCODER);
turretMotor.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
turretMotor.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
...
double currentTurretDeg = turretMotor.getCurrentPosition() / TICKS_PER_DEGREE;
turretMotor.setPower(Range.clip(error * kP + derivative * kD, -0.8, 0.8));
```

Give the mechanism the type `turret`, a `motorType`, and a `turret` block:

```json
{ "type": "turret", "name": "turretMotor", "motorType": "Gobilda192",
  "turret": { "gearRatio": 4, "minAngleDeg": -180, "maxAngleDeg": 180, "offsetXIn": -3.5, "offsetYIn": 0 } }
```

| Field | Meaning | Default |
|---|---|---|
| `motorType` | The motor. `Gobilda192` is the goBILDA 312 RPM (19.2:1) | needed |
| `gearRatio` (in the `turret` block) | Motor turns per turret turn. 4 = the motor turns 4 times for one turret turn | 4 |
| `minAngleDeg`, `maxAngleDeg` | **Hard stops**: where the turret physically can't turn any further, right (clockwise) and left (counter-clockwise) | -180, 180 |
| `offsetXIn`, `offsetYIn` | Where the turret's pivot is, inches from the robot's center: X forward, Y left. Same as `TURRET_OFFSET_X/Y` in the code | 0, 0 |
| `startAngleDeg` | Where it points at the start and after STOP | 0 (straight ahead) |

### Angles and encoder ticks

Angles are seen from above. **0° is straight ahead, and counter-clockwise (to the robot's left) is positive**, the same way Pedro measures headings and the same as the angle robot code gets from `Math.atan2`. Positive power with direction FORWARD turns the turret left, and `getCurrentPosition()` counts up.

How far the turret has turned is the motor's turn divided by the gear ratio:

```
ticks per turret degree = motor ticks per turn × gearRatio ÷ 360
                        = 537.7 × 4 ÷ 360 = 5.97        (goBILDA 312 RPM, 4:1)
turret angle            = start angle + getCurrentPosition() ÷ ticks per turret degree
```

That's the code's `TICKS_PER_DEGREE`. The Workbench shows the number for your settings, and the simulator prints it at startup:
```
Partytime lab: turretMotor is a turret: 537.6 ticks/rev × 4 gear ratio ÷ 360 = 5.973 ticks per turret degree; hard stops -180° and 180°, starts at 0°
```
(The simulator's goBILDA 312 RPM model counts 537.6 ticks per turn, the robot code says 537.7. That's 0.02%, well under a degree over a full turret turn.)

### What the simulator does

| On the robot | In the simulator |
|---|---|
| `STOP_AND_RESET_ENCODER` zeroes the count where the turret is now | the same. The turret doesn't move, only the count starts again from 0 |
| `RUN_WITHOUT_ENCODER` + `setPower` turns it | the same. At full power a goBILDA 312 RPM on 4:1 turns about 420° per second |
| A hard stop stops it, and the motor stalls | the turret stops at `minAngleDeg` / `maxAngleDeg`. The encoder stops counting, the barrel turns red, and the console says so once |
| Soft limits in the code (e.g. ±135°) | up to your code, as on the robot. Keep them inside the hard stops |

The robot drawing shows the turret at its pivot: a disc and a barrel that turn with it. The barrel is grey when still, orange while turning and red against a hard stop. The dashed arc shows how far it can turn.

**After STOP** the turret goes back to `startAngleDeg`, as if someone turned it back by hand before the next match. On the real robot, check that it points straight ahead before INIT: the code zeroes the encoder wherever the turret is.

FTC Dashboard graphs also get `sim turretMotor deg`, the turret's real angle. Compare it with the angle your code thinks it has.

### Aiming the launcher

In the profile's `"balls"` section, `"turret": "turretMotor"` says the turret carries the launcher. Pieces then leave from the turret's pivot, the way it points, instead of out of `launchSide`. The launcher wheel is drawn on the turret, and the dashed aim line starts at the barrel's tip. Leave `turret` out and nothing changes.

### Try this

1. Run an OpMode that aims at the hive and drive around. Does the barrel keep pointing at it?
2. Change the code's soft limit from ±135° to ±200°. What happens when the target is behind the robot?
3. Set `gearRatio` to 5 in the profile but leave the code at 4. Where does the turret really point when the code thinks it is at 90°?

### Limits (for now)

- The turret has no weight: it reaches full speed at once and stops at once. Real turrets overshoot a little, so a PD loop tuned in the simulator may need a bigger kD on the robot.
- The hard stops don't bounce, and a stalled motor draws no current in the simulator.
- Only the first turret on a robot is drawn.

## Camera

A `camera` mechanism is a USB webcam. It plugs into the Control Hub's USB port, so it has no hub
port in the wiring. Measure its mount on the real robot:

```json
{ "type": "camera", "name": "Webcam 1",
  "camera": { "model": "Logitech C270", "serialNumber": "984806E0", "turret": null,
              "offsetXIn": 7, "offsetYIn": 0, "heightIn": 10, "headingDeg": 0, "pitchDeg": -10,
              "fovDeg": 60, "widthPx": 640, "heightPx": 480 } }
```

| Setting | Meaning (default) |
|---|---|
| `model` | what it is, shown on the Workbench ("USB webcam") |
| `serialNumber` | from the Driver Hub configuration. The generated configuration file lists the webcam only when it is set; reading a Driver Hub file fills it in |
| `turret` | the turret it is mounted on, so it turns with it (none). On a turret, the offsets and heading are measured from the turret's pivot and its 0 |
| `offsetXIn`, `offsetYIn` | lens position, inches: + forward, + left of the robot's center (0, 0) |
| `heightIn` | lens height above the floor, inches (8) |
| `headingDeg` | which way it looks: 0 ahead, 90 left, 180 backwards (0) |
| `pitchDeg` | tilt: + up, - down (0) |
| `fovDeg` | horizontal field of view from the spec sheet: Logitech C270 about 60, C920 about 70 (60) |
| `widthPx`, `heightPx` | the image size the code asks for (640 x 480) |

The Workbench draws the camera where its lens is, with the cone it sees (its field of view) and a
tag with its height and tilt. On a turret it turns with the turret's start angle. Click its row in
the mechanism list to light it up.

![A camera on the Workbench](assets/workbench-camera.png)

In BIOBUZZ the AprilTags are on the HIVES. Each group of tags (a *cluster*) reports the centre of a
CELL opening, so they are good for aiming. They move with the HIVE, so they can't tell the robot
where it is on the field.

### AprilTags in the simulator

Robot code that uses the FTC SDK 12 vision classes runs unchanged. The simulator works out what the webcam would
see from where the robot, its camera and the HIVES are, and the `AprilTagProcessor` returns the same detections the
robot would get:

```java
WebcamName webcam = hardwareMap.get(WebcamName.class, "Webcam 1");
AprilTagProcessor tags = new AprilTagProcessor.Builder().build();   // BIOBUZZ library by default
VisionPortal portal = VisionPortal.easyCreateWithDefaults(webcam, tags);

for (AprilTagDetection d : tags.getDetections()) {
    if (d instanceof AprilTagClusterDetection c) {
        telemetry.addData(c.metadata.name, "%.0f in away, %.0f° to turn (%d%% of the tags)",
                c.ftcPose.range, c.ftcPose.bearing, c.percentClusterFound);
    }
}
```

What it models:

- **Where the tags are.** Four 3.25 in tags under each CELL, on the CELL's outer end, exactly as the SDK's tag
  library lists them: RED SCORING 30–33, RED AUDIENCE 34–37, BLUE AUDIENCE 38–41, BLUE SCORING 42–45. The cluster's
  origin is the centre of the CELL opening, so `ftcPose` points at the opening. They tilt with the HIVE: the up CELL's
  face leans back about 24°, and when the HIVE TIPS the clusters move.
- **What the webcam sees.** A pinhole lens with the profile's `fovDeg`, `widthPx` and `heightPx` (or the size given
  to `setCameraResolution`). A tag counts when all of it is in the picture, it faces the camera (less than 70° off
  square) and each side is at least 12 pixels long. With a C920 (70°, 640 × 480) that is up to about 10 ft away.
- **The detections.** One `AprilTagClusterDetection` per cluster with at least one tag in view, with
  `percentClusterFound`, `ftcPose` (x, y, z, yaw, pitch, roll, range, bearing, elevation) and `rawPose`, in the
  units set with `setOutputUnits`. A tag missing from the processor's tag library comes back as an
  `AprilTagSingleDetection` without a pose, as on the robot. About 30 frames a second; `getFreshDetections()` returns
  null until a new frame.
- **Streaming.** `stopStreaming()`, `resumeStreaming()`, `setProcessorEnabled()` and `close()` work.

Not modelled: noise and motion blur (poses are exact), robots or game pieces blocking the view, camera controls
(exposure, gain, focus), phone cameras, and OpenCV processors other than AprilTags (they are accepted and get no
frames). As on the robot, `robotPose` isn't a field position: BIOBUZZ tags move with the HIVES.

Check on the real field: which end of each HIVE faces the audience (`audienceCell` in `field/field.json`, default -1:
the CELL toward smaller y) and whether the CELL openings line up with the pivot (the down CELL is placed as far below
the pivot as the up CELL is above it).

### The camera view in FTC Dashboard

![FTC Dashboard's camera view in the simulator: the red AUDIENCE tags, outlined](assets/sim-camera-view.png)

As on the robot, a `VisionPortal` can stream to FTC Dashboard's **Camera** view
(http://localhost:8080/dash while the simulator runs):

```java
FtcDashboard.getInstance().startCameraStream(portal, 0);   // 0: as fast as it can (the simulator draws up to 15 a second)
```

The simulator draws what the webcam sees: the tiles, each HIVE and its tag panels. The tags the processor detects
get a green outline and their ID, like the robot's live view (`portal.stopLiveView()` hides them). It is a sketch,
not a photo: the tags are look-alikes (the detections come from the geometry, not from reading the picture) and
there are no robots, walls or game pieces. It is still the quickest way to see whether the camera is pointing where
you think it is.

### Saving a picture for the notebook

```java
portal.saveNextFrameRaw("hive-check");   // VisionPortal-hive-check.png, without the outlines
```

On the robot the picture goes to the Control Hub's `/sdcard`. In the simulator it goes to **Pictures/Partytime lab**
in your home folder (choose another folder with `-Plab.snapshotsDir=<folder>`). To put one in the notebook, open
ShopTalk, make a note and add the picture with **Library**. A mentor approves each picture before it goes on the
team website or into the Canva notebook.

### Limits (for now)

- A Limelight isn't supported yet.

## Game pieces

![Simulator with pollen on the field and two in the air](assets/sim-balls.png)

Pieces live in two files:

- **`field/field.json`** in the season repo: what a piece is, and where pieces start. It's the same for every robot. Positions are Pedro inches.
  ```json
  { "$schema": "../lab/profiles/field.schema.json",
    "game": "BioBuzz 2026-2027", "ballName": "pollen", "ballDiameterIn": 5, "ballMassG": 75, "ballColor": "#f6c945",
    "balls": [ { "x": 18, "y": 36 }, { "x": 23.5, "y": 36 } ] }
  ```
- **The robot's profile, `"balls"` section**: how pieces move through *this* robot. Edit it in the Workbench under **Game pieces**.

![Workbench game pieces section](assets/workbench-balls.png)

![Workbench drawing with the launcher and intake](assets/workbench-balls-diagram.png)

| Field | Meaning | Default |
|---|---|---|
| `capacity`, `preload` | Most pieces it holds; pieces loaded at every INIT | 4, 4 |
| `intake`, `intakeSide`, `intakeWidthIn` | Motor that picks pieces up (positive power = in, negative spits one out), which side, how wide | `intake`, front, 12 |
| `intakeWheels` | CR servo wheels at the two ends of the intake, `{ "left": "...", "right": "..." }`, drawn so you can check their direction. See [Intake wheels](#intake-wheels) | none |
| `feeder`, `degreesPerBall` | CR servo or motor that moves pieces to the launcher; one piece per this many degrees turned forward (360 ÷ slots) | `windMill`, 90 |
| `gate`, `gateOpenAbove` / `gateOpenBelow` | Servo that must be open, using its *real* (lagging) position. Leave `gate` out (or `null`) for no gate: pieces go straight to the launcher | no gate; above 0.5 |
| `launcher`, `launchSide`, `launchAngleDeg`, `launchHeightIn` | Flywheel that launches; which side; hood angle; height pieces leave from | `launcher`, front, 45°, 12 in |
| `turret` | A `turret` mechanism that aims the launcher: pieces leave from its pivot, the way it points, instead of out of `launchSide`. See [Turret](#turret) | none |

**Seeing the parts.** The simulator draws the game-piece parts on top of the robot:

| Drawing | Meaning |
|---|---|
| Wheel on the launch side (or on the turret) | the launcher: grey stopped, orange spinning, green at its target speed |
| Dashed line and ring | where a shot would land right now, at the wheel's current speed and the robot's motion |
| Bar on the intake side | the intake roller: dark off, green pulling in, red spitting out |
| Small spoked wheels at the ends of the bar | the intake wheels, turning with their CR servos: green pulling in, red pushing out, grey stopped |
| Dot next to the launcher | the gate (pusher): green open, red closed |
| Windmill in the middle | the feeder: one spoke per slot, turning as the CR servo turns. Grey stopped, green feeding, red running backwards. The pieces in it move toward the launcher as it feeds |
| `pollen 3/4` above the robot | how many it holds |

The Workbench drawing shows the launcher and intake on their sides too.

What happens in the simulator:

1. **INIT** puts every piece back at its start spot and loads `preload` pieces into the robot. The label above the robot shows how many it holds, e.g. `pollen 4/4`.
2. **Driving** pushes pieces around; they're physics bodies.
3. **Intake** power above 0.2 picks up a piece touching the intake side, if there's room. Negative power spits one out every 0.4 s.
4. **Feeder**: every `degreesPerBall` it turns forward, one piece goes to the launcher, if the gate is open. With the gate shut the next piece waits, and the console says so once.

   ![Windmill: stopped with 4 pieces; turning with the gate shut, so the pieces wait; feeding with the gate open, one piece in the air](assets/sim-feeder.png)

   The windmill's spokes always turn with the CR servo. The pieces are drawn where the model has them. With the gate shut, the next piece waits at the gate while the spokes keep turning: that turning does nothing, which is why nothing shoots. Red spokes mean the feeder is running backwards, often a CR servo that needs `setDirection(REVERSE)`.
5. **Launch**: the piece takes energy from the flywheel (the speed dip you see in the plot) and leaves at the flywheel's exit speed. It carries the robot's own motion too.
6. **Flight**: gravity and air drag. A piece in the air is drawn bigger the higher it is, over its shadow. When it lands it's a field piece again.

The console tells the story:
```
Partytime lab: 18 pollen on the field, robot holds up to 4 and starts with 4
Partytime lab: launcher shot: 1151 → 888 ticks/s (-23%), ball leaves at about 4.8 m/s
Partytime lab: launcher back to 1150 ticks/s 0.24 s after the shot
Partytime lab: pollen landed at (86, 32) Pedro in: 90 in away, 0.73 s in the air, highest 33 in
```
FTC Dashboard graphs also get `sim pollen held` and `sim pollen shots`.

The Workbench flywheel plot also says how far a shot flies at the target speed, using the robot's launch angle and height.

### Intake wheels

Many intakes have two small wheels, one on each side of the opening, each on its own CR servo. They face each
other, so to pull a piece in they must turn opposite ways. Give the same power to both and the right one needs
`setDirection(REVERSE)`. Forget it, or reverse the wrong one, and the wheels fight: the piece just spins.

Name the two servos in the profile's `"balls"` section, or pick them under **Wheel L** and **Wheel R** in the Workbench:

```json
"intakeWheels": { "left": "left_intake_servo", "right": "right_intake_servo" }
```

Left and right are the robot's own, also for an intake on the back. For an intake on the left or right side,
"left" is the end nearer the front.

The Workbench drawing shows both wheels at the ends of the intake bar, with their names and ports. The white
arrow on each wheel's inner side shows the way that side must move to pull a piece in.

The simulator draws each wheel at its end of the intake, turning the way it would on the robot, seen from above.
**Green** means it pulls pieces in, **red** means it pushes them out, **grey** means stopped. If the wheels fight,
or both push out while the intake motor pulls in, the console names the wheel to check:

```
Partytime lab: the intake wheels fight: left_intake_servo pulls in but right_intake_servo pushes out, so a piece would just spin. ...
```

FTC Dashboard graphs also get one line per wheel: 1 pulling in, -1 pushing out, 0 stopped.

- **Mirror mount assumed.** The simulator can't see how your servos are bolted on. It assumes the usual mirror
  mount: the left wheel pulls in turning forward, the right one turning backward. If your robot is built another
  way, trust the real robot.
- **`setDirection` counts.** These two wheels turn with `setDirection` applied, the way the real SDK does it.
- **Only for drawing.** Picking pieces up still follows the intake motor (`intake`). The wheels don't change it.

### Try this

1. Blue Auto 1 feeds a piece every 0.25 s (the windmill turns 90° in a quarter second). The flywheel needs 0.24 s to recover, so each shot leaves a little slow. What happens if you set the windmill's `onPower` to 0.5 in FTC Dashboard?
2. In TeleOp, press D-pad down (pusher down = gate shut) and turn the feeder on. Nothing shoots. Press D-pad up and watch how long the servo takes before the first piece goes.
3. Change `launchAngleDeg` in the Workbench and watch the "lands about … in away" line.

### Limits (for now)

- **Practice layout.** The season's `field/field.json` doesn't have the official BioBuzz positions yet. Put the real ones in from the game manual.
- Only one kind of piece: POLLEN. NECTAR exists only as the 3 pieces each upward CELL starts with. See [HIVES and scoring](#hives-and-scoring) for the goals.
- Pieces fly over walls and robots, and land as field pieces only inside the field.
- The intake doesn't slow down under load and never jams.

## HIVES and scoring

![Left: the red HIVE's upward CELL holds 5 of 6 and the aim ring is green: this shot drops in. Right: the sixth piece TIPPED it: +20 AUTO points, the other CELL is up and empty, and the POLLEN spilled onto the tiles](assets/sim-hive.png)

Add a `"hives"` section to the season's `field/field.json`, and the simulator puts the HIVE structure in the middle of the field. A copy with every field filled in is in [`profiles/field-biobuzz.example.json`](../profiles/field-biobuzz.example.json).

```json
"hives": {
  "openingHeightIn": 50, "tipAtPollen": 8, "nectarAsPollen": 2, "startPollen": 0, "startNectar": 2,
  "red":  { "x": 59.2, "y": 75.0, "cellAxis": "y", "upCell": -1 },
  "blue": { "x": 85.0, "y": 69.5, "cellAxis": "y", "upCell": 1 }
},
"loadingZones": {
  "red":  { "x": 0,   "y": 96.5, "width": 12, "height": 22.5 },
  "blue": { "x": 132, "y": 25,   "width": 12, "height": 22.5 }
}
```

`"hives": {}` is enough: every field has a default, and the defaults are the ones above. Leave `loadingZones` out to use those zones.

### What the simulator does

| On the field (Competition Manual, TU13) | In the simulator |
|---|---|
| Each HIVE is a see-saw with two CELLS; one is up (§9.6) | Drawn from above in its alliance color. The upward CELL is bright and shows how full it is (`5/6`); the downward CELL is dark |
| Pieces LAUNCHED into the upward CELL stay in it. Only that counts (G417) | A piece in the air that comes **down through the opening** (14 × 20 in), clear of the rim, stays in the CELL. Going up through it, or hitting the sides, doesn't count; the piece flies on and lands as before |
| Enough weight TIPS the HIVE: the downward CELL comes up (§10.5.1) | **Team rule:** 8 POLLEN tip an empty CELL (`tipAtPollen`), and 4 POLLEN tip the starting CELL with its 2 NECTAR, so a NECTAR weighs 2 POLLEN (`nectarAsPollen`). The other CELL comes up, empty. The HIVE flashes yellow and shows how many POLLEN are left to TIP |
| Pieces spill out of a TIPPED HIVE (G409) | **Assumption:** the POLLEN in the CELL that turned down falls onto the tiles under it and can be picked up. NECTAR isn't simulated on the floor |
| Each upward CELL starts with 2 NECTAR (game manual) | The same, at every INIT except a TELEOP right after an AUTO |
| 0:30 AUTO, 2:00 TELEOP (§10.4) | START on an `@Autonomous` OpMode runs a 0:30 AUTO; any other OpMode runs a 2:00 TELEOP. The clock is in the banner at the top. When time is up, nothing more scores; STOP scores the period as it stands |

The aim ring (the dashed line from the launcher) turns **green** when a shot at the wheel's current speed would drop into an upward CELL.

### Points

| Points (§10.5.5) | AUTO | TELEOP | In the simulator |
|---|---|---|---|
| LEAVE | 3 | | off the wall at the end of AUTO, after moving at least 1 in |
| PARK | 5 | 5 | part of the robot in its alliance's LOADING ZONE at the end of the period |
| HIVE TIP | 20 | 20 | for the HIVE's alliance, whoever shot. AUTO if it tipped during an AUTO run |
| Piece left in an upward CELL | | 2 | counted live, so the score shows "if the match ended now" |
| FLOWER, bottom NECTAR bonus, GARDEN | | 5, 2, 1 | not yet |

The robot plays for the alliance whose HIVE is nearer when START is pressed: red on the left half, blue on the right. TIPS and CELL pieces count for both alliances.

Where to see it:
- **Banner** at the top of the field: `AUTO 0:21     RED 29   BLUE 6`, and under it the TIPS and CELL pieces for each alliance.
- **Console:**
  ```
  Partytime lab: AUTO starts (30 s); this robot scores for red (nearer HIVE)
  Partytime lab: pollen in the red HIVE's upward CELL: 5 of 6 to TIP
  Partytime lab: the red HIVE TIPPED (4 pollen + 2 NECTAR in the CELL): +20 AUTO points for red; the CELL that turned down spills its pieces
  Partytime lab: AUTO over. red 29 (LEAVE 3, PARK 0, 1 TIP 20, 3 in the CELL 6) blue 6 (0 TIPS 0, 3 in the CELL 6)
  ```
- **FTC Dashboard:** `sim red score`, `sim blue score`, `sim red tips`, `sim blue tips` and `sim match seconds left` in every telemetry packet, so you can graph them.

### Where the numbers come from

| Field | Value | Source |
|---|---|---|
| `x`, `y`, `cellAxis`, `upCell` | red pivot (59.2, 75.0), blue (85.0, 69.5); CELLS along y; red's lower CELL and blue's upper CELL start up | measured off the simulator's field picture (drawn from the official field). The CELL that points at a FLOWER starts down (§10.3.1); the picture's NECTAR agrees |
| `cellSpacingIn` | 27.2 in, center to center | field picture. §9.6.2 says "about 18.8 in apart", which looks like a gap measured another way. Check |
| `openingWidthIn`, `openingLengthIn` | 20 × 14 in | §9.6.2 (20 in wide, 14 in tall: tilted up, the 14 in side lies roughly flat) |
| `openingHeightIn` | 50 in | **assumption.** Not in the manual. The pivot is 43.95 in up (§9.6.1) and the upward CELL sits above it. Measure a real HIVE |
| `tipAtPollen` | 8 | **coach's rule** (8 POLLEN, or 4 with the starting NECTAR). §9.6 only says "until enough POLLEN or NECTAR are LAUNCHED into the upwards-facing CELL" |
| `nectarAsPollen` | 2 | one NECTAR's weight in POLLEN, so the 2 starting NECTAR weigh 4 |
| `startPollen` | 0 | POLLEN preloaded in each upward CELL, if any |
| `spillOnTip` | true | **assumption,** from G409's pieces that "spill out of a TIPPED HIVE" |
| `loadingZones` | red x 0–12, y 96.5–119; blue x 132–144, y 25–47.5 | field picture; §9.3 says about 23 × 11 in |

Pedro inches here are the simulator's: (0, 0) is the bottom-left corner of the field picture, 144 in square.

### A first distance table for the launcher

```
./gradlew :Simulation:hiveShotTable -Plab.profile=mentors
```

For each distance from the launcher to the upward CELL, it tries every flywheel speed up to the top speed and prints the range that drops into the CELL, in the ticks per second `DcMotorEx.setVelocity()` takes. It uses the same flywheel model, flight and CELL as the simulator, with the profile's `launchAngleDeg` and `launchHeightIn` and the ball from `field.json`. The robot stands still and aims straight at the CELL. `-Plab.shotBearing=-90` shoots from straight below the CELL instead of from the bottom-left (-135).

```
| Distance to upward CELL (in) | Min ticks/s | Target ticks/s | Max ticks/s |
|---:|---:|---:|---:|
| 60 | out of reach | | |
| 72 | 1505 | 1505 | 1505 |
| 96 | 1525 | 1545 | 1565 |
| 120 | 1600 | 1628 | 1655 |
```

Use it to seed the code's distance table, then shoot real pieces and replace each row. It's only as right as the wheel numbers in the profile, the ball in `field.json` and the CELL height.

### Try this

1. Run the table. Why is everything closer than 6 ft "out of reach" with a 45° launcher? (Hint: where is the ball at its highest?) Try `launchAngleDeg` 60 in the profile.
2. Shoot 3 pieces into the red HIVE in AUTO. Then shoot 3 more without moving. Why does the fourth miss? (Which CELL is up now?)
3. Change `tipAtPollen` to 10 in `field.json`. How many more shots does the first TIP take?

### Limits (for now)

- The HIVE is not a solid object: robots drive through it, and pieces fly through its sides.
- A TIP happens at once, without the see-saw's swing or the damper.
- A TELEOP INIT right after an AUTO carries the match on, like a real field: the score, the HIVES and every piece stay where AUTO left them, and START runs the 2:00 TELEOP. Any other INIT (a second AUTO, or a TELEOP after a TELEOP) resets the field. The robot keeps the pieces it held; after a reset it gets its preload again.
- FLOWERS, GARDENS, the bottom NECTAR bonus, NECTAR from the ALLIANCE AREA and penalties are not simulated.
- One robot: its alliance gets LEAVE and PARK; nobody gets the partner's.
