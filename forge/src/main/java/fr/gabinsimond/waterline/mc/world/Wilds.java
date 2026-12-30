package fr.gabinsimond.waterline.mc.world;

import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.core.world.Clime;
import fr.gabinsimond.waterline.core.world.Grove;
import fr.gabinsimond.waterline.core.world.Isle;
import fr.gabinsimond.waterline.core.world.IsleKind;
import fr.gabinsimond.waterline.core.world.Terrain;
import fr.gabinsimond.waterline.core.world.Zone;
import fr.gabinsimond.waterline.core.world.grove.Essence;
import fr.gabinsimond.waterline.core.world.grove.Part;
import fr.gabinsimond.waterline.core.world.grove.Plant;
import fr.gabinsimond.waterline.core.world.grove.Rock;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/** Plante les arbres et pose les rochers de {@link Grove}, à la place des arbres de Minecraft. */
final class Wilds {

    private static final int TRIES = 22;
    private static final int UNDERGROWTH = 30;
    /** Les buissons d'un tronçon, au plus fourni : la lisière et les clairières. */
    private static final int SHRUBS = 4;
    /** Jusqu'où une racine ou un rocher descend chercher le sol. */
    private static final int FOOTING = 7;
    /** Dernière distance au bois avant qu'une feuille ne tombe. */
    private static final int HOLD = LeavesBlock.DECAY_DISTANCE - 1;

    private final WorldGenLevel level;
    private final Archipelago isles;
    private final Random random;
    private final BlockPos corner;

    private Wilds(WorldGenLevel level, Archipelago isles, ChunkPos chunk) {
        this.level = level;
        this.isles = isles;
        corner = chunk.getWorldPosition();
        random = new Random(isles.seed() ^ chunk.x * 341873128712L + chunk.z * 132897987541L);
    }

    /** Vrai pour les arbres de Minecraft que les nôtres remplacent. Palétuviers, bambous et cerisiers restent. */
    static boolean replaces(Holder<PlacedFeature> feature) {
        return feature.unwrapKey().filter(key -> key.location().getNamespace().equals("minecraft"))
            .map(key -> key.location().getPath()).filter(name -> name.startsWith("trees_")
                && !name.equals("trees_mangrove") && !name.equals("trees_cherry")
                || name.equals("dark_forest_vegetation") || name.equals("birch_tall")).isPresent();
    }

    static void grow(WorldGenLevel level, Archipelago isles, ChunkPos chunk) {
        if (Math.abs(chunk.getMinBlockX()) < ArchipelBiomes.FAR && Math.abs(chunk.getMinBlockZ()) < ArchipelBiomes.FAR) {
            new Wilds(level, isles, chunk).grow();
        }
    }

    private record Spot(int x, int z, int girth) {}

    private void grow() {
        rocks();
        List<Spot> taken = new ArrayList<>();
        for (int i = 0; i < TRIES; i++) {
            int x = corner.getX() + random.nextInt(16);
            int z = corner.getZ() + random.nextInt(16);
            Terrain here = isles.at(x, z);
            Grove grove = Grove.at(isles, here, x, z);
            if (random.nextDouble() * TRIES >= grove.trees() * grove.thickness(isles.stand(here, x, z)) * Grove.wildness(here, x, z)
                    * room(here, x, z)) {
                continue;
            }
            Essence essence = grove.draw(here.isle(), isles.family(x, z), random);
            if (taken.stream().allMatch(spot -> apart(spot, x, z, essence.girth()))
                    && slope(here, x, z) <= essence.steepest() && plant(essence, here, x, z)) {
                taken.add(new Spot(x, z, essence.girth()));
            }
        }
        for (int i = 0; i < SHRUBS; i++) {
            shrub(corner.getX() + random.nextInt(16), corner.getZ() + random.nextInt(16));
        }
        for (int i = 0; i < UNDERGROWTH; i++) {
            undergrowth(corner.getX() + random.nextInt(16), corner.getZ() + random.nextInt(16));
        }
    }

