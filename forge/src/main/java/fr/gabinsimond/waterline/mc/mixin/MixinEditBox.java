package fr.gabinsimond.waterline.mc.mixin;

import fr.gabinsimond.waterline.mc.client.dress.Dress;
import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Les champs de saisie : drap sombre, filet de laiton. */
@Mixin(EditBox.class)
abstract class MixinEditBox {

    @ModifyConstant(method = "renderWidget", constant = @Constant(intValue = 0xFFA0A0A0))
    private int waterline$edge(int grey) {
        return Dress.BRASS;
    }

    @ModifyConstant(method = "renderWidget", constant = @Constant(intValue = 0xFF000000))
    private int waterline$field(int black) {
        return Dress.DARK_CLOTH;
    }
}
