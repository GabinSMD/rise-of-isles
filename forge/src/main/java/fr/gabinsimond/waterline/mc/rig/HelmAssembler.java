package fr.gabinsimond.waterline.mc.rig;

import fr.gabinsimond.waterline.core.Berthing;
import fr.gabinsimond.waterline.mc.port.HavenGuard;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4dc;
import org.joml.Vector3d;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/**
 * Rassemble la structure attachée à une barre, et la rend au monde quand on la désassemble.
 *
 * <p>Le parcours s'étend de proche en proche depuis la barre. Si la coque touche encore le sol,
 * il avalerait l'île entière : la limite l'arrête. Le message qui l'accompagne est aussi
 * important que la limite elle-même — sans lui, le joueur ne saurait pas qu'il doit détacher sa
 * coque.
 *
 * <p><strong>On saute les blocs de liquide, jamais les blocs immergés.</strong> La nuance décide
 * du sort de la moitié d'un bateau : {@code getFluidState()} n'est pas vide pour une dalle, un
 * escalier ou une trappe <em>waterlogged</em>, et une coque posée dans l'eau en est couverte. Les
 * écarter coupait le parcours au premier d'entre eux, et tout ce qui se trouvait derrière restait
 * à quai. Le test porte donc sur le bloc lui-même, pas sur ce qu'il contient.
 */
public final class HelmAssembler {

    private HelmAssembler() {}

    /** Au-delà, on considère que la structure touche le décor. */
    public static final int DEFAULT_LIMIT = 4096;

    public static Optional<Set<BlockPos>> gather(ServerLevel level, BlockPos helm, int limit) {
        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        seen.add(helm.immutable());
        queue.add(helm.immutable());

        while (!queue.isEmpty()) {
            BlockPos current = queue.poll();
            for (Direction direction : Direction.values()) {
                BlockPos next = current.relative(direction);
                if (seen.contains(next)) {
                    continue;
                }
                BlockState state = level.getBlockState(next);
                if (state.isAir() || state.getBlock() instanceof LiquidBlock) {
                    continue;
                }
                if (seen.size() >= limit || state.is(PortRegistry.BOARD.get())
                        || HavenGuard.built(level, next)) {
                    // Trop grande, ou reliée à un port, son tableau ou ses bâtiments : elle touche le décor. Sans
                    // ce second cas, une coque collée au quai partirait en mer avec le port.
                    return Optional.empty();
                }
                seen.add(next.immutable());
                queue.add(next.immutable());
            }
        }
        return Optional.of(seen);
    }

    /**
     * Rend les blocs du navire au monde, puis supprime le navire.
     *
     * <p>Refuse si le navire penche ou s'il n'est pas près d'un des quatre caps droits : la grille
     * du monde ne connaît pas les diagonales. Dans la tolérance, {@link Berthing} l'aligne
     * exactement.
     *
     * @return vide si c'est fait, sinon ce que le joueur doit corriger
     */
    public static Optional<String> disassemble(ServerLevel level, LoadedServerShip ship) {
        Matrix4dc toWorld = ship.getTransform().getShipToWorld();
        double heel = Berthing.heelDegrees(toWorld.m11());
        if (heel > Berthing.MAX_HEEL) {
            return Optional.of(String.format(
                "Impossible : le navire penche de %.0f°. Redressez-le.", heel));
        }
        double turn = Berthing.turnDegrees(toWorld.m00(), toWorld.m02());
        double error = Berthing.headingError(turn);
        if (error > Berthing.MAX_HEADING_ERROR) {
            return Optional.of(String.format(
                "Impossible : le navire est de travers de %.0f°. "
                    + "Amenez-le face au nord, à l'est, au sud ou à l'ouest.", error));
        }
        AABBic box = ship.getShipAABB();
        if (box == null) {
            return Optional.of("Impossible : le navire n'est pas entièrement chargé.");
        }

        int x = Math.floorDiv(box.minX() + box.maxX(), 2);
        int y = Math.floorDiv(box.minY() + box.maxY(), 2);
        int z = Math.floorDiv(box.minZ() + box.maxZ(), 2);
        Vector3d seen = toWorld.transformPosition(new Vector3d(x + 0.5, y + 0.5, z + 0.5));
        Berthing berth = new Berthing(Berthing.nearestQuarter(turn), x, y, z,
            (int) Math.floor(seen.x), (int) Math.floor(seen.y), (int) Math.floor(seen.z));
        return WorldRestorer.restore(level, ship, berth) ? Optional.empty()
            : Optional.of("Impossible : la place est prise. Dégagez les blocs autour du navire.");
    }
}
