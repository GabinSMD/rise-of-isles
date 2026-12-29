package fr.gabinsimond.waterline.mc.client.dress;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MusterTest {

    @Test
    void columnsFillUpBeforeTheListGrows() {
        assertEquals(1, Muster.columns(1));
        assertEquals(1, Muster.columns(10));
        assertEquals(2, Muster.columns(11));
        assertEquals(4, Muster.columns(40));
        assertEquals(3, Muster.columns(41));
        assertEquals(4, Muster.columns(80));
    }

    @Test
    void barsFollowTheLatency() {
        assertEquals(0, Muster.strength(-1));
        assertEquals(4, Muster.strength(40));
        assertEquals(3, Muster.strength(150));
        assertEquals(2, Muster.strength(300));
        assertEquals(1, Muster.strength(2000));
    }
}
