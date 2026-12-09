package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.abysse.worldgen.shape.AbyssShape.Material;
import fr.abysse.worldgen.shape.AbyssShape.Region;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * The ruined city of layer 6 on the real terrain function: exact classification, a safe way down
 * from every terrace, chests only where the city put them, and a walker (no jump higher than one
 * block, no drop deeper than three, ladders) that goes from the elevator foot down the first
 * terraces, down a terrace in the middle and from the last way down to the start of layer 7.
 */
class CityTest {
    private static final long[] SEEDS = {42L, -987654321L, 123456789L};
    private static final int MAX_DROP = 3;
    private static final int SEARCH_LIMIT = 600_000;

    private static AbyssShape shape(long seed) {
        return new AbyssShape(seed, new AbyssLocation(0, 0), 1.0);
    }

    private static boolean safe(int type) {
        String name = AbyssCity.wayName(type);
        return name.equals("stairs") || name.equals("spiral") || name.equals("sewer");
    }

    @Test
    void terracesSpanTheLayer() {
        for (long seed : SEEDS) {
            AbyssCity city = shape(seed).routes().city();
            assertEquals(AbyssCity.FIRST_FEET, city.feetBase(0));
            assertEquals(AbyssCity.LAST_FEET, city.feetBase(city.levels() - 1));
            for (int k = 1; k < city.levels(); k++) {
                int gap = city.feetBase(k) - city.feetBase(k - 1);
                assertTrue(gap >= 50 && gap <= 80, "seed " + seed + " gap " + gap + " above terrace " + k);
                // Room under a terrace for two stories even on its highest band.
                assertTrue(city.feetBase(k) - 2 * AbyssCity.STEP - city.ceiling(k) >= 30, "seed " + seed + " terrace " + k);
            }
            int[] start = city.routeStart();
            assertEquals(AbyssCity.LAST_FEET, start[1]);
        }
    }

    @Test
    void everyTerraceHasASafeWayDown() {
        for (long seed : SEEDS) {
            AbyssCity city = shape(seed).routes().city();
            int total = 0;
            for (int k = 0; k < city.levels() - 1; k++) {
                List<int[]> ways = city.ways(k);
                assertFalse(ways.isEmpty(), "seed " + seed + " terrace " + k + " has no way down");
                assertTrue(safe(ways.get(0)[0]), "seed " + seed + " terrace " + k + " first way is " + AbyssCity.wayName(ways.get(0)[0]));
                for (int[] way : ways) {
                    assertEquals(k, city.level(way[2]), "entry on terrace " + k);
                    assertEquals(k + 1, city.level(way[5]), "exit on terrace " + (k + 1));
                }
                total += ways.size();
            }
            assertTrue(total >= 2 * (city.levels() - 1) * 8 / 10, "seed " + seed + " only " + total + " ways");
            assertTrue(city.ways(city.levels() - 1).isEmpty());
        }
    }

    @Test
    void classificationIsExact() {
        Random random = new Random(7);
        Map<Region, Integer> counts = new EnumMap<>(Region.class);
        for (long seed : SEEDS) {
            AbyssShape shape = shape(seed);
            AbyssCity city = shape.routes().city();
            for (int i = 0; i < 400; i++) {
                int k = random.nextInt(city.levels());
                double r = random.nextDouble() * 560;
                double a = random.nextDouble() * Math.PI * 2;
                int size = i % 2 == 0 ? 4 : 16;
                int x0 = Math.floorDiv((int) (Math.cos(a) * r), size) * size;
                int z0 = Math.floorDiv((int) (Math.sin(a) * r), size) * size;
                int d0 = city.ceiling(k) + random.nextInt(Math.max(1, city.under(k) - city.ceiling(k) - size + 2));
                int d1 = d0 + size - 1;
                CaveGrid grid = shape.caveGrid(x0, z0, d0, d1);
                Region region = shape.classify(x0, z0, x0 + size - 1, z0 + size - 1, d0, d1, grid);
                counts.merge(region, 1, Integer::sum);
                if (region == Region.MIXED) {
                    continue;
                }
                Material expected = region == Region.ALL_VOID ? Material.VOID : region == Region.ALL_ROCK ? Material.ROCK : null;
                assertNotNull(expected, "seed " + seed + " unexpected " + region);
                for (int x = x0; x < x0 + size; x++) {
                    for (int z = z0; z < z0 + size; z++) {
                        for (int d = d0; d <= d1; d++) {
                            assertEquals(expected, shape.sample(x, d, z), "seed " + seed + " at " + x + "," + d + "," + z);
                        }
                    }
                }
            }
        }
        // The fast paths must be used.
        assertTrue(counts.getOrDefault(Region.ALL_VOID, 0) > 20, counts.toString());
        assertTrue(counts.getOrDefault(Region.ALL_ROCK, 0) > 20, counts.toString());
    }

