package fr.abysse.worldgen.shape;

import fr.abysse.worldgen.shape.RingTerrain.District;

/**
 * Procedural houses of Orth, drawn from modules rather than copied from a few models: a stone socle,
 * plastered or half-timbered storeys, windows with shutters and flower boxes, a door with its step,
 * awning and lantern, floors, a ladder, simple furniture and a lantern on every storey, then a steep
 * roof (gable along or across the street, hipped, or with dormers) of red and brown tiles mostly, a
 * smoking chimney, sometimes a balcony or a round turret with a conical roof. Houses of the South are
 * patched up: wooden storeys of odd planks, tin and copper roofs, a shack on the roof, laundry across
 * the alley. Every house is a function of its record, so a chunk draws only its own part of it.
 */
public final class HouseBuilder {
    public static final int NORMAL = 0;
    public static final int POOR = 1;
    public static final int FISHER = 2;

    public static final int GABLE = 0;
    public static final int GABLE_ACROSS = 1;
    public static final int HIP = 2;
    public static final int DORMERS = 3;

    /** Receives the blocks. */
    public interface Sink {
        void put(int x, int y, int z, int code);
    }

    /** Whether a column holds a building (a neighbour's roof must not be overwritten by overhangs). */
    public interface Ground {
        boolean built(int x, int z);
    }

    /** One house: its footprint, its front, its ground and storeys, where its doors are. */
    public static final class House {
        public final int x0;
        public final int z0;
        public final int x1;
        public final int z1;
        /** Direction the front faces (towards the street below). */
        public final int front;
        /** Top block of the ground under it. */
        public final int ground;
        public final int style;
        public final District district;
        public final long seed;
        public int storeys;
        /** Height of the ground storey (floor to floor). */
        public int first;
        public int roof;
        public boolean turret;
        /** Ground door: the wall column and the direction it opens to. */
        public int doorX;
        public int doorZ;
        public int doorDir = -1;
        /** Door from the street above onto the second floor, at the back (or -1). */
        public int upX;
        public int upZ;
        public int upDir = -1;
        /** Fixed palette of a building of the centre (-1 / null: drawn from the seed). */
        public int plaster = -1;
        public int socle = -1;
        public int[] roofColours;

        public House(int x0, int z0, int x1, int z1, int front, int ground, int style, District district, long seed) {
            this.x0 = x0;
            this.z0 = z0;
            this.x1 = x1;
            this.z1 = z1;
            this.front = front;
            this.ground = ground;
            this.style = style;
            this.district = district;
            this.seed = seed;
            long h = seed;
            h = mix(h);
            double roll = unit(h);
            if (style == POOR) {
                storeys = roll < 0.3 ? 3 : roll < 0.75 ? 4 : 5;
            } else if (style == FISHER) {
                storeys = roll < 0.6 ? 2 : 3;
            } else {
                storeys = roll < 0.3 ? 2 : roll < 0.75 ? 3 : 4;
            }
            first = 4;
            h = mix(h);
            roll = unit(h);
            roof = roll < 0.5 ? GABLE : roll < 0.72 ? GABLE_ACROSS : roll < 0.84 ? HIP : DORMERS;
            h = mix(h);
            turret = style == NORMAL && unit(h) < 1.0 / 30.0 && width() >= 6 && depth() >= 6;
        }

        public int width() {
            return (front == 1 || front == 3) ? z1 - z0 + 1 : x1 - x0 + 1;
        }

        public int depth() {
            return (front == 1 || front == 3) ? x1 - x0 + 1 : z1 - z0 + 1;
        }

        /** Top of the walls. */
        public int wallTop() {
            return ground + 1 + first + 4 * (storeys - 1);
        }

        public boolean contains(int x, int z) {
            return x >= x0 && x <= x1 && z >= z0 && z <= z1;
        }
    }

    private HouseBuilder() {
    }

    static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    static double unit(long h) {
        return (h >>> 11) * 0x1.0p-53;
    }

    // ------------------------------------------------------------------ frame

    /** Draws in the local frame of a house: u along the front, v from the front wall backwards. */
    private static final class Frame {
        final House h;
        final Sink sink;
        final Ground ground;
        final int w;
        final int d;
        final int f;

