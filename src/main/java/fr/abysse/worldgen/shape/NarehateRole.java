package fr.abysse.worldgen.shape;

/**
 * The dwellers of the living city of the Narehates, one per role. Each has its own model, a home
 * on the edge of the village (bed, chest, the two pieces of furniture of its trade) and a place
 * where it spends the day.
 */
public enum NarehateRole {
    /** The baker, at a stall of the market. */
    PELL("pell", Work.MARKET, CityPart.FURNACE, CityPart.SMOKER),
    /** The cartographer, at home among its maps. */
    ORRIN("orrin", Work.HOME, CityPart.CARTOGRAPHY, CityPart.LECTERN),
    /** The smith, at its forge at home. */
    DAGU("dagu", Work.HOME, CityPart.ANVIL, CityPart.BLAST_FURNACE),
    /** The tavern keeper. */
    SESK("sesk", Work.TAVERN, CityPart.BARREL, CityPart.BARREL),
    /** The gardener, in the garden. */
    MAUVE("mauve", Work.GARDEN, CityPart.COMPOSTER, CityPart.FLOWER_POT),
    /** A child, playing on the square. */
    TILDE("tilde", Work.SQUARE, CityPart.FLOWER_POT, CityPart.CANDLE),
    /** The elder who rings the bell of the square. */
    BRANN("brann", Work.SQUARE, CityPart.LECTERN, CityPart.CANDLE),
    /** The musician of the tavern. */
    QUILLO("quillo", Work.TAVERN, CityPart.NOTE_BLOCK, CityPart.JUKEBOX),
    /** The gatekeeper: watches the square and hunts thieves. */
    FERROW("ferrow", Work.SQUARE, CityPart.GRINDSTONE, CityPart.BARREL),
    /** The healer and weaver, at home. */
    NUSA("nusa", Work.HOME, CityPart.BREWING_STAND, CityPart.CAULDRON);

    /** Where a dweller spends the day. */
    public enum Work {
        HOME, MARKET, TAVERN, GARDEN, SQUARE
    }

    private final String id;
    private final Work work;
    private final CityPart furniture;
    private final CityPart furniture2;

    NarehateRole(String id, Work work, CityPart furniture, CityPart furniture2) {
        this.id = id;
        this.work = work;
        this.furniture = furniture;
        this.furniture2 = furniture2;
    }

    /** Name of the model, texture, animations and translation keys. */
    public String id() {
        return id;
    }

    public Work work() {
        return work;
    }

    CityPart furniture() {
        return furniture;
    }

    CityPart furniture2() {
        return furniture2;
    }

    public static NarehateRole byIndex(int index) {
        NarehateRole[] all = values();
        return all[Math.floorMod(index, all.length)];
    }
}
