package fr.abysse.worldgen.shape;

import fr.abysse.depth.AbyssDepth;

/**
 * The deterministic terrain function {@code f(seed, x, d, z)} of the Abyss.
 *
 * <p>Everything here works in global depth {@code d} (see {@code AbyssDepth}), never in Y, so
 * that the same block is computed identically in every dimension segment that contains it.
 * Pure Java: no Minecraft class is used, so it is unit-testable and thread-safe after
 * construction.
 */
public final class AbyssShape {
    /** What the Abyss is made of at one block. */
    public enum Material {
        /** Inside the central void. */
        VOID,
        /** Rock around the void. */
        ROCK,
        /** Air pocket inside the rock. */
        CAVE,
        /** Still water of the Sea of Corpses (void and caves between its surface and its floor). */
        WATER,
        /** Unbreakable wall closing the rock ring. */
        SHELL,
        /** Beyond the shell: not part of the Abyss. */
        OUTSIDE,
        /** Air carved by a route (path headroom, tunnels, dead ends, camps). */
        PATH,
        /** Rock forming the walking surface of a route. */
        PATH_FLOOR,
        /** Light of a camp. */
        LANTERN,
        /** Workbench of a camp. */
        WORKBENCH,
        /** Wooden floor of a route (walkways, bridges, platforms). */
        PLANKS,
        /** Cap of a giant mushroom. */
        CAP,
        /** Stem of a giant mushroom. */
        STEM,
        /** Trunk of a tree of the inverted forest. */
        TRUNK,
        /** Ladders, named after the direction they face (away from their support). */
        LADDER_NORTH,
        LADDER_SOUTH,
        LADDER_WEST,
        LADDER_EAST,
        /** Anything of the Ido Front other than open air (see {@link IdoFront#at}). */
        FRONT,
        /** Anything of the ruined city of layer 6 other than its open air and its rock (see {@link AbyssCity#at}). */
        CITY;

        /** Whether a route forces this material over any terrain. */
        public boolean routeSolid() {
            return this == PATH_FLOOR || ordinal() >= LANTERN.ordinal();
        }

        static Material of(RoutePart part) {
            return switch (part) {
                case NONE -> null;
                case AIR, OPENING, CLEAR -> PATH;
                case FLOOR, SUPPORT -> PATH_FLOOR;
                case PLANKS -> PLANKS;
                case CAP -> CAP;
                case STEM -> STEM;
                case TRUNK -> TRUNK;
                case LANTERN -> LANTERN;
                case WORKBENCH -> WORKBENCH;
                case LADDER_NORTH -> LADDER_NORTH;
                case LADDER_SOUTH -> LADDER_SOUTH;
                case LADDER_WEST -> LADDER_WEST;
                case LADDER_EAST -> LADDER_EAST;
            };
        }
    }

    /** Result of classifying a whole box (typically a 16×16×16 section). */
    public enum Region {
        ALL_VOID,
        /** Every block is still water of the Sea of Corpses. */
        ALL_WATER,
        ALL_ROCK,
        ALL_OUTSIDE,
        MIXED
    }

    /** Maximum distance (blocks) the wall noise moves the wall from the profile radius. */
    public static final int WALL_AMPLITUDE = 22;
    /** Share of the wall amplitude near the surface (see {@link #wallFactor(int)}). */
    static final double WALL_CALM = 0.2;
    static final int WALL_CALM_TO = 300;
    static final int WALL_ROUGH_FROM = 800;
    /** Minimum thickness of rock around the void. */
    public static final int ROCK_THICKNESS = 400;
    /** Thinnest shell; thicker where the profile slopes so that it never has holes. */
    public static final int MIN_SHELL = 3;
    /** No caves this close to the shell, so the outer rock stays closed. */
    public static final int CAVE_FREE_NEAR_SHELL = 8;
    /** Size of a cave grid cell: cave density is trilinear inside each cell. */
    public static final int CAVE_CELL = 8;
    /** A cell is a cave where the interpolated cave density is below this value. */
    public static final double CAVE_THRESHOLD = -0.34;
    /**
     * Top of the floor that closes the bottom of the Abyss: from this depth down to
     * {@link AbyssDepth#MAX_DEPTH} (the lowest row of the last segment) everything inside the
     * shell is unbreakable shell.
     */
    public static final int FLOOR_TOP = AbyssDepth.MAX_DEPTH - 2;
    /** First row of water of the Sea of Corpses. */
    public static final int SEA_SURFACE = IdoFront.SEA_SURFACE;
    /** First row of the rock floor that closes the sea (everything inside the shell is rock down to {@link #SEA_FLOOR_BOTTOM}). */
    public static final int SEA_FLOOR = IdoFront.SEA_FLOOR;
    /** First row of layer 6, under the floor of the sea. */
    public static final int SEA_FLOOR_BOTTOM = IdoFront.FLOOR_BOTTOM;
    /** Width of the moving average applied to the radius profile. */
    public static final int PROFILE_SMOOTHING = 200;

