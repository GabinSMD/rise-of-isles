package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.client.dress.Look;
import fr.gabinsimond.waterline.mc.client.dress.Palette;
import fr.gabinsimond.waterline.mc.net.LockView;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** La serrure qu'on force : une carte sous le viseur, et une jauge qui se remplit tant qu'on reste devant. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class LockClient {

    private static final int WIDTH = 138;
    private static final int TALL = 42;
    private static final int PAD = 9;
    private static final int GAUGE = 4;

    /** Le temps de lire la fin, en millisecondes. */
    private static final long READ = 3000;
    /** Sans nouvelle du serveur depuis ce temps, c'est qu'on ne force plus rien. */
    private static final long SILENCE = 1500;

    private static LockView view;
    private static long since;

    private LockClient() {}

    public static void receive(LockView told) {
        view = told;
        since = Util.getMillis();
    }

    @SubscribeEvent
    static void overlays(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("serrure", LockClient::draw);
    }

    private static void draw(ForgeGui gui, GuiGraphics graphics, float partial, int width, int height) {
        Minecraft minecraft = Minecraft.getInstance();
        if (view == null || minecraft.player == null) {
            view = null;
            return;
        }
        long age = Util.getMillis() - since;
        boolean forcing = view.stage() == LockView.Stage.FORCING;
        if (age > (forcing ? SILENCE : READ)) {
            view = null;
            return;
        }
        if (minecraft.options.hideGui || minecraft.screen != null) {
            return;
        }
        int x = (width - WIDTH) / 2;
        int y = height / 2 + 32; // sous le coffre, au-dessus des cœurs
        Look.card(graphics, x, y, WIDTH, TALL);
        switch (view.stage()) {
            case FORCING -> {
                float part = Mth.clamp(view.part() + age / 50f / Math.max(1, view.ticks()), 0, 1);
                words(graphics, x, y, "Serrure", "Restez devant", Look.SAIL);
                Look.drawRight(graphics, Look.strong((int) (part * 100) + " %"), x + WIDTH - PAD, y + 8, Look.GOLD);
                gauge(graphics, x, y, part, Look.GOLD);
            }
            case BURST -> {
                int minutes = view.ticks() / 1200;
                words(graphics, x, y, "La serrure cède", minutes > 0 ? "Ouvert à tous, " + minutes + " min" : "Ouvert à tous",
                    Look.GREEN);
                gauge(graphics, x, y, 1, Look.GREEN);
            }
            case DROPPED -> {
                words(graphics, x, y, "Serrure lâchée", "Tout est à refaire", Look.CORAL);
                gauge(graphics, x, y, 0, Look.CORAL);
            }
        }
    }

    private static void words(GuiGraphics graphics, int x, int y, String title, String below, int colour) {
        Look.draw(graphics, Look.strong(title), x + PAD, y + 8, colour);
        Look.draw(graphics, Look.text(below), x + PAD, y + 20, Palette.mist());
    }

    private static void gauge(GuiGraphics graphics, int x, int y, float part, int colour) {
        int wide = WIDTH - 2 * PAD;
        int top = y + TALL - PAD + 1;
        graphics.fill(x + PAD, top, x + PAD + wide, top + GAUGE, Palette.glass(0x28, Look.SAIL));
        graphics.fill(x + PAD, top, x + PAD + Math.round(part * wide), top + GAUGE, colour);
    }
}
