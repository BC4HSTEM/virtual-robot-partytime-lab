package org.bc4hstem.lab.game;

import com.google.gson.Gson;
import org.bc4hstem.lab.balls.FieldSetup;
import org.bc4hstem.lab.balls.Flight;
import org.bc4hstem.lab.mechanisms.flywheel.FlywheelModel;
import org.bc4hstem.lab.profile.ProfileLoader;
import org.bc4hstem.lab.profile.RobotProfile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * {@code ./gradlew :Simulation:hiveShotTable}: a first distance table for the launcher. For each distance from
 * the launcher to the upward CELL, it tries every flywheel speed (encoder ticks per second, what
 * {@code DcMotorEx.setVelocity} takes) and keeps the ones whose ball drops into the CELL, using the same
 * flywheel model, ball flight and CELL opening as the simulator.
 *
 * <p>It seeds the team's table; shots on the real robot replace it. It's only as right as the profile's wheel
 * numbers, the ball in {@code field.json}, and the CELL height assumption.
 */
public final class HiveShotTable {

    private static final double M_PER_IN = 0.0254;

    private HiveShotTable() { }

    /** The launcher: its flywheel and how the ball leaves the robot. */
    public record Shooter(FlywheelModel flywheel, double ballMassKg, double ballRadiusIn, double launchHeightIn, double launchAngleDeg) {

        /** From a robot profile's {@code balls} section and its launcher, with the ball from field.json. */
        public static Shooter of(RobotProfile p, FieldSetup field) {
            RobotProfile.Balls b = p.balls == null ? new RobotProfile.Balls() : p.balls;
            RobotProfile.Mechanism m = p.mechanisms.stream().filter(x -> x.name.equals(b.launcher) && "flywheel".equals(x.type)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("profile \"" + p.id + "\" has no flywheel named \"" + b.launcher + "\""));
            return new Shooter(FlywheelModel.fromProfile(m, p.batteryVoltsOrDefault()), field.ballMassG / 1000,
                    field.ballDiameterIn / 2, b.launchHeightIn, b.launchAngleDeg);
        }
    }

    /** One distance: the slowest and fastest speeds that score (NaN if none), ticks per second. */
    public record Row(double distanceIn, double minTicks, double maxTicks) {
        public boolean reachable() { return !Double.isNaN(minTicks); }

        /** Middle of the range: the most room for error either way. */
        public double targetTicks() { return (minTicks + maxTicks) / 2; }
    }

    /**
     * Does one shot go in? The launcher stands {@code distanceIn} from the upward CELL's center, in the direction
     * {@code bearingDeg} (0 = toward larger x, 90 = toward larger y), aimed straight at it, standing still.
     */
    public static boolean scores(Shooter s, Hive hive, double distanceIn, double bearingDeg, double ticksPerSecond) {
        double[] c = hive.upCellCenter();
        double b = Math.toRadians(bearingDeg);
        double lx = c[0] + distanceIn * Math.cos(b), ly = c[1] + distanceIn * Math.sin(b);
        double speed = s.flywheel().exitSpeedAt(ticksPerSecond, s.ballMassKg());
        double radiusM = s.ballRadiusIn() * M_PER_IN;
        Flight f = new Flight(lx * M_PER_IN, ly * M_PER_IN, Math.max(radiusM, s.launchHeightIn() * M_PER_IN), speed,
                Math.atan2(c[1] - ly, c[0] - lx), Math.toRadians(s.launchAngleDeg()), 0, 0, radiusM, s.ballMassKg());
        double opening = hive.config().openingHeightIn;
        for (int i = 0; i < 1000 && !f.landed(); i++) {
            double ax = f.x / M_PER_IN, ay = f.y / M_PER_IN, az = f.z / M_PER_IN;
            f.step(0.01);
            if (hive.catches(ax, ay, az, f.x / M_PER_IN, f.y / M_PER_IN, f.z / M_PER_IN, s.ballRadiusIn())) return true;
            if (f.vz < 0 && f.z / M_PER_IN < opening) return false;
        }
        return false;
    }

