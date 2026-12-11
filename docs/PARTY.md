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

## How PARTY shows up in our software process

| Step | In the repo |
|---|---|
| **P** | Every feature starts from an issue with a problem statement and a list of requirements. The PR template asks for both. |
| **A** | The PR records the options you considered (a comparison table is welcome). Try ideas in the Robot Workbench before you write robot code. |
| **R** | Build on `bots/<bot>/feature/<feature>`. Prototype in the simulator before you touch the real robot. |
| **T** | Run unit tests and simulator scenarios (*Test Robot*), then bench and field tests on the hardware. Record the results in the PR. |
| **Y** | When something fails, write up a 5 Whys in the PR or issue. Then keep, refine or scrap, and loop back. |

> The simulator speeds up **R** and **T**, but it does not replace them. Physical testing is always required.
