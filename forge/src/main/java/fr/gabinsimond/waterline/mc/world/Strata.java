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
    /** Les bancs qu'une falaise laisse voir, de bas en haut. */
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
            case ROCHE -> null;
        };
    }

    private static BlockState rock(Terrain here, int x, int y, int z) {
        if (y < 0 || y < 8 && (Mth.getSeed(x, y, z) >>> 16 & 7) >= y) {
            return DEEPSLATE;
        }
        if (y > Archipelago.SEA_LEVEL - 12 && here.isle() != null) {
            IsleKind kind = here.isle().name().kind();
            if (kind == IsleKind.VOLCAN) {
                return pick(ASH, x + y, z - y, 5);
            }
            if (kind == IsleKind.FALAISES || kind == IsleKind.AIGUILLES) {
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
