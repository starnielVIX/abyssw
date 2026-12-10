package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.IntBinaryOperator;
import org.junit.jupiter.api.Test;

/** The ring of mountains around the hole and the open sea around it (series 2, step 2). */
class RingTerrainTest {
    private static final long[] SEEDS = {42L, -7_316_045_811L, 0x5EED_ABCDL};
    /** A hostile vanilla floor: land everywhere, the blend must still keep it under the sea. */
    private static final IntBinaryOperator LAND = (x, z) -> 90;

    private static AbyssShape shape(long seed) {
        return new AbyssShape(seed, AbyssLocation.fromSeed(seed, AbyssLocation.DEFAULT_DISTANCE), 1.0);
    }

    private static int[] column(AbyssLocation l, double angle, double r) {
        return new int[] {(int) Math.floor(l.centerX() + Math.cos(angle) * r), (int) Math.floor(l.centerZ() + Math.sin(angle) * r)};
    }

    private static int top(RingTerrain ring, AbyssLocation l, double angle, double r) {
        int[] c = column(l, angle, r);
        return ring.top(c[0], c[1], LAND);
    }

    private static int terrace(RingTerrain ring, AbyssLocation l, int x, int z) {
        return ring.terraceOf(l.distance(x + 0.5, z + 0.5));
    }

    /** The last blocks of a terrace before the next one, where a street rises by stairs. */
    private static boolean stairs(RingTerrain ring, AbyssLocation l, int x, int z) {
        double r = l.distance(x + 0.5, z + 0.5);
        int k = ring.terraceOf(r);
        if (k + 1 >= ring.terraces()) {
            return false;
        }
        int rise = ring.terraceFloor(k + 1) - ring.terraceFloor(k);
        return r >= ring.terraceStart(k + 1) - rise - 1.0 && ring.top(x, z, LAND) != ring.terraceFloor(k);
    }

    private static boolean ramp(RingTerrain ring, int x, int z) {
        return ring.rampFloor(x, z, null) != Integer.MIN_VALUE;
    }

    @Test
    void trailheadsAreReachedByARampFromThePlateau() {
        for (long seed : SEEDS) {
            AbyssShape s = shape(seed);
            RingTerrain ring = s.ring();
            for (int route = 0; route < AbyssRoutes.COUNT; route++) {
                int[] head = s.routes().points(route).get(0);
                int feet = 64 - head[1];
                // The trailhead itself is the foot of the ramp: its floor is right under the feet.
                assertEquals(feet - 1, ring.top(head[0], head[2], LAND));
                // Walking outwards, the floor climbs one block at a time until it meets the plateau.
                double[] dir = new double[2];
                ring.rampFloor(head[0], head[2], dir);
                int last = feet - 1;
                boolean reached = false;
                for (int step = 1; step <= 30 && !reached; step++) {
                    int x = (int) Math.floor(head[0] + 0.5 + dir[0] * step);
                    int z = (int) Math.floor(head[2] + 0.5 + dir[1] * step);
                    int t = ring.top(x, z, LAND);
                    assertTrue(t - last <= 1, "step of " + (t - last) + " on the ramp of route " + route);
                    reached = !ramp(ring, x, z);
                    last = t;
                }
                assertTrue(reached, "ramp of route " + route + " never meets the plateau");
            }
        }
    }

    @Test
    void noLandAboveTheSeaBetweenTheCliffAndThreeAndAHalfKilometres() {
        for (long seed : SEEDS) {
            AbyssShape s = shape(seed);
            RingTerrain ring = s.ring();
            AbyssLocation l = s.location();
            for (int k = 0; k < 720; k++) {
                double a = k * Math.PI / 360;
                for (double r = ring.cliff(a) + 1.0; r < ring.reach(); r += 1.0) {
                    assertTrue(top(ring, l, a, r) < RingTerrain.SEA - 1, "land at r=" + r);
                }
                // Beyond the ring, the vanilla terrain is forced to deep ocean up to 3,500 blocks.
                for (double r = ring.reach(); r < 3450; r += 50) {
                    int[] c = column(l, a, r);
                    assertEquals(AbyssShape.DEEP_OCEAN, s.continents(c[0] + 0.5, c[1] + 0.5, 1.0), 1e-9);
                }
                // Deep at 10 blocks from the foot of the cliff.
                assertTrue(top(ring, l, a, ring.cliff(a) + 10.0) <= RingTerrain.CLIFF_FOOT + 1);
            }
        }
    }

