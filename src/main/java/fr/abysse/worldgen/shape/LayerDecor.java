package fr.abysse.worldgen.shape;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * PURE JAVA large decorations of the walls, planned once per world like the routes: jungle trees
 * growing out of the wall of layer 2 and turning up to the light, trees of the inverted forest
 * turning down into the void, and the giant cups of layer 4 (a long stem out of the wall, then
 * a bowl of hot water, some with a steam vent at the bottom), ruins of mills on shelves of the
 * cliffs of layer 1 (a broken tower and the remains of its wheel), abandoned huts on decks
 * hanging from the wall of the inverted forest.
 *
 * <p>Each decoration is a function of the global position, so it is written the same way in
 * every dimension that shows it. None comes closer than {@link #ROUTE_CLEARANCE} blocks to a
 * route piece.
 */
public final class LayerDecor {
    /** What a decoration puts at a block. */
    public enum Part {
        NONE,
        JUNGLE_LOG_X, JUNGLE_LOG_Y, JUNGLE_LOG_Z, JUNGLE_LEAVES,
        DARK_LOG_X, DARK_LOG_Y, DARK_LOG_Z, AZALEA_LEAVES, FLOWERING_AZALEA_LEAVES,
        CUP_STEM, CUP_BOWL, HOT_WATER, STEAM_VENT,
        RUIN_FLOOR, RUIN_WALL, RUIN_MOSSY, WHEEL,
        HUT_FLOOR, HUT_WALL, HUT_ROOF,
        /** Chest left in a mill ruin or a hut (one in two), with explorers' loot. */
        CHEST;

        public boolean solid() {
            return this != NONE && this != HOT_WATER && this != JUNGLE_LEAVES && this != AZALEA_LEAVES && this != FLOWERING_AZALEA_LEAVES;
        }
    }

    public enum Kind { JUNGLE_TREE, INVERTED_TREE, GIANT_CUP, MILL_RUIN, HUT }

    static final int ROUTE_CLEARANCE = 3;
    /** Height of a decoration cell along the wall (metres). */
    static final int CELL_HEIGHT = 20;
    /** Width of a decoration cell along the wall (blocks of arc). */
    static final double CELL_WIDTH = 24.0;

    /**
     * One decoration. {@code (ux, uz)} points from the wall into the void; the radial arm runs
     * from {@code r0} to {@code r1} at depth {@code dArm}, then the vertical part runs to
     * {@code dEnd} (smaller = up).
     */
    public record Feature(Kind kind, double cx, double cz, double ux, double uz, double r0, double r1, int dArm, int dEnd,
                          double armRadius, double crownA, double crownB, boolean vent, long salt,
                          int x0, int x1, int z0, int z1, int d0, int d1) {

        boolean contains(int x, int d, int z) {
            return x >= x0 && x <= x1 && z >= z0 && z <= z1 && d >= d0 && d <= d1;
        }

        /** Point of the arm at distance r from the centre of the Abyss. */
        double armX(double r) {
            return cx + ux * r;
        }

        double armZ(double r) {
            return cz + uz * r;
        }
    }

    private final long seed;
    private final List<Feature> features;
    private final Map<Long, int[]> index = new HashMap<>();

    public LayerDecor(long seed, AbyssShape shape) {
        this.seed = seed;
        this.features = plan(shape);
        Map<Long, List<Integer>> cells = new HashMap<>();
        for (int i = 0; i < features.size(); i++) {
            Feature f = features.get(i);
            for (int cx = f.x0 >> 4; cx <= f.x1 >> 4; cx++) {
                for (int cz = f.z0 >> 4; cz <= f.z1 >> 4; cz++) {
                    for (int cd = f.d0 >> 4; cd <= f.d1 >> 4; cd++) {
                        cells.computeIfAbsent(key(cx, cd, cz), k -> new ArrayList<>()).add(i);
                    }
                }
            }
        }
        cells.forEach((k, ids) -> index.put(k, ids.stream().mapToInt(Integer::intValue).toArray()));
    }

    private static long key(int cx, int cd, int cz) {
        return ((long) (cx & 0x3FFFFF) << 42) | ((long) (cd & 0xFFFFF) << 22) | (cz & 0x3FFFFF);
    }

    public List<Feature> features() {
        return features;
    }

    // ------------------------------------------------------------------------------ planning

    private long hash(long a, long b, long c) {
        long z = seed ^ 0x5DEECE66DL;
        z = mix(z + a * 0x9E3779B97F4A7C15L);
        z = mix(z + b * 0xC2B2AE3D27D4EB4FL);
        return mix(z + c * 0x165667B19E3779F9L);
    }

    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }

    private static double unit(long h, int k) {
        return (mix(h + k * 0x2545F4914F6CDD1DL) >>> 11) * 0x1.0p-53;
    }

    private record Band(Kind kind, int top, int bottom, double chance) {
    }

    private static final Band[] BANDS = {
            new Band(Kind.JUNGLE_TREE, 1380, 2080, 0.35),
            new Band(Kind.INVERTED_TREE, 2110, 2580, 0.55),
            new Band(Kind.GIANT_CUP, 7040, 11960, 0.22),
            new Band(Kind.MILL_RUIN, 260, 1300, 0.035),
            new Band(Kind.HUT, 2120, 2580, 0.05),
    };

    private List<Feature> plan(AbyssShape shape) {
        List<Feature> out = new ArrayList<>();
        AbyssLocation location = shape.location();
        for (Band band : BANDS) {
            for (int top = band.top; top < band.bottom; top += CELL_HEIGHT) {
                int dMid = top + CELL_HEIGHT / 2;
                double vr = shape.voidRadius(dMid);
                int n = Math.max(8, (int) Math.floor(2 * Math.PI * vr / CELL_WIDTH));
                for (int i = 0; i < n; i++) {
                    long h = hash(band.kind.ordinal(), top, i);
                    if (unit(h, 0) >= band.chance) {
                        continue;
                    }
                    double theta = (i + 0.15 + 0.7 * unit(h, 1)) * 2 * Math.PI / n;
                    int dArm = top + (int) (unit(h, 2) * CELL_HEIGHT);
                    Feature f = feature(band.kind, shape, location, theta, dArm, h);
                    if (f == null || f.d0 < band.top - 40 || f.d1 > band.bottom + 40) {
                        continue;
                    }
                    if (shape.routes().mayTouch(f.x0 - ROUTE_CLEARANCE, f.z0 - ROUTE_CLEARANCE, f.x1 + ROUTE_CLEARANCE,
                            f.z1 + ROUTE_CLEARANCE, f.d0 - ROUTE_CLEARANCE, f.d1 + ROUTE_CLEARANCE)) {
                        continue;
                    }
                    out.add(f);
                }
            }
        }
        return List.copyOf(out);
    }

    /** Distance from the centre where the void ends at this angle and depth (one fixed-point step). */
    static double wallRadius(AbyssShape shape, AbyssLocation location, double ux, double uz, int d) {
        double vr = shape.voidRadius(d);
        double r = vr;
        for (int k = 0; k < 2; k++) {
            int x = (int) Math.floor(location.centerX() + ux * r);
            int z = (int) Math.floor(location.centerZ() + uz * r);
            r = vr + AbyssShape.WALL_AMPLITUDE * shape.wallNoise(x, d, z);
        }
        return r;
    }

    private Feature feature(Kind kind, AbyssShape shape, AbyssLocation location, double theta, int dArm, long h) {
        double ux = Math.cos(theta);
        double uz = Math.sin(theta);
        double wall = wallRadius(shape, location, ux, uz, dArm);
        double r0 = wall + 4;
        double reach;
        int dEnd;
        double armRadius;
        double crownA;
        double crownB;
        boolean vent = false;
        switch (kind) {
            case JUNGLE_TREE -> {
                reach = 2 + unit(h, 3) * 3;
                dEnd = dArm - 9 - (int) (unit(h, 4) * 9);
                armRadius = unit(h, 5) < 0.5 ? 0.8 : 1.25;
                crownA = 3.5 + unit(h, 6) * 1.5;
                crownB = 2.5 + unit(h, 7);
            }
            case INVERTED_TREE -> {
                reach = 3 + unit(h, 3) * 4;
                dEnd = dArm + 8 + (int) (unit(h, 4) * 11);
                armRadius = unit(h, 5) < 0.6 ? 0.8 : 1.25;
                crownA = 3.5 + unit(h, 6) * 2;
                crownB = 2.0 + unit(h, 7);
            }
            case GIANT_CUP -> {
                crownA = 4 + Math.floor(unit(h, 6) * 5);
                crownB = 0;
                reach = crownA + 2 + unit(h, 3) * 4;
                dEnd = dArm - 3 - (int) (unit(h, 4) * 6);
                armRadius = unit(h, 5) < 0.5 ? 0.8 : 1.25;
                vent = unit(h, 8) < 0.5;
            }
            case MILL_RUIN -> {
                // Shelf 7 wide and 10 long; crownA = height of the broken tower.
                reach = 6;
                dEnd = dArm;
                armRadius = 3.5;
                crownA = 3 + Math.floor(unit(h, 6) * 4);
                crownB = 0;
            }
            case HUT -> {
                // Deck 7 wide; crownA = length of the post hanging under it.
                reach = 7;
                dEnd = dArm;
                armRadius = 3.5;
                crownA = 4 + Math.floor(unit(h, 6) * 5);
                crownB = 0;
            }
            default -> throw new IllegalStateException();
        }
        double r1 = wall - reach;
        double cx = location.centerX();
        double cz = location.centerZ();
        double spread = kind == Kind.MILL_RUIN || kind == Kind.HUT ? 5 : Math.max(crownA, armRadius) + 1;
        double ax0 = cx + ux * r0;
        double az0 = cz + uz * r0;
        double ax1 = cx + ux * r1;
        double az1 = cz + uz * r1;
        int x0 = (int) Math.floor(Math.min(ax0, ax1) - spread);
        int x1 = (int) Math.ceil(Math.max(ax0, ax1) + spread);
        int z0 = (int) Math.floor(Math.min(az0, az1) - spread);
        int z1 = (int) Math.ceil(Math.max(az0, az1) + spread);
        int d0;
        int d1;
        switch (kind) {
            case JUNGLE_TREE -> {
                d0 = (int) Math.floor(dEnd - crownB - 1);
                d1 = dArm + 1;
            }
            case INVERTED_TREE -> {
                d0 = dArm - 1;
                d1 = (int) Math.ceil(dEnd + 1 + crownB + 1);
            }
            case MILL_RUIN -> {
                d0 = dArm - (int) crownA - 1;
                d1 = dArm + 4;
            }
            case HUT -> {
                d0 = dArm - 5;
                d1 = dArm + (int) crownA + 1;
            }
            default -> {
                d0 = dEnd - 4;
                d1 = dArm + 1;
            }
        }
        return new Feature(kind, cx, cz, ux, uz, r0, r1, dArm, dEnd, armRadius, crownA, crownB, vent, h, x0, x1, z0, z1, d0, d1);
    }

    // ------------------------------------------------------------------------------- queries

    /** Conservative test: whether a decoration may change a block of the box (inclusive bounds). */
    public boolean mayTouch(int x0, int z0, int x1, int z1, int d0, int d1) {
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                for (int cd = d0 >> 4; cd <= d1 >> 4; cd++) {
                    int[] ids = index.get(key(cx, cd, cz));
                    if (ids == null) {
                        continue;
                    }
                    for (int id : ids) {
                        Feature f = features.get(id);
                        if (x1 >= f.x0 && x0 <= f.x1 && z1 >= f.z0 && z0 <= f.z1 && d1 >= f.d0 && d0 <= f.d1) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    /** What the decorations put at block (x, d, z). */
    public Part at(int x, int d, int z) {
        int[] ids = index.get(key(x >> 4, d >> 4, z >> 4));
        if (ids == null) {
            return Part.NONE;
        }
        Part best = Part.NONE;
        for (int id : ids) {
            Feature f = features.get(id);
            if (!f.contains(x, d, z)) {
                continue;
            }
            Part part = part(f, x, d, z);
            if (part != Part.NONE && (best == Part.NONE || (part.solid() && !best.solid()))) {
                best = part;
            }
        }
        return best;
    }

    private Part part(Feature f, int x, int d, int z) {
        double px = x + 0.5;
        double pz = z + 0.5;
        // Position along the arm (from the centre outwards) and distance from its line.
        double rx = px - f.cx;
        double rz = pz - f.cz;
        double along = rx * f.ux + rz * f.uz;
        double across = Math.abs(-rx * f.uz + rz * f.ux);
        double endX = f.armX(f.r1);
        double endZ = f.armZ(f.r1);
        double fromEnd = Math.hypot(px - endX, pz - endZ);
        boolean xMajor = Math.abs(f.ux) >= Math.abs(f.uz);
        return switch (f.kind) {
            case JUNGLE_TREE, INVERTED_TREE -> tree(f, x, d, z, along, across, fromEnd, xMajor);
            case GIANT_CUP -> cup(f, d, along, across, fromEnd, xMajor);
            case MILL_RUIN -> ruin(f, x, d, z, along, across);
            case HUT -> hut(f, x, d, z, along, across);
        };
    }

    /** Hash of a block of a decoration, in [0, 1). */
    private static double noise(Feature f, int x, int d, int z) {
        return unit(f.salt + x * 31L + z * 17L, d);
    }

    /**
     * Ruin of a mill on a stone shelf: a square tower open on the wall side, its walls broken to
     * different heights, and at the void end what is left of the wheel.
     */
    private Part ruin(Feature f, int x, int d, int z, double along, double across) {
        int floor = f.dArm;
        double centre = f.r1 + 3.0;
        if (chest(f, x, d, z, centre, 0.08)) {
            return Part.CHEST;
        }
        if (d == floor && along <= f.r0 && along >= f.r1 - 0.5 && across <= f.armRadius) {
            return noise(f, x, d, z) < 0.08 ? Part.NONE : Part.RUIN_FLOOR;
        }
        // Tower: 5 × 5 walls from the floor up, a door on the wall side.
        double a = Math.abs(along - centre);
        if (d < floor && d >= floor - f.crownA && Math.max(a, across) > 1.5 && Math.max(a, across) <= 2.5) {
            boolean door = along > centre && across <= 0.5 && d >= floor - 2;
            // Each column of the wall broke at its own height.
            int height = 1 + (int) (unit(f.salt + x * 13L + z * 7L, 0) * f.crownA);
            if (door || floor - d > height) {
                return Part.NONE;
            }
            return noise(f, x, d, z) < 0.45 ? Part.RUIN_MOSSY : Part.RUIN_WALL;
        }
        // Wheel: a broken ring of planks facing the void, half below the shelf.
        double w = Math.hypot(across, d + 0.5 - floor);
        if (along >= f.r1 - 1.5 && along < f.r1 - 0.5 && w <= 3.4 && (w >= 2.5 || across < 0.5)) {
            return noise(f, x, d, z) < 0.3 ? Part.NONE : Part.WHEEL;
        }
        return Part.NONE;
    }

    /**
     * Whether the block is the chest left in the middle of a ruin or hut: one block on the floor, at
     * the centre of the room, in one feature out of two, never over a hole of the floor.
     */
    private static boolean chest(Feature f, int x, int d, int z, double centre, double holes) {
        return d == f.dArm - 1 && unit(f.salt, 9) < 0.5
                && x == (int) Math.floor(f.armX(centre)) && z == (int) Math.floor(f.armZ(centre))
                && noise(f, x, f.dArm, z) >= holes;
    }

    /**
     * Abandoned hut on a plank deck hanging from the wall of the inverted forest: planks missing
     * in the deck, the walls and the roof, a door on the wall side, a post hanging under the void end.
     */
    private Part hut(Feature f, int x, int d, int z, double along, double across) {
        int floor = f.dArm;
        double centre = f.r1 + 3.5;
        if (chest(f, x, d, z, centre, 0.12)) {
            return Part.CHEST;
        }
        double n = noise(f, x, d, z);
        if (d == floor && along <= f.r0 && along >= f.r1 - 0.5 && across <= f.armRadius) {
            return n < 0.12 ? Part.NONE : Part.HUT_FLOOR;
        }
        double a = Math.abs(along - centre);
        double ring = Math.max(a, across);
        if (d < floor && d >= floor - 3 && ring > 1.5 && ring <= 2.5) {
            boolean door = along > centre && across <= 0.5 && d >= floor - 2;
            boolean window = across > 1.5 && a <= 0.5 && d == floor - 2;
            return door || window || n < 0.15 ? Part.NONE : Part.HUT_WALL;
        }
        if (d == floor - 4 && ring <= 2.5) {
            return n < 0.25 ? Part.NONE : Part.HUT_ROOF;
        }
        if (d > floor && d <= floor + f.crownA && Math.abs(along - (f.r1 + 0.5)) <= 0.5 && across <= 0.5) {
            return Part.DARK_LOG_Y;
        }
        return Part.NONE;
    }

    private Part tree(Feature f, int x, int d, int z, double along, double across, double fromEnd, boolean xMajor) {
        boolean jungle = f.kind == Kind.JUNGLE_TREE;
        // Arm: from inside the rock out to the elbow, one or two blocks thick.
        int armThickness = f.armRadius > 1 ? 2 : 1;
        if (along <= f.r0 && along >= f.r1 - 0.5 && across <= f.armRadius && d <= f.dArm && d > f.dArm - armThickness) {
            return jungle ? (xMajor ? Part.JUNGLE_LOG_X : Part.JUNGLE_LOG_Z) : (xMajor ? Part.DARK_LOG_X : Part.DARK_LOG_Z);
        }
        int up = Math.min(f.dArm, f.dEnd);
        int down = Math.max(f.dArm, f.dEnd);
        if (fromEnd <= f.armRadius && d >= up && d <= down) {
            return jungle ? Part.JUNGLE_LOG_Y : Part.DARK_LOG_Y;
        }
        // Crown around the end of the trunk: above it for a jungle tree, below for an inverted one.
        double crownD = jungle ? f.dEnd : f.dEnd + 1 + f.crownB * 0.5;
        double dd = (d + 0.5 - crownD) / f.crownB;
        double e = (fromEnd * fromEnd) / (f.crownA * f.crownA) + dd * dd;
        if (e <= 1.0) {
            double edge = unit(f.salt + x * 31L + z * 17L, d);
            if (e > 0.6 && edge < 0.35) {
                return Part.NONE;
            }
            if (jungle) {
                return Part.JUNGLE_LEAVES;
            }
            return edge > 0.8 ? Part.FLOWERING_AZALEA_LEAVES : Part.AZALEA_LEAVES;
        }
        return Part.NONE;
    }

    private Part cup(Feature f, int d, double along, double across, double fromEnd, boolean xMajor) {
        int floor = f.dEnd;
        double radius = f.crownA;
        if (d <= floor && d >= floor - 3 && fromEnd <= radius + 0.5) {
            if (d == floor) {
                return f.vent && fromEnd <= 0.7 ? Part.STEAM_VENT : Part.CUP_BOWL;
            }
            if (fromEnd > radius - 0.5) {
                return Part.CUP_BOWL;
            }
            return d >= floor - 2 ? Part.HOT_WATER : Part.NONE;
        }
        int armThickness = f.armRadius > 1 ? 2 : 1;
        if (along <= f.r0 && along >= f.r1 - 0.5 && across <= f.armRadius && d <= f.dArm && d > f.dArm - armThickness) {
            return Part.CUP_STEM;
        }
        if (fromEnd <= f.armRadius && d > floor && d <= f.dArm) {
            return Part.CUP_STEM;
        }
        return Part.NONE;
    }
}
