package fr.gabinsimond.waterline.mc.client.trinket;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.gabinsimond.waterline.core.trinket.Place;
import fr.gabinsimond.waterline.core.trinket.Trinket;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.client.season.Finery;
import fr.gabinsimond.waterline.mc.client.season.Sculpture;
import fr.gabinsimond.waterline.mc.net.TrinketView;
import fr.gabinsimond.waterline.mc.trinket.TrinketRegistry;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Les accessoires portés, dessinés sur chacun.
 *
 * <p>Une jambe de bois et un crochet prennent la place du membre : on cache celui du joueur, et on n'en redessine que
 * le haut, avec sa propre peau. Aucun n'aide ni ne trompe : un casque reste visible, l'invisibilité cache tout.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT)
public final class TrinketClient {

    private static final Map<UUID, Set<Trinket>> WORN = new HashMap<>();

    /** Ce qu'un écran fait essayer, le temps d'un dessin. */
    private static Set<Trinket> tried;

    private TrinketClient() {}

    public static void receive(TrinketView view) {
        WORN.put(view.player(), view.worn());
    }

    @SubscribeEvent
    public static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
        WORN.clear();
    }

    /** Dessine avec ces seuls accessoires sur tous ceux qu'on dessine. */
    public static void trying(Set<Trinket> trinkets, Runnable drawing) {
        tried = trinkets;
        try {
            drawing.run();
        } finally {
            tried = null;
        }
    }

    private static Set<Trinket> worn(Player player) {
        return player.isInvisible() || player.isSpectator() ? Set.of()
            : tried != null ? tried : WORN.getOrDefault(player.getUUID(), Set.of());
    }

    /** Juste avant le dessin : le jeu vient de remettre tous les membres, on retire ceux qui manquent. */
    @SubscribeEvent
    public static void onRender(RenderPlayerEvent.Pre event) {
        PlayerModel<AbstractClientPlayer> model = event.getRenderer().getModel();
        Set<Trinket> worn = worn(event.getEntity());
        if (worn.contains(Trinket.JAMBE_DE_BOIS)) {
            model.rightLeg.visible = false;
            model.rightPants.visible = false;
        }
        if (worn.contains(Trinket.CROCHET)) {
            model.leftArm.visible = false;
            model.leftSleeve.visible = false;
        }
    }

    // ------------------------------------------------------------------ dessiner

    @Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class TrinketLayers {

        private TrinketLayers() {}

        @SubscribeEvent
        public static void setup(FMLClientSetupEvent event) {
            event.enqueueWork(() -> MenuScreens.register(TrinketRegistry.MENU.get(), TrinketScreen::new));
        }

        @SubscribeEvent
        public static void models(EntityRenderersEvent.RegisterLayerDefinitions event) {
            event.registerLayerDefinition(stump("default"), () -> stumps(4));
            event.registerLayerDefinition(stump("slim"), () -> stumps(3));
        }

        @SubscribeEvent
        public static void layers(EntityRenderersEvent.AddLayers event) {
            for (String skin : event.getSkins()) {
                if (event.getSkin(skin) instanceof PlayerRenderer renderer) {
                    renderer.addLayer(new Layer(renderer, event.getEntityModels(), skin));
                }
            }
        }
    }

    private static ModelLayerLocation stump(String skin) {
        return new ModelLayerLocation(new ResourceLocation(Waterline.MOD_ID, "moignons"), skin);
    }

    /** Le haut d'une jambe et d'un bras, découpés dans la peau du joueur. @param arm la largeur de ses bras */
    private static LayerDefinition stumps(int arm) {
        MeshDefinition mesh = new MeshDefinition();
        CubeDeformation cloth = new CubeDeformation(0.25f);
        mesh.getRoot().addOrReplaceChild("rightLeg", CubeListBuilder.create().texOffs(0, 16).addBox(-2, 0, -2, 4, 5, 4)
            .texOffs(0, 32).addBox(-2, 0, -2, 4, 5, 4, cloth), PartPose.ZERO);
        mesh.getRoot().addOrReplaceChild("leftArm", CubeListBuilder.create().texOffs(32, 48).addBox(-1, -2, -2, arm, 9, 4)
            .texOffs(48, 48).addBox(-1, -2, -2, arm, 9, 4, cloth), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static final class Layer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

        private final Map<Trinket, ModelPart> models = new EnumMap<>(Trinket.class);
        private final ModelPart stumps;

        Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, EntityModelSet set,
              String skin) {
            super(parent);
            for (Trinket one : Trinket.values()) {
                models.put(one, set.bakeLayer(Sculpture.layer(one.id())));
            }
            stumps = set.bakeLayer(stump("slim".equals(skin) ? "slim" : "default"));
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                           float limbSwing, float limbSwingAmount, float partial, float age, float headYaw,
                           float headPitch) {
            for (Trinket one : worn(player)) {
                if (!hidden(one, player)) {
                    draw(one, pose, buffers, light, player);
                }
            }
        }

        /** Un casque se lit en combat : rien ne passe par-dessus. La tenue de rang a déjà son chapeau et son épaulette. */
        private static boolean hidden(Trinket one, AbstractClientPlayer player) {
            return one.place() == Place.HEAD && (!player.getItemBySlot(EquipmentSlot.HEAD).isEmpty() || Finery.dressed(player))
                || one.place() == Place.SHOULDER && Finery.dressed(player);
        }

        private void draw(Trinket one, PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player) {
            PlayerModel<AbstractClientPlayer> body = getParentModel();
            ModelPart root = models.get(one);
            boolean armoured = !player.getItemBySlot(EquipmentSlot.CHEST).isEmpty() && !Finery.dressed(player);
            fit(root, "head", body.head, 1);
            fit(root, "body", body.body, armoured ? 1.14f : 1);
            fit(root, "leftArm", body.leftArm, 1);
            fit(root, "rightArm", body.rightArm, armoured ? 1.2f : 1);
            fit(root, "rightLeg", body.rightLeg, 1);
            if (root.hasChild("traine")) {
                root.getChild("traine").visible = !player.isPassenger() && !player.isSleeping() && !player.isVisuallySwimming();
            }
            if (one == Trinket.JAMBE_DE_BOIS) {
                flesh("rightLeg", body.rightLeg, pose, buffers, light, player);
            } else if (one == Trinket.CROCHET) {
                flesh("leftArm", body.leftArm, pose, buffers, light, player);
            }
            int glow = one == Trinket.LANTERNE ? LightTexture.pack(Math.max(12, LightTexture.block(light)),
                LightTexture.sky(light)) : light;
            root.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(Sculpture.texture(one.id()))), glow,
                OverlayTexture.NO_OVERLAY);
        }

        /** @param wider par-dessus une cuirasse, il faut un tour de plus */
        private static void fit(ModelPart root, String name, ModelPart limb, float wider) {
            if (root.hasChild(name)) {
                ModelPart part = root.getChild(name);
                part.copyFrom(limb);
                part.xScale *= wider;
                part.zScale *= 1 + (wider - 1) * 2;
            }
        }

        private void flesh(String name, ModelPart limb, PoseStack pose, MultiBufferSource buffers, int light,
                           AbstractClientPlayer player) {
            ModelPart part = stumps.getChild(name);
            part.copyFrom(limb);
            VertexConsumer skin = buffers.getBuffer(RenderType.entityTranslucent(player.getSkinTextureLocation()));
            part.render(pose, skin, light, LivingEntityRenderer.getOverlayCoords(player, 0));
        }
    }
}
