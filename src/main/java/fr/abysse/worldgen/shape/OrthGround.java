package fr.abysse.worldgen.shape;

import fr.abysse.worldgen.shape.HouseBuilder.Ground;
import fr.abysse.worldgen.shape.HouseBuilder.Sink;
import fr.abysse.worldgen.shape.OrthStreets.Column;
import fr.abysse.worldgen.shape.RingCity.Garden;
import fr.abysse.worldgen.shape.RingCity.Plan;
import fr.abysse.worldgen.shape.RingTerrain.District;
import fr.abysse.worldgen.shape.RingTerrain.Zone;
import java.util.ArrayList;
import java.util.List;

/**
 * The ground of Orth, column by column: paving of the streets (stone bricks, cobbles in the alleys, mud
 * in the South), the stairs where streets climb to the next terrace, retaining walls faced with stone
 * bricks and parapets along the drops, the avenue cut and filled to its slope, the square levelled, the
 * plots left between houses (forecourts by the streets, grass and bushes behind), gardens, little squares
 * and old ruins, and the trees of the town, the hills and the ledges.
 */
final class OrthGround {
    /** Rail openings: every RAIL_PITCH blocks along the rim, RAIL_GAP blocks wide. */
    static final int RAIL_PITCH = 45;
    static final int RAIL_GAP = 3;

    private OrthGround() {
    }

    static int paving(Column c) {
        if (c.district == District.SOUTH && c.cls != OrthStreets.RING && c.cls != OrthStreets.GATE) {
            return 3;
        }
        return switch (c.cls) {
            case OrthStreets.ALLEY -> 1;
            case OrthStreets.PLAZA, OrthStreets.CIVIC -> 2;
            default -> 0;
        };
    }

    /** Whether the rail along the rim is open at this column (a way down to the stilt houses). */
    static boolean railOpening(RingCity city, Column c) {
        double s = (c.angle + Math.PI) * city.rim;
        return Math.floorMod((int) Math.floor(s), RAIL_PITCH) < RAIL_GAP;
    }

    static void ground(RingCity city, Plan plan, Column[] cols, boolean[] occupied, int rx, int rz, int n, int margin) {
        RingTerrain ring = city.ring;
        for (int lz = margin - 1; lz < n - margin + 1; lz++) {
            for (int lx = margin - 1; lx < n - margin + 1; lx++) {
                int x = rx + lx;
                int z = rz + lz;
                Column c = cols[lz * n + lx];
                if (c.cls == OrthStreets.OUT || c.cls == OrthStreets.EDGE || c.cls == OrthStreets.WALL) {
                    continue;
                }
                int g = c.ground;
                int nat = c.k >= 0 ? ring.terraceFloor(c.k) : g;
                // Faces of the step down to the terrace below, in stone bricks.
                if (c.k > 0 && c.depth < 1.5 && c.cls != OrthStreets.RAMP && c.cls != OrthStreets.CIVIC
                        && c.cls != OrthStreets.AVENUE && c.cls != OrthStreets.KERB) {
                    for (int y = ring.terraceFloor(c.k - 1) + 1; y < nat; y++) {
                        plan.put(x, y, z, OrthPart.WALL);
                    }
                }
                switch (c.cls) {
                    case OrthStreets.RAMP -> ramp(city, plan, c, x, z, nat);
                    case OrthStreets.CIVIC -> civic(plan, c, x, z, nat);
                    case OrthStreets.AVENUE, OrthStreets.KERB -> {
                        avenue(city, plan, c, x, z, nat);
                        cutFace(plan, cols, n, lx, lz, c, x, z);
                    }
                    case OrthStreets.RAIL -> {
                        plan.put(x, g, z, OrthPart.PAVING.code(0, 0));
                        if (!railOpening(city, c)) {
                            plan.put(x, g + 1, z, OrthPart.PARAPET);
                            if ((city.hash(x, z, 3) & 15) == 0) {
                                plan.put(x, g + 2, z, OrthPart.LANTERN);
                            }
                        }
                    }
                    case OrthStreets.ARC, OrthStreets.RING, OrthStreets.GATE, OrthStreets.PLAZA -> {
                        plan.put(x, g, z, OrthPart.PAVING.code(paving(c), 0));
                        if (c.cls != OrthStreets.PLAZA && c.k > 0 && c.depth < 1.0) {
                            parapet(city, plan, cols, occupied, n, lx, lz, c, x, z);
                        }
                    }
                    case OrthStreets.RADIAL, OrthStreets.ALLEY -> {
                        for (int y = nat + 1; y < g; y++) {
                            plan.put(x, y, z, OrthPart.WALL);
                        }
                        if (c.stair >= 0) {
                            plan.put(x, g, z, c.district == District.SOUTH ? OrthPart.STAIR.code(1, c.stair) : OrthPart.STAIR.code(0, c.stair));
                        } else {
                            plan.put(x, g, z, OrthPart.PAVING.code(paving(c), 0));
                        }
                        if (c.k > 0 && c.depth < 1.0 && c.stair < 0) {
                            parapet(city, plan, cols, occupied, n, lx, lz, c, x, z);
                        }
                    }
                    case OrthStreets.CELL -> {
                        if (occupied[lz * n + lx] || city.gardenAt(x, z) != null) {
                            break;
                        }
                        leftover(city, plan, cols, n, lx, lz, c, x, z);
                    }
                    default -> {
                    }
                }
                rampRail(city, plan, cols, n, lx, lz, c, x, z);
                cutRail(city, plan, cols, occupied, n, lx, lz, c, x, z);
            }
        }
    }

