package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.abysse.worldgen.shape.AbyssShape.Material;
import fr.abysse.worldgen.shape.AbyssShape.Region;
import fr.abysse.worldgen.shape.RoutePlanner.Chain;
import fr.abysse.worldgen.shape.RoutePlanner.Node;
import fr.abysse.worldgen.shape.RoutePlanner.Type;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Checks the route network on the real terrain function, on three seeds: every recorded point
 * can be stood on, every stretch of path can be walked, passages follow the rules of the design
 * (no repeated type, quarter turns, sectors, lengths per layer, camps)
 * and mushroom jumps are feasible.
 */
class AbyssRoutesTest {
    private static final long[] SEEDS = {42L, -987654321L, 123456789L};
    private static final AbyssShape[] SHAPES = new AbyssShape[SEEDS.length];

    private static AbyssShape shape(int i) {
        if (SHAPES[i] == null) {
            SHAPES[i] = new AbyssShape(SEEDS[i], new AbyssLocation(0, 0), 1.0);
        }
        return SHAPES[i];
    }

    private static boolean ladder(Material m) {
        return m == Material.LADDER_NORTH || m == Material.LADDER_SOUTH || m == Material.LADDER_WEST || m == Material.LADDER_EAST;
    }

    private static boolean passable(Material m) {
        // A rope has no collision: the path goes through it.
        return m == Material.VOID || m == Material.PATH || ladder(m) || m == Material.ROPE || m == Material.WORN_ROPE;
    }

    private static boolean standable(Material m) {
        return m == Material.ROCK || m == Material.SHELL || m == Material.PATH_FLOOR || m == Material.PLANKS
                || m == Material.CAP || m == Material.STEM || m == Material.TRUNK || ladder(m);
    }

    private static Material at(AbyssShape shape, int x, int d, int z) {
        return shape.sample(x, d, z);
    }

    @Test
    void planIsCleanAndMergesDownwards() {
        for (int i = 0; i < SEEDS.length; i++) {
            long start = System.nanoTime();
            AbyssShape shape = shape(i);
            RoutePlanner planner = shape.routes().planner();
            long ms = (System.nanoTime() - start) / 1_000_000;
            int violations = 0;
            for (Chain chain : planner.chains) {
                violations += chain.violations;
                chain.faults.forEach(f -> System.out.println("  chain " + chain.id + ": " + f));
            }
            System.out.println("seed " + SEEDS[i] + ": " + planner.pieces.size() + " pieces, " + ms + " ms, violations " + violations);
            assertEquals(0, violations, "seed " + SEEDS[i]);
            assertEquals(7, planner.chains.size());
            // Each chain ends where the next one of its route starts.
            for (int route = 0; route < AbyssRoutes.COUNT; route++) {
                int[] ids = planner.routeChains[route];
                for (int k = 0; k + 2 < ids.length; k++) {
                    List<Node> a = planner.chains.get(ids[k]).nodes;
                    Node end = a.get(a.size() - 1);
                    Node next = planner.chains.get(ids[k + 1]).nodes.get(0);
                    assertEquals(end, next, "route " + route + " chain " + k);
                }
                List<Node> last = planner.chains.get(ids[ids.length - 1]).nodes;
                assertEquals(AbyssRoutes.END_DEPTH, last.get(last.size() - 1).d());
            }
        }
    }

    @Test
    void everyPointCanBeStoodOn() {
        for (int i = 0; i < SEEDS.length; i++) {
            AbyssShape shape = shape(i);
            AbyssRoutes routes = shape.routes();
            int checked = 0;
            for (Chain chain : routes.planner().chains) {
                for (Node node : chain.nodes) {
                    int x = routes.frame().blockX(node.a(), node.r());
                    int z = routes.frame().blockZ(node.a(), node.r());
                    int d = node.d();
                    if (node.type() == Type.TUNNEL && d > RoutePlanner.J3_DEPTH && d < 7000) {
                        // A junction of the cave network of layer 3: its floor heaves a row or two up or down and the
                        // ways meeting there may differ by a step (FaultNetworkTest walks them with the same allowance).
                        for (int dd = d - 2; dd <= d + 7; dd++) {
                            if (passable(at(shape, x, dd, z)) && passable(at(shape, x, dd - 1, z)) && standable(at(shape, x, dd + 1, z))) {
                                d = dd;
                                break;
                            }
                        }
                    }
                    Material feet = at(shape, x, d, z);
                    Material head = at(shape, x, d - 1, z);
                    Material below = at(shape, x, d + 1, z);
                    String where = "seed " + SEEDS[i] + " chain " + chain.id + " " + node.type() + " at (" + x + ", " + d + ", " + z + "): "
                            + head + "/" + feet + "/" + below;
                    // On a ladder one holds on; elsewhere there must be ground under the feet.
                    assertTrue(passable(feet) && passable(head) && (ladder(feet) || standable(below)), where);
                    checked++;
                }
            }
            assertTrue(checked > 3000, "only " + checked + " points");
        }
    }

