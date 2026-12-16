package fr.abysse.worldgen.shape;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntBinaryOperator;

/**
 * Pure Java ground of the island of Orth (series 3), from the inside out: the town sloping down in
 * terraces to the rim of the hole, one ring of mountains with pale cliffs towards the town, green
 * hills down to an irregular coast with beaches, coves and low capes, a few islets, then the deep sea.
 * Horizontal sizes scale with the hole ({@link AbyssShape#scale()}); heights are absolute Y.
 *
 * <pre>
 *   r:  0 ── 500 ──────── 700 ── crest ≈745 ── 800 ─────────── coast 850–1095 ── islets ≤ 1100 ── sea
 *       hole  rim Y 99 ↗ town ↗ Y 140 │ cliffs  Y 190–240  hills Y 104 ↘ 70     beaches, coves, capes
 * </pre>
 *
 * <p>Besides the ground it holds the layout every part of the town shares: the terraces, the four
 * quarters, the civic frame (the square, the avenue, the tunnel and the port all on one straight line
 * facing the players' spawn), the passes, the crest trail and its mills, the cove of the port and the
 * lighthouse.
 */
public final class RingTerrain {
    /** Sea level of the overworld: water up to Y 62. */
    public static final int SEA = 63;
    /** Top block of the town along the rim: standing there, the feet are at d = 64 − 100 = −36. */
    public static final int RIM_TOP = 99;
    /** Top block of the town at the foot of the mountain. */
    public static final int FOOT_TOP = 140;
    /** Deck of the quays, one block above the sea. */
    public static final int QUAY = SEA + 1;
    /** Outer radius of the town (foot of the mountain), before scaling. */
    public static final double PLATEAU_OUTER = 700.0;
    /** Radius of the crest and of the outer foot of the ridge, before scaling. */
    static final double CREST = 744.0;
    static final double RIDGE_OUTER = 800.0;
    /** The coast keeps between these radii (before scaling); nothing stands above the sea beyond {@link #LAND_MAX}. */
    public static final double COAST_MIN = 850.0;
    public static final double COAST_MAX = 1095.0;
    public static final double LAND_MAX = 1100.0;
    /** The shallow sea blends into the vanilla sea floor by this radius. */
    static final double SEA_BLEND = 1240.0;
    public static final int PEAK_MIN = 190;
    public static final int PEAK_MAX = 240;
    /** Height of the hills where the ridge ends. */
    static final int HILL_TOP = 104;
    /** Floor of a pass through the ridge. */
    public static final int PASS_FLOOR = 155;
    static final double PASS_HALF = 3.0;
    /** Steepest slope of the road from the tunnel to the quay. */
    static final double ROAD_GRADE = 0.6;
    static final double PASS_SIDE = 1.6;
    static final int PASSES = 4;
    /** Ramp from the town down to a trailhead: length (one block down per block) and half width. */
    static final int RAMP = 14;
    static final double RAMP_HALF = 1.5;
    /** Target depth of a terrace of the town (between two arc streets). */
    static final double TERRACE = 28.0;
    /** The first terrace starts this far from the rim: the irregular edge of the hole lies before it. */
    public static final int RIM_EDGE = 5;
    /** Amplitude of the waves of the arc streets (blocks). */
    static final double TERRACE_WOBBLE = 3.0;
    /** The civic frame: the square, the buildings around it, the avenue. */
    public static final int SQUARE_HALF = 30;
    public static final int SQUARE_DEPTH = 40;
    public static final int CIVIC_HALF = 66;
    public static final int CIVIC_DEPTH = 80;
    public static final int AVENUE_HALF = 4;
    /** Lateral offset of the civic axis from the trailhead of the centre (the trench stays beside the bridge). */
    static final int AXIS_OFFSET = 14;
    /** Half width of the road and the tunnel from the town to the port. */
    public static final int ROAD_HALF = 2;
    /** Radius of the middle of the cove of the port, and its radius. */
    static final double COVE_AT = 935.0;
    static final double COVE_RADIUS = 62.0;
    /** The mouth of the cove reaches this far out along the axis, past any coast. */
    static final double COVE_MOUTH = 300.0;
    /** The quays: flat ground this far around the inner half of the cove. */
    static final double QUAY_BAND = 22.0;
    public static final int MILLS = 20;
    public static final double PAD_RADIUS = 6.0;
    static final double TRAIL_GRADE = 0.8;

    /** The four quarters of the town, each 90° wide, in the order of increasing angle from the East. */
    public enum District {
        EAST("east", "port"),
        SOUTH("south", "faubourg"),
        WEST("west", "mills"),
        NORTH("north", "towers");

        public final String id;
        /** Looks of its inhabitants (models and names of {@code entity.abysse.townsfolk}). */
        public final String look;
        public final double width = Math.PI / 2.0;

        District(String id, String look) {
            this.id = id;
            this.look = look;
        }
    }

    /** What stands on a summit pad along the crest trail. */
    public enum SummitKind { MILL }

    /** A summit building: its angle, its kind, the floor of its pad. */
    public record Summit(double angle, SummitKind kind, int floor) {
    }

