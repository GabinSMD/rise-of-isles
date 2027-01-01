package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.sea.Pilot;
import fr.gabinsimond.waterline.core.trade.Commodity;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.block.HelmBlock;
import fr.gabinsimond.waterline.mc.isle.IsleJournal;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import org.joml.primitives.AABBd;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.ServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.common.assembly.ShipAssembler;

/** Met à l'eau, en pleine mer ou devant un port, les navires dessinés par {@code scripts/batir_navires.py}. */
public final class Shipwright {

    /** Sans prévenir les voisins : l'eau d'à côté se jetterait dans la cale avant l'assemblage. */
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    /** De la quille au fond, au moins. */
    private static final int CLEARANCE = 4;

    /** Mer libre autour, sans un autre navire : il met du temps à virer. */
    private static final int BERTH = 14;

    /** @param posts où se tiennent ses marins, dans son chantier */
    public record Launched(ServerShip ship, List<BlockPos> posts) {}

    private Shipwright() {}

    /** Le quart de tour qui rapproche le plus d'un cap. Les plans ont l'étrave au nord. */
    static Rotation toward(double heading) {
        return Rotation.values()[Math.floorMod((int) Math.round(heading / (Math.PI / 2)), 4)];
    }

    /**
     * Bâtit un navire et sa cargaison, centré sur ce point.
     *
     * @return vide s'il n'y a pas assez d'eau, si un navire est déjà là ou si l'endroit n'est pas chargé
     */
    static Optional<Launched> launch(ServerLevel level, Voyager.Kind kind, double x, double z, double heading) {
        return launch(level, "mer/" + kind.file, kind.waterline, x, z, toward(heading),
            (places, dice) -> load(level, kind, places, dice));
    }

    /**
     * Bâtit un navire d'après son plan, centré sur ce point.
     *
     * @param plan      sa structure
     * @param waterline où l'eau lui arrive, en blocs depuis la quille
     * @param turn      le quart de tour donné à son étrave, au nord sur le plan
     * @param cargo     remplit les places marquées pour des caisses
     */
    public static Optional<Launched> launch(ServerLevel level, String plan, int waterline, double x, double z,
                                            Rotation turn, BiConsumer<List<BlockPos>, Random> cargo) {
        StructureTemplate template = level.getStructureManager()
            .get(new ResourceLocation(Waterline.MOD_ID, plan)).orElse(null);
        if (template == null) {
            Waterline.LOGGER.error("mer : le plan du navire « {} » manque", plan);
            return Optional.empty();
        }
        Vec3i size = template.getSize(turn);
        StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(turn).setKeepLiquids(false);
        int keel = Archipelago.SEA_LEVEL - waterline;
        BlockPos corner = BlockPos.containing(x - size.getX() / 2.0, keel, z - size.getZ() / 2.0);
        BlockPos origin = template.getZeroPositionWithTransform(corner, settings.getMirror(), turn);
        BoundingBox box = template.getBoundingBox(settings, origin);
        if (!roomy(level, box)) {
            return Optional.empty();
        }
        return IsleJournal.unrecorded(() -> build(level, plan, template, settings, origin, box, cargo));
    }

    private static boolean roomy(ServerLevel level, BoundingBox box) {
        for (int x = box.minX() - 2; x <= box.maxX() + 2; x++) {
            for (int z = box.minZ() - 2; z <= box.maxZ() + 2; z++) {
                BlockPos floor = new BlockPos(x, box.minY() - CLEARANCE, z);
                if (!level.isLoaded(floor) || !level.getBlockState(floor).is(Blocks.WATER)
                        || !level.getBlockState(floor.atY(Archipelago.SEA_LEVEL - 2)).is(Blocks.WATER)
                        || !level.getBlockState(floor.atY(Archipelago.SEA_LEVEL)).isAir()) {
                    return false;
                }
            }
        }
        AABBd space = new AABBd(box.minX() - BERTH, box.minY(), box.minZ() - BERTH,
            box.maxX() + BERTH, box.maxY(), box.maxZ() + BERTH);
        return !VSGameUtilsKt.getShipsIntersecting(level, space).iterator().hasNext() && clear(level, box);
    }

