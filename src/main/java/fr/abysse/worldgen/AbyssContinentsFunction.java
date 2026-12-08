package fr.abysse.worldgen;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.abysse.worldgen.shape.AbyssShape;
import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/**
 * Wraps the vanilla continentalness so that the Abyss is always in the middle of the ocean, on
 * an island ring. Terrain shape and biomes both read continentalness through the noise router,
 * so they follow without any visible edge. Further than {@link AbyssShape#continentsInfluenceRadius()}
 * the input is returned untouched.
 */
public record AbyssContinentsFunction(DensityFunction input) implements DensityFunction {
    public static final MapCodec<AbyssContinentsFunction> CODEC = RecordCodecBuilder.mapCodec(
            i -> i.group(DensityFunction.CODEC.fieldOf("input").forGetter(AbyssContinentsFunction::input))
                    .apply(i, AbyssContinentsFunction::new));

    @Override
    public DensitySampler compileSampler(CompileContext context) {
        AbyssWorld world = AbyssWorld.fromRandom(context.createRandom(AbyssWorld.SEED_ID));
        return new Sampler(input.compileSampler(context), world.shape());
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        DensityFunction rewritten = rule.rewrite(input);
        return rewritten == input ? this : new AbyssContinentsFunction(rewritten);
    }

    @Override
    public Interval range() {
        return Interval.encapsulating(input.range(), Interval.of((float) AbyssShape.DEEP_OCEAN, 0.5F));
    }

    @Override
    public @Axes int domainAxes() {
        return input.domainAxes() | AXIS_X | AXIS_Z;
    }

    @Override
    public MapCodec<AbyssContinentsFunction> codec() {
        return CODEC;
    }

    private record Sampler(DensitySampler input, AbyssShape shape) implements DensitySampler {
        @Override
        public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) {
            input.sampleVolume(context, outputBuffer, volume);
            double reach = shape.continentsInfluenceRadius();
            int minX = volume.blockX(0);
            int maxX = volume.blockX(volume.sizeX() - 1);
            int minZ = volume.blockZ(0);
            int maxZ = volume.blockZ(volume.sizeZ() - 1);
            if (shape.location().minDistance(Math.min(minX, maxX), Math.min(minZ, maxZ), Math.max(minX, maxX), Math.max(minZ, maxZ)) >= reach) {
                return;
            }
            int index = 0;
            for (int z = 0; z < volume.sizeZ(); z++) {
                int blockZ = volume.blockZ(z);
                for (int x = 0; x < volume.sizeX(); x++) {
                    int blockX = volume.blockX(x);
                    for (int y = 0; y < volume.sizeY(); y++) {
                        outputBuffer.set(index, (float) shape.continents(blockX, blockZ, outputBuffer.get(index)));
                        index++;
                    }
                }
            }
        }

        @Override
        public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) {
            return (float) shape.continents(blockX, blockZ, input.sampleValue(context, blockX, blockY, blockZ));
        }
    }
}
