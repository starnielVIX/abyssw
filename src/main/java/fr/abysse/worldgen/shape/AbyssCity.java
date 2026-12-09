package fr.abysse.worldgen.shape;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.function.IntToDoubleFunction;

/**
 * Layer 6: the ruins of a gigantic city filling the Abyss wall to wall, from under the floor of
 * the Sea of Corpses (d 13,030) to the start of layer 7 (d 15,500).
 *
 * <p>The city is a stack of terraces, about 64 m apart: each terrace is a slab of rock carrying
 * streets (a grid of 20-block blocks, streets 4 wide on their north and west sides) and one
 * building per lot; most terraces are cut into bands that step down 4 m at a time along one
 * axis, with steps in every street crossing a step. The first terrace is the floor under the
 * elevator foot (feet at d 13,050), the last one the floor where layer 7 starts (feet at 15,500).
 * Between two terraces the way down is never marked: monumental stairs flying over the streets,
 * spiral stairs in round towers, sewers with ladders, towers fallen through collapses; every
 * terrace has at least one safe way down.
 *
 * <p>Pure function of the seed and the centre, like the rest of the shape: districts, buildings,
 * decay and crystals are drawn from hashes and noise, the ways down are planned once.
 */
public final class AbyssCity {
    /** First row of the city: under the rock floor of the sea. */
    public static final int TOP = IdoFront.FLOOR_BOTTOM;
    /** Feet on the first terrace (the floor of the elevator foot). */
    public static final int FIRST_FEET = IdoFront.FOOT_FEET;
    /** Feet on the last terrace, where the route of layer 7 starts. */
    public static final int LAST_FEET = 15500;
    static final int CELL = 20;
    static final int STREET = 4;
    /** Band of the stepped terraces, in cells. */
    static final int BAND = 8;
    static final int STEP = 4;
    static final int MAX_BAND = 2;
    /** Rock under the deepest band of a terrace. */
    static final int SLAB = 8;
    /** Rock under the flat terraces (first and last). */
    static final int FLAT_SLAB = 12;
    /** Rows under a terrace where chains and lanterns hang. */
    static final int LIGHT_BAND = 10;
    static final int INTERVALS = 38;
    /** Lanterns hang this far down at most. */
    private static final int CHAIN_MAX = 7;

    private final long seed;
    private final int cx;
    private final int cz;
    private final IntToDoubleFunction voidRadius;
    private final AbyssNoise noise;
    private final int count;
    private final int[] base;
    private final int[] under;
    /** Direction of the steps of each terrace: 0 +X, 1 -X, 2 +Z, 3 -Z, -1 flat. */
    private final int[] dir;
    private final short[] zone;
    private final CityLink[][] zoneLinks;
    private final List<CityLink> links = new ArrayList<>();
    private final Set<Long> claimed = new HashSet<>();
    private final Set<Long> camps = new HashSet<>();
    private final Map<Integer, int[]> campLots = new HashMap<>();
    private final int[] start;
    private final CityVillage village;

