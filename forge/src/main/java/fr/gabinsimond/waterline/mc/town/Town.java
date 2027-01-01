package fr.gabinsimond.waterline.mc.town;

import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.core.world.PortSite;
import fr.gabinsimond.waterline.core.world.TownPlan;
import fr.gabinsimond.waterline.core.world.TownPlan.Cell;
import fr.gabinsimond.waterline.core.world.TownPlan.Placed;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.isle.IsleJournal;
import fr.gabinsimond.waterline.mc.port.PortLedger;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.port.Ports.Outcome;
import fr.gabinsimond.waterline.mc.shipyard.Stalls;
import fr.gabinsimond.waterline.mc.world.ArchipelGenerator;
import fr.gabinsimond.waterline.mc.world.ArchipelWorld;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.HugeMushroomBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraftforge.common.Tags;

/**
 * Bâtit un port d'après son {@link TownPlan}, une fois pour toutes, et y installe ses habitants.
 *
 * <p>Dans un monde neuf, c'est fait à l'ouverture. Dans un monde déjà ouvert, seulement quand un
 * opérateur le demande : des joueurs ont pu bâtir là. Une pièce dont la place porte autre chose que la
 * nature n'est pas posée, et le compte rendu le dit.
 */
public final class Town {

    /** Sous une maison à flanc de colline, les fondations descendent au plus d'autant. */
    private static final int FOOTING = 9;

    /** Sous un ouvrage bâti sur la mer, elles descendent jusqu'au fond. */
    static final int SEA_FOOTING = 20;

    /** Au plus, pour un seul arbre. */
    private static final int TREE = 400;

    private static final int CLIENTS = Block.UPDATE_CLIENTS;

    private final ServerLevel level;
    private final Harbour harbour;
    private final TownPlan plan;
    private final Archipelago world;
    /** Un monde qui vient de naître : personne n'a rien pu y poser. */
    private final boolean virgin;
    private final List<BoundingBox> works = new ArrayList<>();

    private Town(ServerLevel level, Archipelago world, Harbour harbour, TownPlan plan, boolean virgin) {
        this.level = level;
        this.harbour = harbour;
        this.plan = plan;
        this.world = world;
        this.virgin = virgin;
    }

    /** @param virgin le monde vient de naître : tout ce qui s'y trouve est l'œuvre du générateur */
    public static Outcome build(MinecraftServer server, Harbour harbour, boolean virgin) {
        Archipelago world = ArchipelWorld.of(server).orElse(null);
        if (world == null) {
            return Ports.no("Les ports ne se bâtissent que dans un monde Rise of Isles.");
        }
        PortLedger ledger = PortLedger.of(server);
        PortSite site = world.isle(harbour).port();
        ServerLevel level = server.overworld();
        if (ledger.where(harbour).filter(GlobalPos.of(Level.OVERWORLD,
                new BlockPos(site.x(), PortSite.Y, site.z()))::equals).isEmpty()) {
            return Ports.no(harbour.title() + " n'est plus à sa place d'origine : rien n'est bâti.");
        }
        if (!ledger.works(harbour).isEmpty()) {
            return Ports.no(harbour.title() + " est déjà bâti.");
        }
        long started = System.currentTimeMillis();
        Town town = new Town(level, world, harbour, TownPlan.of(world, harbour), virgin);
        // Hors du journal des îles : remettre une île en état ne doit pas effacer son port.
        int skipped = IsleJournal.unrecorded(town::raise);
        ledger.built(harbour, town.works);
        if (harbour == Harbour.BRAISE) {
            welcome(level, site);
        }
        Waterline.LOGGER.info("port : {} bâti en {} ms", harbour.title(),
            System.currentTimeMillis() - started);
        return Ports.yes(harbour.title() + " est bâti : " + (town.plan.pieces().size() - skipped)
            + " ouvrages" + (skipped == 0 ? "." : ", " + skipped
                + " laissé(s) de côté car la place est déjà bâtie."));
    }

