package fr.abysse.layer;

import fr.abysse.Abysse;
import fr.abysse.descent.AbyssZone;
import fr.abysse.worldgen.AbyssWorld;
import io.netty.buffer.ByteBuf;
import java.util.function.Supplier;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Where the Abyss is, sent to each player's own client when they join or respawn: the client draws
 * the clouds of the hole around it (the client does not know the world seed on a server).
 */
public final class AbyssCentre {
    /** Centre of the hole in block coordinates; {@code known} false outside an Abyss world. */
    public record Centre(boolean known, int x, int z) {
        public static final Centre NONE = new Centre(false, 0, 0);

        public static final StreamCodec<ByteBuf, Centre> STREAM_CODEC = StreamCodec.of(
                (buf, centre) -> {
                    buf.writeBoolean(centre.known);
                    buf.writeInt(centre.x);
                    buf.writeInt(centre.z);
                },
                buf -> new Centre(buf.readBoolean(), buf.readInt(), buf.readInt()));
    }

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Abysse.MOD_ID);

    public static final Supplier<AttachmentType<Centre>> DATA = ATTACHMENTS.register("abyss_centre",
            () -> AttachmentType.builder(() -> Centre.NONE).sync((holder, to) -> holder == to, Centre.STREAM_CODEC).build());

    private AbyssCentre() {
    }

    public static void register(IEventBus modEventBus) {
        ATTACHMENTS.register(modEventBus);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, event -> send(event.getEntity()));
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerRespawnEvent.class, event -> send(event.getEntity()));
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, event -> send(event.getEntity()));
    }

    private static void send(net.minecraft.world.entity.player.Player entity) {
        if (!(entity instanceof ServerPlayer player)) {
            return;
        }
        AbyssWorld world = AbyssZone.world(player.level().getServer());
        Centre centre = world == null ? Centre.NONE
                : new Centre(true, world.shape().location().centerX(), world.shape().location().centerZ());
        player.setData(DATA, centre);
    }
}
