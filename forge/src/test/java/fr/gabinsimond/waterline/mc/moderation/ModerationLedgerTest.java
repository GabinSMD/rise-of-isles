package fr.gabinsimond.waterline.mc.moderation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/** Un silence, un avertissement et un dossier survivent à un redémarrage, et finissent à l'heure. */
class ModerationLedgerTest {

    private static final UUID MORVAN = new UUID(4, 2);
    private static final UUID LIA = new UUID(0, 1);

    private static ModerationLedger reload(ModerationLedger ledger) {
        return ModerationLedger.load(ledger.save(new CompoundTag()));
    }

    private static Entry entry(String kind, UUID player, String reason, long until) {
        return Entry.of(kind, player, "Morvan", "Anne", reason, until, "");
    }

    @Test
    void aSilenceEndsOnTimeAndSurvivesARestart() {
        long now = System.currentTimeMillis();
        ModerationLedger ledger = new ModerationLedger();
        ledger.mute(entry("muet", MORVAN, "insultes", now + 60_000));
        ledger.mute(entry("muet", LIA, "", 0));
        ModerationLedger read = reload(ledger);
        assertNotNull(read.silence(MORVAN, now));
        assertNull(read.silence(MORVAN, now + 60_000));
        assertNotNull(read.silence(LIA, now + 1_000_000_000L), "sans fin, il dure");
        assertTrue(read.unmute(LIA));
        assertNull(read.silence(LIA, now));
        assertFalse(read.unmute(LIA));
    }

    @Test
    void anAbsentReadsHisWarningOnce() {
        ModerationLedger ledger = new ModerationLedger();
        Entry warning = entry("avertir", MORVAN, "dernière fois", 0);
        ledger.leave(warning);
        ModerationLedger read = reload(ledger);
        assertTrue(read.collect(LIA).isEmpty());
        assertEquals(List.of(warning), read.collect(MORVAN));
        assertTrue(reload(read).collect(MORVAN).isEmpty());
    }

    @Test
    void aFileShowsTheLatestFirstAndForgetsTheOldest() {
        ModerationLedger ledger = new ModerationLedger();
        for (int i = 0; i < ModerationLedger.MAX_ENTRIES + 1; i++) {
            ledger.write(entry("signaler", i == 0 ? LIA : MORVAN, "n" + i, 0));
        }
        ModerationLedger read = reload(ledger);
        assertTrue(read.about(LIA, 10).isEmpty());
        assertEquals("n" + ModerationLedger.MAX_ENTRIES, read.about(MORVAN, 10).get(0).reason());
        assertEquals(10, read.about(MORVAN, 10).size());
    }

    @Test
    void aReportIsSettledOnceAndStaysSettled() {
        ModerationLedger ledger = new ModerationLedger();
        Entry first = entry("signaler", MORVAN, "il vole", 0);
        Entry second = entry("signaler", LIA, "elle triche", 0);
        Entry warning = entry("avertir", MORVAN, "", 0);
        List.of(first, second, warning).forEach(ledger::write);
        assertEquals(List.of(second, first), ledger.reports());
        assertEquals(first, ledger.settle(first.id()));
        assertNull(ledger.settle(first.id()));
        assertNull(ledger.settle(warning.id()), "ce n'est pas un signalement");
        assertEquals(List.of(second), reload(ledger).reports());
        assertEquals(2, reload(ledger).about(MORVAN, 10).size(), "réglé, il reste au dossier");
    }

    @Test
    void readsAndSaysDurations() {
        assertEquals(1_800_000, Duration.parse("30m"));
        assertEquals(7 * 86_400_000L, Duration.parse("7j"));
        assertEquals(Duration.FOREVER, Duration.parse("toujours"));
        for (String wrong : List.of("", "0m", "-5m", "10", "10s", "99999j", "1h30m", "Toujours")) {
            assertEquals(Duration.INVALID, Duration.parse(wrong), wrong);
        }
        assertEquals("1 minute", Duration.say(1));
        assertEquals("60 minutes", Duration.say(3_600_000));
        assertEquals("2 heures", Duration.say(7_200_000));
        assertEquals("24 heures", Duration.say(86_400_000));
        assertEquals("7 jours", Duration.say(7 * 86_400_000L));
    }
}
