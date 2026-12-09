package fr.abysse.worldgen.shape;

import java.util.ArrayList;
import java.util.List;

/**
 * A way from one terrace of the city down to the next one (or a collapse that is not a way).
 * Everything is in coordinates relative to the centre of the Abyss ({@code lx}, {@code lz}).
 */
abstract class CityLink {
    enum Type {
        /** Monumental stairs: down a street, through the terrace, flying on arches to the street below. */
        STAIRS,
        /** Round tower standing on the lower terrace, its spiral stairs open in the upper one. */
        SPIRAL,
        /** Sewer: a ladder down a manhole, a tunnel in the terrace, a ladder on a pillar to the street below. */
        SEWER,
        /** A tower fallen through a collapse: walk down its back. */
        FALLEN,
        /** A collapse of the terrace: no way down, a heap of stones below. */
        COLLAPSE;

        /** Whether walking down it is safe (no long fall when stepping aside). */
        boolean safe() {
            return this == STAIRS || this == SPIRAL || this == SEWER;
        }
    }

    final Type type;
    /** Terrace it leaves (it arrives on {@code level + 1}). */
    final int level;
    /** Bounding box (local coordinates, inclusive). */
    int x0;
    int z0;
    int x1;
    int z1;
    int d0;
    int d1;
    /** Where a walker steps in on {@code level} and out on {@code level + 1}: {lx, feet d, lz}. */
    int[] entry;
    int[] exit;
    /** Lots of the city it clears: {level, ci, cj}. */
    final List<int[]> claims = new ArrayList<>();

    CityLink(Type type, int level) {
        this.type = type;
        this.level = level;
    }

    /** Part at a block of its box, or null where the terrace decides. */
    abstract CityPart at(AbyssCity city, int lx, int d, int lz);

    boolean contains(int lx, int d, int lz) {
        return lx >= x0 && lx <= x1 && lz >= z0 && lz <= z1 && d >= d0 && d <= d1;
    }

    boolean intersects(int ax0, int az0, int ax1, int az1, int ad0, int ad1) {
        return ax1 >= x0 && ax0 <= x1 && az1 >= z0 && az0 <= z1 && ad1 >= d0 && ad0 <= d1;
    }

    void claim(int level, int lx, int lz) {
        int ci = Math.floorDiv(lx, AbyssCity.CELL);
        int cj = Math.floorDiv(lz, AbyssCity.CELL);
        for (int[] c : claims) {
            if (c[0] == level && c[1] == ci && c[2] == cj) {
                return;
            }
        }
        claims.add(new int[] {level, ci, cj});
    }

    /** Claims every lot met by the box [ax0, ax1] × [az0, az1] on {@code level}. */
    void claimBox(int level, int ax0, int az0, int ax1, int az1) {
        for (int ci = Math.floorDiv(ax0, AbyssCity.CELL); ci <= Math.floorDiv(ax1, AbyssCity.CELL); ci++) {
            for (int cj = Math.floorDiv(az0, AbyssCity.CELL); cj <= Math.floorDiv(az1, AbyssCity.CELL); cj++) {
                claim(level, ci * AbyssCity.CELL, cj * AbyssCity.CELL);
            }
        }
    }

    void grow(int x, int d, int z) {
        x0 = Math.min(x0, x);
        x1 = Math.max(x1, x);
        z0 = Math.min(z0, z);
        z1 = Math.max(z1, z);
        d0 = Math.min(d0, d);
        d1 = Math.max(d1, d);
    }

    void startBox() {
        x0 = z0 = d0 = Integer.MAX_VALUE;
        x1 = z1 = d1 = Integer.MIN_VALUE;
    }

    /** A straight way along a street: {@code s} along the axis, {@code t} across it. */
    abstract static class Straight extends CityLink {
        final int ox;
        final int oz;
        final int ax;
        final int az;
        /** Across: {@code t} grows towards (px, pz). */
        final int px;
        final int pz;

        Straight(Type type, int level, int ox, int oz, int ax, int az) {
            super(type, level);
            this.ox = ox;
            this.oz = oz;
            this.ax = ax;
            this.az = az;
            this.px = Math.abs(az);
            this.pz = Math.abs(ax);
        }

        int along(int lx, int lz) {
            return (lx - ox) * ax + (lz - oz) * az;
        }

