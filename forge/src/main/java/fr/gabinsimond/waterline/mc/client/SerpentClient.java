package fr.gabinsimond.waterline.mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.sea.SeaRegistry;
import fr.gabinsimond.waterline.mc.sea.SeaSerpent;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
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
 * Le serpent de mer : une tête à la gueule qui s'ouvre, et une file de cubes qui passe là où la tête est passée. Peau
 * peinte par {@code scripts/peindre_creatures.py}.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SerpentClient {

    private static final ResourceLocation SKIN = CreatureClient.sheet("serpent");
    private static final ResourceLocation GLOW = CreatureClient.sheet("serpent_lueur");
    private static final Vector3f SKY = new Vector3f(0, 1, 0);

    private SerpentClient() {}

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(SeaRegistry.SEA_SERPENT.get(), Renderer::new);
    }

    private static final class Renderer extends EntityRenderer<SeaSerpent> {

        /** D'un cube au suivant, en blocs. Un cube fait 9 pixels : ils se mordent, les coudes ne bâillent pas. */
        private static final double STEP = 2.1;
        private static final int COUNT = (int) (SeaSerpent.LENGTH / STEP);

        private final ModelPart head;
        private final ModelPart jaw;
        private final ModelPart[] frills;
        private final ModelPart link;
        private final ModelPart tail;

        Renderer(EntityRendererProvider.Context context) {
            super(context);
            ModelPart root = plans().bakeRoot();
            head = root.getChild("head");
            jaw = head.getChild("jaw");
            frills = new ModelPart[] {head.getChild("frill_right"), head.getChild("frill_left")};
            link = root.getChild("link");
            tail = root.getChild("tail");
        }

        /** En pixels, le haut vers les y négatifs, le museau vers les z négatifs. L'origine de la tête est la nuque. */
        private static LayerDefinition plans() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            CubeListBuilder skull = CubeListBuilder.create()
                .texOffs(0, 0).addBox(-7, -5, -16, 14, 8, 16)
                .texOffs(60, 0).addBox(-5, -3, -25, 10, 6, 9);
            for (int side = -1; side <= 1; side += 2) {
                skull.texOffs(60, 15).mirror(side < 0).addBox(side < 0 ? -7.6f : 5.6f, -4.6f, -14, 2, 4, 4);
                for (int i = 0; i < 4; i++) { // les crocs du haut
                    skull.texOffs(96, 15).addBox(side * 4.4f - 0.5f, 2.5f, -24.5f + 3.2f * i, 1, i == 0 ? 4 : 3, 1);
                }
            }
            PartDefinition head = root.addOrReplaceChild("head", skull, PartPose.ZERO);
            CubeListBuilder jaw = CubeListBuilder.create().texOffs(0, 24).addBox(-6, 0, -21, 12, 3, 22);
            for (int side = -1; side <= 1; side += 2) {
                for (int i = 0; i < 3; i++) {
                    jaw.texOffs(96, 15).addBox(side * 5.2f - 0.5f, -2.5f, -20 + 4 * i, 1, 3, 1);
                }
            }
            head.addOrReplaceChild("jaw", jaw, PartPose.offset(0, 3, -2));
            for (int side = -1; side <= 1; side += 2) {
                String name = side < 0 ? "_right" : "_left";
                head.addOrReplaceChild("frill" + name, CubeListBuilder.create().texOffs(98, 0).mirror(side < 0)
                    .addBox(side < 0 ? -9 : 0, -9, 0, 9, 16, 1), PartPose.offset(side * 6, -1, -3));
                head.addOrReplaceChild("horn" + name, CubeListBuilder.create().texOffs(72, 15)
                    .addBox(-1.5f, -1.5f, 0, 3, 3, 9), PartPose.offsetAndRotation(side * 4.5f, -4, -5, 0.5f, side * 0.25f, 0));
            }
            root.addOrReplaceChild("link", CubeListBuilder.create()
                .texOffs(0, 49).addBox(-5, -5, -4.5f, 10, 10, 9)
                .texOffs(38, 49).addBox(-1, -11, -3, 2, 6, 7), PartPose.ZERO);
            PartDefinition tail = root.addOrReplaceChild("tail", CubeListBuilder.create(), PartPose.ZERO);
            for (int side = -1; side <= 1; side += 2) { // deux palmes, en ciseaux
                tail.addOrReplaceChild("palm" + side, CubeListBuilder.create().texOffs(60, 49)
                    .addBox(-0.5f, -4, 0, 1, 8, 17), PartPose.rotation(side * 0.42f, 0, 0));
            }
            return LayerDefinition.create(mesh, 128, 80);
        }

        @Override
        public void render(SeaSerpent beast, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            if (beast.tickCount == 0) {
                return; // il n'a pas encore de corps
            }
            float age = beast.tickCount + partial;
            Vector3f[] spots = spots(beast, partial);
            Vector3f[] rights = rights(spots);
            int day = KrakenClient.daylight(beast);
            int bruise = KrakenClient.bruise(beast);
            VertexConsumer skin = buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
            for (int i = 1; i <= COUNT; i++) {
                float size = (float) SeaSerpent.girth(i * STEP);
                // Une ondulation qui court vers la queue.
                float wave = 0.4f * Math.min(1, i / 4f) * Mth.sin(age * 0.12f - i * 0.75f);
                pose.pushPose();
                pose.translate(spots[i].x + wave * rights[i].x, spots[i].y + wave * rights[i].y, spots[i].z + wave * rights[i].z);
                turn(pose, way(spots, i), rights[i]);
                float pixel = KrakenClient.PIXEL * 16;
                if (i == COUNT) {
                    pose.scale(pixel, pixel, pixel);
                    tail.render(pose, skin, day, bruise);
                } else {
                    pose.scale(pixel * size, pixel * size, pixel);
                    link.render(pose, skin, day, bruise);
                }
                pose.popPose();
            }

            boolean open = beast.gaping();
            jaw.xRot = open ? 0.62f + 0.05f * Mth.sin(age * 0.5f) : 0.05f + 0.03f * Mth.sin(age * 0.09f);
            for (int i = 0; i < 2; i++) { // la collerette se dresse quand il menace
                frills[i].yRot = (2 * i - 1) * ((open ? -0.15f : -0.75f) + 0.08f * Mth.sin(age * 0.1f));
            }
            pose.pushPose();
            turn(pose, way(spots, 0), rights[0]);
            pose.scale(16 * KrakenClient.PIXEL, 16 * KrakenClient.PIXEL, 16 * KrakenClient.PIXEL);
            head.render(pose, skin, day, bruise);
            if (!beast.isDeadOrDying()) {
                head.render(pose, buffers.getBuffer(RenderType.eyes(GLOW)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            }
            pose.popPose();
        }

        private static Vector3f[] spots(SeaSerpent beast, float partial) {
            double x = Mth.lerp(partial, beast.xOld, beast.getX());
            double y = Mth.lerp(partial, beast.yOld, beast.getY());
            double z = Mth.lerp(partial, beast.zOld, beast.getZ());
            Vector3f[] spots = new Vector3f[COUNT + 2];
            for (int i = 0; i < spots.length; i++) {
                double[] at = beast.trail().at(i * STEP + (1 - partial) * beast.trail().stride());
                spots[i] = new Vector3f((float) (at[0] - x), (float) (at[1] - y), (float) (at[2] - z));
            }
            return spots;
        }

        /** Vers la tête, à cet endroit du corps. */
        private static Vector3f way(Vector3f[] spots, int i) {
            Vector3f way = new Vector3f(spots[Math.max(0, i - 1)]).sub(spots[Math.min(spots.length - 1, i + 1)]);
            return way.lengthSquared() < 1e-6f ? new Vector3f(0, 1, 0) : way.normalize();
        }

        /**
         * Sa droite, tout du long. Là où il nage à plat, elle est évidente ; là où il plonge à pic, on garde celle du
         * cube voisin, sinon son dos tournerait d'un coup.
         */
        private static Vector3f[] rights(Vector3f[] spots) {
            Vector3f[] rights = new Vector3f[COUNT + 1];
            int flat = 0;
            while (flat < COUNT && new Vector3f(way(spots, flat)).cross(SKY).length() < 0.5f) {
                flat++;
            }
            Vector3f first = new Vector3f(way(spots, flat)).cross(SKY);
            rights[flat] = first.length() < 0.5f ? new Vector3f(1, 0, 0) : first.normalize();
            for (int i = flat - 1; i >= 0; i--) {
                rights[i] = carry(rights[i + 1], way(spots, i));
            }
            for (int i = flat + 1; i <= COUNT; i++) {
                rights[i] = carry(rights[i - 1], way(spots, i));
            }
            return rights;
        }

        private static Vector3f carry(Vector3f right, Vector3f way) {
            Vector3f level = new Vector3f(way).cross(SKY);
            Vector3f next = new Vector3f(right);
            if (level.dot(right) > 0) {
                next.add(level.mul(0.35f));
            }
            next.sub(new Vector3f(way).mul(next.dot(way)));
            return next.lengthSquared() < 1e-6f ? right : next.normalize();
        }

        private static void turn(PoseStack pose, Vector3f way, Vector3f right) {
            Vector3f across = new Vector3f(right).sub(new Vector3f(way).mul(right.dot(way))).normalize();
            Vector3f down = new Vector3f(way).cross(across);
            Vector3f back = new Vector3f(way).negate();
            pose.mulPose(new Quaternionf().setFromNormalized(new Matrix3f(new Vector3f(down).cross(back), down, back)));
        }

        @Override
        public ResourceLocation getTextureLocation(SeaSerpent beast) {
            return SKIN;
        }
    }
}
