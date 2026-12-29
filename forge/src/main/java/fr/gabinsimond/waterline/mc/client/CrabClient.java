package fr.gabinsimond.waterline.mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.quest.Crab;
import fr.gabinsimond.waterline.mc.quest.QuestRegistry;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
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

/** L'allure des crabes : une carapace, six pattes, deux pinces, des yeux sur tige. Des cubes et de gros pixels. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class CrabClient {

    private static final ModelLayerLocation LAYER =
        new ModelLayerLocation(new ResourceLocation(Waterline.MOD_ID, "crabe"), "main");

    private CrabClient() {}

    @SubscribeEvent
    public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LAYER, CrabClient::body);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(QuestRegistry.CRAB.get(), Portrait::new);
    }

    /** Le devant est au nord, le sol à 24 : l'usage de Minecraft. La texture suit {@code scripts/peindre_crabe.py}. */
    private static LayerDefinition body() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition shell = mesh.getRoot().addOrReplaceChild("corps", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-6, -4, -4, 12, 4, 8)
            .texOffs(0, 12).addBox(-5, -5, -3, 10, 1, 6), PartPose.offset(0, 21, 0));
        shell.addOrReplaceChild("oeufs", CubeListBuilder.create()
            .texOffs(0, 28).addBox(-4, -8, -1, 8, 3, 5), PartPose.ZERO);
        for (int side = -1; side <= 1; side += 2) {
            String name = side < 0 ? "d" : "g";
            boolean mirror = side > 0;
            shell.addOrReplaceChild("oeil_" + name, CubeListBuilder.create().mirror(mirror)
                .texOffs(40, 0).addBox(-0.5f, -3, -0.5f, 1, 3, 1)
                .texOffs(44, 0).addBox(-1, -5, -1, 2, 2, 2), PartPose.offset(side * 2.5f, -4, -3));
            PartDefinition arm = shell.addOrReplaceChild("bras_" + name, CubeListBuilder.create().mirror(mirror)
                .texOffs(32, 12).addBox(side < 0 ? -4 : 0, -1, -1, 4, 2, 2),
                PartPose.offsetAndRotation(side * 5.5f, -2, -3, 0, side * 0.6f, 0));
            PartDefinition claw = arm.addOrReplaceChild("pince_" + name, CubeListBuilder.create().mirror(mirror)
                .texOffs(32, 16).addBox(-2, -1.5f, -5, 4, 3, 5), PartPose.offset(side * 4, 0, 0));
            claw.addOrReplaceChild("doigt_" + name, CubeListBuilder.create().mirror(mirror)
                .texOffs(50, 16).addBox(-1.5f, -1, -3, 3, 1, 3), PartPose.offset(0, -1, -3));
            for (int leg = 0; leg < 3; leg++) {
                shell.addOrReplaceChild("patte_" + name + leg, CubeListBuilder.create().mirror(mirror)
                    .texOffs(0, 20).addBox(side < 0 ? -5 : 0, -0.5f, -0.5f, 5, 1, 1)
                    .texOffs(12, 20).addBox(side < 0 ? -5 : 4, 0.5f, -0.5f, 1, 4, 1),
                    PartPose.offsetAndRotation(side * 5.5f, -1.5f, -1.5f + leg * 2.4f, 0, side * (0.35f - leg * 0.35f), 0));
            }
        }
        return LayerDefinition.create(mesh, 64, 48);
    }

    private static final class Body extends HierarchicalModel<Crab> {

        private final ModelPart root;
        private final ModelPart shell;

        Body(ModelPart root) {
            this.root = root;
            shell = root.getChild("corps");
        }

        @Override
        public ModelPart root() {
            return root;
        }

        @Override
        public void setupAnim(Crab one, float swing, float amount, float age, float yaw, float pitch) {
            root.getAllParts().forEach(ModelPart::resetPose);
            shell.getChild("oeufs").visible = one.size() == 2;
            shell.yRot = Mth.HALF_PI * Math.min(1, amount * 3); // en marche, il va de côté
            shell.y += Mth.sin(age * 0.12f) * 0.25f;
            for (int side = -1; side <= 1; side += 2) {
                String name = side < 0 ? "d" : "g";
                for (int leg = 0; leg < 3; leg++) {
                    float beat = swing * 1.6f + leg * 2.1f + (side < 0 ? 0 : Mth.PI);
                    ModelPart part = shell.getChild("patte_" + name + leg);
                    part.yRot += Mth.cos(beat) * 0.5f * amount;
                    part.zRot += side * -Math.max(0, Mth.sin(beat)) * 0.6f * amount;
                }
                ModelPart arm = shell.getChild("bras_" + name);
                ModelPart claw = arm.getChild("pince_" + name);
                float snap = one.snap() / 8f;
                arm.zRot = side * (-0.25f - 0.5f * Mth.sin(snap * Mth.PI)) + Mth.sin(age * 0.1f + side) * 0.06f;
                arm.yRot += side * 0.5f * Mth.sin(snap * Mth.PI);
                claw.getChild("doigt_" + name).xRot = -0.25f - 0.6f * Math.abs(Mth.sin(age * 0.15f + side)) * (snap > 0 ? 1 : 0.3f);
                shell.getChild("oeil_" + name).zRot = Mth.sin(age * 0.09f + side) * 0.12f;
            }
        }
    }

    private static final class Portrait extends MobRenderer<Crab, Body> {

        private static final ResourceLocation[] SKINS = {
            new ResourceLocation(Waterline.MOD_ID, "textures/entity/crabe.png"),
            new ResourceLocation(Waterline.MOD_ID, "textures/entity/crabe.png"),
            new ResourceLocation(Waterline.MOD_ID, "textures/entity/crabe_geant.png")};

        Portrait(EntityRendererProvider.Context context) {
            super(context, new Body(context.bakeLayer(LAYER)), 0.4f);
        }

        @Override
        protected void scale(Crab one, PoseStack pose, float partial) {
            pose.scale(one.bulk(), one.bulk(), one.bulk());
            shadowRadius = 0.45f * one.bulk();
        }

        /** Un crabe se renverse tout à fait. */
        @Override
        protected float getFlipDegrees(Crab one) {
            return 180;
        }

        @Override
        public ResourceLocation getTextureLocation(Crab one) {
            return SKINS[one.size()];
        }
    }
}
