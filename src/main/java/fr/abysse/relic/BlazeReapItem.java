package fr.abysse.relic;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Blaze Reap (first grade): a pickaxe whose strikes explode. A block it breaks bursts with the
 * 3×3×3 block around it (only what a pickaxe digs well; crouching breaks one block). Each block is
 * broken as the player would break it, so every rule of the Abyss (the force field of the seams, the
 * sea floor, the law of the living city) still holds, and each one wears the pick.
 * A creature it hits is blown back and set alight.
 */
public class BlazeReapItem extends Item {
    /** Players whose burst is under way (the blocks it breaks must not burst in turn). */
    private static final Set<UUID> BURSTING = new HashSet<>();

    public BlazeReapItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity owner) {
        boolean mined = super.mineBlock(stack, level, state, pos, owner);
        if (!(level instanceof ServerLevel serverLevel) || !(owner instanceof ServerPlayer player)
                || player.isShiftKeyDown() || BURSTING.contains(player.getUUID())) {
            return mined;
        }
        BURSTING.add(player.getUUID());
        try {
            for (BlockPos near : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
                if (stack.isEmpty() || near.equals(pos)) {
                    continue;
                }
                BlockState around = serverLevel.getBlockState(near);
                if (around.isAir() || around.getDestroySpeed(serverLevel, near) < 0.0F || stack.getDestroySpeed(around) <= 1.0F) {
                    continue;
                }
                player.gameMode.destroyBlock(near.immutable());
            }
        } finally {
            BURSTING.remove(player.getUUID());
        }
        serverLevel.sendParticles(ParticleTypes.EXPLOSION, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 1, 0.0, 0.0, 0.0, 0.0);
        serverLevel.playSound(null, pos, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.5F, 1.3F);
        return mined;
    }

    @Override
    public void postHurtEnemy(ItemStack stack, LivingEntity mob, LivingEntity attacker) {
        super.postHurtEnemy(stack, mob, attacker);
        if (!(mob.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 away = mob.position().subtract(attacker.position()).multiply(1.0, 0.0, 1.0);
        if (away.lengthSqr() > 1.0E-4) {
            away = away.normalize();
            mob.push(away.x * 0.9, 0.35, away.z * 0.9);
            if (mob instanceof ServerPlayer struck) {
                struck.syncVelocity = true;
            }
        }
        mob.setRemainingFireTicks(Math.max(mob.getRemainingFireTicks(), 60));
        level.sendParticles(ParticleTypes.EXPLOSION, mob.getX(), mob.getY() + mob.getBbHeight() * 0.5, mob.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
        level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.6F, 1.4F);
    }
}