    /**
     * Démonte un port d'une version passée et le rebâtit à neuf. Seul ce que le port avait bâti est touché :
     * le terrain y redevient celui du générateur, sans ses arbres. Le tableau, le mât, les contrats, les
     * caisses et tout ce que les joueurs ont construit autour restent.
     */
    public static Outcome rebuild(MinecraftServer server, Harbour harbour) {
        PortLedger ledger = PortLedger.of(server);
        List<BoundingBox> old = ledger.works(harbour);
        if (old.isEmpty()) {
            return build(server, harbour, false);
        }
        ServerLevel level = server.overworld();
        if (!(level.getChunkSource().getGenerator() instanceof ArchipelGenerator sea)) {
            return Ports.no("Les ports ne se bâtissent que dans un monde Rise of Isles.");
        }
        BlockPos full = Demolition.somethingLeft(level, old);
        if (full != null) {
            return Ports.no(harbour.title() + " : il reste des objets dans le coffre ou le baril en "
                + full.toShortString() + ". Videz-le, puis relancez. Rien n'a été touché.");
        }
        Stalls.strike(level, harbour);
        IsleJournal.unrecorded(() -> {
            Demolition.raze(level, sea, old);
            return 0;
        });
        ledger.razed(harbour);
        return build(server, harbour, false);
    }

    /** On arrive désormais sur le ponton de Port-Braise, le port devant soi ; sauf si l'île de départ accueille. */
    public static void welcome(ServerLevel level, PortSite site) {
        if (StartIsle.receives(level.getServer())) {
            return;
        }
        Cell landing = TownPlan.landing(site);
        level.setDefaultSpawnPos(new BlockPos(landing.x(), PortSite.Y, landing.z()), inland(site));
        // Minecraft éparpille les arrivants sur dix blocs, et le ponton n'en fait que cinq de large.
        level.getGameRules().getRule(GameRules.RULE_SPAWN_RADIUS).set(1, level.getServer());
    }

    /** Le regard de qui débarque : vers les terres. */
    public static float inland(PortSite site) {
        return Direction.fromDelta(-site.seaX(), 0, -site.seaZ()).toYRot();
    }

    // ------------------------------------------------------------------ bâtir

    /** @return le nombre de pièces laissées de côté */
    private int raise() {
        int skipped = 0;
        deck();
        for (Placed placed : plan.pieces()) {
            if (!raise(placed)) {
                skipped++;
                Waterline.LOGGER.warn("port : {} de {} laissé de côté, la place est prise ou sa "
                    + "structure manque ({}, {})", placed.piece(), harbour.title(), placed.x(), placed.z());
            }
        }
        streets();
        guardStreets();
        return skipped;
    }

    private boolean raise(Placed placed) {
        Optional<StructureTemplate> found = level.getStructureManager().get(
            new ResourceLocation(Waterline.MOD_ID, placed.piece().file(harbour)));
        if (found.isEmpty()) {
            return false;
        }
        StructureTemplate template = found.get();
        BlockPos origin = new BlockPos(placed.x(), placed.y(), placed.z());
        StructurePlaceSettings settings = new StructurePlaceSettings()
            .setRotation(Rotation.values()[placed.quarter()])
            // Sinon les dalles d'une coque se rempliraient de l'eau qu'elles remplacent.
            .setKeepLiquids(false);
        BoundingBox box = template.getBoundingBox(settings, origin);
        boolean ashore = placed.piece().ashore();
        if (!wild(box, ashore)) {
            return false;
        }
        if (ashore) {
            clear(box);
        }
        template.placeInWorld(level, origin, origin, settings, level.getRandom(), CLIENTS);
        if (ashore) {
            footing(box, placed.piece().seaborne() ? SEA_FOOTING : FOOTING);
        }
        for (StructureTemplate.StructureBlockInfo mark :
                template.filterBlocks(origin, settings, Blocks.STRUCTURE_BLOCK)) {
            level.setBlock(mark.pos(), Blocks.AIR.defaultBlockState(), CLIENTS);
            if (mark.nbt() != null) {
                Townsfolk.settle(level, harbour, mark.nbt().getString("metadata"), mark.pos());
            }
        }
        works.add(box.inflatedBy(1));
        return true;
    }

