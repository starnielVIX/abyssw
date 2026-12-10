package fr.abysse.worldgen;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import org.slf4j.Logger;

/**
 * Gives an Abyss world the icon of the mod when it has none. The client takes an automatic
 * screenshot for the icon of a singleplayer world only while {@code icon.png} is missing, and that
 * screenshot crashed the game on some machines: with the file in place it is never taken. An icon
 * that already exists is never replaced.
 */
public final class WorldIcon {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String RESOURCE = "/assets/abysse/world_icon.png";

    private WorldIcon() {
    }

    public static void register() {
        // Fired on the server thread once the levels are loaded, before any client can join and render.
        NeoForge.EVENT_BUS.addListener(ServerStartingEvent.class, event -> give(event.getServer()));
    }

    private static void give(MinecraftServer server) {
        if (!(server.overworld().getChunkSource().getGenerator() instanceof AbyssChunkGenerator)) {
            return;
        }
        server.getWorldScreenshotFile().ifPresent(path -> {
            if (Files.exists(path)) {
                return;
            }
            try (InputStream icon = WorldIcon.class.getResourceAsStream(RESOURCE)) {
                if (icon == null) {
                    LOGGER.warn("World icon {} missing from the mod", RESOURCE);
                    return;
                }
                Files.copy(icon, path);
                LOGGER.info("Gave the world its Abyss icon: {}", path);
            } catch (IOException e) {
                LOGGER.warn("Could not write the world icon {}", path, e);
            }
        });
    }
}
