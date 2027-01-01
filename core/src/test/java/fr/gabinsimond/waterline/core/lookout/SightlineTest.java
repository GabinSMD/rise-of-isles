package fr.gabinsimond.waterline.core.lookout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.core.world.Isle;
import org.junit.jupiter.api.Test;

class SightlineTest {

    @Test
    void smallAndDiscreetShipsSlipBy() {
        assertEquals(500, Sightline.reach(500, 72, false, false), 1e-9);
        assertEquals(200, Sightline.reach(500, 11, false, false), 1e-9);
        assertEquals(250, Sightline.reach(500, 54, true, false), 1e-9);
        assertEquals(50, Sightline.reach(500, 11, true, true), 1e-9);
        assertTrue(Sightline.readsFlag(250, 500));
        assertFalse(Sightline.readsFlag(251, 500));
    }

    @Test
    void namesAfterTheLight() {
        assertEquals("du Croc", Sightline.of("Le Croc"));
        assertEquals("de La Dent", Sightline.of("La Dent"));
        assertEquals("de Port-Braise", Sightline.of("Port-Braise"));
        assertEquals("de L'Île au Sel", Sightline.of("L'Île au Sel"));
        assertEquals("d'Orval", Sightline.of("Orval"));
    }

    /** Sur plusieurs mondes : à peu près une île sur quatre, et presque toutes ont une place pour leur phare. */
    @Test
    void mostIslesHaveRoomForALight() {
        int isles = 0;
        int chosen = 0;
        int placed = 0;
        for (long seed = 1; seed <= 3; seed++) {
            Archipelago world = new Archipelago(seed);
            for (Isle isle : world.isles()) {
                isles++;
                if (!LightSite.chosen(world, isle, 4)) {
                    continue;
                }
                chosen++;
                LightSite.Spot spot = LightSite.find(world, isle).orElse(null);
                if (spot != null) {
                    placed++;
                    assertFalse(world.at(spot.x(), spot.z()).submerged());
                    assertEquals(spot, LightSite.find(world, isle).orElseThrow());
                }
            }
        }
        System.out.println("phares : " + isles + " îles, " + chosen + " choisies, " + placed + " placées");
        assertTrue(chosen > isles / 8 && chosen < isles / 2, chosen + " sur " + isles);
        assertTrue(placed >= chosen * 0.8, placed + " sur " + chosen);
    }
}
