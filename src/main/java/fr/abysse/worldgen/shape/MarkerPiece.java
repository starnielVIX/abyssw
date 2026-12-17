package fr.abysse.worldgen.shape;

/**
 * One dressed block beside a path of layer 1: a standing sign (the limit of the red whistle, a way post), held
 * by a floor block under it. {@link #route} and {@link #info} tell the writer what the sign says.
 */
final class MarkerPiece extends RoutePiece {
    final int x;
    final int d;
    final int z;
    final RouteDress kind;
    /** Main route (0-based) the marker belongs to. */
    final int route;
    /** Second number of the sign: the route a gallery leads to, or -1. */
    final int info;

    MarkerPiece(Frame frame, int x, int d, int z, RouteDress kind, int route, int info) {
        this.x = x;
        this.d = d;
        this.z = z;
        this.kind = kind;
        this.route = route;
        this.info = info;
        double r = frame.radius(x, z);
        double a = frame.angle(x, z);
        this.aLo = a - 1.0 / r;
        this.aHi = a + 1.0 / r;
        this.rLo = r - 1.0;
        this.rHi = r + 1.0;
        this.dLo = d - 1;
        this.dHi = d + 1;
        this.x0 = x;
        this.x1 = x;
        this.z0 = z;
        this.z1 = z;
        this.worldBoxSet = true;
    }

    @Override
    RoutePart part(int bx, int bd, int bz, double r, double a) {
        if (bd == d + 1) {
            return RoutePart.FLOOR;
        }
        return bd == d ? RoutePart.AIR : RoutePart.CLEAR;
    }

    @Override
    RouteDress dress(int bx, int bd, int bz, double r, double a, Frame frame) {
        return bd == d ? kind : RouteDress.NONE;
    }
}
