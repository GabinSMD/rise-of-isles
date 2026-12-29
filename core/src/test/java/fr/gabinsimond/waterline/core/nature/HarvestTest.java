package fr.gabinsimond.waterline.core.nature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.port.Harbour;
import java.util.Map;
import org.junit.jupiter.api.Test;

class HarvestTest {

    @Test
    void every_plant_is_worth_more_where_it_lacks() {
        for (Harvest one : Harvest.values()) {
            int braise = one.price(Harbour.BRAISE);
            int galet = one.price(Harbour.GALET);
            assertTrue(braise != galet && Math.min(braise, galet) > 0, one.id());
        }
    }

    @Test
    void only_whole_lots_are_sold() {
        Harvest.Sale sale = Harvest.sale(Harbour.GALET, Map.of(Harvest.ANANAS, 19, Harvest.INDIGO, 7), 100);
        assertEquals(Map.of(Harvest.ANANAS, 16), sale.taken());
        assertEquals(8, sale.doubloons());
    }

    @Test
    void a_merchant_never_spends_more_than_his_purse() {
        Map<Harvest, Integer> sack = Map.of(Harvest.INDIGO, 640, Harvest.PIMENT, 640, Harvest.TABAC, 640);
        for (int purse = 0; purse < 40; purse++) {
            assertTrue(Harvest.sale(Harbour.GALET, sack, purse).doubloons() <= purse);
        }
        assertEquals(Map.of(), Harvest.sale(Harbour.GALET, sack, -5).taken());
    }
}
