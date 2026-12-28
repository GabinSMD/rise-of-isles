package fr.gabinsimond.waterline.mc.mixin;

import fr.gabinsimond.waterline.mc.client.dress.Dress;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Écrit le nom des boutons à l'encre : le blanc du jeu se lit mal sur du bois clair. */
@Mixin(AbstractButton.class)
abstract class MixinAbstractButton {

    @Inject(method = "renderString", at = @At("HEAD"), cancellable = true)
    private void waterline$ink(GuiGraphics graphics, Font font, int colour, CallbackInfo info) {
        if (Dress.worn()) {
            Dress.label(graphics, font, (AbstractButton) (Object) this, colour);
            info.cancel();
        }
    }
}