    @Test
    void plateauIsAtLeastTwoHundredWideAndSlopesGentlyToTheHole() {
        for (long seed : SEEDS) {
            AbyssShape s = shape(seed);
            RingTerrain ring = s.ring();
            AbyssLocation l = s.location();
            for (int k = 0; k < 720; k++) {
                double a = k * Math.PI / 360;
                for (double r = ring.rim() + 1.0; r < ring.rim() + 200.0; r += 1.0) {
                    int[] c = column(l, a, r);
                    assertEquals(RingTerrain.Zone.PLATEAU, ring.zone(c[0], c[1]), "plateau at r=" + r);
                }
                assertEquals(RingTerrain.RIM_TOP, top(ring, l, a, ring.rim() + 2.0));
                int foot = top(ring, l, a, ring.plateauOuter() - 1.0);
                assertTrue(Math.abs(foot - RingTerrain.FOOT_TOP) <= 1, "foot " + foot);
                // On each terrace of the town, never more than 1 block of height for 4 blocks, along the slope
                // and across it (the faces between terraces are walls with stairs, not slopes).
                for (double r = ring.rim(); r + 4.0 < ring.plateauOuter(); r += 1.0) {
                    int[] c = column(l, a, r);
                    int[] out = column(l, a, r + 4.0);
                    if (ramp(ring, c[0], c[1]) || ramp(ring, out[0], out[1]) || ramp(ring, c[0] + 4, c[1])) {
                        // The ramps down to the trailheads are stairs, like the terraces.
                        continue;
                    }
                    int terrace = terrace(ring, l, c[0], c[1]);
                    if (stairs(ring, l, c[0], c[1]) || stairs(ring, l, out[0], out[1]) || stairs(ring, l, c[0] + 4, c[1])) {
                        // Streets climb the face of the next terrace by stairs, one block per block.
                        continue;
                    }
                    if (ring.squareGround(c[0], c[1]) != ring.squareGround(out[0], out[1])
                            || ring.squareGround(c[0], c[1]) != ring.squareGround(c[0] + 4, c[1])) {
                        // The square of the centre and its grand stair are cut into the terraces behind retaining walls.
                        continue;
                    }
                    if (terrace == terrace(ring, l, out[0], out[1])) {
                        assertTrue(Math.abs(ring.top(out[0], out[1], LAND) - ring.top(c[0], c[1], LAND)) <= 1, "slope at r=" + r + " a=" + a + " tops " + ring.top(c[0], c[1], LAND) + " -> " + ring.top(out[0], out[1], LAND) + " zone " + ring.zone(c[0], c[1]));
                    }
                    if (terrace == terrace(ring, l, c[0] + 4, c[1])) {
                        int across = ring.top(c[0] + 4, c[1], LAND);
                        assertTrue(Math.abs(across - ring.top(c[0], c[1], LAND)) <= 1, "cross slope at r=" + r + " a=" + a + " tops " + ring.top(c[0], c[1], LAND) + " -> " + across + " floor " + ring.terraceFloor(terrace));
                    }
                }
            }
        }
    }

    @Test
    void ridgeIsNarrowHighAndFallsStraightIntoTheSea() {
        for (long seed : SEEDS) {
            AbyssShape s = shape(seed);
            RingTerrain ring = s.ring();
            AbyssLocation l = s.location();
            int highest = 0;
            for (int k = 0; k < 1440; k++) {
                double a = k * Math.PI / 720;
                double cliff = ring.cliff(a);
                double width = cliff - ring.plateauOuter();
                assertTrue(width >= 74 && width <= 86, "mountain width " + width);
                int max = 0;
                for (double r = ring.plateauOuter(); r < cliff - 1.5; r += 0.5) {
                    int t = top(ring, l, a, r);
                    // Watertight: the sea never comes over the ring.
                    assertTrue(t > RingTerrain.SEA, "low ground on the ridge at r=" + r);
                    max = Math.max(max, t);
                }
                highest = Math.max(highest, max);
                assertTrue(max <= RingTerrain.PEAK_MAX + 5, "too high: " + max);
                assertTrue(max >= RingTerrain.PASS_FLOOR, "ridge lower than a pass: " + max);
                // The outer cliff: from the upper quarter of the ridge down to the sea it moves out at most 30 blocks.
                double high = RingTerrain.SEA + 0.75 * (max - RingTerrain.SEA);
                double lastHigh = 0;
                double firstSea = 0;
                for (double r = ring.plateauOuter(); r < ring.reach(); r += 0.5) {
                    int t = top(ring, l, a, r);
                    if (t >= high) {
                        lastHigh = r;
                    } else if (lastHigh > 0 && t < RingTerrain.SEA) {
                        firstSea = r;
                        break;
                    }
                }
                assertTrue(firstSea - lastHigh <= 30.0, "outer cliff advances " + (firstSea - lastHigh));
            }
            assertTrue(highest >= RingTerrain.PEAK_MIN, "no summit reaches " + RingTerrain.PEAK_MIN);
        }
    }

    @Test
    void passesAndStreamsExist() {
        for (long seed : SEEDS) {
            AbyssShape s = shape(seed);
            RingTerrain ring = s.ring();
            AbyssLocation l = s.location();
            for (double p : ring.passes()) {
                int floor = top(ring, l, p, ring.plateauOuter() + 0.6 * (ring.cliff(p) - ring.plateauOuter()));
                assertEquals(RingTerrain.PASS_FLOOR, floor, 1);
            }
            assertEquals(RingTerrain.STREAMS, ring.streams().size());
            for (RingTerrain.Stream stream : ring.streams()) {
                double r = ring.rim() + 100.0;
                int[] c = column(l, ring.streamAngle(stream, r), r);
                assertNotNull(ring.streamAt(c[0], c[1]));
            }
        }
    }
}
