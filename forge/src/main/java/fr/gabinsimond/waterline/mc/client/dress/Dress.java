package fr.gabinsimond.waterline.mc.client.dress;

import com.mojang.blaze3d.systems.RenderSystem;
import fr.gabinsimond.waterline.mc.Waterline;
import net.minecraft.SharedConstants;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * L'habillage des écrans de base du jeu : le pack qui repeint leurs images, et ce que tous nos
 * écrans partagent (couleurs, fond, panneau).
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class Dress {

    public static final int INK = 0xFF2A180A;
    public static final int CREAM = 0xFFF1E8D5;
    public static final int GOLD = 0xFFF2C876;
    public static final int PALE = 0xFF9DB3A6;
    public static final int BRASS = 0xFFC08F3C;
    public static final int DARK_CLOTH = 0xFF10271D;
    public static final Style TITLE = Style.EMPTY.withFont(new ResourceLocation(Waterline.MOD_ID, "title"));

    /** Le gris des titres de coffre, et le vert de l'expérience, dans le code du jeu. */
    private static final int GAME_LABEL = 0x404040;
    private static final int GAME_LEVEL = 0x80FF20;

    private static final int FADED_INK = 0xFF55452F;
    private static final ResourceLocation SHEET =
        new ResourceLocation(Waterline.MOD_ID, "textures/gui/habillage.png");
    private static final ResourceLocation SEA =
        new ResourceLocation(Waterline.MOD_ID, "textures/gui/large.png");
    private static final ResourceLocation WITNESS =
        new ResourceLocation("textures/gui/container/inventory.png");
    private static final int SEA_WIDTH = 1600;
    private static final int SEA_HEIGHT = 840;

    private static volatile boolean worn;

    private Dress() {}

    @SubscribeEvent
    static void pack(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) {
            return;
        }
        Pack.Info info = new Pack.Info(Component.literal("Bois, drap et parchemin"),
            SharedConstants.getCurrentVersion().getPackVersion(PackType.CLIENT_RESOURCES),
            FeatureFlagSet.of());
        event.addRepositorySource(packs -> packs.accept(Pack.create(DressedPack.ID,
            Component.literal("Rise of Isles"), true, id -> new DressedPack(), info,
            PackType.CLIENT_RESOURCES, Pack.Position.TOP, false, PackSource.BUILT_IN)));
    }

    @SubscribeEvent
    static void reload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) Dress::lookInTheMirror);
    }

    /** Un joueur peut placer son propre pack par-dessus : nos couleurs d'encre n'iraient plus. */
    private static void lookInTheMirror(ResourceManager resources) {
        worn = resources.getResource(WITNESS)
            .map(image -> image.sourcePackId().equals(DressedPack.ID)).orElse(false);
    }

    public static boolean worn() {
        return worn;
    }

    /** L'encre du jeu est faite pour ses fenêtres grises : sur notre drap, il en faut une claire. */
    public static int ink(int colour) {
        if (!worn) {
            return colour;
        }
        if ((colour & 0xFFFFFF) == GAME_LEVEL) {
            return colour & 0xFF000000 | GOLD & 0xFFFFFF;
        }
        if (colour == GAME_LABEL) {
            Screen screen = Minecraft.getInstance().screen;
            if (screen != null && screen.getClass().getName().startsWith("net.minecraft.")) {
                return CREAM;
            }
        }
        return colour;
    }

    /** Le nom d'un bouton, à l'encre sur la planche. Trop long, il défile comme dans le jeu. */
    public static void label(GuiGraphics graphics, Font font, AbstractWidget button, int alpha) {
        int left = button.getX() + 3;
        int right = button.getX() + button.getWidth() - 3;
        int y = button.getY() + (button.getHeight() - 8) / 2;
        int colour = (button.active ? INK : FADED_INK) & 0xFFFFFF | alpha & 0xFF000000;
        int excess = font.width(button.getMessage()) - (right - left);
        if (excess <= 0) {
            graphics.drawString(font, button.getMessage(), left - excess / 2, y, colour, false);
            return;
        }
        double seconds = Util.getMillis() / 1000.0;
        double period = Math.max(excess * 0.5, 3);
        double swing = Math.sin(Math.PI / 2 * Math.cos(2 * Math.PI * seconds / period)) / 2 + 0.5;
        graphics.enableScissor(left, button.getY(), right, button.getY() + button.getHeight());
        graphics.drawString(font, button.getMessage(), left - (int) Mth.lerp(swing, 0, excess), y,
            colour, false);
        graphics.disableScissor();
    }

    // ------------------------------------------------------------------ décors communs

    /** La flotte au soir, plein écran, avec une houle très lente. */
    static void sea(GuiGraphics graphics, int width, int height) {
        float scale = Math.max(width / (float) SEA_WIDTH, height / (float) SEA_HEIGHT) * 1.06f;
        float roomX = SEA_WIDTH * scale - width;
        float roomY = SEA_HEIGHT * scale - height;
        double time = Util.getMillis() / 1000.0;
        // Le grand navire est à droite : sur un écran étroit, on le garde dans le cadre.
        float x = -roomX * (0.8f + 0.2f * (float) Math.sin(time / 19));
        float y = -roomY * (0.6f + 0.4f * (float) Math.sin(time / 13));
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.blit(SEA, 0, 0, 0, 0, SEA_WIDTH, SEA_HEIGHT, SEA_WIDTH, SEA_HEIGHT);
        graphics.pose().popPose();
    }

    /** Le fond des écrans d'attente et des réglages, hors d'un monde. */
    public static void dimSea(GuiGraphics graphics, int width, int height) {
        sea(graphics, width, height);
        graphics.fill(0, 0, width, height, 0xB0081410);
    }

    /** Le cadre de bois et de drap de nos écrans, à n'importe quelle taille. */
    public static void panel(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x + 3, y + 3, x + width + 3, y + height + 3, 0x60000000);
        graphics.blitNineSliced(SHEET, x, y, width, height, 14, 64, 64, 0, 110);
    }

    /** Une feuille de parchemin, à n'importe quelle taille. */
    public static void paper(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x + 2, y + 3, x + width + 2, y + height + 3, 0x5A000000);
        graphics.blitNineSliced(SHEET, x, y, width, height, 4, 64, 64, 0, 174);
    }

    /** Une planche claire, clouée aux quatre coins. */
    static void plaque(GuiGraphics graphics, int x, int y, int width, int height, boolean lit) {
        board(graphics, x, y, width, height, lit);
        for (int nailX : new int[] {x + 4, x + width - 7}) {
            for (int nailY : new int[] {y + 4, y + height - 8}) {
                graphics.blit(SHEET, nailX, nailY, 2, 8, 3, 3, 256, 256);
            }
        }
    }

    /** La même sans clous, pour les petits noms. */
    public static void board(GuiGraphics graphics, int x, int y, int width, int height, boolean lit) {
        graphics.fill(x, y, x + width, y + height, 0xFF1A1008);
        if (!lit) {
            graphics.setColor(0.88f, 0.86f, 0.84f, 1);
        }
        graphics.blitRepeating(SHEET, x + 1, y + 1, width - 2, height - 3, 128, 110, 64, 64);
        graphics.setColor(1, 1, 1, 1);
        graphics.fill(x + 1, y + 1, x + width - 1, y + 2, 0x50FFF0C0);
        graphics.fill(x + 1, y + height - 3, x + width - 1, y + height - 1, 0x70351C08);
    }

    static void blend() {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }
}
