package fr.gabinsimond.waterline.mc.port;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.port.Contract;
import fr.gabinsimond.waterline.core.port.ContractBoard;
import fr.gabinsimond.waterline.core.port.ContractKind;
import fr.gabinsimond.waterline.core.port.Harbour;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

/** Le registre traverse la sauvegarde : un contrat en cours survit à un redémarrage du serveur. */
class PortLedgerTest {

    private static final UUID SAILOR = new UUID(4, 2);
    private static final UUID OTHER = new UUID(0, 1);

    private static PortLedger reload(PortLedger ledger) {
        return PortLedger.load(ledger.save(new CompoundTag()));
    }

    private static Contract wreck(int id) {
        return Contract.accept(id, ContractBoard.offer(ContractKind.EPAVE, Harbour.GALET, 0, 0));
    }

    @Test
    void keepsTheContractItsProgressAndItsWreck() {
        PortLedger ledger = new PortLedger();
        Contract contract = wreck(ledger.nextId()).deliver(3);
        List<BlockPos> crates = List.of(new BlockPos(-120, 58, 4000), new BlockPos(7, 60, -9));
        ledger.write(SAILOR, contract, crates);

        PortLedger.Entry read = reload(ledger).contractOf(SAILOR).orElseThrow();
        assertEquals(contract, read.contract());
        assertEquals(crates, read.wreck());
    }

    @Test
    void neverReusesAContractNumber() {
        PortLedger ledger = new PortLedger();
        ledger.nextId();
        assertEquals(2, reload(ledger).nextId());
    }

    @Test
    void countsHonouredContractsAndClosesThem() {
        PortLedger ledger = new PortLedger();
        ledger.write(SAILOR, wreck(1), List.of());
        ledger.honour(SAILOR);
        PortLedger read = reload(ledger);
        assertEquals(1, read.honouredBy(SAILOR));
        assertTrue(read.contractOf(SAILOR).isEmpty());
    }

    @Test
    void dropsOnlyTheContractItCannotRead() {
        PortLedger ledger = new PortLedger();
        ledger.write(SAILOR, wreck(1), List.of());
        ledger.write(OTHER, wreck(2), List.of());
        CompoundTag saved = ledger.save(new CompoundTag());
        saved.getList("contracts", Tag.TAG_COMPOUND).getCompound(0).putString("kind", "inconnu");

        PortLedger read = PortLedger.load(saved);
        assertEquals(1, List.of(SAILOR, OTHER).stream()
            .filter(player -> read.contractOf(player).isPresent()).count());
    }
}
