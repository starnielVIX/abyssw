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
}
