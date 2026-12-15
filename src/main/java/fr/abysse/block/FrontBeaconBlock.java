package fr.abysse.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * The beacon of the Ido Front, on the roof of the elevator house. A vanilla beacon only shines
 * up to open sky and the Sea of Corpses lies under the rock of the shaft above, so this one always
 * casts its purple beam ({@link FrontBeaconBlockEntity}), whatever stands above it.
 */
public final class FrontBeaconBlock extends Block implements EntityBlock {
    public FrontBeaconBlock(Properties properties) {
        super(properties);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos worldPosition, BlockState blockState) {
        return new FrontBeaconBlockEntity(worldPosition, blockState);
    }
}