    @Test
    void everyStretchCanBeWalked() {
        for (int i = 0; i < SEEDS.length; i++) {
            AbyssShape shape = shape(i);
            AbyssRoutes routes = shape.routes();
            int checked = 0;
            for (RoutePiece piece : routes.pieces()) {
                if (!(piece instanceof WalkPiece walk)) {
                    continue;
                }
                double length = walk.length();
                for (double t = 0.5; t < length - 0.5; t += 1.0) {
                    double u = t / length;
                    double a = walk.a0 + u * (walk.a1 - walk.a0);
                    double r = walk.r0 + u * (walk.r1 - walk.r0);
                    int x = routes.frame().blockX(a, r);
                    int z = routes.frame().blockZ(a, r);
                    // The exact projection of the block centre may round to the next row (look ±1), and
                    // where two stretches join the next one may start a step lower.
                    boolean ok = false;
                    int f = walk.feetAt(u);
                    for (int d = f - 1; d <= f + 2 && !ok; d++) {
                        ok = passable(at(shape, x, d, z)) && passable(at(shape, x, d - 1, z)) && standable(at(shape, x, d + 1, z));
                    }
                    if (!ok && walk.holes) {
                        ok = true; // the other lane holds where a plank is missing
                    }
                    assertTrue(ok, "seed " + SEEDS[i] + ": cannot stand at (" + x + ", " + f + ", " + z + ") "
                            + at(shape, x, f - 1, z) + "/" + at(shape, x, f, z) + "/" + at(shape, x, f + 1, z));
                    checked++;
                }
            }
            assertTrue(checked > 100_000, "only " + checked + " blocks");
        }
    }

    @Test
    void passagesFollowTheRules() {
        for (int i = 0; i < SEEDS.length; i++) {
            RoutePlanner planner = shape(i).routes().planner();
            for (Chain chain : planner.chains) {
                Type previous = null;
                for (Type type : chain.passages) {
                    if (type == Type.CAMP) {
                        continue;
                    }
                    assertTrue(type != previous, "seed " + SEEDS[i] + " chain " + chain.id + ": " + type + " twice");
                    previous = type;
                }
                // Never above the deepest point reached by more than the climb allowed there (15 m in layers 2–3, else 6).
                int deepest = Integer.MIN_VALUE;
                for (Node node : chain.nodes) {
                    deepest = Math.max(deepest, node.d());
                    int climb = RoutePlanner.maxClimb(deepest);
                    assertTrue(node.d() >= deepest - climb, "chain " + chain.id + " climbs to " + node.d() + " from " + deepest);
                }
                // Quarter turns: along consecutive passages that stay on the wall, in one direction.
                double turn = 0;
                int direction = 0;
                Node from = chain.nodes.get(0);
                for (int k = 1; k < chain.nodes.size(); k++) {
                    Node node = chain.nodes.get(k);
                    double delta = node.a() - from.a();
                    int sign = delta > 1e-9 ? 1 : delta < -1e-9 ? -1 : direction;
                    if (node.type().radial() || sign != direction) {
                        turn = 0;
                    } else {
                        turn += Math.abs(delta);
                    }
                    direction = sign;
                    assertTrue(turn <= Math.PI / 2 + 0.15, "chain " + chain.id + " turns " + turn + " at d " + node.d());
                    from = node;
                }
            }
            for (RoutePiece piece : planner.pieces) {
                // Where layer 5 widens (the wall moves out 3 m per metre of depth) stretches follow it outwards.
                if (piece instanceof WalkPiece walk && (walk.d0 < 11_900 || walk.d0 > 12_300)) {
                    assertTrue(walk.length() <= 80, "walk piece of " + walk.length());
                }
            }
        }
    }

