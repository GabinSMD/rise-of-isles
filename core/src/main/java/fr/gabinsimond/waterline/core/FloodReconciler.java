package fr.gabinsimond.waterline.core;

import java.util.Arrays;
import java.util.List;

/**
 * Reporte l'eau embarquée d'une géométrie de compartiments vers la suivante.
 *
 * <p>Les compartiments naissent d'un flood-fill : leurs indices ne survivent pas à un
 * recalcul. Persister « compartiment n°3 : 60 % d'eau » ferait téléporter l'eau dès qu'une
 * cloison bouge. On ne reporte donc jamais par identifiant, mais par <em>position</em>.
 *
 * <p>Un seul algorithme couvre la fusion et la scission : pour chaque ancien compartiment,
 * on verse son eau cellule par cellule, de la plus basse à la plus haute, dans le nouveau
 * compartiment propriétaire de la cellule. Une cloison détruite fait converger tout le monde
 * au même endroit ; une cloison reposée remplit le côté bas d'abord, puis déborde.
 *
 * <p>Les deux géométries n'ont pas forcément la même grille : en jeu, les bornes suivent
 * l'AABB du navire et bougent dès qu'un bloc apparaît ou disparaît en bordure. Le report
 * passe donc systématiquement par les coordonnées navire absolues, jamais par les indices.
 */
public final class FloodReconciler {

    private FloodReconciler() {}

    /** Cas où la géométrie a été recalculée sur la même grille. */
    public static double[] reconcile(HullGrid grid,
                                     List<Compartment> previous, double[] previousWater,
                                     List<Compartment> current, Plane sea) {
        return reconcile(grid, previous, previousWater, grid, current, sea);
    }

    public static double[] reconcile(HullGrid previousGrid,
                                     List<Compartment> previous, double[] previousWater,
                                     HullGrid currentGrid, List<Compartment> current,
                                     Plane sea) {
        if (previousWater.length != previous.size()) {
            throw new IllegalArgumentException("un volume d'eau par ancien compartiment est attendu");
        }

        // Table cellule → index du nouveau compartiment, -1 si la cellule n'en fait plus partie
        int[] owner = new int[currentGrid.volume()];
        Arrays.fill(owner, -1);
        for (int i = 0; i < current.size(); i++) {
            for (int cell : current.get(i).voxels()) {
                owner[cell] = i;
            }
        }

        double[] result = new double[current.size()];
        double[] capacity = new double[current.size()];
        for (int i = 0; i < current.size(); i++) {
            capacity[i] = current.get(i).volume();
        }

        for (int p = 0; p < previous.size(); p++) {
            double remaining = previousWater[p];
            if (remaining <= 0) {
                continue;
            }
            for (int cell : previous.get(p).sortedByDepth(previousGrid, sea)) {
                if (remaining <= 0) {
                    break;
                }
                // On repasse par les coordonnées navire : c'est le seul repère commun aux
                // deux grilles. Une cellule hors de la nouvelle grille rend un index -1.
                int currentCell = currentGrid.index(
                    previousGrid.xOf(cell), previousGrid.yOf(cell), previousGrid.zOf(cell));
                int target = currentCell < 0 ? -1 : owner[currentCell];
                if (target < 0) {
                    // la cellule est devenue pleine, ouverte sur la mer, ou hors grille :
                    // l'eau s'échappe
                    remaining -= 1.0;
                    continue;
                }
                double room = capacity[target] - result[target];
                if (room <= 0) {
                    continue;
                }
                double poured = Math.min(1.0, Math.min(remaining, room));
                result[target] += poured;
                remaining -= poured;
            }
        }
        return result;
    }
}
