package fr.abysse.creature;

import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.animation.object.PlayState;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;

/**
 * Crimson Splitjaw (boss of layer 3, the Great Fault): a long crimson serpent that swims through
 * the air of the fault and through its rock alike. Its snout splits into four jaws. It circles its
 * prey and strafes past it with a bite that leaves it bleeding (Wither II, 4 s); close in, it
 * lashes it with its tail (slowness). Every third attack, or when the rock leaves it no room to move, it dives
 * into the nearest wall: the rock hides it (no blow reaches it there), then the wall near the prey
 * trembles and cracks for a second and a half and it bursts out of it, jaws open, at the prey.
 */
public class CrimsonSplitjaw extends AbyssBoss {
    private static final RawAnimation SWEEP = RawAnimation.begin().thenPlay("sweep");

    private enum Mode { CIRCLE, STRAFE, DIVE, UNDER, RUMBLE, EMERGE }

    private Mode mode = Mode.CIRCLE;
    private int timer;
    private int attacks;
    private int sweepCooldown;
    private boolean bitten;
    private double angle;
    private Vec3 line = Vec3.ZERO;
    private Vec3 aim = Vec3.ZERO;
    private @Nullable BlockHitResult wall;
    /** Ticks without moving while circling or strafing: walled in, it goes into the rock. */
    private int stuck;
    private Vec3 last = Vec3.ZERO;

    public CrimsonSplitjaw(EntityType<? extends CrimsonSplitjaw> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl<>(this, 20, true);
        this.setNoGravity(true);
    }

    /**
     * Phase of the fight on the wreck: 1 above 60 % of its health; 2 (bar purple) dives into the rock every second
     * attack and strafes faster; 3 under 25 % (bar white) strikes from the rock every attack and bites harder.
     */
    int phase() {
        float part = this.getHealth() / this.getMaxHealth();
        return part > 0.6F ? 1 : part > 0.25F ? 2 : 3;
    }

