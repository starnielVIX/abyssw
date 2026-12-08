package fr.abysse.depth;

/**
 * One vertical slice of the Abyss. Each slice is a dimension whose Y range maps linearly
 * onto a window of the global depth {@code d}. Consecutive slices overlap by
 * {@link AbyssDepth#OVERLAP} blocks so that terrain can be generated identically on both
 * sides of a transition.
 *
 * <p>Pure data: no Minecraft classes are referenced here so it can be unit-tested without
 * bootstrapping the game. Dimension keys live in {@link AbyssDimensions}.
 */
public enum AbyssSegment {
    //            path          minY   height  d at y = 0     descend at d >=   ascend at d <=
    OVERWORLD(   "overworld",  -2032,  2352,        64,           2000,             Integer.MIN_VALUE),
    SEGMENT_1(   "segment_1",  -2032,  4064,  1840 + 2032,        5808,             1936),
    SEGMENT_2(   "segment_2",  -2032,  4064,  5648 + 2032,        9616,             5744),
    SEGMENT_3(   "segment_3",  -2032,  4064,  9456 + 2032,       13424,             9552),
    SEGMENT_4(   "segment_4",  -2032,  4064, 13264 + 2032,       17232,            13360),
    SEGMENT_5(   "segment_5",   -896,  2928, 17072 + 2032, Integer.MAX_VALUE,      17168);

    private final String path;
    private final int minY;
    private final int height;
    /** Depth at Y = 0, so that {@code d = depthAtY0 - y}. */
    private final int depthAtY0;
    /** Moving down: reaching this depth sends the entity to the next segment. */
    private final int descendThreshold;
    /** Moving up: reaching this depth sends the entity to the previous segment. */
    private final int ascendThreshold;

    AbyssSegment(String path, int minY, int height, int depthAtY0, int descendThreshold, int ascendThreshold) {
        this.path = path;
        this.minY = minY;
        this.height = height;
        this.depthAtY0 = depthAtY0;
        this.descendThreshold = descendThreshold;
        this.ascendThreshold = ascendThreshold;
    }

    /** Registry path of the dimension ({@code minecraft:overworld} or {@code abysse:segment_N}). */
    public String path() {
        return path;
    }

    public boolean isOverworld() {
        return this == OVERWORLD;
    }

    public int minY() {
        return minY;
    }

    public int height() {
        return height;
    }

    /** Highest buildable Y (inclusive). */
    public int maxY() {
        return minY + height - 1;
    }

    /** Smallest global depth covered (at {@link #maxY()}). */
    public int minDepth() {
        return toDepth(maxY());
    }

    /** Largest global depth covered (at {@link #minY()}). */
    public int maxDepth() {
        return toDepth(minY);
    }

    public int descendThreshold() {
        return descendThreshold;
    }

    public int ascendThreshold() {
        return ascendThreshold;
    }

    /** Global depth of block row {@code y}. Valid for any {@code y}, even outside the build range. */
    public int toDepth(int y) {
        return depthAtY0 - y;
    }

    /** Continuous version for entity positions: {@code d = depthAtY0 - y}. */
    public double toDepth(double y) {
        return depthAtY0 - y;
    }

    /** Block row {@code y} holding global depth {@code d} in this segment. */
    public int toY(int d) {
        return depthAtY0 - d;
    }

    public double toY(double d) {
        return depthAtY0 - d;
    }

    /** Whether this segment's build range contains global depth {@code d}. */
    public boolean containsDepth(int d) {
        return d >= minDepth() && d <= maxDepth();
    }

    /** Segment directly below, or {@code null} for the last one. */
    public AbyssSegment below() {
        int next = ordinal() + 1;
        return next < VALUES.length ? VALUES[next] : null;
    }

    /** Segment directly above, or {@code null} for the overworld. */
    public AbyssSegment above() {
        return ordinal() > 0 ? VALUES[ordinal() - 1] : null;
    }

    private static final AbyssSegment[] VALUES = values();

    public static AbyssSegment byPath(String path) {
        for (AbyssSegment segment : VALUES) {
            if (segment.path.equals(path)) {
                return segment;
            }
        }
        return null;
    }
}
