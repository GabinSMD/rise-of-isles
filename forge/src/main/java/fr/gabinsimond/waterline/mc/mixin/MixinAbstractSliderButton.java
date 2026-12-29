package fr.gabinsimond.waterline.mc.mixin;

import fr.gabinsimond.waterline.mc.client.dress.Dress;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Les réglettes : la même forme que les boutons, remplies jusqu'à la valeur choisie. */
@Mixin(AbstractSliderButton.class)
abstract class MixinAbstractSliderButton {

    @Shadow protected double value;

    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void waterline$gauge(GuiGraphics graphics, int mouseX, int mouseY, float partial, CallbackInfo info) {
        if (Dress.worn()) {
            Dress.slider(graphics, (AbstractSliderButton) (Object) this, value);
            info.cancel();
        }
    }
}
