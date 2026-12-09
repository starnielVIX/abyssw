package fr.abysse.creature;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Glimmerbell (layer 5, over the Sea of Corpses): a drifting bell of pale flesh, lit from within,
 * trailing glowing threads. It has no mouth and harms nobody by itself; it feeds the sea. Whoever
 * looks at it for a second and a half (within 20 blocks) is enthralled: for 4 s their feet carry
 * them towards the light, over the edge and into the water if nothing stops them, while the bell
 * sinks to the surface to lead them in. Crouching (the body holds on to the edge) or striking the
 * bell breaks the spell; a walker it let go is not caught again for 10 s.
 */
public class Glimmerbell extends AbyssCreature implements Enemy {
    private static final double SIGHT = 20.0;
    private static final int GAZE = 30;
    private static final int THRALL = 80;
    private static final int RESPITE = 200;

    /** Per player: ticks spent looking at it, then (negative) ticks left enthralled, or the respite. */
    private final Map<UUID, int[]> watchers = new HashMap<>();
    private @Nullable UUID thrall;
    private int thrallFor;
    private @Nullable Vec3 drift;

    public Glimmerbell(EntityType<? extends Glimmerbell> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 12.0)
                .add(Attributes.MOVEMENT_SPEED, 0.1)
                .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    @Override
    public String creature() {
        return "glimmerbell";
    }

    @Override
    protected boolean moving(boolean walking) {
        return thrall != null;
    }

    @Override
    public void travel(Vec3 input) {
        this.move(MoverType.SELF, this.getDeltaMovement());
        this.setDeltaMovement(this.getDeltaMovement().scale(0.9));
    }

    @Override
    protected void checkFallDamage(double ya, boolean onGround, BlockState onState, BlockPos pos) {
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        boolean hurt = super.hurtServer(level, source, damage);
        if (hurt) {
            release(level);
        }
        return hurt;
    }

    private @Nullable ServerPlayer thrall(ServerLevel level) {
        return thrall != null && level.getPlayerByUUID(thrall) instanceof ServerPlayer player ? player : null;
    }

    private void release(ServerLevel level) {
        ServerPlayer player = thrall(level);
        if (player != null) {
            watchers.put(player.getUUID(), new int[] {-RESPITE});
            player.sendOverlayMessage(Component.translatable("abysse.glimmerbell.free").withStyle(ChatFormatting.GRAY));
        }
        thrall = null;
    }

    private boolean looksAtMe(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 to = this.position().add(0, this.getBbHeight() * 0.5, 0).subtract(eye);
        double distance = to.length();
        return distance < SIGHT && distance > 0.1 && player.getViewVector(1.0F).dot(to.scale(1.0 / distance)) > 0.97 && player.hasLineOfSight(this);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (this.tickCount % 3 == 0) {
            level.sendParticles(ParticleTypes.GLOW, this.getX(), this.getY() + 0.3, this.getZ(), 1, 0.3, 0.4, 0.3, 0.0);
        }
        ServerPlayer held = thrall(level);
        if (held != null) {
            enthral(level, held);
            return;
        }
        thrall = null;
        // Drifting slowly in the air over the water.
        if (drift == null || this.position().distanceToSqr(drift) < 1.0 || this.random.nextInt(200) == 0) {
            drift = this.position().add(this.random.nextInt(17) - 8, this.random.nextInt(5) - 2, this.random.nextInt(17) - 8);
            if (!level.noCollision(this, this.getBoundingBox().move(drift.subtract(this.position())))) {
                drift = null;
            }
        }
        if (drift != null) {
            this.setDeltaMovement(this.getDeltaMovement().lerp(drift.subtract(this.position()).normalize().scale(0.04), 0.05));
        }
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(SIGHT))) {
            if (player.isCreative() || player.isSpectator()) {
                continue;
            }
            int[] watch = watchers.computeIfAbsent(player.getUUID(), id -> new int[] {0});
            if (watch[0] < 0) {
                watch[0]++;
                continue;
            }
            watch[0] = looksAtMe(player) ? watch[0] + 1 : Math.max(0, watch[0] - 2);
            if (watch[0] >= GAZE) {
                watch[0] = 0;
                thrall = player.getUUID();
                thrallFor = THRALL;
                act("special");
                specialSound(1.5F);
                player.sendOverlayMessage(Component.translatable("abysse.glimmerbell.lured").withStyle(ChatFormatting.AQUA));
                break;
            }
        }
    }

    /** The walker's feet carry them towards the light; the bell sinks to the water to lead them in. */
    private void enthral(ServerLevel level, ServerPlayer player) {
        if (--thrallFor <= 0 || !player.isAlive() || player.isCreative() || player.isSpectator() || player.isCrouching()
                || player.distanceTo(this) > SIGHT + 8.0) {
            release(level);
            return;
        }
        Vec3 to = this.position().subtract(player.position()).multiply(1, 0, 1);
        if (to.lengthSqr() > 1.0) {
            Vec3 step = to.normalize().scale(0.13);
            Vec3 motion = player.getDeltaMovement();
            player.setDeltaMovement(step.x, motion.y, step.z);
            player.syncVelocity = true;
        }
        player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 60, 0, false, false));
        if (thrallFor % 20 == 0) {
            this.playSound(CreatureSounds.get(creature(), CreatureSounds.Kind.AMBIENT), 1.2F, 1.4F);
        }
        // Sinks towards the water below it, never into it.
        BlockPos below = this.blockPosition().below(2);
        boolean water = !level.getFluidState(below).isEmpty() || !level.getFluidState(below.below()).isEmpty();
        this.setDeltaMovement(this.getDeltaMovement().lerp(new Vec3(0, water ? 0.0 : -0.06, 0), 0.1));
    }
}