    /** A small island off the coast. */
    public record Islet(double x, double z, double radius, int height) {
    }

    public enum Zone {
        /** The hole (and the air above it). */
        HOLE,
        /** The town, from the rim to the foot of the mountain. */
        PLATEAU,
        /** The ridge, its cliffs and passes. */
        MOUNTAIN,
        /** The green hills between the ridge and the coast, and the islets. */
        HILLS,
        /** The shallow sea round the island and the cove of the port. */
        SEA,
        /** Beyond {@link #reach()}: vanilla. */
        VANILLA
    }

    private static final int[] DX = {0, 1, 0, -1};
    private static final int[] DZ = {-1, 0, 1, 0};

    private final AbyssLocation location;
    private final double scale;
    private final double rim;
    private final long seed;
    private final AbyssNoise peaks;
    private final AbyssNoise rough;
    private final AbyssNoise coastNoise;
    private final AbyssNoise hillNoise;
    private final int terraces;
    private final double terraceDepth;
    private final double[] passes = new double[PASSES];
    /** Trailheads of the routes: {x, feet Y, z, outward x, outward z} (axis unit vector scaled by 1000). */
    private final List<int[]> ramps = new ArrayList<>();
    private final List<Summit> summits = new ArrayList<>();
    private final List<Islet> islets = new ArrayList<>();
    private double[] trail = new double[0];
    // The civic frame, set once the trailheads are known.
    private boolean laidOut;
    private int facing;
    private int ox;
    private int oz;
    private double eastAngle;
    private int trailheadIndex;
    /** Along the axis: the foot of the mountain, the outer portal of the tunnel, the head of the cove, the middle of the cove. */
    private int footB;
    private int portalB;
    private int headB;
    private int coveB;
    private double[] axisFloor = new double[0];
    private double coveX;
    private double coveZ;
    private double[] lighthouse = new double[2];

    RingTerrain(long abyssSeed, AbyssLocation location, double scale, double rim) {
        this.location = location;
        this.scale = scale;
        this.rim = rim;
        this.seed = abyssSeed;
        this.peaks = new AbyssNoise(AbyssNoise.mix(abyssSeed + 31));
        this.rough = new AbyssNoise(AbyssNoise.mix(abyssSeed + 32));
        this.coastNoise = new AbyssNoise(AbyssNoise.mix(abyssSeed + 36));
        this.hillNoise = new AbyssNoise(AbyssNoise.mix(abyssSeed + 37));
        double span = PLATEAU_OUTER * scale - (rim + RIM_EDGE);
        this.terraces = Math.max(3, (int) Math.round(span / (TERRACE * scale)));
        this.terraceDepth = span / terraces;
        // Terrace edges and the foot of the mountain, tabulated by angle: every user reads the same values.
        this.edges = new float[terraces + 1][BINS + 1];
        for (int i = 0; i <= BINS; i++) {
            double a = -Math.PI + Math.PI * 2.0 * i / BINS;
            double c = Math.cos(a);
            double s = Math.sin(a);
            edges[0][i] = (float) (rim + RIM_EDGE);
            for (int k = 1; k < terraces; k++) {
                edges[k][i] = (float) (rim + RIM_EDGE + k * terraceDepth + TERRACE_WOBBLE * peaks.sample(c * 7.0, s * 7.0, 11.3 + k * 1.7));
            }
            edges[terraces][i] = (float) (PLATEAU_OUTER * scale + 2.0 * peaks.sample(c * 9.0 + 20.0, s * 9.0, 2.5));
        }
    }

    private static final int BINS = 16384;
    private final float[][] edges;

    private double edge(int k, double angle) {
        double t = (wrap(angle) + Math.PI) / (Math.PI * 2.0) * BINS;
        int i = Math.max(0, Math.min(BINS - 1, (int) Math.floor(t)));
        double f = t - i;
        float[] e = edges[k];
        return e[i] + (e[i + 1] - e[i]) * f;
    }

    public double scale() {
        return scale;
    }

    /** The Abyss seed this ring was drawn from. */
    public long seed() {
        return seed;
    }

    public AbyssLocation location() {
        return location;
    }

    // ------------------------------------------------------------------ layout

    /** Cuts a ramp from the town down to each trailhead ({x, feet Y, z}) and lays out the town around them. */
    void trailheads(List<int[]> heads) {
        for (int[] head : heads) {
            double dx = head[0] + 0.5 - location.centerX();
            double dz = head[2] + 0.5 - location.centerZ();
            boolean alongX = Math.abs(dx) >= Math.abs(dz);
            int ux = alongX ? (int) Math.signum(dx) * 1000 : 0;
            int uz = alongX ? 0 : (int) Math.signum(dz) * 1000;
            ramps.add(new int[] {head[0], head[1], head[2], ux, uz});
        }
        layout(heads);
    }

