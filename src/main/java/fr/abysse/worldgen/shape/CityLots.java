package fr.abysse.worldgen.shape;

/**
 * The buildings of the ruined city: one per lot (the 16 × 16 square inside each street block),
 * drawn from a hash of the terrace and the lot, so nothing has to be stored.
 *
 * <p>Coordinates inside a lot: {@code u} along X and {@code v} along Z (0..15, the streets are on
 * the north and west sides, at negative {@code v} and {@code u}), {@code h} rows above the feet
 * row of the lot (0 = where a player's feet are when standing on the ground).
 */
final class CityLots {
    static final int SIZE = AbyssCity.CELL - AbyssCity.STREET;

    /** What stands on a lot. */
    enum Kind {
        /** Nothing: claimed by a way down or a collapse, or too low under the terrace above. */
        EMPTY,
        HOUSE,
        TEMPLE,
        PALACE,
        MARKET,
        GARDEN,
        TOWER,
        /** Collapsed buildings: mounds of stones and crystal spikes. */
        RUBBLE_FIELD,
        /** Explorers' camp: an intact house with lanterns and a workbench. */
        CAMP,
        /** A lot of the living city of the Narehates ({@link CityVillage}). */
        VILLAGE
    }

    /** District of 6 × 6 lots: what most of its lots are. */
    enum District {
        HOUSES, MARKET, TEMPLES, PALACES, GARDENS, TOWERS, RUINS
    }

    /**
     * One lot.
     *
     * @param top highest row (h) that is not air, or -1 when nothing stands on the lot
     * @param village use and dweller of a lot of the living city (see {@link CityVillage}), else 0
     */
    record Lot(Kind kind, int x0, int z0, int w, int l, int stories, int roof, boolean collapsed, int cut,
               double ruin, boolean chest, int spikeU, int spikeV, int spikeHeight, double spikeRadius,
               int towerRadius, boolean pillar, int top, long hash, int village) {
        Lot(Kind kind, int x0, int z0, int w, int l, int stories, int roof, boolean collapsed, int cut,
            double ruin, boolean chest, int spikeU, int spikeV, int spikeHeight, double spikeRadius,
            int towerRadius, boolean pillar, int top, long hash) {
            this(kind, x0, z0, w, l, stories, roof, collapsed, cut, ruin, chest, spikeU, spikeV, spikeHeight, spikeRadius,
                    towerRadius, pillar, top, hash, 0);
        }

        boolean spike() {
            return spikeHeight > 0;
        }
    }

    private CityLots() {
    }

    static District district(long seed, int level, int ci, int cj) {
        long h = AbyssNoise.mix(seed ^ 0x6469737472696374L ^ level * 0x9E3779B97F4A7C15L
                ^ Math.floorDiv(ci, 6) * 0xC2B2AE3D27D4EB4FL ^ Math.floorDiv(cj, 6) * 0x165667B19E3779F9L);
        int pick = (int) Math.floorMod(h, 100L);
        if (pick < 34) {
            return District.HOUSES;
        } else if (pick < 46) {
            return District.MARKET;
        } else if (pick < 58) {
            return District.TEMPLES;
        } else if (pick < 68) {
            return District.PALACES;
        } else if (pick < 78) {
            return District.GARDENS;
        } else if (pick < 88) {
            return District.TOWERS;
        }
        return District.RUINS;
    }

