package fr.abysse.worldgen.shape;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;

/**
 * PURE JAVA decor of layer 1, planned once per world on the terraces of {@link EdgeTerrain}:
 * waterfalls that drop from terrace to terrace into clear pools, hollow stumps of giant mushrooms
 * with living mushrooms around them, giant trunks with buttress roots, bracket fungi and ivy, rock
 * pillars, ruins of low walls, old explorers' camps and caves in the cliffs.
 *
 * <p>Every feature is drawn from its own random numbers (size, lean, colours, roots, shelves), so no
 * two are alike. Features keep clear of each other and of the route network ({@link Clear}).
 * {@link #at} gives what a feature puts at a block; {@link Part#soft()} parts only fill air or plants.
 * Water is laid as still sources (channels, pools) and falling columns, held on every side by rock
 * or other water, so nothing flows when the chunk is written.
 */
public final class EdgeDecor {
    public enum Kind {
        WATERFALL, STUMP, TRUNK, PILLAR, RUIN, CAMP, CAVE, CACHE, NEST, TREE, HUT, ARCH, LAKE, BIVOUAC, TOWER, DIG,
        // Layer 2 (FunnelDecor).
        GIANT_LEAF, JUNGLE_TREE, RIM_TREE, SHRUB, FALLEN_TRUNK, BROOK, ROOT_CURTAIN, HANGING_TREE, WALKWAY, FIXED_ROPE, INBYO_DEN,
        HOLLOW_TRUNK;

        /** Kinds of layer 2: their pots hold the relics of the forest. */
        public boolean forest() {
            return ordinal() >= GIANT_LEAF.ordinal();
        }
    }

    public enum Part {
        NONE, CLEAR, AIR, WATER, FALLING_WATER, SEAGRASS, LILY_PAD, SPRAY,
        STEM, CAP_BEIGE, CAP_BROWN, CAP_OCHRE, GILLS, MOSS_BLOCK, MOSS_CARPET, RED_MUSHROOM, BROWN_MUSHROOM,
        LOG_SPRUCE, LOG_DARK_OAK, LOG_JUNGLE, WOOD_SPRUCE, WOOD_DARK_OAK, WOOD_JUNGLE,
        LEAVES_AZALEA, LEAVES_DARK_OAK, LEAVES_JUNGLE, IVY, BRACKET,
        CALCITE, DIORITE, TUFF, ANDESITE, STONE, GRASS_BLOCK, DIRT, GRASS_TUFT,
        MOSSY_BRICKS, BRICKS, COBBLE, MOSSY_COBBLE,
        CAMPFIRE_OUT, TENT, BARREL, SEAT_LOG, POT, HAY, TWIGS, EGG,
        LOG_OAK, LOG_BIRCH, LEAVES_OAK, LEAVES_BIRCH, LEAVES_SPRUCE, PLANKS, ROOF_E, ROOF_W, ROOF_TOP,
        DOOR_LOWER, DOOR_UPPER, LANTERN, LANTERN_HANGING, WORKBENCH, BED_FOOT, BED_HEAD, CAMPFIRE_LIT, POST, COBWEB,
        LADDER, FENCE, STONE_BRICKS,
        // Layer 2.
        LEAF_GREEN, LEAF_DARK, STRIPPED_WOOD, VINE_N, VINE_E, VINE_S, VINE_W, LOG_X, LOG_Z, HANGING_ROOTS,
        SHROOMLIGHT, ROOTED_DIRT, FERN, FIREFLY_BUSH, CHAIN, ROTTEN_PLANKS, ROPE,
        /** A link of the giant chains of the inverted forest (built of blocks: a vanilla chain is far too thin). */
        LINK;

        /** Parts whose block faces a direction: turned with their feature ({@link Feature#turns}). */
        public boolean oriented() {
            return switch (this) {
                case ROOF_E, ROOF_W, DOOR_LOWER, DOOR_UPPER, BED_FOOT, BED_HEAD, LADDER -> true;
                default -> false;
            };
        }

        /** Parts that only fill air or replaceable plants, never rock. */
        public boolean soft() {
            return switch (this) {
                case CLEAR, LILY_PAD, SPRAY, MOSS_CARPET, RED_MUSHROOM, BROWN_MUSHROOM, LEAVES_AZALEA, LEAVES_DARK_OAK,
                        LEAVES_JUNGLE, IVY, GRASS_TUFT, LEAVES_OAK, LEAVES_BIRCH, LEAVES_SPRUCE, LEAF_GREEN, LEAF_DARK,
                        VINE_N, VINE_E, VINE_S, VINE_W -> true;
                default -> false;
            };
        }

        /** Parts a vine can hang on. */
        public boolean solid() {
            return switch (this) {
                case NONE, CLEAR, AIR, WATER, FALLING_WATER, SEAGRASS, LILY_PAD, SPRAY, MOSS_CARPET, RED_MUSHROOM, BROWN_MUSHROOM,
                        IVY, GRASS_TUFT, CAMPFIRE_OUT, TWIGS, EGG, DOOR_LOWER, DOOR_UPPER, LANTERN, LANTERN_HANGING,
                        CAMPFIRE_LIT, COBWEB, POST, BED_FOOT, BED_HEAD, LADDER, FENCE, VINE_N, VINE_E, VINE_S, VINE_W, HANGING_ROOTS,
                        FERN, FIREFLY_BUSH, CHAIN, ROPE -> false;
                default -> true;
            };
        }
    }

    /** Whether a box (inclusive bounds) comes too close to a route. */
    public interface Clear {
        /**
         * Whether a route puts something at a block of the box where {@code near} holds (the feature has something
         * within the margin of that block).
         */
        boolean blocked(int x0, int z0, int x1, int z1, int d0, int d1, Near near);
    }

    /** Whether a feature has something near a block. */
    public interface Near {
        boolean test(int x, int d, int z);
    }

    /** One planned feature: its bounding box and what it puts at a block inside it. */
    public abstract static class Feature {
        public final Kind kind;
        public int x0;
        public int x1;
        public int z0;
        public int z1;
        public int d0;
        public int d1;

        /** Quarter turns clockwise of the feature's own frame (u east, v south), for the parts that face a way. */
        public int turns;

        /** The pot of relics this feature holds {x, d, z}, or null. */
        public int[] relic() {
            return null;
        }

        Feature(Kind kind) {
            this.kind = kind;
        }

        public abstract Part at(int x, int d, int z);

        /** A point of interest for commands and tests: x, d, z. */
        public abstract int[] spot();

        boolean overlaps(Feature o, int margin) {
            return x0 - margin <= o.x1 && o.x0 - margin <= x1 && z0 - margin <= o.z1 && o.z0 - margin <= z1
                    && d0 - margin <= o.d1 && o.d0 - margin <= d1;
        }
    }

    private static final int ROUTE_MARGIN = 2;

    private final EdgeTerrain edge;
    private final Frame frame;
    private final double scale;
    private final Clear clear;
    private final List<Feature> features = new ArrayList<>();
    private final Map<Long, List<Feature>> byChunk = new HashMap<>();

    /** Relic caches per world, and how many of them are dug beside each main way. */
    public static final int CACHES = 200;
    public static final int CACHES_PER_WAY = 30;
    /** A cache "beside" a way: its pot within this many blocks of the path. */
    public static final double CACHE_REACH = 15.0;

    public EdgeDecor(long abyssSeed, EdgeTerrain edge, Clear clear) {
        this(abyssSeed, edge, clear, List.of());
    }

    /**
     * @param ways the main ways of layer 1, each a list of points {a, r, feet} along its path (caches are dug into
     *             the back wall beside them)
     */
    public EdgeDecor(long abyssSeed, EdgeTerrain edge, Clear clear, List<List<double[]>> ways) {
        this.edge = edge;
        this.frame = edge.frame();
        this.scale = edge.scale();
        this.clear = clear;
        long base = AbyssNoise.mix(abyssSeed ^ 0x4544474544454352L);
        planWaterfalls(base);
        planCaches(base + 7, ways);
        plan(base + 1, Kind.TRUNK, (int) Math.round(150 * scale), 12000);
        plan(base + 2, Kind.STUMP, (int) Math.round(110 * scale), 30000);
        plan(base + 3, Kind.PILLAR, (int) Math.round(70 * scale), 4000);
        plan(base + 4, Kind.RUIN, (int) Math.round(50 * scale), 6000);
        plan(base + 5, Kind.CAMP, (int) Math.round(30 * scale), 6000);
        plan(base + 6, Kind.CAVE, (int) Math.round(50 * scale), 3000);
        plan(base + 8, Kind.NEST, (int) Math.round(NESTS * scale), 6000);
        planLakes(base + 9);
        plan(base + 14, Kind.TOWER, (int) Math.round(TOWERS * scale), 6000);
        plan(base + 15, Kind.DIG, (int) Math.round(DIGS * scale), 8000);
        plan(base + 10, Kind.BIVOUAC, (int) Math.round(BIVOUACS * scale), 6000);
        plan(base + 11, Kind.HUT, (int) Math.round(HUTS * scale), 6000);
        plan(base + 12, Kind.ARCH, (int) Math.round(ARCHES * scale), 8000);
        plan(base + 13, Kind.TREE, (int) Math.round(TREES * scale), 24000);
        planJungle(base + 16);
    }

    /**
     * Jungle trees of the forest of giant trunks (user, 2027-01-01: « de plus en plus d'arbres dans la couche 1 jusqu'à
     * la couche 2 »): from d {@value #JUNGLE_FROM} the floors take more and more of them, so the plateaus of layer 2
     * below come as no surprise. A site is kept with a chance rising from 0 to 1 with the depth of its floor.
     */
    private void planJungle(long seed) {
        int placed = 0;
        int target = (int) Math.round(JUNGLE_TREES * scale);
        for (int first = 0; first < 60000 && placed < target; first += BATCH) {
            for (Feature f : batch(seed, first, Kind.TREE, (random, site) -> {
                double ramp = (site.floor - JUNGLE_FROM) / (double) (EdgeTerrain.LAST_FLOOR - JUNGLE_FROM);
                return ramp <= 0 || random.nextDouble() > ramp * ramp ? null : jungleTree(random, site);
            })) {
                if (placed < target && f != null && add(f)) {
                    placed++;
                }
            }
        }
    }

    /** Depth where the jungle trees of layer 1 begin. */
    public static final int JUNGLE_FROM = 950;
    /** Jungle trees of layer 1 per world (scaled with the hole). */
    public static final int JUNGLE_TREES = 700;

    /** More detail (user, 2026-12-17, « beaucoup »): per world, scaled with the hole. */
    public static final int TREES = 550;
    public static final int HUTS = 45;
    public static final int ARCHES = 45;
    public static final int LAKES = 30;
    public static final int BIVOUACS = 30;
    public static final int TOWERS = 20;
    public static final int DIGS = 30;

    private void planLakes(long seed) {
        int placed = 0;
        int target = (int) Math.round(LAKES * scale);
        for (int first = 0; first < 12000 && placed < target; first += BATCH) {
            for (Feature f : batch(seed, first, Kind.LAKE, this::lake)) {
                if (placed < target && f != null && add(f)) {
                    placed++;
                }
            }
        }
    }

    /** Hammerbeak nests per world (scaled with the hole). */
    public static final int NESTS = 30;

    /** The Hammerbeak nests {x, d, z} (the air above the middle of the bowl), in plan order. */
    public List<int[]> nests() {
        List<int[]> list = new ArrayList<>();
        for (Feature f : features) {
            if (f.kind == Kind.NEST) {
                list.add(f.spot());
            }
        }
        return list;
    }

    public List<Feature> features() {
        return features;
    }

    /** Whether the feature puts anything within {@code margin} blocks of (x, d, z). */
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

    private static long key(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
    }

    // ---------------------------------------------------------------- placement

    private boolean add(Feature f) {
        if (f.d1 < 0 || f.d0 >= EdgeTerrain.END) {
            return false;
        }
        for (int cx = (f.x0 - 8) >> 4; cx <= (f.x1 + 8) >> 4; cx++) {
            for (int cz = (f.z0 - 8) >> 4; cz <= (f.z1 + 8) >> 4; cz++) {
                for (Feature o : byChunk.getOrDefault(key(cx, cz), List.of())) {
                    if (f.overlaps(o, 2)) {
                        return false;
                    }
                }
            }
        }
        // A cache is only stone and a closed hollow: a route may pass right beside it.
        int m = f.kind == Kind.CACHE ? 1 : ROUTE_MARGIN;
        if (clear.blocked(f.x0 - m, f.z0 - m, f.x1 + m, f.z1 + m, f.d0 - m, f.d1 + m, (x, d, z) -> near(f, x, d, z, m))) {
            return false;
        }
        features.add(f);
        for (int cx = f.x0 >> 4; cx <= f.x1 >> 4; cx++) {
            for (int cz = f.z0 >> 4; cz <= f.z1 >> 4; cz++) {
                byChunk.computeIfAbsent(key(cx, cz), k -> new ArrayList<>()).add(f);
            }
        }
        return true;
    }

