package fr.abysse.creature;

import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.animation.object.PlayState;
import java.util.EnumSet;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Turbinid Dragon (boss of layer 6, the ruined city): a long-necked four-legged dragon carrying a
 * great spiral shell, like a turban snail's, on its back, its throat full of wind. The shell covers
 * it from behind: blows from its back do only 35 %; it must be faced. Every 15 s it rears and its
 * shell spins: for 3 s the air turns around it and drags everyone within 14 blocks towards it (a
 * sprint gets away), then the gale bursts: 9 and slowness to everyone within 5 blocks. Every 8 s it
 * lowers its head at a prey 6–20 blocks away and charges in a straight line (10 damage); if it runs
 * into a wall it is stunned for 2 s and takes half again as much damage. Under a third of its health
 * it is frantic: faster, and both attacks come sooner. It never breaks blocks.
 */
public class TurbinidDragon extends AbyssBoss {
    private static final RawAnimation CHARGE = RawAnimation.begin().thenPlay("charge");
    private static final double PULL_REACH = 14.0;
    private static final double BLAST_REACH = 5.0;
    private static final int PULL = 60;
    private static final int WINDUP = 20;
    private static final int DASH = 25;
    private static final int STUN = 40;

    private int vortexIn = 160;
    private int chargeIn = 100;
    private int pulling;
    private int windup;
    private int dashing;
    private int stunned;
    private Vec3 heading = Vec3.ZERO;
    private boolean struckThisCharge;

    public TurbinidDragon(EntityType<? extends TurbinidDragon> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 300.0)
                .add(Attributes.MOVEMENT_SPEED, 0.22)
                .add(Attributes.ATTACK_DAMAGE, 10.0)
                .add(Attributes.ARMOR, 10.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 48.0)
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    public String creature() {
        return "turbinid_dragon";
    }

    @Override
    public int layer() {
        return 6;
    }

    private boolean frantic() {
        return this.getHealth() < this.getMaxHealth() / 3.0F;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        super.registerControllers(controllers);
        controllers.add(new AnimationController<TurbinidDragon>("charge", 2, test -> PlayState.STOP).triggerableAnim("charge", CHARGE));
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new DragonGoal());
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    /** Whether something at this position is behind the shell (more than about 110° from where it faces). */
    private boolean behind(Vec3 from) {
        Vec3 to = from.subtract(this.position()).multiply(1, 0, 1);
        if (to.lengthSqr() < 0.01) {
            return false;
        }
        Vec3 facing = Vec3.directionFromRotation(0.0F, this.yBodyRot);
        return facing.dot(to.normalize()) < -0.3;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        Vec3 from = source.getSourcePosition();
        boolean shell = from != null && !source.is(DamageTypes.GENERIC_KILL) && behind(from);
        if (shell) {
            level.sendParticles(ParticleTypes.CRIT, this.getX(), this.getY() + 2.0, this.getZ(), 6, 0.8, 0.4, 0.8, 0.1);
            damage *= 0.35F;
        } else if (stunned > 0) {
            damage *= 1.5F;
        }
        return super.hurtServer(level, source, damage);
    }

    private boolean prey(LivingEntity living) {
        if (living == this || living instanceof AbyssCreature || !living.isAlive()) {
            return false;
        }
        return !(living instanceof Player player) || (!player.isCreative() && !player.isSpectator());
    }

