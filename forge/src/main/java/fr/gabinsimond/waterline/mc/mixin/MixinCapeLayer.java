package fr.gabinsimond.waterline.mc.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.gabinsimond.waterline.mc.client.season.Finery;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Un manteau de rang choisi par le joueur se porte à la place de sa cape Minecraft, pas à travers. */
@Mixin(CapeLayer.class)
abstract class MixinCapeLayer {

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V",
        at = @At("HEAD"), cancellable = true)
    private void waterline$cloaked(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                                   float swing, float amount, float partial, float age, float yaw, float pitch,
                                   CallbackInfo info) {
        if (Finery.cloaked(player)) {
            info.cancel();
        }
    }
}
