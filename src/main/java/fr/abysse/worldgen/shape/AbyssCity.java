package fr.abysse.worldgen.shape;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.function.IntToDoubleFunction;

/**
 * Layer 6: one immense ruined city covering the funnel that narrows from the width of the Sea of
 * Corpses (2 km, under its floor at d 13,030) to the shaft of layer 7 (600 m, at d 15,500).
 *
 * <p>The ground of the funnel is a single spiral street, about 46 m wide, that turns {@link #TURNS}
 * times around the axis, going down 175 m a turn: under its inner edge a cliff falls to the next
 * turn. Along the spiral the street is cut into flat stretches (45–115 m) joined by ramps of steps.
 * Buildings stand on the grid of the city wherever a lot fits on one stretch; the cliffs are pierced
 * with rows of cave dwellings. The way down from one turn to the next is never marked: spiral stairs
 * cut in the cliff under a pavilion, or round stair towers standing at its foot, every 300–500 m.
 * Megastructures of golden stone rise from the streets (towers up to 250 m, tilted over the void,
 * giant arches, towers lying in the streets), ruins hang under the floor of the sea, and boulders of
 * pale green moss sit everywhere. The living city « le Fanal » ({@link CityMushroom}) stands in a
 * cave of the second turn, a short walk from the elevator foot (relative angle 0, first turn), and
 * the route of layer 7 starts on the flat ring at the bottom, under the Front.
 *
 * <p>Pure function of the seed and the centre, like the rest of the shape: everything is planned
 * once (stretches, ways, megastructures, lots) and drawn from hashes and noise.
 */
public final class AbyssCity {
    /** First row of the city: under the rock floor of the sea. */
    public static final int TOP = IdoFront.FLOOR_BOTTOM;
    /** Feet on the first turn, at the elevator foot. */
    public static final int FIRST_FEET = IdoFront.FOOT_FEET;
    /** Feet on the ring at the bottom, where the route of layer 7 starts. */
    public static final int LAST_FEET = 15500;
    /** Room between the outer edge of the spiral and the mean wall of layer 6. */
    public static final int MARGIN = 60;
    /** Turns of the spiral. */
    public static final int TURNS = 14;
    /** Unscaled radius of the outer edge of the first turn at the elevator foot. */
    static final double OUTER = 996;
    /** Unscaled radius of the open shaft of layer 7. */
    static final double SHAFT = 300;
    static final int CELL = 20;
    static final int STREET = 4;
    /** Rock under the ring at the bottom, over the shaft of layer 7. */
    static final int SLAB = 12;
    /** Steps of a ramp per block of arc. */
    static final double GRADE = 0.75;
    /** Width of the parapet strip along the inner edge of the street. */
    static final double EDGE = 1.6;
    /** Cave dwellings: arc of one, rows of a storey, depth into the rock. */
    static final int ROOM_ARC = 14;
    static final int ROOM_ROWS = 12;
    static final int ROOM_DEPTH = 8;
    private static final int INDEX = 32;
    private static final int CACHE = 4096;

    private static final int ABOVE = 0;
    private static final int BAND = 1;
    private static final int SHAFT_KIND = 2;

    private final long seed;
    private final Frame frame;
    private final int cx;
    private final int cz;
    private final AbyssNoise noise;
    private final double r0;
    private final double r7;
    private final double width;
    private final double pitch;
    private final double tMin;
    private final double tEnd;
    private final double[] stretchStart;
    private final int[] stretchFeet;
    private final CityMushroom mushroom;
    private final List<CityPiece> pieces = new ArrayList<>();
    private final List<CityPiece.Way> ways = new ArrayList<>();
    private final CityPiece[][] index;
    private final int indexHalf;
    private final int grid;
    private final CityLots.Lot[] lots;
    private final int[] lotFeet;
    private final int[] lotBand;
    private final Set<Integer> claimed = new HashSet<>();
    private final int[][] camps = new int[TURNS + 1][];
    private final int[] start;
    private final ThreadLocal<Column[]> cache = ThreadLocal.withInitial(() -> new Column[CACHE]);

    /** What the city knows about one column. */
    static final class Column {
        int lx;
        int lz;
        int kind;
        int band;
        double t;
        double r;
        /** Distance from the outer edge (the foot of the cliff above) and from the inner edge. */
        double xr;
        double xi;
        /** Radius of the inner edge at this point of the spiral. */
        double edge;
        int stretch;
        int feet;
        boolean ramp;
        boolean carved;
        /** Lot standing on this column, its spot (u, v), or null. */
        CityLots.Lot lot;
        int u;
        int v;
        boolean street;
        CityPart floor;
        /** Highest row (smallest d) that may hold anything but air above the ground. */
        int highest;
        /** Row 0 of a lantern post on the edge, a gap in the parapet, a parapet. */
        int edgeKind;
    }

    /** Unscaled radius of the outer edge of the spiral at depth d (the funnel of layer 6). */
    public static double edgeRadius(double d) {
        double w = (OUTER - SHAFT) / (TURNS + 1);
        double p = (double) (LAST_FEET - FIRST_FEET) / TURNS;
        double c = Math.max(13000, Math.min(LAST_FEET, d));
        return OUTER - (c - FIRST_FEET) * w / p;
    }

