package fr.abysse.worldgen.shape;

/**
 * What the town of Orth ({@link RingCity}) puts at one block. A block of the plan is a code
 * {@code part << 4 | variant << 2 | direction}: the variant picks a colour, a palette or a wood,
 * the direction (0 north, 1 east, 2 south, 3 west) orients stairs, doors, beds and furniture (for logs
 * it is the axis: 0 upright, 1 along x, 2 along z). Code 0 ({@link #NONE}) leaves the block to the
 * terrain. Blocks the writer mixes (paving, walls, plaster) are drawn block by block from a hash.
 */
public enum OrthPart {
    NONE,
    AIR,
    /** Stone filling the foundations. */
    STONE,
    DIRT,
    GRASS,
    /** Paving: variant 0 stone bricks (streets), 1 cobbles (alleys), 2 polished andesite and smooth stone (squares), 3 mud and coarse dirt (the South). */
    PAVING,
    COBBLE,
    /** Retaining walls and stone buildings (stone bricks, some cracked and mossy). */
    WALL,
    CHISELED,
    POLISHED,
    /** Bottom stone brick slab (half steps). */
    SLAB,
    /** Stone brick stairs, named after their high side. */
    STAIR,
    /** Upside-down stone brick stairs (cornices, arches). */
    STAIR_TOP,
    /** Stone brick wall along drops (connects to its neighbours). */
    PARAPET,
    /** Socle of the houses: variant 0 stone bricks, 1 cobbles, 2 mossy stone, 3 tuff bricks; mixed. */
    SOCLE,
    /** Plastered walls: variant 0 calcite, 1 smooth sandstone, 2 white terracotta, 3 polished diorite; mixed. */
    PLASTER,
    /** Timber: variant 0 spruce, 1 dark oak, 2 oak, 3 stripped dark oak; direction = axis. */
    TIMBER,
    /** Planks: variant 0 spruce, 1 dark oak, 2 oak, 3 birch. */
    PLANKS,
    /** More planks for the patched shacks: variant 0 jungle, 1 acacia, 2 mangrove, 3 pale oak. */
    PLANKS_B,
    /** Oak floorboards. */
    FLOOR,
    /** Dark oak deck of bridges, quays and platforms. */
    DECK,
    /** Roof palette A: variant 0 brick, 1 mangrove, 2 polished granite, 3 mud brick. */
    ROOF_A_STAIR,
    ROOF_A_STAIR_TOP,
    ROOF_A_SLAB,
    ROOF_A_FULL,
    /** Roof palette B: variant 0 spruce, 1 dark oak, 2 deepslate tiles, 3 oxidized cut copper. */
    ROOF_B_STAIR,
    ROOF_B_STAIR_TOP,
    ROOF_B_SLAB,
    ROOF_B_FULL,
    /** Wooden stairs (variant = wood as {@link #PLANKS}): steps, seats, balconies. */
    WOOD_STAIR,
    WOOD_STAIR_TOP,
    /** Top slab of planks (variant = wood): tables, counters, ledges. */
    WOOD_SLAB_TOP,
    WOOD_SLAB,
    WINDOW,
    GLASS,
    /** Door (variant = wood as {@link #PLANKS}, direction = facing). */
    DOOR_LOWER,
    DOOR_UPPER,
    /** Fence (variant = wood). */
    FENCE,
    LADDER,
    /** Trapdoor open against the wall it faces away from: a shutter (variant = wood, 3 iron). */
    SHUTTER,
    /** Closed iron trapdoor on the lower half: the tin of the shacks' roofs. */
    TIN,
    LANTERN,
    HANGING_LANTERN,
    SOUL_LANTERN,
    CHAIN,
    /** Beds (direction: from the foot towards the head); variant = colour. */
    BED_FOOT,
    BED_HEAD,
    CHEST,
    BARREL,
    CRAFTING,
    FURNACE,
    SMOKER,
    BLAST_FURNACE,
    ANVIL,
    SMITHING,
    GRINDSTONE,
    LECTERN,
    BOOKSHELF,
    CARTOGRAPHY,
    LOOM,
    COMPOSTER,
    HAY,
    CAULDRON,
    LAVA_CAULDRON,
    BELL,
    /** Flower pot: variant 0 poppy, 1 dandelion, 2 fern, 3 azalea. */
    FLOWER_POT,
    /** Colours: variant 0 white, 1 red, 2 blue, 3 yellow. */
    CARPET,
    WOOL,
    CAMPFIRE,
    /** Leaves: variant 0 oak, 1 birch, 2 azalea, 3 flowering azalea (persistent). */
    LEAVES,
    /** Flowers: variant 0 poppy, 1 dandelion, 2 cornflower, 3 allium. */
    FLOWER,
    /** Small plants: variant 0 short grass, 1 fern, 2 bush, 3 rose bush lower half. */
    PLANT,
    /** Trunks: variant 0 oak, 1 birch, 2 spruce, 3 dark oak; direction = axis. */
    TRUNK,
    BREWING,
    STONECUTTER,
    QUARTZ_PILLAR,
    SMOOTH_QUARTZ,
    /** Waxed copper block; variant 0 new, 1 exposed, 2 weathered, 3 oxidized. */
    COPPER,
    /** Waxed cut copper; variant = weathering. */
    CUT_COPPER,
    /** Waxed copper bars, new: the brass rails. */
    COPPER_BARS,
    LIGHTNING_ROD,
    GOLD,
    IRON_BARS,
    MAGMA,
    LAVA,
    WATER,
    /** Concrete: colour = variant * 4 + direction (16 dye colours). */
    MOSAIC,
    /** Dirt path of trails and fields. */
    PATH,
    FARMLAND,
    /** Crops: variant 0 wheat, 1 carrots, 2 potatoes, 3 beetroots; direction = stage of growth. */
    CROP,
    /** Wall banner (direction = facing); its colours come from the place it hangs in. */
    BANNER,
    /** Standing banner of one colour (variant * 4 + direction), the laundry of the South. */
    CLOTH,
    /** Standing sign; rotation and text come from the plan's extras. */
    SIGN,
    /** Hanging sign under a beam (text from the plan's extras). */
    HANGING_SIGN,
    SEA_LANTERN,
    BRICKS,
    BRICK_WALL,
    MOSSY_COBBLE,
    /** Stone brick slab in the upper half (eaves, lintels). */
    SLAB_TOP,
    CAKE,
    CANDLE,
    IRON_BLOCK,
    /** Flowering azalea leaves under a window: a flower box. */
    FLOWER_BOX,
    /** Vines on a wall (direction = the side the wall is on). */
    VINE,
    MOSS,
    MOSS_CARPET,
    /** Ground of the South and the farms: variant 0 coarse dirt, 1 packed mud, 2 gravel, 3 mud. */
    SOIL,
    SAND,
    SMOOTH_STONE,
    /** The walls of the South: variant 0 deepslate bricks (some cracked), 1 cobbled deepslate, 2 polished blackstone bricks, 3 tuff bricks. */
    DARK_WALL,
    /** Cobbled deepslate wall: battlements. */
    DARK_PARAPET,
    /** String of the laundry lines. */
    STRING,
    GLOWSTONE,
    /** End rod (direction ignored, upright): a spire. */
    END_ROD,
    /** Hay-coloured target of the guild: a whistle sign; variant ignored. */
    TARGET,
    SPRUCE_TOP_SLAB,
    HONEY;

