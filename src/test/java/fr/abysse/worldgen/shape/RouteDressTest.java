package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.abysse.worldgen.shape.RoutePlanner.Chain;
import fr.abysse.worldgen.shape.RoutePlanner.Node;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Checks the dressing of the routes: every kind shows up somewhere, nothing stands on the
 * recorded points of the routes, the hot water of the cups is closed, and the dressing only
 * depends on the block.
 */
class RouteDressTest {
    private static final AbyssShape SHAPE = new AbyssShape(42L, new AbyssLocation(0, 0), 1.0);
    private static final int MAX_VOLUME = 400_000;

    private static double r(int x, int z) {
        return SHAPE.location().distance(x + 0.5, z + 0.5);
    }

    private static boolean obstacle(RouteDress dress) {
        return dress == RouteDress.FENCE || dress == RouteDress.LOG_X || dress == RouteDress.LOG_Z
                || dress == RouteDress.LANTERN;
    }

    @Test
    void everyKindShowsUpAndPointsStayClear() {
        AbyssRoutes routes = SHAPE.routes();
        Map<RouteDress, Integer> counts = new EnumMap<>(RouteDress.class);
        int hotWater = 0;
        int openWater = 0;
        for (RoutePiece piece : routes.pieces()) {
            if (piece.dLo > 12000) {
                continue;
            }
            long volume = (long) (piece.x1 - piece.x0 + 1) * (piece.z1 - piece.z0 + 1) * (piece.dHi - piece.dLo + 2);
            if (volume > MAX_VOLUME) {
                continue;
            }
            for (int x = piece.x0; x <= piece.x1; x++) {
                for (int z = piece.z0; z <= piece.z1; z++) {
                    double r = r(x, z);
                    for (int d = piece.dLo; d <= piece.dHi + 1; d++) {
                        RouteDress dress = routes.dressAt(x, d, z, r);
                        if (dress == RouteDress.NONE) {
                            continue;
                        }
                        counts.merge(dress, 1, Integer::sum);
                        if (dress == RouteDress.HOT_WATER && routes.at(x, d, z, r) == RoutePart.CAP) {
                            hotWater++;
                            if (!closed(routes, x, d, z)) {
                                if (openWater == 0) {
                                    System.out.println("open hot water at " + x + " " + d + " " + z + ": " + around(routes, x, d, z));
                                }
                                openWater++;
                            }
                        }
                    }
                }
            }
        }
        System.out.println("route dressing: " + counts);
        for (RouteDress kind : RouteDress.values()) {
            // Fences, lanterns and caches were the dressing of the old layer 1 trail; layer 1 is tested by the edge tests.
            if (kind != RouteDress.NONE && kind != RouteDress.FENCE && kind != RouteDress.LANTERN && kind != RouteDress.CACHE) {
                assertTrue(counts.getOrDefault(kind, 0) > 0, "no " + kind);
            }
        }
        assertTrue(hotWater > 0);
        assertEquals(0, openWater, "hot water next to the open air");

        int blocked = 0;
        for (Chain chain : routes.planner().chains) {
            for (Node node : chain.nodes) {
                int x = routes.frame().blockX(node.a(), node.r());
                int z = routes.frame().blockZ(node.a(), node.r());
                for (int d = node.d() - 1; d <= node.d(); d++) {
                    if (obstacle(routes.dressAt(x, d, z, r(x, z)))) {
                        blocked++;
                    }
                }
            }
        }
        assertEquals(0, blocked, "dressing standing on a point of a route");
    }

    private static String around(AbyssRoutes routes, int x, int d, int z) {
        StringBuilder text = new StringBuilder();
        int[][] sides = {{1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, 1, 0}};
        for (int[] side : sides) {
            int nx = x + side[0];
            int nz = z + side[2];
            int nd = d + side[1];
            text.append(routes.at(nx, nd, nz, r(nx, nz))).append('/').append(routes.dressAt(nx, nd, nz, r(nx, nz))).append(' ');
        }
        return text.toString();
    }

    /** Hot water is held by the cap (or the rock floor of the path onto it) around it and the basin floor under it. */
    private static boolean closed(AbyssRoutes routes, int x, int d, int z) {
        int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] side : sides) {
            int nx = x + side[0];
            int nz = z + side[1];
            double nr = r(nx, nz);
            RoutePart part = routes.at(nx, d, nz, nr);
            boolean solid = part == RoutePart.CAP || part == RoutePart.FLOOR || part == RoutePart.STEM;
            if (routes.dressAt(nx, d, nz, nr) != RouteDress.HOT_WATER && !solid) {
                return false;
            }
        }
        RouteDress below = routes.dressAt(x, d + 1, z, r(x, z));
        return below == RouteDress.CUP_FLOOR || below == RouteDress.STEAM_VENT;
    }

    @Test
    void everyInvertedForestRouteHasItsSeekersCamp() {
        int camps = 0;
        for (RoutePiece piece : SHAPE.routes().pieces()) {
            if (piece instanceof RoomPiece room && room.seekers) {
                camps++;
                assertTrue(room.feet >= RoutePlanner.SEEKERS_CAMP - 20 && room.feet < RoutePlanner.SEEKERS_CAMP + 120,
                        "Seekers' Camp at " + room.feet);
            }
        }
        // Four routes cross layer 2.
        assertEquals(4, camps);
    }

    @Test
    void dressingIsAPureFunctionOfTheBlock() {
        AbyssShape again = new AbyssShape(42L, new AbyssLocation(0, 0), 1.0);
        int checked = 0;
        for (RoutePiece piece : SHAPE.routes().pieces()) {
            if (piece.dLo > 12000 || checked > 200_000) {
                continue;
            }
            int x = (piece.x0 + piece.x1) / 2;
            int z = (piece.z0 + piece.z1) / 2;
            double r = r(x, z);
            for (int d = piece.dLo; d <= piece.dHi + 1; d++) {
                assertEquals(SHAPE.routes().dressAt(x, d, z, r), again.routes().dressAt(x, d, z, r));
                checked++;
            }
        }
        assertTrue(checked > 1000);
    }

    /**
     * Explorers' caches: in small caves along every stretch of the network, enough in the first two
     * layers to bring five relics back to the guild, none in an overlap zone.
     */
    @Test
    void cachesAlongTheRoutes() {
        java.util.List<int[]> caches = SHAPE.routes().caches();
        long shallow = caches.stream().filter(c -> c[1] < 2600).count();
        long deep = caches.stream().filter(c -> c[1] >= 12000).count();
        System.out.println("caches: " + caches.size() + " (layers 1-2: " + shallow + ", below d 12000: " + deep + ")");
        assertTrue(caches.size() >= 10, "caches: " + caches.size());
        assertTrue(deep >= 3, "caches below d 12000: " + deep);
        for (int[] c : caches) {
            assertTrue(!fr.abysse.depth.AbyssDepth.isInOverlap(c[1]), "cache in an overlap zone at d " + c[1]);
        }
    }
}
