package fr.gabinsimond.waterline.mc.market;

import fr.gabinsimond.waterline.core.conquest.Isle;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.isle.IsleJournal;
import fr.gabinsimond.waterline.mc.isle.IsleLedger;
import fr.gabinsimond.waterline.mc.isle.Isles;
import fr.gabinsimond.waterline.mc.port.HavenGuard;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Les marchés bâtis, un par île au plus. Ils restent debout quand l'île change de main : la toile prend les couleurs du
 * nouvel équipage, et le marchand continue. Sur une île libre ou en pleine bataille, il ferme.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class MarketStands extends SavedData {

    /**
     * @param keeper où se tient le marchand
     * @param front  le côté des clients
     * @param box    tout ce qu'il occupe, pieds compris
     * @param blocks ce qu'on a posé
     * @param cloth  parmi eux, la toile aux couleurs de l'équipage
     */
    public record Stand(ResourceKey<Level> dimension, BlockPos keeper, Direction front, BoundingBox box, long[] blocks,
                        long[] cloth, String colour) {

        boolean covers(Level level, BlockPos pos) {
            return level.dimension() == dimension && box.isInside(pos);
        }
    }

    private static final String FILE = "waterline_marches_batis";
    private static final ResourceLocation TEMPLATE = new ResourceLocation(Waterline.MOD_ID, "ile/marche");
    private static final int WATCH = 100;
    private static final int CLIENTS = Block.UPDATE_CLIENTS;

    /** Le sol peut descendre d'autant sous le marché : des pieds le rattrapent. */
    private static final int UNEVEN = 3;

    /** Du milieu du marché à la première case des clients. */
    private static final int FRONT = 2;

    /** Du mât au marché, au moins : on se bat au pied du mât. */
    private static final double FROM_MAST = 9;

    private final Map<String, Stand> stands = new HashMap<>();

    public static MarketStands of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(MarketStands::load, MarketStands::new, FILE);
    }

    public Optional<Stand> stand(String isle) {
        return Optional.ofNullable(stands.get(isle));
    }

    /** Vrai pour un bloc d'un marché : personne ne le casse. */
    public static boolean holds(ServerLevel level, BlockPos pos) {
        return of(level.getServer()).stands.values().stream().anyMatch(stand -> stand.covers(level, pos));
    }

    /** Vrai si l'on y commerce : le marché est bâti, l'île est tenue, et l'on ne s'y bat pas. */
    public static boolean open(MinecraftServer server, String isle) {
        return of(server).stands.containsKey(isle) && Isles.holder(server, isle) != 0
            && !IsleLedger.of(server).conquest().embattled(isle);
    }

    /** Les marchés où l'on commerce en ce moment. */
    public static Map<Isle, Stand> open(MinecraftServer server) {
        Map<Isle, Stand> all = new HashMap<>();
        of(server).stands.forEach((id, stand) -> {
            if (open(server, id)) {
                IsleLedger.of(server).conquest().isle(id).ifPresent(isle -> all.put(isle, stand));
            }
        });
        return all;
    }

    /** L'île dont le marché est à portée de ce point. */
    static Optional<String> around(ServerLevel level, BlockPos pos, int reach) {
        return of(level.getServer()).stands.entrySet().stream()
            .filter(one -> one.getValue().dimension == level.dimension()
                && one.getValue().box.inflatedBy(reach).isInside(pos))
            .map(Map.Entry::getKey).findFirst();
    }

    // ------------------------------------------------------------------ monter

    /**
     * @param at   le premier bloc libre au-dessus du sol, au milieu de la façade
     * @param gaze vers où regarde celui qui le pose : le comptoir lui fera face
     * @return ce qui empêche de bâtir là, ou vide si c'est fait
     */
    Optional<String> raise(ServerLevel level, Isle isle, BlockPos at, Direction gaze, int crew) {
        StructureTemplate template = level.getStructureManager().get(TEMPLATE).orElse(null);
        if (template == null) {
            Waterline.LOGGER.error("marché : structure {} absente", TEMPLATE);
            return Optional.of("Le marché n'a pas pu être monté.");
        }
        Rotation turn = Rotation.NONE;
        for (Rotation one : Rotation.values()) {
            turn = one.rotate(Direction.EAST) == gaze.getOpposite() ? one : turn; // la façade, sur le plan
        }
        Vec3i size = template.getSize(turn);
        int deep = gaze.getAxis() == Direction.Axis.X ? size.getX() : size.getZ();
        BlockPos corner = at.relative(gaze, deep / 2).offset(-(size.getX() / 2), 0, -(size.getZ() / 2));
        Integer floor = floor(level, corner, size);
        if (floor == null || Math.abs(floor - at.getY()) > UNEVEN) {
            return Optional.of("Le sol est trop en pente ici : il faut " + size.getX() + " blocs sur " + size.getZ()
                + " à peu près plats, à ciel ouvert et au sec.");
        }
        corner = corner.atY(floor);
        BoundingBox box = BoundingBox.fromCorners(corner, corner.offset(size.getX() - 1, size.getY() - 1, size.getZ() - 1));
        Optional<String> refusal = refusal(level, isle, box);
        if (refusal.isPresent()) {
            return refusal;
        }
        if (!reachable(level, box, gaze.getOpposite())) {
            return Optional.of("Il faut un sol plat devant le comptoir : les clients arrivent par là.");
        }
        assemble(level, isle.id(), template, turn, corner, box, Isles.dye(crew));
        return Optional.empty();
    }

    /** Le premier niveau au-dessus du sol le plus haut, ou {@code null} si le sol est trop inégal ou sous l'eau. */
    private static Integer floor(ServerLevel level, BlockPos corner, Vec3i size) {
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (int x = corner.getX(); x < corner.getX() + size.getX(); x++) {
            for (int z = corner.getZ(); z < corner.getZ() + size.getZ(); z++) {
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                if (!level.getFluidState(new BlockPos(x, y - 1, z)).isEmpty()) {
                    return null;
                }
                low = Math.min(low, y);
                high = Math.max(high, y);
            }
        }
        return high - low > UNEVEN ? null : high;
    }

    /** Les clients arrivent par la façade : le sol y est au niveau du comptoir, à une marche près. */
    private static boolean reachable(ServerLevel level, BoundingBox box, Direction out) {
        for (int aside = -2; aside <= 2; aside++) {
            for (int ahead = 0; ahead < 4; ahead++) {
                BlockPos step = box.getCenter().relative(out, FRONT + ahead).relative(out.getClockWise(), aside);
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, step.getX(), step.getZ());
                if (Math.abs(box.minY() - y) > 1) {
                    return false;
                }
            }
        }
        return true;
    }

    private static Optional<String> refusal(ServerLevel level, Isle isle, BoundingBox box) {
        for (int x : new int[] {box.minX(), box.maxX()}) {
            for (int z : new int[] {box.minZ(), box.maxZ()}) {
                if (!Isles.isleAt(level, new BlockPos(x, box.minY(), z)).filter(isle::equals).isPresent()) {
                    return Optional.of("Le marché dépasserait de l'île.");
                }
            }
        }
        BlockPos mast = IsleLedger.of(level.getServer()).mastOf(isle.id()).map(GlobalPos::pos).orElseThrow();
        if (AABB.of(box).distanceToSqr(mast.getCenter()) < FROM_MAST * FROM_MAST) {
            return Optional.of("Trop près du mât : on s'y bat. Éloignez-vous un peu.");
        }
        if (HavenGuard.crowds(level, box)) {
            return Optional.of("Trop près du port : il a déjà ses marchands. Allez plus loin sur l'île.");
        }
        for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            BlockState state = level.getBlockState(pos);
            if (!state.isAir() && !(state.canBeReplaced() && state.getFluidState().isEmpty())) {
                return Optional.of("La place n'est pas libre : " + state.getBlock().getName().getString() + " en "
                    + pos.toShortString() + ".");
            }
        }
        return Optional.empty();
    }

    private void assemble(ServerLevel level, String isle, StructureTemplate template, Rotation turn, BlockPos corner,
                          BoundingBox box, String colour) {
        StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(turn).setKeepLiquids(false);
        BlockPos origin = template.getZeroPositionWithTransform(corner, Mirror.NONE, turn);
        List<Long> blocks = new ArrayList<>();
        List<Long> cloth = new ArrayList<>();
        // Hors du journal des îles : remettre l'île en état ne doit pas effacer le marché.
        BlockPos keeper = IsleJournal.unrecorded(() -> {
            for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
                if (!level.getBlockState(pos).isAir()) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), CLIENTS); // une touffe d'herbe
                }
            }
            template.placeInWorld(level, origin, origin, settings, level.getRandom(), CLIENTS);
            BlockPos stands = box.getCenter();
            for (StructureTemplate.StructureBlockInfo mark : template.filterBlocks(origin, settings, Blocks.STRUCTURE_BLOCK)) {
                level.setBlock(mark.pos(), Blocks.AIR.defaultBlockState(), CLIENTS);
                stands = mark.pos();
            }
            for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
                BlockState state = level.getBlockState(pos);
                if (state.isAir()) {
                    continue;
                }
                blocks.add(pos.asLong());
                if (state.is(Blocks.RED_WOOL)) {
                    cloth.add(pos.asLong());
                    level.setBlock(pos, wool(colour), CLIENTS);
                }
                for (BlockPos under = pos.below(); pos.getY() == box.minY() && level.getBlockState(under).canBeReplaced()
                        && box.minY() - under.getY() <= UNEVEN; under = under.below()) {
                    level.setBlock(under, Blocks.SPRUCE_LOG.defaultBlockState(), CLIENTS);
                    blocks.add(under.asLong());
                }
            }
            return stands;
        });
        // Au tour du serveur, après qu'il les a inscrits : un baril attirerait les villageois, qui viendraient y travailler.
        level.getServer().execute(() -> attract(level, blocks, false));
        BlockPos before = keeper.relative(turn.rotate(Direction.EAST), 5);
        for (LivingEntity one : level.getEntitiesOfClass(LivingEntity.class, AABB.of(box))) {
            one.teleportTo(before.getX() + 0.5, before.getY() + 1, before.getZ() + 0.5);
        }
        BoundingBox whole = BoundingBox.encapsulatingPositions(blocks.stream().map(BlockPos::of).toList()).orElse(box);
        Stand stand = new Stand(level.dimension(), keeper, turn.rotate(Direction.EAST), whole, longs(blocks), longs(cloth), colour);
        stands.put(isle, stand);
        setDirty();
        Waterline.LOGGER.info("marché : bâti sur « {} » en {}", isle, keeper.toShortString());
        MarketKeeper.attend(level, isle, stand);
    }

    private static long[] longs(List<Long> all) {
        return all.stream().mapToLong(Long::longValue).toArray();
    }

    private static BlockState wool(String colour) {
        return BuiltInRegistries.BLOCK.get(new ResourceLocation(colour + "_wool")).defaultBlockState();
    }

    private static void attract(ServerLevel level, List<Long> blocks, boolean open) {
        for (long at : blocks) {
            BlockPos pos = BlockPos.of(at);
            PoiTypes.forState(level.getBlockState(pos)).ifPresent(type -> {
                if (open) {
                    level.getPoiManager().add(pos, type);
                } else {
                    level.getPoiManager().remove(pos);
                }
            });
        }
    }

    // ------------------------------------------------------------------ démonter

    /** @return faux s'il n'y avait rien à démonter */
    boolean strike(ServerLevel level, String isle) {
        Stand stand = stands.remove(isle);
        if (stand == null) {
            return false;
        }
        List<Long> blocks = new ArrayList<>();
        for (long at : stand.blocks) {
            blocks.add(0, at);
        }
        attract(level, blocks, true); // le jeu les rayera en les retirant
        IsleJournal.unrecorded(() -> {
            for (long at : blocks) {
                // Sans prévenir les voisins : l'enseigne tomberait par terre.
                level.setBlock(BlockPos.of(at), Blocks.AIR.defaultBlockState(),
                    CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
            }
            return 0;
        });
        MarketKeeper.leave(level, stand);
        setDirty();
        return true;
    }

    // ------------------------------------------------------------------ le temps qui passe

    @SubscribeEvent
    public static void onTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || level.getGameTime() % WATCH != 0) {
            return;
        }
        MarketStands all = of(level.getServer());
        for (Map.Entry<String, Stand> one : List.copyOf(all.stands.entrySet())) {
            Stand stand = one.getValue();
            if (stand.dimension == level.dimension() && level.isPositionEntityTicking(stand.keeper)) {
                all.dye(level, one.getKey(), stand);
                MarketKeeper.attend(level, one.getKey(), stand);
            }
        }
    }

    /** L'île a changé de main : la toile aussi. */
    private void dye(ServerLevel level, String isle, Stand stand) {
        String due = Isles.dye(Isles.holder(level.getServer(), isle));
        if (due.equals(stand.colour)) {
            return;
        }
        IsleJournal.unrecorded(() -> {
            for (long at : stand.cloth) {
                level.setBlock(BlockPos.of(at), wool(due), CLIENTS);
            }
            return 0;
        });
        stands.put(isle, new Stand(stand.dimension, stand.keeper, stand.front, stand.box, stand.blocks, stand.cloth, due));
        setDirty();
    }

    // ------------------------------------------------------------------ garder

    @Override
    public CompoundTag save(CompoundTag tag) {
        stands.forEach((isle, stand) -> {
            CompoundTag one = new CompoundTag();
            one.putString("dimension", stand.dimension.location().toString());
            one.putLong("keeper", stand.keeper.asLong());
            one.putInt("front", stand.front.get2DDataValue());
            one.putIntArray("box", new int[] {stand.box.minX(), stand.box.minY(), stand.box.minZ(),
                stand.box.maxX(), stand.box.maxY(), stand.box.maxZ()});
            one.putLongArray("blocks", stand.blocks);
            one.putLongArray("cloth", stand.cloth);
            one.putString("colour", stand.colour);
            tag.put(isle, one);
        });
        return tag;
    }

    private static MarketStands load(CompoundTag tag) {
        MarketStands all = new MarketStands();
        for (String isle : tag.getAllKeys()) {
            CompoundTag one = tag.getCompound(isle);
            int[] b = one.getIntArray("box");
            all.stands.put(isle, new Stand(
                ResourceKey.create(Registries.DIMENSION, new ResourceLocation(one.getString("dimension"))),
                BlockPos.of(one.getLong("keeper")), Direction.from2DDataValue(one.getInt("front")),
                new BoundingBox(b[0], b[1], b[2], b[3], b[4], b[5]), one.getLongArray("blocks"),
                one.getLongArray("cloth"), one.getString("colour")));
        }
        return all;
    }
}
