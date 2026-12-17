package fr.abysse.worldgen.shape;

import fr.abysse.depth.AbyssDepth;
import fr.abysse.depth.AbyssLayer;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.function.IntToDoubleFunction;

/**
 * Lays out the routes of the Abyss, once per world, as a list of {@link RoutePiece}s.
 *
 * <p>Network. {@link #TRAILHEADS} trails start on the island; layer 1 has its own routes over its
 * terraces ({@link EdgeRoutes}) down to 4 merge points; below them the planner lays 4 routes in layers 2–3, 2 in layers 4–5, which all end at one landing at d 12,390 (the future edge of
 * the sea and Ido Front), and one route from the bottom ring of the spiral city of layer 6 (d 15,500,
 * see {@link AbyssCity}) to the bottom: between the elevator foot and that ring the ruins of
 * the city are the way down. Each route of a layer owns an angular sector of the wall (the sectors of the routes that
 * merge are the halves of the sector of the route they merge into, and they meet on its middle),
 * so routes never cross.
 *
 * <p>A route is a sequence of passages taken from the list of its layer, never the same type twice
 * in a row: ledges along the wall, ladders, stairs, caves, tunnels, walkways, plank bridges between
 * trees (layer 2), labyrinths (layer 3), giant mushroom caps and hollow stems (layer 4). A route
 * never goes more than a quarter turn around the shaft in the same direction without going into
 * the rock or out over the void; at the edge of its sector it turns back, below what it already
 * built (every piece is checked against the pieces already placed). The walking speed of descent
 * is steered so that each layer takes about the length of the design table, and a camp is cut into
 * the wall every {@link #CAMP_SPACING} m of descent.
 */
final class RoutePlanner {
    static final int TRAILHEADS = 8;
    static final int L5_END = 12390;
    static final int L6_START = 13050;
    static final int FOREST_TOP = 1950;
    static final int CAMP_SPACING = 390;
    /** Depth of the Seekers' Camp: every route of the inverted forest has its camp there, with a deck. */
    static final int SEEKERS_CAMP = 2450;
    /** Layers 1–7: top, bottom (of the walking), route length of the design table, number of routes. */
    static final int[] TOP = {AbyssRoutes.START_DEPTH, 1350, 2600, 7000, 12000, L6_START, 15500};
    static final int[] BOTTOM = {1350, 2600, 7000, 12000, L5_END, 15500, AbyssRoutes.END_DEPTH};
    static final double[] LENGTH = {11000, 10000, 18000, 20000, 4700, 14700, 22000};
    static final int[] ROUTES = {8, 4, 4, 2, 2, 1, 1};
    static final double[] WIDTH = {3, 3, 2, 3, 3, 3, 2};
    /** Blocks kept free between a route and the edge of its sector. */
    private static final double SECTOR_MARGIN = 6.0;
    private static final int ATTEMPTS = 14;
    /** Height of the ladder every merging route takes down to the merge point. */
    static final int JUNCTION_LADDER = 6;

    /**
     * Most a route may climb above the deepest point it reached: 15 m in layers 2 and 3 (their curse
     * takes no heart), 6 m from layer 4 on, where every metre counts.
     */
    static int maxClimb(int d) {
        int layer = AbyssLayer.at(d).number();
        return layer == 2 || layer == 3 ? 15 : 6;
    }

    /** Kinds of passages. */
    enum Type {
        LEDGE, WALKWAY, STAIRS, CAVE, LADDER, TUNNEL, BRIDGES, MAZE, CAPS, HOLLOW_STEM, CAMP;

        /** Goes into the rock or out over the void: resets the quarter-turn count. */
        boolean radial() {
            return switch (this) {
                case WALKWAY, CAVE, TUNNEL, BRIDGES, MAZE, CAPS, HOLLOW_STEM -> true;
                default -> false;
            };
        }

        /** Mostly goes down. */
        boolean vertical() {
            return this == LADDER || this == HOLLOW_STEM;
        }
    }

    /** A point where a walker stands (feet), reached by a passage of {@code type}. */
    record Node(double a, double r, int d, Type type) {
    }

    /** One stretch of route between two merge points. */
    static final class Chain {
        final int id;
        final double lo;
        final double hi;
        final Node target;
        final List<Node> nodes = new ArrayList<>();
        final List<Type> passages = new ArrayList<>();
        final double[] walked = new double[7];
        final List<Integer> camps = new ArrayList<>();
        int violations;
        /** Where the planner had to break a rule (for the tests: expected empty). */
        final List<String> faults = new ArrayList<>();

        void fault(String what, Node at) {
            violations++;
            faults.add(what + " at d " + at.d() + " a " + String.format(java.util.Locale.ROOT, "%.3f", at.a()));
        }

        Chain(int id, double lo, double hi, Node target) {
            this.id = id;
            this.lo = lo;
            this.hi = hi;
            this.target = target;
        }
    }

    /** What a passage would add. */
    private static final class Passage {
        final Type type;
        final List<RoutePiece> pieces = new ArrayList<>();
        final List<Node> nodes = new ArrayList<>();
        double length;
        boolean junction;

        Passage(Type type) {
            this.type = type;
        }

        Node end() {
            return nodes.get(nodes.size() - 1);
        }
    }

    private final Frame frame;
    private final IntToDoubleFunction voidRadius;
    private final long seed;
    final List<RoutePiece> pieces = new ArrayList<>();
    private final List<List<double[]>> hulls = new ArrayList<>();
    private final Map<Integer, List<Integer>> buckets = new HashMap<>();
    /** Pieces that end on a merge point, which the routes leaving it may touch. */
    private final Map<Node, List<Integer>> atJunction = new HashMap<>();
    final List<Chain> chains = new ArrayList<>();
    /** Start of the last route, on the bottom ring of the city. */
    private Node cityGate;
    /** For each trailhead, the chains it follows from layer 2 down to the bottom. */
    final int[][] routeChains = new int[TRAILHEADS][];
    /** Trailheads on the island (feet at {@link AbyssRoutes#START_DEPTH}, 6 blocks into the rim). */
    final Node[] trailheads = new Node[TRAILHEADS];
    /** Merge points at the top of layer 2, where the routes of layer 1 end. */
    Node[] j2;

    RoutePlanner(long seed, Frame frame, IntToDoubleFunction voidRadius) {
        this.seed = seed;
        this.frame = frame;
        this.voidRadius = voidRadius;
    }

    // ---------------------------------------------------------------- network

