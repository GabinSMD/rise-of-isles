package fr.gabinsimond.waterline.mc.hands;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Ce que les navires ont perdu au combat, pour que l'équipage sache quoi remettre. Ce qu'un joueur casse lui-même n'y est
 * pas : personne ne rebâtit derrière lui.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Scars {

    private Scars() {}

    /** À appeler juste avant qu'un coup arrache ce bloc. Sans effet hors d'un navire. */
    public static void note(ServerLevel level, BlockPos pos) {
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, pos);
        if (ship == null) {
            return;
        }
        BlockState was = level.getBlockState(pos);
        BlockState back = restored(level, pos, was);
        if (back != null) {
            HandsLedger.of(level.getServer()).wound(ship.getId(), pos, back);
        }
    }

    /** Là où un coup a arraché un bloc de muraille ou de pont à ce navire. Ce qui est rebouché peut y figurer encore. */
    public static List<BlockPos> of(ServerLevel level, long ship) {
        return HandsLedger.of(level.getServer()).woundsOf(ship).entrySet().stream()
            .filter(hole -> !hole.getValue().is(WaterlineBlocks.SAIL.get())).map(Map.Entry::getKey).toList();
    }

    /** Ce qu'on remettra : le même bois, la même toile, ou des planches à la place d'une autre muraille. */
    private static BlockState restored(ServerLevel level, BlockPos pos, BlockState was) {
        if (was.is(WaterlineBlocks.SAIL.get()) || was.is(WaterlineBlocks.YARD.get()) || was.is(WaterlineBlocks.MAST.get())
                || was.is(BlockTags.PLANKS) || was.is(BlockTags.LOGS) || was.is(BlockTags.WOODEN_SLABS)
                || was.is(BlockTags.WOODEN_STAIRS) || was.is(BlockTags.WOODEN_FENCES)) {
            return was;
        }
        return !was.hasBlockEntity() && was.isCollisionShapeFullBlock(level, pos) ? Blocks.OAK_PLANKS.defaultBlockState() : null;
    }

    /** Après la garde des ports, qui a déjà retiré ce que l'explosion ne casse pas. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (event.getLevel() instanceof ServerLevel level) {
            event.getAffectedBlocks().forEach(pos -> note(level, pos));
        }
    }
}