        Frame(House h, Sink sink, Ground ground) {
            this.h = h;
            this.sink = sink;
            this.ground = ground;
            this.w = h.width();
            this.d = h.depth();
            this.f = h.front;
        }

        int x(int u, int v) {
            return switch (f) {
                case 0 -> h.x0 + u;
                case 2 -> h.x1 - u;
                case 1 -> h.x1 - v;
                default -> h.x0 + v;
            };
        }

        int z(int u, int v) {
            return switch (f) {
                case 0 -> h.z0 + v;
                case 2 -> h.z1 - v;
                case 1 -> h.z0 + u;
                default -> h.z1 - u;
            };
        }

        /** World direction of a local one: 0 front, 1 towards +u, 2 back, 3 towards -u. */
        int dir(int local) {
            return (f + (local == 0 ? 0 : local == 1 ? 1 : local == 2 ? 2 : 3)) & 3;
        }

        void put(int u, int v, int y, int code) {
            sink.put(x(u, v), y, z(u, v), code);
        }

        void put(int u, int v, int y, OrthPart part, int variant, int localDir) {
            put(u, v, y, part.code(variant, dir(localDir)));
        }

        void put(int u, int v, int y, OrthPart part, int variant) {
            put(u, v, y, part.code(variant, 0));
        }

        /** Whether the column just outside the footprint is free (no building there). */
        boolean free(int u, int v) {
            return !ground.built(x(u, v), z(u, v));
        }

        /** Axis code of timber along u (1 = x, 2 = z) or v. */
        int axisU() {
            return (f == 0 || f == 2) ? 1 : 2;
        }

        int axisV() {
            return (f == 0 || f == 2) ? 2 : 1;
        }

        /** Local (u, v) of a world column of the footprint's outline. */
        int[] local(int x, int z) {
            return switch (f) {
                case 0 -> new int[] {x - h.x0, z - h.z0};
                case 2 -> new int[] {h.x1 - x, h.z1 - z};
                case 1 -> new int[] {z - h.z0, h.x1 - x};
                default -> new int[] {h.z1 - z, x - h.x0};
            };
        }
    }

    // ------------------------------------------------------------------ palettes

    /** Roof: {part group 0 = A / 1 = B, variant}. Red and brown tiles mostly, some slate and copper green. */
    static int[] roofPalette(long h, int style, District district) {
        double r = unit(h);
        if (style == POOR) {
            // Weathered planks, dark tiles, a few patched roofs of green copper sheets.
            return r < 0.15 ? new int[] {1, 3} : r < 0.5 ? new int[] {1, 0} : r < 0.72 ? new int[] {1, 1} : r < 0.88 ? new int[] {-1, 0} : new int[] {1, 2};
        }
        if (style == FISHER) {
            return r < 0.5 ? new int[] {1, 0} : r < 0.8 ? new int[] {1, 2} : new int[] {0, 0};
        }
        double shift = district == District.NORTH ? 0.04 : district == District.WEST ? -0.04 : 0.0;
        r = Math.max(0.0, Math.min(0.999, r + shift));
        if (r < 0.22) {
            return new int[] {0, 0};
        }
        if (r < 0.38) {
            return new int[] {0, 1};
        }
        if (r < 0.44) {
            return new int[] {0, 2};
        }
        if (r < 0.55) {
            return new int[] {0, 3};
        }
        if (r < 0.74) {
            return new int[] {1, 0};
        }
        if (r < 0.88) {
            return new int[] {1, 1};
        }
        if (r < 0.95) {
            return new int[] {1, 2};
        }
        return new int[] {1, 3};
    }

    private static OrthPart roofStair(int[] p) {
        return p[0] == 0 ? OrthPart.ROOF_A_STAIR : OrthPart.ROOF_B_STAIR;
    }

    private static OrthPart roofFull(int[] p) {
        return p[0] < 0 ? OrthPart.IRON_BLOCK : p[0] == 0 ? OrthPart.ROOF_A_FULL : OrthPart.ROOF_B_FULL;
    }

    private static OrthPart roofSlab(int[] p) {
        return p[0] == 0 ? OrthPart.ROOF_A_SLAB : OrthPart.ROOF_B_SLAB;
    }