    void plan() {
        double width2 = Math.PI * 2.0;
        Node[] j2 = new Node[4];
        for (int k = 0; k < 4; k++) {
            j2[k] = snap(-Math.PI + (k + 0.5) * width2 / 4, 1350, 2.0);
        }
        Node[] j4 = new Node[2];
        for (int k = 0; k < 2; k++) {
            j4[k] = snap(-Math.PI + (k + 0.5) * width2 / 2, 7000, 2.0);
        }
        Node j5 = snap(0.0, L5_END, 2.0);
        // The city of layer 6 is the way from the elevator foot to its bottom ring: the last route
        // starts there, against the wall under the Front (the city keeps that spot free).
        Node s7 = snap(0.0, AbyssCity.LAST_FEET, 2.0);
        cityGate = s7;
        // Layer 1 is the staircase of terraces of EdgeTerrain, with its own routes (EdgeRoutes) from the
        // trailheads to these merge points: the planner starts at them.
        for (int i = 0; i < TRAILHEADS; i++) {
            double lo = -Math.PI + i * width2 / 8;
            trailheads[i] = snap(lo + width2 / 16, AbyssRoutes.START_DEPTH, 6.0);
        }
        this.j2 = j2;
        for (int k = 0; k < 4; k++) {
            double lo = -Math.PI + k * width2 / 4;
            Chain chain = new Chain(chains.size(), lo, lo + width2 / 4, j4[k / 2]);
            chains.add(chain);
            walk(chain, j2[k]);
        }
        for (int k = 0; k < 2; k++) {
            double lo = -Math.PI + k * Math.PI;
            Chain chain = new Chain(chains.size(), lo, lo + Math.PI, j5);
            chains.add(chain);
            walk(chain, j4[k]);
        }
        Chain last = new Chain(chains.size(), -Math.PI, Math.PI, null);
        chains.add(last);
        walk(last, s7);
        for (int i = 0; i < TRAILHEADS; i++) {
            routeChains[i] = new int[] {i / 2, 4 + i / 4, 6};
        }
    }

    /** A point at angle {@code a}, {@code rho} blocks into the wall at depth {@code d}, at a block centre. */
    private Node snap(double a, int d, double rho) {
        double r = voidRadius.applyAsDouble(d) + rho;
        int x = frame.blockX(a, r);
        int z = frame.blockZ(a, r);
        return new Node(frame.angle(x, z), frame.radius(x, z), d, Type.LEDGE);
    }

    static int layer(int d) {
        for (int layer = 6; layer > 0; layer--) {
            if (d >= TOP[layer] || (layer == 5 && d >= 13000)) {
                return layer;
            }
        }
        return 0;
    }

    /** Passage types of the layer at depth {@code d}. */
    static List<Type> types(int d) {
        return switch (layer(d)) {
            case 0 -> List.of(Type.LEDGE, Type.WALKWAY, Type.STAIRS, Type.CAVE, Type.LADDER);
            case 1 -> d < FOREST_TOP
                    ? List.of(Type.LEDGE, Type.TUNNEL, Type.STAIRS, Type.LADDER)
                    : List.of(Type.BRIDGES, Type.LEDGE, Type.LADDER, Type.STAIRS);
            case 2 -> List.of(Type.MAZE, Type.LEDGE, Type.TUNNEL, Type.LADDER);
            case 3 -> List.of(Type.CAPS, Type.HOLLOW_STEM, Type.LEDGE, Type.STAIRS);
            case 4 -> List.of(Type.LEDGE, Type.TUNNEL, Type.STAIRS, Type.LADDER, Type.WALKWAY);
            case 5 -> List.of(Type.LEDGE, Type.TUNNEL, Type.CAVE, Type.STAIRS, Type.LADDER, Type.WALKWAY);
            default -> List.of(Type.LEDGE, Type.TUNNEL, Type.CAVE, Type.STAIRS, Type.LADDER);
        };
    }

    private static final Map<Type, Double> WEIGHTS = new EnumMap<>(Type.class);

    static {
        WEIGHTS.put(Type.LEDGE, 4.0);
        WEIGHTS.put(Type.WALKWAY, 1.5);
        WEIGHTS.put(Type.STAIRS, 1.5);
        WEIGHTS.put(Type.CAVE, 1.0);
        WEIGHTS.put(Type.LADDER, 1.2);
        WEIGHTS.put(Type.TUNNEL, 2.0);
        WEIGHTS.put(Type.BRIDGES, 3.0);
        WEIGHTS.put(Type.MAZE, 3.0);
        WEIGHTS.put(Type.CAPS, 4.0);
        WEIGHTS.put(Type.HOLLOW_STEM, 1.5);
    }

    // ---------------------------------------------------------------- walker

    /** State of the walker laying out one chain. */
    private final class Walker {
        final Chain chain;
        final SplittableRandom random;
        Node at;
        int sigma;
        double turn;
        Type last;
        /** The passage being tried goes back over the previous one: only its start may touch it. */
        boolean strict;
        boolean homing;
        int nextCamp;
        /** Pieces the next passage may run into: the passage it continues. */
        List<Integer> exempt = new ArrayList<>();
        /** Pieces it may only touch right at its start (camp rooms and rest cups). */
        List<Integer> exemptNear = new ArrayList<>();

        Walker(Chain chain, Node start) {
            this.chain = chain;
            this.random = new SplittableRandom(AbyssNoise.mix(seed + 977L * chain.id));
            this.at = start;
            double middle = (chain.lo + chain.hi) / 2.0;
            this.sigma = Math.abs(start.a() - middle) < 1e-6 ? (random.nextBoolean() ? 1 : -1) : (start.a() < middle ? 1 : -1);
            this.nextCamp = start.d() + (start.d() < 0 ? 200 + random.nextInt(120) : 20 + random.nextInt(40));
        }

        double r(int d, double rho) {
            return voidRadius.applyAsDouble(d) + rho;
        }

        double uniform(double lo, double hi) {
            return lo + random.nextDouble() * (hi - lo);
        }

        int between(int lo, int hi) {
            return lo + random.nextInt(hi - lo + 1);
        }

        /** Walk slope that keeps the layer on schedule (vertical passages do part of the descent). */
        double slope(double max) {
            int layer = layer(at.d());
            int bottom = chain.target != null && layer(chain.target.d()) == layer ? chain.target.d() : BOTTOM[layer];
            double remainingDrop = Math.max(0, bottom - at.d());
            double remainingLength = Math.max(LENGTH[layer] * 0.15, LENGTH[layer] - chain.walked[layer]);
            double wanted = remainingDrop / remainingLength * (layer == 0 ? 0.7 : 0.85) * uniform(0.7, 1.3);
            return Math.max(0.0, Math.min(max, wanted));
        }

        /** Ratio of the descent rate the layer needs now to its average rate. */
        double pressure() {
            int layer = layer(at.d());
            double base = (BOTTOM[layer] - TOP[layer]) / LENGTH[layer];
            double remainingDrop = Math.max(0, BOTTOM[layer] - at.d());
            double remainingLength = Math.max(LENGTH[layer] * 0.15, LENGTH[layer] - chain.walked[layer]);
            return remainingDrop / remainingLength / base;
        }
    }

