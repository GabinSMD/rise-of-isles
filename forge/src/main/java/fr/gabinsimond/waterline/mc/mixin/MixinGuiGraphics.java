package fr.gabinsimond.waterline.mc.mixin;

import fr.gabinsimond.waterline.mc.client.dress.Dress;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Éclaircit l'encre grise des titres de coffre. Méthodes ajoutées par Forge, donc sans nom à traduire. */
@Mixin(GuiGraphics.class)
abstract class MixinGuiGraphics {

    @ModifyVariable(method = {
        "drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;FFIZ)I",
        "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;FFIZ)I"},
        at = @At("HEAD"), argsOnly = true, ordinal = 0, remap = false)
    private int waterline$ink(int colour) {
        return Dress.ink(colour);
    }
}
