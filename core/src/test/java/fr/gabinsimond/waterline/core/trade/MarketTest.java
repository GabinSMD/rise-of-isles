package fr.gabinsimond.waterline.core.trade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.port.Harbour;
import org.junit.jupiter.api.Test;

class MarketTest {

    @Test
    void every_crossing_pays_and_no_ship_returns_empty() {
        for (Commodity c : Commodity.values()) {
            int bought = Market.total(c.source(), c, 0, 8);
            int sold = Market.total(c.source().other(), c, 0, 8);
            assertTrue(sold > bought * 1.2, c + " : " + bought + " puis " + sold);
        }
        for (Harbour port : Harbour.values()) {
            assertTrue(java.util.Arrays.stream(Commodity.values()).anyMatch(c -> Market.sells(port, c)));
        }
    }

    @Test
    void selling_lowers_the_price_and_buying_raises_it() {
        Harbour buyer = Harbour.GALET;
        double full = Market.after(buyer, Commodity.SUCRE, 0, 10);
        assertTrue(Market.price(buyer, Commodity.SUCRE, full) < Market.price(buyer, Commodity.SUCRE, 0));
        double bare = Market.after(Harbour.BRAISE, Commodity.SUCRE, 0, 10);
        assertTrue(Market.price(Harbour.BRAISE, Commodity.SUCRE, bare)
            > Market.price(Harbour.BRAISE, Commodity.SUCRE, 0));
    }

    @Test
    void one_big_load_costs_the_same_as_many_small_ones() {
        double glut = 0;
        int oneByOne = 0;
        for (int i = 0; i < 12; i++) {
            oneByOne += Market.price(Harbour.GALET, Commodity.FER, glut);
            glut = Market.after(Harbour.GALET, Commodity.FER, glut, 1);
        }
        assertEquals(oneByOne, Market.total(Harbour.GALET, Commodity.FER, 0, 12));
    }

    @Test
    void the_same_route_stops_paying_then_recovers() {
        double glut = 40;
        assertTrue(Market.price(Harbour.GALET, Commodity.FER, glut)
            <= Market.price(Harbour.BRAISE, Commodity.FER, 0));
        assertEquals(20, Market.settle(glut, (long) Market.HALF_LIFE_TICKS), 1e-9);
        assertEquals(glut, Market.settle(glut, -5), 1e-9);
    }

    @Test
    void prices_stay_between_half_and_double() {
        for (double glut : new double[] {-1e6, 1e6}) {
            int price = Market.price(Harbour.BRAISE, Commodity.FER, glut);
            assertTrue(price >= 9 && price <= 36, "prix " + price);
        }
    }

    @Test
    void ids_round_trip() {
        for (Commodity c : Commodity.values()) {
            assertEquals(c, Commodity.byId(c.id()).orElseThrow());
        }
        assertTrue(Commodity.byId("rhum").isEmpty());
    }
}
