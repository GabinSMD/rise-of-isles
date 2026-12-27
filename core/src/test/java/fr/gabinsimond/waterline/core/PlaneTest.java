package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PlaneTest {

    @Test
    void horizontalPlaneMeasuresHeightAboveWater() {
        Plane sea = Plane.horizontal(64.0);
        assertEquals(1.0, sea.signedDistance(0, 65, 0), 1e-9);
        assertEquals(-3.0, sea.signedDistance(0, 61, 0), 1e-9);
        assertEquals(0.0, sea.signedDistance(0, 64, 0), 1e-9);
    }

    @Test
    void depthBelowIsZeroAboveWater() {
        Plane sea = Plane.horizontal(64.0);
        assertEquals(0.0, sea.depthBelow(0, 70, 0), 1e-9);
        assertEquals(3.0, sea.depthBelow(0, 61, 0), 1e-9);
    }

    @Test
    void tiltedPlaneMeasuresAlongItsNormal() {
        // Navire gîté à 45° : la normale de la mer, vue en coordonnées navire, est inclinée
        double s = Math.sqrt(0.5);
        Plane sea = new Plane(s, s, 0, 0); // passe par l'origine
        assertEquals(0.0, sea.signedDistance(0, 0, 0), 1e-9);
        assertEquals(s, sea.signedDistance(1, 0, 0), 1e-9);
        assertEquals(-s, sea.signedDistance(-1, 0, 0), 1e-9);
        assertEquals(2 * s, sea.signedDistance(1, 1, 0), 1e-9);
    }

    @Test
    void rejectsNonUnitNormal() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
            () -> new Plane(0, 2, 0, 0));
    }
}
