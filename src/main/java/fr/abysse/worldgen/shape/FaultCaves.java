package fr.abysse.worldgen.shape;

import java.util.function.IntToDoubleFunction;

/**
 * Natural caves of the Great Fault, in the manner of vanilla noise caves, dug in the band of rock that holds the cave
 * network ({@link FaultNetwork#IN} to {@link FaultNetwork#DEEP} behind the mean wall, d 2,600–7,000):
 * <ul>
 *   <li>spaghetti: long winding tunnels where two noises are both near zero, their width swelling and narrowing;</li>
 *   <li>noodles: thin twisting passages of the same kind at a finer scale, only in some regions;</li>
 *   <li>cheese: great irregular caverns where a low noise peaks.</li>
 * </ul>
 * Like vanilla, the density is worked out at the corners of cells (4 × 8 × 4 blocks) and interpolated between them;
 * a block is air where it is below zero. So a box whose corners are all at or above zero holds no cave, which keeps
 * {@link #mayCarve} exact and cheap. Corner values are cached per thread.
 */
final class FaultCaves {
    static final int CW = 4;
    static final int CH = 8;
    private static final int CACHE = 1 << 14;

    private final Frame frame;
    private final IntToDoubleFunction voidRadius;
    private final AbyssNoise spaghettiA;
    private final AbyssNoise spaghettiB;
    private final AbyssNoise width;
    private final AbyssNoise noodleA;
    private final AbyssNoise noodleB;
    private final AbyssNoise noodleRegion;
    private final AbyssNoise cheese;
    private final AbyssNoise cheeseDetail;
    private final ThreadLocal<long[]> keys = ThreadLocal.withInitial(() -> {
        long[] k = new long[CACHE];
        java.util.Arrays.fill(k, Long.MIN_VALUE);
        return k;
    });
    private final ThreadLocal<double[]> values = ThreadLocal.withInitial(() -> new double[CACHE]);

    /** Boxes no cave may dig (refuges): {x0, x1, z0, z1, d0, d1}. */
    private final java.util.List<int[]> kept = new java.util.ArrayList<>();
    /** Angular boxes no cave may dig (the ship): {a0, a1, d0, d1}. */
    private final java.util.List<double[]> keptAngles = new java.util.ArrayList<>();

    /** Keeps the box free of caves (only before the first sample). */
    void keep(int x0, int x1, int z0, int z1, int d0, int d1) {
        kept.add(new int[] {x0, x1, z0, z1, d0, d1});
    }

    /** Keeps the angular box free of caves (only before the first sample). */
    void keepAngle(double a0, double a1, int d0, int d1) {
        keptAngles.add(new double[] {a0, a1, d0, d1});
    }

    FaultCaves(long seed, Frame frame, IntToDoubleFunction voidRadius) {
        this.frame = frame;
        this.voidRadius = voidRadius;
        this.spaghettiA = new AbyssNoise(AbyssNoise.mix(seed + 11));
        this.spaghettiB = new AbyssNoise(AbyssNoise.mix(seed + 12));
        this.width = new AbyssNoise(AbyssNoise.mix(seed + 13));
        this.noodleA = new AbyssNoise(AbyssNoise.mix(seed + 14));
        this.noodleB = new AbyssNoise(AbyssNoise.mix(seed + 15));
        this.noodleRegion = new AbyssNoise(AbyssNoise.mix(seed + 16));
        this.cheese = new AbyssNoise(AbyssNoise.mix(seed + 17));
        this.cheeseDetail = new AbyssNoise(AbyssNoise.mix(seed + 18));
    }

    /** Density at a cell corner (block coordinates of the corner): below zero is air. */
    private double density(int x, int d, int z) {
        if (d < FaultNetwork.TOP + 4 || d > FaultNetwork.BOTTOM - 4) {
            return 1.0;
        }
        double rho = frame.radius(x, z) - voidRadius.applyAsDouble(d);
        // Kept in the band: rock rises again towards the wall (never a hole to the void) and towards the shell.
        double edge = Math.max(0.0, FaultNetwork.IN + 6 - rho) * 0.05 + Math.max(0.0, rho - (FaultNetwork.DEEP - 10)) * 0.05
                + Math.max(0.0, FaultNetwork.TOP + 16 - d) * 0.03 + Math.max(0.0, d - (FaultNetwork.BOTTOM - 16)) * 0.03;
        if (edge > 0.6) {
            return 1.0;
        }
        for (int[] k : kept) {
            if (x >= k[0] && x <= k[1] && z >= k[2] && z <= k[3] && d >= k[4] && d <= k[5]) {
                return 1.0;
            }
        }
        if (!keptAngles.isEmpty()) {
            double a = frame.angle(x, z);
            for (double[] k : keptAngles) {
                if (d >= k[2] && d <= k[3] && RoutePiece.wrap(a - k[0]) >= 0 && RoutePiece.wrap(a - k[0]) <= k[1] - k[0]) {
                    return 1.0;
                }
            }
        }
        double t = 0.04 + 0.03 * width.sample(x / 96.0, d / 64.0, z / 96.0);
        double spaghetti = Math.max(Math.abs(spaghettiA.sample(x / 52.0, d / 34.0, z / 52.0)),
                Math.abs(spaghettiB.sample(x / 52.0 + 300, d / 34.0, z / 52.0 - 300))) - t;
        double noodle = 1.0;
        if (noodleRegion.sample(x / 180.0, d / 140.0, z / 180.0) > 0.18) {
            noodle = Math.max(Math.abs(noodleA.sample(x / 20.0, d / 14.0, z / 20.0)),
                    Math.abs(noodleB.sample(x / 20.0 - 200, d / 14.0, z / 20.0 + 200))) - 0.028;
        }
        double caverns = 0.58 - cheese.sample(x / 70.0, d / 40.0, z / 70.0) - 0.35 * cheeseDetail.sample(x / 24.0, d / 18.0, z / 24.0);
        return Math.min(spaghetti, Math.min(noodle, caverns)) + edge;
    }

