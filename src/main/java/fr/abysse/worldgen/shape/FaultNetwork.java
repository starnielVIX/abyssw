package fr.abysse.worldgen.shape;

import fr.abysse.depth.AbyssDepth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.SplittableRandom;
import java.util.function.IntToDoubleFunction;

/**
 * Layer 3, the Great Fault (d 2,600–7,000): no path on the wall any more, only a vast network of narrow caves dug
 * into it, all round the shaft and over the whole height of the layer, that the explorer must find their own way
 * through. Planned once per world as a graph and looked up block by block, like the rest of the shape.
 *
 * <p>The graph. The band of rock from {@link #IN} to {@link #DEEP} blocks behind the mean wall holds {@link #levels}
 * storeys {@link #LEVEL} rows apart; on each storey, nodes stand every {@link #COLUMN} blocks round the shaft on two
 * rows ({@link #LAYERS}: near the face and deep in the rock). The tunnels of a storey are a random spanning tree of its
 * nodes plus some extra edges (loops), so a storey is a maze of junctions, dead ends and loops. Storeys are joined by
 * few descents (sloping tunnels, or short shafts with old ladders and ropes) and by vertical crevasses that cross up
 * to six storeys at once. The number of descents is steered so that the shortest way through, for someone who knows
 * it, takes {@link #TARGET_LOW}–{@link #TARGET_HIGH} minutes of walking. Nodes are junctions, cavities of the
 * neritantans (6–20 blocks), great halls (25–60, one every ~200 m per half circle) and refuges (one every ~500 m on
 * each of the four itineraries). Windows lead out to the void, stubs climb or dive into dead ends, and the nests of
 * the madokajacks hang on the wall outside.
 *
 * <p>Itineraries: a path of the graph that never climbs (a storey edge moves at most {@link #JITTER} · 2 rows up
 * or down, so never 15 above the lowest point). The four routes of the planner through layer 3 are itineraries from
 * the four merge points J3 to the two merge points J4; they are found one after the other, each avoiding the edges
 * of the earlier ones, so they differ while crossing here and there.
 */
public final class FaultNetwork {
    public static final int TOP = RoutePlanner.J3_DEPTH;
    public static final int BOTTOM = 7000;
    /** Rows between two storeys. */
    static final int LEVEL = 24;
    /** Blocks round the shaft between two columns of nodes (at the middle of the band). */
    static final double COLUMN = 24.0;
    /** Depth into the rock of the two rows of nodes of a storey. */
    static final double[] LAYERS = {46.0, 96.0};
    /** Nothing is dug nearer the void than this (beyond the furthest wall), except the windows and the ways in. */
    public static final double IN = 26.0;
    /** Nothing is dug deeper than this behind the mean wall. */
    public static final double DEEP = 124.0;
    /** Random shift of the feet of a node (rows). */
    static final int JITTER = 6;
    /** Walking speeds (blocks a second). */
    static final double WALK = 4.3;
    static final double CRAWL = 1.3;
    static final double CLIMB = 3.0;
    /** Shortest way through, in minutes. */
    static final double TARGET_LOW = 47.0;
    static final double TARGET_HIGH = 56.0;
    /** Depth of the ship of the Crimson Splitjaw. */
    public static final int SHIP_DEPTH = 3000;
    /** Steepest slope of a tunnel (rows per block). */
    static final double SLOPE = 0.5;

    /** What the network puts at a block. */
    public enum Part {
        /**
         * The roof row of a vaulted tunnel: air, but the floor of a tunnel crossing just above wins over it.
         */
        VAULT(1),
        /** The floor under a tunnel: rock, unless the walking room of another way is there. */
        FLOOR(2),
        NONE(0), AIR(3), WATER(4), SOLID(5), NEST_FILL(5), NEST_WALL(5), ROPE(6),
        LADDER_NORTH(7), LADDER_SOUTH(7), LADDER_WEST(7), LADDER_EAST(7);

        final int priority;

        Part(int priority) {
            this.priority = priority;
        }

        /** Air one walks or falls through (ladders and ropes aside). */
        public boolean open() {
            return this == AIR || this == VAULT;
        }

        /** Rock or something built one stands on. */
        public boolean solid() {
            return this == NONE || this == FLOOR || this == SOLID || this == NEST_FILL || this == NEST_WALL;
        }
    }

    public enum Kind {
        JUNCTION, CAVITY, HALL, REFUGE, CREVASSE, ENTRY, EXIT, SHIP
    }

    enum Way {
        /** Along a storey (both ways). */
        TUNNEL,
        /** Down to the next storey: a sloping tunnel. */
        DESCENT,
        /** Down to the next storey: a short shaft with a ladder or a rope. */
        SHAFT,
        /** Down several storeys along the shelves of a crevasse. */
        CREVASSE,
        /** In from a merge point, or out to one. */
        GATE
    }

    /** A junction of the network (feet at {@code d}). */
    public static final class Node {
        int id;
        final int level;
        final int column;
        final int layer;
        final double a;
        double rho;
        public final int d;
        public int x;
        public int z;
        Kind kind = Kind.JUNCTION;
        boolean dropped;
        final List<Edge> edges = new ArrayList<>();
        /** Room size (cavities, halls, refuges): half-lengths along the wall and across it, height. */
        double rx;
        double rz;
        int height;
        /** Seconds from this node to the nearest exit (down the itineraries), for the guides. */
        double toBottom = Double.MAX_VALUE;

        Node(int id, int level, int column, int layer, double a, double rho, int d, int x, int z) {
            this.id = id;
            this.level = level;
            this.column = column;
            this.layer = layer;
            this.a = a;
            this.rho = rho;
            this.d = d;
            this.x = x;
            this.z = z;
        }

        public Kind kind() {
            return kind;
        }
    }

    /** A way between two nodes; {@code from} is the upper end of a way down. */
    static final class Edge {
        final Node from;
        final Node to;
        final Way way;
        final double seconds;
        final List<Element> elements;
        /** False for a way down that was tried and left out (see {@link #descents}). */
        boolean active = true;

        Edge(Node from, Node to, Way way, double seconds, List<Element> elements) {
            this.from = from;
            this.to = to;
            this.way = way;
            this.seconds = seconds;
            this.elements = elements;
        }

        Node other(Node node) {
            return node == from ? to : from;
        }

        /** Whether a walker may go from {@code node} along this edge on an itinerary. */
        boolean walkableFrom(Node node) {
            return active && (way == Way.TUNNEL || node == from);
        }
    }

    // ---------------------------------------------------------------------------------------- elements

    /** A hole of the neritantans: two cells of air, one block wide and high. */
    static final class Hole extends Element {
        final int x;
        final int d;
        final int z;
        final int dx;
        final int dz;

        Hole(int x, int d, int z, int dx, int dz) {
            this.x = x;
            this.d = d;
            this.z = z;
            this.dx = dx;
            this.dz = dz;
            x0 = Math.min(x, x + dx);
            x1 = Math.max(x, x + dx);
            z0 = Math.min(z, z + dz);
            z1 = Math.max(z, z + dz);
            dLo = d;
            dHi = d;
        }

        @Override
        Part part(int px, int pd, int pz) {
            return pd == d && (px == x && pz == z || px == x + dx && pz == z + dz) ? Part.AIR : Part.NONE;
        }
    }

    /** Something dug or built, with a world box (inclusive). */
    abstract static class Element {
        int x0;
        int x1;
        int z0;
        int z1;
        int dLo;
        int dHi;

        abstract Part part(int x, int d, int z);

        void box(double minX, double maxX, double minZ, double maxZ, int lo, int hi) {
            x0 = (int) Math.floor(minX) - 1;
            x1 = (int) Math.floor(maxX) + 1;
            z0 = (int) Math.floor(minZ) - 1;
            z1 = (int) Math.floor(maxZ) + 1;
            dLo = lo;
            dHi = hi;
        }

        boolean contains(int x, int d, int z) {
            return x >= x0 && x <= x1 && z >= z0 && z <= z1 && d >= dLo && d <= dHi;
        }
    }

    /** The cavern of the wreck ({@link FaultShip#cavern}): its vault of air and the rock floor of its ledges. */
    static final class ShipCavern extends Element {
        private final FaultShip ship;

        ShipCavern(FaultShip ship) {
            this.ship = ship;
            this.x0 = ship.x0;
            this.x1 = ship.x1;
            this.z0 = ship.z0;
            this.z1 = ship.z1;
            this.dLo = ship.dLo;
            this.dHi = ship.dHi;
        }

        @Override
        Part part(int x, int d, int z) {
            return switch (ship.cavern(x, d, z)) {
                case 1 -> Part.AIR;
                case 2 -> Part.FLOOR;
                default -> Part.NONE;
            };
        }
    }

    /**
     * A straight piece of tunnel between two block centres (feet rows f0 → f1, at most {@link #SLOPE} apart per
     * block), {@code half} blocks to each side of its line and {@code rows} high; a forced floor under it where it
     * crosses the void (the gates).
     */
    /** The shape noises of the tunnels at one block, remembered for the last block asked on each thread. */
    static final class Shape {
        private static final ThreadLocal<double[]> LAST = ThreadLocal.withInitial(() -> new double[] {0, 0, 0, Double.NaN, 0, 0, 0});

        static double[] of(long salt, int x, int d, int z) {
            double[] v = LAST.get();
            if (v[3] == x && v[4] == d && v[5] == z && v[6] == salt) {
                return v;
            }
            long lump = AbyssNoise.mix(((long) (x >> 1) * 0x9E3779B1L) ^ ((long) (d >> 1) * 0x85EBCA77L) ^ ((long) (z >> 1) * 0xC2B2AE3DL));
            v[0] = Math.max(-1.5, Math.min(1.1, 1.5 * FaultCaves.lattice(salt, x, d, z, 7, 6))) + (((lump >>> 40) & 0xFF) / 255.0 - 0.5) * 0.7;
            v[1] = Math.min(3, Math.round(1.4 + 2.2 * FaultCaves.lattice(salt + 1, x, 0, z, 6, 6)));
            v[2] = Math.round(0.9 * FaultCaves.lattice(salt + 2, x, 0, z, 5, 5));
            v[3] = x;
            v[4] = d;
            v[5] = z;
            v[6] = salt;
            return v;
        }
    }

    static final class Tube extends Element {
        final double ax;
        final double az;
        final double bx;
        final double bz;
        final int f0;
        final int f1;
        final double half;
        final int rows;
        final boolean floor;
        final boolean roof;
        final double length;
        /** Seed of the shape noises: a tunnel of the network is shaped like the noise caves around it. */
        final long salt;

        Tube(double ax, double az, int f0, double bx, double bz, int f1, double half, int rows, boolean floor, boolean roof) {
            this(ax, az, f0, bx, bz, f1, half, rows, floor, roof, 0L);
        }

        Tube(double ax, double az, int f0, double bx, double bz, int f1, double half, int rows, boolean floor, boolean roof, long salt) {
            this.ax = ax;
            this.az = az;
            this.bx = bx;
            this.bz = bz;
            this.f0 = f0;
            this.f1 = f1;
            this.half = half;
            this.rows = rows;
            this.floor = floor;
            this.roof = roof;
            this.salt = salt;
            this.length = Math.hypot(bx - ax, bz - az);
            // The widest the shape noises make it (1.1 + 0.35 + the rim 0.35), the highest roof (3 more rows, the floor
            // heaved one row up), the lowest floor (one row down).
            boolean natural = rows >= 2 && !floor;
            double m = half + (natural ? 2.0 : 1.0);
            box(Math.min(ax, bx) - m, Math.max(ax, bx) + m, Math.min(az, bz) - m, Math.max(az, bz) + m,
                    Math.min(f0, f1) - rows - (natural ? 4 : 1), Math.max(f0, f1) + (natural ? 2 : 1));
        }

        /** Whether this tunnel is shaped like a cave (every one but the gate mouths and the crawls). */
        private boolean natural() {
            return rows >= 2 && !floor;
        }

        @Override
        Part part(int x, int d, int z) {
            double px = x + 0.5 - ax;
            double pz = z + 0.5 - az;
            double ux = bx - ax;
            double uz = bz - az;
            double t = length < 1e-9 ? 0.0 : Math.max(0.0, Math.min(1.0, (px * ux + pz * uz) / (length * length)));
            double qx = px - t * ux;
            double qz = pz - t * uz;
            double q = Math.sqrt(qx * qx + qz * qz);
            int f = (int) Math.round(f0 + t * (f1 - f0));
            // Cheap bounds first: the widest the noises can make it, the highest roof, the lowest floor.
            if (q > half + 2.0 || d > f + 2 || d < f - rows - 4) {
                return Part.NONE;
            }
            double width = half;
            int extra = 0;
            if (natural()) {
                // Like the noise caves: the passage opens into little chambers and narrows to a squeeze (never under
                // one block), the roof rises and falls, the floor heaves by a row, the walls are rough. The noises
                // belong to the block, not to the tunnel (worked out once per block for every tunnel there).
                double[] shape = Shape.of(salt, x, d, z);
                extra = (int) shape[1];
                f += (int) shape[2];
                // The walking rows and the floor share the width of the feet row (a way never walks off its own floor);
                // only the vault above is rough from row to row.
                width = Math.max(0.7, half + (d >= f - rows + 1 && d != f ? Shape.of(salt, x, f, z)[0] : shape[0]));
            }
            if (q > Math.max(0.7, width) + 0.35) {
                return Part.NONE;
            }
            if (d == f + 1) {
                return floor ? Part.SOLID : roof ? Part.FLOOR : Part.NONE;
            }
            int top = f - rows + 1;
            if (d >= top && d <= f) {
                return Part.AIR;
            }
            // The roof above the walking room: higher along the middle, lower at the sides.
            if (extra > 0 && d < top) {
                double side = q / Math.max(0.7, width + 0.35);
                int here = (int) Math.round(extra * (1.0 - side * side));
                if (d >= top - here) {
                    return Part.VAULT;
                }
            }
            return Part.NONE;
        }
    }

