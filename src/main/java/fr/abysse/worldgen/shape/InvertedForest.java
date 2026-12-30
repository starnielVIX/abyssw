package fr.abysse.worldgen.shape;

import fr.abysse.worldgen.shape.EdgeDecor.Feature;
import fr.abysse.worldgen.shape.EdgeDecor.Kind;
import fr.abysse.worldgen.shape.EdgeDecor.Part;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * The inverted forest under the plateaus of layer 2 ({@link FunnelTerrain}): hundreds of trees hanging from the ceiling
 * of the cavern, trunks 30–150 long and 3–8 thick, each ending in a round clump of foliage 8–20 across whose top is a
 * walkable mossy floor. Four chains of clumps (one per main way, each in its quarter of the circle) step down from
 * under the plateaus towards the Seekers' Camp, joined by zigzag plank walkways with rope rails, jumps of 2–4 blocks
 * downwards and fixed ropes, never the same means twice in a row. Pure Java, planned once per world; the features draw
 * like those of {@link EdgeDecor}.
 */
public final class InvertedForest {
    /** Ways through the inverted forest, one per quarter. */
    public static final int CHAINS = 4;
    /** Depth the chains stop at, above the camp. */
    public static final int CHAIN_BOTTOM = 2385;
    /** Decorative hanging trees per world (scaled). */
    public static final int TREES = 360;
    /** Longest trunk; deeper clumps hang on chains under it. */
    public static final int MAX_TRUNK = 150;
    /** Longest jump between two clumps, edge to edge. */
    public static final int MAX_JUMP = 4;

    /** How two consecutive clumps of a chain are joined. */
    public enum Means { JUMP, WALKWAY, ROPE }

    /**
     * One clump of a chain: where the feet stand on its top, how it was reached from the one before, and the walkway
     * or rope that leads there (null for a jump or the first clump).
     */
    public record Node(int x, int d, int z, Means from, HangingTree tree, Feature link) {
    }

    private final FunnelTerrain funnel;
    /** The Seekers' Camp and its trunks: no tree of the forest comes near them. */
    private final SeekersCamp camp;
    private final Frame frame;
    private final double scale;
    private final List<HangingTree> trees = new ArrayList<>();
    private final List<Feature> links = new ArrayList<>();
    private final List<List<Node>> chains = new ArrayList<>();

    InvertedForest(long abyssSeed, FunnelTerrain funnel, SeekersCamp camp) {
        this.funnel = funnel;
        this.camp = camp;
        this.frame = funnel.frame();
        this.scale = funnel.scale();
        long base = AbyssNoise.mix(abyssSeed ^ 0x494E564552544544L);
        for (int k = 0; k < CHAINS; k++) {
            chains.add(chain(new SplittableRandom(AbyssNoise.mix(base + k)), k));
        }
        decorative(new SplittableRandom(AbyssNoise.mix(base + 99)));
    }

    /** Trees first, then the walkways and ropes (written over the foliage they pass through). */
    public List<Feature> features() {
        List<Feature> all = new ArrayList<>(trees);
        all.addAll(links);
        return all;
    }

    public List<HangingTree> trees() {
        return trees;
    }

    /** The chains of clumps, one per quarter, from the top down. */
    public List<List<Node>> chains() {
        return chains;
    }

    /** Middle angle of the quarter of chain k (the quarters of the routes below, see {@link RoutePlanner#j3}). */
    public static double quarter(int k) {
        return -Math.PI + (k + 0.5) * Math.PI * 2 / CHAINS;
    }

    static double hash(long salt, int x, int d, int z) {
        return FunnelDecor.hash(salt, x, d, z);
    }

    // ---------------------------------------------------------------- hanging trees

    /**
     * A tree hanging from the ceiling: roots spread over the rock, a gnarled trunk (dark oak and spruce bark, moss) that
     * may lean a little, and at its end a round clump: a flat mossy top one can walk on around the trunk, a bowl of
     * foliage under it with roots and glowing specks. Clumps deeper than a trunk can reach hang on iron chains.
     */
    public static final class HangingTree extends Feature {
        /** Where the trunk meets the ceiling (x, z, first air row). */
        double topX;
        double topZ;
        int ceiling;
        /** Middle of the top of the clump: the top row is rock-like moss at {@link #top}. */
        double cx;
        double cz;
        int top;
        double clump;
        double trunk;
        /** Row where the wooden trunk ends and the chains begin (deep clumps), else {@link #top}. */
        int woodEnd;
        long salt;

        HangingTree() {
            super(Kind.HANGING_TREE);
        }

