package fr.gabinsimond.waterline.mc.mixin;

import fr.gabinsimond.waterline.mc.client.dress.Dress;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.social.SocialInteractionsScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Le titre de l'écran des joueurs, comme sur nos écrans. */
@Mixin(SocialInteractionsScreen.class)
abstract class MixinSocialInteractionsScreen {

    @Redirect(method = "render", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)I"))
    private int waterline$title(GuiGraphics graphics, Font font, Component label, int x, int y, int colour) {
        if (Dress.worn()) {
            Dress.sailorsTitle(graphics, x, y);
            return x;
        }
        return graphics.drawString(font, label, x, y, colour);
    }
}
