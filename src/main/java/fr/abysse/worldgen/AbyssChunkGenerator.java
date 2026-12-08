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
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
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
                            NoiseGeneratorSettings.CODEC.fieldOf("settings").forGetter(NoiseBasedChunkGenerator::generatorSettings))
                    .apply(i, i.stable(AbyssChunkGenerator::new)));

    /** Fluids closer than this to the void are turned into rock so the Abyss never floods. */
    public static final int FLUID_SEAL_DISTANCE = 4;
    /** Vanilla structures cannot start closer than this to the shell. */
    public static final int STRUCTURE_MARGIN = 256;
    /** Vanilla bedrock occupies the first rows above the noise floor. */
    private static final int BEDROCK_ROWS = 6;

    private static final Strategy<BlockState> STATES = Strategy.createForBlockStates(Block.BLOCK_STATE_REGISTRY);
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState DEEP_ROCK = Blocks.DEEPSLATE.defaultBlockState();
    private static final BlockState SHELL = Blocks.BEDROCK.defaultBlockState();
    private static final BlockState WATER_SOURCE = Blocks.WATER.defaultBlockState();
    private static final BlockState WATER_LIP = Fluids.WATER.getFlowing(7, false).createLegacyBlock();
    private static final BlockState WATER_FALLING = Fluids.WATER.getFlowing(8, true).createLegacyBlock();

    private static final AbyssSegment SEGMENT = AbyssSegment.OVERWORLD;

    private volatile @Nullable Cached cached;

    private record Cached(long worldSeed, AbyssWorld world, double outerRadius) {
    }

    public AbyssChunkGenerator(BiomeSource biomeSource, Holder<NoiseGeneratorSettings> settings) {
        super(biomeSource, settings);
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
            current = new Cached(worldSeed, world, world.shape().outerRadius(dMin, dMax));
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
     * Climate is only sampled over the vanilla range; sections below it take the biomes of the
     * lowest vanilla row (identical results above the floor).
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
            BiomeResolver clamped = (quartX, quartY, quartZ) -> resolver.getNoiseBiome(quartX, Math.clamp(quartY, quartFloor, quartTop), quartZ);
            LevelChunkSection[] sections = chunk.getSections();
            for (int index = 0; index < sections.length; index++) {
                int sectionY = chunk.getMinSectionY() + index;
                sections[index].fillBiomesFromNoise(clamped, quartMinX, QuartPos.fromSection(sectionY), quartMinZ);
            }
        } finally {
            randomState.releaseDensityBufferPool(bufferPool);
        }
    }

    // ------------------------------------------------------------------------------ terrain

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
                    shapeChunk(built, state.world());
                    AbyssGenStats.record(System.nanoTime() - start);
                    return built;
                });
    }

    private void shapeChunk(ChunkAccess chunk, AbyssWorld world) {
        AbyssShape shape = world.shape();
        AbyssLocation location = shape.location();
        ChunkPos pos = chunk.getPos();
        int x0 = pos.getMinBlockX();
        int z0 = pos.getMinBlockZ();
        int minY = chunk.getMinY();
        int maxY = chunk.getMaxY();
        int floor = vanillaFloor();
        CaveGrid grid = shape.caveGrid(x0, z0, SEGMENT.toDepth(maxY), SEGMENT.toDepth(minY));
        double[] distance = new double[256];
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                distance[lz * 16 + lx] = location.distance(x0 + lx + 0.5, z0 + lz + 0.5);
            }
        }

        boolean changedSurface = false;
        LevelChunkSection[] sections = chunk.getSections();
        for (int index = 0; index < sections.length; index++) {
            int sectionMinY = minY + index * 16;
            int sectionMaxY = sectionMinY + 15;
            int dTop = SEGMENT.toDepth(sectionMaxY);
            int dBottom = SEGMENT.toDepth(sectionMinY);
            List<Waterfall> waterfalls = world.waterfalls().intersecting(x0 - 2, z0 - 2, x0 + 17, z0 + 17, dTop - 2, dBottom + 2);
            Region region = waterfalls.isEmpty() ? shape.classify(x0, z0, x0 + 15, z0 + 15, dTop, dBottom, grid) : Region.MIXED;
            boolean vanilla = sectionMinY >= floor;
            boolean bedrockRows = vanilla && sectionMinY < floor + BEDROCK_ROWS;
            LevelChunkSection section = sections[index];

            switch (region) {
                case ALL_VOID -> {
                    if (!section.hasOnlyAir()) {
                        sections[index] = new LevelChunkSection(new PalettedContainer<>(AIR, STATES), section.getBiomes());
                        changedSurface = true;
                    }
                }
                case ALL_OUTSIDE -> {
                    // Vanilla terrain above the floor, nothing below it.
                }
                case ALL_ROCK -> {
                    if (!vanilla) {
                        sections[index] = new LevelChunkSection(new PalettedContainer<>(DEEP_ROCK, STATES), section.getBiomes());
                    } else if (bedrockRows) {
                        replaceBedrock(section, sectionMinY, floor);
                    }
                }
                case MIXED -> changedSurface |= shapeSection(section, shape, grid, waterfalls, distance, x0, z0, sectionMinY, vanilla, floor);
            }
        }
        if (changedSurface) {
            rebuildHeightmaps(chunk);
        }
    }

    private static void replaceBedrock(LevelChunkSection section, int sectionMinY, int floor) {
        for (int y = sectionMinY; y < floor + BEDROCK_ROWS; y++) {
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    if (section.getBlockState(lx, y - sectionMinY, lz).is(Blocks.BEDROCK)) {
                        section.setBlockState(lx, y - sectionMinY, lz, DEEP_ROCK, false);
                    }
                }
            }
        }
    }

    /** Side of the sub-boxes a mixed section is split into before shaping block by block. */
    private static final int SUB_BOX = 4;

    /**
     * Shaping of a mixed section. Each 4×4×4 sub-box is classified first (exactly, see
     * {@link AbyssShape#classify}); only mixed sub-boxes, waterfalls and vanilla terrain are shaped
     * block by block. Returns whether vanilla blocks were removed.
     */
    private static boolean shapeSection(
            LevelChunkSection section,
            AbyssShape shape,
            CaveGrid grid,
            List<Waterfall> waterfalls,
            double[] distance,
            int x0,
            int z0,
            int sectionMinY,
            boolean vanilla,
            int floor) {
        boolean removed = false;
        for (int by = 0; by < 16; by += SUB_BOX) {
            int dTop = SEGMENT.toDepth(sectionMinY + by + SUB_BOX - 1);
            int dBottom = SEGMENT.toDepth(sectionMinY + by);
            for (int bz = 0; bz < 16; bz += SUB_BOX) {
                for (int bx = 0; bx < 16; bx += SUB_BOX) {
                    Region region = waterfalls.isEmpty()
                            ? shape.classify(x0 + bx, z0 + bz, x0 + bx + SUB_BOX - 1, z0 + bz + SUB_BOX - 1, dTop, dBottom, grid)
                            : Region.MIXED;
                    if (!vanilla && region != Region.MIXED) {
                        // Below the floor the section starts empty: only rock has to be written.
                        if (region == Region.ALL_ROCK) {
                            fillBox(section, bx, by, bz, DEEP_ROCK);
                        }
                        continue;
                    }
                    if (vanilla && region == Region.ALL_OUTSIDE) {
                        continue;
                    }
                    for (int ly = by; ly < by + SUB_BOX; ly++) {
                        for (int lz = bz; lz < bz + SUB_BOX; lz++) {
                            for (int lx = bx; lx < bx + SUB_BOX; lx++) {
                                removed |= shapeBlock(section, shape, grid, waterfalls, distance[lz * 16 + lx],
                                        x0, z0, sectionMinY, lx, ly, lz, vanilla, floor);
                            }
                        }
                    }
                }
            }
        }
        return removed;
    }

    private static void fillBox(LevelChunkSection section, int bx, int by, int bz, BlockState state) {
        for (int ly = by; ly < by + SUB_BOX; ly++) {
            for (int lz = bz; lz < bz + SUB_BOX; lz++) {
                for (int lx = bx; lx < bx + SUB_BOX; lx++) {
                    section.setBlockState(lx, ly, lz, state, false);
                }
            }
        }
    }

    /** Shapes one block of a mixed section. Returns whether a vanilla block was removed. */
    private static boolean shapeBlock(
            LevelChunkSection section,
            AbyssShape shape,
            CaveGrid grid,
            List<Waterfall> waterfalls,
            double r,
            int x0,
            int z0,
            int sectionMinY,
            int lx,
            int ly,
            int lz,
            boolean vanilla,
            int floor) {
        int x = x0 + lx;
        int y = sectionMinY + ly;
        int z = z0 + lz;
        int d = SEGMENT.toDepth(y);
        BlockState rock = y >= 0 ? STONE : DEEP_ROCK;

        Part part = Part.NONE;
        boolean nearWaterfall = false;
        for (Waterfall waterfall : waterfalls) {
            Part p = waterfall.at(x, d, z);
            if (p != Part.NONE) {
                part = p;
                break;
            }
            nearWaterfall |= waterfall.intersects(x - 2, z - 2, x + 2, z + 2, d - 2, d + 2);
        }
        if (part != Part.NONE) {
            BlockState forced = switch (part) {
                case AIR -> AIR;
                case ROCK -> rock;
                case WATER_SOURCE -> WATER_SOURCE;
                case WATER_LIP -> WATER_LIP;
                case WATER_FALLING -> WATER_FALLING;
                case NONE -> throw new IllegalStateException();
            };
            if (section.getBlockState(lx, ly, lz) != forced) {
                section.setBlockState(lx, ly, lz, forced, false);
                return true;
            }
            return false;
        }

        Material material = shape.sample(x, d, z, r, grid);
        if (vanilla) {
            BlockState current = section.getBlockState(lx, ly, lz);
            if (material == Material.VOID) {
                if (!current.isAir()) {
                    section.setBlockState(lx, ly, lz, AIR, false);
                    return true;
                }
            } else if (y < floor + BEDROCK_ROWS && current.is(Blocks.BEDROCK)
                    && (material == Material.ROCK || material == Material.CAVE)) {
                section.setBlockState(lx, ly, lz, DEEP_ROCK, false);
            } else if (!current.getFluidState().isEmpty()
                    && (nearWaterfall || nearVoid(shape, x, d, z, r, shape.voidRadius(d)))) {
                section.setBlockState(lx, ly, lz, rock, false);
            }
            return false;
        }
        BlockState placed = switch (material) {
            case ROCK -> DEEP_ROCK;
            case SHELL -> SHELL;
            case VOID, CAVE, OUTSIDE -> null;
        };
        if (placed != null) {
            section.setBlockState(lx, ly, lz, placed, false);
        }
        return false;
    }

    /** Whether a non-void block is within {@link #FLUID_SEAL_DISTANCE} of the void. */
    private static boolean nearVoid(AbyssShape shape, int x, int d, int z, double r, float voidRadius) {
        if (r >= voidRadius + AbyssShape.WALL_AMPLITUDE + FLUID_SEAL_DISTANCE) {
            return false;
        }
        return r < voidRadius + AbyssShape.WALL_AMPLITUDE * shape.wallNoise(x, d, z) + FLUID_SEAL_DISTANCE;
    }

    /** Recomputes the world-generation heightmaps, skipping empty sections. */
    private static void rebuildHeightmaps(ChunkAccess chunk) {
        for (Heightmap.Types type : EnumSet.of(Heightmap.Types.OCEAN_FLOOR_WG, Heightmap.Types.WORLD_SURFACE_WG)) {
            Heightmap heightmap = new Heightmap(chunk, type);
            LevelChunkSection[] sections = chunk.getSections();
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    column:
                    for (int index = sections.length - 1; index >= 0; index--) {
                        LevelChunkSection section = sections[index];
                        if (section.hasOnlyAir()) {
                            continue;
                        }
                        for (int ly = 15; ly >= 0; ly--) {
                            BlockState state = section.getBlockState(lx, ly, lz);
                            if (type.isOpaque().test(state)) {
                                heightmap.update(lx, chunk.getMinY() + index * 16 + ly, lz, state);
                                break column;
                            }
                        }
                    }
                }
            }
            chunk.setHeightmap(type, heightmap.getRawData());
        }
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
        if (rMin >= voidMax + AbyssShape.WALL_AMPLITUDE + FLUID_SEAL_DISTANCE) {
            return;
        }
        sealDecorationFluids(chunk, shape, state.world().waterfalls(), floor);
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
                        if (!nearVoid(shape, x, d, z, r, voidRadius)) {
                            continue;
                        }
                        if (!waterfalls.intersecting(x, z, x, z, d, d).isEmpty()) {
                            continue;
                        }
                        section.setBlockState(lx, ly, lz, y >= 0 ? STONE : DEEP_ROCK, false);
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
