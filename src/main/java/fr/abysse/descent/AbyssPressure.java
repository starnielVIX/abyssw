package fr.abysse.descent;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import fr.abysse.Abysse;
import fr.abysse.config.AbysseConfig;
import fr.abysse.elevator.ElevatorCabin;
import fr.abysse.depth.AbyssLayer;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Applies {@link PressureReserve} to players in the Abyss: slowness and blurred vision (darkness
 * pulses) when the reserve is empty, growing damage when they keep going down. The reserve is
 * saved with the player and starts full after a respawn.
 */
public final class AbyssPressure {
    public static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "pressure"));
    public static final String EMPTY_KEY = "abysse.pressure.empty";

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Abysse.MOD_ID);

    private static final MapCodec<PressureReserve> CODEC = Codec.DOUBLE.fieldOf("reserve").xmap(PressureReserve::new, PressureReserve::reserve);

    public static final Supplier<AttachmentType<PressureReserve>> RESERVE = ATTACHMENTS.register("pressure",
            () -> AttachmentType.builder(() -> new PressureReserve(capacity())).serialize(CODEC).build());

    private AbyssPressure() {
    }

    public static void register(IEventBus modEventBus) {
        ATTACHMENTS.register(modEventBus);
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, AbyssPressure::onPlayerTick);
    }

    public static double capacity() {
        return AbysseConfig.PRESSURE_RESERVE.getAsDouble();
    }

    /** The pressure reserve of a player (metres of descent left). */
    public static PressureReserve of(ServerPlayer player) {
        return player.getData(RESERVE);
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        PressureReserve reserve = of(player);
        if (!AbysseConfig.PRESSURE_ENABLED.getAsBoolean() || !AbyssZone.appliesTo(player) || !player.isAlive()
                || player.getVehicle() instanceof ElevatorCabin) {
            // The cabin of the elevator is pressurised: the ride costs nothing.
            reserve.forgetPosition();
            return;
        }
        double depth = AbyssZone.depth(level, player.getY());
        if (depth < AbyssLayer.FOREST_OF_TEMPTATION.bottomDepth()) {
            // No abyssal pressure in the first two layers: the reserve stays full until the Great Fault.
            reserve.refill(capacity());
            return;
        }
        double before = reserve.reserve();
        PressureReserve.Status status = reserve.tick(depth, capacity(), AbysseConfig.pressureRecharge(AbyssLayer.at(depth).number()));
        if (status == PressureReserve.Status.FINE) {
            return;
        }
        if (before > 0.0) {
            player.sendOverlayMessage(Component.translatable(EMPTY_KEY));
        }
        if (player.tickCount % 20 == 0) {
            player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1, false, false, true));
            player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, false, true));
        }
        if (status == PressureReserve.Status.HIT) {
            player.hurtServer(level, level.damageSources().source(DAMAGE), reserve.hitDamage());
        }
    }
}
