package fr.abysse.worldgen.shape;

import java.util.List;

/**
 * One building block of a route: a stretch of path, a ladder, a room, a platform, a labyrinth...
 *
 * <p>Pieces work in the polar frame of the Abyss: {@code a} is the angle around the centre,
 * relative to the routes' reference angle and in (-π, π]; {@code r} the absolute distance from the
 * centre (never relative to the void radius, so that a piece is not sheared where the wall moves);
 * {@code d} the global depth. Pieces that must line up block by block (ladders, trunks, stems)
 * also keep world coordinates.
 */
abstract class RoutePiece {
    /** Polar bounding box, inclusive: angle, radius, depth. */
    double aLo;
    double aHi;
    double rLo;
    double rHi;
    int dLo;
    int dHi;
    /** World bounding box (blocks, inclusive), filled by {@link Frame#worldBox}. */
    int x0;
    int z0;
    int x1;
    int z1;
    /** Whether no other piece may touch it, not even the passage it opens onto (camps). */
    boolean isolated;
    /** Whether the piece filled its world box itself (block-exact pieces). */
    boolean worldBoxSet;
    /** Type of the passage the piece belongs to, set when the passage is committed. */
    RoutePlanner.Type passage;

    /**
     * What this piece forces at the block (x, d, z), whose centre is at distance {@code r} and
     * relative angle {@code a}. Only called for blocks inside the world bounding box.
     */
    abstract RoutePart part(int x, int d, int z, double r, double a);

    /**
     * Dressing of this piece at the block (x, d, z) (same arguments as {@link #part}). Also called
     * for the row just under the world bounding box (roots hanging under a floor). The writer
     * checks that the block is of the dressing's {@link RouteDress#target()} before applying it.
     */
    RouteDress dress(int x, int d, int z, double r, double a, Frame frame) {
        return RouteDress.NONE;
    }

    /** Whether the carved air of this piece is a camp (where a bed holds the respawn point). */
    boolean camp() {
        return false;
    }

    /**
     * Boxes {aLo, aHi, rLo, rHi, dLo, dHi} that cover everything this piece changes, used to keep
     * pieces from running into each other. Finer than the bounding box for long pieces.
     */
    List<double[]> hull() {
        return List.of(new double[] {aLo, aHi, rLo, rHi, dLo, dHi});
    }

    final boolean containsWorld(int x, int d, int z) {
        return x >= x0 && x <= x1 && z >= z0 && z <= z1 && d >= dLo && d <= dHi;
    }

    /** Wraps an angle into (-π, π]. */
    static double wrap(double a) {
        a = a % (Math.PI * 2.0);
        if (a > Math.PI) {
            a -= Math.PI * 2.0;
        } else if (a <= -Math.PI) {
            a += Math.PI * 2.0;
        }
        return a;
    }
}
