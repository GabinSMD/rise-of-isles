package fr.gabinsimond.waterline.core.world;

/** Bruit de gradient, tiré d'une graine. La même graine rend le même relief sur toute machine. */
final class Noise {

    private static final double[] GX = new double[16];
    private static final double[] GZ = new double[16];

    static {
        for (int i = 0; i < 16; i++) {
            // StrictMath : Math.cos a le droit de différer au dernier bit d'une machine à l'autre.
            GX[i] = StrictMath.cos(i * Math.PI / 8);
            GZ[i] = StrictMath.sin(i * Math.PI / 8);
        }
    }

    private final long seed;

    Noise(long seed, int channel) {
        this.seed = mix(seed + channel * 0x9E3779B97F4A7C15L);
    }

    static long mix(long h) {
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }

    private int hash(int x, int y, int z) {
        return (int) (mix(seed + x * 0x632BE59BD9B4E019L + y * 0xD6E8FEB86659FD93L
            + z * 0x8CB92BA72F3D8DD7L) >>> 40);
    }

    private static double fade(double t) {
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    private static double lerp(double t, double a, double b) {
        return a + t * (b - a);
    }

    private double corner(int x, int z, double dx, double dz) {
        int g = hash(x, 0, z) & 15;
        return GX[g] * dx + GZ[g] * dz;
    }

    /** Une octave, à peu près entre −1 et 1. */
    double at(double x, double z) {
        int xi = (int) Math.floor(x);
        int zi = (int) Math.floor(z);
        double dx = x - xi;
        double dz = z - zi;
        double u = fade(dx);
        double near = lerp(u, corner(xi, zi, dx, dz), corner(xi + 1, zi, dx - 1, dz));
        double far = lerp(u, corner(xi, zi + 1, dx, dz - 1), corner(xi + 1, zi + 1, dx - 1, dz - 1));
        return lerp(fade(dz), near, far) * 1.5;
    }

    /** Plusieurs octaves, chacune deux fois plus fine et deux fois plus faible. */
    double fractal(double x, double z, int octaves) {
        double sum = 0;
        double weight = 0;
        double amplitude = 1;
        for (int i = 0; i < octaves; i++) {
            sum += amplitude * at(x + i * 37.7, z - i * 91.3);
            weight += amplitude;
            amplitude *= 0.5;
            x *= 2;
            z *= 2;
        }
        return sum / weight;
    }

    private double corner(int x, int y, int z, double dx, double dy, double dz) {
        int h = hash(x, y, z) & 15;
        double u = h < 8 ? dx : dy;
        double v = h < 4 ? dy : h == 12 || h == 14 ? dx : dz;
        return ((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v);
    }

    /** Une octave en volume, pour les grottes. */
    double at(double x, double y, double z) {
        int xi = (int) Math.floor(x);
        int yi = (int) Math.floor(y);
        int zi = (int) Math.floor(z);
        double dx = x - xi;
        double dy = y - yi;
        double dz = z - zi;
        double u = fade(dx);
        double v = fade(dy);
        double low = lerp(v,
            lerp(u, corner(xi, yi, zi, dx, dy, dz), corner(xi + 1, yi, zi, dx - 1, dy, dz)),
            lerp(u, corner(xi, yi + 1, zi, dx, dy - 1, dz),
                corner(xi + 1, yi + 1, zi, dx - 1, dy - 1, dz)));
        double high = lerp(v,
            lerp(u, corner(xi, yi, zi + 1, dx, dy, dz - 1),
                corner(xi + 1, yi, zi + 1, dx - 1, dy, dz - 1)),
            lerp(u, corner(xi, yi + 1, zi + 1, dx, dy - 1, dz - 1),
                corner(xi + 1, yi + 1, zi + 1, dx - 1, dy - 1, dz - 1)));
        return lerp(fade(dz), low, high);
    }
}
