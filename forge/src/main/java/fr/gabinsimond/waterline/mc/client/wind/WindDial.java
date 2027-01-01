package fr.gabinsimond.waterline.mc.client.wind;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import fr.gabinsimond.waterline.core.sea.Pilot;
import fr.gabinsimond.waterline.core.sea.Wind;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.client.ClientSettings;
import fr.gabinsimond.waterline.mc.client.dress.Look;
import fr.gabinsimond.waterline.mc.client.dress.Palette;
import fr.gabinsimond.waterline.mc.client.season.Breeze;
import fr.gabinsimond.waterline.mc.net.WindView;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;
import org.valkyrienskies.core.api.ships.ClientShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Le vent dans le coin de l'écran, dès qu'on est à bord : le navire vu d'en haut, et
 * la flèche du vent. Rien à régler : dorée, elle dit qu'il pousse. Le haut du cadran est là où l'on regarde.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class WindDial {

    private static final ResourceLocation SHEET = new ResourceLocation(Waterline.MOD_ID, "textures/gui/vent.png");
    private static final int SHEET_SIZE = 64;

    public static final int WIDTH = 138;
    public static final int TALL = 45;
    public static final int RING = 37;
    public static final int WORDS = 46;

    /** Une rangée d'effets de potion, dans le même coin. */
    private static final int EFFECTS = 26;

    private WindDial() {}

    @SubscribeEvent
    static void overlays(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("vent", WindDial::draw);
    }

    /** Le navire que ce joueur a sous les pieds, ou {@code null}. */
    @Nullable
    static ClientShip ship(ClientLevel level, WindView told) {
        return told == null || told.ship() == WindView.ASHORE ? null
            : VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips().getById(told.ship());
    }

    private static void draw(ForgeGui gui, GuiGraphics graphics, float partial, int width, int height) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.options.hideGui || minecraft.options.renderDebug || !ClientSettings.WIND.get()
                || minecraft.screen != null && !(minecraft.screen instanceof ChatScreen)) {
            return;
        }
        WindView told = Breeze.told();
        ClientShip ship = ship(minecraft.level, told);
        if (ship == null) {
            return;
        }
        Vector3d ahead = ship.getRenderTransform().getShipToWorld()
            .transformDirection(new Vector3d(told.bow().x(), 0, told.bow().z()));
        double heading = Pilot.bearing(ahead.x, ahead.z);
        Wind wind = Breeze.now();
        boolean helped = told.helps() && wind.astern(heading) > 0.5;
        int colour = helped ? Look.GOLD : Look.SAIL;

        int x = width - WIDTH - 4;
        int y = 4 + below(player);
        Look.card(graphics, x, y, WIDTH, TALL);
        double view = Math.toRadians(player.getViewYRot(partial) + 180);
        dial(graphics, x + 4 + RING / 2f, y + 4 + RING / 2f, (float) (heading - view),
            (float) (wind.toward() - view), (float) wind.force(), colour);
        Look.draw(graphics, Look.strong(wind.side(heading)), x + WORDS, y + 9, colour);
        String below = Breeze.storm() > 0.3 ? "Tempête" : wind.title();
        Look.draw(graphics, Look.text(helped ? below + ", on file" : below), x + WORDS, y + 24,
            Breeze.storm() > 0.3 ? Look.CORAL : Palette.mist());
    }

    /** Où poser la carte suivante de ce coin : sous le vent s'il se montre, sinon à sa place. */
    public static int under(LocalPlayer player) {
        boolean shown = ClientSettings.WIND.get() && ship(player.clientLevel, Breeze.told()) != null;
        return 4 + below(player) + (shown ? TALL + 3 : 0);
    }

    /** Le même cadran pour une autre carte : une flèche au bord, qui montre le dehors au lieu de taper vers le milieu. */
    public static void pointer(GuiGraphics graphics, int x, int y, float way, int colour) {
        RenderSystem.enableBlend();
        float middle = 4 + RING / 2f;
        piece(graphics, x + middle, y + middle, 0, 0, 0, 0, RING, RING, Look.SAIL);
        piece(graphics, x + middle, y + middle, way, -12.5f - (float) Math.abs(Math.sin(Util.getMillis() / 250.0)), 52, 0, 9, 9, colour);
        graphics.setColor(1, 1, 1, 1);
    }

    /** Les effets de potion occupent ce coin, les bons au-dessus des mauvais. */
    private static int below(LocalPlayer player) {
        int rows = 0;
        for (MobEffectInstance effect : player.getActiveEffects()) {
            if (effect.showIcon()) {
                rows = Math.max(rows, effect.getEffect().isBeneficial() ? 1 : 2);
            }
        }
        return rows * EFFECTS;
    }

    private static void dial(GuiGraphics graphics, float x, float y, float ship, float wind, float force, int colour) {
        RenderSystem.enableBlend();
        piece(graphics, x, y, 0, 0, 0, 0, RING, RING, Look.SAIL);
        piece(graphics, x, y, ship, 0, 40, 0, 9, 19, Look.SAIL);
        // Elle vient du bord et tape vers le navire, d'autant plus vite qu'il vente.
        float step = Util.getMillis() % 100_000 / 1000f * (0.6f + force) % 1;
        piece(graphics, x, y, wind, 13.5f - 3 * step, 52, 0, 9, 9, colour);
        graphics.setColor(1, 1, 1, 1);
    }

    /** Un morceau de la planche, tourné autour du milieu du cadran, puis reculé de {@code out}. */
    private static void piece(GuiGraphics graphics, float x, float y, float turn, float out, int u, int v, int wide, int tall,
                              int colour) {
        graphics.setColor((colour >> 16 & 255) / 255f, (colour >> 8 & 255) / 255f, (colour & 255) / 255f, 1);
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().mulPose(Axis.ZP.rotation(turn));
        graphics.pose().translate(-wide / 2f, out - tall / 2f, 0);
        graphics.blit(SHEET, 0, 0, u, v, wide, tall, SHEET_SIZE, SHEET_SIZE);
        graphics.pose().popPose();
    }
}
