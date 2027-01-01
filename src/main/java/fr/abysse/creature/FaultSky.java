package fr.abysse.creature;

import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.descent.AbyssZone;
import fr.abysse.worldgen.AbyssWorld;
import fr.abysse.worldgen.shape.AbyssShape;
import fr.abysse.worldgen.shape.FaultNetwork;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Going out of the rock in the Great Fault is deadly: a player who stays outside (in the open, nothing solid within six
 * blocks above the head, at or beyond the face of the wall) for more than three seconds is taken by a madokajack, one of
 * those circling near or one that comes up out of the void, carried out over the void and dropped. The wings are heard
 * after one second. The madokajacks never go into the tunnels (they only snatch what stands in the open).
 */
final class FaultSky {
    /** Ticks outside before the madokajack comes. */
    static final int GRACE = 60;
    private static final int WARNING = 20;
    private static final Map<ServerPlayer, Integer> OUTSIDE = new WeakHashMap<>();

    private FaultSky() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, FaultSky::onPlayerTick);
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (player.isCreative() || player.isSpectator() || !player.isAlive() || player.level().getDifficulty() == Difficulty.PEACEFUL
                || !outside(player)) {
            OUTSIDE.remove(player);
            return;
        }
        int ticks = OUTSIDE.merge(player, 1, Integer::sum);
        if (ticks == WARNING) {
            player.sendOverlayMessage(Component.translatable("abysse.fault.wings"));
            player.level().playSound(null, player.getX(), player.getY() + 6, player.getZ(),
                    CreatureSounds.get("madokajack", CreatureSounds.Kind.AMBIENT), net.minecraft.sounds.SoundSource.HOSTILE, 2.0F, 0.7F);
        }
        if (ticks == GRACE) {
            hunt(player.level(), player);
            // Another one after ten more seconds outside.
            OUTSIDE.put(player, GRACE - 200);
        }
    }

    /** Whether the player stands outside the rock of the Great Fault: in the open, at or beyond the face of the wall. */
    static boolean outside(ServerPlayer player) {
        AbyssSegment segment = AbyssDimensions.segmentOf(player.level().dimension());
        if (segment == null) {
            return false;
        }
        int d = segment.toDepth(player.getBlockY());
        if (d < FaultNetwork.TOP || d > FaultNetwork.BOTTOM || !Madokajack.inOpen(player)) {
            return false;
        }
        AbyssWorld world = AbyssZone.world(player.level().getServer());
        if (world == null) {
            return false;
        }
        AbyssShape shape = world.shape();
        // The cavern of the wreck is open on the void, but the madokajacks leave the serpent's lair alone.
        if (world.shape().routes().fault().ship.aboard(player.getX(), d, player.getZ())) {
            return false;
        }
        double r = shape.location().distance(player.getX(), player.getZ());
        return r < shape.voidRadius(d) + shape.wallOffset(player.getBlockX(), d, player.getBlockZ()) + 1.5;
    }

    /** Sends a madokajack at the player: one already near without a prey, else one rising out of the void. */
    private static void hunt(ServerLevel level, ServerPlayer player) {
        for (Madokajack bird : level.getEntitiesOfClass(Madokajack.class, new AABB(player.blockPosition()).inflate(64.0), Madokajack::free)) {
            bird.hunt(player);
            return;
        }
        AbyssWorld world = AbyssZone.world(level.getServer());
        if (world == null) {
            return;
        }
        // From the void side, a little above.
        double cx = world.shape().location().centerX() + 0.5;
        double cz = world.shape().location().centerZ() + 0.5;
        Vec3 in = new Vec3(cx - player.getX(), 0, cz - player.getZ()).normalize();
        Madokajack bird = AbyssCreatures.MADOKAJACK.get().create(level, EntitySpawnReason.EVENT);
        if (bird == null) {
            return;
        }
        for (double gap = 16.0; gap >= 6.0; gap -= 2.0) {
            Vec3 at = player.position().add(in.scale(gap)).add(0, 8.0, 0);
            if (level.noCollision(bird, bird.getDimensions(bird.getPose()).makeBoundingBox(at))) {
                bird.snapTo(at.x, at.y, at.z, player.getYRot() + 180.0F, 20.0F);
                level.addFreshEntity(bird);
                bird.hunt(player);
                return;
            }
        }
    }
}
