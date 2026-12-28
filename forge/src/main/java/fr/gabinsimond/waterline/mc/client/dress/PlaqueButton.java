package fr.gabinsimond.waterline.mc.client.dress;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Le bouton qui compte sur un écran : une grande planche et les lettres du titre. */
final class PlaqueButton extends Button {

    PlaqueButton(int x, int y, int width, int height, String label, OnPress action) {
        super(x, y, width, height, Component.literal(label), action, DEFAULT_NARRATION);
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        Dress.plaque(graphics, getX(), getY(), width, height, active && isHoveredOrFocused());
        var font = Minecraft.getInstance().font;
        Component label = getMessage().copy().withStyle(Dress.TITLE);
        graphics.drawString(font, label, getX() + (width - font.width(label)) / 2,
            getY() + height / 2 - 11, active ? Dress.INK : 0xFF6B5A42, false);
    }
}
