package fr.abysse.creature;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Amakagame (layer 3): a trap plant that looks like a low flowering bush on the ledges and in the
 * tunnels. It never moves and makes no sound while it waits. Whoever steps next to it (1.5 blocks)
 * is snapped up: the two halves of the bush open into a red maw, bite, and hold the prey in place
 * for three seconds, biting again every second. Hitting it hard (8 damage) makes it spit the prey
 * out; afterwards it closes and needs five seconds before it can bite again.
 */
public class Amakagame extends AbyssCreature implements Enemy {
    private static final EntityDataAccessor<Boolean> OPEN = SynchedEntityData.defineId(Amakagame.class, EntityDataSerializers.BOOLEAN);
    private static final int HOLD = 60;
    private static final float SPIT = 8.0F;

    private @Nullable LivingEntity held;
    private int holding;
    private float struck;
    private int rest;

    public Amakagame(EntityType<? extends Amakagame> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 30.0)
                .add(Attributes.MOVEMENT_SPEED, 0.0)
                .add(Attributes.ATTACK_DAMAGE, 5.0)
                .add(Attributes.ARMOR, 2.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(OPEN, false);
    }

    @Override
    public String creature() {
        return "amakagame";
    }

    /** Open, the maw chews (the move loop); closed, it is a bush swaying in the draught (idle). */
    @Override
    protected boolean moving(boolean walking) {
        return this.entityData.get(OPEN);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(Entity entity) {
    }

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        // Silent while it waits: only the maw makes noise.
        return this.entityData.get(OPEN) ? super.getAmbientSound() : null;
    }

    @Override
    public void travel(Vec3 input) {
        super.travel(Vec3.ZERO);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        boolean hurt = super.hurtServer(level, source, damage);
        if (hurt && held != null) {
            struck += damage;
        }
        return hurt;
    }

    private boolean prey(LivingEntity entity) {
        if (entity == this || !entity.isAlive() || entity instanceof Amakagame) {
            return false;
        }
        if (entity instanceof Player player) {
            return !player.isCreative() && !player.isSpectator();
        }
        return entity instanceof Neritantan;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (held == null) {
            if (rest > 0) {
                rest--;
                return;
            }
            for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(1.0, 0.5, 1.0), this::prey)) {
                snap(level, near);
                return;
            }
            return;
        }
        holding++;
        LivingEntity prey = held;
        if (!prey.isAlive() || prey.level() != level || holding > HOLD || struck >= SPIT || prey.distanceToSqr(this) > 9.0 || !prey(prey)) {
            release();
            return;
        }
        // Held fast in the maw: drawn to its middle, no jumping out.
        Vec3 pull = this.position().subtract(prey.position()).multiply(0.3, 0.0, 0.3);
        prey.setDeltaMovement(pull.x, Math.min(prey.getDeltaMovement().y, 0.0), pull.z);
        prey.syncVelocity = true;
        if (holding % 20 == 0) {
            act("attack");
            prey.hurtServer(level, this.damageSources().mobAttack(this), 2.0F);
        }
    }

    private void snap(ServerLevel level, LivingEntity prey) {
        this.entityData.set(OPEN, true);
        act("special");
        specialSound(1.5F);
        this.getLookControl().setLookAt(prey);
        held = prey;
        holding = 0;
        struck = 0.0F;
        this.doHurtTarget(level, prey);
    }

    private void release() {
        held = null;
        holding = 0;
        struck = 0.0F;
        rest = 100;
        this.entityData.set(OPEN, false);
    }
}
