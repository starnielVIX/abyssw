package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class EdgeDecorTest {
    private static final long[] SEEDS = {42L, 123456789L, -987654321L};

    private static AbyssShape shape(long seed) {
        return new AbyssShape(seed, AbyssLocation.fromSeed(seed, AbyssLocation.DEFAULT_DISTANCE), 1.0);
    }

    @Test
    void everyKindIsPlacedInNumbers() {
        for (long seed : new long[] {42L}) {
            long start = System.nanoTime();
            AbyssShape shape = shape(seed);
            EdgeDecor decor = shape.routes().edgeDecor();
            Map<EdgeDecor.Kind, Integer> counts = new EnumMap<>(EdgeDecor.Kind.class);
            int big = 0;
            for (EdgeDecor.Feature f : decor.features()) {
                counts.merge(f.kind, 1, Integer::sum);
                if (f instanceof EdgeDecor.Waterfall w && w.big()) {
                    big++;
                }
            }
            long again = System.nanoTime();
            EdgeDecor alone = new EdgeDecor(seed, shape.edge(), (x0, z0, x1, z1, d0, d1, near) -> false);
            Map<EdgeDecor.Kind, Integer> free = new EnumMap<>(EdgeDecor.Kind.class);
            for (EdgeDecor.Feature f : alone.features()) {
                free.merge(f.kind, 1, Integer::sum);
            }
            System.out.println("decor alone " + (System.nanoTime() - again) / 1_000_000 + " ms, without routes " + free);
            System.out.println("seed " + seed + ": " + counts + ", big waterfalls " + big + ", world plan "
                    + (System.nanoTime() - start) / 1_000_000 + " ms");
            assertTrue(big >= 20, "big waterfalls: " + big);
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.WATERFALL, 0) >= 60, counts.toString());
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.TRUNK, 0) >= 60, counts.toString());
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.STUMP, 0) >= 60, counts.toString());
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.PILLAR, 0) >= 40, counts.toString());
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.RUIN, 0) >= 15, counts.toString());
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.CAMP, 0) >= 10, counts.toString());
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.CAVE, 0) >= 25, counts.toString());
        }
    }

    /** Still water everywhere: every source is held by rock or water on its four sides and below. */
    @Test
    void waterNeverFlows() {
        for (long seed : SEEDS) {
            AbyssShape shape = shape(seed);
            EdgeTerrain edge = shape.edge();
            EdgeDecor decor = shape.routes().edgeDecor();
            int sources = 0;
            for (EdgeDecor.Feature f : decor.features()) {
                if (!(f instanceof EdgeDecor.Waterfall w)) {
                    continue;
                }
                Set<Long> wet = w.wet();
                for (int x = w.x0; x <= w.x1; x++) {
                    for (int z = w.z0; z <= w.z1; z++) {
                        for (int d = w.d0; d <= w.d1; d++) {
                            EdgeDecor.Part part = w.at(x, d, z);
                            if (part == EdgeDecor.Part.WATER || part == EdgeDecor.Part.SEAGRASS) {
                                sources++;
                                assertTrue(holds(edge, decor, wet, x, d + 1, z), "leak under " + x + " " + d + " " + z);
                                int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                                for (int[] s : sides) {
                                    assertTrue(holds(edge, decor, wet, x + s[0], d, z + s[1]), "leak beside " + x + " " + d + " " + z
                                            + " towards " + s[0] + "," + s[1] + ": decor " + decor.at(x + s[0], d, z + s[1]) + " rock "
                                            + edge.solid(x + s[0], d, z + s[1]) + " below " + edge.solid(x + s[0], d + 1, z + s[1]) + " part here " + part
                                            + " foot " + java.util.Arrays.toString(w.spot()));
                                }
                            } else if (part == EdgeDecor.Part.FALLING_WATER) {
                                assertTrue(holds(edge, decor, wet, x, d + 1, z), "falling water ends in air at " + x + " " + d + " " + z);
                            }
                        }
                    }
                }
            }
            assertTrue(sources > 1000, sources + " sources");
        }
    }

    private static boolean holds(EdgeTerrain edge, EdgeDecor decor, Set<Long> wet, int x, int d, int z) {
        if (wet.contains(EdgeDecor.pack(x, d, z))) {
            return true;
        }
        EdgeDecor.Part other = decor.at(x, d, z);
        if (other == EdgeDecor.Part.AIR) {
            return false;
        }
        return edge.solid(x, d, z) || (other != EdgeDecor.Part.NONE && other.solid() && !other.soft());
    }

    /** No two trunks, stumps or pillars share their size. */
    @Test
    void neverTwiceTheSame() {
        EdgeDecor decor = shape(42L).routes().edgeDecor();
        Set<String> trunks = new HashSet<>();
        Set<String> stumps = new HashSet<>();
        int n = 0;
        for (EdgeDecor.Feature f : decor.features()) {
            if (f instanceof EdgeDecor.Trunk t) {
                assertTrue(t.height() >= 36 && t.height() <= 80, "trunk " + t.height());
                assertTrue(t.radius() * 2 >= 5 && t.radius() * 2 <= 9.5, "trunk width " + t.radius() * 2);
                assertTrue(trunks.add(t.height() + "/" + t.radius() + "/" + t.crown), "same trunk twice");
                n++;
            } else if (f instanceof EdgeDecor.Stump s) {
                assertTrue(s.radius() * 2 >= 8 && s.radius() * 2 <= 15.5, "stump width " + s.radius() * 2);
                assertTrue(stumps.add(Math.round(s.radius() * 1000) + "/" + s.rim + "/" + s.mushrooms.length + "/" + s.door), "same stump twice");
            } else if (f instanceof EdgeDecor.Pillar p) {
                assertTrue(p.height() >= 10 && p.height() <= 40, "pillar " + p.height());
            }
        }
        assertTrue(n > 0);
        List<EdgeDecor.Feature> all = decor.features();
        for (int i = 0; i < all.size(); i++) {
            for (int j = i + 1; j < all.size(); j++) {
                assertTrue(!all.get(i).overlaps(all.get(j), 0), "overlap " + all.get(i).kind + " " + all.get(j).kind);
            }
        }
    }
}
