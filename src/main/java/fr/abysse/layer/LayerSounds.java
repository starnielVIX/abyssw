package fr.abysse.layer;

import fr.abysse.Abysse;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Ambient sound events of the layer biomes ({@link LayerAmbiance}). Their files are vanilla
 * sounds pitched and mixed in {@code assets/abysse/sounds.json}.
 */
public final class LayerSounds {
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, Abysse.MOD_ID);

    private static final String[] EVENTS = {
            "ambient.cliffs.loop", "ambient.cliffs.additions",
            "ambient.jungle.loop", "ambient.jungle.additions",
            "ambient.inverted_forest.loop",
            "ambient.plateaus.day", "ambient.plateaus.night", "ambient.rim", "ambient.neck",
            "ambient.canopy.day", "ambient.canopy.night", "ambient.camp",
            "ambient.great_fault.loop", "ambient.great_fault.additions",
            "ambient.goblet.loop", "ambient.goblet.additions",
            "ambient.sea_of_corpses.loop", "ambient.sea_of_corpses.additions",
            "ambient.capital.loop", "ambient.capital.additions",
            "ambient.maelstrom.loop", "ambient.maelstrom.additions",
    };

    /** Low bell when a layer is entered for the first time. */
    public static final DeferredHolder<SoundEvent, SoundEvent> LAYER_ENTER = SOUNDS.register("layer.enter",
            () -> SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "layer.enter")));

    static {
        for (String name : EVENTS) {
            SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Abysse.MOD_ID, name)));
        }
    }

    private LayerSounds() {
    }

    public static void register(IEventBus modEventBus) {
        SOUNDS.register(modEventBus);
    }
}
