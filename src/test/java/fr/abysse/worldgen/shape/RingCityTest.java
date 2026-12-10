package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.abysse.worldgen.shape.RingTerrain.District;
import java.util.ArrayDeque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.IntBinaryOperator;
import org.junit.jupiter.api.Test;

/** The ring city of Orth (series 2, step 3): its quarters, the rim road, the port tunnel, the useful centre. */
class RingCityTest {
    private static final long[] SEEDS = {42L, -7_316_045_811L, 0x5EED_ABCDL};
    private static final IntBinaryOperator SEA_FLOOR = (x, z) -> 40;

    /** The town over the terrain, block by block, with the plans of the chunks cached. */
    private static final class World {
        final AbyssShape shape;
        final RingCity city;
        final RingTerrain ring;
        final Map<Long, RingCity.Plan> plans = new HashMap<>();
        long planNanos;
        int planned;

        World(long seed) {
            shape = new AbyssShape(seed, AbyssLocation.fromSeed(seed, AbyssLocation.DEFAULT_DISTANCE), 1.0);
            city = new RingCity(shape);
            ring = shape.ring();
        }

        RingCity.Plan plan(int x, int z) {
            int cx = x >> 4;
            int cz = z >> 4;
            long key = ((long) cx << 32) ^ (cz & 0xffffffffL);
            if (!plans.containsKey(key)) {
                long start = System.nanoTime();
                RingCity.Plan plan = city.plan(cx, cz);
                planNanos += System.nanoTime() - start;
                planned++;
                plans.put(key, plan);
            }
            return plans.get(key);
        }

        int code(int x, int y, int z) {
            RingCity.Plan plan = plan(x, z);
            return plan == null ? 0 : plan.code(x, y, z);
        }

        /** A block a player can stand on (or in the way of a player). */
        boolean solid(int x, int y, int z) {
            int code = code(x, y, z);
            if (code != 0) {
                return !OrthPart.of(code).passable();
            }
            if (ring.zone(x, z) == RingTerrain.Zone.HOLE) {
                return false;
            }
            return y <= ring.top(x, z, SEA_FLOOR);
        }

        /** Feet can stand here: a floor below, two free blocks, no water at the feet. */
        boolean stand(int x, int y, int z) {
            int feet = code(x, y, z);
            boolean water = feet != 0 && OrthPart.of(feet) == OrthPart.WATER;
            return solid(x, y - 1, z) && !solid(x, y, z) && !solid(x, y + 1, z) && !water;
        }

        int[] column(double angle, double r) {
            AbyssLocation l = shape.location();
            return new int[] {(int) Math.floor(l.centerX() + Math.cos(angle) * r), (int) Math.floor(l.centerZ() + Math.sin(angle) * r)};
        }
    }

    @Test
    void sixQuartersAllRoundTheRing() {
        for (long seed : SEEDS) {
            World w = new World(seed);
            double total = 0;
            for (District d : District.values()) {
                total += Math.toDegrees(d.width);
                int[] feet = w.city.districtFeet(d);
                assertEquals(d, w.city.district(feet[0], feet[1], feet[2]), "seed " + seed + ": middle of " + d.id);
            }
            assertEquals(360.0, total, 1e-6);
            Set<District> inhabited = EnumSet.noneOf(District.class);
            for (RingCity.Resident r : w.city.residents()) {
                inhabited.add(r.district());
            }
            assertEquals(EnumSet.complementOf(EnumSet.of(District.DOWNTOWN)), inhabited, "seed " + seed + ": inhabitants in every decorative quarter");
            assertTrue(w.city.sails().size() >= 20, "seed " + seed + ": windmills " + w.city.sails().size());
        }
    }

