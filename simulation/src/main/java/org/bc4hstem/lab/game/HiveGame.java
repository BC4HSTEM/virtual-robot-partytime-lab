package org.bc4hstem.lab.game;

import org.bc4hstem.lab.balls.FieldSetup;
import org.bc4hstem.lab.mechanisms.LabTelemetry;

import java.util.ArrayList;
import java.util.List;

/**
 * The BioBuzz goals and score: the red and blue HIVES from {@code field/field.json}, a match clock, and
 * the points each alliance has (Competition Manual §10.5). {@link org.bc4hstem.lab.balls.BallSim} asks it
 * whether a ball in the air drops into an upward CELL; the robot tells it when START and STOP happen.
 *
 * <p>Everything is in Pedro inches. Runs on the physics thread; the display reads {@link #snapshot()}.
 */
public final class HiveGame {

    /** Field walls, Pedro inches (the simulator's field is 144 in square). */
    private static final double FIELD_IN = 144;
    /** Within this of a wall counts as touching it. */
    private static final double WALL_TOUCH_IN = 0.5;
    /** LEAVE needs the robot to have really moved, not just sit off the wall from the start. */
    private static final double LEAVE_MOVE_IN = 1;
    private static final double TIP_FLASH_S = 0.8;

    /** Where the robot is: center, forward direction (unit vector) and half its width, Pedro inches. */
    public record RobotPose(double x, double y, double forwardX, double forwardY, double halfIn) { }

    /** A ball dropped into an upward CELL. {@code tip} is null unless that ball TIPPED the HIVE. */
    public record Catch(Hive hive, Hive.Tip tip) { }

    private final List<Hive> hives = new ArrayList<>();
    private final FieldSetup.LoadingZones zones;
    private final String ballName;
    private final MatchClock clock = new MatchClock();
    private final MatchScore score = new MatchScore();
    private final double[] flashUntil;

    private boolean wasStarted;
    private Alliance robotAlliance;
    private double startX, startY, time;
    private boolean lateNoticeShown;

    private volatile Snapshot snapshot;

    /** What the display draws. {@code hives[i]} = {up side, pollen, nectar, flashing 0/1}. */
    public record Snapshot(String banner, String detail, int[][] hives) { }

    public HiveGame(FieldSetup field) {
        this.zones = field.loadingZones != null ? field.loadingZones : new FieldSetup.LoadingZones();   // field picture's zones
        this.ballName = field.ballName;
        if (field.hives != null) {
            hives.add(new Hive(Alliance.RED, field.hives, field.hives.red));
            hives.add(new Hive(Alliance.BLUE, field.hives, field.hives.blue));
        }
        flashUntil = new double[hives.size()];
        if (!hives.isEmpty()) {
            LabTelemetry.put("sim match seconds left", () -> Math.round(clock.remaining()));
            for (Alliance a : Alliance.values()) {
                LabTelemetry.put("sim " + a.label() + " score", () -> score.total(a));
                LabTelemetry.put("sim " + a.label() + " tips", () -> score.of(a).tips());
            }
        }
        reset();
    }

    /** False when the field has no goals: nothing to draw or score. */
    public boolean active() { return !hives.isEmpty(); }

    public List<Hive> hives() { return hives; }

    public MatchClock clock() { return clock; }

    public MatchScore score() { return score; }

    /** The robot's alliance: the one whose HIVE was nearer when START was pressed. Null before START. */
    public Alliance robotAlliance() { return robotAlliance; }

    public Hive hive(Alliance a) {
        for (Hive h : hives) if (h.alliance() == a) return h;
        return null;
    }

    /**
     * TELEOP INIT right after an AUTO: the match goes on, like on a real field. The HIVES, the score and the
     * robot's alliance stay; only the clock goes back to before START, so START runs a 2:00 TELEOP.
     */
    public synchronized void nextPeriod() {
        clock.reset();
        wasStarted = false;
        lateNoticeShown = false;
        publish();
    }

    /** Next INIT: HIVES back to their start, clock and score to zero. */
    public synchronized void reset() {
        for (Hive h : hives) h.reset();
        clock.reset();
        score.reset();
        wasStarted = false;
        robotAlliance = null;
        lateNoticeShown = false;
        java.util.Arrays.fill(flashUntil, 0);
        updateCells();
        publish();
    }

