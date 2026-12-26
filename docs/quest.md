# The quest check: `./gradlew quest`

A student on a [ShopTalk Quest](https://github.com/BC4HSTEM/ftc-shoptalk/blob/main/docs/quest.md) task runs one
command and learns where they are and what to do next:

```sh
./gradlew quest
```

It builds the robot code and the simulator. Then **Garrett the Carrot**, the team mascot, answers as the
student's guide. The student is the hero of the story. Garrett:

- names the student, the task and the quest's problem;
- shows the plan as a checklist: the right branch, the files committed, up to date with the robot's main
  branch, both builds passing, and PARTY commit tips;
- gives **one** `Next:` step;
- ends with the quest's **Done when**.

```
Garrett the Carrot here, your quest guide.

Rae, you're on the task "Aim math" for the quest "Turret aims from the camera".

The problem: The turret aims at the CELL from the map. When the robot pose drifts, shots miss by inches.

Your plan:
  [ok]   On your task branch
  [look] .../mechanisms/Turret.java is changed by "Soft limits" too
  [todo] 1 file changed but not committed
  [ok]   Up to date with bots/green/main
  [ok]   Robot code builds
  [ok]   Simulator builds

Next: commit your 1 changed file with a message like  R(part): what you did

Done when: In the simulator the turret stays within 2 degrees of the CELL while driving.
```

There's no AI in this command. It never changes the student's code or branches; it only fetches the robot's main
branch so it can compare. Garrett speaks even when the code doesn't compile: the compiler's errors come first, then
his checklist and next step.

## Next steps, in order

Garrett gives the first of these that applies:

1. Not on a task branch (on main, or a detached HEAD): switch to the task's branch. On main he lists the open
   quests and their task branches.
2. The branch pushes to a shared branch (the quest branch or main): point it at its own name.
3. The robot code or the simulator doesn't build: fix the first compiler error.
4. Uncommitted changes: commit them.
5. New work to merge in. A task merges from its quest branch, which has teammates' finished tasks and, kept up to
   date by the season repo's Quest branches workflow, the robot's main. Other branches merge from the robot's main.
6. Another unfinished task changes the same file: talk to that task's coder first.
7. Commits not pushed: push them.
8. Nothing yet: start coding, in small steps.
9. Otherwise: test against **Done when** in the simulator, then open a pull request from the task branch into the quest branch; ShopTalk marks the task In review by itself. (On a side quest: show a mentor.)

PARTY tips are never a next step: a commit without a PARTY letter is kept; it just won't appear in the notebook.

## Set up (once per season repo, once per computer)

In the season repo's `gradle.properties`:

```properties
shoptalk.url=https://your-shoptalk.workers.dev
# Optional:
# quest.compile=both      both (default), robot, sim, or off
# quest.letters=PARTY     the team's process letters, for commit tips
```

On each dev computer a **mentor** runs this once and types the ShopTalk team code. The computer joins ShopTalk like
a phone does. The session is kept in `~/.shoptalk/`, readable only by that computer's user, for 120 days:

```sh
./gradlew questLink
```

No personal PIN is needed: the check only reads quests. It names the student who claimed the task, so it works
when students swap computers. Without a link, or when ShopTalk can't be reached, Garrett still checks the computer
(branch, commits, builds) and says ShopTalk didn't answer.

## Ask Garrett: `./gradlew coach`

```sh
./gradlew coach                                          # coach me on the next step
./gradlew coach -Pask="why does the turret spin the other way?"
./gradlew coach -Pask="why does the turret spin the other way?" -Phint=1   # start the hints over
```

It runs the quest check first. Then Garrett coaches with **one hint**, through Claude Code (`claude -p`) signed in with
the team's account. No API key is kept anywhere.

**A hint ladder, not answers.** Asking the same thing again on the same branch climbs one step:

| Hint | Garrett gives |
|---|---|
| 1, a nudge | one good question back, or the idea to look up |
| 2, a pointer | the file and method to look at, and what it does now versus Done when |
| 3, a pattern | the idea as a small example somewhere else, or pseudocode. Never the student's code |

After hint 3 he sends them to a mentor or the quest's reviewer. A compiler error gets the plain-words meaning of the
**first** error and where it points.

**Read-only by construction.** Claude Code runs with only its Read, Grep and Glob tools (`--tools Read,Grep,Glob
--permission-mode dontAsk`), no MCP servers, project settings only, and no saved session. It can look at the code;
it can't change a file or run a command. The student types every change.

**What it sends:** the quest facts below (first names only), the student's question, and the branch's diff (up to
400 lines). Claude Code may read other files in the repo while it answers. No audio, no photos.

**The rules it follows** are in `simulation/src/quest/resources/org/bc4hstem/lab/quest/coach-prompt.md`: the student
is the hero and Garrett is the guide. He never writes their code, never judges, stays on robots and code, answers in
12 lines or fewer, and ends with one `Next:` line.

**Set up** each dev computer once: install Claude Code and sign in with the team account. Without it, `coach` still
runs the check and says the coach isn't set up. `./gradlew questLink` links the computer to ShopTalk; it doesn't set up
Claude Code. On Windows, in PowerShell:

```powershell
irm https://claude.ai/install.ps1 | iex    # install Claude Code
claude                                     # in a NEW terminal; then type /login and sign in with the team account
```

On macOS or Linux: `curl -fsSL https://claude.ai/install.sh | bash`, then `claude` and `/login`. If Garrett's chat
says it can't start, it now says why (not installed, not signed in, or too old: `claude update`), and the full message
from Claude Code is in `simulation/build/lab/garrett.log`. Settings in the season repo's `gradle.properties`:

```properties
# quest.guide=Garrett the Carrot     the guide's name, in the check and the coach
# coach.model=sonnet                 Claude Code's model (default: its own default)
# coach.prompt=docs/coach-prompt.md  your own rules instead of the built-in ones
```

## The Garrett window: `./gradlew garrett`

```bash
./gradlew garrett
```

Opens Garrett in a window of his own, in Garrett's colours. In Android Studio it's the **Garrett** entry in the run
menu. The window:

- says hello and runs the quest check by itself, showing the compiler's first error and Garrett's story;
- has **Check my quest** to run it again, and **I'm stuck: give me a hint**;
- has a box to ask Garrett anything about the quest, an error, or git. It's a conversation: he remembers what was said
  until the window closes, and climbs the hints the same way `coach` does.

The chat is one Claude Code process (`claude -p`, stream-json) in the season repo, signed in with the team account. It
can read files and run only `./gradlew quest` and the read-only `git status`, `git diff` and `git log`. It can't edit a
file, commit, push or reach the internet, and nothing is saved when the window closes. It uses the same rules as
`coach` (`coach-prompt.md`, or the team's `coach.prompt`), plus the season repo's `quest-coach` skill when it has one.

The window opens in its own process, so Gradle finishes and the window's checks can use Gradle while it's open. It
works when TeamCode doesn't compile, because it's built from the quest source set. If Claude Code isn't installed or
signed in, the window says so and **Check my quest** still works. What went wrong at start-up is in
`simulation/build/lab/garrett.log` in the lab.

## Facts for the coach

Each run saves what it found to `build/quest/facts.json` in the lab project, with the compiler's first error lines.
The coach reads the same facts, so the AI and the plain checks never disagree about where the student is.

## Code

`simulation/src/quest/java/org/bc4hstem/lab/quest`, a source set of its own so it runs when TeamCode doesn't compile:

| File | What it does |
|---|---|
| `QuestCheck` | Entry point: reads git and asks ShopTalk `GET /api/quests/for-branch` |
| `Facts` | What the check found |
| `Guide` | Garrett's words: one story, one next step |
| `ShopTalk` | Joins once (`questLink`) and looks up branches |
| `PartyTips` | The commit-msg hook's tips, for commits already made |
| `Coach` | `./gradlew coach`: the hint ladder and the read-only `claude -p` call |
| `GarrettWindow`, `GarrettLauncher` | `./gradlew garrett`: the JavaFX window |
| `ChatSession` | The window's one read-only Claude Code conversation |
| `QuestRunner` | Runs `./gradlew quest` for the window and keeps what a student needs to see |
| `Env` | Finds `claude` and Java when Android Studio starts Gradle with a short PATH |
