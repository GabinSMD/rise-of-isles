package fr.gabinsimond.waterline.core.world;

import java.util.SplittableRandom;

/**
 * Un massif sculpté par ses torrents. La terre se soulève, l'eau de toute la pente se rassemble, et plus un torrent
 * est gros, plus il creuse : il en sort des crêtes qui se ramifient, des ravins qui se rejoignent et des vallées
 * larges en bas. Un bruit, si riche soit-il, ne dessine pas cela : ses creux ne mènent nulle part.
 *
 * <p>Méthode de Braun et Willett (2013), « implicite » : chaque passe va de l'aval vers l'amont, et reste stable
 * même à grands pas.
 */
final class Erosion {

    private static final int PASSES = 45;
    /** La part de l'eau dans le creusement : 0,5 est la valeur mesurée sur de vrais torrents. */
    private static final double FLOW = 0.45;
    private static final double DIG = 0.11;
    private static final double[] AWAY = {Math.sqrt(2), 1, Math.sqrt(2), 1, 1, Math.sqrt(2), 1, Math.sqrt(2)};

    private final double[] height;
    private final double[] lift;
    private final int size;
    private final int[] around;
    /** Le voisin où l'eau de chaque case descend, et sa distance ; la case elle-même au fond d'un creux. */
    private final int[] down;
    private final double[] step;
    private final double[] water;
    private final int[] order;
    private final int[] first;
    private final int[] next;

    private Erosion(double[] lift, int size) {
        this.lift = lift;
        this.size = size;
        height = new double[lift.length];
        down = new int[lift.length];
        step = new double[lift.length];
        water = new double[lift.length];
        order = new int[lift.length];
        first = new int[lift.length];
        next = new int[lift.length];
        around = new int[] {-size - 1, -size, -size + 1, -1, 1, size - 1, size, size + 1};
    }

    /**
     * @param lift ce qui se soulève, de 0 (la plaine et les rivières, qui ne bougent pas) à 1 ; carte carrée, nulle au bord
     * @return la hauteur du massif, de 0 à 1
     */
    static double[] carve(double[] lift, int size, long seed) {
        Erosion erosion = new Erosion(lift, size);
        // Un sol un peu rugueux : sans lui, tous les torrents courraient dans les huit mêmes directions.
        SplittableRandom random = new SplittableRandom(seed);
        double[] rough = new double[lift.length];
        for (int i = 0; i < lift.length; i++) {
            erosion.height[i] = lift[i] * (1 + random.nextDouble());
            rough[i] = random.nextDouble();
        }
        for (int pass = 0; pass < PASSES; pass++) {
            erosion.route(rough);
            erosion.gather();
            erosion.dig();
        }
        double top = 1e-9;
        for (double each : erosion.height) {
            top = Math.max(top, each);
        }
        for (int i = 0; i < lift.length; i++) {
            erosion.height[i] /= top;
        }
        return erosion.height;
    }

    private boolean still(int at) {
        return lift[at] <= 0;
    }

    private void route(double[] rough) {
        for (int i = 0; i < height.length; i++) {
            down[i] = i;
            if (still(i)) {
                continue;
            }
            double steepest = 0;
            for (int side = 0; side < 8; side++) {
                int to = i + around[side];
                double slope = (height[i] - height[to]) / AWAY[side] * (0.75 + 0.5 * rough[(to * 31 + side) % rough.length]);
                if (slope > steepest) {
                    steepest = slope;
                    down[i] = to;
                    step[i] = AWAY[side];
                }
            }
        }
    }

    /** De l'aval vers l'amont, puis l'eau redescend dans l'autre sens. */
    private void gather() {
        java.util.Arrays.fill(first, -1);
        for (int i = 0; i < down.length; i++) {
            water[i] = 1;
            if (down[i] != i) {
                next[i] = first[down[i]];
                first[down[i]] = i;
            }
        }
        int count = 0;
        for (int i = 0; i < down.length; i++) {
            if (down[i] == i) {
                order[count++] = i;
            }
        }
        for (int i = 0; i < count; i++) {
            for (int up = first[order[i]]; up >= 0; up = next[up]) {
                order[count++] = up;
            }
        }
        for (int i = count - 1; i >= 0; i--) {
            int at = order[i];
            if (down[at] != at) {
                water[down[at]] += water[at];
            }
        }
    }

    private void dig() {
        for (int at : order) {
            if (still(at)) {
                height[at] = 0;
                continue;
            }
            double raised = height[at] + lift[at];
            if (down[at] == at) {
                height[at] = raised;
            } else {
                double force = DIG * Math.pow(water[at], FLOW) / step[at];
                height[at] = Math.max(height[down[at]], (raised + force * height[down[at]]) / (1 + force));
            }
        }
    }

    /** Aucune pente plus raide que {@code steepest} par case : ce qui dépasse s'éboule vers le bas. */
    static void crumble(double[] height, int size, double steepest) {
        double[] diagonal = new double[] {steepest * Math.sqrt(2), steepest};
        for (int pass = 0; pass < 30; pass++) {
            boolean moved = false;
            for (int z = 1; z < size - 1; z++) {
                for (int x = 1; x < size - 1; x++) {
                    int at = z * size + x;
                    double low = Double.MAX_VALUE;
                    for (int dz = -1; dz <= 1; dz++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            if (dx != 0 || dz != 0) {
                                low = Math.min(low, height[at + dz * size + dx] + diagonal[dx != 0 && dz != 0 ? 0 : 1]);
                            }
                        }
                    }
                    if (height[at] > low + 1e-6) {
                        height[at] = low;
                        moved = true;
                    }
                }
            }
            if (!moved) {
                return;
            }
        }
    }
}
