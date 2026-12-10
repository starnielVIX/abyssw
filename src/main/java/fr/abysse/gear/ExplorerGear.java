package fr.abysse.gear;

import fr.abysse.Abysse;
import fr.abysse.creature.AbyssCreature;
import fr.abysse.creature.AbyssCreatures;
import fr.abysse.depth.AbyssDepth;
import fr.abysse.descent.AbyssZone;
import fr.abysse.item.AbysseItems;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Explorer's gear (phase 8): the grappling hook's rope, the ice pick's grip on a wall, the light of
 * the headlamp (and of the relics that shine), and the notebook's journal of what was met.
 *
 * <p>Light: there is no moving light in the game, so a light carried by a player is an invisible
 * light block that follows their head through the air (never in an overlap zone, whose two copies
 * must stay alike), taken away as soon as they move on, put the lamp away or leave.
 */
public final class ExplorerGear {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Abysse.MOD_ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Abysse.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<GrappleHook>> HOOK = ENTITIES.register("grapple_hook",
            id -> EntityType.Builder.<GrappleHook>of(GrappleHook::new, MobCategory.MISC).noLootTable().sized(0.25F, 0.25F)
                    .clientTrackingRange(6).updateInterval(2).build(ResourceKey.create(Registries.ENTITY_TYPE, id)));

    public static final Supplier<AttachmentType<Journal>> JOURNAL = ATTACHMENTS.register("journal",
            () -> AttachmentType.builder(() -> Journal.EMPTY).serialize(Journal.CODEC).copyOnDeath().build());

    /** Light of the headlamp, worn on the head. */
    public static final int HEADLAMP_LIGHT = 13;

    /** What makes a player shine: the brightest one counts. Relics add theirs. */
    private static final List<ToIntFunction<ServerPlayer>> EMITTERS = new ArrayList<>();

    private record Light(ResourceKey<Level> dimension, BlockPos pos) {
    }

    private static final Map<UUID, Light> LIGHTS = new HashMap<>();

    private ExplorerGear() {
    }

