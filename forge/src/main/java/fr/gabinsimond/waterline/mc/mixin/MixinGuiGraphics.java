package fr.gabinsimond.waterline.mc.mixin;

import fr.gabinsimond.waterline.mc.client.dress.Dress;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Éclaircit l'encre grise des titres de coffre, et écrit les titres des écrans du jeu comme les nôtres. */
@Mixin(GuiGraphics.class)
abstract class MixinGuiGraphics {

    /** Méthodes ajoutées par Forge, donc sans nom à traduire. */
    @ModifyVariable(method = {
        "drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;FFIZ)I",
        "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;FFIZ)I"},
        at = @At("HEAD"), argsOnly = true, ordinal = 0, remap = false)
    private int waterline$ink(int colour) {
        return Dress.ink(colour);
    }

    @Inject(method = "drawCenteredString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V",
        at = @At("HEAD"), cancellable = true)
    private void waterline$title(Font font, Component text, int middle, int y, int colour, CallbackInfo info) {
        if (Dress.title((GuiGraphics) (Object) this, text, middle, y)) {
            info.cancel();
        }
    }
}