    private void walk(Chain chain, Node start) {
        Walker w = new Walker(chain, start);
        chain.nodes.add(start);
        List<Integer> shared = atJunction.get(start);
        if (shared != null) {
            // Leave a merge point straight down, continuing the ladder the merging routes may end with.
            w.exempt = new ArrayList<>(shared);
            Passage down = new Passage(Type.LADDER);
            int x = frame.blockX(start.a(), start.r());
            int z = frame.blockZ(start.a(), start.r());
            int[] axis = frame.radialAxis(start.a(), false);
            int drop = 10 + w.random.nextInt(6);
            down.pieces.add(new LadderPiece(frame, x, z, axis[0], axis[1], start.d(), start.d() + drop, true));
            down.nodes.add(new Node(start.a(), start.r(), start.d() + drop, Type.LADDER));
            down.length = 1.0;
            commit(w, down);
        }
        if (start.equals(cityGate)) {
            // The wall noise may stand between the ring and the start: a short gate cut straight
            // in from where the void is sure to be open.
            Passage gate = new Passage(Type.TUNNEL);
            double r0 = voidRadius.applyAsDouble(start.d()) - AbyssShape.WALL_AMPLITUDE - 2.0;
            gate.pieces.add(new WalkPiece(start.a(), r0, start.d(), start.a(), start.r(), start.d(), 3, 3, 1, RoutePart.FLOOR, 0, false));
            gate.nodes.add(start);
            gate.length = 1.0;
            commit(w, gate);
        }
        for (int guard = 0; guard < 40000; guard++) {
            if (chain.target != null) {
                int need = chain.target.d() - w.at.d();
                double dist = Math.abs(chain.target.a() - w.at.a()) * w.at.r();
                int layer = layer(w.at.d());
                double grade = (BOTTOM[layer] - TOP[layer]) / LENGTH[layer] * 0.6;
                if (w.homing || need <= grade * dist + 25) {
                    w.homing = true;
                    if (dist > 80 && w.at.d() >= w.nextCamp && campAllowed(w.at.d()) && camp(w)) {
                        continue;
                    }
                    if (homeStep(w, need, dist)) {
                        return;
                    }
                    continue;
                }
            } else if (w.at.d() >= AbyssRoutes.END_DEPTH - 40) {
                finish(w);
                return;
            }
            if (w.at.d() >= w.nextCamp && campAllowed(w.at.d()) && (w.last == null || !w.last.vertical()) && camp(w)) {
                continue;
            }
            step(w);
        }
        chain.fault("too many passages", w.at);
    }

    /** First camp depth at or before {@code d} outside the overlap zones (where blocks cannot be changed). */
    private static int nextCamp(int d) {
        int k = d;
        while (!campAllowed(k) && k > d - 300) {
            k--;
        }
        return campAllowed(k) ? k : d;
    }

    private static boolean campAllowed(int d) {
        for (int k = -8; k <= 4; k++) {
            if (AbyssDepth.isInOverlap(d + k)) {
                return false;
            }
        }
        return true;
    }

