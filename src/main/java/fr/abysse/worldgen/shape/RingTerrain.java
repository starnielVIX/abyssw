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

    /** Depth of a terrace of the town, before the count is rounded. */
    static final double TERRACE = 25.0;
    /** The road along the rim runs between rim + {@link #ROAD_IN} and rim + {@link #ROAD_OUT}. */
    public static final int ROAD_IN = 6;
    public static final int ROAD_OUT = 11;
    /** Half width of the streets going straight out from the rim to the mountain. */
    public static final double STREET_HALF = 2.5;
    /** Spacing of these streets along the rim. */
    static final double STREET_SPACING = 64.0;
    /** The square of the centre of Orth: half width, depth, and the grand stair down to the rim road. */
    public static final int SQUARE_HALF = 52;
    public static final int SQUARE_DEPTH = 64;
    public static final int GRAND_OFFSET = -14;
    public static final int GRAND_HALF = 3;
    /** The crest trail runs this far inside the foot of the outer cliff (fraction of the ridge width). */
    static final double TRAIL_IN = 0.375;
    /** Steepest grade of the crest trail (blocks up per block along it). */
    static final double TRAIL_GRADE = 0.8;
    /** Summits: pad radius, and its centre beyond the trail. */
    public static final double PAD_RADIUS = 6.0;
    public static final double PAD_OUT = 8.0;

    /** The six quarters of the town, with their width around the ring (degrees). */
    public enum District {
        DOWNTOWN("downtown", 70),
        PORT("port", 50),
        MILLS("mills", 50),
        CLIFFS("cliffs", 60),
        TOWERS("towers", 60),
        FAUBOURG("faubourg", 70);

        public final String id;
        public final double width;

        District(String id, double degrees) {
            this.id = id;
            this.width = Math.toRadians(degrees);
        }
    }

    /** What stands on a summit along the crest trail. */
    public enum SummitKind { MILL, WATCHTOWER, LIGHTHOUSE }

    /** A summit building: its angle, its kind, the floor of its pad. */
    public record Summit(double angle, SummitKind kind, int floor) {
    }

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
    private final double[] passes = new double[PASSES];
    private final List<Stream> streams = new ArrayList<>();
    /** Trailheads of the routes: {x, feet Y, z, outward x, outward z} (axis unit vector scaled by 1000). */
    private final List<int[]> ramps = new ArrayList<>();
    private final long seed;
    private final int terraces;
    private final double terraceDepth;
    // Layout of the town, set once the trailheads are known.
    private double downtownAngle;
    private double tunnelAngle;
    private final District[] order = new District[6];
    private final double[] sectorStart = new double[6];
    private double[] streetAngles = new double[0];
    /** Frame of the square: outward cardinal (0 north, 1 east, 2 south, 3 west), origin (the downtown trailhead). */
    private int squareFacing;
    private int squareX;
    private int squareZ;
    private int squareFront;
    private int squareY;
    private double[] trail = new double[0];
    private final List<Summit> summits = new ArrayList<>();

    RingTerrain(long abyssSeed, AbyssLocation location, double scale, double rim) {
        this.location = location;
        this.scale = scale;
        this.rim = rim;
        this.peaks = new AbyssNoise(AbyssNoise.mix(abyssSeed + 31));
        this.rough = new AbyssNoise(AbyssNoise.mix(abyssSeed + 32));
        this.seed = abyssSeed;
        this.terraces = Math.max(1, (int) Math.round((plateauOuter() - rim) / TERRACE));
        this.terraceDepth = (plateauOuter() - rim) / terraces;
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

    /** The Abyss seed this ring was drawn from. */
    public long seed() {
        return seed;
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
        layout(heads);
    }

    /**
     * The town around the hole: the centre of Orth faces the world origin (where players spawn) at the
     * trailhead nearest to that direction, the port beside it, the four other quarters in an order drawn
     * from the seed; streets, the square, the passes, the crest trail and its summits.
     */
    private void layout(List<int[]> heads) {
        double spawn = Math.atan2(-location.centerZ(), -location.centerX());
        int[] best = heads.get(0);
        for (int[] head : heads) {
            if (Math.abs(wrap(angleOf(head) - spawn)) < Math.abs(wrap(angleOf(best) - spawn))) {
                best = head;
            }
        }
        downtownAngle = angleOf(best);
        long h = AbyssNoise.mix(seed + 35);
        int side = (h & 1) == 0 ? 1 : -1;
        List<District> others = new ArrayList<>(List.of(District.MILLS, District.CLIFFS, District.TOWERS, District.FAUBOURG));
        for (int i = others.size() - 1; i > 0; i--) {
            h = AbyssNoise.mix(h);
            int j = (int) Math.floorMod(h, (long) (i + 1));
            District t = others.get(i);
            others.set(i, others.get(j));
            others.set(j, t);
        }
        List<District> ring = new ArrayList<>();
        ring.add(District.DOWNTOWN);
        if (side > 0) {
            ring.add(District.PORT);
            ring.addAll(others);
        } else {
            ring.addAll(others);
            ring.add(District.PORT);
        }
        double a = downtownAngle - District.DOWNTOWN.width / 2.0;
        for (int i = 0; i < 6; i++) {
            order[i] = ring.get(i);
            sectorStart[i] = wrap(a);
            a += ring.get(i).width;
        }
        // The great tunnel from the port comes out in the centre, near the port's side.
        tunnelAngle = wrap(downtownAngle + side * (District.DOWNTOWN.width / 2.0 - Math.toRadians(5.0)));
        int count = Math.max(6, (int) Math.round(Math.PI * 2.0 * rim / STREET_SPACING));
        streetAngles = new double[count];
        for (int i = 0; i < count; i++) {
            streetAngles[i] = wrap(tunnelAngle + i * Math.PI * 2.0 / count);
        }
        // Passes: one in the middle of the port (its stair down the cliff), the others clear of the tunnel.
        double port = sectorMiddle(District.PORT);
        passes[0] = port;
        for (int i = 1; i < PASSES; i++) {
            double p = passes[i];
            for (int tries = 0; tries < 36 && (Math.abs(wrap(p - tunnelAngle)) < Math.toRadians(8.0)
                    || Math.abs(wrap(p - port)) < Math.toRadians(30.0) || district(p) == District.DOWNTOWN); tries++) {
                p = wrap(p + Math.toRadians(10.0));
            }
            passes[i] = p;
        }
        // Streams keep out of the centre (they would cross the square).
        for (int i = 0; i < streams.size(); i++) {
            Stream stream = streams.get(i);
            double sa = stream.angle();
            while (Math.abs(wrap(sa - downtownAngle)) < Math.toRadians(14.0)) {
                sa = wrap(sa + Math.toRadians(4.0) * (wrap(sa - downtownAngle) >= 0 ? 1 : -1));
            }
            streams.set(i, new Stream(sa, stream.phase()));
        }
        square(best);
        trail();
        placeSummits();
    }

    private double angleOf(int[] head) {
        return Math.atan2(head[2] + 0.5 - location.centerZ(), head[0] + 0.5 - location.centerX());
    }

    /** Nearest cardinal of an angle (0 north, 1 east, 2 south, 3 west; atan2 angles: 0 east, π/2 south). */
    public static int cardinal(double angle) {
        int quarter = (int) Math.floorMod(Math.round(angle / (Math.PI / 2)), 4L);
        return (quarter + 1) & 3;
    }

    private static final int[] DX = {0, 1, 0, -1};
    private static final int[] DZ = {-1, 0, 1, 0};

    /** The square: a flat rectangle facing out from the trailhead, far enough from the rim road. */
    private void square(int[] head) {
        squareFacing = cardinal(downtownAngle);
        squareX = head[0];
        squareZ = head[2];
        int front = 4;
        for (; front < 120; front++) {
            boolean ok = radius(squarePoint(0, front)) >= rim + 26;
            for (int a : new int[] {-SQUARE_HALF, SQUARE_HALF}) {
                ok &= radius(squarePoint(a, front)) >= rim + 14;
            }
            if (ok) {
                break;
            }
        }
        squareFront = front;
        double[] centre = squarePoint(0, front + SQUARE_DEPTH / 2);
        squareY = terraceFloor(terraceOf(radius(centre)));
    }

    /** World point (x, z) at {@code a} across and {@code b} out from the origin of the square. */
    public double[] squarePoint(double a, double b) {
        int side = (squareFacing + 1) & 3;
        return new double[] {squareX + 0.5 + a * DX[side] + b * DX[squareFacing], squareZ + 0.5 + a * DZ[side] + b * DZ[squareFacing]};
    }

    /** Coordinates (across, out) of a column in the frame of the square. */
    public int[] squareLocal(int x, int z) {
        int side = (squareFacing + 1) & 3;
        int dx = x - squareX;
        int dz = z - squareZ;
        return new int[] {dx * DX[side] + dz * DZ[side], dx * DX[squareFacing] + dz * DZ[squareFacing]};
    }

    private double radius(double[] p) {
        return location.distance(p[0], p[1]);
    }

    /** Ground of the square and its grand stair, or {@link Integer#MIN_VALUE}. */
    public int squareGround(int x, int z) {
        if (squareY == 0) {
            return Integer.MIN_VALUE;
        }
        int[] l = squareLocal(x, z);
        if (Math.abs(l[0]) <= SQUARE_HALF && l[1] >= squareFront && l[1] <= squareFront + SQUARE_DEPTH) {
            return squareY;
        }
        if (Math.abs(l[0] - GRAND_OFFSET) <= GRAND_HALF && l[1] < squareFront && l[1] > 0
                && location.distance(x + 0.5, z + 0.5) >= rim + ROAD_OUT) {
            return Math.max(RIM_TOP, squareY - (squareFront - l[1]));
        }
        return Integer.MIN_VALUE;
    }

    /** The crest trail: its height every block around the ring, never steeper than {@link #TRAIL_GRADE}. */
    private void trail() {
        double r = RIDGE_OUTER * scale - TRAIL_IN * (RIDGE_OUTER - PLATEAU_OUTER) * scale;
        int n = (int) Math.ceil(Math.PI * 2.0 * r);
        double[] h = new double[n];
        double inner = plateauOuter();
        for (int i = 0; i < n; i++) {
            double a = wrap(Math.PI * 2.0 * i / n);
            double width = cliff(a) - inner;
            double rt = trailRadius(a);
            double peak = cliff(a) - OUTER_FACE - CREST_TO_FACE;
            double faceEnd = inner + 0.3 * width;
            double u = Math.max(0.0, (peak - rt) / Math.max(1.0, peak - faceEnd));
            double v = crestSmooth(a) - CREST_DIP * u * u;
            for (double p : passes) {
                double lateral = Math.abs(wrap(a - p)) * rt;
                v = Math.min(v, PASS_FLOOR + 0.75 * Math.max(0.0, lateral - PASS_HALF - 1.0));
            }
            h[i] = v;
        }
        for (int round = 0; round < 3; round++) {
            for (int i = 0; i < 2 * n; i++) {
                int a = i % n;
                int b = (i + 1) % n;
                h[b] = Math.min(h[b], h[a] + TRAIL_GRADE);
            }
            for (int i = 2 * n; i > 0; i--) {
                int a = i % n;
                int b = (i - 1) % n;
                h[b] = Math.min(h[b], h[a] + TRAIL_GRADE);
            }
        }
        trail = h;
    }

    /** Radius of the crest trail at this angle. */
    public double trailRadius(double a) {
        double cliff = cliff(a);
        return cliff - TRAIL_IN * (cliff - plateauOuter());
    }

    /** Floor of the crest trail at this angle. */
    public int trailHeight(double a) {
        if (trail.length == 0) {
            return PASS_FLOOR;
        }
        double t = (wrap(a) + Math.PI * 2.0) % (Math.PI * 2.0) / (Math.PI * 2.0) * trail.length;
        int i = (int) Math.floor(t) % trail.length;
        double f = t - Math.floor(t);
        return (int) Math.round(trail[i] * (1.0 - f) + trail[(i + 1) % trail.length] * f);
    }

    /** Height of the crest without its small roughness. */
    private double crestSmooth(double a) {
        double c = Math.cos(a);
        double s = Math.sin(a);
        double n = 0.6 * peaks.sample(c * 5.0, s * 5.0, 0.5) + 0.4 * peaks.sample(c * 17.0 + 9.0, s * 17.0, 4.5);
        double p = Math.max(0.0, Math.min(1.0, 0.5 + 0.9 * n));
        return PEAK_MIN + (PEAK_MAX - PEAK_MIN) * p;
    }

    /** Windmills all round the crest (twice as many above the mill quarter), watchtowers, the lighthouse over the port. */
    private void placeSummits() {
        double rt = RIDGE_OUTER * scale - 30.0;
        double port = sectorMiddle(District.PORT);
        double lighthouse = wrap(port + 24.0 / rt);
        double a = 0.0;
        int n = 0;
        while (a < Math.PI * 2.0 - 1e-6) {
            District d = district(a);
            double step = Math.toRadians(d == District.MILLS ? 2.5 : 5.0);
            boolean nearPass = false;
            for (double p : passes) {
                nearPass |= Math.abs(wrap(a - p)) * rt < 26.0;
            }
            if (!nearPass && Math.abs(wrap(a - lighthouse)) * rt > 30.0 && Math.abs(wrap(a - tunnelAngle)) * rt > 14.0) {
                SummitKind kind = d != District.MILLS && n % 4 == 3 ? SummitKind.WATCHTOWER : SummitKind.MILL;
                summits.add(new Summit(wrap(a), kind, trailHeight(a)));
                n++;
            }
            a += step;
        }
        summits.add(new Summit(lighthouse, SummitKind.LIGHTHOUSE, trailHeight(lighthouse)));
        // A watchtower over each pass, on its side.
        for (double p : passes) {
            double w = wrap(p + 30.0 / rt);
            summits.add(new Summit(w, SummitKind.WATCHTOWER, trailHeight(w)));
        }
    }

    /** Ground of a summit pad, or {@link Integer#MIN_VALUE}. */
    private int padGround(int x, int z, double r, double a) {
        for (Summit summit : summits) {
            if (Math.abs(wrap(a - summit.angle())) * r > PAD_RADIUS + 2.0) {
                continue;
            }
            double[] c = summitCentre(summit);
            if (Math.hypot(x + 0.5 - c[0], z + 0.5 - c[1]) <= PAD_RADIUS) {
                return summit.floor();
            }
        }
        return Integer.MIN_VALUE;
    }

    /** Centre (x, z) of a summit's pad. */
    public double[] summitCentre(Summit summit) {
        double r = trailRadius(summit.angle()) + PAD_OUT;
        return new double[] {location.centerX() + Math.cos(summit.angle()) * r, location.centerZ() + Math.sin(summit.angle()) * r};
    }

    public List<Summit> summits() {
        return List.copyOf(summits);
    }

    // ------------------------------------------------------------------ quarters, terraces, streets

    public District district(double angle) {
        double from = wrap(angle - sectorStart[0]);
        if (from < 0) {
            from += Math.PI * 2.0;
        }
        double acc = 0.0;
        for (int i = 0; i < 6; i++) {
            acc += order[i] == null ? Math.PI : order[i].width;
            if (from < acc) {
                return order[i] == null ? District.DOWNTOWN : order[i];
            }
        }
        return order[5] == null ? District.DOWNTOWN : order[5];
    }

    /** Angles (start, end) of a quarter, in the direction of increasing angle. */
    public double[] sector(District district) {
        for (int i = 0; i < 6; i++) {
            if (order[i] == district) {
                return new double[] {sectorStart[i], wrap(sectorStart[i] + district.width)};
            }
        }
        return new double[] {0.0, 0.0};
    }

    public double sectorMiddle(District district) {
        double[] s = sector(district);
        return wrap(s[0] + district.width / 2.0);
    }

    public double downtownAngle() {
        return downtownAngle;
    }

    public double tunnelAngle() {
        return tunnelAngle;
    }

    public int terraces() {
        return terraces;
    }

    public double terraceDepth() {
        return terraceDepth;
    }

    public int terraceOf(double r) {
        return Math.max(0, Math.min(terraces - 1, (int) Math.floor((r - rim) / terraceDepth)));
    }

    /** Radius where terrace k starts (its front edge, on the side of the hole). */
    public double terraceStart(int k) {
        return rim + k * terraceDepth;
    }

    /** Top block of terrace k: from the rim (Y 99) up to the foot of the mountain (Y 130). */
    public int terraceFloor(int k) {
        return terraces == 1 ? RIM_TOP : RIM_TOP + (int) Math.round((FOOT_TOP - RIM_TOP) * k / (double) (terraces - 1));
    }

    public double[] streetAngles() {
        return streetAngles.clone();
    }

    /** Index of the street nearest to this angle. */
    public int nearestStreet(double a) {
        if (streetAngles.length == 0) {
            return -1;
        }
        double step = Math.PI * 2.0 / streetAngles.length;
        double from = wrap(a - streetAngles[0]);
        return (int) Math.floorMod(Math.round(from / step), (long) streetAngles.length);
    }

    /** Distance (blocks, along the ring) from the axis of the nearest street. */
    public double streetLateral(double a, double r) {
        int i = nearestStreet(a);
        return i < 0 ? Double.MAX_VALUE : Math.abs(wrap(a - streetAngles[i])) * r;
    }

    public int squareFacing() {
        return squareFacing;
    }

    public int squareFront() {
        return squareFront;
    }

    public int squareY() {
        return squareY;
    }

    /** Origin of the square's frame: the trailhead of the centre. */
    public int[] squareOrigin() {
        return new int[] {squareX, squareZ};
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
            int ground = plateau(x, z, r, a);
            int ramp = rampFloor(x, z, null);
            return ramp == Integer.MIN_VALUE ? ground : Math.min(ground, ramp);
        }
        double cliff = cliff(a);
        if (r < cliff) {
            int pad = padGround(x, z, r, a);
            if (pad != Integer.MIN_VALUE) {
                return pad;
            }
            if (trail.length > 0 && Math.abs(r - trailRadius(a)) <= 1.5) {
                return trailHeight(a);
            }
            return mountain(x, z, r, a, cliff);
        }
        if (r < cliff + FOOT_FLAT) {
            return CLIFF_FOOT;
        }
        double t = AbyssShape.smoothstep((r - cliff - FOOT_FLAT) / Math.max(1.0, reach() - cliff - FOOT_FLAT));
        int vanilla = Math.min(SEA - 3, vanillaFloor.applyAsInt(x, z));
        return (int) Math.round(AbyssShape.lerp(t, CLIFF_FOOT, vanilla));
    }

    /**
     * The plateau in terraces, Y 99 along the rim up to Y 130 at the foot of the mountain; the streets
     * going out from the rim climb from one terrace to the next in stairs (one block per block) at the
     * back of the lower one; the square of the centre and its grand stair.
     */
    private int plateau(int x, int z, double r, double a) {
        int square = squareGround(x, z);
        if (square != Integer.MIN_VALUE) {
            return square;
        }
        int k = terraceOf(r);
        int floor = terraceFloor(k);
        if (k + 1 < terraces && streetLateral(a, r) <= STREET_HALF) {
            double edge = terraceStart(k + 1);
            int rise = terraceFloor(k + 1) - floor;
            if (r >= edge - rise) {
                return floor + (int) Math.floor(r - (edge - rise)) + 1;
            }
        }
        return floor;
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
