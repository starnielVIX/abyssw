package fr.abysse.worldgen.shape;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntBinaryOperator;

/**
 * Pure Java ground of the surface around the hole, from the inside out: the plateau of the town
 * sloping gently down to the rim of the hole, a narrow ring of mountains, its outer cliff falling
 * straight into a deep sea. Horizontal sizes scale with the hole (see {@link AbyssShape#scale()});
 * heights are absolute Y of the overworld.
 *
 * <pre>
 *   r:   0 ─── 500 ───────── 700 ──── 780 ──────────── 900 ─── (vanilla deep ocean to 3,500)
 *        hole  rim Y 99 ↗ plateau ↗ Y 130  ridge Y 200–240 │ cliff → sea floor Y 24 → vanilla floor
 * </pre>
 */
public final class RingTerrain {
    /** Sea level of the overworld: water up to Y 62. */
    public static final int SEA = 63;
    /** Top block of the plateau along the rim: standing there, the feet are at d = 64 − 100 = −36. */
    public static final int RIM_TOP = 99;
    /** Top block of the plateau at the foot of the mountain. */
    public static final int FOOT_TOP = 130;
    /** The plateau is flat this far from the rim (a walk all round the hole). */
    static final double RIM_FLAT = 10.0;
    /** Outer radius of the plateau (start of the mountain), before scaling. */
    public static final double PLATEAU_OUTER = 700.0;
    /** Outer radius of the mountain (foot of the outer cliff, before its noise), before scaling. */
    public static final double RIDGE_OUTER = 780.0;
    /** Noise of the outer cliff line (blocks). */
    static final double CLIFF_NOISE = 4.0;
    /** Lowest and highest summits of the ridge. */
    public static final int PEAK_MIN = 200;
    public static final int PEAK_MAX = 240;
    /** The outer face falls from the crest to the sea over this many blocks. */
    static final double OUTER_FACE = 8.0;
    /** The highest line of the crest stands this far inside the top of the outer face... */
    static final double CREST_TO_FACE = 6.0;
    /** ...and the crest is this much lower where the inner face ends. */
    static final double CREST_DIP = 10.0;
    /** Top block of the sea floor at the foot of the outer cliff. */
    public static final int CLIFF_FOOT = 24;
    /** The sea floor stays at {@link #CLIFF_FOOT} this far out, then blends into the vanilla floor... */
    static final double FOOT_FLAT = 12.0;
    /** ...which it reaches at this radius (before scaling). Beyond it the ground is vanilla. */
    public static final double SEA_BLEND = 900.0;
    /** Floor of a pass through the ridge. */
    public static final int PASS_FLOOR = 150;
    /** Half width of the flat floor of a pass, and the slope of its sides. */
    static final double PASS_HALF = 3.0;
    static final double PASS_SIDE = 1.6;
    static final int PASSES = 4;
    static final int STREAMS = 8;
    /** Half width of a stream bed. */
    static final double STREAM_HALF = 1.0;
    /** A stream falls this far down the wall of the hole into a hanging basin. */
    public static final int FALL = 36;
    /** Ramp from the plateau down to a trailhead: length (one block down per block) and half width. */
    static final int RAMP = 14;
    static final double RAMP_HALF = 1.5;

    public enum Zone {
        /** The hole (and the air above it). */
        HOLE,
        /** The plateau of the town, 500–700. */
        PLATEAU,
        /** The ridge, its passes and its outer cliff. */
        MOUNTAIN,
        /** The sea at the foot of the cliff, blending into the vanilla sea floor. */
        SEA,
        /** Beyond {@link #SEA_BLEND}: vanilla. */
        VANILLA
    }

    /** A stream: its angle at the foot of the mountain and the radius where it reaches the rim. */
    public record Stream(double angle, double phase) {
    }

    private final AbyssLocation location;
    private final double scale;
    private final double rim;
    private final AbyssNoise peaks;
    private final AbyssNoise rough;
    private final AbyssNoise ground;
    private final double[] passes = new double[PASSES];
    private final List<Stream> streams = new ArrayList<>();
    /** Trailheads of the routes: {x, feet Y, z, outward x, outward z} (axis unit vector scaled by 1000). */
    private final List<int[]> ramps = new ArrayList<>();

