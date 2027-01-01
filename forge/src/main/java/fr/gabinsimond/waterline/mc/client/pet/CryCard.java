package fr.gabinsimond.waterline.mc.client.pet;

import com.mojang.blaze3d.systems.RenderSystem;
import fr.gabinsimond.waterline.core.port.WreckSite;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.client.dress.Look;
import fr.gabinsimond.waterline.mc.client.dress.Palette;
import fr.gabinsimond.waterline.mc.client.wind.WindDial;
import fr.gabinsimond.waterline.mc.net.CryView;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Ce que crie le perroquet, sur la même carte que le vent et juste dessous : lui au milieu du cadran, une flèche vers ce
 * qu'il a vu, et la distance. Le haut du cadran est là où l'on regarde.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class CryCard {

    /** Un perroquet par robe, côte à côte. */
    private static final ResourceLocation BIRDS = new ResourceLocation(Waterline.MOD_ID, "textures/gui/perroquet.png");
    private static final int BIRD = 16;
    private static final int COATS = 3;

    private static final long STAYS = 8000;
    private static final long SLIDES = 180;

    private static CryView told;
    private static long since;

    private CryCard() {}

    public static void receive(CryView view) {
        told = view;
        since = Util.getMillis();
    }

    @SubscribeEvent
    static void overlays(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("perroquet", CryCard::draw);
    }

    private static void draw(ForgeGui gui, GuiGraphics graphics, float partial, int width, int height) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        long age = Util.getMillis() - since;
        if (told == null || age > STAYS || player == null) {
            told = null;
            return;
        }
        if (minecraft.options.hideGui || minecraft.options.renderDebug
                || minecraft.screen != null && !(minecraft.screen instanceof ChatScreen)) {
            return;
        }
        int colour = switch (told.kind()) {
            case ENEMY -> Look.CORAL;
            case STRANGER -> Look.SAIL;
            case SAIL -> Look.GOLD;
        };
        // Elle entre par le bord et repart par là.
        float out = 1 - Math.min(1, Math.min(age, STAYS - age) / (float) SLIDES);
        int x = width - WindDial.WIDTH - 4 + Math.round(out * out * (WindDial.WIDTH + 4));
        int y = WindDial.under(player);
        double dx = told.x() - player.getX();
        double dz = told.z() - player.getZ();
        Look.card(graphics, x, y, WindDial.WIDTH, WindDial.TALL);
        WindDial.pointer(graphics, x, y, (float) (Math.atan2(dx, -dz) - Math.toRadians(player.getViewYRot(partial) + 180)), colour);
        RenderSystem.enableBlend();
        graphics.blit(BIRDS, x + 4 + (WindDial.RING - BIRD) / 2, y + 4 + (WindDial.RING - BIRD) / 2,
            Mth.clamp(told.coat(), 0, COATS - 1) * BIRD, 0, BIRD, BIRD, COATS * BIRD, BIRD);
        int room = WindDial.WIDTH - WindDial.WORDS - 6;
        String[] far = WreckSite.direction(Mth.floor(dx), Mth.floor(dz)).split("(?<=blocs) ", 2);
        Look.draw(graphics, Look.strong(Look.clip(told.what().getString(), room)), x + WindDial.WORDS, y + 6, colour);
        Look.draw(graphics, Look.text("À " + far[0]), x + WindDial.WORDS, y + 19, Look.SAIL);
        Look.draw(graphics, Look.text(far[1]), x + WindDial.WORDS, y + 30, Palette.mist());
    }
}
