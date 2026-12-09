package fr.abysse.worldgen.shape;

/**
 * A round walking surface hanging over the void: the cap of a giant mushroom on its stem (layer
 * 4) or a plank platform around a tree trunk (layer 2). The column (stem or trunk) is 3×3 blocks,
 * centred on the block under the centre of the disc.
 */
final class DiscPiece extends RoutePiece {
    final double a;
    final double r;
    final int feet;
    final double radius;
    final int rows;
    final RoutePart surface;
    final int columnX;
    final int columnZ;
    final int columnTop;
    final int columnBottom;
    final RoutePart column;

    /**
     * @param rows         thickness of the surface
     * @param column       {@link RoutePart#STEM} or {@link RoutePart#TRUNK}
     * @param columnTop    first depth of the column
     * @param columnBottom last depth of the column
     */
    DiscPiece(Frame frame, double a, double r, int feet, double radius, int rows, RoutePart surface,
            RoutePart column, int columnTop, int columnBottom) {
        this.a = a;
        this.r = r;
        this.feet = feet;
        this.radius = radius;
        this.rows = rows;
        this.surface = surface;
        this.column = column;
        this.columnX = frame.blockX(a, r);
        this.columnZ = frame.blockZ(a, r);
        this.columnTop = columnTop;
        this.columnBottom = columnBottom;
        double margin = radius + 2.0;
        this.aLo = a - margin / (r - margin);
        this.aHi = a + margin / (r - margin);
        this.rLo = r - margin;
        this.rHi = r + margin;
        this.dLo = Math.min(feet - 3, columnTop);
        this.dHi = Math.max(feet + rows, columnBottom);
    }

    @Override
    java.util.List<double[]> hull() {
        double margin = radius + 1.0;
        double cr = r;
        double[] disc = {a - margin / (r - margin), a + margin / (r - margin), r - margin, r + margin, feet - 3, feet + rows};
        double[] col = {a - 2.5 / cr, a + 2.5 / cr, cr - 2.5, cr + 2.5, columnTop, columnBottom};
        return java.util.List.of(disc, col);
    }

    /** Whether the block is in the column. */
    boolean inColumn(int x, int z) {
        return Math.abs(x - columnX) <= 1 && Math.abs(z - columnZ) <= 1;
    }

    /** Kind of cap: 0 plain, 1 springy, 2 fragile, 3 hot-water cup (layer 4 caps only). */
    int variant() {
        if (passage != RoutePlanner.Type.CAPS || surface != RoutePart.CAP || RouteDress.zone(feet) != RouteDress.GOBLET) {
            return 0;
        }
        int v = (int) Math.floorMod(AbyssNoise.mix(Double.doubleToLongBits(a) * 31L + feet), 100L);
        if (v < 20) {
            return 1;
        } else if (v < 35) {
            // Only thick caps crumble: the row under the fallen one still holds.
            return rows >= 2 ? 2 : 0;
        } else if (v < 47) {
            return radius >= 4.0 ? 3 : 0;
        }
        return 0;
    }

    @Override
    RouteDress dress(int x, int d, int z, double br, double ba, Frame frame) {
        int variant = variant();
        if (variant == 0) {
            return RouteDress.NONE;
        }
        double s = (ba - a) * r;
        double q = br - r;
        double dist2 = s * s + q * q;
        int rel = d - feet;
        if (variant == 1 || variant == 2) {
            return rel == 1 && dist2 <= radius * radius
                    ? (variant == 1 ? RouteDress.BOUNCY_CAP : RouteDress.FRAGILE_CAP) : RouteDress.NONE;
        }
        double basin = radius - 2.0;
        if (dist2 > basin * basin) {
            return RouteDress.NONE;
        }
        if (rel == 1) {
            return RouteDress.HOT_WATER;
        }
        if (rel == 2) {
            return x == columnX && z == columnZ ? RouteDress.STEAM_VENT : RouteDress.CUP_FLOOR;
        }
        return RouteDress.NONE;
    }

    @Override
    RoutePart part(int x, int d, int z, double br, double ba) {
        if (inColumn(x, z) && d >= columnTop && d <= columnBottom) {
            return column;
        }
        double s = (ba - a) * r;
        double q = br - r;
        if (s * s + q * q > radius * radius) {
            return RoutePart.NONE;
        }
        int rel = d - feet;
        if (rel >= 1 && rel <= rows) {
            return surface;
        }
        return rel <= 0 && rel > -3 ? RoutePart.CLEAR : RoutePart.NONE;
    }
}
