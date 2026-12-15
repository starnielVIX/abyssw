package fr.abysse.worldgen.shape;

import java.util.ArrayList;
import java.util.List;

/**
 * « Le Fanal »: a giant mushroom about 160 m tall, its cap 160 m wide, standing in a cave cut into
 * the cliff of the spiral a short walk from the elevator foot. The cave opens on the second turn of
 * the spiral, whose street runs onto its floor; its back is the wall of the Abyss. Hot springs with
 * travertine rims and glowing plants (moss, azalea, small shining mushrooms, lichen, glow berries
 * hanging from the roof) fill the floor around the trunk.
 *
 * <p>The living city of the Narehates ({@link CityVillage}) is inside the hollow trunk: five storeys,
 * each a cross of five lots on the grid of the city, joined by flights of stairs in the corners;
 * four doors on the ground floor, windows all round, lanterns.
 *
 * <p>Local coordinates as in {@link AbyssCity}; {@code y} counts rows above the ground floor (0 =
 * feet on the floor of the cave).
 */
final class CityMushroom {
    /** Radius of the cave (around its own centre, behind the trunk). */
    static final double CAVE = 95;
    /** Inside of the trunk, its usual outer radius, the flare of its foot. */
    static final double HOLLOW = 32;
    static final double TRUNK = 35;
    static final double FLARE = 10;
    /** Radius of the cap. */
    static final double CAP = 80;
    /** Rows of a storey and the last row of the hollow trunk. */
    static final int STOREY = 12;
    static final int HOLLOW_TOP = CityVillage.STOREYS * STOREY - 3;

    final double nx;
    final double nz;
    /** Axis of the trunk: the middle of the middle lot of the grid cell (vci, vcj). */
    final int vci;
    final int vcj;
    final double mx;
    final double mz;
    /** Feet on the floor of the cave and first row of the cave (under the street above). */
    final int floor;
    final int ceiling;
    /** Height of the top of the cap above the floor. */
    final int height;
    final long seed;
    final CityVillage village;
    /** Hot springs: {x, z, radius}. */
    final List<double[]> springs = new ArrayList<>();
    final int x0;
    final int z0;
    final int x1;
    final int z1;

    CityMushroom(double nx, double nz, int vci, int vcj, int floor, int ceiling, long seed) {
        this.nx = nx;
        this.nz = nz;
        this.vci = vci;
        this.vcj = vcj;
        this.mx = vci * AbyssCity.CELL + AbyssCity.STREET + CityLots.SIZE / 2.0;
        this.mz = vcj * AbyssCity.CELL + AbyssCity.STREET + CityLots.SIZE / 2.0;
        this.floor = floor;
        this.ceiling = ceiling;
        this.height = floor - ceiling - 3;
        this.seed = seed;
        this.village = new CityVillage(AbyssNoise.mix(seed ^ 0x76696c6c616765L));
        double reach = CAP * 1.12 + 4;
        x0 = (int) Math.floor(Math.min(nx - CAVE, mx - reach)) - 1;
        x1 = (int) Math.ceil(Math.max(nx + CAVE, mx + reach)) + 1;
        z0 = (int) Math.floor(Math.min(nz - CAVE, mz - reach)) - 1;
        z1 = (int) Math.ceil(Math.max(nz + CAVE, mz + reach)) + 1;
        // Hot springs on the floor of the cave, away from the trunk and its doors.
        java.util.SplittableRandom random = new java.util.SplittableRandom(seed);
        for (int attempt = 0; attempt < 400 && springs.size() < 9; attempt++) {
            double a = random.nextDouble() * Math.PI * 2;
            double r = TRUNK + FLARE + 8 + random.nextDouble() * 40;
            double sx = mx + r * Math.cos(a);
            double sz = mz + r * Math.sin(a);
            double size = 2.5 + random.nextDouble() * 3.5;
            double door = Math.abs(Math.IEEEremainder(a, Math.PI / 2));
            if (door < 0.3 || Math.hypot(sx - nx, sz - nz) > CAVE - size - 6) {
                continue;
            }
            boolean clear = true;
            for (double[] s : springs) {
                clear &= Math.hypot(s[0] - sx, s[1] - sz) > s[2] + size + 4;
            }
            if (clear) {
                springs.add(new double[] {sx, sz, size});
            }
        }
    }

    boolean contains(int lx, int d, int lz) {
        return lx >= x0 && lx <= x1 && lz >= z0 && lz <= z1 && d >= ceiling && d <= floor + 3;
    }

    boolean touches(int ax0, int az0, int ax1, int az1, int ad0, int ad1) {
        return ax1 >= x0 && ax0 <= x1 && az1 >= z0 && az0 <= z1 && ad1 >= ceiling && ad0 <= floor + 3;
    }

