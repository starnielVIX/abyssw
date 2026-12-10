package fr.abysse.creature;

import fr.abysse.relic.Relics;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Hollow Hound (layer 7): a lean eyeless hound, ribs showing through grey hide, with great cupped
 * ears. Blind, the pack hunts by ear: a running walker is heard 24 blocks away, a walking one 14,
 * one who crouches or stands still only within 3. What one hound hears, the pack within 16 blocks
 * runs to. They go where the sound was and cast about there; once the sound is lost they give up.
 * A blow tells them exactly where the striker is.
 */
public class HollowHound extends AbyssCreature implements Enemy {
    private static final double PACK = 16.0;
    private static final int SEARCH = 100;

    private @Nullable Vec3 heardAt;
    private int searching;

    public HollowHound(EntityType<? extends HollowHound> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 22.0)
                .add(Attributes.MOVEMENT_SPEED, 0.33)
                .add(Attributes.ATTACK_DAMAGE, 5.0)
                .add(Attributes.ARMOR, 2.0)
                .add(Attributes.FOLLOW_RANGE, 32.0)
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    public String creature() {
        return "hollow_hound";
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.25, false));
        this.goalSelector.addGoal(6, new RandomStrollGoal(this, 0.7, 120));
    }

    /** How far away the player can be heard, by how it moves (Silent Sandals walk like a crouch). */
    private static double loudness(ServerPlayer player) {
        if (player.isCrouching() || Relics.silent(player)) {
            return 3.0;
        }
        if (player.isSprinting()) {
            return 24.0;
        }
        Vec3 moved = player.getKnownMovement();
        return moved.horizontalDistanceSqr() > 0.0025 || !player.onGround() ? 14.0 : 3.0;
    }

    private @Nullable ServerPlayer hear(ServerLevel level) {
        ServerPlayer heard = null;
        double best = Double.MAX_VALUE;
        for (ServerPlayer player : level.players()) {
            if (player.isCreative() || player.isSpectator() || !player.isAlive()) {
                continue;
            }
            double reach = loudness(player);
            double distance = player.distanceToSqr(this);
            if (distance < reach * reach && distance < best) {
                heard = player;
                best = distance;
            }
        }
        return heard;
    }

    /** The whole pack runs to the sound. */
    private void alert(ServerLevel level, LivingEntity source) {
        for (HollowHound hound : level.getEntitiesOfClass(HollowHound.class, this.getBoundingBox().inflate(PACK))) {
            hound.heardAt = source.position();
            hound.searching = SEARCH;
            if (hound.getTarget() == null) {
                hound.setTarget(source);
            }
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        boolean hurt = super.hurtServer(level, source, damage);
        if (hurt && this.isAlive() && source.getEntity() instanceof LivingEntity attacker) {
            alert(level, attacker);
        }
        return hurt;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (this.tickCount % 5 != 0) {
            return;
        }
        ServerPlayer heard = hear(level);
        if (heard != null) {
            if (this.getTarget() != heard) {
                // A head jerks up: it has heard something.
                act("special");
                specialSound(1.2F);
            }
            this.setTarget(heard);
            alert(level, heard);
            return;
        }
        LivingEntity target = this.getTarget();
        if (target != null && target.distanceToSqr(this) > 9.0) {
            // The sound is lost: cast about where it was last heard.
            this.setTarget(null);
        }
        if (heardAt != null && searching > 0) {
            searching -= 5;
            if (this.position().distanceToSqr(heardAt) > 4.0) {
                this.getNavigation().moveTo(heardAt.x, heardAt.y, heardAt.z, 1.0);
            } else if (this.tickCount % 20 == 0) {
                level.sendParticles(ParticleTypes.POOF, this.getX(), this.getY() + 0.3, this.getZ(), 2, 0.3, 0.1, 0.3, 0.0);
                this.getNavigation().moveTo(heardAt.x + this.random.nextInt(7) - 3, heardAt.y, heardAt.z + this.random.nextInt(7) - 3, 0.8);
            }
            if (searching <= 0) {
                heardAt = null;
            }
        }
    }
}
