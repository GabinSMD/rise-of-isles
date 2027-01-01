package fr.gabinsimond.waterline.core.sea;

import java.util.List;

/**
 * Une route tracée, de son premier point au dernier. Un navire que personne ne voit n'est qu'une distance parcourue
 * dessus : il avance sans rien coûter au serveur. Un vrai navire s'en sert pour savoir où pointer son étrave.
 */
public final class Lane {

    /** Un point de la route, et le cap qu'on y suit. */
    public record Mark(double x, double z, double heading) {}

    private final double[] xs;
    private final double[] zs;
    /** La distance parcourue en arrivant à chaque point. */
    private final double[] run;

    /** @param points au moins un, {@code {x, z}} */
    public Lane(List<double[]> points) {
        if (points.isEmpty()) {
            throw new IllegalArgumentException("une route sans point");
        }
        int size = points.size();
        xs = new double[size];
        zs = new double[size];
        run = new double[size];
        for (int i = 0; i < size; i++) {
            xs[i] = points.get(i)[0];
            zs[i] = points.get(i)[1];
            run[i] = i == 0 ? 0 : run[i - 1] + Math.hypot(xs[i] - xs[i - 1], zs[i] - zs[i - 1]);
        }
    }

    public double length() {
        return run[run.length - 1];
    }

    /**
     * Où l'on est après {@code along} blocs.
     *
     * @param aside l'écart vers tribord : deux navires qui se croisent en tenant chacun leur droite ne se touchent pas
     */
    public Mark at(double along, double aside) {
        double gone = Math.max(0, Math.min(length(), along));
        int leg = 0;
        while (leg < run.length - 2 && run[leg + 1] <= gone) {
            leg++;
        }
        if (run.length == 1) {
            return new Mark(xs[0], zs[0], 0);
        }
        double heading = Pilot.bearing(xs[leg + 1] - xs[leg], zs[leg + 1] - zs[leg]);
        double left = gone - run[leg];
        return new Mark(xs[leg] + left * Math.sin(heading) + aside * Math.cos(heading),
            zs[leg] - left * Math.cos(heading) + aside * Math.sin(heading), heading);
    }

    /** La distance parcourue au point de la route le plus proche d'ici. */
    public double nearest(double x, double z) {
        double best = 0;
        double away = Double.POSITIVE_INFINITY;
        for (int leg = 0; leg < run.length - 1; leg++) {
            double long_ = run[leg + 1] - run[leg];
            if (long_ == 0) {
                continue;
            }
            double dx = (xs[leg + 1] - xs[leg]) / long_;
            double dz = (zs[leg + 1] - zs[leg]) / long_;
            double gone = Math.max(0, Math.min(long_, (x - xs[leg]) * dx + (z - zs[leg]) * dz));
            double here = Math.hypot(x - xs[leg] - gone * dx, z - zs[leg] - gone * dz);
            if (here < away) {
                away = here;
                best = run[leg] + gone;
            }
        }
        return best;
    }

    /** De combien on est à tribord de la route, en face du point le plus proche ; négatif à bâbord. */
    public double aside(double x, double z) {
        Mark here = at(nearest(x, z), 0);
        return (x - here.x()) * Math.cos(here.heading()) + (z - here.z()) * Math.sin(here.heading());
    }

    /** Les points de la route, pour la sauvegarde. */
    public List<double[]> points() {
        return java.util.stream.IntStream.range(0, xs.length).mapToObj(i -> new double[] {xs[i], zs[i]}).toList();
    }
}
