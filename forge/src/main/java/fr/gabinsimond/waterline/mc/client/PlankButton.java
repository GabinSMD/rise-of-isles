package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.mc.Waterline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Une planche clouée : grise si elle ne sert à rien, claire sous la souris. */
final class PlankButton extends AbstractButton {

    static final int WIDTH = 82;
    static final int HEIGHT = 16;

    private static final ResourceLocation TEXTURE =
        new ResourceLocation(Waterline.MOD_ID, "textures/gui/contrats.png");
    private static final int INK = 0xFF2A180A;

    private final Runnable action;

    PlankButton(int x, int y, String label, Runnable action) {
        this(x, y, WIDTH, label, action);
    }

    /** Plus étroite que l'image : ses deux bouts, cloués, et rien du milieu. */
    PlankButton(int x, int y, int width, String label, Runnable action) {
        super(x, y, width, HEIGHT, Component.literal(label));
        this.action = action;
    }

    @Override
    public void onPress() {
        active = false; // la réponse du serveur reconstruira les boutons
        action.run();
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        int state = !active ? 0 : isHoveredOrFocused() ? 2 : 1;
        int half = width / 2;
        graphics.blit(TEXTURE, getX(), getY(), 414, 124 + state * 18, half, height, 512, 256);
        graphics.blit(TEXTURE, getX() + half, getY(), 414 + WIDTH - (width - half), 124 + state * 18,
            width - half, height, 512, 256);
        var font = Minecraft.getInstance().font;
        graphics.drawString(font, getMessage(),
            getX() + (width - font.width(getMessage())) / 2, getY() + 4, INK, false);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
