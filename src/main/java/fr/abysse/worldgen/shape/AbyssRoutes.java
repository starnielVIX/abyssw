package fr.abysse.worldgen.shape;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntToDoubleFunction;

/**
 * The routes of the Abyss: {@link #COUNT} trails that start on the island and merge going down,
 * laid out once per world by {@link RoutePlanner} as a list of pieces (paths, ladders, rooms,
 * platforms, mushroom caps, labyrinths), and looked up block by block through a spatial index.
 *
 * <p>Everything is a pure function of the seed, the centre and the void radius, like the rest of
 * the shape, so routes are identical on both sides of every seam.
 */
public final class AbyssRoutes {
    public static final int COUNT = RoutePlanner.TRAILHEADS;
    /** Depth of the feet at the trailheads (above sea level, in the island). */
    public static final int START_DEPTH = -24;
    /** Depth of the feet at the end of the routes: just above the bottom floor. */
    public static final int END_DEPTH = AbyssShape.FLOOR_TOP - 1;
    /** Margin of the index around each piece, for {@link #near}. */
    private static final int NEAR = 4;

    private final Frame frame;
    private final RoutePlanner planner;
    private final RoutePiece[] pieces;
    /** 16×16×16 cell → ids of the pieces whose padded box meets it. */
    private final Map<Long, int[]> index = new HashMap<>();

    public AbyssRoutes(long abyssSeed, AbyssLocation location, IntToDoubleFunction voidRadius) {
        long seed = AbyssNoise.mix(abyssSeed ^ 0x726F75746573L);
        double theta0 = AbyssNoise.unit(AbyssNoise.mix(seed + 1)) * Math.PI * 2.0 - Math.PI;
        this.frame = new Frame(location.centerX(), location.centerZ(), theta0);
        this.planner = new RoutePlanner(seed, frame, voidRadius);
        planner.plan();
        this.pieces = planner.pieces.toArray(new RoutePiece[0]);
        Map<Long, List<Integer>> cells = new HashMap<>();
        for (int id = 0; id < pieces.length; id++) {
            RoutePiece piece = pieces[id];
            for (int cx = (piece.x0 - NEAR) >> 4; cx <= (piece.x1 + NEAR) >> 4; cx++) {
                for (int cz = (piece.z0 - NEAR) >> 4; cz <= (piece.z1 + NEAR) >> 4; cz++) {
                    for (int cy = (piece.dLo - NEAR) >> 4; cy <= (piece.dHi + NEAR) >> 4; cy++) {
                        cells.computeIfAbsent(key(cx, cy, cz), k -> new ArrayList<>()).add(id);
                    }
                }
            }
        }
        for (Map.Entry<Long, List<Integer>> entry : cells.entrySet()) {
            index.put(entry.getKey(), entry.getValue().stream().mapToInt(Integer::intValue).toArray());
        }
    }

    private static long key(int cx, int cy, int cz) {
        return ((long) (cx & 0x1FFFFF) << 42) | ((long) (cz & 0x1FFFFF) << 21) | (cy & 0x1FFFFF);
    }

    private int[] cell(int x, int d, int z) {
        return index.get(key(x >> 4, d >> 4, z >> 4));
    }

    /** What the routes force at block (x, d, z); {@code r} is the distance of its centre from the centre. */
    public RoutePart at(int x, int d, int z, double r) {
        int[] ids = cell(x, d, z);
        if (ids == null) {
            return RoutePart.NONE;
        }
        RoutePart best = RoutePart.NONE;
        double a = Double.NaN;
        for (int id : ids) {
            RoutePiece piece = pieces[id];
            if (!piece.containsWorld(x, d, z)) {
                continue;
            }
            if (Double.isNaN(a)) {
                a = frame.angle(x, z);
            }
            RoutePart part = piece.part(x, d, z, r, a);
            if (part.priority() > best.priority()) {
                best = part;
            }
        }
        return best;
    }

