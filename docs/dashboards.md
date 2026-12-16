# Dashboards: FTC Dashboard and Panels in the simulator

On the robot you open a web page to watch telemetry, draw on the field, tune numbers while the robot
runs and press INIT/START/STOP. The simulator runs the **same two dashboards, with the same web
pages**, on your computer. Code that uses them needs no changes.

| | On the robot (Control Hub Wi-Fi) | In the simulator |
|---|---|---|
| **FTC Dashboard** | http://192.168.43.1:8080/dash | http://localhost:8080/dash |
| **Panels** | http://192.168.43.1:8001 | http://localhost:8001 |

Start **Simulate Robot** and open either link in your browser. The run window prints both:

```
Partytime lab: dashboards
  FTC Dashboard  http://localhost:8080/dash
  Panels         http://localhost:8001
```

![FTC Dashboard connected to the simulator](assets/ftc-dashboard.png)

## What works

- **INIT / START / STOP** from either dashboard. They press the simulator window's own button, so
  the window, FTC Dashboard and Panels always agree on what is running.
- **Telemetry**: `FtcDashboard.getInstance().getTelemetry()` (usually inside
  `new MultipleTelemetry(telemetry, ...)`), `TelemetryPacket`s with field drawings, and Panels'
  `PanelsTelemetry`.
- **Live tuning**: every `public static` (not `final`) field in a class marked `@Config` (FTC
  Dashboard) or `@Configurable` (Panels). Change it in the browser and the running OpMode uses the
  new value right away, exactly like on the robot. Copy good values back into the code: changes
  made in the browser are gone when the program stops.
- Panels' other plugins (field, graph, gamepad view, themes...) load as they do on the robot.

## What doesn't (yet)

- **Camera streams**: the simulator has no camera.
- **Gamepads from the browser**: drive with the on-screen gamepad or a real controller (below).
- **Battery voltage**: the simulator has no battery; FTC Dashboard leaves it blank.
- **Stopping during INIT**: the simulator can only stop an OpMode after START.
- **Hardware configurations** (FTC Dashboard's config editor): robots are described by
  [robot profiles](robot-profiles.md) instead.

## Real gamepads

The simulator can read the same controllers the Driver Hub uses (Logitech F310, Xbox,
PlayStation), plugged in by USB or paired by Bluetooth.

1. Connect the controller(s) before starting.
2. Run **Simulate Robot (real gamepads)**, or `./gradlew :Simulation:run -Plab.gamepad=real`.
   Put `lab.gamepad=real` in `gradle.properties` to make it your default.
3. Press **Start+A** on a controller to make it gamepad1, **Start+B** for gamepad2, just like
   on the Driver Hub. The GamePad1 and GamePad2 boxes on the right tick when they are assigned.
4. Rumble works if the controller has it.

The on-screen gamepad is hidden in this mode; the simulator uses one or the other. Logitech F310:
set the switch on the back to **X**. If nothing happens on a Mac, check
System Settings > Privacy & Security > Input Monitoring.

## Good to know

- **Port 8000 busy?** FTC Dashboard's page talks to the robot on port 8000. If another program on
  your computer already uses it (Docker often does), the simulator picks a free port and tells the
  page, and the run window says so. Nothing to do.
- **Turn the dashboards off**: add `-Plab.dashboards=off` to the run, or `lab.dashboards=off` in
  `gradle.properties`.
- **Too quiet / too chatty**: Panels' routine log lines are hidden. `-Plab.dashboards.log=verbose`
  shows them.
- **Versions** match the season's robot code (FTC Dashboard 0.6.0, Panels 1.0.20). When the season
  upgrades, set `lab.dashboardVersion` / `lab.panelsVersion` in `gradle.properties`.

## How it works (for the curious)

Both dashboards are robot libraries that normally live inside the Robot Controller app.

- **FTC Dashboard**'s engine (`dashboard:core`) is plain Java. The lab runs that engine with the
  dashboard's own web page (`src/dashboard-compat/.../FtcDashboard.java`).
- **Panels** is an Android library. The lab runs it unchanged and supplies the few Android pieces it
  expects (`src/dashboard-compat/`: where its web files are, an on/off setting, the OpMode list).
  A test (`DashboardLibrariesTest`) checks that every Panels class still links, so an upgrade
  that needs something new fails the build instead of a student's run.
- `SimOpModes` connects both to the simulator window: it tells the dashboards when an OpMode inits,
  starts and stops, and presses the window's button when a dashboard asks.
