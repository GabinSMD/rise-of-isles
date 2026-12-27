package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BerthingTest {

    @Test
    void noBlockIsLostWhateverTheQuarter() {
        List<SeaTrial.Cell> ship = SeaTrial.at(100, 64, -200).ship();
        for (int quarter = 0; quarter < 4; quarter++) {
            Berthing berth = new Berthing(quarter, 100, 60, -205, -31, 62, 17);
            Set<Berthing.Cell> landed = new HashSet<>();
            ship.forEach(c -> landed.add(berth.toWorld(c.x(), c.y(), c.z())));
            assertEquals(ship.size(), landed.size(), "quart " + quarter);
        }
    }

    @Test
    void theReferenceBlockLandsWhereItIsSeen() {
        assertEquals(new Berthing.Cell(4, 5, 6),
            new Berthing(3, 1, 2, 3, 4, 5, 6).toWorld(1, 2, 3));
    }

    @Test
    void aClockwiseQuarterTurnsTheBowFromNorthToEast() {
        // L'étrave est au nord, −z. Un quart vers la droite la porte à l'est, +x.
        assertEquals(new Berthing.Cell(5, 0, 0),
            new Berthing(1, 0, 0, 0, 0, 0, 0).toWorld(0, 0, -5));
    }

    @Test
    void theQuarterFollowsTheAxesOfTheShip() {
        // Après un quart vers la droite, l'axe x du navire (son est) regarde le sud, +z.
        assertEquals(1, Berthing.nearestQuarter(Berthing.turnDegrees(0, 1)));
        assertEquals(2, Berthing.nearestQuarter(Berthing.turnDegrees(-1, 0)));
        assertEquals(3, Berthing.nearestQuarter(Berthing.turnDegrees(0, -1)));
        double almostNorth = Berthing.turnDegrees(Math.cos(-0.1), Math.sin(-0.1));
        assertEquals(0, Berthing.nearestQuarter(almostNorth));
        assertEquals(5.73, Berthing.headingError(almostNorth), 0.01);
    }

    @Test
    void aShipAskewIsBeyondTheTolerance() {
        assertTrue(Berthing.headingError(30) > Berthing.MAX_HEADING_ERROR);
        assertTrue(Berthing.headingError(93) < Berthing.MAX_HEADING_ERROR);
        assertEquals(20, Berthing.heelDegrees(Math.cos(Math.toRadians(20))), 1e-9);
    }
}
