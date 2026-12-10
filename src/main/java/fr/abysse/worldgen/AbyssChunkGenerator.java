package fr.abysse.worldgen;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.worldgen.shape.AbyssLocation;
import fr.abysse.worldgen.shape.AbyssShape;
import fr.abysse.worldgen.shape.AbyssShape.Material;
import fr.abysse.worldgen.shape.AbyssShape.Region;
import fr.abysse.worldgen.shape.AbyssWaterfalls;
import fr.abysse.worldgen.shape.AbyssWaterfalls.Part;
import fr.abysse.worldgen.shape.AbyssWaterfalls.Waterfall;
import fr.abysse.worldgen.shape.CaveGrid;
import fr.abysse.worldgen.shape.RingCity;
import fr.abysse.worldgen.shape.RingTerrain;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.Strategy;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.DensityBufferPool;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/**
 * Overworld generator: vanilla everywhere, plus the Abyss around its centre.
 *
 * <p>Vanilla terrain is generated first (between the noise settings' {@code min_y} and the top).
 * Then, for chunks near the Abyss only, every 16×16×16 section is classified with
 * {@link AbyssShape#classify}: sections that are all void, all rock or outside are handled in
 * one go (shared section objects, no per-block work); only mixed sections are evaluated block
 * by block, writing straight into the section.
 */
public class AbyssChunkGenerator extends NoiseBasedChunkGenerator {
    public static final MapCodec<AbyssChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(
            i -> i.group(
                            BiomeSource.CODEC.fieldOf("biome_source").forGetter(ChunkGenerator::getBiomeSource),
                            NoiseGeneratorSettings.CODEC.fieldOf("settings").forGetter(NoiseBasedChunkGenerator::generatorSettings),
                            BiomeSource.CODEC.fieldOf("abyss_biome_source").forGetter(AbyssChunkGenerator::abyssBiomes))
                    .apply(i, i.stable(AbyssChunkGenerator::new)));

    /** Vanilla structures cannot start closer than this to the shell. */
    public static final int STRUCTURE_MARGIN = 256;
    private static final AbyssSegment SEGMENT = AbyssSegment.OVERWORLD;

    /** Biomes of everything below the vanilla floor (layer biomes by depth, as in the segments). */
    private final BiomeSource abyssBiomes;
    private volatile @Nullable Cached cached;

    private record Cached(long worldSeed, AbyssWorld world, double outerRadius) {
    }

    public AbyssChunkGenerator(BiomeSource biomeSource, Holder<NoiseGeneratorSettings> settings, BiomeSource abyssBiomes) {
        super(biomeSource, settings);
        this.abyssBiomes = abyssBiomes;
    }

