package fr.abysse.worldgen.shape;

import java.util.function.IntToDoubleFunction;

/**
 * The Ido Front: the only dry place of the Sea of Corpses, a walled platform on eight columns
 * standing in the sea, with a tower over the elevator shaft. Pure Java, a function of the frame
 * of the routes and of the void radius, like the routes themselves.
 *
 * <p>Layout. The routes of layer 5 end at the landing J5 (relative angle 0, d 12,390, against
 * the wall). From there a plank walkway on piles, 5 wide with rails, runs 9 blocks above the
 * water in two straight legs (along the block axes) to the gate of the Front. The Front stands
 * at angle 0, {@link #FRONT_INSET} blocks inside the wall of the sea, so that the glass tube of the
 * elevator, under the tower, goes straight down through the sea and the rock floor of the sea into
 * layer 6, where it ends on a small platform (the foot of the elevator) hanging under the floor of
 * the sea at the very top of the funnel of the city, with a short walkway to S6 on the highest
 * street of the city ({@link AbyssCity}).
 *
 * <p>Local coordinates: {@code u} along the axis from the centre of the Front towards the
 * walkway (the gate side), {@code v} across it, {@code h} metres above the deck floor.
 */
public final class IdoFront {
    /** What the Front puts at a block. */
    public enum Part {
        NONE,
        /** Open air carved by the Front (headroom, hall, doorways, cabin space). */
        AIR,
        /** Planks of the walkways. */
        DECK,
        /** Rails of the walkways (fences). */
        RAIL,
        /** Lantern standing on a rail post. */
        POST_LANTERN,
        /** Piles under the walkway (logs, going down into the water). */
        PILE,
        /** Platform of the Front and of the foot of the elevator. */
        FLOOR,
        /** Outer wall and tower. */
        WALL,
        /** Columns holding the platform, down to the sea floor. */
        COLUMN,
        /** Tower above the hall. */
        TOWER,
        /** Lit windows of the tower. */
        WINDOW,
        /** Roof of the tower. */
        ROOF,
        /** Lights set in the platform. */
        LIGHT,
        /** Lantern hanging from the ceiling of the hall. */
        HANGING_LANTERN,
        /** Workbench of the hall (the Front is a camp). */
        WORKBENCH,
        /** Lectern with the warning book, facing the gate. */
        LECTERN,
        /** Lever starting the elevator, on the frame of the shaft, facing the gate. */
        LEVER,
        /** Corner posts of the elevator shaft. */
        FRAME,
        /** Glass walls of the elevator shaft. */
        GLASS,
        /** Glass floor of the cabin space at the top of the shaft. */
        CABIN_FLOOR
    }

    /** Depth of the feet on the deck of the Front and its walkway (the landing J5). */
    public static final int DECK_FEET = RoutePlanner.L5_END;
    /** Depth of the deck floor. */
    public static final int DECK = DECK_FEET + 1;
    /** First row of water of the sea. */
    public static final int SEA_SURFACE = 12400;
    /** First row of the rock floor of the sea (the sea is still water from the surface down to here). */
    public static final int SEA_FLOOR = 12980;
    /** First row of layer 6 under the rock floor of the sea. */
    public static final int FLOOR_BOTTOM = 13030;
    /** Depth of the feet at the foot of the elevator (S6, the start of the route of layers 6–7). */
    public static final int FOOT_FEET = RoutePlanner.L6_START;
    /** Floor of the foot of the elevator. */
    public static final int FOOT = FOOT_FEET + 1;

    /** Blocks between the wall of the sea (mean, at its surface) and the centre of the Front. */
    static final double FRONT_INSET = 60.0;
    /** Length of the walkway from the foot platform to S6, on the highest street of the city. */
    static final double FOOT_WALK = 6.0;
    /** Radius of the platform; the outer wall is its last 1.5 blocks. */
    static final double RADIUS = 30.0;
    static final double WALL_INNER = 28.5;
    static final int WALL_HEIGHT = 5;
    /** Tower: walls between these radii, hall under its ceiling, top of the walls, top of the roof. */
    static final double TOWER_INNER = 6.5;
    static final double TOWER_OUTER = 8.0;
    static final int HALL_CEILING = 8;
    static final int TOWER_TOP = 44;
    static final int ROOF_TOP = 52;
    /** Platform rows under the deck floor. */
    static final int PLATFORM_ROWS = 4;
    /** Columns: count, distance from the centre, radius. */
    static final int COLUMNS = 8;
    static final double COLUMN_RING = 22.0;
    static final double COLUMN_RADIUS = 2.5;
    /** Half-width of the walkways (deck from -2 to 2, rails at ±2). */
    static final int HALF = 2;
    static final int PILE_SPACING = 12;
    static final int PILE_DEPTH = 40;
    static final int LANTERN_SPACING = 16;
    /** Half-width of the shaft: interior from -1 to 1, glass and frame at ±2. */
    static final int SHAFT = 2;
    /** Cabin space at the top of the shaft: rows h = 1..3 over the glass floor, glass roof at h = 4. */
    static final int CABIN_HEIGHT = 3;
    /** Radius of the foot platform. */
    static final double FOOT_RADIUS = 6.0;