    // ------------------------------------------------------------------ drawing

    public static void draw(House house, Sink sink, Ground ground) {
        Frame fr = new Frame(house, sink, ground);
        long h = mix(house.seed ^ 0x51A7E5L);
        int w = fr.w;
        int d = fr.d;
        int base = house.ground + 1;
        int top = house.wallTop();
        boolean poor = house.style == POOR;
        // Palette of this house.
        h = mix(h);
        int socle = poor ? (unit(h) < 0.5 ? 1 : 2) : (int) (unit(h) * 4.0) & 3;
        h = mix(h);
        int plaster = (int) (unit(h) * 4.0) & 3;
        h = mix(h);
        int wood = unit(h) < 0.45 ? 0 : unit(h) < 0.8 ? 1 : 2;
        h = mix(h);
        boolean timbered = !poor && unit(h) < 0.4;
        h = mix(h);
        int socleRows = unit(h) < 0.55 ? house.first : 2;
        h = mix(h);
        int[] roof = roofPalette(h, house.style, house.district);
        h = mix(h);
        boolean shutters = unit(h) < 0.6;
        h = mix(h);
        int shutterWood = poor ? (unit(h) < 0.5 ? 3 : 2) : wood;
        h = mix(h);
        boolean boxes = !poor && unit(h) < 0.45;
        h = mix(h);
        if (house.plaster >= 0) {
            plaster = house.plaster;
        }
        if (house.socle >= 0) {
            socle = house.socle;
        }
        if (house.roofColours != null) {
            roof = house.roofColours;
        }
        int roofType = house.roof;
        if (poor && roofType == DORMERS) {
            roofType = GABLE;
        }

        // Walls, floors and windows, storey by storey.
        int[] floors = new int[house.storeys];
        for (int s = 0; s < house.storeys; s++) {
            floors[s] = s == 0 ? base : base + house.first + 4 * (s - 1);
        }
        for (int y = base; y <= top; y++) {
            int storey = 0;
            for (int s = 0; s < floors.length; s++) {
                if (y >= floors[s]) {
                    storey = s;
                }
            }
            boolean floorLine = y == floors[storey];
            for (int u = 0; u < w; u++) {
                for (int v = 0; v < d; v++) {
                    boolean edgeU = u == 0 || u == w - 1;
                    boolean edgeV = v == 0 || v == d - 1;
                    if (!edgeU && !edgeV) {
                        if (floorLine || y == top) {
                            fr.put(u, v, y, y == base ? OrthPart.FLOOR.code() : OrthPart.PLANKS.code(wood, 0));
                        } else {
                            fr.put(u, v, y, OrthPart.AIR.code());
                        }
                        continue;
                    }
                    int code;
                    if (edgeU && edgeV) {
                        code = timbered || poor ? OrthPart.TIMBER.code(wood == 2 ? 1 : wood, 0) : (y < base + socleRows ? OrthPart.SOCLE.code(socle, 0) : OrthPart.WALL.code());
                    } else if (y < base + socleRows || y == base) {
                        code = OrthPart.SOCLE.code(socle, 0);
                    } else if (poor) {
                        code = storey >= 2 ? OrthPart.PLANKS_B.code((int) (mix(house.seed + storey) & 3), 0) : OrthPart.PLANKS.code(storey == 1 ? 0 : 2, 0);
                    } else if (timbered && (floorLine || y == top)) {
                        code = OrthPart.TIMBER.code(wood == 2 ? 1 : wood, edgeU ? fr.axisV() : fr.axisU());
                    } else {
                        code = OrthPart.PLASTER.code(plaster, 0);
                    }
                    fr.put(u, v, y, code);
                }
            }
        }
        // Windows on the walls that look out, two blocks tall in each storey.
        for (int s = 0; s < floors.length; s++) {
            int wy = floors[s] + 2;
            boolean boarded = poor && (mix(house.seed + 31L * s) & 3) == 0;
            for (int side = 0; side < 4; side++) {
                int len = side == 0 || side == 2 ? w : d;
                for (int i = 2; i < len - 2; i += 3) {
                    int u = side == 0 ? i : side == 2 ? w - 1 - i : side == 1 ? w - 1 : 0;
                    int v = side == 0 ? 0 : side == 2 ? d - 1 : side == 1 ? i : d - 1 - i;
                    int ou = u + (side == 1 ? 1 : side == 3 ? -1 : 0);
                    int ov = v + (side == 0 ? -1 : side == 2 ? 1 : 0);
                    if (!fr.free(ou, ov)) {
                        continue;
                    }
                    int pane = boarded ? OrthPart.PLANKS.code(2, 0) : OrthPart.WINDOW.code();
                    fr.put(u, v, wy, pane);
                    if (floors[s] + 3 < (s + 1 < floors.length ? floors[s + 1] : top)) {
                        fr.put(u, v, wy + 1, pane);
                    }
                    int outDir = side == 0 ? 0 : side == 1 ? 1 : side == 2 ? 2 : 3;
                    int alongU = side == 0 || side == 2 ? 1 : 0;
                    int alongV = 1 - alongU;
                    if (shutters && s > 0 || shutters && !boarded && (mix(house.seed + i) & 1) == 0) {
                        for (int k = -1; k <= 1; k += 2) {
                            int su = ou + k * alongU;
                            int sv = ov + k * alongV;
                            if (poor && k == 1 && (mix(house.seed + i * 7L) & 1) == 0) {
                                continue;
                            }
                            if (fr.free(su, sv)) {
                                fr.put(su, sv, wy + (poor && k == -1 ? 0 : 1) - (poor ? 0 : 1), OrthPart.SHUTTER, shutterWood, outDir);
                                if (!poor) {
                                    fr.put(su, sv, wy + 1, OrthPart.SHUTTER, shutterWood, outDir);
                                }
                            }
                        }
                    }
                    if (boxes && s > 0) {
                        fr.put(ou, ov, wy - 1, OrthPart.FLOWER_BOX.code());
                        fr.put(ou, ov, wy, OrthPart.FLOWER.code((int) (mix(house.seed + s * 13L + i) & 3), 0));
                    }
                }
            }
        }
        interior(fr, house, floors, top, wood, h);
        doors(fr, house, base, wood);
        if (!poor && house.storeys >= 3 && (mix(house.seed + 77) & 3) == 0) {
            balcony(fr, house, floors[1], wood);
        }
        int roofBase = top + 1;
        if (poor && (mix(house.seed + 5) & 1) == 0 && w >= 6 && d >= 6) {
            shack(fr, house, top, roof, wood);
        } else {
            roof(fr, house, roofType, roofBase, roof, plaster, timbered, wood);
        }
        chimney(fr, house, base, top, roofType);
        if (house.turret) {
            turret(fr, house, base, top, socle, plaster, roof);
        }
        if (poor) {
            laundry(fr, house, floors);
        }
        ivy(fr, house, base, top);
    }

