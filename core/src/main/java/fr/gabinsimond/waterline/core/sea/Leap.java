package fr.gabinsimond.waterline.core.sea;

/** Un bond par-dessus un pont : d'un bord à l'autre, en passant par ce qu'il vise. */
public record Leap(double[] from, double[] through, double[] to) {

    /** Où l'on en est, de 0 au départ à 1 à l'arrivée. À la moitié, on est sur la cible. */
    public double[] at(double t) {
        double[] point = new double[3];
        for (int i = 0; i < 3; i++) {
            double pull = 2 * through[i] - (from[i] + to[i]) / 2;
            point[i] = (1 - t) * (1 - t) * from[i] + 2 * t * (1 - t) * pull + t * t * to[i];
        }
        return point;
    }

    /** Ce qu'il faut ajouter à t pour avancer de tant de blocs. */
    public double pace(double t, double blocks) {
        double[] a = at(t);
        double[] b = at(t + 0.01);
        double per = Math.sqrt(Math.pow(b[0] - a[0], 2) + Math.pow(b[1] - a[1], 2) + Math.pow(b[2] - a[2], 2)) * 100;
        return blocks / Math.max(1, per);
    }
}
