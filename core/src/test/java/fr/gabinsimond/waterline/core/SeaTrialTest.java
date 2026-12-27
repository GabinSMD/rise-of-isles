package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Le navire d'essai doit flotter, tenir debout et être manœuvrable avant qu'un joueur vienne. */
class SeaTrialTest {

    private static final int BX = 100;
    private static final int BY = 64;
    private static final int BZ = -200;

    /** Mesuré en jeu : 89 500 kg pour les 171 blocs de la coque d'essai. */
    private static final double HULL_BLOCK_KG = 89_500.0 / 171.0;

    /** Masse que Valkyrien Skies donne à un bloc qu'il ne connaît pas, donc à notre gréement. */
    private static final double RIG_BLOCK_KG = 1000.0;

    private final SeaTrial.Layout layout = SeaTrial.at(BX, BY, BZ);
    private final HullGrid grid = grid(layout.ship());
    private final List<Compartment> holds = CompartmentDetector.detect(grid, 1);

    /** Même marge de deux voxels que le balayage en jeu. */
    private static HullGrid grid(List<SeaTrial.Cell> ship) {
        int minX = ship.stream().mapToInt(SeaTrial.Cell::x).min().getAsInt() - 2;
        int minY = ship.stream().mapToInt(SeaTrial.Cell::y).min().getAsInt() - 2;
        int minZ = ship.stream().mapToInt(SeaTrial.Cell::z).min().getAsInt() - 2;
        int maxX = ship.stream().mapToInt(SeaTrial.Cell::x).max().getAsInt() + 2;
        int maxY = ship.stream().mapToInt(SeaTrial.Cell::y).max().getAsInt() + 2;
        int maxZ = ship.stream().mapToInt(SeaTrial.Cell::z).max().getAsInt() + 2;
        HullGrid grid = new HullGrid(minX, minY, minZ,
            maxX - minX + 1, maxY - minY + 1, maxZ - minZ + 1);
        for (SeaTrial.Cell cell : ship) {
            grid.setSolid(cell.x(), cell.y(), cell.z(), true);
        }
        return grid;
    }

    private List<SeaTrial.Cell> parts(SeaTrial.Part part) {
        return layout.ship().stream().filter(c -> c.part() == part).toList();
    }

    private static double mass(SeaTrial.Cell cell) {
        return cell.part() == SeaTrial.Part.HULL ? HULL_BLOCK_KG : RIG_BLOCK_KG;
    }

    private double totalMass() {
        return layout.ship().stream().mapToDouble(SeaTrialTest::mass).sum();
    }

    /** Centre de gravité, au milieu des blocs. */
    private double[] gravityCentre() {
        double[] c = new double[3];
        for (SeaTrial.Cell cell : layout.ship()) {
            c[0] += mass(cell) * (cell.x() + 0.5);
            c[1] += mass(cell) * (cell.y() + 0.5);
            c[2] += mass(cell) * (cell.z() + 0.5);
        }
        for (int i = 0; i < 3; i++) {
            c[i] /= totalMass();
        }
        return c;
    }

    private double[] dry() {
        return new double[holds.size()];
    }

    private List<BuoyantForce> forces(Plane sea, double[] water) {
        return BuoyancySolver.solve(grid, holds, water, sea, 1000.0, 9.81);
    }

    /** Le plan d'eau, incliné par rapport au navire, où la poussée porte exactement son poids. */
    private Plane equilibrium(double nx, double ny, double nz, double[] water) {
        double[] g = gravityCentre();
        double through = nx * g[0] + ny * g[1] + nz * g[2];
        double low = -30.0;
        double high = 30.0;
        for (int i = 0; i < 60; i++) {
            double mid = (low + high) / 2;
            double lift = forces(new Plane(nx, ny, nz, -(through + mid)), water).stream()
                .mapToDouble(BuoyantForce::magnitude).sum();
            if (lift < totalMass() * 9.81) {
                low = mid;
            } else {
                high = mid;
            }
        }
        return new Plane(nx, ny, nz, -(through + (low + high) / 2));
    }

    // ---------------------------------------------------------------- flottaison

