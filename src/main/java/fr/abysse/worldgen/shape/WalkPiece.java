package fr.abysse.worldgen.shape;

import java.util.ArrayList;
import java.util.List;

/**
 * A straight stretch of path between two points (ledge, stairs, tunnel, walkway, bridge): a floor
 * under the feet and carved headroom above, following the segment from (a0, r0, d0) to
 * (a1, r1, d1) in the (arc length, radius) plane. The feet go down linearly with the distance
 * along, plus an optional sag in the middle (suspended bridges). Ends are rounded, so consecutive
 * pieces join at any angle.
 */
final class WalkPiece extends RoutePiece {
    final double a0;
    final double r0;
    final int d0;
    final double a1;
    final double r1;
    final int d1;
    final double half;
    final int headroom;
    final int floorRows;
    final RoutePart floor;
    final int sag;
    final boolean holes;
    private final double rRef;
    private final double sEnd;
    private final double qEnd;
    private final double length2;

    /**
     * @param width     path width in blocks
     * @param headroom  rows of air from the feet up
     * @param floorRows rows of floor under the feet
     * @param floor     {@link RoutePart#FLOOR} or {@link RoutePart#PLANKS}
     * @param sag       extra depth of the middle of the piece (bridges)
     * @param holes     whether planks are missing here and there on one side
     */
    WalkPiece(double a0, double r0, int d0, double a1, double r1, int d1, double width, int headroom, int floorRows,
            RoutePart floor, int sag, boolean holes) {
        this.a0 = a0;
        this.r0 = r0;
        this.d0 = d0;
        this.a1 = a1;
        this.r1 = r1;
        this.d1 = d1;
        this.half = width / 2.0;
        this.headroom = headroom;
        this.floorRows = floorRows;
        this.floor = floor;
        this.sag = sag;
        this.holes = holes;
        this.rRef = (r0 + r1) / 2.0;
        this.sEnd = (a1 - a0) * rRef;
        this.qEnd = r1 - r0;
        this.length2 = Math.max(1e-9, sEnd * sEnd + qEnd * qEnd);
        double margin = half + 0.5;
        this.aLo = Math.min(a0, a1) - margin / Math.min(r0, r1);
        this.aHi = Math.max(a0, a1) + margin / Math.min(r0, r1);
        this.rLo = Math.min(r0, r1) - margin;
        this.rHi = Math.max(r0, r1) + margin;
        this.dLo = Math.min(d0, d1) - headroom + 1;
        this.dHi = Math.max(d0, d1) + sag + floorRows;
    }

    /** Horizontal length of the piece. */
    double length() {
        return Math.sqrt(length2);
    }

    /**
     * Feet depth at fraction {@code u} of the way. The first {@link #landing} blocks are flat, at
     * the height where the previous stretch ends, so that the start of a stretch never cuts into
     * the end of the one before it.
     */
    int feetAt(double u) {
        double length = Math.sqrt(length2);
        double landing = landing();
        double t = length <= landing ? u : Math.max(0.0, (u * length - landing) / (length - landing));
        return (int) Math.floor(d0 + t * (d1 - d0) + sag * Math.sin(Math.PI * u) + 0.5);
    }

    /** Length of the flat start. */
    double landing() {
        return Math.min(half + 0.5, Math.sqrt(length2) / 3.0);
    }

    @Override
    RoutePart part(int x, int d, int z, double r, double a) {
        double s = (a - a0) * rRef;
        double q = r - r0;
        double u = (s * sEnd + q * qEnd) / length2;
        u = Math.max(0.0, Math.min(1.0, u));
        double ls = s - u * sEnd;
        double lq = q - u * qEnd;
        double lateral2 = ls * ls + lq * lq;
        if (lateral2 > half * half) {
            return RoutePart.NONE;
        }
        int rel = d - feetAt(u);
        if (rel <= 0) {
            return rel > -headroom ? RoutePart.AIR : RoutePart.NONE;
        }
        if (rel > floorRows) {
            return RoutePart.NONE;
        }
        if (holes && u > 0.08 && u < 0.92) {
            // Missing planks on the left lane only: the right lane always holds.
            double side = sEnd * lq - qEnd * ls;
            int step = (int) Math.floor(u * Math.sqrt(length2));
            long hash = AbyssNoise.mix((long) step * 0x9E3779B97F4A7C15L + Double.doubleToLongBits(a0));
            if (side / Math.sqrt(length2) > 0.25 && (hash & 3) == 0) {
                return RoutePart.NONE;
            }
        }
        return floor;
    }

