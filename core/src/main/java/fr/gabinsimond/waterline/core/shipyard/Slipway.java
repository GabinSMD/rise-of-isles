package fr.gabinsimond.waterline.core.shipyard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Où amarrer un navire neuf : les places autour du tableau d'un port, la plus proche d'abord. */
public final class Slipway {

    /** Plus près, il gênerait le quai. En blocs, du bord de la coque au tableau. */
    static final double NEAREST = 5;

    /** D'une place à la suivante. */
    private static final int STEP = 4;

    private Slipway() {}

    /**
     * Une place possible.
     *
     * @param x        son milieu, compté depuis le tableau
     * @param quarters les quarts de tour donnés à l'étrave, au nord sans aucun
     * @param away     du bord de la coque au tableau
     */
    public record Berth(double x, double z, int quarters, double away) {}

    /**
     * Toutes les places à portée du port. À quelques blocs près, l'étrave regarde le large : on part sans manœuvrer.
     *
     * @param wide    la largeur du navire, étrave au nord
     * @param deep    sa longueur
     * @param seaX    le large, vu du tableau : 1, 0 ou -1
     * @param reach   la distance la plus grande du bord au tableau
     */
    public static List<Berth> berths(int wide, int deep, int seaX, int seaZ, double reach) {
        List<Berth> berths = new ArrayList<>();
        int far = (int) reach + Math.max(wide, deep) / 2;
        for (int quarters = 0; quarters < 4; quarters++) {
            double halfX = (quarters % 2 == 0 ? wide : deep) / 2.0;
            double halfZ = (quarters % 2 == 0 ? deep : wide) / 2.0;
            for (int x = -far; x <= far; x += STEP) {
                for (int z = -far; z <= far; z += STEP) {
                    double away = Math.hypot(Math.max(0, Math.abs(x) - halfX), Math.max(0, Math.abs(z) - halfZ));
                    if (away >= NEAREST && away <= reach) {
                        berths.add(new Berth(x, z, quarters, away));
                    }
                }
            }
        }
        berths.sort(Comparator.comparingInt((Berth berth) -> (int) ((berth.away - NEAREST) / STEP))
            .thenComparing(berth -> -seaward(berth.quarters, seaX, seaZ))
            .thenComparingDouble(Berth::away));
        return berths;
    }

    /** 1 si l'étrave regarde le large, -1 si elle regarde la terre. */
    private static int seaward(int quarters, int seaX, int seaZ) {
        return switch (quarters) {
            case 0 -> -seaZ;
            case 1 -> seaX;
            case 2 -> seaZ;
            default -> -seaX;
        };
    }
}
