package fr.abysse.worldgen.shape;

import fr.abysse.worldgen.shape.EdgeDecor.Feature;
import fr.abysse.worldgen.shape.EdgeDecor.Kind;
import fr.abysse.worldgen.shape.EdgeDecor.Part;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.stream.IntStream;

/**
 * The large decor of layer 2 ({@link FunnelTerrain}), planned once per world: groves of giant-leaf plants (dark
 * twisted mossy trunks carrying a round domed leaf with lighter veins, the lower ones solid platforms), a dense jungle
 * of tall jungle trees with buttress roots and hanging vines, undergrowth bushes, fallen trunks, still brooks, trees
 * leaning over the rim of the hole and curtains of roots down its wall. Clearings are left open by a noise.
 * Pure Java; features draw like those of {@link EdgeDecor} (same parts, same writer).
 */
public final class FunnelDecor {
    /** Per world, scaled with the hole. */
    public static final int LEAVES = 900;
    public static final int JUNGLE = 2400;
    public static final int RIM_TREES = 180;
    public static final int SHRUBS = 6000;
    public static final int FALLEN = 150;
    public static final int BROOKS = 16;
    public static final int ROOT_CURTAINS = 70;
    /** Inbyo territories on the plateaus. */
    public static final int DENS = 24;
    /** Hollow dead trunks with a pot of relics inside, on the plateaus. */
    public static final int HOLLOW_TRUNKS = 36;

    private static final int BATCH = 512;

    private final FunnelTerrain funnel;
    private final Frame frame;
    private final double scale;
    private final EdgeDecor.Clear clear;
    private final AbyssNoise clearing;
    private final AbyssNoise grove;
    private final List<Feature> features = new ArrayList<>();
    private final Map<Long, List<Feature>> byChunk = new HashMap<>();
    private final InvertedForest inverted;
    private final SeekersCamp camp;

    /** The Seekers' Camp hanging in the middle of the cavern. */
    public SeekersCamp camp() {
        return camp;
    }

    /** The hanging trees, walkways and ropes of the inverted forest. */
    public InvertedForest inverted() {
        return inverted;
    }

    public FunnelDecor(long abyssSeed, FunnelTerrain funnel, EdgeDecor.Clear clear, SeekersCamp camp, InvertedForest inverted) {
        this.funnel = funnel;
        this.frame = funnel.frame();
        this.scale = funnel.scale();
        this.clear = clear;
        long base = AbyssNoise.mix(abyssSeed ^ 0x46554E4E454C4445L);
        this.clearing = new AbyssNoise(AbyssNoise.mix(base + 1));
        this.grove = new AbyssNoise(AbyssNoise.mix(base + 2));
        this.camp = camp;
        this.inverted = inverted;
        for (Feature f : inverted.features()) {
            index(f);
        }
        plan(base + 10, Kind.BROOK, BROOKS, 6000);
        plan(base + 11, Kind.ROOT_CURTAIN, ROOT_CURTAINS, 6000);
        plan(base + 12, Kind.RIM_TREE, RIM_TREES, 12000);
        plan(base + 17, Kind.INBYO_DEN, DENS, 12000);
        plan(base + 18, Kind.HOLLOW_TRUNK, HOLLOW_TRUNKS, 20000);
        plan(base + 15, Kind.FALLEN_TRUNK, FALLEN, 12000);
        plan(base + 13, Kind.GIANT_LEAF, LEAVES, 450000);
        plan(base + 14, Kind.JUNGLE_TREE, JUNGLE, 80000);
        plan(base + 16, Kind.SHRUB, SHRUBS, 80000);
    }

    public List<Feature> features() {
        return features;
    }

    /** Features whose box meets the 16×16 column of chunk (cx, cz). */
    public List<Feature> inChunk(int cx, int cz) {
        return byChunk.getOrDefault(key(cx, cz), List.of());
    }

    /** What the decor puts at a block (the first feature that has something there). */
    public Part at(int x, int d, int z) {
        for (Feature f : inChunk(x >> 4, z >> 4)) {
            if (x >= f.x0 && x <= f.x1 && z >= f.z0 && z <= f.z1 && d >= f.d0 && d <= f.d1) {
                Part part = f.at(x, d, z);
                if (part != Part.NONE) {
                    return part;
                }
            }
        }
        return Part.NONE;
    }

    /** The first feature of a kind, nearest to a point, or null: for commands. */
    public Feature nearest(Kind kind, int x, int z) {
        Feature best = null;
        double bestDist = Double.MAX_VALUE;
        for (Feature f : features) {
            if (f.kind != kind) {
                continue;
            }
            int[] s = f.spot();
            double dist = (s[0] - x) * (double) (s[0] - x) + (s[2] - z) * (double) (s[2] - z);
            if (dist < bestDist) {
                bestDist = dist;
                best = f;
            }
        }
        return best;
    }

    private static long key(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
    }

    static double hash(long salt, int x, int d, int z) {
        return AbyssNoise.unit(AbyssNoise.mix(salt ^ x * 0x9E3779B97F4A7C15L ^ d * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L));
    }

    // ---------------------------------------------------------------- placement

    /** A feature of this layer: its footprint on the ground (what may not overlap) and whether it is a canopy. */
    abstract static class Plant extends Feature {
        int fx0;
        int fx1;
        int fz0;
        int fz1;
        /** Canopies (crowns, leaves) may overlap each other above the ground. */
        boolean canopy;
        /** Trunk centre at the ground and the half-width of the canopy, for spacing canopies. */
        double tx;
        double tz;
        double spread;

        Plant(Kind kind) {
            super(kind);
        }

        /** Rows above the ground kept free under the canopy (ground features may stand there). */
        int groundRows() {
            return 0;
        }

        void footprint(int x0, int z0, int x1, int z1) {
            fx0 = x0;
            fz0 = z0;
            fx1 = x1;
            fz1 = z1;
        }
    }