    AbyssCity(long abyssSeed, Frame frame, IntToDoubleFunction voidRadius, IdoFront front) {
        this.seed = AbyssNoise.mix(abyssSeed ^ 0x6369747921L);
        this.cx = (int) Math.round(frame.centerX());
        this.cz = (int) Math.round(frame.centerZ());
        this.voidRadius = voidRadius;
        this.noise = new AbyssNoise(AbyssNoise.mix(seed + 1));
        this.count = INTERVALS + 1;
        SplittableRandom random = new SplittableRandom(seed);
        double[] gaps = new double[INTERVALS];
        double sum = 0;
        for (int i = 0; i < INTERVALS; i++) {
            gaps[i] = 56 + random.nextDouble() * 16;
            sum += gaps[i];
        }
        this.base = new int[count];
        this.under = new int[count];
        this.dir = new int[count];
        double acc = 0;
        for (int k = 0; k < count; k++) {
            if (k > 0) {
                acc += gaps[k - 1] * (LAST_FEET - FIRST_FEET) / sum;
            }
            base[k] = k == count - 1 ? LAST_FEET : FIRST_FEET + (int) Math.round(acc);
            if (k == 0 || k == count - 1) {
                dir[k] = -1;
            } else {
                int d;
                do {
                    d = random.nextInt(4);
                } while (d == dir[k - 1]);
                dir[k] = d;
            }
            under[k] = base[k] + (dir[k] < 0 ? FLAT_SLAB : STEP * MAX_BAND + SLAB);
        }
        this.zone = new short[under[count - 1] - TOP + 1];
        for (int k = 0; k < count; k++) {
            for (int d = ceiling(k); d <= under[k]; d++) {
                zone[d - TOP] = (short) k;
            }
        }
        // Where the route of layer 7 starts: on the last terrace, against the wall under the Front.
        double rs = voidRadius.applyAsDouble(LAST_FEET) + 2.0;
        this.start = new int[] {frame.blockX(0.0, rs) - cx, LAST_FEET, frame.blockZ(0.0, rs) - cz};
        claimAround(count - 1, start[0], start[2], 40);
        claimFront(frame, front);
        // The living city of the Narehates: on the middle terrace, a third of the way to the wall.
        int vk = count / 2;
        double va = random.nextDouble() * Math.PI * 2;
        double vr = Math.min(voidRadius.applyAsDouble(base[vk]), voidRadius.applyAsDouble(under[vk])) * 0.3;
        this.village = new CityVillage(vk, Math.floorDiv((int) Math.floor(vr * Math.cos(va)), CELL),
                Math.floorDiv((int) Math.floor(vr * Math.sin(va)), CELL), random.nextLong());
        for (int i = -CityVillage.HALF - 1; i <= CityVillage.HALF + 1; i++) {
            for (int j = -CityVillage.HALF - 1; j <= CityVillage.HALF + 1; j++) {
                claimed.add(key(vk, village.ci + i, village.cj + j));
            }
        }
        plan(random, frame);
        this.zoneLinks = new CityLink[count][];
        for (int k = 0; k < count; k++) {
            List<CityLink> list = new ArrayList<>();
            for (CityLink link : links) {
                if (link.d1 >= ceiling(k) && link.d0 <= under[k]) {
                    list.add(link);
                }
            }
            zoneLinks[k] = list.toArray(new CityLink[0]);
        }
    }

    // ---------------------------------------------------------------- planning

    private static long key(int level, int ci, int cj) {
        return ((long) level << 42) ^ ((long) (ci & 0x1FFFFF) << 21) ^ (cj & 0x1FFFFF);
    }

    private void claimAround(int level, int lx, int lz, int reach) {
        for (int ci = Math.floorDiv(lx - reach, CELL); ci <= Math.floorDiv(lx + reach, CELL); ci++) {
            for (int cj = Math.floorDiv(lz - reach, CELL); cj <= Math.floorDiv(lz + reach, CELL); cj++) {
                claimed.add(key(level, ci, cj));
            }
        }
    }

    /** The foot of the elevator and its walkway stand on the first terrace: their lots stay empty. */
    private void claimFront(Frame frame, IdoFront front) {
        int reach = (int) Math.ceil(voidRadius.applyAsDouble(FIRST_FEET)) + CELL;
        for (int ci = Math.floorDiv(-reach, CELL); ci <= Math.floorDiv(reach, CELL); ci++) {
            for (int cj = Math.floorDiv(-reach, CELL); cj <= Math.floorDiv(reach, CELL); cj++) {
                int x0 = cx + ci * CELL - 2;
                int z0 = cz + cj * CELL - 2;
                if (front.mayTouch(x0, z0, x0 + CELL + 3, z0 + CELL + 3, TOP, FIRST_FEET + 1)) {
                    claimed.add(key(0, ci, cj));
                }
            }
        }
    }

    private void plan(SplittableRandom random, Frame frame) {
        for (int k = 0; k < count - 1; k++) {
            int ways = 2 + random.nextInt(2);
            for (int i = 0; i < ways; i++) {
                for (int attempt = 0; attempt < (i == 0 ? 400 : 60); attempt++) {
                    CityLink.Type type = pickType(random, i == 0);
                    CityLink link = candidate(random, k, type);
                    if (link != null && accept(link, frame)) {
                        break;
                    }
                }
            }
            int collapses = random.nextInt(3);
            for (int i = 0; i < collapses; i++) {
                for (int attempt = 0; attempt < 30; attempt++) {
                    int[] cell = randomCell(random, k, 40);
                    CityLink link = new CityLink.Collapse(this, k, cell[0], cell[1], 5 + random.nextDouble() * 6, random.nextDouble() * 6.3);
                    if (accept(link, frame)) {
                        break;
                    }
                }
            }
        }
        // An explorers' camp every four terraces, on a free lot.
        for (int k = 2; k < count - 1; k += 4) {
            for (int attempt = 0; attempt < 200; attempt++) {
                int[] cell = randomCell(random, k, 50);
                if (!claimed.contains(key(k, cell[0], cell[1]))) {
                    camps.add(key(k, cell[0], cell[1]));
                    campLots.put(k, cell);
                    break;
                }
            }
        }
    }

