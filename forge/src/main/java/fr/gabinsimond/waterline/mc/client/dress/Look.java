package fr.gabinsimond.waterline.mc.client.dress;

import fr.gabinsimond.waterline.mc.Waterline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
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

    // Les couleurs se décident dans Palette ; celles-ci ne changent jamais.
    public static final int SAIL = Palette.SAIL;
    public static final int GOLD = Palette.GOLD;
    public static final int BARK = Palette.BARK;
    public static final int GREEN = Palette.GREEN;
    public static final int CORAL = Palette.CORAL;
    public static final int SEA = Palette.SEA;

    static final int GLOW = Palette.GLOW;
    static final int VEIL = Palette.glass(0x24, SAIL);
    static final int VEIL_LIT = Palette.glass(0x46, SAIL);

    /** Une police par échelle d'interface : voir {@link #letters}. */
    private static final int SCALES = 8;

    /** Cette question revient à chaque lettre dessinée : ces noms sont prêts d'avance. */
    private static final ResourceLocation[] PLAIN = new ResourceLocation[SCALES + 1];

    static {
        for (int scale = 1; scale <= SCALES; scale++) {
            PLAIN[scale] = new ResourceLocation(Waterline.MOD_ID, "text_" + scale);
        }
    }

    private static boolean inWorld;

    /** De combien les lettres du logo s'écrivent sous la ligne du jeu. */
    static final int HEAD_RISE = 7;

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
        return Component.literal(text).withStyle(Style.EMPTY.withFont(
            new ResourceLocation(Waterline.MOD_ID, family + "_" + scale())));
    }

    /** Un titre au milieu de l'écran de jeu, une ou deux fois plus grand, toujours dessiné au pixel près. */
    private static MutableComponent banner(String text, int times) {
        return Component.literal(text).withStyle(Style.EMPTY.withFont(
            new ResourceLocation(Waterline.MOD_ID, "head_" + Math.min(SCALES, scale() * times))));
    }

    static int bannerWidth(String text, int times) {
        return font().width(banner(text, times)) * times;
    }

    static void banner(GuiGraphics graphics, String text, int middle, int y, int times, int colour) {
        graphics.pose().pushPose();
        graphics.pose().translate(middle - bannerWidth(text, times) / 2f, y, 0);
        graphics.pose().scale(times, times, 1);
        draw(graphics, banner(text, times), 0, -HEAD_RISE, colour);
        graphics.pose().popPose();
    }

    private static int scale() {
        return Mth.clamp((int) Minecraft.getInstance().getWindow().getGuiScale(), 1, SCALES);
    }

    /** L'explication sous la souris. */
    public static Tooltip hint(String text) {
        return Tooltip.create(text(text));
    }

    /** Un titre, son haut à la hauteur donnée : ses lettres descendent plus bas que les autres. */
    public static void title(GuiGraphics graphics, String text, int x, int y) {
        draw(graphics, head(text), x, y - HEAD_RISE, SAIL);
    }

    static void titleCentered(GuiGraphics graphics, String text, int middle, int y) {
        title(graphics, text, middle - font().width(head(text)) / 2, y);
    }

    /** La police à prendre quand le jeu demande la sienne : la nôtre, partout sauf dans le monde. */
    public static ResourceLocation instead(ResourceLocation asked) {
        // On écrit une pancarte avec ses vraies lettres : une ligne plus étroite ici serait coupée une fois posée.
        if (inWorld || !Style.DEFAULT_FONT.equals(asked) || !Dress.worn()
            || Minecraft.getInstance().screen instanceof AbstractSignEditScreen) {
            return asked;
        }
        return PLAIN[scale()];
    }

    /** La couleur d'un message, telle qu'elle se lit sur nos cartes. Ni dans le monde, ni sur le papier d'un livre. */
    public static int colour(int rgb) {
        Screen screen = Minecraft.getInstance().screen;
        return inWorld || !Dress.worn() || screen instanceof BookViewScreen || screen instanceof BookEditScreen
            || screen instanceof AbstractSignEditScreen ? rgb : Palette.message(rgb);
    }

    /** Pancartes et noms au-dessus des têtes gardent les lettres de Minecraft : ils sont dans son monde. */
    public static void inWorld(boolean now) {
        inWorld = now;
    }

    /** Le début d'un texte, tel qu'il tient dans cette largeur. */
    public static String clip(String text, int width) {
        return font().substrByWidth(text(text), width).getString();
    }

    public static String clipHead(String text, int width) {
        return font().substrByWidth(head(text), width).getString();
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

    /** La ligne du bas d'un écran, sur son fond : elle passe devant les cœurs et la barre d'objets. */
    public static void footer(GuiGraphics graphics, String words, int x, int y, int width, int colour) {
        if (words.isEmpty()) {
            return;
        }
        Component text = text(words);
        boolean two = font().split(text, width - 14).size() > 1;
        card(graphics, x, y, width, two ? 28 : 20);
        wrap(graphics, text, x + 9, y + (two ? 4 : 6), width - 14, 2, colour);
    }

    private static Font font() {
        return Minecraft.getInstance().font;
    }

    // ------------------------------------------------------------------ surfaces

    /** Le monde reste visible derrière : juste assez de nuit pour lire. */
    public static void dusk(GuiGraphics graphics, int width, int height) {
        graphics.fillGradient(0, 0, width, height, Palette.glass(0x78, Palette.night()),
            Palette.glass(0xA8, Palette.night()));
    }

    /** De l'ombre à gauche seulement, comme à l'accueil du launcher. */
    static void duskFromLeft(GuiGraphics graphics, int width, int height, int reach) {
        graphics.fill(0, 0, width, height, Palette.glass(0x40, Palette.night()));
        int end = Math.min(width, reach);
        for (int x = 0; x < end; x++) {
            graphics.fill(x, 0, x + 1, height, Palette.glass((int) (0xB8 * (1 - x / (float) end)), Palette.night()));
        }
    }

    /** Une carte de verre sombre, un liseré de lumière en haut. */
    public static void card(GuiGraphics graphics, int x, int y, int width, int height) {
        rounded(graphics, x, y, width, height, Dresser.LARGE, glass());
        graphics.fill(x + 3, y, x + width - 3, y + 1, Palette.glass(0x20, Palette.SAIL));
    }

    /** Une case du jeu : creuse, l'ombre en haut à gauche, la lumière en bas à droite. */
    public static void slot(GuiGraphics graphics, int x, int y, boolean lit) {
        graphics.fill(x, y, x + 18, y + 18, lit ? Palette.glass(0x60, Palette.GOLD) : 0x70000000);
        graphics.fill(x, y, x + 18, y + 1, 0x80000000);
        graphics.fill(x, y + 1, x + 1, y + 18, 0x80000000);
        graphics.fill(x + 1, y + 17, x + 18, y + 18, Palette.glass(0x30, Palette.SAIL));
        graphics.fill(x + 17, y + 1, x + 18, y + 17, Palette.glass(0x30, Palette.SAIL));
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

    /** Le fond de nos cartes : sombre, et le monde un peu visible au travers. */
    static int glass() {
        return Palette.glass(0xE0, Palette.ground());
    }

    /** Un trait entre deux parties d'une carte. */
    public static void rule(GuiGraphics graphics, int x, int y, int width) {
        graphics.fill(x, y, x + width, y + 1, Palette.glass(0x28, Palette.SAIL));
    }

    /** Une petite étiquette de verre, pour un nom posé sur la carte des mers. */
    public static void tag(GuiGraphics graphics, int x, int y, int width, int height) {
        pill(graphics, x, y, width, height, glass());
    }

    /** Le fond clair de l'onglet choisi. */
    public static void tab(GuiGraphics graphics, int x, int y, int width, int height) {
        pill(graphics, x, y, width, height, SAIL);
    }

    static void pill(GuiGraphics graphics, int x, int y, int width, int height, int colour) {
        rounded(graphics, x, y, width, height, Dresser.SMALL, colour);
    }
}
