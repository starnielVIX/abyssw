package fr.abysse.worldgen.shape;

import fr.abysse.worldgen.shape.RingTerrain.District;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure Java street network of Orth (series 3), a function of the column: the rim promenade, the arc
 * streets that follow the terraces (one of them the ring road all round the town), the radial streets
 * climbing from the rim to the foot of the mountain in stairs, the crooked alleys between them, the
 * civic frame (square, buildings, avenue), the walls of the South and the trailheads. What is left is
 * cut into blocks ({@link Column#cell()}) that {@link RingCity} fills with houses.
 */
public final class OrthStreets {
    public static final int OUT = 0;
    /** Between the irregular edge of the hole and the rail. */
    public static final int EDGE = 1;
    /** The rail along the rim (a parapet with openings). */
    public static final int RAIL = 2;
    public static final int ARC = 3;
    public static final int RING = 4;
    public static final int RADIAL = 5;
    public static final int ALLEY = 6;
    public static final int AVENUE = 7;
    /** The edge strip of the avenue (lamps, trees, kerb walls). */
    public static final int KERB = 8;
    public static final int CIVIC = 9;
    /** The walls of the South and their towers. */
    public static final int WALL = 10;
    /** The ring road through a gate of the walls. */
    public static final int GATE = 11;
    /** Paved place round a trailhead. */
    public static final int PLAZA = 12;
    /** The trench down to a trailhead. */
    public static final int RAMP = 13;
    /** Ground of a block of houses. */
    public static final int CELL = 14;

    /** Spacing of the radial streets along the rim, and their half width. */
    static final double SPACING = 70.0;
    static final double SOUTH_SPACING = 96.0;
    static final double STREET_HALF = 3.0;
    static final double SOUTH_STREET_HALF = 1.5;
    static final double WALL_HALF = 1.5;
    static final double TOWER_RADIUS = 3.5;
    static final double TOWER_SPACING = 50.0;
    static final int RIM_WIDTH = 6;
    static final int RING_WIDTH = 5;
    /** Width of a block between alleys. */
    static final double BLOCK = 30.0;
    static final double SOUTH_BLOCK = 26.0;
    static final double WOBBLE = 2.5;

    /** What lies at one column. */
    public static final class Column {
        public int cls;
        public int k;
        /** Top block of the ground. */
        public int ground;
        /** Direction a stair at the top faces (its high side), or -1. */
        public int stair = -1;
        /** Whether the top is a bottom slab (the half steps of the avenue and the road). */
        public boolean slab;
        public int sector;
        public int sub;
        public District district;
        public double r;
        public double angle;
        /** Depth into the terrace from its front edge. */
        public double depth;
        /** Position along the axis of the civic frame (b) and across it (a). */
        public int a;
        public int b;

        /** Id of the block of houses: terrace, sector, sub-block. */
        public long cell() {
            return (long) k << 40 | (long) sector << 16 | sub;
        }

        public boolean street() {
            return cls == ARC || cls == RING || cls == RADIAL || cls == ALLEY || cls == AVENUE || cls == GATE || cls == PLAZA
                    || cls == KERB;
        }
    }

    record Divider(double angle, double half, boolean wall, double phase, District district) {
    }

    record Alley(double fraction, int width, double phase1, double phase2) {
    }

    private final RingTerrain ring;
    private final AbyssLocation location;
    private final double rim;
    private final int ringK;
    private final Divider[] dividers;
    private final double[] angles;
    private final Alley[][][] alleys;
    private final List<double[]> towers = new ArrayList<>();

    public OrthStreets(RingTerrain ring) {
        this.ring = ring;
        this.location = ring.location();
        this.rim = ring.rim();
        this.ringK = (ring.terraces() + 1) / 2;
        List<Divider> list = new ArrayList<>();
        long h = AbyssNoise.mix(ring.seed() + 0x5717L);
        double[] south = ring.sector(District.SOUTH);
        for (District d : District.values()) {
            double[] s = ring.sector(d);
            double spacing = (d == District.SOUTH ? SOUTH_SPACING : SPACING) * ring.scale();
            double half = d == District.SOUTH ? SOUTH_STREET_HALF : STREET_HALF;
            double arc = Math.PI / 2.0 * rim;
            int n = Math.max(1, (int) Math.round(arc / spacing));
            for (int i = 0; i < n; i++) {
                h = AbyssNoise.mix(h);
                double a = RingTerrain.wrap(s[0] + (i + 0.5 + (AbyssNoise.unit(h) - 0.5) * 0.2) * Math.PI / 2.0 / n);
                if (!nearAxis(a)) {
                    list.add(new Divider(a, half, false, AbyssNoise.unit(AbyssNoise.mix(h)) * Math.PI * 2.0, d));
                }
            }
        }
        list.add(new Divider(south[0], WALL_HALF, true, 0.0, District.SOUTH));
        list.add(new Divider(south[1], WALL_HALF, true, 0.0, District.SOUTH));
        list.sort((p, q) -> Double.compare(p.angle(), q.angle()));
        this.dividers = list.toArray(new Divider[0]);
        this.angles = new double[dividers.length];
        for (int i = 0; i < dividers.length; i++) {
            angles[i] = dividers[i].angle();
        }
        // Towers along each wall, from the rim to the foot.
        for (double wall : south) {
            double from = rim + RingTerrain.RIM_EDGE + 4.0;
            double to = ring.foot(wall) - 4.0;
            int n = Math.max(1, (int) Math.round((to - from) / TOWER_SPACING));
            // The gate where the ring road goes through, between two towers.
            double gate = ring.terraceStart(ringK, wall);
            for (int i = 0; i <= n; i++) {
                double r = from + (to - from) * i / n;
                if (r > gate - 16.0 && r < gate + RING_WIDTH + 16.0) {
                    continue;
                }
                towers.add(new double[] {location.centerX() + Math.cos(wall) * r, location.centerZ() + Math.sin(wall) * r});
            }
            for (double r : new double[] {gate - TOWER_RADIUS - 1.5, gate + RING_WIDTH + TOWER_RADIUS + 0.5}) {
                towers.add(new double[] {location.centerX() + Math.cos(wall) * r, location.centerZ() + Math.sin(wall) * r});
            }
        }
        // Alleys of every block of every terrace.
        int terraces = ring.terraces();
        alleys = new Alley[terraces][dividers.length][];
        for (int k = 0; k < terraces; k++) {
            for (int s = 0; s < dividers.length; s++) {
                Divider left = dividers[s];
                Divider right = dividers[(s + 1) % dividers.length];
                double mid = (ring.terraceStart(k, left.angle()) + ring.terraceStart(k + 1, left.angle())) / 2.0;
                double span = RingTerrain.wrap(right.angle() - left.angle());
                if (span < 0) {
                    span += Math.PI * 2.0;
                }
                double width = span * mid;
                District d = ring.district(left.angle() + span / 2.0);
                double block = (d == District.SOUTH ? SOUTH_BLOCK : BLOCK) * ring.scale();
                int m = Math.max(0, (int) Math.round(width / block) - 1);
                Alley[] row = new Alley[m];
                for (int i = 0; i < m; i++) {
                    h = AbyssNoise.mix(h);
                    double f = (i + 1.0) / (m + 1.0) + (AbyssNoise.unit(h) - 0.5) * 0.12 / (m + 1.0);
                    h = AbyssNoise.mix(h);
                    int w = AbyssNoise.unit(h) < 0.55 ? 2 : 1;
                    h = AbyssNoise.mix(h);
                    double p1 = AbyssNoise.unit(h) * 6.283;
                    h = AbyssNoise.mix(h);
                    row[i] = new Alley(f, w, p1, AbyssNoise.unit(h) * 6.283);
                }
                alleys[k][s] = row;
            }
        }
    }

    /** Whether a radial street at this angle would run too close to the civic frame or the avenue. */
    private boolean nearAxis(double a) {
        for (double r : new double[] {rim + 8.0, rim + 60.0, ring.foot(a) - 3.0}) {
            int x = (int) Math.floor(location.centerX() + Math.cos(a) * r);
            int z = (int) Math.floor(location.centerZ() + Math.sin(a) * r);
            int[] l = ring.local(x, z);
            if (l[1] > -30 && Math.abs(l[0]) < (r < rim + 100.0 ? RingTerrain.CIVIC_HALF + 16 : 26)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether (a, b) lies in the levelled civic frame: a rectangle with its two back corners cut off, so
     * that the ring road never runs into it.
     */
    public static boolean civicFrame(int a, int b) {
        int abs = Math.abs(a);
        return abs <= RingTerrain.CIVIC_HALF && b >= 0 && b < RingTerrain.CIVIC_DEPTH - Math.max(0, abs - 46);
    }

    public int ringTerrace() {
        return ringK;
    }

    /** Width of the arc street at the front of terrace k in a quarter. */
    public int arcWidth(int k, District d) {
        if (k == 0) {
            return RIM_WIDTH;
        }
        if (k == ringK) {
            return RING_WIDTH;
        }
        return d == District.SOUTH ? 2 : (k % 2 == 0 ? 4 : 3);
    }

    /** Angle of divider i at radius r (radial streets waver a little). */
    private double dividerAngle(int i, double r) {
        Divider d = dividers[i];
        return d.wall() ? d.angle() : d.angle() + WOBBLE * Math.sin(r / 37.0 + d.phase()) / r;
    }

    /** Index of the divider at the left of an angle (the largest angle below it, wrapping round). */
    private int leftDivider(double a, double r) {
        int lo = 0;
        int hi = angles.length;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (angles[mid] <= a) {
                lo = mid + 1;
            } else {
                hi = mid;
            }
        }
        int n = angles.length;
        int i = Math.floorMod(lo - 1, n);
        // Wobble may move a line across the angle: of the neighbours, the nearest one on the left.
        int best = i;
        double bestOff = Double.MAX_VALUE;
        for (int j = i - 1; j <= i + 1; j++) {
            int c = Math.floorMod(j, n);
            double off = RingTerrain.wrap(a - dividerAngle(c, r));
            if (off < 0) {
                off += Math.PI * 2.0;
            }
            if (off < bestOff) {
                bestOff = off;
                best = c;
            }
        }
        return best;
    }

    public List<double[]> towers() {
        return towers;
    }

    /** The walls: {angle of the wall}. */
    public double[] walls() {
        return ring.sector(District.SOUTH);
    }

    public Divider[] dividers() {
        return dividers;
    }

    /** Fills {@code out} with what lies at column (x, z). */
    public Column classify(int x, int z, Column out) {
        double r = location.distance(x + 0.5, z + 0.5);
        double a = ring.angle(x, z);
        out.r = r;
        out.angle = a;
        out.stair = -1;
        out.slab = false;
        out.sector = 0;
        out.sub = 0;
        out.depth = 0;
        out.district = ring.district(a);
        int[] l = ring.local(x, z);
        out.a = l[0];
        out.b = l[1];
        if (r < rim - 12.0 || r >= ring.foot(a)) {
            out.cls = OUT;
            out.k = -1;
            out.ground = Integer.MIN_VALUE;
            return out;
        }
        int k = ring.terraceOf(r, a);
        out.k = k;
        out.ground = ring.terraceFloor(k);
        out.depth = r - ring.terraceStart(k, a);
        int ramp = ring.rampFloor(x, z, null);
        if (ramp != Integer.MIN_VALUE) {
            out.cls = RAMP;
            out.ground = ramp;
            return out;
        }
        if (civicFrame(l[0], l[1])) {
            out.cls = CIVIC;
            out.ground = RingTerrain.RIM_TOP;
            return out;
        }
        if (Math.abs(l[0]) <= RingTerrain.AVENUE_HALF + 1 && l[1] >= RingTerrain.CIVIC_DEPTH && l[1] < ring.footB() + 2) {
            out.cls = Math.abs(l[0]) <= RingTerrain.AVENUE_HALF ? AVENUE : KERB;
            double h = ring.axisHeight(l[1]);
            out.ground = (int) Math.floor(h);
            out.slab = h - Math.floor(h) >= 0.5;
            if (out.ground > (int) Math.floor(ring.axisHeight(l[1] - 1))) {
                out.stair = ring.facing();
            }
            return out;
        }
        if (r < rim + RingTerrain.RIM_EDGE) {
            out.cls = EDGE;
            return out;
        }
        if (nearRamp(x, z)) {
            out.cls = PLAZA;
            return out;
        }
        for (double[] t : towers) {
            if (Math.hypot(x + 0.5 - t[0], z + 0.5 - t[1]) <= TOWER_RADIUS) {
                out.cls = WALL;
                return out;
            }
        }
        int s = leftDivider(a, r);
        out.sector = s;
        double leftLat = RingTerrain.wrap(a - dividerAngle(s, r)) * r;
        int next = (s + 1) % dividers.length;
        double rightLat = RingTerrain.wrap(dividerAngle(next, r) - a) * r;
        Divider left = dividers[s];
        Divider right = dividers[next];
        boolean onLeft = leftLat < left.half();
        boolean onRight = rightLat <= right.half();
        int width = arcWidth(k, out.district);
        if (onLeft || onRight) {
            Divider d = onLeft ? left : right;
            if (d.wall()) {
                out.cls = k == ringK && out.depth < width ? GATE : WALL;
                return out;
            }
            out.cls = RADIAL;
            stairs(out, r, a, k);
            return out;
        }
        if (k == 0 && out.depth < 1.0) {
            out.cls = RAIL;
            return out;
        }
        if (out.depth < width) {
            out.cls = k == ringK ? RING : ARC;
            return out;
        }
        // Alleys of this block.
        Alley[] row = alleys[k][s];
        double total = leftLat + rightLat - left.half() - right.half();
        double from = leftLat - left.half();
        int sub = 0;
        for (Alley alley : row) {
            double c = alley.fraction() * total + Math.round(1.4 * Math.sin(r / 8.0 + alley.phase1()) + 0.7 * Math.sin(r / 3.7 + alley.phase2()));
            double off = from - c;
            if (off >= -alley.width() / 2.0 && off < alley.width() / 2.0) {
                out.cls = ALLEY;
                out.sub = sub;
                stairs(out, r, a, k);
                return out;
            }
            if (off >= 0) {
                sub++;
            }
        }
        out.sub = sub;
        out.cls = CELL;
        return out;
    }

    /**
     * Whether an avenue column carries the arc street of its terrace on a bridge: where the avenue runs in
     * a cut well below the terrace, the street crosses over it at the terrace floor.
     */
    public boolean bridge(Column c) {
        return (c.cls == AVENUE || c.cls == KERB) && c.k >= 1 && c.depth < arcWidth(c.k, c.district)
                && ring.terraceFloor(c.k) - c.ground >= 5;
    }

    /** Ground of a way climbing outwards (radial street, alley): stairs over the last blocks of the terrace. */
    private void stairs(Column out, double r, double a, int k) {
        int g = ring.runUp(r, a);
        if (g > out.ground) {
            out.ground = g;
            out.stair = RingTerrain.cardinal(a);
        }
    }

    private boolean nearRamp(int x, int z) {
        for (int[] ramp : ring.ramps()) {
            double ux = ramp[3] / 1000.0;
            double uz = ramp[4] / 1000.0;
            double px = x + 0.5 - (ramp[0] + 0.5);
            double pz = z + 0.5 - (ramp[2] + 0.5);
            double along = px * ux + pz * uz;
            double lateral = -px * uz + pz * ux;
            if (along >= -3.0 && along <= RingTerrain.RAMP + 4.0 && Math.abs(lateral) <= 5.5) {
                return true;
            }
        }
        return false;
    }
}