    RingTerrain(long abyssSeed, AbyssLocation location, double scale, double rim) {
        this.location = location;
        this.scale = scale;
        this.rim = rim;
        this.peaks = new AbyssNoise(AbyssNoise.mix(abyssSeed + 31));
        this.rough = new AbyssNoise(AbyssNoise.mix(abyssSeed + 32));
        this.ground = new AbyssNoise(AbyssNoise.mix(abyssSeed + 33));
        long h = AbyssNoise.mix(abyssSeed + 34);
        double start = AbyssNoise.unit(h) * Math.PI * 2.0;
        for (int i = 0; i < PASSES; i++) {
            h = AbyssNoise.mix(h);
            passes[i] = wrap(start + i * Math.PI * 2.0 / PASSES + (AbyssNoise.unit(h) - 0.5) * 0.6);
        }
        double streamStart = AbyssNoise.unit(AbyssNoise.mix(h + 1)) * Math.PI * 2.0;
        for (int i = 0; i < STREAMS; i++) {
            h = AbyssNoise.mix(h);
            streams.add(new Stream(wrap(streamStart + i * Math.PI * 2.0 / STREAMS + (AbyssNoise.unit(h) - 0.5) * 0.4),
                    AbyssNoise.unit(AbyssNoise.mix(h)) * Math.PI * 2.0));
        }
    }

    public double scale() {
        return scale;
    }

    /** Cuts a ramp from the plateau down to each trailhead ({x, feet Y, z}). */
    void trailheads(List<int[]> heads) {
        for (int[] head : heads) {
            double dx = head[0] + 0.5 - location.centerX();
            double dz = head[2] + 0.5 - location.centerZ();
            // Along the axis closest to the way out: straight stairs, one block per column.
            boolean alongX = Math.abs(dx) >= Math.abs(dz);
            int ux = alongX ? (int) Math.signum(dx) * 1000 : 0;
            int uz = alongX ? 0 : (int) Math.signum(dz) * 1000;
            ramps.add(new int[] {head[0], head[1], head[2], ux, uz});
        }
    }

    /**
     * Floor block of the ramp at this column, or {@link Integer#MIN_VALUE}: a trench 3 wide climbing
     * one block per block from the trailhead outwards until it meets the plateau. Also gives
     * {@code out[0..1]} the outward direction of the ramp (the way up) when {@code out} is not null.
     */
    public int rampFloor(int x, int z, double[] out) {
        for (int[] ramp : ramps) {
            double ux = ramp[3] / 1000.0;
            double uz = ramp[4] / 1000.0;
            double px = x + 0.5 - (ramp[0] + 0.5);
            double pz = z + 0.5 - (ramp[2] + 0.5);
            double along = px * ux + pz * uz;
            double lateral = -px * uz + pz * ux;
            if (along < -0.5 || along > RAMP + 0.5 || Math.abs(lateral) > RAMP_HALF) {
                continue;
            }
            if (out != null) {
                out[0] = ux;
                out[1] = uz;
            }
            return ramp[1] - 1 + (int) Math.max(0, Math.round(along));
        }
        return Integer.MIN_VALUE;
    }

    /** Radius of the rim of the hole (the profile radius at the surface). */
    public double rim() {
        return rim;
    }

    public double plateauOuter() {
        return PLATEAU_OUTER * scale;
    }

    /** Foot of the outer cliff at this angle. */
    public double cliff(double angle) {
        return RIDGE_OUTER * scale + CLIFF_NOISE * peaks.sample(Math.cos(angle) * 6.0 + 50.0, Math.sin(angle) * 6.0, 3.5);
    }

    /** Beyond this radius the ground is vanilla. */
    public double reach() {
        return SEA_BLEND * scale;
    }

    /** Angles of the passes through the ridge. */
    public double[] passes() {
        return passes.clone();
    }

    public List<Stream> streams() {
        return streams;
    }

    public Zone zone(int x, int z) {
        double r = location.distance(x + 0.5, z + 0.5);
        if (r < rim) {
            return Zone.HOLE;
        }
        if (r < plateauOuter()) {
            return Zone.PLATEAU;
        }
        if (r >= reach()) {
            return Zone.VANILLA;
        }
        return r < cliff(angle(x, z)) ? Zone.MOUNTAIN : Zone.SEA;
    }

    public double angle(int x, int z) {
        return Math.atan2(z + 0.5 - location.centerZ(), x + 0.5 - location.centerX());
    }

    /**
     * Top solid block of the column. {@code vanillaFloor} gives the top of the vanilla sea floor
     * (only asked for between the foot of the cliff and {@link #reach()}).
     */
    public int top(int x, int z, IntBinaryOperator vanillaFloor) {
        double r = location.distance(x + 0.5, z + 0.5);
        double a = angle(x, z);
        if (r < plateauOuter()) {
            int ground = plateau(x, z, r);
            int ramp = rampFloor(x, z, null);
            return ramp == Integer.MIN_VALUE ? ground : Math.min(ground, ramp);
        }
        double cliff = cliff(a);
        if (r < cliff) {
            return mountain(x, z, r, a, cliff);
        }
        if (r < cliff + FOOT_FLAT) {
            return CLIFF_FOOT;
        }
        double t = AbyssShape.smoothstep((r - cliff - FOOT_FLAT) / Math.max(1.0, reach() - cliff - FOOT_FLAT));
        int vanilla = Math.min(SEA - 3, vanillaFloor.applyAsInt(x, z));
        return (int) Math.round(AbyssShape.lerp(t, CLIFF_FOOT, vanilla));
    }