    @Test
    void theShipFloatsWithItsDeckDryAndWaterUnderTheKeel() {
        // Le classificateur compte aussi pour un compartiment d'un bloc l'air au bout de chaque
        // pièce isolée (mât, vergue, gouvernail…) : on ne regarde ici que les vraies cales.
        List<Compartment> real = holds.stream().filter(h -> h.volume() > 1.0).toList();
        assertEquals(2, real.size(), "deux cales closes");
        real.forEach(h -> assertEquals(0, h.breaches().size(), "cale percée au lancement"));

        Plane sea = equilibrium(0, 1, 0, dry());
        int keel = layout.berth().minY();
        double draft = -sea.signedDistance(0, keel, 0);

        assertTrue(draft < SeaTrial.HULL_HEIGHT - 1, "le pont reste au sec, tirant " + draft);
        assertEquals(SeaTrial.LAUNCH_DRAFT, draft, 1.0, "lancé près de son équilibre");
        double underKeel = SeaTrial.WATER_DEPTH - Math.max(draft, SeaTrial.LAUNCH_DRAFT);
        assertTrue(underKeel >= 3.0, "eau sous la quille : " + underKeel);
    }

    @Test
    void aHeeledShipRightsItselfOnBothAxes() {
        double[] g = gravityCentre();
        for (int degrees : new int[] {2, 10, 20}) {
            double sin = Math.sin(Math.toRadians(degrees));
            double cos = Math.cos(Math.toRadians(degrees));

            // Dans le repère du navire, c'est la verticale du monde qui penche vers +x : le
            // flanc −x est donc le plus enfoncé, et la poussée doit s'exercer de son côté.
            double roll = 0.0;
            for (BuoyantForce f : forces(equilibrium(sin, cos, 0, dry()), dry())) {
                roll += f.magnitude()
                    * ((f.pointX() - g[0]) * cos - (f.pointY() - g[1]) * sin);
            }
            assertTrue(roll < 0, "chavire à " + degrees + "° de gîte");

            double pitch = 0.0;
            for (BuoyantForce f : forces(equilibrium(0, cos, sin, dry()), dry())) {
                pitch += f.magnitude()
                    * ((f.pointZ() - g[2]) * cos - (f.pointY() - g[1]) * sin);
            }
            assertTrue(pitch < 0, "bascule à " + degrees + "° d'assiette");
        }
    }

    @Test
    void oneFloodedHoldSinksItDeeperButNotToTheBottom() {
        // Le point 9 du protocole compare la marche avant et après : le navire doit survivre.
        double[] water = dry();
        water[0] = holds.get(0).volume();
        double fullyUnder = forces(Plane.horizontal(BY + 50.0), water).stream()
            .mapToDouble(BuoyantForce::magnitude).sum();
        assertTrue(fullyUnder > totalMass() * 9.81, "une seule cale noyée le coulerait");
    }

    @Test
    void theBreachCommandFindsOuterPlatingBelowTheWaterline() {
        // /naval breach perce d'abord au nord du point bas de la première cale. Si c'était la
        // cloison, elle réunirait les deux cales sans laisser entrer une goutte.
        Compartment first = holds.get(0);
        int z = first.sumpZ() - 1;
        assertTrue(grid.isSolid(first.sumpX(), first.sumpY(), z));
        assertFalse(grid.isSolid(first.sumpX(), first.sumpY(), z - 1), "la mer est derrière");
        assertTrue(first.sumpY() < layout.water().maxY(), "sous la flottaison");
    }

    // ---------------------------------------------------------------- gréement

    @Test
    void itCarriesEverythingTheProtocolAsksFor() {
        assertEquals(1, parts(SeaTrial.Part.HELM).size());
        assertEquals(1, parts(SeaTrial.Part.YARD).size());
        assertEquals(3, parts(SeaTrial.Part.SAIL).size());
        assertEquals(1, parts(SeaTrial.Part.RUDDER).size());
        assertEquals(1, parts(SeaTrial.Part.ANCHOR).size());
        assertFalse(parts(SeaTrial.Part.MAST).isEmpty());
    }

    @Test
    void theSailsHangInOneDropUnderTheYard() {
        SeaTrial.Cell yard = parts(SeaTrial.Part.YARD).get(0);
        List<SeaTrial.Cell> sails = parts(SeaTrial.Part.SAIL).stream()
            .sorted(Comparator.comparingInt(SeaTrial.Cell::y).reversed()).toList();
        for (int i = 0; i < sails.size(); i++) {
            assertEquals(yard.x(), sails.get(i).x());
            assertEquals(yard.y() - 1 - i, sails.get(i).y());
            assertEquals(yard.z(), sails.get(i).z());
        }
    }

