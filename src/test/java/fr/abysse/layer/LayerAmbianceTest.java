package fr.abysse.layer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class LayerAmbianceTest {
    private static final Path BIOMES = Path.of(System.getProperty("abysse.resources", "src/main/resources"),
            "data", "abysse", "worldgen", "biome");

    @Test
    void bandsCoverEveryDepthInOrder() {
        List<LayerAmbiance.Band> bands = LayerAmbiance.bands();
        assertEquals(Integer.MIN_VALUE, bands.getFirst().minDepth());
        assertEquals(Integer.MAX_VALUE, bands.getLast().maxDepth());
        for (int i = 1; i < bands.size(); i++) {
            assertEquals(bands.get(i - 1).maxDepth(), bands.get(i).minDepth(), "gap before " + bands.get(i).name());
        }
        assertTrue(bands.size() < 80, "too many biomes: " + bands.size());
        for (int d = -100; d <= 20_000; d += 7) {
            LayerAmbiance.Band band = LayerAmbiance.bandAt(d);
            assertTrue(band.minDepth() <= d && d < band.maxDepth(), "band at " + d);
            assertEquals(LayerAmbiance.Zone.at(d), band.zone(), "zone at " + d);
        }
    }

    @Test
    void neighbouringBandsDifferOnlySlightly() {
        List<LayerAmbiance.Band> bands = LayerAmbiance.bands();
        for (int i = 1; i < bands.size(); i++) {
            LayerAmbiance.Look a = bands.get(i - 1).look();
            LayerAmbiance.Look b = bands.get(i).look();
            boolean zoneEdge = bands.get(i - 1).zone() != bands.get(i).zone();
            if (!zoneEdge) {
                assertTrue(Math.abs(a.light() - b.light()) <= 0.07F, "light jump at " + bands.get(i).name());
            }
        }
    }

    @Test
    void lightWeakensBelowTheSecondLayer() {
        assertEquals(1.0F, LayerAmbiance.look(500).light());
        assertTrue(LayerAmbiance.look(2400).light() < 0.75F);
        assertTrue(LayerAmbiance.look(6000).light() < LayerAmbiance.look(3000).light());
    }

    @Test
    void biomeFilesMatchTheTable() throws IOException {
        boolean write = Boolean.getBoolean("abysse.writeBiomes");
        Set<String> expected = LayerAmbiance.bands().stream().map(b -> b.name() + ".json").collect(Collectors.toCollection(java.util.HashSet::new));
        // The two biomes of the ring around the hole are written by hand, not generated from the table.
        expected.add("orth_plateau.json");
        expected.add("ring_mountain.json");
        expected.add("orth_coast.json");
        if (write) {
            Files.createDirectories(BIOMES);
            try (Stream<Path> files = Files.list(BIOMES)) {
                for (Path file : files.toList()) {
                    if (!expected.contains(file.getFileName().toString())) {
                        Files.delete(file);
                    }
                }
            }
            for (LayerAmbiance.Band band : LayerAmbiance.bands()) {
                Files.writeString(BIOMES.resolve(band.name() + ".json"), LayerAmbiance.json(band));
            }
        }
        try (Stream<Path> files = Files.list(BIOMES)) {
            assertEquals(expected, files.map(f -> f.getFileName().toString()).collect(Collectors.toSet()),
                    "biome files out of date: run ./gradlew test -PwriteBiomes");
        }
        for (LayerAmbiance.Band band : LayerAmbiance.bands()) {
            assertEquals(LayerAmbiance.json(band), Files.readString(BIOMES.resolve(band.name() + ".json")),
                    band.name() + " out of date: run ./gradlew test -PwriteBiomes");
        }
    }
}
