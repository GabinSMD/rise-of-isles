package fr.gabinsimond.waterline.core.world.terraforged;

import java.util.Arrays;
import java.util.SplittableRandom;

/**
 * L'érosion par la pluie : chaque goutte dévale la pente, arrache la terre où elle court et la rend
 * où elle ralentit. Les pentes se creusent, le fond des vallées s'aplanit.
 */
public final class Rain {

    private static final int DROPS_PER_CHUNK = 135;
    private static final int LIFETIME = 12;
    private static final float VOLUME = 0.7F;
    private static final float VELOCITY = 0.7F;
    private static final float ERODE = 0.5F;
    private static final float DEPOSIT = 0.5F;
    private static final int BRUSH = 4;

    /** L'unité de hauteur de ReTerraForged, en blocs. */
    private static final float UNIT = 256;
    /** Entre ces deux hauteurs au-dessus du sol bas, la pluie prend sa force. */
    private static final float FULL_FORCE = 15;

    private static final float SMOOTHING_RADIUS = 1.8F;
    private static final float SMOOTHING_RATE = 0.9F;
    private static final float SMOOTHING_TOP = 120;

    private final float[] map;
    private final int size;
    private final float ground;
    private final int[] brushOffsets;
    private final float[] brushWeights;

    private Rain(float[] map, int size, float ground) {
        this.map = map;
        this.size = size;
        this.ground = ground / UNIT;
        int[] offsets = new int[4 * BRUSH * BRUSH];
        float[] weights = new float[4 * BRUSH * BRUSH];
        int count = 0;
        float sum = 0;
        for (int z = -BRUSH; z <= BRUSH; z++) {
            for (int x = -BRUSH; x <= BRUSH; x++) {
                int square = x * x + z * z;
                if (square < BRUSH * BRUSH) {
                    offsets[count] = z * size + x;
                    weights[count] = 1 - (float) Math.sqrt(square) / BRUSH;
                    sum += weights[count++];
                }
            }
        }
        brushOffsets = Arrays.copyOf(offsets, count);
        brushWeights = Arrays.copyOf(weights, count);
        for (int i = 0; i < count; i++) {
            brushWeights[i] /= sum;
        }
    }

    /**
     * Érode puis adoucit une carte carrée de hauteurs, en blocs. Rien ne bouge à {@code ground} ni
     * plus bas : les plages et les côtes restent où elles sont.
     */
    public static void fall(float[] map, int size, float ground, long seed) {
        for (int i = 0; i < map.length; i++) {
            map[i] /= UNIT;
        }
        Rain rain = new Rain(map, size, ground);
        SplittableRandom random = new SplittableRandom(seed);
        long drops = (long) size * size * DROPS_PER_CHUNK / 256;
        float span = size - 2 * BRUSH - 2;
        for (long i = 0; i < drops; i++) {
            rain.drop(BRUSH + (float) random.nextDouble() * span, BRUSH + (float) random.nextDouble() * span);
        }
        rain.smooth();
        for (int i = 0; i < map.length; i++) {
            map[i] *= UNIT;
        }
    }

    private void drop(float x, float z) {
        float dirX = 0;
        float dirZ = 0;
        float sediment = 0;
        float speed = VELOCITY;
        float water = VOLUME;
        for (int step = 0; step < LIFETIME; step++) {
            int at = (int) z * size + (int) x;
            float fx = x - (int) x;
            float fz = z - (int) z;
            float nw = map[at];
            float ne = map[at + 1];
            float sw = map[at + size];
            float se = map[at + size + 1];
            float slopeX = (ne - nw) * (1 - fz) + (se - sw) * fz;
            float slopeZ = (sw - nw) * (1 - fx) + (se - ne) * fx;
            dirX = dirX * 0.05F - slopeX * 0.95F;
            dirZ = dirZ * 0.05F - slopeZ * 0.95F;
            float length = (float) Math.sqrt(dirX * dirX + dirZ * dirZ);
            if (length == 0) {
                return;
            }
            dirX /= length;
            dirZ /= length;
            x += dirX;
            z += dirZ;
            if (x < BRUSH || z < BRUSH || x >= size - BRUSH - 1 || z >= size - BRUSH - 1) {
                return;
            }
            float change = height(x, z) - bilinear(nw, ne, sw, se, fx, fz);
            float capacity = Math.max(-change * speed * water * 4, 0.01F);
            if (sediment > capacity || change > 0) {
                float left = change > 0 ? Math.min(change, sediment) : (sediment - capacity) * DEPOSIT;
                sediment -= left;
                shift(at, left * (1 - fx) * (1 - fz));
                shift(at + 1, left * fx * (1 - fz));
                shift(at + size, left * (1 - fx) * fz);
                shift(at + size + 1, left * fx * fz);
            } else {
                float taken = Math.min((capacity - sediment) * ERODE, -change);
                for (int i = 0; i < brushOffsets.length; i++) {
                    shift(at + brushOffsets[i], -taken * brushWeights[i]);
                }
                sediment += taken;
            }
            speed = (float) Math.sqrt(Math.max(0, speed * speed + change * 3));
            water *= 0.99F;
        }
    }

    private float height(float x, float z) {
        int at = (int) z * size + (int) x;
        return bilinear(map[at], map[at + 1], map[at + size], map[at + size + 1], x - (int) x, z - (int) z);
    }

    private static float bilinear(float nw, float ne, float sw, float se, float fx, float fz) {
        return NoiseMath.lerp(NoiseMath.lerp(nw, ne, fx), NoiseMath.lerp(sw, se, fx), fz);
    }

    private void shift(int at, float amount) {
        map[at] += amount * NoiseMath.unit(map[at], ground, ground + FULL_FORCE / UNIT);
    }

    /** Efface les bosses d'un bloc ou deux dans les terres basses, et laisse les sommets. */
    private void smooth() {
        int radius = (int) (SMOOTHING_RADIUS + 1);
        float[] before = map.clone();
        for (int z = radius; z < size - radius; z++) {
            for (int x = radius; x < size - radius; x++) {
                int at = z * size + x;
                if (before[at] <= ground) {
                    continue;
                }
                float total = 0;
                float weights = 0;
                for (int dz = -radius; dz <= radius; dz++) {
                    for (int dx = -radius; dx <= radius; dx++) {
                        float weight = 1 - (dx * dx + dz * dz) / (SMOOTHING_RADIUS * SMOOTHING_RADIUS);
                        if (weight > 0) {
                            total += before[at + dz * size + dx] * weight;
                            weights += weight;
                        }
                    }
                }
                float force = 1 - NoiseMath.unit(before[at], ground, ground + SMOOTHING_TOP / UNIT);
                map[at] -= (before[at] - total / weights) * SMOOTHING_RATE * force;
            }
        }
    }
}
