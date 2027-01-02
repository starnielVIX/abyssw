package fr.abysse.client;

import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.layer.FaultSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Plays the sounds of the places of the Great Fault ({@link FaultSounds}): once a second the place is told from eight
 * rays cast from the eyes, then one sound now and then 4–16 blocks around the player (in the void direction near the
 * face), every {@link FaultSounds.Place#interval} seconds on average.
 */
public final class FaultSoundsClient {
    private static final int RAYS = 8;
    private static final double REACH = FaultSounds.OPEN + 8.0;
    private static int countdown = 100;
    private static int look;
    private static FaultSounds.Place last = FaultSounds.Place.NONE;
    /** Direction of the longest ray at the last look (for the sounds of the edge). */
    private static double openAngle;

    private FaultSoundsClient() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null || mc.isPaused()) {
            return;
        }
        AbyssSegment segment = AbyssDimensions.segmentOf(level.dimension());
        if (segment == null) {
            last = FaultSounds.Place.NONE;
            return;
        }
        double d = segment.toDepth(player.getEyeY());
        if (d < FaultSounds.TOP || d >= FaultSounds.BOTTOM) {
            last = FaultSounds.Place.NONE;
            return;
        }
        var random = level.getRandom();
        if (--look <= 0) {
            look = 20;
            Vec3 eye = player.getEyePosition();
            double[] rays = new double[RAYS];
            double longest = -1;
            for (int k = 0; k < RAYS; k++) {
                double a = k * Math.PI * 2.0 / RAYS;
                Vec3 to = eye.add(Math.cos(a) * REACH, 0.0, Math.sin(a) * REACH);
                HitResult hit = level.clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
                rays[k] = hit.getType() == HitResult.Type.MISS ? REACH : hit.getLocation().distanceTo(eye);
                if (rays[k] > longest) {
                    longest = rays[k];
                    openAngle = a;
                }
            }
            BlockPos feet = player.blockPosition();
            boolean hay = level.getBlockState(feet.below()).is(Blocks.HAY_BLOCK) || level.getBlockState(feet).is(Blocks.HAY_BLOCK);
            FaultSounds.Place place = FaultSounds.at(d, rays, hay);
            if (place != last) {
                last = place;
                countdown = 20 + random.nextInt(60);
            }
        }
        if (last == FaultSounds.Place.NONE || --countdown > 0) {
            return;
        }
        countdown = (int) (last.interval * 20.0 * (0.5 + random.nextDouble()));
        SoundEvent sound = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.parse(last.sound(d)));
        if (sound == null) {
            return;
        }
        double angle = last == FaultSounds.Place.EDGE ? openAngle + (random.nextDouble() - 0.5) * 0.8 : random.nextDouble() * Math.PI * 2.0;
        double distance = last == FaultSounds.Place.EDGE ? 10.0 + random.nextDouble() * 14.0 : 4.0 + random.nextDouble() * 12.0;
        level.playLocalSound(player.getX() + Math.cos(angle) * distance, player.getEyeY() + (random.nextDouble() - 0.5) * 6.0,
                player.getZ() + Math.sin(angle) * distance, sound, SoundSource.AMBIENT, 1.0F, 0.9F + random.nextFloat() * 0.2F, false);
    }
}
