package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class WaterSurfaceTest {

    /** Colonne creuse de 3 voxels empilés en y = 1, 2, 3. */
    private static HullGrid column() {
        HullGrid grid = new HullGrid(-3, -3, -3, 9, 11, 9);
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
        return grid;
    }

    @Test
    void dryCompartmentHasNoWetVoxels() {
        HullGrid grid = column();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        WaterSurface.Result r = WaterSurface.solve(grid, c, Plane.horizontal(100), 0.0);
        assertEquals(0, r.wetVoxels().length);
        assertEquals(3, r.dryVoxels().length);
        assertEquals(Double.NEGATIVE_INFINITY, r.surfaceHeight());
    }

    @Test
    void waterFillsTheLowestVoxelsFirst() {
        HullGrid grid = column();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        WaterSurface.Result r = WaterSurface.solve(grid, c, Plane.horizontal(100), 1.0);
        assertEquals(1, r.wetVoxels().length);
        assertEquals(1, grid.yOf(r.wetVoxels()[0]), "l'eau occupe le voxel du bas");
        assertEquals(2, r.dryVoxels().length);
    }

    @Test
    void surfaceHeightTracksTheTopOfTheWater() {
        HullGrid grid = column();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Plane sea = Plane.horizontal(100);
        WaterSurface.Result r = WaterSurface.solve(grid, c, sea, 2.0);
        // voxels mouillés y=1 et y=2 ; le dessus de la nappe est le haut du voxel y=2, soit y=3
        assertEquals(3.0 - 100.0, r.surfaceHeight(), 1e-9);
    }

    @Test
    void fullCompartmentHasNoDryVoxels() {
        HullGrid grid = column();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        WaterSurface.Result r = WaterSurface.solve(grid, c, Plane.horizontal(100), 3.0);
        assertEquals(3, r.wetVoxels().length);
        assertEquals(0, r.dryVoxels().length);
    }

    @Test
    void volumeIsClampedToCompartmentCapacity() {
        HullGrid grid = column();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        WaterSurface.Result r = WaterSurface.solve(grid, c, Plane.horizontal(100), 99.0);
        assertEquals(3, r.wetVoxels().length);
    }

    @Test
    void tiltedSeaMakesWaterPoolOnTheLowSide() {
        // Cale 3x1x1 horizontale, mer inclinée : l'eau doit aller vers les x négatifs
        HullGrid grid = new HullGrid(-3, -3, -3, 11, 9, 9);
        for (int x = 0; x < 5; x++) {
            for (int y = 0; y < 3; y++) {
                for (int z = 0; z < 3; z++) {
                    boolean shell = x == 0 || x == 4 || y == 0 || y == 2 || z == 0 || z == 2;
                    if (shell) {
                        grid.setSolid(x, y, z, true);
                    }
                }
            }
        }
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        assertEquals(3.0, c.volume(), 1e-9);

        double s = Math.sqrt(0.5);
        Plane tilted = new Plane(s, s, 0, 0); // penche vers les x négatifs
        WaterSurface.Result r = WaterSurface.solve(grid, c, tilted, 1.0);
        assertEquals(1, grid.xOf(r.wetVoxels()[0]), "l'eau s'accumule du côté bas");
    }
}
