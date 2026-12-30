package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Cost of the pure part of a layer 2 chunk: shape and dressing of every block, then its decor features, from the top of the layer to its end,
 * over chunks of the bowl, the rim of the hole and the cavern on seed 42.
 */
class FunnelTimingTest {
    @Test
    void chunksAreCheap() {
        AbyssShape shape = new AbyssShape(42L, new AbyssLocation(0, 0), 1.0);
        FunnelTerrain funnel = shape.funnel();
        FunnelDecor decor = shape.routes().funnelDecor();
        Frame frame = funnel.frame();
        double[] radii = {200, 300, 400};
        int chunks = 0;
        long sink = 0;
        long start = 0;
        for (int pass = 0; pass < 2; pass++) {
            if (pass == 1) {
                start = System.nanoTime();
                chunks = 0;
            }
            for (int k = 0; k < 24; k++) {
                double a = -Math.PI + k * Math.PI / 12 + 0.1;
                int cx = frame.blockX(a, radii[k % 3]) >> 4;
                int cz = frame.blockZ(a, radii[k % 3]) >> 4;
                for (int x = cx * 16; x < cx * 16 + 16; x++) {
                    for (int z = cz * 16; z < cz * 16 + 16; z++) {
                        for (int d = FunnelTerrain.TOP; d < FunnelTerrain.END; d++) {
                            sink += FunnelDress.at(funnel, x, d, z).ordinal();
                        }
                    }
                }
                for (EdgeDecor.Feature f : decor.inChunk(cx, cz)) {
                    for (int x = Math.max(f.x0, cx * 16); x <= Math.min(f.x1, cx * 16 + 15); x++) {
                        for (int z = Math.max(f.z0, cz * 16); z <= Math.min(f.z1, cz * 16 + 15); z++) {
                            for (int d = f.d0; d <= f.d1; d++) {
                                sink += f.at(x, d, z).ordinal();
                            }
                        }
                    }
                }
                chunks++;
            }
        }
        double ms = (System.nanoTime() - start) / 1e6 / chunks;
        System.out.println("layer 2 chunk (pure shape + dressing + decor): " + String.format("%.1f", ms) + " ms, " + sink);
        assertTrue(ms < 150, ms + " ms per chunk");
    }
}
