package fr.gabinsimond.waterline.core.sea;

import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.core.world.Isle;
import fr.gabinsimond.waterline.core.world.Terrain;
import java.util.Optional;
import java.util.random.RandomGenerator;

/** Où un pirate enterrerait son coffre : sur un rivage plat, loin du port, à portée de pelle. */
public final class BurialSite {

    private static final int TRIES = 400;
    /** Un port occupe cette place autour de son tableau : on n'y creuse pas. */
    private static final int TOWN = 130;

    public record Spot(int x, int y, int z) {}

    private BurialSite() {}

    /** Le dernier bloc du sol, là où creuser. Vide si l'île n'a pas de rivage qui convienne. */
    public static Optional<Spot> on(Archipelago world, Isle isle, RandomGenerator dice) {
        for (int i = 0; i < TRIES; i++) {
            double angle = 2 * Math.PI * dice.nextDouble();
            // Pas plus loin que ne va la plus grande des feuilles.
            double away = Math.min(950, isle.radius() * (0.4 + 1.1 * dice.nextDouble()));
            int x = isle.x() + (int) Math.round(away * Math.cos(angle));
            int z = isle.z() + (int) Math.round(away * Math.sin(angle));
            if (suits(world, isle, x, z)) {
                return Optional.of(new Spot(x, world.at(x, z).height(), z));
            }
        }
        return Optional.empty();
    }

    private static boolean suits(Archipelago world, Isle isle, int x, int z) {
        Terrain here = world.at(x, z);
        if (!isle.equals(here.isle()) || here.port() || here.lava() || here.submerged()
                || here.shore() < 5 || here.shore() > 45
                || Math.hypot(x - isle.port().x(), z - isle.port().z()) < TOWN) {
            return false;
        }
        for (int[] side : new int[][] {{3, 0}, {-3, 0}, {0, 3}, {0, -3}}) {
            if (Math.abs(world.at(x + side[0], z + side[1]).height() - here.height()) > 1) {
                return false;
            }
        }
        return here.height() >= Archipelago.SEA_LEVEL;
    }
}
