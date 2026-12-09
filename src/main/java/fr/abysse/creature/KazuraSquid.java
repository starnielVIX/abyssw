package fr.abysse.creature;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Kazura Squid (layer 4): a pale squid that hangs under the giant caps and the overhangs, its
 * tentacles dangling like roots. Whoever passes below it within 6 blocks is caught by a tentacle
 * and hauled up to its beak (3 s, 2 damage a second): on the caps the haul often ends with a fall.
 * Struck, it clouds the air with ink (blindness within 5 blocks) and lets go; 6 damage dealt
 * while it hauls also frees the prey. If its ceiling is broken it drops and crawls.
 */
public class KazuraSquid extends AbyssCreature implements Enemy {
    private static final int HAUL = 60;
    private static final float FREE = 6.0F;
    private static final double REACH = 6.0;

    private @Nullable LivingEntity prey;
    private int hauled;
    private float struck;
    private int grabCooldown = 40;
    private int inkCooldown;
    private boolean hanging = true;

    public KazuraSquid(EntityType<? extends KazuraSquid> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 24.0)
                .add(Attributes.MOVEMENT_SPEED, 0.18)
                .add(Attributes.ATTACK_DAMAGE, 3.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }

    @Override
    public String creature() {
        return "kazura_squid";
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData data) {
        // Pressed up against its ceiling.
        BlockPos pos = this.blockPosition();
        for (int i = 0; i < 4; i++) {
            BlockPos above = pos.above(i + 1);
            if (!level.getBlockState(above).getCollisionShape(level, above).isEmpty()) {
                this.setPos(this.getX(), above.getY() - this.getBbHeight(), this.getZ());
                break;
            }
        }
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, true) {
            @Override
            public boolean canUse() {
                return !hanging && super.canUse();
            }
        });
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    /** Hanging, it sways (idle); fallen, it crawls (move). */
    @Override
    protected boolean moving(boolean walking) {
        return !hanging && walking;
    }

    @Override
    public void travel(Vec3 input) {
        super.travel(hanging ? Vec3.ZERO : input);
        if (hanging) {
            this.setDeltaMovement(Vec3.ZERO);
        }
    }

    @Override
    public boolean isPushable() {
        return !hanging;
    }

    @Override
    protected void checkFallDamage(double ya, boolean onGround, BlockState onState, BlockPos pos) {
        if (!hanging) {
            super.checkFallDamage(ya, onGround, onState, pos);
        }
    }

    private boolean ceiling() {
        BlockPos above = BlockPos.containing(this.getX(), this.getY() + this.getBbHeight() + 0.2, this.getZ());
        return this.level().getBlockState(above).isFaceSturdy(this.level(), above, Direction.DOWN);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        boolean hurt = super.hurtServer(level, source, damage);
        if (hurt && this.isAlive()) {
            if (prey != null) {
                struck += damage;
            }
            if (inkCooldown <= 0) {
                ink(level);
            }
        }
        return hurt;
    }

    /** A cloud of ink: the prey falls free and everyone near is blinded for a moment. */
    private void ink(ServerLevel level) {
        inkCooldown = 100;
        level.sendParticles(ParticleTypes.SQUID_INK, this.getX(), this.getY() + 0.6, this.getZ(), 60, 1.2, 1.0, 1.2, 0.05);
        specialSound(1.5F);
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(5.0))) {
            if (!player.isCreative() && !player.isSpectator()) {
                player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0), this);
            }
        }
        if (prey != null) {
            letGo();
        }
    }

    private void letGo() {
        prey = null;
        hauled = 0;
        struck = 0.0F;
        grabCooldown = 120;
    }

    private boolean reachable(Player player) {
        if (player.isCreative() || player.isSpectator() || player.getY() > this.getY()) {
            return false;
        }
        return player.distanceToSqr(this.getX(), this.getY(), this.getZ()) < REACH * REACH && this.hasLineOfSight(player);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (inkCooldown > 0) {
            inkCooldown--;
        }
        if (hanging && this.tickCount % 20 == 0 && !ceiling()) {
            // Its hold is gone: it drops and crawls.
            hanging = false;
            this.setNoGravity(false);
            letGo();
        }
        if (!hanging) {
            return;
        }
        if (prey == null) {
            if (grabCooldown > 0) {
                grabCooldown--;
                return;
            }
            if (this.tickCount % 5 == 0) {
                for (Player player : level.players()) {
                    if (reachable(player)) {
                        prey = player;
                        hauled = 0;
                        struck = 0.0F;
                        act("special");
                        specialSound(1.2F);
                        break;
                    }
                }
            }
            return;
        }
        LivingEntity held = prey;
        hauled++;
        if (!held.isAlive() || held.level() != level || hauled > HAUL || struck >= FREE || held.distanceToSqr(this) > (REACH + 3) * (REACH + 3)
                || (held instanceof Player player && (player.isCreative() || player.isSpectator()))) {
            letGo();
            return;
        }
        // Hauled up on a tentacle towards the beak, under the body.
        Vec3 beak = this.position().add(0, -held.getBbHeight() * 0.6, 0);
        Vec3 pull = beak.subtract(held.position()).scale(0.2);
        held.setDeltaMovement(pull.length() > 0.6 ? pull.normalize().scale(0.6) : pull);
        held.syncVelocity = true;
        held.resetFallDistance();
        if (hauled % 3 == 0) {
            // The tentacle, drawn as a line of pale dust.
            Vec3 from = this.position().add(0, 0.2, 0);
            Vec3 to = held.position().add(0, held.getBbHeight() * 0.7, 0);
            for (int i = 1; i < 8; i++) {
                Vec3 at = from.lerp(to, i / 8.0);
                level.sendParticles(new DustParticleOptions(0xD8C8D8, 1.0F), at.x, at.y, at.z, 1, 0, 0, 0, 0);
            }
        }
        if (hauled % 20 == 0) {
            act("attack");
            held.hurtServer(level, this.damageSources().mobAttack(this), 2.0F);
        }
    }
}