    /** Vrai si personne n'a rien posé là. */
    private boolean wild(BoundingBox box, boolean ashore) {
        if (virgin) {
            return true;
        }
        for (BlockPos pos : BlockPos.betweenClosed(box.minX(), ashore ? box.minY() - 1 : box.minY(), box.minZ(),
                box.maxX(), box.maxY(), box.maxZ())) {
            BlockState state = level.getBlockState(pos);
            if (!natural(state) && !bedded(state, pos) && !relic(state, pos)
                    && !works.stream().anyMatch(work -> work.isInside(pos))
                    // Le plancher de notre quai. Plus haut, ces planches sont à quelqu'un.
                    && !(state.is(Blocks.SPRUCE_PLANKS) && pos.getY() <= TownPlan.DECK)) {
                Waterline.LOGGER.info("port : {} en {}, on n'y touche pas", state, pos.toShortString());
                return false;
            }
        }
        return true;
    }

    /** Le générateur sème aussi des minerais et de la pierre taillable : en terre, ils sont à lui. */
    private boolean bedded(BlockState state, BlockPos pos) {
        return (state.is(Tags.Blocks.ORES) || state.is(Blocks.COBBLESTONE) || state.is(Blocks.MOSSY_COBBLESTONE)
                || state.is(Blocks.BLACKSTONE) || state.is(Blocks.SMOOTH_BASALT))
            && pos.getY() <= world.at(pos.getX(), pos.getZ()).height();
    }

    /** Une ruine ou une épave de Minecraft, échouée là : personne ne l'a bâtie. Ses coffres restent respectés. */
    private boolean relic(BlockState state, BlockPos pos) {
        return !state.hasBlockEntity() && level.structureManager().getAllStructuresAt(pos).keySet().stream()
            .anyMatch(structure -> level.structureManager().getStructureWithPieceAt(pos, structure).isValid());
    }

