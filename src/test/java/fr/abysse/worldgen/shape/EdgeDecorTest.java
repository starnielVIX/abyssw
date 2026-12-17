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
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.NEST, 0) >= 20, counts.toString());
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.TREE, 0) >= 250, counts.toString());
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.HUT, 0) >= 15, counts.toString());
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.ARCH, 0) >= 15, counts.toString());
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.LAKE, 0) >= 12, counts.toString());
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.BIVOUAC, 0) >= 20, counts.toString());
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.TOWER, 0) >= 12, counts.toString());
            assertTrue(counts.getOrDefault(EdgeDecor.Kind.DIG, 0) >= 15, counts.toString());
            assertTrue(decor.relics().size() >= 300, decor.relics().size() + " pots of relics");
        }
    }

    /**
     * 150–220 relic caches per world, each a closed hollow with its pot behind two blocks of cobblestone in the face
     * of a cliff, and on average at least 25 of them within 15 blocks of each main way.
     */
    @Test
    void relicCachesBesideTheWays() {
        for (long seed : SEEDS) {
            AbyssShape shape = shape(seed);
            AbyssRoutes routes = shape.routes();
            EdgeTerrain edge = shape.edge();
            Frame frame = routes.frame();
            List<EdgeDecor.Cache> caches = routes.edgeDecor().features().stream()
                    .filter(f -> f instanceof EdgeDecor.Cache).map(f -> (EdgeDecor.Cache) f).toList();
            assertTrue(caches.size() >= 150 && caches.size() <= 220, "seed " + seed + ": " + caches.size() + " caches");
            for (EdgeDecor.Cache cache : caches) {
                int[] spot = cache.spot();
                assertTrue(cache.at(spot[0], spot[1], spot[2]) == EdgeDecor.Part.POT, "pot");
                int[] face = cache.face();
                assertTrue(edge.solid(face[0], spot[1], face[1]) && edge.solid(face[0], spot[1] - 1, face[1]), "face in the rock");
                // Closed: the rock holds every block touching the hollow by a face.
                for (int x = spot[0] - 2; x <= spot[0] + 2; x++) {
                    for (int z = spot[2] - 2; z <= spot[2] + 2; z++) {
                        for (int d = spot[1] - 3; d <= spot[1] + 1; d++) {
                            int out = (Math.abs(x - spot[0]) == 2 ? 1 : 0) + (Math.abs(z - spot[2]) == 2 ? 1 : 0)
                                    + (d == spot[1] - 3 || d == spot[1] + 1 ? 1 : 0);
                            if (out == 1) {
                                assertTrue(edge.solid(x, d, z), "seed " + seed + ": cache at " + spot[0] + ", " + spot[1] + ", " + spot[2] + " open");
                            }
                        }
                    }
                }
            }
            int total = 0;
            for (List<EdgeRoutes.Step> way : routes.edgeRoutes().mains) {
                int near = 0;
                for (EdgeDecor.Cache cache : caches) {
                    int[] spot = cache.spot();
                    boolean close = false;
                    for (EdgeRoutes.Step step : way) {
                        double dx = frame.blockX(step.a(), step.r()) + 0.5 - (spot[0] + 0.5);
                        double dz = frame.blockZ(step.a(), step.r()) + 0.5 - (spot[2] + 0.5);
                        double dd = step.d() - spot[1];
                        if (dx * dx + dz * dz + dd * dd <= EdgeDecor.CACHE_REACH * EdgeDecor.CACHE_REACH) {
                            close = true;
                            break;
                        }
                    }
                    near += close ? 1 : 0;
                }
                total += near;
            }
            double mean = total / (double) routes.edgeRoutes().mains.size();
            System.out.println("seed " + seed + ": " + caches.size() + " relic caches, " + mean + " within 15 blocks of a main way on average");
            assertTrue(mean >= 25, "seed " + seed + ": " + mean + " caches beside a way on average");
        }
    }

    /** Still water everywhere: every source is held by rock or water on its four sides and below. */
    /** Hammerbeak nests: hay on rock at the floor, open air above the bowl, on the lip of a floor. */
    @Test
    void nestsSitOnTheEdges() {
        for (long seed : new long[] {42L, 123456789L, -987654321L}) {
            AbyssShape shape = shape(seed);
            EdgeTerrain edge = shape.edge();
            EdgeDecor decor = shape.routes().edgeDecor();
            List<int[]> nests = decor.nests();
            assertTrue(nests.size() >= 20, "seed " + seed + ": " + nests.size() + " nests");
            for (int[] n : nests) {
                int floor = n[1] + 1;
                assertTrue(decor.at(n[0], floor, n[2]) == EdgeDecor.Part.HAY, "hay at " + n[0] + "," + floor + "," + n[2]);
                assertTrue(edge.solid(n[0], floor + 1, n[2]), "rock under the nest");
                for (int h = 1; h <= 3; h++) {
                    assertTrue(!edge.solid(n[0], floor - h, n[2]), "air above the nest");
                }
                // Over the drop: open air within 8 blocks towards the shaft at the level of the nest.
                Frame frame = edge.frame();
                double a = frame.angle(n[0], n[2]);
                double r = frame.radius(n[0], n[2]);
                boolean drop = false;
                for (int k = 3; k <= 8 && !drop; k++) {
                    int x = frame.blockX(a, r - k);
                    int z = frame.blockZ(a, r - k);
                    drop = !edge.solid(x, floor, z) && !edge.solid(x, floor + 1, z);
                }
                assertTrue(drop, "nest at " + n[0] + "," + n[2] + " not on an edge");
            }
        }
    }

    /** The middle of the hole stays free over the whole of layer 1: nothing solid within 420 blocks of the axis. */
    @Test
    void shaftStaysFree() {
        for (long seed : new long[] {42L, 123456789L, -987654321L}) {
            AbyssShape shape = shape(seed);
            EdgeTerrain edge = shape.edge();
            Frame frame = edge.frame();
            int checked = 0;
            for (int d = 0; d < EdgeTerrain.LAST_FLOOR; d += 3) {
                for (int k = 0; k < 720; k++) {
                    double a = -Math.PI + k * Math.PI / 360;
                    int x = frame.blockX(a, 419.0);
                    int z = frame.blockZ(a, 419.0);
                    if (frame.radius(x, z) > 419.5) {
                        continue;
                    }
                    assertTrue(!edge.solid(x, d, z), "seed " + seed + ": rock at d " + d + " r 419");
                    checked++;
                }
            }
            assertTrue(checked > 100000, "checked " + checked);
        }
    }

    @Test
    void waterNeverFlows() {
        for (long seed : SEEDS) {
            AbyssShape shape = shape(seed);
            EdgeTerrain edge = shape.edge();
            EdgeDecor decor = shape.routes().edgeDecor();
            int sources = 0;
            for (EdgeDecor.Feature f : decor.features()) {
                Set<Long> wet = f instanceof EdgeDecor.Waterfall fall ? fall.wet() : f instanceof EdgeDecor.Lake lake ? lake.wet() : null;
                if (wet == null) {
                    continue;
                }
                EdgeDecor.Feature w = f;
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

    /** Lakes have a spring falling into them and most have a landing stage on posts. */
    @Test
    void lakesHaveSpringsAndLandings() {
        EdgeDecor decor = shape(42L).routes().edgeDecor();
        int lakes = 0;
        int landings = 0;
        for (EdgeDecor.Feature f : decor.features()) {
            if (f instanceof EdgeDecor.Lake lake) {
                lakes++;
                assertTrue(lake.falling.size() >= 4, "spring drop " + lake.falling.size());
                if (!lake.deck.isEmpty()) {
                    landings++;
                    assertTrue(lake.posts.size() == 4, "posts " + lake.posts.size());
                }
            }
        }
        System.out.println("lakes " + lakes + ", landings " + landings);
        assertTrue(landings * 2 >= lakes, landings + " landings for " + lakes + " lakes");
    }

    /** Bivouacs are camps: a bed with air above both halves, a lit fire, and inCamp holds at the bed. */
    @Test
    void bivouacsAreCamps() {
        for (long seed : SEEDS) {
            AbyssShape shape = shape(seed);
            AbyssRoutes routes = shape.routes();
            int n = 0;
            int ruined = 0;
            int huts = 0;
            for (EdgeDecor.Feature f : routes.edgeDecor().features()) {
                if (f instanceof EdgeDecor.Hut h) {
                    huts++;
                    ruined += h.ruined() ? 1 : 0;
                }
                if (!(f instanceof EdgeDecor.Bivouac b)) {
                    continue;
                }
                n++;
                int beds = 0;
                int fires = 0;
                for (int x = b.x0; x <= b.x1; x++) {
                    for (int z = b.z0; z <= b.z1; z++) {
                        for (int d = b.d0; d <= b.d1; d++) {
                            EdgeDecor.Part part = b.at(x, d, z);
                            if (part == EdgeDecor.Part.BED_FOOT || part == EdgeDecor.Part.BED_HEAD) {
                                beds++;
                                assertTrue(shape.edge().solid(x, d + 1, z), "bed on air");
                                assertTrue(b.at(x, d - 1, z) == EdgeDecor.Part.CLEAR, "no room above the bed");
                                assertTrue(routes.inCamp(x, d, z), "bed outside the camp");
                            } else if (part == EdgeDecor.Part.CAMPFIRE_LIT) {
                                fires++;
                            }
                        }
                    }
                }
                assertTrue(beds == 2 && fires == 1, "beds " + beds + " fires " + fires);
            }
            assertTrue(n >= 12, "bivouacs " + n);
            assertTrue(ruined > 0 && ruined < huts, ruined + " ruined of " + huts);
        }
    }

    /**
     * Every pot of relics stands where its feature says, on something solid, with air (or the pot's own clearing)
     * around to reach it; tower and dig ladders lean on a solid block.
     */
    @Test
    void relicPotsAreReachable() {
        for (long seed : SEEDS) {
            AbyssShape shape = shape(seed);
            EdgeTerrain edge = shape.edge();
            EdgeDecor decor = shape.routes().edgeDecor();
            int pots = 0;
            for (EdgeDecor.Feature f : decor.features()) {
                int[] r = f.relic();
                if (r == null) {
                    continue;
                }
                pots++;
                assertTrue(f.at(r[0], r[1], r[2]) == EdgeDecor.Part.POT, f.kind + " pot missing at " + java.util.Arrays.toString(r));
                EdgeDecor.Part under = f.at(r[0], r[1] + 1, r[2]);
                assertTrue(edge.solid(r[0], r[1] + 1, r[2]) && (under == EdgeDecor.Part.NONE || under.solid())
                        || under.solid() && under != EdgeDecor.Part.NONE, f.kind + " pot on air at " + java.util.Arrays.toString(r));
                if (f.kind != EdgeDecor.Kind.CACHE) {
                    EdgeDecor.Part above = f.at(r[0], r[1] - 1, r[2]);
                    assertTrue(above == EdgeDecor.Part.CLEAR || above == EdgeDecor.Part.NONE && !edge.solid(r[0], r[1] - 1, r[2]),
                            f.kind + " pot buried at " + java.util.Arrays.toString(r) + ": " + above);
                }
                if (f instanceof EdgeDecor.Tower || f instanceof EdgeDecor.Dig) {
                    for (int x = f.x0; x <= f.x1; x++) {
                        for (int z = f.z0; z <= f.z1; z++) {
                            for (int d = f.d0; d <= f.d1; d++) {
                                if (f.at(x, d, z) != EdgeDecor.Part.LADDER) {
                                    continue;
                                }
                                // Ladders face south in the feature's frame: they lean on the block to its north.
                                int[] n = EdgeDecor.worldOf(0, -1, f.turns);
                                EdgeDecor.Part back = f.at(x + n[0], d, z + n[1]);
                                assertTrue(back.solid() && back != EdgeDecor.Part.NONE || back == EdgeDecor.Part.NONE && edge.solid(x + n[0], d, z + n[1]),
                                        f.kind + " ladder on air at " + x + " " + d + " " + z + ": " + back);
                            }
                        }
                    }
                }
            }
            System.out.println("seed " + seed + ": " + pots + " pots of relics");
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