    private static CityLink.Type pickType(SplittableRandom random, boolean safe) {
        int pick = random.nextInt(100);
        if (safe) {
            return pick < 40 ? CityLink.Type.STAIRS : pick < 75 ? CityLink.Type.SPIRAL : CityLink.Type.SEWER;
        }
        return pick < 30 ? CityLink.Type.STAIRS : pick < 55 ? CityLink.Type.SPIRAL : pick < 75 ? CityLink.Type.SEWER : CityLink.Type.FALLEN;
    }

    /** A random cell whose centre lies at least {@code margin} blocks inside the wall of terrace k. */
    private int[] randomCell(SplittableRandom random, int k, int margin) {
        double r = Math.min(voidRadius.applyAsDouble(base[k]), voidRadius.applyAsDouble(under[k])) - margin;
        double a = random.nextDouble() * Math.PI * 2;
        double rho = r * Math.sqrt(random.nextDouble());
        int lx = (int) Math.floor(rho * Math.cos(a));
        int lz = (int) Math.floor(rho * Math.sin(a));
        return new int[] {Math.floorDiv(lx, CELL), Math.floorDiv(lz, CELL)};
    }

    private CityLink candidate(SplittableRandom random, int k, CityLink.Type type) {
        int[] cell = randomCell(random, k, 60);
        int[][] axes = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        int[] axis = axes[random.nextInt(4)];
        return switch (type) {
            case STAIRS -> new CityLink.Stairs(this, k, cell[0], cell[1], axis[0], axis[1]);
            case SPIRAL -> new CityLink.Spiral(this, k, cell[0], cell[1]);
            case SEWER -> new CityLink.Sewer(this, k, cell[0], cell[1], axis[0], axis[1]);
            case FALLEN -> new CityLink.Fallen(this, k, cell[0] * CELL + 1, cell[1] * CELL + 1, axis[0], axis[1]);
            case COLLAPSE -> null;
        };
    }

    /** Keeps a link if it stays well inside the wall and clear of every lot already used. */
    private boolean accept(CityLink link, Frame frame) {
        double limit = Math.min(voidRadius.applyAsDouble(link.d0), voidRadius.applyAsDouble(link.d1)) - AbyssShape.WALL_AMPLITUDE - 6;
        for (int[] corner : new int[][] {{link.x0, link.z0}, {link.x0, link.z1}, {link.x1, link.z0}, {link.x1, link.z1}}) {
            if (Math.hypot(corner[0] + 0.5, corner[1] + 0.5) > limit) {
                return false;
            }
        }
        for (int[] c : link.claims) {
            for (int di = -1; di <= 1; di++) {
                for (int dj = -1; dj <= 1; dj++) {
                    if (claimed.contains(key(c[0], c[1] + di, c[2] + dj))) {
                        return false;
                    }
                }
            }
        }
        for (int[] c : link.claims) {
            claimed.add(key(c[0], c[1], c[2]));
        }
        links.add(link);
        return true;
    }

    // ---------------------------------------------------------------- terraces

    public int levels() {
        return count;
    }

    /** Feet on the middle band of terrace k. */
    public int feetBase(int k) {
        return base[k];
    }

    /** Last row of rock of terrace k. */
    public int under(int k) {
        return under[k];
    }

    /** First row of air of terrace k (under the terrace above, or under the floor of the sea). */
    public int ceiling(int k) {
        return k == 0 ? TOP : under[k - 1] + 1;
    }

    /** Last row of the city. */
    public int bottom() {
        return under[count - 1];
    }

    /** Terrace whose rows hold depth d, or -1 outside the city. */
    public int level(int d) {
        return d < TOP || d > bottom() ? -1 : zone[d - TOP];
    }

