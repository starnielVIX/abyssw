package fr.abysse.layer;

import fr.abysse.layer.LayerAmbiance.Zone;

/**
 * PURE JAVA look of the walls of the seven layers: rock, strata, ground cover, plants, hanging
 * plants and climbing plants. Every answer is a function of the Abyss seed and the global
 * position ({@code x}, {@code d}, {@code z}) only, so an overlap zone is dressed the same way in
 * both dimensions.
 *
 * <p>The interior of the rock is the base rock of the zone; the faces that touch the air show
 * strata of 4-metre slabs. Zone edges are dithered over ±{@link #BLEND} metres.
 */
public final class LayerPalette {
    /** Half-width (metres) of the dithered transition between the rocks of two zones. */
    public static final int BLEND = 24;
    /** Thickness (metres) of one stratum. */
    public static final int SLAB = 4;
    /** Longest hanging plant (cave vines). */
    public static final int MAX_HANG = 6;
    /** Depths of the field of white flowers in the Goblet of Giants. */
    public static final int FLOWER_FIELD_TOP = 9200;
    public static final int FLOWER_FIELD_BOTTOM = 10400;

    public enum Rock { STONE, ANDESITE, DIORITE, TUFF, DEEPSLATE, SMOOTH_BASALT, CALCITE, DRIPSTONE, BLACKSTONE, BASALT, PACKED_MUD, BROWN_TERRACOTTA, TERRACOTTA }

    /** What covers the top of a rock face open to the sky. */
    public enum Cover { NONE, GRASS_BLOCK, MOSS_BLOCK, ROOTED_DIRT, COARSE_DIRT, GRAVEL, COBBLED_DEEPSLATE, MUD, BONE_BLOCK, SOUL_SOIL;
        /** Whether grass and flowers can grow on it. */
        public boolean soil() {
            return this == GRASS_BLOCK || this == MOSS_BLOCK || this == ROOTED_DIRT || this == COARSE_DIRT;
        }
    }

    /** Plant standing on a cover. */
    public enum Plant { NONE, SHORT_GRASS, FERN, DANDELION, POPPY, CORNFLOWER, OXEYE_DAISY, LILY_OF_THE_VALLEY, MOSS_CARPET, AZALEA, ETERNAL_FLOWER }

    /** Plant hanging under rock. */
    public enum Hang { NONE, HANGING_ROOTS, CAVE_VINES, DRIPSTONE }

    /** Plant (or crystal) on a vertical face. */
    public enum Side { NONE, VINE, GLOW_LICHEN, CRYSTAL }

    private final long seed;

    public LayerPalette(long seed) {
        this.seed = seed;
    }

    // ------------------------------------------------------------------------------- hashing

