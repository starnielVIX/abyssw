package fr.abysse.worldgen.shape;

import java.util.ArrayList;
import java.util.List;

/**
 * The buildings of Orth, drawn into the plan of {@link RingCity} in the frame of their lot: {@code i}
 * across the front (to the right of someone looking at the building), {@code j} from the front
 * (row 0: the eaves over the street) to the back, {@code k} up from the floor ({@code k = 0} is the
 * ground row). Every building is a function of its lot and of a hash, nothing else.
 */
final class OrthBuildings {
    /** Directions of a lot, turned into world directions by {@link Lot#dir}. */
    static final int FRONT = 0;
    static final int RIGHT = 1;
    static final int BACK = 2;
    static final int LEFT = 3;

    static final int[] DX = {0, 1, 0, -1};
    static final int[] DZ = {-1, 0, 1, 0};

    enum Kind {
        GUILD(17, 19, "guild_master"),
        MARKET(21, 15, "appraiser"),
        MUSEUM(17, 15, "curator"),
        FORGE(11, 11, "smith"),
        INN(11, 13, "innkeeper"),
        ORPHANAGE(23, 13, "matron"),
        HOUSE(7, 7, null),
        MILL(11, 11, "miller"),
        HARBOUR(9, 9, "harbour_master"),
        // The quarters of the ring (decorative: no trade, no quest, no loot).
        TOWNHOUSE(9, 9, null),
        FARMHOUSE(9, 7, null),
        BARN(11, 9, null),
        FIELD(13, 11, null),
        WINDMILL(11, 11, null),
        SAILOR(7, 7, null),
        WAREHOUSE(13, 9, null),
        NARROW(7, 9, null),
        TOWER(7, 7, null),
        SHACK(7, 7, null),
        WORKSHOP(7, 7, null),
        LAUNDRY(7, 5, null),
        /** A house clinging to the wall of the hole, storeys going down from the rim, balconies over the void. */
        CLINGING(7, 9, null),
        // On the summits of the mountain.
        WATCHTOWER(7, 7, null),
        LIGHTHOUSE(9, 9, null);

        final int width;
        final int depth;
        /** Citizen working there, if any. */
        final String role;

        Kind(int width, int depth, String role) {
            this.width = width;
            this.depth = depth;
            this.role = role;
        }
    }

    /** Where the plan is drawn. */
    interface Canvas {
        void put(int x, int y, int z, int code);
    }

    private enum Style { PLASTER, STONE, COBBLE, WOOD, MOSSY }

    /** A building's place: a rectangle of columns facing a street, with its floor at {@link #y}. */
    static final class Lot {
        final Kind kind;
        final int width;
        final int depth;
        final int facing;
        final int y;
        final long hash;
        private final int x0;
        private final int z0;
        private final int iDir;
        private final int back;
        final int minX;
        final int maxX;
        final int minZ;
        final int maxZ;
        /** Feet of the citizen at work and at rest (world x, y, z), or null. */
        int[] work;
        int[] home;
        /** Item frames of the museum: {x, y, z, facing (0 north, 1 east, 2 south, 3 west, 4 up)}. */
        final List<int[]> frames = new ArrayList<>();
        /** Hubs of windmill sails: {x, y, z, facing}. */
        final List<int[]> sails = new ArrayList<>();
        /** Heights (k) where a tower opens for a bridge, set by {@link #draw}. */
        int bridge = -1;
        /** Storeys of a house clinging to the wall. */
        int storeys = 1;
        /** Whether the balconies of a clinging house stay open at their ends (a walkway goes on from them). */
        boolean openSides;

        Lot(Kind kind, int cx, int cz, int y, int width, int depth, int facing, long hash) {
            this.kind = kind;
            this.width = width;
            this.depth = depth;
            this.facing = facing;
            this.y = y;
            this.hash = hash;
            this.iDir = (facing + 3) & 3;
            this.back = (facing + 2) & 3;
            this.x0 = cx - (width - 1) / 2 * DX[iDir] - (depth - 1) / 2 * DX[back];
            this.z0 = cz - (width - 1) / 2 * DZ[iDir] - (depth - 1) / 2 * DZ[back];
            int xa = x(0, 0);
            int xb = x(width - 1, depth - 1);
            int za = z(0, 0);
            int zb = z(width - 1, depth - 1);
            this.minX = Math.min(xa, xb);
            this.maxX = Math.max(xa, xb);
            this.minZ = Math.min(za, zb);
            this.maxZ = Math.max(za, zb);
        }

        int x(int i, int j) {
            return x0 + i * DX[iDir] + j * DX[back];
        }

        int z(int i, int j) {
            return z0 + i * DZ[iDir] + j * DZ[back];
        }

        /** World direction of a direction of the lot. */
        int dir(int local) {
            return (facing - local + 4) & 3;
        }

        boolean contains(int x, int z) {
            return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
        }

        boolean overlaps(int x0, int z0, int x1, int z1) {
            return minX <= x1 && maxX >= x0 && minZ <= z1 && maxZ >= z0;
        }

        int[] at(int i, int j, int k) {
            return new int[] {x(i, j), y + k, z(i, j)};
        }

        /** A lot inside this one, from (i0, j0), with the same facing. */
        Lot sub(Kind kind, int i0, int j0, int w, int d) {
            return new Lot(kind, x(i0 + (w - 1) / 2, j0 + (d - 1) / 2), z(i0 + (w - 1) / 2, j0 + (d - 1) / 2), y, w, d, facing, hash);
        }

        void set(Canvas c, int i, int j, int k, OrthPart part, int variant, int local) {
            c.put(x(i, j), y + k, z(i, j), part.code(variant, dir(local)));
        }

        void set(Canvas c, int i, int j, int k, OrthPart part) {
            set(c, i, j, k, part, 0, FRONT);
        }

        /** Log lying along the i axis (alongI) or the j axis of the lot. */
        void beam(Canvas c, int i, int j, int k, boolean alongI) {
            int d = alongI ? iDir : back;
            set(c, i, j, k, OrthPart.LOG, (d & 1) == 1 ? 1 : 2, FRONT);
        }

        /** Variant 0..3 drawn from the hash. */
        int pick(int salt) {
            return (int) (mix(hash + salt * 0x9E3779B97F4A7C15L) >>> 61) & 3;
        }
    }

    private OrthBuildings() {
    }

    static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    static void draw(Canvas c, Lot lot) {
        switch (lot.kind) {
            case GUILD -> guild(c, lot);
            case MARKET -> market(c, lot);
            case MUSEUM -> museum(c, lot);
            case FORGE -> forge(c, lot);
            case INN -> inn(c, lot);
            case ORPHANAGE -> orphanage(c, lot);
            case HOUSE -> home(c, lot);
            case MILL, WINDMILL -> mill(c, lot);
            case HARBOUR -> harbour(c, lot);
            case TOWNHOUSE -> townhouse(c, lot);
            case FARMHOUSE -> farmhouse(c, lot);
            case BARN -> barn(c, lot);
            case FIELD -> field(c, lot);
            case SAILOR -> sailor(c, lot);
            case WAREHOUSE -> warehouse(c, lot);
            case NARROW -> narrow(c, lot);
            case TOWER -> tower(c, lot);
            case SHACK -> shack(c, lot);
            case WORKSHOP -> workshop(c, lot);
            case LAUNDRY -> laundry(c, lot);
            case WATCHTOWER -> watchtower(c, lot);
            case LIGHTHOUSE -> lighthouse(c, lot);
            case CLINGING -> clinging(c, lot);
        }
    }

    /** The wall material of a style. */
    private static OrthPart wallOf(Style style) {
        return switch (style) {
            case STONE -> OrthPart.WALL;
            case COBBLE -> OrthPart.COBBLE;
            case PLASTER -> OrthPart.PLASTER;
            case WOOD -> OrthPart.PLANKS;
            case MOSSY -> OrthPart.MOSSY_COBBLE;
        };
    }

    // ------------------------------------------------------------------------------- shell

