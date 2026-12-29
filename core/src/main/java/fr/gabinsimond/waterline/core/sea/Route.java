package fr.gabinsimond.waterline.core.sea;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;

/**
 * La route d'un port à l'autre, tracée d'avance sur la carte des fonds. Le {@link Pilot} évite ce qu'il voit ; seul, il
 * s'enfermerait dans la première baie.
 */
public final class Route {

    /** Le côté d'une case, en blocs : plus fin que le plus étroit des détroits. */
    static final int CELL = 32;

    /** De la mer autour des deux bouts, pour contourner une île. */
    private static final int MARGIN = 900;
    private static final int MOST = 60_000;
    /** Longer une côte coûte plus cher que de s'en écarter. */
    private static final double COAST = 3;

    private static final byte UNKNOWN = 0;
    private static final byte DEEP = 1;
    private static final byte SHOAL = 2;

    private final Pilot.Depths sea;
    private final int draught;
    private final int west;
    private final int north;
    private final int wide;
    private final int deep;
    private final byte[] known;

    private Route(Pilot.Depths sea, int draught, double x, double z, double toX, double toZ) {
        this.sea = sea;
        this.draught = draught;
        west = (int) Math.floor((Math.min(x, toX) - MARGIN) / CELL);
        north = (int) Math.floor((Math.min(z, toZ) - MARGIN) / CELL);
        wide = (int) Math.floor((Math.max(x, toX) + MARGIN) / CELL) - west + 1;
        deep = (int) Math.floor((Math.max(z, toZ) + MARGIN) / CELL) - north + 1;
        known = new byte[wide * deep];
    }

    /**
     * Les points à rejoindre l'un après l'autre, le dernier étant le but ou, s'il est à terre, l'eau la plus proche que l'on
     * peut atteindre.
     *
     * @return vide quand le navire est lui-même enfermé
     */
    public static List<double[]> plot(Pilot.Depths sea, int draught, double x, double z, double toX, double toZ) {
        return new Route(sea, draught, x, z, toX, toZ).search(x, z, toX, toZ);
    }

    private boolean free(int cell) {
        if (known[cell] == UNKNOWN) {
            known[cell] = sea.at((west + cell % wide) * CELL + CELL / 2, (north + cell / wide) * CELL + CELL / 2) >= draught
                ? DEEP : SHOAL;
        }
        return known[cell] == DEEP;
    }

    private int cell(double x, double z) {
        return ((int) Math.floor(z / CELL) - north) * wide + (int) Math.floor(x / CELL) - west;
    }

    private double[] middle(int cell) {
        return new double[] {(west + cell % wide + 0.5) * CELL, (north + cell / wide + 0.5) * CELL};
    }

    private List<double[]> search(double x, double z, double toX, double toZ) {
        int from = cell(x, z);
        int goal = cell(toX, toZ);
        double[] cost = new double[known.length];
        int[] came = new int[known.length];
        Arrays.fill(cost, Double.POSITIVE_INFINITY);
        PriorityQueue<double[]> open = new PriorityQueue<>((a, b) -> Double.compare(a[0], b[0]));
        cost[from] = 0;
        came[from] = from;
        open.add(new double[] {away(from, goal), from, 0});
        int best = from;
        int seen = 0;
        while (!open.isEmpty() && seen++ < MOST) {
            double[] next = open.poll();
            int here = (int) next[1];
            if (next[2] > cost[here]) {
                continue;
            }
            if (away(here, goal) < away(best, goal)) {
                best = here;
            }
            if (here == goal) {
                break;
            }
            int column = here % wide;
            int row = here / wide;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0 || column + dx < 0 || column + dx >= wide || row + dz < 0 || row + dz >= deep) {
                        continue;
                    }
                    int there = here + dz * wide + dx;
                    // En biais, il faut que les deux cases qu'on frôle soient libres aussi.
                    if (!free(there) || dx != 0 && dz != 0 && !(free(here + dx) && free(here + dz * wide))) {
                        continue;
                    }
                    double paid = cost[here] + Math.hypot(dx, dz) * (coastal(there) ? COAST : 1);
                    if (paid < cost[there]) {
                        cost[there] = paid;
                        came[there] = here;
                        open.add(new double[] {paid + away(there, goal), there, paid});
                    }
                }
            }
        }
        if (best == from) {
            return from == goal ? List.of(new double[] {toX, toZ}) : List.of();
        }
        List<double[]> points = new ArrayList<>();
        for (int at = best; at != from; at = came[at]) {
            points.add(middle(at));
        }
        if (best == goal) {
            points.set(0, new double[] {toX, toZ});
        }
        Collections.reverse(points);
        return straighten(new double[] {x, z}, points);
    }

    private double away(int a, int b) {
        return Math.hypot(a % wide - b % wide, a / wide - b / wide);
    }

    private boolean coastal(int cell) {
        int column = cell % wide;
        int row = cell / wide;
        return column > 0 && !free(cell - 1) || column < wide - 1 && !free(cell + 1)
            || row > 0 && !free(cell - wide) || row < deep - 1 && !free(cell + wide);
    }

    /** Ne garde que les points où l'on tourne vraiment. */
    private List<double[]> straighten(double[] from, List<double[]> points) {
        List<double[]> kept = new ArrayList<>();
        double[] at = from;
        int next = 0;
        while (next < points.size()) {
            int far = next;
            for (int tried = next + 1; tried < points.size() && clear(at, points.get(tried)); tried++) {
                far = tried;
            }
            at = points.get(far);
            kept.add(at);
            next = far + 1;
        }
        return kept;
    }

    private boolean clear(double[] a, double[] b) {
        double length = Math.hypot(b[0] - a[0], b[1] - a[1]);
        for (double along = CELL; along < length; along += CELL / 2.0) {
            int cell = cell(a[0] + (b[0] - a[0]) * along / length, a[1] + (b[1] - a[1]) * along / length);
            if (!free(cell) || coastal(cell)) {
                return false;
            }
        }
        return true;
    }
}
