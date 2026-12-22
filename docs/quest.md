# The quest check: `./gradlew quest`

A student on a [ShopTalk Quest](https://github.com/BC4HSTEM/ftc-shoptalk/blob/main/docs/quest.md) task runs one
command and learns where they are and what to do next:

```sh
./gradlew quest
```

It builds the robot code and the simulator. Then **Garret the Carrot**, the team mascot, answers as the
student's guide. The student is the hero of the story. Garret:

- names the student, the task and the quest's problem;
- shows the plan as a checklist: the right branch, the files committed, up to date with the robot's main
  branch, both builds passing, and PARTY commit tips;
- gives **one** `Next:` step;
- ends with the quest's **Done when**.

```
Garret the Carrot here, your quest guide.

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
branch so it can compare. Garret speaks even when the code doesn't compile: the compiler's errors come first, then
his checklist and next step.

## Next steps, in order

Garret gives the first of these that applies:

1. Not on a task branch (on main, or a detached HEAD): switch to the task's branch. On main he lists the open
   quests and their task branches.
2. The branch pushes to a shared branch (the quest branch or main): point it at its own name.
3. The robot code or the simulator doesn't build: fix the first compiler error.
4. Uncommitted changes: commit them.
5. New commits on the robot's main branch: merge them in.
6. Another unfinished task changes the same file: talk to that task's coder first.
7. Commits not pushed: push them.
8. Nothing yet: start coding, in small steps.
9. Otherwise: test against **Done when** in the simulator, then set the task to Review.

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
when students swap computers. Without a link, or when ShopTalk can't be reached, Garret still checks the computer
(branch, commits, builds) and says ShopTalk didn't answer.

## For the AI coach

Each run saves what it found to `build/quest/facts.json` in the lab project. The coach (Q3, step 2) reads the same
facts, so the AI and the plain checks never disagree about where the student is.

## Code

`simulation/src/quest/java/org/bc4hstem/lab/quest`, a source set of its own so it runs when TeamCode doesn't compile:

| File | What it does |
|---|---|
| `QuestCheck` | Entry point: reads git and asks ShopTalk `GET /api/quests/for-branch` |
| `Facts` | What the check found |
| `Guide` | Garret's words: one story, one next step |
| `ShopTalk` | Joins once (`questLink`) and looks up branches |
| `PartyTips` | The commit-msg hook's tips, for commits already made |
