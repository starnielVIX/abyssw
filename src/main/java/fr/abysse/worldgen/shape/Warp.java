package fr.abysse.worldgen.shape;

/**
 * The smooth bend of the cave network of the Great Fault: every junction of the plan is moved by a smooth field of x
 * and z (about ±20 blocks sideways, ±7 rows up and down, in waves of 50–200 blocks), so the storeys undulate, the
 * rows of junctions break up and the ways between them curve. Neighbouring junctions move together, so the ways
 * keep their slopes. The bend fades out round the merge points with the layers above and below, which must not move.
 */
final class Warp {
    static final int SIDE = 16;
    static final int UP = 5;
    private static final double FADE_IN = 40.0;
    private static final double FADE_OUT = 90.0;

    private final AbyssNoise large;
    private final AbyssNoise small;
    private final AbyssNoise vertical;
    private final double[][] anchors;

    /** {@code anchors}: {x, z} of the points where the bend is zero (the merge points). */
    Warp(long seed, double[][] anchors) {
        this.large = new AbyssNoise(AbyssNoise.mix(seed + 31));
        this.small = new AbyssNoise(AbyssNoise.mix(seed + 32));
        this.vertical = new AbyssNoise(AbyssNoise.mix(seed + 33));
        this.anchors = anchors;
    }

    /** The offsets {dx, dd, dz} of a point of column (x, z). */
    double[] offsets(int x, int z) {
        double fade = 1.0;
        for (double[] a : anchors) {
            double gap = Math.hypot(x - a[0], z - a[1]);
            if (gap < FADE_OUT) {
                double t = Math.max(0.0, (gap - FADE_IN) / (FADE_OUT - FADE_IN));
                fade = Math.min(fade, t * t * (3 - 2 * t));
            }
        }
        if (fade == 0) {
            return new double[3];
        }
        double ox = 0.72 * large.sample(x / 170.0, 11.3, z / 170.0) + 0.28 * small.sample(x / 52.0, 4.7, z / 52.0);
        double oz = 0.72 * large.sample(x / 170.0, 57.9, z / 170.0) + 0.28 * small.sample(x / 52.0, 29.1, z / 52.0);
        double od = 0.8 * vertical.sample(x / 150.0, 3.3, z / 150.0) + 0.2 * vertical.sample(x / 55.0, 17.5, z / 55.0);
        return new double[] {fade * SIDE * 1.4 * ox, fade * UP * 1.4 * od, fade * SIDE * 1.4 * oz};
    }
}
