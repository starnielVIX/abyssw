package fr.abysse.depth;

/**
 * The seven layers of the Abyss, by global depth (metres). Pure data, unit-tested.
 * Names follow the lore; each has a translation key {@code abysse.layer.<n>}.
 */
public enum AbyssLayer {
    EDGE(1, 0, 1350),
    FOREST_OF_TEMPTATION(2, 1350, 2600),
    GREAT_FAULT(3, 2600, 7000),
    GOBLET_OF_GIANTS(4, 7000, 12000),
    SEA_OF_CORPSES(5, 12000, 13000),
    CAPITAL_OF_THE_UNRETURNED(6, 13000, 15500),
    FINAL_MAELSTROM(7, 15500, AbyssDepth.MAX_DEPTH);

    private final int number;
    private final int topDepth;
    private final int bottomDepth;

    AbyssLayer(int number, int topDepth, int bottomDepth) {
        this.number = number;
        this.topDepth = topDepth;
        this.bottomDepth = bottomDepth;
    }

    /** 1 to 7. */
    public int number() {
        return number;
    }

    /** Depth where the layer starts (inclusive). */
    public int topDepth() {
        return topDepth;
    }

    /** Depth where the next layer starts (exclusive), or the bottom of the Abyss. */
    public int bottomDepth() {
        return bottomDepth;
    }

    public String translationKey() {
        return "abysse.layer." + number;
    }

    /**
     * Layer containing depth {@code d}. Above the surface this is the first layer, below the
     * bottom the last one.
     */
    public static AbyssLayer at(double d) {
        for (AbyssLayer layer : values()) {
            if (d < layer.bottomDepth) {
                return layer;
            }
        }
        return FINAL_MAELSTROM;
    }
}