    /**
     * The East faces the world origin (where players spawn): of the trailheads within 67.5° of that
     * direction, the one closest to a cardinal direction gives the civic axis, a straight line along that
     * cardinal from the rim (the square) up the avenue, through the tunnel and down to the port.
     */
    private void layout(List<int[]> heads) {
        double spawn = Math.atan2(-location.centerZ(), -location.centerX());
        int best = 0;
        double bestScore = Double.MAX_VALUE;
        for (int i = 0; i < heads.size(); i++) {
            double a = angleOf(heads.get(i));
            double off = Math.abs(wrap(a - spawn));
            if (off > Math.toRadians(67.5) + 1e-6) {
                continue;
            }
            double cardinalOff = Math.abs(wrap(a - Math.round(a / (Math.PI / 2)) * (Math.PI / 2)));
            double score = cardinalOff + 0.25 * off;
            if (score < bestScore) {
                bestScore = score;
                best = i;
            }
        }
        trailheadIndex = best;
        int[] head = heads.get(best);
        facing = cardinal(angleOf(head));
        int side = (facing + 1) & 3;
        int startX = head[0] + AXIS_OFFSET * DX[side];
        int startZ = head[2] + AXIS_OFFSET * DZ[side];
        // The front of the square stands on firm ground just past the irregular edge of the hole.
        int front = -40;
        for (; front < 120; front++) {
            boolean ok = true;
            for (int a = -SQUARE_HALF; a <= SQUARE_HALF && ok; a += 5) {
                ok = location.distance(startX + a * DX[side] + front * DX[facing] + 0.5,
                        startZ + a * DZ[side] + front * DZ[facing] + 0.5) >= rim + RIM_EDGE + 1;
            }
            if (ok) {
                break;
            }
        }
        ox = startX + front * DX[facing];
        oz = startZ + front * DZ[facing];
        eastAngle = Math.atan2(oz + 0.5 - location.centerZ(), ox + 0.5 - location.centerX());
        laidOut = true;
        // Along the axis: the foot of the mountain, the cove beyond the ridge.
        footB = CIVIC_DEPTH;
        while (radiusAt(0, footB) < foot(angleAt(0, footB))) {
            footB++;
        }
        coveB = footB;
        while (radiusAt(0, coveB) < COVE_AT * scale) {
            coveB++;
        }
        int[] c = world(0, coveB);
        coveX = c[0] + 0.5;
        coveZ = c[1] + 0.5;
        headB = (int) Math.floor(coveB - COVE_RADIUS * scale - QUAY_BAND + 4);
        placePasses();
        axisProfile();
        lighthouse();
        placeIslets();
        trail();
        placeSummits();
    }

    /**
     * Height (top block, fractional) along the civic axis: the civic level, the avenue climbing the
     * terraces, then the road: through the mountain in a tunnel, then down the hills to the quay, never
     * steeper than {@link #ROAD_GRADE}, following the ground where it can.
     */
    private void axisProfile() {
        int n = headB + 40;
        double[] h = new double[n + 1];
        for (int b = 0; b <= n; b++) {
            if (b < CIVIC_DEPTH) {
                h[b] = RIM_TOP;
            } else if (b < footB) {
                h[b] = runUp(radiusAt(0, b), angleAt(0, b));
            } else if (b <= headB) {
                int[] p = world(0, b);
                h[b] = Math.min(FOOT_TOP, natural(p[0], p[1]) - 1);
            } else {
                h[b] = QUAY;
            }
        }
        // The avenue climbs out of the civic level one block per block, never steeper.
        for (int b = CIVIC_DEPTH; b < footB; b++) {
            h[b] = Math.min(h[b], RIM_TOP + (b - CIVIC_DEPTH + 1));
        }
        for (int b = footB - 1; b >= CIVIC_DEPTH; b--) {
            h[b] = Math.max(h[b], h[b + 1] - 1);
        }
        // The road: from the foot (140) to the quay (64), within the grade both ways.
        h[footB] = FOOT_TOP;
        for (int b = footB + 1; b <= headB; b++) {
            h[b] = Math.max(h[b], h[b - 1] - ROAD_GRADE);
        }
        h[headB] = QUAY;
        for (int b = headB - 1; b > footB; b--) {
            h[b] = Math.min(h[b], h[b + 1] + ROAD_GRADE);
        }
        for (int b = footB + 1; b <= headB; b++) {
            h[b] = Math.max(QUAY, Math.min(h[b], h[b - 1] + ROAD_GRADE));
        }
        axisFloor = h;
        // The tunnel runs from the foot to past the last point of the ridge where the ground stands far above.
        int last = footB - 1;
        for (int b = footB; b <= headB; b++) {
            int[] p = world(0, b);
            if (radiusAt(0, b) > ridgeOuter(angleAt(0, b)) + 30.0) {
                break;
            }
            if (natural(p[0], p[1]) - axisTop(b) > 7) {
                last = b;
            }
        }
        portalB = last + 1;
    }

    /** Top block (fractional) of the civic axis at b: civic level, avenue, tunnel, road, quay. */
    public double axisHeight(int b) {
        if (b < 0) {
            return RIM_TOP;
        }
        return axisFloor[Math.min(b, axisFloor.length - 1)];
    }