    private final int fx;
    private final int fz;
    /** Gate axis: from the centre towards the walkway. */
    private final int gx;
    private final int gz;
    /** Axis of the bottom door: from the centre towards the walkway of the foot. */
    private final int bx;
    private final int bz;
    private final Leg[] top;
    private final Leg[] foot;
    private final int[] j5;
    private final int[] s6;

    /**
     * A straight walkway along a block axis, from (x0, z0) to (x1, z1) (one coordinate shared),
     * with no rails within {@code bare0} / {@code bare1} blocks of its start / end.
     */
    record Leg(int x0, int z0, int x1, int z1, int deck, int bare0, int bare1) {
        boolean alongX() {
            return z0 == z1;
        }

        int length() {
            return Math.abs(x1 - x0) + Math.abs(z1 - z0);
        }

        /** Signed distance along the leg from its start, or {@link Integer#MIN_VALUE} outside its strip. */
        int along(int x, int z) {
            int across = across(x, z);
            if (Math.abs(across) > HALF) {
                return Integer.MIN_VALUE;
            }
            int along = alongX() ? (x - x0) * sign(x1 - x0) : (z - z0) * sign(z1 - z0);
            if (along < -HALF || along > length() + HALF) {
                return Integer.MIN_VALUE;
            }
            return along;
        }

        private static int sign(int value) {
            return value < 0 ? -1 : 1;
        }

        /** Signed distance across the leg. */
        int across(int x, int z) {
            return alongX() ? z - z0 : x - x0;
        }
    }

    IdoFront(Frame frame, IntToDoubleFunction voidRadius) {
        double r = voidRadius.applyAsDouble(SEA_SURFACE) - FRONT_INSET;
        this.fx = frame.blockX(0.0, r);
        this.fz = frame.blockZ(0.0, r);
        double rj = voidRadius.applyAsDouble(DECK_FEET) + 2.0;
        this.j5 = new int[] {frame.blockX(0.0, rj), DECK_FEET, frame.blockZ(0.0, rj)};
        double rs = r + FOOT_RADIUS + FOOT_WALK;
        this.s6 = new int[] {frame.blockX(0.0, rs), FOOT_FEET, frame.blockZ(0.0, rs)};

        // Walkway J5 -> corner -> gate: of the two corners, the one that gives the longer last leg.
        int jx = j5[0];
        int jz = j5[2];
        boolean lastAlongZ = Math.abs(jz - fz) >= Math.abs(jx - fx);
        int cx = lastAlongZ ? fx : jx;
        int cz = lastAlongZ ? jz : fz;
        this.gx = lastAlongZ ? 0 : Integer.signum(cx - fx);
        this.gz = lastAlongZ ? Integer.signum(cz - fz) : 0;
        int gateX = fx + gx * (int) Math.ceil(WALL_INNER);
        int gateZ = fz + gz * (int) Math.ceil(WALL_INNER);
        this.top = new Leg[] {
                new Leg(jx, jz, cx, cz, DECK, 4, HALF + 1),
                new Leg(cx, cz, gateX, gateZ, DECK, HALF + 1, 0),
        };
        // Foot: centre -> corner -> S6.
        int sx = s6[0];
        int sz = s6[2];
        boolean firstAlongX = Math.abs(sx - fx) >= Math.abs(sz - fz);
        int mx = firstAlongX ? sx : fx;
        int mz = firstAlongX ? fz : sz;
        int ex = firstAlongX ? Integer.signum(sx - fx) : 0;
        int ez = firstAlongX ? 0 : Integer.signum(sz - fz);
        if (ex == 0 && ez == 0) {
            ex = gx;
            ez = gz;
        }
        this.bx = ex;
        this.bz = ez;
        int startX = fx + bx * (int) FOOT_RADIUS;
        int startZ = fz + bz * (int) FOOT_RADIUS;
        this.foot = new Leg[] {
                new Leg(startX, startZ, mx, mz, FOOT, 0, HALF + 1),
                new Leg(mx, mz, sx, sz, FOOT, HALF + 1, 4),
        };
    }

