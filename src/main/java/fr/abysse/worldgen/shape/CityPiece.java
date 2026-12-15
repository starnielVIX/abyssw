package fr.abysse.worldgen.shape;

/**
 * A structure of the city of layer 6 that the streets of the spiral do not draw: the ways down from
 * one turn of the spiral to the next, and the megastructures (tilted towers, arches, mossy domes,
 * ruins hanging from the floor of the sea, towers lying in the streets). Everything is in coordinates
 * relative to the centre of the Abyss ({@code lx}, {@code lz}); depths are global.
 */
abstract class CityPiece {
    /** Bounding box (inclusive). */
    int x0;
    int z0;
    int x1;
    int z1;
    int d0;
    int d1;

    /** Part at a block of the box, or null where the city decides. */
    abstract CityPart at(AbyssCity city, int lx, int d, int lz);

    /** Whether the piece may put something in the box: its bounding box unless a piece knows better. */
    boolean touches(int ax0, int az0, int ax1, int az1, int ad0, int ad1) {
        return ax1 >= x0 && ax0 <= x1 && az1 >= z0 && az0 <= z1 && ad1 >= d0 && ad0 <= d1;
    }

    boolean contains(int lx, int d, int lz) {
        return lx >= x0 && lx <= x1 && lz >= z0 && lz <= z1 && d >= d0 && d <= d1;
    }

    /** Ground footprint used to keep pieces apart: {x0, z0, x1, z1}. */
    int[] footprint() {
        return new int[] {x0, z0, x1, z1};
    }

    void box(double cx, double cz, double reach, int top, int bottom) {
        x0 = (int) Math.floor(cx - reach) - 1;
        x1 = (int) Math.ceil(cx + reach) + 1;
        z0 = (int) Math.floor(cz - reach) - 1;
        z1 = (int) Math.ceil(cz + reach) + 1;
        d0 = top;
        d1 = bottom;
    }

    /** Angle in [0, 2π) of the direction {dx, dz}. */
    static double angle(double dx, double dz) {
        double a = Math.atan2(dz, dx);
        return a < 0 ? a + 2 * Math.PI : a;
    }

    /** Angle a brought into [0, 2π). */
    static double turn(double a) {
        double t = 2 * Math.PI;
        return a - t * Math.floor(a / t);
    }

    /** Medallion of the golden stone: a glowing heart in a carved ring, at (du, dv) from its centre. */
    static CityPart medallion(double du, double dv, CityPart plain) {
        double rho = Math.sqrt(du * du + dv * dv);
        if (rho < 1.3) {
            return CityPart.GOLD_LIGHT;
        }
        if (rho >= 2.2 && rho < 3.3) {
            return CityPart.GOLD_CARVING;
        }
        return plain;
    }

    // ================================================================== ways down

    /** A way from one turn of the spiral (band {@code band}) down to the next one. */
    abstract static class Way extends CityPiece {
        enum Type {
            /** Spiral stairs cut in the cliff under the street, a pavilion on top, a door at the foot. */
            STAIRWELL,
            /** A round tower standing at the foot of the cliff, its top bridged to the street above. */
            TOWER
        }

        final Type type;
        final int band;
        /** Where a walker steps in on {@code band} and out on {@code band + 1}: {lx, feet d, lz}. */
        int[] entry;
        int[] exit;

        Way(Type type, int band) {
            this.type = type;
            this.band = band;
        }
    }

    /**
     * Spiral stairs inside a cylinder, turning one sector per row: the shared part of both ways down.
     * Rows {@code top} (feet on the upper street) to {@code bottom} (feet on the lower one).
     */
    static final class Spiral {
        final double cx;
        final double cz;
        final double inner;
        final double outer;
        final int pitch;
        final int top;
        final int bottom;
        /** Angle where sector 0 starts. */
        final double phase;
        static final double CORE = 1.5;

        Spiral(double cx, double cz, double inner, double outer, int pitch, int top, int bottom, double phase) {
            this.cx = cx;
            this.cz = cz;
            this.inner = inner;
            this.outer = outer;
            this.pitch = pitch;
            this.top = top;
            this.bottom = bottom;
            this.phase = phase;
        }

