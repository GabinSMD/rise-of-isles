package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Le comportement promis par la spec, bout en bout, sans Minecraft. */
class SinkingScenarioTest {

    /** Coque 9x5x5 à deux cales, cloison en x=4. */
    private static HullGrid ship() {
        HullGrid grid = new HullGrid(-4, -4, -4, 17, 13, 13);
        for (int x = 0; x < 9; x++) {
            for (int y = 0; y < 5; y++) {
                for (int z = 0; z < 5; z++) {
                    boolean shell = x == 0 || x == 8 || y == 0 || y == 4 || z == 0 || z == 4;
                    if (shell || x == 4) {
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
    void aBallBelowTheWaterlineFloodsOneHoldAndHeelsTheShip() {
        HullGrid grid = ship();
        assertEquals(2, ordered(grid).size());

        // Un boulet perce le flanc bâbord à hauteur y=1
        grid.setSolid(0, 1, 2, false);
        List<Compartment> comps = ordered(grid);
        assertEquals(2, comps.size());
        assertEquals(1, comps.get(0).breaches().size(), "seule la cale bâbord est percée");
        assertEquals(0, comps.get(1).breaches().size());

        // Flottaison à y=3 : la brèche est à 2 m sous l'eau
        Plane sea = Plane.horizontal(3.0);
        FloodConfig cfg = FloodConfig.defaults();

        double[] water = {0.0, 0.0};
        for (int tick = 0; tick < 4000; tick++) {
            water[0] = FloodModel.tick(grid, comps.get(0), sea, water[0], 0.05, cfg);
            water[1] = FloodModel.tick(grid, comps.get(1), sea, water[1], 0.05, cfg);
        }

        assertTrue(water[0] > 0.0, "la cale percée embarque de l'eau");
        assertEquals(0.0, water[1], 1e-9, "la cale intacte reste sèche : le cloisonnement sauve");

        // Le déséquilibre doit produire un couple vers bâbord. Forces positives vers le haut :
        // le poids de l'eau embarquée à bâbord (x faible) rend le moment positif.
        List<BuoyantForce> forces = BuoyancySolver.solve(grid, comps, water, sea, 1000.0, 9.81);
        double moment = 0.0;
        for (BuoyantForce f : forces) {
            moment += f.magnitude() * (f.pointX() - 4.5);
        }
        assertTrue(moment > 0, "le navire doit gîter du côté noyé");
    }

    @Test
    void aDeeperBreachFloodsFasterThanAShallowOne() {
        HullGrid shallow = ship();
        shallow.setSolid(0, 3, 2, false); // brèche haute
        HullGrid deep = ship();
        deep.setSolid(0, 1, 2, false); // brèche basse

        Plane sea = Plane.horizontal(5.0);
        FloodConfig cfg = new FloodConfig(0.6, 9.81, 0.15, 1e-3, 0);

        double shallowWater = FloodModel.tick(
            shallow, ordered(shallow).get(0), sea, 0.0, 1.0, cfg);
        double deepWater = FloodModel.tick(
            deep, ordered(deep).get(0), sea, 0.0, 1.0, cfg);

        assertTrue(deepWater > shallowWater,
            "plus la brèche est profonde, plus la charge est forte");
    }

    @Test
    void aThreeByThreeHatchIsNotABreach() {
        HullGrid grid = ship();
        for (int y = 1; y <= 3; y++) {
            for (int z = 1; z <= 3; z++) {
                grid.setSolid(0, y, z, false);
            }
        }
        List<Compartment> comps = ordered(grid);
        // La cale bâbord est ouverte sur la mer : il ne reste que la cale tribord
        assertEquals(1, comps.size());
        assertEquals(0, comps.get(0).breaches().size());
    }
}
