package fr.abysse.worldgen.shape;

/**
 * A fixed rope hanging down a cliff of layer 1 in one block column, from the feet of the floor above to the
 * feet of the floor below, tied to a stake on the edge above. Nothing holds it but its stake: it hangs in the
 * open air in front of the face (or under an overhang).
 */
final class RopePiece extends RoutePiece {
    final int x;
    final int z;
    final int top;
    final int bottom;
    final int stakeX;
    final int stakeZ;
    /** An old, frayed rope (same use, another look). */
    final boolean worn;

    /**
     * @param top    feet depth on the floor above (the rope starts at that row)
     * @param bottom feet depth on the floor below
     */
    RopePiece(Frame frame, int x, int z, int stakeX, int stakeZ, int top, int bottom, boolean worn) {
        this.x = x;
        this.z = z;
        this.stakeX = stakeX;
        this.stakeZ = stakeZ;
        this.top = top;
        this.bottom = bottom;
        this.worn = worn;
        double r = frame.radius(x, z);
        double a = frame.angle(x, z);
        this.aLo = a - 2.0 / r;
        this.aHi = a + 2.0 / r;
        this.rLo = r - 2.0;
        this.rHi = r + 2.0;
        this.dLo = top - 2;
        this.dHi = bottom + 1;
        this.x0 = Math.min(x, stakeX);
        this.x1 = Math.max(x, stakeX);
        this.z0 = Math.min(z, stakeZ);
        this.z1 = Math.max(z, stakeZ);
        this.worldBoxSet = true;
    }

    @Override
    RoutePart part(int bx, int d, int bz, double r, double a) {
        if (bx == x && bz == z) {
            if (d < top) {
                return RoutePart.OPENING;
            }
            if (d <= bottom) {
                return worn ? RoutePart.WORN_ROPE : RoutePart.ROPE;
            }
            return d == bottom + 1 ? RoutePart.FLOOR : RoutePart.NONE;
        }
        if (bx == stakeX && bz == stakeZ && d >= top - 1 && d <= top + 1) {
            return d == top + 1 ? RoutePart.FLOOR : RoutePart.AIR;
        }
        return RoutePart.NONE;
    }

    @Override
    RouteDress dress(int bx, int d, int bz, double r, double a, Frame frame) {
        return bx == stakeX && bz == stakeZ && d == top ? RouteDress.STAKE : RouteDress.NONE;
    }
}
