package fr.gabinsimond.waterline.mc.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.gabinsimond.waterline.mc.client.season.Finery;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sous une tenue de rang, l'armure ne se dessine pas : la tenue en prend la couleur. */
@Mixin(HumanoidArmorLayer.class)
abstract class MixinHumanoidArmorLayer {

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
        at = @At("HEAD"), cancellable = true)
    private void waterline$dressed(PoseStack pose, MultiBufferSource buffers, int light, LivingEntity one, float swing,
                                   float amount, float partial, float age, float yaw, float pitch, CallbackInfo info) {
        if (Finery.dressed(one)) {
            info.cancel();
        }
    }
}
