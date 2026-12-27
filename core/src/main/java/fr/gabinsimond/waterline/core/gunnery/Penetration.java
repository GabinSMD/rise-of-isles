package fr.gabinsimond.waterline.core.gunnery;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Dépense l'énergie du boulet le long d'un segment de vol : casse, troue, ricoche ou s'arrête.
 *
 * <p>C'est la seule sortie de l'artillerie vers le navire : des blocs cassés, des toiles
 * déchirées, un bloc où mettre le feu. Aucune voie d'eau, aucun volume : le classificateur voit
 * les trous, le modèle d'inondation fait le reste (spec §6.4).
 *
 * <p>Règles, voxel par voxel, avec {@code E = ½·m·|v|²} :
 * <ul>
 *   <li>{@code AIR} : rien ;</li>
 *   <li>{@code WATER} : {@code |v| ← |v|·exp(−waterDrag·longueur)}, arrêt sous {@code stopSpeed} ;</li>
 *   <li>{@code SOLID}, {@code RIGGING} : coût {@code dureté·energyPerHardness·facteur de la
 *       munition} ; cassé si {@code E ≥ coût}, sinon arrêt à l'entrée, bloc intact ;</li>
 *   <li>{@code SAIL} : jamais cassée, déchirée, {@code E −= sailCost} ;</li>
 *   <li>{@code UNBREAKABLE} : arrêt.</li>
 * </ul>
 * Avant d'entrer dans un voxel non-{@code AIR}, le test de ricochet : angle rasant sous
 * {@code ricochetAngle} (solides) ou {@code waterRicochetAngle} (eau, en venant d'ailleurs que
 * de l'eau). Le premier voxel du segment, où le boulet se trouve déjà, n'est soumis qu'à la
 * règle de l'eau : ce qu'il contient a été traité au sous-pas précédent.
 */
public final class Penetration {

    /**
     * Réglages. Un seul endroit pour les retoucher après l'essai : {@link #defaults()}.
     *
     * @param energyPerHardness  joules par point de dureté (planche de chêne : 40 kJ)
     * @param sailCost           joules perdus en traversant une toile
     * @param waterDrag          traînée de l'eau, en m⁻¹
     * @param stopSpeed          sous cette vitesse dans l'eau, le boulet coule, en m/s
     * @param ricochetAngle      angle rasant sous lequel il ricoche sur un solide, en radians
     * @param waterRicochetAngle angle rasant sous lequel il ricoche sur l'eau, en radians
     * @param restitution        fraction de la vitesse gardée au ricochet
     */
    public record Config(double energyPerHardness, double sailCost, double waterDrag,
                         double stopSpeed, double ricochetAngle, double waterRicochetAngle,
                         double restitution) {

        public static Config defaults() {
            return new Config(
                20_000.0,             // planche de chêne (dureté 2) = 40 kJ
                500.0,                // une voile se troue, elle n'arrête rien
                0.3,                  // moitié de la vitesse perdue en 2,3 m d'eau
                5.0,                  // il coule
                Math.toRadians(12),   // spec §6.3 : « impact très oblique »
                Math.toRadians(6),
                0.5);                 // il repart, affaibli
        }
    }

    /** Le boulet : sa masse en kg et ce qu'il est. */
    public record Projectile(double mass, Munition munition) {

        public Projectile {
            Objects.requireNonNull(munition, "munition");
            if (!(mass > 0.0)) {
                throw new IllegalArgumentException("masse nulle ou indéfinie : " + mass);
            }
        }
    }

    public enum Outcome {
        /** Il vole encore au bout du segment. */
        FLYING,
        /** Il s'est arrêté : contre un bloc, ou il a coulé. */
        STOPPED,
        /** Il est reparti à l'entrée d'un voxel, vitesse réfléchie et réduite. */
        RICOCHET
    }

    /** Une toile déchirée de {@code notches} crans. */
    public record SailTear(VoxelTraversal.Voxel voxel, int notches) {
    }

    /**
     * Ce que le segment a fait.
     *
     * @param position        {@code to} en vol ; l'entrée du voxel en cas d'arrêt ou de ricochet
     * @param velocity        vitesse au bout ; nulle à l'arrêt ; réfléchie au ricochet
     * @param ignited         voxel où un boulet rouge s'est arrêté, {@code null} sinon
     * @param contactDistance distance du premier voxel non-{@code AIR}, {@code +∞} sans contact :
     *                        départage le monde et les navires sur un même segment
     */
    public record Result(Outcome outcome, Vec3 position, Vec3 velocity,
                         List<VoxelTraversal.Voxel> broken, List<SailTear> torn,
                         VoxelTraversal.Voxel ignited, double contactDistance) {
    }

    /** Sous ce sinus, la direction est presque verticale : le boulet ramé ne balaie rien. */
    private static final double MIN_SWEEP = 1e-6;

    private Penetration() {
    }

    /**
     * Fait passer le boulet de {@code from} à {@code to}.
     *
     * @param velocity vitesse du boulet sur le segment ; sa direction est celle du segment
     */
    public static Result traverse(Vec3 from, Vec3 to, Vec3 velocity, Projectile p,
                                  BlockMedium medium, Config cfg) {
        Vec3 d = velocity.normalized();
        Vec3 segment = to.minus(from);
        double segmentLength = segment.length();
        Vec3 along = segmentLength > 0 ? segment.scale(1.0 / segmentLength) : d;
        Munition m = p.munition();

        double speed = velocity.length();
        double energy = 0.5 * p.mass() * speed * speed;
        List<VoxelTraversal.Voxel> broken = new ArrayList<>();
        List<SailTear> torn = new ArrayList<>();
        Set<VoxelTraversal.Voxel> tornSet = new HashSet<>();
        double contact = Double.POSITIVE_INFINITY;
        Material.Kind previous = null;

        List<VoxelTraversal.Crossing> crossings = VoxelTraversal.traverse(from, to);
        for (int i = 0; i < crossings.size(); i++) {
            VoxelTraversal.Crossing c = crossings.get(i);
            VoxelTraversal.Voxel v = c.voxel();
            Material mat = medium.at(v.x(), v.y(), v.z());
            Material.Kind kind = mat.kind();
            Material.Kind cameFrom = previous;
            previous = kind;
            if (kind == Material.Kind.AIR) {
                continue;
            }
            contact = Math.min(contact, c.entry());
            Vec3 entryPoint = from.plus(along.scale(c.entry()));
            boolean first = i == 0;

            if (!first && kind != Material.Kind.SAIL) {
                double grazing = Math.asin(Math.min(1.0,
                    Math.abs(d.x() * c.normalX() + d.y() * c.normalY() + d.z() * c.normalZ())));
                boolean ricochets = kind == Material.Kind.WATER
                    ? cameFrom != Material.Kind.WATER && grazing < cfg.waterRicochetAngle()
                    : grazing < cfg.ricochetAngle();
                if (ricochets) {
                    Vec3 n = new Vec3(c.normalX(), c.normalY(), c.normalZ());
                    Vec3 v0 = d.scale(speed);
                    Vec3 reflected = v0.minus(n.scale(2.0 * v0.dot(n))).scale(cfg.restitution());
                    return result(Outcome.RICOCHET, entryPoint, reflected, broken, torn, null, contact);
                }
            }

            switch (kind) {
                case WATER -> {
                    speed *= Math.exp(-cfg.waterDrag() * (c.exit() - c.entry()));
                    energy = 0.5 * p.mass() * speed * speed;
                    if (speed < cfg.stopSpeed()) {
                        return result(Outcome.STOPPED, entryPoint, Vec3.ZERO, broken, torn, null, contact);
                    }
                }
                case SOLID, RIGGING, UNBREAKABLE -> {
                    if (first) {
                        continue;
                    }
                    double factor = kind == Material.Kind.RIGGING
                        ? m.riggingCostFactor() : m.solidCostFactor();
                    double cost = mat.hardness() * cfg.energyPerHardness() * factor;
                    if (kind == Material.Kind.UNBREAKABLE || !(energy >= cost)) {
                        VoxelTraversal.Voxel fire = m.ignites() ? v : null;
                        return result(Outcome.STOPPED, entryPoint, Vec3.ZERO, broken, torn, fire, contact);
                    }
                    broken.add(v);
                    energy -= cost;
                    if (!(energy > 0.0)) {
                        return spent(entryPoint, v, m, broken, torn, contact);
                    }
                    speed = Math.sqrt(2.0 * energy / p.mass());
                }
                case SAIL -> {
                    if (first) {
                        continue;
                    }
                    tear(v, m, torn, tornSet);
                    if (m.sweepsSideways()) {
                        Vec3 side = d.cross(Vec3.UP);
                        if (side.length() > MIN_SWEEP) {
                            side = side.normalized();
                            Vec3 middle = from.plus(along.scale(0.5 * (c.entry() + c.exit())));
                            for (Vec3 q : List.of(middle.plus(side), middle.minus(side))) {
                                VoxelTraversal.Voxel n = new VoxelTraversal.Voxel(
                                    (int) Math.floor(q.x()), (int) Math.floor(q.y()),
                                    (int) Math.floor(q.z()));
                                if (medium.at(n.x(), n.y(), n.z()).kind() == Material.Kind.SAIL) {
                                    tear(n, m, torn, tornSet);
                                }
                            }
                        }
                    }
                    energy -= cfg.sailCost();
                    if (!(energy > 0.0)) {
                        return spent(entryPoint, v, m, broken, torn, contact);
                    }
                    speed = Math.sqrt(2.0 * energy / p.mass());
                }
                default -> throw new IllegalStateException("nature inattendue : " + kind);
            }
        }
        return result(Outcome.FLYING, to, d.scale(speed), broken, torn, null, contact);
    }

    /** Chaque toile n'est déchirée qu'une fois par segment. */
    private static void tear(VoxelTraversal.Voxel v, Munition m, List<SailTear> torn,
                             Set<VoxelTraversal.Voxel> tornSet) {
        if (tornSet.add(v)) {
            torn.add(new SailTear(v, m.sailNotches()));
        }
    }

    /**
     * Toute l'énergie est partie dans ce voxel (bloc cassé ou toile traversée) : le boulet s'y
     * arrête. Jamais {@code FLYING} à vitesse nulle, qui ferait lever {@link Vec3#normalized()}
     * au sous-pas suivant.
     */
    private static Result spent(Vec3 entryPoint, VoxelTraversal.Voxel v, Munition m,
                                List<VoxelTraversal.Voxel> broken, List<SailTear> torn,
                                double contact) {
        return result(Outcome.STOPPED, entryPoint, Vec3.ZERO, broken, torn,
            m.ignites() ? v : null, contact);
    }

    private static Result result(Outcome outcome, Vec3 position, Vec3 velocity,
                                 List<VoxelTraversal.Voxel> broken, List<SailTear> torn,
                                 VoxelTraversal.Voxel ignited, double contact) {
        return new Result(outcome, position, velocity, List.copyOf(broken), List.copyOf(torn),
            ignited, contact);
    }
}