    /** Centre of the Front (and of the shaft): {x, z}. */
    public int[] centre() {
        return new int[] {fx, fz};
    }

    /** Landing J5 at the head of the walkway {x, d, z}. */
    public int[] landing() {
        return j5.clone();
    }

    /** Start S6 of the route of layers 6–7, at the end of the walkway of the foot {x, d, z}. */
    public int[] routeStart() {
        return s6.clone();
    }

    /** Gate axis {dx, dz} (from the centre towards the walkway). */
    public int[] gateAxis() {
        return new int[] {gx, gz};
    }

    /** Axis {dx, dz} of the door at the foot of the shaft. */
    public int[] footAxis() {
        return new int[] {bx, bz};
    }

    /** Lectern {x, d, z}: in the hall, beside the way from the tower door to the shaft. */
    public int[] lectern() {
        return local(4, 3, DECK_FEET);
    }

    /** Lever {x, d, z}: inside the cabin space, beside its door, on the glass wall. */
    public int[] lever() {
        return local(SHAFT - 1, -(SHAFT - 1), DECK - 2);
    }

    /** Direction {dx, dz} the lever points to (away from the glass wall that holds it). */
    public int[] leverFacing() {
        return new int[] {-gz, gx};
    }

    private int[] local(int u, int v, int d) {
        return new int[] {fx + u * gx - v * gz, d, fz + u * gz + v * gx};
    }

    /** Whether the block lies in the cabin space at the top of the shaft (where riders board). */
    public boolean inCabin(int x, int d, int z) {
        return Math.abs(x - fx) < SHAFT && Math.abs(z - fz) < SHAFT && d >= DECK - CABIN_HEIGHT && d < DECK;
    }

    /** Whether the block lies in the hall at the foot of the tower (a camp: spawn points hold there). */
    public boolean inHall(int x, int d, int z) {
        double rho = rho(x, z);
        return rho < TOWER_INNER && d < DECK && d >= DECK - HALL_CEILING + 1 && !inShaftColumn(x, z);
    }

    /** Whether the block is a solid part of the Front, its walkways, its columns or its shaft (unbreakable). */
    public boolean protects(int x, int d, int z) {
        Part part = at(x, d, z);
        return part != Part.NONE && part != Part.AIR;
    }

    private boolean inShaftColumn(int x, int z) {
        return Math.abs(x - fx) <= SHAFT && Math.abs(z - fz) <= SHAFT;
    }