    AbyssCity(long abyssSeed, Frame frame, IntToDoubleFunction voidRadius, IdoFront front) {
        this.seed = AbyssNoise.mix(abyssSeed ^ 0x6369747921L);
        this.frame = frame;
        this.cx = (int) Math.round(frame.centerX());
        this.cz = (int) Math.round(frame.centerZ());
        this.noise = new AbyssNoise(AbyssNoise.mix(seed + 1));
        double scale = voidRadius.applyAsDouble(12800) / 1000.0;
        this.r0 = OUTER * scale;
        this.r7 = SHAFT * scale;
        this.width = (r0 - r7) / (TURNS + 1);
        this.pitch = (double) (LAST_FEET - FIRST_FEET) / TURNS;
        this.tEnd = 2 * Math.PI * TURNS;
        SplittableRandom random = new SplittableRandom(seed);

        // The cave of the living city on the second turn, a short walk along the spiral.
        double caveAngle = 0.45 + random.nextDouble() * 0.15;
        double caveT = caveAngle + 2 * Math.PI;
        double caveEdge = innerEdge(caveT);
        double caveHalf = (CityMushroom.CAVE + 40) / caveEdge;

        // Stretches: random lengths, the first centred on the elevator foot, one across the cave.
        double first = 30.0 / r0;
        this.tMin = -first;
        List<Double> starts = new ArrayList<>();
        double t = first;
        starts.add(tMin);
        double limit = tEnd + 2 * Math.PI + 1;
        while (t < limit) {
            starts.add(t);
            double mid = Math.max(r7 + width / 2, innerEdge(t) + width / 2);
            t += (45 + random.nextDouble() * 70) / mid;
        }
        double gap = 20.0 / caveEdge;
        starts.removeIf(s -> s > caveT - caveHalf - gap && s < caveT + caveHalf + gap);
        starts.add(caveT - caveHalf);
        starts.add(caveT + caveHalf);
        starts.sort(Double::compare);
        this.stretchStart = new double[starts.size()];
        this.stretchFeet = new int[starts.size()];
        for (int i = 0; i < stretchStart.length; i++) {
            stretchStart[i] = starts.get(i);
        }
        for (int i = 0; i < stretchStart.length; i++) {
            double end = i + 1 < stretchStart.length ? stretchStart[i + 1] : limit;
            double centre = (stretchStart[i] + end) / 2;
            int feet = FIRST_FEET + (int) Math.round(pitch * centre / (2 * Math.PI));
            if (end > tEnd || feet > LAST_FEET) {
                feet = LAST_FEET;
            }
            stretchFeet[i] = i == 0 ? FIRST_FEET : Math.max(stretchFeet[i - 1], feet);
        }

        // The mushroom: its trunk on the grid, a third of the way into the street, its cave behind.
        int caveFeet = stretchFeet[stretch(caveT)];
        int roof = stretchFeet[stretch(caveAngle)] + 16;
        double trunkR = caveEdge + 2 + CityMushroom.TRUNK + CityMushroom.FLARE + 3;
        int vci = Math.floorDiv((int) Math.floor(frame.x(caveAngle, trunkR) - cx) - STREET - CityLots.SIZE / 2, CELL);
        int vcj = Math.floorDiv((int) Math.floor(frame.z(caveAngle, trunkR) - cz) - STREET - CityLots.SIZE / 2, CELL);
        double caveR = caveEdge + CityMushroom.CAVE + 2;
        this.mushroom = new CityMushroom(frame.x(caveAngle, caveR) - cx, frame.z(caveAngle, caveR) - cz, vci, vcj,
                caveFeet, roof, random.nextLong());

        this.grid = (int) Math.ceil((r0 + 60) / CELL) + 1;
        int cells = (2 * grid + 1) * (2 * grid + 1);
        this.lots = new CityLots.Lot[cells];
        this.lotFeet = new int[cells];
        this.lotBand = new int[cells];

        // Where the route of layer 7 starts: on the ring at the bottom, against the wall under the Front.
        double rs = voidRadius.applyAsDouble(LAST_FEET) + 2.0;
        this.start = new int[] {frame.blockX(0.0, rs) - cx, LAST_FEET, frame.blockZ(0.0, rs) - cz};

        planWays(random, caveAngle, caveHalf);
        planGiants(random, caveAngle, caveHalf, voidRadius);
        planDecor(random, caveAngle, caveHalf);

        this.indexHalf = (int) Math.ceil((r0 + 400) / INDEX) + 1;
        int side = 2 * indexHalf + 1;
        List<List<CityPiece>> buckets = new ArrayList<>(side * side);
        for (int i = 0; i < side * side; i++) {
            buckets.add(null);
        }
        for (CityPiece piece : pieces) {
            for (int i = Math.floorDiv(piece.x0, INDEX); i <= Math.floorDiv(piece.x1, INDEX); i++) {
                for (int j = Math.floorDiv(piece.z0, INDEX); j <= Math.floorDiv(piece.z1, INDEX); j++) {
                    int b = bucket(i, j);
                    if (b >= 0) {
                        if (buckets.get(b) == null) {
                            buckets.set(b, new ArrayList<>());
                        }
                        buckets.get(b).add(piece);
                    }
                }
            }
        }
        this.index = new CityPiece[side * side][];
        for (int i = 0; i < side * side; i++) {
            index[i] = buckets.get(i) == null ? null : buckets.get(i).toArray(new CityPiece[0]);
        }
        planLots(random, front);
    }

    // ---------------------------------------------------------------- geometry of the spiral

    /** Radius of the inner edge of the street at spiral parameter t. */
    private double innerEdge(double t) {
        return r0 - width * t / (2 * Math.PI) - width;
    }

    /** Index of the stretch holding spiral parameter t. */
    private int stretch(double t) {
        int i = Arrays.binarySearch(stretchStart, t);
        if (i < 0) {
            i = -i - 2;
        }
        return Math.max(0, Math.min(stretchStart.length - 1, i));
    }

    /** Feet at spiral parameter t and radius r: flat stretches, a ramp at the start of each. */
    private int feetAt(double t, double r, boolean[] ramp) {
        if (t >= stretchStart[stretchStart.length - 1] + 1) {
            return LAST_FEET;
        }
        int i = stretch(t);
        int feet = stretchFeet[i];
        if (i > 0) {
            int prev = stretchFeet[i - 1];
            double into = (t - stretchStart[i]) * r;
            int ramped = prev + 1 + (int) Math.floor(into * GRADE);
            if (ramped < feet) {
                if (ramp != null) {
                    ramp[0] = true;
                }
                return ramped;
            }
        }
        return feet;
    }

    /** Whether the stretch of t is flat over the arc [t - before, t + after] (blocks at radius r). */
    private boolean flat(double t, double r, double before, double after) {
        int i = stretch(t - before / r);
        if (i != stretch(t + after / r)) {
            return false;
        }
        boolean[] ramp = {false};
        feetAt(t - before / r, r, ramp);
        return !ramp[0];
    }

    /** Spiral parameter of the point at radius r and relative angle a on band n, or NaN off the spiral. */
    private double param(int band, double a) {
        double th = a >= tMin ? a : a + 2 * Math.PI;
        return th + 2 * Math.PI * band;
    }

