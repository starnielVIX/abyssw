package fr.abysse.gear;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.world.item.Item;
import org.jspecify.annotations.Nullable;

/**
 * Grades of the relics, from the commonest (4) to the rarest (1), and the special grade of the relics
 * no one can price. The relics are listed here with their grade: the notebook, the guild and the relic
 * market of Orth read this list.
 */
public enum RelicGrade {
    FOURTH("4", 4),
    THIRD("3", 12),
    SECOND("2", 36),
    FIRST("1", 96),
    SPECIAL("special", 240);

    private static final Map<Supplier<? extends Item>, RelicGrade> RELICS = new LinkedHashMap<>();

    private final String id;
    /** What the relic market of Orth pays for it, in emeralds. */
    private final int price;

    RelicGrade(String id, int price) {
        this.id = id;
        this.price = price;
    }

    public String id() {
        return id;
    }

    public int price() {
        return price;
    }

    /** Lists a relic with its grade (at registration). */
    public static void relic(Supplier<? extends Item> item, RelicGrade grade) {
        RELICS.put(item, grade);
    }

    /** Grade of a relic, or null if the item is not a relic. */
    public static @Nullable RelicGrade gradeOf(@Nullable Item item) {
        if (item == null) {
            return null;
        }
        for (Map.Entry<Supplier<? extends Item>, RelicGrade> entry : RELICS.entrySet()) {
            if (entry.getKey().get() == item) {
                return entry.getValue();
            }
        }
        return null;
    }

    /** Grade of a relic, the fourth if the item is not listed. */
    public static RelicGrade of(@Nullable Item item) {
        RelicGrade grade = gradeOf(item);
        return grade == null ? FOURTH : grade;
    }

    public static Map<Supplier<? extends Item>, RelicGrade> all() {
        return Collections.unmodifiableMap(RELICS);
    }
}
