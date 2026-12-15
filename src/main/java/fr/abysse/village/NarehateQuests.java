package fr.abysse.village;

import fr.abysse.block.AbysseBlocks;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.item.AbysseItems;
import fr.abysse.worldgen.shape.AbyssCity;
import fr.abysse.worldgen.shape.NarehateRole;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import org.jspecify.annotations.Nullable;

/**
 * The errands of the dwellers: each asks once for something the city lacks and pays it back at its
 * own value. State per player in {@link NarehateStanding}: 0 not asked, 1 accepted, 2 done.
 */
final class NarehateQuests {
    static final int ACCEPTED = 1;
    static final int DONE = 2;

    /** Turns of the spiral below the city described in Orrin's book. */
    private static final int MAP_TURNS = 6;
    private static final int WAYS_PER_PAGE = 3;
    private static final String BOOK_TITLE = "Les voies d'en bas";

    record Quest(String id, NarehateRole role, Item wanted, int count, Function<ServerPlayer, List<ItemStack>> reward) {
    }

    private static final List<Quest> QUESTS = List.of(
            new Quest("candles", NarehateRole.PELL, Items.CANDLE, 3,
                    player -> List.of(new ItemStack(Items.BREAD, 8), new ItemStack(Items.CAKE))),
            new Quest("paper", NarehateRole.ORRIN, Items.PAPER, 6,
                    player -> List.of(waysBook(player))),
            new Quest("clock", NarehateRole.BRANN, Items.CLOCK, 1,
                    player -> List.of(new ItemStack(AbysseItems.CURSE_WARDING_BOX.get()))),
            new Quest("bones", NarehateRole.SESK, Items.BONE, 12,
                    player -> List.of(new ItemStack(Items.COOKED_MUTTON, 6), new ItemStack(Items.GOLDEN_APPLE))),
            new Quest("spyglass", NarehateRole.TILDE, Items.SPYGLASS, 1,
                    player -> List.of(new ItemStack(Items.ECHO_SHARD, 3))),
            new Quest("lichen", NarehateRole.MAUVE, Items.GLOW_LICHEN, 8,
                    player -> List.of(new ItemStack(AbysseBlocks.ETERNAL_FLOWER_ITEM.get(), 4), new ItemStack(Items.BONE_MEAL, 16))));

    private NarehateQuests() {
    }

    static @Nullable Quest of(NarehateRole role) {
        for (Quest quest : QUESTS) {
            if (quest.role() == role) {
                return quest;
            }
        }
        return null;
    }

    private static Component wanted(Quest quest) {
        return Component.translatable("abysse.quest.wanted", quest.count(), quest.wanted().getDefaultInstance().getHoverName());
    }

    /** The dweller speaks of its errand, according to where the player stands in it. */
    static void talk(ServerPlayer player, NarehateDweller dweller, Quest quest) {
        NarehateStanding standing = NarehateLaw.standing(player);
        String key = "abysse.quest." + quest.id();
        switch (standing.quest(quest.id())) {
            case 0 -> {
                player.sendSystemMessage(NarehateTalk.says(dweller, Component.translatable(key + ".offer")));
                player.sendSystemMessage(Component.literal("  ").append(wanted(quest)).withStyle(ChatFormatting.GRAY)
                        .append(" ").append(NarehateTalk.option(dweller, "accept")));
            }
            case ACCEPTED -> {
                player.sendSystemMessage(NarehateTalk.says(dweller, Component.translatable(key + ".remind")));
                player.sendSystemMessage(Component.literal("  ").append(wanted(quest)).withStyle(ChatFormatting.GRAY)
                        .append(" ").append(NarehateTalk.option(dweller, "give")));
            }
            default -> player.sendSystemMessage(NarehateTalk.says(dweller, Component.translatable(key + ".done")));
        }
    }

    static void accept(ServerPlayer player, NarehateDweller dweller, Quest quest) {
        NarehateStanding standing = NarehateLaw.standing(player);
        if (standing.quest(quest.id()) != 0) {
            talk(player, dweller, quest);
            return;
        }
        standing.setQuest(quest.id(), ACCEPTED);
        player.sendSystemMessage(Component.translatable("abysse.quest.accepted", Component.translatable("abysse.quest." + quest.id() + ".title"))
                .withStyle(ChatFormatting.YELLOW));
        player.sendSystemMessage(Component.literal("  ").append(wanted(quest)).withStyle(ChatFormatting.GRAY));
    }

    static void give(ServerPlayer player, NarehateDweller dweller, Quest quest) {
        NarehateStanding standing = NarehateLaw.standing(player);
        if (standing.quest(quest.id()) != ACCEPTED) {
            talk(player, dweller, quest);
            return;
        }
        var inventory = player.getInventory();
        var craft = player.inventoryMenu.getCraftSlots();
        int held = inventory.clearOrCountMatchingItems(stack -> stack.is(quest.wanted()), true, quest.count(), craft);
        if (held < quest.count()) {
            player.sendSystemMessage(NarehateTalk.says(dweller, Component.translatable("abysse.quest.missing", wanted(quest))));
            return;
        }
        inventory.clearOrCountMatchingItems(stack -> stack.is(quest.wanted()), false, quest.count(), craft);
        for (ItemStack reward : quest.reward().apply(player)) {
            inventory.placeItemBackInInventory(reward, Prediction.SERVER_ONLY);
        }
        player.containerMenu.broadcastChanges();
        standing.setQuest(quest.id(), DONE);
        dweller.gesture();
        player.sendSystemMessage(NarehateTalk.says(dweller, Component.translatable("abysse.quest." + quest.id() + ".thanks")));
        player.sendSystemMessage(Component.translatable("abysse.quest.completed", Component.translatable("abysse.quest." + quest.id() + ".title"))
                .withStyle(ChatFormatting.GOLD));
        player.level().playSound(null, dweller.blockPosition(), SoundEvents.ALLAY_ITEM_GIVEN, SoundSource.NEUTRAL, 1.0F, dweller.getVoicePitch());
    }

    /** Orrin's book: the ways down of the turns of the spiral below the city, with their coordinates. */
    private static ItemStack waysBook(ServerPlayer player) {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        List<Filterable<Component>> pages = new ArrayList<>();
        pages.add(Filterable.passThrough(Component.translatable("abysse.quest.paper.book.intro")));
        AbyssCity city = NarehateCity.city(player.level().getServer());
        AbyssSegment segment = NarehateCity.segment(player.level().getServer());
        if (city != null && segment != null) {
            int last = Math.min(city.villageLevel() + MAP_TURNS, city.levels() - 1);
            for (int k = city.villageLevel(); k <= last; k++) {
                // A long turn has many ways: three to a page, so none runs off the page.
                List<int[]> ways = city.ways(k);
                for (int first = 0; first < Math.max(1, ways.size()); first += WAYS_PER_PAGE) {
                    MutableComponent page = Component.translatable("abysse.quest.paper.book.terrace", k, city.feetBase(k));
                    for (int[] way : ways.subList(Math.min(first, ways.size()), Math.min(first + WAYS_PER_PAGE, ways.size()))) {
                        page.append("\n\n").append(Component.translatable("abysse.quest.paper.book.way",
                                Component.translatable("abysse.city.way." + AbyssCity.wayName(way[0])), way[1], way[3]));
                    }
                    pages.add(Filterable.passThrough(page));
                }
            }
        }
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough(BOOK_TITLE), "Orrin", 0, pages, true));
        book.set(DataComponents.CUSTOM_NAME, Component.translatable("abysse.quest.paper.book.title"));
        return book;
    }
}
