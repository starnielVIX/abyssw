package fr.abysse;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** Client-only entry point: never loaded on a dedicated server. */
@Mod(value = Abysse.MOD_ID, dist = Dist.CLIENT)
public final class AbysseClient {
    public AbysseClient(ModContainer container) {
        container.getEventBus().addListener(this::clientSetup);
    }

    private void clientSetup(FMLClientSetupEvent event) {
        Abysse.LOGGER.info("Abysse client ready.");
    }
}
