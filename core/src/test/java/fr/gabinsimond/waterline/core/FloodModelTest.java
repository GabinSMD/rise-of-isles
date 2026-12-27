package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FloodModelTest {

    /** Cale creuse de 5x3x3 = 27 m³ avec un trou de 1 m² dans le flanc bas. */
    private static HullGrid holedHold() {
        HullGrid grid = new HullGrid(-3, -3, -3, 13, 11, 11);
        for (int x = 0; x < 5; x++) {
            for (int y = 0; y < 5; y++) {
                for (int z = 0; z < 5; z++) {
                    boolean shell = x == 0 || x == 4 || y == 0 || y == 4 || z == 0 || z == 4;
                    if (shell) {
                        grid.setSolid(x, y, z, true);
                    }
                }
            }
        }
        grid.setSolid(0, 1, 2, false); // brèche de 1 m² à hauteur y=1
        return grid;
    }

    @Test
    void breachDeepUnderwaterLetsWaterIn() {
        HullGrid grid = holedHold();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        assertEquals(1, c.breaches().size());

        Plane sea = Plane.horizontal(10.0); // brèche très profonde
        double after = FloodModel.tick(grid, c, sea, 0.0, 1.0, FloodConfig.defaults());
        assertTrue(after > 0.0, "une brèche immergée doit embarquer de l'eau");
    }

    @Test
    void breachAboveWaterTakesNothing() {
        HullGrid grid = holedHold();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Plane sea = Plane.horizontal(-50.0); // mer très en dessous
        double after = FloodModel.tick(grid, c, sea, 0.0, 1.0, FloodConfig.defaults());
        assertEquals(0.0, after, 1e-9);
    }

    @Test
    void matchesTorricelliExactly() {
        HullGrid grid = holedHold();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Breach b = c.breaches().get(0);

        // on place la mer 3 m au-dessus du centre de la brèche
        Plane sea = Plane.horizontal(b.centroidY() + 3.0);
        FloodConfig cfg = FloodConfig.defaults();

        double expectedQ = cfg.dischargeCoefficient() * b.area()
            * Math.sqrt(2 * cfg.gravity() * 3.0) * cfg.rateMultiplier();
        double after = FloodModel.tick(grid, c, sea, 0.0, 1.0, cfg);
        assertEquals(expectedQ, after, 1e-6);
    }

    @Test
    void floodingSlowsAsInternalWaterRises() {
        HullGrid grid = holedHold();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Plane sea = Plane.horizontal(6.0);
        FloodConfig cfg = FloodConfig.defaults();

        double firstStep = FloodModel.tick(grid, c, sea, 0.0, 1.0, cfg);
        double laterStep = FloodModel.tick(grid, c, sea, 10.0, 1.0, cfg) - 10.0;
        assertTrue(laterStep < firstStep,
            "la contre-pression intérieure doit réduire le débit");
    }

    @Test
    void waterDrainsOutWhenTheSeaIsBelowTheInternalLevel() {
        HullGrid grid = holedHold();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Plane sea = Plane.horizontal(0.0); // mer sous la brèche
        double after = FloodModel.tick(grid, c, sea, 12.0, 1.0, FloodConfig.defaults());
        assertTrue(after < 12.0, "une cale pleine au-dessus de la mer doit se vider");
    }

    @Test
    void waterNeverExceedsCompartmentVolume() {
        HullGrid grid = holedHold();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Plane sea = Plane.horizontal(1000.0); // totalement immergé
        double after = FloodModel.tick(grid, c, sea, 0.0, 3600.0, FloodConfig.defaults());
        assertEquals(c.volume(), after, 1e-9);
    }

    @Test
    void waterNeverGoesNegative() {
        HullGrid grid = holedHold();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Plane sea = Plane.horizontal(-1000.0);
        double after = FloodModel.tick(grid, c, sea, 2.0, 3600.0, FloodConfig.defaults());
        assertEquals(0.0, after, 1e-9);
    }

    @Test
    void intactCompartmentNeverFloods() {
        HullGrid grid = new HullGrid(-3, -3, -3, 11, 11, 11);
        for (int x = 0; x < 5; x++) {
            for (int y = 0; y < 5; y++) {
                for (int z = 0; z < 5; z++) {
                    boolean shell = x == 0 || x == 4 || y == 0 || y == 4 || z == 0 || z == 4;
                    if (shell) {
                        grid.setSolid(x, y, z, true);
                    }
                }
            }
        }
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Plane sea = Plane.horizontal(1000.0);
        assertEquals(0.0, FloodModel.tick(grid, c, sea, 0.0, 60.0, FloodConfig.defaults()), 1e-9);
    }

    @Test
    void pumpRemovesWaterAndStopsAtZero() {
        assertEquals(9.5, FloodModel.pump(10.0, 0.5, 1.0), 1e-9);
        assertEquals(0.0, FloodModel.pump(0.2, 0.5, 1.0), 1e-9);
    }

    @Test
    void pluggingABreachHalvesItsFlow() {
        HullGrid grid = holedHold();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Plane sea = Plane.horizontal(10.0);
        FloodConfig cfg = FloodConfig.defaults();

        double open = FloodModel.tick(grid, c, sea, 0.0, 1.0, cfg);
        double halfPlugged = FloodModel.tick(grid, c, sea, 0.0, 1.0, cfg, b -> b.area() * 0.5);
        assertEquals(open / 2.0, halfPlugged, 1e-9);
    }

    @Test
    void fullyPluggedBreachStopsTheFlood() {
        HullGrid grid = holedHold();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Plane sea = Plane.horizontal(10.0);
        double after = FloodModel.tick(grid, c, sea, 0.0, 60.0, FloodConfig.defaults(), b -> 0.0);
        assertEquals(0.0, after, 1e-9);
    }
}
