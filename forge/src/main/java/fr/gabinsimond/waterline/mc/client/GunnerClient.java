package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.core.gunnery.LoadingCycle;
import fr.gabinsimond.waterline.core.gunnery.LoadingCycle.Stage;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.gunnery.CannonBlock;
import fr.gabinsimond.waterline.mc.gunnery.CannonBlockEntity;
import fr.gabinsimond.waterline.mc.gunnery.CannonFiring;
import fr.gabinsimond.waterline.mc.gunnery.GunnerSeat;
import fr.gabinsimond.waterline.mc.gunnery.GunneryRegistry;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/** Ce que voit et fait le canonnier assis : la détente, et le panneau de la pièce. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT)
public final class GunnerClient {

    private static final Style TITLE =
        Style.EMPTY.withFont(new ResourceLocation(Waterline.MOD_ID, "title"));

    private static final int WIDTH = 112;
    private static final int HEIGHT = 74;
    private static final int NAVY = 0xE0162433;
    private static final int BRASS = 0xFFC08F3C;
    private static final int LABEL = 0xFF9AA7B4;
    private static final int CREAM = 0xFFF1E8D5;
    private static final int GOLD = 0xFFF2C876;
    private static final int READY = 0xFF6FCF6A;
    private static final int WAIT = 0xFFE8A04A;

    /** Portée de l'estimation de distance, en blocs. Au-delà, on tire à l'œil. */
    private static final double SIGHT = 128.0;

    /** Entre deux pressions, en ticks : garder le bouton enfoncé n'envoie pas une rafale. */
    private static final int TRIGGER_REST = 10;

    private static long lastPull;
    private static long lastLook;
    private static String distance = "";

    private GunnerClient() {}

    @SubscribeEvent
    public static void onClick(InputEvent.InteractionKeyMappingTriggered event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !(event.isAttack() || event.isUseItem())
                || GunnerSeat.gunOf(player).isEmpty()) {
            return;
        }
        if (event.isUseItem() && !CannonBlock.tool(player.getMainHandItem())) {
            return; // une planche, un sabre : le geste ordinaire
        }
        event.setSwingHand(false);
        event.setCanceled(true);
        long now = player.level().getGameTime();
        if (event.isUseItem()) {
            // Le jeu appelle une fois par main : une seule compte.
            if (event.getHand() == InteractionHand.MAIN_HAND) {
                WaterlineNetwork.orderGun(false);
            }
        } else if (Math.abs(now - lastPull) >= TRIGGER_REST) {
            lastPull = now;
            WaterlineNetwork.orderGun(true);
        }
    }

    private static void draw(ForgeGui gui, GuiGraphics graphics, float partial,
                             int width, int height) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.options.hideGui) {
            return;
        }
        GunnerSeat.gunOf(player).ifPresent(pos -> {
            if (player.level().getBlockEntity(pos) instanceof CannonBlockEntity gun) {
                panel(graphics, width - WIDTH - 6, height / 2 - HEIGHT, player, gun);
            }
        });
    }

    private static void panel(GuiGraphics graphics, int x, int y, LocalPlayer player,
                              CannonBlockEntity gun) {
        var font = Minecraft.getInstance().font;
        graphics.fill(x, y, x + WIDTH, y + HEIGHT, NAVY);
        graphics.fill(x + 1, y + 1, x + WIDTH - 1, y + 2, BRASS);
        graphics.fill(x + 1, y + HEIGHT - 2, x + WIDTH - 1, y + HEIGHT - 1, BRASS);
        Component title = Component.literal("Canon").withStyle(TITLE);
        graphics.drawString(font, title, x + (WIDTH - font.width(title)) / 2, y + 5, GOLD);

        LoadingCycle cycle = gun.cycle();
        long now = player.level().getGameTime();
        double elevation = Math.toDegrees(CannonFiring.aim(player,
            gun.getBlockState().getValue(CannonBlock.FACING)).elevation());
        long wait = cycle.readyAtTick() - now;
        boolean ready = cycle.stage() == Stage.LOADED && wait <= 0;
        String state = switch (cycle.stage()) {
            case FOUL -> "À nettoyer";
            case CLEAN -> "Vide";
            case CHARGED -> "Sans boulet";
            case LOADED -> wait > 0 ? "Chaud, " + (wait + 19) / 20 + " s" : "Prêt";
        };
        line(graphics, x, y + 27, "Poudre", cycle.charges() + " sur 3", CREAM);
        line(graphics, x, y + 38, "Hausse", Math.round(elevation) + "°", CREAM);
        line(graphics, x, y + 49, "Distance", look(player, now), CREAM);
        line(graphics, x, y + 60, "État", state, ready ? READY : WAIT);
    }

    private static void line(GuiGraphics graphics, int x, int y, String label, String value,
                             int colour) {
        var font = Minecraft.getInstance().font;
        graphics.drawString(font, label, x + 6, y, LABEL);
        graphics.drawString(font, value, x + WIDTH - 6 - font.width(value), y, colour);
    }

    /** Cinq fois par seconde suffit : le rayon traverse le monde et chaque navire. */
    private static String look(LocalPlayer player, long now) {
        if (now - lastLook >= 4 || now < lastLook) {
            lastLook = now;
            HitResult hit = player.pick(SIGHT, 1.0f, true);
            Vec3 eye = player.getEyePosition();
            Vec3 at = hit.getLocation();
            distance = hit.getType() == HitResult.Type.MISS ? "au loin"
                : Math.round(Math.sqrt(VSGameUtilsKt.squaredDistanceBetweenInclShips(
                    player.level(), eye.x, eye.y, eye.z, at.x, at.y, at.z))) + " blocs";
        }
        return distance;
    }

    /** Ce qui s'enregistre au chargement du mod. */
    @Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.MOD)
    static final class Setup {

        private Setup() {}

        @SubscribeEvent
        static void renderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(GunneryRegistry.CANNONBALL.get(),
                context -> new ThrownItemRenderer<>(context, 1.0f, false));
        }

        @SubscribeEvent
        static void overlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("canon", GunnerClient::draw);
        }
    }
}
