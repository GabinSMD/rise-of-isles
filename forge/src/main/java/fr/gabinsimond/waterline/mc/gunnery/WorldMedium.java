package fr.gabinsimond.waterline.mc.gunnery;

import fr.gabinsimond.waterline.core.gunnery.BlockMedium;
import fr.gabinsimond.waterline.core.gunnery.Material;
import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import fr.gabinsimond.waterline.mc.port.HavenGuard;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Les blocs vus du boulet.
 *
 * <p>Un navire se perce, la terre non : aucun tir ne creuse une île ni ne démolit un quai. Un navire
 * à quai non plus. Les bâtiments d'une île ne craignent le canon que pendant sa bataille.
 */
final class WorldMedium implements BlockMedium {

    private final ServerLevel level;
    private final Predicate<BlockPos> breakable;
    private final Predicate<BlockPos> dry;

    private WorldMedium(ServerLevel level, Predicate<BlockPos> breakable, Predicate<BlockPos> dry) {
        this.level = level;
        this.breakable = breakable;
        this.dry = dry;
    }

    /** Les blocs d'un navire, en coordonnées de chantier. */
    static WorldMedium ship(ServerLevel level) {
        return new WorldMedium(level, pos -> true, pos -> false);
    }

    /**
     * Le monde.
     *
     * @param dry les cases à l'intérieur d'un navire : la mer y est toujours dans les blocs du
     *            monde, mais pas pour le joueur, et elle ne doit pas freiner le boulet dans la cale
     * @param breakable les blocs du monde que ce tir peut casser
     */
    static WorldMedium land(ServerLevel level, Predicate<BlockPos> dry,
                            Predicate<BlockPos> breakable) {
        return new WorldMedium(level, breakable, dry);
    }

    @Override
    public Material at(int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return Material.AIR;
        }
        if (state.is(WaterlineBlocks.SAIL.get())) {
            return Material.SAIL;
        }
        if (state.getCollisionShape(level, pos).isEmpty()) {
            return state.getFluidState().is(FluidTags.WATER) && !dry.test(pos)
                ? Material.WATER : Material.AIR;
        }
        float hardness = state.getDestroySpeed(level, pos);
        if (hardness < 0 || HavenGuard.safe(level, pos) || !breakable.test(pos)) {
            return Material.UNBREAKABLE;
        }
        return state.is(WaterlineBlocks.MAST.get()) || state.is(WaterlineBlocks.YARD.get())
            ? Material.rigging(hardness) : Material.solid(hardness);
    }
}
