package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MorphologyTest {

    @Test
    void radiusZeroReturnsSeedUnchanged() {
        HullGrid grid = new HullGrid(0, 0, 0, 3, 3, 3);
        boolean[] seed = new boolean[grid.volume()];
        seed[grid.index(1, 1, 1)] = true;
        boolean[] out = Morphology.dilate(grid, seed, 0);
        assertTrue(out[grid.index(1, 1, 1)]);
        assertFalse(out[grid.index(0, 1, 1)]);
    }

    @Test
    void radiusOneReachesSixNeighboursOnly() {
        HullGrid grid = new HullGrid(0, 0, 0, 3, 3, 3);
        boolean[] seed = new boolean[grid.volume()];
        seed[grid.index(1, 1, 1)] = true;
        boolean[] out = Morphology.dilate(grid, seed, 1);
        assertTrue(out[grid.index(0, 1, 1)]);
        assertTrue(out[grid.index(2, 1, 1)]);
        assertTrue(out[grid.index(1, 0, 1)]);
        assertTrue(out[grid.index(1, 2, 1)]);
        assertTrue(out[grid.index(1, 1, 0)]);
        assertTrue(out[grid.index(1, 1, 2)]);
        // les diagonales ne sont PAS atteintes : connexité 6 uniquement
        assertFalse(out[grid.index(0, 0, 1)]);
        assertFalse(out[grid.index(0, 0, 0)]);
    }

    @Test
    void radiusTwoReachesDistanceTwo() {
        HullGrid grid = new HullGrid(0, 0, 0, 5, 1, 1);
        boolean[] seed = new boolean[grid.volume()];
        seed[grid.index(2, 0, 0)] = true;
        boolean[] out = Morphology.dilate(grid, seed, 2);
        assertTrue(out[grid.index(0, 0, 0)]);
        assertTrue(out[grid.index(4, 0, 0)]);
    }

    @Test
    void doesNotMutateSeed() {
        HullGrid grid = new HullGrid(0, 0, 0, 3, 1, 1);
        boolean[] seed = new boolean[grid.volume()];
        seed[grid.index(1, 0, 0)] = true;
        Morphology.dilate(grid, seed, 1);
        assertFalse(seed[grid.index(0, 0, 0)]);
    }

    @Test
    void floodFillStopsAtImpassableCells() {
        // Couloir 5x1x1 avec un mur infranchissable en x=2
        HullGrid grid = new HullGrid(0, 0, 0, 5, 1, 1);
        boolean[] passable = new boolean[grid.volume()];
        for (int x = 0; x < 5; x++) {
            passable[grid.index(x, 0, 0)] = x != 2;
        }
        boolean[] seeds = new boolean[grid.volume()];
        seeds[grid.index(0, 0, 0)] = true;

        boolean[] reached = Morphology.floodFill(grid, seeds, passable);
        assertTrue(reached[grid.index(0, 0, 0)]);
        assertTrue(reached[grid.index(1, 0, 0)]);
        assertFalse(reached[grid.index(2, 0, 0)], "le mur bloque la propagation");
        assertFalse(reached[grid.index(3, 0, 0)], "rien ne passe derrière le mur");
        assertFalse(reached[grid.index(4, 0, 0)]);
    }

    @Test
    void floodFillIgnoresSeedsOnImpassableCells() {
        HullGrid grid = new HullGrid(0, 0, 0, 2, 1, 1);
        boolean[] passable = new boolean[grid.volume()];
        boolean[] seeds = new boolean[grid.volume()];
        seeds[grid.index(0, 0, 0)] = true; // graine sur une cellule bloquée
        boolean[] reached = Morphology.floodFill(grid, seeds, passable);
        assertFalse(reached[grid.index(0, 0, 0)]);
    }
}