    private double corner(int cx, int cy, int cz) {
        return corner(keys.get(), values.get(), cx, cy, cz);
    }

    private double corner(long[] k, double[] v, int cx, int cy, int cz) {
        long key = ((long) (cx & 0xFFFFF) << 40) | ((long) (cz & 0xFFFFF) << 20) | (cy & 0xFFFFF);
        int slot = (int) ((key * 0x9E3779B97F4A7C15L) >>> (64 - 14));
        if (k[slot] == key) {
            return v[slot];
        }
        double value = density(cx * CW, cy * CH, cz * CW);
        k[slot] = key;
        v[slot] = value;
        return value;
    }

    /** Whether the block is dug by a cave. */
    boolean air(int x, int d, int z) {
        if (d < FaultNetwork.TOP || d > FaultNetwork.BOTTOM) {
            return false;
        }
        int cx = Math.floorDiv(x, CW);
        int cy = Math.floorDiv(d, CH);
        int cz = Math.floorDiv(z, CW);
        double fx = (x - cx * CW) / (double) CW;
        double fy = (d - cy * CH) / (double) CH;
        double fz = (z - cz * CW) / (double) CW;
        long[] k = keys.get();
        double[] v = values.get();
        double c000 = corner(k, v, cx, cy, cz);
        double c100 = corner(k, v, cx + 1, cy, cz);
        double c010 = corner(k, v, cx, cy + 1, cz);
        double c110 = corner(k, v, cx + 1, cy + 1, cz);
        double c001 = corner(k, v, cx, cy, cz + 1);
        double c101 = corner(k, v, cx + 1, cy, cz + 1);
        double c011 = corner(k, v, cx, cy + 1, cz + 1);
        double c111 = corner(k, v, cx + 1, cy + 1, cz + 1);
        // All eight on one side: no need to interpolate.
        if (c000 >= 0 && c100 >= 0 && c010 >= 0 && c110 >= 0 && c001 >= 0 && c101 >= 0 && c011 >= 0 && c111 >= 0) {
            return false;
        }
        double x00 = c000 + fx * (c100 - c000);
        double x10 = c010 + fx * (c110 - c010);
        double x01 = c001 + fx * (c101 - c001);
        double x11 = c011 + fx * (c111 - c011);
        double y0 = x00 + fy * (x10 - x00);
        double y1 = x01 + fy * (x11 - x01);
        return y0 + fz * (y1 - y0) < 0;
    }

    /** Whether any block of the box (inclusive) may be dug: exact when false. */
    boolean mayCarve(int x0, int z0, int x1, int z1, int d0, int d1) {
        if (d1 < FaultNetwork.TOP || d0 > FaultNetwork.BOTTOM) {
            return false;
        }
        long[] k = keys.get();
        double[] v = values.get();
        for (int cy = Math.floorDiv(d0, CH); cy <= Math.floorDiv(d1, CH) + 1; cy++) {
            for (int cx = Math.floorDiv(x0, CW); cx <= Math.floorDiv(x1, CW) + 1; cx++) {
                for (int cz = Math.floorDiv(z0, CW); cz <= Math.floorDiv(z1, CW) + 1; cz++) {
                    if (corner(k, v, cx, cy, cz) < 0) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Smooth value noise in [-1, 1] on a lattice of {@code sxz} × {@code sd} × {@code sxz} blocks (smoothstep between
     * hashed lattice values): cheap enough to be read for every block of a tunnel.
     */
    static double lattice(long seed, int x, int d, int z, int sxz, int sd) {
        int ix = Math.floorDiv(x, sxz);
        int iy = Math.floorDiv(d, sd);
        int iz = Math.floorDiv(z, sxz);
        double fx = smooth((x - ix * sxz + 0.5) / sxz);
        double fy = smooth((d - iy * sd + 0.5) / sd);
        double fz = smooth((z - iz * sxz + 0.5) / sxz);
        double v000 = value(seed, ix, iy, iz);
        double v100 = value(seed, ix + 1, iy, iz);
        double v010 = value(seed, ix, iy + 1, iz);
        double v110 = value(seed, ix + 1, iy + 1, iz);
        double v001 = value(seed, ix, iy, iz + 1);
        double v101 = value(seed, ix + 1, iy, iz + 1);
        double v011 = value(seed, ix, iy + 1, iz + 1);
        double v111 = value(seed, ix + 1, iy + 1, iz + 1);
        double a = v000 + fx * (v100 - v000);
        double b = v010 + fx * (v110 - v010);
        double c = v001 + fx * (v101 - v001);
        double e = v011 + fx * (v111 - v011);
        double y0 = a + fy * (b - a);
        double y1 = c + fy * (e - c);
        return y0 + fz * (y1 - y0);
    }

    private static double smooth(double t) {
        return t * t * (3 - 2 * t);
    }

    private static double value(long seed, int x, int y, int z) {
        long h = AbyssNoise.mix(seed ^ ((long) x * 0x9E3779B1L) ^ ((long) y * 0x85EBCA77L) ^ ((long) z * 0xC2B2AE3DL));
        return ((h >>> 11) * 0x1.0p-53) * 2.0 - 1.0;
    }
}
