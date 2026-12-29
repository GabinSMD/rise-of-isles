package fr.gabinsimond.waterline.mc.town;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.core.world.StartSite;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.isle.IsleJournal;
import fr.gabinsimond.waterline.mc.mooring.Ferryman;
import fr.gabinsimond.waterline.mc.mooring.Roads;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.port.Ports.Outcome;
import fr.gabinsimond.waterline.mc.world.ArchipelWorld;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * L'île de départ : une construction reprise d'un vieux monde par {@code scripts/importer_ile.py}, posée en pleine mer
 * entre les deux premiers ports. Elle n'est jamais dans le jar : c'est un paquet de données, posé dans le dossier du
 * monde. Sans lui, rien ne se passe.
 *
 * <p>Elle n'est à personne : on n'y casse rien, et elle ne se prend pas.
 */
public final class StartIsle {

    private static final int CLIENTS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** Plus bas, ce sont des ruines et des récifs du générateur ; seuls leurs coffres comptent. */
    private static final int SHALLOW = 8;

    /** Les fichiers de l'île, à côté de leur index. */
    private static final String FOLDER = "depart/ile";

    private StartIsle() {}

    /** Où se tient un passeur, depuis le coin nord-ouest de l'île, et le large qu'il regarde. */
    private record Pontoon(int x, int y, int z, Direction seaward) {}

    /** Ce qu'écrit l'outil d'import. {@code low} est la hauteur de la première couche, la mer étant à la nôtre. */
    private record Plan(int width, int depth, int low, int high, int tile, List<int[]> tiles,
                        List<Pontoon> pontoons) {

        int radius() {
            return (Math.max(width, depth) + 1) / 2;
        }

        BoundingBox around(StartSite site) {
            int x = site.x() - width / 2;
            int z = site.z() - depth / 2;
            return new BoundingBox(x, low, z, x + width - 1, high, z + depth - 1);
        }
    }

    // ------------------------------------------------------------------ bâtir

    /** Vrai si le paquet de l'île est posé dans ce monde. */
    public static boolean known(MinecraftServer server) {
        return index(server).isPresent();
    }

    /** @param virgin le monde vient de naître : personne n'a rien pu bâtir là */
    public static Outcome build(MinecraftServer server, boolean virgin) {
        Archipelago world = ArchipelWorld.of(server).orElse(null);
        if (world == null) {
            return Ports.no("L'île de départ ne se bâtit que dans un monde Rise of Isles.");
        }
        Plan plan = plan(server).orElse(null);
        if (plan == null) {
            return Ports.no("Ce monde ne contient pas d'île de départ : son paquet de données manque.");
        }
        Ledger ledger = Ledger.of(server);
        if (ledger.box != null) {
            return Ports.no("L'île de départ est déjà bâtie.");
        }
        StartSite site = StartSite.of(world, plan.radius()).orElse(null);
        if (site == null) {
            return Ports.no("Aucune place pour l'île de départ entre les deux ports : elle est trop grande.");
        }
        List<ResourceLocation> pieces = plan.tiles.stream().map(tile ->
            new ResourceLocation(Waterline.MOD_ID, FOLDER + "_" + tile[0] + "_" + tile[1])).toList();
        for (ResourceLocation piece : pieces) {
            if (server.getResourceManager().getResource(piece.withPath("structures/" + piece.getPath() + ".nbt")).isEmpty()) {
                return Ports.no("Il manque un morceau de l'île de départ : rien n'est bâti.");
            }
        }
        ServerLevel level = server.overworld();
        BoundingBox box = plan.around(site);
        String taken = virgin ? null : taken(level, box);
        if (taken != null) {
            return Ports.no("La place de l'île de départ est prise : " + taken + ". Rien n'est bâti.");
        }
        long started = System.currentTimeMillis();
        IsleJournal.unrecorded(() -> {
            StructureTemplateManager manager = server.getStructureManager();
            for (int i = 0; i < pieces.size(); i++) {
                int[] tile = plan.tiles.get(i);
                raise(level, manager.getOrCreate(pieces.get(i)), new BlockPos(
                    box.minX() + tile[0] * plan.tile, box.minY(), box.minZ() + tile[1] * plan.tile));
                // Une grande île pèse lourd, et elle ne se bâtit qu'une fois : rien n'en reste en mémoire.
                manager.remove(pieces.get(i));
            }
            return 0;
        });
        ledger.built(box, site);
        Roads.survey(level, box);
        for (Pontoon one : plan.pontoons) {
            BlockPos at = new BlockPos(box.minX() + one.x, one.y, box.minZ() + one.z);
            // L'index peut donner la planche ou ce qui est dessus.
            Ferryman.settle(server, level.getBlockState(at).blocksMotion() ? at.above() : at, one.seaward.toYRot());
        }
        world.settle(site);
        Waterline.LOGGER.info("départ : île bâtie en {} ms", System.currentTimeMillis() - started);
        return Ports.yes("L'île de départ est bâtie en " + site.x() + ", " + site.z() + ".");
    }

    /** À l'ouverture d'un monde où elle est déjà bâtie : les pilotes doivent la connaître. */
    public static void recall(MinecraftServer server) {
        Ledger ledger = Ledger.of(server);
        if (ledger.site != null) {
            ArchipelWorld.of(server).ifPresent(world -> world.settle(ledger.site));
        }
    }

