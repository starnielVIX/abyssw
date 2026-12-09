package fr.abysse.creature;

import fr.abysse.block.AbysseBlocks;
import fr.abysse.depth.AbyssDepth;
import fr.abysse.descent.AbyssZone;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * What the creatures spit and throw, told apart by the item it shows: a silk line (string) that
 * webs its target where it stands, a stone (cobblestone), a venomous spine (prismarine shard).
 */
public class CreatureProjectile extends ThrowableItemProjectile {
    public CreatureProjectile(EntityType<? extends CreatureProjectile> type, Level level) {
        super(type, level);
    }

    /** Throws a projectile of the item from the creature at the target. */
    static void throwAt(AbyssCreature thrower, LivingEntity target, Item item, float speed, float spread) {
        CreatureProjectile projectile = new CreatureProjectile(AbyssCreatures.PROJECTILE.get(), thrower.level());
        projectile.setOwner(thrower);
        projectile.setItem(new ItemStack(item));
        projectile.setPos(thrower.getX(), thrower.getEyeY() - 0.2, thrower.getZ());
        Vec3 aim = target.getEyePosition().subtract(projectile.position());
        double horizontal = Math.sqrt(aim.x * aim.x + aim.z * aim.z);
        projectile.shoot(aim.x, aim.y + horizontal * 0.12, aim.z, speed, spread);
        thrower.level().addFreshEntity(projectile);
    }

    /** Throws a projectile of the item from the creature at a point (a shot that leads its target). */
    static void throwAt(AbyssCreature thrower, Vec3 point, Item item, float speed, float spread) {
        CreatureProjectile projectile = new CreatureProjectile(AbyssCreatures.PROJECTILE.get(), thrower.level());
        projectile.setOwner(thrower);
        projectile.setItem(new ItemStack(item));
        projectile.setPos(thrower.getX(), thrower.getEyeY() - 0.2, thrower.getZ());
        Vec3 aim = point.subtract(projectile.position());
        double horizontal = Math.sqrt(aim.x * aim.x + aim.z * aim.z);
        projectile.shoot(aim.x, aim.y + horizontal * 0.12, aim.z, speed, spread);
        thrower.level().addFreshEntity(projectile);
    }

    @Override
    protected Item getDefaultItem() {
        return Items.STRING;
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        super.onHitEntity(hit);
        if (!(this.level() instanceof ServerLevel level) || hit.getEntity() == this.getOwner()) {
            return;
        }
        Entity entity = hit.getEntity();
        LivingEntity owner = this.getOwner() instanceof LivingEntity living ? living : null;
        ItemStack item = this.getItem();
        if (item.is(Items.STRING)) {
            entity.hurtServer(level, this.damageSources().mobProjectile(this, owner), 1.0F);
            web(level, entity.blockPosition());
            if (entity instanceof LivingEntity living) {
                living.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1), owner);
            }
        } else if (item.is(Items.PRISMARINE_SHARD)) {
            if (entity.hurtServer(level, this.damageSources().mobProjectile(this, owner), 3.0F) && entity instanceof LivingEntity living) {
                living.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1), owner);
            }
        } else {
            entity.hurtServer(level, this.damageSources().mobProjectile(this, owner), 4.0F);
        }
    }

    /** Silk where the target stands (and above, if there is room): it holds like a cobweb, then rots. */
    static void web(ServerLevel level, BlockPos feet) {
        for (BlockPos pos : new BlockPos[] {feet, feet.above()}) {
            // Never in an overlap zone: both segments must stay identical there.
            if (level.getBlockState(pos).isAir() && !AbyssDepth.isInOverlap((int) Math.floor(AbyssZone.depth(level, pos.getY())))) {
                level.setBlockAndUpdate(pos, AbysseBlocks.SILK.get().defaultBlockState());
            }
        }
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (!this.level().isClientSide()) {
            this.level().broadcastEntityEvent(this, (byte) 3);
            this.discard();
        }
    }
}
