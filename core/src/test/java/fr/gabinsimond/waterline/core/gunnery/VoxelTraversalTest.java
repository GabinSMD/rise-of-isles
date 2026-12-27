package fr.gabinsimond.waterline.core.gunnery;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class VoxelTraversalTest {

    private static VoxelTraversal.Voxel v(int x, int y, int z) {
        return new VoxelTraversal.Voxel(x, y, z);
    }

    private static List<VoxelTraversal.Voxel> voxels(List<VoxelTraversal.Crossing> crossings) {
        return crossings.stream().map(VoxelTraversal.Crossing::voxel).toList();
    }

    @Test
    void alongAnAxis() {
        List<VoxelTraversal.Crossing> c = VoxelTraversal.traverse(
            new Vec3(0.5, 0.5, 0.5), new Vec3(3.5, 0.5, 0.5));
        assertEquals(List.of(v(0, 0, 0), v(1, 0, 0), v(2, 0, 0), v(3, 0, 0)), voxels(c));
        assertEquals(0.0, c.get(0).entry(), 1e-12);
        assertEquals(0.5, c.get(1).entry(), 1e-12);
        assertEquals(1.5, c.get(1).exit(), 1e-12);
        assertEquals(3.0, c.get(3).exit(), 1e-12);
        assertEquals(-1, c.get(1).normalX(), "on entre par la face ouest");
    }

    @Test
    void theFirstVoxelHasNoEntryFace() {
        VoxelTraversal.Crossing first = VoxelTraversal.traverse(
            new Vec3(0.5, 0.5, 0.5), new Vec3(3.5, 0.5, 0.5)).get(0);
        assertEquals(0, first.normalX());
        assertEquals(0, first.normalY());
        assertEquals(0, first.normalZ());
    }

    @Test
    void backwardsTheNormalFlips() {
        List<VoxelTraversal.Crossing> c = VoxelTraversal.traverse(
            new Vec3(3.5, 0.5, 0.5), new Vec3(0.5, 0.5, 0.5));
        assertEquals(List.of(v(3, 0, 0), v(2, 0, 0), v(1, 0, 0), v(0, 0, 0)), voxels(c));
        assertEquals(1, c.get(1).normalX());
    }

    @Test
    void diagonallyEveryCrossedVoxelIsVisited() {
        // y = 0,5 + 0,5·(x − 0,5) : coupe x=1 à y=0,75, puis y=1 à x=1,5, puis x=2 à y=1,25
        List<VoxelTraversal.Crossing> c = VoxelTraversal.traverse(
            new Vec3(0.5, 0.5, 0.5), new Vec3(2.5, 1.5, 0.5));
        assertEquals(List.of(v(0, 0, 0), v(1, 0, 0), v(1, 1, 0), v(2, 1, 0)), voxels(c));
        assertEquals(-1, c.get(2).normalY(), "on entre en (1,1,0) par le dessous");
    }

    @Test
    void negativeCoordinatesFloorCorrectly() {
        List<VoxelTraversal.Crossing> c = VoxelTraversal.traverse(
            new Vec3(-0.5, 0.5, 0.5), new Vec3(0.5, 0.5, 0.5));
        assertEquals(List.of(v(-1, 0, 0), v(0, 0, 0)), voxels(c));
    }

    @Test
    void aZeroLengthSegmentIsOneVoxel() {
        List<VoxelTraversal.Crossing> c = VoxelTraversal.traverse(
            new Vec3(2.2, 3.3, 4.4), new Vec3(2.2, 3.3, 4.4));
        assertEquals(List.of(v(2, 3, 4)), voxels(c));
    }

    @Test
    void lengthsAddUpToTheSegment() {
        Vec3 from = new Vec3(0.1, 0.7, 0.3);
        Vec3 to = new Vec3(4.9, -2.2, 3.8);
        List<VoxelTraversal.Crossing> c = VoxelTraversal.traverse(from, to);
        double total = c.stream().mapToDouble(x -> x.exit() - x.entry()).sum();
        assertEquals(to.minus(from).length(), total, 1e-9);
    }
}
