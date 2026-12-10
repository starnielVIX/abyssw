package fr.abysse.relic;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * A relic that acts when used. Its rest (the time before it acts again) is written on the stack
 * itself, in game time, so it survives a logout or a restart; the vanilla cooldown only draws it.
 * A damageable relic loses one use each time it acts.
 */
public class RelicItem extends Item {
    /** What a relic does when used: true if it acted (then it rests and loses a use). */
    @FunctionalInterface
    public interface Power {
        boolean act(ServerLevel level, ServerPlayer player, ItemStack stack);
    }

    private final int rest;
    private final Power power;

    public RelicItem(Properties properties, int rest, Power power) {
        super(properties);
        this.rest = rest;
        this.power = power;
    }

    /** Game time of the whole server (the overworld clock is shared by every dimension). */
    static long now(ServerLevel level) {
        return level.getServer().overworld().getGameTime();
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.SUCCESS;
        }
        ItemStack stack = player.getItemInHand(hand);
        long ready = stack.getOrDefault(Relics.READY.get(), 0L);
        long now = now(serverLevel);
        if (ready > now) {
            player.sendOverlayMessage(Component.translatable("abysse.relic.resting", stack.getHoverName(), duration(ready - now)));
            return InteractionResult.FAIL;
        }
        if (!canAct(stack)) {
            player.sendOverlayMessage(Component.translatable("abysse.relic.spent", stack.getHoverName()));
            return InteractionResult.FAIL;
        }
        if (!power.act(serverLevel, serverPlayer, stack)) {
            return InteractionResult.FAIL;
        }
        if (rest > 0) {
            stack.set(Relics.READY.get(), now + rest);
            player.getCooldowns().addCooldown(stack, rest);
        }
        spend(stack, serverPlayer, hand);
        return InteractionResult.SUCCESS_SERVER;
    }

    /** Whether the relic can act at all (a spent bell cannot). */
    protected boolean canAct(ItemStack stack) {
        return true;
    }

    /** One use spent. */
    protected void spend(ItemStack stack, ServerPlayer player, InteractionHand hand) {
        if (stack.isDamageableItem()) {
            stack.hurtAndBreak(1, player, hand);
        }
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
        // After a login the vanilla cooldown is gone: draw the rest again from what the stack remembers.
        if (rest > 0 && owner instanceof ServerPlayer player && level.getGameTime() % 20 == 0) {
            long left = stack.getOrDefault(Relics.READY.get(), 0L) - now(level);
            if (left > 0 && !player.getCooldowns().isOnCooldown(stack)) {
                player.getCooldowns().addCooldown(stack, (int) Math.min(Integer.MAX_VALUE, left));
            }
        }
    }

    /** "4 min 10 s", "35 s". */
    static Component duration(long ticks) {
        long seconds = (ticks + 19) / 20;
        if (seconds >= 60) {
            return Component.translatable("abysse.relic.minutes", seconds / 60, seconds % 60);
        }
        return Component.translatable("abysse.relic.seconds", seconds);
    }
}
