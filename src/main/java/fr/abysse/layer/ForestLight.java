package fr.abysse.layer;

/**
 * Light of the inverted forest by the time of day (pure, client side): green by day, violet and pink at dusk and dawn,
 * dark blue by night with a thicker mist, fireflies in the dark. Vanilla only tells how dark the sky is (sky darkening
 * 0 at noon → 11 at midnight), the same at dusk and at dawn: both get the violet-pink light, as the lore wants.
 * The forest takes the whole effect from {@link #TOP} to {@link #BOTTOM} and fades out over {@link #RAMP} blocks
 * around them, a function of the depth alone (identical on both sides of a seam).
 */
public final class ForestLight {
    public static final int TOP = 2100;
    public static final int BOTTOM = 2600;
    public static final int RAMP = 60;
    /** Fog colours: day, dusk and dawn, night. */
    public static final int DAY = 0x6f9e6a;
    public static final int DUSK = 0xb07aa8;
    public static final int NIGHT = 0x1a2446;
    /** Share of the vanilla fog colour replaced at full weight. */
    static final double STRENGTH = 0.85;
    /** Share of the fog distance lost at night (the mist). */
    static final double NIGHT_MIST = 0.45;

    private ForestLight() {
    }

    /** How much of the forest light applies at depth d: 1 inside the cavern, 0 away from it. */
    public static double weight(double d) {
        double in = Math.min(d - (TOP - RAMP), (BOTTOM + RAMP) - d) / RAMP;
        double t = Math.max(0.0, Math.min(1.0, in));
        return t * t * (3.0 - 2.0 * t);
    }

    /** 0 by day → 1 at midnight, from the vanilla sky darkening (0 → 11). */
    public static double night(int skyDarken) {
        return Math.max(0.0, Math.min(1.0, skyDarken / 11.0));
    }

    /** Fog colour of the forest for a darkness: day → dusk (0.5) → night. */
    public static int colour(double night) {
        if (night <= 0.5) {
            return lerp(DAY, DUSK, smooth(night / 0.5));
        }
        return lerp(DUSK, NIGHT, smooth((night - 0.5) / 0.5));
    }

    /** The vanilla fog colour (0xRRGGBB) blended with the forest light. */
    public static int blend(int vanilla, double d, int skyDarken) {
        return lerp(vanilla, colour(night(skyDarken)), weight(d) * STRENGTH);
    }

    /** Factor of the fog distance: shorter by night in the forest. */
    public static double fogFactor(double d, int skyDarken) {
        double n = night(skyDarken);
        return 1.0 - NIGHT_MIST * weight(d) * n * n;
    }

    /** Fireflies a client tick may show around the player (0 by day, up to 2 at night). */
    public static double fireflies(double d, int skyDarken) {
        return Math.max(0.0, night(skyDarken) - 0.35) / 0.65 * 2.0 * weight(d);
    }

    private static double smooth(double t) {
        t = Math.max(0.0, Math.min(1.0, t));
        return t * t * (3.0 - 2.0 * t);
    }

    static int lerp(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = (int) Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return r << 16 | g << 8 | bl;
    }
}