    private static void raise(ServerLevel level, StructureTemplate template, BlockPos origin) {
        // Sinon l'eau entrerait dans les dalles et les clôtures qu'on pose à sa place.
        StructurePlaceSettings settings = new StructurePlaceSettings().setKeepLiquids(false).setKnownShape(true);
        template.placeInWorld(level, origin, origin, settings, level.getRandom(), CLIENTS);
        // Le vieux monde n'avait pas nos fonds : l'outil marque le pied de chaque colonne, le socle descend de là.
        BlockPos.MutableBlockPos under = new BlockPos.MutableBlockPos();
        for (StructureTemplate.StructureBlockInfo foot : template.filterBlocks(origin, settings, Blocks.STRUCTURE_VOID)) {
            under.set(foot.pos());
            do {
                level.setBlock(under, Blocks.STONE.defaultBlockState(), CLIENTS);
                under.move(0, -1, 0);
            } while (under.getY() > level.getMinBuildHeight() && level.getBlockState(under).canBeReplaced());
        }
    }

    /** Ce qui empêche de bâtir là, ou {@code null}. */
    private static String taken(ServerLevel level, BoundingBox box) {
        for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(),
                box.maxX(), box.maxY(), box.maxZ())) {
            BlockState state = level.getBlockState(pos);
            if (!Town.natural(state) && pos.getY() > level.getSeaLevel() - SHALLOW) {
                return state.getBlock().getName().getString() + " en " + pos.toShortString();
            }
            if (state.hasBlockEntity()) {
                return "un coffre ou une machine en " + pos.toShortString();
            }
        }
        AABB room = new AABB(box.minX(), box.minY(), box.minZ(), box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1);
        if (VSGameUtilsKt.getShipsIntersecting(level, room).iterator().hasNext()) {
            return "un navire y flotte";
        }
        return level.players().stream().anyMatch(player -> room.intersects(player.getBoundingBox()))
            ? "quelqu'un s'y trouve" : null;
    }

    // ------------------------------------------------------------------ garder

    /** Vrai sur l'île de départ, du fond de la mer au ciel. */
    public static boolean holds(ServerLevel level, BlockPos pos) {
        if (level.dimension() != Level.OVERWORLD) {
            return false;
        }
        BoundingBox box = Ledger.of(level.getServer()).box;
        return box != null && pos.getX() >= box.minX() && pos.getX() <= box.maxX()
            && pos.getZ() >= box.minZ() && pos.getZ() <= box.maxZ();
    }

    // ------------------------------------------------------------------ lire

    private static Optional<Resource> index(MinecraftServer server) {
        return server.getResourceManager().getResource(
            new ResourceLocation(Waterline.MOD_ID, "structures/" + FOLDER + ".json"));
    }

    private static Optional<Plan> plan(MinecraftServer server) {
        return index(server).flatMap(resource -> {
            try (Reader reader = resource.openAsReader()) {
                JsonObject root = GsonHelper.parse(reader);
                List<int[]> tiles = new ArrayList<>();
                for (JsonElement one : GsonHelper.getAsJsonArray(root, "carreaux")) {
                    JsonArray place = one.getAsJsonArray();
                    tiles.add(new int[] {place.get(0).getAsInt(), place.get(1).getAsInt()});
                }
                List<Pontoon> pontoons = new ArrayList<>();
                for (JsonElement one : GsonHelper.getAsJsonArray(root, "pontons", new JsonArray())) {
                    JsonArray place = one.getAsJsonArray();
                    pontoons.add(new Pontoon(place.get(0).getAsInt(), place.get(1).getAsInt(), place.get(2).getAsInt(),
                        Objects.requireNonNullElse(Direction.byName(place.get(3).getAsString()), Direction.NORTH)));
                }
                return Optional.of(new Plan(GsonHelper.getAsInt(root, "largeur"),
                    GsonHelper.getAsInt(root, "profondeur"), GsonHelper.getAsInt(root, "bas"),
                    GsonHelper.getAsInt(root, "haut"), GsonHelper.getAsInt(root, "carreau"), tiles, pontoons));
            } catch (IOException | JsonParseException | IllegalStateException e) {
                Waterline.LOGGER.warn("départ : index de l'île illisible", e);
                return Optional.empty();
            }
        });
    }

    /** Où l'île est bâtie, gardé avec la sauvegarde. */
    private static final class Ledger extends SavedData {

        private static final String FILE = "waterline_depart";

        private BoundingBox box;
        private StartSite site;

        static Ledger of(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(Ledger::load, Ledger::new, FILE);
        }

        void built(BoundingBox where, StartSite place) {
            box = where;
            site = place;
            setDirty();
        }

        static Ledger load(CompoundTag tag) {
            Ledger ledger = new Ledger();
            int[] b = tag.getIntArray("box");
            int[] s = tag.getIntArray("site");
            if (b.length == 6 && s.length == 3) {
                ledger.box = new BoundingBox(b[0], b[1], b[2], b[3], b[4], b[5]);
                ledger.site = new StartSite(s[0], s[1], s[2]);
            }
            return ledger;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            if (box != null) {
                tag.putIntArray("box", new int[] {box.minX(), box.minY(), box.minZ(),
                    box.maxX(), box.maxY(), box.maxZ()});
                tag.putIntArray("site", new int[] {site.x(), site.z(), site.radius()});
            }
            return tag;
        }
    }
}
