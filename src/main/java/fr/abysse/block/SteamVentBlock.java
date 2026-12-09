package fr.abysse.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

/**
 * Hot rock at the bottom of the giant cups of layer 4: bubbles rise through the water above it
 * and steam drifts off the surface.
 */
public class SteamVentBlock extends Block {
    /** Highest water column the steam looks through. */
    private static final int MAX_WATER = 4;

    public SteamVentBlock(Properties properties) {
        super(properties);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        BlockPos.MutableBlockPos cursor = pos.mutable();
        int water = 0;
        for (int i = 1; i <= MAX_WATER; i++) {
            FluidState fluid = level.getFluidState(cursor.setWithOffset(pos, 0, i, 0));
            if (!fluid.is(Fluids.WATER)) {
                break;
            }
            water = i;
        }
        double x = pos.getX() + 0.5;
        double z = pos.getZ() + 0.5;
        for (int i = 0; i < 2; i++) {
            if (water > 0) {
                level.addParticle(ParticleTypes.BUBBLE_COLUMN_UP, x + random.nextGaussian() * 0.25, pos.getY() + 1.1,
                        z + random.nextGaussian() * 0.25, 0.0, 0.05, 0.0);
            }
            double surface = pos.getY() + 1.0 + water;
            level.addParticle(ParticleTypes.CLOUD, x + random.nextGaussian() * 1.2, surface + 0.1,
                    z + random.nextGaussian() * 1.2, random.nextGaussian() * 0.01, 0.03 + random.nextDouble() * 0.04,
                    random.nextGaussian() * 0.01);
        }
    }
}