        int across(int lx, int lz) {
            return (lx - ox) * px + (lz - oz) * pz;
        }

        int colX(int s, int t) {
            return ox + s * ax + t * px;
        }

        int colZ(int s, int t) {
            return oz + s * az + t * pz;
        }
    }

    // ------------------------------------------------------------------ monumental stairs

    static final class Stairs extends Straight {
        static final int WIDTH = AbyssCity.STREET;
        final int top;
        final int length;
        final int under;

        /** Down the street of cell (ci, cj) that runs along (ax, az), from its crossing. */
        Stairs(AbyssCity city, int level, int ci, int cj, int ax, int az) {
            super(Type.STAIRS, level, origin(ci, ax), origin(cj, az), ax, az);
            this.under = city.under(level);
            int f = Integer.MAX_VALUE;
            for (int t = 0; t < WIDTH; t++) {
                f = Math.min(f, city.feet(level, colX(0, t), colZ(0, t)));
            }
            this.top = f;
            int s = 0;
            while (s < 400) {
                int deepest = Integer.MIN_VALUE;
                for (int t = 0; t < WIDTH; t++) {
                    deepest = Math.max(deepest, city.feet(level + 1, colX(s, t), colZ(s, t)));
                }
                if (step(s) >= deepest) {
                    break;
                }
                s++;
            }
            this.length = s;
            startBox();
            for (int i = 0; i <= length; i++) {
                for (int t = -1; t <= WIDTH; t++) {
                    grow(colX(i, t), top - 3, colZ(i, t));
                    grow(colX(i, t), city.feet(level + 1, colX(i, t), colZ(i, t)), colZ(i, t));
                    claim(level + 1, colX(i, Math.max(0, Math.min(WIDTH - 1, t))), colZ(i, Math.max(0, Math.min(WIDTH - 1, t))));
                    if (step(i) - 3 <= under) {
                        // The trench through the terrace it starts from.
                        claim(level, colX(i, Math.max(0, Math.min(WIDTH - 1, t))), colZ(i, Math.max(0, Math.min(WIDTH - 1, t))));
                    }
                }
            }
            claim(level, colX(-1, 1), colZ(-1, 1));
            this.entry = new int[] {colX(-1, 1), city.feet(level, colX(-1, 1), colZ(-1, 1)), colZ(-1, 1)};
            this.exit = new int[] {colX(length, 1), city.feet(level + 1, colX(length, 1), colZ(length, 1)), colZ(length, 1)};
        }

        /**
         * First block of the way along the axis. The street of a cell runs on its north (Z) or
         * west (X) side; going towards +axis the stairs start right after the crossing, going
         * towards -axis right before it.
         */
        private static int origin(int c, int a) {
            if (a > 0) {
                return c * AbyssCity.CELL + AbyssCity.STREET;
            } else if (a < 0) {
                return c * AbyssCity.CELL - 1;
            }
            return c * AbyssCity.CELL;
        }

        /** Feet on step s. */
        int step(int s) {
            return top + 1 + s;
        }

        @Override
        CityPart at(AbyssCity city, int lx, int d, int lz) {
            int s = along(lx, lz);
            int t = across(lx, lz);
            if (s < 0 || s > length || t < -1 || t > WIDTH) {
                return null;
            }
            int f = step(s);
            int floor = city.feet(level + 1, lx, lz);
            if (t >= 0 && t < WIDTH) {
                if (f >= floor) {
                    return null;
                }
                int open = f - 5 <= under ? top - 3 : f - 4;
                if (d >= open && d <= f) {
                    return CityPart.AIR;
                }
                if (d == f + 1) {
                    return CityPart.stair(-ax, -az);
                }
                if (d == f + 2) {
                    return CityPart.TRIM;
                }
                if (d > under && d <= floor) {
                    int m = Math.floorMod(s, 8);
                    if (m == 4 && (t == 0 || t == WIDTH - 1)) {
                        return CityPart.TRIM;
                    }
                    int extra = 2 - (int) Math.round(2.0 * Math.abs(m - 4) / 4.0);
                    if (d <= f + 2 + extra) {
                        return CityPart.WALL;
                    }
                }
                return null;
            }
            // Parapets where the stairs fly over the lower terrace.
            if (f > under + 1 && d == f && f < floor - 1) {
                return CityPart.WALL;
            }
            return null;
        }
    }

    // ------------------------------------------------------------------ spiral tower

