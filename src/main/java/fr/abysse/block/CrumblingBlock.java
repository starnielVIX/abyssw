package fr.abysse.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A block that gives way under a living thing: it creaks when stepped on, falls away a moment
 * later (taking the touching blocks of the same kind with it) and grows back after a while.
 * Rotten planks of the bridges of layer 2, fragile caps of layer 4.
 */
public class CrumblingBlock extends Block {
    /** Stepped on: falls at the next scheduled tick. */
    public static final BooleanProperty CRACKING = BooleanProperty.create("cracking");
    /** Fallen: no shape, invisible, until it grows back. */
    public static final BooleanProperty BROKEN = BooleanProperty.create("broken");
    /** Ticks between two neighbours giving way. */
    private static final int SPREAD = 2;

    private final int delay;
    private final int regrow;
    private final SoundEvent crack;

    /**
     * @param delay  ticks between the first step and the fall
     * @param regrow ticks before a fallen block is back
     */
    public CrumblingBlock(Properties properties, int delay, int regrow, SoundEvent crack) {
        super(properties);
        this.delay = delay;
        this.regrow = regrow;
        this.crack = crack;
        registerDefaultState(stateDefinition.any().setValue(CRACKING, false).setValue(BROKEN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CRACKING, BROKEN);
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        if (level instanceof ServerLevel server && entity instanceof LivingEntity && !state.getValue(CRACKING) && !state.getValue(BROKEN)) {
            crack(server, pos, state, delay);
        }
        super.stepOn(level, pos, state, entity);
    }

    private void crack(ServerLevel level, BlockPos pos, BlockState state, int ticks) {
        level.setBlock(pos, state.setValue(CRACKING, true), Block.UPDATE_CLIENTS);
        level.scheduleTick(pos, this, ticks);
        level.playSound(null, pos, crack, SoundSource.BLOCKS, 0.8F, 0.6F + level.getRandom().nextFloat() * 0.2F);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(BROKEN)) {
            level.setBlock(pos, defaultBlockState(), Block.UPDATE_CLIENTS);
            return;
        }
        if (!state.getValue(CRACKING)) {
            return;
        }
        level.levelEvent(LevelEvent.PARTICLES_AND_SOUND_DESTROY_BLOCK, pos, Block.getId(defaultBlockState()));
        level.setBlock(pos, state.setValue(CRACKING, false).setValue(BROKEN, true), Block.UPDATE_CLIENTS);
        level.scheduleTick(pos, this, regrow + random.nextInt(40));
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos next = pos.relative(direction);
            BlockState neighbour = level.getBlockState(next);
            if (neighbour.is(this) && !neighbour.getValue(CRACKING) && !neighbour.getValue(BROKEN)) {
                crack(level, next, neighbour, SPREAD);
            }
        }
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(BROKEN) ? Shapes.empty() : Shapes.block();
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(BROKEN) ? Shapes.empty() : Shapes.block();
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return state.getValue(BROKEN) ? RenderShape.INVISIBLE : RenderShape.MODEL;
    }
}