    /** La part de nos arbres : là où un mod invité plante les siens, quelques-uns seulement s'y mêlent. */
    private double room(Terrain here, int x, int z) {
        return here.isle() != null && isles.guest(here.isle())
            && Guests.planted(level.getBiome(new BlockPos(x, here.height() + 1, z))) ? 0.3 : 1;
    }

    private static boolean apart(Spot spot, int x, int z, int girth) {
        int room = Math.max(3, (spot.girth + girth) * 2 / 3);
        return (spot.x - x) * (spot.x - x) + (spot.z - z) * (spot.z - z) >= room * room;
    }

    private int slope(Terrain here, int x, int z) {
        int steepest = 0;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            Terrain next = isles.at(x + 2 * side.getStepX(), z + 2 * side.getStepZ());
            steepest = Math.max(steepest, Math.abs(next.height() - here.height()));
        }
        return steepest;
    }

    // ------------------------------------------------------------------ un arbre

    private boolean plant(Essence essence, Terrain here, int x, int z) {
        BlockPos foot = new BlockPos(x, here.height() + 1, z);
        BlockState soil = level.getBlockState(foot.below());
        if (!holds(essence, soil)) {
            return false;
        }
        for (int up = 0; up < 5; up++) {
            if (!yields(level.getBlockState(foot.above(up)))) {
                return false;
            }
        }
        Wood wood = Wood.of(essence, isles.clime(here, x, z), here.isle(), random);
        Map<BlockPos, BlockState> leaves = new HashMap<>();
        List<BlockPos> trunk = new ArrayList<>();
        for (Map.Entry<Plant.Cell, Part> cell : essence.grow(random).cells().entrySet()) {
            Plant.Cell at = cell.getKey();
            BlockPos pos = foot.offset(at.x(), at.y(), at.z());
            Part part = cell.getValue();
            BlockState state = wood.state(part);
            if (level.isOutsideBuildHeight(pos)) {
                continue;
            }
            if (part.leaf()) {
                if (free(pos)) {
                    leaves.put(pos, state);
                }
            } else if (part.trunk()) {
                if (essence.lying() && !level.getBlockState(pos.below()).isSolid()) {
                    continue;
                }
                if (set(pos, state)) {
                    trunk.add(pos);
                    if (at.y() == 0) {
                        root(pos, essence.lying() ? 0 : FOOTING, wood.state(Part.ECORCE));
                    }
                }
            } else if (free(pos)) {
                fruit(pos, part);
            }
        }
        dress(leaves, trunk);
        if (wood.creepers()) {
            creepers(leaves);
        }
        snow(leaves);
        return true;
    }

    private static boolean holds(Essence essence, BlockState soil) {
        return switch (essence) {
            case ARBRE_MORT, PIN_TORDU, DRAGONNIER, BOIS_FLOTTE -> soil.isSolid();
            // Un sapin s'accroche à la roche d'une pente.
            case SAPIN, PIN_HAUT, PIN_PARASOL, BOIS_DE_JUNGLE -> soil.isSolid();
            case COCOTIER, PALMETTE, BUISSON -> soil.is(BlockTags.DIRT) || soil.is(BlockTags.SAND);
            default -> soil.is(BlockTags.DIRT) || soil.is(BlockTags.SNOW) || soil.is(BlockTags.TERRACOTTA)
                || soil.is(Blocks.RED_SAND);
        };
    }

    private void root(BlockPos pos, int deep, BlockState bark) {
        BlockPos below = pos.below();
        for (int i = 0; i < deep && yields(level.getBlockState(below)); i++) {
            level.setBlock(below, bark, Block.UPDATE_CLIENTS);
            below = below.below();
        }
        if (level.getBlockState(below).is(Blocks.GRASS_BLOCK)) {
            level.setBlock(below, Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private void fruit(BlockPos pos, Part part) {
        if (part == Part.MOUSSE) {
            if (level.getBlockState(pos.below()).is(BlockTags.LOGS)) {
                level.setBlock(pos, Blocks.MOSS_CARPET.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            return;
        }
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (level.getBlockState(pos.relative(side)).is(BlockTags.JUNGLE_LOGS)) {
                level.setBlock(pos, Blocks.COCOA.defaultBlockState().setValue(CocoaBlock.AGE, 1 + random.nextInt(2))
                    .setValue(CocoaBlock.FACING, side), Block.UPDATE_CLIENTS);
                return;
            }
        }
    }

    /** Chaque feuille sait à quelle distance est son bois : l'arbre abattu, elle tombe comme les autres. */
    private void dress(Map<BlockPos, BlockState> leaves, List<BlockPos> trunk) {
        Map<BlockPos, Integer> far = new HashMap<>();
        ArrayDeque<BlockPos> next = new ArrayDeque<>(trunk);
        trunk.forEach(pos -> far.put(pos, 0));
        while (!next.isEmpty()) {
            BlockPos pos = next.remove();
            int distance = far.get(pos) + 1;
            for (Direction side : Direction.values()) {
                BlockPos beside = pos.relative(side);
                if (distance <= HOLD && leaves.containsKey(beside) && far.putIfAbsent(beside, distance) == null) {
                    next.add(beside);
                }
            }
        }
        // Trop loin du bois, elle serait tombée au bout de quelques minutes.
        leaves.keySet().removeIf(pos -> !far.containsKey(pos));
        leaves.forEach((pos, state) -> set(pos, state.setValue(LeavesBlock.DISTANCE, far.get(pos))));
    }

    private void creepers(Map<BlockPos, BlockState> leaves) {
        for (BlockPos leaf : leaves.keySet()) {
            if (random.nextInt(9) > 0) {
                continue;
            }
            Direction side = Direction.Plane.HORIZONTAL.stream().toList().get(random.nextInt(4));
            BlockPos at = leaf.relative(side);
            BlockState vine = Blocks.VINE.defaultBlockState()
                .setValue(VineBlock.getPropertyForFace(side.getOpposite()), true);
            for (int i = 2 + random.nextInt(6); i > 0 && level.isEmptyBlock(at); i--) {
                level.setBlock(at, vine, Block.UPDATE_CLIENTS);
                at = at.below();
            }
        }
    }

    /** La neige de Minecraft est tombée avant nos arbres. */
    private void snow(Map<BlockPos, BlockState> leaves) {
        for (BlockPos leaf : leaves.keySet()) {
            BlockPos above = leaf.above();
            if (level.isEmptyBlock(above) && !level.getBiome(above).value().warmEnoughToRain(above)
                    && Blocks.SNOW.defaultBlockState().canSurvive(level, above)) {
                level.setBlock(above, Blocks.SNOW.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    // ------------------------------------------------------------------ un rocher

    /** Un rocher va rarement seul : ceux d'à côté sont tombés avec lui. */
    private void rocks() {
        int x = corner.getX() + random.nextInt(16);
        int z = corner.getZ() + random.nextInt(16);
        Terrain here = isles.at(x, z);
        if (random.nextInt(1000) >= 1.4 * Grove.at(isles, here, x, z).rocks() * Grove.wildness(here, x, z)) {
            return;
        }
        Rock rock = Grove.rock(here.isle(), random);
        rock(rock, x, z);
        for (int i = random.nextInt(4); rock == Rock.BLOC && i > 0; i--) {
            rock(rock, x + random.nextInt(13) - 6, z + random.nextInt(13) - 6);
        }
    }

    private void rock(Rock rock, int x, int z) {
        Terrain here = isles.at(x, z);
        if (here.port() || here.height() < Archipelago.SEA_LEVEL) {
            return;
        }
        Stone stone = Stone.of(here, isles.clime(here, x, z));
        BlockPos foot = new BlockPos(x, here.height() + 1, z);
        for (Map.Entry<Plant.Cell, Part> cell : rock.grow(random).cells().entrySet()) {
            Plant.Cell at = cell.getKey();
            BlockPos pos = foot.offset(at.x(), at.y(), at.z());
            BlockState state = stone.state(cell.getValue(), random);
            set(pos, state);
            for (int down = 1; at.y() <= 0 && down <= FOOTING && yields(level.getBlockState(pos.below(down))); down++) {
                level.setBlock(pos.below(down), state, Block.UPDATE_CLIENTS);
            }
        }
    }

    // ------------------------------------------------------------------ au ras du sol

    private void shrub(int x, int z) {
        Terrain here = isles.at(x, z);
        Grove grove = Grove.at(isles, here, x, z);
        // Peu d'arbres sur une plage ou un sommet : peu de buissons aussi.
        double much = Math.min(1, 0.2 + grove.trees() / 3) * Grove.wildness(here, x, z) * (1 - 0.6 * isles.stand(here, x, z));
        if (grove.trees() > 0.25 && random.nextDouble() < much && slope(here, x, z) <= Essence.BUISSON.steepest()) {
            plant(random.nextInt(14) == 0 ? Essence.TRONC_COUCHE : Essence.BUISSON, here, x, z);
        }
    }

    private void undergrowth(int x, int z) {
        Terrain here = isles.at(x, z);
        if (here.port() || here.height() < Archipelago.SEA_LEVEL) {
            return;
        }
        Block[] among = Ferns.of(isles.clime(here, x, z));
        // Le désert de Minecraft a déjà ses broussailles.
        if (among.length == 0 || among == Ferns.DESERT && random.nextInt(8) > 0) {
            return;
        }
        BlockState state = among[random.nextInt(among.length)].defaultBlockState();
        // Une touffe, pas un brin perdu.
        for (int i = 0; i < 5; i++) {
            int tx = Math.min(corner.getX() + 15, Math.max(corner.getX(), x + random.nextInt(5) - 2));
            int tz = Math.min(corner.getZ() + 15, Math.max(corner.getZ(), z + random.nextInt(5) - 2));
            BlockPos pos = new BlockPos(tx, isles.at(tx, tz).height() + 1, tz);
            if (!level.isEmptyBlock(pos) || !state.canSurvive(level, pos)) {
                continue;
            }
            if (state.getBlock() instanceof DoublePlantBlock) {
                if (level.isEmptyBlock(pos.above())) {
                    DoublePlantBlock.placeAt(level, state, pos, Block.UPDATE_CLIENTS);
                }
            } else {
                level.setBlock(pos, state, Block.UPDATE_CLIENTS);
            }
        }
    }

    // ------------------------------------------------------------------ poser

    private boolean free(BlockPos pos) {
        BlockState now = level.getBlockState(pos);
        return yields(now) && now.getFluidState().isEmpty() && !now.is(BlockTags.LEAVES);
    }

    private static boolean yields(BlockState now) {
        return now.canBeReplaced() || now.is(BlockTags.LEAVES) || now.is(BlockTags.FLOWERS)
            || now.is(BlockTags.SAPLINGS) || now.is(Blocks.SWEET_BERRY_BUSH) || now.is(Blocks.BAMBOO)
            || now.is(Blocks.BROWN_MUSHROOM) || now.is(Blocks.RED_MUSHROOM) || now.is(Blocks.SNOW)
            || now.is(Blocks.DEAD_BUSH) || now.is(Blocks.MOSS_CARPET);
    }

    private boolean set(BlockPos pos, BlockState state) {
        BlockState now = level.getBlockState(pos);
        if (!yields(now)) {
            return false;
        }
        if (now.getBlock() instanceof DoublePlantBlock) {
            BlockPos half = now.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
            if (level.getBlockState(half).is(now.getBlock())) {
                level.setBlock(half, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        return level.setBlock(pos, state, Block.UPDATE_CLIENTS);
    }

    /** De quoi un arbre est fait. */
    private record Wood(Block log, Block bark, Block leaves, Block shade, boolean creepers) {

        private static final Wood JUNGLE = new Wood(Blocks.JUNGLE_LOG, Blocks.JUNGLE_WOOD, Blocks.JUNGLE_LEAVES,
            Blocks.DARK_OAK_LEAVES, false);
        private static final Wood LIANAS = new Wood(Blocks.JUNGLE_LOG, Blocks.JUNGLE_WOOD, Blocks.JUNGLE_LEAVES,
            Blocks.DARK_OAK_LEAVES, true);
        private static final Wood ACACIA = new Wood(Blocks.ACACIA_LOG, Blocks.ACACIA_WOOD, Blocks.ACACIA_LEAVES,
            Blocks.OAK_LEAVES, false);
        private static final Wood DRAGON = new Wood(Blocks.ACACIA_LOG, Blocks.ACACIA_WOOD, Blocks.AZALEA_LEAVES,
            Blocks.AZALEA_LEAVES, false);
        private static final Wood OAK = new Wood(Blocks.OAK_LOG, Blocks.OAK_WOOD, Blocks.OAK_LEAVES,
            Blocks.DARK_OAK_LEAVES, false);
        private static final Wood WILLOW = new Wood(Blocks.OAK_LOG, Blocks.OAK_WOOD, Blocks.MANGROVE_LEAVES,
            Blocks.OAK_LEAVES, true);
        private static final Wood DARK = new Wood(Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_WOOD, Blocks.DARK_OAK_LEAVES,
            Blocks.DARK_OAK_LEAVES, false);
        private static final Wood BIRCH = new Wood(Blocks.BIRCH_LOG, Blocks.BIRCH_WOOD, Blocks.BIRCH_LEAVES,
            Blocks.BIRCH_LEAVES, false);
        private static final Wood CHERRY = new Wood(Blocks.CHERRY_LOG, Blocks.CHERRY_WOOD, Blocks.CHERRY_LEAVES,
            Blocks.CHERRY_LEAVES, false);
        private static final Wood SPRUCE = new Wood(Blocks.SPRUCE_LOG, Blocks.SPRUCE_WOOD, Blocks.SPRUCE_LEAVES,
            Blocks.SPRUCE_LEAVES, false);
        private static final Wood DEAD = new Wood(Blocks.ACACIA_WOOD, Blocks.ACACIA_WOOD, Blocks.ACACIA_LEAVES,
            Blocks.ACACIA_LEAVES, false);
        private static final Wood FLOWERS = new Wood(Blocks.OAK_LOG, Blocks.OAK_WOOD, Blocks.FLOWERING_AZALEA_LEAVES,
            Blocks.FLOWERING_AZALEA_LEAVES, false);

        static Wood of(Essence essence, Clime clime, Isle isle, Random random) {
            Zone zone = isle == null ? Zone.TEMPERE : isle.flora().zone();
            return switch (essence) {
                case COCOTIER, PALMETTE -> JUNGLE;
                case FROMAGER, BOIS_DE_JUNGLE -> LIANAS;
                case BAOBAB, PARASOL -> ACACIA;
                case DRAGONNIER -> DRAGON;
                case CHENE, VIEUX_CHENE -> OAK;
                case CHENE_NOIR -> DARK;
                case BOULEAU -> BIRCH;
                case SAULE -> WILLOW;
                case CERISIER_PLEUREUR -> CHERRY;
                case CYPRES, PIN_PARASOL, SAPIN, SAPIN_GEANT, PIN_HAUT, PIN_TORDU -> SPRUCE;
                case ARBRE_MORT, BOIS_FLOTTE -> DEAD;
                case BUISSON, TRONC_COUCHE -> switch (clime) {
                    case BOULEAUX, VIEUX_BOULEAUX -> BIRCH;
                    case FORET_SOMBRE -> DARK;
                    case SAVANE, PLATEAU_DE_SAVANE, SAVANE_VENTEUSE -> ACACIA;
                    case FLEURS, CERISIERS, ALPAGE, TOURNESOLS -> random.nextBoolean() ? FLOWERS : OAK;
                    default -> zone == Zone.CHAUD ? random.nextInt(3) == 0 ? OAK : JUNGLE
                        : random.nextInt(3) == 0 ? DARK : zone == Zone.TEMPERE ? OAK : SPRUCE;
                };
            };
        }

        BlockState state(Part part) {
            return switch (part) {
                // Une branche est en écorce des deux bouts : ses cernes trouaient le feuillage.
                case TRONC_X -> along(bark, Direction.Axis.X);
                case TRONC_Z -> along(bark, Direction.Axis.Z);
                case TRONC_Y -> along(log, Direction.Axis.Y);
                case ECORCE -> bark.defaultBlockState();
                case OMBRE -> shade.defaultBlockState();
                default -> leaves.defaultBlockState();
            };
        }
    }

    private static BlockState along(Block log, Direction.Axis axis) {
        return log.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
    }

    /** De quoi un rocher est fait : la pierre de son île, moussue là où il pleut. */
    private record Stone(Block... among) {

        static Stone of(Terrain here, Clime clime) {
            Isle isle = here.isle();
            if (isle != null && (isle.kind() == IsleKind.VOLCAN || isle.kind() == IsleKind.CALDEIRA)) {
                return new Stone(Blocks.BLACKSTONE, Blocks.SMOOTH_BASALT, Blocks.SMOOTH_BASALT, Blocks.TUFF);
            }
            if (isle != null && isle.flora().baked()) {
                return clime == Clime.DESERT || clime == Clime.RIVAGE
                    ? new Stone(Blocks.SANDSTONE, Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE)
                    : new Stone(Blocks.TERRACOTTA, Blocks.ORANGE_TERRACOTTA, Blocks.TERRACOTTA);
            }
            return switch (clime) {
                case JUNGLE, JUNGLE_CLAIRE, FORET, FORET_SOMBRE, VIEUX_EPICEAS, VIEUX_PINS, MARECAGE, TAIGA, LANDES ->
                    new Stone(Blocks.STONE, Blocks.MOSSY_COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.COBBLESTONE,
                        Blocks.ANDESITE);
                default -> new Stone(Blocks.STONE, Blocks.STONE, Blocks.ANDESITE, Blocks.COBBLESTONE);
            };
        }

        BlockState state(Part part, Random random) {
            return part == Part.TRONC_Y ? along(Blocks.BASALT, Direction.Axis.Y)
                : among[random.nextInt(among.length)].defaultBlockState();
        }
    }

    /** Ce qui pousse au pied des arbres, en plus des herbes de Minecraft. */
    private static final class Ferns {

        private static final Block[] NONE = {};
        private static final Block[] JUNGLE = {Blocks.FERN, Blocks.LARGE_FERN, Blocks.LARGE_FERN, Blocks.AZALEA,
            Blocks.FLOWERING_AZALEA, Blocks.MOSS_CARPET};
        private static final Block[] WOODS = {Blocks.FERN, Blocks.LARGE_FERN, Blocks.TALL_GRASS, Blocks.MOSS_CARPET,
            Blocks.LILY_OF_THE_VALLEY};
        private static final Block[] MEADOW = {Blocks.TALL_GRASS, Blocks.TALL_GRASS, Blocks.GRASS, Blocks.GRASS,
            Blocks.GRASS, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.ROSE_BUSH, Blocks.LILAC};
        private static final Block[] SAVANNA = {Blocks.TALL_GRASS, Blocks.TALL_GRASS, Blocks.GRASS};
        private static final Block[] SWAMP = {Blocks.LARGE_FERN, Blocks.TALL_GRASS, Blocks.BLUE_ORCHID, Blocks.FERN};
        private static final Block[] PINES = {Blocks.FERN, Blocks.LARGE_FERN, Blocks.FERN, Blocks.SWEET_BERRY_BUSH,
            Blocks.MOSS_CARPET};
        private static final Block[] DESERT = {Blocks.DEAD_BUSH};

        static Block[] of(Clime clime) {
            return switch (clime) {
                case JUNGLE, JUNGLE_CLAIRE, BAMBOUS -> JUNGLE;
                case FORET, FORET_SOMBRE, BOULEAUX, VIEUX_BOULEAUX -> WOODS;
                case PRAIRIE, TOURNESOLS, FLEURS, ALPAGE, CERISIERS -> MEADOW;
                case SAVANE, PLATEAU_DE_SAVANE, SAVANE_VENTEUSE -> SAVANNA;
                case MARECAGE, MANGROVE -> SWAMP;
                case TAIGA, VIEUX_EPICEAS, VIEUX_PINS, LANDES -> PINES;
                case DESERT, MESA, MESA_ERODEE -> DESERT;
                default -> NONE;
            };
        }
    }
}
