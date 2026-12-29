package fr.gabinsimond.waterline.mc.client.season;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.gabinsimond.waterline.core.season.Career.Worn;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.season.GreatFlag;
import fr.gabinsimond.waterline.mc.season.SeasonFlags;
import fr.gabinsimond.waterline.mc.season.SeasonRegistry;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3d;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Le grand pavillon : une hampe sculptée, et une étoffe qui ondule. Au mât d'un navire, elle file à l'opposé de
 * la route ; à l'arrêt, elle suit une brise qui tourne lentement, la même pour tous.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class FlagRenderer implements BlockEntityRenderer<GreatFlag> {

    /** L'étoffe, en points : longueur, hauteur, largeur d'un pli, et la hauteur de son bas sur la hampe. */
    private static final int LONG = 60;
    private static final int TALL = 36;
    private static final int FOLD = 2;
    private static final int LOW = 9;

    /** Au mât, il doit se lire du pont d'un autre navire. */
    private static final float GREAT = 1.5f;

    /** La brise, en blocs par seconde : un navire lancé l'emporte. */
    private static final double BREEZE = 2.5;

    public static final IClientItemExtensions ITEM = new IClientItemExtensions() {

        private InHand drawing;

        @Override
        public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            if (drawing == null) {
                drawing = new InHand();
            }
            return drawing;
        }
    };

    private final ModelPart pole;

    private FlagRenderer(BlockEntityRendererProvider.Context context) {
        pole = context.bakeLayer(Sculpture.layer("hampe"));
    }

    @SubscribeEvent
    public static void flag(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(SeasonRegistry.FLAG_ENTITY.get(), FlagRenderer::new);
    }

    @Override
    public void render(GreatFlag flag, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        float time = flag.getLevel().getGameTime() % 72_000 + partial;
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotation(heading(flag, time)));
        pose.scale(GREAT, GREAT, GREAT);
        draw(pole, flag.piece(), pose, buffers, light, time + Math.floorMod(flag.getBlockPos().asLong(), 97));
        pose.popPose();
    }

    private static float heading(GreatFlag flag, float time) {
        double angle = 0.7 + 0.5 * Math.sin(time * Math.PI / 3600) + 0.06 * Math.sin(time * 0.021);
        Vector3d way = new Vector3d(Math.cos(angle), 0, Math.sin(angle)).mul(BREEZE);
        Ship ship = VSGameUtilsKt.getShipManagingPos(flag.getLevel(), flag.getBlockPos());
        if (ship != null) {
            way.sub(ship.getVelocity());
            ship.getTransform().getShipToWorldRotation().transformInverse(way);
        }
        float aim = (float) Math.atan2(-way.z, way.x);
        long now = Util.getMillis();
        float given = Mth.clamp((now - flag.drawn) / 1200f, 0, 1);
        flag.drawn = now;
        float turn = Float.isNaN(flag.heading) ? 0 : Mth.wrapDegrees((aim - flag.heading) * Mth.RAD_TO_DEG);
        flag.heading = Float.isNaN(flag.heading) ? aim : flag.heading + turn * Mth.DEG_TO_RAD * given;
        return flag.heading;
    }

    /** L'étoffe déborde du bloc : le voir ne suffit pas pour savoir s'il faut la dessiner. */
    @Override
    public boolean shouldRenderOffScreen(GreatFlag flag) {
        return true;
    }

    /** Un pavillon se reconnaît de loin. */
    @Override
    public int getViewDistance() {
        return 192;
    }

    // ------------------------------------------------------------------ dessiner

    private static String cloth(Worn piece) {
        return "pavillon_crane";
    }

    /** Debout sur l'origine, l'étoffe vers l'est. */
    static void draw(ModelPart pole, Worn piece, PoseStack pose, MultiBufferSource buffers, int light, float time) {
        pose.pushPose();
        pose.translate(0, 1.5, 0);
        pose.scale(-1, -1, 1);
        Sculpture.draw(pole, "hampe", pose, buffers, light);
        pose.popPose();
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutout(Sculpture.texture(cloth(piece))));
        for (int x = 0; x < LONG; x += FOLD) {
            for (int y = 0; y < TALL; y += TALL / 3) {
                for (boolean back : new boolean[] {false, true}) {
                    int near = back ? x + FOLD : x;
                    int far = back ? x : x + FOLD;
                    point(out, pose, near, y, time, light, back);
                    point(out, pose, far, y, time, light, back);
                    point(out, pose, far, y + TALL / 3, time, light, back);
                    point(out, pose, near, y + TALL / 3, time, light, back);
                }
            }
        }
    }

    private static float wave(float x, float y, float time) {
        float free = x / LONG;
        return (float) (Math.pow(free, 0.75) * (4.6 * Math.sin(x * 0.17 - time * 0.33 + y * 0.03)
            + 1.6 * Math.sin(x * 0.31 - time * 0.47 - y * 0.06)));
    }

    private static void point(VertexConsumer out, PoseStack pose, int x, int y, float time, int light, boolean back) {
        float z = wave(x, y, time);
        float slope = (wave(x + 1, y, time) - wave(Math.max(0, x - 1), y, time)) / 2;
        float droop = 5f * x * x / (LONG * LONG) + 0.8f * (float) Math.sin(x * 0.12 - time * 0.2);
        // Le creux d'un pli est à l'ombre : la lumière du jeu seule l'écrase.
        float shade = Mth.clamp(0.9f + 0.32f * (back ? -slope : slope), 0.62f, 1);
        float side = back ? -1 : 1;
        float length = Mth.sqrt(slope * slope + 1);
        out.vertex(pose.last().pose(), (x + 1) / 16f, (LOW + y - droop * Math.min(1, x / 8f)) / 16f, z / 16f)
            .color(shade, shade, shade, 1).uv(x / (float) LONG, 1 - y / (float) TALL)
            .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
            .normal(pose.last().normal(), -slope / length * side, 0.25f, side / length).endVertex();
    }

    /** Entier dans une case ou un cadre ; dans la main, on le tient par la hampe. */
    private static final class InHand extends BlockEntityWithoutLevelRenderer {

        private ModelPart pole;

        InHand() {
            super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
        }

        @Override
        public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose,
                                 MultiBufferSource buffers, int light, int overlay) {
            if (pole == null) {
                pole = Minecraft.getInstance().getEntityModels().bakeLayer(Sculpture.layer("hampe"));
            }
            boolean held = context.firstPerson() || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            pose.pushPose();
            pose.translate(held ? 0.5 : 0.5 - 1.75, held ? 0 : 0.5 - 1.8, 0.5);
            draw(pole, SeasonFlags.read(stack), pose, buffers, light, Util.getMillis() / 50f % 72_000);
            pose.popPose();
        }
    }
}
