package fr.gabinsimond.waterline.core.sea;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;

/**
 * Le corps d'un serpent : il passe partout où sa tête est passée. Le serveur s'en sert pour savoir où l'on peut le
 * frapper, le client pour le dessiner. Ni l'un ni l'autre ne s'envoie rien : la place de la tête suffit.
 */
public final class Trail {

    /** Plus près que ça, la tête n'a pas bougé. */
    private static final double STEP = 0.05;

    private final double length;
    private final Deque<double[]> points = new ArrayDeque<>();
    private double kept;
    private double last;

    /** @param length ce qu'on retient de son chemin, en blocs */
    public Trail(double length) {
        this.length = length;
    }

    /** La tête est là. */
    public void lead(double x, double y, double z) {
        double[] head = {x, y, z};
        if (points.isEmpty()) {
            points.addFirst(head);
            return;
        }
        double gap = gap(points.peekFirst(), head);
        last = gap < STEP ? 0 : gap;
        if (gap < STEP) {
            return;
        }
        points.addFirst(head);
        kept += gap;
        while (points.size() > 2) {
            double[] end = points.pollLast();
            double cut = gap(end, points.peekLast());
            if (kept - cut < length) {
                points.addLast(end);
                return;
            }
            kept -= cut;
        }
    }

    /** Le chemin fait au dernier tour de jeu : de quoi glisser d'une image à l'autre. */
    public double stride() {
        return last;
    }

    /** Un point du corps, à tant de blocs derrière la tête. Au-delà du chemin connu, il pend vers le fond. */
    public double[] at(double back) {
        Iterator<double[]> path = points.iterator();
        double[] from = path.next();
        double left = Math.max(0, back);
        while (path.hasNext()) {
            double[] to = path.next();
            double gap = gap(from, to);
            if (left <= gap) {
                double part = left / gap;
                return new double[] {from[0] + (to[0] - from[0]) * part, from[1] + (to[1] - from[1]) * part,
                    from[2] + (to[2] - from[2]) * part};
            }
            left -= gap;
            from = to;
        }
        return new double[] {from[0], from[1] - left, from[2]};
    }

    private static double gap(double[] a, double[] b) {
        return Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]));
    }
}
