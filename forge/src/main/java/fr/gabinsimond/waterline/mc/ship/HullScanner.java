package fr.gabinsimond.waterline.mc.ship;

import fr.gabinsimond.waterline.core.HullGrid;
import fr.gabinsimond.waterline.core.Watertightness;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.hands.Scars;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.ServerShip;

/**
 * Convertit les blocs d'un navire en grille d'occupation.
 *
 * <p><strong>Thread serveur uniquement.</strong> Lire un {@code BlockState} depuis un autre
 * thread est une course de données ; c'est précisément pourquoi le balayage produit une copie
 * que le worker exploitera ensuite tranquillement.
 *
 * <p>La grille reçoit deux voxels de marge autour de l'AABB du navire. La marge n'est pas
 * décorative : {@code VoxelClassifier} remplit la mer depuis le bord de la grille, et sans
 * air autour de la coque il n'y aurait pas de mer d'où partir.
 */
public final class HullScanner {

    /** Au-delà, on refuse de balayer et on le dit dans le journal (§8.4, navire géant). */
    public static final int MAX_VOXELS = 400_000;

    private static final int MARGIN = 2;

    private HullScanner() {}

    /**
     * La coque, ou {@code null} si on ne peut pas s'y fier.
     *
     * <p>Au réveil d'un navire, la boîte rendue par Valkyrien Skies est parfois fausse : un seul
     * bloc pour une coque de 13 × 22 × 38. Une coque vide, ou qui se poursuit hors de sa boîte,
     * est donc refusée : la porter reviendrait à couler un navire sain.
     */
    public static HullSnapshot scan(ServerLevel level, ServerShip ship, double waterY) {
        AABBic aabb = ship.getShipAABB();
        if (aabb == null) {
            return null;
        }

        int sizeX = aabb.maxX() - aabb.minX() + 1 + 2 * MARGIN;
        int sizeY = aabb.maxY() - aabb.minY() + 1 + 2 * MARGIN;
        int sizeZ = aabb.maxZ() - aabb.minZ() + 1 + 2 * MARGIN;
        if (sizeX <= 0 || sizeY <= 0 || sizeZ <= 0) {
            return null;
        }

        long voxels = (long) sizeX * sizeY * sizeZ;
        if (voxels > MAX_VOXELS) {
            Waterline.LOGGER.warn(
                "Navire {} trop grand pour Waterline : {} voxels (limite {})",
                ship.getId(), voxels, MAX_VOXELS);
            return null;
        }

        HullGrid grid = new HullGrid(
            aabb.minX() - MARGIN, aabb.minY() - MARGIN, aabb.minZ() - MARGIN,
            sizeX, sizeY, sizeZ);

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = aabb.minY(); y <= aabb.maxY(); y++) {
            for (int z = aabb.minZ(); z <= aabb.maxZ(); z++) {
                for (int x = aabb.minX(); x <= aabb.maxX(); x++) {
                    cursor.set(x, y, z);
                    if (isHull(level, cursor)) {
                        grid.setSolid(x, y, z, true);
                    }
                }
            }
        }
        if (grid.solidIndices().length == 0 || overflows(level, aabb)) {
            return null;
        }
        int[] wounds = Scars.of(level, ship.getId()).stream()
            .mapToInt(pos -> grid.index(pos.getX(), pos.getY(), pos.getZ())).filter(cell -> cell >= 0).toArray();
        return new HullSnapshot(grid, ship.getId(), waterY, wounds);
    }

    /** Vrai si un bloc de coque touche la boîte par l'extérieur. */
    private static boolean overflows(ServerLevel level, AABBic box) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = box.minY() - 1; y <= box.maxY() + 1; y++) {
            boolean lid = y < box.minY() || y > box.maxY();
            for (int z = box.minZ() - 1; z <= box.maxZ() + 1; z++) {
                boolean side = lid || z < box.minZ() || z > box.maxZ();
                // Au milieu d'une tranche, seuls les deux bouts de la rangée sont dehors.
                int step = side ? 1 : box.maxX() - box.minX() + 2;
                for (int x = box.minX() - 1; x <= box.maxX() + 1; x += step) {
                    if (isHull(level, cursor.set(x, y, z))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Un bloc compte comme coque s'il est un obstacle réel à l'eau, voir {@link Watertightness}.
     *
     * <p>Seule sa forme solide compte. Un liquide n'en a pas : l'eau embarquée ne fait donc jamais
     * cloison. Un escalier gorgé d'eau en garde une, et reste un morceau de coque.
     */
    private static boolean isHull(ServerLevel level, BlockPos pos) {
        BlockState state = ShipBlocks.at(level, pos);
        if (state.isAir()) {
            return false;
        }
        if (state.is(PortRegistry.CRATE.get())) {
            return false; // de la cargaison : la cale garde sa place, et se remplit autour
        }
        if (state.isCollisionShapeFullBlock(level, pos)) {
            return true; // le cas de presque tous les blocs, et sa réponse est déjà en cache
        }
        VoxelShape shape = state.getCollisionShape(level, pos);
        if (shape.isEmpty()) {
            return false;
        }
        boolean closesAFace = false;
        for (Direction direction : Direction.values()) {
            closesAFace |= Block.isFaceFull(shape, direction);
        }
        double volume = 0.0;
        for (AABB part : shape.toAabbs()) {
            volume += part.getXsize() * part.getYsize() * part.getZsize();
        }
        boolean opened = (state.getBlock() instanceof DoorBlock
                || state.getBlock() instanceof TrapDoorBlock)
            && state.getValue(BlockStateProperties.OPEN);
        return Watertightness.holdsWater(closesAFace, volume, opened);
    }
}
