package fr.abysse.worldgen.shape;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntToDoubleFunction;

/**
 * The routes of the Abyss: {@link #COUNT} trails that start on the island and merge going down,
 * laid out once per world by {@link RoutePlanner} as a list of pieces (paths, ladders, rooms,
 * platforms, mushroom caps; the cave network of layer 3 is its own FaultNetwork), and looked up block by block through a spatial index.
 *
 * <p>Everything is a pure function of the seed, the centre and the void radius, like the rest of
 * the shape, so routes are identical on both sides of every seam.
 */
public final class AbyssRoutes {
    public static final int COUNT = RoutePlanner.TRAILHEADS;
    /** Depth of the feet at the trailheads, 11 blocks under the rim of the plateau (a ramp leads down to them). */
    public static final int START_DEPTH = -24;
    /** Depth of the feet at the end of the routes: just above the bottom floor. */
    public static final int END_DEPTH = AbyssShape.FLOOR_TOP - 1;
    /** Margin of the index around each piece, for {@link #near}. */
    private static final int NEAR = 4;
    /** Radius of a weak-field spot on a route. */
    public static final int WEAK_RADIUS = 8;

    private final long seed;
    /** Weak-field spots on the routes {x, d, z}, sorted by depth. */
    private final int[][] weakSpots;

    private final Frame frame;
    private final IdoFront front;
    private final AbyssCity city;
    private final RoutePlanner planner;
    private final RoutePiece[] pieces;
    /** 16×16×16 cell → ids of the pieces whose padded box meets it. */
    private final Map<Long, int[]> index = new HashMap<>();

    private final EdgeTerrain edge;
    private final FunnelTerrain funnel;
    private final EdgeRoutes edgeRoutes;
    /** Ways down the plateaus of layer 2, from J2 to the rim of the neck. */
    private final EdgeRoutes plateauRoutes;
    /** Ways down the rings of ledges at the bottom of layer 2, from the end of the lower chains to J3. */
    private final EdgeRoutes wallRoutes;
    private final EdgeDecor edgeDecor;
    private final FunnelDecor funnelDecor;
    /** Layer 3: the network of caves in the wall of the Great Fault. */
    private final FaultNetwork fault;

    public AbyssRoutes(long abyssSeed, AbyssLocation location, IntToDoubleFunction voidRadius, double scale, EdgeTerrain.Rim rim) {
        long seed = AbyssNoise.mix(abyssSeed ^ 0x726F75746573L);
        this.seed = seed;
        double theta0 = AbyssNoise.unit(AbyssNoise.mix(seed + 1)) * Math.PI * 2.0 - Math.PI;
        this.frame = new Frame(location.centerX(), location.centerZ(), theta0);
        this.front = new IdoFront(frame, voidRadius);
        this.city = new AbyssCity(seed, frame, voidRadius, front);
        this.edge = new EdgeTerrain(abyssSeed, frame, scale, rim);
        this.funnel = new FunnelTerrain(abyssSeed, frame, scale, rim);
        this.planner = new RoutePlanner(seed, frame, voidRadius);
        planner.plan();
        this.fault = new FaultNetwork(abyssSeed, frame, voidRadius, rim, planner.j3, planner.j4);
        planner.layOut(fault);
        this.edgeRoutes = new EdgeRoutes(seed, edge, frame, planner.trailheads, planner.j2);
        SeekersCamp camp = new SeekersCamp(abyssSeed, funnel);
        InvertedForest inverted = new InvertedForest(abyssSeed, funnel, camp);
        int[][] landings = new int[EdgeRoutes.MAINS][];
        for (int k = 0; k < EdgeRoutes.MAINS && k < inverted.chains().size(); k++) {
            List<InvertedForest.Node> chain = inverted.chains().get(k);
            if (!chain.isEmpty()) {
                landings[k] = new int[] {chain.get(0).x(), chain.get(0).d(), chain.get(0).z()};
            }
        }
        this.plateauRoutes = new EdgeRoutes(seed, Terraces.funnel(edge, funnel), frame, planner.j2, PLATEAU_SECONDS, funnel, landings, null);
        RoutePlanner.Node[] ledges = new RoutePlanner.Node[EdgeRoutes.MAINS];
        int[] tops = funnel.stepTops();
        for (int k = 0; k < EdgeRoutes.MAINS; k++) {
            int[] at = inverted.ledge(k);
            ledges[k] = at != null
                    ? new RoutePlanner.Node(frame.angle(at[0], at[2]), frame.radius(at[0], at[2]), at[1], RoutePlanner.Type.LEDGE)
                    : new RoutePlanner.Node(InvertedForest.quarter(k), funnel.ledgeRadius(5) + 6, tops[5] - 1, RoutePlanner.Type.LEDGE);
        }
        this.wallRoutes = new EdgeRoutes(seed + 1, Terraces.rings(funnel), frame, ledges, WALL_SECONDS, funnel, null, planner.j3);
        List<RoutePiece> all = new ArrayList<>(planner.pieces);
        all.addAll(edgeRoutes.pieces);
        all.addAll(plateauRoutes.pieces);
        all.addAll(wallRoutes.pieces);
        this.pieces = all.toArray(new RoutePiece[0]);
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
        this.weakSpots = weakSpots(seed);
        List<List<double[]>> ways = new ArrayList<>();
        for (List<EdgeRoutes.Step> main : edgeRoutes.mains) {
            ways.add(main.stream().map(step -> new double[] {step.a(), step.r(), step.d()}).toList());
        }
        this.edgeDecor = new EdgeDecor(abyssSeed, edge, this::touches, ways);
        this.funnelDecor = new FunnelDecor(abyssSeed, funnel, this::touches, camp, inverted);
    }

