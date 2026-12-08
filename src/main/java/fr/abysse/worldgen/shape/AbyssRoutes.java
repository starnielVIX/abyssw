package fr.abysse.worldgen.shape;

import fr.abysse.depth.AbyssDepth;
import java.util.function.IntToDoubleFunction;

/**
 * The main routes of the Abyss: {@link #COUNT} paths that spiral down the wall from the island to
 * the bottom, built by algorithm (helices whose pitch and radial position follow smooth splines),
 * so that every layer can be walked down.
 *
 * <p>Geometry. All routes share one angle function {@code Θ(d)}, the integral of
 * {@code m(d) / (g(d) · R(d))} where {@code g} is the grade of the layer, {@code R} the radius of
 * the path and {@code m} a smooth spline around 1 that makes the slope vary. Route {@code i} lies at
 * angle {@code θ0 + 2πi/COUNT + Θ(d)}: the routes are a multi-start thread, a fixed angle apart,
 * so they never cross. Since {@code Θ} is strictly increasing, walking a route always goes down:
 * a route never climbs. Its radial position {@code R_void(d) + offset_i(d)} follows a spline: a
 * negative offset builds a ledge out over the void (corbelled, with a low wall in layer 1), a
 * large positive one cuts a tunnel through the rock.
 *
 * <p>Features along each route: dead ends (side tunnels that go down a few metres and stop: at
 * most 9 m in layers 1 and 2, so going back stays below the curse threshold, deeper further
 * down), gaps to jump over the void (from layer 2), and camps every 400 m of descent (an alcove
 * cut into the wall, lit, with a workbench: the only places where a bed sets the respawn point).
 *
 * <p>Everything is a pure function of the seed and of global depth, like the rest of the shape,
 * so routes are identical on both sides of every seam.
 */
public final class AbyssRoutes {
    public static final int COUNT = 3;
    /** Depth of the feet at the trailhead (above sea level, in the island). */
    public static final int START_DEPTH = -24;
    /** Depth of the feet at the end of the routes: just above the bottom floor. */
    public static final int END_DEPTH = AbyssShape.FLOOR_TOP - 1;
    public static final int CAMP_SPACING = 400;
    /** Half length (along the wall) of a camp alcove. */
    public static final int CAMP_HALF_LENGTH = 5;
    /** Depth of a camp alcove, measured from the rock side of the path. */
    public static final int CAMP_DEPTH = 7;
    public static final int HEADROOM = 4;

    /** What a route forces at one block. */
    public enum Part {
        NONE,
        /** Carved air (path headroom, tunnels, camps). */
        AIR,
        /** Walking surface and the rock holding it. */
        FLOOR,
        /** Light of a camp. */
        LANTERN,
        /** Workbench of a camp. */
        WORKBENCH
    }

    /**
     * Style of the routes of one layer.
     *
     * @param grade        mean descent per metre walked (layer drop / route length)
     * @param width        width of the walkway in blocks
     * @param offsetMid    mean radial offset of the path from the void radius (+ = into the rock)
     * @param offsetAmp    amplitude of the offset spline
     * @param guard        whether a low wall lines the void side
     * @param gapLength    length of the gaps to jump over (0 = none)
     * @param gapSpacing   descent between two gaps
     * @param deadEndMin   smallest drop of a dead end
     * @param deadEndMax   largest drop of a dead end
     */
    record Style(double grade, int width, double offsetMid, double offsetAmp, boolean guard,
            int gapLength, int gapSpacing, int deadEndMin, int deadEndMax) {
    }

    /** Layers 1 to 7, from the design table: the routes get narrower and harder going down. */
    static final Style[] STYLES = {
        new Style(1350.0 / 11000.0, 5, 1.0, 4.0, true, 0, 0, 4, 9),
        new Style(1250.0 / 10000.0, 3, 2.0, 5.0, false, 1, 160, 4, 9),
        new Style(4400.0 / 18000.0, 2, 5.0, 8.0, false, 2, 90, 12, 30),
        new Style(5000.0 / 20000.0, 3, 1.0, 6.0, false, 2, 110, 12, 30),
        new Style(1000.0 / 12000.0, 3, 2.0, 5.0, false, 1, 70, 10, 25),
        new Style(2500.0 / 15000.0, 3, 3.0, 6.0, false, 1, 120, 12, 30),
        new Style(4500.0 / 22000.0, 2, 3.0, 6.0, false, 2, 80, 15, 40),
    };
    /** Top depth of layers 2 to 7 (mirrors {@code AbyssLayer}, kept here so this class stays pure). */
    static final int[] LAYER_TOPS = {0, 1350, 2600, 7000, 12000, 13000, 15500};

