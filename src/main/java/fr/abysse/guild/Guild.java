package fr.abysse.guild;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.abysse.Abysse;
import fr.abysse.creature.BossEncounters;
import fr.abysse.descent.AbyssZone;
import fr.abysse.gear.RelicGrade;
import fr.abysse.item.AbysseItems;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * The divers' guild of Orth: the rank of every player (kept for life, and past death), the
 * whistles, and what each promotion asks for. The guild master of Orth speaks for it; an operator
 * can set a rank with {@code /abysse rank}.
 *
 * <p>Promotions: the red whistle at registration; the blue one for five relics brought back (the
 * guild takes them and pays the price of the relic market); the moon, black and white ones once the
 * great creature of layer 2, 4 and 5 has been defeated. The white whistle is the one the elevator of
 * the Ido Front asks for.
 */
public final class Guild {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Abysse.MOD_ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Abysse.MOD_ID);

    public static final DeferredItem<Item> RED_WHISTLE = ITEMS.registerSimpleItem("red_whistle",
            properties -> properties.stacksTo(1));
    public static final DeferredItem<Item> BLUE_WHISTLE = ITEMS.registerSimpleItem("blue_whistle",
            properties -> properties.stacksTo(1).rarity(Rarity.UNCOMMON));
    public static final DeferredItem<Item> MOON_WHISTLE = ITEMS.registerSimpleItem("moon_whistle",
            properties -> properties.stacksTo(1).rarity(Rarity.RARE));
    public static final DeferredItem<Item> BLACK_WHISTLE = ITEMS.registerSimpleItem("black_whistle",
            properties -> properties.stacksTo(1).rarity(Rarity.RARE).fireResistant());

    /** Relics to bring back for the blue whistle. */
    public static final int RELICS_FOR_BLUE = 5;

    /** A diver's standing at the guild: rank, and the rank whose limit they were last warned about. */
    public record Standing(int rank, int warned) {
        static final MapCodec<Standing> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.INT.optionalFieldOf("rank", 0).forGetter(Standing::rank),
                Codec.INT.optionalFieldOf("warned", 0).forGetter(Standing::warned)
        ).apply(i, Standing::new));
    }

    public static final Supplier<AttachmentType<Standing>> STANDING = ATTACHMENTS.register("guild",
            () -> AttachmentType.builder(() -> new Standing(0, 0)).serialize(Standing.CODEC).copyOnDeath().build());

    /** What the guild answers to a request for promotion. */
    public record Outcome(boolean promoted, Component answer) {
    }

    private Guild() {
    }

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
        ATTACHMENTS.register(modEventBus);
        modEventBus.addListener(BuildCreativeModeTabContentsEvent.class, event -> {
            if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
                event.accept(RED_WHISTLE);
                event.accept(BLUE_WHISTLE);
                event.accept(MOON_WHISTLE);
                event.accept(BLACK_WHISTLE);
            }
        });
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, Guild::onPlayerTick);
    }

    public static WhistleRank rank(Player player) {
        return WhistleRank.byOrdinal(player.getData(STANDING).rank());
    }

    /** The whistle item of a rank (none for an unregistered diver). */
    public static Item whistle(WhistleRank rank) {
        return switch (rank) {
            case NONE -> Items.AIR;
            case RED -> RED_WHISTLE.get();
            case BLUE -> BLUE_WHISTLE.get();
            case MOON -> MOON_WHISTLE.get();
            case BLACK -> BLACK_WHISTLE.get();
            case WHITE -> AbysseItems.WHITE_WHISTLE.get();
        };
    }

    /** Sets a rank and hands over its whistle (the whistles of lower ranks are taken back). */
    public static void setRank(ServerPlayer player, WhistleRank rank) {
        player.setData(STANDING, new Standing(rank.ordinal(), Math.min(player.getData(STANDING).warned(), rank.ordinal())));
        Inventory inventory = player.getInventory();
        for (WhistleRank other : WhistleRank.values()) {
            if (other != rank && other != WhistleRank.NONE) {
                Item old = whistle(other);
                for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                    if (inventory.getItem(slot).is(old)) {
                        inventory.setItem(slot, ItemStack.EMPTY);
                    }
                }
            }
        }
        reissue(player);
    }

    /** Hands a diver the whistle of their rank if they no longer carry it; false if they do (or have none). */
    public static boolean reissue(ServerPlayer player) {
        WhistleRank rank = rank(player);
        if (rank == WhistleRank.NONE) {
            return false;
        }
        Item item = whistle(rank);
        if (player.getInventory().contains(stack -> stack.is(item))) {
            return false;
        }
        ItemStack stack = new ItemStack(item);
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false, Prediction.SERVER_ONLY);
        }
        return true;
    }

    /** Number of relics a player carries. */
    public static int relicsCarried(Player player) {
        int count = 0;
        for (ItemStack stack : player.getInventory()) {
            if (!stack.isEmpty() && RelicGrade.gradeOf(stack.getItem()) != null) {
                count += stack.getCount();
            }
        }
        return count;
    }

    /** Asks the guild for the next whistle. */
    public static Outcome promote(ServerPlayer player) {
        WhistleRank rank = rank(player);
        WhistleRank next = rank.next();
        if (rank == WhistleRank.WHITE) {
            return new Outcome(false, Component.translatable("abysse.guild.highest"));
        }
        switch (next) {
            case BLUE -> {
                int carried = relicsCarried(player);
                if (carried < RELICS_FOR_BLUE) {
                    return new Outcome(false, Component.translatable("abysse.guild.need_relics", RELICS_FOR_BLUE, carried));
                }
                int paid = takeRelics(player, RELICS_FOR_BLUE);
                ItemStack emeralds = new ItemStack(Items.EMERALD, paid);
                while (!emeralds.isEmpty()) {
                    ItemStack part = emeralds.split(emeralds.getMaxStackSize());
                    if (!player.getInventory().add(part)) {
                        player.drop(part, false, Prediction.SERVER_ONLY);
                    }
                }
                player.sendSystemMessage(Component.translatable("abysse.guild.relics_paid", RELICS_FOR_BLUE, paid).withStyle(ChatFormatting.GRAY));
            }
            case MOON, BLACK, WHITE -> {
                int layer = next == WhistleRank.MOON ? 2 : next == WhistleRank.BLACK ? 4 : 5;
                if (!BossEncounters.defeated(player, layer)) {
                    return new Outcome(false, Component.translatable("abysse.guild.need_boss." + layer));
                }
            }
            default -> {
                // Registration asks for nothing.
            }
        }
        setRank(player, next);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8F, 1.0F);
        return new Outcome(true, Component.translatable("abysse.guild.promoted." + next.id()));
    }

    /** Takes relics from the inventory, the cheapest first; returns what the relic market pays for them. */
    private static int takeRelics(ServerPlayer player, int wanted) {
        Inventory inventory = player.getInventory();
        int paid = 0;
        for (RelicGrade grade : RelicGrade.values()) {
            for (int slot = 0; slot < inventory.getContainerSize() && wanted > 0; slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (!stack.isEmpty() && RelicGrade.gradeOf(stack.getItem()) == grade) {
                    int taken = Math.min(wanted, stack.getCount());
                    stack.shrink(taken);
                    wanted -= taken;
                    paid += taken * grade.price();
                }
            }
        }
        inventory.setChanged();
        return paid;
    }

    /** A diver going past the limit of their whistle is told so, once per rank. */
    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 40 != 0) {
            return;
        }
        Standing standing = player.getData(STANDING);
        WhistleRank rank = WhistleRank.byOrdinal(standing.rank());
        if (rank == WhistleRank.NONE || standing.warned() >= standing.rank() || !AbyssZone.appliesTo(player)) {
            return;
        }
        double depth = AbyssZone.depth(player.level(), player.getY());
        if (depth > rank.limit()) {
            player.setData(STANDING, new Standing(standing.rank(), standing.rank()));
            player.sendSystemMessage(Component.translatable("abysse.guild.past_limit",
                    Component.translatable("item.abysse." + rank.id() + "_whistle"), rank.limit()).withStyle(ChatFormatting.GOLD));
        }
    }
}
