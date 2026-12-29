package fr.gabinsimond.waterline.mc.gunnery;

import fr.gabinsimond.waterline.core.gunnery.LoadingCycle;
import fr.gabinsimond.waterline.core.gunnery.LoadingCycle.Stage;
import fr.gabinsimond.waterline.core.gunnery.Munition;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Où en est le service de la pièce. Le client en a une copie, pour l'afficher au canonnier. */
public class CannonBlockEntity extends BlockEntity {

    private LoadingCycle cycle = LoadingCycle.ready();

    public CannonBlockEntity(BlockPos pos, BlockState state) {
        super(GunneryRegistry.CANNON_ENTITY.get(), pos, state);
    }

    public LoadingCycle cycle() {
        return cycle;
    }

    public void advance(LoadingCycle next) {
        cycle = next;
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(),
                Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putString("etape", cycle.stage().name());
        tag.putInt("gargousses", cycle.charges());
        tag.putLong("pret", cycle.readyAtTick());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        Stage stage = Stage.CLEAN;
        for (Stage one : Stage.values()) {
            if (one.name().equals(tag.getString("etape"))) {
                stage = one;
            }
        }
        cycle = new LoadingCycle(stage, tag.getInt("gargousses"),
            stage == Stage.LOADED ? Munition.SOLID : null, tag.getLong("pret"));
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
