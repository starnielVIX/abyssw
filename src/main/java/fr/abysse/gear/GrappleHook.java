package fr.abysse.gear;

import fr.abysse.item.AbysseItems;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The hook of the grappling hook: thrown, it bites into the first block it meets within
 * {@link #ROPE} blocks and holds its thrower on a rope of the length it took. On the rope the
 * thrower can neither fall farther away nor be hurt by the fall; jumping hauls in, crouching pays
 * out down to the full length. Using the grapple again, putting it away or going far lets go.
 *
 * <p>The rope pulls on the thrower's own client, where a player's movement is worked out; the server
 * keeps the hook, the length and the fall.
 */
public class GrappleHook extends ThrowableItemProjectile {
    /** Length of the rope. */
    public static final float ROPE = 32.0F;
    private static final float HAUL = 0.2F;
    private static final float PAY_OUT = 0.25F;
    private static final float SHORTEST = 1.5F;

    private static final EntityDataAccessor<Boolean> STUCK = SynchedEntityData.defineId(GrappleHook.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> LENGTH = SynchedEntityData.defineId(GrappleHook.class, EntityDataSerializers.FLOAT);

    /** The hook each player has out, on the server. */
    private static final Map<UUID, GrappleHook> OUT = new ConcurrentHashMap<>();

    public GrappleHook(EntityType<? extends GrappleHook> type, Level level) {
        super(type, level);
    }

    /** Throws a hook from a player, letting go of the one it had out. */
    static void throwFrom(Player player, ItemStack grapple) {
        release(player);
        GrappleHook hook = new GrappleHook(ExplorerGear.HOOK.get(), player.level());
        hook.setOwner(player);
        hook.setItem(new ItemStack(AbysseItems.GRAPPLING_HOOK.get()));
        hook.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
        hook.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.9F, 0.5F);
        player.level().addFreshEntity(hook);
        OUT.put(player.getUUID(), hook);
    }

    /** Lets go of the player's hook; false if it had none out. */
    static boolean release(Player player) {
        GrappleHook hook = OUT.remove(player.getUUID());
        if (hook == null || hook.isRemoved()) {
            return false;
        }
        hook.discard();
        return true;
    }

    /** The hook holding a player on its rope, if any (server). */
    static @Nullable GrappleHook holding(Player player) {
        GrappleHook hook = OUT.get(player.getUUID());
        return hook != null && !hook.isRemoved() && hook.stuck() ? hook : null;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(STUCK, false);
        entityData.define(LENGTH, ROPE);
    }

    @Override
    protected Item getDefaultItem() {
        return AbysseItems.GRAPPLING_HOOK.get();
    }

    boolean stuck() {
        return this.entityData.get(STUCK);
    }

    float length() {
        return this.entityData.get(LENGTH);
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        // It only bites into rock and wood.
        return false;
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        super.onHitBlock(hit);
        if (this.level().isClientSide()) {
            return;
        }
        Vec3 back = this.getDeltaMovement().normalize().scale(0.15);
        this.setPos(hit.getLocation().subtract(back));
        this.setDeltaMovement(Vec3.ZERO);
        this.entityData.set(STUCK, true);
        Entity owner = this.getOwner();
        float length = owner == null ? ROPE : (float) Math.min(ROPE, Math.max(SHORTEST, owner.position().distanceTo(this.position())));
        this.entityData.set(LENGTH, length);
        this.level().playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1.0F, 0.8F);
    }

    @Override
    public void tick() {
        Entity owner = this.getOwner();
        if (!this.level().isClientSide()) {
            if (!(owner instanceof Player player) || !player.isAlive() || player.level() != this.level()
                    || !player.isHolding(stack -> stack.is(AbysseItems.GRAPPLING_HOOK.get()))
                    || player.position().distanceTo(this.position()) > (stuck() ? length() + 6.0 : ROPE)
                    || (!stuck() && this.tickCount > 60)) {
                if (owner != null) {
                    OUT.remove(owner.getUUID(), this);
                }
                this.discard();
                return;
            }
        }
        if (!stuck()) {
            super.tick();
            return;
        }
        this.setDeltaMovement(Vec3.ZERO);
        if (owner instanceof ServerPlayer player) {
            // The length follows the thrower's keys: jump hauls in, crouch pays out.
            Input input = player.getLastClientInput();
            float length = length();
            if (input.jump()) {
                length = Math.max(SHORTEST, length - HAUL);
            } else if (input.shift()) {
                length = Math.min(ROPE, length + PAY_OUT);
            }
            this.entityData.set(LENGTH, length);
            if (player.position().distanceTo(this.position()) < length + 1.5) {
                player.resetFallDistance();
            }
        } else if (this.level().isClientSide() && owner instanceof Player player && player.isLocalPlayer()) {
            hang(player);
        }
    }

    /** The rope on its thrower (own client, where its movement is worked out): holds the length. */
    private void hang(Player player) {
        float length = length();
        Vec3 from = this.position();
        Vec3 offset = player.position().add(0.0, player.getBbHeight() * 0.5, 0.0).subtract(from);
        double distance = offset.length();
        if (distance > length && distance > 0.01) {
            Vec3 out = offset.scale(1.0 / distance);
            Vec3 motion = player.getDeltaMovement();
            double away = motion.dot(out);
            if (away > 0.0) {
                motion = motion.subtract(out.scale(away));
            }
            // Pulled back to the length of the rope; a little damping keeps the swing calm.
            motion = motion.subtract(out.scale((distance - length) * 0.4)).scale(0.98);
            player.setDeltaMovement(motion);
            player.resetFallDistance();
        }
    }
}
