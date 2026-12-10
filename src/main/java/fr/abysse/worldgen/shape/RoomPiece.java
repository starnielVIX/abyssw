package fr.abysse.worldgen.shape;

import fr.abysse.depth.AbyssDepth;

/**
 * A room carved in the rock with a flat floor: a small cave on the way, or a camp (alcove with
 * lanterns and a workbench against the back wall, the only place where a bed holds the respawn
 * point). A small cave may hold an explorer's cache. Centred on (a, r); {@code halfS} along the
 * wall, {@code halfQ} across it; the back wall is on the far side from the void.
 */
final class RoomPiece extends RoutePiece {
    final double a;
    final double r;
    final int feet;
    final double halfS;
    final double halfQ;
    final int height;
    final boolean ellipse;
    final boolean camp;
    /** Whether this camp is the Seekers' Camp of its route (its sign says so). */
    boolean seekers;

    RoomPiece(double a, double r, int feet, double halfS, double halfQ, int height, boolean ellipse, boolean camp) {
        this.a = a;
        this.r = r;
        this.feet = feet;
        this.halfS = halfS;
        this.halfQ = halfQ;
        this.height = height;
        this.ellipse = ellipse;
        this.camp = camp;
        this.aLo = a - (halfS + 1) / (r - halfQ);
        this.aHi = a + (halfS + 1) / (r - halfQ);
        // A camp opens onto the path in front of it: its near side is left out of the hull, so
        // that the path it opens onto is not taken for a collision (and nothing else may come closer).
        this.rLo = camp ? r - halfQ + 3 : r - halfQ - 1;
        this.rHi = r + halfQ + 1;
        this.dLo = feet - height + 1;
        this.dHi = feet + 2;
    }

    @Override
    boolean camp() {
        return camp;
    }

    @Override
    RouteDress dress(int x, int d, int z, double br, double ba, Frame frame) {
        double s = (ba - a) * r;
        double q = br - r;
        if (!camp) {
            // A cache on the floor against the back wall, in one small cave out of three; never in an
            // overlap zone (its two copies would hold the loot twice).
            boolean cache = d == feet && q > halfQ - 1.0 && q <= halfQ && Math.abs(s) <= 0.5
                    && Math.floorMod(RouteDress.block(Double.doubleToLongBits(a), 0, feet, 0), 3L) == 0
                    && !AbyssDepth.isInOverlap(feet);
            return cache ? RouteDress.CACHE : RouteDress.NONE;
        }
        if (d - feet != -1) {
            return RouteDress.NONE;
        }
        // A sign on the back wall, between the workbench and a lantern.
        boolean sign = q > halfQ - 1.0 && q <= halfQ && Math.abs(s - 2.0) <= 0.5;
        return sign ? (seekers ? RouteDress.SEEKERS_SIGN : RouteDress.SIGN) : RouteDress.NONE;
    }

    @Override
    RoutePart part(int x, int d, int z, double br, double ba) {
        double s = (ba - a) * r;
        double q = br - r;
        boolean inside = ellipse
                ? (s / halfS) * (s / halfS) + (q / halfQ) * (q / halfQ) <= 1.0
                : Math.abs(s) <= halfS && Math.abs(q) <= halfQ;
        if (!inside) {
            return RoutePart.NONE;
        }
        int rel = d - feet;
        if (rel >= 1 && rel <= 2) {
            return RoutePart.FLOOR;
        }
        if (rel > 0 || rel <= -height) {
            return RoutePart.NONE;
        }
        if (camp && rel == 0 && q > halfQ - 1.0) {
            if (Math.abs(s) <= 0.5) {
                return RoutePart.WORKBENCH;
            }
            if (Math.abs(Math.abs(s) - 4.0) <= 0.5) {
                return RoutePart.LANTERN;
            }
        }
        return RoutePart.AIR;
    }
}
