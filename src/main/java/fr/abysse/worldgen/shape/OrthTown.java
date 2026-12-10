package fr.abysse.worldgen.shape;

import fr.abysse.worldgen.shape.OrthBuildings.Kind;
import fr.abysse.worldgen.shape.OrthBuildings.Lot;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Orth, the town of the divers, on the island ring where it hangs on the inner cliff: four tiers
 * stepping down to the edge of the Abyss like an amphitheatre (the lowest one is cut into the
 * cliff top), with the guild facing a platform jutting over the void, the relic market, the museum,
 * the forge, the inn, the orphanage and houses; stairs between the tiers; an avenue to the coast
 * along two windmills, ending at the harbour and its pier.
 * <p>
 * Pure Java. The plan is made once per world from the shape and the height of the vanilla ground
 * (a function the generator provides), then the writer copies it into every chunk it touches. It
 * holds every block the town decides ({@link #code}), the ground of every column ({@link #ground})
 * and, around the town, the slopes that blend it into the land ({@link #MARGIN}).
 */
public final class OrthTown {
    /** First block above the sea (overworld sea level). */
    public static final int SEA = 63;
    public static final int TIERS = 4;
    /** Height between two tiers. */
    public static final int RISE = 5;
    /** Depth of a tier, from the edge of the one below to the foot of the one above. */
    public static final int BAND = 18;
    /** Width of the cuts and fills that blend the town into the land. */
    public static final int MARGIN = 20;
    /** Depths the town may touch (its cuts above, its foundations below). */
    static final int D_TOP = -70;
    static final int D_BOTTOM = 24;

    public static final int NONE = 0;
    /** Ground of the town: the plan decides everything from its foundations up. */
    public static final int TOWN = 1;
    /** Open void of the Abyss within the town (the platform juts there). */
    public static final int OPEN = 2;
    /** Blending slope around the town. */
    public static final int SLOPE = 3;
    /** Deck of the pier over the sea: nothing filled under it but its piles. */
    public static final int PIER = 4;

    private static final int[] DX = OrthBuildings.DX;
    private static final int[] DZ = OrthBuildings.DZ;

    /** Height of the vanilla ground: the first free block above it (water counts as free). */
    @FunctionalInterface
    public interface Ground {
        int height(int x, int z);
    }

    /** A citizen's places: feet at work and at rest. */
    public record Spot(String role, int[] work, int[] home) {
    }

    private final AbyssShape shape;
    private final long seed;
    private final double theta;
    /** Outward direction of the avenue (0 north, 1 east, 2 south, 3 west). */
    private final int axis;
    private final double halfAngle;
    private final double r0;
    private final double cx;
    private final double cz;
    private final int y0;
    private final int yLo;
    private final int yHi;

    // Columns.
    private final int gx0;
    private final int gz0;
    private final int gw;
    private final int gh;
    private final short[] ground;
    private final byte[] kind;
    private final byte[] tier;
    private final short[] near;
    private final byte[] distance;
    /** Code filled under a column below its foundations (piles of the pier). */
    private final short[] fill;
    private final boolean[] row;

    private final Map<Long, short[]> voxels = new HashMap<>();
    private final List<Lot> lots = new ArrayList<>();
    private final List<int[]> reserved = new ArrayList<>();
    private final List<Spot> spots = new ArrayList<>();
    private final List<int[]> frames = new ArrayList<>();

    // The avenue.
    private final int ox;
    private final int oz;
    private final int roadLength;
    private final int[] road;

    private int[] plaza;
    private int[] platformEnd;
    private int[] pierEnd;

    public OrthTown(long seed, AbyssShape shape, AbyssWaterfalls waterfalls, Ground ground) {
        this.shape = shape;
        this.seed = seed;
        this.cx = shape.location().centerX();
        this.cz = shape.location().centerZ();
        this.r0 = shape.voidRadius(0) + AbyssShape.WALL_AMPLITUDE;
        double[] chosen = chooseAngle(shape, waterfalls, r0);
        this.theta = chosen[0];
        this.halfAngle = Math.max(36.0 / r0, Math.min(chosen[1] - (MARGIN + 12.0) / r0, 72.0 / r0));
        this.axis = cardinal(theta);

        // Height of the upper tier: the median ground where it stands.
        int[] samples = new int[7];
        for (int n = 0; n < samples.length; n++) {
            double phi = halfAngle * (n - 3) / 3.5;
            double r = r0 + BAND * TIERS - 9;
            samples[n] = ground.height(px(r, phi), pz(r, phi)) - 1;
        }
        Arrays.sort(samples);
        int upper = Math.max(SEA + 9, Math.min(SEA + 37, samples[samples.length / 2]));
        this.y0 = upper - RISE * (TIERS - 1);

        // The avenue: from the top of the upper tier to the coast.
        double rEnd = r0 + BAND * TIERS;
        this.ox = px(rEnd, 0.0);
        this.oz = pz(rEnd, 0.0);
        int maxLength = 460;
        int length = maxLength;
        int[] terrain = new int[maxLength + 1];
        for (int a = 0; a <= maxLength; a += 2) {
            int x = ox + a * DX[axis];
            int z = oz + a * DZ[axis];
            int t = ground.height(x, z) - 1;
            terrain[a] = t;
            if (a > 0) {
                terrain[a - 1] = (t + terrain[a - 2]) / 2;
            }
            double r = Math.hypot(x - cx, z - cz);
            if (a >= 40 && t < SEA - 2 && r >= shape.ring().cliff(Math.atan2(z - cz, x - cx)) - 150.0 * shape.scale() && openWater(ground, x, z)) {
                length = a;
                break;
            }
        }
        this.roadLength = length;
        this.road = profile(terrain, length, 2 * upper);

        // Bounds of everything, then the columns.
        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (int n = 0; n <= 16; n++) {
            double phi = -halfAngle + 2 * halfAngle * n / 16.0;
            for (double r : new double[] {r0 - 2 * AbyssShape.WALL_AMPLITUDE - 4, rEnd}) {
                minX = Math.min(minX, px(r, phi));
                maxX = Math.max(maxX, px(r, phi));
                minZ = Math.min(minZ, pz(r, phi));
                maxZ = Math.max(maxZ, pz(r, phi));
            }
        }
        int far = length + 26;
        for (int s : new int[] {-16, 16}) {
            int x = ox + far * DX[axis] + s * DX[(axis + 1) & 3];
            int z = oz + far * DZ[axis] + s * DZ[(axis + 1) & 3];
            minX = Math.min(minX, Math.min(x, ox - 16));
            maxX = Math.max(maxX, Math.max(x, ox + 16));
            minZ = Math.min(minZ, Math.min(z, oz - 16));
            maxZ = Math.max(maxZ, Math.max(z, oz + 16));
        }
        this.gx0 = minX - MARGIN - 4;
        this.gz0 = minZ - MARGIN - 4;
        this.gw = maxX - minX + 2 * MARGIN + 9;
        this.gh = maxZ - minZ + 2 * MARGIN + 9;
        int cells = gw * gh;
        this.ground = new short[cells];
        this.kind = new byte[cells];
        this.tier = new byte[cells];
        this.near = new short[cells];
        this.distance = new byte[cells];
        this.fill = new short[cells];
        this.row = new boolean[cells];
        int top = upper;
        for (int a = 0; a <= length; a++) {
            top = Math.max(top, road[a] >> 1);
        }
        this.yLo = Math.min(y0, SEA) - 16;
        this.yHi = top + 26;

        Canvas canvas = new Canvas();
        classifyTiers();
        alleys();
        avenue(ground, canvas);
        surfaces(canvas);
        buildings(canvas);
        avenueLots(canvas);
        for (Lot lot : lots) {
            OrthBuildings.draw(canvas, lot);
            if (lot.kind.role != null && spots.stream().noneMatch(spot -> spot.role().equals(lot.kind.role))) {
                spots.add(new Spot(lot.kind.role, lot.work, lot.home));
            }
            frames.addAll(lot.frames);
        }
        gardens(canvas);
        footbridges(canvas);
        faces(canvas);
        platform(canvas);
        lamps(canvas);
        pier(ground, canvas);
        slopes();
    }

    /** Whether the pier starting after (x, z) would stand over water all along, head included. */
    private boolean openWater(Ground ground, int x, int z) {
        int side = (axis + 1) & 3;
        for (int a = 1; a <= 24; a++) {
            for (int l = -4; l <= 4; l += 4) {
                int px = x + a * DX[axis] + l * DX[side];
                int pz = z + a * DZ[axis] + l * DZ[side];
                if (ground.height(px, pz) - 1 >= SEA - 1) {
                    return false;
                }
            }
        }
        return true;
    }

    // ------------------------------------------------------------------------------- placement

    /** Angle of the town (and its clearance from the routes): far from the routes, near a cardinal direction. */
    private static double[] chooseAngle(AbyssShape shape, AbyssWaterfalls waterfalls, double r0) {
        double best = -1.0;
        double bestTheta = 0.0;
        double bestClearance = 0.0;
        for (int c = 0; c < 4; c++) {
            for (int off : new int[] {0, 4, -4, 8, -8, 12, -12, 16, -16, 20, -20}) {
                double theta = Math.toRadians(c * 90 + off);
                double clearance = shape.routes().clearance(theta, D_TOP, D_BOTTOM);
                for (AbyssWaterfalls.Waterfall fall : waterfalls.all()) {
                    double a = Math.atan2(fall.pz() - shape.location().centerZ(), fall.px() - shape.location().centerX());
                    clearance = Math.min(clearance, Math.abs(RoutePiece.wrap(a - theta)) - 6.0 / r0);
                }
                // Enough room for the widest town first, then the smallest skew, then the most room.
                double needed = (72.0 + MARGIN + 12.0) / r0;
                double score = (clearance >= needed ? 10.0 : 0.0) - Math.toRadians(Math.abs(off)) * 0.5 + Math.min(clearance, needed) * 2.0;
                if (score > best) {
                    best = score;
                    bestTheta = theta;
                    bestClearance = clearance;
                }
            }
        }
        return new double[] {bestTheta, bestClearance};
    }

    /** Nearest cardinal direction of an angle (atan2 convention: 0 east, π/2 south). */
    static int cardinal(double angle) {
        int quarter = (int) Math.floorMod(Math.round(angle / (Math.PI / 2)), 4L);
        return (quarter + 1) & 3;
    }

    private int px(double r, double phi) {
        return (int) Math.round(cx + r * Math.cos(theta + phi));
    }

    private int pz(double r, double phi) {
        return (int) Math.round(cz + r * Math.sin(theta + phi));
    }

    private double radius(int x, int z) {
        return Math.hypot(x + 0.5 - cx, z + 0.5 - cz);
    }

    private double phi(int x, int z) {
        return RoutePiece.wrap(Math.atan2(z + 0.5 - cz, x + 0.5 - cx) - theta);
    }

    /** Floor of a tier. */
    public int tierFloor(int t) {
        return y0 + RISE * t;
    }

    /** Smooth profile of the avenue in half blocks: at most half a block of rise per block, from the upper tier to the sea. */
    private static int[] profile(int[] terrain, int length, int start) {
        int[] h = new int[length + 1];
        h[0] = start;
        for (int a = 1; a <= length; a++) {
            int target = Math.max(2 * SEA, 2 * terrain[a]);
            h[a] = Math.max(h[a - 1] - 1, Math.min(h[a - 1] + 1, target));
        }
        h[length] = 2 * SEA;
        for (int a = length - 1; a >= 1; a--) {
            h[a] = Math.max(h[a + 1] - 1, Math.min(h[a + 1] + 1, h[a]));
        }
        return h;
    }

    // ------------------------------------------------------------------------------- columns

    private int index(int x, int z) {
        int gx = x - gx0;
        int gz = z - gz0;
        return gx < 0 || gz < 0 || gx >= gw || gz >= gh ? -1 : gz * gw + gx;
    }

    private void setGround(int x, int z, int y, int k) {
        int i = index(x, z);
        if (i >= 0) {
            ground[i] = (short) y;
            kind[i] = (byte) k;
        }
    }

    private int bandStart(int t) {
        return t == 0 ? Integer.MIN_VALUE : BAND * t;
    }

    /** The tiers: rings of the island between the edge and the avenue, the lowest one cut down to the cliff top. */
    private void classifyTiers() {
        int d0 = 64 - y0;
        for (int gz = 0; gz < gh; gz++) {
            for (int gx = 0; gx < gw; gx++) {
                int x = gx0 + gx;
                int z = gz0 + gz;
                double phi = phi(x, z);
                double rho = radius(x, z) - r0;
                if (Math.abs(phi) > halfAngle || rho >= BAND * TIERS || rho < -2 * AbyssShape.WALL_AMPLITUDE - 4) {
                    continue;
                }
                int t = rho < BAND ? 0 : (int) (rho / BAND);
                int i = gz * gw + gx;
                tier[i] = (byte) t;
                if (t == 0 && voidAt(x, z, d0)) {
                    kind[i] = OPEN;
                    ground[i] = (short) y0;
                    continue;
                }
                kind[i] = TOWN;
                ground[i] = (short) tierFloor(t);
            }
        }
    }

    /** Whether the Abyss is open at the floor of the lowest tier or just under it. */
    private boolean voidAt(int x, int z, int d0) {
        for (int d = d0 - 1; d <= d0 + 3; d++) {
            if (shape.sample(x, d, z) == AbyssShape.Material.VOID) {
                return true;
            }
        }
        return false;
    }

    /** Stairs from each tier down to the one below: a trench through the row of houses. */
    private void alleys() {
        for (int t = 1; t < TIERS; t++) {
            double[] at = t == 1 ? new double[] {-0.55, 0.55} : new double[] {-0.55, 0.0, 0.55};
            for (double f : at) {
                double phi = f * halfAngle;
                double r = r0 + BAND * t;
                int dir = cardinal(theta + phi);
                int side = (dir + 1) & 3;
                int sx = px(r, phi);
                int sz = pz(r, phi);
                int floorLow = tierFloor(t - 1);
                for (int a = -1; a <= 12; a++) {
                    for (int l = -2; l <= 2; l++) {
                        int x = sx + a * DX[dir] + l * DX[side];
                        int z = sz + a * DZ[dir] + l * DZ[side];
                        int i = index(x, z);
                        if (i < 0 || kind[i] != TOWN) {
                            continue;
                        }
                        if (Math.abs(l) <= 1) {
                            int y = floorLow + Math.max(0, Math.min(RISE, a - 1));
                            if (a < 0) {
                                y = floorLow;
                            }
                            ground[i] = (short) Math.min(ground[i], y);
                        }
                    }
                }
                reserved.add(rect(sx, sz, dir, side, -1, 13, -3, 3));
                stairs.add(new int[] {sx, sz, dir, floorLow});
            }
        }
    }

    private final List<int[]> stairs = new ArrayList<>();

    private static int[] rect(int sx, int sz, int dir, int side, int a0, int a1, int l0, int l1) {
        int xa = sx + a0 * DX[dir] + l0 * DX[side];
        int xb = sx + a1 * DX[dir] + l1 * DX[side];
        int za = sz + a0 * DZ[dir] + l0 * DZ[side];
        int zb = sz + a1 * DZ[dir] + l1 * DZ[side];
        return new int[] {Math.min(xa, xb), Math.min(za, zb), Math.max(xa, xb), Math.max(za, zb)};
    }

    /** The avenue: five blocks of paving and a verge on each side, half steps of slabs. */
    private void avenue(Ground groundFn, Canvas canvas) {
        int side = (axis + 1) & 3;
        for (int a = 0; a <= roadLength; a++) {
            int y = road[a] >> 1;
            for (int l = -3; l <= 3; l++) {
                int x = ox + a * DX[axis] + l * DX[side];
                int z = oz + a * DZ[axis] + l * DZ[side];
                int i = index(x, z);
                if (i < 0 || kind[i] == TOWN && a < 4) {
                    continue;
                }
                setGround(x, z, y, TOWN);
                tier[i] = -1;
                if (Math.abs(l) <= 2) {
                    canvas.put(x, y, z, OrthPart.PAVING.code());
                    if ((road[a] & 1) == 1) {
                        canvas.put(x, y + 1, z, OrthPart.SLAB.code());
                    }
                } else {
                    canvas.put(x, y, z, OrthPart.GRASS.code());
                }
            }
        }
    }

    /** Ground of every column of the town: paving, the foundation under it. */
    private void surfaces(Canvas canvas) {
        for (int gz = 0; gz < gh; gz++) {
            for (int gx = 0; gx < gw; gx++) {
                int i = gz * gw + gx;
                if (kind[i] != TOWN) {
                    continue;
                }
                int x = gx0 + gx;
                int z = gz0 + gz;
                int y = ground[i];
                if (code(x, y, z) == 0) {
                    canvas.put(x, y, z, OrthPart.PAVING.code());
                }
                for (int k = 1; k <= 3; k++) {
                    canvas.put(x, y - k, z, OrthPart.STONE.code());
                }
            }
        }
        // Steps of the stairs.
        for (int[] s : stairs) {
            int dir = s[2];
            int side = (dir + 1) & 3;
            for (int a = 2; a <= 1 + RISE; a++) {
                for (int l = -1; l <= 1; l++) {
                    int x = s[0] + a * DX[dir] + l * DX[side];
                    int z = s[1] + a * DZ[dir] + l * DZ[side];
                    int i = index(x, z);
                    if (i >= 0 && kind[i] == TOWN && ground[i] == s[3] + a - 1) {
                        canvas.put(x, ground[i], z, OrthPart.STAIR.code(0, dir));
                    }
                }
            }
        }
    }

    /**
     * A plank footbridge over the mouth of each stair, at the level of the tier above: the street along the
     * front of that tier crosses the stair on it, and the stair passes under it (two blocks of headroom or more).
     */
    private void footbridges(Canvas canvas) {
        for (int[] s : stairs) {
            int dir = s[2];
            int side = (dir + 1) & 3;
            int deck = s[3] + RISE;
            for (int a = 1; a <= 3; a++) {
                for (int l = -2; l <= 2; l++) {
                    int x = s[0] + a * DX[dir] + l * DX[side];
                    int z = s[1] + a * DZ[dir] + l * DZ[side];
                    int i = index(x, z);
                    if (i < 0 || kind[i] != TOWN) {
                        continue;
                    }
                    if (Math.abs(l) <= 1 && ground[i] < deck) {
                        canvas.put(x, deck, z, OrthPart.DECK.code());
                        if (a != 2) {
                            canvas.put(x, deck + 1, z, OrthPart.FENCE.code());
                        }
                    } else if (Math.abs(l) == 2 && a == 2 && ground[i] == deck) {
                        // The ends of the bridge stay open (no parapet).
                        canvas.put(x, deck + 1, z, OrthPart.AIR.code());
                    }
                }
            }
        }
    }

    /** Whether a lot may stand there: on its tier's row of houses, clear of the stairs and of the other lots. */
    private boolean fits(Lot lot, int t) {
        for (int[] r : reserved) {
            if (lot.overlaps(r[0] - 1, r[1] - 1, r[2] + 1, r[3] + 1)) {
                return false;
            }
        }
        for (Lot other : lots) {
            if (lot.overlaps(other.minX - 2, other.minZ - 2, other.maxX + 2, other.maxZ + 2)) {
                return false;
            }
        }
        double lo = t == 0 ? 1.0 : BAND * t + 0.2;
        double hi = t == 0 ? 17.5 : BAND * t + 12.5;
        for (int x = lot.minX; x <= lot.maxX; x++) {
            for (int z = lot.minZ; z <= lot.maxZ; z++) {
                int i = index(x, z);
                if (i < 0 || kind[i] != TOWN || tier[i] != t || ground[i] != tierFloor(t)) {
                    return false;
                }
                double rho = radius(x, z) - r0;
                if (rho < lo || rho > hi || Math.abs(phi(x, z)) > halfAngle - 2.0 / r0) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Tries to set a lot on tier t near the arc position s (blocks along the tier), shifting it if needed. */
    private Lot place(Kind kind, int t, double s, int width, int depth, int salt) {
        double base = t == 0 ? r0 + 3.5 + depth / 2.0 : r0 + BAND * t + 0.5 + depth / 2.0;
        for (int shift = 0; shift <= 40; shift++) {
            for (int sign : new int[] {1, -1}) {
                if (shift == 0 && sign < 0) {
                    continue;
                }
                for (double dr : new double[] {0.0, 1.0, -1.0, 2.0, -2.0}) {
                    double rMid = base + dr;
                    double phi = (s + sign * shift) / rMid;
                    if (Math.abs(phi) > halfAngle) {
                        continue;
                    }
                    int facing = cardinal(theta + phi);
                    if (t == 0) {
                        facing = (facing + 2) & 3;
                    }
                    Lot lot = new Lot(kind, px(rMid, phi), pz(rMid, phi), tierFloor(t), width, depth, facing,
                            OrthBuildings.mix(seed ^ salt * 0x5851F42D4C957F2DL));
                    if (fits(lot, t)) {
                        lots.add(lot);
                        return lot;
                    }
                }
            }
        }
        return null;
    }

    /** A public building on its tier, else on any other tier where it fits. */
    private void place(Kind kind, int preferred, double s, int salt) {
        if (place(kind, preferred, s, kind.width, kind.depth, salt) != null) {
            return;
        }
        for (int t = 0; t < TIERS; t++) {
            if (t != preferred && place(kind, t, s, kind.width, kind.depth, salt) != null) {
                return;
            }
        }
    }

    /** The buildings of the tiers: the public ones first, then houses wherever they fit. */
    private void buildings(Canvas canvas) {
        place(Kind.GUILD, 0, 0.0, 1);
        place(Kind.MARKET, 1, -16.0, 2);
        place(Kind.MUSEUM, 1, 16.0, 3);
        place(Kind.FORGE, 2, -14.0, 4);
        place(Kind.INN, 2, 14.0, 5);
        place(Kind.ORPHANAGE, 3, -14.0, 6);
        int salt = 10;
        for (int t = 0; t < TIERS; t++) {
            double rMid = t == 0 ? r0 + 8 : r0 + BAND * t + 5.5;
            double reach = halfAngle * rMid;
            for (double s = -reach; s <= reach; s += 2.0) {
                salt++;
                long h = OrthBuildings.mix(seed + salt);
                int width = (h & 1) == 0 ? 7 : 9;
                int depth = t == 0 ? 9 : (h & 2) == 0 ? 7 : 9;
                double phi = s / rMid;
                int facing = cardinal(theta + phi);
                if (t == 0) {
                    facing = (facing + 2) & 3;
                }
                Lot lot = new Lot(Kind.HOUSE, px(t == 0 ? r0 + 3.5 + depth / 2.0 : r0 + BAND * t + 0.5 + depth / 2.0, phi),
                        pz(t == 0 ? r0 + 3.5 + depth / 2.0 : r0 + BAND * t + 0.5 + depth / 2.0, phi), tierFloor(t), width, depth, facing, h);
                if (fits(lot, t)) {
                    lots.add(lot);
                    s += width;
                }
            }
        }
        // Rows of houses: what no lot took becomes a garden.
        for (int gz = 0; gz < gh; gz++) {
            for (int gx = 0; gx < gw; gx++) {
                int i = gz * gw + gx;
                if (kind[i] != TOWN || tier[i] < 0) {
                    continue;
                }
                int x = gx0 + gx;
                int z = gz0 + gz;
                double rho = radius(x, z) - r0;
                int t = tier[i];
                boolean inRow = t == 0 ? rho >= 4.5 && rho < 12.5 : rho >= BAND * t + 1 && rho < BAND * t + 9.5;
                if (inRow && ground[i] == tierFloor(t) && !inReserved(x, z) && lotAt(x, z) == null) {
                    row[i] = true;
                }
            }
        }
    }

    private boolean inReserved(int x, int z) {
        for (int[] r : reserved) {
            if (x >= r[0] && x <= r[2] && z >= r[1] && z <= r[3]) {
                return true;
            }
        }
        return false;
    }

    private Lot lotAt(int x, int z) {
        for (Lot lot : lots) {
            if (lot.contains(x, z)) {
                return lot;
            }
        }
        return null;
    }

    /** Lots along the avenue: two windmills and the harbour master's house, where the avenue is level. */
    private void avenueLots(Canvas canvas) {
        int side = (axis + 1) & 3;
        int[][] wanted = {{30, 1}, {58, -1}, {92, 1}};
        Kind[] kinds = {Kind.MILL, Kind.MILL, Kind.HARBOUR};
        for (int n = 0; n < wanted.length; n++) {
            Kind k = kinds[n];
            int target = k == Kind.HARBOUR ? roadLength - k.width / 2 - 3 : roadLength * wanted[n][0] / 100;
            int best = -1;
            int bestScore = Integer.MAX_VALUE;
            for (int a = Math.max(k.width, target - 20); a <= Math.min(roadLength - k.width / 2 - 2, target + 20); a++) {
                int score = 0;
                for (int b = a - k.width / 2; b <= a + k.width / 2; b++) {
                    score += Math.abs(road[b] - road[a]);
                }
                score += Math.abs(a - target) / 4;
                if (score < bestScore) {
                    bestScore = score;
                    best = a;
                }
            }
            if (best < 0) {
                continue;
            }
            int l = wanted[n][1];
            int offset = 4 + k.depth / 2;
            int x = ox + best * DX[axis] + l * offset * DX[side];
            int z = oz + best * DZ[axis] + l * offset * DZ[side];
            int facing = l > 0 ? (side + 2) & 3 : side;
            int y = road[best] >> 1;
            Lot lot = new Lot(k, x, z, y, k.width, k.depth, facing, OrthBuildings.mix(seed + 77 * n));
            lots.add(lot);
            for (int xx = lot.minX; xx <= lot.maxX; xx++) {
                for (int zz = lot.minZ; zz <= lot.maxZ; zz++) {
                    int i = index(xx, zz);
                    if (i < 0) {
                        continue;
                    }
                    setGround(xx, zz, y, TOWN);
                    tier[i] = -1;
                    canvas.put(xx, y, zz, OrthPart.PAVING.code());
                    for (int kk = 1; kk <= 3; kk++) {
                        canvas.put(xx, y - kk, zz, OrthPart.STONE.code());
                    }
                }
            }
        }
    }

    /** Gardens between the houses: grass, bushes, flowers. */
    private void gardens(Canvas canvas) {
        for (int gz = 0; gz < gh; gz++) {
            for (int gx = 0; gx < gw; gx++) {
                int i = gz * gw + gx;
                if (!row[i]) {
                    continue;
                }
                int x = gx0 + gx;
                int z = gz0 + gz;
                int y = ground[i];
                canvas.put(x, y, z, OrthPart.GRASS.code());
                long h = OrthBuildings.mix(seed ^ (x * 0x9E3779B97F4A7C15L) ^ (z * 0xC2B2AE3D27D4EB4FL));
                int roll = (int) ((h >>> 40) % 12);
                if (roll == 0) {
                    canvas.put(x, y + 1, z, OrthPart.LEAVES.code());
                } else if (roll <= 3) {
                    canvas.put(x, y + 1, z, OrthPart.FLOWER.code((int) (h >>> 20) & 3, 0));
                }
            }
        }
    }

    /**
     * Stone faces where a column stands above its neighbour (walls between the tiers, sides of the
     * stairs) and parapets along every drop of two blocks or more.
     */
    private void faces(Canvas canvas) {
        for (int gz = 0; gz < gh; gz++) {
            for (int gx = 0; gx < gw; gx++) {
                int i = gz * gw + gx;
                if (kind[i] != TOWN) {
                    continue;
                }
                int x = gx0 + gx;
                int z = gz0 + gz;
                int y = ground[i];
                int lowest = y;
                boolean edge = false;
                for (int d = 0; d < 4; d++) {
                    int j = index(x + DX[d], z + DZ[d]);
                    if (j < 0) {
                        continue;
                    }
                    if (kind[j] == TOWN && ground[j] < y) {
                        lowest = Math.min(lowest, ground[j]);
                    }
                    if (kind[j] == OPEN) {
                        edge = true;
                    }
                }
                for (int yy = lowest + 1; yy <= y; yy++) {
                    int current = code(x, yy, z);
                    if (current == 0 || OrthPart.of(current) == OrthPart.STONE) {
                        canvas.put(x, yy, z, OrthPart.WALL.code());
                    }
                }
                if ((edge || y - lowest >= 2) && code(x, y + 1, z) == 0 && !isStep(x, z)) {
                    canvas.put(x, y + 1, z, OrthPart.PARAPET.code());
                }
            }
        }
    }

    private boolean isStep(int x, int z) {
        int c = code(x, ground(x, z), z);
        return c != 0 && OrthPart.of(c) == OrthPart.STAIR;
    }

    /** The platform of departures: a deck jutting over the void in front of the guild, with a crane. */
    private void platform(Canvas canvas) {
        int dir = (cardinal(theta) + 2) & 3;
        int side = (dir + 1) & 3;
        // First void column on the axis, walking inwards from the guild.
        int sx = px(r0 + 3, 0.0);
        int sz = pz(r0 + 3, 0.0);
        int edge = 0;
        for (int a = 0; a < 80; a++) {
            int i = index(sx + a * DX[dir], sz + a * DZ[dir]);
            if (i < 0 || kind[i] == OPEN) {
                edge = a;
                break;
            }
        }
        int ex = sx + edge * DX[dir];
        int ez = sz + edge * DZ[dir];
        int length = 16;
        for (int a = -4; a <= length; a++) {
            for (int l = -4; l <= 4; l++) {
                int x = ex + a * DX[dir] + l * DX[side];
                int z = ez + a * DZ[dir] + l * DZ[side];
                int i = index(x, z);
                if (i < 0 || kind[i] == TOWN && ground[i] != y0 || lotAt(x, z) != null) {
                    continue;
                }
                canvas.put(x, y0, z, OrthPart.DECK.code());
                if (kind[i] == OPEN) {
                    kind[i] = PIER;
                    ground[i] = (short) y0;
                }
                if (a >= -1) {
                    canvas.put(x, y0 + 1, z, OrthPart.AIR.code());
                }
                if (l == -4 || l == 0 || l == 4) {
                    canvas.put(x, y0 - 1, z, OrthPart.LOG.code((dir & 1) == 1 ? 1 : 2, 0));
                }
                boolean rail = a >= 0 && (Math.abs(l) == 4 || a == length);
                if (rail) {
                    canvas.put(x, y0 + 1, z, OrthPart.FENCE.code());
                }
            }
        }
        // Braces down to the cliff.
        for (int l : new int[] {-4, 0, 4}) {
            for (int s = -3; s <= 8; s++) {
                int x = ex + s * DX[dir] + l * DX[side];
                int z = ez + s * DZ[dir] + l * DZ[side];
                canvas.put(x, y0 - 10 + s, z, OrthPart.LOG.code());
                canvas.put(x, y0 - 11 + s, z, OrthPart.LOG.code());
            }
        }
        // Lanterns at the corners, the crane at the end with its chain over the void.
        for (int[] corner : new int[][] {{0, -4}, {0, 4}, {length, -4}, {length, 4}}) {
            int x = ex + corner[0] * DX[dir] + corner[1] * DX[side];
            int z = ez + corner[0] * DZ[dir] + corner[1] * DZ[side];
            canvas.put(x, y0 + 2, z, OrthPart.FENCE.code());
            canvas.put(x, y0 + 3, z, OrthPart.LANTERN.code());
        }
        // The crane: a post on the deck, an arm out over the void, a chain hanging from it.
        int postX = ex + (length - 1) * DX[dir] - 3 * DX[side];
        int postZ = ez + (length - 1) * DZ[dir] - 3 * DZ[side];
        for (int k = 1; k <= 6; k++) {
            canvas.put(postX, y0 + k, postZ, OrthPart.LOG.code());
        }
        int along = (dir & 1) == 1 ? 1 : 2;
        for (int a = length; a <= length + 2; a++) {
            canvas.put(ex + a * DX[dir] - 3 * DX[side], y0 + 6, ez + a * DZ[dir] - 3 * DZ[side], OrthPart.LOG.code(along, 0));
        }
        int hookX = ex + (length + 2) * DX[dir] - 3 * DX[side];
        int hookZ = ez + (length + 2) * DZ[dir] - 3 * DZ[side];
        for (int k = 5; k >= -6; k--) {
            canvas.put(hookX, y0 + k, hookZ, OrthPart.CHAIN.code());
        }
        canvas.put(hookX, y0 - 7, hookZ, OrthPart.HANGING_LANTERN.code());
        this.platformEnd = new int[] {ex + (length - 2) * DX[dir], y0 + 1, ez + (length - 2) * DZ[dir]};
        this.plaza = new int[] {ex - 3 * DX[dir] + 6 * DX[side], y0 + 1, ez - 3 * DZ[dir] + 6 * DZ[side]};
    }

    /** Lantern posts along the streets, the square and the avenue. */
    private void lamps(Canvas canvas) {
        for (int t = 0; t < TIERS; t++) {
            double r = t == 0 ? r0 + 17 : t == TIERS - 1 ? r0 + BAND * t + 16.5 : r0 + BAND * t + 16.5;
            post(canvas, r, 14.0, t);
            if (t == 0) {
                post(canvas, r0 + 1.5, 12.0, 0);
            }
        }
        int side = (axis + 1) & 3;
        for (int a = 8; a <= roadLength - 2; a += 16) {
            int l = (a / 16) % 2 == 0 ? 3 : -3;
            int x = ox + a * DX[axis] + l * DX[side];
            int z = oz + a * DZ[axis] + l * DZ[side];
            int i = index(x, z);
            if (i >= 0 && kind[i] == TOWN && code(x, ground[i] + 1, z) == 0) {
                lampPost(canvas, x, ground[i], z);
            }
        }
    }

    private void post(Canvas canvas, double r, double step, int t) {
        double reach = halfAngle * r - 3;
        for (double s = -reach; s <= reach; s += step) {
            int x = px(r, s / r);
            int z = pz(r, s / r);
            int i = index(x, z);
            if (i < 0 || kind[i] != TOWN || tier[i] != t || ground[i] != tierFloor(t) || inReserved(x, z) || lotAt(x, z) != null) {
                continue;
            }
            if (code(x, ground[i] + 1, z) != 0) {
                continue;
            }
            lampPost(canvas, x, ground[i], z);
        }
    }

    private static void lampPost(Canvas canvas, int x, int y, int z) {
        canvas.put(x, y + 1, z, OrthPart.FENCE.code());
        canvas.put(x, y + 2, z, OrthPart.FENCE.code());
        canvas.put(x, y + 3, z, OrthPart.LANTERN.code());
    }

    /** The pier: a deck on piles from the end of the avenue out to sea, with a wider head. */
    private void pier(Ground groundFn, Canvas canvas) {
        int side = (axis + 1) & 3;
        int length = 22;
        for (int a = roadLength + 1; a <= roadLength + length; a++) {
            boolean head = a >= roadLength + length - 4;
            int half = head ? 4 : 1;
            for (int l = -half; l <= half; l++) {
                int x = ox + a * DX[axis] + l * DX[side];
                int z = oz + a * DZ[axis] + l * DZ[side];
                int i = index(x, z);
                if (i < 0) {
                    continue;
                }
                kind[i] = PIER;
                ground[i] = (short) SEA;
                tier[i] = -1;
                canvas.put(x, SEA, z, OrthPart.DECK.code());
                boolean pile = (a - roadLength) % 4 == 0 && Math.abs(l) == half || head && Math.abs(l) == half && (a == roadLength + length || a == roadLength + length - 4);
                if (pile) {
                    fill[i] = (short) OrthPart.LOG.code();
                    canvas.put(x, SEA - 1, z, OrthPart.LOG.code());
                    canvas.put(x, SEA + 1, z, OrthPart.FENCE.code());
                }
            }
        }
        int endA = roadLength + length;
        for (int l : new int[] {-4, 4}) {
            int x = ox + endA * DX[axis] + l * DX[side];
            int z = oz + endA * DZ[axis] + l * DZ[side];
            canvas.put(x, SEA + 2, z, OrthPart.FENCE.code());
            canvas.put(x, SEA + 3, z, OrthPart.LANTERN.code());
        }
        int bx = ox + (endA - 2) * DX[axis] + 3 * DX[side];
        int bz = oz + (endA - 2) * DZ[axis] + 3 * DZ[side];
        canvas.put(bx, SEA + 1, bz, OrthPart.BARREL.code());
        canvas.put(bx + DX[axis], SEA + 1, bz + DZ[axis], OrthPart.BARREL.code());
        this.pierEnd = new int[] {ox + (endA - 2) * DX[axis], SEA + 1, oz + (endA - 2) * DZ[axis]};
        for (int n = 0; n < spots.size(); n++) {
            Spot spot = spots.get(n);
            if (spot.role().equals(Kind.HARBOUR.role)) {
                spots.set(n, new Spot(spot.role(), pierEnd.clone(), spot.home()));
            }
        }
    }

    /** Distance from the town of every column around it, and the ground of its nearest town column. */
    private void slopes() {
        int big = 1 << 14;
        int[] dist = new int[gw * gh];
        int[] src = new int[gw * gh];
        for (int i = 0; i < dist.length; i++) {
            dist[i] = kind[i] == TOWN ? 0 : big;
            src[i] = kind[i] == TOWN ? ground[i] : 0;
        }
        for (int pass = 0; pass < 2; pass++) {
            for (int s = 0; s < gw * gh; s++) {
                int i = pass == 0 ? s : gw * gh - 1 - s;
                int gx = i % gw;
                int gz = i / gw;
                int[][] steps = pass == 0 ? new int[][] {{-1, 0, 3}, {0, -1, 3}, {-1, -1, 4}, {1, -1, 4}} : new int[][] {{1, 0, 3}, {0, 1, 3}, {1, 1, 4}, {-1, 1, 4}};
                for (int[] st : steps) {
                    int nx = gx + st[0];
                    int nz = gz + st[1];
                    if (nx < 0 || nz < 0 || nx >= gw || nz >= gh) {
                        continue;
                    }
                    int j = nz * gw + nx;
                    if (dist[j] + st[2] < dist[i]) {
                        dist[i] = dist[j] + st[2];
                        src[i] = src[j];
                    }
                }
            }
        }
        for (int i = 0; i < dist.length; i++) {
            if (kind[i] == NONE && dist[i] <= 3 * MARGIN) {
                kind[i] = SLOPE;
                near[i] = (short) src[i];
                distance[i] = (byte) Math.max(1, (dist[i] + 1) / 3);
            }
        }
    }

    // ------------------------------------------------------------------------------- voxels

    private final class Canvas implements OrthBuildings.Canvas {
        @Override
        public void put(int x, int y, int z, int code) {
            if (y < yLo || y > yHi || index(x, z) < 0) {
                return;
            }
            short[] data = voxels.computeIfAbsent(chunkKey(x >> 4, z >> 4), k -> new short[16 * 16 * (yHi - yLo + 1)]);
            data[((y - yLo) * 16 + (z & 15)) * 16 + (x & 15)] = (short) code;
        }
    }

    private static long chunkKey(int chunkX, int chunkZ) {
        return (long) chunkX << 32 | (chunkZ & 0xFFFFFFFFL);
    }

    // ------------------------------------------------------------------------------- queries

    /** What the plan puts at a block: a code of {@link OrthPart}, 0 where it leaves the terrain. */
    public int code(int x, int y, int z) {
        if (y < yLo || y > yHi) {
            return 0;
        }
        short[] data = voxels.get(chunkKey(x >> 4, z >> 4));
        return data == null ? 0 : data[((y - yLo) * 16 + (z & 15)) * 16 + (x & 15)];
    }

    /** Codes of one chunk ({@link #voxelIndex}), or null where the plan puts nothing. */
    public short[] chunk(int chunkX, int chunkZ) {
        return voxels.get(chunkKey(chunkX, chunkZ));
    }

    /** Index of a block in the codes of its chunk. */
    public int voxelIndex(int localX, int y, int localZ) {
        return ((y - yLo) * 16 + localZ) * 16 + localX;
    }

    /** {@link #TOWN}, {@link #OPEN}, {@link #SLOPE}, {@link #PIER} or {@link #NONE}. */
    public int kind(int x, int z) {
        int i = index(x, z);
        return i < 0 ? NONE : kind[i];
    }

    /** Top block of the ground of a town column (for a slope: of its nearest town column). */
    public int ground(int x, int z) {
        int i = index(x, z);
        if (i < 0) {
            return Integer.MIN_VALUE;
        }
        return kind[i] == SLOPE ? near[i] : ground[i];
    }

    /** Distance of a slope column from the town. */
    public int distance(int x, int z) {
        int i = index(x, z);
        return i < 0 ? 0 : distance[i];
    }

    /** Code filled under a column below its plan (0: nothing, the terrain is left). */
    public int fill(int x, int z) {
        int i = index(x, z);
        if (i < 0) {
            return 0;
        }
        if (fill[i] != 0) {
            return fill[i];
        }
        return kind[i] == TOWN ? OrthPart.STONE.code() : 0;
    }

    /** Whether the town may change a block of this chunk. */
    public boolean touches(int chunkX, int chunkZ) {
        int x0 = chunkX << 4;
        int z0 = chunkZ << 4;
        return x0 + 15 >= gx0 && z0 + 15 >= gz0 && x0 < gx0 + gw && z0 < gz0 + gh;
    }

    /** Bounds of the plan: {minX, minZ, maxX, maxZ}. */
    public int[] bounds() {
        return new int[] {gx0, gz0, gx0 + gw - 1, gz0 + gh - 1};
    }

    public int yLo() {
        return yLo;
    }

    public int yHi() {
        return yHi;
    }

    /** Floor of the lowest tier (the square of departures). */
    public int lowestFloor() {
        return y0;
    }

    /** Feet on the square of departures, beside the platform. */
    public int[] plaza() {
        return plaza.clone();
    }

    /** Feet at the end of the platform over the void. */
    public int[] platformEnd() {
        return platformEnd.clone();
    }

    /** Feet at the end of the pier. */
    public int[] pierEnd() {
        return pierEnd.clone();
    }

    /** Places of the citizens, one per trade. */
    public List<Spot> spots() {
        return List.copyOf(spots);
    }

    /** Item frames of the museum: {x, y, z, facing (0 north, 1 east, 2 south, 3 west)}. */
    public List<int[]> frames() {
        return List.copyOf(frames);
    }

    /** Buildings: {kind name, minX, minZ, maxX, maxZ, floor y}. */
    public List<Object[]> buildingList() {
        List<Object[]> result = new ArrayList<>();
        for (Lot lot : lots) {
            result.add(new Object[] {lot.kind.name().toLowerCase(java.util.Locale.ROOT), lot.minX, lot.minZ, lot.maxX, lot.maxZ, lot.y});
        }
        return result;
    }

    /** Whether a block lies in the town (its columns, from its foundations to its roofs). */
    public boolean inTown(int x, int y, int z) {
        int k = kind(x, z);
        return (k == TOWN || k == PIER || k == OPEN) && y >= yLo && y <= yHi;
    }

    /** Angle of the town around the Abyss (atan2 convention). */
    public double angle() {
        return theta;
    }

    public double halfAngle() {
        return halfAngle;
    }

    /** Length of the avenue, from the upper tier to the harbour. */
    public int avenueLength() {
        return roadLength;
    }
}
