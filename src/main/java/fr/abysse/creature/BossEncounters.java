package fr.abysse.creature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.abysse.Abysse;
import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.descent.AbyssZone;
import fr.abysse.worldgen.AbyssWorld;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jspecify.annotations.Nullable;

/**
 * Encounters with the bosses of the layers. Each boss lives in a band of depth of its layer; a
 * player walking there (not in a camp) is sooner or later found by it, once every few minutes
 * until they defeat it. A defeated boss never comes back for that player. The record is kept with
 * the player (phase 8 hands out whistles from it).
 */
public final class BossEncounters {
    /** A boss and the band of depth where it hunts. */
    public record Lair(int layer, Supplier<? extends EntityType<? extends AbyssBoss>> type, int dMin, int dMax,
                       CreatureSpawner.Placement placement, int width, int height) {
    }

    /** What a player has done against the bosses: layers defeated, next possible encounter (game time). */
    public record Record(Set<Integer> defeated, long next) {
        static final Codec<Record> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.listOf().xmap(l -> (Set<Integer>) new HashSet<>(l), s -> new ArrayList<>(s)).fieldOf("defeated").forGetter(Record::defeated),
                Codec.LONG.fieldOf("next").forGetter(Record::next)
        ).apply(instance, Record::new));
    }

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Abysse.MOD_ID);
    private static final Supplier<AttachmentType<Record>> RECORD = ATTACHMENTS.register("bosses",
            () -> AttachmentType.builder(() -> new Record(Set.of(), 0L)).serialize(Record.CODEC.fieldOf("record")).copyOnDeath().build());

    /** Pause after an encounter the player escaped (5 minutes). */
    private static final long AFTER_ESCAPE = 6000L;
    private static final List<Lair> LAIRS = new ArrayList<>();

    private BossEncounters() {
    }

    static void lair(Lair lair) {
        LAIRS.add(lair);
    }

    /** Bosses that keep to a nest: the feet in the nest (x, d, z) for a world, or null. */
    private static final java.util.Map<Integer, java.util.function.Function<AbyssWorld, int[]>> NESTS = new java.util.HashMap<>();
    /** A player must come this close to a nest (horizontally, and in rows) to rouse its boss. */
    private static final double NEST_REACH = 40.0;

    /** The boss of a layer only comes out of its nest, when a player comes near it. */
    static void nest(int layer, java.util.function.Function<AbyssWorld, int[]> where) {
        NESTS.put(layer, where);
    }

    /** The nest of the boss of a layer as a block position in this level, or null. */
    private static @Nullable BlockPos nestOf(ServerLevel level, Lair lair) {
        java.util.function.Function<AbyssWorld, int[]> where = NESTS.get(lair.layer());
        AbyssWorld world = AbyssZone.world(level.getServer());
        AbyssSegment segment = AbyssDimensions.segmentOf(level.dimension());
        if (where == null || world == null || segment == null) {
            return null;
        }
        int[] spot = where.apply(world);
        return spot == null ? null : new BlockPos(spot[0], segment.toY(spot[1]), spot[2]);
    }

    static void register(IEventBus modEventBus) {
        ATTACHMENTS.register(modEventBus);
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, BossEncounters::onPlayerTick);
    }

    /** Whether a player has defeated the boss of a layer. */
    public static boolean defeated(Player player, int layer) {
        return player.getData(RECORD).defeated().contains(layer);
    }

    /** Forgets every boss defeated by a player (for tests). */
    public static void reset(Player player) {
        player.setData(RECORD, new Record(Set.of(), 0L));
    }

    private static @Nullable Lair lairAt(double d) {
        for (Lair lair : LAIRS) {
            if (d >= lair.dMin() && d <= lair.dMax()) {
                return lair;
            }
        }
        return null;
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 100 != 37 || !AbyssZone.appliesTo(player)
                || player.level().getDifficulty() == Difficulty.PEACEFUL || !player.onGround()) {
            return;
        }
        ServerLevel level = player.level();
        Lair lair = lairAt(AbyssZone.depth(level, player.getY()));
        if (lair == null || AbyssZone.inCamp(level, player.blockPosition())) {
            return;
        }
        Record record = player.getData(RECORD);
        if (record.defeated().contains(lair.layer()) || level.getGameTime() < record.next() || player.getRandom().nextInt(6) != 0) {
            return;
        }
        if (near(player, lair)) {
            return;
        }
        if (NESTS.containsKey(lair.layer())) {
            BlockPos nest = nestOf(level, lair);
            if (nest == null || Math.hypot(nest.getX() + 0.5 - player.getX(), nest.getZ() + 0.5 - player.getZ()) > NEST_REACH
                    || Math.abs(nest.getY() - player.getY()) > 24) {
                return;
            }
        }
        begin(player, lair, true);
    }

    /** Whether a boss of the lair's layer is already within 96 blocks of the player. */
    private static boolean near(ServerPlayer player, Lair lair) {
        return !player.level().getEntitiesOfClass(AbyssBoss.class, new AABB(player.blockPosition()).inflate(96.0), b -> b.layer() == lair.layer()).isEmpty();
    }

    /** Brings the boss of a lair to a player now; false if no place was found for it. */
    static boolean begin(ServerPlayer player, Lair lair, boolean fromNest) {
        ServerLevel level = player.level();
        // The boss must come out where it sees its prey, never in a closed cave behind the rock; a boss with a nest
        // rises out of it.
        BlockPos at = fromNest && NESTS.containsKey(lair.layer()) ? nestOf(level, lair) : null;
        if (at != null) {
            at = at.above(2);
        }
        for (int round = 0; round < 6 && at == null; round++) {
            BlockPos place = CreatureSpawner.find(level, player.blockPosition(), 10, 18, lair.placement(), lair.width(), lair.height(), player.getRandom(), 32, 24);
            if (place != null && level.clip(new ClipContext(Vec3.atCenterOf(place.above()), player.getEyePosition(), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, CollisionContext.empty())).getType() == HitResult.Type.MISS) {
                at = place;
            }
        }
        if (at == null) {
            return false;
        }
        AbyssBoss boss = lair.type().get().create(level, EntitySpawnReason.EVENT);
        if (boss == null) {
            return false;
        }
        boss.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, player.getRandom().nextFloat() * 360.0F, 0.0F);
        boss.hunt(player);
        level.addFreshEntity(boss);
        boss.specialSound(3.0F);
        player.sendOverlayMessage(Component.translatable("abysse.boss.approach", boss.getDisplayName()).withStyle(ChatFormatting.DARK_RED));
        Record record = player.getData(RECORD);
        player.setData(RECORD, new Record(record.defeated(), level.getGameTime() + AFTER_ESCAPE));
        return true;
    }

    /** Starts the encounter with the boss of a layer near a player (test command); false if none. */
    public static boolean summon(ServerPlayer player, int layer) {
        for (Lair lair : LAIRS) {
            if (lair.layer() == layer) {
                // Never two bosses of one layer at once (the encounter of the depth band may have begun).
                return near(player, lair) ? false : begin(player, lair, false);
            }
        }
        return false;
    }

    static void escaped(ServerLevel level, AbyssBoss boss, @Nullable UUID quarry) {
        if (quarry != null && level.getServer().getPlayerList().getPlayer(quarry) instanceof ServerPlayer player) {
            player.sendOverlayMessage(Component.translatable("abysse.boss.escaped", boss.getDisplayName()).withStyle(ChatFormatting.GRAY));
        }
    }

    static void defeated(ServerLevel level, AbyssBoss boss, Collection<UUID> fighters) {
        for (UUID id : fighters) {
            if (level.getServer().getPlayerList().getPlayer(id) instanceof ServerPlayer player) {
                Record record = player.getData(RECORD);
                Set<Integer> defeated = new HashSet<>(record.defeated());
                defeated.add(boss.layer());
                player.setData(RECORD, new Record(defeated, record.next()));
                player.sendSystemMessage(Component.translatable("abysse.boss.defeated", boss.getDisplayName()).withStyle(ChatFormatting.GOLD));
            }
        }
    }
}
