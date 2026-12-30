package fr.gabinsimond.waterline.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Regroupe les cellules classées en compartiments et en brèches par connexité. */
public final class CompartmentDetector {

    private CompartmentDetector() {}

    public static List<Compartment> detect(HullGrid grid, int sealRadius) {
        return detect(grid, sealRadius, new int[0]);
    }

    /** @param wounds voir {@link VoxelClassifier#classify(HullGrid, int, int[])} */
    public static List<Compartment> detect(HullGrid grid, int sealRadius, int[] wounds) {
        Classification c = VoxelClassifier.classify(grid, sealRadius, wounds);
        VoxelClass[] classes = c.classes();
        boolean[] breachMask = c.breachMask();

        boolean[] torn = new boolean[grid.volume()];
        for (int cell : wounds) {
            torn[cell] = true;
        }

        boolean[] visited = new boolean[grid.volume()];
        List<Compartment> result = new ArrayList<>();

        for (int start = 0; start < classes.length; start++) {
            if (classes[start] != VoxelClass.INTERIOR || visited[start]) {
                continue;
            }
            List<Integer> members = component(grid, classes, visited, start, VoxelClass.INTERIOR);
            result.add(build(grid, members, breachMask, torn));
        }
        return result;
    }

    /** Composante connexe 6-connexe des cellules de classe {@code want}. */
    private static List<Integer> component(HullGrid grid, VoxelClass[] classes, boolean[] visited,
                                           int start, VoxelClass want) {
        List<Integer> members = new ArrayList<>();
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        queue.add(start);
        visited[start] = true;
        while (!queue.isEmpty()) {
            int i = queue.poll();
            members.add(i);
            int x = grid.xOf(i);
            int y = grid.yOf(i);
            int z = grid.zOf(i);
            for (int d = 0; d < Morphology.neighbourCount(); d++) {
                int ni = grid.index(x + Morphology.dx(d), y + Morphology.dy(d), z + Morphology.dz(d));
                if (ni < 0 || visited[ni] || classes[ni] != want) {
                    continue;
                }
                visited[ni] = true;
                queue.add(ni);
            }
        }
        return members;
    }

    private static Compartment build(HullGrid grid, List<Integer> members, boolean[] breachMask, boolean[] torn) {
        int[] voxels = members.stream().mapToInt(Integer::intValue).toArray();

        double sx = 0;
        double sy = 0;
        double sz = 0;
        int sumpX = Integer.MAX_VALUE;
        int sumpY = Integer.MAX_VALUE;
        int sumpZ = Integer.MAX_VALUE;
        for (int i : voxels) {
            int x = grid.xOf(i);
            int y = grid.yOf(i);
            int z = grid.zOf(i);
            sx += x + 0.5;
            sy += y + 0.5;
            sz += z + 0.5;
            if (y < sumpY || (y == sumpY && (x < sumpX || (x == sumpX && z < sumpZ)))) {
                sumpX = x;
                sumpY = y;
                sumpZ = z;
            }
        }
        int n = voxels.length;

        List<Breach> breaches = findBreaches(grid, voxels, breachMask, torn);
        return new Compartment(voxels, sx / n, sy / n, sz / n, sumpX, sumpY, sumpZ, breaches);
    }

    private static List<Breach> findBreaches(HullGrid grid, int[] voxels, boolean[] breachMask, boolean[] torn) {
        boolean[] member = new boolean[grid.volume()];
        for (int i : voxels) {
            member[i] = true;
        }

        boolean[] seen = new boolean[grid.volume()];
        List<Breach> breaches = new ArrayList<>();

        for (int i : voxels) {
            if (!breachMask[i] || seen[i]) {
                continue;
            }
            List<Integer> group = new ArrayList<>();
            ArrayDeque<Integer> queue = new ArrayDeque<>();
            queue.add(i);
            seen[i] = true;
            while (!queue.isEmpty()) {
                int j = queue.poll();
                group.add(j);
                int x = grid.xOf(j);
                int y = grid.yOf(j);
                int z = grid.zOf(j);
                for (int d = 0; d < Morphology.neighbourCount(); d++) {
                    int nj = grid.index(x + Morphology.dx(d), y + Morphology.dy(d), z + Morphology.dz(d));
                    if (nj >= 0 && !seen[nj] && member[nj] && breachMask[nj]) {
                        seen[nj] = true;
                        queue.add(nj);
                    }
                }
            }

            int[] cells = group.stream().mapToInt(Integer::intValue).toArray();
            boolean wound = false;
            double bx = 0;
            double by = 0;
            double bz = 0;
            int ax = Integer.MAX_VALUE;
            int ay = Integer.MAX_VALUE;
            int az = Integer.MAX_VALUE;
            for (int j : cells) {
                int x = grid.xOf(j);
                int y = grid.yOf(j);
                int z = grid.zOf(j);
                wound |= torn[j];
                bx += x + 0.5;
                by += y + 0.5;
                bz += z + 0.5;
                if (y < ay || (y == ay && (x < ax || (x == ax && z < az)))) {
                    ax = x;
                    ay = y;
                    az = z;
                }
            }
            int m = cells.length;
            breaches.add(new Breach(cells, m, bx / m, by / m, bz / m, ax, ay, az, wound));
        }
        return breaches;
    }
}
