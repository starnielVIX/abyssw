package fr.abysse.layer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * PURE JAVA ambiance of the Abyss by depth: the single source of the layer biomes.
 *
 * <p>Light, fog and sky colours follow keyframes on the global depth {@code d} and are cut into
 * bands: a new band (one biome) starts as soon as a value has moved more than a small step since
 * the start of the current band. The client blends the biomes around the camera, so the ambiance
 * fades metre by metre. Sounds, particles and plant colours belong to a {@link Zone} and change
 * at its boundaries (loops cross-fade in vanilla).
 *
 * <p>The biome files in {@code data/abysse/worldgen/biome} are rendered by {@link #json(Band)};
 * {@code ./gradlew test -PwriteBiomes} rewrites them and the tests check they are up to date.
 */
public final class LayerAmbiance {
    /** Sampling step of the band cutter (metres). */
    static final int STEP = 50;
    private static final int COLOUR_TOLERANCE = 7;
    private static final float LIGHT_TOLERANCE = 0.03F;
    private static final float FOG_TOLERANCE = 24.0F;

    /** Parts of the Abyss that share sounds, particles and plant colours. */
    public enum Zone {
        CLIFFS("cliffs", Integer.MIN_VALUE, 1350, 0x6fbf4f, 0x4fa83a, 0x3f76e4, null, 0.0F, 0.0111),
        JUNGLE("jungle", 1350, 2100, 0x59c93c, 0x30bb0b, 0x3a7ad0, "minecraft:spore_blossom_air", 0.004F, 0.0111),
        INVERTED_FOREST("inverted_forest", 2100, 2600, 0x4f8a5a, 0x3d7a48, 0x34689a, "minecraft:spore_blossom_air", 0.006F, 0.0111),
        GREAT_FAULT("great_fault", 2600, 7000, 0x7a8a70, 0x6a7a60, 0x2f5878, "minecraft:white_ash", 0.004F, 0.0080),
        GOBLET("goblet", 7000, 12000, 0xa8c890, 0x9ac080, 0x5fc8b8, "minecraft:white_ash", 0.006F, 0.0111),
        /** Layer 5: grey mist over still, dark water. */
        SEA("sea_of_corpses", 12000, 13000, 0x6a7468, 0x56645a, 0x1c2c38, "minecraft:white_ash", 0.002F, 0.0090),
        /** Layer 6: the ruined capital in a warm golden haze, pale green moss, green hot springs. */
        CAPITAL("capital", 13000, 15500, 0xa8b468, 0x98aa5c, 0x3f9a8a, "minecraft:white_ash", 0.003F, 0.0080),
        /** Layer 7: red darkness down to the bottom. */
        MAELSTROM("maelstrom", 15500, Integer.MAX_VALUE, 0x5a4a44, 0x4a3a34, 0x301818, "minecraft:ash", 0.006F, 0.0070);

        public final String id;
        public final int minDepth;
        public final int maxDepth;
        final int grass;
        final int foliage;
        final int water;
        final String particle;
        final float particleChance;
        final double additionsChance;

        Zone(String id, int minDepth, int maxDepth, int grass, int foliage, int water,
             String particle, float particleChance, double additionsChance) {
            this.id = id;
            this.minDepth = minDepth;
            this.maxDepth = maxDepth;
            this.grass = grass;
            this.foliage = foliage;
            this.water = water;
            this.particle = particle;
            this.particleChance = particleChance;
            this.additionsChance = additionsChance;
        }

        private static final Zone[] ALL = values();

        public static Zone at(double d) {
            for (Zone zone : ALL) {
                if (d < zone.maxDepth) {
                    return zone;
                }
            }
            return MAELSTROM;
        }

        /** Sound event of the loop (abysse namespace). */
        String loop() {
            return "abysse:ambient." + id + ".loop";
        }

        /** Sound event of the random additions (abysse namespace). */
        String additions() {
            return switch (this) {
                case INVERTED_FOREST -> "abysse:ambient.jungle.additions";
                default -> "abysse:ambient." + id + ".additions";
            };
        }
    }

    /** Values that fade with depth. */
    public record Look(int fog, int sky, float light, int ambient, float fogEnd) {
    }

    /** One biome: depths [minDepth, maxDepth). */
    public record Band(String name, int minDepth, int maxDepth, Zone zone, Look look) {
        public String id() {
            return "abysse:" + name;
        }
    }

    private record Key(int d, Look look) {
    }

    /**
     * Keyframes. Daylight reaches layers 1 and 2 (the inverted forest already shades it), then
     * weakens through the Great Fault; the Goblet of Giants is lighter, white with steam. Below, grey mist
     * over the sea, a warm golden haze in the capital, red darkness in the last layer.
     */
    private static final Key[] KEYS = {
            new Key(0, new Look(0xc0d8ff, 0x78a7ff, 1.00F, 0x484a42, 1024.0F)),
            // From the forest of giant trunks the air already turns to the green of layer 2 (no step at d 1,350).
            new Key(950, new Look(0xc4e0d0, 0x82b8d8, 1.00F, 0x484a42, 1024.0F)),
            new Key(1350, new Look(0xa8cfa0, 0x7fb890, 0.92F, 0x2a2e26, 512.0F)),
            new Key(2100, new Look(0x7d9c84, 0x5c7a68, 0.72F, 0x141a14, 320.0F)),
            new Key(2600, new Look(0x667080, 0x4a5468, 0.55F, 0x181a20, 288.0F)),
            new Key(7000, new Look(0x434858, 0x2c3040, 0.38F, 0x1e1e28, 224.0F)),
            new Key(7300, new Look(0x8a8478, 0x5c5850, 0.45F, 0x26221c, 160.0F)),
            new Key(12000, new Look(0x5c5850, 0x3a3630, 0.32F, 0x202018, 160.0F)),
            new Key(12400, new Look(0x4e5a60, 0x2e383e, 0.22F, 0x181c20, 128.0F)),
            new Key(13000, new Look(0xc2a46a, 0x8c7448, 0.34F, 0x2c2418, 384.0F)),
            new Key(15000, new Look(0x9a7a4a, 0x645030, 0.22F, 0x261e14, 320.0F)),
            new Key(15500, new Look(0x241618, 0x120a0c, 0.07F, 0x201010, 112.0F)),
            new Key(20000, new Look(0x140808, 0x080404, 0.02F, 0x180808, 64.0F)),
    };

    private static final List<Band> BANDS = cut();

    private LayerAmbiance() {
    }

    public static List<Band> bands() {
        return BANDS;
    }

    /** The band (biome) at depth d. */
    public static Band bandAt(double d) {
        return BANDS.get(indexAt(d));
    }

    /** Index in {@link #bands()} of the band at depth d. */
    public static int indexAt(double d) {
        int lo = 0;
        int hi = BANDS.size() - 1;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (BANDS.get(mid).minDepth() <= d) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return lo;
    }

    /** Interpolated look at depth d (constant above the first and below the last keyframe). */
    public static Look look(double d) {
        if (d <= KEYS[0].d()) {
            return KEYS[0].look();
        }
        for (int i = 1; i < KEYS.length; i++) {
            if (d <= KEYS[i].d()) {
                Key a = KEYS[i - 1];
                Key b = KEYS[i];
                double t = (d - a.d()) / (double) (b.d() - a.d());
                return new Look(
                        lerpColour(t, a.look().fog(), b.look().fog()),
                        lerpColour(t, a.look().sky(), b.look().sky()),
                        (float) (a.look().light() + t * (b.look().light() - a.look().light())),
                        lerpColour(t, a.look().ambient(), b.look().ambient()),
                        (float) (a.look().fogEnd() + t * (b.look().fogEnd() - a.look().fogEnd())));
            }
        }
        return KEYS[KEYS.length - 1].look();
    }

    static int lerpColour(double t, int a, int b) {
        int r = (int) Math.round(((a >> 16) & 255) + t * (((b >> 16) & 255) - ((a >> 16) & 255)));
        int g = (int) Math.round(((a >> 8) & 255) + t * (((b >> 8) & 255) - ((a >> 8) & 255)));
        int bl = (int) Math.round((a & 255) + t * ((b & 255) - (a & 255)));
        return (r << 16) | (g << 8) | bl;
    }

    /** Depths over which the plant colours of the cliffs turn into those of the jungle (no step at d 1,350). */
    static final int PLANTS_FROM = 950;
    static final int PLANTS_TO = 1500;

    private static double plantBlend(double d) {
        return Math.max(0.0, Math.min(1.0, (d - PLANTS_FROM) / (double) (PLANTS_TO - PLANTS_FROM)));
    }

    /** Grass colour at depth d: the zone's, blended from the cliffs to the jungle between 950 and 1,500. */
    public static int grass(double d) {
        Zone zone = Zone.at(d);
        if (zone != Zone.CLIFFS && zone != Zone.JUNGLE) {
            return zone.grass;
        }
        return lerpColour(plantBlend(d), Zone.CLIFFS.grass, Zone.JUNGLE.grass);
    }

    /** Foliage colour at depth d, blended like {@link #grass}. */
    public static int foliage(double d) {
        Zone zone = Zone.at(d);
        if (zone != Zone.CLIFFS && zone != Zone.JUNGLE) {
            return zone.foliage;
        }
        return lerpColour(plantBlend(d), Zone.CLIFFS.foliage, Zone.JUNGLE.foliage);
    }

    static boolean close(Look a, Look b) {
        return colourClose(a.fog(), b.fog()) && colourClose(a.sky(), b.sky()) && colourClose(a.ambient(), b.ambient())
                && Math.abs(a.light() - b.light()) <= LIGHT_TOLERANCE
                && Math.abs(a.fogEnd() - b.fogEnd()) <= FOG_TOLERANCE;
    }

    private static boolean colourClose(int a, int b) {
        for (int shift = 0; shift <= 16; shift += 8) {
            if (Math.abs(((a >> shift) & 255) - ((b >> shift) & 255)) > COLOUR_TOLERANCE) {
                return false;
            }
        }
        return true;
    }

    private static List<Band> cut() {
        List<Band> bands = new ArrayList<>();
        for (Zone zone : Zone.values()) {
            int from = Math.max(zone.minDepth, 0);
            int to = Math.min(zone.maxDepth, 20_000);
            List<int[]> spans = new ArrayList<>();
            int start = from;
            for (int d = from + STEP; d < to; d += STEP) {
                if (!close(look(start), look(d)) || !colourClose(grass(start), grass(d)) || !colourClose(foliage(start), foliage(d))) {
                    spans.add(new int[]{start, d});
                    start = d;
                }
            }
            spans.add(new int[]{start, to});
            for (int i = 0; i < spans.size(); i++) {
                int[] span = spans.get(i);
                String name = spans.size() == 1 ? zone.id : String.format(Locale.ROOT, "%s_%02d", zone.id, i);
                int min = i == 0 ? zone.minDepth : span[0];
                int max = i == spans.size() - 1 ? zone.maxDepth : span[1];
                bands.add(new Band(name, min, max, zone, look((span[0] + span[1]) / 2.0)));
            }
        }
        return List.copyOf(bands);
    }

    // ------------------------------------------------------------------------------- json

    private static String hex(int rgb) {
        return String.format(Locale.ROOT, "\"#%06x\"", rgb & 0xffffff);
    }

    private static String num(double value) {
        String s = String.format(Locale.ROOT, "%.3f", value);
        s = s.replaceAll("0+$", "");
        return s.endsWith(".") ? s + "0" : s;
    }

    /** The biome file of a band. */
    public static String json(Band band) {
        Zone zone = band.zone();
        Look look = band.look();
        double mid = (Math.max(band.minDepth(), Math.max(zone.minDepth, 0)) + Math.min(band.maxDepth(), Math.min(zone.maxDepth, 20_000))) / 2.0;
        StringBuilder a = new StringBuilder();
        a.append("    \"minecraft:audio/ambient_sounds\": {\n");
        List<String> sounds = new ArrayList<>();
        if (zone.additions() != null) {
            sounds.add("      \"additions\": {\n        \"sound\": \"" + zone.additions() + "\",\n        \"tick_chance\": "
                    + num(zone.additionsChance) + "\n      }");
        }
        if (zone.loop() != null) {
            sounds.add("      \"loop\": \"" + zone.loop() + "\"");
        }
        sounds.add("      \"mood\": {\n        \"block_search_extent\": 8,\n        \"offset\": 2.0,\n"
                + "        \"sound\": \"minecraft:ambient.cave\",\n        \"tick_delay\": 6000\n      }");
        a.append(String.join(",\n", sounds)).append("\n    },\n");
        a.append("""
                    "minecraft:gameplay/natural_mob_spawns": {
                      "argument": {
                        "spawn_costs": {},
                        "spawns_by_category": {
                          "ambient": [],
                          "axolotls": [],
                          "creature": [],
                          "misc": [],
                          "monster": [],
                          "underground_water_creature": [],
                          "water_ambient": [],
                          "water_creature": []
                        }
                      },
                      "modifier": "overlay"
                    },
                """);
        a.append("    \"minecraft:visual/ambient_light_color\": ").append(hex(look.ambient())).append(",\n");
        if (zone.particle != null) {
            a.append("    \"minecraft:visual/ambient_particles\": {\n      \"argument\": [\n        {\n")
                    .append("          \"particle\": {\n            \"type\": \"").append(zone.particle).append("\"\n          },\n")
                    .append("          \"probability\": ").append(num(zone == Zone.JUNGLE ? zone.particleChance * (0.25 + 0.75 * plantBlend(mid)) : zone.particleChance)).append("\n        }\n      ],\n")
                    .append("      \"modifier\": \"append\"\n    },\n");
        }
        a.append("    \"minecraft:visual/fog_color\": ").append(hex(look.fog())).append(",\n");
        a.append("    \"minecraft:visual/fog_end_distance\": ").append(num(look.fogEnd())).append(",\n");
        a.append("    \"minecraft:visual/sky_color\": ").append(hex(look.sky())).append(",\n");
        a.append("    \"minecraft:visual/sky_light_factor\": ").append(num(look.light())).append("\n");
        return "{\n  \"attributes\": {\n" + a + "  },\n"
                + "  \"carvers\": [],\n"
                + "  \"downfall\": 0.5,\n"
                + "  \"effects\": {\n"
                + "    \"foliage_color\": " + hex(foliage(mid)) + ",\n"
                + "    \"grass_color\": " + hex(grass(mid)) + ",\n"
                + "    \"water_color\": " + hex(zone.water) + "\n"
                + "  },\n"
                + "  \"features\": [\n" + "    [],\n".repeat(10) + "    []\n  ],\n"
                + "  \"has_precipitation\": false,\n"
                + "  \"temperature\": 0.5\n"
                + "}\n";
    }
}
