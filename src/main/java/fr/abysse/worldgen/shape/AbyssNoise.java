package fr.abysse.worldgen.shape;

/**
 * Seeded 3D gradient noise (improved Perlin). Pure Java and deterministic, so the Abyss terrain
 * function gives bit-identical results in every dimension, on every thread and in unit tests.
 *
 * <p>Output is in [-1, 1].
 */
public final class AbyssNoise {
    private static final int[][] GRADIENTS = {
        {1, 1, 0}, {-1, 1, 0}, {1, -1, 0}, {-1, -1, 0},
        {1, 0, 1}, {-1, 0, 1}, {1, 0, -1}, {-1, 0, -1},
        {0, 1, 1}, {0, -1, 1}, {0, 1, -1}, {0, -1, -1},
        {1, 1, 0}, {0, -1, 1}, {-1, 1, 0}, {0, -1, -1},
    };

    private final int[] perm = new int[512];
    private final double offsetX;
    private final double offsetY;
    private final double offsetZ;

    public AbyssNoise(long seed) {
        long state = seed;
        int[] p = new int[256];
        for (int i = 0; i < 256; i++) {
            p[i] = i;
        }
        for (int i = 255; i > 0; i--) {
            state = mix(state + i);
            int j = (int) Long.remainderUnsigned(state, i + 1);
            int tmp = p[i];
            p[i] = p[j];
            p[j] = tmp;
        }
        for (int i = 0; i < 512; i++) {
            perm[i] = p[i & 255];
        }
        state = mix(state);
        offsetX = unit(state) * 256.0;
        state = mix(state);
        offsetY = unit(state) * 256.0;
        state = mix(state);
        offsetZ = unit(state) * 256.0;
    }

    /** SplitMix64 finaliser: a good, cheap 64-bit hash. */
    public static long mix(long z) {
        z += 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /** Maps a hash to [0, 1). */
    public static double unit(long hash) {
        return (hash >>> 11) * 0x1.0p-53;
    }

    public double sample(double x, double y, double z) {
        x += offsetX;
        y += offsetY;
        z += offsetZ;
        int xi = (int) Math.floor(x);
        int yi = (int) Math.floor(y);
        int zi = (int) Math.floor(z);
        double xf = x - xi;
        double yf = y - yi;
        double zf = z - zi;
        xi &= 255;
        yi &= 255;
        zi &= 255;
        double u = fade(xf);
        double v = fade(yf);
        double w = fade(zf);

        int a = perm[xi] + yi;
        int aa = perm[a] + zi;
        int ab = perm[a + 1] + zi;
        int b = perm[xi + 1] + yi;
        int ba = perm[b] + zi;
        int bb = perm[b + 1] + zi;

        double x1 = lerp(u, grad(perm[aa], xf, yf, zf), grad(perm[ba], xf - 1, yf, zf));
        double x2 = lerp(u, grad(perm[ab], xf, yf - 1, zf), grad(perm[bb], xf - 1, yf - 1, zf));
        double y1 = lerp(v, x1, x2);
        x1 = lerp(u, grad(perm[aa + 1], xf, yf, zf - 1), grad(perm[ba + 1], xf - 1, yf, zf - 1));
        x2 = lerp(u, grad(perm[ab + 1], xf, yf - 1, zf - 1), grad(perm[bb + 1], xf - 1, yf - 1, zf - 1));
        double y2 = lerp(v, x1, x2);
        double value = lerp(w, y1, y2);
        return Math.max(-1.0, Math.min(1.0, value));
    }

    private static double grad(int hash, double x, double y, double z) {
        int[] g = GRADIENTS[hash & 15];
        return g[0] * x + g[1] * y + g[2] * z;
    }

    private static double fade(double t) {
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    private static double lerp(double t, double a, double b) {
        return a + t * (b - a);
    }
}
