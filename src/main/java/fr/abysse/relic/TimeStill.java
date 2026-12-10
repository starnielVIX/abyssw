package fr.abysse.relic;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Time stopped around the ringer of the Unheard Bell: every creature (its mind stilled, its motion
 * stopped) and every projectile in flight within reach hangs where it is for a few seconds.
 *
 * <p>A stilled creature carries the tag {@value #TAG}: one that was unloaded or saved while stilled
 * (a chunk left behind, a server stopped) wakes as soon as it is back, never stays stilled for good.
 */
final class TimeStill {
    static final String TAG = "abysse_time_still";
    /** Marks a stilled thing that already floated before (so it is not dropped when it wakes after a reload). */
    static final String FLOATING_TAG = "abysse_time_still_floating";
    static final double REACH = 16.0;
    static final int DURATION = 120;

    private record Held(ResourceKey<Level> dimension, long until, Vec3 motion, boolean noGravity) {
    }

    private static final Map<UUID, Held> HELD = new HashMap<>();

    private TimeStill() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, event -> {
            Entity entity = event.getEntity();
            if (!event.getLevel().isClientSide() && entity.entityTags().contains(TAG) && !HELD.containsKey(entity.getUUID())) {
                wake(entity, Vec3.ZERO, entity.entityTags().contains(FLOATING_TAG));
            }
        });
        NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, event -> {
            for (Map.Entry<UUID, Held> entry : HELD.entrySet()) {
                ServerLevel level = event.getServer().getLevel(entry.getValue().dimension());
                Entity entity = level == null ? null : level.getEntity(entry.getKey());
                if (entity != null) {
                    wake(entity, entry.getValue().motion(), entry.getValue().noGravity());
                }
            }
            HELD.clear();
        });
    }

    /** Stops time around the player; returns how many things were caught. */
    static int ring(ServerLevel level, ServerPlayer player) {
        long until = RelicItem.now(level) + DURATION;
        int caught = 0;
        for (Entity entity : level.getEntities(player, player.getBoundingBox().inflate(REACH))) {
            if (entity.distanceToSqr(player) > REACH * REACH) {
                continue;
            }
            boolean creature = entity instanceof Mob mob && !mob.isNoAi();
            boolean shot = entity instanceof Projectile projectile && projectile.getOwner() != player;
            if (!creature && !shot) {
                continue;
            }
            Held old = HELD.get(entity.getUUID());
            Vec3 motion = old != null ? old.motion() : entity.getDeltaMovement();
            boolean noGravity = old != null ? old.noGravity() : entity.isNoGravity();
            HELD.put(entity.getUUID(), new Held(level.dimension(), until, motion, noGravity));
            entity.addTag(TAG);
            if (noGravity) {
                entity.addTag(FLOATING_TAG);
            }
            if (entity instanceof Mob mob) {
                mob.setNoAi(true);
                mob.getNavigation().stop();
            }
            entity.setNoGravity(true);
            entity.setDeltaMovement(Vec3.ZERO);
            entity.needsSync = true;
            caught++;
        }
        return caught;
    }

    private static void tick(MinecraftServer server) {
        if (HELD.isEmpty()) {
            return;
        }
        long now = server.overworld().getGameTime();
        Iterator<Map.Entry<UUID, Held>> it = HELD.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Held> entry = it.next();
            Held held = entry.getValue();
            ServerLevel level = server.getLevel(held.dimension());
            Entity entity = level == null ? null : level.getEntity(entry.getKey());
            if (entity == null || entity.isRemoved()) {
                it.remove();
                continue;
            }
            if (now >= held.until()) {
                // A stilled shot goes on where it was going; a creature only gets its mind back.
                wake(entity, entity instanceof Projectile ? held.motion() : Vec3.ZERO, held.noGravity());
                it.remove();
                continue;
            }
            entity.setDeltaMovement(Vec3.ZERO);
            if (now % 10 == 0) {
                level.sendParticles(ParticleTypes.END_ROD, entity.getX(), entity.getY() + entity.getBbHeight() * 0.5, entity.getZ(),
                        1, entity.getBbWidth() * 0.4, entity.getBbHeight() * 0.3, entity.getBbWidth() * 0.4, 0.0);
            }
        }
    }

    private static void wake(Entity entity, Vec3 motion, boolean noGravity) {
        entity.removeTag(TAG);
        entity.removeTag(FLOATING_TAG);
        if (entity instanceof Mob mob) {
            mob.setNoAi(false);
        }
        entity.setNoGravity(noGravity);
        entity.setDeltaMovement(motion);
        entity.needsSync = true;
    }
}
