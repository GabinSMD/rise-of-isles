package fr.gabinsimond.waterline.mc.mixin;

import fr.gabinsimond.waterline.mc.client.dress.Palette;
import net.minecraft.client.gui.components.AbstractSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Le curseur de défilement des listes, à nos couleurs. */
@Mixin(AbstractSelectionList.class)
abstract class MixinAbstractSelectionList {

    @ModifyConstant(method = "render", constant = @Constant(intValue = 0xFF808080))
    private int waterline$knobShade(int grey) {
        return Palette.edge();
    }

    @ModifyConstant(method = "render", constant = @Constant(intValue = 0xFFC0C0C0))
    private int waterline$knob(int grey) {
        return Palette.stone();
    }
}
