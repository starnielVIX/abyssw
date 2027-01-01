package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** The inverted forest (3 seeds): hundreds of hanging trees, four continuous chains of clumps down to the camp. */
class InvertedForestTest {
    private static final long[] SEEDS = {42L, -987654321L, 123456789L};

    @Test
    void chainsStepDownWithoutBigJumps() {
        for (long seed : SEEDS) {
            long t0 = System.nanoTime();
            AbyssShape shape = new AbyssShape(seed, new AbyssLocation(0, 0), 1.0);
            InvertedForest forest = shape.routes().funnelDecor().inverted();
            System.out.println("plan " + (System.nanoTime() - t0) / 1_000_000 + " ms");
            assertTrue(forest.trees().size() >= 250, "seed " + seed + ": " + forest.trees().size() + " hanging trees");
            for (InvertedForest.HangingTree t : forest.trees()) {
                int wood = Math.min(t.top, t.woodEnd) - t.ceiling;
                assertTrue(wood >= 30 && wood <= InvertedForest.MAX_TRUNK, "trunk " + wood);
                assertTrue(t.radius() * 2 >= 8 && t.radius() * 2 <= 20, "clump " + t.radius());
                assertTrue(t.trunkRadius() * 2 >= 3 && t.trunkRadius() * 2 <= 8, "trunk width " + t.trunkRadius() * 2);
            }
            List<List<InvertedForest.Node>> chains = forest.chains();
            int c = 0;
            for (List<InvertedForest.Node> chain : chains) {
                StringBuilder sb = new StringBuilder();
                for (InvertedForest.Node n : chain) {
                    sb.append(n.from()).append('@').append(n.d()).append(' ');
                }
                System.out.println("seed " + seed + " chain " + c + ": " + chain.size() + " clumps: " + sb);
                assertTrue(forest.arrived(c), "seed " + seed + " chain " + c + " never reaches the camp: stops at "
                        + chain.get(chain.size() - 1).d());
                assertTrue(forest.ledge(c) != null, "seed " + seed + " chain " + c + ": the way out of the camp never reaches the ledges");
                List<InvertedForest.Node> lower = forest.lowerChains().get(c);
                // Node 0 is the deck of the camp, where the walk rests: the bridge out may follow the bridge in.
                for (int i = 1; i < lower.size(); i++) {
                    assertTrue(lower.get(i).d() >= lower.get(i - 1).d(), "the way below the camp goes down");
                    if (i < 2) {
                        continue;
                    }
                    assertNotEquals(lower.get(i - 1).from(), lower.get(i).from(), "same means twice in a row below the camp");
                }
                for (int i = 1; i < chain.size(); i++) {
                    InvertedForest.Node a = chain.get(i - 1);
                    InvertedForest.Node b = chain.get(i);
                    assertTrue(b.d() >= a.d(), "the chain goes down");
                    assertNotEquals(chain.get(i - 1).from(), b.from(), "same means twice in a row");
                    if (b.from() == InvertedForest.Means.JUMP) {
                        double gap = InvertedForest.jumpGap(a.tree(), b.tree());
                        assertTrue(gap <= InvertedForest.MAX_JUMP + 0.5, "jump of " + gap);
                    }
                }
                c++;
            }
        }
    }

    /** Every walkway is a continuous path: neighbouring cells, never more than one row of drop between them. */
    @Test
    void walkwaysAreContinuous() {
        AbyssShape shape = new AbyssShape(42L, new AbyssLocation(0, 0), 1.0);
        InvertedForest forest = shape.routes().funnelDecor().inverted();
        int walkways = 0;
        for (EdgeDecor.Feature f : forest.features()) {
            if (f instanceof InvertedForest.Walkway w) {
                walkways++;
                for (int[] cell : w.cells) {
                    boolean linked = w.cells.size() == 1;
                    for (int[] o : w.cells) {
                        if (Math.abs(o[0] - cell[0]) + Math.abs(o[1] - cell[1]) == 1 && Math.abs(o[2] - cell[2]) <= 1) {
                            linked = true;
                        }
                    }
                    assertTrue(linked, "lone walkway cell at " + cell[0] + " " + cell[2] + " " + cell[1]);
                }
            }
        }
        assertTrue(walkways >= 12, walkways + " walkways");
    }

    /** Giant chains of block links instead of vanilla chains (user, 2027-01-01): few, whole, no thin chain anywhere. */
    @Test
    void giantChainsOnly() {
        AbyssShape shape = new AbyssShape(42L, new AbyssLocation(0, 0), 1.0);
        InvertedForest forest = shape.routes().funnelDecor().inverted();
        int links = 0;
        int chains = 0;
        for (EdgeDecor.Feature f : forest.features()) {
            if (f instanceof InvertedForest.Walkway w) {
                assertTrue(w.chainsAt.size() <= 2, "walkway with " + w.chainsAt.size() + " chains");
                chains += w.chainsAt.size();
            }
            if (f instanceof InvertedForest.HangingTree t && t.woodEnd < t.top) {
                chains++;
            }
            if (!(f instanceof InvertedForest.Walkway) && !(f instanceof InvertedForest.HangingTree)) {
                continue;
            }
            for (int x = f.x0; x <= f.x1; x++) {
                for (int z = f.z0; z <= f.z1; z++) {
                    for (int d = f.d0; d <= f.d1; d++) {
                        EdgeDecor.Part part = f.at(x, d, z);
                        assertTrue(part != EdgeDecor.Part.CHAIN, "thin chain at " + x + " " + d + " " + z);
                        links += part == EdgeDecor.Part.LINK ? 1 : 0;
                    }
                }
            }
        }
        System.out.println("giant chains " + chains + ", link blocks " + links);
        assertTrue(chains > 10 && links > chains * 20, chains + " chains, " + links + " link blocks");
    }
}
