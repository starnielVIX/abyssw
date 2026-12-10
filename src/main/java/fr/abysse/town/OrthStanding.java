package fr.abysse.town;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What Orth remembers of a player: errands (0 not asked, 1 accepted, 2 done), first visit, first arrival, and
 * the places and quarters whose name was already shown on entering them.
 */
final class OrthStanding {
    static final MapCodec<OrthStanding> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("quests", Map.of()).forGetter(s -> s.quests),
            Codec.BOOL.optionalFieldOf("welcomed", false).forGetter(s -> s.welcomed),
            Codec.BOOL.optionalFieldOf("arrived", false).forGetter(s -> s.arrived),
            Codec.STRING.listOf().optionalFieldOf("seen", List.of()).forGetter(s -> List.copyOf(s.seen))
    ).apply(instance, OrthStanding::new));

    private final Map<String, Integer> quests;
    /** The name of the town was shown on the first walk into it. */
    boolean welcomed;
    /** The player has been brought to Orth at their first login (option spawnAtOrth). */
    boolean arrived;
    /** Places ("place:guild") and quarters ("district:port") already announced. */
    private final Set<String> seen;

    OrthStanding() {
        this(Map.of(), false, false, List.of());
    }

    private OrthStanding(Map<String, Integer> quests, boolean welcomed, boolean arrived, List<String> seen) {
        this.quests = new HashMap<>(quests);
        this.welcomed = welcomed;
        this.arrived = arrived;
        this.seen = new HashSet<>(seen);
    }

    /** Records a first entry: true the first time only. */
    boolean firstSight(String id) {
        return seen.add(id);
    }

    int quest(String id) {
        return quests.getOrDefault(id, 0);
    }

    void setQuest(String id, int state) {
        quests.put(id, state);
    }
}