    private Column column(int lx, int lz) {
        Column[] slots = cache.get();
        int slot = (lx & 63) | (lz & 63) << 6;
        Column c = slots[slot];
        if (c != null && c.lx == lx && c.lz == lz) {
            return c;
        }
        c = compute(lx, lz);
        slots[slot] = c;
        return c;
    }

    private Column compute(int lx, int lz) {
        Column c = new Column();
        c.lx = lx;
        c.lz = lz;
        int x = lx + cx;
        int z = lz + cz;
        double r = frame.radius(x, z);
        double a = frame.angle(x, z);
        c.r = r;
        double th = a >= tMin ? a : a + 2 * Math.PI;
        double u = (r0 - r) / width - th / (2 * Math.PI);
        int band = (int) Math.floor(u);
        c.band = band;
        if (band < 0) {
            c.kind = ABOVE;
            c.feet = TOP - 1;
            c.highest = TOP;
            return c;
        }
        if (r < r7) {
            c.kind = SHAFT_KIND;
            c.feet = Integer.MAX_VALUE / 2;
            c.highest = Integer.MAX_VALUE / 2;
            return c;
        }
        c.kind = BAND;
        c.t = th + 2 * Math.PI * band;
        c.xr = (u - band) * width;
        c.xi = width - c.xr;
        c.edge = innerEdge(c.t);
        c.stretch = stretch(c.t);
        boolean[] ramp = {false};
        c.feet = Math.min(LAST_FEET, feetAt(c.t, r, ramp));
        c.ramp = ramp[0];
        c.carved = !c.ramp && c.xi < ROOM_DEPTH + 1 && band < TURNS;
        int ci = Math.floorDiv(lx, CELL);
        int cj = Math.floorDiv(lz, CELL);
        int px = Math.floorMod(lx, CELL);
        int pz = Math.floorMod(lz, CELL);
        if (px >= STREET && pz >= STREET) {
            int idx = cell(ci, cj);
            if (idx >= 0 && lots[idx] != null) {
                c.lot = lots[idx];
                c.u = px - STREET;
                c.v = pz - STREET;
            }
        } else {
            c.street = fitted(ci, cj) || px < STREET && fitted(ci - 1, cj) || pz < STREET && fitted(ci, cj - 1)
                    || px < STREET && pz < STREET && fitted(ci - 1, cj - 1);
        }
        // What lies on the ground, and the parapet of the inner edge with its lantern posts.
        c.highest = c.feet - 1;
        if (c.lot != null) {
            c.highest = Math.min(c.highest, c.feet - c.lot.top());
        }
        if (c.lot == null && c.xi < EDGE + 1 && !c.ramp) {
            double s = c.t * c.edge;
            if (c.xi >= EDGE && Math.floorMod((long) Math.floor(s), 24L) == 0) {
                c.edgeKind = 3;
                c.highest = c.feet - 2;
            } else if (c.xi < EDGE) {
                c.edgeKind = Math.floorMod((long) Math.floor(s / 3), 10L) < 7 ? 2 : 1;
            }
        }
        c.floor = floorPart(c, x, z, a);
        return c;
    }

    private CityPart floorPart(Column c, int x, int z, double a) {
        if (c.ramp) {
            // Steps climbing back along the spiral where the next column is one row higher.
            double phi = frame.theta0() + a;
            double ux = Math.sin(phi);
            double uz = -Math.cos(phi);
            int sx = Math.abs(ux) >= Math.abs(uz) ? (ux > 0 ? 1 : -1) : 0;
            int sz = sx == 0 ? (uz > 0 ? 1 : -1) : 0;
            if (quickFeet(c.lx + sx, c.lz + sz) == c.feet - 1) {
                return CityPart.stair(sx, sz);
            }
            return CityPart.PAVING;
        }
        if (c.lot != null) {
            return CityPart.FLOOR;
        }
        if (c.street) {
            return CityPart.PAVING;
        }
        return groundCover(c.lx, c.lz);
    }

    /** Feet of a column without the rest of its description. */
    private int quickFeet(int lx, int lz) {
        int x = lx + cx;
        int z = lz + cz;
        double r = frame.radius(x, z);
        double a = frame.angle(x, z);
        double th = a >= tMin ? a : a + 2 * Math.PI;
        int band = (int) Math.floor((r0 - r) / width - th / (2 * Math.PI));
        if (band < 0) {
            return TOP - 1;
        }
        if (r < r7) {
            return Integer.MAX_VALUE / 2;
        }
        return Math.min(LAST_FEET, feetAt(th + 2 * Math.PI * band, r, null));
    }

    private int cell(int ci, int cj) {
        if (Math.abs(ci) > grid || Math.abs(cj) > grid) {
            return -1;
        }
        return (ci + grid) * (2 * grid + 1) + cj + grid;
    }

    private boolean fitted(int ci, int cj) {
        int idx = cell(ci, cj);
        return idx >= 0 && lots[idx] != null;
    }

    private int bucket(int i, int j) {
        if (Math.abs(i) > indexHalf || Math.abs(j) > indexHalf) {
            return -1;
        }
        return (i + indexHalf) * (2 * indexHalf + 1) + j + indexHalf;
    }

    // ---------------------------------------------------------------- planning

    /** Local position of relative angle a at radius r. */
    private double[] point(double a, double r) {
        return new double[] {frame.x(a, r) - cx, frame.z(a, r) - cz};
    }

    private boolean free(int[] box, int margin) {
        for (CityPiece other : pieces) {
            int[] o = other.footprint();
            if (box[2] + margin >= o[0] && box[0] - margin <= o[2] && box[3] + margin >= o[1] && box[1] - margin <= o[3]) {
                return false;
            }
        }
        return true;
    }

    private boolean clearOf(CityPiece piece) {
        if (mushroom.touches(piece.x0, piece.z0, piece.x1, piece.z1, piece.d0, piece.d1)) {
            return false;
        }
        double sx = start[0] - (piece.x0 + piece.x1) / 2.0;
        double sz = start[2] - (piece.z0 + piece.z1) / 2.0;
        return Math.sqrt(sx * sx + sz * sz) > 50 + (piece.x1 - piece.x0) / 2.0 || piece.d1 < LAST_FEET - 80;
    }

