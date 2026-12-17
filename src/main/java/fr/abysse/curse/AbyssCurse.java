package fr.abysse.curse;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.abysse.Abysse;
import fr.abysse.config.AbysseConfig;
import fr.abysse.depth.AbyssDimensions;
import fr.abysse.descent.AbyssZone;
import fr.abysse.worldgen.AbyssWorld;
import fr.abysse.worldgen.shape.AbyssRoutes;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Applies {@link CurseState} to players: cursed hearts (a lower maximum health, drawn black on the
 * client), the symptoms of each layer, fatal steps, Narehates, the Curse-Warding Box, and the
 * server-wide switch of {@code /abysse curse on|off}.
 *
 * <p>Symptoms accumulate: in layer n a player suffers those of layers 1 to n, all at the strength
 * given by the ascent. The visual and sound symptoms are played by the client from the
 * {@link CurseView} it receives.
 */
public final class AbyssCurse {
    public static final ResourceKey<DamageType> CURSE_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "curse"));
    public static final ResourceKey<DamageType> BLEEDING = ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "bleeding"));
    public static final ResourceKey<DamageType> SELF_HARM = ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "self_harm"));
    private static final Identifier CURSED_HEARTS = Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "cursed_hearts");
    private static final Identifier NAREHATE_HEARTS = Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "narehate");
    private static final Identifier DEFORMED = Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "deformed");

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Abysse.MOD_ID);

    private static final MapCodec<CurseState> STATE_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.DOUBLE.optionalFieldOf("reference", Double.NaN).forGetter(CurseState::reference),
            Codec.INT.optionalFieldOf("cursed_halves", 0).forGetter(CurseState::cursedHalves),
            Codec.BOOL.optionalFieldOf("narehate", false).forGetter(CurseState::narehate)
    ).apply(instance, CurseState::new));

    public static final Supplier<AttachmentType<CurseState>> STATE = ATTACHMENTS.register("curse",
            () -> AttachmentType.builder(() -> new CurseState()).serialize(STATE_CODEC).copyOnDeath().build());

    /** What the client of the player sees of its curse (only sent to that player). */
    public static final Supplier<AttachmentType<CurseView>> VIEW = ATTACHMENTS.register("curse_view",
            () -> AttachmentType.builder(() -> CurseView.NONE).sync((holder, to) -> holder == to, CurseView.STREAM_CODEC).build());

    /** Server-wide switch, kept on the overworld: absent = the config default. */
    private static final Supplier<AttachmentType<Boolean>> SWITCH = ATTACHMENTS.register("curse_switch",
            () -> AttachmentType.builder(() -> AbysseConfig.CURSE_ENABLED.getAsBoolean()).serialize(Codec.BOOL.fieldOf("enabled")).build());

    /** Strength of the symptoms at the previous second, to catch the moment a step is crossed. */
    private static final Map<UUID, Double> LAST_SEVERITY = new WeakHashMap<>();

    private AbyssCurse() {
    }

    public static void register(IEventBus modEventBus) {
        ATTACHMENTS.register(modEventBus);
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, AbyssCurse::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerRespawnEvent.class, AbyssCurse::onRespawn);
        NeoForge.EVENT_BUS.addListener(EntityTeleportEvent.TeleportCommand.class, event -> settleLater(event.getEntity()));
        NeoForge.EVENT_BUS.addListener(EntityTeleportEvent.SpreadPlayersCommand.class, event -> settleLater(event.getEntity()));
        NeoForge.EVENT_BUS.addListener(EntityTravelToDimensionEvent.class, AbyssCurse::onTravel);
        NeoForge.EVENT_BUS.addListener(LivingHealEvent.class, AbyssCurse::onHeal);
        NeoForge.EVENT_BUS.addListener(ServerChatEvent.class, AbyssCurse::onChat);
    }

    public static CurseState of(ServerPlayer player) {
        return player.getData(STATE);
    }

    public static boolean enabled(MinecraftServer server) {
        return server.overworld().getData(SWITCH);
    }

    public static void setEnabled(MinecraftServer server, boolean enabled) {
        server.overworld().setData(SWITCH, enabled);
    }

    public static double threshold() {
        return AbysseConfig.CURSE_THRESHOLD.getAsDouble();
    }

    /** An operator moved the entity: the curse starts again from where it lands. */
    public static void settleLater(net.minecraft.world.entity.Entity entity) {
        if (entity instanceof ServerPlayer player) {
            of(player).forgetReference();
        }
    }

    /** Everything back to normal ({@code /abysse cure}). */
    public static void cure(ServerPlayer player) {
        of(player).cure();
        LAST_SEVERITY.remove(player.getUUID());
        applyHearts(player, of(player));
        removeModifier(player, Attributes.SCALE, DEFORMED);
        player.removeEffect(MobEffects.NAUSEA);
        player.removeEffect(MobEffects.SLOWNESS);
        player.removeEffect(MobEffects.WEAKNESS);
        player.removeEffect(MobEffects.MINING_FATIGUE);
        player.removeEffect(MobEffects.BLINDNESS);
        player.setData(VIEW, CurseView.NONE);
    }

    private static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            CurseState state = of(player);
            state.forgetReference();
            if (!AbysseConfig.NAREHATE_PERMANENT.getAsBoolean()) {
                state.setNarehate(false);
            }
            applyHearts(player, state);
        }
    }

    /** Leaving for another dimension from inside the Abyss is a jump up to the surface. */
    private static void onTravel(EntityTravelToDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel level)
                || AbyssDimensions.segmentOf(event.getDimension()) != null || !enabled(level.getServer()) || !AbyssZone.appliesTo(player)) {
            return;
        }
        CurseState state = of(player);
        handle(player, level, state, state.tick(0.0, false, false, threshold()));
        state.forgetPosition();
    }

    /** Heavy bleeding in layer 4 and below: wounds do not close while the ascent stays high. */
    private static void onHeal(LivingHealEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            CurseView view = player.getData(VIEW);
            if (view.layer() >= 4 && !view.weakField() && CurseRules.severity(of(player).ascent(), threshold()) >= 0.5) {
                event.setCanceled(true);
            }
        }
    }

    /** A Narehate's words come out twisted. */
    private static void onChat(ServerChatEvent event) {
        if (of(event.getPlayer()).narehate()) {
            event.setMessage(Component.literal(NarehateSpeech.twist(event.getRawText(), event.getPlayer().getRandom().nextLong())));
        }
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        CurseState state = of(player);
        if (state.narehate()) {
            narehateBody(player);
        }
        applyHearts(player, state);
        double depth = AbyssZone.depth(level, player.getY());
        AbyssWorld world = AbyssZone.world(level.getServer());
        if (world == null || !enabled(level.getServer()) || !player.isAlive() || Double.isNaN(depth)) {
            state.forgetPosition();
            updateView(player, state, 0, false);
            return;
        }
        if (player.isCreative() || player.isSpectator()) {
            // Operators fly freely: the reference follows them.
            state.forgetReference();
            updateView(player, state, 0, false);
            return;
        }
        if (!AbyssZone.contains(level, player.getX(), player.getY(), player.getZ())) {
            if (depth <= 0.0) {
                // Back on the surface: the ascent is over.
                state.forgetReference();
            } else {
                state.forgetPosition();
            }
            updateView(player, state, 0, false);
            return;
        }
        AbyssRoutes routes = world.shape().routes();
        int x = player.getBlockX();
        int z = player.getBlockZ();
        int d = (int) Math.floor(depth);
        boolean weak = routes.weakField(x, d, z);
        boolean camp = routes.inCamp(x, d, z) || routes.inCamp(x, d - 1, z) || routes.city().inCamp(x, d, z);
        CurseState.Result result = state.tick(depth, weak, camp, threshold());
        handle(player, level, state, result);
        int layer = CurseRules.curseLayer(depth);
        if (!weak && !(state.narehate() && layer == 6) && player.tickCount % 20 == 0) {
            symptoms(player, level, layer, state.ascent(), state.fade());
        }
        if (player.tickCount % 20 == 0 && (weak || layer < 6)) {
            removeModifier(player, Attributes.SCALE, DEFORMED);
        }
        updateView(player, state, layer, weak);
    }

    private static void handle(ServerPlayer player, ServerLevel level, CurseState state, CurseState.Result result) {
        if (result == CurseState.Result.NONE) {
            return;
        }
        if (result == CurseState.Result.RECOVERED) {
            player.sendOverlayMessage(Component.translatable("abysse.curse.recovered"));
            return;
        }
        if (CurseWardingBox.consume(player)) {
            state.ward();
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.0F, 0.6F);
            player.sendOverlayMessage(Component.translatable("abysse.curse.warded"));
            return;
        }
        if (result == CurseState.Result.HEARTS) {
            player.sendOverlayMessage(Component.translatable("abysse.curse.hearts"));
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.0F, 0.5F);
            return;
        }
        // Fatal step: in layer 6 three in four of those who reach it lose their humanity instead.
        if (state.lastLayer() == 6 && !state.narehate() && player.getRandom().nextDouble() < CurseRules.NAREHATE_CHANCE) {
            state.setNarehate(true);
            state.forgetReference();
            player.sendSystemMessage(Component.translatable("abysse.curse.narehate"));
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.WARDEN_ROAR, SoundSource.PLAYERS, 1.0F, 1.4F);
            return;
        }
        player.hurtServer(level, level.damageSources().source(CURSE_DAMAGE), Float.MAX_VALUE);
    }

    /** Lower maximum health for cursed hearts (and half of it for a Narehate). */
    private static void applyHearts(ServerPlayer player, CurseState state) {
        AttributeInstance health = player.getAttribute(Attributes.MAX_HEALTH);
        if (health == null) {
            return;
        }
        double cursed = -state.cursedHalves() / 20.0;
        AttributeModifier current = health.getModifier(CURSED_HEARTS);
        if (state.cursedHalves() == 0) {
            health.removeModifier(CURSED_HEARTS);
        } else if (current == null || current.amount() != cursed) {
            health.addOrUpdateTransientModifier(new AttributeModifier(CURSED_HEARTS, cursed, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        if (state.narehate()) {
            if (!health.hasModifier(NAREHATE_HEARTS)) {
                health.addOrUpdateTransientModifier(new AttributeModifier(NAREHATE_HEARTS, -0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        } else {
            health.removeModifier(NAREHATE_HEARTS);
        }
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
    }

    /** A Narehate's body takes no armour. */
    private static void narehateBody(ServerPlayer player) {
        if (player.tickCount % 10 != 0) {
            return;
        }
        for (EquipmentSlot slot : EquipmentSlot.VALUES) {
            if (slot.getType() != EquipmentSlot.Type.HUMANOID_ARMOR) {
                continue;
            }
            ItemStack stack = player.getItemBySlot(slot);
            if (!stack.isEmpty()) {
                player.setItemSlot(slot, ItemStack.EMPTY);
                if (!player.getInventory().add(stack)) {
                    player.drop(stack, false, Prediction.SERVER_ONLY);
                }
                player.sendOverlayMessage(Component.translatable("abysse.curse.narehate.armor"));
            }
        }
    }

    /**
     * Once a second: the symptoms of layers 1 to {@code layer} for this ascent. Layers 1 to 3 never
     * hurt; layer 4 bleeds but only kills past its last step; from layer 5 the curse can kill.
     * {@code fade} weakens what the player sees (nausea, blindness) one to three minutes after the
     * last climb; the rest follows the ascent alone.
     */
    private static void symptoms(ServerPlayer player, ServerLevel level, int layer, double ascent, double fade) {
        double s = CurseRules.severity(ascent, threshold());
        double last = LAST_SEVERITY.getOrDefault(player.getUUID(), 0.0);
        LAST_SEVERITY.put(player.getUUID(), s);
        if (s <= 0.0) {
            return;
        }
        RandomSource random = player.getRandom();
        int seconds = player.tickCount / 20;
        double seen = s * fade;
        // Layer 1: light nausea, now and then, more often as the ascent grows (and a sway, on the client).
        if (seen > 0.05 && seconds % Math.max(4, (int) Math.round(16.0 - 12.0 * seen)) == 0) {
            effect(player, MobEffects.NAUSEA, (int) Math.round(60 + 80 * seen), 0);
        }
        if (layer >= 2) {
            // Numb limbs, very slow mining, things slipping from the hand; strong nausea.
            if (seen >= 0.5) {
                effect(player, MobEffects.NAUSEA, 200, 0);
            }
            if (s >= 0.5) {
                effect(player, MobEffects.SLOWNESS, 40, s >= 0.75 ? 1 : 0);
            }
            if (s >= 0.75) {
                effect(player, MobEffects.WEAKNESS, 40, 0);
            }
            effect(player, MobEffects.MINING_FATIGUE, 40, Math.min(2, (int) Math.floor(s * 3.0)));
            if (s >= 0.75 && random.nextDouble() < 0.05 * s && !player.getMainHandItem().isEmpty()) {
                player.drop(true);
                player.sendOverlayMessage(Component.translatable("abysse.curse.numb"));
            }
        }
        boolean mayKill = CurseRules.canKill(layer, ascent, threshold());
        if (CurseRules.hurts(layer)) {
            // Pain and bleeding: faster and heavier with the ascent.
            int every = Math.max(1, (int) Math.round(8.0 - 6.0 * s));
            if (seconds % every == 0) {
                hurt(player, level, BLEEDING, (float) (1.0 + 2.0 * s), mayKill);
                level.sendParticles(new DustParticleOptions(0x8A0303, 1.2F), player.getX(), player.getY() + 1.0, player.getZ(), 6, 0.25, 0.4, 0.25, 0.0);
            }
            if (last < 0.75 && s >= 0.75) {
                // Collapse for 5 seconds.
                effect(player, MobEffects.SLOWNESS, 100, 6);
                effect(player, MobEffects.MINING_FATIGUE, 100, 4);
                effect(player, MobEffects.BLINDNESS, 100, 0);
                effect(player, MobEffects.WEAKNESS, 100, 3);
                player.sendOverlayMessage(Component.translatable("abysse.curse.collapse"));
            }
        }
        if (layer >= 5) {
            // Senses cut off, then the hands turn on their owner.
            if (seen >= 0.75) {
                effect(player, MobEffects.BLINDNESS, 40, 0);
            }
            if (s >= 0.5 && random.nextDouble() < 0.06 * s) {
                hurt(player, level, SELF_HARM, (float) (2.0 + 4.0 * s), mayKill);
                player.sendOverlayMessage(Component.translatable("abysse.curse.self_harm"));
            }
        }
        if (layer >= 6) {
            // The body deforms; armour slips off.
            AttributeInstance scale = player.getAttribute(Attributes.SCALE);
            if (scale != null) {
                double amount = 0.15 * s * Math.sin(seconds * 0.7);
                scale.addOrUpdateTransientModifier(new AttributeModifier(DEFORMED, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
            if (s >= 0.5 && random.nextDouble() < 0.03 * s) {
                EquipmentSlot slot = switch (random.nextInt(4)) {
                    case 0 -> EquipmentSlot.HEAD;
                    case 1 -> EquipmentSlot.CHEST;
                    case 2 -> EquipmentSlot.LEGS;
                    default -> EquipmentSlot.FEET;
                };
                ItemStack stack = player.getItemBySlot(slot);
                if (!stack.isEmpty()) {
                    player.setItemSlot(slot, ItemStack.EMPTY);
                    player.drop(stack, false, Prediction.SERVER_ONLY);
                    player.sendOverlayMessage(Component.translatable("abysse.curse.armor"));
                }
            }
        }
    }

    /** Damage from the curse; when it may not kill, it leaves at least one health point. */
    private static void hurt(ServerPlayer player, ServerLevel level, ResourceKey<DamageType> type, float damage, boolean mayKill) {
        float amount = mayKill ? damage : Math.min(damage, player.getHealth() - 1.0F);
        if (amount > 0.0F) {
            player.hurtServer(level, level.damageSources().source(type), amount);
        }
    }

    private static void effect(ServerPlayer player, net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect, int ticks, int amplifier) {
        MobEffectInstance current = player.getEffect(effect);
        if (current == null || current.getAmplifier() < amplifier || current.getDuration() < ticks / 2) {
            player.addEffect(new MobEffectInstance(effect, ticks, amplifier, false, false, true));
        }
    }

    private static void removeModifier(ServerPlayer player, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute, Identifier id) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null) {
            instance.removeModifier(id);
        }
    }

    private static void updateView(ServerPlayer player, CurseState state, int layer, boolean weak) {
        double ascent = layer == 0 ? 0.0 : state.ascent();
        double severity = CurseRules.severity(ascent, threshold());
        double warning = CurseRules.warning(ascent, threshold());
        double fade = state.fade();
        CurseView view = new CurseView((float) ascent, (float) (severity * fade), (float) (warning * fade), layer, state.cursedHalves(),
                state.narehate(), weak, warning > 0.0);
        if (view.differs(player.getData(VIEW))) {
            player.setData(VIEW, view);
        }
    }

}