    private boolean add(Plant f) {
        for (int cx = (f.x0 - 8) >> 4; cx <= (f.x1 + 8) >> 4; cx++) {
            for (int cz = (f.z0 - 8) >> 4; cz <= (f.z1 + 8) >> 4; cz++) {
                for (Feature other : byChunk.getOrDefault(key(cx, cz), List.of())) {
                    if (!(other instanceof Plant o)) {
                        continue;
                    }
                    if (f.fx0 - 1 <= o.fx1 && o.fx0 - 1 <= f.fx1 && f.fz0 - 1 <= o.fz1 && o.fz0 - 1 <= f.fz1
                            && f.d0 - 2 <= o.d1 && o.d0 - 2 <= f.d1) {
                        return false;
                    }
                    if (f.canopy && o.canopy) {
                        // Crowns may overlap, but never so much that one hides the other.
                        double dist = Math.hypot(f.tx - o.tx, f.tz - o.tz);
                        if (dist < 0.55 * (f.spread + o.spread) && Math.abs(f.d0 - o.d0) < 4) {
                            return false;
                        }
                    } else if (!f.canopy && !o.canopy && f.overlaps(o, 1)) {
                        return false;
                    } else if (f.canopy != o.canopy) {
                        // A canopy over a ground feature is fine; a ground feature in the crown is not.
                        Plant c = f.canopy ? f : o;
                        Plant g = f.canopy ? o : f;
                        if (g.x0 <= c.x1 && c.x0 <= g.x1 && g.z0 <= c.z1 && c.z0 <= g.z1 && c.d0 <= g.d1
                                && g.d0 < c.d1 - c.groundRows()) {
                            return false;
                        }
                    }
                }
            }
        }
        if (clear.blocked(f.x0 - 2, f.z0 - 2, f.x1 + 2, f.z1 + 2, f.d0 - 2, f.d1 + 2, (x, d, z) -> near(f, x, d, z, 2))) {
            return false;
        }
        index(f);
        return true;
    }

    private void index(Feature f) {
        features.add(f);
        for (int cx = f.x0 >> 4; cx <= f.x1 >> 4; cx++) {
            for (int cz = f.z0 >> 4; cz <= f.z1 >> 4; cz++) {
                byChunk.computeIfAbsent(key(cx, cz), k -> new ArrayList<>()).add(f);
            }
        }
    }

