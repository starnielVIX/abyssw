package fr.abysse.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Invisible block laid by generation beside the foot of the waterfalls of layer 1: spray and mist
 * rise from it, with the sound of falling water. No shape, nothing to hit or stand on.
 */
public class WaterfallSprayBlock extends Block {
    public WaterfallSprayBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        double x = pos.getX() + 0.5;
        double y = pos.getY() + 0.2;
        double z = pos.getZ() + 0.5;
        for (int i = 0; i < 3; i++) {
            level.addParticle(ParticleTypes.CLOUD, x + random.nextGaussian() * 0.6, y + random.nextDouble() * 0.6,
                    z + random.nextGaussian() * 0.6, random.nextGaussian() * 0.03, 0.04 + random.nextDouble() * 0.06,
                    random.nextGaussian() * 0.03);
        }
        for (int i = 0; i < 4; i++) {
            level.addParticle(ParticleTypes.SPLASH, x + random.nextGaussian() * 0.7, y, z + random.nextGaussian() * 0.7, 0.0, 0.1, 0.0);
        }
        if (random.nextInt(6) == 0) {
            level.playLocalSound(x, y, z, SoundEvents.WATER_AMBIENT, SoundSource.AMBIENT, 0.9F, 0.7F + random.nextFloat() * 0.3F, false);
        }
    }
}
