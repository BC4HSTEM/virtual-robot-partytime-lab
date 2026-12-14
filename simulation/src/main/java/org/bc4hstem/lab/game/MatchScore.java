package org.bc4hstem.lab.game;

import java.util.EnumMap;
import java.util.Map;

/**
 * Points for each alliance (Competition Manual §10.5.5, Table 10-3). What the simulator scores: LEAVE, PARK
 * (AUTO and end of match), HIVE TIPS (AUTO if finished before TELEOP), and pieces left in an upward CELL.
 * Not scored: FLOWERS, the bottom NECTAR bonus, GARDENS, penalties.
 */
public final class MatchScore {

    public static final int LEAVE = 3;
    public static final int PARK = 5;
    public static final int TIP = 20;
    public static final int CELL_PIECE = 2;

    /** One alliance's tally. */
    public static final class Tally {
        public boolean leave, autoPark, park;
        public int autoTips, teleopTips;
        /** Pieces in the alliance's upward CELL: worth points at the end of the match. */
        public int cellPieces;

        public int autoPoints() { return (leave ? LEAVE : 0) + (autoPark ? PARK : 0) + autoTips * TIP; }

        public int teleopPoints() { return teleopTips * TIP + (park ? PARK : 0) + cellPieces * CELL_PIECE; }

        public int total() { return autoPoints() + teleopPoints(); }

        public int tips() { return autoTips + teleopTips; }
    }

    private final Map<Alliance, Tally> tallies = new EnumMap<>(Alliance.class);

    public MatchScore() { reset(); }

    public void reset() {
        for (Alliance a : Alliance.values()) tallies.put(a, new Tally());
    }

    public Tally of(Alliance a) { return tallies.get(a); }

    /** A HIVE of this alliance's color TIPPED during the given period. */
    public void tip(Alliance a, MatchClock.Period period) {
        if (period == MatchClock.Period.AUTO) of(a).autoTips++;
        else if (period == MatchClock.Period.TELEOP) of(a).teleopTips++;
    }

    public int total(Alliance a) { return of(a).total(); }
}
