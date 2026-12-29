package fr.gabinsimond.waterline.mc.mixin;

import fr.gabinsimond.waterline.mc.client.dress.Palette;
import net.minecraft.client.gui.components.CommandSuggestions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** La commande choisie dans la liste : notre or au lieu du jaune vif. */
@Mixin(CommandSuggestions.SuggestionsList.class)
abstract class MixinSuggestionsList {

    @ModifyConstant(method = "render", constant = @Constant(intValue = -256))
    private int waterline$chosen(int yellow) {
        return Palette.GOLD;
    }
}
