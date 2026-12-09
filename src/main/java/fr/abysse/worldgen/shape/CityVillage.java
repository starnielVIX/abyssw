package fr.abysse.worldgen.shape;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The living city of the Narehates, at the heart of the ruins: a block of 5 × 5 lots on the middle
 * terrace that time spared and its dwellers keep up. A square with a fountain and the bell in the
 * middle, the tavern, two market lots, a garden, ten homes (one per dweller: bed, chest, the
 * furniture of its trade) and storehouses; lanterns on posts at every crossing. The whole block is
 * a camp (rest, spawn point), and no way down ends in it.
 *
 * <p>Coordinates of a lot as in {@link CityLots}: u along X, v along Z (0..15), h rows above the
 * feet row of the lot.
 */
public final class CityVillage {
    /** Lots from the centre to the edge of the block. */
    public static final int HALF = 2;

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

    final int level;
    final int ci;
    final int cj;
    /** Use of each lot, [i + HALF][j + HALF]. */
    private final Use[][] uses = new Use[2 * HALF + 1][2 * HALF + 1];
    /** Role living on each lot, or -1. */
    private final int[][] homes = new int[2 * HALF + 1][2 * HALF + 1];

    CityVillage(int level, int ci, int cj, long hash) {
        this.level = level;
        this.ci = ci;
        this.cj = cj;
        List<int[]> free = new ArrayList<>();
        for (int i = -HALF; i <= HALF; i++) {
            for (int j = -HALF; j <= HALF; j++) {
                homes[i + HALF][j + HALF] = -1;
                Use use = i == 0 && j == 0 ? Use.SQUARE
                        : i == 1 && j == 0 ? Use.TAVERN
                        : i == -1 && j == 0 || i == 0 && j == 1 ? Use.MARKET
                        : i == 0 && j == -1 ? Use.GARDEN : null;
                uses[i + HALF][j + HALF] = use;
                if (use == null) {
                    free.add(new int[] {i, j});
                }
            }
        }
        free.sort(Comparator.comparingLong(c -> AbyssNoise.mix(hash ^ c[0] * 0x9E3779B97F4A7C15L ^ c[1] * 0xC2B2AE3D27D4EB4FL)));
        NarehateRole[] roles = NarehateRole.values();
        for (int n = 0; n < free.size(); n++) {
            int[] c = free.get(n);
            boolean home = n < roles.length;
            uses[c[0] + HALF][c[1] + HALF] = home ? Use.HOME : Use.STORE;
            if (home) {
                homes[c[0] + HALF][c[1] + HALF] = n;
            }
        }
    }

    boolean contains(int ci, int cj) {
        return Math.abs(ci - this.ci) <= HALF && Math.abs(cj - this.cj) <= HALF;
    }

    /** Whether a lot of this terrace belongs to the living city. */
    boolean contains(int k, int ci, int cj) {
        return k == level && contains(ci, cj);
    }

    Use use(int ci, int cj) {
        return uses[ci - this.ci + HALF][cj - this.cj + HALF];
    }

    /** Role living on the lot, or -1. */
    int home(int ci, int cj) {
        return homes[ci - this.ci + HALF][cj - this.cj + HALF];
    }

    /** Lot of the living city at cell (ci, cj); {@code hash} as for the ruins. */
    CityLots.Lot lot(int ci, int cj, long hash) {
        Use use = use(ci, cj);
        int top = switch (use) {
            case SQUARE -> 3;
            case TAVERN -> 6;
            case MARKET -> 3;
            case GARDEN -> 1;
            case HOME, STORE -> 4;
        };
        return new CityLots.Lot(CityLots.Kind.VILLAGE, 0, 0, CityLots.SIZE, CityLots.SIZE, 1, 0, false, top, 0, false,
                0, 0, 0, 0, 0, false, top, hash, use.ordinal() * 16 + home(ci, cj) + 1);
    }

    static Use use(CityLots.Lot lot) {
        return Use.values()[lot.village() / 16];
    }

    static int role(CityLots.Lot lot) {
        return lot.village() % 16 - 1;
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

    /** The dwellers, in role order, in local coordinates {u + cell origin, feet, v + cell origin} via {@code at}. */
    List<Dweller> dwellers(Locator at) {
        List<Dweller> out = new ArrayList<>();
        for (NarehateRole role : NarehateRole.values()) {
            int[] home = null;
            for (int i = -HALF; i <= HALF && home == null; i++) {
                for (int j = -HALF; j <= HALF; j++) {
                    if (homes[i + HALF][j + HALF] == role.ordinal()) {
                        home = new int[] {ci + i, cj + j};
                        break;
                    }
                }
            }
            int[] bed = at.locate(home[0], home[1], HX + HW - 2, HZ + HL - 2);
            int[] work = switch (role.work()) {
                case HOME -> at.locate(home[0], home[1], HX + HW / 2, HZ - 2);
                case MARKET -> at.locate(ci - 1, cj, 8, 8);
                case TAVERN -> at.locate(ci + 1, cj, 7, 6);
                case GARDEN -> at.locate(ci, cj - 1, 7, 3);
                case SQUARE -> at.locate(ci, cj, role == NarehateRole.FERROW ? 12 : 4, role == NarehateRole.FERROW ? 3 : 10);
            };
            out.add(new Dweller(role, bed, work));
        }
        return out;
    }

    /** World position {x, feet d, z} of a spot (u, v) of the lot of cell (ci, cj). */
    interface Locator {
        int[] locate(int ci, int cj, int u, int v);
    }
}