    static final class Spiral extends CityLink {
        static final int PITCH = 10;
        static final double OUTER = 6.5;
        static final double INNER = 5.5;
        static final double CORE = 1.5;
        final double cx;
        final double cz;
        final int top;
        final int bottom;
        final int under;
        /** Angles of the bottom door. */
        final double door0;
        final double door1;

        /** In the lot of cell (ci, cj): the tower stands on {@code level + 1}, its stairs open in {@code level}. */
        Spiral(AbyssCity city, int level, int ci, int cj) {
            super(Type.SPIRAL, level);
            this.cx = ci * AbyssCity.CELL + AbyssCity.STREET + CityLots.SIZE / 2.0;
            this.cz = cj * AbyssCity.CELL + AbyssCity.STREET + CityLots.SIZE / 2.0;
            int lotX = ci * AbyssCity.CELL + AbyssCity.STREET;
            int lotZ = cj * AbyssCity.CELL + AbyssCity.STREET;
            this.top = city.feet(level, lotX, lotZ);
            this.bottom = city.feet(level + 1, lotX, lotZ);
            this.under = city.under(level);
            int landing = Math.floorMod(bottom - top, PITCH);
            this.door0 = (landing + 0.5) * 2 * Math.PI / PITCH;
            this.door1 = (landing + 2.5) * 2 * Math.PI / PITCH;
            x0 = (int) Math.floor(cx - OUTER) - 1;
            x1 = (int) Math.ceil(cx + OUTER);
            z0 = (int) Math.floor(cz - OUTER) - 1;
            z1 = (int) Math.ceil(cz + OUTER);
            d0 = top;
            d1 = bottom;
            claim(level, lotX, lotZ);
            claim(level + 1, lotX, lotZ);
            this.entry = new int[] {(int) Math.floor(cx), top, lotZ};
            double mid = (door0 + door1) / 2;
            int ex = (int) Math.floor(cx + 8.0 * Math.sin(mid));
            int ez = (int) Math.floor(cz - 8.0 * Math.cos(mid));
            this.exit = new int[] {ex, city.feet(level + 1, ex, ez), ez};
        }

        private boolean inDoor(double phi) {
            double turn = 2 * Math.PI;
            double rel = phi - door0;
            rel -= turn * Math.floor(rel / turn);
            return rel <= door1 - door0;
        }

        @Override
        CityPart at(AbyssCity city, int lx, int d, int lz) {
            double dx = lx + 0.5 - cx;
            double dz = lz + 0.5 - cz;
            double rho = Math.sqrt(dx * dx + dz * dz);
            if (rho >= OUTER || d < top || d > bottom) {
                return null;
            }
            double phi = Math.atan2(dx, -dz);
            if (phi < 0) {
                phi += 2 * Math.PI;
            }
            int a = Math.min(PITCH - 1, (int) (phi * PITCH / (2 * Math.PI)));
            if (rho >= INNER) {
                if (d == top) {
                    // Parapet, open on the north (towards the street) where the stairs start.
                    return phi < 1.0 ? CityPart.AIR : CityPart.TRIM;
                }
                if (d >= bottom - 2 && inDoor(phi)) {
                    return CityPart.AIR;
                }
                if (d > under && Math.floorMod(d, 7) <= 1 && ((int) (phi * 8 / Math.PI)) % 2 == 0) {
                    return CityPart.AIR;
                }
                return CityPart.WALL;
            }
            if (rho < CORE) {
                return d == top ? CityPart.AIR : CityPart.TRIM;
            }
            if (d == top) {
                // A railing on the last column, where the first turn drops away below.
                return a == PITCH - 1 ? CityPart.TRIM : CityPart.AIR;
            }
            return Math.floorMod(d - top - 1 - a, PITCH) == 0 ? CityPart.PAVING : CityPart.AIR;
        }
    }

    // ------------------------------------------------------------------ sewer

    static final class Sewer extends Straight {
        static final int TUNNEL = 12;
        final int surface;
        final int bottom;
        final int under;

