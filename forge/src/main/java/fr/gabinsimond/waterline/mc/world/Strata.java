package fr.gabinsimond.waterline.mc.world;

import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.core.world.Ground;
import fr.gabinsimond.waterline.core.world.IsleKind;
import fr.gabinsimond.waterline.core.world.Terrain;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** De quoi est fait le sol : un bloc pour chaque profondeur sous la surface. */
final class Strata {

    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState DEEPSLATE = Blocks.DEEPSLATE.defaultBlockState();
    private static final BlockState BEDROCK = Blocks.BEDROCK.defaultBlockState();

    private static final Block[] QUAY = {Blocks.COBBLESTONE, Blocks.STONE_BRICKS,
        Blocks.COBBLESTONE, Blocks.ANDESITE, Blocks.CRACKED_STONE_BRICKS, Blocks.GRAVEL};
    private static final Block[] SHINGLE = {Blocks.GRAVEL, Blocks.STONE, Blocks.ANDESITE,
        Blocks.GRAVEL, Blocks.COBBLESTONE};
    private static final Block[] ASH = {Blocks.BASALT, Blocks.BLACKSTONE, Blocks.SMOOTH_BASALT,
        Blocks.TUFF, Blocks.BLACKSTONE};
    private static final Block[] MIRE = {Blocks.MUD, Blocks.MUD, Blocks.GRASS_BLOCK,
        Blocks.MUDDY_MANGROVE_ROOTS};
    private static final Block[] CINDER = {Blocks.TUFF, Blocks.GRAVEL, Blocks.TUFF, Blocks.COARSE_DIRT,
        Blocks.BASALT};
    private static final Block[] NEEDLES = {Blocks.PODZOL, Blocks.PODZOL, Blocks.GRASS_BLOCK,
        Blocks.COARSE_DIRT};
    private static final Block[] HUMUS = {Blocks.PODZOL, Blocks.COARSE_DIRT, Blocks.PODZOL, Blocks.MOSS_BLOCK,
        Blocks.ROOTED_DIRT};
    private static final Block[] MOSS = {Blocks.MOSS_BLOCK, Blocks.MOSS_BLOCK, Blocks.GRASS_BLOCK, Blocks.PODZOL};
    private static final Block[] DRY = {Blocks.COARSE_DIRT, Blocks.GRASS_BLOCK, Blocks.COARSE_DIRT, Blocks.ROOTED_DIRT};
    /** Les couches d'une butte, de bas en haut. */
    private static final Block[] CLAY = {Blocks.TERRACOTTA, Blocks.TERRACOTTA, Blocks.ORANGE_TERRACOTTA,
        Blocks.ORANGE_TERRACOTTA, Blocks.TERRACOTTA, Blocks.YELLOW_TERRACOTTA, Blocks.RED_TERRACOTTA,
        Blocks.TERRACOTTA, Blocks.WHITE_TERRACOTTA, Blocks.BROWN_TERRACOTTA};
    /** Les bancs qu'une falaise laisse voir, de bas en haut. */
    private static final Block[] CRAG = {Blocks.STONE, Blocks.STONE, Blocks.STONE, Blocks.ANDESITE, Blocks.ANDESITE,
        Blocks.TUFF, Blocks.COBBLESTONE};
    private static final Block[] SCREE = {Blocks.GRAVEL, Blocks.COBBLESTONE, Blocks.GRAVEL, Blocks.ANDESITE,
        Blocks.COARSE_DIRT};
    private static final Block[] CLIFF = {Blocks.STONE, Blocks.STONE, Blocks.ANDESITE, Blocks.STONE,
        Blocks.DIORITE, Blocks.STONE, Blocks.TUFF};

    private Strata() {}

    static BlockState at(Terrain here, Ground ground, int x, int y, int z) {
        int minY = ArchipelGenerator.MIN_Y;
        if (y <= minY + 4 && y <= minY + (int) (Mth.getSeed(x, y, z) >>> 16 & 3)) {
            return BEDROCK;
        }
        int depth = here.height() - y;
        BlockState skin = depth < 7 ? skin(ground, depth, x, y, z) : null;
        return skin != null ? skin : rock(here, x, y, z);
    }