    private int axisTop(int b) {
        return (int) Math.floor(axisHeight(b));
    }

    private void placePasses() {
        long h = AbyssNoise.mix(seed + 34);
        double start = AbyssNoise.unit(h) * Math.PI * 2.0;
        double axis = eastAngle;
        for (int i = 0; i < PASSES; i++) {
            h = AbyssNoise.mix(h);
            double p = wrap(start + i * Math.PI * 2.0 / PASSES + (AbyssNoise.unit(h) - 0.5) * 0.5);
            for (int tries = 0; tries < 36 && Math.abs(wrap(p - axis)) < Math.toRadians(14.0); tries++) {
                p = wrap(p + Math.toRadians(5.0));
            }
            passes[i] = p;
        }
    }

    /** The lighthouse stands on the cape beside the mouth of the cove, on the side of the higher coast. */
    private void lighthouse() {
        int side = (facing + 1) & 3;
        double best = -1;
        for (int s : new int[] {-1, 1}) {
            double d = (COVE_RADIUS + 10.0) * scale;
            double x = coveX + s * DX[side] * d * 0.8 + DX[facing] * d * 0.6;
            double z = coveZ + s * DZ[side] * d * 0.8 + DZ[facing] * d * 0.6;
            double room = coast(Math.atan2(z - location.centerZ(), x - location.centerX())) - location.distance(x, z);
            if (room > best) {
                best = room;
                lighthouse = new double[] {x, z};
            }
        }
    }

    private void placeIslets() {
        long h = AbyssNoise.mix(seed + 38);
        for (int i = 0; i < 40 && islets.size() < 14; i++) {
            h = AbyssNoise.mix(h);
            double a = AbyssNoise.unit(h) * Math.PI * 2.0;
            h = AbyssNoise.mix(h);
            double radius = (3.0 + AbyssNoise.unit(h) * 6.0) * scale;
            double c = coast(a);
            double room = LAND_MAX * scale - radius - 1.0 - (c + 10.0 * scale);
            if (room <= 0) {
                continue;
            }
            h = AbyssNoise.mix(h);
            double r = c + 10.0 * scale + AbyssNoise.unit(h) * room;
            double x = location.centerX() + Math.cos(a) * r;
            double z = location.centerZ() + Math.sin(a) * r;
            if (Math.hypot(x - coveX, z - coveZ) < (COVE_RADIUS + 90.0) * scale) {
                continue;
            }
            h = AbyssNoise.mix(h);
            islets.add(new Islet(x, z, radius, QUAY + 1 + (int) (AbyssNoise.unit(h) * 5.0)));
        }
    }

    private double angleOf(int[] head) {
        return Math.atan2(head[2] + 0.5 - location.centerZ(), head[0] + 0.5 - location.centerX());
    }

    /** Nearest cardinal of an angle (0 north, 1 east, 2 south, 3 west; atan2 angles: 0 east, π/2 south). */
    public static int cardinal(double angle) {
        int quarter = (int) Math.floorMod(Math.round(angle / (Math.PI / 2)), 4L);
        return (quarter + 1) & 3;
    }

    public static int dx(int dir) {
        return DX[dir & 3];
    }

    public static int dz(int dir) {
        return DZ[dir & 3];
    }

    // ------------------------------------------------------------------ civic frame

    /** Outward cardinal of the civic axis (0 north, 1 east, 2 south, 3 west). */
    public int facing() {
        return facing;
    }

    /** Block (x, z) at {@code a} across and {@code b} out along the civic axis. */
    public int[] world(int a, int b) {
        int side = (facing + 1) & 3;
        return new int[] {ox + a * DX[side] + b * DX[facing], oz + a * DZ[side] + b * DZ[facing]};
    }

    /** Coordinates (across, out) of a column in the civic frame. */
    public int[] local(int x, int z) {
        int side = (facing + 1) & 3;
        int dx = x - ox;
        int dz = z - oz;
        return new int[] {dx * DX[side] + dz * DZ[side], dx * DX[facing] + dz * DZ[facing]};
    }

    private double radiusAt(int a, int b) {
        int[] p = world(a, b);
        return location.distance(p[0] + 0.5, p[1] + 0.5);
    }

    private double angleAt(int a, int b) {
        int[] p = world(a, b);
        return angle(p[0], p[1]);
    }

    /** Index of the route whose trailhead is the start of layer 1 from the square. */
    public int trailheadIndex() {
        return trailheadIndex;
    }

    /** Angle of the middle of the East (the civic axis at the rim). */
    public double eastAngle() {
        return eastAngle;
    }

    /** b of the foot of the mountain on the axis (inner mouth of the tunnel). */
    public int footB() {
        return footB;
    }

    /** b of the outer mouth of the tunnel. */
    public int portalB() {
        return portalB;
    }

    /** b where the road reaches the quay. */
    public int headB() {
        return headB;
    }

    public int coveB() {
        return coveB;
    }

    public double[] cove() {
        return new double[] {coveX, coveZ};
    }

    public double coveRadius() {
        return COVE_RADIUS * scale;
    }

    public double[] lighthousePoint() {
        return lighthouse.clone();
    }

