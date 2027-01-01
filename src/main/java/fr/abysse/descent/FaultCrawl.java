package fr.abysse.descent;

import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.worldgen.shape.FaultNetwork;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * The crawls of the Great Fault (passages one block high): a player on the ground in layer 3 who crouches facing
 * such a gap lies down (forced swimming pose, on both sides, since the client moves the player) and crawls through;
 * the pose is released as soon as there is room to stand or crouch again. A player standing before a gap without
 * crouching is told how, at most every 20 seconds.
 */
public final class FaultCrawl {
    private static final int HINT_TICKS = 400;
    private static final Map<Player, Long> HINTED = new WeakHashMap<>();

    private FaultCrawl() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Pre.class, FaultCrawl::onPlayerTick);
    }

    private static void onPlayerTick(PlayerTickEvent.Pre event) {
        Player player = event.getEntity();
        Level level = player.level();
        if (player.getForcedPose() == Pose.SWIMMING) {
            if (fits(player, Pose.STANDING) || fits(player, Pose.CROUCHING)) {
                player.setForcedPose(null);
            }
            return;
        }
        if (player.getForcedPose() != null || !player.onGround() || player.isSpectator() || player.isPassenger()) {
            return;
        }
        AbyssSegment segment = AbyssDimensions.segmentOf(level.dimension());
        if (segment == null) {
            return;
        }
        int d = segment.toDepth(player.getBlockY());
        if (d < FaultNetwork.TOP || d > FaultNetwork.BOTTOM) {
            return;
        }
        Vec3 look = player.getLookAngle();
        double len = Math.hypot(look.x, look.z);
        if (len < 1.0E-3) {
            return;
        }
        BlockPos ahead = BlockPos.containing(player.getX() + look.x / len * 0.8, player.getY() + 0.2, player.getZ() + look.z / len * 0.8);
        if (ahead.equals(player.blockPosition()) || !gap(level, ahead)) {
            return;
        }
        if (player.isShiftKeyDown()) {
            player.setForcedPose(Pose.SWIMMING);
        } else if (player instanceof ServerPlayer server) {
            long now = level.getGameTime();
            Long last = HINTED.get(server);
            if (last == null || now - last > HINT_TICKS) {
                HINTED.put(server, now);
                server.sendOverlayMessage(Component.translatable("abysse.fault.crawl"));
            }
        }
    }

    /** A passage one block high: room at the feet, rock right above. */
    private static boolean gap(Level level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && !level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                && !level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty();
    }

    private static boolean fits(Player player, Pose pose) {
        return player.level().noCollision(player, player.getDimensions(pose).makeBoundingBox(player.position()).deflate(1.0E-7));
    }
}
