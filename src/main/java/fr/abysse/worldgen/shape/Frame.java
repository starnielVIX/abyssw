package fr.abysse.worldgen.shape;

/**
 * Conversion between the polar frame of the routes and world blocks.
 *
 * @param centerX X of the centre of the Abyss
 * @param centerZ Z of the centre of the Abyss
 * @param theta0  absolute angle (atan2 convention) of the routes' relative angle 0
 */
record Frame(double centerX, double centerZ, double theta0) {
    /** World X of the point at relative angle {@code a} and radius {@code r}. */
    double x(double a, double r) {
        return centerX + r * Math.cos(theta0 + a);
    }

    double z(double a, double r) {
        return centerZ + r * Math.sin(theta0 + a);
    }

    /** Block X containing that point. */
    int blockX(double a, double r) {
        return (int) Math.floor(x(a, r));
    }

    int blockZ(double a, double r) {
        return (int) Math.floor(z(a, r));
    }

    /** Distance from the centre of the centre of block (x, z). */
    double radius(int x, int z) {
        double dx = x + 0.5 - centerX;
        double dz = z + 0.5 - centerZ;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** Relative angle of the centre of block (x, z). */
    double angle(int x, int z) {
        return RoutePiece.wrap(Math.atan2(z + 0.5 - centerZ, x + 0.5 - centerX) - theta0);
    }

    /**
     * Horizontal axis direction {dx, dz} closest to pointing away from the centre at angle
     * {@code a} (or towards it when {@code inward}).
     */
    int[] radialAxis(double a, boolean inward) {
        double c = Math.cos(theta0 + a);
        double s = Math.sin(theta0 + a);
        int sign = inward ? -1 : 1;
        if (Math.abs(c) >= Math.abs(s)) {
            return new int[] {c >= 0 ? sign : -sign, 0};
        }
        return new int[] {0, s >= 0 ? sign : -sign};
    }

    /** Fills the world bounding box of {@code piece} from its polar box, with a 1-block margin. */
    void worldBox(RoutePiece piece) {
        double minX = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double minZ = Double.MAX_VALUE;
        double maxZ = -Double.MAX_VALUE;
        int steps = Math.max(2, (int) Math.ceil((piece.aHi - piece.aLo) * piece.rHi / 4.0));
        for (int i = 0; i <= steps; i++) {
            double a = piece.aLo + (piece.aHi - piece.aLo) * i / steps;
            for (double r : new double[] {piece.rLo, piece.rHi}) {
                double x = x(a, r);
                double z = z(a, r);
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minZ = Math.min(minZ, z);
                maxZ = Math.max(maxZ, z);
            }
        }
        // Chords between samples are at most 4 blocks long: they bulge by less than a block.
        piece.x0 = (int) Math.floor(minX) - 2;
        piece.x1 = (int) Math.floor(maxX) + 2;
        piece.z0 = (int) Math.floor(minZ) - 2;
        piece.z1 = (int) Math.floor(maxZ) + 2;
    }
}
