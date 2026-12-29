package fr.gabinsimond.waterline.mc.mixin;

import fr.gabinsimond.waterline.mc.client.dress.Look;
import net.minecraft.client.gui.Font;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Toutes les interfaces du jeu avec nos lettres, celles des autres mods aussi. */
@Mixin(Font.class)
abstract class MixinFont {

    @ModifyVariable(method = "getFontSet", at = @At("HEAD"), argsOnly = true)
    private ResourceLocation waterline$letters(ResourceLocation asked) {
        return Look.instead(asked);
    }
}
