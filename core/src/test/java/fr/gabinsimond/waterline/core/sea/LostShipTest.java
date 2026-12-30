package fr.gabinsimond.waterline.core.sea;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.world.Archipelago;
import org.junit.jupiter.api.Test;

class LostShipTest {

    @Test
    void chaqueMondeAUneEpaveAuLarge() {
        for (long seed : new long[] {2017, 1, 7, 42, 1234, 99, 5150, -3, 8_675_309}) {
            for (int nature : new int[] {Archipelago.BEFORE, Archipelago.WILD}) {
                Archipelago world = new Archipelago(seed, nature);
                LostShip site = find(world);
                double port = nearestPort(world, site.x(), site.z());
                int depth = world.sounding(site.x(), site.z());
        
                assertTrue(port > 260 + LostShip.ARENA, "loin des ports");
                assertTrue(depth >= LostShip.LEAST && depth <= LostShip.MOST);
                assertEquals(site, find(world), "toujours au même endroit");
            }
        }
    }

    private static LostShip find(Archipelago world) {
        int x = (world.isle(Harbour.BRAISE).x() + world.isle(Harbour.GALET).x()) / 2;
        int z = (world.isle(Harbour.BRAISE).z() + world.isle(Harbour.GALET).z()) / 2;
        return LostShip.of(world, x, z, 450, 3000, (a, b) -> nearestPort(world, a, b) < 300).orElseThrow();
    }

    private static double nearestPort(Archipelago world, double x, double z) {
        double nearest = Double.MAX_VALUE;
        for (Harbour harbour : Harbour.values()) {
            nearest = Math.min(nearest, Math.hypot(world.isle(harbour).port().x() - x, world.isle(harbour).port().z() - z));
        }
        return nearest;
    }
}
