package fr.gabinsimond.waterline.core.trade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.port.Harbour;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MarketTest {

    private static final long SEED = 2017;

    /** Ni cours ni nouvelle : l'encombrement seul. */
    private static final MarketRules CALM = with(0, 0);
    private final Market calm = new Market(CALM, SEED, 0);

    private static MarketRules with(double swing, long newsTime) {
        MarketRules plan = MarketRules.PLAN;
        return new MarketRules(plan.prices(), plan.crossing(), plan.halfLife(), swing,
            plan.swingTime(), newsTime, plan.shortage(), plan.arrival());
    }

    private static Market at(long minute) {
        return new Market(MarketRules.PLAN, SEED, minute * MarketRules.MINUTE);
    }

    @Test
    void every_crossing_pays_and_no_ship_returns_empty() {
        for (Commodity c : Commodity.values()) {
            int bought = calm.total(c.source(), c, 0, 8);
            int sold = calm.total(c.source().other(), c, 0, 8);
            assertTrue(sold > bought * 1.1, c + " : " + bought + " puis " + sold);
        }
        for (Harbour port : Harbour.values()) {
            assertEquals(3, Arrays.stream(Commodity.values()).filter(c -> Market.sells(port, c)).count());
        }
    }

    @Test
    void whatever_the_course_a_small_load_never_loses_money() {
        for (long minute = 0; minute < 6000; minute += 7) {
            Market market = at(minute);
            for (Commodity c : Commodity.values()) {
                int bought = market.total(c.source(), c, 0, 4);
                int sold = market.total(c.source().other(), c, 0, 4);
                assertTrue(sold > bought, c + " à " + minute + " : " + bought + " puis " + sold);
            }
        }
    }

    @Test
    void the_best_route_changes() {
        Set<Commodity> best = new HashSet<>();
        for (long minute = 0; minute < 6000; minute += 45) {
            Market market = at(minute);
            best.add(Arrays.stream(Commodity.values()).max(java.util.Comparator.comparingDouble(c ->
                (double) market.total(c.source().other(), c, 0, 8)
                    / market.total(c.source(), c, 0, 8))).orElseThrow());
        }
        assertEquals(Commodity.values().length, best.size(), "chaque marchandise a son heure : " + best);
    }

    @Test
    void selling_lowers_the_price_and_buying_raises_it() {
        Harbour buyer = Harbour.GALET;
        double full = Market.after(buyer, Commodity.SUCRE, 0, 10);
        assertTrue(calm.price(buyer, Commodity.SUCRE, full) < calm.price(buyer, Commodity.SUCRE, 0));
        double bare = Market.after(Harbour.BRAISE, Commodity.SUCRE, 0, 10);
        assertTrue(calm.price(Harbour.BRAISE, Commodity.SUCRE, bare)
            > calm.price(Harbour.BRAISE, Commodity.SUCRE, 0));
    }

    @Test
    void one_big_load_costs_the_same_as_many_small_ones() {
        Market market = at(100);
        double glut = 0;
        int oneByOne = 0;
        for (int i = 0; i < 12; i++) {
            oneByOne += market.price(Harbour.GALET, Commodity.FER, glut);
            glut = Market.after(Harbour.GALET, Commodity.FER, glut, 1);
        }
        assertEquals(oneByOne, market.total(Harbour.GALET, Commodity.FER, 0, 12));
    }

    @Test
    void the_same_route_stops_paying_then_recovers() {
        double glut = 40;
        assertTrue(calm.price(Harbour.GALET, Commodity.FER, glut)
            <= calm.price(Harbour.BRAISE, Commodity.FER, 0));
        assertEquals(20, calm.settle(glut, (long) CALM.halfLife()), 1e-9);
        assertEquals(glut, calm.settle(glut, -5), 1e-9);
    }

    @Test
    void trading_keeps_prices_between_half_and_double() {
        for (double glut : new double[] {-1e6, 1e6}) {
            int price = calm.price(Harbour.BRAISE, Commodity.FER, glut);
            assertTrue(price >= 9 && price <= 36, "prix " + price);
        }
    }

    @Test
    void courses_move_slowly_within_their_bounds_and_apart_from_each_other() {
        Market market = at(0);
        double low = 2;
        double high = 0;
        double apart = 0;
        double before = market.course(Harbour.BRAISE, Commodity.SUCRE, 0);
        for (long tick = MarketRules.MINUTE; tick < 6000 * MarketRules.MINUTE; tick += MarketRules.MINUTE) {
            double course = market.course(Harbour.BRAISE, Commodity.SUCRE, tick);
            assertTrue(Math.abs(course - before) < 0.02, "saut de " + (course - before));
            apart = Math.max(apart, Math.abs(course - market.course(Harbour.GALET, Commodity.SUCRE, tick)));
            low = Math.min(low, course);
            high = Math.max(high, course);
            before = course;
        }
        assertTrue(low >= 0.85 && low < 0.9 && high <= 1.15 && high > 1.1, low + " à " + high);
        assertTrue(apart > 0.1);
    }

    @Test
    void the_trend_tells_the_truth() {
        for (long minute = 0; minute < 600; minute++) {
            double now = at(minute).course(Harbour.GALET, Commodity.EPICES, minute * MarketRules.MINUTE);
            double later = at(minute).course(Harbour.GALET, Commodity.EPICES, (minute + 10) * MarketRules.MINUTE);
            int trend = at(minute).trend(Harbour.GALET, Commodity.EPICES);
            assertTrue(trend == 0 || trend == Math.signum(later - now));
        }
    }

    @Test
    void news_lasts_its_time_moves_the_price_and_covers_every_case() {
        Set<String> seen = new HashSet<>();
        for (long turn = 0; turn < 400; turn++) {
            MarketNews news = at(turn * 45).news().orElseThrow();
            assertEquals(news, at(turn * 45 + 44).news().orElseThrow());
            assertEquals(45, news.minutesLeft(turn * 45 * MarketRules.MINUTE));
            assertEquals(1, news.minutesLeft(news.ends() - 1));
            seen.add(news.port() + " " + news.goods());
            int with = at(turn * 45).price(news.port(), news.goods(), 0);
            int without = new Market(with(0.15, 0), SEED, turn * 45 * MarketRules.MINUTE)
                .price(news.port(), news.goods(), 0);
            assertTrue(news.shortage() ? with > without : with < without, news.text());
        }
        assertEquals(12, seen.size());
        assertTrue(calm.news().isEmpty());
    }

    @Test
    void two_worlds_do_not_share_their_prices_but_a_restart_keeps_them() {
        assertEquals(at(500).price(Harbour.GALET, Commodity.EPICES, 0),
            at(500).price(Harbour.GALET, Commodity.EPICES, 0));
        assertNotEquals(at(500).course(Harbour.GALET, Commodity.EPICES, 0),
            new Market(MarketRules.PLAN, SEED + 1, 0).course(Harbour.GALET, Commodity.EPICES, 0));
    }

    @Test
    void names_read_well() {
        assertEquals("de sucre", Commodity.SUCRE.of());
        assertEquals("d'épices", Commodity.EPICES.of());
        assertEquals("d'étoffes", Commodity.ETOFFES.of());
        assertEquals("de rhum", Commodity.RHUM.of());
        assertFalse(new MarketNews(Harbour.BRAISE, Commodity.RHUM, 0).shortage());
        assertTrue(new MarketNews(Harbour.GALET, Commodity.RHUM, 0).shortage());
    }

    @Test
    void ids_round_trip() {
        for (Commodity c : Commodity.values()) {
            assertEquals(c, Commodity.byId(c.id()).orElseThrow());
        }
        assertTrue(Commodity.byId("tabac").isEmpty());
    }

    @Test
    void a_fair_doubles_one_price_and_a_full_hold_brings_it_back_down() {
        Market fair = new Market(CALM, SEED, 0, new Fair(Harbour.BRAISE, Commodity.EPICES, 2));
        assertEquals(2.0 * calm.price(Harbour.BRAISE, Commodity.EPICES, 0),
            fair.price(Harbour.BRAISE, Commodity.EPICES, 0), 1);
        assertEquals(calm.price(Harbour.BRAISE, Commodity.ETOFFES, 0), fair.price(Harbour.BRAISE, Commodity.ETOFFES, 0));
        assertEquals(calm.price(Harbour.GALET, Commodity.EPICES, 0), fair.price(Harbour.GALET, Commodity.EPICES, 0));
        // Vingt caisses d'un coup, et la suivante ne vaut plus que le prix d'un jour ordinaire.
        assertTrue(fair.price(Harbour.BRAISE, Commodity.EPICES, 20) <= calm.price(Harbour.BRAISE, Commodity.EPICES, 0));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
            () -> new Fair(Harbour.BRAISE, Commodity.RHUM, 2));
    }
}
