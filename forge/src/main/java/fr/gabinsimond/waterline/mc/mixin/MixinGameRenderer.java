package fr.gabinsimond.waterline.mc.mixin;

import fr.gabinsimond.waterline.mc.client.dress.Look;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Dit quand c'est le monde qui se dessine, et non une interface. */
@Mixin(GameRenderer.class)
abstract class MixinGameRenderer {

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void waterline$world(CallbackInfo info) {
        Look.inWorld(true);
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void waterline$interfaces(CallbackInfo info) {
        Look.inWorld(false);
    }
}
