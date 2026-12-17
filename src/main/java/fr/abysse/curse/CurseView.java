package fr.abysse.curse;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * What a client needs to show the curse of its own player: sent by the server whenever it
 * changes noticeably.
 *
 * @param ascent       metres above the reference
 * @param severity     strength of the symptoms the client shows (0 to 1, see {@link CurseRules#severity}),
 *                     faded one to three minutes after the last climb ({@link CurseRules#fade})
 * @param warning      strength of the warning (0 to 1, see {@link CurseRules#warning}), faded the same way
 * @param layer        layer whose curse applies (1 to 7), 0 outside the Abyss
 * @param cursedHalves cursed half-hearts out of 20
 * @param narehate     the player has become a Narehate
 * @param weakField    the player stands in a weak-field zone
 * @param alert        the ascent has reached the warning (the depth meter turns red), faded or not
 */
public record CurseView(float ascent, float severity, float warning, int layer, int cursedHalves, boolean narehate, boolean weakField, boolean alert) {
    public static final CurseView NONE = new CurseView(0.0F, 0.0F, 0.0F, 0, 0, false, false, false);

    public static final StreamCodec<ByteBuf, CurseView> STREAM_CODEC = StreamCodec.of(
            (buf, view) -> {
                buf.writeFloat(view.ascent);
                buf.writeFloat(view.severity);
                buf.writeFloat(view.warning);
                buf.writeByte(view.layer);
                buf.writeByte(view.cursedHalves);
                buf.writeBoolean(view.narehate);
                buf.writeBoolean(view.weakField);
                buf.writeBoolean(view.alert);
            },
            buf -> new CurseView(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readByte(), buf.readByte(), buf.readBoolean(), buf.readBoolean(),
                    buf.readBoolean()));

    /** Whether the difference with another view is worth a packet. */
    public boolean differs(CurseView other) {
        return Math.abs(ascent - other.ascent) >= 0.25F || Math.abs(severity - other.severity) >= 0.01F
                || Math.abs(warning - other.warning) >= 0.02F || layer != other.layer || cursedHalves != other.cursedHalves
                || narehate != other.narehate || weakField != other.weakField || alert != other.alert;
    }
}
