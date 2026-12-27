package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VoxelClassifierTest {

    /** Coque 5x5x5 pleine avec une cavité 3x3x3 au centre, plus 3 voxels de marge. */
    private static HullGrid sealedBox() {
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
        return grid;
    }

    private static int countInterior(HullGrid grid, Classification c) {
        int n = 0;
        for (VoxelClass k : c.classes()) {
            if (k == VoxelClass.INTERIOR) {
                n++;
            }
        }
        return n;
    }

    private static int countBreachVoxels(Classification c) {
        int n = 0;
        for (boolean b : c.breachMask()) {
            if (b) {
                n++;
            }
        }
        return n;
    }

    @Test
    void sealedBoxHasInteriorAndNoBreach() {
        HullGrid grid = sealedBox();
        Classification c = VoxelClassifier.classify(grid, 1);
        assertEquals(27, countInterior(grid, c), "la cavité 3x3x3 doit être intérieure");
        assertEquals(0, countBreachVoxels(c));
        assertEquals(VoxelClass.INTERIOR, c.classAt(grid, 2, 2, 2));
        assertEquals(VoxelClass.EXTERIOR, c.classAt(grid, -2, -2, -2));
        assertEquals(VoxelClass.SOLID, c.classAt(grid, 0, 2, 2));
    }

    @Test
    void singleHoleBecomesBreachAndCompartmentSurvives() {
        HullGrid grid = sealedBox();
        grid.setSolid(0, 2, 2, false); // un trou de boulet 1x1
        Classification c = VoxelClassifier.classify(grid, 1);
        assertEquals(28, countInterior(grid, c), "la cavité plus le voxel de trou");
        assertEquals(1, countBreachVoxels(c));
        assertTrue(c.breachMask()[grid.index(0, 2, 2)]);
    }

    @Test
    void twoByTwoHoleIsStillABreach() {
        HullGrid grid = sealedBox();
        grid.setSolid(0, 1, 1, false);
        grid.setSolid(0, 1, 2, false);
        grid.setSolid(0, 2, 1, false);
        grid.setSolid(0, 2, 2, false);
        Classification c = VoxelClassifier.classify(grid, 1);
        assertEquals(4, countBreachVoxels(c));
        assertEquals(VoxelClass.INTERIOR, c.classAt(grid, 2, 2, 2));
    }

    @Test
    void narrowSlitIsABreachEvenWhenLong() {
        HullGrid grid = sealedBox();
        for (int y = 1; y <= 3; y++) {
            grid.setSolid(0, y, 2, false); // fente 1x3
        }
        Classification c = VoxelClassifier.classify(grid, 1);
        assertEquals(3, countBreachVoxels(c));
        assertEquals(VoxelClass.INTERIOR, c.classAt(grid, 2, 2, 2));
    }

    @Test
    void threeByThreeOpeningDestroysTheCompartment() {
        HullGrid grid = sealedBox();
        for (int y = 1; y <= 3; y++) {
            for (int z = 1; z <= 3; z++) {
                grid.setSolid(0, y, z, false); // toute la face devient une ouverture 3x3
            }
        }
        Classification c = VoxelClassifier.classify(grid, 1);
        assertEquals(0, countInterior(grid, c), "une écoutille 3x3 ouvre réellement l'espace");
        assertEquals(0, countBreachVoxels(c));
        assertEquals(VoxelClass.EXTERIOR, c.classAt(grid, 2, 2, 2));
    }

    @Test
    void twoCompartmentsSeparatedByABulkhead() {
        // Boîte 5x3x3 intérieure, cloison pleine au milieu en x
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
        Classification c = VoxelClassifier.classify(grid, 1);
        // Deux cavités de 2 voxels chacune : x dans {1,2} et {4,5}, y=1, z=1
        assertEquals(4, countInterior(grid, c));
        assertEquals(VoxelClass.INTERIOR, c.classAt(grid, 1, 1, 1));
        assertEquals(VoxelClass.INTERIOR, c.classAt(grid, 5, 1, 1));
        assertEquals(VoxelClass.SOLID, c.classAt(grid, 3, 1, 1));
    }
}
