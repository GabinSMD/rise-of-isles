package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WatertightnessTest {

    @Test
    void aTorchOrACarpetDoesNotPlugABreach() {
        assertFalse(Watertightness.holdsWater(false, 0.0, false), "torche, sans forme solide");
        assertFalse(Watertightness.holdsWater(true, 1.0 / 16.0, false), "tapis");
        assertFalse(Watertightness.holdsWater(false, 0.67, false), "coffre, plus petit que sa case");
    }

    @Test
    void planksStairsAndSlabsMakeAHull() {
        assertTrue(Watertightness.holdsWater(true, 1.0, false), "planche");
        assertTrue(Watertightness.holdsWater(true, 0.75, false), "escalier");
        assertTrue(Watertightness.holdsWater(true, 0.5, false), "dalle");
    }

    @Test
    void aHatchHoldsWaterOnlyWhenClosed() {
        assertTrue(Watertightness.holdsWater(true, 3.0 / 16.0, false));
        assertFalse(Watertightness.holdsWater(true, 3.0 / 16.0, true));
    }
}
