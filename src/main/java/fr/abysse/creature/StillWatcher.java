package fr.abysse.creature;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Still Watcher (layer 7): a tall gaunt shape of ash-grey bone with a smooth pale mask for a face.
 * While anyone looks at it (within 64 blocks, in sight) it cannot move at all, not even turn its head;
 * the moment no one does, it comes, fast. Within reach it strikes (9) and its touch leaves darkness
 * for 3 s. It makes no sound while watched. Two walkers back to back keep it still.
 */
public class StillWatcher extends AbyssCreature implements Enemy {
    private static final EntityDataAccessor<Boolean> WATCHED = SynchedEntityData.defineId(StillWatcher.class, EntityDataSerializers.BOOLEAN);
    private int strikeCooldown;

    public StillWatcher(EntityType<? extends StillWatcher> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.MOVEMENT_SPEED, 0.42)
                .add(Attributes.ATTACK_DAMAGE, 9.0)
                .add(Attributes.ARMOR, 6.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 48.0)
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(WATCHED, false);
    }

    @Override
    public String creature() {
        return "still_watcher";
    }

    private boolean watched() {
        return this.entityData.get(WATCHED);
    }

    @Override
    protected boolean moving(boolean walking) {
        return walking && !watched();
    }

    @Override
    protected void registerGoals() {
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return watched() ? null : super.getAmbientSound();
    }

    @Override
    public boolean isPushable() {
        return !watched() && super.isPushable();
    }

    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || watched();
    }

    @Override
    public void travel(Vec3 input) {
        if (watched()) {
            // Frozen in place, whatever pushes it.
            this.setDeltaMovement(0.0, Math.min(0.0, this.getDeltaMovement().y), 0.0);
            super.travel(Vec3.ZERO);
        } else {
            super.travel(input);
        }
    }

    /** Whether a player has it in view: within 64 blocks, looking roughly at it, nothing in between. */
    private boolean seenBy(ServerPlayer player) {
        if (player.isSpectator() || player.distanceToSqr(this) > 64.0 * 64.0) {
            return false;
        }
        Vec3 look = player.getViewVector(1.0F);
        Vec3 to = this.position().add(0, this.getBbHeight() * 0.5, 0).subtract(player.getEyePosition());
        double distance = to.length();
        // The cone widens up close: a body that fills the view is seen even out of its centre.
        double needed = distance < 4.0 ? 0.45 : 0.6;
        return look.dot(to.normalize()) > needed && player.hasLineOfSight(this);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        boolean seen = false;
        for (ServerPlayer player : level.players()) {
            if (seenBy(player)) {
                seen = true;
                break;
            }
        }
        this.entityData.set(WATCHED, seen);
        if (strikeCooldown > 0) {
            strikeCooldown--;
        }
        super.customServerAiStep(level);
        LivingEntity target = this.getTarget();
        if (seen) {
            this.getNavigation().stop();
            return;
        }
        if (target == null || !target.isAlive() || (target instanceof Player player && (player.isCreative() || player.isSpectator()))) {
            return;
        }
        this.getLookControl().setLookAt(target, 60.0F, 60.0F);
        if (this.distanceToSqr(target) < 4.0) {
            this.getNavigation().stop();
            if (strikeCooldown == 0) {
                doHurtTarget(level, target);
                strikeCooldown = 20;
            }
        } else if (this.getNavigation().isDone() || this.tickCount % 10 == 0) {
            this.getNavigation().moveTo(target, 1.0);
        }
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        boolean hit = super.doHurtTarget(level, target);
        if (hit && target instanceof LivingEntity living) {
            living.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0), this);
        }
        return hit;
    }

    @Override
    public void setYRot(float yRot) {
        // Not even its head turns while it is watched.
        if (!watched()) {
            super.setYRot(yRot);
        }
    }
}