    /** Radius of the hole at the surface, before scaling: the default of the config surfaceRadius (a hole 1,000 blocks wide). */
    public static final double TOP_RADIUS = 500.0;
    /** Island ring: outer radius (before noise and scaling). */
    public static final double ISLAND_OUTER = 800.0;
    public static final double ISLAND_OUTER_NOISE = 50.0;
    /** The coast runs from this far inside the island edge... */
    public static final double COAST_INNER = 60.0;
    /** ...to this far outside it. */
    public static final double COAST_OUTER = 90.0;
    /** Deep ocean forced up to this radius... */
    public static final double OCEAN_RADIUS = 1700.0;
    /** ...then blended back to vanilla over this width. */
    public static final double OCEAN_BLEND = 600.0;
    /** Continentalness of the forced deep ocean. */
    public static final double DEEP_OCEAN = -0.75;

    private static final int PROFILE_MIN = -1000;
    private static final int PROFILE_MAX = 21000;

    private final AbyssLocation location;
    private final double scale;
    private final float[] radius;
    private final byte[] shell;
    private final AbyssNoise wallLarge;
    private final AbyssNoise wallSmall;
    private final AbyssNoise caveLarge;
    private final AbyssNoise caveSmall;
    private final AbyssNoise rimNoise;
    private final AbyssRoutes routes;

    /**
     * @param abyssSeed seed derived from the world seed
     * @param location  centre of the hole
     * @param scale     multiplier applied to every horizontal radius (1 = 1,000-block hole)
     */
    public AbyssShape(long abyssSeed, AbyssLocation location, double scale) {
        this.location = location;
        this.scale = scale;
        this.wallLarge = new AbyssNoise(AbyssNoise.mix(abyssSeed + 1));
        this.wallSmall = new AbyssNoise(AbyssNoise.mix(abyssSeed + 2));
        this.caveLarge = new AbyssNoise(AbyssNoise.mix(abyssSeed + 3));
        this.caveSmall = new AbyssNoise(AbyssNoise.mix(abyssSeed + 4));
        this.rimNoise = new AbyssNoise(AbyssNoise.mix(abyssSeed + 5));

        int size = PROFILE_MAX - PROFILE_MIN + 1;
        double[] prefix = new double[size + 1];
        for (int i = 0; i < size; i++) {
            prefix[i + 1] = prefix[i] + rawRadius(PROFILE_MIN + i);
        }
        int half = PROFILE_SMOOTHING / 2;
        this.radius = new float[size];
        for (int i = 0; i < size; i++) {
            int lo = Math.max(0, i - half);
            int hi = Math.min(size - 1, i + half);
            radius[i] = (float) ((prefix[hi + 1] - prefix[lo]) / (hi - lo + 1) * scale);
        }
        this.shell = new byte[size];
        for (int i = 0; i < size; i++) {
            float here = radius[i];
            float slope = Math.max(
                    i > 0 ? Math.abs(here - radius[i - 1]) : 0f,
                    i < size - 1 ? Math.abs(radius[i + 1] - here) : 0f);
            shell[i] = (byte) Math.min(120, MIN_SHELL + (int) Math.ceil(slope));
        }
        this.routes = new AbyssRoutes(abyssSeed, location, this::voidRadius);
    }

    public AbyssRoutes routes() {
        return routes;
    }

    /** Angle of the centre of block column (x, z) around the centre of the Abyss. */
    public double angle(int x, int z) {
        return Math.atan2(z + 0.5 - location.centerZ(), x + 0.5 - location.centerX());
    }