    public BiomeSource abyssBiomes() {
        return abyssBiomes;
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    /** The Abyss of the world whose random state is given. */
    public AbyssWorld abyss(RandomState randomState) {
        return cached(randomState.seed()).world();
    }

    private Cached cached(long worldSeed) {
        Cached current = cached;
        if (current == null || current.worldSeed() != worldSeed) {
            AbyssWorld world = AbyssWorld.forWorldSeed(worldSeed, generatorSettings().value().useLegacyRandomSource());
            int dMin = SEGMENT.minDepth();
            int dMax = SEGMENT.maxDepth();
            current = new Cached(worldSeed, world, Math.max(world.shape().outerRadius(dMin, dMax), world.shape().ring().reach()));
            cached = current;
        }
        return current;
    }

    /** Lowest Y of vanilla terrain (the noise settings' floor, Y -64 in the overworld). */
    private int vanillaFloor() {
        return generatorSettings().value().noiseSettings().minY();
    }

    // ------------------------------------------------------------------------------- biomes

    /**
     * Vanilla samples the climate over the whole height of the chunk: with the overworld
     * extended down to Y -2032 that is six times the vanilla work for every chunk of the world.
     * Climate is only sampled over the vanilla range; everything below it takes the layer biomes
     * by depth, as the segment dimensions do, so the overlap with segment 1 looks the same on both
     * sides.
     */
    @Override
    public CompletableFuture<ChunkAccess> createBiomes(RandomState randomState, Blender blender, StructureManager structureManager, ChunkAccess chunk) {
        return CompletableFuture.supplyAsync(() -> {
            fillBiomes(randomState, blender, chunk);
            return chunk;
        }, Util.backgroundExecutor().forName("createBiomes"));
    }

    private void fillBiomes(RandomState randomState, Blender blender, ChunkAccess chunk) {
        DensityBufferPool bufferPool = randomState.acquireDensityBufferPool();
        try {
            Climate.Sampler sampler = randomState.createClimateSampler(SamplerContext.builder().enableCaches().useBufferArena(bufferPool).build());
            ChunkPos pos = chunk.getPos();
            int quartMinX = QuartPos.fromBlock(pos.getMinBlockX());
            int quartMinZ = QuartPos.fromBlock(pos.getMinBlockZ());
            int floor = Math.max(vanillaFloor(), chunk.getMinY());
            int quartFloor = QuartPos.fromBlock(floor);
            int quartHeight = QuartPos.fromBlock(chunk.getMaxY() + 1 - floor);
            int quartTop = quartFloor + quartHeight - 1;
            BiomeResolver resolver = decorateBiomeResolver(blender, chunk,
                    getBiomeSource().createResolverForChunk(sampler, quartMinX, quartFloor, quartMinZ, QuartPos.fromBlock(16), quartHeight, QuartPos.fromBlock(16)));
            BiomeResolver abyss = abyssBiomes.createResolver(sampler);
            BiomeResolver surface = ringBiomes(cached(randomState.seed()).world(), pos, resolver);
            BiomeResolver clamped = (quartX, quartY, quartZ) -> quartY < quartFloor
                    ? abyss.getNoiseBiome(quartX, quartY, quartZ)
                    : surface.getNoiseBiome(quartX, Math.min(quartY, quartTop), quartZ);
            LevelChunkSection[] sections = chunk.getSections();
            for (int index = 0; index < sections.length; index++) {
                int sectionY = chunk.getMinSectionY() + index;
                sections[index].fillBiomesFromNoise(clamped, quartMinX, QuartPos.fromSection(sectionY), quartMinZ);
            }
        } finally {
            randomState.releaseDensityBufferPool(bufferPool);
        }
    }

    /**
     * The plateau of the town and the ring of mountains have biomes of their own (no monster spawns,
     * no vanilla features), and so do the quays of the port; the sea around them keeps the vanilla deep
     * ocean biomes.
     */
    private BiomeResolver ringBiomes(AbyssWorld world, ChunkPos pos, BiomeResolver vanilla) {
        AbyssShape shape = world.shape();
        RingTerrain ring = shape.ring();
        if (!(abyssBiomes instanceof AbyssDepthBiomeSource depth) || !RingWriter.touches(ring, shape.location(), pos)) {
            return vanilla;
        }
        return (quartX, quartY, quartZ) -> switch (ring.zone(QuartPos.toBlock(quartX) + 2, QuartPos.toBlock(quartZ) + 2)) {
            case HOLE, PLATEAU -> depth.plateau();
            case MOUNTAIN -> depth.mountain();
            case SEA -> world.city().quay(QuartPos.toBlock(quartX) + 2, QuartPos.toBlock(quartZ) + 2)
                    ? depth.mountain() : vanilla.getNoiseBiome(quartX, quartY, quartZ);
            case VANILLA -> vanilla.getNoiseBiome(quartX, quartY, quartZ);
        };
    }

    // ------------------------------------------------------------------------------ terrain

    /** On the ring, the ground of {@link RingTerrain} (the vanilla noise is written over there). */
    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, net.minecraft.world.level.LevelHeightAccessor heightAccessor, RandomState randomState) {
        AbyssShape shape = cached(randomState.seed()).world().shape();
        RingTerrain ring = shape.ring();
        double r = shape.location().distance(x + 0.5, z + 0.5);
        if (r >= ring.reach()) {
            return super.getBaseHeight(x, z, type, heightAccessor, randomState);
        }
        if (r < shape.voidRadius(0) - AbyssShape.WALL_AMPLITUDE) {
            return heightAccessor.getMinY();
        }
        int top = ring.top(x, z, (vx, vz) -> super.getBaseHeight(vx, vz, Heightmap.Types.OCEAN_FLOOR_WG, heightAccessor, randomState) - 1);
        return RingWriter.height(type, top);
    }

    @Override
    public CompletableFuture<ChunkAccess> buildTerrain(
            ChunkAccess chunk,
            Blender blender,
            RandomState randomState,
            StructureManager structureManager,
            BiomeManager biomeManager,
            @Nullable WorldGenRegion carverBiomeRegion,
            Set<Holder<Biome>> possibleBiomes) {
        Cached state = cached(randomState.seed());
        ChunkPos pos = chunk.getPos();
        int x0 = pos.getMinBlockX();
        int z0 = pos.getMinBlockZ();
        if (state.world().location().minDistance(x0 + 0.5, z0 + 0.5, x0 + 15.5, z0 + 15.5) >= state.outerRadius()) {
            return super.buildTerrain(chunk, blender, randomState, structureManager, biomeManager, carverBiomeRegion, possibleBiomes);
        }
        return super.buildTerrain(chunk, blender, randomState, structureManager, biomeManager, carverBiomeRegion, possibleBiomes)
                .thenApply(built -> {
                    long start = System.nanoTime();
                    AbyssShape shape = state.world().shape();
                    boolean ring = RingWriter.touches(shape.ring(), shape.location(), pos);
                    if (ring) {
                        RingWriter.write(built, shape.ring(), shape.location(), vanillaFloor());
                    }
                    AbyssTerrain.shapeChunk(built, state.world(), SEGMENT, vanillaFloor());
                    if (ring) {
                        RingWriter.falls(built, shape);
                        AbyssTerrain.rebuildHeightmaps(built);
                    }
                    AbyssGenStats.record(System.nanoTime() - start);
                    return built;
                });
    }

