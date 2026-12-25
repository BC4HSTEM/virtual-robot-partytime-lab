# virtual-robot-partytime-lab

<p align="center"><a href="docs/PARTY.md"><img src="docs/assets/party-poster.svg" alt="Every design goes through the PARTY" width="420"></a></p>

The long-lived simulation and learning lab for **Partytime ^s, FTC #14169** (BC4HSTEM). It is built on [Beta8397/virtual_robot](https://github.com/Beta8397/virtual_robot).
Each season repo (`bc4hstem-<YYYY>-<YYYY>-<game>`) includes this lab, so students can simulate, test and tune their real TeamCode in Android Studio before deploying it to the robot.

## Run the simulator

1. Clone with submodules: `git clone --recurse-submodules https://github.com/BC4HSTEM/virtual-robot-partytime-lab.git`. In SourceTree, submodules are included automatically.
2. Open the folder in **Android Studio** and let Gradle sync finish. The first sync downloads JDK 25 and JavaFX automatically.
3. Pick **Simulate Robot** in the run menu, then click ▶ (run) or 🐞 (debug). Pick **Robot Workbench** to edit a robot.
   To drive with real controllers (USB or Bluetooth: Logitech F310, Xbox, PlayStation), pick **Simulate Robot (real gamepads)** instead, then press **Start+A** on a controller for gamepad1 and **Start+B** for gamepad2. The GamePad1/GamePad2 boxes tick when they are assigned. Details in [Dashboards](docs/dashboards.md#real-gamepads).
4. While it runs, open **FTC Dashboard** at http://localhost:8080/dash and **Panels** at http://localhost:8001.

From a terminal: `./gradlew :Simulation:run` (real controllers: `./gradlew :Simulation:run -Plab.gamepad=real`)

To keep several open at once (the simulator, the Robot Workbench and Garrett), add `-Plab.ownWindow`: the app starts as
its own program and Gradle finishes at once, with the app's output in `simulation/build/lab/<task>.log`, and in
the **Output** panel at the bottom of the simulator and Workbench windows (click to open; it opens by itself on an
error; `-Plab.outputOpen` starts it open). Android
Studio runs one Gradle build at a time, so the season repo's Run entries pass it.

**`third_party/virtual_robot` is empty, or Gradle sync fails in it?** The folder is a submodule, and a clone without
`--recurse-submodules` leaves it empty. Gradle sync never fills it. Run this once in the repo folder, then sync again:

```sh
git submodule update --init --recursive
```

`git submodule status` should then list `third_party/virtual_robot` with no `-` in front.

## Quests: `./gradlew quest`

On a ShopTalk Quest task branch, `./gradlew quest` builds the robot code and the simulator. Then Garrett the Carrot
says where you are on your quest and the one thing to do next. `./gradlew coach` adds one hint from Garrett
through Claude Code, read-only, and `./gradlew garrett` opens Garrett in his own window to check and chat. Setup
and details: [the quest check](docs/quest.md).

## Shipping a lab change

A change here reaches students only after three steps, in this order:

1. **`third_party/virtual_robot` first.** If you changed files inside it (for example a new motor in `MotorType.java`),
   commit there and push its `master` to BC4HSTEM/virtual_robot.
2. **Then this repo.** Commit here, which records the new `third_party/virtual_robot` commit, and push `main`.
   Pushing this repo first would point everyone at a `virtual_robot` commit GitHub doesn't have, and their
   `git submodule update` would fail.
3. **Then each season repo.** A season repo's `lab/` folder stays at the lab commit it was given; Gradle sync
   doesn't move it. Bring the new lab in with a pull request into the season repo's `main`, then sync `main` into
   each bot branch. The steps are in the season repo's `docs/branching.md`, "Updating the simulator".

> Student setup, SourceTree and branching guides live in each season repo's `docs/` folder. The Workbench is in [Robot profiles](docs/robot-profiles.md).

- [Robot profiles: describe your robot to the simulator](docs/robot-profiles.md)
- [Mechanisms: flywheel, servos and game pieces in the simulator](docs/mechanisms.md)
- [Dashboards: FTC Dashboard and Panels in the simulator](docs/dashboards.md)
- [The PARTY engineering design process](docs/PARTY.md)

## License

Our own code and docs here are under the [Zero-Clause BSD license](LICENSE) (0BSD): use, copy, change and share them for any purpose, with no conditions. Two things keep their own terms:

- `third_party/virtual_robot` is a fork of another project and keeps that project's terms.
- `simulation/src/dashboard-compat/java/android/util/Log.java` comes from the Android Open Source Project and stays under the Apache License 2.0 named in its header.