    /**
     * Walls on the ring {@code i in [1, W-2], j in [1, D-2]}, {@code storeys} storeys of four
     * blocks, a gable roof over the whole lot with its ridge along {@code i}, a door in the middle
     * of the front, windows, floors, a ladder up the back left corner and a lantern per storey.
     */
    private static void shell(Canvas c, Lot lot, int storeys, Style style, int plaster, int roof) {
        int w = lot.width;
        int d = lot.depth;
        int h = 4 * storeys;
        int door = w / 2;
        for (int i = 1; i <= w - 2; i++) {
            for (int j = 1; j <= d - 2; j++) {
                boolean ringI = i == 1 || i == w - 2;
                boolean ringJ = j == 1 || j == d - 2;
                boolean ring = ringI || ringJ;
                boolean corner = ringI && ringJ;
                lot.set(c, i, j, 0, ring ? (style == Style.STONE ? OrthPart.WALL : style == Style.MOSSY ? OrthPart.MOSSY_COBBLE : OrthPart.COBBLE)
                        : style == Style.STONE ? OrthPart.POLISHED : OrthPart.FLOOR);
                for (int k = 1; k <= h; k++) {
                    if (!ring) {
                        if (k % 4 == 0) {
                            lot.set(c, i, j, k, OrthPart.FLOOR);
                        }
                        continue;
                    }
                    if (corner) {
                        lot.set(c, i, j, k, style == Style.STONE ? OrthPart.CHISELED : OrthPart.LOG);
                    } else if (k % 4 == 0) {
                        if (style == Style.STONE) {
                            lot.set(c, i, j, k, OrthPart.POLISHED);
                        } else {
                            lot.beam(c, i, j, k, ringJ);
                        }
                    } else {
                        boolean window = k % 4 == 2 && (ringJ ? i % 2 == 0 && i != door : j % 2 == 0);
                        if (window) {
                            lot.set(c, i, j, k, OrthPart.WINDOW);
                        } else {
                            lot.set(c, i, j, k, wallOf(style), plaster, FRONT);
                        }
                    }
                }
            }
        }
        // Door, a lantern under the eaves.
        lot.set(c, door, 1, 1, OrthPart.DOOR_LOWER, 0, BACK);
        lot.set(c, door, 1, 2, OrthPart.DOOR_UPPER, 0, BACK);
        lot.set(c, door + 1, 0, h - 1, OrthPart.HANGING_LANTERN);
        // Ladder up the storeys, lanterns hanging in every room.
        for (int k = 1; k <= 4 * (storeys - 1); k++) {
            lot.set(c, 2, d - 3, k, OrthPart.LADDER, 0, FRONT);
        }
        for (int s = 0; s < storeys; s++) {
            lot.set(c, w / 2, d / 2, 4 * s + 3, OrthPart.HANGING_LANTERN);
        }
        // Gable roof.
        int mid = (d - 1) / 2;
        for (int j = 0; j < d; j++) {
            int rise = Math.min(j, d - 1 - j);
            int k = h + rise;
            for (int i = 0; i < w; i++) {
                if (d % 2 == 1 && j == mid) {
                    lot.set(c, i, j, k, OrthPart.ROOF_FULL, roof, FRONT);
                } else {
                    lot.set(c, i, j, k, OrthPart.ROOF_STAIR, roof, j < mid || d % 2 == 0 && j == mid ? BACK : FRONT);
                }
            }
            if (j >= 1 && j <= d - 2) {
                for (int kk = h + 1; kk < k; kk++) {
                    for (int i : new int[] {1, w - 2}) {
                        lot.set(c, i, j, kk, wallOf(style), plaster, FRONT);
                    }
                }
            }
        }
    }

    private static int ridge(Lot lot, int storeys) {
        return 4 * storeys + (lot.depth - 1) / 2;
    }

    private static void table(Canvas c, Lot lot, int i, int j, int k, int colour) {
        lot.set(c, i, j, k, OrthPart.FENCE);
        lot.set(c, i, j, k + 1, OrthPart.CARPET, colour, FRONT);
    }

    private static void bed(Canvas c, Lot lot, int i, int jFoot, int jHead, int k, int colour) {
        int towards = jHead > jFoot ? BACK : FRONT;
        lot.set(c, i, jFoot, k, OrthPart.BED_FOOT, colour, towards);
        lot.set(c, i, jHead, k, OrthPart.BED_HEAD, colour, towards);
    }

    private static void spots(Lot lot, int i, int j, int iHome, int jHome) {
        lot.work = lot.at(i, j, 1);
        lot.home = lot.at(iHome, jHome, 1);
    }

    // ------------------------------------------------------------------------------- buildings

    /** Plain home: bed, chest, workbench, stove, a table and a chair. */
    private static void home(Canvas c, Lot lot) {
        homeWith(c, lot, lot.width >= 9 || lot.pick(1) == 0 ? 2 : 1, Style.PLASTER, lot.pick(2), lot.pick(3));
    }

    /** A home of the given shell: bed upstairs, workbench, stove, table and chair, a barrel. */
    private static void homeWith(Canvas c, Lot lot, int storeys, Style style, int plaster, int roof) {
        int w = lot.width;
        int d = lot.depth;
        shell(c, lot, storeys, style, plaster, roof);
        int top = 4 * (storeys - 1) + 1;
        bed(c, lot, w - 3, d - 4, d - 3, top, lot.pick(4));
        lot.set(c, w - 3, 2, 1, OrthPart.BARREL);
        lot.set(c, 2, 2, 1, OrthPart.CRAFTING);
        lot.set(c, 2, 3, 1, OrthPart.FURNACE, 0, RIGHT);
        if (w / 2 != w - 3) {
            table(c, lot, w / 2, d - 3, 1, lot.pick(5));
            lot.set(c, w / 2, d - 4, 1, OrthPart.SEAT, 0, FRONT);
        }
        if (storeys >= 2) {
            lot.set(c, 3, 2, 5, OrthPart.BARREL);
            lot.set(c, w - 3, 2, 5, OrthPart.FLOWER_POT);
        }
        if (storeys >= 3) {
            lot.set(c, w - 3, 2, 9, OrthPart.BOOKSHELF);
            table(c, lot, w / 2, 3, 9, lot.pick(6));
        }
        // Window boxes of flowers under the front windows.
        for (int i = 2; i <= w - 3; i += 2) {
            if (i != w / 2 && lot.pick(7 + i) != 0) {
                lot.set(c, i, 0, 1, OrthPart.FLOWER_POT);
            }
        }
    }

    private static void banner(Canvas c, Lot lot, int i, int j, int k) {
        lot.set(c, i, j, k, OrthPart.BANNER, 0, FRONT);
    }