    private void add(CityPiece piece) {
        pieces.add(piece);
        int[] f = piece.footprint();
        for (int ci = Math.floorDiv(f[0] - 2, CELL); ci <= Math.floorDiv(f[2] + 2, CELL); ci++) {
            for (int cj = Math.floorDiv(f[1] - 2, CELL); cj <= Math.floorDiv(f[3] + 2, CELL); cj++) {
                claimed.add(cell(ci, cj));
            }
        }
    }

    /** Whether angle a lies within the cave of the living city (on the first two turns). */
    private static boolean nearCave(int band, double a, double caveAngle, double caveHalf) {
        return band <= 1 && Math.abs(a - caveAngle) < caveHalf + 0.03;
    }

    private void planWays(SplittableRandom random, double caveAngle, double caveHalf) {
        for (int band = 0; band < TURNS; band++) {
            double from = tMin + 2 * Math.PI * band;
            double to = from + 2 * Math.PI;
            double t = band == 0 ? 0.17 : from + random.nextDouble() * 300 / innerEdge(from);
            int placed = 0;
            while (t < to) {
                double re = innerEdge(t);
                boolean done = false;
                for (int shift = 0; shift < 12 && !done; shift++) {
                    double ts = t + shift * 8.0 / re;
                    done = ts < to && tryWay(random, band, ts, caveAngle, caveHalf);
                }
                if (done) {
                    placed++;
                }
                t += (330 + random.nextDouble() * 160) / re;
            }
            // Every turn has a way down: look again, step by step, with no spacing.
            for (double ts = from; placed == 0 && ts < to; ts += 6.0 / innerEdge(ts)) {
                if (tryWay(random, band, ts, caveAngle, caveHalf)) {
                    placed++;
                }
            }
        }
    }

    private boolean tryWay(SplittableRandom random, int band, double t, double caveAngle, double caveHalf) {
        double a = t - 2 * Math.PI * band;
        double re = innerEdge(t);
        if (nearCave(band, a, caveAngle, caveHalf) || nearCave(band + 1, a, caveAngle, caveHalf)) {
            return false;
        }
        if (band == 0 && a < 0.1) {
            return false;
        }
        if (band == TURNS - 1 && Math.abs(a) < 70 / re) {
            return false;
        }
        double lower = t + 2 * Math.PI;
        if (!flat(t, re, 14, 14) || !flat(lower, re, 16, 16)) {
            return false;
        }
        int top = stretchFeet[stretch(t)];
        int bottom = Math.min(LAST_FEET, stretchFeet[stretch(lower)]);
        if (bottom - top < 40) {
            return false;
        }
        double phi = frame.theta0() + a;
        double ux = Math.cos(phi);
        double uz = Math.sin(phi);
        CityPiece.Way way;
        boolean tower = random.nextDouble() < 0.45 && re - CityPiece.StairTower.DEPTH - CityPiece.StairTower.OUTER > r7 + 3;
        if (tower) {
            double[] c = point(a, re - CityPiece.StairTower.DEPTH);
            int height = Math.min(12 + random.nextInt(46), top - TOP - 6);
            if (height < 6) {
                tower = false;
                way = null;
            } else {
                way = new CityPiece.StairTower(band, c[0], c[1], ux, uz, top, bottom, height);
            }
        } else {
            way = null;
        }
        if (!tower) {
            double[] c = point(a, re + CityPiece.Stairwell.DEPTH);
            way = new CityPiece.Stairwell(band, c[0], c[1], -ux, -uz, top, bottom);
        }
        if (!free(way.footprint(), 10) || !clearOf(way)) {
            return false;
        }
        add(way);
        ways.add(way);
        return true;
    }

    private void planGiants(SplittableRandom random, double caveAngle, double caveHalf, IntToDoubleFunction voidRadius) {
        List<CityPiece.GiantTower> giants = new ArrayList<>();
        // Two by the cave of the living city, then about one every 500 m of street.
        double[][] wanted = {{2, caveAngle - 0.04}, {1, caveAngle + caveHalf + 0.09}, {2, caveAngle + caveHalf + 0.25}};
        for (double[] w : wanted) {
            for (int attempt = 0; attempt < 30; attempt++) {
                double a = w[1] + (random.nextDouble() - 0.5) * 0.12;
                if (giant(random, (int) w[0], a, caveAngle, caveHalf, giants, voidRadius)) {
                    break;
                }
            }
        }
        double total = 0;
        for (int band = 0; band < TURNS; band++) {
            total += 2 * Math.PI * (innerEdge(2 * Math.PI * band) + width / 2);
        }
        int target = (int) (total / 500);
        for (int attempt = 0; attempt < target * 12 && giants.size() < target; attempt++) {
            int band = random.nextInt(TURNS);
            double a = tMin + random.nextDouble() * 2 * Math.PI;
            giant(random, band, a, caveAngle, caveHalf, giants, voidRadius);
        }
    }

