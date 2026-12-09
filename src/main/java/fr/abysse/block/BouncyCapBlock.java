package fr.abysse.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Springy cap of a giant mushroom of layer 4: whoever lands on it bounces back, never more than
 * about four blocks high, and takes no fall damage.
 */
public class BouncyCapBlock extends Block {
    /** Largest upward speed given by a bounce (blocks per tick): about four blocks of rise. */
    public static final double MAX_BOUNCE = 0.8;

    public BouncyCapBlock(Properties properties) {
        super(properties);
    }

    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, double fallDistance) {
        if (entity.isSuppressingBounce()) {
            super.fallOn(level, state, pos, entity, fallDistance);
        } else {
            entity.causeFallDamage(fallDistance, 0.0F, level.damageSources().fall());
        }
    }

    @Override
    public float getBounceRestitution(Level level, BlockPos pos, BlockState state, Entity entity) {
        double speed = Math.abs(entity.getDeltaMovement().y);
        return speed <= MAX_BOUNCE ? 1.0F : (float) (MAX_BOUNCE / speed);
    }
}
