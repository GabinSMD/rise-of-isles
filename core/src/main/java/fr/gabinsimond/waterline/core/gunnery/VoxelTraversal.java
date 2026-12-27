package fr.gabinsimond.waterline.core.gunnery;

import java.util.ArrayList;
import java.util.List;

/**
 * Les voxels traversés par un segment, dans l'ordre : algorithme d'Amanatides et Woo (1987).
 *
 * <p>On avance d'une face de voxel à la suivante, en choisissant à chaque pas l'axe dont la
 * prochaine face est la plus proche. C'est ce qui permet au boulet de ne sauter aucun bloc, même
 * à 12 blocs par tick.
 */
public final class VoxelTraversal {

    /** Coordonnées entières d'un bloc. */
    public record Voxel(int x, int y, int z) {
    }

    /**
     * Un voxel traversé.
     *
     * <p>La normale est celle de la face <b>par laquelle on entre</b>, orientée vers l'extérieur
     * du voxel, donc vers d'où vient le boulet. Elle vaut (0, 0, 0) pour le premier voxel, celui
     * qui contient le départ.
     *
     * <p>Cas connu, accepté : quand deux faces sont franchies au même {@code t} (diagonale
     * exacte passant par une arête), le voxel d'arête est rendu avec {@code entry == exit}, et
     * {@link Penetration} le traite comme les autres. Un boulet qui ne fait qu'effleurer ce coin
     * peut donc y payer, casser ou s'arrêter. Il faut une trajectoire passant exactement par
     * une arête, à la précision du {@code double} près.
     *
     * @param entry distance en mètres depuis le départ du segment, à l'entrée du voxel
     * @param exit  distance en mètres depuis le départ du segment, à la sortie du voxel
     */
    public record Crossing(Voxel voxel, int normalX, int normalY, int normalZ,
                           double entry, double exit) {
    }

    /** Sous cette longueur, le segment est un point. */
    private static final double MIN_LENGTH = 1e-12;

    private VoxelTraversal() {
    }

    /**
     * Les voxels que traverse le segment {@code from → to}, dans l'ordre.
     *
     * <p>Un segment qui s'achève pile sur une face rend aussi le voxel d'en face, avec
     * {@code entry = exit = longueur}. Sans cela, ce voxel deviendrait le premier du segment
     * suivant, celui que {@link Penetration} ignore, et un boulet tiré dans l'axe d'une rangée
     * de blocs, à une coordonnée entière, la traverserait sans rien payer.
     */
    public static List<Crossing> traverse(Vec3 from, Vec3 to) {
        Vec3 delta = to.minus(from);
        double length = delta.length();
        int x = (int) Math.floor(from.x());
        int y = (int) Math.floor(from.y());
        int z = (int) Math.floor(from.z());
        List<Crossing> out = new ArrayList<>();
        if (!(length >= MIN_LENGTH)) {
            out.add(new Crossing(new Voxel(x, y, z), 0, 0, 0, 0.0, 0.0));
            return out;
        }
        double dx = delta.x() / length;
        double dy = delta.y() / length;
        double dz = delta.z() / length;
        int stepX = (int) Math.signum(dx);
        int stepY = (int) Math.signum(dy);
        int stepZ = (int) Math.signum(dz);
        double tMaxX = firstFace(from.x(), dx);
        double tMaxY = firstFace(from.y(), dy);
        double tMaxZ = firstFace(from.z(), dz);
        double tDeltaX = dx == 0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(dx);
        double tDeltaY = dy == 0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(dy);
        double tDeltaZ = dz == 0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(dz);

        // Garde : une entrée dégénérée (NaN, infini) ne doit jamais boucler.
        int budget = 3 * (int) Math.ceil(Math.min(length, 1e6)) + 3;
        int nx = 0;
        int ny = 0;
        int nz = 0;
        double entry = 0.0;
        while (true) {
            double tNext = Math.min(tMaxX, Math.min(tMaxY, tMaxZ));
            // Inférieur OU ÉGAL : voir la javadoc, le voxel d'en face doit sortir.
            if (!(tNext <= length) || out.size() + 1 >= budget) {
                out.add(new Crossing(new Voxel(x, y, z), nx, ny, nz, entry, length));
                return out;
            }
            out.add(new Crossing(new Voxel(x, y, z), nx, ny, nz, entry, tNext));
            nx = 0;
            ny = 0;
            nz = 0;
            if (tMaxX == tNext) {
                x += stepX;
                nx = -stepX;
                tMaxX += tDeltaX;
            } else if (tMaxY == tNext) {
                y += stepY;
                ny = -stepY;
                tMaxY += tDeltaY;
            } else {
                z += stepZ;
                nz = -stepZ;
                tMaxZ += tDeltaZ;
            }
            entry = tNext;
        }
    }

    /** Distance, le long de la direction unitaire, jusqu'à la première face sur cet axe. */
    private static double firstFace(double p, double d) {
        if (d > 0) {
            return (Math.floor(p) + 1.0 - p) / d;
        }
        if (d < 0) {
            return (p - Math.floor(p)) / -d;
        }
        return Double.POSITIVE_INFINITY;
    }
}
