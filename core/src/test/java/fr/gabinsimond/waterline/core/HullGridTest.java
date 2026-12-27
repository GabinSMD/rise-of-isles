package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HullGridTest {

    @Test
    void storesAndReadsSolidVoxels() {
        HullGrid grid = new HullGrid(0, 0, 0, 3, 3, 3);
        assertFalse(grid.isSolid(1, 1, 1));
        grid.setSolid(1, 1, 1, true);
        assertTrue(grid.isSolid(1, 1, 1));
        grid.setSolid(1, 1, 1, false);
        assertFalse(grid.isSolid(1, 1, 1));
    }

    @Test
    void honoursNonZeroOrigin() {
        HullGrid grid = new HullGrid(100, -60, 40, 2, 2, 2);
        grid.setSolid(101, -59, 41, true);
        assertTrue(grid.isSolid(101, -59, 41));
        assertFalse(grid.isSolid(100, -60, 40));
    }

    @Test
    void treatsOutOfBoundsAsAir() {
        HullGrid grid = new HullGrid(0, 0, 0, 2, 2, 2);
        assertFalse(grid.isSolid(-1, 0, 0));
        assertFalse(grid.isSolid(5, 5, 5));
        assertFalse(grid.inBounds(-1, 0, 0));
        assertEquals(-1, grid.index(-1, 0, 0));
    }

    @Test
    void indexRoundTripsToCoordinates() {
        HullGrid grid = new HullGrid(10, 20, 30, 4, 5, 6);
        for (int x = 10; x < 14; x++) {
            for (int y = 20; y < 25; y++) {
                for (int z = 30; z < 36; z++) {
                    int i = grid.index(x, y, z);
                    assertEquals(x, grid.xOf(i));
                    assertEquals(y, grid.yOf(i));
                    assertEquals(z, grid.zOf(i));
                }
            }
        }
        assertEquals(4 * 5 * 6, grid.volume());
    }

    @Test
    void fixtureBuildsHollowBox() {
        // Boîte creuse 3x3x3 : coque pleine, un seul voxel d'air au centre
        HullGrid grid = HullFixtures.fromSlices(0, 0, 0,
            "###\n###\n###",
            "###\n#.#\n###",
            "###\n###\n###");
        assertTrue(grid.isSolid(0, 0, 0));
        assertFalse(grid.isSolid(1, 1, 1));
        assertTrue(grid.isSolid(1, 0, 1));
    }
}
