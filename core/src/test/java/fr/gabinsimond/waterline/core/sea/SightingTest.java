package fr.gabinsimond.waterline.core.sea;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.sea.Sighting.Detail;
import fr.gabinsimond.waterline.core.sea.Sighting.Trim;
import org.junit.jupiter.api.Test;

class SightingTest {

    private static final double[] LOW = {100, 60, -5};
    private static final double[] HIGH = {110, 80, 5};

    private static double look(double x, double y, double z, double dx, double dy, double dz) {
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        return Sighting.entry(new double[] {x, y, z}, new double[] {dx / length, dy / length, dz / length}, LOW, HIGH);
    }

    @Test
    void theCloserTheMoreIsRead() {
        assertEquals(Detail.SILHOUETTE, Detail.at(200));
        assertEquals(Detail.PONT, Detail.at(130));
        assertEquals(Detail.CALE, Detail.at(20));
    }

    @Test
    void aShipInTheMiddleOfTheGlassIsSeenAtItsDistance() {
        assertEquals(100, look(0, 66, 0, 1, 0, 0), 3);
    }

    @Test
    void aSlightTremorIsForgivenButNotAimingElsewhere() {
        assertTrue(look(0, 66, 0, 100, 0, 6) > 0);
        assertTrue(Double.isNaN(look(0, 66, 0, 100, 0, 15)));
        assertTrue(Double.isNaN(look(0, 66, 0, -1, 0, 0)));
    }

    @Test
    void oneLooksThroughOnesOwnShip() {
        assertTrue(Double.isNaN(look(105, 66, 0, 1, 0, 0)));
    }

    @Test
    void nothingIsReadBeyondRange() {
        assertTrue(Double.isNaN(look(-300, 66, 0, 1, 0, 0)));
    }

    @Test
    void theHullGoesFromFloatingToSinking() {
        assertEquals(Trim.A_FLOT, Trim.of(0.01, false));
        assertEquals(Trim.PREND_L_EAU, Trim.of(0.1, false));
        assertEquals(Trim.ALOURDI, Trim.of(0.3, false));
        assertEquals(Trim.SOMBRE, Trim.of(0.7, false));
        assertEquals(Trim.SOMBRE, Trim.of(0, true));
    }

    @Test
    void tellsWhenAHoledShipWillFounder() {
        assertEquals(60, Sighting.founders(new double[] {0}, new double[] {100}, new double[] {1}));
        assertEquals(30, Sighting.founders(new double[] {30}, new double[] {100}, new double[] {1}));
    }

    @Test
    void oneFloodedHoldInThreeDoesNotSinkHer() {
        double[] rooms = {100, 100, 100};
        assertEquals(Double.POSITIVE_INFINITY, Sighting.founders(new double[] {90, 0, 0}, rooms, new double[] {5, 0, 0}));
        assertEquals(Double.POSITIVE_INFINITY, Sighting.founders(new double[] {50, 50, 50}, rooms, new double[] {-1, -1, -1}));
        assertEquals(80, Sighting.founders(new double[] {0, 0, 0}, rooms, new double[] {5, 1, 0}));
    }

    @Test
    void roundsTheDelayToTenSeconds() {
        assertEquals("10 s", Sighting.delay(2));
        assertEquals("1 min", Sighting.delay(58));
        assertEquals("1 min 40", Sighting.delay(103));
    }

    @Test
    void theHoldIsOnlyGuessedFromAfar() {
        assertEquals("vide", Sighting.burden(0));
        assertEquals("légère", Sighting.burden(5));
        assertEquals("bien garnie", Sighting.burden(6));
        assertEquals("pleine", Sighting.burden(16));
    }

    @Test
    void namesTheCourseAsASailorWould() {
        assertEquals("nord", Sighting.course(0, -1));
        assertEquals("sud-est", Sighting.course(1, 1));
        assertEquals("ouest", Sighting.course(-1, 0));
    }
}