    static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }

    long hash(int salt, long a, long b, long c) {
        return mix(seed + salt * 0x9E3779B97F4A7C15L + mix(a * 0x632BE59BD9B4E019L + mix(b * 0x85157AF5L + mix(c))));
    }

    /** Uniform value in [0, 1) for a position and a purpose. */
    double unit(int salt, long a, long b, long c) {
        return (hash(salt, a, b, c) >>> 11) * 0x1.0p-53;
    }

    // ---------------------------------------------------------------------------------- rock

    /** Zone whose rock a depth gets (dithered at the edges, per slab). */
    public Zone rockZone(int d) {
        int slab = Math.floorDiv(d, SLAB);
        int jitter = (int) Math.round((unit(1, slab, 0, 0) * 2.0 - 1.0) * BLEND);
        return Zone.at(slab * SLAB + SLAB / 2.0 + jitter);
    }

    /** Rock of the inside of the walls at depth d. */
    public Rock baseRock(int d) {
        return base(rockZone(d));
    }

    private static Rock base(Zone zone) {
        return switch (zone) {
            case CLIFFS, JUNGLE -> Rock.STONE;
            case INVERTED_FOREST -> Rock.TUFF;
            case GREAT_FAULT, SEA -> Rock.DEEPSLATE;
            case GOBLET -> Rock.CALCITE;
            case CAPITAL -> Rock.DRIPSTONE;
            case MAELSTROM -> Rock.BLACKSTONE;
        };
    }

    /** Rock of a face open to the air at depth d: strata of {@link #SLAB} metres. */
    public Rock faceRock(int d) {
        Zone zone = rockZone(d);
        double u = unit(2, Math.floorDiv(d, SLAB), 0, 0);
        return switch (zone) {
            case CLIFFS -> u < 0.6 ? Rock.STONE : u < 0.9 ? Rock.ANDESITE : Rock.DIORITE;
            case JUNGLE -> u < 0.5 ? Rock.STONE : u < 0.8 ? Rock.ANDESITE : Rock.TUFF;
            case INVERTED_FOREST -> u < 0.5 ? Rock.TUFF : u < 0.8 ? Rock.DEEPSLATE : Rock.ANDESITE;
            case GREAT_FAULT -> u < 0.6 ? Rock.DEEPSLATE : u < 0.8 ? Rock.TUFF : Rock.SMOOTH_BASALT;
            case GOBLET -> u < 0.5 ? Rock.CALCITE : u < 0.8 ? Rock.DIORITE : Rock.DRIPSTONE;
            case SEA -> u < 0.6 ? Rock.DEEPSLATE : u < 0.85 ? Rock.TUFF : Rock.SMOOTH_BASALT;
            // Layer 6: dark brown and grey-beige rock with warm ochre bands.
            case CAPITAL -> u < 0.4 ? Rock.DRIPSTONE : u < 0.65 ? Rock.BROWN_TERRACOTTA : u < 0.85 ? Rock.PACKED_MUD : Rock.TERRACOTTA;
            case MAELSTROM -> u < 0.5 ? Rock.BLACKSTONE : u < 0.8 ? Rock.BASALT : Rock.DEEPSLATE;
        };
    }

    // ------------------------------------------------------------------------------ dressing

    /** Cover of a rock block at (x, d, z) whose block above is open air. */
    public Cover cover(int x, int d, int z) {
        double u = unit(3, x, d, z);
        return switch (Zone.at(d)) {
            case CLIFFS -> u < 0.65 ? Cover.GRASS_BLOCK : u < 0.75 ? Cover.MOSS_BLOCK : u < 0.85 ? Cover.COARSE_DIRT : Cover.NONE;
            case JUNGLE -> u < 0.45 ? Cover.MOSS_BLOCK : u < 0.85 ? Cover.GRASS_BLOCK : u < 0.95 ? Cover.ROOTED_DIRT : Cover.NONE;
            case INVERTED_FOREST -> u < 0.5 ? Cover.MOSS_BLOCK : u < 0.8 ? Cover.ROOTED_DIRT : Cover.NONE;
            case GREAT_FAULT -> u < 0.25 ? Cover.GRAVEL : u < 0.45 ? Cover.COBBLED_DEEPSLATE : Cover.NONE;
            case GOBLET -> u < 0.5 ? Cover.MOSS_BLOCK : u < 0.7 ? Cover.GRASS_BLOCK : Cover.NONE;
            case SEA -> u < 0.3 ? Cover.COBBLED_DEEPSLATE : u < 0.4 ? Cover.MOSS_BLOCK : Cover.NONE;
            case CAPITAL -> u < 0.3 ? Cover.MOSS_BLOCK : u < 0.55 ? Cover.COARSE_DIRT : Cover.NONE;
            case MAELSTROM -> u < 0.3 ? Cover.SOUL_SOIL : u < 0.45 ? Cover.GRAVEL : Cover.NONE;
        };
    }

    /**
     * Cover of a rock block at (x, d, z) under still water (the floor and ledges of the sea):
     * mud, gravel and the bones that gave the sea its name.
     */
    public Cover seabed(int x, int d, int z) {
        double u = unit(10, x, d, z);
        return u < 0.08 ? Cover.BONE_BLOCK : u < 0.45 ? Cover.MUD : u < 0.7 ? Cover.GRAVEL : Cover.NONE;
    }

    /** Whether depth d lies in the field of white flowers. */
    public static boolean inFlowerField(int d) {
        return d >= FLOWER_FIELD_TOP && d < FLOWER_FIELD_BOTTOM;
    }

    /**
     * Plant in the air block at (x, d, z) standing on the covered rock at d + 1 (depth grows
     * downwards).
     */
    public Plant plant(int x, int d, int z) {
        Cover below = cover(x, d + 1, z);
        if (below == Cover.NONE || !below.soil()) {
            return below == Cover.NONE && Zone.at(d) == Zone.INVERTED_FOREST && unit(4, x, d, z) < 0.1 ? Plant.MOSS_CARPET : Plant.NONE;
        }
        double u = unit(4, x, d, z);
        return switch (Zone.at(d)) {
            case CLIFFS -> u < 0.30 ? Plant.SHORT_GRASS : u < 0.34 ? Plant.FERN : u < 0.36 ? Plant.DANDELION
                    : u < 0.37 ? Plant.POPPY : u < 0.38 ? Plant.CORNFLOWER : u < 0.39 ? Plant.OXEYE_DAISY : Plant.NONE;
            case JUNGLE -> u < 0.30 ? Plant.SHORT_GRASS : u < 0.50 ? Plant.FERN
                    : u < 0.60 ? (below == Cover.MOSS_BLOCK ? Plant.MOSS_CARPET : Plant.NONE)
                    : u < 0.62 ? Plant.AZALEA : u < 0.63 ? Plant.POPPY : Plant.NONE;
            case INVERTED_FOREST -> u < 0.20 ? Plant.FERN : u < 0.35 ? Plant.MOSS_CARPET : u < 0.45 ? Plant.SHORT_GRASS : Plant.NONE;
            case GOBLET -> inFlowerField(d)
                    ? (u < 0.45 ? Plant.ETERNAL_FLOWER : u < 0.55 ? Plant.SHORT_GRASS : Plant.NONE)
                    : (u < 0.04 ? Plant.LILY_OF_THE_VALLEY : u < 0.24 ? Plant.SHORT_GRASS : u < 0.29 ? Plant.MOSS_CARPET
                    : u < 0.30 ? Plant.ETERNAL_FLOWER : Plant.NONE);
            case SEA -> below == Cover.MOSS_BLOCK && u < 0.3 ? Plant.MOSS_CARPET : Plant.NONE;
            case CAPITAL -> below == Cover.MOSS_BLOCK ? (u < 0.3 ? Plant.MOSS_CARPET : u < 0.36 ? Plant.AZALEA : Plant.NONE)
                    : u < 0.15 ? Plant.SHORT_GRASS : Plant.NONE;
            case GREAT_FAULT, MAELSTROM -> Plant.NONE;
        };
    }

    /** A hanging plant rooted under the rock at (x, d0, z): its kind and length. */
    public record Hanger(Hang kind, int length) {
        static final Hanger NONE = new Hanger(Hang.NONE, 0);
    }

    /** What hangs under the rock block at (x, d0, z) (open air below it). */
    public Hanger hanger(int x, int d0, int z) {
        double u = unit(5, x, d0, z);
        int length = 1 + (int) (unit(6, x, d0, z) * MAX_HANG);
        return switch (Zone.at(d0)) {
            case CLIFFS -> u < 0.05 ? new Hanger(Hang.HANGING_ROOTS, 1) : Hanger.NONE;
            case JUNGLE -> u < 0.15 ? new Hanger(Hang.HANGING_ROOTS, 1)
                    : u < 0.20 ? new Hanger(Hang.CAVE_VINES, Math.min(4, length)) : Hanger.NONE;
            case INVERTED_FOREST -> u < 0.25 ? new Hanger(Hang.HANGING_ROOTS, 1)
                    : u < 0.37 ? new Hanger(Hang.CAVE_VINES, length) : Hanger.NONE;
            case GREAT_FAULT -> u < 0.04 ? new Hanger(Hang.DRIPSTONE, 1 + length % 2) : Hanger.NONE;
            case GOBLET -> u < 0.05 ? new Hanger(Hang.HANGING_ROOTS, 1) : Hanger.NONE;
            case SEA -> u < 0.06 ? new Hanger(Hang.HANGING_ROOTS, 1) : Hanger.NONE;
            case CAPITAL -> u < 0.08 ? new Hanger(Hang.CAVE_VINES, length) : u < 0.11 ? new Hanger(Hang.DRIPSTONE, 1 + length % 2) : Hanger.NONE;
            case MAELSTROM -> u < 0.08 ? new Hanger(Hang.DRIPSTONE, 1 + length % 3) : Hanger.NONE;
        };
    }

    /** Whether the cave vine segment at (x, d, z) carries glow berries. */
    public boolean berries(int x, int d, int z) {
        return unit(7, x, d, z) < 0.3;
    }

    /**
     * Plant on the face of the rock next to the air block at (x, d, z), on side {@code side}
     * (0 north, 1 east, 2 south, 3 west). Vines come in runs of a few metres.
     */
    public Side side(int x, int d, int z, int side) {
        Zone zone = Zone.at(d);
        double vineChance = switch (zone) {
            case CLIFFS -> 0.18;
            case JUNGLE -> 0.45;
            case INVERTED_FOREST -> 0.30;
            case GOBLET -> 0.10;
            case SEA -> 0.06;
            case CAPITAL -> 0.12;
            case GREAT_FAULT, MAELSTROM -> 0.0;
        };
        int maxRun = zone == Zone.JUNGLE ? 14 : 10;
        int bucket = Math.floorDiv(d, 16);
        long h = hash(8, x * 4L + side, bucket, z);
        double u = (h >>> 11) * 0x1.0p-53;
        if (u < vineChance) {
            int start = (int) ((h >>> 3) & 15);
            int run = 2 + (int) ((h >>> 7) % (maxRun - 1));
            int at = d - bucket * 16;
            if (at >= start && at < start + run) {
                return Side.VINE;
            }
        }
        double lichen = switch (zone) {
            case INVERTED_FOREST, GOBLET, SEA -> 0.05;
            case GREAT_FAULT, MAELSTROM -> 0.02;
            case CAPITAL -> 0.04;
            default -> 0.0;
        };
        double crystal = switch (zone) {
            case CAPITAL -> 0.012;
            case MAELSTROM -> 0.012;
            default -> 0.0;
        };
        double v = unit(9, x * 4L + side, d, z);
        return v < lichen ? Side.GLOW_LICHEN : v < lichen + crystal ? Side.CRYSTAL : Side.NONE;
    }
}