        /** Sector where the stairs reach the bottom. */
        static int landing(int top, int bottom, int pitch) {
            return Math.floorMod(bottom - top, pitch);
        }

        /** Angle of the middle of the bottom door (two sectors past the landing, where nothing hangs low). */
        double doorAngle() {
            return phase + (landing(top, bottom, pitch) + 1.5) * 2 * Math.PI / pitch;
        }

        int sector(double phi) {
            return Math.min(pitch - 1, (int) (turn(phi - phase) * pitch / (2 * Math.PI)));
        }

        /** Part inside the stairwell (rho &lt; inner), rows top..bottom + 1. */
        CityPart inside(double rho, double phi, int d) {
            if (d == bottom + 1) {
                return CityPart.FLOOR;
            }
            if (rho < CORE) {
                return d == top ? CityPart.AIR : CityPart.TRIM;
            }
            int a = sector(phi);
            if (d == top) {
                // A railing on the last sector, where the first turn drops away below.
                return a == pitch - 1 ? CityPart.TRIM : CityPart.AIR;
            }
            return Math.floorMod(d - top - 1 - a, pitch) == 0 ? CityPart.PAVING : CityPart.AIR;
        }
    }

    /** Spiral stairs cut into the cliff under the inner edge of a street. */
    static final class Stairwell extends Way {
        static final double OUTER = 6.5;
        static final double INNER = 5.5;
        static final int PITCH = 10;
        /** Distance from the centre of the stairwell to the face of the cliff. */
        static final double DEPTH = 9.0;
        static final int PAVILION = 5;
        final Spiral spiral;
        /** Unit vector from the centre towards the face (towards the axis of the Abyss). */
        final double fx;
        final double fz;

        /**
         * @param cx  centre, {@link #DEPTH} blocks behind the face
         * @param fx  unit vector towards the face
         * @param top feet on the street above, {@code bottom} feet on the street below
         */
        Stairwell(int band, double cx, double cz, double fx, double fz, int top, int bottom) {
            super(Type.STAIRWELL, band);
            this.fx = fx;
            this.fz = fz;
            int landing = Spiral.landing(top, bottom, PITCH);
            double phase = angle(fx, fz) - (landing + 1.5) * 2 * Math.PI / PITCH;
            this.spiral = new Spiral(cx, cz, INNER, OUTER, PITCH, top, bottom, phase);
            double reach = Math.max(OUTER + 1.5, DEPTH + 3);
            box(cx, cz, reach, top - PAVILION, bottom + 1);
            entry = new int[] {(int) Math.floor(cx), top, (int) Math.floor(cz)};
            exit = new int[] {(int) Math.floor(cx + fx * (DEPTH + 3)), bottom, (int) Math.floor(cz + fz * (DEPTH + 3))};
        }

        @Override
        int[] footprint() {
            return new int[] {(int) Math.floor(spiral.cx - OUTER - 2), (int) Math.floor(spiral.cz - OUTER - 2),
                    (int) Math.ceil(spiral.cx + OUTER + 2), (int) Math.ceil(spiral.cz + OUTER + 2)};
        }

