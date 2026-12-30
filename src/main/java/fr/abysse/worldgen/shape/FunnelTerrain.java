package fr.abysse.worldgen.shape;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Layer 2, the Forest of Temptation (d {@value #TOP} to {@value #END}): plateaus closing in over an inverted forest.
 * Pure Java, a function of the seed alone, so both dimensions that show the seam at d 2,000 write the same blocks.
 *
 * <p>Shape, from the top (user, 2026-12-30: « pas tant en entonnoir … plateaux de plus en plus arbreux, en transition
 * de la couche 1, puis ça se referme presque et débouche sur la forêt inversée »).
 * <ul>
 *   <li>Under the last floor of layer 1 the terraces go on, open to the sky, from an outer wall at about {@value #BOWL}
 *       (just inside the last cliff of layer 1) down towards the centre: in each of 12–17 angular sectors a stack of
 *       tiers, a few broad plateaus (50–100 wide) among many small terraces (5–30), with cliffs of 10–40 between them.
 *       Fronts and tops wander with the angle, sectors meet in ragged side cliffs, broad plateaus swell into low hills:
 *       never a perfect ring. The decor grows denser with depth, from the meadows of layer 1 to a dense jungle.</li>
 *   <li>The last tier of every sector is the rim of a narrow neck (d ≈ 1,955–1,990), about {@value #HOLE} blocks in
 *       radius, that widens below the rim, so the lowest plateaus overhang it.</li>
 *   <li>Under at least 100 rows of rock the inverted forest: a cavern about {@value #CAVERN} blocks in radius whose
 *       ceiling (d ≈ {@value #CEILING}–2,140) is the underside of the bowl, and which narrows in seven rings of ledges
 *       from d {@value #STEPS_TOP} to the opening of the Great Fault (radius 350 at d {@value #END}), where the wall of
 *       the rest of the Abyss takes over ({@link EdgeTerrain.Rim#wall}).</li>
 * </ul>
 *
 * <p>Evaluation works per block column like {@link EdgeTerrain}: the rock of the whole layer at one column is a bit
 * set worked out once and kept in a small per-thread cache.
 */
public final class FunnelTerrain {
    /** First depth shaped here: the row under the slab of the last floor of layer 1. */
    public static final int TOP = EdgeTerrain.END;
    /** First depth no longer shaped here: the top of the Great Fault. */
    public static final int END = 2600;
    /** Radius of the outer wall of the plateaus, unscaled: just inside the last cliff of layer 1 (455–480). */
    public static final double BOWL = 436.0;
    /** Radius of the neck at the bottom of the plateaus, unscaled. */
    public static final double HOLE = 160.0;
    /** Depth of the ceiling of the cavern at the hole. */
    public static final int CEILING = 2100;
    /** Radius of the cavern of the inverted forest, unscaled. */
    public static final double CAVERN = 600.0;
    /** Depth where the cavern starts to narrow in rings of ledges. */
    public static final int STEPS_TOP = 2340;
    /** Rings of ledges between {@link #STEPS_TOP} and {@link #END}. */
    static final int STEPS = 7;
    /** Radius of the last ring of ledges before the shaft of layer 3, unscaled. */
    static final double LAST_STEP = 395.0;
    /** How much the hole widens per row below the rim (the lowest plateaus overhang it). */
    static final double FLARE = 0.3;

    private static final int ROWS = END - TOP;
    private static final int WORDS = (ROWS + 63) >>> 6;

    /** What a column of the bowl is made of. */
    public enum Zone {
        /** Plateaus of the funnel forest. */
        FOREST,
        /** The lowest tiers, within 60 blocks of the neck. */
        RIM,
        /** Over the hole. */
        HOLE
    }

    /** One tier of a sector: a floor at {@code top} and the cliff under its front edge. */
    static final class Tier {
        int top;
        double front;
        double ampFront;
        double hill;
        long salt;
        /** Whether this is one of the broad plateaus. */
        boolean broad;
    }

    /** A slice of the circumference with its own stack of tiers (outermost first). */
    static final class Sector {
        final int id;
        final double start;
        final Tier[] tiers;

        Sector(int id, double start, Tier[] tiers) {
            this.id = id;
            this.start = start;
            this.tiers = tiers;
        }

        int rim() {
            return tiers[tiers.length - 1].top;
        }
    }

    private final Frame frame;
    private final double scale;
    private final EdgeTerrain.Rim rim;
    private final AbyssNoise angular;
    private final AbyssNoise hills;
    private final AbyssNoise wobble;
    private final AbyssNoise ceiling;
    private final Sector[] sectors;
    private final double[] stepRadius = new double[STEPS];
    private final int[] stepTop = new int[STEPS + 1];
    private final float[] maxWall;
    private final long spikeSalt;
    private final ThreadLocal<Column[]> cache = ThreadLocal.withInitial(() -> new Column[4096]);

    FunnelTerrain(long abyssSeed, Frame frame, double scale, EdgeTerrain.Rim rim) {
        long seed = AbyssNoise.mix(abyssSeed ^ 0x66756E6E656CL);
        this.frame = frame;
        this.scale = scale;
        this.rim = rim;
        this.angular = new AbyssNoise(AbyssNoise.mix(seed + 1));
        this.hills = new AbyssNoise(AbyssNoise.mix(seed + 2));
        this.wobble = new AbyssNoise(AbyssNoise.mix(seed + 3));
        this.ceiling = new AbyssNoise(AbyssNoise.mix(seed + 4));
        this.spikeSalt = AbyssNoise.mix(seed + 5);
        SplittableRandom random = new SplittableRandom(seed);
        int count = 12 + random.nextInt(6);
        double[] starts = new double[count];
        double gap = Math.PI * 2.0 / count;
        double origin = -Math.PI + random.nextDouble() * gap;
        for (int i = 0; i < count; i++) {
            starts[i] = RoutePiece.wrap(origin + gap * (i + (random.nextDouble() - 0.5) * 0.55));
        }
        Arrays.sort(starts);
        this.sectors = new Sector[count];
        for (int i = 0; i < count; i++) {
            sectors[i] = new Sector(i, starts[i], tiers(new SplittableRandom(random.nextLong())));
        }
        // Rings of ledges narrowing the cavern down to the shaft of layer 3.
        int band = (END - STEPS_TOP) / STEPS;
        for (int k = 0; k < STEPS; k++) {
            stepTop[k] = STEPS_TOP + k * band + (k == 0 ? 0 : random.nextInt(9) - 4);
            stepRadius[k] = (CAVERN - (CAVERN - LAST_STEP) * (k + 1) / STEPS) * scale;
        }
        stepTop[STEPS] = END;
        this.maxWall = envelope();
    }

    // ---------------------------------------------------------------- planning

    private Tier[] tiers(SplittableRandom random) {
        // Widths from the outer wall to the neck: one or two broad plateaus (50–80) among many small terraces, as many
        // tiers as cliffs of 15–40 rows need for the drop.
        double total = BOWL - HOLE;
        // The first floor lies just under the last floor of layer 1 (its cliff ends at TOP).
        int t0 = TOP + 4 + random.nextInt(8);
        int rimTop = 1955 + random.nextInt(31);
        int drop = rimTop - t0;
        int count = (int) Math.ceil(drop / (24.0 + random.nextDouble() * 6.0)) + 1;
        int bigs = 1 + (random.nextDouble() < 0.5 ? 1 : 0);
        List<Double> widths = new ArrayList<>();
        List<Boolean> broad = new ArrayList<>();
        double bigSum = 0;
        for (int i = 0; i < count; i++) {
            widths.add(0.0);
            broad.add(false);
        }
        for (int b = 0; b < bigs; b++) {
            int at;
            do {
                at = random.nextInt(count - 1);
            } while (broad.get(at));
            double w = 50 + random.nextDouble() * 30;
            widths.set(at, w);
            broad.set(at, true);
            bigSum += w;
        }
        double small = 0;
        double[] weights = new double[count];
        for (int i = 0; i < count; i++) {
            if (!broad.get(i)) {
                weights[i] = 0.4 + random.nextDouble() * 1.4;
                small += weights[i];
            }
        }
        for (int i = 0; i < count; i++) {
            if (!broad.get(i)) {
                widths.set(i, Math.max(5.0, (total - bigSum) * weights[i] / small));
            }
        }
        double sum = 0;
        for (double w : widths) {
            sum += w;
        }
        double factor = total / sum;
        int n = widths.size();
        // Cliffs between consecutive tiers: 10–40 rows, scaled to the drop.
        int[] heights = new int[n - 1];
        if (n > 1) {
            double hs = 0;
            for (int i = 0; i < n - 1; i++) {
                heights[i] = 10 + random.nextInt(31);
                hs += heights[i];
            }
            int given = 0;
            for (int i = 0; i < n - 1; i++) {
                heights[i] = (int) Math.max(10, Math.min(40, Math.round(heights[i] * drop / hs)));
                given += heights[i];
            }
            // Spread what rounding and clamping left over, one row at a time, within 10–40.
            int left = drop - given;
            for (int guard = 0; left != 0 && guard < 10000; guard++) {
                int i = random.nextInt(n - 1);
                if (left > 0 && heights[i] < 40) {
                    heights[i]++;
                    left--;
                } else if (left < 0 && heights[i] > 10) {
                    heights[i]--;
                    left++;
                }
            }
        }
        Tier[] tiers = new Tier[n];
        double front = BOWL;
        int top = t0;
        for (int i = 0; i < n; i++) {
            Tier tier = new Tier();
            double w = widths.get(i) * factor;
            front -= w;
            tier.front = (i == n - 1 ? HOLE : front) * scale;
            tier.top = i == n - 1 ? rimTop : top;
            tier.broad = broad.get(i) && w >= 40;
            tier.ampFront = Math.min(8.0, Math.max(1.0, w * 0.2)) * scale;
            tier.hill = tier.broad ? 3.0 + random.nextDouble() * 3.0 : 0.0;
            tier.salt = random.nextLong();
            tiers[i] = tier;
            if (i < n - 1) {
                top += heights[i];
            }
        }
        return tiers;
    }

    /** Furthest air at each depth, every wandering included, smoothed so that it changes at most 2 blocks a row. */
    private float[] envelope() {
        double[] raw = new double[ROWS];
        double outer = (BOWL + 12) * scale;
        for (int d = TOP; d < END; d++) {
            double air = 0;
            // Bowl: the back of the first tier whose floor lies below d.
            for (Sector sector : sectors) {
                double back = outer;
                for (Tier tier : sector.tiers) {
                    if (tier.top > d) {
                        air = Math.max(air, back + tier.ampFront + 2);
                        break;
                    }
                    back = tier.front + tier.ampFront;
                }
                if (d >= sector.rim()) {
                    air = Math.max(air, holeRadius(0, d, sector.rim()) + 20 * scale);
                }
            }
            if (d >= CEILING - 20) {
                air = Math.max(air, cavernRadius(d) + 26 * scale);
            }
            raw[d - TOP] = d < CEILING - 20 ? Math.min(air, outer) : air;
        }
        float[] out = new float[ROWS];
        for (int i = 0; i < ROWS; i++) {
            double m = 0;
            for (int j = 0; j < ROWS; j++) {
                m = Math.max(m, raw[j] - 2.0 * Math.abs(i - j));
            }
            out[i] = (float) m;
        }
        return out;
    }

    // ---------------------------------------------------------------- profile functions

    /** Noise along the circumference, periodic in the angle, about one swell per {@code wave} blocks at radius r. */
    private double around(double cos, double sin, double r, double wave, long salt) {
        double k = r / wave;
        return angular.sample(cos * k, sin * k, (salt & 0xFFFF) * 0.731);
    }

    /** Outer wall of the bowl at this angle. */
    private double outerWall(double cos, double sin) {
        return (BOWL + 6.0 * around(cos, sin, BOWL, 90, 101)) * scale;
    }

    /** Depth of the roof over a column: the plateaus are open to the sky, under layer 1. */
    private int roof(int x, int z, double r, double outer) {
        return TOP;
    }

    /** Radius of the hole at the rim (angle term only). */
    private double holeEdge(double cos, double sin) {
        return (HOLE + 12.0 * around(cos, sin, HOLE, 50, 202)) * scale;
    }

    /** Radius of the hole at depth d, widening under the rim. {@code edge} = {@link #holeEdge}, 0 for the bound. */
    private double holeRadius(double edge, int d, int rimTop) {
        double base = edge > 0 ? edge : (HOLE + 12.0) * scale;
        return base + Math.max(0, d - rimTop) * FLARE * scale;
    }

    /** Depth of the ceiling of the cavern over a column. */
    private int cavernCeiling(int x, int z, double r) {
        double t = Math.min(1.0, Math.max(0.0, (r - HOLE * scale) / (350.0 * scale)));
        double n = 7.0 * ceiling.sample(x / 34.0, 15.3, z / 34.0) + 3.0 * ceiling.sample(x / 10.0, 21.9, z / 10.0);
        return CEILING + (int) Math.round(30.0 * t + n);
    }

    /** Radius of the cavern at depth d, before the angular wander (used for bounds). */
    private double cavernRadius(int d) {
        if (d < STEPS_TOP) {
            return CAVERN * scale;
        }
        for (int k = STEPS - 1; k >= 0; k--) {
            if (d >= stepTop[k]) {
                return k == STEPS - 1 ? Math.max(stepRadius[k], (350 + 22) * scale) : stepRadius[k];
            }
        }
        return CAVERN * scale;
    }

    // ---------------------------------------------------------------- columns

    /** The rock of the whole layer at one block column. */
    public final class Column {
        int x;
        int z;
        boolean valid;
        double r;
        double a;
        Sector sector;
        final long[] rock = new long[WORDS];
        /** Tier of the bowl under this column, -1 over the hole or outside the bowl. */
        int tier;
        /** Top rock row of the floor of the bowl, or -1 (hole, outer wall). */
        int floor;
        int roof;
        /** Ceiling of the cavern, or -1 where the column is outside the cavern. */
        int ceiling;
        Zone zone;

        public boolean rock(int d) {
            if (d < TOP || d >= END) {
                return false;
            }
            int i = d - TOP;
            return (rock[i >>> 6] & (1L << (i & 63))) != 0;
        }

        public double radius() {
            return r;
        }

        public double angle() {
            return a;
        }

        public int sector() {
            return sector.id;
        }

        /** Tier of the bowl at this column (0 = against the outer wall), -1 over the hole or in the outer wall. */
        public int tier() {
            return tier;
        }

        /** Top rock row of the floor of the bowl (the feet stand at floor - 1), -1 when there is none. */
        public int floor() {
            return floor;
        }

        /** First row of air under the roof. */
        public int roof() {
            return roof;
        }

        /** Top row of air of the cavern under the bowl, -1 outside the cavern. */
        public int cavernTop() {
            return ceiling;
        }

        public Zone zone() {
            return zone;
        }

        /** Depth of the rim of the neck in this column's sector. */
        public int rimTop() {
            return sector.rim();
        }

        /** Whether this column's tier is one of the broad plateaus. */
        public boolean broad() {
            return tier >= 0 && sector.tiers[tier].broad;
        }

        int uniform(int d0, int d1) {
            boolean anyRock = false;
            boolean anyAir = false;
            for (int d = d0; d <= d1; d++) {
                if (rock(d)) {
                    anyRock = true;
                } else {
                    anyAir = true;
                }
                if (anyRock && anyAir) {
                    return -1;
                }
            }
            return anyRock ? 1 : 0;
        }
    }

    /** The column at (x, z), from the per-thread cache. */
    public Column column(int x, int z) {
        Column[] slots = cache.get();
        int slot = (x & 63) | (z & 63) << 6;
        Column column = slots[slot];
        if (column == null) {
            column = new Column();
            slots[slot] = column;
        }
        if (!column.valid || column.x != x || column.z != z) {
            fill(column, x, z);
        }
        return column;
    }

    private static final double SEAM = 0.156;

    private static double plainGap(double a, double start) {
        double twoPi = Math.PI * 2.0;
        double g = a - start + SEAM;
        g -= Math.floor(g / twoPi) * twoPi;
        return g - SEAM;
    }

    private Sector sector(double a, double r) {
        double twoPi = Math.PI * 2.0;
        double minUpper = Double.MAX_VALUE;
        for (Sector sector : sectors) {
            double p = plainGap(a, sector.start);
            if (p >= SEAM) {
                minUpper = Math.min(minUpper, p + SEAM);
            }
        }
        Sector best = sectors[sectors.length - 1];
        double bestGap = Double.MAX_VALUE;
        for (Sector sector : sectors) {
            if (plainGap(a, sector.start) - SEAM > minUpper) {
                continue;
            }
            // A ragged seam, but smooth enough along the radius that no column of one sector stands alone in the other.
            double seam = 0.12 * wobble.sample(r / 45.0, sector.id * 3.1, 0.5) + 0.02 * wobble.sample(r / 24.0, sector.id * 3.1, 7.5);
            double gap = a - (sector.start + seam);
            gap -= Math.floor(gap / twoPi) * twoPi;
            if (gap < bestGap) {
                bestGap = gap;
                best = sector;
            }
        }
        return best;
    }

    private void fill(Column c, int x, int z) {
        c.x = x;
        c.z = z;
        c.valid = true;
        double r = frame.radius(x, z);
        double a = frame.angle(x, z);
        c.r = r;
        c.a = a;
        long[] open = c.rock;
        Arrays.fill(open, 0L);
        double ca = Math.cos(a);
        double sa = Math.sin(a);
        Sector sector = sector(a, r);
        c.sector = sector;
        double outer = outerWall(ca, sa);
        double hole = holeEdge(ca, sa);
        c.roof = roof(x, z, r, outer);
        Tier[] tiers = sector.tiers;
        int n = tiers.length;
        // Which tier holds the column: walk the wandering fronts from the outer wall inwards.
        c.tier = -1;
        c.floor = -1;
        if (r < outer) {
            double back = outer;
            for (int t = 0; t < n; t++) {
                Tier tier = tiers[t];
                double f;
                if (t == n - 1) {
                    f = hole;
                } else {
                    f = tier.front + tier.ampFront * around(ca, sa, r, 55, tier.salt);
                    f = Math.max(hole + 3.0, Math.min(f, back - 3.0));
                }
                if (r >= f) {
                    c.tier = t;
                    int top = tier.top + (int) Math.round(2.0 * around(ca, sa, r, 45, tier.salt + 5));
                    if (tier.hill > 0) {
                        double swell = Math.max(0.0, hills.sample(x / 38.0, z / 38.0, 3.3) * 1.4 + 0.1);
                        // A hill never comes within 6 rows of the floor above.
                        int above = t == 0 ? TOP : tiers[t - 1].top + 6;
                        top = Math.max(above, top - (int) Math.floor(tier.hill * swell));
                    }
                    // Never closer than 10 rows to the roof.
                    c.floor = Math.max(top, c.roof + 10);
                    break;
                }
                back = f;
            }
        }
        int rimTop = sector.rim();
        c.zone = c.tier < 0 ? (r < outer ? Zone.HOLE : Zone.FOREST) : r < hole + 60 * scale ? Zone.RIM : Zone.FOREST;
        int ceil = cavernCeiling(x, z, r);
        double cav = CAVERN * scale + 20.0 * scale * around(ca, sa, CAVERN, 120, 303);
        if (r < cav && r >= hole + 50 * scale) {
            // Rock stalactites hang from the ceiling (not over the hole, whose underside is the flare).
            ceil += stalactite(x, z);
        }
        c.ceiling = r < cav ? ceil : -1;
        if (r < outer) {
            if (c.floor < 0) {
                // Over the hole: open from the roof all the way down.
                setRange(open, c.roof, END);
            } else {
                setRange(open, c.roof, c.floor);
                if (r >= hole) {
                    // Under the rim the hole widens: the lowest plateaus overhang it.
                    int from = rimTop + (int) Math.ceil((r - hole) / (FLARE * scale));
                    setRange(open, Math.max(rimTop, from), ceil);
                }
            }
        }
        if (c.floor >= 0 || r >= outer) {
            {
                if (r < cav) {
                    // The cavern, then its rings of ledges.
                    for (int k = -1; k < STEPS; k++) {
                        int lo = k < 0 ? ceil : Math.max(ceil, stepTop[k]);
                        int hi = k < 0 ? STEPS_TOP : stepTop[k + 1];
                        if (lo >= hi) {
                            continue;
                        }
                        double wall = k < 0 ? cav : stepRadius[k] + 10.0 * scale * around(ca, sa, stepRadius[k], 60, 404 + k);
                        if (k == STEPS - 1) {
                            // The last ring narrows by 2 a row, then the wall of layer 3 takes over on the last rows.
                            for (int d = lo; d < hi; d++) {
                                double w = d < lo + 12 ? wall : Math.max(rim.wall(x, d, z), d >= END - 8 ? 0 : wall - (d - lo - 12) * 2.0 * scale);
                                if (r < w) {
                                    setRange(open, d, d + 1);
                                }
                            }
                        } else if (r < wall) {
                            setRange(open, lo, hi);
                        }
                    }
                }
            }
        }
        // Rock is whatever stayed closed.
        for (int w = 0; w < WORDS; w++) {
            open[w] = ~open[w];
        }
        int tail = ROWS & 63;
        if (tail != 0) {
            open[WORDS - 1] &= (1L << tail) - 1;
        }
    }

    /** Cells of the stalactites of the cavern ceiling. */
    private static final int SPIKE_CELL = 9;
    /** Longest stalactite. */
    static final int SPIKE_MAX = 26;

    /** How far the rock of the ceiling hangs down at this column: cones 1.5–4 wide and 6–26 long, one cell in three. */
    private int stalactite(int x, int z) {
        int cx = Math.floorDiv(x, SPIKE_CELL);
        int cz = Math.floorDiv(z, SPIKE_CELL);
        double best = 0;
        for (int i = cx - 1; i <= cx + 1; i++) {
            for (int k = cz - 1; k <= cz + 1; k++) {
                long h = AbyssNoise.mix(spikeSalt ^ (i * 0x9E3779B97F4A7C15L) ^ (k * 0xC2B2AE3D27D4EB4FL));
                if (AbyssNoise.unit(h) >= 0.33) {
                    continue;
                }
                double px = (i + AbyssNoise.unit(AbyssNoise.mix(h + 1))) * SPIKE_CELL;
                double pz = (k + AbyssNoise.unit(AbyssNoise.mix(h + 2))) * SPIKE_CELL;
                double radius = 1.5 + 2.5 * AbyssNoise.unit(AbyssNoise.mix(h + 3));
                double length = 6 + (SPIKE_MAX - 6) * AbyssNoise.unit(AbyssNoise.mix(h + 4));
                double dist = Math.hypot(x + 0.5 - px, z + 0.5 - pz);
                if (dist < radius) {
                    best = Math.max(best, length * Math.pow(1.0 - dist / radius, 1.3));
                }
            }
        }
        return (int) Math.floor(best);
    }

    /** Marks rows [from, to) (depths) in a bit set of the layer. */
    private static void setRange(long[] bits, int from, int to) {
        int lo = Math.max(from, TOP) - TOP;
        int hi = Math.min(to, END) - TOP;
        for (int i = lo; i < hi; i++) {
            bits[i >>> 6] |= 1L << (i & 63);
        }
    }

    // ---------------------------------------------------------------- queries

    /** Whether the block (x, d, z), {@link #TOP} ≤ d &lt; {@link #END}, is rock. */
    public boolean solid(int x, int d, int z) {
        return column(x, z).rock(d);
    }

    /** Furthest air at depth d, all wandering included ({@link #TOP} ≤ d &lt; {@link #END}). */
    public double maxWall(int d) {
        return maxWall[Math.max(0, Math.min(ROWS - 1, d - TOP))];
    }

    /** Radius below which a column is always void at depth d (the hole, then the cavern). */
    public double shaft(int d) {
        double free = (HOLE - 13.0) * scale;
        if (d > CEILING + 41 + SPIKE_MAX && d < STEPS_TOP) {
            free = (CAVERN - 21.0) * scale;
        } else if (d >= STEPS_TOP) {
            int k = STEPS - 1;
            while (k > 0 && d < stepTop[k]) {
                k--;
            }
            double ring = stepRadius[k] - 11.0 * scale;
            if (k == STEPS - 1) {
                ring = Math.min(ring, 350.0 * scale - AbyssShape.WALL_AMPLITUDE - 1.0);
            }
            free = Math.max(free, ring);
        }
        return free;
    }

    /** Classifies a box inside the layer exactly: ALL_ROCK, ALL_VOID or MIXED. */
    AbyssShape.Region classify(int x0, int z0, int x1, int z1, int d0, int d1) {
        int kind = -2;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                int u = column(x, z).uniform(d0, d1);
                if (u < 0 || kind != -2 && u != kind) {
                    return AbyssShape.Region.MIXED;
                }
                kind = u;
            }
        }
        return kind == 1 ? AbyssShape.Region.ALL_ROCK : AbyssShape.Region.ALL_VOID;
    }

    public int sectorCount() {
        return sectors.length;
    }

    Sector[] sectors() {
        return sectors;
    }

    /** Depth of the rim of the hole in the sector holding column (x, z). */
    public int rimTop(int x, int z) {
        return column(x, z).sector.rim();
    }

    /** Inner radius of the ring of ledges k (its front, over the void). */
    double ledgeRadius(int k) {
        return stepRadius[k];
    }

    /** Depths of the rings of ledges (STEPS + 1 values, the last is {@link #END}). */
    int[] stepTops() {
        return stepTop.clone();
    }

    Frame frame() {
        return frame;
    }

    double scale() {
        return scale;
    }
}
