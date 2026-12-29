package fr.gabinsimond.waterline.mc.client;

import com.mojang.math.Axis;
import fr.gabinsimond.waterline.core.guide.FirstStep;
import fr.gabinsimond.waterline.core.port.WreckSite;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.client.dress.Dress;
import fr.gabinsimond.waterline.mc.net.ContractView;
import fr.gabinsimond.waterline.mc.net.StepView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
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

/** Les premiers pas, dans le coin de l'écran : quoi faire, et de quel côté. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT)
public final class GuideClient {

    private static final ResourceLocation JOURNAL =
        new ResourceLocation(Waterline.MOD_ID, "textures/gui/journal.png");

    private static final int WIDTH = 158;
    private static final int MARGIN = 6;
    private static final int CLOTH = 0xD0000000 | Dress.DARK_CLOTH & 0xFFFFFF;

    /** De plus près, la flèche tournerait sans rien dire. */
    private static final double THERE = 4;

    private static StepView step = StepView.NOTHING;

    private GuideClient() {}

    public static void receive(StepView view) {
        if (view.number() > step.number()) {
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
        var font = minecraft.font;
        var hint = font.split(step.hint(), WIDTH - 2 * MARGIN);
        ContractView.Target target = step.target().orElse(null);
        int x = 4;
        int y = 4;
        int tall = 20 + hint.size() * 10 + (target == null ? 2 : 26);
        graphics.fill(x, y, x + WIDTH, y + tall, CLOTH);
        graphics.fill(x, y, x + WIDTH, y + 1, Dress.BRASS);
        graphics.fill(x, y + tall - 1, x + WIDTH, y + tall, Dress.BRASS);
        graphics.drawString(font, "Premiers pas", x + MARGIN, y + 6, Dress.GOLD);
        String count = step.number() + " sur " + FirstStep.values().length;
        graphics.drawString(font, count, x + WIDTH - MARGIN - font.width(count), y + 6, Dress.PALE);
        int line = y + 18;
        for (var text : hint) {
            graphics.drawString(font, text, x + MARGIN, line, Dress.CREAM);
            line += 10;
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
        graphics.drawString(font, font.plainSubstrByWidth(target.name(), WIDTH - 32), x + 26, line + 2, Dress.GOLD);
        graphics.drawString(font, far < THERE ? "Vous y êtes."
            : WreckSite.direction((int) Math.round(dx), (int) Math.round(dz)), x + 26, line + 12, Dress.PALE);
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
