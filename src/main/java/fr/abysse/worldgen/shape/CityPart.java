package fr.abysse.worldgen.shape;

/** What the ruined city of layer 6 ({@link AbyssCity}) puts at one block. */
public enum CityPart {
    /** Open air of the city. */
    AIR,
    /** Rock of the terraces (natural stone of the layer). */
    ROCK,
    /** Surface of a street. */
    PAVING,
    /** Ground of a lot, floor of a plaza. */
    FLOOR,
    WALL,
    WALL_CRACKED,
    /** Corners, columns, podiums, pillars of stairs. */
    TRIM,
    ROOF,
    /** Wooden floors and canopies. */
    WOOD,
    /** Wooden posts of the market stalls. */
    POST,
    /** Steps, named after their high side. */
    STAIR_NORTH,
    STAIR_SOUTH,
    STAIR_WEST,
    STAIR_EAST,
    /** Fallen stones. */
    RUBBLE,
    /** Heaped stones climbing towards their high side. */
    RUBBLE_NORTH,
    RUBBLE_SOUTH,
    RUBBLE_WEST,
    RUBBLE_EAST,
    /** Ladders, named after the direction they face (away from their support). */
    LADDER_NORTH,
    LADDER_SOUTH,
    LADDER_WEST,
    LADDER_EAST,
    /** Crystal eating the ruins. */
    CRYSTAL_BLOCK,
    /** Crystal cluster growing upwards. */
    CRYSTAL,
    /** Glowing heart at the foot of a crystal spike. */
    CRYSTAL_LIGHT,
    /** Glowing lichen under the terrace above. */
    GLOW_LICHEN,
    CHAIN,
    /** Lantern hanging from a chain. */
    HANGING_LANTERN,
    /** Lantern standing in a camp. */
    LANTERN,
    WORKBENCH,
    /** Chest of relics (its loot table is written with the chunk). */
    CHEST,
    BONES,
    SKULL,
    /** Still water of fountains and wells. */
    WATER;

    /** Whether a player can stand in this block (air and ladders). */
    public boolean passable() {
        return this == AIR || this == GLOW_LICHEN || ordinal() >= LADDER_NORTH.ordinal() && ordinal() <= LADDER_EAST.ordinal();
    }

    public boolean ladder() {
        return ordinal() >= LADDER_NORTH.ordinal() && ordinal() <= LADDER_EAST.ordinal();
    }

    /** Step whose high side is the direction {dx, dz}. */
    static CityPart stair(int dx, int dz) {
        return dx > 0 ? STAIR_EAST : dx < 0 ? STAIR_WEST : dz > 0 ? STAIR_SOUTH : STAIR_NORTH;
    }

    static CityPart rubble(int dx, int dz) {
        return dx > 0 ? RUBBLE_EAST : dx < 0 ? RUBBLE_WEST : dz > 0 ? RUBBLE_SOUTH : RUBBLE_NORTH;
    }

    /** Ladder facing the direction {dx, dz} (its support is on the other side). */
    static CityPart ladder(int dx, int dz) {
        return dx > 0 ? LADDER_EAST : dx < 0 ? LADDER_WEST : dz > 0 ? LADDER_SOUTH : LADDER_NORTH;
    }
}
