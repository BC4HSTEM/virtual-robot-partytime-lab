package org.bc4hstem.lab.game;

import org.bc4hstem.lab.balls.FieldSetup;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** One HIVE: which balls drop into its upward CELL, and how it TIPS. */
class HiveTest {

    private static final double R = 1.4;   // a 2.8 in POLLEN

    private static Hive redHive() {
        return new Hive(Alliance.RED, new FieldSetup.Hives(), new FieldSetup.Hives().red);
    }

    @Test
    void theStartingCellIsUpAndHoldsThreeNectarAndFourPollen() {
        Hive h = redHive();
        assertEquals(-1, h.upSide());
        assertArrayEquals(new double[]{59.2, 75.0 - 13.6}, h.upCellCenter(), 1e-9, "red's lower CELL, 27.2 / 2 in below the pivot");
        assertEquals(3, h.nectar());
        assertEquals(4, h.pollen(), "4 POLLEN are preloaded");
        assertEquals(0, h.tips());
    }

    @Test
    void aBallComingDownThroughTheOpeningIsCaught() {
        Hive h = redHive();
        double[] c = h.upCellCenter();
        assertTrue(h.catches(c[0] - 2, c[1], 52, c[0] + 2, c[1], 48, R));
    }

    @Test
    void aBallGoingUpThroughTheOpeningIsNotCaught() {
        Hive h = redHive();
        double[] c = h.upCellCenter();
        assertFalse(h.catches(c[0], c[1], 48, c[0], c[1], 52, R));
    }

    @Test
    void theRimStopsBallsThatDontClearIt() {
        Hive h = redHive();
        double[] c = h.upCellCenter();
        // across the HIVE (x here) the opening is 20 in: the center must stay 1.4 in inside the 10 in half-width
        assertTrue(h.catches(c[0] + 8.5, c[1], 51, c[0] + 8.5, c[1], 49, R));
        assertFalse(h.catches(c[0] + 9, c[1], 51, c[0] + 9, c[1], 49, R), "hits the rim");
        // along the HIVE (y) it is 14 in
        assertTrue(h.catches(c[0], c[1] + 5.5, 51, c[0], c[1] + 5.5, 49, R));
        assertFalse(h.catches(c[0], c[1] + 6, 51, c[0], c[1] + 6, 49, R), "hits the rim");
    }

    @Test
    void theDownwardCellCatchesNothing() {
        Hive h = redHive();
        double[] down = h.cellCenter(1);
        assertFalse(h.catches(down[0], down[1], 51, down[0], down[1], 49, R));
    }

    @Test
    void itTipsWhenTheCellHoldsEnoughAndTheOtherCellComesUp() {
        Hive h = redHive();
        assertNull(h.add(false));
        assertNull(h.add(false));
        assertNull(h.add(false));
        assertEquals(1, h.pollenToTip());
        Hive.Tip tip = h.add(false);   // 4 preloaded + 4 scored = 8
        assertNotNull(tip);
        assertEquals(8, tip.pollen());
        assertEquals(3, tip.nectar());
        assertEquals(75.0 - 13.6, tip.y(), 1e-9, "spills under the CELL that turned down");
        assertEquals(1, h.upSide());
        assertEquals(0, h.pieces(), "the new upward CELL starts empty");
        assertEquals(1, h.tips());
        double[] c = h.upCellCenter();
        assertTrue(h.catches(c[0], c[1], 51, c[0], c[1], 49, R), "balls now go into the other CELL");
        for (int i = 0; i < 7; i++) assertNull(h.add(false));
        assertNotNull(h.add(false), "an empty CELL needs 8 POLLEN to tip back");
        assertEquals(-1, h.upSide());
        assertEquals(2, h.tips());
    }

    @Test
    void resetPutsTheStartBack() {
        Hive h = redHive();
        for (int i = 0; i < 4; i++) h.add(false);
        h.reset();
        assertEquals(-1, h.upSide());
        assertEquals(7, h.pieces());
        assertEquals(0, h.tips());
    }

    @Test
    void cellsCanLieAlongX() {
        FieldSetup.Hives cfg = new FieldSetup.Hives();
        Hive h = new Hive(Alliance.BLUE, cfg, new FieldSetup.Hive(72, 72, "x", 1));
        assertArrayEquals(new double[]{72 + 13.6, 72}, h.upCellCenter(), 1e-9);
        assertTrue(h.catches(85.6, 72 + 8.5, 51, 85.6, 72 + 8.5, 49, R), "20 in across is now along y");
    }

    @Test
    void fieldFileChecksTheHives() {
        FieldSetup f = new FieldSetup();
        f.hives = new FieldSetup.Hives();
        f.loadingZones = new FieldSetup.LoadingZones();
        assertEquals(java.util.List.of(), f.validate(), "the defaults are valid");
        f.hives.red.cellAxis = "z";
        f.hives.blue.upCell = 0;
        f.hives.tipAtPollen = 4;
        f.loadingZones.red = new FieldSetup.Zone(130, 0, 23, 11);
        assertEquals(java.util.List.of("hives.startNectar, startPollen: at least 0, and lighter than tipAtPollen together",
                "hives.red.cellAxis: \"x\" or \"y\"", "hives.blue.upCell: -1 or 1",
                "loadingZones.red: x, y, width, height inside the field (Pedro inches, 0-144)"), f.validate());
    }

    @Test
    void theExampleFieldFileIsValidAndMatchesTheDefaults() throws java.io.IOException {
        java.nio.file.Path file = java.nio.file.Path.of("../profiles/field-biobuzz.example.json");
        FieldSetup f = new com.google.gson.Gson().fromJson(java.nio.file.Files.readString(file), FieldSetup.class);
        assertEquals(java.util.List.of(), f.validate());
        FieldSetup.Hives d = new FieldSetup.Hives();
        assertEquals(d.red.x, f.hives.red.x);
        assertEquals(d.blue.y, f.hives.blue.y);
        assertEquals(d.cellSpacingIn, f.hives.cellSpacingIn);
        assertEquals(new FieldSetup.LoadingZones().blue.y, f.loadingZones.blue.y);
    }

    @Test
    void nectarCanBeGivenAWeight() {
        FieldSetup.Hives cfg = new FieldSetup.Hives();
        cfg.startPollen = 0;
        cfg.nectarAsPollen = 4.0 / 3.0;   // if NECTAR turns out to count: 3 starting NECTAR weigh 4 POLLEN
        Hive h = new Hive(Alliance.RED, cfg, cfg.red);
        for (int i = 0; i < 3; i++) assertNull(h.add(false));
        assertNotNull(h.add(true), "3 + 1 NECTAR weigh 5.33 POLLEN; with 3 POLLEN that is past 8");
    }

    @Test
    void theDefaultsAreTheTeamRule() {
        Hive h = redHive();
        assertEquals(4, h.pollenToTip(), "8 to TIP, 4 preloaded; NECTAR doesn't count");
        assertEquals(7, h.pieces());
        assertNull(h.add(true), "a NECTAR doesn't bring the TIP closer");
        assertEquals(4, h.pollenToTip());
    }
}
