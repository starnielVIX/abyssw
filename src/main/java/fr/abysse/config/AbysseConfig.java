package fr.abysse.config;

import fr.abysse.worldgen.shape.AbyssLocation;
import fr.abysse.worldgen.shape.AbyssShape;
import java.util.List;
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
            .comment("SEED: the Abyss is 'centreDistance' blocks from the origin in a direction drawn from the seed. FIXED: it is at fixedX/fixedZ.")
            .defineEnum("centerMode", CenterMode.SEED);

    public static final ModConfigSpec.IntValue DISTANCE = BUILDER
            .comment("Distance between (0, 0) and the centre of the Abyss in SEED mode. The sea around it reaches 4,500 blocks",
                    "from the centre (for a surface radius of 500), so the spawn stays on land. Replaces 'distance' of the versions",
                    "before 1.1.0, whose old default (4000) put the spawn in the sea.")
            .defineInRange("centreDistance", AbyssLocation.DEFAULT_DISTANCE, 5000, 1_000_000);

    public static final ModConfigSpec.IntValue FIXED_X = BUILDER
            .comment("X of the centre in FIXED mode.")
            .defineInRange("fixedX", AbyssLocation.DEFAULT_DISTANCE, -29_000_000, 29_000_000);

    public static final ModConfigSpec.IntValue FIXED_Z = BUILDER
            .comment("Z of the centre in FIXED mode.")
            .defineInRange("fixedZ", 0, -29_000_000, 29_000_000);

    public static final ModConfigSpec.IntValue SURFACE_RADIUS = BUILDER
            .comment("Radius of the hole at the surface (500 = a hole 1,000 blocks wide). Every horizontal size of the Abyss",
                    "(mountain ring, ocean, deeper layers) scales with it. Replaces holeRadius of the versions before 1.1.0,",
                    "whose old default 1000 made a hole 2,000 blocks wide in configs written by those versions.")
            .defineInRange("surfaceRadius", (int) AbyssShape.TOP_RADIUS, 150, 1000);

    static {
        BUILDER.pop();
        BUILDER.comment("Rules of the descent. Creative and spectator players are never affected.").push("descent");
    }

    public static final ModConfigSpec.BooleanValue FLIGHT_ALLOWED = BUILDER
            .comment("Allow elytra, slow falling, levitation, ender pearls, chorus fruit, wind charge knockback, riptide and flying mounts inside the Abyss.")
            .define("flightAllowed", false);

    public static final ModConfigSpec.BooleanValue PRESSURE_ENABLED = BUILDER
            .comment("Abyssal pressure: each player may only descend so fast (see pressureReserve and pressureRecharge).")
            .define("pressureEnabled", true);

    public static final ModConfigSpec.DoubleValue PRESSURE_RESERVE = BUILDER
            .comment("Metres of descent a player can make at once before the pressure catches up.")
            .defineInRange("pressureReserve", 150.0, 10.0, 20000.0);

    public static final ModConfigSpec.ConfigValue<List<? extends Double>> PRESSURE_RECHARGE = BUILDER
            .comment("Recharge of the reserve in metres per minute, for layers 1 to 7.")
            .defineList("pressureRecharge", List.of(15.0, 15.0, 30.0, 30.0, 10.0, 20.0, 24.0), () -> 15.0,
                    value -> value instanceof Number number && number.doubleValue() > 0);

    static {
        BUILDER.pop();
        BUILDER.comment("The curse of the Abyss: going back up costs dearly.").push("curse");
    }

    public static final ModConfigSpec.BooleanValue CURSE_ENABLED = BUILDER
            .comment("Default state of the curse (operators can switch it with /abysse curse on|off).")
            .define("curseEnabled", true);

    public static final ModConfigSpec.DoubleValue CURSE_THRESHOLD = BUILDER
            .comment("Ascent (metres) of the first step of the curse. The other steps (25, 50, 100 m by default) scale with it.")
            .defineInRange("curseThreshold", 10.0, 2.0, 100.0);

    public static final ModConfigSpec.BooleanValue NAREHATE_PERMANENT = BUILDER
            .comment("A Narehate stays one after death (only /abysse cure turns them back).")
            .define("narehatePermanent", true);

    static {
        BUILDER.pop();
        BUILDER.comment("The elevator of the Ido Front, the only way down to layer 6.").push("elevator");
    }

    public static final ModConfigSpec.BooleanValue LAST_DIVE_PERMANENT = BUILDER
            .comment("Riders of the elevator are marked for good: on death they come back at their last camp of layers 6-7, else",
                    "at the foot of the elevator. Off: death brings them back to the normal spawn and clears the mark.",
                    "In every case a marked player dies above 13,000 m; /abysse cure clears the mark.")
            .define("derniere_plongee_definitive", true);

    static {
        BUILDER.pop();
        BUILDER.comment("Orth, the town of the divers on the island.").push("orth");
    }

    public static final ModConfigSpec.BooleanValue SPAWN_AT_ORTH = BUILDER
            .comment("New players arrive on the town square of Orth, and come back there when they die without a bed or",
                    "anchor of their own.")
            .define("spawnAtOrth", false);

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
        return SURFACE_RADIUS.getAsInt() / AbyssShape.TOP_RADIUS;
    }

    /** Pressure recharge (metres per minute) in layer {@code layerNumber} (1 to 7). */
    public static double pressureRecharge(int layerNumber) {
        List<? extends Double> values = PRESSURE_RECHARGE.get();
        if (values.isEmpty()) {
            return 15.0;
        }
        Object value = values.get(Math.min(values.size(), Math.max(1, layerNumber)) - 1);
        return value instanceof Number number ? number.doubleValue() : 15.0;
    }
}
