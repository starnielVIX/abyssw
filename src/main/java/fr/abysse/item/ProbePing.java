package fr.abysse.item;

import fr.abysse.Abysse;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Sent to the player who used a relic probe: how strong the signal is (0 = nothing within reach, 1 = right on
 * the cache). The client plays the ping and shakes the view, unless its options turn them off.
 */
public record ProbePing(float strength) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<ProbePing> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "probe_ping"));
    public static final StreamCodec<ByteBuf, ProbePing> CODEC = ByteBufCodecs.FLOAT.map(ProbePing::new, ProbePing::strength);

    @Override
    public CustomPacketPayload.Type<ProbePing> type() {
        return TYPE;
    }
}
