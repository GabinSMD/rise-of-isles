package fr.gabinsimond.waterline.mc.stow;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/** Ce qu'ont en commun les deux coffres : un couvercle levé tant que quelqu'un regarde dedans. */
abstract class StowEntity extends BlockEntity {

    /** Le bras d'un joueur, au carré. */
    private static final double REACH = 64;

    private final Set<Player> viewers = new HashSet<>();

    StowEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    abstract void use(ServerPlayer player);

    /** Vrai si ce joueur peut encore toucher le coffre, où que le navire l'ait emmené. */
    final boolean reaches(Player player) {
        return !isRemoved() && level != null && level.getBlockEntity(worldPosition) == this
            && VSGameUtilsKt.squaredDistanceBetweenInclShips(level, player.getX(), player.getEyeY(), player.getZ(),
                worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5) <= REACH;
    }

    void watch(Player player) {
        viewers.add(player);
        lid();
    }

    /** Un joueur parti sans fermer, ou un serveur arrêté coffre ouvert, ne doit pas le laisser bâiller. */
    void tick() {
        if (getBlockState().getValue(StowBlock.OPEN) || !viewers.isEmpty() || gapes()) {
            viewers.removeIf(one -> one.isRemoved() || !(one.containerMenu instanceof StowMenu menu) || menu.at() != this);
            lid();
        }
    }

    /** Vrai pour un coffre qu'on voit ouvert même sans personne devant. */
    boolean gapes() {
        return false;
    }

    private void lid() {
        boolean open = !viewers.isEmpty() || gapes();
        if (isRemoved() || !(level instanceof ServerLevel server) || getBlockState().getValue(StowBlock.OPEN) == open) {
            return;
        }
        server.setBlock(worldPosition, getBlockState().setValue(StowBlock.OPEN, open), Block.UPDATE_CLIENTS);
        server.playSound(null, worldPosition, open ? SoundEvents.CHEST_OPEN : SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS,
            0.5f, 0.85f);
    }
}
