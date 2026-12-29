package fr.gabinsimond.waterline.mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.gabinsimond.waterline.core.sea.Tentacle;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.sea.Beast;
import fr.gabinsimond.waterline.mc.sea.KrakenArm;
import fr.gabinsimond.waterline.mc.sea.KrakenHead;
import fr.gabinsimond.waterline.mc.sea.SeaRegistry;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Le corps du kraken, bâti comme une créature de Minecraft : des cubes, et une peau à gros pixels peinte par
 * {@code scripts/peindre_kraken.py}. Un tentacule est une file de cubes qui suit la courbe de {@link Tentacle}.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class KrakenClient {

    private static final ResourceLocation ARM = sheet("tentacule");
    private static final ResourceLocation HEAD = sheet("tete");
    private static final ResourceLocation GLOW = sheet("tete_lueur");

    /** Le côté d'un pixel de sa peau, en blocs : celui du ghast, l'autre géant du jeu. */
    private static final float PIXEL = 4.5f / 16;

    private KrakenClient() {}

    private static ResourceLocation sheet(String name) {
        return new ResourceLocation(Waterline.MOD_ID, "textures/entity/kraken/" + name + ".png");
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(SeaRegistry.KRAKEN_ARM.get(), ArmRenderer::new);
        event.registerEntityRenderer(SeaRegistry.KRAKEN.get(), HeadRenderer::new);
    }

    /** Sous l'eau il ferait noir : on prend la lumière qui tombe sur les vagues, au-dessus. */
    private static int daylight(Beast beast) {
        int light = LevelRenderer.getLightColor(beast.level(), BlockPos.containing(beast.getX(), beast.getY() + 4, beast.getZ()));
        return LightTexture.pack(Math.max(2, LightTexture.block(light)), LightTexture.sky(light));
    }

    private static int bruise(Beast beast) {
        return OverlayTexture.pack(OverlayTexture.u(0), OverlayTexture.v(beast.hurtTime > 0 && !beast.isDeadOrDying()));
    }

    // ------------------------------------------------------------------ les tentacules

    /** Une ligne de l'espace, d'un paramètre entre 0 et 1. */
    private interface Line {
        Vector3f at(float u);
    }

    /** Une file de cubes, de plus en plus minces, ventouses dessous. */
    private static final class Limb {

        private static final int WIDEST = 12;
        /** La longueur d'un cube sur la planche. En jeu il s'étire un peu pour rejoindre le suivant. */
        private static final int LONG = 12;
        /** Où chaque largeur est peinte, de 0 à 12. Les mêmes places que dans {@code peindre_kraken.py}. */
        private static final int[][] SHEET = {{}, {}, {48, 46}, {36, 46}, {20, 46}, {0, 46}, {100, 24}, {72, 24}, {40, 24},
            {92, 0}, {0, 24}, {48, 0}, {0, 0}};

        private final ModelPart[] cubes = new ModelPart[WIDEST + 1];

        Limb() {
            for (int wide = 2; wide <= WIDEST; wide++) {
                MeshDefinition mesh = new MeshDefinition();
                CubeListBuilder cube = CubeListBuilder.create().texOffs(SHEET[wide][0], SHEET[wide][1])
                    .addBox(-wide / 2f, -LONG, -wide / 2f, wide, LONG, wide);
                if (wide >= 5) {
                    int cup = wide >= 9 ? 3 : 2;
                    cube.texOffs(cup == 3 ? 64 : 72, 46);
                    for (int row = 0; row < 2; row++) {
                        for (int side = -1; side <= 1; side += 2) {
                            cube.addBox(side * wide / 4f - cup / 2f, -LONG + 1.5f + 6 * row, -wide / 2f - 1, cup, cup, 1);
                        }
                    }
                }
                mesh.getRoot().addOrReplaceChild("cube", cube, PartPose.ZERO);
                cubes[wide] = LayerDefinition.create(mesh, 128, 64).bakeRoot();
            }
        }

        /**
         * @param girth la largeur à la racine, en blocs
         * @param right une direction en travers de la courbe, constante : le dessous ne tourne donc jamais d'un coup
         */
        void draw(PoseStack pose, VertexConsumer ink, int light, int overlay, Line line, float girth, Vector3f right, int count) {
            Vector3f from = line.at(0);
            for (int i = 0; i < count; i++) {
                Vector3f to = line.at((i + 1f) / count);
                Vector3f way = new Vector3f(to).sub(from);
                float gap = way.length();
                way.normalize();
                float broad = girth * (float) (Tentacle.radius((i + 0.5) / count) / Tentacle.radius(0));
                int wide = Mth.clamp(Math.round(broad / PIXEL), 2, WIDEST);
                float reach = gap + 0.3f * broad; // il mord sur ses voisins, pour que les coudes ne bâillent pas
                Vector3f under = new Vector3f(way).cross(right).normalize();

                pose.pushPose();
                pose.translate(from.x - 0.15f * broad * way.x, from.y - 0.15f * broad * way.y, from.z - 0.15f * broad * way.z);
                Vector3f down = new Vector3f(way).negate();
                Vector3f back = new Vector3f(under).negate();
                pose.mulPose(new Quaternionf().setFromNormalized(new Matrix3f(new Vector3f(down).cross(back), down, back)));
                float across = broad * 16 / wide;
                pose.scale(across, reach * 16 / LONG, across);
                cubes[wide].render(pose, ink, light, overlay);
                pose.popPose();
                from = to;
            }
        }
    }

    private static final class ArmRenderer extends EntityRenderer<KrakenArm> {

        private final Limb limb = new Limb();

        ArmRenderer(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public void render(KrakenArm arm, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            Vector3f aim = arm.aim();
            float far = Math.max(0.01f, (float) Math.hypot(aim.x, aim.z));
            Tentacle shape = arm.shape();
            float age = arm.tickCount + partial + arm.getId() * 40;
            Vector3f right = new Vector3f(-aim.z / far, 0, aim.x / far);
            Line line = u -> {
                double[] at = shape.at(u, partial);
                // Un frisson qui court jusqu'à la pointe.
                float ripple = 0.55f * u * u * Mth.sin(age * 0.11f - u * 9);
                return new Vector3f((float) at[0] + ripple * right.x, (float) at[1], (float) at[2] + ripple * right.z);
            };
            limb.draw(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(ARM)), daylight(arm), bruise(arm), line,
                2 * (float) Tentacle.radius(0), right, 18);
        }

        @Override
        public ResourceLocation getTextureLocation(KrakenArm arm) {
            return ARM;
        }
    }

    // ------------------------------------------------------------------ la tête

    private static final class HeadRenderer extends EntityRenderer<KrakenHead> {

        private final Limb limb = new Limb();
        private final ModelPart body;
        private final ModelPart mantle;
        private final ModelPart crest;
        private final ModelPart[] fins;
        private final ModelPart[] eyes;
        private final ModelPart[] brows;

        HeadRenderer(EntityRendererProvider.Context context) {
            super(context);
            ModelPart root = plans().bakeRoot();
            body = root.getChild("body");
            mantle = body.getChild("mantle");
            crest = mantle.getChild("crest");
            fins = new ModelPart[] {crest.getChild("fin_right"), crest.getChild("fin_left")};
            eyes = new ModelPart[] {root.getChild("eye_right"), root.getChild("eye_left")};
            brows = new ModelPart[] {body.getChild("brow_right"), body.getChild("brow_left")};
        }

        /** Comme les plans du jeu : en pixels, le haut vers les y négatifs, le visage vers les z négatifs. */
        private static LayerDefinition plans() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-15, -26, -14, 30, 30, 28), PartPose.ZERO);
            PartDefinition mantle = body.addOrReplaceChild("mantle", CubeListBuilder.create()
                .texOffs(0, 58).addBox(-20, -28, -18, 40, 28, 36)
                // Des bernaches.
                .texOffs(206, 110).addBox(9, -9, -20, 4, 4, 2).addBox(13, -14, -20, 4, 4, 2)
                .addBox(-17, -23, -20, 4, 4, 2).addBox(5, -20, -20, 4, 4, 2),
                PartPose.offsetAndRotation(0, -25, 2, -0.16f, 0, 0));
            for (int i = -2; i <= 2; i++) {
                mantle.addOrReplaceChild("spike" + i, CubeListBuilder.create().texOffs(194, 110).addBox(-1.5f, -7, -1.5f, 3, 8, 3),
                    PartPose.offsetAndRotation(i * 8, -28, -15, 0.35f, 0, i * 0.14f));
            }
            PartDefinition crest = mantle.addOrReplaceChild("crest", CubeListBuilder.create()
                .texOffs(116, 0).addBox(-15, -18, -14, 30, 18, 28), PartPose.offsetAndRotation(0, -27, 2, -0.16f, 0, 0));
            crest.addOrReplaceChild("tip", CubeListBuilder.create()
                .texOffs(152, 58).addBox(-8, -12, -8, 16, 12, 16), PartPose.offsetAndRotation(0, -17, 2, -0.2f, 0, 0));
            for (int side = -1; side <= 1; side += 2) {
                String name = side < 0 ? "_right" : "_left";
                crest.addOrReplaceChild("fin" + name, CubeListBuilder.create().texOffs(152, 86).mirror(side < 0)
                    .addBox(side < 0 ? -14 : 0, -18, -1, 14, 22, 2)
                    .texOffs(220, 86).addBox(side < 0 ? -24 : 14, -14, -1, 10, 14, 2), PartPose.offset(side * 14, 0, 0));
                root.addOrReplaceChild("eye" + name, CubeListBuilder.create().texOffs(188, 86).mirror(side < 0)
                    .addBox(-4.5f, -4.5f, -3, 9, 9, 6), PartPose.offsetAndRotation(side * 9, -15, -13.5f, 0, -side * 0.2f, 0));
                body.addOrReplaceChild("brow" + name, CubeListBuilder.create().texOffs(152, 110)
                    .addBox(-6, -4, -4.5f, 12, 4, 9), PartPose.offsetAndRotation(side * 9, -18, -14.5f, 0, -side * 0.2f, 0));
            }
            return LayerDefinition.create(mesh, 256, 128);
        }

        @Override
        public void render(KrakenHead head, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            double depth = head.depth(partial);
            if (depth > 28) {
                return;
            }
            float age = head.tickCount + partial;
            int day = daylight(head);
            int bruise = bruise(head);
            pose.pushPose();
            pose.translate(0, -depth + 0.3 * Mth.sin(age * 0.05f), 0);
            pose.mulPose(Axis.YP.rotationDegrees(180 - Mth.rotLerp(partial, head.yRotO, head.getYRot())));
            pose.mulPose(Axis.ZP.rotationDegrees(2.5f * Mth.sin(age * 0.037f)));

            VertexConsumer skin = buffers.getBuffer(RenderType.entityCutoutNoCull(ARM));
            for (int i = 0; i < 8; i++) {
                limb(pose, skin, day, bruise, i, age);
            }

            breathe(age);
            pose.scale(-16 * PIXEL, -16 * PIXEL, 16 * PIXEL);
            VertexConsumer hide = buffers.getBuffer(RenderType.entityCutoutNoCull(HEAD));
            body.render(pose, hide, day, bruise);
            for (ModelPart eye : eyes) {
                eye.render(pose, hide, day, bruise);
            }
            if (!head.isDeadOrDying()) {
                VertexConsumer glow = buffers.getBuffer(RenderType.eyes(GLOW));
                for (ModelPart eye : eyes) {
                    eye.render(pose, glow, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                }
            }
            pose.popPose();
        }

        /** Le manteau se gonfle, les nageoires battent, les paupières clignent. */
        private void breathe(float age) {
            float breath = Mth.sin(age * 0.06f);
            mantle.xScale = mantle.zScale = 1 + 0.02f * breath;
            mantle.xRot = -0.16f + 0.02f * breath;
            crest.xRot = -0.16f + 0.03f * Mth.sin(age * 0.06f - 1);
            float beat = age % 130;
            float shut = beat < 8 ? Mth.sin(Mth.PI * beat / 8) : 0;
            for (int i = 0; i < 2; i++) {
                int side = 2 * i - 1;
                fins[i].yRot = side * (0.12f + 0.28f * Mth.sin(age * 0.08f));
                // Bas vers le nez : c'est ce qui lui donne l'air mauvais.
                brows[i].zRot = side * -0.3f * (1 - shut);
                brows[i].y = -17.5f + 7 * shut;
            }
        }

        /** Les bras autour de la bouche. Ils plongent, et leur pointe ressort en se tordant. */
        private void limb(PoseStack pose, VertexConsumer ink, int light, int overlay, int rank, float age) {
            float way = Mth.TWO_PI * (rank + 0.5f) / 8;
            float dx = Mth.sin(way);
            float dz = Mth.cos(way);
            float sway = Mth.sin(age * 0.05f + rank * 1.9f);
            float lift = Mth.sin(age * 0.036f + rank * 2.7f);
            Vector3f right = new Vector3f(-dz, 0, dx);
            float[][] points = {{2.5f, 0.2f, 0}, {9, 6 + 1.3f * lift, 1.3f * sway}, {12, -8, 3.4f * sway},
                {17.5f + 1.3f * sway, 8.5f + 3.4f * lift, -5.4f * sway}};
            Line line = u -> {
                float v = 1 - u;
                float[] weight = {v * v * v, 3 * v * v * u, 3 * v * u * u, u * u * u};
                float toward = 0;
                float up = 0;
                float aside = 0;
                for (int i = 0; i < 4; i++) {
                    toward += weight[i] * points[i][0];
                    up += weight[i] * points[i][1];
                    aside += weight[i] * points[i][2];
                }
                return new Vector3f(dx * toward + right.x * aside, up, dz * toward + right.z * aside);
            };
            limb.draw(pose, ink, light, overlay, line, 2.8f, right, 14);
        }

        @Override
        public ResourceLocation getTextureLocation(KrakenHead head) {
            return HEAD;
        }
    }
}
