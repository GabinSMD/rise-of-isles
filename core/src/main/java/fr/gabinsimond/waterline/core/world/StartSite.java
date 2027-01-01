package fr.gabinsimond.waterline.core.world;

import fr.gabinsimond.waterline.core.port.Harbour;
import java.util.Optional;

/**
 * La place de l'île de départ : en pleine mer, au plus près du milieu entre les deux premiers ports. Elle n'est pas
 * une île du générateur, mais une construction posée sur la mer : on peut donc l'ajouter à un monde déjà ouvert.
 *
 * @param radius le rayon du disque d'eau libre où elle tient
 */
public record StartSite(int x, int z, int radius) {

    /** Au-delà, elle ne trouverait plus sa place dans tous les mondes. */
    public static final int WIDEST = 250;

    /** Eau libre qu'on lui demande partout : elle ne doit toucher aucune autre terre. */
    static final int DEPTH = 6;

    /** Du bord de l'île à l'axe d'un chenal. */
    static final int FAIRWAY = 30;

    /** Un chenal reste ouvert jusqu'à cette distance du quai. */
    private static final int OPEN = 450;
    private static final int FARTHEST = 600;
    private static final int STEP = 50;
    private static final int PROBE = 20;

    /** @return la place, ou vide si l'île est trop grande pour ce bout de mer */
    public static Optional<StartSite> of(Archipelago world, int radius) {
        if (radius > WIDEST) {
            return Optional.empty();
        }
        Isle one = world.isle(Harbour.BRAISE);
        Isle other = world.isle(Harbour.GALET);
        int middleX = (one.x() + other.x()) / 2;
        int middleZ = (one.z() + other.z()) / 2;
        StartSite best = null;
        double nearest = FARTHEST + 1;
        for (int dx = -FARTHEST; dx <= FARTHEST; dx += STEP) {
            for (int dz = -FARTHEST; dz <= FARTHEST; dz += STEP) {
                double away = Archipelago.length(dx, dz);
                StartSite site = new StartSite(middleX + dx, middleZ + dz, radius);
                if (away < nearest && site.clears(one.port()) && site.clears(other.port()) && site.afloat(world)) {
                    nearest = away;
                    best = site;
                }
            }
        }
        return Optional.ofNullable(best);
    }

    public boolean covers(double px, double pz) {
        return Archipelago.length(px - x, pz - z) <= radius;
    }

    private boolean clears(PortSite port) {
        double outward = port.outward(x, z);
        return outward < -radius || outward > OPEN + radius || port.aside(x, z) >= radius + FAIRWAY;
    }

    private boolean afloat(Archipelago world) {
        for (int dx = -radius; dx <= radius; dx += PROBE) {
            for (int dz = -radius; dz <= radius; dz += PROBE) {
                if (Archipelago.length(dx, dz) <= radius && world.at(x + dx, z + dz).depth() < DEPTH) {
                    return false;
                }
            }
        }
        // Entre deux sondes, une pointe de terre peut encore mordre sur le bord.
        int around = radius * 2;
        for (int step = 0; step < around; step++) {
            double angle = 2 * Math.PI * step / around;
            for (int in = 0; in < PROBE; in += 5) {
                int px = (int) Math.round(x + (radius - in) * StrictMath.cos(angle));
                int pz = (int) Math.round(z + (radius - in) * StrictMath.sin(angle));
                if (world.at(px, pz).depth() <= 0) {
                    return false;
                }
            }
        }
        return true;
    }
}