    /** Vrai pour ce que le monde a fait seul. */
    public static boolean natural(BlockState state) {
        return state.isAir() || state.canBeReplaced() || plant(state)
            || state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.TERRACOTTA)
            || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.SNOW) || state.is(BlockTags.ICE)
            || state.is(BlockTags.OVERWORLD_CARVER_REPLACEABLES);
    }

    public static boolean plant(BlockState state) {
        Block block = state.getBlock();
        return block instanceof BushBlock || block instanceof HugeMushroomBlock
            || state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES) || state.is(BlockTags.FLOWERS)
            || state.is(BlockTags.CORAL_BLOCKS) || state.is(BlockTags.CORALS) || state.is(BlockTags.WALL_CORALS)
            || state.is(Blocks.BAMBOO) || state.is(Blocks.CACTUS) || state.is(Blocks.SUGAR_CANE)
            || state.is(Blocks.PUMPKIN) || state.is(Blocks.MELON) || state.is(Blocks.BEE_NEST)
            || state.is(Blocks.COCOA) || state.is(Blocks.MOSS_CARPET) || state.is(Blocks.KELP_PLANT)
            || state.is(Blocks.KELP);
    }

    /**
     * Abat en entier les arbres qui touchent la place, et dégage ce qui y dépasse du sol. Le terrain, lui, reste :
     * la structure porte son propre vide et n'entaille la pente qu'autour de ses murs.
     */
    private void clear(BoundingBox box) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = box.minX() - 1; x <= box.maxX() + 1; x++) {
            for (int z = box.minZ() - 1; z <= box.maxZ() + 1; z++) {
                boolean inside = x >= box.minX() && x <= box.maxX() && z >= box.minZ() && z <= box.maxZ();
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                for (int y = top; y > box.minY(); y--) {
                    cursor.set(x, y, z);
                    BlockState state = level.getBlockState(cursor);
                    if (state.is(BlockTags.LOGS)) {
                        fell(level, cursor.immutable(), at -> works.stream().anyMatch(work -> work.isInside(at)));
                    } else if (!state.isAir() && (plant(state)
                            || inside && y > world.at(x, z).height() && mine(state, cursor))) {
                        level.setBlock(cursor, Blocks.AIR.defaultBlockState(), CLIENTS);
                    }
                }
            }
        }
    }

    /** Ce qu'on peut enlever pour bâtir. */
    private boolean mine(BlockState state, BlockPos pos) {
        return natural(state) || bedded(state, pos)
            || virgin && works.stream().noneMatch(work -> work.isInside(pos));
    }

    /** Un tronc coupé à moitié flotterait : tout l'arbre part, avec son feuillage, sauf ce qui est à garder. */
    public static void fell(ServerLevel level, BlockPos trunk, Predicate<BlockPos> kept) {
        Deque<BlockPos> queue = new ArrayDeque<>(List.of(trunk));
        List<BlockPos> logs = new ArrayList<>();
        while (!queue.isEmpty() && logs.size() < TREE) {
            BlockPos at = queue.poll();
            if (!level.getBlockState(at).is(BlockTags.LOGS)
                    || kept.test(at)) {
                continue;
            }
            level.setBlock(at, Blocks.AIR.defaultBlockState(), CLIENTS);
            logs.add(at);
            for (BlockPos next : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
                if (level.getBlockState(next).is(BlockTags.LOGS)) {
                    queue.add(next.immutable());
                }
            }
        }
        for (BlockPos log : logs) {
            for (BlockPos leaf : BlockPos.betweenClosed(log.offset(-3, -1, -3), log.offset(3, 3, 3))) {
                if (level.getBlockState(leaf).is(BlockTags.LEAVES)
                        && !kept.test(leaf)) {
                    level.setBlock(leaf, Blocks.AIR.defaultBlockState(), CLIENTS);
                }
            }
        }
    }

    /** Pas de maison en l'air : de la pierre jusqu'au sol, et de l'herbe là où l'on a entaillé la pente. */
    private void footing(BoundingBox box, int deepest) {
        BlockState plain = (harbour == Harbour.BRAISE ? Blocks.COBBLESTONE : Blocks.SANDSTONE).defaultBlockState();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                BlockPos base = new BlockPos(x, box.minY(), z);
                BlockState floor = level.getBlockState(base);
                if (floor.is(Blocks.DIRT) && level.getBlockState(base.above()).isAir()) {
                    level.setBlock(base, Blocks.GRASS_BLOCK.defaultBlockState(), CLIENTS);
                }
                if (floor.isAir() || floor.canBeReplaced()) {
                    continue;
                }
                // Un mur descend dans sa propre pierre : la muraille plonge dans la mer sans couture.
                BlockState stone = masonry(floor) ? floor : plain;
                for (int down = 1; down <= deepest; down++) {
                    BlockPos under = base.below(down);
                    if (!level.getBlockState(under).canBeReplaced() && !plant(level.getBlockState(under))) {
                        break;
                    }
                    level.setBlock(under, stone, CLIENTS);
                }
            }
        }
    }

    static boolean masonry(BlockState state) {
        return state.is(Blocks.SANDSTONE) || state.is(Blocks.CUT_SANDSTONE) || state.is(Blocks.SMOOTH_SANDSTONE)
            || state.is(Blocks.MUD_BRICKS) || state.is(Blocks.PACKED_MUD) || state.is(Blocks.MOSSY_COBBLESTONE)
            || state.is(Blocks.STONE) || state.is(Blocks.ANDESITE) || state.is(Blocks.TUFF);
    }

    // ------------------------------------------------------------------ le ponton et les rues

    private void deck() {
        BlockState plank = Blocks.SPRUCE_PLANKS.defaultBlockState();
        int minX = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (Cell cell : plan.deck()) {
            BlockPos pos = new BlockPos(cell.x(), TownPlan.DECK, cell.z());
            // Un plancher ne remplace que l'air, l'eau et l'herbe : jamais ce qu'on a bâti.
            if (level.getBlockState(pos).canBeReplaced()) {
                level.setBlock(pos, plank, CLIENTS);
            }
            minX = Math.min(minX, cell.x());
            maxX = Math.max(maxX, cell.x());
            minZ = Math.min(minZ, cell.z());
            maxZ = Math.max(maxZ, cell.z());
        }
        for (Cell cell : plan.piles()) {
            BlockPos pos = new BlockPos(cell.x(), TownPlan.DECK - 1, cell.z());
            while (pos.getY() > level.getMinBuildHeight() && level.getBlockState(pos).canBeReplaced()) {
                level.setBlock(pos, Blocks.SPRUCE_LOG.defaultBlockState(), CLIENTS);
                pos = pos.below();
            }
        }
        for (Cell cell : plan.deckLamps()) {
            lamp(new BlockPos(cell.x(), TownPlan.DECK + 1, cell.z()));
        }
        works.add(new BoundingBox(minX, TownPlan.DECK - 14, minZ, maxX, TownPlan.DECK + 5, maxZ));
    }

    private void streets() {
        for (Cell cell : plan.street()) {
            open(cell);
        }
        for (Cell cell : plan.street()) {
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cell.x(), cell.z()) - 1;
            BlockPos pos = new BlockPos(cell.x(), y, cell.z());
            BlockState state = level.getBlockState(pos);
            if (state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL)
                    || state.is(BlockTags.BASE_STONE_OVERWORLD) || bedded(state, pos)
                        && works.stream().noneMatch(work -> work.isInside(pos))) {
                if (!level.getBlockState(pos.above()).isAir()) {
                    level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), CLIENTS);
                }
                level.setBlock(pos, paving(cell), CLIENTS);
            }
        }
        for (Cell cell : plan.streetLamps()) {
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cell.x(), cell.z());
            lamp(new BlockPos(cell.x(), y, cell.z()));
        }
    }

    /**
     * Les rues sont au port, comme ses maisons : qui prend l'île ne les barre pas. Une bande par rang de
     * cases, sinon il y en aurait des centaines à relire à chaque bloc cassé.
     */
    private void guardStreets() {
        Map<Integer, TreeSet<Integer>> ranks = new TreeMap<>();
        for (Cell cell : plan.street()) {
            ranks.computeIfAbsent(cell.x(), x -> new TreeSet<>()).add(cell.z());
        }
        ranks.forEach((x, rank) -> {
            while (!rank.isEmpty()) {
                int from = rank.pollFirst();
                int to = from;
                while (rank.remove(to + 1)) {
                    to++;
                }
                works.add(new BoundingBox(x, PortSite.Y - 3, from, x, PortSite.Y + 20, to));
            }
        });
    }

    /** Pas d'arbre ni de champignon géant au milieu de la rue. */
    private void open(Cell cell) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, cell.x(), cell.z());
        for (int y = top; y > PortSite.Y - 1; y--) {
            cursor.set(cell.x(), y, cell.z());
            BlockState state = level.getBlockState(cursor);
            if (works.stream().anyMatch(work -> work.isInside(cursor))) {
                continue;
            }
            if (state.is(BlockTags.LOGS)) {
                fell(level, cursor.immutable(), at -> works.stream().anyMatch(work -> work.isInside(at)));
            } else if (state.getBlock() instanceof HugeMushroomBlock) {
                level.setBlock(cursor, Blocks.AIR.defaultBlockState(), CLIENTS);
            }
        }
    }

    private BlockState paving(Cell cell) {
        int grain = Math.floorMod(cell.x() * 7 + cell.z() * 13 + cell.x() * cell.z(), 10);
        Block block = harbour == Harbour.BRAISE
            ? grain < 6 ? Blocks.DIRT_PATH : grain < 8 ? Blocks.GRAVEL : Blocks.COARSE_DIRT
            : grain < 4 ? Blocks.COBBLESTONE : grain < 7 ? Blocks.ANDESITE : Blocks.GRAVEL;
        return block.defaultBlockState();
    }

    private void lamp(BlockPos foot) {
        for (int up = 0; up < 3; up++) {
            if (!level.getBlockState(foot.above(up)).canBeReplaced()) {
                return;
            }
        }
        level.setBlock(foot, Blocks.SPRUCE_FENCE.defaultBlockState(), CLIENTS);
        level.setBlock(foot.above(), Blocks.SPRUCE_FENCE.defaultBlockState(), CLIENTS);
        level.setBlock(foot.above(2), Blocks.LANTERN.defaultBlockState(), CLIENTS);
    }
}