    /** The gentle slope of the plateau: Y 99 along the rim, up to Y 130 at the foot of the mountain. */
    private int plateau(int x, int z, double r) {
        double span = plateauOuter() - rim - RIM_FLAT;
        double t = Math.max(0.0, Math.min(1.0, (r - rim - RIM_FLAT) / span));
        // Low, long swells (at most 0.08 blocks per block), none on the flat walk along the rim.
        double swell = 1.0 * Math.min(1.0, t * 4.0) * ground.sample(x / 80.0, 0.5, z / 80.0);
        return (int) Math.round(RIM_TOP + (FOOT_TOP - RIM_TOP) * t + swell);
    }

    /** Height of the crest at this angle and column (irregular summits between Y 200 and 240). */
    private double crest(int x, int z, double a) {
        double c = Math.cos(a);
        double s = Math.sin(a);
        double n = 0.6 * peaks.sample(c * 5.0, s * 5.0, 0.5) + 0.4 * peaks.sample(c * 17.0 + 9.0, s * 17.0, 4.5);
        double p = Math.max(0.0, Math.min(1.0, 0.5 + 0.9 * n));
        return PEAK_MIN + (PEAK_MAX - PEAK_MIN) * p + 4.0 * rough.sample(x / 9.0, 2.5, z / 9.0);
    }

    private int mountain(int x, int z, double r, double a, double cliff) {
        double inner = plateauOuter();
        double width = cliff - inner;
        double crest = crest(x, z, a);
        double h;
        double faceEnd = inner + 0.3 * width;
        double outerStart = cliff - OUTER_FACE;
        if (r < faceEnd) {
            // Inner face: steepest at its foot, the ridge rises at once from the plateau.
            double t = (r - inner) / (faceEnd - inner);
            h = FOOT_TOP + (crest - FOOT_TOP) * (1.0 - (1.0 - t) * (1.0 - t));
        } else if (r < outerStart) {
            // The summits stand near the outer edge: from them the cliff falls straight into the sea.
            double peak = outerStart - CREST_TO_FACE;
            if (r < peak) {
                double u = (peak - r) / Math.max(1.0, peak - faceEnd);
                h = crest - CREST_DIP * u * u;
            } else {
                double u = (r - peak) / CREST_TO_FACE;
                h = crest - 2.0 * u * u;
            }
        } else {
            double t = (r - outerStart) / OUTER_FACE;
            double from = crest - 2.0;
            h = from + (SEA + 2 - from) * t;
        }
        // Passes: a notch down to Y 150 with a gentler climb from the plateau.
        double pass = passHeight(r, a, inner, width);
        return (int) Math.round(Math.min(h, pass));
    }

    private double passHeight(double r, double a, double inner, double width) {
        double best = Double.MAX_VALUE;
        for (double p : passes) {
            double lateral = Math.abs(wrap(a - p)) * r;
            double floor = r < inner + 0.45 * width
                    ? FOOT_TOP + (PASS_FLOOR - FOOT_TOP) * AbyssShape.smoothstep((r - inner) / (0.45 * width))
                    : PASS_FLOOR;
            best = Math.min(best, floor + PASS_SIDE * Math.max(0.0, lateral - PASS_HALF));
        }
        return best;
    }

    /** The stream crossing this column of the plateau, or null. */
    public Stream streamAt(int x, int z) {
        double r = location.distance(x + 0.5, z + 0.5);
        if (r < rim || r >= plateauOuter() - 2.0) {
            return null;
        }
        double a = angle(x, z);
        for (Stream stream : streams) {
            double lateral = wrap(a - streamAngle(stream, r)) * r;
            if (Math.abs(lateral) <= STREAM_HALF) {
                return stream;
            }
        }
        return null;
    }

    /** Angle of a meandering stream at radius r. */
    public double streamAngle(Stream stream, double r) {
        return stream.angle() + 6.0 * Math.sin(r / 23.0 + stream.phase()) / Math.max(1.0, r);
    }

    static double wrap(double a) {
        double w = a % (Math.PI * 2.0);
        if (w > Math.PI) {
            w -= Math.PI * 2.0;
        } else if (w < -Math.PI) {
            w += Math.PI * 2.0;
        }
        return w;
    }
}
