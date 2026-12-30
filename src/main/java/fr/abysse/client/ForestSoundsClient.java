package fr.abysse.client;

import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.layer.AbyssCentre;
import fr.abysse.layer.ForestSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Plays the sounds of the places of layer 2 ({@link ForestSounds}): one sound now and then, 6–20 blocks around the
 * player, every {@link ForestSounds.Place#interval} seconds on average.
 */
public final class ForestSoundsClient {
    private static int countdown = 100;
    private static ForestSounds.Place last = ForestSounds.Place.NONE;

    private ForestSoundsClient() {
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
        AbyssCentre.Centre centre = player.getData(AbyssCentre.DATA);
        if (segment == null || !centre.known()) {
            return;
        }
        double dx = player.getX() - centre.x();
        double dz = player.getZ() - centre.z();
        ForestSounds.Place place = ForestSounds.at(segment.toDepth(player.getEyeY()), Math.sqrt(dx * dx + dz * dz));
        var random = level.getRandom();
        if (place != last) {
            last = place;
            countdown = 20 + random.nextInt(60);
        }
        if (place == ForestSounds.Place.NONE || --countdown > 0) {
            return;
        }
        countdown = (int) (place.interval * 20.0 * (0.5 + random.nextDouble()));
        SoundEvent sound = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.parse(place.sound(level.getSkyDarken())));
        if (sound == null) {
            return;
        }
        double angle = random.nextDouble() * Math.PI * 2.0;
        double distance = place == ForestSounds.Place.CAMP ? 3.0 + random.nextDouble() * 8.0 : 6.0 + random.nextDouble() * 14.0;
        level.playLocalSound(player.getX() + Math.cos(angle) * distance, player.getY() + (random.nextDouble() - 0.3) * 6.0,
                player.getZ() + Math.sin(angle) * distance, sound, SoundSource.AMBIENT, 1.0F, 0.9F + random.nextFloat() * 0.2F, false);
    }
}