    /** A room with a flat floor at feet row {@code f} and a domed roof: cavity, hall or refuge. */
    static final class Room extends Element {
        final Node node;
        final double cx;
        final double cz;
        final int f;
        final double tx;
        final double tz;
        final double rx;
        final double rz;
        final int height;
        final long salt;
        /** Pillars and boulders {x, z, radius, boulder ? 1 : 0}; a pool {x, z, radius}. */
        final List<double[]> rocks = new ArrayList<>();
        double[] pool;

        Room(Node node, double cx, double cz, int f, double tx, double tz, double rx, double rz, int height, long salt) {
            this.node = node;
            this.cx = cx;
            this.cz = cz;
            this.f = f;
            this.tx = tx;
            this.tz = tz;
            this.rx = rx;
            this.rz = rz;
            this.height = height;
            this.salt = salt;
            double m = Math.max(rx, rz) * 1.15 + 1;
            box(cx - m, cx + m, cz - m, cz + m, f - height - 1, f + 1);
        }

        /** Where the block stands in the room: (u/rx)² + (v/rz)², with a ragged edge. */
        double q(int x, int z) {
            double px = x + 0.5 - cx;
            double pz = z + 0.5 - cz;
            double u = px * tx + pz * tz;
            double v = -px * tz + pz * tx;
            double rough = ((AbyssNoise.mix(salt ^ ((long) x * 0x9E3779B1L) ^ ((long) z * 0x85EBCA77L)) >>> 40) & 0xFF) / 255.0;
            return (u * u) / (rx * rx) + (v * v) / (rz * rz) - 0.12 * rough;
        }

        @Override
        Part part(int x, int d, int z) {
            double q = q(x, z);
            if (q > 1.0) {
                return Part.NONE;
            }
            if (pool != null && d == f + 1) {
                double px = x + 0.5 - pool[0];
                double pz = z + 0.5 - pool[1];
                if (px * px + pz * pz <= pool[2] * pool[2]) {
                    return Part.WATER;
                }
            }
            if (d == f + 1) {
                // The floor of the room holds whatever cave runs under it.
                return Part.FLOOR;
            }
            if (d > f) {
                return Part.NONE;
            }
            int top = f - Math.max(2, (int) Math.round(height * Math.sqrt(Math.max(0.0, 1.0 - q))));
            if (d < top) {
                return Part.NONE;
            }
            for (double[] rock : rocks) {
                double px = x + 0.5 - rock[0];
                double pz = z + 0.5 - rock[1];
                double r2 = px * px + pz * pz;
                if (rock[3] == 0 && r2 <= rock[2] * rock[2]) {
                    return Part.SOLID;
                }
                if (rock[3] == 1) {
                    // A boulder: a half sphere standing on the floor.
                    double up = f - d + 0.5;
                    if (r2 + up * up * 1.6 <= rock[2] * rock[2]) {
                        return Part.SOLID;
                    }
                }
            }
            // Above the two rows where one walks the dome gives way to the floor of a tunnel passing through it (a
            // natural bridge across the hall), so no way loses its floor over a room.
            return d < f - 1 ? Part.VAULT : Part.AIR;
        }
    }

    /** A vertical shaft from feet row {@code top} to feet row {@code bottom}, a ladder or a rope down one side. */
    static final class Shaft extends Element {
        final int cx;
        final int cz;
        final int top;
        final int bottom;
        /** Ladder cell offset from the centre and the part it is, or a rope in the middle. */
        final int lx;
        final int lz;
        final Part climb;

        Shaft(int cx, int cz, int top, int bottom, int lx, int lz, Part climb) {
            this.cx = cx;
            this.cz = cz;
            this.top = top;
            this.bottom = bottom;
            this.lx = lx;
            this.lz = lz;
            this.climb = climb;
            box(cx - 2, cx + 2, cz - 2, cz + 2, top - 2, bottom);
        }

        @Override
        Part part(int x, int d, int z) {
            int dx = x - cx;
            int dz = z - cz;
            if (d < top - 1 || d > bottom) {
                return Part.NONE;
            }
            if (dx == lx && dz == lz && d >= top) {
                return climb;
            }
            if (Math.abs(dx) + Math.abs(dz) <= 1) {
                return Part.AIR;
            }
            return Part.NONE;
        }
    }

    /**
     * A crevasse: a tall narrow slot with columnar walls, from roof {@code top - 4} down to its floor under feet row
     * {@code bottom}. Ledges two blocks wide zigzag down one long wall like a cliff path: each pass runs the length of
     * the wall, half a row down per block, and the next one comes back the other way just below it. Here and there a
     * pass is broken and an old rope hangs down to the pass below. The other walls keep their columns.
     */
    static final class Crevasse extends Element {
        final double cx;
        final double cz;
        final double tx;
        final double tz;
        /** Half sizes of the slot along the wall and across it. */
        final int hu;
        final int hv;
        final int top;
        final int bottom;
        final long salt;
        /** Broken stretches {pass, first position} (four blocks each). */
        final int[] gapPass;
        final int[] gapAt;
        /** Free-standing columns {u, v}, kept off the ledges. */
        final List<double[]> columns = new ArrayList<>();
        /** Whether the roof opens on a window to the void. */
        boolean lit;

        Crevasse(double cx, double cz, double tx, double tz, int hu, int hv, int top, int bottom, long salt, int[] gapPass, int[] gapAt) {
            this.cx = cx;
            this.cz = cz;
            this.tx = tx;
            this.tz = tz;
            this.hu = hu;
            this.hv = hv;
            this.top = top;
            this.bottom = bottom;
            this.salt = salt;
            this.gapPass = gapPass;
            this.gapAt = gapAt;
            double m = Math.hypot(hu + 3, hv + 3);
            box(cx - m, cx + m, cz - m, cz + m, top - 5, bottom + 1);
        }

        /** Blocks along the wall (one pass). */
        int length() {
            return 2 * hu;
        }

        /** Feet row of pass k at position p along the wall (0 at the -u end). */
        int shelf(int p, int k) {
            int s = (k & 1) == 0 ? p : length() - 1 - p;
            return top + k * hu + s / 2;
        }

        int passes() {
            int k = 0;
            while (top + k * hu < bottom) {
                k++;
            }
            return k;
        }

        boolean gap(int p, int k) {
            for (int i = 0; i < gapAt.length; i++) {
                if (gapPass[i] == k && p >= gapAt[i] && p < gapAt[i] + 4) {
                    return true;
                }
            }
            return false;
        }

        double[] local(int x, int z) {
            double px = x + 0.5 - cx;
            double pz = z + 0.5 - cz;
            return new double[] {px * tx + pz * tz, -px * tz + pz * tx};
        }

        /** World centre of the ledge cell at position p (the lane against the wall). */
        double[] cell(int p) {
            double u = -hu + p + 0.5;
            double v = -hv + 0.5;
            return new double[] {cx + u * tx - v * tz, cz + u * tz + v * tx};
        }

        /** Where the ledges reach the floor: {position, pass}. */
        int[] end() {
            for (int k = 0; ; k++) {
                for (int s = 0; s < length(); s++) {
                    int p = (k & 1) == 0 ? s : length() - 1 - s;
                    if (shelf(p, k) >= bottom) {
                        return new int[] {p, k};
                    }
                }
            }
        }

        @Override
        Part part(int x, int d, int z) {
            if (d < top - 4 || d > bottom) {
                return Part.NONE;
            }
            double[] l = local(x, z);
            double u = l[0];
            double v = l[1];
            // Columnar walls: each column of 2×2 stands out or steps back by a block (never the ledge wall).
            long h = AbyssNoise.mix(salt ^ ((long) Math.floorDiv((int) Math.floor(u), 2) * 0x9E3779B1L)
                    ^ ((long) Math.floorDiv((int) Math.floor(v), 2) * 0x85EBCA77L));
            double recess = ((h >>> 20) & 3) == 0 ? 1.0 : 0.0;
            if (Math.abs(u) > hu + recess || v > hv + recess || v < -hv) {
                return Part.NONE;
            }
            for (double[] c : columns) {
                if ((u - c[0]) * (u - c[0]) + (v - c[1]) * (v - c[1]) <= 1.3) {
                    return Part.SOLID;
                }
            }
            if (v < -hv + 2 && Math.abs(u) < hu) {
                int p = (int) Math.floor(u + hu);
                for (int k = 0; ; k++) {
                    int f = shelf(p, k);
                    if (f > bottom || f > d + 1) {
                        break;
                    }
                    if (d == f + 1) {
                        return gap(p, k) ? Part.AIR : Part.SOLID;
                    }
                }
                // Old ropes down the broken stretches, from the pass that breaks to the one below.
                if (v < -hv + 1) {
                    for (int i = 0; i < gapAt.length; i++) {
                        int pr = gapAt[i] + 1;
                        if (p == pr) {
                            int f = shelf(p, gapPass[i]);
                            int below = shelf(p, gapPass[i] + 1);
                            if (d > f && d <= below) {
                                return Part.ROPE;
                            }
                        }
                    }
                }
            }
            return Part.AIR;
        }
    }

    /** A nest of a madokajack: a great cup of stone hanging on the wall, half full of moss. */
    static final class Cup extends Element {
        final double cx;
        final double cd;
        final double cz;
        final double radius;
        final int fill;

        Cup(double cx, double cd, double cz, double radius) {
            this.cx = cx;
            this.cd = cd;
            this.cz = cz;
            this.radius = radius;
            this.fill = (int) Math.round(cd + radius * 0.35);
            box(cx - radius - 1, cx + radius + 1, cz - radius - 1, cz + radius + 1, (int) Math.floor(cd) - 1, (int) Math.ceil(cd + radius) + 1);
        }

        @Override
        Part part(int x, int d, int z) {
            double px = x + 0.5 - cx;
            double pd = d + 0.5 - cd;
            double pz = z + 0.5 - cz;
            if (pd < 0) {
                return Part.NONE;
            }
            // Flattened bowl: wider than deep.
            double dist = Math.sqrt(px * px + pz * pz + pd * pd * 2.2);
            if (dist > radius) {
                return Part.NONE;
            }
            if (dist >= radius - 1.6) {
                return Part.NEST_WALL;
            }
            return d >= fill ? Part.NEST_FILL : Part.NONE;
        }
    }

    // ---------------------------------------------------------------------------------------- the plan

    private final long seed;
    private final Frame frame;
    private final IntToDoubleFunction voidRadius;
    private final EdgeTerrain.Rim rim;
    final int levels;
    final int columns;
    final List<Node> nodes = new ArrayList<>();
    final List<Edge> edges = new ArrayList<>();
    final List<Element> elements = new ArrayList<>();
    final List<Room> rooms = new ArrayList<>();
    final List<Crevasse> crevasses = new ArrayList<>();
    final List<Shaft> shafts = new ArrayList<>();
    final List<Cup> cups = new ArrayList<>();
    /** Mouths of the windows {x, d, z} (feet, where the tunnel meets the void side). */
    final List<int[]> windows = new ArrayList<>();
    /** Dead ends {x, d, z} (stubs and false descents). */
    final List<int[]> deadEnds = new ArrayList<>();
    /** Holes of the neritantans {x, d, z, dx, dz}: 1×1, two blocks deep, in the walls of the cavities. */
    final List<int[]> holes = new ArrayList<>();
    /** Marks of the explorers {x, d, z, kind, true ? 1 : 0}: kinds below. */
    final List<int[]> marks = new ArrayList<>();
    /** Relic pots {x, d, z}. */
    final List<int[]> pots = new ArrayList<>();
    /** Entry and exit nodes. */
    final Node[] entries;
    final Node[] exits;
    /** The four itineraries (node lists) and their walking seconds. */
    final List<List<Node>> itineraries = new ArrayList<>();
    final List<Double> itinerarySeconds = new ArrayList<>();
    /** Shortest way through (seconds), over all entries and exits. */
    double shortest;
    /** Angle and depth of the ship; nodes near it left out (its cavern is dug by the ship). */
    final double shipA;
    final List<Node> shipGates = new ArrayList<>();
    /** The wreck of the pirate ship at d {@link #SHIP_DEPTH}. */
    public final FaultShip ship;
    private Element[] all;
    /** Seed of the shape noises of the tunnels. */
    private final long shapeSalt;
    /** Natural noise caves around the network. */
    final FaultCaves caves;
    /** The bend of the plan into the world. */
    final Warp warp;
    private final Map<Long, int[]> index = new HashMap<>();
    /** The same index in an open-addressing table (no boxing on the hot path of {@link #at}). */
    private long[] cellKeys;
    private int[][] cellIds;
    private int cellMask;

    public static final int MARK_CHISEL = 0;
    public static final int MARK_TORCH = 1;
    public static final int MARK_ROPE = 2;
    public static final int MARK_SKELETON = 3;

