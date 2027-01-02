package fr.gabinsimond.waterline.mc.client.season;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.gabinsimond.waterline.core.season.Career.Worn;
import fr.gabinsimond.waterline.core.season.Reward;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.isle.FlagMastBlock;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3d;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Le grand pavillon : une hampe sculptée, et une étoffe qui ondule. Au mât d'un navire, elle file à l'opposé de
 * la route ; à l'arrêt, elle suit le vent.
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

    /** Sur une île, il part du haut du mât : l'étoffe passe au-dessus des têtes. */
    private static final float MAST = 2;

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
        BlockState state = flag.getBlockState();
        boolean mast = state.hasProperty(FlagMastBlock.FLAG);
        if (mast && state.getValue(FlagMastBlock.FLAG) == FlagMastBlock.Flag.NONE) {
            return;
        }
        float time = flag.getLevel().getGameTime() % 72_000 + partial;
        pose.pushPose();
        pose.translate(0.5, mast ? MAST : 0, 0.5);
        pose.mulPose(Axis.YP.rotation(heading(flag, time)));
        pose.scale(GREAT, GREAT, GREAT);
        String cloth = mast ? "pavillon_" + GreatFlag.PLAIN + state.getValue(FlagMastBlock.FLAG).getSerializedName()
            : !flag.cloth().isEmpty() ? "pavillon_" + flag.cloth()
            : flag.pirate() ? JOLLY : flag.marine() ? ROYAL : cloth(flag.piece());
        draw(pole, cloth, pose, buffers, light, time + Math.floorMod(flag.getBlockPos().asLong(), 97));
        pose.popPose();
    }

    private static float heading(GreatFlag flag, float time) {
        Vector3d way = Breeze.apparent(VSGameUtilsKt.getShipManagingPos(flag.getLevel(), flag.getBlockPos()), time);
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

    /** Le pavillon des pirates. Ceux qu'on gagne ont leur saison et leur façon. */
    private static final String JOLLY = "pavillon_crane";
    private static final String ROYAL = "pavillon_marine";

    /** Des étoffes sont dessinées pour douze saisons : ensuite, on recommence, et le nom seul porte le numéro. */
    private static final int SEASONS = 12;

    static String cloth(Worn piece) {
        if (piece.reward() == Reward.PAVILLON_SANS_NOM) {
            return "pavillon_sans_nom";
        }
        String make = switch (piece.reward()) {
            case PAVILLON_GALONNE -> "galonne";
            case PAVILLON_LEGENDE -> "legende";
            case PAVILLON_ROI -> "roi";
            default -> "simple";
        };
        return "pavillon_" + (Math.floorMod(piece.season() - 1, SEASONS) + 1) + "_" + make;
    }

    /** Debout sur l'origine, l'étoffe vers l'est. */
    static void draw(ModelPart pole, String cloth, PoseStack pose, MultiBufferSource buffers, int light, float time) {
        pose.pushPose();
        pose.translate(0, 1.5, 0);
        pose.scale(-1, -1, 1);
        Sculpture.draw(pole, "hampe", pose, buffers, light);
        pose.popPose();
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutout(Sculpture.texture(cloth)));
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
        float droop = 5f * Breeze.slack() * x * x / (LONG * LONG) + 0.8f * (float) Math.sin(x * 0.12 - time * 0.2);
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
            draw(pole, cloth(SeasonFlags.read(stack)), pose, buffers, light, Util.getMillis() / 50f % 72_000);
            pose.popPose();
        }
    }
}
