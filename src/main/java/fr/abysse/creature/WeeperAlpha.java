package fr.abysse.creature;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Weeper Alpha (boss of layer 2, the inverted forest): the old mother of a colony of Corpse-Weepers,
 * with three weeping faces. She keeps out of reach above her prey while her colony (up to five,
 * renewed as they fall) harries it; every few seconds the whole colony cries at once (darkness) and
 * dives together; she throws the prey's own words from behind its back. But she is old: now and
 * then she must come down to rest and weep on the ground, for six seconds, open to every blow
 * (half again as much damage), and her colony does not grow while she rests.
 */
public class WeeperAlpha extends AbyssBoss {
    private static final int COLONY = 5;

    private final List<UUID> colony = new ArrayList<>();
    private boolean resting;

    public WeeperAlpha(EntityType<? extends WeeperAlpha> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl<>(this, 20, true);
        this.setNoGravity(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 130.0)
                .add(Attributes.FLYING_SPEED, 0.55)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 6.0)
                .add(Attributes.ARMOR, 2.0)
                .add(Attributes.FOLLOW_RANGE, 48.0);
    }

    @Override
    public String creature() {
        return "weeper_alpha";
    }

    @Override
    public int layer() {
        return 2;
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return Flight.navigation(this, level);
    }

    @Override
    protected boolean moving(boolean walking) {
        return !resting;
    }

    @Override
    public void travel(Vec3 input) {
        if (resting) {
            super.travel(input);
        } else {
            this.travelFlying(input, this.getSpeed());
        }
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
    protected void registerGoals() {
        this.goalSelector.addGoal(1, new AlphaGoal());
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return super.hurtServer(level, source, resting ? damage * 1.5F : damage);
    }

    @Override
    public void tick() {
        super.tick();
        if (resting && this.level().isClientSide() && this.tickCount % 3 == 0) {
            this.level().addParticle(net.minecraft.core.particles.ParticleTypes.FALLING_WATER,
                    this.getRandomX(0.6), this.getY() + this.getBbHeight() * 0.8, this.getRandomZ(0.6), 0, 0, 0);
        }
    }

    private List<CorpseWeeper> colony(ServerLevel level) {
        List<CorpseWeeper> alive = new ArrayList<>();
        colony.removeIf(id -> !(level.getEntity(id) instanceof CorpseWeeper weeper) || !weeper.isAlive());
        for (UUID id : colony) {
            alive.add((CorpseWeeper) level.getEntity(id));
        }
        return alive;
    }

    /** A new weeper of the colony comes out of the trees beside her. */
    private void call(ServerLevel level, LivingEntity target) {
        CorpseWeeper weeper = AbyssCreatures.CORPSE_WEEPER.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        if (weeper == null) {
            return;
        }
        Vec3 at = this.position().add(getRandom().nextGaussian() * 2.0, 1.0, getRandom().nextGaussian() * 2.0);
        if (!level.noCollision(weeper, weeper.getType().getSpawnAABB(at.x, at.y, at.z))) {
            at = this.position().add(0, 1.0, 0);
        }
        weeper.snapTo(at.x, at.y, at.z, getRandom().nextFloat() * 360.0F, 0.0F);
        weeper.setTarget(target);
        level.addFreshEntity(weeper);
        colony.add(weeper.getUUID());
    }

    /** The chorus: every voice of the colony at once; darkness falls on those near and the colony dives. */
    private void chorus(ServerLevel level, LivingEntity target) {
        act("special");
        specialSound(3.0F);
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(24.0))) {
            if (!player.isCreative() && !player.isSpectator()) {
                player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0), this);
            }
        }
        for (CorpseWeeper weeper : colony(level)) {
            weeper.setTarget(target);
        }
    }

    /** Hovers above the prey, swoops now and then, cries, throws voices, and must come down to rest. */
    private final class AlphaGoal extends Goal {
        private int timer;
        private int swoop;
        private int restIn = 500;
        private int callIn;
        private int chorusIn = 200;
        private int voiceIn = 300;
        private int rest;
        private double angle;
        private BlockPos ground;

        AlphaGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = getTarget();
            return target != null && target.isAlive();
        }

        @Override
        public void stop() {
            land(false);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        private void land(boolean down) {
            resting = down;
            setNoGravity(!down);
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target == null || !(level() instanceof ServerLevel level)) {
                return;
            }
            timer++;
            getLookControl().setLookAt(target, 30.0F, 30.0F);
            if (rest > 0) {
                // Resting on the ground, weeping.
                getNavigation().stop();
                if (--rest == 0) {
                    land(false);
                    restIn = 500 + getRandom().nextInt(200);
                }
                return;
            }
            if (ground != null) {
                // Coming down to rest.
                getMoveControl().setWantedPosition(ground.getX() + 0.5, ground.getY() + 0.2, ground.getZ() + 0.5, 0.9);
                if (position().distanceToSqr(Vec3.atBottomCenterOf(ground)) < 2.5 || timer > 140) {
                    ground = null;
                    land(true);
                    rest = 120;
                    act("attack");
                    playSound(CreatureSounds.get(creature(), CreatureSounds.Kind.AMBIENT), 3.0F, 0.7F);
                }
                return;
            }
            List<CorpseWeeper> alive = colony(level);
            if (--callIn <= 0 && alive.size() < COLONY) {
                call(level, target);
                // She comes with two of them; then one more every 15 s.
                callIn = alive.size() < 1 ? 10 : 300;
            }
            if (--chorusIn <= 0 && alive.size() >= 2) {
                chorus(level, target);
                chorusIn = 320;
            }
            if (--voiceIn <= 0) {
                voiceIn = 400;
                // The prey's own words, from behind its back.
                Vec3 behind = target.position().subtract(target.getLookAngle().multiply(6.0, 0.0, 6.0)).add(0, 1.0, 0);
                act("special");
                CorpseWeeper.mimic(WeeperAlpha.this, level, behind, true);
            }
            if (--restIn <= 0) {
                ground = CreatureSpawner.find(level, target.blockPosition(), 3, 10, CreatureSpawner.Placement.GROUND, 2, 2, getRandom(), 24, 6);
                timer = 0;
                if (ground == null) {
                    restIn = 100;
                }
                return;
            }
            if (swoop > 0) {
                swoop--;
                getMoveControl().setWantedPosition(target.getX(), target.getY() + 1.0, target.getZ(), 1.3);
                if (getBoundingBox().inflate(0.6).intersects(target.getBoundingBox())) {
                    doHurtTarget(level, target);
                    swoop = 0;
                }
                return;
            }
            if (timer % 140 == 70) {
                swoop = 40;
                return;
            }
            // Circling high above the prey.
            angle += 0.04;
            getMoveControl().setWantedPosition(target.getX() + Math.cos(angle) * 6.0, target.getY() + 9.0, target.getZ() + Math.sin(angle) * 6.0, 0.8);
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.store("colony", UUIDUtil.CODEC.listOf(), List.copyOf(colony));
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        colony.clear();
        input.read("colony", UUIDUtil.CODEC.listOf()).ifPresent(colony::addAll);
    }
}
