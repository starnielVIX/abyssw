package fr.abysse.worldgen.shape;

import fr.abysse.worldgen.shape.HouseBuilder.House;
import fr.abysse.worldgen.shape.OrthStreets.Column;
import fr.abysse.worldgen.shape.RingTerrain.District;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Orth (series 3): a dense town of thousands of houses filling the slope between the foot of the
 * mountain and the rim of the hole, in four quarters. The whole plan is worked out once per world and
 * kept: the streets ({@link OrthStreets}), the blocks cut into plots packed with houses sharing their
 * walls ({@link HouseBuilder}), gardens and little squares, the square of the East with the useful
 * buildings, the descent platform, the avenue, the tunnel and the port, the walls of the South, the
 * houses on stilts over the hole, the windmills on the summits ({@link OrthLandmarks}). Each chunk then
 * draws only what touches it: {@link #plan(int, int)}. A building is a function of its record, so it is
 * never cut nor doubled at a chunk border.
 */
public final class RingCity {
    /** Lowest and highest block a chunk of the town can change. */
    public static final int Y_LO = 20;
    public static final int Y_HI = 300;
    private static final int SPAN = 18;
    private static final int HEIGHT = Y_HI - Y_LO + 1;
    /** Columns classified around a chunk: its plan and a margin for trees and neighbours. */
    private static final int MARGIN = 3;
    private static final int REGION = SPAN + 2 * MARGIN;
    private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};

    /** Something a block entity of the town holds: a sign's text or a banner's design. */
    public sealed interface Extra permits Sign, Banner {
    }

    /** A line of a sign: an arrow (may be empty), a translation key (or null) and a literal after it. */
    public record Line(String arrow, String key, String literal) {
        static Line of(String key) {
            return new Line("", key, "");
        }

        static Line arrow(String arrow, String key) {
            return new Line(arrow, key, "");
        }

        static Line literal(String text) {
            return new Line("", null, text);
        }
    }

    /** A standing sign (rotation 0..15, 0 facing south) or a hanging sign; up to four lines. */
    public record Sign(int rotation, boolean hanging, List<Line> lines) implements Extra {
    }

    /** A banner, its design named after the building it hangs on. */
    public record Banner(String design) implements Extra {
    }

    /** Where a citizen of a trade works and sleeps (feet positions). */
    public record Spot(String role, int[] work, int[] home) {
    }

    /** Where an inhabitant strolls (feet position) and how it looks. */
    public record Resident(District district, int[] spot, int variant) {
    }

    /** A named place: its box and the feet position in front of its door. */
    public record Place(String id, int[] min, int[] max, int[] entry) {
        public boolean contains(int x, int y, int z) {
            return x >= min[0] && x <= max[0] && y >= min[1] && y <= max[1] && z >= min[2] && z <= max[2];
        }
    }

    /** Something built from a drawing: its footprint, whether it is a building, how to draw it. */
    record Piece(int x0, int z0, int x1, int z1, boolean solid, Consumer<HouseBuilder.Sink> draw) {
        boolean contains(int x, int z) {
            return x >= x0 && x <= x1 && z >= z0 && z <= z1;
        }
    }

    /** A plot left green or paved on purpose: 0 garden, 1 little square, 2 garden with old ruins. */
    record Garden(int x0, int z0, int x1, int z1, int kind, int ground, long seed) {
        boolean contains(int x, int z) {
            return x >= x0 && x <= x1 && z >= z0 && z <= z1;
        }
    }

    /** The plan of one chunk and a margin of one block around it (neighbours of the fences). */
    public static final class Plan {
        /** Block coordinates of the first column of the plan (the chunk's minimum minus one). */
        public final int x0;
        public final int z0;
        private final short[] codes = new short[SPAN * SPAN * HEIGHT];
        /** Block entity data by {@link #key(int, int, int)}. */
        public final Map<Long, Extra> extras = new HashMap<>();
        private boolean any;

        Plan(int x0, int z0) {
            this.x0 = x0;
            this.z0 = z0;
        }

        private static int index(int lx, int y, int lz) {
            return ((y - Y_LO) * SPAN + lz) * SPAN + lx;
        }

        /** Code ({@link OrthPart#code}) at a block, 0 where the town leaves the terrain alone. */
        public int code(int x, int y, int z) {
            int lx = x - x0;
            int lz = z - z0;
            if (lx < 0 || lz < 0 || lx >= SPAN || lz >= SPAN || y < Y_LO || y > Y_HI) {
                return 0;
            }
            return codes[index(lx, y, lz)];
        }

        void put(int x, int y, int z, int code) {
            int lx = x - x0;
            int lz = z - z0;
            if (lx < 0 || lz < 0 || lx >= SPAN || lz >= SPAN || y < Y_LO || y > Y_HI) {
                return;
            }
            codes[index(lx, y, lz)] = (short) code;
            any = true;
        }

        void put(int x, int y, int z, OrthPart part) {
            put(x, y, z, part.code());
        }

        /** Whether anything of the town lies in this chunk. */
        public boolean empty() {
            return !any;
        }
    }

    final AbyssShape shape;
    final RingTerrain ring;
    final OrthStreets streets;
    final AbyssLocation location;
    final long seed;
    final double rim;
    final List<House> houses = new ArrayList<>();
    final List<Garden> gardens = new ArrayList<>();
    final List<Piece> pieces = new ArrayList<>();
    private final Map<Long, List<House>> housesByChunk = new HashMap<>();
    private final Map<Long, List<Garden>> gardensByChunk = new HashMap<>();
    private final Map<Long, List<Piece>> piecesByChunk = new HashMap<>();
    /** Blocks set once for good (signs): {x, y, z, code, extra or -1}. */
    private final Map<Long, List<int[]>> fixed = new HashMap<>();
    private final List<Extra> extras = new ArrayList<>();
    final List<Spot> spots = new ArrayList<>();
    final List<int[]> frames = new ArrayList<>();
    final List<int[]> sails = new ArrayList<>();
    final List<Resident> residents = new ArrayList<>();
    final List<Place> places = new ArrayList<>();
    int[] squareFeet;
    float squareYaw;
    int[] platformEnd;
    int[] tunnelInner;
    int[] tunnelOuter;
    /** Places for the commands: the sea view, a mill, the wall of the South, a house on stilts, the South. */
    final Map<String, int[]> viewpoints = new HashMap<>();

    public RingCity(AbyssShape shape) {
        this.shape = shape;
        this.ring = shape.ring();
        this.streets = new OrthStreets(ring);
        this.location = shape.location();
        this.seed = HouseBuilder.mix(ring.seed() + 0x0A1L);
        this.rim = ring.rim();
        pack();
        lowerAgainstWalls();
        OrthLandmarks.build(this);
        index();
        doors();
        placeResidents();
        signs();
    }

    /** Houses that lean on a wall of the South keep to two storeys, so the wall stands above them. */
    private void lowerAgainstWalls() {
        Column c = new Column();
        for (House house : houses) {
            boolean near = false;
            int[] xs = {house.x0 - 2, (house.x0 + house.x1) / 2, house.x1 + 2};
            int[] zs = {house.z0 - 2, (house.z0 + house.z1) / 2, house.z1 + 2};
            for (int x : xs) {
                for (int z : zs) {
                    streets.classify(x, z, c);
                    near |= c.cls == OrthStreets.WALL || c.cls == OrthStreets.GATE;
                }
            }
            if (near) {
                house.storeys = Math.min(house.storeys, 2);
                house.turret = false;
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    public static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | (y & 0xFFFL);
    }

    private static long chunkKey(int chunkX, int chunkZ) {
        return (long) chunkX << 32 ^ (chunkZ & 0xFFFFFFFFL);
    }

    long hash(int x, int z, int salt) {
        return HouseBuilder.mix(seed + x * 0x9E3779B97F4A7C15L + z * 0xC2B2AE3D27D4EB4FL + salt * 0x165667B19E3779F9L);
    }

    /** Standing sign rotation for a sign whose text faces along (fx, fz). */
    static int rotation(double fx, double fz) {
        double yaw = Math.toDegrees(Math.atan2(-fx, fz));
        return (int) Math.floorMod(Math.round(yaw / 22.5), 16L);
    }

    /** Arrow towards (vx, vz) for a reader looking along (fx, fz). */
    static String arrow(double fx, double fz, double vx, double vz) {
        double forward = vx * fx + vz * fz;
        double right = vx * -fz + vz * fx;
        int sector = (int) Math.floorMod(Math.round(Math.toDegrees(Math.atan2(right, forward)) / 45.0), 8L);
        return ARROWS[sector];
    }

    void fix(int x, int y, int z, int code, Extra extra) {
        int id = -1;
        if (extra != null) {
            id = extras.size();
            extras.add(extra);
        }
        fixed.computeIfAbsent(chunkKey(x >> 4, z >> 4), k -> new ArrayList<>()).add(new int[] {x, y, z, code, id});
    }

    void signPost(int x, int y, int z, Sign sign) {
        fix(x, y + 1, z, OrthPart.FENCE.code(), null);
        fix(x, y + 2, z, OrthPart.SIGN.code(), sign);
    }

    void piece(int x0, int z0, int x1, int z1, boolean solid, Consumer<HouseBuilder.Sink> draw) {
        pieces.add(new Piece(Math.min(x0, x1), Math.min(z0, z1), Math.max(x0, x1), Math.max(z0, z1), solid, draw));
    }

    Column classify(int x, int z) {
        return streets.classify(x, z, new Column());
    }

    // ------------------------------------------------------------------ packing the blocks with houses

    /**
     * Sweeps the town once, gathers the columns of every block, then packs each block with houses
     * shoulder to shoulder: rows along the street below, a second row behind against the terrace above.
     */
    private void pack() {
        int reach = (int) Math.ceil(ring.plateauOuter() + 6.0);
        int cx = location.centerX();
        int cz = location.centerZ();
        Map<Long, List<int[]>> cells = new HashMap<>();
        Column col = new Column();
        double inner = rim + RingTerrain.RIM_EDGE;
        for (int x = cx - reach; x <= cx + reach; x++) {
            for (int z = cz - reach; z <= cz + reach; z++) {
                double r = location.distance(x + 0.5, z + 0.5);
                if (r < inner || r > reach) {
                    continue;
                }
                streets.classify(x, z, col);
                if (col.cls == OrthStreets.CELL) {
                    cells.computeIfAbsent(col.cell(), k -> new ArrayList<>()).add(new int[] {x, z, col.ground, col.district.ordinal()});
                }
            }
        }
        List<Long> ids = new ArrayList<>(cells.keySet());
        Collections.sort(ids);
        for (long id : ids) {
            packCell(id, cells.get(id));
        }
    }

    private void packCell(long id, List<int[]> columns) {
        int minX = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        double sx = 0;
        double sz = 0;
        for (int[] c : columns) {
            minX = Math.min(minX, c[0]);
            minZ = Math.min(minZ, c[1]);
            maxX = Math.max(maxX, c[0]);
            maxZ = Math.max(maxZ, c[1]);
            sx += c[0];
            sz += c[1];
        }
        int w = maxX - minX + 1;
        int h = maxZ - minZ + 1;
        boolean[] in = new boolean[w * h];
        for (int[] c : columns) {
            in[(c[1] - minZ) * w + c[0] - minX] = true;
        }
        int ground = columns.get(0)[2];
        District district = District.values()[columns.get(0)[3]];
        double angle = Math.atan2(sz / columns.size() + 0.5 - location.centerZ(), sx / columns.size() + 0.5 - location.centerX());
        int out1 = RingTerrain.cardinal(angle);
        double quarter = Math.PI / 2.0;
        double off = RingTerrain.wrap(angle - Math.round(angle / quarter) * quarter);
        int out2 = RingTerrain.cardinal(angle + Math.signum(off) * quarter * 0.75);
        List<int[]> best = null;
        int bestArea = -1;
        for (int out : out1 == out2 ? new int[] {out1} : new int[] {out1, out2}) {
            for (int sign : new int[] {1, -1}) {
                List<int[]> rects = packOnce(in, w, h, minX, minZ, out, sign, id, district == District.SOUTH);
                int area = 0;
                for (int[] r : rects) {
                    area += (r[2] - r[0] + 1) * (r[3] - r[1] + 1);
                }
                if (area > bestArea) {
                    bestArea = area;
                    best = rects;
                }
            }
        }
        int style = district == District.SOUTH ? HouseBuilder.POOR : HouseBuilder.NORMAL;
        for (int[] r : best) {
            long hs = hash(r[0], r[1], 7);
            double roll = HouseBuilder.unit(hs);
            double gardenShare = district == District.SOUTH ? 0.012 : 0.035;
            double placeShare = district == District.SOUTH ? 0.0 : 0.012;
            if (roll < gardenShare) {
                boolean ruin = HouseBuilder.unit(HouseBuilder.mix(hs)) < 0.3;
                gardens.add(new Garden(r[0], r[1], r[2], r[3], ruin ? 2 : 0, ground, hs));
            } else if (roll < gardenShare + placeShare) {
                gardens.add(new Garden(r[0], r[1], r[2], r[3], 1, ground, hs));
            } else {
                houses.add(new House(r[0], r[1], r[2], r[3], r[4], ground, style, district, hs));
            }
        }
    }

    /**
     * One packing of a block: rectangles of 5–12 × 6–14 claimed front row first (the side towards the
     * hole), each taking the whole free run when the rest would be too thin for another house.
     * Returns {x0, z0, x1, z1, front}.
     */
    private List<int[]> packOnce(boolean[] in, int w, int h, int minX, int minZ, int out, int sign, long id, boolean south) {
        // The shacks of the South may be smaller than the houses elsewhere.
        int minW = south ? 4 : 5;
        int minD = south ? 5 : 6;
        boolean[] free = in.clone();
        int vx = RingTerrain.dx(out);
        int vz = RingTerrain.dz(out);
        int side = (out + 1) & 3;
        int ux = RingTerrain.dx(side) * sign;
        int uz = RingTerrain.dz(side) * sign;
        // Order: by depth along the outward direction, then along the row.
        List<int[]> order = new ArrayList<>();
        for (int z = 0; z < h; z++) {
            for (int x = 0; x < w; x++) {
                if (in[z * w + x]) {
                    order.add(new int[] {x, z, x * vx + z * vz, x * ux + z * uz});
                }
            }
        }
        order.sort((p, q) -> p[2] != q[2] ? Integer.compare(p[2], q[2]) : Integer.compare(p[3], q[3]));
        long rnd = HouseBuilder.mix(seed ^ id * 0x2545F4914F6CDD1DL ^ out * 31L ^ sign);
        List<int[]> rects = new ArrayList<>();
        int front = (out + 2) & 3;
        for (int[] c : order) {
            int x = c[0];
            int z = c[1];
            if (!free[z * w + x]) {
                continue;
            }
            int maxW = 0;
            while (maxW < 17 && ok(free, w, h, x + maxW * ux, z + maxW * uz)) {
                maxW++;
            }
            if (maxW < minW) {
                continue;
            }
            rnd = HouseBuilder.mix(rnd);
            int target = 8 + (int) (HouseBuilder.unit(rnd) * 4.0);
            int width = maxW <= 12 ? maxW : (maxW - target < minW ? Math.min(12, maxW - minW) : target);
            width = Math.max(minW, width);
            int maxD = 0;
            outer:
            while (maxD < 19) {
                for (int i = 0; i < width; i++) {
                    if (!ok(free, w, h, x + i * ux + maxD * vx, z + i * uz + maxD * vz)) {
                        break outer;
                    }
                }
                maxD++;
            }
            if (maxD < minD) {
                continue;
            }
            rnd = HouseBuilder.mix(rnd);
            int targetD = 10 + (int) (HouseBuilder.unit(rnd) * 4.0);
            int depth = maxD <= 14 ? maxD : (maxD - targetD < minD ? Math.min(14, maxD - minD) : targetD);
            depth = Math.max(minD, depth);
            int ax = x;
            int az = z;
            int bx = x + (width - 1) * ux + (depth - 1) * vx;
            int bz = z + (width - 1) * uz + (depth - 1) * vz;
            for (int i = 0; i < width; i++) {
                for (int j = 0; j < depth; j++) {
                    free[(z + i * uz + j * vz) * w + x + i * ux + j * vx] = false;
                }
            }
            rects.add(new int[] {Math.min(ax, bx), Math.min(az, bz), Math.max(ax, bx), Math.max(az, bz), front});
        }
        // Houses grow over the slivers left beside them, up to the largest size.
        boolean xWide = ux != 0;
        boolean grown = true;
        while (grown) {
            grown = false;
            for (int[] r : rects) {
                for (int grow = 0; grow < 4; grow++) {
                    int nx0 = r[0] - (grow == 0 ? 1 : 0);
                    int nx1 = r[2] + (grow == 1 ? 1 : 0);
                    int nz0 = r[1] - (grow == 2 ? 1 : 0);
                    int nz1 = r[3] + (grow == 3 ? 1 : 0);
                    int along = xWide ? nx1 - nx0 + 1 : nz1 - nz0 + 1;
                    int across = xWide ? nz1 - nz0 + 1 : nx1 - nx0 + 1;
                    if (along > MAX_WIDTH || across > MAX_DEPTH) {
                        continue;
                    }
                    boolean clear = true;
                    for (int gx = nx0; gx <= nx1 && clear; gx++) {
                        for (int gz = nz0; gz <= nz1; gz++) {
                            boolean old = gx >= r[0] && gx <= r[2] && gz >= r[1] && gz <= r[3];
                            if (!old && !ok(free, w, h, gx, gz)) {
                                clear = false;
                                break;
                            }
                        }
                    }
                    if (!clear) {
                        continue;
                    }
                    for (int gx = nx0; gx <= nx1; gx++) {
                        for (int gz = nz0; gz <= nz1; gz++) {
                            if (gx >= 0 && gz >= 0 && gx < w && gz < h) {
                                free[gz * w + gx] = false;
                            }
                        }
                    }
                    r[0] = nx0;
                    r[1] = nz0;
                    r[2] = nx1;
                    r[3] = nz1;
                    grown = true;
                }
            }
        }
        for (int[] r : rects) {
            r[0] += minX;
            r[1] += minZ;
            r[2] += minX;
            r[3] += minZ;
        }
        return rects;
    }

    static final int MAX_WIDTH = 12;
    static final int MAX_DEPTH = 14;

    private static boolean ok(boolean[] free, int w, int h, int x, int z) {
        return x >= 0 && z >= 0 && x < w && z < h && free[z * w + x];
    }

    // ------------------------------------------------------------------ index and occupancy

    private void index() {
        for (House house : houses) {
            // Laundry lines, awnings and eaves reach a few blocks out of the footprint.
            for (int cx = (house.x0 - 5) >> 4; cx <= (house.x1 + 5) >> 4; cx++) {
                for (int cz = (house.z0 - 5) >> 4; cz <= (house.z1 + 5) >> 4; cz++) {
                    housesByChunk.computeIfAbsent(chunkKey(cx, cz), k -> new ArrayList<>()).add(house);
                }
            }
        }
        for (Garden garden : gardens) {
            for (int cx = (garden.x0() - 3) >> 4; cx <= (garden.x1() + 3) >> 4; cx++) {
                for (int cz = (garden.z0() - 3) >> 4; cz <= (garden.z1() + 3) >> 4; cz++) {
                    gardensByChunk.computeIfAbsent(chunkKey(cx, cz), k -> new ArrayList<>()).add(garden);
                }
            }
        }
        for (Piece piece : pieces) {
            for (int cx = (piece.x0() - 5) >> 4; cx <= (piece.x1() + 5) >> 4; cx++) {
                for (int cz = (piece.z0() - 5) >> 4; cz <= (piece.z1() + 5) >> 4; cz++) {
                    piecesByChunk.computeIfAbsent(chunkKey(cx, cz), k -> new ArrayList<>()).add(piece);
                }
            }
        }
    }

    /** The house standing on a column, or null. */
    House houseAt(int x, int z) {
        for (House house : housesByChunk.getOrDefault(chunkKey(x >> 4, z >> 4), List.of())) {
            if (house.contains(x, z)) {
                return house;
            }
        }
        return null;
    }

    Garden gardenAt(int x, int z) {
        for (Garden garden : gardensByChunk.getOrDefault(chunkKey(x >> 4, z >> 4), List.of())) {
            if (garden.contains(x, z)) {
                return garden;
            }
        }
        return null;
    }

    /** Whether a building stands on a column (a house or a solid landmark). */
    public boolean built(int x, int z) {
        if (houseAt(x, z) != null) {
            return true;
        }
        for (Piece piece : piecesByChunk.getOrDefault(chunkKey(x >> 4, z >> 4), List.of())) {
            if (piece.solid() && piece.contains(x, z)) {
                return true;
            }
        }
        return false;
    }

    /** The houses of the town (read only). */
    public List<House> houses() {
        return Collections.unmodifiableList(houses);
    }

    // ------------------------------------------------------------------ doors

    /**
     * Every house opens on a street: its front if the street is there, else a side on an alley or a
     * radial street, else the plot left free in front. A house backing on the street of the terrace above
     * also gets a door from that street onto its second floor (its ground storey is then exactly as tall
     * as the step between the terraces).
     */
    private void doors() {
        Column col = new Column();
        for (House house : houses) {
            int w = house.width();
            int d = house.depth();
            int bestScore = -1;
            for (int local = 0; local < 4; local++) {
                int dir = (house.front + local) & 3;
                int len = local == 0 || local == 2 ? w : d;
                for (int i = 1; i < len - 1; i++) {
                    int m = (len / 2 + ((i & 1) == 0 ? i / 2 : -(i + 1) / 2) + len) % len;
                    if (m < 1 || m > len - 2) {
                        continue;
                    }
                    int[] wall = wallColumn(house, local, m);
                    int ox = wall[0] + RingTerrain.dx(dir);
                    int oz = wall[1] + RingTerrain.dz(dir);
                    streets.classify(ox, oz, col);
                    int score;
                    if (col.street() && col.ground == house.ground && built(ox, oz) == false) {
                        score = local == 0 ? 6 : 5;
                    } else if (col.cls == OrthStreets.CELL && !built(ox, oz) && col.ground == house.ground) {
                        score = local == 0 ? 3 : 2;
                    } else {
                        score = -1;
                    }
                    if (score > bestScore) {
                        bestScore = score;
                        house.doorX = wall[0];
                        house.doorZ = wall[1];
                        house.doorDir = dir;
                    }
                    if (bestScore >= 6) {
                        break;
                    }
                }
                if (bestScore >= 6) {
                    break;
                }
            }
            // The street of the terrace above, behind the house.
            int back = (house.front + 2) & 3;
            int[] wall = wallColumn(house, 2, d > 0 ? w / 2 : 0);
            for (int i = 1; i < w - 1 && house.upDir < 0; i++) {
                int[] c = wallColumn(house, 2, (w / 2 + i) % w == 0 ? 1 : (w / 2 + i) % w);
                int ox = c[0] + RingTerrain.dx(back);
                int oz = c[1] + RingTerrain.dz(back);
                streets.classify(ox, oz, col);
                int step = col.ground - house.ground - 1;
                if ((col.cls == OrthStreets.ARC || col.cls == OrthStreets.RING) && step >= 4 && step <= 8 && !built(ox, oz)) {
                    house.first = step;
                    house.upX = c[0];
                    house.upZ = c[1];
                    house.upDir = back;
                }
            }
            if (house.doorDir < 0) {
                house.doorX = wall[0];
                house.doorZ = wall[1];
                house.doorDir = house.upDir >= 0 ? -1 : house.front;
            }
        }
    }

    /** World column of the wall of a house on a local side (0 front, 1 +u, 2 back, 3 -u) at position m along it. */
    static int[] wallColumn(House house, int local, int m) {
        int f = house.front;
        int w = house.width();
        int d = house.depth();
        int u;
        int v;
        switch (local) {
            case 0 -> {
                u = m;
                v = 0;
            }
            case 1 -> {
                u = w - 1;
                v = m;
            }
            case 2 -> {
                u = w - 1 - m;
                v = d - 1;
            }
            default -> {
                u = 0;
                v = d - 1 - m;
            }
        }
        return switch (f) {
            case 0 -> new int[] {house.x0 + u, house.z0 + v};
            case 2 -> new int[] {house.x1 - u, house.z1 - v};
            case 1 -> new int[] {house.x1 - v, house.z0 + u};
            default -> new int[] {house.x0 + v, house.z1 - u};
        };
    }

    // ------------------------------------------------------------------ inhabitants and signs

    private void placeResidents() {
        int n = 0;
        for (House house : houses) {
            if (house.doorDir < 0 || (hash(house.x0, house.z0, 99) & 31) != 0) {
                continue;
            }
            int x = house.doorX + RingTerrain.dx(house.doorDir);
            int z = house.doorZ + RingTerrain.dz(house.doorDir);
            residents.add(new Resident(house.district, new int[] {x, house.ground + 1, z}, n++ & 1));
        }
    }

    /** Signs to the great square where the radial streets meet the ring road and the arc streets. */
    private void signs() {
        Column col = new Column();
        int[] square = squareFeet;
        for (OrthStreets.Divider divider : streets.dividers()) {
            if (divider.wall()) {
                continue;
            }
            for (int k = 1; k < ring.terraces(); k += 2) {
                double r = ring.terraceStart(k, divider.angle()) + streets.arcWidth(k, ring.district(divider.angle())) + 1.5;
                double a = divider.angle() + (divider.half() + 0.8) / r;
                int x = (int) Math.floor(location.centerX() + Math.cos(a) * r);
                int z = (int) Math.floor(location.centerZ() + Math.sin(a) * r);
                streets.classify(x, z, col);
                if (col.cls != OrthStreets.CELL || built(x, z) || gardenAt(x, z) != null) {
                    continue;
                }
                double fx = -Math.cos(a);
                double fz = -Math.sin(a);
                String arrow = arrow(-fx, -fz, square[0] - x, square[2] - z);
                List<Line> lines = List.of(Line.arrow(arrow, "abysse.sign.to_square"), Line.literal(""),
                        Line.of("abysse.district." + col.district.id), Line.literal(""));
                signPost(x, col.ground, z, new Sign(rotation(fx, fz), false, lines));
            }
        }
    }

    // ------------------------------------------------------------------ chunks

    /** Whether any block of the town may lie in the columns [x0, x1] × [z0, z1]. */
    public boolean touches(int x0, int z0, int x1, int z1) {
        double min = location.minDistance(x0 + 0.5, z0 + 0.5, x1 + 0.5, z1 + 0.5);
        double max = location.maxDistance(x0 + 0.5, z0 + 0.5, x1 + 0.5, z1 + 0.5);
        return min < RingTerrain.LAND_MAX * ring.scale() + 4.0 && max > rim - 40.0;
    }

    /** The plan of chunk (chunkX, chunkZ) with a one-block margin, or null where the town has nothing. */
    public Plan plan(int chunkX, int chunkZ) {
        int x0 = (chunkX << 4) - 1;
        int z0 = (chunkZ << 4) - 1;
        if (!touches(x0 - MARGIN, z0 - MARGIN, x0 + SPAN + MARGIN, z0 + SPAN + MARGIN)) {
            return null;
        }
        Plan plan = new Plan(x0, z0);
        int rx = x0 - MARGIN;
        int rz = z0 - MARGIN;
        Column[] cols = new Column[REGION * REGION];
        boolean[] occupied = new boolean[REGION * REGION];
        for (int lz = 0; lz < REGION; lz++) {
            for (int lx = 0; lx < REGION; lx++) {
                int x = rx + lx;
                int z = rz + lz;
                cols[lz * REGION + lx] = streets.classify(x, z, new Column());
                occupied[lz * REGION + lx] = built(x, z);
            }
        }
        HouseBuilder.Ground ground = (x, z) -> {
            int lx = x - rx;
            int lz = z - rz;
            if (lx >= 0 && lz >= 0 && lx < REGION && lz < REGION) {
                Column c = cols[lz * REGION + lx];
                return occupied[lz * REGION + lx] || c.cls == OrthStreets.WALL;
            }
            return built(x, z) || streets.classify(x, z, new Column()).cls == OrthStreets.WALL;
        };
        OrthGround.ground(this, plan, cols, occupied, rx, rz, REGION, MARGIN);
        HouseBuilder.Sink sink = plan::put;
        for (Garden garden : gardensByChunk.getOrDefault(chunkKey(chunkX, chunkZ), List.of())) {
            OrthGround.garden(this, garden, sink, ground);
        }
        for (House house : housesByChunk.getOrDefault(chunkKey(chunkX, chunkZ), List.of())) {
            HouseBuilder.draw(house, sink, ground);
        }
        for (Piece piece : piecesByChunk.getOrDefault(chunkKey(chunkX, chunkZ), List.of())) {
            piece.draw().accept(sink);
        }
        OrthGround.trees(this, plan, cols, occupied, rx, rz, REGION);
        for (int cx = chunkX - 1; cx <= chunkX + 1; cx++) {
            for (int cz = chunkZ - 1; cz <= chunkZ + 1; cz++) {
                for (int[] f : fixed.getOrDefault(chunkKey(cx, cz), List.of())) {
                    plan.put(f[0], f[1], f[2], f[3]);
                    if (f[4] >= 0) {
                        plan.extras.put(key(f[0], f[1], f[2]), extras.get(f[4]));
                    }
                }
            }
        }
        return plan.empty() ? null : plan;
    }

    // ------------------------------------------------------------------ what the server needs

    /** Places of work and rest of the citizens of the centre, one per trade. */
    public List<Spot> spots() {
        return Collections.unmodifiableList(spots);
    }

    /** Item frames of the museum: {x, y, z, facing 0..3 or 4 up}. */
    public List<int[]> frames() {
        return Collections.unmodifiableList(frames);
    }

    /** Hubs of the windmills' sails: {x, y, z, facing}. */
    public List<int[]> sails() {
        return Collections.unmodifiableList(sails);
    }

    /** Hubs of the sails in the columns [x0, x1] × [z0, z1]. */
    public List<int[]> sails(int x0, int z0, int x1, int z1) {
        List<int[]> in = new ArrayList<>();
        for (int[] s : sails) {
            if (s[0] >= x0 && s[0] <= x1 && s[2] >= z0 && s[2] <= z1) {
                in.add(s);
            }
        }
        return in;
    }

    public List<Resident> residents() {
        return Collections.unmodifiableList(residents);
    }

    /** The named buildings of the centre (titles on entering, commands). */
    public List<Place> places() {
        return Collections.unmodifiableList(places);
    }

    /** Feet position on the square, and the yaw facing the guild. */
    public int[] squareFeet() {
        return squareFeet.clone();
    }

    public float squareYaw() {
        return squareYaw;
    }

    public int[] platformEnd() {
        return platformEnd.clone();
    }

    /** Feet at the inner mouth of the tunnel (top of the avenue) and on the quay of the port. */
    public int[] tunnelInner() {
        return tunnelInner.clone();
    }

    public int[] tunnelOuter() {
        return tunnelOuter.clone();
    }

    /** Named viewpoints for the commands (sea, mill, wall, south, stilts), feet and yaw. */
    public Map<String, int[]> viewpoints() {
        return Collections.unmodifiableMap(viewpoints);
    }

    /** Feet on the ring road in the middle of a quarter. */
    public int[] districtFeet(District district) {
        double a = ring.sectorMiddle(district);
        int k = streets.ringTerrace();
        double r = ring.terraceStart(k, a) + 2.5;
        int x = (int) Math.floor(location.centerX() + Math.cos(a) * r);
        int z = (int) Math.floor(location.centerZ() + Math.sin(a) * r);
        return new int[] {x, ring.terraceFloor(k) + 1, z};
    }

    /** Whether a block lies in the town or on its island: no monster spawns there. */
    public boolean inCity(int x, int y, int z) {
        if (y < Y_LO || y > Y_HI + 32) {
            return false;
        }
        double r = location.distance(x + 0.5, z + 0.5);
        if (r < rim - 40.0) {
            return false;
        }
        return r < RingTerrain.LAND_MAX * ring.scale() && y >= RingTerrain.SEA - 8;
    }

    /** The quarter at a block of the town (between the rim and the foot of the mountain), or null. */
    public District district(int x, int y, int z) {
        double r = location.distance(x + 0.5, z + 0.5);
        double a = ring.angle(x, z);
        if (!inCity(x, y, z) || r < rim - 20.0 || r > ring.foot(a)) {
            return null;
        }
        return ring.district(a);
    }

    /** Whether the column belongs to the quays of the port. */
    public boolean quay(int x, int z) {
        double[] c = ring.cove();
        return Math.hypot(x + 0.5 - c[0], z + 0.5 - c[1]) < ring.coveRadius() + 16.0;
    }

    public RingTerrain ring() {
        return ring;
    }

    public OrthStreets streets() {
        return streets;
    }

    /**
     * Share of the block ground of a quarter (between the streets: the plots) covered by buildings. The
     * planned gardens and little squares count as open ground.
     */
    public double coverage(District district) {
        int reach = (int) Math.ceil(ring.plateauOuter() + 6.0);
        int cx = location.centerX();
        int cz = location.centerZ();
        Column col = new Column();
        long total = 0;
        long covered = 0;
        for (int x = cx - reach; x <= cx + reach; x++) {
            for (int z = cz - reach; z <= cz + reach; z++) {
                double r = location.distance(x + 0.5, z + 0.5);
                if (r < rim + RingTerrain.RIM_EDGE || r > reach) {
                    continue;
                }
                streets.classify(x, z, col);
                if (col.district != district || col.cls != OrthStreets.CELL) {
                    continue;
                }
                total++;
                if (built(x, z)) {
                    covered++;
                }
            }
        }
        return total == 0 ? 0.0 : covered / (double) total;
    }
}
