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

    private static final double TURN = Math.toRadians(8);

    /** Le couple sur un navire d'inertie 1, qui ne tourne pas encore. */
    private static double torque(double angle, double speed) {
        return Propulsion.rudderTorque(angle, speed, TURN, HullSpeed.bite(speed, 5), 0, 1);
    }

    @Test
    void aShipWithoutWayDoesNotAnswerTheHelm() {
        assertEquals(0.0, torque(Propulsion.MAX_RUDDER_ANGLE, 0.0), 1e-9);
    }

    @Test
    void aCentredHelmTurnsNothing() {
        assertEquals(0.0, torque(0.0, 12.0), 1e-9);
    }

    @Test
    void aCentredHelmHoldsTheCourse() {
        assertTrue(Propulsion.rudderTorque(0, 5, TURN, 1, 0.1, 1) < 0);
    }

    @Test
    void theHelmBitesMoreWithSpeed() {
        assertTrue(torque(0.5, 2.0) > 1.5 * torque(0.5, 1.0));
    }

    @Test
    void goingAsternReversesTheTurn() {
        assertEquals(-torque(0.5, 4.0), torque(0.5, -4.0), 1e-9);
    }

    @Test
    void theHelmIsClampedToItsStops() {
        assertEquals(torque(Propulsion.MAX_RUDDER_ANGLE, 5.0), torque(Propulsion.MAX_RUDDER_ANGLE * 3, 5.0), 1e-9);
    }

    @Test
    void oppositeHelmGivesOppositeTorque() {
        assertEquals(-torque(0.4, 5.0), torque(-0.4, 5.0), 1e-9);
    }

    @Test
    void thrustRefusesNonsense() {
        assertTrue(Propulsion.thrust(0.0, 0.0) == 0.0);
    }
}
