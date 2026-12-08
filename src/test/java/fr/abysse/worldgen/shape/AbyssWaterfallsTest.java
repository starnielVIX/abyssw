package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.abysse.worldgen.shape.AbyssWaterfalls.Part;
import fr.abysse.worldgen.shape.AbyssWaterfalls.Waterfall;
import org.junit.jupiter.api.Test;

class AbyssWaterfallsTest {

    @Test
    void tenWaterfallsInsideTheirBoundsAndClosed() {
        for (long seed : new long[] {1L, 42L, 987654321L}) {
            AbyssShape shape = new AbyssShape(seed, AbyssLocation.fromSeed(seed, 4000), 1.0);
            AbyssWaterfalls waterfalls = new AbyssWaterfalls(seed, shape);
            assertEquals(AbyssWaterfalls.COUNT, waterfalls.all().size());
            for (Waterfall w : waterfalls.all()) {
                assertTrue(w.dTop() >= 8 && w.dBasin() - w.dTop() >= 45, w.toString());
                int sources = 0;
                int falling = 0;
                for (int x = w.minX() - 3; x <= w.maxX() + 3; x++) {
                    for (int z = w.minZ() - 3; z <= w.maxZ() + 3; z++) {
                        for (int d = w.dMin() - 3; d <= w.dMax() + 3; d++) {
                            Part part = w.at(x, d, z);
                            if (part == Part.NONE) {
                                continue;
                            }
                            assertTrue(w.intersects(x, z, x, z, d, d), "outside bounds " + x + "," + d + "," + z);
                            if (part == Part.WATER_FALLING) {
                                falling++;
                                // Falling water always has water or the basin below it.
                                Part below = w.at(x, d + 1, z);
                                assertTrue(below == Part.WATER_FALLING || below == Part.WATER_SOURCE, "below " + below);
                            }
                            if (part == Part.WATER_SOURCE || part == Part.WATER_LIP) {
                                sources++;
                                // Every water block is contained: each horizontal neighbour is water or rock,
                                // except the lip which spills into the falling column.
                                for (int[] n : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                                    Part side = w.at(x + n[0], d, z + n[1]);
                                    boolean ok = side == Part.ROCK || side == Part.WATER_SOURCE || side == Part.WATER_LIP
                                            || (part == Part.WATER_LIP && side == Part.AIR);
                                    assertTrue(ok, "leak next to " + part + " at " + x + "," + d + "," + z + ": " + side);
                                }
                                Part below = w.at(x, d + 1, z);
                                assertTrue(below == Part.ROCK || (part == Part.WATER_LIP && below == Part.WATER_FALLING), "floor " + below);
                            }
                        }
                    }
                }
                assertEquals(3 * (w.dBasin() - w.dTop() - 1), falling);
                assertTrue(sources > 30, "sources " + sources);
            }
        }
    }
}
