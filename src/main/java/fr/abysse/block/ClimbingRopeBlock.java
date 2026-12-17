package fr.abysse.block;

import fr.abysse.item.AbysseItems;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A rope hanging down a cliff, climbed like a ladder (no collision: one hangs on it). The fixed ropes of layer 1
 * are placed by the generator; a rappel rope unrolled by a player ({@link #PLAYER}) is pulled back up with an
 * empty hand, which gives the rappel rope back.
 */
public class ClimbingRopeBlock extends Block {
    /** An old frayed rope (same use). */
    public static final BooleanProperty WORN = BooleanProperty.create("worn");
    /** Unrolled by a player from a rappel rope. */
    public static final BooleanProperty PLAYER = BooleanProperty.create("player");
    private static final VoxelShape SHAPE = Block.column(4.0, 0.0, 16.0);
    /** Longest column of rope a player can pull back in one go. */
    private static final int MAX_PULL = 64;

    public ClimbingRopeBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(WORN, false).setValue(PLAYER, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(WORN, PLAYER);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    public boolean isLadder(BlockState state, LevelReader level, BlockPos pos, LivingEntity entity) {
        return true;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (!state.getValue(PLAYER)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide()) {
            BlockPos top = pos;
            for (int i = 0; i < MAX_PULL && level.getBlockState(top.above()).is(this) && level.getBlockState(top.above()).getValue(PLAYER); i++) {
                top = top.above();
            }
            BlockPos at = top;
            for (int i = 0; i < MAX_PULL && level.getBlockState(at).is(this) && level.getBlockState(at).getValue(PLAYER); i++) {
                level.removeBlock(at, false);
                at = at.below();
            }
            ItemStack rope = new ItemStack(AbysseItems.RAPPEL_ROPE.get());
            if (!player.addItem(rope)) {
                player.drop(rope, false, net.minecraft.util.Prediction.SERVER_ONLY);
            }
            level.playSound(null, top, SoundEvents.WOOL_BREAK, SoundSource.PLAYERS, 0.8F, 0.8F);
        }
        return InteractionResult.SUCCESS;
    }
}
