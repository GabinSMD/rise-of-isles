package fr.gabinsimond.waterline.core.trade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.port.Harbour;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class IsleMarketTest {

    private static final long SEED = 2017;

    private static IsleMarket at(String isle, long minute) {
        return new IsleMarket(MarketRules.PLAN, 1.3, 90 * MarketRules.MINUTE, SEED, isle, minute * MarketRules.MINUTE);
    }

    @Test
    void each_isle_makes_one_thing_of_each_port_for_the_whole_season() {
        Set<Set<Commodity>> characters = new HashSet<>();
        for (int i = 0; i < 40; i++) {
            Set<Commodity> made = new HashSet<>();
            for (Commodity goods : Commodity.values()) {
                assertEquals(at("ile-" + i, 0).sells(goods), at("ile-" + i, 50_000).sells(goods));
                if (at("ile-" + i, 0).sells(goods)) {
                    made.add(goods);
                }
            }
            assertEquals(2, made.size());
            assertEquals(2, made.stream().map(Commodity::source).distinct().count());
            characters.add(made);
        }
        assertEquals(9, characters.size(), "les neuf caractères existent");
    }

    @Test
    void two_isles_never_ask_the_same_prices() {
        assertTrue(Arrays.stream(Commodity.values()).filter(goods -> !at("a", 0).sells(goods) && !at("b", 0).sells(goods))
            .anyMatch(goods -> at("a", 0).price(goods, 0) != at("b", 0).price(goods, 0)));
    }

    @Test
    void an_isle_always_pays_more_than_what_the_port_asks() {
        MarketRules calm = new MarketRules(MarketRules.PLAN.prices(), 1.8, MarketRules.PLAN.halfLife(), 0,
            MarketRules.PLAN.swingTime(), 0, 1.5, 0.7);
        for (int i = 0; i < 40; i++) {
            IsleMarket isle = new IsleMarket(calm, 1.3, 0, SEED, "ile-" + i, 0);
            for (Commodity goods : Commodity.values()) {
                assertTrue(isle.sells(goods) || isle.total(goods, 0, 4) > 4 * goods.basePrice(), "ile-" + i + goods);
            }
        }
    }

    /** Deux îles voisines tenues par le même équipage : la route s'épuise au lieu de couler sans fin. */
    @Test
    void running_between_two_isles_dries_up() {
        for (int i = 0; i < 20; i++) {
            IsleMarket here = at("ile-" + i, 0);
            IsleMarket there = at("ile-" + (i + 1), 0);
            for (Commodity goods : Commodity.values()) {
                if (here.sells(goods) && !there.sells(goods)) {
                    double bought = 0;
                    double given = 0;
                    int trips = 0;
                    while (there.total(goods, given, 4) > here.total(goods, bought, 4)) {
                        bought = here.after(goods, bought, 4);
                        given = there.after(goods, given, 4);
                        assertTrue(++trips < 8, goods + " rapporte encore après " + trips + " voyages");
                    }
                }
            }
        }
    }

    @Test
    void its_craving_is_something_it_buys_and_does_not_last() {
        Set<Commodity> wanted = new HashSet<>();
        for (long minute = 0; minute < 3000; minute += 10) {
            IsleMarket isle = at("ile-3", minute);
            Commodity goods = isle.craves().orElseThrow();
            assertTrue(!isle.sells(goods));
            assertTrue(isle.minutesLeft() >= 1 && isle.minutesLeft() <= 90, "" + isle.minutesLeft());
            assertEquals(goods, at("ile-3", minute + isle.minutesLeft() - 1).craves().orElseThrow());
            wanted.add(goods);
        }
        assertEquals(4, wanted.size());
        assertEquals(2, Harbour.values().length, "une marchandise vendue par port : voir IsleMarket.sold");
    }

    @Test
    void the_crew_share_is_small_and_capped() {
        assertEquals(5, IsleMarket.share(100, 5, 60));
        assertEquals(0, IsleMarket.share(19, 5, 60));
        assertEquals(3, IsleMarket.share(1000, 5, 3));
        assertEquals(0, IsleMarket.share(1000, 5, 0));
    }
}
