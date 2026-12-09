package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.abysse.worldgen.shape.AbyssShape.Material;
import fr.abysse.worldgen.shape.AbyssShape.Region;
import fr.abysse.worldgen.shape.IdoFront.Part;
import java.util.EnumMap;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * The Sea of Corpses and the Ido Front on the real terrain function: still water wall to wall
 * between the surface and the rock floor, a walkway that can be walked from the landing J5 to
 * the gate, the hall, the shaft going down through the sea to the foot of the elevator, and a
 * way from the foot to the start of the route of layers 6–7.
 */
class SeaOfCorpsesTest {
    private static final long[] SEEDS = {42L, -987654321L, 123456789L};

    private static AbyssShape shape(long seed) {
        return new AbyssShape(seed, new AbyssLocation(0, 0), 1.0);
    }

    private static boolean passable(Material m) {
        return m == Material.VOID || m == Material.PATH || m == Material.CAVE;
    }

    @Test
    void seaFillsTheVoidBetweenSurfaceAndFloor() {
        for (long seed : SEEDS) {
            AbyssShape shape = shape(seed);
            int[] c = shape.routes().front().centre();
            // A column far from the Front: the opposite side of the shaft.
            int x = -c[0] / 2;
            int z = -c[1] / 2;
            assertEquals(Material.VOID, shape.sample(x, AbyssShape.SEA_SURFACE - 1, z));
            for (int d = AbyssShape.SEA_SURFACE; d < AbyssShape.SEA_FLOOR; d += 7) {
                assertEquals(Material.WATER, shape.sample(x, d, z), "water at d " + d);
            }
            for (int d = AbyssShape.SEA_FLOOR; d < AbyssShape.SEA_FLOOR_BOTTOM; d += 3) {
                assertEquals(Material.ROCK, shape.sample(x, d, z), "sea floor at d " + d);
            }
            assertEquals(Material.VOID, shape.sample(x, AbyssShape.SEA_FLOOR_BOTTOM, z));
        }
    }

    @Test
    void walkwayLeadsFromTheLandingToTheGate() {
        for (long seed : SEEDS) {
            AbyssShape shape = shape(seed);
            IdoFront front = shape.routes().front();
            int[] j5 = front.landing();
            int[] c = front.centre();
            int[] g = front.gateAxis();
            // Walk the centre line: J5 -> corner -> centre of the Front.
            int[] corner = g[0] == 0 ? new int[] {c[0], j5[2]} : new int[] {j5[0], c[1]};
            int steps = 0;
            for (int[] leg : new int[][] {{j5[0], j5[2], corner[0], corner[1]}, {corner[0], corner[1], c[0] + 7 * g[0], c[1] + 7 * g[1]}}) {
                int x = leg[0];
                int z = leg[1];
                while (true) {
                    Material floor = shape.sample(x, IdoFront.DECK, z);
                    assertTrue(floor == Material.FRONT || floor == Material.PATH_FLOOR || floor.routeSolid(),
                            "seed " + seed + " deck at " + x + "," + z + " is " + floor);
                    for (int h = 1; h <= 2; h++) {
                        Material air = shape.sample(x, IdoFront.DECK - h, z);
                        assertTrue(passable(air) || isLadder(air), "seed " + seed + " headroom at " + x + "," + z + " is " + air);
                    }
                    steps++;
                    if (x == leg[2] && z == leg[3]) {
                        break;
                    }
                    x += Integer.signum(leg[2] - x);
                    z += Integer.signum(leg[3] - z);
                }
            }
            assertTrue(steps > 200, "walkway of " + steps + " blocks");
        }
    }

    private static boolean isLadder(Material m) {
        return m == Material.LADDER_NORTH || m == Material.LADDER_SOUTH || m == Material.LADDER_WEST || m == Material.LADDER_EAST;
    }

    @Test
    void shaftGoesThroughTheSeaToTheFoot() {
        for (long seed : SEEDS) {
            AbyssShape shape = shape(seed);
            IdoFront front = shape.routes().front();
            int[] c = front.centre();
            assertEquals(Part.CABIN_FLOOR, front.at(c[0], IdoFront.DECK, c[1]));
            for (int d = IdoFront.DECK - IdoFront.CABIN_HEIGHT; d < IdoFront.DECK; d++) {
                assertEquals(Material.PATH, shape.sample(c[0], d, c[1]), "cabin space");
                assertTrue(front.inCabin(c[0], d, c[1]));
            }
            for (int d = IdoFront.DECK + 1; d < IdoFront.FOOT; d++) {
                assertEquals(Material.PATH, shape.sample(c[0], d, c[1]), "shaft at d " + d);
                Part wall = front.at(c[0] + IdoFront.SHAFT, d, c[1]);
                assertTrue(wall == Part.GLASS || wall == Part.FRAME || wall == Part.AIR, "shaft wall " + wall + " at d " + d);
            }
            // Water right outside the glass in the middle of the sea.
            assertEquals(Material.WATER, shape.sample(c[0] + IdoFront.SHAFT + 1, 12700, c[1]));
            assertEquals(Material.FRONT, shape.sample(c[0], IdoFront.FOOT, c[1]));
            // The foot hangs in the open void of layer 6.
            assertTrue(Math.hypot(c[0] + 0.5, c[1] + 0.5) < shape.voidRadius(IdoFront.FOOT) - AbyssShape.WALL_AMPLITUDE - 8);
            // The hall at the top of the tower is a camp, the lectern faces the gate side, the lever
            // hangs on the glass inside the cabin space, within reach of the riders.
            int[] lectern = front.lectern();
            assertEquals(Part.LECTERN, front.at(lectern[0], lectern[1], lectern[2]));
            int[] lever = front.lever();
            assertEquals(Part.LEVER, front.at(lever[0], lever[1], lever[2]));
            int[] f = front.leverFacing();
            assertEquals(Part.GLASS, front.at(lever[0] - f[0], lever[1], lever[2] - f[1]), "lever support");
            assertTrue(front.inCabin(lever[0], lever[1], lever[2]));
            int[] g = front.gateAxis();
            assertTrue(front.inHall(c[0] + 4 * g[0], IdoFront.DECK_FEET, c[1] + 4 * g[1]));
        }
    }