    /** Where the route of layer 7 starts {x, feet d, z}. */
    public int[] routeStart() {
        return new int[] {start[0] + cx, start[1], start[2] + cz};
    }

    /** Offset of the band of the column at {@code coord} along the stepping axis. */
    private static int offset(int coord, int sign) {
        int c = sign > 0 ? Math.floorDiv(coord - STREET, CELL) : Math.floorDiv(coord, CELL);
        int band = Math.floorDiv(c + BAND / 2, BAND);
        return sign * STEP * Math.max(-MAX_BAND, Math.min(MAX_BAND, band));
    }

    private int bandFeet(int k, int lx, int lz) {
        int d = dir[k];
        if (d < 0) {
            return base[k];
        }
        return base[k] + offset(d < 2 ? lx : lz, (d & 1) == 0 ? 1 : -1);
    }

    /** Feet on terrace k at the local column (lx, lz), steps of the streets included. */
    int feet(int k, int lx, int lz) {
        int d = dir[k];
        if (d < 0) {
            return base[k];
        }
        boolean xAxis = d < 2;
        int sign = (d & 1) == 0 ? 1 : -1;
        int coord = xAxis ? lx : lz;
        int o = offset(coord, sign);
        if (Math.floorMod(xAxis ? lz : lx, CELL) < STREET) {
            // Streets running across a step get stairs on the low side.
            for (int i = 1; i < STEP; i++) {
                int higher = offset(coord - sign * i, sign);
                if (higher < o) {
                    return base[k] + higher + i;
                }
            }
        }
        return base[k] + o;
    }

    /** Feet on terrace k at world column (x, z). */
    public int feetAt(int k, int x, int z) {
        return feet(k, x - cx, z - cz);
    }

    private boolean isClaimed(int k, int ci, int cj) {
        return claimed.contains(key(k, ci, cj));
    }

    CityLots.Lot lot(int k, int ci, int cj) {
        if (village.contains(k, ci, cj)) {
            return village.lot(ci, cj, cellHash(k, ci, cj));
        }
        int lotFeet = bandFeet(k, ci * CELL + STREET, cj * CELL + STREET);
        boolean camp = camps.contains(key(k, ci, cj));
        return CityLots.lot(seed, k, ci, cj, lotFeet - ceiling(k), isClaimed(k, ci, cj) && !camp, camp);
    }

    private long cellHash(int k, int ci, int cj) {
        return AbyssNoise.mix(seed ^ 0x6C616D70L ^ k * 0x9E3779B97F4A7C15L ^ ci * 0xC2B2AE3D27D4EB4FL ^ cj * 0x165667B19E3779F9L);
    }

    /** Length of the chain of the lantern of a crossing, or 0 when it has none. */
    private int lantern(int k, int ci, int cj) {
        long h = cellHash(k, ci, cj);
        return Math.floorMod(h, 3L) == 0 ? 2 + (int) Math.floorMod(h >>> 8, (long) (CHAIN_MAX - 1)) : 0;
    }

    /**
     * Part of the city at a block, or null outside its rows. Only meaningful inside the void (the
     * shape asks only there).
     */
    public CityPart at(int x, int d, int z) {
        int k = level(d);
        if (k < 0) {
            return null;
        }
        int lx = x - cx;
        int lz = z - cz;
        for (CityLink link : zoneLinks[k]) {
            if (link.contains(lx, d, lz)) {
                CityPart part = link.at(this, lx, d, lz);
                if (part != null) {
                    return part;
                }
            }
        }
        int f = feet(k, lx, lz);
        int px = Math.floorMod(lx, CELL);
        int pz = Math.floorMod(lz, CELL);
        boolean street = px < STREET || pz < STREET;
        if (d > f) {
            if (d > f + 1) {
                return CityPart.ROCK;
            }
            if (!street) {
                return CityPart.FLOOR;
            }
            int flat = bandFeet(k, lx, lz);
            if (f < flat) {
                int sign = (dir[k] & 1) == 0 ? 1 : -1;
                return dir[k] < 2 ? CityPart.stair(-sign, 0) : CityPart.stair(0, -sign);
            }
            return CityPart.PAVING;
        }
        int ci = Math.floorDiv(lx, CELL);
        int cj = Math.floorDiv(lz, CELL);
        boolean claim = isClaimed(k, ci, cj);
        int ceiling = ceiling(k);
        if (!street) {
            CityLots.Lot lot = lot(k, ci, cj);
            CityPart part = CityLots.part(lot, px - STREET, pz - STREET, f - d, x, d, z, noise, seed);
            if (part != CityPart.AIR) {
                return part;
            }
        } else if (village.contains(k, ci, cj)) {
            // Lanterns on posts at the crossings of the living city.
            if (px == 1 && pz == 1 && f - d <= 2) {
                return f - d == 2 ? CityPart.LANTERN : CityPart.POST;
            }
        } else if (!claim) {
            if (px == 2 && pz == 2 && k > 0) {
                int chain = lantern(k, ci, cj);
                if (chain > 0 && d < ceiling + chain) {
                    return CityPart.CHAIN;
                }
                if (chain > 0 && d == ceiling + chain) {
                    return CityPart.HANGING_LANTERN;
                }
            }
            if (d == f && f == bandFeet(k, lx, lz) && CityLots.pepper(seed, x, d, z) < 12) {
                return CityPart.RUBBLE;
            }
        }
        if (d == ceiling && !claim && CityLots.pepper(seed ^ 0x6C696368656EL, x, d, z) < 40) {
            return CityPart.GLOW_LICHEN;
        }
        return CityPart.AIR;
    }

