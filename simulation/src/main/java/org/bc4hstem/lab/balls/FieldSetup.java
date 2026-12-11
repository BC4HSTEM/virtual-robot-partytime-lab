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

    public static final class Spot {
        public double x, y;

        public Spot() { }

        public Spot(double x, double y) { this.x = x; this.y = y; }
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
        return p;
    }
}