        @Override
        CityPart at(AbyssCity city, int lx, int d, int lz) {
            double dx = lx + 0.5 - spiral.cx;
            double dz = lz + 0.5 - spiral.cz;
            double rho = Math.sqrt(dx * dx + dz * dz);
            double along = dx * fx + dz * fz;
            double lateral = Math.abs(-dx * fz + dz * fx);
            int top = spiral.top;
            int bottom = spiral.bottom;
            if (d < top) {
                // The pavilion over the stairs: a roof on six posts, a lantern under it.
                if (rho >= OUTER + 0.5) {
                    return null;
                }
                if (d == top - PAVILION) {
                    return CityPart.ROOF;
                }
                if (rho >= OUTER - 1.0) {
                    int post = (int) Math.floor(turn(Math.atan2(dz, dx)) * 6 / (2 * Math.PI) * 4);
                    return post % 4 == 0 ? CityPart.TRIM : CityPart.AIR;
                }
                return rho < 0.8 && d == top - PAVILION + 1 ? CityPart.HANGING_LANTERN : CityPart.AIR;
            }
            boolean corridor = along > 0 && along < DEPTH + 1.5;
            if (rho >= OUTER) {
                if (!corridor || lateral > 1.5) {
                    return null;
                }
                // The door at the foot and windows towards the void, cut through the rock to the face.
                if (d >= bottom - 2 && d <= bottom) {
                    return CityPart.AIR;
                }
                if (d == bottom + 1) {
                    return CityPart.FLOOR;
                }
                if (d == bottom - 3 && along <= DEPTH) {
                    return CityPart.TRIM;
                }
                return window(d, lateral) && along <= DEPTH + 0.5 ? CityPart.AIR : null;
            }
            if (rho >= INNER) {
                if (d == top) {
                    return spiral.sector(Math.atan2(dz, dx)) == 0 ? CityPart.AIR : CityPart.TRIM;
                }
                if (d == bottom + 1) {
                    return CityPart.FLOOR;
                }
                if (corridor && lateral <= 1.5 && d >= bottom - 2) {
                    return CityPart.AIR;
                }
                if (corridor && window(d, lateral)) {
                    return CityPart.AIR;
                }
                return Math.floorMod(d - top, 12) == 6 ? CityPart.TRIM : CityPart.WALL;
            }
            return spiral.inside(rho, Math.atan2(dz, dx), d);
        }

        private boolean window(int d, double lateral) {
            return lateral <= 0.8 && d > spiral.top + 4 && d < spiral.bottom - 6 && Math.floorMod(d - spiral.top, 9) <= 1;
        }
    }

    /** A round tower at the foot of the cliff: spiral stairs inside, its top bridged to the street above. */
    static final class StairTower extends Way {
        static final double OUTER = 8.0;
        static final double INNER = 6.8;
        /** Distance from the centre of the tower to the face of the cliff. */
        static final double DEPTH = 9.5;
        final Spiral spiral;
        /** Unit vector from the centre towards the cliff (away from the axis of the Abyss). */
        final double ox;
        final double oz;
        final int crown;
        final double door;

        /**
         * @param ox     unit vector towards the cliff
         * @param top    feet on the street above, {@code bottom} feet at the foot of the tower
         * @param height rows of the tower above the street
         */
        StairTower(int band, double cx, double cz, double ox, double oz, int top, int bottom, int height) {
            super(Type.TOWER, band);
            this.ox = ox;
            this.oz = oz;
            this.crown = top - height;
            double cliff = angle(ox, oz);
            Spiral chosen = null;
            // The first sector of the stairs faces the bridge; the door at the foot must not face the cliff.
            for (int pitch : new int[] {12, 11, 13, 10, 14, 9, 15}) {
                double phase = cliff - Math.PI / pitch;
                Spiral s = new Spiral(cx, cz, INNER, OUTER, pitch, top, bottom, phase);
                double off = Math.abs(turn(s.doorAngle() - cliff + Math.PI) - Math.PI);
                if (off > Math.toRadians(80)) {
                    chosen = s;
                    break;
                }
            }
            if (chosen == null) {
                chosen = new Spiral(cx, cz, INNER, OUTER, 12, top, bottom, cliff - Math.PI / 12);
            }
            this.spiral = chosen;
            this.door = chosen.doorAngle();
            box(cx, cz, DEPTH + 4, crown - 4, bottom + 1);
            entry = new int[] {(int) Math.floor(cx + ox * (DEPTH + 3)), top, (int) Math.floor(cz + oz * (DEPTH + 3))};
            exit = new int[] {(int) Math.floor(cx + Math.cos(door) * (OUTER + 2.5)), bottom,
                    (int) Math.floor(cz + Math.sin(door) * (OUTER + 2.5))};
        }

        @Override
        int[] footprint() {
            return new int[] {(int) Math.floor(spiral.cx - OUTER - 4), (int) Math.floor(spiral.cz - OUTER - 4),
                    (int) Math.ceil(spiral.cx + OUTER + 4), (int) Math.ceil(spiral.cz + OUTER + 4)};
        }

