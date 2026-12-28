package fr.gabinsimond.waterline.mc.mixin;

import fr.gabinsimond.waterline.mc.NavalTicker;
import fr.gabinsimond.waterline.mc.isle.IsleJournal;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Intercepte toute modification de bloc pour armer le recalcul de coque et tenir le journal des îles.
 *
 * <p>C'est le seul endroit du projet qui sorte du Java ordinaire, et c'est justifié : un
 * boulet, une explosion, un piston, une commande et un joueur à la pioche passent tous par
 * {@code setBlockState}, alors qu'aucun événement Forge ne les couvre tous. VS2 procède
 * exactement de la même façon.
 *
 * <p>Le mixin ne fait rien d'autre que prévenir. Tout le coût réel est différé au tick
 * serveur, puis au thread worker.
 */
@Mixin(LevelChunk.class)
public abstract class MixinLevelChunk {

    @Shadow
    public abstract Level getLevel();

    /** Avant, car après le bloc a rendu son contenu : un coffre ne se note que plein. */
    @Inject(method = "setBlockState", at = @At("HEAD"))
    private void waterline$noteIsleChange(BlockPos pos, BlockState state, boolean isMoving,
                                          CallbackInfoReturnable<BlockState> cir) {
        if (getLevel() instanceof ServerLevel serverLevel) {
            IsleJournal.beforeChange(serverLevel, pos, state);
        }
    }

    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void waterline$markHullDirty(BlockPos pos, BlockState state, boolean isMoving,
                                         CallbackInfoReturnable<BlockState> cir) {
        BlockState previous = cir.getReturnValue();
        if (previous == null || previous == state) {
            return; // rien n'a changé : ne pas armer pour rien
        }
        if (getLevel() instanceof ServerLevel serverLevel) {
            NavalTicker.markDirty(serverLevel, pos);
        }
    }
}