    /**
     * The divers' guild, the tallest building of the town: a hall with a tower in its middle rising
     * far above every roof, topped by a giant white whistle with a gold ring.
     */
    private static void guild(Canvas c, Lot lot) {
        int w = lot.width;
        int d = lot.depth;
        shell(c, lot, 2, Style.PLASTER, 2, 1);
        int t0 = w / 2 - 3;
        int t1 = w / 2 + 3;
        int j0 = d / 2 - 1;
        int j1 = d / 2 + 5;
        int top = 44;
        int ladderI = t0 + 1;
        int ladderJ = j1 - 1;
        for (int i = t0; i <= t1; i++) {
            for (int j = j0; j <= j1; j++) {
                boolean ring = i == t0 || i == t1 || j == j0 || j == j1;
                boolean corner = (i == t0 || i == t1) && (j == j0 || j == j1);
                for (int k = 1; k <= top; k++) {
                    if (ring) {
                        boolean window = !corner && k > 10 && k % 6 == 3 && (i == w / 2 || j == (j0 + j1) / 2);
                        lot.set(c, i, j, k, corner ? OrthPart.CHISELED : window ? OrthPart.WINDOW : OrthPart.WALL);
                    } else if (k == top) {
                        lot.set(c, i, j, k, i == ladderI && j == ladderJ ? OrthPart.AIR : OrthPart.POLISHED);
                    } else {
                        lot.set(c, i, j, k, k % 8 == 0 && !(i == ladderI && j == ladderJ) ? OrthPart.FLOOR : OrthPart.AIR);
                    }
                }
                if (ring) {
                    lot.set(c, i, j, top + 1, (i + j) % 2 == 0 ? OrthPart.WALL : OrthPart.AIR);
                }
            }
        }
        for (int k = 1; k < top; k++) {
            lot.set(c, ladderI, ladderJ, k, OrthPart.LADDER, 0, FRONT);
        }
        lot.set(c, ladderI, ladderJ, top, OrthPart.LADDER, 0, FRONT);
        // Doors from the hall into the tower.
        lot.set(c, w / 2, j0, 1, OrthPart.DOOR_LOWER, 0, BACK);
        lot.set(c, w / 2, j0, 2, OrthPart.DOOR_UPPER, 0, BACK);
        lot.set(c, w / 2, j0, 5, OrthPart.DOOR_LOWER, 0, BACK);
        lot.set(c, w / 2, j0, 6, OrthPart.DOOR_UPPER, 0, BACK);
        for (int k = 1; k <= 7; k++) {
            lot.set(c, w / 2, j0 + 1, k, k == 4 ? OrthPart.FLOOR : OrthPart.AIR);
        }
        lot.set(c, t1 - 1, j0 + 1, top + 1, OrthPart.BELL, 0, FRONT);
        // The giant whistle: a white tube, a gold ring, the slit of its mouth, a narrow mouthpiece and its loop.
        int ci = w / 2;
        int cj = (j0 + j1) / 2;
        for (int k = top + 1; k <= top + 9; k++) {
            for (int di = -1; di <= 1; di++) {
                for (int dj = -1; dj <= 1; dj++) {
                    boolean ring = di != 0 || dj != 0;
                    OrthPart part = k == top + 5 && ring ? OrthPart.GOLD : OrthPart.SMOOTH_QUARTZ;
                    lot.set(c, ci + di, cj + dj, k, part);
                }
            }
        }
        lot.set(c, ci, cj - 1, top + 7, OrthPart.AIR);
        lot.set(c, ci, cj, top + 7, OrthPart.AIR);
        lot.set(c, ci, cj, top + 10, OrthPart.GOLD);
        lot.set(c, ci, cj, top + 11, OrthPart.GOLD);
        lot.set(c, ci, cj, top + 12, OrthPart.CHAIN);
        lot.set(c, ci, cj, top + 13, OrthPart.IRON_BARS);
        // Counter, records behind it, benches for those who wait.
        for (int i = 4; i <= w - 5; i++) {
            lot.set(c, i, 5, 1, i == w / 2 ? OrthPart.LECTERN : OrthPart.TABLE, 0, FRONT);
        }
        for (int i = 3; i <= w - 3; i++) {
            if (i < t0 || i > t1) {
                lot.set(c, i, d - 3, 1, OrthPart.BOOKSHELF);
                lot.set(c, i, d - 3, 2, OrthPart.BOOKSHELF);
            }
        }
        for (int j = 6; j <= d - 4; j++) {
            lot.set(c, w - 3, j, 1, OrthPart.CHEST, 0, LEFT);
        }
        lot.set(c, 2, 4, 1, OrthPart.SEAT, 0, LEFT);
        lot.set(c, 2, 5, 1, OrthPart.SEAT, 0, LEFT);
        lot.set(c, 2, 6, 1, OrthPart.SEAT, 0, LEFT);
        // Upstairs: the map room.
        lot.set(c, 3, 4, 5, OrthPart.CARTOGRAPHY);
        table(c, lot, 5, 4, 5, 2);
        lot.set(c, 5, 3, 5, OrthPart.SEAT, 0, FRONT);
        lot.set(c, w - 4, 3, 5, OrthPart.BOOKSHELF);
        lot.set(c, w - 5, 3, 5, OrthPart.LECTERN, 0, FRONT);
        banner(c, lot, w / 2 - 3, 0, 3);
        banner(c, lot, w / 2 + 3, 0, 3);
        spots(lot, w / 2, 3, w / 2, 3);
    }

    /** The relic market: a big open hall under a glass roof, stalls under awnings of every colour. */
    private static void market(Canvas c, Lot lot) {
        int w = lot.width;
        int d = lot.depth;
        int h = 6;
        for (int i = 1; i <= w - 2; i++) {
            for (int j = 1; j <= d - 2; j++) {
                boolean side = i == 1 || i == w - 2;
                boolean end = j == 1 || j == d - 2;
                boolean post = end && (i - 1) % 4 == 0 || side && (j - 1) % 4 == 0 || end && i == w - 2;
                lot.set(c, i, j, 0, OrthPart.POLISHED);
                for (int k = 1; k < h; k++) {
                    lot.set(c, i, j, k, post ? OrthPart.LOG : OrthPart.AIR);
                }
                if (side || end) {
                    if (post) {
                        lot.set(c, i, j, h, OrthPart.LOG);
                    } else {
                        lot.beam(c, i, j, h, end);
                    }
                }
            }
        }
        // Glass roof, ridge along the hall.
        int mid = (d - 1) / 2;
        for (int j = 1; j <= d - 2; j++) {
            int k = h + 1 + Math.min(j - 1, d - 2 - j) / 2;
            for (int i = 1; i <= w - 2; i++) {
                lot.set(c, i, j, k, OrthPart.GLASS);
            }
            for (int kk = h + 1; kk < k; kk++) {
                lot.set(c, 1, j, kk, OrthPart.GLASS);
                lot.set(c, w - 2, j, kk, OrthPart.GLASS);
            }
        }
        for (int i = 1; i <= w - 2; i += 4) {
            lot.set(c, i, mid, h, OrthPart.LOG, 1, FRONT);
        }
        // Stalls along both long sides: a counter, goods, a striped awning.
        int n = 0;
        for (int i = 3; i + 2 <= w - 3; i += 4) {
            for (int j : new int[] {3, d - 4}) {
                int colour = (n + (int) (lot.hash & 3)) & 3;
                int awning = j == 3 ? 2 : d - 3;
                for (int di = 0; di < 3; di++) {
                    lot.set(c, i + di, j, 1, di == 1 ? OrthPart.BARREL : OrthPart.TABLE);
                    lot.set(c, i + di, j, 2, OrthPart.CARPET, (colour + di) & 3, FRONT);
                    lot.set(c, i + di, awning, 3, OrthPart.WOOL, (colour + di) & 3, FRONT);
                    lot.set(c, i + di, j, 3, OrthPart.WOOL, (colour + di + 1) & 3, FRONT);
                }
                n++;
            }
        }
        // The appraiser's counter in the middle.
        for (int i = w / 2 - 2; i <= w / 2 + 2; i++) {
            lot.set(c, i, mid, 1, i == w / 2 ? OrthPart.LECTERN : OrthPart.TABLE, 0, FRONT);
        }
        lot.set(c, w / 2 - 3, mid, 1, OrthPart.CARTOGRAPHY);
        lot.set(c, w / 2 + 3, mid, 1, OrthPart.BARREL);
        for (int i = 3; i <= w - 4; i += 4) {
            lot.set(c, i, mid, h - 1, OrthPart.HANGING_LANTERN);
        }
        banner(c, lot, 2, 0, 3);
        banner(c, lot, w - 3, 0, 3);
        spots(lot, w / 2, mid + 1, w / 2, mid + 1);
    }

