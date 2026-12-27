package fr.gabinsimond.waterline.core.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.port.WreckSite;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** Toute graine doit donner un monde jouable : on ne choisit pas la sienne à la main. */
class ArchipelagoTest {

    private static final Map<Long, Archipelago> WORLDS = new ConcurrentHashMap<>();

    /** Le relief d'un monde prend une seconde ou deux : chaque graine n'est calculée qu'une fois. */
    private static Archipelago world(long seed) {
        return WORLDS.computeIfAbsent(seed, Archipelago::new);
    }

    @AfterAll
    static void forget() {
        WORLDS.clear();
    }

    static LongStream seeds() {
        return LongStream.concat(LongStream.range(0, 24),
            LongStream.of(-1, Long.MIN_VALUE, Long.MAX_VALUE, -7_340_112_298_341L));
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void twelveIslesFitWithRoomToSail(long seed) {
        Archipelago world = world(seed);
        List<Isle> isles = world.isles();
        assertEquals(12, isles.size());
        for (Isle isle : isles) {
            assertEquals(IsleName.values()[isles.indexOf(isle)], isle.name());
            assertTrue(Math.hypot(isle.x(), isle.z()) + isle.waters() < Archipelago.WORLD_RADIUS,
                isle.name() + " déborde du monde");
            assertTrue(isle.waters() - isle.reach() >= 60, "assez d'eau pour un blocus");
            for (Isle other : isles) {
                if (other != isle) {
                    assertTrue(Archipelago.distance(isle, other) >= isle.waters() + other.waters(),
                        isle.name() + " et " + other.name() + " partagent leurs eaux");
                }
            }
        }
        double crossing = Archipelago.distance(world.isle(IsleName.BRAISE), world.isle(IsleName.GALET));
        assertTrue(crossing > 1250 && crossing < 1800, "première traversée : " + crossing);
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void noLandBeyondTheReachOfAnIsle(long seed) {
        Archipelago world = world(seed);
        for (Isle isle : world.isles()) {
            assertTrue(world.at(isle.x() + 60, isle.z()).height() > 0);
            for (int degree = 0; degree < 360; degree++) {
                double angle = Math.toRadians(degree);
                int x = (int) (isle.x() + Math.cos(angle) * (isle.reach() + 2));
                int z = (int) (isle.z() + Math.sin(angle) * (isle.reach() + 2));
                assertTrue(world.at(x, z).height() < Archipelago.WATER_TOP, isle.name() + " déborde");
            }
        }
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void everyPortIsFirmAndDeep(long seed) {
        Archipelago world = world(seed);
        for (Isle isle : world.isles()) {
            PortSite port = isle.port();
            assertEquals(1, Math.abs(port.seaX()) + Math.abs(port.seaZ()));
            for (int aside = -8; aside <= 8; aside++) {
                for (int back = 0; back <= PortSite.FLAG + 4; back++) {
                    Terrain land = along(world, port, -back, aside);
                    if (Math.abs(aside) <= 4 || back <= 3) {
                        assertEquals(PortSite.Y - 1, land.height(),
                            isle.name() + " : terrain du port à " + back + ", " + aside);
                    }
                    assertFalse(land.lava() || land.submerged());
                }
                for (int out = 2; out <= 160; out++) {
                    assertTrue(along(world, port, out, aside).depth() >= 8,
                        isle.name() + " : haut-fond dans le chenal à " + out);
                }
            }
            assertEquals(isle, world.watersAt(port.x(), port.z()).orElseThrow());
        }
    }

    /**
     * Une première version avait des carrés plats, trop petits pour construire. Une parcelle est
     * un carré de seize blocs, au sec, où le sol ne varie pas de plus de trois.
     */
    @ParameterizedTest
    @MethodSource("seeds")
    void thereIsRoomToBuildButNoFlatSquare(long seed) {
        Archipelago world = world(seed);
        for (Isle isle : world.isles()) {
            int plots = 0;
            for (int z = isle.z() - isle.reach(); z < isle.z() + isle.reach(); z += 16) {
                for (int x = isle.x() - isle.reach(); x < isle.x() + isle.reach(); x += 16) {
                    plots += spread(world, x, z, 16) <= 3 ? 1 : 0;
                }
            }
            int wanted = switch (isle.name().rank()) {
                case GRANDE -> 300;
                case MOYENNE -> 130;
                case PETITE -> 60;
            };
            assertTrue(plots >= wanted, isle.name() + " : " + plots + " parcelles");
            // Le terrain du port ondule comme le reste : c'était un carré de soixante blocs.
            PortSite port = isle.port();
            assertTrue(spread(world, port.flagX() - 30, port.flagZ() - 30, 60) > 0,
                isle.name() + " : port posé sur un carré plat");
        }
    }

    /** L'écart de hauteur dans un carré, ou l'infini s'il touche l'eau. */
    private static int spread(Archipelago world, int west, int north, int side) {
        int low = Integer.MAX_VALUE;
        int high = 0;
        for (int z = north; z < north + side; z += 3) {
            for (int x = west; x < west + side; x += 3) {
                int height = world.at(x, z).height();
                if (height < Archipelago.SEA_LEVEL) {
                    return Integer.MAX_VALUE;
                }
                low = Math.min(low, height);
                high = Math.max(high, height);
            }
        }
        return high - low;
    }

    @Test
    void noTwoIslesLookAlike() {
        assertEquals(IsleName.values().length,
            Arrays.stream(IsleName.values()).map(IsleName::kind).distinct().count());
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void someIslesAreFlatAndSomeAreMountains(long seed) {
        Archipelago world = world(seed);
        assertTrue(summit(world, IsleKind.PLAINE) <= 16, "la plaine reste plate");
        assertTrue(summit(world, IsleKind.ATOLL) <= 16, "l'atoll reste bas");
        assertTrue(summit(world, IsleKind.MARAIS) <= 16, "le marais reste bas");
        assertTrue(summit(world, IsleKind.MONTAGNE) >= 90, "la montagne domine l'archipel");
        assertTrue(summit(world, IsleKind.CALDEIRA) >= 40, "la caldeira a ses crêtes");
        Isle caldera = isle(world, IsleKind.CALDEIRA);
        Terrain lake = world.at(caldera.x(), caldera.z());
        assertTrue(lake.height() < Archipelago.WATER_TOP - 8 && !lake.lava(), "un lac au milieu");
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void everyIsleHasItsOwnVegetation(long seed) {
        Archipelago world = world(seed);
        Map<IsleName, Set<Clime>> seen = new EnumMap<>(IsleName.class);
        Set<Clime> all = EnumSet.noneOf(Clime.class);
        for (Isle isle : world.isles()) {
            Set<Clime> climes = seen.computeIfAbsent(isle.name(), name -> EnumSet.noneOf(Clime.class));
            for (int x = isle.x() - isle.reach(); x <= isle.x() + isle.reach(); x += 8) {
                for (int z = isle.z() - isle.reach(); z <= isle.z() + isle.reach(); z += 8) {
                    Terrain here = world.at(x, z);
                    if (here.isle() == isle && here.height() >= Archipelago.WATER_TOP) {
                        climes.add(world.clime(here, x, z));
                    }
                }
            }
            climes.remove(Clime.RIVAGE);
            climes.remove(Clime.RIVAGE_ROCHEUX);
            all.addAll(climes);
        }
        assertEquals(12, Set.copyOf(seen.values()).size(), "deux îles ont la même végétation : " + seen);
        assertTrue(all.size() >= 16, "végétations : " + all);
        assertTrue(seen.get(isle(world, IsleKind.MONTAGNE).name()).contains(Clime.NEIGE), "sommet enneigé");
    }

    private static Isle isle(Archipelago world, IsleKind kind) {
        return world.isles().stream().filter(isle -> isle.name().kind() == kind).findFirst().orElseThrow();
    }

    /** Le point le plus haut d'une île, au-dessus de la mer. */
    private static int summit(Archipelago world, IsleKind kind) {
        Isle isle = isle(world, kind);
        int top = 0;
        for (int x = isle.x() - isle.reach(); x <= isle.x() + isle.reach(); x += 4) {
            for (int z = isle.z() - isle.reach(); z <= isle.z() + isle.reach(); z += 4) {
                top = Math.max(top, world.at(x, z).height() - Archipelago.SEA_LEVEL);
            }
        }
        return top;
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void theFlagStandsApartFromTheBoard(long seed) {
        for (Isle isle : world(seed).isles()) {
            PortSite port = isle.port();
            double walk = Math.hypot(port.flagX() - port.x(), port.flagZ() - port.z());
            assertTrue(walk >= 25 && walk <= 60);
        }
    }

    /** Une coque de neuf blocs va de Port-Braise à tous les autres ports sans talonner. */
    @ParameterizedTest
    @MethodSource("seeds")
    void aShipReachesEveryPort(long seed) {
        Archipelago world = world(seed);
        int cell = 10;
        int half = Archipelago.WORLD_RADIUS / cell;
        int side = 2 * half + 1;
        boolean[] seen = new boolean[side * side];
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        queue.add(berth(world.isle(IsleName.BRAISE), cell));
        while (!queue.isEmpty()) {
            int[] at = queue.poll();
            int slot = (at[1] + half) * side + at[0] + half;
            if (Math.abs(at[0]) > half || Math.abs(at[1]) > half || seen[slot]
                    || world.at(at[0] * cell, at[1] * cell).depth() < 5) {
                continue;
            }
            seen[slot] = true;
            queue.add(new int[] {at[0] + 1, at[1]});
            queue.add(new int[] {at[0] - 1, at[1]});
            queue.add(new int[] {at[0], at[1] + 1});
            queue.add(new int[] {at[0], at[1] - 1});
        }
        for (Isle isle : world.isles()) {
            int[] goal = berth(isle, cell);
            assertTrue(seen[(goal[1] + half) * side + goal[0] + half], isle.name() + " est enclavée");
        }
    }

    /** Les contrats d'épave cherchent un petit fond près des deux premiers ports. */
    @ParameterizedTest
    @MethodSource("seeds")
    void wrecksFindShallowWater(long seed) {
        Archipelago world = world(seed);
        for (IsleName name : List.of(IsleName.BRAISE, IsleName.GALET)) {
            PortSite port = world.isle(name).port();
            for (int contract = 1; contract <= 40; contract++) {
                assertTrue(WreckSite.candidates(port.x(), port.z(), contract).stream().anyMatch(spot ->
                    diveable(world, spot.x(), spot.z()) && diveable(world, spot.x() + 2, spot.z() + 1)
                        && diveable(world, spot.x() - 1, spot.z() + 2)
                        && diveable(world, spot.x() + 1, spot.z() - 2)), name + ", contrat " + contract);
            }
        }
    }

    // ------------------------------------------------------------------ le large

    @ParameterizedTest
    @MethodSource("seeds")
    void wildIslesNeverShareTheirWaters(long seed) {
        Archipelago world = world(seed);
        for (int[] where : new int[][] {{0, 0}, {400_000, -90_000}}) {
            List<Isle> wild = world.wildIsles(where[0], where[1], 9000);
            assertTrue(wild.size() > 100, "un large semé d'îles : " + wild.size());
            for (Isle isle : wild) {
                assertTrue(isle.wild() && isle.port() != null);
                assertTrue(Math.hypot(isle.x(), isle.z()) - isle.waters() > Archipelago.WORLD_RADIUS,
                    "les mers à conquérir restent à part");
                assertEquals(isle, world.watersAt(isle.port().x(), isle.port().z()).orElseThrow());
                for (Isle other : wild) {
                    assertTrue(other == isle
                            || Archipelago.distance(isle, other) >= isle.waters() + other.waters(),
                        isle + " et " + other);
                }
            }
        }
    }

    @Test
    void theOrderOfDiscoveryChangesNothing() {
        Archipelago there = new Archipelago(5);
        Archipelago back = new Archipelago(5);
        List<Terrain> going = new ArrayList<>();
        List<Terrain> coming = new ArrayList<>();
        for (int i = 0; i < 90; i++) {
            going.add(there.at(8000 + 40 * i, -5000));
            coming.add(back.at(8000 + 40 * (89 - i), -5000));
        }
        Collections.reverse(coming);
        assertEquals(going, coming);
        assertEquals(12, there.isles().size(), "les îles sauvages ne comptent pas pour la couronne");
    }

    /** Une carte Minecraft va jusqu'à trente millions de blocs : le relief y reste aussi fin. */
    @Test
    void theEndOfTheWorldIsStillSmooth() {
        Archipelago world = new Archipelago(5);
        Isle isle = world.wildIsles(20_000_000, -20_000_000, 3000).stream()
            .filter(one -> one.kind() == IsleKind.PLAINE || one.kind() == IsleKind.COLLINES
                || one.kind() == IsleKind.JUNGLE)
            .findFirst().orElseThrow();
        int steep = 0;
        int land = 0;
        for (int x = isle.x() - isle.radius(); x < isle.x() + isle.radius(); x += 3) {
            Terrain here = world.at(x, isle.z());
            if (here.height() > Archipelago.SEA_LEVEL) {
                land++;
                steep += Math.abs(world.at(x + 1, isle.z()).height() - here.height()) > 3 ? 1 : 0;
            }
        }
        assertTrue(land > 40 && steep * 10 < land, steep + " marches sur " + land);
    }

    @Test
    void everyClimateIsSomewhere() {
        Set<Clime> seen = EnumSet.noneOf(Clime.class);
        Archipelago world = world(2);
        Set<List<Object>> known = new HashSet<>();
        List<Isle> every = new ArrayList<>(world.isles());
        every.addAll(world.wildIsles(0, 0, 14_000));
        for (Isle isle : every) {
            // Une île de chaque sorte suffit, et le test reste court.
            if (!known.add(List.of(isle.flora(), isle.kind()))) {
                continue;
            }
            for (int x = isle.x() - isle.reach(); x <= isle.x() + isle.reach(); x += 16) {
                for (int z = isle.z() - isle.reach(); z <= isle.z() + isle.reach(); z += 16) {
                    Terrain here = world.at(x, z);
                    seen.add(world.clime(here, x, z));
                    for (int y = -40; y < 60; y += 20) {
                        Clime under = world.under(here, x, y, z);
                        if (under != null) {
                            seen.add(under);
                        }
                    }
                }
            }
        }
        assertEquals(EnumSet.noneOf(Clime.class), EnumSet.complementOf(EnumSet.copyOf(seen)));
        assertEquals(EnumSet.allOf(Flora.class),
            every.stream().map(Isle::flora).collect(Collectors.toCollection(() -> EnumSet.noneOf(Flora.class))));
    }

    @Test
    void theSameSeedDrawsTheSameWorld() {
        Archipelago first = new Archipelago(2017);
        Archipelago second = new Archipelago(2017);
        assertEquals(first.isles(), second.isles());
        for (int i = 0; i < 4000; i++) {
            int x = i * 7919 % 6000 - 3000;
            int z = i * 104729 % 6000 - 3000;
            assertEquals(first.at(x, z), second.at(x, z));
        }
        assertNotEquals(first.isles(), new Archipelago(2018).isles());
    }

    /** Une saison retrouve ses îles : changer ce relevé, c'est déplacer les mondes déjà créés. */
    @Test
    void knownSeedStaysPut() {
        Isle braise = world(1).isle(IsleName.BRAISE);
        assertEquals(RELEVE, braise.x() + "," + braise.z() + "," + braise.radius() + ","
            + braise.port().x() + "," + braise.port().z());
    }

    private static final String RELEVE = "-619,180,364,-209,180";

    @ParameterizedTest
    @MethodSource("seeds")
    void lavaStaysInItsCrater(long seed) {
        Archipelago world = world(seed);
        for (IsleName name : List.of(IsleName.BRAISE)) {
            Isle isle = world.isle(name);
            int around = isle.radius() / 2;
            int pools = 0;
            for (int x = isle.x() - around; x <= isle.x() + around; x++) {
                for (int z = isle.z() - around; z <= isle.z() + around; z++) {
                    Terrain here = world.at(x, z);
                    if (!here.lava()) {
                        continue;
                    }
                    pools++;
                    for (int[] side : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                        Terrain next = world.at(x + side[0], z + side[1]);
                        assertTrue(next.lava() || next.height() >= here.surface(), name + " déborde");
                    }
                }
            }
            assertTrue(pools > 100, name + " est éteint");
        }
    }

    @Test
    void cavesNeverDrainTheSea() {
        Archipelago world = world(5);
        int hollow = 0;
        for (Isle isle : world.isles()) {
            for (int x = isle.x() - isle.reach(); x < isle.x() + isle.reach(); x += 3) {
                for (int z = isle.z() - isle.reach(); z < isle.z() + isle.reach(); z += 3) {
                    Terrain here = world.at(x, z);
                    for (int y = 40; y <= here.height(); y += 2) {
                        if (!world.hollow(here, x, y, z)) {
                            continue;
                        }
                        hollow++;
                        for (int[] side : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                            Terrain next = world.at(x + side[0], z + side[1]);
                            assertTrue(next.depth() == 0 || y <= next.height(),
                                "la mer entre en " + x + ", " + y + ", " + z);
                        }
                    }
                }
            }
        }
        assertTrue(hollow > 500, "presque aucune grotte : " + hollow);
    }

    @Test
    void theChartShowsLandAndListsEveryIsle() {
        Archipelago world = world(3);
        int[] pixels = Chart.paint(world, 330);
        assertEquals(330 * 330, pixels.length);
        Isle plain = world.isle(IsleName.GOELAND);
        int centre = pixels[(plain.z() + Archipelago.WORLD_RADIUS) / 20 * 330
            + (plain.x() + Archipelago.WORLD_RADIUS) / 20];
        assertTrue((centre >> 8 & 255) > (centre & 255), "l'Île du Goéland n'est pas dessinée en vert");
        // Au milieu du bord nord : les coins, eux, peuvent montrer une île sauvage.
        int edge = pixels[165];
        assertTrue((edge & 255) > (edge >> 16 & 255), "le bord des mers à conquérir n'est pas la mer");

        String json = Chart.json(world);
        for (IsleName name : IsleName.values()) {
            assertTrue(json.contains("\"id\": \"" + name.id() + "\""));
            assertTrue(name.id().matches("[a-z0-9-]+"));
        }
    }

    private static boolean diveable(Archipelago world, int x, int z) {
        return WreckSite.divable(world.at(x, z).depth());
    }

    private static Terrain along(Archipelago world, PortSite port, int out, int aside) {
        return world.at(port.x() + port.seaX() * out + port.seaZ() * aside,
            port.z() + port.seaZ() * out + port.seaX() * aside);
    }

    private static int[] berth(Isle isle, int cell) {
        PortSite port = isle.port();
        return new int[] {Math.round((port.x() + port.seaX() * 14f) / cell),
            Math.round((port.z() + port.seaZ() * 14f) / cell)};
    }
}