        @Override
        CityPart at(AbyssCity city, int lx, int d, int lz) {
            double dx = lx + 0.5 - spiral.cx;
            double dz = lz + 0.5 - spiral.cz;
            double rho = Math.sqrt(dx * dx + dz * dz);
            int top = spiral.top;
            int bottom = spiral.bottom;
            double along = dx * ox + dz * oz;
            double lateral = Math.abs(-dx * oz + dz * ox);
            // The bridge from the top door to the street above.
            boolean bridge = along > 0 && along < DEPTH + 2.5 && lateral <= 1.5;
            double dux = Math.cos(door);
            double duz = Math.sin(door);
            boolean foot = dx * dux + dz * duz > 0 && Math.abs(-dx * duz + dz * dux) <= 1.5;
            if (rho >= OUTER) {
                if (bridge && d >= top - 2 && d <= top) {
                    return CityPart.AIR;
                }
                if (bridge && d == top + 1) {
                    return CityPart.FLOOR;
                }
                if (foot && rho < OUTER + 1.5 && d >= bottom - 2 && d <= bottom) {
                    return CityPart.AIR;
                }
                return null;
            }
            double phi = Math.atan2(dz, dx);
            if (d < crown) {
                // Merlons on the rim of the crown.
                if (rho >= INNER && d >= crown - 3) {
                    int sector = (int) Math.floor(turn(phi) * 16 / (2 * Math.PI));
                    return sector % 2 == 0 ? CityPart.GOLD_WALL : null;
                }
                return null;
            }
            if (rho >= INNER) {
                if (d == bottom + 1) {
                    return CityPart.FLOOR;
                }
                if (bridge && d >= top - 2 && d <= top) {
                    return CityPart.AIR;
                }
                if (bridge && d == top - 3) {
                    return CityPart.GOLD_CARVING;
                }
                if (foot && d >= bottom - 2 && d <= bottom) {
                    return CityPart.AIR;
                }
                return shell(phi, d);
            }
            if (d < top) {
                // The hollow crown above the stairs.
                return CityPart.AIR;
            }
            return spiral.inside(rho, phi, d);
        }

        /** The golden shell: ochre bands, carved rings with glowing hearts, slit windows. */
        private CityPart shell(double phi, int d) {
            int row = Math.floorMod(spiral.bottom - d, 14);
            if (row == 0) {
                return CityPart.GOLD_BAND;
            }
            int sector = (int) Math.floor(turn(phi) * 8 / (2 * Math.PI));
            double mid = (sector + 0.5) * 2 * Math.PI / 8;
            double du = (Math.abs(turn(phi - mid + Math.PI) - Math.PI)) * OUTER;
            if (sector % 2 == 0) {
                return medallion(du, row - 7, CityPart.GOLD_WALL);
            }
            if (row >= 5 && row <= 8 && du < 0.6) {
                return CityPart.AIR;
            }
            return CityPart.GOLD_WALL;
        }
    }

    // ================================================================== megastructures

    /** A giant tower of golden stone, tilted, its top broken, standing on a street of the spiral. */
    static final class GiantTower extends CityPiece {
        final double bx;
        final double bd;
        final double bz;
        /** Unit axis, pointing up (its d component is negative). */
        final double ax;
        final double ad;
        final double az;
        final double height;
        final double radius;
        final double door;
        final int ground;
        final long hash;
        private final double e1x;
        private final double e1d;
        private final double e1z;
        private final double e2x;
        private final double e2d;
        private final double e2z;

