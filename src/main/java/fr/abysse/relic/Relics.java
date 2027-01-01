package fr.abysse.relic;

import com.mojang.serialization.Codec;
import fr.abysse.Abysse;
import fr.abysse.creature.AbyssBoss;
import fr.abysse.gear.ExplorerGear;
import fr.abysse.gear.RelicGrade;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.GameEventTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.minecraft.core.registries.Registries;

/**
 * The relics of the Abyss (phase 8): objects left by a civilisation no one remembers, found in the
 * ruins and caves of the layers and on the great creatures. Each one is listed in {@link RelicGrade}
 * with its grade (the notebook notes it, the relic market of Orth buys it at the price of its grade).
 * The Curse-Warding Box, a relic of the second grade, was made before them (in {@code AbysseItems}).
 */
public final class Relics {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Abysse.MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Abysse.MOD_ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Abysse.MOD_ID);

    /** Game time at which a resting relic may act again. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Long>> READY = COMPONENTS.registerComponentType("relic_ready",
            builder -> builder.persistent(Codec.LONG).networkSynchronized(ByteBufCodecs.VAR_LONG));
    /** Game time at which the Unheard Bell gets back one charge. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Long>> RECHARGE = COMPONENTS.registerComponentType("relic_recharge",
            builder -> builder.persistent(Codec.LONG).networkSynchronized(ByteBufCodecs.VAR_LONG));

    /** Thousand-Men Pins driven into the body (kept for life, and past death). */
    public static final Supplier<AttachmentType<Integer>> PINS = ATTACHMENTS.register("thousand_men_pins",
            () -> AttachmentType.builder(() -> 0).serialize(Codec.INT.fieldOf("pins")).copyOnDeath().build());
    public static final int MAX_PINS = 10;
    private static final Identifier PINS_MODIFIER = Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "thousand_men_pins");

    /** Light of the Sun Sphere held in a hand. */
    public static final int SUN_LIGHT = 15;
    /** Reach of the Ward Lantern. */
    private static final double WARD_REACH = 5.0;
    /** How much of a fall the Featherstone takes away. */
    private static final float FEATHER = 0.5F;

    private static final List<DeferredItem<? extends Item>> ALL = new ArrayList<>();

    // ------------------------------------------------------------------ fourth grade

    /** Bone Needle: sews a wound shut (4 health), eight times. */
    public static final DeferredItem<RelicItem> BONE_NEEDLE = relic("bone_needle", RelicGrade.FOURTH,
            properties -> properties.durability(8).rarity(Rarity.UNCOMMON), 20, Relics::sew);
    /** Echo Stone: struck, it makes every creature within 32 blocks shine through the rock for 10 s. */
    public static final DeferredItem<RelicItem> ECHO_STONE = relic("echo_stone", RelicGrade.FOURTH,
            properties -> properties.durability(64).rarity(Rarity.UNCOMMON), 30 * 20, Relics::echo);
    /** Dewdrop Crystal: washes every harmful effect away, four times. */
    public static final DeferredItem<RelicItem> DEWDROP_CRYSTAL = relic("dewdrop_crystal", RelicGrade.FOURTH,
            properties -> properties.durability(4).rarity(Rarity.UNCOMMON), 40, Relics::cleanse);

    /*
     * The six small relics of the caches of layer 1 (step 5): curiosities with no power, valued by the relic market
     * and counted by the guild for the blue whistle.
     */
    /** Warm Stone: always lukewarm, even in cold water. */
    public static final DeferredItem<Item> WARM_STONE = plain("warm_stone", RelicGrade.FOURTH,
            properties -> properties.stacksTo(16).rarity(Rarity.UNCOMMON));
    /** Echo Shell: held to the ear, a far voice nobody understands. */
    public static final DeferredItem<Item> ECHO_SHELL = plain("echo_shell", RelicGrade.FOURTH,
            properties -> properties.stacksTo(16).rarity(Rarity.UNCOMMON));
    /** Weighted Feather: a feather as heavy as a stone. */
    public static final DeferredItem<Item> WEIGHTED_FEATHER = plain("weighted_feather", RelicGrade.FOURTH,
            properties -> properties.stacksTo(16).rarity(Rarity.UNCOMMON));
    /** Mist Pearl: a pearl that holds a little fog moving inside. */
    public static final DeferredItem<Item> MIST_PEARL = plain("mist_pearl", RelicGrade.FOURTH,
            properties -> properties.stacksTo(16).rarity(Rarity.UNCOMMON));
    /** Muffled Bell: a bell with no clapper that rings only underwater. */
    public static final DeferredItem<Item> MUFFLED_BELL = plain("muffled_bell", RelicGrade.FOURTH,
            properties -> properties.stacksTo(16).rarity(Rarity.UNCOMMON));
    /** Ancient Coin: a coin of a forgotten city, its face worn smooth. */
    public static final DeferredItem<Item> ANCIENT_COIN = plain("ancient_coin", RelicGrade.FOURTH,
            properties -> properties.stacksTo(16).rarity(Rarity.UNCOMMON));

    /*
     * The relics of the forest of layer 2 (rebuilt, step 6): curiosities with no power, hidden in the clumps of the
     * inverted forest and in hollow trunks of the plateaus, now and then carried by a weeper or an inbyo.
     */
    /** Whisper Leaf: a dry leaf that rustles like a low voice. */
    public static final DeferredItem<Item> WHISPER_LEAF = plain("whisper_leaf", RelicGrade.FOURTH,
            properties -> properties.stacksTo(16).rarity(Rarity.UNCOMMON));
    /** Sap Amber: hardened sap with an insect that still glows. */
    public static final DeferredItem<Item> SAP_AMBER = plain("sap_amber", RelicGrade.FOURTH,
            properties -> properties.stacksTo(16).rarity(Rarity.UNCOMMON));
    /** Root Ring: a petrified root curled into a ring. */
    public static final DeferredItem<Item> ROOT_RING = plain("root_ring", RelicGrade.FOURTH,
            properties -> properties.stacksTo(16).rarity(Rarity.UNCOMMON));
    /** Hollow Flute: a flute without holes that plays one note. */
    public static final DeferredItem<Item> HOLLOW_FLUTE = plain("hollow_flute", RelicGrade.FOURTH,
            properties -> properties.stacksTo(16).rarity(Rarity.UNCOMMON));

    // ------------------------------------------------------------------ third grade

    /** Dusk Compass: its needle always points down. */
    public static final DeferredItem<Item> DUSK_COMPASS = plain("dusk_compass", RelicGrade.THIRD,
            properties -> properties.stacksTo(16).rarity(Rarity.UNCOMMON));
    /** Canopy Seed: a seed of a giant leaf that never sprouts. */
    public static final DeferredItem<Item> CANOPY_SEED = plain("canopy_seed", RelicGrade.THIRD,
            properties -> properties.stacksTo(16).rarity(Rarity.UNCOMMON));

    // Curiosities of the Great Fault (layer 3): no power, hidden in walled niches of its tunnels.
    /** Still Hourglass: its sand hangs halfway and never falls. */
    public static final DeferredItem<Item> STILL_HOURGLASS = plain("still_hourglass", RelicGrade.THIRD,
            properties -> properties.stacksTo(16).rarity(Rarity.UNCOMMON));
    /** Bone Key: carved from one bone, it fits no lock anyone has found. */
    public static final DeferredItem<Item> BONE_KEY = plain("bone_key", RelicGrade.THIRD,
            properties -> properties.stacksTo(16).rarity(Rarity.UNCOMMON));
    /** Vein Shard: a splinter of the red veins of the fault, warm to the touch. */
    public static final DeferredItem<Item> VEIN_SHARD = plain("vein_shard", RelicGrade.THIRD,
            properties -> properties.stacksTo(16).rarity(Rarity.UNCOMMON));
    /** Spiral Shell: a sea shell turning the wrong way, found far from any sea. */
    public static final DeferredItem<Item> SPIRAL_SHELL = plain("spiral_shell", RelicGrade.THIRD,
            properties -> properties.stacksTo(16).rarity(Rarity.UNCOMMON));
    /** Pale Plume: a flight feather that falls upwards when let go in the dark. */
    public static final DeferredItem<Item> PALE_PLUME = plain("pale_plume", RelicGrade.THIRD,
            properties -> properties.stacksTo(16).rarity(Rarity.UNCOMMON));
    /** Fault Lens: a disc of clear stone; through it the rock looks thinner. */
    public static final DeferredItem<Item> FAULT_LENS = plain("fault_lens", RelicGrade.THIRD,
            properties -> properties.stacksTo(16).rarity(Rarity.UNCOMMON));

    /** Ever-Full Flask: a meal of water and salt that comes back every five minutes. */
    public static final DeferredItem<RelicItem> EVER_FULL_FLASK = relic("ever_full_flask", RelicGrade.THIRD,
            properties -> properties.stacksTo(1).rarity(Rarity.UNCOMMON), 5 * 60 * 20, Relics::drink);
    /** Featherstone: carried, falls hurt half as much (not the deadly fall of the shaft). */
    public static final DeferredItem<Item> FEATHERSTONE = plain("featherstone", RelicGrade.THIRD,
            properties -> properties.stacksTo(1).rarity(Rarity.UNCOMMON));
    /** Silent Sandals: worn, the steps make no sound, no vibration, and the blind hounds hear nothing. */
    public static final DeferredItem<Item> SILENT_SANDALS = plain("silent_sandals", RelicGrade.THIRD,
            properties -> properties.stacksTo(1).rarity(Rarity.UNCOMMON).equippable(EquipmentSlot.FEET));
    /** Deepwater Scale: carried, the bearer breathes and swims fast in water (the Sea of Corpses does not care). */
    public static final DeferredItem<Item> DEEPWATER_SCALE = plain("deepwater_scale", RelicGrade.THIRD,
            properties -> properties.stacksTo(1).rarity(Rarity.UNCOMMON));

    // ------------------------------------------------------------------ second grade

    /** Star Compass: always points to the bottom of the Abyss. */
    public static final DeferredItem<StarCompassItem> STAR_COMPASS = register("star_compass", RelicGrade.SECOND, StarCompassItem::new,
            properties -> properties.stacksTo(1).rarity(Rarity.RARE));
    /** Sun Sphere: held, an eternal light. */
    public static final DeferredItem<Item> SUN_SPHERE = plain("sun_sphere", RelicGrade.SECOND,
            properties -> properties.stacksTo(1).rarity(Rarity.RARE));
    /** Thousand-Men Pins: each pin driven in gives one more point of strength for good (ten at most). */
    public static final DeferredItem<RelicItem> THOUSAND_MEN_PINS = relic("thousand_men_pins", RelicGrade.SECOND,
            properties -> properties.stacksTo(16).rarity(Rarity.RARE), 0, Relics::pin);
    /** Ward Lantern: held, it pushes hostile creatures back (not the great ones). */
    public static final DeferredItem<Item> WARD_LANTERN = plain("ward_lantern", RelicGrade.SECOND,
            properties -> properties.stacksTo(1).rarity(Rarity.RARE));

    // ------------------------------------------------------------------ first grade

    /** Blaze Reap: the pickaxe whose strikes explode. */
    public static final DeferredItem<BlazeReapItem> BLAZE_REAP = register("blaze_reap", RelicGrade.FIRST, BlazeReapItem::new,
            properties -> properties.pickaxe(ToolMaterial.DIAMOND, 4.0F, -2.8F).durability(1200).rarity(Rarity.EPIC).fireResistant());
    /** Aubade Mirror: the bearer's reflection takes their wounds: full health, clean, shielded; rests twenty minutes. */
    public static final DeferredItem<RelicItem> AUBADE_MIRROR = relic("aubade_mirror", RelicGrade.FIRST,
            properties -> properties.stacksTo(1).rarity(Rarity.EPIC), 20 * 60 * 20, Relics::mend);

    // ------------------------------------------------------------------ special grade

    /** Unheard Bell: stops time around the ringer for six seconds; three charges. */
    public static final DeferredItem<UnheardBellItem> UNHEARD_BELL = register("unheard_bell", RelicGrade.SPECIAL, UnheardBellItem::new,
            properties -> properties.rarity(Rarity.EPIC).fireResistant());

    private Relics() {
    }

    private static <I extends Item> DeferredItem<I> register(String name, RelicGrade grade, java.util.function.Function<Item.Properties, I> factory,
            java.util.function.UnaryOperator<Item.Properties> properties) {
        DeferredItem<I> item = ITEMS.registerItem(name, factory, properties);
        RelicGrade.relic(item, grade);
        ALL.add(item);
        return item;
    }

    private static DeferredItem<Item> plain(String name, RelicGrade grade, java.util.function.UnaryOperator<Item.Properties> properties) {
        return register(name, grade, Item::new, properties);
    }

    private static DeferredItem<RelicItem> relic(String name, RelicGrade grade, java.util.function.UnaryOperator<Item.Properties> properties,
            int rest, RelicItem.Power power) {
        return register(name, grade, p -> new RelicItem(p, rest, power), properties);
    }

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
        COMPONENTS.register(modEventBus);
        ATTACHMENTS.register(modEventBus);
        modEventBus.addListener(BuildCreativeModeTabContentsEvent.class, event -> {
            if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
                ALL.forEach(event::accept);
            }
        });
        ExplorerGear.emitter(player -> holds(player, SUN_SPHERE.get()) ? SUN_LIGHT : 0);
        TimeStill.register();
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, Relics::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(LivingFallEvent.class, event -> {
            if (event.getEntity() instanceof Player player && player.getInventory().contains(stack -> stack.is(FEATHERSTONE.get()))) {
                event.setDamageMultiplier(event.getDamageMultiplier() * FEATHER);
            }
        });
        NeoForge.EVENT_BUS.addListener(VanillaGameEvent.class, event -> {
            if (silent(event.getCause()) && event.getVanillaEvent().is(GameEventTags.IGNORE_VIBRATIONS_SNEAKING)) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener(PlayLevelSoundEvent.AtEntity.class, event -> {
            if (silent(event.getEntity()) && footstep(event.getSound())) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener(PlayLevelSoundEvent.AtPosition.class, event -> {
            // A player's own sounds reach the others by position only: find the wearer standing there.
            if (footstep(event.getSound())) {
                Vec3 at = event.getPosition();
                for (Player player : event.getLevel().players()) {
                    if (silent(player) && player.position().distanceToSqr(at) < 1.0E-4) {
                        event.setCanceled(true);
                        return;
                    }
                }
            }
        });
    }

    /** Every relic of this class, in the order of the grades. */
    public static List<DeferredItem<? extends Item>> all() {
        return List.copyOf(ALL);
    }

    /** Whether the entity walks in Silent Sandals. */
    public static boolean silent(Entity entity) {
        return entity instanceof Player player && player.getItemBySlot(EquipmentSlot.FEET).is(SILENT_SANDALS.get());
    }

    private static boolean footstep(Holder<SoundEvent> sound) {
        String path = sound.value().location().getPath();
        return path.endsWith(".step") || path.endsWith(".fall") || path.endsWith(".swim") || path.endsWith(".splash");
    }

    private static boolean holds(Player player, Item item) {
        return player.getMainHandItem().is(item) || player.getOffhandItem().is(item);
    }

    // ------------------------------------------------------------------ powers

    private static boolean sew(ServerLevel level, ServerPlayer player, ItemStack stack) {
        if (player.getHealth() >= player.getMaxHealth()) {
            player.sendOverlayMessage(Component.translatable("abysse.relic.no_wound"));
            return false;
        }
        player.heal(4.0F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 0.8F, 1.6F);
        return true;
    }

    private static boolean echo(ServerLevel level, ServerPlayer player, ItemStack stack) {
        int found = 0;
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(32.0),
                e -> e != player && !(e instanceof Player) && e.isAlive())) {
            if (living.distanceToSqr(player) <= 32.0 * 32.0) {
                living.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0, false, false), player);
                found++;
            }
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.2F, 0.6F);
        level.sendParticles(ParticleTypes.SONIC_BOOM, player.getX(), player.getY() + 1.0, player.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
        player.sendOverlayMessage(Component.translatable("abysse.relic.echo_stone.found", found));
        return true;
    }

    private static boolean cleanse(ServerLevel level, ServerPlayer player, ItemStack stack) {
        boolean any = false;
        for (MobEffectInstance effect : List.copyOf(player.getActiveEffects())) {
            Holder<MobEffect> type = effect.getEffect();
            if (type.value().getCategory() == MobEffectCategory.HARMFUL) {
                player.removeEffect(type);
                any = true;
            }
        }
        if (!any) {
            player.sendOverlayMessage(Component.translatable("abysse.relic.no_effect"));
            return false;
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.4F);
        return true;
    }

    private static boolean drink(ServerLevel level, ServerPlayer player, ItemStack stack) {
        if (!player.getFoodData().needsFood()) {
            player.sendOverlayMessage(Component.translatable("abysse.relic.not_hungry"));
            return false;
        }
        player.getFoodData().eat(6, 0.6F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.GENERIC_DRINK.value(), SoundSource.PLAYERS, 0.8F, 1.0F);
        return true;
    }

    private static boolean pin(ServerLevel level, ServerPlayer player, ItemStack stack) {
        int pins = player.getData(PINS);
        if (pins >= MAX_PINS) {
            player.sendOverlayMessage(Component.translatable("abysse.relic.thousand_men_pins.full"));
            return false;
        }
        player.setData(PINS, pins + 1);
        applyPins(player);
        stack.shrink(1);
        player.hurtServer(level, level.damageSources().generic(), 1.0F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.8F);
        player.sendOverlayMessage(Component.translatable("abysse.relic.thousand_men_pins.driven", pins + 1, MAX_PINS));
        return true;
    }

    private static boolean mend(ServerLevel level, ServerPlayer player, ItemStack stack) {
        player.setHealth(player.getMaxHealth());
        for (MobEffectInstance effect : List.copyOf(player.getActiveEffects())) {
            if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                player.removeEffect(effect.getEffect());
            }
        }
        player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 2 * 60 * 20, 1));
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.7F, 1.3F);
        level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.0, player.getZ(), 30, 0.4, 0.8, 0.4, 0.05);
        return true;
    }

    // ------------------------------------------------------------------ carried relics

    /** The strength of the pins as a permanent modifier (put back after a respawn or a login). */
    private static void applyPins(ServerPlayer player) {
        AttributeInstance attack = player.getAttribute(Attributes.ATTACK_DAMAGE);
        int pins = player.getData(PINS);
        if (attack == null) {
            return;
        }
        AttributeModifier current = attack.getModifier(PINS_MODIFIER);
        if (pins <= 0) {
            if (current != null) {
                attack.removeModifier(PINS_MODIFIER);
            }
        } else if (current == null || current.amount() != pins) {
            attack.addOrReplacePermanentModifier(new AttributeModifier(PINS_MODIFIER, pins, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 0 || !player.isAlive()) {
            return;
        }
        ServerLevel level = player.level();
        applyPins(player);
        if (player.isInWater() && player.getInventory().contains(stack -> stack.is(DEEPWATER_SCALE.get()))) {
            player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 60, 0, true, false, true));
            player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 60, 0, true, false, true));
        }
        if (holds(player, WARD_LANTERN.get())) {
            ward(level, player);
        }
    }

    /** The Ward Lantern pushes hostile creatures back out of its light. */
    private static void ward(ServerLevel level, ServerPlayer player) {
        boolean pushed = false;
        for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(WARD_REACH),
                m -> m instanceof Enemy && !(m instanceof AbyssBoss) && m.isAlive() && !m.isPassenger())) {
            Vec3 away = mob.position().subtract(player.position()).multiply(1.0, 0.0, 1.0);
            if (away.lengthSqr() > WARD_REACH * WARD_REACH) {
                continue;
            }
            away = away.lengthSqr() < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : away.normalize();
            mob.push(away.x * 0.8, 0.2, away.z * 0.8);
            level.sendParticles(ParticleTypes.GLOW, mob.getX(), mob.getY() + mob.getBbHeight() * 0.5, mob.getZ(), 4, 0.2, 0.3, 0.2, 0.0);
            pushed = true;
        }
        if (pushed) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.6F, 0.5F);
        }
    }
}
