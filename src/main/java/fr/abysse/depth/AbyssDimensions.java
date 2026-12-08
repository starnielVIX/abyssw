package fr.abysse.depth;

import fr.abysse.Abysse;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** Bridges {@link AbyssSegment} and Minecraft dimension keys. */
public final class AbyssDimensions {
    private static final Map<AbyssSegment, ResourceKey<Level>> KEYS = new EnumMap<>(AbyssSegment.class);

    static {
        for (AbyssSegment segment : AbyssSegment.values()) {
            KEYS.put(segment, segment.isOverworld()
                    ? Level.OVERWORLD
                    : ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath(Abysse.MOD_ID, segment.path())));
        }
    }

    private AbyssDimensions() {
    }

    public static ResourceKey<Level> key(AbyssSegment segment) {
        return KEYS.get(segment);
    }

    /** Segment of a dimension, or {@code null} if the dimension is not part of the Abyss (nether, end...). */
    public static AbyssSegment segmentOf(ResourceKey<Level> dimension) {
        if (dimension.equals(Level.OVERWORLD)) {
            return AbyssSegment.OVERWORLD;
        }
        Identifier id = dimension.identifier();
        return Abysse.MOD_ID.equals(id.getNamespace()) ? AbyssSegment.byPath(id.getPath()) : null;
    }
}
