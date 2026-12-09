package fr.abysse.creature;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Hammerbeak (layer 1): a cliff bird with a beak like a mallet. It circles its nest on the wall
 * and leaves walkers alone, unless they come within six blocks of the nest or strike it. Then it
 * climbs above them and dives in a straight line: the blow knocks a raised shield aside for a
 * few seconds and dazes. After each dive it climbs back to circle again.
 */
public class Hammerbeak extends AbyssCreature implements Enemy {
    /** Distance to the nest that the bird defends. */
    private static final double TERRITORY = 6.0;

    private BlockPos nest = BlockPos.ZERO;
    private boolean diving;

    public Hammerbeak(EntityType<? extends Hammerbeak> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl<>(this, 20, true);
        this.setNoGravity(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 14.0)
                .add(Attributes.FLYING_SPEED, 0.6)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 5.0)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    public String creature() {
        return "hammerbeak";
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation navigation = new FlyingPathNavigation(this, level);
        navigation.setCanOpenDoors(false);
        navigation.setCanFloat(true);
        return navigation;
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
    protected void checkFallDamage(double ya, boolean onGround, net.minecraft.world.level.block.state.BlockState onState, BlockPos pos) {
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData data) {
        this.nest = this.blockPosition();
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(1, new DiveGoal());
        this.goalSelector.addGoal(2, new CircleGoal());
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
                (target, level) -> target.distanceToSqr(nest.getX() + 0.5, nest.getY(), nest.getZ() + 0.5) < TERRITORY * TERRITORY));
    }

    @Override
    public float getSecondsToDisableBlocking() {
        // The mallet of the beak knocks a shield aside.
        return diving ? 4.0F : 0.0F;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.store("nest", BlockPos.CODEC, nest);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.nest = input.read("nest", BlockPos.CODEC).orElse(this.blockPosition());
    }

    /** Lazy circles around the nest, 2–7 blocks above it. */
    private final class CircleGoal extends Goal {
        CircleGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return getTarget() == null && (!getMoveControl().hasWanted() || getRandom().nextInt(40) == 0);
        }

        @Override
        public void start() {
            double angle = getRandom().nextDouble() * Math.PI * 2.0;
            double radius = 3.0 + getRandom().nextDouble() * 5.0;
            getMoveControl().setWantedPosition(nest.getX() + 0.5 + Math.cos(angle) * radius, nest.getY() + 2 + getRandom().nextInt(6),
                    nest.getZ() + 0.5 + Math.sin(angle) * radius, 0.5);
        }

        @Override
        public boolean canContinueToUse() {
            return false;
        }
    }

    /** Climb above the target, dive at it, strike, climb away; again. */
    private final class DiveGoal extends Goal {
        private int phase;
        private int timer;
        private Vec3 line = Vec3.ZERO;

        DiveGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = getTarget();
            return target != null && target.isAlive();
        }

        @Override
        public void start() {
            phase = 0;
            timer = 0;
        }

        @Override
        public void stop() {
            diving = false;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target == null) {
                return;
            }
            timer++;
            getLookControl().setLookAt(target, 30.0F, 30.0F);
            switch (phase) {
                case 0 -> {
                    // Climb to a point above and a little behind the target.
                    getMoveControl().setWantedPosition(target.getX(), target.getY() + 7.0, target.getZ(), 1.2);
                    if (timer > 30 && (Math.abs(getY() - (target.getY() + 7.0)) < 2.0 || timer > 80)) {
                        phase = 1;
                        timer = 0;
                        diving = true;
                        line = target.getEyePosition().subtract(position()).normalize();
                        act("special");
                        specialSound(1.5F);
                    }
                }
                case 1 -> {
                    // The dive keeps its line: a step aside makes it miss.
                    setDeltaMovement(line.scale(1.1));
                    if (getBoundingBox().inflate(0.4).intersects(target.getBoundingBox()) && level() instanceof ServerLevel level) {
                        if (doHurtTarget(level, target)) {
                            target.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 80, 0), Hammerbeak.this);
                            target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 1), Hammerbeak.this);
                        }
                        phase = 2;
                        timer = 0;
                    } else if (timer > 25 || horizontalCollision || verticalCollision) {
                        phase = 2;
                        timer = 0;
                    }
                }
                default -> {
                    diving = false;
                    getMoveControl().setWantedPosition(getX() - line.x * 6.0, getY() + 6.0, getZ() - line.z * 6.0, 1.0);
                    if (timer > 40) {
                        phase = 0;
                        timer = 0;
                    }
                }
            }
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (source.getEntity() instanceof Player && diving) {
            // A blow that meets the dive head-on stops it.
            diving = false;
        }
        return super.hurtServer(level, source, damage);
    }

    @Override
    protected void playStepSound(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
    }

    @Override
    public boolean causeFallDamage(double fallDistance, float damageModifier, DamageSource damageSource) {
        return false;
    }

    @Override
    public void push(Entity entity) {
        if (!diving) {
            super.push(entity);
        }
    }
}