        public double radius() {
            return clump;
        }

        public double trunkRadius() {
            return trunk;
        }

        /** Top row of the clump (feet stand one row above). */
        public int top() {
            return top;
        }

        public double centreX() {
            return cx;
        }

        public double centreZ() {
            return cz;
        }

        @Override
        public int[] spot() {
            return new int[] {(int) Math.floor(cx + clump - 1.5), top - 1, (int) Math.floor(cz)};
        }

        /** Axis of the trunk at row d. */
        private double[] axis(int d) {
            double t = Math.max(0, Math.min(1, (d - ceiling) / (double) Math.max(1, top - ceiling)));
            double wob = Math.sin(d / 9.0 + salt % 13) * 0.6 * t * (1 - t) * 4;
            return new double[] {topX + (cx - topX) * t + wob, topZ + (cz - topZ) * t};
        }

        /** Whether the block is wood or chain of this tree's trunk (used for spacing). */
        boolean trunkAt(int x, int d, int z) {
            if (d < ceiling - 1 || d > top) {
                return false;
            }
            double[] a = axis(d);
            double dx = x + 0.5 - a[0];
            double dz = z + 0.5 - a[1];
            return dx * dx + dz * dz <= radiusAt(d) * radiusAt(d);
        }

        private double radiusAt(int d) {
            double r = trunk * (1.0 + 0.12 * Math.sin(d / 5.0 + salt % 7));
            int fromTop = d - ceiling;
            if (fromTop < 6) {
                r += (6 - fromTop) * 0.5;
            }
            return r;
        }

        /** Radius of the rim of the clump towards an angle (a slightly lobed circle). */
        public double edge(double angle) {
            return clump * (1.0 + 0.06 * Math.sin(3 * angle + salt % 11) + 0.03 * Math.sin(7 * angle + salt % 5));
        }

        /** Whether the clump top at (x, z) is a block one stands on: well inside the rim and outside the trunk. */
        public boolean floorAt(int x, int z) {
            double dx = x + 0.5 - cx;
            double dz = z + 0.5 - cz;
            return Math.sqrt(dx * dx + dz * dz) <= edge(Math.atan2(dz, dx)) - 0.8 && !trunkAt(x, top - 1, z);
        }

        @Override
        public Part at(int x, int d, int z) {
            double dx = x + 0.5 - cx;
            double dz = z + 0.5 - cz;
            double dist = Math.sqrt(dx * dx + dz * dz);
            double angle = Math.atan2(dz, dx);
            double edge = edge(angle);
            // The clump: a flat top at row top, a bowl of foliage under it.
            if (d >= top && d <= top + clump * 0.75) {
                double depth = (d - top) / (clump * 0.75);
                double rad = edge * Math.sqrt(Math.max(0, 1 - depth * depth));
                if (dist <= rad) {
                    if (d == top) {
                        return hash(salt, x, d, z) < 0.12 ? Part.ROOTED_DIRT : Part.MOSS_BLOCK;
                    }
                    if (dist > rad - 1.3) {
                        double roll = hash(salt + 1, x, d, z);
                        if (roll < 0.04 && d > top + 2) {
                            return Part.SHROOMLIGHT;
                        }
                        return roll < 0.55 ? Part.LEAVES_DARK_OAK : roll < 0.8 ? Part.LEAVES_AZALEA : Part.MOSS_BLOCK;
                    }
                    return Part.DIRT;
                }
                // Roots and vines hanging under the bowl.
                if (dist <= edge * 0.8 && d > top + 1 && hash(salt + 2, x, 0, z) < 0.18) {
                    int length = 2 + (int) (hash(salt + 3, x, 1, z) * 9);
                    double bottom = top + clump * 0.75 * Math.sqrt(Math.max(0, 1 - (dist / edge) * (dist / edge)));
                    if (d > bottom && d <= bottom + length) {
                        return Part.HANGING_ROOTS;
                    }
                }
            }
            if (d > top + clump * 0.75 && d <= top + clump * 0.75 + 11 && dist <= edge * 0.8 && hash(salt + 2, x, 0, z) < 0.18) {
                int length = 2 + (int) (hash(salt + 3, x, 1, z) * 9);
                double bottom = top + clump * 0.75 * Math.sqrt(Math.max(0, 1 - (dist / edge) * (dist / edge)));
                if (d > bottom && d <= bottom + length) {
                    return Part.HANGING_ROOTS;
                }
            }
            // On the top: moss carpet and ferns around the trunk, glowing bushes now and then.
            if (d == top - 1 && dist <= edge - 0.5 && !trunkAt(x, d, z)) {
                double roll = hash(salt + 4, x, d, z);
                return roll < 0.25 ? Part.MOSS_CARPET : roll < 0.33 ? Part.FERN : roll < 0.345 ? Part.FIREFLY_BUSH : Part.NONE;
            }
            if (trunkAt(x, d, z)) {
                if (d >= woodEnd) {
                    return d < top ? Part.CHAIN : Part.NONE;
                }
                double roll = hash(salt + 5, x, d / 2, z);
                return roll < 0.15 ? Part.MOSS_BLOCK : roll < 0.6 ? Part.WOOD_DARK_OAK : Part.WOOD_SPRUCE;
            }
            // Roots spread over the ceiling around the foot of the trunk.
            if (d >= ceiling && d <= ceiling + 2) {
                double[] a = axis(ceiling);
                double rx = x + 0.5 - a[0];
                double rz = z + 0.5 - a[1];
                double rd = Math.sqrt(rx * rx + rz * rz);
                double fin = Math.abs(Math.IEEEremainder(Math.atan2(rz, rx) + salt % 3, Math.PI / 3)) * rd;
                if (rd < trunk + 7 && fin < 0.7 && d - ceiling <= (rd > trunk + 3 ? 0 : 1)) {
                    return Part.WOOD_DARK_OAK;
                }
            }
            return Part.NONE;
        }
    }

