package fr.abysse.item;

import fr.abysse.block.AbysseBlocks;
import fr.abysse.block.ClimbingRopeBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Rappel rope sold in Orth: used on the side of a block (or on the top of an edge, towards where the player
 * looks), it unrolls up to {@value #LENGTH} blocks of climbing rope down into the air. Pulled back up with an
 * empty hand on any of its blocks (see {@link ClimbingRopeBlock}), it comes back whole.
 */
public class RappelRopeItem extends Item {
    public static final int LENGTH = 32;

    public RappelRopeItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Direction face = context.getClickedFace();
        BlockPos start;
        if (face.getAxis().isHorizontal()) {
            start = context.getClickedPos().relative(face);
        } else if (face == Direction.UP) {
            start = context.getClickedPos().relative(context.getHorizontalDirection());
        } else {
            return InteractionResult.PASS;
        }
        if (!free(level, start) || !free(level, start.below())) {
            if (!level.isClientSide() && context.getPlayer() != null) {
                context.getPlayer().sendOverlayMessage(Component.translatable("item.abysse.rappel_rope.no_room"));
            }
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide()) {
            BlockState rope = AbysseBlocks.CLIMBING_ROPE.get().defaultBlockState().setValue(ClimbingRopeBlock.PLAYER, true);
            BlockPos at = start;
            for (int i = 0; i < LENGTH && free(level, at) && at.getY() >= level.getMinY(); i++) {
                level.setBlock(at, rope, 3);
                at = at.below();
            }
            level.playSound(null, start, SoundEvents.WOOL_PLACE, SoundSource.PLAYERS, 1.0F, 0.7F);
            Player player = context.getPlayer();
            if (player == null || !player.getAbilities().instabuild) {
                context.getItemInHand().shrink(1);
            }
        }
        return InteractionResult.SUCCESS;
    }

    private static boolean free(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir() || (state.canBeReplaced() && state.getFluidState().isEmpty());
    }
}
