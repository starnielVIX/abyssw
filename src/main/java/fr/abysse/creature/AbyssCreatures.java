package fr.abysse.creature;

import fr.abysse.Abysse;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registers the creatures and bosses of the Abyss, their sounds, spawns and lairs. */
public final class AbyssCreatures {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Abysse.MOD_ID);
    private static final List<Kind<?>> ALL = new ArrayList<>();

    /**
     * One creature: its id, entity type, shadow radius (client), attributes, and for giants the scale of the model in
     * the renderer (1 for the others).
     */
    public record Kind<T extends AbyssCreature>(String name, DeferredHolder<EntityType<?>, EntityType<T>> holder, float shadow,
                                                Supplier<AttributeSupplier.Builder> attributes, float scale) {
    }

    public static final DeferredHolder<EntityType<?>, EntityType<CreatureProjectile>> PROJECTILE = ENTITIES.register("creature_projectile",
            id -> EntityType.Builder.<CreatureProjectile>of(CreatureProjectile::new, MobCategory.MISC).noLootTable().sized(0.25F, 0.25F)
                    .clientTrackingRange(4).updateInterval(10).build(ResourceKey.create(Registries.ENTITY_TYPE, id)));

    // ---------------------------------------------------------------- layer 1
    public static final DeferredHolder<EntityType<?>, EntityType<Hammerbeak>> HAMMERBEAK =
            creature("hammerbeak", Hammerbeak::new, 0.9F, 0.8F, 0.4F, Hammerbeak::attributes);
    public static final DeferredHolder<EntityType<?>, EntityType<Silkfang>> SILKFANG =
            creature("silkfang", Silkfang::new, 1.2F, 0.7F, 0.6F, Silkfang::attributes);
    public static final DeferredHolder<EntityType<?>, EntityType<SilkfangMatriarch>> SILKFANG_MATRIARCH =
            creature("silkfang_matriarch", SilkfangMatriarch::new, 2.6F, 1.6F, 1.4F, SilkfangMatriarch::attributes);

    // ---------------------------------------------------------------- layer 2
    public static final DeferredHolder<EntityType<?>, EntityType<CorpseWeeper>> CORPSE_WEEPER =
            creature("corpse_weeper", CorpseWeeper::new, 0.8F, 0.8F, 0.4F, CorpseWeeper::attributes);
    public static final DeferredHolder<EntityType<?>, EntityType<Inbyo>> INBYO =
            creature("inbyo", Inbyo::new, 1.4F, 1.9F, 0.9F, Inbyo::attributes);
    public static final DeferredHolder<EntityType<?>, EntityType<WeeperAlpha>> WEEPER_ALPHA =
            creature("weeper_alpha", WeeperAlpha::new, 1.6F, 1.4F, 1.0F, WeeperAlpha::attributes);

    // ---------------------------------------------------------------- layer 3
    public static final DeferredHolder<EntityType<?>, EntityType<Madokajack>> MADOKAJACK =
            creature("madokajack", Madokajack::new, 2.4F, 1.4F, 1.6F, Madokajack::attributes);
    public static final DeferredHolder<EntityType<?>, EntityType<Neritantan>> NERITANTAN =
            creature("neritantan", Neritantan::new, 0.6F, 0.5F, 0.3F, Neritantan::attributes);
    /** No shadow: it passes for a bush. */
    public static final DeferredHolder<EntityType<?>, EntityType<Amakagame>> AMAKAGAME =
            creature("amakagame", Amakagame::new, 1.0F, 1.0F, 0.0F, Amakagame::attributes);
    public static final DeferredHolder<EntityType<?>, EntityType<CrimsonSplitjaw>> CRIMSON_SPLITJAW =
            creature("crimson_splitjaw", CrimsonSplitjaw::new, 2.0F, 1.4F, 1.2F, CrimsonSplitjaw::attributes);

    // ---------------------------------------------------------------- layer 4
    public static final DeferredHolder<EntityType<?>, EntityType<Shroombear>> SHROOMBEAR =
            creature("shroombear", Shroombear::new, 1.6F, 1.5F, 1.0F, Shroombear::attributes);
    /** No shadow: it passes for a cluster of flowers. */
    public static final DeferredHolder<EntityType<?>, EntityType<AmaranthineDeceptor>> AMARANTHINE_DECEPTOR =
            creature("amaranthine_deceptor", AmaranthineDeceptor::new, 0.8F, 0.5F, 0.0F, AmaranthineDeceptor::attributes);
    public static final DeferredHolder<EntityType<?>, EntityType<KazuraSquid>> KAZURA_SQUID =
            creature("kazura_squid", KazuraSquid::new, 1.2F, 1.6F, 0.0F, KazuraSquid::attributes);
    public static final DeferredHolder<EntityType<?>, EntityType<OrbPiercer>> ORB_PIERCER =
            creature("orb_piercer", OrbPiercer::new, 2.0F, 2.0F, 1.4F, OrbPiercer::attributes);

    // ---------------------------------------------------------------- layer 5
    /** No shadow: it lives under the water. */
    public static final DeferredHolder<EntityType<?>, EntityType<Gravefin>> GRAVEFIN =
            creature("gravefin", Gravefin::new, 1.4F, 0.7F, 0.0F, Gravefin::attributes);
    /** No shadow: a light in the air. */
    public static final DeferredHolder<EntityType<?>, EntityType<Glimmerbell>> GLIMMERBELL =
            creature("glimmerbell", Glimmerbell::new, 0.9F, 1.2F, 0.0F, Glimmerbell::attributes);
    public static final DeferredHolder<EntityType<?>, EntityType<TideboundSentinel>> TIDEBOUND_SENTINEL =
            creature("tidebound_sentinel", TideboundSentinel::new, 2.6F, 2.2F, 1.6F, TideboundSentinel::attributes);

    // ---------------------------------------------------------------- layer 6
    public static final DeferredHolder<EntityType<?>, EntityType<StrayNarehate>> STRAY_NAREHATE =
            creature("stray_narehate", StrayNarehate::new, 0.7F, 2.0F, 0.5F, StrayNarehate::attributes);
    /** No shadow: it passes for a cluster of crystal. */
    public static final DeferredHolder<EntityType<?>, EntityType<Prismscale>> PRISMSCALE =
            creature("prismscale", Prismscale::new, 1.1F, 0.7F, 0.0F, Prismscale::attributes);
    /** A giant about 35 m tall: the box holds its legs and body, its neck, head and coil are parts. */
    public static final DeferredHolder<EntityType<?>, EntityType<TurbinidDragon>> TURBINID_DRAGON =
            giant("turbinid_dragon", TurbinidDragon::new, 4.5F, 19.7F, 3.5F, TurbinidDragon::attributes, TurbinidDragon.RENDER_SCALE);

    // ---------------------------------------------------------------- layer 7
    public static final DeferredHolder<EntityType<?>, EntityType<StillWatcher>> STILL_WATCHER =
            creature("still_watcher", StillWatcher::new, 0.8F, 2.6F, 0.5F, StillWatcher::attributes);
    public static final DeferredHolder<EntityType<?>, EntityType<HollowHound>> HOLLOW_HOUND =
            creature("hollow_hound", HollowHound::new, 0.9F, 1.0F, 0.5F, HollowHound::attributes);
    /** No shadow: it drifts. */
    public static final DeferredHolder<EntityType<?>, EntityType<MirageWeaver>> MIRAGE_WEAVER =
            creature("mirage_weaver", MirageWeaver::new, 0.8F, 2.2F, 0.0F, MirageWeaver::attributes);
    public static final DeferredHolder<EntityType<?>, EntityType<AbyssNode>> ABYSS_NODE =
            creature("abyss_node", AbyssNode::new, 1.0F, 3.0F, 0.6F, AbyssNode::attributes);
    /** No shadow: it floats. */
    public static final DeferredHolder<EntityType<?>, EntityType<AbyssHeart>> ABYSS_HEART =
            creature("abyss_heart", AbyssHeart::new, 3.0F, 3.4F, 0.0F, AbyssHeart::attributes);

    static {
        // Layer 1: hammerbeaks live at their nests (CreatureSpawner.nestSpawn), a few stray along the cliffs;
        // silkfangs are rare, never two within 96 blocks.
        CreatureSpawner.add(new CreatureSpawner.Spawn(HAMMERBEAK, 0, 1350, 3, CreatureSpawner.Placement.WALL, 1, 1, 1, 1));
        CreatureSpawner.add(new CreatureSpawner.Spawn(SILKFANG, 200, 1400, 1, CreatureSpawner.Placement.GROUND, 2, 1, 1, 1, 16, 40, 96));
        CreatureSpawner.add(new CreatureSpawner.Spawn(SILKFANG, 200, 1400, 1, CreatureSpawner.Placement.WALL, 1, 1, 1, 1, 16, 40, 96));
        BossEncounters.lair(new BossEncounters.Lair(1, SILKFANG_MATRIARCH, 800, 1300, CreatureSpawner.Placement.GROUND, 3, 2));
        // Layer 2: weepers roost in flocks among the trees and the hanging clumps, hammerbeaks hunt over the plateaus;
        // each inbyo keeps its den (CreatureSpawner.denSpawn), a few stray on the clumps of the inverted forest.
        CreatureSpawner.add(new CreatureSpawner.Spawn(CORPSE_WEEPER, 1350, 2600, 10, CreatureSpawner.Placement.AIR, 1, 1, 2, 3));
        CreatureSpawner.add(new CreatureSpawner.Spawn(HAMMERBEAK, 1350, 2000, 4, CreatureSpawner.Placement.AIR, 1, 1, 1, 1));
        CreatureSpawner.add(new CreatureSpawner.Spawn(INBYO, 1350, 2450, 1, CreatureSpawner.Placement.GROUND, 2, 2, 1, 1));
        // The Weeper Mother keeps to her great nest in the inverted forest and rises out of it when a walker comes near.
        BossEncounters.lair(new BossEncounters.Lair(2, WEEPER_ALPHA, 2100, 2600, CreatureSpawner.Placement.AIR, 2, 2));
        BossEncounters.nest(2, world -> world.shape().routes().funnelDecor().inverted().bossNest());
        // Layer 3: the madokajack sails the void of the fault, neritantans graze the ledges, the amakagame
        // waits on the ledges and in the tunnels; the splitjaw haunts the middle of the fault.
        // Madokajacks live at their nests (CreatureSpawner.faultNestSpawn); a few strays sail the void.
        CreatureSpawner.add(new CreatureSpawner.Spawn(MADOKAJACK, 2600, 7000, 1, CreatureSpawner.Placement.AIR, 3, 2, 1, 1));
        CreatureSpawner.add(new CreatureSpawner.Spawn(NERITANTAN, 2600, 7000, 7, CreatureSpawner.Placement.GROUND, 1, 1, 2, 3));
        CreatureSpawner.add(new CreatureSpawner.Spawn(AMAKAGAME, 2600, 7000, 5, CreatureSpawner.Placement.GROUND, 1, 1, 1, 1));
        // The serpent keeps to the wreck of the pirate ship (d 3,000) and comes out over its deck.
        BossEncounters.lair(new BossEncounters.Lair(3, CRIMSON_SPLITJAW, fr.abysse.worldgen.shape.FaultNetwork.SHIP_DEPTH - 40,
                fr.abysse.worldgen.shape.FaultNetwork.SHIP_DEPTH + 30, CreatureSpawner.Placement.AIR, 2, 2));
        BossEncounters.nest(3, ShipBattle::lair);
        // Layer 4: shroombears doze on the caps, the deceptors hide in the field of eternal flowers, the kazura
        // hangs under the caps and in the hollow stems; the orb piercer rolls on the great caps.
        CreatureSpawner.add(new CreatureSpawner.Spawn(SHROOMBEAR, 7000, 12000, 6, CreatureSpawner.Placement.GROUND, 2, 2, 1, 1));
        CreatureSpawner.add(new CreatureSpawner.Spawn(AMARANTHINE_DECEPTOR, 9000, 10600, 8, CreatureSpawner.Placement.GROUND, 1, 1, 1, 2));
        CreatureSpawner.add(new CreatureSpawner.Spawn(KAZURA_SQUID, 7000, 12000, 6, CreatureSpawner.Placement.CEILING, 1, 2, 1, 1));
        BossEncounters.lair(new BossEncounters.Lair(4, ORB_PIERCER, 8000, 11500, CreatureSpawner.Placement.GROUND, 3, 3));
        // Layer 5: gravefins roam under the surface of the sea (seen from the ledges, the walkway and the elevator),
        // glimmerbells drift in the air over it; the sentinel climbs out of the sea onto the last ledges and the walkway.
        CreatureSpawner.add(new CreatureSpawner.Spawn(GRAVEFIN, 12200, 12990, 8, CreatureSpawner.Placement.WATER, 1, 1, 1, 2));
        CreatureSpawner.add(new CreatureSpawner.Spawn(GLIMMERBELL, 12100, 12400, 5, CreatureSpawner.Placement.AIR, 1, 2, 1, 1));
        BossEncounters.lair(new BossEncounters.Lair(5, TIDEBOUND_SENTINEL, 12150, 12395, CreatureSpawner.Placement.GROUND, 3, 3));
        // Layer 6: bands of stray narehates wander the spiral city, prismscales sleep among its crystals; now and then a
        // turbinid dragon, a peaceful giant, roams its streets alone (never two within 256 blocks), seen from afar.
        CreatureSpawner.add(new CreatureSpawner.Spawn(STRAY_NAREHATE, 13050, 15500, 8, CreatureSpawner.Placement.GROUND, 1, 2, 2, 3));
        CreatureSpawner.add(new CreatureSpawner.Spawn(PRISMSCALE, 13050, 15500, 5, CreatureSpawner.Placement.GROUND, 2, 1, 1, 1));
        CreatureSpawner.add(new CreatureSpawner.Spawn(TURBINID_DRAGON, 13100, 15450, 1, CreatureSpawner.Placement.GROUND, 7, 21, 1, 1,
                48, 96, 256));
        // Layer 7: neritantans again (their ears are the walker's best warning), the watcher, the blind packs and the
        // weaver; the Heart of the Abyss waits near the bottom. Its nodes only rise around it.
        CreatureSpawner.add(new CreatureSpawner.Spawn(NERITANTAN, 15500, 19900, 5, CreatureSpawner.Placement.GROUND, 1, 1, 2, 3));
        CreatureSpawner.add(new CreatureSpawner.Spawn(STILL_WATCHER, 15500, 19990, 3, CreatureSpawner.Placement.GROUND, 1, 3, 1, 1));
        CreatureSpawner.add(new CreatureSpawner.Spawn(HOLLOW_HOUND, 15500, 19990, 6, CreatureSpawner.Placement.GROUND, 1, 1, 3, 4));
        CreatureSpawner.add(new CreatureSpawner.Spawn(MIRAGE_WEAVER, 16000, 19990, 4, CreatureSpawner.Placement.GROUND, 1, 3, 1, 1));
        BossEncounters.lair(new BossEncounters.Lair(7, ABYSS_HEART, 18500, 19950, CreatureSpawner.Placement.AIR, 4, 4));
    }

    private AbyssCreatures() {
    }

    private static <T extends AbyssCreature> DeferredHolder<EntityType<?>, EntityType<T>> creature(String name, EntityType.EntityFactory<T> factory,
            float width, float height, float shadow, Supplier<AttributeSupplier.Builder> attributes) {
        DeferredHolder<EntityType<?>, EntityType<T>> holder = ENTITIES.register(name,
                id -> EntityType.Builder.of(factory, MobCategory.MONSTER).sized(width, height).clientTrackingRange(10)
                        .build(ResourceKey.create(Registries.ENTITY_TYPE, id)));
        CreatureSounds.declare(name);
        ALL.add(new Kind<>(name, holder, shadow, attributes, 1.0F));
        return holder;
    }

    /** A giant creature: seen from far away (tracking 256 blocks), drawn with its model scaled up. */
    private static <T extends AbyssCreature> DeferredHolder<EntityType<?>, EntityType<T>> giant(String name, EntityType.EntityFactory<T> factory,
            float width, float height, float shadow, Supplier<AttributeSupplier.Builder> attributes, float scale) {
        DeferredHolder<EntityType<?>, EntityType<T>> holder = ENTITIES.register(name,
                id -> EntityType.Builder.of(factory, MobCategory.MONSTER).sized(width, height).clientTrackingRange(16)
                        .build(ResourceKey.create(Registries.ENTITY_TYPE, id)));
        CreatureSounds.declare(name);
        ALL.add(new Kind<>(name, holder, shadow, attributes, scale));
        return holder;
    }

    /** Every creature (for the client renderers). */
    public static List<Kind<?>> all() {
        return ALL;
    }

    public static void register(IEventBus modEventBus) {
        ENTITIES.register(modEventBus);
        CreatureSounds.register(modEventBus);
        BossEncounters.register(modEventBus);
        ShipBattle.register(modEventBus);
        CreatureSpawner.register();
        FaultSky.register();
        Voices.register();
        modEventBus.addListener(EntityAttributeCreationEvent.class, event -> {
            for (Kind<?> kind : ALL) {
                event.put(kind.holder().get(), kind.attributes().get().build());
            }
        });
    }
}
