package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Cost of the pure part of a layer 1 chunk (shape of every block from d 0 to the end of the edge, then
 * the dressing of every block the writer visits, then the decor features of the chunk), over wall chunks around the hole on seed 42.
 */
class EdgeTimingTest {
    @Test
    void wallChunksAreCheap() {
        AbyssShape shape = new AbyssShape(42L, new AbyssLocation(0, 0), 1.0);
        EdgeTerrain edge = shape.edge();
        EdgeDecor decor = shape.routes().edgeDecor();
        Frame frame = edge.frame();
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
                int cx = frame.blockX(a, 520) >> 4;
                int cz = frame.blockZ(a, 520) >> 4;
                for (int x = cx * 16; x < cx * 16 + 16; x++) {
                    for (int z = cz * 16; z < cz * 16 + 16; z++) {
                        for (int d = 0; d < EdgeTerrain.END; d++) {
                            if (edge.solid(x, d, z)) {
                                sink += EdgeDress.at(edge, x, d, z).ordinal();
                            } else {
                                sink += EdgeDress.at(edge, x, d, z).ordinal() * 3;
                            }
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
        System.out.println("layer 1 wall chunk (pure shape + dressing + decor): " + String.format("%.1f", ms) + " ms, " + sink);
        assertTrue(ms < 150, ms + " ms per chunk");
    }
}
