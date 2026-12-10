package fr.abysse.town;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.util.GeckoLibUtil;
import fr.abysse.worldgen.shape.RingTerrain.District;
import java.util.EnumSet;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * An inhabitant of a decorative quarter of Orth: strolls around its doorstep, opens doors, mutters to
 * itself now and then (a grey line in the chat of the players close by). No trade, no errand. Nothing but a
 * command hurts it. Spawned by {@link Orth} near players and gone again once they are far away.
 */
public class Townsfolk extends PathfinderMob implements GeoEntity {
    private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(Townsfolk.class, EntityDataSerializers.INT);
    /** Lines each inhabitant may say, per quarter. */
    public static final int LINES = 4;
    /** Distance at which a muttered line is heard. */
    private static final double HEARD = 10.0;

    static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private BlockPos spot = BlockPos.ZERO;
    private int nextWord;

    public Townsfolk(EntityType<? extends Townsfolk> type, Level level) {
        super(type, level);
        this.getNavigation().setCanOpenDoors(true);
        this.nextWord = 200 + level.getRandom().nextInt(600);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.23)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    /** Look index: quarter ordinal × 2 + one of its two looks. */
    static int look(District district, int variant) {
        return district.ordinal() * 2 + (variant & 1);
    }

    /** Gives a new inhabitant its look and doorstep. */
    void setup(District district, int variant, BlockPos spot) {
        this.entityData.set(LOOK, look(district, variant));
        this.spot = spot;
        this.setCustomName(Component.translatable("entity.abysse.townsfolk." + name()));
    }

    public District district() {
        District[] all = District.values();
        return all[Math.floorMod(this.entityData.get(LOOK) / 2, all.length)];
    }

    /** The model and name of this inhabitant: {@code <quarter>_<0|1>}. */
    public String name() {
        return district().id + "_" + (this.entityData.get(LOOK) & 1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(LOOK, District.FAUBOURG.ordinal() * 2);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        this.goalSelector.addGoal(2, new StrollGoal());
        this.goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 6.0F));
        this.goalSelector.addGoal(4, new RandomLookAroundGoal(this));
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("look", this.entityData.get(LOOK));
        output.store("spot", BlockPos.CODEC, spot);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.entityData.set(LOOK, input.getIntOr("look", District.FAUBOURG.ordinal() * 2));
        this.spot = input.read("spot", BlockPos.CODEC).orElse(BlockPos.ZERO);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (this.level() instanceof ServerLevel level && --nextWord <= 0) {
            nextWord = 500 + this.getRandom().nextInt(700);
            mutter(level);
        }
    }

    /** Says one of the lines of its quarter to itself, heard by the players close by. */
    private void mutter(ServerLevel level) {
        String key = "abysse.townsfolk." + district().id + "." + this.getRandom().nextInt(LINES);
        Component line = Component.translatable("abysse.townsfolk.says", this.getDisplayName(), Component.translatable(key))
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(this) < HEARD * HEARD) {
                player.sendSystemMessage(line);
            }
        }
    }

    @Override
    public boolean removeWhenFarAway(double distanceSqr) {
        // Inhabitants only live around players: far from everyone they go home for good.
        return distanceSqr > 96.0 * 96.0;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        // Only a command (/kill) reaches an inhabitant.
        return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && super.hurtServer(level, source, damage);
    }

    /** Wanders within 8 blocks of its doorstep, pausing between walks. */
    private final class StrollGoal extends Goal {
        StrollGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return !spot.equals(BlockPos.ZERO) && getRandom().nextInt(80) == 0;
        }

        @Override
        public boolean canContinueToUse() {
            return !getNavigation().isDone();
        }

        @Override
        public void start() {
            double distance = Math.sqrt(distanceToSqr(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5));
            if (distance > 10.0) {
                getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 0.6);
                return;
            }
            for (int attempt = 0; attempt < 8; attempt++) {
                int x = spot.getX() + getRandom().nextInt(17) - 8;
                int z = spot.getZ() + getRandom().nextInt(17) - 8;
                int y = spot.getY() + getRandom().nextInt(7) - 3;
                if (getNavigation().moveTo(x + 0.5, y, z + 0.5, 0.5)) {
                    return;
                }
            }
        }
    }

    // ------------------------------------------------------------------------------- animation

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<Townsfolk>("main", 5,
                test -> test.setAndContinue(test.isMoving() ? WALK : IDLE)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
