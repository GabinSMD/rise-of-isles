package fr.gabinsimond.waterline.core.crew;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DutyTest {

    @Test
    void hiredSailorsStandInForMissingMates() {
        assertEquals(4, Duty.working(4, 1));
        assertEquals(3, Duty.working(4, 2));
        assertEquals(0, Duty.working(4, 5));
        assertEquals(0, Duty.working(4, 8));
        assertEquals(4, Duty.working(4, 0));
    }

    @Test
    void everyDutyIsFoundByItsId() {
        for (Duty duty : Duty.values()) {
            assertEquals(duty, Duty.byId(duty.id()).orElseThrow());
        }
        assertTrue(Duty.byId("mousse").isEmpty());
    }

    @Test
    void namesAreNeverGivenTwice() {
        Random dice = new Random(7);
        Set<String> taken = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            Muster.Recruit one = Muster.draw(Duty.GABIER, taken, dice);
            assertFalse(taken.contains(one.name()));
            taken.add(one.name());
            assertTrue(one.title().endsWith(one.attire().woman() ? ", gabière" : ", gabier"));
        }
    }
}