    /** A random floor spot: sector, tier, block column and the row of its ground. */
    private record Site(EdgeTerrain.Tier tier, int t, double a, double r, int x, int z, int floor) {
    }

    private Site site(SplittableRandom random, Kind kind) {
        EdgeTerrain.Sector[] sectors = edge.sectors();
        int s = random.nextInt(sectors.length);
        EdgeTerrain.Sector sector = sectors[s];
        double start = sector.start;
        double end = sectors[(s + 1) % sectors.length].start;
        double width = RoutePiece.wrap(end - start);
        if (width <= 0) {
            width += Math.PI * 2;
        }
        double a = RoutePiece.wrap(start + width * (0.06 + 0.88 * random.nextDouble()));
        EdgeTerrain.Tier[] tiers = sector.tiers;
        int t = 1 + random.nextInt(tiers.length - 1);
        EdgeTerrain.Tier tier = tiers[t];
        if (!wants(kind, tier.zone, random)) {
            return null;
        }
        if (kind == Kind.WATERFALL && (t + 1 >= tiers.length || tiers[t + 1].front > tier.front - 6 * scale)) {
            return null;
        }
        double front = tier.front;
        double r = switch (kind) {
            // Trunks and pillars stand near the front, where nothing hangs above them.
            case TRUNK, PILLAR -> front + (4 + random.nextDouble() * 16) * scale;
            case CAVE -> front;
            // On the lip of the floor, over the drop.
            case NEST -> front + (3.5 + random.nextDouble() * 2.0) * scale;
            // A spring a short way back from the edge, above a lower floor that sticks out further.
            case WATERFALL -> front + (3 + random.nextDouble() * 22) * scale;
            default -> front + (5 + random.nextDouble() * 60) * scale;
        };
        int x = frame.blockX(a, r);
        int z = frame.blockZ(a, r);
        EdgeTerrain.Column column = edge.column(x, z);
        if (column.tierCount() <= t) {
            return null;
        }
        int floor = column.floorTop(t);
        if (!column.rock(floor) || column.rock(floor - 1)) {
            return null;
        }
        return new Site(tier, t, a, r, x, z, floor);
    }

    private static boolean wants(Kind kind, EdgeTerrain.Zone zone, SplittableRandom random) {
        return switch (kind) {
            case TRUNK -> zone == EdgeTerrain.Zone.TRUNKS || (zone == EdgeTerrain.Zone.CLIFFS && random.nextDouble() < 0.08);
            case STUMP -> zone == EdgeTerrain.Zone.MEADOWS || (zone == EdgeTerrain.Zone.CLIFFS && random.nextDouble() < 0.1);
            case PILLAR -> zone == EdgeTerrain.Zone.MEADOWS || (zone == EdgeTerrain.Zone.CLIFFS && random.nextDouble() < 0.35);
            case RUIN -> zone != EdgeTerrain.Zone.TRUNKS || random.nextDouble() < 0.3;
            // Cliff birds: the nests sit on the edges of the meadows and the great cliffs.
            case NEST -> zone != EdgeTerrain.Zone.TRUNKS || random.nextDouble() < 0.25;
            case TREE -> zone == EdgeTerrain.Zone.MEADOWS || random.nextDouble() < (zone == EdgeTerrain.Zone.CLIFFS ? 0.5 : 0.35);
            case HUT, BIVOUAC, DIG -> zone != EdgeTerrain.Zone.TRUNKS || random.nextDouble() < 0.5;
            case TOWER -> zone != EdgeTerrain.Zone.TRUNKS || random.nextDouble() < 0.3;
            default -> true;
        };
    }

    /** Ground row near {@code floor} at the column (within ±tol), or Integer.MIN_VALUE. */
    private int ground(int x, int z, int floor, int tol) {
        EdgeTerrain.Column c = edge.column(x, z);
        for (int d = floor - tol; d <= floor + tol; d++) {
            if (c.rock(d) && !c.rock(d - 1)) {
                return d;
            }
        }
        return Integer.MIN_VALUE;
    }

    /** Whether the ground is within ±tol of floor over a disc of radius R. */
    private boolean flat(double cx, double cz, double radius, int floor, int tol) {
        for (int ring = 0; ring <= 2; ring++) {
            double rr = radius * ring / 2.0;
            int n = ring == 0 ? 1 : 12;
            for (int k = 0; k < n; k++) {
                double phi = k * Math.PI * 2 / n;
                int x = (int) Math.floor(cx + Math.cos(phi) * rr);
                int z = (int) Math.floor(cz + Math.sin(phi) * rr);
                if (ground(x, z, floor, tol) == Integer.MIN_VALUE) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Free air above the floor over a disc of radius R, up to max rows (returns the rows found free). */
    private int headroom(double cx, double cz, double radius, int floor, int max) {
        for (int h = 1; h <= max; h++) {
            int d = floor - h;
            if (d < 0) {
                return h - 1;
            }
            for (int k = 0; k <= 12; k++) {
                double phi = k * Math.PI * 2 / 12;
                double rr = k == 12 ? 0 : radius;
                int x = (int) Math.floor(cx + Math.cos(phi) * rr);
                int z = (int) Math.floor(cz + Math.sin(phi) * rr);
                if (edge.solid(x, d, z)) {
                    return h - 1;
                }
            }
        }
        return max;
    }

    /** Batch of tries worked out in parallel: try i has its own random, so the plan never depends on threads. */
    private static final int BATCH = 256;

    private <T extends Feature> List<T> batch(long seed, int first, Kind kind, java.util.function.BiFunction<SplittableRandom, Site, T> build) {
        return java.util.stream.IntStream.range(first, first + BATCH).parallel().mapToObj(i -> {
            SplittableRandom random = new SplittableRandom(AbyssNoise.mix(seed * 31 + i));
            Site site = site(random, kind);
            return site == null ? null : build.apply(random, site);
        }).toList();
    }

    private void plan(long seed, Kind kind, int target, int tries) {
        java.util.function.BiFunction<SplittableRandom, Site, Feature> build = switch (kind) {
            case TRUNK -> this::trunk;
            case STUMP -> this::stump;
            case PILLAR -> this::pillar;
            case RUIN -> this::ruin;
            case CAMP -> this::camp;
            case CAVE -> this::cave;
            case NEST -> this::nest;
            case TREE -> this::tree;
            case HUT -> this::hut;
            case ARCH -> this::arch;
            case BIVOUAC -> this::bivouac;
            case TOWER -> this::tower;
            case DIG -> this::dig;
            default -> throw new IllegalArgumentException(kind.name());
        };
        int placed = 0;
        for (int first = 0; first < tries && placed < target; first += BATCH) {
            for (Feature f : batch(seed, first, kind, build)) {
                if (placed < target && f != null && add(f)) {
                    placed++;
                }
            }
        }
    }

    private static double hash(long salt, int x, int d, int z) {
        return AbyssNoise.unit(AbyssNoise.mix(salt ^ x * 0x9E3779B97F4A7C15L ^ d * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L));
    }

    // ---------------------------------------------------------------- waterfalls

    /** A chain of drops: channel on a floor, falling column, pool at the foot, channel on to the next edge. */
    public static final class Waterfall extends Feature {
        final Set<Long> water = new HashSet<>();
        final Set<Long> falling = new HashSet<>();
        final Set<Long> seagrass = new HashSet<>();
        final Set<Long> lily = new HashSet<>();
        final Set<Long> spray = new HashSet<>();
        final Set<Long> cleared = new HashSet<>();
        final Set<Long> gully = new HashSet<>();
        final Set<Long> banks = new HashSet<>();
        /** Height of the highest single drop and of all drops together. */
        public int maxDrop;
        public int totalDrop;
        int[] top;
        int[] foot;

        Waterfall() {
            super(Kind.WATERFALL);
        }

        public boolean big() {
            return maxDrop >= 30 || totalDrop >= 60;
        }

        @Override
        public Part at(int x, int d, int z) {
            long k = pack(x, d, z);
            if (seagrass.contains(k)) {
                return Part.SEAGRASS;
            }
            if (water.contains(k)) {
                return Part.WATER;
            }
            if (falling.contains(k)) {
                return Part.FALLING_WATER;
            }
            if (spray.contains(k)) {
                return Part.SPRAY;
            }
            if (lily.contains(k)) {
                return Part.LILY_PAD;
            }
            if (gully.contains(k)) {
                return Part.AIR;
            }
            if (banks.contains(k)) {
                return banks.contains(pack(x, d - 1, z)) ? Part.DIRT : Part.GRASS_BLOCK;
            }
            return cleared.contains(k) ? Part.CLEAR : Part.NONE;
        }

        @Override
        public int[] spot() {
            return foot;
        }

        /** Every water block (sources, falling and seagrass), packed. */
        public Set<Long> wet() {
            Set<Long> all = new HashSet<>(water);
            all.addAll(falling);
            all.addAll(seagrass);
            return all;
        }

        private boolean sized;

        void grow(int x, int d, int z) {
            if (!sized) {
                sized = true;
                x0 = x1 = x;
                z0 = z1 = z;
                d0 = d1 = d;
            }
            x0 = Math.min(x0, x);
            x1 = Math.max(x1, x);
            z0 = Math.min(z0, z);
            z1 = Math.max(z1, z);
            d0 = Math.min(d0, d);
            d1 = Math.max(d1, d);
        }
    }

    public static long pack(int x, int d, int z) {
        return ((long) (x & 0x3FFFFF) << 42) | ((long) (z & 0x3FFFFF) << 20) | (d & 0xFFFFF);
    }

    private void planWaterfalls(long seed) {
        int bigTarget = (int) Math.round(25 * scale);
        int smallTarget = (int) Math.round(70 * scale);
        int big = 0;
        int small = 0;
        for (int first = 0; first < 20000 && (big < bigTarget || small < smallTarget); first += BATCH) {
            for (Waterfall w : batch(seed, first, Kind.WATERFALL, this::waterfall)) {
                if (w == null) {
                    continue;
                }
                boolean isBig = w.big();
                if (isBig ? big >= bigTarget : small >= smallTarget) {
                    continue;
                }
                if (add(w)) {
                    if (isBig) {
                        big++;
                    } else {
                        small++;
                    }
                }
            }
        }
    }

    private Waterfall waterfall(SplittableRandom random, Site site) {
        Waterfall w = new Waterfall();
        double a = site.a;
        int row = site.floor;
        double r = site.r;
        int legs = 0;
        int poolRow = Integer.MIN_VALUE;
        Set<Long> pool = new HashSet<>();
        int maxLegs = 2 + random.nextInt(5);
        while (legs < maxLegs) {
            // Channel along the floor towards the shaft, one row deep: it cuts a gully through bumps of up to
            // three rows and steps down small drops as little cascades.
            Set<Long> channel = new HashSet<>();
            Set<Long> steps = new HashSet<>();
            Set<Long> gully = new HashSet<>();
            List<int[]> cells = new ArrayList<>();
            int fx = Integer.MIN_VALUE;
            int fz = 0;
            int land = Integer.MIN_VALUE;
            int lastX = Integer.MIN_VALUE;
            int lastZ = Integer.MIN_VALUE;
            boolean failed = false;
            for (double rr = r; rr > edge.shaft() - 2; rr -= 0.5) {
                int x = frame.blockX(a, rr);
                int z = frame.blockZ(a, rr);
                if ((x == lastX && z == lastZ) || pool.contains(pack(x, 0, z)) || channel.contains(pack(x, row, z))) {
                    continue;
                }
                lastX = x;
                lastZ = z;
                EdgeTerrain.Column c = edge.column(x, z);
                if (c.rock(row)) {
                    int k = 0;
                    while (k < 4 && c.rock(row - k - 1)) {
                        k++;
                    }
                    if (k > 3) {
                        failed = true;
                        break;
                    }
                    for (int j = 1; j <= k; j++) {
                        gully.add(pack(x, row - j, z));
                    }
                    channel.add(pack(x, row, z));
                    cells.add(new int[] {x, row, z});
                    continue;
                }
                int g = Integer.MIN_VALUE;
                for (int d = row + 1; d < Math.min(EdgeTerrain.LAST_FLOOR + 1, row + 160); d++) {
                    if (c.rock(d)) {
                        g = d;
                        break;
                    }
                }
                if (g == Integer.MIN_VALUE) {
                    failed = legs == 0 || cells.isEmpty();
                    fx = Integer.MIN_VALUE;
                    break;
                }
                if (g - row < 8) {
                    for (int d = row; d < g; d++) {
                        steps.add(pack(x, d, z));
                    }
                    row = g;
                    channel.add(pack(x, row, z));
                    cells.add(new int[] {x, row, z});
                    continue;
                }
                fx = x;
                fz = z;
                land = g;
                break;
            }
            if (failed || fx == Integer.MIN_VALUE || (legs == 0 && cells.size() < 3)) {
                break;
            }
            int drop = land - row;
            double poolRadius = Math.min(6.5, 2.5 + drop / 14.0 + random.nextDouble() * 1.5) * Math.max(0.8, scale);
            Set<Long> poolBanks = new HashSet<>();
            Set<Long> nextPool = pool(fx, fz, land, poolRadius, poolBanks);
            if (nextPool == null) {
                poolBanks.clear();
                nextPool = pool(fx, fz, land, 2.2, poolBanks);
            }
            if (nextPool == null) {
                break;
            }
            Set<Long> fall = new HashSet<>(steps);
            for (int d = row; d < land; d++) {
                fall.add(pack(fx, d, fz));
            }
            Set<Long> banks = held(cells, channel, fall, pool, poolRow);
            if (banks == null) {
                break;
            }
            banks.addAll(poolBanks);
            for (long k : banks) {
                w.banks.add(k);
                w.grow(unpackX(k), unpackD(k), unpackZ(k));
            }
            for (int[] cell : cells) {
                w.water.add(pack(cell[0], cell[1], cell[2]));
                w.cleared.add(pack(cell[0], cell[1] - 1, cell[2]));
                w.cleared.add(pack(cell[0], cell[1] - 2, cell[2]));
                w.grow(cell[0], cell[1], cell[2]);
                w.grow(cell[0], cell[1] - 4, cell[2]);
            }
            for (long k : gully) {
                w.gully.add(k);
            }
            for (long k : fall) {
                w.falling.add(k);
            }
            w.grow(fx, row, fz);
            w.grow(fx, land, fz);
            if (legs == 0) {
                w.top = new int[] {fx, row, fz};
            }
            for (long k : nextPool) {
                int x = unpackX(k);
                int z = unpackZ(k);
                w.water.add(pack(x, land, z));
                double h = hash(0x5EA6L, x, land, z);
                if (h < 0.35) {
                    w.seagrass.add(pack(x, land + 1, z));
                } else {
                    w.water.add(pack(x, land + 1, z));
                }
                int dist = Math.abs(x - fx) + Math.abs(z - fz);
                if (dist == 1) {
                    w.spray.add(pack(x, land - 1, z));
                } else if (dist > 2 && hash(0x111AL, x, land, z) < 0.12) {
                    w.lily.add(pack(x, land - 1, z));
                } else {
                    w.cleared.add(pack(x, land - 1, z));
                }
                w.cleared.add(pack(x, land - 2, z));
                w.grow(x, land - 2, z);
                w.grow(x, land + 1, z);
            }
            w.foot = new int[] {fx, land - 1, fz};
            w.maxDrop = Math.max(w.maxDrop, drop);
            w.totalDrop += drop;
            legs++;
            pool = nextPool;
            poolRow = land;
            row = land;
            r = frame.radius(fx, fz);
        }
        return legs == 0 || !sealed(w) ? null : w;
    }

    private static int unpackD(long k) {
        return (int) ((k << 44) >> 44);
    }

    private static int unpackX(long k) {
        return (int) (k << 0 >> 42);
    }

    private static int unpackZ(long k) {
        return (int) ((k << 22) >> 42);
    }

    /** Pool cells (packed with d = 0) of a basin dug two rows deep at the foot of a fall, or null if it would leak. */
    /**
     * The last word on still water: every source is held below and on its four sides by water, a bank or rock
     * that the waterfall does not dig, and every falling cell ends on water or such rock. Legs dig gullies that may
     * open beside an earlier pool; such a waterfall is dropped.
     */
    private boolean sealed(Waterfall w) {
        Set<Long> wet = w.wet();
        int[][] around = {{0, 1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}};
        for (long k : wet) {
            int x = unpackX(k);
            int d = unpackD(k);
            int z = unpackZ(k);
            boolean source = !w.falling.contains(k);
            for (int[] o : around) {
                if (!source && o[1] == 0) {
                    continue;
                }
                int nx = x + o[0];
                int nd = d + o[1];
                int nz = z + o[2];
                if (wet.contains(pack(nx, nd, nz))) {
                    continue;
                }
                Part part = w.at(nx, nd, nz);
                if (part == Part.GRASS_BLOCK || part == Part.DIRT) {
                    continue;
                }
                if (part != Part.NONE || !edge.solid(nx, nd, nz)) {
                    return false;
                }
            }
        }
        return true;
    }

    private Set<Long> pool(int fx, int fz, int land, double radius, Set<Long> banks) {
        Set<Long> cells = new HashSet<>();
        int ri = (int) Math.ceil(radius);
        for (int dx = -ri; dx <= ri; dx++) {
            for (int dz = -ri; dz <= ri; dz++) {
                if (dx * dx + dz * dz > radius * radius) {
                    continue;
                }
                int x = fx + dx;
                int z = fz + dz;
                EdgeTerrain.Column c = edge.column(x, z);
                if (c.rock(land) && !c.rock(land - 1) && c.rock(land + 2)) {
                    cells.add(pack(x, 0, z));
                }
            }
        }
        if (!cells.contains(pack(fx, 0, fz)) || cells.size() < 5) {
            return null;
        }
        for (long k : cells) {
            int x = unpackX(k);
            int z = unpackZ(k);
            int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int[] s : sides) {
                int nx = x + s[0];
                int nz = z + s[1];
                if (cells.contains(pack(nx, 0, nz))) {
                    continue;
                }
                if (!bank(nx, land, nz, banks) || !bank(nx, land + 1, nz, banks)) {
                    return null;
                }
            }
        }
        return cells;
    }

    /**
     * Banks that hold every channel cell on its four sides and below (rock, channel, falling water or the
     * last pool count as held; a gap of one or two rows over the ground beside it is filled with earth),
     * or null when the water cannot be held.
     */
    private Set<Long> held(List<int[]> cells, Set<Long> channel, Set<Long> fall, Set<Long> pool, int poolRow) {
        Set<Long> banks = new HashSet<>();
        int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] cell : cells) {
            int x = cell[0];
            int row = cell[1];
            int z = cell[2];
            if (!edge.solid(x, row + 1, z)) {
                return null;
            }
            for (int[] s : sides) {
                int nx = x + s[0];
                int nz = z + s[1];
                if (channel.contains(pack(nx, row, nz)) || fall.contains(pack(nx, row, nz))
                        || (row == poolRow && pool.contains(pack(nx, 0, nz)))) {
                    continue;
                }
                if (!bank(nx, row, nz, banks)) {
                    return null;
                }
            }
        }
        return banks;
    }

