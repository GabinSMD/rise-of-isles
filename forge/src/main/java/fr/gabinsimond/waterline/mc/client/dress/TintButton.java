package fr.gabinsimond.waterline.mc.client.dress;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

/** Une pastille : un clic, et tous les écrans prennent sa couleur. */
final class TintButton extends AbstractButton {

    static final int SIZE = 14;

    private final Tint tint;

    TintButton(int x, int y, Tint tint) {
        super(x, y, SIZE, SIZE, Component.literal("Couleur des écrans : " + tint.label));
        this.tint = tint;
        setTooltip(Look.hint(tint.label));
    }

    @Override
    public void onPress() {
        Dress.tint(tint);
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        boolean chosen = Palette.worn() == tint;
        int rim = chosen ? Palette.GOLD : isHoveredOrFocused() ? Palette.SAIL : Palette.stone();
        Look.pill(graphics, getX(), getY(), width, height, rim);
        Look.pill(graphics, getX() + 1, getY() + 1, width - 2, height - 2, tint.patch);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput narration) {
        defaultButtonNarrationText(narration);
    }
}
