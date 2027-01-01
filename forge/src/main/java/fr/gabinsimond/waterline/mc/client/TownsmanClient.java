package fr.gabinsimond.waterline.mc.client;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import fr.gabinsimond.waterline.core.folk.Attire;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.client.season.Sculpture;
import fr.gabinsimond.waterline.mc.folk.FolkRegistry;
import fr.gabinsimond.waterline.mc.folk.Speaker;
import fr.gabinsimond.waterline.mc.hands.HandsRegistry;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** L'allure des habitants et des marins engagés : le corps d'un joueur, et par-dessus leurs chapeaux, leurs barbes, leurs basques. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class TownsmanClient {

    private TownsmanClient() {}

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(FolkRegistry.TOWNSMAN.get(), Portrait::new);
        event.registerEntityRenderer(HandsRegistry.SHIPMATE.get(), Portrait::new);
        event.registerEntityRenderer(HandsRegistry.PERCH.get(), NoopRenderer::new);
    }

    private static final class Body<T extends Mob & Speaker> extends PlayerModel<T> {
        Body(ModelPart root, boolean slim) {
            super(root, slim);
        }

        @Override
        public void setupAnim(T one, float swing, float amount, float age, float yaw, float pitch) {
            super.setupAnim(one, swing, amount, age, yaw, pitch);
            if (TalkScreen.speaking(one)) { // il parle avec la main
                rightArm.xRot = -0.75f + Mth.sin(age * 0.35f) * 0.22f;
                rightArm.yRot = -0.25f + Mth.sin(age * 0.22f) * 0.18f;
            } else if (one.attire().face() % 2 == 1 && one.getMainHandItem().isEmpty() && amount < 0.05f) {
                rightArm.xRot = leftArm.xRot = 0.42f; // les mains dans le dos
                rightArm.zRot = -0.22f;
                leftArm.zRot = 0.22f;
            }
            rightSleeve.copyFrom(rightArm);
            leftSleeve.copyFrom(leftArm);
        }
    }

    private static final class Portrait<T extends Mob & Speaker> extends HumanoidMobRenderer<T, PlayerModel<T>> {

        private final PlayerModel<T> man;
        private final PlayerModel<T> woman;
        private final Map<Attire, ResourceLocation> skins = new HashMap<>();

        Portrait(EntityRendererProvider.Context context) {
            super(context, new Body<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5f);
            man = model;
            woman = new Body<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
            addLayer(new Pieces<>(this, context.getModelSet(), one -> one.attire().id()));
        }

        @Override
        public void render(T one, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            model = one.attire().woman() ? woman : man;
            super.render(one, yaw, partial, pose, buffers, light);
        }

        /** La taille d'un joueur, et non celle d'un modèle nu. */
        @Override
        protected void scale(T one, PoseStack pose, float partial) {
            pose.scale(0.9375f, 0.9375f, 0.9375f);
        }

        @Override
        protected boolean shouldShowName(T one) {
            return !TalkScreen.facing(one) && super.shouldShowName(one);
        }

        @Override
        public ResourceLocation getTextureLocation(T one) {
            return skins.computeIfAbsent(one.attire(), attire ->
                new ResourceLocation(Waterline.MOD_ID, "textures/entity/habitant/" + attire.id() + ".png"));
        }
    }

    /** Ce qui dépasse du corps. Qui porte quoi est écrit par {@code scripts/habiller_habitants.py}. */
    static final class Pieces<T extends Mob> extends RenderLayer<T, PlayerModel<T>> {

        private static final String NAME = "coiffes";
        private final Map<String, List<String>> worn = read();
        private final ModelPart root;
        private final Function<T, String> attire;

        /** @param attire le nom de la tenue, celui de son image */
        Pieces(RenderLayerParent<T, PlayerModel<T>> parent, EntityModelSet models, Function<T, String> attire) {
            super(parent);
            this.attire = attire;
            root = models.bakeLayer(Sculpture.layer(NAME));
        }

        private static Map<String, List<String>> read() {
            Map<String, List<String>> all = new HashMap<>();
            try (var in = new InputStreamReader(TownsmanClient.class.getResourceAsStream(
                    "/assets/" + Waterline.MOD_ID + "/modeles/habitants.json"), StandardCharsets.UTF_8)) {
                JsonParser.parseReader(in).getAsJsonObject().entrySet().forEach(entry -> {
                    List<String> pieces = new ArrayList<>();
                    entry.getValue().getAsJsonArray().forEach(piece -> pieces.add(piece.getAsString()));
                    all.put(entry.getKey(), pieces);
                });
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return all;
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, T one, float swing, float amount,
                           float partial, float age, float yaw, float pitch) {
            if (one.isInvisible()) {
                return;
            }
            for (String name : worn.getOrDefault(attire.apply(one), List.of())) {
                ModelPart piece = root.getChild(name);
                boolean tails = name.startsWith("basques");
                if (tails) { // les pans suivent la marche
                    float lift = 0.16f + Math.abs(Mth.cos(swing * 0.6662f)) * 0.8f * amount;
                    piece.getChild(name + "_d").xRot = lift;
                    piece.getChild(name + "_g").xRot = lift;
                }
                pose.pushPose();
                (tails || name.equals("epaulettes") ? getParentModel().body : getParentModel().head).translateAndRotate(pose);
                Sculpture.draw(piece, NAME, pose, buffers, light);
                pose.popPose();
            }
        }
    }
}
