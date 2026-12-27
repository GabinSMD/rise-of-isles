package fr.gabinsimond.waterline.core.port;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ContractBoardTest {

    private static Offer offer(ContractKind kind, double distance, int honoured) {
        return ContractBoard.offer(kind, Harbour.BRAISE, distance, honoured);
    }

    @Test
    void lettersAndFreightCrossTheSeaButAWreckComesHome() {
        assertEquals(Harbour.GALET, offer(ContractKind.COURRIER, 500, 0).to());
        assertEquals(Harbour.GALET, offer(ContractKind.CARGAISON, 500, 0).to());
        assertEquals(Harbour.BRAISE, offer(ContractKind.EPAVE, 500, 0).to());
        assertEquals(Harbour.BRAISE,
            ContractBoard.offer(ContractKind.COURRIER, Harbour.GALET, 500, 0).to());
    }

    @Test
    void reopeningTheBoardNeverChangesIt() {
        assertEquals(offer(ContractKind.CARGAISON, 700, 4), offer(ContractKind.CARGAISON, 700, 4));
    }

    @Test
    void anHonouredContractRenewsTheBoard() {
        assertNotEquals(offer(ContractKind.COURRIER, 700, 0).title(),
            offer(ContractKind.COURRIER, 700, 1).title());
    }

    @Test
    void aLongerCrossingPaysMoreUpToTheCeiling() {
        assertTrue(offer(ContractKind.CARGAISON, 1000, 0).reward()
            > offer(ContractKind.CARGAISON, 200, 0).reward());
        assertEquals(ContractBoard.MAX_REWARD, offer(ContractKind.CARGAISON, 1e6, 0).reward());
    }

    @Test
    void heavyFreightPaysMoreThanLettersOverTheSameSea() {
        for (int distance = 50; distance <= 3000; distance += 50) {
            assertTrue(offer(ContractKind.CARGAISON, distance, 0).reward()
                > offer(ContractKind.COURRIER, distance, 0).reward());
        }
    }

    @Test
    void aShortContractIsAlwaysOnTheBoard() {
        // À 1 500 blocs, la traversée prend plus de huit minutes à 3 blocs par seconde.
        assertEquals(10, offer(ContractKind.COURRIER, 1500, 0).minutes());
    }
}
