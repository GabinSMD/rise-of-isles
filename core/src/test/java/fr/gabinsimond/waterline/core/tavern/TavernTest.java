package fr.gabinsimond.waterline.core.tavern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** La taverne et le marché noir. */
class TavernTest {

    private static final UUID MORVAN = new UUID(0, 1);
    private static final UUID ALIX = new UUID(0, 2);

    @Test
    void stakesAddUpAndAreClaimedOnce() {
        Bounties bounties = new Bounties();
        assertEquals(20, bounties.raise(MORVAN, 20));
        assertEquals(70, bounties.raise(MORVAN, 50));
        assertEquals(70, bounties.claim(MORVAN));
        assertEquals(0, bounties.claim(MORVAN), "la même tête ne se paie pas deux fois");
        assertTrue(bounties.notices().isEmpty());
    }

    @Test
    void theMostWantedComesFirst() {
        Bounties bounties = new Bounties();
        bounties.raise(MORVAN, 20);
        bounties.raise(ALIX, 100);
        assertEquals(List.of(ALIX, MORVAN), bounties.notices().stream().map(Bounties.Notice::target).toList());
    }

    @Test
    void aStakeIsNeverNegative() {
        assertThrows(IllegalArgumentException.class, () -> new Bounties().raise(MORVAN, -5));
    }

    @Test
    void theBlackMarketOpensAtNight() {
        assertFalse(BlackMarket.open(6000));
        assertFalse(BlackMarket.open(BlackMarket.DUSK - 1));
        assertTrue(BlackMarket.open(BlackMarket.DUSK));
        assertTrue(BlackMarket.open(3 * 24_000 + 18_000));
        assertFalse(BlackMarket.open(BlackMarket.DAWN));
        assertEquals(10, BlackMarket.minutesToDusk(1000));
        assertEquals(1, BlackMarket.minutesToDusk(BlackMarket.DUSK - 1));
    }

    @Test
    void theStallChangesEachNightButNotDuringOne() {
        List<Integer> tonight = BlackMarket.picks(2017, 4, 12, 4);
        assertEquals(tonight, BlackMarket.picks(2017, 4, 12, 4));
        assertEquals(4, new HashSet<>(tonight).size(), "deux fois le même objet");
        assertNotEquals(tonight, BlackMarket.picks(2017, 5, 12, 4));
        assertEquals(3, BlackMarket.picks(1, 1, 3, 9).size());
    }

    @Test
    void buyingToFenceAlwaysLoses() {
        for (int price = 2; price < 200; price++) {
            assertTrue(BlackMarket.fence(price, 60) < price);
        }
    }
}
