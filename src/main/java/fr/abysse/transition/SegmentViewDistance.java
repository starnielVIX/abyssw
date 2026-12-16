package fr.abysse.transition;

import fr.abysse.Abysse;
import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.layer.LayerAmbiance;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The segments are hidden in haze: nothing beyond the end of their fog can be seen, yet the server
 * would load (and generate) and send every chunk out to the full view distance, and the client would
 * build their meshes. Each segment level keeps its view distance within the haze: the deepest fog
 * end over its depths, in chunks, plus two. The overworld keeps the configured distance. The
 * players' setting (server view distance, or the render distance in solo) still applies when lower.
 */
public final class SegmentViewDistance {
    private static int applied = -1;

    private SegmentViewDistance() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> tick(event.getServer()));
        // A new world in the same game (solo) starts from the global distance again.
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> applied = -1);
    }

    /** View distance in chunks that covers the farthest fog of the segment. */
    static int cap(AbyssSegment segment) {
        double fog = 0;
        for (int d = segment.minDepth(); d <= segment.maxDepth(); d += 16) {
            fog = Math.max(fog, LayerAmbiance.look(d).fogEnd());
        }
        return Math.max(8, (int) Math.ceil(fog / 16.0) + 2);
    }

    private static void tick(MinecraftServer server) {
        int global = server.getPlayerList().getViewDistance();
        if (global == applied) {
            return;
        }
        // The player list just set every level to the global distance (start, or a change of setting).
        applied = global;
        for (ServerLevel level : server.getAllLevels()) {
            AbyssSegment segment = AbyssDimensions.segmentOf(level.dimension());
            if (segment == null || segment.isOverworld()) {
                continue;
            }
            int distance = Math.min(global, cap(segment));
            if (distance < global) {
                level.getChunkSource().setViewDistance(distance);
                Abysse.LOGGER.debug("View distance of {} kept within its haze: {} chunks", level.dimension().identifier(), distance);
            }
        }
    }
}
