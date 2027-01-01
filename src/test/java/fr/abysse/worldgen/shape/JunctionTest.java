package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The bottom of layer 1, where the plateaus of layer 2 take over (user, 2027-01-01: the passage looked wrong). */
class JunctionTest {
    private static final long[] SEEDS = {42L, 123456789L, -987654321L};

    /** No slit of one or two rows of air between rock on the cliffs above the last floor of layer 1. */
    @Test
    void noSlitOverTheLastFloors() {
        for (long seed : SEEDS) {
            AbyssShape shape = new AbyssShape(seed, AbyssLocation.fromSeed(seed, AbyssLocation.DEFAULT_DISTANCE), 1.0);
            EdgeTerrain edge = shape.edge();
            Frame frame = edge.frame();
            int slits = 0;
            for (double a = -Math.PI; a < Math.PI; a += 0.01) {
                for (int r = 420; r <= 640; r += 2) {
                    int x = frame.blockX(a, r + 0.5);
                    int z = frame.blockZ(a, r + 0.5);
                    int run = 0;
                    boolean seen = false;
                    for (int d = 1300; d < EdgeTerrain.END; d++) {
                        if (!edge.solid(x, d, z)) {
                            run++;
                        } else {
                            if (seen && run > 0 && run < 3) {
                                slits++;
                            }
                            seen = true;
                            run = 0;
                        }
                    }
                }
            }
            assertEquals(0, slits, "slits over the last floors, seed " + seed);
        }
    }

    /**
     * Between d 1,331 and 1,420 no drop from one floor to the next is higher than a great cliff of layer 1 plus the slab
     * under its last floor (≤ 90); ForestCliffsTest checks that every cliff has a way down.
     */
    @Test
    void layerTwoStartsUnderTheLastFloor() {
        for (long seed : SEEDS) {
            AbyssShape shape = new AbyssShape(seed, AbyssLocation.fromSeed(seed, AbyssLocation.DEFAULT_DISTANCE), 1.0);
            Frame frame = shape.funnel().frame();
            int worst = 0;
            for (double a = -Math.PI; a < Math.PI; a += 0.02) {
                int previous = -1;
                for (int r = 650; r >= 380; r--) {
                    int x = frame.blockX(a, r + 0.5);
                    int z = frame.blockZ(a, r + 0.5);
                    int surface = -1;
                    for (int d = 1331; d < 1420 && surface < 0; d++) {
                        AbyssShape.Material m = shape.sample(x, d, z);
                        if (m != AbyssShape.Material.VOID && m != AbyssShape.Material.PATH) {
                            surface = d;
                        }
                    }
                    if (surface > 0 && previous > 0) {
                        worst = Math.max(worst, surface - previous);
                    }
                    if (surface > 0) {
                        previous = surface;
                    }
                }
            }
            assertTrue(worst <= 90, "drop of " + worst + " rows at the passage to layer 2, seed " + seed);
        }
    }
}
