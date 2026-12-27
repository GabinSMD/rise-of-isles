package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class FloodReconcilerTest {

    private static HullGrid twinHolds(boolean withBulkhead) {
        HullGrid grid = new HullGrid(-3, -3, -3, 13, 9, 9);
        for (int x = 0; x < 7; x++) {
            for (int y = 0; y < 3; y++) {
                for (int z = 0; z < 3; z++) {
                    boolean shell = x == 0 || x == 6 || y == 0 || y == 2 || z == 0 || z == 2;
                    if (shell || (withBulkhead && x == 3)) {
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
    void unchangedGeometryPreservesWaterExactly() {
        HullGrid grid = twinHolds(true);
        List<Compartment> before = ordered(grid);
        double[] water = {2.0, 1.0};
        double[] after = FloodReconciler.reconcile(grid, before, water, ordered(grid), Plane.horizontal(100));
        assertEquals(2.0, after[0], 1e-9);
        assertEquals(1.0, after[1], 1e-9);
    }

    @Test
    void destroyingTheBulkheadSumsBothVolumes() {
        HullGrid withWall = twinHolds(true);
        List<Compartment> before = ordered(withWall);
        double[] water = {2.0, 1.0};

        HullGrid breached = twinHolds(true);
        breached.setSolid(3, 1, 1, false); // on perce la cloison
        List<Compartment> after = ordered(breached);
        assertEquals(1, after.size());

        double[] result = FloodReconciler.reconcile(breached, before, water, after, Plane.horizontal(100));
        assertEquals(3.0, result[0], 1e-9);
    }

    @Test
    void repairingTheBulkheadFillsTheLowerCompartmentFirst() {
        // Avant : un seul compartiment en L, dont une moitié est plus basse.
        HullGrid open = new HullGrid(-3, -3, -3, 13, 11, 9);
        // cale de 5 de long, 3 de haut ; le sol de la moitié droite est surélevé de 1
        for (int x = 0; x < 7; x++) {
            for (int y = 0; y < 5; y++) {
                for (int z = 0; z < 3; z++) {
                    boolean shell = x == 0 || x == 6 || y == 0 || y == 4 || z == 0 || z == 2;
                    if (shell) {
                        open.setSolid(x, y, z, true);
                    }
                }
            }
        }
        for (int x = 4; x <= 5; x++) {
            open.setSolid(x, 1, 1, true); // plancher surélevé à tribord
        }
        List<Compartment> before = CompartmentDetector.detect(open, 1);
        assertEquals(1, before.size());
        double capacity = before.get(0).volume();
        double[] water = {2.0};

        // Après : on repose une cloison en x=3, ce qui scinde en deux
        HullGrid split = new HullGrid(-3, -3, -3, 13, 11, 9);
        for (int x = 0; x < 7; x++) {
            for (int y = 0; y < 5; y++) {
                for (int z = 0; z < 3; z++) {
                    boolean shell = x == 0 || x == 6 || y == 0 || y == 4 || z == 0 || z == 2;
                    if (shell || x == 3) {
                        split.setSolid(x, y, z, true);
                    }
                }
            }
        }
        for (int x = 4; x <= 5; x++) {
            split.setSolid(x, 1, 1, true);
        }
        List<Compartment> after = CompartmentDetector.detect(split, 1);
        after.sort((a, b) -> Double.compare(a.centroidX(), b.centroidX()));
        assertEquals(2, after.size());

        double[] result = FloodReconciler.reconcile(split, before, water, after, Plane.horizontal(100));
        assertEquals(2.0, result[0], 1e-9, "l'eau doit remplir le compartiment bas d'abord");
        assertEquals(0.0, result[1], 1e-9);
        assertTrue(capacity > 0);
    }

    @Test
    void waterIsNeverCreated() {
        HullGrid grid = twinHolds(true);
        List<Compartment> comps = ordered(grid);
        double[] water = {2.0, 2.0};
        double[] result = FloodReconciler.reconcile(grid, comps, water, comps, Plane.horizontal(100));
        double total = result[0] + result[1];
        assertTrue(total <= 4.0 + 1e-9, "la réconciliation ne doit jamais créer d'eau");
    }

    @Test
    void waterOnRemovedCellsIsLost() {
        HullGrid before = twinHolds(true);
        List<Compartment> beforeComps = ordered(before);
        double[] water = {2.0, 0.0};

        // On ouvre grand la cale bâbord : elle cesse d'être un compartiment.
        // La cale ne fait qu'un voxel de section : lui retirer sa seule cloison d'about
        // laisserait une ouverture de 1 m² vue de l'intérieur, c'est-à-dire une brèche.
        // Pour l'éventrer vraiment il faut emporter toute son enveloppe.
        HullGrid after = twinHolds(true);
        for (int x = 0; x <= 2; x++) {
            for (int y = 0; y <= 2; y++) {
                for (int z = 0; z <= 2; z++) {
                    after.setSolid(x, y, z, false);
                }
            }
        }
        List<Compartment> afterComps = ordered(after);
        double[] result = FloodReconciler.reconcile(after, beforeComps, water, afterComps, Plane.horizontal(100));

        double total = 0;
        for (double v : result) {
            total += v;
        }
        assertEquals(0.0, total, 1e-9, "une cale éventrée ne retient plus rien");
    }

    @Test
    void survivesAGridWhoseBoundsMoved() {
        // Même coque physique, décrite dans deux grilles d'origines et de tailles différentes.
        HullGrid narrow = new HullGrid(-3, -3, -3, 13, 9, 9);
        HullGrid wide = new HullGrid(-5, -4, -4, 17, 11, 11);
        for (HullGrid g : new HullGrid[] {narrow, wide}) {
            for (int x = 0; x < 7; x++) {
                for (int y = 0; y < 3; y++) {
                    for (int z = 0; z < 3; z++) {
                        boolean shell = x == 0 || x == 6 || y == 0 || y == 2 || z == 0 || z == 2;
                        if (shell || x == 3) {
                            g.setSolid(x, y, z, true);
                        }
                    }
                }
            }
        }

        List<Compartment> before = CompartmentDetector.detect(narrow, 1);
        before.sort((a, b) -> Double.compare(a.centroidX(), b.centroidX()));
        List<Compartment> after = CompartmentDetector.detect(wide, 1);
        after.sort((a, b) -> Double.compare(a.centroidX(), b.centroidX()));
        assertEquals(2, before.size());
        assertEquals(2, after.size());

        double[] result = FloodReconciler.reconcile(
            narrow, before, new double[] {2.0, 0.0}, wide, after, Plane.horizontal(100));

        assertEquals(2.0, result[0], 1e-9, "l'eau reste dans la cale bâbord malgré le décalage");
        assertEquals(0.0, result[1], 1e-9);
    }

    @Test
    void dropsWaterWhoseCellsFellOutsideTheNewGrid() {
        // La nouvelle grille ne couvre plus la cale bâbord : son eau est perdue, pas déplacée.
        HullGrid full = twinHolds(true);
        List<Compartment> before = ordered(full);

        HullGrid cropped = new HullGrid(3, -3, -3, 7, 9, 9);
        for (int x = 3; x < 7; x++) {
            for (int y = 0; y < 3; y++) {
                for (int z = 0; z < 3; z++) {
                    boolean shell = x == 6 || y == 0 || y == 2 || z == 0 || z == 2;
                    if (shell || x == 3) {
                        cropped.setSolid(x, y, z, true);
                    }
                }
            }
        }
        List<Compartment> after = CompartmentDetector.detect(cropped, 1);

        double[] result = FloodReconciler.reconcile(
            full, before, new double[] {2.0, 0.0}, cropped, after, Plane.horizontal(100));

        double total = 0;
        for (double v : result) {
            total += v;
        }
        assertEquals(0.0, total, 1e-9, "l'eau hors de la nouvelle grille disparaît");
    }
}