    @Test
    void layersTakeAboutTheirLength() {
        for (int i = 0; i < SEEDS.length; i++) {
            RoutePlanner planner = shape(i).routes().planner();
            for (Chain chain : planner.chains) {
                for (int layer = 0; layer < 7; layer++) {
                    if (chain.walked[layer] == 0) {
                        continue;
                    }
                    double ratio = chain.walked[layer] / RoutePlanner.LENGTH[layer];
                    System.out.printf("seed %d chain %d layer %d: %.0f m (%.2f)%n", SEEDS[i], chain.id, layer + 1, chain.walked[layer], ratio);
                    assertTrue(ratio > 0.6 && ratio < 1.6, "chain " + chain.id + " layer " + (layer + 1) + " ratio " + ratio);
                }
            }
        }
    }

    @Test
    void capsAreFeasible() {
        int caps = 0;
        for (int i = 0; i < SEEDS.length; i++) {
            RoutePiece[] pieces = shape(i).routes().pieces();
            for (int k = 0; k < pieces.length; k++) {
                // Consecutive caps of one chain: a jump.
                if (k > 0 && pieces[k] instanceof DiscPiece cap && cap.surface == RoutePart.CAP
                        && pieces[k - 1] instanceof DiscPiece previous && previous.surface == RoutePart.CAP) {
                    double s = (cap.a - previous.a) * (cap.r + previous.r) / 2.0;
                    double q = cap.r - previous.r;
                    double gap = Math.hypot(s, q) - cap.radius - previous.radius;
                    assertTrue(gap <= 3.0 + 1e-6 && gap >= 1.0, "gap " + gap);
                    assertTrue(previous.feet - cap.feet <= 1, "climb " + (previous.feet - cap.feet));
                    caps++;
                }
            }
        }
        assertTrue(caps > 100, caps + " jumps");
    }

    @Test
    void campsAlongEveryRoute() {
        AbyssShape shape = shape(0);
        AbyssRoutes routes = shape.routes();
        RoutePlanner planner = routes.planner();
        for (int route = 0; route < AbyssRoutes.COUNT; route++) {
            List<Integer> camps = new ArrayList<>();
            for (int id : planner.routeChains[route]) {
                camps.addAll(planner.chains.get(id).camps);
            }
            assertTrue(camps.size() >= 30, "route " + route + " has " + camps.size() + " camps");
            assertTrue(camps.get(0) <= RoutePlanner.J3_DEPTH + 600, "first camp at " + camps.get(0));
            for (int k = 1; k < camps.size(); k++) {
                int gap = camps.get(k) - camps.get(k - 1);
                // The elevator gap (12,390 → 13,050) is not walked; no camp inside an overlap zone (256 m).
                boolean zone = false;
                for (int d = camps.get(k - 1); d < camps.get(k); d++) {
                    zone |= fr.abysse.depth.AbyssDepth.isInOverlap(d);
                }
                assertTrue(gap <= (zone ? 600 + 256 : 600) || camps.get(k - 1) < RoutePlanner.L6_START && camps.get(k) > RoutePlanner.L6_START,
                        "camps " + camps.get(k - 1) + " → " + camps.get(k));
            }
        }
        int inside = 0;
        for (RoutePiece piece : routes.pieces()) {
            if (piece instanceof RoomPiece room && room.camp) {
                int x = routes.frame().blockX(room.a, room.r);
                int z = routes.frame().blockZ(room.a, room.r);
                assertEquals(Material.PATH, shape.sample(x, room.feet, z), "camp room at d=" + room.feet);
                assertEquals(Material.PATH_FLOOR, shape.sample(x, room.feet + 1, z), "camp floor at d=" + room.feet);
                assertTrue(routes.inCamp(x, room.feet, z));
                inside++;
            }
        }
        // Layer 3 has no camp rooms since its rebuild: its refuges belong to the cave network (FaultNetworkTest).
        assertTrue(inside > 45, inside + " camp rooms");
    }

