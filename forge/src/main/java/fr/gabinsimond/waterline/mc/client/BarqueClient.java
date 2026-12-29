package fr.gabinsimond.waterline.mc.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.mooring.Barque;
import fr.gabinsimond.waterline.mc.mooring.MooringRegistry;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.model.geom.ModelLayerLocation;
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

/** L'allure de la barque, sculptée par {@code scripts/modeler_barque.py}, et le mouvement de ses rames. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class BarqueClient {

    private static final ModelLayerLocation LAYER =
        new ModelLayerLocation(new ResourceLocation(Waterline.MOD_ID, "barque"), "main");
    private static final ResourceLocation TEXTURE =
        new ResourceLocation(Waterline.MOD_ID, "textures/entity/barque.png");

    /** Le retard du second rameur, en radians : deux hommes ne tirent jamais tout à fait ensemble. */
    private static final float BEHIND = 0.25f;

    private BarqueClient() {}

    @SubscribeEvent
    public static void models(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LAYER, () -> read("barque"));
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(MooringRegistry.BARQUE.get(), Portrait::new);
    }

    /** Où en est le coup de rame : l'angle vers l'arrière, et la pelle dans l'eau ou en l'air, de −1 à 1. */
    public static float[] stroke(Barque barque, int side, int rower, float partial) {
        float time = barque.getRowingTime(side, partial);
        if (time == 0) {
            return new float[] {0, 0.35f};
        }
        time -= rower * BEHIND;
        return new float[] {Mth.sin(time), -Mth.cos(time)};
    }

    private static final class Portrait extends EntityRenderer<Barque> {

        private final ModelPart root;

        Portrait(EntityRendererProvider.Context context) {
            super(context);
            shadowRadius = 1.1f;
            root = context.bakeLayer(LAYER);
        }

        @Override
        public ResourceLocation getTextureLocation(Barque barque) {
            return TEXTURE;
        }

        @Override
        public void render(Barque barque, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(180 - yaw));
            float hurt = barque.getHurtTime() - partial;
            if (hurt > 0) {
                pose.mulPose(Axis.ZP.rotationDegrees(
                    Mth.sin(hurt) * hurt * Math.max(0, barque.getDamage() - partial) / 10 * barque.getHurtDir()));
            }
            // Un léger roulis : elle est petite, la mer la porte.
            float time = barque.tickCount + partial + barque.getId() * 37;
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(time * 0.07f) * 1.6f));
            pose.mulPose(Axis.XP.rotationDegrees(Mth.sin(time * 0.05f) * 0.9f));
            pose.scale(-1, -1, 1);
            pose.translate(0, -1.5f, 0);

            int rowers = Math.min(2, barque.getPassengers().size());
            row(barque, "nage", 0, partial, true);
            row(barque, "pointe", 1, partial, rowers > 1);
            root.getChild("rangees").visible = rowers < 2;
            ModelPart glow = root.getChild("lueur");
            ModelPart mask = root.getChild("etanche");
            glow.visible = false;
            mask.visible = false;
            root.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light, OverlayTexture.NO_OVERLAY);
            glow.visible = true;
            glow.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY);
            if (!barque.isUnderWater()) {
                // Efface la mer à l'intérieur de la coque, comme dans un canot de Minecraft.
                mask.visible = true;
                mask.render(pose, buffers.getBuffer(RenderType.waterMask()), light, OverlayTexture.NO_OVERLAY);
            }
            pose.popPose();
            super.render(barque, yaw, partial, pose, buffers, light);
        }

        private void row(Barque barque, String pair, int rower, float partial, boolean manned) {
            for (int side = 0; side < 2; side++) {
                ModelPart oar = root.getChild("rame_" + pair + (side == 0 ? "_gauche" : "_droite"));
                oar.visible = manned;
                float[] stroke = stroke(barque, side, rower, partial);
                float out = side == 0 ? 1 : -1;
                oar.yRot = out * stroke[0] * 0.55f;
                oar.zRot = out * (0.27f - stroke[1] * 0.17f);
            }
        }
    }

    // ------------------------------------------------------------------ lire

    /** Blockbench compte la hauteur vers le haut depuis le sol, le jeu vers le bas depuis la nuque. */
    private static LayerDefinition read(String name) {
        JsonObject geometry;
        try (var in = new InputStreamReader(BarqueClient.class.getResourceAsStream(
                "/assets/" + Waterline.MOD_ID + "/modeles/" + name + ".json"), StandardCharsets.UTF_8)) {
            geometry = JsonParser.parseReader(in).getAsJsonObject().getAsJsonArray("minecraft:geometry").get(0)
                .getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        MeshDefinition mesh = new MeshDefinition();
        Map<String, PartDefinition> parts = new HashMap<>();
        Map<String, float[]> pivots = new HashMap<>();
        for (JsonElement one : geometry.getAsJsonArray("bones")) {
            JsonObject bone = one.getAsJsonObject();
            float[] pivot = numbers(bone.getAsJsonArray("pivot"));
            CubeListBuilder cubes = CubeListBuilder.create();
            for (JsonElement each : bone.getAsJsonArray("cubes")) {
                JsonObject cube = each.getAsJsonObject();
                float[] from = numbers(cube.getAsJsonArray("origin"));
                float[] size = numbers(cube.getAsJsonArray("size"));
                float[] uv = numbers(cube.getAsJsonArray("uv"));
                cubes.texOffs((int) uv[0], (int) uv[1]).addBox(from[0] - pivot[0], pivot[1] - from[1] - size[1],
                    from[2] - pivot[2], size[0], size[1], size[2]);
            }
            float[] turn = bone.has("rotation") ? numbers(bone.getAsJsonArray("rotation")) : new float[3];
            String parent = bone.has("parent") ? bone.get("parent").getAsString() : "";
            float[] base = pivots.getOrDefault(parent, new float[] {0, 24, 0});
            String own = bone.get("name").getAsString();
            parts.put(own, parts.getOrDefault(parent, mesh.getRoot()).addOrReplaceChild(own, cubes,
                PartPose.offsetAndRotation(pivot[0] - base[0], base[1] - pivot[1], pivot[2] - base[2],
                    turn[0] * Mth.DEG_TO_RAD, turn[1] * Mth.DEG_TO_RAD, turn[2] * Mth.DEG_TO_RAD)));
            pivots.put(own, pivot);
        }
        JsonObject sheet = geometry.getAsJsonObject("description");
        return LayerDefinition.create(mesh, sheet.get("texture_width").getAsInt(),
            sheet.get("texture_height").getAsInt());
    }

    private static float[] numbers(JsonArray array) {
        float[] all = new float[array.size()];
        for (int i = 0; i < all.length; i++) {
            all[i] = array.get(i).getAsFloat();
        }
        return all;
    }
}