    /** The museum: a stone hall behind a portico of white columns, under a copper dome; relics in glass cases. */
    private static void museum(Canvas c, Lot lot) {
        int w = lot.width;
        int d = lot.depth;
        shell(c, lot, 2, Style.STONE, 0, 1);
        int h = 8;
        // A tall hall under a flat roof: no floor between the storeys, no ladder, no gable.
        for (int i = 0; i < w; i++) {
            for (int j = 0; j < d; j++) {
                for (int k = h + 1; k <= h + d; k++) {
                    lot.set(c, i, j, k, OrthPart.AIR);
                }
                boolean inside = i >= 2 && i <= w - 3 && j >= 2 && j <= d - 3;
                if (inside) {
                    for (int k = 1; k < h; k++) {
                        lot.set(c, i, j, k, OrthPart.AIR);
                    }
                }
                if (i >= 1 && i <= w - 2 && j >= 1 && j <= d - 2) {
                    lot.set(c, i, j, h, OrthPart.POLISHED);
                }
            }
        }
        // The copper dome, open from inside.
        int ci = w / 2;
        int cj = d / 2;
        double radius = 6.0;
        for (int i = 0; i < w; i++) {
            for (int j = 0; j < d; j++) {
                double dist = Math.hypot(i - ci, j - cj);
                if (dist > radius + 0.5) {
                    continue;
                }
                int hi = h + (int) Math.round(Math.sqrt(Math.max(0.0, radius * radius - Math.min(dist, radius) * Math.min(dist, radius))));
                int lo = h + (int) Math.round(Math.sqrt(Math.max(0.0, radius * radius - (dist + 1.0) * (dist + 1.0))));
                for (int k = Math.max(h, Math.min(lo, hi)); k <= hi; k++) {
                    lot.set(c, i, j, k, OrthPart.COPPER, 1, FRONT);
                }
                if (dist < radius - 1.0) {
                    lot.set(c, i, j, h, OrthPart.AIR);
                }
            }
        }
        lot.set(c, ci, cj, h + (int) radius + 1, OrthPart.GOLD);
        // Portico of quartz columns under a pediment.
        for (int i = 0; i < w; i++) {
            if (i % 2 == 1) {
                for (int k = 1; k < h; k++) {
                    lot.set(c, i, 0, k, OrthPart.QUARTZ_PILLAR);
                }
            }
            lot.set(c, i, 0, 0, OrthPart.SMOOTH_QUARTZ);
            lot.set(c, i, 0, h, OrthPart.SMOOTH_QUARTZ);
        }
        // Glass cases: a pedestal, the relic on it, glass all round.
        for (int j : new int[] {5, 9}) {
            for (int i : new int[] {4, ci, w - 5}) {
                lot.set(c, i, j, 1, OrthPart.CHISELED);
                lot.set(c, i, j, 2, OrthPart.AIR);
                int[] at = lot.at(i, j, 2);
                lot.frames.add(new int[] {at[0], at[1], at[2], 4});
                lot.set(c, i + 1, j, 2, OrthPart.GLASS);
                lot.set(c, i - 1, j, 2, OrthPart.GLASS);
                lot.set(c, i, j + 1, 2, OrthPart.GLASS);
                lot.set(c, i, j - 1, 2, OrthPart.GLASS);
                lot.set(c, i, j, 3, OrthPart.GLASS);
            }
        }
        // More relics on the side walls, lanterns on pillars.
        for (int j = 3; j <= d - 4; j += 2) {
            frame(lot, 2, j, RIGHT);
            frame(lot, w - 3, j, LEFT);
        }
        for (int[] p : new int[][] {{3, 3}, {w - 4, 3}, {3, d - 4}, {w - 4, d - 4}}) {
            lot.set(c, p[0], p[1], 1, OrthPart.CHISELED);
            lot.set(c, p[0], p[1], 2, OrthPart.LANTERN);
        }
        lot.set(c, ci, 3, 1, OrthPart.LECTERN, 0, FRONT);
        lot.set(c, 2, d - 3, 1, OrthPart.BOOKSHELF);
        lot.set(c, w - 3, d - 3, 1, OrthPart.BOOKSHELF);
        banner(c, lot, 2, 0, 4);
        banner(c, lot, w - 3, 0, 4);
        spots(lot, ci, 3, ci, d - 4);
    }

    private static void frame(Lot lot, int i, int j, int local) {
        int[] at = lot.at(i, j, 2);
        lot.frames.add(new int[] {at[0], at[1], at[2], lot.dir(local)});
    }

    /** The forge: stone walls, two massive brick chimneys always smoking, the glow of lava, anvils outside. */
    private static void forge(Canvas c, Lot lot) {
        int w = lot.width;
        int d = lot.depth;
        shell(c, lot, 1, Style.STONE, 0, 1);
        for (int i = w / 2 - 1; i <= w / 2 + 1; i++) {
            lot.set(c, i, 1, 1, OrthPart.AIR);
            lot.set(c, i, 1, 2, OrthPart.AIR);
        }
        int top = ridge(lot, 1) + 6;
        for (int ci : new int[] {2, w - 3}) {
            int cj = d - 3;
            for (int di = -1; di <= 1; di++) {
                for (int dj = -1; dj <= 1; dj++) {
                    for (int k = 1; k <= top; k++) {
                        boolean centre = di == 0 && dj == 0;
                        lot.set(c, ci + di, cj + dj, k, centre ? OrthPart.AIR : OrthPart.BRICKS);
                    }
                }
            }
            // The hearth at the foot of the chimney, the fire smoking at its top.
            lot.set(c, ci, cj - 1, 1, OrthPart.AIR);
            lot.set(c, ci, cj - 1, 2, OrthPart.AIR);
            lot.set(c, ci, cj, 0, OrthPart.MAGMA);
            lot.set(c, ci, cj, 1, OrthPart.LAVA_CAULDRON);
            lot.set(c, ci, cj, top, OrthPart.CAMPFIRE);
        }
        // A pit of lava behind iron bars in the middle of the back wall.
        int pi = w / 2;
        int pj = d - 3;
        lot.set(c, pi, pj, 0, OrthPart.LAVA);
        lot.set(c, pi, pj, -1, OrthPart.MAGMA);
        lot.set(c, pi - 1, pj, 0, OrthPart.MAGMA);
        lot.set(c, pi + 1, pj, 0, OrthPart.MAGMA);
        lot.set(c, pi, pj - 1, 1, OrthPart.IRON_BARS);
        lot.set(c, pi - 1, pj, 1, OrthPart.IRON_BARS);
        lot.set(c, pi + 1, pj, 1, OrthPart.IRON_BARS);
        lot.set(c, pi, pj, 1, OrthPart.AIR);
        lot.set(c, 4, 4, 1, OrthPart.BLAST_FURNACE, 0, FRONT);
        lot.set(c, w - 5, 4, 1, OrthPart.SMITHING);
        lot.set(c, 2, 3, 1, OrthPart.GRINDSTONE, 0, RIGHT);
        lot.set(c, w - 3, 3, 1, OrthPart.BARREL);
        // Anvils out on the street.
        lot.set(c, 1, 0, 1, OrthPart.ANVIL, 0, RIGHT);
        lot.set(c, w - 2, 0, 1, OrthPart.ANVIL, 0, RIGHT);
        lot.set(c, w / 2 + 2, 0, 1, OrthPart.ANVIL, 0, FRONT);
        banner(c, lot, w / 2 - 2, 0, 3);
        spots(lot, w / 2, 3, w / 2, 5);
    }