    /**
     * Classifies a box of the city: ALL_VOID / ALL_ROCK only when exact, else MIXED. The box must
     * lie inside the void (the caller checks the wall).
     */
    public AbyssShape.Region classify(int x0, int z0, int x1, int z1, int d0, int d1) {
        int k = level(d0);
        if (k < 0 || level(d1) != k) {
            return AbyssShape.Region.MIXED;
        }
        int lx0 = x0 - cx;
        int lz0 = z0 - cz;
        int lx1 = x1 - cx;
        int lz1 = z1 - cz;
        for (CityLink link : zoneLinks[k]) {
            if (link.intersects(lx0, lz0, lx1, lz1, d0, d1)) {
                return AbyssShape.Region.MIXED;
            }
        }
        int maxFeet = Integer.MIN_VALUE;
        for (int lx = lx0; lx <= lx1; lx++) {
            for (int lz = lz0; lz <= lz1; lz++) {
                maxFeet = Math.max(maxFeet, feet(k, lx, lz));
            }
        }
        if (d0 >= maxFeet + 2) {
            return AbyssShape.Region.ALL_ROCK;
        }
        if (d0 <= ceiling(k) + LIGHT_BAND) {
            return AbyssShape.Region.MIXED;
        }
        int highest = Integer.MAX_VALUE;
        for (int ci = Math.floorDiv(lx0, CELL); ci <= Math.floorDiv(lx1, CELL); ci++) {
            for (int cj = Math.floorDiv(lz0, CELL); cj <= Math.floorDiv(lz1, CELL); cj++) {
                int lotFeet = bandFeet(k, ci * CELL + STREET, cj * CELL + STREET);
                CityLots.Lot lot = lot(k, ci, cj);
                // Streets of the cell may lie one band higher (a fallen stone on them counts).
                highest = Math.min(highest, Math.min(lotFeet - STEP, lotFeet - lot.top()));
            }
        }
        return d1 < highest ? AbyssShape.Region.ALL_VOID : AbyssShape.Region.MIXED;
    }

    /** Whether the block lies in the room of an explorers' camp of the city. */
    public boolean inCamp(int x, int d, int z) {
        int k = level(d);
        if (k < 0) {
            return false;
        }
        int lx = x - cx;
        int lz = z - cz;
        int ci = Math.floorDiv(lx, CELL);
        int cj = Math.floorDiv(lz, CELL);
        if (village.contains(k, ci, cj)) {
            return d <= feet(k, lx, lz);
        }
        if (!camps.contains(key(k, ci, cj))) {
            return false;
        }
        int px = Math.floorMod(lx, CELL) - STREET;
        int pz = Math.floorMod(lz, CELL) - STREET;
        return CityLots.inCampRoom(lot(k, ci, cj), px, pz, feet(k, lx, lz) - d);
    }

