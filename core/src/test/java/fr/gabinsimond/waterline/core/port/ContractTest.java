package fr.gabinsimond.waterline.core.port;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ContractTest {

    private final Contract fresh = Contract.accept(7,
        ContractBoard.offer(ContractKind.CARGAISON, Harbour.BRAISE, 300, 0));

    @Test
    void startsWithNothingDelivered() {
        assertEquals(6, fresh.missing());
        assertFalse(fresh.complete());
    }

    @Test
    void acceptsADeliveryInSeveralTrips() {
        Contract half = fresh.deliver(2);
        assertEquals(4, half.missing());
        assertTrue(half.deliver(4).complete());
    }

    @Test
    void neverTakesMoreThanItAwaitsNorLessThanNothing() {
        assertEquals(6, fresh.deliver(50).delivered());
        assertEquals(0, fresh.deliver(-3).delivered());
    }

    @Test
    void refusesACorruptSave() {
        assertThrows(IllegalArgumentException.class, () -> new Contract(
            1, ContractKind.EPAVE, "x", Harbour.BRAISE, Harbour.BRAISE, 4, 5, 60));
    }

    @Test
    void savedNamesReadBack() {
        for (ContractKind kind : ContractKind.values()) {
            assertEquals(kind, ContractKind.byId(kind.id()).orElseThrow());
        }
        for (Harbour harbour : Harbour.values()) {
            assertEquals(harbour, Harbour.byId(harbour.id()).orElseThrow());
            assertEquals(harbour, harbour.other().other());
        }
        assertTrue(ContractKind.byId("minerai").isEmpty());
        assertTrue(Harbour.byId("").isEmpty());
    }
}
