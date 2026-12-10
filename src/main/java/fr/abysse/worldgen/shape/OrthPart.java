package fr.abysse.worldgen.shape;

/**
 * What the town of Orth ({@link OrthTown}) puts at one block. A block of the plan is a code
 * {@code part << 4 | variant << 2 | direction}: the variant picks a colour, a palette or an axis,
 * the direction (0 north, 1 east, 2 south, 3 west) orients stairs, doors, beds and furniture.
 * Code 0 ({@link #NONE}) leaves the block to the terrain.
 */
public enum OrthPart {
    NONE,
    AIR,
    /** Stone filling the foundations. */
    STONE,
    DIRT,
    GRASS,
    /** Paving of streets and squares (stone bricks, some mossy or cracked). */
    PAVING,
    COBBLE,
    /** Retaining walls, stone buildings. */
    WALL,
    CHISELED,
    POLISHED,
    /** Bottom stone brick slab (half steps of the avenue). */
    SLAB,
    /** Stone brick stairs, named after their high side. */
    STAIR,
    /** Stone brick wall along drops (connects to its neighbours). */
    PARAPET,
    /** Plastered walls; variant 0 white, 1 ochre, 2 pale, 3 blue-grey. */
    PLASTER,
    /** Spruce log; variant 0 upright, 1 along x, 2 along z. */
    LOG,
    PLANKS,
    /** Oak floorboards. */
    FLOOR,
    /** Dark oak deck of the platform and the pier. */
    DECK,
    /** Roof palettes: variant 0 brick, 1 slate, 2 spruce, 3 dark oak. */
    ROOF_STAIR,
    ROOF_SLAB,
    ROOF_FULL,
    WINDOW,
    GLASS,
    DOOR_LOWER,
    DOOR_UPPER,
    FENCE,
    LADDER,
    /** Spruce stairs used as seats. */
    SEAT,
    /** Top spruce slab used as a table top or a counter. */
    TABLE,
    LANTERN,
    HANGING_LANTERN,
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
    FLOWER_POT,
    /** Colours: variant 0 white, 1 red, 2 blue, 3 yellow. */
    CARPET,
    WOOL,
    CAMPFIRE,
    /** Leaves of a bush or a hedge. */
    LEAVES,
    /** Flowers: variant 0 poppy, 1 dandelion, 2 cornflower, 3 allium. */
    FLOWER,
    BREWING,
    STONECUTTER;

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
            case STONE, DIRT, GRASS, PAVING, COBBLE, WALL, CHISELED, POLISHED, PLASTER, LOG, PLANKS, FLOOR, DECK, ROOF_FULL, GLASS,
                    CRAFTING, FURNACE, SMOKER, BLAST_FURNACE, BOOKSHELF, CARTOGRAPHY, LOOM, BARREL, HAY, WOOL, LEAVES, SMITHING -> true;
            default -> false;
        };
    }

    /** Whether a person can stand in this block (open air or something walked through). */
    public boolean passable() {
        return switch (this) {
            case NONE, AIR, CARPET, DOOR_LOWER, DOOR_UPPER, HANGING_LANTERN, CHAIN, FLOWER, LADDER -> true;
            default -> false;
        };
    }
}
