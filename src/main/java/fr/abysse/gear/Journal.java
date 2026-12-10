package fr.abysse.gear;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;

/**
 * What a player has met in the Abyss, in the order it was met: creatures (by id) and relics (by
 * item id). Kept for good, even through death; the explorer's notebook reads it.
 */
public record Journal(List<String> creatures, List<String> relics) {
    public static final Journal EMPTY = new Journal(List.of(), List.of());

    public static final MapCodec<Journal> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.STRING.listOf().optionalFieldOf("creatures", List.of()).forGetter(Journal::creatures),
            Codec.STRING.listOf().optionalFieldOf("relics", List.of()).forGetter(Journal::relics)
    ).apply(instance, Journal::new));

    public Journal withCreature(String id) {
        if (creatures.contains(id)) {
            return this;
        }
        List<String> list = new ArrayList<>(creatures);
        list.add(id);
        return new Journal(List.copyOf(list), relics);
    }

    public Journal withRelic(String id) {
        if (relics.contains(id)) {
            return this;
        }
        List<String> list = new ArrayList<>(relics);
        list.add(id);
        return new Journal(creatures, List.copyOf(list));
    }
}
