package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.abysse.worldgen.shape.AbyssShape.Material;
import fr.abysse.worldgen.shape.AbyssShape.Region;
import org.junit.jupiter.api.Test;

/**
 * Walks every route of the Abyss from the island to the bottom on the real terrain function: at
 * each block along the path there must be a place to stand (rock under the feet, two blocks of
 * air), the walker may only step down (at most one block up for rounding), and gaps without floor
 * must be short enough to jump.
 */
class AbyssRoutesTest {
    private static final long[] SEEDS = {42L, -987654321L};

    private static boolean passable(Material m) {
        return m == Material.VOID || m == Material.CAVE || m == Material.PATH;
    }

    private static boolean solid(Material m) {
        return m == Material.ROCK || m == Material.SHELL || m == Material.PATH_FLOOR || m == Material.WORKBENCH;
    }

    private static Material at(AbyssShape shape, CaveGrid grid, int x, int d, int z) {
        return shape.sample(x, d, z, shape.location().distance(x + 0.5, z + 0.5), grid);
    }

    @Test
    void everyRouteCanBeWalkedDown() {
        for (long seed : SEEDS) {
            AbyssShape shape = new AbyssShape(seed, new AbyssLocation(0, 0), 1.0);
            AbyssRoutes routes = shape.routes();
            int[] layerChecks = new int[AbyssRoutes.STYLES.length];
            for (int route = 0; route < AbyssRoutes.COUNT; route++) {
                double start = routes.pathAngle(route, AbyssRoutes.START_DEPTH);
                double end = routes.pathAngle(route, AbyssRoutes.END_DEPTH);
                double base = routes.pathAngle(route, 0) - routes.theta(0);
                int previous = Integer.MIN_VALUE;
                int gapRun = 0;
                long steps = 0;
                double angle = start;
                while (angle < end) {
                    double depth = routes.depthAtTheta(angle - base);
                    int d = (int) Math.floor(depth + 0.5);
                    double radius = routes.pathRadius(route, d);
                    int x = (int) Math.floor(Math.cos(angle) * radius);
                    int z = (int) Math.floor(Math.sin(angle) * radius);
                    CaveGrid grid = shape.caveGrid(Math.floorDiv(x, 16) * 16, Math.floorDiv(z, 16) * 16, d - 3, d + 3);
                    int stand = Integer.MIN_VALUE;
                    for (int f = d - 1; f <= d + 1 && stand == Integer.MIN_VALUE; f++) {
                        if (passable(at(shape, grid, x, f, z)) && passable(at(shape, grid, x, f - 1, z)) && solid(at(shape, grid, x, f + 1, z))) {
                            stand = f;
                        }
                    }
                    if (stand == Integer.MIN_VALUE) {
                        gapRun++;
                        AbyssRoutes.Style style = AbyssRoutes.style(d);
                        assertTrue(gapRun <= style.gapLength() + 1,
                                "seed " + seed + " route " + route + ": nowhere to stand at d=" + d + " (" + x + ", " + z + ")"
                                        + " materials " + at(shape, grid, x, d - 1, z) + "/" + at(shape, grid, x, d, z) + "/" + at(shape, grid, x, d + 1, z));
                    } else {
                        gapRun = 0;
                        assertTrue(previous == Integer.MIN_VALUE || stand >= previous - 1,
                                "seed " + seed + " route " + route + ": climbs from d=" + previous + " to d=" + stand);
                        previous = Math.max(previous, stand);
                        layerChecks[layerIndex(d)]++;
                    }
                    angle += 1.0 / Math.max(40.0, radius);
                    steps++;
                }
                assertTrue(steps > 30_000, "route too short: " + steps + " blocks");
            }
            for (int layer = 0; layer < layerChecks.length; layer++) {
                assertTrue(layerChecks[layer] > 1000, "layer " + (layer + 1) + " walked " + layerChecks[layer] + " blocks");
            }
        }
    }

    private static int layerIndex(int d) {
        int layer = 0;
        while (layer + 1 < AbyssRoutes.LAYER_TOPS.length && d >= AbyssRoutes.LAYER_TOPS[layer + 1]) {
            layer++;
        }
        return layer;
    }

    @Test
    void campsEveryFourHundredMetres() {
        AbyssShape shape = new AbyssShape(42L, new AbyssLocation(0, 0), 1.0);
        AbyssRoutes routes = shape.routes();
        for (int route = 0; route < AbyssRoutes.COUNT; route++) {
            int[] camps = routes.camps(route);
            assertTrue(camps.length >= 45, "route " + route + " has " + camps.length + " camps");
            assertTrue(camps[0] <= 600, "first camp at " + camps[0]);
            for (int i = 1; i < camps.length; i++) {
                assertTrue(camps[i] - camps[i - 1] <= AbyssRoutes.CAMP_SPACING + 260, "camps " + camps[i - 1] + " → " + camps[i]);
            }
            for (int camp : camps) {
                double angle = routes.pathAngle(route, camp);
                double r = routes.pathRadius(route, camp) + routes.width(camp) / 2.0 + 3.5;
                int x = (int) Math.floor(Math.cos(angle) * r);
                int z = (int) Math.floor(Math.sin(angle) * r);
                double rr = shape.location().distance(x + 0.5, z + 0.5);
                assertEquals(Material.PATH, shape.sample(x, camp, z), "camp room at d=" + camp);
                assertEquals(Material.PATH_FLOOR, shape.sample(x, camp + 1, z), "camp floor at d=" + camp);
                assertTrue(routes.inCamp(x, camp, z, rr, shape.angle(x, z)), "inCamp at d=" + camp);
            }
        }
    }

    @Test
    void classifyStaysExactAroundRoutes() {
        AbyssShape shape = new AbyssShape(7L, new AbyssLocation(100, -50), 1.0);
        AbyssRoutes routes = shape.routes();
        int checked = 0;
        for (int route = 0; route < AbyssRoutes.COUNT; route++) {
            for (int d = 500; d < 19_000; d += 1_537) {
                double angle = routes.pathAngle(route, d);
                double r = routes.pathRadius(route, d);
                int cx = 100 + (int) Math.floor(Math.cos(angle) * r);
                int cz = -50 + (int) Math.floor(Math.sin(angle) * r);
                for (int bx = cx - 24; bx < cx + 24; bx += 4) {
                    for (int bz = cz - 24; bz < cz + 24; bz += 4) {
                        int x0 = Math.floorDiv(bx, 4) * 4;
                        int z0 = Math.floorDiv(bz, 4) * 4;
                        int d0 = d - 4;
                        CaveGrid grid = shape.caveGrid(Math.floorDiv(x0, 16) * 16, Math.floorDiv(z0, 16) * 16, d0, d0 + 3);
                        Region region = shape.classify(x0, z0, x0 + 3, z0 + 3, d0, d0 + 3, grid);
                        if (region == Region.MIXED) {
                            continue;
                        }
                        Material expected = switch (region) {
                            case ALL_VOID -> Material.VOID;
                            case ALL_ROCK -> Material.ROCK;
                            default -> Material.OUTSIDE;
                        };
                        for (int x = x0; x < x0 + 4; x++) {
                            for (int z = z0; z < z0 + 4; z++) {
                                for (int dd = d0; dd < d0 + 4; dd++) {
                                    assertEquals(expected, shape.sample(x, dd, z, shape.location().distance(x + 0.5, z + 0.5), grid));
                                    checked++;
                                }
                            }
                        }
                    }
                }
            }
        }
        assertTrue(checked > 1000);
    }
}
