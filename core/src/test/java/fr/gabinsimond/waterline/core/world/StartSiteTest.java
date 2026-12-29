package fr.gabinsimond.waterline.core.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.port.Harbour;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** L'île de départ trouve sa place dans tous les mondes, sans gêner personne. */
class StartSiteTest {

    static LongStream seeds() {
        return LongStream.concat(LongStream.range(0, 24), LongStream.of(2017, -1, Long.MIN_VALUE, Long.MAX_VALUE));
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void theWidestIsleFitsBetweenThePorts(long seed) {
        Archipelago world = new Archipelago(seed);
        StartSite site = StartSite.of(world, StartSite.WIDEST).orElseThrow();
        for (int dx = -site.radius(); dx <= site.radius(); dx += 5) {
            for (int dz = -site.radius(); dz <= site.radius(); dz += 5) {
                if (site.covers(site.x() + dx, site.z() + dz)) {
                    assertTrue(world.at(site.x() + dx, site.z() + dz).depth() > 0, "de la terre sous l'île");
                }
            }
        }
        for (Harbour harbour : Harbour.values()) {
            PortSite port = world.isle(harbour).port();
            for (int out = 0; out <= 450; out += 5) {
                for (int side : new int[] {-25, 0, 25}) {
                    int x = port.x() + out * port.seaX() - side * port.seaZ();
                    int z = port.z() + out * port.seaZ() + side * port.seaX();
                    assertTrue(!site.covers(x, z), "l'île barre le chenal de " + harbour.title());
                }
            }
        }
    }

    @Test
    void tooWideAnIsleHasNoPlace() {
        assertTrue(StartSite.of(new Archipelago(2017), StartSite.WIDEST + 1).isEmpty());
    }

    @Test
    void pilotsSailAroundItOnceItIsBuilt() {
        Archipelago world = new Archipelago(2017);
        StartSite site = StartSite.of(world, 60).orElseThrow();
        assertTrue(world.sounding(site.x(), site.z()) > 0);
        int height = world.at(site.x(), site.z()).height();
        world.settle(site);
        assertEquals(0, world.sounding(site.x(), site.z()));
        assertEquals(height, world.at(site.x(), site.z()).height(), "le relief du générateur ne change pas");
    }
}
