package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.abysse.depth.AbyssDepth;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.worldgen.shape.AbyssShape.Material;
import fr.abysse.worldgen.shape.AbyssShape.Region;
import java.util.EnumMap;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * The two copies of each overlap zone must be identical. Each generator samples a chunk with a
 * cave grid built over the whole height of its own dimension, so the grids differ: this checks
 * that the terrain does not depend on it.
 */
class AbyssSeamTest {
    private static final long[] SEEDS = {42L, 123_456_789L, -987_654_321L};

    private static AbyssShape shape(long seed) {
        return new AbyssShape(seed, AbyssLocation.fromSeed(seed, AbyssLocation.DEFAULT_DISTANCE), 1.0);
    }

    /** The grid a generator of {@code segment} builds for the chunk at (chunkX, chunkZ). */
    private static CaveGrid columnGrid(AbyssShape shape, AbyssSegment segment, int chunkMinX, int chunkMinZ) {
        return shape.caveGrid(chunkMinX, chunkMinZ, segment.toDepth(segment.maxY()), segment.toDepth(segment.minY()));
    }

    @Test
    void overlapZonesAreIdenticalInBothSegments() {
        for (long seed : SEEDS) {
            AbyssShape shape = shape(seed);
            AbyssLocation location = shape.location();
            Random random = new Random(seed);
            Map<Material, Integer> seen = new EnumMap<>(Material.class);
            for (AbyssSegment upper = AbyssSegment.OVERWORLD; upper.below() != null; upper = upper.below()) {
                AbyssSegment lower = upper.below();
                int dTop = lower.minDepth();
                int dBottom = upper.maxDepth();
                assertEquals(AbyssDepth.OVERLAP - 1, dBottom - dTop);
                for (int sample = 0; sample < 60; sample++) {
                    // Chunks from the middle of the void to beyond the shell.
                    double r = random.nextDouble() * (shape.outerRadius(dTop, dBottom) + 40);
                    double angle = random.nextDouble() * Math.PI * 2;
                    int chunkMinX = Math.floorDiv((int) (location.centerX() + Math.cos(angle) * r), 16) * 16;
                    int chunkMinZ = Math.floorDiv((int) (location.centerZ() + Math.sin(angle) * r), 16) * 16;
                    CaveGrid upperGrid = columnGrid(shape, upper, chunkMinX, chunkMinZ);
                    CaveGrid lowerGrid = columnGrid(shape, lower, chunkMinX, chunkMinZ);
                    for (int d = dTop; d <= dBottom; d += 3) {
                        for (int i = 0; i < 4; i++) {
                            int x = chunkMinX + random.nextInt(16);
                            int z = chunkMinZ + random.nextInt(16);
                            double dist = location.distance(x + 0.5, z + 0.5);
                            Material a = shape.sample(x, d, z, dist, upperGrid);
                            Material b = shape.sample(x, d, z, dist, lowerGrid);
                            assertEquals(a, b, "seed " + seed + " at " + x + ", d " + d + ", " + z);
                            seen.merge(a, 1, Integer::sum);
                        }
                    }
                    // Section classification (the fast path) must agree as well.
                    for (int d0 = dTop; d0 + 15 <= dBottom; d0 += 16) {
                        Region a = shape.classify(chunkMinX, chunkMinZ, chunkMinX + 15, chunkMinZ + 15, d0, d0 + 15, upperGrid);
                        Region b = shape.classify(chunkMinX, chunkMinZ, chunkMinX + 15, chunkMinZ + 15, d0, d0 + 15, lowerGrid);
                        assertEquals(a, b);
                    }
                }
            }
            // The rays cross the wall, not necessarily a route: only the base materials must show up.
            for (Material material : new Material[] {Material.VOID, Material.ROCK, Material.CAVE, Material.SHELL, Material.OUTSIDE}) {
                assertTrue(seen.getOrDefault(material, 0) > 0, "no " + material + " sampled for seed " + seed);
            }
        }
    }

    @Test
    void bottomOfTheAbyssIsClosed() {
        for (long seed : SEEDS) {
            AbyssShape shape = shape(seed);
            AbyssLocation location = shape.location();
            assertEquals(Material.SHELL, shape.sample(location.centerX(), AbyssDepth.MAX_DEPTH, location.centerZ()));
            assertEquals(Material.SHELL, shape.sample(location.centerX(), AbyssShape.FLOOR_TOP, location.centerZ()));
            assertEquals(Material.VOID, shape.sample(location.centerX(), AbyssShape.FLOOR_TOP - 1, location.centerZ()));
            assertEquals(AbyssDepth.MAX_DEPTH, AbyssSegment.SEGMENT_5.maxDepth());
        }
    }
}