    FaultNetwork(long seed, Frame frame, IntToDoubleFunction voidRadius, EdgeTerrain.Rim rim, RoutePlanner.Node[] j3, RoutePlanner.Node[] j4) {
        this.seed = AbyssNoise.mix(seed ^ 0x4641554C54L);
        this.frame = frame;
        this.voidRadius = voidRadius;
        this.rim = rim;
        SplittableRandom random = new SplittableRandom(this.seed);
        this.caves = new FaultCaves(this.seed, frame, voidRadius);
        double[][] anchors = new double[j3.length + j4.length][];
        for (int k = 0; k < j3.length; k++) {
            anchors[k] = new double[] {frame.x(j3[k].a(), j3[k].r()), frame.z(j3[k].a(), j3[k].r())};
        }
        for (int k = 0; k < j4.length; k++) {
            anchors[j3.length + k] = new double[] {frame.x(j4[k].a(), j4[k].r()), frame.z(j4[k].a(), j4[k].r())};
        }
        this.warp = new Warp(this.seed, anchors);
        this.shapeSalt = AbyssNoise.mix(this.seed + 0x54554245L);
        this.levels = (BOTTOM - 14 - (TOP + 14)) / LEVEL + 1;
        double mid = voidRadius.applyAsDouble(4800) + (LAYERS[0] + LAYERS[1]) / 2.0;
        this.columns = (int) Math.floor(2 * Math.PI * mid / COLUMN);
        this.shipA = -Math.PI + random.nextDouble() * 2 * Math.PI;

        List<double[]> reserved = new ArrayList<>();
        // The ship and its cavern: ±70 blocks round the wall, d 2,950–3,070.
        double shipHalf = 70.0 / mid;
        List<double[]> ship = List.of(new double[] {shipA - shipHalf, shipA + shipHalf, SHIP_DEPTH - 50, SHIP_DEPTH + 70});
        reserved.addAll(ship);
        caves.keepAngle(shipA - shipHalf - 0.02, shipA + shipHalf + 0.02, SHIP_DEPTH - 60, SHIP_DEPTH + 80);
        // The middle of the deck 4 blocks behind the face of the wall at that angle: the stern half in the stone, the bow
        // half out over the void.
        double face = voidRadius.applyAsDouble(SHIP_DEPTH);
        for (int k = 0; k < 3; k++) {
            face = rim.wall((int) Math.floor(frame.x(shipA, face)), SHIP_DEPTH, (int) Math.floor(frame.z(shipA, face)));
        }
        this.ship = new FaultShip(this.seed, frame, shipA, face + 4.0,
                random.nextBoolean() ? 1 : -1);
        elements.add(new ShipCavern(this.ship));

        Node[][][] grid = new Node[levels][columns][2];
        List<Crevasse> slots = planCrevasses(random, reserved, mid);
        List<double[]> halls = planHalls(random, reserved, mid);
        for (int j = 0; j < levels; j++) {
            for (int i = 0; i < columns; i++) {
                for (int k = 0; k < 2; k++) {
                    double a = wrapA(-Math.PI + (i + 0.5 + (random.nextDouble() - 0.5) * 0.8) * 2 * Math.PI / columns);
                    double rho = LAYERS[k] + (random.nextDouble() - 0.5) * 22.0;
                    int d = levelDepth(j) + random.nextInt(2 * JITTER + 1) - JITTER;
                    // The bend: the storeys undulate, rows of junctions break up (a smooth field, so neighbours move
                    // together and the ways between them curve instead of zigzagging).
                    double r0 = voidRadius.applyAsDouble(d) + rho;
                    double[] bend = warp.offsets(frame.blockX(a, r0), frame.blockZ(a, r0));
                    double bx = frame.x(a, r0) + bend[0];
                    double bz = frame.z(a, r0) + bend[2];
                    d += (int) Math.round(bend[1]);
                    a = frame.angle((int) Math.floor(bx), (int) Math.floor(bz));
                    rho = Math.max(IN + 8, Math.min(DEEP - 12, frame.radius((int) Math.floor(bx), (int) Math.floor(bz)) - voidRadius.applyAsDouble(d)));
                    if (blocked(ship, a, d, 16)) {
                        continue;
                    }
                    double r = voidRadius.applyAsDouble(d) + rho;
                    Node node = new Node(nodes.size(), j, i, k, a, rho, d, frame.blockX(a, r), frame.blockZ(a, r));
                    nodes.add(node);
                    grid[j][i][k] = node;
                }
            }
        }
        // Halls take the place of the nodes round them.
        for (double[] hall : halls) {
            int j = (int) hall[0];
            int i = (int) hall[1];
            Node centre = grid[j][i][0] != null ? grid[j][i][0] : grid[j][i][1];
            if (centre == null) {
                continue;
            }
            int span = (int) Math.ceil((hall[2] + 8) / COLUMN);
            for (int di = -span; di <= span; di++) {
                int c = Math.floorMod(i + di, columns);
                for (int k = 0; k < 2; k++) {
                    if (grid[j][c][k] != null && grid[j][c][k] != centre && di != -span && di != span) {
                        grid[j][c][k].dropped = true;
                    }
                }
            }
            centre.kind = Kind.HALL;
            // A hall spans both rows of the storey: its node stands in the middle of the band.
            centre.rho = (LAYERS[0] + LAYERS[1]) / 2.0;
            double hr = r(centre.d, centre.rho);
            centre.x = frame.blockX(centre.a, hr);
            centre.z = frame.blockZ(centre.a, hr);
            centre.rx = hall[2];
            centre.rz = hall[3];
            centre.height = (int) hall[4];
        }
        for (int j = 0; j < levels; j++) {
            for (int i = 0; i < columns; i++) {
                for (int k = 0; k < 2; k++) {
                    if (grid[j][i][k] != null && grid[j][i][k].dropped) {
                        grid[j][i][k] = null;
                    }
                }
            }
        }
        nodes.removeIf(n -> n.dropped);
        // Crevasses: one node at the top and one at the bottom, the storeys between left out where they stand.
        List<Crevasse> placed = new ArrayList<>();
        for (Crevasse slot : slots) {
            placed.add(slot);
        }
        for (Crevasse slot : placed) {
            for (int j = 0; j < levels; j++) {
                for (int i = 0; i < columns; i++) {
                    for (int k = 0; k < 2; k++) {
                        Node n = grid[j][i][k];
                        if (n != null && n.d > slot.top - 12 && n.d < slot.bottom + 12 && near(slot, n.x + 0.5, n.z + 0.5, 10)) {
                            grid[j][i][k] = null;
                            n.dropped = true;
                        }
                    }
                }
            }
        }
        nodes.removeIf(n -> n.dropped);
        for (int id = 0; id < nodes.size(); id++) {
            nodes.get(id).id = id;
        }

        // Storeys: spanning tree + loops.
        for (int j = 0; j < levels; j++) {
            storey(random, grid[j], slots);
        }
        // Crevasses as ways down.
        for (Crevasse slot : placed) {
            connectCrevasse(random, grid, slot);
        }
        // Gates in from J3 and out to J4.
        entries = new Node[j3.length];
        for (int k = 0; k < j3.length; k++) {
            entries[k] = gate(grid, j3[k], 0, true);
        }
        exits = new Node[j4.length];
        for (int k = 0; k < j4.length; k++) {
            exits[k] = gate(grid, j4[k], levels - 1, false);
        }
        // Ways down between storeys, as few as the walking time allows.
        descents(random, grid, slots, reserved);
        // Ship gates: the nodes of the storeys at the ship depth nearest its ends, on both sides.
        shipGates(random, grid, mid);
        // Four itineraries, refuges along them, then the rooms and the dressing.
        itineraries(j3, j4);
        refuges(random);
        cavities(random);
        stubs(random, slots);
        windowsAndNests(random, slots);
        buildRooms(random);
        marksAndPots(random);
        this.all = elements.toArray(new Element[0]);
        index();
        // Pots and marks only where they stand in a tunnel on its floor (or, for a chiselled mark, in its wall).
        pots.removeIf(p -> net(p[0], p[1], p[2]) != Part.AIR || !net(p[0], p[1] + 1, p[2]).solid());
        marks.removeIf(m -> m[3] == MARK_CHISEL ? !net(m[0], m[1], m[2]).solid()
                : net(m[0], m[1], m[2]) != Part.AIR || !net(m[0], m[1] + 1, m[2]).solid());
        neritantanHoles(random);
        for (int[] hole : holes) {
            elements.add(new Hole(hole[0], hole[1], hole[2], hole[3], hole[4]));
        }
        this.all = elements.toArray(new Element[0]);
        index.clear();
        index();
        toBottom();
        relicNiches(random);
    }

    /** Walled niches of relics {potX, d, potZ, plugX, plugZ}: a pot behind one block of gravel in a tunnel wall. */
    final List<int[]> niches = new ArrayList<>();
    /** Niches per world, and the least distance between two of them. */
    static final int NICHES = 70;
    private static final int NICHE_SPACING = 36;

    private boolean rock(int x, int d, int z) {
        return net(x, d, z) == Part.NONE && !caves.air(x, d, z)
                && frame.radius(x, z) > voidRadius.applyAsDouble(d) + AbyssShape.WALL_AMPLITUDE + 2 && !ship.contains(x, d, z);
    }

    /**
     * Relic niches: half of them beside the ways of the itineraries, the rest in any tunnel of the network. Each one is a
     * one-block hollow in the wall at floor level, closed by gravel (soft in the hard rock of the fault), holding a pot;
     * every other block round the pot is rock, the plug touches the air of the tunnel.
     */
    private void relicNiches(SplittableRandom random) {
        java.util.Set<Edge> onWays = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (List<Node> path : itineraries) {
            for (int p = 0; p + 1 < path.size(); p++) {
                Edge e = edgeBetween(path.get(p), path.get(p + 1));
                if (e != null && e.way == Way.TUNNEL) {
                    onWays.add(e);
                }
            }
        }
        java.util.Set<Edge> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        List<Edge> ways = new ArrayList<>(onWays);
        List<Edge> others = new ArrayList<>();
        for (Node n : nodes) {
            for (Edge e : n.edges) {
                if (e.active && e.way == Way.TUNNEL && !onWays.contains(e) && seen.add(e)) {
                    others.add(e);
                }
            }
        }
        for (int pass = 0; pass < 2; pass++) {
            List<Edge> pool = pass == 0 ? ways : others;
            int goal = pass == 0 ? NICHES / 2 : NICHES;
            for (int tries = 0; tries < 4000 && niches.size() < goal && !pool.isEmpty(); tries++) {
                Edge e = pool.get(random.nextInt(pool.size()));
                Element element = e.elements.get(random.nextInt(e.elements.size()));
                if (!(element instanceof Tube tube) || tube.rows < 2 || tube.length < 4) {
                    continue;
                }
                int[] niche = niche(tube, random.nextBoolean() ? 1 : -1);
                if (niche == null) {
                    continue;
                }
                boolean far = true;
                for (int[] other : niches) {
                    if (Math.abs(other[0] - niche[0]) + Math.abs(other[1] - niche[1]) + Math.abs(other[2] - niche[2]) < NICHE_SPACING) {
                        far = false;
                        break;
                    }
                }
                if (far) {
                    niches.add(niche);
                }
            }
        }
    }