    @Test
    void classifyStaysExactAroundRoutes() {
        AbyssShape shape = new AbyssShape(7L, new AbyssLocation(100, -50), 1.0);
        AbyssRoutes routes = shape.routes();
        int checked = 0;
        List<int[]> points = routes.points(0);
        for (int k = 0; k < points.size(); k += Math.max(1, points.size() / 40)) {
            int[] p = points.get(k);
            for (int bx = p[0] - 24; bx < p[0] + 24; bx += 4) {
                for (int bz = p[2] - 24; bz < p[2] + 24; bz += 4) {
                    int x0 = Math.floorDiv(bx, 4) * 4;
                    int z0 = Math.floorDiv(bz, 4) * 4;
                    int d0 = Math.floorDiv(p[1] - 2, 4) * 4;
                    Region region = shape.classify(x0, z0, x0 + 3, z0 + 3, d0, d0 + 3);
                    if (region == Region.MIXED) {
                        continue;
                    }
                    Material expected = switch (region) {
                        case ALL_VOID -> Material.VOID;
                        case ALL_WATER -> Material.WATER;
                        case ALL_ROCK -> Material.ROCK;
                        default -> Material.OUTSIDE;
                    };
                    for (int x = x0; x < x0 + 4; x++) {
                        for (int z = z0; z < z0 + 4; z++) {
                            for (int dd = d0; dd < d0 + 4; dd++) {
                                assertEquals(expected, shape.sample(x, dd, z, shape.location().distance(x + 0.5, z + 0.5)));
                                checked++;
                            }
                        }
                    }
                }
            }
        }
        assertTrue(checked > 1000);
    }

    @Test
    void weakFieldsAreRareAndOnTheRoutes() {
        AbyssShape shape = shape(0);
        AbyssRoutes routes = shape.routes();
        List<int[]> spots = routes.weakSpots();
        // One every 600–1200 m of descent on each chain: a few dozen in the whole Abyss.
        assertTrue(spots.size() > 30 && spots.size() < 200, spots.size() + " weak spots");
        for (int[] spot : spots) {
            assertTrue(routes.weakField(spot[0], spot[1], spot[2]));
            assertTrue(!routes.weakField(spot[0] + AbyssRoutes.WEAK_RADIUS + 1, spot[1], spot[2])
                    || routes.inCamp(spot[0] + AbyssRoutes.WEAK_RADIUS + 1, spot[1], spot[2])
                    || nearOther(spots, spot[0] + AbyssRoutes.WEAK_RADIUS + 1, spot[1], spot[2]));
        }
    }

    private static boolean nearOther(List<int[]> spots, int x, int d, int z) {
        for (int[] s : spots) {
            long dx = x - s[0];
            long dd = d - s[1];
            long dz = z - s[2];
            if (dx * dx + dd * dd + dz * dz <= (long) AbyssRoutes.WEAK_RADIUS * AbyssRoutes.WEAK_RADIUS) {
                return true;
            }
        }
        return false;
    }

    @Test
    void routesStayInTheRockInFrontOfTheShell() {
        for (long seed : new long[] {42L, -987654321L, 123456789L}) {
            AbyssShape shape = new AbyssShape(seed, new AbyssLocation(0, 0), 1.0);
            double worst = Double.MAX_VALUE;
            String which = "";
            for (RoutePiece piece : shape.routes().pieces()) {
                for (int d = Math.max(0, piece.dLo); d <= piece.dHi; d += 4) {
                    double room = shape.shellRadius(d) - AbyssShape.SHELL_FRINGE - piece.rHi;
                    if (room < worst) {
                        worst = room;
                        which = piece.getClass().getSimpleName() + " " + piece.passage + " d " + piece.dLo + "–" + piece.dHi
                                + " r " + (int) piece.rLo + "–" + (int) piece.rHi + " at " + piece.x0 + ", " + piece.z0;
                    }
                }
            }
            assertTrue(worst > 0, "seed " + seed + ": a route piece reaches " + (-worst) + " blocks into the shell fringe: " + which);
        }
    }
}