    public AbyssLocation location() {
        return location;
    }

    public double scale() {
        return scale;
    }

    /**
     * Radius of the void before smoothing and scaling, from the design table. Below the bottom
     * (d &gt; 20,000) the void is closed.
     */
    static double rawRadius(int d) {
        if (d < 1350) {
            return 500;
        } else if (d < 2600) {
            return lerp((d - 1350) / 1250.0, 500, 450);
        } else if (d < 7000) {
            return 350;
        } else if (d < 12000) {
            return lerp((d - 7000) / 5000.0, 350, 500);
        } else if (d < 12150) {
            return lerp((d - 12000) / 150.0, 500, 1000);
        } else if (d < 12850) {
            return 1000;
        } else if (d < 13000) {
            return lerp((d - 12850) / 150.0, 1000, 600);
        } else if (d < 15500) {
            return 600;
        } else if (d <= 20000) {
            return lerp((d - 15500) / 4500.0, 600, 75);
        }
        return 0;
    }

    private static int profileIndex(int d) {
        return Math.max(0, Math.min(PROFILE_MAX - PROFILE_MIN, d - PROFILE_MIN));
    }

    /** Smoothed, scaled radius of the void at depth {@code d}. */
    public float voidRadius(int d) {
        return radius[profileIndex(d)];
    }

    /** Inner radius of the shell at depth {@code d}: at least {@link #ROCK_THICKNESS} of rock behind the furthest wall. */
    public float shellRadius(int d) {
        return voidRadius(d) + WALL_AMPLITUDE + ROCK_THICKNESS;
    }

    public int shellThickness(int d) {
        return shell[profileIndex(d)];
    }

    /** Distance beyond which nothing belongs to the Abyss, for any depth in [d0, d1]. */
    public double outerRadius(int d0, int d1) {
        double max = 0;
        for (int d = d0; d <= d1; d++) {
            max = Math.max(max, shellRadius(d) + shellThickness(d));
        }
        return max;
    }

    /**
     * Share of {@link #WALL_AMPLITUDE} the wall noise uses at depth d: the rim of the hole is a clean,
     * almost circular cliff (±4.4 blocks down to d {@value #WALL_CALM_TO}), then the wall roughens up to
     * its full amplitude at d {@value #WALL_ROUGH_FROM}.
     */
    public static double wallFactor(int d) {
        if (d <= WALL_CALM_TO) {
            return WALL_CALM;
        }
        if (d >= WALL_ROUGH_FROM) {
            return 1.0;
        }
        double t = (d - WALL_CALM_TO) / (double) (WALL_ROUGH_FROM - WALL_CALM_TO);
        return lerp(t * t * (3.0 - 2.0 * t), WALL_CALM, 1.0);
    }

    /** Where the void ends at this column and depth, relative to {@link #voidRadius(int)}. */
    public double wallOffset(int x, int d, int z) {
        return WALL_AMPLITUDE * wallFactor(d) * wallNoise(x, d, z);
    }

    /** Wall displacement in [-1, 1] (multiply by {@link #WALL_AMPLITUDE}). */
    public double wallNoise(int x, int d, int z) {
        double v = 0.7 * wallLarge.sample(x / 90.0, d / 70.0, z / 90.0) + 0.3 * wallSmall.sample(x / 22.0, d / 18.0, z / 22.0);
        return Math.max(-1.0, Math.min(1.0, v));
    }

    /** Raw cave density at a grid node. Caves where the interpolated value is below {@link #CAVE_THRESHOLD}. */
    public double caveDensity(int x, int d, int z) {
        return 0.65 * caveLarge.sample(x / 56.0, d / 36.0, z / 56.0) + 0.35 * caveSmall.sample(x / 20.0, d / 14.0, z / 20.0);
    }

    /** Cave density nodes covering a 16-wide chunk column between depths d0 and d1. */
    public CaveGrid caveGrid(int chunkMinX, int chunkMinZ, int d0, int d1) {
        return new CaveGrid(this, chunkMinX, chunkMinZ, d0, d1);
    }

