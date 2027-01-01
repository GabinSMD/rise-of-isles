package fr.gabinsimond.waterline.core.pet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.pet.Larceny.Verdict;
import org.junit.jupiter.api.Test;

class LarcenyTest {

    private static final long MINUTE = 60_000;

    @Test
    void laBarreLArmureEtLesObjetsUniquesSontASauver() {
        assertFalse(Larceny.within(0, 64, false));
        assertFalse(Larceny.within(8, 64, false));
        assertTrue(Larceny.within(9, 64, false));
        assertTrue(Larceny.within(35, 64, false));
        assertFalse(Larceny.within(36, 64, false), "les bottes");
        assertFalse(Larceny.within(40, 64, false), "la main gauche");
        assertFalse(Larceny.within(12, 1, false), "une épée");
        assertFalse(Larceny.within(12, 64, true), "un objet nommé");
    }

    @Test
    void laPriseResteUnePoignee() {
        assertEquals(4, Larceny.handful(64, 4));
        assertEquals(2, Larceny.handful(2, 4));
        assertEquals(0, Larceny.handful(64, 0));
    }

    @Test
    void leVoleurPuisLaVictimeSoufflent() {
        assertEquals(Verdict.OUI, Larceny.pause(-1, -1, 10, 30), "jamais volé");
        assertEquals(Verdict.TROP_TOT, Larceny.pause(9 * MINUTE, -1, 10, 30));
        assertEquals(Verdict.DEJA_VOLE, Larceny.pause(10 * MINUTE, 29 * MINUTE, 10, 30));
        assertEquals(Verdict.OUI, Larceny.pause(10 * MINUTE, 30 * MINUTE, 10, 30));
    }

    @Test
    void chaqueEspeceSeRetrouve() {
        for (Species one : Species.values()) {
            assertEquals(one, Species.byId(one.id()).orElseThrow());
            assertFalse(one.name(-1).isEmpty());
        }
    }
}
