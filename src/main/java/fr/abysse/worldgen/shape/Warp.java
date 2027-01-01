package fr.abysse.worldgen.shape;

/**
 * The smooth bend of the cave network of the Great Fault: a block (x, d, z) of the world shows what the plan holds at
 * (x + dx, d + dd, z + dz), where the offsets are smooth noises of x and z only (about ±16 blocks sideways, ±5 rows
 * up and down, in waves of 50–200 blocks). Straight tunnels meander, flat storeys undulate, rows of junctions break up,
 * and anything vertical (shafts, ladders, ropes, crevasses) stays vertical. The bend fades out round the merge points
 * with the layers above and below, where the ways must meet them exactly, and in the outer skin of the rock (nearer
 * the void than the nearest junctions), so windows still open on the void and nests keep to the face; there it
 * depends on the void radius at d, which hardly changes over a storey.
 * Offsets are packed in a long (three signed 16-bit fields) and remembered for the last column asked on each thread.
 */
final class Warp {
    static final int SIDE = 16;
    static final int UP = 5;
    private static final double FADE_IN = 40.0;
    private static final double FADE_OUT = 90.0;
    private static final double SKIN_IN = 16.0;
    private static final double SKIN_OUT = 34.0;

    private final AbyssNoise large;
    private final AbyssNoise small;
    private final AbyssNoise vertical;
    private final double[][] anchors;
    private final Frame frame;
    private final java.util.function.IntToDoubleFunction voidRadius;
    private final ThreadLocal<double[]> last = ThreadLocal.withInitial(() -> new double[] {Double.NaN, 0, 0, 0, 0, 0});

    /** {@code anchors}: {x, z} of the points where the bend is zero (the merge points). */
    Warp(long seed, double[][] anchors, Frame frame, java.util.function.IntToDoubleFunction voidRadius) {
        this.frame = frame;
        this.voidRadius = voidRadius;
        this.large = new AbyssNoise(AbyssNoise.mix(seed + 31));
        this.small = new AbyssNoise(AbyssNoise.mix(seed + 32));
        this.vertical = new AbyssNoise(AbyssNoise.mix(seed + 33));
        this.anchors = anchors;
    }

    static int dx(long w) {
        return (short) (w >> 32);
    }

    static int dd(long w) {
        return (short) (w >> 16);
    }

    static int dz(long w) {
        return (short) w;
    }

    private static long pack(int dx, int dd, int dz) {
        return ((long) (dx & 0xFFFF) << 32) | ((long) (dd & 0xFFFF) << 16) | (dz & 0xFFFF);
    }

    /** The offsets of block (x, d, z), packed. */
    long at(int x, int d, int z) {
        double[] memo = last.get();
        if (memo[0] != x || memo[1] != z) {
            double fade = 1.0;
            for (double[] a : anchors) {
                double gap = Math.hypot(x - a[0], z - a[1]);
                if (gap < FADE_OUT) {
                    double t = Math.max(0.0, (gap - FADE_IN) / (FADE_OUT - FADE_IN));
                    fade = Math.min(fade, t * t * (3 - 2 * t));
                }
            }
            double ox = 0;
            double od = 0;
            double oz = 0;
            if (fade > 0) {
                ox = fade * SIDE * 1.4 * (0.72 * large.sample(x / 170.0, 11.3, z / 170.0) + 0.28 * small.sample(x / 52.0, 4.7, z / 52.0));
                oz = fade * SIDE * 1.4 * (0.72 * large.sample(x / 170.0, 57.9, z / 170.0) + 0.28 * small.sample(x / 52.0, 29.1, z / 52.0));
                od = fade * UP * 1.4 * (0.8 * vertical.sample(x / 150.0, 3.3, z / 150.0) + 0.2 * vertical.sample(x / 55.0, 17.5, z / 55.0));
            }
            memo[0] = x;
            memo[1] = z;
            memo[2] = ox;
            memo[3] = od;
            memo[4] = oz;
            memo[5] = frame.radius(x, z);
        }
        // The outer skin of the rock keeps still.
        double rho = memo[5] - voidRadius.applyAsDouble(d);
        double t = Math.max(0.0, Math.min(1.0, (rho - SKIN_IN) / (SKIN_OUT - SKIN_IN)));
        double skin = t * t * (3 - 2 * t);
        if (skin == 0) {
            return 0L;
        }
        return pack((int) Math.round(skin * memo[2]), (int) Math.round(skin * memo[3]), (int) Math.round(skin * memo[4]));
    }

    /** The world block showing block (x, d, z) of the plan: the nearest where the bend folds two onto one. */
    int[] toWorld(int x, int d, int z) {
        int wx = x;
        int wd = d;
        int wz = z;
        for (int i = 0; i < 6; i++) {
            long w = at(wx, wd, wz);
            int nx = x - dx(w);
            int nd = d - dd(w);
            int nz = z - dz(w);
            if (nx == wx && nd == wd && nz == wz) {
                break;
            }
            wx = nx;
            wd = nd;
            wz = nz;
        }
        // Exact preimage round the estimate, if there is one.
        int[] best = {wx, wd, wz};
        int bestScore = Integer.MAX_VALUE;
        for (int ox = -2; ox <= 2; ox++) {
            for (int oz = -2; oz <= 2; oz++) {
                for (int od = -1; od <= 1; od++) {
                    long w = at(wx + ox, wd + od, wz + oz);
                    int miss = Math.abs(wx + ox + dx(w) - x) + Math.abs(wd + od + dd(w) - d) + Math.abs(wz + oz + dz(w) - z);
                    int score = miss * 16 + Math.abs(ox) + Math.abs(oz) + Math.abs(od);
                    if (score < bestScore) {
                        bestScore = score;
                        best = new int[] {wx + ox, wd + od, wz + oz};
                    }
                }
            }
        }
        return best;
    }
}