    /** A tree whose clump top is centred at (cx, cz) on row top; null where the ceiling is missing or too low. */
    private HangingTree tree(SplittableRandom random, double cx, double cz, int top, double clump, double trunk, double lean) {
        int x = (int) Math.floor(cx);
        int z = (int) Math.floor(cz);
        // The foot of the trunk: straight up, or leaning a little towards a random side.
        double t = random.nextDouble() * Math.PI * 2;
        double tx = cx + Math.cos(t) * lean;
        double tz = cz + Math.sin(t) * lean;
        FunnelTerrain.Column c = funnel.column((int) Math.floor(tx), (int) Math.floor(tz));
        int ceiling = c.cavernTop();
        if (ceiling < 0 || !c.rock(ceiling - 1) || ceiling < FunnelTerrain.CEILING - 30) {
            return null;
        }
        // The clump must hang inside the cavern, clear of its wall.
        FunnelTerrain.Column below = funnel.column(x, z);
        if (below.cavernTop() < 0 || below.cavernTop() > top - 30) {
            return null;
        }
        for (int d = top - 2; d <= top + (int) Math.ceil(clump) + 2; d++) {
            for (int k = 0; k < 8; k++) {
                double a = k * Math.PI / 4;
                if (funnel.solid((int) Math.floor(cx + Math.cos(a) * (clump + 4)), d, (int) Math.floor(cz + Math.sin(a) * (clump + 4)))) {
                    return null;
                }
            }
        }
        int length = top - ceiling;
        if (length < 30) {
            return null;
        }
        // Keep clear of the camp: the clump, and the trunk every few rows.
        if (camp.near(cx, top + clump * 0.4, cz, clump + 2)) {
            return null;
        }
        for (int d = ceiling; d < top; d += 6) {
            double u = (d - ceiling) / (double) (top - ceiling);
            if (camp.near(tx + (cx - tx) * u, d, tz + (cz - tz) * u, trunk + 2)) {
                return null;
            }
        }
        HangingTree f = new HangingTree();
        f.salt = random.nextLong();
        f.topX = tx;
        f.topZ = tz;
        f.ceiling = ceiling;
        f.cx = cx;
        f.cz = cz;
        f.top = top;
        f.clump = clump;
        f.trunk = trunk;
        f.woodEnd = length > MAX_TRUNK ? ceiling + MAX_TRUNK : top + 1;
        int reach = (int) Math.ceil(Math.max(clump * 1.17, trunk + 7)) + 2;
        f.x0 = (int) Math.floor(Math.min(cx, tx)) - reach;
        f.x1 = (int) Math.ceil(Math.max(cx, tx)) + reach;
        f.z0 = (int) Math.floor(Math.min(cz, tz)) - reach;
        f.z1 = (int) Math.ceil(Math.max(cz, tz)) + reach;
        f.d0 = ceiling - 1;
        f.d1 = top + (int) Math.ceil(clump * 0.75) + 12;
        return f;
    }

