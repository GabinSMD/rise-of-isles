package fr.gabinsimond.waterline.core.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.port.WreckSite;
import java.util.ArrayDeque;
import java.util.List;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** Toute graine doit donner un monde jouable : on ne choisit pas la sienne à la main. */
class ArchipelagoTest {

    static LongStream seeds() {
        return LongStream.concat(LongStream.range(0, 24),
            LongStream.of(-1, Long.MIN_VALUE, Long.MAX_VALUE, -7_340_112_298_341L));
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void twelveIslesFitWithRoomToSail(long seed) {
        Archipelago world = new Archipelago(seed);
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
        assertTrue(crossing > 600 && crossing < 900, "première traversée : " + crossing);
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void noLandBeyondTheReachOfAnIsle(long seed) {
        Archipelago world = new Archipelago(seed);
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
    void everyPortIsFlatShelteredAndDeep(long seed) {
        Archipelago world = new Archipelago(seed);
        for (Isle isle : world.isles()) {
            PortSite port = isle.port();
            assertEquals(1, Math.abs(port.seaX()) + Math.abs(port.seaZ()));
            for (int aside = -9; aside <= 9; aside++) {
                for (int back = 0; back <= PortSite.FLAG + 4; back++) {
                    Terrain land = along(world, port, -back, aside);
                    assertEquals(PortSite.Y - 1, land.height(),
                        isle.name() + " : terrain du port à " + back + ", " + aside);
                    assertFalse(land.lava());
                }
                for (int out = 2; out <= 160; out++) {
                    assertTrue(along(world, port, out, aside).depth() >= 8,
                        isle.name() + " : haut-fond dans le chenal à " + out);
                }
            }
            assertEquals(isle, world.watersAt(port.x(), port.z()).orElseThrow());
        }
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void theFlagStandsApartFromTheBoard(long seed) {
        for (Isle isle : new Archipelago(seed).isles()) {
            PortSite port = isle.port();
            double walk = Math.hypot(port.flagX() - port.x(), port.flagZ() - port.z());
            assertTrue(walk >= 25 && walk <= 60);
        }
    }

    /** Une coque de neuf blocs va de Port-Braise à tous les autres ports sans talonner. */
    @ParameterizedTest
    @MethodSource("seeds")
    void aShipReachesEveryPort(long seed) {
        Archipelago world = new Archipelago(seed);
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
        Archipelago world = new Archipelago(seed);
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

    @Test
    void theSameSeedDrawsTheSameWorld() {
        Archipelago first = new Archipelago(2017);
        Archipelago second = new Archipelago(2017);
        assertEquals(first.isles(), second.isles());
        for (int i = 0; i < 4000; i++) {
            int x = i * 7919 % 3000 - 1500;
            int z = i * 104729 % 3000 - 1500;
            assertEquals(first.at(x, z), second.at(x, z));
        }
        assertNotEquals(first.isles(), new Archipelago(2018).isles());
    }

    /** Une saison retrouve ses îles : changer ce relevé, c'est déplacer les mondes déjà créés. */
    @Test
    void knownSeedStaysPut() {
        Isle braise = new Archipelago(1).isle(IsleName.BRAISE);
        assertEquals(RELEVE, braise.x() + "," + braise.z() + "," + braise.radius() + ","
            + braise.port().x() + "," + braise.port().z());
    }

    private static final String RELEVE = "-312,91,152,-173,91";

    @ParameterizedTest
    @MethodSource("seeds")
    void lavaStaysInItsCrater(long seed) {
        Archipelago world = new Archipelago(seed);
        for (IsleName name : List.of(IsleName.BRAISE, IsleName.CENDRES)) {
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
        Archipelago world = new Archipelago(5);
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
        Archipelago world = new Archipelago(3);
        int[] pixels = Chart.paint(world, 165);
        assertEquals(165 * 165, pixels.length);
        Isle vigie = world.isle(IsleName.VIGIE);
        int centre = pixels[(vigie.z() + Archipelago.WORLD_RADIUS) / 20 * 165
            + (vigie.x() + Archipelago.WORLD_RADIUS) / 20];
        assertTrue((centre >> 8 & 255) > (centre & 255), "Haute-Vigie n'est pas dessinée en vert");
        assertTrue((pixels[0] & 255) > (pixels[0] >> 16 & 255), "le coin du monde n'est pas la mer");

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
