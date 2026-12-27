package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class SailPanelTest {

    @Test
    void aHoistedIntactCanvasCarriesItsWholeArea() {
        SailPanel panel = new SailPanel(4.0, 1.0, SailPanel.CANVAS, true);
        assertEquals(4.0, panel.effectiveArea(), 1e-9);
    }

    @Test
    void aFurledSailCarriesNothing() {
        SailPanel panel = new SailPanel(4.0, 1.0, SailPanel.CANVAS, false);
        assertEquals(0.0, panel.effectiveArea(), 1e-9);
    }

    @Test
    void aTornSailCarriesLess() {
        SailPanel panel = new SailPanel(4.0, 0.25, SailPanel.CANVAS, true);
        assertEquals(1.0, panel.effectiveArea(), 1e-9);
    }

    @Test
    void woolIsHalfTheSailCanvasIs() {
        SailPanel canvas = new SailPanel(4.0, 1.0, SailPanel.CANVAS, true);
        SailPanel wool = new SailPanel(4.0, 1.0, SailPanel.WOOL, true);
        assertEquals(canvas.effectiveArea() / 2.0, wool.effectiveArea(), 1e-9);
    }

    @Test
    void aShreddedSailCarriesNothingEvenHoisted() {
        assertEquals(0.0, new SailPanel(4.0, 0.0, SailPanel.CANVAS, true).effectiveArea(), 1e-9);
    }

    @Test
    void nonsenseIsRefusedAtConstruction() {
        assertThrows(IllegalArgumentException.class,
            () -> new SailPanel(-1.0, 1.0, SailPanel.CANVAS, true));
        assertThrows(IllegalArgumentException.class,
            () -> new SailPanel(1.0, 1.5, SailPanel.CANVAS, true));
        assertThrows(IllegalArgumentException.class,
            () -> new SailPanel(1.0, -0.1, SailPanel.CANVAS, true));
        assertThrows(IllegalArgumentException.class,
            () -> new SailPanel(1.0, 1.0, -1.0, true));
    }
}