    /** Furniture: ladder through the floors in a back corner, a lantern on each storey, a table, a bed above. */
    private static void interior(Frame fr, House house, int[] floors, int top, int wood, long h) {
        int w = fr.w;
        int d = fr.d;
        if (w < 4 || d < 4) {
            return;
        }
        // The ladder in the back corner on the side away from the chimney.
        int lu = 1;
        int lv = d - 2;
        for (int s = 0; s < floors.length; s++) {
            int floor = floors[s];
            int ceiling = s + 1 < floors.length ? floors[s + 1] : top;
            if (s + 1 < floors.length || house.style == POOR) {
                for (int y = floor + 1; y <= ceiling; y++) {
                    fr.put(lu, lv, y, OrthPart.LADDER, 0, 0);
                }
            }
            int cu = w / 2;
            int cv = d / 2;
            fr.put(cu, cv, ceiling - 1, OrthPart.HANGING_LANTERN.code());
            if (s == 0) {
                fr.put(w - 2, d - 2, floor + 1, OrthPart.CRAFTING.code());
                fr.put(w - 2, d - 3, floor + 1, d > 5 ? OrthPart.BARREL.code() : OrthPart.CRAFTING.code());
                if (w >= 6 && d >= 6) {
                    fr.put(cu, cv, floor + 1, OrthPart.WOOD_SLAB_TOP, wood, 0);
                    fr.put(cu - 1, cv, floor + 1, OrthPart.WOOD_STAIR, wood, 3);
                }
                fr.put(2, d - 2, floor + 1, OrthPart.FURNACE, 0, 0);
            } else {
                // A bed along the back wall, a chest at its foot, a carpet.
                if (w >= 5) {
                    fr.put(w - 2, d - 2, floor + 1, OrthPart.BED_HEAD, (int) (h >>> (s * 2)) & 3, 2);
                    fr.put(w - 2, d - 3, floor + 1, OrthPart.BED_FOOT, (int) (h >>> (s * 2)) & 3, 2);
                    fr.put(w - 3, d - 2, floor + 1, OrthPart.CHEST, 0, 0);
                }
                if (w >= 6 && d >= 6) {
                    fr.put(cu, cv, floor + 1, OrthPart.CARPET.code((int) (h >>> (s * 3 + 1)) & 3, 0));
                    fr.put(2, 1, floor + 1, s % 2 == 0 ? OrthPart.BOOKSHELF.code() : OrthPart.BARREL.code());
                }
            }
        }
    }

