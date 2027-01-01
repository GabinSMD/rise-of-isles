package fr.gabinsimond.waterline.core.sea;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.random.RandomGenerator;

/**
 * Où donner rendez-vous à tous les marins à la fois, et ce que la carte leur en dit. Assez loin pour que chacun
 * prenne la mer, à peu près aussi loin pour tous, et sous un cercle de recherche qui se resserre.
 */
public final class Rendezvous {

    /** Tirages, au plus : la plupart tombent à terre ou sur un fond qui ne convient pas. */
    private static final int TRIES = 1500;
    /** Au-delà, la recherche couvre surtout de la haute mer. */
    private static final double WIDE = 2500;
    /** De combien on élargit quand il n'y a rien à portée. */
    private static final double FURTHER = 1.7;
    /** On garde le plus juste de ceux-là. */
    private static final int CHOICE = 16;
    /** Un marin plus loin que cela du gros des autres ne compte pas : sinon le milieu ne serait près de personne. */
    private static final double TOGETHER = 4000;
    /** L'épave est toujours à cette part du rayon, au plus, du centre du cercle. */
    private static final double INNER = 0.7;

    public record Spot(int x, int z) {

        public double away(double px, double pz) {
            return Math.hypot(px - x, pz - z);
        }
    }

    /** Un cercle de recherche. */
    public record Zone(int x, int z, int radius) {

        public boolean holds(double px, double pz) {
            return Math.hypot(px - x, pz - z) <= radius;
        }
    }

    /** Vrai si l'endroit convient : assez d'eau, pas de port, pas les eaux d'un autre. */
    @FunctionalInterface
    public interface Ground {
        boolean suits(int x, int z);
    }

    private Rendezvous() {}

    /**
     * Un endroit pour tous.
     *
     * @param sailors  la place de chaque joueur, {x, z}
     * @param nearest  personne n'est plus près que cela
     * @param farthest pour un joueur seul, pas plus loin que cela, sauf s'il n'y a rien à portée : au milieu d'une très
     *                 grande île ou de la haute mer, il faut aller plus loin
     */
    public static Optional<Spot> between(List<double[]> sailors, double nearest, double farthest, Ground ground,
                                         RandomGenerator dice) {
        return within(sailors, nearest, farthest, ground, dice)
            .or(() -> within(sailors, nearest, FURTHER * farthest, ground, dice))
            .or(() -> within(sailors, nearest, FURTHER * FURTHER * farthest, ground, dice))
            .or(() -> within(sailors, nearest, FURTHER * FURTHER * FURTHER * farthest, ground, dice));
    }

    private static Optional<Spot> within(List<double[]> sailors, double nearest, double farthest, Ground ground,
                                         RandomGenerator dice) {
        List<double[]> fleet = fleet(sailors);
        if (fleet.isEmpty()) {
            return Optional.empty();
        }
        double x = fleet.stream().mapToDouble(at -> at[0]).average().orElseThrow();
        double z = fleet.stream().mapToDouble(at -> at[1]).average().orElseThrow();
        Spot best = null;
        double least = Double.MAX_VALUE;
        int found = 0;
        // Au large, les hauts-fonds sont rares : on y cherche quatre fois plus.
        int tries = farthest > WIDE ? 4 * TRIES : TRIES;
        for (int i = 0; i < tries && found < CHOICE; i++) {
            double angle = 2 * Math.PI * dice.nextDouble();
            double away = farthest * Math.sqrt(dice.nextDouble());
            Spot spot = new Spot((int) Math.round(x + away * Math.cos(angle)), (int) Math.round(z + away * Math.sin(angle)));
            if (sailors.stream().anyMatch(at -> spot.away(at[0], at[1]) < nearest) || !ground.suits(spot.x, spot.z)) {
                continue;
            }
            if (fleet.size() == 1) {
                return Optional.of(spot);
            }
            found++;
            double effort = effort(fleet, spot);
            if (effort < least) {
                least = effort;
                best = spot;
            }
        }
        return Optional.ofNullable(best);
    }

    /** Ce que l'endroit coûte au plus mal placé, et l'avance qu'y a le mieux placé. */
    private static double effort(List<double[]> fleet, Spot spot) {
        double most = fleet.stream().mapToDouble(at -> spot.away(at[0], at[1])).max().orElseThrow();
        double least = fleet.stream().mapToDouble(at -> spot.away(at[0], at[1])).min().orElseThrow();
        return most + (most - least);
    }

    /** L'autre bout d'une course : à {@code length} de l'endroit, à un dixième près, dans la première direction qui convient. */
    public static Optional<Spot> across(Spot from, double length, Ground ground, RandomGenerator dice) {
        for (int i = 0; i < 120; i++) {
            double angle = 2 * Math.PI * dice.nextDouble();
            double away = length * (0.9 + 0.2 * dice.nextDouble());
            Spot spot = new Spot((int) Math.round(from.x + away * Math.cos(angle)),
                (int) Math.round(from.z + away * Math.sin(angle)));
            if (ground.suits(spot.x, spot.z)) {
                return Optional.of(spot);
            }
        }
        return Optional.empty();
    }

    /**
     * Les deux bouts d'une route qui passe par cet endroit, à peu près en ligne droite.
     *
     * @return le départ puis l'arrivée
     */
    public static Optional<List<Spot>> through(Spot middle, double length, Ground ground, RandomGenerator dice) {
        for (int i = 0; i < 24; i++) {
            Spot from = across(middle, length / 2, ground, dice).orElse(null);
            if (from == null) {
                return Optional.empty();
            }
            // Assez loin l'un de l'autre pour qu'il ne revienne pas sur ses pas.
            Spot to = across(middle, length / 2, (x, z) -> from.away(x, z) > 0.8 * length && ground.suits(x, z), dice)
                .orElse(null);
            if (to != null) {
                return Optional.of(List.of(from, to));
            }
        }
        return Optional.empty();
    }

    /** Les marins autour de celui qui a le plus de monde près de lui. */
    private static List<double[]> fleet(List<double[]> sailors) {
        return sailors.stream()
            .map(one -> sailors.stream().filter(at -> Math.hypot(at[0] - one[0], at[1] - one[1]) <= TOGETHER).toList())
            .max(Comparator.comparingInt(List::size)).orElse(List.of());
    }

    /** Un premier cercle autour de cet endroit, qui n'y est presque jamais centré. */
    public static Zone around(Spot spot, int radius, RandomGenerator dice) {
        double angle = 2 * Math.PI * dice.nextDouble();
        double off = INNER * radius * Math.sqrt(dice.nextDouble());
        return new Zone((int) (spot.x + off * Math.cos(angle)), (int) (spot.z + off * Math.sin(angle)), radius);
    }

    /** Le même cercle, porté d'autant : ce qu'on y cherche fait route. */
    public static Zone shift(Zone zone, Spot before, Spot now) {
        return new Zone(zone.x + now.x - before.x, zone.z + now.z - before.z, zone.radius);
    }

    /** Un cercle plus petit, tout entier dans le précédent : qui y cherchait déjà n'a pas perdu son temps. */
    public static Zone narrow(Zone zone, Spot spot, int radius, RandomGenerator dice) {
        for (int i = 0; i < 200; i++) {
            Zone tried = around(spot, radius, dice);
            if (Math.hypot(tried.x - zone.x, tried.z - zone.z) <= zone.radius - radius) {
                return tried;
            }
        }
        return new Zone(spot.x, spot.z, radius);
    }
}
