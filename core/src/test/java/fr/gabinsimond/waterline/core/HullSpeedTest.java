package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HullSpeedTest {

    /** Masses à vide du chantier, de la pinasse au trois-mâts, en kg. */
    private static final double[] FLEET = {124_000, 580_000, 761_000, 1_020_000};

    @Test
    void theBiggerTheShipTheSlowerAndTheLessNimble() {
        for (int i = 1; i < FLEET.length; i++) {
            assertTrue(HullSpeed.top(FLEET[i]) < HullSpeed.top(FLEET[i - 1]));
            assertTrue(HullSpeed.turn(FLEET[i]) < HullSpeed.turn(FLEET[i - 1]));
        }
        assertTrue(HullSpeed.top(FLEET[3]) > 0.6 * HullSpeed.top(FLEET[0]), "lent, mais pas une corvée");
    }

    @Test
    void aRowingBoatIsNoRocket() {
        assertEquals(HullSpeed.top(1_000), HullSpeed.top(5_000), 1e-9);
        assertEquals(HullSpeed.turn(1_000), HullSpeed.turn(5_000), 1e-9);
    }

    @Test
    void cargoNeverCostsMoreThanItsLimit() {
        assertEquals(0.9, HullSpeed.laden(100, 10, 0, 0.2), 1e-9);
        assertEquals(0.8, HullSpeed.laden(100, 500, 0, 0.2), 1e-9);
    }

    @Test
    void waterCostsAllItsWeight() {
        assertEquals(0.5, HullSpeed.laden(100, 0, 100, 0.2), 1e-9);
    }

    @Test
    void theSailsEaseOffAtHullSpeed() {
        assertEquals(1, HullSpeed.throttle(0, 5), 1e-9);
        assertEquals(0.5, HullSpeed.throttle(5, 5), 1e-9);
        assertEquals(0, HullSpeed.throttle(6, 5), 1e-9);
    }

    @Test
    void aStoppedShipDoesNotAnswerTheHelm() {
        assertEquals(0, HullSpeed.bite(0, 5), 1e-9);
        assertEquals(1, HullSpeed.bite(-5, 5), 1e-9);
    }
}
