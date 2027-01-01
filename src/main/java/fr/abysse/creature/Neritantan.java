package fr.abysse.creature;

import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.descent.AbyssZone;
import fr.abysse.worldgen.AbyssWorld;
import java.util.EnumSet;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/**
 * Neritantan (layers 3 and 7): a small peaceful rodent with huge ears and a long curled tail, living in groups in the
 * cave network of the Great Fault. It harms nobody.
 * <ul>
 *   <li>Its ears are its worth: when a hunting creature comes within 20 blocks it stands up and shrieks, and the whole
 *   group flees.</li>
 *   <li>It flees a fast approach: a player running within 12 blocks, or walking upright within 5 (a crouching player may
 *   come close). In the Great Fault it flees the way it knows, down the ways of the network towards the next junction
 *   below, then the next: following a fleeing group is following a way down (an involuntary guide).</li>
 *   <li>Hunted, it gives rabbit and hide (loot table). Fed berries by a crouching player it may be tamed (one chance in
 *   three per berry); a tamed neritantan no longer fears its owner and guides them down: it walks ahead to the next
 *   junction below, waits there for its owner to come within 6 blocks, then goes on. Right-click it to make it wait or
 *   go on. It never despawns.</li>
 * </ul>
 */
public class Neritantan extends AbyssCreature {
    private static final double HEARING = 20.0;
    private static final double RUN_SCARE = 12.0;
    private static final double WALK_SCARE = 5.0;
    /** Ticks a scare lasts: the flight goes on that long, junction after junction. */
    private static final int FLIGHT = 140;
    private int alarmCooldown;
    private int fleeing;
    private @Nullable UUID owner;
    private boolean waiting;