    private int shownPhase = 1;

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        int now = phase();
        if (now != shownPhase) {
            shownPhase = now;
            barColor(now == 2 ? net.minecraft.world.BossEvent.BossBarColor.PURPLE : net.minecraft.world.BossEvent.BossBarColor.WHITE);
            specialSound(3.0F);
            level.sendParticles(ParticleTypes.CRIMSON_SPORE, getX(), getY() + 0.7, getZ(), 60, 1.5, 1.0, 1.5, 0.05);
        }
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 170.0)
                .add(Attributes.FLYING_SPEED, 0.65)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 7.0)
                .add(Attributes.ARMOR, 4.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.8)
                .add(Attributes.FOLLOW_RANGE, 64.0);
    }

    @Override
    public String creature() {
        return "crimson_splitjaw";
    }

    @Override
    public int layer() {
        return 3;
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return Flight.navigation(this, level);
    }

    @Override
    protected boolean moving(boolean walking) {
        return true;
    }

    @Override
    public void travel(Vec3 input) {
        this.travelFlying(input, this.getSpeed());
    }

    @Override
    protected void checkFallDamage(double ya, boolean onGround, BlockState onState, BlockPos pos) {
    }

    @Override
    public boolean causeFallDamage(double fallDistance, float damageModifier, DamageSource damageSource) {
        return false;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        super.registerControllers(controllers);
        controllers.add(new AnimationController<CrimsonSplitjaw>("tail", 2, test -> PlayState.STOP).triggerableAnim("sweep", SWEEP));
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(1, new SerpentGoal());
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    private boolean hidden() {
        return mode == Mode.UNDER || mode == Mode.RUMBLE;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (source.is(DamageTypes.IN_WALL) || (hidden() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY))) {
            return false;
        }
        return super.hurtServer(level, source, damage);
    }

    @Override
    public boolean isPushable() {
        return !hidden();
    }

    @Override
    public boolean isPickable() {
        return !hidden() && super.isPickable();
    }

    @Override
    public void tick() {
        // Out of the rock it moves like any flyer; in it (burrowed, or left there by a reload) it passes through.
        if (!this.level().isClientSide()) {
            this.noPhysics = hidden() || mode == Mode.DIVE && timer > 0 && this.isInWall() || mode == Mode.EMERGE && timer < 10
                    || mode == Mode.CIRCLE && this.isInWall();
        }
        super.tick();
    }

    /** The bite of the strafe: bleeding wounds. */
    private void bite(ServerLevel level, LivingEntity target, float scale) {
        if (target.hurtServer(level, this.damageSources().mobAttack(this), (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * scale * (phase() == 3 ? 1.25F : 1.0F))) {
            act("attack");
            this.playSound(CreatureSounds.get(creature(), CreatureSounds.Kind.ATTACK), 2.0F, this.getVoicePitch());
            target.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1), this);
        }
    }

    private void sweep(ServerLevel level, LivingEntity target) {
        this.triggerAnim("tail", "sweep");
        this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 2.0F, 0.6F);
        if (target.hurtServer(level, this.damageSources().mobAttack(this), (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.7F)) {
            // The lash knocks the wind out of the prey rather than throwing it: the fight is on ledges.
            target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 1), this);
        }
        sweepCooldown = 60;
    }

    /** The nearest rock face seen from a point within the given reach, or null. */
    private @Nullable BlockHitResult face(Vec3 from, double reach, double minimum) {
        BlockHitResult best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int i = 0; i < 16; i++) {
            double yaw = i * Math.PI / 8.0 + this.getRandom().nextDouble() * 0.3;
            double pitch = (this.getRandom().nextDouble() - 0.5) * 1.2;
            Vec3 direction = new Vec3(Math.cos(yaw) * Math.cos(pitch), Math.sin(pitch), Math.sin(yaw) * Math.cos(pitch));
            BlockHitResult hit = this.level().clip(new ClipContext(from, from.add(direction.scale(reach)), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, CollisionContext.empty()));
            if (hit.getType() == HitResult.Type.BLOCK) {
                double distance = hit.getLocation().distanceTo(from);
                if (distance >= minimum && distance < bestDistance) {
                    best = hit;
                    bestDistance = distance;
                }
            }
        }
        return best;
    }

    private void crumble(ServerLevel level, BlockHitResult face, int count) {
        BlockPos pos = face.getBlockPos();
        Vec3 at = face.getLocation();
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(pos)), at.x, at.y, at.z, count, 0.6, 0.6, 0.6, 0.15);
    }

    /** Circles, strafes, bites, sweeps; every third attack it goes into the rock and comes out of the wall by the prey. */
    private final class SerpentGoal extends Goal {
        SerpentGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = getTarget();
            return target != null && target.isAlive();
        }

        @Override
        public void stop() {
            if (hidden()) {
                // The prey is gone: the serpent comes back out where it is.
                setInvisible(false);
            }
            mode = Mode.CIRCLE;
            timer = 0;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        private void next(Mode next) {
            mode = next;
            timer = 0;
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target == null || !(level() instanceof ServerLevel level)) {
                return;
            }
            timer++;
            if (sweepCooldown > 0) {
                sweepCooldown--;
            }
            if (!hidden()) {
                getLookControl().setLookAt(target, 30.0F, 30.0F);
                if (sweepCooldown == 0 && distanceToSqr(target) < 12.0) {
                    sweep(level, target);
                }
            }
            if ((mode == Mode.CIRCLE || mode == Mode.STRAFE) && position().distanceToSqr(last) < 0.01) {
                stuck++;
            } else {
                stuck = 0;
            }
            last = position();
            switch (mode) {
                case CIRCLE -> {
                    angle += 0.05;
                    // A circle of 9 blocks round the prey, closer or above it where the rock leaves no room.
                    Vec3 wanted = null;
                    for (double radius : new double[] {9.0, 5.0}) {
                        Vec3 point = new Vec3(target.getX() + Math.cos(angle) * radius, target.getY() + 3.0 + Math.sin(angle * 2.0) * 2.0,
                                target.getZ() + Math.sin(angle) * radius);
                        if (level.noCollision(CrimsonSplitjaw.this, getBoundingBox().move(point.subtract(position())))) {
                            wanted = point;
                            break;
                        }
                    }
                    if (wanted == null) {
                        wanted = target.position().add(0, target.getBbHeight() + 2.0, 0);
                    }
                    getMoveControl().setWantedPosition(wanted.x, wanted.y, wanted.z, 1.0);
                    boolean walledIn = stuck > 30;
                    if (walledIn || timer > 70 + getRandom().nextInt(40)) {
                        attacks++;
                        if ((walledIn || attacks % (4 - phase()) == 0) && (wall = face(position().add(0, 0.7, 0), 20.0, 0.0)) != null) {
                            next(Mode.DIVE);
                            specialSound(2.5F);
                            act("special");
                        } else {
                            // A run straight through the prey and beyond it.
                            line = target.getEyePosition().subtract(position()).normalize();
                            aim = target.getEyePosition().add(line.scale(8.0));
                            bitten = false;
                            next(Mode.STRAFE);
                        }
                    }
                }
                case STRAFE -> {
                    getMoveControl().setWantedPosition(aim.x, aim.y, aim.z, phase() == 1 ? 1.6 : 2.0);
                    if (!bitten && getBoundingBox().inflate(0.5).intersects(target.getBoundingBox())) {
                        bite(level, target, 1.0F);
                        bitten = true;
                    }
                    if (timer > 60 || position().distanceToSqr(aim) < 4.0 || horizontalCollision) {
                        next(Mode.CIRCLE);
                    }
                }
                case DIVE -> {
                    Vec3 into = wall.getLocation().subtract(wall.getDirection().getUnitVec3().scale(1.5));
                    getMoveControl().setWantedPosition(into.x, into.y, into.z, 1.4);
                    if (isInWall() || position().distanceToSqr(into) < 2.0 || timer > 80) {
                        crumble(level, wall, 40);
                        level.playSound(null, wall.getLocation().x, wall.getLocation().y, wall.getLocation().z, SoundEvents.WARDEN_DIG, SoundSource.HOSTILE, 2.0F, 1.2F);
                        setInvisible(true);
                        setDeltaMovement(Vec3.ZERO);
                        stuck = 0;
                        next(Mode.UNDER);
                    }
                }
                case UNDER -> {
                    getMoveControl().setWantedPosition(getX(), getY(), getZ(), 0.0);
                    setDeltaMovement(Vec3.ZERO);
                    if (timer > 30) {
                        // Where will it come out: a rock face 4–12 blocks from the prey, in its sight.
                        BlockHitResult exit = face(target.getEyePosition(), 12.0, 4.0);
                        if (exit != null) {
                            wall = exit;
                        }
                        Vec3 behind = wall.getLocation().subtract(wall.getDirection().getUnitVec3().scale(1.5));
                        setPos(behind.x, behind.y - getBbHeight() / 2.0, behind.z);
                        level.playSound(null, wall.getLocation().x, wall.getLocation().y, wall.getLocation().z,
                                CreatureSounds.get(creature(), CreatureSounds.Kind.SPECIAL), SoundSource.HOSTILE, 2.5F, 0.8F);
                        next(Mode.RUMBLE);
                    }
                }
                case RUMBLE -> {
                    setDeltaMovement(Vec3.ZERO);
                    if (timer % 4 == 0) {
                        crumble(level, wall, 12);
                        level.playSound(null, wall.getLocation().x, wall.getLocation().y, wall.getLocation().z, SoundEvents.WARDEN_DIG,
                                SoundSource.HOSTILE, 1.5F, 0.7F + getRandom().nextFloat() * 0.3F);
                    }
                    if (timer > 30) {
                        crumble(level, wall, 60);
                        setInvisible(false);
                        act("special");
                        line = target.getEyePosition().subtract(position()).normalize();
                        aim = target.getEyePosition().add(line.scale(6.0));
                        bitten = false;
                        next(Mode.EMERGE);
                    }
                }
                case EMERGE -> {
                    getMoveControl().setWantedPosition(aim.x, aim.y, aim.z, 2.0);
                    if (timer < 10) {
                        setDeltaMovement(line.scale(1.1));
                    }
                    if (!bitten && getBoundingBox().inflate(0.6).intersects(target.getBoundingBox())) {
                        bite(level, target, 1.3F);
                        bitten = true;
                    }
                    if (timer > 40 || position().distanceToSqr(aim) < 4.0) {
                        next(Mode.CIRCLE);
                    }
                }
            }
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        // Never left hidden by a reload: it comes out of the rock when it moves again.
        this.setInvisible(false);
    }
}
