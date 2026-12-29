package fr.gabinsimond.waterline.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Sépare l'air intérieur de l'air extérieur par fermeture morphologique de la coque.
 *
 * <p>Le problème : si « étanche » signifiait « inatteignable depuis la mer », un seul trou de
 * boulet ferait disparaître le compartiment et le navire perdrait d'un coup toute la
 * flottabilité de sa cale. C'est exactement le défaut du système de poches d'air de VS2.
 *
 * <p>La solution tient en deux temps. On dilate la coque de {@code sealRadius}, ce qui bouche
 * toute ouverture plus étroite que {@code 2 * sealRadius}, et on remplit la mer sur cette
 * coque épaissie : c'est le <em>noyau de mer</em>. Une ouverture étroite l'arrête net, une
 * ouverture large le laisse passer. Puis chaque poche d'air que le noyau n'occupe pas est
 * jugée sur la <em>largeur de son ouverture</em> : le nombre de cellules du noyau qui la
 * touchent. Sous {@code (2·sealRadius + 1)²} c'est une voie d'eau et la poche reste un
 * compartiment ; au-delà, c'est une vraie ouverture et l'espace cesse d'exister.
 *
 * <p>Ce second temps remplace l'érosion en retour de la spec §5.1, qui ne rendait que
 * {@code sealRadius} couches à la mer : derrière une écoutille de 3×3, les coins de la pièce
 * restaient classés « intérieurs » et le navire conservait une flottabilité fantôme. Juger la
 * poche entière sur la largeur de son ouverture donne le contrat annoncé — 1×1, 1×N et 2×2
 * sont des brèches, 3×3 est une porte — quelle que soit la taille de la pièce derrière.
 *
 * <p>La même règle traite la peau d'air qui enveloppe la coque : son ouverture sur le large
 * est immense, elle est donc extérieure sans qu'aucun cas particulier soit écrit.
 *
 * <p>Corollaire voulu : le voxel d'ouverture lui-même reste intérieur. Il porte la brèche,
 * ce qui donne à {@code Breach} une ancre stable sur le bloc détruit et fait de deux trous
 * distincts deux brèches distinctes.
 *
 * <p>Limite connue : le critère porte sur la surface d'ouverture <em>cumulée</em> d'une poche.
 * Un compartiment criblé de plus de {@code (2·sealRadius + 1)²} m² de trous est donc traité
 * comme ouvert plutôt que comme criblé de brèches — ce qui reste un comportement de jeu
 * défendable à ce niveau de dégâts.
 */
public final class VoxelClassifier {

    private VoxelClassifier() {}

    public static Classification classify(HullGrid grid, int sealRadius) {
        return classify(grid, sealRadius, new int[0]);
    }

    /**
     * @param wounds cellules d'où un coup a arraché un bloc. Ce sont des voies d'eau, si nombreuses soient-elles, et
     *               jamais des portes : sans cela, neuf boulets dans une cale la faisaient disparaître d'un coup, avec
     *               tout ce qu'elle portait, et le navire tombait au fond sans se remplir.
     */
    public static Classification classify(HullGrid grid, int sealRadius, int[] wounds) {
        int n = grid.volume();

        boolean[] solid = new boolean[n];
        for (int i = 0; i < n; i++) {
            solid[i] = grid.isSolid(i);
        }
        boolean[] wounded = new boolean[n];
        for (int cell : wounds) {
            wounded[cell] = !solid[cell];
        }
        for (int cell : wounds) {
            solid[cell] = true;
        }

        // 1. Dilatation : les ouvertures étroites se bouchent
        boolean[] closed = Morphology.dilate(grid, solid, sealRadius);

        // 2. Noyau de mer : remplissage depuis le bord de la grille, à travers le non-bouché
        boolean[] passable = new boolean[n];
        for (int i = 0; i < n; i++) {
            passable[i] = !closed[i];
        }
        boolean[] sea = Morphology.floodFill(grid, borderCells(grid), passable);

        // 3. Chaque poche d'air hors du noyau est jugée sur la largeur de son ouverture
        int openingLimit = (2 * sealRadius + 1) * (2 * sealRadius + 1);
        VoxelClass[] classes = new VoxelClass[n];
        for (int i = 0; i < n; i++) {
            if (solid[i]) {
                classes[i] = VoxelClass.SOLID;
            } else if (sea[i]) {
                classes[i] = VoxelClass.EXTERIOR;
            } else {
                classes[i] = null; // à trancher poche par poche
            }
        }

        boolean[] visited = new boolean[n];
        boolean[] countedThroat = new boolean[n];
        for (int start = 0; start < n; start++) {
            if (classes[start] != null || visited[start]) {
                continue;
            }
            List<Integer> pocket = new ArrayList<>();
            int throat = collectPocket(grid, classes, sea, visited, countedThroat, start, pocket);
            VoxelClass verdict = throat >= openingLimit ? VoxelClass.EXTERIOR : VoxelClass.INTERIOR;
            for (int cell : pocket) {
                classes[cell] = verdict;
            }
        }

        // 4. Les blessures qui donnent dans une cale en font partie ; les autres sont dehors
        openWounds(grid, classes, wounded);

        // 5. Brèches : cellules intérieures qui touchent la mer
        boolean[] breach = new boolean[n];
        for (int i = 0; i < n; i++) {
            if (classes[i] != VoxelClass.INTERIOR) {
                continue;
            }
            int x = grid.xOf(i);
            int y = grid.yOf(i);
            int z = grid.zOf(i);
            for (int d = 0; d < Morphology.neighbourCount(); d++) {
                int ni = grid.index(x + Morphology.dx(d), y + Morphology.dy(d), z + Morphology.dz(d));
                if (ni >= 0 && classes[ni] == VoxelClass.EXTERIOR) {
                    breach[i] = true;
                    break;
                }
            }
        }

        return new Classification(classes, breach);
    }

