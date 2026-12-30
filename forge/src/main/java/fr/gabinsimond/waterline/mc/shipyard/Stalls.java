package fr.gabinsimond.waterline.mc.shipyard;

import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.world.PortSite;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.isle.IsleJournal;
import fr.gabinsimond.waterline.mc.mooring.Ferryman;
import fr.gabinsimond.waterline.mc.port.PortLedger;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.port.Ports.Outcome;
import fr.gabinsimond.waterline.mc.town.StartIsle;
import fr.gabinsimond.waterline.mc.world.ArchipelWorld;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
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
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Les étals où l'on vend les navires : un par port, et un près du ponton de l'île de départ.
 *
 * <p>Ils se montent tout seuls, même dans un monde ouvert depuis longtemps, dès que quelqu'un passe par là. Un étal
 * n'occupe que du vide : il ne remplace jamais un bloc, sauf une touffe d'herbe. Là où la côte est trop en pente, il se
 * monte sur pilotis, contre le ponton. Faute de place, il n'y en a pas, et un opérateur choisit où le mettre.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Stalls extends SavedData {

    /** Un lieu où l'on vend. Son nom est aussi celui de sa structure. */
    enum Place {
        BRAISE(Harbour.BRAISE), GALET(Harbour.GALET), DEPART(null);

        /** {@code null} sur l'île de départ. */
        final Harbour harbour;

        Place(Harbour harbour) {
            this.harbour = harbour;
        }

        String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * Un étal monté.
     *
     * @param keeper où se tient le marchand
     * @param front  le côté du client
     * @param box    tout ce qu'il occupe, pieds compris
     * @param blocks ce qu'on a posé, pour pouvoir le démonter sans toucher au reste
     * @param wet    parmi eux, ceux qui ont pris la place de l'eau
     */
    record Stand(BlockPos keeper, Direction front, BoundingBox box, long[] blocks, long[] wet) {}

    private static final String FILE = "waterline_etals";
    private static final int WATCH = 100;
    private static final int CLIENTS = Block.UPDATE_CLIENTS;

    /** Du point voulu à l'étal, au plus. */
    private static final int REACH = 40;

    /** Sous un étal, le sol peut descendre d'autant : des pieds le rattrapent. */
    private static final int UNEVEN = 3;

    /** Un pilotis va jusqu'au fond, mais pas plus bas que cela. */
    private static final int PILE = 16;

    /** On préfère un sol à peu près plat, avec un passage tout autour. */
    private static final int EVEN = 2;

    /** Du point voulu au sol de l'étal, au plus, en hauteur. */
    private static final int CLIMB = 6;

    /** La place laissée au client devant le comptoir. */
    private static final int STANDING = 2;

    private final Map<Place, Stand> stands = new EnumMap<>(Place.class);
    /** Retirés par un opérateur : ils ne reviennent pas tout seuls. */
    private final Set<Place> unwanted = EnumSet.noneOf(Place.class);

    /** On ne cherche une place qu'une fois par démarrage : la chercher est long. */
    private static final Set<Place> TRIED = EnumSet.noneOf(Place.class);

    static Stalls of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Stalls::load, Stalls::new, FILE);
    }

    Optional<Stand> stand(Place place) {
        return Optional.ofNullable(stands.get(place));
    }

    /** Vrai pour un bloc d'un étal : personne ne le démonte. */
    public static boolean holds(ServerLevel level, BlockPos pos) {
        return level.dimension() == Level.OVERWORLD
            && of(level.getServer()).stands.values().stream().anyMatch(stand -> stand.box.isInside(pos));
    }

    // ------------------------------------------------------------------ monter tout seul

    @SubscribeEvent
    public static void onTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || level.dimension() != Level.OVERWORLD || level.getGameTime() % WATCH != 0) {
            return;
        }
        Stalls stalls = of(level.getServer());
        for (Place place : Place.values()) {
            Stand stand = stalls.stands.get(place);
            if (stand != null) {
                Boatwright.attend(level, place, stand);
            } else if (!stalls.unwanted.contains(place) && !TRIED.contains(place)) {
                wish(level, place).filter(wish -> loaded(level, wish.at)).ifPresent(wish -> {
                    TRIED.add(place);
                    Spot spot = search(level, place, wish).orElse(null);
                    if (spot == null) {
                        Waterline.LOGGER.warn("étal : aucune place libre pour « {} ». Un opérateur peut le poser : "
                            + "/naval etal poser", place.id());
                    } else {
                        stalls.raise(level, place, spot);
                    }
                });
            }
        }
    }

    @SubscribeEvent
    public static void onStop(ServerStoppedEvent event) {
        TRIED.clear();
    }

    private static boolean loaded(ServerLevel level, BlockPos at) {
        int far = REACH + 16;
        return level.isPositionEntityTicking(at)
            && level.hasChunksAt(at.getX() - far, at.getZ() - far, at.getX() + far, at.getZ() + far);
    }

    /**
     * Où l'on voudrait l'étal.
     *
     * @param look ce que son comptoir regarde : par là arrivent les clients
     * @param near plus près que cela de {@code look}, il gênerait
     */
    private record Wish(BlockPos at, BlockPos look, double near) {}

    private static Optional<Wish> wish(ServerLevel level, Place place) {
        PortLedger ledger = PortLedger.of(level.getServer());
        if (place.harbour != null) {
            if (ledger.works(place.harbour).isEmpty()) {
                return Optional.empty();
            }
            return ArchipelWorld.of(level.getServer()).map(world -> world.isle(place.harbour).port()).map(site -> {
                BlockPos quay = new BlockPos(site.x(), PortSite.Y, site.z());
                // Au bord du quai, à droite de qui débarque ; la grue est à gauche.
                return new Wish(quay.offset(-3 * site.seaX() + 9 * site.seaZ(), 0, -3 * site.seaZ() - 9 * site.seaX()),
                    quay.offset(2 * site.seaX(), 0, 2 * site.seaZ()), 6);
            });
        }
        // Le ponton le plus proche du tableau : c'est par là qu'on part. Côté terre, pour ne pas gêner les barques.
        BlockPos board = ledger.relay().map(GlobalPos::pos).orElse(null);
        return Ferryman.piers(level.getServer()).stream()
            .min(Comparator.comparingDouble(pier -> board == null ? 0 : pier.distSqr(board)))
            .map(pier -> new Wish(Ferryman.behind(level.getServer(), pier, 4), pier, 6));
    }

    // ------------------------------------------------------------------ trouver une place

    /**
     * @param corner le coin nord-ouest, au premier niveau au-dessus du sol
     * @param piles  sur un plancher à pilotis, et non sur le sol
     */
    private record Spot(BlockPos corner, Rotation turn, boolean piles) {}

    private static Vec3i size(ServerLevel level, Place place, Rotation turn) {
        return template(level, place).map(one -> one.getSize(turn)).orElse(Vec3i.ZERO);
    }

    private static Optional<StructureTemplate> template(ServerLevel level, Place place) {
        return level.getStructureManager().get(new ResourceLocation(Waterline.MOD_ID, "etal/" + place.id()));
    }

    private static Direction front(Rotation turn) {
        return turn.rotate(Direction.EAST); // la façade, sur le plan
    }

    /** La plus proche des bonnes places ; à défaut, sur une côte escarpée, la plus proche de celles qui suffisent. */
    private static Optional<Spot> search(ServerLevel level, Place place, Wish wish) {
        return search(level, place, wish, EVEN, 1).or(() -> search(level, place, wish, UNEVEN, 0))
            .or(() -> search(level, place, wish, -1, 0));
    }

    /**
     * @param uneven ce dont le sol peut descendre ; négatif pour un étal sur pilotis, au niveau du point voulu
     * @param around la largeur du passage laissé autour, en blocs
     */
    private static Optional<Spot> search(ServerLevel level, Place place, Wish wish, int uneven, int around) {
        Spot best = null;
        double bestScore = Double.MAX_VALUE;
        for (Rotation turn : Rotation.values()) {
            Vec3i size = size(level, place, turn);
            if (size.getX() == 0) {
                return Optional.empty();
            }
            Direction front = front(turn);
            for (int dx = -REACH; dx <= REACH; dx++) {
                for (int dz = -REACH; dz <= REACH; dz++) {
                    double x = wish.at.getX() + dx;
                    double z = wish.at.getZ() + dz;
                    double toX = wish.look.getX() - x;
                    double toZ = wish.look.getZ() - z;
                    double away = Math.hypot(toX, toZ);
                    double facing = away < 1 ? 0 : (toX * front.getStepX() + toZ * front.getStepZ()) / away;
                    double score = Math.hypot(dx, dz) + 6 * (1 - facing);
                    if (away < wish.near || score >= bestScore) {
                        continue;
                    }
                    int west = (int) x - size.getX() / 2;
                    int north = (int) z - size.getZ() / 2;
                    boolean piles = uneven < 0;
                    Integer floor = piles ? (Integer) wish.at.getY() : floor(level, west, north, size, uneven);
                    if (floor == null || Math.abs(floor - wish.at.getY()) > CLIMB) {
                        continue;
                    }
                    BlockPos corner = new BlockPos(west, floor, north);
                    if (piles ? overhangs(level, corner, size, front) : free(level, corner, size, front, around)) {
                        bestScore = score;
                        best = new Spot(corner, turn, piles);
                    }
                }
            }
        }
        return Optional.ofNullable(best);
    }

    /** Le premier niveau au-dessus du sol le plus haut, ou {@code null} si le sol est trop inégal ou sous l'eau. */
    private static Integer floor(ServerLevel level, int west, int north, Vec3i size, int uneven) {
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (int x = west; x < west + size.getX(); x++) {
            for (int z = north; z < north + size.getZ(); z++) {
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                low = Math.min(low, y);
                high = Math.max(high, y);
                if (high - low > uneven) {
                    return null;
                }
            }
        }
        for (int x = west; x < west + size.getX(); x++) {
            for (int z = north; z < north + size.getZ(); z++) {
                BlockPos ground = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1, z);
                if (!level.getFluidState(ground).isEmpty()) {
                    return null;
                }
            }
        }
        return high;
    }

    /** Vrai s'il n'y a que du vide, là et autour, et de quoi se tenir devant. */
    private static boolean free(ServerLevel level, BlockPos corner, Vec3i size, Direction front, int around) {
        BlockPos end = corner.offset(size.getX() - 1, size.getY() - 1, size.getZ() - 1);
        if (!empty(level, corner.offset(-around, 0, -around), end.offset(around, 0, around))) {
            return false;
        }
        BoundingBox box = BoundingBox.fromCorners(corner, end);
        for (BlockPos pos : BlockPos.betweenClosed(corner, end.atY(corner.getY()))) {
            for (int step = 1; step <= STANDING; step++) {
                BlockPos at = pos.relative(front, step);
                int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ());
                // Une marche au plus par pas : on arrive au comptoir à pied, et à ciel ouvert.
                if (!box.isInside(at) && (ground > at.getY() || ground < at.getY() - step
                        || !level.getFluidState(new BlockPos(at.getX(), ground - 1, at.getZ())).isEmpty())) {
                    return false;
                }
            }
        }
        return !taken(level, AABB.of(box).inflate(1));
    }

    private static boolean empty(ServerLevel level, BlockPos from, BlockPos to) {
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            BlockState state = level.getBlockState(pos);
            if (!state.isAir() && !(state.canBeReplaced() && state.getFluidState().isEmpty())) {
                return false;
            }
        }
        return true;
    }

    /** Vrai si l'étal peut tenir sur pilotis : du vide, et devant, à deux pas, un ponton où l'on marche déjà. */
    private static boolean overhangs(ServerLevel level, BlockPos corner, Vec3i size, Direction front) {
        BlockPos end = corner.offset(size.getX() - 1, size.getY() - 1, size.getZ() - 1);
        if (!empty(level, corner, end)) {
            return false;
        }
        BlockPos door = door(corner, size, front);
        Direction side = front.getClockWise();
        for (int aside = -1; aside <= 1; aside++) {
            for (int step = 1; step <= STANDING + 1; step++) {
                BlockPos at = door.relative(front, step).relative(side, aside);
                boolean deck = level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP);
                if (!empty(level, at, at.above(2)) || step > STANDING && !deck) {
                    return false;
                }
            }
        }
        return !taken(level, new AABB(corner, end.offset(1, 1, 1)));
    }

    /** Vrai si quelqu'un tient la place : un joueur, ou un habitant à son poste. Un passant ou une poule s'écarteront. */
    private static boolean taken(ServerLevel level, AABB box) {
        return !level.getEntitiesOfClass(LivingEntity.class, box,
            one -> !Boatwright.ours(one) && !(one instanceof Mob mob && !mob.isNoAi())).isEmpty();
    }

    /** Le milieu de la façade, sur l'étal, au premier niveau. */
    private static BlockPos door(BlockPos corner, Vec3i size, Direction front) {
        return corner.offset(
            front.getStepX() == 0 ? size.getX() / 2 : front.getStepX() > 0 ? size.getX() - 1 : 0, 0,
            front.getStepZ() == 0 ? size.getZ() / 2 : front.getStepZ() > 0 ? size.getZ() - 1 : 0);
    }

    // ------------------------------------------------------------------ poser et démonter

    private void raise(ServerLevel level, Place place, Spot spot) {
        StructureTemplate template = template(level, place).orElseThrow();
        StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(spot.turn).setKeepLiquids(false);
        BlockPos origin = template.getZeroPositionWithTransform(spot.corner, Mirror.NONE, spot.turn);
        BoundingBox box = template.getBoundingBox(settings, origin);
        List<Long> blocks = new ArrayList<>();
        List<Long> wet = new ArrayList<>();
        // Hors du journal des îles : remettre une île en état ne doit pas effacer l'étal.
        BlockPos keeper = IsleJournal.unrecorded(() -> {
            if (spot.piles) {
                deck(level, box, front(spot.turn), blocks, wet);
            }
            for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(),
                    box.maxX(), box.maxY(), box.maxZ())) {
                if (!level.getBlockState(pos).isAir()) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), CLIENTS); // une touffe d'herbe
                }
            }
            template.placeInWorld(level, origin, origin, settings, level.getRandom(), CLIENTS);
            BlockPos stands = null;
            for (StructureTemplate.StructureBlockInfo mark :
                    template.filterBlocks(origin, settings, Blocks.STRUCTURE_BLOCK)) {
                level.setBlock(mark.pos(), Blocks.AIR.defaultBlockState(), CLIENTS);
                stands = mark.pos();
            }
            for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(),
                    box.maxX(), box.minY(), box.maxZ())) {
                if (level.getBlockState(pos).isAir() && !pos.equals(stands)) {
                    continue;
                }
                for (BlockPos under = pos.below(); !spot.piles && level.getBlockState(under).canBeReplaced()
                        && box.minY() - under.getY() <= UNEVEN; under = under.below()) {
                    level.setBlock(under, Blocks.SPRUCE_LOG.defaultBlockState(), CLIENTS);
                    blocks.add(under.asLong());
                }
            }
            return stands;
        });
        for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(),
                box.maxX(), box.maxY(), box.maxZ())) {
            if (!level.getBlockState(pos).isAir()) {
                blocks.add(pos.asLong());
            }
        }
        // Au tour du serveur, après qu'il les a inscrits.
        level.getServer().execute(() -> trade(level, blocks, false));
        // Un passant qui se trouvait là se retrouve devant le comptoir, pas dans un mur.
        BlockPos doorstep = door(spot.corner, template.getSize(spot.turn), front(spot.turn)).relative(front(spot.turn));
        for (LivingEntity one : level.getEntitiesOfClass(LivingEntity.class, AABB.of(box))) {
            one.teleportTo(doorstep.getX() + 0.5, doorstep.getY(), doorstep.getZ() + 0.5);
        }
        BoundingBox whole = BoundingBox.encapsulatingPositions(blocks.stream().map(BlockPos::of).toList()).orElse(box);
        Stand stand = new Stand(keeper == null ? box.getCenter() : keeper, front(spot.turn), whole,
            blocks.stream().mapToLong(Long::longValue).toArray(), wet.stream().mapToLong(Long::longValue).toArray());
        stands.put(place, stand);
        unwanted.remove(place);
        setDirty();
        Waterline.LOGGER.info("étal : « {} » monté en {}, face {}", place.id(), stand.keeper.toShortString(),
            stand.front.getName());
        Boatwright.attend(level, place, stand);
    }

    /** Un plancher au niveau du ponton, jusqu'à lui, sur des pieux qui vont au fond. */
    private static void deck(ServerLevel level, BoundingBox box, Direction front, List<Long> blocks, List<Long> wet) {
        BlockPos from = new BlockPos(box.minX(), box.minY() - 1, box.minZ());
        BlockPos to = new BlockPos(box.maxX(), box.minY() - 1, box.maxZ());
        BlockPos ahead = new BlockPos(front.getNormal()).multiply(STANDING);
        BoundingBox floor = BoundingBox.fromCorners(from, to).encapsulate(from.offset(ahead)).encapsulate(to.offset(ahead));
        BlockState planks = Blocks.SPRUCE_PLANKS.defaultBlockState();
        for (BlockPos pos : BlockPos.betweenClosed(floor.minX(), floor.minY(), floor.minZ(),
                floor.maxX(), floor.maxY(), floor.maxZ())) {
            lay(level, pos, planks, blocks, wet);
        }
        for (int x : new int[] {box.minX(), box.maxX()}) {
            for (int z : new int[] {box.minZ(), box.maxZ()}) {
                BlockPos.MutableBlockPos pile = new BlockPos.MutableBlockPos(x, from.getY() - 1, z);
                while (from.getY() - pile.getY() <= PILE && lay(level, pile, Blocks.SPRUCE_LOG.defaultBlockState(), blocks, wet)) {
                    pile.move(Direction.DOWN);
                }
            }
        }
    }

    /** Pose un bloc dans le vide ou dans l'eau. Rend faux, sans rien faire, s'il y a déjà quelque chose. */
    private static boolean lay(ServerLevel level, BlockPos pos, BlockState block, List<Long> blocks, List<Long> wet) {
        BlockState before = level.getBlockState(pos);
        if (!before.canBeReplaced()) {
            return false;
        }
        if (!before.getFluidState().isEmpty()) {
            wet.add(pos.asLong());
        }
        blocks.add(pos.asLong());
        return level.setBlock(pos, block, CLIENTS);
    }

    /** Un établi, un baril ou une scie attirent les villageois, qui viendraient y travailler. Ceux d'un étal, non. */
    private static void trade(ServerLevel level, Iterable<Long> blocks, boolean open) {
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

    private void dismantle(ServerLevel level, Place place) {
        Stand stand = stands.remove(place);
        if (stand == null) {
            return;
        }
        trade(level, Arrays.stream(stand.blocks).boxed().toList(), true); // le jeu les rayera en les retirant
        IsleJournal.unrecorded(() -> {
            // Sans prévenir les voisins : l'enseigne tomberait par terre. Un baril rend ce qu'on y avait mis.
            for (int i = stand.blocks.length - 1; i >= 0; i--) {
                level.setBlock(BlockPos.of(stand.blocks[i]), Blocks.AIR.defaultBlockState(),
                    CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
            }
            for (long wet : stand.wet) {
                level.setBlock(BlockPos.of(wet), Blocks.WATER.defaultBlockState(), CLIENTS);
            }
            return 0;
        });
        Boatwright.leave(level, stand);
        setDirty();
    }

    /** Le port va être démonté : son étal aussi. Il se remontera sur le quai neuf. */
    public static void strike(ServerLevel level, Harbour harbour) {
        for (Place place : Place.values()) {
            if (place.harbour == harbour) {
                of(level.getServer()).dismantle(level, place);
                TRIED.remove(place);
            }
        }
    }

    // ------------------------------------------------------------------ la main de l'opérateur

    /** Le lieu dont dépend cet endroit, ou vide loin de tout. */
    private static Optional<Place> near(ServerLevel level, BlockPos at) {
        if (level.dimension() != Level.OVERWORLD) {
            return Optional.empty();
        }
        if (StartIsle.holds(level, at)) {
            return Optional.of(Place.DEPART);
        }
        PortLedger ledger = PortLedger.of(level.getServer());
        for (Place place : Place.values()) {
            if (place.harbour != null && ledger.where(place.harbour).filter(port -> port.dimension() == level.dimension()
                    && port.pos().closerThan(at, Shipyard.TOWN)).isPresent()) {
                return Optional.of(place);
            }
        }
        return Optional.empty();
    }

    /** Déplace l'étal du coin devant celui qui le demande, le comptoir tourné vers lui. */
    public static Outcome move(ServerLevel level, BlockPos at, Direction gaze) {
        Place place = near(level, at).orElse(null);
        if (place == null) {
            return Ports.no("Il se pose dans un port ou sur l'île de départ, pas ailleurs.");
        }
        Rotation turn = Rotation.NONE;
        for (Rotation one : Rotation.values()) {
            turn = front(one) == gaze.getOpposite() ? one : turn;
        }
        Vec3i size = size(level, place, turn);
        int deep = gaze.getAxis() == Direction.Axis.X ? size.getX() : size.getZ();
        BlockPos middle = at.relative(gaze, STANDING + deep / 2 + 1);
        BlockPos corner = middle.offset(-size.getX() / 2, 0, -size.getZ() / 2);
        Integer floor = floor(level, corner.getX(), corner.getZ(), size, UNEVEN);
        Spot spot = null;
        if (floor != null && Math.abs(floor - at.getY()) <= UNEVEN && free(level, corner.atY(floor), size, front(turn), 0)) {
            spot = new Spot(corner.atY(floor), turn, false);
        } else if (overhangs(level, corner, size, front(turn))) {
            spot = new Spot(corner, turn, true);
        }
        if (spot == null) {
            return Ports.no("Pas la place ici : il faut " + size.getX() + " blocs sur " + size.getZ()
                + " à ciel ouvert et vides, à peu près plats, ou au bord d'un ponton. Si l'ancien étal gêne : /naval etal retirer");
        }
        Stalls stalls = of(level.getServer());
        stalls.dismantle(level, place);
        stalls.raise(level, place, spot);
        return Ports.yes("L'étal est posé. L'ancien est démonté.");
    }

    /** Retire l'étal du coin, pour de bon. */
    public static Outcome remove(ServerLevel level, BlockPos at) {
        Place place = near(level, at).orElse(null);
        Stalls stalls = of(level.getServer());
        if (place == null || !stalls.stands.containsKey(place)) {
            return Ports.no("Il n'y a pas d'étal par ici.");
        }
        stalls.dismantle(level, place);
        stalls.unwanted.add(place);
        return Ports.yes("L'étal est démonté. Pour en remettre un : /naval etal poser");
    }

    // ------------------------------------------------------------------ garder

    private static Stalls load(CompoundTag tag) {
        Stalls stalls = new Stalls();
        for (Place place : Place.values()) {
            CompoundTag one = tag.getCompound(place.id());
            int[] b = one.getIntArray("box");
            if (b.length == 6) {
                stalls.stands.put(place, new Stand(BlockPos.of(one.getLong("keeper")),
                    Direction.from2DDataValue(one.getInt("front")),
                    new BoundingBox(b[0], b[1], b[2], b[3], b[4], b[5]), one.getLongArray("blocks"),
                    one.getLongArray("wet")));
            }
            if (one.getBoolean("unwanted")) {
                stalls.unwanted.add(place);
            }
        }
        return stalls;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        for (Place place : Place.values()) {
            CompoundTag one = new CompoundTag();
            Stand stand = stands.get(place);
            if (stand != null) {
                one.putLong("keeper", stand.keeper.asLong());
                one.putInt("front", stand.front.get2DDataValue());
                one.putIntArray("box", new int[] {stand.box.minX(), stand.box.minY(), stand.box.minZ(),
                    stand.box.maxX(), stand.box.maxY(), stand.box.maxZ()});
                one.putLongArray("blocks", stand.blocks);
                one.putLongArray("wet", stand.wet);
            }
            one.putBoolean("unwanted", unwanted.contains(place));
            tag.put(place.id(), one);
        }
        return tag;
    }
}
