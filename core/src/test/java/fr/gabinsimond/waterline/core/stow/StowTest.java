package fr.gabinsimond.waterline.core.stow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class StowTest {

    private static final UUID JACK = new UUID(0, 1);
    private static final UUID MARY = new UUID(0, 2);

    @Test
    void the_nine_ships_of_the_yard_fall_in_the_expected_class() {
        // Blocs comptés sur les plans, yole, pinasse, sloop, cotre, corvette, brick, trois-mâts, frégate, galion.
        int[] blocks = {174, 348, 1191, 1730, 1828, 2200, 3372, 4210, 7582};
        HullClass[] expected = {HullClass.EMBARCATION, HullClass.PETIT, HullClass.MOYEN, HullClass.MOYEN, HullClass.MOYEN,
            HullClass.GRAND, HullClass.GRAND, HullClass.VAISSEAU, HullClass.VAISSEAU};
        for (int i = 0; i < blocks.length; i++) {
            assertEquals(expected[i], HullClass.of(blocks[i]), blocks[i] + " blocs");
        }
    }

    @Test
    void a_bigger_ship_never_carries_less() {
        for (int i = 1; i < HullClass.values().length; i++) {
            assertTrue(HullClass.values()[i].shared() > HullClass.values()[i - 1].shared());
            assertTrue(HullClass.values()[i].lockers() >= HullClass.values()[i - 1].lockers());
        }
    }

    @Test
    void a_lock_takes_time_then_gapes_then_closes() {
        Lock lock = new Lock();
        assertTrue(lock.attack(JACK, 100));
        assertFalse(lock.attack(JACK, 110));
        assertFalse(lock.attack(MARY, 110));
        assertEquals(.5, lock.progress(150, 100));
        lock.burst(200, 1000);
        assertNull(lock.thief());
        assertTrue(lock.gaping(1199));
        assertFalse(lock.attack(MARY, 1199));
        assertFalse(lock.gaping(1200));
        assertTrue(lock.attack(MARY, 1200));
    }

    @Test
    void a_thief_who_walks_away_starts_again() {
        Lock lock = new Lock();
        lock.attack(JACK, 0);
        lock.release();
        assertEquals(0, lock.progress(90, 100));
        assertTrue(lock.attack(JACK, 90));
        assertEquals(.1, lock.progress(100, 100));
    }
}