    /**
     * The lot of cell (ci, cj) of a terrace.
     *
     * @param room rows between the ground and the terrace above (feet − ceiling)
     * @param camp whether the lot is an explorers' camp
     */
    static Lot lot(long seed, int level, int ci, int cj, int room, boolean empty, boolean camp) {
        long hash = AbyssNoise.mix(seed ^ level * 0x9E3779B97F4A7C15L ^ ci * 0xC2B2AE3D27D4EB4FL ^ cj * 0x165667B19E3779F9L);
        if (empty) {
            return new Lot(Kind.EMPTY, 0, 0, 0, 0, 0, 0, false, 0, 0, false, 0, 0, 0, 0, 0, false, -1, hash);
        }
        // Highest row anything may reach: three rows of air are left under the terrace above.
        int max = room - 3;
        if (camp) {
            return new Lot(Kind.CAMP, 3, 4, 9, 7, 1, 0, false, 99, 0, false, 0, 0, 0, 0, 0, false, 4, hash);
        }
        long h = hash;
        District district = district(seed, level, ci, cj);
        int pick = bits(h, 0, 100);
        Kind kind = switch (district) {
            case HOUSES -> pick < 80 ? Kind.HOUSE : pick < 90 ? Kind.GARDEN : Kind.RUBBLE_FIELD;
            case MARKET -> pick < 60 ? Kind.MARKET : pick < 85 ? Kind.HOUSE : Kind.GARDEN;
            case TEMPLES -> pick < 45 ? Kind.TEMPLE : pick < 70 ? Kind.GARDEN : pick < 90 ? Kind.HOUSE : Kind.TOWER;
            case PALACES -> pick < 50 ? Kind.PALACE : pick < 75 ? Kind.GARDEN : Kind.HOUSE;
            case GARDENS -> pick < 60 ? Kind.GARDEN : pick < 80 ? Kind.RUBBLE_FIELD : Kind.TEMPLE;
            case TOWERS -> pick < 55 ? Kind.TOWER : pick < 85 ? Kind.HOUSE : Kind.RUBBLE_FIELD;
            case RUINS -> pick < 55 ? Kind.RUBBLE_FIELD : pick < 85 ? Kind.HOUSE : Kind.TOWER;
        };
        if (kind == Kind.TEMPLE && max < 13 || kind == Kind.PALACE && max < 13 || kind == Kind.TOWER && max < 10) {
            kind = Kind.HOUSE;
        }
        if (max < 4) {
            kind = Kind.RUBBLE_FIELD;
        }
        double ruin = bits(h, 7, 6);
        boolean chest = bits(h, 13, 100) < switch (kind) {
            case HOUSE -> 22;
            case TEMPLE -> 60;
            case PALACE -> 55;
            case TOWER -> 25;
            default -> 0;
        };
        // A crystal spike on gardens and fields of rubble.
        int spikeHeight = 0;
        int spikeU = 0;
        int spikeV = 0;
        double spikeRadius = 0;
        if ((kind == Kind.GARDEN || kind == Kind.RUBBLE_FIELD) && bits(h, 17, 100) < 55) {
            spikeHeight = Math.min(max, 5 + bits(h, 24, 8));
            spikeRadius = 1.4 + bits(h, 28, 10) / 10.0;
            spikeU = kind == Kind.GARDEN ? (bits(h, 33, 2) == 0 ? 3 : 12) : 5 + bits(h, 33, 6);
            spikeV = kind == Kind.GARDEN ? (bits(h, 35, 2) == 0 ? 3 : 12) : 5 + bits(h, 37, 6);
        }
        return switch (kind) {
            case HOUSE -> {
                int w = 7 + bits(h, 40, 7);
                int l = 7 + bits(h, 44, 7);
                int x0 = 1 + bits(h, 48, SIZE - 1 - w);
                int z0 = 1 + bits(h, 51, SIZE - 1 - l);
                int stories = Math.max(1, Math.min(1 + bits(h, 54, 3), (max - 2) / 4));
                int roof = bits(h, 56, 3);
                int topRow = 4 * stories - 1 + (roof == 0 ? 1 : (Math.min(w, l) + 1) / 2);
                if (topRow > max) {
                    roof = 0;
                    topRow = 4 * stories;
                }
                boolean collapsed = bits(h, 58, 100) < 22;
                int cut = collapsed ? 1 + bits(h, 61, 4) : topRow;
                yield new Lot(kind, x0, z0, w, l, stories, roof, collapsed, cut, ruin, chest && !collapsed,
                        0, 0, 0, 0, 0, false, Math.min(topRow, cut), h);
            }
            case TEMPLE -> new Lot(kind, 1, 1, 14, 14, 0, 0, false, 13, ruin, chest, 0, 0, 0, 0, 0, false, 13, h);
            case PALACE -> {
                int stories = max >= 17 ? 3 : 2;
                int topRow = Math.min(max, 4 * stories + 5);
                yield new Lot(kind, 1, 1, 14, 14, stories, 0, false, topRow, ruin, chest, 0, 0, 0, 0, 0, false, topRow, h);
            }
            case MARKET -> new Lot(kind, 0, 0, SIZE, SIZE, 0, 0, false, 3, ruin, false, 0, 0, 0, 0, 0, false, 3, h);
            case GARDEN -> new Lot(kind, 0, 0, SIZE, SIZE, 0, 0, false, 6, ruin, false,
                    spikeU, spikeV, spikeHeight, spikeRadius, 0, false, Math.max(6, spikeHeight), h);
            case TOWER -> {
                int radius = 4 + bits(h, 40, 3);
                boolean pillar = bits(h, 43, 100) < 40;
                int topRow = pillar ? room : Math.min(max, 10 + bits(h, 50, 22));
                yield new Lot(kind, 0, 0, SIZE, SIZE, 0, 0, false, topRow, ruin, chest, 0, 0, 0, 0, radius, pillar, topRow, h);
            }
            case RUBBLE_FIELD -> new Lot(kind, 0, 0, SIZE, SIZE, 0, 0, false, 2, ruin, false,
                    spikeU, spikeV, spikeHeight, spikeRadius, 0, false, Math.max(2, spikeHeight), h);
            default -> throw new IllegalStateException();
        };
    }

