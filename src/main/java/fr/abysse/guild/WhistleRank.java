package fr.abysse.guild;

import fr.abysse.depth.AbyssLayer;

/**
 * The ranks of the divers of Orth, each marked by a whistle. A whistle never stops anyone from going
 * down: it is the limit the guild allows (and below which no one will come looking), and it opens
 * the shops and the errands of the town.
 */
public enum WhistleRank {
    /** Not registered at the guild. */
    NONE("none", Integer.MAX_VALUE),
    /** Given at registration; allowed down to 550 m. */
    RED("red", 550),
    /** Five relics brought back to the guild; allowed through layer 2. */
    BLUE("blue", AbyssLayer.FOREST_OF_TEMPTATION.bottomDepth()),
    /** The great creature of layer 2 defeated; allowed through layer 4. */
    MOON("moon", AbyssLayer.GOBLET_OF_GIANTS.bottomDepth()),
    /** The great creature of layer 4 defeated; allowed through layer 5. */
    BLACK("black", AbyssLayer.SEA_OF_CORPSES.bottomDepth()),
    /** The guardian of layer 5 defeated; no limit, and the elevator of the Ido Front answers. */
    WHITE("white", Integer.MAX_VALUE);

    private final String id;
    private final int limit;

    WhistleRank(String id, int limit) {
        this.id = id;
        this.limit = limit;
    }

    public String id() {
        return id;
    }

    /** Deepest depth the guild allows (metres); {@link Integer#MAX_VALUE} when there is none. */
    public int limit() {
        return limit;
    }

    public boolean atLeast(WhistleRank other) {
        return ordinal() >= other.ordinal();
    }

    /** The rank above, or this one if it is the highest. */
    public WhistleRank next() {
        return this == WHITE ? WHITE : values()[ordinal() + 1];
    }

    public static WhistleRank byOrdinal(int ordinal) {
        WhistleRank[] all = values();
        return all[Math.max(0, Math.min(all.length - 1, ordinal))];
    }
}
