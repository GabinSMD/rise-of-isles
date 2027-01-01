package fr.gabinsimond.waterline.core.lookout;

import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.core.world.Isle;
import java.util.Optional;
import java.util.SplittableRandom;

/** Quelles îles portent un phare public, et où il se dresse : sur un plat, près de la côte, le plus haut possible. */
public final class LightSite {

    /** Du milieu du phare au bord de la place qu'il lui faut. */
    private static final int HALF = 4;

    /** Du point haut au point bas de sa place. */
    private static final int UNEVEN = 2;

    /** Du mât au phare, au moins. */
    private static final int FROM_MAST = 26;

    /** La mer est à cette distance, au plus, de l'un de ses côtés. */
    private static final int COAST = 24;

    private static final int STEP = 6;
    private static final int[][] SIDES = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};

    private LightSite() {}

    /** @param y la hauteur du sol */
    public record Spot(int x, int y, int z) {}

    /** Une île sur {@code every}, toujours les mêmes pour une graine. À zéro, aucune. */
    public static boolean chosen(Archipelago world, Isle isle, int every) {
        return every > 0 && new SplittableRandom(world.seed() ^ isle.id().hashCode() * 0x9E3779B97F4A7C15L).nextInt(every) == 0;
    }

    public static Optional<Spot> find(Archipelago world, Isle isle) {
        Spot best = null;
        double most = Double.NEGATIVE_INFINITY;
        int step = Math.max(STEP, isle.reach() / 50);
        for (int x = isle.x() - isle.reach(); x <= isle.x() + isle.reach(); x += step) {
            for (int z = isle.z() - isle.reach(); z <= isle.z() + isle.reach(); z += step) {
                int height = world.at(x, z).height();
                double worth = height + (coastal(world, x, z) ? 200 : 0);
                if (height > Archipelago.SEA_LEVEL && worth > most
                        && Math.hypot(x - isle.port().flagX(), z - isle.port().flagZ()) >= FROM_MAST
                        && flat(world, x, z)) {
                    most = worth;
                    best = new Spot(x, height, z);
                }
            }
        }
        return Optional.ofNullable(best);
    }

    private static boolean coastal(Archipelago world, int x, int z) {
        for (int[] side : SIDES) {
            var there = world.at(x + side[0] * COAST, z + side[1] * COAST);
            if (there.depth() > 2 && there.shore() < 0) {
                return true;
            }
        }
        return false;
    }

    private static boolean flat(Archipelago world, int x, int z) {
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (int dx = -HALF; dx <= HALF; dx++) {
            for (int dz = -HALF; dz <= HALF; dz++) {
                var here = world.at(x + dx, z + dz);
                low = Math.min(low, here.height());
                high = Math.max(high, here.height());
                if (here.submerged() || here.lava() || here.port() || high - low > UNEVEN) {
                    return false;
                }
            }
        }
        return low >= Archipelago.SEA_LEVEL;
    }
}