    /**
     * Cave density nodes covering the blocks [x0, x1] × [z0, z1] between depths d0 and d1 (a
     * chunk with a margin, for the neighbours of its edge blocks).
     */
    public CaveGrid caveGrid(int x0, int z0, int x1, int z1, int d0, int d1) {
        return new CaveGrid(this, x0, z0, x1, z1, d0, d1);
    }

    /** Material at one block. {@code r} must be {@code location().distance(x + 0.5, z + 0.5)}. */
    public Material sample(int x, int d, int z, double r, CaveGrid grid) {
        float voidRadius = voidRadius(d);
        if (d >= FLOOR_TOP) {
            return r < voidRadius + WALL_AMPLITUDE + ROCK_THICKNESS + shellThickness(d) ? Material.SHELL : Material.OUTSIDE;
        }
        RoutePart part = routes.at(x, d, z, r);
        if (part != RoutePart.NONE) {
            return Material.of(part);
        }
        if (d >= SEA_SURFACE - IdoFront.ROOF_TOP && d <= SEA_FLOOR_BOTTOM + 30) {
            IdoFront.Part front = routes.front().at(x, d, z);
            if (front == IdoFront.Part.AIR) {
                return Material.PATH;
            }
            if (front != IdoFront.Part.NONE) {
                return Material.FRONT;
            }
        }
        float shellRadius = voidRadius + WALL_AMPLITUDE + ROCK_THICKNESS;
        if (r < shellRadius && d >= SEA_FLOOR && d < SEA_FLOOR_BOTTOM) {
            return Material.ROCK;
        }
        if (r < voidRadius - WALL_AMPLITUDE
                || r < voidRadius + WALL_AMPLITUDE && r < voidRadius + wallOffset(x, d, z)) {
            if (d >= AbyssCity.TOP) {
                CityPart city = routes.city().at(x, d, z);
                if (city != null) {
                    return city == CityPart.AIR ? Material.VOID : city == CityPart.ROCK ? Material.ROCK : Material.CITY;
                }
            }
            return open(d, Material.VOID);
        }
        if (r >= shellRadius) {
            return r >= shellRadius + shellThickness(d) ? Material.OUTSIDE : Material.SHELL;
        }
        if (r < shellRadius - CAVE_FREE_NEAR_SHELL && grid.density(x, d, z) < CAVE_THRESHOLD) {
            return open(d, Material.CAVE);
        }
        return Material.ROCK;
    }

    /** Whether depth d lies in the water of the Sea of Corpses. */
    public static boolean inSea(int d) {
        return d >= SEA_SURFACE && d < SEA_FLOOR;
    }

    /** Open space at depth d: still water in the sea, else {@code air}. */
    private static Material open(int d, Material air) {
        return inSea(d) ? Material.WATER : air;
    }

    /** Convenience for tests and commands: material at one block, building a one-off grid. */
    public Material sample(int x, int d, int z) {
        CaveGrid grid = caveGrid(Math.floorDiv(x, 16) * 16, Math.floorDiv(z, 16) * 16, d, d);
        return sample(x, d, z, location.distance(x + 0.5, z + 0.5), grid);
    }