    @Test
    void chestsStandInBuildings() {
        for (long seed : SEEDS) {
            AbyssShape shape = shape(seed);
            AbyssCity city = shape.routes().city();
            int found = 0;
            for (int k = 0; k < city.levels(); k += 5) {
                List<long[]> chests = city.chests(-160, -160, 160, 160, city.ceiling(k), city.under(k));
                for (long[] chest : chests) {
                    assertEquals(chest[4] == 1 ? CityPart.VILLAGE_CHEST : CityPart.CHEST, city.at((int) chest[0], (int) chest[1], (int) chest[2]));
                    assertEquals(Material.CITY, shape.sample((int) chest[0], (int) chest[1], (int) chest[2]));
                }
                found += chests.size();
            }
            assertTrue(found > 10, "seed " + seed + " only " + found + " chests");
        }
    }

    @Test
    void campsAreRestPlaces() {
        for (long seed : SEEDS) {
            AbyssCity city = shape(seed).routes().city();
            int camps = 0;
            for (int k = 0; k < city.levels(); k++) {
                int[] camp = city.camp(k);
                if (camp == null) {
                    continue;
                }
                camps++;
                // The door of the camp: one step south of it lies inside the room.
                boolean inside = false;
                for (int dz = 1; dz <= 3 && !inside; dz++) {
                    inside = city.inCamp(camp[0], camp[1], camp[2] + dz);
                }
                assertTrue(inside, "seed " + seed + " camp of terrace " + k + " at " + camp[0] + "," + camp[1] + "," + camp[2]);
            }
            assertTrue(camps >= 8, "seed " + seed + " only " + camps + " camps");
        }
    }

    @Test
    void walkerGoesDownTheCity() {
        for (long seed : SEEDS) {
            AbyssShape shape = shape(seed);
            AbyssCity city = shape.routes().city();
            Walker walker = new Walker(shape);
            int last = city.levels() - 1;
            int middle = last / 2;
            int[] from = shape.routes().front().routeStart();
            for (int k : new int[] {0, 1, 2, middle, last - 1}) {
                if (k == middle || k == last - 1) {
                    // Start on that terrace where the previous way down arrives.
                    int[] prev = city.ways(k - 1).get(0);
                    from = new int[] {prev[4], prev[5], prev[6]};
                }
                int[] way = city.ways(k).get(0);
                String label = "seed " + seed + " terrace " + k + " " + AbyssCity.wayName(way[0]);
                walker.walk(from, new int[] {way[1], way[2], way[3]}, -1, label + " to its entry");
                walker.walk(new int[] {way[1], way[2], way[3]}, new int[] {way[4], way[5], way[6]}, k + 1, label + " down");
                from = new int[] {way[4], way[5], way[6]};
            }
            walker.walk(from, city.routeStart(), -1, "seed " + seed + " last terrace to the start of layer 7");
        }
    }

    @Test
    void everyWayOfSomeTerracesCanBeWalked() {
        for (long seed : SEEDS) {
            AbyssShape shape = shape(seed);
            AbyssCity city = shape.routes().city();
            Walker walker = new Walker(shape);
            for (int k = 3; k < city.levels() - 1; k += 9) {
                for (int[] way : city.ways(k)) {
                    walker.walk(new int[] {way[1], way[2], way[3]}, new int[] {way[4], way[5], way[6]}, k + 1,
                            "seed " + seed + " terrace " + k + " " + AbyssCity.wayName(way[0]));
                }
            }
        }
    }