    /**
     * A ball moved from a to b this step (Pedro inches, z = height). If it drops into an upward CELL, the CELL
     * keeps it and this returns where it went (and the TIP, if it tipped the HIVE); otherwise null and the
     * ball flies on.
     */
    public synchronized Catch tryCatch(double ax, double ay, double az, double bx, double by, double bz, double radiusIn) {
        for (int i = 0; i < hives.size(); i++) {
            Hive h = hives.get(i);
            if (!h.catches(ax, ay, az, bx, by, bz, radiusIn)) continue;
            Hive.Tip tip = h.add(false);
            String counts = clock.running() ? "" : clock.period() == MatchClock.Period.NONE
                    ? " (before START: no points)" : " (" + clock.period() + " is over: no points)";
            if (tip == null) {
                System.out.printf("Partytime lab: %s in the %s HIVE's upward CELL: %d more POLLEN to TIP%s%n",
                        ballName, h.alliance().label(), h.pollenToTip(), counts);
            } else {
                flashUntil[i] = time + TIP_FLASH_S;
                if (clock.running()) score.tip(h.alliance(), clock.period());
                System.out.printf("Partytime lab: the %s HIVE TIPPED (%d %s + %d NECTAR in the CELL)%s%s%n",
                        h.alliance().label(), tip.pollen(), ballName, tip.nectar(),
                        clock.running() ? ": +" + MatchScore.TIP + " " + clock.period() + " points for " + h.alliance().label() : counts,
                        h.config().spillOnTip ? "; the CELL that turned down spills its pieces" : "");
            }
            updateCells();
            publish();
            return new Catch(h, tip);
        }
        return null;
    }

    /** Would a ball moving from a to b drop into an upward CELL? Changes nothing: for aiming. */
    public synchronized Hive wouldCatch(double ax, double ay, double az, double bx, double by, double bz, double radiusIn) {
        for (Hive h : hives) if (h.catches(ax, ay, az, bx, by, bz, radiusIn)) return h;
        return null;
    }

    /**
     * Every physics step.
     *
     * @param started    START has been pressed and the OpMode is running
     * @param autonomous the running OpMode is an {@code @Autonomous}
     */
    public synchronized void update(double seconds, boolean started, boolean autonomous, RobotPose robot) {
        time += seconds;
        if (!active()) return;
        if (started && !wasStarted) begin(autonomous, robot);
        wasStarted = started;
        if (started) {
            MatchClock.Event e = clock.step(seconds);
            if (e == MatchClock.Event.FLOWERS_OPEN) System.out.println("Partytime lab: one minute left: FLOWER scoring opens (not simulated yet)");
            if (e == MatchClock.Event.OVER) assess(robot, false);
            if (clock.over() && !lateNoticeShown) {
                lateNoticeShown = true;
                System.out.println("Partytime lab: on a real field the robot is disabled now; from here nothing scores. Press STOP.");
            }
        }
        updateCells();
        publish();
    }

    /** STOP pressed. If the period was still running, it ends here and is scored as it stands. */
    public synchronized void stop(RobotPose robot) {
        if (!active()) return;
        if (clock.running()) {
            clock.end();
            assess(robot, true);
        }
        wasStarted = false;
        publish();
    }

    private void begin(boolean autonomous, RobotPose robot) {
        clock.start(autonomous);
        startX = robot.x();
        startY = robot.y();
        lateNoticeShown = false;
        Hive nearest = null;
        for (Hive h : hives) if (nearest == null || dist(h, robot) < dist(nearest, robot)) nearest = h;
        robotAlliance = nearest.alliance();
        System.out.printf("Partytime lab: %s starts (%s s); this robot scores for %s (nearer HIVE)%n",
                clock.period(), (int) clock.length(), robotAlliance.label());
    }

    private static double dist(Hive h, RobotPose r) { return Math.hypot(h.x() - r.x(), h.y() - r.y()); }

