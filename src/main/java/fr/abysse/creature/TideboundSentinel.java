package fr.abysse.creature;

import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.animation.object.PlayState;
import fr.abysse.Abysse;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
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
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Tidebound Sentinel (boss of layer 5, around the Ido Front): a hulking crab-like warden whose shell
 * is grown over with the wreckage of the sea, two great claws and one lantern eye. It climbs out of
 * the Sea of Corpses onto the ledges and the walkway. Its shell faces forward: blows and shots that
 * come from in front of it do only 40 %, so it must be flanked. Every 10 s it rears and slams the
 * ground: everyone standing within 9 blocks is crushed (7) and slowed; a walker in the air at that
 * moment (a jump) is spared. Within 2.5 blocks it seizes its prey in a claw for 2 s (3 a second),
 * let go after 10 damage. Its blows never throw anyone (the fight is on a walkway over the sea).
 * Under half its health it calls three gravefins from the water below.
 */
public class TideboundSentinel extends AbyssBoss {
    /** Its blows: no knockback. */
    static final ResourceKey<DamageType> CRUSHED = ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "crushed"));
    private static final RawAnimation SLAM = RawAnimation.begin().thenPlay("slam");
    private static final int SLAM_EVERY = 200;
    private static final int REAR = 20;
    private static final double SLAM_REACH = 9.0;
    private static final int HOLD = 40;
    private static final float FREE = 10.0F;

    private int slamIn = 120;
    private int rearing;
    private int grabCooldown = 60;
    private @Nullable LivingEntity held;
    private int holding;
    private float struck;
    private boolean called;

    public TideboundSentinel(EntityType<? extends TideboundSentinel> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 260.0)
                .add(Attributes.MOVEMENT_SPEED, 0.2)
                .add(Attributes.ATTACK_DAMAGE, 9.0)
                .add(Attributes.ARMOR, 8.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 48.0)
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    public String creature() {
        return "tidebound_sentinel";
    }

    @Override
    public int layer() {
        return 5;
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        super.registerControllers(controllers);
        controllers.add(new AnimationController<TideboundSentinel>("slam", 2, test -> PlayState.STOP).triggerableAnim("slam", SLAM));
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new SentinelGoal());
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    private DamageSource crushed() {
        return this.damageSources().source(CRUSHED, this);
    }

    /** Whether something at this position is in front of the shell (within 60° of where it faces). */
    private boolean inFront(Vec3 from) {
        Vec3 to = from.subtract(this.position()).multiply(1, 0, 1);
        if (to.lengthSqr() < 0.01) {
            return false;
        }
        Vec3 facing = Vec3.directionFromRotation(0.0F, this.yBodyRot);
        return facing.dot(to.normalize()) > 0.5;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        Vec3 from = source.getSourcePosition();
        boolean shell = from != null && !source.is(DamageTypes.GENERIC_KILL) && inFront(from);
        if (shell) {
            level.sendParticles(ParticleTypes.CRIT, this.getX(), this.getY() + 1.5, this.getZ(), 6, 0.6, 0.4, 0.6, 0.1);
        }
        boolean hurt = super.hurtServer(level, source, shell ? damage * 0.4F : damage);
        if (hurt && held != null) {
            struck += damage;
        }
        return hurt;
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        act("attack");
        boolean hit = target.hurtServer(level, crushed(), (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE));
        if (hit) {
            this.playSound(CreatureSounds.get(creature(), CreatureSounds.Kind.ATTACK), 1.0F, this.getVoicePitch());
        }
        return hit;
    }

    private void slam(ServerLevel level) {
        this.playSound(CreatureSounds.get(creature(), CreatureSounds.Kind.ATTACK), 2.5F, 0.6F);
        for (int i = 0; i < 24; i++) {
            double a = Math.PI * 2.0 * i / 24.0;
            for (double r = 2.0; r <= SLAM_REACH; r += 2.5) {
                level.sendParticles(ParticleTypes.SPLASH, this.getX() + Math.cos(a) * r, this.getY() + 0.2, this.getZ() + Math.sin(a) * r, 3, 0.2, 0.1, 0.2, 0.1);
            }
        }
        level.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY() + 0.3, this.getZ(), 1, 0, 0, 0, 0);
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(SLAM_REACH, 3.0, SLAM_REACH),
                e -> e != this && !(e instanceof AbyssCreature) && e.onGround() && e.distanceToSqr(this) < SLAM_REACH * SLAM_REACH)) {
            if (living instanceof Player player && (player.isCreative() || player.isSpectator())) {
                continue;
            }
            living.hurtServer(level, crushed(), 7.0F);
            living.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1), this);
        }
    }

    /** Three gravefins come up from the water below, once. */
    private void callTheSea(ServerLevel level) {
        called = true;
        specialSound(2.5F);
        int spawned = 0;
        for (int attempt = 0; attempt < 40 && spawned < 3; attempt++) {
            BlockPos pos = this.blockPosition().offset(this.random.nextInt(25) - 12, -2 - this.random.nextInt(14), this.random.nextInt(25) - 12);
            if (level.getFluidState(pos).isEmpty() || level.getFluidState(pos.above()).isEmpty()) {
                continue;
            }
            Gravefin fin = AbyssCreatures.GRAVEFIN.get().create(level, EntitySpawnReason.MOB_SUMMONED);
            if (fin != null) {
                fin.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, this.random.nextFloat() * 360.0F, 0.0F);
                level.addFreshEntity(fin);
                spawned++;
            }
        }
    }

    private void letGo() {
        held = null;
        holding = 0;
        struck = 0.0F;
        grabCooldown = 120;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (!called && this.getHealth() < this.getMaxHealth() / 2.0F) {
            callTheSea(level);
        }
        if (held != null) {
            LivingEntity prey = held;
            holding++;
            if (!prey.isAlive() || holding > HOLD || struck >= FREE || prey.distanceToSqr(this) > 25.0
                    || (prey instanceof Player player && (player.isCreative() || player.isSpectator()))) {
                letGo();
                return;
            }
            // Held up in the claw, in front of the shell.
            Vec3 claw = this.position().add(Vec3.directionFromRotation(0.0F, this.yBodyRot).scale(1.8)).add(0, 0.6, 0);
            Vec3 pull = claw.subtract(prey.position()).scale(0.4);
            prey.setDeltaMovement(pull.length() > 0.5 ? pull.normalize().scale(0.5) : pull);
            prey.syncVelocity = true;
            prey.resetFallDistance();
            if (holding % 7 == 0) {
                prey.hurtServer(level, crushed(), 1.0F);
            }
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("called", called);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        called = input.getBooleanOr("called", false);
    }

    /** Walks at its prey, rears and slams every 10 s, seizes whoever comes within reach. */
    private final class SentinelGoal extends Goal {
        private int attackCooldown;

        SentinelGoal() {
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
        public void tick() {
            LivingEntity target = getTarget();
            if (target == null || !(level() instanceof ServerLevel level)) {
                return;
            }
            // A heavy shell turns slowly: quick feet can get round it.
            getLookControl().setLookAt(target, 8.0F, 20.0F);
            if (attackCooldown > 0) {
                attackCooldown--;
            }
            if (grabCooldown > 0) {
                grabCooldown--;
            }
            if (rearing > 0) {
                getNavigation().stop();
                if (--rearing == 0) {
                    slam(level);
                }
                return;
            }
            if (--slamIn <= 0 && distanceTo(target) < SLAM_REACH + 3.0) {
                slamIn = SLAM_EVERY;
                rearing = REAR;
                triggerAnim("slam", "slam");
                specialSound(2.0F);
                return;
            }
            if (held != null) {
                getNavigation().stop();
                return;
            }
            double distance = distanceTo(target);
            if (distance < 2.5 + getBbWidth() / 2.0 && grabCooldown == 0 && target instanceof Player) {
                held = target;
                holding = 0;
                struck = 0.0F;
                act("special");
                return;
            }
            if (distance < 2.0 + getBbWidth() / 2.0) {
                getNavigation().stop();
                if (attackCooldown == 0) {
                    doHurtTarget(level, target);
                    attackCooldown = 30;
                }
            } else {
                getNavigation().moveTo(target, 1.0);
            }
        }
    }
}
