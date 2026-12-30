package fr.gabinsimond.waterline.core.world;

import fr.gabinsimond.waterline.core.world.terraforged.Noise;
import fr.gabinsimond.waterline.core.world.terraforged.Rain;
import fr.gabinsimond.waterline.core.world.terraforged.Reliefs;
import java.util.stream.IntStream;

/**
 * Le relief d'une île, calculé d'un bloc puis érodé : la pluie a besoin de toute la pente. Une hauteur
 * tous les deux blocs, et l'entre-deux s'en déduit.
 */
final class Upland {

    static final int STEP = 2;
    /** Les torrents se calculent sur une maille plus large. */
    private static final int COARSE = 2;

    /** La hauteur d'une plage, là où la pluie n'emporte plus rien. */
    private static final float LOW = Archipelago.SEA_LEVEL + 1;

    private final int west;
    private final int north;
    private final int size;
    private final float[] heights;
    /** Le tracé des vallées, ou {@code null} : voir {@link Heights}. */
    private final Noise valleys;
    private final boolean river;
    private final int middleX;
    private final int middleZ;

    /** Position par rapport à la côte, en rayons d'île : voir {@link Archipelago#coastline}. */
    interface Coast {
        double inland(double x, double z);
    }

    /** @param wild le relief des mondes neufs : voir {@link Heights} */
    Upland(Isle isle, long seed, Coast coast, boolean wild) {
        int half = isle.reach() / STEP + 8;
        size = 2 * half + 1;
        west = isle.x() - half * STEP;
        north = isle.z() - half * STEP;
        heights = new float[size * size];
        middleX = isle.x();
        middleZ = isle.z();
        river = wild && Heights.river(isle);
        valleys = wild ? valleys(isle, new Reliefs((int) (seed >>> 32)).valleys()) : null;
        Reliefs reliefs = new Reliefs((int) seed);
        Recipe recipe = wild ? Heights.recipe(isle, reliefs, valleys) : recipe(isle, reliefs);
        IntStream.range(0, size).parallel().forEach(row -> {
            int z = north + row * STEP;
            for (int column = 0; column < size; column++) {
                int x = west + column * STEP;
                double inland = coast.inland(x, z);
                heights[row * size + column] = inland <= 0 ? Archipelago.WATER_TOP
                    : (float) recipe.height(inland, x - isle.x(), z - isle.z());
            }
        });
        Heights.Massif massif = wild ? Heights.massif(isle, reliefs, valleys) : null;
        if (massif != null) {
            raise(massif, coast, seed);
        }
        Rain.fall(heights, size, LOW, seed);
    }

    /** Une très grande île a moins de rivières, et de plus larges : au même pas, elles y feraient un labyrinthe. */
    private static Noise valleys(Isle isle, Noise tight) {
        double wide = isle.radius() < Seas.GREAT_LEAST ? 1 : isle.radius() / 480.0;
        return wide == 1 ? tight : (x, z) -> tight.compute((float) (x / wide), (float) (z / wide));
    }

    /** Pose le massif sur la plaine : creusé sur une grille deux fois plus large, puis lissé d'une case à l'autre. */
    private void raise(Heights.Massif massif, Coast coast, long seed) {
        int wide = size / COARSE + 3;
        double[] lift = new double[wide * wide];
        IntStream.range(1, wide - 1).parallel().forEach(row -> {
            for (int column = 1; column < wide - 1; column++) {
                int x = west + (column - 1) * COARSE * STEP;
                int z = north + (row - 1) * COARSE * STEP;
                double inland = coast.inland(x, z);
                lift[row * wide + column] = inland <= 0 ? 0 : massif.lift().height(inland, x - middleX, z - middleZ);
            }
        });
        double[] rock = Erosion.carve(lift, wide, seed);
        for (int i = 0; i < rock.length; i++) {
            rock[i] *= massif.top();
        }
        Erosion.crumble(rock, wide, massif.steepest() * COARSE * STEP);
        for (int row = 0; row < size; row++) {
            for (int column = 0; column < size; column++) {
                heights[row * size + column] += (float) spline(rock, wide, 1 + (double) column / COARSE, 1 + (double) row / COARSE);
            }
        }
    }

