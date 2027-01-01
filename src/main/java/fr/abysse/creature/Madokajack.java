package fr.abysse.creature;

import java.util.EnumSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Madokajack (layer 3, the Great Fault): a vast eyeless raptor with a hooked bone skull and four
 * wings that sails the void of the fault. It hunts what walks in the open: a player on a ledge with
 * open sky above is snatched in its talons, lifted eight blocks and dropped. Striking it hard
 * enough (6 damage) while carried makes it let go at once; in the tunnels of the Great Fault it
 * cannot reach anyone. It also takes the neritantans of the ledges. It is the predator that
 * carries away whoever falls too far down the shaft ({@link #rise}).
 */
public class Madokajack extends AbyssCreature implements Enemy {
    /** Ticks a prey is carried before it is dropped. */
    private static final int CARRY = 70;
    /** Damage taken while carrying that makes it let go. */
    private static final float LET_GO = 6.0F;
    /** Height the prey is carried up before the drop. */
    private static final double LIFT = 8.0;

    private @Nullable LivingEntity prey;
    private int carried;
    private float struck;
    private int snatchCooldown = 40;
    private Vec3 liftTo = Vec3.ZERO;
    /** Sent at a player outside the rock: the prey is carried out over the void. */
    private boolean outward;
    /** Shaft predator: the falling player it closes in on (never saved). */
    private @Nullable UUID shaftPrey;
    private Vec3 shaftOffset = Vec3.ZERO;

    public Madokajack(EntityType<? extends Madokajack> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl<>(this, 10, true);
        this.setNoGravity(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 50.0)
                .add(Attributes.FLYING_SPEED, 0.6)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.ARMOR, 2.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.5)
                .add(Attributes.FOLLOW_RANGE, 40.0);
    }

    @Override
    public String creature() {
        return "madokajack";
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

    /** Whether the entity stands in the open: nothing solid within six blocks above its head. */
    static boolean inOpen(LivingEntity entity) {
        BlockPos head = BlockPos.containing(entity.getX(), entity.getY() + entity.getBbHeight(), entity.getZ());
        for (int i = 0; i < 6; i++) {
            BlockPos pos = head.above(i);
            if (!entity.level().getBlockState(pos).getCollisionShape(entity.level(), pos).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(1, new SnatchGoal());
        this.goalSelector.addGoal(2, new SoarGoal());
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
                (target, level) -> inOpen(target)));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Neritantan.class, 20, true, false,
                (target, level) -> inOpen(target)));
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (shaftPrey != null) {
            // The shaft predator is only glimpsed: nothing a falling player does can stop it.
            return false;
        }
        boolean hurt = super.hurtServer(level, source, damage);
        if (hurt && prey != null) {
            struck += damage;
        }
        return hurt;
    }

    @Override
    public boolean shouldBeSaved() {
        return shaftPrey == null && super.shouldBeSaved();
    }

    @Override
    public void tick() {
        super.tick();
        if (shaftPrey != null && this.level() instanceof ServerLevel level) {
            shaftTick(level);
        }
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (snatchCooldown > 0) {
            snatchCooldown--;
        }
        if (prey == null) {
            return;
        }
        carried++;
        LivingEntity held = prey;
        if (!held.isAlive() || held.level() != level || carried > CARRY || struck >= LET_GO || held.distanceToSqr(this) > 64.0
                || (held instanceof Player player && (player.isCreative() || player.isSpectator()))) {
            letGo();
            return;
        }
        // The prey hangs in the talons, under the body.
        Vec3 hold = this.position().add(0, -held.getBbHeight() - 0.1, 0);
        Vec3 pull = hold.subtract(held.position()).scale(0.35).add(this.getDeltaMovement());
        held.setDeltaMovement(pull.length() > 1.2 ? pull.normalize().scale(1.2) : pull);
        held.syncVelocity = true;
        held.resetFallDistance();
        if (carried % 20 == 10) {
            held.hurtServer(level, this.damageSources().mobAttack(this), 1.5F);
        }
    }

    /** Whether it is free to hunt (not carrying, not the shaft predator). */
    boolean free() {
        return prey == null && shaftPrey == null && this.isAlive();
    }

    /** Sent at a player who stayed outside the rock ({@link FaultSky}): dives at once. */
    void hunt(LivingEntity target) {
        this.setTarget(target);
        this.snatchCooldown = 0;
        this.outward = true;
    }

    private void grab(LivingEntity target) {
        prey = target;
        carried = 0;
        struck = 0.0F;
        Vec3 ahead = this.getLookAngle().multiply(1, 0, 1);
        Vec3 away = ahead.lengthSqr() < 0.01 ? Vec3.ZERO : ahead.normalize().scale(4.0);
        if (outward && this.level() instanceof ServerLevel level) {
            // Out over the void, far enough from the wall that the drop is a fall down the fault.
            fr.abysse.worldgen.AbyssWorld world = fr.abysse.descent.AbyssZone.world(level.getServer());
            if (world != null) {
                Vec3 in = new Vec3(world.shape().location().centerX() + 0.5 - target.getX(), 0,
                        world.shape().location().centerZ() + 0.5 - target.getZ());
                away = in.lengthSqr() < 0.01 ? away : in.normalize().scale(14.0);
            }
        }
        outward = false;
        liftTo = target.position().add(away).add(0, LIFT, 0);
        act("special");
        specialSound(3.0F);
    }

    private void letGo() {
        prey = null;
        carried = 0;
        struck = 0.0F;
        snatchCooldown = 200 + this.getRandom().nextInt(100);
    }

    /**
     * The predator of the shaft: it rises out of the dark beside a player who has fallen too far,
     * keeps pace with the fall and closes in until the player is taken (or lands, or leaves).
     */
    public static void rise(ServerLevel level, ServerPlayer player) {
        Madokajack predator = AbyssCreatures.MADOKAJACK.get().create(level, EntitySpawnReason.EVENT);
        if (predator == null) {
            return;
        }
        double angle = player.getRandom().nextDouble() * Math.PI * 2.0;
        predator.shaftPrey = player.getUUID();
        predator.shaftOffset = new Vec3(Math.cos(angle) * 5.0, -9.0, Math.sin(angle) * 5.0);
        predator.noPhysics = true;
        predator.setNoAi(true);
        Vec3 at = player.position().add(predator.shaftOffset);
        predator.snapTo(at.x, at.y, at.z, (float) Math.toDegrees(Math.atan2(predator.shaftOffset.x, -predator.shaftOffset.z)), -30.0F);
        level.addFreshEntity(predator);
        predator.act("special");
    }

    private void shaftTick(ServerLevel level) {
        Entity player = level.getEntity(shaftPrey);
        if (!(player instanceof ServerPlayer falling) || !falling.isAlive() || this.tickCount > 100 || falling.onGround()) {
            this.discard();
            return;
        }
        // Closes in from below, a little each tick, and falls with the player.
        shaftOffset = shaftOffset.scale(0.93);
        Vec3 at = falling.position().add(shaftOffset).add(0, -1.0, 0);
        this.setPos(at.x, at.y, at.z);
        this.setDeltaMovement(falling.getDeltaMovement());
        this.setYRot((float) Math.toDegrees(Math.atan2(-shaftOffset.x, shaftOffset.z)));
        this.setXRot(-30.0F);
    }

    /** From above, then a dive into the open: the prey is carried up and dropped. */
    private final class SnatchGoal extends Goal {
        private int timer;
        private boolean diving;

        SnatchGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = getTarget();
            return prey != null || (snatchCooldown <= 0 && target != null && target.isAlive() && inOpen(target));
        }

        @Override
        public boolean canContinueToUse() {
            LivingEntity target = getTarget();
            return prey != null || (snatchCooldown <= 0 && timer < 160 && target != null && target.isAlive() && inOpen(target));
        }

        @Override
        public void start() {
            timer = 0;
            diving = false;
        }

        @Override
        public void stop() {
            if (prey == null && snatchCooldown <= 0) {
                snatchCooldown = 100;
            }
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            timer++;
            if (prey != null) {
                // Rising with the prey, out over the fault.
                getMoveControl().setWantedPosition(liftTo.x, liftTo.y, liftTo.z, 0.5);
                return;
            }
            LivingEntity target = getTarget();
            if (target == null) {
                return;
            }
            getLookControl().setLookAt(target, 30.0F, 30.0F);
            double dx = target.getX() - getX();
            double dz = target.getZ() - getZ();
            if (!diving) {
                // Gains height over the prey first: the shadow passes, then the dive.
                getMoveControl().setWantedPosition(target.getX(), target.getY() + 7.0, target.getZ(), 1.0);
                if (dx * dx + dz * dz < 9.0 && getY() > target.getY() + 4.0) {
                    diving = true;
                    playSound(CreatureSounds.get(creature(), CreatureSounds.Kind.AMBIENT), 3.0F, 0.6F);
                }
                return;
            }
            getMoveControl().setWantedPosition(target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 1.5);
            if (getBoundingBox().inflate(0.4).intersects(target.getBoundingBox()) && level() instanceof ServerLevel level) {
                if (doHurtTarget(level, target)) {
                    grab(target);
                } else {
                    timer = 160;
                }
            }
        }
    }

    /**
     * Sails in wide circles over the void; while it waits for its next snatch it circles ten
     * blocks above its prey, its shadow passing over it.
     */
    private final class SoarGoal extends Goal {
        private double angle;
        private Vec3 centre = Vec3.ZERO;

        SoarGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return prey == null && (getTarget() == null || snatchCooldown > 0 || !inOpen(getTarget()));
        }

        @Override
        public void start() {
            centre = position();
            angle = getRandom().nextDouble() * Math.PI * 2.0;
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target != null) {
                centre = target.position().add(0, 10.0, 0);
            }
            angle += 0.02;
            double x = centre.x + Math.cos(angle) * 12.0;
            double z = centre.z + Math.sin(angle) * 12.0;
            double y = centre.y + Math.sin(angle * 3.0) * 2.0;
            if (level().noCollision(Madokajack.this, getBoundingBox().move(x - getX(), y - getY(), z - getZ()))) {
                getMoveControl().setWantedPosition(x, y, z, 0.6);
            } else {
                // A wall in the way: a new circle from here, turned away.
                centre = position();
                angle += Math.PI;
            }
        }
    }
}