    private double rho(int x, int z) {
        double dx = x - fx;
        double dz = z - fz;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** Conservative test: whether the Front may put something in the box (inclusive bounds). */
    public boolean mayTouch(int x0, int z0, int x1, int z1, int d0, int d1) {
        int reach = (int) Math.ceil(RADIUS) + 1;
        if (d1 >= DECK - ROOF_TOP && d0 <= SEA_FLOOR && x1 >= fx - reach && x0 <= fx + reach && z1 >= fz - reach && z0 <= fz + reach) {
            return true;
        }
        if (d1 >= DECK - ROOF_TOP && d0 <= FOOT + 1 && x1 >= fx - SHAFT && x0 <= fx + SHAFT && z1 >= fz - SHAFT && z0 <= fz + SHAFT) {
            return true;
        }
        int footReach = (int) Math.ceil(FOOT_RADIUS) + 1;
        if (d1 >= FOOT - 4 && d0 <= FOOT + 1 && x1 >= fx - footReach && x0 <= fx + footReach && z1 >= fz - footReach && z0 <= fz + footReach) {
            return true;
        }
        for (Leg leg : top) {
            if (legTouches(leg, x0, z0, x1, z1, d0, d1, DECK - 4, DECK + PILE_DEPTH)) {
                return true;
            }
        }
        for (Leg leg : foot) {
            if (legTouches(leg, x0, z0, x1, z1, d0, d1, FOOT - 4, FOOT + 1)) {
                return true;
            }
        }
        return false;
    }

    private static boolean legTouches(Leg leg, int x0, int z0, int x1, int z1, int d0, int d1, int top, int bottom) {
        if (d1 < top || d0 > bottom) {
            return false;
        }
        int lx0 = Math.min(leg.x0, leg.x1) - HALF;
        int lx1 = Math.max(leg.x0, leg.x1) + HALF;
        int lz0 = Math.min(leg.z0, leg.z1) - HALF;
        int lz1 = Math.max(leg.z0, leg.z1) + HALF;
        return x1 >= lx0 && x0 <= lx1 && z1 >= lz0 && z0 <= lz1;
    }

    /** What the Front puts at block (x, d, z). */
    public Part at(int x, int d, int z) {
        Part shaft = shaft(x, d, z);
        if (shaft != Part.NONE) {
            return shaft;
        }
        if (d >= DECK - ROOF_TOP && d <= SEA_FLOOR) {
            Part front = front(x, d, z);
            if (front != Part.NONE) {
                return front;
            }
        }
        if (d >= DECK - 4 && d <= DECK + PILE_DEPTH) {
            for (Leg leg : top) {
                Part part = leg(leg, x, d, z);
                if (part != Part.NONE) {
                    return part;
                }
            }
        }
        if (d >= FOOT - 4 && d <= FOOT + 1) {
            Part part = footPlatform(x, d, z);
            if (part != Part.NONE) {
                return part;
            }
            for (Leg leg : foot) {
                part = leg(leg, x, d, z);
                if (part != Part.NONE) {
                    return part;
                }
            }
        }
        return Part.NONE;
    }

    /** The elevator shaft, from the roof of the cabin space down to the floor of the foot. */
    private Part shaft(int x, int d, int z) {
        int dx = x - fx;
        int dz = z - fz;
        if (Math.abs(dx) > SHAFT || Math.abs(dz) > SHAFT || d < DECK - CABIN_HEIGHT - 1 || d > FOOT) {
            return Part.NONE;
        }
        int u = dx * gx + dz * gz;
        int v = -dx * gz + dz * gx;
        boolean ring = Math.abs(dx) == SHAFT || Math.abs(dz) == SHAFT;
        boolean corner = Math.abs(dx) == SHAFT && Math.abs(dz) == SHAFT;
        if (d == DECK - CABIN_HEIGHT - 1) {
            return corner ? Part.FRAME : Part.GLASS;
        }
        if (d < DECK) {
            // Cabin space: glass walls, open on the gate side, the lever inside beside the door.
            if (!ring) {
                return d == DECK - 2 && u == SHAFT - 1 && v == -(SHAFT - 1) ? Part.LEVER : Part.AIR;
            }
            if (corner) {
                return Part.FRAME;
            }
            return u == SHAFT ? Part.AIR : Part.GLASS;
        }
        if (d == DECK) {
            return ring ? Part.FRAME : Part.CABIN_FLOOR;
        }
        if (d == FOOT) {
            return ring ? Part.FRAME : Part.FLOOR;
        }
        if (!ring) {
            return Part.AIR;
        }
        if (corner || d <= DECK + PLATFORM_ROWS - 1) {
            return Part.FRAME;
        }
        if (d >= FOOT - CABIN_HEIGHT) {
            // Door at the foot, towards the walkway of the foot.
            int ub = dx * bx + dz * bz;
            return ub == SHAFT ? Part.AIR : Part.GLASS;
        }
        return Part.GLASS;
    }

    /** Platform, wall, tower, columns. */
    private Part front(int x, int d, int z) {
        double rho = rho(x, z);
        if (rho > RADIUS + 0.5) {
            return Part.NONE;
        }
        int h = DECK - d;
        int dx = x - fx;
        int dz = z - fz;
        int u = dx * gx + dz * gz;
        int v = -dx * gz + dz * gx;
        if (h <= 0 && h > -PLATFORM_ROWS) {
            if (h == 0 && rho > 25.5 && rho < 26.5 && Math.floorMod(Math.round(Math.toDegrees(Math.atan2(dz, dx))), 30) < 4) {
                return Part.LIGHT;
            }
            return Part.FLOOR;
        }
        if (h <= -PLATFORM_ROWS) {
            for (int k = 0; k < COLUMNS; k++) {
                double angle = Math.PI * 2.0 * k / COLUMNS + Math.PI / COLUMNS;
                double cx = COLUMN_RING * Math.cos(angle);
                double cz = COLUMN_RING * Math.sin(angle);
                double ex = dx - cx;
                double ez = dz - cz;
                if (ex * ex + ez * ez <= COLUMN_RADIUS * COLUMN_RADIUS) {
                    return Part.COLUMN;
                }
            }
            return Part.NONE;
        }
        // Above the deck.
        if (rho >= WALL_INNER) {
            if (u > 0 && Math.abs(v) <= HALF && h <= 4) {
                // Gate, where the walkway comes in.
                return Part.AIR;
            }
            if (h <= WALL_HEIGHT - 1) {
                return Part.WALL;
            }
            if (h == WALL_HEIGHT) {
                long slot = Math.round(Math.toDegrees(Math.atan2(dz, dx)) / 6.0);
                return (slot & 1) == 0 ? Part.WALL : Part.NONE;
            }
            return Part.NONE;
        }
        if (rho < TOWER_OUTER) {
            if (inShaftColumn(x, z) && h <= CABIN_HEIGHT + 1) {
                return Part.NONE;
            }
            if (h < HALL_CEILING) {
                if (rho >= TOWER_INNER) {
                    // Tower door towards the gate.
                    return u > 0 && Math.abs(v) <= 1 && h <= 3 ? Part.AIR : Part.WALL;
                }
                return hall(u, v, h);
            }
            if (h == HALL_CEILING) {
                return Part.WALL;
            }
            if (h <= TOWER_TOP) {
                if (rho >= TOWER_INNER && Math.floorMod(h, 11) >= 5 && Math.floorMod(h, 11) <= 6) {
                    long slot = Math.round(Math.toDegrees(Math.atan2(dz, dx)) / 15.0);
                    if ((slot & 3) == 0) {
                        return Part.WINDOW;
                    }
                }
                return Part.TOWER;
            }
            return rho <= TOWER_OUTER - (h - TOWER_TOP) ? Part.ROOF : Part.NONE;
        }
        return Part.NONE;
    }

    /** Inside the hall of the tower (around the shaft), rows h = 1..7. */
    private Part hall(int u, int v, int h) {
        if (h == 1 && u == 4 && v == 3) {
            return Part.LECTERN;
        }
        if (h == 1 && u == -4 && v == 2) {
            return Part.WORKBENCH;
        }
        if (h == HALL_CEILING - 1 && ((u == 0 && Math.abs(v) == 4) || (v == 0 && u == -4))) {
            return Part.HANGING_LANTERN;
        }
        return Part.AIR;
    }

    /** Platform at the foot of the shaft. */
    private Part footPlatform(int x, int d, int z) {
        if (d != FOOT && d != FOOT + 1) {
            if (d < FOOT && rho(x, z) <= FOOT_RADIUS + 0.5 && !inShaftColumn(x, z)) {
                double rho = rho(x, z);
                int dx = x - fx;
                int dz = z - fz;
                boolean exit = dx * bx + dz * bz > 0 && Math.abs(-dx * bz + dz * bx) <= HALF;
                if (d == FOOT - 1 && rho > FOOT_RADIUS - 0.5 && !exit) {
                    return Part.RAIL;
                }
                return Part.AIR;
            }
            return Part.NONE;
        }
        double rho = rho(x, z);
        if (rho > FOOT_RADIUS + 0.5) {
            return Part.NONE;
        }
        if (d == FOOT && rho > 3.5 && rho < 4.5 && ((x - fx) == 0 || (z - fz) == 0)) {
            return Part.LIGHT;
        }
        return Part.FLOOR;
    }

    /** A walkway leg: deck, headroom, rails, lanterns, piles. */
    private Part leg(Leg leg, int x, int d, int z) {
        int along = leg.along(x, z);
        if (along == Integer.MIN_VALUE) {
            return Part.NONE;
        }
        int across = leg.across(x, z);
        int h = leg.deck() - d;
        boolean edge = Math.abs(across) == HALF;
        boolean railed = along >= leg.bare0() && along <= leg.length() - leg.bare1();
        if (h == 0) {
            return Part.DECK;
        }
        if (h >= 1 && h <= 4) {
            if (edge && railed && h == 1) {
                return Part.RAIL;
            }
            if (edge && railed && h == 2 && Math.floorMod(along, LANTERN_SPACING) == LANTERN_SPACING / 2) {
                return Part.POST_LANTERN;
            }
            return Part.AIR;
        }
        if (h < 0 && leg.deck() == DECK && edge && railed && Math.floorMod(along, PILE_SPACING) == 0) {
            return Part.PILE;
        }
        return Part.NONE;
    }
}
