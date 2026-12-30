package fr.gabinsimond.waterline.core.sea;

import fr.gabinsimond.waterline.core.world.Archipelago;
import java.util.Optional;

/**
 * Où dort l'épave de l'histoire : en eau profonde, loin de tout, avec la place d'un combat autour. Ses mâts dépassent
 * de la mer, donc le fond ne doit pas être trop bas.
 */
public record LostShip(int x, int z) {

    /** Autour d'elle, un navire et ce qui l'attaque ont besoin d'eau jusqu'à cette distance. */
    public static final int ARENA = 130;

    /** Eau libre partout dans l'arène. */
    static final int DEEP = 15;
    /** Le fond sous l'épave. Plus bas, on ne verrait plus ses mâts. */
    static final int LEAST = 24;
    static final int MOST = 38;

    private static final int STEP = 40;
    private static final int PROBE = 26;

    /** Un endroit où l'on ne se bat pas. */
    @FunctionalInterface
    public interface Refuge {
        boolean covers(double x, double z);
    }

    /**
     * La place la plus proche de ce point, au-delà de {@code nearest}.
     *
     * @param refuge les ports et la rade, où aucun monstre ne vient
     */
    public static Optional<LostShip> of(Archipelago world, int fromX, int fromZ, int nearest, int farthest, Refuge refuge) {
        for (int away = nearest; away <= farthest; away += STEP) {
            int turns = Math.max(8, (int) (2 * Math.PI * away / (2 * STEP)));
            for (int i = 0; i < turns; i++) {
                double way = 2 * Math.PI * i / turns;
                LostShip site = new LostShip(fromX + (int) Math.round(away * Math.sin(way)),
                    fromZ - (int) Math.round(away * Math.cos(way)));
                if (site.suits(world, refuge)) {
                    return Optional.of(site);
                }
            }
        }
        return Optional.empty();
    }

    private boolean suits(Archipelago world, Refuge refuge) {
        int here = world.sounding(x, z);
        if (here < LEAST || here > MOST || refuge.covers(x, z)) {
            return false;
        }
        for (int dx = -ARENA; dx <= ARENA; dx += PROBE) {
            for (int dz = -ARENA; dz <= ARENA; dz += PROBE) {
                if (Math.hypot(dx, dz) <= ARENA
                        && (refuge.covers(x + dx, z + dz) || world.sounding(x + dx, z + dz) < DEEP)) {
                    return false;
                }
            }
        }
        return true;
    }
}
