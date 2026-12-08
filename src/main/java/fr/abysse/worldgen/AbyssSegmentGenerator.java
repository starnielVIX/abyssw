package fr.abysse.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.worldgen.shape.AbyssShape;
import fr.abysse.worldgen.shape.CaveGrid;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import org.jspecify.annotations.Nullable;

/**
 * Generator of the dimensions {@code abysse:segment_1..5}: nothing but the Abyss, written by
 * {@link AbyssTerrain} from global depth, exactly like the part of the overworld below its
 * vanilla floor. Outside the shell the dimension is empty (unreachable through the bedrock).
 */
public class AbyssSegmentGenerator extends ChunkGenerator {
    private static final Codec<AbyssSegment> SEGMENT_CODEC = Codec.STRING.comapFlatMap(
            path -> {
                AbyssSegment segment = AbyssSegment.byPath(path);
                return segment == null || segment.isOverworld()
                        ? DataResult.error(() -> "Unknown Abyss segment: " + path)
                        : DataResult.success(segment);
            },
            AbyssSegment::path);

    public static final MapCodec<AbyssSegmentGenerator> CODEC = RecordCodecBuilder.mapCodec(
            i -> i.group(
                            BiomeSource.CODEC.fieldOf("biome_source").forGetter(ChunkGenerator::getBiomeSource),
                            SEGMENT_CODEC.fieldOf("segment").forGetter(AbyssSegmentGenerator::segment))
                    .apply(i, i.stable(AbyssSegmentGenerator::new)));

    private final AbyssSegment segment;
    private volatile @Nullable Cached cached;

    private record Cached(long worldSeed, AbyssWorld world, double outerRadius) {
    }

    public AbyssSegmentGenerator(BiomeSource biomeSource, AbyssSegment segment) {
        super(biomeSource);
        this.segment = segment;
    }

    public AbyssSegment segment() {
        return segment;
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    /**
     * The Abyss of this world. The overworld noise settings of every preset use the Xoroshiro
     * random source, so this rebuilds exactly the seed the overworld density function received.
     */
    public AbyssWorld abyss(long worldSeed) {
        return cached(worldSeed).world();
    }

    private Cached cached(long worldSeed) {
        Cached current = cached;
        if (current == null || current.worldSeed() != worldSeed) {
            AbyssWorld world = AbyssWorld.forWorldSeed(worldSeed, false);
            current = new Cached(worldSeed, world, world.shape().outerRadius(segment.minDepth(), segment.maxDepth()));
            cached = current;
        }
        return current;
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
            // Beyond the shell: the chunk stays empty.
            return CompletableFuture.completedFuture(chunk);
        }
        return CompletableFuture.supplyAsync(() -> {
            long start = System.nanoTime();
            AbyssTerrain.shapeChunk(chunk, state.world(), segment, AbyssTerrain.NO_VANILLA);
            AbyssGenStats.record(System.nanoTime() - start);
            return chunk;
        }, Util.backgroundExecutor().forName("abyssSegmentTerrain"));
    }

    /** Block column of the Abyss at (x, z) over the whole height of this segment. */
    private BlockState[] column(int x, int z, LevelHeightAccessor heightAccessor, RandomState randomState) {
        AbyssShape shape = cached(randomState.seed()).world().shape();
        int minY = heightAccessor.getMinY();
        int height = heightAccessor.getHeight();
        CaveGrid grid = shape.caveGrid(Math.floorDiv(x, 16) * 16, Math.floorDiv(z, 16) * 16,
                segment.toDepth(minY + height - 1), segment.toDepth(minY));
        double r = shape.location().distance(x + 0.5, z + 0.5);
        BlockState[] states = new BlockState[height];
        for (int i = 0; i < height; i++) {
            int d = segment.toDepth(minY + i);
            states[i] = AbyssTerrain.deepBlock(shape.sample(x, d, z, r, grid));
        }
        return states;
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor heightAccessor, RandomState randomState) {
        BlockState[] states = column(x, z, heightAccessor, randomState);
        for (int i = states.length - 1; i >= 0; i--) {
            if (type.isOpaque().test(states[i])) {
                return heightAccessor.getMinY() + i + 1;
            }
        }
        return heightAccessor.getMinY();
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor heightAccessor, RandomState randomState) {
        return new NoiseColumn(heightAccessor.getMinY(), column(x, z, heightAccessor, randomState));
    }

    @Override
    public void addDebugScreenInfo(List<String> result, RandomState randomState, BlockPos feetPos, SamplerContext samplerContext) {
        result.add("Abyss " + segment.path() + ": d = " + segment.toDepth(feetPos.getY()));
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion worldGenRegion) {
        // The Abyss biome lists no creatures: no animals are placed at generation time.
    }

    @Override
    public int getMinY() {
        return segment.minY();
    }

    @Override
    public int getGenDepth() {
        return segment.height();
    }

    /** Sea level (d = 0) lies far above this segment's build range. */
    @Override
    public int getSeaLevel() {
        return segment.toY(0);
    }
}