        /** From the crossing of cell (ci, cj) along (ax, az). */
        Sewer(AbyssCity city, int level, int ci, int cj, int ax, int az) {
            super(Type.SEWER, level, ci * AbyssCity.CELL + 1, cj * AbyssCity.CELL + 1, ax, az);
            this.surface = city.feet(level, ox, oz);
            this.under = city.under(level);
            this.bottom = city.feet(level + 1, colX(TUNNEL, 0), colZ(TUNNEL, 0));
            startBox();
            for (int s = -1; s <= TUNNEL + 1; s++) {
                for (int t = 0; t <= 1; t++) {
                    grow(colX(s, t), surface, colZ(s, t));
                    grow(colX(s, t), bottom, colZ(s, t));
                }
            }
            claim(level, ox, oz);
            claim(level + 1, colX(TUNNEL, 0), colZ(TUNNEL, 0));
            claim(level + 1, colX(TUNNEL + 1, 0), colZ(TUNNEL + 1, 0));
            this.entry = new int[] {colX(-1, 0), city.feet(level, colX(-1, 0), colZ(-1, 0)), colZ(-1, 0)};
            this.exit = new int[] {colX(TUNNEL, 1), city.feet(level + 1, colX(TUNNEL, 1), colZ(TUNNEL, 1)), colZ(TUNNEL, 1)};
        }

        @Override
        CityPart at(AbyssCity city, int lx, int d, int lz) {
            int s = along(lx, lz);
            int t = across(lx, lz);
            if (t < 0 || t > 1 || s < 0 || s > TUNNEL + 1) {
                return null;
            }
            if (s == 0 && t == 0 && d > surface && d <= surface + 5) {
                return CityPart.ladder(ax, az);
            }
            if (s <= TUNNEL && d >= surface + 3 && d <= surface + 5) {
                return s == TUNNEL && t == 0 ? CityPart.ladder(-ax, -az) : CityPart.AIR;
            }
            if (s == TUNNEL && t == 0 && d > surface + 5 && d <= bottom) {
                return CityPart.ladder(-ax, -az);
            }
            if (s == TUNNEL + 1 && t == 0 && d > under && d <= bottom) {
                return CityPart.TRIM;
            }
            return null;
        }
    }

    // ------------------------------------------------------------------ fallen tower

    static final class Fallen extends Straight {
        static final int RADIUS = 3;
        static final double SLOPE = 0.7;
        static final double COS = 1.0 / Math.sqrt(1.0 + SLOPE * SLOPE);
        final int ground;
        final int crest;
        final int ramp;
        final int length;
        final int under;
        final double hx;
        final double hz;
        final double holeRadius;

        /** Its upper end on {@code level} at column (ox, oz), lying along (ax, az). */
        Fallen(AbyssCity city, int level, int ox, int oz, int ax, int az) {
            super(Type.FALLEN, level, ox, oz, ax, az);
            this.under = city.under(level);
            this.ground = city.feet(level, ox, oz);
            this.crest = ground - RADIUS;
            this.ramp = RADIUS;
            int s = 0;
            while (s < 400 && topBlock(s) - 1 < city.feet(level + 1, colX(s, 0), colZ(s, 0))) {
                s++;
            }
            this.length = s;
            int sa = 0;
            while (topBlock(sa) < ground - 1) {
                sa++;
            }
            int sb = sa;
            while (topBlock(sb) <= under + 1) {
                sb++;
            }
            double mid = (sa + sb) / 2.0;
            this.hx = ox + 0.5 + mid * ax;
            this.hz = oz + 0.5 + mid * az;
            this.holeRadius = (sb - sa) / 2.0 + 4.0;
            startBox();
            for (int i = -ramp - 1; i <= length; i++) {
                for (int t = -RADIUS; t <= RADIUS; t++) {
                    grow(colX(i, t), crest, colZ(i, t));
                    grow(colX(i, t), city.feet(level + 1, colX(i, t), colZ(i, t)), colZ(i, t));
                    claim(i <= sa ? level : level + 1, colX(i, t), colZ(i, t));
                }
            }
            int reach = (int) Math.ceil(holeRadius) + 1;
            grow((int) Math.floor(hx) - reach, ground, (int) Math.floor(hz) - reach);
            grow((int) Math.floor(hx) + reach, under, (int) Math.floor(hz) + reach);
            claimBox(level, (int) Math.floor(hx) - reach, (int) Math.floor(hz) - reach, (int) Math.floor(hx) + reach, (int) Math.floor(hz) + reach);
            this.entry = new int[] {colX(-ramp - 2, 0), city.feet(level, colX(-ramp - 2, 0), colZ(-ramp - 2, 0)), colZ(-ramp - 2, 0)};
            this.exit = new int[] {colX(length + 1, 0), city.feet(level + 1, colX(length + 1, 0), colZ(length + 1, 0)), colZ(length + 1, 0)};
        }

