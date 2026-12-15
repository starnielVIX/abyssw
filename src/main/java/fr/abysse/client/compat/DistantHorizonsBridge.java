package fr.abysse.client.compat;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiGeneratorPlan;
import com.seibel.distanthorizons.api.interfaces.config.IDhApiConfig;

/** The only class that names Distant Horizons; loaded only when that mod is present. */
final class DistantHorizonsBridge {
    private DistantHorizonsBridge() {
    }

    /**
     * Pauses (or gives back) distant generation and LOD drawing. Returns false while the API is not
     * ready yet (its configs are set once Distant Horizons has started).
     */
    static boolean pause(boolean paused) {
        IDhApiConfig configs = DhApi.Delayed.configs;
        if (configs == null) {
            return false;
        }
        if (paused) {
            configs.worldGenerator().GeneratorPlan().setValue(EDhApiGeneratorPlan.DISABLED);
            configs.graphics().renderingEnabled().setValue(false);
        } else {
            configs.worldGenerator().GeneratorPlan().clearValue();
            configs.graphics().renderingEnabled().clearValue();
        }
        return true;
    }
}