    @Test
    void footLeadsToTheRouteOfLayerSix() {
        for (long seed : SEEDS) {
            AbyssShape shape = shape(seed);
            IdoFront front = shape.routes().front();
            int[] c = front.centre();
            int[] b = front.footAxis();
            int[] s6 = front.routeStart();
            int x = c[0] + 3 * b[0];
            int z = c[1] + 3 * b[1];
            int[] corner = b[0] != 0 ? new int[] {s6[0], c[1]} : new int[] {c[0], s6[2]};
            for (int[] target : new int[][] {corner, {s6[0], s6[2]}}) {
                while (true) {
                    Material floor = shape.sample(x, IdoFront.FOOT, z);
                    assertTrue(floor == Material.FRONT || floor.routeSolid() || floor == Material.ROCK,
                            "seed " + seed + " foot floor at " + x + "," + z + " is " + floor);
                    for (int h = 1; h <= 2; h++) {
                        Material air = shape.sample(x, IdoFront.FOOT - h, z);
                        assertTrue(passable(air) || isLadder(air), "seed " + seed + " foot headroom at " + x + "," + z + " is " + air);
                    }
                    if (x == target[0] && z == target[1]) {
                        break;
                    }
                    x += Integer.signum(target[0] - x);
                    z += Integer.signum(target[1] - z);
                }
            }
            // The shaft door at the foot opens towards that walkway.
            assertEquals(Part.AIR, front.at(c[0] + IdoFront.SHAFT * b[0], IdoFront.FOOT_FEET, c[1] + IdoFront.SHAFT * b[1]));
        }
    }

    @Test
    void classificationIsExactAroundTheSea() {
        Random random = new Random(77);
        Map<Region, Integer> counts = new EnumMap<>(Region.class);
        for (long seed : SEEDS) {
            AbyssShape s = shape(seed);
            int[] c = s.routes().front().centre();
            for (int i = 0; i < 300; i++) {
                double r = i % 3 == 0 ? random.nextDouble() * 1200 : 560 + random.nextDouble() * 500;
                double a = random.nextDouble() * Math.PI * 2;
                int x0 = Math.floorDiv((int) (Math.cos(a) * r), 16) * 16;
                int z0 = Math.floorDiv((int) (Math.sin(a) * r), 16) * 16;
                if (i % 10 == 0) {
                    x0 = Math.floorDiv(c[0] + random.nextInt(80) - 40, 16) * 16;
                    z0 = Math.floorDiv(c[1] + random.nextInt(80) - 40, 16) * 16;
                }
                int d0 = 12340 + random.nextInt(760);
                int d1 = d0 + 15;
                CaveGrid grid = s.caveGrid(x0, z0, d0, d1);
                Region region = s.classify(x0, z0, x0 + 15, z0 + 15, d0, d1, grid);
                counts.merge(region, 1, Integer::sum);
                if (region == Region.MIXED) {
                    continue;
                }
                Material expected = switch (region) {
                    case ALL_VOID -> Material.VOID;
                    case ALL_WATER -> Material.WATER;
                    case ALL_ROCK -> Material.ROCK;
                    case ALL_OUTSIDE -> Material.OUTSIDE;
                    case MIXED -> throw new AssertionError();
                };
                for (int x = x0; x < x0 + 16; x++) {
                    for (int z = z0; z < z0 + 16; z++) {
                        double rr = s.location().distance(x + 0.5, z + 0.5);
                        for (int d = d0; d <= d1; d++) {
                            assertEquals(expected, s.sample(x, d, z, rr, grid), "seed " + seed + " at " + x + "," + d + "," + z);
                        }
                    }
                }
            }
        }
        assertTrue(counts.getOrDefault(Region.ALL_WATER, 0) > 50, counts.toString());
        assertNotEquals(0, (int) counts.getOrDefault(Region.ALL_ROCK, 0), counts.toString());
    }
}
