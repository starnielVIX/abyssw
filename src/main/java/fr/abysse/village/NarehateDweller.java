package fr.abysse.village;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.util.GeckoLibUtil;
import fr.abysse.worldgen.shape.NarehateRole;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A dweller of the living city of the Narehates: one per role, each with its own body. By day it
 * keeps to its place of work, at night it goes home and sleeps in its bed. Right-click to talk
 * (dialogue, barter, quest). Only players can hurt it, and they pay for it ({@link NarehateLaw}).
 * The gatekeeper hunts the outcasts of the city.
 */
public class NarehateDweller extends PathfinderMob implements GeoEntity, Merchant {
    private static final EntityDataAccessor<Integer> ROLE = SynchedEntityData.defineId(NarehateDweller.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> SLEEPING = SynchedEntityData.defineId(NarehateDweller.class, EntityDataSerializers.BOOLEAN);

    static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
    static final RawAnimation SLEEP = RawAnimation.begin().thenLoop("sleep");
    static final RawAnimation TALK = RawAnimation.begin().thenPlay("talk");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private BlockPos bed = BlockPos.ZERO;
    private BlockPos work = BlockPos.ZERO;
    private @Nullable Player tradingPlayer;
    private @Nullable MerchantOffers offers;
    /** Ticks a dweller looks for its way home at night before it is found asleep in its bed. */
    private static final int MAX_WAY_HOME = 1200;
    /** Day of the last restock of the offers. */
    private long stockDay = -1;

    public NarehateDweller(EntityType<? extends NarehateDweller> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.ATTACK_DAMAGE, 3.0)
                .add(Attributes.FOLLOW_RANGE, 96.0);
    }