        /**
         * @param ground feet of the street where it stands (its base is buried 6 rows below)
         * @param tilt   angle from the vertical, {@code heading} its direction (horizontal angle)
         */
        GiantTower(double bx, double bz, int ground, double radius, double height, double tilt, double heading, double door, long hash) {
            this.bx = bx;
            this.bz = bz;
            this.bd = ground + 6.0;
            this.ground = ground;
            this.radius = radius;
            this.height = height;
            this.door = door;
            this.hash = hash;
            this.ax = Math.sin(tilt) * Math.cos(heading);
            this.az = Math.sin(tilt) * Math.sin(heading);
            this.ad = -Math.cos(tilt);
            // A frame around the axis, to measure angles on the shell.
            double ux = 1;
            double ud = 0;
            double uz = 0;
            double dot = ux * ax;
            double px = ux - dot * ax;
            double pd = ud - dot * ad;
            double pz = uz - dot * az;
            double n = Math.sqrt(px * px + pd * pd + pz * pz);
            this.e1x = px / n;
            this.e1d = pd / n;
            this.e1z = pz / n;
            this.e2x = ad * e1z - az * e1d;
            this.e2d = az * e1x - ax * e1z;
            this.e2z = ax * e1d - ad * e1x;
            double tx = bx + ax * (height + 2);
            double td = bd + ad * (height + 2);
            double tz = bz + az * (height + 2);
            double r = radius + 1;
            x0 = (int) Math.floor(Math.min(bx, tx) - r) - 1;
            x1 = (int) Math.ceil(Math.max(bx, tx) + r) + 1;
            z0 = (int) Math.floor(Math.min(bz, tz) - r) - 1;
            z1 = (int) Math.ceil(Math.max(bz, tz) + r) + 1;
            d0 = (int) Math.floor(td - r) - 1;
            d1 = (int) Math.ceil(bd + r);
        }

        @Override
        int[] footprint() {
            int r = (int) Math.ceil(radius) + 3;
            return new int[] {(int) Math.floor(bx) - r, (int) Math.floor(bz) - r, (int) Math.ceil(bx) + r, (int) Math.ceil(bz) + r};
        }

        /** Distance from the point to the axis segment. */
        double distance(double px, double pd, double pz) {
            double vx = px - bx;
            double vd = pd - bd;
            double vz = pz - bz;
            double h = Math.max(0, Math.min(height + 2, vx * ax + vd * ad + vz * az));
            double wx = vx - h * ax;
            double wd = vd - h * ad;
            double wz = vz - h * az;
            return Math.sqrt(wx * wx + wd * wd + wz * wz);
        }

        @Override
        boolean touches(int ax0, int az0, int ax1, int az1, int ad0, int ad1) {
            if (!super.touches(ax0, az0, ax1, az1, ad0, ad1)) {
                return false;
            }
            double hx = (ax1 - ax0 + 1) / 2.0;
            double hd = (ad1 - ad0 + 1) / 2.0;
            double hz = (az1 - az0 + 1) / 2.0;
            double half = Math.sqrt(hx * hx + hd * hd + hz * hz);
            return distance(ax0 + hx, ad0 + hd, az0 + hz) <= radius + half + 1;
        }

        /** Height of the broken top at angle phi around the axis. */
        private double broken(double phi) {
            double a = 0.5 + 0.5 * Math.sin(phi * 2 + (hash & 1023)) * Math.cos(phi * 3 + (hash >>> 10 & 1023));
            return height - 4 - a * Math.min(26, height * 0.18);
        }

        @Override
        CityPart at(AbyssCity city, int lx, int d, int lz) {
            double vx = lx + 0.5 - bx;
            double vd = d + 0.5 - bd;
            double vz = lz + 0.5 - bz;
            double h = vx * ax + vd * ad + vz * az;
            if (h < 0 || h > height) {
                return null;
            }
            double wx = vx - h * ax;
            double wd = vd - h * ad;
            double wz = vz - h * az;
            double rho = Math.sqrt(wx * wx + wd * wd + wz * wz);
            if (rho >= radius) {
                return null;
            }
            double phi = Math.atan2(wx * e2x + wd * e2d + wz * e2z, wx * e1x + wd * e1d + wz * e1z);
            if (h > broken(phi)) {
                return null;
            }
            boolean below = d > ground;
            if (rho < radius - 2) {
                // Hollow inside, down to the street; below it the rock of the street.
                return below ? null : CityPart.AIR;
            }
            if (below) {
                return CityPart.GOLD_WALL;
            }
            double off = Math.abs(turn(phi - door + Math.PI) - Math.PI);
            if (h >= 6 && h < 14 && off * radius < 2.5) {
                return CityPart.AIR;
            }
            if (rho >= radius - 1) {
                // Moss on the faces turned to the sky.
                double up = -wd / rho;
                if (up > 0.35 && city.mossy(lx, d, lz)) {
                    return CityPart.MOSS_BLOCK;
                }
            }
            double row = Math.floorMod((int) Math.floor(h), 14);
            if (row < 1.5) {
                return CityPart.GOLD_BAND;
            }
            int sectors = Math.max(6, (int) Math.round(radius * 0.8));
            double width = 2 * Math.PI / sectors;
            int sector = (int) Math.floor(turn(phi) / width);
            double mid = (sector + 0.5) * width;
            double du = Math.abs(turn(phi - mid + Math.PI) - Math.PI) * radius;
            int level = (int) Math.floor(h / 14);
            if ((sector + level) % 2 == 0) {
                return medallion(du, row - 7.5, CityPart.GOLD_WALL);
            }
            if (row >= 6 && row < 10 && du < 1.2) {
                return CityPart.AIR;
            }
            return CityPart.GOLD_WALL;
        }
    }

