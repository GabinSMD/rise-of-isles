package fr.gabinsimond.waterline.core.lookout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.lookout.SightingLog.Sighting;
import java.util.List;
import org.junit.jupiter.api.Test;

class SightingLogTest {

    private static final long DELAY = 120_000;

    private final SightingLog log = new SightingLog();

    private static Sighting at(String post, long ship, long seconds, int x) {
        return new Sighting(post, ship, seconds * 1000, x, 0, 90, "Navire", "", 0);
    }

    @Test
    void nothingIsKnownBeforeTheDelay() {
        assertTrue(log.see(at("braise", 1, 0, 0)));
        assertTrue(log.shown(DELAY - 1, DELAY, post -> true).isEmpty());
        assertEquals(1, log.shown(DELAY, DELAY, post -> true).size());
    }

    @Test
    void aShipStillInSightIsShownWhereItWas() {
        for (int s = 0; s <= 300; s += 5) {
            log.see(at("braise", 1, s, s * 6));
        }
        Sighting shown = log.shown(300_000, DELAY, post -> true).get(0);
        assertEquals(180_000, shown.at());
        assertEquals(180 * 6, shown.x());
    }

    @Test
    void aPassageIsAnnouncedOnceAndAgainWhenItComesBack() {
        assertTrue(log.see(at("braise", 1, 0, 0)));
        assertFalse(log.see(at("braise", 1, 5, 0)));
        assertTrue(log.arrived(119_000, DELAY).isEmpty());
        assertEquals(1, log.arrived(121_000, DELAY).size());
        assertTrue(log.arrived(125_000, DELAY).isEmpty());
        assertFalse(log.see(at("braise", 1, 60, 0)));
        assertTrue(log.see(at("braise", 1, 400, 50)));
        assertTrue(log.arrived(410_000, DELAY).isEmpty(), "l'ancien passage n'est pas annoncé pour le nouveau");
        assertEquals(50, log.arrived(521_000, DELAY).get(0).x());
    }

    @Test
    void aQuickReturnIsNotAnnouncedWithTheOldPassage() {
        log.see(at("braise", 1, 0, 0));
        log.arrived(120_000, DELAY);
        assertTrue(log.see(at("braise", 1, 190, 50)));
        assertTrue(log.arrived(191_000, DELAY).isEmpty());
        assertEquals(50, log.arrived(310_000, DELAY).get(0).x());
    }

    @Test
    void onlyTheLightsOneMayConsult() {
        log.see(at("secret", 1, 0, 10));
        log.see(at("public", 1, 5, 20));
        log.see(at("secret", 1, 30, 30));
        List<Sighting> others = log.shown(DELAY + 60_000, DELAY, "public"::equals);
        assertEquals(1, others.size());
        assertEquals(20, others.get(0).x());
        assertEquals(30, log.shown(DELAY + 60_000, DELAY, post -> true).get(0).x());
    }

    @Test
    void oldSightingsFade() {
        log.see(at("braise", 1, 0, 0));
        log.forget(480_001, 480_000);
        assertTrue(log.shown(480_001, DELAY, post -> true).isEmpty());
    }
}
