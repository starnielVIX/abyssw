package fr.abysse.worldgen.shape;

/**
 * What the dressing of a route puts at one block, on top of its bare structure: path blocks and
 * broken fences on the cliffs, tracks, lying trunks, vines and roots in the jungle, rotten planks
 * on the bridges, explorers' traces in the Great Fault, springy, fragile and hot-water caps in the
 * Goblet of Giants, signs at the camps, explorers' caches in the small caves.
 *
 * <p>Each kind names the {@link Target} it may replace: the writer only applies it where the
 * route really put that kind of block, so a dressing never cuts another piece.
 */
public enum RouteDress {
    NONE(Target.NONE),
    /** Trodden path on the cliffs. */
    DIRT_PATH(Target.FLOOR),
    COARSE_DIRT(Target.FLOOR),
    ROOTED_DIRT(Target.FLOOR),
    /** Mark chiselled in a wall of a labyrinth by the explorers. */
    MARK(Target.FLOOR),
    /** Plank of a bridge that gives way a moment after being stepped on. */
    ROTTEN_PLANKS(Target.PLANKS),
    BOUNCY_CAP(Target.CAP),
    FRAGILE_CAP(Target.CAP),
    /** Hot water sunk into the top of a cap. */
    HOT_WATER(Target.CAP),
    /** Bottom of the hot-water basin (under the cap if it is a single row thick). */
    CUP_FLOOR(Target.UNDER),
    /** Steam vent in the middle of the bottom of the basin. */
    STEAM_VENT(Target.UNDER),
    /** Vines to climb down in the jungle, instead of a ladder. */
    VINE(Target.LADDER),
    /** Post of a broken fence on the void side of a ledge. */
    FENCE(Target.AIR),
    /** Lantern standing on a fence post. */
    LANTERN(Target.AIR),
    /** Lying trunk along the wall side of a jungle ledge (east-west or north-south). */
    LOG_X(Target.AIR),
    LOG_Z(Target.AIR),
    BURNT_TORCH(Target.AIR),
    SKULL(Target.AIR),
    /** Wall sign at a camp, facing the void. */
    SIGN(Target.AIR),
    /** Sign of the Seekers' Camp. */
    SEEKERS_SIGN(Target.AIR),
    /** Chest an explorer left against the back wall of a small cave (one cave in three). */
    CACHE(Target.AIR),
    /** Stake (fence post) a fixed rope of layer 1 is tied to. */
    STAKE(Target.AIR),
    /** Standing sign: the limit of the red whistle (550 m) on the main routes of layer 1. */
    LIMIT_SIGN(Target.AIR),
    /** Standing way sign of layer 1: start of a main route, mouth of a gallery to another route. */
    WAY_SIGN(Target.AIR),
    /** Roots hanging under the floor of a route. */
    HANGING_ROOTS(Target.OPEN);

    /** What a dressing may replace. */
    public enum Target {
        NONE,
        /** A rock floor or wall of the route. */
        FLOOR,
        /** A wooden floor of the route. */
        PLANKS,
        /** The top of a mushroom cap. */
        CAP,
        /** A cap or stem block, or open air (never rock). */
        UNDER,
        /** A ladder. */
        LADDER,
        /** Carved air of the route. */
        AIR,
        /** Open air outside the route, just under one of its floors. */
        OPEN
    }

    /** Zones of the dressing (same depths as the layer ambiance). */
    static final int CLIFFS = 1;
    static final int JUNGLE = 2;
    static final int INVERTED_FOREST = 3;
    static final int GREAT_FAULT = 4;
    static final int GOBLET = 5;

    private final Target target;

    RouteDress(Target target) {
        this.target = target;
    }

    public Target target() {
        return target;
    }

    /** Dressing zone of a depth, 0 below layer 4. */
    static int zone(int d) {
        if (d < 1350) {
            return CLIFFS;
        } else if (d < 2100) {
            return JUNGLE;
        } else if (d < 2600) {
            return INVERTED_FOREST;
        } else if (d < 7000) {
            return GREAT_FAULT;
        } else if (d < 12000) {
            return GOBLET;
        }
        return 0;
    }

    /** Hash of one block, salted. */
    static long block(long salt, int x, int d, int z) {
        return AbyssNoise.mix(salt ^ (x * 0x632BE59BD9B4E019L) ^ (z * 0x85157AF5L) ^ ((long) d << 40));
    }
}
