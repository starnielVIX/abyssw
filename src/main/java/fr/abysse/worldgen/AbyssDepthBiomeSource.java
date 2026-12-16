package fr.abysse.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.abysse.Abysse;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.layer.LayerAmbiance;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

/**
 * Biome source {@code abysse:abyss_depth}: the layer biome of {@link LayerAmbiance} at the depth
 * of each quart. Every segment constant ({@code d = C − y}) is a multiple of 4, so the quarts of
 * two dimensions cover the same depths and an overlap zone gets the same biomes on both sides.
 */
public class AbyssDepthBiomeSource extends BiomeSource implements BiomeResolver {
    private static final Codec<AbyssSegment> SEGMENT_CODEC = Codec.STRING.comapFlatMap(
            path -> {
                AbyssSegment segment = AbyssSegment.byPath(path);
                return segment == null ? DataResult.error(() -> "Unknown Abyss segment: " + path) : DataResult.success(segment);
            },
            AbyssSegment::path);

    public static final MapCodec<AbyssDepthBiomeSource> CODEC = RecordCodecBuilder.mapCodec(
            i -> i.group(
                            RegistryOps.retrieveGetter(Registries.BIOME),
                            SEGMENT_CODEC.fieldOf("segment").forGetter(AbyssDepthBiomeSource::segment))
                    .apply(i, i.stable(AbyssDepthBiomeSource::new)));

    private final AbyssSegment segment;
    /** One holder per band of {@link LayerAmbiance#bands()}, same order. */
    private final List<Holder<Biome>> bands;
    /** Surface biomes of the ring around the hole (overworld only): the town plateau and the mountains. */
    private final Holder<Biome> plateau;
    private final Holder<Biome> mountain;
    private final Holder<Biome> coast;

    public AbyssDepthBiomeSource(HolderGetter<Biome> biomes, AbyssSegment segment) {
        this.segment = segment;
        this.bands = LayerAmbiance.bands().stream()
                .<Holder<Biome>>map(band -> biomes.getOrThrow(ResourceKey.create(Registries.BIOME,
                        Identifier.fromNamespaceAndPath(Abysse.MOD_ID, band.name()))))
                .toList();
        this.plateau = biomes.getOrThrow(ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "orth_plateau")));
        this.mountain = biomes.getOrThrow(ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "ring_mountain")));
        this.coast = biomes.getOrThrow(ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "orth_coast")));
    }

    /** Shallow turquoise water round the island and in the cove of the port. */
    public Holder<Biome> coast() {
        return coast;
    }

    public Holder<Biome> plateau() {
        return plateau;
    }

    public Holder<Biome> mountain() {
        return mountain;
    }

    public AbyssSegment segment() {
        return segment;
    }

    @Override
    protected MapCodec<AbyssDepthBiomeSource> codec() {
        return CODEC;
    }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return bands.stream();
    }

    @Override
    public BiomeResolver createResolver(Climate.Sampler sampler) {
        return this;
    }

    @Override
    public Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ) {
        return biomeAtDepth(segment.toDepth(QuartPos.toBlock(quartY) + 2));
    }

    public Holder<Biome> biomeAtDepth(int d) {
        return bands.get(LayerAmbiance.indexAt(d));
    }
}
