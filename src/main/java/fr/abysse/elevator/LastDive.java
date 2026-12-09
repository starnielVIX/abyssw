package fr.abysse.elevator;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * What the elevator of the Ido Front knows about a player: whether they read the warning book to
 * its last page, whether they took the last dive (marked for good), and whether a ride was under
 * way (to finish it at the foot if they left during it). Saved with the player, kept on death.
 */
public final class LastDive {
    static final MapCodec<LastDive> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.BOOL.optionalFieldOf("read", false).forGetter(LastDive::read),
            Codec.BOOL.optionalFieldOf("marked", false).forGetter(LastDive::marked),
            Codec.BOOL.optionalFieldOf("riding", false).forGetter(LastDive::riding)
    ).apply(instance, LastDive::new));

    private boolean read;
    private boolean marked;
    private boolean riding;

    public LastDive() {
        this(false, false, false);
    }

    LastDive(boolean read, boolean marked, boolean riding) {
        this.read = read;
        this.marked = marked;
        this.riding = riding;
    }

    /** Read the warning book to its last page. */
    public boolean read() {
        return read;
    }

    /** Took the elevator: may never go back above layer 6. */
    public boolean marked() {
        return marked;
    }

    /** A ride down was under way. */
    public boolean riding() {
        return riding;
    }

    void setRead(boolean read) {
        this.read = read;
    }

    void setMarked(boolean marked) {
        this.marked = marked;
    }

    void setRiding(boolean riding) {
        this.riding = riding;
    }
}