    /** Whether a new tree keeps clear of every planned tree and link. */
    private boolean clear(HangingTree f, int margin, HangingTree from) {
        for (HangingTree o : trees) {
            if (f.x0 > o.x1 + margin || o.x0 > f.x1 + margin || f.z0 > o.z1 + margin || o.z0 > f.z1 + margin) {
                continue;
            }
            // Clumps apart (the one a step comes from is placed by the step itself), and neither clump on the other's
            // trunk.
            double dist = Math.hypot(f.cx - o.cx, f.cz - o.cz);
            if (o != from && Math.abs(f.top - o.top) < Math.max(f.clump, o.clump) + 6 && dist < f.clump + o.clump + margin) {
                return false;
            }
            if (trunkNear(o, f.cx, f.cz, f.top - 3, f.top + (int) (f.clump * 0.75) + 3, f.clump + margin)
                    || trunkNear(f, o.cx, o.cz, o.top - 3, o.top + (int) (o.clump * 0.75) + 3, o.clump + margin)) {
                return false;
            }
            // Trunks apart.
            for (int d = Math.max(f.ceiling, o.ceiling); d <= Math.min(f.top, o.top); d += 4) {
                double[] a = f.axis(d);
                double[] b = o.axis(d);
                if (Math.hypot(a[0] - b[0], a[1] - b[1]) < f.trunk + o.trunk + 3) {
                    return false;
                }
            }
        }
        for (Feature l : links) {
            if (f.x0 - 3 <= l.x1 && l.x0 - 3 <= f.x1 && f.z0 - 3 <= l.z1 && l.z0 - 3 <= f.z1 && f.d0 <= l.d1 && l.d0 <= f.d1
                    && ((Link) l).hits(f)) {
                return false;
            }
        }
        return true;
    }

