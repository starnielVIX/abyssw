package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class OrthTownTest {
    private static final long[] SEEDS = {42L, 7L, -99L};

    /** Rolling island ground, the sea floor beyond the coast. */
    private static OrthTown town(long seed) {
        AbyssShape shape = new AbyssShape(seed, new AbyssLocation(0, 0), 1.0);
        AbyssWaterfalls waterfalls = new AbyssWaterfalls(seed, shape);
        return new OrthTown(seed, shape, waterfalls, (x, z) -> {
            double r = Math.hypot(x, z);
            if (r > shape.ring().cliff(Math.atan2(z, x)) - 30) {
                return 46;
            }
            return 1 + (int) Math.round(74 + 7 * Math.sin(x / 53.0) + 6 * Math.cos(z / 41.0));
        });
    }

    @Test
    void everyTradeHasItsPlace() {
        for (long seed : SEEDS) {
            OrthTown town = town(seed);
            Set<String> roles = new HashSet<>();
            for (OrthTown.Spot spot : town.spots()) {
                roles.add(spot.role());
            }
            assertEquals(Set.of("guild_master", "appraiser", "curator", "smith", "innkeeper", "matron", "miller", "harbour_master"), roles,
                    "seed " + seed + ": " + roles);
            long houses = town.buildingList().stream().filter(b -> b[0].equals("house")).count();
            assertTrue(houses >= 6, "seed " + seed + ": " + houses + " houses");
            assertTrue(town.frames().size() >= 6, "museum frames");
            assertTrue(town.avenueLength() >= 60, "avenue " + town.avenueLength());
        }
    }

    @Test
    void clearOfTheRoutes() {
        for (long seed : SEEDS) {
            AbyssShape shape = new AbyssShape(seed, new AbyssLocation(0, 0), 1.0);
            OrthTown town = town(seed);
            int[] b = town.bounds();
            int dTop = 64 - town.yHi() - 40;
            int dBottom = 64 - town.yLo() + 20;
            for (int x = b[0]; x <= b[2]; x += 2) {
                for (int z = b[1]; z <= b[3]; z += 2) {
                    if (town.kind(x, z) == OrthTown.NONE) {
                        continue;
                    }
                    assertFalse(shape.routes().mayTouch(x - 1, z - 1, x + 1, z + 1, dTop, dBottom), "seed " + seed + " route at " + x + " " + z);
                }
            }
        }
    }

    /** Feet height of a column, in half blocks, or MIN if nobody can stand there. */
    private static int feet(OrthTown town, int x, int z) {
        int k = town.kind(x, z);
        if (k != OrthTown.TOWN && k != OrthTown.PIER) {
            return Integer.MIN_VALUE;
        }
        int g = town.ground(x, z);
        int top = town.code(x, g, z);
        if (top == 0 || !OrthPart.of(top).full() && OrthPart.of(top) != OrthPart.STAIR) {
            return Integer.MIN_VALUE;
        }
        int f = g + 1;
        int half = 0;
        int above = town.code(x, f, z);
        if (above != 0 && OrthPart.of(above) == OrthPart.SLAB) {
            half = 1;
            f++;
        } else if (above != 0 && !OrthPart.of(above).passable()) {
            return Integer.MIN_VALUE;
        }
        int head = town.code(x, f + (half == 1 ? 0 : 1), z);
        if (head != 0 && !OrthPart.of(head).passable()) {
            return Integer.MIN_VALUE;
        }
        if (half == 1 && town.code(x, f, z) != 0 && !OrthPart.of(town.code(x, f, z)).passable()) {
            return Integer.MIN_VALUE;
        }
        return 2 * (g + 1) + half;
    }

    @Test
    void walkableFromTheSquare() {
        int[] dx = {1, -1, 0, 0};
        int[] dz = {0, 0, 1, -1};
        for (long seed : SEEDS) {
            OrthTown town = town(seed);
            int[] start = town.plaza();
            Map<Long, Integer> seen = new HashMap<>();
            ArrayDeque<int[]> queue = new ArrayDeque<>();
            int f0 = feet(town, start[0], start[2]);
            assertTrue(f0 != Integer.MIN_VALUE, "seed " + seed + ": square not standable");
            queue.add(new int[] {start[0], start[2]});
            seen.put(key(start[0], start[2]), f0);
            while (!queue.isEmpty()) {
                int[] p = queue.poll();
                int f = seen.get(key(p[0], p[1]));
                for (int d = 0; d < 4; d++) {
                    int x = p[0] + dx[d];
                    int z = p[1] + dz[d];
                    if (seen.containsKey(key(x, z))) {
                        continue;
                    }
                    int g = feet(town, x, z);
                    if (g == Integer.MIN_VALUE || Math.abs(g - f) > 2) {
                        continue;
                    }
                    seen.put(key(x, z), g);
                    queue.add(new int[] {x, z});
                }
            }
            List<int[]> targets = new java.util.ArrayList<>();
            for (OrthTown.Spot spot : town.spots()) {
                targets.add(spot.work());
            }
            targets.add(town.platformEnd());
            targets.add(town.pierEnd());
            for (int[] t : targets) {
                assertNotNull(seen.get(key(t[0], t[2])), "seed " + seed + ": cannot walk to " + t[0] + " " + t[1] + " " + t[2]);
            }
            if (seed == 42L) {
                print(town, seen);
            }
        }
    }

    private static long key(int x, int z) {
        return (long) x << 32 | (z & 0xFFFFFFFFL);
    }

    private static void print(OrthTown town, Map<Long, Integer> seen) {
        int[] b = town.bounds();
        StringBuilder sb = new StringBuilder();
        for (int z = b[1]; z <= b[3]; z++) {
            for (int x = b[0]; x <= b[2]; x++) {
                int k = town.kind(x, z);
                char c = ' ';
                if (k == OrthTown.OPEN) {
                    c = 'o';
                } else if (k == OrthTown.SLOPE) {
                    c = town.distance(x, z) < 4 ? ',' : ' ';
                } else if (k == OrthTown.TOWN || k == OrthTown.PIER) {
                    int g = town.ground(x, z);
                    int top = town.code(x, g + 1, z);
                    int roof = 0;
                    for (int y = g + 4; y < g + 20; y++) {
                        if (town.code(x, y, z) != 0 && OrthPart.of(town.code(x, y, z)) != OrthPart.AIR) {
                            roof = town.code(x, y, z);
                        }
                    }
                    if (roof != 0 && (OrthPart.of(roof) == OrthPart.ROOF_STAIR || OrthPart.of(roof) == OrthPart.ROOF_FULL)) {
                        c = '^';
                    } else if (top != 0 && OrthPart.of(top) == OrthPart.PARAPET) {
                        c = '#';
                    } else if (seen.containsKey(key(x, z))) {
                        c = '.';
                    } else {
                        c = 'x';
                    }
                    if (OrthPart.of(town.code(x, g, z)) == OrthPart.STAIR) {
                        c = '/';
                    }
                    if (OrthPart.of(town.code(x, g, z)) == OrthPart.DECK) {
                        c = '=';
                    }
                }
                sb.append(c);
            }
            sb.append('\n');
        }
        System.out.println(sb);
    }
}
