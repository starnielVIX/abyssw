package fr.abysse.creature;

import fr.abysse.Abysse;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Sound events of the creatures: {@code abysse:entity.<creature>.<kind>}. Each one is defined in
 * sounds.json and plays sounds/entity/&lt;creature&gt;/&lt;kind&gt;.ogg, made with ElevenLabs by tools/elevenlabs.py.
 */
public final class CreatureSounds {
    public enum Kind { AMBIENT, HURT, DEATH, ATTACK, SPECIAL }

    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, Abysse.MOD_ID);
    private static final Map<String, Supplier<SoundEvent>> EVENTS = new HashMap<>();

    private CreatureSounds() {
    }

    /** Declares the sound events of a creature. */
    static void declare(String creature) {
        for (Kind kind : Kind.values()) {
            String path = key(creature, kind);
            EVENTS.put(path, SOUNDS.register(path, () -> SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Abysse.MOD_ID, path))));
        }
    }

    private static String key(String creature, Kind kind) {
        return "entity." + creature + "." + kind.name().toLowerCase(java.util.Locale.ROOT);
    }

    public static SoundEvent get(String creature, Kind kind) {
        return EVENTS.get(key(creature, kind)).get();
    }

    static void register(IEventBus modEventBus) {
        SOUNDS.register(modEventBus);
    }
}