    private static void doors(Frame fr, House house, int base, int wood) {
        if (house.doorDir >= 0) {
            door(fr, house.doorX, house.doorZ, base, house.doorDir, wood, true, house.style != POOR);
        }
        if (house.upDir >= 0) {
            door(fr, house.upX, house.upZ, base + house.first, house.upDir, wood, false, false);
        }
    }

    private static void door(Frame fr, int x, int z, int floor, int dir, int wood, boolean step, boolean awning) {
        int ox = x + RingTerrain.dx(dir);
        int oz = z + RingTerrain.dz(dir);
        fr.sink.put(x, floor + 1, z, OrthPart.DOOR_LOWER.code(wood, dir));
        fr.sink.put(x, floor + 2, z, OrthPart.DOOR_UPPER.code(wood, dir));
        if (step && !fr.ground.built(ox, oz)) {
            fr.sink.put(ox, floor, oz, OrthPart.STAIR.code(0, (dir + 2) & 3));
        }
        if (awning && !fr.ground.built(ox, oz)) {
            int sx = RingTerrain.dx((dir + 1) & 3);
            int sz = RingTerrain.dz((dir + 1) & 3);
            for (int k = -1; k <= 1; k++) {
                if (!fr.ground.built(ox + k * sx, oz + k * sz)) {
                    fr.sink.put(ox + k * sx, floor + 4, oz + k * sz, OrthPart.WOOD_SLAB.code(wood, 0));
                }
            }
            fr.sink.put(ox + sx, floor + 3, oz + sz, OrthPart.HANGING_LANTERN.code());
        }
    }

    private static void balcony(Frame fr, House house, int floor, int wood) {
        int c = fr.w / 2;
        for (int u = c - 1; u <= c + 1; u++) {
            if (!fr.free(u, -1)) {
                return;
            }
        }
        for (int u = c - 1; u <= c + 1; u++) {
            fr.put(u, -1, floor, OrthPart.WOOD_SLAB_TOP, wood, 0);
            fr.put(u, -1, floor - 1, OrthPart.WOOD_STAIR_TOP, wood, 2);
            fr.put(u, -1, floor + 1, OrthPart.FENCE, wood, 0);
        }
        fr.put(c - 1, 0, floor + 1, OrthPart.FENCE, wood, 0);
        fr.put(c + 1, 0, floor + 1, OrthPart.FENCE, wood, 0);
        fr.put(c, -1, floor + 1, OrthPart.FLOWER_POT.code(c & 3, 0));
        fr.put(c, 0, floor + 1, OrthPart.DOOR_LOWER, wood, 0);
        fr.put(c, 0, floor + 2, OrthPart.DOOR_UPPER, wood, 0);
    }