    /** Every speed from 0 to the flywheel's top speed, in steps of {@code stepTicks}: the range that scores. */
    public static Row row(Shooter s, Hive hive, double distanceIn, double bearingDeg, double stepTicks) {
        double top = s.flywheel().topTicksPerSecond();
        double min = Double.NaN, max = Double.NaN;
        for (double v = stepTicks; v <= top; v += stepTicks) {
            if (!scores(s, hive, distanceIn, bearingDeg, v)) continue;
            if (Double.isNaN(min)) min = v;
            max = v;
        }
        return new Row(distanceIn, min, max);
    }

    public static List<Row> table(Shooter s, Hive hive, double fromIn, double toIn, double everyIn, double bearingDeg, double stepTicks) {
        List<Row> rows = new ArrayList<>();
        for (double d = fromIn; d <= toIn + 1e-9; d += everyIn) rows.add(row(s, hive, d, bearingDeg, stepTicks));
        return rows;
    }

    public static String markdown(List<Row> rows) {
        StringBuilder sb = new StringBuilder("| Distance to upward CELL (in) | Min ticks/s | Target ticks/s | Max ticks/s |\n|---:|---:|---:|---:|\n");
        for (Row r : rows) {
            if (r.reachable()) sb.append(String.format("| %.0f | %.0f | %.0f | %.0f |%n", r.distanceIn(), r.minTicks(), r.targetTicks(), r.maxTicks()));
            else sb.append(String.format("| %.0f | out of reach | | |%n", r.distanceIn()));
        }
        return sb.toString();
    }

    /**
     * Args: profile path (or "-" for the bundled example), field.json path (or "-" for the manual's HIVE with
     * the default assumptions), then optional bearing in degrees (default -135: shooting at the red HIVE from the
     * bottom-left, red's side of the field).
     */
    public static void main(String[] args) throws IOException {
        RobotProfile p = args.length > 0 && !args[0].equals("-") ? ProfileLoader.load(Path.of(args[0])) : ProfileLoader.loadSelected();
        FieldSetup field = args.length > 1 && !args[1].equals("-") && Files.isRegularFile(Path.of(args[1]))
                ? new Gson().fromJson(Files.readString(Path.of(args[1])), FieldSetup.class) : new FieldSetup();
        if (field.hives == null) field.hives = new FieldSetup.Hives();
        double bearing = args.length > 2 ? Double.parseDouble(args[2]) : -135;
        Shooter s;
        try {
            s = Shooter.of(p, field);
        } catch (IllegalArgumentException e) {
            System.out.println("Partytime lab: " + e.getMessage() + ". Pick a robot with a launcher: -Plab.profile=<id>");
            return;
        }
        Hive hive = new Hive(Alliance.RED, field.hives, field.hives.red);
        double[] c = hive.upCellCenter();
        System.out.printf("Partytime lab: launcher distance table for \"%s\": %s, top speed %.0f ticks/s on %.1f V%n",
                p.name, p.balls == null ? "launcher" : p.balls.launcher, s.flywheel().topTicksPerSecond(), p.batteryVoltsOrDefault());
        System.out.printf("Ball %.1f in, %.0f g; leaves %.0f in up at %.0f°. Red HIVE upward CELL at (%.2f, %.2f) Pedro in, opening %.0f in up (assumption), %.0f × %.0f in.%n",
                field.ballDiameterIn, field.ballMassG, s.launchHeightIn(), s.launchAngleDeg(), c[0], c[1],
                field.hives.openingHeightIn, field.hives.openingLengthIn, field.hives.openingWidthIn);
        System.out.printf("Robot standing still, shooting from bearing %.0f° (0 = from larger x, -90 = from smaller y, -135 = from the bottom-left). Distance: launcher to the CELL's center, flat on the floor.%n%n", bearing);
        System.out.print(markdown(table(s, hive, 24, 132, 12, bearing, 5)));
        System.out.println("\nSeed values only: confirm each row with real shots and replace them.");
    }
}