    private static BlockState skin(Ground ground, int depth, int x, int y, int z) {
        return switch (ground) {
            case HERBE -> depth == 0 ? Blocks.GRASS_BLOCK.defaultBlockState()
                : depth < 4 ? Blocks.DIRT.defaultBlockState() : null;
            case SABLE, FOND_SABLE -> depth < 4 ? Blocks.SAND.defaultBlockState()
                : Blocks.SANDSTONE.defaultBlockState();
            case GALETS -> depth < 3 ? pick(SHINGLE, x, z, 5) : null;
            case BASALTE -> pick(ASH, x, z, 4);
            case BOUE -> depth == 0 ? pick(MIRE, x, z, 4) : depth < 4
                ? Blocks.MUD.defaultBlockState() : null;
            case LAVE -> depth < 3 ? Blocks.MAGMA_BLOCK.defaultBlockState()
                : Blocks.BLACKSTONE.defaultBlockState();
            case QUAI -> depth == 0 ? pick(QUAY, x, z, 1) : depth < 5
                ? Blocks.COBBLESTONE.defaultBlockState() : null;
            case FOND_VASE -> depth < 3 ? Blocks.GRAVEL.defaultBlockState() : null;
            case NEIGE -> depth < 3 ? Blocks.SNOW_BLOCK.defaultBlockState() : null;
            case CENDRE -> depth < 4 ? pick(CINDER, x, z, 4) : null;
            case PODZOL -> depth == 0 ? pick(NEEDLES, x, z, 3)
                : depth < 4 ? Blocks.DIRT.defaultBlockState() : null;
            case MYCELIUM -> depth == 0 ? Blocks.MYCELIUM.defaultBlockState()
                : depth < 4 ? Blocks.DIRT.defaultBlockState() : null;
            case SEL -> depth == 0 ? Blocks.CALCITE.defaultBlockState() : depth < 4
                ? Blocks.SAND.defaultBlockState() : Blocks.SANDSTONE.defaultBlockState();
            case SABLE_ROUGE -> depth < 2 ? Blocks.RED_SAND.defaultBlockState() : null;
            case HUMUS -> soil(HUMUS, depth, x, z);
            case MOUSSE -> soil(MOSS, depth, x, z);
            case TERRE_SECHE -> soil(DRY, depth, x, z);
            case COULEE -> depth < 2 ? Blocks.MAGMA_BLOCK.defaultBlockState() : Blocks.BLACKSTONE.defaultBlockState();
            case ROCHE_MELEE -> pick(CRAG, x + y, z + y / 2, 5);
            case EBOULIS -> depth < 3 ? pick(SCREE, x, z, 3) : null;
            case ROCHE, TERRE_CUITE -> null;
        };
    }

    private static BlockState soil(Block[] among, int depth, int x, int z) {
        return depth == 0 ? pick(among, x, z, 3) : depth < 4 ? Blocks.DIRT.defaultBlockState() : null;
    }

    private static BlockState rock(Terrain here, int x, int y, int z) {
        if (y < 0 || y < 8 && (Mth.getSeed(x, y, z) >>> 16 & 7) >= y) {
            return DEEPSLATE;
        }
        if (y > Archipelago.SEA_LEVEL - 12 && here.isle() != null) {
            IsleKind kind = here.isle().kind();
            if (here.isle().flora().baked()) {
                return CLAY[Math.floorMod(y + (x + z) / 40, CLAY.length)].defaultBlockState();
            }
            if (kind == IsleKind.VOLCAN || kind == IsleKind.CALDEIRA) {
                return pick(ASH, x + y, z - y, 5);
            }
            if (kind == IsleKind.FALAISES || kind == IsleKind.AIGUILLES || kind == IsleKind.LANDES) {
                // Des bancs un peu inclinés, épais de trois blocs.
                return CLIFF[Math.floorMod((y * 6 + x + z / 2) / 18, CLIFF.length)].defaultBlockState();
            }
        }
        return STONE;
    }

    /** Un bloc par tache de quelques blocs, avec un grain dessus : ni damier, ni bruit pur. */
    private static BlockState pick(Block[] among, int x, int z, int patch) {
        long grain = Mth.getSeed(x, 7, z) >>> 16;
        int px = Math.floorDiv(x + (int) (grain & 3), patch);
        int pz = Math.floorDiv(z + (int) (grain >>> 2 & 3), patch);
        return among[(int) Math.floorMod(Mth.getSeed(px, 3, pz) >>> 16, (long) among.length)]
            .defaultBlockState();
    }
}
