package fr.abysse.worldgen;

import com.mojang.serialization.MapCodec;
import fr.abysse.Abysse;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registration of the world generation types. */
public final class AbysseWorldgen {
    private static final DeferredRegister<MapCodec<? extends ChunkGenerator>> CHUNK_GENERATORS =
            DeferredRegister.create(Registries.CHUNK_GENERATOR, Abysse.MOD_ID);
    private static final DeferredRegister<MapCodec<? extends DensityFunction>> DENSITY_FUNCTIONS =
            DeferredRegister.create(Registries.DENSITY_FUNCTION_TYPE, Abysse.MOD_ID);

    private static final DeferredRegister<MapCodec<? extends BiomeSource>> BIOME_SOURCES =
            DeferredRegister.create(Registries.BIOME_SOURCE, Abysse.MOD_ID);

    public static final DeferredHolder<MapCodec<? extends BiomeSource>, MapCodec<AbyssDepthBiomeSource>> ABYSS_DEPTH =
            BIOME_SOURCES.register("abyss_depth", () -> AbyssDepthBiomeSource.CODEC);
    public static final DeferredHolder<MapCodec<? extends ChunkGenerator>, MapCodec<AbyssChunkGenerator>> ABYSS_NOISE =
            CHUNK_GENERATORS.register("abyss_noise", () -> AbyssChunkGenerator.CODEC);
    public static final DeferredHolder<MapCodec<? extends ChunkGenerator>, MapCodec<AbyssSegmentGenerator>> ABYSS_SEGMENT =
            CHUNK_GENERATORS.register("abyss_segment", () -> AbyssSegmentGenerator.CODEC);
    public static final DeferredHolder<MapCodec<? extends DensityFunction>, MapCodec<AbyssContinentsFunction>> ABYSS_CONTINENTS =
            DENSITY_FUNCTIONS.register("abyss_continents", () -> AbyssContinentsFunction.CODEC);

    private AbysseWorldgen() {
    }

    public static void register(IEventBus modEventBus) {
        BIOME_SOURCES.register(modEventBus);
        CHUNK_GENERATORS.register(modEventBus);
        DENSITY_FUNCTIONS.register(modEventBus);
    }
}
