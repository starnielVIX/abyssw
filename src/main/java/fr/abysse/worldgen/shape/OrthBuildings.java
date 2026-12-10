package fr.abysse.worldgen.shape;

import java.util.ArrayList;
import java.util.List;

/**
 * The buildings of Orth, drawn into the plan of {@link OrthTown} in the frame of their lot: {@code i}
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
        GUILD(15, 11, "guild_master"),
        MARKET(13, 9, "appraiser"),
        MUSEUM(11, 9, "curator"),
        FORGE(9, 9, "smith"),
        INN(11, 9, "innkeeper"),
        ORPHANAGE(11, 9, "matron"),
        HOUSE(7, 7, null),
        MILL(11, 11, "miller"),
        HARBOUR(9, 7, "harbour_master");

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

    private enum Style { PLASTER, STONE, COBBLE }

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
        /** Item frames of the museum: {x, y, z, facing}. */
        final List<int[]> frames = new ArrayList<>();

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
            case MILL -> mill(c, lot);
            case HARBOUR -> harbour(c, lot);
        }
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
                lot.set(c, i, j, 0, ring ? (style == Style.STONE ? OrthPart.WALL : OrthPart.COBBLE) : style == Style.STONE ? OrthPart.POLISHED : OrthPart.FLOOR);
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
                            lot.set(c, i, j, k, switch (style) {
                                case STONE -> OrthPart.WALL;
                                case COBBLE -> OrthPart.COBBLE;
                                case PLASTER -> OrthPart.PLASTER;
                            }, plaster, FRONT);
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
                        lot.set(c, i, j, kk, style == Style.PLASTER ? OrthPart.PLASTER : style == Style.STONE ? OrthPart.WALL : OrthPart.COBBLE, plaster, FRONT);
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
        int storeys = lot.width >= 9 || lot.pick(1) == 0 ? 2 : 1;
        int w = lot.width;
        int d = lot.depth;
        shell(c, lot, storeys, Style.PLASTER, lot.pick(2), lot.pick(3));
        int top = 4 * (storeys - 1) + 1;
        bed(c, lot, w - 3, d - 4, d - 3, top, lot.pick(4));
        lot.set(c, w - 3, 2, 1, OrthPart.CHEST, 0, LEFT);
        lot.set(c, 2, 2, 1, OrthPart.CRAFTING);
        lot.set(c, 2, 3, 1, OrthPart.FURNACE, 0, RIGHT);
        if (w / 2 != w - 3) {
            table(c, lot, w / 2, d - 3, 1, lot.pick(5));
            lot.set(c, w / 2, d - 4, 1, OrthPart.SEAT, 0, FRONT);
        }
        if (storeys == 2) {
            lot.set(c, 3, 2, 5, OrthPart.BARREL);
            lot.set(c, w - 3, 2, 5, OrthPart.FLOWER_POT);
        }
    }

    /** The divers' guild: a hall facing the abyss under a bell tower. */
    private static void guild(Canvas c, Lot lot) {
        int w = lot.width;
        int d = lot.depth;
        shell(c, lot, 2, Style.PLASTER, 0, 1);
        int h = 8;
        int t0 = w / 2 - 2;
        int t1 = w / 2 + 2;
        int top = 13;
        for (int i = t0; i <= t1; i++) {
            for (int j = 0; j <= 4; j++) {
                boolean ring = i == t0 || i == t1 || j == 0 || j == 4;
                boolean corner = (i == t0 || i == t1) && (j == 0 || j == 4);
                for (int k = 0; k <= top + 7; k++) {
                    if (k == 0) {
                        lot.set(c, i, j, k, ring ? OrthPart.WALL : OrthPart.POLISHED);
                    } else if (k <= top) {
                        if (ring) {
                            lot.set(c, i, j, k, corner ? OrthPart.CHISELED : OrthPart.WALL);
                        } else {
                            lot.set(c, i, j, k, k == 4 || k == h || k == top ? OrthPart.FLOOR : OrthPart.AIR);
                        }
                    } else if (k <= top + 3) {
                        lot.set(c, i, j, k, corner ? OrthPart.CHISELED : OrthPart.AIR);
                    } else if (k == top + 4) {
                        lot.set(c, i, j, k, OrthPart.ROOF_FULL, 1, FRONT);
                    } else if (k == top + 5) {
                        boolean inner = i > t0 && i < t1 && j > 0 && j < 4;
                        boolean centre = i == w / 2 && j == 2;
                        if (inner && !centre) {
                            lot.set(c, i, j, k, OrthPart.ROOF_STAIR, 1, j == 1 ? BACK : j == 3 ? FRONT : i < w / 2 ? RIGHT : LEFT);
                        } else if (centre) {
                            lot.set(c, i, j, k, OrthPart.ROOF_FULL, 1, FRONT);
                        } else {
                            lot.set(c, i, j, k, OrthPart.AIR);
                        }
                    } else if (k == top + 6 && i == w / 2 && j == 2) {
                        lot.set(c, i, j, k, OrthPart.ROOF_FULL, 1, FRONT);
                    } else if (k == top + 7 && i == w / 2 && j == 2) {
                        lot.set(c, i, j, k, OrthPart.LANTERN);
                    } else {
                        lot.set(c, i, j, k, OrthPart.AIR);
                    }
                }
            }
        }
        // The tower's door, the opening into the hall, windows, the bell.
        lot.set(c, w / 2, 0, 1, OrthPart.DOOR_LOWER, 0, BACK);
        lot.set(c, w / 2, 0, 2, OrthPart.DOOR_UPPER, 0, BACK);
        for (int i = t0 + 1; i < t1; i++) {
            for (int k = 1; k <= 3; k++) {
                lot.set(c, i, 4, k, OrthPart.AIR);
            }
        }
        lot.set(c, w / 2, 1, 1, OrthPart.AIR);
        lot.set(c, w / 2, 1, 2, OrthPart.AIR);
        lot.set(c, w / 2, 0, 6, OrthPart.WINDOW);
        lot.set(c, w / 2, 0, 10, OrthPart.WINDOW);
        lot.set(c, w / 2, 2, top + 1, OrthPart.BELL, 0, FRONT);
        // Counter, records behind it, benches for those who wait.
        for (int i = 4; i <= w - 5; i++) {
            lot.set(c, i, 6, 1, i == w / 2 ? OrthPart.LECTERN : OrthPart.TABLE, 0, FRONT);
        }
        for (int i = 3; i <= w - 3; i++) {
            lot.set(c, i, d - 3, 1, OrthPart.BOOKSHELF);
            lot.set(c, i, d - 3, 2, OrthPart.BOOKSHELF);
        }
        for (int j = 6; j <= d - 4; j++) {
            lot.set(c, w - 3, j, 1, OrthPart.CHEST, 0, LEFT);
        }
        lot.set(c, 2, 5, 1, OrthPart.SEAT, 0, LEFT);
        lot.set(c, 2, 6, 1, OrthPart.SEAT, 0, LEFT);
        lot.set(c, w - 3, 3, 1, OrthPart.SEAT, 0, RIGHT);
        lot.set(c, w - 3, 4, 1, OrthPart.SEAT, 0, RIGHT);
        // Upstairs: the map room.
        lot.set(c, 4, 6, 5, OrthPart.CARTOGRAPHY);
        table(c, lot, w / 2, 6, 5, 2);
        lot.set(c, w / 2, 5, 5, OrthPart.SEAT, 0, FRONT);
        lot.set(c, w - 4, d - 3, 5, OrthPart.BOOKSHELF);
        lot.set(c, w - 5, d - 3, 5, OrthPart.LECTERN, 0, FRONT);
        spots(lot, w / 2, 7, w / 2, 7);
    }

    /** The relic market: an open hall of stalls. */
    private static void market(Canvas c, Lot lot) {
        int w = lot.width;
        int d = lot.depth;
        int h = 4;
        for (int i = 1; i <= w - 2; i++) {
            for (int j = 1; j <= d - 2; j++) {
                boolean side = i == 1 || i == w - 2;
                boolean ring = side || j == 1 || j == d - 2;
                boolean post = (j == 1 || j == d - 2) && (side || i == 4 || i == w / 2 || i == w - 5) || side && j == d / 2;
                lot.set(c, i, j, 0, OrthPart.POLISHED);
                for (int k = 1; k < h; k++) {
                    lot.set(c, i, j, k, post ? OrthPart.LOG : OrthPart.AIR);
                }
                if (ring) {
                    if (side && (j == 1 || j == d - 2)) {
                        lot.set(c, i, j, h, OrthPart.LOG);
                    } else {
                        lot.beam(c, i, j, h, !side);
                    }
                }
            }
        }
        int mid = (d - 1) / 2;
        for (int j = 0; j < d; j++) {
            int k = h + Math.min(j, d - 1 - j);
            for (int i = 0; i < w; i++) {
                if (j == mid) {
                    lot.set(c, i, j, k, OrthPart.ROOF_FULL, 0, FRONT);
                } else {
                    lot.set(c, i, j, k, OrthPart.ROOF_STAIR, 0, j < mid ? BACK : FRONT);
                }
            }
            if (j >= 1 && j <= d - 2) {
                for (int kk = h + 1; kk < k; kk++) {
                    lot.set(c, 1, j, kk, OrthPart.PLANKS);
                    lot.set(c, w - 2, j, kk, OrthPart.PLANKS);
                }
            }
        }
        // Stalls along the front, the appraiser's counter at the back.
        for (int i = 2; i <= w - 3; i++) {
            if (Math.abs(i - w / 2) <= 1) {
                continue;
            }
            lot.set(c, i, 2, 1, i % 2 == 0 ? OrthPart.BARREL : OrthPart.CHEST, 0, BACK);
            lot.set(c, i, 2, 2, OrthPart.CARPET, (i / 2) & 3, FRONT);
        }
        for (int i = 3; i <= w - 4; i++) {
            lot.set(c, i, d - 4, 1, i == w / 2 ? OrthPart.LECTERN : OrthPart.TABLE, 0, FRONT);
        }
        lot.set(c, 2, d - 4, 1, OrthPart.CARTOGRAPHY);
        lot.set(c, w - 3, d - 4, 1, OrthPart.BARREL);
        lot.set(c, 3, mid, 3, OrthPart.HANGING_LANTERN);
        lot.set(c, w - 4, mid, 3, OrthPart.HANGING_LANTERN);
        lot.set(c, w / 2, mid, 3, OrthPart.HANGING_LANTERN);
        spots(lot, w / 2, d - 3, w / 2, d - 3);
    }

    /** The museum: a stone hall where relics hang on the walls. */
    private static void museum(Canvas c, Lot lot) {
        int w = lot.width;
        int d = lot.depth;
        shell(c, lot, 1, Style.STONE, 0, 1);
        for (int[] p : new int[][] {{3, 3}, {w - 4, 3}, {3, d - 4}, {w - 4, d - 4}}) {
            lot.set(c, p[0], p[1], 1, OrthPart.CHISELED);
            lot.set(c, p[0], p[1], 2, OrthPart.LANTERN);
        }
        lot.set(c, w / 2, d / 2, 1, OrthPart.LECTERN, 0, FRONT);
        for (int j : new int[] {3, 5}) {
            frame(lot, 2, j, RIGHT);
            frame(lot, w - 3, j, LEFT);
        }
        for (int i = 3; i <= w - 4; i += 2) {
            frame(lot, i, d - 3, FRONT);
        }
        lot.set(c, 2, d - 3, 1, OrthPart.BOOKSHELF);
        lot.set(c, w - 3, d - 3, 1, OrthPart.BOOKSHELF);
        spots(lot, w / 2, 3, w / 2, d - 4);
    }

    private static void frame(Lot lot, int i, int j, int local) {
        int[] at = lot.at(i, j, 2);
        lot.frames.add(new int[] {at[0], at[1], at[2], lot.dir(local)});
    }

    /** The forge: a cobbled smithy open on the street, its chimney smoking. */
    private static void forge(Canvas c, Lot lot) {
        int w = lot.width;
        int d = lot.depth;
        shell(c, lot, 1, Style.COBBLE, 0, 1);
        for (int i = w / 2 - 1; i <= w / 2 + 1; i++) {
            lot.set(c, i, 1, 1, OrthPart.AIR);
            lot.set(c, i, 1, 2, OrthPart.AIR);
        }
        lot.set(c, 2, d - 3, 1, OrthPart.LAVA_CAULDRON);
        lot.set(c, 3, d - 3, 1, OrthPart.BLAST_FURNACE, 0, FRONT);
        lot.set(c, 4, d - 3, 1, OrthPart.FURNACE, 0, FRONT);
        lot.set(c, 5, d - 3, 1, OrthPart.SMITHING);
        lot.set(c, w - 3, d - 3, 1, OrthPart.BARREL);
        lot.set(c, 2, 3, 1, OrthPart.ANVIL, 0, RIGHT);
        lot.set(c, w - 3, 3, 1, OrthPart.GRINDSTONE, 0, FRONT);
        lot.set(c, w - 3, 4, 1, OrthPart.CHEST, 0, LEFT);
        int top = ridge(lot, 1) + 2;
        for (int k = 4; k <= top; k++) {
            lot.set(c, 2, d - 3, k, OrthPart.COBBLE);
        }
        lot.set(c, 2, d - 3, top + 1, OrthPart.CAMPFIRE);
        spots(lot, w / 2, 4, w / 2, d - 4);
    }

    /** The inn: tables downstairs, rooms upstairs. */
    private static void inn(Canvas c, Lot lot) {
        int w = lot.width;
        int d = lot.depth;
        shell(c, lot, 2, Style.PLASTER, 1, 0);
        for (int i = 6; i <= 8; i++) {
            lot.set(c, i, 4, 1, OrthPart.TABLE);
        }
        lot.set(c, 6, d - 3, 1, OrthPart.SMOKER, 0, FRONT);
        lot.set(c, 7, d - 3, 1, OrthPart.BARREL);
        lot.set(c, 8, d - 3, 1, OrthPart.BREWING);
        table(c, lot, 3, 4, 1, 1);
        lot.set(c, 3, 3, 1, OrthPart.SEAT, 0, FRONT);
        lot.set(c, 3, 5, 1, OrthPart.SEAT, 0, BACK);
        lot.set(c, 4, 4, 1, OrthPart.SEAT, 0, LEFT);
        for (int i = 4; i <= w - 3; i += 2) {
            bed(c, lot, i, d - 4, d - 3, 5, 1);
        }
        lot.set(c, w - 3, 2, 5, OrthPart.CHEST, 0, LEFT);
        spots(lot, 7, 5, 7, 5);
    }

    /** The orphanage: a long table below, a dormitory above. */
    private static void orphanage(Canvas c, Lot lot) {
        int w = lot.width;
        int d = lot.depth;
        shell(c, lot, 2, Style.PLASTER, 0, 2);
        for (int i = 3; i <= w - 4; i++) {
            table(c, lot, i, 4, 1, 3);
            if (i != w / 2) {
                lot.set(c, i, 3, 1, OrthPart.SEAT, 0, FRONT);
            }
            lot.set(c, i, 5, 1, OrthPart.SEAT, 0, BACK);
        }
        lot.set(c, w - 3, 2, 1, OrthPart.CHEST, 0, LEFT);
        lot.set(c, w - 3, d - 3, 1, OrthPart.BOOKSHELF);
        lot.set(c, w - 4, d - 3, 1, OrthPart.LOOM);
        for (int i = 4; i <= w - 3; i += 2) {
            bed(c, lot, i, d - 4, d - 3, 5, i / 2 & 3);
            bed(c, lot, i, 3, 2, 5, i / 2 + 1 & 3);
        }
        spots(lot, w - 4, 2, w / 2, 6);
    }

    /** The harbour master's house on the shore. */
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
        spots(lot, w / 2, 0, w / 2, 3);
    }

    /** A windmill: a round tower, a pointed roof, four sails turned to the avenue. */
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
        // Sails on a hub in front of the tower.
        int sj = front - 1;
        int hub = 9;
        lot.beam(c, ci, sj, hub, false);
        for (int s = 1; s <= 5; s++) {
            lot.set(c, ci, sj, hub + s, OrthPart.FENCE);
            lot.set(c, ci, sj, hub - s, OrthPart.FENCE);
            lot.set(c, ci + s, sj, hub, OrthPart.FENCE);
            lot.set(c, ci - s, sj, hub, OrthPart.FENCE);
            if (s >= 2) {
                lot.set(c, ci + 1, sj, hub + s, OrthPart.WOOL);
                lot.set(c, ci - 1, sj, hub - s, OrthPart.WOOL);
                lot.set(c, ci + s, sj, hub - 1, OrthPart.WOOL);
                lot.set(c, ci - s, sj, hub + 1, OrthPart.WOOL);
            }
        }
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
        spots(lot, ci + 2, front - 2, ci, cj);
    }
}
