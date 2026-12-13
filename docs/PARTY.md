# Every design goes through the PARTY

![PARTY Engineering Design Process poster](assets/party-poster.svg)

**FTC Engineering Design Process, Partytime ^s, FTC #14169.** PARTY is a five-step loop for every subsystem, every season. Code, simulation profiles and mechanism models go through it too.

| Step | Name | What we do |
|---|---|---|
| 🟧 **P** | **Pinpoint the Problem** | Study the game and Competition Manual, then choose your strategy. For each subsystem, write a problem statement and list requirements. |
| 🟩 **A** | **Analyze & Brainstorm** | Research past robots, sketch several ideas, and/or choose the optimal designs by utilizing a weighted decision matrix or comparison table. |
| 🟨 **R** | **Rapid Prototype & Build** | Start rough with cardboard, kit parts or quick CAD. Each loop gets more refined until the prototype becomes your competition build. |
| 🟦 **T** | **Test & Measure** | Run repeatable trials and record success rate, cycle time and points of failure. Utilize both bench tests and field tests to dial in on your results. |
| 🩷 **Y** | **Ask why! Reflect & Iterate** | Find root causes with the **5 Whys**, then keep, refine or scrap. Document it and loop back to the start of the PARTY process. |

The P, A and R colors match our robots: orange, green and, later, yellow.

## The 5 Whys

Something broke? Keep asking "why?" until you find the real reason, not just the symptom. It usually takes about five tries.

> **Problem:** Our intake keeps dropping Pollen during matches.
>
> 1. **Why?** Pollen slips out when the robot turns fast.
> 2. **Why?** The rollers don't grip the ball tightly enough.
> 3. **Why?** The gap between the rollers is too wide.
> 4. **Why?** We sized the gap for last season's game piece.
> 5. **Why?** We never measured Pollen before we started CAD.
>
> **Root cause → Fix:** Measure every game piece during the P step, then tighten the roller gap and retest.

**Tip:** Blame the design, not the person. Stop when you reach a cause your team can actually fix.

Run a full PARTY cycle for each subsystem and after every competition. Document every loop in your Engineering Portfolio.

**Subsystem:** one part of the robot with one job, like the drivetrain, intake or autonomous code.

## Example comparison table: Pollen intake

| Design | Speed 30% | Reliability 25% | Capacity 15% | Ease of build 15% | Packaging 15% | **Total** |
|---|---|---|---|---|---|---|
| Compliant-wheel roller | 5 | 4 | 4 | 4 | 3 | **4.15** |
| Surgical-tubing roller | 4 | 3 | 4 | 5 | 4 | **3.90** |
| Vectored mecanum intake | 4 | 5 | 4 | 2 | 3 | **3.80** |
| Servo claw | 2 | 4 | 1 | 4 | 4 | **2.95** |

**How to score:** rate each idea 1–5, multiply by the weight, and add. Roller: (5×0.30) + (4×0.25) + (4×0.15) + (4×0.15) + (3×0.15) = 4.15. Example scores only; use your own test data.

## What to save for the portfolio

| Step | Show in the portfolio |
|---|---|
| **P** Pinpoint the Problem | Game analysis, strategy plan, problem statements and requirement lists |
| **A** Analyze & Brainstorm | Sketches and a scored comparison table |
| **R** Rapid Prototype & Build | Photos of each prototype version and CAD screenshots |
| **T** Test & Measure | Test data tables and charts |
| **Y** Ask why! Reflect & Iterate | What changed and why, with before-and-after photos |

## PARTY for the programming team

Code is a subsystem too. Run Autonomous, TeleOp and vision through the same loop as the hardware.