    /** Whether (x, d, z) is rock, or air over ground within two rows that a bank of earth can fill. */
    private boolean bank(int x, int d, int z, Set<Long> banks) {
        if (edge.solid(x, d, z) || banks.contains(pack(x, d, z))) {
            return true;
        }
        if (edge.solid(x, d + 1, z)) {
            banks.add(pack(x, d, z));
            return true;
        }
        if (edge.solid(x, d + 2, z)) {
            banks.add(pack(x, d, z));
            banks.add(pack(x, d + 1, z));
            return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- giant trunks

    public static final class Trunk extends Feature {
        double cx;
        double cz;
        int floor;
        double radius;
        int height;
        double leanX;
        double leanZ;
        Part log;
        Part wood;
        Part leaves;
        double crown;
        double[][] roots;
        double[][] brackets;
        long salt;

        Trunk() {
            super(Kind.TRUNK);
        }

        public int height() {
            return height;
        }

        public double radius() {
            return radius;
        }

        @Override
        public int[] spot() {
            return new int[] {(int) Math.floor(cx), floor - 1, (int) Math.floor(cz)};
        }

        @Override
        public Part at(int x, int d, int z) {
            int h = floor - d;
            double px = x + 0.5;
            double pz = z + 0.5;
            double ax = cx + leanX * Math.max(0, h);
            double az = cz + leanZ * Math.max(0, h);
            double dist = Math.hypot(px - ax, pz - az);
            double rh = radius * (1.0 + 0.55 * Math.exp(-Math.max(0, h) / 3.5)) * (1.0 + 0.06 * Math.sin(h * 0.37 + salt % 7));
            if (h >= -1 && h <= height) {
                if (dist <= rh) {
                    if (dist > rh - 1.3 && h > 2 && band(px - ax, pz - az, h) > 0.62) {
                        return Part.MOSS_BLOCK;
                    }
                    return h < 3 && dist > rh - 1.3 ? wood : log;
                }
                double phi = Math.atan2(pz - az, px - ax);
                for (double[] b : brackets) {
                    if (h == (int) b[0] && dist <= rh + b[2] && Math.abs(RoutePiece.wrap(phi - b[1])) < 1.15 - 0.2 * (dist - rh) / b[2]) {
                        return Part.BRACKET;
                    }
                }
                if (dist <= rh + 1.0 && h >= 1 && h < height * 0.85 && band(px - ax, pz - az, h + 1000) > 0.55) {
                    return Part.IVY;
                }
            }
            // Buttress roots along the ground.
            if (h >= -1 && h <= 9) {
                double bx = px - cx;
                double bz = pz - cz;
                for (double[] root : roots) {
                    double along = bx * Math.cos(root[0]) + bz * Math.sin(root[0]);
                    double across = -bx * Math.sin(root[0]) + bz * Math.cos(root[0]);
                    double r0 = radius * 0.8;
                    if (along < r0 || along > r0 + root[1]) {
                        continue;
                    }
                    double t = (along - r0) / root[1];
                    double top = root[2] * (1.0 - t) * (1.0 - t);
                    double width = 1.4 - 0.8 * t;
                    if (Math.abs(across) <= width && h <= top) {
                        return wood;
                    }
                }
            }
            // Crown: a flattened, ragged dome of leaves.
            double up = h - height;
            if (up >= -crown * 0.35 && up <= crown * 0.45) {
                double tx = cx + leanX * height;
                double tz = cz + leanZ * height;
                double q = Math.hypot(px - tx, pz - tz) / crown;
                double v = up / (crown * 0.45);
                double ragged = 0.82 + 0.3 * hash(salt, x >> 1, d >> 1, z >> 1);
                if (q * q + v * v <= ragged) {
                    return leaves;
                }
            }
            return Part.NONE;
        }

        private double band(double dx, double dz, int h) {
            double phi = Math.atan2(dz, dx);
            int sector = (int) Math.floor((phi + Math.PI) / (Math.PI * 2) * 14);
            return hash(salt, sector, h / 9, 0);
        }
    }

    private Feature trunk(SplittableRandom random, Site site) {
        Trunk tr = new Trunk();
        tr.radius = (2.5 + random.nextDouble() * 2.0) * Math.max(0.8, scale);
        double cx = site.x + 0.5;
        double cz = site.z + 0.5;
        if (!flat(cx, cz, tr.radius * 1.5, site.floor, 2)) {
            return null;
        }
        int want = 40 + random.nextInt(41);
        int free = headroom(cx, cz, tr.radius + 4.5, site.floor, want + 8);
        if (free < 40) {
            return null;
        }
        tr.height = Math.min(want, free - 6);
        if (tr.height < 36) {
            return null;
        }
        tr.cx = cx;
        tr.cz = cz;
        tr.floor = site.floor;
        double lean = random.nextDouble() * 0.03;
        double dir = random.nextDouble() * Math.PI * 2;
        tr.leanX = Math.cos(dir) * lean;
        tr.leanZ = Math.sin(dir) * lean;
        int wood = random.nextInt(3);
        tr.log = new Part[] {Part.LOG_SPRUCE, Part.LOG_DARK_OAK, Part.LOG_JUNGLE}[wood];
        tr.wood = new Part[] {Part.WOOD_SPRUCE, Part.WOOD_DARK_OAK, Part.WOOD_JUNGLE}[wood];
        tr.leaves = new Part[] {Part.LEAVES_AZALEA, Part.LEAVES_DARK_OAK, Part.LEAVES_JUNGLE}[random.nextInt(3)];
        tr.crown = 6 + random.nextDouble() * 6;
        int roots = 4 + random.nextInt(4);
        tr.roots = new double[roots][];
        double phase = random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < roots; i++) {
            double ang = phase + i * Math.PI * 2 / roots + (random.nextDouble() - 0.5) * 0.6;
            tr.roots[i] = new double[] {ang, 3 + random.nextDouble() * 6, 3 + random.nextDouble() * 5};
        }
        int shelves = 2 + random.nextInt(5);
        tr.brackets = new double[shelves][];
        for (int i = 0; i < shelves; i++) {
            int h = 6 + random.nextInt(Math.max(1, tr.height - 16));
            tr.brackets[i] = new double[] {h, random.nextDouble() * Math.PI * 2, 2 + random.nextDouble() * 2.2};
        }
        tr.salt = random.nextLong();
        double reach = tr.radius * 1.6 + 10 + Math.abs(tr.leanX * tr.height) + Math.abs(tr.leanZ * tr.height) + tr.crown;
        tr.x0 = (int) Math.floor(cx - reach);
        tr.x1 = (int) Math.ceil(cx + reach);
        tr.z0 = (int) Math.floor(cz - reach);
        tr.z1 = (int) Math.ceil(cz + reach);
        tr.d0 = (int) Math.floor(site.floor - tr.height - tr.crown * 0.5);
        tr.d1 = site.floor + 1;
        return tr;
    }

    // ---------------------------------------------------------------- mushroom stumps

    public static final class Stump extends Feature {
        double cx;
        double cz;
        int floor;
        double radius;
        double wall;
        int rim;
        double door;
        double[][] mushrooms;
        long salt;

        Stump() {
            super(Kind.STUMP);
        }

        public double radius() {
            return radius;
        }

        public boolean visitable() {
            return !Double.isNaN(door);
        }

        @Override
        public int[] spot() {
            return new int[] {(int) Math.floor(cx), floor - 1, (int) Math.floor(cz)};
        }

        @Override
        public Part at(int x, int d, int z) {
            int h = floor - d;
            double px = x + 0.5;
            double pz = z + 0.5;
            // Living mushrooms: stem, domed cap, gills under it.
            for (double[] m : mushrooms) {
                double dist = Math.hypot(px - m[0], pz - m[1]);
                double stemTop = m[3];
                if (dist <= m[2] && h >= 0 && h <= stemTop) {
                    return Part.STEM;
                }
                double capR = m[4];
                if (dist <= capR) {
                    double q = dist / capR;
                    int top = (int) Math.round(stemTop + 1 + m[6] * (1 - q * q));
                    int thick = (int) m[5];
                    if (h <= top && h > top - thick) {
                        return new Part[] {Part.CAP_BEIGE, Part.CAP_BROWN, Part.CAP_OCHRE}[(int) m[7]];
                    }
                    if (h == top - thick && q < 0.85) {
                        return Part.GILLS;
                    }
                }
            }
            double dist = Math.hypot(px - cx, pz - cz);
            if (dist > radius) {
                return Part.NONE;
            }
            double phi = Math.atan2(pz - cz, px - cx);
            int top = rim + (int) Math.round(2.2 * (hash(salt, (int) Math.floor((phi + Math.PI) * 3), 0, 0) - 0.5));
            if (dist >= radius - wall) {
                if (!Double.isNaN(door) && Math.abs(RoutePiece.wrap(phi - door)) * radius < 1.3 && h >= 1 && h <= 3) {
                    return Part.CLEAR;
                }
                if (h >= -1 && h < top) {
                    return Part.STEM;
                }
                return h == top ? Part.MOSS_BLOCK : Part.NONE;
            }
            if (h == 1) {
                double v = hash(salt, x, d, z);
                return v < 0.55 ? Part.MOSS_CARPET : v < 0.62 ? Part.BROWN_MUSHROOM : v < 0.66 ? Part.RED_MUSHROOM : Part.CLEAR;
            }
            return h >= 2 && h <= top + 1 ? Part.CLEAR : Part.NONE;
        }
    }

    private Feature stump(SplittableRandom random, Site site) {
        Stump s = new Stump();
        s.radius = (4 + random.nextDouble() * 3.5) * Math.max(0.8, scale);
        double cx = site.x + 0.5;
        double cz = site.z + 0.5;
        if (!flat(cx, cz, s.radius + 1, site.floor, 1)) {
            return null;
        }
        s.cx = cx;
        s.cz = cz;
        s.floor = site.floor;
        s.wall = 1.0 + random.nextDouble() * 0.9;
        s.rim = 3 + random.nextInt(5);
        s.door = random.nextDouble() < 0.45 ? random.nextDouble() * Math.PI * 2 - Math.PI : Double.NaN;
        s.salt = random.nextLong();
        int n = 2 + random.nextInt(4);
        s.mushrooms = new double[n][];
        int tallest = 0;
        double widest = 0;
        for (int i = 0; i < n; i++) {
            boolean inside = i == 0 || random.nextDouble() < 0.4;
            double ang = random.nextDouble() * Math.PI * 2;
            double dist = inside ? random.nextDouble() * (s.radius - s.wall - 1.5) : s.radius + 1.5 + random.nextDouble() * 3;
            double stem = 0.6 + random.nextDouble() * 0.9;
            int height = (inside ? s.rim + 2 : 3) + random.nextInt(9);
            double cap = 2.5 + random.nextDouble() * 3.5;
            s.mushrooms[i] = new double[] {cx + Math.cos(ang) * dist, cz + Math.sin(ang) * dist, stem, height, cap,
                    1 + random.nextInt(2), 0.5 + random.nextDouble() * 1.6, random.nextInt(3)};
            tallest = Math.max(tallest, height + 4);
            widest = Math.max(widest, dist + cap);
        }
        if (headroom(cx, cz, Math.max(s.radius, widest), site.floor, tallest + 3) < tallest + 2) {
            return null;
        }
        double reach = Math.max(s.radius, widest) + 1;
        s.x0 = (int) Math.floor(cx - reach);
        s.x1 = (int) Math.ceil(cx + reach);
        s.z0 = (int) Math.floor(cz - reach);
        s.z1 = (int) Math.ceil(cz + reach);
        s.d0 = site.floor - tallest - 1;
        s.d1 = site.floor + 1;
        return s;
    }

    // ---------------------------------------------------------------- rock pillars

    public static final class Pillar extends Feature {
        double cx;
        double cz;
        int floor;
        double radius;
        int height;
        double taper;
        double leanX;
        double leanZ;
        Part rockA;
        Part rockB;
        long salt;

        Pillar() {
            super(Kind.PILLAR);
        }

        public int height() {
            return height;
        }

        @Override
        public int[] spot() {
            return new int[] {(int) Math.floor(cx), floor - height - 1, (int) Math.floor(cz)};
        }

        @Override
        public Part at(int x, int d, int z) {
            int h = floor - d;
            if (h < -1 || h > height + 1) {
                return Part.NONE;
            }
            double ax = cx + leanX * Math.max(0, h);
            double az = cz + leanZ * Math.max(0, h);
            double px = x + 0.5;
            double pz = z + 0.5;
            double phi = Math.atan2(pz - az, px - ax);
            int lobe = (int) Math.floor((phi + Math.PI) / (Math.PI * 2) * 9);
            double rough = 1.0 + 0.22 * (hash(salt, lobe, h / 3, 0) - 0.5);
            double r = radius * (1.0 - (1.0 - taper) * Math.max(0, h) / height) * rough;
            double dist = Math.hypot(px - ax, pz - az);
            if (h == height + 1) {
                return dist <= r * 0.7 && hash(salt, x, d, z) < 0.45 ? Part.GRASS_TUFT : Part.NONE;
            }
            if (dist > r) {
                return Part.NONE;
            }
            if (h == height) {
                return Part.GRASS_BLOCK;
            }
            return hash(salt, 0, h / 3, (int) Math.floor((phi + Math.PI) * 2)) < 0.5 ? rockA : rockB;
        }
    }

    private static final Part[] ROCKS = {Part.CALCITE, Part.DIORITE, Part.TUFF, Part.ANDESITE, Part.STONE};

    private Feature pillar(SplittableRandom random, Site site) {
        Pillar p = new Pillar();
        p.radius = (2 + random.nextDouble() * 2.5) * Math.max(0.8, scale);
        double cx = site.x + 0.5;
        double cz = site.z + 0.5;
        if (!flat(cx, cz, p.radius, site.floor, 2)) {
            return null;
        }
        int want = 10 + random.nextInt(31);
        int free = headroom(cx, cz, p.radius + 1, site.floor, want + 3);
        if (free < 12) {
            return null;
        }
        p.height = Math.min(want, free - 2);
        p.cx = cx;
        p.cz = cz;
        p.floor = site.floor;
        p.taper = 0.45 + random.nextDouble() * 0.35;
        double lean = random.nextDouble() * 0.05;
        double dir = random.nextDouble() * Math.PI * 2;
        p.leanX = Math.cos(dir) * lean;
        p.leanZ = Math.sin(dir) * lean;
        p.rockA = ROCKS[random.nextInt(ROCKS.length)];
        p.rockB = ROCKS[random.nextInt(ROCKS.length)];
        p.salt = random.nextLong();
        double reach = p.radius * 1.2 + lean * p.height + 1;
        p.x0 = (int) Math.floor(cx - reach);
        p.x1 = (int) Math.ceil(cx + reach);
        p.z0 = (int) Math.floor(cz - reach);
        p.z1 = (int) Math.ceil(cz + reach);
        p.d0 = site.floor - p.height - 1;
        p.d1 = site.floor + 1;
        return p;
    }

    // ---------------------------------------------------------------- ruins and old camps

    public static final class Ruin extends Feature {
        double cx;
        double cz;
        int floor;
        double cos;
        double sin;
        double halfU;
        double halfV;
        int door;
        /** Whether a pot of relics was left in the middle. */
        boolean pot;
        long salt;

        Ruin() {
            super(Kind.RUIN);
        }

        @Override
        public int[] relic() {
            return pot ? new int[] {(int) Math.floor(cx), floor - 1, (int) Math.floor(cz)} : null;
        }

        @Override
        public int[] spot() {
            return new int[] {(int) Math.floor(cx), floor - 1, (int) Math.floor(cz)};
        }

        @Override
        public Part at(int x, int d, int z) {
            double px = x + 0.5 - cx;
            double pz = z + 0.5 - cz;
            double u = px * cos + pz * sin;
            double v = -px * sin + pz * cos;
            if (Math.abs(u) > halfU || Math.abs(v) > halfV) {
                return Part.NONE;
            }
            int h = floor - d;
            boolean wallU = Math.abs(u) > halfU - 1;
            boolean wallV = Math.abs(v) > halfV - 1;
            double cell = hash(salt, (int) Math.floor(u), 0, (int) Math.floor(v));
            if (wallU || wallV) {
                boolean doorway = wallU && door == (u > 0 ? 1 : 0) && Math.abs(v) < 1.2;
                int top = doorway ? 0 : (int) Math.floor(cell * 3.6);
                if (h >= 0 && h <= top) {
                    double m = hash(salt, x, d, z);
                    return m < 0.4 ? Part.MOSSY_BRICKS : m < 0.6 ? Part.BRICKS : m < 0.85 ? Part.MOSSY_COBBLE : Part.COBBLE;
                }
                return Part.NONE;
            }
            if (h == 0 && cell < 0.35) {
                return Part.MOSSY_COBBLE;
            }
            if (pot && h == 1 && x == (int) Math.floor(cx) && z == (int) Math.floor(cz)) {
                return Part.POT;
            }
            return Part.NONE;
        }
    }

    private Feature ruin(SplittableRandom random, Site site) {
        Ruin r = new Ruin();
        r.halfU = 2.5 + random.nextDouble() * 3;
        r.halfV = 2.5 + random.nextDouble() * 2;
        double cx = site.x + 0.5;
        double cz = site.z + 0.5;
        double reach = Math.hypot(r.halfU, r.halfV);
        if (!flat(cx, cz, reach, site.floor, 0) || headroom(cx, cz, reach, site.floor, 6) < 5) {
            return null;
        }
        double ang = frame.theta0() + site.a + (random.nextDouble() - 0.5) * 0.8;
        r.cx = cx;
        r.cz = cz;
        r.floor = site.floor;
        r.cos = Math.cos(ang);
        r.sin = Math.sin(ang);
        r.door = random.nextInt(2);
        r.pot = random.nextDouble() < 0.75;
        r.salt = random.nextLong();
        r.x0 = (int) Math.floor(cx - reach);
        r.x1 = (int) Math.ceil(cx + reach);
        r.z0 = (int) Math.floor(cz - reach);
        r.z1 = (int) Math.ceil(cz + reach);
        r.d0 = site.floor - 4;
        r.d1 = site.floor;
        return r;
    }

    /** An old explorers' camp: a dead fire, a tent of white cloth, crates and a log to sit on. */
    public static final class Camp extends Feature {
        int cx;
        int cz;
        int floor;
        double cos;
        double sin;
        int crates;
        /** The pot of relics left beside the fire: x, z. */
        int potX;
        int potZ;
        long salt;

        Camp() {
            super(Kind.CAMP);
        }

        @Override
        public int[] relic() {
            return new int[] {potX, floor - 1, potZ};
        }

        @Override
        public int[] spot() {
            return new int[] {cx, floor - 1, cz};
        }

        @Override
        public Part at(int x, int d, int z) {
            int h = floor - d;
            double px = x + 0.5 - (cx + 0.5);
            double pz = z + 0.5 - (cz + 0.5);
            double u = px * cos + pz * sin;
            double v = -px * sin + pz * cos;
            if (x == cx && z == cz) {
                return h == 1 ? Part.CAMPFIRE_OUT : Part.NONE;
            }
            if (x == potX && z == potZ) {
                return h == 1 ? Part.POT : Part.NONE;
            }
            // Tent: a prism of cloth along u, 4 long, 2 high, behind the fire.
            if (u >= 2 && u < 6 && Math.abs(v) <= 2.5 && h >= 1 && h <= 3) {
                int slope = 3 - (int) Math.floor(Math.abs(v) + 0.5);
                return h == slope ? Part.TENT : Part.NONE;
            }
            // Crates on the side.
            if (u >= -1.5 && u < -1.5 + crates && v >= 2.5 && v < 3.5 && h >= 1 && h <= (u < -0.5 ? 2 : 1)) {
                return Part.BARREL;
            }
            // A log to sit on.
            if (u >= -3.5 && u < -2.5 && Math.abs(v) < 1.5 && h == 1) {
                return Part.SEAT_LOG;
            }
            return Part.NONE;
        }
    }

    private Feature camp(SplittableRandom random, Site site) {
        if (!flat(site.x + 0.5, site.z + 0.5, 6, site.floor, 0) || headroom(site.x + 0.5, site.z + 0.5, 6, site.floor, 5) < 4) {
            return null;
        }
        Camp c = new Camp();
        c.cx = site.x;
        c.cz = site.z;
        c.floor = site.floor;
        double ang = random.nextDouble() * Math.PI * 2;
        c.cos = Math.cos(ang);
        c.sin = Math.sin(ang);
        c.crates = 1 + random.nextInt(3);
        // Beside the fire, on the side away from the crates: u -1, v -2.5.
        c.potX = c.cx + (int) Math.round(-1.0 * c.cos + 2.5 * c.sin);
        c.potZ = c.cz + (int) Math.round(-1.0 * c.sin - 2.5 * c.cos);
        c.salt = random.nextLong();
        c.x0 = site.x - 7;
        c.x1 = site.x + 7;
        c.z0 = site.z - 7;
        c.z1 = site.z + 7;
        c.d0 = site.floor - 4;
        c.d1 = site.floor;
        return c;
    }

    // ---------------------------------------------------------------- orientation

    /** Local offset (u east, v south in the feature's own frame) of a world offset, for a feature turned {@code turns} quarters clockwise. */
    static int[] local(int dx, int dz, int turns) {
        int u = dx;
        int v = dz;
        for (int k = 0; k < (turns & 3); k++) {
            int t = u;
            u = v;
            v = -t;
        }
        return new int[] {u, v};
    }

    /** World offset of a local offset (u, v) of a feature turned {@code turns} quarters: the inverse of {@link #local}. */
    static int[] worldOf(int u, int v, int turns) {
        int x = u;
        int z = v;
        for (int k = 0; k < (turns & 3); k++) {
            int t = x;
            x = -z;
            z = t;
        }
        return new int[] {x, z};
    }

    // ---------------------------------------------------------------- small trees

    /** A small tree of the meadows: oak (round crown), birch (narrow crown) or spruce (cone). */
    public static final class Tree extends Feature {
        int cx;
        int cz;
        int floor;
        int trunk;
        int species;
        double crown;
        long salt;

        Tree() {
            super(Kind.TREE);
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
            if (species == 3) {
                return jungle(x, h, z, dx, dz);
            }
            if (dx == 0 && dz == 0 && h >= 1 && h <= trunk) {
                return species == 1 ? Part.LOG_BIRCH : species == 2 ? Part.LOG_SPRUCE : Part.LOG_OAK;
            }
            double dist = Math.sqrt(dx * dx + dz * dz);
            Part leaves = species == 1 ? Part.LEAVES_BIRCH : species == 2 ? Part.LEAVES_SPRUCE : Part.LEAVES_OAK;
            double ragged = hash(salt, x, d, z);
            if (species == 2) {
                // Cone from a third of the trunk up to one above its top.
                int from = Math.max(2, trunk / 3);
                if (h < from || h > trunk + 1) {
                    return Part.NONE;
                }
                double r = crown * (trunk + 1 - h) / (double) (trunk + 1 - from) + 0.4;
                if ((h - from) % 2 == 1) {
                    r *= 0.7;
                }
                return dist <= r && !(dist > r - 0.8 && ragged < 0.3) ? leaves : Part.NONE;
            }
            double centre = trunk - 0.5;
            double dh = (h - centre) / (species == 1 ? 2.2 : 1.7);
            double e = (dist / crown) * (dist / crown) + dh * dh;
            if (h < trunk - 2 || e > 1.0) {
                return Part.NONE;
            }
            return e > 0.7 && ragged < 0.35 ? Part.NONE : leaves;
        }

        /** A jungle tree: mossy trunk on buttress roots, a broad flat crown, a second clump lower down, vines on the trunk. */
        private Part jungle(int x, int h, int z, int dx, int dz) {
            int adx = Math.abs(dx);
            int adz = Math.abs(dz);
            if (dx == 0 && dz == 0 && h >= 1 && h <= trunk) {
                return hash(salt + 1, x, h, z) < 0.1 ? Part.MOSS_BLOCK : Part.LOG_JUNGLE;
            }
            // Buttress roots: the four sides at the foot, higher on the tall trees.
            if (adx + adz == 1 && h >= 1 && h <= (trunk >= 13 ? 3 : 2) && hash(salt + 2, x, 0, z) < 0.8) {
                return Part.WOOD_JUNGLE;
            }
            if (leafy(dx, h, dz)) {
                double ragged = hash(salt, x, h, z);
                return ragged < 0.12 ? Part.NONE : Part.LEAVES_JUNGLE;
            }
            // Vines on the trunk under the crown, facing it.
            if (adx + adz == 1 && h >= 3 && h < trunk - 2 && hash(salt + 3, x, h / 3, z) < 0.45) {
                return dx == -1 ? Part.VINE_E : dx == 1 ? Part.VINE_W : dz == -1 ? Part.VINE_S : Part.VINE_N;
            }
            return Part.NONE;
        }

        private boolean leafy(int dx, int h, int dz) {
            double dist2 = dx * dx + dz * dz;
            // Crown: a flattened dome around the top of the trunk.
            double dh = (h - trunk) / 2.0;
            if (dist2 / (crown * crown) + dh * dh <= 1.0 && h >= trunk - 1) {
                return true;
            }
            // A side clump halfway up, on the side given by the salt.
            int side = (int) Math.floorMod(salt, 4);
            int ox = side == 0 ? 2 : side == 1 ? -2 : 0;
            int oz = side == 2 ? 2 : side == 3 ? -2 : 0;
            int ch = trunk * 2 / 3;
            double sx = dx - ox;
            double sz = dz - oz;
            double sh = (h - ch) / 1.2;
            return trunk >= 10 && (sx * sx + sz * sz) / 3.2 + sh * sh <= 1.0 && h >= ch;
        }
    }

    private Feature jungleTree(SplittableRandom random, Site site) {
        Tree t = new Tree();
        t.species = 3;
        t.trunk = 8 + random.nextInt(9);
        t.crown = 3.0 + random.nextDouble() * 1.8;
        if (!flat(site.x + 0.5, site.z + 0.5, 1.5, site.floor, 0)
                || headroom(site.x + 0.5, site.z + 0.5, t.crown + 0.5, site.floor, t.trunk + 3) < t.trunk + 3) {
            return null;
        }
        t.cx = site.x;
        t.cz = site.z;
        t.floor = site.floor;
        t.salt = random.nextLong();
        int reach = (int) Math.ceil(t.crown + 0.5);
        t.x0 = site.x - reach;
        t.x1 = site.x + reach;
        t.z0 = site.z - reach;
        t.z1 = site.z + reach;
        t.d0 = site.floor - t.trunk - 3;
        t.d1 = site.floor - 1;
        return t;
    }

    private Feature tree(SplittableRandom random, Site site) {
        Tree t = new Tree();
        double roll = random.nextDouble();
        t.species = site.tier.zone == EdgeTerrain.Zone.TRUNKS ? (roll < 0.6 ? 2 : 0) : roll < 0.5 ? 0 : roll < 0.8 ? 1 : 2;
        t.trunk = switch (t.species) {
            case 1 -> 5 + random.nextInt(3);
            case 2 -> 6 + random.nextInt(4);
            default -> 4 + random.nextInt(3);
        };
        t.crown = switch (t.species) {
            case 1 -> 1.6 + random.nextDouble() * 0.5;
            case 2 -> 2.2 + random.nextDouble() * 0.8;
            default -> 2.2 + random.nextDouble() * 0.8;
        };
        if (!flat(site.x + 0.5, site.z + 0.5, 1.2, site.floor, 0)
                || headroom(site.x + 0.5, site.z + 0.5, t.crown + 0.5, site.floor, t.trunk + 3) < t.trunk + 3) {
            return null;
        }
        t.cx = site.x;
        t.cz = site.z;
        t.floor = site.floor;
        t.salt = random.nextLong();
        int reach = (int) Math.ceil(t.crown + 0.5);
        t.x0 = site.x - reach;
        t.x1 = site.x + reach;
        t.z0 = site.z - reach;
        t.z1 = site.z + reach;
        t.d0 = site.floor - t.trunk - 2;
        t.d1 = site.floor - 1;
        return t;
    }

    // ---------------------------------------------------------------- huts

    /**
     * A small explorers' hut, square to the compass: a cobblestone footing, plank walls on log corners, a gable roof of
     * stairs, a door, a lantern, a workbench and a barrel. Half of them are ruins: no door, broken walls and roof,
     * cobwebs, moss on the floor.
     */
    public static final class Hut extends Feature {
        int cx;
        int cz;
        int floor;
        int hu;
        int hv;
        boolean ruined;
        long salt;

        Hut() {
            super(Kind.HUT);
        }

        public boolean ruined() {
            return ruined;
        }

        @Override
        public int[] relic() {
            int[] w = worldOf(-hu + 1, hv - 1, turns);
            return new int[] {cx + w[0], floor - 1, cz + w[1]};
        }

        @Override
        public int[] spot() {
            return new int[] {cx, floor - 1, cz};
        }

        @Override
        public Part at(int x, int d, int z) {
            int[] l = local(x - cx, z - cz, turns);
            int u = l[0];
            int v = l[1];
            int h = floor - d;
            int au = Math.abs(u);
            int av = Math.abs(v);
            if (au > hu + 1 || av > hv || h < 0) {
                return Part.NONE;
            }
            double broken = hash(salt, u, h, v);
            int roofBase = 4;
            // Roof: stairs down both sides, a slab on the ridge, overhanging the walls by one.
            int rise = hu + 1 - au;
            int roofRow = roofBase + rise;
            if (h == roofRow) {
                if (ruined && hash(salt, u / 2, 7, v / 2) < 0.5) {
                    return Part.NONE;
                }
                return u == 0 ? Part.ROOF_TOP : u < 0 ? Part.ROOF_E : Part.ROOF_W;
            }
            if (au > hu) {
                return Part.NONE;
            }
            boolean wallU = au == hu;
            boolean wallV = av == hv;
            if (h == 0) {
                return wallU || wallV ? Part.COBBLE : ruined && broken < 0.4 ? Part.MOSS_BLOCK : Part.PLANKS;
            }
            // Gable ends under the roof.
            if (h >= roofBase && h < roofRow) {
                if (wallU) {
                    return ruined && broken < 0.45 ? Part.CLEAR : Part.PLANKS;
                }
                if (!wallV) {
                    return ruined || h != roofRow - 1 || u != 0 || v != 0 ? Part.CLEAR : Part.LANTERN_HANGING;
                }
                return ruined && broken < 0.45 ? Part.CLEAR : Part.PLANKS;
            }
            if (h > roofRow) {
                return Part.NONE;
            }
            if (wallU || wallV) {
                // The door in the middle of the south wall, a window in each side wall.
                if (wallV && v > 0 && u == 0 && h <= 2) {
                    return ruined ? Part.CLEAR : h == 1 ? Part.DOOR_LOWER : Part.DOOR_UPPER;
                }
                if (wallU && v == 0 && h == 2) {
                    return Part.CLEAR;
                }
                if (ruined && h >= 2 && broken < 0.35) {
                    return Part.CLEAR;
                }
                if (wallU && wallV) {
                    return Part.LOG_SPRUCE;
                }
                return h == 1 ? (broken < 0.5 ? Part.MOSSY_COBBLE : Part.COBBLE) : Part.PLANKS;
            }
            // Inside.
            if (h == 1 && u == hu - 1 && v == -hv + 1) {
                return ruined ? Part.BARREL : Part.WORKBENCH;
            }
            if (h == 1 && u == -hu + 1 && v == -hv + 1) {
                return Part.BARREL;
            }
            if (h == 1 && u == -hu + 1 && v == hv - 1) {
                return Part.POT;
            }
            if (ruined && h == 3 && broken < 0.12) {
                return Part.COBWEB;
            }
            if (ruined && h == 1 && broken > 0.75) {
                return Part.MOSS_CARPET;
            }
            return Part.CLEAR;
        }
    }

    private Feature hut(SplittableRandom random, Site site) {
        Hut hut = new Hut();
        hut.hu = 2 + random.nextInt(2);
        hut.hv = 3;
        double reach = Math.hypot(hut.hu + 1.5, hut.hv + 0.5);
        if (!flat(site.x + 0.5, site.z + 0.5, reach, site.floor, 0)
                || headroom(site.x + 0.5, site.z + 0.5, reach, site.floor, 9) < 4 + hut.hu + 3) {
            return null;
        }
        hut.cx = site.x;
        hut.cz = site.z;
        hut.floor = site.floor;
        hut.turns = random.nextInt(4);
        hut.ruined = random.nextBoolean();
        hut.salt = random.nextLong();
        int r = (int) Math.ceil(reach);
        hut.x0 = site.x - r;
        hut.x1 = site.x + r;
        hut.z0 = site.z - r;
        hut.z1 = site.z + r;
        hut.d0 = site.floor - 4 - hut.hu - 2;
        hut.d1 = site.floor;
        return hut;
    }

    // ---------------------------------------------------------------- stone arches

    /** A natural arch of stone over a floor: a ring of rock (half an ellipse) on two feet, moss on its back. */
    public static final class Arch extends Feature {
        double cx;
        double cz;
        int floor;
        double cos;
        double sin;
        double span;
        double rise;
        double ring;
        double thick;
        Part rock;
        long salt;

        Arch() {
            super(Kind.ARCH);
        }

        @Override
        public int[] spot() {
            return new int[] {(int) Math.floor(cx), floor - 1, (int) Math.floor(cz)};
        }

        boolean inside(double u, double h, double v) {
            if (Math.abs(v) > thick / 2 + 0.6 * (hash(salt, (int) Math.floor(u), (int) Math.floor(h), 3) - 0.5)) {
                return false;
            }
            double hh = Math.max(0.0, h);
            double outer = (u / (span + ring)) * (u / (span + ring)) + (hh / (rise + ring)) * (hh / (rise + ring));
            double inner = (u / span) * (u / span) + (hh / rise) * (hh / rise);
            return outer <= 1.0 && (inner >= 1.0 || h < 0);
        }

        @Override
        public Part at(int x, int d, int z) {
            double px = x + 0.5 - cx;
            double pz = z + 0.5 - cz;
            double u = px * cos + pz * sin;
            double v = -px * sin + pz * cos;
            int h = floor - d;
            if (h < -1) {
                return Part.NONE;
            }
            double hc = h + 0.5;
            // The feet go one row into the ground; nothing of the arch hangs between them below its ring.
            if (h <= 0 && Math.abs(u) < span) {
                return Part.NONE;
            }
            if (!inside(u, hc, v)) {
                return Part.NONE;
            }
            if (!inside(u, hc + 1, v)) {
                return hash(salt, x, d, z) < 0.75 ? Part.MOSS_BLOCK : Part.GRASS_BLOCK;
            }
            double m = hash(salt, x, d / 2, z);
            return m < 0.15 ? Part.MOSSY_COBBLE : m < 0.3 ? Part.ANDESITE : rock;
        }
    }

    private Feature arch(SplittableRandom random, Site site) {
        Arch a = new Arch();
        a.span = (4 + random.nextDouble() * 3.5) * Math.max(0.8, scale);
        a.rise = 5 + random.nextDouble() * 5;
        a.ring = 2 + random.nextDouble() * 1.5;
        a.thick = 2 + random.nextDouble() * 1.5;
        double cx = site.x + 0.5;
        double cz = site.z + 0.5;
        double reach = a.span + a.ring;
        int top = (int) Math.ceil(a.rise + a.ring) + 2;
        if (!flat(cx, cz, reach, site.floor, 1) || headroom(cx, cz, reach, site.floor, top) < top) {
            return null;
        }
        double ang = frame.theta0() + site.a + Math.PI / 2 + (random.nextDouble() - 0.5) * 1.2;
        a.cx = cx;
        a.cz = cz;
        a.floor = site.floor;
        a.cos = Math.cos(ang);
        a.sin = Math.sin(ang);
        a.rock = ROCKS[random.nextInt(ROCKS.length)];
        a.salt = random.nextLong();
        int r = (int) Math.ceil(reach) + 1;
        a.x0 = (int) Math.floor(cx) - r;
        a.x1 = (int) Math.floor(cx) + r;
        a.z0 = (int) Math.floor(cz) - r;
        a.z1 = (int) Math.floor(cz) + r;
        a.d0 = site.floor - top;
        a.d1 = site.floor + 1;
        return a;
    }

    // ---------------------------------------------------------------- lakes

    /**
     * A small lake at the foot of a cliff: a basin two rows deep fed by a spring that falls from a notch in the cliff,
     * seagrass and lily pads, and a little plank landing stage on posts reaching into the water.
     */
    public static final class Lake extends Feature {
        final Set<Long> water = new HashSet<>();
        final Set<Long> falling = new HashSet<>();
        final Set<Long> seagrass = new HashSet<>();
        final Set<Long> lily = new HashSet<>();
        final Set<Long> spray = new HashSet<>();
        final Set<Long> cleared = new HashSet<>();
        final Set<Long> banks = new HashSet<>();
        final Set<Long> deck = new HashSet<>();
        final Set<Long> posts = new HashSet<>();
        int[] foot;
        private boolean sized;

        Lake() {
            super(Kind.LAKE);
        }

        @Override
        public int[] spot() {
            return foot;
        }

        /** Every water block (sources, falling, seagrass, waterlogged posts), packed. */
        public Set<Long> wet() {
            Set<Long> all = new HashSet<>(water);
            all.addAll(falling);
            all.addAll(seagrass);
            all.addAll(posts);
            return all;
        }

        @Override
        public Part at(int x, int d, int z) {
            long k = pack(x, d, z);
            if (posts.contains(k)) {
                return Part.POST;
            }
            if (seagrass.contains(k)) {
                return Part.SEAGRASS;
            }
            if (water.contains(k)) {
                return Part.WATER;
            }
            if (falling.contains(k)) {
                return Part.FALLING_WATER;
            }
            if (deck.contains(k)) {
                return Part.PLANKS;
            }
            if (spray.contains(k)) {
                return Part.SPRAY;
            }
            if (lily.contains(k)) {
                return Part.LILY_PAD;
            }
            if (banks.contains(k)) {
                return banks.contains(pack(x, d - 1, z)) ? Part.DIRT : Part.GRASS_BLOCK;
            }
            return cleared.contains(k) ? Part.CLEAR : Part.NONE;
        }

        void grow(int x, int d, int z) {
            if (!sized) {
                sized = true;
                x0 = x1 = x;
                z0 = z1 = z;
                d0 = d1 = d;
            }
            x0 = Math.min(x0, x);
            x1 = Math.max(x1, x);
            z0 = Math.min(z0, z);
            z1 = Math.max(z1, z);
            d0 = Math.min(d0, d);
            d1 = Math.max(d1, d);
        }
    }

    private Feature lake(SplittableRandom random, Site site) {
        // The cliff behind the floor: the first rock outwards at the row above the ground.
        double wall = Double.NaN;
        for (double rr = site.r; rr < site.r + 40; rr += 0.5) {
            if (edge.solid(frame.blockX(site.a, rr), site.floor - 1, frame.blockZ(site.a, rr))) {
                wall = rr;
                break;
            }
        }
        if (Double.isNaN(wall)) {
            return null;
        }
        double radius = (3 + random.nextDouble() * 3) * Math.max(0.8, scale);
        int fx = frame.blockX(site.a, wall - radius + 0.5);
        int fz = frame.blockZ(site.a, wall - radius + 0.5);
        int land = site.floor;
        if (ground(fx, fz, land, 0) != land) {
            return null;
        }
        Set<Long> poolBanks = new HashSet<>();
        Set<Long> cells = pool(fx, fz, land, radius, poolBanks);
        if (cells == null || cells.size() < 16) {
            return null;
        }
        // A spring in a notch of the cliff: a pool cell P beside the rock at row land - k, the cell W behind it held in
        // rock on its other three sides and below; the water falls from W's level down P into the lake.
        int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        int k = 6 + random.nextInt(10);
        int px = Integer.MIN_VALUE;
        int pz = 0;
        int wx = 0;
        int wz = 0;
        for (int tryK = k; tryK >= 4 && px == Integer.MIN_VALUE; tryK--) {
            int row = land - tryK;
            search:
            for (long c : cells) {
                int x = unpackX(c);
                int z = unpackZ(c);
                for (int dd = row; dd < land; dd++) {
                    if (edge.solid(x, dd, z)) {
                        continue search;
                    }
                }
                for (int[] s : sides) {
                    int nx = x + s[0];
                    int nz = z + s[1];
                    if (cells.contains(pack(nx, 0, nz)) || !edge.solid(nx, row, nz) || !edge.solid(nx, row + 1, nz)) {
                        continue;
                    }
                    boolean held = true;
                    for (int[] t : sides) {
                        int mx = nx + t[0];
                        int mz = nz + t[1];
                        if ((mx != x || mz != z) && !edge.solid(mx, row, mz)) {
                            held = false;
                        }
                    }
                    if (held) {
                        px = x;
                        pz = z;
                        wx = nx;
                        wz = nz;
                        k = tryK;
                        break search;
                    }
                }
            }
        }
        if (px == Integer.MIN_VALUE) {
            return null;
        }
        Lake lake = new Lake();
        lake.water.add(pack(wx, land - k, wz));
        lake.grow(wx, land - k, wz);
        for (int dd = land - k; dd < land; dd++) {
            lake.falling.add(pack(px, dd, pz));
        }
        for (long b : poolBanks) {
            lake.banks.add(b);
            lake.grow(unpackX(b), unpackD(b), unpackZ(b));
        }
        for (long c : cells) {
            int x = unpackX(c);
            int z = unpackZ(c);
            lake.water.add(pack(x, land, z));
            if (hash(0x5EA7L, x, land, z) < 0.3) {
                lake.seagrass.add(pack(x, land + 1, z));
            } else {
                lake.water.add(pack(x, land + 1, z));
            }
            int dist = Math.abs(x - px) + Math.abs(z - pz);
            if (dist == 1) {
                lake.spray.add(pack(x, land - 1, z));
            } else if (dist > 2 && hash(0x111BL, x, land, z) < 0.12) {
                lake.lily.add(pack(x, land - 1, z));
            } else if (!(x == px && z == pz)) {
                lake.cleared.add(pack(x, land - 1, z));
            }
            lake.cleared.add(pack(x, land - 2, z));
            lake.grow(x, land - 2, z);
            lake.grow(x, land + 1, z);
        }
        // Landing stage: from the shore cell nearest the shaft, two planks wide, out over the water.
        double a = frame.angle(fx, fz);
        double rf = frame.radius(fx, fz);
        int sx = Integer.MIN_VALUE;
        int sz = 0;
        for (double rr = rf; rr > rf - radius - 3; rr -= 0.5) {
            int x = frame.blockX(a, rr);
            int z = frame.blockZ(a, rr);
            if (!cells.contains(pack(x, 0, z))) {
                sx = x;
                sz = z;
                break;
            }
        }
        if (sx != Integer.MIN_VALUE) {
            int dx = Integer.signum(fx - sx);
            int dz = Integer.signum(fz - sz);
            if (Math.abs(fx - sx) >= Math.abs(fz - sz)) {
                dz = 0;
            } else {
                dx = 0;
            }
            int length = 0;
            int lx = sx;
            int lz = sz;
            for (int step = 1; step <= 5; step++) {
                int x = sx + dx * step;
                int z = sz + dz * step;
                int ox = x + dz;
                int oz = z + dx;
                if (!cells.contains(pack(x, 0, z)) || !cells.contains(pack(ox, 0, oz)) || (x == px && z == pz)
                        || (ox == px && oz == pz)) {
                    break;
                }
                lake.deck.add(pack(x, land - 1, z));
                lake.deck.add(pack(ox, land - 1, oz));
                lake.lily.remove(pack(x, land - 1, z));
                lake.lily.remove(pack(ox, land - 1, oz));
                lake.spray.remove(pack(x, land - 1, z));
                lake.spray.remove(pack(ox, land - 1, oz));
                lx = x;
                lz = z;
                length = step;
            }
            if (length >= 2) {
                for (int[] p : new int[][] {{lx, lz}, {lx + dz, lz + dx}}) {
                    for (int dd = land; dd <= land + 1; dd++) {
                        long key = pack(p[0], dd, p[1]);
                        lake.water.remove(key);
                        lake.seagrass.remove(key);
                        lake.posts.add(key);
                    }
                }
            } else {
                lake.deck.clear();
            }
        }
        lake.foot = new int[] {fx, land - 1, fz};
        return sealedLake(lake) ? lake : null;
    }

    /** Every source of the lake is held below and on its four sides by water, a post, a bank or untouched rock. */
    private boolean sealedLake(Lake lake) {
        Set<Long> wet = lake.wet();
        int[][] around = {{0, 1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}};
        for (long k : wet) {
            if (lake.posts.contains(k)) {
                continue;
            }
            int x = unpackX(k);
            int d = unpackD(k);
            int z = unpackZ(k);
            boolean source = !lake.falling.contains(k);
            for (int[] o : around) {
                if (!source && o[1] == 0) {
                    continue;
                }
                int nx = x + o[0];
                int nd = d + o[1];
                int nz = z + o[2];
                if (wet.contains(pack(nx, nd, nz))) {
                    continue;
                }
                Part part = lake.at(nx, nd, nz);
                if (part == Part.GRASS_BLOCK || part == Part.DIRT) {
                    continue;
                }
                if (part != Part.NONE || !edge.solid(nx, nd, nz)) {
                    return false;
                }
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- bivouacs (camps where one may sleep)

    /**
     * An explorers' bivouac: a lit campfire, a tent of cloth with a bed in it, a lantern, a barrel and a log to sit on.
     * It is a camp: a bed there holds the spawn point and rest brings cursed hearts back faster.
     */
    public static final class Bivouac extends Feature {
        int cx;
        int cz;
        int floor;
        long salt;

        Bivouac() {
            super(Kind.BIVOUAC);
        }

        @Override
        public int[] spot() {
            return new int[] {cx, floor - 1, cz};
        }

        @Override
        public int[] relic() {
            int[] w = worldOf(-1, -2, turns);
            return new int[] {cx + w[0], floor - 1, cz + w[1]};
        }

        /** Whether (x, d, z) lies in the camp (the ground around the fire and the tent, three rows up). */
        public boolean holds(int x, int d, int z) {
            return x >= x0 && x <= x1 && z >= z0 && z <= z1 && d >= floor - 4 && d <= floor;
        }

        @Override
        public Part at(int x, int d, int z) {
            int[] l = local(x - cx, z - cz, turns);
            int u = l[0];
            int v = l[1];
            int h = floor - d;
            if (h < 1 || h > 3) {
                return Part.NONE;
            }
            if (u == 0 && v == 0) {
                return h == 1 ? Part.CAMPFIRE_LIT : Part.NONE;
            }
            // Tent along u, behind the fire: cloth on a slope, open at both ends, a bed inside along its ridge.
            if (u >= 2 && u <= 5 && Math.abs(v) <= 2) {
                int slope = 3 - Math.abs(v);
                if (h == slope) {
                    return Part.TENT;
                }
                if (h > slope) {
                    return Part.NONE;
                }
                if (v == 0 && h == 1 && (u == 3 || u == 4)) {
                    return u == 3 ? Part.BED_FOOT : Part.BED_HEAD;
                }
                return Part.CLEAR;
            }
            if (u == -1 && v == 2 && h == 1) {
                return Part.LANTERN;
            }
            if (u == 1 && v == -2 && h == 1) {
                return Part.BARREL;
            }
            if (u == -1 && v == -2 && h == 1) {
                return Part.POT;
            }
            if (u == -2 && Math.abs(v) <= 1 && h == 1) {
                return Part.SEAT_LOG;
            }
            return Math.abs(u) <= 5 && Math.abs(v) <= 3 ? Part.CLEAR : Part.NONE;
        }
    }

    private Feature bivouac(SplittableRandom random, Site site) {
        if (!flat(site.x + 0.5, site.z + 0.5, 6, site.floor, 0) || headroom(site.x + 0.5, site.z + 0.5, 6, site.floor, 5) < 4) {
            return null;
        }
        Bivouac b = new Bivouac();
        b.cx = site.x;
        b.cz = site.z;
        b.floor = site.floor;
        b.turns = random.nextInt(4);
        b.salt = random.nextLong();
        b.x0 = site.x - 6;
        b.x1 = site.x + 6;
        b.z0 = site.z - 6;
        b.z1 = site.z + 6;
        b.d0 = site.floor - 4;
        b.d1 = site.floor;
        return b;
    }

    /** Whether (x, d, z) lies in a bivouac (a camp of the decor). */
    public boolean inBivouac(int x, int d, int z) {
        for (Feature f : inChunk(x >> 4, z >> 4)) {
            if (f instanceof Bivouac b && b.holds(x, d, z)) {
                return true;
            }
        }
        return false;
    }

    /** The bivouacs {x, d, z} (the air above the fire). */
    public List<int[]> bivouacs() {
        List<int[]> list = new ArrayList<>();
        for (Feature f : features) {
            if (f.kind == Kind.BIVOUAC) {
                list.add(f.spot());
            }
        }
        return list;
    }

    // ---------------------------------------------------------------- watchtowers

    /**
     * A ruined watchtower of the first explorers: a round shaft of stone bricks on a floor, a doorway, a ladder up the
     * inside to a plank floor at the top behind a broken parapet, where a pot still holds a relic.
     */
    public static final class Tower extends Feature {
        int cx;
        int cz;
        int floor;
        double radius;
        int top;
        long salt;

        Tower() {
            super(Kind.TOWER);
        }

        @Override
        public int[] spot() {
            return new int[] {cx, floor - 1, cz};
        }

        @Override
        public int[] relic() {
            int[] w = worldOf(0, 1, turns);
            return new int[] {cx + w[0], floor - top - 1, cz + w[1]};
        }

        @Override
        public Part at(int x, int d, int z) {
            int[] l = local(x - cx, z - cz, turns);
            int u = l[0];
            int v = l[1];
            int h = floor - d;
            double dist = Math.sqrt(u * u + v * v);
            if (dist > radius + 0.01 || h < 0 || h > top + 2) {
                return Part.NONE;
            }
            boolean wall = dist > radius - 1;
            double m = hash(salt, x, d, z);
            Part stone = m < 0.35 ? Part.MOSSY_BRICKS : m < 0.5 ? Part.BRICKS : m < 0.6 ? Part.MOSSY_COBBLE : Part.STONE_BRICKS;
            // Broken top: the wall falls away in a few bites from the parapet down.
            int broken = top + 2 - (int) Math.floor(hash(salt, (int) Math.floor(Math.atan2(v, u) * 2.5), 0, 0) * 5);
            if (wall) {
                boolean behindLadder = u == 0 && v < 0;
                if (h > (behindLadder ? top + 1 : Math.min(top + 2, broken))) {
                    return Part.NONE;
                }
                if (h == top + 2 && ((u + v) & 1) == 0) {
                    return Part.NONE; // crenels
                }
                if (v > 0 && u == 0 && h >= 1 && h <= 2) {
                    return Part.CLEAR; // doorway
                }
                if ((h == top - 3 || h == 5) && v == 0) {
                    return Part.CLEAR; // arrow slits
                }
                return stone;
            }
            if (h == 0) {
                return m < 0.5 ? Part.MOSSY_COBBLE : Part.COBBLE;
            }
            boolean ladder = u == 0 && v == -(int) Math.floor(radius - 1);
            if (ladder && h <= top) {
                return Part.LADDER;
            }
            if (h == top) {
                return Part.PLANKS;
            }
            if (h == top + 1 && u == 0 && v == 1) {
                return Part.POT;
            }
            if (h == top + 1 && u == 1 && v == 0) {
                return Part.LANTERN;
            }
            if (h < top && h >= 1 && m < 0.04) {
                return Part.COBWEB;
            }
            return Part.CLEAR;
        }
    }

    private Feature tower(SplittableRandom random, Site site) {
        Tower t = new Tower();
        t.radius = 3.3 + random.nextDouble() * 1.0;
        t.top = 9 + random.nextInt(7);
        double cx = site.x + 0.5;
        double cz = site.z + 0.5;
        if (!flat(cx, cz, t.radius + 1, site.floor, 0) || headroom(cx, cz, t.radius + 1, site.floor, t.top + 4) < t.top + 4) {
            return null;
        }
        t.cx = site.x;
        t.cz = site.z;
        t.floor = site.floor;
        t.turns = random.nextInt(4);
        t.salt = random.nextLong();
        int r = (int) Math.ceil(t.radius);
        t.x0 = site.x - r;
        t.x1 = site.x + r;
        t.z0 = site.z - r;
        t.z1 = site.z + r;
        t.d0 = site.floor - t.top - 3;
        t.d1 = site.floor;
        return t;
    }

    // ---------------------------------------------------------------- dig sites

    /**
     * An explorers' dig: a square pit sunk into the rock of a floor with a ladder down, a pot of relics left at the
     * bottom, fence posts with lanterns at the corners, barrels and a heap of spoil beside it.
     */
    public static final class Dig extends Feature {
        int cx;
        int cz;
        int floor;
        int depth;
        int barrels;
        long salt;

        Dig() {
            super(Kind.DIG);
        }

        @Override
        public int[] spot() {
            return new int[] {cx, floor - 1, cz};
        }

        @Override
        public int[] relic() {
            int[] w = worldOf(1, 1, turns);
            return new int[] {cx + w[0], floor + depth - 1, cz + w[1]};
        }

        @Override
        public Part at(int x, int d, int z) {
            int[] l = local(x - cx, z - cz, turns);
            int u = l[0];
            int v = l[1];
            int h = floor - d;
            int au = Math.abs(u);
            int av = Math.abs(v);
            if (au > 4 || av > 3) {
                return Part.NONE;
            }
            if (au <= 2 && av <= 2) {
                if (h > 0 || h < -depth + 1) {
                    return Part.NONE;
                }
                if (u == 0 && v == -2) {
                    return Part.LADDER;
                }
                if (h == -depth + 1 && u == 1 && v == 1) {
                    return Part.POT;
                }
                if (h == -depth + 1 && u == -1 && v == 1) {
                    return Part.LANTERN;
                }
                return Part.CLEAR;
            }
            if (h == 1 && au == 3 && av == 3) {
                return Part.FENCE;
            }
            if (h == 2 && au == 3 && av == 3) {
                return Part.LANTERN;
            }
            if (h == 1 && u == 4 && v >= -1 && v <= 1) {
                return Part.DIRT;
            }
            if (h == 2 && u == 4 && v == 0) {
                return Part.DIRT;
            }
            if (h == 1 && u == -4 && v >= -1 && v < -1 + barrels) {
                return Part.BARREL;
            }
            return Part.NONE;
        }
    }

    private Feature dig(SplittableRandom random, Site site) {
        Dig g = new Dig();
        g.depth = 3 + random.nextInt(3);
        double cx = site.x + 0.5;
        double cz = site.z + 0.5;
        if (!flat(cx, cz, 5.5, site.floor, 0) || headroom(cx, cz, 5.5, site.floor, 4) < 4) {
            return null;
        }
        // Rock all round and under the pit, so it is a hole in the floor and nothing else.
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dd = 0; dd <= g.depth; dd++) {
                    if (!edge.solid(site.x + dx, site.floor + dd, site.z + dz)) {
                        return null;
                    }
                }
            }
        }
        g.cx = site.x;
        g.cz = site.z;
        g.floor = site.floor;
        g.turns = random.nextInt(4);
        g.barrels = 1 + random.nextInt(3);
        g.salt = random.nextLong();
        g.x0 = site.x - 4;
        g.x1 = site.x + 4;
        g.z0 = site.z - 4;
        g.z1 = site.z + 4;
        g.d0 = site.floor - 3;
        g.d1 = site.floor + g.depth;
        return g;
    }

    /** Every pot of relics in layer 1 {x, d, z}: the caches and the pots left in the huts, camps, ruins, towers, digs. */
    public List<int[]> relics() {
        List<int[]> list = new ArrayList<>();
        for (Feature f : features) {
            int[] r = f.relic();
            if (r != null) {
                list.add(r);
            }
        }
        return list;
    }

    // ---------------------------------------------------------------- nests

    /**
     * A Hammerbeak nest on the edge of a floor: a bed of hay sunk into the ground, a rim of tangled roots
     * and one or two pale eggs (turtle eggs, which only hatch on sand).
     */
    public static final class Nest extends Feature {
        int cx;
        int cz;
        int floor;
        int eggs;
        double eggAngle;

        Nest() {
            super(Kind.NEST);
        }

        @Override
        public int[] spot() {
            return new int[] {cx, floor - 1, cz};
        }

        @Override
        public Part at(int x, int d, int z) {
            int h = floor - d;
            double px = x - cx;
            double pz = z - cz;
            double dist = Math.sqrt(px * px + pz * pz);
            if (h == 0 && dist <= 1.5) {
                return Part.HAY;
            }
            if (h == 1) {
                if (dist > 1.5 && dist <= 2.6) {
                    return Part.TWIGS;
                }
                for (int k = 0; k < eggs; k++) {
                    double phi = eggAngle + k * 2.4;
                    if (x == cx + (int) Math.round(Math.cos(phi)) && z == cz + (int) Math.round(Math.sin(phi))) {
                        return Part.EGG;
                    }
                }
            }
            return Part.NONE;
        }
    }

    private Feature nest(SplittableRandom random, Site site) {
        if (!flat(site.x + 0.5, site.z + 0.5, 2.6, site.floor, 0) || headroom(site.x + 0.5, site.z + 0.5, 3, site.floor, 4) < 4) {
            return null;
        }
        // On the lip: open air towards the shaft 3–8 blocks away, at the level of the floor and the row under it.
        boolean drop = false;
        double na = frame.angle(site.x, site.z);
        double nr = frame.radius(site.x, site.z);
        for (int k = 3; k <= 8 && !drop; k++) {
            int x = frame.blockX(na, nr - k);
            int z = frame.blockZ(na, nr - k);
            drop = !edge.solid(x, site.floor, z) && !edge.solid(x, site.floor + 1, z);
        }
        if (!drop) {
            return null;
        }
        Nest n = new Nest();
        n.cx = site.x;
        n.cz = site.z;
        n.floor = site.floor;
        n.eggs = 1 + random.nextInt(2);
        n.eggAngle = random.nextDouble() * Math.PI * 2;
        n.x0 = site.x - 3;
        n.x1 = site.x + 3;
        n.z0 = site.z - 3;
        n.z1 = site.z + 3;
        n.d0 = site.floor - 2;
        n.d1 = site.floor;
        return n;
    }

    // ---------------------------------------------------------------- caves

    /** A cave dug into the cliff at the back of a floor, its floor level with the terrace. */
    public static final class Cave extends Feature {
        double cx;
        double cz;
        int floor;
        double cos;
        double sin;
        double length;
        double width;
        int height;
        long salt;

        Cave() {
            super(Kind.CAVE);
        }

        @Override
        public int[] spot() {
            return new int[] {(int) Math.floor(cx), floor - 1, (int) Math.floor(cz)};
        }

        @Override
        public Part at(int x, int d, int z) {
            int h = floor - d;
            if (h < 1 || h > height) {
                return Part.NONE;
            }
            double px = x + 0.5 - cx;
            double pz = z + 0.5 - cz;
            double u = px * cos + pz * sin;
            double v = -px * sin + pz * cos;
            double rough = 0.85 + 0.3 * hash(salt, x >> 1, d >> 1, z >> 1);
            double q = (u * u) / (length * length) + (v * v) / (width * width) + Math.pow((h - 1.0) / height, 2) * 0.9;
            return q <= rough ? Part.AIR : Part.NONE;
        }
    }

    private Feature cave(SplittableRandom random, Site site) {
        // Walk outwards from the front of the floor to the cliff behind it.
        int floor = site.floor;
        double back = Double.NaN;
        for (double r = site.r + 2; r < site.r + 160 * scale; r += 1) {
            int x = frame.blockX(site.a, r);
            int z = frame.blockZ(site.a, r);
            EdgeTerrain.Column c = edge.column(x, z);
            if (!c.rock(floor)) {
                return null;
            }
            if (c.rock(floor - 2)) {
                back = r;
                break;
            }
        }
        if (Double.isNaN(back)) {
            return null;
        }
        Cave cave = new Cave();
        cave.length = 5 + random.nextDouble() * 7;
        cave.width = 2.5 + random.nextDouble() * 2.5;
        cave.height = 4 + random.nextInt(4);
        double centre = back + cave.length * 0.75;
        double ang = site.a + frame.theta0();
        cave.cx = frame.centerX() + Math.cos(ang) * centre;
        cave.cz = frame.centerZ() + Math.sin(ang) * centre;
        cave.cos = Math.cos(ang);
        cave.sin = Math.sin(ang);
        cave.floor = floor;
        // The rock over the cave must be thick enough to hold it.
        int x = (int) Math.floor(cave.cx);
        int z = (int) Math.floor(cave.cz);
        for (int h = 1; h <= cave.height + 3; h++) {
            if (!edge.solid(x, floor - h, z)) {
                return null;
            }
        }
        if (!edge.solid(x, floor, z)) {
            return null;
        }
        cave.salt = random.nextLong();
        double reach = Math.max(cave.length, cave.width) + 1;
        cave.x0 = (int) Math.floor(cave.cx - reach);
        cave.x1 = (int) Math.ceil(cave.cx + reach);
        cave.z0 = (int) Math.floor(cave.cz - reach);
        cave.z1 = (int) Math.ceil(cave.cz + reach);
        cave.d0 = floor - cave.height;
        cave.d1 = floor - 1;
        return cave;
    }

    // ---------------------------------------------------------------- relic caches

    /**
     * A relic cache: a hollow of 3×3×3 in the rock behind a floor, walled up by explorers long ago. Two blocks of
     * cobblestone in the face of the cliff give it away; behind them, a decorated pot holds a relic.
     */
    public static final class Cache extends Feature {
        int cx;
        int cz;
        /** The walking row of the floor in front (the bottom row of the hollow). */
        int feet;
        int fx;
        int fz;

        Cache() {
            super(Kind.CACHE);
        }

        @Override
        public int[] spot() {
            return new int[] {cx, feet, cz};
        }

        @Override
        public int[] relic() {
            return spot();
        }

        /** The two blocks of cobblestone in the face: x, z (rows feet and feet - 1). */
        public int[] face() {
            return new int[] {fx, fz};
        }

        @Override
        public Part at(int x, int d, int z) {
            if (x == fx && z == fz && (d == feet || d == feet - 1)) {
                return Part.COBBLE;
            }
            if (Math.abs(x - cx) <= 1 && Math.abs(z - cz) <= 1 && d <= feet && d >= feet - 2) {
                return x == cx && z == cz && d == feet ? Part.POT : Part.AIR;
            }
            return Part.NONE;
        }
    }

    private void planCaches(long seed, List<List<double[]>> ways) {
        SplittableRandom random = new SplittableRandom(seed);
        int placed = 0;
        // Beside the main ways first: one every so often along each path, in the back wall within reach.
        for (List<double[]> way : ways) {
            int here = 0;
            double walked = 0;
            double next = 10 + random.nextDouble() * 20;
            for (int i = 1; i < way.size() && here < CACHES_PER_WAY; i++) {
                double[] p = way.get(i - 1);
                double[] q = way.get(i);
                walked += Math.hypot((q[0] - p[0]) * q[1], q[1] - p[1]);
                if (walked < next) {
                    continue;
                }
                // Straight behind the path, or a few blocks to either side along the wall; else in the cliff under
                // the edge of the floor, seen from the floor below.
                boolean done = false;
                for (double side : new double[] {0, 4, -4, 8, -8, 12, -12, 16, -16}) {
                    Cache cache = cache(q[0] + side / q[1], q[1], (int) q[2], CACHE_REACH - 3.0);
                    if (cache == null) {
                        cache = below(q[0] + side / q[1], q[1], (int) q[2]);
                    }
                    if (cache == null) {
                        continue;
                    }
                    double dx = cache.cx + 0.5 - (frame.blockX(q[0], q[1]) + 0.5);
                    double dz = cache.cz + 0.5 - (frame.blockZ(q[0], q[1]) + 0.5);
                    if (dx * dx + dz * dz <= (CACHE_REACH - 1) * (CACHE_REACH - 1) && add(cache)) {
                        done = true;
                        break;
                    }
                }
                if (done) {
                    here++;
                    placed++;
                    next = walked + 8 + random.nextDouble() * 10;
                } else {
                    next = walked + 4;
                }
            }
        }
        // Then anywhere behind a floor of layer 1.
        for (int tries = 0; placed < CACHES && tries < 60000; tries++) {
            Site site = site(random, Kind.CACHE);
            if (site == null) {
                continue;
            }
            Cache cache = cache(site.a, site.r, site.floor - 1, 60 * scale);
            if (cache != null && add(cache)) {
                placed++;
            }
        }
    }

    /** A cache in the back wall behind the point (a, r) of a floor whose walking row is feet, or null. */
    /** A cache in the cliff under the edge of the floor at (a, r), opening on the floor below within reach. */
    private Cache below(double a, double r, int feet) {
        double front = r;
        while (front > r - 40 && edge.solid(frame.blockX(a, front), feet + 1, frame.blockZ(a, front))) {
            front -= 0.5;
        }
        if (front <= r - 40) {
            return null;
        }
        int x = frame.blockX(a, front - 1.5);
        int z = frame.blockZ(a, front - 1.5);
        for (int g = feet + 4; g <= feet + 11; g++) {
            if (edge.solid(x, g + 1, z) && !edge.solid(x, g, z) && !edge.solid(x, g - 1, z)) {
                // The cobblestone faces this floor: search the wall from a few blocks out in front of it.
                return cache(a, front - 6.0, g, 9.0);
            }
        }
        return null;
    }

    private Cache cache(double a, double r, int feet, double reach) {
        double face = Double.NaN;
        // Start past the path itself (it is up to 3 wide and the decor keeps 2 blocks from it).
        for (double rr = r + 3.5; rr <= r + reach; rr += 0.5) {
            int x = frame.blockX(a, rr);
            int z = frame.blockZ(a, rr);
            if (!edge.solid(x, feet + 1, z)) {
                return null; // the floor ends before the wall
            }
            if (edge.solid(x, feet, z) && edge.solid(x, feet - 1, z)) {
                face = rr;
                break;
            }
        }
        if (Double.isNaN(face)) {
            return null;
        }
        Cache cache = new Cache();
        cache.fx = frame.blockX(a, face);
        cache.fz = frame.blockZ(a, face);
        // The hollow two blocks behind the face block, so one block of rock walls it in on every side.
        double centre = face + 2.6;
        cache.cx = frame.blockX(a, centre);
        cache.cz = frame.blockZ(a, centre);
        cache.feet = feet;
        if (Math.max(Math.abs(cache.cx - cache.fx), Math.abs(cache.cz - cache.fz)) != 2) {
            return null;
        }
        // In front of the cobblestone: the floor, open to walk up to.
        int ox = frame.blockX(a, face - 1.0);
        int oz = frame.blockZ(a, face - 1.0);
        if (edge.solid(ox, feet, oz) || edge.solid(ox, feet - 1, oz) || !edge.solid(ox, feet + 1, oz)) {
            return null;
        }
        // Whole rock around the hollow (a shell of one block, corners aside) and between it and the face.
        for (int x = cache.cx - 2; x <= cache.cx + 2; x++) {
            for (int z = cache.cz - 2; z <= cache.cz + 2; z++) {
                boolean corner = Math.abs(x - cache.cx) == 2 && Math.abs(z - cache.cz) == 2;
                for (int d = feet - 3; d <= feet + 1; d++) {
                    boolean edgeRow = d == feet - 3 || d == feet + 1;
                    if (!corner && !(edgeRow && (Math.abs(x - cache.cx) == 2 || Math.abs(z - cache.cz) == 2))
                            && !edge.solid(x, d, z)) {
                        return null;
                    }
                }
            }
        }
        cache.x0 = Math.min(cache.cx - 1, cache.fx);
        cache.x1 = Math.max(cache.cx + 1, cache.fx);
        cache.z0 = Math.min(cache.cz - 1, cache.fz);
        cache.z1 = Math.max(cache.cz + 1, cache.fz);
        cache.d0 = feet - 2;
        cache.d1 = feet;
        return cache;
    }
}