    private static final int TABLE_MIN = START_DEPTH - 64;
    private static final int TABLE_MAX = AbyssDepth.MAX_DEPTH + 64;
    private static final double TWO_PI = Math.PI * 2.0;
    /** Spacing of the spline knots, in metres of depth. */
    private static final int KNOT = 64;
    private static final int DEAD_END_SPACING = 150;
    private static final double DEAD_END_WIDTH = 2.0;
    /** Radial margin of the band where routes can be, beyond the extreme offsets. */
    private static final double BAND_MARGIN = 6.0;

    private final IntToDoubleFunction voidRadius;
    private final double theta0;
    private final long seed;
    /** Θ(d), shared by all routes, at integer depths. */
    private final double[] theta;
    /** Radial offset of each route at integer depths. */
    private final float[][] offset;
    private final byte[] width;
    private final boolean[] guard;
    private final double[] campDepths;
    private final double bandMin;
    private final double bandMax;

    public AbyssRoutes(long abyssSeed, IntToDoubleFunction voidRadius) {
        this.voidRadius = voidRadius;
        this.seed = AbyssNoise.mix(abyssSeed ^ 0x726F75746573L);
        this.theta0 = AbyssNoise.unit(AbyssNoise.mix(seed + 1)) * TWO_PI;
        int size = TABLE_MAX - TABLE_MIN + 1;
        this.theta = new double[size];
        this.offset = new float[COUNT][size];
        this.width = new byte[size];
        this.guard = new boolean[size];
        double low = Double.MAX_VALUE;
        double high = -Double.MAX_VALUE;
        double angle = 0.0;
        for (int i = 0; i < size; i++) {
            int d = TABLE_MIN + i;
            double grade = blended(d, 0);
            double mid = blended(d, 2);
            double amp = blended(d, 3);
            width[i] = (byte) Math.round(blended(d, 1));
            guard[i] = style(d).guard() && d < LAYER_TOPS[1] - 30;
            for (int route = 0; route < COUNT; route++) {
                float value = (float) (mid + amp * spline(seed + 100 + route, d));
                offset[route][i] = value;
                low = Math.min(low, value);
                high = Math.max(high, value);
            }
            theta[i] = angle;
            double pathRadius = Math.max(40.0, voidRadius.applyAsDouble(d) + mid);
            double pitch = 1.0 + 0.35 * spline(seed + 7, d);
            angle += pitch / (grade * pathRadius);
        }
        this.bandMin = low - 3.5 - 1.0 - BAND_MARGIN;
        this.bandMax = high + 3.5 + CAMP_DEPTH + DEAD_END_WIDTH + 12.0 + BAND_MARGIN;
        this.campDepths = new double[COUNT];
        for (int route = 0; route < COUNT; route++) {
            campDepths[route] = 300.0 + route * (CAMP_SPACING / (double) COUNT);
        }
    }

    // ---------------------------------------------------------------- tables

    static Style style(int d) {
        int layer = 0;
        while (layer + 1 < LAYER_TOPS.length && d >= LAYER_TOPS[layer + 1]) {
            layer++;
        }
        return STYLES[layer];
    }

    private static double field(Style style, int field) {
        return switch (field) {
            case 0 -> style.grade();
            case 1 -> style.width();
            case 2 -> style.offsetMid();
            default -> style.offsetAmp();
        };
    }

    /** A style value blended over 60 m around each layer boundary, so the path never jumps. */
    private static double blended(int d, int field) {
        for (int layer = 1; layer < LAYER_TOPS.length; layer++) {
            int top = LAYER_TOPS[layer];
            if (Math.abs(d - top) < 30) {
                double t = AbyssShape.smoothstep((d - (top - 30)) / 60.0);
                return AbyssShape.lerp(t, field(STYLES[layer - 1], field), field(STYLES[layer], field));
            }
        }
        return field(style(d), field);
    }

