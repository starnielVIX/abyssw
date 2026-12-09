package fr.abysse.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.WebBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Silk woven by the Silkfangs: holds like a cobweb, drops nothing, and rots away after half a
 * minute (a scheduled tick, saved with the chunk, so no silk is left behind after a restart).
 */
public class SilkBlock extends WebBlock {
    private static final int LIFETIME = 600;

    public SilkBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        level.scheduleTick(pos, this, LIFETIME + level.getRandom().nextInt(200));
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        level.removeBlock(pos, false);
    }
}
