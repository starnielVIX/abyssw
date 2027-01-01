package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.abysse.worldgen.shape.AbyssShape.Material;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The cave network of layer 3 on the real terrain function, three seeds: at least three itineraries from the top
 * to the bottom of the layer, walkable block by block, never climbing more than 15 above their lowest point and never
 * more than 3 s in the open; the shortest takes 45–60 min; the neritantan holes let no player through; the ship
 * is reached from two sides; the network stays in the rock in front of the shell; a chunk costs under 150 ms.
 */
class FaultNetworkTest {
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
        return m == Material.VOID || m == Material.PATH || ladder(m) || m == Material.ROPE || m == Material.WORN_ROPE;
    }

    private static boolean standable(Material m) {
        return m == Material.ROCK || m == Material.SHELL || m == Material.PATH_FLOOR || m == Material.PLANKS || ladder(m);
    }

    @Test
    void itinerariesGoThroughWithinTheRules() {
        for (int i = 0; i < SEEDS.length; i++) {
            AbyssShape shape = shape(i);
            FaultNetwork fault = shape.routes().fault();
            System.out.printf("seed %d: %d nodes, %d edges, shortest %.1f min, %d refuges, %d halls, %d cavities, %d crevasses, %d nests, %d pots%n",
                    SEEDS[i], fault.nodes.size(), fault.edges.size(), fault.shortest() / 60,
                    fault.rooms(FaultNetwork.Kind.REFUGE).size(), fault.rooms(FaultNetwork.Kind.HALL).size(),
                    fault.rooms(FaultNetwork.Kind.CAVITY).size(), fault.crevasses.size(), fault.cups.size(), fault.pots.size());
            assertTrue(fault.itineraries.size() >= 3);
            double min = fault.shortest() / 60;
            assertTrue(min >= 45 && min <= 60, "seed " + SEEDS[i] + ": shortest " + min + " min");
            for (int k = 0; k < fault.itineraries.size(); k++) {
                List<FaultNetwork.Node> path = fault.itineraries.get(k);
                assertEquals(FaultNetwork.Kind.ENTRY, path.get(0).kind());
                assertEquals(FaultNetwork.Kind.EXIT, path.get(path.size() - 1).kind());
                int lowest = Integer.MIN_VALUE;
                int outside = 0;
                int worstOutside = 0;
                int checked = 0;
                for (int p = 0; p + 1 < path.size(); p++) {
                    FaultNetwork.Node a = path.get(p);
                    FaultNetwork.Edge edge = fault.edgeBetween(a, path.get(p + 1));
                    assertTrue(edge != null, "seed " + SEEDS[i] + " itinerary " + k + ": no way from node " + a.id);
                    boolean forward = edge.from == a;
                    List<FaultNetwork.Element> parts = edge.elements;
                    for (int e = 0; e < parts.size(); e++) {
                        FaultNetwork.Element element = parts.get(forward ? e : parts.size() - 1 - e);
                        if (!(element instanceof FaultNetwork.Tube tube)) {
                            continue;
                        }
                        int steps = Math.max(1, (int) Math.ceil(tube.length));
                        for (int s = 0; s <= steps; s++) {
                            double t = forward ? s / (double) steps : 1 - s / (double) steps;
                            double x = tube.ax + t * (tube.bx - tube.ax);
                            double z = tube.az + t * (tube.bz - tube.az);
                            int bx = (int) Math.floor(x);
                            int bz = (int) Math.floor(z);
                            int f = (int) Math.round(tube.f0 + t * (tube.f1 - tube.f0));
                            if (nearVertical(fault, bx, f, bz)) {
                                continue;
                            }
                            int[] w = new int[] {bx, f, bz};
                            int px = w[0];
                            int pz = w[2];
                            int pf = w[1];
                            boolean ok = false;
                            int stood = pf;
                            // Where two ways meet at a node their floors may differ by a step or two: one drops onto the lower one.
                            // The floor heaves a row up or down; a way down may also drop a few rows (a fall of at most 6, 3 damage) into
                            // a room or a lower way.
                            for (int d = pf - 2; d <= pf + 7 && !ok; d++) {
                                Material head = shape.sample(px, d - 1, pz);
                                ok = passable(shape.sample(px, d, pz)) && (tube.rows == 1 || passable(head))
                                        && standable(shape.sample(px, d + 1, pz));
                                stood = d;
                            }
                            assertTrue(ok, "seed " + SEEDS[i] + " itinerary " + k + " " + edge.way + ": cannot stand at (" + px + ", " + pf + ", " + pz
                                    + ") " + shape.sample(px, pf - 1, pz) + "/" + shape.sample(px, pf, pz) + "/" + shape.sample(px, pf + 1, pz));
                            lowest = Math.max(lowest, stood);
                            assertTrue(stood >= lowest - 15, "seed " + SEEDS[i] + " itinerary " + k + " climbs to " + stood + " from " + lowest);
                            double r = shape.location().distance(px + 0.5, pz + 0.5);
                            // The mouth of a gate starts on the ledge of the layer above or below, out in the shaft by force:
                            // the rule is for the network itself.
                            boolean mouth = edge.way == FaultNetwork.Way.GATE && tube.floor;
                            boolean open = !mouth && r < shape.voidRadius(stood) + shape.wallOffset(px, stood, pz);
                            outside = open ? outside + 1 : 0;
                            worstOutside = Math.max(worstOutside, outside);
                            checked++;
                        }
                    }
                }
                System.out.printf("  itinerary %d: %.1f min, %d points, longest stretch in the open %d blocks%n",
                        k, fault.itinerarySeconds.get(k) / 60, checked, worstOutside);
                assertTrue(worstOutside / FaultNetwork.WALK <= 3.0, "seed " + SEEDS[i] + " itinerary " + k + ": " + worstOutside + " blocks in the open");
            }
        }
    }

    private static final java.util.Map<FaultNetwork, List<FaultNetwork.Shaft>> SHAFTS = new java.util.IdentityHashMap<>();

    /** Shafts and crevasses are climbed, not walked: the points around them are checked by their own test. */
    private static boolean nearVertical(FaultNetwork fault, int x, int d, int z) {
        // Every shaft, those of the dead ends too.
        for (FaultNetwork.Shaft shaft : SHAFTS.computeIfAbsent(fault, n -> n.elements.stream()
                .filter(e -> e instanceof FaultNetwork.Shaft).map(e -> (FaultNetwork.Shaft) e).toList())) {
            // Over the mouth of a shaft (its whole width, one block round it) the way goes down by the ladder.
            if (x >= shaft.x0 - 1 && x <= shaft.x1 + 1 && z >= shaft.z0 - 1 && z <= shaft.z1 + 1 && d >= shaft.top - 4 && d <= shaft.bottom + 2) {
                return true;
            }
        }
        for (FaultNetwork.Crevasse crevasse : fault.crevasses) {
            if (crevasse.contains(x, d, z)) {
                return true;
            }
        }
        return false;
    }

    @Test
    void shaftsAndCrevassesCanBeClimbed() {
        for (int i = 0; i < SEEDS.length; i++) {
            AbyssShape shape = shape(i);
            FaultNetwork fault = shape.routes().fault();
            for (FaultNetwork.Shaft shaft : fault.shafts) {
                for (int d = shaft.top; d <= shaft.bottom; d++) {
                    int[] w = new int[] {shaft.cx + shaft.lx, d, shaft.cz + shaft.lz};
                    Material m = shape.sample(w[0], w[1], w[2]);
                    assertTrue(ladder(m) || m == Material.WORN_ROPE, "seed " + SEEDS[i] + ": shaft at " + shaft.cx + ", " + d + ", " + shaft.cz + ": " + m);
                }
            }
            for (FaultNetwork.Crevasse crevasse : fault.crevasses) {
                // Every ledge cell away from the broken stretches: a floor under it (or the pass just below).
                for (int k = 0; k < crevasse.passes(); k++) {
                    for (int p = 0; p < crevasse.length(); p++) {
                        int f = crevasse.shelf(p, k);
                        if (f >= crevasse.bottom || crevasse.gap(p, k)) {
                            continue;
                        }
                        double[] c = crevasse.cell(p);
                        int[] w = new int[] {(int) Math.floor(c[0]), f, (int) Math.floor(c[1])};
                        int x = w[0];
                        int z = w[2];
                        f = w[1];
                        boolean ok = false;
                        for (int d = f - 1; d <= f + 2 && !ok; d++) {
                            ok = passable(shape.sample(x, d, z)) && standable(shape.sample(x, d + 1, z));
                        }
                        assertTrue(ok, "seed " + SEEDS[i] + ": ledge at " + x + ", " + f + ", " + z + ": " + shape.sample(x, f + 1, z));
                    }
                }
            }
        }
    }

    @Test
    void holesAreTooSmallForAPlayer() {
        for (int i = 0; i < SEEDS.length; i++) {
            AbyssShape shape = shape(i);
            FaultNetwork fault = shape.routes().fault();
            assertTrue(fault.holes().size() > 1000, fault.holes().size() + " holes");
            for (int[] hole : fault.holes) {
                for (int s = 0; s < 2; s++) {
                    int[] w = new int[] {hole[0] + s * hole[3], hole[1], hole[2] + s * hole[4]};
                    assertEquals(Material.PATH, shape.sample(w[0], w[1], w[2]));
                    Material above = shape.sample(w[0], w[1] - 1, w[2]);
                    assertTrue(!passable(above), "seed " + SEEDS[i] + ": hole at " + w[0] + ", " + w[1] + ", " + w[2] + " is 2 high");
                }
                // A dead end: rock beyond it.
                int[] b = new int[] {hole[0] + 2 * hole[3], hole[1], hole[2] + 2 * hole[4]};
                Material beyond = shape.sample(b[0], b[1], b[2]);
                assertTrue(!passable(beyond), "seed " + SEEDS[i] + ": hole at " + b[0] + ", " + b[1] + ", " + b[2] + " goes through");
            }
        }
    }

    @Test
    void theShipIsReachedFromTwoSides() {
        for (int i = 0; i < SEEDS.length; i++) {
            FaultNetwork fault = shape(i).routes().fault();
            assertEquals(2, fault.shipGates.size());
            double[] dist = fault.dijkstra(List.of(fault.entries), null);
            for (FaultNetwork.Node gate : fault.shipGates) {
                assertTrue(dist[gate.id] < Double.MAX_VALUE, "seed " + SEEDS[i] + ": ship gate " + gate.id + " cut off");
                assertTrue(Math.abs(gate.d - FaultNetwork.SHIP_DEPTH) <= 40);
                int[] deck = walkToDeck(shape(i), fault.ship, gate);
                assertTrue(deck != null, "seed " + SEEDS[i] + ": no walk from ship gate " + gate.id + " to the deck");
            }
            // The wreck: a hull 70–90 long, half in the rock (its side against the wall buried, the side towards the
            // void standing free down to the keel), a cabin with its door and chest.
            FaultShip ship = fault.ship;
            double uMin = Double.MAX_VALUE;
            double uMax = -Double.MAX_VALUE;
            int hull = 0;
            int buried = 0;
            for (int x = ship.x0; x <= ship.x1; x++) {
                for (int z = ship.z0; z <= ship.z1; z++) {
                    for (int d = ship.dLo; d <= ship.dHi; d++) {
                        int code = ship.block(x, d, z);
                        if (code == FaultShip.NONE || code == FaultShip.AIR || code == FaultShip.SAIL) {
                            continue;
                        }
                        if (code == FaultShip.HULL || code == FaultShip.KEEL || code == FaultShip.DECK) {
                            uMin = Math.min(uMin, ship.u(x, z));
                            uMax = Math.max(uMax, ship.u(x, z));
                        }
                        if (code == FaultShip.HULL || code == FaultShip.KEEL) {
                            hull++;
                            if (shape(i).sample(x, d, z) == Material.ROCK) {
                                buried++;
                            }
                        }
                    }
                }
            }
            double length = uMax - uMin;
            assertTrue(length >= 70 && length <= 90, "seed " + SEEDS[i] + ": ship length " + length);
            double share = buried / (double) hull;
            assertTrue( share >= 0.3 && share <= 0.75, "seed " + SEEDS[i] + ": hull in the rock " + share);
            assertTrue(ship.chest() != null && ship.door() != null, "seed " + SEEDS[i] + ": cabin");
        }
    }

    /** Whether the block is walkable air at the wreck (network air, or the air the wreck puts there). */
    private static boolean shipPassable(AbyssShape shape, FaultShip ship, int x, int d, int z) {
        int code = ship.block(x, d, z);
        if (code != FaultShip.NONE) {
            return code == FaultShip.AIR || code == FaultShip.LADDER || code == FaultShip.DOOR_LOW || code == FaultShip.DOOR_HIGH
                    || code == FaultShip.SAIL || code == FaultShip.LANTERN || code == FaultShip.COBWEB;
        }
        return passable(shape.sample(x, d, z));
    }

    private static boolean shipSolid(AbyssShape shape, FaultShip ship, int x, int d, int z) {
        int code = ship.block(x, d, z);
        if (code != FaultShip.NONE) {
            return code != FaultShip.AIR && code != FaultShip.SAIL && code != FaultShip.COBWEB && code != FaultShip.LANTERN;
        }
        return standable(shape.sample(x, d, z));
    }

    /** A walk (steps up of 1, drops of 3) from a gate of the ship to its deck; the deck block reached, or null. */
    private static int[] walkToDeck(AbyssShape shape, FaultShip ship, FaultNetwork.Node gate) {
        java.util.ArrayDeque<int[]> queue = new java.util.ArrayDeque<>();
        java.util.Set<Long> seen = new java.util.HashSet<>();
        for (int dd = -3; dd <= 3; dd++) {
            int d = gate.d + dd;
            if (shipPassable(shape, ship, gate.x, d, gate.z) && shipPassable(shape, ship, gate.x, d - 1, gate.z)
                    && shipSolid(shape, ship, gate.x, d + 1, gate.z)) {
                queue.add(new int[] {gate.x, d, gate.z});
            }
        }
        // Diagonal steps too (a climber reaches the rope in the middle of a shaft across the corner of its open pit),
        // when both blocks beside the corner leave room for the body.
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        while (!queue.isEmpty() && seen.size() < 400_000) {
            int[] p = queue.poll();
            long key = ((long) (p[0] & 0xFFFFF) << 40) | ((long) (p[1] & 0xFFFFF) << 20) | (p[2] & 0xFFFFF);
            if (!seen.add(key)) {
                continue;
            }
            if (ship.block(p[0], p[1] + 1, p[2]) == FaultShip.DECK) {
                return p;
            }
            // Up or down a rope or a ladder.
            for (int dd = -1; dd <= 1; dd += 2) {
                Material here = shape.sample(p[0], p[1] + (dd < 0 ? 0 : 1), p[2]);
                if ((ladder(here) || here == Material.ROPE || here == Material.WORN_ROPE)
                        && shipPassable(shape, ship, p[0], p[1] + dd, p[2]) && shipPassable(shape, ship, p[0], p[1] + dd - 1, p[2])) {
                    queue.add(new int[] {p[0], p[1] + dd, p[2]});
                }
            }
            for (int[] dir : dirs) {
                int x = p[0] + dir[0];
                int z = p[2] + dir[1];
                if (Math.abs(x - gate.x) > 200 || Math.abs(z - gate.z) > 200) {
                    continue;
                }
                if (dir[0] != 0 && dir[1] != 0 && !(shipPassable(shape, ship, p[0] + dir[0], p[1], p[2]) && shipPassable(shape, ship, p[0] + dir[0], p[1] - 1, p[2])
                        && shipPassable(shape, ship, p[0], p[1], p[2] + dir[1]) && shipPassable(shape, ship, p[0], p[1] - 1, p[2] + dir[1]))) {
                    continue;
                }
                for (int dd = -1; dd <= 3; dd++) {
                    int d = p[1] + dd;
                    boolean clear = shipPassable(shape, ship, x, d, z) && shipPassable(shape, ship, x, d - 1, z)
                            && (dd >= 0 || shipPassable(shape, ship, p[0], p[1] - 2, p[2]));
                    Material feet = shape.sample(x, d, z);
                    if (clear && (shipSolid(shape, ship, x, d + 1, z) || feet == Material.ROPE || feet == Material.WORN_ROPE || ladder(feet))) {
                        queue.add(new int[] {x, d, z});
                        break;
                    }
                    if (!clear) {
                        if (dd >= 0) {
                            break;
                        }
                    }
                }
            }
        }
        return null;
    }

    @Test
    void relicNichesAreWalledIn() {
        for (int i = 0; i < SEEDS.length; i++) {
            AbyssShape shape = shape(i);
            List<int[]> niches = shape.routes().fault().niches();
            assertTrue(niches.size() >= 60 && niches.size() <= 80, "seed " + SEEDS[i] + ": " + niches.size() + " niches");
            for (int[] n : niches) {
                int px = n[0];
                int d = n[1];
                int pz = n[2];
                // The pot: rock all round but for the plug, rock above and below.
                assertEquals(Material.ROCK, shape.sample(px, d, pz), "pot place");
                assertEquals(Material.ROCK, shape.sample(px, d - 1, pz), "above the pot");
                assertEquals(Material.ROCK, shape.sample(px, d + 1, pz), "under the pot");
                int[][] around = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                for (int[] a : around) {
                    if (px + a[0] == n[3] && pz + a[1] == n[4]) {
                        continue;
                    }
                    assertEquals(Material.ROCK, shape.sample(px + a[0], d, pz + a[1]), "beside the pot");
                }
                // The plug touches the way: the block before it (away from the pot) is air with a floor.
                int wx = 2 * n[3] - px;
                int wz = 2 * n[4] - pz;
                assertEquals(1, Math.abs(n[3] - px) + Math.abs(n[4] - pz), "plug next to the pot");
                assertTrue(passable(shape.sample(wx, d, wz)) && standable(shape.sample(wx, d + 1, wz)),
                        "seed " + SEEDS[i] + ": niche at " + px + " " + d + " " + pz + " off the way");
            }
        }
    }

    @Test
    void refugesAndNests() {
        for (int i = 0; i < SEEDS.length; i++) {
            AbyssShape shape = shape(i);
            FaultNetwork fault = shape.routes().fault();
            // A refuge every ~500 m on each itinerary (checked by the camp test of the routes too), each with its bed.
            long beds = fault.furniture().stream().filter(f -> f[3] == FaultNetwork.BED_HEAD).count();
            assertEquals(fault.rooms(FaultNetwork.Kind.REFUGE).size(), beds, "every refuge has its bed");
            for (int[] f : fault.furniture()) {
                assertTrue(shape.routes().inCamp(f[0], f[1], f[2]), "furniture outside its refuge");
            }
            // A nest every 100–200 m of depth.
            assertTrue(fault.cups.size() >= 20, fault.cups.size() + " nests");
            assertTrue(fault.nests().stream().allMatch(n -> n[1] > FaultNetwork.TOP && n[1] < FaultNetwork.BOTTOM));
        }
    }

    @Test
    void networkStaysInFrontOfTheShell() {
        for (int i = 0; i < SEEDS.length; i++) {
            AbyssShape shape = shape(i);
            FaultNetwork fault = shape.routes().fault();
            for (FaultNetwork.Element element : fault.elements) {
                for (int d = element.dLo; d <= element.dHi; d += 3) {
                    for (int x : new int[] {element.x0, element.x1}) {
                        for (int z : new int[] {element.z0, element.z1}) {
                            double r = shape.location().distance(x + 0.5, z + 0.5);
                            if (r > shape.shellRadius(d) - AbyssShape.SHELL_FRINGE
                                    && element.part(x, d, z) != FaultNetwork.Part.NONE) {
                                throw new AssertionError("seed " + SEEDS[i] + ": " + element.getClass().getSimpleName() + " reaches the shell at "
                                        + x + ", " + d + ", " + z);
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    void aChunkOfTheFaultIsQuick() {
        AbyssShape shape = shape(0);
        double vr = shape.voidRadius(4000);
        long total = 0;
        int chunks = 0;
        for (int c = 0; c < 24; c++) {
            double angle = c * Math.PI / 12;
            int cx = (int) Math.floor((vr + 60) * Math.cos(angle)) & ~15;
            int cz = (int) Math.floor((vr + 60) * Math.sin(angle)) & ~15;
            long start = System.nanoTime();
            // What the terrain writer does over the layer: classify 4×4×4 boxes, sample the mixed ones.
            for (int d = FaultNetwork.TOP; d < FaultNetwork.BOTTOM; d += 4) {
                for (int x = cx; x < cx + 16; x += 4) {
                    for (int z = cz; z < cz + 16; z += 4) {
                        if (shape.classify(x, z, x + 3, z + 3, d, d + 3) == AbyssShape.Region.MIXED) {
                            for (int dy = 0; dy < 4; dy++) {
                                for (int dx = 0; dx < 4; dx++) {
                                    for (int dz = 0; dz < 4; dz++) {
                                        shape.sample(x + dx, d + dy, z + dz);
                                    }
                                }
                            }
                        }
                    }
                }
            }
            total += System.nanoTime() - start;
            chunks++;
        }
        double ms = total / 1e6 / chunks;
        System.out.printf("layer 3 chunk (d %d–%d, shape): %.1f ms on average%n", FaultNetwork.TOP, FaultNetwork.BOTTOM, ms);
        assertTrue(ms < 150, ms + " ms");
    }
}
