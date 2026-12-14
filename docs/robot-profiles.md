# Robot profiles

A **robot profile** describes one real robot for the simulator: its drivetrain, its odometry, and every
motor and servo, under the **same hardware names** as TeamCode and the Driver Hub configuration.
The simulator builds the **Partytime Profile Bot** from it, so the team's real code runs unchanged.
No Java is written per robot.

A season repo keeps one file per robot: `robot-profiles/<id>.json` (for example `mentors.json`, `green.json`, `orange.json`).

## Which robot runs

| How | Where |
|---|---|
| Default for a branch | `lab.defaultProfile=green` in `gradle.properties`. Each `bots/<bot>/main` sets its own robot. |
| One run only | `./gradlew :Simulation:run -Plab.profile=orange` |
| No profile at all (standalone lab) | the bundled example, which uses virtual_robot's own names |

The simulator window opens on the Profile Bot. The console prints which profile it loaded and every hardware name the robot offers:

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

## Fields

| Field | Meaning |
|---|---|
| `id` | Lowercase, matches the file name and the `bots/<id>/main` branch |
| `name`, `color` | Shown in the simulator: the chassis color and the first letter as a badge |
| `drivetrain.type` | `mecanum` (tank and others come later) |
| `drivetrain.motorType` | Simulator motor model for the wheels (see below) |
| `drivetrain.motors` | Wheel position → hardware name |
| `localizer` | `{ "type": "pinpoint", "name": "odo" }` or `{ "type": "none" }` |
| `batteryVolts` | Optional, default 12.5. Lower voltage means a lower top speed for every motor |
| `balls` | Optional: how game pieces move through the robot (intake, feeder, gate, launcher, and the turret that aims it). See [Mechanisms: game pieces](mechanisms.md#game-pieces) |
| `mechanisms[]` | `motor` (needs `motorType`), `flywheel` (needs `motorType`, optional `flywheel` block, see [Mechanisms](mechanisms.md#flywheel)), `servo` (optional `rangeDegrees`, `secondsPer60Degrees`), `crservo` (optional `maxDegreesPerSecond`, default 360), `led` for a REV Blinkin (optional `led` block: `color1`, `color2`, `defaultPattern`, see [Mechanisms](mechanisms.md#leds-rev-blinkin)), or `turret` (needs `motorType`, optional `turret` block: `gearRatio`, `minAngleDeg`, `maxAngleDeg`, `offsetXIn`, `offsetYIn`, `startAngleDeg`, see [Mechanisms](mechanisms.md#turret)) |

Simulator motor models: `Gobilda192` (goBILDA 19.2:1, 312 RPM, 537.6 ticks/rev), `Gobilda137`,
`RevUltraPlanetaryOneToOne` (6000 RPM bare, 28 ticks/rev), `Neverest20`, `Neverest40`, `Neverest60`, `NeverestOrbital20`.

## Checking profiles

- Android Studio: run **Check Robot Profiles**. From a terminal: `./gradlew :Simulation:validateProfiles`. `./gradlew :Simulation:formatProfiles` also rewrites files in the layout the Workbench saves.
- CI runs the same check on every pull request.
- Every problem is listed at once, in plain words, e.g. `hardware name "launcher" is used twice`.
- A broken profile opens the simulator with a dialog listing the problems instead of crashing.

## What is simulated today

| Part | Fidelity |
|---|---|
| Mecanum drive | upstream's physics model (mass, motor torque, friction), the one virtual_robot recommends for Pedro |
| Pinpoint | reports the ideal robot pose. Pod offsets and directions are not modelled yet |
| Flywheels | physical model: spin-up, top speed, battery voltage, velocity control, shots. See [Mechanisms](mechanisms.md) |
| Servos | move at their spec-sheet speed; `getPosition()` returns the command, as on the robot |
| Game pieces | on the field, intake, feeder, gate, launch and flight. See [Mechanisms](mechanisms.md#game-pieces) |
| LEDs (REV Blinkin) | a ring on the robot: the pattern the code sets, or the Blinkin's idle pattern. See [Mechanisms](mechanisms.md#leds-rev-blinkin) |
| Turret | turns with its motor through its gearing, encoder counts like the robot's, stalls at its hard stops, drawn on the robot and aims the launcher. See [Mechanisms](mechanisms.md#turret) |
| HIVES and scoring | from `field/field.json`: HIVES you can shoot into and TIP, a match clock and the score. See [Mechanisms](mechanisms.md#hives-and-scoring) |
| Other mechanisms | generic: motors have encoders and velocity control, CR servos spin |

## Placing the robot

- **By hand:** left-click or drag to move the robot. **Right-click** (two-finger click on a trackpad) to turn it: its front, the dark bar, faces where you clicked. Do this before INIT.
- **Automatically, from the OpMode:** when an OpMode sets its start pose before START (Pedro: `follower.setPose(start)`), the simulator moves the robot there. The console says `placed robot at start pose x=86.1 in, y=133.5 in, heading=-90 deg`. TeleOps that don't set a pose leave the robot where you put it.
  - Pedro field coordinates: (0, 0) is the **bottom-left corner of the screen**, x goes right, y goes up, 144 inches square. Heading 0° faces right, 90° faces up.
  - After START, pose changes only correct the odometry. The robot doesn't jump.
  - A reset to (0, 0, 0) (Pinpoint `resetPosAndIMU`) means "count from here", so it doesn't move the robot.
  - Turn it off with `lab.startPose=off` in `gradle.properties`.
- **Quick check without clicking:** `./gradlew :Simulation:run -Plab.autoInit="Blue Auto 1"` picks that OpMode and presses INIT.

## Known limits

- Upstream's own names (`front_left_motor`, `pinpoint`, `imu`, ...) also exist on the Profile Bot. Don't reuse them for mechanisms.
- OpModes written for a different robot (for example the starter bot's `left_drive`/`right_drive`) can't find their hardware and stop at init. That's expected.
