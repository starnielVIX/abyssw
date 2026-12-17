package fr.abysse.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Client-side options (each player chooses for themselves). */
public final class AbysseClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    static {
        BUILDER.comment("Accessibility.").push("accessibility");
    }

    public static final ModConfigSpec.BooleanValue REDUCED_CURSE_VISUALS = BUILDER
            .comment("Softer visual symptoms of the curse: little camera movement, no flashes, dimmer overlays. Cursed hearts are not affected.")
            .define("reducedCurseVisuals", false);

    static {
        BUILDER.pop();
        BUILDER.comment("Performance.").push("performance");
    }

    public static final ModConfigSpec.BooleanValue PAUSE_DISTANT_HORIZONS = BUILDER
            .comment("With Distant Horizons: pause its far terrain (generation and drawing) inside the Abyss, where the haze hides it."
                    + " Turn off on a powerful computer to keep it everywhere, as before.")
            .define("pauseDistantHorizonsInAbyss", true);

    public static final ModConfigSpec.BooleanValue SHOW_ABYSS_CLOUDS = BUILDER
            .comment("Clouds of the first layer: the sea of clouds under the player and the banks drifting round the shaft.")
            .define("showAbyssClouds", true);

    public static final ModConfigSpec.BooleanValue RELIC_PROBE_SOUND = BUILDER
            .comment("Relic probe: play its ping.")
            .define("relicProbeSound", true);

    public static final ModConfigSpec.BooleanValue RELIC_PROBE_SHAKE = BUILDER
            .comment("Relic probe: shake the view a little, more when the cache is near.")
            .define("relicProbeShake", true);

    static {
        BUILDER.pop();
    }

    public static final ModConfigSpec SPEC = BUILDER.build();

    private AbysseClientConfig() {
    }
}