    public static void register(IEventBus modEventBus) {
        ENTITIES.register(modEventBus);
        ATTACHMENTS.register(modEventBus);
        emitter(player -> player.getItemBySlot(EquipmentSlot.HEAD).is(AbysseItems.HEADLAMP.get()) ? HEADLAMP_LIGHT : 0);
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, ExplorerGear::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, event -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                douse(player);
                GrappleHook.release(player);
            }
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, event -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                douse(player);
            }
        });
        NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, event -> {
            for (UUID id : List.copyOf(LIGHTS.keySet())) {
                remove(event.getServer(), LIGHTS.remove(id));
            }
        });
    }

    /** Adds something that makes a player shine (its light level, 0 for none). */
    public static void emitter(ToIntFunction<ServerPlayer> light) {
        EMITTERS.add(light);
    }

    public static int creatureCount() {
        return AbyssCreatures.all().size();
    }

    public static int relicCount() {
        return RelicGrade.all().size();
    }

    // ------------------------------------------------------------------ holding on

    /** The ice pick bites into the wall beside a player off the ground who holds it. */
    public static boolean gripping(Player player) {
        if (player.onGround() || player.getAbilities().flying || player.isPassenger() || player.isInLiquid()
                || !player.isHolding(stack -> stack.is(AbysseItems.ICE_PICK.get()))) {
            return false;
        }
        AABB box = player.getBoundingBox().inflate(0.12, -0.2, 0.12);
        return !player.level().noCollision(player, box);
    }

    /** Held by the ice pick or the rope: not falling (the deadly shaft reads it). */
    public static boolean supported(Player player) {
        if (gripping(player)) {
            return true;
        }
        GrappleHook hook = GrappleHook.holding(player);
        return hook != null && player.position().distanceTo(hook.position()) < hook.length() + 1.5;
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        if (gripping(player)) {
            player.resetFallDistance();
            if (player.tickCount % 20 == 0) {
                InteractionHand hand = player.getMainHandItem().is(AbysseItems.ICE_PICK.get()) ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
                player.getItemInHand(hand).hurtAndBreak(1, player, hand);
            }
        }
        if (player.tickCount % 2 == 0) {
            shine(level, player);
        }
        if (player.tickCount % 20 == 0) {
            discover(level, player);
        }
    }

    // ------------------------------------------------------------------ light

    private static void shine(ServerLevel level, ServerPlayer player) {
        int light = 0;
        if (!player.isSpectator()) {
            for (ToIntFunction<ServerPlayer> emitter : EMITTERS) {
                light = Math.max(light, emitter.applyAsInt(player));
            }
        }
        Light old = LIGHTS.get(player.getUUID());
        BlockPos at = light > 0 ? place(level, player) : null;
        if (old != null && (at == null || !old.pos.equals(at) || old.dimension != level.dimension())) {
            remove(level.getServer(), LIGHTS.remove(player.getUUID()));
        }
        if (at != null) {
            level.setBlock(at, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, light), Block.UPDATE_CLIENTS);
            LIGHTS.put(player.getUUID(), new Light(level.dimension(), at.immutable()));
        }
    }

    /** Where the light of a player goes: the air at the head, else at the feet; never in an overlap zone. */
    private static BlockPos place(ServerLevel level, ServerPlayer player) {
        Light old = LIGHTS.get(player.getUUID());
        for (BlockPos pos : new BlockPos[] {BlockPos.containing(player.getEyePosition()), player.blockPosition()}) {
            boolean ours = old != null && old.dimension == level.dimension() && old.pos.equals(pos) && level.getBlockState(pos).is(Blocks.LIGHT);
            if (!ours && !level.getBlockState(pos).isAir()) {
                continue;
            }
            if (AbyssZone.contains(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5)
                    && AbyssDepth.isInOverlap((int) Math.floor(AbyssZone.depth(level, pos.getY())))) {
                continue;
            }
            return pos;
        }
        return null;
    }

    private static void douse(ServerPlayer player) {
        remove(player.level().getServer(), LIGHTS.remove(player.getUUID()));
    }

    private static void remove(MinecraftServer server, Light light) {
        if (light == null) {
            return;
        }
        ServerLevel level = server.getLevel(light.dimension);
        if (level != null && level.isLoaded(light.pos) && level.getBlockState(light.pos).is(Blocks.LIGHT)) {
            level.setBlock(light.pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    // ------------------------------------------------------------------ journal

    /** Creatures in sight within 20 blocks and relics in the inventory go into the journal. */
    private static void discover(ServerLevel level, ServerPlayer player) {
        if (player.isSpectator()) {
            return;
        }
        Journal journal = player.getData(JOURNAL);
        List<Component> found = new ArrayList<>();
        for (AbyssCreature creature : level.getEntitiesOfClass(AbyssCreature.class, player.getBoundingBox().inflate(20.0),
                creature -> creature.isAlive() && player.hasLineOfSight(creature))) {
            Journal next = journal.withCreature(creature.creature());
            if (next != journal) {
                journal = next;
                found.add(creature.getType().getDescription());
            }
        }
        for (ItemStack stack : player.getInventory()) {
            if (!stack.isEmpty() && RelicGrade.gradeOf(stack.getItem()) != null) {
                Journal next = journal.withRelic(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
                if (next != journal) {
                    journal = next;
                    found.add(stack.getItem().getName(stack));
                }
            }
        }
        if (found.isEmpty()) {
            return;
        }
        player.setData(JOURNAL, journal);
        if (player.getInventory().contains(stack -> stack.is(AbysseItems.EXPLORER_NOTEBOOK.get()))) {
            for (Component name : found) {
                player.sendSystemMessage(Component.translatable("abysse.journal.noted", name).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            }
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.6F, 1.1F);
        }
    }
}
