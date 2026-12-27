package fr.gabinsimond.waterline.core.gunnery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.Compartment;
import fr.gabinsimond.waterline.core.CompartmentDetector;
import fr.gabinsimond.waterline.core.HullGrid;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Spec §6.4, bout en bout : un boulet casse des blocs, et c'est tout. */
class ShotScenarioTest {

    private static final double PLANK_HARDNESS = 2.0;

    /** Coque 9x5x5 à deux cales, cloison en x=4 (même forme que SinkingScenarioTest). */
    private static HullGrid ship() {
        HullGrid grid = new HullGrid(-4, -4, -4, 17, 13, 13);
        for (int x = 0; x < 9; x++) {
            for (int y = 0; y < 5; y++) {
                for (int z = 0; z < 5; z++) {
                    boolean shell = x == 0 || x == 8 || y == 0 || y == 4 || z == 0 || z == 4;
                    if (shell || x == 4) {
                        grid.setSolid(x, y, z, true);
                    }
                }
            }
        }
        return grid;
    }

    private static BlockMedium mediumOf(HullGrid grid) {
        return (x, y, z) -> grid.inBounds(x, y, z) && grid.isSolid(x, y, z)
            ? Material.solid(PLANK_HARDNESS) : Material.AIR;
    }

    /** Tir lourd, plein, horizontal, d'ouest en est, à hauteur y=1 (sous la flottaison). */
    private static Penetration.Result broadside(HullGrid grid, double speed) {
        Penetration.Result r = Penetration.traverse(
            new Vec3(-3.5, 1.5, 2.5), new Vec3(11.5, 1.5, 2.5), new Vec3(speed, 0, 0),
            new Penetration.Projectile(Calibre.HEAVY.shotMass(), Munition.SOLID),
            mediumOf(grid), Penetration.Config.defaults());
        for (VoxelTraversal.Voxel v : r.broken()) {
            grid.setSolid(v.x(), v.y(), v.z(), false); // la seule chose que fera la couche forge
        }
        return r;
    }

    private static Compartment holding(List<Compartment> comps, HullGrid grid, int x, int y, int z) {
        int index = grid.index(x, y, z);
        return comps.stream()
            .filter(c -> Arrays.stream(c.voxels()).anyMatch(i -> i == index))
            .findFirst().orElseThrow();
    }

    @Test
    void anIntactShipHasTwoDryHolds() {
        List<Compartment> comps = CompartmentDetector.detect(ship(), 1);
        assertEquals(2, comps.size());
        assertTrue(comps.stream().allMatch(c -> c.breaches().isEmpty()));
    }

    @Test
    void aCloseShotHolesTheHullAndTheBulkheadAndBothHoldsAreOpen() {
        HullGrid grid = ship();
        // 92 kJ : de quoi percer deux planches (80 kJ), pas trois
        Penetration.Result r = broadside(grid, 130);
        assertEquals(List.of(new VoxelTraversal.Voxel(0, 1, 2), new VoxelTraversal.Voxel(4, 1, 2)),
            r.broken());

        List<Compartment> comps = CompartmentDetector.detect(grid, 1);
        Compartment port = holding(comps, grid, 2, 2, 2);
        Compartment starboard = holding(comps, grid, 6, 2, 2);
        assertSame(port, starboard, "la cloison percée fusionne les cales");
        assertEquals(1, port.breaches().size(), "une seule voie d'eau : le trou de la muraille");
    }

    @Test
    void aDistantShotHolesOnlyTheHull() {
        HullGrid grid = ship();
        Penetration.Result r = broadside(grid, 90);
        assertEquals(List.of(new VoxelTraversal.Voxel(0, 1, 2)), r.broken());

        List<Compartment> comps = CompartmentDetector.detect(grid, 1);
        assertEquals(2, comps.size());
        assertEquals(1, holding(comps, grid, 2, 2, 2).breaches().size());
        assertTrue(holding(comps, grid, 6, 2, 2).breaches().isEmpty(),
            "la cloison a tenu : la cale tribord reste sèche");
    }
}
