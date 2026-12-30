package fr.abysse.layer;

/**
 * PURE JAVA. The places of layer 2 that have their own sounds, on top of the loop and additions of the biome bands
 * ({@link LayerAmbiance}): the bands only know the depth, these places also need the distance to the axis of the
 * Abyss. The client plays one sound of the place now and then around the player (vanilla sounds pitched and mixed in
 * {@code sounds.json}).
 */
public final class ForestSounds {
    /** Radius of the neck of layer 2 ({@code FunnelTerrain.HOLE}, at the default size of the hole). */
    static final double HOLE = 160.0;
    /** Rows of the neck: from the rim down through the rock to the ceiling of the inverted forest. */
    static final int NECK_TOP = 1950;
    static final int CEILING = 2100;
    /** The Seekers' Camp, on the axis ({@code SeekersCamp.CENTRE}, radius about 20). */
    static final int CAMP = 2450;
    static final double CAMP_REACH = 32.0;

    public enum Place {
        /** Open plateaus: birds by day, frogs and insects at night. */
        PLATEAUS("plateaus", 9.0, "abysse:ambient.plateaus.day", "abysse:ambient.plateaus.night"),
        /** Rim of the hole: gusts rising from the neck. */
        RIM("rim", 7.0, "abysse:ambient.rim", "abysse:ambient.rim"),
        /** Down the neck in the rock: drips, distant rumbles, the creak of the ladders. */
        NECK("neck", 6.0, "abysse:ambient.neck", "abysse:ambient.neck"),
        /** Inverted forest: creaking trunks, swaying chains, rustling roots; at night firefly bushes. */
        CANOPY("canopy", 8.0, "abysse:ambient.canopy.day", "abysse:ambient.canopy.night"),
        /** The camp: fires, voices, pages, the bubbling lift. */
        CAMP("camp", 5.0, "abysse:ambient.camp", "abysse:ambient.camp"),
        NONE("none", 0.0, null, null);

        public final String id;
        /** Mean seconds between two sounds. */
        public final double interval;
        private final String day;
        private final String night;

        Place(String id, double interval, String day, String night) {
            this.id = id;
            this.interval = interval;
            this.day = day;
            this.night = night;
        }

        /** Sound event to play; {@code darkness} = sky darkening 0 (noon) … 11 (night). */
        public String sound(int darkness) {
            return darkness >= 6 ? night : day;
        }
    }

    private ForestSounds() {
    }

    /** The place of a listener at depth {@code d}, {@code r} blocks from the axis of the Abyss. */
    public static Place at(double d, double r) {
        if (d < 1350 || d >= 2600) {
            return Place.NONE;
        }
        if (Math.abs(d - CAMP) <= CAMP_REACH && r <= CAMP_REACH) {
            return Place.CAMP;
        }
        if (d >= CEILING) {
            return Place.CANOPY;
        }
        if (d >= 1990 || d >= NECK_TOP && r < HOLE + 4) {
            return Place.NECK;
        }
        return r < HOLE + 60 && d >= 1800 ? Place.RIM : Place.PLATEAUS;
    }
}
