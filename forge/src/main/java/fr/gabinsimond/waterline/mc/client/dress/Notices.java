package fr.gabinsimond.waterline.mc.client.dress;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.mixin.AccessGui;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Ce que le jeu annonce par-dessus le monde, sur nos cartes : la ligne au-dessus de la barre d'objets, les grands
 * titres et la vie des monstres. Rien à faire côté serveur : tout message y passe, ceux des autres mods aussi.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT)
final class Notices {

    private static final int LINE = 11;
    private static final int PAD = 9;

    /** Le nom de l'objet pris en main s'écrit à cette hauteur : la carte reste au-dessus. */
    private static final int ITEM_NAME = 59;
    private static final int WIDEST_WORD = 250;
    /** Le jeu efface la ligne pendant sa dernière seconde. */
    private static final float WORD_FADE = 20;

    /** Entre la carte du guide, à gauche, et celle du vent, à droite. */
    private static final int CORNERS = 2 * 166;
    private static final int NARROWEST_BAR = 100;
    private static final int WIDEST_BAR = 182;
    private static final int BAR_TALL = 27;

    private Notices() {}

    /** En dernier : une conversation ou un autre mod a pu cacher cet affichage. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void overlay(RenderGuiOverlayEvent.Pre event) {
        boolean word = event.getOverlay() == VanillaGuiOverlay.RECORD_OVERLAY.type();
        if (!word && event.getOverlay() != VanillaGuiOverlay.TITLE_TEXT.type() || !Dress.worn()
            || !(Minecraft.getInstance().gui instanceof ForgeGui gui)) {
            return;
        }
        event.setCanceled(true);
        if (Minecraft.getInstance().options.hideGui) {
            return;
        }
        int width = event.getWindow().getGuiScaledWidth();
        int height = event.getWindow().getGuiScaledHeight();
        if (word) {
            word(gui, event.getGuiGraphics(), event.getPartialTick(), width, height);
        } else {
            title((AccessGui) gui, event.getGuiGraphics(), event.getPartialTick(), width, height);
        }
    }

    // ------------------------------------------------------------------ la ligne du bas

    private static void word(ForgeGui gui, GuiGraphics graphics, float partial, int width, int height) {
        AccessGui told = (AccessGui) gui;
        float left = told.waterline$wordTime() - partial;
        Component word = told.waterline$word();
        if (word == null || left <= 0 || word.getString().isBlank()) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        List<FormattedCharSequence> lines = font.split(word, Math.min(WIDEST_WORD, width - 60));
        int wide = lines.stream().mapToInt(font::width).max().orElse(0) + 2 * PAD;
        int tall = lines.size() * LINE + 8;
        int y = height - Math.max(ITEM_NAME, Math.max(gui.leftHeight, gui.rightHeight)) - 3 - tall;
        fade(graphics, left / WORD_FADE);
        Look.card(graphics, (width - wide) / 2, y, wide, tall);
        for (FormattedCharSequence line : lines) {
            graphics.drawString(font, line, (width - font.width(line)) / 2, y + 5, Look.SAIL, false);
            y += LINE;
        }
        graphics.setColor(1, 1, 1, 1);
    }

    // ------------------------------------------------------------------ les grands titres

    private static void title(AccessGui told, GuiGraphics graphics, float partial, int width, int height) {
        float left = told.waterline$titleTime() - partial;
        Component title = told.waterline$title();
        if (title == null || left <= 0) {
            return;
        }
        float shown = told.waterline$fadeIn() + told.waterline$stay() + told.waterline$fadeOut() - left;
        float strength = Math.min(shown / Math.max(1, told.waterline$fadeIn()), left / Math.max(1, told.waterline$fadeOut()));
        Font font = Minecraft.getInstance().font;
        String words = title.getString();
        Component subtitle = told.waterline$subtitle();
        List<FormattedCharSequence> lines = subtitle == null ? List.of() : font.split(subtitle, Math.min(260, width - 80));
        int big = Look.bannerWidth(words, 2) <= width - 80 ? 2 : 1;
        int wide = Math.max(words.isBlank() ? 0 : Look.bannerWidth(words, big),
            lines.stream().mapToInt(font::width).max().orElse(0)) + 4 * PAD;
        int head = words.isBlank() ? 0 : 16 * big;
        int tall = head + lines.size() * LINE + (lines.isEmpty() ? 12 : 16);
        int y = height / 4 - tall / 2 + 10;
        if (wide == 4 * PAD) {
            return;
        }
        fade(graphics, strength);
        Look.card(graphics, (width - wide) / 2, y, wide, tall);
        TextColor colour = title.getStyle().getColor();
        if (head > 0) {
            Look.banner(graphics, words, width / 2, y + (big > 1 ? 12 : 9), big,
                colour == null ? Look.SAIL : 0xFF000000 | Look.colour(colour.getValue()));
        }
        y += head + 9;
        for (FormattedCharSequence line : lines) {
            graphics.drawString(font, line, (width - font.width(line)) / 2, y, Look.SAIL, false);
            y += LINE;
        }
        graphics.setColor(1, 1, 1, 1);
    }

    private static void fade(GuiGraphics graphics, float strength) {
        Dress.blend();
        graphics.setColor(1, 1, 1, Mth.clamp(strength, 0, 1));
    }

    // ------------------------------------------------------------------ la vie des monstres

    @SubscribeEvent
    static void boss(CustomizeGuiOverlayEvent.BossEventProgress event) {
        if (!Dress.worn()) {
            return;
        }
        event.setCanceled(true);
        event.setIncrement(BAR_TALL + 2);
        LerpingBossEvent boss = event.getBossEvent();
        int screen = event.getWindow().getGuiScaledWidth();
        int wide = Mth.clamp(screen - CORNERS, NARROWEST_BAR, WIDEST_BAR);
        int x = (screen - wide) / 2;
        int y = event.getY() - 8; // le jeu laisse douze pixels au nom de la première
        GuiGraphics graphics = event.getGuiGraphics();
        Dress.blend();
        Look.card(graphics, x, y, wide, BAR_TALL);
        Look.drawCentered(graphics, Look.strong(Look.clip(boss.getName().getString(), wide - PAD)), x + wide / 2, y + 6, Look.SAIL);
        int room = wide - 2 * PAD;
        int bar = y + BAR_TALL - 8;
        graphics.fill(x + PAD, bar, x + PAD + room, bar + 3, Palette.glass(0x28, Look.SAIL));
        graphics.fill(x + PAD, bar, x + PAD + Math.round(room * Mth.clamp(boss.getProgress(), 0, 1)), bar + 3, hue(boss.getColor()));
    }

    private static int hue(BossEvent.BossBarColor colour) {
        return switch (colour) {
            case RED, PINK -> Look.CORAL;
            case GREEN -> Look.GREEN;
            case BLUE -> Look.SEA;
            case YELLOW -> Look.GOLD;
            default -> Look.SAIL;
        };
    }
}
