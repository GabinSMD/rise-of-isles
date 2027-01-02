package fr.gabinsimond.waterline.mc.tally;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.season.Deed;
import fr.gabinsimond.waterline.core.tally.Tally;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/** Les statistiques traversent un redémarrage, et un fait inconnu d'une autre version ne les perd pas. */
class TallyLedgerTest {

    private static final UUID SAILOR = new UUID(4, 2);

    @Test
    void keepsEveryCount() {
        TallyLedger ledger = new TallyLedger();
        Tally tally = ledger.open(SAILOR);
        tally.pass(90, 420.5);
        tally.did(Deed.NAVIRE);
        tally.lose();
        ledger.wear(SAILOR, Optional.of("cd37"));
        CompoundTag saved = ledger.save(new CompoundTag());
        saved.getList("players", 10).getCompound(0).getCompound("deeds").putInt("INCONNU", 3);

        Tally read = TallyLedger.load(saved).peek(SAILOR).orElseThrow();
        assertEquals(Map.of(Deed.NAVIRE, 1), read.deeds());
        assertEquals(90, read.seconds());
        assertEquals(420.5, read.sailed());
        assertEquals(1, read.lost());
        assertEquals(Optional.of("cd37"), TallyLedger.load(saved).skin(SAILOR));
        assertTrue(TallyLedger.load(saved).peek(new UUID(0, 1)).isEmpty());
    }
}
