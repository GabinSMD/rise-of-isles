package fr.gabinsimond.waterline.core.crew;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Marcher sur un navire. Le jeu cherche ses chemins dans le monde, où le pont penche et avance ; nous les cherchons dans le
 * chantier du navire, où il est toujours droit et immobile.
 */
public final class DeckWalk {

    /** Une case du navire, celle des pieds. */
    public record Cell(int x, int y, int z) {

        Cell plus(int dx, int dy, int dz) {
            return new Cell(x + dx, y + dy, z + dz);
        }

        public double distance(Cell to) {
            return Math.sqrt(Math.pow(x - to.x, 2) + Math.pow(y - to.y, 2) + Math.pow(z - to.z, 2));
        }
    }

    /** Ce qu'il faut savoir des blocs. */
    public interface Deck {
        /** Vrai si un corps passe dans cette case. */
        boolean open(Cell cell);

        /** Vrai si l'on peut marcher sur ce bloc. */
        boolean floor(Cell cell);

        /** Vrai pour une échelle, ou de l'eau : on y monte et on y descend. */
        boolean climbable(Cell cell);
    }

    /** Au-delà, on renonce : le plus grand navire compte moins de cases de pont. */
    private static final int MOST = 6000;
    private static final int DROP = 2;
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private DeckWalk() {}

    public static boolean stands(Deck deck, Cell at) {
        return deck.open(at) && deck.open(at.plus(0, 1, 0)) && (deck.floor(at.plus(0, -1, 0)) || deck.climbable(at));
    }

    /**
     * Le chemin jusqu'à la case accessible la plus proche du but, {@code reach} au plus.
     *
     * @return les cases à suivre, la première après le départ ; vide si l'on y est déjà, {@code null} si rien d'accessible
     *         n'est assez près
     */
    public static List<Cell> path(Deck deck, Cell from, Cell goal, double reach) {
        Map<Cell, Cell> came = new HashMap<>();
        Deque<Cell> queue = new ArrayDeque<>();
        came.put(from, from);
        queue.add(from);
        Cell best = null;
        double nearest = reach + 1e-9;
        while (!queue.isEmpty() && came.size() < MOST) {
            Cell here = queue.poll();
            double away = here.distance(goal);
            if (away < nearest) {
                nearest = away;
                best = here;
                if (away == 0) {
                    break;
                }
            }
            for (Cell next : around(deck, here)) {
                if (came.putIfAbsent(next, here) == null) {
                    queue.add(next);
                }
            }
        }
        if (best == null) {
            return null;
        }
        List<Cell> path = new ArrayList<>();
        for (Cell at = best; !at.equals(from); at = came.get(at)) {
            path.add(at);
        }
        Collections.reverse(path);
        return path;
    }

    private static List<Cell> around(Deck deck, Cell here) {
        List<Cell> next = new ArrayList<>();
        for (int[] side : SIDES) {
            Cell flat = here.plus(side[0], 0, side[1]);
            if (stands(deck, flat)) {
                next.add(flat);
                continue;
            }
            Cell up = flat.plus(0, 1, 0);
            if (deck.open(here.plus(0, 2, 0)) && stands(deck, up)) {
                next.add(up);
            }
            for (int down = 1; down <= DROP && deck.open(flat) && deck.open(flat.plus(0, 1, 0)); down++) {
                Cell low = flat.plus(0, -down, 0);
                if (!deck.open(low)) {
                    break;
                }
                if (stands(deck, low)) {
                    next.add(low);
                    break;
                }
            }
        }
        for (int way : new int[] {1, -1}) {
            Cell rung = here.plus(0, way, 0);
            if ((deck.climbable(here) || deck.climbable(rung)) && stands(deck, rung)) {
                next.add(rung);
            }
        }
        return next;
    }

    /** La case où se tenir la plus proche de celle-ci, sans chercher si on peut y aller à pied. */
    public static Cell footing(Deck deck, Cell around, int reach) {
        Cell best = null;
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dy = -reach; dy <= reach; dy++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    Cell at = around.plus(dx, dy, dz);
                    if ((best == null || at.distance(around) < best.distance(around)) && stands(deck, at)) {
                        best = at;
                    }
                }
            }
        }
        return best;
    }
}