    /**
     * The roof: stairs one block up per block from the eaves (overhanging by one block where nothing is
     * built), gables walled up in the house's plaster, a ridge of full tiles or slabs.
     */
    private static void roof(Frame fr, House house, int type, int y0, int[] p, int plaster, boolean timbered, int wood) {
        int w = fr.w;
        int d = fr.d;
        OrthPart stair = roofStair(p);
        OrthPart full = roofFull(p);
        OrthPart slab = roofSlab(p);
        boolean tin = p[0] < 0;
        int gableCode = house.style == POOR ? OrthPart.PLANKS.code(1, 0) : timbered ? OrthPart.PLASTER.code(plaster, 0) : OrthPart.PLASTER.code(plaster, 0);
        if (type == HIP && w >= 5 && d >= 5) {
            int lo = -1;
            for (int u = -1; u <= w; u++) {
                for (int v = -1; v <= d; v++) {
                    boolean inside = u >= 0 && u < w && v >= 0 && v < d;
                    if (!inside && !fr.free(u, v)) {
                        continue;
                    }
                    int layer = Math.min(Math.min(u - lo, w - u), Math.min(v - lo, d - v));
                    int maxLayer = Math.min(w + 1, d + 1) / 2;
                    int y = y0 + layer;
                    if (layer >= maxLayer - 0 && Math.min(w, d) % 2 == 1 && layer == maxLayer) {
                        fr.put(u, v, y, full.code(p[1], 0));
                        continue;
                    }
                    int du = Math.min(u - lo, w - u);
                    int dv = Math.min(v - lo, d - v);
                    int dir;
                    if (du <= dv) {
                        dir = u - lo <= w - u ? 1 : 3;
                    } else {
                        dir = v - lo <= d - v ? 2 : 0;
                    }
                    fr.put(u, v, y, tin ? OrthPart.TIN.code() : stair.code(p[1], fr.dir(dir)));
                    for (int yy = y0; yy < y; yy++) {
                        if (inside) {
                            fr.put(u, v, yy, OrthPart.AIR.code());
                        }
                    }
                }
            }
            return;
        }
        boolean alongU = type == GABLE || type == DORMERS;
        // Along u: the slopes face front and back; across: they face the sides and the gable faces the street.
        int span = alongU ? d : w;
        int len = alongU ? w : d;
        for (int i = -1; i <= span; i++) {
            for (int j = -1; j <= len; j++) {
                int u = alongU ? j : i;
                int v = alongU ? i : j;
                boolean insideSpan = i >= 0 && i < span;
                boolean insideLen = j >= 0 && j < len;
                if ((!insideSpan || !insideLen) && !fr.free(u, v)) {
                    continue;
                }
                int layer = Math.min(i + 1, span - i);
                int y = y0 + layer - 1;
                boolean middle = span % 2 == 1 && i == span / 2;
                int dir = alongU ? (i < span / 2 ? 2 : 0) : (i < span / 2 ? 1 : 3);
                if (span % 2 == 0 && i == span / 2) {
                    dir = alongU ? 0 : 3;
                }
                if (middle) {
                    fr.put(u, v, y, tin ? OrthPart.TIN.code() : full.code(p[1], 0));
                    if (!tin && insideLen) {
                        fr.put(u, v, y + 1, slab.code(p[1], 0));
                    }
                } else {
                    fr.put(u, v, y, tin ? OrthPart.TIN.code() : stair.code(p[1], fr.dir(dir)));
                }
                // Gable walls under the slopes at both ends, air inside.
                if (insideSpan && insideLen) {
                    boolean end = j == 0 || j == len - 1;
                    for (int yy = y0; yy < y; yy++) {
                        fr.put(u, v, yy, end ? gableCode : OrthPart.AIR.code());
                    }
                    if (end && layer >= 3 && i == span / 2 && !tin) {
                        // A small window in the gable.
                        fr.put(u, v, y0 + 1, OrthPart.WINDOW.code());
                    }
                }
            }
        }
        if (type == DORMERS && w >= 7) {
            for (int c = 2; c < w - 2; c += 4) {
                dormer(fr, c, y0, p, plaster);
            }
        }
    }

