package fr.abysse.creature;

import java.util.EnumSet;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Corpse-Weeper (layer 2): a pale long-necked bird of the forest that roosts in flocks and weeps
 * like a mourner. It lures: now and then it speaks with a human voice, the very words a walker said
 * nearby (or a call for help), to draw prey off the path. It leaves the healthy alone and falls on
 * the wounded, the stragglers who come close, or anyone who strikes one of the flock: the whole flock
 * answers.
 */
public class CorpseWeeper extends AbyssCreature implements Enemy {
    /** Stock calls (lang keys abysse.weeper.call.N) when it has overheard nothing. */
    static final int CALLS = 6;
    /** A player hears at most one voice of the forest every 30 s (the alpha's voices excepted). */
    private static final long QUIET = 600;
    private static final java.util.Map<java.util.UUID, Long> LAST_HEARD = new java.util.concurrent.ConcurrentHashMap<>();

    public CorpseWeeper(EntityType<? extends CorpseWeeper> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl<>(this, 20, true);
        this.setNoGravity(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 12.0)
                .add(Attributes.FLYING_SPEED, 0.5)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 3.0)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    public String creature() {
        return "corpse_weeper";
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return Flight.navigation(this, level);
    }

    @Override
    protected boolean moving(boolean walking) {
        return true;
    }

    @Override
    public void travel(Vec3 input) {
        this.travelFlying(input, this.getSpeed());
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
    protected void registerGoals() {
        this.goalSelector.addGoal(1, new Flight.SwoopGoal(this, 1.1));
        this.goalSelector.addGoal(2, new MimicGoal(this, 500));
        this.goalSelector.addGoal(3, new DriftGoal());
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this).setAlertOthers());
        // Prey: the wounded, or whoever comes within 5 blocks of the flock.
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
                (target, level) -> target.getHealth() < target.getMaxHealth() * 0.5F || target.distanceToSqr(this) < 25.0));
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        boolean hurt = super.hurtServer(level, source, damage);
        if (hurt && source.getEntity() instanceof LivingEntity attacker && !(attacker instanceof CorpseWeeper)) {
            // The whole flock answers a cry of pain.
            for (CorpseWeeper other : level.getEntitiesOfClass(CorpseWeeper.class, this.getBoundingBox().inflate(24.0))) {
                if (other.getTarget() == null) {
                    other.setTarget(attacker);
                }
            }
        }
        return hurt;
    }

    /**
     * Speaks with a human voice to the players around: words overheard nearby, said again under the
     * name of whoever said them, or a call for help. Shared with the alpha of the colony.
     */
    static void mimic(AbyssCreature speaker, ServerLevel level, Vec3 from, boolean always) {
        java.util.List<ServerPlayer> hearers = new java.util.ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(speaker) < 40.0 * 40.0 && (always || level.getGameTime() - LAST_HEARD.getOrDefault(player.getUUID(), -QUIET) >= QUIET)) {
                hearers.add(player);
            }
        }
        if (hearers.isEmpty()) {
            return;
        }
        Voices.Heard heard = Voices.near(level, speaker.position(), 64.0, speaker.getRandom());
        Component line = heard != null
                ? Component.translatable("chat.type.text", heard.name(), heard.text())
                : Component.translatable("abysse.weeper.voice",
                        Component.translatable("abysse.weeper.call." + speaker.getRandom().nextInt(CALLS))).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
        level.playSound(null, from.x, from.y, from.z, CreatureSounds.get(speaker.creature(), CreatureSounds.Kind.SPECIAL),
                speaker.getSoundSource(), 3.0F, 0.9F + speaker.getRandom().nextFloat() * 0.2F);
        for (ServerPlayer player : hearers) {
            player.sendSystemMessage(line);
            LAST_HEARD.put(player.getUUID(), level.getGameTime());
        }
    }

    /** Now and then, while it hunts nobody, it speaks. */
    static final class MimicGoal extends Goal {
        private final AbyssCreature speaker;
        private final int interval;
        private int cooldown;

        MimicGoal(AbyssCreature speaker, int interval) {
            this.speaker = speaker;
            this.interval = interval;
            this.cooldown = interval / 2 + speaker.getRandom().nextInt(interval);
        }

        @Override
        public boolean canUse() {
            if (--cooldown > 0 || speaker.getTarget() != null) {
                return false;
            }
            cooldown = interval + speaker.getRandom().nextInt(interval);
            Player near = speaker.level().getNearestPlayer(speaker, 40.0);
            return near != null && !near.isSpectator() && speaker.distanceTo(near) > 8.0;
        }

        @Override
        public void start() {
            if (speaker.level() instanceof ServerLevel level) {
                speaker.triggerAnim("action", "special");
                mimic(speaker, level, speaker.position(), false);
            }
        }

        @Override
        public boolean canContinueToUse() {
            return false;
        }
    }

    /** Wanders slowly, staying high in the trees and over the void. */
    private final class DriftGoal extends Goal {
        DriftGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return getTarget() == null && (!getMoveControl().hasWanted() || getRandom().nextInt(60) == 0);
        }

        @Override
        public void start() {
            for (int i = 0; i < 6; i++) {
                double x = getX() + (getRandom().nextDouble() - 0.5) * 16.0;
                double y = getY() + (getRandom().nextDouble() - 0.5) * 6.0;
                double z = getZ() + (getRandom().nextDouble() - 0.5) * 16.0;
                if (level().noCollision(CorpseWeeper.this, getBoundingBox().move(x - getX(), y - getY(), z - getZ()))) {
                    getMoveControl().setWantedPosition(x, y, z, 0.6);
                    return;
                }
            }
        }

        @Override
        public boolean canContinueToUse() {
            return false;
        }
    }
}