    /** A number in [0, n) taken from the bits of a hash. */
    static int bits(long hash, int shift, int n) {
        if (n <= 1) {
            return 0;
        }
        return (int) Math.floorMod(Long.rotateRight(hash, shift) * 0x9E3779B97F4A7C15L >>> 33, (long) n);
    }

    /** Cheap per-block hash in [0, 1000). */
    static int pepper(long seed, int x, int d, int z) {
        long h = AbyssNoise.mix(seed ^ x * 0x9E3779B97F4A7C15L ^ d * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L);
        return (int) Math.floorMod(h, 1000L);
    }

    /**
     * Part of a lot at (u, v, h); world coordinates (x, d, z) drive the decay noise.
     *
     * @param noise decay noise of the city
     */
    static CityPart part(Lot lot, int u, int v, int h, int x, int d, int z, AbyssNoise noise, long seed) {
        if (h > lot.top() || lot.kind() == Kind.EMPTY) {
            return CityPart.AIR;
        }
        if (lot.spike()) {
            CityPart spike = spike(lot, u, v, h);
            if (spike != null) {
                return spike;
            }
        }
        return switch (lot.kind()) {
            case HOUSE -> house(lot, lot.x0(), lot.z0(), lot.w(), lot.l(), lot.stories(), lot.roof(), u, v, h, x, d, z, noise, seed, true);
            case CAMP -> camp(lot, u, v, h);
            case TEMPLE -> temple(lot, u, v, h, x, d, z, noise, seed);
            case PALACE -> palace(lot, u, v, h, x, d, z, noise, seed);
            case MARKET -> market(lot, u, v, h, x, d, z, noise, seed);
            case GARDEN -> garden(u, v, h, x, d, z, seed);
            case TOWER -> tower(lot, u, v, h, x, d, z, noise, seed);
            case RUBBLE_FIELD -> rubbleField(u, v, h, x, d, z, noise, seed);
            case VILLAGE -> CityVillage.part(lot, u, v, h, seed, x, d, z);
            case EMPTY -> CityPart.AIR;
        };
    }

    /** Wall stone: cracked here and there, eaten by crystal where the decay noise says so. */
    private static CityPart wall(int x, int d, int z, AbyssNoise noise, long seed) {
        if (noise.sample(x / 5.0, d / 5.0, z / 5.0 + 300.0) > 0.52) {
            return CityPart.CRYSTAL_BLOCK;
        }
        return pepper(seed, x, d, z) < 260 ? CityPart.WALL_CRACKED : CityPart.WALL;
    }