    /** The inn: a terrace with tables and lanterns, a tankard sign hanging from a beam, rooms upstairs. */
    private static void inn(Canvas c, Lot lot) {
        int w = lot.width;
        Lot house = lot.sub(Kind.INN, 0, 4, w, lot.depth - 4);
        int d = house.depth;
        shell(c, house, 2, Style.PLASTER, 1, 0);
        // The terrace.
        for (int i = 0; i < w; i++) {
            for (int j = 0; j <= 3; j++) {
                lot.set(c, i, j, 0, OrthPart.FLOOR);
            }
        }
        for (int i : new int[] {2, 5, 8}) {
            table(c, lot, i, 2, 1, (i / 3) & 3);
            lot.set(c, i - 1, 2, 1, OrthPart.SEAT, 0, RIGHT);
            lot.set(c, i + 1, 2, 1, OrthPart.SEAT, 0, LEFT);
        }
        for (int i : new int[] {0, w - 1}) {
            lot.set(c, i, 0, 1, OrthPart.FENCE);
            lot.set(c, i, 0, 2, OrthPart.FENCE);
            lot.set(c, i, 0, 3, OrthPart.LANTERN);
            lot.set(c, i, 3, 1, OrthPart.FENCE);
            lot.set(c, i, 3, 2, OrthPart.LANTERN);
        }
        // The tankard sign on its beam.
        lot.set(c, w - 3, 3, 4, OrthPart.FENCE);
        lot.set(c, w - 3, 2, 4, OrthPart.FENCE);
        lot.set(c, w - 3, 2, 3, OrthPart.HANGING_SIGN, 0, FRONT);
        banner(c, lot, 2, 3, 3);
        // Inside: tables, the bar, rooms upstairs.
        for (int i = 6; i <= 8; i++) {
            house.set(c, i, 4, 1, OrthPart.TABLE);
        }
        house.set(c, 6, d - 3, 1, OrthPart.SMOKER, 0, FRONT);
        house.set(c, 7, d - 3, 1, OrthPart.BARREL);
        house.set(c, 8, d - 3, 1, OrthPart.BREWING);
        table(c, house, 3, 4, 1, 1);
        house.set(c, 3, 3, 1, OrthPart.SEAT, 0, FRONT);
        house.set(c, 3, 5, 1, OrthPart.SEAT, 0, BACK);
        house.set(c, 4, 4, 1, OrthPart.SEAT, 0, LEFT);
        for (int i = 4; i <= w - 3; i += 2) {
            bed(c, house, i, d - 4, d - 3, 5, 1);
        }
        house.set(c, w - 3, 2, 5, OrthPart.BARREL);
        spots(lot, 7, 9, 7, 9);
    }

    /** The orphanage: a long house round an inner courtyard with washing on lines, a swing and toys; a bell on the roof. */
    private static void orphanage(Canvas c, Lot lot) {
        int w = lot.width;
        int d = lot.depth;
        int h = 8;
        int ci0 = 6;
        int ci1 = w - 7;
        int cj0 = 5;
        int cj1 = d - 5;
        for (int i = 1; i <= w - 2; i++) {
            for (int j = 1; j <= d - 2; j++) {
                boolean court = i >= ci0 && i <= ci1 && j >= cj0 && j <= cj1;
                if (court) {
                    lot.set(c, i, j, 0, OrthPart.GRASS);
                    continue;
                }
                boolean outer = i == 1 || i == w - 2 || j == 1 || j == d - 2;
                boolean inner = (i == ci0 - 1 || i == ci1 + 1) && j >= cj0 - 1 && j <= cj1 + 1
                        || (j == cj0 - 1 || j == cj1 + 1) && i >= ci0 - 1 && i <= ci1 + 1;
                boolean wall = outer || inner;
                lot.set(c, i, j, 0, wall ? OrthPart.COBBLE : OrthPart.FLOOR);
                for (int k = 1; k <= h; k++) {
                    if (wall) {
                        boolean window = k % 4 == 2 && (outer && (j == 1 || j == d - 2 ? i % 3 == 0 : j % 3 == 0) || inner && (i + j) % 2 == 0);
                        lot.set(c, i, j, k, k % 4 == 0 ? OrthPart.LOG : window ? OrthPart.WINDOW : OrthPart.PLASTER, 0, FRONT);
                    } else {
                        lot.set(c, i, j, k, k == 4 ? OrthPart.FLOOR : OrthPart.AIR);
                    }
                }
                lot.set(c, i, j, h + 1, OrthPart.ROOF_SLAB, 0, FRONT);
            }
        }
        // Door and passage into the courtyard.
        int door = w / 2;
        lot.set(c, door, 1, 1, OrthPart.DOOR_LOWER, 0, BACK);
        lot.set(c, door, 1, 2, OrthPart.DOOR_UPPER, 0, BACK);
        for (int j = 2; j <= cj0 - 1; j++) {
            lot.set(c, door, j, 1, OrthPart.AIR);
            lot.set(c, door, j, 2, OrthPart.AIR);
        }
        // Ladder upstairs, lanterns.
        for (int k = 1; k <= 4; k++) {
            lot.set(c, 2, 2, k, OrthPart.LADDER, 0, RIGHT);
        }
        for (int[] p : new int[][] {{3, 3}, {w - 4, 3}, {3, d - 4}, {w - 4, d - 4}}) {
            lot.set(c, p[0], p[1], 3, OrthPart.HANGING_LANTERN);
            lot.set(c, p[0], p[1], 7, OrthPart.HANGING_LANTERN);
        }
        // Downstairs: the long table of the front wing, a cake; upstairs: rows of beds.
        for (int i = 3; i <= w - 4; i++) {
            if (i == door) {
                continue;
            }
            table(c, lot, i, 3, 1, 3);
        }
        lot.set(c, 5, 3, 2, OrthPart.CAKE);
        lot.set(c, w - 3, 2, 1, OrthPart.CHEST, 0, LEFT);
        lot.set(c, w - 3, d - 3, 1, OrthPart.BOOKSHELF);
        lot.set(c, w - 4, d - 3, 1, OrthPart.LOOM);
        for (int i = 3; i <= w - 4; i += 2) {
            bed(c, lot, i, d - 4, d - 3, 5, (i / 2) & 3);
            if (i != door && i != door - 1 && i != door + 1) {
                bed(c, lot, i, 3, 2, 5, (i / 2 + 1) & 3);
            }
        }
        // The courtyard: washing on a line, a swing, toys.
        int lineJ = cj0 + 1;
        lot.set(c, ci0, lineJ, 1, OrthPart.FENCE);
        lot.set(c, ci0, lineJ, 2, OrthPart.FENCE);
        lot.set(c, ci1, lineJ, 1, OrthPart.FENCE);
        lot.set(c, ci1, lineJ, 2, OrthPart.FENCE);
        for (int i = ci0; i <= ci1; i++) {
            lot.set(c, i, lineJ, 3, OrthPart.FENCE);
            if (i > ci0 && i < ci1 && i % 2 == 0) {
                lot.set(c, i, lineJ, 2, OrthPart.WOOL, (i / 2) & 3, FRONT);
            }
        }
        int sj = cj1 - 1;
        lot.set(c, door - 1, sj, 1, OrthPart.FENCE);
        lot.set(c, door - 1, sj, 2, OrthPart.FENCE);
        lot.set(c, door + 1, sj, 1, OrthPart.FENCE);
        lot.set(c, door + 1, sj, 2, OrthPart.FENCE);
        for (int i = door - 1; i <= door + 1; i++) {
            lot.set(c, i, sj, 3, OrthPart.FENCE);
        }
        lot.set(c, door, sj, 2, OrthPart.CHAIN);
        lot.set(c, door, sj, 1, OrthPart.ROOF_SLAB, 2, FRONT);
        lot.set(c, ci0 + 1, cj1, 1, OrthPart.WOOL, 1, FRONT);
        lot.set(c, ci1 - 1, cj1, 1, OrthPart.WOOL, 3, FRONT);
        lot.set(c, ci1 - 2, cj0, 1, OrthPart.WOOL, 2, FRONT);
        // The bell over the door.
        lot.set(c, door - 1, 1, h + 2, OrthPart.FENCE);
        lot.set(c, door + 1, 1, h + 2, OrthPart.FENCE);
        lot.set(c, door - 1, 1, h + 3, OrthPart.FENCE);
        lot.set(c, door + 1, 1, h + 3, OrthPart.FENCE);
        for (int i = door - 1; i <= door + 1; i++) {
            lot.set(c, i, 1, h + 4, OrthPart.ROOF_SLAB, 0, FRONT);
        }
        lot.set(c, door, 1, h + 2, OrthPart.BELL, 0, FRONT);
        banner(c, lot, door - 2, 0, 3);
        banner(c, lot, door + 2, 0, 3);
        spots(lot, door, cj0 + 2, 4, 3);
    }