    /** Whether tree o's trunk passes within {@code reach} of (x, z) between rows d0 and d1. */
    private static boolean trunkNear(HangingTree o, double x, double z, int d0, int d1, double reach) {
        for (int d = Math.max(d0, o.ceiling); d <= Math.min(d1, o.top); d++) {
            double[] a = o.axis(d);
            if (Math.hypot(a[0] - x, a[1] - z) < reach + o.trunk) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- links between clumps

    /** A walkway or a rope between two clumps. */
    abstract static class Link extends Feature {
        Link(Kind kind) {
            super(kind);
        }

        /** Whether a tree would stand in the way of this link. */
        final boolean hits(HangingTree tree) {
            if (x0 - 2 > tree.x1 || tree.x0 > x1 + 2 || z0 - 2 > tree.z1 || tree.z0 > z1 + 2 || d0 - 4 > tree.d1 || tree.d0 > d1 + 4) {
                return false;
            }
            return reaches(tree);
        }

        abstract boolean reaches(HangingTree tree);
    }

    /**
     * A zigzag walkway of planks 2 wide from the edge of one clump to the edge of a lower one, going down one row at a
     * time, with fence posts for rope rails and iron chains up to the ceiling at its corners; a missing plank now and
     * then, a band of rotten planks on the long ones, air cut through the foliage it crosses.
     */
    public static final class Walkway extends Link {
        /** Cells of the path in order: x, z, floor row, index along the path. */
        final List<int[]> cells = new ArrayList<>();
        final java.util.Map<Long, int[]> byCell = new java.util.HashMap<>();
        final java.util.Map<Long, Integer> rails = new java.util.HashMap<>();
        final java.util.Map<Long, int[]> chainsAt = new java.util.HashMap<>();
        int length;
        long salt;

        Walkway() {
            super(Kind.WALKWAY);
        }

        static long key(int x, int z) {
            return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
        }

        @Override
        public int[] spot() {
            int[] c = cells.get(cells.size() / 2);
            return new int[] {c[0], c[2] - 1, c[1]};
        }

        /** Floor row of the walkway at a column, or -1. */
        public int floorAt(int x, int z) {
            int[] c = byCell.get(key(x, z));
            return c == null || missing(c[3]) ? -1 : c[2];
        }

        boolean missing(int index) {
            return index > 2 && index < length - 3 && hash(salt, index, 0, 0) < 0.06;
        }

        @Override
        boolean reaches(HangingTree tree) {
            for (int[] c : cells) {
                if (c[3] < 2 || c[3] > length - 3) {
                    continue;
                }
                for (int d = c[2] - 3; d <= c[2] + 1; d++) {
                    if (tree.trunkAt(c[0], d, c[1])) {
                        return true;
                    }
                }
                double dist = Math.hypot(c[0] + 0.5 - tree.cx, c[1] + 0.5 - tree.cz);
                if (dist < tree.clump + 1 && c[2] >= tree.top - 3 && c[2] <= tree.top + tree.clump) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public Part at(int x, int d, int z) {
            long k = key(x, z);
            int[] c = byCell.get(k);
            if (c != null) {
                if (d == c[2]) {
                    if (missing(c[3])) {
                        return Part.AIR;
                    }
                    boolean rotten = length > 18 && Math.abs(c[3] - length / 2) <= 1;
                    return rotten ? Part.ROTTEN_PLANKS : Part.PLANKS;
                }
                if (d == c[2] - 1 || d == c[2] - 2) {
                    return Part.AIR;
                }
                return Part.NONE;
            }
            Integer rail = rails.get(k);
            if (rail != null) {
                if (d == rail - 1) {
                    return Part.FENCE;
                }
                int[] chain = chainsAt.get(k);
                if (chain != null && d < rail - 1 && d >= chain[0]) {
                    return Part.CHAIN;
                }
            }
            return Part.NONE;
        }
    }

    /** A fixed rope from the edge of one clump down to the top of the one below, with a stake at its head. */
    public static final class Rope extends Link {
        int x;
        int z;
        int head;
        int foot;
        int stakeX;
        int stakeZ;

        Rope() {
            super(Kind.FIXED_ROPE);
        }

        @Override
        public int[] spot() {
            return new int[] {x, head, z};
        }

        @Override
        boolean reaches(HangingTree tree) {
            for (int d = head; d <= foot; d += 2) {
                if (Math.hypot(x + 0.5 - tree.axis(d)[0], z + 0.5 - tree.axis(d)[1]) < tree.trunk + 1.5 && d >= tree.ceiling && d <= tree.top) {
                    return true;
                }
                double dist = Math.hypot(x + 0.5 - tree.cx, z + 0.5 - tree.cz);
                if (dist < tree.clump + 1 && d >= tree.top - 1 && d <= tree.top + tree.clump && d < foot) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public Part at(int x, int d, int z) {
            if (x == this.x && z == this.z && d >= head && d <= foot) {
                return Part.ROPE;
            }
            if (x == stakeX && z == stakeZ && d == head - 1) {
                return Part.FENCE;
            }
            return Part.NONE;
        }
    }

    // ---------------------------------------------------------------- chains

    private List<Node> chain(SplittableRandom random, int k) {
        List<Node> nodes = new ArrayList<>();
        double mid = quarter(k);
        double half = Math.PI / CHAINS - 0.12;
        // The first clump hangs right under where the way comes out of the ceiling, a little in from the neck.
        HangingTree first = null;
        for (int tries = 0; tries < 200 && first == null; tries++) {
            double a = mid + (random.nextDouble() - 0.5) * 0.3;
            double r = (235 + random.nextDouble() * 30) * scale;
            double cx = frame.centerX() + 0.5 + Math.cos(frame.theta0() + a) * r;
            double cz = frame.centerZ() + 0.5 + Math.sin(frame.theta0() + a) * r;
            int ceiling = funnel.column((int) Math.floor(cx), (int) Math.floor(cz)).cavernTop();
            if (ceiling < 0) {
                continue;
            }
            HangingTree f = tree(random, cx, cz, ceiling + 34 + random.nextInt(10), 6 + random.nextDouble() * 2, 2.0, 0);
            if (f != null && clear(f, 4, null)) {
                first = f;
            }
        }
        if (first == null) {
            return nodes;
        }
        trees.add(first);
        nodes.add(new Node((int) Math.floor(first.cx + first.trunk + 2), first.top - 1, (int) Math.floor(first.cz), null, first, null));
        HangingTree here = first;
        Means last = null;
        int sign = random.nextBoolean() ? 1 : -1;
        int run = 0;
        int stuck = 0;
        int backtracks = 0;
        while (here.top < CHAIN_BOTTOM && nodes.size() < 60) {
            if (++run > 2 + random.nextInt(2)) {
                sign = -sign;
                run = 0;
            }
            boolean made = false;
            List<Means> order = new ArrayList<>(List.of(Means.JUMP, Means.WALKWAY, Means.ROPE));
            java.util.Collections.shuffle(order, new java.util.Random(random.nextLong()));
            order.remove(last);
            for (Means means : order) {
                for (int tries = 0; tries < 60 && !made; tries++) {
                    Node next = step(random, here, means, mid, half, sign);
                    if (next != null) {
                        nodes.add(next);
                        here = next.tree();
                        last = means;
                        made = true;
                    }
                }
                if (made) {
                    break;
                }
            }
            if (made) {
                stuck = 0;
            } else {
                // Turn the other way and try again; after a few turns, take back the last clump and go on from the one
                // before it (another clump is drawn from there).
                sign = -sign;
                run = 0;
                if (++stuck >= 4) {
                    if (nodes.size() < 2 || ++backtracks > 40) {
                        break;
                    }
                    Node undone = nodes.remove(nodes.size() - 1);
                    trees.remove(undone.tree());
                    if (undone.link() != null) {
                        links.remove(undone.link());
                    }
                    Node back = nodes.get(nodes.size() - 1);
                    here = back.tree();
                    last = back.from();
                    stuck = 0;
                }
            }
        }
        return nodes;
    }

    /** Polar angle of a point relative to the frame (as {@link Frame#angle}). */
    private double angleOf(double x, double z) {
        return frame.angle((int) Math.floor(x), (int) Math.floor(z));
    }

    /** One step down the chain from clump {@code a} by the given means, or null. */
    private Node step(SplittableRandom random, HangingTree a, Means means, double mid, double half, int sign) {
        double r = frame.radius((int) Math.floor(a.cx), (int) Math.floor(a.cz));
        double ang = angleOf(a.cx, a.cz);
        // Heading: along the circle in the current sense, drifting in or out a little, back towards the middle of the
        // quarter near its sides, inwards once the clumps are deep (towards the camp under the neck).
        double out = (random.nextDouble() - 0.5) * 1.2;
        if (r > 470 * scale) {
            out = -0.8;
        } else if (r < 245 * scale) {
            out = 0.8;
        }
        double off = RoutePiece.wrap(ang - mid);
        int s = sign;
        if (off > half * 0.8) {
            s = -1;
        } else if (off < -half * 0.8) {
            s = 1;
        }
        double ux = -Math.sin(frame.theta0() + ang) * s + Math.cos(frame.theta0() + ang) * out;
        double uz = Math.cos(frame.theta0() + ang) * s + Math.sin(frame.theta0() + ang) * out;
        double len = Math.hypot(ux, uz);
        ux /= len;
        uz /= len;
        double clump = 4 + random.nextDouble() * 5;
        double trunk = 1.5 + random.nextDouble() * 2.5;
        HangingTree b;
        Feature link = null;
        int drop;
        double cx;
        double cz;
        switch (means) {
            case JUMP -> {
                int gap = 2 + random.nextInt(MAX_JUMP - 1);
                drop = 1 + random.nextInt(4);
                double dist = a.clump - 0.8 + gap + clump - 0.8;
                cx = a.cx + ux * dist;
                cz = a.cz + uz * dist;
            }
            case WALKWAY -> {
                double span = 8 + random.nextDouble() * 16;
                drop = 4 + random.nextInt(Math.max(1, Math.min(11, (int) span / 2 - 3)));
                double dist = a.clump + span + clump;
                cx = a.cx + ux * dist;
                cz = a.cz + uz * dist;
            }
            default -> {
                drop = 8 + random.nextInt(15);
                double dist = a.clump * 1.1 + 1.4 + trunk + 2.5;
                cx = a.cx + ux * dist;
                cz = a.cz + uz * dist;
            }
        }
        int top = a.top + drop;
        double nr = Math.hypot(cx - frame.centerX(), cz - frame.centerZ());
        double nAng = angleOf(cx, cz);
        if (Math.abs(RoutePiece.wrap(nAng - mid)) > half || nr < 225 * scale || nr > 520 * scale) {
            return null;
        }
        double lean = random.nextDouble() * 0.12 * Math.max(30, top - FunnelTerrain.CEILING);
        b = tree(random, cx, cz, top, clump, trunk, lean);
        if (b == null) {
            return null;
        }
        switch (means) {
            case WALKWAY -> link = walkway(random, a, b);
            case ROPE -> link = rope(a, b, ux, uz);
            default -> {
                if (!jumpClear(a, b)) {
                    return null;
                }
            }
        }
        if (means != Means.JUMP && link == null) {
            return null;
        }
        // The link must not pass through any planned tree, nor the new tree through any planned link.
        if (link != null) {
            for (HangingTree o : trees) {
                if (o != a && ((Link) link).hits(o)) {
                    return null;
                }
            }
        }
        if (!clear(b, 3, a)) {
            return null;
        }
        if (link != null && ((Link) link).hits(b)) {
            return null;
        }
        trees.add(b);
        if (link != null) {
            links.add(link);
        }
        // Feet on the new clump, on the side the way arrived from.
        double fx = b.cx - ux * (b.clump - 1.5);
        double fz = b.cz - uz * (b.clump - 1.5);
        int nx = (int) Math.floor(fx);
        int nz = (int) Math.floor(fz);
        if (!b.floorAt(nx, nz)) {
            nx = (int) Math.floor(b.cx + b.trunk + 1.5);
            nz = (int) Math.floor(b.cz);
        }
        return new Node(nx, b.top - 1, nz, means, b, link);
    }

    /** A jump: the nearest edges are 2–4 apart, nothing solid in the air between them. */
    private static boolean jumpClear(HangingTree a, HangingTree b) {
        double gap = jumpGap(a, b);
        return gap >= 1.5 && gap <= MAX_JUMP + 0.5 && b.top > a.top;
    }

    /** Air between the standable rims of two clumps, along the line joining their centres. */
    public static double jumpGap(HangingTree a, HangingTree b) {
        double dist = Math.hypot(b.cx - a.cx, b.cz - a.cz);
        double t = Math.atan2(b.cz - a.cz, b.cx - a.cx);
        return dist - (a.edge(t) - 0.8) - (b.edge(t + Math.PI) - 0.8);
    }

    private Walkway walkway(SplittableRandom random, HangingTree a, HangingTree b) {
        double dx = b.cx - a.cx;
        double dz = b.cz - a.cz;
        double dist = Math.hypot(dx, dz);
        double ux = dx / dist;
        double uz = dz / dist;
        // From just outside the edge of a to just outside the edge of b, by a corner set off to one side.
        double t = Math.atan2(uz, ux);
        double px = a.cx + ux * (a.edge(t) - 0.3);
        double pz = a.cz + uz * (a.edge(t) - 0.3);
        double qx = b.cx - ux * (b.edge(t + Math.PI) - 0.3);
        double qz = b.cz - uz * (b.edge(t + Math.PI) - 0.3);
        double side = (random.nextBoolean() ? 1 : -1) * (0.25 + random.nextDouble() * 0.2) * Math.hypot(qx - px, qz - pz);
        double mx = (px + qx) / 2 - uz * side;
        double mz = (pz + qz) / 2 + ux * side;
        List<int[]> line = new ArrayList<>();
        trace(line, px, pz, mx, mz);
        trace(line, mx, mz, qx, qz);
        // Drop at most one row per cell.
        int drop = b.top - a.top;
        if (line.size() - 1 < drop || line.size() < 6) {
            return null;
        }
        Walkway w = new Walkway();
        w.salt = random.nextLong();
        w.length = line.size();
        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (int i = 0; i < line.size(); i++) {
            int[] c = line.get(i);
            int row = a.top + (int) Math.round(drop * i / (double) (line.size() - 1));
            for (int[] o : new int[][] {{0, 0}, {1, 0}, {0, 1}, {1, 1}}) {
                // Two wide: the cell and its neighbours towards +x/+z where the line runs the other way.
                boolean wide = Math.abs(ux) > Math.abs(uz) ? o[0] == 0 : o[1] == 0;
                if ((o[0] != 0 || o[1] != 0) && !(wide && (o[0] + o[1] == 1))) {
                    continue;
                }
                int x = c[0] + o[0];
                int z = c[1] + o[1];
                long k = Walkway.key(x, z);
                if (!w.byCell.containsKey(k)) {
                    int[] cell = {x, z, row, i};
                    w.byCell.put(k, cell);
                    w.cells.add(cell);
                }
            }
        }
        // Rails: fence posts on the free cells around the path, every other step; chains to the ceiling at some.
        for (int[] c : w.cells) {
            if (c[3] < 1 || c[3] > w.length - 2 || c[3] % 2 != 0) {
                continue;
            }
            for (int[] o : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                long k = Walkway.key(c[0] + o[0], c[1] + o[1]);
                if (w.byCell.containsKey(k) || w.rails.containsKey(k)) {
                    continue;
                }
                w.rails.put(k, c[2]);
                if (c[3] % 6 == 0) {
                    FunnelTerrain.Column col = funnel.column(c[0] + o[0], c[1] + o[1]);
                    int ceiling = col.cavernTop();
                    if (ceiling >= 0 && ceiling < c[2] - 2) {
                        w.chainsAt.put(k, new int[] {ceiling});
                    }
                }
            }
        }
        for (int[] c : w.cells) {
            minX = Math.min(minX, c[0] - 1);
            maxX = Math.max(maxX, c[0] + 1);
            minZ = Math.min(minZ, c[1] - 1);
            maxZ = Math.max(maxZ, c[1] + 1);
        }
        int top = a.top - 3;
        for (int[] ch : w.chainsAt.values()) {
            top = Math.min(top, ch[0]);
        }
        w.x0 = minX;
        w.x1 = maxX;
        w.z0 = minZ;
        w.z1 = maxZ;
        w.d0 = top;
        w.d1 = b.top + 1;
        // Nothing of the terrain in the way.
        for (int[] c : w.cells) {
            for (int d = c[2] - 2; d <= c[2]; d++) {
                if (funnel.solid(c[0], d, c[1])) {
                    return null;
                }
            }
        }
        return w;
    }

    /** Cells of a 4-connected line between two points. */
    private static void trace(List<int[]> out, double ax, double az, double bx, double bz) {
        int x = (int) Math.floor(ax);
        int z = (int) Math.floor(az);
        int tx = (int) Math.floor(bx);
        int tz = (int) Math.floor(bz);
        if (out.isEmpty() || out.get(out.size() - 1)[0] != x || out.get(out.size() - 1)[1] != z) {
            out.add(new int[] {x, z});
        }
        double dx = bx - ax;
        double dz = bz - az;
        int guard = 0;
        while ((x != tx || z != tz) && guard++ < 1000) {
            // Step along the axis that keeps the cell closest to the segment.
            double sx = x + Math.signum(tx - x);
            double sz = z + Math.signum(tz - z);
            double ex = Math.abs((sx + 0.5 - ax) * dz - (z + 0.5 - az) * dx);
            double ez = Math.abs((x + 0.5 - ax) * dz - (sz + 0.5 - az) * dx);
            if (tz == z || (tx != x && ex <= ez)) {
                x += (int) Math.signum(tx - x);
            } else {
                z += (int) Math.signum(tz - z);
            }
            out.add(new int[] {x, z});
        }
    }

    private Rope rope(HangingTree a, HangingTree b, double ux, double uz) {
        Rope rope = new Rope();
        double rim = a.edge(Math.atan2(uz, ux));
        rope.x = (int) Math.floor(a.cx + ux * (rim + 0.9));
        rope.z = (int) Math.floor(a.cz + uz * (rim + 0.9));
        rope.stakeX = (int) Math.floor(a.cx + ux * (rim - 1.6));
        rope.stakeZ = (int) Math.floor(a.cz + uz * (rim - 1.6));
        rope.head = a.top;
        rope.foot = b.top - 1;
        if (!b.floorAt(rope.x, rope.z) || !a.floorAt(rope.stakeX, rope.stakeZ) || a.floorAt(rope.x, rope.z)) {
            return null;
        }
        for (int d = rope.head; d <= rope.foot; d++) {
            if (funnel.solid(rope.x, d, rope.z)) {
                return null;
            }
        }
        rope.x0 = Math.min(rope.x, rope.stakeX);
        rope.x1 = Math.max(rope.x, rope.stakeX);
        rope.z0 = Math.min(rope.z, rope.stakeZ);
        rope.z1 = Math.max(rope.z, rope.stakeZ);
        rope.d0 = rope.head - 1;
        rope.d1 = rope.foot;
        return rope;
    }

    // ---------------------------------------------------------------- the rest of the forest

    private void decorative(SplittableRandom random) {
        int target = (int) Math.round(TREES * scale * scale);
        int placed = 0;
        for (int tries = 0; tries < target * 40 && placed < target; tries++) {
            double a = -Math.PI + random.nextDouble() * Math.PI * 2;
            double r = Math.sqrt((215 * scale) * (215 * scale) + random.nextDouble() * ((560 * scale) * (560 * scale) - (215 * scale) * (215 * scale)));
            double cx = frame.centerX() + 0.5 + Math.cos(frame.theta0() + a) * r;
            double cz = frame.centerZ() + 0.5 + Math.sin(frame.theta0() + a) * r;
            int ceiling = funnel.column((int) Math.floor(cx), (int) Math.floor(cz)).cavernTop();
            if (ceiling < 0) {
                continue;
            }
            int length = 30 + (int) (Math.pow(random.nextDouble(), 0.8) * 120);
            double clump = 4 + random.nextDouble() * 6;
            double trunk = 1.5 + random.nextDouble() * 2.5;
            HangingTree f = tree(random, cx, cz, ceiling + length, clump, trunk, random.nextDouble() * 0.1 * length);
            if (f != null && clear(f, 3, null)) {
                trees.add(f);
                placed++;
            }
        }
    }
}
