package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PropulsionTest {

    @Test
    void thrustIsProportionalToDeployedArea() {
        assertEquals(1800.0, Propulsion.thrust(2.0, 900.0), 1e-9);
        assertEquals(3600.0, Propulsion.thrust(4.0, 900.0), 1e-9);
    }

    @Test
    void noCanvasNoThrust() {
        assertEquals(0.0, Propulsion.thrust(0.0, 900.0), 1e-9);
    }

    @Test
    void aShipWithoutWayDoesNotAnswerTheHelm() {
        assertEquals(0.0, Propulsion.rudderTorque(Propulsion.MAX_RUDDER_ANGLE, 0.0, 1500.0), 1e-9);
    }

    @Test
    void aCentredHelmTurnsNothing() {
        assertEquals(0.0, Propulsion.rudderTorque(0.0, 12.0, 1500.0), 1e-9);
    }

    @Test
    void torqueGrowsWithTheSquareOfSpeed() {
        double slow = Propulsion.rudderTorque(0.5, 3.0, 1500.0);
        double fast = Propulsion.rudderTorque(0.5, 6.0, 1500.0);
        assertEquals(4.0, fast / slow, 1e-9);
    }

    @Test
    void goingAsternReversesTheTurn() {
        double ahead = Propulsion.rudderTorque(0.5, 4.0, 1500.0);
        double astern = Propulsion.rudderTorque(0.5, -4.0, 1500.0);
        assertEquals(-ahead, astern, 1e-9);
    }

    @Test
    void theHelmIsClampedToItsStops() {
        double atStop = Propulsion.rudderTorque(Propulsion.MAX_RUDDER_ANGLE, 5.0, 1500.0);
        double beyond = Propulsion.rudderTorque(Propulsion.MAX_RUDDER_ANGLE * 3, 5.0, 1500.0);
        assertEquals(atStop, beyond, 1e-9);
    }

    @Test
    void oppositeHelmGivesOppositeTorque() {
        assertEquals(-Propulsion.rudderTorque(0.4, 5.0, 1500.0),
            Propulsion.rudderTorque(-0.4, 5.0, 1500.0), 1e-9);
    }

    @Test
    void thrustRefusesNonsense() {
        assertTrue(Propulsion.thrust(0.0, 0.0) == 0.0);
    }
}
