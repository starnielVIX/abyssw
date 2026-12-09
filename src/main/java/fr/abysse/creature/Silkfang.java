package fr.abysse.creature;

import fr.abysse.Abysse;
import fr.abysse.block.AbysseBlocks;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import java.util.EnumSet;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WallClimberNavigation;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Silkfang (layer 1): a pale hunter of the cliffs that weaves. It walks up the walls and lies in
 * wait unseen; when prey comes near it shows itself, spits lines of silk that stick the prey where
 * it stands, and bites half as hard again what is caught in its silk.
 */
public class Silkfang extends AbyssCreature implements Enemy {
    private static final EntityDataAccessor<Boolean> CLIMBING = SynchedEntityData.defineId(Silkfang.class, EntityDataSerializers.BOOLEAN);

    /** Prey caught in silk takes a bite 50 % stronger. */
    private static final AttributeModifier CAUGHT_BITE = new AttributeModifier(
            Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "caught_bite"), 0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    public Silkfang(EntityType<? extends Silkfang> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 18.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 2.0)
                .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    @Override
    public String creature() {
        return "silkfang";
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new WallClimberNavigation(this, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CLIMBING, false);
    }

    @Override
    public boolean onClimbable() {
        return this.entityData.get(CLIMBING);
    }

    @Override
    public void makeStuckInBlock(BlockState state, Vec3 speedMultiplier) {
        // Its own silk does not hold it.
        if (!state.is(AbysseBlocks.SILK.get())) {
            super.makeStuckInBlock(state, speedMultiplier);
        }
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new SpitGoal(this, 120));
        this.goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.15, true));
        this.goalSelector.addGoal(5, new RandomStrollGoal(this, 0.6, 160));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10.0F));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide()) {
            this.entityData.set(CLIMBING, this.horizontalCollision);
            lurk();
        }
    }

    /** Unseen while it waits; it shows itself when it hunts. */
    protected void lurk() {
        boolean hunting = this.getTarget() != null;
        if (!hunting && this.tickCount % 20 == 0) {
            this.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 40, 0, true, false));
        } else if (hunting && this.hasEffect(MobEffects.INVISIBILITY)) {
            this.removeEffect(MobEffects.INVISIBILITY);
            specialSound(1.0F);
        }
    }

    /** Whether something is caught in silk. */
    static boolean caught(LivingEntity entity) {
        return entity.level().getBlockState(entity.blockPosition()).is(AbysseBlocks.SILK.get())
                || entity.level().getBlockState(entity.blockPosition().above()).is(AbysseBlocks.SILK.get());
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        boolean stuck = target instanceof LivingEntity living && caught(living);
        var damage = this.getAttribute(Attributes.ATTACK_DAMAGE);
        if (stuck) {
            damage.addOrUpdateTransientModifier(CAUGHT_BITE);
        }
        try {
            return super.doHurtTarget(level, target);
        } finally {
            damage.removeModifier(CAUGHT_BITE.id());
        }
    }

    /** Spits a line of silk at a target 4–14 blocks away, now and then. */
    static final class SpitGoal extends Goal {
        private final AbyssCreature spinner;
        private final int interval;
        private int cooldown;

        SpitGoal(AbyssCreature spinner, int interval) {
            this.spinner = spinner;
            this.interval = interval;
            this.setFlags(EnumSet.of(Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (--cooldown > 0) {
                return false;
            }
            LivingEntity target = spinner.getTarget();
            if (target == null || !spinner.hasLineOfSight(target)) {
                return false;
            }
            double distance = spinner.distanceTo(target);
            return distance > 4.0 && distance < 14.0 && !caught(target);
        }

        @Override
        public void start() {
            LivingEntity target = spinner.getTarget();
            cooldown = interval + spinner.getRandom().nextInt(interval / 2);
            if (target != null) {
                spinner.getLookControl().setLookAt(target);
                spinner.act("special");
                spinner.specialSound(1.0F);
                CreatureProjectile.throwAt(spinner, target, Items.STRING, 1.2F, 2.0F);
            }
        }

        @Override
        public boolean canContinueToUse() {
            return false;
        }
    }
}
