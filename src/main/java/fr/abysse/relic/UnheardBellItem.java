package fr.abysse.relic;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The Unheard Bell (special grade): rung, it stops time for everything around the ringer for six
 * seconds. Three charges (its damage counts the spent ones); it never breaks, and one charge comes
 * back each day (24,000 ticks) it is carried.
 */
public class UnheardBellItem extends RelicItem {
    static final int CHARGES = 3;
    static final long RECHARGE = 24000L;
    static final int REST = 60 * 20;

    public UnheardBellItem(Properties properties) {
        super(properties.durability(CHARGES), REST, UnheardBellItem::ring);
    }

    private static boolean ring(ServerLevel level, ServerPlayer player, ItemStack stack) {
        int caught = TimeStill.ring(level, player);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 1.5F, 0.5F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 1.0F, 0.4F);
        player.sendOverlayMessage(Component.translatable("abysse.relic.unheard_bell.rung", caught));
        return true;
    }

    @Override
    protected boolean canAct(ItemStack stack) {
        return stack.getDamageValue() < stack.getMaxDamage();
    }

    @Override
    protected void spend(ItemStack stack, ServerPlayer player, InteractionHand hand) {
        if (!stack.isDamaged()) {
            stack.set(Relics.RECHARGE.get(), RelicItem.now(player.level()) + RECHARGE);
        }
        stack.setDamageValue(stack.getDamageValue() + 1);
        if (!canAct(stack)) {
            player.sendSystemMessage(Component.translatable("abysse.relic.unheard_bell.silent"));
        }
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
        super.inventoryTick(stack, level, owner, slot);
        if (!stack.isDamaged() || level.getGameTime() % 20 != 0) {
            return;
        }
        long now = RelicItem.now(level);
        Long next = stack.get(Relics.RECHARGE.get());
        if (next == null) {
            stack.set(Relics.RECHARGE.get(), now + RECHARGE);
        } else if (now >= next) {
            stack.setDamageValue(stack.getDamageValue() - 1);
            if (stack.isDamaged()) {
                stack.set(Relics.RECHARGE.get(), now + RECHARGE);
            } else {
                stack.remove(Relics.RECHARGE.get());
            }
        }
    }
}
