package fr.abysse.creature;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Mirage Weaver (layer 7): a veiled figure of many thin arms trailing pale threads, drifting a hand
 * above the ground. It keeps 8–12 blocks from its prey and throws shards of shadow (4). Every 12 s it
 * weaves two copies of itself around the prey: they look the same and come at the prey, but their
 * blows do nothing and one blow undoes them (they also fade after 20 s). Every 15 s the threads
 * draw darkness over everyone within 16 blocks (4 s). Struck, the true weaver trades places with
 * one of its copies if one is left.
 */
public class MirageWeaver extends AbyssCreature implements Enemy {
    private static final EntityDataAccessor<Boolean> ILLUSION = SynchedEntityData.defineId(MirageWeaver.class, EntityDataSerializers.BOOLEAN);
    private static final int ILLUSION_LIFE = 400;

    private int weaveIn = 100;
    private int veilIn = 160;
    private int shootIn = 40;
    private int life;

    public MirageWeaver(EntityType<? extends MirageWeaver> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 36.0)
                .add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.ARMOR, 2.0)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(ILLUSION, false);
    }

    @Override
    public String creature() {
        return "mirage_weaver";
    }

    boolean illusion() {
        return this.entityData.get(ILLUSION);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(6, new RandomStrollGoal(this, 0.6, 100) {
            @Override
            public boolean canUse() {
                // While it hunts, it places itself.
                return MirageWeaver.this.getTarget() == null && super.canUse();
            }
        });
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (illusion()) {
            // A copy comes undone at the first touch of a hand or a shot (not by the shards of its
            // own kind); a fall, a wall or the weather leave it whole.
            if (source.getEntity() != null && !(source.getEntity() instanceof MirageWeaver)) {
                vanish(level);
            }
            return false;
        }
        boolean hurt = super.hurtServer(level, source, damage);
        if (hurt && this.isAlive() && source.getEntity() instanceof LivingEntity) {
            List<MirageWeaver> copies = copies(level);
            if (!copies.isEmpty()) {
                // The true one slips into a copy's place.
                MirageWeaver copy = copies.get(this.random.nextInt(copies.size()));
                Vec3 here = this.position();
                this.teleportTo(copy.getX(), copy.getY(), copy.getZ());
                copy.teleportTo(here.x, here.y, here.z);
                this.playSound(SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.0F, 1.0F);
            }
        }
        return hurt;
    }

    private void vanish(ServerLevel level) {
        level.sendParticles(ParticleTypes.POOF, this.getX(), this.getY() + 1.0, this.getZ(), 16, 0.4, 0.6, 0.4, 0.02);
        this.playSound(SoundEvents.ILLUSIONER_MIRROR_MOVE, 0.8F, 1.6F);
        this.discard();
    }

    private List<MirageWeaver> copies(ServerLevel level) {
        return level.getEntitiesOfClass(MirageWeaver.class, this.getBoundingBox().inflate(24.0), w -> w.illusion() && w.isAlive());
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        if (illusion()) {
            // Its blows are nothing but air.
            act("attack");
            this.playSound(CreatureSounds.get(creature(), CreatureSounds.Kind.ATTACK), 0.8F, 1.4F);
            return false;
        }
        return super.doHurtTarget(level, target);
    }

    @Override
    protected boolean shouldDropLoot(ServerLevel level) {
        return !illusion() && super.shouldDropLoot(level);
    }

    /** Two copies of itself, around the prey. */
    private void weave(ServerLevel level, LivingEntity prey) {
        act("special");
        specialSound(1.6F);
        int made = 0;
        for (int attempt = 0; attempt < 16 && made < 2; attempt++) {
            double angle = this.random.nextDouble() * Math.PI * 2.0;
            double r = 4.0 + this.random.nextDouble() * 3.0;
            BlockPos pos = BlockPos.containing(prey.getX() + Math.cos(angle) * r, prey.getY(), prey.getZ() + Math.sin(angle) * r);
            if (!standable(level, pos)) {
                continue;
            }
            MirageWeaver copy = AbyssCreatures.MIRAGE_WEAVER.get().create(level, EntitySpawnReason.MOB_SUMMONED);
            if (copy == null) {
                return;
            }
            copy.entityData.set(ILLUSION, true);
            copy.setHealth(copy.getMaxHealth() * this.getHealth() / this.getMaxHealth());
            copy.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, this.random.nextFloat() * 360.0F, 0.0F);
            copy.setTarget(prey);
            level.addFreshEntity(copy);
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, copy.getX(), copy.getY() + 1.0, copy.getZ(), 20, 0.3, 0.6, 0.3, 0.05);
            made++;
        }
    }

    private static boolean standable(ServerLevel level, BlockPos feet) {
        return level.getBlockState(feet).isAir() && level.getBlockState(feet.above()).isAir()
                && level.getBlockState(feet.below()).isSolid();
    }

    /** A place to stand away from the prey: straight back first, then turning aside, never off an edge. */
    private @Nullable BlockPos retreat(ServerLevel level, LivingEntity prey) {
        Vec3 away = this.position().subtract(prey.position()).multiply(1, 0, 1);
        away = away.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : away.normalize();
        for (int turn : new int[] {0, 40, -40, 80, -80, 120, -120}) {
            Vec3 dir = away.yRot((float) Math.toRadians(turn));
            for (double step : new double[] {5.0, 3.0}) {
                Vec3 at = this.position().add(dir.scale(step));
                if (at.distanceToSqr(prey.position()) <= this.distanceToSqr(prey)) {
                    continue;
                }
                BlockPos feet = BlockPos.containing(at);
                for (BlockPos pos : new BlockPos[] {feet, feet.above(), feet.below()}) {
                    if (standable(level, pos)) {
                        return pos;
                    }
                }
            }
        }
        return null;
    }

    /** Darkness drawn over everyone near. */
    private void veil(ServerLevel level) {
        specialSound(2.0F);
        for (ServerPlayer player : level.players()) {
            if (!player.isCreative() && !player.isSpectator() && player.distanceToSqr(this) < 16.0 * 16.0) {
                player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0), this);
            }
        }
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (this.tickCount % 4 == 0) {
            level.sendParticles(ParticleTypes.WHITE_ASH, this.getX(), this.getY() + 1.2, this.getZ(), 1, 0.3, 0.5, 0.3, 0.0);
        }
        LivingEntity target = this.getTarget();
        if (illusion()) {
            if (++life > ILLUSION_LIFE || target == null || !target.isAlive()) {
                vanish(level);
                return;
            }
            // A copy comes straight at the prey.
            this.getLookControl().setLookAt(target, 30.0F, 30.0F);
            if (this.distanceToSqr(target) < 3.0) {
                if (this.tickCount % 20 == 0) {
                    doHurtTarget(level, target);
                }
            } else if (this.tickCount % 10 == 0) {
                this.getNavigation().moveTo(target, 1.1);
            }
            return;
        }
        if (target == null || !target.isAlive() || (target instanceof Player player && (player.isCreative() || player.isSpectator()))) {
            return;
        }
        this.getLookControl().setLookAt(target, 30.0F, 30.0F);
        double distance = this.distanceTo(target);
        if (this.tickCount % 10 == 0) {
            if (distance < 8.0) {
                // Back away, keeping its distance; cornered, it stands and shoots.
                BlockPos to = retreat(level, target);
                if (to != null) {
                    this.getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, 1.1);
                } else {
                    this.getNavigation().stop();
                }
            } else if (distance > 12.0) {
                this.getNavigation().moveTo(target, 1.0);
            } else {
                this.getNavigation().stop();
            }
        }
        if (--shootIn <= 0 && distance < 20.0 && this.hasLineOfSight(target)) {
            shootIn = 40 + this.random.nextInt(20);
            act("attack");
            CreatureProjectile.throwAt(this, target, Items.ECHO_SHARD, 1.3F, 3.0F);
            this.playSound(CreatureSounds.get(creature(), CreatureSounds.Kind.ATTACK), 1.0F, this.getVoicePitch());
        }
        if (--weaveIn <= 0 && distance < 20.0) {
            weaveIn = 240;
            weave(level, target);
        }
        if (--veilIn <= 0 && distance < 16.0) {
            veilIn = 300;
            veil(level);
        }
    }

    @Override
    public boolean removeWhenFarAway(double distanceSqr) {
        return true;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("illusion", illusion());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.entityData.set(ILLUSION, input.getBooleanOr("illusion", false));
    }
}
