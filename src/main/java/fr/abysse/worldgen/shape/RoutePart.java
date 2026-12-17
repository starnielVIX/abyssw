package fr.abysse.worldgen.shape;

/**
 * What a route forces at one block. When several route pieces claim the same block, the part
 * with the highest {@link #priority} wins: ladders over everything, openings (doors, shafts) over
 * the solid parts they cut through, solid structure over carved air, carved air over floors.
 */
public enum RoutePart {
    NONE(0),
    /** Air that clears terrain only: never cuts another route piece (headroom over caps and platforms). */
    CLEAR(1),
    /** Rock walking surface, corbel under a ledge, walls of a labyrinth. */
    FLOOR(2),
    /** Wooden walking surface (walkways, bridges, platforms). */
    PLANKS(2),
    /** Top of a giant mushroom. */
    CAP(2),
    /** Carved air: headroom of a path, tunnels, rooms. */
    AIR(3),
    /** Light of a camp. */
    LANTERN(4),
    /** Workbench of a camp. */
    WORKBENCH(4),
    /** Stem of a giant mushroom (solid, also the walls of a hollow stem). */
    STEM(5),
    /** Trunk of a tree of the inverted forest. */
    TRUNK(5),
    /** Rock block that holds a ladder. */
    SUPPORT(5),
    /** Air that cuts through solid structure: doors and shafts. */
    OPENING(6),
    /** Ladder attached to the block on its south (the ladder faces north). */
    LADDER_NORTH(7),
    LADDER_SOUTH(7),
    LADDER_WEST(7),
    LADDER_EAST(7),
    /** Fixed rope of layer 1 (climbable, hangs in the air). */
    ROPE(7),
    /** Old frayed fixed rope (same use). */
    WORN_ROPE(7);

    private final int priority;

    RoutePart(int priority) {
        this.priority = priority;
    }

    public int priority() {
        return priority;
    }

    public boolean isLadder() {
        return priority == 7 && !isRope();
    }

    public boolean isRope() {
        return this == ROPE || this == WORN_ROPE;
    }

    public boolean isAir() {
        return this == AIR || this == OPENING || this == CLEAR;
    }

    /**
     * Ladder whose support is one block away in direction ({@code dx}, {@code dz}) (a unit axis
     * vector): a ladder faces away from its support.
     */
    static RoutePart ladderFacingAwayFrom(int dx, int dz) {
        if (dx > 0) {
            return LADDER_WEST;
        } else if (dx < 0) {
            return LADDER_EAST;
        } else if (dz > 0) {
            return LADDER_NORTH;
        }
        return LADDER_SOUTH;
    }
}