    public List<Islet> islets() {
        return List.copyOf(islets);
    }

    // ------------------------------------------------------------------ quarters, terraces

    public District district(double angle) {
        double from = wrap(angle - (eastAngle - Math.PI / 4.0));
        if (from < 0) {
            from += Math.PI * 2.0;
        }
        return District.values()[Math.min(3, (int) (from / (Math.PI / 2.0)))];
    }

    /** Angles (start, end) of a quarter, in the direction of increasing angle. */
    public double[] sector(District district) {
        double start = wrap(eastAngle - Math.PI / 4.0 + district.ordinal() * Math.PI / 2.0);
        return new double[] {start, wrap(start + Math.PI / 2.0)};
    }

    public double sectorMiddle(District district) {
        return wrap(eastAngle + district.ordinal() * Math.PI / 2.0);
    }

    public int terraces() {
        return terraces;
    }

    public double terraceDepth() {
        return terraceDepth;
    }

    /** Front edge of terrace k at this angle (k = terraces is the foot of the mountain). */
    public double terraceStart(int k, double angle) {
        return edge(Math.max(0, Math.min(terraces, k)), angle);
    }

    /** Terrace of a point of the town (0 at the rim). */
    public int terraceOf(double r, double angle) {
        int k = Math.max(0, Math.min(terraces - 1, (int) Math.floor((r - rim - RIM_EDGE) / terraceDepth)));
        while (k > 0 && r < terraceStart(k, angle)) {
            k--;
        }
        while (k < terraces - 1 && r >= terraceStart(k + 1, angle)) {
            k++;
        }
        return k;
    }

    /** Top block of terrace k: from the rim (Y 99) up to the foot of the mountain (Y 140). */
    public int terraceFloor(int k) {
        return RIM_TOP + (int) Math.round((FOOT_TOP - RIM_TOP) * Math.max(0, Math.min(terraces - 1, k)) / (double) (terraces - 1));
    }

    /**
     * Ground of a way climbing outwards through the terraces (radial streets, alleys): the floor of its
     * terrace, rising one block per block over the last blocks before the next terrace so that it meets it.
     */
    public int runUp(double r, double angle) {
        int k = terraceOf(r, angle);
        int floor = terraceFloor(k);
        if (k + 1 >= terraces) {
            return floor;
        }
        double edge = terraceStart(k + 1, angle);
        return Math.max(floor, terraceFloor(k + 1) - (int) Math.ceil(edge - r));
    }

    // ------------------------------------------------------------------ the ridge

    /** Foot of the mountain (end of the town) at this angle. */
    public double foot(double angle) {
        return edge(terraces, angle);
    }

    public double crestRadius(double angle) {
        return CREST * scale + 4.0 * peaks.sample(Math.cos(angle) * 6.0 + 50.0, Math.sin(angle) * 6.0, 3.5);
    }

    public double ridgeOuter(double angle) {
        return RIDGE_OUTER * scale + 4.0 * peaks.sample(Math.cos(angle) * 5.0 - 30.0, Math.sin(angle) * 5.0, 7.5);
    }

    /** Height of the crest without its small roughness. */
    private double crestSmooth(double a) {
        double c = Math.cos(a);
        double s = Math.sin(a);
        double n = 0.6 * peaks.sample(c * 5.0, s * 5.0, 0.5) + 0.4 * peaks.sample(c * 17.0 + 9.0, s * 17.0, 4.5);
        double p = Math.max(0.0, Math.min(1.0, 0.5 + 0.9 * n));
        return PEAK_MIN + (PEAK_MAX - PEAK_MIN) * p;
    }

    /**
     * The face towards the town: a pale cliff, a grassy ledge, a second cliff, another ledge, then the
     * steep slope to the crest; the outer side falls to the hills.
     */
    private double ridge(int x, int z, double r, double a) {
        double foot = foot(a);
        double crestR = crestRadius(a);
        double outer = ridgeOuter(a);
        double crest = crestSmooth(a) + 3.0 * rough.sample(x / 9.0, 2.5, z / 9.0);
        double c = Math.cos(a);
        double s = Math.sin(a);
        if (r < crestR) {
            double n1 = peaks.sample(c * 23.0, s * 23.0, 8.5);
            double n2 = peaks.sample(c * 19.0, s * 19.0, 12.5);
            double h1 = FOOT_TOP + (crest - FOOT_TOP) * (0.32 + 0.08 * n1);
            double h2 = FOOT_TOP + (crest - FOOT_TOP) * (0.6 + 0.06 * n2);
            double l1 = 3.5 + 2.0 * n2;
            double l2 = 3.0 + 2.0 * n1;
            double[] u = {0.0, 2.0, 2.0 + l1, 4.5 + l1, 4.5 + l1 + l2, crestR - foot};
            double[] h = {FOOT_TOP, h1, h1 + 1.5, h2, h2 + 1.5, crest};
            double t = r - foot;
            for (int i = 1; i < u.length; i++) {
                if (t <= u[i] || i == u.length - 1) {
                    double f = Math.max(0.0, Math.min(1.0, (t - u[i - 1]) / Math.max(0.5, u[i] - u[i - 1])));
                    double v = h[i - 1] + (h[i] - h[i - 1]) * f;
                    // The faces of the cliffs are rough.
                    return i == 1 || i == 3 ? v + 1.5 * rough.sample(x / 4.0, z / 4.0, 1.5) : v;
                }
            }
        }
        double hill = hills(x, z, outer, a, coast(a));
        double t = Math.max(0.0, Math.min(1.0, (r - crestR) / Math.max(1.0, outer - crestR)));
        return hill + (crest - hill) * Math.pow(1.0 - t, 1.6);
    }

