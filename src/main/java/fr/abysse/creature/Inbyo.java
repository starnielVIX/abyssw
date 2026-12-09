package fr.abysse.creature;

import java.util.EnumSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Inbyo (layer 2): a heavy ape of the forest with a bony crest and moss on its back, master of a
 * patch of ground. A walker who comes within 10 blocks of its home is warned (it rises and drums
 * on its chest); one who stays, comes closer than 6 blocks or strikes it is charged: the charge
 * throws a man several blocks, over the edge if the edge is near. Out of reach it throws stones.
 * Beyond 18 blocks from its home it gives up and goes back, mending as it goes.
 */
public class Inbyo extends AbyssCreature implements Enemy {
    private static final int TERRITORY = 10;
    private static final int CLOSE = 6;
    private static final int GIVE_UP = 18;
    /** Ticks of warning before an intruder is charged. */
    private static final int WARNING = 60;

    private BlockPos home = BlockPos.ZERO;
    private @Nullable UUID intruder;
    private int warned;
    private boolean charging;

    public Inbyo(EntityType<? extends Inbyo> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 44.0)
                .add(Attributes.MOVEMENT_SPEED, 0.27)
                .add(Attributes.ATTACK_DAMAGE, 7.0)
                .add(Attributes.ARMOR, 3.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.6)
                .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    @Override
    public String creature() {
        return "inbyo";
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData data) {
        this.home = this.blockPosition();
        this.setHomeTo(home, TERRITORY);
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new ChargeGoal());
        this.goalSelector.addGoal(2, new ThrowGoal());
        this.goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.0, true));
        this.goalSelector.addGoal(4, new MoveTowardsRestrictionGoal(this, 0.8));
        this.goalSelector.addGoal(5, new RandomStrollGoal(this, 0.6, 200));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    private double fromHome(Entity entity) {
        return Math.sqrt(entity.distanceToSqr(home.getX() + 0.5, home.getY(), home.getZ() + 0.5));
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        LivingEntity target = this.getTarget();
        if (target != null && (fromHome(target) > GIVE_UP || fromHome(this) > GIVE_UP + 4)) {
            // Too far from home: back to it.
            this.setTarget(null);
            this.intruder = null;
            this.getNavigation().moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 1.0);
        }
        if (target == null && this.tickCount % 20 == 0 && this.getHealth() < this.getMaxHealth() && fromHome(this) < TERRITORY) {
            this.heal(1.0F);
        }
        if (target != null || this.tickCount % 5 != 0) {
            return;
        }
        Player near = level.getNearestPlayer(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, TERRITORY, true);
        if (near == null || near.isCreative() || near.isSpectator() || !this.hasLineOfSight(near)) {
            intruder = null;
            warned = 0;
            return;
        }
        if (!near.getUUID().equals(intruder)) {
            // A new intruder: the warning.
            intruder = near.getUUID();
            warned = 0;
            act("special");
            specialSound(2.0F);
            this.getLookControl().setLookAt(near);
        }
        warned += 5;
        this.getNavigation().stop();
        this.getLookControl().setLookAt(near);
        if (warned >= WARNING || this.distanceTo(near) < CLOSE) {
            this.setTarget(near);
        } else if (warned % 30 == 0) {
            act("special");
            specialSound(2.0F);
        }
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        boolean hit = super.doHurtTarget(level, target);
        if (hit && charging) {
            // The charge throws the prey away from the ape, and up a little.
            Vec3 push = target.position().subtract(this.position()).multiply(1, 0, 1).normalize().scale(1.8).add(0, 0.5, 0);
            target.setDeltaMovement(push);
            target.syncVelocity = true;
            charging = false;
        }
        return hit;
    }

    /** Runs straight at a target 4–12 blocks away on the same level, once every few seconds. */
    private final class ChargeGoal extends Goal {
        private int cooldown;
        private int timer;
        private Vec3 line = Vec3.ZERO;

        ChargeGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = getTarget();
            if (--cooldown > 0 || target == null || !onGround()) {
                return false;
            }
            double distance = distanceTo(target);
            return distance > 4.0 && distance < 12.0 && Math.abs(target.getY() - getY()) < 2.0 && hasLineOfSight(target);
        }

        @Override
        public void start() {
            LivingEntity target = getTarget();
            line = target.position().subtract(position()).multiply(1, 0, 1).normalize();
            timer = 0;
            charging = true;
            act("special");
            specialSound(2.0F);
        }

        @Override
        public boolean canContinueToUse() {
            return charging && timer < 30 && getTarget() != null;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            timer++;
            LivingEntity target = getTarget();
            if (timer < 8 || target == null) {
                // Gathers itself before the run.
                getNavigation().stop();
                return;
            }
            setDeltaMovement(line.x * 0.55, getDeltaMovement().y, line.z * 0.55);
            setYRot((float) (Math.toDegrees(Math.atan2(-line.x, line.z))));
            if (getBoundingBox().inflate(0.3).intersects(target.getBoundingBox()) && level() instanceof ServerLevel level) {
                doHurtTarget(level, target);
                timer = 30;
            } else if (horizontalCollision) {
                timer = 30;
            }
        }

        @Override
        public void stop() {
            charging = false;
            cooldown = 100 + getRandom().nextInt(60);
        }
    }

    /** Throws stones at a target it cannot reach (above, below, across a gap). */
    private final class ThrowGoal extends Goal {
        private int cooldown;

        @Override
        public boolean canUse() {
            LivingEntity target = getTarget();
            if (--cooldown > 0 || target == null || !hasLineOfSight(target)) {
                return false;
            }
            double distance = distanceTo(target);
            boolean unreachable = Math.abs(target.getY() - getY()) > 3.0 || getNavigation().createPath(target, 0) == null;
            return distance > 5.0 && distance < 20.0 && unreachable;
        }

        @Override
        public void start() {
            LivingEntity target = getTarget();
            act("attack");
            CreatureProjectile.throwAt(Inbyo.this, target, Items.COBBLESTONE, 1.2F, 4.0F);
            cooldown = 40 + getRandom().nextInt(30);
        }

        @Override
        public boolean canContinueToUse() {
            return false;
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.store("home", BlockPos.CODEC, home);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.home = input.read("home", BlockPos.CODEC).orElse(this.blockPosition());
        this.setHomeTo(home, TERRITORY);
    }
}
