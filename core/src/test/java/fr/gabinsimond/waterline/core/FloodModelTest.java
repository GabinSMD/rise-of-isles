package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FloodModelTest {

    /** Sans plafond : ici on vérifie l'écoulement lui-même. */
    private static final FloodConfig OPEN = new FloodConfig(0.6, 9.81, 0.15, 1e-3, 0);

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
        double after = FloodModel.tick(grid, c, sea, 0.0, 1.0, OPEN);
        assertTrue(after > 0.0, "une brèche immergée doit embarquer de l'eau");
    }

    @Test
    void breachAboveWaterTakesNothing() {
        HullGrid grid = holedHold();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Plane sea = Plane.horizontal(-50.0); // mer très en dessous
        double after = FloodModel.tick(grid, c, sea, 0.0, 1.0, OPEN);
        assertEquals(0.0, after, 1e-9);
    }

    @Test
    void matchesTorricelliExactly() {
        HullGrid grid = holedHold();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Breach b = c.breaches().get(0);

        // on place la mer 3 m au-dessus du centre de la brèche
        Plane sea = Plane.horizontal(b.centroidY() + 3.0);
        FloodConfig cfg = OPEN;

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
        FloodConfig cfg = OPEN;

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
        double after = FloodModel.tick(grid, c, sea, 12.0, 1.0, OPEN);
        assertTrue(after < 12.0, "une cale pleine au-dessus de la mer doit se vider");
    }

    @Test
    void waterNeverExceedsCompartmentVolume() {
        HullGrid grid = holedHold();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Plane sea = Plane.horizontal(1000.0); // totalement immergé
        double after = FloodModel.tick(grid, c, sea, 0.0, 3600.0, OPEN);
        assertEquals(c.volume(), after, 1e-9);
    }

    @Test
    void waterNeverGoesNegative() {
        HullGrid grid = holedHold();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Plane sea = Plane.horizontal(-1000.0);
        double after = FloodModel.tick(grid, c, sea, 2.0, 3600.0, OPEN);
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
        assertEquals(0.0, FloodModel.tick(grid, c, sea, 0.0, 60.0, OPEN), 1e-9);
    }

    @Test
    void pumpRemovesWaterAndStopsAtZero() {
        assertEquals(9.5, FloodModel.pump(10.0, 0.5, 1.0), 1e-9);
        assertEquals(0.0, FloodModel.pump(0.2, 0.5, 1.0), 1e-9);
    }

    /** Une cale de 216 m³, percée ou non à un bloc du fond. */
    private static HullGrid grandeCale(boolean percee) {
        HullGrid grid = new HullGrid(-3, -3, -3, 17, 14, 14);
        for (int x = 0; x < 8; x++) {
            for (int y = 0; y < 8; y++) {
                for (int z = 0; z < 8; z++) {
                    boolean shell = x == 0 || x == 7 || y == 0 || y == 7 || z == 0 || z == 7;
                    grid.setSolid(x, y, z, shell && !(percee && x == 0 && y == 1 && z == 3));
                }
            }
        }
        return grid;
    }

    @Test
    void lesPompesDuBordSeNoientAuTiersTantQueLaMerEntre() {
        FloodConfig pumps = FloodConfig.defaults();
        FloodConfig none = new FloodConfig(pumps.dischargeCoefficient(), pumps.gravity(), pumps.rateMultiplier(),
            pumps.fillSeconds(), 0);
        HullGrid grid = grandeCale(true);
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Plane sea = Plane.horizontal(7.0);
        assertTrue(FloodModel.tick(grid, c, sea, 60, 1, pumps) < FloodModel.tick(grid, c, sea, 60, 1, none), "sous le tiers");
        assertEquals(FloodModel.tick(grid, c, sea, 80, 1, none), FloodModel.tick(grid, c, sea, 80, 1, pumps), 1e-9);

        HullGrid mended = grandeCale(false);
        Compartment dry = CompartmentDetector.detect(mended, 1).get(0);
        assertTrue(FloodModel.tick(mended, dry, sea, 80, 1, pumps) < 80, "rebouchée, elles repartent");
    }

    @Test
    void unMatelotALaPompeNeTientPasUneCaleEventree() {
        Compartment c = CompartmentDetector.detect(holedHold(), 1).get(0);
        FloodConfig cfg = FloodConfig.defaults();
        double second = FloodModel.stroke(1.25, c, Plane.horizontal(10.0), cfg);
        assertEquals(0.25 * c.volume() / cfg.fillSeconds(), second, 1e-9);
        assertEquals(1.25, FloodModel.stroke(1.25, c, Plane.horizontal(-10.0), cfg), 1e-9, "au sec, il vide à plein");
    }

    @Test
    void pluggingABreachHalvesItsFlow() {
        HullGrid grid = holedHold();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Plane sea = Plane.horizontal(10.0);
        FloodConfig cfg = OPEN;

        double open = FloodModel.tick(grid, c, sea, 0.0, 1.0, cfg);
        double halfPlugged = FloodModel.tick(grid, c, sea, 0.0, 1.0, cfg, b -> b.area() * 0.5);
        assertEquals(open / 2.0, halfPlugged, 1e-9);
    }

    @Test
    void fullyPluggedBreachStopsTheFlood() {
        HullGrid grid = holedHold();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Plane sea = Plane.horizontal(10.0);
        double after = FloodModel.tick(grid, c, sea, 0.0, 60.0, OPEN, b -> 0.0);
        assertEquals(0.0, after, 1e-9);
    }

    @Test
    void theShipsPumpsEmptyAHoldOnceItIsTight() {
        HullGrid grid = holedHold();
        grid.setSolid(0, 1, 2, true);
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        FloodConfig cfg = new FloodConfig(0.6, 9.81, 0.15, 100, 400);
        assertTrue(FloodModel.tick(grid, c, Plane.horizontal(10), c.volume(), 100, cfg) < 0.76 * c.volume());
        assertEquals(0, FloodModel.tick(grid, c, Plane.horizontal(10), 0.01, 100, cfg), 1e-9);
    }

    @Test
    void theSwellEntersAShotHoleButNotAHatch() {
        HullGrid grid = holedHold();
        Compartment hatch = CompartmentDetector.detect(grid, 1).get(0);
        Compartment shot = CompartmentDetector.detect(grid, 1, new int[] {grid.index(0, 1, 2)}).get(0);
        Plane justBelow = Plane.horizontal(hatch.breaches().get(0).centroidY() - 0.5);
        assertEquals(0, FloodModel.tick(grid, hatch, justBelow, 0, 1, OPEN), 1e-9);
        assertTrue(FloodModel.tick(grid, shot, justBelow, 0, 1, OPEN) > 0);
        Plane farBelow = Plane.horizontal(hatch.breaches().get(0).centroidY() - 2);
        assertEquals(0, FloodModel.tick(grid, shot, farBelow, 0, 1, OPEN), 1e-9);
    }

    @Test
    void aGapingHoldStillTakesItsTimeToFill() {
        HullGrid grid = holedHold();
        for (int z = 1; z <= 3; z++) {
            grid.setSolid(0, 1, z, false);
            grid.setSolid(4, 1, z, false);
        }
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        FloodConfig cfg = new FloodConfig(0.6, 9.81, 5, 100, 0);
        double water = 0;
        for (int tick = 0; tick < 90 * 20; tick++) {
            water = FloodModel.tick(grid, c, Plane.horizontal(50), water, 0.05, cfg);
        }
        assertEquals(0.9 * c.volume(), water, 1e-6);
    }
}