    private double passHeight(int x, int z, double r, double a) {
        double best = Double.MAX_VALUE;
        double foot = foot(a);
        double crestR = crestRadius(a);
        double outer = ridgeOuter(a);
        for (double p : passes) {
            double lateral = Math.abs(wrap(a - p)) * r;
            if (lateral > 80.0) {
                continue;
            }
            double floor;
            if (r < crestR) {
                floor = FOOT_TOP + (PASS_FLOOR - FOOT_TOP) * AbyssShape.smoothstep((r - foot) / Math.max(1.0, (crestR - foot) * 0.7));
            } else {
                double hill = hills(x, z, outer + 10.0, a, coast(a));
                floor = Math.max(hill, PASS_FLOOR - TRAIL_GRADE * (r - crestR));
            }
            best = Math.min(best, floor + PASS_SIDE * Math.max(0.0, lateral - PASS_HALF));
        }
        return best;
    }

    /** Angles of the passes through the ridge. */
    public double[] passes() {
        return passes.clone();
    }

    /** The crest trail: its height every block around the ring, never steeper than {@link #TRAIL_GRADE}. */
    private void trail() {
        double r = CREST * scale;
        int n = (int) Math.ceil(Math.PI * 2.0 * r);
        double[] h = new double[n];
        for (int i = 0; i < n; i++) {
            double a = wrap(Math.PI * 2.0 * i / n);
            double v = crestSmooth(a) - 2.0;
            for (double p : passes) {
                double lateral = Math.abs(wrap(a - p)) * r;
                v = Math.min(v, PASS_FLOOR + 0.75 * Math.max(0.0, lateral - PASS_HALF - 1.0));
            }
            h[i] = v;
        }
        for (int round = 0; round < 3; round++) {
            for (int i = 0; i < 2 * n; i++) {
                h[(i + 1) % n] = Math.min(h[(i + 1) % n], h[i % n] + TRAIL_GRADE);
            }
            for (int i = 2 * n; i > 0; i--) {
                h[(i - 1) % n] = Math.min(h[(i - 1) % n], h[i % n] + TRAIL_GRADE);
            }
        }
        trail = h;
    }

