package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class BuoyancySolverTest {

    /** Deux cales côte à côte en x, séparées par une cloison, chacune de 2 m³. */
    private static HullGrid twinHolds() {
        HullGrid grid = new HullGrid(-3, -3, -3, 13, 9, 9);
        for (int x = 0; x < 7; x++) {
            for (int y = 0; y < 3; y++) {
                for (int z = 0; z < 3; z++) {
                    boolean shell = x == 0 || x == 6 || y == 0 || y == 2 || z == 0 || z == 2;
                    if (shell || x == 3) {
                        grid.setSolid(x, y, z, true);
                    }
                }
            }
        }
        return grid;
    }

    private static List<Compartment> ordered(HullGrid grid) {
        List<Compartment> comps = CompartmentDetector.detect(grid, 1);
        comps.sort((a, b) -> Double.compare(a.centroidX(), b.centroidX()));
        return comps;
    }

    @Test
    void theWholeSubmergedEnvelopePushesUp() {
        HullGrid grid = twinHolds();
        List<Compartment> comps = ordered(grid);
        Plane sea = Plane.horizontal(100.0); // tout est immergé
        List<BuoyantForce> forces =
            BuoyancySolver.solve(grid, comps, new double[] {0.0, 0.0}, sea, 1000.0, 9.81);

        double total = forces.stream().mapToDouble(BuoyantForce::magnitude).sum();
        // 59 cellules de coque à 0,4, plus 4 m³ d'air enfermé qui déplacent en plein.
        assertEquals((59 * BuoyancySolver.HULL_DISPLACEMENT + 4) * 1000.0 * 9.81, total, 1e-6);
        assertTrue(total > 0);
    }

    @Test
    void emergedCompartmentProducesNoBuoyancy() {
        HullGrid grid = twinHolds();
        List<Compartment> comps = ordered(grid);
        Plane sea = Plane.horizontal(-100.0); // tout est hors de l'eau
        List<BuoyantForce> forces =
            BuoyancySolver.solve(grid, comps, new double[] {0.0, 0.0}, sea, 1000.0, 9.81);
        assertEquals(0.0, forces.stream().mapToDouble(BuoyantForce::magnitude).sum(), 1e-6);
    }

    @Test
    void embarkedWaterWeighsDownEvenWhenEmerged() {
        HullGrid grid = twinHolds();
        List<Compartment> comps = ordered(grid);
        Plane sea = Plane.horizontal(-100.0);
        List<BuoyantForce> forces =
            BuoyancySolver.solve(grid, comps, new double[] {2.0, 0.0}, sea, 1000.0, 9.81);

        double total = forces.stream().mapToDouble(BuoyantForce::magnitude).sum();
        assertEquals(-2 * 1000.0 * 9.81, total, 1e-6);
    }

    @Test
    void floodingOneSideCreatesAHeelingMoment() {
        HullGrid grid = twinHolds();
        List<Compartment> comps = ordered(grid);
        Plane sea = Plane.horizontal(100.0);

        // cale bâbord (x faible) pleine, tribord sèche
        List<BuoyantForce> forces =
            BuoyancySolver.solve(grid, comps, new double[] {2.0, 0.0}, sea, 1000.0, 9.81);

        // Moment autour de x = 3.5, le milieu du navire. Les forces sont comptées positives
        // vers le haut : un poids (force négative) appliqué du côté des x faibles donne un
        // produit positif, donc moment > 0 = le navire penche vers les x faibles.
        double moment = 0.0;
        for (BuoyantForce f : forces) {
            moment += f.magnitude() * (f.pointX() - 3.5);
        }
        assertTrue(moment > 0, "la cale noyée doit tirer le navire de son côté");
    }

    @Test
    void symmetricFloodingCreatesNoMoment() {
        HullGrid grid = twinHolds();
        List<Compartment> comps = ordered(grid);
        Plane sea = Plane.horizontal(100.0);
        // Les deux cales entièrement noyées : le remplissage est sans ambiguïté, les deux
        // poids s'appliquent aux centroïdes symétriques et le couple doit s'annuler.
        List<BuoyantForce> forces =
            BuoyancySolver.solve(grid, comps, new double[] {2.0, 2.0}, sea, 1000.0, 9.81);

        double moment = 0.0;
        for (BuoyantForce f : forces) {
            moment += f.magnitude() * (f.pointX() - 3.5);
        }
        assertEquals(0.0, moment, 1e-6);
    }

    @Test
    void waterActsLowerThanTheCompartmentCentroid() {
        // Colonne de 3 voxels : avec 1 m³ d'eau, le poids doit s'appliquer au voxel du bas,
        // strictement sous le centroïde géométrique.
        HullGrid grid = new HullGrid(-3, -3, -3, 9, 11, 9);
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 5; y++) {
                for (int z = 0; z < 3; z++) {
                    boolean shell = x == 0 || x == 2 || y == 0 || y == 4 || z == 0 || z == 2;
                    if (shell) {
                        grid.setSolid(x, y, z, true);
                    }
                }
            }
        }
        List<Compartment> comps = CompartmentDetector.detect(grid, 1);
        Compartment c = comps.get(0);
        Plane sea = Plane.horizontal(-100.0); // émergé : seule la force de poids subsiste

        List<BuoyantForce> forces =
            BuoyancySolver.solve(grid, comps, new double[] {1.0}, sea, 1000.0, 9.81);
        BuoyantForce weight = forces.stream().filter(f -> f.magnitude() < 0).findFirst().orElseThrow();
        assertTrue(weight.pointY() < c.centroidY(),
            "l'eau s'accumule en bas, pas au centre géométrique");
    }

    /**
     * Une structure pleine déplace moins que son volume, et coule donc seule.
     *
     * <p>Valkyrien Skies donne 500 kg au mètre cube de coque : le créditer de 1 000 kg de
     * déplacement rendrait tout assemblage insubmersible, jusqu'au bloc isolé. À 0,4, il en
     * déplace 400 et coule — ce qui porte un navire devient l'air qu'il enferme, et l'inondation
     * le lui retire.
     */
    @Test
    void bareStructureDisplacesLessThanItsVolume() {
        HullGrid grid = new HullGrid(0, 0, 0, 3, 1, 3);
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) {
                grid.setSolid(x, 0, z, true);
            }
        }
        List<BuoyantForce> forces = BuoyancySolver.solve(
            grid, List.of(), new double[0], Plane.horizontal(100.0), 1000.0, 9.81);

        double total = forces.stream().mapToDouble(BuoyantForce::magnitude).sum();
        assertEquals(9 * BuoyancySolver.HULL_DISPLACEMENT * 1000.0 * 9.81, total, 1e-6);
        assertTrue(total < 9 * 500.0 * 9.81,
            "neuf blocs de 500 kg doivent peser plus que ce qu'ils déplacent");
    }

    /**
     * Embarquer un mètre cube d'eau coûte un mètre cube de portance, pas deux.
     *
     * <p>Compter la cellule mouillée comme perdue pour le déplacement <em>et</em> lui ajouter son
     * poids ferait payer l'inondation deux fois. L'hydrostatique dit le contraire : le volume de
     * la carène ne change pas, seul le poids augmente.
     */
    @Test
    void floodingCostsItsOwnWeightAndNoMore() {
        HullGrid grid = twinHolds();
        List<Compartment> comps = ordered(grid);
        Plane sea = Plane.horizontal(100.0);

        double dry = BuoyancySolver.solve(grid, comps, new double[] {0.0, 0.0}, sea, 1000.0, 9.81)
            .stream().mapToDouble(BuoyantForce::magnitude).sum();
        double flooded =
            BuoyancySolver.solve(grid, comps, new double[] {2.0, 0.0}, sea, 1000.0, 9.81)
                .stream().mapToDouble(BuoyantForce::magnitude).sum();

        assertEquals(-2 * 1000.0 * 9.81, flooded - dry, 1e-6);
    }

    /**
     * Une cellule à cheval sur la flottaison ne porte que la moitié d'elle-même.
     *
     * <p>C'est ce test qui interdit le retour du rebond : avec un seuil, la même cellule
     * passerait de zéro à sa pleine poussée en franchissant un plan, et une coque qui monte
     * verrait une couche entière basculer d'un coup.
     */
    @Test
    void aCellStraddlingTheWaterlineCarriesHalfOfItself() {
        HullGrid grid = new HullGrid(0, 0, 0, 1, 1, 1);
        grid.setSolid(0, 0, 0, true);

        // Centre de la cellule en y = 0,5 ; mer à la même altitude : moitié immergée.
        List<BuoyantForce> half = BuoyancySolver.solve(
            grid, List.of(), new double[0], Plane.horizontal(0.5), 1000.0, 9.81);
        assertEquals(0.5 * BuoyancySolver.HULL_DISPLACEMENT * 1000.0 * 9.81,
            half.get(0).magnitude(), 1e-6);

        // Un quart de bloc plus bas : trois quarts immergés.
        List<BuoyantForce> threeQuarters = BuoyancySolver.solve(
            grid, List.of(), new double[0], Plane.horizontal(0.75), 1000.0, 9.81);
        assertEquals(0.75 * BuoyancySolver.HULL_DISPLACEMENT * 1000.0 * 9.81,
            threeQuarters.get(0).magnitude(), 1e-6);
    }

    /** La poussée croît continûment avec l'enfoncement : aucune marche d'escalier. */
    @Test
    void buoyancyGrowsSmoothlyWithDraught() {
        HullGrid grid = new HullGrid(0, 0, 0, 1, 3, 1);
        for (int y = 0; y < 3; y++) {
            grid.setSolid(0, y, 0, true);
        }
        double previous = 0.0;
        double biggestJump = 0.0;
        for (int step = 0; step <= 40; step++) {
            double waterY = step * 0.1;
            double total = BuoyancySolver
                .solve(grid, List.of(), new double[0], Plane.horizontal(waterY), 1000.0, 9.81)
                .stream().mapToDouble(BuoyantForce::magnitude).sum();
            biggestJump = Math.max(biggestJump, Math.abs(total - previous));
            previous = total;
        }
        // Un dixième de bloc d'enfoncement ne doit jamais coûter plus d'un dixième de bloc de
        // poussée. Avec un seuil, le saut valait une cellule entière.
        assertTrue(biggestJump <= 0.1 * 1000.0 * 9.81 + 1e-6,
            "saut maximal de " + biggestJump + " N, soit plus d'un dixième de cellule");
    }
}
