package fr.abysse.transition;

import fr.abysse.depth.AbyssDepth;
import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssSegment;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.UseItemOnBlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import org.jspecify.annotations.Nullable;

/**
 * Blocks in an overlap zone exist in two dimensions at once: changing one copy would make the
 * seam visible. There the force field is "too dense": players cannot break blocks (mining makes
 * no progress), place blocks, use items on blocks or empty and fill buckets, and explosions
 * leave those blocks intact. Runs on both sides so the client never predicts a change.
 */
public final class AbyssForceField {
    public static final String MESSAGE_KEY = "abysse.force_field.too_dense";

    private AbyssForceField() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(BreakBlockEvent.class, AbyssForceField::onBreak);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.BreakSpeed.class, AbyssForceField::onBreakSpeed);
        NeoForge.EVENT_BUS.addListener(UseItemOnBlockEvent.class, AbyssForceField::onUseItemOnBlock);
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.RightClickItem.class, AbyssForceField::onRightClickItem);
        NeoForge.EVENT_BUS.addListener(ExplosionEvent.Detonate.class, AbyssForceField::onExplosion);
    }

    /** Whether the block at {@code pos} of {@code level} lies in an overlap zone. */
    public static boolean isProtected(Level level, BlockPos pos) {
        AbyssSegment segment = AbyssDimensions.segmentOf(level.dimension());
        return segment != null && AbyssDepth.isInOverlap(segment.toDepth(pos.getY()));
    }

    private static void warn(@Nullable Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.sendOverlayMessage(Component.translatable(MESSAGE_KEY));
        }
    }

    private static void onBreak(BreakBlockEvent event) {
        if (isProtected(event.getPlayer().level(), event.getPos())) {
            event.setCanceled(true);
            event.setNotifyClient(true);
            warn(event.getPlayer());
        }
    }

    private static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Player player = event.getEntity();
        event.getPosition().filter(pos -> isProtected(player.level(), pos)).ifPresent(pos -> event.setNewSpeed(0.0F));
    }

    private static void onUseItemOnBlock(UseItemOnBlockEvent event) {
        BlockPos pos = event.getPos();
        if (isProtected(event.getLevel(), pos) || isProtected(event.getLevel(), pos.relative(event.getFace()))) {
            event.cancelWithResult(InteractionResult.FAIL);
            warn(event.getPlayer());
        }
    }

    /** Buckets act through {@code Item#use} with their own ray cast, not through a block click. */
    private static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getItemStack().getItem() instanceof BucketItem)) {
            return;
        }
        Player player = event.getEntity();
        HitResult hit = player.pick(player.blockInteractionRange(), 1.0F, true);
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = blockHit.getBlockPos();
            if (isProtected(player.level(), pos) || isProtected(player.level(), pos.relative(blockHit.getDirection()))) {
                event.setCancellationResult(InteractionResult.FAIL);
                event.setCanceled(true);
                warn(player);
            }
        }
    }

    private static void onExplosion(ExplosionEvent.Detonate event) {
        event.getAffectedBlocks().removeIf(pos -> isProtected(event.getLevel(), pos));
    }
}