    /** A parapet along a drop to the terrace below, unless a house stands against it. */
    private static void parapet(RingCity city, Plan plan, Column[] cols, boolean[] occupied, int n, int lx, int lz, Column c, int x, int z) {
        int in = RingTerrain.cardinal(c.angle + Math.PI);
        int ix = lx + RingTerrain.dx(in);
        int iz = lz + RingTerrain.dz(in);
        if (ix < 0 || iz < 0 || ix >= n || iz >= n) {
            return;
        }
        Column below = cols[iz * n + ix];
        if (occupied[iz * n + ix] || below.ground >= c.ground - 1 || below.cls == OrthStreets.RADIAL || below.cls == OrthStreets.ALLEY) {
            return;
        }
        plan.put(x, c.ground + 1, z, c.district == District.SOUTH ? OrthPart.DARK_PARAPET.code() : OrthPart.PARAPET.code());
        if ((city.hash(x, z, 5) % 11) == 0) {
            plan.put(x, c.ground + 2, z, c.district == District.SOUTH ? OrthPart.SOUL_LANTERN.code() : OrthPart.LANTERN.code());
        }
    }

    /** Stone brick faces of the cut where the avenue runs below the terraces beside it. */
    private static void cutFace(Plan plan, Column[] cols, int n, int lx, int lz, Column c, int x, int z) {
        for (int dir = 0; dir < 4; dir++) {
            int ax = lx + RingTerrain.dx(dir);
            int az = lz + RingTerrain.dz(dir);
            if (ax < 0 || az < 0 || ax >= n || az >= n) {
                continue;
            }
            Column o = cols[az * n + ax];
            if (o.cls == OrthStreets.AVENUE || o.cls == OrthStreets.KERB || o.cls == OrthStreets.OUT || o.ground <= c.ground + 1) {
                continue;
            }
            for (int y = c.ground + 1; y < o.ground; y++) {
                plan.put(x + RingTerrain.dx(dir), y, z + RingTerrain.dz(dir), OrthPart.WALL);
            }
        }
    }

    /** A parapet along the edge of the cut of the avenue, where nothing is built (not on the bridges). */
    private static void cutRail(RingCity city, Plan plan, Column[] cols, boolean[] occupied, int n, int lx, int lz, Column c, int x, int z) {
        if (c.cls == OrthStreets.AVENUE || c.cls == OrthStreets.KERB || c.cls == OrthStreets.OUT || c.cls == OrthStreets.EDGE
                || c.cls == OrthStreets.WALL || c.cls == OrthStreets.RAMP || occupied[lz * n + lx] || c.stair >= 0) {
            return;
        }
        for (int dir = 0; dir < 4; dir++) {
            int ax = lx + RingTerrain.dx(dir);
            int az = lz + RingTerrain.dz(dir);
            if (ax < 0 || az < 0 || ax >= n || az >= n) {
                continue;
            }
            Column o = cols[az * n + ax];
            if ((o.cls == OrthStreets.AVENUE || o.cls == OrthStreets.KERB) && o.ground < c.ground - 1 && !city.streets.bridge(o)) {
                plan.put(x, c.ground + 1, z, OrthPart.PARAPET);
                return;
            }
        }
    }

