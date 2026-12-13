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
| Turret | planned |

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
| `motorType` | The motor | Today: `RevUltraPlanetaryOneToOne` (6000 RPM bare), `Gobilda192`, `Gobilda137` |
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
| `feeder`, `degreesPerBall` | CR servo or motor that moves pieces to the launcher; one piece per this many degrees turned forward (360 ÷ slots) | `windMill`, 90 |
| `gate`, `gateOpenAbove` / `gateOpenBelow` | Servo that must be open, using its *real* (lagging) position; `null` for no gate | `pusher`, above 0.5 |
| `launcher`, `launchSide`, `launchAngleDeg`, `launchHeightIn` | Flywheel that launches; which side; hood angle; height pieces leave from | `launcher`, front, 45°, 12 in |

**Seeing the parts.** The simulator draws the game-piece parts on top of the robot:

| Drawing | Meaning |
|---|---|
| Wheel on the launch side | the launcher: grey stopped, orange spinning, green at its target speed |
| Dashed line and ring | where a shot would land right now, at the wheel's current speed and the robot's motion |
| Bar on the intake side | the intake roller: dark off, green pulling in, red spitting out |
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

### Try this

1. Blue Auto 1 feeds a piece every 0.25 s (the windmill turns 90° in a quarter second). The flywheel needs 0.24 s to recover, so each shot leaves a little slow. What happens if you set the windmill's `onPower` to 0.5 in FTC Dashboard?
2. In TeleOp, press D-pad down (pusher down = gate shut) and turn the feeder on. Nothing shoots. Press D-pad up and watch how long the servo takes before the first piece goes.
3. Change `launchAngleDeg` in the Workbench and watch the "lands about … in away" line.

### Limits (for now)

- **Practice layout.** The season's `field/field.json` doesn't have the official BioBuzz positions yet. Put the real ones in from the game manual.
- No goals or scoring yet: pieces land on the floor, and the console tells you where.
- Pieces fly over walls and robots, and land as field pieces only inside the field.
- The intake doesn't slow down under load and never jams.
