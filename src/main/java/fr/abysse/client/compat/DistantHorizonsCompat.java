package fr.abysse.client.compat;

import fr.abysse.Abysse;
import fr.abysse.config.AbysseClientConfig;
import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssSegment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

/**
 * Optional compatibility with Distant Horizons. The segment dimensions of the Abyss are lost in a
 * golden or dark haze that ends a few hundred blocks away, yet Distant Horizons would generate and
 * draw their far terrain anyway: thousands of chunks 4,000 blocks tall, the heaviest of the mod,
 * for nothing the player can see. While the player is in a segment, its distant generation and LOD
 * drawing are switched off through its API (an API value, never written to the player's own config),
 * and given back as soon as the player is elsewhere (client option pauseDistantHorizonsInAbyss, on by default). Without Distant Horizons this class does nothing
 * and never touches its classes.
 */
public final class DistantHorizonsCompat {
    private static final String MOD_ID = "distanthorizons";
    /** Whether Distant Horizons is paused now (null: not decided yet). */
    private static @Nullable Boolean applied;
    private static boolean failed;

    private DistantHorizonsCompat() {
    }

    public static void register() {
        if (!ModList.get().isLoaded(MOD_ID)) {
            return;
        }
        Abysse.LOGGER.info("Distant Horizons found: its far terrain is paused inside the Abyss segments");
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
    }

    private static void tick() {
        if (failed) {
            return;
        }
        ClientLevel level = Minecraft.getInstance().level;
        ResourceKey<Level> dimension = level == null ? null : level.dimension();
        AbyssSegment segment = dimension == null ? null : AbyssDimensions.segmentOf(dimension);
        boolean pause = segment != null && !segment.isOverworld() && AbysseClientConfig.PAUSE_DISTANT_HORIZONS.get();
        if (applied != null && applied == pause) {
            return;
        }
        try {
            if (!DistantHorizonsBridge.pause(pause)) {
                return;
            }
        } catch (LinkageError | RuntimeException e) {
            // Another API version than the one we were built against: leave Distant Horizons alone.
            failed = true;
            Abysse.LOGGER.warn("Distant Horizons compatibility disabled", e);
            return;
        }
        applied = pause;
    }
}