    /** Whether decay has taken this block of a building. */
    private static boolean decayed(Lot lot, int x, int d, int z, AbyssNoise noise, double threshold) {
        return noise.sample(x / 3.5, d / 3.5, z / 3.5) > threshold - lot.ruin() * 0.03;
    }

    /** Ragged top of a building: rows above this one are gone. */
    private static int ragged(Lot lot, int x, int z, int top, AbyssNoise noise) {
        if (lot.ruin() < 1) {
            return top;
        }
        double n = 0.5 + 0.5 * noise.sample(x / 6.0, 911.0, z / 6.0);
        return top - (int) Math.floor(lot.ruin() * n);
    }

    private static CityPart house(Lot lot, int x0, int z0, int w, int l, int stories, int roof,
                                  int u, int v, int h, int x, int d, int z, AbyssNoise noise, long seed, boolean yard) {
        int a = u - x0;
        int b = v - z0;
        if (a < 0 || b < 0 || a >= w || b >= l) {
            return yard ? yard(u, v, h, x, d, z, seed) : CityPart.AIR;
        }
        if (h > lot.cut()) {
            return CityPart.AIR;
        }
        if (h > ragged(lot, x, z, lot.top(), noise)) {
            return CityPart.AIR;
        }
        int roofRow = 4 * stories - 1;
        boolean edgeA = a == 0 || a == w - 1;
        boolean edgeB = b == 0 || b == l - 1;
        boolean edge = edgeA || edgeB;
        boolean ladderColumn = stories > 1 && a == 1 && b == l - 2;
        if (lot.collapsed()) {
            if (edge) {
                return decayed(lot, x, d, z, noise, 0.25) ? CityPart.AIR : wall(x, d, z, noise, seed);
            }
            return h <= 1 && noise.sample(x / 2.5, d / 2.5 + 50.0, z / 2.5) > -0.1 + h * 0.4 ? CityPart.RUBBLE : CityPart.AIR;
        }
        if (h > roofRow) {
            int above = h - roofRow;
            if (roof == 0) {
                // Flat roof: a parapet of merlons.
                return above == 1 && edge && (a + b) % 2 == 0 ? wall(x, d, z, noise, seed) : CityPart.AIR;
            }
            // Gable roof along X (roof 1) or Z (roof 2).
            int across = roof == 1 ? Math.min(b, l - 1 - b) : Math.min(a, w - 1 - a);
            boolean gableEnd = roof == 1 ? edgeA : edgeB;
            if (above - 1 == across) {
                return decayed(lot, x, d, z, noise, 0.45) ? CityPart.AIR : CityPart.ROOF;
            }
            if (above - 1 < across && gableEnd) {
                return wall(x, d, z, noise, seed);
            }
            return CityPart.AIR;
        }
        if (edge) {
            if (edgeA && edgeB) {
                return CityPart.TRIM;
            }
            boolean door = b == 0 && Math.abs(a - w / 2) <= 0 && h <= 1;
            int along = edgeB ? a : b;
            boolean window = (h % 4 == 1 || h % 4 == 2) && along % 3 == 1 && h != roofRow;
            if (door || window || decayed(lot, x, d, z, noise, 0.42)) {
                return CityPart.AIR;
            }
            return wall(x, d, z, noise, seed);
        }
        if (ladderColumn && h <= roofRow) {
            return CityPart.LADDER_NORTH;
        }
        if (h % 4 == 3) {
            if (h == roofRow) {
                return roof == 0 ? (decayed(lot, x, d, z, noise, 0.4) ? CityPart.AIR : CityPart.ROOF) : CityPart.WOOD;
            }
            return decayed(lot, x, d, z, noise, 0.25) ? CityPart.AIR : CityPart.WOOD;
        }
        if (h == 0) {
            if (lot.chest() && a == w - 2 && b == 1) {
                return CityPart.CHEST;
            }
            int p = pepper(seed, x, d, z);
            if (p < 25) {
                return CityPart.SKULL;
            } else if (p < 60) {
                return CityPart.BONES;
            } else if (p < 120) {
                return CityPart.RUBBLE;
            }
        }
        return CityPart.AIR;
    }