    /** A giant arch of golden stone across a street of the spiral, from its cliff side to its edge. */
    static final class Arch extends CityPiece {
        final double mx;
        final double mz;
        /** Unit vector across the street (outwards) and along it. */
        final double rx;
        final double rz;
        final int ground;
        final double span;
        final int pillar;
        final double broken;

        Arch(double mx, double mz, double rx, double rz, int ground, double span, int pillar, double broken) {
            this.mx = mx;
            this.mz = mz;
            this.rx = rx;
            this.rz = rz;
            this.ground = ground;
            this.span = span;
            this.pillar = pillar;
            this.broken = broken;
            box(mx, mz, span + 2, ground - pillar - (int) Math.ceil(span) - 2, ground);
        }

        @Override
        CityPart at(AbyssCity city, int lx, int d, int lz) {
            double dx = lx + 0.5 - mx;
            double dz = lz + 0.5 - mz;
            double along = dx * rx + dz * rz;
            double across = -dx * rz + dz * rx;
            if (Math.abs(across) > 2.5 || d > ground) {
                return null;
            }
            double y = ground - d;
            double a = Math.abs(along);
            if (y < pillar) {
                if (a < span - 5 || a > span) {
                    return null;
                }
                return Math.floorMod((int) y, 6) == 0 ? CityPart.GOLD_BAND : CityPart.GOLD_WALL;
            }
            double ya = y - pillar;
            double rho = Math.sqrt(along * along + ya * ya);
            if (rho < span - 5 || rho > span) {
                return null;
            }
            // Part of the ring may have fallen.
            double where = Math.atan2(ya, along);
            if (broken > 0 && Math.abs(where - broken) < 0.22) {
                return null;
            }
            if (a < 2.6 && rho > span - 4.5) {
                return medallion(along, rho - (span - 2.5), CityPart.GOLD_WALL);
            }
            if (rho >= span - 1 && city.mossy(lx, d, lz)) {
                return CityPart.MOSS_BLOCK;
            }
            return rho < span - 4 ? CityPart.GOLD_CARVING : CityPart.GOLD_WALL;
        }
    }

    /** A rounded boulder of pale green moss half sunk in a street, with leafy tufts. */
    static final class Dome extends CityPiece {
        final double mx;
        final double mz;
        final double radius;
        final double centre;
        final double vertical;
        final int ground;

        Dome(double mx, double mz, int ground, double radius) {
            this.mx = mx;
            this.mz = mz;
            this.radius = radius;
            this.ground = ground;
            this.vertical = radius * 0.75;
            this.centre = ground + 0.3 * vertical;
            box(mx, mz, radius * 1.25 + 1, (int) Math.floor(centre - vertical * 1.25) - 1, ground);
        }

        @Override
        CityPart at(AbyssCity city, int lx, int d, int lz) {
            if (d > ground) {
                return null;
            }
            double dx = (lx + 0.5 - mx) / radius;
            double dz = (lz + 0.5 - mz) / radius;
            double dy = (d + 0.5 - centre) / vertical;
            double e = dx * dx + dz * dz + dy * dy - 0.12 * city.bumps(lx, d, lz);
            if (e <= 0.75) {
                return CityPart.MUD;
            }
            if (e <= 1.0) {
                return CityPart.MOSS_BLOCK;
            }
            if (e <= 1.15 && dy < -0.2 && city.tuft(lx, d, lz)) {
                return CityPart.AZALEA;
            }
            return null;
        }
    }

