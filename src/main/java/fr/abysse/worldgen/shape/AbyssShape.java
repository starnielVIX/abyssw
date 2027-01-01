package fr.abysse.worldgen.shape;

import java.util.ArrayList;
import java.util.List;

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
        /** Fixed rope of layer 1, new and worn. */
        ROPE,
        WORN_ROPE,
        /** Stone cup of a madokajack nest on the wall of the Great Fault (see {@link FaultNetwork}). */
        NEST,
        /** Moss filling a madokajack nest. */
        NEST_MOSS,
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
                case ROPE -> ROPE;
                case WORN_ROPE -> WORN_ROPE;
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
    /**
     * Thickness of rock behind the furthest wall position: room for the tunnels, camps and the cave network of layer 3
     * of the routes, no more (beyond it nobody goes, and every block of it costs generation time).
     */
    public static final int ROCK_THICKNESS = 64;
    /** Rock behind the mean wall of the Great Fault (layer 3), where the cave network is dug. */
    public static final int FAULT_ROCK = (int) FaultNetwork.DEEP + 10;
    /** Rock behind the furthest wall of the terraces of layer 1 (their caves and tunnels stay within it). */
    public static final int EDGE_ROCK = 28;
    /**
     * Rows of rock in front of the shell where bedrock grows in like the roof of the nether: the
     * deeper into them, the likelier bedrock; the shell behind them is always whole.
     */
    public static final int SHELL_FRINGE = 5;
    /** Thinnest shell; thicker where the profile slopes so that it never has holes. */
    public static final int MIN_SHELL = 3;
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
    /** Deep ocean forced up to this radius (the ring itself is written by {@link RingTerrain})... */
    public static final double OCEAN_RADIUS = 3500.0;
    /** ...then blended back to vanilla over this width. */
    public static final double OCEAN_BLEND = 1000.0;
    /** Continentalness of the forced deep ocean. */
    public static final double DEEP_OCEAN = -0.75;

    private static final int PROFILE_MIN = -1000;
    private static final int PROFILE_MAX = 21000;

    private final AbyssLocation location;
    private final double scale;
    private final float[] radius;
    private final byte[] shell;
    private final AbyssNoise wallLarge;
    /** Salt of the bedrock fringe. */
    private final long seedSalt;
    private final AbyssNoise wallSmall;
    private final AbyssRoutes routes;
    private final RingTerrain ring;
    private final EdgeTerrain edge;
    private final FunnelTerrain funnel;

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
        this.seedSalt = AbyssNoise.mix(abyssSeed + 3);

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
        this.routes = new AbyssRoutes(abyssSeed, location, this::voidRadius, scale, new EdgeTerrain.Rim() {
            @Override
            public double wall(int x, int d, int z) {
                return voidRadius(d) + wallOffset(x, d, z);
            }

            @Override
            public double base(int d) {
                return voidRadius(d);
            }

            @Override
            public double spread(int d) {
                return WALL_AMPLITUDE * wallFactor(d);
            }
        });
        this.edge = routes.edge();
        this.funnel = routes.funnel();
        this.ring = new RingTerrain(abyssSeed, location, scale, voidRadius(0));
        List<int[]> heads = new ArrayList<>();
        for (int route = 0; route < AbyssRoutes.COUNT; route++) {
            int[] head = routes.points(route).get(0);
            heads.add(new int[] {head[0], 64 - head[1], head[2]});
        }
        ring.trailheads(heads);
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
        if (d <= 1450) {
            // Layer 1 (its terraces are EdgeTerrain); kept 100 m into layer 2 so the merge points at d 1350 stay at 500.
            return 500;
        } else if (d < 1960) {
            // Layer 2 (FunnelTerrain): the plateaus close in towards the neck.
            return lerp((d - 1450) / 510.0, 500, FunnelTerrain.HOLE);
        } else if (d < FunnelTerrain.CEILING) {
            // The neck over the inverted forest is the free shaft.
            return FunnelTerrain.HOLE;
        } else if (d < FunnelTerrain.STEPS_TOP) {
            return FunnelTerrain.CAVERN;
        } else if (d < FunnelTerrain.END) {
            return lerp(Math.min(1.0, (d - FunnelTerrain.STEPS_TOP) / (double) (FunnelTerrain.END - 100 - FunnelTerrain.STEPS_TOP)), FunnelTerrain.CAVERN, 350);
        } else if (d < 7000) {
            return 350;
        } else if (d < 12000) {
            return lerp((d - 7000) / 5000.0, 350, 500);
        } else if (d < 12150) {
            return lerp((d - 12000) / 150.0, 500, 1000);
        } else if (d < 13000) {
            // The Sea of Corpses keeps its width down to its floor.
            return 1000;
        } else if (d < AbyssCity.LAST_FEET) {
            // Layer 6: the funnel of the city, plus the room its streets and cliff houses need.
            return funnel(d) + AbyssCity.MARGIN;
        } else if (d <= 20000) {
            return lerp((d - AbyssCity.LAST_FEET) / 4500.0, AbyssCity.SHAFT, 75);
        }
        return 0;
    }

    /**
     * Unscaled radius of the funnel of layer 6 at depth d: the outer edge of the spiral of the city
     * ({@link AbyssCity#edgeRadius}), from the width of the sea under its floor to the 600 m shaft
     * of layer 7.
     */
    public static double funnel(double d) {
        return AbyssCity.edgeRadius(d);
    }

    private static int profileIndex(int d) {
        return Math.max(0, Math.min(PROFILE_MAX - PROFILE_MIN, d - PROFILE_MIN));
    }

    /** Smoothed, scaled radius of the void at depth {@code d}. */
    public float voidRadius(int d) {
        return radius[profileIndex(d)];
    }

    /**
     * Inner radius of the shell at depth {@code d}: at least {@link #ROCK_THICKNESS} of rock behind the furthest wall
     * (in layer 1, {@link #EDGE_ROCK} behind the furthest wall of the terraces).
     */
    public float shellRadius(int d) {
        float shell = voidRadius(d) + WALL_AMPLITUDE + ROCK_THICKNESS;
        if (d >= FunnelTerrain.END - 60 && d < FaultNetwork.BOTTOM + 60) {
            // The Great Fault: a thicker band of rock holds the cave network (FaultNetwork.DEEP behind the mean wall),
            // stepping back over 60 rows above and below it.
            int out = Math.min(d - (FunnelTerrain.END - 60), FaultNetwork.BOTTOM + 60 - d);
            shell = Math.max(shell, voidRadius(d) + Math.min(FAULT_ROCK, ROCK_THICKNESS + WALL_AMPLITUDE + out));
        }
        if (d >= 0 && d < EdgeTerrain.END) {
            shell = (float) Math.max(shell, edge.maxWall(d) + EDGE_ROCK);
            // The last rows of layer 1 close over the wider bowl of layer 2: the shell steps out to meet it.
            shell = (float) Math.max(shell, funnel.maxWall(FunnelTerrain.TOP) + EDGE_ROCK - 2.0 * (FunnelTerrain.TOP - d));
        } else if (d >= FunnelTerrain.TOP && d < FunnelTerrain.END) {
            shell = (float) (funnel.maxWall(d) + EDGE_ROCK);
            // The first rows close under the wider last floors of layer 1: the shell steps in from theirs.
            int top = FunnelTerrain.TOP;
            shell = (float) Math.max(shell, edge.maxWall(top - 1) + EDGE_ROCK - 2.0 * (d - top + 1));
            // ... and steps back out to the shell of layer 3 over its last rows.
            int end = FunnelTerrain.END;
            shell = (float) Math.max(shell, voidRadius(end) + FAULT_ROCK - 2.0 * (end - d));
        }
        return shell;
    }

    /** The terraces of layer 1. */
    public EdgeTerrain edge() {
        return edge;
    }

    /** The funnel forest and the inverted forest of layer 2. */
    public FunnelTerrain funnel() {
        return funnel;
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

    /** Material at one block. {@code r} must be {@code location().distance(x + 0.5, z + 0.5)}. */
    public Material sample(int x, int d, int z, double r) {
        float voidRadius = voidRadius(d);
        if (d >= FLOOR_TOP) {
            return r < shellRadius(d) + shellThickness(d) ? Material.SHELL : Material.OUTSIDE;
        }
        RoutePart part = routes.at(x, d, z, r);
        if (part != RoutePart.NONE) {
            return Material.of(part);
        }
        if (d >= FaultNetwork.TOP - 8 && d <= FaultNetwork.BOTTOM + 8) {
            FaultNetwork.Part cave = routes.fault().at(x, d, z);
            switch (cave) {
                case NONE -> {
                    if (routes.fault().caveAir(x, d, z)) {
                        return Material.PATH;
                    }
                }
                case AIR, VAULT -> {
                    return Material.PATH;
                }
                case FLOOR -> {
                    return Material.PATH_FLOOR;
                }
                case WATER -> {
                    return Material.WATER;
                }
                case SOLID -> {
                    return Material.PATH_FLOOR;
                }
                case NEST_WALL -> {
                    return Material.NEST;
                }
                case NEST_FILL -> {
                    return Material.NEST_MOSS;
                }
                case ROPE -> {
                    return Material.WORN_ROPE;
                }
                case LADDER_NORTH -> {
                    return Material.LADDER_NORTH;
                }
                case LADDER_SOUTH -> {
                    return Material.LADDER_SOUTH;
                }
                case LADDER_WEST -> {
                    return Material.LADDER_WEST;
                }
                case LADDER_EAST -> {
                    return Material.LADDER_EAST;
                }
            }
        }
        if (d >= IdoFront.DECK - IdoFront.ROOF_TOP && d <= SEA_FLOOR_BOTTOM + 30) {
            IdoFront.Part front = routes.front().at(x, d, z);
            if (front == IdoFront.Part.AIR) {
                return Material.PATH;
            }
            if (front != IdoFront.Part.NONE) {
                return Material.FRONT;
            }
        }
        float shellRadius = shellRadius(d);
        if (d >= 0 && d < EdgeTerrain.END) {
            if (r >= shellRadius) {
                return r >= shellRadius + shellThickness(d) ? Material.OUTSIDE : Material.SHELL;
            }
            return edge.solid(x, d, z) ? rock(x, d, z, r, shellRadius) : Material.VOID;
        }
        if (d >= FunnelTerrain.TOP && d < FunnelTerrain.END) {
            if (r >= shellRadius) {
                return r >= shellRadius + shellThickness(d) ? Material.OUTSIDE : Material.SHELL;
            }
            return funnel.solid(x, d, z) ? rock(x, d, z, r, shellRadius) : Material.VOID;
        }
        if (r < shellRadius && d >= SEA_FLOOR && d < SEA_FLOOR_BOTTOM) {
            return rock(x, d, z, r, shellRadius);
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
        return rock(x, d, z, r, shellRadius);
    }

    /** Rock, or bedrock of the fringe in front of the shell (nether-roof style, never a hole behind it). */
    private Material rock(int x, int d, int z, double r, float shellRadius) {
        double into = r - (shellRadius - SHELL_FRINGE);
        if (into <= 0) {
            return Material.ROCK;
        }
        long h = AbyssNoise.mix(((long) x * 0x9E3779B1L) ^ ((long) d * 0x85EBCA77L) ^ ((long) z * 0xC2B2AE3DL) ^ seedSalt);
        double roll = (h >>> 11) * 0x1.0p-53;
        return roll < into / SHELL_FRINGE ? Material.SHELL : Material.ROCK;
    }

    /** Whether depth d lies in the water of the Sea of Corpses. */
    public static boolean inSea(int d) {
        return d >= SEA_SURFACE && d < SEA_FLOOR;
    }

    /** Open space at depth d: still water in the sea, else {@code air}. */
    private static Material open(int d, Material air) {
        return inSea(d) ? Material.WATER : air;
    }

    /** Convenience for tests and commands: material at one block. */
    public Material sample(int x, int d, int z) {
        return sample(x, d, z, location.distance(x + 0.5, z + 0.5));
    }

    /**
     * Classifies the box [x0, x1] × [d0, d1] × [z0, z1] (block coordinates, inclusive). A result
     * other than {@link Region#MIXED} is exact: every block of the box has that material.
     */
    public Region classify(int x0, int z0, int x1, int z1, int d0, int d1) {
        // Block centres are at +0.5: use them so that the bounds match sample().
        double rMin = location.minDistance(x0 + 0.5, z0 + 0.5, x1 + 0.5, z1 + 0.5);
        double rMax = location.maxDistance(x0 + 0.5, z0 + 0.5, x1 + 0.5, z1 + 0.5);
        float voidMin = Float.MAX_VALUE;
        float voidMax = -Float.MAX_VALUE;
        double outerMax = 0;
        double shellMinAll = Double.MAX_VALUE;
        for (int d = d0; d <= d1; d++) {
            float v = voidRadius(d);
            voidMin = Math.min(voidMin, v);
            voidMax = Math.max(voidMax, v);
            outerMax = Math.max(outerMax, shellRadius(d) + shellThickness(d));
            shellMinAll = Math.min(shellMinAll, shellRadius(d));
        }
        if (rMin >= outerMax) {
            return Region.ALL_OUTSIDE;
        }
        if (d1 >= FLOOR_TOP) {
            return Region.MIXED;
        }
        if (routes.mayTouch(x0, z0, x1, z1, d0, d1) || routes.front().mayTouch(x0, z0, x1, z1, d0, d1)
                || routes.fault().mayTouch(x0, z0, x1, z1, d0, d1)) {
            return Region.MIXED;
        }
        if (d1 >= 0 && d0 < EdgeTerrain.END) {
            if (d0 < 0 || d1 >= EdgeTerrain.END) {
                return Region.MIXED;
            }
            if (rMax >= shellMinAll - SHELL_FRINGE) {
                return Region.MIXED;
            }
            if (rMax < edge.shaft() - 1) {
                return Region.ALL_VOID;
            }
            double wall = 0;
            for (int d = d0; d <= d1; d++) {
                wall = Math.max(wall, edge.maxWall(d));
            }
            if (rMin > wall + 1) {
                return Region.ALL_ROCK;
            }
            return edge.classify(x0, z0, x1, z1, d0, d1);
        }
        if (d1 >= FunnelTerrain.TOP && d0 < FunnelTerrain.END) {
            if (d0 < FunnelTerrain.TOP || d1 >= FunnelTerrain.END) {
                return Region.MIXED;
            }
            if (rMax >= shellMinAll - SHELL_FRINGE) {
                return Region.MIXED;
            }
            double free = Double.MAX_VALUE;
            double wall = 0;
            for (int d = d0; d <= d1; d++) {
                free = Math.min(free, funnel.shaft(d));
                wall = Math.max(wall, funnel.maxWall(d));
            }
            if (rMax < free - 1) {
                return Region.ALL_VOID;
            }
            if (rMin > wall + 1) {
                return Region.ALL_ROCK;
            }
            return funnel.classify(x0, z0, x1, z1, d0, d1);
        }
        double shellLow = shellMinAll;
        if (d0 >= SEA_FLOOR && d1 < SEA_FLOOR_BOTTOM) {
            return rMax < shellLow - SHELL_FRINGE ? Region.ALL_ROCK : Region.MIXED;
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
        double shellMin = shellMinAll;
        if (rMin >= voidMax + WALL_AMPLITUDE && rMax < shellMin - SHELL_FRINGE) {
            return Region.ALL_ROCK;
        }
        return Region.MIXED;
    }

    // ---------------------------------------------------------------- ring and ocean

    /** The plateau, the ring of mountains and the foot of its cliff. */
    public RingTerrain ring() {
        return ring;
    }

    /**
     * Continentalness around the Abyss: deep ocean up to {@link #OCEAN_RADIUS} (the ring inside it is
     * written over the vanilla terrain by {@link RingTerrain}), then a smooth return to the vanilla
     * value. Exactly {@code vanilla} further away.
     */
    public double continents(double x, double z, double vanilla) {
        double r = location.distance(x, z);
        if (r >= (OCEAN_RADIUS + OCEAN_BLEND) * scale) {
            return vanilla;
        }
        if (r <= OCEAN_RADIUS * scale) {
            return DEEP_OCEAN;
        }
        return lerp(smoothstep((r - OCEAN_RADIUS * scale) / (OCEAN_BLEND * scale)), DEEP_OCEAN, vanilla);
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
