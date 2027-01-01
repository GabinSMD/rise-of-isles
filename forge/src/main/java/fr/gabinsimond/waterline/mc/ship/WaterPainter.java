package fr.gabinsimond.waterline.mc.ship;

import fr.gabinsimond.waterline.core.Compartment;
import fr.gabinsimond.waterline.core.HullGrid;
import fr.gabinsimond.waterline.core.PaintPlan;
import fr.gabinsimond.waterline.core.Plane;
import fr.gabinsimond.waterline.core.WaterSurface;
import fr.gabinsimond.waterline.mc.fluid.WaterlineFluids;
import java.util.List;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Peint l'eau embarquée en blocs réels, et n'écrit que ce qui change.
 *
 * <p><strong>Thread serveur uniquement.</strong> C'est la contrainte §8.2 de la spec : le thread
 * physique n'a pas le droit de toucher au monde, et ce peintre y touche à chaque pose.
 *
 * <p>L'état retenu est un <strong>unique ensemble de coordonnées navire</strong>, pas une liste
 * par compartiment. Le rang d'un compartiment naît d'un flood-fill et ne survit pas à un
 * recalcul : s'y fier ferait attribuer l'eau d'une cale à sa voisine dès qu'une cloison bouge.
 *
 * <p>Deux règles gouvernent l'écriture, et elles protègent les affaires du joueur.
 *
 * <p><b>On ne remplit que de l'air.</b> Un coffre, une échelle ou une machine dans une cale qui
 * se noie doit survivre. Le voxel reste sec à l'écran — l'eau, elle, compte quand même dans la
 * simulation, puisque {@code naval-core} raisonne sur la géométrie et non sur ce qui est affiché.
 *
 * <p><b>On ne retire que notre propre fluide.</b> Effacer un bloc qu'on n'a pas posé serait
 * impardonnable, et c'est le genre de faute qu'on ne découvre qu'après avoir détruit la
 * cargaison de quelqu'un.
 */
public final class WaterPainter {

    /**
     * Cellules où l'on a déjà posé de l'eau — un <em>indice</em>, jamais une vérité.
     *
     * <p>Elle sert uniquement à retrouver les cellules sorties des compartiments depuis le
     * dernier passage : une cloison réparée, une cale redécoupée. Ce qui décide, à chaque
     * passage, c'est ce que le monde répond.
     */
    private long[] remembered = new long[0];

    /**
     * Vrai pendant que le peintre écrit dans le monde.
     *
     * <p>Le mixin qui surveille les blocs marque la coque « sale » à chaque modification, ce qui
     * déclenche un rebalayage. Les blocs d'eau de cale en sont : le peintre réveillait donc le
     * balayeur, qui republiait une géométrie, qui faisait repeindre — une boucle qui tournait
     * une fois par seconde, indéfiniment, et faisait grimper le numéro de génération sans que
     * rien n'ait changé dans la coque.
     *
     * <p>Un drapeau simple suffit : peinture et balayage vivent tous deux sur le thread serveur,
     * et l'appel au mixin est synchrone dans {@code setBlock}. De l'eau n'a de toute façon
     * jamais changé la géométrie d'une coque.
     */
    private static boolean painting;

    public static boolean isPainting() {
        return painting;
    }

    /** Dernier passage résumé, pour {@code /naval debug}. */
    private volatile String trace = "jamais appelé";

    public String trace() {
        return trace;
    }

    /** Les cellules mouillées qu'un autre bloc occupe, après le dernier passage. */
    private long[] taken = new long[0];

    /** Combien de blocs d'eau pèsent sur le navire, d'une tonne chacun. */
    public int painted() {
        return remembered.length;
    }

    /** Dit à la coque le poids que ces blocs-là ne portent pas. */
    public void unseen(NavalDamageAttachment hull) {
        double x = 0;
        double y = 0;
        double z = 0;
        for (long cell : taken) {
            x += PaintPlan.unpackX(cell) + 0.5;
            y += PaintPlan.unpackY(cell) + 0.5;
            z += PaintPlan.unpackZ(cell) + 0.5;
        }
        int n = Math.max(1, taken.length);
        hull.acceptUnseen(taken.length, x / n, y / n, z / n);
    }

