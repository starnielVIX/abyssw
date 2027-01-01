package fr.abysse.worldgen.shape;

/**
 * PURE JAVA: the wreck of a pirate ship in the Great Fault, at d {@link FaultNetwork#SHIP_DEPTH}. An explorers' ship of
 * old that rammed the wall stern first and stuck there: 84 blocks long, its stern half driven into the rock (the hull
 * below the deck buried, the captain's cabin in a vault of the stone), its bow half jutting out over the void at an
 * angle to the wall, with its bowsprit, as the wrecks seen on the wall from above. Listing a little; three masts (one
 * broken), torn black sails, a hold under a hatch with a ladder. The vault over the stern half runs out through the
 * face where the ship went in; two ledges of rock run along the buried half, one each side, where the tunnels of the
 * network come in; the seed chooses the angle and on which side of the axis the bow swings.
 *
 * <p>Local frame: {@code u} along the ship ({@code u·bow} towards the bow, i.e. out into the void), {@code v} across it,
 * {@code h} up from the deck ({@code h = 0} is the row of the deck planks, one stands at {@code h = 1}, i.e.
 * d = {@link FaultNetwork#SHIP_DEPTH}).
 */
public final class FaultShip {
    /** Block codes of {@link #block}. */
    public static final int NONE = 0;
    public static final int AIR = 1;
    public static final int HULL = 2;
    public static final int DECK = 3;
    public static final int MAST = 4;
    public static final int SAIL = 5;
    public static final int RAIL = 6;
    public static final int CABIN = 7;
    public static final int DOOR_LOW = 8;
    public static final int DOOR_HIGH = 9;
    public static final int CHEST = 10;
    public static final int LANTERN = 11;
    public static final int LADDER = 12;
    public static final int BARREL = 13;
    public static final int COBWEB = 14;
    public static final int KEEL = 15;

    static final double HALF_LENGTH = 42.0;
    private static final double BEAM = 8.5;
    private static final double DRAUGHT = 7.5;
    /** List towards the wall, radians. */
    private static final double LIST = Math.toRadians(8.0);
    /** Reach of the wreck along its axis (the bowsprit included). */
    static final double END = 56.0;
    /** Half width of the vault over the buried half. */
    private static final double VAULT = 19.0;
    private static final double[] MASTS = {-22.0, 0.0, 21.0};
    private static final int[] MAST_TOPS = {20, 28, 11};

    private final long seed;
    /** Middle of the deck (world), unit vectors along (t, t·bow towards the bow) and across (n) the ship. */
    final double cx;
    final double cz;
    final double tx;
    final double tz;
    final double nx;
    final double nz;
    /** Along the wall, towards growing angles (to tell the two ledges apart). */
    private final double wx;
    private final double wz;
    /** +1 or −1: which way the bow points along u. */
    final int bow;
    public final int deckRow;
    public final int x0;
    public final int x1;
    public final int z0;
    public final int z1;
    public final int dLo;
    public final int dHi;

    FaultShip(long seed, Frame frame, double angle, double radius, int bow) {
        this.seed = seed;
        this.cx = frame.x(angle, radius);
        this.cz = frame.z(angle, radius);
        double a = frame.theta0() + angle;
        // Into the rock (outwards from the centre of the Abyss) and along the wall.
        double ix = Math.cos(a);
        double iz = Math.sin(a);
        this.wx = -iz;
        this.wz = ix;
        // The bow points out of the wall, 22–38° off the straight line out, swung to one side or the other.
        double swing = Math.toRadians(22.0 + new java.util.SplittableRandom(seed ^ 0x53484950L).nextDouble() * 16.0);
        double ax = -ix * Math.cos(swing) + bow * wx * Math.sin(swing);
        double az = -iz * Math.cos(swing) + bow * wz * Math.sin(swing);
        this.tx = ax * bow;
        this.tz = az * bow;
        this.nx = tz;
        this.nz = -tx;
        this.bow = bow;
        this.deckRow = FaultNetwork.SHIP_DEPTH + 1;
        double reach = END + 24.0;
        this.x0 = (int) Math.floor(cx - reach);
        this.x1 = (int) Math.ceil(cx + reach);
        this.z0 = (int) Math.floor(cz - reach);
        this.z1 = (int) Math.ceil(cz + reach);
        this.dLo = deckRow - 36;
        this.dHi = deckRow + 12;
        double[] door = point(-28.0 * bow, 0.0);
        this.doorU = u((int) Math.floor(door[0]), (int) Math.floor(door[1])) * bow;
    }

