package fr.abysse.layer;

/**
 * PURE JAVA. The places of the Great Fault (layer 3, d 2,600–7,000) that have their own sounds, on top of the loop and
 * additions of its biome bands ({@link LayerAmbiance}). The client does not know the cave network (it is planned on the
 * server), so a place is told from what the listener can feel around them: how far the rock lets them see in eight
 * directions, whether the void opens in one of them, and whether they stand on the hay of a Neritantan cavity. The
 * client plays one sound of the place now and then around the player (vanilla sounds pitched and mixed in
 * {@code sounds.json}).
 */
public final class FaultSounds {
    public static final int TOP = 2600;
    public static final int BOTTOM = 7000;
    /** Below this depth the tunnels sound deeper (rumbles, slower drips). */
    public static final int DEEP = 5000;
    /** A ray this long means the void (a window, a crevasse open on the face, the ledge outside). */
    public static final double OPEN = 40.0;
    /** Mean reach of the rays that makes a hall (the tunnels are 1–3 wide, the halls 25–60). */
    public static final double HALL = 9.0;

    public enum Place {
        /** The narrow caves: drips, pebbles trickling down, the rock creaking, far rumbles when deep. */
        TUNNEL("tunnel", 7.0, "abysse:ambient.fault.tunnel", "abysse:ambient.fault.tunnel_deep"),
        /** A hall: echoing drips, a draught, stones falling far off. */
        HALL("hall", 8.0, "abysse:ambient.fault.hall", "abysse:ambient.fault.hall"),
        /** Near the face (a window, the outside): the wind of the void, wings far out, debris falling. */
        EDGE("edge", 6.0, "abysse:ambient.fault.edge", "abysse:ambient.fault.edge"),
        /** A Neritantan cavity (hay underfoot): squeaks and scurrying in the holes. */
        CAVITY("cavity", 5.0, "abysse:ambient.fault.cavity", "abysse:ambient.fault.cavity"),
        NONE("none", 0.0, null, null);

        public final String id;
        /** Mean seconds between two sounds. */
        public final double interval;
        private final String upper;
        private final String deep;

        Place(String id, double interval, String upper, String deep) {
            this.id = id;
            this.interval = interval;
            this.upper = upper;
            this.deep = deep;
        }

        /** Sound event to play at depth {@code d}. */
        public String sound(double d) {
            return d >= DEEP ? deep : upper;
        }
    }

    private FaultSounds() {
    }

    /**
     * The place of a listener at depth {@code d}, given the free length of rays cast from their eyes (any number of
     * horizontal directions, each capped at the caster's reach) and whether they stand on hay.
     */
    public static Place at(double d, double[] rays, boolean onHay) {
        if (d < TOP || d >= BOTTOM || rays.length == 0) {
            return Place.NONE;
        }
        if (onHay) {
            return Place.CAVITY;
        }
        double sum = 0;
        double longest = 0;
        for (double ray : rays) {
            sum += ray;
            longest = Math.max(longest, ray);
        }
        if (longest >= OPEN) {
            return Place.EDGE;
        }
        return sum / rays.length >= HALL ? Place.HALL : Place.TUNNEL;
    }
}
