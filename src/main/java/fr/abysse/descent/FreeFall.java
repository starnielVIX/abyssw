package fr.abysse.descent;

/**
 * Free fall of one player in the Abyss, in pure Java (unit-tested). Fed once per tick with the
 * player's depth and whether something holds the player (ground, liquid, ladder, mount...), it
 * says what the shaft does:
 * <ul>
 *   <li>up to {@link #SAFE_FALL} blocks the fall is vanilla;</li>
 *   <li>beyond it, gusts throw the player around and nothing softens the landing: water, slime,
 *       hay, cobwebs, feather falling or armor; the impact always deals {@code fall - 3};</li>
 *   <li>beyond {@link #GUST_END} a flying predator closes in and carries the player away at a
 *       depth drawn between {@link #GUST_END} + 10 and {@link #SNATCH_LAST}: death is certain
 *       before 200 blocks.</li>
 * </ul>
 */
public final class FreeFall {
    public static final double SAFE_FALL = 40.0;
    public static final double GUST_END = 120.0;
    public static final double SNATCH_LAST = 180.0;
    /** A jump in depth larger than this in one tick is a teleport, not a fall. */
    static final double TELEPORT_STEP = 16.0;
    /** Ticks without going down after which a long fall counts as landed (bounces, cobwebs...). */
    static final int STILL_TICKS = 3;

    public enum Event {
        NONE,
        /** Free fall beyond {@link #SAFE_FALL}: vanilla fall damage must be suppressed. */
        FALLING,
        GUST,
        PREDATOR_NEAR,
        SNATCHED,
        /** Landed after a fall beyond {@link #SAFE_FALL}: deal {@link #impactDamage()}. */
        IMPACT
    }

    private boolean airborne;
    private double top;
    private double last;
    private int still;
    private int nextGust;
    private boolean predatorWarned;
    private final double snatchAt;
    private double impact;

    /** @param chance a value in [0, 1) that sets where the predator strikes */
    public FreeFall(double chance) {
        this.snatchAt = GUST_END + 10.0 + chance * (SNATCH_LAST - GUST_END - 10.0);
    }

    /** Height fallen since the highest point of the current fall (0 when held). */
    public double height() {
        return airborne ? last - top : 0.0;
    }

    public double snatchAt() {
        return snatchAt;
    }

    /** Damage of the last {@link Event#IMPACT}. */
    public double impactDamage() {
        return impact;
    }

    /**
     * @param depth    depth of the player's feet this tick
     * @param held     whether ground, liquid, climbable, a vehicle or flight holds the player
     * @param settling true for a short while after a dimension change, when the client may not
     *                 move yet: stillness is then not taken as a landing
     * @param gustEvery ticks until the next gust once one happened (randomised by the caller)
     */
    public Event tick(double depth, boolean held, boolean settling, int gustEvery) {
        if (!airborne) {
            if (!held) {
                // The fall starts where the player was last held (the previous tick), unless the
                // player was just moved far (teleport, respawn): then it starts here.
                airborne = true;
                top = Math.abs(depth - last) > TELEPORT_STEP ? depth : Math.min(last, depth);
                last = depth;
                still = 0;
                nextGust = gustEvery;
                predatorWarned = false;
            } else {
                last = depth;
            }
            return Event.NONE;
        }
        if (Math.abs(depth - last) > TELEPORT_STEP) {
            // Teleported: start counting again from here.
            top = depth;
            last = depth;
            still = 0;
        }
        still = depth - last < 0.05 && !settling ? still + 1 : 0;
        last = depth;
        top = Math.min(top, depth);
        double fall = depth - top;
        if (fall <= SAFE_FALL) {
            if (held) {
                airborne = false;
            }
            return Event.NONE;
        }
        if (held || still >= STILL_TICKS) {
            airborne = false;
            impact = fall - 3.0;
            return Event.IMPACT;
        }
        if (fall >= snatchAt) {
            airborne = false;
            return Event.SNATCHED;
        }
        if (fall >= GUST_END) {
            if (!predatorWarned) {
                predatorWarned = true;
                return Event.PREDATOR_NEAR;
            }
            return Event.FALLING;
        }
        if (--nextGust <= 0) {
            nextGust = gustEvery;
            return Event.GUST;
        }
        return Event.FALLING;
    }

    /** Forgets the current fall (the player left the Abyss or switched to creative). */
    public void reset() {
        airborne = false;
    }
}
