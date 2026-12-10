package fr.abysse.worldgen;

import fr.abysse.Abysse;
import fr.abysse.config.AbysseConfig;
import fr.abysse.layer.LayerPalette;
import fr.abysse.worldgen.shape.AbyssLocation;
import fr.abysse.worldgen.shape.AbyssShape;
import fr.abysse.worldgen.shape.AbyssWaterfalls;
import fr.abysse.worldgen.shape.LayerDecor;
import fr.abysse.worldgen.shape.RingCity;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;

/**
 * Everything the Abyss of one world is made of, derived from its seed and the config. The same
 * instance is shared by the density function (ocean, island) and the chunk generators (hole).
 */
public final class AbyssWorld {
    /** Name hashed with the world seed to derive the Abyss seed. */
    public static final Identifier SEED_ID = Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "abyss");

    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static final ConcurrentHashMap<Long, AbyssWorld> CACHE = new ConcurrentHashMap<>();

    private final long abyssSeed;
    private final AbyssShape shape;
    private final AbyssWaterfalls waterfalls;
    private final LayerPalette palette;
    private final LayerDecor decor;
    private volatile RingCity city;

    private AbyssWorld(long abyssSeed) {
        this.abyssSeed = abyssSeed;
        AbyssLocation location = AbysseConfig.location(abyssSeed);
        this.shape = new AbyssShape(abyssSeed, location, AbysseConfig.scale());
        LOGGER.info("Abyss at ({}, {}): surface radius {} (hole {} blocks wide)", location.centerX(), location.centerZ(),
                AbysseConfig.SURFACE_RADIUS.getAsInt(), 2 * AbysseConfig.SURFACE_RADIUS.getAsInt());
        this.waterfalls = new AbyssWaterfalls(abyssSeed, shape);
        this.palette = new LayerPalette(abyssSeed);
        this.decor = new LayerDecor(abyssSeed, shape);
    }

    /** From the random that {@code DensityFunction.CompileContext#createRandom(SEED_ID)} returns. */
    public static AbyssWorld fromRandom(RandomSource random) {
        long abyssSeed = random.nextLong();
        return CACHE.computeIfAbsent(abyssSeed, AbyssWorld::new);
    }

    /**
     * Same result as {@link #fromRandom} with the compile context of a {@code RandomState} built
     * for this world seed (see {@code RandomState}: {@code random.fromHashOf(id)}).
     */
    public static AbyssWorld forWorldSeed(long worldSeed, boolean legacyRandomSource) {
        WorldgenRandom.Algorithm algorithm = legacyRandomSource ? WorldgenRandom.Algorithm.LEGACY : WorldgenRandom.Algorithm.XOROSHIRO;
        return fromRandom(algorithm.newInstance(worldSeed).forkPositional().fromHashOf(SEED_ID));
    }

    public long abyssSeed() {
        return abyssSeed;
    }

    public AbyssShape shape() {
        return shape;
    }

    public AbyssWaterfalls waterfalls() {
        return waterfalls;
    }

    /** Rock, cover and plants of the layer walls. */
    public LayerPalette palette() {
        return palette;
    }

    /** Trees and giant cups of the layer walls. */
    public LayerDecor decor() {
        return decor;
    }

    /** The town of Orth all round the hole, planned the first time it is needed (pure, about 0.3 s). */
    public RingCity city() {
        RingCity town = city;
        if (town == null) {
            synchronized (this) {
                town = city;
                if (town == null) {
                    town = new RingCity(shape);
                    city = town;
                }
            }
        }
        return town;
    }

    public AbyssLocation location() {
        return shape.location();
    }
}
