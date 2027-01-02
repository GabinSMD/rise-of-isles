package fr.gabinsimond.waterline.mc.mixin;

import fr.gabinsimond.waterline.mc.client.dress.Dress;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Dit quand ce sont les bulles du coin qui se dessinent : leur encre noire ne se lirait pas sur nos cartes. */
@Mixin(ToastComponent.class)
abstract class MixinToastComponent {

    @Inject(method = "render", at = @At("HEAD"))
    private void waterline$toasts(CallbackInfo info) {
        Dress.toasting(true);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void waterline$rest(CallbackInfo info) {
        Dress.toasting(false);
    }
}
