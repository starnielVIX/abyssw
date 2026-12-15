package fr.abysse.worldgen.shape;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The living city of the Narehates, « le Fanal », inside the hollow trunk of the giant mushroom of
 * {@link CityMushroom}: five storeys, each a cross of five lots (the middle one and one on each
 * side). On the ground floor the square with a fountain and the bell, the tavern, two market lots
 * and a garden; above them ten homes (one per dweller: bed, chest, the furniture of its trade) and
 * storehouses. The whole trunk is a camp (rest, spawn point).
 *
 * <p>Coordinates of a lot as in {@link CityLots}: u along X, v along Z (0..15), h rows above the
 * feet row of the lot. A lot is a slot: storey {@code slot / ARMS}, arm {@code slot % ARMS}
 * (0 middle, 1 east, 2 west, 3 south, 4 north).
 */
public final class CityVillage {
    /** Lots of a storey: the middle one and one on each side. */
    public static final int ARMS = 5;
    public static final int STOREYS = 5;
    /** Horizontal reach of the living city from the middle of its square, and its height above it. */
    public static final int REACH = 40;
    public static final int HEIGHT = 64;
    /** Offsets {di, dj} in cells of the arms. */
    static final int[][] ARM = {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /** What a lot of the living city is. */
    enum Use {
        SQUARE, TAVERN, MARKET, GARDEN, HOME, STORE
    }

    /** A dweller: its role, the head of its bed {x, feet d, z} and where it works. */
    public record Dweller(NarehateRole role, int[] bed, int[] work) {
    }

    // Home: a house of 9 × 8 like the camps, the door in the middle of the north wall.
    private static final int HX = 3;
    private static final int HZ = 4;
    private static final int HW = 9;
    private static final int HL = 8;

    /** Use of each slot. */
    private final Use[] uses = new Use[ARMS * STOREYS];
    /** Role living in each slot, or -1. */
    private final int[] homes = new int[ARMS * STOREYS];

    CityVillage(long hash) {
        List<Integer> free = new ArrayList<>();
        for (int slot = 0; slot < uses.length; slot++) {
            homes[slot] = -1;
            Use use = switch (slot) {
                case 0 -> Use.SQUARE;
                case 1 -> Use.TAVERN;
                case 2, 3 -> Use.MARKET;
                case 4 -> Use.GARDEN;
                default -> null;
            };
            uses[slot] = use;
            if (use == null) {
                free.add(slot);
            }
        }
        free.sort(Comparator.comparingLong(c -> AbyssNoise.mix(hash ^ c * 0x9E3779B97F4A7C15L)));
        NarehateRole[] roles = NarehateRole.values();
        for (int n = 0; n < free.size(); n++) {
            int slot = free.get(n);
            boolean home = n < roles.length;
            uses[slot] = home ? Use.HOME : Use.STORE;
            if (home) {
                homes[slot] = n;
            }
        }
    }

    Use use(int slot) {
        return uses[slot];
    }

    /** Role living in the slot, or -1. */
    int home(int slot) {
        return homes[slot];
    }

    /** Lot of a slot; {@code hash} as for the ruins. */
    CityLots.Lot lot(int slot, long hash) {
        Use use = use(slot);
        int top = switch (use) {
            case SQUARE -> 3;
            case TAVERN -> 6;
            case MARKET -> 3;
            case GARDEN -> 1;
            case HOME, STORE -> 4;
        };
        return new CityLots.Lot(CityLots.Kind.VILLAGE, 0, 0, CityLots.SIZE, CityLots.SIZE, 1, 0, false, top, 0, false,
                0, 0, 0, 0, 0, false, top, hash, use.ordinal() * 32 + home(slot) + 1);
    }

    static Use use(CityLots.Lot lot) {
        return Use.values()[lot.village() / 32];
    }

    static int role(CityLots.Lot lot) {
        return lot.village() % 32 - 1;
    }

    // ------------------------------------------------------------------------------- parts

    static CityPart part(CityLots.Lot lot, int u, int v, int h, long seed, int x, int d, int z) {
        return switch (use(lot)) {
            case SQUARE -> square(u, v, h);
            case TAVERN -> tavern(u, v, h);
            case MARKET -> market(u, v, h);
            case GARDEN -> garden(u, v, h, seed, x, d, z);
            case HOME -> home(role(lot), u, v, h);
            case STORE -> home(-1, u, v, h);
        };
    }

    private static CityPart square(int u, int v, int h) {
        int a = u - 7;
        int b = v - 7;
        int ring = Math.max(Math.abs(a), Math.abs(b));
        if (ring <= 2) {
            // Fountain: a rim, still water, a column crowned with a glowing crystal.
            if (a == 0 && b == 0) {
                return h <= 1 ? CityPart.TRIM : h == 2 ? CityPart.CRYSTAL_LIGHT : CityPart.AIR;
            }
            if (h == 0) {
                return ring == 2 ? CityPart.TRIM : CityPart.WATER;
            }
            return CityPart.AIR;
        }
        if (u == 2 && v == 2) {
            return h == 0 ? CityPart.TRIM : h == 1 ? CityPart.BELL : CityPart.AIR;
        }
        boolean post = (u == 1 || u == 14) && (v == 1 || v == 14) && !(u == 1 && v == 1);
        if (post) {
            return h <= 1 ? CityPart.POST : h == 2 ? CityPart.LANTERN : CityPart.AIR;
        }
        return CityPart.AIR;
    }

    private static CityPart tavern(int u, int v, int h) {
        int a = u - 1;
        int b = v - 1;
        int w = 14;
        int l = 14;
        if (a < 0 || b < 0 || a >= w || b >= l) {
            return CityPart.AIR;
        }
        boolean edgeA = a == 0 || a == w - 1;
        boolean edgeB = b == 0 || b == l - 1;
        if (h == 6) {
            return (edgeA || edgeB) && (a + b) % 2 == 0 ? CityPart.WALL : CityPart.AIR;
        }
        if (h == 5) {
            return CityPart.ROOF;
        }
        if (edgeA || edgeB) {
            if (edgeA && edgeB) {
                return CityPart.TRIM;
            }
            boolean door = b == 0 && (a == 6 || a == 7) && h <= 2;
            int along = edgeB ? a : b;
            boolean window = (h == 1 || h == 2) && along % 3 == 1 && !(b == 0 && (a == 6 || a == 7));
            return door ? CityPart.AIR : window ? CityPart.CRYSTAL_LIGHT : CityPart.WALL;
        }
        if (h == 4) {
            return (a == 3 || a == 10) && (b == 4 || b == 9) ? CityPart.HANGING_LANTERN : CityPart.AIR;
        }
        if (h != 0) {
            return CityPart.AIR;
        }
        // The counter across the back, its gap on the east side, barrels and a chest behind it.
        if (b == 10 && a >= 1 && a <= 10) {
            return CityPart.WOOD;
        }
        if (b == 12 && a >= 1 && a <= 11) {
            return a == 1 ? CityPart.VILLAGE_CHEST : a % 2 == 0 ? CityPart.BARREL : CityPart.AIR;
        }
        // Barrels for tables, and the musician's corner.
        if ((a == 3 || a == 10) && (b == 3 || b == 7)) {
            return CityPart.BARREL;
        }
        if (a == 12 && b == 2) {
            return CityPart.NOTE_BLOCK;
        }
        return CityPart.AIR;
    }

    private static CityPart market(int u, int v, int h) {
        // Four stalls with cloth awnings around a crossing of paths.
        int qa = u < 8 ? u - 1 : u - 9;
        int qb = v < 8 ? v - 1 : v - 9;
        if (qa < 0 || qb < 0 || qa > 5 || qb > 5) {
            return CityPart.AIR;
        }
        boolean corner = (qa == 0 || qa == 5) && (qb == 0 || qb == 5);
        if (h == 3) {
            return CityPart.AWNING;
        }
        if (corner) {
            return h <= 2 ? CityPart.POST : CityPart.AIR;
        }
        if (h == 0 && qb == 1 && qa > 0 && qa < 5) {
            return CityPart.BARREL;
        }
        return CityPart.AIR;
    }

    private static CityPart garden(int u, int v, int h, long seed, int x, int d, int z) {
        if (h != 0) {
            return h == 1 && u == 7 && v == 7 ? CityPart.CRYSTAL : CityPart.AIR;
        }
        if (u == 7 && v == 7) {
            return CityPart.CRYSTAL_LIGHT;
        }
        if (u == 7 || v == 7) {
            return CityPart.AIR;
        }
        if (u == 1 && v == 1) {
            return CityPart.COMPOSTER;
        }
        return CityLots.pepper(seed, x, d, z) < 300 ? CityPart.FLOWER : CityPart.MOSS;
    }

    /** A home (role ≥ 0) or a storehouse (role -1). */
    private static CityPart home(int role, int u, int v, int h) {
        int a = u - HX;
        int b = v - HZ;
        if (a < 0 || b < 0 || a >= HW || b >= HL) {
            return CityPart.AIR;
        }
        boolean edgeA = a == 0 || a == HW - 1;
        boolean edgeB = b == 0 || b == HL - 1;
        if (h == 4) {
            return (edgeA || edgeB) && (a + b) % 2 == 0 ? CityPart.WALL : CityPart.AIR;
        }
        if (h == 3) {
            return CityPart.ROOF;
        }
        if (edgeA || edgeB) {
            if (edgeA && edgeB) {
                return CityPart.TRIM;
            }
            boolean door = b == 0 && a == HW / 2 && h <= 1;
            boolean window = h == 1 && (edgeB ? a : b) % 3 == 1 && !(b == 0 && a == HW / 2);
            return door ? CityPart.AIR : window ? CityPart.CRYSTAL_LIGHT : CityPart.WALL;
        }
        if (h == 2) {
            return a == HW / 2 && b == HL / 2 ? CityPart.HANGING_LANTERN : CityPart.AIR;
        }
        if (h != 0) {
            return CityPart.AIR;
        }
        if (a == 1 && b == HL - 2) {
            return CityPart.VILLAGE_CHEST;
        }
        if (role < 0) {
            return (a == HW - 2 || a == 2) && b >= 2 && b <= HL - 2 && b % 2 == 0 ? CityPart.BARREL : CityPart.AIR;
        }
        NarehateRole r = NarehateRole.byIndex(role);
        if (a == HW - 2 && b == HL - 3) {
            return CityPart.BED_FOOT;
        }
        if (a == HW - 2 && b == HL - 2) {
            return CityPart.BED_HEAD;
        }
        if (a == 1 && b == 1) {
            return r.furniture();
        }
        if (a == 2 && b == 1) {
            return r.furniture2();
        }
        return CityPart.AIR;
    }

    /** Chests of the dwellers in a lot: {u, h, v}. */
    static List<int[]> chests(CityLots.Lot lot) {
        return switch (use(lot)) {
            case HOME, STORE -> List.of(new int[] {HX + 1, 0, HZ + HL - 2});
            case TAVERN -> List.of(new int[] {2, 0, 13});
            default -> List.of();
        };
    }

    // ------------------------------------------------------------------------------- dwellers

    /** The dwellers, in role order, through {@code at} (slot and spot of its lot to world coordinates). */
    List<Dweller> dwellers(Locator at) {
        List<Dweller> out = new ArrayList<>();
        for (NarehateRole role : NarehateRole.values()) {
            int home = -1;
            for (int slot = 0; slot < homes.length; slot++) {
                if (homes[slot] == role.ordinal()) {
                    home = slot;
                }
            }
            int[] bed = at.locate(home, HX + HW - 2, HZ + HL - 2);
            int[] work = switch (role.work()) {
                case HOME -> at.locate(home, HX + HW / 2, HZ - 2);
                case MARKET -> at.locate(2, 8, 8);
                case TAVERN -> at.locate(1, 7, 6);
                case GARDEN -> at.locate(4, 7, 3);
                case SQUARE -> at.locate(0, role == NarehateRole.FERROW ? 12 : 4, role == NarehateRole.FERROW ? 3 : 10);
            };
            out.add(new Dweller(role, bed, work));
        }
        return out;
    }

    /** World position {x, feet d, z} of a spot (u, v) of the lot of a slot. */
    interface Locator {
        int[] locate(int slot, int u, int v);
    }
}
