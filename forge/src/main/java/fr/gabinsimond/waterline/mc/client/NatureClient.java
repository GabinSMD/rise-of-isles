package fr.gabinsimond.waterline.mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.nature.GiantTortoise;
import fr.gabinsimond.waterline.mc.nature.Humpback;
import fr.gabinsimond.waterline.mc.nature.NatureRegistry;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * La baleine et la tortue géante, en cubes comme les créatures du jeu. Peaux peintes par
 * {@code scripts/peindre_faune.py}, aux places données ici par {@code texOffs}.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class NatureClient {

    private NatureClient() {}

    private static ResourceLocation sheet(String name) {
        return new ResourceLocation(Waterline.MOD_ID, "textures/entity/nature/" + name + ".png");
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(NatureRegistry.HUMPBACK.get(), Whale::new);
        event.registerEntityRenderer(NatureRegistry.TORTOISE.get(), Tortoise::new);
    }

    private static String side(int side) {
        return side < 0 ? "_right" : "_left";
    }

    // ------------------------------------------------------------------ la baleine

    private static final class Whale extends MobRenderer<Humpback, WhaleModel> {

        private static final ResourceLocation SKIN = sheet("baleine");
        private static final float SIZE = 2.4f;

        Whale(EntityRendererProvider.Context context) {
            super(context, new WhaleModel(WhaleModel.plans().bakeRoot()), 0);
        }

        @Override
        protected void scale(Humpback whale, PoseStack pose, float partial) {
            pose.scale(SIZE, SIZE, SIZE);
        }

        @Override
        public ResourceLocation getTextureLocation(Humpback whale) {
            return SKIN;
        }
    }

    private static final class WhaleModel extends HierarchicalModel<Humpback> {

        private final ModelPart root;
        private final ModelPart body;
        private final ModelPart head;
        private final ModelPart jaw;
        private final ModelPart[] flippers;
        private final ModelPart[] tail;

        WhaleModel(ModelPart root) {
            this.root = root;
            body = root.getChild("body");
            head = body.getChild("head");
            jaw = head.getChild("jaw");
            flippers = new ModelPart[] {body.getChild("flipper_right"), body.getChild("flipper_left")};
            ModelPart rear = body.getChild("rear");
            ModelPart stock = rear.getChild("stock");
            ModelPart end = stock.getChild("end");
            tail = new ModelPart[] {rear, stock, end, end.getChild("fluke")};
        }

        static LayerDefinition plans() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition body = mesh.getRoot().addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-8, -7, -10, 16, 14, 20), PartPose.offset(0, 15, 0));
            CubeListBuilder skull = CubeListBuilder.create()
                .texOffs(0, 34).addBox(-7, -5, -18, 14, 8, 18)
                .texOffs(72, 0).addBox(-5, -4, -21, 10, 6, 3);
            for (int side = -1; side <= 1; side += 2) { // les bosses qui lui donnent son nom
                for (int i = 0; i < 4; i++) {
                    skull.texOffs(92, 34).addBox(side * (2.4f + 0.7f * i) - 1, -6, -17 + 4 * i, 2, 1, 2);
                }
            }
            PartDefinition head = body.addOrReplaceChild("head", skull.texOffs(92, 34).addBox(-1, -6, -13, 2, 1, 2),
                PartPose.offset(0, -1, -10));
            head.addOrReplaceChild("jaw", CubeListBuilder.create().texOffs(0, 60).addBox(-7.5f, 0, -19, 15, 5, 18),
                PartPose.offset(0, 2.5f, 0));
            for (int side = -1; side <= 1; side += 2) {
                body.addOrReplaceChild("flipper" + side(side), CubeListBuilder.create().texOffs(66, 60).mirror(side < 0)
                    .addBox(side < 0 ? -20 : 0, -1, -3, 20, 2, 6),
                    PartPose.offsetAndRotation(side * 7.5f, 4, -5, 0, -side * 0.55f, side * 0.45f));
            }
            PartDefinition rear = body.addOrReplaceChild("rear", CubeListBuilder.create()
                .texOffs(0, 83).addBox(-6.5f, -5.5f, 0, 13, 11, 14)
                .texOffs(100, 0).addBox(-1, -8.5f, 4, 2, 3, 5), PartPose.offset(0, -1, 9.5f));
            PartDefinition stock = rear.addOrReplaceChild("stock", CubeListBuilder.create()
                .texOffs(72, 10).addBox(-4, -4, 0, 8, 8, 12), PartPose.offset(0, -0.5f, 13.5f));
            PartDefinition end = stock.addOrReplaceChild("end", CubeListBuilder.create()
                .texOffs(66, 34).addBox(-2, -2.5f, 0, 4, 5, 8), PartPose.offset(0, 0, 11.5f));
            PartDefinition fluke = end.addOrReplaceChild("fluke", CubeListBuilder.create(), PartPose.offset(0, 0, 5));
            for (int side = -1; side <= 1; side += 2) {
                fluke.addOrReplaceChild("lobe" + side(side), CubeListBuilder.create().texOffs(66, 48).mirror(side < 0)
                    .addBox(side < 0 ? -13 : 0, -1, 0, 13, 2, 8), PartPose.rotation(0, -side * 0.38f, 0));
            }
            return LayerDefinition.create(mesh, 128, 128);
        }

        @Override
        public ModelPart root() {
            return root;
        }

        @Override
        public void setupAnim(Humpback whale, float swing, float amount, float age, float headYaw, float headPitch) {
            root.getAllParts().forEach(ModelPart::resetPose);
            body.xRot = headPitch * Mth.DEG_TO_RAD;
            float beat = age * 0.085f;
            body.y += 0.8f * Mth.sin(beat);
            // Sa queue bat de haut en bas, pas de côté comme celle d'un poisson.
            for (int i = 0; i < tail.length; i++) {
                tail[i].xRot = (0.07f + 0.05f * i) * Mth.sin(beat - i * 0.8f);
            }
            head.xRot = -0.04f * Mth.sin(beat);
            jaw.xRot = 0.03f + 0.02f * Mth.sin(age * 0.03f);
            for (int s = 0; s < 2; s++) {
                int side = 2 * s - 1;
                float spread = Mth.clamp(-headPitch / 40, -0.4f, 1); // elle ouvre les bras en sautant
                flippers[s].zRot += side * (0.16f * Mth.sin(age * 0.05f) - 0.6f * spread);
                flippers[s].yRot += side * 0.25f * spread;
            }
        }
    }

    // ------------------------------------------------------------------ la tortue géante

    private static final class Tortoise extends MobRenderer<GiantTortoise, TortoiseModel> {

        private static final ResourceLocation SKIN = sheet("tortue");
        private static final ResourceLocation MOSSY = sheet("tortue_mousse");
        private static final float SIZE = 1.6f;

        Tortoise(EntityRendererProvider.Context context) {
            super(context, new TortoiseModel(TortoiseModel.plans().bakeRoot()), 1);
        }

        @Override
        protected void scale(GiantTortoise one, PoseStack pose, float partial) {
            float size = one.isBaby() ? 0.4f * SIZE : SIZE;
            pose.scale(size, size, size);
        }

        @Override
        public ResourceLocation getTextureLocation(GiantTortoise one) {
            return one.mossy() ? MOSSY : SKIN;
        }
    }

    private static final class TortoiseModel extends HierarchicalModel<GiantTortoise> {

        private final ModelPart root;
        private final ModelPart body;
        private final ModelPart neck;
        private final ModelPart head;
        private final ModelPart tail;
        private final ModelPart garden;
        private final ModelPart[] legs = new ModelPart[4];

        TortoiseModel(ModelPart root) {
            this.root = root;
            body = root.getChild("body");
            neck = body.getChild("neck");
            head = neck.getChild("head");
            tail = body.getChild("tail");
            garden = body.getChild("garden");
            for (int i = 0; i < 4; i++) {
                legs[i] = root.getChild("leg" + i);
            }
        }

        static LayerDefinition plans() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-8, -1, -10, 16, 3, 20)
                .texOffs(0, 23).addBox(-7, -6, -8.5f, 14, 5, 17)
                .texOffs(0, 45).addBox(-5, -8, -6, 10, 2, 12)
                .texOffs(0, 59).addBox(-6, 2, -8, 12, 2, 16), PartPose.offset(0, 16, 0));
            PartDefinition neck = body.addOrReplaceChild("neck", CubeListBuilder.create()
                .texOffs(64, 23).addBox(-2, -2, -7, 4, 4, 8), PartPose.offsetAndRotation(0, 1, -8.5f, -0.45f, 0, 0));
            neck.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(64, 35).addBox(-3, -4, -6, 6, 6, 7), PartPose.offsetAndRotation(0, 0, -6.5f, 0.45f, 0, 0));
            body.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(72, 0).addBox(-1, 0, 0, 2, 2, 4),
                PartPose.offsetAndRotation(0, 1.5f, 9, -0.5f, 0, 0));
            PartDefinition garden = body.addOrReplaceChild("garden", CubeListBuilder.create(), PartPose.offset(1.5f, -8, 2));
            for (int i = 0; i < 2; i++) { // une fougère en croix
                garden.addOrReplaceChild("leaf" + i, CubeListBuilder.create().texOffs(88, 0).addBox(-4, -7, 0, 8, 7, 0),
                    PartPose.rotation(0, Mth.PI / 4 + i * Mth.HALF_PI, 0));
            }
            for (int i = 0; i < 4; i++) {
                root.addOrReplaceChild("leg" + i, CubeListBuilder.create().texOffs(64, 48).mirror(i % 2 == 0)
                    .addBox(-2.5f, -1, -2.5f, 5, 7, 5), PartPose.offset(i % 2 == 0 ? -5.5f : 5.5f, 18, i < 2 ? -6 : 6.5f));
            }
            return LayerDefinition.create(mesh, 128, 96);
        }

        @Override
        public ModelPart root() {
            return root;
        }

        @Override
        public void setupAnim(GiantTortoise one, float swing, float amount, float age, float headYaw, float headPitch) {
            root.getAllParts().forEach(ModelPart::resetPose);
            float tuck = one.tuck(Mth.clamp(age - one.tickCount, 0, 1));
            float stride = Math.min(1, amount * 3);
            garden.visible = one.mossy() && !one.isBaby();
            for (int i = 0; i < 4; i++) { // en diagonale, comme toutes les bêtes lourdes
                float beat = swing * 1.1f + (i == 0 || i == 3 ? 0 : Mth.PI);
                legs[i].xRot = 0.45f * stride * Mth.sin(beat);
                legs[i].y -= 4 * tuck;
                legs[i].x += (i % 2 == 0 ? 1 : -1) * 1.5f * tuck;
                legs[i].z += (i < 2 ? 1 : -1) * 1.5f * tuck;
            }
            body.y += 3.9f * tuck + 0.2f * Mth.sin(age * 0.05f);
            body.zRot = 0.03f * stride * Mth.sin(swing * 1.1f);
            neck.z += 8.5f * tuck;
            neck.xRot = Mth.lerp(tuck, neck.xRot + 0.05f * Mth.sin(age * 0.06f), 0);
            neck.yRot = 0.5f * headYaw * Mth.DEG_TO_RAD * (1 - tuck);
            head.xRot = Mth.lerp(tuck, head.xRot + 0.5f * headPitch * Mth.DEG_TO_RAD, 0);
            head.yRot = 0.4f * headYaw * Mth.DEG_TO_RAD * (1 - tuck);
            tail.z -= 3.5f * tuck;
            tail.yRot = 0.2f * Mth.sin(age * 0.07f);
        }
    }
}
