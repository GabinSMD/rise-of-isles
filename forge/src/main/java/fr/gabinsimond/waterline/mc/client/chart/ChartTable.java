package fr.gabinsimond.waterline.mc.client.chart;

import com.mojang.blaze3d.platform.NativeImage;
import fr.gabinsimond.waterline.core.world.ChartTile;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.net.ChartSheet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Les carreaux reçus du serveur, gardés d'une ouverture de la carte à l'autre. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT)
public final class ChartTable {

    /** Soixante-quatre kilo-octets d'image chacun. */
    static final int KEPT = 384;

    /** Sans réponse au bout de ce temps, on redemande. */
    private static final long PATIENCE = 8000;
    /** Un lieu hors des cartes peut y entrer quand le joueur avance. */
    private static final long BLANK_LIFE = 20_000;

    private static final class Leaf {
        private DynamicTexture image;
        private ResourceLocation id;
        private List<ChartSheet.Stranger> strangers = List.of();
        private boolean answered;
        private boolean stale;
        private long asked;

        /** Faut-il le demander au serveur, encore ou pour la première fois ? */
        boolean wanting(long now) {
            if (answered && image != null && !stale) {
                return false;
            }
            return now - asked > (answered && !stale ? BLANK_LIFE : PATIENCE);
        }
    }

    private static final Map<Long, Leaf> LEAVES = new LinkedHashMap<>(64, 0.75f, true);
    private static int serial;

    private ChartTable() {}

    public static void receive(ChartSheet sheet) {
        int[] pixels = null;
        if (sheet.pixels().length > 0) {
            try {
                pixels = ChartTile.open(sheet.pixels());
            } catch (IllegalArgumentException e) {
                Waterline.LOGGER.warn("carte : carreau {}, {} refusé", sheet.column(), sheet.row(), e);
                return;
            }
        }
        Leaf leaf = LEAVES.computeIfAbsent(ChunkPos.asLong(sheet.column(), sheet.row()), key -> new Leaf());
        leaf.answered = true;
        leaf.stale = false;
        leaf.strangers = sheet.strangers();
        // Le carreau reçu vient d'être touché : ce n'est jamais lui le plus ancien.
        for (var eldest = LEAVES.values().iterator(); LEAVES.size() > KEPT; ) {
            release(eldest.next());
            eldest.remove();
        }
        if (pixels == null) {
            return;
        }
        if (leaf.image == null) {
            leaf.image = new DynamicTexture(ChartTile.PIXELS, ChartTile.PIXELS, false);
            leaf.id = new ResourceLocation(Waterline.MOD_ID, "carte/" + serial++);
            Minecraft.getInstance().getTextureManager().register(leaf.id, leaf.image);
        }
        NativeImage canvas = leaf.image.getPixels();
        for (int i = 0; i < pixels.length; i++) {
            int rgb = pixels[i]; // l'image se lit à l'envers : bleu, vert, rouge
            canvas.setPixelRGBA(i % ChartTile.PIXELS, i / ChartTile.PIXELS,
                0xFF000000 | (rgb & 255) << 16 | rgb & 0xFF00 | rgb >> 16);
        }
        leaf.image.upload();
    }

    /**
     * Dessine un carreau.
     *
     * @return faux s'il n'est pas encore là
     */
    static boolean draw(GuiGraphics graphics, int column, int row, int left, int top, int right, int bottom) {
        Leaf leaf = LEAVES.get(ChunkPos.asLong(column, row));
        if (leaf == null || !leaf.answered) {
            return false;
        }
        if (leaf.image != null) {
            // Vue de loin, la côte serait hachée : on adoucit. De près, on garde de vrais pixels.
            leaf.image.setFilter(right - left < ChartTile.PIXELS, false);
            graphics.blit(leaf.id, left, top, right - left, bottom - top, 0, 0, ChartTile.PIXELS,
                ChartTile.PIXELS, ChartTile.PIXELS, ChartTile.PIXELS);
        }
        return true;
    }

    /** Ceux qu'il faut demander, parmi ces carreaux, dans leur ordre. Ils sont notés comme demandés. */
    static List<Long> want(List<Long> tiles, int most) {
        long now = Util.getMillis();
        List<Long> wanted = new ArrayList<>();
        for (long tile : tiles) {
            Leaf leaf = LEAVES.computeIfAbsent(tile, key -> {
                Leaf fresh = new Leaf();
                fresh.asked = Long.MIN_VALUE / 2;
                return fresh;
            });
            if (wanted.size() < most && leaf.wanting(now)) {
                leaf.asked = now;
                wanted.add(tile);
            }
        }
        return wanted;
    }

    /** Les terres sans nom des carreaux reçus, chacune une fois. */
    static Set<ChartSheet.Stranger> strangers() {
        Set<ChartSheet.Stranger> all = new HashSet<>();
        LEAVES.values().forEach(leaf -> all.addAll(leaf.strangers));
        return all;
    }

    /** Une île vient de prendre un nom : ses carreaux sont à redessiner, les anciens restent d'ici là. */
    static void discovered(Set<ChunkPos> centres) {
        for (Leaf leaf : LEAVES.values()) {
            if (!leaf.stale && leaf.strangers.stream()
                    .anyMatch(isle -> centres.contains(new ChunkPos(isle.x(), isle.z())))) {
                leaf.stale = true;
                leaf.asked = Long.MIN_VALUE / 2;
            }
        }
    }

    private static void release(Leaf leaf) {
        if (leaf.id != null) {
            Minecraft.getInstance().getTextureManager().release(leaf.id);
        }
    }

    /** Un autre serveur, une autre mer. */
    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        LEAVES.values().forEach(ChartTable::release);
        LEAVES.clear();
        ChartScreen.forget();
    }
}
