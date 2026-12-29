package fr.gabinsimond.waterline.mc.mixin;

import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import fr.gabinsimond.waterline.mc.client.sail.Sails;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Prévient le dessin des voiles, chez le joueur seulement. Le terrain et les navires passent tous par ici. */
@Mixin(LevelChunk.class)
abstract class MixinClientLevelChunk {

    @Shadow
    public abstract Level getLevel();

    @Inject(method = "replaceWithPacketData", at = @At("RETURN"))
    private void waterline$arrived(FriendlyByteBuf buf, CompoundTag tag,
                                   Consumer<ClientboundLevelChunkPacketData.BlockEntityTagOutput> output,
                                   CallbackInfo info) {
        Sails.changed((LevelChunk) (Object) this);
    }

    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void waterline$changed(BlockPos pos, BlockState state, boolean moving,
                                   CallbackInfoReturnable<BlockState> info) {
        BlockState before = info.getReturnValue();
        if (before != null && getLevel().isClientSide
                && (state.is(WaterlineBlocks.SAIL.get()) || before.is(WaterlineBlocks.SAIL.get()))) {
            Sails.changed((LevelChunk) (Object) this);
        }
    }
}
