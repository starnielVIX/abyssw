package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.IntBinaryOperator;
import org.junit.jupiter.api.Test;

/** The island of Orth (series 3): terraced town, ring mountain, green coast with its cove, open sea beyond. */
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
                assertEquals(feet - 1, ring.top(head[0], head[2], LAND));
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
    void townSlopesFromTheFootToTheRimInTerraces() {
        for (long seed : SEEDS) {
            AbyssShape s = shape(seed);
            RingTerrain ring = s.ring();
            AbyssLocation l = s.location();
            assertEquals(RingTerrain.RIM_TOP, ring.terraceFloor(0));
            assertEquals(RingTerrain.FOOT_TOP, ring.terraceFloor(ring.terraces() - 1));
            assertTrue(ring.terraces() >= 5, "terraces: " + ring.terraces());
            for (int k = 0; k < 360; k++) {
                double a = k * Math.PI / 180;
                double foot = ring.foot(a);
                assertTrue(foot > 690 && foot < 712, "foot at " + foot);
                int last = 0;
                for (double r = ring.rim() + RingTerrain.RIM_EDGE + 0.5; r < foot - 1; r += 1.0) {
                    int t = ring.terraceFloor(ring.terraceOf(r, a));
                    assertTrue(t >= last, "the town must climb towards the mountain");
                    last = t;
                }
            }
        }
    }

    @Test
    void ringMountainIsOneSteepRidgeWithPassesAndHighSummits() {
        for (long seed : SEEDS) {
            AbyssShape s = shape(seed);
            RingTerrain ring = s.ring();
            AbyssLocation l = s.location();
            assertTrue(ring.passes().length >= 3, "passes: " + ring.passes().length);
            int high = 0;
            int n = 720;
            for (int k = 0; k < n; k++) {
                double a = k * Math.PI * 2.0 / n;
                int crest = 0;
                for (double r = ring.foot(a); r < ring.ridgeOuter(a); r += 1.0) {
                    crest = Math.max(crest, top(ring, l, a, r));
                }
                boolean pass = false;
                for (double p : ring.passes()) {
                    pass |= Math.abs(RingTerrain.wrap(a - p)) * 744.0 < 16.0;
                }
                if (!pass) {
                    assertTrue(crest >= RingTerrain.PASS_FLOOR, "low ridge " + crest + " at " + a);
                    assertTrue(crest <= RingTerrain.PEAK_MAX + 6, "ridge too high: " + crest);
                    high += crest >= RingTerrain.PEAK_MIN - 6 ? 1 : 0;
                }
                // Steep inner side: from the foot of the town to 160 within 30 blocks.
                double foot = ring.foot(a);
                int[] fc = column(l, a, foot + 30.0);
                int[] fl = ring.local(fc[0], fc[1]);
                if (!pass && !(Math.abs(fl[0]) <= 24 && fl[1] > 0)) {
                    assertTrue(top(ring, l, a, foot + 30.0) >= 160, "inner side too gentle at " + a);
                }
            }
            assertTrue(high > n / 2, "summits mostly 190–240: " + high + "/" + n);
        }
    }

    @Test
    void coastIsIrregularBetweenEightHundredAndElevenHundred() {
        for (long seed : SEEDS) {
            AbyssShape s = shape(seed);
            RingTerrain ring = s.ring();
            AbyssLocation l = s.location();
            double min = Double.MAX_VALUE;
            double max = 0;
            double sum = 0;
            double sum2 = 0;
            int n = 1440;
            for (int k = 0; k < n; k++) {
                double a = k * Math.PI * 2.0 / n;
                double c = ring.coast(a);
                min = Math.min(min, c);
                max = Math.max(max, c);
                sum += c;
                sum2 += c * c;
                assertTrue(c >= 800 && c <= 1100, "coast at " + c);
            }
            double mean = sum / n;
            double sd = Math.sqrt(sum2 / n - mean * mean);
            assertTrue(sd > 20.0 && max - min > 120.0, "coast too round: sd " + sd + ", range " + (max - min));
            // No land above the sea beyond the land limit, to the edge of the ring.
            for (int k = 0; k < 720; k++) {
                double a = k * Math.PI / 360;
                for (double r = RingTerrain.LAND_MAX + 1.0; r < ring.reach(); r += 1.0) {
                    assertTrue(top(ring, l, a, r) < RingTerrain.SEA, "land at r=" + r);
                }
                for (double r = ring.reach(); r < 3450; r += 50) {
                    int[] c = column(l, a, r);
                    assertEquals(AbyssShape.DEEP_OCEAN, s.continents(c[0] + 0.5, c[1] + 0.5, 1.0), 1e-9);
                }
            }
        }
    }

    @Test
    void coveOfThePortFacesTheSpawnOnTheCivicAxis() {
        for (long seed : SEEDS) {
            AbyssShape s = shape(seed);
            RingTerrain ring = s.ring();
            AbyssLocation l = s.location();
            double spawn = Math.atan2(-l.centerZ(), -l.centerX());
            assertTrue(Math.abs(RingTerrain.wrap(ring.eastAngle() - spawn)) < Math.toRadians(70), "the East must face the spawn");
            double[] cove = ring.cove();
            int[] local = ring.local((int) Math.floor(cove[0]), (int) Math.floor(cove[1]));
            assertTrue(Math.abs(local[0]) <= 2, "cove off the axis: " + local[0]);
            int[] head = ring.world(0, ring.headB());
            assertEquals(RingTerrain.QUAY, ring.top(head[0], head[1], LAND));
            assertTrue(ring.inCove((int) Math.floor(cove[0]), (int) Math.floor(cove[1])));
            assertTrue(ring.footB() < ring.portalB() && ring.portalB() < ring.headB(), "tunnel then road to the quay");
        }
    }
}
