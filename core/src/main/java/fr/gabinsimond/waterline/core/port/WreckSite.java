package fr.gabinsimond.waterline.core.port;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Où chercher un petit fond pour y poser les caisses d'une épave, autour d'un port. */
public final class WreckSite {

    public static final int CRATES = 4;

    /** Assez loin du quai pour prendre la mer, assez près pour rester dans les tronçons chargés. */
    static final int NEAREST = 40;
    static final int FARTHEST = 110;

    /** Moins profond, la caisse affleure ; plus profond, on se noie avant de la casser. */
    static final int SHALLOWEST = 3;
    static final int DEEPEST = 12;

    static final int TRIES = 48;

    private WreckSite() {}

    public record Spot(int x, int z) {}

    /** Les endroits à sonder, dans l'ordre. La même graine rend les mêmes endroits. */
    public static List<Spot> candidates(int portX, int portZ, long seed) {
        Random random = new Random(seed);
        List<Spot> spots = new ArrayList<>();
        for (int i = 0; i < TRIES; i++) {
            double angle = random.nextDouble() * 2 * Math.PI;
            double radius = NEAREST + random.nextDouble() * (FARTHEST - NEAREST);
            spots.add(new Spot(portX + (int) Math.round(Math.cos(angle) * radius),
                portZ + (int) Math.round(Math.sin(angle) * radius)));
        }
        return spots;
    }

    public static boolean divable(int depth) {
        return depth >= SHALLOWEST && depth <= DEEPEST;
    }

    /** « 84 blocs au nord-est ». Le nord est −z, l'est est +x. */
    public static String direction(int dx, int dz) {
        String[] names = {"au nord", "au nord-est", "à l'est", "au sud-est",
            "au sud", "au sud-ouest", "à l'ouest", "au nord-ouest"};
        double degrees = Math.toDegrees(Math.atan2(dx, -dz));
        int sector = Math.floorMod((int) Math.round(degrees / 45.0), 8);
        return Math.round(Math.hypot(dx, dz)) + " blocs " + names[sector];
    }
}
