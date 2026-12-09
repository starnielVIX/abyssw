package fr.abysse.descent;

import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.worldgen.AbyssChunkGenerator;
import fr.abysse.worldgen.AbyssWorld;
import fr.abysse.worldgen.shape.AbyssShape;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * Where the rules of the Abyss apply (no flight, deadly shaft, pressure): every segment
 * dimension, and the part of the overworld below sea level (depth &gt; 0) that lies inside the
 * outer shell. Above the hole (depth &le; 0) the sky is free.
 */
public final class AbyssZone {
    private AbyssZone() {
    }

    /** The Abyss of the server's overworld, or {@code null} if the world was not made with it. */
    public static @Nullable AbyssWorld world(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        if (overworld.getChunkSource().getGenerator() instanceof AbyssChunkGenerator generator) {
            return generator.abyss(overworld.getChunkSource().randomState());
        }
        return null;
    }

    /** Depth of a position, or {@code NaN} outside the dimensions of the Abyss. */
    public static double depth(Level level, double y) {
        AbyssSegment segment = AbyssDimensions.segmentOf(level.dimension());
        return segment == null ? Double.NaN : segment.toDepth(y);
    }

    /** Whether the rules of the Abyss apply at this position of a server level. */
    public static boolean contains(ServerLevel level, double x, double y, double z) {
        AbyssSegment segment = AbyssDimensions.segmentOf(level.dimension());
        if (segment == null) {
            return false;
        }
        if (!segment.isOverworld()) {
            return true;
        }
        double d = segment.toDepth(y);
        if (d <= 0) {
            return false;
        }
        AbyssWorld world = world(level.getServer());
        if (world == null) {
            return false;
        }
        AbyssShape shape = world.shape();
        int depth = (int) Math.floor(d);
        double r = shape.location().distance(x, z);
        return r < shape.shellRadius(depth) + shape.shellThickness(depth);
    }

    /** Whether the block lies in the room of a camp of the routes, or in the hall of the Ido Front. */
    public static boolean inCamp(ServerLevel level, BlockPos pos) {
        AbyssSegment segment = AbyssDimensions.segmentOf(level.dimension());
        AbyssWorld world = world(level.getServer());
        if (segment == null || world == null) {
            return false;
        }
        AbyssShape shape = world.shape();
        int d = segment.toDepth(pos.getY());
        return shape.routes().inCamp(pos.getX(), d, pos.getZ()) || shape.routes().front().inHall(pos.getX(), d, pos.getZ())
                || shape.routes().city().inCamp(pos.getX(), d, pos.getZ());
    }

    /** Players the rules apply to: not in creative or spectator mode, inside the zone. */
    public static boolean appliesTo(Player player) {
        return !player.isCreative() && !player.isSpectator() && player.level() instanceof ServerLevel level
                && contains(level, player.getX(), player.getY(), player.getZ());
    }
}
