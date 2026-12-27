package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

class RigTest {

    private static SailPanel canvas(double area, boolean hoisted) {
        return new SailPanel(area, 1.0, SailPanel.CANVAS, hoisted);
    }

    @Test
    void aBareShipDeploysNothing() {
        assertEquals(0.0, Rig.BARE.deployedArea(), 1e-9);
        assertEquals(0, Rig.BARE.hoistedCount());
    }

    @Test
    void deployedAreaSumsTheHoistedPanelsOnly() {
        Rig rig = Rig.of(List.of(canvas(4.0, true), canvas(6.0, true), canvas(9.0, false)), 1);
        assertEquals(10.0, rig.deployedArea(), 1e-9);
        assertEquals(2, rig.hoistedCount());
    }

    @Test
    void woolCountsForHalf() {
        Rig rig = Rig.of(
            List.of(canvas(4.0, true), new SailPanel(4.0, 1.0, SailPanel.WOOL, true)), 1);
        assertEquals(6.0, rig.deployedArea(), 1e-9);
    }

    @Test
    void theSnapshotIsImmutable() {
        Rig rig = Rig.of(List.of(canvas(4.0, true)), 1);
        assertThrows(UnsupportedOperationException.class,
            () -> rig.panels().add(canvas(1.0, true)));
    }

    @Test
    void theGenerationTravelsWithTheSnapshot() {
        assertEquals(7L, Rig.of(List.of(canvas(1.0, true)), 7).generation());
    }
}