    /** One free passage: chosen from the layer's list, tried a few times, else a way straight down. */
    private void step(Walker w) {
        double r = w.at.r();
        double lookahead = 90.0 / r;
        double lo = w.chain.lo + SECTOR_MARGIN / r;
        double hi = w.chain.hi - SECTOR_MARGIN / r;
        boolean nearEdge = w.at.a() + w.sigma * lookahead > hi || w.at.a() + w.sigma * lookahead < lo;
        if (!nearEdge && w.last == Type.LADDER && (w.at.a() + w.sigma * 2 * lookahead > hi || w.at.a() + w.sigma * 2 * lookahead < lo)) {
            // Just came down a ladder close to the edge: the cheapest moment to turn back.
            nearEdge = true;
        }
        List<Type> list = new ArrayList<>(types(w.at.d()));
        list.remove(w.last);
        boolean radialOnly = false;
        boolean verticalOnly = false;
        boolean turnBack = nearEdge;
        if (!turnBack && w.turn + 60.0 / r > Math.PI / 2) {
            if (list.stream().anyMatch(Type::radial)) {
                radialOnly = true;
            } else {
                turnBack = true;
            }
        }
        if (turnBack) {
            // Turn back only below what was just built: right after a way down, or with one now
            // (a ladder or a hollow stem where the walker stands).
            w.sigma = -w.sigma;
            w.turn = 0.0;
            // Only a ladder ends on a single point below everything it passed.
            verticalOnly = w.last != Type.LADDER;
        }
        double pressure = w.pressure();
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            Type type = verticalOnly ? verticalType(w) : choose(w, list, radialOnly, pressure);
            // Layer 4 has no ladders of its own: a rope ladder is the last resort when no hollow stem fits.
            Passage passage = !verticalOnly ? build(w, type)
                    : type == Type.LADDER || attempt % 2 == 1 ? ladder(w, w.between(10, 14), 0.0) : hollowStem(w, w.between(12, 24), 0.0);
            w.strict = verticalOnly;
            boolean fit = passage != null && fits(w, passage);
            w.strict = false;
            if (fit) {
                commit(w, passage);
                return;
            }
        }
        fallDown(w);
    }

    /** The way straight down of the layer (a short one: it is used at the edge of a sector). */
    private static Type verticalType(Walker w) {
        return types(w.at.d()).contains(Type.LADDER) ? Type.LADDER : Type.HOLLOW_STEM;
    }

    private Type choose(Walker w, List<Type> list, boolean radialOnly, double pressure) {
        List<Type> options = new ArrayList<>();
        for (Type type : list) {
            if (radialOnly && !type.radial()) {
                continue;
            }
            options.add(type);
        }
        if (options.isEmpty()) {
            options.addAll(list);
        }
        double total = 0;
        double[] weights = new double[options.size()];
        for (int i = 0; i < weights.length; i++) {
            Type type = options.get(i);
            double weight = WEIGHTS.get(type);
            if (type.vertical() || type == Type.STAIRS) {
                weight *= pressure > 1.2 ? 3.0 : pressure < 0.8 ? 0.15 : 1.0;
            }
            weights[i] = weight;
            total += weight;
        }
        double pick = w.random.nextDouble() * total;
        for (int i = 0; i < weights.length; i++) {
            pick -= weights[i];
            if (pick <= 0) {
                return options.get(i);
            }
        }
        return options.get(options.size() - 1);
    }

    /**
     * When nothing fits: go straight down (the layer's vertical passage), else steep stairs or a
     * steep ledge, in either direction. After a vertical passage the next one may turn back.
     */
    private void fallDown(Walker w) {
        Type vertical = verticalType(w);
        int sigma = w.sigma;
        // The direction the walker came from (sigma may already have been turned back).
        int came = cameFrom(w);
        List<Passage> options = new ArrayList<>();
        for (int drop = 12; drop <= 60; drop += 8) {
            for (int side : new int[] {sigma, -sigma}) {
                w.sigma = side;
                for (Type type : new Type[] {vertical, Type.LADDER}) {
                    if (w.last != type) {
                        Passage passage = type == Type.LADDER ? ladder(w, drop) : hollowStem(w, drop);
                        if (fits(w, passage)) {
                            commit(w, passage);
                            return;
                        }
                    }
                }
            }
        }
        for (int side : new int[] {sigma, -sigma}) {
            w.sigma = side;
            w.strict = side != came;
            for (double slope : new double[] {0.9, 0.6, 0.4, 0.2}) {
                for (int len : new int[] {12, 20, 30, 45}) {
                    Passage passage = w.last == Type.STAIRS || slope < 0.5 ? ledge(w, 1, len, slope) : stairs(w, slope, len);
                    if (passage.type != w.last && fits(w, passage)) {
                        w.strict = false;
                        if (side != sigma) {
                            w.turn = 0.0;
                        }
                        commit(w, passage);
                        return;
                    }
                }
            }
        }
        // Any passage of the layer, either way.
        for (int side : new int[] {sigma, -sigma}) {
            w.sigma = side;
            w.strict = side != came;
            for (Type type : types(w.at.d())) {
                for (int attempt = 0; attempt < 4 && type != w.last; attempt++) {
                    Passage passage = build(w, type);
                    if (passage != null && fits(w, passage)) {
                        w.strict = false;
                        if (side != sigma) {
                            w.turn = 0.0;
                        }
                        commit(w, passage);
                        return;
                    }
                }
            }
        }
        w.strict = false;
        w.sigma = sigma;
        // Emergency: a short tunnel into the rock, away from whatever blocks the wall.
        if (w.last != Type.TUNNEL) {
            for (int side : new int[] {sigma, -sigma}) {
                w.sigma = side;
                w.strict = side != came;
                for (int attempt = 0; attempt < 6; attempt++) {
                    Passage passage = tunnel(w, 10 + 4 * attempt, attempt % 2 == 0 ? 0.4 : 0.2);
                    if (fits(w, passage)) {
                        w.strict = false;
                        if (side != sigma) {
                            w.turn = 0.0;
                        }
                        commit(w, passage);
                        return;
                    }
                }
            }
            w.strict = false;
            w.sigma = sigma;
        }
        // Last resort: straight down where the walker stands (after a ladder, the same ladder goes on).
        for (double along : new double[] {0.0, 3.0, 6.0, 10.0}) {
            for (int side : along == 0.0 ? new int[] {sigma} : new int[] {sigma, -sigma}) {
                w.sigma = side;
                // Going back over the previous passage: only where the walker stands.
                w.strict = side != came;
                for (int drop = 10; drop <= 90; drop += 4) {
                    Passage passage = ladder(w, drop, along);
                    if (fits(w, passage)) {
                        w.strict = false;
                        if (side != sigma) {
                            w.turn = 0.0;
                        }
                        boolean continued = w.last == Type.LADDER;
                        commit(w, passage);
                        if (continued) {
                            w.chain.passages.remove(w.chain.passages.size() - 1);
                        }
                        return;
                    }
                }
            }
        }
        w.strict = false;
        w.sigma = sigma;
        w.chain.fault("nothing fits (" + blocker + ", last " + w.last + ")", w.at);
        commit(w, w.last == Type.LADDER ? stairs(w, 0.9, 20) : ladder(w, 20));
    }

    private static int cameFrom(Walker w) {
        List<Node> nodes = w.chain.nodes;
        for (int k = nodes.size() - 1; k > 0; k--) {
            double delta = nodes.get(k).a() - nodes.get(k - 1).a();
            if (Math.abs(delta) > 1e-9) {
                return delta > 0 ? 1 : -1;
            }
        }
        return w.sigma;
    }

    // ---------------------------------------------------------------- merging

    /** One step towards the merge point; true when it is reached. */
    private boolean homeStep(Walker w, int need, double dist) {
        Node target = w.chain.target;
        int toward = target.a() >= w.at.a() ? 1 : -1;
        boolean reversed = toward != w.sigma;
        if (reversed) {
            // Turning back towards the merge point: first a way down where the walker stands.
            w.sigma = toward;
            w.turn = 0.0;
            if (w.last != Type.LADDER && need >= 18) {
                w.strict = true;
                for (int drop = 10; drop <= Math.min(30, need - JUNCTION_LADDER - 2); drop += 4) {
                    Passage passage = ladder(w, drop, 0.0);
                    if (fits(w, passage)) {
                        w.strict = false;
                        commit(w, passage);
                        return false;
                    }
                }
                w.strict = false;
            }
        }
        // Back over the previous passage: it may only be touched where the walker stands.
        w.strict = reversed && w.last != Type.LADDER;
        try {
            return homeWalk(w, target, need, dist);
        } finally {
            w.strict = false;
        }
    }

    private boolean homeWalk(Walker w, Node target, int need, double dist) {
        if (dist <= 60) {
            for (int variant = 0; variant < 3; variant++) {
                Passage passage = finalApproach(w, target, need, dist, variant);
                if (passage != null && fits(w, passage)) {
                    commit(w, passage);
                    atJunction.computeIfAbsent(target, k -> new ArrayList<>()).addAll(w.exempt);
                    return true;
                }
            }
            w.chain.fault("final approach blocked (" + blocker + ")", w.at);
            Passage passage = finalApproach(w, target, need, dist, 0);
            commit(w, passage);
            atJunction.computeIfAbsent(target, k -> new ArrayList<>()).addAll(w.exempt);
            return true;
        }
        List<Type> list = new ArrayList<>();
        for (Type type : types(w.at.d())) {
            if ((type == Type.LEDGE || type == Type.TUNNEL || type == Type.WALKWAY || type == Type.CAVE) && type != w.last) {
                list.add(type);
            }
        }
        if (list.isEmpty()) {
            list.add(w.last == Type.LEDGE ? Type.STAIRS : Type.LEDGE);
        }
        double length = Math.max(20, Math.min(60, dist - 40));
        double slope = Math.max(0.0, Math.min(0.3, (need - 15.0) / dist));
        for (int attempt = 0; attempt < 12; attempt++) {
            Type type = list.get(w.random.nextInt(list.size()));
            double tried = attempt < 4 ? slope : attempt < 8 ? slope * 2.0 : 0.0;
            double len = attempt % 2 == 0 ? length : Math.max(20, length / 2.0);
            Passage passage = switch (type) {
                case TUNNEL -> tunnel(w, len, Math.min(0.3, tried));
                case WALKWAY -> walkway(w, Math.min(len, 40), Math.min(tried, 0.15));
                case CAVE -> cave(w);
                case STAIRS -> stairs(w, Math.max(0.5, Math.min(0.9, tried)), 12);
                default -> ledge(w, 1, len, Math.min(0.5, tried));
            };
            if (passage != null && passage.end().d() <= target.d() - JUNCTION_LADDER && fits(w, passage)) {
                commit(w, passage);
                return false;
            }
        }
        if (w.last != Type.LADDER) {
            for (int drop = 8; drop <= need - JUNCTION_LADDER - 2; drop += 6) {
                Passage passage = ladder(w, drop);
                if (fits(w, passage)) {
                    commit(w, passage);
                    return false;
                }
            }
        }
        // Nothing fits: go on along the wall anyway, recorded as a fault for the tests.
        w.chain.fault("homing blocked (" + blocker + ")", w.at);
        commit(w, w.last == Type.LEDGE ? tunnel(w, length, 0) : ledge(w, 1, length, 0));
        return false;
    }

    /** Last stretch to the merge point: a walk, then a ladder down to it if still too high. */
    private Passage finalApproach(Walker w, Node target, int need, double dist, int variant) {
        Node from = w.at;
        // Every route merging here arrives JUNCTION_LADDER m above the merge point, then takes the
        // same ladder down: their last stretches meet at the same height.
        int walkDrop = Math.max(0, need - JUNCTION_LADDER);
        int preDrop = 0;
        if (walkDrop > 0.8 * dist) {
            preDrop = walkDrop - (int) Math.floor(0.5 * dist);
            walkDrop -= preDrop;
        }
        List<Type> options = new ArrayList<>(List.of(walkDrop >= 0.4 * dist ? Type.STAIRS : Type.LEDGE, Type.TUNNEL));
        options.remove(w.last);
        Type type = options.get(variant % options.size());
        Passage passage = new Passage(type);
        passage.junction = true;
        int width = 2;
        Node start = w.at;
        if (preDrop > 0) {
            if (w.last == Type.LADDER) {
                w.at = from;
                return null;
            }
            int x = frame.blockX(start.a(), start.r());
            int z = frame.blockZ(start.a(), start.r());
            int[] axis = frame.radialAxis(start.a(), false);
            passage.pieces.add(new LadderPiece(frame, x, z, axis[0], axis[1], start.d(), start.d() + preDrop, true));
            start = new Node(frame.angle(x, z), frame.radius(x, z), start.d() + preDrop, Type.LADDER);
            passage.nodes.add(start);
            w.at = start;
        }
        if (type == Type.TUNNEL) {
            double midA = (w.at.a() + target.a()) / 2.0;
            double midR = Math.max(w.at.r(), target.r()) + 6.0;
            int midD = w.at.d() + walkDrop / 2;
            passage.pieces.add(new WalkPiece(w.at.a(), w.at.r(), w.at.d(), midA, midR, midD, width, 3, 2, RoutePart.FLOOR, 0, false));
            passage.pieces.add(new WalkPiece(midA, midR, midD, target.a(), target.r(), w.at.d() + walkDrop, width, 3, 2, RoutePart.FLOOR, 0, false));
            passage.nodes.add(new Node(midA, midR, midD, type));
        } else {
            passage.pieces.add(new WalkPiece(w.at.a(), w.at.r(), w.at.d(), target.a(), target.r(), w.at.d() + walkDrop, width, 4, 2, RoutePart.FLOOR, 0, false));
        }
        passage.length = dist;
        if (w.at.d() + walkDrop < target.d()) {
            int x = frame.blockX(target.a(), target.r());
            int z = frame.blockZ(target.a(), target.r());
            int[] axis = frame.radialAxis(target.a(), false);
            passage.nodes.add(new Node(target.a(), target.r(), w.at.d() + walkDrop, Type.LADDER));
            passage.pieces.add(new LadderPiece(frame, x, z, axis[0], axis[1], w.at.d() + walkDrop, target.d(), true));
        }
        passage.nodes.add(target);
        w.at = from;
        return passage;
    }

    /** End of the last route: down to the floor of the Abyss. */
    private void finish(Walker w) {
        if (w.last == Type.LADDER) {
            commit(w, stairs(w, 0.8, 10));
        }
        commit(w, ladder(w, AbyssRoutes.END_DEPTH - w.at.d()));
    }

    // ---------------------------------------------------------------- camps

    private boolean camp(Walker w) {
        Node node = w.at;
        Passage passage = new Passage(Type.CAMP);
        double halfQ = 3.5;
        double r = node.r() + 1.5 + halfQ;
        RoomPiece room = new RoomPiece(node.a(), r, node.d(), 5.0, halfQ, 4, false, true);
        room.isolated = true;
        boolean seekers = node.d() >= SEEKERS_CAMP - 20 && node.d() < SEEKERS_CAMP + 120
                && w.chain.camps.stream().noneMatch(c -> c >= SEEKERS_CAMP - 20);
        room.seekers = seekers;
        passage.pieces.add(room);
        if (seekers) {
            // A plank deck in front of the alcove, on a trunk: the Seekers' Camp.
            double radius = 6.0;
            passage.pieces.add(new DiscPiece(frame, node.a(), node.r() - radius + 1.0, node.d(), radius, 1, RoutePart.PLANKS,
                    RoutePart.TRUNK, node.d() + 2, node.d() + 2 + w.between(12, 24)));
        } else if (layer(node.d()) == 3) {
            // A big rest cup in front of the alcove.
            double radius = w.uniform(8, 12);
            passage.pieces.add(new DiscPiece(frame, node.a(), node.r() - radius + 1.0, node.d(), radius, 2, RoutePart.CAP,
                    RoutePart.STEM, node.d() + 3, node.d() + 3 + w.between(20, 40)));
        }
        passage.nodes.add(node);
        if (!fits(w, passage) && passage.pieces.size() > 1) {
            // No room for the rest cup here: the alcove alone.
            passage.pieces.remove(1);
        }
        if (!fits(w, passage)) {
            w.nextCamp = node.d() + 10;
            return false;
        }
        List<Integer> before = w.exempt;
        Type last = w.last;
        commit(w, passage);
        // The rest cup is walked on from the camp: the next passage may start on it.
        if (passage.pieces.size() > 1) {
            w.exemptNear.add(w.exempt.get(1));
        }
        w.exempt = before;
        w.last = last;
        w.chain.camps.add(node.d());
        int next = node.d() + CAMP_SPACING - 20 + w.random.nextInt(40);
        if (node.d() < SEEKERS_CAMP - 100 && next > SEEKERS_CAMP) {
            next = SEEKERS_CAMP;
        }
        w.nextCamp = nextCamp(next);
        return true;
    }

    // ---------------------------------------------------------------- passages

    private Passage build(Walker w, Type type) {
        return switch (type) {
            case LEDGE -> ledge(w, w.between(1, 3), 0, w.slope(maxSlope(w.at.d())));
            case WALKWAY -> walkway(w, w.uniform(15, 40), w.slope(0.15));
            case STAIRS -> stairs(w, w.uniform(0.6, 0.9), w.between(8, 20));
            case CAVE -> cave(w);
            case LADDER -> ladder(w, layer(w.at.d()) == 0 ? w.between(10, 30) : w.between(8, 30));
            case TUNNEL -> tunnel(w, w.uniform(30, 60), w.slope(0.3));
            case BRIDGES -> bridges(w);
            case MAZE -> maze(w);
            case CAPS -> caps(w);
            case HOLLOW_STEM -> hollowStem(w, w.between(10, 30));
            case CAMP -> null;
        };
    }

    /** Steepest ledge of a layer: steeper where the layer drops fast. */
    private static double maxSlope(int d) {
        int layer = layer(d);
        double grade = (BOTTOM[layer] - TOP[layer]) / LENGTH[layer];
        return Math.min(0.6, 2.0 * grade + 0.1);
    }

    private double width(int d) {
        return WIDTH[layer(d)];
    }

    /** {@code count} pieces along the wall, each 30–60 long (or {@code length} if given). */
    private Passage ledge(Walker w, int count, double length, double slope) {
        Passage passage = new Passage(Type.LEDGE);
        Node from = w.at;
        for (int i = 0; i < count; i++) {
            double len = length > 0 ? length : w.uniform(30, 60);
            double rho = w.uniform(-1, 3);
            int d1 = from.d() + (int) Math.round(len * slope);
            double r1 = w.r(d1, rho);
            // Where the wall moves fast (layer 5 widens by 500 m), keep each stretch within 60 blocks.
            for (int k = 0; k < 3 && Math.hypot(len, r1 - from.r()) > 60.0; k++) {
                len = Math.max(8.0, len * 60.0 / Math.hypot(len, r1 - from.r()));
                d1 = from.d() + (int) Math.round(len * slope);
                r1 = w.r(d1, rho);
            }
            double a1 = from.a() + w.sigma * len / from.r();
            passage.pieces.add(new WalkPiece(from.a(), from.r(), from.d(), a1, r1, d1, width(from.d()), 4, 2, RoutePart.FLOOR, 0, false));
            from = new Node(a1, r1, d1, Type.LEDGE);
            passage.nodes.add(from);
            passage.length += len;
        }
        return passage;
    }

    /** Wooden walkway out over the void. */
    private Passage walkway(Walker w, double len, double slope) {
        Passage passage = new Passage(Type.WALKWAY);
        Node from = w.at;
        int d1 = from.d() + (int) Math.round(len * slope);
        double r1 = w.r(d1, w.uniform(-3, -2));
        double a1 = from.a() + w.sigma * len / from.r();
        passage.pieces.add(new WalkPiece(from.a(), from.r(), from.d(), a1, r1, d1, 2, 3, 1, RoutePart.PLANKS, 0, false));
        passage.nodes.add(new Node(a1, r1, d1, Type.WALKWAY));
        passage.length = len;
        return passage;
    }

    /** Steep steps of one block. */
    private Passage stairs(Walker w, double slope, int len) {
        Passage passage = new Passage(Type.STAIRS);
        Node from = w.at;
        // One block of drop per block at most, after the flat landing.
        int d1 = from.d() + (int) Math.floor((len - 2.0) * slope);
        double r1 = w.r(d1, w.uniform(0, 2));
        double a1 = from.a() + w.sigma * len / from.r();
        passage.pieces.add(new WalkPiece(from.a(), from.r(), from.d(), a1, r1, d1, 2, 4, 2, RoutePart.FLOOR, 0, false));
        passage.nodes.add(new Node(a1, r1, d1, Type.STAIRS));
        passage.length = len;
        return passage;
    }

    /** Into the rock to a small cave, then back out to the wall. */
    private Passage cave(Walker w) {
        Passage passage = new Passage(Type.CAVE);
        Node from = w.at;
        double halfS = w.uniform(4, 7);
        double halfQ = w.uniform(3, 5);
        // The room may reach back to the entrance: same floor level, so it never eats the ground there.
        int d1 = from.d();
        double r1 = w.r(d1, w.uniform(9, 13));
        double a1 = from.a() + w.sigma * 6.0 / from.r();
        passage.pieces.add(new WalkPiece(from.a(), from.r(), from.d(), a1, r1, d1, 2, 3, 2, RoutePart.FLOOR, 0, false));
        passage.pieces.add(new RoomPiece(a1, r1, d1, halfS, halfQ, w.between(5, 6), true, false));
        passage.nodes.add(new Node(a1, r1, d1, Type.CAVE));
        int d2 = d1 + w.between(0, 2);
        double r2 = w.r(d2, w.uniform(0, 2));
        double a2 = a1 + w.sigma * (halfS + 6.0) / r1;
        passage.pieces.add(new WalkPiece(a1, r1, d1, a2, r2, d2, 2, 3, 2, RoutePart.FLOOR, 0, false));
        passage.nodes.add(new Node(a2, r2, d2, Type.CAVE));
        passage.length = 12.0 + halfS * 2;
        return passage;
    }

    /** A few steps to a spot of the wall, then a ladder straight down. */
    private Passage ladder(Walker w, int drop) {
        return ladder(w, drop, 3.0);
    }

    /** Ladder {@code along} blocks ahead (0: into the wall right where the walker stands). */
    private Passage ladder(Walker w, int drop, double along) {
        Passage passage = new Passage(Type.LADDER);
        Node from = w.at;

        double a1 = from.a() + w.sigma * along / from.r();
        double r1 = along > 0 ? w.r(from.d(), 2.0) : from.r();
        int x = frame.blockX(a1, r1);
        int z = frame.blockZ(a1, r1);
        a1 = frame.angle(x, z);
        r1 = frame.radius(x, z);
        passage.pieces.add(new WalkPiece(from.a(), from.r(), from.d(), a1, r1, from.d(), width(from.d()), 4, 2, RoutePart.FLOOR, 0, false));
        int[] axis = frame.radialAxis(a1, false);
        passage.pieces.add(new LadderPiece(frame, x, z, axis[0], axis[1], from.d(), from.d() + drop, true));
        passage.nodes.add(new Node(a1, r1, from.d(), Type.LADDER));
        passage.nodes.add(new Node(a1, r1, from.d() + drop, Type.LADDER));
        passage.length = 3.0;
        return passage;
    }

    /** Into the rock, along inside it, and back out. */
    private Passage tunnel(Walker w, double len, double slope) {
        Passage passage = new Passage(Type.TUNNEL);
        Node from = w.at;
        double rho = w.uniform(8, 18);
        int d1 = from.d() + w.between(0, 1);
        double a1 = from.a() + w.sigma * 5.0 / from.r();
        double r1 = w.r(d1, rho);
        int d2 = d1 + (int) Math.round(len * slope);
        double r2 = w.r(d2, rho);
        for (int k = 0; k < 3 && Math.hypot(len, r2 - r1) > 60.0; k++) {
            len = Math.max(8.0, len * 60.0 / Math.hypot(len, r2 - r1));
            d2 = d1 + (int) Math.round(len * slope);
            r2 = w.r(d2, rho);
        }
        double a2 = a1 + w.sigma * len / r1;
        int d3 = d2 + w.between(0, 1);
        double a3 = a2 + w.sigma * 5.0 / r2;
        double r3 = w.r(d3, w.uniform(0, 2));
        passage.pieces.add(new WalkPiece(from.a(), from.r(), from.d(), a1, r1, d1, 2, 3, 2, RoutePart.FLOOR, 0, false));
        passage.pieces.add(new WalkPiece(a1, r1, d1, a2, r2, d2, 2, 3, 2, RoutePart.FLOOR, 0, false));
        passage.pieces.add(new WalkPiece(a2, r2, d2, a3, r3, d3, 2, 3, 2, RoutePart.FLOOR, 0, false));
        passage.nodes.add(new Node(a1, r1, d1, Type.TUNNEL));
        passage.nodes.add(new Node(a2, r2, d2, Type.TUNNEL));
        passage.nodes.add(new Node(a3, r3, d3, Type.TUNNEL));
        passage.length = len + 10 + 2 * rho;
        return passage;
    }

    /**
     * Inverted forest (layer 2): plank bridges out over the void from tree to tree, platforms
     * around the trunks, a rope ladder down the last trunk, a bridge back to the wall.
     */
    private Passage bridges(Walker w) {
        Passage passage = new Passage(Type.BRIDGES);
        Node from = w.at;
        int count = w.between(2, 4);
        double[] pa = new double[count];
        double[] pr = new double[count];
        int[] pf = new int[count];
        double a = from.a() + w.sigma * w.uniform(8, 12) / from.r();
        int f = from.d();
        for (int i = 0; i < count; i++) {
            f += w.between(0, 1);
            pa[i] = a;
            pr[i] = w.r(f, -w.uniform(10, 22));
            pf[i] = f;
            a += w.sigma * w.uniform(14, 22) / pr[i];
        }
        double previousA = from.a();
        double previousR = from.r();
        int previousD = from.d();
        for (int i = 0; i < count; i++) {
            passage.pieces.add(new DiscPiece(frame, pa[i], pr[i], pf[i], 4.0, 1, RoutePart.PLANKS, RoutePart.TRUNK, pf[i] - 14, pf[i] + 22));
            double[] in = edge(pa[i], pr[i], previousA, previousR);
            passage.pieces.add(bridge(previousA, previousR, previousD, in[0], in[1], pf[i]));
            passage.nodes.add(new Node(in[0], in[1], pf[i], Type.BRIDGES));
            passage.length += Math.hypot((in[0] - previousA) * pr[i], in[1] - previousR);
            if (i + 1 < count) {
                double[] out = edge(pa[i], pr[i], pa[i + 1], pr[i + 1]);
                previousA = out[0];
                previousR = out[1];
                previousD = pf[i];
            }
        }
        // Rope ladder down the last trunk to a lower platform.
        int last = count - 1;
        DiscPiece top = (DiscPiece) passage.pieces.get(passage.pieces.size() - 2);
        int[] axis = frame.radialAxis(pa[last], false);
        int lx = top.columnX + 2 * axis[0];
        int lz = top.columnZ + 2 * axis[1];
        int drop = w.between(6, 12);
        int lower = pf[last] + drop;
        passage.pieces.add(new LadderPiece(frame, lx, lz, -axis[0], -axis[1], pf[last], lower, false));
        passage.nodes.add(new Node(frame.angle(lx, lz), frame.radius(lx, lz), pf[last], Type.LADDER));
        passage.nodes.add(new Node(frame.angle(lx, lz), frame.radius(lx, lz), lower, Type.LADDER));
        passage.pieces.add(new DiscPiece(frame, pa[last], pr[last], lower, 4.0, 1, RoutePart.PLANKS, RoutePart.TRUNK, lower - 4, lower + 10));
        int endD = lower + w.between(0, 1);
        double endA = pa[last] + w.sigma * w.uniform(10, 16) / pr[last];
        double endR = w.r(endD, 1.0);
        double[] out = edge(pa[last], pr[last], endA, endR);
        passage.pieces.add(bridge(out[0], out[1], lower, endA, endR, endD));
        passage.nodes.add(new Node(endA, endR, endD, Type.BRIDGES));
        passage.length += Math.hypot((endA - out[0]) * endR, endR - out[1]);
        return passage;
    }

    /** Point 3.2 blocks from the centre of a platform (clear of its 3×3 trunk), towards (a, r). */
    private static double[] edge(double ca, double cr, double a, double r) {
        double s = (a - ca) * cr;
        double q = r - cr;
        double len = Math.max(1e-6, Math.hypot(s, q));
        return new double[] {ca + s / len * 3.2 / cr, cr + q / len * 3.2};
    }

    private static WalkPiece bridge(double a0, double r0, int d0, double a1, double r1, int d1) {
        double length = Math.hypot((a1 - a0) * (r0 + r1) / 2.0, r1 - r0);
        return new WalkPiece(a0, r0, d0, a1, r1, d1, 2, 3, 1, RoutePart.PLANKS, length >= 8 ? 1 : 0, length >= 6);
    }

    /** Labyrinth in the rock of the Great Fault (layer 3). */
    private Passage maze(Walker w) {
        Passage passage = new Passage(Type.MAZE);
        Node from = w.at;
        int ns = w.between(5, 8);
        int nq = w.between(3, 4);
        int nl = w.between(3, 5);
        double qBase = w.r(from.d(), 2.0);
        double aA = from.a() + w.sigma * 4.0 / qBase;
        MazePiece maze = new MazePiece(frame, aA, w.sigma, qBase, from.d(), ns, nq, nl, w.random);
        double entryA = maze.angleAt(MazePiece.entryS());
        double doorR = qBase + MazePiece.doorQ();
        passage.pieces.add(new WalkPiece(from.a(), from.r(), from.d(), entryA, doorR, from.d(), 2, 3, 2, RoutePart.FLOOR, 0, false));
        passage.pieces.add(maze);
        passage.nodes.add(new Node(entryA, doorR, from.d(), Type.MAZE));
        passage.nodes.add(new Node(maze.angleAt(maze.exitS()), doorR, maze.bottom(), Type.MAZE));
        passage.length = maze.walkLength();
        return passage;
    }

    /**
     * Giant mushrooms (layer 4): a chain of caps over the void, from the wall back to the wall,
     * jumped across (gaps of 1.5 to 3 blocks, mostly going down, at most one block up).
     */
    private Passage caps(Walker w) {
        Passage passage = new Passage(Type.CAPS);
        Node from = w.at;
        int count = w.between(3, 7);
        double radius = w.uniform(3, 8);
        double ca = from.a() + w.sigma * (radius + 1.0) / from.r();
        int feet = from.d();
        double cr = w.r(feet, 1.0 - radius);
        passage.pieces.add(new WalkPiece(from.a(), from.r(), from.d(), ca, cr, feet, 3, 4, 2, RoutePart.FLOOR, 0, false));
        passage.pieces.add(cap(w, ca, cr, feet, radius));
        passage.nodes.add(new Node(ca, cr, feet, Type.CAPS));
        passage.length += radius + 1.0;
        for (int i = 1; i < count; i++) {
            boolean lastCap = i == count - 1;
            double next = w.random.nextInt(6) == 0 ? w.uniform(12, 30) : w.uniform(3, 10);
            int roll = w.random.nextInt(20);
            int drop = roll == 0 ? -1 : roll < 3 ? 0 : 1 + w.random.nextInt(3);
            double gap = drop < 0 ? w.uniform(1.5, 2.0) : drop == 0 ? w.uniform(1.5, 2.5) : w.uniform(2.0, 3.0);
            double distance = radius + gap + next;
            int nextFeet = feet + drop;
            double rho;
            if (lastCap) {
                rho = 1.0 - next;
            } else {
                double current = cr - voidRadius.applyAsDouble(feet);
                rho = Math.max(-next - 60.0, Math.min(1.0 - next, current + w.uniform(-0.6, 0.6) * distance));
            }
            double nr = w.r(nextFeet, rho);
            double dq = nr - cr;
            if (Math.abs(dq) > distance * 0.9) {
                nr = cr + Math.signum(dq) * distance * 0.9;
                dq = nr - cr;
            }
            double ds = Math.sqrt(distance * distance - dq * dq);
            double na = ca + w.sigma * ds / ((cr + nr) / 2.0);
            passage.pieces.add(cap(w, na, nr, nextFeet, next));
            passage.nodes.add(new Node(na, nr, nextFeet, Type.CAPS));
            passage.length += distance;
            ca = na;
            cr = nr;
            feet = nextFeet;
            radius = next;
        }
        int endD = feet + w.between(0, 1);
        double endA = ca + w.sigma * (radius + 3.0) / cr;
        double endR = w.r(endD, 1.0);
        passage.pieces.add(new WalkPiece(ca, cr, feet, endA, endR, endD, 3, 4, 2, RoutePart.FLOOR, 0, false));
        passage.nodes.add(new Node(endA, endR, endD, Type.CAPS));
        passage.length += radius + 3.0;
        return passage;
    }

    private DiscPiece cap(Walker w, double a, double r, int feet, double radius) {
        int rows = radius > 10 ? 2 : 1;
        return new DiscPiece(frame, a, r, feet, radius, rows, RoutePart.CAP, RoutePart.STEM, feet + rows + 1,
                feet + rows + w.between(15, 40));
    }

    /** A hollow mushroom stem in front of the wall, climbed down from the inside. */
    private Passage hollowStem(Walker w, int drop) {
        return hollowStem(w, drop, 7.0);
    }

    private Passage hollowStem(Walker w, int drop, double along) {
        Passage passage = new Passage(Type.HOLLOW_STEM);
        Node from = w.at;
        double a = from.a() + w.sigma * along / from.r();
        double r = w.r(from.d(), -6.0);
        HollowStemPiece stem = new HollowStemPiece(frame, a, r, from.d(), from.d() + drop);
        double ca = frame.angle(stem.cx, stem.cz);
        double cr = frame.radius(stem.cx, stem.cz);
        // In and out through the door on the wall side, straight along the axis for 4 blocks.
        int doorX = stem.cx - 6 * stem.lx;
        int doorZ = stem.cz - 6 * stem.lz;
        double da = frame.angle(doorX, doorZ);
        double dr = frame.radius(doorX, doorZ);
        int bottom = from.d() + drop;
        passage.pieces.add(new WalkPiece(from.a(), from.r(), from.d(), da, dr, from.d(), 3, 4, 2, RoutePart.FLOOR, 0, false));
        passage.pieces.add(stem);
        passage.pieces.add(new WalkPiece(da, dr, from.d(), ca, cr, from.d(), 1, 4, 2, RoutePart.FLOOR, 0, false));
        passage.pieces.add(new WalkPiece(ca, cr, bottom, da, dr, bottom, 1, 4, 2, RoutePart.FLOOR, 0, false));
        passage.nodes.add(new Node(da, dr, from.d(), Type.HOLLOW_STEM));
        passage.nodes.add(new Node(ca, cr, from.d(), Type.HOLLOW_STEM));
        passage.nodes.add(new Node(ca, cr, bottom, Type.HOLLOW_STEM));
        passage.nodes.add(new Node(da, dr, bottom, Type.HOLLOW_STEM));
        int endD = bottom + w.between(0, 1);
        double endA = da + w.sigma * 8.0 / dr;
        double endR = w.r(endD, 1.0);
        passage.pieces.add(new WalkPiece(da, dr, bottom, endA, endR, endD, 3, 4, 2, RoutePart.FLOOR, 0, false));
        passage.nodes.add(new Node(endA, endR, endD, Type.HOLLOW_STEM));
        passage.length = 20.0;
        return passage;
    }

    // ---------------------------------------------------------------- fitting

    /** What made the last {@link #fits} fail, for fault reports. */
    private String blocker = "";

    private boolean fits(Walker w, Passage passage) {
        if (!passage.type.radial() && !passage.junction && w.turn + Math.abs(passage.end().a() - w.at.a()) > Math.PI / 2 - 0.02) {
            blocker = "quarter turn";
            return false;
        }
        for (int index = 0; index < passage.pieces.size(); index++) {
            RoutePiece piece = passage.pieces.get(index);
            // Only the first piece, which starts where the previous passage ends, may run into it.
            boolean strict = w.strict || index > 0;
            boolean isolated = piece.isolated;
            List<double[]> hull = piece.hull();
            if (!passage.junction) {
                for (double[] box : hull) {
                    double lo = w.chain.lo + SECTOR_MARGIN / box[2];
                    double hi = w.chain.hi - SECTOR_MARGIN / box[2];
                    if (box[0] < lo || box[1] > hi) {
                        blocker = "sector";
                        return false;
                    }
                }
            }
            List<Integer> shared = passage.junction ? atJunction.get(w.chain.target) : null;
            for (double[] box : hull) {
                if (box[5] >= AbyssShape.FLOOR_TOP || box[2] < 8.0) {
                    return false;
                }
                for (int bucket = Math.floorDiv((int) box[4] - 1, 32); bucket <= Math.floorDiv((int) box[5] + 1, 32); bucket++) {
                    List<Integer> ids = buckets.get(bucket);
                    if (ids == null) {
                        continue;
                    }
                    for (int id : ids) {
                        // Camp rooms have an inset hull already: no extra margin around them.
                        boolean room = pieces.get(id).isolated;
                        boolean exempt = !isolated && !strict && w.exempt.contains(id);
                        boolean nearOnly = !isolated && (w.exemptNear.contains(id) || (shared != null && shared.contains(id))
                                || (strict && w.exempt.contains(id)));
                        for (double[] other : hulls.get(id)) {
                            if ((room ? overlaps(box, other) : intersects(box, other)) && !exempt
                                    && !(nearOnly && (near(other, w.at, 3.0) || (shared != null && near(other, w.chain.target, 10.0))))) {
                                blocker = pieces.get(id).getClass().getSimpleName() + " d " + pieces.get(id).dLo + ".." + pieces.get(id).dHi
                                        + (exempt ? " (exempt)" : "") + " vs " + piece.getClass().getSimpleName();
                                return false;
                            }
                        }
                    }
                }
            }
        }
        return true;
    }

    private static boolean near(double[] box, Node node, double blocks) {
        double pad = blocks / node.r();
        return node.a() >= box[0] - pad && node.a() <= box[1] + pad && node.r() >= box[2] - blocks && node.r() <= box[3] + blocks
                && node.d() >= box[4] - 4 - JUNCTION_LADDER && node.d() <= box[5] + 4 + JUNCTION_LADDER;
    }

    private static boolean overlaps(double[] a, double[] b) {
        return a[0] <= b[1] && b[0] <= a[1] && a[2] <= b[3] && b[2] <= a[3] && a[4] <= b[5] && b[4] <= a[5];
    }

    private static boolean intersects(double[] a, double[] b) {
        double pad = 1.0 / Math.max(8.0, Math.min(a[2], b[2]));
        return a[0] - pad <= b[1] && b[0] - pad <= a[1]
                && a[2] - 1.0 <= b[3] && b[2] - 1.0 <= a[3]
                && a[4] - 1.0 <= b[5] && b[4] - 1.0 <= a[5];
    }

    private void commit(Walker w, Passage passage) {
        List<Integer> ids = new ArrayList<>();
        for (RoutePiece piece : passage.pieces) {
            int id = pieces.size();
            if (!piece.worldBoxSet) {
                frame.worldBox(piece);
            }
            piece.passage = passage.type;
            pieces.add(piece);
            List<double[]> hull = piece.hull();
            hulls.add(hull);
            int lo = Integer.MAX_VALUE;
            int hi = Integer.MIN_VALUE;
            for (double[] box : hull) {
                lo = Math.min(lo, (int) box[4]);
                hi = Math.max(hi, (int) box[5]);
            }
            for (int bucket = Math.floorDiv(lo, 32); bucket <= Math.floorDiv(hi, 32); bucket++) {
                buckets.computeIfAbsent(bucket, k -> new ArrayList<>()).add(id);
            }
            ids.add(id);
        }
        Node start = w.at;
        Node end = passage.end();
        int layer = layer(start.d());
        w.chain.walked[layer] += passage.length;
        w.chain.nodes.addAll(passage.nodes);
        w.chain.passages.add(passage.type);
        if (passage.type.radial()) {
            w.turn = 0.0;
        } else {
            w.turn += Math.abs(end.a() - start.a());
        }
        w.last = passage.type;
        // A short passage leaves the walker close to the one before it: that one only near the walker.
        w.exemptNear = new ArrayList<>(w.exempt);
        w.exempt = ids;
        w.at = end;
    }
}
