package fr.gabinsimond.waterline.mc.client.dress;

import fr.gabinsimond.waterline.mc.Waterline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/**
 * L'allure de nos écrans : les couleurs et les lettres du launcher, posées sur la grille de pixels de
 * Minecraft. Pas de cadre ni de décor : des cartes sombres, le monde derrière, les objets du jeu dessus.
 */
public final class Look {

    public static final int SAIL = 0xFFF6ECD9;
    public static final int MIST = 0xFFB9C2B6;
    public static final int GOLD = 0xFFF2BE5C;
    public static final int BARK = 0xFF24160A;
    public static final int GREEN = 0xFF8FDC78;
    public static final int CORAL = 0xFFFF9A6B;

    static final int GLOW = 0xFFFFD88A;
    static final int VEIL = 0x24F6ECD9;
    static final int VEIL_LIT = 0x46F6ECD9;

    static final int GLASS = 0xE0101F19;
    private static final int NIGHT = 0x08130F;

    /** Une police par échelle d'interface : voir {@link #letters}. */
    private static final int SCALES = 8;

    /** De combien les lettres du logo s'écrivent sous la ligne du jeu. */
    static final int HEAD_RISE = 7;

    /** Les coins arrondis, en marches d'un pixel du jeu : de combien rentre chaque ligne. */
    private static final int[] SMALL = {2, 1};
    private static final int[] LARGE = {3, 1, 1};

    private Look() {}

    // ------------------------------------------------------------------ lettres

    public static MutableComponent text(String text) {
        return letters("text", text);
    }

    public static MutableComponent strong(String text) {
        return letters("strong", text);
    }

    /** Les lettres du logo : un titre par écran, et le bouton qui compte. */
    public static MutableComponent head(String text) {
        return letters("head", text);
    }

    /**
     * Le jeu ne redessine pas une police quand l'échelle change, il étire l'image : le texte devient
     * baveux. Chaque échelle a donc la sienne, dessinée au pixel près.
     */
    private static MutableComponent letters(String family, String text) {
        int scale = Mth.clamp((int) Minecraft.getInstance().getWindow().getGuiScale(), 1, SCALES);
        return Component.literal(text).withStyle(Style.EMPTY.withFont(
            new ResourceLocation(Waterline.MOD_ID, family + "_" + scale)));
    }

    /** L'explication sous la souris. */
    public static Tooltip hint(String text) {
        return Tooltip.create(text(text));
    }

    /** Un titre, son haut à la hauteur donnée : ses lettres descendent plus bas que les autres. */
    public static void title(GuiGraphics graphics, String text, int x, int y) {
        draw(graphics, head(text), x, y - HEAD_RISE, SAIL);
    }

    public static void draw(GuiGraphics graphics, Component text, int x, int y, int colour) {
        graphics.drawString(font(), text, x, y, colour, false);
    }

    /** @param right le bord droit du texte */
    public static void drawRight(GuiGraphics graphics, Component text, int right, int y, int colour) {
        draw(graphics, text, right - font().width(text), y, colour);
    }

    public static void drawCentered(GuiGraphics graphics, Component text, int middle, int y, int colour) {
        draw(graphics, text, middle - font().width(text) / 2, y, colour);
    }

    /** Un texte sur plusieurs lignes. Rend le nombre de lignes écrites. */
    public static int wrap(GuiGraphics graphics, Component text, int x, int y, int width, int most,
                           int colour) {
        int written = 0;
        for (FormattedCharSequence line : font().split(text, width)) {
            if (written == most) {
                break;
            }
            graphics.drawString(font(), line, x, y + written++ * 11, colour, false);
        }
        return written;
    }

    private static Font font() {
        return Minecraft.getInstance().font;
    }

    // ------------------------------------------------------------------ surfaces

    /** Le monde reste visible derrière : juste assez de nuit pour lire. */
    public static void dusk(GuiGraphics graphics, int width, int height) {
        graphics.fillGradient(0, 0, width, height, 0x78 << 24 | NIGHT, 0xA8 << 24 | NIGHT);
    }

    /** De l'ombre à gauche seulement, comme à l'accueil du launcher. */
    static void duskFromLeft(GuiGraphics graphics, int width, int height, int reach) {
        graphics.fill(0, 0, width, height, 0x40 << 24 | NIGHT);
        int end = Math.min(width, reach);
        for (int x = 0; x < end; x++) {
            graphics.fill(x, 0, x + 1, height, (int) (0xB8 * (1 - x / (float) end)) << 24 | NIGHT);
        }
    }

    /** Une carte de verre sombre, un liseré de lumière en haut. */
    public static void card(GuiGraphics graphics, int x, int y, int width, int height) {
        rounded(graphics, x, y, width, height, LARGE, GLASS);
        graphics.fill(x + 3, y, x + width - 3, y + 1, 0x20F6ECD9);
    }

    /** Une case du jeu : creuse, l'ombre en haut à gauche, la lumière en bas à droite. */
    public static void slot(GuiGraphics graphics, int x, int y, boolean lit) {
        graphics.fill(x, y, x + 18, y + 18, lit ? 0x60F2BE5C : 0x70000000);
        graphics.fill(x, y, x + 18, y + 1, 0x80000000);
        graphics.fill(x, y + 1, x + 1, y + 18, 0x80000000);
        graphics.fill(x + 1, y + 17, x + 18, y + 18, 0x30F6ECD9);
        graphics.fill(x + 17, y + 1, x + 18, y + 17, 0x30F6ECD9);
    }

    /** Aucun pixel n'est peint deux fois : la couleur peut être transparente. */
    private static void rounded(GuiGraphics graphics, int x, int y, int width, int height, int[] corner,
                                int colour) {
        int steps = corner.length;
        for (int i = 0; i < steps; i++) {
            graphics.fill(x + corner[i], y + i, x + width - corner[i], y + i + 1, colour);
            graphics.fill(x + corner[i], y + height - 1 - i, x + width - corner[i], y + height - i, colour);
        }
        graphics.fill(x, y + steps, x + width, y + height - steps, colour);
    }

    static void pill(GuiGraphics graphics, int x, int y, int width, int height, int colour) {
        rounded(graphics, x, y, width, height, SMALL, colour);
    }
}
