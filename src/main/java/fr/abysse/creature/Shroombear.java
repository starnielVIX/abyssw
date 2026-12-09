package fr.abysse.creature;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Shroombear (layer 4, the Goblet of Giants): a heavy grazer whose back is a garden of mushroom
 * caps. It lets walkers be unless they come within 4 blocks or strike it. Every blow it takes
 * shakes a cloud of spores out of its caps (nausea and weakness for whoever breathes it, once
 * every 6 s). Badly hurt (under a third of its health) it curls up under its caps for 5 s: blows
 * barely reach it (a quarter of the damage) and it mends, once every 30 s.
 */
public class Shroombear extends AbyssCreature implements Enemy {
    private static final int SPORE_COOLDOWN = 120;
    private static final int CURL = 100;
    private static final int CURL_COOLDOWN = 600;

    private int sporeCooldown;
    private int curled;
    private int curlCooldown;

    public Shroombear(EntityType<? extends Shroombear> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 60.0)
                .add(Attributes.MOVEMENT_SPEED, 0.22)
                .add(Attributes.ATTACK_DAMAGE, 8.0)
                .add(Attributes.ARMOR, 4.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.7)
                .add(Attributes.FOLLOW_RANGE, 20.0);
    }

    @Override
    public String creature() {
        return "shroombear";
    }

    @Override
    protected boolean moving(boolean walking) {
        return walking && curled == 0;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.1, true));
        this.goalSelector.addGoal(5, new RandomStrollGoal(this, 0.6, 160));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        // It only minds those who come right up to it.
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
                (target, level) -> target.distanceToSqr(this) < 16.0));
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        boolean hurt = super.hurtServer(level, source, curled > 0 ? damage * 0.25F : damage);
        if (hurt && this.isAlive()) {
            if (sporeCooldown <= 0) {
                spores(level);
            }
            if (curled == 0 && curlCooldown <= 0 && this.getHealth() < this.getMaxHealth() / 3.0F) {
                curled = CURL;
                curlCooldown = CURL_COOLDOWN;
                act("special");
                specialSound(1.5F);
            }
        }
        return hurt;
    }

    /** A cloud of spores shaken out of its caps. */
    private void spores(ServerLevel level) {
        sporeCooldown = SPORE_COOLDOWN;
        AreaEffectCloud cloud = new AreaEffectCloud(level, this.getX(), this.getY() + 0.5, this.getZ());
        cloud.setOwner(this);
        cloud.setRadius(3.0F);
        cloud.setRadiusPerTick(-0.015F);
        cloud.setDuration(100);
        cloud.setWaitTime(0);
        cloud.setCustomParticle(ParticleTypes.SPORE_BLOSSOM_AIR);
        cloud.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 120, 0));
        cloud.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 0));
        level.addFreshEntity(cloud);
        level.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, this.getX(), this.getY() + 1.2, this.getZ(), 40, 1.0, 0.6, 1.0, 0.02);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (sporeCooldown > 0) {
            sporeCooldown--;
        }
        if (curlCooldown > 0) {
            curlCooldown--;
        }
    }

    @Override
    public void tick() {
        super.tick();
        // Counted here: while curled up it is immobile, and an immobile mob runs no AI step.
        if (!this.level().isClientSide() && curled > 0) {
            // Curled up under its caps: it does not move and it mends.
            curled--;
            this.getNavigation().stop();
            if (curled % 10 == 0) {
                this.heal(1.0F);
            }
        }
    }

    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || curled > 0;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("curl_cooldown", curlCooldown);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.curlCooldown = input.getIntOr("curl_cooldown", 0);
    }
}
