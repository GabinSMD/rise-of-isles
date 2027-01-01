package fr.gabinsimond.waterline.core.shipyard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class BlueprintTest {

    /** Le prix d'un canon au comptoir. */
    private static final int GUN = 40;

    @Test
    void lePremierPlanEstALaPorteeDUnNouveauVenu() {
        assertTrue(Blueprint.PINASSE.price() + Blueprint.PINASSE.labour() <= 60);
    }

    @Test
    void leChantierNeVendPasDeCanonsAuRabais() {
        for (Blueprint one : Blueprint.values()) {
            assertTrue(one.labour() >= one.guns() * GUN, one.id());
        }
    }

    @Test
    void laListeVaDuMoinsCherAuPlusCher() {
        for (int i = 1; i < Blueprint.values().length; i++) {
            assertTrue(Blueprint.values()[i].price() > Blueprint.values()[i - 1].price(), Blueprint.values()[i].id());
        }
    }

    @Test
    void chaqueIdentifiantRetrouveSonPlan() {
        for (Blueprint one : Blueprint.values()) {
            assertEquals(one, Blueprint.byId(one.id()).orElseThrow());
        }
        assertTrue(Blueprint.byId("radeau").isEmpty());
    }

    @Test
    void lesPlacesVontDeLaPlusProcheALaPlusLointaineAQuelquesBlocsPres() {
        List<Slipway.Berth> berths = Slipway.berths(11, 50, 1, 0, 38);
        assertFalse(berths.isEmpty());
        double before = 0;
        for (Slipway.Berth berth : berths) {
            assertTrue(berth.away() > before - 4 && berth.away() >= Slipway.NEAREST && berth.away() <= 38);
            before = Math.max(before, berth.away());
        }
    }

    @Test
    void aDistanceEgaleLEtraveRegardeLeLarge() {
        // Le large est à l'est : un quart de tour à droite depuis le nord.
        assertEquals(1, Slipway.berths(10, 10, 1, 0, 20).get(0).quarters());
        assertEquals(2, Slipway.berths(10, 10, 0, 1, 20).get(0).quarters());
        assertEquals(0, Slipway.berths(10, 10, 0, -1, 20).get(0).quarters());
        assertEquals(3, Slipway.berths(10, 10, -1, 0, 20).get(0).quarters());
    }

    /** La yole, allongée d'une case par sa figure de proue, naissait l'étrave vers le quai et s'y échouait. */
    @Test
    void uneCaseDePlusNeTourneNiNEloigneLeNavire() {
        for (int deep = 10; deep < 60; deep++) {
            Slipway.Berth first = Slipway.berths(5, deep, 0, -1, 38).get(0);
            assertEquals(0, first.quarters(), "longueur " + deep);
            assertTrue(first.away() < Slipway.NEAREST + 4, "longueur " + deep);
        }
    }
}