    /** The harbour master's office, in the centre near the great tunnel to the port. */
    private static void harbour(Canvas c, Lot lot) {
        int w = lot.width;
        int d = lot.depth;
        shell(c, lot, 1, Style.PLASTER, 3, 3);
        lot.set(c, 2, 2, 1, OrthPart.BARREL);
        lot.set(c, 2, 3, 1, OrthPart.BARREL);
        lot.set(c, w - 3, 2, 1, OrthPart.CHEST, 0, LEFT);
        lot.set(c, w - 3, d - 3, 1, OrthPart.CARTOGRAPHY);
        lot.set(c, 0, 0, 1, OrthPart.BARREL);
        lot.set(c, w - 1, 0, 1, OrthPart.BARREL);
        lot.set(c, w / 2, d - 3, 1, OrthPart.BELL, 0, FRONT);
        banner(c, lot, 2, 0, 3);
        spots(lot, w / 2, 3, w / 2, 3);
    }

    /** A windmill: a round tower, a pointed roof; its sails turn on a hub in front of the tower. */
    private static void mill(Canvas c, Lot lot) {
        int ci = lot.width / 2;
        int cj = lot.depth / 2;
        int wallTop = 12;
        for (int i = 0; i < lot.width; i++) {
            for (int j = 0; j < lot.depth; j++) {
                double r = Math.hypot(i - ci, j - cj);
                if (r < 2.5) {
                    lot.set(c, i, j, 0, OrthPart.FLOOR);
                } else if (r < 3.5) {
                    for (int k = 0; k <= wallTop; k++) {
                        lot.set(c, i, j, k, k <= 2 ? OrthPart.COBBLE : OrthPart.PLASTER, 0, FRONT);
                    }
                }
                for (int step = 0; step < 4; step++) {
                    double outer = 4.2 - step;
                    if (r < outer && r >= outer - 1.2) {
                        int towards;
                        int di = i - ci;
                        int dj = j - cj;
                        if (Math.abs(dj) >= Math.abs(di)) {
                            towards = dj < 0 ? BACK : FRONT;
                        } else {
                            towards = di < 0 ? RIGHT : LEFT;
                        }
                        lot.set(c, i, j, wallTop + 1 + step, OrthPart.ROOF_STAIR, 2, towards);
                    }
                }
            }
        }
        lot.set(c, ci, cj, wallTop + 4, OrthPart.ROOF_FULL, 2, FRONT);
        lot.set(c, ci, cj, wallTop + 5, OrthPart.ROOF_SLAB, 2, FRONT);
        int front = cj - 3;
        lot.set(c, ci, front, 1, OrthPart.DOOR_LOWER, 0, BACK);
        lot.set(c, ci, front, 2, OrthPart.DOOR_UPPER, 0, BACK);
        for (int k : new int[] {6, 10}) {
            lot.set(c, ci - 3, cj, k, OrthPart.WINDOW);
            lot.set(c, ci + 3, cj, k, OrthPart.WINDOW);
            lot.set(c, ci, cj + 3, k, OrthPart.WINDOW);
        }
        // The axle out of the wall; the sails themselves are an entity turning on it.
        int sj = front - 1;
        int hub = 9;
        lot.beam(c, ci, front, hub, false);
        lot.beam(c, ci, sj, hub, false);
        int[] at = lot.at(ci, sj - 1, hub);
        lot.sails.add(new int[] {at[0], at[1], at[2], lot.dir(FRONT)});
        // Inside: the miller's stores.
        lot.set(c, ci - 1, cj + 1, 1, OrthPart.HAY);
        lot.set(c, ci + 1, cj + 1, 1, OrthPart.HAY);
        lot.set(c, ci - 1, cj + 1, 2, OrthPart.HAY);
        lot.set(c, ci + 1, cj - 1, 1, OrthPart.COMPOSTER);
        lot.set(c, ci - 1, cj - 1, 1, OrthPart.BARREL);
        lot.set(c, ci, cj + 2, 1, OrthPart.CRAFTING);
        lot.set(c, ci, cj, 5, OrthPart.HANGING_LANTERN);
        for (int k = 6; k <= wallTop + 3; k++) {
            lot.set(c, ci, cj, k, OrthPart.CHAIN);
        }
        if (lot.kind == Kind.MILL) {
            banner(c, lot, ci - 2, front - 1, 3);
            spots(lot, ci + 2, front - 2, ci, cj);
        }
    }

    // ------------------------------------------------------------------------------- the quarters

    /** Centre of Orth: light stone, red roofs, two or three storeys. */
    private static void townhouse(Canvas c, Lot lot) {
        homeWith(c, lot, lot.pick(1) == 0 ? 3 : 2, Style.PLASTER, lot.pick(2) < 2 ? 2 : 1, 0);
    }

    /** Mill quarter: a farmhouse of ochre plaster under a spruce roof, hay by the door. */
    private static void farmhouse(Canvas c, Lot lot) {
        homeWith(c, lot, 1 + (lot.pick(1) & 1), Style.PLASTER, 1, 2);
        lot.set(c, 0, 0, 1, OrthPart.HAY);
        lot.set(c, lot.width - 1, 0, 1, OrthPart.COMPOSTER);
    }

    /** A tall plank barn with a wide door, hay inside. */
    private static void barn(Canvas c, Lot lot) {
        int w = lot.width;
        int d = lot.depth;
        shell(c, lot, 2, Style.WOOD, 0, 3);
        for (int i = 2; i <= w - 3; i++) {
            for (int j = 2; j <= d - 3; j++) {
                lot.set(c, i, j, 4, OrthPart.AIR);
            }
        }
        // One tall room: no ladder to a loft.
        for (int k = 1; k <= 4; k++) {
            lot.set(c, 2, d - 3, k, OrthPart.AIR);
        }
        for (int i = w / 2 - 1; i <= w / 2 + 1; i++) {
            for (int k = 1; k <= 3; k++) {
                lot.set(c, i, 1, k, OrthPart.AIR);
            }
        }
        for (int j = 3; j <= d - 3; j++) {
            lot.set(c, 2, j, 1, OrthPart.HAY);
            lot.set(c, 2, j, 2, j % 2 == 0 ? OrthPart.HAY : OrthPart.AIR);
            lot.set(c, w - 3, j, 1, OrthPart.HAY);
        }
        lot.set(c, w / 2, d - 3, 1, OrthPart.COMPOSTER);
        lot.set(c, w / 2 + 1, d - 3, 1, OrthPart.BARREL);
    }

    /** A field in rows (wheat, carrots, potatoes or beetroots) watered by a channel, fenced, a gate to the street. */
    private static void field(Canvas c, Lot lot) {
        int w = lot.width;
        int d = lot.depth;
        int crop = lot.pick(1);
        for (int i = 0; i < w; i++) {
            for (int j = 0; j < d; j++) {
                boolean border = i == 0 || i == w - 1 || j == 0 || j == d - 1;
                if (border) {
                    lot.set(c, i, j, 0, OrthPart.GRASS);
                    lot.set(c, i, j, 1, i == w / 2 && j == 0 ? OrthPart.AIR : OrthPart.FENCE);
                    continue;
                }
                if (j == d / 2) {
                    lot.set(c, i, j, 0, OrthPart.WATER);
                    continue;
                }
                lot.set(c, i, j, 0, OrthPart.FARMLAND);
                long h = mix(lot.hash + i * 31L + j * 977L);
                lot.set(c, i, j, 1, OrthPart.CROP, crop, (int) (h >>> 60) & 3);
            }
        }
        lot.set(c, 0, 0, 2, OrthPart.LANTERN);
        lot.set(c, w - 1, 0, 2, OrthPart.LANTERN);
    }

    /** Port quarter: a sailor's house, blue plaster and slate, nets and barrels. */
    private static void sailor(Canvas c, Lot lot) {
        homeWith(c, lot, 1 + (lot.pick(1) & 1), Style.PLASTER, 3, 1);
        lot.set(c, 0, 0, 1, OrthPart.BARREL);
    }

