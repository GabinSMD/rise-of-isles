package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class SeaPlaneTest {

    @Test
    void uprightShipGivesAHorizontalPlane() {
        // shipToWorld = identité translatée : y_monde = y_navire + 40
        Plane sea = SeaPlane.fromShipToWorld(0, 1, 0, 40, 63);
        // un voxel à y=23 en repère navire est donc à y=63 en monde, pile à la surface
        assertEquals(0.0, sea.signedDistance(0, 23, 0), 1e-9);
        assertEquals(1.0, sea.signedDistance(0, 24, 0), 1e-9);
        assertEquals(-2.0, sea.signedDistance(0, 21, 0), 1e-9);
    }

    @Test
    void heeledShipTiltsThePlaneInShipCoordinates() {
        // Navire gîté de 45° autour de z : la ligne y de shipToWorld devient (sin, cos, 0)
        double s = Math.sqrt(0.5);
        Plane sea = SeaPlane.fromShipToWorld(s, s, 0, 0, 0);
        assertEquals(s, sea.nx(), 1e-9);
        assertEquals(s, sea.ny(), 1e-9);
        // un point décalé vers +x est plus haut, exactement comme dans le monde
        assertEquals(s, sea.signedDistance(1, 0, 0), 1e-9);
        assertEquals(2 * s, sea.signedDistance(1, 1, 0), 1e-9);
    }

    @Test
    void normalisesTheRowSoThePlaneStaysUnit() {
        // Navire à l'échelle 2 : la ligne fait une longueur 2, le plan doit rester unitaire.
        Plane sea = SeaPlane.fromShipToWorld(0, 2, 0, 0, 10);
        assertEquals(1.0, Math.sqrt(sea.nx() * sea.nx() + sea.ny() * sea.ny() + sea.nz() * sea.nz()), 1e-9);

        // La flottaison tombe au bon endroit : y_monde = 2·y_navire vaut 10 en y_navire = 5.
        assertEquals(0.0, sea.signedDistance(0, 5, 0), 1e-9);

        // Et les distances restent en unités NAVIRE, pas en mètres monde. Le voxel suivant
        // est à 1 voxel au-dessus de la nappe, même si le monde le voit 2 m plus haut :
        // naval-core compte des voxels de 1 m³ partout, du tri de WaterSurface au comptage
        // de la poussée. Mesurer cette seule distance en mètres monde ferait diverger
        // Torricelli d'Archimède sur un navire mis à l'échelle.
        assertEquals(1.0, sea.signedDistance(0, 6, 0), 1e-9);
    }

    @Test
    void waterLevelShiftsThePlaneWithoutTurningIt() {
        Plane low = SeaPlane.fromShipToWorld(0, 1, 0, 0, 10);
        Plane high = SeaPlane.fromShipToWorld(0, 1, 0, 0, 20);
        assertEquals(low.signedDistance(0, 30, 0) - 10.0, high.signedDistance(0, 30, 0), 1e-9);
    }

    @Test
    void rejectsADegenerateRow() {
        assertThrows(IllegalArgumentException.class,
            () -> SeaPlane.fromShipToWorld(0, 0, 0, 5, 63));
    }

    /**
     * Sur un navire gîté, la distance rendue doit rester la hauteur au-dessus de la mer.
     *
     * <p>Ce test fixe le contrat qui a coûté un naufrage : la ligne passée doit être celle qui
     * produit le y monde. Pour une gîte de 30° autour de l'axe z, cette ligne vaut
     * {@code (sin θ, cos θ, 0)} — tandis que la <em>colonne</em> correspondante vaut
     * {@code (−sin θ, cos θ, 0)}. Les deux ne se distinguent que si le navire penche, ce qui est
     * précisément la raison pour laquelle l'erreur a survécu à tous les essais sur navire droit.
     */
    @Test
    void aHeeledShipStillMeasuresHeightAboveTheSea() {
        double heel = Math.toRadians(30);
        double rowX = Math.sin(heel);
        double rowY = Math.cos(heel);
        double translationY = 10.0;
        double waterY = 12.0;

        Plane sea = SeaPlane.fromShipToWorld(rowX, rowY, 0.0, translationY, waterY);

        // Un point du navire, et sa hauteur monde selon la même ligne.
        double px = 2.0;
        double py = 3.0;
        double pz = 5.0;
        double worldY = rowX * px + rowY * py + translationY;

        assertEquals(worldY - waterY, sea.signedDistance(px, py, pz), 1e-9);
    }

    /** Le contraire du test précédent : la colonne donnerait une hauteur fausse. */
    @Test
    void takingTheColumnInsteadOfTheRowWouldBeWrong() {
        double heel = Math.toRadians(30);
        Plane fromRow = SeaPlane.fromShipToWorld(
            Math.sin(heel), Math.cos(heel), 0.0, 10.0, 12.0);
        Plane fromColumn = SeaPlane.fromShipToWorld(
            -Math.sin(heel), Math.cos(heel), 0.0, 10.0, 12.0);

        assertNotEquals(fromRow.signedDistance(2.0, 3.0, 5.0),
            fromColumn.signedDistance(2.0, 3.0, 5.0), 1e-9);
    }
}