    private boolean giant(SplittableRandom random, int band, double a, double caveAngle, double caveHalf,
                          List<CityPiece.GiantTower> giants, IntToDoubleFunction voidRadius) {
        double t = param(band, a);
        a = t - 2 * Math.PI * band;
        if (nearCave(band, a, caveAngle, caveHalf) || band <= 3 && Math.abs(a) < 0.25) {
            return false;
        }
        double radius = 6 + random.nextDouble() * 5.5;
        double re = innerEdge(t);
        double rb = re + width / 2 + (random.nextDouble() - 0.5) * 6;
        if (!flat(t, rb, radius + 4, radius + 4) || re < r7) {
            return false;
        }
        int ground = stretchFeet[stretch(t)];
        double height = Math.min(90 + random.nextDouble() * 160, ground - TOP - 30);
        if (height < 60) {
            return false;
        }
        double tilt = random.nextDouble() < 0.3 ? random.nextDouble() * 0.1 : 0.1 + random.nextDouble() * 0.32;
        double inward = frame.theta0() + a + Math.PI;
        double heading = inward + (random.nextDouble() - 0.5) * 1.6;
        double[] c = point(a, rb);
        CityPiece.GiantTower tower = new CityPiece.GiantTower(c[0], c[1], ground, radius, height, tilt, heading,
                random.nextDouble() * Math.PI * 2, random.nextLong());
        // Its top stays inside the void and away from the other towers and the ruins hanging above.
        double tx = c[0] + tower.ax * height;
        double tz = c[1] + tower.az * height;
        int topD = (int) Math.round(tower.bd + tower.ad * height);
        if (Math.hypot(tx, tz) + radius > voidRadius.applyAsDouble(topD) - AbyssShape.WALL_AMPLITUDE - 6) {
            return false;
        }
        if (!free(tower.footprint(), 8) || !clearOf(tower)) {
            return false;
        }
        for (CityPiece other : pieces) {
            if (other instanceof CityPiece.GiantTower g) {
                for (int i = 0; i <= 16; i++) {
                    double h = height * i / 16;
                    if (g.distance(c[0] + tower.ax * h, tower.bd + tower.ad * h, c[1] + tower.az * h) < radius + g.radius + 6) {
                        return false;
                    }
                }
            } else if (tower.touches(other.x0, other.z0, other.x1, other.z1, other.d0, other.d1)) {
                return false;
            }
        }
        add(tower);
        giants.add(tower);
        return true;
    }

    private void planDecor(SplittableRandom random, double caveAngle, double caveHalf) {
        double total = 0;
        for (int band = 0; band <= TURNS; band++) {
            total += 2 * Math.PI * (innerEdge(2 * Math.PI * band) + width / 2);
        }
        // Arches across the street, boulders of moss, towers lying in the street.
        int arches = (int) (total / 700);
        int domes = (int) (total / 230);
        int fallen = (int) (total / 1100);
        int[] counts = {0, 0, 0};
        int[] targets = {arches, domes, fallen};
        for (int attempt = 0; attempt < (arches + domes + fallen) * 10; attempt++) {
            int kind = random.nextInt(3);
            if (counts[kind] >= targets[kind]) {
                continue;
            }
            int band = random.nextInt(TURNS + 1);
            double a = tMin + random.nextDouble() * 2 * Math.PI;
            double t = param(band, a);
            if (nearCave(band, a, caveAngle, caveHalf) || band == 0 && a < 0.12 || t > tEnd + 2 * Math.PI - 0.2) {
                continue;
            }
            double re = innerEdge(t);
            if (re < r7) {
                continue;
            }
            double phi = frame.theta0() + a;
            double ux = Math.cos(phi);
            double uz = Math.sin(phi);
            int ground = stretchFeet[stretch(t)];
            CityPiece piece;
            if (kind == 0) {
                double span = width / 2 - 4;
                if (!flat(t, re + width / 2, 5, 5) || !flat(t, re + 3, 5, 5) || !flat(t, re + width - 3, 5, 5)) {
                    continue;
                }
                double[] c = point(a, re + width / 2);
                int pillar = Math.min(14 + random.nextInt(14), ground - TOP - (int) span - 8);
                if (pillar < 6) {
                    continue;
                }
                double broken = random.nextDouble() < 0.35 ? 0.3 + random.nextDouble() * (Math.PI - 0.6) : -1;
                piece = new CityPiece.Arch(c[0], c[1], ux, uz, ground, span, pillar, broken);
            } else if (kind == 1) {
                double radius = 4 + random.nextDouble() * 7;
                double rr = re + radius + 3 + random.nextDouble() * Math.max(0.1, width - 2 * radius - 6);
                if (!flat(t, rr, radius + 1, radius + 1)) {
                    continue;
                }
                double[] c = point(a, rr);
                piece = new CityPiece.Dome(c[0], c[1], ground, radius);
            } else {
                double radius = 4 + random.nextDouble() * 2.5;
                double length = 28 + random.nextDouble() * 22;
                double rr = re + radius + 5 + random.nextDouble() * Math.max(0.1, width - 2 * radius - 10);
                if (!flat(t, rr, length / 2 + 3, length / 2 + 3)) {
                    continue;
                }
                double[] c = point(a, rr);
                piece = new CityPiece.Fallen(c[0], c[1], -uz, ux, ground, radius, length);
            }
            if (!free(piece.footprint(), 6) || !clearOf(piece) || touchesGiant(piece)) {
                continue;
            }
            add(piece);
            counts[kind]++;
        }
        // Ruins hanging under the floor of the sea.
        int hanging = 0;
        for (int attempt = 0; attempt < 600 && hanging < 26; attempt++) {
            double a = -Math.PI + random.nextDouble() * 2 * Math.PI;
            double r = r7 + 60 + random.nextDouble() * (r0 - 140 - r7 - 60);
            if (Math.abs(a) < 0.15 && r > r0 - 200) {
                continue;
            }
            double[] c = point(a, r);
            double radius = 4 + random.nextDouble() * 5;
            int length = 40 + random.nextInt(90);
            int depth = TOP + length + 20;
            if (edgeRadius(depth) * r0 / OUTER < r + radius + 10) {
                continue;
            }
            CityPiece piece = new CityPiece.Hanging(c[0], c[1], radius, length, 4 + random.nextInt(9));
            if (!clearOf(piece) || touchesGiant(piece) || !freeAbove(piece)) {
                continue;
            }
            pieces.add(piece);
            hanging++;
        }
    }

    private boolean touchesGiant(CityPiece piece) {
        for (CityPiece other : pieces) {
            if (other instanceof CityPiece.GiantTower g && g.touches(piece.x0, piece.z0, piece.x1, piece.z1, piece.d0, piece.d1)) {
                return true;
            }
        }
        return false;
    }

    private boolean freeAbove(CityPiece piece) {
        for (CityPiece other : pieces) {
            if (!(other instanceof CityPiece.GiantTower) && other.touches(piece.x0 - 6, piece.z0 - 6, piece.x1 + 6, piece.z1 + 6, piece.d0, piece.d1)) {
                return false;
            }
        }
        return true;
    }