    /** Devant un port, rien ne doit se trouver sous la coque ni dans la mâture : un ponton, un pont, un nageur. */
    private static boolean clear(ServerLevel level, BoundingBox box) {
        for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(),
                box.maxX(), box.maxY(), box.maxZ())) {
            BlockState state = level.getBlockState(pos);
            if (!state.isAir() && (pos.getY() >= Archipelago.SEA_LEVEL || state.getFluidState().isEmpty())) {
                return false;
            }
        }
        return level.getEntitiesOfClass(LivingEntity.class, AABB.of(box)).isEmpty();
    }

    private static Optional<Launched> build(ServerLevel level, String plan, StructureTemplate template,
                                            StructurePlaceSettings settings, BlockPos origin, BoundingBox box,
                                            BiConsumer<List<BlockPos>, Random> cargo) {
        fill(level, box, Blocks.AIR.defaultBlockState());
        template.placeInWorld(level, origin, origin, settings, level.getRandom(), QUIET);
        Map<String, List<BlockPos>> marks = new HashMap<>();
        for (StructureTemplate.StructureBlockInfo mark :
                template.filterBlocks(origin, settings, Blocks.STRUCTURE_BLOCK)) {
            level.setBlock(mark.pos(), Blocks.AIR.defaultBlockState(), QUIET);
            if (mark.nbt() != null) {
                marks.computeIfAbsent(mark.nbt().getString("metadata"), role -> new ArrayList<>()).add(mark.pos());
            }
        }
        Random dice = new Random(level.getRandom().nextLong());
        marks.values().forEach(places -> Collections.shuffle(places, dice));
        cargo.accept(marks.getOrDefault("caisse", List.of()), dice);

        Set<BlockPos> hull = new HashSet<>();
        for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(),
                box.maxX(), box.maxY(), box.maxZ())) {
            BlockState state = level.getBlockState(pos);
            if (!state.isAir() && !(state.getBlock() instanceof LiquidBlock)) {
                hull.add(pos.immutable());
            }
        }
        // Le timonier d'abord : un navire mené par personne ferait rire.
        List<BlockPos> posts = new ArrayList<>(marks.getOrDefault("marin", List.of()));
        hull.stream().filter(pos -> level.getBlockState(pos).getBlock() instanceof HelmBlock).findFirst()
            .ifPresent(helm -> posts.sort(Comparator.comparing(post -> post.distManhattan(helm) > 1)));

        ShipAssembler.AssembleContext done = ShipAssembler.assembleToShipFull(level, hull, 1.0);
        // Le navire est parti dans son chantier et laisse un trou dans la mer.
        fill(level, new BoundingBox(box.minX(), box.minY(), box.minZ(), box.maxX(), Archipelago.WATER_TOP, box.maxZ()),
            Blocks.WATER.defaultBlockState());
        if (done == null || done.getShip() == null) {
            Waterline.LOGGER.error("mer : l'assemblage du navire « {} » a échoué", plan);
            return Optional.empty();
        }
        // Ses blocs ont été recopiés sans tourner. Sa position dans le monde, elle, ne sera juste qu'au tour suivant :
        // on compare donc le coin de la coque avant et après.
        AABBic yard = done.getShip().getShipAABB();
        if (yard == null) {
            Waterline.LOGGER.error("mer : le navire « {} » est vide", plan);
            return Optional.empty();
        }
        BlockPos moved = new BlockPos(
            yard.minX() - hull.stream().mapToInt(BlockPos::getX).min().orElseThrow(),
            yard.minY() - hull.stream().mapToInt(BlockPos::getY).min().orElseThrow(),
            yard.minZ() - hull.stream().mapToInt(BlockPos::getZ).min().orElseThrow());
        Waterline.LOGGER.debug("mer : coque glissée de {}", moved);
        return Optional.of(new Launched(done.getShip(),
            posts.stream().map(pos -> pos.offset(moved)).toList()));
    }

    private static void fill(ServerLevel level, BoundingBox box, BlockState state) {
        for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(),
                box.maxX(), box.maxY(), box.maxZ())) {
            if (level.getBlockState(pos) != state) {
                level.setBlock(pos, state, QUIET);
            }
        }
    }

    // ------------------------------------------------------------------ à bord

    private static void load(ServerLevel level, Voyager.Kind kind, List<BlockPos> places, Random dice) {
        if (kind != Voyager.Kind.MARCHAND) {
            places.stream().findFirst().ifPresent(pos -> {
                level.setBlock(pos, Blocks.CHEST.defaultBlockState(), QUIET);
                if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
                    hoard(level, chest, pos, dice, kind);
                }
            });
            return;
        }
        crates(level, places, SeaSettings.CONVOY_CRATES.get(), dice);
    }

    /** Une cargaison d'une seule sorte. */
    static void crates(ServerLevel level, List<BlockPos> places, int count, Random dice) {
        Commodity[] all = Commodity.values();
        Commodity cargo = all[dice.nextInt(all.length)];
        places.stream().limit(count).forEach(pos -> crate(level, pos, cargo));
    }

    private static void hoard(ServerLevel level, ChestBlockEntity chest, BlockPos pos, Random dice, Voyager.Kind kind) {
        boolean pirate = kind == Voyager.Kind.PIRATE;
        List<ItemStack> loot = new ArrayList<>(Treasure.coins(
            (pirate ? SeaSettings.PIRATE_HOARD : TrafficSettings.PATROL_HOARD).get()));
        loot.addAll(Treasure.powder(dice));
        if (pirate && dice.nextInt(100) < SeaSettings.PIRATE_MAP.get()) {
            Treasure.map(level, pos.getX(), pos.getZ()).ifPresent(loot::add);
        }
        Treasure.stow(chest, loot, dice);
    }

    private static void crate(ServerLevel level, BlockPos pos, Commodity cargo) {
        level.setBlock(pos, PortRegistry.CRATE.get().defaultBlockState(), QUIET);
        BlockEntity holder = level.getBlockEntity(pos);
        CompoundTag label = BlockItem.getBlockEntityData(Goods.cargo(cargo, 1));
        if (holder != null && label != null) {
            holder.load(label);
            holder.setChanged();
        }
    }

    /** Fait monter l'équipage. Rend le nombre de marins à bord. */
    static int man(ServerLevel level, Launched launched, Voyager.Kind kind, double x, double z, int wanted) {
        int aboard = 0;
        for (BlockPos post : launched.posts().subList(0, Math.min(wanted, launched.posts().size()))) {
            Sailor sailor = SeaRegistry.SAILOR.get().create(level);
            if (sailor != null) {
                sailor.moveTo(x, Archipelago.SEA_LEVEL + 4, z, 0, 0); // son siège l'emmène aussitôt à sa place
                sailor.enlist(launched.ship().getId(), kind, aboard == 0);
                level.addFreshEntity(sailor);
                sailor.station(level, post);
                aboard++;
            }
        }
        return aboard;
    }

    /**
     * Si loin qu'on voie, Valkyrien Skies fige les navires à une centaine de blocs du joueur le plus proche. Avec une vue
     * de 16 tronçons, le pirate apparaissait à 181 blocs et n'en bougeait plus.
     */
    private static final int AWAKE = 92;

    /** Plus loin d'un joueur, un navire existerait sans bouger : la physique veut aussi les tronçons d'à côté. */
    static int sight(ServerLevel level) {
        return Math.min(AWAKE, 16 * Math.min(level.getServer().getPlayerList().getViewDistance(),
            level.getServer().getPlayerList().getSimulationDistance()) - 76);
    }

    /**
     * Un coin de mer où apparaître, le plus loin possible des yeux : devant le navire du joueur, sur les côtés sinon.
     *
     * @return {x, z}, ou vide si la mer est trop encombrée ici
     */
    static Optional<double[]> offing(ServerLevel level, Archipelago world, double x, double z, double ahead) {
        Random dice = new Random(level.getRandom().nextLong());
        int sight = sight(level);
        for (int far = Math.max(60, sight); far >= 60; far -= 8) {
            for (int tries = 0; tries < 8; tries++) {
                double toward = ahead + Math.toRadians(140) * (dice.nextDouble() - 0.5);
                double px = x + far * Math.sin(toward);
                double pz = z - far * Math.cos(toward);
                if (Pilot.clear(world::sounding, px - 30 * Math.sin(toward),
                        pz + 30 * Math.cos(toward), toward, 60) == 60
                        && Voyages.awayFromPorts(level, px, pz)) {
                    return Optional.of(new double[] {px, pz});
                }
            }
        }
        return Optional.empty();
    }
}
