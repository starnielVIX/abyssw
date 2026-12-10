package fr.abysse.town;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Map;

/** What Orth remembers of a player: errands (0 not asked, 1 accepted, 2 done), first visit, first arrival. */
final class OrthStanding {
    static final MapCodec<OrthStanding> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("quests", Map.of()).forGetter(s -> s.quests),
            Codec.BOOL.optionalFieldOf("welcomed", false).forGetter(s -> s.welcomed),
            Codec.BOOL.optionalFieldOf("arrived", false).forGetter(s -> s.arrived)
    ).apply(instance, OrthStanding::new));

    private final Map<String, Integer> quests;
    /** The name of the town was shown on the first walk into it. */
    boolean welcomed;
    /** The player has been brought to Orth at their first login (option spawnAtOrth). */
    boolean arrived;

    OrthStanding() {
        this(Map.of(), false, false);
    }

    private OrthStanding(Map<String, Integer> quests, boolean welcomed, boolean arrived) {
        this.quests = new HashMap<>(quests);
        this.welcomed = welcomed;
        this.arrived = arrived;
    }

    int quest(String id) {
        return quests.getOrDefault(id, 0);
    }

    void setQuest(String id, int state) {
        quests.put(id, state);
    }
}
