package fr.gabinsimond.waterline.core.world.terraforged;

import static fr.gabinsimond.waterline.core.world.terraforged.NoiseMath.clamp;
import static fr.gabinsimond.waterline.core.world.terraforged.NoiseMath.floor;
import static fr.gabinsimond.waterline.core.world.terraforged.NoiseMath.lerp;
import static fr.gabinsimond.waterline.core.world.terraforged.NoiseMath.unit;

/** Les bruits de ReTerraForged dont l'archipel se sert, et de quoi les combiner. */
final class Noises {

    private static final float[] SIGNALS = {1.0F, 0.9F, 0.83F, 0.75F, 0.64F, 0.62F, 0.61F};

    private Noises() {}

    // ------------------------------------------------------------------ les sources

    static Noise constant(float value) {
        return new Bounded((x, z) -> value, value, value);
    }

    static Noise perlin(int seed, int scale, int octaves) {
        return perlin(seed, scale, octaves, 2);
    }

    static Noise perlin(int seed, int scale, int octaves, float lacunarity) {
        float gain = 0.5F;
        float bound = 0;
        float amplitude = gain;
        for (int i = 0; i < octaves; i++) {
            bound += SIGNALS[Math.min(octaves, SIGNALS.length - 1)] * amplitude;
            amplitude *= gain;
        }
        float max = bound;
        return (x, z) -> {
            float px = x / scale;
            float pz = z / scale;
            float sum = 0;
            float weight = gain;
            for (int i = 0; i < octaves; i++) {
                sum += perlinAt(px, pz, seed + i) * weight;
                px *= lacunarity;
                pz *= lacunarity;
                weight *= gain;
            }
            return unit(sum, -max, max);
        };
    }

    private static float perlinAt(float x, float z, int seed) {
        int x0 = floor(x);
        int z0 = floor(z);
        float dx = x - x0;
        float dz = z - z0;
        float u = NoiseMath.hermite(dx);
        float near = lerp(NoiseMath.gradient(seed, x0, z0, dx, dz),
            NoiseMath.gradient(seed, x0 + 1, z0, dx - 1, dz), u);
        float far = lerp(NoiseMath.gradient(seed, x0, z0 + 1, dx, dz - 1),
            NoiseMath.gradient(seed, x0 + 1, z0 + 1, dx - 1, dz - 1), u);
        return lerp(near, far, NoiseMath.hermite(dz));
    }

    static Noise ridge(int seed, int scale, int octaves) {
        return ridge(seed, scale, octaves, 2, 0.975F);
    }

    /** Des crêtes : le bruit se replie sur lui-même, et chaque octave suit la précédente. */
    static Noise ridge(int seed, int scale, int octaves, float lacunarity, float gain) {
        float[] weights = new float[octaves];
        float frequency = 1;
        for (int i = 0; i < octaves; i++) {
            weights[i] = 1 / frequency;
            frequency *= lacunarity;
        }
        float amplitude = 2;
        float weight = 1;
        float bound = 0;
        for (float w : weights) {
            bound += weight * w;
            weight = clamp(weight * amplitude, 0, 1);
            amplitude *= gain;
        }
        float max = bound;
        return (x, z) -> {
            float px = x / scale;
            float pz = z / scale;
            float amp = 2;
            float value = 0;
            float carried = 1;
            for (int i = 0; i < octaves; i++) {
                float signal = 1 - Math.abs(perlinAt(px, pz, seed + i));
                signal *= signal * carried;
                carried = clamp(signal * amp, 0, 1);
                value += signal * weights[i];
                px *= lacunarity;
                pz *= lacunarity;
                amp *= gain;
            }
            return unit(value, 0, max);
        };
    }

    static Noise billow(int seed, int scale, int octaves, float lacunarity, float gain) {
        return invert(ridge(seed, scale, octaves, lacunarity, gain));
    }

    static Noise cubic(int seed, int scale, int octaves) {
        float bound = 0;
        float amplitude = 1;
        for (int i = 0; i < octaves; i++) {
            bound += 0.75F * amplitude;
            amplitude *= 0.5F;
        }
        float max = bound;
        return (x, z) -> {
            float px = x / scale;
            float pz = z / scale;
            float sum = 0;
            float weight = 1;
            for (int i = 0; i < octaves; i++) {
                sum += cubicAt(px, pz, seed + i) * weight;
                px *= 2;
                pz *= 2;
                weight *= 0.5F;
            }
            return unit(sum, -max, max);
        };
    }

