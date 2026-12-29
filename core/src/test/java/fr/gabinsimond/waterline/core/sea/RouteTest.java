package fr.gabinsimond.waterline.core.sea;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.core.world.Isle;
import java.util.List;
import org.junit.jupiter.api.Test;

class RouteTest {

    private static final int DRAUGHT = 6;

    @Test
    void goesStraightInOpenWater() {
        List<double[]> route = Route.plot((x, z) -> 30, DRAUGHT, 0, 0, 1000, 400);
        assertEquals(1, route.size());
        assertEquals(1000, route.get(0)[0]);
    }

    /** Une baie ouverte vers le navire : le pilote seul s'y enfermerait. */
    @Test
    void leavesABay() {
        Pilot.Depths bay = (x, z) -> x > 500 && x < 700 && Math.abs(z) < 500
            || x > 0 && x < 700 && Math.abs(z) > 400 && Math.abs(z) < 500 ? 0 : 30;
        List<double[]> route = Route.plot(bay, DRAUGHT, 300, 0, 1200, 0);
        assertEquals(1200, route.get(route.size() - 1)[0]);
        check(bay, 300, 0, route);
    }

    @Test
    void stopsOffAGoalOnLand() {
        Pilot.Depths isle = (x, z) -> Math.hypot(x - 1000, z) < 200 ? 0 : 30;
        List<double[]> route = Route.plot(isle, DRAUGHT, 0, 0, 1000, 0);
        double[] last = route.get(route.size() - 1);
        assertTrue(Math.hypot(last[0] - 1000, last[1]) < 300);
        assertTrue(isle.at((int) last[0], (int) last[1]) >= DRAUGHT);
    }

    @Test
    void anEnclosedShipHasNoRoute() {
        assertTrue(Route.plot((x, z) -> 0, DRAUGHT, 0, 0, 1000, 0).isEmpty());
    }

    /** Dans le vrai monde, de port en port, sans toucher terre et sans arrêter le serveur. */
    @Test
    void sailsBetweenTheRealHarbours() {
        for (long seed : new long[] {2017, 1, 42}) {
            Archipelago world = new Archipelago(seed);
            Isle from = world.isle(Harbour.BRAISE);
            Isle to = world.isle(Harbour.GALET);
            double x = from.port().x() + from.port().seaX() * 120.0;
            double z = from.port().z() + from.port().seaZ() * 120.0;
            double toX = to.port().x() + to.port().seaX() * 120.0;
            double toZ = to.port().z() + to.port().seaZ() * 120.0;
            long before = System.nanoTime();
            List<double[]> route = Route.plot(world::sounding, DRAUGHT, x, z, toX, toZ);
            System.out.printf("route %d : %d points en %d ms%n", seed, route.size(), (System.nanoTime() - before) / 1_000_000);
            assertFalse(route.isEmpty());
            assertTrue(Math.hypot(route.get(route.size() - 1)[0] - toX, route.get(route.size() - 1)[1] - toZ) < 60);
            check(world::sounding, x, z, route);
        }
    }

    private static void check(Pilot.Depths sea, double x, double z, List<double[]> route) {
        for (double[] next : route) {
            double length = Math.hypot(next[0] - x, next[1] - z);
            for (double along = 0; along < length; along += 8) {
                assertTrue(sea.at((int) (x + (next[0] - x) * along / length), (int) (z + (next[1] - z) * along / length)) > 0);
            }
            x = next[0];
            z = next[1];
        }
    }
}
