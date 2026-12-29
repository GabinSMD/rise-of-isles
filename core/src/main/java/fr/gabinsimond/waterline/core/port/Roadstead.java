package fr.gabinsimond.waterline.core.port;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/**
 * La rade : la mer autour d'une île, où les navires mouillent. Plus près de terre, il n'y a que des hauts-fonds et des
 * barques.
 *
 * <p>Tout se mesure depuis le vrai rivage, baies comprises, sur un quadrillage de {@value #CELL} blocs. Immuable : le fil
 * physique le lit sans attendre.
 */
public final class Roadstead {

    /** Le côté d'une case, en blocs. */
    public static final int CELL = 4;

    /** Erre à laquelle le courant ramène un navire vers le large, en m/s. */
    private static final double EBB = 2.5;
    private static final double GRIP = 0.8;
    private static final double STRONGEST = 2.5;

    /** De quoi tourner l'étrave vers le large en une dizaine de secondes, sans balancer. */
    private static final double SWING = 0.25;
    private static final double BRAKE = 1.0;

    /** Cases que le courant regarde devant lui : son cap ne saute pas de l'une à l'autre. */
    private static final int AHEAD = 5;

    private static final double DIAGONAL = Math.sqrt(2);

    private final int originX;
    private final int originZ;
    private final int columns;
    private final int rows;
    private final double shoal;
    private final double width;
    private final double middleX;
    private final double middleZ;
    /** Distance au rivage, en blocs. */
    private final float[] offshore;
    /** Chemin par l'eau jusqu'au large, en cases ; infini là où aucune eau n'y mène. */
    private final float[] out;

    /**
     * @param minX  le coin nord-ouest du relevé
     * @param minZ  le coin nord-ouest du relevé
     * @param wide  cases d'ouest en est
     * @param deep  cases du nord au sud
     * @param land  les cases de terre : {@code z * wide + x}
     * @param shoal largeur des hauts-fonds, où aucun navire n'entre
     * @param width largeur de la rade, au-delà des hauts-fonds
     */
    public Roadstead(int minX, int minZ, int wide, int deep, BitSet land, double shoal, double width) {
        int pad = (int) Math.ceil((shoal + width) / CELL) + 2;
        this.shoal = shoal;
        this.width = width;
        originX = minX - pad * CELL;
        originZ = minZ - pad * CELL;
        columns = wide + 2 * pad;
        rows = deep + 2 * pad;
        middleX = minX + wide * CELL / 2.0;
        middleZ = minZ + deep * CELL / 2.0;
        offshore = new float[columns * rows];
        out = new float[columns * rows];
        BitSet ground = new BitSet(columns * rows);
        land.stream().forEach(cell -> ground.set((cell / wide + pad) * columns + cell % wide + pad));
        measure(ground);
        lead(ground);
    }

    /** Seules les cases du bord comptent : l'intérieur des terres est toujours plus loin. */
    private void measure(BitSet ground) {
        List<int[]> coast = new ArrayList<>();
        ground.stream().forEach(cell -> {
            if (!ground.get(cell - 1) || !ground.get(cell + 1) || !ground.get(cell - columns) || !ground.get(cell + columns)) {
                coast.add(new int[] {cell % columns, cell / columns});
            }
        });
        for (int cell = 0; cell < offshore.length; cell++) {
            if (ground.get(cell)) {
                continue;
            }
            long nearest = Long.MAX_VALUE;
            for (int[] edge : coast) {
                long dx = Math.max(0, Math.abs(edge[0] - cell % columns) * 2L - 1);
                long dz = Math.max(0, Math.abs(edge[1] - cell / columns) * 2L - 1);
                nearest = Math.min(nearest, dx * dx + dz * dz);
            }
            offshore[cell] = coast.isEmpty() ? Float.MAX_VALUE : (float) (Math.sqrt(nearest) * CELL / 2);
        }
    }

