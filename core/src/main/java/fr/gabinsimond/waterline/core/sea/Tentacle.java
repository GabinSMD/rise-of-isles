package fr.gabinsimond.waterline.core.sea;

/**
 * La forme d'un tentacule, de sa racine sous l'eau à sa pointe. Le serveur s'en sert pour savoir où l'on peut frapper,
 * le client pour le dessiner : tous deux font les mêmes pas, et ce qu'on voit est ce qu'on touche.
 *
 * <p>C'est une courbe à quatre points qui poursuivent leur place. Les distances sont en blocs, à partir de la racine,
 * à la surface de l'eau.
 */
public final class Tentacle {

    /** Ce que fait le tentacule. L'ordre part sur le réseau. */
    public enum Posture {
        /** Sous l'eau, hors d'atteinte. */
        SUNK(0.08),
        /** Dressé, il ondule et cherche. */
        SWAY(0.09),
        /** Rejeté en arrière : il va frapper. */
        REARED(0.14),
        /** Abattu en travers du pont. */
        STRIKE(0.42),
        /** Enroulé autour de la coque, il serre. */
        GRIP(0.16);

        /** La part du chemin faite à chaque tour de jeu. */
        private final double haste;

        Posture(double haste) {
            this.haste = haste;
        }
    }

    /** Le rayon à la racine. */
    public static final double GIRTH = 1.7;

    private static final int COORDINATES = 12;

    private double[] now = new double[COORDINATES];
    private double[] before = new double[COORDINATES];

    public Tentacle() {
        aim(now, Posture.SUNK, 1, 0, 0, 0, 0);
        before = now.clone();
    }

    /**
     * Un tour de jeu.
     *
     * @param ax   ce qu'il vise, à partir de la racine
     * @param age  son âge, en tours de jeu
     * @param seed ce qui le distingue de ses voisins
     */
    public void step(Posture posture, double ax, double ay, double az, double age, double seed) {
        double[] goal = new double[COORDINATES];
        aim(goal, posture, ax, ay, az, age, seed);
        double[] next = new double[COORDINATES];
        for (int i = 0; i < COORDINATES; i++) {
            // La racine et le bas partent d'abord, la pointe traîne : c'est ce qui le fait fouetter.
            double haste = posture.haste * (posture == Posture.STRIKE ? 1 : 1.3 - 0.15 * (i / 3));
            next[i] = now[i] + (goal[i] - now[i]) * haste;
        }
        before = now;
        now = next;
    }

    private static void aim(double[] to, Posture posture, double ax, double ay, double az, double age, double seed) {
        double far = Math.max(1e-3, Math.hypot(ax, az));
        double dx = ax / far;
        double dz = az / far;
        double slow = Math.sin(age * 0.045 + seed);
        double slower = Math.sin(age * 0.031 + seed * 2.3);
        switch (posture) {
            case SUNK -> {
                put(to, 0, dx, dz, 0, -16, 0);
                put(to, 1, dx, dz, 0, -14, 0);
                put(to, 2, dx, dz, -1, -10, 0);
                put(to, 3, dx, dz, 1, -7, 0);
            }
            case SWAY -> {
                put(to, 0, dx, dz, 0, -8, 0);
                put(to, 1, dx, dz, -2, 11, 0);
                put(to, 2, dx, dz, -8 + 2 * slower, 33 + 2 * slow, 5 * slow);
                put(to, 3, dx, dz, 7 + 3 * slow, 18 + 3 * slower, -4 * slower);
            }
            case REARED -> {
                put(to, 0, dx, dz, 0, -8, 0);
                put(to, 1, dx, dz, -2, 11, 0);
                put(to, 2, dx, dz, -11, 28, 0);
                put(to, 3, dx, dz, -4, 37, 0);
            }
            case STRIKE -> {
                put(to, 0, dx, dz, 0, -8, 0);
                put(to, 1, dx, dz, 0, ay + 15, 0);
                put(to, 2, dx, dz, far - 4, ay + 4, 0);
                put(to, 3, dx, dz, far + 3, ay + 0.2, 0);
            }
            case GRIP -> {
                put(to, 0, dx, dz, 0, -8, 0);
                put(to, 1, dx, dz, -2, ay + 12 + slow, 0);
                put(to, 2, dx, dz, far - 1, ay + 8, 2 * slower);
                put(to, 3, dx, dz, far + 3, ay - 0.6, 3 * slow);
            }
        }
    }

    /** Un point de la courbe : vers la cible, en hauteur, et de côté. */
    private static void put(double[] to, int point, double dx, double dz, double toward, double up, double aside) {
        to[3 * point] = dx * toward - dz * aside;
        to[3 * point + 1] = up;
        to[3 * point + 2] = dz * toward + dx * aside;
    }

    /**
     * Un point du tentacule.
     *
     * @param u       0 à la racine, 1 à la pointe
     * @param partial où l'on en est entre le tour d'avant et celui-ci
     */
    public double[] at(double u, double partial) {
        double v = 1 - u;
        double[] weight = {v * v * v, 3 * v * v * u, 3 * v * u * u, u * u * u};
        double[] point = new double[3];
        for (int i = 0; i < COORDINATES; i++) {
            point[i % 3] += weight[i / 3] * (before[i] + (now[i] - before[i]) * partial);
        }
        return point;
    }

    /** Son rayon, de la racine à la pointe. */
    public static double radius(double u) {
        return GIRTH * (0.09 + 0.91 * Math.pow(1 - u, 0.85));
    }
}
