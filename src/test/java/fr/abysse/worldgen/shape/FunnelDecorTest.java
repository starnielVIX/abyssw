package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The decor of the funnel forest (3 seeds): counts, giant leaves standing on their floor, still brooks. */
class FunnelDecorTest {
    private static final long[] SEEDS = {42L, -987654321L, 123456789L};

    @Test
    void forestIsDenseAndStandsOnItsFloors() {
        for (long seed : SEEDS) {
            long start = System.nanoTime();
            AbyssShape shape = new AbyssShape(seed, new AbyssLocation(0, 0), 1.0);
            FunnelDecor decor = shape.routes().funnelDecor();
            FunnelTerrain funnel = shape.funnel();
            System.out.printf("seed %d: plan %.1f s%n", seed, (System.nanoTime() - start) / 1e9);
            Map<EdgeDecor.Kind, Integer> counts = new EnumMap<>(EdgeDecor.Kind.class);
            int platforms = 0;
            for (EdgeDecor.Feature f : decor.features()) {
                counts.merge(f.kind, 1, Integer::sum);
                int[] s = f.spot();
                if (f instanceof FunnelDecor.GiantLeaf leaf) {
                    // The trunk stands on rock, the leaf top is solid and walkable (air above it).
                    assertTrue(funnel.solid(s[0], s[1] + 1, s[2]), "leaf on air at " + s[0] + " " + s[1] + " " + s[2]);
                    int[] top = leaf.leafTop();
                    assertTrue(top != null && s[1] - top[1] >= 15, "no leaf high over " + s[0] + " " + s[2]);
                    if (leaf.platform()) {
                        platforms++;
                    }
                }
                if (f instanceof FunnelDecor.JungleTree) {
                    assertTrue(funnel.solid(s[0], s[1] + 1, s[2]), "tree on air at " + s[0] + " " + s[1] + " " + s[2]);
                }
            }
            System.out.println("seed " + seed + ": " + counts + ", " + platforms + " leaf platforms");
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.GIANT_LEAF, 0) >= 300, "giant leaves " + counts);
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.JUNGLE_TREE, 0) >= 1500, "jungle trees " + counts);
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.RIM_TREE, 0) >= 100, "rim trees " + counts);
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.FALLEN_TRUNK, 0) >= 80, "fallen trunks " + counts);
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.BROOK, 0) >= 8, "brooks " + counts);
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.ROOT_CURTAIN, 0) >= 50, "root curtains " + counts);
            assertTrue(platforms >= 180, platforms + " platforms");
        }
    }

    /** Every water block of a brook is held on its four sides and below by water or solid ground: nothing flows. */
    @Test
    void brooksAreStill() {
        for (long seed : SEEDS) {
            AbyssShape shape = new AbyssShape(seed, new AbyssLocation(0, 0), 1.0);
            FunnelDecor decor = shape.routes().funnelDecor();
            FunnelTerrain funnel = shape.funnel();
            int sources = 0;
            for (FunnelDecor.Brook brook : decor.brooks()) {
                for (long cell : brook.water) {
                    int x = (int) (cell >> 32);
                    int z = (int) cell;
                    for (int d = brook.level; d <= brook.level + 1; d++) {
                        sources++;
                        int[][] around = {{1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, 1, 0}};
                        for (int[] o : around) {
                            int nx = x + o[0];
                            int nd = d + o[1];
                            int nz = z + o[2];
                            if (brook.wet(nx, nd, nz)) {
                                continue;
                            }
                            EdgeDecor.Part part = brook.at(nx, nd, nz);
                            boolean held = part == EdgeDecor.Part.DIRT || part == EdgeDecor.Part.GRASS_BLOCK
                                    || part == EdgeDecor.Part.NONE && funnel.solid(nx, nd, nz);
                            assertTrue(held, "seed " + seed + ": water leaks at " + nx + " " + nd + " " + nz);
                        }
                    }
                }
            }
            assertTrue(sources > 800, sources + " sources");
        }
    }
}
