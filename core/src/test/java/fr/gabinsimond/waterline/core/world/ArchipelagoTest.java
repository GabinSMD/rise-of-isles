package fr.gabinsimond.waterline.core.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.port.WreckSite;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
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

    /** Les plus proches du départ : assez pour juger un monde, sans calculer tous ses reliefs. */
    private static List<Isle> near(Archipelago world) {
        return world.isles().subList(0, 12);
    }

    /**
     * De la mer pour se poursuivre et se battre, sans vide sans fin. Le rayon moyen donne la côte ; un cotre fait 4,3 blocs
     * par seconde : 2 600 blocs lui prennent dix minutes.
     */
    @ParameterizedTest
    @MethodSource("seeds")
    void theNextIsleIsAShortSailAway(long seed) {
        Archipelago world = world(seed);
        for (int[] where : new int[][] {{0, 0}, {400_000, -90_000}}) {
            List<Isle> isles = world.isles(where[0], where[1], 24_000);
            // Des archipels, des îles seules et du large : bien moins que les cases de la grille.
            assertTrue(isles.size() > 60, "une mer semée d'îles : " + isles.size());
            int inner = 0;
            int soon = 0;
            for (Isle isle : isles) {
                assertEquals(isle, world.watersAt(isle.port().x(), isle.port().z()).orElseThrow());
                assertTrue(isle.radius() >= 110, isle + " ne porterait rien");
                double nearest = Double.MAX_VALUE;
                for (Isle other : isles) {
                    if (other != isle) {
                        double apart = Archipelago.distance(isle, other);
                        assertTrue(apart >= isle.waters() + other.waters(), isle + " et " + other);
                        nearest = Math.min(nearest, apart - isle.radius() - other.radius());
                    }
                }
                boolean edge = Math.max(Math.abs(isle.x() - where[0]), Math.abs(isle.z() - where[1])) > 14_000;
                // Une île seule est loin de tout, une demi-heure environ au plus ; elles restent rares.
                assertTrue(edge || nearest >= 300 && nearest <= 8000, isle + " : voisine à " + nearest);
                inner += edge ? 0 : 1;
                soon += !edge && nearest <= 2600 ? 1 : 0;
            }
            assertTrue(soon >= 0.75 * inner, soon + " îles sur " + inner + " à moins de dix minutes de la suivante");
        }
        Isle first = world.isle(Harbour.BRAISE);
        Isle second = world.isle(Harbour.GALET);
        double crossing = Archipelago.distance(first, second);
        assertTrue(crossing > 750 && crossing < 1700, "première traversée : " + crossing);
        assertTrue(first.radius() >= 280 && second.radius() >= 280, "de la place aux deux premiers ports");
    }

    /** Vues de haut, les îles ne dessinent ni rangées ni colonnes. */
    @ParameterizedTest
    @MethodSource("seeds")
    void theIslesDoNotLineUp(long seed) {
        List<Isle> isles = world(seed).isles(0, 0, 32_000);
        int[] columns = new int[4];
        int[] rows = new int[4];
        for (Isle isle : isles) {
            columns[Math.floorMod(isle.x(), Seas.WIDE_CELL) * 4 / Seas.WIDE_CELL]++;
            rows[Math.floorMod(isle.z(), Seas.WIDE_CELL) * 4 / Seas.WIDE_CELL]++;
        }
        for (int quarter = 0; quarter < 4; quarter++) {
            assertTrue(columns[quarter] > isles.size() / 8, "colonnes : " + Arrays.toString(columns));
            assertTrue(rows[quarter] > isles.size() / 8, "rangées : " + Arrays.toString(rows));
        }
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void noLandBeyondTheReachOfAnIsle(long seed) {
        Archipelago world = world(seed);
        for (Isle isle : near(world)) {
            assertTrue(world.at(isle.x() + 60, isle.z()).height() > 0);
            for (int degree = 0; degree < 360; degree++) {
                double angle = Math.toRadians(degree);
                int x = (int) (isle.x() + Math.cos(angle) * (isle.reach() + 2));
                int z = (int) (isle.z() + Math.sin(angle) * (isle.reach() + 2));
                Terrain here = world.at(x, z);
                // Un rocher sans nom peut se trouver là, pas une terre de l'île.
                assertTrue(here.height() < Archipelago.WATER_TOP || here.isle() == null, isle.title() + " déborde");
            }
        }
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void everyPortIsFirmAndDeep(long seed) {
        Archipelago world = world(seed);
        for (Isle isle : near(world)) {
            PortSite port = isle.port();
            assertEquals(1, Math.abs(port.seaX()) + Math.abs(port.seaZ()));
            for (int aside = -8; aside <= 8; aside++) {
                for (int back = 0; back <= PortSite.FLAG + 4; back++) {
                    Terrain land = along(world, port, -back, aside);
                    if (Math.abs(aside) <= 4 || back <= 3) {
                        assertEquals(PortSite.Y - 1, land.height(),
                            isle.title() + " : terrain du port à " + back + ", " + aside);
                    }
                    assertFalse(land.lava() || land.submerged());
                }
                for (int out = 2; out <= 160; out++) {
                    assertTrue(along(world, port, out, aside).depth() >= 8,
                        isle.title() + " : haut-fond dans le chenal à " + out);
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
        for (Isle isle : near(world)) {
            int plots = 0;
            for (int z = isle.z() - isle.reach(); z < isle.z() + isle.reach(); z += 16) {
                for (int x = isle.x() - isle.reach(); x < isle.x() + isle.reach(); x += 16) {
                    plots += spread(world, x, z, 16) <= 3 ? 1 : 0;
                }
            }
            int wanted = isle.radius() >= 350 ? 280 : isle.radius() >= 240 ? 110 : isle.radius() >= 165 ? 60 : 30;
            assertTrue(plots >= wanted, isle.title() + " (" + isle.kind() + " " + isle.radius() + ") : " + plots + " parcelles");
            // Le terrain du port ondule comme le reste : c'était un carré de soixante blocs.
            PortSite port = isle.port();
            assertTrue(spread(world, port.flagX() - 30, port.flagZ() - 30, 60) > 0,
                isle.title() + " : port posé sur un carré plat");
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

    @ParameterizedTest
    @MethodSource("seeds")
    void neighboursNeverLookAlike(long seed) {
        Archipelago world = world(seed);
        // Les deux premières ont un choix plus court : elles seules peuvent ressembler à une voisine.
        List<Isle> homes = List.of(world.isle(Harbour.BRAISE), world.isle(Harbour.GALET));
        List<Isle> isles = world.isles(0, 0, 9000);
        for (Isle isle : isles) {
            for (Isle other : isles) {
                assertTrue(isle == other || homes.contains(isle) || homes.contains(other)
                    || Archipelago.distance(isle, other) > 1300
                    || isle.kind() != other.kind() || isle.flora() != other.flora(), isle + " et " + other);
            }
        }
    }

    /** Un nom désigne une île et une seule, un identifiant aussi. */
    @ParameterizedTest
    @MethodSource("seeds")
    void everyIsleHasItsOwnName(long seed) {
        Set<String> names = new HashSet<>();
        IsleNames all = new IsleNames(seed);
        for (int cx = -70; cx <= 70; cx++) {
            for (int cz = -70; cz <= 70; cz++) {
                String name = all.of(cx, cz, IsleKind.COLLINES);
                assertTrue(names.add(name), name + " sert deux fois");
            }
        }
        Set<String> ids = new HashSet<>();
        for (Isle isle : world(seed).isles(0, 0, 9000)) {
            assertTrue(ids.add(isle.id()), isle.id() + " sert deux fois");
            assertTrue(isle.id().matches("ile-m?[0-9]+-m?[0-9]+"), isle.id());
        }
    }

    @Test
    void someIslesAreFlatAndSomeAreMountains() {
        for (long seed = 0; seed < 4; seed++) {
            Archipelago world = world(seed);
            assertTrue(summit(world, IsleKind.PLAINE) <= 16, "la plaine reste plate");
            assertTrue(summit(world, IsleKind.ATOLL) <= 16, "l'atoll reste bas");
            assertTrue(summit(world, IsleKind.MARAIS) <= 16, "le marais reste bas");
            assertTrue(summit(world, IsleKind.MONTAGNE) >= 50, "la montagne domine");
            assertTrue(summit(world, IsleKind.CALDEIRA) >= 25, "la caldeira a ses crêtes");
            Isle caldera = isle(world, IsleKind.CALDEIRA);
            Terrain lake = world.at(caldera.x(), caldera.z());
            assertTrue(lake.height() < Archipelago.WATER_TOP - 8 && !lake.lava(), "un lac au milieu");
        }
    }

    /** La première d'une taille moyenne. */
    private static Isle isle(Archipelago world, IsleKind kind) {
        return world.isles(0, 0, 36_000).stream().filter(isle -> isle.kind() == kind && isle.radius() >= 200)
            .findFirst().orElseThrow();
    }

    /** Le point le plus haut d'une île, au-dessus de la mer. */
    private static int summit(Archipelago world, IsleKind kind) {
        Isle isle = isle(world, kind);
        int top = 0;
        for (int x = isle.x() - isle.reach(); x <= isle.x() + isle.reach(); x += 4) {
            for (int z = isle.z() - isle.reach(); z <= isle.z() + isle.reach(); z += 4) {
                // Dans les coins du carré, on mesurerait l'île d'à côté.
                if (Archipelago.length(x - isle.x(), z - isle.z()) <= isle.reach()) {
                    top = Math.max(top, world.at(x, z).height() - Archipelago.SEA_LEVEL);
                }
            }
        }
        return top;
    }

    // ------------------------------------------------------------------ les climats

    private static final Set<Clime> FREEZING = EnumSet.of(Clime.BANQUISE, Clime.LARGE_GELE, Clime.PICS_DE_GLACE,
        Clime.PLAINE_ENNEIGEE, Clime.TAIGA_ENNEIGEE, Clime.RIVAGE_ENNEIGE, Clime.PICS_GELES);
    private static final Set<Clime> HOT = EnumSet.of(Clime.DESERT, Clime.MESA, Clime.MESA_ERODEE,
        Clime.MESA_BOISEE, Clime.SAVANE, Clime.PLATEAU_DE_SAVANE, Clime.SAVANE_VENTEUSE, Clime.JUNGLE,
        Clime.JUNGLE_CLAIRE, Clime.BAMBOUS, Clime.MANGROVE, Clime.LAGON);

    /** Du froid au chaud, on passe par tous les climats : jamais une banquise à côté d'une jungle. */
    @Test
    void iceAndJungleAreFarApart() {
        Archipelago world = world(2);
        for (int x = -6000; x <= 6000; x += 1500) {
            int lastIce = Integer.MIN_VALUE / 2;
            int lastHeat = Integer.MAX_VALUE / 2;
            for (int z = -14_000; z <= 14_000; z += 24) {
                Clime clime = world.clime(world.at(x, z), x, z);
                lastIce = FREEZING.contains(clime) ? z : lastIce;
                lastHeat = HOT.contains(clime) ? z : lastHeat;
                assertTrue(Math.abs((long) lastIce - lastHeat) > 1500, "glace et chaleur voisines en " + x + ", " + z);
            }
        }
    }

    /** Les îles sont rares au large : aucun paysage ne doit demander une journée de mer. */
    @ParameterizedTest
    @MethodSource("seeds")
    void everyRareLandIsWithinAnHourOfTheStart(long seed) {
        Archipelago world = world(seed);
        Set<Flora> close = world.isles(0, 0, 16_500).stream().filter(isle -> Archipelago.length(isle.x(), isle.z()) < 16_500)
            .map(Isle::flora).collect(Collectors.toSet());
        for (Flora flora : List.of(Flora.JUNGLES, Flora.DESERTS, Flora.MANGROVES, Flora.MESAS, Flora.SAVANES, Flora.MARECAGES,
                Flora.CERISAIES, Flora.ALPAGES, Flora.MYCELIUM, Flora.OMBRES, Flora.LANDES, Flora.PINEDES, Flora.GLACES)) {
            assertTrue(close.contains(flora), flora + " trop loin du départ");
        }
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void neighbouringIslesHaveNeighbouringClimates(long seed) {
        for (int[] where : new int[][] {{0, 0}, {-250_000, 730_000}}) {
            List<Isle> isles = world(seed).isles(where[0], where[1], 24_000);
            assertEquals(EnumSet.allOf(Zone.class), isles.stream().map(isle -> isle.flora().zone())
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(Zone.class))));
            for (Isle isle : isles) {
                for (Isle other : isles) {
                    assertTrue(Archipelago.distance(isle, other) > 1700
                        || Math.abs(isle.flora().zone().ordinal() - other.flora().zone().ordinal()) <= 1,
                        isle + " et " + other);
                }
            }
        }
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
        int half = world.chartRadius() / cell;
        int side = 2 * half + 1;
        boolean[] seen = new boolean[side * side];
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        queue.add(berth(world.isle(Harbour.BRAISE), cell));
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
        for (Isle isle : near(world)) {
            int[] goal = berth(isle, cell);
            assertTrue(seen[(goal[1] + half) * side + goal[0] + half], isle.title() + " est enclavée");
        }
    }

    /** Les contrats d'épave cherchent un petit fond près des deux premiers ports. */
    @ParameterizedTest
    @MethodSource("seeds")
    void wrecksFindShallowWater(long seed) {
        Archipelago world = world(seed);
        for (Harbour name : List.of(Harbour.BRAISE, Harbour.GALET)) {
            PortSite port = world.isle(name).port();
            for (int contract = 1; contract <= 40; contract++) {
                assertTrue(WreckSite.candidates(port.x(), port.z(), contract).stream().anyMatch(spot ->
                    diveable(world, spot.x(), spot.z()) && diveable(world, spot.x() + 2, spot.z() + 1)
                        && diveable(world, spot.x() - 1, spot.z() + 2)
                        && diveable(world, spot.x() + 1, spot.z() - 2)), name + ", contrat " + contract);
            }
        }
    }

    // ------------------------------------------------------------------ sans fin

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
        assertEquals(there.isles(), back.isles());
    }

    /** Une carte Minecraft va jusqu'à trente millions de blocs : le relief y reste aussi fin. */
    @Test
    void theEndOfTheWorldIsStillSmooth() {
        Archipelago world = new Archipelago(5);
        Isle isle = world.isles(20_000_000, -20_000_000, 8000).stream()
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
        List<Isle> every = world.isles(0, 0, 50_000);
        for (Isle isle : every) {
            // Deux îles de chaque sorte suffisent, et le test reste court.
            if (!known.add(List.of(isle.flora(), isle.kind())) && !known.add(List.of(isle.flora(), isle.kind(), 2))) {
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

    /** Les mondes créés avant les mers larges gardent leurs îles, à la même place et sous le même nom. */
    @Test
    void wideningTheSeaMovesNoOlderWorld() {
        assertEquals(6448906257244479569L, survey(new Archipelago(217, Archipelago.BEFORE)));
        assertEquals(-4500166693216720207L, survey(new Archipelago(217, Archipelago.WILD)));
        assertEquals(-4500166693216720207L, survey(new Archipelago(217, Archipelago.GUESTS)));
        assertNotEquals(-4500166693216720207L, survey(new Archipelago(217, Archipelago.WIDE)));
    }

    private static long survey(Archipelago world) {
        long sum = 0;
        for (Isle isle : world.isles(0, 0, 9000)) {
            sum = sum * 31 + isle.toString().hashCode();
        }
        return sum;
    }

    /** Une saison retrouve ses îles : changer ce relevé, c'est déplacer les mondes déjà créés. */
    @Test
    void knownSeedStaysPut() {
        Isle braise = world(1).isle(Harbour.BRAISE);
        assertEquals(RELEVE, braise.x() + "," + braise.z() + "," + braise.radius() + ","
            + braise.port().x() + "," + braise.port().z());
    }

    private static final String RELEVE = "-36,-46,340,-374,-46";

    /** Un monde créé avant la nature des îles garde chaque bloc : sinon ses tronçons neufs ne colleraient plus. */
    @Test
    void aWorldFromBeforeKeepsEveryBlock() {
        Archipelago world = new Archipelago(2017, Archipelago.BEFORE);
        long print = 0;
        for (Isle isle : world.isles().subList(0, 14)) {
            for (int x = isle.x() - isle.reach(); x < isle.x() + isle.reach(); x += 11) {
                for (int z = isle.z() - isle.reach(); z < isle.z() + isle.reach(); z += 11) {
                    Terrain here = world.at(x, z);
                    print = Noise.mix(print + here.height()) + world.ground(here, x, z, x & 3).ordinal() * 31L
                        + world.clime(here, x, z).ordinal() + (world.hollow(here, x, 58, z) ? 7 : 0);
                }
            }
        }
        assertEquals(2765623613856843137L, print);
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void lavaStaysInItsCrater(long seed) {
        Archipelago world = world(seed);
        List<Isle> volcanoes = world.isles(0, 0, 36_000).stream()
            .filter(isle -> isle.kind() == IsleKind.VOLCAN).limit(3).toList();
        assertFalse(volcanoes.isEmpty());
        for (Isle isle : volcanoes) {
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
                        assertTrue(next.lava() || next.height() >= here.surface(), isle + " déborde");
                    }
                }
            }
            assertTrue(pools > 40, isle + " est éteint");
        }
    }

    @Test
    void cavesNeverDrainTheSea() {
        Archipelago world = world(5);
        int hollow = 0;
        for (Isle isle : near(world)) {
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
        Isle first = world.isle(Harbour.BRAISE);
        int centre = pixels[(first.z() + world.chartRadius()) * 330 / (2 * world.chartRadius()) * 330
            + (first.x() + world.chartRadius()) * 330 / (2 * world.chartRadius())];
        assertTrue((centre >> 8 & 255) > (centre & 255), "l'île de Port-Braise n'est pas dessinée");
        int[] sea = Chart.paint(world, 1, 600, 600, 1);
        assertTrue((sea[0] & 255) > (sea[0] >> 16 & 255), "entre quatre îles, la mer est bleue");

        String json = Chart.json(world);
        for (Isle isle : world.isles()) {
            assertTrue(json.contains("\"id\": \"" + isle.id() + "\""));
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

    @Test
    void theGroundEndsWhereBuildingBegins() {
        Archipelago world = new Archipelago(2017);
        PortSite port = world.isles().get(0).port();
        assertTrue(world.inGround(port.flagX(), PortSite.Y - 1, port.flagZ()));
        assertFalse(world.inGround(port.flagX(), PortSite.Y, port.flagZ()));
    }

    @Test
    void leModInviteNePrendQueCertainesIles() {
        for (long seed : new long[] {2017, 3, 77}) {
            Archipelago world = new Archipelago(seed, Archipelago.GUESTS);
            List<Isle> isles = world.isles(0, 0, 14_000);
            assertEquals(new Archipelago(seed, Archipelago.WILD).isles(0, 0, 14_000), isles, "les îles ne bougent pas");
            long guests = isles.stream().filter(world::guest).count();
            assertTrue(guests > isles.size() / 5 && guests < isles.size() / 2, guests + " sur " + isles.size());
            assertFalse(world.guest(world.isle(Harbour.BRAISE)) || world.guest(world.isle(Harbour.GALET)));
            assertTrue(isles.stream().noneMatch(new Archipelago(seed, Archipelago.WILD)::guest));
        }
    }

    @Test
    void quelquesTresGrandesIlesAuMilieuDesAutres() {
        for (long seed : new long[] {2017, 3, 77}) {
            Archipelago world = new Archipelago(seed);
            List<Isle> isles = world.isles(0, 0, 36_000);
            List<Isle> before = new Archipelago(seed, Archipelago.BEFORE).isles(0, 0, 14_000);
            assertTrue(before.stream().noneMatch(isle -> isle.radius() > 600), "un monde d'avant n'en a pas");
            List<Isle> great = isles.stream().filter(isle -> isle.radius() > 600).toList();
            assertTrue(great.size() >= 4 && great.size() <= isles.size() / 4, great.size() + " très grandes îles");
            for (Isle isle : great) {
                for (Isle other : isles) {
                    assertTrue(isle == other || Archipelago.distance(isle, other)
                        >= isle.reach() + other.reach() + Archipelago.STRAIT - 2, isle + " touche " + other);
                }
                // Ses eaux et sa côte la plus lointaine sont bien à elle.
                assertEquals(isle, world.watersAt(isle.x() + isle.reach(), isle.z()).orElseThrow());
            }
        }
    }

    @Test
    void uneTresGrandeIleAUneChaineDeSommetsEtDeLaPlace() {
        Archipelago world = new Archipelago(3);
        for (Isle isle : world.isles(0, 0, 5000).stream().filter(one -> one.radius() > 600).toList()) {
            int top = 0;
            int flat = 0;
            for (int x = isle.x() - isle.reach(); x < isle.x() + isle.reach(); x += 16) {
                for (int z = isle.z() - isle.reach(); z < isle.z() + isle.reach(); z += 16) {
                    int here = world.at(x, z).height();
                    top = Math.max(top, here);
                    if (here > Archipelago.SEA_LEVEL && Math.abs(world.at(x + 12, z).height() - here) <= 2
                            && Math.abs(world.at(x, z + 12).height() - here) <= 2) {
                        flat++;
                    }
                }
            }
            assertTrue(top > 170 && top < 305, isle.title() + " culmine à " + top);
            assertTrue(flat > 1500, isle.title() + " : " + flat + " terrains");
        }
    }
}
