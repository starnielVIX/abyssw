package fr.abysse.camp;

import fr.abysse.creature.BossEncounters;
import fr.abysse.gear.RelicGrade;
import fr.abysse.guild.Guild;
import fr.abysse.guild.WhistleRank;
import fr.abysse.item.AbysseItems;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/**
 * The errands of the camp: six Seekers ask for something found in the forest, once per player; the chief asks for the
 * Weeper Mother and, once she is beaten, hands a blue whistle the moon whistle. State per player in
 * {@link SeekerStanding}.
 */
final class SeekerQuests {
    static final int ACCEPTED = 1;
    static final int DONE = 2;
    /** The chief's errand: no item, the boss of layer 2. */
    static final String MOTHER = "mother";

    /**
     * An errand: what is wanted (and how it is named), how many, the whistle it needs, the reward. The chief's errand
     * wants nothing ({@code count} 0): the boss of layer 2 must be beaten.
     */
    record Quest(String id, SeekerRole role, Predicate<ItemStack> wanted, Component wantedName, int count, WhistleRank rank,
                 List<ItemStack> reward) {
    }

    private static List<Quest> quests() {
        return List.of(
                new Quest(MOTHER, SeekerRole.CHIEF, stack -> false, Component.translatable("abysse.seekers.quest.mother.wanted"), 0,
                        WhistleRank.BLUE, List.of(new ItemStack(Items.EMERALD, 20))),
                new Quest("berries", SeekerRole.DOCTOR, stack -> stack.is(Items.GLOW_BERRIES),
                        Items.GLOW_BERRIES.getDefaultInstance().getHoverName(), 16, WhistleRank.RED,
                        List.of(new ItemStack(Items.GOLDEN_APPLE, 2), new ItemStack(Items.HONEY_BOTTLE, 3))),
                new Quest("leather", SeekerRole.QUARTERMASTER, stack -> stack.is(Items.LEATHER),
                        Items.LEATHER.getDefaultInstance().getHoverName(), 10, WhistleRank.RED,
                        List.of(new ItemStack(AbysseItems.RAPPEL_ROPE.get(), 2), new ItemStack(Items.EMERALD, 6))),
                new Quest("copper", SeekerRole.ARTISAN, stack -> stack.is(Items.COPPER_INGOT),
                        Items.COPPER_INGOT.getDefaultInstance().getHoverName(), 12, WhistleRank.RED,
                        List.of(new ItemStack(AbysseItems.HEADLAMP.get()), new ItemStack(Items.SPYGLASS))),
                new Quest("paper", SeekerRole.CARTOGRAPHER, stack -> stack.is(Items.PAPER),
                        Items.PAPER.getDefaultInstance().getHoverName(), 8, WhistleRank.RED, List.of()),
                new Quest("mushrooms", SeekerRole.COOK, stack -> stack.is(Items.BROWN_MUSHROOM) || stack.is(Items.RED_MUSHROOM),
                        Component.translatable("abysse.seekers.quest.mushrooms.wanted"), 16, WhistleRank.RED,
                        List.of(new ItemStack(Items.RABBIT_STEW, 4), new ItemStack(Items.COOKED_MUTTON, 8))),
                new Quest("relic", SeekerRole.APPRENTICE, stack -> RelicGrade.gradeOf(stack.getItem()) == RelicGrade.FOURTH,
                        Component.translatable("abysse.seekers.quest.relic.wanted"), 1, WhistleRank.RED,
                        List.of(new ItemStack(AbysseItems.RELIC_PROBE.get()), new ItemStack(Items.EMERALD, 8))));
    }

    private SeekerQuests() {
    }

    static @Nullable Quest of(SeekerRole role) {
        for (Quest quest : quests()) {
            if (quest.role() == role) {
                return quest;
            }
        }
        return null;
    }

    /** Number of errands of the camp. */
    static int count() {
        return quests().size();
    }

    private static Component wanted(Quest quest) {
        return quest.count() == 0 ? quest.wantedName()
                : Component.translatable("abysse.quest.wanted", quest.count(), quest.wantedName());
    }

    private static String key(Quest quest) {
        return "abysse.seekers.quest." + quest.id();
    }