    /** A warehouse: one tall hall, wide doors, rows of barrels, hay, lanterns on chains. */
    private static void warehouse(Canvas c, Lot lot) {
        int w = lot.width;
        int d = lot.depth;
        shell(c, lot, 2, Style.STONE, 0, 3);
        for (int i = 2; i <= w - 3; i++) {
            for (int j = 2; j <= d - 3; j++) {
                lot.set(c, i, j, 4, OrthPart.AIR);
            }
        }
        for (int k = 1; k <= 4; k++) {
            lot.set(c, 2, d - 3, k, OrthPart.AIR);
        }
        for (int i = w / 2 - 1; i <= w / 2 + 1; i++) {
            for (int k = 1; k <= 3; k++) {
                lot.set(c, i, 1, k, OrthPart.AIR);
            }
        }
        for (int i = 2; i <= w - 3; i++) {
            if (Math.abs(i - w / 2) <= 1) {
                continue;
            }
            lot.set(c, i, d - 3, 1, OrthPart.BARREL);
            lot.set(c, i, d - 3, 2, i % 3 == 0 ? OrthPart.HAY : OrthPart.BARREL);
        }
        for (int j = 3; j <= d - 4; j++) {
            lot.set(c, 2, j, 1, OrthPart.BARREL);
            lot.set(c, w - 3, j, 1, j % 2 == 0 ? OrthPart.HAY : OrthPart.BARREL);
        }
        lot.set(c, w / 2, d / 2, 7, OrthPart.CHAIN);
        lot.set(c, w / 2, d / 2, 6, OrthPart.HANGING_LANTERN);
    }

    /** Cliff quarter: a narrow house of three storeys. */
    private static void narrow(Canvas c, Lot lot) {
        homeWith(c, lot, 3, Style.PLASTER, lot.pick(2) < 2 ? 0 : 2, 1);
    }

    /** Tower quarter: a narrow tower of stone and wood, a bell in its open top, a pointed roof. */
    private static void tower(Canvas c, Lot lot) {
        int h = 16 + 4 * (lot.pick(1) & 1);
        Style upper = lot.pick(2) < 2 ? Style.WOOD : Style.PLASTER;
        for (int i = 1; i <= 5; i++) {
            for (int j = 1; j <= 5; j++) {
                boolean ring = i == 1 || i == 5 || j == 1 || j == 5;
                boolean corner = (i == 1 || i == 5) && (j == 1 || j == 5);
                lot.set(c, i, j, 0, ring ? OrthPart.COBBLE : OrthPart.FLOOR);
                for (int k = 1; k <= h; k++) {
                    if (ring) {
                        boolean middle = i == 3 || j == 3;
                        boolean opening = middle && k >= h - 3 && k <= h - 1;
                        boolean window = middle && k % 4 == 2 && k < h - 4;
                        OrthPart part = corner ? (k <= 4 ? OrthPart.COBBLE : OrthPart.LOG)
                                : opening ? OrthPart.AIR : window ? OrthPart.WINDOW : k <= 4 ? OrthPart.COBBLE : wallOf(upper);
                        lot.set(c, i, j, k, part, lot.pick(3), FRONT);
                    } else {
                        boolean floor = (k % 4 == 0 && k < h - 4 || k == h - 4) && !(i == 2 && j == 4);
                        lot.set(c, i, j, k, floor ? OrthPart.FLOOR : OrthPart.AIR);
                    }
                }
            }
        }
        for (int k = 1; k <= h - 4; k++) {
            lot.set(c, 2, 4, k, OrthPart.LADDER, 0, FRONT);
        }
        lot.set(c, 3, 1, 1, OrthPart.DOOR_LOWER, 0, BACK);
        lot.set(c, 3, 1, 2, OrthPart.DOOR_UPPER, 0, BACK);
        lot.set(c, 3, 3, h - 3, OrthPart.BELL, 0, FRONT);
        lot.set(c, 4, 2, 1, OrthPart.BARREL);
        lot.set(c, 4, 3, 5, OrthPart.CRAFTING);
        bed(c, lot, 4, 3, 4, 9, lot.pick(4));
        lot.set(c, 3, 3, 3, OrthPart.HANGING_LANTERN);
        // Pyramid roof.
        int roof = lot.pick(5) < 2 ? 1 : 3;
        for (int s = 0; s <= 3; s++) {
            for (int i = s; i <= 6 - s; i++) {
                for (int j = s; j <= 6 - s; j++) {
                    if (i != s && i != 6 - s && j != s && j != 6 - s) {
                        continue;
                    }
                    int towards = j == s ? BACK : j == 6 - s ? FRONT : i == s ? RIGHT : LEFT;
                    lot.set(c, i, j, h + 1 + s, s == 3 ? OrthPart.ROOF_FULL : OrthPart.ROOF_STAIR, roof, towards);
                }
            }
        }
        lot.bridge = 8;
    }

    /** Faubourg: a poor house of rubble stone under a flat roof of planks. */
    private static void shack(Canvas c, Lot lot) {
        int w = lot.width;
        int d = lot.depth;
        shell(c, lot, 1, lot.pick(1) < 2 ? Style.MOSSY : Style.COBBLE, 0, 2);
        for (int i = 0; i < w; i++) {
            for (int j = 0; j < d; j++) {
                for (int k = 5; k <= 4 + d; k++) {
                    lot.set(c, i, j, k, OrthPart.AIR);
                }
                lot.set(c, i, j, 5, OrthPart.ROOF_SLAB, 2 + (lot.pick(2) & 1), FRONT);
            }
        }
        bed(c, lot, w - 3, d - 4, d - 3, 1, lot.pick(4));
        lot.set(c, 2, d - 3, 1, OrthPart.CRAFTING);
        lot.set(c, 2, d - 4, 1, OrthPart.BARREL);
        lot.set(c, 2, 2, 1, OrthPart.CAULDRON);
    }

    /** Faubourg: an open workshop under a roof on posts, its tools out. */
    private static void workshop(Canvas c, Lot lot) {
        int w = lot.width;
        int d = lot.depth;
        for (int i = 0; i < w; i++) {
            for (int j = 0; j < d; j++) {
                lot.set(c, i, j, 0, OrthPart.COBBLE);
                boolean post = (i == 1 || i == w - 2) && (j == 1 || j == d - 2);
                for (int k = 1; k <= 3; k++) {
                    lot.set(c, i, j, k, post ? OrthPart.LOG : OrthPart.AIR);
                }
                lot.set(c, i, j, 4, OrthPart.ROOF_SLAB, 3, FRONT);
            }
        }
        lot.set(c, 2, d - 2, 1, OrthPart.CRAFTING);
        lot.set(c, 3, d - 2, 1, OrthPart.LOOM, 0, FRONT);
        lot.set(c, 4, d - 2, 1, OrthPart.STONECUTTER, 0, FRONT);
        lot.set(c, 2, 2, 1, OrthPart.GRINDSTONE, 0, RIGHT);
        lot.set(c, 4, 2, 1, OrthPart.ANVIL, 0, RIGHT);
        lot.set(c, w - 2, d / 2, 1, OrthPart.BARREL);
        lot.set(c, w / 2, d / 2, 3, OrthPart.HANGING_LANTERN);
    }

    /** Faubourg: washing drying on a line between two posts, a tub, a basket. */
    private static void laundry(Canvas c, Lot lot) {
        int w = lot.width;
        int line = lot.depth / 2;
        for (int i : new int[] {0, w - 1}) {
            for (int k = 1; k <= 3; k++) {
                lot.set(c, i, line, k, OrthPart.FENCE);
            }
        }
        for (int i = 1; i < w - 1; i++) {
            lot.set(c, i, line, 3, OrthPart.FENCE);
            if (lot.pick(10 + i) != 0) {
                lot.set(c, i, line, 2, OrthPart.WOOL, (int) (mix(lot.hash + i) >>> 62), FRONT);
            }
        }
        lot.set(c, 1, 0, 1, OrthPart.CAULDRON);
        lot.set(c, w - 2, lot.depth - 1, 1, OrthPart.BARREL);
    }

