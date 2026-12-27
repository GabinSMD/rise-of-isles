package fr.gabinsimond.waterline.mc.ship;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.valkyrienskies.core.api.ships.ServerShip;

/**
 * Lit les blocs d'un navire sans jamais faire charger un morceau de monde.
 *
 * <p>Sans joueur à proximité, Valkyrien Skies garde un navire « chargé » alors que ses morceaux
 * ne le sont plus. {@code getBlockState} les rappelle alors du disque, thread serveur à l'arrêt,
 * le jeu les relâche aussitôt, et tout recommence au passage suivant : un serveur vide tournait à
 * la moitié de sa vitesse, jusqu'à se figer plus d'une minute.
 */
public final class ShipBlocks {

    private ShipBlocks() {}

    /**
     * Vrai si tous les morceaux qui portent des blocs du navire sont en mémoire.
     *
     * <p>Un navire à moitié lu serait éventré : mieux vaut garder la dernière lecture.
     */
    public static boolean awake(ServerLevel level, ServerShip ship) {
        ServerChunkCache chunks = level.getChunkSource();
        boolean[] awake = {true};
        ship.getActiveChunksSet().forEach((x, z) ->
            awake[0] = awake[0] && chunks.getChunkNow(x, z) != null);
        return awake[0];
    }

    /**
     * Le bloc à cet endroit, ou de l'air si le morceau n'est pas en mémoire.
     *
     * <p>À n'appeler que sur un navire {@link #awake} : un morceau absent y est un morceau où le
     * navire n'a aucun bloc.
     */
    public static BlockState at(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk == null ? Blocks.AIR.defaultBlockState() : chunk.getBlockState(pos);
    }
}