    @Test
    void livingCityIsInhabitable() {
        for (long seed : SEEDS) {
            AbyssShape shape = shape(seed);
            AbyssCity city = shape.routes().city();
            Walker walker = new Walker(shape);
            int k = city.villageLevel();
            int[] square = city.villageSquare();
            assertEquals(k, city.level(square[1]));
            assertTrue(city.inVillage(square[0], square[1], square[2]));
            assertTrue(city.inCamp(square[0], square[1], square[2]), "the living city is a camp");
            List<CityVillage.Dweller> dwellers = city.dwellers();
            assertEquals(NarehateRole.values().length, dwellers.size());
            for (CityVillage.Dweller dweller : dwellers) {
                int[] bed = dweller.bed();
                String label = "seed " + seed + " " + dweller.role().id();
                assertEquals(CityPart.BED_HEAD, city.at(bed[0], bed[1], bed[2]), label + " bed head");
                assertEquals(CityPart.BED_FOOT, city.at(bed[0], bed[1], bed[2] - 1), label + " bed foot");
                assertEquals(Material.CITY, shape.sample(bed[0], bed[1], bed[2]), label + " bed inside the void");
                assertTrue(city.inVillage(dweller.work()[0], dweller.work()[1], dweller.work()[2]), label + " works in the city");
                // From beside the bed to the place of work, and from there to the square.
                walker.walk(new int[] {bed[0] - 1, bed[1], bed[2]}, dweller.work(), -1, label + " to work");
                walker.walk(dweller.work(), square, -1, label + " to the square");
            }
            // The chests of the dwellers are where the city put them.
            int chests = 0;
            for (long[] chest : city.chests(square[0] - 60, square[2] - 60, square[0] + 60, square[2] + 60, city.ceiling(k), city.under(k))) {
                if (chest[4] == 1) {
                    chests++;
                    assertTrue(city.inVillage((int) chest[0], (int) chest[1], (int) chest[2]));
                }
            }
            assertTrue(chests >= NarehateRole.values().length, "seed " + seed + " only " + chests + " dweller chests");
            // No way down ends in the living city, and its terrace can be left from the square.
            for (int t : new int[] {k - 1, k}) {
                for (int[] way : city.ways(t)) {
                    assertFalse(city.inVillage(way[1], way[2], way[3]), "seed " + seed + " way entry in the city");
                    assertFalse(city.inVillage(way[4], way[5], way[6]), "seed " + seed + " way exit in the city");
                }
            }
            int[] way = city.ways(k).get(0);
            walker.walk(square, new int[] {way[1], way[2], way[3]}, -1, "seed " + seed + " square to the way down");
        }
    }

    /** Best-first search over standing places, on the real shape. */
    private static final class Walker {
        private final AbyssShape shape;
        private final AbyssCity city;
        private final IdoFront front;
        private final Map<Long, Integer> cache = new HashMap<>();

        Walker(AbyssShape shape) {
            this.shape = shape;
            this.city = shape.routes().city();
            this.front = shape.routes().front();
        }

        private static long key(int x, int d, int z) {
            return ((long) (x + 4096) << 40) | ((long) d << 16) | (z + 4096);
        }

        /** 0 solid, 1 passable, 2 ladder. */
        private int kind(int x, int d, int z) {
            return cache.computeIfAbsent(key(x, d, z), k -> {
                Material m = shape.sample(x, d, z);
                return switch (m) {
                    case VOID, PATH, CAVE -> 1;
                    case LADDER_NORTH, LADDER_SOUTH, LADDER_WEST, LADDER_EAST -> 2;
                    case CITY -> {
                        CityPart part = city.at(x, d, z);
                        yield part.ladder() ? 2 : part.passable() ? 1 : 0;
                    }
                    case FRONT -> front.at(x, d, z) == IdoFront.Part.AIR ? 1 : 0;
                    default -> 0;
                };
            });
        }

        private boolean open(int x, int d, int z) {
            return kind(x, d, z) != 0;
        }

