package fr.gabinsimond.waterline.core.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.world.grove.Essence;
import fr.gabinsimond.waterline.core.world.grove.Part;
import fr.gabinsimond.waterline.core.world.grove.Plant;
import fr.gabinsimond.waterline.core.world.grove.Rock;
import java.util.ArrayDeque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class GroveTest {

    /** Une feuille à plus de six cases de son bois tombe : un arbre se déplumerait devant le joueur. */
    @ParameterizedTest
    @EnumSource(Essence.class)
    void leavesHoldToTheirWood(Essence essence) {
        for (int seed = 0; seed < 60; seed++) {
            Map<Plant.Cell, Part> cells = essence.grow(new Random(seed)).cells();
            assertTrue(cells.getOrDefault(new Plant.Cell(0, 0, 0), Part.FEUILLES).trunk(), "pas de pied");
            Map<Plant.Cell, Integer> far = new HashMap<>();
            ArrayDeque<Plant.Cell> next = new ArrayDeque<>();
            cells.forEach((cell, part) -> {
                if (part.trunk()) {
                    far.put(cell, 0);
                    next.add(cell);
                }
            });
            while (!next.isEmpty()) {
                Plant.Cell at = next.remove();
                for (int[] side : new int[][] {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}) {
                    Plant.Cell beside = new Plant.Cell(at.x() + side[0], at.y() + side[1], at.z() + side[2]);
                    if (far.get(at) < 6 && cells.containsKey(beside) && cells.get(beside).leaf() && far.putIfAbsent(beside, far.get(at) + 1) == null) {
                        next.add(beside);
                    }
                }
            }
            long leaves = cells.values().stream().filter(Part::leaf).count();
            long held = far.keySet().stream().filter(cell -> cells.get(cell).leaf()).count();
            assertTrue(held >= 0.9 * leaves, essence + " perd " + (leaves - held) + " feuilles sur " + leaves);
        }
    }

    /** Le chenal d'un port peut noyer un îlot sans nom : pas d'île à qui demander sa flore, et le serveur tombait. */
    @Test
    void aDrownedIsletIsPlainSea() {
        Archipelago world = new Archipelago(821, Archipelago.WILD);
        int drowned = 0;
        for (int x = -3104; x <= -3040; x++) {
            for (int z = -1152; z <= -1088; z++) {
                Terrain here = world.at(x, z);
                if (here.isle() == null && here.shore() > 24 && here.height() < Archipelago.WATER_TOP) {
                    assertEquals(Clime.MER_TEMPEREE, world.clime(here, x, z));
                    drowned++;
                }
            }
        }
        assertTrue(drowned > 0, "l'îlot n'est plus noyé ici : l'essai ne montre plus rien");
    }

    @Test
    void nothingGrowsBeyondTheNextChunk() {
        for (int seed = 0; seed < 200; seed++) {
            Random random = new Random(seed);
            for (Essence essence : Essence.values()) {
                fits(essence.grow(random), essence.name());
            }
            for (Rock rock : Rock.values()) {
                fits(rock.grow(random), rock.name());
            }
        }
    }

    private static void fits(Plant plant, String name) {
        assertTrue(plant.cells().size() > 1, name + " est vide");
        assertTrue(plant.cells().size() < 9000, name + " : " + plant.cells().size() + " cases");
        for (Plant.Cell cell : plant.cells().keySet()) {
            assertTrue(Math.max(Math.abs(cell.x()), Math.abs(cell.z())) <= Plant.REACH, name);
            assertTrue(cell.y() >= -12 && cell.y() < 56, name + " monte à " + cell.y());
        }
    }

    /** Toute terre porte quelque chose, et chaque essence pousse quelque part. */
    @Test
    void everyLandHasItsTreesAndEveryTreeItsLand() {
        Set<Essence> seen = EnumSet.noneOf(Essence.class);
        for (Clime clime : Clime.values()) {
            for (Zone zone : Zone.values()) {
                Grove grove = Grove.of(clime, zone);
                seen.addAll(Set.of(grove.kinds()));
                assertTrue(clime.wet() || clime.buried() || grove.rocks() > 0 || grove.trees() > 0
                    || clime == Clime.PICS_GELES || clime == Clime.PICS_ACERES, clime + " est nu");
            }
        }
        assertEquals(EnumSet.allOf(Essence.class), seen);
    }

    /** Deux îles de même climat ne mêlent pas les mêmes arbres. */
    @Test
    void eachIsleHasItsFavourites() {
        Archipelago world = new Archipelago(3);
        Set<Essence> favourites = EnumSet.noneOf(Essence.class);
        for (Isle isle : world.isles()) {
            int[] count = new int[Essence.values().length];
            Random random = new Random(1);
            for (int i = 0; i < 600; i++) {
                count[Grove.of(Clime.PRAIRIE, Zone.TEMPERE).draw(isle, i / 20 * 0x9E3779B97F4A7C15L, random).ordinal()]++;
            }
            int best = 0;
            for (int i = 0; i < count.length; i++) {
                best = count[i] > count[best] ? i : best;
            }
            favourites.add(Essence.values()[best]);
        }
        assertTrue(favourites.size() >= 3, favourites.toString());
    }

    @Test
    void aMastKeepsItsClearing() {
        Archipelago world = new Archipelago(3);
        PortSite port = world.isles().get(4).port();
        assertEquals(0, Grove.wildness(world.at(port.flagX(), port.flagZ()), port.flagX(), port.flagZ()));
    }

    /** Un monde neuf a des rivières au milieu des terres et des pitons dressés dans l'eau. */
    @Test
    void aNewWorldIsWilder() {
        Archipelago before = new Archipelago(4, Archipelago.BEFORE);
        Archipelago wild = new Archipelago(4);
        assertNotEquals(before.isles(), wild.isles());
        int creeks = 0;
        int stacks = 0;
        for (Isle isle : wild.isles()) {
            for (int x = isle.x() - isle.reach(); x < isle.x() + isle.reach(); x += 7) {
                for (int z = isle.z() - isle.reach(); z < isle.z() + isle.reach(); z += 7) {
                    Terrain now = wild.at(x, z);
                    creeks += now.depth() > 2 && rises(wild, x, z, 40, true) ? 1 : 0;
                    stacks += now.isle() != null && now.height() > Archipelago.SEA_LEVEL + 4 && rises(wild, x, z, 16, false) ? 1 : 0;
                }
            }
        }
        assertTrue(creeks > 300, creeks + " points de crique");
        assertTrue(stacks > 100, stacks + " points de piton");
        assertNotEquals(before.wild(), wild.wild());
    }

    /** Vrai si, à cette distance, il n'y a que de la terre sur deux rives opposées, ou que de l'eau tout autour. */
    private static boolean rises(Archipelago world, int x, int z, int far, boolean land) {
        boolean east = world.at(x + far, z).height() > Archipelago.WATER_TOP;
        boolean west = world.at(x - far, z).height() > Archipelago.WATER_TOP;
        boolean south = world.at(x, z + far).height() > Archipelago.WATER_TOP;
        boolean north = world.at(x, z - far).height() > Archipelago.WATER_TOP;
        return land ? east && west || south && north : !east && !west && !south && !north;
    }
}