    /** The Seeker speaks of its errand, according to where the player stands in it. */
    static void talk(ServerPlayer player, Seeker seeker, Quest quest) {
        if (!Guild.rank(player).atLeast(quest.rank())) {
            player.sendSystemMessage(SeekerTalk.says(seeker, Component.translatable(key(quest) + ".rank",
                    Component.translatable("abysse.guild.rank." + quest.rank().id()))));
            return;
        }
        switch (Seekers.standing(player).quest(quest.id())) {
            case 0 -> {
                player.sendSystemMessage(SeekerTalk.says(seeker, Component.translatable(key(quest) + ".offer")));
                player.sendSystemMessage(Component.literal("  ").append(wanted(quest)).withStyle(ChatFormatting.GRAY)
                        .append(" ").append(SeekerTalk.option(seeker, "accept")));
            }
            case ACCEPTED -> {
                player.sendSystemMessage(SeekerTalk.says(seeker, Component.translatable(key(quest) + ".remind")));
                player.sendSystemMessage(Component.literal("  ").append(wanted(quest)).withStyle(ChatFormatting.GRAY)
                        .append(" ").append(SeekerTalk.option(seeker, "give")));
            }
            default -> player.sendSystemMessage(SeekerTalk.says(seeker, Component.translatable(key(quest) + ".done")));
        }
    }

    static void accept(ServerPlayer player, Seeker seeker, Quest quest) {
        SeekerStanding standing = Seekers.standing(player);
        if (standing.quest(quest.id()) != 0 || !Guild.rank(player).atLeast(quest.rank())) {
            talk(player, seeker, quest);
            return;
        }
        standing.setQuest(quest.id(), ACCEPTED);
        player.sendSystemMessage(Component.translatable("abysse.quest.accepted", Component.translatable(key(quest) + ".title"))
                .withStyle(ChatFormatting.YELLOW));
        player.sendSystemMessage(Component.literal("  ").append(wanted(quest)).withStyle(ChatFormatting.GRAY));
    }

    static void give(ServerPlayer player, Seeker seeker, Quest quest) {
        SeekerStanding standing = Seekers.standing(player);
        if (standing.quest(quest.id()) != ACCEPTED) {
            talk(player, seeker, quest);
            return;
        }
        var inventory = player.getInventory();
        if (quest.count() == 0) {
            // The chief: the Weeper Mother must be beaten.
            if (!BossEncounters.defeated(player, 2)) {
                player.sendSystemMessage(SeekerTalk.says(seeker, Component.translatable(key(quest) + ".missing")));
                return;
            }
        } else {
            var craft = player.inventoryMenu.getCraftSlots();
            int held = inventory.clearOrCountMatchingItems(quest.wanted(), true, quest.count(), craft);
            if (held < quest.count()) {
                player.sendSystemMessage(SeekerTalk.says(seeker, Component.translatable("abysse.quest.missing", wanted(quest))));
                return;
            }
            inventory.clearOrCountMatchingItems(quest.wanted(), false, quest.count(), craft);
        }
        for (ItemStack reward : quest.reward()) {
            inventory.placeItemBackInInventory(reward.copy(), Prediction.SERVER_ONLY);
        }
        if (quest.id().equals("paper")) {
            inventory.placeItemBackInInventory(SeekerTalk.routeBook(player), Prediction.SERVER_ONLY);
        }
        player.containerMenu.broadcastChanges();
        standing.setQuest(quest.id(), DONE);
        seeker.gesture(player);
        player.sendSystemMessage(SeekerTalk.says(seeker, Component.translatable(key(quest) + ".thanks")));
        player.sendSystemMessage(Component.translatable("abysse.quest.completed", Component.translatable(key(quest) + ".title"))
                .withStyle(ChatFormatting.GOLD));
        if (quest.id().equals(MOTHER) && !Guild.rank(player).atLeast(WhistleRank.MOON)) {
            Guild.setRank(player, WhistleRank.MOON);
            player.sendSystemMessage(Component.translatable("abysse.guild.promoted." + WhistleRank.MOON.id()).withStyle(ChatFormatting.LIGHT_PURPLE));
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8F, 1.0F);
        }
        player.level().playSound(null, seeker.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.0F);
    }
}
