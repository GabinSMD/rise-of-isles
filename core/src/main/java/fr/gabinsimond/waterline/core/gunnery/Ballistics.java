package fr.gabinsimond.waterline.core.gunnery;

/**
 * Le vol du boulet : gravité et traînée quadratique, par sous-pas d'Euler semi-implicite.
 *
 * <p>Accélération {@code a = (0, −g, 0) − k·|v|·v} ; {@code v' = v + a·dt}, puis
 * {@code p' = p + v'·dt}. Dix sous-pas par tick bornent le segment parcouru à 1,25 m à 250 m/s :
 * la traversée de voxels n'a jamais à sauter d'un bout à l'autre d'un navire.
 */
public final class Ballistics {

    /** m/s². */
    public static final double GRAVITY = 9.81;

    /**
     * Coefficient de traînée de l'air {@code k}, en m⁻¹ : <b>vingt fois la traînée réelle</b>
     * d'un boulet de 24 livres (≈ 0,00045 m⁻¹), et c'est voulu.
     *
     * <p>La spec §6.3 donne deux contraintes incompatibles avec la physique : v₀ de 150 à
     * 250 m/s, et une portée de 100 à 300 blocs. Avec la traînée réelle, 250 m/s à +20° portent
     * à 2 km, bien au-delà de la distance de vue d'un serveur ordinaire (160 blocs) : le joueur
     * tirerait sur rien. On garde les v₀ de la spec et on règle la traînée pour que la portée y
     * tombe (départ et arrivée au niveau de la mer, pas de 5 ms) :
     *
     * <pre>
     * k (m⁻¹)             150 m/s +20°   250 m/s +20°   250 m/s +2°
     * 0,00045 (physique)  1 041 m        1 995 m        393 m
     * 0,01 (retenu)       203 m          260 m          138 m
     * 0,02                122 m          150 m          90 m
     * </pre>
     *
     * <p>Conséquence voulue : le boulet perd vite son énergie (91 m/s après 100 m pour un départ
     * à 250 m/s). De près, il perce la muraille et une cloison ; à 100 m, une seule planche.
     * C'est le combat « à portée de pistolet » de la marine à voile. À valider à l'essai.
     */
    public static final double AIR_DRAG = 0.01;

    /** Durée d'un tick serveur, en secondes. */
    public static final double TICK_SECONDS = 0.05;

    /** Sous-pas de vol par tick. */
    public static final int SUBSTEPS_PER_TICK = 10;

    /** Position et vitesse du boulet. */
    public record State(Vec3 position, Vec3 velocity) {
    }

    private Ballistics() {
    }

    /**
     * Un sous-pas de vol.
     *
     * @param dt    durée du sous-pas, en secondes
     * @param drag  coefficient de traînée {@code k}, en m⁻¹ ({@link #AIR_DRAG} dans l'air)
     */
    public static State step(State s, double dt, double drag) {
        Vec3 v = s.velocity();
        Vec3 a = new Vec3(0, -GRAVITY, 0).minus(v.scale(drag * v.length()));
        Vec3 next = v.plus(a.scale(dt));
        return new State(s.position().plus(next.scale(dt)), next);
    }
}