    private static float cubicAt(float x, float z, int seed) {
        int x0 = floor(x);
        int z0 = floor(z);
        float[] rows = new float[4];
        for (int row = 0; row < 4; row++) {
            int rz = z0 - 1 + row;
            rows[row] = NoiseMath.cubicLerp(NoiseMath.value(seed, x0 - 1, rz),
                NoiseMath.value(seed, x0, rz), NoiseMath.value(seed, x0 + 1, rz),
                NoiseMath.value(seed, x0 + 2, rz), x - x0);
        }
        return NoiseMath.cubicLerp(rows[0], rows[1], rows[2], rows[3], z - z0) * 0.44444445F;
    }

    // ------------------------------------------------------------------ les transformations

    static Noise add(Noise a, Noise b) {
        return new Bounded((x, z) -> a.compute(x, z) + b.compute(x, z),
            a.min() + b.min(), a.max() + b.max());
    }

    static Noise mul(Noise a, Noise b) {
        return new Bounded((x, z) -> a.compute(x, z) * b.compute(x, z),
            a.min() * b.min(), a.max() * b.max());
    }

    static Noise mul(Noise a, float b) {
        return mul(a, constant(b));
    }

    static Noise invert(Noise in) {
        return new Bounded((x, z) -> in.max() - clamp(in.compute(x, z), in.min(), in.max()),
            in.min(), in.max());
    }

    /** Atténue un bruit qui multiplie : à 0,1, il ne retire plus qu'un dixième. */
    static Noise alpha(Noise in, float alpha) {
        return new Bounded((x, z) -> in.compute(x, z) * alpha + 1 - alpha, in.min(), in.max());
    }

    static Noise clampNoise(Noise in, float min, float max) {
        return new Bounded((x, z) -> clamp(in.compute(x, z), min, max), min, max);
    }

    /** Étire un bruit de ses bornes vers d'autres. */
    static Noise map(Noise in, float from, float to) {
        float range = in.max() - in.min();
        return new Bounded((x, z) -> from + (in.compute(x, z) - in.min()) / range * (to - from), from, to);
    }

    static Noise pow(Noise in, float power) {
        return new Bounded((x, z) -> NoiseMath.pow(in.compute(x, z), power), in.min(), in.max());
    }

    static Noise powCurve(Noise in, float power) {
        float mid = in.min() + (in.max() - in.min()) / 2;
        float low = mid - NoiseMath.pow(mid - in.min(), power);
        float high = mid + NoiseMath.pow(in.max() - mid, power);
        return new Bounded((x, z) -> {
            float value = in.compute(x, z);
            return unit(value >= mid ? mid + NoiseMath.pow(value - mid, power)
                : mid - NoiseMath.pow(mid - value, power), low, high);
        }, in.min(), in.max());
    }

    static Noise boost(Noise in) {
        Noise unit = map(in, 0, 1);
        return (x, z) -> {
            float value = clamp(unit.compute(x, z), 0, 1);
            return NoiseMath.pow(value, 1 - value);
        };
    }

    static Noise blend(Noise selector, Noise lower, Noise upper, float mid, float range) {
        float from = Math.max(selector.min(), mid - range / 2);
        float to = Math.min(selector.max(), mid + range / 2);
        return new Bounded((x, z) -> {
            float at = selector.compute(x, z);
            if (at <= from) {
                return lower.compute(x, z);
            }
            if (at >= to) {
                return upper.compute(x, z);
            }
            return lerp(lower.compute(x, z), upper.compute(x, z), (at - from) / (to - from));
        }, Math.min(lower.min(), upper.min()), Math.max(lower.max(), upper.max()));
    }

    /** Déforme un relief en déplaçant ses points : c'est ce qui le rend moins régulier. */
    static Noise warp(Noise in, int seed, int scale, int octaves, float strength) {
        return warp(in, perlin(seed, scale, octaves), perlin(seed + 1, scale, octaves), strength);
    }

    static Noise warp(Noise in, Noise byX, Noise byZ, float strength) {
        return new Bounded((x, z) -> in.compute(x + (byX.compute(x, z) - 0.5F) * strength,
            z + (byZ.compute(x, z) - 0.5F) * strength), in.min(), in.max());
    }

