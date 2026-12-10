package fr.abysse.town;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.util.GeckoLibUtil;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * The sails of a windmill of Orth: four lattice arms turning slowly on the axle of the mill. Placed once at
 * generation in the block in front of the axle; nothing touches it, nothing moves it, it is never in the way
 * (no collision, cannot be hit), and it stays where the mill stands.
 */
public class MillSails extends Entity implements GeoEntity {
    static final RawAnimation SPIN = RawAnimation.begin().thenLoop("spin");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public MillSails(EntityType<? extends MillSails> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    /** Puts the sails on a hub {x, y, z, facing 0 north / 1 east / 2 south / 3 west} during generation. */
    public static void place(WorldGenLevel level, int[] hub) {
        MillSails sails = Orth.SAILS.get().create(level.getLevel(), EntitySpawnReason.STRUCTURE);
        if (sails == null) {
            return;
        }
        float yaw = switch (hub[3]) {
            case 0 -> 180.0F;
            case 1 -> -90.0F;
            case 2 -> 0.0F;
            default -> 90.0F;
        };
        sails.snapTo(hub[0] + 0.5, hub[1], hub[2] + 0.5, yaw, 0.0F);
        level.addFreshEntity(sails);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        // Nothing to sync: the sails only turn on the client.
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        // Position and facing are all the sails keep, and the entity saves those itself.
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        // Position and facing are all the sails keep, and the entity saves those itself.
    }

    @Override
    public void tick() {
        // Fixed in place: no motion, no gravity; only the age moves on.
        this.tickCount++;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    @Override
    public PushReaction getPistonPushReaction() {
        return PushReaction.IMMOVEABLE;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        // The sails are 15 blocks across, seen from far over the plateau.
        return distance < 160.0 * 160.0;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<MillSails>("spin", 0, test -> test.setAndContinue(SPIN)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
