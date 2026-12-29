package fr.gabinsimond.waterline.mc.client.dress;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Un bouton à notre allure. Un seul doré par écran : celui qu'on est venu chercher. */
public class LookButton extends Button {

    public enum Kind {
        MAIN,
        /** Posé sur une carte. */
        QUIET,
        /** Posé sur le monde : il porte son propre verre, sinon une voile blanche avalerait son nom. */
        LOOSE,
        TAB
    }

    private final Kind kind;
    private final ItemStack icon;
    private boolean chosen;

    public LookButton(int x, int y, int width, int height, Kind kind, String label, Runnable action) {
        this(x, y, width, height, kind, label, ItemStack.EMPTY, action);
    }

    /** @param icon un objet du jeu, au-dessus du nom */
    LookButton(int x, int y, int width, int height, Kind kind, String label, ItemStack icon,
               Runnable action) {
        super(x, y, width, height, Component.literal(label), b -> action.run(), DEFAULT_NARRATION);
        this.kind = kind;
        this.icon = icon;
    }

    /** L'onglet de l'écran affiché. */
    public LookButton chosen() {
        chosen = true;
        active = false;
        return this;
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        boolean lit = active && isHoveredOrFocused();
        int ink = surface(graphics, lit);
        String name = Look.clip(getMessage().getString(), width);
        boolean large = kind == Kind.MAIN && height >= 26;
        Component label = large ? Look.head(name) : kind == Kind.TAB || kind == Kind.MAIN ? Look.strong(name) : Look.text(name);
        int middle = getX() + width / 2;
        if (icon.isEmpty()) {
            Look.drawCentered(graphics, label, middle, getY() + (height - 8) / 2 - (large ? Look.HEAD_RISE - 1 : 0), ink);
        } else {
            graphics.renderItem(icon, middle - 8, getY() + 6);
            Look.drawCentered(graphics, label, middle, getY() + height - 14, ink);
        }
    }

    /** Peint le fond et rend la couleur du nom. */
    private int surface(GuiGraphics graphics, boolean lit) {
        int x = getX();
        int y = getY();
        if (kind == Kind.TAB) {
            if (chosen || lit) {
                Look.pill(graphics, x, y, width, height, chosen ? Look.SAIL : Look.VEIL);
            }
            return chosen ? Look.BARK : active ? Look.SAIL : Palette.faint();
        }
        if (kind == Kind.MAIN && active) {
            // Le rebord du bas, deux pixels plus sombres : c'est un bouton de Minecraft.
            Look.pill(graphics, x, y, width, height, Palette.BRASS);
            Look.pill(graphics, x, y, width, height - 2, lit ? Look.GLOW : Look.GOLD);
            return Look.BARK;
        }
        if (kind != Kind.QUIET) {
            Look.pill(graphics, x, y, width, height, Look.glass());
        }
        Look.pill(graphics, x, y, width, height, lit ? Look.VEIL_LIT : active ? Look.VEIL
            : Palette.glass(0x12, Palette.SAIL));
        return active ? Look.SAIL : Palette.faint();
    }
}