    /** u (towards the bow) of the middle of the door block: the front wall of the cabin runs through it. */
    private final double doorU;

    /**
     * Whether (x, z) is the one block holding the local point (u towards the bow, v): single-block things (masts, the
     * ladder, the door, the chest, lanterns) are pinned to a block, since a thin band across a slanting axis can miss
     * every block.
     */
    private boolean pin(int x, int z, double u, double v) {
        double[] p = point(u * bow, v);
        return x == (int) Math.floor(p[0]) && z == (int) Math.floor(p[1]);
    }

    double u(int x, int z) {
        return (x + 0.5 - cx) * tx + (z + 0.5 - cz) * tz;
    }

    double v(int x, int z) {
        return (x + 0.5 - cx) * nx + (z + 0.5 - cz) * nz;
    }

    /** Middle of the deck (world {x, z}). */
    public double[] centre() {
        return new double[] {cx, cz};
    }

    /** World point of the local (u, v) at the deck: {x, z}. */
    double[] point(double u, double v) {
        return new double[] {cx + u * tx + v * nx, cz + u * tz + v * nz};
    }

    /**
     * Where a tunnel comes in, on the ledge beside the buried half ({x, z}, feet at d {@link FaultNetwork#SHIP_DEPTH}):
     * side +1 is the ledge further along growing angles, −1 the other.
     */
    double[] landing(int side) {
        double[] p = point(-22.0 * bow, BEAM + 5.0);
        double[] q = point(-22.0 * bow, -(BEAM + 5.0));
        double dp = (p[0] - cx) * wx + (p[1] - cz) * wz;
        double dq = (q[0] - cx) * wx + (q[1] - cz) * wz;
        return side * dp >= side * dq ? p : q;
    }

    boolean contains(int x, int d, int z) {
        return x >= x0 && x <= x1 && z >= z0 && z <= z1 && d >= dLo && d <= dHi;
    }

    private static double beam(double u) {
        double t = Math.abs(u) / HALF_LENGTH;
        return t >= 1 ? 0 : BEAM * Math.pow(1 - t * t, 0.35);
    }

    private static double draught(double u) {
        double t = Math.abs(u) / HALF_LENGTH;
        return t >= 1 ? 0 : DRAUGHT * (1 - t * t * t);
    }

    /**
     * The cavern of the wreck, for the network: 1 = air, 2 = rock floor (the ledges beside the buried half), 0 = not the
     * cavern. A vault over the deck from the stern out through the face of the wall (its mouth), a gash round the hull
     * of the fore half so that it stands free wherever the wall bulges; the hull of the stern half stays in the rock.
     */
    int cavern(int x, int d, int z) {
        double ua = u(x, z) * bow;
        if (ua < -HALF_LENGTH - 7 || ua > END + 24) {
            return 0;
        }
        double v = v(x, z);
        if (Math.abs(v) > VAULT + 6) {
            return 0;
        }
        int h = deckRow - d;
        // The vault closes round the stern; it grows taller towards the mouth.
        double back = -HALF_LENGTH - 2.0;
        double shrink = ua >= back ? 1.0 : Math.sqrt(Math.max(0, 1 - Math.pow((ua - back) / 5.0, 2)));
        double rh = 15.0 + Math.max(0, Math.min(10.0, (ua + 20.0) * 0.4));
        double ch = rh * 0.55;
        double ev = v / Math.max(VAULT * shrink, 1.0);
        double eh = (h - ch) / (rh * Math.max(shrink, 0.3));
        double rough = FaultCaves.lattice(seed + 11, x, d, z, 6, 5) * 0.32 + FaultCaves.lattice(seed + 12, x, d, z, 3, 3) * 0.12;
        if (h >= 1 && shrink > 0 && ev * ev + eh * eh <= 1.0 + rough) {
            return 1;
        }
        // The fore half stands free down to its keel.
        if (ua > -4 && Math.abs(v) <= BEAM + 3 && h <= 0 && h >= -(int) Math.ceil(DRAUGHT + 2.0)) {
            return 1;
        }
        // The ledges beside the buried half: a row of rock floor under the vault.
        if (h == 0 && ua <= -2 && ua >= back && Math.abs(v) <= BEAM + 8) {
            return 2;
        }
        return 0;
    }

