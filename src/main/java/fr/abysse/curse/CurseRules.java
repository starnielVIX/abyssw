package fr.abysse.curse;

import fr.abysse.depth.AbyssLayer;

/**
 * The tables of the curse of the Abyss, in pure Java (unit-tested).
 *
 * <p>The ascent is how far a player is above the deepest point of reference. Each layer turns it
 * into cursed hearts (out of 10, black and unusable) through four steps, by default at 10, 25, 50
 * and 100 m; between two steps the loss grows metre by metre. Within {@link #LAYER_MARGIN} m above
 * the top of a layer, the curse of that deeper layer still applies.
 */
public final class CurseRules {
    /** Ascent of the four steps for a threshold of 10 m (they scale with the configured threshold). */
    public static final double[] STEPS = {10.0, 25.0, 50.0, 100.0};
    /** Marks a step that kills (or, in layer 6, turns into a Narehate). */
    public static final double FATAL = Double.POSITIVE_INFINITY;
    /** Cursed hearts at each step, layers 1 to 7. */
    private static final double[][] HEARTS = {
            {0, 0, 0, 0},
            {0, 0, 0, 0},
            {0, 0, 0, 0},
            {0, 0, 1, 3},
            {0, 0, 2, 5},
            {3, 5, FATAL, FATAL},
            {4, 7, FATAL, FATAL},
    };
    /** Decay of the ascent at constant height, metres per minute, layers 1 to 7. */
    private static final double[] DECAY = {20, 10, 6, 3, 1, 0, 0};
    /**
     * Minutes to recover one cursed heart, layers 1 to 7: anywhere in layers 1 to 5 (twice as fast in
     * a camp), only in a camp in layers 6 and 7.
     */
    private static final int[] REST_MINUTES = {2, 2, 2, 2, 5, 10, 10};
    /** Ticks after the last climb during which the visual symptoms keep their full strength. */
    public static final int FADE_START = 60 * 20;
    /** Ticks after the last climb when the visual symptoms are gone. */
    public static final int FADE_END = 180 * 20;
    /** Rise above the lowest ascent since the last climb that counts as a new climb (a jump does not). */
    public static final double CLIMB = 2.0;
    /** Metres above the top of a layer where its curse still applies. */
    public static final double LAYER_MARGIN = 100.0;
    /** Ascent (for a threshold of 10 m) where the warning starts. */
    public static final double WARNING = 5.0;
    /** The most hearts a curse that is not fatal can take, so a player is never left with none. */
    public static final double MAX_HEARTS = 9.5;

    private CurseRules() {
    }

    /** Layer (1 to 7) whose curse applies at depth {@code d}. */
    public static int curseLayer(double d) {
        return AbyssLayer.at(d + LAYER_MARGIN).number();
    }

    /**
     * Cursed hearts (0 to 10) for an ascent in a layer, or {@link #FATAL}.
     *
     * @param threshold ascent of the first step (10 by default); the other steps scale with it
     */
    public static double hearts(int layer, double ascent, double threshold) {
        double[] row = HEARTS[Math.max(1, Math.min(7, layer)) - 1];
        double scale = threshold / STEPS[0];
        if (ascent < STEPS[0] * scale) {
            return 0.0;
        }
        for (int i = 0; i < STEPS.length - 1; i++) {
            double from = STEPS[i] * scale;
            double to = STEPS[i + 1] * scale;
            if (ascent < to) {
                if (row[i] == FATAL) {
                    return FATAL;
                }
                double target = row[i + 1] == FATAL ? 10.0 : row[i + 1];
                double t = (ascent - from) / (to - from);
                return Math.min(MAX_HEARTS, row[i] + t * (target - row[i]));
            }
        }
        return row[STEPS.length - 1];
    }

    /**
     * How strong the symptoms are, 0 (below the first step) to 1 (last step): a quarter at each
     * step, growing metre by metre in between.
     */
    public static double severity(double ascent, double threshold) {
        double scale = threshold / STEPS[0];
        if (ascent < STEPS[0] * scale) {
            return 0.0;
        }
        for (int i = 0; i < STEPS.length - 1; i++) {
            double from = STEPS[i] * scale;
            double to = STEPS[i + 1] * scale;
            if (ascent < to) {
                return 0.25 * (i + 1) + 0.25 * (ascent - from) / (to - from);
            }
        }
        return 1.0;
    }

    /** Warning strength, 0 below the warning ascent, 1 at the first step. */
    public static double warning(double ascent, double threshold) {
        double scale = threshold / STEPS[0];
        double from = WARNING * scale;
        double to = STEPS[0] * scale;
        return Math.max(0.0, Math.min(1.0, (ascent - from) / (to - from)));
    }

    /** Metres per minute the ascent fades at constant height in a layer (0: never). */
    public static double decay(int layer) {
        return DECAY[Math.max(1, Math.min(7, layer)) - 1];
    }

    /**
     * Ticks to recover one cursed heart in a layer, or 0 if it cannot come back there: anywhere in
     * layers 1 to 5 (half the time in a camp), only in a camp in layers 6 and 7.
     */
    public static int restTicks(int layer, boolean inCamp) {
        int l = Math.max(1, Math.min(7, layer));
        int ticks = REST_MINUTES[l - 1] * 1200;
        if (l >= 6) {
            return inCamp ? ticks : 0;
        }
        return inCamp ? ticks / 2 : ticks;
    }

    /**
     * Whether the symptoms of a layer may kill at this ascent: never in layers 1 to 3 (no damage at
     * all), in layer 4 only past the last step (100 m by default), always from layer 5.
     */
    public static boolean canKill(int layer, double ascent, double threshold) {
        if (layer <= 3) {
            return false;
        }
        return layer >= 5 || ascent > STEPS[STEPS.length - 1] * threshold / STEPS[0];
    }

    /** Whether the symptoms of a layer ever hurt (bleeding, self-harm): from layer 4 on. */
    public static boolean hurts(int layer) {
        return layer >= 4;
    }

    /**
     * Strength left to the visual symptoms {@code ticks} after the last climb: whole for a minute,
     * then fading to nothing at three minutes.
     */
    public static double fade(int ticks) {
        if (ticks <= FADE_START) {
            return 1.0;
        }
        return Math.max(0.0, 1.0 - (ticks - FADE_START) / (double) (FADE_END - FADE_START));
    }

    /** Chance (0 to 1) that a fatal step of layer 6 makes a Narehate rather than killing. */
    public static final double NAREHATE_CHANCE = 0.75;
}