    /** A dormer on the front slope: a little gabled window standing on the wall. */
    private static void dormer(Frame fr, int c, int y0, int[] p, int plaster) {
        OrthPart stair = roofStair(p);
        OrthPart full = roofFull(p);
        for (int v = 0; v <= 1; v++) {
            fr.put(c - 1, v, y0, OrthPart.PLASTER.code(plaster, 0));
            fr.put(c + 1, v, y0, OrthPart.PLASTER.code(plaster, 0));
            fr.put(c - 1, v, y0 + 1, OrthPart.PLASTER.code(plaster, 0));
            fr.put(c + 1, v, y0 + 1, OrthPart.PLASTER.code(plaster, 0));
            fr.put(c, v, y0, v == 0 ? OrthPart.WINDOW.code() : OrthPart.AIR.code());
            fr.put(c, v, y0 + 1, v == 0 ? OrthPart.WINDOW.code() : OrthPart.AIR.code());
            fr.put(c - 1, v, y0 + 2, stair.code(p[1], fr.dir(1)));
            fr.put(c + 1, v, y0 + 2, stair.code(p[1], fr.dir(3)));
            fr.put(c, v, y0 + 2, full.code(p[1], 0));
        }
    }

    /** A shack built on the flat top of a house of the South, with its own lean roof and a ladder up. */
    private static void shack(Frame fr, House house, int top, int[] p, int wood) {
        int w = fr.w;
        int d = fr.d;
        // The flat top with a low rail.
        for (int u = 0; u < w; u++) {
            for (int v = 0; v < d; v++) {
                boolean edge = u == 0 || v == 0 || u == w - 1 || v == d - 1;
                fr.put(u, v, top, OrthPart.PLANKS.code(0, 0));
                if (edge) {
                    fr.put(u, v, top + 1, OrthPart.FENCE.code(0, 0));
                }
            }
        }
        long h = mix(house.seed + 911);
        int su = 1 + (int) (h & 1);
        int sv = 1 + (int) (h >>> 1 & 1);
        int sw = Math.max(3, w - 3);
        int sd = Math.max(3, d - 3);
        int y0 = top + 1;
        int height = 3;
        for (int u = su; u < su + sw && u < w; u++) {
            for (int v = sv; v < sv + sd && v < d; v++) {
                boolean edge = u == su || v == sv || u == Math.min(w, su + sw) - 1 || v == Math.min(d, sv + sd) - 1;
                for (int y = y0; y < y0 + height; y++) {
                    fr.put(u, v, y, edge ? OrthPart.PLANKS_B.code((int) (h >>> 7) & 3, 0) : OrthPart.AIR.code());
                }
                // A lean-to roof falling towards the front, of tin (one in eight of old copper).
                int slope = y0 + height + (v - sv) / 2;
                fr.put(u, v, slope, p[0] < 0 || (h & 28) != 0 ? OrthPart.TIN.code() : OrthPart.ROOF_B_SLAB.code(3, 0));
            }
        }
        int mu = su + sw / 2;
        if (mu < w) {
            fr.put(mu, sv, y0, OrthPart.DOOR_LOWER, wood, 0);
            fr.put(mu, sv, y0 + 1, OrthPart.DOOR_UPPER, wood, 0);
        }
        fr.put(su + 1, sv + 1, y0, OrthPart.BARREL.code());
        fr.put(Math.min(w - 2, su + sw - 2), Math.min(d - 2, sv + sd - 2), y0, OrthPart.HANGING_LANTERN.code());
    }

    /** A brick chimney at one gable end, smoking above the roof. */
    private static void chimney(Frame fr, House house, int base, int top, int type) {
        int w = fr.w;
        int d = fr.d;
        if ((mix(house.seed + 3) & 3) == 0 || w < 5) {
            return;
        }
        int u = (mix(house.seed + 4) & 1) == 0 ? 1 : w - 2;
        int v = Math.max(1, d / 2 - 1);
        int peak = top + 1 + Math.max(w, d) / 2 + 2;
        for (int y = base + 1; y <= peak; y++) {
            fr.put(u, v, y, OrthPart.BRICKS.code());
        }
        fr.put(u, v, peak + 1, OrthPart.CAMPFIRE.code());
    }

