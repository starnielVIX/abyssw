package fr.abysse.descent;

/**
 * Abyssal pressure of one player, in pure Java (unit-tested). The player holds a reserve of
 * metres of descent; every metre gone down takes one from it, and it refills over time at the
 * rate of the current layer. Once empty the player is slowed and sees badly; going further down
 * while empty digs an overdraft that hurts more and more.
 *
 * <p>The default rates are about a third faster than the pace of a walker following the routes,
 * so a normal descent never notices the pressure, while ladders, staircases or water columns that
 * would take a player down thousands of metres in minutes are stopped.
 */
public final class PressureReserve {
    public static final double DEFAULT_RESERVE = 150.0;
    /** A change of depth larger than this in one tick is a teleport, not a descent. */
    static final double TELEPORT_STEP = 16.0;
    static final int TICKS_PER_MINUTE = 1200;
    /** Ticks between two pressure hits while descending in overdraft. */
    static final int HIT_INTERVAL = 20;

    public enum Status {
        /** Reserve left: nothing happens. */
        FINE,
        /** Reserve empty: slowness and blurred vision. */
        EMPTY,
        /** Empty and still going down: take {@link #hitDamage()} now. */
        HIT
    }

    private double reserve;
    private double last = Double.NaN;
    private int hitCooldown;

    public PressureReserve(double reserve) {
        this.reserve = reserve;
    }

    /** Metres of descent left (negative: overdraft). */
    public double reserve() {
        return reserve;
    }

    /** Damage of a {@link Status#HIT}: grows with the overdraft (1 heart at 0 m, +1 heart per 8 m). */
    public float hitDamage() {
        return (float) (2.0 + Math.max(0.0, -reserve) / 4.0);
    }

    /**
     * @param depth             depth of the player this tick
     * @param capacity          size of the full reserve
     * @param rechargePerMinute refill rate of the current layer
     */
    public Status tick(double depth, double capacity, double rechargePerMinute) {
        double descent = 0.0;
        if (!Double.isNaN(last) && Math.abs(depth - last) <= TELEPORT_STEP) {
            descent = Math.max(0.0, depth - last);
        }
        last = depth;
        reserve = Math.max(-capacity, Math.min(capacity, reserve - descent + rechargePerMinute / TICKS_PER_MINUTE));
        if (hitCooldown > 0) {
            hitCooldown--;
        }
        if (reserve > 0.0) {
            return Status.FINE;
        }
        if (descent > 0.0 && hitCooldown == 0) {
            hitCooldown = HIT_INTERVAL;
            return Status.HIT;
        }
        return Status.EMPTY;
    }

    /** Refills the reserve completely (respawn, command). */
    public void refill(double capacity) {
        reserve = capacity;
        last = Double.NaN;
    }

    /** Forget the last depth (the player left the Abyss): the next depth starts a new count. */
    public void forgetPosition() {
        last = Double.NaN;
    }

    /** Restores a saved reserve. */
    public void setReserve(double value) {
        reserve = value;
    }
}
