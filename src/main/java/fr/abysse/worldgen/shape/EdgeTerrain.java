package fr.abysse.worldgen.shape;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Layer 1, the Edge of the Abyss (d 0 to {@value #BOTTOM}): the wall of the hole turned into an
 * immense staircase of terraces, cliffs and overhangs. Pure Java, a function of the seed alone.
 *
 * <p>Shape. Under the rim of the town (a cliff straight down to d ≈ 60) the wall of the hole is
 * hollowed into a bowl that reaches about 800 blocks from the centre, and closes again on the
 * opening of layer 2 at d {@value #BOTTOM}; the shaft stays free on {@value #SHAFT} blocks of
 * radius. The circumference is cut into {@code 12–17} sectors of different widths; each has its
 * own stack of tiers, so that terraces lie at other heights in other directions, with side
 * cliffs where two sectors meet.
 *
 * <p>A tier is a floor (its top at depth {@code top}) and the cliff under its front edge
 * ({@code front}, distance from the centre), down to the next floor. A tier may be undercut: below
 * a slab of {@code slab} rows the wall steps back to {@code under}, so that the next floor runs
 * under it (an overhang). In the polar frame the rock is simply {@code r ≥ W(a, d)} with
 * {@code W} the wall of the tier band holding {@code d}: floors appear where {@code W} steps in,
 * ceilings where it steps back. Front edges, tops and undercuts wander with the angle (lobes,
 * promontories, coves), lips overhang the cliffs by a few blocks, narrow ledges cling to the
 * faces, and gentle hills swell the floors of the meadows.
 *
 * <p>Three zones, blended over about 60 m: the meadows (to d {@value #MEADOWS_END}: low cliffs,
 * broad floors), the great cliffs (to d {@value #CLIFFS_END}: the highest cliffs, narrow
 * terraces and ledges) and the forest of giant trunks (broad plateaus under tall overhangs).
 *
 * <p>Evaluation works per block column: the rock of the whole layer at one column is a bit set
 * worked out once and kept in a small per-thread cache, so sampling and box classification cost
 * a few array lookups.
 */
public final class EdgeTerrain implements Terraces {
    /** Depth of the feet on the last floor, where layer 2 begins. */
    public static final int BOTTOM = 1350;
    /** Top rock row of the last floor. */
    public static final int LAST_FLOOR = BOTTOM + 1;
    /** Rows of rock under the last floor before the wall of layer 2 takes over. */
    public static final int SLAB = 24;
    /** First depth no longer shaped here. */
    public static final int END = LAST_FLOOR + SLAB;
    public static final int MEADOWS_END = 450;
    public static final int CLIFFS_END = 950;
    /** Radius of the shaft that always stays free (unscaled). */
    public static final double SHAFT = 420.0;
    /** Rows of the bit set of a column: depths 0 to END - 1. */
    private static final int ROWS = END;
    private static final int WORDS = (ROWS + 63) >>> 6;

    /** The three parts of the layer, top to bottom. */
    public enum Zone {
        MEADOWS, CLIFFS, TRUNKS
    }

    /** The rim of the hole: where the wall stands at (x, d, z), as the rest of the shape has it. */
    public interface Rim {
        double wall(int x, int d, int z);

        /** The wall at depth d stays within base(d) ± spread(d). */
        double base(int d);

        double spread(int d);
    }

    /** One tier of a sector: a floor and the cliff under its front edge. */
    static final class Tier {
        int top;
        /** Rows to the next floor. */
        int height;
        double front;
        /** Wall under the slab, or NaN when the cliff goes straight down to the next floor. */
        double under = Double.NaN;
        int slab;
        Zone zone;
        double ampFront;
        double ampTop;
        int lipRows;
        double hill;
        int palette;
        long salt;
        /** Ledges: {centre angle, half length in blocks, first row below top, width}. */
        final List<double[]> ledges = new ArrayList<>();

        boolean undercut() {
            return !Double.isNaN(under);
        }

        /** Rows of cliff face visible under the front edge. */
        int face() {
            return undercut() ? slab : height;
        }
    }

    /** A slice of the circumference with its own stack of tiers. */
    static final class Sector {
        final int id;
        /** Relative angle where the sector starts (it ends where the next one starts). */
        final double start;
        final Tier[] tiers;

        Sector(int id, double start, Tier[] tiers) {
            this.id = id;
            this.start = start;
            this.tiers = tiers;
        }
    }

    private final Frame frame;
    private final double scale;
    private final Rim rim;
    private final AbyssNoise angular;
    private final AbyssNoise hills;
    private final AbyssNoise wobble;
    private final Sector[] sectors;
    /** Furthest wall at each depth (with all its wandering), for the shell. */
    private final float[] maxWall;
    private final double shaft;
    private final ThreadLocal<Column[]> cache = ThreadLocal.withInitial(() -> new Column[4096]);

    EdgeTerrain(long abyssSeed, Frame frame, double scale, Rim rim) {
        long seed = AbyssNoise.mix(abyssSeed ^ 0x65646765L);
        this.frame = frame;
        this.scale = scale;
        this.rim = rim;
        this.angular = new AbyssNoise(AbyssNoise.mix(seed + 1));
        this.hills = new AbyssNoise(AbyssNoise.mix(seed + 2));
        this.wobble = new AbyssNoise(AbyssNoise.mix(seed + 3));
        this.shaft = SHAFT * scale;
        SplittableRandom random = new SplittableRandom(seed);
        int count = 12 + random.nextInt(6);
        double[] starts = new double[count];
        double gap = Math.PI * 2.0 / count;
        double origin = -Math.PI + random.nextDouble() * gap;
        for (int i = 0; i < count; i++) {
            starts[i] = RoutePiece.wrap(origin + gap * (i + (random.nextDouble() - 0.5) * 0.55));
        }
        java.util.Arrays.sort(starts);
        this.sectors = new Sector[count];
        for (int i = 0; i < count; i++) {
            double lo = starts[i];
            double hi = i + 1 < count ? starts[i + 1] : starts[0] + Math.PI * 2.0;
            sectors[i] = new Sector(i, lo, tiers(new SplittableRandom(AbyssNoise.mix(seed + 101L * (i + 1))), lo, hi - lo));
        }
        this.maxWall = new float[ROWS];
        for (Sector sector : sectors) {
            for (int j = 0; j < sector.tiers.length; j++) {
                Tier tier = sector.tiers[j];
                int from = Math.max(0, tier.top - 8);
                int to = Math.min(ROWS - 1, j + 1 < sector.tiers.length ? sector.tiers[j + 1].top + 4 : ROWS - 1);
                double wall = Math.max(Double.isNaN(tier.front) ? 0 : tier.front + tier.ampFront,
                        tier.undercut() ? tier.under + tier.ampFront : 0);
                for (int d = from; d <= to; d++) {
                    maxWall[d] = (float) Math.max(maxWall[d], wall);
                }
            }
        }
    }

    // ---------------------------------------------------------------- generation

    /** Furthest back a wall may step at depth d (unscaled): the bowl. */
    static double bowl(int d) {
        if (d < 100) {
            return 560 + (d - 60) * 2.0;
        }
        if (d < 300) {
            return 640 + (d - 100) * 0.8;
        }
        if (d < 1120) {
            return 800;
        }
        return 800 - (d - 1120) * 0.75;
    }

    /** Zone of a floor at depth d, blended over 60 m around the boundaries. */
    static Zone zone(double d) {
        return d < MEADOWS_END ? Zone.MEADOWS : d < CLIFFS_END ? Zone.CLIFFS : Zone.TRUNKS;
    }

    private Tier[] tiers(SplittableRandom random, double start, double width) {
        List<Tier> list = new ArrayList<>();
        double bowlScale = 0.92 + random.nextDouble() * 0.16;
        // Tier 0: the rim of the town, straight down, then the first undercut of the bowl.
        Tier rimTier = new Tier();
        rimTier.top = 0;
        rimTier.front = Double.NaN;
        rimTier.slab = 56 + random.nextInt(14);
        rimTier.zone = Zone.MEADOWS;
        rimTier.palette = random.nextInt(5);
        rimTier.salt = random.nextLong();
        int firstTop = rimTier.slab + 24 + random.nextInt(14);
        rimTier.height = firstTop;
        double front = 500;
        double back = Math.min(bowl(firstTop) * bowlScale, 560 + random.nextDouble() * 80);
        rimTier.under = back;
        list.add(rimTier);
        int top = firstTop;
        double width0 = 30 + random.nextDouble() * 60;
        front = Math.max(frontMin(), Math.min(back - width0, 470 + random.nextDouble() * 60));
        while (true) {
            Tier tier = new Tier();
            tier.top = top;
            tier.zone = zone(top + (random.nextDouble() - 0.5) * 60);
            tier.front = front;
            tier.palette = random.nextInt(5);
            tier.salt = random.nextLong();
            tier.lipRows = 2 + random.nextInt(2);
            tier.hill = switch (tier.zone) {
                case MEADOWS -> 4.0 + random.nextDouble() * 3.0;
                case CLIFFS -> 1.0;
                case TRUNKS -> 2.0;
            };
            double floorWidth = back - front;
            tier.ampFront = Math.min(14.0, Math.max(1.5, floorWidth * 0.18));
            tier.ampTop = 2.0;
            list.add(tier);
            if (top >= LAST_FLOOR) {
                tier.top = LAST_FLOOR;
                tier.height = END - LAST_FLOOR;
                tier.ampTop = 0.0;
                tier.hill = 0.0;
                break;
            }
            int remaining = LAST_FLOOR - top;
            int h = height(random, tier.zone);
            if (remaining <= 60) {
                h = remaining;
            } else if (remaining - h < 16) {
                h = remaining - 16;
            }
            h = Math.max(h, 10);
            int next = top + h;
            boolean last = next >= LAST_FLOOR;
            Zone nextZone = zone(next);
            double w = floorWidth(random, nextZone);
            double target = last ? 455 + random.nextDouble() * 25 : frontMin() + random.nextDouble() * (frontMax(nextZone) - frontMin());
            if (!last && front - 6.0 >= frontMin() + 4.0 && random.nextDouble() < 0.75) {
                // Mostly the next floor juts out past the cliff (a terrace below a terrace, not hidden under it).
                target = Math.min(target, front - 6.0 - random.nextDouble() * Math.min(24.0, front - 10.0 - frontMin()));
            }
            double needBack = Math.max(target + w, last ? 560 : 0);
            if (needBack > front + 2 && h < 16 && remaining - 16 >= 16) {
                // A cliff too low for an alcove would squeeze the next floor against the shaft: make it taller.
                h = 16;
                next = top + h;
            }
            tier.height = h;
            double nextBack;
            boolean undercut = (needBack > front + 2 || random.nextDouble() < chanceOfOverhang(tier.zone)) && h >= 16;
            if (undercut) {
                // The undercut is an alcove at the foot of the cliff: a tall face above, a sheltered strip of
                // the next floor under it.
                tier.slab = Math.max(6, h - alcove(random, tier.zone));
                double limit = bowl(next) * bowlScale;
                tier.under = Math.max(front + 6, Math.min(limit, Math.max(needBack, front + 10 + random.nextDouble() * 30)));
                nextBack = tier.under;
            } else {
                nextBack = front;
            }
            double nextFront = last ? Math.min(target, nextBack - 60) : Math.max(frontMin(), Math.min(target, nextBack - Math.max(3.0, Math.min(w, nextBack - frontMin()))));
            if (!last && nextFront > front - 3.0) {
                // A floor hidden under this one stays under its span, so a shaft through it can reach it.
                nextFront = Math.max(frontMin(), Math.min(nextFront, back - 8.0));
            }
            nextFront = Math.max(frontMin(), Math.min(nextFront, nextBack - 3.0));
            addLedges(random, tier, start, width);
            top = next;
            front = nextFront;
            back = nextBack;
        }
        for (Tier tier : list) {
            tier.front *= scale;
            if (tier.undercut()) {
                tier.under *= scale;
            }
            tier.ampFront *= scale;
        }
        return list.toArray(new Tier[0]);
    }

    private static double frontMin() {
        return SHAFT + 10.0;
    }

    private static double frontMax(Zone zone) {
        return switch (zone) {
            case MEADOWS -> 610;
            case CLIFFS -> 540;
            case TRUNKS -> 580;
        };
    }

    private static double chanceOfOverhang(Zone zone) {
        return switch (zone) {
            case MEADOWS -> 0.2;
            case CLIFFS -> 0.3;
            case TRUNKS -> 0.25;
        };
    }

    private static int alcove(SplittableRandom random, Zone zone) {
        return switch (zone) {
            case MEADOWS -> 8 + random.nextInt(7);
            case CLIFFS -> 8 + random.nextInt(9);
            case TRUNKS -> 14 + random.nextInt(11);
        };
    }

    private static int height(SplittableRandom random, Zone zone) {
        return switch (zone) {
            case MEADOWS -> 12 + random.nextInt(14);
            case CLIFFS -> random.nextDouble() < 0.6 ? 26 + random.nextInt(35) : 16 + random.nextInt(14);
            case TRUNKS -> 34 + random.nextInt(25);
        };
    }

    private static double floorWidth(SplittableRandom random, Zone zone) {
        double roll = random.nextDouble();
        return switch (zone) {
            case MEADOWS -> roll < 0.35 ? 25 + random.nextDouble() * 25 : roll < 0.8 ? 50 + random.nextDouble() * 40 : 90 + random.nextDouble() * 50;
            case CLIFFS -> roll < 0.3 ? 5 + random.nextDouble() * 7 : roll < 0.85 ? 12 + random.nextDouble() * 18 : 40 + random.nextDouble() * 50;
            case TRUNKS -> roll < 0.2 ? 20 + random.nextDouble() * 30 : 50 + random.nextDouble() * 90;
        };
    }

    /** Narrow ledges along the visible face of a tier's cliff, one every 50–100 blocks of arc. */
    private void addLedges(SplittableRandom random, Tier tier, double start, double width) {
        int face = tier.face();
        if (face < 19) {
            return;
        }
        double arc = width * tier.front;
        int count = (int) (arc / (50 + random.nextDouble() * 50)) + (tier.zone == Zone.CLIFFS ? 1 : 0);
        for (int i = 0; i < count; i++) {
            double centre = RoutePiece.wrap(start + random.nextDouble() * width);
            double half = 3 + random.nextDouble() * 9;
            // At least 7 rows of air left under a ledge: never a slit above the floor below.
            int row = tier.lipRows + 4 + random.nextInt(Math.max(1, face - tier.lipRows - 12));
            double ledge = 2 + random.nextInt(3);
            tier.ledges.add(new double[] {centre, half, row, ledge});
        }
    }

    // ---------------------------------------------------------------- columns

    /** The rock of the whole layer at one block column, and the tiers it crosses. */
    public final class Column {
        int x;
        int z;
        boolean valid;
        double r;
        double a;
        Sector sector;
        final long[] rock = new long[WORDS];
        /** First row of each tier band at this column (hills included). */
        int[] start = new int[64];
        double[] fronts = new double[64];
        int tiers;

        public boolean rock(int d) {
            if (d < 0 || d >= ROWS) {
                return false;
            }
            return (rock[d >>> 6] & (1L << (d & 63))) != 0;
        }

        /** Index of the tier band holding depth d (0 = the rim). */
        public int tier(int d) {
            int lo = 0;
            int hi = tiers - 1;
            while (lo < hi) {
                int mid = (lo + hi + 1) >>> 1;
                if (start[mid] <= d) {
                    lo = mid;
                } else {
                    hi = mid - 1;
                }
            }
            return lo;
        }

        public int sector() {
            return sector.id;
        }

        public double radius() {
            return r;
        }

        public double angle() {
            return a;
        }

        public Zone zone(int d) {
            return sector.tiers[tier(d)].zone;
        }

        /** Palette of the cliff at depth d (0–4), so each great cliff has its own hue. */
        public int palette(int d) {
            return sector.tiers[tier(d)].palette;
        }

        /** Front edge of tier band t at this column's angle. */
        public double front(int t) {
            return fronts[t];
        }

        /** Top row of the floor of tier t, hills included. */
        public int floorTop(int t) {
            return start[t];
        }

        public int tierCount() {
            return tiers;
        }

        /** Whether the column of rows [d0, d1] is all rock (1), all air (0) or mixed (-1). */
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

    private Sector sector(double a, double r) {
        // A seam moves a start by at most SEAM. A sector whose plain gap p is at least SEAM keeps a true gap
        // within p ± SEAM; the winner's gap is at most the smallest such p + SEAM, so only sectors with
        // p - SEAM below it can win and the noise is sampled for those alone.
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
            // A ragged seam between sectors: a broad swing plus a finer jag, so the step where the tiers of two
            // sectors meet reads as a ravine or a spur, never as a straight radial cut.
            double seam = 0.12 * wobble.sample(r / 45.0, sector.id * 3.1, 0.5) + 0.035 * wobble.sample(r / 11.0, sector.id * 3.1, 7.5);
            double gap = a - (sector.start + seam);
            gap -= Math.floor(gap / twoPi) * twoPi;
            if (gap < bestGap) {
                bestGap = gap;
                best = sector;
            }
        }
        return best;
    }

    /** Largest shift a seam gives a sector start (0.12 + 0.035, the noise stays within ±1), with a margin. */
    private static final double SEAM = 0.156;

    /** Gap from the start to a, in [-SEAM, 2π - SEAM). */
    private static double plainGap(double a, double start) {
        double twoPi = Math.PI * 2.0;
        double g = a - start + SEAM;
        g -= Math.floor(g / twoPi) * twoPi;
        return g - SEAM;
    }

    /** Noise along the circumference, periodic in the angle, about one swell per {@code wave} blocks at radius r. */
    private double around(double a, double r, double wave, long salt) {
        return around(Math.cos(a), Math.sin(a), r, wave, salt);
    }

    private double around(double cos, double sin, double r, double wave, long salt) {
        double k = r / wave;
        return angular.sample(cos * k, sin * k, (salt & 0xFFFF) * 0.731);
    }

    private void fill(Column column, int x, int z) {
        column.x = x;
        column.z = z;
        column.valid = true;
        double r = frame.radius(x, z);
        double a = frame.angle(x, z);
        column.r = r;
        column.a = a;
        java.util.Arrays.fill(column.rock, 0L);
        if (r < shaft) {
            column.sector = sector(a, r);
            Tier[] tiers = column.sector.tiers;
            column.tiers = tiers.length;
            ensure(column, tiers.length);
            for (int t = 0; t < tiers.length; t++) {
                column.start[t] = tiers[t].top;
                column.fronts[t] = Double.isNaN(tiers[t].front) ? r : tiers[t].front;
            }
            return;
        }
        Sector sector = sector(a, r);
        column.sector = sector;
        Tier[] tiers = sector.tiers;
        int n = tiers.length;
        column.tiers = n;
        ensure(column, n);
        double ca = Math.cos(a);
        double sa = Math.sin(a);
        double hillNoise = Math.max(0.0, hills.sample(x / 38.0, z / 38.0, 3.3) * 1.4 + 0.15);
        int[] tops = new int[n];
        double[] unders = new double[n];
        for (int t = 0; t < n; t++) {
            Tier tier = tiers[t];
            tops[t] = t == 0 ? 0 : tier.top + (int) Math.round(tier.ampTop * around(ca, sa, r, 45, tier.salt));
            unders[t] = tier.undercut() ? tier.under + tier.ampFront * 0.7 * around(ca, sa, r, 70, tier.salt + 7) : Double.NaN;
        }
        for (int t = 0; t < n; t++) {
            Tier tier = tiers[t];
            if (t == 0) {
                column.fronts[0] = Double.NaN;
                column.start[0] = 0;
                continue;
            }
            Tier above = tiers[t - 1];
            double back = above.undercut() ? unders[t - 1] : column.fronts[t - 1];
            if (t == 1 && Double.isNaN(back)) {
                back = unders[0];
            }
            double f = tier.front + tier.ampFront * around(ca, sa, r, 55, tier.salt + 3);
            f = Math.max(shaft + 3.0, Math.min(f, back - 3.0));
            column.fronts[t] = f;
            // Hills raise the floor, never into the ceiling or the lip above.
            int room = above.undercut() ? tops[t] - (tops[t - 1] + above.slab) - 6 : tops[t] - tops[t - 1] - 6;
            int raise = (int) Math.min(Math.max(0, room), Math.floor(tier.hill * hillNoise));
            column.start[t] = tops[t] - raise;
        }
        for (int t = 0; t < n; t++) {
            Tier tier = tiers[t];
            int from = column.start[t];
            int to = t + 1 < n ? column.start[t + 1] : ROWS;
            double front = column.fronts[t];
            int lo = Math.max(0, from);
            int hi = Math.min(to, ROWS);
            if (lo >= hi) {
                continue;
            }
            if (t == 0) {
                int slabEnd = Math.max(lo, Math.min(hi, tier.slab));
                for (int d = lo; d < slabEnd; d++) {
                    double base = rim.base(d);
                    double spread = rim.spread(d);
                    if (r < base - spread - 1 || r < shaft) {
                        continue;
                    }
                    if (r > base + spread + 1 || r >= Math.max(rim.wall(x, d, z), shaft)) {
                        column.rock[d >>> 6] |= 1L << (d & 63);
                    }
                }
                if (r >= Math.max(unders[0], shaft)) {
                    setRange(column.rock, slabEnd, hi);
                }
                continue;
            }
            double lip = Math.max(0.0, around(ca, sa, r, 25, tier.salt + 11)) * 3.2;
            int underStart = tier.undercut() ? Math.max(lo, Math.min(hi, tops[t] + tier.slab)) : hi;
            int lipEnd = Math.max(lo, Math.min(underStart, tops[t] + tier.lipRows));
            if (r >= Math.max(front - lip, shaft)) {
                setRange(column.rock, lo, lipEnd);
            }
            if (r >= Math.max(front, shaft)) {
                setRange(column.rock, lipEnd, underStart);
            }
            for (double[] ledge : tier.ledges) {
                for (int k = 0; k <= 1; k++) {
                    int d = tops[t] + (int) ledge[2] + k;
                    if (d < lipEnd || d >= underStart) {
                        continue;
                    }
                    double wall = front - ledge(tier, a, d - tops[t]);
                    if (r >= Math.max(wall, shaft)) {
                        column.rock[d >>> 6] |= 1L << (d & 63);
                    } else {
                        column.rock[d >>> 6] &= ~(1L << (d & 63));
                    }
                }
            }
            if (underStart < hi && r >= Math.max(Math.max(unders[t], front + 3.0), shaft)) {
                setRange(column.rock, underStart, hi);
            }
        }
    }

    private static void setRange(long[] bits, int from, int to) {
        for (int d = from; d < to; d++) {
            bits[d >>> 6] |= 1L << (d & 63);
        }
    }

    private static void ensure(Column column, int n) {
        if (column.start.length < n) {
            column.start = new int[n];
            column.fronts = new double[n];
        }
    }

    /** How far a ledge sticks out of the face of a tier at this angle and row (0 if none). */
    private double ledge(Tier tier, double a, int row) {
        if (tier.ledges.isEmpty()) {
            return 0.0;
        }
        for (double[] ledge : tier.ledges) {
            if (row < ledge[2] || row > ledge[2] + 1) {
                continue;
            }
            double along = Math.abs(RoutePiece.wrap(a - ledge[0])) * tier.front;
            if (along <= ledge[1]) {
                // Rounded ends.
                double end = ledge[1] - along;
                return Math.min(ledge[3], 1.0 + end);
            }
        }
        return 0.0;
    }

    // ---------------------------------------------------------------- queries

    /** Whether the block (x, d, z), 0 ≤ d &lt; {@link #END}, is rock. */
    public boolean solid(int x, int d, int z) {
        return column(x, z).rock(d);
    }

    /** Smallest radius any rock of the layer reaches (the free shaft). */
    public double shaft() {
        return shaft;
    }

    /** Furthest wall at depth d, all wandering included (0 ≤ d &lt; {@link #END}). */
    public double maxWall(int d) {
        return maxWall[Math.max(0, Math.min(ROWS - 1, d))];
    }

    /**
     * Classifies a box inside the layer exactly: {@link AbyssShape.Region#ALL_ROCK},
     * {@link AbyssShape.Region#ALL_VOID} or {@link AbyssShape.Region#MIXED}.
     */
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

    Frame frame() {
        return frame;
    }

    double scale() {
        return scale;
    }

    // ---------------------------------------------------------------- Terraces

    @Override
    public double shaft(int d) {
        return shaft;
    }

    @Override
    public int end() {
        return END;
    }

    @Override
    public int lastFloor(int x, int z) {
        return LAST_FLOOR;
    }

    @Override
    public int wideUntil() {
        return MEADOWS_END;
    }

    @Override
    public double sectorStart(int i) {
        return sectors[i].start;
    }

    @Override
    public int tierCount(int i) {
        return sectors[i].tiers.length;
    }

    @Override
    public double tierFront(int i, int t) {
        return sectors[i].tiers[t].front;
    }

    @Override
    public int tierTop(int i, int t) {
        return sectors[i].tiers[t].top;
    }

    @Override
    public int sectorAt(int x, int z) {
        return column(x, z).sector();
    }
}
