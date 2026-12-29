package fr.gabinsimond.waterline.mc.client;

import com.mojang.math.Axis;
import fr.gabinsimond.waterline.core.port.WreckSite;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.client.dress.Look;
import fr.gabinsimond.waterline.mc.client.dress.Palette;
import fr.gabinsimond.waterline.mc.net.ContractView;
import fr.gabinsimond.waterline.mc.net.StepView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Les premiers pas, ou la quête suivie, dans le coin de l'écran : quoi faire, et de quel côté. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT)
public final class GuideClient {

    private static final ResourceLocation JOURNAL =
        new ResourceLocation(Waterline.MOD_ID, "textures/gui/journal.png");

    private static final int WIDTH = 158;
    private static final int MARGIN = 9;

    /** De plus près, la flèche tournerait sans rien dire. */
    private static final double THERE = 4;

    private static StepView step = StepView.NOTHING;

    private GuideClient() {}

    public static void receive(StepView view) {
        if (view.number() > 0 && (view.number() != step.number() || !view.title().equals(step.title()))) {
            Minecraft.getInstance().getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1));
        }
        step = view;
    }

    @SubscribeEvent
    static void left(ClientPlayerNetworkEvent.LoggingOut event) {
        step = StepView.NOTHING;
    }

    private static void draw(ForgeGui gui, GuiGraphics graphics, float partial, int width, int height) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (step.number() == 0 || player == null || minecraft.options.hideGui || minecraft.options.renderDebug) {
            return;
        }
        // Nos écrans laissent voir le monde : le guide s'efface, sinon ses mots se mêlent aux leurs.
        if (minecraft.screen != null && !(minecraft.screen instanceof ChatScreen)) {
            return;
        }
        var font = minecraft.font;
        var hint = font.split(step.hint(), WIDTH - 2 * MARGIN);
        ContractView.Target target = step.target().orElse(null);
        int x = 4;
        int y = 4;
        int tall = 22 + hint.size() * 11 + (target == null ? 4 : 28);
        Look.card(graphics, x, y, WIDTH, tall);
        Look.draw(graphics, Look.strong(Look.clip(step.title(), WIDTH - 56)), x + MARGIN, y + 7, Look.GOLD);
        Look.drawRight(graphics, Look.text(step.of() == 0 ? "" : step.number() + " sur " + step.of()),
            x + WIDTH - MARGIN, y + 7, Palette.mist());
        int line = y + 20;
        for (var text : hint) {
            graphics.drawString(font, text, x + MARGIN, line, Look.SAIL, false);
            line += 11;
        }
        if (target == null) {
            return;
        }
        double dx = target.x() + 0.5 - player.getX();
        double dz = target.z() + 0.5 - player.getZ();
        double far = Math.hypot(dx, dz);
        if (far >= THERE) {
            // Par rapport au regard : l'aiguille pointe vers le haut quand on lui fait face.
            float turn = (float) Math.toDegrees(Math.atan2(dx, -dz)) - player.getViewYRot(partial) - 180;
            graphics.pose().pushPose();
            graphics.pose().translate(x + MARGIN + 9, line + 11, 0);
            graphics.pose().mulPose(Axis.ZP.rotationDegrees(turn));
            graphics.pose().scale(0.4f, 0.4f, 1);
            graphics.pose().translate(-4.5, -25.5, 0);
            graphics.blit(JOURNAL, 0, 0, 70, 0, 9, 51, 256, 128);
            graphics.pose().popPose();
        }
        Look.draw(graphics, Look.strong(Look.clip(target.name(), WIDTH - 44)), x + 32, line + 2, Look.GOLD);
        Look.draw(graphics, Look.text(far < THERE ? "Vous y êtes."
            : WreckSite.direction((int) Math.round(dx), (int) Math.round(dz))), x + 32, line + 13, Palette.mist());
    }

    /** Pas « Setup » : Forge confond deux classes du même paquet qui ont le même nom court et la même méthode. */
    @Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    static final class GuideSetup {

        private GuideSetup() {}

        @SubscribeEvent
        static void overlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("premiers_pas", GuideClient::draw);
        }
    }
}
