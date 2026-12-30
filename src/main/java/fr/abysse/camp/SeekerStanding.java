package fr.abysse.camp;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Map;

/** What the camp remembers of a player: errands (0 not asked, 1 accepted, 2 done) and the first welcome. */
final class SeekerStanding {
    static final MapCodec<SeekerStanding> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("quests", Map.of()).forGetter(s -> s.quests),
            Codec.BOOL.optionalFieldOf("welcomed", false).forGetter(s -> s.welcomed)
    ).apply(instance, SeekerStanding::new));

    private final Map<String, Integer> quests;
    /** The name of the camp was shown on the first walk into it. */
    boolean welcomed;

    SeekerStanding() {
        this(Map.of(), false);
    }

    private SeekerStanding(Map<String, Integer> quests, boolean welcomed) {
        this.quests = new HashMap<>(quests);
        this.welcomed = welcomed;
    }

    int quest(String id) {
        return quests.getOrDefault(id, 0);
    }

    void setQuest(String id, int state) {
        quests.put(id, state);
    }
}
