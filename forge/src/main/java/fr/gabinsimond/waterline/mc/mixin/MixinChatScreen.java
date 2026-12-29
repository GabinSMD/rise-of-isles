package fr.gabinsimond.waterline.mc.mixin;

import fr.gabinsimond.waterline.mc.client.dress.Dress;
import fr.gabinsimond.waterline.mc.client.dress.Palette;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

/** La ligne où l'on écrit, et les commandes proposées au-dessus. */
@Mixin(ChatScreen.class)
abstract class MixinChatScreen {

    @Redirect(method = "render", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V"))
    private void waterline$input(GuiGraphics graphics, int left, int top, int right, int bottom, int colour) {
        if (Dress.worn()) {
            Dress.chatInput(graphics, left, top, right, bottom);
        } else {
            graphics.fill(left, top, right, bottom, colour);
        }
    }

    @ModifyConstant(method = "init", constant = @Constant(intValue = 0xD0000000))
    private int waterline$suggestions(int black) {
        return Dress.worn() ? Palette.glass(0xF0, Palette.hollow()) : black;
    }
}