    boolean inCave(int lx, int lz) {
        double dx = lx + 0.5 - nx;
        double dz = lz + 0.5 - nz;
        return dx * dx + dz * dz < CAVE * CAVE;
    }

    /** Whether the block lies in the hollow trunk, from the ground floor to the last storey. */
    boolean inVillage(int lx, int d, int lz) {
        double dx = lx + 0.5 - mx;
        double dz = lz + 0.5 - mz;
        int y = floor - d;
        return y >= 0 && y <= HOLLOW_TOP && dx * dx + dz * dz < HOLLOW * HOLLOW;
    }

    /** Feet of storey k. */
    int storeyFeet(int k) {
        return floor - STOREY * k;
    }

    /** Slot of the lot of cell (ci, cj) on storey k, or -1. */
    int slot(int k, int ci, int cj) {
        int di = ci - vci;
        int dj = cj - vcj;
        for (int a = 0; a < CityVillage.ARMS; a++) {
            if (CityVillage.ARM[a][0] == di && CityVillage.ARM[a][1] == dj) {
                return k * CityVillage.ARMS + a;
            }
        }
        return -1;
    }

    CityLots.Lot lot(int slot) {
        return village.lot(slot, AbyssNoise.mix(seed ^ 0x6C6F74L ^ slot * 0x9E3779B97F4A7C15L));
    }

    /** World-local position {lx, feet d, lz} of a spot (u, v) of the lot of a slot. */
    int[] locate(int slot, int u, int v) {
        int k = slot / CityVillage.ARMS;
        int[] arm = CityVillage.ARM[slot % CityVillage.ARMS];
        int lx = (vci + arm[0]) * AbyssCity.CELL + AbyssCity.STREET + u;
        int lz = (vcj + arm[1]) * AbyssCity.CELL + AbyssCity.STREET + v;
        return new int[] {lx, storeyFeet(k), lz};
    }

    // ------------------------------------------------------------------------------- shape

    private double trunkRadius(int y, double phi) {
        double base = y <= HOLLOW_TOP ? TRUNK : TRUNK - (y - HOLLOW_TOP) * 0.05;
        double flare = FLARE * Math.exp(-Math.max(0, y) / 7.0);
        double gnarl = 2.5 * (0.5 + 0.5 * Math.sin(phi * 5 + y / 9.0 + (seed & 63)))
                + 1.5 * (0.5 + 0.5 * Math.sin(phi * 3 - y / 13.0 + (seed >>> 6 & 63)));
        return base + flare + gnarl;
    }

    private double capRim(double phi) {
        return CAP * (1 + 0.07 * Math.sin(phi * 5 + (seed >>> 12 & 63)) + 0.04 * Math.sin(phi * 11 + (seed >>> 18 & 63)));
    }

    private double capTop(double rho) {
        double t = rho / CAP;
        return height - 30 * t * t;
    }

    private double capBottom(double rho) {
        double t = rho / CAP;
        return height - 34 - 18 * t * t;
    }

    private long column(int lx, int lz) {
        return Math.floorMod(AbyssNoise.mix(seed ^ lx * 0x9E3779B97F4A7C15L ^ lz * 0xC2B2AE3D27D4EB4FL), 1000L);
    }

    CityPart at(AbyssCity city, int lx, int d, int lz) {
        if (!contains(lx, d, lz)) {
            return null;
        }
        double dx = lx + 0.5 - mx;
        double dz = lz + 0.5 - mz;
        double rho = Math.sqrt(dx * dx + dz * dz);
        double phi = Math.atan2(dz, dx);
        int y = floor - d;
        if (y >= -1 && rho < trunkRadius(y, phi) && y < capBottom(rho) + 1) {
            return trunk(city, lx, d, lz, rho, phi, y);
        }
        if (rho < CAP * 1.12) {
            CityPart cap = cap(city, lx, d, lz, rho, phi, y);
            if (cap != null) {
                return cap;
            }
        }
        if (!inCave(lx, lz)) {
            return null;
        }
        if (d > floor) {
            return ground(city, lx, d, lz);
        }
        return plants(city, lx, d, lz, y);
    }

