package fr.gabinsimond.waterline.mc.client.dress;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Une petite planche sans clous, à n'importe quelle taille : onglets et gestes d'une ligne. */
public class BoardButton extends Button {

    public BoardButton(int x, int y, int width, int height, String label, Runnable action) {
        super(x, y, width, height, Component.literal(label), b -> action.run(), DEFAULT_NARRATION);
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        Dress.board(graphics, getX(), getY(), width, height, active && isHoveredOrFocused());
        Dress.label(graphics, Minecraft.getInstance().font, this, 0xFF000000);
    }
}
