package fr.abysse.config;

import fr.abysse.worldgen.shape.AbyssLocation;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Startup configuration (read once, before any world is created). World generation values must
 * not change after a world has been created, otherwise new chunks will not match old ones.
 */
public final class AbysseConfig {
    public enum CenterMode {
        /** Centre {@code distance} blocks from (0, 0), direction drawn from the world seed. */
        SEED,
        /** Centre at ({@code fixedX}, {@code fixedZ}). */
        FIXED
    }

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    static {
        BUILDER.comment("World generation of the Abyss. Set these BEFORE creating a world.").push("worldgen");
    }

    public static final ModConfigSpec.EnumValue<CenterMode> CENTER_MODE = BUILDER
            .comment("SEED: the Abyss is 'distance' blocks from the origin in a direction drawn from the seed. FIXED: it is at fixedX/fixedZ.")
            .defineEnum("centerMode", CenterMode.SEED);

    public static final ModConfigSpec.IntValue DISTANCE = BUILDER
            .comment("Distance between (0, 0) and the centre of the Abyss in SEED mode.")
            .defineInRange("distance", AbyssLocation.DEFAULT_DISTANCE, 3000, 1_000_000);

    public static final ModConfigSpec.IntValue FIXED_X = BUILDER
            .comment("X of the centre in FIXED mode.")
            .defineInRange("fixedX", 4000, -29_000_000, 29_000_000);

    public static final ModConfigSpec.IntValue FIXED_Z = BUILDER
            .comment("Z of the centre in FIXED mode.")
            .defineInRange("fixedZ", 0, -29_000_000, 29_000_000);

    public static final ModConfigSpec.IntValue HOLE_RADIUS = BUILDER
            .comment("Radius of the hole at the surface. Every horizontal size of the Abyss (island, ocean, deeper layers) scales with it.")
            .defineInRange("holeRadius", 1000, 250, 2000);

    static {
        BUILDER.pop();
    }

    public static final ModConfigSpec SPEC = BUILDER.build();

    private AbysseConfig() {
    }

    /** Location of the Abyss for a given Abyss seed, according to the config. */
    public static AbyssLocation location(long abyssSeed) {
        if (CENTER_MODE.get() == CenterMode.FIXED) {
            return new AbyssLocation(FIXED_X.getAsInt(), FIXED_Z.getAsInt());
        }
        return AbyssLocation.fromSeed(abyssSeed, DISTANCE.getAsInt());
    }

    public static double scale() {
        return HOLE_RADIUS.getAsInt() / 1000.0;
    }
}