    private long hash(int x, int d, int z) {
        return AbyssNoise.mix(seed + x * 0x9E3779B97F4A7C15L + d * 0xC2B2AE3D27D4EB4FL + z * 0x165667B19E3779F9L);
    }

    /** What the wreck puts at (x, d, z) (codes above), {@link #NONE} where it leaves the terrain alone. */
    public int block(int x, int d, int z) {
        if (!contains(x, d, z)) {
            return NONE;
        }
        double u0 = u(x, z);
        double v0 = v(x, z);
        int row = deckRow - d;
        // The list: the ship leans towards the wall (turn v and h about the keel line).
        double v = v0 * Math.cos(LIST) + row * Math.sin(LIST);
        double h = -v0 * Math.sin(LIST) + row * Math.cos(LIST);
        double u = u0 * bow;
        double au = Math.abs(u);
        long hash = hash(x, d, z);
        // Bowsprit over the void, rising ahead of the bow.
        if (u > HALF_LENGTH - 2 && u < HALF_LENGTH + 11 && Math.abs(v) < 0.6 && Math.abs(h - (2 + (u - HALF_LENGTH) * 0.35)) < 0.6) {
            return RAIL;
        }
        if (au > HALF_LENGTH) {
            return NONE;
        }
        double b = beam(u);
        double k = draught(u);
        for (int m = 0; m < MASTS.length; m++) {
            if (pin(x, z, MASTS[m], 0.0) && h > -k + 1 && h <= MAST_TOPS[m]) {
                return MAST;
            }
            // Torn sails in front of each whole mast, yards at the top.
            if (m != 2 && Math.abs(u - (MASTS[m] + 1.0)) < 0.55 && Math.abs(v) <= 6.5 && h >= 7 && h <= MAST_TOPS[m] - 3) {
                boolean torn = ((hash >>> 20) & 7) < 2 || h < 9 && ((hash >>> 30) & 1) == 0;
                double ragged = 6.5 - Math.abs(FaultCaves.lattice(seed + m, x, d, z, 3, 3)) * 3.0;
                return !torn && Math.abs(v) <= ragged ? SAIL : NONE;
            }
        }
        if (h < -k - 0.5 || h > 7.5) {
            return NONE;
        }
        // Below the deck: the hull, the hold, the lower deck, the ladder under the hatch.
        if (h < -0.5) {
            double width = b * Math.sqrt(Math.max(0, 1 - Math.pow(h / Math.max(k, 0.5), 2)));
            if (Math.abs(v) > width) {
                return NONE;
            }
            if (Math.abs(v) > width - 1.2 || h < -k + 1.2) {
                // A keel of dark wood, and gaps stove in on the rock side where she struck.
                boolean stove = v < -2 && u > -4 && FaultCaves.lattice(seed + 7, x, d, z, 5, 4) > 0.45;
                return stove ? COBWEB : h < -k + 1.2 ? KEEL : HULL;
            }
            if (pin(x, z, -4.0, 0.0) && h > -4.5) {
                return LADDER;
            }
            if (Math.round(h) == -4) {
                return DECK;
            }
            if (Math.round(h) == -3 && ((hash >>> 12) & 31) == 0) {
                return BARREL;
            }
            if (Math.round(h) == -1 && ((hash >>> 12) & 63) == 1) {
                return COBWEB;
            }
            return AIR;
        }
        // The deck, with the hatch.
        if (h <= 0.5) {
            if (Math.abs(v) > b) {
                return NONE;
            }
            if (u > -6 && u < -2 && Math.abs(v) < 1.6) {
                return pin(x, z, -4.0, 0.0) ? LADDER : AIR;
            }
            return DECK;
        }
        // The captain's cabin at the stern.
        if (u < doorU + 0.5 && u > -HALF_LENGTH + 2 && Math.abs(v) <= b - 0.6) {
            boolean door = pin(x, z, -28.0, 0.0);
            boolean wall = door || u > doorU - 0.5 || u < -HALF_LENGTH + 3 || Math.abs(v) > b - 1.6;
            int hr = (int) Math.round(h);
            if (hr >= 6) {
                return hr == 6 ? CABIN : NONE;
            }
            if (wall) {
                if (door && hr <= 2) {
                    return hr == 1 ? DOOR_LOW : DOOR_HIGH;
                }
                return CABIN;
            }
            if (hr == 1 && pin(x, z, -36.0, 0.0)) {
                return CHEST;
            }
            if (hr == 5 && pin(x, z, -32.0, 0.0)) {
                return LANTERN;
            }
            return AIR;
        }
        // Bulwarks: a rail round the deck; air above the deck inside it.
        if (Math.abs(v) > b) {
            return NONE;
        }
        if (Math.round(h) == 1 && Math.abs(v) > b - 1.0) {
            // Gangways on both sides of the buried half, where the ledges run along the hull; elsewhere a broken rail.
            boolean gangway = Math.abs(u + 12.0) < 1.6 || Math.abs(u + 22.0) < 1.6;
            return gangway || ((hash >>> 40) & 7) == 0 ? AIR : RAIL;
        }
        if (Math.round(h) == 1 && ((hash >>> 12) & 127) == 3) {
            return BARREL;
        }
        if (Math.round(h) == 2 && (pin(x, z, 10.0, 0.0) || pin(x, z, -12.0, 0.0))) {
            return LANTERN;
        }
        return AIR;
    }

