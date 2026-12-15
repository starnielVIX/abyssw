package fr.abysse.creature;

import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.animation.object.PlayState;
import java.util.EnumSet;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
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
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;
import org.jspecify.annotations.Nullable;

/**
 * Turbinid Dragon (layer 6): a peaceful giant about 35 m tall that roams the streets of the spiral
 * city alone. Six very long thin legs, a small high body, a neck rising in a gentle S, a crest of
 * plumes, two wings on its back and the tail rolled up into a great spiral. It grazes and wanders and minds nobody; struck,
 * it turns on whoever struck it: it stamps anyone within reach of its forefeet, and every 14 s it
 * rears and beats its wings, dragging everyone within 24 blocks towards it for 3 s before the gale
 * bursts around its legs. It calms down 30 s after the last blow, or when its foe is gone, and mends
 * slowly while calm. Blows from behind (the coil of the tail) do only 35 %. The body is a main box
 * around the legs and body plus parts (neck, head, chest, rump, coil) that can all be struck.
 */
public class TurbinidDragon extends AbyssCreature {
    /** Scale of the model in the renderer (one model pixel = 6/16 block): about 35 m to the top of the crest. */
    public static final float RENDER_SCALE = 6.0F;
    private static final RawAnimation GRAZE = RawAnimation.begin().thenPlay("graze");
    private static final double PULL_REACH = 24.0;
    private static final double BLAST_REACH = 8.0;
    private static final double STAMP_REACH = 6.5;
    private static final int PULL = 60;
    private static final int GRAZE_TICKS = 104;
    private static final int CALM_AFTER = 600;
    private static final double GIVE_UP = 64.0;

    private final DragonPart[] parts;
    private int vortexIn = 200;
    private int pulling;
    private int stampCooldown;
    private int grazing;
    private int grazeIn = 400;
    private int lastBlow;

