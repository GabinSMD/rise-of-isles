package fr.gabinsimond.waterline.mc.mixin;

import fr.gabinsimond.waterline.mc.client.dress.Palette;
import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Les champs de saisie : creux sombre, filet discret. */
@Mixin(EditBox.class)
abstract class MixinEditBox {

    @ModifyConstant(method = "renderWidget", constant = @Constant(intValue = 0xFFA0A0A0))
    private int waterline$edge(int grey) {
        return Palette.rim();
    }

    @ModifyConstant(method = "renderWidget", constant = @Constant(intValue = 0xFF000000))
    private int waterline$field(int black) {
        return Palette.hollow();
    }

    @ModifyConstant(method = "renderWidget", constant = @Constant(intValue = -1, ordinal = 0))
    private int waterline$chosen(int white) {
        return Palette.mist();
    }
}
