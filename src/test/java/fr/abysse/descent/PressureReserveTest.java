package fr.abysse.descent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PressureReserveTest {
    /** Walks down {@code metres} at {@code metresPerMinute}, returns the worst status seen. */
    private static PressureReserve.Status descend(PressureReserve reserve, double metres, double metresPerMinute, double recharge) {
        PressureReserve.Status worst = PressureReserve.Status.FINE;
        double perTick = metresPerMinute / PressureReserve.TICKS_PER_MINUTE;
        int ticks = (int) Math.ceil(metres / perTick);
        for (int t = 0; t <= ticks; t++) {
            PressureReserve.Status status = reserve.tick(1000 + Math.min(metres, t * perTick), 150, recharge);
            if (status.ordinal() > worst.ordinal()) {
                worst = status;
            }
        }
        return worst;
    }

    @Test
    void walkersFollowingTheRoutesNeverNotice() {
        // Layer 1: 1,350 m in about 2 hours, refill 15 m/min.
        assertEquals(PressureReserve.Status.FINE, descend(new PressureReserve(150), 1350, 1350 / 120.0, 15));
        // Layer 3: 4,400 m in 3 h 15, refill 30 m/min.
        assertEquals(PressureReserve.Status.FINE, descend(new PressureReserve(150), 4400, 4400 / 195.0, 30));
        // Layer 5: 1,000 m in 2 h 15, refill 10 m/min.
        assertEquals(PressureReserve.Status.FINE, descend(new PressureReserve(150), 1000, 1000 / 135.0, 10));
    }

    @Test
    void ladderDescentIsStopped() {
        // A ladder goes down about 3 m/s = 180 m/min.
        PressureReserve reserve = new PressureReserve(150);
        assertEquals(PressureReserve.Status.HIT, descend(reserve, 400, 180, 15));
        assertTrue(reserve.reserve() < 0);
        assertTrue(reserve.hitDamage() > 20.0F, "a long overdraft is deadly");
    }

    @Test
    void teleportsAreNotDescent() {
        PressureReserve reserve = new PressureReserve(150);
        reserve.tick(1000, 150, 15);
        reserve.tick(5000, 150, 15);
        assertEquals(150, reserve.reserve(), 1e-9);
    }

    @Test
    void reserveRefillsWhileResting() {
        PressureReserve reserve = new PressureReserve(0);
        for (int t = 0; t < PressureReserve.TICKS_PER_MINUTE; t++) {
            reserve.tick(1000, 150, 30);
        }
        assertEquals(30, reserve.reserve(), 1e-6);
    }
}