        private boolean stands(int x, int d, int z) {
            return open(x, d, z) && open(x, d - 1, z)
                    && (kind(x, d + 1, z) != 1 || kind(x, d, z) == 2);
        }

        /**
         * Walks from {@code from} to within 2 blocks of {@code to}; with {@code terrace} ≥ 0 any
         * standing place on that terrace near the target also counts.
         */
        void walk(int[] from, int[] to, int terrace, String label) {
            int[] start = settle(from, label + " start");
            PriorityQueue<long[]> queue = new PriorityQueue<>((a, b) -> Long.compare(a[0], b[0]));
            Map<Long, Integer> seen = new HashMap<>();
            queue.add(new long[] {h(start, to), start[0], start[1], start[2], 0});
            seen.put(key(start[0], start[1], start[2]), 0);
            int expanded = 0;
            long best = Long.MAX_VALUE;
            int[] bestAt = start;
            while (!queue.isEmpty()) {
                long[] n = queue.poll();
                int x = (int) n[1];
                int d = (int) n[2];
                int z = (int) n[3];
                int g = (int) n[4];
                long left = h(new int[] {x, d, z}, to);
                if (left < best) {
                    best = left;
                    bestAt = new int[] {x, d, z};
                }
                if (Math.abs(x - to[0]) <= 2 && Math.abs(z - to[2]) <= 2 && Math.abs(d - to[1]) <= 2
                        || terrace >= 0 && city.level(d) == terrace && Math.abs(x - to[0]) + Math.abs(z - to[2]) <= 6) {
                    return;
                }
                if (++expanded > SEARCH_LIMIT) {
                    break;
                }
                for (int[] next : moves(x, d, z)) {
                    long k = key(next[0], next[1], next[2]);
                    int cost = g + 1;
                    Integer old = seen.get(k);
                    if (old == null || old > cost) {
                        seen.put(k, cost);
                        queue.add(new long[] {cost + 2L * h(next, to), next[0], next[1], next[2], cost});
                    }
                }
            }
            throw new AssertionError(label + ": stuck at " + bestAt[0] + "," + bestAt[1] + "," + bestAt[2]
                    + " (" + best + " from " + to[0] + "," + to[1] + "," + to[2] + ", expanded " + expanded + ")");
        }

        private static long h(int[] p, int[] to) {
            return Math.abs(p[0] - to[0]) + Math.abs(p[2] - to[2]) + Math.abs(p[1] - to[1]);
        }

        /** The standing place at or just below a point (a target may be given at feet or floor level). */
        private int[] settle(int[] p, String label) {
            for (int dd = -2; dd <= 3; dd++) {
                if (stands(p[0], p[1] + dd, p[2])) {
                    return new int[] {p[0], p[1] + dd, p[2]};
                }
            }
            throw new AssertionError(label + ": nowhere to stand at " + p[0] + "," + p[1] + "," + p[2]);
        }

        private List<int[]> moves(int x, int d, int z) {
            List<int[]> moves = new java.util.ArrayList<>();
            int here = kind(x, d, z);
            if (here == 2 || kind(x, d + 1, z) == 2) {
                if (stands(x, d + 1, z)) {
                    moves.add(new int[] {x, d + 1, z});
                }
            }
            if (here == 2 && stands(x, d - 1, z)) {
                moves.add(new int[] {x, d - 1, z});
            }
            boolean jump = open(x, d - 2, z);
            for (int[] dir : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int nx = x + dir[0];
                int nz = z + dir[1];
                if (jump && stands(nx, d - 1, nz)) {
                    moves.add(new int[] {nx, d - 1, nz});
                }
                if (!open(nx, d, nz) || !open(nx, d - 1, nz)) {
                    continue;
                }
                for (int drop = 0; drop <= MAX_DROP; drop++) {
                    if (drop > 0 && !open(nx, d + drop, nz)) {
                        break;
                    }
                    if (stands(nx, d + drop, nz)) {
                        moves.add(new int[] {nx, d + drop, nz});
                        break;
                    }
                }
            }
            return moves;
        }
    }
}