    /** Around a building: a few fallen stones. */
    private static CityPart yard(int u, int v, int h, int x, int d, int z, long seed) {
        return h == 0 && pepper(seed, x, d, z) < 40 ? CityPart.RUBBLE : CityPart.AIR;
    }

    private static CityPart camp(Lot lot, int u, int v, int h) {
        int a = u - lot.x0();
        int b = v - lot.z0();
        int w = lot.w();
        int l = lot.l();
        if (a < 0 || b < 0 || a >= w || b >= l) {
            return CityPart.AIR;
        }
        boolean edgeA = a == 0 || a == w - 1;
        boolean edgeB = b == 0 || b == l - 1;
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
            boolean door = b == 0 && a == w / 2 && h <= 1;
            boolean window = h == 1 && (edgeB ? a : b) % 3 == 1 && !(b == 0 && a == w / 2);
            return door || window ? CityPart.AIR : CityPart.WALL;
        }
        if (h == 0) {
            if ((a == 1 || a == w - 2) && b == l - 2) {
                return CityPart.LANTERN;
            }
            if (a == w - 2 && b == 1) {
                return CityPart.WORKBENCH;
            }
        }
        return CityPart.AIR;
    }

    /** Whether (u, v, h) lies inside the room of a camp (where resting works). */
    static boolean inCampRoom(Lot lot, int u, int v, int h) {
        int a = u - lot.x0();
        int b = v - lot.z0();
        return lot.kind() == Kind.CAMP && a >= 1 && b >= 1 && a <= lot.w() - 2 && b <= lot.l() - 2 && h >= 0 && h <= 2;
    }

    private static CityPart temple(Lot lot, int u, int v, int h, int x, int d, int z, AbyssNoise noise, long seed) {
        int a = u - lot.x0();
        int b = v - lot.z0();
        if (a < 0 || b < 0 || a >= 14 || b >= 14) {
            return yard(u, v, h, x, d, z, seed);
        }
        if (h == 0) {
            // Podium, one step up; the altar's chest stands on it.
            return CityPart.TRIM;
        }
        if (h > ragged(lot, x, z, 13, noise)) {
            return CityPart.AIR;
        }
        if (h >= 10) {
            int inset = switch (h) {
                case 10 -> 0;
                case 11 -> 1;
                case 12 -> 3;
                default -> 5;
            };
            boolean in = a >= inset && b >= inset && a <= 13 - inset && b <= 13 - inset;
            return in && !decayed(lot, x, d, z, noise, 0.4) ? CityPart.ROOF : CityPart.AIR;
        }
        boolean ring = a == 0 || b == 0 || a == 13 || b == 13;
        if (ring) {
            boolean column = (a == 0 || a == 13) && (b % 3 == 0 || b == 13) || (b == 0 || b == 13) && (a % 3 == 0 || a == 13);
            if (!column) {
                return CityPart.AIR;
            }
            // Some columns broke and lie in pieces.
            int broken = 3 + bits(lot.hash() ^ (a * 31L + b), 3, 12);
            return h <= broken ? CityPart.TRIM : CityPart.AIR;
        }
        boolean cella = a >= 3 && b >= 3 && a <= 10 && b <= 10;
        if (!cella) {
            return CityPart.AIR;
        }
        boolean cellaWall = a == 3 || b == 3 || a == 10 || b == 10;
        if (cellaWall) {
            boolean door = b == 3 && (a == 6 || a == 7) && h <= 3;
            if (door || decayed(lot, x, d, z, noise, 0.45)) {
                return CityPart.AIR;
            }
            return wall(x, d, z, noise, seed);
        }
        if (h == 1 && (a == 6 || a == 7) && (b == 8 || b == 9)) {
            return CityPart.TRIM;
        }
        if (h == 2 && a == 6 && b == 8 && lot.chest()) {
            return CityPart.CHEST;
        }
        if (h == 1 && pepper(seed, x, d, z) < 80) {
            return CityPart.CRYSTAL;
        }
        return CityPart.AIR;
    }

    private static CityPart palace(Lot lot, int u, int v, int h, int x, int d, int z, AbyssNoise noise, long seed) {
        int a = u - lot.x0();
        int b = v - lot.z0();
        if (a < 0 || b < 0 || a >= 14 || b >= 14) {
            return yard(u, v, h, x, d, z, seed);
        }
        boolean towerA = a < 4 || a >= 10;
        boolean towerB = b < 4 || b >= 10;
        if (towerA && towerB) {
            // Corner towers, hollow, with slit windows and merlons.
            int ta = a < 4 ? a : 13 - a;
            int tb = b < 4 ? b : 13 - b;
            boolean shell = ta == 0 || tb == 0 || ta == 3 || tb == 3;
            int top = ragged(lot, x, z, lot.top(), noise);
            if (h > top) {
                return CityPart.AIR;
            }
            if (h == top) {
                return shell && (ta + tb) % 2 == 0 ? CityPart.TRIM : CityPart.AIR;
            }
            if (!shell) {
                return h % 4 == 3 && !decayed(lot, x, d, z, noise, 0.3) ? CityPart.WOOD : CityPart.AIR;
            }
            if ((ta == 0 || tb == 0) && h % 5 == 2 && (ta == 1 || tb == 1 || ta == 2 || tb == 2)) {
                return CityPart.AIR;
            }
            return decayed(lot, x, d, z, noise, 0.5) ? CityPart.AIR : wall(x, d, z, noise, seed);
        }
        // The main hall between the towers: a house of 12 × 12 with the palace's stories.
        return house(lot, lot.x0() + 1, lot.z0() + 1, 12, 12, lot.stories(), 0, u, v, h, x, d, z, noise, seed, false);
    }

    private static CityPart market(Lot lot, int u, int v, int h, int x, int d, int z, AbyssNoise noise, long seed) {
        // A well in the middle.
        if (u >= 6 && u <= 9 && v >= 6 && v <= 9) {
            boolean inner = u >= 7 && u <= 8 && v >= 7 && v <= 8;
            if (h == 0) {
                return inner ? CityPart.WATER : CityPart.TRIM;
            }
            return CityPart.AIR;
        }
        // Four stalls, one per quarter: posts, a counter and a wooden canopy.
        int qa = u < 8 ? u - 1 : u - 9;
        int qb = v < 8 ? v - 1 : v - 9;
        if (qa < 0 || qb < 0 || qa > 5 || qb > 4) {
            return yard(u, v, h, x, d, z, seed);
        }
        boolean corner = (qa == 0 || qa == 5) && (qb == 0 || qb == 4);
        if (h == 3) {
            return decayed(lot, x, d, z, noise, 0.2) ? CityPart.AIR : CityPart.WOOD;
        }
        if (corner) {
            return CityPart.POST;
        }
        if (h == 0 && qb == 1 && qa > 0 && qa < 5) {
            return CityPart.TRIM;
        }
        if (h == 0 && qb == 3 && pepper(seed, x, d, z) < 120) {
            return CityPart.BONES;
        }
        return CityPart.AIR;
    }

    private static CityPart garden(int u, int v, int h, int x, int d, int z, long seed) {
        double du = u + 0.5 - 8.0;
        double dv = v + 0.5 - 8.0;
        double rho = Math.sqrt(du * du + dv * dv);
        if (rho < 1.0) {
            // Statue: a column crowned with crystal.
            if (h <= 4) {
                return CityPart.TRIM;
            }
            return h == 5 ? CityPart.CRYSTAL_BLOCK : h == 6 ? CityPart.CRYSTAL : CityPart.AIR;
        }
        if (h == 0) {
            if (rho < 3.0) {
                return CityPart.WATER;
            }
            if (rho < 4.0) {
                return CityPart.TRIM;
            }
            return pepper(seed, x, d, z) < 30 ? CityPart.RUBBLE : CityPart.AIR;
        }
        return CityPart.AIR;
    }

    private static CityPart tower(Lot lot, int u, int v, int h, int x, int d, int z, AbyssNoise noise, long seed) {
        double du = u + 0.5 - 8.0;
        double dv = v + 0.5 - 8.0;
        double rho = Math.sqrt(du * du + dv * dv);
        int radius = lot.towerRadius();
        if (rho >= radius) {
            return yard(u, v, h, x, d, z, seed);
        }
        int top = lot.pillar() ? lot.top() : ragged(lot, x, z, lot.top(), noise);
        if (h > top) {
            return CityPart.AIR;
        }
        if (rho < radius - 1) {
            if (h == 0) {
                if (lot.chest() && u == 7 && v == 9) {
                    return CityPart.CHEST;
                }
                return pepper(seed, x, d, z) < 200 ? CityPart.RUBBLE : CityPart.AIR;
            }
            return CityPart.AIR;
        }
        boolean door = dv < 0 && Math.abs(du) < 1.0 && h <= 2;
        double angle = Math.atan2(dv, du);
        boolean slit = h % 6 == 3 && Math.floorMod((int) Math.floor(angle * 4 / Math.PI), 2) == 0;
        if (door || slit || !lot.pillar() && decayed(lot, x, d, z, noise, 0.5)) {
            return CityPart.AIR;
        }
        return h % 9 == 8 ? CityPart.TRIM : wall(x, d, z, noise, seed);
    }

    private static CityPart rubbleField(int u, int v, int h, int x, int d, int z, AbyssNoise noise, long seed) {
        double mound = 1.8 * (noise.sample(x / 4.0, 77.0, z / 4.0) + 0.35);
        if (h < mound) {
            return CityPart.RUBBLE;
        }
        // Stubs of walls standing out of the stones.
        if (h <= 2 && (u == 3 || v == 11) && noise.sample(x / 3.0, 31.0, z / 3.0) > 0.1) {
            return pepper(seed, x, d, z) < 300 ? CityPart.WALL_CRACKED : CityPart.WALL;
        }
        return CityPart.AIR;
    }

    /** Crystal spike of a lot, or null where it does not reach. */
    private static CityPart spike(Lot lot, int u, int v, int h) {
        double lean = (bits(lot.hash(), 60, 7) - 3) * 0.08;
        double cu = lot.spikeU() + 0.5 + lean * h;
        double cv = lot.spikeV() + 0.5 - lean * h * 0.5;
        double du = u + 0.5 - cu;
        double dv = v + 0.5 - cv;
        double rho = Math.sqrt(du * du + dv * dv);
        int height = lot.spikeHeight();
        double radius = lot.spikeRadius() * (1.0 - (double) h / height);
        if (h == 0 && rho < 0.75) {
            return CityPart.CRYSTAL_LIGHT;
        }
        if (h < height && rho <= radius) {
            return CityPart.CRYSTAL_BLOCK;
        }
        if (h == height && rho < 0.75) {
            return CityPart.CRYSTAL;
        }
        if (h == 0 && rho > lot.spikeRadius() && rho <= lot.spikeRadius() + 1.5 && bits(lot.hash() ^ (u * 17L + v), 5, 3) == 0) {
            return CityPart.CRYSTAL;
        }
        return null;
    }

    /** Chest of a lot {u, h, v} (row h above the feet), or null. */
    static int[] chest(Lot lot) {
        if (!lot.chest()) {
            return null;
        }
        return switch (lot.kind()) {
            case HOUSE -> new int[] {lot.x0() + lot.w() - 2, 0, lot.z0() + 1};
            case TEMPLE -> new int[] {lot.x0() + 6, 2, lot.z0() + 8};
            case PALACE -> new int[] {lot.x0() + 1 + 12 - 2, 0, lot.z0() + 1 + 1};
            case TOWER -> new int[] {7, 0, 9};
            default -> null;
        };
    }
}
