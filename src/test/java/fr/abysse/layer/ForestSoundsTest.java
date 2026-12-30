package fr.abysse.layer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** The places of layer 2 with their own sounds, and every one of their sound events defined with a subtitle. */
class ForestSoundsTest {
    @Test
    void placesFollowTheShapeOfTheLayer() {
        assertEquals(ForestSounds.Place.NONE, ForestSounds.at(1000, 400));
        assertEquals(ForestSounds.Place.PLATEAUS, ForestSounds.at(1500, 400));
        assertEquals(ForestSounds.Place.RIM, ForestSounds.at(1960, 190));
        assertEquals(ForestSounds.Place.NECK, ForestSounds.at(2040, 150));
        assertEquals(ForestSounds.Place.CANOPY, ForestSounds.at(2300, 300));
        assertEquals(ForestSounds.Place.CAMP, ForestSounds.at(2455, 10));
        assertEquals(ForestSounds.Place.CANOPY, ForestSounds.at(2455, 60));
        assertEquals(ForestSounds.Place.NONE, ForestSounds.at(2700, 300));
    }

    @Test
    void everySoundIsDefined() throws Exception {
        Path assets = Path.of("src/main/resources/assets/abysse");
        String sounds = Files.readString(assets.resolve("sounds.json"));
        String fr = Files.readString(assets.resolve("lang/fr_fr.json"));
        String en = Files.readString(assets.resolve("lang/en_us.json"));
        for (ForestSounds.Place place : ForestSounds.Place.values()) {
            for (int dark : new int[] {0, 11}) {
                String event = place.sound(dark);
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
