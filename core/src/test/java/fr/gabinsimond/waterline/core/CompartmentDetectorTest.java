package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class CompartmentDetectorTest {

    /** Coque 7x3x3 avec cloison pleine en x=3 : deux cales de 2 voxels. */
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

    @Test
    void findsTwoCompartmentsSeparatedByABulkhead() {
        List<Compartment> comps = CompartmentDetector.detect(twinHolds(), 1);
        assertEquals(2, comps.size());
        for (Compartment c : comps) {
            assertEquals(2.0, c.volume(), 1e-9);
        }
    }

    @Test
    void computesCentroidAtVoxelCentres() {
        List<Compartment> comps = CompartmentDetector.detect(twinHolds(), 1);
        Compartment left = comps.stream().min((a, b) -> Double.compare(a.centroidX(), b.centroidX())).orElseThrow();
        // voxels x=1 et x=2, y=1, z=1 → centroïde x = (1.5 + 2.5) / 2 = 2.0
        assertEquals(2.0, left.centroidX(), 1e-9);
        assertEquals(1.5, left.centroidY(), 1e-9);
        assertEquals(1.5, left.centroidZ(), 1e-9);
    }

    @Test
    void sumpIsTheLowestVoxelWithDeterministicTieBreak() {
        List<Compartment> comps = CompartmentDetector.detect(twinHolds(), 1);
        Compartment left = comps.stream().min((a, b) -> Double.compare(a.centroidX(), b.centroidX())).orElseThrow();
        // les deux voxels sont à y=1 ; départage par x le plus petit
        assertEquals(1, left.sumpX());
        assertEquals(1, left.sumpY());
        assertEquals(1, left.sumpZ());
    }

    @Test
    void attachesBreachToItsOwnCompartment() {
        HullGrid grid = twinHolds();
        grid.setSolid(0, 1, 1, false); // trou dans la cale bâbord uniquement
        List<Compartment> comps = CompartmentDetector.detect(grid, 1);
        assertEquals(2, comps.size());

        Compartment breached = comps.stream().filter(c -> !c.breaches().isEmpty()).findFirst().orElseThrow();
        Compartment intact = comps.stream().filter(c -> c.breaches().isEmpty()).findFirst().orElseThrow();

        assertEquals(1, breached.breaches().size());
        assertEquals(1.0, breached.breaches().get(0).area(), 1e-9);
        assertEquals(0, intact.breaches().size());
        assertTrue(breached.centroidX() < intact.centroidX());
    }

    @Test
    void separateHolesInTheSameCompartmentAreSeparateBreaches() {
        HullGrid grid = twinHolds();
        grid.setSolid(1, 0, 1, false); // trou dans le fond
        grid.setSolid(1, 2, 1, false); // trou dans le pont — non adjacents
        List<Compartment> comps = CompartmentDetector.detect(grid, 1);
        Compartment breached = comps.stream().filter(c -> !c.breaches().isEmpty()).findFirst().orElseThrow();
        assertEquals(2, breached.breaches().size());
    }

    @Test
    void adjacentHoleVoxelsFormOneBreachWithCombinedArea() {
        HullGrid grid = twinHolds();
        grid.setSolid(1, 0, 1, false);
        grid.setSolid(2, 0, 1, false); // adjacents en x
        List<Compartment> comps = CompartmentDetector.detect(grid, 1);
        Compartment breached = comps.stream().filter(c -> !c.breaches().isEmpty()).findFirst().orElseThrow();
        assertEquals(1, breached.breaches().size());
        assertEquals(2.0, breached.breaches().get(0).area(), 1e-9);
    }

    @Test
    void destroyingTheBulkheadMergesBothHolds() {
        HullGrid grid = twinHolds();
        grid.setSolid(3, 1, 1, false); // on perce la cloison
        List<Compartment> comps = CompartmentDetector.detect(grid, 1);
        assertEquals(1, comps.size());
        assertEquals(5.0, comps.get(0).volume(), 1e-9); // 2 + 1 + 2
    }

    @Test
    void sortsVoxelsFromLowestToHighestAlongThePlane() {
        HullGrid grid = new HullGrid(-3, -3, -3, 9, 11, 9);
        // colonne creuse 1x3x1 dans une coque pleine
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 5; y++) {
                for (int z = 0; z < 3; z++) {
                    boolean shell = x == 0 || x == 2 || y == 0 || y == 4 || z == 0 || z == 2;
                    if (shell) {
                        grid.setSolid(x, y, z, true);
                    }
                }
            }
        }
        List<Compartment> comps = CompartmentDetector.detect(grid, 1);
        assertEquals(1, comps.size());
        Compartment c = comps.get(0);
        assertEquals(3.0, c.volume(), 1e-9);

        int[] sorted = c.sortedByDepth(grid, Plane.horizontal(100.0));
        assertEquals(1, grid.yOf(sorted[0]));
        assertEquals(2, grid.yOf(sorted[1]));
        assertEquals(3, grid.yOf(sorted[2]));
    }

    @Test
    void aHoldBlownOpenKeepsItsVolumeAndFloods() {
        // Une cale de 5x5x5 dont tout un bout est arraché : trop grand pour n'être qu'une voie d'eau.
        HullGrid grid = new HullGrid(-3, -3, -3, 13, 13, 13);
        int[] wounds = new int[25];
        int torn = 0;
        for (int x = 0; x < 7; x++) {
            for (int y = 0; y < 7; y++) {
                for (int z = 0; z < 7; z++) {
                    boolean end = x == 0 && y > 0 && y < 6 && z > 0 && z < 6;
                    if (end) {
                        wounds[torn++] = grid.index(x, y, z);
                    } else if (x == 0 || x == 6 || y == 0 || y == 6 || z == 0 || z == 6) {
                        grid.setSolid(x, y, z, true);
                    }
                }
            }
        }
        assertEquals(0, CompartmentDetector.detect(grid, 1).size(), "sans mémoire du coup, la cale disparaît");

        List<Compartment> comps = CompartmentDetector.detect(grid, 1, wounds);
        assertEquals(1, comps.size());
        assertTrue(comps.get(0).volume() >= 125, "elle garde son volume");
        assertTrue(!comps.get(0).breaches().isEmpty(), "et elle est ouverte à la mer");
    }
}
