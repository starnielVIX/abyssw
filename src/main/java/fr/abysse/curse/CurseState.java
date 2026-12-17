package fr.abysse.curse;

/**
 * The curse of one player, in pure Java (unit-tested).
 *
 * <p>The reference is the deepest point reached; the ascent is how far above it the player
 * stands. Going back down lowers the ascent, and so does waiting at a constant height in the first
 * five layers (never below). A trigger does not reset it: climbing on keeps adding to it. Cursed
 * hearts are taken as the ascent grows past what was already paid for; they come back one at a
 * time with time (see {@link CurseRules#restTicks}), and a heart given back is not taken again
 * unless the player climbs higher.
 */
public final class CurseState {
    /** Climbing less than this in a tick still counts as standing still (bobbing, steps). */
    static final double STILL = 0.05;
    /** A rise larger than this in one tick is a teleport. */
    static final double TELEPORT = 16.0;

    public enum Result {
        /** Nothing new. */
        NONE,
        /** More hearts were cursed this tick (see {@link #cursedHalves()}). */
        HEARTS,
        /** The ascent reached a fatal step: death, or in layer 6 death or a Narehate. */
        FATAL,
        /** A cursed heart came back after a rest. */
        RECOVERED
    }

    private double reference = Double.NaN;
    private double lastDepth = Double.NaN;
    private int cursedHalves;
    private int beforeTrigger;
    private int rest;
    private boolean narehate;
    private int lastLayer = 1;
    /** Half-hearts the current ascent has already been charged ({@code -1}: not known yet). */
    private int paid = -1;
    /** Ticks since the last climb (rise of {@link CurseRules#CLIMB} above the lowest ascent since). */
    private int sinceClimb = Integer.MAX_VALUE / 2;
    /** Lowest ascent since the last climb. */
    private double low = Double.NaN;

    public CurseState() {
    }

    public CurseState(double reference, int cursedHalves, boolean narehate) {
        this.reference = reference;
        this.cursedHalves = cursedHalves;
        this.narehate = narehate;
    }

    /**
     * One server tick of a player inside the Abyss.
     *
     * @param depth     global depth of the player
     * @param weakField inside a weak-field zone: the ascent cannot grow there
     * @param inCamp    inside a camp: rest brings cursed hearts back
     * @param threshold ascent of the first step of the curse (10 m by default)
     */
    public Result tick(double depth, boolean weakField, boolean inCamp, double threshold) {
        // A jump up (teleport, portal) is paid at the curse of the place it started from.
        boolean jump = !Double.isNaN(lastDepth) && lastDepth - depth > TELEPORT;
        int layer = CurseRules.curseLayer(jump ? lastDepth : depth);
        lastLayer = layer;
        if (Double.isNaN(reference) || depth > reference) {
            reference = depth;
        }
        boolean climbing = !Double.isNaN(lastDepth) && depth < lastDepth - STILL;
        if (weakField && !Double.isNaN(lastDepth) && climbing) {
            // The field holds the curse back: the reference follows the player up.
            reference -= lastDepth - depth;
        }
        if (!climbing) {
            reference = Math.max(depth, reference - CurseRules.decay(layer) / 1200.0);
        }
        lastDepth = depth;
        double ascent = reference - depth;
        if (Double.isNaN(low) || ascent < low) {
            low = ascent;
        }
        if (ascent > low + CurseRules.CLIMB) {
            sinceClimb = 0;
            low = ascent;
        } else if (sinceClimb < Integer.MAX_VALUE / 2) {
            sinceClimb++;
        }

        Result result = Result.NONE;
        if (!(narehate && layer == 6) && !weakField) {
            double hearts = CurseRules.hearts(layer, ascent, threshold);
            if (hearts == CurseRules.FATAL) {
                beforeTrigger = cursedHalves;
                return Result.FATAL;
            }
            int halves = (int) Math.floor(hearts * 2.0 + 1e-9);
            if (paid < 0) {
                paid = halves;
            }
            if (halves > paid) {
                beforeTrigger = cursedHalves;
                cursedHalves = Math.min((int) Math.round(CurseRules.MAX_HEARTS * 2.0), cursedHalves + halves - paid);
                paid = halves;
                rest = 0;
                result = Result.HEARTS;
            } else {
                // Going down or waiting lowers what the next climb must pay for again.
                paid = halves;
            }
        }
        int restTicks = CurseRules.restTicks(CurseRules.curseLayer(depth), inCamp);
        if (cursedHalves > 0 && result == Result.NONE && restTicks > 0) {
            rest++;
            if (rest >= restTicks) {
                rest = 0;
                cursedHalves = Math.max(0, cursedHalves - 2);
                return Result.RECOVERED;
            }
        } else if (restTicks == 0) {
            rest = 0;
        }
        return result;
    }

    /** Ticks since the last climb (large when there was none). */
    public int sinceClimb() {
        return sinceClimb;
    }

    /** Strength left to the visual symptoms (see {@link CurseRules#fade}). */
    public double fade() {
        return CurseRules.fade(sinceClimb);
    }

    /** Layer whose curse applied at the last tick (for a jump: where it started). */
    public int lastLayer() {
        return lastLayer;
    }

    /** Height above the reference, in metres. */
    public double ascent() {
        return Double.isNaN(reference) || Double.isNaN(lastDepth) ? 0.0 : Math.max(0.0, reference - lastDepth);
    }

    /** Deepest point of reference ({@code NaN} until the first tick in the Abyss). */
    public double reference() {
        return reference;
    }

    /** Cursed half-hearts (0 to 20) out of a bar of 10 hearts. */
    public int cursedHalves() {
        return cursedHalves;
    }

    public boolean narehate() {
        return narehate;
    }

    public void setNarehate(boolean narehate) {
        this.narehate = narehate;
    }

    /**
     * The last trigger is cancelled (a Curse-Warding Box broke instead): the hearts it took come
     * back and the reference moves up to the player, so that ascent costs nothing.
     */
    public void ward() {
        cursedHalves = beforeTrigger;
        reference = lastDepth;
        paid = 0;
        low = 0.0;
    }

    /** The reference moves to the player (operator teleport, respawn, back at the surface). */
    public void settle(double depth) {
        reference = depth;
        lastDepth = depth;
        paid = -1;
        low = Double.NaN;
    }

    /** Forgets the reference: the next tick starts a new one where the player is (respawn, operator teleport). */
    public void forgetReference() {
        reference = Double.NaN;
        lastDepth = Double.NaN;
        paid = -1;
        low = Double.NaN;
        sinceClimb = Integer.MAX_VALUE / 2;
    }

    /** Forgets the position (the player left the Abyss); the reference is kept. */
    public void forgetPosition() {
        lastDepth = Double.NaN;
    }

    /** Clears everything ({@code /abysse cure}). */
    public void cure() {
        reference = Double.NaN;
        lastDepth = Double.NaN;
        cursedHalves = 0;
        beforeTrigger = 0;
        rest = 0;
        narehate = false;
        paid = -1;
        low = Double.NaN;
        sinceClimb = Integer.MAX_VALUE / 2;
    }

    /** Ticks rested towards the next heart. */
    public int rest() {
        return rest;
    }
}
