package fr.gabinsimond.waterline.core.sea;

import fr.gabinsimond.waterline.core.sea.Pilot.Depths;

/** Les fonds qu'il faut à un navire perdu. */
public final class Shoal {

    /** Moins d'eau, et l'épave serait à sec ; plus, et son mât ne dépasserait pas. */
    static final int LEAST = 10;
    static final int MOST = 17;
    /** Entre l'étrave et la poupe, le fond ne varie pas plus : elle ne tient pas sur une pointe. */
    private static final int UNEVEN = 4;
    private static final int HALF_LENGTH = 13;
    private static final int HALF_BEAM = 4;

    /** La côte n'est pas plus près : un mât se perdrait devant les arbres. */
    private static final int OFFSHORE = 22;

    /** Autour d'un navire à la dérive, de quoi tourner sans toucher. */
    private static final int SWING = 28;

    private Shoal() {}

    /** Un haut-fond où une épave de Minecraft, étrave au nord ou au sud, laisse voir son mât. */
    public static boolean wrecks(Depths sea, int x, int z) {
        int least = sea.at(x, z);
        int most = least;
        if (least < LEAST || most > MOST) {
            return false;
        }
        for (int along = -HALF_LENGTH; along <= HALF_LENGTH; along += HALF_LENGTH) {
            for (int side = -HALF_BEAM; side <= HALF_BEAM; side += 2 * HALF_BEAM) {
                int depth = sea.at(x + side, z + along);
                least = Math.min(least, depth);
                most = Math.max(most, depth);
            }
        }
        if (least < LEAST || most > MOST || most - least > UNEVEN) {
            return false;
        }
        for (int side = 0; side < 8; side++) {
            double angle = side * Math.PI / 4;
            if (sea.at(x + (int) (OFFSHORE * Math.cos(angle)), z + (int) (OFFSHORE * Math.sin(angle))) < 3) {
                return false;
            }
        }
        return true;
    }

    /** De l'eau profonde tout autour. */
    public static boolean drifts(Depths sea, int x, int z) {
        for (int dx = -SWING; dx <= SWING; dx += SWING / 2) {
            for (int dz = -SWING; dz <= SWING; dz += SWING / 2) {
                if (sea.at(x + dx, z + dz) < Pilot.DRAUGHT + 2) {
                    return false;
                }
            }
        }
        return true;
    }
}
