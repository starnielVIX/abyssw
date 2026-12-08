package fr.abysse.transition;

import fr.abysse.Abysse;
import fr.abysse.depth.AbyssDepth;
import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssSegment;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jspecify.annotations.Nullable;

/**
 * Invisible passages between the segments of the Abyss. Any entity (players, mounts with their
 * passengers, creatures, items, projectiles) that crosses a threshold is moved to the next
 * segment at the same X, Z and global depth, keeping its speed and orientation. The terrain is
 * identical there (see {@code AbyssTerrain}), so nothing visibly changes.
 */
public final class AbyssTransitions {
    /** Players closer than this (blocks) to a threshold get the other side preloaded. */
    public static final int PRELOAD_DISTANCE = 300;
    /** Chunks preloaded around the player's column on the other side (radius, in chunks). */
    public static final int PRELOAD_RADIUS = 4;
    private static final int PRELOAD_INTERVAL = 10;

    private static final DeferredRegister<TicketType> TICKET_TYPES = DeferredRegister.create(Registries.TICKET_TYPE, Abysse.MOD_ID);
    /** Loads the chunks on the other side of a threshold; expires 40 ticks after the last refresh. */
    public static final DeferredHolder<TicketType, TicketType> PRELOAD = TICKET_TYPES.register("abyss_preload",
            () -> new TicketType(40L, TicketType.FLAG_LOADING | TicketType.FLAG_KEEP_DIMENSION_ACTIVE));

    private AbyssTransitions() {
    }

    public static void register(IEventBus modEventBus) {
        TICKET_TYPES.register(modEventBus);
        NeoForge.EVENT_BUS.addListener(EntityTickEvent.Post.class, AbyssTransitions::onEntityTick);
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, AbyssTransitions::onPlayerTick);
    }

    private static @Nullable ServerLevel levelOf(ServerLevel from, AbyssSegment segment) {
        return from.getServer().getLevel(AbyssDimensions.key(segment));
    }

    /** Root entities only: a vehicle carries its passengers through. */
    private static void onEntityTick(EntityTickEvent.Post event) {
        Entity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level) || entity.isRemoved() || entity.isPassenger()) {
            return;
        }
        AbyssSegment segment = AbyssDimensions.segmentOf(level.dimension());
        if (segment == null) {
            return;
        }
        double d = segment.toDepth(entity.getY());
        AbyssSegment target = AbyssDepth.transitionTarget(segment, d);
        if (target == null) {
            return;
        }
        ServerLevel targetLevel = levelOf(level, target);
        if (targetLevel == null || !entity.canTeleport(level, targetLevel)) {
            return;
        }
        Vec3 position = new Vec3(entity.getX(), target.toY(d), entity.getZ());
        TeleportTransition.PostTeleportTransition after = entity instanceof ServerPlayer
                ? TeleportTransition.DO_NOTHING
                // Keeps the arrival area loaded for a while so a falling item or creature goes on moving.
                : TeleportTransition.PLACE_PORTAL_TICKET;
        entity.teleport(new TeleportTransition(targetLevel, position, entity.getKnownMovement(), entity.getYRot(), entity.getXRot(), after));
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % PRELOAD_INTERVAL != 0) {
            return;
        }
        ServerLevel level = player.level();
        AbyssSegment segment = AbyssDimensions.segmentOf(level.dimension());
        if (segment == null) {
            return;
        }
        double d = segment.toDepth(player.getY());
        ChunkPos column = ChunkPos.containing(player.blockPosition());
        if (segment.below() != null && d >= segment.descendThreshold() - PRELOAD_DISTANCE) {
            preload(level, segment.below(), column);
        }
        if (segment.above() != null && d <= segment.ascendThreshold() + PRELOAD_DISTANCE) {
            preload(level, segment.above(), column);
        }
    }

    private static void preload(ServerLevel from, AbyssSegment segment, ChunkPos column) {
        ServerLevel target = levelOf(from, segment);
        if (target != null) {
            target.getChunkSource().addTicketWithRadius(PRELOAD.get(), column, PRELOAD_RADIUS);
        }
    }
}
