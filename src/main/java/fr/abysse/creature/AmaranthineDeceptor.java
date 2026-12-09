package fr.abysse.creature;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Amaranthine-Deceptor (layer 4, in the field of eternal flowers): a swarm of tiny parasites that
 * passes for a clump of amaranth flowers. A walker who comes within 3 blocks is covered at once:
 * the swarm clings to the shoulders and feeds (1 damage a second, hunger, weakness). It cannot be
 * struck where it clings; it lets go if its host crouches still for 2 s to brush it off, goes into
 * water, or after 10 s, sated; then it settles among the flowers again for 15 s.
 */
public class AmaranthineDeceptor extends AbyssCreature implements Enemy {
    /** Network id of the player it clings to, -1 when settled (both sides keep it on the shoulders). */
    private static final EntityDataAccessor<Integer> HOST = SynchedEntityData.defineId(AmaranthineDeceptor.class, EntityDataSerializers.INT);
    private static final int FEED = 200;
    private static final int BRUSH = 40;

    private @Nullable UUID host;
    private int feeding;
    private int brushed;
    private int settle;

    public AmaranthineDeceptor(EntityType<? extends AmaranthineDeceptor> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 6.0)
                .add(Attributes.MOVEMENT_SPEED, 0.0)
                .add(Attributes.ATTACK_DAMAGE, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(HOST, -1);
    }

    @Override
    public String creature() {
        return "amaranthine_deceptor";
    }

    /** Clinging, the swarm boils (the move loop); settled, it sways like flowers (idle). */
    @Override
    protected boolean moving(boolean walking) {
        return clinging();
    }

    private boolean clinging() {
        return this.entityData.get(HOST) >= 0;
    }

    @Override
    public boolean isPickable() {
        // Nobody can strike the swarm on their own shoulders.
        return !clinging() && super.isPickable();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(Entity entity) {
    }

    @Override
    protected void doPush(Entity entity) {
        // Settled it is a clump of flowers; clinging it rides its host: it never shoves anyone.
    }

    @Override
    public void travel(Vec3 input) {
        if (!clinging()) {
            super.travel(Vec3.ZERO);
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
    public boolean shouldBeSaved() {
        // A swarm clinging to someone is not left floating in the world by a save.
        return !clinging() && super.shouldBeSaved();
    }

    private @Nullable ServerPlayer host(ServerLevel level) {
        return host != null && level.getEntity(host) instanceof ServerPlayer player ? player : null;
    }

    @Override
    public void tick() {
        super.tick();
        if (clinging()) {
            Entity player = this.level().getEntity(this.entityData.get(HOST));
            if (player != null) {
                // On the shoulders, behind the head.
                Vec3 back = player.getLookAngle().multiply(1, 0, 1);
                back = back.lengthSqr() < 0.01 ? Vec3.ZERO : back.normalize().scale(-0.5);
                this.setPos(player.getX() + back.x, player.getY() + player.getBbHeight() - 0.55, player.getZ() + back.z);
                this.setDeltaMovement(player.getDeltaMovement());
            }
        }
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (!clinging()) {
            if (settle > 0) {
                settle--;
                return;
            }
            if (this.tickCount % 5 == 0) {
                Player near = level.getNearestPlayer(this, 3.0);
                if (near instanceof ServerPlayer player && !player.isCreative() && !player.isSpectator()) {
                    cling(player);
                }
            }
            return;
        }
        ServerPlayer player = host(level);
        feeding++;
        if (player == null || !player.isAlive() || player.isCreative() || player.isSpectator()) {
            letGo(level);
            return;
        }
        brushed = player.isCrouching() && player.getDeltaMovement().horizontalDistanceSqr() < 0.003 ? brushed + 1 : 0;
        if (feeding > FEED || brushed >= BRUSH || player.isInWater()) {
            letGo(level);
            return;
        }
        if (feeding % 20 == 0) {
            act("attack");
            player.hurtServer(level, devoured(), 1.0F);
            player.causeFoodExhaustion(2.0F);
            player.addEffect(new MobEffectInstance(MobEffects.HUNGER, 60, 0), this);
            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0), this);
        }
    }

    private void cling(ServerPlayer player) {
        host = player.getUUID();
        feeding = 0;
        brushed = 0;
        this.entityData.set(HOST, player.getId());
        this.noPhysics = true;
        this.setNoGravity(true);
        act("special");
        specialSound(1.5F);
    }

    /** Falls off its host and settles in the flowers nearby for a while. */
    private void letGo(ServerLevel level) {
        ServerPlayer player = host(level);
        host = null;
        this.entityData.set(HOST, -1);
        this.noPhysics = false;
        this.setNoGravity(false);
        settle = 300;
        if (player != null) {
            Vec3 away = player.position().add(this.getRandom().nextGaussian() * 2.0, 0.5, this.getRandom().nextGaussian() * 2.0);
            if (level.noCollision(this, this.getType().getSpawnAABB(away.x, away.y, away.z))) {
                this.setPos(away.x, away.y, away.z);
            }
        }
        this.setDeltaMovement(Vec3.ZERO);
    }
}
