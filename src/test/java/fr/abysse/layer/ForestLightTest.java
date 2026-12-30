package fr.abysse.layer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ForestLightTest {
    @Test
    void greenByDayPinkAtDuskBlueByNight() {
        assertEquals(ForestLight.DAY, ForestLight.colour(ForestLight.night(0)));
        assertEquals(ForestLight.NIGHT, ForestLight.colour(ForestLight.night(11)));
        int dusk = ForestLight.colour(0.5);
        assertEquals(ForestLight.DUSK, dusk);
        int day = ForestLight.colour(0.0);
        assertTrue(((day >> 8) & 255) > ((day >> 16) & 255) && ((day >> 8) & 255) > (day & 255), "green by day");
        assertTrue(((dusk >> 16) & 255) > ((dusk >> 8) & 255) && (dusk & 255) > ((dusk >> 8) & 255), "violet-pink at dusk");
        int night = ForestLight.colour(1.0);
        assertTrue((night & 255) > ((night >> 16) & 255) && (night & 255) < 0x60, "dark blue by night");
    }

    @Test
    void onlyInTheForest() {
        assertEquals(0.0, ForestLight.weight(1800), 1e-9);
        assertEquals(1.0, ForestLight.weight(2350), 1e-9);
        assertEquals(0.0, ForestLight.weight(2700), 1e-9);
        assertEquals(0x123456, ForestLight.blend(0x123456, 1500, 11));
        assertEquals(1.0, ForestLight.fogFactor(2350, 0), 1e-9);
        assertTrue(ForestLight.fogFactor(2350, 11) < 0.6, "thicker mist by night");
        assertEquals(0.0, ForestLight.fireflies(2350, 0), 1e-9);
        assertTrue(ForestLight.fireflies(2350, 11) > 1.5);
        // Smooth across the ramp.
        for (int d = 2000; d < 2700; d++) {
            assertTrue(Math.abs(ForestLight.weight(d + 1) - ForestLight.weight(d)) < 0.03);
        }
    }
}
