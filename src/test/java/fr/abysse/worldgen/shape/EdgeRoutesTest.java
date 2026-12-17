package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The ways of layer 1 on three seeds: length of the descent, means never repeated, a way down near every cliff. */
class EdgeRoutesTest {
    private static final long[] SEEDS = {42L, 123456789L, -987654321L};

    private static AbyssShape shape(long seed) {
        return new AbyssShape(seed, AbyssLocation.fromSeed(seed, AbyssLocation.DEFAULT_DISTANCE), 1.0);
    }

    @Test
    void mainWaysTakeHalfAnHour() {
        for (long seed : SEEDS) {
            long start = System.nanoTime();
            AbyssRoutes routes = shape(seed).routes();
            EdgeRoutes ways = routes.edgeRoutes();
            System.out.println("seed " + seed + ": plan " + (System.nanoTime() - start) / 1_000_000 + " ms, pieces "
                    + ways.pieces.size() + ", descents " + ways.descents.size() + ", camps " + ways.camps.size()
                    + ", galleries " + ways.galleries.size() + ", " + ways.timing + ", faults " + ways.faults);
            for (int k = 0; k < EdgeRoutes.MAINS; k++) {
                double minutes = ways.seconds[k] / 60.0;
                List<EdgeRoutes.Step> steps = ways.mains.get(k);
                EdgeRoutes.Step last = steps.get(steps.size() - 1);
                System.out.printf(java.util.Locale.ROOT, "  way %d: %.1f min, %d steps, ends at d %d%n", k + 1, minutes, steps.size(), last.d());
                assertTrue(minutes >= 25 && minutes <= 40, "way " + (k + 1) + " takes " + minutes + " min");
                assertTrue(last.d() == EdgeTerrain.BOTTOM, "way " + (k + 1) + " ends at " + last.d());
            }
            assertTrue(ways.faults.isEmpty(), ways.faults.toString());
        }
    }

    @Test
    void neverTheSameMeansTwiceInARow() {
        for (long seed : SEEDS) {
            EdgeRoutes ways = shape(seed).routes().edgeRoutes();
            for (int k = 0; k < EdgeRoutes.MAINS; k++) {
                List<EdgeRoutes.Means> sequence = new ArrayList<>();
                for (EdgeRoutes.Descent descent : ways.descents) {
                    if (descent.route() == k) {
                        sequence.add(descent.means());
                    }
                }
                assertTrue(sequence.size() >= 20, "way " + (k + 1) + ": " + sequence.size() + " ways down");
                for (int i = 1; i < sequence.size(); i++) {
                    assertTrue(sequence.get(i) != sequence.get(i - 1), "way " + (k + 1) + " repeats " + sequence.get(i) + " at " + i);
                }
                long kinds = sequence.stream().distinct().count();
                assertTrue(kinds == 4, "way " + (k + 1) + " uses " + kinds + " means");
            }
        }
    }

    @Test
    void entriesMergeWithin150m() {
        for (long seed : SEEDS) {
            EdgeRoutes ways = shape(seed).routes().edgeRoutes();
            assertTrue(ways.entries.size() == 8);
            for (List<EdgeRoutes.Step> entry : ways.entries) {
                assertTrue(entry.get(entry.size() - 1).d() <= 150 - 24, "merge at " + entry.get(entry.size() - 1).d());
            }
            assertTrue(ways.limits.size() == EdgeRoutes.MAINS, "limit signs " + ways.limits.size());
            assertTrue(ways.galleries.size() >= 4, "galleries " + ways.galleries.size());
        }
    }

    /** Along the edge of every floor above a cliff of more than 15 m, a way down within 80 blocks. */
    @Test
    void everyTallCliffHasAWayDownNearby() {
        for (long seed : SEEDS) {
            AbyssShape shape = shape(seed);
            EdgeTerrain edge = shape.edge();
            EdgeRoutes ways = shape.routes().edgeRoutes();
            Frame frame = edge.frame();
            int points = 0;
            int missed = 0;
            List<String> examples = new ArrayList<>();
            EdgeTerrain.Sector[] sectors = edge.sectors();
            for (int si = 0; si < sectors.length; si++) {
                double start = sectors[si].start;
                double end = si + 1 < sectors.length ? sectors[si + 1].start : sectors[0].start + Math.PI * 2;
                for (int t = 1; t + 1 < sectors[si].tiers.length; t++) {
                    EdgeTerrain.Tier tier = sectors[si].tiers[t];
                    for (double a = start; a < end; a += 10.0 / tier.front) {
                        double wa = RoutePiece.wrap(a);
                        int x = frame.blockX(wa, tier.front + 2);
                        int z = frame.blockZ(wa, tier.front + 2);
                        EdgeTerrain.Column column = edge.column(x, z);
                        if (column.sector() != sectors[si].id) {
                            continue;
                        }
                        int top = -1;
                        for (int d = tier.top - 8; d <= tier.top + 8; d++) {
                            if (edge.solid(x, d, z) && !edge.solid(x, d - 1, z) && !edge.solid(x, d - 2, z)) {
                                top = d;
                                break;
                            }
                        }
                        if (top < 0) {
                            continue;
                        }
                        int fx = frame.blockX(wa, tier.front - 1.5);
                        int fz = frame.blockZ(wa, tier.front - 1.5);
                        if (edge.solid(fx, top, fz)) {
                            continue;
                        }
                        int below = -1;
                        for (int d = top + 1; d < EdgeTerrain.END; d++) {
                            if (edge.solid(fx, d, fz)) {
                                below = d;
                                break;
                            }
                        }
                        if (below < 0 || below - top <= EdgeRoutes.TALL_CLIFF) {
                            continue;
                        }
                        points++;
                        if (!ways.served(x, top - 1, z, 80)) {
                            missed++;
                            if (examples.size() < 5) {
                                examples.add(x + " " + (top - 1) + " " + z);
                            }
                        }
                    }
                }
            }
            System.out.println("seed " + seed + ": " + points + " cliff edge points, " + missed + " without a way down within 80 " + examples);
            System.out.println("  fillers that found no way down: " + ways.unserved);
            assertTrue(points > 1000, points + " points");
            assertTrue(missed <= points / 100, missed + " of " + points + " without a way down within 80: " + examples);
        }
    }
}
