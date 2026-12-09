package fr.abysse.worldgen.shape;

/**
 * A ladder from the feet of an upper point down to the feet of a lower one, in one block column,
 * held by a column of rock (or by the trunk it is nailed to), with a floor under its foot.
 */
final class LadderPiece extends RoutePiece {
    final int x;
    final int z;
    final int supportX;
    final int supportZ;
    final int top;
    final int bottom;
    final RoutePart ladder;
    /** Whether the support column is placed by this piece (false: it belongs to a trunk or a wall). */
    final boolean placesSupport;

    /**
     * @param x      ladder column
     * @param dx     axis direction from the ladder to its support
     * @param top    feet depth at the top (the ladder starts there)
     * @param bottom feet depth at the foot
     */
    LadderPiece(Frame frame, int x, int z, int dx, int dz, int top, int bottom, boolean placesSupport) {
        this.x = x;
        this.z = z;
        this.supportX = x + dx;
        this.supportZ = z + dz;
        this.top = top;
        this.bottom = bottom;
        this.ladder = RoutePart.ladderFacingAwayFrom(dx, dz);
        this.placesSupport = placesSupport;
        double r = frame.radius(x, z);
        double a = frame.angle(x, z);
        double margin = 2.0;
        this.aLo = a - margin / r;
        this.aHi = a + margin / r;
        this.rLo = r - margin;
        this.rHi = r + margin;
        this.dLo = top - 3;
        this.dHi = bottom + 1;
        this.x0 = Math.min(x, supportX);
        this.x1 = Math.max(x, supportX);
        this.z0 = Math.min(z, supportZ);
        this.z1 = Math.max(z, supportZ);
        this.worldBoxSet = true;
    }

    /**
     * Last row of ladder: the two rows above the foot are left open (a short drop), so the
     * support column never stands in the way of the path that leaves the foot. */
    int lastRung() {
        return Math.max(top, bottom - 2);
    }

    @Override
    RouteDress dress(int bx, int d, int bz, double r, double a, Frame frame) {
        // In the jungle the way down is a curtain of vines on the rock instead of a ladder.
        boolean jungle = RouteDress.zone(top) == RouteDress.JUNGLE && passage != RoutePlanner.Type.BRIDGES;
        return jungle && bx == x && bz == z ? RouteDress.VINE : RouteDress.NONE;
    }

    @Override
    RoutePart part(int bx, int d, int bz, double r, double a) {
        if (bx == x && bz == z) {
            if (d < top || (d > lastRung() && d <= bottom)) {
                return RoutePart.OPENING;
            }
            if (d <= bottom) {
                return ladder;
            }
            return RoutePart.FLOOR;
        }
        if (placesSupport && bx == supportX && bz == supportZ && d >= top && d <= lastRung()) {
            return RoutePart.SUPPORT;
        }
        return RoutePart.NONE;
    }
}
