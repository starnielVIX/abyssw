package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Layer 2 (3 seeds): along the edge of every plateau and every ring of ledges above a cliff of more than 15 m, a way
 * down within 80 blocks (at most 1 % of the edge points without one, like layer 1).
 */
class ForestCliffsTest {
    private static final long[] SEEDS = {42L, -987654321L, 123456789L};

    @Test
    void everyTallCliffHasAWayDownNearby() {
        for (long seed : SEEDS) {
            AbyssShape shape = new AbyssShape(seed, new AbyssLocation(0, 0), 1.0);
            FunnelTerrain funnel = shape.funnel();
            Frame frame = funnel.frame();
            check(seed, "plateaus", Terraces.funnel(shape.edge(), funnel), shape.routes().plateauRoutes(), frame);
            check(seed, "rings", Terraces.rings(funnel), shape.routes().wallRoutes(), frame);
        }
    }

    private static void check(long seed, String name, Terraces terraces, EdgeRoutes ways, Frame frame) {
        int points = 0;
        int missed = 0;
        List<String> examples = new ArrayList<>();
        int sectors = terraces.sectorCount();
        for (int si = 0; si < sectors; si++) {
            double start = terraces.sectorStart(si);
            double end = si + 1 < sectors ? terraces.sectorStart(si + 1) : terraces.sectorStart(0) + Math.PI * 2;
            for (int t = 0; t + 1 < terraces.tierCount(si); t++) {
                double front = terraces.tierFront(si, t);
                int tierTop = terraces.tierTop(si, t);
                if (tierTop < FunnelTerrain.TOP) {
                    continue;
                }
                for (double a = start; a < end; a += 10.0 / front) {
                    double wa = RoutePiece.wrap(a);
                    int x = frame.blockX(wa, front + 2);
                    int z = frame.blockZ(wa, front + 2);
                    if (sectors > 1 && terraces.sectorAt(x, z) != si) {
                        continue;
                    }
                    int top = -1;
                    for (int d = tierTop - 8; d <= tierTop + 8; d++) {
                        if (terraces.solid(x, d, z) && !terraces.solid(x, d - 1, z) && !terraces.solid(x, d - 2, z)) {
                            top = d;
                            break;
                        }
                    }
                    if (top < 0) {
                        continue;
                    }
                    int fx = frame.blockX(wa, front - 1.5);
                    int fz = frame.blockZ(wa, front - 1.5);
                    if (terraces.solid(fx, top, fz)) {
                        continue;
                    }
                    int below = -1;
                    for (int d = top + 1; d < terraces.end(); d++) {
                        if (terraces.solid(fx, d, fz)) {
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
        System.out.println("seed " + seed + " " + name + ": " + points + " cliff edge points, " + missed + " without a way down within 80 " + examples);
        assertTrue(points > 100, name + ": " + points + " points");
        assertTrue(missed <= points / 100, "seed " + seed + " " + name + ": " + missed + " of " + points + " without a way down within 80: " + examples);
    }
}