    /** Smooth 1D spline in [-1, 1]: cosine-eased random knots every {@link #KNOT} metres. */
    private static double spline(long key, double d) {
        double u = d / KNOT;
        long k = (long) Math.floor(u);
        double t = u - k;
        double a = knot(key, k);
        double b = knot(key, k + 1);
        return AbyssShape.lerp(AbyssShape.smoothstep(t), a, b);
    }

    private static double knot(long key, long k) {
        return AbyssNoise.unit(AbyssNoise.mix(key * 0x9E3779B97F4A7C15L + k)) * 2.0 - 1.0;
    }

    private static int index(int d) {
        return Math.max(0, Math.min(TABLE_MAX - TABLE_MIN, d - TABLE_MIN));
    }

    /** Θ at a fractional depth (linear between integer depths). */
    double theta(double d) {
        double u = d - TABLE_MIN;
        if (u <= 0) {
            return theta[0];
        }
        int i = (int) u;
        if (i >= theta.length - 1) {
            return theta[theta.length - 1];
        }
        return AbyssShape.lerp(u - i, theta[i], theta[i + 1]);
    }

    /** Inverse of {@link #theta(double)} (it is strictly increasing). */
    double depthAtTheta(double value) {
        int lo = 0;
        int hi = theta.length - 1;
        if (value <= theta[lo]) {
            return TABLE_MIN;
        }
        if (value >= theta[hi]) {
            return TABLE_MAX;
        }
        while (hi - lo > 1) {
            int mid = (lo + hi) >>> 1;
            if (theta[mid] <= value) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        return TABLE_MIN + lo + (value - theta[lo]) / (theta[hi] - theta[lo]);
    }

    // ---------------------------------------------------------------- geometry of a route

    /** Angle of route {@code route} at depth {@code d} (radians, unwrapped). */
    public double pathAngle(int route, double d) {
        return theta0 + TWO_PI * route / COUNT + theta(d);
    }

    /** Distance from the centre of the middle of route {@code route} at depth {@code d}. */
    public double pathRadius(int route, int d) {
        return voidRadius.applyAsDouble(d) + offset[route][index(d)];
    }

    public int width(int d) {
        return width[index(d)];
    }

    /** Whether a route can exist at radius {@code r} and depth {@code d} (cheap pre-test). */
    public boolean inBand(int d, double r) {
        double v = voidRadius.applyAsDouble(d);
        return d >= START_DEPTH - HEADROOM - 1 && d <= END_DEPTH + 4 && r >= v + bandMin && r <= v + bandMax;
    }

    /**
     * Conservative test: whether any route part may lie in the box. {@code vMin}/{@code vMax}
     * bound the void radius over the box's depths, {@code angles} = {min, max} the angles of its
     * columns (from {@code atan2}).
     */
    public boolean mayTouch(double rMin, double rMax, double vMin, double vMax, double[] angles, int d0, int d1) {
        if (d1 < START_DEPTH - HEADROOM - 1 || d0 > END_DEPTH + 4) {
            return false;
        }
        if (rMax < vMin + bandMin || rMin > vMax + bandMax) {
            return false;
        }
        double angleMin = angles[0];
        double angleMax = angles[1];
        // Angles swept by the routes (and their features, up to 45 m along the wall) at these depths.
        double margin = 45.0 / Math.max(40.0, rMin);
        double sweepLo = theta(d0 - 45.0) - margin;
        double sweepHi = theta(d1 + 45.0) + margin;
        if (sweepHi - sweepLo >= TWO_PI) {
            return true;
        }
        for (int route = 0; route < COUNT; route++) {
            double base = theta0 + TWO_PI * route / COUNT;
            if (arcsOverlap(base + sweepLo, base + sweepHi, angleMin, angleMax)) {
                return true;
            }
        }
        return false;
    }

    /** Whether the angular interval [a0, a1] (any unwrapped values) meets [b0, b1] modulo 2π. */
    private static boolean arcsOverlap(double a0, double a1, double b0, double b1) {
        double shift = Math.floor((b0 - a0) / TWO_PI) * TWO_PI;
        a0 += shift;
        a1 += shift;
        for (int k = -1; k <= 1; k++) {
            if (a0 + k * TWO_PI <= b1 && a1 + k * TWO_PI >= b0) {
                return true;
            }
        }
        return false;
    }

    /** Smallest angular distance between {@code angle} and any route between depths d0 and d1. */
    public double clearance(double angle, int d0, int d1) {
        double best = Math.PI;
        for (int route = 0; route < COUNT; route++) {
            for (int d = d0; d <= d1; d++) {
                double delta = wrap(angle - pathAngle(route, d));
                best = Math.min(best, Math.abs(delta));
            }
        }
        return best;
    }

    private static double wrap(double a) {
        a = a % TWO_PI;
        if (a > Math.PI) {
            a -= TWO_PI;
        } else if (a < -Math.PI) {
            a += TWO_PI;
        }
        return a;
    }

    /** Feet depth (fractional) of route {@code route} at {@code angle}, on the turn nearest depth {@code d}. */
    private double feetDepth(int route, double angle, int d) {
        double base = angle - theta0 - TWO_PI * route / COUNT;
        double n = Math.rint((theta(d) - base) / TWO_PI);
        return depthAtTheta(base + n * TWO_PI);
    }

    // ---------------------------------------------------------------- blocks

    /**
     * What the routes force at the block, given its distance {@code r} from the centre and its
     * angle (from {@code atan2(z - centreZ, x - centreX)}, block centre).
     */
    public Part at(int x, int d, int z, double r, double angle) {
        for (int route = 0; route < COUNT; route++) {
            Part part = routePart(route, d, r, angle);
            if (part != Part.NONE) {
                return part;
            }
        }
        return Part.NONE;
    }

    private Part routePart(int route, int d, double r, double angle) {
        double feetExact = feetDepth(route, angle, d);
        if (feetExact < START_DEPTH - 0.5 || feetExact > END_DEPTH + 0.5) {
            return Part.NONE;
        }
        int feet = (int) Math.floor(feetExact + 0.5);
        int rel = d - feet;
        if (rel < -HEADROOM || rel > 4) {
            return Part.NONE;
        }
        int k = index(feet);
        double centre = voidRadius.applyAsDouble(feet) + offset[route][k];
        double half = width[k] / 2.0;
        double dr = r - centre;

        Part camp = campPart(route, d, r, angle, feet);
        if (camp != Part.NONE) {
            return camp;
        }
        Part deadEnd = deadEndPart(route, rel, dr, half, feet);
        if (deadEnd != Part.NONE) {
            return deadEnd;
        }
        boolean walkway = dr >= -half && dr <= half;
        boolean wall = guard[k] && dr >= -half - 1.0 && dr < -half;
        if (walkway && rel >= -HEADROOM + 1 && rel <= 0) {
            return Part.AIR;
        }
        if (wall && rel == 0) {
            return Part.FLOOR;
        }
        if ((walkway || wall) && rel >= 1 && rel <= (dr > 0 ? 3 : 2)) {
            return wall || !inGap(route, feetExact) ? Part.FLOOR : Part.NONE;
        }
        return Part.NONE;
    }

    private boolean inGap(int route, double feet) {
        Style style = style((int) Math.floor(feet));
        if (style.gapLength() == 0) {
            return false;
        }
        long key = seed + 200 + route;
        int spacing = style.gapSpacing();
        long k = (long) Math.floor(feet / spacing);
        for (long candidate = k - 1; candidate <= k; candidate++) {
            double start = candidate * spacing + AbyssNoise.unit(AbyssNoise.mix(key * 31 + candidate)) * spacing * 0.5;
            if (AbyssDepth.isInOverlap((int) Math.floor(start)) || style((int) Math.floor(start)).gapLength() == 0) {
                continue;
            }
            double along = (theta(feet) - theta(start)) * (voidRadius.applyAsDouble((int) Math.floor(start)) + offset[route][index((int) Math.floor(start))]);
            if (along >= 0.0 && along < style.gapLength()) {
                return true;
            }
        }
        return false;
    }

    private Part deadEndPart(int route, int rel, double dr, double half, int feet) {
        long key = seed + 300 + route;
        long k = Math.floorDiv(feet, DEAD_END_SPACING);
        for (long candidate = k - 1; candidate <= k; candidate++) {
            long hash = AbyssNoise.mix(key * 37 + candidate);
            int start = (int) (candidate * DEAD_END_SPACING + AbyssNoise.unit(hash) * DEAD_END_SPACING * 0.4);
            if (start < 150) {
                continue;
            }
            Style style = style(start);
            int drop = style.deadEndMin() + (int) (AbyssNoise.unit(AbyssNoise.mix(hash)) * (style.deadEndMax() - style.deadEndMin() + 1));
            if (feet < start || feet > start + drop) {
                continue;
            }
            // The side tunnel leaves the path towards the rock over the first 3 m of descent.
            double shift = Math.min(1.0, (feet - start) / 3.0) * (half + DEAD_END_WIDTH + 3.0);
            double side = dr - shift;
            if (side >= -DEAD_END_WIDTH / 2.0 && side <= DEAD_END_WIDTH / 2.0) {
                if (rel >= -2 && rel <= 0) {
                    return Part.AIR;
                }
                if (rel >= 1 && rel <= 2) {
                    return Part.FLOOR;
                }
            }
        }
        return Part.NONE;
    }

    /** Depth of the {@code k}-th camp of {@code route}, moved out of the overlap zones. */
    private int campDepthAt(int route, long k) {
        int depth = (int) Math.round(campDepths[route] + k * CAMP_SPACING);
        while (AbyssDepth.isInOverlap(depth) || AbyssDepth.isInOverlap(depth - HEADROOM) || AbyssDepth.isInOverlap(depth + 1)) {
            depth += 1;
        }
        return depth;
    }

    /** Depth of a camp of {@code route} within 6 m of {@code feet}, or {@link Integer#MIN_VALUE}. */
    private int campDepth(int route, int feet) {
        long k = (long) Math.floor((feet - campDepths[route]) / CAMP_SPACING);
        for (long candidate = k - 1; candidate <= k + 1; candidate++) {
            if (candidate < 0) {
                continue;
            }
            int depth = campDepthAt(route, candidate);
            if (Math.abs(feet - depth) <= 6) {
                return depth;
            }
        }
        return Integer.MIN_VALUE;
    }

    private Part campPart(int route, int d, double r, double angle, int feet) {
        int campFeet = campDepth(route, feet);
        if (campFeet == Integer.MIN_VALUE || campFeet > END_DEPTH - 10) {
            return Part.NONE;
        }
        int k = index(campFeet);
        double centre = voidRadius.applyAsDouble(campFeet) + offset[route][k];
        double half = width[k] / 2.0;
        double along = wrap(angle - pathAngle(route, campFeet)) * centre;
        double depthIn = r - centre - half;
        if (Math.abs(along) > CAMP_HALF_LENGTH || depthIn <= 0.0 || depthIn > CAMP_DEPTH) {
            return Part.NONE;
        }
        int rel = d - campFeet;
        if (rel == 1) {
            return Part.FLOOR;
        }
        if (rel < -HEADROOM + 1 || rel > 0) {
            return Part.NONE;
        }
        if (rel == 0 && depthIn > CAMP_DEPTH - 1.0) {
            if (Math.abs(along) <= 0.5) {
                return Part.WORKBENCH;
            }
            if (Math.abs(Math.abs(along) - 4.0) <= 0.5) {
                return Part.LANTERN;
            }
        }
        return Part.AIR;
    }

    /** Whether the block lies inside the room of a camp. */
    public boolean inCamp(double x, int d, double z, double r, double angle) {
        for (int route = 0; route < COUNT; route++) {
            double feetExact = feetDepth(route, angle, d);
            int feet = (int) Math.floor(feetExact + 0.5);
            Part part = campPart(route, d, r, angle, feet);
            if (part != Part.NONE && part != Part.FLOOR) {
                return true;
            }
        }
        return false;
    }

    /** Depths of the camps of a route, for commands and tests. */
    public int[] camps(int route) {
        int count = 0;
        int[] result = new int[AbyssDepth.MAX_DEPTH / CAMP_SPACING + 2];
        for (int k = 0; ; k++) {
            int depth = campDepthAt(route, k);
            if (depth > END_DEPTH - 10) {
                break;
            }
            result[count++] = depth;
        }
        return java.util.Arrays.copyOf(result, count);
    }
}
