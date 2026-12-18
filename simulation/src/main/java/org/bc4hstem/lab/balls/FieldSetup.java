package org.bc4hstem.lab.balls;

import com.google.gson.Gson;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * The season's game pieces: what they're like and where they start. Read from the season repo's
 * {@code field/field.json} (same for every robot). Positions are Pedro coordinates in inches:
 * origin at the bottom-left corner of the simulator's field picture, 0..144.
 */
public final class FieldSetup {
    public String game;
    /** What the team calls a game piece, used in messages, e.g. "pollen". */
    public String ballName = "ball";
    public double ballDiameterIn = 5;
    public double ballMassG = 75;
    public String ballColor = "#f6c945";
    public List<Spot> balls = new ArrayList<>();
    public String notes;
    /** The goals (BioBuzz HIVES). Leave out for a field without goals: nothing scores. */
    public Hives hives;
    /** Where each alliance PARKS. Leave out and PARK isn't scored. */
    public LoadingZones loadingZones;

    public static final class Spot {
        public double x, y;

        public Spot() { }

        public Spot(double x, double y) { this.x = x; this.y = y; }
    }

    /**
     * The HIVE structure in the middle of the field: one red and one blue HIVE, each a see-saw with two
     * CELLS. Sizes are from the Competition Manual §9.6; positions are measured off the simulator's field
     * picture (virtual_robot's biobuzz648.bmp, drawn from the official field). The ones marked "assumption"
     * are in neither and are best guesses to change when the team measures a real HIVE.
     */
    public static final class Hives {
        /** Pivot axis height above the tiles (§9.6.1: 43.95 in). Drawn only; the opening height is what counts. */
        public double pivotHeightIn = 43.95;
        /**
         * Center to center distance between the two CELLS of one HIVE, seen from above: 27.2 in on the field
         * picture. (§9.6.2 says the CELLS are "about 18.8 in apart", which looks like a gap measured another way.)
         */
        public double cellSpacingIn = 27.2;
        /** CELL opening, across the HIVE (§9.6.2: about 20 in wide). */
        public double openingWidthIn = 20;
        /** CELL opening, along the HIVE (§9.6.2: about 14 in "tall": tilted up it lies roughly flat). */
        public double openingLengthIn = 14;
        /** Assumption: height of the upward CELL's opening above the tiles. Not in the manual. */
        public double openingHeightIn = 50;
        /**
         * The HIVE tips when its upward CELL weighs this many POLLEN (§9.6 only says "enough"). Team rule: 8 POLLEN tip
         * an empty CELL, and 4 POLLEN tip the starting CELL with its 2 NECTAR, so a NECTAR weighs 2 POLLEN.
         */
        public double tipAtPollen = 8;
        /** How heavy a NECTAR is, counted in POLLEN (team rule: 2, so the 2 starting NECTAR weigh 4). */
        public double nectarAsPollen = 2;
        /** POLLEN preloaded in each upward CELL at the start (none in the manual). */
        public int startPollen = 0;
        /** NECTAR in each upward CELL at the start (the game manual: 2). */
        public int startNectar = 2;
        /**
         * Assumption: on a TIP the pieces in the CELL that turns down spill onto the tiles below it (G409 talks
         * about pieces that "spill out of a TIPPED HIVE"). POLLEN becomes field pieces again; NECTAR isn't simulated
         * on the floor.
         */
        public boolean spillOnTip = true;
        /** The frame's footprint (§9.6.1: 49.46 in wide, 38.95 in deep). Drawn only. */
        public double frameWidthIn = 49.46;
        public double frameDepthIn = 38.95;
        /**
         * Where each HIVE's pivot is (Pedro inches) and which way its CELLS lie. From the field picture: red on
         * the left, blue on the right, CELLS along y. The CELL pointing at a FLOWER starts down (§10.3.1), so
         * red's lower CELL and blue's upper CELL start up, holding the NECTAR.
         */
        public Hive red = new Hive(59.2, 75.0, "y", -1);
        public Hive blue = new Hive(85.0, 69.5, "y", 1);
        public String notes;
    }

    public static final class Hive {
        public double x, y;
        /** The line the two CELLS lie on: "x" (left-right on screen) or "y" (up-down). */
        public String cellAxis = "y";
        /** Which CELL is up at the start: -1 = the one toward smaller x (or y), +1 = toward larger. */
        public int upCell = -1;
        /**
         * Which CELL is nearer the audience: -1 or +1 like {@code upCell}. Its AprilTags are the AUDIENCE cluster
         * (red 34–37, blue 38–41); the other CELL's are the SCORING cluster (red 30–33, blue 42–45). Check on the field.
         */
        public int audienceCell = -1;

        public Hive() { }

        public Hive(double x, double y, String cellAxis, int upCell) { this.x = x; this.y = y; this.cellAxis = cellAxis; this.upCell = upCell; }
    }