    /** A round turret at a front corner, rising above the roof under a conical cap. */
    private static void turret(Frame fr, House house, int base, int top, int socle, int plaster, int[] p) {
        int cu = 2;
        int cv = 2;
        int high = top + 4;
        for (int u = 0; u <= 4; u++) {
            for (int v = 0; v <= 4; v++) {
                double dist = Math.hypot(u - cu, v - cv);
                if (dist > 2.6) {
                    continue;
                }
                boolean wall = dist > 1.5;
                for (int y = base; y <= high; y++) {
                    int code;
                    if (!wall) {
                        code = (y - base) % 4 == 0 ? OrthPart.PLANKS.code(0, 0) : OrthPart.AIR.code();
                    } else if (y < base + 3) {
                        code = OrthPart.SOCLE.code(socle, 0);
                    } else if ((y - base) % 4 == 2 && (u == cu || v == cv)) {
                        code = OrthPart.WINDOW.code();
                    } else {
                        code = OrthPart.PLASTER.code(plaster, 0);
                    }
                    fr.put(u, v, y, code);
                }
            }
        }
        // The cone: rings of stairs facing the axis.
        for (int layer = 0; layer < 4; layer++) {
            double radius = 3.4 - layer;
            for (int u = -2; u <= 6; u++) {
                for (int v = -2; v <= 6; v++) {
                    double dist = Math.hypot(u - cu, v - cv);
                    if (dist > radius || dist <= radius - 1.2) {
                        continue;
                    }
                    boolean inside = u >= 0 && v >= 0 && u < fr.w && v < fr.d;
                    if (!inside && !fr.free(u, v)) {
                        continue;
                    }
                    int du = cu - u;
                    int dv = cv - v;
                    int dir = Math.abs(du) >= Math.abs(dv) ? (du > 0 ? 1 : 3) : (dv > 0 ? 2 : 0);
                    fr.put(u, v, high + 1 + layer, roofStair(p.length > 0 && p[0] >= 0 ? p : new int[] {1, 2}).code(p[0] >= 0 ? p[1] : 2, fr.dir(dir)));
                }
            }
        }
        fr.put(cu, cv, high + 5, OrthPart.ROOF_B_FULL.code(2, 0));
        fr.put(cu, cv, high + 6, OrthPart.LIGHTNING_ROD.code());
    }

    /** Laundry across the alley from the top storey of a house of the South. */
    private static void laundry(Frame fr, House house, int[] floors) {
        if ((mix(house.seed + 41) & 1) != 0 || floors.length < 2) {
            return;
        }
        int y = floors[floors.length - 1] + 3;
        for (int side = 1; side <= 3; side += 2) {
            int u = side == 1 ? fr.w : -1;
            int step = side == 1 ? 1 : -1;
            int v = fr.d / 2;
            int n = 0;
            while (n < 4 && fr.free(u + n * step, v)) {
                n++;
            }
            if (n == 0 || n >= 4) {
                continue;
            }
            for (int i = 0; i < n; i++) {
                fr.put(u + i * step, v, y, OrthPart.STRING.code());
                if ((mix(house.seed + i * 17L + side) & 1) == 0) {
                    fr.put(u + i * step, v, y - 2, OrthPart.CLOTH.code((int) (mix(house.seed + i) & 3), (int) (mix(house.seed + i + 9) & 3)));
                }
            }
            return;
        }
    }

    /** Vines on old walls that face something open. */
    private static void ivy(Frame fr, House house, int base, int top) {
        long h = mix(house.seed + 1234);
        if (unit(h) > (house.style == POOR ? 0.35 : 0.22)) {
            return;
        }
        int side = (int) (h >>> 8 & 3);
        int len = side == 0 || side == 2 ? fr.w : fr.d;
        int from = (int) (h >>> 12 & 3);
        for (int i = from; i < Math.min(len, from + 3); i++) {
            int u = side == 0 ? i : side == 2 ? fr.w - 1 - i : side == 1 ? fr.w - 1 : 0;
            int v = side == 0 ? 0 : side == 2 ? fr.d - 1 : side == 1 ? i : fr.d - 1 - i;
            int ou = u + (side == 1 ? 1 : side == 3 ? -1 : 0);
            int ov = v + (side == 0 ? -1 : side == 2 ? 1 : 0);
            if (!fr.free(ou, ov)) {
                continue;
            }
            int height = 2 + (int) (mix(h + i) & 3) * 2;
            int wallDir = fr.dir((side + 2) & 3);
            for (int y = top - 1; y > Math.max(base + 1, top - 1 - height); y--) {
                fr.put(ou, ov, y, OrthPart.VINE.code(0, wallDir));
            }
        }
    }
}