    /** End of a period: LEAVE and PARK for the robot's alliance, then a summary on the console. */
    private void assess(RobotPose robot, boolean early) {
        MatchScore.Tally t = score.of(robotAlliance);
        boolean inZone = inLoadingZone(robot, robotAlliance);
        if (clock.period() == MatchClock.Period.AUTO) {
            t.leave = left(robot);
            t.autoPark = inZone;
        } else {
            t.park = inZone;
        }
        updateCellsAlways();
        StringBuilder s = new StringBuilder();
        s.append(String.format("Partytime lab: %s %s%s. ", clock.period(), early ? "stopped at " : "over", early ? clock.display().replace(" over", "") : ""));
        for (Alliance a : Alliance.values()) {
            MatchScore.Tally x = score.of(a);
            s.append(String.format("%s %d (", a.label(), x.total()));
            List<String> parts = new ArrayList<>();
            if (a == robotAlliance) {
                if (clock.period() == MatchClock.Period.AUTO) parts.add("LEAVE " + (x.leave ? MatchScore.LEAVE : 0));
                parts.add("PARK " + ((clock.period() == MatchClock.Period.AUTO ? x.autoPark : x.park) ? MatchScore.PARK : 0)
                        + (zone(a) == null ? " no loading zone in field.json" : ""));
            }
            parts.add(x.tips() + " TIP" + (x.tips() == 1 ? "" : "S") + " " + x.tips() * MatchScore.TIP);
            parts.add(x.cellPieces + " in the CELL " + x.cellPieces * MatchScore.CELL_PIECE);
            s.append(String.join(", ", parts)).append(") ");
        }
        System.out.println(s.toString().trim());
    }

    /** LEAVE: off the wall at the end of AUTO, after really moving (§10.5.1). */
    boolean left(RobotPose r) {
        if (Math.hypot(r.x() - startX, r.y() - startY) < LEAVE_MOVE_IN) return false;
        for (double[] c : corners(r)) {
            if (c[0] <= WALL_TOUCH_IN || c[0] >= FIELD_IN - WALL_TOUCH_IN || c[1] <= WALL_TOUCH_IN || c[1] >= FIELD_IN - WALL_TOUCH_IN) return false;
        }
        return true;
    }

    /** PARK: at least partly in the alliance's LOADING ZONE (§10.5.4). Checks a grid of points on the robot. */
    boolean inLoadingZone(RobotPose r, Alliance a) {
        FieldSetup.Zone z = zone(a);
        if (z == null) return false;
        double lx = -r.forwardY(), ly = r.forwardX();
        for (int i = -4; i <= 4; i++) {
            for (int j = -4; j <= 4; j++) {
                double f = r.halfIn() * i / 4, l = r.halfIn() * j / 4;
                if (z.contains(r.x() + r.forwardX() * f + lx * l, r.y() + r.forwardY() * f + ly * l)) return true;
            }
        }
        return false;
    }

    private FieldSetup.Zone zone(Alliance a) {
        if (zones == null) return null;
        return a == Alliance.RED ? zones.red : zones.blue;
    }

    private static double[][] corners(RobotPose r) {
        double lx = -r.forwardY(), ly = r.forwardX(), h = r.halfIn();
        double[][] c = new double[4][];
        int k = 0;
        for (int f = -1; f <= 1; f += 2) for (int l = -1; l <= 1; l += 2)
            c[k++] = new double[]{r.x() + (r.forwardX() * f + lx * l) * h, r.y() + (r.forwardY() * f + ly * l) * h};
        return c;
    }

    /** Pieces in each upward CELL count at the end of the match; until then the score shows "if it ended now". */
    private void updateCells() {
        if (!clock.over()) updateCellsAlways();
    }

    private void updateCellsAlways() {
        for (Hive h : hives) score.of(h.alliance()).cellPieces = h.pieces();
    }

    private void publish() {
        if (!active()) return;
        int[][] state = new int[hives.size()][];
        for (int i = 0; i < hives.size(); i++) {
            Hive h = hives.get(i);
            state[i] = new int[]{h.upSide(), h.pollen(), h.nectar(), time < flashUntil[i] ? 1 : 0, h.pollenToTip()};
        }
        MatchScore.Tally red = score.of(Alliance.RED), blue = score.of(Alliance.BLUE);
        String banner = String.format("%s     RED %d   BLUE %d", clock.display(), red.total(), blue.total());
        String detail = String.format("red: %d TIP%s, %d in CELL   blue: %d TIP%s, %d in CELL",
                red.tips(), red.tips() == 1 ? "" : "S", red.cellPieces, blue.tips(), blue.tips() == 1 ? "" : "S", blue.cellPieces);
        snapshot = new Snapshot(banner, detail, state);
    }

    public Snapshot snapshot() { return snapshot; }
}
