package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.client.dress.Look;
import fr.gabinsimond.waterline.mc.client.dress.Palette;
import fr.gabinsimond.waterline.mc.net.SightView;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** La fiche du navire visé, dans l'ombre à droite de la lunette : le navire, lui, reste entier. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT)
public final class SpyglassClient {

    private static final int WIDTH = 120;
    private static final int MARGIN = 8;
    private static final int LINE = 11;

    /** Une vague qui cache le navire un instant ne fait pas clignoter la fiche. En millisecondes. */
    private static final long LINGER = 700;

    private static SightView sight = SightView.NOTHING;
    private static long lost;

    private SpyglassClient() {}

    public static void receive(SightView view) {
        if (view.title().isEmpty()) {
            lost = System.currentTimeMillis();
        } else {
            sight = view;
            lost = Long.MAX_VALUE;
        }
    }

    @SubscribeEvent
    static void left(ClientPlayerNetworkEvent.LoggingOut event) {
        sight = SightView.NOTHING;
        lost = 0;
    }

    private static void draw(ForgeGui gui, GuiGraphics graphics, float partial, int width, int height) {
        Minecraft minecraft = Minecraft.getInstance();
        if (sight.title().isEmpty() || minecraft.player == null || !minecraft.player.isScoping()
                || minecraft.options.hideGui || minecraft.screen != null
                || sight.distance() > 16 * (1 + minecraft.options.getEffectiveRenderDistance())
                || lost != Long.MAX_VALUE && System.currentTimeMillis() - lost > LINGER) {
            return;
        }
        boolean gauge = sight.flooded() > 0;
        // Un texte vide rend zéro ligne.
        var hint = minecraft.font.split(Look.text(sight.hint()), WIDTH - 2 * MARGIN);
        int hints = hint.isEmpty() ? 0 : hint.size() * LINE + 4;
        int tall = 36 + (1 + sight.lines().size()) * LINE + (gauge ? 7 : 0) + hints;
        // Sous le cadran du vent, et à côté de la barre d'objets.
        int x = width - WIDTH - 2;
        int y = Math.max(2, height - tall - 4);
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 200); // devant le chat, qui peut arriver jusque-là
        Look.card(graphics, x, y, WIDTH, tall);
        Look.draw(graphics, Look.strong(Look.clip(sight.title(), WIDTH - 2 * MARGIN - 4)), x + MARGIN, y + 7,
            sight.mood() < 0 ? Look.CORAL : sight.mood() > 0 ? Look.GREEN : Look.GOLD);
        Look.draw(graphics, Look.text(Look.clip(sight.kind(), WIDTH - 2 * MARGIN)), x + MARGIN, y + 18, Palette.mist());
        Look.rule(graphics, x + MARGIN, y + 29, WIDTH - 2 * MARGIN);
        int line = y + 33;
        List<SightView.Line> lines = new ArrayList<>(sight.lines());
        lines.add(0, new SightView.Line("Distance", sight.distance() + " blocs", 0));
        for (SightView.Line one : lines) {
            Look.draw(graphics, Look.text(one.label()), x + MARGIN, line, Palette.mist());
            Look.drawRight(graphics, Look.strong(one.value()), x + WIDTH - MARGIN, line,
                one.mood() < 0 ? Look.CORAL : one.mood() > 0 ? Look.GREEN : Look.SAIL);
            line += LINE;
        }
        if (gauge) {
            // L'eau dans les cales : la jauge se remplit comme le navire.
            int room = WIDTH - 2 * MARGIN;
            graphics.fill(x + MARGIN, line + 1, x + MARGIN + room, line + 4, Palette.shade());
            graphics.fill(x + MARGIN, line + 1, x + MARGIN + Math.round(room * sight.flooded() / 100f), line + 4, Look.CORAL);
            line += 7;
        }
        for (var words : hint) {
            graphics.drawString(minecraft.font, words, x + MARGIN, line + 2, Palette.mist(), false);
            line += LINE;
        }
        graphics.pose().popPose();
    }

    /** Ce qui s'enregistre au chargement du mod. */
    @Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    static final class SpyglassSetup {

        private SpyglassSetup() {}

        @SubscribeEvent
        static void overlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("longue_vue", SpyglassClient::draw);
        }
    }
}