    /** Radius of the crest trail at this angle. */
    public double trailRadius(double a) {
        return crestRadius(a);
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

    /** About twenty windmills on pads along the crest trail, clear of the passes and of the tunnel. */
    private void placeSummits() {
        double rt = CREST * scale;
        double step = Math.PI * 2.0 / MILLS;
        double start = eastAngle + step / 2.0;
        for (int i = 0; i < MILLS; i++) {
            double a = wrap(start + i * step);
            for (int tries = 0; tries < 12; tries++) {
                boolean clear = Math.abs(wrap(a - eastAngle)) * rt > 40.0;
                for (double p : passes) {
                    clear &= Math.abs(wrap(a - p)) * rt > 30.0;
                }
                if (clear) {
                    break;
                }
                a = wrap(a + 6.0 / rt);
            }
            summits.add(new Summit(a, SummitKind.MILL, trailHeight(a)));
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
        double r = trailRadius(summit.angle());
        return new double[] {location.centerX() + Math.cos(summit.angle()) * r, location.centerZ() + Math.sin(summit.angle()) * r};
    }

    public List<Summit> summits() {
        return List.copyOf(summits);
    }

    // ------------------------------------------------------------------ hills and coast

    /** Radius of the coast at this angle: irregular, between 850 and 1,095, wide around the port. */
    public double coast(double a) {
        double c = Math.cos(a);
        double s = Math.sin(a);
        // Big lobes (capes and bays a few hundred blocks wide), then coves, then a ragged edge; squashed
        // smoothly into 850–1,095 so the extremes never turn into arcs of a circle.
        double raw = 260.0 * coastNoise.sample(c * 2.2, s * 2.2, 0.5) + 120.0 * coastNoise.sample(c * 6.5 + 3.0, s * 6.5, 1.5)
                + 50.0 * coastNoise.sample(c * 16.0 + 7.0, s * 16.0, 3.5) + 14.0 * coastNoise.sample(c * 45.0, s * 45.0, 9.5);
        double mid = (COAST_MIN + COAST_MAX) / 2.0;
        double half = (COAST_MAX - COAST_MIN) / 2.0 - 2.0;
        double v = (mid + half * Math.tanh(raw / half)) * scale;
        if (laidOut) {
            double off = Math.abs(wrap(a - Math.atan2(coveZ - location.centerZ(), coveX - location.centerX())));
            double need = (COVE_AT + COVE_RADIUS + 28.0) * scale;
            double width = (COVE_RADIUS + 70.0) / COVE_AT;
            if (off < width) {
                double t = AbyssShape.smoothstep(off / width);
                v = Math.max(v, need * (1.0 - t) + v * t);
            }
        }
        return Math.max(COAST_MIN * scale, Math.min(COAST_MAX * scale, v));
    }

    /** Whether the shore at this angle is a beach (else low rocky cliffs and capes). */
    public boolean beach(double a) {
        return coastNoise.sample(Math.cos(a) * 9.0, Math.sin(a) * 9.0, 21.5) > -0.1;
    }

    private double hills(int x, int z, double r, double a, double coast) {
        double outer = ridgeOuter(a);
        double u = Math.max(0.0, Math.min(1.0, (r - outer) / Math.max(1.0, coast - outer)));
        double h = HILL_TOP - 34.0 * u + 7.0 * hillNoise.sample(x / 70.0, 0.5, z / 70.0) + 2.5 * hillNoise.sample(x / 23.0, 5.5, z / 23.0);
        double e = coast - r;
        if (beach(a)) {
            h = Math.min(h, 62.5 + e * 0.45);
        } else {
            h = Math.min(Math.max(h, 68.0), 67.0 + e * 1.5);
        }
        // The banks of the cove and of its mouth go down to the water, not in a wall: a gentle shore as wide as
        // the quays, then a slope of 0.8 up to the hills.
        double bank = Math.max(0.0, coveBank(x, z));
        double shore = QUAY_BAND * scale;
        h = Math.min(h, bank <= shore ? 62.5 + bank * 0.35 : 62.5 + shore * 0.35 + (bank - shore) * 0.8);
        return h;
    }

    /** Distance from a column of land to the water of the cove or its mouth (large when far from both). */
    private double coveBank(int x, int z) {
        if (!laidOut) {
            return Double.MAX_VALUE;
        }
        double bank = coveDistance(x + 0.5, z + 0.5) - COVE_RADIUS * scale;
        if (bank > 160.0 * scale) {
            return bank;
        }
        int[] l = local(x, z);
        double out = l[1] - coveB;
        if (out > 0 && out <= COVE_MOUTH * scale) {
            double half = COVE_RADIUS * scale * Math.min(1.0, 0.5 + 0.004 * out / scale);
            bank = Math.min(bank, Math.abs(l[0]) - half);
        }
        return bank;
    }

    /** Woods of the hills: above 0.15 a wood, below -0.1 open meadow. */
    public double woods(int x, int z) {
        return hillNoise.sample(x / 95.0, 17.5, z / 95.0);
    }

    private double coveDistance(double x, double z) {
        return Math.hypot(x - coveX, z - coveZ);
    }

    /** Ground of the island before the road and the civic cuts. */
    private int natural(int x, int z) {
        double r = location.distance(x + 0.5, z + 0.5);
        double a = angle(x, z);
        double foot = foot(a);
        if (r < foot) {
            return terraceFloor(terraceOf(r, a));
        }
        double outer = ridgeOuter(a);
        double h = r < outer ? Math.min(ridge(x, z, r, a), passHeight(x, z, r, a)) : hills(x, z, r, a, coast(a));
        return (int) Math.round(h);
    }

    // ------------------------------------------------------------------ zones and ground

    public double rim() {
        return rim;
    }

    public double plateauOuter() {
        return PLATEAU_OUTER * scale;
    }

    /** Beyond this radius the ground is vanilla. */
    public double reach() {
        return SEA_BLEND * scale;
    }

    public double angle(int x, int z) {
        return Math.atan2(z + 0.5 - location.centerZ(), x + 0.5 - location.centerX());
    }

    /** Whether the column lies in the water of the cove of the port. */
    public boolean inCove(int x, int z) {
        if (!laidOut) {
            return false;
        }
        double wobble = 3.0 * coastNoise.sample((x + 0.5) / 11.0, 2.5, (z + 0.5) / 11.0);
        if (coveDistance(x + 0.5, z + 0.5) < COVE_RADIUS * scale + wobble) {
            return true;
        }
        // The mouth: the cove opens to the open sea along the axis, widening towards the coast.
        int[] l = local(x, z);
        double out = l[1] - coveB;
        if (out <= 0 || out > COVE_MOUTH * scale) {
            return false;
        }
        double half = COVE_RADIUS * scale * Math.min(1.0, 0.5 + 0.004 * out / scale) + wobble;
        return Math.abs(l[0]) < half && location.distance(x + 0.5, z + 0.5) < coast(angle(x, z)) + 12.0 * scale;
    }

    /** Whether a column of sea is the shallow water round the island (turquoise), or the cove. */
    public boolean nearShore(int x, int z) {
        double r = location.distance(x + 0.5, z + 0.5);
        return inCove(x, z) || r < coast(angle(x, z)) + 70.0 * scale;
    }

    /** The islet over this column, or null. */
    public Islet islet(int x, int z) {
        for (Islet islet : islets) {
            if (Math.hypot(x + 0.5 - islet.x(), z + 0.5 - islet.z()) <= islet.radius()) {
                return islet;
            }
        }
        return null;
    }

    public Zone zone(int x, int z) {
        double r = location.distance(x + 0.5, z + 0.5);
        if (r < rim) {
            return Zone.HOLE;
        }
        double a = angle(x, z);
        if (r < foot(a)) {
            return Zone.PLATEAU;
        }
        if (r >= reach()) {
            return Zone.VANILLA;
        }
        if (r < ridgeOuter(a)) {
            return Zone.MOUNTAIN;
        }
        if (inCove(x, z)) {
            return Zone.SEA;
        }
        if (r < coast(a) || r < LAND_MAX * scale && islet(x, z) != null) {
            return Zone.HILLS;
        }
        return Zone.SEA;
    }

    /**
     * Floor block of the ramp at this column, or {@link Integer#MIN_VALUE}: a trench 3 wide climbing
     * one block per block from the trailhead outwards until it meets the town. Also gives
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

    /** The trailheads: {x, feet Y, z, outward x ×1000, outward z ×1000}. */
    public List<int[]> ramps() {
        return ramps;
    }

    /** Whether the column lies on the road and in the tunnel between the town and the port (|a| ≤ half). */
    public boolean onRoad(int x, int z, int half) {
        if (!laidOut) {
            return false;
        }
        int[] l = local(x, z);
        return Math.abs(l[0]) <= half && l[1] >= footB && l[1] <= headB + 2;
    }

    /** Whether the axis at b runs under the mountain (in the tunnel). */
    public boolean tunnel(int b) {
        return b >= footB && b < portalB;
    }

    /**
     * Top solid block of the column. {@code vanillaFloor} gives the top of the vanilla sea floor
     * (only asked for beyond the coast).
     */
    public int top(int x, int z, IntBinaryOperator vanillaFloor) {
        double r = location.distance(x + 0.5, z + 0.5);
        double a = angle(x, z);
        if (r < foot(a)) {
            int ground = terraceFloor(terraceOf(r, a));
            int ramp = rampFloor(x, z, null);
            return ramp == Integer.MIN_VALUE ? ground : Math.min(ground, ramp);
        }
        double outer = ridgeOuter(a);
        if (r < outer) {
            int pad = padGround(x, z, r, a);
            if (pad != Integer.MIN_VALUE) {
                return pad;
            }
            if (trail.length > 0 && Math.abs(r - trailRadius(a)) <= 1.5) {
                return trailHeight(a);
            }
        }
        int ground;
        boolean sea = false;
        if (r < outer) {
            ground = (int) Math.round(Math.min(ridge(x, z, r, a), passHeight(x, z, r, a)));
        } else {
            double coast = coast(a);
            Islet islet = r < LAND_MAX * scale ? islet(x, z) : null;
            if (inCove(x, z)) {
                // In the mouth (outside the round of the cove) the channel keeps at least 3 blocks of water.
                double e = Math.max(12.0, COVE_RADIUS * scale - coveDistance(x + 0.5, z + 0.5));
                ground = (int) Math.round(Math.max(50.0, 61.0 - e * 0.25));
                sea = true;
            } else if (r < coast) {
                ground = (int) Math.round(hills(x, z, r, a, coast));
                double c = coveDistance(x + 0.5, z + 0.5);
                if (laidOut && c < (COVE_RADIUS + QUAY_BAND) * scale && local(x, z)[1] <= coveB + 6) {
                    ground = QUAY;
                }
            } else if (islet != null) {
                double t = Math.hypot(x + 0.5 - islet.x(), z + 0.5 - islet.z()) / islet.radius();
                ground = (int) Math.round(SEA - 1 + (islet.height() - SEA + 1) * Math.sqrt(Math.max(0.0, 1.0 - t * t)) + 0.6);
            } else {
                double e = r - coast;
                double near = Math.max(48.0, 61.0 - e * 0.35);
                double t = AbyssShape.smoothstep((e - 30.0) / Math.max(1.0, reach() - coast - 30.0));
                int vanilla = Math.min(SEA - 3, vanillaFloor.applyAsInt(x, z));
                ground = (int) Math.round(e < 30.0 ? near : AbyssShape.lerp(t, near, vanilla));
                sea = true;
            }
        }
        if (!sea && laidOut) {
            ground = road(x, z, ground);
        }
        return ground;
    }

    /** The road from the tunnel down to the quay: cut and filled to its profile, with slopes on its sides. */
    private int road(int x, int z, int ground) {
        int[] l = local(x, z);
        int b = l[1];
        if (b < footB || b > headB + 2 || Math.abs(l[0]) > ROAD_HALF + 14) {
            return ground;
        }
        int road = axisTop(b);
        if (tunnel(b)) {
            return ground;
        }
        int side = Math.max(0, Math.abs(l[0]) - ROAD_HALF - 1);
        return Math.max(road - side, Math.min(road + side, ground));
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