    public void paint(ServerLevel level, HullModel model, Plane sea, double[] water) {
        List<Compartment> comps = model.compartments();
        HullGrid grid = model.grid();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        TreeSet<Long> wanted = new TreeSet<>();
        TreeSet<Long> candidates = new TreeSet<>();
        for (int i = 0; i < comps.size(); i++) {
            double volume = i < water.length ? water[i] : 0.0;
            WaterSurface.Result surface = WaterSurface.solve(grid, comps.get(i), sea, volume);
            for (int cell : surface.wetVoxels()) {
                wanted.add(PaintPlan.pack(grid.xOf(cell), grid.yOf(cell), grid.zOf(cell)));
            }
            for (int cell : comps.get(i).voxels()) {
                candidates.add(PaintPlan.pack(grid.xOf(cell), grid.yOf(cell), grid.zOf(cell)));
            }
        }
        for (long cell : remembered) {
            candidates.add(cell); // cellule peut-être sortie des compartiments : à vérifier quand même
        }

        // L'état de départ se lit dans le monde, il ne se déduit pas d'une mémoire.
        //
        // Un peintre qui se fie à la sienne oublie tout au redémarrage du serveur, alors que
        // les blocs, eux, sont toujours là : il ne les reconnaît plus, donc ne les efface
        // jamais, et une cale vidée resterait pleine à l'écran pour toujours. Relire coûte un
        // getBlockState par cellule toutes les dix ticks — le prix d'une certitude.
        TreeSet<Long> have = new TreeSet<>();
        for (long cell : candidates) {
            cursor.set(PaintPlan.unpackX(cell), PaintPlan.unpackY(cell), PaintPlan.unpackZ(cell));
            if (isOurs(ShipBlocks.at(level, cursor))) {
                have.add(cell);
            }
        }

        PaintPlan plan = PaintPlan.between(
            wanted.stream().mapToLong(Long::longValue).toArray(),
            have.stream().mapToLong(Long::longValue).toArray());
        if (plan.isEmpty()) {
            taken = new long[0];
            remembered = have.stream().mapToLong(Long::longValue).toArray();
            trace = String.format("rien à faire (%d voulue(s), %d dans le monde)",
                wanted.size(), have.size());
            return;
        }

        TreeSet<Long> now = new TreeSet<>(have);
        int placed = 0;
        String blocked = null;

        // Le drapeau tient le temps de l'écriture, et rien de plus : il coupe la boucle
        // peinture → mixin → balayage → peinture, sans jamais masquer un vrai changement.
        painting = true;
        try {
        for (long cell : plan.toFill()) {
            cursor.set(PaintPlan.unpackX(cell), PaintPlan.unpackY(cell), PaintPlan.unpackZ(cell));
            BlockState existing = level.getBlockState(cursor);
            if (existing.isAir()) {
                boolean accepted = level.setBlock(cursor,
                    WaterlineFluids.BLOCK.get().defaultBlockState(), Block.UPDATE_ALL);
                // Relecture immédiate : une pose acceptée qui ne se relit pas est une pose
                // annulée par quelqu'un d'autre, et c'est une panne toute différente d'un refus.
                boolean readBack = level.getBlockState(cursor).is(WaterlineFluids.BLOCK.get());
                if (accepted && readBack) {
                    placed++;
                    now.add(cell);
                } else if (blocked == null) {
                    blocked = "pose " + (accepted ? "acceptée" : "refusée")
                        + ", relecture " + (readBack ? "bonne" : "vide")
                        + " en " + cursor.getX() + "," + cursor.getY() + "," + cursor.getZ();
                }
            } else if (blocked == null) {
                blocked = existing.getBlock().getName().getString()
                    + " en " + cursor.getX() + "," + cursor.getY() + "," + cursor.getZ();
            }
        }

        for (long cell : plan.toClear()) {
            cursor.set(PaintPlan.unpackX(cell), PaintPlan.unpackY(cell), PaintPlan.unpackZ(cell));
            if (isOurs(ShipBlocks.at(level, cursor))) {
                level.setBlock(cursor, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
            now.remove(cell);
        }

        } finally {
            painting = false;
        }

        taken = wanted.stream().filter(cell -> !now.contains(cell)).mapToLong(Long::longValue).toArray();
        remembered = now.stream().mapToLong(Long::longValue).toArray();
        trace = String.format("%d voulue(s), %d dans le monde, %d à poser, %d posée(s), "
                + "%d à retirer%s",
            wanted.size(), have.size(), plan.toFill().length, placed, plan.toClear().length,
            blocked == null ? "" : " — bloqué par " + blocked);
    }

    private boolean isOurs(BlockState state) {
        return state.is(WaterlineFluids.BLOCK.get());
    }
}
