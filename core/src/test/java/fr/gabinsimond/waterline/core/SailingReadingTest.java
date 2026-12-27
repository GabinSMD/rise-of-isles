package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SailingReadingTest {

    @Test
    void aKnotIsANauticalMilePerHour() {
        SailingReading r = SailingReading.of(0, -1852.0 / 3600.0, 0, -1, 0);
        assertEquals(1.0, r.knots(), 1e-9);
    }

    @Test
    void theHeadingReadsLikeACompass() {
        assertEquals(0.0, SailingReading.of(0, 0, 0, -1, 0).headingDegrees(), 1e-9);
        assertEquals(90.0, SailingReading.of(0, 0, 1, 0, 0).headingDegrees(), 1e-9);
        assertEquals(180.0, SailingReading.of(0, 0, 0, 1, 0).headingDegrees(), 1e-9);
        assertEquals(270.0, SailingReading.of(0, 0, -1, 0, 0).headingDegrees(), 1e-9);
    }

    @Test
    void driftingSidewaysIsNotWay() {
        SailingReading r = SailingReading.of(3, 0, 0, -1, 0);
        assertEquals(0.0, r.forwardSpeed(), 1e-9);
        assertEquals(3.0, r.groundSpeed(), 1e-9);
    }

    @Test
    void goingAsternReadsNegative() {
        assertEquals(-2.0, SailingReading.of(0, 2, 0, -1, 0).forwardSpeed(), 1e-9);
    }

    @Test
    void aPitchedBowDoesNotShrinkTheSpeed() {
        // L'avant plonge : sa part horizontale ne mesure plus que 0,5, la vitesse reste entière.
        assertEquals(4.0, SailingReading.of(0, -4, 0, -0.5, 0).forwardSpeed(), 1e-9);
    }

    @Test
    void aPositiveSpinAroundTheVerticalTurnsToPort() {
        // Une rotation infime de l'avant (0,0,−1) autour de +y l'envoie vers x négatif, l'ouest.
        double spin = 0.1;
        double turnedX = -Math.sin(spin);
        double turnedZ = -Math.cos(spin);
        assertTrue(SailingReading.of(0, 0, turnedX, turnedZ, 0).headingDegrees() > 180.0);

        SailingReading r = SailingReading.of(0, -4, 0, -1, spin);
        assertTrue(r.yawRate() < 0);
        assertTrue(r.describe().contains("sur bâbord"), r.describe());
    }

    @Test
    void theTurningRadiusIsSpeedOverYaw() {
        assertEquals(40.0, SailingReading.of(0, -4, 0, -1, -0.1).turningRadius().getAsDouble(),
            1e-9);
    }

    @Test
    void aStraightCourseOrAStoppedShipHasNoRadius() {
        assertTrue(SailingReading.of(0, -4, 0, -1, 0).turningRadius().isEmpty());
        assertTrue(SailingReading.of(0, 0, 0, -1, 0.1).turningRadius().isEmpty());
    }

    @Test
    void theLineReadsAtAGlance() {
        assertEquals("erre 4.00 m/s (7.8 nœuds) · cap 000° · lacet 5.73°/s sur tribord"
                + " · giration 40 m",
            SailingReading.of(0, -4, 0, -1, -0.1).describe());
        assertEquals("erre 0.00 m/s (0.0 nœuds) · cap 000° · lacet nul · pas de giration",
            SailingReading.of(0, 0, -0.001, -1, 0).describe());
    }
}
