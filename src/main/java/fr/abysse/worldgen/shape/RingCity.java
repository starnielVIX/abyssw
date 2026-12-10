package fr.abysse.worldgen.shape;

import fr.abysse.worldgen.shape.OrthBuildings.Kind;
import fr.abysse.worldgen.shape.OrthBuildings.Lot;
import fr.abysse.worldgen.shape.RingTerrain.District;
import fr.abysse.worldgen.shape.RingTerrain.Summit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntBinaryOperator;

/**
 * Orth all around the hole (series 2, step 3): six quarters on the terraces of the plateau
 * ({@link RingTerrain}), the rim road running round the whole hole, the streets climbing the terraces,
 * houses clinging to the wall, mills and watchtowers on the summits, the port at the foot of the outer
 * cliff with its tunnel to the centre, and the centre itself: the square with its map, the useful
 * buildings and the descent platform. The ground (terraces, stairs, square, trail, pads) belongs to
 * {@link RingTerrain}; this class only adds what stands on it, chunk by chunk.
 *
 * <p>The centre is laid out by hand in the frame of the square, the other quarters are drawn from the
 * seed. Every chunk is a function of this plan: {@link #plan(int, int)}.
 */
public final class RingCity {
    /** Lowest and highest block a chunk of the town can change. */
    public static final int Y_LO = 20;
    public static final int Y_HI = 300;
    private static final int SPAN = 18;
    private static final int HEIGHT = Y_HI - Y_LO + 1;
    private static final IntBinaryOperator NO_SEA = (x, z) -> RingTerrain.CLIFF_FOOT;
    /** Deck of the quays, one block above the sea. */
    public static final int QUAY = RingTerrain.SEA + 1;
    static final double QUAY_WIDTH = 9.0;
    static final double JETTY_LENGTH = 28.0;
    static final double JETTY_SPACING = 60.0;
    static final double TUNNEL_HALF = 2.5;
    static final double TUNNEL_GRADE = 0.8;
    static final int TUNNEL_HEIGHT = 4;
    /** Floor of the walkways along the wall in the cliff quarter: one storey under the rim. */
    static final int WALKWAY = RingTerrain.RIM_TOP - 4;
    /** Radius of the map engraved on the square. */
    static final int MAP_RADIUS = 11;
    private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};

    // Column classes of the plateau.
    private static final byte HOLE = 0;
    private static final byte STRIP = 1;
    private static final byte PARAPET_BAND = 2;
    private static final byte ROAD = 3;
    private static final byte STREET = 4;
    private static final byte FREE = 5;
    private static final byte SQUARE = 6;
    private static final byte LOT = 7;
    private static final byte MOUNT = 8;
    private static final byte SEA = 9;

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

    /** Where an inhabitant of a decorative quarter strolls (feet position) and how it looks. */
    public record Resident(District district, int[] spot, int variant) {
    }

    /** A named building of the centre: its box and the feet position in front of its door. */
    public record Place(String id, int[] min, int[] max, int[] entry) {
        public boolean contains(int x, int y, int z) {
            return x >= min[0] && x <= max[0] && y >= min[1] && y <= max[1] && z >= min[2] && z <= max[2];
        }
    }

    private record Placed(Lot lot, District district, String place) {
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

    private final AbyssShape shape;
    private final RingTerrain ring;
    private final AbyssLocation location;
    private final long seed;
    private final double rim;
    /** +1 when the port lies at increasing angles from the centre, else -1. */
    private final int portSide;
    private final double portFar;
    private final List<Placed> lots = new ArrayList<>();
    private final Map<Long, List<Placed>> lotsByChunk = new HashMap<>();
    /** Blocks set once for good (signs, bridges, walkways, ways onto the wall houses): {x, y, z, code, extra or -1}. */
    private final Map<Long, List<int[]>> fixed = new HashMap<>();
    private final List<Extra> extras = new ArrayList<>();
    private final List<Spot> spots = new ArrayList<>();
    private final List<int[]> frames = new ArrayList<>();
    private final List<int[]> sails = new ArrayList<>();
    private final List<Resident> residents = new ArrayList<>();
    private final List<Place> places = new ArrayList<>();
    private final List<double[]> jetties = new ArrayList<>();
    private final List<double[]> warehouses = new ArrayList<>();
    /** Columns where the parapet of the rim opens (the way onto a house on the wall). */
    private final Map<Long, Boolean> gaps = new HashMap<>();
    private int[] squareFeet;
    private float squareYaw;
    private int[] platformEnd;
    private int[] tunnelInner;
    private int[] tunnelOuter;

    public RingCity(AbyssShape shape) {
        this.shape = shape;
        this.ring = shape.ring();
        this.location = shape.location();
        this.seed = OrthBuildings.mix(ring.seed() + 0x0A1L);
        this.rim = ring.rim();
        this.portSide = RingTerrain.wrap(ring.tunnelAngle() - ring.downtownAngle()) >= 0 ? 1 : -1;
        this.portFar = Math.toRadians(5.0) + District.PORT.width - Math.toRadians(2.0);
        downtown();
        summits();
        port();
        stacks();
        quarters();
        bridges();
        roadSigns();
        for (Placed placed : lots) {
            index(placed);
        }
    }

    // ------------------------------------------------------------------ helpers

    public static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | (y & 0xFFFL);
    }

    private static long chunkKey(int chunkX, int chunkZ) {
        return (long) chunkX << 32 ^ (chunkZ & 0xFFFFFFFFL);
    }

    private static long columnKey(int x, int z) {
        return (long) x << 32 ^ (z & 0xFFFFFFFFL);
    }

    private double radius(int x, int z) {
        return location.distance(x + 0.5, z + 0.5);
    }

    private int[] column(double a, double r) {
        return new int[] {(int) Math.floor(location.centerX() + Math.cos(a) * r), (int) Math.floor(location.centerZ() + Math.sin(a) * r)};
    }

    private long hash(int x, int z, int salt) {
        return OrthBuildings.mix(seed + x * 0x9E3779B97F4A7C15L + z * 0xC2B2AE3D27D4EB4FL + salt * 0x165667B19E3779F9L);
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

    private void fix(int x, int y, int z, int code, Extra extra) {
        int id = -1;
        if (extra != null) {
            id = extras.size();
            extras.add(extra);
        }
        fixed.computeIfAbsent(chunkKey(x >> 4, z >> 4), k -> new ArrayList<>()).add(new int[] {x, y, z, code, id});
    }

    private void fix(int x, int y, int z, OrthPart part) {
        fix(x, y, z, part.code(), null);
    }

    private void signPost(int x, int y, int z, Sign sign) {
        fix(x, y + 1, z, OrthPart.FENCE);
        fix(x, y + 2, z, OrthPart.SIGN.code(), sign);
    }

    private void index(Placed placed) {
        Lot lot = placed.lot();
        for (int cx = (lot.minX - 2) >> 4; cx <= (lot.maxX + 2) >> 4; cx++) {
            for (int cz = (lot.minZ - 2) >> 4; cz <= (lot.maxZ + 2) >> 4; cz++) {
                lotsByChunk.computeIfAbsent(chunkKey(cx, cz), k -> new ArrayList<>()).add(placed);
            }
        }
    }

    /** Draws a lot once to learn where its citizen, frames, sails and banners are. */
    private void survey(Placed placed) {
        Lot lot = placed.lot();
        String design = placed.place();
        OrthBuildings.draw((x, y, z, code) -> {
            OrthPart part = OrthPart.of(code);
            if (part == OrthPart.BANNER && design != null) {
                fix(x, y, z, code, new Banner(design));
            } else if (part == OrthPart.HANGING_SIGN && design != null) {
                fix(x, y, z, code, new Sign(0, true, List.of(Line.of("abysse.place." + design), Line.literal(""), Line.literal(""), Line.literal(""))));
            }
        }, lot);
        if (lot.kind.role != null && lot.work != null && placed.district() == District.DOWNTOWN && design != null) {
            spots.add(new Spot(lot.kind.role, lot.work, lot.home));
        }
        frames.addAll(lot.frames);
        sails.addAll(lot.sails);
    }

    // ------------------------------------------------------------------ the centre

    private int[] sq(double a, double b) {
        double[] p = ring.squarePoint(a, b);
        return new int[] {(int) Math.floor(p[0]), (int) Math.floor(p[1])};
    }

    /** The useful buildings round the square, its map, its signs and the descent platform. */
    private void downtown() {
        int f = ring.squareFacing();
        int side = (f + 1) & 3;
        int front = ring.squareFront();
        int y = ring.squareY();
        int towardHole = (f + 2) & 3;
        addDowntown(Kind.GUILD, 0, front + 53, towardHole, "guild");
        addDowntown(Kind.MUSEUM, -30, front + 55, towardHole, "museum");
        addDowntown(Kind.MARKET, 30, front + 55, towardHole, "market");
        addDowntown(Kind.MILL, -46, front + 56, towardHole, "mill");
        addDowntown(Kind.INN, -45, front + 34, side, "inn");
        addDowntown(Kind.FORGE, -45, front + 16, side, "forge");
        addDowntown(Kind.ORPHANAGE, 46, front + 28, (side + 2) & 3, "orphanage");
        addDowntown(Kind.HARBOUR, 46, front + 8, (side + 2) & 3, "harbour");
        // The descent platform over the void, beside the stairs down to the first route.
        int[] end = sq(8, -13);
        platformEnd = new int[] {end[0], RingTerrain.RIM_TOP + 1, end[1]};
        int[] pmin = sq(4, -14);
        int[] pmax = sq(12, 0);
        places.add(new Place("platform", new int[] {Math.min(pmin[0], pmax[0]), RingTerrain.RIM_TOP, Math.min(pmin[1], pmax[1])},
                new int[] {Math.max(pmin[0], pmax[0]), RingTerrain.RIM_TOP + 12, Math.max(pmin[1], pmax[1])}, platformEnd));
        int[] ps = sq(5, -2);
        double[] out = {DX(f), DZ(f)};
        signPost(ps[0], RingTerrain.RIM_TOP, ps[1], new Sign(rotation(out[0], out[1]), false, List.of(
                Line.of("abysse.place.platform"), Line.literal(""), Line.of("abysse.sign.layer_one"), Line.literal(""))));
        // Where a player lands on the square: on the near side of the map, facing the guild.
        int[] feet = sq(0, front + 8);
        squareFeet = new int[] {feet[0], y + 1, feet[1]};
        squareYaw = (float) Math.toDegrees(Math.atan2(-DX(f), DZ(f)));
        // Signs round the map: each lists what lies ahead of its reader.
        int[] centre = sq(0, front + 24);
        List<Place> targets = new ArrayList<>(places);
        int[][] offsets = {{0, -MAP_RADIUS - 2}, {0, MAP_RADIUS + 2}, {-MAP_RADIUS - 2, 0}, {MAP_RADIUS + 2, 0}};
        for (int[] o : offsets) {
            int[] at = sq(o[0], front + 24 + o[1]);
            // The text faces away from the map; its reader looks across the map.
            double fx = at[0] - centre[0];
            double fz = at[1] - centre[1];
            double n = Math.hypot(fx, fz);
            fx /= n;
            fz /= n;
            final double rx = -fx;
            final double rz = -fz;
            List<Place> ahead = new ArrayList<>(targets);
            ahead.sort((p, q) -> Double.compare(-((p.entry()[0] - at[0]) * rx + (p.entry()[2] - at[1]) * rz),
                    -((q.entry()[0] - at[0]) * rx + (q.entry()[2] - at[1]) * rz)));
            List<Line> lines = new ArrayList<>();
            for (Place p : ahead.subList(0, Math.min(4, ahead.size()))) {
                lines.add(Line.arrow(arrow(rx, rz, p.entry()[0] - at[0], p.entry()[2] - at[1]), "abysse.place." + p.id()));
            }
            signPost(at[0], y, at[1], new Sign(rotation(fx, fz), false, lines));
        }
        // A name board in front of each building.
        for (Placed placed : List.copyOf(lots)) {
            Lot lot = placed.lot();
            int[] at = lot.at(lot.width / 2 + 2, -1, 0);
            signPost(at[0], at[1], at[2], new Sign(rotation(DX(lot.facing), DZ(lot.facing)), false, List.of(Line.literal(""),
                    Line.of("abysse.place." + placed.place()), Line.literal(""), Line.literal(""))));
        }
    }

    private static int DX(int dir) {
        return OrthBuildings.DX[dir];
    }

    private static int DZ(int dir) {
        return OrthBuildings.DZ[dir];
    }

    private void addDowntown(Kind kind, int a, int b, int facing, String id) {
        int[] c = sq(a, b);
        Lot lot = new Lot(kind, c[0], c[1], ring.squareY(), kind.width, kind.depth, facing, OrthBuildings.mix(kind.ordinal() + 7L));
        Placed placed = new Placed(lot, District.DOWNTOWN, id);
        lots.add(placed);
        survey(placed);
        places.add(new Place(id, new int[] {lot.minX, lot.y, lot.minZ}, new int[] {lot.maxX, lot.y + 64, lot.maxZ}, lot.at(lot.width / 2, -1, 1)));
    }

    /** The square's ground: paving with lines of quartz, the map, lantern posts. */
    private void squareColumn(Plan plan, int x, int z, int s, boolean lotColumn) {
        int[] l = ring.squareLocal(x, z);
        int front = ring.squareFront();
        if (l[1] < front || Math.abs(l[0]) > RingTerrain.SQUARE_HALF) {
            // The grand stair down to the rim road.
            plan.put(x, s, z, OrthPart.PAVING);
            return;
        }
        int a = l[0];
        int b = l[1] - front;
        double m = Math.hypot(a, b - 24);
        if (m <= MAP_RADIUS + 0.5) {
            plan.put(x, s, z, mapCode(x, z, a, b - 24, m));
            return;
        }
        boolean line = Math.floorMod(a, 8) == 0 || Math.floorMod(b, 8) == 0;
        plan.put(x, s, z, line ? OrthPart.SMOOTH_QUARTZ : OrthPart.PAVING);
        if (!lotColumn && Math.floorMod(a + 4, 16) == 0 && Math.floorMod(b - 4, 16) == 0 && m > MAP_RADIUS + 3) {
            plan.put(x, s + 1, z, OrthPart.FENCE);
            plan.put(x, s + 2, z, OrthPart.FENCE);
            plan.put(x, s + 3, z, OrthPart.LANTERN);
        }
    }

    /** One stone of the map of the town: the hole, the quarters in their colours, the mountains, the sea, "you are here". */
    private int mapCode(int x, int z, int a, int b, double m) {
        if (m > MAP_RADIUS - 0.5) {
            return OrthPart.CHISELED.code();
        }
        // The map keeps the true bearings: the same direction on the map as in the world.
        int[] centre = sq(0, ring.squareFront() + 24);
        double vx = x - centre[0];
        double vz = z - centre[1];
        double angle = Math.atan2(vz, vx);
        double worldR = m / (MAP_RADIUS - 0.5) * 880.0 * ring.scale();
        int colour;
        if (worldR < rim) {
            colour = 15;
        } else if (worldR < ring.plateauOuter()) {
            double here = Math.abs(RingTerrain.wrap(angle - ring.downtownAngle()));
            double hereR = Math.abs(worldR - (rim + ring.squareFront() + 24));
            if (here < 0.14 && hereR < 50.0 * ring.scale()) {
                return OrthPart.GOLD.code();
            }
            colour = switch (ring.district(angle)) {
                case DOWNTOWN -> 14;
                case PORT -> 3;
                case MILLS -> 4;
                case CLIFFS -> 12;
                case TOWERS -> 10;
                case FAUBOURG -> 1;
            };
        } else if (worldR < RingTerrain.RIDGE_OUTER * ring.scale()) {
            colour = 7;
        } else {
            colour = 11;
        }
        return OrthPart.MOSAIC.code(colour >> 2, colour & 3);
    }

    /** The descent platform: a deck over the void at the level of the rim, a crane with its pulleys. */
    private void platformColumn(Plan plan, int x, int z) {
        int[] l = ring.squareLocal(x, z);
        int a = l[0];
        int b = l[1];
        if (a < 4 || a > 12 || b < -14 || b > -1 || ring.district(ring.angle(x, z)) != District.DOWNTOWN) {
            return;
        }
        int y = RingTerrain.RIM_TOP;
        int f = ring.squareFacing();
        plan.put(x, y, z, OrthPart.DECK);
        for (int k = 1; k <= 12; k++) {
            plan.put(x, y + k, z, OrthPart.AIR);
        }
        boolean edge = a == 4 || a == 12 || b == -14;
        if (edge && b < -2) {
            plan.put(x, y + 1, z, OrthPart.FENCE);
            if ((a == 4 || a == 12) && (b == -14 || b == -8)) {
                plan.put(x, y + 2, z, OrthPart.LANTERN);
            }
        }
        // Under the deck: beams back into the wall.
        if (a == 4 || a == 12 || a == 8) {
            plan.put(x, y - 1, z, OrthPart.LOG.code((f & 1) == 1 ? 1 : 2, 0));
        }
        // The crane: a mast, a jib out over the void, a chain and a load hanging from its pulley.
        if (a == 11 && b == -3) {
            for (int k = 1; k <= 9; k++) {
                plan.put(x, y + k, z, OrthPart.LOG);
            }
            plan.put(x, y + 10, z, OrthPart.GRINDSTONE.code(0, (f + 1) & 3));
        }
        if (a == 11 && b <= -3 && b >= -13) {
            plan.put(x, y + 9, z, b == -3 ? OrthPart.LOG.code() : OrthPart.LOG.code((f & 1) == 1 ? 1 : 2, 0));
        }
        if (a == 11 && b == -13) {
            plan.put(x, y + 10, z, OrthPart.GRINDSTONE.code(0, (f + 1) & 3));
            for (int k = 4; k <= 8; k++) {
                plan.put(x, y + k, z, OrthPart.CHAIN);
            }
            plan.put(x, y + 3, z, OrthPart.BARREL);
        }
        if (a == 10 && b == -4) {
            plan.put(x, y + 1, z, OrthPart.GRINDSTONE.code(0, f));
        }
        if (a == 5 && b == -12) {
            plan.put(x, y + 1, z, OrthPart.BARREL);
            plan.put(x, y + 2, z, OrthPart.BARREL);
        }
    }

    // ------------------------------------------------------------------ the summits

    private void summits() {
        for (Summit summit : ring.summits()) {
            double[] c = summitCentre(summit);
            Kind kind = switch (summit.kind()) {
                case MILL -> Kind.WINDMILL;
                case WATCHTOWER -> Kind.WATCHTOWER;
                case LIGHTHOUSE -> Kind.LIGHTHOUSE;
            };
            int facing = RingTerrain.cardinal(summit.angle() + Math.PI);
            Lot lot = new Lot(kind, (int) Math.floor(c[0]), (int) Math.floor(c[1]), summit.floor(), kind.width, kind.depth, facing,
                    hash((int) c[0], (int) c[1], 3));
            Placed placed = new Placed(lot, ring.district(summit.angle()), null);
            lots.add(placed);
            survey(placed);
        }
    }

    private double[] summitCentre(Summit summit) {
        return ring.summitCentre(summit);
    }

    // ------------------------------------------------------------------ the port

    /** Angle measured from the tunnel towards the far end of the port. */
    private double portDelta(double a) {
        return RingTerrain.wrap(a - ring.tunnelAngle()) * portSide;
    }

    private void port() {
        double cliff = ring.cliff(ring.tunnelAngle());
        double rc = cliff + QUAY_WIDTH;
        int n = 0;
        for (double d = Math.toRadians(8.0); d < portFar - Math.toRadians(2.0); d += JETTY_SPACING / rc) {
            jetties.add(new double[] {RingTerrain.wrap(ring.tunnelAngle() + portSide * d), n++ % 2 == 0 ? 1 : -1});
            double w = d + JETTY_SPACING / rc / 2.0;
            if (w < portFar - Math.toRadians(3.0)) {
                warehouses.add(new double[] {RingTerrain.wrap(ring.tunnelAngle() + portSide * w)});
            }
        }
        // The tunnel's two mouths, and their signs.
        double t = ring.tunnelAngle();
        int[] inner = column(t, ring.plateauOuter() - 4.0);
        int topFloor = ring.terraceFloor(ring.terraces() - 1);
        tunnelInner = new int[] {inner[0], topFloor + 1, inner[1]};
        int[] outer = column(t, cliff + 3.0);
        tunnelOuter = new int[] {outer[0], QUAY + 1, outer[1]};
        double ux = Math.cos(t);
        double uz = Math.sin(t);
        int[] innerSign = column(t + 4.5 / ring.plateauOuter(), ring.plateauOuter() - 6.0);
        signPost(innerSign[0], topFloor, innerSign[1], new Sign(rotation(-ux, -uz), false, List.of(
                Line.of("abysse.place.tunnel"), Line.literal(""), Line.arrow("↑", "abysse.district.port"), Line.literal(""))));
        int[] outerSign = column(t - portSide * 4.5 / cliff, cliff + 2.0);
        signPost(outerSign[0], QUAY, outerSign[1], new Sign(rotation(ux, uz), false, List.of(
                Line.of("abysse.place.tunnel"), Line.literal(""), Line.arrow("↑", "abysse.sign.to_downtown"), Line.literal(""))));
        places.add(new Place("tunnel", new int[] {Math.min(inner[0], outer[0]) - 4, QUAY, Math.min(inner[1], outer[1]) - 4},
                new int[] {Math.max(inner[0], outer[0]) + 4, topFloor + 6, Math.max(inner[1], outer[1]) + 4}, tunnelInner));
    }

    private boolean inPort(double a) {
        double d = portDelta(a);
        return d >= -Math.toRadians(1.5) && d <= portFar;
    }

    /** Tunnel floor at a distance {@code along} from the centre along its axis. */
    private int tunnelFloor(double along, double cliff) {
        int top = ring.terraceFloor(ring.terraces() - 1);
        if (along >= cliff) {
            return QUAY;
        }
        return Math.min(top, QUAY + (int) Math.floor(TUNNEL_GRADE * (cliff - along)));
    }

    /** The great tunnel from the quays up to the top terrace of the centre. */
    private boolean tunnelColumn(Plan plan, int x, int z) {
        double t = ring.tunnelAngle();
        double ux = Math.cos(t);
        double uz = Math.sin(t);
        double px = x + 0.5 - location.centerX();
        double pz = z + 0.5 - location.centerZ();
        double along = px * ux + pz * uz;
        double lateral = -px * uz + pz * ux;
        double cliff = ring.cliff(t);
        if (Math.abs(lateral) > TUNNEL_HALF + 1.0 || along < ring.plateauOuter() - 3.0 || along > cliff + 1.0) {
            return false;
        }
        int floor = tunnelFloor(along, cliff);
        boolean walls = along >= ring.plateauOuter();
        if (Math.abs(lateral) > TUNNEL_HALF) {
            if (walls) {
                for (int y = floor; y <= floor + TUNNEL_HEIGHT + 1; y++) {
                    plan.put(x, y, z, OrthPart.WALL);
                }
            }
            return true;
        }
        int code = OrthPart.PAVING.code();
        for (int d = 0; d < 4; d++) {
            int nx = x + DX(d);
            int nz = z + DZ(d);
            double na = (nx + 0.5 - location.centerX()) * ux + (nz + 0.5 - location.centerZ()) * uz;
            if (tunnelFloor(na, cliff) == floor + 1) {
                code = OrthPart.STAIR.code(0, d);
                break;
            }
        }
        plan.put(x, floor, z, code);
        for (int y = floor + 1; y <= floor + TUNNEL_HEIGHT; y++) {
            plan.put(x, y, z, OrthPart.AIR);
        }
        if (walls) {
            plan.put(x, floor + TUNNEL_HEIGHT + 1, z, OrthPart.WALL);
            if (Math.abs(lateral) < 0.5 && Math.floorMod((int) Math.floor(along), 7) == 0) {
                plan.put(x, floor + TUNNEL_HEIGHT, z, OrthPart.HANGING_LANTERN);
            }
        }
        return true;
    }

    /** The quays on stilts, the jetties, the boats moored along them, the warehouses dug into the cliff. */
    private void portColumn(Plan plan, int x, int z, double r, double a) {
        if (!inPort(a)) {
            return;
        }
        double cliff = ring.cliff(a);
        boolean stilt = (x & 3) == 0 && (z & 3) == 0;
        // Warehouses dug into the rock, their doors on the quay.
        if (r >= cliff - 11.0 && r < cliff + 0.5) {
            for (double[] w : warehouses) {
                double v = RingTerrain.wrap(a - w[0]) * r;
                if (Math.abs(v) > 4.5) {
                    continue;
                }
                boolean door = r >= cliff - 2.0;
                if (door && Math.abs(v) > 1.5) {
                    return;
                }
                plan.put(x, QUAY, z, OrthPart.PAVING);
                int height = door ? 3 : 4;
                for (int y = QUAY + 1; y <= QUAY + height; y++) {
                    plan.put(x, y, z, OrthPart.AIR);
                }
                if (!door && Math.abs(v) > 3.5) {
                    long h = hash(x, z, 11);
                    plan.put(x, QUAY + 1, z, (h & 3) == 0 ? OrthPart.HAY : OrthPart.BARREL);
                    if ((h >>> 8 & 1) == 0) {
                        plan.put(x, QUAY + 2, z, OrthPart.BARREL);
                    }
                }
                if (!door && Math.abs(v) < 0.5 && Math.floorMod((int) Math.floor(r), 4) == 0) {
                    plan.put(x, QUAY + 4, z, OrthPart.HANGING_LANTERN);
                }
                return;
            }
            return;
        }
        if (r < cliff) {
            return;
        }
        if (r <= cliff + QUAY_WIDTH) {
            plan.put(x, QUAY, z, OrthPart.DECK);
            if (stilt) {
                for (int y = RingTerrain.CLIFF_FOOT + 1; y < QUAY; y++) {
                    plan.put(x, y, z, OrthPart.LOG);
                }
            }
            boolean rail = r > cliff + QUAY_WIDTH - 1.0;
            boolean jetty = false;
            for (double[] j : jetties) {
                jetty |= Math.abs(RingTerrain.wrap(a - j[0])) * r <= 1.5;
            }
            if (rail && !jetty) {
                plan.put(x, QUAY + 1, z, OrthPart.FENCE);
                if (Math.floorMod((int) Math.floor(a * r), 10) == 0) {
                    plan.put(x, QUAY + 2, z, OrthPart.LANTERN);
                }
            } else if (r < cliff + 2.0 && (hash(x, z, 12) & 15) == 0 && portDelta(a) > Math.toRadians(1.5)) {
                plan.put(x, QUAY + 1, z, OrthPart.BARREL);
            }
            return;
        }
        for (double[] j : jetties) {
            double v = RingTerrain.wrap(a - j[0]) * r;
            double u = r - cliff;
            if (Math.abs(v) <= 1.5 && u <= JETTY_LENGTH) {
                plan.put(x, QUAY, z, OrthPart.DECK);
                if (stilt || u > JETTY_LENGTH - 1.0 && Math.abs(v) > 1.0) {
                    for (int y = RingTerrain.CLIFF_FOOT + 1; y < QUAY; y++) {
                        plan.put(x, y, z, OrthPart.LOG);
                    }
                }
                if (u > JETTY_LENGTH - 1.0 && Math.abs(v) < 0.5) {
                    plan.put(x, QUAY + 1, z, OrthPart.FENCE);
                    plan.put(x, QUAY + 2, z, OrthPart.LANTERN);
                }
                return;
            }
            // A boat moored along every jetty, on alternate sides.
            double bv = v * j[1] - 4.5;
            double bu = u - 14.0;
            if (Math.abs(bv) <= 1.5 && bu >= 0.0 && bu < 11.0) {
                boat(plan, x, z, (int) Math.floor(bu), (int) Math.round(bv));
                return;
            }
        }
    }

    /** A small sailing boat built of planks: u along it (0 bow … 10 stern), v across (-1, 0, 1). */
    private static void boat(Plan plan, int x, int z, int u, int v) {
        int sea = RingTerrain.SEA;
        boolean end = u == 0 || u == 10;
        if (end && v != 0) {
            return;
        }
        plan.put(x, sea - 1, z, OrthPart.PLANKS);
        if (end) {
            plan.put(x, sea, z, OrthPart.PLANKS);
            plan.put(x, sea + 1, z, OrthPart.FENCE);
            return;
        }
        if (v != 0) {
            plan.put(x, sea, z, OrthPart.PLANKS);
            plan.put(x, sea + 1, z, OrthPart.FENCE);
        } else {
            plan.put(x, sea, z, OrthPart.AIR);
        }
        if (u == 5 && v == 0) {
            for (int y = sea; y <= sea + 7; y++) {
                plan.put(x, y, z, OrthPart.FENCE);
            }
        }
        if (u == 6) {
            for (int y = sea + 3; y <= sea + 6; y++) {
                plan.put(x, y, z, OrthPart.WOOL);
            }
        }
        if (u == 9 && v == 0) {
            plan.put(x, sea, z, OrthPart.LANTERN);
        }
    }

    // ------------------------------------------------------------------ houses on the wall

    /** Radius where the void ends at this angle and height. */
    private double wall(double a, int y) {
        int d = 64 - y;
        double r = rim - AbyssShape.WALL_AMPLITUDE;
        double best = r;
        for (; r < rim + AbyssShape.WALL_AMPLITUDE; r += 0.5) {
            int[] c = column(a, r);
            if (r < shape.voidRadius(d) + shape.wallOffset(c[0], d, c[1])) {
                best = r;
            }
        }
        return best;
    }

    private boolean nearRampOrStream(double a, double distance) {
        for (int route = 0; route < AbyssRoutes.COUNT; route++) {
            int[] head = shape.routes().points(route).get(0);
            if (Math.abs(RingTerrain.wrap(a - ring.angle(head[0], head[2]))) * rim < distance) {
                return true;
            }
        }
        for (RingTerrain.Stream stream : ring.streams()) {
            if (Math.abs(RingTerrain.wrap(a - ring.streamAngle(stream, rim))) * rim < 14.0) {
                return true;
            }
        }
        return false;
    }

    /**
     * Houses clinging to the wall below the rim: close together and tall in the cliff quarter (with
     * walkways along the wall between them), one now and then elsewhere. Never near a route, a ramp
     * or a stream's fall.
     */
    private void stacks() {
        double a = 0.0;
        Lot previous = null;
        double previousAngle = 0.0;
        double step;
        for (; a < Math.PI * 2.0; a += step) {
            District district = ring.district(a);
            boolean cliffs = district == District.CLIFFS;
            step = (cliffs ? 22.0 : 160.0) / rim;
            if (nearRampOrStream(a, 40.0)) {
                previous = null;
                continue;
            }
            long h = hash((int) Math.round(a * 1000), 0, 21);
            int storeys = cliffs ? 6 + (int) Math.floorMod(h, 5L) : 2 + (int) Math.floorMod(h, 2L);
            Lot lot = null;
            for (; storeys >= (cliffs ? 2 : 1) && lot == null; storeys--) {
                lot = stack(a, storeys, cliffs, h);
            }
            if (lot == null) {
                previous = null;
                continue;
            }
            Placed placed = new Placed(lot, district, null);
            lots.add(placed);
            if (cliffs && previous != null && previous.storeys >= 2 && lot.storeys >= 2 && (a - previousAngle) * rim < 30.0) {
                walkway(previousAngle, a, previous, lot);
            }
            previous = cliffs ? lot : null;
            previousAngle = a;
        }
    }

    private Lot stack(double a, int storeys, boolean openSides, long h) {
        int base = RingTerrain.RIM_TOP - 4 * (storeys - 1);
        double wmin = Double.MAX_VALUE;
        for (int y = base - 3; y <= RingTerrain.RIM_TOP + 4; y += 2) {
            wmin = Math.min(wmin, wall(a, y));
        }
        double front = Math.min(wmin - 2.5, rim - 3.5);
        int[] c = column(a, front + 4.0);
        int facing = RingTerrain.cardinal(a + Math.PI);
        Lot lot = new Lot(Kind.CLINGING, c[0], c[1], base, Kind.CLINGING.width, Kind.CLINGING.depth, facing, h);
        int top = RingTerrain.RIM_TOP + 4 + Kind.CLINGING.depth;
        if (shape.routes().mayTouch(lot.minX - 2, lot.minZ - 2, lot.maxX + 2, lot.maxZ + 2, 64 - top, 64 - (base - 4))) {
            return null;
        }
        lot.storeys = storeys;
        lot.openSides = openSides;
        // The way from the back door to the rim road, through a gap in the parapet.
        for (int di = -1; di <= 1; di++) {
            for (int j = Kind.CLINGING.depth - 1; j < Kind.CLINGING.depth + 14; j++) {
                int x = lot.x(lot.width / 2 + di, j);
                int z = lot.z(lot.width / 2 + di, j);
                double r = radius(x, z);
                if (r > rim + RingTerrain.ROAD_IN + 0.5) {
                    break;
                }
                if (j >= Kind.CLINGING.depth) {
                    fix(x, RingTerrain.RIM_TOP, z, OrthPart.PATH);
                    for (int y = RingTerrain.RIM_TOP + 1; y <= RingTerrain.RIM_TOP + 3; y++) {
                        fix(x, y, z, OrthPart.AIR);
                    }
                }
                gaps.put(columnKey(x, z), Boolean.TRUE);
            }
        }
        return lot;
    }

    /** A plank walkway along the wall between two houses, one storey under the rim. */
    private void walkway(double a0, double a1, Lot from, Lot to) {
        double wmin = Double.MAX_VALUE;
        for (double a = a0; a <= a1; a += 1.0 / rim) {
            for (int y = WALKWAY; y <= WALKWAY + 4; y += 2) {
                wmin = Math.min(wmin, wall(a, y));
            }
        }
        Map<Long, int[]> columns = new HashMap<>();
        for (double a = a0; a <= a1; a += 0.4 / rim) {
            for (double r = wmin - 3.5; r <= wmin - 0.5; r += 0.4) {
                int[] c = column(a, r);
                if (from.contains(c[0], c[1]) || to.contains(c[0], c[1])) {
                    continue;
                }
                columns.put(columnKey(c[0], c[1]), new int[] {c[0], c[1], r < wmin - 2.5 ? 1 : 0});
            }
        }
        for (int[] c : columns.values()) {
            fix(c[0], WALKWAY, c[1], OrthPart.DECK);
            for (int y = WALKWAY + 1; y <= WALKWAY + 3; y++) {
                fix(c[0], y, c[1], OrthPart.AIR);
            }
            if (c[2] == 1) {
                fix(c[0], WALKWAY + 1, c[1], OrthPart.FENCE);
            }
        }
        int[] mid = column((a0 + a1) / 2.0, wmin - 3.0);
        fix(mid[0], WALKWAY + 2, mid[1], OrthPart.LANTERN);
        for (int[] c : columns.values()) {
            if (c[0] == mid[0] && c[1] == mid[1]) {
                fix(c[0], WALKWAY + 2, c[1], OrthPart.LANTERN);
            }
        }
    }

    // ------------------------------------------------------------------ the quarters

    private Kind[] choices(District district, long h) {
        int roll = (int) Math.floorMod(h, 100L);
        return switch (district) {
            case DOWNTOWN -> roll < 70 ? new Kind[] {Kind.TOWNHOUSE, Kind.HOUSE} : new Kind[] {Kind.HOUSE};
            case PORT -> roll < 30 ? new Kind[] {Kind.WAREHOUSE, Kind.SAILOR} : new Kind[] {Kind.SAILOR};
            case MILLS -> roll < 40 ? new Kind[] {Kind.FIELD, Kind.FARMHOUSE}
                    : roll < 55 ? new Kind[] {Kind.BARN, Kind.FARMHOUSE}
                    : roll < 75 ? new Kind[] {Kind.WINDMILL, Kind.FARMHOUSE}
                    : new Kind[] {Kind.FARMHOUSE};
            case CLIFFS -> roll < 55 ? new Kind[] {Kind.NARROW, Kind.HOUSE} : new Kind[] {Kind.HOUSE};
            case TOWERS -> roll < 75 ? new Kind[] {Kind.TOWER} : new Kind[] {Kind.NARROW, Kind.TOWER};
            case FAUBOURG -> roll < 50 ? new Kind[] {Kind.SHACK} : roll < 75 ? new Kind[] {Kind.WORKSHOP, Kind.SHACK}
                    : new Kind[] {Kind.LAUNDRY};
        };
    }

    /**
     * Lots along every terrace between two streets, facing the hole, as near the front street as they fit
     * (lots are axis-aligned, so where the ring runs diagonally they take more of the terrace); gardens or
     * yards behind them. Each quarter has its own buildings.
     */
    private void quarters() {
        double[] streets = ring.streetAngles();
        int n = streets.length;
        for (int k = 0; k < ring.terraces(); k++) {
            double qLo = k == 0 ? RingTerrain.ROAD_OUT + 1.0 : 7.0;
            for (int i = 0; i < n; i++) {
                lotsAlong(k, qLo, streets[i], streets[(i + 1) % n]);
            }
        }
    }

    private void lotsAlong(int k, double qLo, double street0, double street1) {
        double rRef = ring.terraceStart(k) + qLo + 4.0;
        double margin = (RingTerrain.STREET_HALF + 1.5) / rRef;
        double from = street0 + margin;
        double span = positive(street1 - street0) - 2.0 * margin;
        double t = 0.0;
        int tries = 0;
        while (t < span) {
            double a = RingTerrain.wrap(from + t);
            District district = ring.district(a);
            long h = hash(k, (int) Math.round(a * 4000), 5 + tries);
            tries++;
            double advance = 2.0 / rRef;
            for (Kind kind : choices(district, h)) {
                Lot lot = fit(kind, k, a, qLo, from + span, h);
                if (lot != null) {
                    Placed placed = new Placed(lot, district, null);
                    lots.add(placed);
                    if (kind == Kind.WINDMILL) {
                        survey(placed);
                    }
                    resident(placed, h);
                    double gap = district == District.FAUBOURG ? 2.0 : 3.0;
                    double rc = location.distance((lot.minX + lot.maxX) / 2.0 + 0.5, (lot.minZ + lot.maxZ) / 2.0 + 0.5);
                    double end = ring.angle((lot.minX + lot.maxX) / 2, (lot.minZ + lot.maxZ) / 2) + (tangentialHalf(lot, a) + gap) / rc;
                    advance = Math.max(1.0 / rRef, positive(end - from) - t);
                    if (advance > Math.PI) {
                        advance = 2.0 / rRef;
                    }
                    break;
                }
            }
            t += advance;
        }
    }

    private static double positive(double a) {
        double w = RingTerrain.wrap(a);
        return w <= 0 ? w + Math.PI * 2.0 : w;
    }

    private static double[] skew(int back, double a) {
        double ux = Math.cos(a);
        double uz = Math.sin(a);
        double cos = Math.abs(ux * DX(back) + uz * DZ(back));
        double sin = Math.sqrt(Math.max(0.0, 1.0 - cos * cos));
        return new double[] {cos, sin};
    }

    private static double tangentialHalf(Lot lot, double a) {
        double[] s = skew((lot.facing + 2) & 3, a);
        return lot.width / 2.0 * s[0] + lot.depth / 2.0 * s[1];
    }

    /** A lot of this kind on terrace k starting at angle a, as near the front street as it fits, or null. */
    private Lot fit(Kind kind, int k, double a, double qLo, double end, long h) {
        int facing = RingTerrain.cardinal(a + Math.PI);
        double[] s = skew((facing + 2) & 3, a);
        double hr = kind.depth / 2.0 * s[0] + kind.width / 2.0 * s[1];
        double ht = kind.width / 2.0 * s[0] + kind.depth / 2.0 * s[1];
        double start = ring.terraceStart(k);
        for (int push = 0; push < 3; push++) {
            double rc = start + qLo + hr + 0.5 + push;
            double ac = a + ht / rc;
            if (RingTerrain.wrap(end - (ac + ht / rc)) < 0) {
                return null;
            }
            int[] c = column(ac, rc);
            Lot lot = new Lot(kind, c[0], c[1], ring.terraceFloor(k), kind.width, kind.depth, facing, OrthBuildings.mix(h + 77));
            int verdict = check(lot, k, qLo);
            if (verdict == 0) {
                return lot;
            }
            if (verdict == 2) {
                return null;
            }
        }
        return null;
    }

    /** 0: the lot fits; 1: it reaches over the front of its terrace (push it back); 2: it does not fit. */
    private int check(Lot lot, int k, double qLo) {
        double start = ring.terraceStart(k);
        double back = start + ring.terraceDepth() - 0.5;
        int verdict = 0;
        for (int x = lot.minX - 3; x <= lot.maxX + 3; x++) {
            for (int z = lot.minZ - 3; z <= lot.maxZ + 3; z++) {
                boolean inside = lot.contains(x, z);
                boolean edge = x == lot.minX || x == lot.maxX || z == lot.minZ || z == lot.maxZ;
                boolean ring1 = !inside && x >= lot.minX - 1 && x <= lot.maxX + 1 && z >= lot.minZ - 1 && z <= lot.maxZ + 1;
                boolean ring3 = !inside && (x == lot.minX - 3 || x == lot.maxX + 3 || z == lot.minZ - 3 || z == lot.maxZ + 3);
                if (!edge && !ring1 && !ring3) {
                    continue;
                }
                double r = radius(x, z);
                double a = ring.angle(x, z);
                if (edge) {
                    if (r < start + qLo) {
                        verdict = 1;
                    }
                    if (r > back) {
                        return 2;
                    }
                }
                if ((edge || ring1) && (ring.streetLateral(a, r) <= RingTerrain.STREET_HALF + 0.5 || ring.streamAt(x, z) != null
                        || ring.squareGround(x, z) != Integer.MIN_VALUE)) {
                    return 2;
                }
                if (ring.rampFloor(x, z, null) != Integer.MIN_VALUE || gaps.containsKey(columnKey(x, z))) {
                    return 2;
                }
                if (edge && occupied(x, z)) {
                    return 2;
                }
            }
        }
        if (nearTunnel(lot)) {
            return 2;
        }
        return verdict;
    }

    private boolean occupied(int x, int z) {
        for (int i = lots.size() - 1; i >= 0 && i >= lots.size() - 40; i--) {
            Lot other = lots.get(i).lot();
            if (x >= other.minX - 1 && x <= other.maxX + 1 && z >= other.minZ - 1 && z <= other.maxZ + 1) {
                return true;
            }
        }
        return false;
    }

    private boolean nearTunnel(Lot lot) {
        double t = ring.tunnelAngle();
        double ux = Math.cos(t);
        double uz = Math.sin(t);
        for (int[] c : new int[][] {{lot.minX, lot.minZ}, {lot.maxX, lot.minZ}, {lot.minX, lot.maxZ}, {lot.maxX, lot.maxZ}}) {
            double px = c[0] + 0.5 - location.centerX();
            double pz = c[1] + 0.5 - location.centerZ();
            double along = px * ux + pz * uz;
            double lateral = -px * uz + pz * ux;
            if (along > ring.plateauOuter() - 12.0 && Math.abs(lateral) < TUNNEL_HALF + 6.0) {
                return true;
            }
        }
        return false;
    }

    private void resident(Placed placed, long h) {
        Lot lot = placed.lot();
        // The centre has its citizens; the inhabitants stroll in the other quarters.
        if (placed.district() == District.DOWNTOWN || (h >>> 12 & 3) != 0) {
            return;
        }
        int[] at = lot.at(lot.width / 2, -1, 1);
        // A lot on the border of two quarters: its inhabitant belongs to the quarter of its doorstep.
        District district = ring.district(ring.angle(at[0], at[2]));
        if (district != District.DOWNTOWN) {
            residents.add(new Resident(district, at, (int) (h >>> 40 & 7)));
        }
    }

    /** Plank bridges between neighbouring towers of the tower quarter, eight blocks up. */
    private void bridges() {
        List<Lot> towers = new ArrayList<>();
        for (Placed placed : lots) {
            if (placed.lot().kind == Kind.TOWER) {
                towers.add(placed.lot());
            }
        }
        for (int i = 0; i + 1 < towers.size(); i++) {
            Lot a = towers.get(i);
            Lot b = towers.get(i + 1);
            int[] ca = a.at(3, 3, 0);
            int[] cb = b.at(3, 3, 0);
            if (a.y != b.y || Math.abs(ca[0] - cb[0]) + Math.abs(ca[2] - cb[2]) > 16) {
                continue;
            }
            int y = a.y + a.bridge;
            List<int[]> path = new ArrayList<>();
            int x = ca[0];
            int z = ca[2];
            path.add(new int[] {x, z});
            while (x != cb[0] || z != cb[2]) {
                if (Math.abs(cb[0] - x) >= Math.abs(cb[2] - z)) {
                    x += Integer.signum(cb[0] - x);
                } else {
                    z += Integer.signum(cb[2] - z);
                }
                path.add(new int[] {x, z});
            }
            Map<Long, Boolean> on = new HashMap<>();
            for (int[] p : path) {
                on.put(columnKey(p[0], p[1]), Boolean.TRUE);
            }
            for (int[] p : path) {
                boolean inA = a.contains(p[0], p[1]);
                boolean inB = b.contains(p[0], p[1]);
                Lot in = inA ? a : inB ? b : null;
                if (in != null) {
                    boolean inner = p[0] > in.minX + 1 && p[0] < in.maxX - 1 && p[1] > in.minZ + 1 && p[1] < in.maxZ - 1;
                    boolean wallRing = !inner && p[0] > in.minX && p[0] < in.maxX && p[1] > in.minZ && p[1] < in.maxZ;
                    if (wallRing) {
                        // A doorway through the tower's wall at the bridge.
                        fix(p[0], y + 1, p[1], OrthPart.AIR);
                        fix(p[0], y + 2, p[1], OrthPart.AIR);
                    }
                    if (inner || wallRing) {
                        continue;
                    }
                }
                fix(p[0], y, p[1], OrthPart.DECK);
                for (int d = 0; d < 4; d++) {
                    int nx = p[0] + DX(d);
                    int nz = p[1] + DZ(d);
                    if (!on.containsKey(columnKey(nx, nz)) && !a.contains(nx, nz) && !b.contains(nx, nz)) {
                        fix(nx, y + 1, nz, OrthPart.FENCE);
                    }
                }
            }
        }
    }

    /** At every street, where it leaves the rim road: a sign towards the centre. */
    private void roadSigns() {
        double r = rim + RingTerrain.ROAD_OUT - 0.5;
        int[] square = sq(0, ring.squareFront() + 24);
        for (double s : ring.streetAngles()) {
            double a = s + (RingTerrain.STREET_HALF + 1.5) / r;
            int[] c = column(a, r);
            if (ring.rampFloor(c[0], c[1], null) != Integer.MIN_VALUE || ring.streamAt(c[0], c[1]) != null) {
                continue;
            }
            double ux = Math.cos(a);
            double uz = Math.sin(a);
            District here = ring.district(a);
            List<Line> lines = new ArrayList<>();
            if (here == District.DOWNTOWN) {
                lines.add(Line.arrow(arrow(ux, uz, square[0] - c[0], square[1] - c[1]), "abysse.place.square"));
                lines.add(Line.literal(Math.round(Math.hypot(square[0] - c[0], square[1] - c[1])) + " m"));
            } else {
                double towards = RingTerrain.wrap(ring.downtownAngle() - a);
                lines.add(Line.arrow(towards > 0 ? "→" : "←", "abysse.sign.to_downtown"));
                lines.add(Line.literal(Math.round(Math.abs(towards) * (rim + 8.5)) + " m"));
            }
            lines.add(Line.of("abysse.district." + here.id));
            lines.add(here == District.PORT ? Line.of("abysse.sign.port_by_tunnel") : Line.literal(""));
            signPost(c[0], RingTerrain.RIM_TOP, c[1], new Sign(rotation(-ux, -uz), false, lines));
        }
    }

    // ------------------------------------------------------------------ chunks

    /** Whether any block of the town may lie in the columns [x0, x1] × [z0, z1]. */
    public boolean touches(int x0, int z0, int x1, int z1) {
        double min = location.minDistance(x0 + 0.5, z0 + 0.5, x1 + 0.5, z1 + 0.5);
        double max = location.maxDistance(x0 + 0.5, z0 + 0.5, x1 + 0.5, z1 + 0.5);
        return min < RingTerrain.RIDGE_OUTER * ring.scale() + RingTerrain.CLIFF_NOISE + JETTY_LENGTH + 2.0
                && max > rim - AbyssShape.WALL_AMPLITUDE;
    }

    private byte classify(int x, int z, double r) {
        if (r < rim) {
            return HOLE;
        }
        if (r >= ring.plateauOuter()) {
            return r < ring.cliff(ring.angle(x, z)) ? MOUNT : SEA;
        }
        if (ring.squareGround(x, z) != Integer.MIN_VALUE) {
            return SQUARE;
        }
        int k = ring.terraceOf(r);
        double q = r - ring.terraceStart(k);
        if (k == 0 && q < RingTerrain.ROAD_IN - 1.0) {
            return STRIP;
        }
        if (k == 0 && q < RingTerrain.ROAD_IN) {
            return PARAPET_BAND;
        }
        if (k == 0 && q < RingTerrain.ROAD_OUT + 1.0) {
            return ROAD;
        }
        if (ring.streetLateral(ring.angle(x, z), r) <= RingTerrain.STREET_HALF || k > 0 && q < 6.0) {
            return STREET;
        }
        return FREE;
    }

    private int surface(int x, int z, byte kind, int top) {
        boolean ramp = ring.rampFloor(x, z, null) != Integer.MIN_VALUE;
        if (ramp && (kind == ROAD || kind == PARAPET_BAND)) {
            return RingTerrain.RIM_TOP;
        }
        if (ring.streamAt(x, z) != null && kind != ROAD && kind != PARAPET_BAND && kind != STREET && kind != SQUARE) {
            return top - 1;
        }
        return top;
    }

    /** The plan of chunk (chunkX, chunkZ) with a one-block margin, or null where the town has nothing. */
    public Plan plan(int chunkX, int chunkZ) {
        int x0 = (chunkX << 4) - 1;
        int z0 = (chunkZ << 4) - 1;
        if (!touches(x0 - 1, z0 - 1, x0 + SPAN, z0 + SPAN)) {
            return null;
        }
        Plan plan = new Plan(x0, z0);
        int w = SPAN + 2;
        byte[] kinds = new byte[w * w];
        int[] tops = new int[w * w];
        int[] surfaces = new int[w * w];
        double[] radii = new double[w * w];
        List<Placed> here = lotsByChunk.getOrDefault(chunkKey(chunkX, chunkZ), Collections.emptyList());
        for (int wz = 0; wz < w; wz++) {
            for (int wx = 0; wx < w; wx++) {
                int x = x0 - 1 + wx;
                int z = z0 - 1 + wz;
                int i = wz * w + wx;
                double r = radius(x, z);
                radii[i] = r;
                byte kind = classify(x, z, r);
                if (kind == HOLE || kind == SEA) {
                    kinds[i] = kind;
                    surfaces[i] = Integer.MIN_VALUE / 2;
                    continue;
                }
                tops[i] = ring.top(x, z, NO_SEA);
                surfaces[i] = surface(x, z, kind, tops[i]);
                if (kind != MOUNT) {
                    for (Placed placed : here) {
                        if (placed.lot().contains(x, z) && placed.lot().kind != Kind.CLINGING) {
                            kind = LOT;
                            break;
                        }
                    }
                }
                kinds[i] = kind;
            }
        }
        // The ground: roads, streets, square, trail, port.
        for (int wz = 1; wz <= SPAN; wz++) {
            for (int wx = 1; wx <= SPAN; wx++) {
                int i = wz * w + wx;
                int x = x0 - 1 + wx;
                int z = z0 - 1 + wz;
                ground(plan, x, z, kinds[i], tops[i], surfaces[i], radii[i]);
            }
        }
        // The buildings.
        IdentityHashMap<Lot, Boolean> drawn = new IdentityHashMap<>();
        for (Placed placed : here) {
            if (drawn.put(placed.lot(), Boolean.TRUE) == null) {
                OrthBuildings.draw(plan::put, placed.lot());
            }
        }
        // Blocks set once for good: signs, bridges, walkways.
        for (int cx = chunkX - 1; cx <= chunkX + 1; cx++) {
            for (int cz = chunkZ - 1; cz <= chunkZ + 1; cz++) {
                List<int[]> list = fixed.get(chunkKey(cx, cz));
                if (list == null) {
                    continue;
                }
                for (int[] e : list) {
                    if (e[0] < x0 || e[0] >= x0 + SPAN || e[2] < z0 || e[2] >= z0 + SPAN) {
                        continue;
                    }
                    plan.put(e[0], e[1], e[2], e[3]);
                    if (e[4] >= 0) {
                        plan.extras.put(key(e[0], e[1], e[2]), extras.get(e[4]));
                    }
                }
            }
        }
        // Edges: parapets along drops, retaining walls, stairs where a street climbs, falls of the streams.
        for (int wz = 1; wz <= SPAN; wz++) {
            for (int wx = 1; wx <= SPAN; wx++) {
                edges(plan, x0 - 1 + wx, z0 - 1 + wz, wx, wz, w, kinds, surfaces, tops);
            }
        }
        return plan.empty() ? null : plan;
    }

    private void ground(Plan plan, int x, int z, byte kind, int top, int s, double r) {
        double a = ring.angle(x, z);
        if (kind == HOLE || kind == STRIP) {
            platformColumn(plan, x, z);
            return;
        }
        if (kind == SEA) {
            if (!tunnelColumn(plan, x, z)) {
                portColumn(plan, x, z, r, a);
            }
            return;
        }
        if (kind == MOUNT) {
            if (tunnelColumn(plan, x, z)) {
                return;
            }
            mountainColumn(plan, x, z, r, a, top);
            portColumn(plan, x, z, r, a);
            return;
        }
        District district = ring.district(a);
        boolean stream = ring.streamAt(x, z) != null;
        boolean ramp = ring.rampFloor(x, z, null) != Integer.MIN_VALUE;
        switch (kind) {
            case PARAPET_BAND -> {
                plan.put(x, s, z, stream && !ramp ? OrthPart.CULVERT : OrthPart.PAVING);
                if (!gaps.containsKey(columnKey(x, z)) && !platformGap(x, z)) {
                    plan.put(x, s + 1, z, OrthPart.PARAPET);
                    if (Math.floorMod((int) Math.floor(a * rim), 12) == 0) {
                        plan.put(x, s + 2, z, OrthPart.LANTERN);
                    }
                }
                platformColumn(plan, x, z);
            }
            case ROAD -> {
                if (ramp) {
                    plan.put(x, s, z, OrthPart.PAVING);
                } else {
                    plan.put(x, s, z, stream ? OrthPart.CULVERT : OrthPart.PAVING);
                }
            }
            case STREET -> plan.put(x, s, z, stream ? OrthPart.CULVERT
                    : district == District.FAUBOURG || district == District.PORT ? OrthPart.COBBLE : OrthPart.PAVING);
            case SQUARE -> squareColumn(plan, x, z, s, false);
            case LOT -> {
                if (ring.squareGround(x, z) != Integer.MIN_VALUE) {
                    squareColumn(plan, x, z, s, true);
                }
            }
            case FREE -> freeColumn(plan, x, z, s, district, stream, ramp);
            default -> {
            }
        }
        if (kind == STREET && !stream) {
            streetLamp(plan, x, z, r, a, s);
        }
        tunnelColumn(plan, x, z);
    }

    private boolean platformGap(int x, int z) {
        int[] l = ring.squareLocal(x, z);
        return l[0] >= 4 && l[0] <= 12 && l[1] >= -3 && l[1] <= 1 && ring.district(ring.angle(x, z)) == District.DOWNTOWN;
    }

    /** Ground between the buildings: paved in town, cobbles or trodden paths in the poorer quarters, gardens elsewhere. */
    private void freeColumn(Plan plan, int x, int z, int s, District district, boolean stream, boolean ramp) {
        if (stream || ramp) {
            return;
        }
        long h = hash(x, z, 1);
        switch (district) {
            case DOWNTOWN, TOWERS -> plan.put(x, s, z, OrthPart.PAVING);
            case PORT -> plan.put(x, s, z, OrthPart.COBBLE);
            case FAUBOURG -> plan.put(x, s, z, (h & 3) == 0 ? OrthPart.COBBLE : OrthPart.PATH);
            case MILLS, CLIFFS -> {
                int roll = (int) (h >>> 8 & 63);
                if (roll == 0) {
                    plan.put(x, s + 1, z, OrthPart.LEAVES);
                } else if (roll < 4) {
                    plan.put(x, s + 1, z, OrthPart.FLOWER.code((int) (h >>> 20 & 3), 0));
                }
            }
        }
    }

    /** Lantern posts along the streets: at the front of each terrace, and on the radial streets. */
    private void streetLamp(Plan plan, int x, int z, double r, double a, int s) {
        int k = ring.terraceOf(r);
        double q = r - ring.terraceStart(k);
        double lateral = RingTerrain.wrap(a - ring.streetAngles()[Math.max(0, ring.nearestStreet(a))]) * r;
        boolean radial = Math.abs(lateral) <= RingTerrain.STREET_HALF;
        boolean lamp = radial ? lateral > 1.5 && q >= 8.0 && q < 9.0
                : q >= 5.0 && Math.floorMod((int) Math.floor(a * (ring.terraceStart(k) + 5.5)), 16) == 0;
        if (lamp) {
            plan.put(x, s + 1, z, OrthPart.FENCE);
            plan.put(x, s + 2, z, OrthPart.FENCE);
            plan.put(x, s + 3, z, OrthPart.LANTERN);
        }
    }

    /** The crest trail and the passes: trodden paths with stairs cut in the rock, lanterns now and then. */
    private void mountainColumn(Plan plan, int x, int z, double r, double a, int top) {
        double rt = ring.trailRadius(a);
        boolean trail = Math.abs(r - rt) <= 1.5;
        boolean pass = false;
        if (!trail && r < rt) {
            for (double p : ring.passes()) {
                pass |= Math.abs(RingTerrain.wrap(a - p)) * r <= 3.0;
            }
        }
        if (!trail && !pass) {
            return;
        }
        int code = OrthPart.PATH.code();
        for (int d = 0; d < 4; d++) {
            int nx = x + DX(d);
            int nz = z + DZ(d);
            double nr = radius(nx, nz);
            if (nr >= ring.plateauOuter() && ring.top(nx, nz, NO_SEA) == top + 1) {
                code = OrthPart.STAIR.code(0, d);
                break;
            }
        }
        plan.put(x, top, z, code);
        for (int y = top + 1; y <= top + 3; y++) {
            plan.put(x, y, z, OrthPart.AIR);
        }
        if (trail && r - rt > 1.0 && Math.floorMod((int) Math.floor(a * rt), 24) == 0) {
            plan.put(x, top + 1, z, OrthPart.LANTERN);
        }
    }

    private void edges(Plan plan, int x, int z, int wx, int wz, int w, byte[] kinds, int[] surfaces, int[] tops) {
        int i = wz * w + wx;
        byte kind = kinds[i];
        int s = surfaces[i];
        if (kind == STREET || kind == FREE || kind == SQUARE || kind == ROAD || kind == LOT) {
            // A stream falling down the face of the next terrace.
            if (ring.streamAt(x, z) != null && kind != STREET && kind != ROAD && kind != SQUARE) {
                int high = Integer.MIN_VALUE;
                for (int d = 0; d < 4; d++) {
                    int j = (wz + DZ(d)) * w + wx + DX(d);
                    if (ring.streamAt(x + DX(d), z + DZ(d)) != null && surfaces[j] >= s + 2) {
                        high = Math.max(high, surfaces[j]);
                    }
                }
                for (int y = s + 1; y <= high; y++) {
                    plan.put(x, y, z, OrthPart.WATER.code(1, 0));
                }
            }
        }
        if (kind != STREET && kind != FREE && kind != SQUARE && kind != ROAD) {
            return;
        }
        boolean decked = (kind == ROAD) && ring.rampFloor(x, z, null) != Integer.MIN_VALUE;
        boolean stream = ring.streamAt(x, z) != null;
        int low = Integer.MAX_VALUE;
        int climb = -1;
        for (int d = 0; d < 4; d++) {
            int j = (wz + DZ(d)) * w + wx + DX(d);
            byte other = kinds[j];
            if (other == HOLE || other == STRIP || other == PARAPET_BAND || other == SEA) {
                continue;
            }
            int t = surfaces[j];
            if (t <= s - 2) {
                low = Math.min(low, t);
            }
            if (t == s + 1 && climb < 0 && other != LOT && other != MOUNT) {
                climb = d;
            }
        }
        if (low != Integer.MAX_VALUE) {
            if (!decked && !stream) {
                for (int y = Math.max(low + 1, s - 12); y < s; y++) {
                    plan.put(x, y, z, OrthPart.WALL);
                }
            }
            if (plan.code(x, s + 1, z) == 0) {
                plan.put(x, s + 1, z, OrthPart.PARAPET);
            }
        }
        if (climb >= 0 && kind != FREE && !stream) {
            int current = plan.code(x, s, z);
            OrthPart part = current == 0 ? OrthPart.NONE : OrthPart.of(current);
            if (part == OrthPart.PAVING || part == OrthPart.COBBLE || part == OrthPart.SMOOTH_QUARTZ || part == OrthPart.NONE) {
                plan.put(x, s, z, OrthPart.STAIR.code(0, climb));
            }
        }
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

    /** Feet at the top of the tunnel to the port (on the top terrace of the centre) and on the quay. */
    public int[] tunnelInner() {
        return tunnelInner.clone();
    }

    public int[] tunnelOuter() {
        return tunnelOuter.clone();
    }

    /** Feet on the rim road in the middle of a quarter. */
    public int[] districtFeet(District district) {
        double a = ring.sectorMiddle(district);
        int[] c = column(a, rim + (RingTerrain.ROAD_IN + RingTerrain.ROAD_OUT) / 2.0);
        return new int[] {c[0], RingTerrain.RIM_TOP + 1, c[1]};
    }

    /** Whether a block lies in the town (the plateau, the wall houses, the mountain and the port): no monster spawns there. */
    public boolean inCity(int x, int y, int z) {
        if (y < Y_LO || y > Y_HI + 32) {
            return false;
        }
        double r = radius(x, z);
        if (r < rim - AbyssShape.WALL_AMPLITUDE) {
            return false;
        }
        double a = ring.angle(x, z);
        if (r < ring.cliff(a)) {
            return true;
        }
        return inPort(a) && r < ring.cliff(a) + JETTY_LENGTH + 2.0 && y >= RingTerrain.SEA - 2;
    }

    /** The quarter at a block of the town, or null outside it. */
    public District district(int x, int y, int z) {
        return inCity(x, y, z) ? ring.district(ring.angle(x, z)) : null;
    }

    /** Whether the column belongs to the quays of the port (they take the biome of the mountain). */
    public boolean quay(int x, int z) {
        double a = ring.angle(x, z);
        double r = radius(x, z);
        double cliff = ring.cliff(a);
        return inPort(a) && r >= cliff && r <= cliff + JETTY_LENGTH + 2.0;
    }

    public RingTerrain ring() {
        return ring;
    }
}