    /** Du large vers la côte, de proche en proche et sans passer par la terre : une baie se quitte par son entrée. */
    private void lead(BitSet ground) {
        PriorityQueue<float[]> next = new PriorityQueue<>(Comparator.comparingDouble(one -> one[0]));
        for (int cell = 0; cell < out.length; cell++) {
            out[cell] = Float.POSITIVE_INFINITY;
        }
        // Le bord du relevé est toujours au large.
        relax(next, 0, 0);
        while (!next.isEmpty()) {
            float[] one = next.poll();
            int cell = (int) one[1];
            if (one[0] > out[cell]) {
                continue;
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int x = cell % columns + dx;
                    int z = cell / columns + dz;
                    if ((dx != 0 || dz != 0) && x >= 0 && z >= 0 && x < columns && z < rows
                            && !ground.get(z * columns + x)) {
                        int to = z * columns + x;
                        double step = dx != 0 && dz != 0 ? DIAGONAL : 1;
                        // En eau profonde on est déjà arrivé ; près de terre, chaque pas coûte d'autant plus.
                        double toll = offshore[to] >= shoal ? 0 : step * (1 + 3 * (1 - offshore[to] / shoal));
                        relax(next, to, (float) (out[cell] + toll));
                    }
                }
            }
        }
    }

    private void relax(PriorityQueue<float[]> next, int cell, float cost) {
        if (cost < out[cell]) {
            out[cell] = cost;
            next.add(new float[] {cost, cell});
        }
    }

    /** La case de ce point, ou −1 hors du relevé. */
    private int cell(double x, double z) {
        int column = (int) Math.floor((x - originX) / CELL);
        int row = (int) Math.floor((z - originZ) / CELL);
        return column < 0 || row < 0 || column >= columns || row >= rows ? -1 : row * columns + column;
    }

    /** Distance au rivage, nulle à terre et infinie hors du relevé. */
    public double offshore(double x, double z) {
        int cell = cell(x, z);
        return cell < 0 ? Double.POSITIVE_INFINITY : offshore[cell];
    }

    /** Vrai dans la rade et sur les hauts-fonds, à terre compris. */
    public boolean holds(double x, double z) {
        return offshore(x, z) <= shoal + width;
    }

    public boolean shallow(double x, double z) {
        return offshore(x, z) < shoal;
    }

    /** La direction du large par l'eau, {est, sud}. */
    public double[] seaward(double x, double z) {
        int from = cell(x, z);
        int at = from;
        for (int step = 0; at >= 0 && step < AHEAD; step++) {
            int best = at;
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    int column = at % columns + dx;
                    int row = at / columns + dz;
                    if (column >= 0 && row >= 0 && column < columns && row < rows
                            && out[row * columns + column] < out[best]) {
                        best = row * columns + column;
                    }
                }
            }
            if (best == at) {
                break;
            }
            at = best;
        }
        double toX = from < 0 || at == from ? x - middleX : at % columns - from % columns;
        double toZ = from < 0 || at == from ? z - middleZ : at / columns - from / columns;
        double far = Math.hypot(toX, toZ);
        return far < 1e-6 ? new double[] {1, 0} : new double[] {toX / far, toZ / far};
    }

    /** L'accélération que donne le courant vers le large, en m/s², pour un navire qui s'en éloigne à cette vitesse. */
    public static double ebb(double seawardSpeed) {
        return Math.max(0, Math.min(STRONGEST, (EBB - seawardSpeed) * GRIP));
    }

    /**
     * L'accélération angulaire autour de la verticale qui amène l'étrave vers le large, en rad/s².
     *
     * @param spin la rotation du navire autour de la verticale, en rad/s, positive du nord vers l'ouest
     */
    public static double swing(double bowX, double bowZ, double seaX, double seaZ, double spin) {
        double off = Math.atan2(bowZ * seaX - bowX * seaZ, bowX * seaX + bowZ * seaZ);
        return SWING * off - BRAKE * spin;
    }
}