    public TurbinidDragon(EntityType<? extends TurbinidDragon> type, Level level) {
        super(type, level);
        // Offsets in blocks (forward, up) from the feet and sizes (width, height), taken from the model at RENDER_SCALE.
        this.parts = new DragonPart[] {
                new DragonPart(this, 2.6, 11.2, 4.0, 8.4),
                new DragonPart(this, -4.1, 11.2, 4.0, 8.4),
                new DragonPart(this, 3.6, 17.5, 3.0, 6.3),
                new DragonPart(this, 4.5, 22.4, 2.8, 5.4),
                new DragonPart(this, 5.4, 26.3, 2.6, 4.7),
                new DragonPart(this, 8.8, 29.0, 2.6, 2.6),
                new DragonPart(this, -8.0, 17.6, 4.8, 9.8),
                new DragonPart(this, -12.5, 17.6, 4.8, 9.8),
        };
        this.xpReward = 40;
        placeParts();
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 500.0)
                .add(Attributes.MOVEMENT_SPEED, 0.2)
                .add(Attributes.ATTACK_DAMAGE, 16.0)
                .add(Attributes.ARMOR, 12.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 64.0)
                .add(Attributes.STEP_HEIGHT, 4.0);
    }

    @Override
    public String creature() {
        return "turbinid_dragon";
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        super.registerControllers(controllers);
        controllers.add(new AnimationController<TurbinidDragon>("graze", 6, test -> PlayState.STOP).triggerableAnim("graze", GRAZE));
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new AngerGoal());
        this.goalSelector.addGoal(2, new GrazeGoal());
        this.goalSelector.addGoal(3, new WanderGoal());
    }

    // ---------------------------------------------------------------- the giant body

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public PartEntity<?>[] getParts() {
        return parts;
    }

    @Override
    public void recreateFromPacket(ClientboundAddEntityPacket packet) {
        super.recreateFromPacket(packet);
        // The parts were made right after the dragon on the server, so their ids follow its own.
        for (int i = 0; i < parts.length; i++) {
            parts[i].setId(i + packet.getId() + 1);
        }
    }

    /** Puts every part where the model has it, turned with the body. */
    private void placeParts() {
        double yaw = Math.toRadians(this.yBodyRot);
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        for (DragonPart part : parts) {
            part.setOldPosAndRot();
            part.setPos(this.getX() + fx * part.forward, this.getY() + part.up, this.getZ() + fz * part.forward);
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        placeParts();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceSqr) {
        // A giant does not vanish in sight: only far from every player.
        return distanceSqr > 160.0 * 160.0;
    }

    /** A blow on a part is a blow on the dragon. */
    boolean hurtByPart(ServerLevel level, DamageSource source, float damage) {
        return this.hurtServer(level, source, damage);
    }

    /** Whether something at this position is behind it (more than about 110° from where it faces): the coil takes it. */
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
        if (from != null && !source.is(DamageTypes.GENERIC_KILL) && behind(from)) {
            level.sendParticles(ParticleTypes.CRIT, this.getX(), this.getY() + 12.0, this.getZ(), 6, 1.5, 1.0, 1.5, 0.1);
            damage *= 0.35F;
        }
        boolean hurt = super.hurtServer(level, source, damage);
        if (hurt && this.isAlive() && source.getEntity() instanceof LivingEntity attacker && foe(attacker)) {
            // Only now does it notice anyone: it turns on whoever struck it.
            this.setTarget(attacker);
            lastBlow = this.tickCount;
            grazing = 0;
        }
        return hurt;
    }

    private boolean foe(LivingEntity living) {
        if (living == this || living instanceof TurbinidDragon || !living.isAlive()) {
            return false;
        }
        return !(living instanceof Player player) || (!player.isCreative() && !player.isSpectator());
    }

    private boolean angry() {
        LivingEntity target = this.getTarget();
        return target != null && target.isAlive();
    }

    // ---------------------------------------------------------------- the gale and the stamp

    /** The wings beat: the air turns around it and drags everyone near towards it. */
    private void pull(ServerLevel level) {
        double a = this.tickCount * 0.5;
        for (int arm = 0; arm < 4; arm++) {
            double r = 4.0 + (pulling % 20) * 1.0;
            double angle = a + arm * Math.PI / 2.0;
            level.sendParticles(ParticleTypes.CLOUD, this.getX() + Math.cos(angle) * r, this.getY() + 1.0, this.getZ() + Math.sin(angle) * r,
                    2, 0.3, 0.5, 0.3, 0.0);
        }
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(PULL_REACH, 6.0, PULL_REACH), this::foe)) {
            Vec3 to = this.position().subtract(living.position()).multiply(1, 0, 1);
            double distance = to.length();
            if (distance > PULL_REACH || distance < 2.0) {
                continue;
            }
            living.setDeltaMovement(living.getDeltaMovement().add(to.normalize().scale(0.08)));
            living.syncVelocity = true;
        }
    }

    /** The gale bursts out under its wings. */
    private void blast(ServerLevel level) {
        this.playSound(CreatureSounds.get(creature(), CreatureSounds.Kind.ATTACK), 4.0F, 0.6F);
        level.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY() + 1.0, this.getZ(), 5, 3.0, 0.5, 3.0, 0.0);
        level.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 1.0, this.getZ(), 90, 5.0, 0.8, 5.0, 0.25);
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(BLAST_REACH, 4.0, BLAST_REACH), this::foe)) {
            if (living.distanceToSqr(this) < (BLAST_REACH + 2.5) * (BLAST_REACH + 2.5)) {
                living.hurtServer(level, this.damageSources().source(TideboundSentinel.CRUSHED, this), 12.0F);
                living.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1), this);
            }
        }
    }

    /** The forefeet come down: everyone under them is crushed. */
    private void stamp(ServerLevel level) {
        act("attack");
        this.playSound(CreatureSounds.get(creature(), CreatureSounds.Kind.ATTACK), 3.0F, 0.5F);
        Vec3 front = this.position().add(Vec3.directionFromRotation(0.0F, this.yBodyRot).scale(2.5));
        level.sendParticles(ParticleTypes.CLOUD, front.x, front.y + 0.3, front.z, 30, 2.0, 0.2, 2.0, 0.08);
        float damage = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(STAMP_REACH, 2.0, STAMP_REACH), this::foe)) {
            if (living.position().distanceToSqr(front) < STAMP_REACH * STAMP_REACH) {
                living.hurtServer(level, this.damageSources().mobAttack(this), damage);
                living.setDeltaMovement(living.getDeltaMovement().add(0.0, 0.5, 0.0));
                living.syncVelocity = true;
            }
        }
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        LivingEntity target = this.getTarget();
        if (target != null && (!target.isAlive() || !foe(target) || this.tickCount - lastBlow > CALM_AFTER
                || target.distanceToSqr(this) > GIVE_UP * GIVE_UP)) {
            // Calm again: its foe is gone, or has left it alone long enough.
            this.setTarget(null);
        }
        if (!angry() && this.tickCount % 40 == 0 && this.getHealth() < this.getMaxHealth()) {
            this.heal(1.0F);
        }
    }

    // ---------------------------------------------------------------- goals

    /** Struck: walks at its foe, stamps, beats up the gale. */
    private final class AngerGoal extends Goal {
        AngerGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return angry();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void stop() {
            pulling = 0;
            getNavigation().stop();
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target == null || !(level() instanceof ServerLevel level)) {
                return;
            }
            if (stampCooldown > 0) {
                stampCooldown--;
            }
            if (pulling > 0) {
                getNavigation().stop();
                pull(level);
                if (--pulling == 0) {
                    blast(level);
                }
                return;
            }
            getLookControl().setLookAt(target, 10.0F, 10.0F);
            double distance = Math.sqrt(target.distanceToSqr(getX(), target.getY(), getZ()));
            if (--vortexIn <= 0 && distance < PULL_REACH) {
                vortexIn = 280;
                pulling = PULL;
                act("special");
                specialSound(4.0F);
                return;
            }
            if (distance < STAMP_REACH + 1.0) {
                getNavigation().stop();
                if (stampCooldown == 0) {
                    stamp(level);
                    stampCooldown = 40;
                }
            } else if (distance < 14.0) {
                // Close by, it strides straight at its foe: a path for so broad a body often fails among the ruins.
                getNavigation().stop();
                getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), 1.3);
            } else {
                getNavigation().moveTo(target, 1.3);
            }
        }
    }

    /** Now and then it stops and bows its long neck down to the ground. */
    private final class GrazeGoal extends Goal {
        GrazeGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (angry() || --grazeIn > 0) {
                return false;
            }
            grazeIn = 500 + getRandom().nextInt(700);
            return true;
        }

        @Override
        public void start() {
            grazing = GRAZE_TICKS;
            getNavigation().stop();
            triggerAnim("graze", "graze");
        }

        @Override
        public boolean canContinueToUse() {
            return grazing > 0 && !angry();
        }

        @Override
        public void tick() {
            grazing--;
        }
    }

    /** Wanders slowly along the streets, far and unhurried. */
    private final class WanderGoal extends Goal {
        private @Nullable Vec3 wanted;
        private int stuck;

        WanderGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (angry() || grazing > 0 || getRandom().nextInt(80) != 0) {
                return false;
            }
            wanted = DefaultRandomPos.getPos(TurbinidDragon.this, 40, 6);
            return wanted != null;
        }

        @Override
        public void start() {
            stuck = 0;
            if (wanted != null) {
                getNavigation().moveTo(wanted.x, wanted.y, wanted.z, 0.7);
            }
        }

        @Override
        public boolean canContinueToUse() {
            return !angry() && grazing == 0 && !getNavigation().isDone() && stuck < 100;
        }

        @Override
        public void tick() {
            stuck = horizontalCollision ? stuck + 1 : 0;
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }
    }

    /** One of the boxes of the giant body: it can be struck and passes the blow to the dragon. */
    public static final class DragonPart extends PartEntity<TurbinidDragon> {
        final double forward;
        final double up;
        private final net.minecraft.world.entity.EntityDimensions size;

        DragonPart(TurbinidDragon parent, double forward, double up, double width, double height) {
            super(parent);
            this.forward = forward;
            this.up = up;
            this.size = net.minecraft.world.entity.EntityDimensions.scalable((float) width, (float) height);
            this.refreshDimensions();
        }

        @Override
        protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder entityData) {
        }

        @Override
        protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        }

        @Override
        protected void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        }

        @Override
        public boolean isPickable() {
            return true;
        }

        @Override
        public net.minecraft.world.item.@Nullable ItemStack getPickResult() {
            return getParent().getPickResult();
        }

        @Override
        public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
            return !this.isInvulnerableToBase(source) && getParent().hurtByPart(level, source, damage);
        }

        @Override
        public boolean is(Entity other) {
            return this == other || getParent() == other;
        }

        @Override
        public net.minecraft.world.entity.EntityDimensions getDimensions(net.minecraft.world.entity.Pose pose) {
            return size;
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }
    }
}
