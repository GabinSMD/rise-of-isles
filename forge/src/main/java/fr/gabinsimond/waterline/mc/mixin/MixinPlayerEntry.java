package fr.gabinsimond.waterline.mc.mixin;

import fr.gabinsimond.waterline.mc.client.dress.Dress;
import net.minecraft.client.gui.screens.social.PlayerEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Le fond de chaque joueur dans l'écran des joueurs. */
@Mixin(PlayerEntry.class)
abstract class MixinPlayerEntry {

    @ModifyArg(method = "render", index = 4, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V"))
    private int waterline$ground(int colour) {
        return Dress.sailorGround(colour);
    }
}