    /** A parapet round the trench down to a trailhead, open at its upper end. */
    private static void rampRail(RingCity city, Plan plan, Column[] cols, int n, int lx, int lz, Column c, int x, int z) {
        if (c.cls == OrthStreets.RAMP || c.cls == OrthStreets.OUT || c.cls == OrthStreets.EDGE) {
            return;
        }
        int g = c.cls == OrthStreets.CIVIC ? RingTerrain.RIM_TOP : c.ground;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                int ax = lx + dx;
                int az = lz + dz;
                if (ax < 0 || az < 0 || ax >= n || az >= n) {
                    continue;
                }
                Column o = cols[az * n + ax];
                if (o.cls == OrthStreets.RAMP && o.ground < g - 1) {
                    plan.put(x, g + 1, z, OrthPart.PARAPET);
                    return;
                }
            }
        }
    }

    private static void ramp(RingCity city, Plan plan, Column c, int x, int z, int nat) {
        // In the square the trench is cut down from the levelled floor.
        if (OrthStreets.civicFrame(c.a, c.b)) {
            int g = Math.min(c.ground, RingTerrain.RIM_TOP);
            if (c.ground > RingTerrain.RIM_TOP) {
                plan.put(x, g, z, OrthPart.PAVING.code(2, 0));
            }
            for (int y = g + 1; y <= nat; y++) {
                plan.put(x, y, z, OrthPart.AIR);
            }
        }
    }

    private static void civic(Plan plan, Column c, int x, int z, int nat) {
        int g = RingTerrain.RIM_TOP;
        boolean avenue = Math.abs(c.a) <= RingTerrain.AVENUE_HALF + 1;
        boolean edge = !OrthStreets.civicFrame(c.a - 1, c.b) || !OrthStreets.civicFrame(c.a + 1, c.b)
                || !OrthStreets.civicFrame(c.a, c.b + 1) && !avenue;
        if (edge && nat > g) {
            // The retaining wall round the levelled square, its top at the ground behind.
            for (int y = g + 1; y <= nat; y++) {
                plan.put(x, y, z, OrthPart.WALL);
            }
            plan.put(x, nat + 1, z, OrthPart.PARAPET);
            plan.put(x, g, z, OrthPart.PAVING.code(2, 0));
            return;
        }
        plan.put(x, g, z, OrthPart.PAVING.code(2, 0));
        for (int y = g + 1; y <= nat; y++) {
            plan.put(x, y, z, OrthPart.AIR);
        }
    }

    private static void avenue(RingCity city, Plan plan, Column c, int x, int z, int nat) {
        int g = c.ground;
        for (int y = nat + 1; y < g; y++) {
            plan.put(x, y, z, OrthPart.WALL);
        }
        for (int y = g + 1; y <= nat; y++) {
            plan.put(x, y, z, OrthPart.AIR);
        }
        if (c.stair >= 0) {
            plan.put(x, g, z, OrthPart.STAIR.code(0, c.stair));
        } else {
            plan.put(x, g, z, c.cls == OrthStreets.KERB ? OrthPart.POLISHED.code() : OrthPart.PAVING.code(c.a == 0 ? 2 : 0, 0));
            if (c.slab) {
                plan.put(x, g + 1, z, OrthPart.SLAB);
            }
        }
        if (city.streets.bridge(c)) {
            // The arc street crosses the cut on a stone bridge.
            plan.put(x, nat, z, OrthPart.PAVING.code(paving(c), 0));
            plan.put(x, nat - 1, z, OrthPart.STAIR_TOP.code(0, RingTerrain.cardinal(c.angle)));
            int width = city.streets.arcWidth(c.k, c.district);
            if (c.depth < 1.0 || c.depth >= width - 1.0) {
                plan.put(x, nat + 1, z, OrthPart.PARAPET);
            }
            if (c.cls == OrthStreets.KERB || c.depth < 1.0 || c.depth >= width - 1.0) {
                return;
            }
        }
        if (c.cls != OrthStreets.KERB) {
            return;
        }
        int top = g + (c.slab ? 1 : 0);
        if (g >= nat + 2) {
            plan.put(x, top + 1, z, OrthPart.PARAPET);
        }
        if (c.b % 12 == 0 && c.stair < 0 && !c.slab) {
            for (int y = g + 1; y <= g + 3; y++) {
                plan.put(x, y, z, OrthPart.FENCE.code(1, 0));
            }
            plan.put(x, g + 4, z, OrthPart.LANTERN);
        }
    }

    /** Plots left between houses: paved by the streets, green elsewhere (mud and gravel in the South). */
    private static void leftover(RingCity city, Plan plan, Column[] cols, int n, int lx, int lz, Column c, int x, int z) {
        int g = c.ground;
        int street = -1;
        for (int dir = 0; dir < 4; dir++) {
            int ax = lx + RingTerrain.dx(dir);
            int az = lz + RingTerrain.dz(dir);
            if (ax < 0 || az < 0 || ax >= n || az >= n) {
                continue;
            }
            Column o = cols[az * n + ax];
            if (o.street() && o.ground == g) {
                street = paving(o);
            }
        }
        long h = city.hash(x, z, 11);
        if (street >= 0) {
            plan.put(x, g, z, OrthPart.PAVING.code(street, 0));
            if ((h & 63) == 0 && c.district != District.SOUTH) {
                plan.put(x, g + 1, z, OrthPart.FLOWER_POT.code((int) (h >>> 8) & 3, 0));
            } else if ((h & 31) == 1) {
                plan.put(x, g + 1, z, OrthPart.BARREL);
            }
            return;
        }
        if (c.district == District.SOUTH) {
            int v = (int) (h >>> 4) % 4;
            plan.put(x, g, z, OrthPart.SOIL.code(v == 2 ? 1 : v, 0));
            if ((h & 15) == 0) {
                plan.put(x, g + 1, z, (h & 16) == 0 ? OrthPart.BARREL.code() : OrthPart.COMPOSTER.code());
            } else if ((h & 15) == 1) {
                plan.put(x, g + 1, z, OrthPart.PLANT.code(0, 0));
            }
            return;
        }
        plan.put(x, g, z, OrthPart.GRASS);
        int roll = (int) (h & 15);
        if (roll < 3) {
            plan.put(x, g + 1, z, OrthPart.PLANT.code(roll == 0 ? 2 : 0, 0));
        } else if (roll == 3) {
            plan.put(x, g + 1, z, OrthPart.FLOWER.code((int) (h >>> 6) & 3, 0));
        }
    }

    // ------------------------------------------------------------------ gardens

    static void garden(RingCity city, Garden garden, Sink sink, Ground ground) {
        int g = garden.ground();
        long h = garden.seed();
        int cx = (garden.x0() + garden.x1()) / 2;
        int cz = (garden.z0() + garden.z1()) / 2;
        for (int x = garden.x0(); x <= garden.x1(); x++) {
            for (int z = garden.z0(); z <= garden.z1(); z++) {
                boolean edge = x == garden.x0() || x == garden.x1() || z == garden.z0() || z == garden.z1();
                long c = HouseBuilder.mix(h + x * 31L + z * 1009L);
                switch (garden.kind()) {
                    case 1 -> {
                        // A little square: paving, a well, benches, a lamp.
                        sink.put(x, g, z, OrthPart.PAVING.code(2, 0));
                        int d = Math.max(Math.abs(x - cx), Math.abs(z - cz));
                        if (d == 1) {
                            sink.put(x, g + 1, z, OrthPart.WALL.code());
                        } else if (d == 0) {
                            sink.put(x, g, z, OrthPart.WATER.code());
                            sink.put(x, g + 1, z, OrthPart.WATER.code());
                        }
                    }
                    case 2 -> {
                        // Old ruins in a garden: broken walls of mossy cobbles, an arch, ivy and moss.
                        sink.put(x, g, z, (c & 3) == 0 ? OrthPart.MOSS.code() : OrthPart.GRASS.code());
                        if (edge && x != cx && z != cz) {
                            int height = 1 + (int) (c >>> 4 & 3);
                            for (int y = g + 1; y <= g + height; y++) {
                                sink.put(x, y, z, (c >>> 8 & 1) == 0 ? OrthPart.MOSSY_COBBLE.code() : OrthPart.WALL.code());
                            }
                        } else if (!edge && (c & 7) == 1) {
                            sink.put(x, g + 1, z, OrthPart.MOSS_CARPET.code());
                        } else if (!edge && (c & 7) == 2) {
                            sink.put(x, g + 1, z, OrthPart.PLANT.code(1, 0));
                        }
                    }
                    default -> {
                        // A garden: grass, flower beds, a hedge with gaps, a bench.
                        sink.put(x, g, z, OrthPart.GRASS.code());
                        if (edge && (c & 7) != 0 && x != cx && z != cz) {
                            sink.put(x, g + 1, z, OrthPart.LEAVES.code(2, 0));
                        } else if (!edge && (c & 3) == 0) {
                            sink.put(x, g + 1, z, OrthPart.FLOWER.code((int) (c >>> 5) & 3, 0));
                        } else if (!edge && (c & 7) == 1) {
                            sink.put(x, g + 1, z, OrthPart.PLANT.code(3, 0));
                        }
                    }
                }
            }
        }
        if (garden.kind() == 1) {
            int lx = garden.x0() + 1;
            int lz = garden.z0() + 1;
            for (int y = g + 1; y <= g + 3; y++) {
                sink.put(lx, y, lz, OrthPart.FENCE.code(1, 0));
            }
            sink.put(lx, g + 4, lz, OrthPart.LANTERN.code());
            sink.put(garden.x1() - 1, g + 1, cz, OrthPart.WOOD_STAIR.code(1, 1));
            sink.put(cx, g + 1, garden.z1() - 1, OrthPart.WOOD_STAIR.code(1, 2));
        } else if (garden.kind() == 2 && garden.x1() - garden.x0() >= 4) {
            // An arch over the middle of the north side.
            for (int y = g + 1; y <= g + 4; y++) {
                sink.put(cx - 1, y, garden.z0(), OrthPart.MOSSY_COBBLE.code());
                sink.put(cx + 1, y, garden.z0(), OrthPart.MOSSY_COBBLE.code());
            }
            sink.put(cx, g + 4, garden.z0(), OrthPart.STAIR_TOP.code(0, 2));
            sink.put(cx, g + 5, garden.z0(), OrthPart.MOSSY_COBBLE.code());
            for (int y = g + 2; y <= g + 4; y++) {
                sink.put(cx - 1, y, garden.z0() + 1, OrthPart.VINE.code(0, 0));
            }
        }
    }

    // ------------------------------------------------------------------ trees

    /** A tree to draw: trunk foot (ground block), trunk height, kind (0 oak, 1 birch, 2 dark oak, 3 azalea). */
    private record Tree(int x, int z, int ground, int height, int kind) {
    }

    static void trees(RingCity city, Plan plan, Column[] cols, boolean[] occupied, int rx, int rz, int n) {
        RingTerrain ring = city.ring;
        List<Tree> trees = new ArrayList<>();
        int[] tops = new int[n * n];
        java.util.Arrays.fill(tops, Integer.MIN_VALUE);
        for (int lz = 1; lz < n - 1; lz++) {
            for (int lx = 1; lx < n - 1; lx++) {
                int x = rx + lx;
                int z = rz + lz;
                Column c = cols[lz * n + lx];
                long h = city.hash(x, z, 23);
                double roll = HouseBuilder.unit(h);
                int kind = (int) (h >>> 3 & 3);
                if (c.cls == OrthStreets.CELL) {
                    if (occupied[lz * n + lx]) {
                        continue;
                    }
                    Garden garden = city.gardenAt(x, z);
                    if (garden != null) {
                        int gx = (garden.x0() + garden.x1()) / 2;
                        int gz = (garden.z0() + garden.z1()) / 2;
                        if (garden.kind() != 1 && x == gx && z == gz) {
                            trees.add(new Tree(x, z, c.ground, 4 + (int) (h >>> 9 & 1), garden.kind() == 2 ? 2 : kind));
                        }
                        continue;
                    }
                    double share = c.district == District.SOUTH ? 0.006 : 0.03;
                    if (roll < share && clear(occupied, n, lx, lz, 1)) {
                        trees.add(new Tree(x, z, c.ground, 4 + (int) (h >>> 9 & 1), kind));
                    }
                } else if (c.cls == OrthStreets.KERB && c.b % 12 == 6 && c.stair < 0 && !c.slab) {
                    trees.add(new Tree(x, z, c.ground, 4, 3));
                } else if (c.cls == OrthStreets.OUT && c.r > ring.foot(c.angle)) {
                    Tree t = wild(city, ring, x, z, h, kind);
                    if (t != null) {
                        trees.add(t);
                    }
                }
            }
        }
        for (Tree t : trees) {
            int trunk = t.kind() == 1 ? 1 : t.kind() == 2 ? 3 : 0;
            if (t.kind() != 3) {
                plan.put(t.x(), t.ground(), t.z(), OrthPart.DIRT);
            }
            for (int y = t.ground() + 1; y <= t.ground() + t.height(); y++) {
                plan.put(t.x(), y, t.z(), OrthPart.TRUNK.code(trunk, 0));
            }
        }
        for (Tree t : trees) {
            int leaves = t.kind() == 1 ? 1 : t.kind() == 3 ? 3 : 0;
            int crown = t.ground() + t.height();
            int radius = t.kind() == 3 ? 1 : 2;
            for (int y = crown - 1; y <= crown + 2; y++) {
                int r = y == crown + 2 ? 1 : y == crown - 1 ? radius : radius;
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        if (Math.abs(dx) == r && Math.abs(dz) == r && (r > 1 || y == crown + 2)) {
                            continue;
                        }
                        int x = t.x() + dx;
                        int z = t.z() + dz;
                        if (plan.code(x, y, z) != 0 || city.built(x, z)) {
                            continue;
                        }
                        plan.put(x, y, z, OrthPart.LEAVES.code(leaves, 0));
                    }
                }
            }
        }
    }

    private static boolean clear(boolean[] occupied, int n, int lx, int lz, int d) {
        for (int dz = -d; dz <= d; dz++) {
            for (int dx = -d; dx <= d; dx++) {
                int ax = lx + dx;
                int az = lz + dz;
                if (ax >= 0 && az >= 0 && ax < n && az < n && occupied[az * n + ax]) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Woods of the hills and trees on the grassy ledges of the mountain. */
    private static Tree wild(RingCity city, RingTerrain ring, int x, int z, long h, int kind) {
        double roll = HouseBuilder.unit(h);
        if (roll > 0.05) {
            return null;
        }
        Zone zone = ring.zone(x, z);
        if (zone != Zone.HILLS && zone != Zone.MOUNTAIN) {
            return null;
        }
        if (ring.onRoad(x, z, RingTerrain.ROAD_HALF + 2) || city.quay(x, z)) {
            return null;
        }
        int top = ring.top(x, z, (a, b) -> 40);
        if (top <= RingTerrain.SEA + 1) {
            return null;
        }
        // On the mountain a tree may stand on a slope of one block in one (its grassy ledges).
        int steep = zone == Zone.MOUNTAIN ? 2 : 1;
        for (int[] d : new int[][] {{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) {
            if (Math.abs(ring.top(x + d[0], z + d[1], (a, b) -> 40) - top) > steep) {
                return null;
            }
        }
        double density;
        if (zone == Zone.MOUNTAIN) {
            if (top > 175) {
                return null;
            }
            density = 0.012;
        } else {
            double wood = ring.woods(x, z);
            density = wood > 0.15 ? 0.05 : wood > -0.1 ? 0.012 : 0.002;
        }
        if (roll >= density) {
            return null;
        }
        return new Tree(x, z, top, 4 + (int) (h >>> 10 & 1) + (zone == Zone.HILLS && kind == 2 ? 1 : 0), kind == 3 ? 0 : kind);
    }
}
