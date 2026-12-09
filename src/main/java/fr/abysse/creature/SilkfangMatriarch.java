package fr.abysse.creature;

import fr.abysse.block.AbysseBlocks;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WallClimberNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Silkfang matriarch (boss of layer 1). A Silkfang grown huge. She hems her prey in with silk,
 * reels it in on a line when it keeps away, and when wounded (two thirds, one third) she lays a
 * clutch: three Silkfangs hatch, and while any of her brood lives she is wrapped in their silk and
 * takes only a fifth of the blows.
 */
public class SilkfangMatriarch extends AbyssBoss {
    private static final EntityDataAccessor<Boolean> CLIMBING = SynchedEntityData.defineId(SilkfangMatriarch.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> GUARDED = SynchedEntityData.defineId(SilkfangMatriarch.class, EntityDataSerializers.BOOLEAN);

    private final List<UUID> brood = new ArrayList<>();
    /** Clutches laid so far (0–2). */
    private int clutches;

    public SilkfangMatriarch(EntityType<? extends SilkfangMatriarch> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 140.0)
                .add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.ATTACK_DAMAGE, 7.0)
                .add(Attributes.ARMOR, 4.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.8)
                .add(Attributes.FOLLOW_RANGE, 48.0);
    }

    @Override
    public String creature() {
        return "silkfang_matriarch";
    }

    @Override
    public int layer() {
        return 1;
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new WallClimberNavigation(this, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CLIMBING, false);
        builder.define(GUARDED, false);
    }

    /** Wrapped in the silk of her brood (shown by the client as a pale shimmer). */
    public boolean guarded() {
        return this.entityData.get(GUARDED);
    }

    @Override
    public boolean onClimbable() {
        return this.entityData.get(CLIMBING);
    }

    @Override
    public void makeStuckInBlock(BlockState state, Vec3 speedMultiplier) {
        if (!state.is(AbysseBlocks.SILK.get())) {
            super.makeStuckInBlock(state, speedMultiplier);
        }
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new ReelGoal());
        this.goalSelector.addGoal(2, new Silkfang.SpitGoal(this, 90));
        this.goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.1, true));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level() instanceof ServerLevel level) {
            this.entityData.set(CLIMBING, this.horizontalCollision);
            brood.removeIf(id -> !(level.getEntity(id) instanceof Silkfang child) || !child.isAlive());
            this.entityData.set(GUARDED, !brood.isEmpty());
            if (this.tickCount % 200 == 0 && this.getTarget() != null) {
                hemIn(level, this.getTarget());
            }
        } else if (guarded() && this.tickCount % 4 == 0) {
            this.level().addParticle(net.minecraft.core.particles.ParticleTypes.WHITE_ASH, this.getRandomX(0.8), this.getRandomY(), this.getRandomZ(0.8), 0, 0, 0);
        }
    }

    /** Silk on the ground around the prey: a ring of patches to cross. */
    private void hemIn(ServerLevel level, LivingEntity target) {
        act("special");
        specialSound(1.5F);
        for (int i = 0; i < 7; i++) {
            double angle = this.getRandom().nextDouble() * Math.PI * 2.0;
            double radius = 2.0 + this.getRandom().nextDouble() * 3.0;
            BlockPos pos = BlockPos.containing(target.getX() + Math.cos(angle) * radius, target.getY(), target.getZ() + Math.sin(angle) * radius);
            if (level.getBlockState(pos).isAir() && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
                CreatureProjectile.web(level, pos);
            }
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        float taken = guarded() ? damage * 0.2F : damage;
        boolean hurt = super.hurtServer(level, source, taken);
        float fraction = this.getHealth() / this.getMaxHealth();
        if (hurt && this.isAlive() && ((clutches == 0 && fraction < 0.67F) || (clutches == 1 && fraction < 0.34F))) {
            clutches++;
            layClutch(level);
        }
        return hurt;
    }

    private void layClutch(ServerLevel level) {
        act("special");
        specialSound(2.0F);
        for (int i = 0; i < 3; i++) {
            Silkfang child = AbyssCreatures.SILKFANG.get().create(level, EntitySpawnReason.MOB_SUMMONED);
            if (child == null) {
                continue;
            }
            child.snapTo(this.getX() + this.getRandom().nextInt(3) - 1, this.getY(), this.getZ() + this.getRandom().nextInt(3) - 1,
                    this.getRandom().nextFloat() * 360.0F, 0.0F);
            child.setTarget(this.getTarget());
            level.addFreshEntity(child);
            brood.add(child.getUUID());
        }
    }

    /** A prey that keeps its distance is reeled in on a line of silk. */
    private final class ReelGoal extends Goal {
        private int cooldown = 100;

        ReelGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = getTarget();
            return --cooldown <= 0 && target != null && distanceTo(target) > 7.0 && distanceTo(target) < 24.0 && hasLineOfSight(target);
        }

        @Override
        public void start() {
            cooldown = 240;
            LivingEntity target = getTarget();
            if (target == null) {
                return;
            }
            act("special");
            specialSound(1.5F);
            Vec3 pull = position().subtract(target.position()).normalize().scale(1.6).add(0, 0.45, 0);
            target.setDeltaMovement(pull);
            target.syncVelocity = true;
            if (target instanceof Player player) {
                player.hurtServer((ServerLevel) level(), damageSources().mobAttack(SilkfangMatriarch.this), 2.0F);
            }
        }

        @Override
        public boolean canContinueToUse() {
            return false;
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("clutches", clutches);
        output.store("brood", UUIDUtil.CODEC.listOf(), brood);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        clutches = input.getIntOr("clutches", 0);
        brood.clear();
        brood.addAll(input.read("brood", UUIDUtil.CODEC.listOf()).orElse(List.of()));
    }
}