    /** The road along the rim goes all the way round: a floor at every step, never more than one block up or down. */
    @Test
    void rimRoadIsAnUnbrokenLoop() {
        for (long seed : SEEDS) {
            World w = new World(seed);
            double r = w.ring.rim() + (RingTerrain.ROAD_IN + RingTerrain.ROAD_OUT) / 2.0;
            int steps = (int) Math.ceil(2 * Math.PI * r * 2);
            int previous = Integer.MIN_VALUE;
            int first = Integer.MIN_VALUE;
            int[] last = null;
            for (int i = 0; i <= steps; i++) {
                double a = 2 * Math.PI * i / steps;
                int[] c = w.column(a, r);
                if (last != null && last[0] == c[0] && last[1] == c[1]) {
                    continue;
                }
                int feet = Integer.MIN_VALUE;
                int from = previous == Integer.MIN_VALUE ? RingTerrain.RIM_TOP + 12 : previous + 1;
                int to = previous == Integer.MIN_VALUE ? RingTerrain.RIM_TOP - 12 : previous - 1;
                for (int y = from; y >= to; y--) {
                    if (w.stand(c[0], y, c[1])) {
                        feet = y;
                        break;
                    }
                }
                assertNotEquals(Integer.MIN_VALUE, feet, "seed " + seed + ": road broken at " + c[0] + " " + c[1]
                        + " (" + Math.round(Math.toDegrees(a)) + "°, coming from feet " + previous + ")");
                if (first == Integer.MIN_VALUE) {
                    first = feet;
                }
                previous = feet;
                last = c;
            }
            assertTrue(Math.abs(previous - first) <= 1, "seed " + seed + ": the loop closes");
        }
    }

