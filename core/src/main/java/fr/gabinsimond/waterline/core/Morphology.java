package fr.gabinsimond.waterline.core;

import java.util.ArrayDeque;

/** Opérations morphologiques 6-connexes sur un masque de voxels. */
public final class Morphology {

    private static final int[] DX = {1, -1, 0, 0, 0, 0};
    private static final int[] DY = {0, 0, 1, -1, 0, 0};
    private static final int[] DZ = {0, 0, 0, 0, 1, -1};

    private Morphology() {}

    /**
     * Dilate {@code seed} de {@code radius} pas 6-connexes.
     *
     * <p>C'est le mécanisme qui bouche les ouvertures étroites : une ouverture plus étroite
     * que {@code 2 * radius} est entièrement recouverte par la dilatation de la coque.
     */
    public static boolean[] dilate(HullGrid grid, boolean[] seed, int radius) {
        if (seed.length != grid.volume()) {
            throw new IllegalArgumentException("taille de masque incompatible avec la grille");
        }
        boolean[] result = seed.clone();
        if (radius <= 0) {
            return result;
        }

        ArrayDeque<Integer> frontier = new ArrayDeque<>();
        for (int i = 0; i < result.length; i++) {
            if (result[i]) {
                frontier.add(i);
            }
        }

        for (int step = 0; step < radius && !frontier.isEmpty(); step++) {
            ArrayDeque<Integer> next = new ArrayDeque<>();
            while (!frontier.isEmpty()) {
                int i = frontier.poll();
                int x = grid.xOf(i);
                int y = grid.yOf(i);
                int z = grid.zOf(i);
                for (int d = 0; d < 6; d++) {
                    int ni = grid.index(x + DX[d], y + DY[d], z + DZ[d]);
                    if (ni >= 0 && !result[ni]) {
                        result[ni] = true;
                        next.add(ni);
                    }
                }
            }
            frontier = next;
        }
        return result;
    }

    /** Remplissage 6-connexe depuis des graines, restreint aux cellules autorisées. */
    public static boolean[] floodFill(HullGrid grid, boolean[] seeds, boolean[] passable) {
        boolean[] visited = new boolean[grid.volume()];
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        for (int i = 0; i < seeds.length; i++) {
            if (seeds[i] && passable[i]) {
                visited[i] = true;
                queue.add(i);
            }
        }
        while (!queue.isEmpty()) {
            int i = queue.poll();
            int x = grid.xOf(i);
            int y = grid.yOf(i);
            int z = grid.zOf(i);
            for (int d = 0; d < 6; d++) {
                int ni = grid.index(x + DX[d], y + DY[d], z + DZ[d]);
                if (ni >= 0 && !visited[ni] && passable[ni]) {
                    visited[ni] = true;
                    queue.add(ni);
                }
            }
        }
        return visited;
    }

    /** Les six décalages 6-connexes, exposés pour les autres algorithmes du module. */
    public static int neighbourCount() { return 6; }
    public static int dx(int d) { return DX[d]; }
    public static int dy(int d) { return DY[d]; }
    public static int dz(int d) { return DZ[d]; }
}
