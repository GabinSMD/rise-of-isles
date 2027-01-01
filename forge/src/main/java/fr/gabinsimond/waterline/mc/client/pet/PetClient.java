package fr.gabinsimond.waterline.mc.client.pet;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.gabinsimond.waterline.core.pet.Species;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.client.TalkScreen;
import fr.gabinsimond.waterline.mc.client.season.Monkeys;
import fr.gabinsimond.waterline.mc.client.season.Sculpture;
import fr.gabinsimond.waterline.mc.pet.Pet;
import fr.gabinsimond.waterline.mc.pet.PetRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** L'allure des familiers, sculptés par {@code scripts/modeler_familiers.py}. Perchés, ils tiennent sur l'épaule gauche. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class PetClient {

    private PetClient() {}

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(PetRegistry.PET.get(), Portrait::new);
    }

    /** Vrai si ce joueur a un familier près de lui : le singe de décoration lui laisse alors l'épaule. */
    public static boolean accompanied(Player player) {
        return !player.level().getEntitiesOfClass(Pet.class, player.getBoundingBox().inflate(40),
            pet -> pet.owned() && pet.master() == player).isEmpty();
    }

    private static final class Portrait extends EntityRenderer<Pet> {

        private final Monkeys.Figure monkey;
        private final Monkeys.Figure dressed;
        private final Parrot parrot;
        private final Hermit hermit;

        Portrait(EntityRendererProvider.Context context) {
            super(context);
            monkey = new Monkeys.Figure(context.bakeLayer(Sculpture.layer("familier_singe_0")));
            dressed = new Monkeys.Figure(context.bakeLayer(Sculpture.layer("singe")));
            parrot = new Parrot(context.bakeLayer(Sculpture.layer("familier_perroquet_0")));
            hermit = new Hermit(context.bakeLayer(Sculpture.layer("familier_ermite_0")));
            shadowRadius = 0.25f;
        }

        @Override
        public void render(Pet pet, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            Player master = pet.master();
            Minecraft game = Minecraft.getInstance();
            boolean posing = TalkScreen.posing();
            boolean perched = pet.perched() && !posing;
            shadowStrength = perched ? 0 : 1;
            if (pet.isInvisible() || perched && (master == null || master.isInvisible() || master.isSpectator()
                    || master == game.getCameraEntity() && game.options.getCameraType().isFirstPerson())) {
                return;
            }
            pose.pushPose();
            float facing = Mth.rotLerp(partial, pet.yBodyRotO, pet.yBodyRot);
            float head = Mth.wrapDegrees(Mth.rotLerp(partial, pet.yHeadRotO, pet.yHeadRot) - facing);
            float scale = pet.species() == Species.PERROQUET ? 0.75f : pet.species() == Species.ERMITE ? 0.95f : 0.85f;
            if (posing) {
                scale *= 1.15f;
                head = 10;
            }
            if (perched) {
                facing = Mth.rotLerp(partial, master.yBodyRotO, master.yBodyRot);
                head = Mth.wrapDegrees(Mth.rotLerp(partial, master.yHeadRotO, master.yHeadRot) - facing);
                var at = master.getPosition(partial).subtract(pet.getPosition(partial));
                pose.translate(at.x, at.y + (master.isCrouching() ? 1.12 : 1.4), at.z);
                scale *= pet.species() == Species.ERMITE ? 0.58f : 0.72f;
            }
            pose.mulPose(Axis.YP.rotationDegrees(180 - facing));
            if (perched) {
                boolean shell = pet.species() == Species.ERMITE; // ses pinces passeraient devant le visage
                pose.translate(shell ? -0.47 : -0.4, 0, shell ? -0.08 : 0);
            }
            float age = pet.tickCount + partial;
            float hurt = pet.hurtTime > 0 ? Mth.sin((pet.hurtTime - partial) * 2) * 0.12f : 0;
            pose.scale(-scale, -scale, scale);
            pose.mulPose(Axis.ZP.rotation(hurt));
            pose.translate(0, -1.501f, 0);
            float step = pet.walkAnimation.position(partial);
            float pace = perched || posing ? 0 : Math.min(1, pet.walkAnimation.speed(partial) * 1.4f);
            float look = Mth.clamp(head, -60, 60);
            float up = Mth.lerp(partial, pet.xRotO, pet.getXRot());
            switch (pet.species()) {
                case SINGE -> {
                    boolean gabier = master != null && Monkeys.gabier(master);
                    (gabier ? dressed : monkey).draw(gabier ? "singe" : "familier_singe_" + pet.coat(), pose, buffers, light, age,
                        step, pace, posing ? 0 : pet.seated(partial) * 0.9f, look, up);
                }
                case PERROQUET -> parrot.draw("familier_perroquet_" + pet.coat(), pose, buffers, light, age, step, pace, look,
                    !pet.onGround() && !perched && !posing);
                case ERMITE -> hermit.draw("familier_ermite_" + pet.coat(), pose, buffers, light, age, step, pace, pet.digging(),
                    pet.seated(partial));
            }
            pose.popPose();
            ItemStack carried = pet.carried();
            if (!carried.isEmpty() && !posing) {
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(180 - facing));
                // Tenu à bout de bras, devant le museau : tout le monde voit ce qu'il emporte.
                pose.translate(0, pet.species() == Species.ERMITE ? 0.42 : 0.5 + 0.05 * Mth.sin(age * 0.6f), -0.62);
                pose.scale(0.55f, 0.55f, 0.55f);
                game.getItemRenderer().renderStatic(carried, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, pose,
                    buffers, pet.level(), pet.getId());
                pose.popPose();
            }
            super.render(pet, yaw, partial, pose, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(Pet pet) {
            return Sculpture.texture("familier_" + pet.species().id() + "_" + pet.coat());
        }
    }

    private static final class Parrot {

        private final ModelPart root;
        private final ModelPart body;
        private final ModelPart head;
        private final ModelPart[] wings;
        private final ModelPart tail;

        Parrot(ModelPart root) {
            this.root = root;
            body = root.getChild("corps");
            head = body.getChild("tete");
            wings = new ModelPart[] {body.getChild("aile_droite"), body.getChild("aile_gauche")};
            tail = body.getChild("queue");
        }

        void draw(String skin, PoseStack pose, MultiBufferSource buffers, int light, float age, float step, float pace,
                  float look, boolean aloft) {
            root.getAllParts().forEach(ModelPart::resetPose);
            head.yRot = look * Mth.DEG_TO_RAD;
            head.zRot = Mth.sin(age * 0.021f) > 0.6f ? 0.35f * Mth.sin(age * 0.05f) : 0; // il penche la tête, curieux
            head.y += 0.3f * Mth.sin(age * 0.11f);
            body.zRot = 0.14f * Mth.sin(step * 0.9f) * pace;
            tail.xRot += 0.06f * Mth.sin(age * 0.09f);
            float flap = aloft ? 1.1f + 0.7f * Mth.sin(age * 1.3f) : Mth.sin(age * 0.013f) > 0.97f ? 0.5f + 0.4f * Mth.sin(age) : 0;
            wings[0].zRot = flap;
            wings[1].zRot = -flap;
            Sculpture.draw(root, skin, pose, buffers, light);
        }
    }

    private static final class Hermit {

        private final ModelPart root;
        private final ModelPart body;
        private final ModelPart lid;
        private final ModelPart[] claws;
        private final ModelPart[][] legs = new ModelPart[2][3];
        private final ModelPart[] eyes;

        Hermit(ModelPart root) {
            this.root = root;
            body = root.getChild("corps");
            lid = body.getChild("coffre").getChild("couvercle");
            claws = new ModelPart[] {body.getChild("pince_droit"), body.getChild("pince_gauche")};
            eyes = new ModelPart[] {body.getChild("oeil_droit"), body.getChild("oeil_gauche")};
            for (int i = 0; i < 3; i++) {
                legs[0][i] = body.getChild("patte_droit_" + i);
                legs[1][i] = body.getChild("patte_gauche_" + i);
            }
        }

        void draw(String skin, PoseStack pose, MultiBufferSource buffers, int light, float age, float step, float pace,
                  boolean digging, float seated) {
            root.getAllParts().forEach(ModelPart::resetPose);
            body.y += 0.25f * Mth.sin(age * 0.09f) + 0.9f * seated;
            body.zRot = 0.06f * Mth.sin(step * 1.1f) * pace;
            lid.xRot += 0.1f + 0.1f * Math.max(0, Mth.sin(age * 0.07f)) + 0.2f * pace * Math.abs(Mth.sin(step * 1.1f));
            for (int side = 0; side < 2; side++) {
                int out = side == 0 ? -1 : 1;
                for (int i = 0; i < 3; i++) {
                    float beat = step * 1.6f + i * 2.1f + side * Mth.PI;
                    legs[side][i].zRot += out * 0.35f * pace * Math.max(0, Mth.sin(beat)) * -1;
                    legs[side][i].yRot += 0.35f * pace * Mth.cos(beat);
                }
                claws[side].xRot = digging ? 0.5f + 0.5f * Mth.sin(age * 0.9f + side * Mth.PI)
                    : -0.1f - 0.12f * Math.max(0, Mth.sin(age * 0.08f + side));
                eyes[side].zRot += 0.1f * Mth.sin(age * 0.06f + side);
            }
            if (digging) {
                body.xRot = 0.22f;
            }
            Sculpture.draw(root, skin, pose, buffers, light);
        }
    }
}