    /** Whether a route piece is within a few blocks of the block (fluids are sealed there). */
    public boolean near(int x, int d, int z) {
        int[] ids = cell(x, d, z);
        if (ids == null) {
            return false;
        }
        for (int id : ids) {
            RoutePiece p = pieces[id];
            if (x >= p.x0 - NEAR && x <= p.x1 + NEAR && z >= p.z0 - NEAR && z <= p.z1 + NEAR && d >= p.dLo - NEAR && d <= p.dHi + NEAR) {
                return true;
            }
        }
        return false;
    }

    /** Conservative test: whether any route piece may change a block of the box (inclusive bounds). */
    public boolean mayTouch(int x0, int z0, int x1, int z1, int d0, int d1) {
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                for (int cy = d0 >> 4; cy <= d1 >> 4; cy++) {
                    int[] ids = index.get(key(cx, cy, cz));
                    if (ids == null) {
                        continue;
                    }
                    for (int id : ids) {
                        RoutePiece p = pieces[id];
                        if (p.x0 <= x1 && p.x1 >= x0 && p.z0 <= z1 && p.z1 >= z0 && p.dLo <= d1 && p.dHi >= d0) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    /** Whether the block lies in the room of a camp. */
    public boolean inCamp(int x, int d, int z) {
        int[] ids = cell(x, d, z);
        if (ids == null) {
            return false;
        }
        for (int id : ids) {
            RoutePiece piece = pieces[id];
            if (piece.camp() && piece.containsWorld(x, d, z)) {
                RoutePart part = piece.part(x, d, z, frame.radius(x, z), frame.angle(x, z));
                if (part == RoutePart.AIR || part == RoutePart.LANTERN || part == RoutePart.WORKBENCH) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Smallest angular distance between {@code angle} (absolute, atan2 convention) and any route
     * piece between depths d0 and d1.
     */
    public double clearance(double angle, int d0, int d1) {
        double a = RoutePiece.wrap(angle - frame.theta0());
        double best = Math.PI;
        for (RoutePiece piece : pieces) {
            if (piece.dHi < d0 || piece.dLo > d1) {
                continue;
            }
            double distance;
            if (a >= piece.aLo && a <= piece.aHi) {
                return 0.0;
            }
            distance = Math.min(Math.abs(RoutePiece.wrap(a - piece.aLo)), Math.abs(RoutePiece.wrap(a - piece.aHi)));
            best = Math.min(best, distance);
        }
        return best;
    }

    // ---------------------------------------------------------------- points of the routes

    /** Number of points recorded along a route (trailhead {@code route}, 0-based, to the bottom). */
    public List<int[]> points(int route) {
        List<int[]> result = new ArrayList<>();
        for (int chain : planner.routeChains[route]) {
            for (RoutePlanner.Node node : planner.chains.get(chain).nodes) {
                result.add(new int[] {frame.blockX(node.a(), node.r()), node.d(), frame.blockZ(node.a(), node.r())});
            }
        }
        return result;
    }

    /**
     * Block where the feet stand on route {@code route} (0-based) at the recorded point closest to
     * {@code depth}, and the direction to walk on: {x, d, z, yaw in degrees}.
     */
    public int[] pointNear(int route, int depth) {
        List<int[]> list = points(route);
        int best = 0;
        for (int i = 1; i < list.size(); i++) {
            if (Math.abs(list.get(i)[1] - depth) < Math.abs(list.get(best)[1] - depth)) {
                best = i;
            }
        }
        int[] point = list.get(best);
        int[] next = best + 1 < list.size() ? list.get(best + 1) : point;
        int yaw = (int) Math.round(Math.toDegrees(Math.atan2(-(next[0] - point[0]), next[2] - point[2])));
        return new int[] {point[0], point[1], point[2], yaw};
    }

    /** Planner output, for tests. */
    RoutePlanner planner() {
        return planner;
    }

    Frame frame() {
        return frame;
    }

    RoutePiece[] pieces() {
        return pieces;
    }
}
