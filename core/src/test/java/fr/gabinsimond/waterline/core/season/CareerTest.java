package fr.gabinsimond.waterline.core.season;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.port.ContractKind;
import java.util.Arrays;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CareerTest {

    private static final long HOUR = 3_600_000L;
    private final Career career = new Career();

    private int earn(Deed deed, long at) {
        return career.earn(1, deed, deed.worth(), at);
    }

    @Test
    void repeatingPaysLessAndNeverNothing() {
        assertEquals(60, earn(Deed.PIRATE, 1));
        assertEquals(51, earn(Deed.PIRATE, 2));
        for (int i = 3; i < 20; i++) {
            earn(Deed.PIRATE, i);
        }
        assertEquals(60 * Career.LEAST / 100, earn(Deed.PIRATE, 20));
    }

    @Test
    void changingJobsOrSleepingRestoresTheFullGain() {
        for (int i = 1; i <= 5; i++) {
            earn(Deed.PIRATE, i);
        }
        assertEquals(40, earn(Deed.TRESOR, 6));
        assertEquals(60, earn(Deed.PIRATE, 21 * HOUR));
    }

    @Test
    void alternatingTwoJobsKeepsMostOfIt() {
        int total = 0;
        for (int i = 1; i <= 10; i++) {
            total += earn(i % 2 == 0 ? Deed.COURRIER : Deed.CARGAISON, i);
        }
        assertTrue(total > 350 * 70 / 100, "gagné " + total);
    }

    @Test
    void sinkingAShipCountsOnceADay() {
        assertEquals(50, earn(Deed.NAVIRE, HOUR));
        assertEquals(0, earn(Deed.NAVIRE, 2 * HOUR));
        assertEquals(50, earn(Deed.NAVIRE, 22 * HOUR));
    }

    @Test
    void ranksOpenTheirRewards() {
        assertFalse(career.owns(1, Reward.PAVILLON));
        career.add(1, Rank.MATELOT.needs());
        assertTrue(career.owns(1, Reward.PAVILLON));
        assertFalse(career.owns(1, Reward.SINGE));
        career.add(1, Rank.LEGENDE.needs());
        for (Reward reward : Reward.values()) {
            assertEquals(reward != Reward.PAVILLON_ROI && reward.seasonal(), career.owns(1, reward), reward.id());
        }
        assertEquals(Rank.LEGENDE, Rank.LEGENDE.next());
    }

    @Test
    void aNewSeasonStartsOverAndKeepsWhatWasWon() {
        career.add(1, Rank.GABIER.needs());
        assertTrue(career.wear(1, Reward.SINGE));
        career.add(2, 10);
        assertEquals(10, career.page(2).experience());
        assertTrue(career.owns(1, Reward.SINGE));
        assertFalse(career.owns(2, Reward.SINGE));
        assertFalse(career.wear(2, Reward.SINGE));
        assertEquals(1, career.worn().get(0).season());
    }

    @Test
    void aFlagIsNotWornOnTheShoulder() {
        career.add(1, Rank.LEGENDE.needs());
        assertFalse(career.wear(1, Reward.PAVILLON));
        career.add(1, Rank.LEGENDE.needs());
        assertTrue(career.owns(1, Reward.LIVREE_FANTOME));
        assertFalse(career.wear(1, Reward.LIVREE_FANTOME), "une livrée habille un navire, pas un marin");
    }

    @Test
    void onlyTheKingsCrewGetsTheKingsFlagAndACoronationCanBeUndone() {
        career.king(1, true);
        assertTrue(career.owns(1, Reward.PAVILLON_ROI));
        assertFalse(career.owns(2, Reward.PAVILLON_ROI));
        career.king(1, false);
        assertFalse(career.owns(1, Reward.PAVILLON_ROI));
    }

    @Test
    void theBestRankOutlivesANewScale() {
        career.restore(1, new Career.Page(5, Rank.BOSCO, false, Set.of()));
        assertTrue(career.owns(1, Reward.PAVILLON_GALONNE));
        career.add(1, 1);
        assertEquals(Rank.BOSCO, career.page(1).best());
    }

    @Test
    void everyContractCountsAndSalesGoByWeight() {
        for (ContractKind kind : ContractKind.values()) {
            assertTrue(Deed.of(kind).worth() > 0);
        }
        assertEquals(4, Deed.sale(1));
        assertEquals(Deed.COMMERCE.worth(), Deed.sale(500));
        assertEquals(0, career.earn(1, Deed.COMMERCE, 0, 1));
    }

    @Test
    void anItemIsHandedOnceEachSeason() {
        assertFalse(career.take(1, Reward.TRICORNE), "pas encore gagné");
        career.add(1, 5000);
        assertTrue(career.take(1, Reward.TRICORNE));
        assertFalse(career.take(1, Reward.TRICORNE), "perdu, il ne se redonne pas");
        career.add(1, 10);
        career.king(1, true);
        assertFalse(career.take(1, Reward.TRICORNE), "gagner encore n'efface pas ce qui fut remis");
        assertFalse(career.take(1, Reward.MANTEAU), "un manteau se porte, il ne se remet pas");
        assertFalse(career.wear(1, Reward.TRICORNE));
        career.add(2, 5000);
        assertTrue(career.take(2, Reward.TRICORNE), "une autre saison en donne un autre");
    }

    @Test
    void identifiersFindTheirReward() {
        assertTrue(Arrays.stream(Reward.values()).allMatch(one -> Reward.byId(one.id()).orElseThrow() == one));
        assertTrue(Reward.byId("rien").isEmpty());
    }
}
