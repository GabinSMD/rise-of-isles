package fr.gabinsimond.waterline.core.port;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WreckSiteTest {

    @Test
    void searchesAroundThePortNeitherAtTheQuayNorOverTheHorizon() {
        for (WreckSite.Spot spot : WreckSite.candidates(1000, -400, 5)) {
            double distance = Math.hypot(spot.x() - 1000, spot.z() + 400);
            assertTrue(distance >= WreckSite.NEAREST - 1 && distance <= WreckSite.FARTHEST + 1);
        }
    }

    @Test
    void sameSeedSameSpots() {
        assertEquals(WreckSite.candidates(0, 0, 9), WreckSite.candidates(0, 0, 9));
    }

    @Test
    void keepsToShallowWater() {
        assertFalse(WreckSite.divable(2));
        assertTrue(WreckSite.divable(3));
        assertTrue(WreckSite.divable(12));
        assertFalse(WreckSite.divable(13));
    }

    @Test
    void namesTheDirectionAsASailorWould() {
        assertEquals("50 blocs au nord", WreckSite.direction(0, -50));
        assertEquals("50 blocs à l'est", WreckSite.direction(50, 0));
        assertEquals("50 blocs au sud", WreckSite.direction(0, 50));
        assertEquals("50 blocs à l'ouest", WreckSite.direction(-50, 0));
        assertEquals("42 blocs au nord-ouest", WreckSite.direction(-30, -30));
    }
}
