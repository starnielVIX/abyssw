package fr.abysse.creature;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Prismscale (layer 6, the ruined city): a low lizard whose back is a bed of violet crystal. Curled
 * up among the crystals that grow through the ruins it is one more cluster: still, silent, no
 * shadow. It wakes when a walker comes within 4 blocks (2 for one who creeps by, crouching) or
 * strikes it, and its first bite from hiding is half again as hard. Its crystals turn shots: arrows
 * and other projectiles glance off and fly back at whoever shot them. Struck in melee, splinters
 * fly from its back (2 to everyone within 2.5 blocks, once a second). Left alone for 15 s it curls up
 * again.
 */
public class Prismscale extends AbyssCreature implements Enemy {
    private static final EntityDataAccessor<Boolean> AWAKE = SynchedEntityData.defineId(Prismscale.class, EntityDataSerializers.BOOLEAN);
    private static final int SETTLE = 300;
    private static final ProjectileDeflection TURN_BACK = (projectile, entity, random, power) -> {
        Entity shooter = projectile.getOwner();
        double speed = Math.max(0.6, projectile.getDeltaMovement().length() * 0.8);
        if (shooter != null && entity != null && shooter.level() == entity.level() && shooter.distanceToSqr(entity) < 64.0 * 64.0) {
            Vec3 at = shooter.getEyePosition().subtract(projectile.position()).normalize().scale(speed);
            projectile.setDeltaMovement(at);
            projectile.needsSync = true;
        } else {
            ProjectileDeflection.REVERSE.deflect(projectile, entity, random, power);
        }
        if (entity != null) {
            entity.level().playSound(null, entity, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 1.2F, 1.4F);
        }
    };

    private int quiet;
    private int splinterCooldown;
    private boolean ambush = true;

    public Prismscale(EntityType<? extends Prismscale> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.ATTACK_DAMAGE, 7.0)
                .add(Attributes.ARMOR, 10.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.6)
                .add(Attributes.FOLLOW_RANGE, 20.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(AWAKE, false);
    }

    @Override
    public String creature() {
        return "prismscale";
    }

    private boolean awake() {
        return this.entityData.get(AWAKE);
    }

    @Override
    protected boolean moving(boolean walking) {
        return walking && awake();
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2, true));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 5, true, false,
                (target, level) -> awake() || target.distanceToSqr(this) < (target.isCrouching() ? 4.0 : 16.0)));
    }

    @Override
    public ProjectileDeflection deflection(Projectile projectile) {
        return TURN_BACK;
    }

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        // A cluster of crystal makes no sound.
        return awake() ? super.getAmbientSound() : null;
    }

    @Override
    public boolean isPushable() {
        return awake() && super.isPushable();
    }

    @Override
    public void travel(Vec3 input) {
        super.travel(awake() ? input : Vec3.ZERO);
    }

    private void wake() {
        if (!awake()) {
            this.entityData.set(AWAKE, true);
            act("special");
            specialSound(1.4F);
        }
        quiet = 0;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        boolean hurt = super.hurtServer(level, source, damage);
        if (hurt && this.isAlive()) {
            wake();
            ambush = false;
            if (splinterCooldown == 0 && source.getDirectEntity() instanceof LivingEntity && source.getDirectEntity() != this) {
                splinter(level);
            }
        }
        return hurt;
    }

    /** Splinters fly from its back at everyone close. */
    private void splinter(ServerLevel level) {
        splinterCooldown = 20;
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.AMETHYST_CLUSTER.defaultBlockState()),
                this.getX(), this.getY() + 0.6, this.getZ(), 30, 0.8, 0.4, 0.8, 0.15);
        this.playSound(SoundEvents.AMETHYST_CLUSTER_BREAK, 1.2F, 0.8F);
        for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(2.5),
                e -> e != this && !(e instanceof Prismscale) && e.isAlive())) {
            if (near instanceof Player player && (player.isCreative() || player.isSpectator())) {
                continue;
            }
            near.hurtServer(level, this.damageSources().thorns(this), 2.0F);
        }
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        if (!ambush) {
            return super.doHurtTarget(level, target);
        }
        // The first bite from hiding.
        ambush = false;
        act("attack");
        boolean hit = target.hurtServer(level, this.damageSources().mobAttack(this), (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.5F);
        if (hit) {
            this.playSound(CreatureSounds.get(creature(), CreatureSounds.Kind.ATTACK), 1.2F, this.getVoicePitch());
        }
        return hit;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (splinterCooldown > 0) {
            splinterCooldown--;
        }
        LivingEntity target = this.getTarget();
        if (target != null && target.isAlive() && target.distanceToSqr(this) < 256.0) {
            wake();
        } else if (awake() && ++quiet > SETTLE) {
            // Nobody about: it curls up among the crystals again.
            this.entityData.set(AWAKE, false);
            this.setTarget(null);
            this.getNavigation().stop();
            ambush = true;
            quiet = 0;
        }
    }
}