    public Neritantan(EntityType<? extends Neritantan> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 6.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 40.0);
    }

    @Override
    public String creature() {
        return "neritantan";
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new PanicGoal(this, 1.7));
        this.goalSelector.addGoal(2, new DownGoal(true));
        this.goalSelector.addGoal(3, new AvoidEntityGoal<>(this, AbyssCreature.class, creature -> creature instanceof Enemy,
                (float) HEARING, 1.3, 1.7, creature -> true));
        this.goalSelector.addGoal(4, new AvoidEntityGoal<>(this, Player.class, living -> scares(living), (float) RUN_SCARE,
                1.3, 1.7, living -> true));
        this.goalSelector.addGoal(5, new DownGoal(false));
        this.goalSelector.addGoal(6, new RandomStrollGoal(this, 0.8));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 10.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
    }

    /** Whether a player frightens it: running within 12 blocks, or upright within 5; never its owner. */
    private boolean scares(LivingEntity living) {
        if (!(living instanceof Player player) || player.isSpectator() || player.isCreative() || player.getUUID().equals(owner)) {
            return false;
        }
        double gap = this.distanceTo(player);
        return gap < RUN_SCARE && player.isSprinting() || gap < WALK_SCARE && !player.isShiftKeyDown();
    }

    public boolean tamed() {
        return owner != null;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (fleeing > 0) {
            fleeing--;
        }
        if (this.tickCount % 10 == 0 && !tamed()) {
            if (!level.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(RUN_SCARE), this::scares).isEmpty()) {
                scare(level, true);
            }
        }
        if (alarmCooldown > 0) {
            alarmCooldown--;
            return;
        }
        if (this.tickCount % 10 != 0) {
            return;
        }
        AABB around = this.getBoundingBox().inflate(HEARING);
        if (level.getEntitiesOfClass(AbyssCreature.class, around, creature -> creature instanceof Enemy && creature.isAlive()).isEmpty()) {
            return;
        }
        // The alarm: one cry for the whole group, then they all run.
        act("special");
        specialSound(2.5F);
        for (Neritantan other : level.getEntitiesOfClass(Neritantan.class, this.getBoundingBox().inflate(12.0))) {
            other.alarmCooldown = 160 + other.getRandom().nextInt(80);
            other.fleeing = FLIGHT;
        }
    }

    /** The whole group around takes flight (down the ways of the fault where there are some). */
    private void scare(ServerLevel level, boolean byPlayer) {
        if (fleeing > FLIGHT / 2) {
            return;
        }
        for (Neritantan other : level.getEntitiesOfClass(Neritantan.class, this.getBoundingBox().inflate(8.0), n -> !n.tamed())) {
            other.fleeing = FLIGHT;
        }
        if (byPlayer && this.getRandom().nextInt(3) == 0) {
            this.playSound(net.minecraft.sounds.SoundEvents.RABBIT_HURT, 0.6F, 1.6F);
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        boolean berry = held.is(Items.SWEET_BERRIES) || held.is(Items.GLOW_BERRIES);
        if (!tamed() && berry) {
            if (this.level() instanceof ServerLevel level) {
                held.consume(1, player);
                if (this.getRandom().nextInt(3) == 0) {
                    this.owner = player.getUUID();
                    this.waiting = false;
                    this.fleeing = 0;
                    this.setPersistenceRequired();
                    this.getNavigation().stop();
                    level.sendParticles(ParticleTypes.HEART, this.getX(), this.getY() + 0.6, this.getZ(), 6, 0.3, 0.3, 0.3, 0.0);
                    if (player instanceof ServerPlayer server) {
                        server.sendOverlayMessage(Component.translatable("abysse.neritantan.tamed"));
                    }
                } else {
                    level.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 0.6, this.getZ(), 5, 0.2, 0.2, 0.2, 0.0);
                }
            }
            return InteractionResult.SUCCESS;
        }
        if (tamed() && player.getUUID().equals(owner) && held.isEmpty()) {
            if (!this.level().isClientSide()) {
                waiting = !waiting;
                this.getNavigation().stop();
                if (player instanceof ServerPlayer server) {
                    server.sendOverlayMessage(Component.translatable(waiting ? "abysse.neritantan.wait" : "abysse.neritantan.guide"));
                }
            }
            return InteractionResult.SUCCESS;
        }
        return super.mobInteract(player, hand);
    }

    @Override
    public boolean removeWhenFarAway(double distanceSqr) {
        return !tamed() && super.removeWhenFarAway(distanceSqr);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (owner != null) {
            output.store("owner", UUIDUtil.CODEC, owner);
        }
        output.putBoolean("waiting", waiting);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.owner = input.read("owner", UUIDUtil.CODEC).orElse(null);
        this.waiting = input.getBooleanOr("waiting", false);
    }

    /** The next junction below on the ways of the Great Fault, in this level's coordinates, or null outside it. */
    private int @Nullable [] nextDown(ServerLevel level) {
        AbyssSegment segment = AbyssDimensions.segmentOf(level.dimension());
        AbyssWorld world = AbyssZone.world(level.getServer());
        if (segment == null || world == null) {
            return null;
        }
        int d = segment.toDepth(this.getBlockY());
        if (d < fr.abysse.worldgen.shape.FaultNetwork.TOP || d > fr.abysse.worldgen.shape.FaultNetwork.BOTTOM) {
            return null;
        }
        int[] next = world.shape().routes().fault().nextDown(this.getBlockX(), d, this.getBlockZ());
        return next == null ? null : new int[] {next[0], segment.toY(next[1]), next[2]};
    }

    /**
     * Walking down the ways of the fault: in flight (fast, while scared) or as a guide (at a walk, ahead of its owner,
     * waiting at each junction for the owner to come within 6 blocks).
     */
    private final class DownGoal extends Goal {
        private final boolean flight;
        private int[] target;
        private int repath;

        DownGoal(boolean flight) {
            this.flight = flight;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        private @Nullable Player ownerNear() {
            if (owner == null) {
                return null;
            }
            Player player = level().getPlayerByUUID(owner);
            return player != null && player.distanceTo(Neritantan.this) < 48 ? player : null;
        }

        @Override
        public boolean canUse() {
            if (!(level() instanceof ServerLevel level)) {
                return false;
            }
            if (flight ? fleeing <= 0 : !tamed() || waiting) {
                return false;
            }
            if (!flight) {
                Player player = ownerNear();
                // A guide goes on only while its owner keeps up.
                if (player == null || player.distanceTo(Neritantan.this) > 6.0 && target != null && near(target)) {
                    return false;
                }
            }
            target = nextDown(level);
            return target != null;
        }

        @Override
        public boolean canContinueToUse() {
            return flight ? fleeing > 0 : tamed() && !waiting && ownerNear() != null;
        }

        private boolean near(int[] t) {
            return Neritantan.this.distanceToSqr(t[0] + 0.5, t[1], t[2] + 0.5) < 4.0;
        }

        @Override
        public void start() {
            repath = 0;
        }

        @Override
        public void tick() {
            if (!(level() instanceof ServerLevel level)) {
                return;
            }
            if (target == null || near(target)) {
                if (!flight) {
                    Player player = ownerNear();
                    if (player == null || player.distanceTo(Neritantan.this) > 6.0) {
                        // Wait at the junction, looking back at the owner.
                        getNavigation().stop();
                        if (player != null) {
                            getLookControl().setLookAt(player);
                        }
                        return;
                    }
                }
                target = nextDown(level);
                repath = 0;
                if (target == null) {
                    return;
                }
            }
            if (--repath <= 0) {
                repath = 20;
                getNavigation().moveTo(target[0] + 0.5, target[1], target[2] + 0.5, flight ? 1.7 : 1.0);
            }
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }
    }
}
