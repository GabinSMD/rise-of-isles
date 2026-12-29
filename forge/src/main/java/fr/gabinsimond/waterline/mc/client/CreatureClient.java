package fr.gabinsimond.waterline.mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.sea.GiantCrab;
import fr.gabinsimond.waterline.mc.sea.Revenant;
import fr.gabinsimond.waterline.mc.sea.SeaRegistry;
import fr.gabinsimond.waterline.mc.sea.Siren;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Les crabes, les noyés et la sirène, en cubes comme les créatures du jeu. Peaux peintes par
 * {@code scripts/peindre_creatures.py}, aux places données ici par {@code texOffs}.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class CreatureClient {

    private CreatureClient() {}

    static ResourceLocation sheet(String name) {
        return new ResourceLocation(Waterline.MOD_ID, "textures/entity/mer/" + name + ".png");
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(SeaRegistry.GIANT_CRAB.get(), context -> new Crab<>(context, "grand_crabe", 3, true));
        event.registerEntityRenderer(SeaRegistry.SHORE_CRAB.get(), context -> new Crab<>(context, "crabe", 0.5f, false));
        event.registerEntityRenderer(SeaRegistry.DROWNED_SAILOR.get(), context -> new Drowned(context, false));
        event.registerEntityRenderer(SeaRegistry.DROWNED_CAPTAIN.get(), context -> new Drowned(context, true));
        event.registerEntityRenderer(SeaRegistry.SIREN.get(), Singer::new);
    }

    private static String side(int side) {
        return side < 0 ? "_right" : "_left";
    }

    // ------------------------------------------------------------------ les crabes

    private static final class Crab<T extends Mob> extends MobRenderer<T, CrabModel<T>> {

        private final ResourceLocation skin;
        private final float size;

        Crab(EntityRendererProvider.Context context, String skin, float size, boolean giant) {
            super(context, new CrabModel<>(CrabModel.plans(giant).bakeRoot()), 0.65f * size);
            this.skin = sheet(skin);
            this.size = size;
        }

        @Override
        protected void scale(T crab, PoseStack pose, float partial) {
            pose.scale(size, size, size);
        }

        @Override
        public ResourceLocation getTextureLocation(T crab) {
            return skin;
        }
    }

    private static final class CrabModel<T extends Mob> extends HierarchicalModel<T> {

        /** De combien le grand crabe s'enfonce pour disparaître, en pixels. */
        private static final float BURIED = 25;

        private final ModelPart root;
        private final ModelPart body;
        private final ModelPart[][] legs = new ModelPart[2][4];
        private final ModelPart[] arms = new ModelPart[2];
        private final ModelPart[] fingers = new ModelPart[2];
        private final ModelPart[] eyes = new ModelPart[2];

        CrabModel(ModelPart root) {
            this.root = root;
            body = root.getChild("body");
            for (int s = 0; s < 2; s++) {
                String side = side(2 * s - 1);
                for (int i = 0; i < 4; i++) {
                    legs[s][i] = body.getChild("leg" + i + side);
                }
                arms[s] = body.getChild("arm" + side);
                fingers[s] = arms[s].getChild("claw").getChild("finger");
                eyes[s] = body.getChild("eye" + side);
            }
        }

        static LayerDefinition plans(boolean giant) {
            MeshDefinition mesh = new MeshDefinition();
            CubeListBuilder trunk = CubeListBuilder.create()
                .texOffs(0, 0).addBox(-10, -4, -7, 20, 8, 14)
                .texOffs(0, 22).addBox(-8, -7, -5, 16, 3, 11)
                .texOffs(36, 53).addBox(-3, 0.5f, -8, 6, 3, 1);
            for (int side = -1; side <= 1; side += 2) { // des piquants sur le bord
                for (int i = 0; i < 3; i++) {
                    trunk.texOffs(0, 56).addBox(side * 10.4f - 1, -3, -6 + 4 * i, 2, 2, 2);
                }
            }
            if (giant) {
                trunk.texOffs(20, 50).addBox(3, -3, -8.5f, 4, 4, 2).addBox(-8.5f, -8.5f, -4, 4, 4, 2);
            }
            PartDefinition body = mesh.getRoot().addOrReplaceChild("body", trunk, PartPose.offset(0, 14, 0));
            if (giant) { // le coffre que le sable lui a mis sur le dos
                PartDefinition chest = body.addOrReplaceChild("chest", CubeListBuilder.create()
                    .texOffs(68, 0).addBox(-5, -5, -3.5f, 10, 5, 7), PartPose.offsetAndRotation(1, -6, 1, -0.1f, 0.35f, 0.16f));
                chest.addOrReplaceChild("lid", CubeListBuilder.create().texOffs(68, 12).addBox(-5, -3, -7, 10, 3, 7)
                    .texOffs(102, 0).addBox(-1, -2, -8, 2, 3, 1), PartPose.offsetAndRotation(0, -5, 3.5f, -0.42f, 0, 0));
                chest.addOrReplaceChild("gold", CubeListBuilder.create().texOffs(68, 22).addBox(-4, -1.5f, -3, 8, 2, 6),
                    PartPose.offset(0, -5, 0));
            }
            for (int side = -1; side <= 1; side += 2) {
                for (int i = 0; i < 4; i++) {
                    PartDefinition leg = body.addOrReplaceChild("leg" + i + side(side), CubeListBuilder.create().texOffs(0, 36)
                        .mirror(side < 0).addBox(side < 0 ? -8 : 0, -1.5f, -1.5f, 8, 3, 3),
                        PartPose.offsetAndRotation(side * 9, 1.5f, -3 + 3 * i, 0, side * (0.45f - 0.35f * i), -side * 0.5f));
                    leg.addOrReplaceChild("shin", CubeListBuilder.create().texOffs(22, 36).addBox(-1, 0, -1, 2, 13, 2),
                        PartPose.offsetAndRotation(side * 7.2f, 0, 0, 0, 0, side * 0.25f));
                }
                PartDefinition arm = body.addOrReplaceChild("arm" + side(side), CubeListBuilder.create().texOffs(32, 36)
                    .addBox(-2, -2, -8, 4, 4, 8), PartPose.offset(side * 8, 1, -5));
                // Une pince plus grosse que l'autre.
                PartDefinition claw = arm.addOrReplaceChild("claw", CubeListBuilder.create().texOffs(56, 36)
                    .addBox(-3.5f, -4, -8, 7, 8, 9, new CubeDeformation(side < 0 ? 0.8f : 0))
                    .texOffs(88, 47).addBox(-2.5f, 1, -15, 5, 3, 7, new CubeDeformation(side < 0 ? 0.5f : 0))
                    .texOffs(108, 0).addBox(-1.5f, 0.6f, -18, 3, 2, 4),
                    PartPose.offsetAndRotation(0, 0, -7, 0, side * 0.5f, 0));
                claw.addOrReplaceChild("finger", CubeListBuilder.create().texOffs(88, 36)
                    .addBox(-2.5f, -3, -7, 5, 3, 7, new CubeDeformation(side < 0 ? 0.5f : 0))
                    .texOffs(108, 0).addBox(-1.5f, -1.8f, -10, 3, 2, 4), PartPose.offset(0, -0.5f, -7.5f));
                body.addOrReplaceChild("eye" + side(side), CubeListBuilder.create()
                    .texOffs(0, 47).addBox(-1, -5, -1, 2, 5, 2).texOffs(8, 47).addBox(-1.5f, -8, -1.5f, 3, 3, 3),
                    PartPose.offsetAndRotation(side * 3.5f, -4, -6, 0.15f, 0, side * 0.2f));
            }
            return LayerDefinition.create(mesh, 128, 64);
        }

        @Override
        public ModelPart root() {
            return root;
        }

        @Override
        public void setupAnim(T crab, float swing, float amount, float age, float headYaw, float headPitch) {
            root.getAllParts().forEach(ModelPart::resetPose);
            GiantCrab giant = crab instanceof GiantCrab one ? one : null;
            float partial = age - crab.tickCount;
            float pace = giant == null ? 1.6f : 0.9f;
            float stride = Math.min(1, amount * 1.6f);
            if (giant == null) {
                body.yRot = 1.25f * stride; // les petits courent de côté
            }
            body.y += 0.5f * Mth.sin(age * 0.09f);
            float raise = 0.12f * Mth.sin(age * 0.09f); // de combien les pinces se lèvent, de 0 à 1 ou presque
            float tuck = 0;
            if (giant != null) {
                float done = giant.progress(partial);
                switch (giant.mood()) {
                    case ROAM -> { }
                    case RAISE -> raise = Mth.sin(Math.min(1, done * 1.6f) * Mth.HALF_PI);
                    case SLAM -> raise = Math.max(-0.25f, 1 - 5 * done);
                    case SHELL -> tuck = Math.min(1, Math.min(done, 1 - done) * 9);
                    case DIG -> body.y += BURIED * done * done;
                    case LURK -> body.y += BURIED;
                    case BURST -> {
                        body.y += BURIED * Math.max(0, 1 - 4 * done) - 6 * Mth.sin(Mth.PI * done);
                        raise = 1 - done;
                    }
                }
                body.xRot = -0.22f * Math.max(0, raise);
            }
            body.y += 5 * tuck;
            float snap = Math.max(0, Mth.sin(age * 0.13f)) * 0.18f;
            float pinch = Mth.sin(Mth.sqrt(attackTime) * Mth.PI);
            for (int s = 0; s < 2; s++) {
                int side = 2 * s - 1;
                for (int i = 0; i < 4; i++) {
                    float beat = swing * pace + i * 1.7f + s * Mth.PI;
                    legs[s][i].zRot += side * (0.3f * stride * Mth.sin(beat) - 0.95f * tuck);
                    legs[s][i].yRot += 0.25f * stride * Mth.cos(beat);
                }
                arms[s].xRot = -1.9f * raise - 0.5f * pinch + 0.2f * tuck;
                arms[s].yRot = -side * (0.15f - 0.35f * raise + 0.7f * pinch - 0.9f * tuck) - side * 0.1f;
                fingers[s].xRot = -0.35f - snap - 0.5f * Math.max(0, raise) + 0.35f * tuck + (attackTime > 0 ? 0.35f * pinch : 0);
                eyes[s].y += 5 * tuck;
                eyes[s].zRot += 0.08f * Mth.sin(age * 0.07f + s);
            }
        }
    }

    // ------------------------------------------------------------------ les noyés

    private static final class Drowned extends HumanoidMobRenderer<Revenant, DrownedModel> {

        private final ResourceLocation skin;
        private final boolean captain;

        Drowned(EntityRendererProvider.Context context, boolean captain) {
            super(context, new DrownedModel(DrownedModel.plans(captain).bakeRoot()), 0.5f);
            this.captain = captain;
            String name = captain ? "capitaine_noye" : "matelot_noye";
            skin = sheet(name);
            RenderType glow = RenderType.eyes(sheet(name + "_lueur"));
            addLayer(new EyesLayer<>(this) {
                @Override
                public RenderType renderType() {
                    return glow;
                }
            });
        }

        @Override
        protected void scale(Revenant man, PoseStack pose, float partial) {
            float size = captain ? 1.25f : 1;
            pose.scale(size, size, size);
        }

        @Override
        public ResourceLocation getTextureLocation(Revenant man) {
            return skin;
        }
    }

    private static final class DrownedModel extends HumanoidModel<Revenant> {

        DrownedModel(ModelPart root) {
            super(root);
        }

        static LayerDefinition plans(boolean captain) {
            MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0);
            PartDefinition root = mesh.getRoot();
            PartDefinition head = root.getChild("head");
            PartDefinition body = root.getChild("body");
            PartDefinition arm = root.getChild("right_arm");
            PartDefinition other = root.getChild("left_arm");
            if (!captain) {
                body.addOrReplaceChild("barnacles", CubeListBuilder.create()
                    .texOffs(64, 29).addBox(1.5f, 3, -3, 3, 3, 2).addBox(-3.5f, 7, -3, 3, 3, 2), PartPose.ZERO);
                arm.addOrReplaceChild("weed", CubeListBuilder.create().texOffs(64, 51).addBox(-3.4f, -2.4f, 1.6f, 3, 8, 1),
                    PartPose.ZERO);
                other.addOrReplaceChild("shell", CubeListBuilder.create().texOffs(64, 29).addBox(0.6f, -3.4f, -1.5f, 3, 3, 2),
                    PartPose.ZERO);
                return LayerDefinition.create(mesh, 128, 64);
            }
            // Un chapeau à trois cornes, posé de travers.
            PartDefinition hat = head.addOrReplaceChild("tricorn", CubeListBuilder.create()
                .texOffs(64, 16).addBox(-4.5f, -5, -4.5f, 9, 5, 9), PartPose.offsetAndRotation(0, -7, 0, -0.06f, 0, 0.07f));
            hat.addOrReplaceChild("front_right", CubeListBuilder.create().texOffs(64, 0).addBox(-10, -3.5f, 0, 10, 4, 1),
                PartPose.offsetAndRotation(0.5f, 0, -8.5f, -0.15f, 0.75f, 0));
            hat.addOrReplaceChild("front_left", CubeListBuilder.create().texOffs(64, 0).mirror().addBox(0, -3.5f, 0, 10, 4, 1),
                PartPose.offsetAndRotation(-0.5f, 0, -8.5f, -0.15f, -0.75f, 0));
            hat.addOrReplaceChild("back", CubeListBuilder.create().texOffs(88, 0).addBox(-7, -4, 0, 14, 4, 1)
                .texOffs(64, 6).addBox(-6, -0.5f, -9, 12, 1, 9), PartPose.offsetAndRotation(0, 0, 4.5f, 0.1f, 0, 0));
            body.addOrReplaceChild("coat", CubeListBuilder.create().texOffs(100, 16)
                .addBox(-4.5f, 0, -2.5f, 9, 8, 5), PartPose.offset(0, 11, 0));
            body.addOrReplaceChild("coral", CubeListBuilder.create().texOffs(64, 43).addBox(3, -6, -0.5f, 5, 7, 1)
                .texOffs(64, 29).addBox(-3.6f, 2, -3, 3, 3, 2).addBox(0.8f, 6.5f, -3, 3, 3, 2), PartPose.ZERO);
            for (PartDefinition shoulder : new PartDefinition[] {arm, other}) {
                shoulder.addOrReplaceChild("strap", CubeListBuilder.create().texOffs(64, 58)
                    .addBox(shoulder == arm ? -4 : -2, -3, -2.5f, 6, 1, 5), PartPose.ZERO);
            }
            // L'ancre, tenue par son anneau.
            arm.addOrReplaceChild("anchor", CubeListBuilder.create()
                .texOffs(80, 31).addBox(-1, -3, -1, 2, 20, 2)
                .texOffs(98, 38).addBox(-5, -1, -1, 10, 2, 2)
                .texOffs(88, 31).addBox(-7, 15, -1, 14, 3, 2)
                .texOffs(88, 36).addBox(-8, 11, -1, 3, 5, 2).addBox(5, 11, -1, 3, 5, 2),
                PartPose.offsetAndRotation(-1, 10, 0, -1.15f, 0, 0));
            other.addOrReplaceChild("lantern", CubeListBuilder.create().texOffs(64, 34).addBox(-2, 0, -2, 4, 5, 4),
                PartPose.offset(1, 11, 0));
            return LayerDefinition.create(mesh, 128, 64);
        }

        @Override
        public void setupAnim(Revenant man, float swing, float amount, float age, float headYaw, float headPitch) {
            super.setupAnim(man, swing, amount, age, headYaw, headPitch);
            head.zRot = 0.08f * Mth.sin(age * 0.05f); // la tête leur pend un peu
            hat.copyFrom(head);
            if (!man.isCaptain()) {
                rightArm.xRot += -0.5f;
                leftArm.xRot += -0.35f;
                return;
            }
            leftArm.xRot = -0.9f + 0.05f * Mth.sin(age * 0.07f); // il tend sa lanterne
            float windup = man.windup(age - man.tickCount);
            if (windup >= 0) {
                float back = Mth.sin(Math.min(1, windup * 1.5f) * Mth.HALF_PI);
                body.yRot = 0.6f * back;
                rightArm.xRot = -2.5f * back;
                rightArm.zRot = 0.7f * back;
                rightArm.yRot = 0.5f * back;
            }
        }
    }

    // ------------------------------------------------------------------ la sirène

    private static final class Singer extends MobRenderer<Siren, SirenModel> {

        private static final ResourceLocation SKIN = sheet("sirene");

        Singer(EntityRendererProvider.Context context) {
            super(context, new SirenModel(SirenModel.plans().bakeRoot()), 0);
        }

        @Override
        public ResourceLocation getTextureLocation(Siren siren) {
            return SKIN;
        }
    }

    private static final class SirenModel extends HierarchicalModel<Siren> {

        private final ModelPart root;
        private final ModelPart head;
        private final ModelPart hair;
        private final ModelPart[] arms;
        private final ModelPart[] tail = new ModelPart[4];

        SirenModel(ModelPart root) {
            this.root = root;
            head = root.getChild("head");
            hair = head.getChild("hair");
            arms = new ModelPart[] {root.getChild("arm_right"), root.getChild("arm_left")};
            ModelPart link = root;
            for (int i = 0; i < tail.length; i++) {
                link = tail[i] = link.getChild("tail" + i);
            }
        }

        /** Le torse est tout en écailles, comme la queue. */
        static LayerDefinition plans() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4, -8, -4, 8, 8, 8)
                .texOffs(0, 17).addBox(-4.5f, -9, -4.5f, 9, 3, 9)
                .texOffs(38, 43).addBox(-4, -12, -4.8f, 8, 4, 1), PartPose.offset(0, 1, 0));
            head.addOrReplaceChild("hair", CubeListBuilder.create().texOffs(32, 0).addBox(-5, 0, -1, 10, 14, 3),
                PartPose.offsetAndRotation(0, -8, 4, 0.12f, 0, 0));
            for (int side = -1; side <= 1; side += 2) {
                head.addOrReplaceChild("lock" + side(side), CubeListBuilder.create().texOffs(46, 48).mirror(side < 0)
                    .addBox(-1, 0, -1.5f, 2, 11, 3), PartPose.offset(side * 4.2f, -7, 0.5f));
                head.addOrReplaceChild("ear" + side(side), CubeListBuilder.create().texOffs(38, 48).mirror(side < 0)
                    .addBox(-0.5f, -2.5f, 0, 1, 5, 3), PartPose.offsetAndRotation(side * 5, -3.5f, -2.5f, 0, side * 0.6f, 0));
                root.addOrReplaceChild("arm" + side(side), CubeListBuilder.create().texOffs(0, 29).mirror(side < 0)
                    .addBox(-1.5f, -1, -1.5f, 3, 10, 3), PartPose.offsetAndRotation(side * 5, 2, 0, -0.3f, 0, -side * 0.35f));
            }
            PartDefinition link = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(36, 17)
                .addBox(-3.5f, 0, -2, 7, 9, 4), PartPose.offset(0, 1, 0));
            link = root.addOrReplaceChild("tail0", CubeListBuilder.create().texOffs(12, 30).addBox(-3.5f, 0, -2.5f, 7, 7, 5),
                PartPose.offset(0, 9.5f, 0));
            link = link.addOrReplaceChild("tail1", CubeListBuilder.create().texOffs(36, 30).addBox(-2.5f, 0, -2, 5, 8, 4),
                PartPose.offset(0, 6.5f, 0));
            link = link.addOrReplaceChild("tail2", CubeListBuilder.create().texOffs(0, 43).addBox(-1.5f, 0, -1.5f, 3, 7, 3),
                PartPose.offset(0, 7.5f, 0));
            link.addOrReplaceChild("tail3", CubeListBuilder.create().texOffs(12, 43).addBox(-6, 0, -0.5f, 12, 7, 1),
                PartPose.offset(0, 6, 0));
            return LayerDefinition.create(mesh, 64, 64);
        }

        @Override
        public ModelPart root() {
            return root;
        }

        @Override
        public void setupAnim(Siren siren, float swing, float amount, float age, float headYaw, float headPitch) {
            head.yRot = headYaw * Mth.DEG_TO_RAD;
            head.xRot = headPitch * Mth.DEG_TO_RAD * 0.6f;
            head.zRot = 0.06f * Mth.sin(age * 0.06f);
            hair.xRot = 0.14f + 0.05f * Mth.sin(age * 0.08f);
            for (int s = 0; s < 2; s++) { // elle nage sur place, du bout des bras
                int side = 2 * s - 1;
                arms[s].xRot = -0.35f + 0.18f * Mth.sin(age * 0.08f + s);
                arms[s].zRot = -side * (0.55f + 0.2f * Mth.sin(age * 0.1f));
            }
            for (int i = 0; i < tail.length; i++) {
                tail[i].xRot = 0.16f + 0.2f * Mth.sin(age * 0.12f - i * 0.9f);
            }
        }
    }
}
