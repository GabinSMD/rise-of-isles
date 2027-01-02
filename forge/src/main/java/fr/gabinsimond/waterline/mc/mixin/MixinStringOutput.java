package fr.gabinsimond.waterline.mc.mixin;

import fr.gabinsimond.waterline.mc.client.dress.Look;
import net.minecraft.network.chat.TextColor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** L'or, le rouge ou le gris d'un message deviennent ceux de nos cartes, où que le message ait été écrit. */
@Mixin(targets = "net.minecraft.client.gui.Font$StringRenderOutput")
abstract class MixinStringOutput {

    @Redirect(method = "accept", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/chat/TextColor;getValue()I"))
    private int waterline$colour(TextColor colour) {
        return Look.colour(colour.getValue());
    }
}