    // --------------------------------------------------------------------------- decoration

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structureManager) {
        super.applyBiomeDecoration(level, chunk, structureManager);
        Cached state = cached(level.getSeed());
        AbyssShape shape = state.world().shape();
        ChunkPos pos = chunk.getPos();
        int x0 = pos.getMinBlockX();
        int z0 = pos.getMinBlockZ();
        int floor = vanillaFloor();
        int top = chunk.getMaxY();
        float voidMax = 0;
        for (int y = floor; y <= top; y++) {
            voidMax = Math.max(voidMax, shape.voidRadius(SEGMENT.toDepth(y)));
        }
        AbyssLocation location = shape.location();
        double rMin = location.minDistance(x0 + 0.5, z0 + 0.5, x0 + 15.5, z0 + 15.5);
        if (rMin < voidMax + AbyssShape.WALL_AMPLITUDE + AbyssTerrain.FLUID_SEAL_DISTANCE) {
            sealDecorationFluids(chunk, shape, state.world().waterfalls(), floor);
        }
        if (RingWriter.touches(shape.ring(), location, pos)) {
            town(level, chunk, state.world().city());
        }
    }

    /**
     * The town of Orth in this chunk (written after the vanilla decoration, which has nothing to place on
     * the ring's own biomes), and the sails of the windmills whose hub is in it.
     */
    private static void town(WorldGenLevel level, ChunkAccess chunk, RingCity city) {
        long start = System.nanoTime();
        ChunkPos pos = chunk.getPos();
        RingCity.Plan plan = city.plan(pos.x(), pos.z());
        if (plan == null) {
            return;
        }
        RingCityWriter.write(chunk, plan);
        for (int[] hub : city.sails(pos.getMinBlockX(), pos.getMinBlockZ(), pos.getMaxBlockX(), pos.getMaxBlockZ())) {
            fr.abysse.town.MillSails.place(level, hub);
        }
        AbyssTerrain.rebuildHeightmaps(chunk);
        AbyssGenStats.recordCity(System.nanoTime() - start);
    }

    /**
     * Springs placed by vanilla decoration on the wall of the hole would pour into the void
     * forever: turn any fluid next to the void back into rock (waterfalls excepted).
     */
    private static void sealDecorationFluids(ChunkAccess chunk, AbyssShape shape, AbyssWaterfalls waterfalls, int floor) {
        ChunkPos pos = chunk.getPos();
        int x0 = pos.getMinBlockX();
        int z0 = pos.getMinBlockZ();
        LevelChunkSection[] sections = chunk.getSections();
        int firstIndex = (floor - chunk.getMinY()) >> 4;
        for (int index = firstIndex; index < sections.length; index++) {
            LevelChunkSection section = sections[index];
            if (!section.hasFluid()) {
                continue;
            }
            int sectionMinY = chunk.getMinY() + index * 16;
            for (int ly = 0; ly < 16; ly++) {
                int y = sectionMinY + ly;
                int d = SEGMENT.toDepth(y);
                float voidRadius = shape.voidRadius(d);
                for (int lz = 0; lz < 16; lz++) {
                    for (int lx = 0; lx < 16; lx++) {
                        if (section.getFluidState(lx, ly, lz).isEmpty()) {
                            continue;
                        }
                        int x = x0 + lx;
                        int z = z0 + lz;
                        double r = shape.location().distance(x + 0.5, z + 0.5);
                        if (!AbyssTerrain.nearVoid(shape, x, d, z, r, voidRadius)) {
                            continue;
                        }
                        if (!waterfalls.intersecting(x, z, x, z, d, d).isEmpty() || RingWriter.streamWater(shape, x, z)) {
                            continue;
                        }
                        section.setBlockState(lx, ly, lz, AbyssTerrain.rockAt(d), false);
                    }
                }
            }
        }
    }

    // --------------------------------------------------------------------------- structures

    @Override
    public void createStructures(
            RegistryAccess registryAccess,
            ChunkGeneratorStructureState state,
            StructureManager structureManager,
            ChunkAccess centerChunk,
            StructureTemplateManager structureTemplateManager,
            ResourceKey<Level> level) {
        Cached cachedState = cached(state.randomState().seed());
        ChunkPos pos = centerChunk.getPos();
        double r = cachedState.world().location().minDistance(pos.getMinBlockX(), pos.getMinBlockZ(), pos.getMaxBlockX(), pos.getMaxBlockZ());
        if (r < cachedState.outerRadius() + STRUCTURE_MARGIN) {
            return;
        }
        super.createStructures(registryAccess, state, structureManager, centerChunk, structureTemplateManager, level);
    }
}
