package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.abysse.worldgen.shape.SeekersCamp.Part;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The Seekers' Camp (seed 42): a ball about 40 across, five floors, ten beds and ten dwellers, every place of work and
 * every bed reached on foot from each door, the lift, portholes, telescopes, chimneys. With -PfunnelView it also draws
 * {@code docs/couche2_camp.png}: a vertical slice through the centre and the plan of each floor.
 */
class SeekersCampTest {
    private static SeekersCamp camp;

    @BeforeAll
    static void plan() {
        AbyssShape shape = new AbyssShape(42L, new AbyssLocation(0, 0), 1.0);
        camp = shape.routes().funnelDecor().camp();
    }

    private static Part part(int x, int d, int z) {
        int code = camp.at(x, d, z);
        return code < 0 ? null : SeekersCamp.part(code);
    }

    private static boolean passable(Part p) {
        return p == null || p == Part.AIR || p == Part.SIGN || p == Part.HANGING_SIGN || p == Part.BUBBLES
                || p == Part.MOSS_CARPET || p == Part.HANGING_ROOTS || p == Part.CAVE_VINES || p == Part.CAVE_VINES_LIT;
    }

    private static boolean standable(int x, int d, int z) {
        Part below = part(x, d + 1, z);
        return passable(part(x, d, z)) && passable(part(x, d - 1, z)) && below != null && !passable(below)
                && below != Part.FENCE;
    }

    @Test
    void ballFloorsBedsAndDwellers() {
        int cx = camp.centreX();
        int cz = camp.centreZ();
        int west = Integer.MAX_VALUE;
        int east = Integer.MIN_VALUE;
        for (int x = cx - 30; x <= cx + 30; x++) {
            Part p = part(x, SeekersCamp.CENTRE, cz + 3);
            if (p == Part.MOSS || p == Part.AZALEA_LEAVES || p == Part.FLOWERING_AZALEA) {
                west = Math.min(west, x);
                east = Math.max(east, x);
            }
        }
        int width = east - west + 1;
        assertTrue(width >= 36 && width <= 46, "ball " + width + " wide");
        assertEquals(10, camp.spots().size());
        java.util.Set<String> roles = new HashSet<>();
        for (SeekersCamp.Spot spot : camp.spots()) {
            // Every place of the plan has its dweller (throws for an unknown role).
            roles.add(fr.abysse.camp.SeekerRole.byId(spot.role()).id());
        }
        assertEquals(fr.abysse.camp.SeekerRole.values().length, roles.size());
        assertTrue(camp.beds().size() >= 10, camp.beds().size() + " beds");
        assertEquals(4, camp.landings().size(), "four doors");
        Map<Part, Integer> counts = new EnumMap<>(Part.class);
        for (int x = camp.minX(); x <= camp.maxX(); x++) {
            for (int z = camp.minZ(); z <= camp.maxZ(); z++) {
                for (int d = camp.minD(); d <= camp.maxD(); d++) {
                    Part p = part(x, d, z);
                    if (p != null) {
                        counts.merge(p, 1, Integer::sum);
                    }
                }
            }
        }
        System.out.println("camp: " + counts);
        assertTrue(counts.getOrDefault(Part.BRASS, 0) > 60, "portholes");
        assertEquals(3, (int) counts.getOrDefault(Part.TINTED_GLASS, 0), "telescopes");
        assertEquals(2, (int) counts.getOrDefault(Part.CAMPFIRE, 0), "chimneys");
        assertTrue(counts.getOrDefault(Part.CHAIN, 0) > 20, "cables");
        assertTrue(counts.getOrDefault(Part.STAIRS, 0) >= 20, "spiral stair");
        assertTrue(counts.getOrDefault(Part.BUBBLES, 0) >= 26, "lift");
        assertEquals(Part.SOUL_SAND, part(cx + SeekersCamp.LIFT_X, SeekersCamp.CENTRE - SeekersCamp.FLOORS[0], cz + SeekersCamp.LIFT_Z));
    }

    @Test
    void everyPlaceIsReachedOnFootFromEachDoor() {
        for (int[] start : camp.landings()) {
            assertTrue(standable(start[0], start[1], start[2]), "landing " + start[0] + " " + start[1] + " " + start[2]);
            Set<Long> seen = new HashSet<>();
            ArrayDeque<int[]> queue = new ArrayDeque<>();
            queue.add(start);
            seen.add(key(start));
            while (!queue.isEmpty()) {
                int[] c = queue.poll();
                for (int[] o : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    for (int dy = -1; dy <= 3; dy++) {
                        // One row up (a step or a stair), or down a few rows.
                        int[] n = {c[0] + o[0], c[1] + (dy == -1 ? -1 : dy), c[2] + o[1]};
                        if (Math.abs(n[0] - camp.centreX()) > 40 || Math.abs(n[2] - camp.centreZ()) > 40) {
                            continue;
                        }
                        if (dy == -1 && !passable(part(c[0], c[1] - 2, c[2]))) {
                            continue;
                        }
                        if (standable(n[0], n[1], n[2]) && seen.add(key(n))) {
                            queue.add(n);
                        }
                    }
                }
            }
            for (SeekersCamp.Spot spot : camp.spots()) {
                assertTrue(seen.contains(key(spot.work())), spot.role() + " cannot be reached at " + java.util.Arrays.toString(spot.work()));
            }
            for (int[] bed : camp.beds()) {
                boolean beside = false;
                for (int[] o : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    beside |= seen.contains(key(new int[] {bed[0] + o[0], bed[1], bed[2] + o[1]}));
                }
                assertTrue(beside, "bed " + java.util.Arrays.toString(bed));
            }
            // Every floor is reached.
            for (int f : SeekersCamp.FLOORS) {
                int feet = SeekersCamp.CENTRE - f - 1;
                boolean any = seen.stream().anyMatch(k -> (int) (k & 0xFFFFF) == feet);
                assertTrue(any, "floor " + f);
            }
        }
    }