    private static boolean near(Feature f, int x, int d, int z, int margin) {
        for (int nx = Math.max(f.x0, x - margin); nx <= Math.min(f.x1, x + margin); nx++) {
            for (int nz = Math.max(f.z0, z - margin); nz <= Math.min(f.z1, z + margin); nz++) {
                for (int nd = Math.max(f.d0, d - margin); nd <= Math.min(f.d1, d + margin); nd++) {
                    if (f.at(nx, nd, nz) != Part.NONE) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** A ground spot of the bowl: column, its floor row (rock, air above) and the air above it. */
    record Site(int x, int z, double a, double r, int floor, int headroom, FunnelTerrain.Column column) {
    }

    private Site site(SplittableRandom random, double rMin, double rMax) {
        double a = -Math.PI + random.nextDouble() * Math.PI * 2;
        double r = Math.sqrt(rMin * rMin + random.nextDouble() * (rMax * rMax - rMin * rMin));
        int x = frame.blockX(a, r);
        int z = frame.blockZ(a, r);
        FunnelTerrain.Column c = funnel.column(x, z);
        int floor = c.floor();
        if (c.tier() < 0 || floor < 0 || !c.rock(floor) || c.rock(floor - 1)) {
            return null;
        }
        // Ever more wooded going down: a third of the density under layer 1, all of it from two thirds of the way.
        double t = (floor - FunnelTerrain.TOP) / (double) (c.rimTop() - FunnelTerrain.TOP);
        if (random.nextDouble() > 0.33 + t) {
            return null;
        }
        int up = 0;
        while (up < 120 && floor - up - 1 >= FunnelTerrain.TOP && !c.rock(floor - up - 1)) {
            up++;
        }
        return new Site(x, z, frame.angle(x, z), r, floor, up, c);
    }

    /** Whether the ground around a point lies within ±tolerance rows of the floor, all rock under air. */
    private boolean flat(double cx, double cz, double radius, int floor, int tolerance) {
        int reach = (int) Math.ceil(radius);
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                if (dx * dx + dz * dz > radius * radius + 0.5) {
                    continue;
                }
                FunnelTerrain.Column c = funnel.column((int) Math.floor(cx) + dx, (int) Math.floor(cz) + dz);
                int f = c.floor();
                if (f < 0 || Math.abs(f - floor) > tolerance || !c.rock(f) || c.rock(f - 1)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Fewest rows of air above the floor row over a disc (up to {@code need}). */
    private int headroom(double cx, double cz, double radius, int floor, int need) {
        int reach = (int) Math.ceil(radius);
        int min = need;
        for (int dx = -reach; dx <= reach; dx += Math.max(1, reach / 3)) {
            for (int dz = -reach; dz <= reach; dz += Math.max(1, reach / 3)) {
                if (dx * dx + dz * dz > radius * radius + 0.5) {
                    continue;
                }
                FunnelTerrain.Column c = funnel.column((int) Math.floor(cx) + dx, (int) Math.floor(cz) + dz);
                int up = 0;
                while (up < min && floor - up - 1 >= FunnelTerrain.TOP && !c.rock(floor - up - 1)) {
                    up++;
                }
                min = Math.min(min, up);
            }
        }
        return min;
    }

    /** Clearings: open glades where no tree stands. */
    private boolean inClearing(int x, int z) {
        return clearing.sample(x / 70.0, z / 70.0, 1.7) > 0.32;
    }

    /** Groves of giant leaves: where the noise is high, giant leaves; elsewhere the jungle. */
    private double groveness(int x, int z) {
        return grove.sample(x / 160.0, z / 160.0, 4.1);
    }

    private interface Build {
        Plant make(SplittableRandom random);
    }

    private void plan(long seed, Kind kind, int target, int tries) {
        Build build = switch (kind) {
            case GIANT_LEAF -> this::giantLeaf;
            case JUNGLE_TREE -> random -> jungleTree(random, false);
            case RIM_TREE -> random -> jungleTree(random, true);
            case SHRUB -> this::shrub;
            case FALLEN_TRUNK -> this::fallen;
            case INBYO_DEN -> this::den;
            case HOLLOW_TRUNK -> this::hollow;
            case BROOK -> this::brook;
            case ROOT_CURTAIN -> this::roots;
            default -> throw new IllegalArgumentException(kind.name());
        };
        int goal = (int) Math.round(target * scale * scale);
        int placed = 0;
        for (int first = 0; first < tries && placed < goal; first += BATCH) {
            int from = first;
            List<Plant> batch = IntStream.range(from, from + BATCH).parallel()
                    .mapToObj(i -> build.make(new SplittableRandom(AbyssNoise.mix(seed * 31 + i)))).toList();
            for (Plant f : batch) {
                if (placed < goal && f != null && add(f)) {
                    placed++;
                }
            }
        }
    }

    // ---------------------------------------------------------------- giant leaves

    /**
     * A giant-leaf plant: a dark twisted trunk 2–4 wide and 15–40 tall, mossy, with pale patches of bare wood at the
     * foot and roots, carrying one round leaf 12–30 across, domed, its rim drooping, with lighter veins radiating
     * from the middle. Low leaves are solid platforms of wool and moss; higher ones are leaves, often tilted.
     */
    public static final class GiantLeaf extends Plant {
        int cx;
        int cz;
        int floor;
        int height;
        double trunkRadius;
        double twist;
        double twistPeriod;
        double phase;
        double leafRadius;
        double dome;
        double tiltX;
        double tiltZ;
        int veins;
        double veinPhase;
        boolean platform;
        long salt;

        GiantLeaf() {
            super(Kind.GIANT_LEAF);
            canopy = true;
        }

        @Override
        int groundRows() {
            return height - 2;
        }

        /** Whether the leaf is a solid platform one can walk on. */
        public boolean platform() {
            return platform;
        }

        /** The top block of the leaf over its middle {x, d, z} (feet stand one row above), or null. */
        public int[] leafTop() {
            double[] c = centre(height);
            int x = (int) Math.floor(c[0]);
            int z = (int) Math.floor(c[1]);
            for (int d = d0; d <= d1; d++) {
                if (at(x, d, z) != Part.NONE) {
                    return new int[] {x, d, z};
                }
            }
            return null;
        }

        @Override
        public int[] spot() {
            return new int[] {cx, floor - 1, cz};
        }

        private double[] centre(double h) {
            double t = h / twistPeriod * Math.PI * 2 + phase;
            double grow = Math.min(1.0, h / 6.0);
            return new double[] {cx + 0.5 + twist * grow * Math.sin(t), cz + 0.5 + twist * grow * Math.cos(t) * 0.8};
        }

        private double radiusAt(double h) {
            double r = trunkRadius * (1.0 - 0.25 * h / height);
            if (h < 3) {
                r += (3 - h) * 0.45;
            }
            return r;
        }

        private boolean trunk(int x, int h, int z) {
            if (h < 1 || h > height + Math.ceil(dome)) {
                return false;
            }
            double[] c = centre(Math.min(h, height));
            double dx = x + 0.5 - c[0];
            double dz = z + 0.5 - c[1];
            double r = radiusAt(Math.min(h, height));
            return dx * dx + dz * dz <= r * r;
        }

        /** Height of the leaf surface over the floor at a distance ρ (0–1) from its middle and a position. */
        private double surface(double rho, double dx, double dz) {
            double lift = dome * (1.0 - rho * rho) - 1.2 * Math.max(0, rho - 0.8) / 0.2;
            return height + 1 + lift + tiltX * dx + tiltZ * dz;
        }

        private double outline(double angle) {
            return leafRadius * (1.0 + 0.1 * Math.sin(3 * angle + phase) + 0.05 * Math.sin(5 * angle + veinPhase));
        }

        @Override
        public Part at(int x, int d, int z) {
            int h = floor - d;
            if (trunk(x, h, z)) {
                if (h > height - 1) {
                    return Part.MOSS_BLOCK;
                }
                double roll = hash(salt, x, d, z);
                if (h <= 5 && hash(salt + 3, x, d / 3, z) < 0.3) {
                    return Part.STRIPPED_WOOD;
                }
                return roll < 0.14 ? Part.MOSS_BLOCK : Part.WOOD_DARK_OAK;
            }
            double[] top = centre(height);
            double dx = x + 0.5 - top[0];
            double dz = z + 0.5 - top[1];
            double dist = Math.sqrt(dx * dx + dz * dz);
            double angle = Math.atan2(dz, dx);
            double edge = outline(angle);
            if (dist <= edge + 0.5 && h > height - 3) {
                double rho = Math.min(1.0, dist / edge);
                // Gapless: the leaf fills every row the surface crosses within half a block around the column.
                double step = 0.7 / edge;
                double hi = Math.max(surface(Math.max(0, rho - step), dx, dz), surface(Math.min(1, rho + step), dx, dz));
                double lo = Math.min(surface(Math.max(0, rho - step), dx, dz), surface(Math.min(1, rho + step), dx, dz));
                if (h >= Math.floor(lo + 0.5) && h <= Math.floor(hi + 0.5) && dist <= edge) {
                    // The slit of the leaf, from the middle to the rim.
                    double slit = Math.abs(Math.IEEEremainder(angle - veinPhase - Math.PI / veins, Math.PI * 2));
                    if (dist > 2.5 && slit * dist < 0.6) {
                        return Part.NONE;
                    }
                    double sector = Math.PI * 2 / veins;
                    double off = Math.abs(Math.IEEEremainder(angle - veinPhase, sector)) * dist;
                    boolean vein = dist < 1.6 || (off < 0.55 && dist < edge - 1.0);
                    if (vein) {
                        return Part.MOSS_BLOCK;
                    }
                    if (platform) {
                        return dist > edge - 1.0 && hash(salt + 5, x, d, z) < 0.5 ? Part.LEAF_DARK : Part.LEAF_GREEN;
                    }
                    return Part.LEAVES_AZALEA;
                }
            }
            if (h >= 1 && h <= 4) {
                // Roots spread at the foot.
                double[] c = centre(0);
                double rx = x + 0.5 - c[0];
                double rz = z + 0.5 - c[1];
                double rd = Math.sqrt(rx * rx + rz * rz);
                if (rd > radiusAt(0) && rd < radiusAt(0) + 2.5 && h == 1 && hash(salt + 7, x, 0, z) < 0.45) {
                    return Part.TWIGS;
                }
            }
            // Ivy on the trunk.
            if (h >= 2 && h < height - 1 && hash(salt + 11, x, d, z) < 0.16) {
                if (trunk(x + 1, h, z)) {
                    return Part.VINE_E;
                }
                if (trunk(x - 1, h, z)) {
                    return Part.VINE_W;
                }
                if (trunk(x, h, z + 1)) {
                    return Part.VINE_S;
                }
                if (trunk(x, h, z - 1)) {
                    return Part.VINE_N;
                }
            }
            return Part.NONE;
        }
    }

    private Plant giantLeaf(SplittableRandom random) {
        Site site = site(random, (FunnelTerrain.HOLE + 25) * scale, (FunnelTerrain.BOWL - 10) * scale);
        if (site == null || inClearing(site.x, site.z) || groveness(site.x, site.z) < -0.05 + random.nextDouble() * 0.2) {
            return null;
        }
        GiantLeaf f = new GiantLeaf();
        f.salt = random.nextLong();
        f.trunkRadius = 1.0 + random.nextDouble();
        f.leafRadius = 6 + random.nextDouble() * 9;
        f.dome = f.leafRadius * (0.12 + random.nextDouble() * 0.12);
        f.height = 15 + random.nextInt(26);
        int need = f.height + (int) Math.ceil(f.dome) + 4;
        if (site.headroom < need) {
            f.height = site.headroom - (int) Math.ceil(f.dome) - 4;
            if (f.height < 15) {
                return null;
            }
        }
        f.platform = f.height <= 24 || random.nextDouble() < 0.25;
        if (!f.platform && random.nextDouble() < 0.7) {
            double t = random.nextDouble() * Math.PI * 2;
            double s = 0.08 + random.nextDouble() * 0.15;
            f.tiltX = Math.cos(t) * s;
            f.tiltZ = Math.sin(t) * s;
        }
        f.twist = 0.5 + random.nextDouble() * 1.1;
        f.twistPeriod = 14 + random.nextDouble() * 18;
        f.phase = random.nextDouble() * Math.PI * 2;
        f.veins = 9 + random.nextInt(6);
        f.veinPhase = random.nextDouble() * Math.PI * 2;
        f.cx = site.x;
        f.cz = site.z;
        f.floor = site.floor;
        if (!flat(site.x + 0.5, site.z + 0.5, f.trunkRadius + 1.5, site.floor, 1)) {
            return null;
        }
        if (headroom(site.x + 0.5, site.z + 0.5, f.leafRadius * 0.8, site.floor, need) < f.height + 2) {
            return null;
        }
        int reach = (int) Math.ceil(f.leafRadius * 1.2 + f.twist + 2);
        f.x0 = site.x - reach;
        f.x1 = site.x + reach;
        f.z0 = site.z - reach;
        f.z1 = site.z + reach;
        double tilt = (Math.abs(f.tiltX) + Math.abs(f.tiltZ)) * reach;
        f.d0 = site.floor - f.height - (int) Math.ceil(f.dome + tilt) - 3;
        f.d1 = site.floor - 1;
        int foot = (int) Math.ceil(f.trunkRadius + 2.5);
        f.footprint(site.x - foot, site.z - foot, site.x + foot, site.z + foot);
        f.tx = site.x;
        f.tz = site.z;
        f.spread = f.leafRadius;
        return f;
    }

    // ---------------------------------------------------------------- jungle trees

    /**
     * A tall jungle tree 20–50 high: a trunk of 1 (or 2×2 for the tall ones) with buttress roots, two or three side
     * branches with their own clumps of leaves, a broad crown, vines hanging from the leaves. At the rim of the hole the
     * trees lean out over the void.
     */
    public static final class JungleTree extends Plant {
        int cx;
        int cz;
        int floor;
        int height;
        boolean wide;
        double leanX;
        double leanZ;
        double crown;
        long salt;
        /** Clumps of leaves: x, z, h (centre), radius; branches from the trunk to each side clump. */
        double[][] clumps;

        JungleTree(boolean rim) {
            super(rim ? Kind.RIM_TREE : Kind.JUNGLE_TREE);
            canopy = true;
        }

        @Override
        int groundRows() {
            return Math.max(4, height / 2);
        }

        @Override
        public int[] spot() {
            return new int[] {cx, floor - 1, cz};
        }

        private double axisX(double h) {
            return cx + (wide ? 1.0 : 0.5) + leanX * h;
        }

        private double axisZ(double h) {
            return cz + (wide ? 1.0 : 0.5) + leanZ * h;
        }

        private boolean trunk(int x, int h, int z) {
            if (h < 1 || h > height) {
                return false;
            }
            double dx = x + 0.5 - axisX(h);
            double dz = z + 0.5 - axisZ(h);
            double r = wide ? 1.05 : (leanX != 0 || leanZ != 0 ? 0.75 : 0.55);
            return dx * dx + dz * dz <= r * r;
        }

        private boolean root(int x, int h, int z) {
            if (!wide || h < 1 || h > 4) {
                return false;
            }
            double dx = x + 0.5 - axisX(0);
            double dz = z + 0.5 - axisZ(0);
            double dist = Math.sqrt(dx * dx + dz * dz);
            double angle = Math.atan2(dz, dx) + salt % 7;
            double fin = Math.abs(Math.IEEEremainder(angle, Math.PI / 2)) * dist;
            return dist > 1.0 && dist < 1.0 + (5 - h) * 0.9 && fin < 0.6;
        }

        private boolean branch(int x, int h, int z) {
            for (double[] c : clumps) {
                double from = c[2] - 2;
                if (h < from - 0.5 || h > c[2] + 0.5) {
                    continue;
                }
                // A straight branch from the trunk at h - 2 up to the clump.
                double sx = c[0] - axisX(from);
                double sz = c[1] - axisZ(from);
                double len = Math.sqrt(sx * sx + sz * sz);
                double px = x + 0.5 - axisX(from);
                double pz = z + 0.5 - axisZ(from);
                double u = len == 0 ? 0 : (px * sx + pz * sz) / (len * len);
                if (u < 0 || u > 1) {
                    continue;
                }
                double ex = px - u * sx;
                double ez = pz - u * sz;
                double wantH = from + u * 2;
                if (ex * ex + ez * ez < 0.36 && Math.abs(h - wantH) < 0.75) {
                    return true;
                }
            }
            return false;
        }

        boolean leaf(int x, int h, int z) {
            double ragged = hash(salt, x, h, z);
            for (double[] c : clumps) {
                double dx = (x + 0.5 - c[0]) / c[3];
                double dz = (z + 0.5 - c[1]) / c[3];
                double dh = (h - c[2]) / (c[3] * 0.45);
                double e = dx * dx + dz * dz + dh * dh;
                if (e <= 1.0 && !(e > 0.75 && ragged < 0.35) && h >= c[2] - c[3] * 0.25) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public Part at(int x, int d, int z) {
            int h = floor - d;
            if (trunk(x, h, z)) {
                return hash(salt + 1, x, d, z) < 0.08 ? Part.MOSS_BLOCK : Part.LOG_JUNGLE;
            }
            if (root(x, h, z) || branch(x, h, z)) {
                return Part.WOOD_JUNGLE;
            }
            if (leaf(x, h, z)) {
                return Part.LEAVES_JUNGLE;
            }
            // Vines hang from the leaves, 2–9 blocks.
            if (h > 3 && hash(salt + 2, x, 0, z) < 0.3) {
                int length = 2 + (int) (hash(salt + 3, x, 1, z) * 8);
                int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                Part[] faces = {Part.VINE_E, Part.VINE_W, Part.VINE_S, Part.VINE_N};
                for (int i = 0; i < 4; i++) {
                    for (int k = 0; k <= length; k++) {
                        if (leaf(x, h + k, z) || trunk(x, h + k, z)) {
                            break;
                        }
                        if (leaf(x + dirs[i][0], h + k, z + dirs[i][1])) {
                            return faces[i];
                        }
                    }
                }
            }
            return Part.NONE;
        }
    }

    private Plant jungleTree(SplittableRandom random, boolean rim) {
        Site site = rim
                ? site(random, (FunnelTerrain.HOLE - 10) * scale, (FunnelTerrain.HOLE + 45) * scale)
                : site(random, (FunnelTerrain.HOLE + 20) * scale, (FunnelTerrain.BOWL - 10) * scale);
        if (site == null || inClearing(site.x, site.z)) {
            return null;
        }
        if (!rim && groveness(site.x, site.z) > 0.25 + random.nextDouble() * 0.2) {
            return null;
        }
        JungleTree f = new JungleTree(rim);
        f.salt = random.nextLong();
        f.cx = site.x;
        f.cz = site.z;
        f.floor = site.floor;
        if (rim) {
            // Lean towards the hole: the tree must stand within a few blocks of the edge.
            double[] in = inward(site.x, site.z);
            int toEdge = 0;
            while (toEdge < 14) {
                int px = (int) Math.floor(site.x + 0.5 + in[0] * (toEdge + 1));
                int pz = (int) Math.floor(site.z + 0.5 + in[1] * (toEdge + 1));
                FunnelTerrain.Column c = funnel.column(px, pz);
                if (c.floor() < 0 || c.floor() > site.floor + 2) {
                    break;
                }
                toEdge++;
            }
            if (toEdge >= 14) {
                return null;
            }
            double lean = 0.35 + random.nextDouble() * 0.45;
            f.leanX = in[0] * lean;
            f.leanZ = in[1] * lean;
            f.height = 14 + random.nextInt(14);
        } else {
            f.wide = random.nextDouble() < 0.4;
            f.height = f.wide ? 30 + random.nextInt(21) : 20 + random.nextInt(14);
        }
        f.crown = f.wide ? 5 + random.nextDouble() * 3 : 3.5 + random.nextDouble() * 2;
        int need = f.height + (int) Math.ceil(f.crown * 0.5) + 3;
        if (site.headroom < need) {
            f.height = site.headroom - (int) Math.ceil(f.crown * 0.5) - 3;
            if (f.height < (rim ? 10 : 18)) {
                return null;
            }
            if (f.height < 30) {
                f.wide = false;
            }
        }
        if (!flat(site.x + (f.wide ? 1.0 : 0.5), site.z + (f.wide ? 1.0 : 0.5), f.wide ? 2.5 : 1.0, site.floor, 1)) {
            return null;
        }
        int sides = rim ? 1 : 2 + random.nextInt(2);
        f.clumps = new double[sides + 1][];
        f.clumps[0] = new double[] {f.axisX(f.height), f.axisZ(f.height), f.height, f.crown};
        for (int i = 1; i <= sides; i++) {
            double t = random.nextDouble() * Math.PI * 2;
            double h = f.height * (0.55 + random.nextDouble() * 0.3);
            double out = f.crown * (0.7 + random.nextDouble() * 0.4);
            f.clumps[i] = new double[] {f.axisX(h) + Math.cos(t) * out, f.axisZ(h) + Math.sin(t) * out, Math.round(h),
                    f.crown * (0.5 + random.nextDouble() * 0.25)};
        }
        double minX = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double minZ = Double.MAX_VALUE;
        double maxZ = -Double.MAX_VALUE;
        for (double[] c : f.clumps) {
            minX = Math.min(minX, c[0] - c[3]);
            maxX = Math.max(maxX, c[0] + c[3]);
            minZ = Math.min(minZ, c[1] - c[3]);
            maxZ = Math.max(maxZ, c[1] + c[3]);
        }
        minX = Math.min(minX, site.x - 4);
        maxX = Math.max(maxX, site.x + 5);
        minZ = Math.min(minZ, site.z - 4);
        maxZ = Math.max(maxZ, site.z + 5);
        if (!rim && headroom(f.clumps[0][0], f.clumps[0][1], f.crown * 0.7, site.floor, need) < f.height + 2) {
            return null;
        }
        f.x0 = (int) Math.floor(minX) - 1;
        f.x1 = (int) Math.ceil(maxX) + 1;
        f.z0 = (int) Math.floor(minZ) - 1;
        f.z1 = (int) Math.ceil(maxZ) + 1;
        f.d0 = site.floor - f.height - (int) Math.ceil(f.crown * 0.5) - 2;
        f.d1 = site.floor - 1;
        int foot = f.wide ? 5 : 1;
        f.footprint(site.x - foot, site.z - foot, site.x + foot + (f.wide ? 1 : 0), site.z + foot + (f.wide ? 1 : 0));
        f.tx = f.clumps[0][0];
        f.tz = f.clumps[0][1];
        f.spread = f.crown;
        return f;
    }

    /** Unit vector from a block towards the centre of the hole. */
    private double[] inward(int x, int z) {
        double a = frame.angle(x, z);
        double r = frame.radius(x, z);
        int ox = frame.blockX(a, r - 10);
        int oz = frame.blockZ(a, r - 10);
        double dx = ox - x;
        double dz = oz - z;
        double len = Math.max(1e-6, Math.sqrt(dx * dx + dz * dz));
        return new double[] {dx / len, dz / len};
    }

    // ---------------------------------------------------------------- undergrowth

    /** A bush of the undergrowth: a stub of jungle log under a blob of leaves 2–3 high. */
    public static final class Shrub extends Plant {
        int cx;
        int cz;
        int floor;
        double radius;
        boolean azalea;
        long salt;

        Shrub() {
            super(Kind.SHRUB);
        }

        @Override
        public int[] spot() {
            return new int[] {cx, floor - 1, cz};
        }

        @Override
        public Part at(int x, int d, int z) {
            int h = floor - d;
            int dx = x - cx;
            int dz = z - cz;
            if (dx == 0 && dz == 0 && h == 1) {
                return Part.LOG_JUNGLE;
            }
            double e = (dx * dx + dz * dz) / (radius * radius) + (h - 1.6) * (h - 1.6) / 1.8;
            if (h >= 1 && e <= 1.0 && !(e > 0.6 && hash(salt, x, d, z) < 0.4)) {
                return azalea ? Part.LEAVES_AZALEA : Part.LEAVES_JUNGLE;
            }
            return Part.NONE;
        }
    }

    private Plant shrub(SplittableRandom random) {
        Site site = site(random, (FunnelTerrain.HOLE + 6) * scale, (FunnelTerrain.BOWL - 5) * scale);
        if (site == null || site.headroom < 5) {
            return null;
        }
        Shrub f = new Shrub();
        f.salt = random.nextLong();
        f.cx = site.x;
        f.cz = site.z;
        f.floor = site.floor;
        f.radius = 1.4 + random.nextDouble() * 1.4;
        f.azalea = random.nextDouble() < 0.25;
        if (!flat(site.x + 0.5, site.z + 0.5, 0.5, site.floor, 0)) {
            return null;
        }
        int reach = (int) Math.ceil(f.radius);
        f.x0 = site.x - reach;
        f.x1 = site.x + reach;
        f.z0 = site.z - reach;
        f.z1 = site.z + reach;
        f.d0 = site.floor - 4;
        f.d1 = site.floor - 1;
        f.footprint(site.x, site.z, site.x, site.z);
        return f;
    }

    // ---------------------------------------------------------------- fallen trunks

    /** A fallen trunk lying on the floor, 8–20 long, mossy on top, some hollow. */
    public static final class FallenTrunk extends Plant {
        double ax;
        double az;
        double bx;
        double bz;
        int floor;
        double radius;
        boolean alongX;
        long salt;

        FallenTrunk() {
            super(Kind.FALLEN_TRUNK);
        }

        @Override
        public int[] spot() {
            return new int[] {(int) Math.floor((ax + bx) / 2), floor - 1, (int) Math.floor((az + bz) / 2)};
        }

        @Override
        public Part at(int x, int d, int z) {
            double sx = bx - ax;
            double sz = bz - az;
            double len2 = sx * sx + sz * sz;
            double px = x + 0.5 - ax;
            double pz = z + 0.5 - az;
            double u = (px * sx + pz * sz) / len2;
            if (u < 0 || u > 1) {
                return Part.NONE;
            }
            double ex = px - u * sx;
            double ez = pz - u * sz;
            double side = Math.sqrt(ex * ex + ez * ez);
            double h = floor - d - 0.5 - radius;
            double e = side * side + h * h;
            if (e <= radius * radius) {
                if (radius >= 1.4 && e < (radius - 1) * (radius - 1) && u > 0.08 && u < 0.92) {
                    return Part.AIR;
                }
                return alongX ? Part.LOG_X : Part.LOG_Z;
            }
            if (h > 0 && h <= radius + 1 && side * side + (h - 1) * (h - 1) <= radius * radius && hash(salt, x, d, z) < 0.6) {
                return Part.MOSS_CARPET;
            }
            return Part.NONE;
        }
    }

    private Plant fallen(SplittableRandom random) {
        Site site = site(random, (FunnelTerrain.HOLE + 10) * scale, (FunnelTerrain.BOWL - 10) * scale);
        if (site == null || site.headroom < 6) {
            return null;
        }
        FallenTrunk f = new FallenTrunk();
        f.salt = random.nextLong();
        f.floor = site.floor;
        f.radius = random.nextDouble() < 0.5 ? 0.8 : 1.6;
        double t = random.nextDouble() * Math.PI * 2;
        double length = 8 + random.nextDouble() * 12;
        f.ax = site.x + 0.5;
        f.az = site.z + 0.5;
        f.bx = f.ax + Math.cos(t) * length;
        f.bz = f.az + Math.sin(t) * length;
        f.alongX = Math.abs(Math.cos(t)) > Math.abs(Math.sin(t));
        for (double u = 0; u <= 1.0; u += 1.0 / length) {
            if (!flat(f.ax + (f.bx - f.ax) * u, f.az + (f.bz - f.az) * u, f.radius, site.floor, 0)) {
                return null;
            }
        }
        int reach = (int) Math.ceil(f.radius) + 1;
        f.x0 = (int) Math.floor(Math.min(f.ax, f.bx)) - reach;
        f.x1 = (int) Math.ceil(Math.max(f.ax, f.bx)) + reach;
        f.z0 = (int) Math.floor(Math.min(f.az, f.bz)) - reach;
        f.z1 = (int) Math.ceil(Math.max(f.az, f.bz)) + reach;
        f.d0 = site.floor - (int) Math.ceil(2 * f.radius) - 2;
        f.d1 = site.floor - 1;
        f.footprint(f.x0, f.z0, f.x1, f.z1);
        return f;
    }

    // ---------------------------------------------------------------- Inbyo dens

    /**
     * The home of an Inbyo on a plateau: a disc of trampled rooted dirt, a ring of broken branches round it, twigs and
     * a bed of hay in the middle. The creature spawner brings an Inbyo back to its den.
     */
    public static final class Den extends Plant {
        double cx;
        double cz;
        int floor;
        double radius;
        long salt;

        Den() {
            super(Kind.INBYO_DEN);
        }

        @Override
        public int[] spot() {
            return new int[] {(int) Math.floor(cx), floor - 1, (int) Math.floor(cz)};
        }

        @Override
        public Part at(int x, int d, int z) {
            double dist = Math.hypot(x + 0.5 - cx, z + 0.5 - cz);
            if (d == floor && dist <= radius && hash(salt, x, d, z) < 0.7) {
                return Part.ROOTED_DIRT;
            }
            if (d != floor - 1) {
                return Part.NONE;
            }
            if (Math.abs(dist - radius - 0.5) <= 0.5 && hash(salt + 1, x, d, z) < 0.5) {
                double t = Math.atan2(z + 0.5 - cz, x + 0.5 - cx);
                // Branches lie along the ring.
                return Math.abs(Math.sin(t)) > Math.abs(Math.cos(t)) ? Part.LOG_X : Part.LOG_Z;
            }
            if (dist < 1.6) {
                return Part.HAY;
            }
            if (dist < radius && hash(salt + 2, x, d, z) < 0.15) {
                return Part.TWIGS;
            }
            return Part.NONE;
        }
    }

    private Plant den(SplittableRandom random) {
        Site site = site(random, (FunnelTerrain.HOLE + 20) * scale, (FunnelTerrain.BOWL - 15) * scale);
        if (site == null || site.headroom < 6) {
            return null;
        }
        Den f = new Den();
        f.salt = random.nextLong();
        f.floor = site.floor;
        f.radius = 3.5 + random.nextDouble() * 1.5;
        f.cx = site.x + 0.5;
        f.cz = site.z + 0.5;
        if (!flat(f.cx, f.cz, f.radius + 1, site.floor, 0) || headroom(f.cx, f.cz, f.radius + 1, site.floor, 4) < 4) {
            return null;
        }
        int reach = (int) Math.ceil(f.radius) + 2;
        f.x0 = site.x - reach;
        f.x1 = site.x + reach;
        f.z0 = site.z - reach;
        f.z1 = site.z + reach;
        f.d0 = site.floor - 1;
        f.d1 = site.floor;
        f.footprint(f.x0, f.z0, f.x1, f.z1);
        return f;
    }

    // ---------------------------------------------------------------- hollow trunks

    /**
     * A dead trunk standing on a plateau, hollow inside: a ring of jungle logs 5–6 across with a ragged top, a gap at
     * the foot to crawl in, moss on the floor and a pot of relics in the middle.
     */
    public static final class HollowTrunk extends Plant {
        int cx;
        int cz;
        int floor;
        int height;
        double radius;
        double door;
        long salt;

        HollowTrunk() {
            super(Kind.HOLLOW_TRUNK);
        }

        @Override
        public int[] spot() {
            return new int[] {cx + (int) Math.round(Math.cos(door) * (radius + 1.5)), floor - 1, cz + (int) Math.round(Math.sin(door) * (radius + 1.5))};
        }

        @Override
        public int[] relic() {
            return new int[] {cx, floor - 1, cz};
        }

        @Override
        public Part at(int x, int d, int z) {
            double dx = x - cx;
            double dz = z - cz;
            double dist = Math.sqrt(dx * dx + dz * dz);
            int h = floor - d;
            if (h < 1 || dist > radius + 0.5) {
                return h == 0 && dist <= radius - 0.5 ? Part.ROOTED_DIRT : Part.NONE;
            }
            if (dist > radius - 0.9) {
                // The wall: ragged at the top, open at the foot towards the door.
                int top = height - (int) (hash(salt, x, 0, z) * 3);
                if (h > top) {
                    return Part.NONE;
                }
                if (h <= 2 && Math.abs(RoutePiece.wrap(Math.atan2(dz, dx) - door)) * radius < 1.1) {
                    return Part.AIR;
                }
                return hash(salt + 1, x, d, z) < 0.15 ? Part.MOSS_BLOCK : Part.LOG_JUNGLE;
            }
            if (h == 1 && x == cx && z == cz) {
                return Part.POT;
            }
            if (h == 1) {
                return hash(salt + 2, x, d, z) < 0.5 ? Part.MOSS_CARPET : Part.AIR;
            }
            return h <= height - 2 ? Part.AIR : Part.NONE;
        }
    }

    private Plant hollow(SplittableRandom random) {
        Site site = site(random, (FunnelTerrain.HOLE + 15) * scale, (FunnelTerrain.BOWL - 10) * scale);
        if (site == null || site.headroom < 14) {
            return null;
        }
        HollowTrunk f = new HollowTrunk();
        f.salt = random.nextLong();
        f.cx = site.x;
        f.cz = site.z;
        f.floor = site.floor;
        f.radius = 2.4 + random.nextDouble() * 0.7;
        f.height = 6 + random.nextInt(6);
        f.door = random.nextDouble() * Math.PI * 2;
        if (!flat(f.cx + 0.5, f.cz + 0.5, f.radius + 2, site.floor, 0)) {
            return null;
        }
        int reach = (int) Math.ceil(f.radius) + 1;
        f.x0 = site.x - reach;
        f.x1 = site.x + reach;
        f.z0 = site.z - reach;
        f.z1 = site.z + reach;
        f.d0 = site.floor - f.height;
        f.d1 = site.floor;
        f.footprint(f.x0, f.z0, f.x1, f.z1);
        return f;
    }

    /** Every pot of relics of layer 2 {x, d, z}: the hollow trunks of the plateaus and the caches in the clumps (the
     * trees of the inverted forest are among the features). */
    public List<int[]> relics() {
        List<int[]> list = new ArrayList<>();
        for (Feature f : features) {
            if (f.relic() != null) {
                list.add(f.relic());
            }
        }
        return list;
    }

    /** Dens of the Inbyos: feet on the hay (x, d, z). */
    public List<int[]> dens() {
        List<int[]> out = new ArrayList<>();
        for (Feature f : features) {
            if (f instanceof Den den) {
                out.add(den.spot());
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- brooks

    /**
     * A still brook winding across a plateau: a channel 2 wide and 2 deep, every source held by rock, an earth bank
     * or other water on its four sides and below, so nothing flows; ferns cleared above it.
     */
    public static final class Brook extends Plant {
        int level;
        /** Water cells (x, z packed). */
        java.util.Set<Long> water;
        java.util.Set<Long> banks;
        java.util.Map<Long, Integer> bankBottom;
        java.util.Map<Long, Integer> groundOf;
        long salt;

        Brook() {
            super(Kind.BROOK);
        }

        static long cell(int x, int z) {
            return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
        }

        @Override
        public int[] spot() {
            long first = water.iterator().next();
            return new int[] {(int) (first >> 32), level - 1, (int) first};
        }

        /** Whether (x, d, z) is a source of the brook. */
        public boolean wet(int x, int d, int z) {
            return (d == level || d == level + 1) && water.contains(cell(x, z));
        }

        @Override
        public Part at(int x, int d, int z) {
            long k = cell(x, z);
            if (water.contains(k)) {
                if (d == level) {
                    return Part.WATER;
                }
                if (d == level + 1) {
                    return hash(salt + 1, x, d, z) < 0.3 ? Part.SEAGRASS : Part.WATER;
                }
                if (d == level + 2) {
                    return Part.DIRT;
                }
                if (d == level - 1 && hash(salt, x, level, z) < 0.05) {
                    return Part.LILY_PAD;
                }
                if (d < level && d >= groundOf.get(k) - 2) {
                    return Part.AIR;
                }
                return Part.NONE;
            }
            if (banks.contains(k)) {
                int bottom = bankBottom.get(k);
                if (d == level) {
                    return Part.GRASS_BLOCK;
                }
                if (d > level && d <= bottom) {
                    return Part.DIRT;
                }
            }
            return Part.NONE;
        }
    }

    private Plant brook(SplittableRandom random) {
        Site site = site(random, (FunnelTerrain.HOLE + 40) * scale, (FunnelTerrain.BOWL - 20) * scale);
        if (site == null || site.headroom < 8 || !site.column.broad()) {
            return null;
        }
        Brook f = new Brook();
        f.salt = random.nextLong();
        f.level = site.floor;
        f.water = new java.util.LinkedHashSet<>();
        f.groundOf = new HashMap<>();
        int tier = site.column.tier();
        double a = site.a;
        double r = site.r;
        double heading = random.nextBoolean() ? 1 : -1;
        double wiggle = random.nextDouble() * Math.PI * 2;
        int steps = 30 + random.nextInt(50);
        for (int i = 0; i < steps; i++) {
            double dr = 1.2 * Math.sin(i / 7.0 + wiggle);
            r += dr * 0.6;
            a += heading * 1.0 / r;
            for (int w = 0; w < 2; w++) {
                int x = frame.blockX(a, r + w);
                int z = frame.blockZ(a, r + w);
                for (int[] o : new int[][] {{0, 0}, {1, 0}, {0, 1}}) {
                    int cx = x + o[0];
                    int cz = z + o[1];
                    FunnelTerrain.Column c = funnel.column(cx, cz);
                    if (c.tier() != tier || c.floor() < f.level - 2 || c.floor() > f.level + 1 || !c.rock(f.level + 2)) {
                        if (i < 8) {
                            return null;
                        }
                        i = steps;
                        break;
                    }
                    f.water.add(Brook.cell(cx, cz));
                    f.groundOf.put(Brook.cell(cx, cz), c.floor());
                }
            }
        }
        if (f.water.size() < 40) {
            return null;
        }
        // Banks: the ring around the water, raised to the water level where the ground is lower; the brook must stay
        // well away from the edge of its plateau.
        f.banks = new java.util.HashSet<>();
        f.bankBottom = new HashMap<>();
        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxZ = Integer.MIN_VALUE;
        int top = f.level;
        for (long k : f.water) {
            int x = (int) (k >> 32);
            int z = (int) k;
            top = Math.min(top, f.groundOf.get(k));
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    FunnelTerrain.Column c = funnel.column(x + dx, z + dz);
                    if (c.tier() != tier || c.floor() > f.level + 2) {
                        return null;
                    }
                    long n = Brook.cell(x + dx, z + dz);
                    if (Math.abs(dx) + Math.abs(dz) == 1 && !f.water.contains(n) && !f.banks.contains(n)) {
                        if (!c.rock(f.level) || !c.rock(f.level + 1)) {
                            f.banks.add(n);
                            int bottom = f.level + 1;
                            while (bottom + 1 < FunnelTerrain.END && !c.rock(bottom + 1)) {
                                bottom++;
                            }
                            f.bankBottom.put(n, bottom);
                        }
                    }
                }
            }
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minZ = Math.min(minZ, z);
            maxZ = Math.max(maxZ, z);
        }
        f.x0 = minX - 1;
        f.x1 = maxX + 1;
        f.z0 = minZ - 1;
        f.z1 = maxZ + 1;
        f.d0 = top - 2;
        f.d1 = f.level + 3;
        f.footprint(f.x0, f.z0, f.x1, f.z1);
        return f;
    }

    /** Every still source of the brooks: for the still-water test. */
    public List<Brook> brooks() {
        List<Brook> list = new ArrayList<>();
        for (Feature f : features) {
            if (f instanceof Brook b) {
                list.add(b);
            }
        }
        return list;
    }

    // ---------------------------------------------------------------- roots down the hole

    /**
     * A curtain of roots down the wall of the hole under the rim: strands of mangrove roots against the rock, hanging
     * roots and vines, 6–30 long.
     */
    public static final class RootCurtain extends Plant {
        FunnelTerrain funnel;
        int top;
        int length;
        int cx;
        int cz;
        long salt;

        RootCurtain() {
            super(Kind.ROOT_CURTAIN);
        }

        @Override
        public int[] spot() {
            return new int[] {cx, top, cz};
        }

        @Override
        public Part at(int x, int d, int z) {
            FunnelTerrain.Column c = funnel.column(x, z);
            if (c.rock(d)) {
                return Part.NONE;
            }
            boolean wall = funnel.solid(x + 1, d, z) || funnel.solid(x - 1, d, z) || funnel.solid(x, d, z + 1) || funnel.solid(x, d, z - 1);
            boolean under = c.rock(d - 1);
            if (!wall && !under) {
                return Part.NONE;
            }
            double strand = hash(salt, x, 0, z);
            int own = top + (int) ((length) * (0.4 + 0.6 * hash(salt + 1, x, 1, z)));
            if (d > own || d < top) {
                return Part.NONE;
            }
            if (strand < 0.35) {
                return Part.TWIGS;
            }
            if (strand < 0.55) {
                return under ? Part.HANGING_ROOTS : Part.TWIGS;
            }
            return Part.NONE;
        }
    }

    private Plant roots(SplittableRandom random) {
        double a = -Math.PI + random.nextDouble() * Math.PI * 2;
        // Find the rim of the hole along this direction: the first column with a floor, from the hole outwards.
        int x = 0;
        int z = 0;
        FunnelTerrain.Column c = null;
        for (double r = (FunnelTerrain.HOLE - 30) * scale; r < (FunnelTerrain.HOLE + 40) * scale; r += 1) {
            x = frame.blockX(a, r);
            z = frame.blockZ(a, r);
            c = funnel.column(x, z);
            if (c.floor() > 0) {
                break;
            }
        }
        if (c == null || c.floor() < 0) {
            return null;
        }
        RootCurtain f = new RootCurtain();
        f.funnel = funnel;
        f.salt = random.nextLong();
        f.top = c.floor() + 1;
        f.length = 6 + random.nextInt(25);
        f.cx = x;
        f.cz = z;
        int w = 3 + random.nextInt(5);
        f.x0 = x - w;
        f.x1 = x + w;
        f.z0 = z - w;
        f.z1 = z + w;
        f.d0 = f.top;
        f.d1 = f.top + f.length;
        f.footprint(f.x0, f.z0, f.x1, f.z1);
        return f;
    }
}
