package fr.gabinsimond.waterline.core.repute;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.port.Harbour;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReputeTest {

    private static final long HOUR = 3_600_000L;
    private final Repute repute = new Repute();
    private long now = 1_000 * HOUR;

    private int act(Act act) {
        return repute.act(act, 100, now += HOUR);
    }

    @Test
    void theLadderHasNoHole() {
        assertEquals(Standing.TERREUR, Standing.of(-100));
        assertEquals(Standing.TERREUR, Standing.of(-60));
        assertEquals(Standing.FORBAN, Standing.of(-59));
        assertEquals(Standing.FORBAN, Standing.of(-20));
        assertEquals(Standing.LIBRE, Standing.of(-19));
        assertEquals(Standing.LIBRE, Standing.of(19));
        assertEquals(Standing.CORSAIRE, Standing.of(20));
        assertEquals(Standing.HEROS, Standing.of(100));
    }

    @Test
    void twoLootedMerchantsMakeAnOutlaw() {
        act(Act.MARCHAND);
        assertEquals(Standing.LIBRE, repute.standing());
        act(Act.MARCHAND);
        assertEquals(Standing.FORBAN, repute.standing());
        assertEquals(24, repute.debt());
    }

    @Test
    void theScoreStaysWithinBounds() {
        for (int i = 0; i < 20; i++) {
            act(Act.MARINE);
        }
        assertEquals(-100, repute.score());
        assertEquals(0, act(Act.MARINE));
        for (int i = 0; i < 40; i++) {
            act(Act.PIRATE);
        }
        assertEquals(100, repute.score());
        assertEquals(Repute.TOLD, repute.lines().size());
    }

    @Test
    void pettyDeedsNeverMakeAHeroNorATerror() {
        for (int i = 0; i < 60; i++) {
            act(Act.CONTRAT);
            act(Act.COMMERCE);
        }
        assertEquals(Repute.PETTY, repute.score());
        act(Act.PIRATE);
        assertEquals(50, repute.score());
        assertEquals(0, act(Act.CONTRAT));
        repute.set(Act.ORDRE, 0, now);
        for (int i = 0; i < 60; i++) {
            act(Act.RECEL);
        }
        assertEquals(-Repute.PETTY, repute.score());
    }

    @Test
    void sellingCrateByCrateCountsOnce() {
        assertEquals(2, repute.act(Act.COMMERCE, 100, now));
        assertEquals(0, repute.act(Act.COMMERCE, 100, now + 60_000));
        assertEquals(2, repute.act(Act.COMMERCE, 100, now + 11 * 60_000));
    }

    @Test
    void theSameVictimCountsOnceADay() {
        UUID friend = UUID.randomUUID();
        assertEquals(10, repute.against(friend, Act.HORS_LA_LOI, 100, now));
        assertEquals(0, repute.against(friend, Act.HORS_LA_LOI, 100, now + HOUR));
        assertEquals(10, repute.against(UUID.randomUUID(), Act.HORS_LA_LOI, 100, now + HOUR));
        assertEquals(10, repute.against(friend, Act.HORS_LA_LOI, 100, now + 21 * HOUR));
    }

    @Test
    void theServerPaceNeverErasesAnAct() {
        assertEquals(1, repute.act(Act.CONTRAT, 10, now));
        assertEquals(-24, repute.act(Act.MARCHAND, 200, now));
    }

    @Test
    void onlyAnUnprovokedAttackOnAnHonestSailorIsACrime() {
        assertEquals(Optional.of(Act.INNOCENT), Repute.judge(Standing.LIBRE, Standing.LIBRE, false, false));
        assertEquals(Optional.empty(), Repute.judge(Standing.LIBRE, Standing.HEROS, true, false));
        assertEquals(Optional.empty(), Repute.judge(Standing.LIBRE, Standing.LIBRE, false, true));
        assertEquals(Optional.of(Act.HORS_LA_LOI), Repute.judge(Standing.CORSAIRE, Standing.FORBAN, false, false));
        assertEquals(Optional.empty(), Repute.judge(Standing.FORBAN, Standing.TERREUR, false, false));
    }

    @Test
    void theFirstBlowDecidesWhoStarted() {
        Quarrels quarrels = new Quarrels();
        UUID one = UUID.randomUUID();
        UUID two = UUID.randomUUID();
        quarrels.blow(one, two, 0);
        quarrels.blow(two, one, 100);
        assertTrue(quarrels.started(one, two, 200));
        assertFalse(quarrels.started(two, one, 200));
        // La querelle s'éteint, puis l'autre recommence.
        quarrels.blow(two, one, 200 + Quarrels.OVER);
        assertTrue(quarrels.started(two, one, 201 + Quarrels.OVER));
        assertFalse(quarrels.started(two, one, 200 + 2 * Quarrels.OVER));
    }

    @Test
    void eachSideHasItsFriendlyPort() {
        assertEquals(10, Standing.TERREUR.favour(Harbour.BRAISE, 5));
        assertEquals(5, Standing.FORBAN.favour(Harbour.BRAISE, 5));
        assertEquals(0, Standing.FORBAN.favour(Harbour.GALET, 5));
        assertEquals(0, Standing.LIBRE.favour(Harbour.GALET, 5));
        assertEquals(10, Standing.HEROS.favour(Harbour.GALET, 5));
        assertEquals(0, Standing.TERREUR.pirates(35));
        assertEquals(17, Standing.FORBAN.pirates(35));
        assertEquals(35, Standing.HEROS.pirates(35));
    }

    @Test
    void theNameFollowsTheRank() {
        assertEquals(", capitaine forban", Standing.FORBAN.after("capitaine"));
        assertEquals(", forban", Standing.FORBAN.after(""));
        assertEquals(", matelot, terreur des mers", Standing.TERREUR.after("matelot"));
        assertEquals(", héros de la Marine", Standing.HEROS.after(""));
        assertEquals("", Standing.LIBRE.after(""));
        assertEquals(", gabier", Standing.LIBRE.after("gabier"));
    }
}