    private void planLots(SplittableRandom random, IdoFront front) {
        // The foot of the elevator, its walkway and the start of layer 7 keep their ground free.
        for (int ci = -grid; ci <= grid; ci++) {
            for (int cj = -grid; cj <= grid; cj++) {
                int idx = cell(ci, cj);
                lotFeet[idx] = Integer.MIN_VALUE;
                if (claimed.contains(idx)) {
                    continue;
                }
                int ox = ci * CELL + STREET;
                int oz = cj * CELL + STREET;
                if (front.mayTouch(ox + cx - 3, oz + cz - 3, ox + cx + CityLots.SIZE + 3, oz + cz + CityLots.SIZE + 3, TOP, FIRST_FEET + 2)) {
                    continue;
                }
                if (Math.hypot(ox + 8 - start[0], oz + 8 - start[2]) < 48) {
                    continue;
                }
                if (mushroom.touches(ox - 2, oz - 2, ox + CityLots.SIZE + 2, oz + CityLots.SIZE + 2, mushroom.ceiling, mushroom.floor + 3)
                        && (mushroom.inCave(ox - 2, oz - 2) || mushroom.inCave(ox + 17, oz - 2)
                        || mushroom.inCave(ox - 2, oz + 17) || mushroom.inCave(ox + 17, oz + 17))) {
                    continue;
                }
                int[][] probes = {{ox - 1, oz - 1}, {ox + CityLots.SIZE, oz - 1}, {ox - 1, oz + CityLots.SIZE},
                        {ox + CityLots.SIZE, oz + CityLots.SIZE}, {ox + 8, oz + 8}};
                Column first = null;
                boolean fits = true;
                for (int[] p : probes) {
                    Column c = compute(p[0], p[1]);
                    if (c.kind != BAND || c.ramp || c.xr < 3 || c.xi < 4 || c.band > TURNS
                            || first != null && (c.band != first.band || c.stretch != first.stretch || c.feet != first.feet)) {
                        fits = false;
                        break;
                    }
                    first = first == null ? c : first;
                }
                if (!fits || first.feet - TOP < 14) {
                    continue;
                }
                lotFeet[idx] = first.feet;
                lotBand[idx] = first.band;
            }
        }
        // An explorers' camp on every turn but the first (the living city is near).
        for (int band = 1; band <= TURNS; band++) {
            List<Integer> choices = new ArrayList<>();
            for (int idx = 0; idx < lotFeet.length; idx++) {
                if (lotFeet[idx] != Integer.MIN_VALUE && lotBand[idx] == band) {
                    choices.add(idx);
                }
            }
            if (!choices.isEmpty()) {
                int idx = choices.get(random.nextInt(choices.size()));
                int ci = idx / (2 * grid + 1) - grid;
                int cj = idx % (2 * grid + 1) - grid;
                camps[band] = new int[] {ci, cj};
            }
        }
        for (int ci = -grid; ci <= grid; ci++) {
            for (int cj = -grid; cj <= grid; cj++) {
                int idx = cell(ci, cj);
                if (lotFeet[idx] == Integer.MIN_VALUE) {
                    continue;
                }
                int band = lotBand[idx];
                boolean camp = camps[band] != null && camps[band][0] == ci && camps[band][1] == cj;
                int room = Math.min(lotFeet[idx] - TOP, 48);
                lots[idx] = CityLots.lot(seed, band, ci, cj, room, false, camp);
            }
        }
    }

    // ---------------------------------------------------------------- public view

    /** Turns of the spiral counted as levels: 0 at the elevator foot, {@link #TURNS} the ring at the bottom. */
    public int levels() {
        return TURNS + 1;
    }

    /** Feet on turn k under the elevator foot (relative angle 0). */
    public int feetBase(int k) {
        return Math.min(LAST_FEET, stretchFeet[stretch(2 * Math.PI * k)]);
    }

    /** Last row of the city. */
    public int bottom() {
        return LAST_FEET + SLAB;
    }

    /** Where the route of layer 7 starts {x, feet d, z}. */
    public int[] routeStart() {
        return new int[] {start[0] + cx, start[1], start[2] + cz};
    }

    /** Turn of the spiral under world column (x, z): -1 above the spiral, -2 over the shaft. */
    public int band(int x, int z) {
        Column c = column(x - cx, z - cz);
        return c.kind == ABOVE ? -1 : c.kind == SHAFT_KIND ? -2 : c.band;
    }

    /** Feet on the ground of world column (x, z) (on the street, not in a building). */
    public int feetAt(int x, int z) {
        return column(x - cx, z - cz).feet;
    }

    /** Stone style of the buildings at world column (x, z): one of four, per district. */
    public int style(int x, int z) {
        Column c = column(x - cx, z - cz);
        long h = AbyssNoise.mix(seed ^ 0x7374796c65L ^ Math.max(0, c.band) * 0x9E3779B97F4A7C15L
                ^ Math.floorDiv(x - cx, CELL * 6) * 0xC2B2AE3D27D4EB4FL ^ Math.floorDiv(z - cz, CELL * 6) * 0x165667B19E3779F9L);
        return (int) Math.floorMod(h, 4L);
    }

    // ---------------------------------------------------------------- textures for the pieces

    AbyssNoise noise() {
        return noise;
    }

    /** Smooth noise in [-1, 1] for bumps and breaks. */
    double bumps(int lx, int d, int lz) {
        return noise.sample(lx / 7.0, d / 7.0 + 500.0, lz / 7.0);
    }

    /** Whether moss grows on this block of a face turned to the sky. */
    boolean mossy(int lx, int d, int lz) {
        return noise.sample(lx / 9.0 + 200.0, d / 6.0, lz / 9.0) > -0.1;
    }

    /** Whether a leafy tuft grows here. */
    boolean tuft(int lx, int d, int lz) {
        return CityLots.pepper(seed ^ 0x74756674L, lx, d, lz) < 180;
    }

    /** Ground of the bare street: patches of moss, soil, packed mud and old paving. */
    CityPart groundCover(int lx, int lz) {
        double n = noise.sample(lx / 11.0, 77.0, lz / 11.0);
        if (n < -0.28) {
            return CityPart.MOSS_BLOCK;
        }
        if (n < 0.12) {
            return CityPart.FLOOR;
        }
        if (n < 0.38) {
            return CityPart.SOIL;
        }
        return CityPart.MUD;
    }