    /** Index of this piece among the {@code pieceCount} pieces a long walk was cut into (0 of 1 when whole). */
    private int pieceIndex;
    private int pieceCount = 1;

    void stretch(int index, int count) {
        pieceIndex = index;
        pieceCount = count;
    }

    @Override
    RouteDress dress(int x, int d, int z, double r, double a, Frame frame) {
        int zone = RouteDress.zone(d0);
        if (zone == 0) {
            return RouteDress.NONE;
        }
        double s = (a - a0) * rRef;
        double q = r - r0;
        double u = Math.max(0.0, Math.min(1.0, (s * sEnd + q * qEnd) / length2));
        double ls = s - u * sEnd;
        double lq = q - u * qEnd;
        if (ls * ls + lq * lq > half * half) {
            return RouteDress.NONE;
        }
        int rel = d - feetAt(u);
        double length = Math.sqrt(length2);
        long salt = AbyssNoise.mix(Double.doubleToLongBits(a0) * 31L + Double.doubleToLongBits(r0) + ((long) d0 << 32));
        int step = (int) Math.floor(u * length);
        long hash = AbyssNoise.mix(salt + step * 0x9E3779B97F4A7C15L);
        // Away from the ends, where the next passages join, and along the wall (the void on the inner side).
        boolean inner = length >= 10.0 && u * length > 4.0 && (1.0 - u) * length > 4.0;
        boolean along = Math.abs(qEnd) < 0.35 * length;
        boolean trail = passage == RoutePlanner.Type.LEDGE || passage == RoutePlanner.Type.STAIRS
                || passage == RoutePlanner.Type.LADDER;
        if (rel == 1 && floor == RoutePart.FLOOR) {
            long b = RouteDress.block(salt, x, d, z);
            if (zone == RouteDress.CLIFFS && trail) {
                return (b & 3) == 0 ? RouteDress.COARSE_DIRT : RouteDress.DIRT_PATH;
            }
            if (zone == RouteDress.JUNGLE && (trail || passage == RoutePlanner.Type.TUNNEL)) {
                int k = (int) Math.floorMod(b, 5L);
                return k < 2 ? RouteDress.COARSE_DIRT : k < 4 ? RouteDress.DIRT_PATH : RouteDress.ROOTED_DIRT;
            }
            return RouteDress.NONE;
        }
        if (rel == floorRows + 1) {
            boolean rooted = (zone == RouteDress.JUNGLE || zone == RouteDress.INVERTED_FOREST)
                    && passage != RoutePlanner.Type.TUNNEL;
            return rooted && (RouteDress.block(salt, x, d, z) & 3) == 0 ? RouteDress.HANGING_ROOTS : RouteDress.NONE;
        }
        // A walk cut into short pieces (the ways of the plateaus): the place along the whole walk decides.
        boolean wholeInner = pieceCount > 1 && length * pieceCount >= 10.0 && (pieceIndex + u) * length > 4.0
                && (pieceCount - pieceIndex - u) * length > 4.0;
        if (zone == RouteDress.JUNGLE && passage == RoutePlanner.Type.LEDGE && (pieceCount > 1 ? wholeInner : length >= 5.0 && length < 10.0)
                && along && lq > 0.3 && rel == 0) {
            // A trunk lying along one side of a path of the plateaus, three blocks long, about one walk piece in three
            // (a short step of a walk on its own keeps one block clear at each end).
            long t = AbyssNoise.mix(salt + 0x7F4A7C15L);
            int start = pieceCount > 1 ? (int) Math.floorMod(t, Math.max(1L, (long) length - 3)) : 1;
            if (Math.floorMod(t >>> 20, 3L) == 0 && step >= start && step < start + 3) {
                int dx = frame.blockX(a1, r1) - frame.blockX(a0, r0);
                int dz = frame.blockZ(a1, r1) - frame.blockZ(a0, r0);
                return Math.abs(dx) >= Math.abs(dz) ? RouteDress.LOG_X : RouteDress.LOG_Z;
            }
            return RouteDress.NONE;
        }
        if (!inner) {
            return RouteDress.NONE;
        }
        if (zone == RouteDress.CLIFFS && passage == RoutePlanner.Type.LEDGE && along && lq < -0.5) {
            // Broken fence on the void side: posts missing here and there, whole runs gone.
            long run = AbyssNoise.mix(salt + (step / 6) * 0x51AF5L);
            boolean post = Math.floorMod(hash, 5L) != 0 && (run & 3) != 0;
            if (post && rel == 0) {
                return RouteDress.FENCE;
            }
            if (post && rel == -1 && step % 12 == 6) {
                return RouteDress.LANTERN;
            }
            return RouteDress.NONE;
        }
        if (zone == RouteDress.JUNGLE && passage == RoutePlanner.Type.LEDGE && along && lq > 0.5 && rel == 0) {
            // A trunk lying along the wall side, four blocks long, once in a while.
            int bucket = step / 24;
            long t = AbyssNoise.mix(salt + bucket * 0x7F4A7C15L);
            int start = bucket * 24 + (int) Math.floorMod(t, 16L);
            if (((t >>> 20) & 1) == 0 && step >= start && step < start + 4) {
                int dx = frame.blockX(a1, r1) - frame.blockX(a0, r0);
                int dz = frame.blockZ(a1, r1) - frame.blockZ(a0, r0);
                return Math.abs(dx) >= Math.abs(dz) ? RouteDress.LOG_X : RouteDress.LOG_Z;
            }
            return RouteDress.NONE;
        }
        if (zone == RouteDress.GREAT_FAULT && rel == 0
                && (passage == RoutePlanner.Type.LEDGE || passage == RoutePlanner.Type.TUNNEL)) {
            // Explorers' traces on one edge of the path: burnt torches, now and then a skull.
            double side = (sEnd * lq - qEnd * ls) / length;
            if (side < half - 1.0) {
                return RouteDress.NONE;
            }
            int k = (int) Math.floorMod(hash, 36L);
            return k == 0 ? RouteDress.BURNT_TORCH : k == 1 ? RouteDress.SKULL : RouteDress.NONE;
        }
        return RouteDress.NONE;
    }

    @Override
    List<double[]> hull() {
        double length = length();
        int parts = Math.max(1, (int) Math.ceil(length / 4.0));
        List<double[]> boxes = new ArrayList<>(parts);
        double margin = half + 0.5;
        for (int i = 0; i < parts; i++) {
            double u0 = (double) i / parts;
            double u1 = (double) (i + 1) / parts;
            double pa0 = a0 + u0 * (a1 - a0);
            double pa1 = a0 + u1 * (a1 - a0);
            double pr0 = r0 + u0 * (r1 - r0);
            double pr1 = r0 + u1 * (r1 - r0);
            int f0 = Math.min(feetAt(u0), feetAt(u1));
            int f1 = Math.max(feetAt(u0), feetAt(u1));
            if (sag > 0) {
                f1 = Math.max(f1, feetAt((u0 + u1) / 2.0));
            }
            double rMin = Math.min(pr0, pr1);
            boxes.add(new double[] {
                Math.min(pa0, pa1) - margin / rMin, Math.max(pa0, pa1) + margin / rMin,
                rMin - margin, Math.max(pr0, pr1) + margin,
                f0 - headroom + 1, f1 + floorRows});
        }
        return boxes;
    }
}
