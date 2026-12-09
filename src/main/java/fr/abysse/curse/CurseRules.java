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
            {0, 0, 1, 2},
            {0, 1, 2, 4},
            {1, 2, 4, 7},
            {2, 4, 6, 9},
            {3, 5, 8, FATAL},
            {4, 7, FATAL, FATAL},
    };
    /** Decay of the ascent at constant height, metres per minute, layers 1 to 7. */
    private static final double[] DECAY = {10, 5, 2, 1, 0, 0, 0};
    /** Minutes of rest in a camp to recover one cursed heart, layers 1 to 7. */
    private static final int[] REST_MINUTES = {2, 2, 2, 2, 5, 10, 10};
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

    /** Ticks of rest in a camp of a layer to recover one cursed heart. */
    public static int restTicks(int layer) {
        return REST_MINUTES[Math.max(1, Math.min(7, layer)) - 1] * 1200;
    }
}
