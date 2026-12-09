package fr.abysse.elevator;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * The cabin of the elevator of the Ido Front: an invisible vehicle that carries its riders (and
 * the block displays that draw its floor and its frame) down the glass shaft at a constant speed,
 * then goes back up empty. It is never saved: {@link AbyssElevator} creates it again at the top
 * whenever the Front is loaded and the cabin is missing.
 */
public final class ElevatorCabin extends Entity {
    /** Idle at the top, going down with riders, going back up empty. */
    public enum Motion { IDLE, DOWN, UP }

    private static final EntityDataAccessor<Integer> MOTION = SynchedEntityData.defineId(ElevatorCabin.class, EntityDataSerializers.INT);

    /** Feet height at the top and at the bottom, in the Y of this level (set by the elevator). */
    double topY;
    double bottomY;
    /** Riders allowed to leave (arrival, logout, death). */
    boolean releasing;

    public ElevatorCabin(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public Motion motion() {
        return Motion.values()[this.entityData.get(MOTION)];
    }

    void setMotion(Motion motion) {
        this.entityData.set(MOTION, motion.ordinal());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(MOTION, Motion.IDLE.ordinal());
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel)) {
            return;
        }
        switch (motion()) {
            case IDLE -> {
            }
            case DOWN -> {
                double y = getY() - AbyssElevator.SPEED;
                if (y <= bottomY) {
                    setPos(getX(), bottomY, getZ());
                    AbyssElevator.arrive(this);
                } else {
                    setPos(getX(), y, getZ());
                }
            }
            case UP -> {
                double y = getY() + AbyssElevator.SPEED * AbyssElevator.RETURN_FACTOR;
                if (y >= topY) {
                    setPos(getX(), topY, getZ());
                    setMotion(Motion.IDLE);
                } else {
                    setPos(getX(), y, getZ());
                }
            }
        }
    }

    /** Players riding the cabin. */
    public List<Player> riders() {
        List<Player> riders = new ArrayList<>();
        for (Entity passenger : getPassengers()) {
            if (passenger instanceof Player player) {
                riders.add(player);
            }
        }
        return riders;
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return getPassengers().size() < 24;
    }

    /** Riders stand, spread over the 3 × 3 floor; the displays sit at the cabin's own position. */
    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
        if (!(passenger instanceof Player)) {
            return Vec3.ZERO;
        }
        int index = riders().indexOf(passenger);
        if (index < 0) {
            return Vec3.ZERO;
        }
        int slot = index % 9;
        return new Vec3((slot % 3 - 1) * 0.75, 0.0, (slot / 3 - 1) * 0.75);
    }

    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public PushReaction getPistonPushReaction() {
        return PushReaction.IGNORE_ENTITY;
    }

    @Override
    public boolean isIgnoringBlockTriggers() {
        return true;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    /** Never saved with the chunk (its block displays ride it, so they are not saved either). */
    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        // Never saved (see shouldBeSaved): nothing to read.
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        // Never saved (see shouldBeSaved): nothing to write.
    }
}
