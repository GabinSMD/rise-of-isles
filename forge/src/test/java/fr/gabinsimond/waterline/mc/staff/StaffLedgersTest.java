package fr.gabinsimond.waterline.mc.staff;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.Test;

/** Le registre et la place de ceux qui observent survivent à un redémarrage. */
class StaffLedgersTest {

    private static final UUID ANNE = new UUID(4, 2);

    private static StaffLog.Line line(String kind, String extra, String reason) {
        return StaffLog.Line.of(kind, "Anne", "Rival", extra, reason);
    }

    @Test
    void theLogShowsTheLatestFirstAndForgetsTheOldest() {
        StaffLog log = new StaffLog();
        for (int i = 0; i <= StaffLog.MOST; i++) {
            log.write(line("avertir", "", "n" + i));
        }
        StaffLog read = StaffLog.load(log.save(new CompoundTag()));
        assertEquals(StaffLog.MOST, read.latest(5000).size());
        assertEquals("n" + StaffLog.MOST, read.latest(1).get(0).reason());
        assertEquals("n1", read.latest(5000).get(StaffLog.MOST - 1).reason());
    }

    @Test
    void aLineSaysWhatTheSiteReads() {
        StaffLog.Line mute = line("muet", "1h", "insultes");
        assertEquals("a rendu Rival muet (1h) : insultes", mute.say());
        assertEquals("1h", mute.json().get("duree").getAsString());
        assertFalse(mute.json().has("texte"));
        assertEquals("kraken", line("evenement", "kraken", "").json().get("texte").getAsString());
    }

    @Test
    void aWatcherReturnsWhereHeFirstLeft() {
        WatchLedger ledger = new WatchLedger();
        WatchLedger.Post home = new WatchLedger.Post("minecraft:overworld", 1.5, 64, -3, 90, 10, GameType.SURVIVAL);
        assertTrue(ledger.leave(ANNE, home));
        assertFalse(ledger.leave(ANNE, new WatchLedger.Post("minecraft:the_nether", 0, 0, 0, 0, 0, GameType.SPECTATOR)));
        WatchLedger read = WatchLedger.load(ledger.save(new CompoundTag()));
        assertEquals(List.of(ANNE), List.copyOf(read.watchers()));
        assertEquals(home, read.back(ANNE));
        assertNull(read.back(ANNE));
    }
}