    /** The captain's chest (world {x, d, z}): the rewards. */
    public int[] chest() {
        return find(CHEST);
    }

    /** The two blocks of the cabin door (world {x, d, z} of the lower one). */
    public int[] door() {
        return find(DOOR_LOW);
    }

    private int[] found;
    private int[] foundDoor;

    private synchronized int[] find(int code) {
        if (code == CHEST && found != null) {
            return found;
        }
        if (code == DOOR_LOW && foundDoor != null) {
            return foundDoor;
        }
        double[] p = point(code == CHEST ? -36.0 * bow : -28.0 * bow, 0.0);
        int px = (int) Math.floor(p[0]);
        int pz = (int) Math.floor(p[1]);
        for (int r = 0; r <= 3; r++) {
            for (int x = px - r; x <= px + r; x++) {
                for (int z = pz - r; z <= pz + r; z++) {
                    for (int d = deckRow - 3; d <= deckRow + 2; d++) {
                        if (block(x, d, z) == code) {
                            int[] at = {x, d, z};
                            if (code == CHEST) {
                                found = at;
                            } else {
                                foundDoor = at;
                            }
                            return at;
                        }
                    }
                }
            }
        }
        return null;
    }

    /** Whether (x, d, z) is on the wreck or in its cavern (for the boss and its music). */
    public boolean aboard(double x, double d, double z) {
        int bx = (int) Math.floor(x);
        int bz = (int) Math.floor(z);
        double ua = u(bx, bz) * bow;
        return ua >= -HALF_LENGTH - 7 && ua <= END && Math.abs(v(bx, bz)) <= VAULT + 3 && d <= deckRow + 10 && d >= deckRow - 30;
    }

    /** Along vector (which way the bow points), for the door and stairs facing: {tx·bow, tz·bow}. */
    public double[] along() {
        return new double[] {tx * bow, tz * bow};
    }
}
