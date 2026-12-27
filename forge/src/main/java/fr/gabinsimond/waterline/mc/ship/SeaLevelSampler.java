package fr.gabinsimond.waterline.mc.ship;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.material.FluidState;
import org.joml.primitives.AABBdc;
import org.valkyrienskies.core.api.ships.ServerShip;

/**
 * Trouve l'altitude de la surface de l'eau autour d'un navire.
 *
 * <p>La spec (§8.4) refuse de coder en dur {@code y = 63} : une rivière, un lac ou un océan
 * modifié n'ont aucune raison d'y être. On sonde donc la colonne au centre de l'AABB monde du
 * navire, du haut vers le bas, et on retient le premier fluide rencontré.
 *
 * <p>Renvoie {@link Double#NaN} si le navire ne touche pas d'eau — un navire volant ou posé à
 * terre ne reçoit alors aucune force de compartiment, ce qui est la dégradation voulue.
 */
public final class SeaLevelSampler {

    private SeaLevelSampler() {}

    /** Vrai si la colonne sondée est en mémoire : sonder ne doit jamais charger le monde. */
    public static boolean awake(ServerLevel level, ServerShip ship) {
        AABBdc aabb = ship.getWorldAABB();
        return aabb == null || level.getChunkSource().getChunkNow(
            (int) Math.floor((aabb.minX() + aabb.maxX()) * 0.5) >> 4,
            (int) Math.floor((aabb.minZ() + aabb.maxZ()) * 0.5) >> 4) != null;
    }

    public static double sample(ServerLevel level, ServerShip ship) {
        AABBdc aabb = ship.getWorldAABB();
        if (aabb == null) {
            return Double.NaN;
        }
        int x = (int) Math.floor((aabb.minX() + aabb.maxX()) * 0.5);
        int z = (int) Math.floor((aabb.minZ() + aabb.maxZ()) * 0.5);

        int top = (int) Math.ceil(aabb.maxY());
        int bottom = Math.max(level.getMinBuildHeight(), (int) Math.floor(aabb.minY()) - 8);

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = top; y >= bottom; y--) {
            cursor.set(x, y, z);
            FluidState fluid = level.getFluidState(cursor);
            if (!fluid.isEmpty()) {
                // getHeight donne la hauteur réelle de la nappe dans le bloc : une source
                // pleine vaut ~0,89, ce qui place la surface juste sous le sommet du bloc.
                return y + fluid.getHeight(level, cursor);
            }
        }
        return Double.NaN;
    }
}