    /** The air turns around it and drags everyone near towards it. */
    private void pull(ServerLevel level) {
        double a = this.tickCount * 0.6;
        for (int arm = 0; arm < 3; arm++) {
            double r = 2.0 + (pulling % 20) * 0.6;
            double angle = a + arm * Math.PI * 2.0 / 3.0;
            level.sendParticles(ParticleTypes.CLOUD, this.getX() + Math.cos(angle) * r, this.getY() + 0.8, this.getZ() + Math.sin(angle) * r,
                    1, 0.1, 0.3, 0.1, 0.0);
        }
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(PULL_REACH, 4.0, PULL_REACH), this::prey)) {
            Vec3 to = this.position().subtract(living.position()).multiply(1, 0, 1);
            double distance = to.length();
            if (distance > PULL_REACH || distance < 1.5) {
                continue;
            }
            Vec3 drag = to.normalize().scale(0.09);
            living.setDeltaMovement(living.getDeltaMovement().add(drag));
            living.syncVelocity = true;
        }
    }

    /** The gale bursts out of the shell. */
    private void blast(ServerLevel level) {
        this.playSound(CreatureSounds.get(creature(), CreatureSounds.Kind.ATTACK), 2.5F, 0.6F);
        level.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY() + 1.0, this.getZ(), 3, 1.5, 0.5, 1.5, 0.0);
        level.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 1.0, this.getZ(), 60, 3.0, 0.6, 3.0, 0.2);
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(BLAST_REACH, 3.0, BLAST_REACH), this::prey)) {
            if (living.distanceToSqr(this) < (BLAST_REACH + 1.5) * (BLAST_REACH + 1.5)) {
                living.hurtServer(level, this.damageSources().source(TideboundSentinel.CRUSHED, this), 9.0F);
                living.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1), this);
            }
        }
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (frantic() && this.tickCount % 10 == 0) {
            level.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 2.2, this.getZ(), 2, 0.6, 0.3, 0.6, 0.02);
        }
    }

    /** Walks at its prey, bites, spins up the gale and charges. */
    private final class DragonGoal extends Goal {
        private int biteCooldown;

        DragonGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = getTarget();
            return target != null && target.isAlive();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void stop() {
            pulling = 0;
            windup = 0;
            dashing = 0;
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target == null || !(level() instanceof ServerLevel level)) {
                return;
            }
            if (biteCooldown > 0) {
                biteCooldown--;
            }
            if (stunned > 0) {
                // Dazed after running into a wall.
                stunned--;
                getNavigation().stop();
                if (stunned % 8 == 0) {
                    level.sendParticles(ParticleTypes.CRIT, getX(), getY() + 2.6, getZ(), 4, 0.4, 0.1, 0.4, 0.0);
                }
                return;
            }
            if (pulling > 0) {
                getNavigation().stop();
                pull(level);
                if (--pulling == 0) {
                    blast(level);
                }
                return;
            }
            if (windup > 0) {
                getNavigation().stop();
                getLookControl().setLookAt(target, 30.0F, 30.0F);
                if (--windup == 0) {
                    Vec3 to = target.position().subtract(position()).multiply(1, 0, 1);
                    heading = to.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0.0F, yBodyRot) : to.normalize();
                    dashing = DASH;
                    struckThisCharge = false;
                    playSound(CreatureSounds.get(creature(), CreatureSounds.Kind.SPECIAL), 2.0F, 1.3F);
                }
                return;
            }
            if (dashing > 0) {
                dash(level);
                return;
            }
            getLookControl().setLookAt(target, 20.0F, 20.0F);
            double distance = distanceTo(target);
            vortexIn--;
            chargeIn--;
            if (vortexIn <= 0 && distance < PULL_REACH) {
                vortexIn = frantic() ? 200 : 300;
                pulling = PULL;
                act("special");
                specialSound(2.5F);
                return;
            }
            if (chargeIn <= 0 && distance > 6.0 && distance < 20.0 && hasLineOfSight(target)) {
                chargeIn = frantic() ? 100 : 160;
                windup = WINDUP;
                triggerAnim("charge", "charge");
                return;
            }
            if (distance < 2.2 + getBbWidth() / 2.0) {
                getNavigation().stop();
                if (biteCooldown == 0) {
                    doHurtTarget(level, target);
                    biteCooldown = frantic() ? 18 : 26;
                }
            } else if (distance < 8.0) {
                // Close by, it walks straight at its prey: a path for so broad a body often fails among the rubble.
                getNavigation().stop();
                getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), frantic() ? 1.35 : 1.0);
            } else {
                getNavigation().moveTo(target, frantic() ? 1.35 : 1.0);
            }
        }

        /** The charge: straight ahead, whoever is in the way is struck, a wall stuns it. */
        private void dash(ServerLevel level) {
            dashing--;
            setYRot((float) (Math.atan2(heading.z, heading.x) * (180.0 / Math.PI)) - 90.0F);
            yBodyRot = getYRot();
            yHeadRot = getYRot();
            setDeltaMovement(heading.x * 0.8, getDeltaMovement().y, heading.z * 0.8);
            if (tickCount % 2 == 0) {
                level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.3, getZ(), 3, 0.8, 0.1, 0.8, 0.02);
            }
            if (!struckThisCharge) {
                for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.6), TurbinidDragon.this::prey)) {
                    act("attack");
                    living.hurtServer(level, damageSources().mobAttack(TurbinidDragon.this), 10.0F);
                    struckThisCharge = true;
                }
            }
            if (horizontalCollision && dashing < DASH - 2) {
                dashing = 0;
                stunned = STUN;
                setDeltaMovement(Vec3.ZERO);
                playSound(CreatureSounds.get(creature(), CreatureSounds.Kind.HURT), 2.0F, 0.6F);
                level.sendParticles(ParticleTypes.EXPLOSION, getX() + heading.x * 1.5, getY() + 1.0, getZ() + heading.z * 1.5, 1, 0, 0, 0, 0);
            }
        }
    }
}
