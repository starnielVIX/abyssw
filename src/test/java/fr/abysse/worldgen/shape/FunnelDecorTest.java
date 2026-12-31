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
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.GIANT_LEAF, 0) >= 250, "giant leaves " + counts);
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.JUNGLE_TREE, 0) >= 1500, "jungle trees " + counts);
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.RIM_TREE, 0) >= 100, "rim trees " + counts);
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.FALLEN_TRUNK, 0) >= 80, "fallen trunks " + counts);
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.BROOK, 0) >= 8, "brooks " + counts);
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.ROOT_CURTAIN, 0) >= 50, "root curtains " + counts);
            assertTrue(platforms >= 170, platforms + " platforms");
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

    /**
     * Relics, dens and the great nest (3 seeds): 60–80 pots of relics in layer 2 (hollow trunks of the plateaus and
     * caches in the clumps of the chains), every pot on solid ground with air above, the dens of the inbyos on the
     * plateaus, the nest of the Weeper Mother on a clump of the inverted forest.
     */
    @Test
    void relicsDensAndTheGreatNest() {
        for (long seed : SEEDS) {
            AbyssShape shape = new AbyssShape(seed, new AbyssLocation(0, 0), 1.0);
            FunnelDecor decor = shape.routes().funnelDecor();
            int trunks = 0;
            int clumps = 0;
            for (EdgeDecor.Feature f : decor.features()) {
                int[] pot = f.relic();
                if (pot == null) {
                    continue;
                }
                if (f instanceof FunnelDecor.HollowTrunk) {
                    trunks++;
                } else {
                    clumps++;
                }
                assertTrue(f.at(pot[0], pot[1], pot[2]) == EdgeDecor.Part.POT, "no pot at " + pot[0] + " " + pot[1] + " " + pot[2]);
                EdgeDecor.Part under = f.at(pot[0], pot[1] + 1, pot[2]);
                boolean ground = f instanceof FunnelDecor.HollowTrunk ? shape.funnel().solid(pot[0], pot[1] + 1, pot[2]) || under == EdgeDecor.Part.ROOTED_DIRT
                        : under == EdgeDecor.Part.MOSS_BLOCK || under == EdgeDecor.Part.ROOTED_DIRT;
                assertTrue(ground, "pot over " + under + " at " + pot[0] + " " + pot[1] + " " + pot[2]);
                assertTrue(!shape.funnel().solid(pot[0], pot[1] - 1, pot[2]), "pot buried at " + pot[0] + " " + pot[1] + " " + pot[2]);
            }
            int dens = decor.dens().size();
            int[] nest = decor.inverted().bossNest();
            System.out.printf("seed %d: %d pots (%d hollow trunks, %d clumps), %d dens, nest %s%n", seed, trunks + clumps, trunks, clumps, dens,
                    nest == null ? "none" : nest[0] + " " + nest[1] + " " + nest[2]);
            assertTrue(trunks + clumps >= 60 && trunks + clumps <= 80, "seed " + seed + ": " + (trunks + clumps) + " pots");
            assertTrue(clumps >= 15, "seed " + seed + ": " + clumps + " caches in the clumps");
            assertTrue(dens >= 15, "seed " + seed + ": " + dens + " dens");
            assertTrue(nest != null && nest[1] > FunnelTerrain.CEILING && nest[1] < FunnelTerrain.END, "seed " + seed + ": no great nest");
        }
    }
}