    /**
     * Chests in the box (world coordinates): {x, d, z, seed of the loot, 0 for relics of the ruins
     * or 1 for the chests of the dwellers of the living city}.
     */
    public List<long[]> chests(int x0, int z0, int x1, int z1, int d0, int d1) {
        List<long[]> found = new ArrayList<>();
        int k0 = Math.max(0, level(Math.max(d0, TOP)));
        int k1 = level(Math.min(d1, bottom()));
        if (d1 < TOP || d0 > bottom() || k1 < 0) {
            return found;
        }
        for (int k = k0; k <= k1; k++) {
            for (int ci = Math.floorDiv(x0 - cx, CELL); ci <= Math.floorDiv(x1 - cx, CELL); ci++) {
                for (int cj = Math.floorDiv(z0 - cz, CELL); cj <= Math.floorDiv(z1 - cz, CELL); cj++) {
                    CityLots.Lot lot = lot(k, ci, cj);
                    boolean dwellers = lot.kind() == CityLots.Kind.VILLAGE;
                    List<int[]> spots = dwellers ? new ArrayList<>(CityVillage.chests(lot)) : new ArrayList<>();
                    int[] relic = CityLots.chest(lot);
                    if (relic != null) {
                        spots.add(relic);
                    }
                    for (int[] chest : spots) {
                        int lx = ci * CELL + STREET + chest[0];
                        int lz = cj * CELL + STREET + chest[2];
                        int x = lx + cx;
                        int z = lz + cz;
                        int d = feet(k, lx, lz) - chest[1];
                        CityPart expected = dwellers ? CityPart.VILLAGE_CHEST : CityPart.CHEST;
                        if (x >= x0 && x <= x1 && z >= z0 && z <= z1 && d >= d0 && d <= d1 && at(x, d, z) == expected) {
                            found.add(new long[] {x, d, z, lot.hash() ^ chest[0] * 31L ^ chest[2], dwellers ? 1 : 0});
                        }
                    }
                }
            }
        }
        return found;
    }

    /** The ways down from terrace k (world coordinates of their entries and exits). */
    public List<int[]> ways(int k) {
        List<int[]> ways = new ArrayList<>();
        for (CityLink link : links) {
            if (link.level == k && link.entry != null) {
                ways.add(new int[] {link.type.ordinal(), link.entry[0] + cx, link.entry[1], link.entry[2] + cz,
                        link.exit[0] + cx, link.exit[1], link.exit[2] + cz});
            }
        }
        return ways;
    }

    /** Type names of {@link #ways}. */
    public static String wayName(int type) {
        return CityLink.Type.values()[type].name().toLowerCase(java.util.Locale.ROOT);
    }

    /** Camp of terrace k {x, feet d, z} (in front of its door), or null. */
    public int[] camp(int k) {
        int[] cell = campLots.get(k);
        if (cell == null) {
            return null;
        }
        CityLots.Lot lot = lot(k, cell[0], cell[1]);
        int lx = cell[0] * CELL + STREET + lot.x0() + lot.w() / 2;
        int lz = cell[1] * CELL + STREET + lot.z0() - 1;
        return new int[] {lx + cx, feet(k, lx, lz), lz + cz};
    }

    // ---------------------------------------------------------------- living city

    /** Terrace of the living city of the Narehates. */
    public int villageLevel() {
        return village.level;
    }

    /** Centre of the square of the living city {x, feet d, z}. */
    public int[] villageSquare() {
        return locate(village.level, village.ci, village.cj, 7, 10);
    }

    /** Whether the block lies in the living city (its lots and streets, from the ground up). */
    public boolean inVillage(int x, int d, int z) {
        int k = level(d);
        if (k != village.level) {
            return false;
        }
        int lx = x - cx;
        int lz = z - cz;
        return village.contains(Math.floorDiv(lx, CELL), Math.floorDiv(lz, CELL)) && d <= feet(k, lx, lz) + 1;
    }

    /** The dwellers of the living city: role, head of the bed, place of work (world coordinates, feet). */
    public List<CityVillage.Dweller> dwellers() {
        return village.dwellers((ci, cj, u, v) -> locate(village.level, ci, cj, u, v));
    }

    private int[] locate(int k, int ci, int cj, int u, int v) {
        int lx = ci * CELL + STREET + u;
        int lz = cj * CELL + STREET + v;
        return new int[] {lx + cx, feet(k, lx, lz), lz + cz};
    }

    List<CityLink> links() {
        return links;
    }

    int centerX() {
        return cx;
    }

    int centerZ() {
        return cz;
    }
}
