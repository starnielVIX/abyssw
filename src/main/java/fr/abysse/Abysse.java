package fr.abysse;

import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.slf4j.Logger;

/** Common entry point of the Abyss mod. Every registry is wired from here. */
@Mod(Abysse.MOD_ID)
public final class Abysse {
    public static final String MOD_ID = "abysse";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Abysse(IEventBus modEventBus, ModContainer modContainer) {
        modEventBus.addListener(this::commonSetup);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        LOGGER.info("Abysse loaded: the Abyss awaits.");
    }
}