    private static final OrthPart[] VALUES = values();

    public int code(int variant, int direction) {
        return ordinal() << 4 | (variant & 3) << 2 | (direction & 3);
    }

    public int code() {
        return code(0, 0);
    }

    public static OrthPart of(int code) {
        return VALUES[code >> 4];
    }

    public static int variant(int code) {
        return code >> 2 & 3;
    }

    public static int direction(int code) {
        return code & 3;
    }

    /** Whether the part is a full solid block (fences, parapets and panes connect to it). */
    public boolean full() {
        return switch (this) {
            case STONE, DIRT, GRASS, PAVING, COBBLE, WALL, CHISELED, POLISHED, SOCLE, PLASTER, TIMBER, PLANKS, PLANKS_B, FLOOR, DECK,
                    ROOF_A_FULL, ROOF_B_FULL, GLASS, CRAFTING, FURNACE, SMOKER, BLAST_FURNACE, BOOKSHELF, CARTOGRAPHY, LOOM, BARREL,
                    HAY, WOOL, LEAVES, SMITHING, QUARTZ_PILLAR, SMOOTH_QUARTZ, COPPER, CUT_COPPER, GOLD, MAGMA, MOSAIC, PATH, FARMLAND,
                    SEA_LANTERN, BRICKS, MOSSY_COBBLE, IRON_BLOCK, TRUNK, FLOWER_BOX, MOSS, SOIL, SAND, SMOOTH_STONE, DARK_WALL,
                    GLOWSTONE, TARGET, HONEY -> true;
            default -> false;
        };
    }

    /** Whether a person can stand in this block (open air or something walked through). */
    public boolean passable() {
        return switch (this) {
            case NONE, AIR, CARPET, DOOR_LOWER, DOOR_UPPER, HANGING_LANTERN, CHAIN, FLOWER, PLANT, LADDER, CROP, BANNER, CLOTH, SIGN,
                    HANGING_SIGN, WATER, SHUTTER, VINE, MOSS_CARPET, STRING -> true;
            default -> false;
        };
    }

    /** Whether a person standing on this block is held (the top of a floor, a stair, a slab). */
    public boolean floor() {
        return full() || this == SLAB || this == STAIR || this == STAIR_TOP || this == ROOF_A_STAIR || this == ROOF_B_STAIR
                || this == ROOF_A_SLAB || this == ROOF_B_SLAB || this == WOOD_STAIR || this == WOOD_SLAB || this == WOOD_SLAB_TOP
                || this == SLAB_TOP || this == SPRUCE_TOP_SLAB || this == TIN || this == ROOF_A_STAIR_TOP || this == ROOF_B_STAIR_TOP;
    }
}
