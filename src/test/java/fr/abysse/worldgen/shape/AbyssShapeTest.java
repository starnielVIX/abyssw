package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.abysse.worldgen.shape.AbyssShape.Material;
import fr.abysse.worldgen.shape.AbyssShape.Region;
import java.util.EnumMap;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class AbyssShapeTest {
    private static final long[] SEEDS = {42L, -7_316_045_811L, 0x5EED_ABCDL};

    private static AbyssShape shape(long seed) {
        return new AbyssShape(seed, AbyssLocation.fromSeed(seed, AbyssLocation.DEFAULT_DISTANCE), 1.0);
    }

    @Test
    void locationIsFourKilometresAwayInASeededDirection() {
        AbyssLocation a = AbyssLocation.fromSeed(1L, 4000);
        AbyssLocation b = AbyssLocation.fromSeed(2L, 4000);
        assertNotEquals(a, b);
        for (long seed : SEEDS) {
            AbyssLocation l = AbyssLocation.fromSeed(seed, 4000);
            assertEquals(4000, Math.hypot(l.centerX(), l.centerZ()), 1.0);
            assertEquals(l, AbyssLocation.fromSeed(seed, 4000));
        }
    }

    /** The hole is 1,000 blocks wide (±10) at d 100, across 8 directions, on 3 seeds. */
    @Test
    void holeIsOneKilometreWideNearTheSurface() {
        assertEquals(500.0, AbyssShape.TOP_RADIUS);
        int d = 100;
        for (long seed : SEEDS) {
            AbyssShape s = shape(seed);
            AbyssLocation l = s.location();
            for (int k = 0; k < 8; k++) {
                double theta = k * Math.PI / 8;
                double width = edge(s, l, theta, d) + edge(s, l, theta + Math.PI, d);
                assertEquals(1000.0, width, 10.0, "seed " + seed + ", direction " + k);
            }
        }
    }

    /** Distance from the centre to the first column of the wall (not void) along a direction. */
    private static double edge(AbyssShape s, AbyssLocation l, double theta, int d) {
        double ux = Math.cos(theta);
        double uz = Math.sin(theta);
        for (double r = s.voidRadius(d) - AbyssShape.WALL_AMPLITUDE; ; r += 0.25) {
            int x = (int) Math.floor(l.centerX() + ux * r);
            int z = (int) Math.floor(l.centerZ() + uz * r);
            if (Math.hypot(x + 0.5 - l.centerX(), z + 0.5 - l.centerZ()) >= s.voidRadius(d) + s.wallOffset(x, d, z)) {
                return r;
            }
        }
    }

    @Test
    void radiusProfileFollowsDesignTable() {
        AbyssShape s = shape(1L);
        assertEquals(500, s.voidRadius(-200), 0.01);
        assertEquals(500, s.voidRadius(0), 0.01);
        assertEquals(500, s.voidRadius(1200), 0.01);
        assertEquals(350, s.voidRadius(5000), 0.01);
        assertEquals(425, s.voidRadius(9500), 0.5);
        assertEquals(1000, s.voidRadius(12500), 0.01);
        // Layer 6: the funnel of the spiral city, 2 km wide under the sea down to 600 m at layer 7.
        assertEquals(1000, s.voidRadius(12900), 1.0);
        assertEquals(AbyssCity.edgeRadius(14000) + AbyssCity.MARGIN, s.voidRadius(14000), 0.5);
        assertTrue(s.voidRadius(13600) > s.voidRadius(14400) + 100);
        assertEquals(300, s.voidRadius(15700), 25);
        assertEquals(187.5, s.voidRadius(17750), 0.5);
        // Fully closed below the bottom.
        assertEquals(0, s.voidRadius(20200), 0.01);
    }

    @Test
    void radiusProfileHasNoStepsAndShellFollowsSlope() {
        AbyssShape s = shape(1L);
        for (int d = -500; d < 20500; d++) {
            float step = Math.abs(s.voidRadius(d + 1) - s.voidRadius(d));
            assertTrue(step <= 5.01f, "step at d=" + d + ": " + step);
            assertTrue(s.shellThickness(d) >= AbyssShape.MIN_SHELL + Math.ceil(step) - 1e-6);
        }
    }

    @Test
    void scaleShrinksTheHole() {
        AbyssShape half = new AbyssShape(3L, new AbyssLocation(0, 0), 0.5);
        assertEquals(250, half.voidRadius(100), 0.01);
        assertEquals(Material.VOID, half.sample(0, 100, 200));
        Material wall = half.sample(0, 100, 310);
        assertTrue(wall == Material.ROCK || wall == Material.PATH || wall == Material.PATH_FLOOR, wall.toString());
        assertEquals(Material.OUTSIDE, half.sample(0, 100, 710));
    }

    @Test
    void sameSeedGivesSameTerrain() {
        AbyssShape a = shape(77L);
        AbyssShape b = shape(77L);
        AbyssLocation l = a.location();
        Random random = new Random(9);
        for (int i = 0; i < 20_000; i++) {
            int x = l.centerX() + random.nextInt(2400) - 1200;
            int z = l.centerZ() + random.nextInt(2400) - 1200;
            int d = random.nextInt(20_400) - 200;
            assertEquals(a.sample(x, d, z), b.sample(x, d, z));
        }
    }

    @Test
    void holeIsOpenAndSurroundedByRockAndShell() {
        for (long seed : SEEDS) {
            AbyssShape s = shape(seed);
            AbyssLocation l = s.location();
            for (int d = 0; d <= 2096; d += 16) {
                for (int angle = 0; angle < 360; angle += 15) {
                    double c = Math.cos(Math.toRadians(angle));
                    double n = Math.sin(Math.toRadians(angle));
                    boolean funnel = d >= FunnelTerrain.TOP && d < FunnelTerrain.END;
                    // In layer 2 the plateaus of the bowl come in to the hole: only the shaft is always open.
                    double open = funnel ? s.funnel().shaft(d) - 2 : 400;
                    int vx = l.centerX() + (int) (c * open);
                    int vz = l.centerZ() + (int) (n * open);
                    assertEquals(Material.VOID, s.sample(vx, d, vz), "void at d=" + d);
                    double rock = d < EdgeTerrain.END ? s.edge().maxWall(d) + 4.0
                            : funnel ? s.funnel().maxWall(d) + 4.0
                            : s.voidRadius(d) + AbyssShape.WALL_AMPLITUDE + AbyssShape.ROCK_THICKNESS / 2.0;
                    int rx = l.centerX() + (int) (c * rock);
                    int rz = l.centerZ() + (int) (n * rock);
                    Material deep = s.sample(rx, d, rz);
                    assertTrue(deep == Material.ROCK || deep == Material.SHELL || deep == Material.PATH || deep == Material.PATH_FLOOR, "rock at d=" + d + " got " + deep);
                    double out = Math.max(1000, s.shellRadius(d) + 12);
                    int ox = l.centerX() + (int) (c * out);
                    int oz = l.centerZ() + (int) (n * out);
                    assertEquals(Material.OUTSIDE, s.sample(ox, d, oz));
                }
            }
        }
    }

    @Test
    void classificationIsExact() {
        Random random = new Random(1234);
        Map<Region, Integer> counts = new EnumMap<>(Region.class);
        for (long seed : SEEDS) {
            AbyssShape s = shape(seed);
            AbyssLocation l = s.location();
            for (int i = 0; i < 250; i++) {
                // Focus on interesting radii: around the wall, in the rock, around the shell.
                double r = switch (i % 4) {
                    case 0 -> 450 + random.nextDouble() * 120;
                    case 1 -> 550 + random.nextDouble() * 360;
                    case 2 -> 880 + random.nextDouble() * 80;
                    default -> random.nextDouble() * 1100;
                };
                double a = random.nextDouble() * Math.PI * 2;
                int x0 = Math.floorDiv(l.centerX() + (int) (Math.cos(a) * r), 16) * 16;
                int z0 = Math.floorDiv(l.centerZ() + (int) (Math.sin(a) * r), 16) * 16;
                int d0 = random.nextInt(2400) - 100;
                int d1 = d0 + 15;
                Region region = s.classify(x0, z0, x0 + 15, z0 + 15, d0, d1);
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
                        double rr = l.distance(x + 0.5, z + 0.5);
                        for (int d = d0; d <= d1; d++) {
                            assertEquals(expected, s.sample(x, d, z, rr), "seed " + seed + " at " + x + "," + d + "," + z);
                        }
                    }
                }
            }
        }
        // The fast paths must actually be used.
        assertTrue(counts.getOrDefault(Region.ALL_VOID, 0) > 50, counts.toString());
        assertTrue(counts.getOrDefault(Region.ALL_ROCK, 0) > 20, counts.toString());
        assertTrue(counts.getOrDefault(Region.ALL_OUTSIDE, 0) > 20, counts.toString());
    }

    @Test
    void shellIsRaggedInFrontButNeverOpen() {
        for (long seed : SEEDS) {
            AbyssShape s = shape(seed);
            AbyssLocation l = s.location();
            Random random = new Random(seed);
            int fringeShell = 0;
            int fringeRock = 0;
            for (int i = 0; i < 400; i++) {
                double a = random.nextDouble() * Math.PI * 2;
                int d = 100 + random.nextInt(19000);
                if (d >= AbyssShape.SEA_FLOOR - 40 && d < AbyssShape.SEA_FLOOR_BOTTOM + 40) {
                    continue;
                }
                double shell = s.shellRadius(d);
                // Walk outwards through the fringe and the shell: bedrock and rock mixed in front, then an
                // unbroken run of bedrock at least MIN_SHELL thick before the outside.
                int run = 0;
                for (double r = shell - AbyssShape.SHELL_FRINGE - 1; r < shell + s.shellThickness(d) + 3; r += 0.5) {
                    int x = (int) Math.floor(l.centerX() + Math.cos(a) * r);
                    int z = (int) Math.floor(l.centerZ() + Math.sin(a) * r);
                    double rr = l.distance(x + 0.5, z + 0.5);
                    Material m = s.sample(x, d, z);
                    if (m == Material.OUTSIDE) {
                        assertTrue(run >= 2 * AbyssShape.MIN_SHELL - 1, "seed " + seed + " hole in the shell at d " + d);
                        break;
                    }
                    if (m == Material.SHELL) {
                        run++;
                    } else {
                        run = 0;
                    }
                    if (rr > shell - AbyssShape.SHELL_FRINGE && rr < shell - 1) {
                        if (m == Material.SHELL) {
                            fringeShell++;
                        } else if (m == Material.ROCK) {
                            fringeRock++;
                        }
                    }
                }
            }
            assertTrue(fringeShell > 50 && fringeRock > 50, "fringe " + fringeShell + " bedrock / " + fringeRock + " rock");
        }
    }

    @Test
    void continentsForceOceanThenReturnToVanilla() {
        for (long seed : SEEDS) {
            AbyssShape s = shape(seed);
            AbyssLocation l = s.location();
            for (int angle = 0; angle < 360; angle += 5) {
                double c = Math.cos(Math.toRadians(angle));
                double n = Math.sin(Math.toRadians(angle));
                for (double vanilla : new double[] {-1.0, -0.2, 0.0, 0.4, 1.0}) {
                    // Deep ocean all round (the ring inside is written over it), back to vanilla from 3,500 to 4,500.
                    for (double r : new double[] {650, 1200, 2500, 3450}) {
                        assertEquals(AbyssShape.DEEP_OCEAN, s.continents(l.centerX() + c * r, l.centerZ() + n * r, vanilla), 1e-9);
                    }
                    assertEquals(vanilla, s.continents(l.centerX() + c * 4502, l.centerZ() + n * 4502, vanilla), 1e-9);
                }
                // Continuous along the ray: no visible edge.
                double previous = s.continents(l.centerX(), l.centerZ(), 0.6);
                for (double r = 1; r < 5000; r += 1) {
                    double v = s.continents(l.centerX() + c * r, l.centerZ() + n * r, 0.6);
                    assertTrue(Math.abs(v - previous) < 0.02, "jump at r=" + r);
                    previous = v;
                }
            }
        }
    }
}
