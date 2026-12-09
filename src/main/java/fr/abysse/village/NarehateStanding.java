package fr.abysse.village;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Map;

/**
 * What the living city remembers of a player: until when they are an outcast, how many offences
 * they committed, and where they stand in each quest (1 accepted, 2 done). Saved with the
 * player, kept on death.
 */
public final class NarehateStanding {
    static final MapCodec<NarehateStanding> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.LONG.optionalFieldOf("outcast_until", 0L).forGetter(s -> s.outcastUntil),
            Codec.LONG.optionalFieldOf("last_offence", 0L).forGetter(s -> s.lastOffence),
            Codec.INT.optionalFieldOf("offences", 0).forGetter(s -> s.offences),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("quests", Map.of()).forGetter(s -> s.quests),
            Codec.BOOL.optionalFieldOf("welcomed", false).forGetter(s -> s.welcomed)
    ).apply(instance, NarehateStanding::new));

    long outcastUntil;
    long lastOffence;
    int offences;
    final Map<String, Integer> quests;
    /** Heard the name of the city once. */
    boolean welcomed;

    public NarehateStanding() {
        this(0L, 0L, 0, Map.of(), false);
    }

    private NarehateStanding(long outcastUntil, long lastOffence, int offences, Map<String, Integer> quests, boolean welcomed) {
        this.outcastUntil = outcastUntil;
        this.lastOffence = lastOffence;
        this.offences = offences;
        this.quests = new HashMap<>(quests);
        this.welcomed = welcomed;
    }

    int quest(String id) {
        return quests.getOrDefault(id, 0);
    }

    void setQuest(String id, int state) {
        quests.put(id, state);
    }

    /** Forgets everything (for /abysse cure). */
    void clear() {
        outcastUntil = 0L;
        lastOffence = 0L;
        offences = 0;
    }
}
