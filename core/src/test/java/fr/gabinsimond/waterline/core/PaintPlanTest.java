package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PaintPlanTest {

    private static long at(int x, int y, int z) {
        return PaintPlan.pack(x, y, z);
    }

    @Test
    void anEmptyHoldPaintsNothing() {
        PaintPlan plan = PaintPlan.between(new long[0], new long[0]);
        assertEquals(0, plan.toFill().length);
        assertEquals(0, plan.toClear().length);
        assertTrue(plan.isEmpty());
    }

    @Test
    void firstFloodFillsEverything() {
        PaintPlan plan = PaintPlan.between(new long[] {at(3, 1, 1), at(1, 1, 1)}, new long[0]);
        assertEquals(2, plan.toFill().length);
        assertEquals(0, plan.toClear().length);
        assertFalse(plan.isEmpty());
    }

    @Test
    void theResultIsSortedSoThePlanIsReproducible() {
        PaintPlan plan = PaintPlan.between(
            new long[] {at(3, 1, 1), at(1, 1, 1), at(2, 1, 1)}, new long[0]);
        long[] fill = plan.toFill();
        for (int i = 1; i < fill.length; i++) {
            assertTrue(fill[i - 1] < fill[i], "le plan doit être trié");
        }
    }

    @Test
    void anUnchangedHoldCostsNothing() {
        long[] cells = {at(1, 1, 1), at(2, 1, 1)};
        long[] shuffled = {at(2, 1, 1), at(1, 1, 1)};
        assertTrue(PaintPlan.between(cells, shuffled).isEmpty(),
            "l'ordre ne doit pas créer de travail");
    }

    @Test
    void risingWaterOnlyFillsTheNewVoxels() {
        PaintPlan plan = PaintPlan.between(
            new long[] {at(1, 1, 1), at(1, 2, 1)}, new long[] {at(1, 1, 1)});
        assertArrayEquals(new long[] {at(1, 2, 1)}, plan.toFill());
        assertEquals(0, plan.toClear().length);
    }

    @Test
    void drainingWaterOnlyClearsTheVoxelsThatEmptied() {
        PaintPlan plan = PaintPlan.between(
            new long[] {at(1, 1, 1)}, new long[] {at(1, 1, 1), at(1, 2, 1)});
        assertEquals(0, plan.toFill().length);
        assertArrayEquals(new long[] {at(1, 2, 1)}, plan.toClear());
    }

    @Test
    void aTiltingShipBothFillsAndClears() {
        // Le navire penche : l'eau quitte le côté haut et gagne le côté bas.
        PaintPlan plan = PaintPlan.between(
            new long[] {at(0, 1, 1), at(1, 1, 1)},
            new long[] {at(1, 1, 1), at(2, 1, 1)});
        assertArrayEquals(new long[] {at(0, 1, 1)}, plan.toFill());
        assertArrayEquals(new long[] {at(2, 1, 1)}, plan.toClear());
    }

    @Test
    void aVanishedCompartmentClearsAllItsWater() {
        PaintPlan plan = PaintPlan.between(new long[0], new long[] {at(5, 1, 1), at(4, 1, 1)});
        assertEquals(2, plan.toClear().length);
    }

    @Test
    void duplicatesDoNotCreatePhantomWork() {
        PaintPlan plan = PaintPlan.between(
            new long[] {at(1, 1, 1), at(1, 1, 1)}, new long[] {at(1, 1, 1)});
        assertTrue(plan.isEmpty());
    }

    @Test
    void packingRoundTripsIncludingNegativeCoordinates() {
        for (int[] c : new int[][] {{0, 0, 0}, {1, 2, 3}, {-40, -60, -80}, {100000, -5, 7}}) {
            long packed = PaintPlan.pack(c[0], c[1], c[2]);
            assertEquals(c[0], PaintPlan.unpackX(packed));
            assertEquals(c[1], PaintPlan.unpackY(packed));
            assertEquals(c[2], PaintPlan.unpackZ(packed));
        }
    }

    /**
     * Les coordonnées d'un navire Valkyrien Skies sont celles de son chantier, pas des écarts au
     * centre de la coque : elles se comptent en dizaines de millions. Un encodage dimensionné
     * sur la taille d'un navire déborde en silence, et le peintre pose son eau ailleurs. Ces
     * valeurs sont relevées sur le serveur d'essai.
     */
    @Test
    void packingSurvivesRealShipyardCoordinates() {
        for (int[] c : new int[][] {
                {-28633091, 127, 12290046},
                {-28649475, 129, 12290044},
                {33554431, 2047, -33554432},
                {-33554432, -2048, 33554431}}) {
            long packed = PaintPlan.pack(c[0], c[1], c[2]);
            assertEquals(c[0], PaintPlan.unpackX(packed), "x");
            assertEquals(c[1], PaintPlan.unpackY(packed), "y");
            assertEquals(c[2], PaintPlan.unpackZ(packed), "z");
        }
    }

    /** Deux cellules voisines d'un vrai chantier ne doivent pas se confondre. */
    @Test
    void realShipyardNeighboursStayDistinct() {
        assertTrue(PaintPlan.pack(-28633091, 127, 12290046)
            != PaintPlan.pack(-28633090, 127, 12290046));
        assertTrue(PaintPlan.pack(-28633091, 127, 12290046)
            != PaintPlan.pack(-28633091, 128, 12290046));
        assertTrue(PaintPlan.pack(-28633091, 127, 12290046)
            != PaintPlan.pack(-28633091, 127, 12290047));
    }

    @Test
    void twoDifferentCellsNeverCollide() {
        assertTrue(PaintPlan.pack(1, 0, 0) != PaintPlan.pack(0, 1, 0));
        assertTrue(PaintPlan.pack(0, 0, 1) != PaintPlan.pack(0, 1, 0));
        assertTrue(PaintPlan.pack(-1, 0, 0) != PaintPlan.pack(0, 0, -1));
    }
}