    /**
     * Weak-field spots: rare places along the walls where the curse does not act. One every
     * 600–1200 m of descent on each chain, on a stretch of the route against the wall (never in
     * the cave network of layer 3, on a ladder or inside a hollow stem).
     */
    private int[][] weakSpots(long seed) {
        List<int[]> spots = new ArrayList<>();
        for (RoutePlanner.Chain chain : planner.chains) {
            long hash = AbyssNoise.mix(seed + 31L * chain.id);
            int next = chain.nodes.get(0).d() + 300 + (int) Math.floorMod(hash, 500L);
            for (RoutePlanner.Node node : chain.nodes) {
                RoutePlanner.Type type = node.type();
                if (node.d() < next || type == RoutePlanner.Type.LADDER || type == RoutePlanner.Type.HOLLOW_STEM || type == RoutePlanner.Type.CAMP) {
                    continue;
                }
                spots.add(new int[] {frame.blockX(node.a(), node.r()), node.d(), frame.blockZ(node.a(), node.r())});
                hash = AbyssNoise.mix(hash);
                next = node.d() + 600 + (int) Math.floorMod(hash, 600L);
            }
        }
        spots.sort((p, q) -> Integer.compare(p[1], q[1]));
        return spots.toArray(new int[0][]);
    }

    /** Weak-field spots {x, d, z} (for commands and tests). */
    public List<int[]> weakSpots() {
        return List.of(weakSpots);
    }

    /**
     * Whether the curse is held back at this block: within {@link #WEAK_RADIUS} of a weak-field
     * spot, or inside one camp out of three (the shelters).
     */
    public boolean weakField(int x, int d, int z) {
        int lo = 0;
        int hi = weakSpots.length;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (weakSpots[mid][1] < d - WEAK_RADIUS) {
                lo = mid + 1;
            } else {
                hi = mid;
            }
        }
        for (int i = lo; i < weakSpots.length && weakSpots[i][1] <= d + WEAK_RADIUS; i++) {
            int[] spot = weakSpots[i];
            long dx = x - spot[0];
            long dd = d - spot[1];
            long dz = z - spot[2];
            if (dx * dx + dd * dd + dz * dz <= (long) WEAK_RADIUS * WEAK_RADIUS) {
                return true;
            }
        }
        int camp = campId(x, d, z);
        return camp >= 0 && Math.floorMod(AbyssNoise.mix(seed + 7919L * camp), 3L) == 0;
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