    /** A niche off the middle of a tube on one side, or null where the wall does not allow it. */
    private int[] niche(Tube tube, int side) {
        double cx = (tube.ax + tube.bx) / 2;
        double cz = (tube.az + tube.bz) / 2;
        double nx = -(tube.bz - tube.az) / tube.length * side;
        double nz = (tube.bx - tube.ax) / tube.length * side;
        int bx = (int) Math.floor(cx);
        int bz = (int) Math.floor(cz);
        // The floor row of the way here: the lowest open block of the column at the centre.
        int f = Integer.MIN_VALUE;
        for (int d = Math.min(tube.f0, tube.f1) - 3; d <= Math.max(tube.f0, tube.f1) + 2; d++) {
            if (net(bx, d, bz) == Part.AIR && net(bx, d + 1, bz).solid()) {
                f = d;
                break;
            }
        }
        if (f == Integer.MIN_VALUE) {
            return null;
        }
        int lastX = bx;
        int lastZ = bz;
        for (double t = 0.5; t <= 6.0; t += 0.5) {
            int x = (int) Math.floor(cx + nx * t);
            int z = (int) Math.floor(cz + nz * t);
            if (x == lastX && z == lastZ) {
                continue;
            }
            if (!rock(x, f, z)) {
                if (net(x, f, z) != Part.AIR) {
                    return null;
                }
                lastX = x;
                lastZ = z;
                continue;
            }
            // The plug: a wall block with the way's air before it; the pot one block further, walled all round.
            if (Math.abs(x - lastX) + Math.abs(z - lastZ) != 1 || !rock(x, f + 1, z)
                    || !net(lastX, f + 1, lastZ).solid() || caves.air(lastX, f + 1, lastZ)) {
                return null;
            }
            int px = x + (x - lastX);
            int pz = z + (z - lastZ);
            if (!rock(px, f, pz) || !rock(px, f + 1, pz) || !rock(px, f - 1, pz)) {
                return null;
            }
            int[][] around = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int[] a : around) {
                int ax = px + a[0];
                int az = pz + a[1];
                if (!(ax == x && az == z) && !rock(ax, f, az)) {
                    return null;
                }
            }
            return new int[] {px, f, pz, x, z};
        }
        return null;
    }

    /** The relic niches {potX, d, potZ, plugX, plugZ}. */
    public List<int[]> niches() {
        return List.copyOf(niches);
    }

    static int levelDepth(int j) {
        return TOP + 14 + j * LEVEL;
    }

    static double wrapA(double a) {
        return RoutePiece.wrap(a);
    }

    private static boolean blocked(List<double[]> reserved, double a, int d, int margin) {
        for (double[] box : reserved) {
            if (d >= box[2] - margin && d <= box[3] + margin && angleIn(a, box[0], box[1])) {
                return true;
            }
        }
        return false;
    }

    private static boolean angleIn(double a, double lo, double hi) {
        double mid = (lo + hi) / 2.0;
        return Math.abs(wrapA(a - mid)) <= (hi - lo) / 2.0;
    }

    private boolean near(Crevasse slot, double x, double z, double margin) {
        double px = x - slot.cx;
        double pz = z - slot.cz;
        double u = px * slot.tx + pz * slot.tz;
        double v = -px * slot.tz + pz * slot.tx;
        return Math.abs(u) <= slot.hu + 1 + margin && Math.abs(v) <= slot.hv + 1 + margin;
    }

    double r(int d, double rho) {
        return voidRadius.applyAsDouble(d) + rho;
    }

    /** World point of (a, rho) at depth d. */
    double[] point(double a, double rho, int d) {
        double r = r(d, rho);
        return new double[] {frame.x(a, r), frame.z(a, r)};
    }

    // ---------------------------------------------------------------------------------------- crevasses, halls

    private List<Crevasse> planCrevasses(SplittableRandom random, List<double[]> reserved, double mid) {
        List<Crevasse> slots = new ArrayList<>();
        int wanted = 70;
        for (int tries = 0; tries < 2000 && slots.size() < wanted; tries++) {
            int span = 2 + random.nextInt(5);
            int j = random.nextInt(Math.max(1, levels - span - 1));
            int top = levelDepth(j) + 1;
            int bottom = levelDepth(j + span);
            boolean lit = random.nextInt(5) < 2;
            double rho = lit ? 44.0 + random.nextDouble() * 6 : 62.0 + random.nextDouble() * 18;
            double a = -Math.PI + random.nextDouble() * 2 * Math.PI;
            int hu = 4 + random.nextInt(4);
            int hv = 3 + random.nextInt(3);
            double half = (hu + 30.0) / mid;
            if (blocked(reserved, a, top, 20) || blocked(reserved, a, bottom, 20)) {
                continue;
            }
            boolean clash = false;
            for (double[] box : reserved) {
                if (bottom + 20 >= box[2] && top - 20 <= box[3] && Math.abs(wrapA(a - (box[0] + box[1]) / 2)) <= half + (box[1] - box[0]) / 2) {
                    clash = true;
                    break;
                }
            }
            if (clash) {
                continue;
            }
            int midD = (top + bottom) / 2;
            double r = r(midD, rho);
            // Square to the block grid (so its shelf runs block by block), turned the way nearest the wall.
            double cx = Math.floor(frame.x(a, r));
            double cz = Math.floor(frame.z(a, r));
            double wx = -Math.sin(frame.theta0() + a);
            double wz = Math.cos(frame.theta0() + a);
            double tx = Math.abs(wx) >= Math.abs(wz) ? Math.signum(wx) : 0;
            double tz = tx == 0 ? Math.signum(wz) : 0;
            int passes = Math.max(2, (bottom - top) / hu);
            int gaps = 1 + random.nextInt(2);
            int[] gapPass = new int[gaps];
            int[] gapAt = new int[gaps];
            for (int g = 0; g < gaps; g++) {
                // Never the last pass (a rope needs a pass under it), away from the turns.
                gapPass[g] = random.nextInt(passes - 1);
                gapAt[g] = 2 + random.nextInt(Math.max(1, 2 * hu - 7));
            }
            Crevasse slot = new Crevasse(cx, cz, tx, tz, hu, hv, top, bottom, random.nextLong(), gapPass, gapAt);
            slot.lit = lit;
            int columns = random.nextInt(3);
            for (int c = 0; c < columns; c++) {
                // Kept off the ledges (v ≥ -hv + 3.5).
                double v = -hv + 3.5 + random.nextDouble() * Math.max(0.0, 2 * hv - 5.0);
                if (v <= hv - 1.2) {
                    slot.columns.add(new double[] {(random.nextDouble() - 0.5) * (hu - 2.5) * 2, v});
                }
            }
            slots.add(slot);
            reserved.add(new double[] {a - half, a + half, top - 4, bottom + 4});
        }
        return slots;
    }

    /** Great halls: {level, column, rx, rz, height}, about one every 200 m on each half of the circle. */
    private List<double[]> planHalls(SplittableRandom random, List<double[]> reserved, double mid) {
        List<double[]> halls = new ArrayList<>();
        for (int half = 0; half < 2; half++) {
            int d = TOP + 80 + random.nextInt(100);
            while (d < BOTTOM - 60) {
                int j = Math.max(0, Math.min(levels - 1, (d - TOP - 14) / LEVEL));
                int i = half * columns / 2 + random.nextInt(columns / 2);
                double a = -Math.PI + (i + 0.5) * 2 * Math.PI / columns;
                double rx = 12.5 + random.nextDouble() * 17.5;
                if (!blocked(reserved, a, levelDepth(j), 30)) {
                    double rz = Math.min(22.0, 10.0 + random.nextDouble() * 12.0);
                    int height = 9 + random.nextInt(6);
                    halls.add(new double[] {j, i, rx, rz, height});
                    double span = (rx + 20) / mid;
                    reserved.add(new double[] {a - span, a + span, levelDepth(j) - 20, levelDepth(j) + 6});
                }
                d += 150 + random.nextInt(101);
            }
        }
        return halls;
    }

    // ---------------------------------------------------------------------------------------- tunnels

    private boolean crosses(List<Crevasse> slots, double ax, double az, int fa, double bx, double bz, int fb) {
        for (Crevasse slot : slots) {
            if (Math.max(fa, fb) + 2 < slot.top - 6 || Math.min(fa, fb) - 4 > slot.bottom + 2) {
                continue;
            }
            for (int s = 0; s <= 8; s++) {
                double t = s / 8.0;
                if (near(slot, ax + t * (bx - ax), az + t * (bz - az), 4)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * A winding tunnel from (ax, az, fa) to (bx, bz, fb): pieces of at most 11 blocks, each bent from the last,
     * rising and falling a little. Returns its tubes; {@code seconds} gets its walking time.
     */
    private List<Element> winding(SplittableRandom random, double ax, double az, int fa, double bx, double bz, int fb,
                                  double half, boolean crawl, double[] seconds) {
        return winding(random, ax, az, fa, bx, bz, fb, half, crawl, seconds, 2);
    }

    /** The same with {@code rows} of walking room (3 for the ways to the wreck: room to step up where the floor heaves). */
    private List<Element> winding(SplittableRandom random, double ax, double az, int fa, double bx, double bz, int fb,
                                  double half, boolean crawl, double[] seconds, int rows) {
        List<Element> tubes = new ArrayList<>();
        double dx = bx - ax;
        double dz = bz - az;
        double s = Math.hypot(dx, dz);
        int pieces = Math.max(1, (int) Math.ceil(s / 10.0));
        double nx = s < 1e-6 ? 0 : -dz / s;
        double nz = s < 1e-6 ? 0 : dx / s;
        double[] px = new double[pieces + 1];
        double[] pz = new double[pieces + 1];
        int[] pf = new int[pieces + 1];
        px[0] = ax;
        pz[0] = az;
        pf[0] = fa;
        px[pieces] = bx;
        pz[pieces] = bz;
        pf[pieces] = fb;
        int sign = random.nextBoolean() ? 1 : -1;
        for (int p = 1; p < pieces; p++) {
            double t = p / (double) pieces;
            double wobble = sign * (1.5 + random.nextDouble() * 2.5);
            sign = -sign;
            px[p] = ax + t * dx + nx * wobble;
            pz[p] = az + t * dz + nz * wobble;
            pf[p] = (int) Math.round(fa + t * (fb - fa) + (random.nextInt(3) - 1));
        }
        // Keep every piece within the slope, the crawl flat.
        for (int pass = 0; pass < 2; pass++) {
            for (int p = 1; p < pieces; p++) {
                double t = p / (double) pieces;
                int lin = (int) Math.round(fa + t * (fb - fa));
                double before = Math.hypot(px[p] - px[p - 1], pz[p] - pz[p - 1]);
                double after = Math.hypot(px[p + 1] - px[p], pz[p + 1] - pz[p]);
                if (Math.abs(pf[p] - pf[p - 1]) > SLOPE * before || Math.abs(pf[p + 1] - pf[p]) > SLOPE * after) {
                    pf[p] = lin;
                }
            }
        }
        int crawlAt = -1;
        if (crawl && pieces >= 3) {
            int p = 1 + random.nextInt(pieces - 2);
            if (pf[p] == pf[p + 1]) {
                crawlAt = p;
            }
        }
        double total = 0;
        for (int p = 0; p < pieces; p++) {
            boolean low = p == crawlAt;
            int f0 = pf[p];
            int f1 = pf[p + 1];
            Tube tube = new Tube(px[p], pz[p], f0, px[p + 1], pz[p + 1], f1, low ? 0.75 : half, low ? 1 : rows, false, true, shapeSalt);
            tubes.add(tube);
            double len = Math.sqrt(tube.length * tube.length + (f1 - f0) * (f1 - f0));
            total += len / (low ? CRAWL : WALK);
        }
        seconds[0] = total;
        return tubes;
    }

    private static double width(SplittableRandom random) {
        int w = random.nextInt(10);
        return w < 3 ? 0.75 : w < 8 ? 1.1 : 1.6;
    }

    private void link(Node a, Node b, Way way, double seconds, List<Element> parts) {
        Edge edge = new Edge(a, b, way, seconds, parts);
        a.edges.add(edge);
        b.edges.add(edge);
        edges.add(edge);
        elements.addAll(parts);
    }

    /** The tunnels of one storey: a random spanning tree of its nodes plus loops. */
    private void storey(SplittableRandom random, Node[][] row, List<Crevasse> slots) {
        List<Node[]> candidates = new ArrayList<>();
        for (int i = 0; i < columns; i++) {
            for (int k = 0; k < 2; k++) {
                Node n = row[i][k];
                if (n == null) {
                    continue;
                }
                // Along the wall: to the next node of the same row (skipping up to two missing columns).
                for (int step = 1; step <= 3; step++) {
                    Node m = row[Math.floorMod(i + step, columns)][k];
                    if (m != null) {
                        candidates.add(new Node[] {n, m});
                        break;
                    }
                }
                if (k == 0 && row[i][1] != null) {
                    candidates.add(new Node[] {n, row[i][1]});
                }
            }
        }
        // Kruskal with random weights, then about one edge in five of the rest for loops.
        double[] weights = new double[candidates.size()];
        Integer[] order = new Integer[candidates.size()];
        for (int c = 0; c < candidates.size(); c++) {
            weights[c] = random.nextDouble();
            order[c] = c;
        }
        Arrays.sort(order, (p, q) -> Double.compare(weights[p], weights[q]));
        Map<Integer, Integer> parent = new HashMap<>();
        for (Integer c : order) {
            Node a = candidates.get(c)[0];
            Node b = candidates.get(c)[1];
            boolean tree = union(parent, a.id, b.id);
            if (!tree && random.nextDouble() > 0.2) {
                continue;
            }
            if (crosses(slots, a.x + 0.5, a.z + 0.5, a.d, b.x + 0.5, b.z + 0.5, b.d)) {
                continue;
            }
            double[] seconds = new double[1];
            boolean crawl = random.nextDouble() < 0.08;
            List<Element> parts = winding(random, a.x + 0.5, a.z + 0.5, a.d, b.x + 0.5, b.z + 0.5, b.d, width(random), crawl, seconds);
            link(a, b, Way.TUNNEL, seconds[0], parts);
        }
    }

    private static int find(Map<Integer, Integer> parent, int x) {
        int root = x;
        while (parent.getOrDefault(root, root) != root) {
            root = parent.get(root);
        }
        while (parent.getOrDefault(x, x) != root) {
            int next = parent.get(x);
            parent.put(x, root);
            x = next;
        }
        return root;
    }

    private static boolean union(Map<Integer, Integer> parent, int a, int b) {
        int ra = find(parent, a);
        int rb = find(parent, b);
        if (ra == rb) {
            return false;
        }
        parent.put(ra, rb);
        return true;
    }

    /** The node of the storey nearest a point, or null. */
    private static Node nearest(Node[][] row, double x, double z) {
        Node best = null;
        double bestD = Double.MAX_VALUE;
        for (Node[] column : row) {
            for (Node n : column) {
                if (n != null) {
                    double d = (n.x - x) * (n.x - x) + (n.z - z) * (n.z - z);
                    if (d < bestD) {
                        bestD = d;
                        best = n;
                    }
                }
            }
        }
        return best;
    }

    private void connectCrevasse(SplittableRandom random, Node[][][] grid, Crevasse slot) {
        double[] start = slot.cell(0);
        int[] last = slot.end();
        double[] end = slot.cell(last[0]);
        int jTop = Math.max(0, (slot.top - 1 - TOP - 14) / LEVEL);
        int jBottom = Math.min(levels - 1, (slot.bottom - TOP - 14) / LEVEL);
        Node up = nearest(grid[jTop], start[0], start[1]);
        Node down = nearest(grid[jBottom], end[0], end[1]);
        if (up == null || down == null || Math.hypot(up.x - start[0], up.z - start[1]) > 60 || Math.hypot(down.x - end[0], down.z - end[1]) > 60) {
            return;
        }
        // The way in: from the upper node to the start of the shelf, the way out from its end.
        double[] s1 = new double[1];
        List<Element> parts = new ArrayList<>(approach(random, up.x + 0.5, up.z + 0.5, up.d, start[0], start[1], slot.top, s1));
        double[] s2 = new double[1];
        parts.addAll(approach(random, end[0], end[1], slot.bottom, down.x + 0.5, down.z + 0.5, down.d, s2));
        parts.add(slot);
        double shelf = 2.0 * (slot.bottom - slot.top) / WALK;
        crevasses.add(slot);
        link(up, down, Way.CREVASSE, s1[0] + shelf + s2[0], parts);
        up.kind = up.kind == Kind.JUNCTION ? Kind.CREVASSE : up.kind;
        if (slot.lit) {
            // A window from the roof of the crevasse to the void lets the daylight fall in.
            double a = frame.angle((int) Math.floor(slot.cx), (int) Math.floor(slot.cz));
            int d = slot.top - 2;
            double[] out = point(a, -30, d);
            elements.addAll(crooked(random, slot.cx, slot.cz, out[0], out[1], d, 1.5));
            windows.add(new int[] {(int) Math.floor(out[0]), d, (int) Math.floor(out[1])});
        }
    }

    /** A tunnel from one point to another whose feet may differ by more than the slope allows: it winds as needed. */
    private List<Element> approach(SplittableRandom random, double ax, double az, int fa, double bx, double bz, int fb, double[] seconds) {
        double s = Math.hypot(bx - ax, bz - az);
        int drop = Math.abs(fb - fa);
        double need = drop / SLOPE + 2;
        if (s >= need) {
            return winding(random, ax, az, fa, bx, bz, fb, 1.1, false, seconds);
        }
        // Too steep for the straight line: a wide, irregular loop out into the rock and back, its two arms far apart
        // (never a spiral), each arm winding like any tunnel.
        // The loop runs along the wall (so it stays in the band of rock), its arms a spread apart across it, on the
        // side of the middle of the band.
        double spread = 9.0 + random.nextDouble() * 6.0;
        double reach = Math.max(8.0, (need - s - spread) / 2.0 + 2.0);
        double mx = (ax + bx) / 2;
        double mz = (az + bz) / 2;
        double rm = Math.hypot(mx - frame.centerX(), mz - frame.centerZ());
        double rx = (mx - frame.centerX()) / rm;
        double rz = (mz - frame.centerZ()) / rm;
        int sign = random.nextBoolean() ? 1 : -1;
        double ox = -rz * sign;
        double oz = rx * sign;
        double middle = voidRadius.applyAsDouble((fa + fb) / 2) + (LAYERS[0] + LAYERS[1]) / 2;
        double sx = rm < middle ? rx : -rx;
        double sz = rm < middle ? rz : -rz;
        double w1x = ax + ox * reach - sx * spread * 0.3;
        double w1z = az + oz * reach - sz * spread * 0.3;
        double w2x = bx + ox * reach * (0.8 + random.nextDouble() * 0.3) + sx * spread * 0.7;
        double w2z = bz + oz * reach * (0.8 + random.nextDouble() * 0.3) + sz * spread * 0.7;
        double l1 = Math.hypot(w1x - ax, w1z - az);
        double l2 = Math.hypot(w2x - w1x, w2z - w1z);
        double l3 = Math.hypot(bx - w2x, bz - w2z);
        double all = l1 + l2 + l3;
        int f1 = (int) Math.round(fa + (fb - fa) * l1 / all);
        int f2 = (int) Math.round(fa + (fb - fa) * (l1 + l2) / all);
        double[] t1 = new double[1];
        double[] t2 = new double[1];
        double[] t3 = new double[1];
        List<Element> parts = new ArrayList<>(winding(random, ax, az, fa, w1x, w1z, f1, 1.1, false, t1));
        parts.addAll(winding(random, w1x, w1z, f1, w2x, w2z, f2, 1.1, false, t2));
        parts.addAll(winding(random, w2x, w2z, f2, bx, bz, fb, 1.1, false, t3));
        seconds[0] = t1[0] + t2[0] + t3[0];
        return parts;
    }

    /** The way between a merge point (J3 above, J4 below) and the nearest node of the first or last storey. */
    private Node gate(Node[][][] grid, RoutePlanner.Node merge, int level, boolean in) {
        double r = merge.r();
        double mx = frame.x(merge.a(), r);
        double mz = frame.z(merge.a(), r);
        Node target = null;
        double best = Double.MAX_VALUE;
        for (int j = in ? level : level; in ? j < Math.min(levels, level + 3) : j > Math.max(0, level - 3); j += in ? 1 : -1) {
            for (Node[] column : grid[j]) {
                for (Node n : column) {
                    if (n != null && n.layer == 0) {
                        double d = Math.hypot(n.x - mx, n.z - mz);
                        if (d < best) {
                            best = d;
                            target = n;
                        }
                    }
                }
            }
            if (target != null) {
                break;
            }
        }
        int fm = merge.d();
        // The mouth: a straight piece with a floor under it from outside the furthest void to two blocks into the face
        // of the wall there, then a winding cave to the rock of the network.
        double[] outside = point(merge.a(), -AbyssShape.WALL_AMPLITUDE - 3.0, fm);
        double face = voidRadius.applyAsDouble(fm);
        for (int k = 0; k < 3; k++) {
            face = rim.wall((int) Math.floor(frame.x(merge.a(), face)), fm, (int) Math.floor(frame.z(merge.a(), face)));
        }
        double lipRho = Math.min(face - voidRadius.applyAsDouble(fm) + 2.0, IN - 4.0);
        double[] lip = point(merge.a(), lipRho, fm);
        double[] inside = point(merge.a(), IN + 4, fm);
        Node gateNode = new Node(nodes.size(), in ? -1 : levels, -1, 0, merge.a(), r - voidRadius.applyAsDouble(fm), fm,
                frame.blockX(merge.a(), r), frame.blockZ(merge.a(), r));
        gateNode.kind = in ? Kind.ENTRY : Kind.EXIT;
        nodes.add(gateNode);
        // The pieces follow the way in its own direction: from the mouth inwards on the way in, to the mouth on the way out.
        List<Element> parts = new ArrayList<>();
        double[] seconds = new double[1];
        Tube mouth;
        SplittableRandom bend = new SplittableRandom(seed + fm * 31L);
        double cave = Math.hypot(inside[0] - lip[0], inside[1] - lip[1]);
        if (in) {
            mouth = new Tube(outside[0], outside[1], fm, lip[0], lip[1], fm, 1.1, 3, true, true);
            parts.add(mouth);
            parts.addAll(winding(bend, lip[0], lip[1], fm, inside[0], inside[1], fm, 1.5, false, new double[1], 3));
            parts.addAll(approach(new SplittableRandom(seed + fm), inside[0], inside[1], fm, target.x + 0.5, target.z + 0.5, target.d, seconds));
        } else {
            mouth = new Tube(lip[0], lip[1], fm, outside[0], outside[1], fm, 1.1, 3, true, true);
            parts.addAll(approach(new SplittableRandom(seed + fm), target.x + 0.5, target.z + 0.5, target.d, inside[0], inside[1], fm, seconds));
            parts.addAll(winding(bend, inside[0], inside[1], fm, lip[0], lip[1], fm, 1.5, false, new double[1], 3));
            parts.add(mouth);
        }
        double time = (mouth.length + cave) / WALK + seconds[0];
        if (in) {
            link(gateNode, target, Way.GATE, time, parts);
        } else {
            link(target, gateNode, Way.GATE, time, parts);
        }
        return gateNode;
    }

    // ---------------------------------------------------------------------------------------- descents and time

    private final List<Node[]> descentCandidates = new ArrayList<>();

    private void descents(SplittableRandom random, Node[][][] grid, List<Crevasse> slots, List<double[]> reserved) {
        // The side (−1, +1) of the candidate arriving at each node: the next one leaves the other way, so that no run of
        // ways down lines up into one long slope.
        java.util.Map<Node, Integer> arriving = new java.util.HashMap<>();
        for (int j = 0; j + 1 < levels; j++) {
            for (int i = 0; i < columns; i++) {
                for (int k = 0; k < 2; k++) {
                    Node a = grid[j][i][k];
                    if (a == null) {
                        continue;
                    }
                    // Towards either side, near or far, drawn for each node (the first that exists): the ways down
                    // run every which way, never all in the same direction.
                    int[] order = {-2, -1, 1, 2};
                    for (int c = 3; c > 0; c--) {
                        int o = random.nextInt(c + 1);
                        int tmp = order[c];
                        order[c] = order[o];
                        order[o] = tmp;
                    }
                    Integer came = arriving.get(a);
                    for (int di : order) {
                        if (came != null && Integer.signum(di) == came) {
                            continue;
                        }
                        Node b = grid[j + 1][Math.floorMod(i + di, columns)][random.nextInt(2)];
                        if (b != null) {
                            descentCandidates.add(new Node[] {a, b});
                            arriving.put(b, Integer.signum(di));
                            break;
                        }
                    }
                }
            }
        }
        // Shuffle once; take them in order until the way through is short enough.
        for (int c = descentCandidates.size() - 1; c > 0; c--) {
            int o = random.nextInt(c + 1);
            Node[] tmp = descentCandidates.get(c);
            descentCandidates.set(c, descentCandidates.get(o));
            descentCandidates.set(o, tmp);
        }
        // A first handful on every storey boundary, so that the whole layer is open; then as many more, in the
        // shuffled order, as it takes to bring the way through under TARGET_HIGH minutes (binary search on how many).
        int[] perBoundary = new int[levels];
        List<Edge> rest = new ArrayList<>();
        for (Node[] pair : descentCandidates) {
            int j = pair[0].level;
            boolean first = perBoundary[j] < 2;
            Edge edge = descent(random, pair[0], pair[1], slots, first);
            if (edge != null && first) {
                perBoundary[j]++;
            } else if (edge != null) {
                rest.add(edge);
            }
        }
        int lo = 0;
        int hi = rest.size();
        activate(rest, hi);
        if (solve() > TARGET_HIGH * 60) {
            lo = hi;
        }
        while (lo < hi) {
            int mid = (lo + hi) / 2;
            activate(rest, mid);
            if (solve() <= TARGET_HIGH * 60) {
                hi = mid;
            } else {
                lo = mid + 1;
            }
        }
        activate(rest, lo);
        shortest = solve();
        // What is left out leaves no trace: no edge, no tunnel.
        for (Edge edge : rest) {
            if (edge.active) {
                edges.add(edge);
                elements.addAll(edge.elements);
                if (edge.way == Way.SHAFT) {
                    for (Element element : edge.elements) {
                        if (element instanceof Shaft shaft) {
                            shafts.add(shaft);
                        }
                    }
                }
            } else {
                edge.from.edges.remove(edge);
                edge.to.edges.remove(edge);
            }
        }
    }

    private static void activate(List<Edge> rest, int count) {
        for (int i = 0; i < rest.size(); i++) {
            rest.get(i).active = i < count;
        }
    }

    /** A way down from a to b (the next storey): a winding slope, or a shaft and a slope. */
    private Edge descent(SplittableRandom random, Node a, Node b, List<Crevasse> slots, boolean keep) {
        if (crosses(slots, a.x + 0.5, a.z + 0.5, a.d, b.x + 0.5, b.z + 0.5, b.d)) {
            return null;
        }
        double[] seconds = new double[1];
        List<Element> parts;
        Way way;
        if (random.nextInt(10) < 3) {
            // A shaft a third of the way, 12–18 deep, then the slope.
            int depth = Math.min(b.d - a.d - 4, 12 + random.nextInt(7));
            if (depth < 8) {
                return null;
            }
            double sx = a.x + 0.5 + (b.x - a.x) / 3.0;
            double sz = a.z + 0.5 + (b.z - a.z) / 3.0;
            int cx = (int) Math.floor(sx);
            int cz = (int) Math.floor(sz);
            double[] s1 = new double[1];
            parts = new ArrayList<>(winding(random, a.x + 0.5, a.z + 0.5, a.d, cx + 0.5, cz + 0.5, a.d, 1.1, false, s1));
            int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            int[] side = sides[random.nextInt(4)];
            // A ladder on the side faces away from the rock it hangs on.
            Part climb = random.nextInt(10) < 3 ? Part.ROPE
                    : side[0] == 1 ? Part.LADDER_WEST : side[0] == -1 ? Part.LADDER_EAST : side[1] == 1 ? Part.LADDER_NORTH : Part.LADDER_SOUTH;
            Shaft shaft = climb == Part.ROPE ? new Shaft(cx, cz, a.d, a.d + depth, 0, 0, Part.ROPE)
                    : new Shaft(cx, cz, a.d, a.d + depth, side[0], side[1], climb);
            parts.add(shaft);
            if (keep) {
                shafts.add(shaft);
            }
            double[] s2 = new double[1];
            parts.addAll(approach(random, cx + 0.5, cz + 0.5, a.d + depth, b.x + 0.5, b.z + 0.5, b.d, s2));
            seconds[0] = s1[0] + depth / CLIMB + s2[0];
            way = Way.SHAFT;
        } else {
            parts = approach(random, a.x + 0.5, a.z + 0.5, a.d, b.x + 0.5, b.z + 0.5, b.d, seconds);
            way = Way.DESCENT;
        }
        if (keep) {
            link(a, b, way, seconds[0], parts);
            return a.edges.get(a.edges.size() - 1);
        }
        // A candidate: on the nodes but not in the plan until chosen.
        Edge edge = new Edge(a, b, way, seconds[0], parts);
        a.edges.add(edge);
        b.edges.add(edge);
        return edge;
    }

    /** Dijkstra over the ways an itinerary may take; returns the seconds from the entries to the nearest exit. */
    private double solve() {
        double[] dist = dijkstra(List.of(entries), null);
        double best = Double.MAX_VALUE;
        for (Node exit : exits) {
            best = Math.min(best, dist[exit.id]);
        }
        return best;
    }

    private int[] previous;

    double[] dijkstra(List<Node> sources, Map<Edge, Double> penalty) {
        double[] dist = new double[nodes.size()];
        previous = new int[nodes.size()];
        Arrays.fill(dist, Double.MAX_VALUE);
        Arrays.fill(previous, -1);
        PriorityQueue<double[]> queue = new PriorityQueue<>((p, q) -> Double.compare(p[0], q[0]));
        for (Node s : sources) {
            dist[s.id] = 0;
            queue.add(new double[] {0, s.id});
        }
        while (!queue.isEmpty()) {
            double[] top = queue.poll();
            int id = (int) top[1];
            if (top[0] > dist[id]) {
                continue;
            }
            Node n = nodes.get(id);
            for (Edge e : n.edges) {
                if (!e.walkableFrom(n)) {
                    continue;
                }
                Node m = e.other(n);
                double cost = e.seconds * (penalty == null ? 1.0 : penalty.getOrDefault(e, 1.0));
                if (dist[id] + cost < dist[m.id]) {
                    dist[m.id] = dist[id] + cost;
                    previous[m.id] = id;
                    queue.add(new double[] {dist[m.id], m.id});
                }
            }
        }
        return dist;
    }

    private void itineraries(RoutePlanner.Node[] j3, RoutePlanner.Node[] j4) {
        Map<Edge, Double> penalty = new HashMap<>();
        for (int k = 0; k < entries.length; k++) {
            Node from = entries[k];
            Node to = exits[Math.min(exits.length - 1, k * exits.length / entries.length)];
            dijkstra(List.of(from), penalty);
            List<Node> path = new ArrayList<>();
            for (int id = to.id; id >= 0; id = previous[id]) {
                path.add(0, nodes.get(id));
            }
            double seconds = 0;
            for (int p = 0; p + 1 < path.size(); p++) {
                Edge e = edgeBetween(path.get(p), path.get(p + 1));
                if (e != null) {
                    seconds += e.seconds;
                    penalty.merge(e, 3.0, (x, y) -> x * y);
                }
            }
            itineraries.add(path);
            itinerarySeconds.add(seconds);
        }
    }

    /** Number of itineraries (always four). */
    public int itineraryCount() {
        return itineraries.size();
    }

    /** The junctions of itinerary k from top to bottom, as {x, d, z}. */
    public List<int[]> itineraryPoints(int k) {
        List<int[]> points = new ArrayList<>();
        for (Node n : itineraries.get(k)) {
            points.add(new int[] {n.x, n.d, n.z});
        }
        return points;
    }

    Edge edgeBetween(Node a, Node b) {
        Edge best = null;
        for (Edge e : a.edges) {
            if (e.other(a) == b && e.walkableFrom(a) && (best == null || e.seconds < best.seconds)) {
                best = e;
            }
        }
        return best;
    }

    /** Seconds from each node to the nearest exit along ways one may walk down (for the guides). */
    private void toBottom() {
        double[] dist = new double[nodes.size()];
        Arrays.fill(dist, Double.MAX_VALUE);
        PriorityQueue<double[]> queue = new PriorityQueue<>((p, q) -> Double.compare(p[0], q[0]));
        for (Node exit : exits) {
            dist[exit.id] = 0;
            queue.add(new double[] {0, exit.id});
        }
        while (!queue.isEmpty()) {
            double[] top = queue.poll();
            int id = (int) top[1];
            if (top[0] > dist[id]) {
                continue;
            }
            Node n = nodes.get(id);
            for (Edge e : n.edges) {
                Node m = e.other(n);
                // Reverse: m may walk to n.
                if (!e.walkableFrom(m)) {
                    continue;
                }
                if (dist[id] + e.seconds < dist[m.id]) {
                    dist[m.id] = dist[id] + e.seconds;
                    queue.add(new double[] {dist[m.id], m.id});
                }
            }
        }
        for (Node n : nodes) {
            n.toBottom = dist[n.id];
        }
    }

    private void shipGates(SplittableRandom random, Node[][][] grid, double mid) {
        for (int side = -1; side <= 1; side += 2) {
            double[] ledge = ship.landing(side);
            double a = wrapA(frame.angle((int) Math.floor(ledge[0]), (int) Math.floor(ledge[1])) + side * 60.0 / mid);
            Node best = null;
            double bestD = Double.MAX_VALUE;
            for (int j = 0; j < levels; j++) {
                if (Math.abs(levelDepth(j) - SHIP_DEPTH) > 40) {
                    continue;
                }
                for (Node[] column : grid[j]) {
                    for (Node n : column) {
                        if (n != null && n.layer == 0) {
                            double gap = Math.abs(wrapA(n.a - a)) * mid + Math.abs(n.d - SHIP_DEPTH) * 0.5;
                            if (gap < bestD) {
                                bestD = gap;
                                best = n;
                            }
                        }
                    }
                }
            }
            if (best != null) {
                shipGates.add(best);
                // A winding tunnel from the gate to the ledge at that end of the cavern.
                double[] landing = ship.landing(side);
                double ax = best.x + 0.5;
                double az = best.z + 0.5;
                if (Math.abs(SHIP_DEPTH - best.d) <= 4) {
                    elements.addAll(winding(random, ax, az, best.d, landing[0], landing[1], SHIP_DEPTH, 1.5, false, new double[1], 3));
                } else {
                    // A level tunnel from the gate to a shaft 10 blocks short of the ledge (a worn rope in it), then the
                    // last stretch on the level of the deck.
                    double dx = ax - landing[0];
                    double dz = az - landing[1];
                    double len = Math.max(1e-6, Math.hypot(dx, dz));
                    int sx = (int) Math.floor(landing[0] + dx / len * 10.0);
                    int sz = (int) Math.floor(landing[1] + dz / len * 10.0);
                    elements.addAll(winding(random, ax, az, best.d, sx + 0.5, sz + 0.5, best.d, 1.5, false, new double[1], 3));
                    elements.add(new Shaft(sx, sz, Math.min(best.d, SHIP_DEPTH), Math.max(best.d, SHIP_DEPTH), 0, 0, Part.ROPE));
                    elements.addAll(winding(random, sx + 0.5, sz + 0.5, SHIP_DEPTH, landing[0], landing[1], SHIP_DEPTH, 1.5, false,
                            new double[1], 3));
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------- rooms and dressing

    private void refuges(SplittableRandom random) {
        for (List<Node> path : itineraries) {
            int next = TOP + 420 + random.nextInt(120);
            for (Node n : path) {
                if (n.d < next || n.kind != Kind.JUNCTION && n.kind != Kind.CAVITY || n.level < 0 || n.level >= levels) {
                    continue;
                }
                boolean zone = false;
                for (int d = n.d - 12; d <= n.d + 12; d++) {
                    zone |= AbyssDepth.isInOverlap(d);
                }
                if (zone) {
                    continue;
                }
                n.kind = Kind.REFUGE;
                caves.keep(n.x - 14, n.x + 14, n.z - 14, n.z + 14, n.d - 16, n.d + 12);
                n.rx = 5.5;
                n.rz = 4.5;
                n.height = 4;
                next = n.d + 440 + random.nextInt(100);
            }
        }
    }

    private void cavities(SplittableRandom random) {
        for (Node n : nodes) {
            if (n.kind == Kind.JUNCTION && n.level >= 0 && n.level < levels && random.nextDouble() < 0.14) {
                n.kind = Kind.CAVITY;
                n.rx = 3.0 + random.nextDouble() * 7.0;
                n.rz = Math.min(8.0, 3.0 + random.nextDouble() * 5.0);
                n.height = 3 + random.nextInt(4);
            }
        }
    }

    /** Dead ends: branches that climb, false ways down that end in rubble. */
    private void stubs(SplittableRandom random, List<Crevasse> slots) {
        int count = nodes.size();
        for (int id = 0; id < count; id++) {
            Node n = nodes.get(id);
            if (n.kind != Kind.JUNCTION || n.level < 1 || n.level >= levels - 1 || random.nextDouble() > 0.1) {
                continue;
            }
            boolean up = random.nextBoolean();
            int drop = (up ? -1 : 1) * (8 + random.nextInt(12));
            double angle = random.nextDouble() * Math.PI * 2;
            double len = Math.abs(drop) / SLOPE + 4;
            double bx = n.x + 0.5 + Math.cos(angle) * len;
            double bz = n.z + 0.5 + Math.sin(angle) * len;
            double br = Math.hypot(bx - frame.centerX(), bz - frame.centerZ()) - voidRadius.applyAsDouble(n.d + drop);
            if (br < IN + 6 || br > DEEP - 8 || crosses(slots, n.x + 0.5, n.z + 0.5, n.d, bx, bz, n.d + drop)) {
                continue;
            }
            double[] seconds = new double[1];
            elements.addAll(winding(random, n.x + 0.5, n.z + 0.5, n.d, bx, bz, n.d + drop, width(random), false, seconds));
            deadEnds.add(new int[] {(int) Math.floor(bx), n.d + drop, (int) Math.floor(bz), up ? 1 : 0});
        }
    }

    /** A window to the void: three crooked pieces, a little higher in the middle, the sides shifted this way and that. */
    private List<Element> crooked(SplittableRandom random, double ax, double az, double bx, double bz, int d, double half) {
        double len = Math.hypot(bx - ax, bz - az);
        double nx = -(bz - az) / len;
        double nz = (bx - ax) / len;
        double s1 = (random.nextBoolean() ? 1 : -1) * (1.5 + random.nextDouble() * 2.5);
        double s2 = -Math.signum(s1) * (1.0 + random.nextDouble() * 2.5);
        double[] xs = {ax, ax + (bx - ax) / 3 + nx * s1, ax + 2 * (bx - ax) / 3 + nx * s2, bx};
        double[] zs = {az, az + (bz - az) / 3 + nz * s1, az + 2 * (bz - az) / 3 + nz * s2, bz};
        int[] ds = {d, d - random.nextInt(2), d - random.nextInt(2), d};
        List<Element> list = new ArrayList<>();
        for (int k = 0; k < 3; k++) {
            list.add(new Tube(xs[k], zs[k], ds[k], xs[k + 1], zs[k + 1], ds[k + 1], half, 3, false, false, shapeSalt));
        }
        return list;
    }

    private void windowsAndNests(SplittableRandom random, List<Crevasse> slots) {
        List<int[]> mouths = new ArrayList<>();
        for (Node n : new ArrayList<>(nodes)) {
            if (n.layer != 0 || n.level < 0 || n.level >= levels || Math.abs(n.d - SHIP_DEPTH) < 90 && Math.abs(wrapA(n.a - shipA)) < 0.4) {
                continue;
            }
            if (random.nextDouble() > 0.08) {
                continue;
            }
            double[] out = point(n.a, -AbyssShape.WALL_AMPLITUDE - 4.0, n.d);
            if (crosses(slots, n.x + 0.5, n.z + 0.5, n.d, out[0], out[1], n.d)) {
                continue;
            }
            double half = random.nextBoolean() ? 1.1 : 1.6;
            elements.addAll(crooked(random, n.x + 0.5, n.z + 0.5, out[0], out[1], n.d, half));
            int[] mouth = {(int) Math.floor(out[0]), n.d, (int) Math.floor(out[1])};
            windows.add(mouth);
            mouths.add(new int[] {mouth[0], mouth[1], mouth[2]});
        }
        // Nests: one every 100–200 m of depth, beside a window and under it.
        mouths.sort((p, q) -> Integer.compare(p[1], q[1]));
        int next = TOP + 60 + random.nextInt(80);
        for (int[] mouth : mouths) {
            if (mouth[1] < next || mouth[1] > BOTTOM - 40) {
                continue;
            }
            double a = frame.angle(mouth[0], mouth[2]);
            double radius = 6.0 + random.nextDouble() * 4.0;
            int side = random.nextBoolean() ? 1 : -1;
            double along = side * (14.0 + random.nextDouble() * 10.0);
            double mid = voidRadius.applyAsDouble(mouth[1]);
            double ca = wrapA(a + along / mid);
            int cd = mouth[1] + 6 + random.nextInt(10);
            // Hang it on the nearest wall: its back third in the rock.
            double wall = Double.MAX_VALUE;
            for (int s = -2; s <= 2; s++) {
                double sa = wrapA(ca + s * radius / 2 / mid);
                for (int dd = 0; dd <= (int) radius; dd += 3) {
                    int x = frame.blockX(sa, mid);
                    int z = frame.blockZ(sa, mid);
                    wall = Math.min(wall, rim.wall(x, cd + dd, z));
                }
            }
            boolean clear = true;
            for (int[] w : windows) {
                if (Math.abs(w[1] - cd) < radius + 6 && Math.abs(wrapA(frame.angle(w[0], w[2]) - ca)) * mid < radius + 6) {
                    clear = false;
                    break;
                }
            }
            if (!clear) {
                continue;
            }
            double r = wall - radius * 0.35;
            Cup cup = new Cup(frame.x(ca, r), cd, frame.z(ca, r), radius);
            cups.add(cup);
            elements.add(cup);
            next = mouth[1] + 100 + random.nextInt(101);
        }
    }

    private void buildRooms(SplittableRandom random) {
        for (Node n : nodes) {
            if (n.kind != Kind.CAVITY && n.kind != Kind.HALL && n.kind != Kind.REFUGE) {
                continue;
            }
            double tx = -Math.sin(frame.theta0() + n.a);
            double tz = Math.cos(frame.theta0() + n.a);
            double cx = n.x + 0.5;
            double cz = n.z + 0.5;
            Room room = new Room(n, cx, cz, n.d, tx, tz, n.rx, n.rz, n.height, random.nextLong());
            if (n.kind == Kind.HALL) {
                // Pillars and boulders, away from the ways in; sometimes a pool.
                int pillars = 2 + random.nextInt(4);
                for (int tries = 0; tries < 40 && room.rocks.size() < pillars + 3; tries++) {
                    double u = (random.nextDouble() - 0.5) * 1.6 * n.rx;
                    double v = (random.nextDouble() - 0.5) * 1.6 * n.rz;
                    double px = cx + u * tx - v * tz;
                    double pz = cz + u * tz + v * tx;
                    boolean boulder = room.rocks.size() >= pillars;
                    double radius = boulder ? 1.2 + random.nextDouble() * 0.8 : 1.0 + random.nextDouble() * 1.5;
                    if (clearOfWays(n, px, pz, radius + 2.0) && Math.hypot(px - n.x - 0.5, pz - n.z - 0.5) > radius + 3) {
                        room.rocks.add(new double[] {px, pz, radius, boulder ? 1 : 0});
                    }
                }
                if (random.nextInt(10) < 3) {
                    for (int tries = 0; tries < 20; tries++) {
                        double u = (random.nextDouble() - 0.5) * n.rx;
                        double v = (random.nextDouble() - 0.5) * n.rz;
                        double px = cx + u * tx - v * tz;
                        double pz = cz + u * tz + v * tx;
                        double radius = 2.0 + random.nextDouble() * 2.0;
                        if (clearOfWays(n, px, pz, radius + 1.5) && Math.hypot(px - n.x - 0.5, pz - n.z - 0.5) > radius + 3) {
                            room.pool = new double[] {px, pz, radius};
                            break;
                        }
                    }
                }
            }
            rooms.add(room);
            elements.add(room);
        }
    }

    /** Whether a point is further than {@code margin} from every tunnel leaving the node (in its first 40 blocks). */
    private boolean clearOfWays(Node n, double px, double pz, double margin) {
        for (Edge e : n.edges) {
            for (Element el : e.elements) {
                if (el instanceof Tube t) {
                    double ux = t.bx - t.ax;
                    double uz = t.bz - t.az;
                    double len2 = ux * ux + uz * uz;
                    double s = len2 < 1e-9 ? 0 : Math.max(0, Math.min(1, ((px - t.ax) * ux + (pz - t.az) * uz) / len2));
                    double qx = px - t.ax - s * ux;
                    double qz = pz - t.az - s * uz;
                    if (Math.hypot(qx, qz) < margin + t.half && Math.abs((t.f0 + s * (t.f1 - t.f0)) - n.d) < 6) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /**
     * Marks of the explorers on some good ways (and a few false ones in dead ends), skeletons with their bag (a pot).
     * A mark is {x, d, z, kind, true ? 1 : 0, along x, along z}: a chiselled block in the wall at eye height, a burnt
     * torch or an old rope against the wall, a skeleton lying on the side of a tunnel at least two wide.
     */
    private void marksAndPots(SplittableRandom random) {
        for (List<Node> path : itineraries) {
            for (int p = 1; p + 1 < path.size(); p++) {
                Node n = path.get(p);
                if (n.edges.size() < 3 || random.nextDouble() > 0.35) {
                    continue;
                }
                Edge e = edgeBetween(n, path.get(p + 1));
                int kind = random.nextInt(10) < 5 ? MARK_CHISEL : random.nextInt(10) < 6 ? MARK_TORCH : MARK_ROPE;
                int[] mark = e == null ? null : side(e, n, 3.5, kind, true);
                if (mark != null) {
                    marks.add(mark);
                }
            }
        }
        for (Node n : nodes) {
            for (Edge e : n.edges) {
                // False marks: at the start of a few dead-end branches.
                if (e.way == Way.TUNNEL && e.from == n && e.to.edges.size() == 1 && random.nextDouble() < 0.04) {
                    int[] mark = side(e, n, 3.5, random.nextBoolean() ? MARK_CHISEL : MARK_TORCH, false);
                    if (mark != null) {
                        marks.add(mark);
                    }
                }
            }
        }
        // Skeletons of explorers with their bag: along the itineraries and in a few dead ends.
        int skeletons = 0;
        for (List<Node> path : itineraries) {
            for (int p = 2; p + 1 < path.size() && skeletons < 30; p += 14 + random.nextInt(16)) {
                Edge e = edgeBetween(path.get(p), path.get(p + 1));
                int[] mark = e == null ? null : side(e, path.get(p), 6.5, MARK_SKELETON, true);
                if (mark != null) {
                    marks.add(mark);
                    pots.add(new int[] {mark[0] + mark[5], mark[1], mark[2] + mark[6]});
                    skeletons++;
                }
            }
        }
        for (Node n : nodes) {
            if (skeletons >= 38) {
                break;
            }
            if (n.edges.size() == 1 && n.kind == Kind.JUNCTION && random.nextDouble() < 0.01) {
                Edge e = n.edges.get(0);
                int[] mark = side(e, n, 4.5, MARK_SKELETON, false);
                if (mark != null) {
                    marks.add(mark);
                    pots.add(new int[] {mark[0] + mark[5], mark[1], mark[2] + mark[6]});
                    skeletons++;
                }
            }
        }
        // Pots in the cavities of the neritantans, at the far end of the room.
        int inCavities = 0;
        for (Room room : rooms) {
            if (room.node.kind != Kind.CAVITY || inCavities >= 36 || room.rx < 4.5 || random.nextDouble() > 0.03) {
                continue;
            }
            double side = random.nextBoolean() ? 1 : -1;
            double px = room.cx + room.tx * (room.rx - 1.8) * side;
            double pz = room.cz + room.tz * (room.rx - 1.8) * side;
            int x = (int) Math.floor(px);
            int z = (int) Math.floor(pz);
            if (room.q(x, z) < 0.85) {
                pots.add(new int[] {x, room.f, z});
                inCavities++;
            }
        }
    }

    /**
     * A mark on the side of the first tube of an edge, {@code t} blocks from the node: its cell (the wall for a
     * chiselled mark, at eye height; else the edge of the tunnel on the floor row) and the way along the tunnel.
     */
    private static int[] side(Edge e, Node n, double t, int kind, boolean real) {
        for (Element el : e.elements) {
            if (el instanceof Tube tube && tube.length > t + 2 && tube.rows >= 2) {
                boolean forward = Math.abs(tube.ax - n.x - 0.5) + Math.abs(tube.az - n.z - 0.5) < 1.0;
                boolean backward = Math.abs(tube.bx - n.x - 0.5) + Math.abs(tube.bz - n.z - 0.5) < 1.0;
                if (!forward && !backward) {
                    continue;
                }
                if (kind != MARK_CHISEL && tube.half < 1.0) {
                    return null;
                }
                double ux = (tube.bx - tube.ax) / tube.length;
                double uz = (tube.bz - tube.az) / tube.length;
                double s = forward ? t / tube.length : 1 - t / tube.length;
                double x = tube.ax + s * (tube.bx - tube.ax);
                double z = tube.az + s * (tube.bz - tube.az);
                int f = (int) Math.round(tube.f0 + s * (tube.f1 - tube.f0));
                // To the right of the way, on the wall side.
                double nx = -uz;
                double nz = ux;
                double off = kind == MARK_CHISEL ? tube.half + 0.9 : tube.half - 0.3;
                int cx = (int) Math.floor(x + nx * off);
                int cz = (int) Math.floor(z + nz * off);
                int along = Math.abs(ux) >= Math.abs(uz) ? 0 : 1;
                int ax = along == 0 ? (ux >= 0 ? 1 : -1) : 0;
                int az = along == 1 ? (uz >= 0 ? 1 : -1) : 0;
                if (backward) {
                    ax = -ax;
                    az = -az;
                }
                return new int[] {cx, kind == MARK_CHISEL ? f - 1 : f, cz, kind, real ? 1 : 0, ax, az};
            }
        }
        return null;
    }

    private void neritantanHoles(SplittableRandom random) {
        // Cells taken by holes already dug (and their neighbours): two holes never meet.
        java.util.Set<Long> taken = new java.util.HashSet<>();
        for (Room room : rooms) {
            if (room.node.kind != Kind.CAVITY) {
                continue;
            }
            int wanted = 2 + random.nextInt(4);
            for (int tries = 0; tries < 24 && wanted > 0; tries++) {
                double angle = random.nextDouble() * Math.PI * 2;
                int dx = (int) Math.round(Math.cos(angle));
                int dz = dx != 0 ? 0 : (Math.sin(angle) > 0 ? 1 : -1);
                // Walk out from the centre to the first block of rock at the feet row.
                int x = (int) Math.floor(room.cx);
                int z = (int) Math.floor(room.cz);
                int f = room.f;
                int steps = 0;
                while (net(x, f, z) == Part.AIR && steps < 14) {
                    x += dx;
                    z += dz;
                    steps++;
                }
                if (steps == 0 || steps >= 14 || net(x, f, z) != Part.NONE) {
                    continue;
                }
                // Two blocks into the rock, and nothing dug round them beyond the mouth.
                boolean ok = net(x, f - 1, z) == Part.NONE;
                for (int s = 1; s < 4 && ok; s++) {
                    for (int side = -1; side <= 1 && ok; side++) {
                        for (int dd = -1; dd <= 1 && ok; dd++) {
                            int cx = x + dx * s + (dz != 0 ? side : 0);
                            int cz = z + dz * s + (dx != 0 ? side : 0);
                            ok = net(cx, f + dd, cz) == Part.NONE;
                        }
                    }
                }
                for (int s = 0; s < 4 && ok; s++) {
                    ok = !taken.contains(cell(x + dx * s, f, z + dz * s));
                    for (int dd = -1; dd <= 1 && ok; dd++) {
                        for (int side = -1; side <= 1 && ok; side++) {
                            ok = !caves.air(x + dx * s + (dz != 0 ? side : 0), f + dd, z + dz * s + (dx != 0 ? side : 0));
                        }
                    }
                }
                if (!ok) {
                    continue;
                }
                for (int s = 0; s < 2; s++) {
                    for (int ox = -1; ox <= 1; ox++) {
                        for (int oz = -1; oz <= 1; oz++) {
                            taken.add(cell(x + dx * s + ox, f, z + dz * s + oz));
                        }
                    }
                }
                holes.add(new int[] {x, f, z, dx, dz});
                wanted--;
            }
        }
    }

    // ---------------------------------------------------------------------------------------- lookup

    private static long cell(int x, int d, int z) {
        return ((long) (x & 0x3FFFFF) << 42) | ((long) (z & 0x3FFFFF) << 20) | (d & 0xFFFFF);
    }

    /** Side of the cells of the index: 8 blocks (shift 3). */
    private static final int CELL = 3;

    private static long key(int cx, int cy, int cz) {
        return ((long) (cx & 0x1FFFFF) << 42) | ((long) (cz & 0x1FFFFF) << 21) | (cy & 0x1FFFFF);
    }

    private void index() {
        Map<Long, List<Integer>> cells = new HashMap<>();
        for (int id = 0; id < all.length; id++) {
            Element e = all[id];
            for (int cx = e.x0 >> CELL; cx <= e.x1 >> CELL; cx++) {
                for (int cz = e.z0 >> CELL; cz <= e.z1 >> CELL; cz++) {
                    for (int cy = e.dLo >> CELL; cy <= e.dHi >> CELL; cy++) {
                        cells.computeIfAbsent(key(cx, cy, cz), k -> new ArrayList<>()).add(id);
                    }
                }
            }
        }
        for (Map.Entry<Long, List<Integer>> entry : cells.entrySet()) {
            index.put(entry.getKey(), entry.getValue().stream().mapToInt(Integer::intValue).toArray());
        }
        int size = Integer.highestOneBit(Math.max(16, index.size() * 2)) * 2;
        cellKeys = new long[size];
        cellIds = new int[size][];
        cellMask = size - 1;
        java.util.Arrays.fill(cellKeys, Long.MIN_VALUE);
        for (Map.Entry<Long, int[]> entry : index.entrySet()) {
            int slot = slot(entry.getKey());
            while (cellKeys[slot] != Long.MIN_VALUE) {
                slot = (slot + 1) & cellMask;
            }
            cellKeys[slot] = entry.getKey();
            cellIds[slot] = entry.getValue();
        }
        index.clear();
    }

    private int slot(long key) {
        return (int) ((key * 0x9E3779B97F4A7C15L) >>> 40) & cellMask;
    }

    private int[] cell(long key) {
        int slot = slot(key);
        while (true) {
            long k = cellKeys[slot];
            if (k == key) {
                return cellIds[slot];
            }
            if (k == Long.MIN_VALUE) {
                return null;
            }
            slot = (slot + 1) & cellMask;
        }
    }

    /** What the network puts at block (x, d, z). */
    public Part at(int x, int d, int z) {
        return net(x, d, z);
    }

    /** What the plan puts at block (x, d, z) of the plan. */
    Part net(int x, int d, int z) {
        int[] ids = cell(key(x >> CELL, d >> CELL, z >> CELL));
        Part best = Part.NONE;
        if (ids != null) {
            for (int id : ids) {
                Element e = all[id];
                if (!e.contains(x, d, z)) {
                    continue;
                }
                Part part = e.part(x, d, z);
                if (part.priority > best.priority) {
                    best = part;
                }
            }
        }
        return best;
    }

    /** Whether anything of the network may be in the box (inclusive, block coordinates). */
    public boolean mayTouch(int x0, int z0, int x1, int z1, int d0, int d1) {
        if (d1 < TOP - 8 || d0 > BOTTOM + 8) {
            return false;
        }
        if (caves.mayCarve(x0, z0, x1, z1, d0, d1)) {
            return true;
        }
        for (int cx = x0 >> CELL; cx <= x1 >> CELL; cx++) {
            for (int cz = z0 >> CELL; cz <= z1 >> CELL; cz++) {
                for (int cy = d0 >> CELL; cy <= d1 >> CELL; cy++) {
                    int[] ids = cell(key(cx, cy, cz));
                    if (ids == null) {
                        continue;
                    }
                    for (int id : ids) {
                        Element e = all[id];
                        if (e.x0 <= x1 && e.x1 >= x0 && e.z0 <= z1 && e.z1 >= z0 && e.dLo <= d1 && e.dHi >= d0) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    /** Whether a natural cave digs the block (where the network itself puts nothing). */
    public boolean caveAir(int x, int d, int z) {
        // Never right under the air of the network: a way always keeps the block it walks on.
        return caves.air(x, d, z) && !at(x, d - 1, z).open();
    }

    /** The room holding the block (carved air of a cavity, hall or refuge), or null. */
    public Room roomAt(int x, int d, int z) {
        return roomNet(x, d, z);
    }

    private Room roomNet(int x, int d, int z) {
        int[] ids = cell(key(x >> CELL, d >> CELL, z >> CELL));
        if (ids == null) {
            return null;
        }
        for (int id : ids) {
            if (all[id] instanceof Room room && room.contains(x, d, z) && room.q(x, z) <= 1.0 && d <= room.f + 1) {
                return room;
            }
        }
        return null;
    }

    /** Whether the block lies in a refuge (a camp: the bed holds the spawn point). */
    public boolean inRefuge(int x, int d, int z) {
        Room room = roomNet(x, d, z);
        return room != null && room.node.kind == Kind.REFUGE && d >= room.f - room.height - 1;
    }

    /** Whether the block is in a crevasse (its open shaft, not a shelf). */
    public boolean inCrevasse(int x, int d, int z) {
        int[] ids = cell(key(x >> CELL, d >> CELL, z >> CELL));
        if (ids == null) {
            return false;
        }
        for (int id : ids) {
            if (all[id] instanceof Crevasse c && c.contains(x, d, z) && c.part(x, d, z) == Part.AIR) {
                return true;
            }
        }
        return false;
    }

    /** Furniture of a refuge: {x, d, z, kind, dx, dz} (dx, dz: the way a bed runs from foot to head). */
    public static final int BED_FOOT = 0;
    public static final int BED_HEAD = 1;
    public static final int CHEST = 2;
    public static final int LANTERN = 3;
    public static final int WORKBENCH = 4;
    public static final int CAMPFIRE = 5;

    private List<int[]> furniture;

    /** The furniture of every refuge (a bed holds the spawn point, a chest, a lantern, a workbench, a campfire). */
    public synchronized List<int[]> furniture() {
        if (furniture != null) {
            return furniture;
        }
        List<int[]> list = new ArrayList<>();
        for (Room room : rooms) {
            if (room.node.kind != Kind.REFUGE) {
                continue;
            }
            // Along the main axis of the room (rounded to a block axis) and across it.
            int ux = Math.abs(room.tx) >= Math.abs(room.tz) ? (room.tx >= 0 ? 1 : -1) : 0;
            int uz = ux == 0 ? (room.tz >= 0 ? 1 : -1) : 0;
            int vx = -uz;
            int vz = ux;
            int cx = (int) Math.floor(room.cx);
            int cz = (int) Math.floor(room.cz);
            int f = room.f;
            // The bed where it fits, nearest the middle of the room, head and foot along one axis.
            int[] bed = null;
            search:
            for (int ring = 2; ring <= 6; ring++) {
                for (int du = -ring; du <= ring; du++) {
                    for (int dv = -ring; dv <= ring; dv++) {
                        if (Math.max(Math.abs(du), Math.abs(dv)) != ring) {
                            continue;
                        }
                        for (int axis = 0; axis < 2; axis++) {
                            int ax2 = axis == 0 ? ux : vx;
                            int az2 = axis == 0 ? uz : vz;
                            int fx = cx + du * ux + dv * vx;
                            int fz = cz + du * uz + dv * vz;
                            int hx = fx + ax2;
                            int hz = fz + az2;
                            if (net(fx, f, fz) == Part.AIR && net(hx, f, hz) == Part.AIR && net(fx, f - 1, fz).open() && net(hx, f - 1, hz).open()
                                    && net(fx, f + 1, fz).solid() && net(hx, f + 1, hz).solid() && !caves.air(fx, f + 1, fz) && !caves.air(hx, f + 1, hz)) {
                                bed = new int[] {fx, fz, hx, hz, ax2, az2};
                                break search;
                            }
                        }
                    }
                }
            }
            if (bed != null) {
                list.add(new int[] {bed[0], f, bed[1], BED_FOOT, bed[4], bed[5]});
                list.add(new int[] {bed[2], f, bed[3], BED_HEAD, bed[4], bed[5]});
            }
            int[][] wanted = {
                    {cx + 3 * ux - 2 * vx, cz + 3 * uz - 2 * vz, CHEST},
                    {cx - 3 * ux + 2 * vx, cz - 3 * uz + 2 * vz, WORKBENCH},
                    {cx - 3 * ux - 2 * vx, cz - 3 * uz - 2 * vz, LANTERN},
                    {cx - 2 * ux, cz - 2 * uz, CAMPFIRE}};
            for (int[] w : wanted) {
                boolean used = false;
                for (int[] done : list) {
                    used |= done[0] == w[0] && done[1] == f && done[2] == w[1];
                }
                if (!used && net(w[0], f, w[1]) == Part.AIR && net(w[0], f - 1, w[1]).open() && net(w[0], f + 1, w[1]).solid()) {
                    list.add(new int[] {w[0], f, w[1], w[2], ux, uz});
                }
            }
        }
        furniture = List.copyOf(world(list, false));
        return furniture;
    }

    /** Whether the room holding (x, d, z) is a cavity of the neritantans, a hall or a refuge (null: none). */
    public Kind roomKind(int x, int d, int z) {
        Room room = roomAt(x, d, z);
        return room == null ? null : room.node.kind;
    }

    /** Whether the hall holding (x, d, z) is one of the few lit by glowing lichen. */
    public boolean litHall(int x, int d, int z) {
        Room room = roomAt(x, d, z);
        return room != null && room.node.kind == Kind.HALL && room.node.id % 3 == 0;
    }

    /** Whether (x, d, z) lies within 2.5 blocks of the rim of a cavity (where the neritantans leave their droppings). */
    public boolean nearCavityRim(int x, int d, int z) {
        Room room = roomNet(x, d, z);
        return room != null && room.node.kind == Kind.CAVITY && room.q(x, z) > 0.55;
    }

    public List<Node> nodes() {
        return nodes;
    }

    /** The pots {x, d, z} in the world (standing on the floor of a way). */
    public synchronized List<int[]> pots() {
        if (worldPots == null) {
            worldPots = world(pots, true);
        }
        return worldPots;
    }

    /** The explorers' marks {x, d, z, kind, real, ax, az} in the world. */
    public synchronized List<int[]> marks() {
        if (worldMarks == null) {
            List<int[]> list = new ArrayList<>();
            for (int[] m : world(marks, false)) {
                boolean ok = m[3] == MARK_CHISEL ? at(m[0], m[1], m[2]).solid()
                        : at(m[0], m[1], m[2]) == Part.AIR && at(m[0], m[1] + 1, m[2]).solid();
                if (ok) {
                    list.add(m);
                }
            }
            worldMarks = List.copyOf(list);
        }
        return worldMarks;
    }

    public List<int[]> windows() {
        return world(windows, false);
    }

    /** The neritantan holes in the world. */
    public synchronized List<int[]> holes() {
        if (worldHoles == null) {
            worldHoles = world(holes, false);
        }
        return worldHoles;
    }

    private List<int[]> worldPots;
    private List<int[]> worldMarks;
    private List<int[]> worldHoles;

    /**
     * Blocks of the plan moved into the world (the rest of each entry kept); with {@code standing}, only those that
     * still stand in the air of a way on its floor.
     */
    private List<int[]> world(List<int[]> list, boolean standing) {
        List<int[]> out = new ArrayList<>(list.size());
        for (int[] e : list) {
            int[] copy = e.clone();
            if (!standing || at(e[0], e[1], e[2]) == Part.AIR && at(e[0], e[1] + 1, e[2]).solid()) {
                out.add(copy);
            }
        }
        return out;
    }

    /** Centres {x, d, z} of the nests of the madokajacks (the top of their moss). */
    public List<int[]> nests() {
        List<int[]> list = new ArrayList<>();
        for (Cup cup : cups) {
            list.add(new int[] {(int) Math.floor(cup.cx), cup.fill - 1, (int) Math.floor(cup.cz)});
        }
        return world(list, false);
    }

    /** The air blocks just above the moss of every nest {x, d, z} (for eggs, bones and dry grass). */
    public List<int[]> nestTops() {
        List<int[]> list = new ArrayList<>();
        for (Cup cup : cups) {
            for (int x = cup.x0; x <= cup.x1; x++) {
                for (int z = cup.z0; z <= cup.z1; z++) {
                    if (cup.part(x, cup.fill, z) == Part.NEST_FILL && cup.part(x, cup.fill - 1, z) == Part.NONE) {
                        list.add(new int[] {x, cup.fill - 1, z});
                    }
                }
            }
        }
        List<int[]> tops = new ArrayList<>();
        for (int[] t : world(list, false)) {
            if (at(t[0], t[1], t[2]) == Part.NONE && at(t[0], t[1] + 1, t[2]) == Part.NEST_FILL) {
                tops.add(t);
            }
        }
        return tops;
    }

    /** Rooms of one kind, as {x, d, z} of their centre on the floor. */
    public List<int[]> rooms(Kind kind) {
        List<int[]> list = new ArrayList<>();
        for (Room room : rooms) {
            if (room.node.kind == kind) {
                list.add(new int[] {(int) Math.floor(room.cx), room.f, (int) Math.floor(room.cz)});
            }
        }
        return world(list, false);
    }

    /** Crevasses as {x, d, z} of the start of their shelf. */
    public List<int[]> crevasseTops() {
        List<int[]> list = new ArrayList<>();
        for (Crevasse c : crevasses) {
            double[] s = c.cell(0);
            list.add(new int[] {(int) Math.floor(s[0]), c.top, (int) Math.floor(s[1])});
        }
        return world(list, false);
    }

    /** The entries {x, d, z} of the network (the merge points J3). */
    public List<int[]> entries() {
        List<int[]> list = new ArrayList<>();
        for (Node n : entries) {
            list.add(new int[] {n.x, n.d, n.z});
        }
        return world(list, false);
    }

    /** Shortest walking time through the layer, in seconds. */
    public double shortest() {
        return shortest;
    }

    public double shipAngle() {
        return shipA;
    }

    /**
     * For a guide: where to go next from (x, d, z) to get down: the node nearest the point (within 24 blocks and
     * 12 rows), then the neighbour on the quickest way to the bottom; null if lost.
     */
    public int[] nextDown(int x, int d, int z) {
        Node here = null;
        double best = 24.0 * 24.0;
        for (Node n : nodesNear(x, d, z)) {
            double gap = (n.x - x) * (n.x - x) + (n.z - z) * (n.z - z) + 4.0 * (n.d - d) * (n.d - d);
            if (gap < best) {
                best = gap;
                here = n;
            }
        }
        if (here == null) {
            return null;
        }
        Node next = null;
        double nextT = here.toBottom;
        for (Edge e : here.edges) {
            Node m = e.other(here);
            if (e.walkableFrom(here) && m.toBottom + e.seconds <= nextT + 1e-6 && m.toBottom < here.toBottom) {
                nextT = m.toBottom + e.seconds;
                next = m;
            }
        }
        // Close to the node: head for the next one; else for this one first.
        Node target = next != null && best < 9.0 ? next : here;
        return new int[] {target.x, target.d, target.z};
    }

    private Map<Long, List<Node>> nodeCells;

    private synchronized List<Node> nodesNear(int x, int d, int z) {
        if (nodeCells == null) {
            Map<Long, List<Node>> cells = new HashMap<>();
            for (Node n : nodes) {
                cells.computeIfAbsent(key(n.x >> 5, n.d >> 5, n.z >> 5), k -> new ArrayList<>()).add(n);
            }
            nodeCells = cells;
        }
        List<Node> list = new ArrayList<>();
        for (int cx = (x >> 5) - 1; cx <= (x >> 5) + 1; cx++) {
            for (int cz = (z >> 5) - 1; cz <= (z >> 5) + 1; cz++) {
                for (int cy = (d >> 5) - 1; cy <= (d >> 5) + 1; cy++) {
                    List<Node> cell = nodeCells.get(key(cx, cy, cz));
                    if (cell != null) {
                        list.addAll(cell);
                    }
                }
            }
        }
        return list;
    }
}