    private CityPart trunk(AbyssCity city, int lx, int d, int lz, double rho, double phi, int y) {
        int ox = (int) Math.floor(lx + 0.5 - mx);
        int oz = (int) Math.floor(lz + 0.5 - mz);
        if (y == -1) {
            return rho < HOLLOW ? CityPart.PAVING : CityPart.TRUNK;
        }
        if (y <= HOLLOW_TOP && rho < HOLLOW) {
            return inside(city, lx, d, lz, ox, oz, y);
        }
        if (y <= HOLLOW_TOP) {
            // Four doors on the ground floor, windows on every storey.
            boolean door = y <= 6 && (Math.abs(oz + 0.5) <= 2.5 && Math.abs(ox + 0.5) >= 28 || Math.abs(ox + 0.5) <= 2.5 && Math.abs(oz + 0.5) >= 28);
            if (door) {
                return CityPart.AIR;
            }
            int h = Math.floorMod(y, STOREY);
            if (h >= 3 && h <= 6 && !(y < STOREY && Math.abs(Math.IEEEremainder(phi, Math.PI / 2)) < 0.35)) {
                double width = 2 * Math.PI / 20;
                double mid = (Math.floor(CityPiece.turn(phi) / width) + 0.5) * width;
                int sector = (int) Math.floor(CityPiece.turn(phi) / width);
                if (sector % 2 == 0 && Math.abs(CityPiece.turn(phi) - mid) * HOLLOW < 1.2) {
                    return CityPart.AIR;
                }
            }
        }
        if (rho >= trunkRadius(y, phi) - 1 && y > 6 && city.mossy(lx, d, lz)) {
            return CityPart.MOSS_BLOCK;
        }
        return city.bumps(lx, d, lz) > 0.25 ? CityPart.TRUNK_ALT : CityPart.TRUNK;
    }

    /** Inside the hollow trunk: storeys, lots, stairs, lights. */
    private CityPart inside(AbyssCity city, int lx, int d, int lz, int ox, int oz, int y) {
        int k = Math.floorDiv(y, STOREY);
        int h = y - k * STOREY;
        if (h >= STOREY - 2) {
            // The floor of the storey above (two rows), open over the flight that comes up.
            if (k + 1 >= CityVillage.STOREYS) {
                return CityPart.TRUNK;
            }
            int[] q = quadrant(k, ox, oz);
            if (q[0] >= 18 && q[0] <= 24 && q[1] >= 14 && q[1] <= 16) {
                return CityPart.AIR;
            }
            if (h == STOREY - 2 && CityLots.pepper(seed, lx, d, lz) < 30) {
                return CityPart.GOLD_LIGHT;
            }
            return CityPart.TRUNK_ALT;
        }
        // The flight up to the next storey.
        if (k + 1 < CityVillage.STOREYS) {
            int[] q = quadrant(k, ox, oz);
            if (q[0] >= 13 && q[0] <= 24 && q[1] >= 14 && q[1] <= 16) {
                int j = q[0] - 13;
                int[] s = SIGNS[k % 4];
                return h == j ? CityPart.stair(s[0], 0) : h < j ? CityPart.TRIM : CityPart.AIR;
            }
        }
        // The railing round the opening of the flight from below.
        if (k > 0 && h == 0) {
            int[] q = quadrant(k - 1, ox, oz);
            boolean side = (q[1] == 13 || q[1] == 17) && q[0] >= 17 && q[0] <= 24;
            boolean end = q[0] == 17 && q[1] >= 14 && q[1] <= 16;
            if (side || end) {
                return CityPart.TRIM;
            }
        }
        int ci = Math.floorDiv(lx, AbyssCity.CELL);
        int cj = Math.floorDiv(lz, AbyssCity.CELL);
        int px = Math.floorMod(lx, AbyssCity.CELL);
        int pz = Math.floorMod(lz, AbyssCity.CELL);
        if (px >= AbyssCity.STREET && pz >= AbyssCity.STREET) {
            int slot = slot(k, ci, cj);
            if (slot >= 0) {
                return CityLots.part(lot(slot), px - AbyssCity.STREET, pz - AbyssCity.STREET, h, lx, d, lz, city.noise(), seed);
            }
        }
        // Lantern posts at the corners of the middle lot, lanterns hanging over the outer street.
        boolean post = (ox == 9 || ox == -10) && (oz == 9 || oz == -10);
        if (post) {
            return h <= 1 ? CityPart.POST : h == 2 ? CityPart.LANTERN : CityPart.AIR;
        }
        boolean hanging = ox == 0 && (oz == 29 || oz == -30) || oz == 0 && (ox == 29 || ox == -30);
        if (hanging && h == STOREY - 3) {
            return CityPart.HANGING_LANTERN;
        }
        return CityPart.AIR;
    }

    /** Signs of the quadrant of the flight from storey k. */
    private static final int[][] SIGNS = {{1, 1}, {1, -1}, {-1, -1}, {-1, 1}};

    /** Offsets folded into the quadrant of the flight from storey k: {along the flight, across it}. */
    private static int[] quadrant(int k, int ox, int oz) {
        int[] s = SIGNS[Math.floorMod(k, 4)];
        int qx = s[0] > 0 ? ox : -1 - ox;
        int qz = s[1] > 0 ? oz : -1 - oz;
        return new int[] {qx, qz};
    }

