package fr.gabinsimond.waterline.mc.mixin;

import fr.gabinsimond.waterline.mc.client.dress.Dress;
import fr.gabinsimond.waterline.mc.client.dress.Palette;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Les listes du jeu : le monde derrière au lieu du mur de terre, le curseur et le choix à nos couleurs. */
@Mixin(AbstractSelectionList.class)
abstract class MixinAbstractSelectionList {

    @Shadow protected int y0;

    /** Les deux premiers noirs sont des ombres au bord ; le troisième est la rainure du curseur. */
    @ModifyConstant(method = "render", constant = @Constant(intValue = 0xFF000000, ordinal = 2))
    private int waterline$groove(int black) {
        return Palette.glass(0x60, Palette.hollow());
    }

    @ModifyConstant(method = "render", constant = @Constant(intValue = 0xFF808080))
    private int waterline$knobShade(int grey) {
        return Palette.edge();
    }

    @ModifyConstant(method = "render", constant = @Constant(intValue = 0xFFC0C0C0))
    private int waterline$knob(int grey) {
        return Palette.stone();
    }

    @Redirect(method = "render", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIFFIIII)V"))
    private void waterline$ground(GuiGraphics graphics, ResourceLocation dirt, int x, int y, float u, float v,
                                  int width, int height, int sheetWidth, int sheetHeight) {
        if (Dress.worn()) {
            Dress.listGround(graphics, x, y, width, height, y != y0);
        } else {
            graphics.blit(dirt, x, y, u, v, width, height, sheetWidth, sheetHeight);
        }
    }

    @ModifyVariable(method = "renderSelection", at = @At("HEAD"), argsOnly = true, ordinal = 3)
    private int waterline$chosenEdge(int grey) {
        return Dress.worn() ? Palette.stone() : grey;
    }

    @ModifyVariable(method = "renderSelection", at = @At("HEAD"), argsOnly = true, ordinal = 4)
    private int waterline$chosen(int black) {
        return Dress.worn() ? Palette.edge() : black;
    }
}
