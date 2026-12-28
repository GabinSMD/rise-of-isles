package fr.gabinsimond.waterline.core.sea;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.core.world.Isle;
import org.junit.jupiter.api.Test;

class PilotTest {

    private static final double EAST = Math.PI / 2;

    @Test
    void capsCommeUnCompas() {
        assertEquals(0, Pilot.bearing(0, -10), 1e-9);
        assertEquals(EAST, Pilot.bearing(10, 0), 1e-9);
        assertEquals(-EAST, Pilot.bearing(-10, 0), 1e-9);
    }

    @Test
    void laBarreVaDuCoteDuCapEtSAnticipe() {
        assertTrue(Pilot.rudder(0, EAST, 0) > 0, "à tribord pour aller du nord à l'est");
        assertTrue(Pilot.rudder(0, -0.2, 0) < 0);
        assertTrue(Pilot.rudder(0, 0.1, 0.2) < 0, "déjà lancé, il contre");
        assertTrue(Pilot.rudder(3.1, -3.1, 0) > 0, "par le plus court, à travers le sud");
    }

    @Test
    void merLibreCapVoulu() {
        assertEquals(1.0, Pilot.course((x, z) -> 40, 0, 0, 1.0, 0), 1e-9);
    }

    @Test
    void contourneUnRocher() {
        Pilot.Depths rock = (x, z) -> Math.hypot(x, z + 80) < 25 ? 0 : 40;
        double course = Pilot.course(rock, 0, 0, 0, 0);
        assertTrue(Math.abs(course) > 0.2 && Math.abs(course) < 1.3, "cap " + course);
        assertEquals(Pilot.LOOKOUT, Pilot.clear(rock, 0, 0, course, Pilot.LOOKOUT));
    }

    @Test
    void chasseDroitDessusPuisParLeTravers() {
        assertEquals(0.3, Pilot.chase(1, 0.3, 200, 40), 1e-9);
        double abeam = Pilot.chase(0.4, 0.3, 40, 40);
        assertEquals(EAST, Math.abs(Pilot.wrap(abeam - 0.3)), 1e-9);
        double closing = Math.abs(Pilot.wrap(Pilot.chase(0.4, 0.3, 60, 40) - 0.3));
        assertTrue(closing < EAST, "trop loin, il rentre");
        double opening = Math.abs(Pilot.wrap(Pilot.chase(0.4, 0.3, 20, 40) - 0.3));
        assertTrue(opening > EAST, "trop près, il s'écarte");
    }

    /** Des traversées entières dans le vrai archipel, avec l'erre et la lourdeur d'un navire : jamais à la côte. */
    @Test
    void traverseLArchipelSansToucher() {
        for (long seed : new long[] {2017, 7, 99}) {
            Archipelago world = new Archipelago(seed);
            Pilot.Depths sea = world::sounding;
            Isle from = world.isles().get(0);
            for (Isle to : world.isles().subList(1, 7)) {
                double x = from.port().x() + from.port().seaX() * 260;
                double z = from.port().z() + from.port().seaZ() * 260;
                double heading = Pilot.bearing(from.port().seaX(), from.port().seaZ());
                double goalX = to.port().x() + to.port().seaX() * 250;
                double goalZ = to.port().z() + to.port().seaZ() * 250;
                double spin = 0;
                for (int second = 0; second < 900 && Math.hypot(goalX - x, goalZ - z) > 60; second++) {
                    double wanted = Pilot.course(sea, x, z,
                        Pilot.bearing(goalX - x, goalZ - z), heading);
                    spin += 0.15 * (0.05 * Pilot.rudder(heading, wanted, spin) - spin);
                    heading = Pilot.wrap(heading + spin);
                    x += 3 * Math.sin(heading);
                    z -= 3 * Math.cos(heading);
                    int depth = world.at((int) x, (int) z).depth();
                    assertTrue(depth >= 7, "graine " + seed + ", vers " + to.title() + " : " + depth
                        + " blocs d'eau en " + (int) x + ", " + (int) z + " à la seconde " + second);
                }
            }
        }
    }
}
