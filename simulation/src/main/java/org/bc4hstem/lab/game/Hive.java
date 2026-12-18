package org.bc4hstem.lab.game;

import org.bc4hstem.lab.balls.FieldSetup;

/**
 * One BioBuzz HIVE: a see-saw with two CELLS, one up and one down (Competition Manual §9.6). Pieces
 * LAUNCHED into the upward CELL stay there. When it is heavy enough, the HIVE TIPS: the other CELL becomes the
 * upward one, and what was in the old one spills out onto the tiles (§10.5.1, G409).
 *
 * <p>Plain Java in Pedro inches (origin bottom-left of the field picture, z = height above the tiles), so it can
 * be unit-tested without the simulator. Not thread-safe: {@link HiveGame} owns it on the physics thread.
 */
public final class Hive {

    private final Alliance alliance;
    private final FieldSetup.Hives cfg;
    private final double x, y;
    private final boolean alongX;
    private final int startUp;
    private final int audienceCell;

    private int up;              // -1 or +1: which CELL is up now
    private int pollen, nectar;  // in the upward CELL (the downward CELL is always empty: things fall out)
    private int tips;

    public Hive(Alliance alliance, FieldSetup.Hives cfg, FieldSetup.Hive where) {
        this.alliance = alliance;
        this.cfg = cfg;
        this.x = where.x;
        this.y = where.y;
        this.alongX = !"y".equals(where.cellAxis);
        this.startUp = where.upCell >= 0 ? 1 : -1;
        this.audienceCell = where.audienceCell >= 0 ? 1 : -1;
        reset();
    }

    /** Back to the start of a match: the starting CELL up, holding its NECTAR. */
    public void reset() {
        up = startUp;
        pollen = cfg.startPollen;
        nectar = cfg.startNectar;
        tips = 0;
    }

    public Alliance alliance() { return alliance; }

    public double x() { return x; }

    public double y() { return y; }

    public boolean cellsAlongX() { return alongX; }

    /** -1 or +1: the CELL nearer the audience (its AprilTags are the AUDIENCE cluster). */
    public int audienceCell() { return audienceCell; }

    public FieldSetup.Hives config() { return cfg; }

    /** -1 or +1: which CELL is up (toward smaller or larger x, or y). */
    public int upSide() { return up; }

    public int pollen() { return pollen; }

    public int nectar() { return nectar; }

    /** Pieces in the upward CELL now. Each is worth 2 points if it's still there at the end (§10.5.5). */
    public int pieces() { return pollen + nectar; }

    public int tips() { return tips; }

    /** How heavy the upward CELL is, counted in POLLEN (NECTAR weighs {@code nectarAsPollen}). */
    public double load() { return pollen + nectar * cfg.nectarAsPollen; }

    /** POLLEN still needed to TIP, rounded up. */
    public int pollenToTip() { return (int) Math.ceil(cfg.tipAtPollen - load() - 1e-9); }

    /** Center of a CELL seen from above, Pedro inches: side -1 or +1. */
    public double[] cellCenter(int side) {
        double off = side * cfg.cellSpacingIn / 2;
        return alongX ? new double[]{x + off, y} : new double[]{x, y + off};
    }

    public double[] upCellCenter() { return cellCenter(up); }

    /**
     * Does a ball moving from a to b (Pedro inches, z = height in inches) drop into the upward CELL? It must come
     * down through the opening's height inside the opening, clear of the rim by its own radius. Balls going up,
     * or hitting the sides, don't count (G417 calls launching into a CELL's sides or bottom out).
     */
    public boolean catches(double ax, double ay, double az, double bx, double by, double bz, double radiusIn) {
        double h = cfg.openingHeightIn;
        if (!(az >= h && bz < h)) return false;
        double t = (az - h) / (az - bz);
        double cx = ax + t * (bx - ax), cy = ay + t * (by - ay);
        double[] c = upCellCenter();
        double along = alongX ? cx - c[0] : cy - c[1];
        double across = alongX ? cy - c[1] : cx - c[0];
        return Math.abs(along) <= cfg.openingLengthIn / 2 - radiusIn && Math.abs(across) <= cfg.openingWidthIn / 2 - radiusIn;
    }

    /**
     * A piece landed in the upward CELL. Returns the TIP if that was enough to tip the HIVE, else null.
     *
     * @param isNectar true for NECTAR, false for POLLEN
     */
    public Tip add(boolean isNectar) {
        if (isNectar) nectar++; else pollen++;
        if (load() < cfg.tipAtPollen - 1e-9) return null;
        double[] spillAt = upCellCenter();
        Tip tip = new Tip(pollen, nectar, spillAt[0], spillAt[1]);
        up = -up;
        pollen = 0;
        nectar = 0;
        tips++;
        return tip;
    }

    /** A TIP: what spilled out of the CELL that turned down, and where (Pedro inches, under that CELL). */
    public record Tip(int pollen, int nectar, double x, double y) { }
}