    /** The LOADING ZONES on the field picture: red on the left wall, blue on the right (§9.3: about 23 × 11 in). */
    public static final class LoadingZones {
        public Zone red = new Zone(0, 96.5, 12, 22.5);
        public Zone blue = new Zone(132, 25, 12, 22.5);
    }

    /** A rectangle on the tiles, Pedro inches: corner (x, y), width along x, height along y. */
    public static final class Zone {
        public double x, y, width, height;

        public Zone() { }

        public Zone(double x, double y, double width, double height) { this.x = x; this.y = y; this.width = width; this.height = height; }

        public boolean contains(double px, double py) { return px >= x && px <= x + width && py >= y && py <= y + height; }
    }

    public static final String PROPERTY = "lab.field";

    /** The field file named by {@code -Dlab.field}, or an empty field if there is none. */
    public static FieldSetup loadSelected() {
        String path = System.getProperty(PROPERTY);
        if (path == null || path.isBlank()) return new FieldSetup();
        try {
            FieldSetup f = new Gson().fromJson(Files.readString(Path.of(path)), FieldSetup.class);
            List<String> problems = f.validate();
            if (!problems.isEmpty()) {
                System.out.println("Partytime lab: " + path + " has problems, so the field starts empty:\n  " + String.join("\n  ", problems));
                return new FieldSetup();
            }
            return f;
        } catch (IOException | RuntimeException e) {
            System.out.println("Partytime lab: can't read " + path + " (" + e.getMessage() + "), so the field starts empty");
            return new FieldSetup();
        }
    }

    public List<String> validate() {
        List<String> p = new ArrayList<>();
        if (!(ballDiameterIn > 0.5 && ballDiameterIn <= 12)) p.add("ballDiameterIn: between 0.5 and 12");
        if (!(ballMassG > 0 && ballMassG <= 2000)) p.add("ballMassG: between 0 and 2000");
        if (ballColor == null || !ballColor.matches("#[0-9a-fA-F]{6}")) p.add("ballColor: a color like #f6c945");
        if (balls == null) balls = new ArrayList<>();
        for (int i = 0; i < balls.size(); i++) {
            Spot s = balls.get(i);
            if (s == null || s.x < 0 || s.x > 144 || s.y < 0 || s.y > 144) p.add("balls[" + i + "]: x and y between 0 and 144 (Pedro inches)");
        }
        if (hives != null) {
            Hives h = hives;
            if (!(h.openingWidthIn > ballDiameterIn && h.openingWidthIn <= 60)) p.add("hives.openingWidthIn: wider than a ball, at most 60");
            if (!(h.openingLengthIn > ballDiameterIn && h.openingLengthIn <= 60)) p.add("hives.openingLengthIn: longer than a ball, at most 60");
            if (!(h.openingHeightIn > 0 && h.openingHeightIn <= 120)) p.add("hives.openingHeightIn: between 0 and 120");
            if (!(h.cellSpacingIn > 0 && h.cellSpacingIn <= 60)) p.add("hives.cellSpacingIn: between 0 and 60");
            if (!(h.tipAtPollen >= 1 && h.tipAtPollen <= 50)) p.add("hives.tipAtPollen: between 1 and 50");
            if (!(h.nectarAsPollen >= 0 && h.nectarAsPollen <= 10)) p.add("hives.nectarAsPollen: 0 to 10");
            if (h.startNectar < 0 || h.startPollen < 0 || h.startPollen + h.startNectar * h.nectarAsPollen >= h.tipAtPollen)
                p.add("hives.startNectar, startPollen: at least 0, and lighter than tipAtPollen together");
            hive(p, "hives.red", h.red);
            hive(p, "hives.blue", h.blue);
        }
        if (loadingZones != null) {
            zone(p, "loadingZones.red", loadingZones.red);
            zone(p, "loadingZones.blue", loadingZones.blue);
        }
        return p;
    }

    private static void hive(List<String> p, String name, Hive h) {
        if (h == null) { p.add(name + ": missing"); return; }
        if (h.x < 0 || h.x > 144 || h.y < 0 || h.y > 144) p.add(name + ": x and y between 0 and 144 (Pedro inches)");
        if (!"x".equals(h.cellAxis) && !"y".equals(h.cellAxis)) p.add(name + ".cellAxis: \"x\" or \"y\"");
        if (h.upCell != -1 && h.upCell != 1) p.add(name + ".upCell: -1 or 1");
    }

    private static void zone(List<String> p, String name, Zone z) {
        if (z == null) return;
        if (z.x < 0 || z.y < 0 || !(z.width > 0) || !(z.height > 0) || z.x + z.width > 144 || z.y + z.height > 144)
            p.add(name + ": x, y, width, height inside the field (Pedro inches, 0-144)");
    }
}
