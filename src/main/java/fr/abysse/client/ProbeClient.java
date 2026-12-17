package fr.abysse.client;

import fr.abysse.config.AbysseClientConfig;
import fr.abysse.item.ProbePing;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The relic probe on the client: the ping (higher and louder the nearer the cache) and a short shake of the view
 * that grows with the signal. Client options turn either off.
 */
public final class ProbeClient {
    private static final int SHAKE_TICKS = 14;
    private static float shake;
    private static int ticks;

    private ProbeClient() {
    }

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener(RegisterClientPayloadHandlersEvent.class,
                event -> event.register(ProbePing.TYPE, (payload, context) -> ping(payload.strength())));
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> {
            if (ticks > 0) {
                ticks--;
            }
        });
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeCameraAngles.class, ProbeClient::onCamera);
    }

    private static void ping(float strength) {
        Minecraft minecraft = Minecraft.getInstance();
        if (AbysseClientConfig.RELIC_PROBE_SOUND.get()) {
            if (strength <= 0) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 0.6F, 0.4F));
            } else {
                float pitch = 0.6F + 1.4F * strength;
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), pitch, 0.4F + 0.6F * strength));
                if (strength > 0.75F) {
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, pitch, 0.8F));
                }
            }
        }
        if (strength > 0 && AbysseClientConfig.RELIC_PROBE_SHAKE.get()) {
            shake = strength;
            ticks = SHAKE_TICKS;
        }
    }

    private static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        if (ticks <= 0) {
            return;
        }
        double t = ticks - event.getPartialTick();
        double fade = t / SHAKE_TICKS;
        double amount = 1.6 * shake * fade;
        event.setYaw(event.getYaw() + (float) (amount * Math.sin(t * 2.7)));
        event.setPitch(event.getPitch() + (float) (amount * 0.7 * Math.sin(t * 3.4 + 1.1)));
        event.setRoll(event.getRoll() + (float) (amount * 0.8 * Math.sin(t * 2.1 + 0.5)));
    }
}