    /**
     * Dressing of the routes at block (x, d, z) (see {@link RouteDress}); {@code r} is the
     * distance of its centre from the centre. The caller checks the dressing's target.
     */
    public RouteDress dressAt(int x, int d, int z, double r) {
        int[] ids = cell(x, d, z);
        if (ids == null) {
            return RouteDress.NONE;
        }
        double a = Double.NaN;
        for (int id : ids) {
            RoutePiece piece = pieces[id];
            if (!piece.containsWorld(x, d, z) && !piece.containsWorld(x, d - 1, z)) {
                continue;
            }
            if (Double.isNaN(a)) {
                a = frame.angle(x, z);
            }
            RouteDress dress = piece.dress(x, d, z, r, a, frame);
            if (dress == RouteDress.HOT_WATER && !heldOnFourSides(x, d, z)) {
                // Another passage cuts into the cap beside the basin: the water would pour out, keep the cap.
                return RouteDress.NONE;
            }
            if (dress != RouteDress.NONE) {
                return dress;
            }
        }
        return RouteDress.NONE;
    }

    private boolean heldOnFourSides(int x, int d, int z) {
        int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] side : sides) {
            int nx = x + side[0];
            int nz = z + side[1];
            RoutePart part = at(nx, d, nz, frame.radius(nx, nz));
            if (part != RoutePart.CAP && part != RoutePart.FLOOR && part != RoutePart.STEM) {
                return false;
            }
        }
        return true;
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

    /**
     * Like {@link #mayTouch} but exact, for the decor plan: whether a piece puts anything at a block of the box where
     * the decor has something near.
     */
    boolean touches(int x0, int z0, int x1, int z1, int d0, int d1, EdgeDecor.Near near) {
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                for (int cy = d0 >> 4; cy <= d1 >> 4; cy++) {
                    int[] ids = index.get(key(cx, cy, cz));
                    if (ids == null) {
                        continue;
                    }
                    for (int id : ids) {
                        RoutePiece p = pieces[id];
                        if (p.x0 <= x1 && p.x1 >= x0 && p.z0 <= z1 && p.z1 >= z0 && p.dLo <= d1 && p.dHi >= d0
                                && occupies(p, x0, z0, x1, z1, d0, d1, near)) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    /** Whether the piece puts anything (more than "leave as is") at a block of the box that the decor is near. */
    private boolean occupies(RoutePiece p, int x0, int z0, int x1, int z1, int d0, int d1, EdgeDecor.Near near) {
        int ax = Math.max(x0, p.x0);
        int bx = Math.min(x1, p.x1);
        int az = Math.max(z0, p.z0);
        int bz = Math.min(z1, p.z1);
        int ad = Math.max(d0, p.dLo);
        int bd = Math.min(d1, p.dHi);
        for (int x = ax; x <= bx; x++) {
            for (int z = az; z <= bz; z++) {
                double r = frame.radius(x, z);
                double a = frame.angle(x, z);
                for (int d = ad; d <= bd; d++) {
                    RoutePart part = p.part(x, d, z, r, a);
                    if (part != RoutePart.NONE && part != RoutePart.CLEAR && near.test(x, d, z)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Whether the block lies in the room of a camp, or in a bivouac of the layer 1 decor. */
    public boolean inCamp(int x, int d, int z) {
        return campId(x, d, z) >= 0 || (edgeDecor != null && edgeDecor.inBivouac(x, d, z))
                || (d >= FaultNetwork.TOP && d <= FaultNetwork.BOTTOM && fault.inRefuge(x, d, z))
                || (funnelDecor != null && funnelDecor.camp().contains(x, d, z));
    }

    /** Id of the camp piece whose room holds the block, or -1. */
    private int campId(int x, int d, int z) {
        int[] ids = cell(x, d, z);
        if (ids == null) {
            return -1;
        }
        for (int id : ids) {
            RoutePiece piece = pieces[id];
            if (piece.camp() && piece.containsWorld(x, d, z)) {
                RoutePart part = piece.part(x, d, z, frame.radius(x, z), frame.angle(x, z));
                if (part == RoutePart.AIR || part == RoutePart.LANTERN || part == RoutePart.WORKBENCH) {
                    return id;
                }
            }
        }
        return -1;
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
        RoutePlanner.Node head = planner.trailheads[route];
        result.add(new int[] {frame.blockX(head.a(), head.r()), head.d(), frame.blockZ(head.a(), head.r())});
        List<EdgeRoutes.Step> layer1 = new ArrayList<>(edgeRoutes.entries.get(route).subList(1, edgeRoutes.entries.get(route).size()));
        layer1.addAll(edgeRoutes.mains.get(route / 2));
        for (EdgeRoutes.Step step : layer1) {
            result.add(new int[] {frame.blockX(step.a(), step.r()), step.d(), frame.blockZ(step.a(), step.r())});
        }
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

    /** Walking time steered for down the plateaus of layer 2, from J2 to the rim of the neck. */
    static final double PLATEAU_SECONDS = 2100.0;

    /** Walking time steered for down the rings of ledges, from the lower chains to J3. */
    static final double WALL_SECONDS = 600.0;

    /** Ways down the rings of ledges at the bottom of layer 2. */
    EdgeRoutes wallRoutes() {
        return wallRoutes;
    }

    /** Ways of the plateaus of layer 2. */
    EdgeRoutes plateauRoutes() {
        return plateauRoutes;
    }

    /** Ways of layer 1 (planned over the terraces before the decor). */
    EdgeRoutes edgeRoutes() {
        return edgeRoutes;
    }

    /** What a sign of layer 1 at this block says: {main way, other way or -1}, or null if none stands there. */
    public int[] marker(int x, int d, int z) {
        int[] ids = cell(x, d, z);
        if (ids == null) {
            return null;
        }
        for (int id : ids) {
            if (pieces[id] instanceof MarkerPiece marker && marker.x == x && marker.d == d && marker.z == z) {
                return new int[] {marker.route, marker.info};
            }
        }
        return null;
    }

    /** Points of interest of layer 1 for commands: {x, d, z} of the camps, limit signs, ropes, galleries. */
    public List<int[]> layer1Camps() {
        return List.copyOf(edgeRoutes.camps);
    }

    public List<int[]> layer1Limits() {
        return List.copyOf(edgeRoutes.limits);
    }

    /** Ways down of layer 1 {x, top, z, bottom, means ordinal (0 path, 1 ladder, 2 rope, 3 stairs, 4 cave), main way or -1}. */
    public List<int[]> layer1Descents() {
        List<int[]> list = new ArrayList<>();
        for (EdgeRoutes.Descent descent : edgeRoutes.descents) {
            list.add(new int[] {descent.x(), descent.top(), descent.z(), descent.bottom(), descent.means().ordinal(), descent.route()});
        }
        return list;
    }

    /** Decor of layer 1 (waterfalls, stumps, trunks, pillars, ruins, camps, caves), planned after the routes. */
    public EdgeDecor edgeDecor() {
        return edgeDecor;
    }

    /** The decor of layer 2: giant leaves, jungle, brooks, the rim of the hole. */
    /** The cave network of layer 3. */
    public FaultNetwork fault() {
        return fault;
    }

    public FunnelDecor funnelDecor() {
        return funnelDecor;
    }

    /** The funnel forest and the inverted forest of layer 2. */
    public FunnelTerrain funnel() {
        return funnel;
    }

    public EdgeTerrain edge() {
        return edge;
    }

    /** The Ido Front, its walkways and the elevator shaft. */
    public IdoFront front() {
        return front;
    }

    /** The spiral city that fills layer 6 (its street carries the way from the elevator foot to layer 7). */
    public AbyssCity city() {
        return city;
    }

    /** Explorers' caches {x, d, z} (chests in the small caves), sorted by depth; worked out on first use. */
    private volatile List<int[]> caches;

    /** Explorers' caches {x, d, z} of the whole network, sorted by depth (see {@link RouteDress#CACHE}). */
    public List<int[]> caches() {
        List<int[]> result = caches;
        if (result == null) {
            result = new ArrayList<>();
            for (RoutePiece piece : pieces) {
                if (!(piece instanceof RoomPiece room) || room.camp) {
                    continue;
                }
                for (int x = piece.x0; x <= piece.x1; x++) {
                    for (int z = piece.z0; z <= piece.z1; z++) {
                        double r = frame.radius(x, z);
                        for (int d = piece.dLo; d <= piece.dHi; d++) {
                            if (dressAt(x, d, z, r) == RouteDress.CACHE && at(x, d, z, r) == RoutePart.AIR
                                    && at(x, d + 1, z, r) == RoutePart.FLOOR) {
                                result.add(new int[] {x, d, z});
                            }
                        }
                    }
                }
            }
            result.sort((p, q) -> Integer.compare(p[1], q[1]));
            result = List.copyOf(result);
            caches = result;
        }
        return result;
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
