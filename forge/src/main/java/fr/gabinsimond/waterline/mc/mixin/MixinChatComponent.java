package fr.gabinsimond.waterline.mc.mixin;

import fr.gabinsimond.waterline.mc.client.dress.Dress;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Le fond de la discussion, à la couleur du bord, qui s'efface vers la droite. */
@Mixin(ChatComponent.class)
abstract class MixinChatComponent {

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void waterline$hush(GuiGraphics graphics, int ticks, int mouseX, int mouseY, CallbackInfo info) {
        if (Dress.hushed()) {
            info.cancel();
        }
    }

    @Redirect(method = "render", at = @At(value = "INVOKE", ordinal = 0,
        target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V"))
    private void waterline$line(GuiGraphics graphics, int left, int top, int right, int bottom, int colour) {
        if (Dress.worn()) {
            Dress.chatLine(graphics, left, top, right, bottom, colour >>> 24);
        } else {
            graphics.fill(left, top, right, bottom, colour);
        }
    }

    @Redirect(method = "render", at = @At(value = "INVOKE", ordinal = 1,
        target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V"))
    private void waterline$mark(GuiGraphics graphics, int left, int top, int right, int bottom, int colour) {
        graphics.fill(left, top, right, bottom, Dress.chatMark(colour));
    }
}