    /** Whether rock stands over row {@code row} of the column (the roof of a cave). */
    boolean roofed(int lx, int lz, int row) {
        return quickFeet(lx, lz) < row - 2;
    }

    // ---------------------------------------------------------------- blocks

    /**
     * Part of the city at a block, or null outside its rows. Only meaningful inside the void (the
     * shape asks only there).
     */
    public CityPart at(int x, int d, int z) {
        if (d < TOP || d > bottom()) {
            return null;
        }
        int lx = x - cx;
        int lz = z - cz;
        if (mushroom.contains(lx, d, lz)) {
            CityPart part = mushroom.at(this, lx, d, lz);
            if (part != null) {
                return part;
            }
        }
        int b = bucket(Math.floorDiv(lx, INDEX), Math.floorDiv(lz, INDEX));
        CityPiece[] list = b < 0 ? null : index[b];
        if (list != null) {
            for (CityPiece piece : list) {
                if (piece.contains(lx, d, lz)) {
                    CityPart part = piece.at(this, lx, d, lz);
                    if (part != null) {
                        return part;
                    }
                }
            }
        }
        return ground(column(lx, lz), x, d, z);
    }

    private CityPart ground(Column c, int x, int d, int z) {
        if (c.kind == ABOVE) {
            return CityPart.ROCK;
        }
        if (c.kind == SHAFT_KIND) {
            return d == TOP && CityLots.pepper(seed ^ 0x6C696368656EL, x, d, z) < 40 ? CityPart.GLOW_LICHEN : CityPart.AIR;
        }
        int f = c.feet;
        if (d > f + 1) {
            return c.carved ? dwelling(c, x, d, z) : CityPart.ROCK;
        }
        if (d == f + 1) {
            return c.floor;
        }
        if (c.lot != null) {
            CityPart part = CityLots.part(c.lot, c.u, c.v, f - d, x, d, z, noise, seed);
            if (part != CityPart.AIR) {
                return part;
            }
        } else if (c.edgeKind == 3) {
            if (d >= f - 1) {
                return CityPart.POST;
            }
            if (d == f - 2) {
                return CityPart.LANTERN;
            }
        } else if (c.edgeKind == 2) {
            if (d == f) {
                return CityPart.TRIM;
            }
        } else if (d == f && !c.ramp && c.edgeKind == 0) {
            int pepper = CityLots.pepper(seed, x, d, z);
            if (c.floor == CityPart.MOSS_BLOCK) {
                if (pepper < 420) {
                    return CityPart.MOSS;
                }
                if (pepper < 450) {
                    return CityPart.AZALEA;
                }
            } else if (!c.street && pepper < 14) {
                return CityPart.RUBBLE;
            } else if (!c.street && pepper < 40) {
                return CityPart.FLOOR_LICHEN;
            }
        }
        if (d == TOP && CityLots.pepper(seed ^ 0x6C696368656EL, x, d, z) < 40) {
            return CityPart.GLOW_LICHEN;
        }
        return CityPart.AIR;
    }

    /** Cave dwellings in the cliff under the inner edge of a street. */
    private CityPart dwelling(Column c, int x, int d, int z) {
        int rel = d - c.feet - 7;
        if (rel < 0) {
            return CityPart.ROCK;
        }
        int storey = rel / ROOM_ROWS;
        int ym = rel % ROOM_ROWS;
        if (c.feet + 7 + (storey + 1) * ROOM_ROWS > c.feet + pitch - 14) {
            return CityPart.ROCK;
        }
        double s = c.t * c.edge;
        long sc = (long) Math.floor(s / ROOM_ARC);
        double sm = s - sc * ROOM_ARC;
        long h = AbyssNoise.mix(seed ^ 0x726f6f6dL ^ c.band * 0x9E3779B97F4A7C15L ^ sc * 0xC2B2AE3D27D4EB4FL ^ storey * 0x165667B19E3779F9L);
        if (Math.floorMod(h, 100L) >= 36) {
            return CityPart.ROCK;
        }
        // The dwelling must lie on one flat stretch.
        double t0 = sc * ROOM_ARC / c.edge;
        double t1 = (sc + 1) * ROOM_ARC / c.edge;
        if (stretch(t0) != c.stretch || stretch(t1) != c.stretch || !flat(t0, c.edge, 0, 0)) {
            return CityPart.ROCK;
        }
        double xi = c.xi;
        if (xi < 1.5) {
            if (sm >= 5 && sm < 9 && ym >= 2 && ym <= 5) {
                return CityPart.AIR;
            }
            boolean frame = (sm >= 4 && sm < 5 || sm >= 9 && sm < 10) && ym >= 1 && ym <= 6
                    || (ym == 1 || ym == 6) && sm >= 4 && sm < 10;
            return frame ? CityPart.TRIM : CityPart.ROCK;
        }
        if (xi >= ROOM_DEPTH || sm < 2 || sm >= 12) {
            return CityPart.ROCK;
        }
        if (ym >= 1 && ym <= 5) {
            if (ym == 5 && (h >>> 8 & 1) == 0 && sm >= 3 && sm < 4 && xi >= 5 && xi < 6) {
                return CityPart.LANTERN;
            }
            if (ym == 5 && (h >>> 9 & 3) == 0 && sm >= 10 && sm < 11 && xi >= 6 && xi < 7) {
                return CityPart.BONES;
            }
            return CityPart.AIR;
        }
        return ym == 6 ? CityPart.FLOOR : CityPart.ROCK;
    }

