package fr.gabinsimond.waterline.core.tally;

import static org.junit.jupiter.api.Assertions.assertEquals;

import fr.gabinsimond.waterline.core.season.Deed;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TallyTest {

    private final Tally tally = new Tally();

    @Test
    void timeAndWayAreToldEveryTenMinutesOnly() {
        for (int i = 0; i < 599; i++) {
            tally.pass(1, 5);
        }
        assertEquals(0, tally.toldMinutes());
        assertEquals(0, tally.toldWay());
        tally.pass(1, 5);
        assertEquals(10, tally.toldMinutes());
        assertEquals(3000, tally.toldWay());
        tally.pass(30, 100);
        assertEquals(3000, tally.toldWay());
    }

    @Test
    void leavingOrADeedTellsTheRest() {
        tally.pass(120, 800);
        tally.did(Deed.NAVIRE);
        assertEquals(2, tally.toldMinutes());
        assertEquals(800, tally.toldWay());
        tally.pass(60, 10);
        tally.settle();
        assertEquals(3, tally.toldMinutes());
    }

    @Test
    void everyDeedCountsEvenRepeated() {
        tally.did(Deed.NAVIRE);
        tally.did(Deed.NAVIRE);
        tally.did(Deed.ILE);
        tally.lose();
        assertEquals(Map.of(Deed.NAVIRE, 2, Deed.ILE, 1), tally.deeds());
        assertEquals(1, tally.lost());
    }

    @Test
    void oneIsSingularManyArePlural() {
        assertEquals("Navire coulé", Deed.NAVIRE.title(1));
        assertEquals("Navires coulés", Deed.NAVIRE.title(2));
    }
}
