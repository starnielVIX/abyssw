package fr.abysse.worldgen.shape;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;

/**
 * The ways down layer 1, planned once per world over the terraces of {@link EdgeTerrain}.
 *
 * <p>Network. The {@value RoutePlanner#TRAILHEADS} trailheads of Orth lead into galleries cut in the rock under
 * the town; two by two they meet and come out on the first floor of the bowl, where the {@value #MAINS} main ways
 * start, one per quarter of the circle. A main way goes down terrace by terrace: it walks along a floor (a trodden
 * path, broken fences and lanterns on the void side), then goes down to the floor below by one of four means, never
 * the same twice in a row: a ladder, a fixed rope, stairs (switchbacks cut into the face, or a stair tunnel) or a cave
 * (switchbacks inside the rock, a pit or a ladder chimney through a shelf, or a sloping tunnel). Where a floor is a
 * shelf over an alcove the floor below lies under it, and the ladder or rope goes through the shelf. It turns back on
 * every floor (no circling round the shaft) and ends on the merge point of layer 2 of its quarter. Its walks are
 * steered so that the whole descent takes about {@value #TARGET_SECONDS} s at a walking pace. At set depths two
 * neighbouring ways head for their common edge and a gallery joins them; camps are cut into the back walls about
 * every {@value #CAMP_SPACING} m, a sign marks the limit of the red whistle at {@value #LIMIT_DEPTH} m. Then every
 * cliff of more than 15 m gets a ladder, a rope, stairs or a cave every {@value #FILLER_SPACING} blocks or so along
 * its edge, so that nobody on a terrace is ever stuck.
 */
final class EdgeRoutes {
    static final int MAINS = 4;
    /** Walking pace on paths and stairs (blocks a second). */
    static final double WALK_SPEED = 4.3;
    /** Going down a ladder or a rope (blocks a second). */
    static final double CLIMB_SPEED = 3.0;
    static final double TARGET_SECONDS = 2000.0;
    static final int LIMIT_DEPTH = 550;
    static final int CAMP_SPACING = 300;
    /** Largest gap between two ways down along the edge of a cliff. */
    static final double FILLER_SPACING = 120.0;
    /** Cliffs at least this high must have a way down near every point of their edge. */
    static final int TALL_CLIFF = 15;
    private static final double STEP = 6.0;
    /** Blocks kept free between a main way and the edge of its quarter. */
    private static final double QUARTER_MARGIN = 16.0;
    /** Where two neighbouring ways meet and a gallery joins them: {depth, first way of the pair}. */
    private static final int[][] MEETINGS = {{400, 0}, {400, 2}, {700, 1}, {950, 0}, {950, 2}};

    /** How a way gets from one point to the next. */
    enum Means {
        PATH, LADDER, ROPE, STAIRS, CAVE, GALLERY, ENTRY;

        boolean vertical() {
            return this == LADDER || this == ROPE || this == STAIRS || this == CAVE;
        }
    }

    /** A point where the feet stand on a way, reached by {@code means}. */
    record Step(double a, double r, int d, Means means) {
    }

    /** A way down a cliff: its top (feet on the floor above), its foot, how, and on which main way (-1: no main way). */
    record Descent(int x, int top, int z, int bottom, Means means, int route) {
    }

    final List<RoutePiece> pieces = new ArrayList<>();
    final List<List<Step>> mains = new ArrayList<>();
    final List<List<Step>> entries = new ArrayList<>();
    final List<Descent> descents = new ArrayList<>();
    /** Camps {x, d, z, main way}. */
    final List<int[]> camps = new ArrayList<>();
    /** Limit signs {x, d, z, main way}. */
    final List<int[]> limits = new ArrayList<>();
    /** Galleries between main ways {route a, route b, x a, d a, z a, x b, d b, z b}. */
    final List<int[]> galleries = new ArrayList<>();
    /** Walking time from the trailheads to the end of each main way, in seconds (the longer of its two entries). */
    final double[] seconds = new double[MAINS];
    /** Where a rule had to be broken (expected empty). */
    final List<String> faults = new ArrayList<>();

    private final Terraces edge;
    /** Depth where the ways start (time 0 of the pace). */
    private final int startDepth;
    /** Walking time steered for, from the start to the last floor. */
    private final double targetSeconds;
    /** Layer 1: entries from the trailheads, meetings and galleries, the red whistle limit. Else the plateaus of layer 2. */
    private final boolean layer1;
    /** Whether the main ways end with a walk to a target node (layer 1, and the rings at the bottom of layer 2). */
    private boolean finishes;
    private final Frame frame;
    private final long seed;
    private final Map<Long, List<RoutePiece>> grid = new HashMap<>();

    EdgeRoutes(long seed, EdgeTerrain edge, Frame frame, RoutePlanner.Node[] trailheads, RoutePlanner.Node[] j2) {
        this.seed = seed;
        this.edge = edge;
        this.frame = frame;
        this.startDepth = AbyssRoutes.START_DEPTH;
        this.targetSeconds = TARGET_SECONDS;
        this.layer1 = true;
        this.finishes = true;
        double quarter = Math.PI / 2.0;
        double[] entrySeconds = new double[MAINS];
        for (int k = 0; k < MAINS; k++) {
            mains.add(new ArrayList<>());
        }
        long t0 = System.nanoTime();
        for (int k = 0; k < MAINS; k++) {
            RoutePlanner.Node target = j2[k];
            Step merge = mergePoint(target.a());
            if (merge == null) {
                faults.add("no first floor for way " + (k + 1));
                merge = new Step(target.a(), 520, 100, Means.ENTRY);
            }
            entrySeconds[k] = entries(k, trailheads[2 * k], trailheads[2 * k + 1], merge);
            double lo = -Math.PI + k * quarter;
            Walker walker = new Walker(k, lo + QUARTER_MARGIN / 480.0, lo + quarter - QUARTER_MARGIN / 480.0, merge, entrySeconds[k]);
            main(walker, target);
            seconds[k] = walker.time;
        }
        long t1 = System.nanoTime();
        galleries();
        long t2 = System.nanoTime();
        fillers();
        long t3 = System.nanoTime();
        timing = String.format("mains %d ms, galleries %d ms, fillers %d ms", (t1 - t0) / 1000000, (t2 - t1) / 1000000, (t3 - t2) / 1000000);
    }

    /**
     * The ways down the plateaus of layer 2: one main way per quarter from each node at the top of the layer, down to
     * the last floor (the rim of the neck), steered to take about {@code seconds}; then ways down everywhere.
     */
    EdgeRoutes(long seed, Terraces terraces, Frame frame, RoutePlanner.Node[] starts, double pace, FunnelTerrain funnel,
            int[][] landings, RoutePlanner.Node[] targets) {
        this.seed = seed;
        this.edge = terraces;
        this.frame = frame;
        this.startDepth = starts[0].d();
        this.targetSeconds = pace;
        this.layer1 = false;
        this.finishes = targets != null;
        double quarter = Math.PI / 2.0;
        long t0 = System.nanoTime();
        for (int k = 0; k < MAINS; k++) {
            mains.add(new ArrayList<>());
            entries.add(new ArrayList<>());
        }
        for (int k = 0; k < MAINS; k++) {
            double lo = -Math.PI + k * quarter;
            Step start = new Step(starts[k].a(), starts[k].r(), starts[k].d(), Means.ENTRY);
            Walker walker = new Walker(k, lo + QUARTER_MARGIN / 300.0, lo + quarter - QUARTER_MARGIN / 300.0, start, 0);
            if (targets != null) {
                // Down the rings of ledges to the node where layer 3 begins.
                main(walker, targets[k]);
                if (walker.feet != targets[k].d()) {
                    faults.add("way " + (k + 1) + ": stops at d " + walker.feet + " above its node");
                }
                seconds[k] = walker.time;
                continue;
            }
            RoutePlanner.Node rim = landings[k] == null ? null : rimTarget(landings[k], funnel);
            main(walker, rim);
            if (landings[k] == null) {
                faults.add("way " + (k + 1) + ": no chain of clumps below");
            } else if (rim == null) {
                faults.add("way " + (k + 1) + ": no rim above its first clump");
            } else if (!onLastFloor(walker) || !(neck(walker, landings[k], funnel) || alongRim(walker, landings[k]) && neck(walker, landings[k], funnel))) {
                faults.add("way " + (k + 1) + ": no way through the neck to the first clump");
            }
            seconds[k] = walker.time;
        }
        long t1 = System.nanoTime();
        fillers();
        long t2 = System.nanoTime();
        timing = String.format("mains %d ms, fillers %d ms", (t1 - t0) / 1000000, (t2 - t1) / 1000000);
    }

    String timing = "";

    // ---------------------------------------------------------------- layer 2: through the neck

