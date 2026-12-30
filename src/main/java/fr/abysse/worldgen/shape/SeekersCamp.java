package fr.abysse.worldgen.shape;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The Seekers' Camp (layer 2): a ball of moss about 40 blocks across hanging in the middle of the cavern of the
 * inverted forest, under the neck, from four great curved trunks rooted in the ceiling and from iron chains. Brass
 * portholes, telescopes, chimneys, antennas, balconies and a landing platform outside; inside, five floors joined by
 * a spiral stair round a central post and by a lift (a bubble column in a glass tube, upwards only): the landing hall
 * with the quartermaster's store and the artisan's workshop, the infirmary and the kitchen, the dormitory, the
 * cartographer's room and the chief's office, the observatory of the lookouts. Pure Java: the camp is drawn once per
 * world into a map of blocks (about 60,000), read chunk by chunk by the writer.
 * <p>
 * Local coordinates: x and z from the axis of the shaft, h = height above the centre of the ball (d = {@link #CENTRE}
 * - h).
 */
public final class SeekersCamp {
    /** Depth of the centre of the ball. */
    public static final int CENTRE = 2450;
    /** Radius of the ball (moss skin, bumps of up to {@link #BUMPS} outside it). */
    public static final double RADIUS = 19.5;
    static final double BUMPS = 2.0;
    /** Radius of the inside: the shell is about 3 blocks thick. */
    static final double INSIDE = 17.0;
    /** Heights of the five floors above the centre (the floor block; feet one row above). */
    public static final int[] FLOORS = {-14, -7, 0, 7, 13};
    /** The four doors of the landing hall face the four quarters of the frame's axes (x+, z+, x-, z-). */
    static final int[][] DOORS = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
    /** Lift: a bubble column at this local column, entered from the side facing the centre. */
    static final int LIFT_X = 5;
    static final int LIFT_Z = 5;

    /** What the camp puts at a block; {@code facing} 0..3 = south, west, north, east (Direction 2D data value). */
    public enum Part {
        MOSS, MOSS_CARPET, AZALEA_LEAVES, FLOWERING_AZALEA, HANGING_ROOTS, CAVE_VINES, CAVE_VINES_LIT,
        WALL, WALL_LOG, FLOOR, POST, STAIRS, FENCE, LANTERN, HANGING_LANTERN, GLASS, BRASS, BRASS_BLOCK, TINTED_GLASS,
        LIGHTNING_ROD, END_ROD, IRON_BARS, BRICKS, CAMPFIRE, CHAIN, TRUNK, TRUNK_DARK, SOUL_SAND, BUBBLES, SIGN,
        HANGING_SIGN, BED_FOOT, BED_HEAD, WHITE_BED_FOOT, WHITE_BED_HEAD, BARREL, CHEST, CRAFTING_TABLE, SMITHING_TABLE,
        ANVIL, GRINDSTONE, LOOM, STONECUTTER, CARTOGRAPHY_TABLE, LECTERN, BREWING_STAND, CAULDRON, SMOKER, FURNACE,
        BOOKSHELF, BELL, CHAIR, TABLE, TABLE_TOP, SPYGLASS_STAND, AIR
    }

    /** A dweller of the camp: where it works by day and the bed (head) it sleeps in. */
    public record Spot(String role, int[] work, int[] bed) {
    }

    /** The deck outside door k (world centre x, z of its half disc, floor row, radius, direction of the door). */
    public record Deck(double x, double z, int floor, double radius, int dirX, int dirZ) {
    }

    private final Frame frame;
    private final int cx;
    private final int cz;
    private final long salt;
    private final AbyssNoise bumps;
    private final AbyssNoise fine;
    /** Local block → part code (ordinal | facing << 8). */
    private final Map<Long, Integer> blocks = new HashMap<>();
    private final Map<Long, List<Long>> byChunk = new HashMap<>();
    private final List<Spot> spots = new ArrayList<>();
    /** Feet just outside each of the four doors of the landing hall, on its deck (world x, d, z). */
    private final List<int[]> landings = new ArrayList<>();
    private final List<Deck> decks = new ArrayList<>();
    private final List<int[]> beds = new ArrayList<>();
    /** Points along the four hanging trunks (world x, d, z, radius) for the spacing of the forest. */
    private final List<double[]> trunkPoints = new ArrayList<>();
    private int minX = Integer.MAX_VALUE;
    private int maxX = Integer.MIN_VALUE;
    private int minZ = Integer.MAX_VALUE;
    private int maxZ = Integer.MIN_VALUE;
    private int minD = Integer.MAX_VALUE;
    private int maxD = Integer.MIN_VALUE;

    SeekersCamp(long abyssSeed, FunnelTerrain funnel) {
        this.frame = funnel.frame();
        this.cx = (int) Math.floor(frame.centerX());
        this.cz = (int) Math.floor(frame.centerZ());
        this.salt = AbyssNoise.mix(abyssSeed ^ 0x5345454B45525321L);
        this.bumps = new AbyssNoise(salt);
        this.fine = new AbyssNoise(salt + 1);
        trunks(funnel);
        ball();
        inside();
        outside();
        index();
    }

    // ---------------------------------------------------------------- access

    private static long key(int lx, int d, int lz) {
        return ((long) (lx + 512) << 34) | ((long) (lz + 512) << 20) | (d & 0xFFFFF);
    }

    private static long chunkKey(int chunkX, int chunkZ) {
        return ((long) chunkX << 32) ^ (chunkZ & 0xFFFFFFFFL);
    }

    /** Part code at a world block (ordinal | facing &lt;&lt; 8), or -1 where the camp puts nothing. */
    public int at(int x, int d, int z) {
        Integer code = blocks.get(key(x - cx, d, z - cz));
        return code == null ? -1 : code;
    }

    public static Part part(int code) {
        return Part.values()[code & 0xFF];
    }

    public static int facing(int code) {
        return (code >> 8) & 3;
    }

    /** World blocks (x, d, z, code) of the camp in a chunk. */
    public List<int[]> inChunk(int chunkX, int chunkZ) {
        List<Long> keys = byChunk.get(chunkKey(chunkX, chunkZ));
        if (keys == null) {
            return List.of();
        }
        List<int[]> out = new ArrayList<>(keys.size());
        for (long k : keys) {
            int lx = (int) (k >>> 34) - 512;
            int lz = (int) ((k >>> 20) & 0x3FFF) - 512;
            int d = (int) (k & 0xFFFFF);
            out.add(new int[] {lx + cx, d, lz + cz, blocks.get(k)});
        }
        return out;
    }

    /** Whether a block lies inside the ball or on its decks: the camp is safe there (spawn point, no creature). */
    public boolean contains(int x, int d, int z) {
        double lx = x + 0.5 - (cx + 0.5);
        double lz = z + 0.5 - (cz + 0.5);
        double h = CENTRE - d;
        if (lx * lx + lz * lz + h * h <= (RADIUS + BUMPS) * (RADIUS + BUMPS)) {
            return true;
        }
        // The decks outside the doors and the balconies, with headroom.
        Integer below = blocks.get(key(x - cx, d + 1, z - cz));
        Integer below2 = blocks.get(key(x - cx, d + 2, z - cz));
        return Math.abs(lx) < RADIUS + 12 && Math.abs(lz) < RADIUS + 12 && Math.abs(h) < RADIUS
                && (deck(below) || deck(below2));
    }

    private static boolean deck(Integer code) {
        return code != null && (part(code) == Part.FLOOR || part(code) == Part.FENCE);
    }

    public int minX() {
        return minX;
    }

    public int maxX() {
        return maxX;
    }

    public int minZ() {
        return minZ;
    }

    public int maxZ() {
        return maxZ;
    }

    public int minD() {
        return minD;
    }

    public int maxD() {
        return maxD;
    }

    public List<Spot> spots() {
        return spots;
    }

    public List<int[]> landings() {
        return landings;
    }

    /** The four door decks, in the order of {@link #DOORS} (null where a door could not be cut). */
    public List<Deck> decks() {
        return decks;
    }

    /**
     * Opens the railing of a deck where a walkway or a rope of the forest comes in: no fence post nor lantern within
     * 1.5 blocks of (x, z) on the deck at row {@code floor}.
     */
    void gate(int x, int floor, int z) {
        for (int lx = x - cx - 2; lx <= x - cx + 2; lx++) {
            for (int lz = z - cz - 2; lz <= z - cz + 2; lz++) {
                if (sq(lx + 0.5 - (x - cx + 0.5)) + sq(lz + 0.5 - (z - cz + 0.5)) > 2.3) {
                    continue;
                }
                for (int h = CENTRE - floor + 1; h <= CENTRE - floor + 2; h++) {
                    Part p = get(lx, h, lz);
                    if (p == Part.FENCE || p == Part.LANTERN) {
                        clear(lx, h, lz);
                    }
                }
            }
        }
    }

    /** Heads of every bed (world x, d, z). */
    public List<int[]> beds() {
        return beds;
    }

    public int centreX() {
        return cx;
    }

    public int centreZ() {
        return cz;
    }

    /** Whether something of the forest at (x, d, z) with the given reach would touch the camp or its trunks. */
    public boolean near(double x, double d, double z, double reach) {
        double lx = x - (cx + 0.5);
        double lz = z - (cz + 0.5);
        double h = CENTRE - d;
        double ball = RADIUS + BUMPS + 14 + reach;
        if (lx * lx + lz * lz + h * h < ball * ball) {
            return true;
        }
        if (lx * lx + lz * lz > sq(215 + reach) || d > CENTRE) {
            return false;
        }
        for (double[] p : trunkPoints) {
            double dx = x - p[0];
            double dz = z - p[2];
            double dd = d - p[1];
            double r = p[3] + reach + 3;
            if (dx * dx + dz * dz + dd * dd < r * r) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- drawing helpers

    private void put(int lx, int h, int lz, Part part, int facing) {
        blocks.put(key(lx, CENTRE - h, lz), part.ordinal() | (facing & 3) << 8);
    }

    private void put(int lx, int h, int lz, Part part) {
        put(lx, h, lz, part, 0);
    }

    private Part get(int lx, int h, int lz) {
        Integer code = blocks.get(key(lx, CENTRE - h, lz));
        return code == null ? null : part(code);
    }

    private void clear(int lx, int h, int lz) {
        blocks.put(key(lx, CENTRE - h, lz), Part.AIR.ordinal());
    }

    private double hash(int a, int b, int c) {
        return FunnelDecor.hash(salt, a, b, c);
    }

    /** Facing (south 0, west 1, north 2, east 3) of a horizontal direction. */
    static int facingOf(double dx, double dz) {
        if (Math.abs(dx) > Math.abs(dz)) {
            return dx > 0 ? 3 : 1;
        }
        return dz > 0 ? 0 : 2;
    }

    static int[] step(int facing) {
        return switch (facing) {
            case 0 -> new int[] {0, 1};
            case 1 -> new int[] {-1, 0};
            case 2 -> new int[] {0, -1};
            default -> new int[] {1, 0};
        };
    }

    /** Radius of the outer skin towards a direction (bumpy). */
    private double skin(double lx, double h, double lz) {
        double len = Math.sqrt(lx * lx + h * h + lz * lz);
        if (len < 1e-6) {
            return RADIUS;
        }
        double nx = lx / len;
        double ny = h / len;
        double nz = lz / len;
        double bump = bumps.sample(nx * 2.3, ny * 2.3, nz * 2.3) * 0.6 + fine.sample(nx * 5.1, ny * 5.1, nz * 5.1) * 0.4;
        return RADIUS + BUMPS * Math.max(0, bump + 0.15) * 1.6;
    }

    /** Inner radius of the room at a height (where the shell begins). */
    static double inner(int h) {
        return Math.sqrt(Math.max(0, INSIDE * INSIDE - h * h));
    }

    // ---------------------------------------------------------------- the trunks it hangs from

    private void trunks(FunnelTerrain funnel) {
        for (int k = 0; k < 4; k++) {
            double a = frame.theta0() + k * Math.PI / 2;
            double r0 = 205;
            int px = (int) Math.floor(frame.centerX() + Math.cos(a) * r0);
            int pz = (int) Math.floor(frame.centerZ() + Math.sin(a) * r0);
            int ceiling = funnel.column(px, pz).cavernTop();
            if (ceiling < 0) {
                ceiling = FunnelTerrain.CEILING;
            }
            // Quadratic curve from the ceiling (r 205) down and in to the top of the ball.
            double[] p0 = {Math.cos(a) * r0, ceiling - 3, Math.sin(a) * r0};
            double[] p1 = {Math.cos(a) * 120, CENTRE - 90, Math.sin(a) * 120};
            double[] p2 = {Math.cos(a) * 7, CENTRE - RADIUS + 3, Math.sin(a) * 7};
            double length = 0;
            double[] last = p0;
            for (int i = 1; i <= 200; i++) {
                double[] p = bezier(p0, p1, p2, i / 200.0);
                length += Math.sqrt(sq(p[0] - last[0]) + sq(p[1] - last[1]) + sq(p[2] - last[2]));
                last = p;
            }
            int steps = (int) Math.ceil(length / 0.5);
            for (int i = 0; i <= steps; i++) {
                double t = i / (double) steps;
                double[] p = bezier(p0, p1, p2, t);
                double radius = 4.2 - 2.2 * t + 0.4 * Math.sin(t * 23 + k);
                trunkPoints.add(new double[] {p[0] + cx + 0.5, p[1], p[2] + cz + 0.5, radius});
                int r = (int) Math.ceil(radius);
                for (int dx = -r; dx <= r; dx++) {
                    for (int dy = -r; dy <= r; dy++) {
                        for (int dz = -r; dz <= r; dz++) {
                            int lx = (int) Math.floor(p[0]) + dx;
                            int d = (int) Math.floor(p[1]) + dy;
                            int lz = (int) Math.floor(p[2]) + dz;
                            double ex = lx + 0.5 - p[0];
                            double ey = d + 0.5 - p[1];
                            double ez = lz + 0.5 - p[2];
                            if (ex * ex + ey * ey + ez * ez <= radius * radius) {
                                double roll = hash(lx, d, lz);
                                Part part = roll < 0.14 ? Part.MOSS : roll < 0.55 ? Part.TRUNK_DARK : Part.TRUNK;
                                blocks.put(key(lx, d, lz), part.ordinal());
                            }
                        }
                    }
                }
                // Cables: iron chains hang from the lower part of each trunk to the shell.
                if (i % 9 == 0 && t > 0.62 && t < 0.96) {
                    int lx = (int) Math.floor(p[0] + 0.5 * Math.cos(a + Math.PI / 2));
                    int lz = (int) Math.floor(p[2] + 0.5 * Math.sin(a + Math.PI / 2));
                    // Only a chain that comes down onto the upper half of the ball.
                    int end = -1;
                    for (int d = (int) Math.floor(p[1] + radius) + 1; d < CENTRE; d++) {
                        double h = CENTRE - d;
                        if (Math.sqrt(sq(lx + 0.5) + sq(h) + sq(lz + 0.5)) <= skin(lx + 0.5, h, lz + 0.5) + 0.5) {
                            end = d;
                            break;
                        }
                    }
                    for (int d = (int) Math.floor(p[1] + radius) + 1; d < end; d++) {
                        blocks.put(key(lx, d, lz), Part.CHAIN.ordinal());
                    }
                }
            }
        }
    }

    private static double[] bezier(double[] a, double[] b, double[] c, double t) {
        double u = 1 - t;
        return new double[] {u * u * a[0] + 2 * u * t * b[0] + t * t * c[0], u * u * a[1] + 2 * u * t * b[1] + t * t * c[1],
            u * u * a[2] + 2 * u * t * b[2] + t * t * c[2]};
    }

    private static double sq(double v) {
        return v * v;
    }

    // ---------------------------------------------------------------- the ball

    private void ball() {
        int r = (int) Math.ceil(RADIUS + BUMPS * 1.6) + 1;
        for (int lx = -r; lx <= r; lx++) {
            for (int lz = -r; lz <= r; lz++) {
                for (int h = -r; h <= r; h++) {
                    double x = lx + 0.5;
                    double z = lz + 0.5;
                    double y = h + 0.5;
                    double dist = Math.sqrt(x * x + y * y + z * z);
                    double skin = skin(x, y, z);
                    if (dist > skin) {
                        continue;
                    }
                    if (dist > skin - 1.3) {
                        double roll = hash(lx, h, lz);
                        put(lx, h, lz, roll < 0.18 ? Part.AZALEA_LEAVES : roll < 0.24 ? Part.FLOWERING_AZALEA : Part.MOSS);
                    } else if (dist > INSIDE || h < FLOORS[0] || h > FLOORS[4] + 5) {
                        // The shell: planks inside, a band of logs at every floor.
                        boolean beam = false;
                        for (int f : FLOORS) {
                            beam |= h == f;
                        }
                        put(lx, h, lz, beam ? Part.WALL_LOG : Part.WALL);
                    } else {
                        clear(lx, h, lz);
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- inside

    /** Cells of the spiral stair round the post, in walking order (counterclockwise seen from above). */
    static final int[][] RING = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};

    private boolean inRing(int lx, int lz) {
        return Math.abs(lx) <= 1 && Math.abs(lz) <= 1 && (lx != 0 || lz != 0);
    }

    private boolean inLift(int lx, int lz) {
        return Math.abs(lx - LIFT_X) <= 1 && Math.abs(lz - LIFT_Z) <= 1;
    }

    private void inside() {
        // Floors.
        for (int f : FLOORS) {
            int ri = (int) Math.floor(inner(f + 1));
            for (int lx = -ri - 1; lx <= ri + 1; lx++) {
                for (int lz = -ri - 1; lz <= ri + 1; lz++) {
                    if (get(lx, f, lz) != Part.AIR && get(lx, f, lz) != null) {
                        continue;
                    }
                    if (get(lx, f, lz) == Part.AIR && !(f > FLOORS[0] && inRing(lx, lz))) {
                        put(lx, f, lz, Part.FLOOR);
                    }
                }
            }
        }
        // The post and the spiral stair.
        int bottom = FLOORS[0];
        int top = FLOORS[FLOORS.length - 1];
        for (int h = bottom; h <= top + 4; h++) {
            if (get(0, h, 0) == Part.AIR || get(0, h, 0) == Part.FLOOR) {
                put(0, h, 0, Part.POST);
            }
        }
        for (int i = 1; bottom + i <= top; i++) {
            int[] cell = RING[i % RING.length];
            int h = bottom + i;
            boolean landing = false;
            for (int f : FLOORS) {
                landing |= h == f;
            }
            if (landing) {
                put(cell[0], h, cell[1], Part.FLOOR);
            } else {
                int[] next = RING[(i + 1) % RING.length];
                put(cell[0], h, cell[1], Part.STAIRS, facingOf(next[0] - cell[0], next[1] - cell[1]));
            }
            // Headroom over every step.
            for (int k = 1; k <= 3; k++) {
                if (get(cell[0], h + k, cell[1]) == Part.FLOOR) {
                    clear(cell[0], h + k, cell[1]);
                }
            }
        }
        // Railings round the stair well on the upper floors, open where the landing meets the floor.
        for (int n = 1; n < FLOORS.length; n++) {
            int f = FLOORS[n];
            int[] land = RING[(f - bottom) % RING.length];
            for (int lx = -2; lx <= 2; lx++) {
                for (int lz = -2; lz <= 2; lz++) {
                    if (Math.max(Math.abs(lx), Math.abs(lz)) != 2) {
                        continue;
                    }
                    boolean byLanding = Math.abs(lx - land[0]) <= 1 && Math.abs(lz - land[1]) <= 1;
                    if (!byLanding && get(lx, f + 1, lz) == Part.AIR) {
                        put(lx, f + 1, lz, Part.FENCE);
                    }
                }
            }
        }
        lift();
        chimney(-10, -6, FLOORS[1]);
        chimney(4, -11, FLOORS[3]);
        rooms();
    }

    /** A bubble column from the landing hall up to the observatory, in a glass tube with a doorway on each floor. */
    private void lift() {
        int bottom = FLOORS[0];
        int top = FLOORS[FLOORS.length - 1];
        put(LIFT_X, bottom, LIFT_Z, Part.SOUL_SAND);
        for (int h = bottom + 1; h <= top; h++) {
            put(LIFT_X, h, LIFT_Z, Part.BUBBLES);
        }
        // The doorway faces the centre: the cell west of the column (towards x 0).
        int doorX = LIFT_X - 1;
        int doorZ = LIFT_Z;
        for (int n = 0; n < FLOORS.length - 1; n++) {
            int f = FLOORS[n];
            for (int h = f + 1; h < FLOORS[n + 1]; h++) {
                for (int lx = LIFT_X - 1; lx <= LIFT_X + 1; lx++) {
                    for (int lz = LIFT_Z - 1; lz <= LIFT_Z + 1; lz++) {
                        if (lx == LIFT_X && lz == LIFT_Z) {
                            continue;
                        }
                        Part here = get(lx, h, lz);
                        if (here != Part.AIR && here != null) {
                            continue;
                        }
                        if (lx == doorX && lz == doorZ && h == f + 1) {
                            // Signs hold the water back and let the player through.
                            put(lx, h, lz, Part.SIGN, 3);
                        } else if (lx == doorX && lz == doorZ && h == f + 2) {
                            put(lx, h, lz, Part.HANGING_SIGN, 3);
                        } else {
                            put(lx, h, lz, Part.GLASS);
                        }
                    }
                }
            }
        }
        // At the top the column opens in the floor of the observatory, a railing round three sides.
        int f = top;
        put(LIFT_X + 1, f + 1, LIFT_Z, Part.FENCE);
        put(LIFT_X, f + 1, LIFT_Z + 1, Part.FENCE);
        put(LIFT_X, f + 1, LIFT_Z - 1, Part.FENCE);
    }

    /** Free floor cell at a height: air with floor under it and headroom, not on the stair nor by the lift. */
    private boolean free(int lx, int feet, int lz) {
        return get(lx, feet, lz) == Part.AIR && get(lx, feet + 1, lz) == Part.AIR && get(lx, feet - 1, lz) == Part.FLOOR
                && Math.max(Math.abs(lx), Math.abs(lz)) > 2 && !inLift(lx, lz) && !(Math.abs(lx - LIFT_X + 1) <= 1 && Math.abs(lz - LIFT_Z) <= 1);
    }

    /** Cell by the wall of a floor towards an angle (degrees, from local x towards local z), or null. */
    private int[] byWall(int floor, double degrees, double in) {
        double a = Math.toRadians(degrees);
        int feet = floor + 1;
        double ri = Math.min(inner(feet), inner(feet + 1));
        for (double r = ri - in; r > 3; r -= 0.5) {
            int lx = (int) Math.floor(Math.cos(a) * r + 0.5);
            int lz = (int) Math.floor(Math.sin(a) * r + 0.5);
            if (free(lx, feet, lz)) {
                return new int[] {lx, feet, lz};
            }
        }
        return null;
    }

    /** Puts a block against the wall towards an angle, facing the centre; returns where. */
    private int[] furnish(int floor, double degrees, Part part) {
        int[] c = null;
        for (int k = 0; k < 9 && c == null; k++) {
            // The angle asked for, else a little to either side.
            c = byWall(floor, degrees + (k % 2 == 0 ? 1 : -1) * ((k + 1) / 2) * 6.0, 1.0);
        }
        if (c == null) {
            return null;
        }
        put(c[0], c[1], c[2], part, facingOf(-c[0], -c[2]));
        return c;
    }

    /** A spot in front of a piece of furniture, towards the centre. */
    private int[] before(int[] c) {
        if (c == null) {
            return null;
        }
        int f = facingOf(-c[0], -c[2]);
        int[] s = step(f);
        int[] spot = {c[0] + s[0], c[1], c[2] + s[1]};
        if (free(spot[0], spot[1], spot[2])) {
            return spot;
        }
        // The nearest free cell of the floor round it.
        for (int r = 1; r <= 3; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) == r && free(c[0] + dx, c[1], c[2] + dz)) {
                        return new int[] {c[0] + dx, c[1], c[2] + dz};
                    }
                }
            }
        }
        return null;
    }

    /** A bed against the wall towards an angle: its head by the wall, its foot towards the centre. */
    private int[] bed(int floor, double degrees, boolean white) {
        int[] head = byWall(floor, degrees, 1.0);
        if (head == null) {
            return null;
        }
        int facing = facingOf(head[0], head[2]);
        int[] s = step(facing);
        int fx = head[0] - s[0];
        int fz = head[2] - s[1];
        if (!free(fx, head[1], fz)) {
            return null;
        }
        put(head[0], head[1], head[2], white ? Part.WHITE_BED_HEAD : Part.BED_HEAD, facing);
        put(fx, head[1], fz, white ? Part.WHITE_BED_FOOT : Part.BED_FOOT, facing);
        int[] world = world(head);
        beds.add(world);
        return world;
    }

    private int[] world(int[] local) {
        return new int[] {local[0] + cx, CENTRE - local[1], local[2] + cz};
    }

    private void hangLanterns(int floor, int next) {
        double ri = inner(floor + 1);
        for (int k = 0; k < 6; k++) {
            double a = k * Math.PI / 3 + 0.4;
            int lx = (int) Math.round(Math.cos(a) * ri * 0.55);
            int lz = (int) Math.round(Math.sin(a) * ri * 0.55);
            int h = next - 1;
            if (get(lx, h, lz) == Part.AIR && get(lx, h + 1, lz) != Part.AIR && get(lx, h + 1, lz) != null && !inLift(lx, lz)) {
                put(lx, h, lz, Part.HANGING_LANTERN);
            }
        }
    }

    private void rooms() {
        int[] f = FLOORS;
        // Landing hall: the quartermaster's store and the artisan's workshop.
        int[] store = null;
        for (double a : new double[] {100, 112, 124, 136}) {
            int[] c = furnish(f[0], a, a < 120 ? Part.BARREL : Part.CHEST);
            store = store == null ? c : store;
        }
        int[] workshop = furnish(f[0], 200, Part.SMITHING_TABLE);
        furnish(f[0], 212, Part.ANVIL);
        furnish(f[0], 224, Part.GRINDSTONE);
        furnish(f[0], 236, Part.CRAFTING_TABLE);
        furnish(f[0], 248, Part.STONECUTTER);
        furnish(f[0], 160, Part.LOOM);
        // Infirmary and kitchen.
        bed(f[1], 120, true);
        bed(f[1], 138, true);
        int[] infirmary = furnish(f[1], 100, Part.BREWING_STAND);
        furnish(f[1], 156, Part.CAULDRON);
        furnish(f[1], 168, Part.CHEST);
        int[] kitchen = furnish(f[1], 222, Part.SMOKER);
        furnish(f[1], 236, Part.FURNACE);
        furnish(f[1], 250, Part.BARREL);
        furnish(f[1], 262, Part.BARREL);
        table(f[1], 300);
        // Dormitory: ten beds round the wall and a chest at each pair.
        List<int[]> dorm = new ArrayList<>();
        for (int k = 0; k < 16 && dorm.size() < 10; k++) {
            double a = 70 + k * 17.5;
            // Not in front of the two balconies.
            if (Math.abs(a - 135) < 14 || Math.abs(a - 315) < 14) {
                continue;
            }
            int[] b = bed(f[2], a, false);
            if (b != null) {
                dorm.add(b);
            }
        }
        int[] dormChest = furnish(f[2], 62, Part.CHEST);
        // The cartographer's room and the chief's office.
        int[] maps = furnish(f[3], 110, Part.CARTOGRAPHY_TABLE);
        furnish(f[3], 124, Part.LECTERN);
        furnish(f[3], 96, Part.BOOKSHELF);
        furnish(f[3], 138, Part.BOOKSHELF);
        furnish(f[3], 152, Part.BOOKSHELF);
        int[] office = furnish(f[3], 256, Part.LECTERN);
        furnish(f[3], 270, Part.BOOKSHELF);
        furnish(f[3], 284, Part.BELL);
        table(f[3], 320);
        // Observatory: spyglass stands by the portholes the telescopes go through.
        int[] east = furnish(f[4], 180, Part.SPYGLASS_STAND);
        int[] west = furnish(f[4], 300, Part.SPYGLASS_STAND);
        furnish(f[4], 240, Part.CHEST);
        for (int n = 0; n < f.length - 1; n++) {
            hangLanterns(f[n], f[n + 1]);
        }
        hangLanterns(f[4], f[4] + 5);
        // The dwellers.
        String[] roles = {"chief", "doctor", "quartermaster", "artisan", "cartographer", "cook", "lookout_east", "lookout_west",
            "ferryman", "apprentice"};
        int[][] work = {before(office), before(infirmary), before(store), before(workshop), before(maps), before(kitchen),
            before(east), before(west), null, before(dormChest)};
        for (int k = 0; k < roles.length; k++) {
            int[] w = work[k];
            if (w == null) {
                w = new int[] {DOORS[0][0] * 9, f[0] + 1, DOORS[0][1] * 9};
            }
            int[] bedHead = dorm.isEmpty() ? world(new int[] {-6, f[2] + 1, 0}) : dorm.get(k % dorm.size());
            spots.add(new Spot(roles[k], world(w), bedHead));
        }
    }

    /** A table (fence and pressure plate) with four chairs (stairs) round it, towards an angle. */
    private void table(int floor, double degrees) {
        int[] c = byWall(floor, degrees, 4.0);
        if (c == null) {
            return;
        }
        put(c[0], c[1], c[2], Part.TABLE);
        put(c[0], c[1] + 1, c[2], Part.TABLE_TOP);
        for (int facing = 0; facing < 4; facing++) {
            int[] s = step(facing);
            if (free(c[0] + s[0], c[1], c[2] + s[1])) {
                // A chair faces the table: its back away from it.
                put(c[0] + s[0], c[1], c[2] + s[1], Part.CHAIR, (facing + 2) & 3);
            }
        }
    }

    // ---------------------------------------------------------------- outside

    private void outside() {
        doors();
        balcony(FLOORS[2], 135, 4);
        balcony(FLOORS[2], 315, 4);
        balcony(FLOORS[3], 225, 5);
        portholes();
        telescopes();
        antenna(3, 2, Part.LIGHTNING_ROD, 7);
        antenna(-4, -3, Part.IRON_BARS, 10);
        antenna(-1, 6, Part.LIGHTNING_ROD, 5);
        underside();
    }

    /** Cuts an opening 2 wide and 3 high through the shell from a floor towards a direction; returns the first cell outside. */
    private int[] cut(int floor, double ux, double uz, int width) {
        int feet = floor + 1;
        double px = -uz;
        double pz = ux;
        int[] out = null;
        for (double r = 2; r < RADIUS + BUMPS * 1.6 + 2; r += 0.5) {
            boolean shell = false;
            for (int w = 0; w < width; w++) {
                double o = w - (width - 1) / 2.0;
                int lx = (int) Math.floor(ux * r + px * o + 0.5);
                int lz = (int) Math.floor(uz * r + pz * o + 0.5);
                for (int h = feet; h < feet + 3; h++) {
                    Part p = get(lx, h, lz);
                    if (p == Part.WALL || p == Part.WALL_LOG || p == Part.MOSS || p == Part.AZALEA_LEAVES
                            || p == Part.FLOWERING_AZALEA || p == Part.BRASS || p == Part.GLASS) {
                        shell = true;
                        clear(lx, h, lz);
                    }
                }
                Part below = get(lx, floor, lz);
                if (below == null || below == Part.AIR || below == Part.AZALEA_LEAVES || below == Part.FLOWERING_AZALEA) {
                    put(lx, floor, lz, Part.FLOOR);
                } else if (below != Part.FLOOR) {
                    put(lx, floor, lz, Part.FLOOR);
                }
            }
            if (!shell && r > INSIDE) {
                out = new int[] {(int) Math.floor(ux * r + 0.5), feet, (int) Math.floor(uz * r + 0.5)};
                break;
            }
        }
        return out;
    }

    /** A half-round plank deck with a railing in front of an opening. */
    private int[] deck(int floor, double ux, double uz, int[] start, double radius, boolean posts) {
        double ox = start[0] + ux * radius * 0.6;
        double oz = start[2] + uz * radius * 0.6;
        int r = (int) Math.ceil(radius) + 1;
        for (int lx = (int) ox - r; lx <= (int) ox + r; lx++) {
            for (int lz = (int) oz - r; lz <= (int) oz + r; lz++) {
                double dx = lx + 0.5 - ox;
                double dz = lz + 0.5 - oz;
                double dist = Math.sqrt(dx * dx + dz * dz);
                double ahead = (lx + 0.5) * ux + (lz + 0.5) * uz;
                if (dist > radius + 0.6 || ahead < (start[0] + 0.5) * ux + (start[2] + 0.5) * uz - 1.0) {
                    continue;
                }
                Part here = get(lx, floor, lz);
                if (here != null && here != Part.AIR && here != Part.AZALEA_LEAVES && here != Part.FLOWERING_AZALEA && here != Part.MOSS) {
                    continue;
                }
                if (Math.sqrt(sq(lx + 0.5) + sq(floor + 0.5) + sq(lz + 0.5)) < INSIDE) {
                    continue;
                }
                put(lx, floor, lz, Part.FLOOR);
                for (int h = floor + 1; h <= floor + 3; h++) {
                    Part above = get(lx, h, lz);
                    if (above == Part.MOSS || above == Part.AZALEA_LEAVES || above == Part.FLOWERING_AZALEA) {
                        clear(lx, h, lz);
                    }
                }
                if (dist > radius - 0.6 && get(lx, floor + 1, lz) == null) {
                    put(lx, floor + 1, lz, Part.FENCE);
                    if (posts && hash(lx, floor, lz) < 0.2) {
                        put(lx, floor + 2, lz, Part.LANTERN);
                    }
                }
            }
        }
        return new int[] {(int) Math.floor(ox), floor + 1, (int) Math.floor(oz)};
    }

    private void doors() {
        for (int k = 0; k < DOORS.length; k++) {
            double ux = DOORS[k][0];
            double uz = DOORS[k][1];
            int[] start = cut(FLOORS[0], ux, uz, 2);
            if (start == null) {
                decks.add(null);
                continue;
            }
            // The landing platform (x+) is the broad one.
            double radius = k == 0 ? 8.0 : 4.5;
            int[] centre = deck(FLOORS[0], ux, uz, start, radius, true);
            decks.add(new Deck(cx + start[0] + ux * radius * 0.6, cz + start[2] + uz * radius * 0.6, CENTRE - FLOORS[0],
                    radius, DOORS[k][0], DOORS[k][1]));
            int[] landing = new int[] {(int) Math.floor(centre[0] + ux * (k == 0 ? 4 : 2)), centre[1], (int) Math.floor(centre[2] + uz * (k == 0 ? 4 : 2))};
            landings.add(world(landing));
        }
    }

    private void balcony(int floor, double degrees, double radius) {
        double a = Math.toRadians(degrees);
        double ux = Math.cos(a);
        double uz = Math.sin(a);
        int[] start = cut(floor, ux, uz, 2);
        if (start != null) {
            deck(floor, ux, uz, start, radius, false);
        }
    }

    /** Round brass windows: a ring of copper standing out of the moss round a glass pane through the shell. */
    private void portholes() {
        int k = 0;
        for (int n = 0; n < FLOORS.length; n++) {
            int h0 = FLOORS[n] + 3;
            int count = n == 2 ? 6 : 4;
            for (int i = 0; i < count; i++) {
                double a = (i + 0.5) * Math.PI * 2 / count + n * 0.37;
                porthole(Math.cos(a), (double) h0, Math.sin(a), n == FLOORS.length - 1 ? 1.6 : 1.3);
                k++;
            }
        }
    }

    private void porthole(double ux, double h0, double uz, double glassRadius) {
        double len = Math.sqrt(ux * ux + uz * uz);
        ux /= len;
        uz /= len;
        int r = (int) Math.ceil(RADIUS + BUMPS * 1.6) + 2;
        for (int lx = -r; lx <= r; lx++) {
            for (int lz = -r; lz <= r; lz++) {
                for (int h = (int) h0 - 4; h <= (int) h0 + 4; h++) {
                    double x = lx + 0.5;
                    double z = lz + 0.5;
                    double y = h + 0.5 - h0;
                    double along = x * ux + z * uz;
                    if (along < INSIDE - 1) {
                        continue;
                    }
                    double lat = Math.sqrt(sq(x - along * ux) + sq(z - along * uz) + y * y);
                    Part here = get(lx, h, lz);
                    double dist = Math.sqrt(x * x + (h + 0.5) * (h + 0.5) + z * z);
                    if (lat < glassRadius && here != null && here != Part.AIR) {
                        put(lx, h, lz, Part.GLASS);
                    } else if (lat < glassRadius + 1.1 && (here != null && here != Part.AIR || dist < skin(x, h + 0.5, z) + 0.9)
                            && dist > INSIDE + 1.0 && dist < skin(x, h + 0.5, z) + 0.9) {
                        put(lx, h, lz, Part.BRASS);
                    }
                }
            }
        }
    }

    /** Telescopes: brass tubes from the wall of the observatory out through the shell, a dark lens at the end. */
    private void telescopes() {
        int h = FLOORS[4] + 2;
        for (double degrees : new double[] {180, 300, 60}) {
            double a = Math.toRadians(degrees);
            double ux = Math.cos(a);
            double uz = Math.sin(a);
            // A ring of brass round the tube where it leaves the moss, then the tube itself.
            porthole(ux, h, uz, 0.6);
            for (double r = inner(h) + 0.6; r < RADIUS + 9; r += 0.25) {
                int lx = (int) Math.floor(ux * r + 0.5);
                int lz = (int) Math.floor(uz * r + 0.5);
                boolean end = r > RADIUS + 7.5;
                put(lx, h, lz, end ? Part.TINTED_GLASS : Part.BRASS_BLOCK);
                if (end) {
                    break;
                }
            }
        }
    }

    /** A brick chimney from a floor up through the shell, smoking from a campfire on top. */
    private void chimney(int lx, int lz, int floor) {
        int h = floor + 1;
        while (h < RADIUS + 12) {
            Part here = get(lx, h, lz);
            double dist = Math.sqrt(sq(lx + 0.5) + sq(h + 0.5) + sq(lz + 0.5));
            if ((here == null || here == Part.AIR) && dist > INSIDE + 2) {
                break;
            }
            if (here == Part.HANGING_LANTERN) {
                clear(lx, h, lz);
            }
            put(lx, h, lz, Part.BRICKS);
            h++;
        }
        for (int k = 0; k < 4; k++) {
            put(lx, h + k, lz, Part.BRICKS);
        }
        put(lx, h + 4, lz, Part.CAMPFIRE);
    }

    /** A mast on top of the ball. */
    private void antenna(int lx, int lz, Part part, int height) {
        int h = (int) Math.floor(RADIUS - 2);
        while (get(lx, h, lz) != null && get(lx, h, lz) != Part.AIR || get(lx, h - 1, lz) == null) {
            h++;
            if (h > RADIUS + 6) {
                return;
            }
        }
        for (int k = 0; k < height; k++) {
            put(lx, h + k, lz, part);
        }
        put(lx, h + height, lz, part == Part.IRON_BARS ? Part.LIGHTNING_ROD : Part.END_ROD);
    }

    /** Hanging roots and glowing vines under the bottom of the ball. */
    private void underside() {
        int r = (int) Math.ceil(RADIUS + BUMPS * 1.6);
        for (int lx = -r; lx <= r; lx++) {
            for (int lz = -r; lz <= r; lz++) {
                int lowest = Integer.MAX_VALUE;
                for (int h = -r; h <= 0; h++) {
                    Part p = get(lx, h, lz);
                    if (p == Part.MOSS || p == Part.AZALEA_LEAVES || p == Part.FLOWERING_AZALEA) {
                        lowest = h;
                        break;
                    }
                }
                if (lowest == Integer.MAX_VALUE || lowest > -8) {
                    continue;
                }
                double roll = hash(lx, 0, lz);
                if (roll > 0.3) {
                    continue;
                }
                int length = 2 + (int) (hash(lx, 1, lz) * 9);
                boolean vines = roll < 0.12;
                for (int k = 1; k <= length; k++) {
                    if (get(lx, lowest - k, lz) != null) {
                        break;
                    }
                    if (vines) {
                        put(lx, lowest - k, lz, k == length || hash(lx, k, lz) < 0.3 ? Part.CAVE_VINES_LIT : Part.CAVE_VINES);
                    } else {
                        put(lx, lowest - k, lz, Part.HANGING_ROOTS);
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- index

    private void index() {
        for (Map.Entry<Long, Integer> e : blocks.entrySet()) {
            long k = e.getKey();
            int lx = (int) (k >>> 34) - 512;
            int lz = (int) ((k >>> 20) & 0x3FFF) - 512;
            int d = (int) (k & 0xFFFFF);
            int x = lx + cx;
            int z = lz + cz;
            byChunk.computeIfAbsent(chunkKey(x >> 4, z >> 4), c -> new ArrayList<>()).add(k);
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minZ = Math.min(minZ, z);
            maxZ = Math.max(maxZ, z);
            minD = Math.min(minD, d);
            maxD = Math.max(maxD, d);
        }
    }
}
