package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

class WaterLedgerTest {

    private static HullGrid twinHolds() {
        HullGrid grid = new HullGrid(-3, -3, -3, 13, 9, 9);
        for (int x = 0; x < 7; x++) {
            for (int y = 0; y < 3; y++) {
                for (int z = 0; z < 3; z++) {
                    boolean shell = x == 0 || x == 6 || y == 0 || y == 2 || z == 0 || z == 2;
                    if (shell || x == 3) {
                        grid.setSolid(x, y, z, true);
                    }
                }
            }
        }
        return grid;
    }

    private static List<Compartment> ordered(HullGrid grid) {
        List<Compartment> comps = CompartmentDetector.detect(grid, 1);
        comps.sort((a, b) -> Double.compare(a.centroidX(), b.centroidX()));
        return comps;
    }

    @Test
    void captureRecordsTheSumpOfEachCompartment() {
        List<Compartment> comps = ordered(twinHolds());
        List<WaterLedger.Entry> entries = WaterLedger.capture(comps, new double[] {2.0, 1.0});

        assertEquals(2, entries.size());
        assertEquals(1, entries.get(0).sumpX());
        assertEquals(1, entries.get(0).sumpY());
        assertEquals(1, entries.get(0).sumpZ());
        assertEquals(2.0, entries.get(0).volume(), 1e-9);
        assertEquals(4, entries.get(1).sumpX());
        assertEquals(1.0, entries.get(1).volume(), 1e-9);
    }

    @Test
    void captureSkipsDryCompartments() {
        List<Compartment> comps = ordered(twinHolds());
        assertEquals(1, WaterLedger.capture(comps, new double[] {0.0, 1.0}).size());
    }

    @Test
    void restoreRoundTripsThroughTheSump() {
        List<Compartment> comps = ordered(twinHolds());
        double[] water = {2.0, 1.0};
        double[] back = WaterLedger.restore(comps, WaterLedger.capture(comps, water));
        assertEquals(2.0, back[0], 1e-9);
        assertEquals(1.0, back[1], 1e-9);
    }

    @Test
    void restoreIgnoresEntriesWithNoMatchingCompartment() {
        List<Compartment> comps = ordered(twinHolds());
        List<WaterLedger.Entry> stale = List.of(new WaterLedger.Entry(99, 99, 99, 5.0));
        double[] back = WaterLedger.restore(comps, stale);
        assertEquals(0.0, back[0], 1e-9);
        assertEquals(0.0, back[1], 1e-9);
    }

    @Test
    void restoreClampsToCompartmentCapacity() {
        // Une cloison reposée peut rendre un compartiment plus petit que son eau sauvegardée
        List<Compartment> comps = ordered(twinHolds());
        List<WaterLedger.Entry> entries = List.of(new WaterLedger.Entry(1, 1, 1, 500.0));
        double[] back = WaterLedger.restore(comps, entries);
        assertEquals(2.0, back[0], 1e-9, "jamais plus d'eau que le volume du compartiment");
    }

    @Test
    void captureRejectsMismatchedArrays() {
        List<Compartment> comps = ordered(twinHolds());
        assertThrows(IllegalArgumentException.class,
            () -> WaterLedger.capture(comps, new double[] {1.0}));
    }
}