    /** From the quay, through the mountain, up to the top terrace of the centre. */
    @Test
    void portTunnelLeadsToTheCentre() {
        for (long seed : SEEDS) {
            World w = new World(seed);
            int[] outer = w.city.tunnelOuter();
            int[] inner = w.city.tunnelInner();
            assertEquals(District.DOWNTOWN, w.ring.district(w.ring.angle(inner[0], inner[2])), "seed " + seed + ": tunnel top in the centre");
            assertTrue(w.city.quay(outer[0], outer[2]), "seed " + seed + ": tunnel foot on the quay");
            int x0 = Math.min(outer[0], inner[0]) - 8;
            int x1 = Math.max(outer[0], inner[0]) + 8;
            int z0 = Math.min(outer[2], inner[2]) - 8;
            int z1 = Math.max(outer[2], inner[2]) + 8;
            int[] start = find(w, outer);
            int[] goal = find(w, inner);
            assertNotNull(start, "seed " + seed + ": standing at the tunnel foot");
            assertNotNull(goal, "seed " + seed + ": standing at the tunnel top");
            Set<Long> seen = new HashSet<>();
            ArrayDeque<int[]> queue = new ArrayDeque<>();
            queue.add(start);
            seen.add(RingCity.key(start[0], start[1], start[2]));
            boolean reached = false;
            while (!queue.isEmpty() && !reached) {
                int[] p = queue.poll();
                for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int x = p[0] + d[0];
                    int z = p[2] + d[1];
                    if (x < x0 || x > x1 || z < z0 || z > z1) {
                        continue;
                    }
                    for (int dy = 1; dy >= -1; dy--) {
                        int y = p[1] + dy;
                        // Going up needs head room above the start; going down needs room above the next block.
                        if (dy == 1 && w.solid(p[0], p[1] + 2, p[2]) || dy == -1 && w.solid(x, y + 2, z)) {
                            continue;
                        }
                        if (w.stand(x, y, z) && seen.add(RingCity.key(x, y, z))) {
                            if (x == goal[0] && y == goal[1] && z == goal[2]) {
                                reached = true;
                            }
                            queue.add(new int[] {x, y, z});
                        }
                    }
                }
            }
            assertTrue(reached, "seed " + seed + ": walk from the quay " + java.util.Arrays.toString(start)
                    + " to the centre " + java.util.Arrays.toString(goal) + " (" + seen.size() + " places reached)");
        }
    }

    private static int[] find(World w, int[] at) {
        for (int dy = 0; dy <= 3; dy++) {
            for (int s : new int[] {0, 1, -1}) {
                if (w.stand(at[0], at[1] + s * dy, at[2])) {
                    return new int[] {at[0], at[1] + s * dy, at[2]};
                }
            }
        }
        return null;
    }

    /** Every useful building and every citizen with a trade is in the centre; no inhabitant lives there. */
    @Test
    void usefulPlacesOnlyInTheCentre() {
        for (long seed : SEEDS) {
            World w = new World(seed);
            Set<String> ids = new HashSet<>();
            for (RingCity.Place place : w.city.places()) {
                ids.add(place.id());
                if (!place.id().equals("tunnel")) {
                    int[] e = place.entry();
                    assertEquals(District.DOWNTOWN, w.ring.district(w.ring.angle(e[0], e[2])), "seed " + seed + ": " + place.id());
                }
            }
            assertTrue(ids.containsAll(Set.of("guild", "market", "forge", "inn", "orphanage", "museum", "platform", "mill", "harbour", "tunnel")),
                    "seed " + seed + ": places " + ids);
            assertEquals(8, w.city.spots().size(), "seed " + seed + ": one spot per trade");
            for (RingCity.Spot spot : w.city.spots()) {
                for (int[] p : new int[][] {spot.work(), spot.home()}) {
                    assertEquals(District.DOWNTOWN, w.ring.district(w.ring.angle(p[0], p[2])), "seed " + seed + ": " + spot.role());
                }
            }
            for (RingCity.Resident r : w.city.residents()) {
                assertNotEquals(District.DOWNTOWN, r.district());
                assertEquals(r.district(), w.ring.district(w.ring.angle(r.spot()[0], r.spot()[2])), "seed " + seed + ": inhabitant in its quarter");
            }
            assertFalse(w.city.frames().isEmpty(), "seed " + seed + ": relic frames in the museum");
        }
    }

    /** Beyond the outer cliff only the port stands above the sea. */
    @Test
    void nothingBuiltOverTheSeaButThePort() {
        for (long seed : SEEDS) {
            World w = new World(seed);
            for (int i = 0; i < 1440; i++) {
                double a = 2 * Math.PI * i / 1440;
                double cliff = w.ring.cliff(a);
                for (double r = cliff + 2; r < cliff + 60; r += 1.0) {
                    int[] c = w.column(a, r);
                    if (w.city.quay(c[0], c[1])) {
                        continue;
                    }
                    for (int y = RingTerrain.SEA + 1; y <= RingCity.Y_HI; y += 1) {
                        int code = w.code(c[0], y, c[1]);
                        assertTrue(code == 0 || OrthPart.of(code) == OrthPart.AIR,
                                "seed " + seed + ": " + OrthPart.of(code) + " over the sea at " + c[0] + " " + y + " " + c[1]);
                    }
                }
            }
        }
    }

    /** Planning a chunk of the town takes far less than the 100 ms allowed. */
    @Test
    void chunksArePlannedQuickly() {
        World w = new World(42L);
        AbyssLocation l = w.shape.location();
        int reach = (int) (w.ring.plateauOuter() + 140);
        int chunks = 0;
        long nanos = 0;
        for (int cx = (l.centerX() - reach) >> 4; cx <= (l.centerX() + reach) >> 4; cx += 3) {
            for (int cz = (l.centerZ() - reach) >> 4; cz <= (l.centerZ() + reach) >> 4; cz += 3) {
                if (!w.city.touches(cx << 4, cz << 4, (cx << 4) + 15, (cz << 4) + 15)) {
                    continue;
                }
                long start = System.nanoTime();
                w.city.plan(cx, cz);
                nanos += System.nanoTime() - start;
                chunks++;
            }
        }
        double average = nanos / 1e6 / chunks;
        System.out.printf("ring city: %d chunks planned, %.2f ms on average%n", chunks, average);
        assertTrue(chunks > 500);
        assertTrue(average < 100.0, "average " + average + " ms");
    }
}