    /** A watchtower of stone on a summit: crenellations, a bell, lanterns. */
    private static void watchtower(Canvas c, Lot lot) {
        int h = 14;
        for (int i = 1; i <= 5; i++) {
            for (int j = 1; j <= 5; j++) {
                boolean ring = i == 1 || i == 5 || j == 1 || j == 5;
                boolean corner = (i == 1 || i == 5) && (j == 1 || j == 5);
                lot.set(c, i, j, 0, ring ? OrthPart.WALL : OrthPart.POLISHED);
                for (int k = 1; k <= h; k++) {
                    if (ring) {
                        boolean window = (i == 3 || j == 3) && (k == 6 || k == 10);
                        lot.set(c, i, j, k, corner ? OrthPart.CHISELED : window ? OrthPart.WINDOW : OrthPart.WALL);
                    } else {
                        boolean floor = (k == 4 || k == 8 || k == 12 || k == h) && !(i == 2 && j == 4);
                        lot.set(c, i, j, k, floor ? OrthPart.POLISHED : OrthPart.AIR);
                    }
                }
                if (ring) {
                    lot.set(c, i, j, h + 1, (i + j) % 2 == 0 ? OrthPart.WALL : OrthPart.AIR);
                }
            }
        }
        for (int k = 1; k <= h; k++) {
            lot.set(c, 2, 4, k, OrthPart.LADDER, 0, FRONT);
        }
        lot.set(c, 3, 1, 1, OrthPart.DOOR_LOWER, 0, BACK);
        lot.set(c, 3, 1, 2, OrthPart.DOOR_UPPER, 0, BACK);
        lot.set(c, 3, 3, h + 1, OrthPart.BELL, 0, FRONT);
        lot.set(c, 1, 1, h + 2, OrthPart.LANTERN);
        lot.set(c, 5, 5, h + 2, OrthPart.LANTERN);
        lot.set(c, 3, 3, 3, OrthPart.HANGING_LANTERN);
    }

    /** The lighthouse over the port: a round tower in white and red bands, a glass lantern room, a copper cap. */
    private static void lighthouse(Canvas c, Lot lot) {
        int ci = lot.width / 2;
        int cj = lot.depth / 2;
        int h = 22;
        for (int i = 0; i < lot.width; i++) {
            for (int j = 0; j < lot.depth; j++) {
                double r = Math.hypot(i - ci, j - cj);
                if (r < 3.5) {
                    lot.set(c, i, j, 0, r < 2.5 ? OrthPart.POLISHED : OrthPart.WALL);
                }
                for (int k = 1; k <= h; k++) {
                    if (r >= 2.5 && r < 3.5) {
                        boolean band = (k / 4) % 2 == 1;
                        lot.set(c, i, j, k, band ? OrthPart.BRICKS : OrthPart.PLASTER, 0, FRONT);
                    } else if (r < 2.5) {
                        lot.set(c, i, j, k, k == h && !(i == ci && j == cj + 2) ? OrthPart.POLISHED : OrthPart.AIR);
                    }
                }
                if (r < 4.5) {
                    lot.set(c, i, j, h, r < 2.5 && i == ci && j == cj + 2 ? OrthPart.AIR : OrthPart.POLISHED);
                }
                if (r >= 3.8 && r < 4.5) {
                    lot.set(c, i, j, h + 1, OrthPart.FENCE);
                }
                if (r >= 1.5 && r < 2.5) {
                    for (int k = h + 1; k <= h + 3; k++) {
                        lot.set(c, i, j, k, k == h + 1 ? OrthPart.WALL : OrthPart.GLASS);
                    }
                }
                if (r < 2.5) {
                    lot.set(c, i, j, h + 4, OrthPart.COPPER, 2, FRONT);
                }
                if (r < 1.5) {
                    lot.set(c, i, j, h + 5, OrthPart.COPPER, 2, FRONT);
                }
            }
        }
        lot.set(c, ci, cj, h + 1, OrthPart.SEA_LANTERN);
        lot.set(c, ci, cj, h + 2, OrthPart.SEA_LANTERN);
        lot.set(c, ci, cj, h + 3, OrthPart.SEA_LANTERN);
        lot.set(c, ci, cj, h + 6, OrthPart.GOLD);
        // A door through the lantern room's wall to the gallery.
        lot.set(c, ci, cj + 2, h + 1, OrthPart.AIR);
        lot.set(c, ci, cj + 2, h + 2, OrthPart.AIR);
        for (int k = 1; k <= h; k++) {
            lot.set(c, ci, cj + 2, k, OrthPart.LADDER, 0, FRONT);
        }
        lot.set(c, ci, cj - 3, 1, OrthPart.DOOR_LOWER, 0, BACK);
        lot.set(c, ci, cj - 3, 2, OrthPart.DOOR_UPPER, 0, BACK);
        lot.set(c, ci, cj, 4, OrthPart.HANGING_LANTERN);
    }

    /**
     * A house hanging on the wall of the hole: its top storey stands level with the rim and opens on it
     * at the back; the storeys below are dug into the rock, each with a balcony over the void in front.
     * The lot's floor ({@code y}) is the floor of the lowest storey.
     */
    private static void clinging(Canvas c, Lot lot) {
        int w = lot.width;
        int d = lot.depth;
        int n = Math.max(1, lot.storeys);
        int h = 4 * n;
        // The rock of the wall is dug out first.
        for (int i = 0; i < w; i++) {
            for (int j = 0; j < d; j++) {
                for (int k = 1; k <= h + d / 2 + 1; k++) {
                    lot.set(c, i, j, k, OrthPart.AIR);
                }
            }
        }
        Lot house = lot.sub(Kind.HOUSE, 0, 2, w, d - 2);
        homeWith(c, house, n, n >= 3 ? Style.PLASTER : Style.WOOD, lot.pick(2), lot.pick(3) < 2 ? 1 : 2);
        int hd = house.depth;
        for (int s = 0; s < n; s++) {
            int k = 4 * s;
            for (int i = 0; i < w; i++) {
                for (int j = 0; j <= 2; j++) {
                    lot.set(c, i, j, k, OrthPart.DECK);
                }
                lot.set(c, i, 0, k + 1, OrthPart.FENCE);
            }
            if (!lot.openSides) {
                for (int j = 1; j <= 2; j++) {
                    lot.set(c, 0, j, k + 1, OrthPart.FENCE);
                    lot.set(c, w - 1, j, k + 1, OrthPart.FENCE);
                }
            }
            // A door onto every balcony (the shell only opens the ground storey), a lantern on it.
            house.set(c, w / 2, 1, k + 1, OrthPart.DOOR_LOWER, 0, BACK);
            house.set(c, w / 2, 1, k + 2, OrthPart.DOOR_UPPER, 0, BACK);
            lot.set(c, 1, 0, k + 2, OrthPart.LANTERN);
            if (s > 0 && lot.pick(20 + s) != 0) {
                lot.set(c, w - 2, 1, k + 1, OrthPart.FLOWER_POT);
            }
            // Washing hung between the balconies.
            if (s < n - 1 && lot.pick(30 + s) == 0) {
                lot.set(c, w - 2, 0, k + 3, OrthPart.WOOL, lot.pick(40 + s), FRONT);
            }
        }
        // Struts under the lowest balcony, into the wall.
        for (int i : new int[] {0, w - 1}) {
            lot.set(c, i, 1, -1, OrthPart.LOG);
            lot.set(c, i, 2, -2, OrthPart.LOG);
            lot.set(c, i, 3, -3, OrthPart.LOG);
        }
        // The top storey opens on the rim at the back.
        int top = 4 * (n - 1);
        house.set(c, w / 2, hd - 2, top + 1, OrthPart.DOOR_LOWER, 0, FRONT);
        house.set(c, w / 2, hd - 2, top + 2, OrthPart.DOOR_UPPER, 0, FRONT);
        house.set(c, w / 2, hd - 1, top, OrthPart.PAVING);
        house.set(c, w / 2, hd - 1, top + 1, OrthPart.AIR);
        house.set(c, w / 2, hd - 1, top + 2, OrthPart.AIR);
    }
}
