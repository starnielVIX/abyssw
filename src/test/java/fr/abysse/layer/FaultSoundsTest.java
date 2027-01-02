package fr.abysse.layer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** The places of the Great Fault with their own sounds, and every one of their sound events defined with a subtitle. */
class FaultSoundsTest {
    private static double[] rays(double... r) {
        return r;
    }

    @Test
    void placesFollowWhatTheListenerFeels() {
        double[] tunnel = rays(2, 1, 6, 1, 2, 1, 8, 1);
        double[] hall = rays(20, 15, 12, 18, 25, 14, 11, 16);
        double[] window = rays(2, 1, 48, 1, 2, 1, 8, 1);
        assertEquals(FaultSounds.Place.NONE, FaultSounds.at(2400, tunnel, false));
        assertEquals(FaultSounds.Place.NONE, FaultSounds.at(7100, tunnel, false));
        assertEquals(FaultSounds.Place.TUNNEL, FaultSounds.at(3000, tunnel, false));
        assertEquals(FaultSounds.Place.HALL, FaultSounds.at(3000, hall, false));
        assertEquals(FaultSounds.Place.EDGE, FaultSounds.at(3000, window, false));
        assertEquals(FaultSounds.Place.CAVITY, FaultSounds.at(3000, window, true));
        assertEquals("abysse:ambient.fault.tunnel", FaultSounds.Place.TUNNEL.sound(3000));
        assertEquals("abysse:ambient.fault.tunnel_deep", FaultSounds.Place.TUNNEL.sound(6000));
    }

    @Test
    void everySoundIsDefined() throws Exception {
        Path assets = Path.of("src/main/resources/assets/abysse");
        String sounds = Files.readString(assets.resolve("sounds.json"));
        String fr = Files.readString(assets.resolve("lang/fr_fr.json"));
        String en = Files.readString(assets.resolve("lang/en_us.json"));
        for (FaultSounds.Place place : FaultSounds.Place.values()) {
            for (double d : new double[] {3000, 6000}) {
                String event = place.sound(d);
                if (event == null) {
                    continue;
                }
                String name = event.substring("abysse:".length());
                assertTrue(sounds.contains("\"" + name + "\": {"), "no sound " + name);
                String subtitle = "subtitles.abysse." + name;
                assertTrue(sounds.contains("\"" + subtitle + "\""), "no subtitle in sounds.json for " + name);
                assertTrue(fr.contains("\"" + subtitle + "\"") && en.contains("\"" + subtitle + "\""), "no translation of " + subtitle);
            }
        }
    }
}
