package fr.gabinsimond.waterline.core.folk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.port.Dweller;
import fr.gabinsimond.waterline.core.port.Harbour;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GarbTest {

    @Test
    void theTradeDecidesTheClothes() {
        assertEquals(Garb.FORGERON, Garb.guess("Marc, forgeron").garb());
        assertEquals(Garb.PECHEUR, Garb.guess("Luc, pécheur").garb());
        assertEquals(Garb.PIRATE, Garb.guess("Anne, filbustier").garb());
        assertEquals(Garb.CAPITAINE, Garb.guess("Paul, capitaine").garb());
        assertEquals(Garb.NOTABLE, Garb.guess("Rosa, fille du capitaine").garb());
        assertEquals(Garb.MATELOT, Garb.guess("Hugo, cannonier").garb());
        assertEquals(Garb.GARDE, Garb.guess("Garde").garb());
        assertEquals(Garb.VAGABOND, Garb.guess("Léon, vieux alcoolique").garb());
    }

    @Test
    void theOldLookOldAndTheWomenLikeWomen() {
        assertEquals(Garb.FACES - 1, Garb.guess("Léon, vieux pirate").face());
        assertTrue(Garb.guess("Perrine, paysanne").woman());
        assertFalse(Garb.guess("Gaston, paysan").woman());
    }

    @Test
    void theSamePersonIsAlwaysDressedAlikeButTheCrowdIsNot() {
        assertEquals(Garb.guess("Tristan"), Garb.guess("Tristan"));
        Set<Attire> crowd = new HashSet<>();
        for (int i = 0; i < 60; i++) {
            crowd.add(Garb.guess("Marin" + (char) ('a' + i % 26) + i + "o"));
        }
        assertTrue(crowd.size() > 3, crowd.toString());
    }

    @Test
    void anAttireIsReadBackFromItsName() {
        for (Garb garb : Garb.values()) {
            Attire one = new Attire(garb, garb.ordinal() % 2 == 0, garb.ordinal());
            assertEquals(one, Attire.byId(one.id()).orElseThrow());
            assertFalse(garb.idle().isEmpty());
        }
        assertTrue(Attire.byId("").isEmpty());
        assertTrue(Attire.byId("roi_h0").isEmpty());
    }

    @Test
    void noTwoPeopleOfOnePortLookAlike() {
        for (Harbour harbour : Harbour.values()) {
            Set<Attire> seen = new HashSet<>();
            for (Dweller one : Dweller.values()) {
                assertTrue(seen.add(one.attire(harbour)), one + " à " + harbour);
            }
        }
    }
}
