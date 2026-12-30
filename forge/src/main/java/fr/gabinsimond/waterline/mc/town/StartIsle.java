package fr.gabinsimond.waterline.mc.town;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.core.world.StartSite;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.isle.IsleJournal;
import fr.gabinsimond.waterline.mc.mooring.Ferryman;
import fr.gabinsimond.waterline.mc.mooring.Roads;
import fr.gabinsimond.waterline.mc.port.PortLedger;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.port.Ports.Outcome;
import fr.gabinsimond.waterline.mc.world.ArchipelWorld;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.Tags;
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

    /** Ce qu'écrit l'outil d'import. {@code low} est la hauteur de la première couche, la mer étant à la nôtre. */
    private record Plan(int width, int depth, int low, int high, int tile, List<int[]> tiles, JsonObject root) {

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
            settle(level, plan.root, new BlockPos(box.minX(), 0, box.minZ()), ledger);
            return 0;
        });
        ledger.built(box, site);
        Roads.survey(level, box);
        world.settle(site);
        Waterline.LOGGER.info("départ : île bâtie en {} ms", System.currentTimeMillis() - started);
        return Ports.yes("L'île de départ est bâtie en " + site.x() + ", " + site.z() + ".");
    }

    /** Ce qui n'est pas des blocs : le tableau, les gens, les passeurs, et l'endroit où l'on naît. L'index peut n'en dire rien. */
    private static void settle(ServerLevel level, JsonObject root, BlockPos corner, Ledger ledger) {
        if (root.has("tableau")) {
            JsonArray board = root.getAsJsonArray("tableau");
            Direction facing = Direction.byName(board.get(3).getAsString());
            Ports.relay(level, spot(corner, board), facing == null ? Direction.SOUTH : facing);
        }
        for (JsonElement one : GsonHelper.getAsJsonArray(root, "gens", new JsonArray())) {
            JsonObject who = one.getAsJsonObject();
            Islanders.settle(level, spot(corner, who.getAsJsonArray("ou")), who);
        }
        for (JsonElement one : GsonHelper.getAsJsonArray(root, "pontons", new JsonArray())) {
            JsonArray pier = one.getAsJsonArray();
            BlockPos at = spot(corner, pier);
            Direction seaward = Direction.byName(pier.get(3).getAsString());
            // L'index donne la planche ; le passeur se tient dessus.
            Ferryman.settle(level.getServer(), level.getBlockState(at).blocksMotion() ? at.above() : at,
                seaward == null ? 0 : seaward.toYRot());
        }
        if (root.has("naissance")) {
            JsonArray birth = root.getAsJsonArray("naissance");
            ledger.birth = spot(corner, birth);
            ledger.gaze = birth.get(3).getAsFloat();
            level.setDefaultSpawnPos(ledger.birth, ledger.gaze);
            level.getGameRules().getRule(GameRules.RULE_SPAWN_RADIUS).set(1, level.getServer());
        }
    }

    private static BlockPos spot(BlockPos corner, JsonArray at) {
        return corner.offset(at.get(0).getAsInt(), at.get(1).getAsInt(), at.get(2).getAsInt());
    }

    /** Vrai si l'on naît sur l'île de départ. */
    static boolean receives(MinecraftServer server) {
        return Ledger.of(server).birth != null;
    }

    /** @return faux si l'île n'accueille personne dans ce monde */
    static boolean welcome(ServerPlayer player) {
        Ledger ledger = Ledger.of(player.server);
        if (ledger.birth == null) {
            return false;
        }
        player.teleportTo(player.server.overworld(), ledger.birth.getX() + 0.5, ledger.birth.getY(),
            ledger.birth.getZ() + 0.5, ledger.gaze, 0);
        return true;
    }

    /** Le coin d'où l'index compte, si l'île est bâtie. */
    public static Optional<BlockPos> corner(MinecraftServer server) {
        BoundingBox box = Ledger.of(server).box;
        return box == null ? Optional.empty() : Optional.of(new BlockPos(box.minX(), 0, box.minZ()));
    }

    /** Son milieu, si elle est bâtie. */
    public static Optional<BlockPos> middle(MinecraftServer server) {
        StartSite site = Ledger.of(server).site;
        return site == null ? Optional.empty() : Optional.of(new BlockPos(site.x(), 0, site.z()));
    }

    /** Où se tient chacun de ses habitants, par son nom. Deux homonymes : le premier. */
    public static Map<String, BlockPos> folk(MinecraftServer server) {
        Map<String, BlockPos> all = new HashMap<>();
        BlockPos corner = corner(server).orElse(BlockPos.ZERO);
        plan(server).ifPresent(plan -> GsonHelper.getAsJsonArray(plan.root, "gens", new JsonArray()).forEach(one ->
            all.putIfAbsent(GsonHelper.getAsString(one.getAsJsonObject(), "nom"),
                spot(corner, one.getAsJsonObject().getAsJsonArray("ou")))));
        return all;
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

    /** Le coffre d'une épave ou le gravier d'une ruine, que personne n'a encore ouvert : Minecraft l'a semé là. */
    private static boolean unopened(BlockEntity block) {
        return block != null && block.saveWithoutMetadata().contains("LootTable");
    }

    /** Ce qui empêche de bâtir là, ou {@code null}. */
    private static String taken(ServerLevel level, BoundingBox box) {
        PortLedger ledger = PortLedger.of(level.getServer());
        List<BoundingBox> works = Stream.of(Harbour.values()).flatMap(harbour -> ledger.works(harbour).stream())
            .filter(box::intersects).toList();
        for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(),
                box.maxX(), box.maxY(), box.maxZ())) {
            BlockState state = level.getBlockState(pos);
            // Nos propres ports débordent sur la place : le phare de Port-Braise se dresse dans un coin, fondations comprises.
            if (!state.isAir() && works.stream().anyMatch(work -> pos.getY() <= work.maxY()
                    && work.intersects(pos.getX(), pos.getZ(), pos.getX(), pos.getZ()))) {
                continue;
            }
            // Les coins de la place peuvent mordre sur le rivage d'une île voisine.
            if (!Town.natural(state) && pos.getY() > level.getSeaLevel() - SHALLOW
                    && !state.is(Tags.Blocks.ORES) && !ArchipelWorld.bedded(level, pos, state)) {
                return state.getBlock().getName().getString() + " en " + pos.toShortString();
            }
            if (state.hasBlockEntity() && !unopened(level.getBlockEntity(pos))) {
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
                return Optional.of(new Plan(GsonHelper.getAsInt(root, "largeur"),
                    GsonHelper.getAsInt(root, "profondeur"), GsonHelper.getAsInt(root, "bas"),
                    GsonHelper.getAsInt(root, "haut"), GsonHelper.getAsInt(root, "carreau"), tiles, root));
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
        /** Où l'on naît, et vers où l'on regarde ; {@code null} si l'île n'accueille personne. */
        private BlockPos birth;
        private float gaze;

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
            if (tag.contains("birth")) {
                ledger.birth = BlockPos.of(tag.getLong("birth"));
                ledger.gaze = tag.getFloat("gaze");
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
            if (birth != null) {
                tag.putLong("birth", birth.asLong());
                tag.putFloat("gaze", gaze);
            }
            return tag;
        }
    }
}