    /**
     * Classifies the box [x0, x1] × [d0, d1] × [z0, z1] (block coordinates, inclusive). A result
     * other than {@link Region#MIXED} is exact: every block of the box has that material.
     */
    public Region classify(int x0, int z0, int x1, int z1, int d0, int d1, CaveGrid grid) {
        // Block centres are at +0.5: use them so that the bounds match sample().
        double rMin = location.minDistance(x0 + 0.5, z0 + 0.5, x1 + 0.5, z1 + 0.5);
        double rMax = location.maxDistance(x0 + 0.5, z0 + 0.5, x1 + 0.5, z1 + 0.5);
        float voidMin = Float.MAX_VALUE;
        float voidMax = -Float.MAX_VALUE;
        double outerMax = 0;
        for (int d = d0; d <= d1; d++) {
            float v = voidRadius(d);
            voidMin = Math.min(voidMin, v);
            voidMax = Math.max(voidMax, v);
            outerMax = Math.max(outerMax, v + WALL_AMPLITUDE + ROCK_THICKNESS + shellThickness(d));
        }
        if (rMin >= outerMax) {
            return Region.ALL_OUTSIDE;
        }
        if (d1 >= FLOOR_TOP) {
            return Region.MIXED;
        }
        if (routes.mayTouch(x0, z0, x1, z1, d0, d1) || routes.front().mayTouch(x0, z0, x1, z1, d0, d1)) {
            return Region.MIXED;
        }
        double shellLow = voidMin + WALL_AMPLITUDE + ROCK_THICKNESS;
        if (d0 >= SEA_FLOOR && d1 < SEA_FLOOR_BOTTOM) {
            return rMax < shellLow ? Region.ALL_ROCK : Region.MIXED;
        }
        if (d1 >= SEA_FLOOR && d0 < SEA_FLOOR_BOTTOM) {
            return Region.MIXED;
        }
        AbyssCity city = routes.city();
        if (d1 >= AbyssCity.TOP && d0 <= city.bottom() && rMin < voidMax + WALL_AMPLITUDE) {
            // The city fills the void: exact only for boxes wholly inside it.
            if (d0 < AbyssCity.TOP || d1 > city.bottom() || rMax >= voidMin - WALL_AMPLITUDE) {
                return Region.MIXED;
            }
            return city.classify(x0, z0, x1, z1, d0, d1);
        }
        boolean wet = d0 < SEA_FLOOR && d1 >= SEA_SURFACE;
        if (rMax < voidMin - WALL_AMPLITUDE) {
            if (!wet) {
                return Region.ALL_VOID;
            }
            return inSea(d0) && inSea(d1) ? Region.ALL_WATER : Region.MIXED;
        }
        double shellMin = voidMin + WALL_AMPLITUDE + ROCK_THICKNESS;
        if (rMin >= voidMax + WALL_AMPLITUDE && rMax < shellMin && grid.minDensity(x0, z0, x1, z1, d0, d1) >= CAVE_THRESHOLD) {
            return Region.ALL_ROCK;
        }
        return Region.MIXED;
    }

    // ---------------------------------------------------------------- ocean and island ring

    /** Outer radius of the island ring at the angle of (x, z). */
    public double islandOuterRadius(double x, double z) {
        double angle = Math.atan2(z - location.centerZ(), x - location.centerX());
        double cx = Math.cos(angle);
        double cz = Math.sin(angle);
        double n = 0.7 * rimNoise.sample(cx * 3.0, cz * 3.0, 0.5) + 0.3 * rimNoise.sample(cx * 9.0 + 40.0, cz * 9.0, 7.5);
        return (ISLAND_OUTER + ISLAND_OUTER_NOISE * Math.max(-1.0, Math.min(1.0, n))) * scale;
    }

    /**
     * Continentalness around the Abyss: island ring, then deep ocean up to {@link #OCEAN_RADIUS},
     * then a smooth return to the vanilla value. Exactly {@code vanilla} further away.
     */
    public double continents(double x, double z, double vanilla) {
        double r = location.distance(x, z);
        double oceanEnd = (OCEAN_RADIUS + OCEAN_BLEND) * scale;
        if (r >= oceanEnd) {
            return vanilla;
        }
        double ocean = DEEP_OCEAN;
        if (r > OCEAN_RADIUS * scale) {
            ocean = lerp(smoothstep((r - OCEAN_RADIUS * scale) / (OCEAN_BLEND * scale)), DEEP_OCEAN, vanilla);
        }
        double outer = islandOuterRadius(x, z);
        double coastStart = outer - COAST_INNER * scale;
        double coastEnd = outer + COAST_OUTER * scale;
        if (r >= coastEnd) {
            return ocean;
        }
        double island = Math.max(0.18, Math.min(0.5, 0.3 + 0.15 * vanilla));
        if (r <= coastStart) {
            return island;
        }
        return lerp(smoothstep((r - coastStart) / (coastEnd - coastStart)), island, ocean);
    }

    /** Radius beyond which {@link #continents} returns the vanilla value. */
    public double continentsInfluenceRadius() {
        return (OCEAN_RADIUS + OCEAN_BLEND) * scale;
    }

    static double lerp(double t, double a, double b) {
        return a + t * (b - a);
    }

    static double smoothstep(double t) {
        t = Math.max(0.0, Math.min(1.0, t));
        return t * t * (3.0 - 2.0 * t);
    }
}
