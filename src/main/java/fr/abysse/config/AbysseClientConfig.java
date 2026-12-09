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
    }

    public static final ModConfigSpec SPEC = BUILDER.build();

    private AbysseClientConfig() {
    }
}
