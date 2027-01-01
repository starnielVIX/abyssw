package fr.abysse.creature;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The boss of a layer, met in an encounter ({@link BossEncounters}): it comes for one player,
 * shows its bar to everyone near, and goes back into the Abyss if that player flees, dies or
 * leaves. Everyone who hurt it is credited when it dies.
 */
public abstract class AbyssBoss extends AbyssCreature implements Enemy {
    /** Distance beyond which the hunted player has escaped. */
    private static final double ESCAPE = 64.0;
    /** Distance at which a boss placed with a spawn egg notices a player. */
    private static final double PLACED_SIGHT = 32.0;

    private final ServerBossEvent bar = new ServerBossEvent(UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
    private @Nullable UUID quarry;
    private final Set<UUID> fighters = new HashSet<>();
    /** Ticks without the quarry in reach. */
    private int lost;

    protected AbyssBoss(EntityType<? extends AbyssBoss> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.xpReward = 50;
    }

    /** Layer whose boss this is (1–7). */
    public abstract int layer();

    void hunt(ServerPlayer player) {
        this.quarry = player.getUUID();
        this.setTarget(player);
    }

    protected @Nullable ServerPlayer quarry() {
        if (quarry == null || !(this.level() instanceof ServerLevel level)) {
            return null;
        }
        return level.getServer().getPlayerList().getPlayer(quarry) instanceof ServerPlayer player && player.level() == level ? player : null;
    }

    @Override
    public boolean removeWhenFarAway(double distanceSqr) {
        return false;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (source.getEntity() instanceof Player player) {
            fighters.add(player.getUUID());
        }
        return super.hurtServer(level, source, damage);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        bar.setName(this.getDisplayName());
        bar.setProgress(this.getHealth() / this.getMaxHealth());
        if (quarry == null) {
            // Placed with a spawn egg: no encounter behind it, it waits for the first player to come near.
            Player near = level.getNearestPlayer(this.getX(), this.getY(), this.getZ(), PLACED_SIGHT, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
            if (near instanceof ServerPlayer found) {
                hunt(found);
            }
            return;
        }
        ServerPlayer player = quarry();
        if (player == null || !player.isAlive() || player.isSpectator() || player.isCreative() || this.distanceTo(player) > ESCAPE) {
            lost++;
        } else {
            lost = 0;
            if (this.getTarget() == null) {
                this.setTarget(player);
            }
        }
        if (lost > 200) {
            // The quarry got away: the boss goes back into the depths.
            BossEncounters.escaped(level, this, quarry);
            this.discard();
        }
    }

    /** Colour of the boss bar (a boss changes it when it enters a new phase). */
    protected void barColor(BossEvent.BossBarColor color) {
        bar.setColor(color);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (this.level() instanceof ServerLevel level) {
            if (source.getEntity() instanceof Player player) {
                fighters.add(player.getUUID());
            }
            BossEncounters.defeated(level, this, fighters);
        }
    }

    /**
     * A boss that dies in flight would drop its spoils into the void: they fall at the feet of the
     * player who struck it last (within 48 blocks) instead.
     */
    @Override
    public @Nullable ItemEntity spawnAtLocation(ServerLevel level, ItemStack itemStack, Vec3 offset) {
        Player killer = this.getLastHurtByPlayer();
        if (this.isDeadOrDying() && !this.onGround() && killer != null && killer.level() == level && this.distanceTo(killer) < 48.0F) {
            offset = killer.position().add(0, 0.5, 0).subtract(this.position());
        }
        return super.spawnAtLocation(level, itemStack, offset);
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bar.setName(this.getDisplayName());
        bar.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bar.removePlayer(player);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (quarry != null) {
            output.store("quarry", UUIDUtil.CODEC, quarry);
        }
        output.store("fighters", UUIDUtil.CODEC_SET, fighters);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.quarry = input.read("quarry", UUIDUtil.CODEC).orElse(null);
        fighters.clear();
        fighters.addAll(input.read("fighters", UUIDUtil.CODEC_SET).orElse(Set.of()));
    }
}