    /** The point of the rim (last floor) above a landing on the first clump of a chain, or null. */
    private RoutePlanner.Node rimTarget(int[] landing, FunnelTerrain funnel) {
        double a = frame.angle(landing[0], landing[2]);
        int rim = funnel.rimTop(frame.blockX(a, 175), frame.blockZ(a, 175));
        return new RoutePlanner.Node(a, 175, rim - 1, RoutePlanner.Type.LEDGE);
    }

    /**
     * From the rim down to the first clump of the inverted forest: a stair tunnel (or a cave when the last way down was
     * stairs) into the wall of the neck, out to the radius of the clump and down in switchbacks inside the rock, a ladder
     * in a shaft down to the ceiling of the cavern, then a rope from the ceiling onto the clump.
     */
    private boolean neck(Walker w, int[] landing, FunnelTerrain funnel) {
        int x = landing[0];
        int z = landing[2];
        int ceiling = funnel.column(x, z).cavernTop();
        if (ceiling < 0) {
            return false;
        }
        double ar = frame.angle(x, z);
        double rr = frame.radius(x, z);
        Means tunnel = w.last == Means.STAIRS ? Means.CAVE : Means.STAIRS;
        RoutePlanner.Type type = tunnel == Means.STAIRS ? RoutePlanner.Type.STAIRS : RoutePlanner.Type.TUNNEL;
        int foot = ceiling - 14;
        int drop = foot - w.feet;
        if (drop < 8) {
            return false;
        }
        double[] leans = {0.0, 6.0, -6.0, 15.0, -15.0, 30.0, -30.0};
        for (int attempt = 0; attempt < 90; attempt++) {
            int k = attempt % 6;
            // A second round lets the first leg pass within 5 blocks of where it leaves the rim; the last one does not
            // look at it at all (a way through the neck is needed whatever it costs).
            neckRoom = attempt < 42 ? 6.25 : attempt < 84 ? 25.0 : -1.0;
            // Out from the rim straight, else leaning 6, 15 or 30 blocks one way or the other (away from the path it came by).
            double lean = (attempt >= 84 ? 0.0 : leans[(attempt % 42) / 6]) / w.r;
            if (w.a + lean < w.lo || w.a + lean > w.hi) {
                // Pieces never cross the edge of the way's quarter (nor wrap round at ±π).
                continue;
            }
            double rz = Math.max(212.0, rr - 22.0 - k * 5.0);
            int side = (k % 2 == 0) == (RoutePiece.wrap(w.a - ar) > 0) ? 1 : -1;
            double swing = 20.0 / rz;
            // Corners of the way: out from the rim, along to the switchbacks, back and forth, then to the shaft.
            List<double[]> corners = new ArrayList<>();
            corners.add(new double[] {w.a, w.r});
            corners.add(new double[] {w.a + lean, rz});
            double length = (rz - w.r) + Math.abs(RoutePiece.wrap(ar + side * swing - w.a)) * rz;
            corners.add(new double[] {ar + side * swing, rz});
            double last = Math.hypot(rr - rz, swing * rz);
            int legs = 0;
            while ((length + legs * 40.0 + last) * 0.8 < drop && legs < 12) {
                legs++;
            }
            for (int l = 1; l <= legs; l++) {
                double r = rz + (l % 2) * 4.0;
                double[] prev = corners.get(corners.size() - 1);
                corners.add(new double[] {prev[0], r});
                corners.add(new double[] {ar + side * (l % 2 == 1 ? -swing : swing), r});
            }
            corners.add(new double[] {ar, rr});
            double total = 0;
            for (int c = 1; c < corners.size(); c++) {
                total += length(corners.get(c - 1)[0], corners.get(c - 1)[1], corners.get(c)[0], corners.get(c)[1]);
            }
            List<RoutePiece> list = new ArrayList<>();
            double walked = 0;
            int d0 = w.feet;
            int[] depths = new int[corners.size()];
            depths[0] = w.feet;
            for (int c = 1; c < corners.size(); c++) {
                double[] p = corners.get(c - 1);
                double[] q = corners.get(c);
                double len = length(p[0], p[1], q[0], q[1]);
                walked += len;
                int d1 = c == corners.size() - 1 ? foot : w.feet + (int) Math.round(drop * walked / total);
                if (len >= 0.5) {
                    walks(list, p[0], p[1], d0, q[0], q[1], d1, 2, type);
                }
                d0 = d1;
                depths[c] = d1;
            }
            double[] out = outward(x, z);
            LadderPiece ladder = new LadderPiece(frame, x, z, (int) out[0], (int) out[1], foot, ceiling - 1, true);
            RopePiece rope = new RopePiece(frame, x, z, x, z, ceiling - 2, landing[1], false);
            if (list.size() < 2 || !inRock(list, funnel, w.feet + 4) || !solidColumn(x, z, foot + 1, ceiling - 1) || cutsFloor(list.subList(1, list.size()), w) || !layer1 && firstCuts(list, w)) {
                continue;
            }
            // The first piece leaves the end of the walk along the rim: it may touch it.
            boolean clear = true;
            for (RoutePiece piece : list.subList(1, list.size())) {
                clear &= !hits(piece);
            }
            if (!clear || hits(ladder) || hits(rope)) {
                continue;
            }
            list.add(ladder);
            list.add(rope);
            commit(list);
            w.time += total / WALK_SPEED + (landing[1] - foot) / CLIMB_SPEED;
            for (int c = 1; c < corners.size() - 1; c++) {
                w.steps.add(new Step(corners.get(c)[0], corners.get(c)[1], depths[c], tunnel));
            }
            w.moveTo(ar, rr, foot, tunnel);
            w.moveTo(ar, rr, ceiling - 1, Means.LADDER);
            w.moveTo(ar, rr, landing[1], Means.ROPE);
            w.last = Means.ROPE;
            descents.add(new Descent(frame.blockX(corners.get(0)[0], corners.get(0)[1]), d0 - drop, frame.blockZ(corners.get(0)[0], corners.get(0)[1]),
                    foot, tunnel, w.route));
            descents.add(new Descent(x, foot, z, ceiling - 1, Means.LADDER, w.route));
            descents.add(new Descent(x, ceiling - 1, z, landing[1], Means.ROPE, w.route));
            return true;
        }
        return false;
    }

    /** Whether the first leg of the way down the neck cuts a floor further than 5 blocks from where it leaves the rim. */
    private boolean firstCuts(List<RoutePiece> list, Walker w) {
        if (neckRoom < 0) {
            return false;
        }
        startRoom = neckRoom;
        rockFloors = true;
        boolean cuts = cutsFloor(list.subList(0, 1), w);
        rockFloors = false;
        startRoom = 6.25;
        return cuts;
    }

    /** Walks along the rim towards the angle of a landing (when the way down the neck from afar found no room). */
    private boolean alongRim(Walker w, int[] landing) {
        double ar = frame.angle(landing[0], landing[2]);
        double before = Math.abs(RoutePiece.wrap(ar - w.a));
        for (int legs = 0; legs < 8 && Math.abs(RoutePiece.wrap(ar - w.a)) * w.r > 25; legs++) {
            w.sigma = RoutePiece.wrap(ar - w.a) > 0 ? 1 : -1;
            if (walkOn(w, Math.min(120.0, Math.abs(RoutePiece.wrap(ar - w.a)) * w.r - 15)) < STEP) {
                break;
            }
        }
        return Math.abs(RoutePiece.wrap(ar - w.a)) < before - 0.02;
    }

    /** Unit step from (x, z) away from the axis, along the larger of the two axes. */
    private double[] outward(int x, int z) {
        double ox = x + 0.5 - frame.centerX();
        double oz = z + 0.5 - frame.centerZ();
        return Math.abs(ox) > Math.abs(oz) ? new double[] {Math.signum(ox), 0} : new double[] {0, Math.signum(oz)};
    }

    /** Whether the rock column (x, z) is whole from row d0 to d1. */
    private boolean solidColumn(int x, int z, int d0, int d1) {
        for (int d = d0; d <= d1; d++) {
            if (!edge.solid(x, d, z)) {
                return false;
            }
        }
        return true;
    }