    /** A ruin hanging under the floor of the sea: an upturned tower tapering to a chain and a lantern. */
    static final class Hanging extends CityPiece {
        final double mx;
        final double mz;
        final double radius;
        final int length;
        final int chain;

        Hanging(double mx, double mz, double radius, int length, int chain) {
            this.mx = mx;
            this.mz = mz;
            this.radius = radius;
            this.length = length;
            this.chain = chain;
            box(mx, mz, radius + 1, AbyssCity.TOP, AbyssCity.TOP + length + chain + 1);
        }

        @Override
        CityPart at(AbyssCity city, int lx, int d, int lz) {
            double dx = lx + 0.5 - mx;
            double dz = lz + 0.5 - mz;
            double rho = Math.sqrt(dx * dx + dz * dz);
            int y = d - AbyssCity.TOP;
            if (y > length) {
                if (rho < 0.8) {
                    return y <= length + chain ? CityPart.CHAIN : y == length + chain + 1 ? CityPart.HANGING_LANTERN : null;
                }
                return null;
            }
            double taper = length * 0.62;
            double r = y < taper ? radius : 1 + (radius - 1) * (length - y) / (length - taper);
            if (rho >= r) {
                return null;
            }
            if (rho < r - 2.2) {
                return y < 2 ? CityPart.GOLD_WALL : CityPart.AIR;
            }
            int row = Math.floorMod(y, 9);
            if (row == 0) {
                return CityPart.GOLD_BAND;
            }
            double phi = turn(Math.atan2(dz, dx));
            int sectors = Math.max(4, (int) Math.round(r * 0.7));
            double width = 2 * Math.PI / sectors;
            double mid = (Math.floor(phi / width) + 0.5) * width;
            double du = Math.abs(phi - mid) * r;
            return row >= 2 && row <= 7 ? medallion(du, row - 4.5, CityPart.GOLD_WALL) : CityPart.GOLD_WALL;
        }
    }

    /** A tower lying in a street, half sunk, hollow, broken open here and there. */
    static final class Fallen extends CityPiece {
        final double mx;
        final double mz;
        /** Unit vector along its axis. */
        final double tx;
        final double tz;
        final double radius;
        final double half;
        final double axis;
        final int ground;

        Fallen(double mx, double mz, double tx, double tz, int ground, double radius, double length) {
            this.mx = mx;
            this.mz = mz;
            this.tx = tx;
            this.tz = tz;
            this.radius = radius;
            this.half = length / 2;
            this.ground = ground;
            this.axis = ground + 2.5 - radius;
            box(mx, mz, half + radius + 1, (int) Math.floor(axis - radius) - 1, ground);
        }

        @Override
        int[] footprint() {
            return new int[] {x0 - 2, z0 - 2, x1 + 2, z1 + 2};
        }

        @Override
        CityPart at(AbyssCity city, int lx, int d, int lz) {
            if (d > ground) {
                return null;
            }
            double dx = lx + 0.5 - mx;
            double dz = lz + 0.5 - mz;
            double along = dx * tx + dz * tz;
            if (Math.abs(along) > half) {
                return null;
            }
            double lateral = -dx * tz + dz * tx;
            double up = d + 0.5 - axis;
            double rho = Math.sqrt(lateral * lateral + up * up);
            if (rho >= radius) {
                return null;
            }
            if (rho < radius - 1.6) {
                return CityPart.AIR;
            }
            if (city.bumps(lx, d, lz) > 0.55) {
                // Broken open.
                return CityPart.AIR;
            }
            if (up < -0.3 * rho && rho >= radius - 1 && city.mossy(lx, d, lz)) {
                return CityPart.MOSS_BLOCK;
            }
            int ring = Math.floorMod((int) Math.floor(along + half), 9);
            if (ring == 0) {
                return CityPart.GOLD_CARVING;
            }
            if (ring >= 4 && ring <= 5 && Math.abs(lateral) > radius * 0.6) {
                return CityPart.AIR;
            }
            return CityPart.GOLD_WALL;
        }
    }
}