        /** First solid row of the back of the tower at column s. */
        int topBlock(int s) {
            return (int) Math.ceil(crest + 1 + SLOPE * s - 0.5);
        }

        boolean inHole(int lx, int lz) {
            double dx = lx + 0.5 - hx;
            double dz = lz + 0.5 - hz;
            return dx * dx + dz * dz < holeRadius * holeRadius;
        }

        @Override
        CityPart at(AbyssCity city, int lx, int d, int lz) {
            int s = along(lx, lz);
            int t = across(lx, lz);
            CityPart part = tower(city, lx, d, lz, s, t);
            if (part != null) {
                return part;
            }
            if (d > city.feet(level, lx, lz) && d <= under && inHole(lx, lz)) {
                return CityPart.AIR;
            }
            return null;
        }

        private CityPart tower(AbyssCity city, int lx, int d, int lz, int s, int t) {
            if (s >= -ramp && s < 0 && Math.abs(t) <= 1) {
                // A heap of stones to climb onto its back.
                int feet = ground - 1 - (s + ramp);
                if (d == feet + 1) {
                    return CityPart.rubble(ax, az);
                }
                return d > feet + 1 && d <= ground ? CityPart.RUBBLE : null;
            }
            if (s < 0 || s > length || Math.abs(t) > RADIUS) {
                return null;
            }
            double axis = crest + 1 + SLOPE * s + RADIUS / COS;
            double dv = (d + 0.5 - axis) * COS;
            double dist = Math.sqrt(t * t + dv * dv);
            if (dist > RADIUS) {
                return null;
            }
            if (d > city.feet(level + 1, lx, lz)) {
                return null;
            }
            if (d <= under && d > city.feet(level, lx, lz) && !inHole(lx, lz)) {
                return null;
            }
            if (dist > RADIUS - 1.1) {
                int m = Math.floorMod(s, 7);
                if (Math.abs(t) >= 2 && m >= 3 && m <= 4 && Math.abs(dv) < 1.2) {
                    return CityPart.AIR;
                }
                return m == 0 ? CityPart.TRIM : CityPart.WALL;
            }
            return CityPart.AIR;
        }
    }

    // ------------------------------------------------------------------ collapse

    static final class Collapse extends CityLink {
        final double cx;
        final double cz;
        final double radius;
        final double phase;
        final int under;

        Collapse(AbyssCity city, int level, int ci, int cj, double radius, double phase) {
            super(Type.COLLAPSE, level);
            this.cx = ci * AbyssCity.CELL + AbyssCity.STREET + CityLots.SIZE / 2.0;
            this.cz = cj * AbyssCity.CELL + AbyssCity.STREET + CityLots.SIZE / 2.0;
            this.radius = radius;
            this.phase = phase;
            this.under = city.under(level);
            int reach = (int) Math.ceil(radius * 1.2) + 2;
            x0 = (int) Math.floor(cx) - reach;
            x1 = (int) Math.floor(cx) + reach;
            z0 = (int) Math.floor(cz) - reach;
            z1 = (int) Math.floor(cz) + reach;
            d0 = city.feetBase(level) - AbyssCity.STEP * AbyssCity.MAX_BAND;
            d1 = city.feetBase(level + 1) + AbyssCity.STEP * AbyssCity.MAX_BAND;
            claimBox(level, x0, z0, x1, z1);
            claimBox(level + 1, x0, z0, x1, z1);
        }

        @Override
        CityPart at(AbyssCity city, int lx, int d, int lz) {
            double dx = lx + 0.5 - cx;
            double dz = lz + 0.5 - cz;
            double rho = Math.sqrt(dx * dx + dz * dz);
            if (d <= under) {
                double edge = radius * (1.0 + 0.2 * Math.sin(3.0 * Math.atan2(dz, dx) + phase));
                return rho < edge && d > city.feet(level, lx, lz) ? CityPart.AIR : null;
            }
            int floor = city.feet(level + 1, lx, lz);
            int heap = (int) (4.0 - rho * 0.45);
            return d <= floor && d > floor - heap ? CityPart.RUBBLE : null;
        }
    }
}
