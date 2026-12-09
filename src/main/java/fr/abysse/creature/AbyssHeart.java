package fr.abysse.creature;

import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.animation.object.PlayState;
import fr.abysse.Abysse;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * Heart of the Abyss (boss of layer 7, the last one, near the bottom): a vast floating heart of black
 * flesh and violet crystal in a cage of bone ribs, trailing tendrils. Three phases:
 * <ol>
 * <li>Four nodes rise from the floor around it, tied to it by threads of light. While one stands the
 * Heart cannot be hurt; it hangs where it came out and every 5 s it beats, darkness for everyone
 * within 24 blocks (3 s). The nodes shoot.</li>
 * <li>The nodes broken, it moves: keeps 6–10 blocks from its prey and 3 above, looses three shards of
 * shadow every 4 s and calls two hollow hounds every 20 s (never more than four around).</li>
 * <li>Under 35 % of its health it adds its beam every 10 s: 1.5 s of gathering light, then for 3 s a
 * beam that drains 2 every half second from its prey and heals the Heart by as much, as long as
 * nothing stands between them: cover breaks it.</li>
 * </ol>
 */
public class AbyssHeart extends AbyssBoss {
    /** The beam's damage: no knockback. */
    static final ResourceKey<DamageType> DRAINED = ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "drained"));
    private static final RawAnimation BEAM = RawAnimation.begin().thenPlay("beam");
    private static final int NODES = 4;
    private static final double NODE_RING = 9.0;
    private static final int GATHER = 30;
    private static final int BEAM_TICKS = 60;

    private boolean nodesRaised;
    private int phase = 1;
    private Vec3 home = Vec3.ZERO;
    private int beatIn = 100;
    private int volleyIn = 60;
    private int callIn = 200;
    private int beamIn = 120;
    private int gathering;
    private int beaming;

    public AbyssHeart(EntityType<? extends AbyssHeart> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl<>(this, 10, true);
        this.setNoGravity(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 400.0)
                .add(Attributes.FLYING_SPEED, 0.3)
                .add(Attributes.MOVEMENT_SPEED, 0.2)
                .add(Attributes.ATTACK_DAMAGE, 8.0)
                .add(Attributes.ARMOR, 10.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 64.0);
    }

    @Override
    public String creature() {
        return "abyss_heart";
    }

    @Override
    public int layer() {
        return 7;
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return Flight.navigation(this, level);
    }

    @Override
    public void travel(Vec3 input) {
        this.travelFlying(input, this.getSpeed());
    }

    @Override
    protected boolean moving(boolean walking) {
        return true;
    }

    @Override
    protected void checkFallDamage(double ya, boolean onGround, BlockState onState, BlockPos pos) {
    }

    @Override
    public boolean causeFallDamage(double fallDistance, float damageModifier, DamageSource damageSource) {
        return false;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        super.registerControllers(controllers);
        controllers.add(new AnimationController<AbyssHeart>("beam", 2, test -> PlayState.STOP).triggerableAnim("beam", BEAM));
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(1, new HeartGoal());
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    private List<AbyssNode> nodes(ServerLevel level) {
        return level.getEntitiesOfClass(AbyssNode.class, this.getBoundingBox().inflate(48.0), node -> node.isAlive() && node.boundTo(this));
    }

    private boolean prey(LivingEntity living) {
        return living.isAlive() && (!(living instanceof Player player) || (!player.isCreative() && !player.isSpectator()));
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (phase == 1 && !source.is(DamageTypes.GENERIC_KILL)) {
            // The nodes hold it: blows glance off.
            level.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.6, this.getZ(), 12, 1.2, 1.2, 1.2, 0.05);
            this.playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.5F, 0.5F);
            return false;
        }
        return super.hurtServer(level, source, damage);
    }

    /** Four nodes rise from the floor around it. */
    private void raiseNodes(ServerLevel level) {
        nodesRaised = true;
        home = this.position();
        for (int k = 0; k < NODES; k++) {
            double angle = Math.PI / 4.0 + k * Math.PI / 2.0;
            BlockPos column = BlockPos.containing(this.getX() + Math.cos(angle) * NODE_RING, this.getY() + 4, this.getZ() + Math.sin(angle) * NODE_RING);
            for (int down = 0; down < 16; down++) {
                BlockPos pos = column.below(down);
                if (level.getBlockState(pos.below()).isSolid() && level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()
                        && level.getBlockState(pos.above(2)).isAir()) {
                    AbyssNode node = AbyssCreatures.ABYSS_NODE.get().create(level, EntitySpawnReason.MOB_SUMMONED);
                    if (node != null) {
                        node.bind(this);
                        node.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
                        level.addFreshEntity(node);
                        level.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 30, 0.4, 1.0, 0.4, 0.05);
                    }
                    break;
                }
            }
        }
    }

    private void announce(ServerLevel level, String key) {
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(this) < 64.0 * 64.0) {
                player.sendSystemMessage(Component.translatable(key).withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
            }
        }
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        if (!nodesRaised) {
            raiseNodes(level);
        }
        super.customServerAiStep(level);
        if (phase == 1 && this.tickCount % 10 == 0 && nodes(level).isEmpty()) {
            phase = 2;
            act("special");
            specialSound(3.0F);
            announce(level, "abysse.abyss_heart.phase2");
        }
        if (phase == 2 && this.getHealth() <= this.getMaxHealth() * 0.35F) {
            phase = 3;
            specialSound(3.0F);
            announce(level, "abysse.abyss_heart.phase3");
        }
        if (this.tickCount % 3 == 0) {
            level.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.6, this.getZ(), 2, 1.0, 1.0, 1.0, 0.1);
        }
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (this.level() instanceof ServerLevel level) {
            for (AbyssNode node : nodes(level)) {
                node.discard();
            }
        }
    }

    /** The beam: drains the prey while nothing stands between them. */
    private void beam(ServerLevel level, LivingEntity prey) {
        Vec3 from = this.position().add(0, this.getBbHeight() * 0.5, 0);
        Vec3 to = prey.getEyePosition();
        HitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        boolean clear = hit.getType() == HitResult.Type.MISS && from.distanceToSqr(to) < 40.0 * 40.0;
        Vec3 end = clear ? to : hit.getLocation();
        int steps = (int) Math.max(2, from.distanceTo(end) * 2);
        if (this.tickCount % 2 == 0) {
            for (int i = 0; i <= steps; i++) {
                Vec3 at = from.lerp(end, i / (double) steps);
                level.sendParticles(clear ? ParticleTypes.WITCH : ParticleTypes.SMOKE, at.x, at.y, at.z, 1, 0.02, 0.02, 0.02, 0.0);
            }
        }
        if (clear && beaming % 10 == 0) {
            if (prey.hurtServer(level, this.damageSources().source(DRAINED, this), 2.0F)) {
                this.heal(2.0F);
            }
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("nodes_raised", nodesRaised);
        output.putInt("phase", phase);
        output.putDouble("home_x", home.x);
        output.putDouble("home_y", home.y);
        output.putDouble("home_z", home.z);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        nodesRaised = input.getBooleanOr("nodes_raised", false);
        phase = input.getIntOr("phase", 1);
        home = new Vec3(input.getDoubleOr("home_x", 0.0), input.getDoubleOr("home_y", 0.0), input.getDoubleOr("home_z", 0.0));
    }

    /** Hangs over its nodes, then hunts: shards, hounds, the beam. */
    private final class HeartGoal extends Goal {
        HeartGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = getTarget();
            return target != null && target.isAlive();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void stop() {
            gathering = 0;
            beaming = 0;
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target == null || !(level() instanceof ServerLevel level) || !prey(target)) {
                return;
            }
            getLookControl().setLookAt(target, 30.0F, 30.0F);
            if (phase == 1) {
                getMoveControl().setWantedPosition(home.x, home.y + 3.0, home.z, 0.6);
                if (--beatIn <= 0) {
                    beatIn = 100;
                    act("special");
                    specialSound(2.5F);
                    for (ServerPlayer player : level.players()) {
                        if (prey(player) && player.distanceToSqr(AbyssHeart.this) < 24.0 * 24.0) {
                            player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0), AbyssHeart.this);
                        }
                    }
                }
                return;
            }
            if (gathering > 0) {
                getMoveControl().setWantedPosition(getX(), getY(), getZ(), 0.0);
                level.sendParticles(ParticleTypes.REVERSE_PORTAL, getX(), getY() + 1.6, getZ(), 6, 2.0, 2.0, 2.0, 0.0);
                if (--gathering == 0) {
                    beaming = BEAM_TICKS;
                }
                return;
            }
            if (beaming > 0) {
                getMoveControl().setWantedPosition(getX(), getY(), getZ(), 0.0);
                beam(level, target);
                beaming--;
                return;
            }
            // Keeps 6–10 blocks away and 3 above its prey.
            Vec3 flat = position().subtract(target.position()).multiply(1, 0, 1);
            double distance = flat.length();
            Vec3 side = distance < 0.01 ? new Vec3(1, 0, 0) : flat.normalize();
            double keep = distance < 6.0 ? 8.0 : distance > 10.0 ? 8.0 : distance;
            Vec3 want = target.position().add(side.scale(keep)).add(0, 3.0, 0);
            getMoveControl().setWantedPosition(want.x, want.y, want.z, 0.8);
            if (--volleyIn <= 0 && hasLineOfSight(target)) {
                volleyIn = phase == 3 ? 100 : 80;
                act("attack");
                for (int i = 0; i < 3; i++) {
                    CreatureProjectile.throwAt(AbyssHeart.this, target, Items.ECHO_SHARD, 1.3F, 8.0F);
                }
                playSound(CreatureSounds.get(creature(), CreatureSounds.Kind.ATTACK), 1.5F, getVoicePitch());
            }
            if (--callIn <= 0) {
                callIn = 400;
                callHounds(level);
            }
            if (phase == 3 && --beamIn <= 0 && distanceTo(target) < 32.0) {
                beamIn = 200;
                gathering = GATHER;
                triggerAnim("beam", "beam");
                specialSound(2.5F);
            }
        }

        /** Two hollow hounds climb out of the floor, never more than four around. */
        private void callHounds(ServerLevel level) {
            if (level.getEntitiesOfClass(HollowHound.class, getBoundingBox().inflate(32.0)).size() >= 4) {
                return;
            }
            int made = 0;
            for (int attempt = 0; attempt < 20 && made < 2; attempt++) {
                BlockPos column = BlockPos.containing(getX() + random.nextInt(13) - 6, getY() + 2, getZ() + random.nextInt(13) - 6);
                for (int down = 0; down < 12; down++) {
                    BlockPos pos = column.below(down);
                    if (level.getBlockState(pos.below()).isSolid() && level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()) {
                        HollowHound hound = AbyssCreatures.HOLLOW_HOUND.get().create(level, EntitySpawnReason.MOB_SUMMONED);
                        if (hound != null) {
                            hound.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, random.nextFloat() * 360.0F, 0.0F);
                            hound.setTarget(getTarget());
                            level.addFreshEntity(hound);
                            level.sendParticles(ParticleTypes.SMOKE, hound.getX(), hound.getY() + 0.5, hound.getZ(), 15, 0.4, 0.3, 0.4, 0.02);
                            made++;
                        }
                        break;
                    }
                }
            }
        }
    }
}