    /** Gives a new dweller its role, home and place of work. */
    void setup(NarehateRole role, BlockPos bed, BlockPos work) {
        this.entityData.set(ROLE, role.ordinal());
        this.bed = bed;
        this.work = work;
        this.setCustomName(Component.translatable("entity.abysse.narehate." + role.id()));
        if (role == NarehateRole.FERROW) {
            // The gatekeeper: tough and heavy-handed.
            this.getAttribute(Attributes.MAX_HEALTH).setBaseValue(160.0);
            this.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(14.0);
            this.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.32);
        }
        this.setHealth(this.getMaxHealth());
    }

    public NarehateRole role() {
        return NarehateRole.byIndex(this.entityData.get(ROLE));
    }

    public boolean sleeping() {
        return this.entityData.get(SLEEPING);
    }

    BlockPos bed() {
        return bed;
    }

    BlockPos work() {
        return work;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ROLE, 0);
        builder.define(SLEEPING, false);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.25, true));
        this.goalSelector.addGoal(2, new SleepGoal());
        this.goalSelector.addGoal(3, new WorkGoal());
        this.goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(5, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, false,
                (target, level) -> role() == NarehateRole.FERROW && target instanceof Player player
                        && NarehateLaw.outcast(player) && NarehateCity.inCity(level, target.blockPosition())));
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("role", this.entityData.get(ROLE));
        output.store("bed", BlockPos.CODEC, bed);
        output.store("work", BlockPos.CODEC, work);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.entityData.set(ROLE, input.getIntOr("role", 0));
        this.bed = input.read("bed", BlockPos.CODEC).orElse(BlockPos.ZERO);
        this.work = input.read("work", BlockPos.CODEC).orElse(BlockPos.ZERO);
    }

    @Override
    public boolean removeWhenFarAway(double distanceSqr) {
        return false;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        // The city keeps its dwellers from falls, fire and creatures: only a player can hurt them.
        if (!(source.getEntity() instanceof Player) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        if (sleeping()) {
            wake();
        }
        return super.hurtServer(level, source, damage);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !this.isAlive()) {
            return InteractionResult.PASS;
        }
        if (!this.level().isClientSide() && player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            NarehateTalk.greet(serverPlayer, this);
        }
        return InteractionResult.SUCCESS;
    }

    /** Plays the talking animation on every client that sees this dweller. */
    void gesture() {
        this.triggerAnim("main", "talk");
        this.getLookControl().setLookAt(this.tradingPlayer != null ? this.tradingPlayer : this);
    }

    @Override
    public boolean isPushable() {
        return !sleeping();
    }

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return sleeping() ? null : SoundEvents.ALLAY_AMBIENT_WITHOUT_ITEM;
    }

    @Override
    public float getVoicePitch() {
        // Each body its own voice.
        return 0.55F + role().ordinal() * 0.09F;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ALLAY_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ALLAY_DEATH;
    }

    // ------------------------------------------------------------------------------- sleep

    private void lieDown() {
        this.getNavigation().stop();
        this.entityData.set(SLEEPING, true);
        // On the bed, the head at its head.
        this.snapTo(bed.getX() + 0.5, bed.getY() + 0.5625, bed.getZ() + 0.2, 0.0F, 0.0F);
        this.setYHeadRot(0.0F);
        this.setYBodyRot(0.0F);
    }

    private void wake() {
        this.entityData.set(SLEEPING, false);
        this.snapTo(bed.getX() - 0.5, bed.getY(), bed.getZ() + 0.5, this.getYRot(), 0.0F);
    }

    private boolean night() {
        return this.level().isDarkOutside();
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (sleeping()) {
            this.setDeltaMovement(Vec3.ZERO);
        }
        // The gatekeeper lets go of a player who was pardoned or who left the city.
        if (!this.level().isClientSide() && this.getTarget() instanceof Player player
                && (!NarehateLaw.outcast(player) || !NarehateCity.inCity(this.level(), player.blockPosition()))) {
            this.setTarget(null);
        }
    }

    /** At night: home, into bed, asleep until the morning or until hurt. */
    private final class SleepGoal extends Goal {
        /** Ticks spent trying to get home this night. */
        private int trying;

        SleepGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK, Goal.Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return night() && getTarget() == null && tradingPlayer == null && !bed.equals(BlockPos.ZERO);
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            trying = 0;
        }

        @Override
        public void tick() {
            if (sleeping()) {
                return;
            }
            trying++;
            double distance = distanceToSqr(bed.getX() + 0.5, bed.getY(), bed.getZ() + 0.5);
            if (distance < 2.5 * 2.5 || trying > MAX_WAY_HOME) {
                // Home, or lost on the way for a minute: the dweller finds its bed in the dark.
                lieDown();
            } else if (getNavigation().isDone() && trying % 20 == 1) {
                getNavigation().moveTo(bed.getX() - 0.5, bed.getY(), bed.getZ() + 0.5, 0.8);
            }
        }

        @Override
        public void stop() {
            if (sleeping()) {
                wake();
            }
        }
    }

    /** By day: back to the place of work, then short walks around it. */
    private final class WorkGoal extends Goal {
        private int pause;

        WorkGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (night() || tradingPlayer != null || work.equals(BlockPos.ZERO)) {
                return false;
            }
            if (--pause > 0) {
                return false;
            }
            pause = 60 + getRandom().nextInt(140);
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return !getNavigation().isDone() && !night() && tradingPlayer == null;
        }

        @Override
        public void start() {
            double distance = Math.sqrt(distanceToSqr(work.getX() + 0.5, work.getY(), work.getZ() + 0.5));
            int range = role() == NarehateRole.TILDE ? 12 : role().work() == NarehateRole.Work.HOME ? 4 : 7;
            if (distance > range + 2) {
                getNavigation().moveTo(work.getX() + 0.5, work.getY(), work.getZ() + 0.5, 0.7);
                return;
            }
            for (int attempt = 0; attempt < 8; attempt++) {
                int x = work.getX() + getRandom().nextInt(2 * range + 1) - range;
                int z = work.getZ() + getRandom().nextInt(2 * range + 1) - range;
                if (getNavigation().moveTo(x + 0.5, work.getY(), z + 0.5, 0.55)) {
                    return;
                }
            }
        }
    }

    // ------------------------------------------------------------------------------- trade

    @Override
    public void setTradingPlayer(@Nullable Player player) {
        this.tradingPlayer = player;
        if (player != null) {
            this.getNavigation().stop();
        }
    }

    @Override
    public @Nullable Player getTradingPlayer() {
        return tradingPlayer;
    }

    @Override
    public MerchantOffers getOffers() {
        if (offers == null) {
            offers = NarehateTrades.offers(role());
        }
        long day = this.level().getOverworldClockTime() / 24000L;
        if (day != stockDay) {
            // A new day: the stalls are full again.
            stockDay = day;
            for (MerchantOffer offer : offers) {
                offer.resetUses();
            }
        }
        return offers;
    }

    @Override
    public void overrideOffers(MerchantOffers offers) {
        this.offers = offers;
    }

    @Override
    public void notifyTrade(MerchantOffer offer) {
        offer.increaseUses();
        gesture();
    }

    @Override
    public void notifyTradeUpdated(ItemStack itemStack) {
    }

    @Override
    public int getVillagerXp() {
        return 0;
    }

    @Override
    public void overrideXp(int xp) {
    }

    @Override
    public boolean showProgressBar() {
        return false;
    }

    @Override
    public SoundEvent getNotifyTradeSound() {
        return SoundEvents.ALLAY_ITEM_GIVEN;
    }

    @Override
    public boolean isClientSide() {
        return this.level().isClientSide();
    }

    @Override
    public boolean stillValid(Player player) {
        return tradingPlayer == player && this.isAlive() && player.isWithinEntityInteractionRange(this, 4.0);
    }

    // ------------------------------------------------------------------------------- animation

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<NarehateDweller>("main", 5, test -> {
            NarehateDweller dweller = test.animatable();
            if (dweller.sleeping()) {
                return test.setAndContinue(SLEEP);
            }
            return test.setAndContinue(test.isMoving() ? WALK : IDLE);
        }).triggerableAnim("talk", TALK));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