    private CityPart cap(AbyssCity city, int lx, int d, int lz, double rho, double phi, int y) {
        double rim = capRim(phi);
        double top = capTop(rho);
        double bottom = capBottom(rho);
        if (rho >= rim) {
            return null;
        }
        if (y > top) {
            return y <= top + 1.5 && city.tuft(lx, d, lz) ? CityPart.AZALEA : null;
        }
        if (y < bottom) {
            // Gills under the cap and glow berries hanging from it.
            if (y >= bottom - 3 && rho > TRUNK + 3 && rho < rim - 3) {
                int sector = (int) Math.floor(CityPiece.turn(phi) * 72 / (2 * Math.PI));
                if (sector % 4 == 0) {
                    return CityPart.TRUNK_ALT;
                }
            }
            long c = column(lx, lz);
            if (c < 30 && rho > TRUNK + 5 && rho < rim - 4) {
                int length = 3 + (int) (c % 10);
                int below = (int) Math.ceil(bottom) - y;
                if (below >= 1 && below <= length) {
                    return below == length ? CityPart.GLOW_VINE_TIP : CityPart.GLOW_VINE;
                }
            }
            return null;
        }
        if (y >= top - 1.5) {
            return CityPart.MOSS_BLOCK;
        }
        if (y < bottom + 1) {
            return CityLots.pepper(seed, lx, d, lz) < 70 ? CityPart.SHROOMLIGHT : CityPart.CAP;
        }
        return CityPart.CAP;
    }

    /** Spring at a column: {distance to its centre, radius}, or null. */
    private double[] spring(int lx, int lz) {
        for (double[] s : springs) {
            double q = Math.hypot(lx + 0.5 - s[0], lz + 0.5 - s[1]);
            if (q < s[2]) {
                return new double[] {q, s[2]};
            }
        }
        return null;
    }

    /** Floor of the cave and what lies under it. */
    private CityPart ground(AbyssCity city, int lx, int d, int lz) {
        double[] s = spring(lx, lz);
        if (s != null) {
            double q = s[0];
            double size = s[1];
            if (d == floor + 1) {
                return q < size - 1 ? CityPart.WATER : CityPart.TRAVERTINE;
            }
            if (d == floor + 2) {
                return q < size - 2.2 ? CityPart.WATER : CityPart.TRAVERTINE;
            }
            if (d == floor + 3) {
                return q < 0.9 ? CityPart.STEAM_VENT : CityPart.TRAVERTINE;
            }
            return CityPart.ROCK;
        }
        if (d > floor + 1) {
            return CityPart.ROCK;
        }
        return city.groundCover(lx, lz);
    }

    /** Above the floor of the cave: rims, plants, glowing things, the glow berries of its roof. */
    private CityPart plants(AbyssCity city, int lx, int d, int lz, int y) {
        double[] s = spring(lx, lz);
        if (s != null) {
            return y == 0 && s[0] >= s[1] - 1 && CityLots.pepper(seed, lx, d, lz) < 500 ? CityPart.TRAVERTINE : CityPart.AIR;
        }
        long c = column(lx, lz);
        if (city.roofed(lx, lz, ceiling)) {
            // The roof of the cave: glowing lichen and glow berries.
            if (c >= 900 && c < 950) {
                int length = 4 + (int) (c % 15);
                int below = d - ceiling;
                if (below < length) {
                    return CityPart.GLOW_VINE;
                }
                if (below == length) {
                    return CityPart.GLOW_VINE_TIP;
                }
            } else if (d == ceiling && CityLots.pepper(seed ^ 0x726f6f66L, lx, d, lz) < 250) {
                return CityPart.GLOW_LICHEN;
            }
        }
        if (c < 5) {
            // A small shining mushroom.
            return y <= 1 ? CityPart.TRUNK_ALT : y == 2 ? CityPart.SHROOMLIGHT : CityPart.AIR;
        }
        if (y == 0) {
            if (c < 30) {
                return CityPart.AZALEA;
            }
            CityPart cover = city.groundCover(lx, lz);
            int pepper = CityLots.pepper(seed ^ 0x706c616e74L, lx, d, lz);
            if (cover == CityPart.MOSS_BLOCK && pepper < 350) {
                return CityPart.MOSS;
            }
            if (pepper < 110) {
                return CityPart.FLOOR_LICHEN;
            }
        }
        if (y == 1 && c < 12) {
            return CityPart.AZALEA;
        }
        return CityPart.AIR;
    }

    /** Chests of the dwellers: {lx, d, lz, hash}. */
    List<long[]> chests() {
        List<long[]> out = new ArrayList<>();
        for (int slot = 0; slot < CityVillage.ARMS * CityVillage.STOREYS; slot++) {
            CityLots.Lot lot = lot(slot);
            for (int[] chest : CityVillage.chests(lot)) {
                int[] at = locate(slot, chest[0], chest[2]);
                out.add(new long[] {at[0], at[1] - chest[1], at[2], lot.hash() ^ chest[0] * 31L ^ chest[2]});
            }
        }
        return out;
    }
}
