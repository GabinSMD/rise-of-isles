package fr.gabinsimond.waterline.mc.client.season;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.gabinsimond.waterline.core.season.Career.Worn;
import fr.gabinsimond.waterline.core.season.Reward;
import fr.gabinsimond.waterline.core.season.Reward.Kind;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.net.FineryView;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.model.ParrotModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Ce que chacun porte de ses récompenses de rang.
 *
 * <p>La tenue cache l'armure sans tromper personne : son métal prend la couleur de celui qu'on porte dessous,
 * et un joueur invisible n'en montre rien, comme sans elle.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT)
public final class Finery {

    private static final Map<UUID, List<Worn>> WORN = new HashMap<>();

    /** Ce que l'écran fait essayer au joueur, le temps d'un dessin. */
    private static Worn tried;

    private Finery() {}

    public static void receive(FineryView view) {
        if (view.worn().isEmpty()) {
            WORN.remove(view.player());
        } else {
            WORN.put(view.player(), view.worn());
        }
    }

    @SubscribeEvent
    public static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
        WORN.clear();
    }

    /** Dessine avec cette seule pièce sur tous ceux qu'on dessine. */
    static void trying(Worn worn, Runnable drawing) {
        tried = worn;
        try {
            drawing.run();
        } finally {
            tried = null;
        }
    }

    static Reward of(Player player, Kind kind) {
        for (Worn worn : tried != null ? List.of(tried) : WORN.getOrDefault(player.getUUID(), List.of())) {
            if (worn.reward().kind() == kind) {
                return worn.reward();
            }
        }
        return null;
    }

    private static boolean seen(LivingEntity one) {
        return one instanceof AbstractClientPlayer && !one.isInvisible() && !one.isSpectator();
    }

    /** Vrai quand la tenue remplace l'armure au dessin. */
    public static boolean dressed(LivingEntity one) {
        return seen(one) && of((Player) one, Kind.OUTFIT) != null;
    }

    /** Vrai quand un manteau est sur ses épaules. Des élytres prennent sa place. */
    public static boolean cloaked(LivingEntity one) {
        return seen(one) && of((Player) one, Kind.COAT) != null
            && !one.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA);
    }

    // ------------------------------------------------------------------ dessiner

    @Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class FineryLayers {

        private FineryLayers() {}

        @SubscribeEvent
        public static void finery(EntityRenderersEvent.AddLayers event) {
            for (String skin : event.getSkins()) {
                if (event.getSkin(skin) instanceof PlayerRenderer renderer) {
                    renderer.addLayer(new Outfit(renderer, event.getEntityModels()));
                    renderer.addLayer(new Coat(renderer, event.getEntityModels()));
                    renderer.addLayer(new Perch(renderer, event.getEntityModels()));
                }
            }
        }
    }

    private static final class Outfit extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

        private static final String NAME = "flibustier";
        private final ModelPart root;

        Outfit(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, EntityModelSet models) {
            super(parent);
            root = models.bakeLayer(Sculpture.layer(NAME));
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                           float limbSwing, float limbSwingAmount, float partial, float age, float headYaw,
                           float headPitch) {
            if (!dressed(player)) {
                return;
            }
            ModelPart body = root.getChild("body");
            boolean coat = cloaked(player);
            List.of("col", "basque_droite", "basque_gauche").forEach(name -> body.getChild(name).visible = !coat);
            float stride = Mth.cos(limbSwing * 0.6662f) * 0.9f * limbSwingAmount;
            body.getChild("pan_droite").xRot = Math.min(-0.1f, -Math.abs(stride)) - (player.isCrouching() ? 0.5f : 0);
            body.getChild("pan_gauche").xRot = body.getChild("pan_droite").xRot;
            body.getChild("basque_droite").xRot = 0.2f + Math.abs(stride) * 0.9f;
            body.getChild("basque_gauche").xRot = body.getChild("basque_droite").xRot;
            PlayerModel<AbstractClientPlayer> model = getParentModel();
            piece("head", model.head, EquipmentSlot.HEAD, pose, buffers, light, player);
            piece("body", model.body, EquipmentSlot.CHEST, pose, buffers, light, player);
            piece("rightArm", model.rightArm, EquipmentSlot.CHEST, pose, buffers, light, player);
            piece("leftArm", model.leftArm, EquipmentSlot.CHEST, pose, buffers, light, player);
            EquipmentSlot legs = player.getItemBySlot(EquipmentSlot.LEGS).isEmpty() ? EquipmentSlot.FEET
                : EquipmentSlot.LEGS;
            if (model.rightLeg.visible || !player.getItemBySlot(legs).isEmpty()) { // une jambe de bois se montre
                piece("rightLeg", model.rightLeg, legs, pose, buffers, light, player);
            }
            piece("leftLeg", model.leftLeg, legs, pose, buffers, light, player);
        }

        private void piece(String name, ModelPart limb, EquipmentSlot slot, PoseStack pose, MultiBufferSource buffers,
                           int light, AbstractClientPlayer player) {
            ModelPart part = root.getChild(name);
            part.copyFrom(limb);
            part.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(Sculpture.texture(NAME))), light,
                OverlayTexture.NO_OVERLAY);
            int tint = metal(player, slot);
            part.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(
                Sculpture.texture(tint < 0 ? NAME + "_metal" : NAME + "_metal_nu"))), light, OverlayTexture.NO_OVERLAY,
                tint < 0 ? 1 : (tint >> 16 & 255) / 255f, tint < 0 ? 1 : (tint >> 8 & 255) / 255f,
                tint < 0 ? 1 : (tint & 255) / 255f, 1);
        }

        /** La couleur de la vraie armure, pour qu'un adversaire la lise ; négatif s'il n'y en a pas. */
        private static int metal(Player player, EquipmentSlot slot) {
            if (!(player.getItemBySlot(slot).getItem() instanceof ArmorItem armour)) {
                return -1;
            }
            return !(armour.getMaterial() instanceof ArmorMaterials material) ? 0xE4E8EE : switch (material) {
                case LEATHER -> 0xB07A4C;
                case CHAIN -> 0x9AA0AA;
                case GOLD -> 0xFFD84F;
                case DIAMOND -> 0x5FE0D6;
                case NETHERITE -> 0x6A5C68;
                case TURTLE -> 0x5FBF6A;
                default -> 0xE4E8EE;
            };
        }
    }

    /** Cinq volées de drap : chacune suit la précédente avec un temps de retard. */
    private static final class Coat extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

        private static final String NAME = "manteau";
        private static final int FOLDS = 5;
        private final ModelPart root;

        Coat(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, EntityModelSet models) {
            super(parent);
            root = models.bakeLayer(Sculpture.layer(NAME));
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                           float limbSwing, float limbSwingAmount, float partial, float age, float headYaw,
                           float headPitch) {
            if (!cloaked(player)) {
                return;
            }
            // Le jeu suit déjà un point qui traîne derrière chaque joueur.
            double x = Mth.lerp(partial, player.xCloakO, player.xCloak) - Mth.lerp(partial, player.xo, player.getX());
            double y = Mth.lerp(partial, player.yCloakO, player.yCloak) - Mth.lerp(partial, player.yo, player.getY());
            double z = Mth.lerp(partial, player.zCloakO, player.zCloak) - Mth.lerp(partial, player.zo, player.getZ());
            float yaw = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot) * Mth.DEG_TO_RAD;
            float behind = Mth.clamp((float) (x * Mth.sin(yaw) - z * Mth.cos(yaw)), 0, 1.5f);
            float aside = Mth.clamp((float) (x * Mth.cos(yaw) + z * Mth.sin(yaw)), -1, 1);
            float fall = Mth.clamp((float) y, -0.4f, 1.2f);
            float lift = 0.06f + 0.62f * behind + 0.5f * fall + 0.35f * limbSwingAmount;
            ModelPart body = root.getChild("body");
            body.copyFrom(getParentModel().body);
            if (player.isCrouching()) {
                lift += 0.12f; // penché, le dos sort du drap
            }
            body.getChild("pelerine").xRot = lift * 0.55f + 0.05f;
            ModelPart fold = body;
            for (int i = 0; i < FOLDS; i++) {
                fold = fold.getChild("drap_" + i);
                float ripple = Mth.sin(age * 0.09f - i * 0.9f) * (0.015f + 0.05f * Math.min(1, behind + limbSwingAmount));
                fold.xRot = lift * (i == 0 ? 0.5f : i < 3 ? 0.22f : 0.08f) + ripple * (i + 1) * 0.6f;
                fold.zRot = aside * 0.05f;
            }
            Sculpture.draw(body, NAME, pose, buffers, light);
        }
    }

    /** Le perroquet d'or, avec l'allure de ceux du jeu. */
    private static final class Perch extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

        private static final ResourceLocation GOLD =
            new ResourceLocation(Waterline.MOD_ID, "textures/entity/perroquet_or.png");
        private final ParrotModel parrot;

        Perch(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, EntityModelSet models) {
            super(parent);
            parrot = new ParrotModel(models.bakeLayer(ModelLayers.PARROT));
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                           float limbSwing, float limbSwingAmount, float partial, float age, float headYaw,
                           float headPitch) {
            if (!seen(player) || of(player, Kind.FAMILIAR) != Reward.PERROQUET_OR
                    || !player.getShoulderEntityRight().isEmpty()) {
                return;
            }
            pose.pushPose();
            pose.translate(-0.4, player.isCrouching() ? -1.3 : -1.5, 0);
            parrot.renderOnShoulder(pose, buffers.getBuffer(parrot.renderType(GOLD)), light,
                OverlayTexture.NO_OVERLAY, limbSwing, limbSwingAmount, headYaw, headPitch, player.tickCount);
            pose.popPose();
        }
    }
}
