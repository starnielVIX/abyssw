package fr.abysse.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A torch burnt out long ago: a trace left by explorers in the Great Fault. Gives no light. */
public class BurntTorchBlock extends Block {
    private static final VoxelShape SHAPE = Block.column(4.0, 0.0, 10.0);

    public BurntTorchBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
}
