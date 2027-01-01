package fr.abysse.creature;

import com.mojang.serialization.Codec;
import fr.abysse.Abysse;
import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.descent.AbyssZone;
import fr.abysse.gear.RelicGrade;
import fr.abysse.worldgen.AbyssWorld;
import fr.abysse.worldgen.shape.FaultShip;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jspecify.annotations.Nullable;

/**
 * The wreck of the pirate ship at d 3,000 ({@link FaultShip}): the lair of the Crimson Splitjaw. The captain's cabin
 * stays shut for a player until they have beaten it (door, walls and chest cannot be opened, broken or blown up); then
 * the captain's chest gives its spoils once per player: a relic of the second grade, the captain's log and a treasure.
 * While the serpent lives and the player is on the wreck, the music of the fight plays (the vanilla « boss » track,
 * slowed: a variant of our own, event {@code abysse:music.splitjaw}).
 */
public final class ShipBattle {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Abysse.MOD_ID);
    /** Whether the player has taken the spoils of the captain's chest. */
    private static final Supplier<AttachmentType<Boolean>> LOOTED = ATTACHMENTS.register("ship_looted",
            () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("looted")).copyOnDeath().build());
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, Abysse.MOD_ID);
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC = SOUNDS.register("music.splitjaw",
            () -> SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "music.splitjaw")));
    /** Length of the track at its pitch (344 s at 0.9), in ticks: then it starts again. */
    private static final long TRACK = 7650L;
    /** When the music last started for a player (game time). */
    private static final Map<UUID, Long> PLAYING = new HashMap<>();

    private ShipBattle() {
    }

    static void register(IEventBus modEventBus) {
        ATTACHMENTS.register(modEventBus);
        SOUNDS.register(modEventBus);
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.RightClickBlock.class, ShipBattle::onUse);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.BreakSpeed.class, ShipBattle::onBreakSpeed);
        NeoForge.EVENT_BUS.addListener(ExplosionEvent.Detonate.class, ShipBattle::onExplosion);
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, ShipBattle::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, event -> PLAYING.remove(event.getEntity().getUUID()));
    }

    /** The wreck of this world, or null. */
    public static @Nullable FaultShip ship(net.minecraft.server.@Nullable MinecraftServer server) {
        AbyssWorld world = server == null ? null : AbyssZone.world(server);
        return world == null ? null : world.shape().routes().fault().ship;
    }

    /** Where the serpent comes out: above the middle of the deck ({x, d, z}). */
    static int[] lair(AbyssWorld world) {
        FaultShip ship = world.shape().routes().fault().ship;
        double[] p = ship.centre();
        return new int[] {(int) Math.floor(p[0]), ship.deckRow - 3, (int) Math.floor(p[1])};
    }

    /** The code of the wreck at a block of this level, or {@link FaultShip#NONE}. */
    private static int code(Level level, BlockPos pos) {
        if (level.isClientSide()) {
            return FaultShip.NONE;
        }
        AbyssSegment segment = AbyssDimensions.segmentOf(level.dimension());
        FaultShip ship = segment == null ? null : ship(level.getServer());
        if (ship == null) {
            return FaultShip.NONE;
        }
        return ship.block(pos.getX(), segment.toDepth(pos.getY()), pos.getZ());
    }

    private static boolean cabin(int code) {
        return code == FaultShip.CABIN || code == FaultShip.DOOR_LOW || code == FaultShip.DOOR_HIGH || code == FaultShip.CHEST;
    }

    private static boolean shut(Player player) {
        return !player.isCreative() && !BossEncounters.defeated(player, 3);
    }

    private static void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        int code = code(player.level(), event.getPos());
        if (!cabin(code) || code == FaultShip.CABIN) {
            return;
        }
        if (shut(player)) {
            event.setCanceled(true);
            player.sendOverlayMessage(Component.translatable("abysse.ship.locked").withStyle(ChatFormatting.DARK_RED));
            return;
        }
        if (code == FaultShip.CHEST && !player.getData(LOOTED)) {
            event.setCanceled(true);
            player.setData(LOOTED, true);
            for (ItemStack stack : spoils(player)) {
                if (!player.getInventory().add(stack)) {
                    player.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY);
                }
            }
            player.level().playSound(null, event.getPos(), SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 1.0F, 0.8F);
            player.sendSystemMessage(Component.translatable("abysse.ship.spoils").withStyle(ChatFormatting.GOLD));
        }
    }

    /** The spoils of the captain's chest: a relic of the second grade, the log, gold, emeralds and diamonds. */
    static List<ItemStack> spoils(Player player) {
        List<ItemStack> spoils = new ArrayList<>();
        List<Item> second = new ArrayList<>();
        RelicGrade.all().forEach((item, grade) -> {
            if (grade == RelicGrade.SECOND) {
                second.add(item.get());
            }
        });
        if (!second.isEmpty()) {
            spoils.add(new ItemStack(second.get(Math.floorMod(player.getUUID().hashCode(), second.size()))));
        }
        spoils.add(log());
        spoils.add(new ItemStack(Items.GOLD_INGOT, 24));
        spoils.add(new ItemStack(Items.GOLD_BLOCK, 2));
        spoils.add(new ItemStack(Items.EMERALD, 18));
        spoils.add(new ItemStack(Items.DIAMOND, 4));
        spoils.add(new ItemStack(Items.AMETHYST_SHARD, 12));
        return spoils;
    }

    /** The captain's log: how the ship came down the fault and what lives with it. */
    static ItemStack log() {
        List<Filterable<Component>> pages = new ArrayList<>();
        for (int page = 1; page <= 5; page++) {
            pages.add(Filterable.passThrough(Component.translatable("abysse.ship.log.p" + page)));
        }
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough("Journal de bord"), "Capitaine Orvane", 1, pages, true));
        book.set(DataComponents.CUSTOM_NAME, Component.translatable("abysse.ship.log.title"));
        return book;
    }

    private static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        if (event.getPosition().isPresent() && cabin(code(event.getEntity().level(), event.getPosition().get())) && shut(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    private static void onExplosion(ExplosionEvent.Detonate event) {
        if (!event.getLevel().isClientSide()) {
            event.getAffectedBlocks().removeIf(pos -> cabin(code(event.getLevel(), pos)));
        }
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 7) {
            return;
        }
        ServerLevel level = player.level();
        AbyssSegment segment = AbyssDimensions.segmentOf(level.dimension());
        FaultShip ship = segment == null ? null : ship(level.getServer());
        boolean fight = ship != null && ship.aboard(player.getX(), segment.toDepth(player.getY()), player.getZ())
                && !level.getEntitiesOfClass(CrimsonSplitjaw.class, new AABB(player.blockPosition()).inflate(96.0), CrimsonSplitjaw::isAlive).isEmpty();
        Long started = PLAYING.get(player.getUUID());
        if (fight && (started == null || level.getGameTime() - started > TRACK)) {
            PLAYING.put(player.getUUID(), level.getGameTime());
            player.connection.send(new ClientboundSoundPacket(MUSIC, SoundSource.MUSIC, player.getX(), player.getY(), player.getZ(), 1.0F, 1.0F,
                    level.getRandom().nextLong()));
        } else if (!fight && started != null) {
            PLAYING.remove(player.getUUID());
            player.connection.send(new ClientboundStopSoundPacket(MUSIC.getId(), SoundSource.MUSIC));
        }
    }
}