    /** Des marches, avec une rampe puis une falaise entre deux. */
    static Noise terrace(Noise in, float ramp, float cliff, float rampHeight, float blendRange, int steps) {
        float spacing = (in.max() - in.min()) / (steps - 1);
        float bound = (spacing - spacing * blendRange) / 2;
        float rampFrom = 1 - ramp * 0.5F;
        float cliffFrom = 1 - cliff * 0.5F;
        return new Bounded((x, z) -> {
            float value = clamp(in.compute(x, z), 0, 0.999999F);
            int step = floor(value * steps);
            float low = step * spacing;
            if (step == steps - 1 || value < low - bound) {
                return low;
            }
            float next = low + spacing;
            if (value > low + bound) {
                return next;
            }
            float alpha = (value - low + bound) / (2 * bound);
            float out = low;
            if (alpha > rampFrom) {
                out += (next - out) * (alpha - rampFrom) / (1 - rampFrom) * rampHeight;
            }
            return alpha > cliffFrom ? lerp(out, next, (alpha - cliffFrom) / (1 - cliffFrom)) : out;
        }, in.min(), in.max());
    }

    /** Des bancs de roche, plus ou moins marqués selon {@code mask}. */
    static Noise strata(Noise in, Noise modulation, Noise mask, float slope, float from, float to, int steps) {
        return new Bounded((x, z) -> {
            float value = in.compute(x, z);
            float amount = mask.compute(x, z);
            if (value <= from || amount == 0) {
                return value;
            }
            float stepped = (float) Math.round(value * steps) / steps;
            stepped += (value - stepped) * slope;
            stepped = (stepped + modulation.compute(x, z)) / (in.max() + modulation.max());
            return lerp(value, stepped, amount * unit(value, from, to));
        }, in.min(), in.max());
    }

    /** Des ravines qui descendent d'un point haut vers son plus bas voisin. */
    static Noise gullies(Noise in, int seed, int octaves, float strength, float grid) {
        return new Gullies(in, seed, octaves, strength, grid);
    }

    private record Bounded(Noise in, float min, float max) implements Noise {
        @Override
        public float compute(float x, float z) {
            return in.compute(x, z);
        }
    }

    private record Gullies(Noise in, int seed, int octaves, float strength, float grid) implements Noise {

        private static final float AMPLITUDE = 0.15F;
        private static final float LACUNARITY = 3.1F;
        private static final float FALLOFF = 0.8F;

        @Override
        public float compute(float x, float z) {
            float sum = 0;
            float max = 0;
            float gain = 1;
            float size = grid;
            float px = x;
            float pz = z;
            for (int i = 0; i < octaves; i++) {
                sum += octave(px, pz, size) * gain;
                max += gain;
                gain *= AMPLITUDE;
                size *= FALLOFF;
                px *= LACUNARITY;
                pz *= LACUNARITY;
            }
            return lerp(sum / max, in.compute(x, z), 1 - strength);
        }

        private float octave(float x, float z, float size) {
            float[] heights = new float[25];
            int cellX = floor(x / size);
            int cellZ = floor(z / size);
            for (int dz = -2; dz <= 2; dz++) {
                for (int dx = -2; dx <= 2; dx++) {
                    heights[(dz + 2) * 5 + dx + 2] =
                        in.compute(pointX(cellX + dx, cellZ + dz, size), pointZ(cellX + dx, cellZ + dz, size));
                }
            }
            float nearest = Float.MAX_VALUE;
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    int lowX = dx;
                    int lowZ = dz;
                    float lowest = Float.MAX_VALUE;
                    for (int nz = dz - 1; nz <= dz + 1; nz++) {
                        for (int nx = dx - 1; nx <= dx + 1; nx++) {
                            float height = heights[(nz + 2) * 5 + nx + 2];
                            if (height < lowest) {
                                lowest = height;
                                lowX = nx;
                                lowZ = nz;
                            }
                        }
                    }
                    nearest = Math.min(nearest, toSegment(x, z,
                        pointX(cellX + dx, cellZ + dz, size), pointZ(cellX + dx, cellZ + dz, size),
                        pointX(cellX + lowX, cellZ + lowZ, size), pointZ(cellX + lowX, cellZ + lowZ, size)));
                }
            }
            return clamp((float) Math.sqrt(nearest) / size, 0, 1);
        }

        private float pointX(int cellX, int cellZ, float size) {
            return (cellX + NoiseMath.cellX(seed, cellX, cellZ)) * size;
        }

        private float pointZ(int cellX, int cellZ, float size) {
            return (cellZ + NoiseMath.cellZ(seed, cellX, cellZ)) * size;
        }

        private static float toSegment(float px, float pz, float ax, float az, float bx, float bz) {
            float dx = bx - ax;
            float dz = bz - az;
            float length = dx * dx + dz * dz;
            float along = length == 0 ? 0 : clamp(((px - ax) * dx + (pz - az) * dz) / length, 0, 1);
            float ox = px - ax - dx * along;
            float oz = pz - az - dz * along;
            return ox * ox + oz * oz;
        }
    }
}
