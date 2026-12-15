package fr.abysse.depth;

/**
 * Single source of truth for the global depth {@code d} (1 block = 1 metre).
 *
 * <p>Every gameplay system (terrain, layers, curse, pressure, ambience) reasons in {@code d},
 * never in raw Y. {@code d = 0} is sea level-ish in the overworld (Y = 64) and {@code d = 20000}
 * is the bottom of the Abyss in {@link AbyssSegment#SEGMENT_5}.
 */
public final class AbyssDepth {
    /** Depth of the bottom of the Abyss. */
    public static final int MAX_DEPTH = 20_000;
    /** Number of blocks shared by two consecutive segments. */
    public static final int OVERLAP = 256;

    private AbyssDepth() {
    }

    /** Global depth of block row {@code y} in {@code segment}. */
    public static int toDepth(AbyssSegment segment, int y) {
        return segment.toDepth(y);
    }

    /** Global depth of a (possibly fractional) entity Y in {@code segment}. */
    public static double toDepth(AbyssSegment segment, double y) {
        return segment.toDepth(y);
    }

    /** Block row holding depth {@code d} in {@code segment}. */
    public static int toY(AbyssSegment segment, int d) {
        return segment.toY(d);
    }

    public static double toY(AbyssSegment segment, double d) {
        return segment.toY(d);
    }

    /**
     * Canonical segment for depth {@code d}: the one an entity travelling downwards would be in.
     * Above the surface (negative {@code d}) this is the overworld; past the bottom it is the
     * last segment.
     */
    public static AbyssSegment canonicalSegment(double d) {
        AbyssSegment segment = AbyssSegment.OVERWORLD;
        while (segment.below() != null && d >= segment.descendThreshold()) {
            segment = segment.below();
        }
        return segment;
    }

    /**
     * Whether depth {@code d} lies in a zone where two segments overlap. Blocks there cannot be
     * placed or broken, since they exist in two dimensions at once.
     */
    public static boolean isInOverlap(int d) {
        for (AbyssSegment segment = AbyssSegment.OVERWORLD; segment.below() != null; segment = segment.below()) {
            AbyssSegment next = segment.below();
            if (d >= next.minDepth() && d <= segment.maxDepth()) {
                return true;
            }
        }
        return false;
    }

    /**
     * The least vertical room between depth {@code d} and the top or bottom edge of whichever
     * dimension a player at {@code d} can be in. Near a seam a player is in the upper segment up to
     * its descend threshold and in the lower one from its ascend threshold, so each edge is at
     * least its room at the thresholds plus the distance from {@code d} to the band between them.
     * A function of {@code d} alone, so the same on both sides of a seam.
     */
    public static double edgeRoom(double d) {
        double best = Double.MAX_VALUE;
        for (AbyssSegment segment = AbyssSegment.OVERWORLD; segment.below() != null; segment = segment.below()) {
            AbyssSegment next = segment.below();
            double from = next.ascendThreshold();
            double to = segment.descendThreshold();
            double room = Math.min(segment.maxDepth() - to, from - next.minDepth());
            double away = d < from ? from - d : d > to ? d - to : 0;
            best = Math.min(best, room + away);
        }
        return best;
    }

    /**
     * Vertical distance from depth {@code d} to the nearest overlap zone (0 inside one). Players
     * always change segment inside an overlap zone, at least 95 blocks from the edge of the
     * dimension, so a function of this distance alone looks the same on both sides of a seam.
     */
    public static double distanceToOverlap(double d) {
        double best = Double.MAX_VALUE;
        for (AbyssSegment segment = AbyssSegment.OVERWORLD; segment.below() != null; segment = segment.below()) {
            double top = segment.below().minDepth();
            double bottom = segment.maxDepth();
            if (d >= top && d <= bottom) {
                return 0;
            }
            best = Math.min(best, d < top ? top - d : d - bottom);
        }
        return best;
    }

    /**
     * Segment an entity at depth {@code d} in {@code segment} must be moved to, or {@code null}
     * if it stays. Moving down: from the descend threshold on; moving up: up to the ascend
     * threshold. The 64-block gap between the two avoids any back and forth.
     */
    public static AbyssSegment transitionTarget(AbyssSegment segment, double d) {
        if (segment.below() != null && d >= segment.descendThreshold()) {
            return segment.below();
        }
        if (segment.above() != null && d <= segment.ascendThreshold()) {
            return segment.above();
        }
        return null;
    }
}