    private static void openWounds(HullGrid grid, VoxelClass[] classes, boolean[] wounded) {
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        for (int i = 0; i < wounded.length; i++) {
            if (wounded[i]) {
                classes[i] = VoxelClass.EXTERIOR;
                for (int d = 0; d < Morphology.neighbourCount(); d++) {
                    int ni = grid.index(grid.xOf(i) + Morphology.dx(d), grid.yOf(i) + Morphology.dy(d),
                        grid.zOf(i) + Morphology.dz(d));
                    if (ni >= 0 && classes[ni] == VoxelClass.INTERIOR) {
                        queue.add(i);
                        break;
                    }
                }
            }
        }
        while (!queue.isEmpty()) {
            int i = queue.poll();
            if (!wounded[i]) {
                continue; // déjà vue
            }
            wounded[i] = false;
            classes[i] = VoxelClass.INTERIOR;
            for (int d = 0; d < Morphology.neighbourCount(); d++) {
                int ni = grid.index(grid.xOf(i) + Morphology.dx(d), grid.yOf(i) + Morphology.dy(d),
                    grid.zOf(i) + Morphology.dz(d));
                if (ni >= 0 && wounded[ni]) {
                    queue.add(ni);
                }
            }
        }
    }

    /**
     * Parcourt la poche d'air connexe partant de {@code start} et renvoie la surface de son
     * ouverture : le nombre de cellules distinctes du noyau de mer qui la touchent.
     *
     * <p>{@code countedThroat} est partagé entre les poches uniquement pour éviter de compter
     * deux fois la même cellule de mer <em>au sein d'une poche</em> ; il est remis à zéro sur
     * les cellules comptées avant de rendre la main.
     */
    private static int collectPocket(HullGrid grid, VoxelClass[] classes, boolean[] sea,
                                     boolean[] visited, boolean[] countedThroat,
                                     int start, List<Integer> pocket) {
        List<Integer> throatCells = new ArrayList<>();
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        queue.add(start);
        visited[start] = true;

        while (!queue.isEmpty()) {
            int i = queue.poll();
            pocket.add(i);
            int x = grid.xOf(i);
            int y = grid.yOf(i);
            int z = grid.zOf(i);
            for (int d = 0; d < Morphology.neighbourCount(); d++) {
                int ni = grid.index(x + Morphology.dx(d), y + Morphology.dy(d), z + Morphology.dz(d));
                if (ni < 0) {
                    continue;
                }
                if (sea[ni]) {
                    if (!countedThroat[ni]) {
                        countedThroat[ni] = true;
                        throatCells.add(ni);
                    }
                } else if (classes[ni] == null && !visited[ni]) {
                    visited[ni] = true;
                    queue.add(ni);
                }
            }
        }

        for (int cell : throatCells) {
            countedThroat[cell] = false;
        }
        return throatCells.size();
    }

    private static boolean[] borderCells(HullGrid grid) {
        boolean[] seeds = new boolean[grid.volume()];
        int x0 = grid.originX();
        int y0 = grid.originY();
        int z0 = grid.originZ();
        int x1 = x0 + grid.sizeX() - 1;
        int y1 = y0 + grid.sizeY() - 1;
        int z1 = z0 + grid.sizeZ() - 1;
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    if (x == x0 || x == x1 || y == y0 || y == y1 || z == z0 || z == z1) {
                        seeds[grid.index(x, y, z)] = true;
                    }
                }
            }
        }
        return seeds;
    }
}