    /**
     * Classifies a box of the city: ALL_VOID / ALL_ROCK only when exact, else MIXED. The box must
     * lie inside the void (the caller checks the wall).
     */
    public AbyssShape.Region classify(int x0, int z0, int x1, int z1, int d0, int d1) {
        if (d0 < TOP || d1 > bottom()) {
            return AbyssShape.Region.MIXED;
        }
        int lx0 = x0 - cx;
        int lz0 = z0 - cz;
        int lx1 = x1 - cx;
        int lz1 = z1 - cz;
        if (mushroom.touches(lx0, lz0, lx1, lz1, d0, d1)) {
            return AbyssShape.Region.MIXED;
        }
        for (int i = Math.floorDiv(lx0, INDEX); i <= Math.floorDiv(lx1, INDEX); i++) {
            for (int j = Math.floorDiv(lz0, INDEX); j <= Math.floorDiv(lz1, INDEX); j++) {
                int b = bucket(i, j);
                if (b >= 0 && index[b] != null) {
                    for (CityPiece piece : index[b]) {
                        if (piece.touches(lx0, lz0, lx1, lz1, d0, d1)) {
                            return AbyssShape.Region.MIXED;
                        }
                    }
                }
            }
        }
        boolean rock = true;
        boolean air = d0 > TOP;
        for (int lx = lx0; lx <= lx1; lx++) {
            for (int lz = lz0; lz <= lz1; lz++) {
                Column c = column(lx, lz);
                if (c.kind == SHAFT_KIND) {
                    rock = false;
                } else if (c.kind == BAND) {
                    if (d0 < c.feet + 2 || c.carved && d1 >= c.feet + 7) {
                        rock = false;
                    }
                    if (d1 >= c.highest) {
                        air = false;
                    }
                } else {
                    air = false;
                }
                if (!rock && !air) {
                    return AbyssShape.Region.MIXED;
                }
            }
        }
        return rock ? AbyssShape.Region.ALL_ROCK : air ? AbyssShape.Region.ALL_VOID : AbyssShape.Region.MIXED;
    }

    /** Whether the block lies in the room of an explorers' camp of the city or in the living city. */
    public boolean inCamp(int x, int d, int z) {
        if (d < TOP || d > bottom()) {
            return false;
        }
        int lx = x - cx;
        int lz = z - cz;
        if (mushroom.inVillage(lx, d, lz)) {
            return true;
        }
        Column c = column(lx, lz);
        if (c.lot == null || c.lot.kind() != CityLots.Kind.CAMP) {
            return false;
        }
        return CityLots.inCampRoom(c.lot, c.u, c.v, c.feet - d);
    }

    /**
     * Chests in the box (world coordinates): {x, d, z, seed of the loot, 0 for relics of the ruins
     * or 1 for the chests of the dwellers of the living city}.
     */
    public List<long[]> chests(int x0, int z0, int x1, int z1, int d0, int d1) {
        List<long[]> found = new ArrayList<>();
        if (d1 < TOP || d0 > bottom()) {
            return found;
        }
        for (int ci = Math.floorDiv(x0 - cx, CELL); ci <= Math.floorDiv(x1 - cx, CELL); ci++) {
            for (int cj = Math.floorDiv(z0 - cz, CELL); cj <= Math.floorDiv(z1 - cz, CELL); cj++) {
                int idx = cell(ci, cj);
                if (idx < 0 || lots[idx] == null) {
                    continue;
                }
                CityLots.Lot lot = lots[idx];
                int[] relic = CityLots.chest(lot);
                if (relic == null) {
                    continue;
                }
                int x = ci * CELL + STREET + relic[0] + cx;
                int z = cj * CELL + STREET + relic[2] + cz;
                int d = lotFeet[idx] - relic[1];
                if (x >= x0 && x <= x1 && z >= z0 && z <= z1 && d >= d0 && d <= d1 && at(x, d, z) == CityPart.CHEST) {
                    found.add(new long[] {x, d, z, lot.hash() ^ relic[0] * 31L ^ relic[2], 0});
                }
            }
        }
        for (long[] chest : mushroom.chests()) {
            long x = chest[0] + cx;
            long z = chest[2] + cz;
            if (x >= x0 && x <= x1 && z >= z0 && z <= z1 && chest[1] >= d0 && chest[1] <= d1
                    && at((int) x, (int) chest[1], (int) z) == CityPart.VILLAGE_CHEST) {
                found.add(new long[] {x, chest[1], z, chest[3], 1});
            }
        }
        return found;
    }

    /** The ways down from turn k: {type, entry x, d, z, exit x, d, z} (world coordinates). */
    public List<int[]> ways(int k) {
        List<int[]> out = new ArrayList<>();
        for (CityPiece.Way way : ways) {
            if (way.band == k) {
                out.add(new int[] {way.type.ordinal(), way.entry[0] + cx, way.entry[1], way.entry[2] + cz,
                        way.exit[0] + cx, way.exit[1], way.exit[2] + cz});
            }
        }
        return out;
    }

    /** Type names of {@link #ways}. */
    public static String wayName(int type) {
        return CityPiece.Way.Type.values()[type].name().toLowerCase(java.util.Locale.ROOT);
    }

    /** Camp of turn k {x, feet d, z} (in front of its door), or null. */
    public int[] camp(int k) {
        int[] cell = k >= 0 && k < camps.length ? camps[k] : null;
        if (cell == null) {
            return null;
        }
        int idx = cell(cell[0], cell[1]);
        CityLots.Lot lot = lots[idx];
        int lx = cell[0] * CELL + STREET + lot.x0() + lot.w() / 2;
        int lz = cell[1] * CELL + STREET + lot.z0() - 1;
        return new int[] {lx + cx, lotFeet[idx], lz + cz};
    }

    // ---------------------------------------------------------------- living city

    /** Turn of the spiral whose street runs into the cave of the living city. */
    public int villageLevel() {
        return 1;
    }

    /** Centre of the square of the living city {x, feet d, z}. */
    public int[] villageSquare() {
        int[] p = mushroom.locate(0, 7, 10);
        return new int[] {p[0] + cx, p[1], p[2] + cz};
    }

    /** Whether the block lies in the living city (inside the trunk of the mushroom). */
    public boolean inVillage(int x, int d, int z) {
        return mushroom.inVillage(x - cx, d, z - cz);
    }

    /** The dwellers of the living city: role, head of the bed, place of work (world coordinates, feet). */
    public List<CityVillage.Dweller> dwellers() {
        return mushroom.village.dwellers((slot, u, v) -> {
            int[] p = mushroom.locate(slot, u, v);
            return new int[] {p[0] + cx, p[1], p[2] + cz};
        });
    }

    List<CityPiece> pieces() {
        return pieces;
    }

    CityMushroom mushroom() {
        return mushroom;
    }

    int centerX() {
        return cx;
    }

    int centerZ() {
        return cz;
    }
}