    /** Une surface sans pli d'une case à l'autre (B-spline quadratique). */
    private static double spline(double[] map, int wide, double column, double row) {
        int c = (int) Math.round(column);
        int r = (int) Math.round(row);
        double dx = column - c;
        double dz = row - r;
        double[] wx = {0.5 * (0.5 - dx) * (0.5 - dx), 0.75 - dx * dx, 0.5 * (0.5 + dx) * (0.5 + dx)};
        double[] wz = {0.5 * (0.5 - dz) * (0.5 - dz), 0.75 - dz * dz, 0.5 * (0.5 + dz) * (0.5 + dz)};
        double sum = 0;
        for (int j = 0; j < 3; j++) {
            for (int i = 0; i < 3; i++) {
                int at = Math.min(wide - 1, Math.max(0, r + j - 1)) * wide + Math.min(wide - 1, Math.max(0, c + i - 1));
                sum += wx[i] * wz[j] * map[at];
            }
        }
        return sum;
    }

    /** La hauteur du sol, jamais sous l'eau. */
    double at(int x, int z) {
        double column = Math.min(size - 1.001, Math.max(0, (x - west) / (double) STEP));
        double row = Math.min(size - 1.001, Math.max(0, (z - north) / (double) STEP));
        int i = (int) row * size + (int) column;
        double fx = column - (int) column;
        double fz = row - (int) row;
        double near = heights[i] + fx * (heights[i + 1] - heights[i]);
        double far = heights[i + size] + fx * (heights[i + size + 1] - heights[i + size]);
        return Math.max(Archipelago.WATER_TOP, near + fz * (far - near));
    }

    /** 1 au milieu d'une rivière, 0 dès qu'on est loin de toute vallée. */
    double valley(int x, int z) {
        return !river ? 0 : valleys.compute(x - middleX, z - middleZ);
    }

    /** Les coordonnées partent du centre de l'île : au bout du monde, un {@code float} perd ses blocs. */
    interface Recipe {
        double height(double inland, int x, int z);
    }

