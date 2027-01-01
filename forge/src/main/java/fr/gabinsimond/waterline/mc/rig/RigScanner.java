package fr.gabinsimond.waterline.mc.rig;

import fr.gabinsimond.waterline.core.Bow;
import fr.gabinsimond.waterline.core.Rig;
import fr.gabinsimond.waterline.core.SailPanel;
import fr.gabinsimond.waterline.mc.block.HelmBlock;
import fr.gabinsimond.waterline.mc.block.SailBlock;
import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import fr.gabinsimond.waterline.mc.port.CrateBlock;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import fr.gabinsimond.waterline.mc.ship.ShipBlocks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/**
 * Construit l'instantané du gréement en lisant les blocs du navire.
 *
 * <p><strong>Thread serveur uniquement.</strong> Il lit le monde, ce que {@code physTick} n'a
 * pas le droit de faire.
 *
 * <p>Une toile ne compte que si elle pend à une vergue, au plus huit blocs au-dessus d'elle.
 * Une voile qui ne pend à rien est de la décoration, et le joueur qui en couvre sa coque
 * n'obtient rien — ce qui est le comportement voulu.
 *
 * <p>Deux parcours plutôt qu'un, sciemment. Le balayage de coque produit un instantané destiné
 * au thread worker, avec sa propre durée de vie ; y greffer le gréement mêlerait deux cycles et
 * deux threads pour économiser un parcours d'AABB. Si les mesures montrent que ce parcours
 * coûte, la fusion est la première optimisation à faire — pas avant.
 */
public final class RigScanner {

    private RigScanner() {}

    /** Hauteur maximale d'une chute de toile sous sa vergue. */
    private static final int MAX_DROP = 8;

    public static Rig scan(ServerLevel level, LoadedServerShip ship, long generation) {
        AABBic box = ship.getShipAABB();
        if (box == null) {
            return Rig.BARE; // navire aux chunks froids : rien de lisible, et rien à inventer
        }

        List<SailPanel> panels = new ArrayList<>();
        Bow bow = null;
        int crates = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int y = box.minY(); y <= box.maxY(); y++) {
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    cursor.set(x, y, z);
                    BlockState state = ShipBlocks.at(level, cursor);

                    if (state.is(WaterlineBlocks.SAIL.get())) {
                        if (hangsFromAYard(level, cursor)) {
                            panels.add(new SailPanel(
                                1.0,
                                state.getValue(SailBlock.INTEGRITY) / 4.0,
                                SailPanel.CANVAS,
                                state.getValue(SailBlock.HOISTED)));
                        }
                    } else if (state.is(BlockTags.WOOL) && hangsFromAYard(level, cursor)) {
                        // Voile de fortune : pas d'état à porter, donc toujours déployée.
                        panels.add(new SailPanel(1.0, 1.0, SailPanel.WOOL, true));
                    } else if (state.is(PortRegistry.CRATE.get())) {
                        crates++;
                    } else if (bow == null && state.is(WaterlineBlocks.HELM.get())) {
                        Direction ahead = HelmBlock.ahead(state);
                        bow = new Bow(ahead.getStepX(), ahead.getStepZ());
                    }
                }
            }
        }
        return Rig.of(panels, generation, bow == null ? Bow.NORTH : bow, crates * CrateBlock.WEIGHT);
    }

    private static boolean hangsFromAYard(ServerLevel level, BlockPos sail) {
        BlockPos.MutableBlockPos above = new BlockPos.MutableBlockPos();
        for (int up = 1; up <= MAX_DROP; up++) {
            above.set(sail.getX(), sail.getY() + up, sail.getZ());
            BlockState state = ShipBlocks.at(level, above);
            if (state.is(WaterlineBlocks.YARD.get())) {
                return true;
            }
            if (!state.is(WaterlineBlocks.SAIL.get()) && !state.is(BlockTags.WOOL)) {
                return false; // la chute est interrompue par autre chose que de la toile
            }
        }
        return false;
    }
}
