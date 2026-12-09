package fr.abysse.descent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class FreeFallTest {
    /** Falls from depth 1000 at {@code speed} blocks per tick until {@code height}, then lands. */
    private static Set<FreeFall.Event> fall(FreeFall fall, double height, double speed) {
        Set<FreeFall.Event> seen = EnumSet.noneOf(FreeFall.Event.class);
        fall.tick(1000, true, false, 10);
        double depth = 1000;
        while (depth < 1000 + height) {
            depth = Math.min(1000 + height, depth + speed);
            FreeFall.Event event = fall.tick(depth, false, false, 10);
            seen.add(event);
            if (event == FreeFall.Event.SNATCHED) {
                return seen;
            }
        }
        seen.add(fall.tick(depth, true, false, 10));
        return seen;
    }

    @Test
    void aTeleportDownIsNotAFall() {
        // Standing at 8000 m, then moved to 10,500 m (command, respawn in a deep camp): the first
        // tick there is not held yet, but nothing was fallen.
        FreeFall fall = new FreeFall(0.5);
        fall.tick(8000, true, false, 20);
        assertEquals(FreeFall.Event.NONE, fall.tick(10500, false, false, 20));
        for (int t = 0; t < 5; t++) {
            assertEquals(FreeFall.Event.NONE, fall.tick(10500, false, false, 20));
        }
        assertEquals(FreeFall.Event.NONE, fall.tick(10500, true, false, 20));
    }

    @Test
    void shortFallsAreVanilla() {
        Set<FreeFall.Event> seen = fall(new FreeFall(0.5), 39.5, 1.0);
        assertEquals(EnumSet.of(FreeFall.Event.NONE), seen);
    }

    @Test
    void longFallsAlwaysHit() {
        FreeFall fall = new FreeFall(0.5);
        Set<FreeFall.Event> seen = fall(fall, 41, 1.0);
        assertTrue(seen.contains(FreeFall.Event.IMPACT));
        assertEquals(38.0, fall.impactDamage(), 1e-9);
    }

    @Test
    void gustsBetween40And120() {
        Set<FreeFall.Event> seen = fall(new FreeFall(0.5), 110, 1.0);
        assertTrue(seen.contains(FreeFall.Event.GUST));
        assertTrue(seen.contains(FreeFall.Event.IMPACT));
    }

    @Test
    void predatorBefore200() {
        for (double chance : new double[] {0.0, 0.5, 0.999999}) {
            FreeFall fall = new FreeFall(chance);
            assertTrue(fall.snatchAt() > FreeFall.GUST_END && fall.snatchAt() < 200);
            Set<FreeFall.Event> seen = fall(fall, 400, 3.9);
            assertTrue(seen.contains(FreeFall.Event.PREDATOR_NEAR));
            assertTrue(seen.contains(FreeFall.Event.SNATCHED));
        }
    }

    @Test
    void stillnessIsALandingExceptWhileSettling() {
        FreeFall fall = new FreeFall(0.5);
        fall.tick(1000, true, false, 10);
        for (int d = 1001; d <= 1060; d++) {
            fall.tick(d, false, false, 10);
        }
        // Stuck in a cobweb: no longer going down.
        assertNotEquals(FreeFall.Event.IMPACT, fall.tick(1060, false, false, 10));
        assertNotEquals(FreeFall.Event.IMPACT, fall.tick(1060, false, false, 10));
        assertEquals(FreeFall.Event.IMPACT, fall.tick(1060, false, false, 10));

        FreeFall settling = new FreeFall(0.5);
        settling.tick(1000, true, false, 10);
        for (int d = 1001; d <= 1060; d++) {
            settling.tick(d, false, false, 10);
        }
        for (int i = 0; i < 20; i++) {
            assertTrue(settling.tick(1060, false, true, 10) != FreeFall.Event.IMPACT);
        }
    }

    @Test
    void teleportIsNotAFall() {
        FreeFall fall = new FreeFall(0.5);
        fall.tick(1000, true, false, 10);
        fall.tick(1001, false, false, 10);
        fall.tick(3000, false, false, 10);
        assertEquals(FreeFall.Event.NONE, fall.tick(3001, true, false, 10));
    }
}