    /**
     * Une plage, puis des terres basses où bâtir, puis le massif. Le massif garde le milieu de l'île :
     * {@code inland} vaut 0 sur le rivage et 1 au centre.
     */
    static Recipe recipe(Isle isle, Reliefs reliefs) {
        double radius = isle.radius();
        Noise plains = reliefs.plains();
        Noise edge = reliefs.plains();
        return switch (isle.kind()) {
            case VOLCAN -> {
                Noise foot = reliefs.lowlands();
                yield (inland, x, z) -> {
                    double away = Math.hypot(x, z) / radius;
                    double down = Math.max(0, (away - Archipelago.CRATER) / 0.46);
                    double cone = down >= 1 ? 0 : 0.27 * radius
                        * Math.pow(1 - down, 1.9);
                    double ground = lowland(inland, radius, 11 * plains.compute(x, z)
                        + 4 * foot.compute(x, z));
                    return Math.max(ground, Archipelago.SEA_LEVEL + cone)
                        + 9 * Math.min(1, cone / 14) * smooth(0, 0.12, down) * foot.compute(x, z);
                };
            }
            case FALAISES -> {
                Noise plateau = reliefs.plateau();
                yield (inland, x, z) -> lowland(inland, radius, 4 * plains.compute(x, z))
                    + (9 + 0.022 * radius) * smooth(0.05, 0.1, inland + 0.05 * edge.compute(x, z))
                    + 0.13 * radius * smooth(0.22, 0.6, inland + 0.2 * edge.compute(x, z)) * plateau.compute(x, z);
            }
            case MONTAGNE -> {
                Noise mountains = reliefs.mountains();
                yield (inland, x, z) -> lowland(inland, radius, 8 * plains.compute(x, z))
                    + 0.52 * radius * smooth(0.22, 0.85, inland + 0.24 * (edge.compute(x, z) - 0.4))
                    * mountains.compute(x, z);
            }
            case CALDEIRA -> {
                Noise crest = reliefs.lowlands();
                yield (inland, x, z) -> {
                    double away = Math.hypot(x, z) / radius;
                    double ring = smooth(Archipelago.LAKE, 0.42, away) * (1 - smooth(0.42, 0.78, away));
                    double ground = lowland(inland, radius, 8 * plains.compute(x, z));
                    // Le lac est au niveau de la mer : la rive intérieure descend jusqu'à lui.
                    ground = Archipelago.SEA_LEVEL + (ground - Archipelago.SEA_LEVEL)
                        * smooth(Archipelago.LAKE, 0.36, away);
                    return ground + 0.24 * radius * Math.pow(ring, 1.4) * (0.6 + 0.8 * crest.compute(x, z));
                };
            }
            case LANDES -> {
                Noise hills = reliefs.hills();
                Noise plateau = reliefs.plateau();
                yield (inland, x, z) -> lowland(inland, radius, 6 * plains.compute(x, z))
                    + 0.3 * radius * smooth(0.16, 0.6, inland + 0.25 * (edge.compute(x, z) - 0.4))
                    * (0.65 * hills.compute(x, z) + 0.35 * plateau.compute(x, z));
            }
            case PLAINE -> (inland, x, z) -> lowland(inland, radius, 6 * plains.compute(x, z)
                + 2.5 * edge.compute(x, z));
            case JUNGLE -> {
                Noise hills = reliefs.dales();
                yield (inland, x, z) -> lowland(inland, radius, 8 * plains.compute(x, z))
                    + 0.27 * radius * smooth(0.2, 0.7, inland + 0.3 * (edge.compute(x, z) - 0.4))
                    * hills.compute(x, z);
            }
            case COLLINES -> {
                Noise hills = reliefs.dales();
                yield (inland, x, z) -> lowland(inland, radius, 7 * plains.compute(x, z))
                    + 34 * smooth(0.14, 0.6, inland + 0.3 * (edge.compute(x, z) - 0.4)) * hills.compute(x, z);
            }
            case DESERT -> {
                Noise buttes = reliefs.torridonian();
                yield (inland, x, z) -> lowland(inland, radius, 5 * plains.compute(x, z))
                    + 44 * smooth(0.4, 0.62, inland + 0.3 * (edge.compute(x, z) - 0.4))
                    * Math.max(0, buttes.compute(x, z) - 0.2);
            }
            case AIGUILLES -> {
                Noise hills = reliefs.hills();
                yield (inland, x, z) -> lowland(inland, radius, 5 * plains.compute(x, z))
                    + 22 * smooth(0.2, 0.6, inland) * hills.compute(x, z);
            }
            // L'anneau, puis le lagon : la mer reprend au-delà d'une bande de terre.
            case ATOLL -> (inland, x, z) -> {
                double ring = Math.min(inland, Archipelago.LAGOON - inland);
                return ring <= 0 ? Archipelago.WATER_TOP : lowland(ring, radius, 6 * plains.compute(x, z));
            };
            case MARAIS -> (inland, x, z) -> Archipelago.WATER_TOP + 0.6
                + 3 * edge.compute(x, z) * smooth(0.05, 0.3, inland)
                + 5 * smooth(0.35, 0.8, inland) * plains.compute(x, z);
        };
    }

    /** Une plage de seize blocs, puis un sol qui monte doucement de {@code swell} blocs. */
    static double lowland(double inland, double radius, double swell) {
        double blocks = inland * radius;
        return Archipelago.WATER_TOP + 2.2 * Math.min(1, blocks / 16) + (1 + swell) * smooth(12, 70, blocks);
    }

    private static double smooth(double from, double to, double value) {
        return Archipelago.smooth(from, to, value);
    }
}
