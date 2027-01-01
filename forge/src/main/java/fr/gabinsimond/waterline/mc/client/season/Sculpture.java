package fr.gabinsimond.waterline.mc.client.season;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import fr.gabinsimond.waterline.core.trinket.Trinket;
import fr.gabinsimond.waterline.mc.Waterline;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Nos modèles, sculptés par {@code scripts/modeler_recompenses.py}, {@code modeler_accessoires.py} et
 * {@code habiller_habitants.py}, et lus au format
 * de Blockbench. Le jeu les dessine ensuite comme les siens : rien à ajouter au modpack.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class Sculpture {

    private static final List<String> NAMES = List.of("singe", "flibustier", "manteau", "hampe", "coiffes",
        "familier_singe_0", "familier_perroquet_0", "familier_ermite_0");

    private static final Set<String> TRINKETS = Stream.of(Trinket.values()).map(Trinket::id)
        .collect(Collectors.toSet());

    private Sculpture() {}

    @SubscribeEvent
    public static void models(EntityRenderersEvent.RegisterLayerDefinitions event) {
        NAMES.forEach(name -> event.registerLayerDefinition(layer(name), () -> read(name)));
        TRINKETS.forEach(name -> event.registerLayerDefinition(layer(name), () -> read(name)));
    }

    public static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(new ResourceLocation(Waterline.MOD_ID, name), "main");
    }

    public static ResourceLocation texture(String name) {
        String shelf = name.startsWith("coiffes") ? "habitant/" : name.startsWith("familier") ? "familier/"
            : TRINKETS.contains(name) ? "accessoire/" : "recompense/";
        return new ResourceLocation(Waterline.MOD_ID, "textures/entity/" + shelf + name + ".png");
    }

    /** L'étoffe et le bois d'abord, puis le métal, sur la même forme. */
    public static void draw(ModelPart part, String name, PoseStack pose, MultiBufferSource buffers, int light) {
        for (String sheet : new String[] {name, name + "_metal"}) {
            if (sheet.startsWith("familier_singe") && sheet.endsWith("_metal")) {
                continue; // il ne porte rien
            }
            part.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(texture(sheet))), light,
                OverlayTexture.NO_OVERLAY);
        }
    }

    // ------------------------------------------------------------------ lire

    /** Blockbench compte la hauteur vers le haut depuis le sol, le jeu vers le bas depuis la nuque. */
    public static LayerDefinition read(String name) {
        JsonObject geometry;
        try (var in = new InputStreamReader(Sculpture.class.getResourceAsStream(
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
                    from[2] - pivot[2], size[0], size[1], size[2],
                    new CubeDeformation(cube.has("inflate") ? cube.get("inflate").getAsFloat() : 0));
            }
            float[] turn = bone.has("rotation") ? numbers(bone.getAsJsonArray("rotation")) : new float[3];
            String parent = bone.has("parent") ? bone.get("parent").getAsString() : "";
            float[] base = pivots.getOrDefault(parent, new float[] {0, 24, 0});
            parts.put(bone.get("name").getAsString(), parts.getOrDefault(parent, mesh.getRoot()).addOrReplaceChild(
                bone.get("name").getAsString(), cubes, PartPose.offsetAndRotation(pivot[0] - base[0],
                    base[1] - pivot[1], pivot[2] - base[2], (float) Math.toRadians(turn[0]),
                    (float) Math.toRadians(turn[1]), (float) Math.toRadians(turn[2]))));
            pivots.put(bone.get("name").getAsString(), pivot);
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