    /** Whether the walks, below row {@code from}, keep a roof of rock over their headroom and stay out of the cavern. */
    private boolean inRock(List<RoutePiece> list, FunnelTerrain funnel, int from) {
        for (RoutePiece piece : list) {
            if (!(piece instanceof WalkPiece walk)) {
                continue;
            }
            int[] mid = {(walk.x0 + walk.x1) / 2, (walk.z0 + walk.z1) / 2};
            int feet = (walk.dLo + walk.dHi) / 2;
            if (feet < from) {
                continue;
            }
            if (!solid(frame.angle(mid[0], mid[1]), frame.radius(mid[0], mid[1]), feet - 3)) {
                return false;
            }
            int top = funnel.column(mid[0], mid[1]).cavernTop();
            if (top >= 0 && feet > top - 8) {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- probes

    private boolean solid(double a, double r, int d) {
        return edge.solid(frame.blockX(a, r), d, frame.blockZ(a, r));
    }

    /** Top rock row of a floor in rows [from, to]: rock with two rows of air above it, or MIN_VALUE. */
    private int surface(double a, double r, int from, int to) {
        int x = frame.blockX(a, r);
        int z = frame.blockZ(a, r);
        for (int d = Math.max(from, 2); d <= to; d++) {
            if (edge.solid(x, d, z) && !edge.solid(x, d - 1, z) && !edge.solid(x, d - 2, z)) {
                return d;
            }
        }
        return Integer.MIN_VALUE;
    }

    /** First rock row of the column at or below {@code from}, within {@code max} rows, or MIN_VALUE. */
    private int floorBelow(int x, int z, int from, int max) {
        for (int d = from; d <= from + max && d < edge.end(); d++) {
            if (edge.solid(x, d, z)) {
                return d;
            }
        }
        return Integer.MIN_VALUE;
    }

    /** Front edge of the floor whose top row is {@code row}, walking inward from a point on it. */
    private double frontOf(double a, double r, int row) {
        double q = r;
        int g = row;
        for (int i = 0; i < 160 && q > edge.shaft(row); i++) {
            int next = surface(a, q - 0.5, g - 2, g + 2);
            if (next == Integer.MIN_VALUE || Math.abs(next - row) > 3) {
                break;
            }
            g = next;
            q -= 0.5;
        }
        return q;
    }

    /** Back of the floor (where rock comes back at the feet or head row), at most {@code max} blocks out. */
    private double backOf(double a, double r, int feet, double max) {
        double q = r;
        int g = feet + 1;
        while (q < r + max) {
            int next = surface(a, q + 0.5, g - 2, g + 2);
            if (next == Integer.MIN_VALUE || Math.abs(next - feet - 1) > 3) {
                break;
            }
            g = next;
            q += 0.5;
        }
        return q;
    }

    /**
     * A place to stand on the floor at angle {@code a} near radius {@code r} and feet depth {@code feet}
     * (within {@code tol} rows): {r, feet, front, back}, or null. The path keeps a few blocks off the edge.
     */
    private double[] stand(double a, double r, int feet, int tol) {
        for (int k = 0; k < 9; k++) {
            double rr = r + ((k + 1) / 2) * 2.0 * (k % 2 == 1 ? 1 : -1);
            int g = surface(a, rr, feet + 1 - tol, feet + 1 + tol);
            if (g == Integer.MIN_VALUE) {
                continue;
            }
            double front = frontOf(a, rr, g);
            double back = backOf(a, rr, g - 1, 14);
            if (back - front < 3.0) {
                continue;
            }
            double off = Math.max(1.5, Math.min(5.0, (back - front) * 0.4));
            double pr = Math.min(front + off, back - 1.5);
            int g2 = surface(a, pr, g - 2, g + 2);
            if (g2 == Integer.MIN_VALUE) {
                continue;
            }
            return new double[] {pr, g2 - 1, front, back};
        }
        return null;
    }

    // ---------------------------------------------------------------- pieces

    private WalkPiece walk(double a0, double r0, int d0, double a1, double r1, int d1, double width, RoutePlanner.Type type) {
        WalkPiece piece = new WalkPiece(a0, r0, d0, a1, r1, d1, width, 3, 1, RoutePart.FLOOR, 0, false);
        piece.passage = type;
        frame.worldBox(piece);
        return piece;
    }

    /** A long walk cut into pieces of about 8 blocks (small boxes for the collision checks). */
    private void walks(List<RoutePiece> list, double a0, double r0, int d0, double a1, double r1, int d1, double width, RoutePlanner.Type type) {
        int n = Math.max(1, (int) Math.ceil(length(a0, r0, a1, r1) / 8.0));
        for (int i = 0; i < n; i++) {
            double t0 = i / (double) n;
            double t1 = (i + 1) / (double) n;
            WalkPiece piece = walk(a0 + (a1 - a0) * t0, r0 + (r1 - r0) * t0, (int) Math.round(d0 + (d1 - d0) * t0),
                    a0 + (a1 - a0) * t1, r0 + (r1 - r0) * t1, (int) Math.round(d0 + (d1 - d0) * t1), width, type);
            piece.stretch(i, n);
            list.add(piece);
        }
    }

    private static double length(double a0, double r0, double a1, double r1) {
        double s = (a1 - a0) * (r0 + r1) / 2.0;
        return Math.sqrt(s * s + (r1 - r0) * (r1 - r0));
    }

    private void commit(List<RoutePiece> list) {
        for (RoutePiece piece : list) {
            pieces.add(piece);
            for (int cx = (piece.x0 - 2) >> 4; cx <= (piece.x1 + 2) >> 4; cx++) {
                for (int cz = (piece.z0 - 2) >> 4; cz <= (piece.z1 + 2) >> 4; cz++) {
                    grid.computeIfAbsent(((long) cx << 32) ^ (cz & 0xFFFFFFFFL), k -> new ArrayList<>()).add(piece);
                }
            }
        }
    }

    /** Whether a new piece would run into a piece already planned, except those whose box holds a spared point. */
    private boolean hits(RoutePiece piece, int[]... spared) {
        for (int cx = (piece.x0 - 2) >> 4; cx <= (piece.x1 + 2) >> 4; cx++) {
            for (int cz = (piece.z0 - 2) >> 4; cz <= (piece.z1 + 2) >> 4; cz++) {
                List<RoutePiece> list = grid.get(((long) cx << 32) ^ (cz & 0xFFFFFFFFL));
                if (list == null) {
                    continue;
                }
                for (RoutePiece other : list) {
                    if (other.x0 > piece.x1 + 2 || other.x1 < piece.x0 - 2 || other.z0 > piece.z1 + 2 || other.z1 < piece.z0 - 2
                            || other.dLo > piece.dHi + 2 || other.dHi < piece.dLo - 2) {
                        continue;
                    }
                    if (touches(piece, other, spared)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Whether a new passage would open air or hang a rope through a floor of a planned piece (air or rope both at
     * the floor and under it, so nothing is left to stand on), except under the feet of the walker where it steps
     * off (within 2.5 blocks, below its feet).
     */
    /** Pieces {@link #cutsFloor} ignores. */
    private Set<RoutePiece> spared = Set.of();

    /** Squared distance around the walker within which a new passage may open below the feet (it steps off there). */
    private double startRoom = 6.25;
    private double neckRoom = 6.25;
    /** Whether a new passage must also spare the rock a path walks on (the first leg down the neck). */
    private boolean rockFloors;

    private boolean cutsFloor(List<RoutePiece> list, Walker w) {
        int sx = frame.blockX(w.a, w.r);
        int sz = frame.blockZ(w.a, w.r);
        for (RoutePiece piece : list) {
            for (int x = piece.x0; x <= piece.x1; x++) {
                for (int z = piece.z0; z <= piece.z1; z++) {
                    List<RoutePiece> near = grid.get(((long) (x >> 4) << 32) ^ ((z >> 4) & 0xFFFFFFFFL));
                    if (near == null) {
                        continue;
                    }
                    double r = frame.radius(x, z);
                    double a = frame.angle(x, z);
                    boolean start = (x - sx) * (x - sx) + (z - sz) * (z - sz) <= startRoom;
                    for (int d = piece.dLo; d <= piece.dHi; d++) {
                        RoutePart own = piece.part(x, d, z, r, a);
                        if (!open(own) || !open(piece.part(x, d + 1, z, r, a)) || start && d > w.feet) {
                            continue;
                        }
                        for (RoutePiece other : near) {
                            if (spared.contains(other)) {
                                continue;
                            }
                            RoutePart there = other.containsWorld(x, d, z) ? other.part(x, d, z, r, a) : RoutePart.NONE;
                            if (there == RoutePart.FLOOR || there == RoutePart.PLANKS || there == RoutePart.CAP) {
                                return true;
                            }
                            // Layer 2: nor through the rock a path walks on (a tunnel's floor is the rock itself).
                            if (rockFloors && there == RoutePart.NONE && other.containsWorld(x, d - 1, z)
                                    && open(other.part(x, d - 1, z, r, a))) {
                                return true;
                            }
                        }
                    }
                }
            }
        }
        return false;
    }

    /** Air or a rope: nothing to stand on. */
    private static boolean open(RoutePart part) {
        return part == RoutePart.AIR || part == RoutePart.ROPE || part == RoutePart.WORN_ROPE;
    }

    /** The camp rooms planned so far: no later passage may touch one. */
    private final List<RoomPiece> rooms = new ArrayList<>();

    /**
     * Whether a piece would reach the fringe of the shell (the rock behind the terraces is only so thick) or touch
     * a camp room.
     */
    private boolean tooDeep(List<RoutePiece> list) {
        for (RoutePiece piece : list) {
            for (RoomPiece room : rooms) {
                if (room != piece && room.x0 <= piece.x1 + 1 && room.x1 >= piece.x0 - 1 && room.z0 <= piece.z1 + 1
                        && room.z1 >= piece.z0 - 1 && room.dLo <= piece.dHi + 1 && room.dHi >= piece.dLo - 1
                        && touches(piece, room)) {
                    return true;
                }
            }
            for (int d = Math.max(0, piece.dLo); d <= piece.dHi; d += 2) {
                if (piece.rHi > edge.maxWall(d) + AbyssShape.EDGE_ROCK - AbyssShape.SHELL_FRINGE - 3) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether the two pieces put something at the same block or at two blocks side by side. */
    private boolean touches(RoutePiece p, RoutePiece q, int[]... spared) {
        int x0 = Math.max(p.x0, q.x0 - 1);
        int x1 = Math.min(p.x1, q.x1 + 1);
        int z0 = Math.max(p.z0, q.z0 - 1);
        int z1 = Math.min(p.z1, q.z1 + 1);
        int d0 = Math.max(p.dLo, q.dLo - 1);
        int d1 = Math.min(p.dHi, q.dHi + 1);
        // Only a path may be met where the new passage opens onto it, never a ladder, rope or room.
        boolean walk = q instanceof WalkPiece;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                double r = frame.radius(x, z);
                double a = frame.angle(x, z);
                for (int d = d0; d <= d1; d++) {
                    RoutePart own = p.part(x, d, z, r, a);
                    if (own == RoutePart.NONE || own == RoutePart.CLEAR || walk && nearAny(x, d, z, spared)) {
                        continue;
                    }
                    for (int nx = Math.max(x - 1, q.x0); nx <= Math.min(x + 1, q.x1); nx++) {
                        for (int nz = Math.max(z - 1, q.z0); nz <= Math.min(z + 1, q.z1); nz++) {
                            for (int nd = Math.max(d - 1, q.dLo); nd <= Math.min(d + 1, q.dHi); nd++) {
                                RoutePart there = q.part(nx, nd, nz, frame.radius(nx, nz), frame.angle(nx, nz));
                                if (there != RoutePart.NONE && there != RoutePart.CLEAR) {
                                    return true;
                                }
                            }
                        }
                    }
                }
            }
        }
        return false;
    }

    /** Cliff edges where no filler way down could be made. */
    int unserved;
    /** The start of a filler: pieces it opens onto there may be touched. */
    private int[] spare;
    /** Whether the block is within 3 blocks (4 rows) of one of the points where a new passage opens onto an old one. */
    private static boolean nearAny(int x, int d, int z, int[]... points) {
        for (int[] p : points) {
            if (Math.abs(p[0] - x) <= 3 && Math.abs(p[2] - z) <= 3 && d <= p[1] + 1 && d >= p[1] - 4) {
                return true;
            }
        }
        return false;
    }

    private boolean hitsAny(List<RoutePiece> list) {
        for (RoutePiece piece : list) {
            if (spare == null ? hits(piece) : hits(piece, spare)) {
                return true;
            }
        }
        return false;
    }

    private int[] block(double a, double r, int d) {
        return new int[] {frame.blockX(a, r), d, frame.blockZ(a, r)};
    }

    // ---------------------------------------------------------------- entries from Orth

    /** Where the two entries of a main way come out: a floor of the bowl at angle {@code a}, within 150 m. */
    private Step mergePoint(double a) {
        for (double r = 470; r < 760; r += 1.0) {
            int g = surface(a, r, 30, 126);
            if (g == Integer.MIN_VALUE) {
                continue;
            }
            double[] s = stand(a, r, g - 1, 1);
            if (s != null && s[3] - s[2] >= 6.0) {
                return new Step(a, s[0], (int) s[1], Means.ENTRY);
            }
        }
        return null;
    }

    /**
     * The galleries from two trailheads to the merge point: down and out into the rock under the town, along the
     * rock behind every wall, then one shared gallery out onto the floor. Returns the walking time of the longer one.
     */
    private double entries(int k, RoutePlanner.Node first, RoutePlanner.Node second, Step merge) {
        int dB = merge.d();
        double rg = edge.maxWall(dB) + 5.0;
        for (int dd = dB - 6; dd <= dB + 1; dd++) {
            rg = Math.min(rg, edge.maxWall(dd) + 12.0);
        }
        double longest = 0;
        List<RoutePiece> list = new ArrayList<>();
        for (RoutePlanner.Node head : new RoutePlanner.Node[] {first, second}) {
            // A stair tunnel in the rock under the town, towards the merge point, never deeper in the rock than the
            // shell allows at its depth; then a gallery behind the first floor to the merge point.
            List<double[]> points = new ArrayList<>();
            double a = head.a();
            double r = head.r();
            int d = head.d();
            points.add(new double[] {a, r, d});
            int dir = merge.a() >= a ? 1 : -1;
            int guard = 0;
            while (d < dB && guard++ < 400) {
                if (Math.abs(merge.a() - a) * r < 8.0) {
                    dir = -dir;
                }
                a += dir * 6.0 / r;
                int from = d;
                d = Math.min(dB, d + 4);
                double room = Double.MAX_VALUE;
                for (int dd = Math.max(0, from - 5); dd <= d + 1; dd++) {
                    room = Math.min(room, edge.maxWall(dd) + 12.0);
                }
                double next = Math.max(head.r() + 6.0, Math.min(rg, room));
                if (r > next + 0.5) {
                    // Come back towards the shaft first, at the depth already reached.
                    points.add(new double[] {points.get(points.size() - 1)[0], next, from});
                }
                r = next;
                points.add(new double[] {a, r, d});
            }
            double length = 0;
            List<Step> steps = new ArrayList<>();
            steps.add(new Step(head.a(), head.r(), head.d(), Means.ENTRY));
            for (int i = 1; i < points.size(); i++) {
                double[] p0 = points.get(i - 1);
                double[] p1 = points.get(i);
                list.add(walk(p0[0], p0[1], (int) p0[2], p1[0], p1[1], (int) p1[2], 3, RoutePlanner.Type.TUNNEL));
                length += length(p0[0], p0[1], p1[0], p1[1]);
            }
            steps.add(new Step(a, r, d, Means.ENTRY));
            if (Math.abs(r - rg) > 0.5) {
                walks(list, a, r, d, a, rg, d, 3, RoutePlanner.Type.TUNNEL);
                length += Math.abs(r - rg);
            }
            walks(list, a, rg, d, merge.a(), rg, dB, 3, RoutePlanner.Type.TUNNEL);
            length += length(a, rg, merge.a(), rg);
            steps.add(new Step(merge.a(), rg, dB, Means.ENTRY));
            steps.add(merge);
            entries.add(steps);
            longest = Math.max(longest, length / WALK_SPEED);
        }
        walks(list, merge.a(), rg, dB, merge.a(), merge.r(), dB, 3, RoutePlanner.Type.TUNNEL);
        commit(list);
        marker(merge.a(), merge.r(), merge.d(), RouteDress.WAY_SIGN, k, -1);
        return longest + length(merge.a(), rg, merge.a(), merge.r()) / WALK_SPEED;
    }

    // ---------------------------------------------------------------- walker

    private final class Walker {
        final int route;
        final double lo;
        final double hi;
        final SplittableRandom random;
        final List<Step> steps;
        double a;
        double r;
        int feet;
        int sigma;
        Means last = Means.ENTRY;
        double time;
        int nextCamp;
        boolean limit;
        /** Number of planned pieces at the start of the previous round (walk + way down) and of this one. */
        int descentMark;
        int loopMark;

        Walker(int route, double lo, double hi, Step start, double time) {
            this.route = route;
            this.lo = lo;
            this.hi = hi;
            this.random = new SplittableRandom(AbyssNoise.mix(seed + 7717L * (route + 1)));
            this.steps = route >= 0 ? mains.get(route) : new ArrayList<>();
            this.a = start.a();
            this.r = start.r();
            this.feet = start.d();
            this.sigma = random.nextBoolean() ? 1 : -1;
            this.time = time;
            this.nextCamp = feet + 120 + random.nextInt(120);
            steps.add(new Step(a, r, feet, Means.PATH));
        }

        void moveTo(double na, double nr, int nf, Means means) {
            a = na;
            r = nr;
            feet = nf;
            steps.add(new Step(a, r, feet, means));
        }
    }

    /** +1 or -1 when the walker is on its way to a meeting with a neighbour way (towards that edge), else 0. */
    private int meeting(Walker w) {
        if (!layer1) {
            return 0;
        }
        for (int[] m : MEETINGS) {
            if (w.feet >= m[0] - 90 && w.feet <= m[0] + 10) {
                if (w.route == m[1]) {
                    return 1;
                }
                if (w.route == m[1] + 1) {
                    return -1;
                }
            }
        }
        return 0;
    }

    /** Expected time at feet depth d for the target pace. */
    private double expected(Walker w, int d) {
        return targetSeconds * (d - startDepth) / (double) (lastFloor(w) - 1 - startDepth);
    }

    /** Whether the walker stands on the last floor (in layer 2 a hill of the rim may raise the feet a few rows). */
    private boolean onLastFloor(Walker w) {
        return w.feet >= lastFloor(w) - 1 - (layer1 ? 0 : 6);
    }

    /** Layer 2: walks on along the floor both ways, trying every means of going down every 12 blocks. */
    private boolean search(Walker w) {
        // Out of a slot or a pocket: straight in towards the shaft along the same floor first.
        // First a few blocks aside, so the new path does not run back under the way down that led into the pocket
        // (its floor would be cut where it is only a few rows higher); only then straight in, passing under it.
        double[] asides = {4.0, -4.0, 6.0, -6.0, 0.0, 0.0};
        for (int pass = 0; pass < asides.length; pass++) {
            double aside = asides[pass];
            double ai = w.a + aside / w.r;
            if (ai < w.lo || ai > w.hi) {
                continue;
            }
            boolean spare = pass == asides.length - 1;
            boolean done = false;
            for (double in = 6; in <= 40 && !done; in += 2) {
                double[] s = stand(ai, w.r - in, w.feet, 2);
                if (s == null || Math.abs((int) s[1] - w.feet) > 2 || s[0] >= w.r - 3) {
                    continue;
                }
                List<RoutePiece> list = new ArrayList<>();
                if (aside != 0.0) {
                    walks(list, w.a, w.r, w.feet, ai, w.r, w.feet, 2, RoutePlanner.Type.LEDGE);
                }
                walks(list, ai, w.r, w.feet, ai, s[0], (int) s[1], 2, RoutePlanner.Type.LEDGE);
                if (spare) {
                    // Last resort: the way down that led into the pocket may be passed under (it ends here anyway).
                    spared = new HashSet<>(pieces.subList(Math.min(w.descentMark, pieces.size()), pieces.size()));
                }
                boolean cuts = cutsFloor(list, w) || tooDeep(list);
                spared = Set.of();
                if (cuts) {
                    continue;
                }
                commit(list);
                w.time += (Math.abs(aside) + w.r - s[0]) / WALK_SPEED;
                w.moveTo(ai, s[0], (int) s[1], Means.PATH);
                done = true;
            }
            if (!done) {
                continue;
            }
            if (stepOut(w) || descend(w)) {
                return true;
            }
            break;
        }
        for (int turn = 0; turn < 2; turn++) {
            for (int i = 0; i < 16; i++) {
                if (walkOn(w, 12.0) < STEP) {
                    break;
                }
                if (stepOut(w) || descend(w)) {
                    return true;
                }
                for (Means means : new Means[] {Means.ROPE, Means.LADDER}) {
                    if (w.last != means && tryDown(w, means, true)) {
                        return true;
                    }
                }
            }
            w.sigma = -w.sigma;
        }
        return false;
    }

    /** Top row of the last floor under the walker. */
    private int lastFloor(Walker w) {
        return edge.lastFloor(frame.blockX(w.a, w.r), frame.blockZ(w.a, w.r));
    }

    private void main(Walker w, RoutePlanner.Node target) {
        int guard = 0;
        while (!onLastFloor(w) && guard++ < 600) {
            w.descentMark = w.loopMark;
            w.loopMark = pieces.size();
            if (target != null && w.feet >= (layer1 ? 1050 : startDepth + (int) ((lastFloor(w) - startDepth) * 0.6))) {
                double toward = target.a() - w.a;
                if (Math.abs(toward) * w.r > 30) {
                    w.sigma = toward > 0 ? 1 : -1;
                }
            }
            // Layer 2 has fewer, broader floors than layer 1: longer walks on each.
            double wanted = Math.max(18.0, Math.min(layer1 ? 220.0 : 360.0, (expected(w, w.feet + 25) - w.time - 12.0) * WALK_SPEED));
            int meet = meeting(w);
            if (meet != 0) {
                // Towards the edge shared with the neighbour way, to meet it there.
                w.sigma = meet;
                double toEdge = (meet > 0 ? w.hi - w.a : w.a - w.lo) * w.r;
                walkOn(w, Math.min(240.0, Math.max(0.0, toEdge - 6.0)));
            } else {
                double walked = walkOn(w, wanted);
                if (walked < STEP) {
                    w.sigma = -w.sigma;
                    walkOn(w, wanted);
                }
            }
            boolean down = stepOut(w) || descend(w);
            for (int tries = 0; !down && tries < 6; tries++) {
                if (walkOn(w, 18.0) < STEP) {
                    w.sigma = -w.sigma;
                    walkOn(w, 18.0);
                }
                down = stepOut(w) || descend(w);
            }
            if (!down && w.last != Means.CAVE) {
                // A pit through a thin shelf counts as a cave when nothing else fits.
                relaxed = true;
                down = column(w, Means.CAVE, false);
                relaxed = false;
            }
            for (Means means : new Means[] {Means.ROPE, Means.LADDER}) {
                if (!down && w.last != means) {
                    // Any drop and any landing, rather than the same means twice.
                    down = tryDown(w, means, true);
                }
            }
            if (!down && !layer1) {
                down = search(w);
            }
            if (!down) {
                down = emergency(w);
            }
            if (!down) {
                faults.add("way " + (w.route + 1) + " stuck at d " + w.feet);
                break;
            }
            w.sigma = -w.sigma;
        }
        if (finishes) {
            finish(w, target);
        }
    }

    private boolean relaxed;

    /** Walks along the floor in direction sigma for about {@code wanted} blocks; returns the length walked. */
    private double walkOn(Walker w, double wanted) {
        double walked = 0;
        boolean flipped = false;
        while (walked < wanted) {
            double na = w.a + w.sigma * STEP / w.r;
            if (na < w.lo || na > w.hi) {
                break;
            }
            double[] s = stand(na, w.r, w.feet, 3);
            if (s == null || Math.abs((int) s[1] - w.feet) > 3) {
                break;
            }
            int nf = (int) s[1];
            WalkPiece piece = walk(w.a, w.r, w.feet, na, s[0], nf, w.feet < edge.wideUntil() ? 3 : 2, RoutePlanner.Type.LEDGE);
            if (!layer1 && w.feet < FunnelTerrain.CEILING && !grounded(piece)) {
                // Layer 2: the rim of the neck is ragged; a step whose middle hangs over the hole stops the walk.
                break;
            }
            if (w.route < 0 && hits(piece)) {
                break;
            }
            if (cutsFloor(List.of(piece), w)) {
                // Right after a way down the path would cut the floor of the one just walked: go the other way.
                if (flipped || walked > 0) {
                    break;
                }
                flipped = true;
                w.sigma = -w.sigma;
                continue;
            }
            commit(List.of(piece));
            w.time += piece.length() / WALK_SPEED;
            walked += piece.length();
            w.moveTo(na, s[0], nf, Means.PATH);
            if (w.route >= 0) {
                if (layer1 && !w.limit && w.feet >= LIMIT_DEPTH) {
                    w.limit = marker(w.a, w.r, w.feet, RouteDress.LIMIT_SIGN, w.route, -1);
                    if (w.limit) {
                        limits.add(new int[] {frame.blockX(w.a, w.r), w.feet, frame.blockZ(w.a, w.r), w.route});
                    }
                }
                if (w.feet >= w.nextCamp && camp(w)) {
                    w.nextCamp = w.feet + CAMP_SPACING - 40 + w.random.nextInt(80);
                }
            }
        }
        return walked;
    }

    /** Whether there is ground (rock) under every block of the centre line of a walk, a row up or down allowed. */
    private boolean grounded(WalkPiece piece) {
        double length = piece.length();
        for (double t = 0.5; t < length; t += 1.0) {
            double u = t / length;
            double a = piece.a0 + u * (piece.a1 - piece.a0);
            double r = piece.r0 + u * (piece.r1 - piece.r0);
            int x = frame.blockX(a, r);
            int z = frame.blockZ(a, r);
            int f = piece.feetAt(u);
            boolean ok = false;
            for (int d = f - 1; d <= f + 2 && !ok; d++) {
                ok = edge.solid(x, d + 1, z) && !edge.solid(x, d, z);
            }
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    /** A sign beside the path, on the side of the back wall. */
    private boolean marker(double a, double r, int feet, RouteDress kind, int route, int info) {
        for (double off : new double[] {1.6, 2.2, -1.6}) {
            int x = frame.blockX(a, r + off);
            int z = frame.blockZ(a, r + off);
            if (edge.solid(x, feet + 1, z) && !edge.solid(x, feet, z) && !edge.solid(x, feet - 1, z)) {
                MarkerPiece piece = new MarkerPiece(frame, x, feet, z, kind, route, info);
                commit(List.of(piece));
                return true;
            }
        }
        return false;
    }

    /** A camp cut into the back wall of the floor (a bed holds the respawn point inside). */
    private boolean camp(Walker w) {
        double back = backOf(w.a, w.r, w.feet, 24);
        if (back - w.r >= 24 || !solid(w.a, back + 1.0, w.feet) || !solid(w.a, back + 7.0, w.feet - 4)) {
            return false;
        }
        List<RoutePiece> list = new ArrayList<>();
        if (back - w.r > 1.5) {
            list.add(walk(w.a, w.r, w.feet, w.a, back, w.feet, 2, RoutePlanner.Type.LEDGE));
        }
        RoomPiece room = new RoomPiece(w.a, back + 3.0, w.feet, 5.0, 3.5, 4, false, true);
        frame.worldBox(room);
        list.add(room);
        if (tooDeep(list) || cutsFloor(list, w) || hits(room, block(w.a, w.r, w.feet))) {
            return false;
        }
        rooms.add(room);
        commit(list);
        camps.add(new int[] {frame.blockX(w.a, back + 3.0), w.feet, frame.blockZ(w.a, back + 3.0), w.route});
        return true;
    }

    // ---------------------------------------------------------------- ways down

    private static final Means[] DOWN = {Means.LADDER, Means.ROPE, Means.STAIRS, Means.CAVE};
    private static final double[] WEIGHT = {1.0, 1.2, 1.4, 0.8};

    /** Goes down the cliff in front of the walker by one of the four means, never the last one again. */
    private boolean descend(Walker w) {
        List<Means> order = new ArrayList<>();
        double[] weights = WEIGHT.clone();
        for (int n = 0; n < DOWN.length; n++) {
            double total = 0;
            for (int i = 0; i < DOWN.length; i++) {
                total += DOWN[i] == w.last || order.contains(DOWN[i]) ? 0 : weights[i];
            }
            if (total <= 0) {
                break;
            }
            double roll = w.random.nextDouble() * total;
            for (int i = 0; i < DOWN.length; i++) {
                double weight = DOWN[i] == w.last || order.contains(DOWN[i]) ? 0 : weights[i];
                if (roll < weight) {
                    order.add(DOWN[i]);
                    break;
                }
                roll -= weight;
            }
        }
        for (Means means : order) {
            if (tryDown(w, means, false)) {
                return true;
            }
        }
        return false;
    }

    /** A low step (1–4 rows) off the front of the floor onto the floor in front: walked, not climbed. */
    private boolean stepOut(Walker w) {
        double front = frontOf(w.a, w.r, w.feet + 1);
        for (double out = 2.5; out <= 6.5; out += 2.0) {
            double[] s = stand(w.a, front - out, w.feet + 3, 2);
            if (s == null || (int) s[1] <= w.feet || (int) s[1] > w.feet + 4 || s[0] >= front) {
                continue;
            }
            List<RoutePiece> list = List.of(walk(w.a, w.r, w.feet, w.a, s[0], (int) s[1], 2, RoutePlanner.Type.LEDGE));
            if (cutsFloor(list, w) || w.route < 0 && hitsAny(list)) {
                continue;
            }
            commit(list);
            w.time += Math.abs(w.r - s[0]) / WALK_SPEED;
            w.moveTo(w.a, s[0], (int) s[1], Means.PATH);
            return true;
        }
        return false;
    }

    /**
     * A cave: a straight tunnel of steps (one row down per block at most) from the floor of the walker to the
     * nearest floor below that it can reach, mostly through the rock.
     */
    private boolean ramp(Walker w, Means means) {
        // Cheap pass: the first floor below at each point, scored by length and by how much of the way is in rock.
        List<double[]> candidates = new ArrayList<>();
        boolean main = w.route >= 0;
        double da0 = main ? 6 : 12;
        double dr = main ? 5 : 8;
        for (double da = -48; da <= 48; da += da0) {
            double a2 = w.a + da / w.r;
            if (a2 < w.lo || a2 > w.hi) {
                continue;
            }
            for (double r2 = edge.shaft(w.feet) + 12; r2 <= w.r + (main ? 130 : 80); r2 += dr) {
                int g = surface(a2, r2, w.feet + 9, w.feet + 70);
                if (g == Integer.MIN_VALUE) {
                    continue;
                }
                int drop = g - 1 - w.feet;
                double length = length(w.a, w.r, a2, r2);
                if (length < drop * 1.05 + 2.0 || length > 140) {
                    continue;
                }
                int inside = 0;
                for (int k = 1; k < 10; k++) {
                    double t = k / 10.0;
                    double a = w.a + (a2 - w.a) * t;
                    double r = w.r + (r2 - w.r) * t;
                    int f = (int) Math.round(w.feet + drop * t);
                    inside += solid(a, r, f - 3) ? 1 : 0;
                }
                if (inside >= 3) {
                    candidates.add(new double[] {length - inside * 6.0, a2, r2, g});
                }
            }
        }
        candidates.sort(java.util.Comparator.comparingDouble(c -> c[0]));
        // Then a place to stand at the far end, for the best few only.
        for (int i = 0; i < Math.min(main ? 40 : 8, candidates.size()); i++) {
            double[] c = candidates.get(i);
            double[] s2 = stand(c[1], c[2], (int) c[3] - 1, 1);
            if (s2 == null) {
                continue;
            }
            int drop = (int) s2[1] - w.feet;
            if (drop < 8 || length(w.a, w.r, c[1], s2[0]) < drop * 1.05) {
                continue;
            }
            List<RoutePiece> list = new ArrayList<>();
            walks(list, w.a, w.r, w.feet, c[1], s2[0], (int) s2[1], 2, RoutePlanner.Type.TUNNEL);
            if (tooDeep(list) || cutsFloor(list, w) || w.route < 0 && hitsAny(list)) {
                continue;
            }
            commit(list);
            descents.add(new Descent(frame.blockX(w.a, w.r), w.feet, frame.blockZ(w.a, w.r), (int) s2[1], means, w.route));
            w.time += length(w.a, w.r, c[1], s2[0]) / WALK_SPEED * 1.3;
            w.last = means;
            w.moveTo(c[1], s2[0], (int) s2[1], means);
            return true;
        }
        return false;
    }

    /** The last resort: a ladder (on a column of rock it brings) down to whatever floor lies in front. */
    private boolean emergency(Walker w) {
        if (tryDown(w, Means.LADDER, true)) {
            faults.add("way " + (w.route + 1) + ": ladder of last resort at d " + w.feet + " (a " + Math.round(w.a * 1000) / 1000.0
                    + ", r " + Math.round(w.r) + ", front " + Math.round(frontOf(w.a, w.r, w.feet + 1)) + ", last " + w.last + ")");
            return true;
        }
        return false;
    }

    private boolean tryDown(Walker w, Means means, boolean anyDrop) {
        return switch (means) {
            case LADDER, ROPE -> column(w, means, anyDrop);
            case STAIRS -> switchback(w, false) || w.route >= 0 && ramp(w, Means.STAIRS);
            case CAVE -> switchback(w, true) || column(w, Means.CAVE, anyDrop) || w.route >= 0 && ramp(w, Means.CAVE);
            default -> false;
        };
    }

    /** Ladder or rope from the edge of the floor straight down to the floor below. */
    private boolean column(Walker w, Means means, boolean anyDrop) {
        int row = w.feet + 1;
        double front = frontOf(w.a, w.r, row);
        double rc = front - 0.6;
        int x = frame.blockX(w.a, rc);
        int z = frame.blockZ(w.a, rc);
        for (int i = 0; i < 4 && edge.solid(x, row, z); i++) {
            rc -= 0.5;
            x = frame.blockX(w.a, rc);
            z = frame.blockZ(w.a, rc);
        }
        if (means != Means.CAVE && !edge.solid(x, row, z) && !edge.solid(x, w.feet, z) && columnAt(w, means, anyDrop, rc, front, false)) {
            return true;
        }
        // Where the floor is a shelf over an alcove, the floor below lies under it: a shaft through the shelf.
        double back = backOf(w.a, w.r, w.feet, 110);
        for (double q = Math.max(front + 3.0, w.r - 6.0); q <= back + (w.route >= 0 ? 60.0 : 16.0); q += 2.0) {
            if (columnAt(w, means, anyDrop, q, front, true)) {
                return true;
            }
        }
        return false;
    }

    /** Ladder or rope at radius rc: from the edge of the floor ({@code through} false) or through it. */
    private boolean columnAt(Walker w, Means means, boolean anyDrop, double rc, double front, boolean through) {
        int x = frame.blockX(w.a, rc);
        int z = frame.blockZ(w.a, rc);
        int top = w.feet;
        boolean tunnel = false;
        if (through) {
            // On the floor, or at the end of a short tunnel into the foot of the cliff behind it.
            int g0 = surface(w.a, rc, w.feet - 2, w.feet + 4);
            tunnel = g0 == Integer.MIN_VALUE;
            top = tunnel ? w.feet : g0 - 1;
        }
        int row = top + 1;
        int slab = 0;
        if (through) {
            if (!edge.solid(x, row, z) || !tunnel && (edge.solid(x, top, z) || edge.solid(x, top - 1, z))) {
                return false;
            }
            // A rope hangs through a thin shelf only; a ladder may climb a chimney through a thick one.
            int most = means == Means.ROPE ? 12 : 60;
            while (slab < most && edge.solid(x, row + slab, z)) {
                slab++;
            }
            if (slab >= most || slab < 2 || means == Means.CAVE && !tunnel && slab < (relaxed ? 3 : 8)) {
                return false;
            }
        }
        int maxDrop = means == Means.ROPE ? 60 : anyDrop ? 120 : 64;
        int g = floorBelow(x, z, row + slab + 1, maxDrop + 1 - slab);
        if (g == Integer.MIN_VALUE) {
            return false;
        }
        int drop = g - 1 - top;
        int minDrop = means == Means.ROPE ? 10 : 5;
        if (drop < minDrop && !anyDrop) {
            return false;
        }
        double[] landing = stand(w.a, through ? rc : rc - 2.0, g - 1, 1);
        if (landing == null && !anyDrop) {
            return false;
        }
        List<RoutePiece> list = new ArrayList<>();
        // The walk stops one block short of the column (its floor is the edge or the mouth of the shaft).
        double stop = through ? rc + Math.signum(w.r - rc) * 1.2 : Math.max(front + 1.2, rc + 1.2);
        if (Math.abs(w.r - stop) > 1.0) {
            list.add(walk(w.a, w.r, w.feet, w.a, stop, top, 2, RoutePlanner.Type.LEDGE));
        }
        if (means == Means.ROPE) {
            int air = 0;
            for (int d = top; d < g; d++) {
                air += edge.solid(x, d, z) ? 0 : 1;
            }
            if (air < g - top - 2 - slab) {
                return false;
            }
            int[] stake = null;
            double sr = through ? rc : front + 0.8;
            for (double side : new double[] {1.2, -1.2, 2.2, -2.2}) {
                double sa = w.a + side / sr;
                int sx = frame.blockX(sa, sr);
                int sz = frame.blockZ(sa, sr);
                if ((sx != x || sz != z) && edge.solid(sx, row, sz) && !edge.solid(sx, top, sz)) {
                    stake = new int[] {sx, sz};
                    break;
                }
            }
            if (stake == null) {
                return false;
            }
            list.add(new RopePiece(frame, x, z, stake[0], stake[1], top, g - 1, w.random.nextDouble() < 0.3));
        } else {
            int[] out = frame.radialAxis(w.a, false);
            list.add(new LadderPiece(frame, x, z, out[0], out[1], row, g - 1, true));
        }
        if (tooDeep(list) || cutsFloor(list, w) || w.route < 0 && hitsAny(list)) {
            return false;
        }
        commit(list);
        descents.add(new Descent(x, top, z, g - 1, means, w.route));
        w.time += Math.abs(w.r - rc) / WALK_SPEED + drop / CLIMB_SPEED;
        w.last = means;
        // Step off the foot of the column onto the floor (never stay in the ladder or rope cell).
        double nr = rc - 1.5;
        int nf = g - 1;
        if (landing != null && Math.abs((int) landing[1] - (g - 1)) <= 1 && Math.abs(landing[0] - rc) >= 1.2) {
            nr = landing[0];
            nf = (int) landing[1];
        } else {
            for (double off : new double[] {-1.5, 1.5, -2.5, 2.5}) {
                int f = surface(w.a, rc + off, g - 2, g + 1);
                if (f != Integer.MIN_VALUE) {
                    nr = rc + off;
                    nf = f - 1;
                    break;
                }
            }
        }
        list = List.of(walk(w.a, rc, g - 1, w.a, nr, nf, 2, RoutePlanner.Type.LEDGE));
        if (w.route >= 0 || !hitsAny(list)) {
            commit(list);
        }
        w.moveTo(w.a, nr, nf, means);
        return true;
    }

    /**
     * Stairs zigzagging down the face ({@code cave} false: carved into it, open on the void) or inside the rock
     * behind it ({@code cave} true), legs of 12 blocks going on past the end of the walk, then out onto the floor
     * below.
     */
    private boolean switchback(Walker w, boolean cave) {
        int row = w.feet + 1;
        double front = frontOf(w.a, w.r, row);
        double rA = front + (cave ? 6.5 : 1.5);
        double rB = front + (cave ? 9.5 : 4.0);
        double span = 12.0;
        double aEnd = w.a + w.sigma * span / rA;
        if (aEnd < w.lo || aEnd > w.hi) {
            return false;
        }
        // The floor below, in front of the face at both ends of the legs.
        int gs = floorBelow(frame.blockX(w.a, front - 2.5), frame.blockZ(w.a, front - 2.5), row + 1, 105);
        if (gs == Integer.MIN_VALUE) {
            return false;
        }
        int drop = gs - 1 - w.feet;
        if (drop < 8 || drop > 100) {
            return false;
        }
        int legs = (int) Math.ceil(drop / 9.0);
        double exitA = legs % 2 == 1 ? aEnd : w.a;
        double exitFront = frontOf(exitA, front + 1.0, row);
        if (!solid(exitA, front + 1.0, row)) {
            exitFront = front;
        }
        double[] landing = stand(exitA, exitFront - 2.5, gs - 1, 2);
        if (landing == null) {
            return false;
        }
        int bottom = (int) landing[1];
        drop = bottom - w.feet;
        if (drop < 8) {
            return false;
        }
        List<RoutePiece> list = new ArrayList<>();
        RoutePlanner.Type type = cave ? RoutePlanner.Type.TUNNEL : RoutePlanner.Type.STAIRS;
        double length = 0;
        if (Math.abs(w.r - rA) > 0.5) {
            list.add(walk(w.a, w.r, w.feet, w.a, rA, w.feet, 2, type));
            length += Math.abs(w.r - rA);
        }
        int cur = w.feet;
        int good = 0;
        int samples = 0;
        int enclosed = 0;
        for (int i = 0; i < legs; i++) {
            double ri = i % 2 == 0 ? rA : rB;
            double a0 = i % 2 == 0 ? w.a : aEnd;
            double a1 = i % 2 == 0 ? aEnd : w.a;
            int next = w.feet + (int) Math.round(drop * (i + 1) / (double) legs);
            list.add(walk(a0, ri, cur, a1, ri, next, 2, type));
            length += span;
            for (int k = 1; k < 8; k++) {
                double t = k / 8.0;
                double a = a0 + (a1 - a0) * t;
                int f = (int) Math.round(cur + (next - cur) * t);
                samples++;
                good += solid(a, ri, f + 1) ? 1 : 0;
                enclosed += solid(a, ri - 2.5, f - 1) && solid(a, ri + 2.5, f - 1) ? 1 : 0;
            }
            if (i + 1 < legs) {
                double rn = (i + 1) % 2 == 0 ? rA : rB;
                list.add(walk(a1, ri, next, a1, rn, next, 2, type));
                length += Math.abs(rn - ri);
            }
            cur = next;
        }
        double rLast = (legs - 1) % 2 == 0 ? rA : rB;
        list.add(walk(exitA, rLast, bottom, exitA, landing[0], bottom, 2, type));
        length += Math.abs(rLast - landing[0]);
        double carved = good / (double) samples;
        if (cave ? carved < 0.95 || enclosed < samples * 0.85 : carved < 0.75) {
            return false;
        }
        if (tooDeep(list) || cutsFloor(list, w) || w.route < 0 && hitsAny(list)) {
            return false;
        }
        commit(list);
        Means means = cave ? Means.CAVE : Means.STAIRS;
        descents.add(new Descent(frame.blockX(w.a, rA), w.feet, frame.blockZ(w.a, rA), bottom, means, w.route));
        w.time += length / WALK_SPEED;
        w.last = means;
        w.moveTo(exitA, landing[0], bottom, means);
        return true;
    }

    /** Along the last floor to the merge point of layer 2. */
    private void finish(Walker w, RoutePlanner.Node target) {
        if (target == null || !onLastFloor(w)) {
            return;
        }
        int guard = 0;
        while (Math.abs(target.a() - w.a) * w.r > STEP && guard++ < 200) {
            int sigma = target.a() > w.a ? 1 : -1;
            w.sigma = sigma;
            if (walkOn(w, STEP) < 1.0 || w.sigma != sigma) {
                break;
            }
        }
        // The rest in straight pieces across the last floor (it is flat: they only cut through a hill or a root),
        // with a dog-leg out or in where the straight line would pass under the floor of a way coming down.
        List<RoutePiece> list = null;
        double gap = 0;
        for (double off : new double[] {0, 6, -6, 12, -12, 20, -20, 30}) {
            List<RoutePiece> legs = new ArrayList<>();
            double rm = w.r + off;
            if (off == 0) {
                walks(legs, w.a, w.r, w.feet, target.a(), target.r(), target.d(), 2, RoutePlanner.Type.LEDGE);
                gap = length(w.a, w.r, target.a(), target.r());
            } else {
                walks(legs, w.a, w.r, w.feet, w.a, rm, w.feet, 2, RoutePlanner.Type.LEDGE);
                walks(legs, w.a, rm, w.feet, target.a(), rm, w.feet, 2, RoutePlanner.Type.LEDGE);
                walks(legs, target.a(), rm, w.feet, target.a(), target.r(), target.d(), 2, RoutePlanner.Type.LEDGE);
                gap = Math.abs(off) + length(w.a, rm, target.a(), rm) + Math.abs(rm - target.r());
            }
            if (!cutsFloor(legs, w) && !tooDeep(legs)) {
                list = legs;
                break;
            }
        }
        if (list == null) {
            faults.add("way " + (w.route + 1) + ": no clear path to its node at d " + w.feet);
            list = new ArrayList<>();
            walks(list, w.a, w.r, w.feet, target.a(), target.r(), target.d(), 2, RoutePlanner.Type.LEDGE);
        }
        commit(list);
        w.time += gap / WALK_SPEED;
        w.moveTo(target.a(), target.r(), target.d(), Means.PATH);
    }

    // ---------------------------------------------------------------- galleries between the ways

    private void galleries() {
        for (int[] m : MEETINGS) {
            if (!galleryNear(m[1], m[0])) {
                faults.add("no gallery between ways " + (m[1] + 1) + " and " + (m[1] + 2) + " near d " + m[0]);
            }
        }
    }

    private boolean galleryNear(int k, int depth) {
        List<Step> as = nearEdge(mains.get(k), depth, true);
        List<Step> bs = nearEdge(mains.get(k + 1), depth, false);
        List<Step[]> pairs = new ArrayList<>();
        for (Step a : as) {
            for (Step b : bs) {
                if (b.a() > a.a()) {
                    pairs.add(new Step[] {a, b});
                }
            }
        }
        pairs.sort(java.util.Comparator.comparingDouble(p -> (p[1].a() - p[0].a()) * 480.0 + Math.abs(p[1].d() - p[0].d()) * 3.0));
        for (int i = 0; i < Math.min(40, pairs.size()); i++) {
            Step a = pairs.get(i)[0];
            Step b = pairs.get(i)[1];
            for (double out : new double[] {10, 20, 35, 55}) {
                if (gallery(k, a, b, Math.max(a.r(), b.r()) + out)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Path points of a main way within 100 m of {@code depth}, the closest to the high (or low) edge of its quarter first. */
    private static List<Step> nearEdge(List<Step> steps, int depth, boolean high) {
        List<Step> list = new ArrayList<>();
        for (Step s : steps) {
            if (s.means() == Means.PATH && Math.abs(s.d() - depth) <= 100) {
                list.add(s);
            }
        }
        list.sort((p, q) -> high ? Double.compare(q.a(), p.a()) : Double.compare(p.a(), q.a()));
        List<Step> spread = new ArrayList<>();
        for (Step s : list) {
            if (spread.isEmpty() || Math.abs(spread.get(spread.size() - 1).a() - s.a()) * s.r() > 20) {
                spread.add(s);
            }
        }
        return spread;
    }

    private boolean gallery(int k, Step a, Step b, double rg) {
        double arc = (b.a() - a.a()) * rg;
        if (arc <= 0 || Math.abs(a.d() - b.d()) > 0.9 * arc) {
            return false;
        }
        List<RoutePiece> list = new ArrayList<>();
        walks(list, a.a(), a.r(), a.d(), a.a(), rg, a.d(), 3, RoutePlanner.Type.TUNNEL);
        walks(list, a.a(), rg, a.d(), b.a(), rg, b.d(), 3, RoutePlanner.Type.TUNNEL);
        walks(list, b.a(), rg, b.d(), b.a(), b.r(), b.d(), 3, RoutePlanner.Type.TUNNEL);
        int[] pa = block(a.a(), a.r(), a.d());
        int[] pb = block(b.a(), b.r(), b.d());
        for (RoutePiece piece : list) {
            if (hits(piece, pa, pb)) {
                return false;
            }
        }
        if (tooDeep(list)) {
            return false;
        }
        commit(list);
        marker(a.a(), a.r(), a.d(), RouteDress.WAY_SIGN, k, k + 1);
        marker(b.a(), b.r(), b.d(), RouteDress.WAY_SIGN, k + 1, k);
        galleries.add(new int[] {k, k + 1, pa[0], pa[1], pa[2], pb[0], pb[1], pb[2]});
        return true;
    }

    // ---------------------------------------------------------------- ways down everywhere

    /** Every cliff of {@value #TALL_CLIFF} m or more gets a way down at least every {@value #FILLER_SPACING} blocks. */
    private void fillers() {
        int count = edge.sectorCount();
        for (int si = 0; si < count; si++) {
            double start = edge.sectorStart(si);
            double end = si + 1 < count ? edge.sectorStart(si + 1) : edge.sectorStart(0) + Math.PI * 2.0;
            SplittableRandom random = new SplittableRandom(AbyssNoise.mix(seed + 0x46494CL * (si + 1)));
            // Layer 1: tier 0 is the rim under the town (the entries serve it); layer 2: the first plateau needs fillers too.
            for (int t = layer1 ? 1 : 0; t + 1 < edge.tierCount(si); t++) {
                double tierFront = edge.tierFront(si, t);
                double step = 20.0 / tierFront;
                for (double a = start + step / 2; a < end; a += step) {
                    double wa = RoutePiece.wrap(a);
                    double[] s = stand(wa, tierFront + 3.0, edge.tierTop(si, t) - 1, 8);
                    if (s == null) {
                        continue;
                    }
                    int feet = (int) s[1];
                    if (edge.sectorAt(frame.blockX(wa, s[0]), frame.blockZ(wa, s[0])) != si) {
                        continue;
                    }
                    double front = s[2];
                    int g = floorBelow(frame.blockX(wa, front - 1.5), frame.blockZ(wa, front - 1.5), feet + 2, 120);
                    if (g != Integer.MIN_VALUE && g - 1 - feet < TALL_CLIFF) {
                        continue;
                    }
                    int x = frame.blockX(wa, front);
                    int z = frame.blockZ(wa, front);
                    if (served(x, feet, z, FILLER_SPACING / 2.0)) {
                        continue;
                    }
                    Walker w = new Walker(-1, -Math.PI + 0.02, Math.PI - 0.02, new Step(wa, s[0], feet, Means.PATH), 0);
                    w.sigma = random.nextBoolean() ? 1 : -1;
                    w.last = Means.ENTRY;
                    Means[] order = random.nextBoolean()
                            ? new Means[] {Means.ROPE, Means.LADDER, Means.STAIRS, Means.CAVE}
                            : new Means[] {Means.LADDER, Means.STAIRS, Means.ROPE, Means.CAVE};
                    boolean done = false;
                    spare = block(wa, s[0], feet);
                    for (Means means : order) {
                        if (tryDown(w, means, false)) {
                            done = true;
                            break;
                        }
                    }
                    if (!done && !ramp(w, Means.CAVE)) {
                        unserved++;
                    }
                    spare = null;
                }
            }
        }
    }

    /** Whether a way down starts within {@code distance} blocks of the point, from about the same floor. */
    boolean served(int x, int feet, int z, double distance) {
        for (Descent descent : descents) {
            if (Math.abs(descent.top() - feet) <= 8) {
                long dx = descent.x() - x;
                long dz = descent.z() - z;
                if (dx * dx + dz * dz <= distance * distance) {
                    return true;
                }
            }
        }
        return false;
    }
}
