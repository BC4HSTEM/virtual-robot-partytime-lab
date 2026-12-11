# Mechanisms

The simulator stands in for your robot's mechanisms so the same TeamCode runs on the desktop and on the robot. Each mechanism gets a physics model in plain Java, tested on its own. The Workbench draws a live plot of each one, so you can see what a change does before you build it.

| Mechanism | Status |
|---|---|
| Launcher flywheel | ✅ physical model (this page) |
| Pusher (servo) | next |
| Feeder / windmill (CR servo) | planned |
| Intake | planned |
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

- Shots happen in the Workbench plot only. In the simulator, the feeder model will push balls into the flywheel; until then the wheel just spins.
- Ball exit speed is an estimate: half the rim speed, typical for one wheel and a hood.
- Not modeled: battery sag under load, the hub's speed-measurement window, two-motor launchers.
