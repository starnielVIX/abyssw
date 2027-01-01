package fr.abysse.camp;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.util.GeckoLibUtil;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * A Seeker of the camp in the inverted forest: the chief, the doctor, the quartermaster, the artisan, the cartographer,
 * the cook, two lookouts, the ferryman of the lift and the apprentice. By day it keeps to its place of work in the moss
 * ball, at night it sleeps in its bed in the dormitory. Right-click to talk ({@link SeekerTalk}). Nothing but a command
 * can hurt it.
 */
public class Seeker extends PathfinderMob implements GeoEntity, Merchant {
    private static final EntityDataAccessor<Integer> ROLE = SynchedEntityData.defineId(Seeker.class, EntityDataSerializers.INT);

    static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
    static final RawAnimation TALK = RawAnimation.begin().thenPlay("talk");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private BlockPos home = BlockPos.ZERO;
    private BlockPos work = BlockPos.ZERO;
    private @Nullable Player tradingPlayer;
    private MerchantOffers offers = new MerchantOffers();
    /** Ticks the citizen still waits for the player who spoke to it. */
    private int listening;
    private @Nullable Player listener;
    /** How long a citizen waits for an answer after a word: 30 s. */
    private static final int LISTEN = 600;

    public Seeker(EntityType<? extends Seeker> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.getNavigation().setCanOpenDoors(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.FOLLOW_RANGE, 64.0);
    }

    /** Gives a new citizen its trade, home and place of work. */
    void setup(SeekerRole role, BlockPos home, BlockPos work) {
        this.entityData.set(ROLE, role.ordinal());
        this.home = home;
        this.work = work;
        this.setCustomName(Component.translatable("entity.abysse.seekers." + role.id()));
    }

    /** Placed with a spawn egg: no bed nor place of work in the camp, so it does not stand for its role there. */
    boolean placed() {
        return work.equals(BlockPos.ZERO);
    }

    public SeekerRole role() {
        return SeekerRole.byIndex(this.entityData.get(ROLE));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ROLE, 0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        this.goalSelector.addGoal(2, new HomeGoal());
        this.goalSelector.addGoal(3, new WorkGoal());
        this.goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(5, new RandomLookAroundGoal(this));
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("role", this.entityData.get(ROLE));
        output.store("home", BlockPos.CODEC, home);
        output.store("work", BlockPos.CODEC, work);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.entityData.set(ROLE, input.getIntOr("role", 0));
        this.home = input.read("home", BlockPos.CODEC).orElse(BlockPos.ZERO);
        this.work = input.read("work", BlockPos.CODEC).orElse(BlockPos.ZERO);
    }

    @Override
    public boolean removeWhenFarAway(double distanceSqr) {
        return false;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        // Only a command (/kill) reaches a citizen.
        return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && super.hurtServer(level, source, damage);
    }

    @Override
    public boolean isPushable() {
        return tradingPlayer == null;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !this.isAlive()) {
            return InteractionResult.PASS;
        }
        if (!this.level().isClientSide() && player instanceof ServerPlayer serverPlayer) {
            SeekerTalk.greet(serverPlayer, this);
        }
        return InteractionResult.SUCCESS;
    }

    /** Plays the talking animation on every client that sees this citizen. */
    void gesture(Player player) {
        this.triggerAnim("main", "talk");
        this.getLookControl().setLookAt(player);
        // It stops to listen for the answer.
        this.listener = player;
        this.listening = LISTEN;
        this.getNavigation().stop();
    }

    /** Busy with a player: trading, or waiting for an answer. */
    private boolean busy() {
        return tradingPlayer != null || listening > 0;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (listening > 0) {
            listening--;
            if (listener != null && listener.isAlive() && distanceToSqr(listener) < 12 * 12) {
                this.getLookControl().setLookAt(listener);
            } else {
                listening = 0;
            }
        }
    }

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.VILLAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.VILLAGER_DEATH;
    }

    private boolean night() {
        return this.level().isDarkOutside();
    }

    /** At night: to bed, and there until the morning. */
    private final class HomeGoal extends Goal {
        HomeGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return night() && !busy() && !home.equals(BlockPos.ZERO)
                    && distanceToSqr(home.getX() + 0.5, home.getY(), home.getZ() + 0.5) > 1.5 * 1.5;
        }

        @Override
        public boolean canContinueToUse() {
            return night() && !busy() && !getNavigation().isDone();
        }

        @Override
        public void start() {
            getNavigation().moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 0.6);
        }
    }

    /** By day: back to the place of work, then a few steps around it. */
    private final class WorkGoal extends Goal {
        private int pause;

        WorkGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (night() || busy() || work.equals(BlockPos.ZERO) || --pause > 0) {
                return false;
            }
            pause = 80 + getRandom().nextInt(160);
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return !getNavigation().isDone() && !night() && !busy();
        }

        @Override
        public void start() {
            double distance = Math.sqrt(distanceToSqr(work.getX() + 0.5, work.getY(), work.getZ() + 0.5));
            int range = role() == SeekerRole.FERRYMAN || role().id().startsWith("lookout") ? 1 : 2;
            if (distance > range + 2) {
                getNavigation().moveTo(work.getX() + 0.5, work.getY(), work.getZ() + 0.5, 0.6);
                return;
            }
            for (int attempt = 0; attempt < 8; attempt++) {
                int x = work.getX() + getRandom().nextInt(2 * range + 1) - range;
                int z = work.getZ() + getRandom().nextInt(2 * range + 1) - range;
                if (getNavigation().moveTo(x + 0.5, work.getY(), z + 0.5, 0.5)) {
                    return;
                }
            }
        }
    }

    // ------------------------------------------------------------------------------- trade

    /** Opens the trade with a player, with the offers of their whistle. */
    void trade(ServerPlayer player) {
        this.offers = SeekerTrades.offers(role(), role() == SeekerRole.CARTOGRAPHER ? SeekerTalk.faultMap(player) : null);
        setTradingPlayer(player);
        gesture(player);
        openTradingScreen(player, this.getDisplayName(), 0);
    }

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
        return offers;
    }

    @Override
    public void overrideOffers(MerchantOffers offers) {
        this.offers = offers;
    }

    @Override
    public void notifyTrade(MerchantOffer offer) {
        offer.increaseUses();
        if (tradingPlayer != null) {
            gesture(tradingPlayer);
        }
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
        return SoundEvents.VILLAGER_YES;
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
        controllers.add(new AnimationController<Seeker>("main", 5,
                test -> test.setAndContinue(test.isMoving() ? WALK : IDLE)).triggerableAnim("talk", TALK));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
