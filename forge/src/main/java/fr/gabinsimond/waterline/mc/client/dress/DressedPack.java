package fr.gabinsimond.waterline.mc.client.dress;

import com.mojang.blaze3d.platform.NativeImage;
import fr.gabinsimond.waterline.mc.Waterline;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.resources.IoSupplier;

/**
 * Un pack de ressources qui n'existe sur aucun disque : il lit les images d'interface du jeu
 * installé et les rend rhabillées. Voir {@link Dresser} pour la raison.
 */
final class DressedPack implements PackResources {

    static final String ID = "waterline_habillage";

    private static final String FOLDER = "textures/gui/";
    private static final String SUFFIX = ".png";
    private static final ResourceLocation SHEET =
        new ResourceLocation(Waterline.MOD_ID, FOLDER + "habillage.png");

    private static final Set<String> NAMES = Set.copyOf(List.of(
        "widgets", "icons", "slider", "checkbox", "tab_button", "recipe_button", "recipe_book",
        "accessibility", "report_button", "toasts", "social_interactions", "demo_background",
        "options_background", "light_dirt_background",
        "advancements/window", "advancements/tabs", "advancements/widgets",
        "container/anvil", "container/beacon", "container/blast_furnace", "container/brewing_stand",
        "container/cartography_table", "container/crafting_table", "container/dispenser",
        "container/enchanting_table", "container/furnace", "container/gamemode_switcher",
        "container/generic_54", "container/grindstone", "container/hopper", "container/horse",
        "container/inventory", "container/loom", "container/shulker_box", "container/smithing",
        "container/smoker", "container/stats_icons", "container/stonecutter", "container/villager2",
        "container/creative_inventory/tabs", "container/creative_inventory/tab_items",
        "container/creative_inventory/tab_item_search",
        "container/creative_inventory/tab_inventory"));

    @Override
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation place) {
        String path = place.getPath();
        if (type != PackType.CLIENT_RESOURCES || !path.startsWith(FOLDER) || !path.endsWith(SUFFIX)
            || !place.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE)) {
            return null;
        }
        String name = path.substring(FOLDER.length(), path.length() - SUFFIX.length());
        return NAMES.contains(name) ? () -> dressed(name, place) : null;
    }

    private static InputStream dressed(String name, ResourceLocation place) throws IOException {
        IoSupplier<InputStream> original = Minecraft.getInstance().getVanillaPackResources()
            .getResource(PackType.CLIENT_RESOURCES, place);
        if (original == null) {
            throw new IOException("Image absente du jeu : " + place);
        }
        try (InputStream in = original.get(); NativeImage image = NativeImage.read(in)) {
            int[] pixels = pixels(image);
            new Dresser(sheet()).dress(name, pixels, image.getWidth());
            for (int i = 0; i < pixels.length; i++) {
                image.setPixelRGBA(i % image.getWidth(), i / image.getWidth(), swap(pixels[i]));
            }
            return new ByteArrayInputStream(image.asByteArray());
        }
    }

    private static int[] sheet() throws IOException {
        try (InputStream in = DressedPack.class.getResourceAsStream(
                "/assets/" + SHEET.getNamespace() + "/" + SHEET.getPath())) {
            if (in == null) {
                throw new IOException("Image absente du mod : " + SHEET);
            }
            try (NativeImage image = NativeImage.read(in)) {
                return pixels(image);
            }
        }
    }

    private static int[] pixels(NativeImage image) {
        int[] pixels = new int[image.getWidth() * image.getHeight()];
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = swap(image.getPixelRGBA(i % image.getWidth(), i / image.getWidth()));
        }
        return pixels;
    }

    /** {@code NativeImage} range le bleu et le rouge à l'envers d'ARGB. */
    private static int swap(int colour) {
        return colour & 0xFF00FF00 | (colour & 255) << 16 | colour >> 16 & 255;
    }

    @Override
    public void listResources(PackType type, String namespace, String folder, ResourceOutput output) {
        for (String name : NAMES) {
            ResourceLocation place = new ResourceLocation(FOLDER + name + SUFFIX);
            if (namespace.equals(place.getNamespace()) && place.getPath().startsWith(folder + "/")) {
                IoSupplier<InputStream> image = getResource(type, place);
                if (image != null) {
                    output.accept(place, image);
                }
            }
        }
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return type == PackType.CLIENT_RESOURCES ? Set.of(ResourceLocation.DEFAULT_NAMESPACE) : Set.of();
    }

    @Override
    public IoSupplier<InputStream> getRootResource(String... path) {
        return null;
    }

    @Override
    public <T> T getMetadataSection(MetadataSectionSerializer<T> section) {
        return null;
    }

    @Override
    public String packId() {
        return ID;
    }

    @Override
    public boolean isBuiltin() {
        return true;
    }

    @Override
    public void close() {}
}
