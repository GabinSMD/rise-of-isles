package fr.gabinsimond.waterline.mc.rig;

import fr.gabinsimond.waterline.core.Berthing;
import fr.gabinsimond.waterline.mc.fluid.WaterlineFluids;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.assembly.ShipAssembler;

/**
 * Déplace les blocs d'un navire à leur place dans le monde, puis efface le navire.
 *
 * <p>On ne remplace que de l'air, de l'eau ou de l'herbe, et on vérifie <strong>avant de
 * commencer</strong> que toute la place est libre. Reposer une coque sur la maison d'un joueur
 * serait une destruction silencieuse ; une remise au monde interrompue à mi-parcours serait pire
 * encore, puisqu'elle laisserait le navire à moitié dans chaque monde. En cas de collision on
 * renonce, et rien n'a bougé.
 */
public final class WorldRestorer {

    private WorldRestorer() {}

    /**
     * Pose et retrait silencieux : sans mise à jour des voisins, une torche ne se décroche pas
     * parce que son mur part avant elle.
     */
    private static final int QUIET =
        Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    /** @param contents données du bloc (coffre, four, panneau…), ou {@code null} */
    private record Move(BlockPos from, BlockPos to, BlockState state, CompoundTag contents) {}

    public static boolean restore(ServerLevel level, LoadedServerShip ship, Berthing berth) {
        AABBic box = ship.getShipAABB();
        if (box == null) {
            return false;
        }
        Rotation rotation = Rotation.values()[berth.quarterTurns()];

        List<Move> moves = new ArrayList<>();
        List<BlockPos> bilge = new ArrayList<>();
        for (BlockPos cursor : BlockPos.betweenClosed(
                box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            BlockState state = level.getBlockState(cursor);
            if (state.isAir()) {
                continue;
            }
            BlockPos from = cursor.immutable();
            if (state.is(WaterlineFluids.BLOCK.get())) {
                bilge.add(from); // l'eau de cale n'existe que dans un navire
                continue;
            }
            Berthing.Cell cell = berth.toWorld(from.getX(), from.getY(), from.getZ());
            BlockPos to = new BlockPos(cell.x(), cell.y(), cell.z());
            if (level.isOutsideBuildHeight(to) || !level.getBlockState(to).canBeReplaced()) {
                return false; // la place est prise : on renonce sans rien casser
            }
            BlockEntity holder = level.getBlockEntity(from);
            moves.add(new Move(from, to, state.rotate(level, from, rotation),
                holder == null ? null : holder.saveWithoutMetadata()));
        }

        for (Move move : moves) {
            level.setBlock(move.to(), move.state(), QUIET);
            BlockEntity holder = move.contents() == null ? null : level.getBlockEntity(move.to());
            if (holder != null) {
                holder.load(move.contents());
                holder.setChanged();
            }
        }
        for (Move move : moves) {
            // D'abord le contenu, ensuite le bloc : un coffre retiré plein le répandrait, et les
            // objets existeraient alors deux fois.
            level.removeBlockEntity(move.from());
            level.setBlock(move.from(), Blocks.AIR.defaultBlockState(), QUIET);
        }
        for (BlockPos pos : bilge) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIET);
        }
        for (Move move : moves) {
            level.sendBlockUpdated(move.to(), Blocks.AIR.defaultBlockState(), move.state(),
                Block.UPDATE_CLIENTS);
            level.blockUpdated(move.to(), move.state().getBlock());
        }
        ShipAssembler.INSTANCE.deleteShip(level, ship, false, true);
        return true;
    }
}