    private static long key(int[] c) {
        return ((long) (c[0] - camp.centreX() + 4096) << 40) | ((long) (c[2] - camp.centreZ() + 4096) << 20) | (c[1] & 0xFFFFF);
    }

    @Test
    void picture() throws IOException {
        if (!"true".equals(System.getProperty("abysse.funnelView"))) {
            return;
        }
        int size = 64;
        int scale = 6;
        int cx = camp.centreX();
        int cz = camp.centreZ();
        int panels = 2 + SeekersCamp.FLOORS.length;
        BufferedImage img = new BufferedImage(panels * size * scale, size * scale, BufferedImage.TYPE_INT_RGB);
        for (int panel = 0; panel < panels; panel++) {
            for (int u = 0; u < size; u++) {
                for (int v = 0; v < size; v++) {
                    Part p;
                    if (panel < 2) {
                        // Vertical slices through the centre: along x (z = 0), along z through the lift.
                        int d = SeekersCamp.CENTRE - 32 + v;
                        p = panel == 0 ? part(cx - 32 + u, d, cz) : part(cx + SeekersCamp.LIFT_X, d, cz - 32 + u);
                    } else {
                        int f = SeekersCamp.FLOORS[panel - 2];
                        int x = cx - 32 + u;
                        int z = cz - 32 + v;
                        p = part(x, SeekersCamp.CENTRE - f - 1, z);
                        if (p == null || p == Part.AIR) {
                            Part floor = part(x, SeekersCamp.CENTRE - f, z);
                            p = floor == null ? null : floor == Part.AIR ? Part.AIR : Part.FLOOR;
                        }
                    }
                    int rgb = colour(p);
                    for (int i = 0; i < scale; i++) {
                        for (int j = 0; j < scale; j++) {
                            img.setRGB(panel * size * scale + u * scale + i, v * scale + j, rgb);
                        }
                    }
                }
            }
        }
        File docs = new File(System.getProperty("abysse.docs"));
        docs.mkdirs();
        ImageIO.write(img, "png", new File(docs, "couche2_camp.png"));
    }

    private static int colour(Part p) {
        if (p == null) {
            return 0x1c2030;
        }
        return switch (p) {
            case AIR -> 0x50586a;
            case MOSS, MOSS_CARPET -> 0x4f7a2c;
            case AZALEA_LEAVES, FLOWERING_AZALEA -> 0x6a9a3a;
            case WALL -> 0x5a3d22;
            case WALL_LOG, POST, TRUNK, TRUNK_DARK -> 0x3b2a18;
            case FLOOR -> 0x9a7a4a;
            case STAIRS -> 0xc8a060;
            case BRASS, BRASS_BLOCK -> 0xd8a040;
            case GLASS -> 0xbfe0f0;
            case TINTED_GLASS -> 0x302838;
            case BUBBLES -> 0x3060d0;
            case SOUL_SAND -> 0x4a3828;
            case BRICKS -> 0x9a4a3a;
            case CHAIN, IRON_BARS, LIGHTNING_ROD -> 0x9090a0;
            case BED_HEAD, BED_FOOT -> 0xb03030;
            case WHITE_BED_HEAD, WHITE_BED_FOOT -> 0xf0f0f0;
            case FENCE -> 0x6a5030;
            case HANGING_ROOTS, CAVE_VINES, CAVE_VINES_LIT -> 0x8a6a40;
            case LANTERN, HANGING_LANTERN, CAMPFIRE, END_ROD -> 0xffe080;
            default -> 0xe060e0;
        };
    }

    /** The camp is a camp for the rules (spawn point, no creature spawn) on every bed, place of work and landing. */
    @Test
    void theWholeCampIsSafe() {
        AbyssRoutes routes = new AbyssShape(42L, new AbyssLocation(0, 0), 1.0).routes();
        java.util.List<int[]> places = new java.util.ArrayList<>(camp.beds());
        for (SeekersCamp.Spot spot : camp.spots()) {
            places.add(spot.work());
            places.add(spot.bed());
        }
        places.addAll(camp.landings());
        for (int[] p : places) {
            assertTrue(routes.inCamp(p[0], p[1], p[2]), "not in camp: " + p[0] + " " + p[1] + " " + p[2]);
        }
        assertTrue(!routes.inCamp(camp.centreX() + 60, SeekersCamp.CENTRE, camp.centreZ()), "camp reaches too far");
    }
}
