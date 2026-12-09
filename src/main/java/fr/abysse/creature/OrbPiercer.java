package fr.abysse.creature;

import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.animation.object.PlayState;
import java.util.EnumSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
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
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Orb Piercer (boss of layer 4, the Goblet of Giants): a great orb of armour bristling with venomous
 * spines, rolling on four short claws, with one wide eye that reads its prey. It keeps 7–11 blocks
 * away and every 5 s raises its spines and looses a volley of four, aimed where the prey is going,
 * not where it stands. It sees blows and arrows coming: it leaps aside from a projectile flying at
 * it, or from a prey within reach who faces it with a weapon ready (once every 2 s). Whoever
 * strikes it bare-handed or with a blade is pricked by its spines (poison). After a volley its
 * spines must grow back: for 2.5 s it cannot dodge and its body is open (+30 % damage).
 */
public class OrbPiercer extends AbyssBoss {
    private static final RawAnimation DODGE = RawAnimation.begin().thenPlay("dodge");
    private static final int VOLLEY_EVERY = 100;
    private static final int SPENT = 50;

    private int volleyIn = 60;
    private int firing;
    private int spent;
    private int dodgeCooldown;
    private int ramCooldown;
    private Vec3 lastTarget = Vec3.ZERO;
    private Vec3 targetVelocity = Vec3.ZERO;

    public OrbPiercer(EntityType<? extends OrbPiercer> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 200.0)
                .add(Attributes.MOVEMENT_SPEED, 0.24)
                .add(Attributes.ATTACK_DAMAGE, 8.0)
                .add(Attributes.ARMOR, 6.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 48.0);
    }

    @Override
    public String creature() {
        return "orb_piercer";
    }

    @Override
    public int layer() {
        return 4;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        super.registerControllers(controllers);
        controllers.add(new AnimationController<OrbPiercer>("evade", 2, test -> PlayState.STOP).triggerableAnim("dodge", DODGE));
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new PiercerGoal());
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        boolean hurt = super.hurtServer(level, source, spent > 0 ? damage * 1.3F : damage);
        if (hurt && source.isDirect() && source.getEntity() instanceof LivingEntity attacker && attacker != this
                && attacker.distanceToSqr(this) < 16.0) {
            // Struck at close range: the spines prick back.
            attacker.hurtServer(level, this.damageSources().thorns(this), 1.0F);
            attacker.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0), this);
        }
        return hurt;
    }

    /** Leaps aside, across the line from the threat. */
    private void dodge(Vec3 threat) {
        Vec3 line = threat.subtract(this.position()).multiply(1, 0, 1);
        Vec3 side = line.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : new Vec3(-line.z, 0, line.x).normalize();
        if (this.getRandom().nextBoolean()) {
            side = side.scale(-1.0);
        }
        // Not towards a drop: try the other side first if that one has no floor.
        Vec3 landing = this.position().add(side.scale(3.0));
        if (this.level().getBlockState(net.minecraft.core.BlockPos.containing(landing.x, this.getY() - 0.5, landing.z)).isAir()) {
            side = side.scale(-1.0);
        }
        this.setDeltaMovement(side.x * 0.9, 0.35, side.z * 0.9);
        this.triggerAnim("evade", "dodge");
        this.playSound(CreatureSounds.get(creature(), CreatureSounds.Kind.AMBIENT), 1.0F, 1.4F);
        dodgeCooldown = 40;
    }

    /** Whether something is about to hit it: a projectile flying at it, or a prey in reach ready to strike. */
    private Vec3 threat(ServerLevel level, LivingEntity target) {
        for (Projectile projectile : level.getEntitiesOfClass(Projectile.class, this.getBoundingBox().inflate(6.0),
                p -> p.getOwner() != this && !(p.getOwner() instanceof AbyssCreature))) {
            Vec3 motion = projectile.getDeltaMovement();
            Vec3 towards = this.position().add(0, this.getBbHeight() / 2.0, 0).subtract(projectile.position());
            if (motion.lengthSqr() > 0.04 && motion.normalize().dot(towards.normalize()) > 0.9) {
                return projectile.position();
            }
        }
        if (target instanceof Player player && player.distanceToSqr(this) < 20.0 && player.getAttackStrengthScale(0.5F) > 0.9F) {
            Vec3 towards = this.position().add(0, this.getBbHeight() / 2.0, 0).subtract(player.getEyePosition()).normalize();
            if (player.getLookAngle().dot(towards) > 0.95) {
                return player.position();
            }
        }
        return null;
    }

    /** Keeps its distance, fires volleys that lead the prey, dodges, rams whoever comes too close. */
    private final class PiercerGoal extends Goal {
        PiercerGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = getTarget();
            return target != null && target.isAlive();
        }

        @Override
        public void start() {
            lastTarget = getTarget().position();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target == null || !(level() instanceof ServerLevel level)) {
                return;
            }
            // How the prey moves (players move themselves: read it from their positions).
            targetVelocity = targetVelocity.scale(0.6).add(target.position().subtract(lastTarget).scale(0.4));
            lastTarget = target.position();
            getLookControl().setLookAt(target, 30.0F, 30.0F);
            if (dodgeCooldown > 0) {
                dodgeCooldown--;
            }
            if (ramCooldown > 0) {
                ramCooldown--;
            }
            if (spent > 0) {
                spent--;
            } else if (dodgeCooldown == 0 && onGround()) {
                Vec3 threat = threat(level, target);
                if (threat != null) {
                    dodge(threat);
                    return;
                }
            }
            if (firing > 0) {
                firing--;
                getNavigation().stop();
                // Spines loosed one after the other at the end of the wind-up.
                if (firing < 12 && firing % 3 == 0 && hasLineOfSight(target)) {
                    double distance = distanceTo(target);
                    double ticks = distance / 1.6;
                    Vec3 lead = target.getEyePosition().add(targetVelocity.scale(ticks)).add(0, -0.3, 0);
                    CreatureProjectile.throwAt(OrbPiercer.this, lead, Items.PRISMARINE_SHARD, 1.6F, 2.0F);
                    playSound(CreatureSounds.get(creature(), CreatureSounds.Kind.ATTACK), 1.5F, 1.2F);
                }
                if (firing == 0) {
                    spent = SPENT;
                }
                return;
            }
            double distance = distanceTo(target);
            if (--volleyIn <= 0 && hasLineOfSight(target) && distance < 24.0) {
                volleyIn = VOLLEY_EVERY;
                firing = 24;
                act("special");
                specialSound(2.0F);
                return;
            }
            if (distance < 2.8 && ramCooldown == 0) {
                // Too close: it rolls into the prey.
                doHurtTarget(level, target);
                ramCooldown = 30;
            }
            if (distance > 11.0) {
                getNavigation().moveTo(target, 1.0);
            } else if (distance < 7.0) {
                Vec3 away = position().subtract(target.position()).multiply(1, 0, 1);
                if (away.lengthSqr() > 0.01) {
                    Vec3 to = position().add(away.normalize().scale(4.0));
                    getNavigation().moveTo(to.x, to.y, to.z, 1.1);
                }
            } else {
                getNavigation().stop();
            }
        }
    }
}