| Step | For programmers |
|---|---|
| **P** Pinpoint the Problem | Turn the team's game strategy into software requirements: which autonomous routine scores the most, what drivers need in TeleOp, and which sensors are on the robot. Write a problem statement for each piece of code and list requirements, e.g. "Auto must score 2 Pollen and park in under 30 seconds from either start." |
| **A** Analyze & Brainstorm | Compare approaches before you code: drive encoders vs. odometry pods, a path-following library vs. simple timed moves, AprilTags vs. color sensors. Score them in a comparison table on accuracy, reliability, setup time and team experience, and sketch auto paths on a field diagram. |
| **R** Rapid Prototype & Build | Write small test OpModes for one motor, mechanism or sensor at a time. Use a simulator or a bench test rig while the robot is still being built. Save every loop in version control (Git) with clear commit messages, then grow test code into clean subsystem classes for the competition build. |
| **T** Test & Measure | Use telemetry and logs instead of guessing: auto success rate over 10 runs, how far the robot ends from its target, cycle times and loop time. Test on a real field with charged batteries, and ask drivers what feels slow or confusing in TeleOp. |
| **Y** Ask why! Reflect & Iterate | When auto misses, use the **5 Whys** to find out if the cause is code, tuning, sensors or hardware. Fix the root cause, retune, and record what changed and why in the Engineering Portfolio. |

### Working with the build team

- **Be in the room for P and A.** Sensor mounts, encoder ports and camera placement belong in the hardware requirements, not as an afterthought.
- **Keep one shared hardware map.** Name every motor, servo and sensor once, and update the robot configuration whenever wiring changes.
- **Ask for test hardware early.** A prototype mechanism on a board is enough to start writing and tuning code.
- **Debug together at T.** A failure can be mechanical, electrical or code, so look at it as one team before blaming a subsystem.

### Example 5 Whys: a programming problem

> **Problem:** Our autonomous misses the hive in 3 out of 10 runs.
>
> 1. **Why?** The robot ends about 2 inches off target.
> 2. **Why?** Its heading drifts during the second turn.
> 3. **Why?** One odometry wheel slips on the field tiles.
> 4. **Why?** The pod's spring tension is too low.
> 5. **Why?** No one rechecked the pods after the drivetrain rebuild.
>
> **Root cause → Fix:** Add a pre-match odometry check, set the pod tension, then retune and retest the path.

**Lesson:** not every auto bug is a code bug. The programmers found a hardware cause by testing and asking why.

## How PARTY shows up in our software process

| Step | In the repo |
|---|---|
| **P** | Every feature starts from an issue with a problem statement and a list of requirements. The PR template asks for both. |
| **A** | The PR records the options you considered (a comparison table is welcome). Try ideas in the Robot Workbench before you write robot code. |
| **R** | Build on `bots/<bot>/feature/<feature>`. Prototype in the simulator before you touch the real robot. |
| **T** | Run unit tests and simulator scenarios (*Test Robot*), then bench and field tests on the hardware. Record the results in the PR. |
| **Y** | When something fails, write up a 5 Whys in the PR or issue. Then keep, refine or scrap, and loop back. |

> The simulator speeds up **R** and **T**, but it does not replace them. Physical testing is always required.

## Glossary

Key terms used in the PARTY process and on these pages.

### Design process

| Term | Meaning |
|---|---|
| **Subsystem** | One part of the robot with one job, like the drivetrain, intake or autonomous code. Each one gets its own trip through the PARTY loop. |
| **Problem statement** | One sentence that says what a subsystem must do and how you will know it works. |
| **Requirements** | The must-haves and limits a design has to meet, such as size, weight, speed or legal parts. |
| **Iteration** | One full trip through the PARTY loop. Each iteration should improve on the last one. |
| **Prototype** | A quick, rough version built to test an idea, not to compete with. |
| **CAD** | Computer-aided design: 3D modeling software used to design parts and check fit before building. |
| **Decision matrix** | A table that scores design options on weighted criteria to help pick the best one. |
| **Cycle time** | How long it takes to pick up, move and score one game piece. |
| **Root cause** | The real reason something failed, as opposed to the symptom you noticed first. |
| **5 Whys** | Asking "why?" about a problem again and again, usually about five times, to find its root cause. |
| **Engineering Portfolio** | The document judges read to see your team's design process, iterations and results. |

### Robot and programming

| Term | Meaning |
|---|---|
| **Autonomous** | The first part of a match, when the robot runs pre-written code with no driver control. |
| **TeleOp** | Short for tele-operated: the part of the match when drivers control the robot with gamepads. |
| **OpMode** | One program the robot can run, such as an Autonomous routine or a TeleOp mode. |
| **Hardware map** | The configuration that names every motor, servo and sensor so the code can find them. |
| **Odometry** | Tracking the robot's position on the field using wheel encoders or other sensors. |
| **Telemetry** | Live data the robot sends to the Driver Station, used for testing and debugging. |