    @Test
    void aPlayerOnDeckReachesTheYard() {
        int deck = layout.berth().minY() + SeaTrial.HULL_HEIGHT;
        double eyes = deck + 1.62;
        assertTrue(parts(SeaTrial.Part.YARD).get(0).y() - eyes < 3.0);
    }

    @Test
    void everyBlockHoldsToTheHelm() {
        // La barre rassemble le navire de proche en proche : un bloc isolé resterait à quai.
        Set<List<Integer>> ship = new HashSet<>();
        layout.ship().forEach(c -> ship.add(List.of(c.x(), c.y(), c.z())));
        assertEquals(layout.ship().size(), ship.size(), "deux pièces au même endroit");

        SeaTrial.Cell helm = parts(SeaTrial.Part.HELM).get(0);
        Deque<List<Integer>> queue = new ArrayDeque<>();
        queue.add(List.of(helm.x(), helm.y(), helm.z()));
        ship.remove(queue.peek());
        while (!queue.isEmpty()) {
            List<Integer> p = queue.poll();
            for (int[] d : new int[][] {
                    {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}) {
                List<Integer> next = List.of(p.get(0) + d[0], p.get(1) + d[1], p.get(2) + d[2]);
                if (ship.remove(next)) {
                    queue.add(next);
                }
            }
        }
        assertTrue(ship.isEmpty(), "détachés : " + ship);
    }

    @Test
    void fullRudderTurnsItWithinAFewLengths() {
        // Régime établi : le couple de barre égale l'amortissement de lacet, d'où ω, puis v/ω.
        double speed = 3.0;
        double torque = Propulsion.rudderTorque(
            Propulsion.MAX_RUDDER_ANGLE, speed, Propulsion.DEFAULT_RUDDER_COEFFICIENT);
        double displaced = totalMass() / 1000.0; // à l'équilibre, en m³
        double damping = -Hydrodynamics.angularDamping(displaced, 1.0,
            Hydrodynamics.gyrationRadius(grid.sizeX(), grid.sizeY(), grid.sizeZ()),
            1000.0, Hydrodynamics.ANGULAR_DAMPING);
        double radius = speed / (torque / damping);
        assertTrue(radius > SeaTrial.LENGTH && radius < 2.5 * SeaTrial.LENGTH,
            "rayon de giration : " + radius);
    }

    // ---------------------------------------------------------------- bassin

    @Test
    void theBasinHoldsItsWaterAndLeavesThePlayerOnTheQuay() {
        SeaTrial.Box water = layout.water();
        SeaTrial.Box stone = layout.stone();
        assertEquals(water.minX() - 1, stone.minX());
        assertEquals(water.maxX() + 1, stone.maxX());
        assertEquals(water.minZ() - 1, stone.minZ());
        assertEquals(water.maxZ() + 1, stone.maxZ());
        assertEquals(water.minY() - 1, stone.minY());
        assertEquals(water.maxY(), stone.maxY(), "l'eau affleure, elle ne déborde pas");

        assertTrue(stone.maxZ() < BZ, "le joueur n'est ni sur le bassin ni dedans");
        assertEquals(SeaTrial.WATER_WIDTH, water.sizeX());
        assertEquals(SeaTrial.WATER_LENGTH, water.sizeZ());
        assertEquals(SeaTrial.WATER_DEPTH, water.sizeY());
    }

    @Test
    void theShipStartsAfloatInsideTheBasinWithRoomAhead() {
        SeaTrial.Box water = layout.water();
        for (SeaTrial.Cell c : layout.ship()) {
            assertTrue(water.contains(c.x(), c.y(), c.z())
                || layout.headroom().contains(c.x(), c.y(), c.z()), "hors du bassin : " + c);
            assertEquals(c.y() <= water.maxY(), layout.berth().contains(c.x(), c.y(), c.z()),
                "la souille à remettre en eau couvre toute la part immergée");
        }
        assertTrue(layout.berth().minZ() - water.minZ() >= 90, "la course est devant l'étrave");
    }
}
